package com.pla.manajermandiri.mesin;

import java.io.File;
import java.nio.file.Files;

/** Uji ekspor bertahap hemat memori + posisi stereo tetap:
 * lagu 394 detik 48 kHz stereo dirender nada/kecepatan blok
 * demi blok dari berkas mentah, dienkode WAV dan MP3 mengalir
 * sampai 100 persen, hasil berubah sesuai pengaturan, dan
 * keseimbangan/korelasi kanal L/R terjaga (kiri tetap kiri,
 * kanan tetap kanan, tengah tetap tengah, tidak terbolak-balik
 * sekilas). Dijalankan juga terpisah dengan heap kecil sebagai
 * bukti batas memori rendah. */
final class UjiMesinEksporAliran {
    private UjiMesinEksporAliran() {}

    private static void cek(boolean ok, String nama) {
        UjiMesin.cek(ok, nama);
    }

    /** Musik uji stereo: akor berganti tiap 2 detik, melodi di
     *  kiri, harmoni di kanan, bass di tengah. Ditulis bertahap. */
    private static MesinSumberPcm.BerkasMentah buatLagu(File berkas,
            int fs, double detik) throws Exception {
        MesinSumberPcm.BerkasMentah m =
                new MesinSumberPcm.BerkasMentah(berkas);
        m.mulaiTulis();
        float[] buf = new float[8192 * 2];
        long total = Math.round(fs * detik);
        double[] akar = {220, 261.63, 329.63, 196};
        long pos = 0;
        while (pos < total) {
            int n = (int) Math.min(8192, total - pos);
            for (int i = 0; i < n; i++) {
                double t = (pos + i) / (double) fs;
                double f = akar[(int) (t / 2) % akar.length];
                double env = 0.75 + 0.25 * Math.sin(2 * Math.PI * 0.5 * t);
                double kiri = 0.42 * Math.sin(2 * Math.PI * f * 2 * t)
                        + 0.10 * Math.sin(2 * Math.PI * f * 4 * t);
                double kanan = 0.21 * Math.sin(2 * Math.PI * f * 3 * t)
                        + 0.05 * Math.sin(2 * Math.PI * f * 6 * t);
                double tengah = 0.20 * Math.sin(2 * Math.PI * f * t);
                buf[i * 2] = (float) ((kiri + tengah) * env);
                buf[i * 2 + 1] = (float) ((kanan + tengah) * env);
            }
            m.tulis(buf, n);
            pos += n;
        }
        m.selesaiTulis();
        return m;
    }

    private static MesinSumberPcm.BerkasMentah render(
            MesinSumberPcm.Sumber sumber, int fs, double semitone,
            double tempo, File berkas) throws Exception {
        MesinAliran aliran = new MesinAliran(sumber, fs);
        MesinAliran.Parameter par = new MesinAliran.Parameter();
        par.nadaSemitone = semitone;
        par.tempo = tempo;
        aliran.aturParameter(par);
        aliran.mulaiDari(0);
        MesinSumberPcm.BerkasMentah keluar =
                new MesinSumberPcm.BerkasMentah(berkas);
        keluar.mulaiTulis();
        float[] buf = new float[8192 * 2];
        int n;
        while ((n = aliran.isiBlok(buf, 8192)) > 0) keluar.tulis(buf, n);
        keluar.selesaiTulis();
        return keluar;
    }

    /** {rmsL, rmsR, korelasi, simpangan keseimbangan jendela} */
    private static double[] ukurStereo(MesinSumberPcm.Sumber s, int fs) {
        float[] buf = new float[8192 * 2];
        double kuL = 0, kuR = 0, kuLR = 0;
        long total = s.totalFrame(), pos = 0;
        int jendela = fs / 4;
        java.util.List<Double> seimbang = new java.util.ArrayList<>();
        double jL = 0, jR = 0;
        int jN = 0;
        while (pos < total) {
            int n = s.baca(pos, buf, 8192);
            if (n <= 0) break;
            for (int i = 0; i < n; i++) {
                double l = buf[i * 2], r = buf[i * 2 + 1];
                kuL += l * l; kuR += r * r; kuLR += l * r;
                jL += l * l; jR += r * r;
                if (++jN >= jendela) {
                    double rmsL = Math.sqrt(jL / jN);
                    double rmsR = Math.sqrt(jR / jN);
                    if (rmsL + rmsR > 1e-4)
                        seimbang.add((rmsL - rmsR) / (rmsL + rmsR));
                    jL = 0; jR = 0; jN = 0;
                }
            }
            pos += n;
        }
        double rmsL = Math.sqrt(kuL / Math.max(1, total));
        double rmsR = Math.sqrt(kuR / Math.max(1, total));
        double kor = kuLR / Math.max(1e-12, Math.sqrt(kuL * kuR));
        double rerata = 0;
        for (double v : seimbang) rerata += v;
        rerata /= Math.max(1, seimbang.size());
        double ragam = 0;
        for (double v : seimbang) ragam += (v - rerata) * (v - rerata);
        double simpangan = Math.sqrt(ragam / Math.max(1, seimbang.size()));
        return new double[]{rmsL, rmsR, kor, simpangan, rerata};
    }

    private static double frekDominanKiri(MesinSumberPcm.Sumber s,
                                          int fs, long mulaiFrame) {
        int n = fs;
        float[] buf = new float[n * 2];
        int dapat = s.baca(mulaiFrame, buf, n);
        int silang = 0;
        for (int i = 1; i < dapat; i++)
            if (buf[(i - 1) * 2] < 0 && buf[i * 2] >= 0) silang++;
        return silang * (double) fs / Math.max(1, dapat);
    }

    static void jalankan() throws Exception {
        File dir = Files.createTempDirectory("uji-ekspor-aliran").toFile();
        int fs = 48000;

        // --- Posisi stereo berbagai nada/tempo (lagu pendek) ---
        MesinSumberPcm.BerkasMentah pendek = buatLagu(
                new File(dir, "pendek.raw"), fs, 12);
        double[] ukurAsli = ukurStereo(pendek, fs);
        double[][] setelan = {{2, 1.0}, {-3, 1.0}, {5, 1.25},
                {-5, 0.8}, {0, 1.5}, {0, 0.7}, {3, 0.9}};
        for (double[] st : setelan) {
            MesinSumberPcm.BerkasMentah hasil = render(pendek, fs,
                    st[0], st[1], new File(dir,
                            "hasil-" + st[0] + "-" + st[1] + ".raw"));
            double[] u = ukurStereo(hasil, fs);
            String label = "stereo tetap nada " + st[0]
                    + " tempo " + st[1];
            double rasioAsli = ukurAsli[0] / ukurAsli[1];
            double rasioHasil = u[0] / u[1];
            cek(Math.abs(rasioHasil / rasioAsli - 1) < 0.12,
                    label + " rasio L/R " + rasioAsli + "->" + rasioHasil);
            cek(Math.abs(u[2] - ukurAsli[2]) < 0.20,
                    label + " korelasi " + ukurAsli[2] + "->" + u[2]);
            cek(u[3] < ukurAsli[3] + 0.08,
                    label + " keseimbangan tidak melayang simpangan "
                            + ukurAsli[3] + "->" + u[3]);
            cek(Math.signum(u[4]) == Math.signum(ukurAsli[4])
                            && Math.abs(u[4] - ukurAsli[4]) < 0.10,
                    label + " arah posisi " + ukurAsli[4] + "->" + u[4]);
            hasil.tutup();
        }
        pendek.tutup();

        // Kiri saja / kanan saja / tengah saja harus tetap persis
        // di posisinya pada berbagai nada/tempo.
        String[] namaPosisi = {"kiri saja", "kanan saja", "tengah saja"};
        for (int posisi = 0; posisi < 3; posisi++) {
            MesinSumberPcm.BerkasMentah sumberPosisi =
                    new MesinSumberPcm.BerkasMentah(new File(dir,
                            "posisi" + posisi + ".raw"));
            sumberPosisi.mulaiTulis();
            float[] bufPosisi = new float[8192 * 2];
            long totalPosisi = fs * 6L, posP = 0;
            while (posP < totalPosisi) {
                int n = (int) Math.min(8192, totalPosisi - posP);
                for (int i = 0; i < n; i++) {
                    double t = (posP + i) / (double) fs;
                    double v = 0.4 * Math.sin(2 * Math.PI * 440 * t)
                            + 0.15 * Math.sin(2 * Math.PI * 880 * t);
                    bufPosisi[i * 2] = posisi == 1 ? 0 : (float) v;
                    bufPosisi[i * 2 + 1] = posisi == 0 ? 0 : (float) v;
                }
                sumberPosisi.tulis(bufPosisi, n);
                posP += n;
            }
            sumberPosisi.selesaiTulis();
            for (double[] st : setelan) {
                MesinSumberPcm.BerkasMentah hasilPosisi = render(
                        sumberPosisi, fs, st[0], st[1], new File(dir,
                                "posisi-hasil.raw"));
                double[] u = ukurStereo(hasilPosisi, fs);
                String label = namaPosisi[posisi] + " nada " + st[0]
                        + " tempo " + st[1];
                if (posisi == 0)
                    cek(u[1] < u[0] * 0.02, label + " kanan tetap senyap rmsL "
                            + u[0] + " rmsR " + u[1]);
                else if (posisi == 1)
                    cek(u[0] < u[1] * 0.02, label + " kiri tetap senyap rmsL "
                            + u[0] + " rmsR " + u[1]);
                else
                    cek(Math.abs(u[0] / u[1] - 1) < 0.03 && u[2] > 0.98,
                            label + " tetap tengah rasio " + (u[0] / u[1])
                                    + " korelasi " + u[2]);
                hasilPosisi.tutup();
            }
            sumberPosisi.tutup();
        }

        // --- Lagu panjang 394 detik 48 kHz stereo ---
        long mulaiWaktu = System.currentTimeMillis();
        MesinSumberPcm.BerkasMentah lagu = buatLagu(
                new File(dir, "lagu394.raw"), fs, 394);
        cek(lagu.totalFrame() == 394L * fs,
                "lagu uji 394 detik 48kHz stereo frame " + lagu.totalFrame());
        double frekAsli = frekDominanKiri(lagu, fs, fs * 10L);
        MesinSumberPcm.BerkasMentah hasil = render(lagu, fs, 2, 1.25,
                new File(dir, "hasil394.raw"));
        double durasiHasil = hasil.totalFrame() / (double) fs;
        cek(Math.abs(durasiHasil - 394 / 1.25) < 2.0,
                "render 394 detik tempo 1,25 durasi " + durasiHasil);
        double frekHasil = frekDominanKiri(hasil, fs, fs * 8L);
        cek(frekHasil > frekAsli * 1.05,
                "nada naik terbukti frek kiri " + frekAsli
                        + "->" + frekHasil);
        double[] uAsli = ukurStereo(lagu, fs);
        double[] uHasil = ukurStereo(hasil, fs);
        cek(Math.abs((uHasil[0] / uHasil[1]) / (uAsli[0] / uAsli[1]) - 1)
                        < 0.12,
                "lagu panjang rasio L/R terjaga " + (uAsli[0] / uAsli[1])
                        + "->" + (uHasil[0] / uHasil[1]));
        cek(Math.abs(uHasil[2] - uAsli[2]) < 0.20,
                "lagu panjang korelasi stereo terjaga " + uAsli[2]
                        + "->" + uHasil[2]);

        int[] persenWav = {0};
        File wav = new File(dir, "hasil394.wav");
        MesinEksporPcmAliran.tulisWav(hasil, fs, 24, wav,
                p -> persenWav[0] = Math.max(persenWav[0], p));
        long harapWav = 44 + hasil.totalFrame() * 2L * 3;
        cek(persenWav[0] == 100 && wav.length() == harapWav,
                "ekspor WAV 394 detik sampai 100 persen ukuran "
                        + wav.length() + " harap " + harapWav);

        int[] persenMp3 = {0};
        File mp3 = new File(dir, "hasil394.mp3");
        MesinMp3.enkodeAliran(hasil, fs, 192, mp3,
                p -> persenMp3[0] = Math.max(persenMp3[0], p));
        long harapFrameMp3 = (hasil.totalFrame() + 1151) / 1152;
        long bytePerFrame = 144L * 192000 / fs;
        cek(persenMp3[0] == 100
                        && Math.abs(mp3.length()
                                - harapFrameMp3 * bytePerFrame)
                                <= harapFrameMp3,
                "ekspor MP3 394 detik sampai 100 persen ukuran "
                        + mp3.length() + " frame " + harapFrameMp3);
        System.out.println("UJI EKSPOR ALIRAN 394 detik selesai dalam "
                + (System.currentTimeMillis() - mulaiWaktu) + " ms, "
                + "heap terpakai sekitar "
                + ((Runtime.getRuntime().totalMemory()
                        - Runtime.getRuntime().freeMemory()) / 1048576)
                + " MB");
        // Hasil berkas WAV/MP3 benar-benar berbeda dari asli:
        // beda sampel segmen tengah besar, bukan salinan asli.
        {
            float[] asliSeg = new float[fs * 2];
            float[] hasilSeg = new float[fs * 2];
            lagu.baca(fs * 10L, asliSeg, fs);
            hasil.baca(fs * 8L, hasilSeg, fs);
            double beda = 0, energi = 0;
            for (int i = 0; i < asliSeg.length; i++) {
                double d = asliSeg[i] - hasilSeg[i];
                beda += d * d;
                energi += (double) asliSeg[i] * asliSeg[i];
            }
            cek(Math.sqrt(beda / Math.max(1e-12, energi)) > 0.5,
                    "hasil simpan berbeda terukur dari asli rasio beda "
                            + Math.sqrt(beda / Math.max(1e-12, energi)));
        }
        lagu.tutup(); hasil.tutup();

        // Bunyi kirim dibedakan per jenis berkas.
        cek(MesinSuara.jenisKirim("lagu.mp3")
                        .equals(MesinSuara.KIRIM_AUDIO)
                        && MesinSuara.jenisKirim("aplikasi.apk")
                                .equals(MesinSuara.KIRIM_APK)
                        && MesinSuara.jenisKirim("foto.jpg")
                                .equals(MesinSuara.KIRIM_FOTO)
                        && MesinSuara.jenisKirim("video.mp4")
                                .equals(MesinSuara.KIRIM_VIDEO)
                        && MesinSuara.jenisKirim("dokumen.pdf")
                                .equals(MesinSuara.KIRIM_DOKUMEN)
                        && MesinSuara.jenisKirim("arsip.zip")
                                .equals(MesinSuara.KIRIM_ARSIP)
                        && MesinSuara.jenisKirim("berkas.xyz")
                                .equals(MesinSuara.KIRIM_LAINNYA),
                "jenis bunyi kirim per berkas");
        // Semua nada kirim berpasangan berbeda terukur.
        String[] jenisKirim = {MesinSuara.KIRIM_AUDIO,
                MesinSuara.KIRIM_APK, MesinSuara.KIRIM_FOTO,
                MesinSuara.KIRIM_VIDEO, MesinSuara.KIRIM_DOKUMEN,
                MesinSuara.KIRIM_ARSIP, MesinSuara.KIRIM_LAINNYA};
        for (int i = 0; i < jenisKirim.length; i++)
            for (int j = i + 1; j < jenisKirim.length; j++) {
                short[] a = MesinSuara.pcmNada(jenisKirim[i]);
                short[] b = MesinSuara.pcmNada(jenisKirim[j]);
                int n = Math.min(a.length, b.length);
                double beda = 0;
                for (int k = 0; k < n; k++) {
                    double d = (a[k] - b[k]) / 32768.0;
                    beda += d * d;
                }
                cek(Math.sqrt(beda / n) > 0.05,
                        "nada kirim " + jenisKirim[i] + " berbeda dari "
                                + jenisKirim[j] + " rms beda "
                                + Math.sqrt(beda / n));
            }
        short[] nadaAudio = MesinSuara.pcmNada(MesinSuara.KIRIM_AUDIO);
        short[] nadaApk = MesinSuara.pcmNada(MesinSuara.KIRIM_APK);
        double bedaNada = 0;
        int nNada = Math.min(nadaAudio.length, nadaApk.length);
        for (int i = 0; i < nNada; i++) {
            double d = (nadaAudio[i] - nadaApk[i]) / 32768.0;
            bedaNada += d * d;
        }
        cek(nadaAudio.length != nadaApk.length
                        && Math.sqrt(bedaNada / nNada) > 0.05,
                "bunyi kirim audio berbeda dari kirim APK rms beda "
                        + Math.sqrt(bedaNada / nNada));
    }

    /** Bukti batas memori rendah: jalankan dengan -Xmx64m. */
    public static void main(String[] args) throws Exception {
        jalankan();
        System.out.println("LULUS ekspor aliran heap rendah");
    }
}
