package com.pla.manajermandiri.mesin;

/** Tahap nada/tempo REAL TIME multi-resolusi: masukan dipisah
 * silang pita 250/2500 Hz, tiga phase vocoder streaming
 * (rendah 4096/512, tengah 2048/256 + formant, tinggi
 * 1024/128 pada 44,1 kHz) dijumlah lagi — persis susunan
 * ekspor, jadi pratinjau dan hasil simpan satu karakter:
 * hanya nada/kecepatan berubah, kualitas dan level seperti
 * asli. Keluaran tiap pita diantrekan dan diambil sejumlah
 * yang tersedia di semua pita, jadi ketiganya selalu sejajar
 * sampel demi sampel walau latensinya berbeda.
 * Level disamakan adaptif: RMS masukan dan keluaran dilacak
 * rata-rata bergerak, gain bersama kedua kanal digeser halus
 * menuju RMS keluar = RMS masuk (suara tidak boleh rendah,
 * tidak pula naik; posisi stereo tidak bergeser), puncak
 * dijaga jenuh halus di langit puncak masukan. */
final class MesinAliranNadaMulti {
    private static final int ANTRE = 1 << 15;
    private final MesinSilangPita.Pisah3 pisah;
    // Kompensasi spektral aliran (20 Des 2026): A/B ground truth
    // vocoder kehilangan pita 120-500 Hz (0,63-0,86x) dan
    // 2-6 kHz (0,55-0,75x) = kusam/gua; dua peaking ini
    // memulihkannya, gain sama kedua kanal jadi posisi stereo
    // tetap, level akhir tetap disamakan RMS adaptif di bawah.
    private final MesinSilangPita.Puncak kompensasiRendah;
    private final MesinSilangPita.Puncak kompensasiTinggi;
    private final MesinAliranNada[] pita = new MesinAliranNada[3];
    private final float[][] antre = new float[3][ANTRE * 2];
    private final int[] antreBaca = new int[3], antreTulis = new int[3];
    private final float[] tmpPisah = new float[6];
    private final float[] tmpPita = new float[4096 * 2];
    private final float[] tmpMasuk = new float[4096 * 2];
    private double dayaMasuk = 0, dayaKeluar = 0, gain = 1.22;
    // Daya masukan ditunda ~8192 frame (latensi vocoder) supaya
    // perbandingan RMS masuk/keluar sejajar waktunya; tanpa ini
    // gain adaptif overshoot terukur RMS 1,03-1,06x asli.
    private final double[] cincinDaya = new double[65536];
    private int dayaTulis = 0;
    private double dayaBacaPos = 0;
    private double puncakMasuk = 0;
    private boolean adaDaya = false;

    MesinAliranNadaMulti(int fs) {
        pisah = new MesinSilangPita.Pisah3(fs);
        kompensasiRendah = new MesinSilangPita.Puncak(300, 0.9, 2.0, fs);
        kompensasiTinggi = new MesinSilangPita.Puncak(3500, 0.8, 3.0, fs);
        int[][] jendela = MesinSilangPita.jendelaPita(fs);
        for (int b = 0; b < 3; b++)
            pita[b] = new MesinAliranNada(fs, jendela[b][0],
                    jendela[b][1], b == 1);
    }

    void mulaiDari(long frameSumber) {
        pisah.reset();
        kompensasiRendah.reset();
        kompensasiTinggi.reset();
        for (int b = 0; b < 3; b++) {
            pita[b].mulaiDari(frameSumber);
            antreBaca[b] = antreTulis[b] = 0;
        }
        dayaMasuk = dayaKeluar = 0; gain = 1.22;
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
            float[][] potong = new float[3][n * 2];
            for (int i = 0; i < n; i++) {
                double l = buf[(awal + i) * 2], r = buf[(awal + i) * 2 + 1];
                cincinDaya[dayaTulis] = l * l + r * r;
                dayaTulis = (dayaTulis + 1) % cincinDaya.length;
                puncakMasuk = Math.max(puncakMasuk,
                        Math.max(Math.abs(l), Math.abs(r)));
                pisah.proses(l, r, tmpPisah);
                for (int b = 0; b < 3; b++) {
                    potong[b][i * 2] = tmpPisah[b * 2];
                    potong[b][i * 2 + 1] = tmpPisah[b * 2 + 1];
                }
            }
            adaDaya = true;
            for (int b = 0; b < 3; b++) pita[b].tulis(potong[b], n);
        }
    }

    void habis() { for (MesinAliranNada p : pita) p.habis(); }

    boolean tuntas() {
        for (int b = 0; b < 3; b++)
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
        for (int b = 0; b < 3; b++) {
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
        for (int b = 0; b < 3; b++) n = Math.min(n, tersedia(b));
        double lutut = 0.9 * puncakMasuk, lebar = 0.1 * puncakMasuk;
        for (int i = 0; i < n; i++) {
            double l = 0, r = 0;
            for (int b = 0; b < 3; b++) {
                int idx = antreBaca[b] * 2;
                l += antre[b][idx]; r += antre[b][idx + 1];
                antreBaca[b] = (antreBaca[b] + 1) % ANTRE;
            }
            l = kompensasiTinggi.kiri(kompensasiRendah.kiri(l));
            r = kompensasiTinggi.kanan(kompensasiRendah.kanan(r));
            dayaKeluar += (l * l + r * r - dayaKeluar) / 8192.0;
            long idxDaya = (long) Math.floor(dayaBacaPos) - 8192;
            double dayaTunda = idxDaya < 0 ? 0
                    : cincinDaya[(int) (idxDaya % cincinDaya.length)];
            dayaBacaPos += Math.max(0.1, Math.min(4.0, tempoF));
            dayaMasuk += (dayaTunda - dayaMasuk) / 8192.0;
            // Gain menuju RMS keluar = RMS masuk, digeser halus
            // (konstanta ~0,25 detik) supaya tidak berdenyut.
            if (adaDaya && dayaKeluar > 1e-12 && dayaMasuk > 1e-12) {
                double target = Math.sqrt(dayaMasuk / dayaKeluar);
                target = Math.max(0.6, Math.min(1.8, target));
                gain += (target - gain) / 16384.0;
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
