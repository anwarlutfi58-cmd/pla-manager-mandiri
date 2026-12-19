package com.pla.manajermandiri.mesin;

/** Keadaan + proses per blok semua alat editor audio untuk
 * pratinjau REAL TIME. Setiap metode membaca Parameter terkini
 * pada blok itu juga: centang/kolom yang diubah Bos saat lagu
 * berbunyi langsung berlaku pada blok berikutnya (≤1024 frame),
 * tanpa render ulang, tanpa berhenti, tanpa salinan lagu penuh.
 * Urutan tahap sama dengan rantai ekspor; ekspor tetap memakai
 * rantai luring persis lama, berkas ini hanya pratinjau. */
final class MesinAliranEfek extends MesinAliranDasar {
    private final int fs;

    // Pra-nada: pembersihan + dinamika
    private final SaringanStereo takik50 = new SaringanStereo();
    private final SaringanStereo takik100 = new SaringanStereo();
    private final SaringanStereo desisLp = new SaringanStereo();
    private final SaringanStereo hp1 = new SaringanStereo(), hp2 = new SaringanStereo();
    private final SaringanStereo wm1 = new SaringanStereo(), wm2 = new SaringanStereo();
    private float klikPrevL, klikPrevR;
    private double envKomp, envGate, gainGate = 1;
    private final SaringanStereo mbLp = new SaringanStereo();
    private final SaringanStereo mbHpTengah = new SaringanStereo();
    private final SaringanStereo mbLpTengah = new SaringanStereo();
    private final SaringanStereo mbHp = new SaringanStereo();
    private final float[] mbRendah, mbTengah, mbTinggi;
    private final double[] envMb = new double[3];

    // Pasca-nada
    private double envAgc, gainAgc = 1, envPenstabil, gainPenstabil = 1;
    private final GarisTunda tundaDoubler, tundaChorus;
    private double faseChorus;
    private final SaringanStereo whisperHp = new SaringanStereo();
    private final SaringanStereo whisperLp = new SaringanStereo();
    private double envBreath, gainBreath = 1;
    private final SaringanStereo deessSibHp = new SaringanStereo();
    private final SaringanStereo deessSibLp = new SaringanStereo();
    private final SaringanStereo deessBadan1 = new SaringanStereo();
    private final SaringanStereo deessBadan2 = new SaringanStereo();
    private final SaringanStereo deessEq = new SaringanStereo();
    private double envDeessS, envDeessB, dbDeess;
    private final double[] phaserX = new double[8], phaserY = new double[8];
    private double faseRobot, fase8d;
    private final SaringanStereo telHp = new SaringanStereo(), telLp = new SaringanStereo();
    private final SaringanStereo radioHp = new SaringanStereo(), radioLp = new SaringanStereo();
    private double envRadio;
    private final java.util.Random acakVinyl = new java.util.Random(12345);
    private double klikVinyl;
    private double gainVolume = 1;
    private final SaringanStereo masterShelf = new SaringanStereo();
    private final SaringanStereo[] eq = new SaringanStereo[16];
    private double envLimiter, gainLimiter = 1;
    private final Gema gemaRuangan, gemaUtama;
    private double panKiri = 1, panKanan = 1;
    // Pelebar stereo: pembangkit side terdekorelasi dari mid
    // (Hilbert 90 derajat + highpass) + taksiran energi mid/side
    // untuk kompensasi RMS. Hanya bekerja saat pengguna
    // mengaktifkan lebar/enhancer/widener yang melebar.
    private final double[] hilbertKoef = new double[255];
    private final float[] hilbertGaris = new float[256];
    private int hilbertIdx;
    private final Biquad hpLebar;
    private double envMidLebar, envSideLebar, gainLebarComp = 1;
    // Keseimbangan pelebar: energi masuk/keluar per kanal dan
    // gain penyeimbang supaya rasio RMS L/R asli dipertahankan
    // persis (kiri kiri, kanan kanan, tengah tengah), tidak
    // timpang ke kiri seperti side allpass lama.
    private double envMasukL, envMasukR, envKeluarL, envKeluarR;
    private double gainSeimbangL = 1, gainSeimbangR = 1;
    private float[] tmpLebarL = new float[0], tmpLebarR = new float[0];
    private double envLoud, gainLoud = 1, puncakTerlihat = 0, gainPeak = 1;
    private final GarisTunda tundaEko;
    private double ekoLpL, ekoLpR, ekoHpL, ekoHpR, ekoHpInL, ekoHpInR;
    private double fase3d;
    private final SaringanStereo[] xo = new SaringanStereo[5]; // 1W shelf+peak, 2-4W peak

    MesinAliranEfek(int fs) {
        this.fs = fs;
        mbRendah = new float[2048]; mbTengah = new float[2048]; mbTinggi = new float[2048];
        tundaDoubler = new GarisTunda(fs / 10);
        tundaChorus = new GarisTunda(fs / 10);
        tundaEko = new GarisTunda(fs * 3);
        gemaRuangan = new Gema(fs);
        gemaUtama = new Gema(fs);
        for (int i = 0; i < 16; i++) eq[i] = new SaringanStereo();
        for (int i = 0; i < 5; i++) xo[i] = new SaringanStereo();
        hpLebar = Biquad.highPass(fs, Math.min(150, fs * 0.02), 0.7071);
        // Koefisien Hilbert FIR 255 tap berjendela Hann: geser fase
        // 90 derajat di semua frekuensi, besar spektrum utuh, dan
        // korelasinya dengan mid nol sehingga energi tambahan ke
        // kiri dan kanan sama besar (seimbang).
        for (int i = 0; i < 255; i++) {
            int d = i - 127;
            double h = (d % 2 != 0) ? 2.0 / (Math.PI * d) : 0;
            double w = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / 254.0);
            hilbertKoef[i] = h * w;
        }
    }

    void nolkan() {
        SaringanStereo[] semua = {takik50, takik100, desisLp, hp1, hp2, wm1, wm2,
                mbLp, mbHpTengah, mbLpTengah, mbHp, whisperHp, whisperLp,
                deessSibHp, deessSibLp, deessBadan1, deessBadan2, deessEq,
                telHp, telLp, radioHp, radioLp, masterShelf};
        for (SaringanStereo s : semua) s.nolkan();
        for (SaringanStereo s : eq) s.nolkan();
        for (SaringanStereo s : xo) s.nolkan();
        tundaDoubler.nolkan(); tundaChorus.nolkan(); tundaEko.nolkan();
        ekoLpL = ekoLpR = ekoHpL = ekoHpR = ekoHpInL = ekoHpInR = 0;
        gemaRuangan.nolkan(); gemaUtama.nolkan();
        envKomp = envGate = envAgc = envPenstabil = envBreath = 0;
        envRadio = envLimiter = envLoud = puncakTerlihat = 0;
        envDeessS = envDeessB = dbDeess = 0;
        gainGate = gainAgc = gainPenstabil = gainBreath = gainLimiter = 1;
        gainVolume = gainLoud = gainPeak = panKiri = panKanan = 1;
        java.util.Arrays.fill(hilbertGaris, 0); hilbertIdx = 0;
        hpLebar.x1 = hpLebar.x2 = hpLebar.y1 = hpLebar.y2 = 0;
        envMidLebar = envSideLebar = 0; gainLebarComp = 1;
        envMasukL = envMasukR = envKeluarL = envKeluarR = 0;
        gainSeimbangL = gainSeimbangR = 1;
        java.util.Arrays.fill(envMb, 0);
        java.util.Arrays.fill(phaserX, 0); java.util.Arrays.fill(phaserY, 0);
    }

    // ================= pra-nada =================
    void pra(float[] buf, int frame, Parameter p) {
        if (p.declick) declick(buf, frame);
        if (p.dengung) {
            takik50.pasang(50, 10, 0, Biquad.notch(fs, 50, 5));
            takik100.pasang(100, 10, 0, Biquad.notch(fs, 100, 10));
            takik50.proses(buf, frame); takik100.proses(buf, frame);
            desisDinamis(buf, frame, 9000);
        }
        if (p.desis) desisDinamis(buf, frame, 11000);
        if (p.highpass) {
            hp1.pasang(80, 0, 0, Biquad.highPass(fs, 80, 0.7071));
            hp2.pasang(80, 0, 0, Biquad.highPass(fs, 80, 0.7071));
            hp1.proses(buf, frame); hp2.proses(buf, frame);
        }
        if (p.watermark) {
            double f = Math.min(16000, fs * 0.45);
            wm1.pasang(f, 0, 0, Biquad.lowPass(fs, f, 0.7071));
            wm2.pasang(f, 0, 0, Biquad.lowPass(fs, f, 0.7071));
            wm1.proses(buf, frame); wm2.proses(buf, frame);
        }
        if (p.kompresorAktif) kompresor(buf, frame, p);
        if (p.multibandAktif) multiband(buf, frame, p);
        if (p.gateAktif) gerbang(buf, frame, 0.02, true);
    }

    private void declick(float[] buf, int frame) {
        for (int i = 0; i < frame; i++) {
            float l = buf[i * 2], r = buf[i * 2 + 1];
            if (Math.abs(l - klikPrevL) > 0.35) l = klikPrevL;
            if (Math.abs(r - klikPrevR) > 0.35) r = klikPrevR;
            buf[i * 2] = l; buf[i * 2 + 1] = r;
            klikPrevL = l; klikPrevR = r;
        }
    }

    /** Penekan desis: lowpass dinamis, makin tertutup saat sinyal
     * pelan (desis terdengar), terbuka saat sinyal keras. */
    private void desisDinamis(float[] buf, int frame, double fTerbuka) {
        double rms = 0;
        for (int i = 0; i < frame * 2; i++) rms += (double) buf[i] * buf[i];
        rms = Math.sqrt(rms / Math.max(1, frame * 2));
        double f = 3500 + (fTerbuka - 3500) * Math.min(1, rms / 0.15);
        f = Math.min(f, fs * 0.45);
        desisLp.pasang(Math.round(f / 250.0), 0, 0, Biquad.lowPass(fs, f, 0.7071));
        desisLp.proses(buf, frame);
    }

    private void kompresor(float[] buf, int frame, Parameter p) {
        double ambang = dbKeGain(jepit(p.ambangDb, -60, 0, -30));
        double rasio = jepit(p.rasio, 1, 20, 5.5);
        double serang = Math.exp(-1.0 / (jepit(p.attackMs, 1, 500, 100) / 1000.0 * fs));
        double lepas = Math.exp(-1.0 / (jepit(p.releaseMs, 10, 2000, 500) / 1000.0 * fs));
        for (int i = 0; i < frame; i++) {
            double m = Math.max(Math.abs(buf[i * 2]), Math.abs(buf[i * 2 + 1]));
            envKomp = m > envKomp ? serang * envKomp + (1 - serang) * m
                    : lepas * envKomp + (1 - lepas) * m;
            double g = 1;
            if (envKomp > ambang && envKomp > 0) {
                double lebihDb = 20 * Math.log10(envKomp / ambang);
                g = dbKeGain(-lebihDb * (1 - 1.0 / rasio));
            }
            buf[i * 2] *= g; buf[i * 2 + 1] *= g;
        }
    }

    private void multiband(float[] buf, int frame, Parameter p) {
        double intensitas = jepit(p.intensitasMb, 0, 100, 50) / 100.0;
        mbLp.pasang(200, 0, 0, Biquad.lowPass(fs, 200, 0.7071));
        mbHpTengah.pasang(200, 0, 0, Biquad.highPass(fs, 200, 0.7071));
        mbLpTengah.pasang(4000, 0, 0, Biquad.lowPass(fs, Math.min(4000, fs * 0.45), 0.7071));
        mbHp.pasang(4000, 0, 0, Biquad.highPass(fs, Math.min(4000, fs * 0.45), 0.7071));
        mbLp.prosesKe(buf, mbRendah, frame);
        mbHpTengah.prosesKe(buf, mbTengah, frame);
        mbLpTengah.proses(mbTengah, frame);
        mbHp.prosesKe(buf, mbTinggi, frame);
        float[][] pita = {mbRendah, mbTengah, mbTinggi};
        double ambang = dbKeGain(-24 + intensitas * 12);
        double rasio = 1 + intensitas * 5;
        double makeup = 1 + intensitas * 0.5;
        double koef = Math.exp(-1.0 / (0.05 * fs));
        for (int b = 0; b < 3; b++) {
            for (int i = 0; i < frame; i++) {
                double m = Math.max(Math.abs(pita[b][i * 2]), Math.abs(pita[b][i * 2 + 1]));
                envMb[b] = koef * envMb[b] + (1 - koef) * m;
                double g = makeup;
                if (envMb[b] > ambang && envMb[b] > 0)
                    g *= dbKeGain(-20 * Math.log10(envMb[b] / ambang) * (1 - 1.0 / rasio));
                pita[b][i * 2] *= g; pita[b][i * 2 + 1] *= g;
            }
        }
        for (int i = 0; i < frame * 2; i++)
            buf[i] = mbRendah[i] + mbTengah[i] + mbTinggi[i];
    }

    /** Gerbang derau/napas: di bawah ambang diredam landai. */
    private void gerbang(float[] buf, int frame, double ambang, boolean utama) {
        double koef = Math.exp(-1.0 / (0.01 * fs));
        for (int i = 0; i < frame; i++) {
            double m = Math.max(Math.abs(buf[i * 2]), Math.abs(buf[i * 2 + 1]));
            if (utama) {
                envGate = koef * envGate + (1 - koef) * m;
                double target = envGate >= ambang ? 1 : 0.05;
                gainGate += (target - gainGate) * 0.002;
                buf[i * 2] *= gainGate; buf[i * 2 + 1] *= gainGate;
            } else {
                envBreath = koef * envBreath + (1 - koef) * m;
                double target = envBreath >= ambang ? 1 : 0.2;
                gainBreath += (target - gainBreath) * 0.002;
                buf[i * 2] *= gainBreath; buf[i * 2 + 1] *= gainBreath;
            }
        }
    }

    // ================= pasca-nada =================
    void pasca(float[] buf, int frame, Parameter p) {
        if (p.penstabil && p.nadaSemitone != 0) penstabil(buf, frame);
        // Vokal Pro
        if (p.doubler) doubler(buf, frame);
        if (p.whisper) {
            whisperHp.pasang(1200, 0, 0, Biquad.highPass(fs, 1200, 0.7071));
            double f = Math.min(7500, fs * 0.45);
            whisperLp.pasang(f, 0, 0, Biquad.lowPass(fs, f, 0.7071));
            whisperHp.proses(buf, frame); whisperLp.proses(buf, frame);
            for (int i = 0; i < frame * 2; i++) buf[i] *= 1.4f;
        }
        if (p.breath) gerbang(buf, frame, 0.015, false);
        if (p.deesser) deesser(buf, frame);
        if (p.chorus) chorus(buf, frame);
        if (p.karaoke) {
            for (int i = 0; i < frame; i++) {
                float s = (buf[i * 2] - buf[i * 2 + 1]) / 2f;
                buf[i * 2] = s; buf[i * 2 + 1] = -s;
            }
        }
        // Efek Spesial (chipmunk/deep/tape di tahap nada)
        if (p.robot) robot(buf, frame);
        if (p.telepon) bandpass(buf, frame, telHp, telLp, 300, 3000);
        if (p.radio) radio(buf, frame);
        if (p.delapanD) putarPan(buf, frame, 0.125, 1.0, true);
        if (p.vinyl) vinyl(buf, frame);
        // EQ & Master: volume, mastering sebelum EQ, EQ16, limiter
        volumeMasterEq(buf, frame, p);
        if (p.masteringPersen > 0 && p.ruanganIdx >= 1 && p.ruanganIdx <= 4) {
            double[][] spec = {{0.9, 12, 7500, 0.22}, {1.6, 20, 6500, 0.28},
                    {2.6, 32, 5200, 0.34}, {3.8, 45, 4200, 0.40}};
            double[] sp = spec[p.ruanganIdx - 1];
            gemaRuangan.proses(buf, frame, sp[0], (int) sp[1], sp[2], sp[3]);
        }
        // Stereo + Stereo Pro
        stereo(buf, frame, p);
        // Loudness
        if (p.loudNorm || p.loudPeak || p.loudAgc) loudness(buf, frame, p);
        // Echo & Reverb
        if (p.ekoAktif) eko(buf, frame, p);
        if (p.gemaAktif && p.ukuranRuangan > 0) {
            // Pemetaan sama persis ekspor (satu sumber di
            // MesinReverbKonvolusi): ekor, predelay, terang, basah.
            double ukuran = jepit(p.ukuranRuangan, 0, 100, 50);
            double lembut = jepit(p.kelembutanGema, 0, 100, 50);
            gemaUtama.proses(buf, frame,
                    MesinReverbKonvolusi.ekorDariUkuran(ukuran),
                    MesinReverbKonvolusi.predelayDariUkuran(ukuran),
                    MesinReverbKonvolusi.lpDariLembut(lembut),
                    MesinReverbKonvolusi.basahDariUkuran(ukuran));
        }
        // 3D/Spatial
        if (p.tigaDAktif && p.intensitas3d > 0) {
            double hz = jepit(p.rotasiHz, 0.10, 2.0, 0.12);
            double kuat = jepit(p.intensitas3d, 0, 100, 50) / 100.0;
            if (p.arahUpDown) {
                for (int i = 0; i < frame; i++) {
                    fase3d += 2 * Math.PI * hz / fs;
                    double g = (1 - kuat) + kuat * (0.55 + 0.45 * Math.sin(fase3d));
                    buf[i * 2] *= g; buf[i * 2 + 1] *= g;
                }
            } else {
                putarPan3d(buf, frame, hz, kuat);
            }
        }
        // Crossover 4-Way
        if (p.xoAktif) crossover(buf, frame, p);
    }

    private void penstabil(float[] buf, int frame) {
        double koef = Math.exp(-1.0 / (0.150 * fs));
        for (int i = 0; i < frame; i++) {
            double m = Math.max(Math.abs(buf[i * 2]), Math.abs(buf[i * 2 + 1]));
            envPenstabil = koef * envPenstabil + (1 - koef) * m;
            double target = envPenstabil > 1e-6
                    ? Math.max(0.25, Math.min(4.0, 0.45 / Math.max(envPenstabil, 0.05))) : 1;
            gainPenstabil += (target - gainPenstabil) * 0.0005;
            buf[i * 2] *= gainPenstabil; buf[i * 2 + 1] *= gainPenstabil;
        }
        limiterLangit(buf, frame, 0.95);
    }

    private void doubler(float[] buf, int frame) {
        int tunda = Math.max(1, (int) (0.028 * fs));
        for (int i = 0; i < frame; i++) {
            float l = buf[i * 2], r = buf[i * 2 + 1];
            buf[i * 2] = l * 0.85f + tundaDoubler.baca(tunda, 0) * 0.105f;
            buf[i * 2 + 1] = r * 0.85f + tundaDoubler.baca(tunda, 1) * 0.105f;
            tundaDoubler.tulis(l, r);
        }
    }

    private void chorus(float[] buf, int frame) {
        double dasar = 0.020 * fs, goyang = 0.007 * fs;
        for (int i = 0; i < frame; i++) {
            float l = buf[i * 2], r = buf[i * 2 + 1];
            faseChorus += 2 * Math.PI * 0.8 / fs;
            double t = dasar + goyang * Math.sin(faseChorus);
            buf[i * 2] = l * 0.7f + tundaChorus.bacaHalus(t, 0) * 0.3f;
            buf[i * 2 + 1] = r * 0.7f + tundaChorus.bacaHalus(t * 1.13, 1) * 0.3f;
            tundaChorus.tulis(l, r);
        }
    }

    /** De-esser dinamis persis algoritma luring: detektor sibilan
     * bandpass 5-8 kHz x1,9 lawan badan lowpass 4 kHz, penekanan
     * peaking 6,3 kHz Q0,9 sampai -12 dB, dB dihaluskan. */
    private void deesser(float[] buf, int frame) {
        double fSibLp = Math.min(8000, fs * 0.45);
        double fBadan = Math.min(4000, fs * 0.4);
        deessSibHp.pasang(5000, 0, 0, Biquad.highPass(fs, 5000, 0.7071));
        deessSibLp.pasang(fSibLp, 0, 0, Biquad.lowPass(fs, fSibLp, 0.7071));
        deessBadan1.pasang(fBadan, 0, 0, Biquad.lowPass(fs, fBadan, 0.7071));
        deessBadan2.pasang(fBadan, 0, 0, Biquad.lowPass(fs, fBadan, 0.7071));
        double serang = Math.exp(-1.0 / (0.0007 * fs));
        double lepas = Math.exp(-1.0 / (0.030 * fs));
        double koefSerang = 1 - Math.exp(-1.0 / (0.001 * fs));
        double koefLepas = 1 - Math.exp(-1.0 / (0.040 * fs));
        double pusat = Math.min(6300, fs * 0.40);
        double w = 2 * Math.PI * pusat / fs;
        double alpha = Math.sin(w) / (2 * 0.9), cw = Math.cos(w);
        for (int i = 0; i < frame; i++) {
            float l = buf[i * 2], r = buf[i * 2 + 1];
            float sibL = deessSibLp.kiri.proses(deessSibHp.kiri.proses(l));
            float sibR = deessSibLp.kanan.proses(deessSibHp.kanan.proses(r));
            float badL = deessBadan2.kiri.proses(deessBadan1.kiri.proses(l));
            float badR = deessBadan2.kanan.proses(deessBadan1.kanan.proses(r));
            double ms = Math.max(Math.abs(sibL), Math.abs(sibR));
            double mb = Math.max(Math.abs(badL), Math.abs(badR));
            envDeessS = ms > envDeessS ? serang * envDeessS + (1 - serang) * ms
                    : lepas * envDeessS + (1 - lepas) * ms;
            envDeessB = mb > envDeessB ? serang * envDeessB + (1 - serang) * mb
                    : lepas * envDeessB + (1 - lepas) * mb;
            double sibKal = 1.9 * envDeessS;
            double rasio = sibKal / Math.max(envDeessB, 1e-4);
            double target = 0;
            if (rasio > 0.5) {
                double reduksi = Math.min(12, 1.2 * 20 * Math.log10(rasio / 0.5));
                double faktor = Math.max(0, Math.min(1, (sibKal - 0.01) / 0.02));
                target = -reduksi * faktor;
            }
            dbDeess += (target - dbDeess)
                    * (target < dbDeess ? koefSerang : koefLepas);
            double a = Math.pow(10, dbDeess / 40), a0 = 1 + alpha / a;
            deessEq.kiri.b0 = deessEq.kanan.b0 = (1 + alpha * a) / a0;
            deessEq.kiri.b1 = deessEq.kanan.b1 = -2 * cw / a0;
            deessEq.kiri.b2 = deessEq.kanan.b2 = (1 - alpha * a) / a0;
            deessEq.kiri.a1 = deessEq.kanan.a1 = -2 * cw / a0;
            deessEq.kiri.a2 = deessEq.kanan.a2 = (1 - alpha / a) / a0;
            buf[i * 2] = deessEq.kiri.proses(l);
            buf[i * 2 + 1] = deessEq.kanan.proses(r);
        }
    }

    private void robot(float[] buf, int frame) {
        // Phaser 4 tingkat allpass bergoyang (robot lama phaser 0,4).
        for (int i = 0; i < frame; i++) {
            faseRobot += 2 * Math.PI * 0.5 / fs;
            double g = 0.4 + 0.35 * Math.sin(faseRobot);
            for (int kanal = 0; kanal < 2; kanal++) {
                double x = buf[i * 2 + kanal];
                double y = x;
                for (int s = 0; s < 4; s++) {
                    int idx = kanal * 4 + s;
                    double keluar = -g * y + phaserX[idx] + g * phaserY[idx];
                    phaserX[idx] = y; phaserY[idx] = keluar; y = keluar;
                }
                buf[i * 2 + kanal] = (float) (x * 0.5 + y * 0.5);
            }
        }
    }

    private void bandpass(float[] buf, int frame, SaringanStereo hp,
                          SaringanStereo lp, double rendah, double tinggi) {
        hp.pasang(rendah, 0, 0, Biquad.highPass(fs, rendah, 0.7071));
        double f = Math.min(tinggi, fs * 0.45);
        lp.pasang(f, 0, 0, Biquad.lowPass(fs, f, 0.7071));
        hp.proses(buf, frame); lp.proses(buf, frame);
    }

    private void radio(float[] buf, int frame) {
        bandpass(buf, frame, radioHp, radioLp, 400, 3400);
        double koef = Math.exp(-1.0 / (0.02 * fs));
        for (int i = 0; i < frame; i++) {
            double m = Math.max(Math.abs(buf[i * 2]), Math.abs(buf[i * 2 + 1])) * 1.3;
            envRadio = koef * envRadio + (1 - koef) * m;
            double g = 1.3;
            if (envRadio > 0.5) g *= dbKeGain(-20 * Math.log10(envRadio / 0.5) * 0.75);
            buf[i * 2] *= g; buf[i * 2 + 1] *= g;
        }
    }

    private void vinyl(float[] buf, int frame) {
        for (int i = 0; i < frame; i++) {
            if (acakVinyl.nextDouble() < 0.0004)
                klikVinyl = (acakVinyl.nextDouble() - 0.5) * 0.5;
            klikVinyl *= 0.82;
            double desis = (acakVinyl.nextDouble() - 0.5) * 0.012;
            buf[i * 2] = (float) (buf[i * 2] * 0.92 + klikVinyl + desis);
            buf[i * 2 + 1] = (float) (buf[i * 2 + 1] * 0.92 + klikVinyl * 0.8 + desis);
        }
    }

    private void volumeMasterEq(float[] buf, int frame, Parameter p) {
        double targetVolume = 1;
        boolean dorongan = false;
        if (p.volumeAktif) {
            double persen = jepit(p.volumePersen, 0, 200, 100);
            targetVolume = persen / 100.0;
            if (persen > 100) dorongan = true;
        }
        double mastering = jepit(p.masteringPersen, 0, 100, 0) / 100.0;
        if (mastering > 0) {
            dorongan = true;
            double f = Math.min(8000, fs * 0.4);
            masterShelf.pasang(Math.round(mastering * 20), 0, 0,
                    Biquad.highShelf(fs, f, mastering * 3));
        }
        if (p.eqAktif) {
            for (int i = 0; i < 16; i++) {
                double db = jepit(p.eqDb[i], -15, 15, 0);
                if (db > 0) dorongan = true;
                eq[i].pasang(db, 0, 0, Biquad.peaking(fs,
                        MesinEqCrossover.EQ16_FREK[i],
                        MesinEqCrossover.EQ16_Q[i], db));
            }
        }
        for (int i = 0; i < frame; i++) {
            gainVolume += (targetVolume - gainVolume) * 0.002;
            buf[i * 2] *= gainVolume; buf[i * 2 + 1] *= gainVolume;
        }
        if (mastering > 0) {
            masterShelf.proses(buf, frame);
            double dorong = 1 + mastering * 1.5;
            for (int i = 0; i < frame * 2; i++) {
                double x = buf[i] * dorong;
                buf[i] = (float) (Math.tanh(x) / Math.tanh(dorong) * (0.7 + 0.3 * mastering));
            }
        }
        if (p.eqAktif) for (int i = 0; i < 16; i++) {
            if (jepit(p.eqDb[i], -15, 15, 0) != 0) eq[i].proses(buf, frame);
        }
        double limiter = jepit(p.limiterPersen, 0, 100, 0);
        if (limiter > 0) {
            double langit = dbKeGain(-limiter * 0.12); // 100% = -12 dB
            limiterLangit(buf, frame, langit);
        } else if (p.limiterPengaman && dorongan) {
            limiterLangit(buf, frame, 0.95);
        }
    }

    private void limiterLangit(float[] buf, int frame, double langit) {
        double lepas = Math.exp(-1.0 / (0.08 * fs));
        for (int i = 0; i < frame; i++) {
            double m = Math.max(Math.abs(buf[i * 2]), Math.abs(buf[i * 2 + 1]));
            envLimiter = Math.max(m, envLimiter * lepas);
            double target = envLimiter > langit ? langit / envLimiter : 1;
            gainLimiter = target < gainLimiter ? target
                    : gainLimiter + (target - gainLimiter) * 0.001;
            buf[i * 2] *= gainLimiter; buf[i * 2 + 1] *= gainLimiter;
        }
    }

    private void stereo(float[] buf, int frame, Parameter p) {
        double targetKiri = 1, targetKanan = 1;
        if (p.panningAktif) {
            double posisi = jepit(p.panningPoin, 0, 200, 100) - 100; // -100..100
            targetKiri = posisi > 0 ? 1 - posisi / 100.0 : 1;
            targetKanan = posisi < 0 ? 1 + posisi / 100.0 : 1;
        }
        double lebar = 0;
        if (p.lebarAktif && p.lebarPersen > 0)
            lebar = Math.max(lebar, jepit(p.lebarPersen, 0, 200, 0) / 100.0);
        if (p.enhancerAktif && p.enhancerPersen > 0)
            lebar = Math.max(lebar, jepit(p.enhancerPersen, 0, 100, 50) / 100.0);
        boolean widener = p.widenerAktif
                && (jepit(p.midPersen, 0, 200, 100) != 100
                || jepit(p.sidePersen, 0, 200, 100) != 100);
        double mid = widener ? jepit(p.midPersen, 0, 200, 100) / 100.0 : 1;
        double side = widener ? jepit(p.sidePersen, 0, 200, 100) / 100.0 : 1;
        if (lebar > 0) side *= 1 + lebar;
        // Pelebaran sungguhan untuk sumber kurang stereo: M/S
        // saja tidak bisa melebarkan sumber hampir mono (side
        // aslinya nyaris nol, dikali berapa pun tetap sempit).
        // Bila pengguna mengaktifkan lebar/enhancer, atau
        // widener yang melebar (side di atas 100%, atau mid di
        // bawah 100% dengan side tidak menyempit), tambahkan
        // side terdekorelasi yang dibangkitkan dari mid lewat
        // Hilbert 90 derajat (besar spektrum utuh, korelasi nol)
        // + highpass 150 Hz (bass tetap tengah/mono-compat).
        // Side tambahan ditambah + ke kiri dan - ke kanan,
        // jadi jumlah mono (L+R)/2 tetap mid persis sebelum
        // kompensasi level. Tanpa edit stereo yang melebar,
        // k = 0 dan suara asli tidak disentuh sama sekali;
        // widener yang menyempit (side di bawah 100%) juga
        // tidak dibangkitkan side-nya melawan kehendak pengguna.
        double wGen = lebar;
        if (widener) {
            if (side > 1 && lebar == 0) wGen = Math.max(wGen, side - 1);
            if (mid < 1 && jepit(p.sidePersen, 0, 200, 100) >= 100)
                wGen = Math.max(wGen, 1 - mid);
        }
        double kGen = wGen > 0 ? 0.75 * wGen / (wGen + 0.75) : 0;
        boolean melebar = side != 1 || mid != 1 || kGen > 0;
        double targetComp = 1;
        double targetSeimbangL = 1, targetSeimbangR = 1;
        if (melebar) {
            // Taksiran energi mid/side berjalan (tetapan waktu
            // ~0,25 detik) untuk kompensasi RMS: energi sesudah
            // M/S + side bangkitan dijaga sama dengan energi
            // sesudah M/S saja, jadi melebarkan tidak membuat
            // lagu lebih keras/pelan. Sumber yang sudah lebar
            // nyaris tidak dikompensasi (side aslinya dominan).
            double sumMid = 0, sumSide = 0, sumL = 0, sumR = 0;
            for (int i = 0; i < frame; i++) {
                double m = (buf[i * 2] + buf[i * 2 + 1]) / 2.0;
                double s = (buf[i * 2] - buf[i * 2 + 1]) / 2.0;
                sumMid += m * m; sumSide += s * s;
                sumL += (double) buf[i * 2] * buf[i * 2];
                sumR += (double) buf[i * 2 + 1] * buf[i * 2 + 1];
            }
            double blokMid = sumMid / Math.max(1, frame);
            double blokSide = sumSide / Math.max(1, frame);
            double alfa = 1 - Math.exp(-frame / (0.25 * fs));
            if (envMidLebar == 0 && envSideLebar == 0) {
                envMidLebar = blokMid; envSideLebar = blokSide;
                envMasukL = sumL / Math.max(1, frame);
                envMasukR = sumR / Math.max(1, frame);
            } else {
                envMidLebar += (blokMid - envMidLebar) * alfa;
                envSideLebar += (blokSide - envSideLebar) * alfa;
                envMasukL += (sumL / Math.max(1, frame) - envMasukL) * alfa;
                envMasukR += (sumR / Math.max(1, frame) - envMasukR) * alfa;
            }
            double energiMs = mid * mid * envMidLebar
                    + side * side * envSideLebar;
            double energiGen = kGen * kGen * envMidLebar;
            if (energiMs > 0 && energiGen > 0)
                targetComp = Math.max(0.6, Math.min(1,
                        Math.sqrt(energiMs / (energiMs + energiGen))));
            // Target seimbang: total energi = energi M/S yang
            // dikehendaki (per kanal rata-rata), porsi L/R =
            // porsi asli. Gain dihitung sesudah blok diolah di
            // bawah memakai envKeluar; di sini simpan targetnya
            // lewat targetComp dan porsi pada field sementara.
            double totalMasuk = envMasukL + envMasukR;
            if (totalMasuk > 1e-18 && energiMs > 0) {
                targetSeimbangL = energiMs * 2 * envMasukL / totalMasuk;
                targetSeimbangR = energiMs * 2 * envMasukR / totalMasuk;
            } else {
                targetSeimbangL = targetSeimbangR = -1;
            }
        }
        if (tmpLebarL.length < frame) {
            tmpLebarL = new float[frame]; tmpLebarR = new float[frame];
        }
        double sumKeluarL = 0, sumKeluarR = 0;
        for (int i = 0; i < frame; i++) {
            double l = buf[i * 2], r = buf[i * 2 + 1];
            if (melebar) {
                double mAsli = (l + r) / 2, sAsli = (l - r) / 2;
                double m = mAsli * mid;
                double s = sAsli * side;
                if (kGen > 0) s += kGen * sideBangkitan(mAsli);
                l = m + s; r = m - s;
                if (kGen > 0) { l *= targetComp; r *= targetComp; }
                sumKeluarL += l * l; sumKeluarR += r * r;
            }
            tmpLebarL[i] = (float) l; tmpLebarR[i] = (float) r;
        }
        double gainTargetL = 1, gainTargetR = 1;
        if (melebar && targetSeimbangL >= 0) {
            double alfa = 1 - Math.exp(-frame / (0.25 * fs));
            double blokL = sumKeluarL / Math.max(1, frame);
            double blokR = sumKeluarR / Math.max(1, frame);
            if (envKeluarL == 0 && envKeluarR == 0) {
                envKeluarL = blokL; envKeluarR = blokR;
            } else {
                envKeluarL += (blokL - envKeluarL) * alfa;
                envKeluarR += (blokR - envKeluarR) * alfa;
            }
            // Porsi asli nol (suara hanya di satu sisi) tetap nol:
            // kiri tetap kiri, tidak bocor ke kanan, dan sebaliknya.
            gainTargetL = envKeluarL > 1e-18
                    ? Math.max(0.2, Math.min(5.0,
                            Math.sqrt(targetSeimbangL / envKeluarL))) : 1;
            gainTargetR = envKeluarR > 1e-18
                    ? Math.max(0.2, Math.min(5.0,
                            Math.sqrt(targetSeimbangR / envKeluarR))) : 1;
            if (targetSeimbangL == 0) gainTargetL = 0;
            if (targetSeimbangR == 0) gainTargetR = 0;
        }
        for (int i = 0; i < frame; i++) {
            panKiri += (targetKiri - panKiri) * 0.002;
            panKanan += (targetKanan - panKanan) * 0.002;
            double l = tmpLebarL[i], r = tmpLebarR[i];
            if (melebar) {
                gainSeimbangL += (gainTargetL - gainSeimbangL) * 0.0005;
                gainSeimbangR += (gainTargetR - gainSeimbangR) * 0.0005;
                l *= gainSeimbangL; r *= gainSeimbangR;
            }
            if (p.tukarKanal) { double t = l; l = r; r = t; }
            buf[i * 2] = (float) (l * panKiri);
            buf[i * 2 + 1] = (float) (r * panKanan);
        }
    }

    /** Side terdekorelasi dari mid: highpass (bass tetap tengah)
     * lalu Hilbert FIR 90 derajat. Rantai allpass lama berkorelasi
     * sebagian dengan mid sehingga L=m+s energinya naik dan
     * R=m-s turun = hasil menonjol kiri (keluhan Bos). Hilbert
     * korelasinya nol: tambahan energi kiri dan kanan sama,
     * melebar seimbang. Keadaan berlanjut antar blok. */
    private double sideBangkitan(double mid) {
        double x = hpLebar.proses((float) mid);
        hilbertGaris[hilbertIdx] = (float) x;
        double y = 0;
        for (int i = 0; i < 255; i++) {
            double h = hilbertKoef[i];
            if (h != 0)
                y += h * hilbertGaris[(hilbertIdx - i + 512) % 256];
        }
        hilbertIdx = (hilbertIdx + 1) % 256;
        return y;
    }

    private void loudness(float[] buf, int frame, Parameter p) {
        double koef = Math.exp(-1.0 / (0.4 * fs));
        for (int i = 0; i < frame; i++) {
            double l = buf[i * 2], r = buf[i * 2 + 1];
            double m = Math.max(Math.abs(l), Math.abs(r));
            puncakTerlihat = Math.max(puncakTerlihat * 0.99999, m);
            envLoud = koef * envLoud + (1 - koef) * m * m;
            double target = 1;
            if (p.loudNorm) {
                double rms = Math.sqrt(envLoud);
                if (rms > 1e-5)
                    target = Math.max(0.2, Math.min(5, dbKeGain(-14) / rms));
            } else if (p.loudPeak) {
                if (puncakTerlihat > 1e-5)
                    target = Math.max(0.2, Math.min(5, dbKeGain(-1) / puncakTerlihat));
            } else if (p.loudAgc) {
                double rms = Math.sqrt(envLoud);
                if (rms > 1e-5)
                    target = Math.max(0.25, Math.min(4, 0.45 / Math.max(rms, 0.05)));
            }
            gainLoud += (target - gainLoud) * 0.0008;
            buf[i * 2] *= gainLoud; buf[i * 2 + 1] *= gainLoud;
        }
    }

    /** Eko pratinjau: rumus sama persis ekoStudio ekspor (dulu
     *  ulangan pertama selalu 0,35 berapa pun feedback dan kering
     *  utuh, jadi pratinjau beda karakter dari hasil ekspor). */
    private void eko(float[] buf, int frame, Parameter p) {
        if (p.delayMs <= 0 || p.feedbackPersen <= 0) return;
        int tunda = (int) Math.round(jepit(p.delayMs, 50, 2000, 1000)
                / 1000.0 * fs);
        tunda = Math.max(1, Math.min(tunda, tundaEko.kapasitas() - 1));
        double umpan = MesinEfekAudio.umpanEko(p.feedbackPersen);
        double basah = MesinEfekAudio.basahEko(p.feedbackPersen);
        double aLp = 1 - Math.exp(-2 * Math.PI * 6800 / fs);
        double aHp = Math.exp(-2 * Math.PI * 110 / fs);
        for (int i = 0; i < frame; i++) {
            float l = buf[i * 2], r = buf[i * 2 + 1];
            float el = tundaEko.baca(tunda, 0), er = tundaEko.baca(tunda, 1);
            buf[i * 2] = (float) (l * 0.92 + el * basah);
            buf[i * 2 + 1] = (float) (r * 0.92 + er * basah);
            ekoLpL += aLp * (el - ekoLpL);
            ekoLpR += aLp * (er - ekoLpR);
            ekoHpL = aHp * (ekoHpL + ekoLpL - ekoHpInL); ekoHpInL = ekoLpL;
            ekoHpR = aHp * (ekoHpR + ekoLpR - ekoHpInR); ekoHpInR = ekoLpR;
            tundaEko.tulis((float) (l + (ekoHpL * 0.88 + ekoHpR * 0.12) * umpan),
                    (float) (r + (ekoHpR * 0.88 + ekoHpL * 0.12) * umpan));
        }
    }

    private void putarPan(float[] buf, int frame, double hz, double kuat,
                          boolean delapan) {
        for (int i = 0; i < frame; i++) {
            fase8d += 2 * Math.PI * hz / fs;
            double s = Math.sin(fase8d);
            double gl = (1 - kuat) + kuat * (0.5 - 0.5 * s);
            double gr = (1 - kuat) + kuat * (0.5 + 0.5 * s);
            // Jaga level tengah: skala 2x pada kuat penuh seperti 8D lama.
            buf[i * 2] *= gl * 2; buf[i * 2 + 1] *= gr * 2;
        }
    }

    private void putarPan3d(float[] buf, int frame, double hz, double kuat) {
        for (int i = 0; i < frame; i++) {
            fase3d += 2 * Math.PI * hz / fs;
            double s = Math.sin(fase3d);
            double gl = (1 - kuat) + kuat * (0.5 - 0.5 * s) * 2;
            double gr = (1 - kuat) + kuat * (0.5 + 0.5 * s) * 2;
            buf[i * 2] *= gl; buf[i * 2 + 1] *= gr;
        }
    }

    /** Crossover editor persis rumus luring: 1W low-shelf 5/6 dB +
     * peaking Q1,4 2,5/6 dB di titik; 2-4W peaking lebar wilayah. */
    private void crossover(float[] buf, int frame, Parameter p) {
        double batas = fs * 0.45;
        for (int w = 0; w < 4; w++) {
            double vol = jepit(p.xoV[w], 0, 200, 0);
            if (vol <= 0) continue;
            double db = vol * 0.06;
            double titik = MesinEqCrossover.xoFrekuensi(w, jepit(p.xoF[w], 0, 100, 0));
            if (w == 0) {
                double f = Math.min(titik, batas);
                xo[0].pasang(Math.round(f), Math.round(db * 10), 0,
                        Biquad.lowShelf(fs, f, db * 5 / 6));
                xo[1].pasang(Math.round(f), Math.round(db * 10), 1,
                        Biquad.peaking(fs, f, 1.4, db * 2.5 / 6));
                xo[0].proses(buf, frame); xo[1].proses(buf, frame);
            } else {
                double low = MesinEqCrossover.XO_RENTANG[w][0];
                double center = Math.min(Math.sqrt(low * titik), batas);
                double widthOct = Math.max(0.4,
                        Math.log(Math.max(1.0, titik / low)) / Math.log(2) * 0.75);
                double q = 1.0 / (2 * Math.sinh(Math.log(2) / 2 * widthOct));
                xo[w + 1].pasang(Math.round(center), Math.round(db * 10), w,
                        Biquad.peaking(fs, center, q, db));
                xo[w + 1].proses(buf, frame);
            }
        }
    }

    /** Gema pratinjau MENGGEMA, karakter sama dengan ekspor
     *  konvolusi: predelay memisahkan suara asli dari gema,
     *  pantulan awal diskret yang sama waktu/kuatnya, lalu ekor
     *  difusi jaringan umpan-balik 8 garis tunda (matriks campur
     *  Hadamard buatan sendiri) dengan redaman terang bertahap dan
     *  modulasi tunda sangat kecil anti metalik. Dulu 4 comb serupa
     *  tanpa predelay dan identik kiri/kanan: mono, metalik, dan
     *  langsung menempel suara seperti gua. Garis genap menerima
     *  kiri, ganjil kanan, matriks mencampur semuanya sehingga
     *  ekor stereo lebar tetapi seimbang. */
    static final class Gema {
        private final GarisTunda pra;
        private final GarisTunda[] garis = new GarisTunda[8];
        private final GarisTunda[] difusi = new GarisTunda[4];
        private final GarisTunda[] difusiLingkaran = new GarisTunda[8];
        private final int[] tunda = new int[8];
        private final double[] lpGaris = new double[8];
        private final int fs;
        private double hpL, hpR, hpInL, hpInR;
        private long sampel;

        Gema(int fs) {
            this.fs = fs;
            pra = new GarisTunda(Math.max(64, fs / 4));
            double[] ms = {29.7, 33.1, 37.3, 41.9, 47.3, 53.9, 61.7, 71.3};
            for (int i = 0; i < 8; i++) {
                tunda[i] = Math.max(16, (int) Math.round(ms[i] * fs / 1000.0));
                garis[i] = new GarisTunda(tunda[i] + 64);
            }
            for (int i = 0; i < 4; i++)
                difusi[i] = new GarisTunda(Math.max(64, fs / 50));
            for (int i = 0; i < 8; i++)
                difusiLingkaran[i] = new GarisTunda(Math.max(64, fs / 50));
        }

        void nolkan() {
            pra.nolkan();
            for (GarisTunda g : garis) g.nolkan();
            for (GarisTunda g : difusi) g.nolkan();
            for (GarisTunda g : difusiLingkaran) g.nolkan();
            java.util.Arrays.fill(lpGaris, 0);
            hpL = hpR = hpInL = hpInR = 0;
            sampel = 0;
        }

        private static double langitLunak(double v) {
            double a = Math.abs(v);
            if (a <= 0.89) return v;
            double y = 0.89 + 0.06 * Math.tanh((a - 0.89) / 0.06);
            return v < 0 ? -y : y;
        }

        void proses(float[] buf, int frame, double ekorDetik,
                    int predelayMs, double lpHz, double basah) {
            double ekor = Math.max(0.2, Math.min(5.0, ekorDetik));
            double campur = MesinKolomSaklar.jepitAman(basah, 0, 0.8, 0.3);
            double kering = MesinReverbKonvolusi.keringDariBasah(campur);
            int pre = Math.max(1, Math.min(pra.kapasitas() - 1,
                    (int) Math.round(predelayMs * (double) fs / 1000.0)));
            double aHp = Math.exp(-2 * Math.PI * 90 / fs);
            double aLp = 1 - Math.exp(-2 * Math.PI
                    * MesinKolomSaklar.jepitAman(lpHz, 800, 16000, 9000) / fs);
            // Porsi redaman: kelembutan menggelapkan ekor bertahap,
            // tidak membunuh terang sejak awal.
            double redam = Math.max(0.15, Math.min(0.75, 1.15 - lpHz / 10000.0));
            double[] umpan = new double[8];
            for (int i = 0; i < 8; i++)
                // Eksponen 2,6 bukan 3,0: redaman lingkaran ikut
                // memperpendek RT terukur, hasil fit -5..-35 dB
                // jadi sama dengan ekor ekspor.
                umpan[i] = Math.pow(10, -2.6 * tunda[i] / (double) fs / ekor);
            double energiPantul = 0;
            for (double k : MesinReverbKonvolusi.PANTUL_KUAT)
                energiPantul += k * k;
            double skalaPantul = Math.sqrt(0.20 / energiPantul);
            int[] apMsL = {(int) (4.7 * fs / 1000), (int) (9.3 * fs / 1000)};
            int[] apMsR = {(int) (6.1 * fs / 1000), (int) (11.7 * fs / 1000)};
            double[] apK = {0.55, 0.45};
            double[] y = new double[8], redaman = new double[8];
            int[] apOutL = {(int) (3.1 * fs / 1000), (int) (7.9 * fs / 1000)};
            int[] apOutR = {(int) (5.3 * fs / 1000), (int) (9.7 * fs / 1000)};
            int[] apLingkaran = new int[8];
            for (int g = 0; g < 8; g++)
                apLingkaran[g] = Math.max(8, (int) ((1.3 + 0.37 * g) * fs / 1000));
            int[] pantulDL = new int[MesinReverbKonvolusi.PANTUL_KUAT.length];
            int[] pantulDR = new int[pantulDL.length];
            double[] pantulAmp = new double[pantulDL.length];
            for (int p = 0; p < pantulDL.length; p++) {
                pantulAmp[p] = MesinReverbKonvolusi.PANTUL_KUAT[p]
                        * MesinReverbKonvolusi.PANTUL_TANDA[p] * skalaPantul;
                pantulDL[p] = Math.min(pra.kapasitas() - 1, pre + (int) Math.round(
                        MesinReverbKonvolusi.PANTUL_MS[0][p] * fs / 1000.0));
                pantulDR[p] = Math.min(pra.kapasitas() - 1, pre + (int) Math.round(
                        MesinReverbKonvolusi.PANTUL_MS[1][p] * fs / 1000.0));
            }
            for (int i = 0; i < frame; i++, sampel++) {
                float l = buf[i * 2], r = buf[i * 2 + 1];
                hpL = aHp * (hpL + l - hpInL); hpInL = l;
                hpR = aHp * (hpR + r - hpInR); hpInR = r;
                pra.tulis((float) hpL, (float) hpR);
                // Pantulan awal sama seperti IR ekspor.
                double pantulL = 0, pantulR = 0;
                for (int p = 0; p < pantulDL.length; p++) {
                    pantulL += pra.baca(pantulDL[p], 0) * pantulAmp[p];
                    pantulR += pra.baca(pantulDR[p], 1) * pantulAmp[p];
                }
                double masukL = pra.baca(pre, 0), masukR = pra.baca(pre, 1);
                for (int a = 0; a < 2; a++) {
                    double dl = difusi[a].baca(apMsL[a], 0);
                    double dr = difusi[a].baca(apMsR[a], 1);
                    double yl = dl - apK[a] * masukL;
                    double yr = dr - apK[a] * masukR;
                    difusi[a].tulis((float) (masukL + apK[a] * yl),
                            (float) (masukR + apK[a] * yr));
                    masukL = yl; masukR = yr;
                }
                for (int g = 0; g < 8; g++) {
                    double mod = 20 * Math.sin(2 * Math.PI
                            * (0.11 + 0.013 * g) * sampel / fs + g * 1.7);
                    y[g] = garis[g].bacaHalus(tunda[g] + mod, 0);
                    lpGaris[g] += aLp * (y[g] - lpGaris[g]);
                    double rr = (1 - redam) * y[g] + redam * lpGaris[g];
                    // Allpass pendek beda tiap garis di dalam
                    // lingkaran: kepadatan gema naik tiap putaran,
                    // denyut metalik garis tunda pecah.
                    int apD = apLingkaran[g];
                    double apKeluar = difusiLingkaran[g].baca(apD, 0);
                    redaman[g] = apKeluar - 0.5 * rr;
                    difusiLingkaran[g].tulis((float) (rr + 0.5 * redaman[g]), 0);
                }
                // Campur Hadamard 8 garis cara kupu-kupu (24
                // tambah/kurang, bukan matriks 64 kali), skala
                // 1/sqrt(8): energi terjaga, tiap garis mendengar
                // semua garis lain -> difusi halus.
                for (int langkah = 1; langkah < 8; langkah <<= 1)
                    for (int g = 0; g < 8; g += langkah << 1)
                        for (int j = g; j < g + langkah; j++) {
                            double a = redaman[j], b = redaman[j + langkah];
                            redaman[j] = a + b;
                            redaman[j + langkah] = a - b;
                        }
                for (int g = 0; g < 8; g++) {
                    double masuk = (g % 2 == 0 ? masukL : masukR)
                            * (g % 4 < 2 ? 0.78 : -0.78);
                    garis[g].tulis((float) (masuk
                            + umpan[g] * redaman[g] * 0.3535533905932738), 0);
                }
                double ekorL = (y[0] + y[2] + y[4] + y[6]) * 0.5;
                double ekorR = (y[1] + y[3] + y[5] + y[7]) * 0.5;
                // Difusi keluaran: dua allpass per kanal beda tunda
                // kiri/kanan memecah ulangan diskret garis FDN agar
                // ekor akhir halus, bukan metalik berdenyut.
                for (int a = 0; a < 2; a++) {
                    double dl = difusi[2 + a].baca(apOutL[a], 0);
                    double dr = difusi[2 + a].baca(apOutR[a], 1);
                    double yl = dl - 0.62 * ekorL;
                    double yr = dr - 0.62 * ekorR;
                    difusi[2 + a].tulis((float) (ekorL + 0.62 * yl),
                            (float) (ekorR + 0.62 * yr));
                    ekorL = yl; ekorR = yr;
                }
                // Langit lunak 0,95 seperti limiter ekspor: basah
                // yang menumpuk kering tidak pernah pecah.
                buf[i * 2] = (float) langitLunak(l * kering
                        + campur * (pantulL + ekorL));
                buf[i * 2 + 1] = (float) langitLunak(r * kering
                        + campur * (pantulR + ekorR));
            }
        }
    }
}
