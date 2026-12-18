package com.pla.manajermandiri.mesin;

import java.util.*;

/**
 * Uji sisa27 lawan alat referensi: masker JB2 dan piksel
 * IW44 fixture nyata (UjiDokumenFixture9/10/11) di-hash
 * FNV-1a 64 dan dibandingkan dengan hash keluaran ddjvu
 * DjVuLibre 3.5.28 untuk berkas yang sama, jadi yang
 * dibuktikan piksel persis, bukan hanya rata-rata.
 * LZFSE melawan encoder referensi, nama fungsi Pages
 * melawan registri TSCE terverifikasi.
 */
final class UjiDokumenSisa27 {
    private UjiDokumenSisa27() {}

    static void jalankan() throws Exception {
        // JB2: Halo 28pt, halaman besar lossless, dan lossy
        // nyata (glyph bervariasi + noise, losslevel 100,
        // jauh lebih kecil dari lossless-nya).
        cekJb2(UjiDokumenFixture9.jb2Halo28pt(), 900, 220,
                20855, "fa3ab523e43d370c", "jb2 halo 28pt");
        cekJb2(UjiDokumenFixture9.jb2BesarLossless(), 850, 1100,
                121886, "3318acd4ce4cbfd5", "jb2 besar lossless");
        cekJb2(UjiDokumenFixture9.jb2LossyNyata(), 850, 1100,
                121084, "ed6d54252f551a39", "jb2 lossy nyata");
        // Kamus bersama Djbz lewat INCL, komentar,
        // non-simbol mutlak, refinement cocok, dan reset
        // konteks bilangan di kamus maupun halaman.
        cekJb2Kamus(UjiDokumenFixture12.jb2KamusBersama(),
                120, 80, 522, "b430c8d47a844aff",
                "jb2 kamus bersama komentar non-simbol");

        // IW44: noise dua chunk, warna 140 irisan, warna
        // tujuh chunk, dan kroma setengah resolusi.
        cekIw44(UjiDokumenFixture9.iw44Noise(), 160, 128,
                "293aab8324d3752e", "iw44 noise 74+10 irisan");
        cekIw44(UjiDokumenFixture10.iw44Warna140(), 200, 150,
                "a8a658368b7037a5", "iw44 warna 140 irisan");
        cekIw44(UjiDokumenFixture11.iw44WarnaMulti(), 200, 150,
                "a8a658368b7037a5", "iw44 warna tujuh chunk");
        cekIw44(UjiDokumenFixture9.iw44KromaSetengah(), 200, 150,
                "63e34a05e26f1dba", "iw44 kroma setengah");
        // Gradien kecil: register tetangga kanan jauh
        // lintasan baris wavelet invers, kurang dari
        // delapan sampel pada skala 16.
        cekIw44(UjiDokumenFixture12.iw44Grad32(), 32, 32,
                "a88d3f417bfa8557", "iw44 gradien 32x32");
        cekIw44(UjiDokumenFixture12.iw44Abu64(), 64, 64,
                "59a35a7d80b9d013", "iw44 abu-abu 64x64");
        cekIw44(UjiDokumenFixture12.iw44Grad64(), 64, 48,
                "f82e97342ae962c2", "iw44 gradien 64x48");

        // LZFSE encoder referensi: bvx2 apa adanya, bvx1
        // kepala tak terkompresi dari payload yang sama.
        String pola = "abcdefghijklmnopqrstuvwxyz0123456789 ";
        String harap = pola.repeat(200);
        byte[] bvx2 = UjiDokumenFixture9.lzfseNyataBvx2();
        byte[] bvx1 = UjiDokumenFixture9.lzfseNyataBvx1();
        UjiMesin.cek(new String(bvx2, 0, 4,
                        java.nio.charset.StandardCharsets.US_ASCII)
                        .equals("bvx2")
                        && harap.equals(new String(
                                MesinDokumenPagesLzfse.buka(bvx2),
                                java.nio.charset.StandardCharsets
                                        .US_ASCII)),
                "lzfse bvx2 encoder nyata byte persis");
        UjiMesin.cek(new String(bvx1, 0, 4,
                        java.nio.charset.StandardCharsets.US_ASCII)
                        .equals("bvx1")
                        && harap.equals(new String(
                                MesinDokumenPagesLzfse.buka(bvx1),
                                java.nio.charset.StandardCharsets
                                        .US_ASCII)),
                "lzfse bvx1 encoder nyata byte persis");

        // Nama fungsi Pages dari registri terverifikasi,
        // termasuk celah registri dan indeks tak dikenal.
        cekFungsi(1, "ABS");
        cekFungsi(15, "AVERAGE");
        cekFungsi(30, "COUNT");
        cekFungsi(168, "SUM");
        cekFungsi(296, "FIND.CASEINSENSITIVE");
        cekFungsi(391, "RSQ");
        cekFungsi(385, "FUNGSI385");
        cekFungsi(999, "FUNGSI999");
    }

    private static void cekFungsi(int indeks, String nama)
            throws Exception {
        UjiMesin.cek(("=" + nama + "(5000; 2)").equals(
                        MesinDokumenPagesRumus.teksRumus(
                                rumusFungsi(indeks))),
                "pages rumus indeks " + indeks + " " + nama);
    }

    private static void cekJb2(byte[] djvu, int lebar, int tinggi,
                               int hitam, String fnv, String nama)
            throws Exception {
        MesinDokumenDjvuJb2.Hasil hasil = null;
        for (Object[] chunk : chunks(djvu))
            if (chunk[0].equals("Sjbz"))
                hasil = MesinDokumenDjvuJb2.dekode(
                        (byte[]) chunk[1], null);
        long h = 0xcbf29ce484222325L;
        if (hasil != null)
            for (boolean b : hasil.masker) {
                h ^= b ? 1 : 0;
                h *= 0x100000001b3L;
            }
        UjiMesin.cek(hasil != null && hasil.lebar == lebar
                        && hasil.tinggi == tinggi
                        && hasil.hitamMasker() == hitam
                        && String.format("%016x", h).equals(fnv),
                nama + " masker identik ddjvu");
    }

    private static void cekJb2Kamus(byte[] djvu, int lebar,
                                    int tinggi, int hitam,
                                    String fnv, String nama)
            throws Exception {
        List<MesinDokumenDjvuJb2.Simbol> kamus = null;
        MesinDokumenDjvuJb2.Hasil hasil = null;
        for (Object[] chunk : chunks(djvu)) {
            if (chunk[0].equals("Djbz"))
                kamus = MesinDokumenDjvuJb2.dekode(
                        (byte[]) chunk[1], null).pustaka;
            else if (chunk[0].equals("Sjbz"))
                hasil = MesinDokumenDjvuJb2.dekode(
                        (byte[]) chunk[1], kamus);
        }
        long h = 0xcbf29ce484222325L;
        if (hasil != null)
            for (boolean b : hasil.masker) {
                h ^= b ? 1 : 0;
                h *= 0x100000001b3L;
            }
        UjiMesin.cek(kamus != null && kamus.size() == 4
                        && hasil != null && hasil.lebar == lebar
                        && hasil.tinggi == tinggi
                        && hasil.hitamMasker() == hitam
                        && String.format("%016x", h).equals(fnv),
                nama + " masker identik ddjvu");
    }

    private static void cekIw44(byte[] djvu, int lebar, int tinggi,
                                String fnv, String nama)
            throws Exception {
        MesinDokumenDjvuIw44 iw = new MesinDokumenDjvuIw44();
        for (Object[] chunk : chunks(djvu))
            if (chunk[0].equals("BG44"))
                iw.makan((byte[]) chunk[1]);
        long h = 0xcbf29ce484222325L;
        for (int argb : iw.argb())
            for (int geser = 16; geser >= 0; geser -= 8) {
                h ^= (argb >> geser) & 255;
                h *= 0x100000001b3L;
            }
        UjiMesin.cek(iw.lebar == lebar && iw.tinggi == tinggi
                        && String.format("%016x", h).equals(fnv),
                nama + " piksel identik ddjvu");
    }

    /** Daftar chunk IFF DjVu (FORM/LIST/PROP ditelusuri). */
    private static List<Object[]> chunks(byte[] d) {
        List<Object[]> hasil = new ArrayList<>();
        jalan(d, 4, d.length, hasil);
        return hasil;
    }

    private static void jalan(byte[] d, int p, int akhir,
                              List<Object[]> hasil) {
        while (p + 8 <= akhir) {
            String id = new String(d, p, 4,
                    java.nio.charset.StandardCharsets.US_ASCII);
            int panjang = ((d[p + 4] & 255) << 24)
                    | ((d[p + 5] & 255) << 16)
                    | ((d[p + 6] & 255) << 8) | (d[p + 7] & 255);
            if (id.equals("FORM") || id.equals("LIST")
                    || id.equals("PROP"))
                jalan(d, p + 12, p + 8 + panjang, hasil);
            else
                hasil.add(new Object[]{id, Arrays.copyOfRange(
                        d, p + 8, p + 8 + panjang)});
            p += 8 + panjang + (panjang & 1);
        }
    }

    /** FormulaArchive AST: 5000, 2, lalu fungsi berindeks. */
    private static byte[] rumusFungsi(int indeks) throws Exception {
        java.io.ByteArrayOutputStream larik =
                new java.io.ByteArrayOutputStream();
        for (double nilai : new double[]{5000, 2}) {
            java.io.ByteArrayOutputStream simpul =
                    new java.io.ByteArrayOutputStream();
            tulisVarintBidang(simpul, 1, 17);
            simpul.write((4 << 3) | 1);
            long bit = Double.doubleToLongBits(nilai);
            for (int i = 0; i < 8; i++)
                simpul.write((int) (bit >>> (8 * i)));
            tulisByteBidang(larik, 1, simpul.toByteArray());
        }
        java.io.ByteArrayOutputStream fungsi =
                new java.io.ByteArrayOutputStream();
        tulisVarintBidang(fungsi, 1, 16);
        tulisVarintBidang(fungsi, 2, indeks);
        tulisVarintBidang(fungsi, 3, 2);
        tulisByteBidang(larik, 1, fungsi.toByteArray());
        java.io.ByteArrayOutputStream formula =
                new java.io.ByteArrayOutputStream();
        tulisByteBidang(formula, 1, larik.toByteArray());
        return formula.toByteArray();
    }

    private static void tulisVarintBidang(
            java.io.ByteArrayOutputStream keluar, int nomor,
            long nilai) throws Exception {
        tulisVarint(keluar, nomor << 3);
        tulisVarint(keluar, nilai);
    }

    private static void tulisByteBidang(
            java.io.ByteArrayOutputStream keluar, int nomor,
            byte[] isi) throws Exception {
        tulisVarint(keluar, (nomor << 3) | 2);
        tulisVarint(keluar, isi.length);
        keluar.write(isi);
    }

    private static void tulisVarint(
            java.io.ByteArrayOutputStream keluar, long nilai) {
        long v = nilai;
        do {
            int b = (int) (v & 127);
            v >>>= 7;
            keluar.write(v == 0 ? b : b | 128);
        } while (v != 0);
    }
}
