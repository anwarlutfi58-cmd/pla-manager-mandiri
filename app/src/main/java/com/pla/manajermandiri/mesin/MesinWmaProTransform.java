package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;

/**
 * Transformasi/dekorelasi kanal WMA Pro tulisan sendiri:
 * pengelompokan kanal subbingkai, matriks rotasi dari
 * bitstream atau matriks baku multikanal, penerapan per
 * pita faktor skala. Keadaan di MesinWmaPro.
 */
final class MesinWmaProTransform {
    private MesinWmaProTransform() {}

    // ===== Transformasi kanal =====

    static void uraiTransformasi(MesinWmaPro w,
            MesinWmaPro.Bit br) throws IOException {
        w.jumlahGrup = 0;
        // Bit transformasi dibaca bila total kanal > 1,
        // walau subbingkai ini hanya berisi satu kanal.
        if (w.kanal <= 1) return;
        int sisaKanal = w.jumlahKanalSub;
        if (br.ambil(1) != 0)
            throw new IOException("Bit transformasi kanal WMA "
                    + "Pro belum punya dekoder sendiri");
        while (sisaKanal > 0
                && w.jumlahGrup < w.jumlahKanalSub) {
            MesinWmaPro.Grup g = w.grup[w.jumlahGrup++];
            g.jumlahKanal = 0;
            g.transformasi = false;
            if (sisaKanal > 2) {
                for (int i = 0; i < w.jumlahKanalSub; i++) {
                    int c = w.kanalSub[i];
                    if (!w.ch[c].berkelompok
                            && br.ambil(1) != 0) {
                        g.kanal[g.jumlahKanal++] = c;
                        w.ch[c].berkelompok = true;
                    }
                }
            } else {
                g.jumlahKanal = sisaKanal;
                int n = 0;
                for (int i = 0; i < w.jumlahKanalSub; i++) {
                    int c = w.kanalSub[i];
                    if (!w.ch[c].berkelompok)
                        g.kanal[n++] = c;
                    w.ch[c].berkelompok = true;
                }
            }
            if (g.jumlahKanal == 2) {
                if (br.ambil(1) != 0) {
                    if (br.ambil(1) != 0)
                        throw new IOException("Jenis "
                                + "transformasi kanal WMA Pro "
                                + "tidak dikenal");
                } else {
                    g.transformasi = true;
                    float s = w.kanal == 2 ? 1f : 0.70703125f;
                    g.matriks[0] = s;
                    g.matriks[1] = -s;
                    g.matriks[2] = s;
                    g.matriks[3] = s;
                }
            } else if (g.jumlahKanal > 2) {
                if (br.ambil(1) != 0) {
                    g.transformasi = true;
                    if (br.ambil(1) != 0) {
                        uraiMatriks(w, br, g);
                    } else {
                        if (g.jumlahKanal > 6)
                            throw new IOException("Kanal "
                                    + "terkopling WMA Pro > 6 "
                                    + "belum punya dekoder sendiri");
                        int awal = MesinWmaProTabel
                                .MATRIKS_AWAL[g.jumlahKanal];
                        for (int i = 0; i < g.jumlahKanal
                                * g.jumlahKanal; i++)
                            g.matriks[i] = MesinWmaProTabel
                                    .matriks(awal + i);
                    }
                }
            }
            if (g.transformasi) {
                if (br.ambil(1) == 0) {
                    for (int i = 0; i < w.jumlahPitaKini; i++)
                        g.pitaTransformasi[i] =
                                br.ambil(1) != 0;
                } else Arrays.fill(g.pitaTransformasi, true);
            }
            sisaKanal -= g.jumlahKanal;
        }
    }

    private static void uraiMatriks(MesinWmaPro w,
            MesinWmaPro.Bit br, MesinWmaPro.Grup g) {
        int n = g.jumlahKanal;
        Arrays.fill(g.matriks, 0);
        int[] geserRotasi = new int[28];
        for (int i = 0; i < n * (n - 1) / 2; i++)
            geserRotasi[i] = br.ambil(6);
        for (int i = 0; i < n; i++)
            g.matriks[n * i + i] = br.ambil(1) != 0 ? 1 : -1;
        int geser = 0;
        for (int i = 1; i < n; i++) {
            for (int x = 0; x < i; x++) {
                int rot = geserRotasi[geser + x];
                double sinv, cosv;
                if (rot < 32) {
                    sinv = Math.sin(rot * Math.PI / 64);
                    cosv = Math.sin((32 - rot) * Math.PI / 64);
                } else {
                    sinv = Math.sin((64 - rot) * Math.PI / 64);
                    cosv = -Math.sin((rot - 32) * Math.PI / 64);
                }
                for (int y = 0; y < i + 1; y++) {
                    float v1 = g.matriks[x * n + y];
                    float v2 = g.matriks[i * n + y];
                    g.matriks[x * n + y] =
                            (float) (v1 * sinv - v2 * cosv);
                    g.matriks[i * n + y] =
                            (float) (v1 * cosv + v2 * sinv);
                }
            }
            geser += i;
        }
    }

    static void transformasiBalik(MesinWmaPro w) {
        for (int gi = 0; gi < w.jumlahGrup; gi++) {
            MesinWmaPro.Grup g = w.grup[gi];
            if (!g.transformasi) continue;
            int n = g.jumlahKanal;
            for (int pita = 0; pita < w.jumlahPitaKini; pita++) {
                int awal = w.geserPita[w.indeksTabelKini][pita];
                int akhir = Math.min(
                        w.geserPita[w.indeksTabelKini][pita + 1],
                        w.panjangSubKini);
                if (g.pitaTransformasi[pita]) {
                    for (int y = awal; y < akhir; y++) {
                        float[] data = new float[8];
                        for (int i = 0; i < n; i++) {
                            int c = g.kanal[i];
                            data[i] = w.ch[c].keluar[
                                    w.ch[c].geserKoef + y];
                        }
                        for (int i = 0; i < n; i++) {
                            float jumlah = 0;
                            for (int j = 0; j < n; j++)
                                jumlah += data[j]
                                        * g.matriks[i * n + j];
                            int c = g.kanal[i];
                            w.ch[c].keluar[w.ch[c].geserKoef + y]
                                    = jumlah;
                        }
                    }
                } else if (w.kanal == 2) {
                    for (int i = 0; i < n; i++) {
                        int c = g.kanal[i];
                        for (int y = awal; y < akhir; y++)
                            w.ch[c].keluar[w.ch[c].geserKoef + y]
                                    *= 181f / 128;
                    }
                }
            }
        }
    }

}
