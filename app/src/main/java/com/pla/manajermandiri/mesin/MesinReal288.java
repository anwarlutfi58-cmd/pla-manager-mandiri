package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Dekoder RealAudio 28.8K (G.728 LD-CELP) tulisan sendiri:
 * bingkai 38 byte berisi 32 blok 5 sampel mono 8000 Hz, gain
 * 3 bit dan indeks buku kode 6/7 bit per blok, prediksi gain
 * logaritmik dan sintesis LPC orde 36 yang koefisiennya
 * dihitung mundur (backward) dari riwayat bunyi tiap 8 blok
 * dengan jendela hibrida dan Levinson-Durbin. Konstanta
 * format di MesinReal288Tabel.
 */
final class MesinReal288 {
    private MesinReal288() {}

    private final float[] lpcBunyi = new float[36];
    private final float[] lpcGain = new float[10];
    private final float[] riwayatBunyi = new float[111];
    private final float[] rekursifBunyi = new float[37];
    private final float[] riwayatGain = new float[38];
    private final float[] rekursifGain = new float[11];

    static MesinDekodePcm.Hasil dekode(List<byte[]> paket,
            String wadah) throws IOException {
        MesinReal288 d = new MesinReal288();
        List<float[]> keluar = new ArrayList<>();
        for (byte[] pkt : paket) {
            for (int p = 0; p + 38 <= pkt.length; p += 38) {
                float[] bingkai = new float[160];
                d.dekodeBingkai(pkt, p, bingkai);
                keluar.add(bingkai);
            }
        }
        if (keluar.isEmpty())
            throw new IOException(wadah
                    + " RealAudio 28.8K tanpa bingkai sah");
        float[] mono = new float[keluar.size() * 160];
        int pos = 0;
        for (float[] f : keluar) {
            System.arraycopy(f, 0, mono, pos, 160);
            pos += 160;
        }
        return MesinDekodePcm.hasilStereo(mono, 1, 8000,
                wadah + " RealAudio 2 (28.8K)", 0);
    }

    private void dekodeBingkai(byte[] buf, int awal, float[] keluar) {
        int[] bitPos = {0};
        for (int i = 0; i < 32; i++) {
            float gain = MesinReal288Tabel.AMP[
                    ambilBit(buf, awal, bitPos, 3)];
            int kode = ambilBit(buf, awal, bitPos, 6 + (i & 1));
            dekodeBlok(gain, kode);
            System.arraycopy(riwayatBunyi, 106, keluar, i * 5, 5);
            if ((i & 7) == 3) {
                saringMundur(riwayatBunyi, rekursifBunyi,
                        MesinReal288Tabel.JENDELA_SINTESIS, lpcBunyi,
                        MesinReal288Tabel.LEBAR_SINTESIS,
                        36, 40, 35, 70);
                saringMundur(riwayatGain, rekursifGain,
                        MesinReal288Tabel.JENDELA_GAIN, lpcGain,
                        MesinReal288Tabel.LEBAR_GAIN,
                        10, 8, 20, 28);
            }
        }
    }

    /** Bit urutan-terkecil-dulu (pembaca bit LE format ini). */
    private static int ambilBit(byte[] buf, int awal, int[] pos,
            int n) {
        int v = 0;
        for (int i = 0; i < n; i++) {
            int p = pos[0]++;
            int bit = (buf[awal + (p >> 3)] >> (p & 7)) & 1;
            v |= bit << i;
        }
        return v;
    }

    private void dekodeBlok(float gain, int kode) {
        // Geser riwayat bunyi: blok kini di indeks 106.
        System.arraycopy(riwayatBunyi, 75, riwayatBunyi, 70, 36);
        float jumlah = 32.0f;
        for (int i = 0; i < 10; i++)
            jumlah -= riwayatGain[37 - i] * lpcGain[i];
        jumlah = Math.max(0, Math.min(60, jumlah));
        double skala = Math.exp(jumlah * 0.1151292546497) * gain
                * (1.0 / (1 << 23));
        float[] buffer = new float[5];
        for (int i = 0; i < 5; i++)
            buffer[i] = (float) (MesinReal288Tabel.KODE[kode * 5 + i]
                    * skala);
        float energi = 0;
        for (float v : buffer) energi += v * v;
        energi = Math.max(energi, 5.0f / (1 << 24));
        System.arraycopy(riwayatGain, 29, riwayatGain, 28, 9);
        riwayatGain[37] = (float) (10 * Math.log10(energi)
                + (10 * Math.log10((1 << 24) / 5.0) - 32));
        // Sintesis LPC orde 36 ke blok kini (riwayat 106..110,
        // sampel sebelumnya di 105, 104, ...).
        for (int n = 0; n < 5; n++) {
            float v = buffer[n];
            for (int i = 1; i <= 36; i++)
                v -= lpcBunyi[i - 1] * riwayatBunyi[106 + n - i];
            riwayatBunyi[106 + n] = v;
        }
    }

    private void saringMundur(float[] riwayat, float[] rekursif,
            float[] jendela, float[] lpc, float[] lebar,
            int orde, int n, int nonRekursif, int geser) {
        float[] kerja = new float[orde + n + nonRekursif];
        for (int i = 0; i < kerja.length; i++)
            kerja[i] = jendela[i] * riwayat[i];
        float[] sementara = new float[orde + 1];
        for (int i = 0; i <= orde; i++) {
            float buffer1 = 0, buffer2 = 0;
            for (int j = 0; j < n; j++)
                buffer1 += kerja[orde + j] * kerja[orde + j - i];
            for (int j = 0; j < nonRekursif; j++)
                buffer2 += kerja[orde + n + j]
                        * kerja[orde + n + j - i];
            rekursif[i] = rekursif[i] * 0.5625f + buffer1;
            sementara[i] = rekursif[i] + buffer2;
        }
        sementara[0] *= 257.0f / 256.0f;
        if (hitungLpc(sementara, orde, lpc) == 0)
            for (int i = 0; i < orde; i++) lpc[i] *= lebar[i];
        System.arraycopy(riwayat, n, riwayat, 0, geser);
    }

    /** Levinson-Durbin dari autokorelasi; -1 bila gagal. */
    private static int hitungLpc(float[] autokorelasi, int orde,
            float[] lpc) {
        float galat = autokorelasi[0];
        if (autokorelasi[orde] == 0 || galat <= 0) return -1;
        float[] terakhir = new float[orde];
        for (int i = 0; i < orde; i++) {
            float r = -autokorelasi[i + 1];
            for (int j = 0; j < i; j++)
                r -= terakhir[j] * autokorelasi[i - j];
            if (galat != 0) r /= galat;
            galat *= 1.0f - r * r;
            lpc[i] = r;
            for (int j = 0; j < (i + 1) >> 1; j++) {
                float f = terakhir[j];
                float b = terakhir[i - 1 - j];
                lpc[j] = f + r * b;
                lpc[i - 1 - j] = b + r * f;
            }
            if (galat < 0) return -1;
            System.arraycopy(lpc, 0, terakhir, 0, orde);
        }
        return 0;
    }
}
