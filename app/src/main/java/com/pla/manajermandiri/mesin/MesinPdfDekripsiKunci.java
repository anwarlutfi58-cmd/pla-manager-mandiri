package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Bagian MesinPdfDekripsi: membuka kunci kata sandi PDF R2 sampai R6.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinPdfDekripsi, bukan kelas tersendiri. */
abstract class MesinPdfDekripsiKunci extends MesinPdfDekripsiKripto {

    static KonteksSandi bukaKunci(byte[] pdf, Map<Integer, Objek> objek,
                                          String kamusEnc, String kataSandi)
            throws IOException {
        String saring = namaDariKamus(kamusEnc, "Filter");
        if (!saring.isEmpty() && !saring.equals("Standard"))
            throw new IOException("Pengaman PDF ini bukan kata sandi standar.");
        KonteksSandi ctx = new KonteksSandi();
        ctx.v = intDariKamus(kamusEnc, "V", 0);
        ctx.r = intDariKamus(kamusEnc, "R", 0);
        // String di kamus enkripsi sendiri (/O /U /OE /UE /Perms)
        // tidak terenkripsi dan tidak boleh didekripsi: catat nomor
        // objeknya dari trailer maupun kamus xref stream (hibrida),
        // supaya tulisUlang membuang objek itu apa adanya.
        int[] refEnc = refDariKamus(kamusTrailer(pdf, objek), "Encrypt");
        if (refEnc == null)
            for (Objek o : objek.values())
                if ("XRef".equals(namaDariKamus(o.kamus, "Type"))) {
                    refEnc = refDariKamus(o.kamus, "Encrypt");
                    if (refEnc != null) break;
                }
        if (refEnc != null) ctx.nomorObjekEnkripsi = refEnc[0];
        byte[] id = idBerkasPdf(pdf, objek);
        byte[] o = stringDariKamus(kamusEnc, "O");
        byte[] u = stringDariKamus(kamusEnc, "U");
        if (o == null || u == null)
            throw new IOException("Kamus enkripsi PDF tidak lengkap.");

        if (ctx.r >= 5) {
            ctx.panjangKunci = 32;
            ctx.kunciBerkas = bukaKunciR56(kamusEnc, o, u, kataSandi, ctx.r);
            ctx.saringAliran = namaDariKamus(kamusEnc, "StmF");
            ctx.saringString = namaDariKamus(kamusEnc, "StrF");
            if (ctx.saringAliran.isEmpty()) ctx.saringAliran = "StdCF";
            if (ctx.saringString.isEmpty()) ctx.saringString = "StdCF";
            bacaSaringKriptografi(kamusEnc, ctx);
            return ctx;
        }
        if (ctx.r < 2 || ctx.r > 4)
            throw new IOException("Revisi pengaman PDF tidak didukung: R" + ctx.r);
        int bit = intDariKamus(kamusEnc, "Length", 40);
        ctx.panjangKunci = ctx.v >= 2 ? Math.max(5, Math.min(16, bit / 8)) : 5;
        int izin = intDariKamus(kamusEnc, "P", 0);
        ctx.enkripsiMetadata = !kamusEnc.contains("/EncryptMetadata")
                || !Pattern.compile("/EncryptMetadata\\s+false").matcher(kamusEnc).find();

        byte[] sandiByte = kataSandi.getBytes(StandardCharsets.ISO_8859_1);
        // Coba sebagai kata sandi pengguna.
        byte[] kunci = kunciBerkasR34(bantal(sandiByte), o, izin, id, ctx);
        if (!cocokU(kunci, u, id, ctx.r)) {
            // Coba sebagai kata sandi pemilik: turunkan kata sandi
            // pengguna dari /O, lalu turunkan kunci berkas darinya.
            byte[] sandiPengguna = sandiPenggunaDariO(sandiByte, o, ctx);
            kunci = kunciBerkasR34(sandiPengguna, o, izin, id, ctx);
            if (!cocokU(kunci, u, id, ctx.r))
                throw new MesinBerkas.SandiSalahException("Kata sandi salah.");
        }
        ctx.kunciBerkas = kunci;
        if (ctx.v >= 4) {
            ctx.saringAliran = namaDariKamus(kamusEnc, "StmF");
            ctx.saringString = namaDariKamus(kamusEnc, "StrF");
            if (ctx.saringAliran.isEmpty()) ctx.saringAliran = "Identity";
            if (ctx.saringString.isEmpty()) ctx.saringString = "Identity";
            bacaSaringKriptografi(kamusEnc, ctx);
        } else {
            ctx.saringAliran = "StdCF";
            ctx.saringString = "StdCF";
            ctx.metodeSaring.put("StdCF", "V2");
        }
        return ctx;
    }

    static void bacaSaringKriptografi(String kamusEnc, KonteksSandi ctx) {
        int idx = kamusEnc.indexOf("/CF");
        if (idx < 0) return;
        int buka = kamusEnc.indexOf("<<", idx);
        if (buka < 0) return;
        String cf = potongKamus(kamusEnc, buka);
        Matcher m = Pattern.compile("/([A-Za-z0-9_.\\-]+)\\s*<<").matcher(cf);
        while (m.find()) {
            String nama = m.group(1);
            String isi = potongKamus(cf, m.end() - 2);
            String cfm = namaDariKamus(isi, "CFM");
            if (!cfm.isEmpty()) ctx.metodeSaring.put(nama, cfm);
        }
        ctx.metodeSaring.put("Identity", "None");
    }

    static byte[] bantal(byte[] sandi) {
        byte[] hasil = new byte[32];
        int ambil = Math.min(32, sandi.length);
        System.arraycopy(sandi, 0, hasil, 0, ambil);
        if (ambil < 32) System.arraycopy(BANTALAN, 0, hasil, ambil, 32 - ambil);
        return hasil;
    }

    /** Algoritme 3.2: kunci enkripsi berkas R2-R4. */
    static byte[] kunciBerkasR34(byte[] sandiTerbantal, byte[] o, int izin,
                                         byte[] id, KonteksSandi ctx) {
        ByteArrayOutputStream bahan = new ByteArrayOutputStream();
        tulisByte(bahan, sandiTerbantal);
        tulisByte(bahan, o);
        tulisByte(bahan, new byte[]{(byte) izin, (byte) (izin >> 8),
                (byte) (izin >> 16), (byte) (izin >> 24)});
        tulisByte(bahan, id);
        if (ctx.r >= 4 && !ctx.enkripsiMetadata)
            tulisByte(bahan, new byte[]{(byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF});
        byte[] ringkas = md5(bahan.toByteArray());
        if (ctx.r >= 3)
            for (int i = 0; i < 50; i++)
                ringkas = md5(Arrays.copyOf(ringkas, ctx.panjangKunci));
        return Arrays.copyOf(ringkas, ctx.panjangKunci);
    }

    /** Periksa /U terhadap kunci berkas calon (Algoritme 3.4/3.5). */
    static boolean cocokU(byte[] kunci, byte[] u, byte[] id, int r) {
        if (u.length < 32) return false;
        if (r == 2) return Arrays.equals(rc4(kunci, BANTALAN), Arrays.copyOf(u, 32));
        ByteArrayOutputStream bahan = new ByteArrayOutputStream();
        tulisByte(bahan, BANTALAN);
        tulisByte(bahan, id);
        byte[] data = md5(bahan.toByteArray());
        for (int i = 0; i <= 19; i++) data = rc4(xorKunci(kunci, i), data);
        return Arrays.equals(data, Arrays.copyOf(u, 16));
    }

    /** Algoritme 3.3 terbalik: kata sandi pemilik -> sandi pengguna terbantal. */
    static byte[] sandiPenggunaDariO(byte[] sandiPemilik, byte[] o,
                                             KonteksSandi ctx) {
        byte[] ringkas = md5(bantal(sandiPemilik));
        if (ctx.r >= 3)
            for (int i = 0; i < 50; i++) ringkas = md5(ringkas);
        byte[] kunciPemilik = Arrays.copyOf(ringkas, ctx.panjangKunci);
        byte[] data = Arrays.copyOf(o, Math.min(32, o.length));
        if (ctx.r == 2) return rc4(kunciPemilik, data);
        for (int i = 19; i >= 0; i--) data = rc4(xorKunci(kunciPemilik, i), data);
        return data;
    }

    static byte[] xorKunci(byte[] kunci, int nilai) {
        byte[] hasil = new byte[kunci.length];
        for (int i = 0; i < kunci.length; i++) hasil[i] = (byte) (kunci[i] ^ nilai);
        return hasil;
    }

    /** R5/R6 (AES-256): periksa /U lalu /O, turunkan kunci berkas. */
    static byte[] bukaKunciR56(String kamusEnc, byte[] o, byte[] u,
                                       String kataSandi, int r) throws IOException {
        byte[] ue = stringDariKamus(kamusEnc, "UE");
        byte[] oe = stringDariKamus(kamusEnc, "OE");
        if (u.length < 48 || o.length < 48 || ue == null || oe == null)
            throw new IOException("Kamus enkripsi AES-256 tidak lengkap.");
        byte[] sandi = kataSandi.getBytes(StandardCharsets.UTF_8);
        if (sandi.length > 127) sandi = Arrays.copyOf(sandi, 127);
        // Pengguna: hash(sandi + garam validasi U) == U[0..32)
        byte[] hashU = hashR56(sandi, Arrays.copyOfRange(u, 32, 40), null, r);
        if (Arrays.equals(hashU, Arrays.copyOf(u, 32))) {
            byte[] kunciU = hashR56(sandi, Arrays.copyOfRange(u, 40, 48), null, r);
            return aesCbc(kunciU, new byte[16], ue, false, false);
        }
        // Pemilik: hash(sandi + garam validasi O + U[0..48)) == O[0..32)
        byte[] hashO = hashR56(sandi, Arrays.copyOfRange(o, 32, 40),
                Arrays.copyOf(u, 48), r);
        if (Arrays.equals(hashO, Arrays.copyOf(o, 32))) {
            byte[] kunciO = hashR56(sandi, Arrays.copyOfRange(o, 40, 48),
                    Arrays.copyOf(u, 48), r);
            return aesCbc(kunciO, new byte[16], oe, false, false);
        }
        throw new MesinBerkas.SandiSalahException("Kata sandi salah.");
    }

    static byte[] hashR56(byte[] sandi, byte[] garam, byte[] kunciPengguna, int r)
            throws IOException {
        if (r == 5)
            return kunciPengguna == null
                    ? sha("SHA-256", sandi, garam)
                    : sha("SHA-256", sandi, garam, kunciPengguna);
        // R6 Algoritme 2.B: putaran hash + AES-128 sampai syarat berhenti.
        byte[] k = kunciPengguna == null
                ? sha("SHA-256", sandi, garam)
                : sha("SHA-256", sandi, garam, kunciPengguna);
        byte[] ekor = kunciPengguna == null ? new byte[0] : kunciPengguna;
        int putaran = 0;
        while (true) {
            ByteArrayOutputStream satu = new ByteArrayOutputStream();
            tulisByte(satu, sandi);
            tulisByte(satu, k);
            tulisByte(satu, ekor);
            byte[] k1Bahan = satu.toByteArray();
            byte[] k1 = new byte[k1Bahan.length * 64];
            for (int i = 0; i < 64; i++)
                System.arraycopy(k1Bahan, 0, k1, i * k1Bahan.length, k1Bahan.length);
            byte[] e = aesCbc(Arrays.copyOf(k, 16), Arrays.copyOfRange(k, 16, 32),
                    k1, true, false);
            int jumlah = 0;
            for (int i = 0; i < 16; i++) jumlah += e[i] & 0xFF;
            String alg = jumlah % 3 == 0 ? "SHA-256"
                    : jumlah % 3 == 1 ? "SHA-384" : "SHA-512";
            // K utuh hasil hash (32/48/64 byte) dipakai putaran
            // berikutnya; pemotongan 32 hanya di hasil akhir.
            k = sha(alg, e);
            putaran++;
            if (putaran >= 64 && (e[e.length - 1] & 0xFF) <= putaran - 32) break;
        }
        return Arrays.copyOf(k, 32);
    }
}
