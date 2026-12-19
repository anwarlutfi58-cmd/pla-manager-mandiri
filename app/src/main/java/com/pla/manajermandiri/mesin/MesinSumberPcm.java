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

    /** Puncak/RMS array langsung satu lintasan (tanpa salinan
     *  blok); urutan penjumlahan sama dengan puncakRms(dariArray)
     *  jadi angkanya identik. */
    public static double[] puncakRmsArray(float[] pcm) {
        if (pcm == null) return new double[]{0, 0};
        long total = pcm.length / 2L;
        double puncak = 0, kuadrat = 0;
        int batas = (int) (total * 2);
        for (int i = 0; i < batas; i++) {
            double v = pcm[i];
            if (Math.abs(v) > puncak) puncak = Math.abs(v);
            kuadrat += v * v;
        }
        double rms = total == 0 ? 0 : Math.sqrt(kuadrat / (total * 2.0));
        return new double[]{puncak, rms};
    }

    /** Benar-benar netral: TIDAK ada alat yang mengubah sampel,
     *  durasi, atau menambah ekor, menurut syarat kerja tiap alat
     *  di MesinAliran/MesinAliranEfek. Nilai yang terbukti tidak
     *  bekerja (volume 100%, EQ semua 0 dB, panning tengah,
     *  widener mid/side 100%, crossover semua volume 0, 3D
     *  intensitas 0, fade 0 detik, penstabil tanpa nada,
     *  limiter pengaman tanpa dorongan gain, ruangan tanpa
     *  mastering, SoX tanpa ganti laju) tetap netral; nilai tak
     *  lazim/NaN dianggap TIDAK netral (jalur render lama).
     *  targetFs harus 0 (pemanggil mengisinya hanya bila laju
     *  render berbeda dari sumber). */
    public static boolean parameterNetral(MesinAliran.Parameter p) {
        if (p == null) return false;
        if (p.potongAktif && p.potongSelesaiDetik > 0) return false;
        if (p.declick || p.dengung || p.desis || p.highpass
                || p.watermark || p.hening) return false;
        if (p.kompresorAktif || p.multibandAktif || p.gateAktif)
            return false;
        if (!(p.tempo == 1.0) || !(p.nadaSemitone == 0)) return false;
        if (p.doubler || p.whisper || p.breath || p.deesser
                || p.chorus || p.karaoke) return false;
        if (!(p.autotunePersen == 0)) return false;
        if (p.robot || p.chipmunk || p.deep || p.telepon || p.radio
                || p.delapanD || p.tape || p.vinyl) return false;
        if (p.volumeAktif && !(p.volumePersen == 100)) return false;
        if (!(p.masteringPersen == 0)) return false;
        if (p.eqAktif) {
            for (double db : p.eqDb) if (!(db == 0)) return false;
        }
        if (!(p.limiterPersen == 0)) return false;
        if (p.panningAktif && !(p.panningPoin == 100)) return false;
        if (p.lebarAktif && !(p.lebarPersen == 0)) return false;
        if (p.tukarKanal) return false;
        if (p.enhancerAktif && !(p.enhancerPersen == 0)) return false;
        if (p.widenerAktif && (!(p.midPersen == 100)
                || !(p.sidePersen == 100))) return false;
        if (p.loudNorm || p.loudPeak || p.loudAgc) return false;
        // Eko/gema juga menambah ekor 2 detik walau campurannya
        // kecil/nol, jadi aktif saja sudah tidak netral.
        if (p.ekoAktif || p.gemaAktif) return false;
        if (p.tigaDAktif && !(p.intensitas3d == 0)) return false;
        if (p.xoAktif) {
            for (double v : p.xoV) if (!(v <= 0)) return false;
        }
        if (p.fadeAktif && (!(p.fadeInDetik == 0)
                || !(p.fadeOutDetik == 0))) return false;
        if (p.targetFs != 0) return false;
        return true;
    }

    /** Sumber langsung untuk parameter netral, TANPA render,
     *  berkas mentah, dan pindai ulang: hasil sampelnya sama
     *  persis pipa lama (render MesinAliran netral + gain langit
     *  ekspor). Render netral hanya menerapkan langit lunak
     *  aman() dua kali (selesaiBlok lalu resampleKe rasio 1) dan
     *  ekspor menurunkan gain bila puncak hasil melewati
     *  LANGIT_AMAN; keduanya ditiru di sini dari satu pindai
     *  puncak array di memori. Puncak di bawah langit dan semua
     *  sampel hingga: sumber array apa adanya (identik persis).
     *  NaN/tak hingga menjadi 0 persis aman(). */
    public static Sumber langsungNetral(final float[] pcm) {
        final float[] a = pcm == null ? new float[0] : pcm;
        double puncakSumber = 0, puncakHasil = 0;
        boolean perluWrapper = false;
        int batas = (a.length / 2) * 2;
        for (int i = 0; i < batas; i++) {
            float v = a[i];
            // Render lama mengubah NaN/tak hingga jadi 0 dan
            // -0.0 jadi +0.0 (interpolasi resample rasio 1);
            // keduanya ditiru wrapper supaya identik sampai bit.
            if (Float.isNaN(v) || Float.isInfinite(v)
                    || (v == 0 && Float.floatToIntBits(v) != 0)) {
                perluWrapper = true;
                if (Float.isNaN(v) || Float.isInfinite(v)) continue;
            }
            double av = Math.abs(v);
            if (av > puncakSumber) puncakSumber = av;
            double hasil = av <= MesinAudio.LANGIT_AMAN ? av
                    : Math.abs(MesinAliranDasar.aman(
                            MesinAliranDasar.aman(v)));
            if (hasil > puncakHasil) puncakHasil = hasil;
        }
        if (!perluWrapper && puncakSumber <= MesinAudio.LANGIT_AMAN)
            return dariArray(a);
        final double gain = puncakHasil > MesinAudio.LANGIT_AMAN
                ? MesinAudio.LANGIT_AMAN / puncakHasil : 1.0;
        return new Sumber() {
            public long totalFrame() { return a.length / 2; }
            // -0.0 di render lama: interpolasi resample rasio 1
            // y = a + (b-a)*0 membuat tandanya mengikuti sampel
            // berikutnya sekanal (b negatif/-0.0 -> -0.0, selain
            // itu +0.0; di ujung blok tengah 1024 frame dan
            // frame terakhir b = a -> +0.0). Ditiru persis
            // supaya identik sampai bit, bukan hanya nilainya.
            private float nolTepat(float v, long indeks) {
                if (v != 0 || Float.floatToIntBits(v) == 0) return v;
                long frame = indeks / 2;
                if (frame % MesinAliran.BLOK == MesinAliran.BLOK - 1
                        || frame + 1 >= totalFrame()) return 0f;
                float berikut = a[(int) indeks + 2];
                boolean negatif = berikut < 0
                        || (berikut == 0
                                && Float.floatToIntBits(berikut) != 0);
                return negatif ? v : 0f;
            }
            public float sampel(long i) {
                if (i < 0 || i >= a.length) return 0f;
                float v = MesinAliranDasar.aman(
                        MesinAliranDasar.aman(a[(int) i]));
                return (float) (nolTepat(v, i) * gain);
            }
            public int baca(long pos, float[] buf, int maks) {
                long sisa = totalFrame() - pos;
                if (sisa <= 0) return 0;
                int n = (int) Math.min(maks, sisa);
                System.arraycopy(a, (int) pos * 2, buf, 0, n * 2);
                for (int i = 0; i < n * 2; i++) {
                    buf[i] = nolTepat(MesinAliranDasar.aman(
                            MesinAliranDasar.aman(buf[i])),
                            pos * 2 + i);
                    buf[i] *= (float) gain;
                }
                return n;
            }
        };
    }

    /** Resample bertahap ke berkas mentah lain (interpolasi kubik,
     *  fase dijaga antar blok). Untuk ganti laju ekspor lagu
     *  panjang tanpa menampung salinan utuh. Sumber dibaca lewat
     *  jendela blok 16384 frame yang bergeser maju (bukan
     *  sampel() per sampel dengan bagi/modulo dan cache berkas
     *  per panggilan); rumus kubik dan sampel tepinya sama
     *  persis, jadi hasil identik. Memori tetap kecil. */
    public static void resampleKeBerkas(Sumber s, int fsDari, int fsKe,
                                        BerkasMentah tujuan,
                                        Kemajuan kemajuan) throws IOException {
        long totalDari = s.totalFrame();
        long totalKe = Math.round(totalDari * (double) fsKe / fsDari);
        float[] keluar = new float[8192 * 2];
        float[] jendela = new float[16384 * 2];
        float[] isi = new float[8192 * 2];
        long jendelaPos = -1;
        int jendelaFrame = 0;
        double langkah = fsDari / (double) fsKe;
        tujuan.mulaiTulis();
        long ditulis = 0;
        while (ditulis < totalKe) {
            int n = (int) Math.min(8192, totalKe - ditulis);
            for (int i = 0; i < n; i++) {
                double pos = (ditulis + i) * langkah;
                long utuh = (long) Math.floor(pos);
                double pecah = pos - utuh;
                // Pastikan jendela menampung utuh-1 .. utuh+2.
                // Jendela digeser (sisa ekor dipertahankan) lalu
                // diisi dari posisi berikutnya, jadi tiap blok
                // sumber dibaca sekali, tidak dibaca ulang.
                if (utuh - 1 < jendelaPos
                        || utuh + 2 >= jendelaPos + jendelaFrame) {
                    long mulai = Math.max(0, utuh - 1);
                    if (mulai >= jendelaPos
                            && mulai < jendelaPos + jendelaFrame) {
                        int sisa = (int) (jendelaPos + jendelaFrame
                                - mulai);
                        System.arraycopy(jendela,
                                (int) (mulai - jendelaPos) * 2,
                                jendela, 0, sisa * 2);
                        jendelaPos = mulai;
                        jendelaFrame = sisa;
                    } else {
                        jendelaPos = mulai;
                        jendelaFrame = 0;
                    }
                    while (jendelaFrame < 16384
                            && jendelaPos + jendelaFrame < totalDari) {
                        int dapat = s.baca(jendelaPos + jendelaFrame,
                                isi, Math.min(8192,
                                        16384 - jendelaFrame));
                        if (dapat <= 0) break;
                        System.arraycopy(isi, 0, jendela,
                                jendelaFrame * 2, dapat * 2);
                        jendelaFrame += dapat;
                    }
                }
                for (int c = 0; c < 2; c++) {
                    double y0 = sampelJendela(jendela, jendelaPos,
                            jendelaFrame, totalDari, utuh - 1, c);
                    double y1 = sampelJendela(jendela, jendelaPos,
                            jendelaFrame, totalDari, utuh, c);
                    double y2 = sampelJendela(jendela, jendelaPos,
                            jendelaFrame, totalDari, utuh + 1, c);
                    double y3 = sampelJendela(jendela, jendelaPos,
                            jendelaFrame, totalDari, utuh + 2, c);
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

    private static float sampelJendela(float[] jendela, long jendelaPos,
                                       int jendelaFrame, long total,
                                       long frame, int kanal) {
        if (frame < 0 || frame >= total) return 0f;
        long idx = frame - jendelaPos;
        if (idx < 0 || idx >= jendelaFrame) return 0f;
        return jendela[(int) idx * 2 + kanal];
    }
}
