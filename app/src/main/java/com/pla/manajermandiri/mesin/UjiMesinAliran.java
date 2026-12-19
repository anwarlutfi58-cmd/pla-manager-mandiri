package com.pla.manajermandiri.mesin;

import java.util.Arrays;

/** Uji pratinjau REAL TIME editor audio: tiap alat dicentang/
 * kolomnya diubah DI TENGAH aliran saat lagu berbunyi, blok
 * berikutnya terukur berubah sesuai alatnya — tanpa mulai ulang,
 * tanpa kosong/pecah/NaN pada nilai tepi. */
final class UjiMesinAliran extends UjiMesin {
    private UjiMesinAliran() {}

    /** Tarik keluaran sejumlah frame dalam blok kecil seperti AudioTrack. */
    static float[] tarik(MesinAliran m, int frameMaks) {
        float[] hasil = new float[frameMaks * 2];
        float[] blok = new float[512 * 2];
        int terisi = 0;
        while (terisi < frameMaks) {
            int n = m.isiBlok(blok, Math.min(512, frameMaks - terisi));
            if (n <= 0) break;
            System.arraycopy(blok, 0, hasil, terisi * 2, n * 2);
            terisi += n;
        }
        return Arrays.copyOf(hasil, terisi * 2);
    }

    static float[] tarikHabis(MesinAliran m) {
        float[] blok = new float[512 * 2];
        int total = 0;
        float[] semua = new float[fs * 2 * 30];
        int n;
        while ((n = m.isiBlok(blok, 512)) > 0) {
            if ((total + n) * 2 > semua.length)
                semua = Arrays.copyOf(semua, semua.length * 2);
            System.arraycopy(blok, 0, semua, total * 2, n * 2);
            total += n;
        }
        return Arrays.copyOf(semua, total * 2);
    }

    static double rmsKanal(float[] x, int kanal) {
        double s = 0; int n = x.length / 2;
        for (int i = 0; i < n; i++) s += (double) x[i * 2 + kanal] * x[i * 2 + kanal];
        return Math.sqrt(s / Math.max(1, n));
    }

    static boolean sehat(float[] x) {
        for (float v : x)
            if (Float.isNaN(v) || Float.isInfinite(v) || Math.abs(v) > 0.981f)
                return false;
        return x.length > 0;
    }

    static MesinAliran mesin(float[] pcm, MesinAliran.Parameter p) {
        MesinAliran m = new MesinAliran(pcm, fs);
        m.aturParameter(p);
        m.mulaiDari(0);
        return m;
    }

    static void jalankan() {
        float[] nada440 = nada(fs, 440, 6, 0.25);

        // Tanpa alat: identik persis sumber, langsung berbunyi.
        {
            MesinAliran m = mesin(nada440, new MesinAliran.Parameter());
            float[] y = tarik(m, fs);
            cek(Arrays.equals(y, Arrays.copyOf(nada440, fs * 2)),
                    "aliran tanpa alat identik sumber");
        }
        // Volume diubah di tengah: blok berikut 2x, posisi tidak ulang.
        {
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            MesinAliran m = mesin(nada440, p);
            double sebelum = MesinAudio.rms(tarik(m, fs / 2));
            double posisiSebelum = m.posisiDetik();
            p.volumeAktif = true; p.volumePersen = 200;
            m.aturParameter(p);
            double sesudah = MesinAudio.rms(tarik(m, fs / 2));
            cek(sesudah > sebelum * 1.8 && m.posisiDetik() > posisiSebelum,
                    "aliran volume 200% real time rms " + sebelum + "->" + sesudah
                            + " posisi " + posisiSebelum + "->" + m.posisiDetik());
        }
        // EQ pita 60 Hz dan 8 kHz naik di wilayahnya saja.
        {
            float[] bass60 = nada(fs, 60, 6, 0.2);
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            MesinAliran m = mesin(bass60, p);
            tarik(m, fs / 2);
            double eSebelum = MesinAudio.energiFrek(tarik(m, fs / 2), fs, 60);
            p.eqAktif = true; p.eqDb[2] = 15;
            m.aturParameter(p);
            tarik(m, fs / 4); // biar saringan menetap
            double eSesudah = MesinAudio.energiFrek(tarik(m, fs / 2), fs, 60);
            cek(eSesudah > eSebelum * 2,
                    "aliran EQ 60Hz +15dB real time energi " + eSebelum + "->" + eSesudah);
        }
        // Crossover 1W mengangkat 44 Hz, 4W mengangkat 8 kHz.
        {
            float[] nada44 = nada(fs, 44, 6, 0.2);
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            MesinAliran m = mesin(nada44, p);
            double eSebelum = MesinAudio.energiFrek(tarik(m, fs / 2), fs, 44);
            p.xoAktif = true; p.xoF[0] = 100; p.xoV[0] = 100;
            m.aturParameter(p);
            tarik(m, fs / 4);
            double eSesudah = MesinAudio.energiFrek(tarik(m, fs / 2), fs, 44);
            cek(eSesudah > eSebelum * 1.8,
                    "aliran crossover 1W 44Hz real time energi " + eSebelum + "->" + eSesudah);
        }
        {
            float[] nada8k = nada(fs, 8000, 6, 0.2);
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            p.xoAktif = true; p.xoF[3] = 100; p.xoV[3] = 200;
            float[] y = tarik(mesin(nada8k, p), fs);
            double e = MesinAudio.energiFrek(y, fs, 8000);
            double eAsli = MesinAudio.energiFrek(
                    Arrays.copyOf(nada8k, fs * 2), fs, 8000);
            cek(e > eAsli * 1.8, "aliran crossover 4W 8kHz energi " + eAsli + "->" + e);
        }
        // Potong: hanya segmen 1-2 detik yang berbunyi.
        {
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            p.potongAktif = true; p.potongMulaiDetik = 1; p.potongSelesaiDetik = 2;
            float[] y = tarikHabis(mesin(nada440, p));
            cek(Math.abs(y.length / 2 - fs) < fs / 10 && sehat(y),
                    "aliran potong 1-2dtk frame=" + (y.length / 2));
        }
        // Nada +5 semitone di tengah: 440 -> 587 Hz.
        {
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            MesinAliran m = mesin(nada440, p);
            tarik(m, fs / 2);
            p.nadaSemitone = 5;
            m.aturParameter(p);
            tarik(m, fs / 2);
            float[] y = tarik(m, fs);
            double e440 = MesinAudio.energiFrek(y, fs, 440);
            double e587 = MesinAudio.energiFrek(y, fs, 587);
            cek(e587 > e440 * 3 && sehat(y),
                    "aliran nada +5 real time energi440=" + e440 + " energi587=" + e587);
        }
        // Kecepatan 1,5x: durasi 2/3; 0,5x: durasi 2x.
        {
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            p.tempo = 1.5;
            float[] y = tarikHabis(mesin(nada(fs, 440, 3, 0.25), p));
            cek(Math.abs(y.length / 2 - fs * 2) < fs / 2 && sehat(y),
                    "aliran kecepatan 1,5x frame=" + (y.length / 2));
            p.tempo = 0.5;
            y = tarikHabis(mesin(nada(fs, 440, 3, 0.25), p));
            cek(Math.abs(y.length / 2 - fs * 6) < fs && sehat(y),
                    "aliran kecepatan 0,5x frame=" + (y.length / 2));
        }
        // Stereo: panning kanan, tukar kanal, lebar, widener, enhancer.
        {
            float[] stereo = new float[fs * 6 * 2];
            for (int i = 0; i < fs * 6; i++) {
                stereo[i * 2] = (float) (0.3 * Math.sin(2 * Math.PI * 440 * i / fs));
                stereo[i * 2 + 1] = (float) (0.3 * Math.sin(2 * Math.PI * 880 * i / fs));
            }
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            p.panningAktif = true; p.panningPoin = 200;
            float[] y = tarik(mesin(stereo, p), fs);
            cek(rmsKanal(y, 0) < rmsKanal(y, 1) * 0.2,
                    "aliran panning kanan penuh L=" + rmsKanal(y, 0) + " R=" + rmsKanal(y, 1));
            p = new MesinAliran.Parameter(); p.tukarKanal = true;
            y = tarik(mesin(stereo, p), fs / 2);
            cek(MesinAudio.energiFrek(y, fs, 880) > MesinAudio.energiFrek(y, fs, 440),
                    "aliran tukar kanal");
            // Lebar/enhancer/widener: energi side (L-R) naik.
            float[] miring = new float[fs * 6 * 2];
            for (int i = 0; i < fs * 6; i++) {
                double v = 0.3 * Math.sin(2 * Math.PI * 440 * i / fs);
                miring[i * 2] = (float) v; miring[i * 2 + 1] = (float) (v * 0.5);
            }
            java.util.function.ToDoubleFunction<float[]> side = x -> {
                double s = 0;
                for (int i = 0; i < x.length / 2; i++) {
                    double d = (x[i * 2] - x[i * 2 + 1]) / 2;
                    s += d * d;
                }
                return Math.sqrt(s / (x.length / 2));
            };
            double sideAsli = side.applyAsDouble(tarik(mesin(miring, new MesinAliran.Parameter()), fs / 2));
            p = new MesinAliran.Parameter(); p.lebarAktif = true; p.lebarPersen = 200;
            // Side naik terukur sambil porsi RMS L/R asli dijaga:
            // pelebar seimbang memang tidak menaikkan side sebesar
            // pelebar timpang lama pada sumber miring.
            float[] lebar200 = tarik(mesin(miring, p), fs);
            float[] lebar200Seg = java.util.Arrays.copyOfRange(
                    lebar200, fs, lebar200.length);
            cek(side.applyAsDouble(lebar200Seg) > sideAsli * 1.35
                            && Math.abs(rmsKanal(lebar200Seg, 1)
                                    / rmsKanal(lebar200Seg, 0) - 0.5) < 0.06,
                    "aliran pelebaran stereo side naik seimbang side="
                            + side.applyAsDouble(lebar200Seg) + "/"
                            + sideAsli + " R/L=" + rmsKanal(lebar200Seg, 1)
                            / rmsKanal(lebar200Seg, 0));
            p = new MesinAliran.Parameter(); p.enhancerAktif = true; p.enhancerPersen = 100;
            float[] enh = tarik(mesin(miring, p), fs * 2);
            cek(side.applyAsDouble(java.util.Arrays.copyOfRange(
                            enh, fs, enh.length)) > sideAsli * 1.10,
                    "aliran enhancer side naik");
            p = new MesinAliran.Parameter(); p.widenerAktif = true;
            p.midPersen = 100; p.sidePersen = 200;
            float[] wid = tarik(mesin(miring, p), fs * 2);
            cek(side.applyAsDouble(java.util.Arrays.copyOfRange(
                            wid, fs, wid.length)) > sideAsli * 1.10,
                    "aliran widener side 200% naik");
        }
        // Pelebar stereo sungguhan: sumber hampir mono/mono persis
        // jadi lebih lebar terukur (side/mid naik, korelasi L/R
        // turun) hanya bila pengguna mengaktifkan lebar/enhancer/
        // widener yang melebar; tanpa edit stereo suara asli
        // persis tidak berubah, RMS terjaga, mono tidak runtuh,
        // bass tetap tengah, widener menyempit tidak dilawan.
        {
            int n = fs * 4;
            float[] hampirMono = new float[n * 2];
            float[] monoPersis = new float[n * 2];
            float[] bassMono = new float[n * 2];
            for (int i = 0; i < n; i++) {
                double t = i / (double) fs;
                double v = 0.35 * Math.sin(2 * Math.PI * 220 * t)
                        + 0.18 * Math.sin(2 * Math.PI * 440 * t)
                        + 0.08 * Math.sin(2 * Math.PI * 1320 * t);
                hampirMono[i * 2] = (float) v;
                hampirMono[i * 2 + 1] = (float) (v * 0.97
                        + 0.01 * Math.sin(2 * Math.PI * 660 * t));
                monoPersis[i * 2] = (float) v;
                monoPersis[i * 2 + 1] = (float) v;
                double bass = 0.4 * Math.sin(2 * Math.PI * 60 * t);
                bassMono[i * 2] = (float) bass;
                bassMono[i * 2 + 1] = (float) bass;
            }
            java.util.function.ToDoubleFunction<float[]> rasioSideMid = x -> {
                double mid = 0, sd = 0;
                for (int i = 0; i < x.length / 2; i++) {
                    double m = (x[i * 2] + x[i * 2 + 1]) / 2;
                    double s = (x[i * 2] - x[i * 2 + 1]) / 2;
                    mid += m * m; sd += s * s;
                }
                return sd / Math.max(1e-12, mid);
            };
            java.util.function.ToDoubleFunction<float[]> korelasi = x -> {
                double ll = 0, rr = 0, lr = 0;
                for (int i = 0; i < x.length / 2; i++) {
                    ll += (double) x[i * 2] * x[i * 2];
                    rr += (double) x[i * 2 + 1] * x[i * 2 + 1];
                    lr += (double) x[i * 2] * x[i * 2 + 1];
                }
                return lr / Math.sqrt(Math.max(1e-12, ll * rr));
            };
            java.util.function.ToDoubleFunction<float[]> rmsMono = x -> {
                double s = 0;
                for (int i = 0; i < x.length / 2; i++) {
                    double m = (x[i * 2] + x[i * 2 + 1]) / 2;
                    s += m * m;
                }
                return Math.sqrt(s / Math.max(1, x.length / 2));
            };
            // Tanpa edit stereo: identik persis sampel demi sampel.
            float[] netral = tarik(mesin(hampirMono,
                    new MesinAliran.Parameter()), n);
            boolean identik = netral.length == hampirMono.length;
            for (int i = 0; identik && i < netral.length; i++)
                identik = Float.floatToIntBits(netral[i])
                        == Float.floatToIntBits(hampirMono[i]);
            cek(identik, "stereo tanpa edit identik persis");
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            p.widenerAktif = true; p.midPersen = 100; p.sidePersen = 100;
            float[] widenerNetral = tarik(mesin(hampirMono, p), n);
            identik = widenerNetral.length == hampirMono.length;
            for (int i = 0; identik && i < widenerNetral.length; i++)
                identik = Float.floatToIntBits(widenerNetral[i])
                        == Float.floatToIntBits(hampirMono[i]);
            cek(identik, "widener 100/100 identik persis");
            double rmsAsli = MesinAudio.rms(hampirMono);
            double monoAsli = rmsMono.applyAsDouble(hampirMono);
            for (int mode = 0; mode < 4; mode++) {
                p = new MesinAliran.Parameter();
                String label;
                if (mode == 0) {
                    p.lebarAktif = true; p.lebarPersen = 100;
                    label = "lebar100";
                } else if (mode == 1) {
                    p.lebarAktif = true; p.lebarPersen = 200;
                    label = "lebar200";
                } else if (mode == 2) {
                    p.enhancerAktif = true; p.enhancerPersen = 100;
                    label = "enhancer100";
                } else {
                    p.widenerAktif = true;
                    p.midPersen = 100; p.sidePersen = 200;
                    label = "widenerSide200";
                }
                float[] y = tarik(mesin(hampirMono, p), n);
                cek(rasioSideMid.applyAsDouble(y) > 0.08
                                && korelasi.applyAsDouble(y) < 0.90,
                        "hampir mono " + label + " lebih lebar side/mid="
                                + rasioSideMid.applyAsDouble(y)
                                + " korelasi=" + korelasi.applyAsDouble(y));
                cek(Math.abs(MesinAudio.rms(y) / rmsAsli - 1) < 0.05,
                        "hampir mono " + label + " RMS terjaga "
                                + rmsAsli + "->" + MesinAudio.rms(y));
                cek(rmsMono.applyAsDouble(y) > monoAsli * 0.80,
                        "hampir mono " + label + " mono-compat rmsMono "
                                + monoAsli + "->"
                                + rmsMono.applyAsDouble(y));
                cek(sehat(y), "hampir mono " + label + " sehat");
            }
            p = new MesinAliran.Parameter();
            p.lebarAktif = true; p.lebarPersen = 200;
            float[] yMono = tarik(mesin(monoPersis, p), n);
            cek(rasioSideMid.applyAsDouble(yMono) > 0.12
                            && korelasi.applyAsDouble(yMono) < 0.85,
                    "mono persis lebar200 jadi stereo side/mid="
                            + rasioSideMid.applyAsDouble(yMono)
                            + " korelasi=" + korelasi.applyAsDouble(yMono));
            // Bass mono tidak ikut melebar (highpass side bangkitan).
            float[] yBass = tarik(mesin(bassMono, p), n);
            cek(rasioSideMid.applyAsDouble(yBass) < 0.02
                            && korelasi.applyAsDouble(yBass) > 0.95,
                    "bass mono lebar200 tetap tengah side/mid="
                            + rasioSideMid.applyAsDouble(yBass)
                            + " korelasi=" + korelasi.applyAsDouble(yBass));
            // Widener menyempit: tidak ada side bangkitan melawan.
            p = new MesinAliran.Parameter();
            p.widenerAktif = true; p.midPersen = 100; p.sidePersen = 0;
            float[] ySempit = tarik(mesin(hampirMono, p), n);
            cek(rasioSideMid.applyAsDouble(ySempit) < 0.001,
                    "widener side0 tetap sempit side/mid="
                            + rasioSideMid.applyAsDouble(ySempit));
            // Seimbang kanan-kiri (laporan Bos v1.0.33: lebar 50%
            // menonjol kiri): lagu vokal tengah + instrumen
            // kiri/kanan, rasio RMS R/L sesudah lebar 50/100/200
            // tetap seperti asli, korelasi turun (melebar), mono
            // persis R/L=1, kiri-saja tetap kiri. Pratinjau dan
            // ekspor luring sama seimbangnya.
            float[] lagu = new float[n * 2];
            for (int i = 0; i < n; i++) {
                double t = i / (double) fs;
                double v = 0.30 * Math.sin(2 * Math.PI * 196 * t)
                        + 0.15 * Math.sin(2 * Math.PI * 392 * t);
                double ki = 0.16 * Math.sin(2 * Math.PI * 261.6 * t);
                double ka = 0.13 * Math.sin(2 * Math.PI * 329.6 * t);
                lagu[i * 2] = (float) (v + ki);
                lagu[i * 2 + 1] = (float) (v + ka);
            }
            double rasioAsli = rmsKanal(lagu, 1) / rmsKanal(lagu, 0);
            double korAsli = korelasi.applyAsDouble(lagu);
            for (double persen : new double[]{50, 100, 200}) {
                p = new MesinAliran.Parameter();
                p.lebarAktif = true; p.lebarPersen = persen;
                float[] y = tarik(mesin(lagu, p), n);
                float[] seg = java.util.Arrays.copyOfRange(
                        y, fs * 2, y.length);
                double rasio = rmsKanal(seg, 1) / rmsKanal(seg, 0);
                cek(Math.abs(rasio - rasioAsli) < 0.02
                                && korelasi.applyAsDouble(seg) < korAsli - 0.15,
                        "lebar" + persen + " seimbang R/L " + rasioAsli
                                + "->" + rasio + " korelasi " + korAsli
                                + "->" + korelasi.applyAsDouble(seg)
                                + " RMS L/R=" + rmsKanal(seg, 0) + "/"
                                + rmsKanal(seg, 1));
                float[] z = MesinAudio.pelebaranStereo(lagu, persen);
                double rasioZ = rmsKanal(z, 1) / rmsKanal(z, 0);
                cek(Math.abs(rasioZ - rasioAsli) < 0.02
                                && korelasi.applyAsDouble(z) < korAsli - 0.15,
                        "ekspor lebar" + persen + " seimbang R/L="
                                + rasioZ + " korelasi="
                                + korelasi.applyAsDouble(z));
            }
            p = new MesinAliran.Parameter();
            p.lebarAktif = true; p.lebarPersen = 50;
            float[] yMono50 = tarik(mesin(monoPersis, p), n);
            float[] segMono = java.util.Arrays.copyOfRange(
                    yMono50, fs * 2, yMono50.length);
            cek(Math.abs(rmsKanal(segMono, 1)
                            / rmsKanal(segMono, 0) - 1) < 0.02,
                    "mono lebar50 R/L seimbang="
                            + rmsKanal(segMono, 1) / rmsKanal(segMono, 0));
            float[] kiriSaja = new float[n * 2];
            for (int i = 0; i < n; i++)
                kiriSaja[i * 2] = monoPersis[i * 2];
            float[] yKiri = tarik(mesin(kiriSaja, p), n);
            float[] segKiri = java.util.Arrays.copyOfRange(
                    yKiri, fs * 2, yKiri.length);
            cek(rmsKanal(segKiri, 1) < rmsKanal(segKiri, 0) * 0.02,
                    "kiri-saja lebar50 tetap kiri R="
                            + rmsKanal(segKiri, 1) + " L="
                            + rmsKanal(segKiri, 0));
        }
        // Loudness: normalisasi/peak/AGC mengangkat lagu pelan.
        for (int mode = 0; mode < 3; mode++) {
            float[] pelan = nada(fs, 440, 6, 0.04);
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            if (mode == 0) p.loudNorm = true;
            else if (mode == 1) p.loudPeak = true;
            else p.loudAgc = true;
            MesinAliran m = mesin(pelan, p);
            tarik(m, fs * 2);
            double rms = MesinAudio.rms(tarik(m, fs));
            cek(rms > 0.08 && sehat(tarik(m, 1024)),
                    "aliran loudness mode" + mode + " rms pelan naik ke " + rms);
        }
        // Dinamika: kompresor menekan, multiband mengubah, gate meredam pelan.
        {
            float[] keras = nada(fs, 440, 6, 0.8);
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            p.kompresorAktif = true; p.ambangDb = -40; p.rasio = 10;
            p.attackMs = 5; p.releaseMs = 100;
            MesinAliran m = mesin(keras, p);
            tarik(m, fs / 2);
            double rms = MesinAudio.rms(tarik(m, fs / 2));
            cek(rms < MesinAudio.rms(Arrays.copyOf(keras, fs)) * 0.7,
                    "aliran kompresor menekan rms=" + rms);
            p = new MesinAliran.Parameter();
            p.multibandAktif = true; p.intensitasMb = 100;
            m = mesin(keras, p);
            tarik(m, fs / 2);
            double rmsMb = MesinAudio.rms(tarik(m, fs / 2));
            cek(Math.abs(rmsMb - 0.566) > 0.05 && sehat(tarik(m, 1024)),
                    "aliran multiband berubah rms=" + rmsMb);
            p = new MesinAliran.Parameter(); p.gateAktif = true;
            m = mesin(nada(fs, 440, 4, 0.005), p);
            tarik(m, fs / 2);
            cek(MesinAudio.rms(tarik(m, fs / 2)) < 0.002,
                    "aliran gate meredam sinyal pelan");
        }
        // Resample: 22050 separuh frame, SoX 48000 sebanding.
        {
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            p.targetFs = 22050;
            MesinAliran m = mesin(nada(fs, 440, 2, 0.25), p);
            float[] y = tarikHabis(m);
            cek(m.fsKeluaran() == 22050 && Math.abs(y.length / 2 - 44100) < 3000,
                    "aliran resample 22050 frame=" + (y.length / 2));
            p.targetFs = 48000; p.sox = true;
            m = mesin(nada(fs, 440, 2, 0.25), p);
            y = tarikHabis(m);
            cek(m.fsKeluaran() == 48000 && Math.abs(y.length / 2 - 96000) < 6000 && sehat(y),
                    "aliran resample SoX 48000 frame=" + (y.length / 2));
        }
        // Vokal Pro.
        {
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            p.karaoke = true;
            cek(MesinAudio.rms(tarik(mesin(nada440, p), fs / 2)) < 0.001,
                    "aliran karaoke menghilangkan tengah");
            p = new MesinAliran.Parameter(); p.doubler = true;
            float[] y = tarik(mesin(nada440, p), fs);
            cek(Math.abs(MesinAudio.rms(y) - 0.177) > 0.01 && sehat(y),
                    "aliran doubler berubah rms=" + MesinAudio.rms(y));
            p = new MesinAliran.Parameter(); p.whisper = true;
            double e100 = MesinAudio.energiFrek(
                    tarik(mesin(nada(fs, 100, 4, 0.3), p), fs), fs, 100);
            double e100Asli = MesinAudio.energiFrek(
                    Arrays.copyOf(nada(fs, 100, 4, 0.3), fs * 2), fs, 100);
            cek(e100 < e100Asli * 0.3, "aliran whisper melemahkan 100Hz");
            p = new MesinAliran.Parameter(); p.breath = true;
            MesinAliran m = mesin(nada(fs, 440, 4, 0.005), p);
            tarik(m, fs / 2);
            cek(MesinAudio.rms(tarik(m, fs / 2)) < 0.003,
                    "aliran breath meredam napas pelan");
            p = new MesinAliran.Parameter(); p.deesser = true;
            float[] desis8k = nada(fs, 8000, 4, 0.5);
            double eDe = MesinAudio.energiFrek(tarik(mesin(desis8k, p), fs), fs, 8000);
            double eDeAsli = MesinAudio.energiFrek(Arrays.copyOf(desis8k, fs * 2), fs, 8000);
            cek(eDe < eDeAsli * 0.8, "aliran de-esser menurunkan 8kHz keras");
            p = new MesinAliran.Parameter(); p.chorus = true;
            y = tarik(mesin(nada440, p), fs);
            double beda = 0;
            for (int i = 0; i < y.length; i++) beda += Math.abs(y[i] - nada440[i]);
            cek(beda / y.length > 0.01 && sehat(y), "aliran chorus berubah");
            // Auto-tune: nada 450 Hz (di atas A 440, nada terdekat
            // tetap A) digeser turun mendekati 440.
            p = new MesinAliran.Parameter(); p.autotunePersen = 100;
            m = mesin(nada(fs, 450, 8, 0.3), p);
            tarik(m, fs * 2);
            y = tarik(m, fs);
            cek(MesinAudio.energiFrek(y, fs, 440) > MesinAudio.energiFrek(y, fs, 450),
                    "aliran autotune 450->440 energi440=" + MesinAudio.energiFrek(y, fs, 440)
                            + " energi450=" + MesinAudio.energiFrek(y, fs, 450));
        }
        // Efek Spesial.
        {
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            p.chipmunk = true;
            MesinAliran m = mesin(nada440, p);
            tarik(m, fs / 2);
            float[] y = tarik(m, fs);
            cek(MesinAudio.energiFrek(y, fs, 660) > MesinAudio.energiFrek(y, fs, 440) * 3,
                    "aliran chipmunk 440->660");
            p = new MesinAliran.Parameter(); p.deep = true;
            m = mesin(nada440, p);
            tarik(m, fs / 2);
            y = tarik(m, fs);
            cek(MesinAudio.energiFrek(y, fs, 352) > MesinAudio.energiFrek(y, fs, 440) * 3,
                    "aliran deep 440->352");
            p = new MesinAliran.Parameter(); p.tape = true;
            y = tarikHabis(mesin(nada(fs, 440, 1, 0.25), p));
            cek(y.length / 2 > fs * 2.5 && sehat(y),
                    "aliran tape stop memanjang frame=" + (y.length / 2));
            p = new MesinAliran.Parameter(); p.robot = true;
            y = tarik(mesin(nada440, p), fs);
            double beda = 0;
            for (int i = 0; i < y.length; i++) beda += Math.abs(y[i] - nada440[i]);
            cek(beda / y.length > 0.005 && sehat(y), "aliran robot berubah");
            p = new MesinAliran.Parameter(); p.telepon = true;
            double eTel = MesinAudio.energiFrek(
                    tarik(mesin(nada(fs, 100, 4, 0.3), p), fs), fs, 100);
            double eAsli = MesinAudio.energiFrek(
                    Arrays.copyOf(nada(fs, 100, 4, 0.3), fs * 2), fs, 100);
            cek(eTel < eAsli * 0.3, "aliran telepon melemahkan 100Hz");
            p = new MesinAliran.Parameter(); p.radio = true;
            double eRadio = MesinAudio.energiFrek(
                    tarik(mesin(nada(fs, 100, 4, 0.3), p), fs), fs, 100);
            cek(eRadio < eAsli * 0.4, "aliran radio melemahkan 100Hz");
            p = new MesinAliran.Parameter(); p.vinyl = true;
            y = tarik(mesin(new float[fs * 4 * 2], p), fs);
            cek(MesinAudio.rms(y) > 0.001 && sehat(y),
                    "aliran vinyl crackle di senyap rms=" + MesinAudio.rms(y));
            p = new MesinAliran.Parameter(); p.delapanD = true;
            m = mesin(nada440, p);
            float[] awal = tarik(m, fs);
            float[] lanjut = tarik(m, fs);
            double rasioAwal = rmsKanal(awal, 0) / Math.max(1e-9, rmsKanal(awal, 1));
            double rasioLanjut = rmsKanal(lanjut, 0) / Math.max(1e-9, rmsKanal(lanjut, 1));
            cek(Math.abs(rasioAwal - rasioLanjut) > 0.3,
                    "aliran 8D pan berputar rasio " + rasioAwal + "->" + rasioLanjut);
        }
        // EQ & Master: mastering, limiter, pengaman, ruangan.
        {
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            p.masteringPersen = 100;
            float[] y = tarik(mesin(nada440, p), fs);
            cek(Math.abs(MesinAudio.rms(y) - 0.177) > 0.02 && sehat(y),
                    "aliran mastering 100% berubah rms=" + MesinAudio.rms(y));
            p = new MesinAliran.Parameter(); p.limiterPersen = 100;
            y = tarik(mesin(nada(fs, 440, 4, 0.9), p), fs);
            cek(MesinAudio.puncak(y) < 0.35, "aliran limiter 100% puncak=" + MesinAudio.puncak(y));
            p = new MesinAliran.Parameter();
            p.volumeAktif = true; p.volumePersen = 200; p.limiterPengaman = true;
            y = tarik(mesin(nada(fs, 440, 4, 0.8), p), fs);
            cek(sehat(y) && MesinAudio.rms(y) > 0.3,
                    "aliran limiter pengaman tidak pecah puncak=" + MesinAudio.puncak(y));
            // Ruangan mastering: ekor gema sesudah bunyi berhenti.
            float[] ledak = new float[fs * 3 * 2];
            System.arraycopy(nada(fs, 440, 1, 0.4), 0, ledak, 0, fs * 2);
            p = new MesinAliran.Parameter();
            p.masteringPersen = 50; p.ruanganIdx = 3;
            MesinAliran m = mesin(ledak, p);
            tarik(m, fs);
            cek(MesinAudio.rms(tarik(m, fs / 2)) > 0.005,
                    "aliran ruangan mastering bergema");
        }
        // Echo & Reverb: ekor terdengar, feedback/ukuran berpengaruh.
        {
            float[] ledak = new float[fs * 5 * 2];
            System.arraycopy(nada(fs, 440, 1, 0.4), 0, ledak, 0, fs * 2);
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            p.ekoAktif = true; p.delayMs = 300; p.feedbackPersen = 60;
            MesinAliran m = mesin(ledak, p);
            tarik(m, fs + fs / 2);
            double ekor = MesinAudio.rms(tarik(m, fs / 2));
            cek(ekor > 0.01, "aliran eko ekor rms=" + ekor);
            p = new MesinAliran.Parameter();
            p.gemaAktif = true; p.ukuranRuangan = 80; p.kelembutanGema = 50;
            m = mesin(ledak, p);
            tarik(m, fs);
            double ekorGema = MesinAudio.rms(tarik(m, fs / 2));
            cek(ekorGema > 0.005, "aliran gema ekor rms=" + ekorGema);
            p.ukuranRuangan = 0;
            m = mesin(ledak, p);
            tarik(m, fs);
            cek(MesinAudio.rms(tarik(m, fs / 2)) < 0.001,
                    "aliran gema ukuran 0 senyap");
        }
        // Fade & Noise.
        {
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            p.fadeAktif = true; p.fadeInDetik = 2;
            MesinAliran m = mesin(nada440, p);
            double awal = MesinAudio.rms(tarik(m, fs / 4));
            tarik(m, fs * 2);
            double lanjut = MesinAudio.rms(tarik(m, fs / 4));
            cek(awal < lanjut * 0.4, "aliran fade in rms " + awal + "->" + lanjut);
            p = new MesinAliran.Parameter();
            p.fadeAktif = true; p.fadeOutDetik = 2;
            float[] y = tarikHabis(mesin(nada(fs, 440, 4, 0.25), p));
            float[] ujung = Arrays.copyOfRange(y, y.length - fs / 2, y.length);
            cek(MesinAudio.rms(ujung) < 0.05, "aliran fade out ujung rms=" + MesinAudio.rms(ujung));
            p = new MesinAliran.Parameter(); p.highpass = true;
            double eHp = MesinAudio.energiFrek(
                    tarik(mesin(nada(fs, 40, 4, 0.3), p), fs), fs, 40);
            double e40 = MesinAudio.energiFrek(
                    Arrays.copyOf(nada(fs, 40, 4, 0.3), fs * 2), fs, 40);
            cek(eHp < e40 * 0.3, "aliran highpass melemahkan 40Hz");
            p = new MesinAliran.Parameter(); p.dengung = true;
            double eDengung = MesinAudio.energiFrek(
                    tarik(mesin(nada(fs, 50, 4, 0.3), p), fs), fs, 50);
            double e50 = MesinAudio.energiFrek(
                    Arrays.copyOf(nada(fs, 50, 4, 0.3), fs * 2), fs, 50);
            cek(eDengung < e50 * 0.3, "aliran dengung melemahkan 50Hz");
            p = new MesinAliran.Parameter(); p.watermark = true;
            double eWm = MesinAudio.energiFrek(
                    tarik(mesin(nada(fs, 18000, 4, 0.3), p), fs), fs, 18000);
            double e18k = MesinAudio.energiFrek(
                    Arrays.copyOf(nada(fs, 18000, 4, 0.3), fs * 2), fs, 18000);
            cek(eWm < e18k * 0.5, "aliran watermark melemahkan 18kHz");
            p = new MesinAliran.Parameter(); p.desis = true;
            double eDesis = MesinAudio.energiFrek(
                    tarik(mesin(nada(fs, 14000, 4, 0.05), p), fs), fs, 14000);
            double e14k = MesinAudio.energiFrek(
                    Arrays.copyOf(nada(fs, 14000, 4, 0.05), fs * 2), fs, 14000);
            cek(eDesis < e14k * 0.7, "aliran desis melemahkan 14kHz pelan");
            // De-click: lonjakan tunggal dibuang.
            float[] klik = nada(fs, 440, 4, 0.2);
            for (int i = 1000; i < klik.length / 2; i += 5000) {
                klik[i * 2] = 1f; klik[i * 2 + 1] = 1f;
            }
            p = new MesinAliran.Parameter(); p.declick = true;
            cek(MesinAudio.puncak(tarik(mesin(klik, p), fs)) < 0.4,
                    "aliran de-click membuang lonjakan");
            // Hening: 2 detik senyap awal dilewati.
            float[] heningAwal = new float[fs * 5 * 2];
            System.arraycopy(nada(fs, 440, 3, 0.3), 0, heningAwal, fs * 2 * 2, fs * 3 * 2);
            p = new MesinAliran.Parameter(); p.hening = true;
            m = mesin(heningAwal, p);
            // Sisa hening 0,5 dtk persis lama, lalu bunyi: 1 dtk
            // pertama sudah memuat bunyi (tanpa hening rms=0).
            cek(MesinAudio.rms(tarik(m, fs)) > 0.05 && m.posisiDetik() > 1.4,
                    "aliran hening awal dilewati posisi=" + m.posisiDetik());
        }
        // 3D/Spatial kiri-kanan dan naik-turun.
        {
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            p.tigaDAktif = true; p.rotasiHz = 0.5; p.intensitas3d = 100;
            MesinAliran m = mesin(nada440, p);
            float[] awal = tarik(m, fs / 2);
            tarik(m, fs / 2);
            float[] lanjut = tarik(m, fs / 2);
            double rAwal = rmsKanal(awal, 0) / Math.max(1e-9, rmsKanal(awal, 1));
            double rLanjut = rmsKanal(lanjut, 0) / Math.max(1e-9, rmsKanal(lanjut, 1));
            cek(Math.abs(rAwal - rLanjut) > 0.3,
                    "aliran 3D pan berputar rasio " + rAwal + "->" + rLanjut);
            p.arahUpDown = true;
            m = mesin(nada440, p);
            double rmsAwal = MesinAudio.rms(tarik(m, fs / 2));
            tarik(m, fs / 2);
            double rmsLanjut = MesinAudio.rms(tarik(m, fs / 2));
            cek(Math.abs(rmsAwal - rmsLanjut) > 0.02,
                    "aliran 3D naik-turun rms " + rmsAwal + "->" + rmsLanjut);
        }
        // Penstabil sesudah nada berubah.
        {
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            p.nadaSemitone = 3; p.penstabil = true;
            float[] y = tarik(mesin(nada(fs, 440, 4, 0.1), p), fs * 2);
            cek(sehat(y) && MesinAudio.rms(y) > 0.05,
                    "aliran penstabil berbunyi rms=" + MesinAudio.rms(y));
        }
        // SEMUA alat menyala nilai tepi + NaN: tidak kosong/pecah/NaN,
        // dan mengubahnya di tengah tidak menghentikan aliran.
        {
            MesinAliran.Parameter p = new MesinAliran.Parameter();
            p.declick = p.dengung = p.desis = p.highpass = p.watermark = true;
            p.kompresorAktif = true; p.ambangDb = -60; p.rasio = 20;
            p.multibandAktif = true; p.intensitasMb = 100; p.gateAktif = true;
            p.tempo = 1.5; p.nadaSemitone = 5; p.penstabil = true;
            p.doubler = p.whisper = p.breath = p.deesser = p.chorus = true;
            p.autotunePersen = 100;
            p.robot = p.chipmunk = p.telepon = p.radio = p.delapanD = p.vinyl = true;
            p.volumeAktif = true; p.volumePersen = 200;
            p.masteringPersen = 100; p.eqAktif = true;
            Arrays.fill(p.eqDb, 15);
            p.limiterPersen = 50; p.ruanganIdx = 4;
            p.panningAktif = true; p.panningPoin = 0;
            p.lebarAktif = true; p.lebarPersen = 200; p.tukarKanal = true;
            p.enhancerAktif = true; p.enhancerPersen = 100;
            p.widenerAktif = true; p.midPersen = 200; p.sidePersen = 200;
            p.loudNorm = true;
            p.ekoAktif = true; p.delayMs = 2000; p.feedbackPersen = 100;
            p.gemaAktif = true; p.ukuranRuangan = 100; p.kelembutanGema = 0;
            p.tigaDAktif = true; p.rotasiHz = 2; p.intensitas3d = 100;
            p.xoAktif = true;
            Arrays.fill(p.xoF, 100); Arrays.fill(p.xoV, 200);
            p.fadeAktif = true; p.fadeInDetik = 1; p.fadeOutDetik = 1;
            p.targetFs = 48000; p.sox = true;
            MesinAliran m = mesin(nada(fs, 440, 8, 0.5), p);
            float[] y = tarik(m, fs * 2);
            cek(sehat(y), "aliran semua alat tepi sehat puncak=" + MesinAudio.puncak(y));
            // Nilai NaN dari kolom rusak tidak membunuh aliran.
            p.volumePersen = Double.NaN; p.tempo = Double.NaN;
            p.nadaSemitone = Double.NaN; p.eqDb[0] = Double.NaN;
            p.delayMs = Double.NaN; p.xoV[0] = Double.NaN;
            m.aturParameter(p);
            y = tarik(m, fs);
            cek(sehat(y), "aliran nilai NaN tetap sehat puncak=" + MesinAudio.puncak(y));
        }
    }
}
