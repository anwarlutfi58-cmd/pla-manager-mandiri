package com.pla.manajermandiri.mesin;

/** Tahap nada/tempo REAL TIME: satu phase vocoder streaming
 * cara kerja v1.0.30 yang Bos nilai bagus (jendela Hann
 * 4096/512, identity phase locking, transient crisp, formant
 * dipertahankan) ditambah perbaikan stereo v1.0.32 (fase
 * tengah bersama + rasio L/R dipulihkan), sama persis dengan
 * ekspor luring MesinNadaTempo. Mesin butir WSOLA dua pita
 * v1.0.38 dibuang: sambungan butir tiap 640 sampel (69
 * kali/detik) + 1024 sampel di pita rendah membuat bunyi
 * deret-deret seperti kaset di HP Bos.
 * Level disamakan adaptif: RMS masukan (ditunda sejajar
 * latensi vocoder) dan keluaran dilacak rata-rata bergerak,
 * gain bersama kedua kanal digeser halus menuju RMS keluar
 * = RMS masuk (suara tidak boleh rendah, tidak pula naik;
 * stereo tidak bergeser), puncak dijaga jenuh halus di
 * langit puncak masukan. */
final class MesinAliranNadaMulti {
    private final MesinAliranNada nada;
    private double dayaMasuk = 0, dayaKeluar = 0, gain = 1.0;
    private final double[] cincinDaya = new double[65536];
    private int dayaTulis = 0;
    private double dayaBacaPos = 0;
    private double puncakMasuk = 0;
    private boolean adaDaya = false;

    MesinAliranNadaMulti(int fs) {
        nada = new MesinAliranNada(fs);
    }

    void mulaiDari(long frameSumber) {
        nada.mulaiDari(frameSumber);
        dayaMasuk = dayaKeluar = 0; gain = 1.0;
        puncakMasuk = 0; adaDaya = false;
        java.util.Arrays.fill(cincinDaya, 0);
        dayaTulis = 0; dayaBacaPos = 0;
    }

    long posisiBaca() { return nada.posisiBaca(); }
    long posisiTulis() { return nada.posisiTulis(); }

    void tulis(float[] buf, int frame) {
        for (int i = 0; i < frame; i++) {
            double l = buf[i * 2], r = buf[i * 2 + 1];
            cincinDaya[dayaTulis] = l * l + r * r;
            dayaTulis = (dayaTulis + 1) % cincinDaya.length;
            puncakMasuk = Math.max(puncakMasuk,
                    Math.max(Math.abs(l), Math.abs(r)));
        }
        adaDaya = true;
        nada.tulis(buf, frame);
    }

    void habis() { nada.habis(); }

    boolean tuntas() { return nada.tuntas(); }

    int ambil(float[] keluar, int frameMaks, double faktorNada,
              double tempoF) {
        int n = nada.ambil(keluar, frameMaks, faktorNada, tempoF);
        double lutut = 0.9 * puncakMasuk, lebar = 0.1 * puncakMasuk;
        for (int i = 0; i < n; i++) {
            double l = keluar[i * 2], r = keluar[i * 2 + 1];
            dayaKeluar += (l * l + r * r - dayaKeluar) / 8192.0;
            long idxDaya = (long) Math.floor(dayaBacaPos) - 3584;
            double dayaTunda = idxDaya < 0 ? 0
                    : cincinDaya[(int) (idxDaya % cincinDaya.length)];
            dayaBacaPos += Math.max(0.1, Math.min(4.0, tempoF));
            dayaMasuk += (dayaTunda - dayaMasuk) / 8192.0;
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
