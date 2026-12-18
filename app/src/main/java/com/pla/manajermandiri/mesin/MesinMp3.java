package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Encoder MP3 ditulis sendiri dari nol: MPEG-1 Audio Layer I.
 * Filterbank polyphase 32 subband dengan prototipe rancangan sendiri
 * (sinc berwindow Kaiser), alokasi bit per subband, scalefactor,
 * kuantisasi. Tanpa pustaka orang lain.
 *
 * Batas jujur: ini Layer I, bukan Layer III. Berkas .mp3-nya sah dan
 * bisa diputar pemutar MPEG audio; kualitasnya di bawah Layer III
 * pada bitrate sama, jadi pilihan bitrate disediakan sampai 320 kbps.
 */
public final class MesinMp3 {
    private MesinMp3() {}

    // Prototipe filterbank rancangan sendiri.
    static final double[] H = buatPrototipe();
    static double[] buatPrototipe() {
        int n = 512;
        double beta = 5.0, fc = 1.0 / 128.0;
        double[] h = new double[n];
        for (int i = 0; i < n; i++) {
            double m = i - (n - 1) / 2.0;
            double sinc = m == 0 ? 2 * fc : Math.sin(2 * Math.PI * fc * m) / (Math.PI * m);
            double t = 2.0 * i / (n - 1) - 1;
            double w = i0(beta * Math.sqrt(Math.max(0, 1 - t * t))) / i0(beta);
            h[i] = 2 * sinc * w;
        }
        return h;
    }
    static double i0(double x) {
        double s = 1, t = 1;
        for (int k = 1; k < 40; k++) { t *= (x / 2) * (x / 2) / (k * k); s += t; }
        return s;
    }

    /** Analisis polyphase: 32 sampel masuk, 32 sampel subband keluar. */
    static final class Analisis {
        final double[] buf = new double[512]; // buf[0] terbaru
        double[] blok(double[] x32) {
            System.arraycopy(buf, 0, buf, 32, 480);
            for (int i = 0; i < 32; i++) buf[i] = x32[31 - i];
            double[] y = new double[64];
            for (int i = 0; i < 64; i++) {
                double tot = 0;
                for (int j = 0; j < 8; j++)
                    tot += ((j % 2 == 0) ? 1 : -1) * H[64 * j + i] * buf[64 * j + i];
                y[i] = tot;
            }
            double[] s = new double[32];
            for (int k = 0; k < 32; k++) {
                double tot = 0;
                for (int i = 0; i < 64; i++)
                    tot += Math.cos((2 * k + 1) * (i - 16) * Math.PI / 64) * y[i];
                s[k] = tot;
            }
            return s;
        }
    }

    static final class PenulisBit {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        int acc = 0, n = 0;
        void tulis(int nilai, int bit) {
            for (int i = bit - 1; i >= 0; i--) {
                acc = (acc << 1) | ((nilai >> i) & 1);
                if (++n == 8) { out.write(acc); acc = 0; n = 0; }
            }
        }
        byte[] selesai(int total) {
            while (out.size() < total) {
                if (n > 0) { out.write(acc << (8 - n)); acc = 0; n = 0; }
                else out.write(0);
            }
            byte[] b = out.toByteArray();
            byte[] hasil = new byte[total];
            System.arraycopy(b, 0, hasil, 0, total);
            return hasil;
        }
    }

    static final double[] SF = new double[64];
    static { for (int i = 0; i < 64; i++) SF[i] = 2.0 * Math.pow(2, -i / 3.0); }

    static int indeksBitrate(int kbps) {
        int[] tabel = {0, 32, 64, 96, 128, 160, 192, 224, 256, 288, 320, 352, 384, 416, 448};
        for (int i = 1; i < tabel.length; i++) if (tabel[i] == kbps) return i;
        throw new IllegalArgumentException("Bitrate MP3 tidak dikenal: " + kbps);
    }
    static int indeksFs(int fs) {
        if (fs == 44100) return 0;
        if (fs == 48000) return 1;
        if (fs == 32000) return 2;
        throw new IllegalArgumentException("Sample rate MP3 harus 32000, 44100, atau 48000");
    }

    /**
     * Enkode PCM stereo interleaved menjadi MP3.
     * @param pcmStereo sampel -1..1, kiri/kanan bergantian
     * @param fs 32000/44100/48000
     * @param kbps 128/160/192/224/256/320 (pilihan editor)
     */
    public static byte[] enkode(float[] pcmStereo, int fs, int kbps) {
        int bitrate = kbps * 1000;
        int byteFrame = (12 * bitrate / fs) * 4;
        int jumlahSampel = pcmStereo.length / 2;
        Analisis anL = new Analisis(), anR = new Analisis();
        ByteArrayOutputStream hasil = new ByteArrayOutputStream();
        for (int awal = 0; awal < jumlahSampel; awal += 384) {
            double[][][] sub = new double[2][32][12];
            for (int t = 0; t < 12; t++) {
                double[] xl = new double[32], xr = new double[32];
                for (int i = 0; i < 32; i++) {
                    int pos = awal + t * 32 + i;
                    if (pos < jumlahSampel) {
                        xl[i] = pcmStereo[pos * 2];
                        xr[i] = pcmStereo[pos * 2 + 1];
                    }
                }
                double[] sl = anL.blok(xl), sr = anR.blok(xr);
                for (int k = 0; k < 32; k++) { sub[0][k][t] = sl[k]; sub[1][k][t] = sr[k]; }
            }
            double[] energi = new double[32];
            for (int k = 0; k < 32; k++)
                for (int ch = 0; ch < 2; ch++)
                    for (int t = 0; t < 12; t++)
                        energi[k] = Math.max(energi[k], Math.abs(sub[ch][k][t]));
            List<Integer> urut = new ArrayList<>();
            for (int k = 0; k < 32; k++) urut.add(k);
            urut.sort((a, b) -> Double.compare(energi[b], energi[a]));
            int[][] alokasi = new int[2][32];
            int sisa = byteFrame * 8 - 32 - 256;
            for (int putaran = 1; putaran <= 14; putaran++) {
                for (int k : urut) {
                    if (energi[k] < 0.002) continue;
                    int biaya = 24 + (putaran == 1 ? 12 : 0);
                    if (sisa >= biaya && alokasi[0][k] < 14) {
                        alokasi[0][k]++; alokasi[1][k]++; sisa -= biaya;
                    }
                }
            }
            PenulisBit bw = new PenulisBit();
            int hdr = (0x7FF << 21) | (3 << 19) | (3 << 17) | (1 << 16)
                    | (indeksBitrate(kbps) << 12) | (indeksFs(fs) << 10) | (1 << 2);
            bw.tulis(hdr, 32);
            for (int k = 0; k < 32; k++) { bw.tulis(alokasi[0][k], 4); bw.tulis(alokasi[1][k], 4); }
            int[][] sfIdx = new int[2][32];
            for (int k = 0; k < 32; k++) {
                for (int ch = 0; ch < 2; ch++) {
                    if (alokasi[ch][k] > 0) {
                        double maks = 0;
                        for (int t = 0; t < 12; t++) maks = Math.max(maks, Math.abs(sub[ch][k][t]));
                        int idx = 63;
                        for (int i = 0; i < 64; i++) if (SF[i] >= maks) idx = i;
                        sfIdx[ch][k] = idx;
                        bw.tulis(idx, 6);
                    }
                }
            }
            for (int t = 0; t < 12; t++) {
                for (int k = 0; k < 32; k++) {
                    for (int ch = 0; ch < 2; ch++) {
                        int nb = alokasi[ch][k];
                        if (nb > 0) {
                            double norm = sub[ch][k][t] / SF[sfIdx[ch][k]];
                            norm = Math.max(-1, Math.min(0.999999, norm));
                            int q = (int) ((norm + 1) / 2 * ((1 << nb) - 1));
                            bw.tulis(q, nb);
                        }
                    }
                }
            }
            byte[] frame = bw.selesai(byteFrame);
            hasil.write(frame, 0, frame.length);
        }
        return hasil.toByteArray();
    }

    /** Info frame pertama MP3 hasil enkode, untuk uji dan laporan. */
    public static final class Info {
        public int kbps, fs, byteFrame, jumlahFrame;
        public double detik;
    }
    public static Info periksa(byte[] mp3) {
        if (mp3.length < 4) throw new IllegalArgumentException("MP3 kosong");
        int hdr = ((mp3[0] & 0xFF) << 24) | ((mp3[1] & 0xFF) << 16)
                | ((mp3[2] & 0xFF) << 8) | (mp3[3] & 0xFF);
        if ((hdr >>> 21) != 0x7FF) throw new IllegalArgumentException("Bukan frame MP3");
        int[] tabel = {0, 32, 64, 96, 128, 160, 192, 224, 256, 288, 320, 352, 384, 416, 448};
        Info info = new Info();
        info.kbps = tabel[(hdr >> 12) & 15];
        int[] fss = {44100, 48000, 32000};
        info.fs = fss[(hdr >> 10) & 3];
        info.byteFrame = (12 * info.kbps * 1000 / info.fs) * 4;
        info.jumlahFrame = mp3.length / info.byteFrame;
        info.detik = info.jumlahFrame * 384.0 / info.fs;
        return info;
    }
}
