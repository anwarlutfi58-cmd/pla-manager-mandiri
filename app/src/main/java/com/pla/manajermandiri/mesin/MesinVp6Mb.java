package com.pla.manajermandiri.mesin;

/**
 * Tipe makroblok dan vektor gerak VP6: kandidat tetangga,
 * konteks probabilitas tipe, penyesuaian delta, dan 4V.
 */
final class MesinVp6Mb {
    private MesinVp6Mb() {}

    static int acuanTipe(int tipe) {
        if (tipe == 1) return MesinVp6.KINI;
        if (tipe == 5 || tipe == 6 || tipe == 8 || tipe == 9)
            return MesinVp6.EMAS;
        return MesinVp6.LALU;
    }

    /** Cari kandidat vektor tetangga; hasil konteks 0..2. */
    private static int cariKandidat(MesinVp6 s, int baris, int kolom, int acuan) {
        int jml = 0;
        s.calonX[0] = s.calonY[0] = s.calonX[1] = s.calonY[1] = 0;
        for (int pos = 0; pos < 12; pos++) {
            int x = kolom + MesinVp6Data.CALON_POS[pos * 2];
            int y = baris + MesinVp6Data.CALON_POS[pos * 2 + 1];
            if (x < 0 || x >= s.mbLebar || y < 0 || y >= s.mbTinggi)
                continue;
            int i = y * s.mbLebar + x;
            if (acuanTipe(s.tipeSemua[i]) != acuan) continue;
            if ((s.mvSemuaX[i] == s.calonX[0] && s.mvSemuaY[i] == s.calonY[0])
                    || (s.mvSemuaX[i] == 0 && s.mvSemuaY[i] == 0))
                continue;
            s.calonX[jml] = s.mvSemuaX[i];
            s.calonY[jml] = s.mvSemuaY[i];
            jml++;
            if (jml > 1) return 0;
            s.calonPos = pos;
        }
        return jml + 1;
    }

    private static int[] penyesuaian(MesinVp6 s) {
        int x = 0, y = 0;
        if (s.calonPos < 2) {
            x = s.calonX[0];
            y = s.calonY[0];
        }
        int[] urutan = {0, 1, 2, 7, 6, 5, 4};
        for (int comp = 0; comp < 2; comp++) {
            int delta;
            if (s.c.prob(s.model.vektorDct[comp]) != 0) {
                delta = 0;
                for (int j : urutan)
                    delta |= s.c.prob(s.model.vektorFdv[comp * 8 + j]) << j;
                if ((delta & 0xF0) != 0)
                    delta |= s.c.prob(s.model.vektorFdv[comp * 8 + 3]) << 3;
                else
                    delta |= 8;
            } else {
                delta = s.c.pohon(MesinVp6Data.PVA,
                        s.model.vektorPdv, comp * 7);
            }
            if (delta != 0 && s.c.prob(s.model.vektorSig[comp]) != 0)
                delta = -delta;
            if (comp == 0) x += delta;
            else y += delta;
        }
        return new int[] {x, y};
    }

    static int bacaVektor(MesinVp6 s, int baris, int kolom) {
        int ctx = cariKandidat(s, baris, kolom, MesinVp6.LALU);
        int dasar = (ctx * 10 + s.tipeMb) * 10;
        if (s.c.prob(s.model.probTipe[dasar]) == 0)
            s.tipeMb = s.c.pohon(MesinVp6Data.PMBT, s.model.probTipe, dasar);
        int tipe = s.tipeMb;
        int i = baris * s.mbLebar + kolom;
        s.tipeSemua[i] = tipe;
        if (tipe == 7) {
            int[] jenis = new int[4];
            for (int b = 0; b < 4; b++) {
                jenis[b] = s.c.bitN(2);
                if (jenis[b] != 0) jenis[b]++;
            }
            int jumlahX = 0, jumlahY = 0;
            for (int b = 0; b < 4; b++) {
                switch (jenis[b]) {
                    case 0: s.mvX[b] = 0; s.mvY[b] = 0; break;
                    case 2: {
                        int[] v = penyesuaian(s);
                        s.mvX[b] = v[0]; s.mvY[b] = v[1];
                        break;
                    }
                    case 3: s.mvX[b] = s.calonX[0]; s.mvY[b] = s.calonY[0]; break;
                    default: s.mvX[b] = s.calonX[1]; s.mvY[b] = s.calonY[1]; break;
                }
                jumlahX += s.mvX[b];
                jumlahY += s.mvY[b];
            }
            s.mvSemuaX[i] = s.mvX[3];
            s.mvSemuaY[i] = s.mvY[3];
            s.mvX[4] = s.mvX[5] = (jumlahX + (jumlahX >= 0 ? 2 : 1)) >> 2;
            s.mvY[4] = s.mvY[5] = (jumlahY + (jumlahY >= 0 ? 2 : 1)) >> 2;
            return tipe;
        }
        int vx = 0, vy = 0;
        switch (tipe) {
            case 3: vx = s.calonX[0]; vy = s.calonY[0]; break;
            case 4: vx = s.calonX[1]; vy = s.calonY[1]; break;
            case 8:
                cariKandidat(s, baris, kolom, MesinVp6.EMAS);
                vx = s.calonX[0]; vy = s.calonY[0];
                break;
            case 9:
                cariKandidat(s, baris, kolom, MesinVp6.EMAS);
                vx = s.calonX[1]; vy = s.calonY[1];
                break;
            case 2: {
                int[] v = penyesuaian(s);
                vx = v[0]; vy = v[1];
                break;
            }
            case 6: {
                cariKandidat(s, baris, kolom, MesinVp6.EMAS);
                int[] v = penyesuaian(s);
                vx = v[0]; vy = v[1];
                break;
            }
            default: break;
        }
        s.mvSemuaX[i] = vx;
        s.mvSemuaY[i] = vy;
        for (int b = 0; b < 6; b++) {
            s.mvX[b] = vx;
            s.mvY[b] = vy;
        }
        return tipe;
    }

}
