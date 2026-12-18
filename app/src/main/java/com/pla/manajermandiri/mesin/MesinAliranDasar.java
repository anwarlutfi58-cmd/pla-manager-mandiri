package com.pla.manajermandiri.mesin;

/** Fondasi pratinjau REAL TIME editor audio: parameter semua alat
 * (dibaca ulang tiap blok oleh MesinAliran, jadi mengubah kolom/
 * centang saat lagu berbunyi langsung terdengar tanpa render ulang
 * seluruh lagu), saringan biquad stereo berkeadaan yang koefisiennya
 * bisa diganti di tengah aliran, dan garis tunda stereo.
 * PCM float stereo interleaved, sama seperti mesin lain. */
abstract class MesinAliranDasar extends MesinAudioDasar {

    /** Potret nilai semua alat editor audio. Utas layar membuat
     * potret baru tiap kolom/centang berubah lalu memasangnya dengan
     * MesinAliran.aturParameter; utas suara membacanya tiap blok.
     * Nilai fisik (bukan poin penggeser), sudah dikonversi pemanggil
     * persis seperti rantai ekspor EditorAudioProses.proses(). */
    public static final class Parameter {
        // Potong
        public boolean potongAktif;
        public double potongMulaiDetik, potongSelesaiDetik;
        // Fade & Noise (pembersihan di awal rantai)
        public boolean declick, dengung, desis, highpass, watermark, hening;
        // Dinamika
        public boolean kompresorAktif;
        public double ambangDb = -30, rasio = 5.5, attackMs = 100, releaseMs = 500;
        public boolean multibandAktif;
        public double intensitasMb = 50;
        public boolean gateAktif;
        // Nada & Kecepatan (tempo faktor, nada semitone; 1/0 = asli)
        public double tempo = 1.0, nadaSemitone = 0;
        public boolean penstabil;
        // Vokal Pro
        public boolean doubler, whisper, breath, deesser, chorus, karaoke;
        public double autotunePersen = 0;
        // Efek Spesial
        public boolean robot, chipmunk, deep, telepon, radio, delapanD, tape, vinyl;
        // EQ & Master
        public boolean volumeAktif;
        public double volumePersen = 100;
        public double masteringPersen = 0;
        public boolean eqAktif;
        public final double[] eqDb = new double[16];
        public double limiterPersen = 0;
        public boolean limiterPengaman;
        public int ruanganIdx = 0;
        // Stereo
        public boolean panningAktif;
        public double panningPoin = 100;
        public boolean lebarAktif;
        public double lebarPersen = 0;
        public boolean tukarKanal;
        // Stereo Pro
        public boolean enhancerAktif;
        public double enhancerPersen = 50;
        public boolean widenerAktif;
        public double midPersen = 100, sidePersen = 100;
        // Loudness
        public boolean loudNorm, loudPeak, loudAgc;
        // Echo & Reverb
        public boolean ekoAktif;
        public double delayMs = 1000, feedbackPersen = 0;
        public boolean gemaAktif;
        public double ukuranRuangan = 50, kelembutanGema = 50;
        // 3D/Spatial
        public boolean tigaDAktif;
        public double rotasiHz = 0.12, intensitas3d = 50;
        public boolean arahUpDown;
        // Crossover 4-Way editor (persen frekuensi 0-100, volume 0-200)
        public boolean xoAktif;
        public final double[] xoF = new double[4];
        public final double[] xoV = new double[4];
        // Fade (di akhir rantai)
        public boolean fadeAktif;
        public double fadeInDetik = 0, fadeOutDetik = 0;
        // Resample (0 = sama dengan sumber)
        public int targetFs = 0;
        public boolean sox;
    }

    static double jepit(double v, double bawah, double atas, double cadangan) {
        return MesinKolomSaklar.jepitAman(v, bawah, atas, cadangan);
    }

    static double dbKeGain(double db) { return Math.pow(10, db / 20.0); }

    /** Sepasang biquad (kiri/kanan) berkeadaan; koefisien diganti
     * di tengah aliran tanpa mengosongkan keadaan, jadi perubahan
     * EQ/crossover/filter terdengar seketika tanpa bunyi putus. */
    static final class SaringanStereo {
        final Biquad kiri = new Biquad(), kanan = new Biquad();
        private double kunciA = Double.NaN, kunciB = Double.NaN, kunciC = Double.NaN;

        /** Pasang koefisien baru hanya bila kunci parameter berubah. */
        boolean pasang(double a, double b, double c, Biquad contoh) {
            if (a == kunciA && b == kunciB && c == kunciC) return false;
            kunciA = a; kunciB = b; kunciC = c;
            salin(contoh, kiri); salin(contoh, kanan);
            return true;
        }

        private static void salin(Biquad dari, Biquad ke) {
            ke.b0 = dari.b0; ke.b1 = dari.b1; ke.b2 = dari.b2;
            ke.a1 = dari.a1; ke.a2 = dari.a2;
        }

        void proses(float[] buf, int frame) {
            for (int i = 0; i < frame; i++) {
                buf[i * 2] = kiri.proses(buf[i * 2]);
                buf[i * 2 + 1] = kanan.proses(buf[i * 2 + 1]);
            }
        }

        /** Hasil saringan ke bufKeluar tanpa mengubah bufMasuk. */
        void prosesKe(float[] masuk, float[] keluar, int frame) {
            for (int i = 0; i < frame; i++) {
                keluar[i * 2] = kiri.proses(masuk[i * 2]);
                keluar[i * 2 + 1] = kanan.proses(masuk[i * 2 + 1]);
            }
        }

        void nolkan() {
            kiri.x1 = kiri.x2 = kiri.y1 = kiri.y2 = 0;
            kanan.x1 = kanan.x2 = kanan.y1 = kanan.y2 = 0;
        }
    }

    /** Garis tunda stereo melingkar (eko, doubler, chorus, gema). */
    static final class GarisTunda {
        final float[] cincin;
        int tulis = 0;

        GarisTunda(int frameMaks) { cincin = new float[Math.max(2, frameMaks) * 2]; }

        int kapasitas() { return cincin.length / 2; }

        /** Baca sampel tertunda sekian frame dari posisi tulis kini. */
        float baca(int tundaFrame, int kanal) {
            int idx = tulis - tundaFrame;
            int kap = kapasitas();
            idx %= kap; if (idx < 0) idx += kap;
            return cincin[idx * 2 + kanal];
        }

        /** Baca dengan interpolasi lurus (chorus bergoyang). */
        float bacaHalus(double tundaFrame, int kanal) {
            int utuh = (int) Math.floor(tundaFrame);
            double pecah = tundaFrame - utuh;
            float a = baca(utuh, kanal), b = baca(utuh + 1, kanal);
            return (float) (a + (b - a) * pecah);
        }

        void tulis(float kiri, float kanan) {
            cincin[tulis * 2] = kiri;
            cincin[tulis * 2 + 1] = kanan;
            tulis = (tulis + 1) % kapasitas();
        }

        void nolkan() {
            java.util.Arrays.fill(cincin, 0f);
            tulis = 0;
        }
    }

    /** Sampel aman: NaN/tak hingga jadi 0, langit lunak -1 dBTP
     * (0,891) persis LANGIT_AMAN ekspor, di atasnya diredam landai
     * tanh sampai maksimum 0,98 — tidak pernah pecah/jenuh. */
    static float aman(float x) {
        if (Float.isNaN(x) || Float.isInfinite(x)) return 0f;
        double a = Math.abs(x);
        if (a <= 0.8912509381337456) return x;
        double y = 0.8912509381337456
                + 0.0887 * Math.tanh((a - 0.8912509381337456) / 0.0887);
        return (float) (x < 0 ? -y : y);
    }
}
