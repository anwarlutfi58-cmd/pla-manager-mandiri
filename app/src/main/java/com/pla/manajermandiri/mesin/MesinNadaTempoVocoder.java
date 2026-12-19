package com.pla.manajermandiri.mesin;

/** Bagian vocoder MesinNadaTempo: regang waktu phase vocoder STFT
 * multi-resolusi 3 pita. Ubah regang fase hanya di berkas ini.
 * Kelas induk MesinNadaTempo, bukan kelas tersendiri. */
abstract class MesinNadaTempoVocoder extends MesinNadaTempoFormant {
    /** Regang waktu phase vocoder multi-resolusi: lagu dipisah
     * silang pita 250/2500 Hz, tiap pita jendelanya sendiri
     * (rendah 4096/512, tengah 2048/256, tinggi 1024/128 pada
     * 44,1 kHz), lalu dijumlah lagi. A/B terukur lawan ground
     * truth analitis (vokal+bass+akor+drum, nada +/-3/+/-5):
     * LSD spektral multi-pita 831 lawan 992 satu jendela
     * 2048/256 dan 1288 satu jendela 4096/512; bass tetap
     * rapat harmoniknya, serangan/desis tidak smear.
     * Formant hanya di pita tengah (resonansi suara di sana);
     * pita rendah/tinggi bergeser utuh bersama nada. */
    static float[] regangFase(float[] in, int fs, double R,
                              double faktorFormant) {
        if (in.length == 0) return new float[0];
        R = MesinKolomSaklar.jepitAman(R, 0.05, 20.0, 1.0);
        faktorFormant = MesinKolomSaklar.jepitAman(faktorFormant, 0.25, 4.0, 1.0);
        if (R == 1.0 && faktorFormant == 1.0) return in.clone();
        float[][] pita = MesinSilangPita.pisah(in, fs);
        int[][] jendela = MesinSilangPita.jendelaPita(fs);
        float[] hasil = null;
        for (int b = 0; b < 3; b++) {
            float[] regang = regangFasePita(pita[b], fs, R,
                    b == 1 ? faktorFormant : 1.0,
                    jendela[b][0], jendela[b][1]);
            if (hasil == null) hasil = regang;
            else {
                int n = Math.min(hasil.length, regang.length);
                for (int i = 0; i < n; i++) hasil[i] += regang[i];
            }
        }
        // Koreksi amplop spektral (20 Des 2026): A/B ground truth
        // nada +/-3/+/-5 tempo 0,5/0,75/1,5, pita 2-6 kHz naik
        // 0,55-0,75x menjadi 0,73-1,20x, 120-500 Hz 0,63-0,86x
        // menjadi 0,82-1,00x, denyut envelope turun semua kasus
        // (rata 2,41 -> 2,31 dB), RMS tetap 1,000x asli.
        return koreksiAmplop(in, hasil, fs);
    }

    /** Pulihkan amplop spektral jangka panjang yang hilang di
     *  vocoder (pita silang saling meniadakan + interpolasi
     *  magnitudo mengoles harmonik): gain halus per bin dari
     *  rata-rata magnitudo masuk lawan keluar, dijepit
     *  0,5..2,5, hanya di bin yang berisi bunyi. Level total
     *  tetap disamakan RMS di samakanLevel. */
    static float[] koreksiAmplop(float[] in, float[] out, int fs) {
        int n = 2048, hop = 512, bins = n / 2 + 1;
        int frameIn = in.length / 2, frameOut = out.length / 2;
        if (frameIn < n || frameOut < n) return out;
        double[] win = new double[n];
        for (int i = 0; i < n; i++)
            win[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / n);
        double[] avgIn = new double[bins], avgOut = new double[bins];
        double[] re = new double[n], im = new double[n];
        int hitung = 0;
        for (int s0 = 0; s0 + n <= frameIn; s0 += hop) {
            for (int i = 0; i < n; i++) {
                re[i] = (in[(s0 + i) * 2] + in[(s0 + i) * 2 + 1]) * 0.5 * win[i];
                im[i] = 0;
            }
            fft(re, im, false);
            for (int b = 0; b < bins; b++)
                avgIn[b] += Math.sqrt(re[b] * re[b] + im[b] * im[b]);
            hitung++;
        }
        int hitungOut = 0;
        for (int s0 = 0; s0 + n <= frameOut; s0 += hop) {
            for (int i = 0; i < n; i++) {
                re[i] = (out[(s0 + i) * 2] + out[(s0 + i) * 2 + 1]) * 0.5 * win[i];
                im[i] = 0;
            }
            fft(re, im, false);
            for (int b = 0; b < bins; b++)
                avgOut[b] += Math.sqrt(re[b] * re[b] + im[b] * im[b]);
            hitungOut++;
        }
        if (hitung == 0 || hitungOut == 0) return out;
        double maks = 0;
        for (int b = 0; b < bins; b++) {
            avgIn[b] /= hitung; avgOut[b] /= hitungOut;
            maks = Math.max(maks, avgIn[b]);
        }
        double[] gain = new double[bins];
        for (int b = 0; b < bins; b++) {
            if (avgIn[b] < maks * 1e-4 || avgOut[b] <= 1e-12) gain[b] = 1;
            else gain[b] = Math.max(0.5, Math.min(2.5,
                    avgIn[b] / avgOut[b]));
        }
        // Haluskan gain di skala log-frekuensi (lebar +-1/6 oktaf)
        // supaya tidak jadi sisir/gua.
        double[] halus = new double[bins];
        int binBatas = (int) (7000.0 * n / fs);
        int binMulaiTaper = (int) (4500.0 * n / fs);
        for (int b = 0; b < bins; b++) {
            int lebar = Math.max(2, b / 8);
            double jumlah = 0, bobot = 0;
            for (int k = Math.max(0, b - lebar);
                    k <= Math.min(bins - 1, b + lebar); k++) {
                double w = 1.0 - Math.abs(k - b) / (lebar + 1.0);
                jumlah += Math.log(gain[k]) * w; bobot += w;
            }
            double kuat = b <= binMulaiTaper ? 1.0
                    : b >= binBatas ? 0.0
                    : (double) (binBatas - b)
                            / (binBatas - binMulaiTaper);
            halus[b] = Math.exp(kuat * jumlah / bobot);
        }
        float[] hasil = new float[out.length];
        float[] bobot = new float[frameOut];
        for (int s0 = 0; s0 + n <= frameOut; s0 += hop) {
            for (int i = 0; i < n; i++) {
                re[i] = out[(s0 + i) * 2] * win[i];
                im[i] = out[(s0 + i) * 2 + 1] * win[i];
            }
            fft(re, im, false);
            for (int b = 0; b < bins; b++) {
                re[b] *= halus[b]; im[b] *= halus[b];
                if (b > 0 && b < bins - 1) {
                    re[n - b] *= halus[b]; im[n - b] *= halus[b];
                }
            }
            fft(re, im, true);
            for (int i = 0; i < n; i++) {
                hasil[(s0 + i) * 2] += (float) (re[i] * win[i]);
                hasil[(s0 + i) * 2 + 1] += (float) (im[i] * win[i]);
                bobot[s0 + i] += (float) (win[i] * win[i]);
            }
        }
        for (int i = 0; i < frameOut; i++) {
            if (bobot[i] > 1e-8) {
                hasil[i * 2] /= bobot[i];
                hasil[i * 2 + 1] /= bobot[i];
            } else {
                hasil[i * 2] = out[i * 2];
                hasil[i * 2 + 1] = out[i * 2 + 1];
            }
        }
        return hasil;
    }

    /** Satu pita phase vocoder: durasi keluar = durasi masuk * R,
     *  nada tetap. faktorFormant != 1 me-warp amplop spektral. */
    static float[] regangFasePita(float[] in, int fs, double R,
                                  double faktorFormant, int n, int hop) {
        int frames = in.length / 2;
        if (frames == 0) return new float[0];
        R = MesinKolomSaklar.jepitAman(R, 0.05, 20.0, 1.0);
        faktorFormant = MesinKolomSaklar.jepitAman(faktorFormant, 0.25, 4.0, 1.0);
        if (R == 1.0 && faktorFormant == 1.0) return in.clone();
        int bins = n / 2 + 1;
        double[] win = new double[n];
        for (int i = 0; i < n; i++)
            win[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / n);
        // Bingkai analisis menutupi sinyal berlapis nol n di kedua ujung
        // (bingkai k mulai di sampel masuk k*hop - n).
        int jumlahBingkai = (frames + n) / hop + 1;
        int jumlahSintesis = (int) Math.floor((jumlahBingkai - 1) * R) + 1;
        int panjangKeluar = (jumlahSintesis - 1) * hop + n;
        float[] out = new float[panjangKeluar * 2];
        float[] bobot = new float[panjangKeluar];

        // Cincin bingkai: perlu k-2..k+3 (batas pre-transient + lihat
        // transient berikutnya). Bingkai dimuat urut naik satu kali.
        BingkaiAnalisis[] cincin = new BingkaiAnalisis[16];
        int dimuatSampai = -1;
        double[] magMidLalu = null;
        double[] magMidBuf = new double[bins];
        double energiLalu = 0, energiTinggiLalu = 0;
        int transientTerakhir = -100;
        int binTinggi = (int) (3000.0 * bins / (fs / 2.0));
        double[] re = new double[n], im = new double[n];

        double[][] faseSintesis = new double[2][bins];
        double[] faseMidSintesis = new double[bins];
        double[][] magI = new double[2][bins];
        double[] mid = new double[bins];
        double[] gainFormant = new double[bins];
        java.util.Arrays.fill(gainFormant, 1.0);
        boolean gainSiap = false;
        PenyanggaFormant bufFormant = new PenyanggaFormant();
        double[] harap = new double[bins]; // lompatan fase yang diharapkan
        for (int b = 0; b < bins; b++) harap[b] = 2 * Math.PI * hop * b / n;
        int[] puncakBin = new int[bins];
        double pLalu = -1e9;

        for (int m = 0; m < jumlahSintesis; m++) {
            double p = m / R;
            int k = Math.min((int) Math.floor(p), jumlahBingkai - 2);
            double frac = p - k;
            // Muat bingkai sampai k+3 (lihat ke depan untuk transient).
            int perlu = Math.min(jumlahBingkai - 1, k + 3);
            while (dimuatSampai < perlu) {
                int kk = ++dimuatSampai;
                // Pakai ulang slot cincin (bingkai kk-16 sudah tidak
                // diperlukan) supaya tidak mengalokasi per bingkai.
                BingkaiAnalisis bing = cincin[kk % cincin.length];
                if (bing == null) bing = new BingkaiAnalisis(bins);
                bing.transien = false;
                int mulai = kk * hop - n;
                for (int i = 0; i < n; i++) {
                    int s = mulai + i;
                    double l = 0, r = 0;
                    if (s >= 0 && s < frames) {
                        l = in[s * 2] * win[i];
                        r = in[s * 2 + 1] * win[i];
                    }
                    re[i] = l; im[i] = r; // kemas stereo: L + iR
                }
                fft(re, im, false);
                double[] magMid = magMidBuf;
                for (int b = 0; b < bins; b++) {
                    int cermin = (n - b) % n;
                    double zcRe = re[cermin], zcIm = -im[cermin];
                    double lRe = (re[b] + zcRe) / 2, lIm = (im[b] + zcIm) / 2;
                    double dRe = re[b] - zcRe, dIm = im[b] - zcIm;
                    double rRe = dIm / 2, rIm = -dRe / 2; // R = -i*(Z-conj)/2
                    bing.mag[0][b] = Math.sqrt(lRe * lRe + lIm * lIm);
                    bing.fase[0][b] = atan2Cepat(lIm, lRe);
                    bing.mag[1][b] = Math.sqrt(rRe * rRe + rIm * rIm);
                    bing.fase[1][b] = atan2Cepat(rIm, rRe);
                    bing.midRe[b] = lRe + rRe;
                    bing.midIm[b] = lIm + rIm;
                    bing.faseMid[b] = (bing.midRe[b] == 0
                            && bing.midIm[b] == 0) ? bing.fase[0][b]
                            : atan2Cepat(bing.midIm[b], bing.midRe[b]);
                    magMid[b] = (bing.mag[0][b] + bing.mag[1][b]) / 2;
                }
                // Detektor transient majemuk (compound): fluks spektral
                // + lonjakan energi, atau fluks wilayah tinggi tajam.
                if (magMidLalu != null) {
                    double fluks = 0, jumlah = 0, fluksT = 0, jumlahT = 0;
                    double energi = 0, energiT = 0;
                    for (int b = 0; b < bins; b++) {
                        double naik = Math.max(0, magMid[b] - magMidLalu[b]);
                        fluks += naik; jumlah += magMid[b];
                        energi += magMid[b] * magMid[b];
                        if (b >= binTinggi) {
                            fluksT += naik; jumlahT += magMid[b];
                            energiT += magMid[b] * magMid[b];
                        }
                    }
                    fluks /= jumlah + 1e-12;
                    fluksT /= jumlahT + 1e-12;
                    double rasio = energi / (energiLalu + 1e-12);
                    double rasioT = energiT / (energiTinggiLalu + 1e-12);
                    boolean t = (fluks > 0.40 && rasio > 1.8)
                            || (fluksT > 0.60 && rasioT > 3.0 && rasio > 1.3);
                    if (t && kk - transientTerakhir >= 2 && energi > 1e-9) {
                        bing.transien = true;
                        transientTerakhir = kk;
                    }
                    energiLalu = energi; energiTinggiLalu = energiT;
                } else {
                    double energi = 0, energiT = 0;
                    for (int b = 0; b < bins; b++) {
                        energi += magMid[b] * magMid[b];
                        if (b >= binTinggi) energiT += magMid[b] * magMid[b];
                    }
                    energiLalu = energi; energiTinggiLalu = energiT;
                }
                // Tukar buffer: yang lama jadi buffer tulis berikutnya.
                double[] tukar = magMidLalu;
                magMidLalu = magMid;
                magMidBuf = tukar != null ? tukar : new double[bins];
                cincin[kk % cincin.length] = bing;
            }
            BingkaiAnalisis bA = cincin[k % cincin.length];
            BingkaiAnalisis bB = cincin[(k + 1) % cincin.length];

            boolean lewatiTransient = false;
            for (int t = (int) Math.floor(pLalu) + 1; t <= (int) Math.floor(p); t++)
                if (t >= 0 && t < jumlahBingkai
                        && cincin[t % cincin.length] != null
                        && cincin[t % cincin.length].transien)
                    lewatiTransient = true;
            boolean reset = m == 0 || lewatiTransient;
            double fracMag = frac;
            // Smoothing OFF menyeberangi transient: jangan interpolasi
            // magnitudo masuk ke bingkai transient (anti gema/pre-echo).
            if (bB.transien && frac > 0 && p < k + 1) fracMag = 0;
            if (reset && m > 0) {
                int dekat = Math.max(0, Math.min(jumlahBingkai - 1,
                        (int) Math.round(p)));
                BingkaiAnalisis bDekat = cincin[dekat % cincin.length];
                // Reset fase TERKOREKSI: salinan mentah fase analisis
                // (waktu masuk) ke sintesis (waktu regang) melompat
                // sembarang untuk bunyi tunak di bawah drum = saling
                // meniadakan di OLA, hilang-timbul tiap serangan
                // (tempo 1,5 puncak/crest runtuh 0,758/3,34).
                // Fase analisis diputar maju sebesar lompatan yang
                // diharapkan x jarak bingkai (m-dekat): serangan
                // tetap tajam, bunyi tunak tetap nyambung (tempo
                // 1,5 puncak/crest 0,815/3,58, gabungan -5+0,5
                // envelope std 1,32->1,17 dB, musik tunak pitch -5
                // envelope std/rentang 1,22/4,13->1,13/3,64 dB).
                // Putar maju dengan frekuensi SEJATI tiap bin
                // (harap + deviasi terukur antar bingkai), bukan
                // frekuensi tengah bin: selisihnya menumpuk dan
                // memutar hubungan fase antar harmonik = gua.
                BingkaiAnalisis bSesudah = dekat + 1 < jumlahBingkai
                        ? cincin[(dekat + 1) % cincin.length] : null;
                for (int ch = 0; ch < 2; ch++)
                    for (int b = 0; b < bins; b++) {
                        double d = bSesudah == null ? 0 : bungkusFase(
                                bSesudah.fase[ch][b] - bDekat.fase[ch][b]
                                        - harap[b]);
                        faseSintesis[ch][b] = bDekat.fase[ch][b]
                                + (harap[b] + d) * (m - dekat);
                    }
                for (int b = 0; b < bins; b++) {
                    double d = bSesudah == null ? 0 : bungkusFase(
                            faseTengah(bSesudah, b) - faseTengah(bDekat, b)
                                    - harap[b]);
                    faseMidSintesis[b] = faseTengah(bDekat, b)
                            + (harap[b] + d) * (m - dekat);
                }
                if (dekat == k) fracMag = 0;
                else if (dekat == k + 1) fracMag = 1;
            }
            pLalu = p;
            if (m == 0) {
                for (int ch = 0; ch < 2; ch++)
                    System.arraycopy(bA.fase[ch], 0, faseSintesis[ch], 0, bins);
                for (int b = 0; b < bins; b++)
                    faseMidSintesis[b] = faseTengah(bA, b);
            }
            for (int ch = 0; ch < 2; ch++)
                for (int b = 0; b < bins; b++)
                    magI[ch][b] = bA.mag[ch][b] * (1 - fracMag)
                            + bB.mag[ch][b] * fracMag;
            // Batas pre-transient: magnitudo sebelum transient tidak
            // boleh melebihi 1,5x bingkai sebelum serangan (jendela
            // analisis sudah menyentuh serangan lebih dulu; tanpa batas
            // ini bunyi bocor sebelum waktunya = pre-echo kaset).
            for (int t = k + 1; t <= k + 3 && t < jumlahBingkai; t++) {
                BingkaiAnalisis bT = cincin[t % cincin.length];
                if (bT != null && bT.transien && p < t) {
                    BingkaiAnalisis ref = t >= 3
                            ? cincin[(t - 3) % cincin.length] : null;
                    if (ref != null)
                        for (int ch = 0; ch < 2; ch++)
                            for (int b = 0; b < bins; b++)
                                magI[ch][b] = Math.min(magI[ch][b],
                                        ref.mag[ch][b] * 1.5 + 1e-9);
                    break;
                }
            }
            for (int b = 0; b < bins; b++)
                mid[b] = (magI[0][b] + magI[1][b]) / 2;

            // Energi tiap kanal sebelum formant: dipulihkan
            // sesudahnya supaya rasio L/R (posisi stereo) tidak
            // bergeser oleh gain formant yang sama di kedua kanal
            // tetapi isi spektralnya berbeda.
            double[] energiKanal = new double[2];
            for (int ch = 0; ch < 2; ch++)
                for (int b = 0; b < bins; b++)
                    energiKanal[ch] += magI[ch][b] * magI[ch][b];
            // Formant preserved: warp amplop cepstral.
            if (faktorFormant != 1.0) {
                // Gain diperbarui TIAP bingkai dan dihaluskan dengan
                // konstanta waktu ~3072 sampel: gain bertangga
                // membuat denyut hilang-timbul pada vokal.
                double[] gainBaru = gainAmplopFormant(mid, fs, n,
                        faktorFormant, bufFormant);
                if (reset || !gainSiap) {
                    System.arraycopy(gainBaru, 0, gainFormant, 0, bins);
                    gainSiap = true;
                } else {
                    for (int b = 0; b < bins; b++)
                        gainFormant[b] += (1 - Math.exp(-hop / 3072.0))
                            * (gainBaru[b] - gainFormant[b]);
                }
                for (int ch = 0; ch < 2; ch++)
                    for (int b = 0; b < bins; b++)
                        magI[ch][b] *= gainFormant[b];
                // Rasio energi L/R dipulihkan (posisi stereo tetap),
                // level total formant dipertahankan faktor bersama.
                double faktorLevelFormant = 1.0;
                {
                    double totalAsli = energiKanal[0] + energiKanal[1];
                    double totalBaru = 0;
                    for (int ch = 0; ch < 2; ch++)
                        for (int b = 0; b < bins; b++)
                            totalBaru += magI[ch][b] * magI[ch][b];
                    if (totalAsli > 1e-18 && totalBaru > 1e-18)
                        faktorLevelFormant = Math.sqrt(
                                totalBaru / totalAsli);
                }
                for (int ch = 0; ch < 2; ch++) {
                    double energiBaru = 0;
                    for (int b = 0; b < bins; b++)
                        energiBaru += magI[ch][b] * magI[ch][b];
                    if (energiBaru > 1e-18 && energiKanal[ch] > 0) {
                        double skala = Math.sqrt(
                                energiKanal[ch] / energiBaru)
                                * faktorLevelFormant;
                        for (int b = 0; b < bins; b++)
                            magI[ch][b] *= skala;
                    }
                }
                for (int b = 0; b < bins; b++)
                    mid[b] = (magI[0][b] + magI[1][b]) / 2;
            }
            // Tanpa kompensasi level tetap: level akhir
            // disamakan persis RMS-nya dengan asli di
            // MesinNadaTempo.samakanLevel (suara tidak boleh
            // rendah, tidak pula naik).

            // Puncak spektral (bersama kedua kanal: channels together).
            double maksMid = 0;
            for (int b = 0; b < bins; b++) maksMid = Math.max(maksMid, mid[b]);
            int jumlahPuncak = 0;
            if (maksMid > 1e-12)
                for (int b = 1; b < bins - 1; b++)
                    if (mid[b] >= mid[b - 1] && mid[b] >= mid[b + 1]
                            && mid[b] > maksMid * 3e-5)
                        puncakBin[jumlahPuncak++] = b;
            if (!reset) {
                // Majukan fase puncak SEKALI untuk kedua kanal
                // (dari fase tengah), lalu tiap kanal diletakkan
                // pada beda fase aslinya terhadap tengah: posisi
                // stereo tidak melayang/terbolak-balik.
                // Deviasi fase diinterpolasi antar pasangan
                // bingkai (bukan dibekukan lalu melompat):
                // hubungan fase antar harmonik tetap seperti
                // suara asli, tidak hanyut sendiri-sendiri.
                BingkaiAnalisis bFaseAwal = fracMag < 0.5 ? bA : bB;
                BingkaiAnalisis bC = k + 2 < jumlahBingkai
                        ? cincin[(k + 2) % cincin.length] : bB;
                for (int i = 0; i < jumlahPuncak; i++) {
                    int pk = puncakBin[i];
                    double faseA = faseTengah(bA, pk);
                    double d = bungkusFase(faseTengah(bB, pk) - faseA
                            - harap[pk]);
                    double d2 = bungkusFase(faseTengah(bC, pk)
                            - faseTengah(bB, pk) - harap[pk]);
                    double dev = d * (1 - frac) + d2 * frac;
                    faseMidSintesis[pk] += harap[pk] + dev;
                    // TANPA relock fase ke analisis: tarikan 0,45
                    // per bingkai versi lama melawan kemajuan fase
                    // sejati, OLA saling meniadakan sebagian =
                    // level/RMS turun (terukur RMS 0,94x lawan
                    // 1,06x tanpa relock) dan bunyi kusam. Fase
                    // puncak cukup dimajukan frekuensi sejatinya
                    // + identity locking wilayahnya.
                    double tengahFase = faseTengah(bFaseAwal, pk);
                    for (int ch = 0; ch < 2; ch++)
                        faseSintesis[ch][pk] = faseMidSintesis[pk]
                                + bungkusFase(bFaseAwal.fase[ch][pk]
                                        - tengahFase);
                }
            }
            if (jumlahPuncak > 0) {
                // Identity phase locking: bin bukan puncak mengikuti fase
                // analisis relatif terhadap puncak wilayahnya.
                BingkaiAnalisis bFase = fracMag < 0.5 ? bA : bB;
                int batasKiri = 0;
                for (int i = 0; i < jumlahPuncak; i++) {
                    int pk = puncakBin[i];
                    int batasKanan = bins;
                    if (i + 1 < jumlahPuncak) {
                        int pk2 = puncakBin[i + 1];
                        int lembah = pk;
                        for (int b = pk; b <= pk2; b++)
                            if (mid[b] < mid[lembah]) lembah = b;
                        batasKanan = lembah;
                    }
                    for (int ch = 0; ch < 2; ch++) {
                        double dasar = faseSintesis[ch][pk] - bFase.fase[ch][pk];
                        for (int b = batasKiri; b < batasKanan; b++)
                            faseSintesis[ch][b] = dasar + bFase.fase[ch][b];
                    }
                    batasKiri = batasKanan;
                }
            }

            // Spektrum sintesis dikemas L + iR, satu IFFT untuk stereo.
            for (int b = 0; b < bins; b++) {
                double lRe = magI[0][b] * cosCepat(faseSintesis[0][b]);
                double lIm = magI[0][b] * sinCepat(faseSintesis[0][b]);
                double rRe = magI[1][b] * cosCepat(faseSintesis[1][b]);
                double rIm = magI[1][b] * sinCepat(faseSintesis[1][b]);
                re[b] = lRe - rIm;
                im[b] = lIm + rRe;
                if (b > 0 && b < bins - 1) {
                    re[n - b] = lRe + rIm;
                    im[n - b] = rRe - lIm;
                }
            }
            fft(re, im, true);
            int mulai = m * hop;
            for (int i = 0; i < n; i++) {
                out[(mulai + i) * 2] += (float) (re[i] * win[i]);
                out[(mulai + i) * 2 + 1] += (float) (im[i] * win[i]);
                bobot[mulai + i] += (float) (win[i] * win[i]);
            }
        }
        for (int i = 0; i < panjangKeluar; i++)
            if (bobot[i] > 1e-8) {
                out[i * 2] /= bobot[i];
                out[i * 2 + 1] /= bobot[i];
            }
        // Penjajaran pusat jendela: bingkai sintesis m berpusat di
        // m*hop + n/2, padahal pusat analisisnya ter-regang R kali;
        // potong mulai n(R+1)/2 supaya serangan tepat pada waktunya
        // (tanpa ini tempo 0,5x bocor ~46 ms sebelum serangan).
        int mulaiPotong = (int) Math.round(n * (R + 1) / 2);
        int panjang = (int) Math.round(frames * R);
        float[] hasil = new float[panjang * 2];
        int salin = Math.min(panjang, panjangKeluar - mulaiPotong);
        if (salin > 0)
            System.arraycopy(out, mulaiPotong * 2, hasil, 0, salin * 2);
        // Fade tepi satu hop (raised cosine): bingkai analisis di tepi
        // terpotong lapis nol sehingga rekonstruksi di ujung melesat
        // di atas puncak asli (terukur sinus 440 Hz nada +2: 0,572
        // dari 0,5 di 65 sampel terakhir, 0,513 di awal) dan
        // penyamaan level lalu menurunkan SELURUH sinyal (RMS tinggal
        // 0,87x). Fade anti-klik ini menahan lesatan tepi itu;
        // sesudahnya puncak sisa 0,513 dan RMS terjaga 0,97x, isi
        // tengah tidak tersentuh.
        int fade = Math.min(hop, panjang / 4);
        for (int i = 0; i < fade; i++) {
            double g = 0.5 - 0.5 * Math.cos(Math.PI * i / fade);
            hasil[i * 2] *= g;
            hasil[i * 2 + 1] *= g;
            int j = panjang - 1 - i;
            hasil[j * 2] *= g;
            hasil[j * 2 + 1] *= g;
        }
        return hasil;
    }
}
