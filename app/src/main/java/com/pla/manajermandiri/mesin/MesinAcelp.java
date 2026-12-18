package com.pla.manajermandiri.mesin;

/**
 * Pembantu ACELP tulisan sendiri untuk codec bicara
 * (SIPR/ACELP.NET dan kawan-kawan): pembaca bit
 * little-endian, lag pitch pecahan sepertiga, interpolasi
 * sinc eksitasi adaptif, konversi LSP ke LPC, saringan
 * sintesis LP (kutub dan nol), gain tetap terprediksi,
 * kompensasi tilt, AGC adaptif, dan saringan orde-2.
 * Semua buffer memakai offset eksplisit: riwayat sampel
 * berada sebelum offset yang diberikan pemanggil.
 */
final class MesinAcelp {
    private MesinAcelp() {}

    /** Pembaca bit LSB-dulu (bit pertama = bit terendah). */
    static final class BitLe {
        private final byte[] data;
        private int posisi;

        BitLe(byte[] data) { this.data = data; }

        int ambil(int n) {
            int v = 0;
            for (int i = 0; i < n; i++) {
                int bit = 0;
                int bytePos = posisi >> 3;
                if (bytePos < data.length)
                    bit = (data[bytePos] >> (posisi & 7)) & 1;
                v |= bit << i;
                posisi++;
            }
            return v;
        }
    }

    /** Pembaca bit MSB-dulu; lewat akhir dibaca nol. */
    static final class BitMsb {
        private final byte[] data;
        private int posisi;

        BitMsb(byte[] data) { this.data = data; }

        int ambil(int n) {
            int v = 0;
            for (int i = 0; i < n; i++) {
                int bit = 0;
                int bytePos = posisi >> 3;
                if (bytePos < data.length)
                    bit = (data[bytePos] >> (7 - (posisi & 7)))
                            & 1;
                v = (v << 1) | bit;
                posisi++;
            }
            return v;
        }
    }

    static int jepit(int v, int min, int maks) {
        return v < min ? min : Math.min(v, maks);
    }

    /**
     * Lag pitch dari indeks terkode: subframe pertama (atau
     * ketiga pada mode tertentu) mutlak, berikutnya relatif
     * terhadap lag pertama dengan resolusi pecahan sepertiga.
     * Mengembalikan {lag bulat, lag pecahan -1/0/1}.
     */
    static int[] lagPitch(int indeks, int lagSebelumnya,
            int subframe, boolean ketigaPertama, int resolusi) {
        if (subframe == 0 || (subframe == 2 && ketigaPertama)) {
            indeks = indeks < 197 ? indeks + 59
                    : 3 * indeks - 335;
        } else if (resolusi == 4) {
            int min = jepit(lagSebelumnya - 5, 20, 143 - 9);
            if (indeks < 4)
                indeks = 3 * (indeks + min) + 1;
            else if (indeks < 12)
                indeks += 3 * min + 7;
            else
                indeks = 3 * (indeks + min - 6) + 1;
        } else {
            indeks--;
            if (resolusi == 5)
                indeks += 3 * jepit(lagSebelumnya - 10, 20,
                        143 - 19);
            else
                indeks += 3 * jepit(lagSebelumnya - 5, 20,
                        143 - 9);
        }
        int lagBulat = indeks * 10923 >> 15;
        return new int[]{lagBulat, indeks - 3 * lagBulat - 1};
    }

    /**
     * Interpolasi eksitasi adaptif: tiap sampel keluaran
     * adalah jumlah sinc dua sisi dari sampel masukan di
     * sekitar titik lag pecahan. masukan menunjuk sampel
     * pertama sesudah titik interpolasi.
     */
    static void interpolasi(float[] keluar, int keluarOff,
            float[] masukan, int masukanOff, float[] sinc,
            int presisi, int posisiPecahan, int panjangSaringan,
            int jumlah) {
        for (int n = 0; n < jumlah; n++) {
            float v = 0;
            int idx = 0;
            for (int i = 0; i < panjangSaringan; i++) {
                v += masukan[masukanOff + n + i]
                        * sinc[idx + posisiPecahan];
                idx += presisi;
                v += masukan[masukanOff + n - i - 1]
                        * sinc[idx - posisiPecahan];
            }
            keluar[keluarOff + n] = v;
        }
    }

    /** Sinc 61 tap interpolasi pitch pecahan sepertiga. */
    static final float[] SINC61 = {
        0.898529f, 0.865051f, 0.769257f, 0.624054f, 0.448639f,
        0.265289f, 0.0959167f, -0.0412598f, -0.134338f,
        -0.178986f, -0.178528f, -0.142609f, -0.0849304f,
        -0.0205078f, 0.0369568f, 0.0773926f, 0.0955200f,
        0.0912781f, 0.0689392f, 0.0357056f, 0.0f, -0.0305481f,
        -0.0504150f, -0.0570068f, -0.0508423f, -0.0350037f,
        -0.0141602f, 0.00665283f, 0.0230713f, 0.0323486f,
        0.0335388f, 0.0275879f, 0.0167847f, 0.00411987f,
        -0.00747681f, -0.0156860f, -0.0193481f, -0.0183716f,
        -0.0137634f, -0.00704956f, 0.0f, 0.00582886f,
        0.00939941f, 0.0103760f, 0.00903320f, 0.00604248f,
        0.00238037f, -0.00109863f, -0.00366211f, -0.00497437f,
        -0.00503540f, -0.00402832f, -0.00241089f,
        -0.000579834f, 0.00103760f, 0.00222778f, 0.00277710f,
        0.00271606f, 0.00213623f, 0.00115967f, 0.0f,
    };

    /** Urutkan nilai yang nyaris terurut (sisipan). */
    static void urutkan(float[] nilai, int jumlah) {
        for (int i = 0; i < jumlah - 1; i++)
            for (int j = i; j >= 0 && nilai[j] > nilai[j + 1];
                    j--) {
                float t = nilai[j];
                nilai[j] = nilai[j + 1];
                nilai[j + 1] = t;
            }
    }

    /** Tegakkan jarak minimum LSF berurutan dari nol. */
    static void jarakMinimumLsf(float[] lsf, double jarak,
            int jumlah) {
        float sebelum = 0;
        for (int i = 0; i < jumlah; i++)
            sebelum = lsf[i] = (float) Math.max(lsf[i],
                    sebelum + jarak);
    }

    /** Polinom LSP satu paruh (koefisien f[0..setengah]). */
    private static void lspKePolinom(double[] lsp, int lspOff,
            double[] f, int setengah) {
        f[0] = 1.0;
        f[1] = -2 * lsp[lspOff];
        for (int i = 2; i <= setengah; i++) {
            double nilai = -2 * lsp[lspOff + 2 * i - 2];
            f[i] = nilai * f[i - 1] + 2 * f[i - 2];
            for (int j = i - 1; j > 1; j--)
                f[j] += f[j - 1] * nilai + f[j - 2];
            f[1] += nilai;
        }
    }

    /**
     * LSP ke LPC gaya AMR-WB: koefisien terakhir LSP adalah
     * faktor pelebaran khusus, bukan kosinus biasa.
     */
    static void lspKeLpcAmrwb(double[] lsp, float[] lpc,
            int orde) {
        int setengah = orde >> 1;
        double[] pa = new double[setengah + 1];
        lspKePolinom(lsp, 0, pa, setengah);
        // Paruh ganjil dengan orde setengah-1, mulai lsp[1].
        double[] qa = new double[setengah + 1];
        qa[0] = 1.0;
        if (setengah - 1 >= 1) {
            qa[1] = -2 * lsp[1];
            for (int i = 2; i <= setengah - 1; i++) {
                double nilai = -2 * lsp[1 + 2 * i - 2];
                qa[i] = nilai * qa[i - 1] + 2 * qa[i - 2];
                for (int j = i - 1; j > 1; j--)
                    qa[j] += qa[j - 1] * nilai + qa[j - 2];
                qa[1] += nilai;
            }
        }
        double terakhir = lsp[orde - 1];
        for (int i = 1, j = orde - 1; i < setengah; i++, j--) {
            double paf = pa[i] * (1 + terakhir);
            double qaf = (qa[i] - (i >= 2 ? qa[i - 2] : 0))
                    * (1 - terakhir);
            lpc[i - 1] = (float) ((paf + qaf) * 0.5);
            lpc[j - 1] = (float) ((paf - qaf) * 0.5);
        }
        lpc[setengah - 1] = (float) ((1.0 + terakhir)
                * pa[setengah] * 0.5);
        lpc[orde - 1] = (float) terakhir;
    }

    /** LSP ke LPC umum (dua paruh polinom simetris). */
    static void lspKeLpc(double[] lsp, float[] lpc,
            int setengah) {
        double[] pa = new double[setengah + 1];
        double[] qa = new double[setengah + 1];
        lspKePolinom(lsp, 0, pa, setengah);
        lspKePolinom(lsp, 1, qa, setengah);
        for (int i = setengah; i >= 1; i--) {
            double paf = pa[i] + pa[i - 1];
            double qaf = qa[i] - qa[i - 1];
            lpc[i - 1] = (float) (0.5 * (paf + qaf));
            lpc[2 * setengah - i] = (float) (0.5 * (paf - qaf));
        }
    }

    /**
     * Saringan sintesis LP: keluar[n] = masuk[n] dikurangi
     * jumlah koef[i] * keluar[n-i-1]. Riwayat keluar berada
     * sebelum keluarOff; masuk boleh sama dengan keluar
     * (di tempat) asal offsetnya sama.
     */
    static void sintesisLp(float[] keluar, int keluarOff,
            float[] koef, float[] masuk, int masukOff,
            int jumlah, int orde) {
        for (int n = 0; n < jumlah; n++) {
            float v = masuk[masukOff + n];
            for (int i = 1; i <= orde; i++)
                v -= koef[i - 1] * keluar[keluarOff + n - i];
            keluar[keluarOff + n] = v;
        }
    }

    /** Saringan nol LP: keluar[n] = masuk[n] + koef * masuk lalu. */
    static void sintesisNolLp(float[] keluar, int keluarOff,
            float[] koef, float[] masuk, int masukOff,
            int jumlah, int orde) {
        for (int n = 0; n < jumlah; n++) {
            float v = masuk[masukOff + n];
            for (int i = 1; i <= orde; i++)
                v += koef[i - 1] * masuk[masukOff + n - i];
            keluar[keluarOff + n] = v;
        }
    }

    /**
     * Gain tetap terprediksi dari energi: faktor codebook
     * diskalakan prediksi dB riwayat galat dan energi
     * rata-rata vektor tetap; riwayat digeser.
     */
    static float gainTetap(float faktor, float energiRata,
            float[] riwayatGalat, float energiRataDb,
            float[] prediktor) {
        double prediksi = 0;
        for (int i = 0; i < 4; i++)
            prediksi += prediktor[i] * riwayatGalat[i];
        double nilai = faktor * Math.pow(10.0,
                0.05 * (prediksi + energiRataDb))
                / Math.sqrt(energiRata != 0 ? energiRata : 1.0);
        System.arraycopy(riwayatGalat, 1, riwayatGalat, 0, 3);
        riwayatGalat[3] = (float) (20.0 * Math.log10(faktor));
        return (float) nilai;
    }

    /** Kompensasi tilt: sampel[i] -= tilt * sampel[i-1]. */
    static void kompensasiTilt(float[] mem, float tilt,
            float[] sampel, int off, int jumlah) {
        float terakhir = sampel[off + jumlah - 1];
        for (int i = jumlah - 1; i > 0; i--)
            sampel[off + i] -= tilt * sampel[off + i - 1];
        sampel[off] -= tilt * mem[0];
        mem[0] = terakhir;
    }

    /** AGC adaptif menuju energi ucapan acuan. */
    static void agcAdaptif(float[] keluar, int keluarOff,
            float[] masuk, int masukOff, float energiAcuan,
            int jumlah, float alpha, float[] memGain) {
        double energi = 0;
        for (int i = 0; i < jumlah; i++) {
            float v = masuk[masukOff + i];
            energi += (double) v * v;
        }
        float faktor = 1.0f;
        if (energi != 0)
            faktor = (float) Math.sqrt(energiAcuan / energi);
        faktor *= 1.0f - alpha;
        float mem = memGain[0];
        for (int i = 0; i < jumlah; i++) {
            mem = alpha * mem + faktor;
            keluar[keluarOff + i] = masuk[masukOff + i] * mem;
        }
        memGain[0] = mem;
    }

    /** Saringan orde-2 (nol/kutub) dengan memori dua sampel. */
    static void saringanOrde2(float[] keluar, int keluarOff,
            float[] masuk, int masukOff, float[] nol,
            float[] kutub, float gain, float[] mem, int jumlah) {
        for (int i = 0; i < jumlah; i++) {
            float tmp = gain * masuk[masukOff + i]
                    - kutub[0] * mem[0] - kutub[1] * mem[1];
            keluar[keluarOff + i] = tmp + nol[0] * mem[0]
                    + nol[1] * mem[1];
            mem[1] = mem[0];
            mem[0] = tmp;
        }
    }

    /** Pangkat pelebaran pita 0,55^i / 0,7^i / 0,75^i / 0,5^i. */
    static float[] pelebaran(double dasar, int orde) {
        float[] hasil = new float[orde];
        double v = dasar;
        for (int i = 0; i < orde; i++) {
            hasil[i] = (float) v;
            v *= dasar;
        }
        return hasil;
    }
}
