package com.pla.manajermandiri.mesin;

/**
 * Advanced INTRA Coding (H.263 Annex I), Modified
 * Quantization (Annex T) dan Deblocking Filter (Annex J)
 * tulisan sendiri untuk inti RV20. Tabel RUN/LEVEL AIC
 * adalah konstanta format Tabel I.2 (kode VLC sama dengan
 * TCOEF biasa, tafsir RUN/LEVEL berbeda).
 */
final class MesinH263Aic {
    private MesinH263Aic() {}

    static final int[] RUN = {
        0,1,3,5,7,8,9,10,11,4,9,13,0,1,1,1,1,1,0,3,2,3,
        0,4,3,0,5,5,2,6,0,4,7,0,0,8,0,2,0,12,0,0,2,1,6,
        0,0,0,0,0,0,0,0,0,0,0,0,0,0,14,20,1,19,2,3,0,5,
        6,4,0,9,10,11,12,13,8,7,0,17,18,16,15,2,1,0,0,4,
        3,1,0,2,1,0,0,21,22,23,7,6,5,3,0};
    static final int[] LEVEL = {
        1,1,1,1,1,1,1,1,1,3,2,1,2,2,4,5,6,7,3,2,3,4,5,2,
        3,4,2,3,1,2,25,1,2,24,8,2,7,4,6,1,9,23,2,3,1,10,
        12,11,18,17,16,15,14,13,20,19,22,21,1,1,1,1,1,1,1,2,
        1,1,1,3,1,1,1,1,1,1,1,4,1,1,1,1,2,2,6,5,2,2,3,7,
        3,4,9,8,1,1,1,2,2,2,3,10};
    private static final int[] KUAT = {
        0,1,1,2,2,3,3,4,4,4,5,5,6,6,7,7,7,8,8,8,9,9,9,
        10,10,10,11,11,11,12,12,12};

    /** DQUANT Annex T: '1x' langkah kecil, '0'+5 bit mutlak. */
    static int bacaDquant(MesinBit bit, int kuant) {
        if (bit.baca(1) == 0) {
            int q = bit.baca(5);
            return q == 0 ? kuant : q;
        }
        boolean naik = bit.baca(1) == 1;
        int delta;
        if (kuant == 1) delta = naik ? 1 : 2;
        else if (kuant <= 10) delta = 1;
        else if (kuant <= 20) delta = 2;
        else if (kuant <= 28) delta = 3;
        else if (!naik) delta = 3;
        else delta = kuant == 29 ? 2 : kuant == 30 ? 1 : -5;
        int q = kuant + (naik ? delta : -delta);
        return Math.max(1, Math.min(31, q));
    }

    /** QUANT_C Annex T dari QUANT luma. */
    static int kuantKroma(int q) {
        if (q <= 6) return q;
        if (q <= 9) return q - 1;
        if (q <= 11) return 9;
        if (q <= 13) return 10;
        if (q <= 15) return 11;
        if (q <= 18) return 12;
        if (q <= 21) return 13;
        if (q <= 26) return 14;
        return 15;
    }

    /** Satu blok intra AIC: residual VLC (bila terkode)
     *  ditambah prediksi DC/AC tetangga intra. */
    static void blok(MesinH263 h, MesinBit bit, int mbX,
            int mbY, int b, boolean terkode) throws Exception {
        int[] sisa = new int[64];
        if (terkode) {
            int[] pindai = h.modeAic == 1
                    ? MesinMpeg4PindaiAlt.H
                    : h.modeAic == 2 ? MesinMpeg4PindaiAlt.V
                    : MesinH263Tabel.ZIGZAG;
            int indeks = 0;
            while (true) {
                int s = bit.vlc(MesinH263Tabel.TCOEF);
                if (s < 0)
                    throw new Exception("TCOEF AIC tidak dikenal");
                int run, level;
                boolean terakhir;
                if (s == 102) {
                    terakhir = bit.baca(1) == 1;
                    run = bit.baca(6);
                    level = bit.bacaTanda(8);
                    if (level == -128)
                        level = MesinH263.levelLuas(bit);
                } else {
                    terakhir = s >= 58;
                    run = RUN[s];
                    level = LEVEL[s];
                    if (bit.baca(1) == 1) level = -level;
                }
                indeks += run;
                if (indeks > 63)
                    throw new Exception(
                            "koefisien AIC melampaui blok");
                sisa[pindai[indeks]] = 2 * h.kuant * level;
                indeks++;
                if (terakhir || indeks > 63) break;
            }
        }
        int[] akhir = prediksi(h, mbX, mbY, b, sisa);
        int idx = (mbY * h.mbW + mbX) * 6 + b;
        h.koefAic[idx] = akhir;
        double[] koef = new double[64];
        for (int i = 0; i < 64; i++) koef[i] = akhir[i];
        int[] p = h.posisiBlok(mbX, mbY, b);
        byte[] bidang = h.bidangBlok(b);
        for (int y = 0; y < 8; y++)
            for (int x = 0; x < 8; x++)
                bidang[(p[1] + y) * p[2] + p[0] + x] = 0;
        MesinVideoInti.idctTambah(koef, bidang, p[2], p[0], p[1]);
    }

    private static int[] tetangga(MesinH263 h, int mbX,
            int mbY, int b, boolean atas) {
        int bx, by;
        if (b < 4) {
            bx = mbX * 2 + (b % 2);
            by = mbY * 2 + (b / 2);
            if (atas) by--; else bx--;
            if (bx < 0 || by < 0) return null;
            int mb = (by / 2) * h.mbW + bx / 2;
            if (mb < h.sliceMulai || !h.intraMb[mb])
                return null;
            return h.koefAic[mb * 6 + (by % 2) * 2 + bx % 2];
        }
        bx = mbX; by = mbY;
        if (atas) by--; else bx--;
        if (bx < 0 || by < 0) return null;
        int mb = by * h.mbW + bx;
        if (mb < h.sliceMulai || !h.intraMb[mb]) return null;
        return h.koefAic[mb * 6 + b];
    }

    private static int[] prediksi(MesinH263 h, int mbX,
            int mbY, int b, int[] sisa) {
        int[] a = tetangga(h, mbX, mbY, b, true);
        int[] kiri = tetangga(h, mbX, mbY, b, false);
        int[] hasil = new int[64];
        for (int i = 0; i < 64; i++)
            hasil[i] = jepitAc(sisa[i]);
        int dc;
        if (h.modeAic == 0) {
            int pred = a != null && kiri != null
                    ? (a[0] + kiri[0]) / 2
                    : a != null ? a[0]
                    : kiri != null ? kiri[0] : 1024;
            dc = sisa[0] + pred;
        } else if (h.modeAic == 1) {
            dc = sisa[0] + (a != null ? a[0] : 1024);
            if (a != null)
                for (int u = 1; u < 8; u++)
                    hasil[u] = jepitAc(sisa[u] + a[u]);
        } else {
            dc = sisa[0] + (kiri != null ? kiri[0] : 1024);
            if (kiri != null)
                for (int v = 1; v < 8; v++)
                    hasil[v * 8] = jepitAc(
                            sisa[v * 8] + kiri[v * 8]);
        }
        if ((dc & 1) == 0) dc++;
        hasil[0] = Math.max(0, Math.min(2047, dc));
        return hasil;
    }

    private static int jepitAc(int v) {
        return Math.max(-2048, Math.min(2047, v));
    }

    /** Deblocking Annex J: tepi horizontal dulu, lalu
     *  vertikal, pada bidang luma dan kroma. */
    static void deblock(MesinH263 h) {
        bidang(h, h.curY, h.langkahY, h.mbH * 16, 16, false);
        bidang(h, h.curU, h.langkahC, h.mbH * 8, 8, true);
        bidang(h, h.curV, h.langkahC, h.mbH * 8, 8, true);
    }

    private static void bidang(MesinH263 h, byte[] f,
            int langkah, int tinggi, int mbUkuran,
            boolean kroma) {
        // Tepi horizontal (garis y kelipatan 8).
        for (int y = 8; y < tinggi; y += 8)
            for (int x = 0; x < langkah; x++) {
                int mb1 = mbIndeks(h, x, y - 1, mbUkuran);
                int mb2 = mbIndeks(h, x, y, mbUkuran);
                if (!terkode(h, mb1) && !terkode(h, mb2))
                    continue;
                int q = kuantTepi(h, mb1, mb2, kroma);
                saring(f, langkah,
                        (y - 2) * langkah + x,
                        (y - 1) * langkah + x,
                        y * langkah + x,
                        (y + 1) * langkah + x, q);
            }
        // Tepi vertikal (garis x kelipatan 8).
        for (int x = 8; x < langkah; x += 8)
            for (int y = 0; y < tinggi; y++) {
                int mb1 = mbIndeks(h, x - 1, y, mbUkuran);
                int mb2 = mbIndeks(h, x, y, mbUkuran);
                if (!terkode(h, mb1) && !terkode(h, mb2))
                    continue;
                int q = kuantTepi(h, mb1, mb2, kroma);
                int awal = y * langkah + x;
                saring(f, langkah, awal - 2, awal - 1,
                        awal, awal + 1, q);
            }
    }

    private static int mbIndeks(MesinH263 h, int x, int y,
            int mbUkuran) {
        int skala = mbUkuran == 16 ? 1 : 2;
        int mbX = Math.min(h.mbW - 1, x * skala / 16);
        int mbY = Math.min(h.mbH - 1, y * skala / 16);
        return mbY * h.mbW + mbX;
    }

    private static boolean terkode(MesinH263 h, int mb) {
        return h.terkodeMb == null || h.terkodeMb[mb];
    }

    private static int kuantTepi(MesinH263 h, int mb1,
            int mb2, boolean kroma) {
        int q = terkode(h, mb2) ? h.kuantMb[mb2]
                : h.kuantMb[mb1];
        return kroma && h.kuantModif ? kuantKroma(q) : q;
    }

    private static void saring(byte[] f, int langkah,
            int ia, int ib, int ic, int id, int kuant) {
        int a = f[ia] & 0xFF, b = f[ib] & 0xFF;
        int c = f[ic] & 0xFF, d = f[id] & 0xFF;
        int selisih = (a - 4 * b + 4 * c - d) / 8;
        int kuat = KUAT[Math.max(1, Math.min(31, kuant))];
        int besar = Math.abs(selisih);
        int d1 = Math.max(0,
                besar - Math.max(0, 2 * (besar - kuat)));
        if (selisih < 0) d1 = -d1;
        if (d1 == 0) return;
        int d2 = (a - d) / 4;
        int batas = Math.abs(d1 / 2);
        d2 = Math.max(-batas, Math.min(batas, d2));
        f[ia] = (byte) jepit255(a - d2);
        f[ib] = (byte) jepit255(b + d1);
        f[ic] = (byte) jepit255(c - d1);
        f[id] = (byte) jepit255(d + d2);
    }

    private static int jepit255(int v) {
        return Math.max(0, Math.min(255, v));
    }
}
