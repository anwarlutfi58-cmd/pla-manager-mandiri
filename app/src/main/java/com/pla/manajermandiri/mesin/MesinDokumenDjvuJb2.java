package com.pla.manajermandiri.mesin;

import java.util.*;

/**
 * Dekoder JB2 (Sjbz/Djbz) tulisan sendiri menurut spesifikasi
 * DjVu v3 Appendix 2: pengkode bilangan pohon keputusan
 * (keputusan terpaksa tetap menelusuri pohon tanpa dikodekan),
 * bitmap langsung templat 10 piksel, refinement templat
 * 4 piksel kini + 7 piksel cocok, penempatan tanda baris
 * baru/baris sama, kamus bersama, komentar, dan reset
 * konteks bilangan. Semua piksel berasal dari aliran JB2;
 * tidak ada bentuk karangan.
 */
final class MesinDokumenDjvuJb2 {
    private MesinDokumenDjvuJb2() {}

    static final class Simbol {
        final int lebar, tinggi;
        final boolean[] piksel; // baris atas ke bawah, true = hitam
        Simbol(int lebar, int tinggi, boolean[] piksel) {
            this.lebar = lebar; this.tinggi = tinggi; this.piksel = piksel;
        }
        boolean pada(int x, int y) {
            return x >= 0 && y >= 0 && x < lebar && y < tinggi
                    && piksel[y * lebar + x];
        }
        int hitam() {
            int n = 0;
            for (boolean b : piksel) if (b) n++;
            return n;
        }
    }

    static final class Tanda {
        final int x, y; // kiri-atas pada halaman
        final Simbol simbol;
        Tanda(int x, int y, Simbol simbol) {
            this.x = x; this.y = y; this.simbol = simbol;
        }
    }

    static final class Hasil {
        int lebar, tinggi;
        final List<Tanda> tanda = new ArrayList<>();
        final List<Simbol> pustaka = new ArrayList<>();
        boolean[] masker = new boolean[0];
        int hitamMasker() {
            int n = 0;
            for (boolean b : masker) if (b) n++;
            return n;
        }
    }

    // Jenis bilangan JB2; tiap jenis pohon konteksnya sendiri.
    private static final int J_REKAMAN = 0, J_UKURAN_GAMBAR = 1,
            J_UKURAN_KAMUS = 2, J_PANJANG_KOMENTAR = 3,
            J_OKTET_KOMENTAR = 4, J_INDEKS_COCOK = 5,
            J_LEBAR_SIMBOL = 6, J_TINGGI_SIMBOL = 7,
            J_SELISIH_LEBAR = 8, J_SELISIH_TINGGI = 9,
            J_KOLOM_BARU = 10, J_BARIS_BARU = 11,
            J_KOLOM_SAMA = 12, J_BARIS_SAMA = 13,
            J_KOLOM_MUTLAK = 14, J_BARIS_MUTLAK = 15,
            JUMLAH_JENIS = 16;
    private static final int CTX_LANGSUNG = 0;          // 1024
    private static final int CTX_REFINEMENT = 1024;     // 2048
    private static final int CTX_BENDERA_REFINEMENT = 3072;
    private static final int CTX_BENDERA_OFFSET = 3073;
    private static final int CTX_BILANGAN_AWAL = 3074;
    private static final int BATAS = 262142;

    /** Pohon konteks satu jenis bilangan; simpul dibuat seperlunya. */
    private static final class Pohon {
        final List<int[]> anak = new ArrayList<>(); // [kiri,kanan,ctx]
        Pohon(int ctxAkar) { anak.add(new int[]{-1, -1, ctxAkar}); }
    }

    private static final class Dekoder {
        final MesinBzz.Zp zp;
        final Pohon[] pohon = new Pohon[JUMLAH_JENIS];
        int ctxBerikut = CTX_BILANGAN_AWAL;

        Dekoder(byte[] data) {
            zp = new MesinBzz.Zp(data, 1 << 18);
            for (int i = 0; i < JUMLAH_JENIS; i++)
                pohon[i] = new Pohon(ctxBerikut++);
        }

        void resetBilangan() {
            zp.aturUlangKonteks(CTX_BILANGAN_AWAL, ctxBerikut);
            ctxBerikut = CTX_BILANGAN_AWAL;
            for (int i = 0; i < JUMLAH_JENIS; i++)
                pohon[i] = new Pohon(ctxBerikut++);
        }

        /**
         * Bilangan JB2: fase tanda (cutoff 0), fase rentang
         * (cutoff 1,3,7,...), fase bit eksak (cutoff tengah).
         * Keputusan bernilai benar bila nilai >= cutoff.
         * Keputusan yang dipaksa batas tetap menelusuri pohon.
         */
        int bilangan(int rendah, int tinggi, int jenis) throws Exception {
            int cutoff = 0, fase = 1, rentang = Integer.MAX_VALUE;
            boolean negatif = false, keputusan = false;
            Pohon p = pohon[jenis];
            int simpul = 0;
            while (rentang != 1) {
                if (rendah >= cutoff) keputusan = true;
                else if (tinggi < cutoff) keputusan = false;
                else keputusan = zp.dekode(p.anak.get(simpul)[2]) != 0;
                int sisi = keputusan ? 1 : 0;
                int[] s = p.anak.get(simpul);
                if (s[sisi] < 0) {
                    if (ctxBerikut >= zp.konteks.length)
                        throw new Exception("konteks bilangan JB2 habis");
                    s[sisi] = p.anak.size();
                    p.anak.add(new int[]{-1, -1, ctxBerikut++});
                }
                simpul = s[sisi];
                if (fase == 1) {
                    negatif = !keputusan;
                    if (negatif) {
                        int t = -rendah - 1;
                        rendah = -tinggi - 1;
                        tinggi = t;
                    }
                    fase = 2;
                    cutoff = 1;
                } else if (fase == 2) {
                    if (!keputusan) {
                        fase = 3;
                        rentang = (cutoff + 1) / 2;
                        if (rentang <= 1) break;
                        cutoff -= rentang / 2;
                    } else {
                        cutoff = cutoff * 2 + 1;
                        if (cutoff > (1 << 20))
                            throw new Exception("bilangan JB2 terlalu besar");
                    }
                } else {
                    rentang /= 2;
                    if (rentang <= 1) break;
                    cutoff += keputusan ? rentang / 2 : -rentang / 2;
                }
            }
            int nilai = cutoff - 1 + (fase == 3 && keputusan ? 1 : 0);
            return negatif ? -nilai - 1 : nilai;
        }

        Simbol bitmapLangsung(int w, int h) {
            boolean[] piksel = new boolean[w * h];
            // Templat 10 piksel, urutan raster, bit pertama MSB.
            int[][] t = {{-1,-2},{0,-2},{1,-2},{-2,-1},{-1,-1},
                    {0,-1},{1,-1},{2,-1},{-2,0},{-1,0}};
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int ctx = 0;
                    for (int[] d : t) {
                        int px = x + d[0], py = y + d[1];
                        ctx = (ctx << 1) | (px >= 0 && py >= 0 && px < w && py < h
                                && piksel[py * w + px] ? 1 : 0);
                    }
                    piksel[y * w + x] =
                            zp.dekode(CTX_LANGSUNG + ctx) != 0;
                }
            }
            return new Simbol(w, h, piksel);
        }

        Simbol bitmapRefinement(int w, int h, Simbol cocok) {
            boolean[] piksel = new boolean[w * h];
            // Penyelarasan pusat geometris: kolom tengah kiri,
            // baris tengah bawah bila ukurannya genap.
            int ox = (cocok.lebar - 1) / 2 - (w - 1) / 2;
            int oy = cocok.tinggi / 2 - h / 2;
            int[][] kini = {{-1,-1},{0,-1},{1,-1},{-1,0}};
            // Tujuh piksel cocok: satu di atas P, tiga sebaris
            // dengan P (P sendiri di tengah), tiga di bawahnya;
            // terbukti pada fixture cjb2 nyata lawan ddjvu.
            int[][] pas = {{0,-1},{-1,0},{0,0},{1,0},
                    {-1,1},{0,1},{1,1}};
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int ctx = 0;
                    for (int[] d : kini) {
                        int px = x + d[0], py = y + d[1];
                        ctx = (ctx << 1) | (px >= 0 && py >= 0 && px < w && py < h
                                && piksel[py * w + px] ? 1 : 0);
                    }
                    for (int[] d : pas)
                        ctx = (ctx << 1) | (cocok.pada(
                                x + ox + d[0], y + oy + d[1]) ? 1 : 0);
                    piksel[y * w + x] =
                            zp.dekode(CTX_REFINEMENT + ctx) != 0;
                }
            }
            return new Simbol(w, h, piksel);
        }
    }

    private static Simbol pangkas(Simbol s) {
        int x0 = s.lebar, x1 = -1, y0 = s.tinggi, y1 = -1;
        for (int y = 0; y < s.tinggi; y++)
            for (int x = 0; x < s.lebar; x++)
                if (s.pada(x, y)) {
                    x0 = Math.min(x0, x); x1 = Math.max(x1, x);
                    y0 = Math.min(y0, y); y1 = Math.max(y1, y);
                }
        if (x1 < 0) return new Simbol(0, 0, new boolean[0]);
        int w = x1 - x0 + 1, h = y1 - y0 + 1;
        boolean[] piksel = new boolean[w * h];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                piksel[y * w + x] = s.pada(x0 + x, y0 + y);
        return new Simbol(w, h, piksel);
    }

    static Hasil dekode(byte[] data, List<Simbol> kamusBersama)
            throws Exception {
        Dekoder d = new Dekoder(data);
        Hasil hasil = new Hasil();
        // Kamus bersama hanya dipakai bila rekaman 9 sebelum
        // mulai mengumumkan jumlah simbol warisan; tanpa itu
        // pustaka mulai kosong seperti aliran JB2 biasa.
        List<Simbol> warisan = kamusBersama == null
                ? Collections.emptyList() : kamusBersama;
        boolean mulai = false;
        long batasTanda = 2_000_000L;
        long batasPustaka = 2_000_000L;
        int kiriPertama = 0, bawahPertama = 0, kananSebelumnya = 0;
        List<Integer> bawahBaris = new ArrayList<>();
        for (int rekaman = 0; rekaman < 2_000_000; rekaman++) {
            int jenis = d.bilangan(0, 11, J_REKAMAN);
            if (jenis == 11) break;
            if (jenis == 0) {
                if (mulai)
                    throw new Exception("rekaman mulai JB2 kedua");
                mulai = true;
                hasil.lebar = d.bilangan(0, BATAS, J_UKURAN_GAMBAR);
                hasil.tinggi = d.bilangan(0, BATAS, J_UKURAN_GAMBAR);
                if (hasil.lebar < 0 || hasil.tinggi < 0
                        || (long) hasil.lebar * hasil.tinggi
                        > 256L * 1024 * 1024)
                    throw new Exception("ukuran gambar JB2 tidak wajar");
                d.zp.dekode(CTX_BENDERA_REFINEMENT);
                long luas = (long) hasil.lebar * hasil.tinggi;
                // Pagar kewajaran aliran desinkronisasi: tanda
                // tidak perlu melebihi luas halaman ditambah
                // kelonggaran, pustaka dibatasi serupa. Ini
                // mencegah loop jutaan rekaman menghabiskan
                // memori; aliran sah biasa jauh di bawahnya.
                batasTanda = Math.max(1024L, luas + 1024L);
                batasPustaka = Math.max(10000L, luas + 1024L);
                hasil.masker = new boolean[hasil.lebar * hasil.tinggi];
                kiriPertama = 0;
                bawahPertama = hasil.tinggi;
                kananSebelumnya = 0;
                bawahBaris.clear();
                continue;
            }
            if (jenis == 9) {
                if (!mulai) {
                    int perlu = d.bilangan(0, BATAS, J_UKURAN_KAMUS);
                    if (perlu > warisan.size())
                        throw new Exception("kamus bersama JB2 perlu "
                                + perlu + " simbol, tersedia "
                                + warisan.size());
                    hasil.pustaka.clear();
                    hasil.pustaka.addAll(warisan.subList(0, perlu));
                } else {
                    d.resetBilangan();
                }
                continue;
            }
            if (jenis == 10) {
                int panjang = d.bilangan(0, BATAS, J_PANJANG_KOMENTAR);
                if (panjang < 0 || panjang > 1_000_000)
                    throw new Exception("komentar JB2 terlalu panjang");
                for (int i = 0; i < panjang; i++)
                    d.bilangan(0, 255, J_OKTET_KOMENTAR);
                continue;
            }
            if (!mulai)
                throw new Exception("rekaman JB2 sebelum mulai data");
            Simbol cocok = null;
            if (jenis >= 4 && jenis <= 7) {
                int indeks = d.bilangan(0, Math.max(0, hasil.pustaka.size() - 1), J_INDEKS_COCOK);
                if (indeks < 0 || indeks >= hasil.pustaka.size())
                    throw new Exception("indeks simbol cocok JB2 "
                            + indeks + " di luar pustaka "
                            + hasil.pustaka.size());
                cocok = hasil.pustaka.get(indeks);
            }
            int w, h;
            if (jenis == 1 || jenis == 2 || jenis == 3 || jenis == 8) {
                w = d.bilangan(0, BATAS, J_LEBAR_SIMBOL);
                h = d.bilangan(0, BATAS, J_TINGGI_SIMBOL);
            } else if (jenis >= 4 && jenis <= 6) {
                w = cocok.lebar + d.bilangan(-BATAS - 1, BATAS,
                        J_SELISIH_LEBAR);
                h = cocok.tinggi + d.bilangan(-BATAS - 1, BATAS,
                        J_SELISIH_TINGGI);
            } else {
                w = cocok.lebar;
                h = cocok.tinggi;
            }
            if (w < 0 || h < 0 || (long) w * h > 256L * 1024 * 1024)
                throw new Exception("ukuran simbol JB2 tidak wajar "
                        + w + "x" + h);
            Simbol simbol;
            if (jenis == 7) simbol = cocok;
            else if (jenis >= 4 && jenis <= 6)
                simbol = d.bitmapRefinement(w, h, cocok);
            else simbol = d.bitmapLangsung(w, h);
            if (jenis == 1 || jenis == 3 || jenis == 4
                    || jenis == 6 || jenis == 7) {
                int bendera = d.zp.dekode(CTX_BENDERA_OFFSET);
                int dx = d.bilangan(-BATAS - 1, BATAS,
                        bendera != 0 ? J_KOLOM_BARU : J_KOLOM_SAMA);
                int dy = d.bilangan(-BATAS - 1, BATAS,
                        bendera != 0 ? J_BARIS_BARU : J_BARIS_SAMA);
                int kolomKiri, atas;
                if (bendera != 0) {
                    kolomKiri = kiriPertama + dx;
                    int barisAtas = bawahPertama + dy;
                    int bawah = barisAtas - h + 1;
                    atas = hasil.tinggi - barisAtas;
                    kiriPertama = kolomKiri;
                    bawahPertama = bawah;
                    bawahBaris.clear();
                    bawahBaris.add(bawah);
                } else {
                    int dasar;
                    if (bawahBaris.size() >= 3) {
                        List<Integer> tiga = new ArrayList<>(
                                bawahBaris.subList(
                                        bawahBaris.size() - 3,
                                        bawahBaris.size()));
                        Collections.sort(tiga);
                        dasar = tiga.get(1);
                    } else if (!bawahBaris.isEmpty()) {
                        dasar = bawahBaris.get(0);
                    } else {
                        dasar = bawahPertama;
                    }
                    kolomKiri = kananSebelumnya + dx;
                    int bawah = dasar + dy;
                    atas = hasil.tinggi - (bawah + h - 1);
                    bawahBaris.add(bawah);
                }
                kananSebelumnya = kolomKiri + w - 1;
                int kiri = kolomKiri - 1;
                if (hasil.tanda.size() >= batasTanda)
                    throw new Exception("tanda JB2 melebihi "
                            + "batas kewajaran halaman");
                hasil.tanda.add(new Tanda(kiri, atas, simbol));
                for (int y = 0; y < h; y++)
                    for (int x = 0; x < w; x++)
                        if (simbol.pada(x, y)) {
                            int px = kiri + x, py = atas + y;
                            if (px >= 0 && py >= 0
                                    && px < hasil.lebar
                                    && py < hasil.tinggi)
                                hasil.masker[py * hasil.lebar + px]
                                        = true;
                        }
            } else if (jenis == 8) {
                int kolom = d.bilangan(1, Math.max(1, hasil.lebar), J_KOLOM_MUTLAK);
                int baris = d.bilangan(1, Math.max(1, hasil.tinggi), J_BARIS_MUTLAK);
                int kiri = kolom - 1;
                int atas = hasil.tinggi - baris;
                if (hasil.tanda.size() >= batasTanda)
                    throw new Exception("tanda JB2 melebihi "
                            + "batas kewajaran halaman");
                hasil.tanda.add(new Tanda(kiri, atas, simbol));
                for (int y = 0; y < h; y++)
                    for (int x = 0; x < w; x++)
                        if (simbol.pada(x, y)) {
                            int px = kiri + x, py = atas + y;
                            if (px >= 0 && py >= 0
                                    && px < hasil.lebar
                                    && py < hasil.tinggi)
                                hasil.masker[py * hasil.lebar + px]
                                        = true;
                        }
            }
            if (jenis == 1 || jenis == 2 || jenis == 4 || jenis == 5) {
                if (hasil.pustaka.size() >= batasPustaka)
                    throw new Exception("pustaka JB2 melebihi "
                            + "batas kewajaran halaman");
                hasil.pustaka.add(pangkas(simbol));
            }
        }
        return hasil;
    }
}
