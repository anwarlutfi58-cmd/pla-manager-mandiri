package com.pla.manajermandiri.mesin;

import java.util.*;

/**
 * Dekoder IW44 (BG44/FG44) tulisan sendiri menurut
 * spesifikasi DjVu v3 Appendix 1: irisan/pita/ember,
 * langkah kuantisasi per komponen, empat lintasan
 * keputusan (ember, koefisien, aktivasi, kenaikan),
 * konteks ZP 98 per komponen yang berlanjut antar-chunk,
 * passthru ambang 0x8000+3A/8, penataan koefisien
 * permutasi bit, transformasi wavelet invers skala
 * 16..1 (lifting genap, prediksi ganjil), dan konversi
 * YCbCr ke RGB integer. Keadaan disimpan antar-chunk.
 * Konteks ember menghitung koefisien induk bukan nol,
 * konteks aktivasi memakai bendera aktif ember itu
 * sendiri, nilai aktivasi 11/8 langkah, dan bit mantissa
 * kedua menyesuaikan dari 5/4 langkah. Bit 7 byte tunda
 * nol berarti kroma setengah resolusi: rekonstruksi
 * Cb/Cr berhenti di skala 2 lalu diduplikasi 2x2.
 */
final class MesinDokumenDjvuIw44 {
    private static final int[][] PITA_EMBER = {
            {0,0},{1,1},{2,2},{3,3},{4,7},
            {8,11},{12,15},{16,31},{32,47},{48,63}};
    private static final int[] LANGKAH_AWAL = {
            0x04000,0x08000,0x08000,0x10000,0x10000,0x10000,
            0x20000,0x20000,0x20000,0x40000,0x40000,0x40000,
            0x80000,0x40000,0x40000,0x80000};

    int lebar, tinggi, versiMayor, versiMinor, irisanTotal;
    boolean hitamPutih, mulai;
    private int komponen, blokX, blokY, tundaKroma;
    private boolean kromaSetengah;
    private int[][][] koefisien; // [komponen][blok][1024]
    private int[][] langkah;     // [komponen][16]
    private int[] pita;
    private final int[] konteks = new int[98 * 3];

    private static int indeksLangkah(int i) {
        if (i < 4) return i;
        if (i < 8) return 4;
        if (i < 12) return 5;
        if (i < 16) return 6;
        if (i < 32) return 7;
        if (i < 48) return 8;
        if (i < 64) return 9;
        if (i < 128) return 10;
        if (i < 192) return 11;
        if (i < 256) return 12;
        if (i < 512) return 13;
        if (i < 768) return 14;
        return 15;
    }

    /** Makan satu chunk BG44/FG44; chunk pertama berkepala penuh. */
    void makan(byte[] isi) throws Exception {
        if (isi.length < 2) throw new Exception("chunk IW44 terlalu kecil");
        int serial = isi[0] & 0xFF;
        int irisan = isi[1] & 0xFF;
        int p = 2;
        if (serial == 0) {
            if (isi.length < 9) throw new Exception("kepala IW44 terpotong");
            hitamPutih = (isi[2] & 0x80) != 0;
            versiMayor = isi[2] & 0x7F;
            versiMinor = isi[3] & 0xFF;
            lebar = MesinDokumenUtil.be16(isi, 4);
            tinggi = MesinDokumenUtil.be16(isi, 6);
            tundaKroma = isi[8] & 0x7F;
            kromaSetengah = (isi[8] & 0x80) == 0;
            p = 9;
            if (lebar <= 0 || tinggi <= 0
                    || (long) lebar * tinggi > 256L * 1024 * 1024)
                throw new Exception("ukuran IW44 tidak wajar");
            komponen = hitamPutih ? 1 : 3;
            blokX = (lebar + 31) / 32;
            blokY = (tinggi + 31) / 32;
            koefisien = new int[komponen][blokX * blokY][1024];
            langkah = new int[komponen][16];
            for (int c = 0; c < komponen; c++)
                langkah[c] = LANGKAH_AWAL.clone();
            pita = new int[komponen];
            Arrays.fill(konteks, 0);
            irisanTotal = 0;
            mulai = true;
        }
        if (!mulai) throw new Exception("chunk IW44 lanjutan tanpa awal");
        MesinBzz.Zp zp = new MesinBzz.Zp(
                Arrays.copyOfRange(isi, p, isi.length), konteks.length);
        System.arraycopy(konteks, 0, zp.konteks, 0, konteks.length);
        for (int s = 0; s < irisan; s++) {
            for (int c = 0; c < komponen; c++) {
                if (c > 0 && tundaKroma > 0) continue;
                dekodePita(zp, c, pita[c]);
            }
            for (int c = 0; c < komponen; c++) {
                if (c > 0 && tundaKroma > 0) continue;
                int band = pita[c];
                if (band == 0) {
                    for (int i = 0; i < 7; i++) langkah[c][i] /= 2;
                } else {
                    langkah[c][band + 6] /= 2;
                }
                pita[c] = (band + 1) % 10;
            }
            if (tundaKroma > 0) tundaKroma--;
            irisanTotal++;
        }
        System.arraycopy(zp.konteks, 0, konteks, 0, konteks.length);
    }

    private boolean[] bendera(int c, int blok, int dari, int sampai) {
        boolean aktif = false, potensial = false;
        for (int i = dari; i < sampai; i++) {
            int langkahI = langkah[c][indeksLangkah(i)];
            if (langkahI > 0 && langkahI < 0x8000) {
                if (koefisien[c][blok][i] != 0) aktif = true;
                else potensial = true;
            }
        }
        return new boolean[]{aktif, potensial};
    }

    private void dekodePita(MesinBzz.Zp zp, int c, int band) {
        int emberAwal = PITA_EMBER[band][0];
        int emberAkhir = PITA_EMBER[band][1];
        int jumlahEmber = emberAkhir - emberAwal + 1;
        int dasarCtx = c * 98;
        for (int by = 0; by < blokY; by++) {
            for (int bx = 0; bx < blokX; bx++) {
                int blok = by * blokX + bx;
                boolean[] benderaBand = bendera(c, blok,
                        emberAwal * 16, (emberAkhir + 1) * 16);
                boolean aktifBand = benderaBand[0];
                boolean dekodeEmber = true;
                if (jumlahEmber >= 16 && !aktifBand && benderaBand[1])
                    dekodeEmber = zp.dekode(dasarCtx) != 0;
                boolean[] emberDidekode = new boolean[64];
                Set<Integer> baru = new HashSet<>();
                if (dekodeEmber) {
                    for (int ember = emberAwal; ember <= emberAkhir;
                         ember++) {
                        boolean[] b = bendera(c, blok, ember * 16,
                                ember * 16 + 16);
                        if (!b[1]) continue;
                        int n0 = 0;
                        if (band != 0) {
                            int t = ember * 4;
                            for (int i = t; i < t + 4; i++)
                                if (koefisien[c][blok][i] != 0) n0++;
                            if (n0 > 3) n0 = 3;
                        }
                        int ctx = dasarCtx + 1 + band * 8
                                + (aktifBand ? 4 : 0) + n0;
                        emberDidekode[ember] = zp.dekode(ctx) != 0;
                    }
                    for (int ember = emberAwal; ember <= emberAkhir;
                         ember++) {
                        if (!emberDidekode[ember]) continue;
                        boolean aktifEmber = bendera(c, blok,
                                ember * 16, ember * 16 + 16)[0];
                        int np = 0;
                        for (int i = ember * 16; i < ember * 16 + 16; i++) {
                            int l = langkah[c][indeksLangkah(i)];
                            if (l > 0 && l < 0x8000
                                    && koefisien[c][blok][i] == 0) np++;
                        }
                        for (int i = ember * 16; i < ember * 16 + 16; i++) {
                            int l = langkah[c][indeksLangkah(i)];
                            if (!(l > 0 && l < 0x8000
                                    && koefisien[c][blok][i] == 0))
                                continue;
                            int ip = Math.min(7, np);
                            int ctx = dasarCtx + 81
                                    + (aktifEmber ? 8 : 0) + ip;
                            if (zp.dekode(ctx) != 0) {
                                int tanda = zp.dekodeLaluIw44() != 0
                                        ? -1 : 1;
                                koefisien[c][blok][i] = tanda * (l + l / 2 - l / 8);
                                baru.add(i);
                                np = 0;
                            } else if (np > 0) {
                                np--;
                            }
                        }
                    }
                }
                for (int ember = emberAwal; ember <= emberAkhir; ember++) {
                    for (int i = ember * 16; i < ember * 16 + 16; i++) {
                        if (baru.contains(i)) continue;
                        int l = langkah[c][indeksLangkah(i)];
                        int nilai = koefisien[c][blok][i];
                        if (!(l > 0 && l < 0x8000 && nilai != 0)) continue;
                        boolean kedua = Math.abs(nilai) <= 3 * l;
                        boolean naik = kedua
                                ? zp.dekode(dasarCtx + 97) != 0
                                : zp.dekodeLaluIw44() != 0;
                        int abs = Math.abs(nilai);
                        if (kedua) abs += l / 4;
                        abs += naik ? l / 2 : -l + l / 2;
                        if (!kedua && !naik) abs = Math.abs(nilai) - l / 2;
                        koefisien[c][blok][i] =
                                nilai > 0 ? abs : -abs;
                    }
                }
            }
        }
    }

    /** Rekonstruksi RGB dari koefisien kini. */
    int[] argb() {
        int[][] bidang = new int[komponen][];
        for (int c = 0; c < komponen; c++) bidang[c] = rekonstruksi(c);
        int[] hasil = new int[lebar * tinggi];
        for (int i = 0; i < hasil.length; i++) {
            int r, g, b;
            if (hitamPutih) {
                r = g = b = 127 - bidang[0][i];
            } else {
                int y = bidang[0][i], cb = bidang[1][i];
                int cr = bidang[2][i];
                int t1 = cb >> 2;
                int t2 = cr + (cr >> 1);
                int t3 = y + 128 - t1;
                r = y + 128 + t2;
                g = t3 - (t2 >> 1);
                b = t3 + (cb << 1);
            }
            hasil[i] = 0xFF000000 | (jepit(r) << 16)
                    | (jepit(g) << 8) | jepit(b);
        }
        return hasil;
    }

    private static int jepit(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private int[] rekonstruksi(int c) {
        // Array sebesar gambar, y dari bawah; koefisien di luar
        // batas gambar sesudah permutasi bit tidak dipakai.
        int[][] a = new int[tinggi][lebar];
        for (int by = 0; by < blokY; by++) {
            for (int bx = 0; bx < blokX; bx++) {
                int blok = by * blokX + bx;
                for (int i = 0; i < 1024; i++) {
                    int kolom = 0, baris = 0;
                    for (int bit = 0; bit < 10; bit += 2)
                        kolom |= ((i >> bit) & 1) << (4 - bit / 2);
                    for (int bit = 1; bit < 10; bit += 2)
                        baris |= ((i >> bit) & 1) << (4 - (bit - 1) / 2);
                    int x = bx * 32 + kolom, y = by * 32 + baris;
                    if (x < lebar && y < tinggi)
                        a[y][x] = koefisien[c][blok][i];
                }
            }
        }
        int skalaMin = (c > 0 && kromaSetengah) ? 2 : 1;
        for (int skala = 16; skala >= skalaMin; skala /= 2) {
            for (int x = 0; x < lebar; x += skala) {
                int[] kolom = new int[tinggi];
                for (int y = 0; y < tinggi; y++) kolom[y] = a[y][x];
                kolom = transformasiGaris(kolom, skala, false);
                for (int y = 0; y < tinggi; y++) a[y][x] = kolom[y];
            }
            for (int y = 0; y < tinggi; y += skala)
                a[y] = transformasiGaris(a[y].clone(), skala, true);
        }
        if (c > 0 && kromaSetengah) {
            for (int y = 0; y < tinggi; y += 2)
                for (int x = 0; x < lebar; x += 2) {
                    int v = a[y][x];
                    if (x + 1 < lebar) a[y][x + 1] = v;
                    if (y + 1 < tinggi) a[y + 1][x] = v;
                    if (x + 1 < lebar && y + 1 < tinggi)
                        a[y + 1][x + 1] = v;
                }
        }
        int[] hasil = new int[lebar * tinggi];
        for (int yAtas = 0; yAtas < tinggi; yAtas++) {
            int yBawah = tinggi - 1 - yAtas;
            for (int x = 0; x < lebar; x++) {
                int v = (a[yBawah][x] + 32) >> 6;
                hasil[yAtas * lebar + x] =
                        Math.max(-128, Math.min(127, v));
            }
        }
        return hasil;
    }

    /**
     * Satu garis pada skala tertentu: lifting indeks genap
     * dengan tetangga ganjil, lalu prediksi indeks ganjil
     * dari tetangga genap hasil lifting. Khusus lintasan
     * baris dengan kurang dari delapan sampel pada skala
     * itu, register tetangga kanan jauh dekoder referensi
     * mempertahankan koefisien ganjil terakhir (kecuali
     * sampel genap terakhir dari tujuh sampel), dan
     * tetangga kanan dekat mengulang tetangga kiri bila
     * ada sekurang-kurangnya lima sampel; inilah sebab
     * gradien mendatar kecil dulu selisih sampai 7 dari
     * ddjvu sedangkan gradien tegak dan lebar di atas
     * 112 piksel sudah persis.
     */
    private static int[] transformasiGaris(int[] garis, int skala,
                                           boolean baris) {
        List<Integer> indeks = new ArrayList<>();
        for (int i = 0; i < garis.length; i += skala) indeks.add(i);
        int n = indeks.size();
        int[] x = new int[n];
        for (int i = 0; i < n; i++) x[i] = garis[indeks.get(i)];
        int[] y = x.clone();
        for (int k = 0; k < n; k += 2) {
            int kiri = k - 1 >= 0 ? x[k - 1] : 0;
            int kanan = k + 1 < n ? x[k + 1]
                    : baris && n >= 5 && n < 8 && k > 0 ? x[k - 1] : 0;
            int jauhKiri = k - 3 >= 0 ? x[k - 3] : 0;
            int jauhKanan = k + 3 < n ? x[k + 3]
                    : baris && n >= 4 && n < 8 && !(n == 7 && k == 6)
                            ? x[n % 2 == 0 ? n - 1 : n - 2] : 0;
            y[k] = (short) (x[k] - ((9 * (kiri + kanan)
                    - (jauhKiri + jauhKanan) + 16) >> 5));
        }
        int[] hasilLifting = y.clone();
        for (int k = 1; k < n; k += 2) {
            if (k - 3 >= 0 && k + 3 < n) {
                y[k] = (short) (x[k] + ((9 * (hasilLifting[k - 1]
                        + hasilLifting[k + 1])
                        - (hasilLifting[k - 3]
                        + hasilLifting[k + 3]) + 8) >> 4));
            } else if (k + 1 < n) {
                y[k] = (short) (x[k] + ((hasilLifting[k - 1]
                        + hasilLifting[k + 1] + 1) >> 1));
            } else {
                y[k] = (short) (x[k] + hasilLifting[k - 1]);
            }
        }
        for (int i = 0; i < n; i++) garis[indeks.get(i)] = y[i];
        return garis;
    }
}
