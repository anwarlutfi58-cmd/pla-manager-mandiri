package com.pla.manajermandiri.mesin;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;

/** Sumber PCM stereo float yang dibaca bertahap, bukan ditampung
 * utuh di RAM. Render/encode lagu berapa pun panjangnya hanya
 * memakai penyangga blok kecil; data besar tinggal di berkas
 * mentah sementara di penyimpanan. Tidak ada batas buatan
 * ukuran/durasi: yang membatasi hanya ruang penyimpanan nyata. */
public final class MesinSumberPcm {
    private MesinSumberPcm() {}

    public interface Sumber {
        long totalFrame();
        /** Sampel interleaved pada indeks sampel (frame*2+kanal). */
        float sampel(long indeksSampel);
        /** Baca frameMaks frame mulai posFrame ke buf; kembalikan
         *  frame terbaca (0 bila habis). */
        int baca(long posFrame, float[] buf, int frameMaks);
    }

    public interface Kemajuan { void lapor(int persen); }

    public static Sumber dariArray(final float[] pcm) {
        final float[] a = pcm == null ? new float[0] : pcm;
        return new Sumber() {
            public long totalFrame() { return a.length / 2; }
            public float sampel(long i) {
                return i < 0 || i >= a.length ? 0f : a[(int) i];
            }
            public int baca(long pos, float[] buf, int maks) {
                long sisa = totalFrame() - pos;
                if (sisa <= 0) return 0;
                int n = (int) Math.min(maks, sisa);
                System.arraycopy(a, (int) pos * 2, buf, 0, n * 2);
                return n;
            }
        };
    }

    /** Berkas mentah float little-endian interleaved stereo.
     *  Ditulis blok demi blok, dibaca acak dengan cache satu blok
     *  (8192 frame = 64 KB), jadi memori tetap kecil. */
    public static final class BerkasMentah implements Sumber {
        private static final int BLOK = 8192;
        private final File berkas;
        private RandomAccessFile raf;
        private OutputStream keluar;
        private long frame = 0;
        private final float[] cache = new float[BLOK * 2];
        private long cachePos = -1;
        private int cacheFrame = 0;
        private final byte[] bufByte = new byte[BLOK * 8];

        public BerkasMentah(File berkas) { this.berkas = berkas; }

        public File berkas() { return berkas; }

        public void mulaiTulis() throws IOException {
            keluar = new BufferedOutputStream(
                    new FileOutputStream(berkas), 65536);
            frame = 0;
            cachePos = -1;
        }

        public void tulis(float[] buf, int frameTulis) throws IOException {
            int sisa = frameTulis, pos = 0;
            while (sisa > 0) {
                int n = Math.min(BLOK, sisa);
                for (int i = 0; i < n * 2; i++) {
                    int bit = Float.floatToIntBits(buf[pos * 2 + i]);
                    bufByte[i * 4] = (byte) bit;
                    bufByte[i * 4 + 1] = (byte) (bit >> 8);
                    bufByte[i * 4 + 2] = (byte) (bit >> 16);
                    bufByte[i * 4 + 3] = (byte) (bit >> 24);
                }
                keluar.write(bufByte, 0, n * 8);
                pos += n; sisa -= n; frame += n;
            }
        }

        public void selesaiTulis() throws IOException {
            if (keluar != null) { keluar.close(); keluar = null; }
            if (raf == null) raf = new RandomAccessFile(berkas, "r");
            cachePos = -1;
        }

        /** Buka berkas mentah yang sudah ada (frame dari ukuran). */
        public void buka() throws IOException {
            if (raf == null) raf = new RandomAccessFile(berkas, "r");
            frame = berkas.length() / 8;
            cachePos = -1;
        }

        public void tutup() {
            try { if (keluar != null) keluar.close(); } catch (Exception ignored) {}
            try { if (raf != null) raf.close(); } catch (Exception ignored) {}
            keluar = null; raf = null;
        }

        public long totalFrame() { return frame; }

        public float sampel(long indeks) {
            long pos = indeks / 2;
            if (pos < 0 || pos >= frame) return 0f;
            if (pos < cachePos || pos >= cachePos + cacheFrame) muat(pos);
            return cache[(int) (pos - cachePos) * 2 + (int) (indeks % 2)];
        }

        private void muat(long pos) {
            try {
                if (raf == null) raf = new RandomAccessFile(berkas, "r");
                long mulai = pos - pos % BLOK;
                int n = (int) Math.min(BLOK, frame - mulai);
                raf.seek(mulai * 8);
                raf.readFully(bufByte, 0, n * 8);
                for (int i = 0; i < n * 2; i++) {
                    int bit = (bufByte[i * 4] & 0xFF)
                            | ((bufByte[i * 4 + 1] & 0xFF) << 8)
                            | ((bufByte[i * 4 + 2] & 0xFF) << 16)
                            | (bufByte[i * 4 + 3] << 24);
                    cache[i] = Float.intBitsToFloat(bit);
                }
                cachePos = mulai; cacheFrame = n;
            } catch (IOException e) {
                throw new RuntimeException("berkas sementara tidak terbaca", e);
            }
        }

        public int baca(long pos, float[] buf, int maks) {
            long sisa = frame - pos;
            if (sisa <= 0) return 0;
            int n = (int) Math.min(maks, sisa);
            int terbaca = 0;
            while (terbaca < n) {
                long p = pos + terbaca;
                if (p < cachePos || p >= cachePos + cacheFrame) muat(p);
                int ambil = (int) Math.min(n - terbaca,
                        cachePos + cacheFrame - p);
                System.arraycopy(cache, (int) (p - cachePos) * 2,
                        buf, terbaca * 2, ambil * 2);
                terbaca += ambil;
            }
            return n;
        }
    }

    /** Sumber dengan gain tetap (penahan puncak/jaga level tanpa
     *  menyalin seluruh lagu). */
    public static Sumber gain(final Sumber dasar, final double gain) {
        if (gain == 1.0) return dasar;
        return new Sumber() {
            public long totalFrame() { return dasar.totalFrame(); }
            public float sampel(long i) {
                return (float) (dasar.sampel(i) * gain);
            }
            public int baca(long pos, float[] buf, int maks) {
                int n = dasar.baca(pos, buf, maks);
                for (int i = 0; i < n * 2; i++) buf[i] *= (float) gain;
                return n;
            }
        };
    }

    /** Puncak dan RMS dipindai bertahap, memori tetap kecil. */
    public static double[] puncakRms(Sumber s) {
        float[] buf = new float[8192 * 2];
        double puncak = 0, kuadrat = 0;
        long total = s.totalFrame(), pos = 0;
        while (pos < total) {
            int n = s.baca(pos, buf, 8192);
            if (n <= 0) break;
            for (int i = 0; i < n * 2; i++) {
                double v = buf[i];
                if (Math.abs(v) > puncak) puncak = Math.abs(v);
                kuadrat += v * v;
            }
            pos += n;
        }
        double rms = total == 0 ? 0 : Math.sqrt(kuadrat / (total * 2.0));
        return new double[]{puncak, rms};
    }

    /** Resample bertahap ke berkas mentah lain (interpolasi kubik,
     *  fase dijaga antar blok). Untuk ganti laju ekspor lagu
     *  panjang tanpa menampung salinan utuh. */
    public static void resampleKeBerkas(Sumber s, int fsDari, int fsKe,
                                        BerkasMentah tujuan,
                                        Kemajuan kemajuan) throws IOException {
        long totalDari = s.totalFrame();
        long totalKe = Math.round(totalDari * (double) fsKe / fsDari);
        float[] masuk = new float[8192 * 2];
        float[] keluar = new float[8192 * 2];
        long posMasuk = -1;
        int masukFrame = 0;
        double langkah = fsDari / (double) fsKe;
        tujuan.mulaiTulis();
        long ditulis = 0;
        while (ditulis < totalKe) {
            int n = (int) Math.min(8192, totalKe - ditulis);
            for (int i = 0; i < n; i++) {
                double pos = (ditulis + i) * langkah;
                long utuh = (long) Math.floor(pos);
                double pecah = pos - utuh;
                for (int c = 0; c < 2; c++) {
                    double y0 = sampelDi(s, utuh - 1, c);
                    double y1 = sampelDi(s, utuh, c);
                    double y2 = sampelDi(s, utuh + 1, c);
                    double y3 = sampelDi(s, utuh + 2, c);
                    double c1 = 0.5 * (y2 - y0);
                    double c2 = y0 - 2.5 * y1 + 2 * y2 - 0.5 * y3;
                    double c3 = 0.5 * (y3 - y0) + 1.5 * (y1 - y2);
                    keluar[i * 2 + c] = (float)
                            (((c3 * pecah + c2) * pecah + c1) * pecah + y1);
                }
            }
            tujuan.tulis(keluar, n);
            ditulis += n;
            if (kemajuan != null && totalKe > 0)
                kemajuan.lapor((int) (ditulis * 100 / totalKe));
        }
        tujuan.selesaiTulis();
    }

    private static float sampelDi(Sumber s, long frame, int kanal) {
        if (frame < 0 || frame >= s.totalFrame()) return 0f;
        return s.sampel(frame * 2 + kanal);
    }
}
