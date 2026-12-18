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

/** PDF terkunci: Standard Security R2-R6, buka kata sandi, dekripsi per objek,
 * tulis ulang tanpa enkripsi. Ubah dekripsi PDF hanya di berkas ini. */
public final class MesinPdfDekripsi extends MesinPdfDasar {
    private MesinPdfDekripsi() {}
    static final byte[] BANTALAN = {
            0x28, (byte) 0xBF, 0x4E, 0x5E, 0x4E, 0x75, (byte) 0x8A, 0x41,
            0x64, 0x00, 0x4E, 0x56, (byte) 0xFF, (byte) 0xFA, 0x01, 0x08,
            0x2E, 0x2E, 0x00, (byte) 0xB6, (byte) 0xD0, 0x68, 0x3E, (byte) 0x80,
            0x2F, 0x0C, (byte) 0xA9, (byte) 0xFE, 0x64, 0x53, 0x69, 0x7A};

    /**
     * PDF terkunci sungguhan: trailer (atau kamus xref stream) memuat
     * /Encrypt yang menunjuk kamus enkripsi. Kata "/Encrypt" di dalam
     * isi stream/teks halaman tidak dihitung.
     */
    public static boolean pdfTerkunci(byte[] pdf) {
        if (pdf == null || pdf.length == 0) return false;
        try {
            Map<Integer, Objek> objek = parseObjek(pdf);
            return kamusEnkripsi(pdf, objek) != null;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Buka kata sandi PDF: kembalikan byte PDF tanpa enkripsi yang
     * bisa digambar PdfRenderer dan diekstrak teksnya. PDF tanpa
     * enkripsi dikembalikan apa adanya. Kata sandi pengguna maupun
     * pemilik diterima (persis pembaca lama).
     *
     * @throws SandiSalahException bila kata sandi tidak cocok
     * @throws IOException bila berkas rusak / pengaman bukan Standard
     */
    public static byte[] dekripsiPdf(byte[] pdf, String kataSandi) throws IOException {
        if (pdf == null || pdf.length == 0)
            throw new IOException("Berkas PDF kosong.");
        Map<Integer, Objek> objek = parseObjek(pdf);
        String kamusEnc = kamusEnkripsi(pdf, objek);
        if (kamusEnc == null) return pdf;
        KonteksSandi ctx = bukaKunci(pdf, objek, kamusEnc,
                kataSandi == null ? "" : kataSandi);
        return tulisUlangTanpaEnkripsi(pdf, objek, ctx);
    }

    /** Kamus /Encrypt dari trailer/xref, atau null bila tidak terkunci. */
    static String kamusEnkripsi(byte[] pdf, Map<Integer, Objek> objek) {
        String trailer = kamusTrailer(pdf, objek);
        String dariTrailer = kamusEnkripsiDari(trailer, objek);
        if (dariTrailer != null) return dariTrailer;
        // Hibrida: trailer ada tetapi /Encrypt hanya di xref stream.
        for (Objek o : objek.values())
            if ("XRef".equals(namaDariKamus(o.kamus, "Type"))) {
                String k = kamusEnkripsiDari(o.kamus, objek);
                if (k != null) return k;
            }
        return null;
    }

    static String kamusEnkripsiDari(String kamus, Map<Integer, Objek> objek) {
        if (kamus == null || kamus.isEmpty()) return null;
        int[] ref = refDariKamus(kamus, "Encrypt");
        if (ref != null) {
            Objek o = objek.get(ref[0]);
            return o == null ? "" : o.kamus;
        }
        int idx = kamus.indexOf("/Encrypt");
        if (idx >= 0) {
            int buka = kamus.indexOf("<<", idx);
            if (buka >= 0) return potongKamus(kamus, buka);
        }
        return null;
    }

    /** Elemen pertama /ID trailer (byte), atau kosong. */
    static byte[] idBerkasPdf(byte[] pdf, Map<Integer, Objek> objek) {
        String trailer = kamusTrailer(pdf, objek);
        int idx = trailer.indexOf("/ID");
        if (idx < 0) return new byte[0];
        int i = idx + 3;
        while (i < trailer.length() && trailer.charAt(i) != '<' && trailer.charAt(i) != '(') i++;
        if (i >= trailer.length()) return new byte[0];
        if (trailer.charAt(i) == '(') return bacaStringLiteral(trailer, i, null);
        if (i + 1 < trailer.length() && trailer.charAt(i + 1) == '<') return new byte[0];
        int tutup = trailer.indexOf('>', i);
        return tutup < 0 ? new byte[0] : hexKeByte(trailer.substring(i + 1, tutup));
    }

    // ---------- Standard Security: buka kunci ----------

    static final class KonteksSandi {
        int v, r, panjangKunci; // byte
        byte[] kunciBerkas;
        String saringAliran = "Identity";
        String saringString = "Identity";
        Map<String, String> metodeSaring = new HashMap<>();
        boolean enkripsiMetadata = true;
        int nomorObjekEnkripsi = -1;
    }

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
            byte[] kunciU = sha("SHA-256", sandi, Arrays.copyOfRange(u, 40, 48));
            return aesCbc(kunciU, new byte[16], ue, false, false);
        }
        // Pemilik: hash(sandi + garam validasi O + U[0..48)) == O[0..32)
        byte[] hashO = hashR56(sandi, Arrays.copyOfRange(o, 32, 40),
                Arrays.copyOf(u, 48), r);
        if (Arrays.equals(hashO, Arrays.copyOf(o, 32))) {
            byte[] kunciO = sha("SHA-256", sandi, Arrays.copyOfRange(o, 40, 48),
                    Arrays.copyOf(u, 48));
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
            k = Arrays.copyOf(sha(alg, e), 32);
            putaran++;
            if (putaran >= 64 && (e[e.length - 1] & 0xFF) <= putaran - 32) break;
        }
        return k;
    }

    // ---------- dekripsi per objek & tulis ulang ----------

    static byte[] dekripsiData(byte[] data, Objek o, KonteksSandi ctx,
                                       boolean aliran) throws IOException {
        String namaSaring = aliran ? ctx.saringAliran : ctx.saringString;
        String metode = ctx.metodeSaring.get(namaSaring);
        if (metode == null) metode = ctx.r >= 5 ? "AESV3" : "V2";
        if (metode.equals("None") || namaSaring.equals("Identity")) return data;
        if (metode.equals("V2")) {
            return rc4(kunciObjek(o, ctx, false), data);
        }
        if (metode.equals("AESV2") || metode.equals("AESV3")) {
            // AESV2/AESV3: IV 16 byte di depan + isi kelipatan 16
            // (bantalan PKCS7), jadi minimum 32 byte. String kosong/
            // pendek yang ditinggal polos sebagian penulis diterima
            // apa adanya; yang >= 32 tetapi bukan kelipatan 16 tidak
            // mungkin ciphertext AES — laporkan apa adanya, jangan
            // diteruskan ke cipher jadi pesan yang menyesatkan.
            if (data.length < 32) return data;
            if ((data.length - 16) % 16 != 0)
                throw new IOException("Data " + metode + " objek " + o.nomor
                        + " rusak: " + data.length
                        + " byte, sesudah IV 16 byte sisanya bukan kelipatan 16.");
            byte[] iv = Arrays.copyOf(data, 16);
            byte[] isi = Arrays.copyOfRange(data, 16, data.length);
            byte[] kunci = metode.equals("AESV2")
                    ? kunciObjek(o, ctx, true) : ctx.kunciBerkas;
            return aesCbc(kunci, iv, isi, false, true);
        }
        throw new IOException("Metode enkripsi PDF tidak didukung: " + metode);
    }

    /** Algoritme 3.1: kunci per objek (AESV2 menambah "sAlT"). */
    static byte[] kunciObjek(Objek o, KonteksSandi ctx, boolean aes) {
        ByteArrayOutputStream bahan = new ByteArrayOutputStream();
        tulisByte(bahan, ctx.kunciBerkas);
        tulisByte(bahan, new byte[]{(byte) o.nomor, (byte) (o.nomor >> 8),
                (byte) (o.nomor >> 16), (byte) o.generasi, (byte) (o.generasi >> 8)});
        if (aes) tulisByte(bahan, "sAlT".getBytes(StandardCharsets.US_ASCII));
        return Arrays.copyOf(md5(bahan.toByteArray()),
                Math.min(ctx.panjangKunci + 5, 16));
    }

    /**
     * Dekripsi string-string di kamus objek (di luar aliran), per
     * objek dengan kunci objeknya. Yang didekripsi hanya string
     * sungguhan — literal "(...)" dan hex "<...>" satu kurung sudut.
     * Pembatas kamus "<<"/">>" bukan string: "<" kedua dari "<<"
     * diikuti spasi/nama, dan memperlakukannya sebagai awal string
     * hex membuat seluruh isi kamus sampai ">" pertama ter-hex-decode
     * jadi byte sampah lalu gagal AES (bukan kelipatan 16) atau,
     * untuk kamus pendek/RC4, diam-diam merusak kamus. Komentar "%"
     * sampai akhir baris juga bukan string. String di kamus
     * enkripsi tidak sampai ke sini (objeknya dibuang di
     * tulisUlangTanpaEnkripsi), /ID trailer tidak pernah diproses,
     * dan /Contents tanda tangan tidak terenkripsi (spesifikasi).
     */
    private static String dekripsiStringKamus(String kamus, Objek o, KonteksSandi ctx)
            throws IOException {
        boolean tandaTangan = kamus.contains("/ByteRange");
        StringBuilder hasil = new StringBuilder(kamus.length());
        String namaTerakhir = "";
        int i = 0;
        while (i < kamus.length()) {
            char c = kamus.charAt(i);
            char d = i + 1 < kamus.length() ? kamus.charAt(i + 1) : '\0';
            if (c == '<' && d == '<') {
                hasil.append("<<");
                namaTerakhir = "";
                i += 2;
            } else if (c == '>' && d == '>') {
                hasil.append(">>");
                namaTerakhir = "";
                i += 2;
            } else if (c == '%') {
                int akhirBaris = i;
                while (akhirBaris < kamus.length()
                        && kamus.charAt(akhirBaris) != '\n'
                        && kamus.charAt(akhirBaris) != '\r') akhirBaris++;
                hasil.append(kamus, i, akhirBaris);
                namaTerakhir = "";
                i = akhirBaris;
            } else if (c == '/') {
                int j = i + 1;
                while (j < kamus.length()
                        && !Character.isWhitespace(kamus.charAt(j))
                        && "/<>[](){}%".indexOf(kamus.charAt(j)) < 0) j++;
                namaTerakhir = kamus.substring(i + 1, j);
                hasil.append(kamus, i, j);
                i = j;
            } else if (c == '(') {
                int[] akhir = new int[1];
                byte[] mentah = bacaStringLiteral(kamus, i, akhir);
                if (tandaTangan && namaTerakhir.equals("Contents")) {
                    hasil.append(kamus, i, akhir[0]);
                } else {
                    hasil.append('<')
                            .append(byteKeHex(dekripsiData(mentah, o, ctx, false)))
                            .append('>');
                }
                namaTerakhir = "";
                i = akhir[0];
            } else if (c == '<') {
                int tutup = kamus.indexOf('>', i);
                if (tutup < 0) { hasil.append(kamus.substring(i)); break; }
                byte[] mentah = hexKeByte(kamus.substring(i + 1, tutup));
                if (tandaTangan && namaTerakhir.equals("Contents")) {
                    hasil.append(kamus, i, tutup + 1);
                } else {
                    hasil.append('<')
                            .append(byteKeHex(dekripsiData(mentah, o, ctx, false)))
                            .append('>');
                }
                namaTerakhir = "";
                i = tutup + 1;
            } else {
                hasil.append(c);
                if (!Character.isWhitespace(c)) namaTerakhir = "";
                i++;
            }
        }
        return hasil.toString();
    }

    static byte[] tulisUlangTanpaEnkripsi(byte[] pdf,
                                                  Map<Integer, Objek> objek,
                                                  KonteksSandi ctx)
            throws IOException {
        // Kembangkan object stream sesudah aliran didekripsi: string di
        // dalamnya tidak terenkripsi sendiri-sendiri.
        Map<Integer, Objek> keluar = new TreeMap<>();
        for (Objek o : objek.values()) {
            if (o.nomor == ctx.nomorObjekEnkripsi) continue;
            if ("XRef".equals(namaDariKamus(o.kamus, "Type"))) continue;
            Objek baru = new Objek();
            baru.nomor = o.nomor;
            baru.generasi = o.generasi;
            baru.kamus = dekripsiStringKamus(o.kamus, o, ctx);
            baru.adaAliran = o.adaAliran;
            if (o.adaAliran) {
                boolean metadataPolos = !ctx.enkripsiMetadata
                        && "Metadata".equals(namaDariKamus(o.kamus, "Type"));
                baru.aliran = metadataPolos ? o.aliran
                        : dekripsiData(o.aliran, o, ctx, true);
            }
            keluar.put(baru.nomor, baru);
        }
        kembangkanObjStm(keluar);

        String trailer = kamusTrailer(pdf, objek);
        int[] root = refDariKamus(trailer, "Root");
        if (root == null) {
            for (Objek o : keluar.values())
                if ("Catalog".equals(namaDariKamus(o.kamus, "Type"))) {
                    root = new int[]{o.nomor, o.generasi};
                    break;
                }
        }
        int[] info = refDariKamus(trailer, "Info");

        ByteArrayOutputStream hasil = new ByteArrayOutputStream();
        String kepala = new String(pdf, 0, Math.min(16, pdf.length),
                StandardCharsets.ISO_8859_1);
        String versi = kepala.startsWith("%PDF-") && kepala.length() >= 8
                ? kepala.substring(0, 8) : "%PDF-1.7";
        tulisByte(hasil, (versi + "\n%\u00E2\u00E3\u00CF\u00D3\n")
                .getBytes(StandardCharsets.ISO_8859_1));
        int maks = 0;
        Map<Integer, Integer> offset = new HashMap<>();
        for (Objek o : keluar.values()) {
            maks = Math.max(maks, o.nomor);
            offset.put(o.nomor, hasil.size());
            tulisByte(hasil, (o.nomor + " " + o.generasi + " obj\n")
                    .getBytes(StandardCharsets.US_ASCII));
            String kamus = o.kamus.trim();
            if (kamus.isEmpty()) kamus = "<< >>";
            if (o.adaAliran) {
                kamus = aturPanjangAliran(kamus, o.aliran.length);
                tulisByte(hasil, kamus.getBytes(StandardCharsets.ISO_8859_1));
                tulisByte(hasil, "\nstream\n".getBytes(StandardCharsets.US_ASCII));
                tulisByte(hasil, o.aliran);
                tulisByte(hasil, "\nendstream".getBytes(StandardCharsets.US_ASCII));
            } else {
                tulisByte(hasil, kamus.getBytes(StandardCharsets.ISO_8859_1));
            }
            tulisByte(hasil, "\nendobj\n".getBytes(StandardCharsets.US_ASCII));
        }
        int xref = hasil.size();
        StringBuilder ekor = new StringBuilder();
        ekor.append("xref\n0 ").append(maks + 1).append('\n');
        ekor.append("0000000000 65535 f \n");
        for (int i = 1; i <= maks; i++) {
            Integer off = offset.get(i);
            if (off == null) ekor.append("0000000000 65535 f \n");
            else ekor.append(String.format(Locale.US, "%010d 00000 n \n", off));
        }
        ekor.append("trailer\n<< /Size ").append(maks + 1);
        if (root != null) ekor.append(" /Root ").append(root[0]).append(' ')
                .append(root[1]).append(" R");
        if (info != null && keluar.containsKey(info[0]))
            ekor.append(" /Info ").append(info[0]).append(' ')
                    .append(info[1]).append(" R");
        byte[] id = idBerkasPdf(pdf, objek);
        if (id.length > 0)
            ekor.append(" /ID [<").append(byteKeHex(id)).append("><")
                    .append(byteKeHex(id)).append(">]");
        ekor.append(" >>\nstartxref\n").append(xref).append("\n%%EOF");
        tulisByte(hasil, ekor.toString().getBytes(StandardCharsets.US_ASCII));
        return hasil.toByteArray();
    }

    static String aturPanjangAliran(String kamus, int panjang) {
        Matcher m = Pattern.compile("/Length\\s+\\d+(\\s+\\d+\\s+R)?").matcher(kamus);
        if (m.find()) return m.replaceFirst("/Length " + panjang);
        int tutup = kamus.lastIndexOf(">>");
        if (tutup < 0) return "<< /Length " + panjang + " >>";
        return kamus.substring(0, tutup) + " /Length " + panjang + " >>"
                + kamus.substring(tutup + 2);
    }

    // ---------- primitif kripto ----------

    /** RC4 ditulis sendiri. */
    static byte[] rc4(byte[] kunci, byte[] data) {
        int[] s = new int[256];
        for (int i = 0; i < 256; i++) s[i] = i;
        int j = 0;
        for (int i = 0; i < 256; i++) {
            j = (j + s[i] + (kunci[i % kunci.length] & 0xFF)) & 0xFF;
            int t = s[i]; s[i] = s[j]; s[j] = t;
        }
        byte[] hasil = new byte[data.length];
        int a = 0, b = 0;
        for (int n = 0; n < data.length; n++) {
            a = (a + 1) & 0xFF;
            b = (b + s[a]) & 0xFF;
            int t = s[a]; s[a] = s[b]; s[b] = t;
            hasil[n] = (byte) (data[n] ^ s[(s[a] + s[b]) & 0xFF]);
        }
        return hasil;
    }

    static byte[] md5(byte[] data) {
        try {
            return MessageDigest.getInstance("MD5").digest(data);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static byte[] sha(String alg, byte[]... bagian) {
        try {
            MessageDigest md = MessageDigest.getInstance(alg);
            for (byte[] b : bagian) md.update(b);
            return md.digest();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /** AES-CBC platform; bantalan PKCS7 bila diminta. */
    static byte[] aesCbc(byte[] kunci, byte[] iv, byte[] data,
                         boolean enkripsi, boolean bantalan) throws IOException {
        try {
            Cipher cipher = Cipher.getInstance(
                    bantalan ? "AES/CBC/PKCS5Padding" : "AES/CBC/NoPadding");
            cipher.init(enkripsi ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE,
                    new SecretKeySpec(kunci, "AES"), new IvParameterSpec(iv));
            return cipher.doFinal(data);
        } catch (Exception e) {
            throw new IOException("AES gagal: " + e.getMessage());
        }
    }
}
