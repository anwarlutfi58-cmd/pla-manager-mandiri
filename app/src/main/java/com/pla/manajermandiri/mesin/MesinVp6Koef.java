package com.pla.manajermandiri.mesin;

/**
 * Koefisien VP6 satu makroblok (6 blok 8x8): jalur boolean/range
 * dengan probabilitas adaptif, dan jalur Huffman bila aliran
 * koefisien terpisah memakai Huffman. Koefisien AC langsung
 * didekuantisasi; DC didekuantisasi sesudah prediksi DC.
 */
final class MesinVp6Koef {
    private MesinVp6Koef() {}

    static void bacaBoolean(MesinVp6 s) {
        MesinVp6Boolean c = s.cc;
        MesinVp6Model m = s.model;
        int pt = 0;
        for (int b = 0; b < 6; b++) {
            int ct = 1;
            int run = 1;
            if (b > 3) pt = 1;
            int ctx = s.kiriDcNol[MesinVp6Data.B6TO4[b]]
                    + s.atasDcNol[s.atasIdx[b]];
            int[] model1 = m.koefDccv;
            int geser1 = pt * 11;
            int[] model2 = m.koefDcct;
            int geser2 = (pt * 3 + ctx) * 5;
            int idxKoef = 0;
            for (;;) {
                if ((idxKoef > 1 && ct == 0)
                        || c.prob(model2[geser2]) != 0) {
                    int koef;
                    if (c.prob(model2[geser2 + 2]) != 0) {
                        if (c.prob(model2[geser2 + 3]) != 0) {
                            int idx = c.pohon(MesinVp6Data.PC,
                                    model1, geser1);
                            koef = MesinVp6Data.BIAS[idx + 5];
                            for (int i = MesinVp6Data.BITLEN[idx];
                                    i >= 0; i--)
                                koef += c.prob(MesinVp6Data.PARSE[
                                        idx * 11 + i]) << i;
                        } else if (c.prob(model2[geser2 + 4]) != 0) {
                            koef = 3 + c.prob(model1[geser1 + 5]);
                        } else {
                            koef = 2;
                        }
                        ct = 2;
                    } else {
                        ct = 1;
                        koef = 1;
                    }
                    int tanda = c.bit();
                    koef = (koef ^ -tanda) + tanda;
                    if (idxKoef != 0) koef *= s.dekuantAc;
                    int pos = m.indeksKePos[idxKoef];
                    s.koefBlok[b][s.pindai[pos]] = koef;
                    run = 1;
                } else {
                    ct = 0;
                    if (idxKoef > 0) {
                        if (c.prob(model2[geser2 + 1]) == 0) break;
                        int cgRun = idxKoef >= 6 ? 1 : 0;
                        run = c.pohon(MesinVp6Data.PCR,
                                m.koefRunv, cgRun * 14);
                        if (run == 0) {
                            run = 9;
                            for (int i = 0; i < 6; i++)
                                run += c.prob(m.koefRunv[
                                        cgRun * 14 + i + 8]) << i;
                        }
                    }
                }
                idxKoef += run;
                if (idxKoef >= 64) break;
                int cg = MesinVp6Data.GRUP[idxKoef];
                model1 = model2 = m.koefRact;
                geser1 = geser2 = ((pt * 3 + ct) * 6 + cg) * 11;
            }
            int bukanNol = s.koefBlok[b][0] != 0 ? 1 : 0;
            s.kiriDcNol[MesinVp6Data.B6TO4[b]] = bukanNol;
            s.atasDcNol[s.atasIdx[b]] = bukanNol;
            s.pemilih[b] = m.pemilihIdct[Math.min(idxKoef, 63)];
        }
    }

    // ---- Huffman ----

    /** Simpul pohon Huffman: daun simbol >= 0, dalam anak kiri/kanan. */
    static final class Simpul {
        int hitung;
        int simbol = -1;
        Simpul kiri, kanan;
    }

    /**
     * Bangun pohon Huffman dari probabilitas model. Peta menunjuk
     * daun (0..ukuran-1) dan simpul antara (ukuran..2*ukuran-2):
     * hitungan simpul antara ke-i dipecah probabilitas simpul
     * model ke-i ke dua anak petanya. Daun lalu digabung antrean
     * Huffman: urut hitungan naik (seri simbol turun), dua
     * terkecil digabung, simpul gabungan disisipkan sebelum
     * hitungan yang sama besar.
     */
    static Simpul bangunPohon(int[] model, int geser, int[] peta,
            int ukuran) {
        Simpul[] simpul = new Simpul[2 * ukuran];
        for (int i = 0; i < simpul.length; i++) {
            simpul[i] = new Simpul();
            if (i < ukuran) simpul[i].simbol = i;
        }
        simpul[ukuran].hitung = 256;
        for (int i = 0; i < ukuran - 1; i++) {
            int hitung = simpul[ukuran + i].hitung;
            int a = hitung * model[geser + i] >> 8;
            int b = hitung * (255 - model[geser + i]) >> 8;
            simpul[peta[2 * i]].hitung = a + (a == 0 ? 1 : 0);
            simpul[peta[2 * i + 1]].hitung = b + (b == 0 ? 1 : 0);
        }
        java.util.List<Simpul> daftar = new java.util.ArrayList<>(
                java.util.Arrays.asList(simpul).subList(0, ukuran));
        daftar.sort((x, y) -> x.hitung != y.hitung
                ? x.hitung - y.hitung : y.simbol - x.simbol);
        for (int i = 0; i + 1 < 2 * ukuran - 1; i += 2) {
            Simpul dalam = new Simpul();
            dalam.kiri = daftar.get(i);
            dalam.kanan = daftar.get(i + 1);
            dalam.hitung = dalam.kiri.hitung + dalam.kanan.hitung;
            int j = daftar.size();
            while (j > i + 2
                    && dalam.hitung <= daftar.get(j - 1).hitung)
                j--;
            daftar.add(j, dalam);
        }
        return daftar.get(daftar.size() - 1);
    }

    private static int bacaSimbol(MesinVp6Bit gb, Simpul akar) {
        Simpul n = akar;
        while (n.simbol < 0)
            n = gb.bit() == 0 ? n.kiri : n.kanan;
        return n.simbol;
    }

    private static int jumlahNol(MesinVp6 s) {
        int v = s.gb.bitN(2);
        if (v == 2) v += s.gb.bitN(2);
        else if (v == 3) {
            v = s.gb.bit() << 2;
            v = 6 + v + s.gb.bitN(2 + v);
        }
        return v;
    }

    static void siapkanHuffman(MesinVp6 s) {
        MesinVp6Model m = s.model;
        for (int pt = 0; pt < 2; pt++) {
            s.pohonDccv[pt] = bangunPohon(m.koefDccv, pt * 11,
                    MesinVp6Data.HUFF_KOEF_MAP, 12);
            s.pohonRunv[pt] = bangunPohon(m.koefRunv, pt * 14,
                    MesinVp6Data.HUFF_RUN_MAP, 9);
            for (int ct = 0; ct < 3; ct++)
                for (int cg = 0; cg < 4; cg++)
                    s.pohonRact[pt][ct][cg] = bangunPohon(m.koefRact,
                            ((pt * 3 + ct) * 6 + cg) * 11,
                            MesinVp6Data.HUFF_KOEF_MAP, 12);
        }
        s.jmlNol = new int[2][2];
    }

    static void bacaHuffman(MesinVp6 s) {
        MesinVp6Model m = s.model;
        int pt = 0;
        for (int b = 0; b < 6; b++) {
            int ct = 0;
            if (b > 3) pt = 1;
            Simpul pohon = s.pohonDccv[pt];
            int idxKoef = 0;
            for (;;) {
                int run = 1;
                if (idxKoef < 2 && s.jmlNol[idxKoef][pt] != 0) {
                    s.jmlNol[idxKoef][pt]--;
                    if (idxKoef != 0) break;
                } else {
                    int koef = bacaSimbol(s.gb, pohon);
                    if (koef == 0) {
                        if (idxKoef != 0) {
                            int cgRun = idxKoef >= 6 ? 1 : 0;
                            run += bacaSimbol(s.gb,
                                    s.pohonRunv[cgRun]);
                            if (run >= 9) run += s.gb.bitN(6);
                        } else {
                            s.jmlNol[0][pt] = jumlahNol(s);
                        }
                        ct = 0;
                    } else if (koef == 11) {
                        if (idxKoef == 1)
                            s.jmlNol[1][pt] = jumlahNol(s);
                        break;
                    } else {
                        int nilai = MesinVp6Data.BIAS[koef];
                        if (koef > 4)
                            nilai += s.gb.bitN(koef <= 9
                                    ? koef - 4 : 11);
                        ct = 1 + (nilai > 1 ? 1 : 0);
                        int tanda = s.gb.bit();
                        nilai = (nilai ^ -tanda) + tanda;
                        if (idxKoef != 0) nilai *= s.dekuantAc;
                        int pos = m.indeksKePos[idxKoef];
                        s.koefBlok[b][s.pindai[pos]] = nilai;
                    }
                }
                idxKoef += run;
                if (idxKoef >= 64) break;
                int cg = Math.min(MesinVp6Data.GRUP[idxKoef], 3);
                pohon = s.pohonRact[pt][ct][cg];
            }
            s.pemilih[b] = m.pemilihIdct[Math.min(idxKoef, 63)];
        }
    }
}
