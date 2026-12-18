package com.pla.manajermandiri.mesin;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import java.util.Date;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Bagian dasar MesinTls: konstanta X25519 dan tipe Sambungan/LapisanRecord TLS.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Kelas induk MesinTls, bukan layar/kelas tersendiri. */
abstract class MesinTlsDasar {
    // ------------------------------------------------------------------ X25519

    static final BigInteger P25519 =
            BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19));

    // -------------------------------------------------------------- sambungan

    public static final class Sambungan {
        public final InputStream masuk;
        public final OutputStream keluar;
        public final byte[] sertifikatServer;
        final byte[] rahasiaEkspor;

        Sambungan(InputStream masuk, OutputStream keluar, byte[] sertifikatServer,
                  byte[] rahasiaEkspor) {
            this.masuk = masuk;
            this.keluar = keluar;
            this.sertifikatServer = sertifikatServer;
            this.rahasiaEkspor = rahasiaEkspor;
        }

        /** Material ekspor TLS 1.3 (RFC 8446 pasal 7.5), konteks kosong. */
        public byte[] eksporMaterial(byte[] label, int panjang) throws Exception {
            byte[] rahasiaLabel = MesinTlsPssJadwal.hkdfExpandLabel(rahasiaEkspor, label, MesinTlsPssJadwal.hashSha256(new byte[0]), 32);
            return MesinTlsPssJadwal.hkdfExpandLabel(rahasiaLabel, "exporter".getBytes(StandardCharsets.US_ASCII),
                    new byte[0], panjang);
        }
    }

    static final class LapisanRecord {
        final InputStream masukMentah;
        final OutputStream keluarMentah;
        byte[] kunciKirim, ivKirim, kunciTerima, ivTerima;
        long urutKirim = 0, urutTerima = 0;
        byte[] rahasiaKirim, rahasiaTerima; // untuk KeyUpdate aplikasi

        LapisanRecord(Socket soket) throws Exception {
            masukMentah = soket.getInputStream();
            keluarMentah = soket.getOutputStream();
        }

        LapisanRecord(InputStream masuk, OutputStream keluar) {
            masukMentah = masuk;
            keluarMentah = keluar;
        }

        void pasangKunciKirim(byte[] rahasia) throws Exception {
            rahasiaKirim = rahasia;
            kunciKirim = MesinTlsPssJadwal.hkdfExpandLabel(rahasia, "key".getBytes(StandardCharsets.US_ASCII),
                    new byte[0], 16);
            ivKirim = MesinTlsPssJadwal.hkdfExpandLabel(rahasia, "iv".getBytes(StandardCharsets.US_ASCII),
                    new byte[0], 12);
            urutKirim = 0;
        }

        void pasangKunciTerima(byte[] rahasia) throws Exception {
            rahasiaTerima = rahasia;
            kunciTerima = MesinTlsPssJadwal.hkdfExpandLabel(rahasia, "key".getBytes(StandardCharsets.US_ASCII),
                    new byte[0], 16);
            ivTerima = MesinTlsPssJadwal.hkdfExpandLabel(rahasia, "iv".getBytes(StandardCharsets.US_ASCII),
                    new byte[0], 12);
            urutTerima = 0;
        }

        static byte[] nonce(byte[] iv, long urut) {
            byte[] n = iv.clone();
            for (int i = 0; i < 8; i++) n[11 - i] ^= (byte) (urut >> (8 * i));
            return n;
        }

        /** Kirim satu record; bila kunci kirim terpasang, terenkripsi. */
        void kirimRecord(int jenis, byte[] muatan) throws Exception {
            if (kunciKirim == null) {
                tulisKepala(jenis, muatan.length);
                keluarMentah.write(muatan);
            } else {
                byte[] terang = MesinTlsPssJadwal.gabung(muatan, new byte[]{(byte) jenis});
                byte[] kepala = kepala(23, terang.length + 16);
                Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(kunciKirim, "AES"),
                        new GCMParameterSpec(128, nonce(ivKirim, urutKirim++)));
                c.updateAAD(kepala);
                byte[] sandi = c.doFinal(terang);
                keluarMentah.write(kepala);
                keluarMentah.write(sandi);
            }
            keluarMentah.flush();
        }

        byte[] kepala(int jenis, int panjang) {
            return new byte[]{(byte) jenis, 0x03, 0x03,
                    (byte) (panjang >> 8), (byte) panjang};
        }

        void tulisKepala(int jenis, int panjang) throws Exception {
            keluarMentah.write(kepala(jenis, panjang));
        }

        static final class Record {
            int jenis;
            byte[] muatan;
        }

        /** Baca satu record; mengembalikan jenis dalam (bila terenkripsi) dan muatan. */
        Record bacaRecord() throws Exception {
            byte[] kepala = MesinTlsSambung.bacaPenuh(masukMentah, 5);
            int jenis = kepala[0] & 0xff;
            int panjang = ((kepala[3] & 0xff) << 8) | (kepala[4] & 0xff);
            if (panjang > 18432) throw new IOException("record TLS terlalu besar");
            byte[] muatan = MesinTlsSambung.bacaPenuh(masukMentah, panjang);
            Record r = new Record();
            if (jenis == 23 && kunciTerima != null) {
                Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(kunciTerima, "AES"),
                        new GCMParameterSpec(128, nonce(ivTerima, urutTerima++)));
                c.updateAAD(kepala);
                byte[] terang = c.doFinal(muatan);
                int akhir = terang.length - 1;
                while (akhir >= 0 && terang[akhir] == 0) akhir--;
                if (akhir < 0) throw new IOException("record TLS kosong");
                r.jenis = terang[akhir] & 0xff;
                r.muatan = Arrays.copyOf(terang, akhir);
            } else {
                r.jenis = jenis;
                r.muatan = muatan;
            }
            return r;
        }
    }
}
