package com.pla.manajermandiri.mesin;

/** Bagian vocoder MesinNadaTempo: regang waktu phase vocoder
 * STFT dua pita untuk ekspor luring. Sintesis bingkai, detektor
 * transient/koherensi dan pemisah pita bersama pratinjau di
 * MesinNadaTempoPita supaya hasil simpan sekarakter pratinjau.
 * Kelas induk MesinNadaTempo, bukan kelas tersendiri. */
abstract class MesinNadaTempoVocoder extends MesinNadaTempoFormant {
    /** Regang waktu dua pita: rendah <250 Hz jendela 4096/512,
     * utama >250 Hz jendela 2048/256 + formant (pada 44,1 kHz),
     * silang Linkwitz-Riley 8 orde. Susunan lama tiga pita +
     * koreksi amplop sesudahnya diganti: koreksi itu melawan
     * warp formant (mengembalikan amplop regang ke amplop
     * masuk, formant batal sebagian) dan mengoles transient
     * lewat jendela 2048 kedua; kehilangan energi desis yang
     * dulu ditambalnya kini dipulihkan per bin oleh kompensasi
     * koherensi di detektor. A/B ground truth di
     * MesinNadaTempoPita. */
    static float[] regangFase(float[] in, int fs, double R,
                              double faktorFormant) {
        if (in.length == 0) return new float[0];
        R = MesinKolomSaklar.jepitAman(R, 0.05, 20.0, 1.0);
        faktorFormant = MesinKolomSaklar.jepitAman(faktorFormant, 0.25, 4.0, 1.0);
        if (R == 1.0 && faktorFormant == 1.0) return in.clone();
        float[][] pita = MesinNadaTempoPita.pisahLuring(in, fs);
        int[][] jendela = MesinSilangPita.jendelaPita(fs);
        float[] hasil = null;
        for (int b = 0; b < 2; b++) {
            float[] regang = regangFasePita(pita[b], fs, R,
                    b == 1 ? faktorFormant : 1.0,
                    jendela[b][0], jendela[b][1]);
            if (hasil == null) hasil = regang;
            else {
                int n = Math.min(hasil.length, regang.length);
                for (int i = 0; i < n; i++) hasil[i] += regang[i];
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
        MesinNadaTempoPita.Detektor detektor =
                new MesinNadaTempoPita.Detektor(bins);
        double[] re = new double[n], im = new double[n];
        MesinNadaTempoPita.Keadaan st =
                new MesinNadaTempoPita.Keadaan(bins);
        double[] harap = new double[bins]; // lompatan fase yang diharapkan
        for (int b = 0; b < bins; b++) harap[b] = 2 * Math.PI * hop * b / n;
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
                double[] magMid = detektor.buffer();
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
                detektor.periksa(bing, bins, fs, kk, harap);
                cincin[kk % cincin.length] = bing;
            }
            BingkaiAnalisis bA = cincin[k % cincin.length];
            BingkaiAnalisis bB = cincin[(k + 1) % cincin.length];

            boolean lewatiTransient = false;
            // pLalu mulai -1e9: batas bawah wajib 0, tanpa itu
            // bingkai pertama memutar lingkaran semiliar kali
            // (ekspor nada lagu 4 detik 29 detik, sesudahnya
            // di bawah 1 detik di CPU yang sama).
            for (int t = Math.max(0, (int) Math.floor(pLalu) + 1);
                    t <= (int) Math.floor(p); t++)
                if (t < jumlahBingkai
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
                // meniadakan di OLA, hilang-timbul tiap serangan.
                // Fase analisis diputar maju sebesar lompatan yang
                // diharapkan x jarak bingkai (m-dekat), dengan
                // frekuensi SEJATI tiap bin (harap + deviasi
                // terukur): serangan tetap tajam, bunyi tunak tetap
                // nyambung, hubungan fase antar harmonik tidak
                // berputar sendiri-sendiri menjadi gua.
                BingkaiAnalisis bSesudah = dekat + 1 < jumlahBingkai
                        ? cincin[(dekat + 1) % cincin.length] : null;
                for (int ch = 0; ch < 2; ch++)
                    for (int b = 0; b < bins; b++) {
                        double d = bSesudah == null ? 0 : bungkusFase(
                                bSesudah.fase[ch][b] - bDekat.fase[ch][b]
                                        - harap[b]);
                        st.faseSintesis[ch][b] = bDekat.fase[ch][b]
                                + (harap[b] + d) * (m - dekat);
                    }
                for (int b = 0; b < bins; b++) {
                    double d = bSesudah == null ? 0 : bungkusFase(
                            faseTengah(bSesudah, b) - faseTengah(bDekat, b)
                                    - harap[b]);
                    st.faseMidSintesis[b] = faseTengah(bDekat, b)
                            + (harap[b] + d) * (m - dekat);
                }
                if (dekat == k) fracMag = 0;
                else if (dekat == k + 1) fracMag = 1;
                st.gainSiap = false;
            }
            pLalu = p;
            if (m == 0) {
                for (int ch = 0; ch < 2; ch++)
                    System.arraycopy(bA.fase[ch], 0,
                            st.faseSintesis[ch], 0, bins);
                for (int b = 0; b < bins; b++)
                    st.faseMidSintesis[b] = faseTengah(bA, b);
                st.gainSiap = false;
            }
            // Acuan batas pre-transient: transient terdekat di depan.
            BingkaiAnalisis refCap = null;
            for (int t = k + 1; t <= k + 3 && t < jumlahBingkai; t++) {
                BingkaiAnalisis bT = cincin[t % cincin.length];
                if (bT != null && bT.transien && p < t) {
                    if (t >= 3) refCap = cincin[(t - 3) % cincin.length];
                    break;
                }
            }
            BingkaiAnalisis bC = k + 2 < jumlahBingkai
                    ? cincin[(k + 2) % cincin.length] : bB;
            MesinNadaTempoPita.bingkai(st, bA, bB, bC, frac, fracMag,
                    !reset, refCap, faktorFormant, fs, n, hop, harap,
                    re, im);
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
        // di atas puncak asli dan penyamaan level lalu menurunkan
        // SELURUH sinyal. Fade anti-klik ini menahan lesatan tepi
        // itu; isi tengah tidak tersentuh.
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
