package com.pla.manajermandiri.mesin;

/**
 * GMC/sprite MPEG-4 Part 2 tulisan sendiri: lintasan
 * sprite (warping points) menjadi pemetaan afin titik
 * tujuan ke titik acuan, prediksi makroblok mcsel dengan
 * interpolasi bilinear sub-piksel, dan vektor gerak
 * rata-rata makroblok untuk prediktor/seletak B-VOP.
 */
final class MesinMpeg4Gmc {
    private MesinMpeg4Gmc() {}

    // VLC panjang lintasan sprite: kode kanonik per panjang.
    private static final int[][] VLC_LINTASAN = {
        {0b00, 2}, {0b010, 3}, {0b011, 3}, {0b100, 3},
        {0b101, 3}, {0b110, 3}, {0b1110, 4}, {0b11110, 5},
        {0b111110, 6}, {0b1111110, 7}, {0b11111110, 8},
        {0b111111110, 9}, {0b1111111110, 10},
        {0b11111111110, 11}, {0b111111111110, 12}};

    /** Baca lintasan sprite di kepala S-VOP, simpan afin. */
    static void bacaLintasan(MesinMpeg4 m, MesinBit b)
            throws Exception {
        int titik = m.titikWarp;
        double[][] d = new double[4][2];
        double skala = Math.pow(2, m.akurasiWarp - 2);
        for (int i = 0; i < titik; i++) {
            for (int k = 0; k < 2; k++) {
                int s = b.vlc(VLC_LINTASAN);
                if (s < 0)
                    throw new Exception(
                            "lintasan sprite MPEG-4 rusak");
                int v = 0;
                if (s > 0) {
                    int mentah = b.baca(s);
                    v = mentah < (1 << (s - 1))
                            ? mentah - ((1 << s) - 1) : mentah;
                }
                b.baca(1); // penanda
                d[i][k] = v / skala;
            }
        }
        // Titik acuan sudut: (0,0), (lebar,0), (0,tinggi).
        // Geseran titik pertama d0, titik kedua d0+d1,
        // titik ketiga d0+d2 (kumulatif).
        double w = m.lebar, h = m.tinggi;
        double c = d[0][0], f = d[0][1];
        double a = 1, e = 1, bb = 0, dd = 0;
        if (titik >= 2) {
            // Dua titik: afin serupa (rotasi+skala seragam)
            // dari pasangan titik pertama-kedua.
            double ux = (d[0][0] + d[1][0] - d[0][0]) / w;
            double uy = (d[0][1] + d[1][1] - d[0][1]) / w;
            a = 1 + ux; dd = uy;
            bb = -uy; e = 1 + ux;
        }
        if (titik >= 3) {
            // Tiga titik: afin penuh.
            bb = d[2][0] / h;
            e = 1 + d[2][1] / h;
            a = 1 + d[1][0] / w;
            dd = d[1][1] / w;
        }
        m.gmcAfin = new double[]{a, bb, c, dd, e, f};
        m.gmcPerspektif = null;
        if (titik >= 4) homografi(m, d, w, h);
        m.faktorKecerahan = 0;
        if (m.kecerahanSprite) {
            // Faktor kecerahan sesudah lintasan, VLC sama.
            int s = b.vlc(VLC_LINTASAN);
            if (s < 0)
                throw new Exception(
                        "faktor kecerahan sprite rusak");
            if (s > 0) {
                int mentah = b.baca(s);
                m.faktorKecerahan = mentah < (1 << (s - 1))
                        ? mentah - ((1 << s) - 1) : mentah;
            }
            b.baca(1); // penanda
        }
    }

    /** Empat titik warp: homografi perspektif penuh dari
     *  sudut tujuan ke sudut sumber bergeser kumulatif. */
    private static void homografi(MesinMpeg4 m, double[][] d,
            double w, double h) {
        double[][] tujuan = {{0, 0}, {w, 0}, {0, h}, {w, h}};
        double[][] a = new double[8][9];
        for (int i = 0; i < 4; i++) {
            double x = tujuan[i][0], y = tujuan[i][1];
            double sx = x + d[0][0] + (i == 0 ? 0 : d[i][0]);
            double sy = y + d[0][1] + (i == 0 ? 0 : d[i][1]);
            a[2 * i] = new double[]{x, y, 1, 0, 0, 0,
                    -sx * x, -sx * y, sx};
            a[2 * i + 1] = new double[]{0, 0, 0, x, y, 1,
                    -sy * x, -sy * y, sy};
        }
        for (int k = 0; k < 8; k++) {
            int piv = k;
            for (int r = k + 1; r < 8; r++)
                if (Math.abs(a[r][k]) > Math.abs(a[piv][k]))
                    piv = r;
            double[] tmp = a[k]; a[k] = a[piv]; a[piv] = tmp;
            if (Math.abs(a[k][k]) < 1e-12) return;
            for (int r = 0; r < 8; r++) {
                if (r == k) continue;
                double f = a[r][k] / a[k][k];
                for (int c = k; c < 9; c++) a[r][c] -= f * a[k][c];
            }
        }
        double[] s = new double[8];
        for (int k = 0; k < 8; k++) s[k] = a[k][8] / a[k][k];
        m.gmcAfin = new double[]{s[0], s[1], s[2],
                s[3], s[4], s[5]};
        m.gmcPerspektif = new double[]{s[6], s[7]};
    }

    /** Selesai I-VOP sprite: simpan bidang sprite, kembali
     *  ke ukuran tampil, tampilkan potongan awal sprite. */
    static void selesaiSpriteI(MesinMpeg4 m) {
        m.spriteY = m.curY; m.spriteU = m.curU;
        m.spriteV = m.curV;
        m.langkahSpriteY = m.langkahY;
        m.langkahSpriteC = m.langkahC;
        m.lebar = m.lebarVop; m.tinggi = m.tinggiVop;
        m.siapkan();
        m.mulaiBingkai();
        m.gmcAfin = new double[]{1, 0, 0, 0, 1, 0};
        m.gmcPerspektif = null;
        m.faktorKecerahan = 0;
        for (int y = 0; y < m.mbH; y++)
            for (int x = 0; x < m.mbW; x++)
                prediksiMb(m, x, y);
    }

    /** Prediksi makroblok GMC/sprite: sumber acuan maju,
     *  atau bidang sprite statis bila ada. */
    static void prediksiMb(MesinMpeg4 m, int mbX, int mbY) {
        boolean sprite = m.spriteUsage == 1 && m.spriteY != null;
        bidang(m, sprite ? m.spriteY : m.refY,
                sprite ? m.langkahSpriteY : m.langkahY,
                m.curY, m.langkahY, mbX * 16, mbY * 16, 16, 1.0);
        bidang(m, sprite ? m.spriteU : m.refU,
                sprite ? m.langkahSpriteC : m.langkahC,
                m.curU, m.langkahC, mbX * 8, mbY * 8, 8, 0.5);
        bidang(m, sprite ? m.spriteV : m.refV,
                sprite ? m.langkahSpriteC : m.langkahC,
                m.curV, m.langkahC, mbX * 8, mbY * 8, 8, 0.5);
    }

    private static void bidang(MesinMpeg4 m, byte[] ref,
            int langkah, byte[] tujuan, int langkahTujuan,
            int x0, int y0, int ukuran, double skalaKroma) {
        int tinggiRef = ref.length / langkah;
        double[] g = m.gmcAfin;
        for (int y = 0; y < ukuran; y++)
            for (int x = 0; x < ukuran; x++) {
                // Koordinat luma titik tujuan, lalu afin;
                // kroma diskalakan setengah sesudahnya.
                double lx = (x0 + x) / skalaKroma;
                double ly = (y0 + y) / skalaKroma;
                double den = m.gmcPerspektif == null ? 1
                        : m.gmcPerspektif[0] * lx
                                + m.gmcPerspektif[1] * ly + 1;
                double sx = (g[0] * lx + g[1] * ly + g[2])
                        / den * skalaKroma;
                double sy = (g[3] * lx + g[4] * ly + g[5])
                        / den * skalaKroma;
                if (m.spriteUsage == 1 && m.spriteY != null) {
                    sx += m.spriteKiri * skalaKroma;
                    sy += m.spriteAtas * skalaKroma;
                }
                int v = bilinear(ref, langkah, tinggiRef,
                        sx, sy, m.pembulatan);
                if (skalaKroma == 1.0 && m.faktorKecerahan != 0)
                    v = Math.max(0, Math.min(255,
                            v + m.faktorKecerahan));
                tujuan[(y0 + y) * langkahTujuan + x0 + x] = (byte) v;
            }
    }

    private static int bilinear(byte[] ref, int langkah,
            int tinggi, double sx, double sy, int r) {
        int ix = (int) Math.floor(sx), iy = (int) Math.floor(sy);
        double fx = sx - ix, fy = sy - iy;
        // Kuantisasi pecahan ke seperenam belas piksel,
        // ketelitian interpolasi GMC spesifikasi.
        int qx = (int) Math.round(fx * 16);
        int qy = (int) Math.round(fy * 16);
        if (qx == 16) { ix++; qx = 0; }
        if (qy == 16) { iy++; qy = 0; }
        int a = piksel(ref, langkah, tinggi, ix, iy);
        int bb = piksel(ref, langkah, tinggi, ix + 1, iy);
        int c = piksel(ref, langkah, tinggi, ix, iy + 1);
        int d = piksel(ref, langkah, tinggi, ix + 1, iy + 1);
        int atas = a * (16 - qx) + bb * qx;
        int bawah = c * (16 - qx) + d * qx;
        int v = (atas * (16 - qy) + bawah * qy
                + (r == 0 ? 128 : 127)) >> 8;
        return Math.max(0, Math.min(255, v));
    }

    private static int piksel(byte[] ref, int langkah,
            int tinggi, int x, int y) {
        x = Math.max(0, Math.min(langkah - 1, x));
        y = Math.max(0, Math.min(tinggi - 1, y));
        return ref[y * langkah + x] & 0xFF;
    }

    /** Vektor gerak rata-rata GMC makroblok, setengah
     *  piksel, untuk prediktor dan seletak B-VOP. */
    static int[] vektorRata(MesinMpeg4 m, int mbX, int mbY) {
        double[] g = m.gmcAfin;
        double cx = mbX * 16 + 8, cy = mbY * 16 + 8;
        double den = m.gmcPerspektif == null ? 1
                : m.gmcPerspektif[0] * cx
                        + m.gmcPerspektif[1] * cy + 1;
        double dx = (g[0] * cx + g[1] * cy + g[2]) / den - cx;
        double dy = (g[3] * cx + g[4] * cy + g[5]) / den - cy;
        int len = 1 << (m.fcodeMaju + 4);
        int mx = jepit((int) Math.round(dx * 2), len);
        int my = jepit((int) Math.round(dy * 2), len);
        return new int[]{mx, my};
    }

    private static int jepit(int v, int len) {
        return Math.max(-len, Math.min(len - 1, v));
    }
}
