package com.pla.manajermandiri.mesin;

/** Tahap nada/tempo REAL TIME dua pita: masukan dipisah silang
 * Linkwitz-Riley 8 orde 250 Hz, dua phase vocoder streaming
 * (rendah 4096/512, utama 2048/256 + formant pada 44,1 kHz)
 * dijumlah lagi — persis susunan ekspor, jadi pratinjau dan
 * hasil simpan satu karakter: hanya nada/kecepatan berubah,
 * kualitas dan level seperti asli. Keluaran tiap pita
 * diantrekan dan diambil sejumlah yang tersedia di kedua pita,
 * jadi keduanya selalu sejajar sampel demi sampel walau
 * latensinya berbeda.
 * Level disamakan adaptif: RMS masukan dan keluaran dilacak
 * rata-rata bergerak, gain bersama kedua kanal digeser halus
 * menuju RMS keluar = RMS masuk (suara tidak boleh rendah,
 * tidak pula naik; posisi stereo tidak bergeser), puncak
 * dijaga jenuh halus di langit puncak masukan. Tanpa EQ
 * kompensasi tetap: kehilangan energi desis dipulihkan per
 * bin oleh kompensasi koherensi, EQ tetap dulu menonjolkan
 * pita artefak dan membuat pratinjau beda karakter dari
 * ekspor. */
final class MesinAliranNadaMulti {
    private static final int ANTRE = 1 << 15;
    private final MesinNadaTempoPita.Pisah2 pisah;
    private final MesinAliranNada[] pita = new MesinAliranNada[2];
    private final float[][] antre = new float[2][ANTRE * 2];
    private final int[] antreBaca = new int[2], antreTulis = new int[2];
    private final float[] tmpPisah = new float[4];
    private final float[] tmpPita = new float[4096 * 2];
    // Gain awal 1,08: level mentah vocoder dua pita +
    // kompensasi koherensi terukur ~0,93x asli; adaptasi
    // menggesernya halus ke RMS keluar = RMS masuk (terukur
    // pratinjau lagu nada +2/tempo 80/gabungan RMS
    // 0,993-0,996x asli, puncak tidak melebihi asli).
    private double dayaMasuk = 0, dayaKeluar = 0, gain = 1.08;
    // Daya masukan ditunda 512 frame (geseran grup silang pita
    // + olesan vocoder) supaya perbandingan RMS masuk/keluar
    // sejajar isinya; tunda 8192 lama membuat gain mengejar
    // dinamika lampau: segmen pertama melonjak 1,08x lalu
    // anjlok 0,94x (berdenyut hilang-timbul).
    private final double[] cincinDaya = new double[65536];
    private int dayaTulis = 0;
    private double dayaBacaPos = 0;
    private double puncakMasuk = 0;
    private boolean adaDaya = false;

    MesinAliranNadaMulti(int fs) {
        pisah = new MesinNadaTempoPita.Pisah2(fs);
        int[][] jendela = MesinSilangPita.jendelaPita(fs);
        for (int b = 0; b < 2; b++)
            pita[b] = new MesinAliranNada(fs, jendela[b][0],
                    jendela[b][1], b == 1);
    }

    void mulaiDari(long frameSumber) {
        pisah.reset();
        for (int b = 0; b < 2; b++) {
            pita[b].mulaiDari(frameSumber);
            antreBaca[b] = antreTulis[b] = 0;
        }
        dayaMasuk = dayaKeluar = 0; gain = 1.08;
        puncakMasuk = 0; adaDaya = false;
        java.util.Arrays.fill(cincinDaya, 0);
        dayaTulis = 0; dayaBacaPos = 0;
    }

    long posisiBaca() { return pita[1].posisiBaca(); }
    long posisiTulis() { return pita[1].posisiTulis(); }

    void tulis(float[] buf, int frame) {
        // Pisah per potong <=4096 frame, lacak daya/puncak asli.
        for (int awal = 0; awal < frame; awal += 4096) {
            int n = Math.min(4096, frame - awal);
            float[][] potong = new float[2][n * 2];
            for (int i = 0; i < n; i++) {
                double l = buf[(awal + i) * 2], r = buf[(awal + i) * 2 + 1];
                cincinDaya[dayaTulis] = l * l + r * r;
                dayaTulis = (dayaTulis + 1) % cincinDaya.length;
                puncakMasuk = Math.max(puncakMasuk,
                        Math.max(Math.abs(l), Math.abs(r)));
                pisah.proses(l, r, tmpPisah);
                potong[0][i * 2] = tmpPisah[0];
                potong[0][i * 2 + 1] = tmpPisah[1];
                potong[1][i * 2] = tmpPisah[2];
                potong[1][i * 2 + 1] = tmpPisah[3];
            }
            adaDaya = true;
            for (int b = 0; b < 2; b++) pita[b].tulis(potong[b], n);
        }
    }

    void habis() { for (MesinAliranNada p : pita) p.habis(); }

    boolean tuntas() {
        for (int b = 0; b < 2; b++)
            if (!pita[b].tuntas() || antreTulis[b] != antreBaca[b])
                return false;
        return true;
    }

    private int tersedia(int b) {
        return (antreTulis[b] - antreBaca[b] + ANTRE) % ANTRE;
    }

    int ambil(float[] keluar, int frameMaks, double faktorNada,
              double tempoF) {
        // Tarik keluaran tiap pita ke antreannya.
        for (int b = 0; b < 2; b++) {
            while (tersedia(b) < ANTRE - 4096) {
                int dapat = pita[b].ambil(tmpPita, 4096,
                        faktorNada, tempoF);
                if (dapat <= 0) break;
                for (int i = 0; i < dapat; i++) {
                    int idx = antreTulis[b] * 2;
                    antre[b][idx] = tmpPita[i * 2];
                    antre[b][idx + 1] = tmpPita[i * 2 + 1];
                    antreTulis[b] = (antreTulis[b] + 1) % ANTRE;
                }
                if (dapat < 4096) break;
            }
        }
        int n = frameMaks;
        for (int b = 0; b < 2; b++) n = Math.min(n, tersedia(b));
        double lutut = 0.9 * puncakMasuk, lebar = 0.1 * puncakMasuk;
        for (int i = 0; i < n; i++) {
            double l = 0, r = 0;
            for (int b = 0; b < 2; b++) {
                int idx = antreBaca[b] * 2;
                l += antre[b][idx]; r += antre[b][idx + 1];
                antreBaca[b] = (antreBaca[b] + 1) % ANTRE;
            }
            dayaKeluar += (l * l + r * r - dayaKeluar) / 8192.0;
            long idxDaya = (long) Math.floor(dayaBacaPos) - 512;
            double dayaTunda = idxDaya < 0 ? 0
                    : cincinDaya[(int) (idxDaya % cincinDaya.length)];
            dayaBacaPos += Math.max(0.1, Math.min(4.0, tempoF));
            dayaMasuk += (dayaTunda - dayaMasuk) / 8192.0;
            // Gain menuju RMS keluar = RMS masuk, digeser halus
            // (konstanta ~0,75 detik) supaya tidak berdenyut.
            if (adaDaya && dayaKeluar > 1e-12 && dayaMasuk > 1e-12) {
                double target = Math.sqrt(dayaMasuk / dayaKeluar);
                target = Math.max(0.6, Math.min(1.8, target));
                gain += (target - gain) / 32768.0;
            }
            l *= gain; r *= gain;
            if (puncakMasuk > 0) {
                double al = Math.abs(l), ar = Math.abs(r);
                if (al > lutut) l = Math.signum(l) * (lutut
                        + lebar * Math.tanh((al - lutut) / lebar));
                if (ar > lutut) r = Math.signum(r) * (lutut
                        + lebar * Math.tanh((ar - lutut) / lebar));
            }
            keluar[i * 2] = (float) l;
            keluar[i * 2 + 1] = (float) r;
        }
        return n;
    }
}
