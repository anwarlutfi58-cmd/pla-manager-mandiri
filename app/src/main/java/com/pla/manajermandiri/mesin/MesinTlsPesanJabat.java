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

/** Bagian MesinTls: pesan jabat tangan: ClientHello, ServerHello, sertifikat dan CertificateVerify.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinTls, bukan layar/kelas tersendiri. */
abstract class MesinTlsPesanJabat extends MesinTlsSambung {
    static byte[] buatPesanJabat(int jenis, byte[] isi) {
        byte[] hasil = new byte[4 + isi.length];
        hasil[0] = (byte) jenis;
        hasil[1] = (byte) (isi.length >> 16);
        hasil[2] = (byte) (isi.length >> 8);
        hasil[3] = (byte) isi.length;
        System.arraycopy(isi, 0, hasil, 4, isi.length);
        return hasil;
    }

    static byte[] buatClientHello(SecureRandom acak, byte[] publikX) throws Exception {
        ByteArrayOutputStream isi = new ByteArrayOutputStream();
        isi.write(new byte[]{0x03, 0x03});
        byte[] acak32 = new byte[32];
        acak.nextBytes(acak32);
        isi.write(acak32);
        byte[] sesi = new byte[32];
        acak.nextBytes(sesi);
        isi.write(32);
        isi.write(sesi);
        isi.write(new byte[]{0x00, 0x02, 0x13, 0x01}); // TLS_AES_128_GCM_SHA256
        isi.write(new byte[]{0x01, 0x00});             // kompresi null

        ByteArrayOutputStream ekstensi = new ByteArrayOutputStream();
        // supported_versions: TLS 1.3
        tulisEkstensi(ekstensi, 43, new byte[]{0x02, 0x03, 0x04});
        // supported_groups: x25519
        tulisEkstensi(ekstensi, 10, new byte[]{0x00, 0x02, 0x00, 0x1d});
        // key_share: x25519
        ByteArrayOutputStream ks = new ByteArrayOutputStream();
        ks.write(new byte[]{0x00, 0x24, 0x00, 0x1d, 0x00, 0x20});
        ks.write(publikX);
        tulisEkstensi(ekstensi, 51, ks.toByteArray());
        // signature_algorithms
        tulisEkstensi(ekstensi, 13, new byte[]{0x00, 0x0a,
                0x08, 0x04, 0x04, 0x03, 0x04, 0x01, 0x08, 0x05, 0x05, 0x01});
        // signature_algorithms_cert
        tulisEkstensi(ekstensi, 50, new byte[]{0x00, 0x06,
                0x04, 0x01, 0x08, 0x04, 0x04, 0x03});
        byte[] ext = ekstensi.toByteArray();
        isi.write((ext.length >> 8) & 0xff);
        isi.write(ext.length & 0xff);
        isi.write(ext);
        return buatPesanJabat(1, isi.toByteArray());
    }

    static void tulisEkstensi(ByteArrayOutputStream out, int jenis, byte[] isi)
            throws Exception {
        out.write((jenis >> 8) & 0xff);
        out.write(jenis & 0xff);
        out.write((isi.length >> 8) & 0xff);
        out.write(isi.length & 0xff);
        out.write(isi);
    }

    /** Urai ServerHello, kembalikan kunci publik X25519 server. */
    static byte[] uraiServerHello(byte[] pesan) throws Exception {
        if ((pesan[0] & 0xff) != 2) throw new IOException("bukan ServerHello");
        int pos = 4 + 2 + 32;
        int panjangSesi = pesan[pos] & 0xff;
        pos += 1 + panjangSesi;
        int cipher = ((pesan[pos] & 0xff) << 8) | (pesan[pos + 1] & 0xff);
        pos += 2 + 1;
        if (cipher != 0x1301) throw new IOException("cipher suite server tidak didukung: "
                + Integer.toHexString(cipher));
        int panjangExt = ((pesan[pos] & 0xff) << 8) | (pesan[pos + 1] & 0xff);
        pos += 2;
        int akhir = pos + panjangExt;
        byte[] publik = null;
        boolean versi13 = false;
        while (pos + 4 <= akhir) {
            int jenis = ((pesan[pos] & 0xff) << 8) | (pesan[pos + 1] & 0xff);
            int panjang = ((pesan[pos + 2] & 0xff) << 8) | (pesan[pos + 3] & 0xff);
            byte[] isi = Arrays.copyOfRange(pesan, pos + 4, pos + 4 + panjang);
            if (jenis == 43) {
                versi13 = isi.length == 2 && isi[0] == 0x03 && isi[1] == 0x04;
            } else if (jenis == 51) {
                int grup = ((isi[0] & 0xff) << 8) | (isi[1] & 0xff);
                int panjangKunci = ((isi[2] & 0xff) << 8) | (isi[3] & 0xff);
                if (grup != 0x001d) throw new IOException("kelompok server bukan x25519");
                publik = Arrays.copyOfRange(isi, 4, 4 + panjangKunci);
            }
            pos += 4 + panjang;
        }
        if (!versi13) throw new IOException("server bukan TLS 1.3");
        if (publik == null || publik.length != 32)
            throw new IOException("key_share server tidak ada");
        // HelloRetryRequest memakai acak khusus; key_share-nya berbentuk lain
        // dan sudah ditolak di atas bila tidak sesuai.
        return publik;
    }

    static byte[] uraiSertifikatPertama(byte[] pesan) {
        int pos = 4;
        int konteks = pesan[pos] & 0xff;
        pos += 1 + konteks;
        pos += 3; // panjang daftar sertifikat
        int panjangSert = ((pesan[pos] & 0xff) << 16) | ((pesan[pos + 1] & 0xff) << 8)
                | (pesan[pos + 2] & 0xff);
        pos += 3;
        return Arrays.copyOfRange(pesan, pos, pos + panjangSert);
    }

    static void periksaCertificateVerify(byte[] pesan, byte[] sertifikatServer,
                                                 byte[] hashTranskrip) throws Exception {
        if (sertifikatServer == null) throw new IOException("CertificateVerify tanpa sertifikat");
        int alg = ((pesan[4] & 0xff) << 8) | (pesan[5] & 0xff);
        int panjang = ((pesan[6] & 0xff) << 8) | (pesan[7] & 0xff);
        byte[] tanda = Arrays.copyOfRange(pesan, 8, 8 + panjang);
        byte[] isiTanda = isiCertificateVerify(true, hashTranskrip);
        java.security.cert.Certificate sert = CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(sertifikatServer));
        boolean ok;
        if (alg == 0x0804) { // rsa_pss_rsae_sha256
            ok = periksaPss((RSAPublicKey) sert.getPublicKey(), isiTanda, tanda);
        } else if (alg == 0x0403) { // ecdsa_secp256r1_sha256
            Signature s = Signature.getInstance("SHA256withECDSA");
            s.initVerify(sert.getPublicKey());
            s.update(isiTanda);
            ok = s.verify(tanda);
        } else if (alg == 0x0805) { // rsa_pss_rsae_sha384: tidak ditawarkan, tolak
            throw new IOException("algoritma CertificateVerify server tidak didukung");
        } else {
            throw new IOException("algoritma CertificateVerify server tidak dikenal: "
                    + Integer.toHexString(alg));
        }
        if (!ok) throw new IOException("CertificateVerify server tidak sah");
    }

    static byte[] isiCertificateVerify(boolean server, byte[] hashTranskrip) {
        byte[] awalan = new byte[64];
        Arrays.fill(awalan, (byte) 0x20);
        String label = server ? "TLS 1.3, server CertificateVerify"
                : "TLS 1.3, client CertificateVerify";
        return gabung(awalan, label.getBytes(StandardCharsets.US_ASCII),
                new byte[]{0}, hashTranskrip);
    }

    static byte[] buatPesanSertifikat(byte[] sertifikatDer) throws Exception {
        ByteArrayOutputStream isi = new ByteArrayOutputStream();
        isi.write(0); // konteks kosong
        int panjangDaftar = 3 + sertifikatDer.length + 2;
        isi.write((panjangDaftar >> 16) & 0xff);
        isi.write((panjangDaftar >> 8) & 0xff);
        isi.write(panjangDaftar & 0xff);
        isi.write((sertifikatDer.length >> 16) & 0xff);
        isi.write((sertifikatDer.length >> 8) & 0xff);
        isi.write(sertifikatDer.length & 0xff);
        isi.write(sertifikatDer);
        isi.write(new byte[]{0x00, 0x00}); // ekstensi kosong
        return buatPesanJabat(11, isi.toByteArray());
    }

    static byte[] buatCertificateVerify(KeyPair kunci, byte[] hashTranskrip)
            throws Exception {
        byte[] tanda = tandaPss((RSAPrivateCrtKey) kunci.getPrivate(),
                isiCertificateVerify(false, hashTranskrip));
        ByteArrayOutputStream isi = new ByteArrayOutputStream();
        isi.write(new byte[]{0x08, 0x04});
        isi.write((tanda.length >> 8) & 0xff);
        isi.write(tanda.length & 0xff);
        isi.write(tanda);
        return buatPesanJabat(15, isi.toByteArray());
    }
}
