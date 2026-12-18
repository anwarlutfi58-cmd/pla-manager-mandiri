package com.pla.manajermandiri.mesin;

/**
 * Kompensasi gerak + filter subpiksel + deblock sumber + IDCT
 * VP6 tulisan sendiri. Vektor luma satuan seperempat piksel,
 * kroma seperdelapan. Filter 4-tap memakai bobot tabel format
 * bila mode filter aktif; selain itu bilinear seperdelapan.
 */
final class MesinVp6Gerak {
    private MesinVp6Gerak() {}

    static int jepit(int v) {
        return v < 0 ? 0 : Math.min(v, 255);
    }

    private static int ambil(byte[] bidang, int langkah, int lebar,
            int tinggi, int x, int y) {
        x = Math.max(0, Math.min(lebar - 1, x));
        y = Math.max(0, Math.min(tinggi - 1, y));
        return bidang[y * langkah + x] & 0xFF;
    }

    /**
     * Salin blok 8x8 acuan dengan vektor (mvX,mvY) satuan
     * 1/pembagi piksel ke tujuan, termasuk deblock pada salinan
     * sumber 12x12 bila aktif.
     */
    static void kompensasi(MesinVp6 s, byte[] acuan, int langkah,
            int lebar, int tinggi, byte[] tujuan, int langkahTujuan,
            int xTujuan, int yTujuan, int mvX, int mvY,
            int pembagi, boolean luma) {
        int basisX = Math.floorDiv(mvX, pembagi);
        int basisY = Math.floorDiv(mvY, pembagi);
        int x8 = (mvX - basisX * pembagi) * (8 / pembagi);
        int y8 = (mvY - basisY * pembagi) * (8 / pembagi);
        int asalX = xTujuan + basisX - 4;
        int asalY = yTujuan + basisY - 4;
        int[][] tmp = new int[20][20];
        for (int y = 0; y < 20; y++)
            for (int x = 0; x < 20; x++)
                tmp[y][x] = ambil(acuan, langkah, lebar, tinggi,
                        asalX + x, asalY + y);
        if (s.deblock) {
            int dx = mvX / pembagi;
            int dy = mvY / pembagi;
            if ((dx & 7) != 0) {
                int tepiX = xTujuan + dx - 2 + 10 - (dx & 7) - asalX;
                int mulaiY = yTujuan + dy - 2 - asalY;
                saringTegak(s, tmp, tepiX, mulaiY, 12);
            }
            if ((dy & 7) != 0) {
                int tepiY = yTujuan + dy - 2 + 10 - (dy & 7) - asalY;
                int mulaiX = xTujuan + dx - 2 - asalX;
                saringDatar(s, tmp, mulaiX, tepiY, 12);
            }
        }
        int filter4 = 0;
        if (luma) {
            filter4 = s.modeFilter;
            if (filter4 == 2) {
                if (s.panjangVektorMaks != 0
                        && (Math.abs(mvX) > s.panjangVektorMaks
                        || Math.abs(mvY) > s.panjangVektorMaks))
                    filter4 = 0;
                else if (s.ambangVarians != 0
                        && varians(tmp, mvX / pembagi - basisX,
                                mvY / pembagi - basisY)
                                < s.ambangVarians)
                    filter4 = 0;
            }
        }
        for (int y = 0; y < 8; y++)
            for (int x = 0; x < 8; x++) {
                int v;
                if (filter4 != 0)
                    v = saring4(s, tmp, 4 + x, 4 + y, x8, y8);
                else
                    v = bilinear(tmp, 4 + x, 4 + y, x8, y8);
                tujuan[(yTujuan + y) * langkahTujuan + xTujuan + x]
                        = (byte) v;
            }
    }

    /**
     * Varians blok sumber untuk pilihan filter: asal blok adalah
     * bagian utuh vektor dipotong ke nol, bukan lantai, jadi
     * untuk vektor negatif berpecahan asal bergeser satu piksel
     * dari asal kompensasi (geserX/geserY 0 atau 1).
     */
    private static int varians(int[][] tmp, int geserX, int geserY) {
        int jumlah = 0, kuadrat = 0;
        for (int y = 0; y < 8; y += 2)
            for (int x = 0; x < 8; x += 2) {
                int v = tmp[4 + geserY + y][4 + geserX + x];
                jumlah += v;
                kuadrat += v * v;
            }
        return (16 * kuadrat - jumlah * jumlah) >> 8;
    }

    private static int bilinear(int[][] tmp, int x, int y,
            int x8, int y8) {
        if (x8 == 0 && y8 == 0) return tmp[y][x];
        if (y8 == 0)
            return ((8 - x8) * tmp[y][x] + x8 * tmp[y][x + 1] + 4) >> 3;
        if (x8 == 0)
            return ((8 - y8) * tmp[y][x] + y8 * tmp[y + 1][x] + 4) >> 3;
        int atas = ((8 - x8) * tmp[y][x] + x8 * tmp[y][x + 1] + 4) >> 3;
        int bawah = ((8 - x8) * tmp[y + 1][x]
                + x8 * tmp[y + 1][x + 1] + 4) >> 3;
        return ((8 - y8) * atas + y8 * bawah + 4) >> 3;
    }

    private static int bobot(MesinVp6 s, int pecahan, int i) {
        return MesinVp6Data.FILTER[
                (s.pilihFilter * 8 + pecahan) * 4 + i];
    }

    private static int saring4(MesinVp6 s, int[][] tmp, int x, int y,
            int x8, int y8) {
        if (y8 == 0) {
            int v = 64;
            for (int i = 0; i < 4; i++)
                v += tmp[y][x - 1 + i] * bobot(s, x8, i);
            return jepit(v >> 7);
        }
        if (x8 == 0) {
            int v = 64;
            for (int i = 0; i < 4; i++)
                v += tmp[y - 1 + i][x] * bobot(s, y8, i);
            return jepit(v >> 7);
        }
        int[] baris = new int[4];
        for (int j = 0; j < 4; j++) {
            int v = 64;
            for (int i = 0; i < 4; i++)
                v += tmp[y - 1 + j][x - 1 + i] * bobot(s, x8, i);
            baris[j] = jepit(v >> 7);
        }
        int v = 64;
        for (int j = 0; j < 4; j++) v += baris[j] * bobot(s, y8, j);
        return jepit(v >> 7);
    }

    private static int batas(MesinVp6 s, int v) {
        int batas = MesinVp6Data.AMBANG[s.kuantizer];
        int a = Math.abs(v);
        int hasil;
        if (a < batas) hasil = a;
        else if (a < 128) hasil = Math.max(0, batas - (a - batas));
        else hasil = Math.max(0, batas - (128 - batas));
        return v < 0 ? -hasil : hasil;
    }

    /** Saring tepi tegak antara kolom tepiX-1 dan tepiX. */
    private static void saringTegak(MesinVp6 s, int[][] tmp,
            int tepiX, int mulaiY, int jumlah) {
        if (tepiX < 2 || tepiX >= 19) return;
        for (int y = mulaiY; y < mulaiY + jumlah; y++) {
            if (y < 0 || y >= 20) continue;
            int nilai = (tmp[y][tepiX - 2] - tmp[y][tepiX + 1])
                    + (tmp[y][tepiX] - tmp[y][tepiX - 1]) * 3;
            nilai = batas(s, (nilai + 4) >> 3);
            tmp[y][tepiX - 1] = jepit(tmp[y][tepiX - 1] + nilai);
            tmp[y][tepiX] = jepit(tmp[y][tepiX] - nilai);
        }
    }

    /** Saring tepi datar antara baris tepiY-1 dan tepiY. */
    private static void saringDatar(MesinVp6 s, int[][] tmp,
            int mulaiX, int tepiY, int jumlah) {
        if (tepiY < 2 || tepiY >= 19) return;
        for (int x = mulaiX; x < mulaiX + jumlah; x++) {
            if (x < 0 || x >= 20) continue;
            int nilai = (tmp[tepiY - 2][x] - tmp[tepiY + 1][x])
                    + (tmp[tepiY][x] - tmp[tepiY - 1][x]) * 3;
            nilai = batas(s, (nilai + 4) >> 3);
            tmp[tepiY - 1][x] = jepit(tmp[tepiY - 1][x] + nilai);
            tmp[tepiY][x] = jepit(tmp[tepiY][x] - nilai);
        }
    }

    // ---- IDCT VP3 ----

    private static int kali(int a, int b) {
        return (int) (((long) a * b) >> 16);
    }

    /**
     * IDCT 8x8 ke blok tujuan. tambah=false: tulis (intra, +128),
     * tambah=true: tambahkan. pemilih menentukan IDCT penuh,
     * IDCT10 (koefisien rendah), atau DC saja.
     */
    static void idct(byte[] tujuan, int langkah, int x0, int y0,
            int[] koef, int pemilih, boolean tambah) {
        if (tambah && pemilih <= 1) {
            int dc = (koef[0] + 15) >> 5;
            for (int y = 0; y < 8; y++)
                for (int x = 0; x < 8; x++) {
                    int i = (y0 + y) * langkah + x0 + x;
                    tujuan[i] = (byte) jepit((tujuan[i] & 0xFF) + dc);
                }
            java.util.Arrays.fill(koef, 0);
            return;
        }
        boolean sepuluh = pemilih <= 10 && pemilih != 1;
        int[] ip = koef.clone();
        int batasBaris = sepuluh ? 4 : 8;
        // Tahap pertama: per kolom koefisien (indeks 8*i + kolom)
        for (int kolom = 0; kolom < batasBaris; kolom++) {
            int[] v = new int[8];
            for (int i = 0; i < 8; i++) v[i] = ip[i * 8 + kolom];
            int[] h = ubahSatu(v, sepuluh, false, false);
            for (int i = 0; i < 8; i++) ip[i * 8 + kolom] = h[i];
        }
        // Tahap kedua: per baris, tulis piksel
        for (int baris = 0; baris < 8; baris++) {
            int[] v = new int[8];
            for (int i = 0; i < 8; i++) v[i] = ip[baris * 8 + i];
            boolean adaAc = false;
            for (int i = 1; i < 8; i++) if (v[i] != 0) adaAc = true;
            if (!sepuluh && !adaAc) {
                int nilai = 128 + ((46341 * v[0] + (8 << 16)) >> 20);
                int tambahDc = (46341 * v[0] + (8 << 16)) >> 20;
                for (int y = 0; y < 8; y++) {
                    int i = (y0 + y) * langkah + x0 + baris;
                    tujuan[i] = (byte) (tambah
                            ? jepit((tujuan[i] & 0xFF) + tambahDc)
                            : jepit(nilai));
                }
                continue;
            }
            if (sepuluh && v[0] == 0 && v[1] == 0 && v[2] == 0
                    && v[3] == 0) {
                if (!tambah)
                    for (int y = 0; y < 8; y++)
                        tujuan[(y0 + y) * langkah + x0 + baris] =
                                (byte) 128;
                continue;
            }
            int[] h = ubahSatu(v, sepuluh, true, !tambah);
            for (int y = 0; y < 8; y++) {
                int i = (y0 + y) * langkah + x0 + baris;
                int nilai = h[y] >> 4;
                tujuan[i] = (byte) (tambah
                        ? jepit((tujuan[i] & 0xFF) + nilai)
                        : jepit(nilai));
            }
        }
        java.util.Arrays.fill(koef, 0);
    }

    /** Satu tahap IDCT 1D VP3 (konstanta kosinus format). */
    private static int[] ubahSatu(int[] v, boolean sepuluh,
            boolean tahapKedua, boolean intra) {
        int v4 = sepuluh ? 0 : v[4];
        int v5 = sepuluh ? 0 : v[5];
        int v6 = sepuluh ? 0 : v[6];
        int v7 = sepuluh ? 0 : v[7];
        int a = kali(64277, v[1]) + kali(12785, v7);
        int b = kali(12785, v[1]) - kali(64277, v7);
        int c = kali(54491, v[3]) + kali(36410, v5);
        int d = kali(54491, v5) - kali(36410, v[3]);
        if (sepuluh) {
            a = kali(64277, v[1]);
            b = kali(12785, v[1]);
            c = kali(54491, v[3]);
            d = -kali(36410, v[3]);
        }
        int ad = kali(46341, a - c);
        int bd = kali(46341, b - d);
        int cd = a + c;
        int dd = b + d;
        int e, f;
        if (sepuluh) {
            e = kali(46341, v[0]);
            if (tahapKedua && intra) e += 16 * 128;
            f = e;
        } else {
            e = kali(46341, v[0] + v4);
            f = kali(46341, v[0] - v4);
            if (tahapKedua) {
                e += 8;
                f += 8;
                if (intra) {
                    e += 16 * 128;
                    f += 16 * 128;
                }
            }
        }
        int g = kali(60547, v[2]) + kali(25080, v6);
        int h = kali(25080, v[2]) - kali(60547, v6);
        if (sepuluh) {
            g = kali(60547, v[2]);
            h = kali(25080, v[2]);
        }
        int ed = e - g;
        int gd = e + g;
        int add = f + ad;
        int bdd = bd - h;
        int fd = f - ad;
        int hd = bd + h;
        if (sepuluh && tahapKedua) {
            gd += 8; add += 8; ed += 8; fd += 8;
        }
        return new int[] {gd + cd, add + hd, add - hd, ed + dd,
                ed - dd, fd + bdd, fd - bdd, gd - cd};
    }
}
