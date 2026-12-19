package com.pla.manajermandiri.mesin;

/** Tahap nada/tempo REAL TIME: phase vocoder streaming yang SAMA
 * dengan ekspor (MesinNadaTempo): jendela Hann 2048, hop 256 (n/8;
 * relock fase puncak menjaga koherensi harmonik seperti asli,
 * vokal satu jernih tidak bergema gua),
 * identity phase locking, transient crisp, formant dipertahankan,
 * lalu resample sinc. Pratinjau dan hasil simpan satu karakter:
 * hanya nada/kecepatan berubah, envelope/RMS/spektrum/stereo
 * asli dipertahankan. Mengganti WSOLA granular lama yang
 * butirnya saling meniadakan (RMS turun 0,90-0,97, HF kusam
 * 0,85-0,90, bass melemah, envelope berdenyut hilang-timbul).
 * Faktor dibaca ulang tiap bingkai sintesis (~12 ms) dan tiap
 * sampel resample, jadi mengubah kolom saat berbunyi langsung
 * terdengar tanpa mengulang lagu. Latensi masukan ~5.120 frame
 * (3 hop lihat-depan transient + setengah jendela). */
final class MesinAliranNada extends MesinNadaTempoVocoder {
    private static final int N = 2048, HOP = 256, BINS = N / 2 + 1;
    private static final int CINCIN = 1 << 16;   // frame masukan
    private static final int OLA = 1 << 15;      // frame regang
    private static final int FASE_SINC = 128;

    private final float[] cincin = new float[CINCIN * 2];
    private final float[] ola = new float[OLA * 2];
    private final float[] olaBobot = new float[OLA];
    private final double[] win = new double[N];
    private final BingkaiAnalisis[] cincinBing = new BingkaiAnalisis[16];
    private final double[][] faseSintesis = new double[2][BINS];
    private final double[] faseMidSintesis = new double[BINS];
    private final double[][] magI = new double[2][BINS];
    private final double[] mid = new double[BINS];
    private final double[] harap = new double[BINS];
    private final int[] puncakBin = new int[BINS];
    private final double[] re = new double[N], im = new double[N];
    private final PenyanggaFormant bufFormant = new PenyanggaFormant();
    private double[] gainFormant, magMidLalu, magMidBuf = new double[BINS];
    private boolean gainSiap = false;
    private double energiLalu = 0, energiTinggiLalu = 0;
    private int transientTerakhir = -1000000;
    private float[] tabelSinc;
    private int radiusSinc;
    private double nadaTabel = -1;

    private long tulisAbs = 0, mulaiAbs = 0, akhirMasukan = -1;
    private double sumberPos = 0;      // posisi sumber keluaran berikut
    private double posRegang = 0;
    private double pLalu = -1e9;      // posisi baca domain regang
    private long mBerikut = -8;        // bingkai sintesis berikut
    private double pBerikut = Double.NaN; // posisi analisisnya
    private int dimuatSampai = Integer.MIN_VALUE / 2;
    private boolean siram = false, sintesisSelesai = false;
    private double regangAkhir = Double.MAX_VALUE;
    private long bersihSampai = -N;
    private double puncakMasuk = 0; // langit jagaPuncak seperti ekspor

    MesinAliranNada() {
        for (int i = 0; i < N; i++)
            win[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / N);
        for (int b = 0; b < BINS; b++) harap[b] = 2 * Math.PI * HOP * b / N;
        gainFormant = new double[BINS];
        java.util.Arrays.fill(gainFormant, 1.0);
    }

    void mulaiDari(long frameSumber) {
        java.util.Arrays.fill(cincin, 0f);
        java.util.Arrays.fill(ola, 0f);
        java.util.Arrays.fill(olaBobot, 0f);
        tulisAbs = mulaiAbs = frameSumber;
        sumberPos = frameSumber;
        posRegang = 0;
        pLalu = -1e9;
        mBerikut = -8;
        pBerikut = Double.NaN;
        dimuatSampai = Integer.MIN_VALUE / 2;
        siram = false;
        sintesisSelesai = false;
        regangAkhir = Double.MAX_VALUE;
        bersihSampai = -N;
        magMidLalu = null;
        gainSiap = false;
        transientTerakhir = -1000000;
        puncakMasuk = 0;
    }

    long posisiBaca() { return Math.round(sumberPos); }
    long posisiTulis() { return tulisAbs; }

    void tulis(float[] buf, int frame) {
        for (int i = 0; i < frame; i++) {
            int idx = (int) (tulisAbs % CINCIN) * 2;
            cincin[idx] = buf[i * 2];
            cincin[idx + 1] = buf[i * 2 + 1];
            puncakMasuk = Math.max(puncakMasuk,
                    Math.max(Math.abs(buf[i * 2]), Math.abs(buf[i * 2 + 1])));
            tulisAbs++;
        }
    }

    void habis() {
        if (!siram) { siram = true; akhirMasukan = tulisAbs; }
    }

    boolean tuntas() {
        return siram && sintesisSelesai && posRegang >= regangAkhir;
    }

    private static int indeksOla(long x) {
        return (int) ((x % OLA + OLA) % OLA);
    }

    /** Muat bingkai analisis kk (pusat mulaiAbs+kk*HOP) + detektor
     * transient majemuk yang sama dengan ekspor. */
    private void muatBingkai(int kk) {
        BingkaiAnalisis bing = cincinBing[((kk % 16) + 16) % 16];
        if (bing == null) bing = new BingkaiAnalisis(BINS);
        bing.transien = false;
        long mulai = mulaiAbs + (long) kk * HOP - N / 2;
        for (int i = 0; i < N; i++) {
            long s = mulai + i;
            double l = 0, r = 0;
            if (s >= mulaiAbs && s < tulisAbs && s >= tulisAbs - CINCIN + 2) {
                int idx = (int) (s % CINCIN) * 2;
                l = cincin[idx] * win[i];
                r = cincin[idx + 1] * win[i];
            }
            re[i] = l; im[i] = r;
        }
        fft(re, im, false);
        double[] magMid = magMidBuf;
        for (int b = 0; b < BINS; b++) {
            int cermin = (N - b) % N;
            double zcRe = re[cermin], zcIm = -im[cermin];
            double lRe = (re[b] + zcRe) / 2, lIm = (im[b] + zcIm) / 2;
            double dRe = re[b] - zcRe, dIm = im[b] - zcIm;
            double rRe = dIm / 2, rIm = -dRe / 2;
            bing.mag[0][b] = Math.hypot(lRe, lIm);
            bing.fase[0][b] = Math.atan2(lIm, lRe);
            bing.mag[1][b] = Math.hypot(rRe, rIm);
            bing.fase[1][b] = Math.atan2(rIm, rRe);
            bing.midRe[b] = lRe + rRe;
            bing.midIm[b] = lIm + rIm;
            bing.faseMid[b] = (bing.midRe[b] == 0 && bing.midIm[b] == 0)
                    ? bing.fase[0][b]
                    : Math.atan2(bing.midIm[b], bing.midRe[b]);
            magMid[b] = (bing.mag[0][b] + bing.mag[1][b]) / 2;
        }
        int binTinggi = (int) (3000.0 * BINS / 22050.0);
        double energi = 0, energiT = 0;
        for (int b = 0; b < BINS; b++) {
            energi += magMid[b] * magMid[b];
            if (b >= binTinggi) energiT += magMid[b] * magMid[b];
        }
        if (magMidLalu != null) {
            double fluks = 0, jumlah = 0, fluksT = 0, jumlahT = 0;
            for (int b = 0; b < BINS; b++) {
                double naik = Math.max(0, magMid[b] - magMidLalu[b]);
                fluks += naik; jumlah += magMid[b];
                if (b >= binTinggi) { fluksT += naik; jumlahT += magMid[b]; }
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
        }
        energiLalu = energi; energiTinggiLalu = energiT;
        double[] tukar = magMidLalu;
        magMidLalu = magMid;
        magMidBuf = tukar != null ? tukar : new double[BINS];
        cincinBing[((kk % 16) + 16) % 16] = bing;
    }

    private BingkaiAnalisis bingkai(int kk) {
        return cincinBing[((kk % 16) + 16) % 16];
    }

    /** Jadwalkan bingkai sintesis sebanyak masukan memungkinkan. */
    private void jadwalkan(double nada, double tempo) {
        double R = MesinKolomSaklar.jepitAman(nada / tempo, 0.05, 20.0, 1.0);
        if (Double.isNaN(pBerikut)) pBerikut = -8.0 / R;
        if (siram && regangAkhir == Double.MAX_VALUE)
            regangAkhir = posRegang
                    + Math.max(0, akhirMasukan - sumberPos) * R;
        while (!sintesisSelesai) {
            double p = pBerikut;
            int k = (int) Math.floor(p);
            if (siram && p * HOP > (akhirMasukan - mulaiAbs) + N / 2
                    && mBerikut * HOP > regangAkhir + N / 2) {
                sintesisSelesai = true;
                break;
            }
            if (!siram && mulaiAbs + (long) (k + 3) * HOP + N / 2 > tulisAbs)
                return;
            if (mBerikut * HOP - posRegang > OLA / 2) return;
            if (dimuatSampai == Integer.MIN_VALUE / 2) dimuatSampai = k - 1;
            while (dimuatSampai < k + 3) muatBingkai(++dimuatSampai);
            BingkaiAnalisis bA = bingkai(k), bB = bingkai(k + 1);
            double frac = p - k, fracMag = frac;
            if (bB.transien && frac > 0) fracMag = 0;
            boolean pertama = mBerikut == -8;
            // Reset fase terkoreksi di transient, sama persis ekspor.
            boolean lewatiTransient = false;
            for (int t = Math.max(k - 15, (int) Math.floor(pLalu) + 1);
                    t <= (int) Math.floor(p); t++) {
                BingkaiAnalisis bT = bingkai(t);
                if (bT != null && bT.transien) lewatiTransient = true;
            }
            if (!pertama && lewatiTransient) {
                int dekat = (int) Math.round(p);
                BingkaiAnalisis bDekat = bingkai(dekat);
                if (bDekat != null) {
                    BingkaiAnalisis bSesudah = bingkai(dekat + 1);
                    for (int ch = 0; ch < 2; ch++)
                        for (int b = 0; b < BINS; b++) {
                            double d = bSesudah == null ? 0 : bungkusFase(
                                    bSesudah.fase[ch][b]
                                            - bDekat.fase[ch][b] - harap[b]);
                            faseSintesis[ch][b] = bDekat.fase[ch][b]
                                    + (harap[b] + d) * (mBerikut - dekat);
                        }
                    for (int b = 0; b < BINS; b++) {
                        double d = bSesudah == null ? 0 : bungkusFase(
                                faseTengah(bSesudah, b)
                                        - faseTengah(bDekat, b) - harap[b]);
                        faseMidSintesis[b] = faseTengah(bDekat, b)
                                + (harap[b] + d) * (mBerikut - dekat);
                    }
                    if (dekat == k) fracMag = 0;
                    else if (dekat == k + 1) fracMag = 1;
                    gainSiap = false;
                }
            }
            pLalu = p;
            if (pertama) {
                for (int ch = 0; ch < 2; ch++)
                    System.arraycopy(bA.fase[ch], 0, faseSintesis[ch], 0, BINS);
                for (int b = 0; b < BINS; b++)
                    faseMidSintesis[b] = faseTengah(bA, b);
            }
            for (int ch = 0; ch < 2; ch++)
                for (int b = 0; b < BINS; b++)
                    magI[ch][b] = bA.mag[ch][b] * (1 - fracMag)
                            + bB.mag[ch][b] * fracMag;
            for (int t = k + 1; t <= k + 3; t++) {
                BingkaiAnalisis bT = bingkai(t);
                if (bT != null && bT.transien && p < t) {
                    BingkaiAnalisis ref = bingkai(t - 3);
                    if (ref != null)
                        for (int ch = 0; ch < 2; ch++)
                            for (int b = 0; b < BINS; b++)
                                magI[ch][b] = Math.min(magI[ch][b],
                                        ref.mag[ch][b] * 1.5 + 1e-9);
                    break;
                }
            }
            for (int b = 0; b < BINS; b++)
                mid[b] = (magI[0][b] + magI[1][b]) / 2;
            double[] energiKanal = new double[2];
            for (int ch = 0; ch < 2; ch++)
                for (int b = 0; b < BINS; b++)
                    energiKanal[ch] += magI[ch][b] * magI[ch][b];
            if (nada != 1.0) {
                double[] gainBaru = gainAmplopFormant(mid, 44100, N, nada, bufFormant);
                if (!gainSiap) { System.arraycopy(gainBaru, 0, gainFormant, 0, BINS); gainSiap = true; }
                else for (int b = 0; b < BINS; b++)
                    gainFormant[b] += (1 - Math.exp(-HOP / 3072.0))
                            * (gainBaru[b] - gainFormant[b]);
                for (int ch = 0; ch < 2; ch++)
                    for (int b = 0; b < BINS; b++)
                        magI[ch][b] *= gainFormant[b];
                // Pulihkan energi tiap kanal: rasio L/R dan posisi
                // stereo tidak bergeser oleh gain formant; level
                // total formant dipertahankan lewat faktor bersama.
                double faktorLevelFormant = 1.0;
                {
                    double totalAsli = energiKanal[0] + energiKanal[1];
                    double totalBaru = 0;
                    for (int ch = 0; ch < 2; ch++)
                        for (int b = 0; b < BINS; b++)
                            totalBaru += magI[ch][b] * magI[ch][b];
                    if (totalAsli > 1e-18 && totalBaru > 1e-18)
                        faktorLevelFormant = Math.sqrt(
                                totalBaru / totalAsli);
                }
                for (int ch = 0; ch < 2; ch++) {
                    double energiBaru = 0;
                    for (int b = 0; b < BINS; b++)
                        energiBaru += magI[ch][b] * magI[ch][b];
                    if (energiBaru > 1e-18 && energiKanal[ch] > 0) {
                        double skala = Math.sqrt(
                                energiKanal[ch] / energiBaru)
                                * faktorLevelFormant;
                        for (int b = 0; b < BINS; b++)
                            magI[ch][b] *= skala;
                    }
                }
                for (int b = 0; b < BINS; b++)
                    mid[b] = (magI[0][b] + magI[1][b]) / 2;
            }
            // Kompensasi level bersama (sama persis ekspor):
            // fase terkopel stereo menurunkan RMS OLA ~4 persen.
            if (R != 1.0) {
                double kompensasi = 1.10 * (R < 1 ? Math.pow(R, -0.15)
                        : nada != 1.0 ? Math.pow(R, 0.25) : Math.pow(R, 0.12));
                for (int ch = 0; ch < 2; ch++)
                    for (int b = 0; b < BINS; b++) magI[ch][b] *= kompensasi;
                for (int b = 0; b < BINS; b++) mid[b] *= kompensasi;
            }
            double maksMid = 0;
            for (int b = 0; b < BINS; b++) maksMid = Math.max(maksMid, mid[b]);
            int jumlahPuncak = 0;
            if (maksMid > 1e-12)
                for (int b = 1; b < BINS - 1; b++)
                    if (mid[b] >= mid[b - 1] && mid[b] >= mid[b + 1]
                            && mid[b] > maksMid * 3e-5)
                        puncakBin[jumlahPuncak++] = b;
            if (!pertama) {
                // Satu putaran fase bersama kedua kanal (dari fase
                // tengah) + beda fase asli tiap kanal: posisi
                // stereo tetap, tidak terbolak-balik sekilas.
                // Deviasi fase diinterpolasi antar pasangan bingkai
                // dan fase puncak ditarik (0,45) ke fase
                // analisis aslinya yang diputar sejauh jarak waktu
                // sintesis-analisis, sama persis ekspor: hubungan
                // fase antar harmonik tetap seperti suara asli,
                // vokal satu jernih tidak bergema gua/berganda.
                BingkaiAnalisis bFaseAwal = fracMag < 0.5 ? bA : bB;
                BingkaiAnalisis bC = bingkai(k + 2);
                for (int i = 0; i < jumlahPuncak; i++) {
                    int pk = puncakBin[i];
                    double faseA = faseTengah(bA, pk);
                    double d = bungkusFase(faseTengah(bB, pk) - faseA
                            - harap[pk]);
                    double d2 = bC == null ? d : bungkusFase(
                            faseTengah(bC, pk) - faseTengah(bB, pk)
                                    - harap[pk]);
                    double dev = d * (1 - frac) + d2 * frac;
                    faseMidSintesis[pk] += harap[pk] + dev;
                    // Target frekuensi sejati (harap+d) untuk jarak
                    // sintesis-analisis, sama persis ekspor: rumus
                    // lama harap saja menumpuk galat fase = gua.
                    double target = faseA + (harap[pk] + d)
                            * (frac + (mBerikut - p));
                    faseMidSintesis[pk] += 0.45 * bungkusFase(
                            target - faseMidSintesis[pk]);
                    double tengahFase = faseTengah(bFaseAwal, pk);
                    for (int ch = 0; ch < 2; ch++)
                        faseSintesis[ch][pk] = faseMidSintesis[pk]
                                + bungkusFase(bFaseAwal.fase[ch][pk]
                                        - tengahFase);
                }
            }
            if (jumlahPuncak > 0) {
                BingkaiAnalisis bFase = fracMag < 0.5 ? bA : bB;
                int batasKiri = 0;
                for (int i = 0; i < jumlahPuncak; i++) {
                    int pk = puncakBin[i];
                    int batasKanan = BINS;
                    if (i + 1 < jumlahPuncak) {
                        int pk2 = puncakBin[i + 1], lembah = pk;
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
            for (int b = 0; b < BINS; b++) {
                double lRe = magI[0][b] * Math.cos(faseSintesis[0][b]);
                double lIm = magI[0][b] * Math.sin(faseSintesis[0][b]);
                double rRe = magI[1][b] * Math.cos(faseSintesis[1][b]);
                double rIm = magI[1][b] * Math.sin(faseSintesis[1][b]);
                re[b] = lRe - rIm;
                im[b] = lIm + rRe;
                if (b > 0 && b < BINS - 1) {
                    re[N - b] = lRe + rIm;
                    im[N - b] = rRe - lIm;
                }
            }
            fft(re, im, true);
            long mulai = mBerikut * HOP - N / 2;
            for (int i = 0; i < N; i++) {
                int idx = indeksOla(mulai + i);
                ola[idx * 2] += (float) (re[i] * win[i]);
                ola[idx * 2 + 1] += (float) (im[i] * win[i]);
                olaBobot[idx] += (float) (win[i] * win[i]);
            }
            mBerikut++;
            pBerikut = p + 1.0 / R;
        }
    }

    /** Sampel domain regang ter-normalisasi bobot OLA. */
    private double sampelRegang(long x, int kanal) {
        int idx = indeksOla(x);
        float bobot = olaBobot[idx];
        return bobot > 1e-8f ? ola[idx * 2 + kanal] / bobot : 0;
    }

    private void siapkanSinc(double nada) {
        if (tabelSinc != null && Math.abs(nada - nadaTabel) <= 0.002) return;
        nadaTabel = nada;
        double potong = Math.min(1.0, 1.0 / nada) * 0.95;
        radiusSinc = (int) Math.ceil(32 / potong);
        int lebar = 2 * radiusSinc + 1;
        tabelSinc = new float[FASE_SINC * lebar];
        double i0 = MesinResample.besselI0(8.0);
        for (int q = 0; q < FASE_SINC; q++) {
            double frac = (double) q / FASE_SINC, jumlah = 0;
            for (int t = -radiusSinc; t <= radiusSinc; t++) {
                double d = frac - t, u = d / radiusSinc;
                double w = Math.abs(u) >= 1 ? 0
                        : MesinResample.besselI0(8.0 * Math.sqrt(1 - u * u)) / i0;
                double x = potong * d;
                double sc = Math.abs(x) < 1e-9 ? 1
                        : Math.sin(Math.PI * x) / (Math.PI * x);
                float v = (float) (potong * sc * w);
                tabelSinc[q * lebar + t + radiusSinc] = v;
                jumlah += v;
            }
            if (jumlah != 0)
                for (int t = 0; t < lebar; t++)
                    tabelSinc[q * lebar + t] /= jumlah;
        }
    }

    private double jaga(double x) {
        if (puncakMasuk <= 0) return x;
        double lutut = 0.9 * puncakMasuk, lebar = 0.1 * puncakMasuk;
        double ax = Math.abs(x);
        return ax > lutut ? Math.signum(x)
                * (lutut + lebar * Math.tanh((ax - lutut) / lebar)) : x;
    }

    int ambil(float[] keluar, int frameMaks, double faktorNada, double tempoF) {
        double nada = MesinKolomSaklar.jepitAman(faktorNada, 0.25, 4.0, 1.0);
        double tempo = MesinKolomSaklar.jepitAman(tempoF, 0.1, 4.0, 1.0);
        siapkanSinc(nada);
        jadwalkan(nada, tempo);
        int lebar = 2 * radiusSinc + 1;
        int n = 0;
        while (n < frameMaks) {
            if (siram && posRegang >= regangAkhir) break;
            if (!sintesisSelesai
                    && mBerikut * HOP <= posRegang + radiusSinc + N / 2) break;
            long utuh = (long) Math.floor(posRegang);
            int q = Math.min(FASE_SINC - 1,
                    (int) ((posRegang - utuh) * FASE_SINC));
            double jumlahL = 0, jumlahR = 0;
            for (int t = -radiusSinc; t <= radiusSinc; t++) {
                double bobotK = tabelSinc[q * lebar + t + radiusSinc];
                jumlahL += bobotK * sampelRegang(utuh + t, 0);
                jumlahR += bobotK * sampelRegang(utuh + t, 1);
            }
            // Jaga puncak sama dengan ekspor: jenuh halus di atas
            // 0,9x puncak masukan, tanpa menurunkan seluruh sinyal
            // (rekonstruksi PV bisa melesat 1,2-1,4x di tepi/serangan
            // = clipping saat diputar; RMS tetap utuh).
            keluar[n * 2] = (float) jaga(jumlahL);
            keluar[n * 2 + 1] = (float) jaga(jumlahR);
            n++;
            posRegang += nada;
            sumberPos += tempo;
            long bersih = (long) Math.floor(posRegang) - radiusSinc - 2;
            while (bersihSampai < bersih) {
                int idx = indeksOla(++bersihSampai);
                ola[idx * 2] = 0; ola[idx * 2 + 1] = 0; olaBobot[idx] = 0;
            }
        }
        return n;
    }
}
