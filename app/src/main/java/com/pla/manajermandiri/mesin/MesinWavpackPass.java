package com.pla.manajermandiri.mesin;

/**
 * Satu pass dekorelasi WavPack dengan bobot dan riwayatnya.
 * Bila nilai persis (residu lossy + koreksi .wvc) diberikan,
 * ia ikut melalui ramalan yang sama; riwayat dan penyesuaian
 * bobot selalu mengikuti nilai lossy, persis aturan formatnya.
 * Ini penting untuk istilah silang antar kanal: ramalan kanal
 * kedua memakai hasil persis kanal pertama.
 */
final class MesinWavpackPass {
    final int istilah, delta;
    final int[] bobot;
    final int[][] riwayat;

    MesinWavpackPass(int istilah, int delta, int[] bobot,
                     int[][] riwayat) {
        this.istilah = istilah;
        this.delta = delta;
        this.bobot = bobot.clone();
        this.riwayat = riwayat;
    }

    static int terapkanBobot(int w, int s) {
        return (int) (((long) w * s + 512) >> 10);
    }

    private void perbarui(int c, int sumber, int hasil) {
        if (sumber != 0 && hasil != 0) {
            int tanda = (sumber < 0) != (hasil < 0) ? -1 : 0;
            int w = (delta ^ tanda) + (bobot[c] - tanda);
            if (istilah < 0) w = Math.max(-1024, Math.min(1024, w));
            bobot[c] = w;
        }
    }

    void terapkan(int[] nilai, int[] persis) {
        if (istilah >= 1) {
            int[] baru = new int[nilai.length];
            int[] baruPersis = persis == null ? null
                    : new int[nilai.length];
            for (int c = 0; c < nilai.length; c++) {
                int[] h = riwayat[c];
                int s;
                if (istilah == 17) s = 2 * h[0] - h[1];
                else if (istilah == 18) s = (3 * h[0] - h[1]) >> 1;
                else s = h[0];
                int ramal = terapkanBobot(bobot[c], s);
                baru[c] = nilai[c] + ramal;
                if (baruPersis != null) baruPersis[c] = persis[c] + ramal;
                perbarui(c, s, nilai[c]);
            }
            for (int c = 0; c < nilai.length; c++) {
                int[] h = riwayat[c];
                if (istilah >= 17) {
                    riwayat[c] = new int[]{baru[c], h[0]};
                } else {
                    int[] nh = new int[h.length];
                    System.arraycopy(h, 1, nh, 0, h.length - 1);
                    nh[h.length - 1] = baru[c];
                    riwayat[c] = nh;
                }
                nilai[c] = baru[c];
                if (persis != null) persis[c] = baruPersis[c];
            }
        } else if (istilah == -1) {
            int sA = riwayat[1][0];
            int ramalA = terapkanBobot(bobot[0], sA);
            int a = nilai[0] + ramalA;
            int aPersis = persis == null ? 0 : persis[0] + ramalA;
            perbarui(0, sA, nilai[0]);
            int b = nilai[1] + terapkanBobot(bobot[1], a);
            int bPersis = persis == null ? 0
                    : persis[1] + terapkanBobot(bobot[1], aPersis);
            perbarui(1, a, nilai[1]);
            riwayat[0][0] = a;
            riwayat[1][0] = b;
            nilai[0] = a;
            nilai[1] = b;
            if (persis != null) {
                persis[0] = aPersis;
                persis[1] = bPersis;
            }
        } else if (istilah == -2) {
            int sB = riwayat[0][0];
            int ramalB = terapkanBobot(bobot[1], sB);
            int b = nilai[1] + ramalB;
            int bPersis = persis == null ? 0 : persis[1] + ramalB;
            perbarui(1, sB, nilai[1]);
            int a = nilai[0] + terapkanBobot(bobot[0], b);
            int aPersis = persis == null ? 0
                    : persis[0] + terapkanBobot(bobot[0], bPersis);
            perbarui(0, b, nilai[0]);
            riwayat[0][0] = a;
            riwayat[1][0] = b;
            nilai[0] = a;
            nilai[1] = b;
            if (persis != null) {
                persis[0] = aPersis;
                persis[1] = bPersis;
            }
        } else { // -3: tiap kanal dari riwayatnya, hasil ditukar
            int[] baru = new int[2];
            int[] baruPersis = persis == null ? null : new int[2];
            for (int c = 0; c < 2; c++) {
                int s = riwayat[1 - c][0];
                int ramal = terapkanBobot(bobot[c], s);
                baru[c] = nilai[c] + ramal;
                if (baruPersis != null)
                    baruPersis[c] = persis[c] + ramal;
                perbarui(c, s, nilai[c]);
            }
            riwayat[0][0] = baru[0];
            riwayat[1][0] = baru[1];
            nilai[0] = baru[0];
            nilai[1] = baru[1];
            if (persis != null) {
                persis[0] = baruPersis[0];
                persis[1] = baruPersis[1];
            }
        }
    }
}
