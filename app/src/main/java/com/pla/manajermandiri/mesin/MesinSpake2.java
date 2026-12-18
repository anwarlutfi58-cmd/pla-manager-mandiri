package com.pla.manajermandiri.mesin;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * SPAKE2 di atas Edwards25519, ditulis sendiri dari nol untuk pairing
 * nirkabel ADB Android 11+. Nol pustaka orang lain; yang dipakai hanya
 * java.math, MessageDigest, Mac, dan Cipher bawaan platform.
 *
 * Bentuknya mengikuti SPAKE2 yang dipakai adbd (BoringSSL):
 *  - titik buta M untuk Alice (klien), N untuk Bob (server), titik
 *    protokol tetap yang sama seperti di adbd;
 *  - skalar kata sandi w = SHA-512(kata sandi) direduksi modulo orde
 *    grup;
 *  - kunci efemeral acak 32 byte di-clamp kelipatan kofaktor;
 *  - pesan = x*B + w*M (Alice) atau y*B + w*N (Bob), 32 byte;
 *  - rahasia bersama K = x*(pesan lawan - w*N) untuk Alice;
 *  - kunci sesi 64 byte = SHA-512(transkrip), transkrip berisi
 *    nama Alice, nama Bob, pesan Alice, pesan Bob, K, dan hash kata
 *    sandi, masing-masing diawali panjang 8 byte little-endian.
 *
 * Dari kunci sesi itu kunci AES-128-GCM diturunkan dengan HKDF-SHA256
 * info "adb pairing_auth aes-128-gcm key", persis pairing_auth adbd.
 * Nonce GCM adalah nomor urut little-endian di 8 byte pertama dari
 * 12 byte, naik satu tiap pesan, terpisah untuk kirim dan terima.
 */
public final class MesinSpake2 {
    private MesinSpake2() {}

    // ---------------------------------------------------------- Edwards25519

    private static final BigInteger P =
            BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19));
    private static final BigInteger D = BigInteger.valueOf(-121665)
            .multiply(BigInteger.valueOf(121666).modInverse(P)).mod(P);
    private static final BigInteger D2 = D.shiftLeft(1).mod(P);
    static final BigInteger ORDE = BigInteger.ONE.shiftLeft(252)
            .add(new BigInteger("27742317777372353535851937790883648493"));
    private static final BigInteger AKAR_MINUS1 =
            BigInteger.TWO.modPow(P.subtract(BigInteger.ONE).shiftRight(2), P);

    /** Titik dalam koordinat extended (X, Y, Z, T), x=X/Z, y=Y/Z, T=XY/Z. */
    static final class Titik {
        final BigInteger x, y, z, t;
        Titik(BigInteger x, BigInteger y, BigInteger z, BigInteger t) {
            this.x = x; this.y = y; this.z = z; this.t = t;
        }
    }

    private static BigInteger mod(BigInteger a) {
        BigInteger r = a.mod(P);
        return r;
    }

    static Titik identitas() {
        return new Titik(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO);
    }

    /** Penjumlahan twisted Edwards a=-1 (rumus add-2008-hwcd). */
    static Titik tambah(Titik p, Titik q) {
        BigInteger a = mod(p.y.subtract(p.x).multiply(q.y.subtract(q.x)));
        BigInteger b = mod(p.y.add(p.x).multiply(q.y.add(q.x)));
        BigInteger c = mod(p.t.multiply(D2).multiply(q.t));
        BigInteger d = mod(p.z.shiftLeft(1).multiply(q.z));
        BigInteger e = mod(b.subtract(a));
        BigInteger f = mod(d.subtract(c));
        BigInteger g = mod(d.add(c));
        BigInteger h = mod(b.add(a));
        return new Titik(mod(e.multiply(f)), mod(g.multiply(h)),
                mod(f.multiply(g)), mod(e.multiply(h)));
    }

    /** Penggandaan twisted Edwards a=-1 (rumus dbl-2008-hwcd). */
    static Titik ganda(Titik p) {
        BigInteger a = mod(p.x.multiply(p.x));
        BigInteger b = mod(p.y.multiply(p.y));
        BigInteger c = mod(p.z.multiply(p.z).shiftLeft(1));
        BigInteger d = mod(a.negate());
        BigInteger e = mod(p.x.add(p.y).multiply(p.x.add(p.y)).subtract(a).subtract(b));
        BigInteger g = mod(d.add(b));
        BigInteger f = mod(g.subtract(c));
        BigInteger h = mod(d.subtract(b));
        return new Titik(mod(e.multiply(f)), mod(g.multiply(h)),
                mod(f.multiply(g)), mod(e.multiply(h)));
    }

    static Titik kali(Titik p, BigInteger skalar) {
        Titik hasil = identitas();
        Titik kini = p;
        BigInteger s = skalar;
        while (s.signum() > 0) {
            if (s.testBit(0)) hasil = tambah(hasil, kini);
            kini = ganda(kini);
            s = s.shiftRight(1);
        }
        return hasil;
    }

    static Titik negasi(Titik p) {
        return new Titik(mod(p.x.negate()), p.y, p.z, mod(p.t.negate()));
    }

    /** Dekode titik terkompresi 32 byte (y little-endian, bit tanda x di bit teratas). */
    static Titik dekode(byte[] s) {
        if (s.length != 32) throw new IllegalArgumentException("titik harus 32 byte");
        byte[] salin = s.clone();
        int tandaX = (salin[31] >> 7) & 1;
        salin[31] &= 0x7f;
        BigInteger y = dariLittleEndian(salin);
        if (y.compareTo(P) >= 0) throw new IllegalArgumentException("y di luar lapangan");
        // x^2 = (y^2-1)/(d*y^2+1)
        BigInteger yy = mod(y.multiply(y));
        BigInteger xx = mod(yy.subtract(BigInteger.ONE)
                .multiply(mod(D.multiply(yy).add(BigInteger.ONE)).modInverse(P)));
        BigInteger x = xx.modPow(P.add(BigInteger.valueOf(3)).shiftRight(3), P);
        if (!mod(x.multiply(x)).equals(xx)) {
            x = mod(x.multiply(AKAR_MINUS1));
            if (!mod(x.multiply(x)).equals(xx))
                throw new IllegalArgumentException("titik tidak di kurva");
        }
        if (x.signum() == 0 && tandaX == 1)
            throw new IllegalArgumentException("titik tidak sah");
        if (x.testBit(0) != (tandaX == 1)) x = P.subtract(x);
        return new Titik(x, y, BigInteger.ONE, mod(x.multiply(y)));
    }

    static byte[] enkode(Titik p) {
        BigInteger zInv = p.z.modInverse(P);
        BigInteger x = mod(p.x.multiply(zInv));
        BigInteger y = mod(p.y.multiply(zInv));
        byte[] hasil = keLittleEndian(y, 32);
        if (x.testBit(0)) hasil[31] |= (byte) 0x80;
        return hasil;
    }

    static boolean sama(Titik a, Titik b) {
        return Arrays.equals(enkode(a), enkode(b));
    }

    private static Titik dariHex(String hex) {
        byte[] b = new byte[hex.length() / 2];
        for (int i = 0; i < b.length; i++)
            b[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        return dekode(b);
    }

    // Titik dasar Edwards25519 dan titik buta protokol SPAKE2 adbd.
    static final Titik DASAR = dariHex(
            "5866666666666666666666666666666666666666666666666666666666666666");
    static final Titik TITIK_M = dariHex(
            "5ada7e4bf6ddd9adb6626d32131c6b5c51a1e347a3478f53cfcf441b88eed12e");
    static final Titik TITIK_N = dariHex(
            "10e3df0ae37d8e7a99b5fe74b44672103dbddcbd06af680d71329a11693bc778");

    static BigInteger dariLittleEndian(byte[] b) {
        byte[] be = new byte[b.length];
        for (int i = 0; i < b.length; i++) be[i] = b[b.length - 1 - i];
        return new BigInteger(1, be);
    }

    static byte[] keLittleEndian(BigInteger nilai, int panjang) {
        byte[] be = nilai.toByteArray();
        byte[] hasil = new byte[panjang];
        int salin = Math.min(be.length, panjang);
        for (int i = 0; i < salin; i++) hasil[i] = be[be.length - 1 - i];
        return hasil;
    }

    /** Reduksi 64 byte little-endian modulo orde grup, hasil 32 byte. */
    static byte[] reduksiSkalar(byte[] masuk64) {
        return keLittleEndian(dariLittleEndian(masuk64).mod(ORDE), 32);
    }

    // ---------------------------------------------------------------- SPAKE2

    public static final class Konteks {
        private final boolean alice;
        private final byte[] namaSaya;
        private final byte[] namaLawan;
        private final byte[] hashKataSandi;   // SHA-512(kata sandi), 64 byte
        private final BigInteger skalarW;
        private BigInteger kunciPribadi;
        private byte[] pesanSaya;
        private byte[] kunciSesi;             // 64 byte sesudah proses pesan lawan
        private byte[] kunciAes;              // 16 byte
        private long urutKirim = 0;
        private long urutTerima = 0;

        /**
         * @param alice true untuk klien pairing, false untuk server
         * @param namaAlice nama pihak Alice persis seperti di kabel
         * @param namaBob   nama pihak Bob persis seperti di kabel
         * @param kataSandi kata sandi pairing (kode + material TLS)
         */
        public Konteks(boolean alice, byte[] namaAlice, byte[] namaBob, byte[] kataSandi) {
            this.alice = alice;
            this.namaSaya = alice ? namaAlice.clone() : namaBob.clone();
            this.namaLawan = alice ? namaBob.clone() : namaAlice.clone();
            try {
                this.hashKataSandi = MessageDigest.getInstance("SHA-512").digest(kataSandi);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            this.skalarW = dariLittleEndian(reduksiSkalar(hashKataSandi));
        }

        /** Buat pesan SPAKE2 32 byte untuk dikirim ke lawan. */
        public byte[] buatPesan() {
            byte[] acak = new byte[32];
            new SecureRandom().nextBytes(acak);
            return buatPesanDenganKunci(acak);
        }

        /** Sama seperti buatPesan, kunci efemeral ditentukan pemanggil (untuk uji). */
        byte[] buatPesanDenganKunci(byte[] acak32) {
            byte[] k = acak32.clone();
            k[0] &= (byte) 248;
            k[31] &= 127;
            k[31] |= 64;
            kunciPribadi = dariLittleEndian(k);
            Titik buta = kali(alice ? TITIK_M : TITIK_N, skalarW);
            Titik hasil = tambah(kali(DASAR, kunciPribadi), buta);
            pesanSaya = enkode(hasil);
            return pesanSaya.clone();
        }

        /**
         * Proses pesan lawan, turunkan kunci sesi 64 byte dan kunci
         * AES-128-GCM pairing. Melempar bila pesan lawan tidak sah.
         */
        public byte[] prosesPesan(byte[] pesanLawan) throws Exception {
            if (pesanSaya == null) throw new IllegalStateException("buatPesan dulu");
            Titik lawan = dekode(pesanLawan);
            Titik tanpaButa = tambah(lawan,
                    negasi(kali(alice ? TITIK_N : TITIK_M, skalarW)));
            Titik bersama = kali(tanpaButa, kunciPribadi);
            byte[] bersamaEnkode = enkode(bersama);
            if (Arrays.equals(bersamaEnkode, enkode(identitas())))
                throw new Exception("rahasia bersama titik identitas");

            MessageDigest sha = MessageDigest.getInstance("SHA-512");
            byte[] namaA = alice ? namaSaya : namaLawan;
            byte[] namaB = alice ? namaLawan : namaSaya;
            byte[] pesanA = alice ? pesanSaya : pesanLawan;
            byte[] pesanB = alice ? pesanLawan : pesanSaya;
            tambahTranskrip(sha, namaA);
            tambahTranskrip(sha, namaB);
            tambahTranskrip(sha, pesanA);
            tambahTranskrip(sha, pesanB);
            tambahTranskrip(sha, bersamaEnkode);
            tambahTranskrip(sha, hashKataSandi);
            kunciSesi = sha.digest();
            kunciAes = hkdfSha256(kunciSesi, null,
                    "adb pairing_auth aes-128-gcm key".getBytes(StandardCharsets.UTF_8), 16);
            return kunciSesi.clone();
        }

        private static void tambahTranskrip(MessageDigest sha, byte[] data) {
            byte[] panjang = new byte[8];
            long n = data.length;
            for (int i = 0; i < 8; i++) panjang[i] = (byte) (n >> (8 * i));
            sha.update(panjang);
            sha.update(data);
        }

        /** Enkripsi satu muatan pairing (AES-128-GCM, tag 16 byte di ekor). */
        public byte[] enkripsi(byte[] terang) throws Exception {
            if (kunciAes == null) throw new IllegalStateException("prosesPesan dulu");
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(kunciAes, "AES"),
                    new GCMParameterSpec(128, nonce(urutKirim++)));
            return c.doFinal(terang);
        }

        /** Dekripsi satu muatan pairing; melempar bila tag tidak cocok (kode salah). */
        public byte[] dekripsi(byte[] sandi) throws Exception {
            if (kunciAes == null) throw new IllegalStateException("prosesPesan dulu");
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(kunciAes, "AES"),
                    new GCMParameterSpec(128, nonce(urutTerima++)));
            return c.doFinal(sandi);
        }

        private static byte[] nonce(long urut) {
            byte[] n = new byte[12];
            for (int i = 0; i < 8; i++) n[i] = (byte) (urut >> (8 * i));
            return n;
        }
    }

    // ------------------------------------------------------------------ HKDF

    /** HKDF-SHA256 (RFC 5869). Garam null berarti nol sepanjang hash. */
    public static byte[] hkdfSha256(byte[] ikm, byte[] garam, byte[] info, int panjang)
            throws Exception {
        byte[] garamEfektif = garam != null ? garam : new byte[32];
        byte[] prk = hmacSha256(garamEfektif, ikm);
        byte[] hasil = new byte[panjang];
        byte[] t = new byte[0];
        int terisi = 0;
        int penghitung = 1;
        while (terisi < panjang) {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(prk, "HmacSHA256"));
            mac.update(t);
            if (info != null) mac.update(info);
            mac.update((byte) penghitung++);
            t = mac.doFinal();
            int salin = Math.min(t.length, panjang - terisi);
            System.arraycopy(t, 0, hasil, terisi, salin);
            terisi += salin;
        }
        return hasil;
    }

    public static byte[] hmacSha256(byte[] kunci, byte[] data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(kunci, "HmacSHA256"));
        return mac.doFinal(data);
    }

    // --------------------------------------------------------------- PeerInfo

    public static final int UKURAN_PEER_INFO = 8192;
    public static final int PEER_INFO_KUNCI_RSA = 0;

    /** PeerInfo 8192 byte: 1 byte jenis, sisanya data di-nol-kan. */
    public static byte[] buatPeerInfo(int jenis, byte[] data) {
        byte[] hasil = new byte[UKURAN_PEER_INFO];
        hasil[0] = (byte) jenis;
        System.arraycopy(data, 0, hasil, 1, Math.min(data.length, UKURAN_PEER_INFO - 1));
        return hasil;
    }

    /** Isi PeerInfo tanpa nol ekor. */
    public static byte[] isiPeerInfo(byte[] peerInfo) {
        int akhir = peerInfo.length;
        while (akhir > 1 && peerInfo[akhir - 1] == 0) akhir--;
        return Arrays.copyOfRange(peerInfo, 1, akhir);
    }
}
