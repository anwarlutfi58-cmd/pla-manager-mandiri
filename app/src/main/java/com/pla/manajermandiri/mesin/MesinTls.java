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

/**
 * Klien TLS 1.3 ditulis sendiri dari nol untuk pairing dan sambungan
 * nirkabel ADB. Nol pustaka orang lain: X25519, jadwal kunci HKDF,
 * lapisan record AES-128-GCM, pembuatan sertifikat x509 tanda tangan
 * sendiri, dan tanda tangan RSA-PSS semuanya kode sendiri di atas
 * primitif bawaan platform (SHA-256, HMAC, AES-GCM, RSA mentah).
 *
 * Hanya satu cipher suite yang ditawarkan, TLS_AES_128_GCM_SHA256
 * dengan kelompok X25519, yang memang didukung adbd. Sertifikat
 * server tidak dicocokkan ke otoritas mana pun (adbd memakai
 * sertifikat tanda tangan sendiri), tetapi tanda tangan
 * CertificateVerify server dan Finished selalu diperiksa; kepercayaan
 * pairing datang dari SPAKE2 yang mengikat material ekspor TLS ini.
 */
public final class MesinTls {
    private MesinTls() {}

    // ------------------------------------------------------------------ X25519

    private static final BigInteger P25519 =
            BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19));

    /** X25519 (RFC 7748): skalar 32 byte, u 32 byte little-endian. */
    public static byte[] x25519(byte[] skalar, byte[] u) {
        byte[] k = skalar.clone();
        k[0] &= (byte) 248;
        k[31] &= 127;
        k[31] |= 64;
        BigInteger n = MesinSpake2.dariLittleEndian(k);
        byte[] uSalin = u.clone();
        uSalin[31] &= 127;
        BigInteger x1 = MesinSpake2.dariLittleEndian(uSalin).mod(P25519);
        BigInteger x2 = BigInteger.ONE, z2 = BigInteger.ZERO;
        BigInteger x3 = x1, z3 = BigInteger.ONE;
        int tukar = 0;
        BigInteger a24 = BigInteger.valueOf(121665);
        for (int t = 254; t >= 0; t--) {
            int bit = n.testBit(t) ? 1 : 0;
            tukar ^= bit;
            if (tukar == 1) {
                BigInteger tmp = x2; x2 = x3; x3 = tmp;
                tmp = z2; z2 = z3; z3 = tmp;
            }
            tukar = bit;
            BigInteger a = x2.add(z2).mod(P25519);
            BigInteger aa = a.multiply(a).mod(P25519);
            BigInteger b = x2.subtract(z2).mod(P25519);
            BigInteger bb = b.multiply(b).mod(P25519);
            BigInteger e = aa.subtract(bb).mod(P25519);
            BigInteger c = x3.add(z3).mod(P25519);
            BigInteger d = x3.subtract(z3).mod(P25519);
            BigInteger da = d.multiply(a).mod(P25519);
            BigInteger cb = c.multiply(b).mod(P25519);
            x3 = da.add(cb).mod(P25519).pow(2).mod(P25519);
            z3 = x1.multiply(da.subtract(cb).mod(P25519).pow(2)).mod(P25519);
            x2 = aa.multiply(bb).mod(P25519);
            z2 = e.multiply(aa.add(a24.multiply(e))).mod(P25519);
        }
        if (tukar == 1) {
            BigInteger tmp = x2; x2 = x3; x3 = tmp;
            tmp = z2; z2 = z3; z3 = tmp;
        }
        BigInteger hasil = x2.multiply(z2.modPow(P25519.subtract(BigInteger.TWO), P25519))
                .mod(P25519);
        return MesinSpake2.keLittleEndian(hasil, 32);
    }

    // ------------------------------------------------------------ sertifikat

    /**
     * Sertifikat x509 v3 tanda tangan sendiri dari pasangan kunci RSA,
     * dikodekan DER sendiri. Nama dipakai sebagai CN penerbit dan subjek.
     */
    public static byte[] buatSertifikatSendiri(KeyPair kunci, String nama) throws Exception {
        SecureRandom acak = new SecureRandom();
        byte[] serial = new byte[16];
        acak.nextBytes(serial);
        serial[0] &= 0x7f;
        if (serial[0] == 0) serial[0] = 1;
        long kini = System.currentTimeMillis();
        byte[] namaDer = derNama(nama);
        byte[] algId = derRangkaian(derOid(new int[]{1, 2, 840, 113549, 1, 1, 11}),
                new byte[]{0x05, 0x00}); // sha256WithRSAEncryption, NULL
        ByteArrayOutputStream tbs = new ByteArrayOutputStream();
        tbs.write(derKonteks(0, derBilangan(BigInteger.valueOf(2)))); // versi v3
        tbs.write(derBilangan(new BigInteger(1, serial)));
        tbs.write(algId);
        tbs.write(namaDer); // penerbit
        tbs.write(derRangkaian(derWaktu(new Date(kini - 86400000L)),
                derWaktu(new Date(kini + 10L * 365 * 86400000L))));
        tbs.write(namaDer); // subjek
        tbs.write(kunci.getPublic().getEncoded()); // SubjectPublicKeyInfo apa adanya
        byte[] tbsDer = derRangkaian(tbs.toByteArray());

        Signature tanda = Signature.getInstance("SHA256withRSA");
        tanda.initSign(kunci.getPrivate());
        tanda.update(tbsDer);
        byte[] nilaiTanda = tanda.sign();
        return derRangkaian(tbsDer, algId, derBitString(nilaiTanda));
    }

    private static byte[] derNama(String cn) throws Exception {
        byte[] nilai = derBungkus(0x0c, cn.getBytes(StandardCharsets.UTF_8)); // UTF8String
        byte[] atv = derRangkaian(derOid(new int[]{2, 5, 4, 3}), nilai);
        return derRangkaian(derBungkus(0x31, atv)); // SEQUENCE { SET { SEQUENCE } }
    }

    private static byte[] derWaktu(Date d) {
        java.util.Calendar c = java.util.Calendar.getInstance(
                java.util.TimeZone.getTimeZone("UTC"));
        c.setTime(d);
        int tahun = c.get(java.util.Calendar.YEAR);
        String s = String.format(java.util.Locale.US, "%02d%02d%02d%02d%02d%02dZ",
                tahun % 100, c.get(java.util.Calendar.MONTH) + 1,
                c.get(java.util.Calendar.DAY_OF_MONTH), c.get(java.util.Calendar.HOUR_OF_DAY),
                c.get(java.util.Calendar.MINUTE), c.get(java.util.Calendar.SECOND));
        if (tahun >= 1950 && tahun < 2050)
            return derBungkus(0x17, s.getBytes(StandardCharsets.US_ASCII)); // UTCTime
        String g = String.format(java.util.Locale.US, "%04d%s", tahun, s.substring(2));
        return derBungkus(0x18, g.getBytes(StandardCharsets.US_ASCII)); // GeneralizedTime
    }

    private static byte[] derBilangan(BigInteger nilai) {
        return derBungkus(0x02, nilai.toByteArray());
    }

    private static byte[] derBitString(byte[] isi) {
        byte[] b = new byte[isi.length + 1];
        System.arraycopy(isi, 0, b, 1, isi.length);
        return derBungkus(0x03, b);
    }

    private static byte[] derOid(int[] bagian) {
        ByteArrayOutputStream isi = new ByteArrayOutputStream();
        isi.write(bagian[0] * 40 + bagian[1]);
        for (int i = 2; i < bagian.length; i++) {
            int v = bagian[i];
            int[] tumpuk = new int[5];
            int n = 0;
            tumpuk[n++] = v & 0x7f;
            v >>= 7;
            while (v > 0) { tumpuk[n++] = 0x80 | (v & 0x7f); v >>= 7; }
            for (int j = n - 1; j >= 0; j--) isi.write(tumpuk[j]);
        }
        return derBungkus(0x06, isi.toByteArray());
    }

    private static byte[] derKonteks(int nomor, byte[] isi) {
        return derBungkus(0xa0 + nomor, isi);
    }

    private static byte[] derRangkaian(byte[]... bagian) throws Exception {
        ByteArrayOutputStream isi = new ByteArrayOutputStream();
        for (byte[] b : bagian) isi.write(b);
        return derBungkus(0x30, isi.toByteArray());
    }

    private static byte[] derBungkus(int tag, byte[] isi) {
        ByteArrayOutputStream hasil = new ByteArrayOutputStream();
        hasil.write(tag);
        if (isi.length < 128) {
            hasil.write(isi.length);
        } else {
            int bytePanjang = 0;
            int v = isi.length;
            while (v > 0) { bytePanjang++; v >>= 8; }
            hasil.write(0x80 | bytePanjang);
            for (int i = bytePanjang - 1; i >= 0; i--)
                hasil.write((isi.length >> (8 * i)) & 0xff);
        }
        hasil.write(isi, 0, isi.length);
        return hasil.toByteArray();
    }

    // --------------------------------------------------------------- RSA-PSS

    private static byte[] mgf1Sha256(byte[] benih, int panjang) throws Exception {
        ByteArrayOutputStream hasil = new ByteArrayOutputStream();
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        for (int penghitung = 0; hasil.size() < panjang; penghitung++) {
            sha.reset();
            sha.update(benih);
            sha.update(new byte[]{(byte) (penghitung >> 24), (byte) (penghitung >> 16),
                    (byte) (penghitung >> 8), (byte) penghitung});
            hasil.write(sha.digest());
        }
        return Arrays.copyOf(hasil.toByteArray(), panjang);
    }

    /** Tanda tangan RSA-PSS SHA-256, garam 32 byte, MGF1-SHA256 (RFC 8017). */
    static byte[] tandaPss(RSAPrivateCrtKey kunci, byte[] pesan) throws Exception {
        int ukuran = (kunci.getModulus().bitLength() + 7) / 8;
        byte[] hashPesan = MessageDigest.getInstance("SHA-256").digest(pesan);
        byte[] garam = new byte[32];
        new SecureRandom().nextBytes(garam);
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        sha.update(new byte[8]);
        sha.update(hashPesan);
        sha.update(garam);
        byte[] h = sha.digest();
        byte[] db = new byte[ukuran - 32 - 1];
        db[db.length - 33] = 0x01;
        System.arraycopy(garam, 0, db, db.length - 32, 32);
        byte[] topeng = mgf1Sha256(h, db.length);
        for (int i = 0; i < db.length; i++) db[i] ^= topeng[i];
        db[0] &= (byte) (0xff >> (8 * ukuran - (kunci.getModulus().bitLength() - 1)));
        ByteArrayOutputStream em = new ByteArrayOutputStream();
        em.write(db);
        em.write(h);
        em.write(0xbc);
        BigInteger m = new BigInteger(1, em.toByteArray());
        BigInteger s = m.modPow(kunci.getPrivateExponent(), kunci.getModulus());
        byte[] mentah = s.toByteArray();
        byte[] hasil = new byte[ukuran];
        int salin = Math.min(mentah.length, ukuran);
        System.arraycopy(mentah, mentah.length - salin, hasil, ukuran - salin, salin);
        return hasil;
    }

    /** Periksa tanda tangan RSA-PSS SHA-256, garam 32 byte. */
    static boolean periksaPss(RSAPublicKey kunci, byte[] pesan, byte[] tanda) throws Exception {
        int ukuran = (kunci.getModulus().bitLength() + 7) / 8;
        if (tanda.length != ukuran) return false;
        BigInteger s = new BigInteger(1, tanda);
        if (s.compareTo(kunci.getModulus()) >= 0) return false;
        byte[] em = MesinSpake2.keLittleEndian(
                s.modPow(kunci.getPublicExponent(), kunci.getModulus()), ukuran);
        // keLittleEndian memberi little-endian; balikkan jadi big-endian.
        for (int i = 0, j = em.length - 1; i < j; i++, j--) {
            byte t = em[i]; em[i] = em[j]; em[j] = t;
        }
        if (em[ukuran - 1] != (byte) 0xbc) return false;
        byte[] db = Arrays.copyOf(em, ukuran - 33);
        byte[] h = Arrays.copyOfRange(em, ukuran - 33, ukuran - 1);
        int bitSisa = 8 * ukuran - (kunci.getModulus().bitLength() - 1);
        if ((db[0] & (0xff << (8 - bitSisa))) != 0) return false;
        byte[] topeng = mgf1Sha256(h, db.length);
        for (int i = 0; i < db.length; i++) db[i] ^= topeng[i];
        db[0] &= (byte) (0xff >> bitSisa);
        for (int i = 0; i < db.length - 33; i++) if (db[i] != 0) return false;
        if (db[db.length - 33] != 0x01) return false;
        byte[] garam = Arrays.copyOfRange(db, db.length - 32, db.length);
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        sha.update(new byte[8]);
        sha.update(MessageDigest.getInstance("SHA-256").digest(pesan));
        sha.update(garam);
        return MessageDigest.isEqual(sha.digest(), h);
    }

    // ------------------------------------------------------------ jadwal kunci

    private static byte[] hashSha256(byte[] data) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(data);
    }

    private static byte[] hkdfEkstrak(byte[] garam, byte[] ikm) throws Exception {
        return MesinSpake2.hmacSha256(garam, ikm);
    }

    private static byte[] hkdfExpandLabel(byte[] rahasia, byte[] label, byte[] konteks,
                                          int panjang) throws Exception {
        ByteArrayOutputStream info = new ByteArrayOutputStream();
        info.write((panjang >> 8) & 0xff);
        info.write(panjang & 0xff);
        byte[] labelPenuh = gabung("tls13 ".getBytes(StandardCharsets.US_ASCII), label);
        info.write(labelPenuh.length);
        info.write(labelPenuh);
        info.write(konteks.length);
        info.write(konteks);
        // HKDF-Expand dengan PRK = rahasia
        byte[] hasil = new byte[panjang];
        byte[] t = new byte[0];
        int terisi = 0, penghitung = 1;
        while (terisi < panjang) {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(rahasia, "HmacSHA256"));
            mac.update(t);
            mac.update(info.toByteArray());
            mac.update((byte) penghitung++);
            t = mac.doFinal();
            int salin = Math.min(t.length, panjang - terisi);
            System.arraycopy(t, 0, hasil, terisi, salin);
            terisi += salin;
        }
        return hasil;
    }

    private static byte[] turunkanRahasia(byte[] rahasia, String label, byte[] hashTranskrip)
            throws Exception {
        return hkdfExpandLabel(rahasia, label.getBytes(StandardCharsets.US_ASCII),
                hashTranskrip, 32);
    }

    private static byte[] gabung(byte[]... bagian) {
        int total = 0;
        for (byte[] b : bagian) total += b.length;
        byte[] hasil = new byte[total];
        int pos = 0;
        for (byte[] b : bagian) {
            System.arraycopy(b, 0, hasil, pos, b.length);
            pos += b.length;
        }
        return hasil;
    }

    // -------------------------------------------------------------- sambungan

    public static final class Sambungan {
        public final InputStream masuk;
        public final OutputStream keluar;
        public final byte[] sertifikatServer;
        private final byte[] rahasiaEkspor;

        Sambungan(InputStream masuk, OutputStream keluar, byte[] sertifikatServer,
                  byte[] rahasiaEkspor) {
            this.masuk = masuk;
            this.keluar = keluar;
            this.sertifikatServer = sertifikatServer;
            this.rahasiaEkspor = rahasiaEkspor;
        }

        /** Material ekspor TLS 1.3 (RFC 8446 pasal 7.5), konteks kosong. */
        public byte[] eksporMaterial(byte[] label, int panjang) throws Exception {
            byte[] rahasiaLabel = hkdfExpandLabel(rahasiaEkspor, label, hashSha256(new byte[0]), 32);
            return hkdfExpandLabel(rahasiaLabel, "exporter".getBytes(StandardCharsets.US_ASCII),
                    new byte[0], panjang);
        }
    }

    private static final class LapisanRecord {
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
            kunciKirim = hkdfExpandLabel(rahasia, "key".getBytes(StandardCharsets.US_ASCII),
                    new byte[0], 16);
            ivKirim = hkdfExpandLabel(rahasia, "iv".getBytes(StandardCharsets.US_ASCII),
                    new byte[0], 12);
            urutKirim = 0;
        }

        void pasangKunciTerima(byte[] rahasia) throws Exception {
            rahasiaTerima = rahasia;
            kunciTerima = hkdfExpandLabel(rahasia, "key".getBytes(StandardCharsets.US_ASCII),
                    new byte[0], 16);
            ivTerima = hkdfExpandLabel(rahasia, "iv".getBytes(StandardCharsets.US_ASCII),
                    new byte[0], 12);
            urutTerima = 0;
        }

        private static byte[] nonce(byte[] iv, long urut) {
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
                byte[] terang = gabung(muatan, new byte[]{(byte) jenis});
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

        private byte[] kepala(int jenis, int panjang) {
            return new byte[]{(byte) jenis, 0x03, 0x03,
                    (byte) (panjang >> 8), (byte) panjang};
        }

        private void tulisKepala(int jenis, int panjang) throws Exception {
            keluarMentah.write(kepala(jenis, panjang));
        }

        static final class Record {
            int jenis;
            byte[] muatan;
        }

        /** Baca satu record; mengembalikan jenis dalam (bila terenkripsi) dan muatan. */
        Record bacaRecord() throws Exception {
            byte[] kepala = bacaPenuh(masukMentah, 5);
            int jenis = kepala[0] & 0xff;
            int panjang = ((kepala[3] & 0xff) << 8) | (kepala[4] & 0xff);
            if (panjang > 18432) throw new IOException("record TLS terlalu besar");
            byte[] muatan = bacaPenuh(masukMentah, panjang);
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

    private static byte[] bacaPenuh(InputStream in, int jumlah) throws Exception {
        byte[] buf = new byte[jumlah];
        int terbaca = 0;
        while (terbaca < jumlah) {
            int n = in.read(buf, terbaca, jumlah - terbaca);
            if (n < 0) throw new IOException("sambungan diputus di tengah record TLS");
            terbaca += n;
        }
        return buf;
    }

    // --------------------------------------------------------------- jabat tangan

    /**
     * Jabat tangan TLS 1.3 sebagai klien di atas soket yang sudah
     * tersambung. Sertifikat klien disajikan bila server memintanya.
     */
    public static Sambungan sambung(Socket soket, KeyPair kunciRsa, byte[] sertifikatDer)
            throws Exception {
        return sambungAliran(soket.getInputStream(), soket.getOutputStream(),
                kunciRsa, sertifikatDer);
    }

    /** Sama seperti sambung, tetapi di atas aliran byte apa pun (untuk uji). */
    public static Sambungan sambungAliran(InputStream masuk, OutputStream keluar,
            KeyPair kunciRsa, byte[] sertifikatDer) throws Exception {
        LapisanRecord lapisan = new LapisanRecord(masuk, keluar);
        SecureRandom acak = new SecureRandom();
        byte[] kunciPribadiX = new byte[32];
        acak.nextBytes(kunciPribadiX);
        byte[] publikX = x25519(kunciPribadiX, MesinSpake2.keLittleEndian(
                BigInteger.valueOf(9), 32));

        byte[] clientHello = buatClientHello(acak, publikX);
        ByteArrayOutputStream transkripMentah = new ByteArrayOutputStream();
        transkripMentah.write(clientHello);
        lapisan.kirimRecord(22, clientHello);

        // ServerHello (lewati ChangeCipherSpec bila ada)
        byte[] serverHello;
        while (true) {
            LapisanRecord.Record r = lapisan.bacaRecord();
            if (r.jenis == 20) continue;
            if (r.jenis == 21) throw new IOException("alert TLS dari server: "
                    + Arrays.toString(r.muatan));
            if (r.jenis != 22) throw new IOException("record awal bukan jabat tangan");
            serverHello = r.muatan;
            break;
        }
        byte[] publikServerX = uraiServerHello(serverHello);
        transkripMentah.write(serverHello);
        byte[] hashChSh = hashSha256(transkripMentah.toByteArray());

        byte[] bersama = x25519(kunciPribadiX, publikServerX);
        boolean semuaNol = true;
        for (byte b : bersama) if (b != 0) { semuaNol = false; break; }
        if (semuaNol) throw new IOException("hasil X25519 nol");

        byte[] nol32 = new byte[32];
        byte[] rahasiaAwal = hkdfEkstrak(nol32, nol32);
        byte[] turunan = turunkanRahasia(rahasiaAwal, "derived", hashSha256(new byte[0]));
        byte[] rahasiaJabat = hkdfEkstrak(turunan, bersama);
        byte[] rahasiaKirimJabat = turunkanRahasia(rahasiaJabat, "c hs traffic", hashChSh);
        byte[] rahasiaTerimaJabat = turunkanRahasia(rahasiaJabat, "s hs traffic", hashChSh);
        lapisan.pasangKunciTerima(rahasiaTerimaJabat);

        // Pesan jabat tangan server terenkripsi sampai Finished.
        byte[] sertifikatServer = null;
        boolean dimintaSertifikat = false;
        boolean selesaiServer = false;
        byte[] sisa = new byte[0];
        while (!selesaiServer) {
            LapisanRecord.Record r = lapisan.bacaRecord();
            if (r.jenis == 20) continue;
            if (r.jenis == 21) throw new IOException("alert TLS dari server: "
                    + Arrays.toString(r.muatan));
            if (r.jenis != 22) throw new IOException("record jabat tangan tidak dikenal: "
                    + r.jenis);
            sisa = gabung(sisa, r.muatan);
            while (sisa.length >= 4) {
                int panjangPesan = ((sisa[1] & 0xff) << 16) | ((sisa[2] & 0xff) << 8)
                        | (sisa[3] & 0xff);
                if (sisa.length < 4 + panjangPesan) break;
                byte[] pesan = Arrays.copyOf(sisa, 4 + panjangPesan);
                sisa = Arrays.copyOfRange(sisa, 4 + panjangPesan, sisa.length);
                int jenisPesan = pesan[0] & 0xff;
                if (jenisPesan == 8) {           // EncryptedExtensions
                    transkripMentah.write(pesan);
                } else if (jenisPesan == 13) {   // CertificateRequest
                    dimintaSertifikat = true;
                    transkripMentah.write(pesan);
                } else if (jenisPesan == 11) {   // Certificate
                    sertifikatServer = uraiSertifikatPertama(pesan);
                    transkripMentah.write(pesan);
                } else if (jenisPesan == 15) {   // CertificateVerify
                    byte[] hashSampaiSertifikat = hashSha256(transkripMentah.toByteArray());
                    periksaCertificateVerify(pesan, sertifikatServer, hashSampaiSertifikat);
                    transkripMentah.write(pesan);
                } else if (jenisPesan == 20) {   // Finished
                    byte[] kunciSelesai = hkdfExpandLabel(rahasiaTerimaJabat,
                            "finished".getBytes(StandardCharsets.US_ASCII), new byte[0], 32);
                    byte[] harap = MesinSpake2.hmacSha256(kunciSelesai,
                            hashSha256(transkripMentah.toByteArray()));
                    byte[] terima = Arrays.copyOfRange(pesan, 4, pesan.length);
                    if (!MessageDigest.isEqual(harap, terima))
                        throw new IOException("Finished server tidak cocok");
                    transkripMentah.write(pesan);
                    selesaiServer = true;
                } else {
                    throw new IOException("pesan jabat tangan server tidak dikenal: "
                            + jenisPesan);
                }
            }
        }
        byte[] hashSampaiSelesaiServer = hashSha256(transkripMentah.toByteArray());

        byte[] turunan2 = turunkanRahasia(rahasiaJabat, "derived", hashSha256(new byte[0]));
        byte[] rahasiaInduk = hkdfEkstrak(turunan2, nol32);
        byte[] rahasiaKirimApp = turunkanRahasia(rahasiaInduk, "c ap traffic",
                hashSampaiSelesaiServer);
        byte[] rahasiaTerimaApp = turunkanRahasia(rahasiaInduk, "s ap traffic",
                hashSampaiSelesaiServer);
        byte[] rahasiaEkspor = turunkanRahasia(rahasiaInduk, "exp master",
                hashSampaiSelesaiServer);

        // Penerbangan klien, terenkripsi kunci jabat tangan klien.
        lapisan.pasangKunciKirim(rahasiaKirimJabat);
        ByteArrayOutputStream penerbangan = new ByteArrayOutputStream();
        if (dimintaSertifikat) {
            byte[] pesanSertifikat = buatPesanSertifikat(sertifikatDer);
            penerbangan.write(pesanSertifikat);
            transkripMentah.write(pesanSertifikat);
            // CertificateVerify klien menandatangani transkrip sampai
            // Finished server TERMASUK pesan sertifikat klien (RFC 8446 4.4.3).
            byte[] hashSampaiSertifikatKlien = hashSha256(transkripMentah.toByteArray());
            byte[] pesanVerifikasi = buatCertificateVerify(kunciRsa,
                    hashSampaiSertifikatKlien);
            penerbangan.write(pesanVerifikasi);
            transkripMentah.write(pesanVerifikasi);
        }
        byte[] hashUntukSelesaiKlien = hashSha256(transkripMentah.toByteArray());
        byte[] kunciSelesaiKlien = hkdfExpandLabel(rahasiaKirimJabat,
                "finished".getBytes(StandardCharsets.US_ASCII), new byte[0], 32);
        byte[] dataSelesai = MesinSpake2.hmacSha256(kunciSelesaiKlien, hashUntukSelesaiKlien);
        penerbangan.write(buatPesanJabat(20, dataSelesai));
        lapisan.kirimRecord(22, penerbangan.toByteArray());

        // Beralih ke kunci aplikasi.
        lapisan.pasangKunciKirim(rahasiaKirimApp);
        lapisan.pasangKunciTerima(rahasiaTerimaApp);

        InputStream masukApp = new InputStream() {
            private byte[] buf = new byte[0];
            private int pos = 0;
            private boolean tutup = false;

            private boolean isi() throws IOException {
                while (pos >= buf.length) {
                    if (tutup) return false;
                    LapisanRecord.Record r;
                    try {
                        r = lapisan.bacaRecord();
                    } catch (IOException e) {
                        throw e;
                    } catch (Exception e) {
                        throw new IOException(e.getMessage(), e);
                    }
                    if (r.jenis == 23) {
                        buf = r.muatan;
                        pos = 0;
                    } else if (r.jenis == 21) {
                        tutup = true;
                        return false;
                    } else if (r.jenis == 22 && r.muatan.length > 0
                            && (r.muatan[0] & 0xff) == 4) { // NewSessionTicket, abaikan
                        continue;
                    } else if (r.jenis == 22 && r.muatan.length > 0
                            && (r.muatan[0] & 0xff) == 24) { // KeyUpdate
                        try {
                            boolean mintaBalas = r.muatan.length > 4 && r.muatan[4] == 1;
                            byte[] rahasiaBaruTerima = hkdfExpandLabel(lapisan.rahasiaTerima,
                                    "traffic upd".getBytes(StandardCharsets.US_ASCII),
                                    new byte[0], 32);
                            lapisan.pasangKunciTerima(rahasiaBaruTerima);
                            if (mintaBalas) {
                                lapisan.kirimRecord(22, buatPesanJabat(24, new byte[]{0}));
                                byte[] rahasiaBaruKirim = hkdfExpandLabel(
                                        lapisan.rahasiaKirim,
                                        "traffic upd".getBytes(StandardCharsets.US_ASCII),
                                        new byte[0], 32);
                                lapisan.pasangKunciKirim(rahasiaBaruKirim);
                            }
                        } catch (Exception e) {
                            throw new IOException(e.getMessage(), e);
                        }
                    } else if (r.jenis == 20) {
                        continue;
                    } else {
                        throw new IOException("record aplikasi tidak dikenal: " + r.jenis);
                    }
                }
                return true;
            }

            public int read() throws IOException {
                if (!isi()) return -1;
                return buf[pos++] & 0xff;
            }

            public int read(byte[] b, int off, int len) throws IOException {
                if (len == 0) return 0;
                if (!isi()) return -1;
                int n = Math.min(len, buf.length - pos);
                System.arraycopy(buf, pos, b, off, n);
                pos += n;
                return n;
            }
        };
        OutputStream keluarApp = new OutputStream() {
            public void write(int b) throws IOException {
                write(new byte[]{(byte) b}, 0, 1);
            }

            public void write(byte[] b, int off, int len) throws IOException {
                int pos = off;
                int sisa = len;
                while (sisa > 0) {
                    int n = Math.min(sisa, 8192);
                    try {
                        lapisan.kirimRecord(23, Arrays.copyOfRange(b, pos, pos + n));
                    } catch (Exception e) {
                        throw new IOException(e.getMessage(), e);
                    }
                    pos += n;
                    sisa -= n;
                }
            }

            public void flush() throws IOException {
                lapisan.keluarMentah.flush();
            }
        };
        return new Sambungan(masukApp, keluarApp, sertifikatServer, rahasiaEkspor);
    }

    private static byte[] buatPesanJabat(int jenis, byte[] isi) {
        byte[] hasil = new byte[4 + isi.length];
        hasil[0] = (byte) jenis;
        hasil[1] = (byte) (isi.length >> 16);
        hasil[2] = (byte) (isi.length >> 8);
        hasil[3] = (byte) isi.length;
        System.arraycopy(isi, 0, hasil, 4, isi.length);
        return hasil;
    }

    private static byte[] buatClientHello(SecureRandom acak, byte[] publikX) throws Exception {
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

    private static void tulisEkstensi(ByteArrayOutputStream out, int jenis, byte[] isi)
            throws Exception {
        out.write((jenis >> 8) & 0xff);
        out.write(jenis & 0xff);
        out.write((isi.length >> 8) & 0xff);
        out.write(isi.length & 0xff);
        out.write(isi);
    }

    /** Urai ServerHello, kembalikan kunci publik X25519 server. */
    private static byte[] uraiServerHello(byte[] pesan) throws Exception {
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

    private static byte[] uraiSertifikatPertama(byte[] pesan) {
        int pos = 4;
        int konteks = pesan[pos] & 0xff;
        pos += 1 + konteks;
        pos += 3; // panjang daftar sertifikat
        int panjangSert = ((pesan[pos] & 0xff) << 16) | ((pesan[pos + 1] & 0xff) << 8)
                | (pesan[pos + 2] & 0xff);
        pos += 3;
        return Arrays.copyOfRange(pesan, pos, pos + panjangSert);
    }

    private static void periksaCertificateVerify(byte[] pesan, byte[] sertifikatServer,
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

    private static byte[] isiCertificateVerify(boolean server, byte[] hashTranskrip) {
        byte[] awalan = new byte[64];
        Arrays.fill(awalan, (byte) 0x20);
        String label = server ? "TLS 1.3, server CertificateVerify"
                : "TLS 1.3, client CertificateVerify";
        return gabung(awalan, label.getBytes(StandardCharsets.US_ASCII),
                new byte[]{0}, hashTranskrip);
    }

    private static byte[] buatPesanSertifikat(byte[] sertifikatDer) throws Exception {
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

    private static byte[] buatCertificateVerify(KeyPair kunci, byte[] hashTranskrip)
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
