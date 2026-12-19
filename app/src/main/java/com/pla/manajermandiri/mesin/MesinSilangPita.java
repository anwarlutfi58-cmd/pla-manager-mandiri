package com.pla.manajermandiri.mesin;

/** Silang pita (crossover) Linkwitz-Riley 4 orde buatan sendiri:
 * dua biquad Butterworth Q=1/sqrt(2) berurutan per sisi, jumlah
 * rendah+tinggi rata magnitudonya. Dipakai memisah lagu jadi
 * pita rendah/tengah/tinggi untuk phase vocoder multi-resolusi:
 * bass diolah jendela besar (resolusi frekuensi rapat, harmonik
 * rendah tidak saling mengoles), tinggi jendela kecil (serangan
 * dan desis tidak smear). Satu jendela untuk semua frekuensi
 * adalah sebab kualitas turun: 2048 @44,1 kHz lebar bin 21,5 Hz
 * tidak memisahkan harmonik bass 40-80 Hz, sedangkan 4096
 * mengoles vokal/transient 93 ms. */
final class MesinSilangPita {
    /** Satu biquad RBJ (lowpass/highpass) stereo berkeadaan. */
    static final class Biquad {
        private final double b0, b1, b2, a1, a2;
        private double x1l, x2l, y1l, y2l, x1r, x2r, y1r, y2r;
        Biquad(double potongHz, int fs, boolean rendah) {
            double w = 2 * Math.PI * Math.min(potongHz, fs * 0.45) / fs;
            double alfa = Math.sin(w) / (2 * 0.7071067811865476);
            double cw = Math.cos(w), a0 = 1 + alfa;
            if (rendah) {
                b0 = (1 - cw) / 2 / a0; b1 = (1 - cw) / a0; b2 = b0;
            } else {
                b0 = (1 + cw) / 2 / a0; b1 = -(1 + cw) / a0; b2 = b0;
            }
            a1 = -2 * cw / a0; a2 = (1 - alfa) / a0;
        }
        void reset() { x1l = x2l = y1l = y2l = x1r = x2r = y1r = y2r = 0; }
        double kiri(double x) {
            double y = b0 * x + b1 * x1l + b2 * x2l - a1 * y1l - a2 * y2l;
            x2l = x1l; x1l = x; y2l = y1l; y1l = y;
            return y;
        }
        double kanan(double x) {
            double y = b0 * x + b1 * x1r + b2 * x2r - a1 * y1r - a2 * y2r;
            x2r = x1r; x1r = x; y2r = y1r; y1r = y;
            return y;
        }
    }

    /** Biquad peaking RBJ stereo berkeadaan (kompensasi
     *  spektral aliran: gain sama kedua kanal, posisi stereo
     *  tidak bergeser). */
    static final class Puncak {
        private final double b0, b1, b2, a1, a2;
        private double x1l, x2l, y1l, y2l, x1r, x2r, y1r, y2r;
        Puncak(double tengahHz, double q, double gainDb, int fs) {
            double w = 2 * Math.PI * Math.min(tengahHz, fs * 0.45) / fs;
            double alfa = Math.sin(w) / (2 * q);
            double cw = Math.cos(w);
            double a = Math.pow(10, gainDb / 40);
            double a0 = 1 + alfa / a;
            b0 = (1 + alfa * a) / a0;
            b1 = -2 * cw / a0;
            b2 = (1 - alfa * a) / a0;
            a1 = -2 * cw / a0;
            a2 = (1 - alfa / a) / a0;
        }
        void reset() { x1l = x2l = y1l = y2l = x1r = x2r = y1r = y2r = 0; }
        double kiri(double x) {
            double y = b0 * x + b1 * x1l + b2 * x2l - a1 * y1l - a2 * y2l;
            x2l = x1l; x1l = x; y2l = y1l; y1l = y;
            return y;
        }
        double kanan(double x) {
            double y = b0 * x + b1 * x1r + b2 * x2r - a1 * y1r - a2 * y2r;
            x2r = x1r; x1r = x; y2r = y1r; y1r = y;
            return y;
        }
    }

    /** Pemisah 3 pita berkeadaan (aliran maupun luring):
     * rendah <250 Hz, tengah 250-2500 Hz, tinggi >2500 Hz. */
    static final class Pisah3 {
        private final Biquad lo1, lo2, hi1, hi2, mid1, mid2, atas1, atas2;
        Pisah3(int fs) {
            lo1 = new Biquad(250, fs, true); lo2 = new Biquad(250, fs, true);
            hi1 = new Biquad(250, fs, false); hi2 = new Biquad(250, fs, false);
            mid1 = new Biquad(2500, fs, true); mid2 = new Biquad(2500, fs, true);
            atas1 = new Biquad(2500, fs, false); atas2 = new Biquad(2500, fs, false);
        }
        void reset() {
            lo1.reset(); lo2.reset(); hi1.reset(); hi2.reset();
            mid1.reset(); mid2.reset(); atas1.reset(); atas2.reset();
        }
        /** Satu frame masuk -> tiga frame keluar [rendah,tengah,tinggi]
         *  ditulis ke keluar[0..5] sebagai L,R berurutan. */
        void proses(double l, double r, float[] keluar) {
            double loL = lo2.kiri(lo1.kiri(l)), loR = lo2.kanan(lo1.kanan(r));
            double sisaL = hi2.kiri(hi1.kiri(l)), sisaR = hi2.kanan(hi1.kanan(r));
            double midL = mid2.kiri(mid1.kiri(sisaL));
            double midR = mid2.kanan(mid1.kanan(sisaR));
            double hiL = atas2.kiri(atas1.kiri(sisaL));
            double hiR = atas2.kanan(atas1.kanan(sisaR));
            keluar[0] = (float) loL; keluar[1] = (float) loR;
            keluar[2] = (float) midL; keluar[3] = (float) midR;
            keluar[4] = (float) hiL; keluar[5] = (float) hiR;
        }
    }

    /** Pisah luring seluruh sinyal jadi 3 pita stereo. */
    static float[][] pisah(float[] in, int fs) {
        float[][] pita = new float[3][in.length];
        Pisah3 p = new Pisah3(fs);
        float[] tmp = new float[6];
        for (int i = 0; i + 1 < in.length; i += 2) {
            p.proses(in[i], in[i + 1], tmp);
            for (int b = 0; b < 3; b++) {
                pita[b][i] = tmp[b * 2];
                pita[b][i + 1] = tmp[b * 2 + 1];
            }
        }
        return pita;
    }

    /** Ukuran jendela/hop per pita menurut fs: rendah 4096/512,
     *  tengah 2048/256, tinggi 1024/128 pada 44,1 kHz (A/B
     *  terukur LSD spektral 831 lawan 862 hop dua kalinya dan
     *  992 satu jendela 2048/256; hop besar juga envelope
     *  pratinjau berdenyut phasiness, jadi hop rapat ini yang
     *  dipakai, trigonometri cepat menjaga CPU-nya). */
    static int[][] jendelaPita(int fs) {
        if (fs > 60000) return new int[][]{{8192, 1024}, {4096, 512}, {2048, 256}};
        if (fs >= 32000) return new int[][]{{4096, 512}, {2048, 256}, {1024, 128}};
        if (fs >= 16000) return new int[][]{{2048, 256}, {1024, 128}, {512, 64}};
        return new int[][]{{1024, 128}, {512, 64}, {256, 32}};
    }
}
