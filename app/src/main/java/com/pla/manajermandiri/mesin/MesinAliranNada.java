package com.pla.manajermandiri.mesin;

/** Satu pita tahap nada/tempo REAL TIME: WSOLA streaming yang
 * SAMA dengan ekspor luring (MesinWsola): butir gelombang asli
 * disambung pada titik paling mirip, lalu resample sinc Kaiser
 * untuk nada. Mengganti phase vocoder lama yang terdengar
 * seperti kaset (phasiness, pita tinggi hilang) di HP Bos.
 * Faktor dibaca ulang tiap butir dan tiap sampel resample,
 * jadi mengubah kolom saat berbunyi langsung terdengar tanpa
 * mengulang lagu. */
final class MesinAliranNada extends MesinNadaTempoVocoder {
    private final int WIN, SYN, TOL, OV, fs;
    private static final int CINCIN = 1 << 17;   // frame masukan
    private static final int OLA = 1 << 16;      // frame regang
    private static final int FASE_SINC = 1024;

    private final float[] cincin = new float[CINCIN * 2];
    private final float[] ola = new float[OLA * 2];
    private final float[] olaBobot = new float[OLA];
    private final double[] win;
    private float[] tabelSinc;
    private int radiusSinc;
    private double nadaTabel = -1;

    private long tulisAbs = 0, mulaiAbs = 0, akhirMasukan = -1;
    private double sumberPos = 0;
    private double posRegang = 0;
    private double posAnalisis = 0;   // relatif mulaiAbs
    private long oposButir = 0;       // posisi butir berikut (regang)
    private long prevEnd = -1;        // relatif mulaiAbs
    private boolean siram = false, sintesisSelesai = false;
    private double regangAkhir = Double.MAX_VALUE;
    private long bersihSampai = -1;

    MesinAliranNada(int fs, int n, int hop, boolean formantAktif) {
        this.fs = fs;
        this.WIN = n; this.OV = n / 2; this.SYN = n - OV;
        this.TOL = n / 4;
        win = MesinWsola.jendela(WIN);
    }

    void mulaiDari(long frameSumber) {
        java.util.Arrays.fill(cincin, 0f);
        java.util.Arrays.fill(ola, 0f);
        java.util.Arrays.fill(olaBobot, 0f);
        tulisAbs = mulaiAbs = frameSumber;
        sumberPos = frameSumber;
        posRegang = 0;
        posAnalisis = 0;
        oposButir = 0;
        prevEnd = -1;
        siram = false;
        sintesisSelesai = false;
        regangAkhir = Double.MAX_VALUE;
        bersihSampai = -1;
    }

    long posisiBaca() { return Math.round(sumberPos); }
    long posisiTulis() { return tulisAbs; }

    void tulis(float[] buf, int frame) {
        for (int i = 0; i < frame; i++) {
            int idx = (int) (tulisAbs % CINCIN) * 2;
            cincin[idx] = buf[i * 2];
            cincin[idx + 1] = buf[i * 2 + 1];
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

    private float sampelMasuk(long relatif, int kanal) {
        long s = mulaiAbs + relatif;
        if (s < mulaiAbs || s >= tulisAbs || s < tulisAbs - CINCIN + 2)
            return 0;
        return cincin[(int) (s % CINCIN) * 2 + kanal];
    }

    /** Korelasi mono tengah dua kelanjutan di cincin masukan. */
    private double korelasi(long a, long b) {
        double dot = 0, ea = 0, eb = 0;
        for (int i = 0; i < SYN; i += 2) {
            double x = (sampelMasuk(a + i, 0)
                    + sampelMasuk(a + i, 1)) * 0.5;
            double y = (sampelMasuk(b + i, 0)
                    + sampelMasuk(b + i, 1)) * 0.5;
            dot += x * y; ea += x * x; eb += y * y;
        }
        return dot / (Math.sqrt(ea * eb) + 1e-12);
    }

    private long cariMirip(long target) {
        long tersedia = tulisAbs - mulaiAbs;
        long lo = Math.max(0, target - TOL);
        long hi = Math.min(tersedia - SYN - 1, target + TOL);
        if (hi <= lo || prevEnd < 0 || prevEnd + SYN >= tersedia)
            return target;
        long best = target;
        double bestV = -1e18;
        for (long cand = lo; cand <= hi; cand += 4) {
            double v = korelasi(prevEnd, cand);
            if (v > bestV) { bestV = v; best = cand; }
        }
        for (long cand = Math.max(lo, best - 4);
             cand <= Math.min(hi, best + 4); cand++) {
            double v = korelasi(prevEnd, cand);
            if (v > bestV) { bestV = v; best = cand; }
        }
        return best;
    }

    /** Jadwalkan butir sebanyak masukan memungkinkan. */
    private void jadwalkan(double nada, double tempo) {
        double R = MesinKolomSaklar.jepitAman(nada / tempo,
                0.05, 20.0, 1.0);
        if (siram && regangAkhir == Double.MAX_VALUE)
            regangAkhir = posRegang
                    + Math.max(0, akhirMasukan - sumberPos) * R;
        while (!sintesisSelesai) {
            long tersedia = tulisAbs - mulaiAbs;
            long target = Math.round(posAnalisis);
            if (siram && target + WIN >= tersedia
                    && oposButir > regangAkhir) {
                sintesisSelesai = true;
                break;
            }
            if (!siram && target + WIN + TOL > tersedia) return;
            if (oposButir - posRegang > OLA / 2) return;
            long c = prevEnd >= 0 ? cariMirip(target) : target;
            boolean pertama = prevEnd < 0;
            for (int i = 0; i < WIN; i++) {
                int idx = indeksOla(oposButir + i);
                float l = sampelMasuk(c + i, 0);
                float r = sampelMasuk(c + i, 1);
                if (!pertama && i < OV) {
                    double a = 0.5 - 0.5 * Math.cos(
                            Math.PI * i / OV);
                    ola[idx * 2] = (float) (ola[idx * 2] * (1 - a)
                            + l * a);
                    ola[idx * 2 + 1] = (float) (
                            ola[idx * 2 + 1] * (1 - a) + r * a);
                } else {
                    ola[idx * 2] = l;
                    ola[idx * 2 + 1] = r;
                }
                olaBobot[idx] = 1f;
            }
            prevEnd = c + SYN;
            posAnalisis += SYN / R;
            oposButir += SYN;
            if (siram && posAnalisis > tersedia + WIN) {
                sintesisSelesai = true;
                break;
            }
        }
    }

    private double sampelRegang(long x, int kanal) {
        int idx = indeksOla(x);
        float bobot = olaBobot[idx];
        return bobot > 1e-8f ? ola[idx * 2 + kanal] / bobot : 0;
    }

    private void siapkanSinc(double nada) {
        if (tabelSinc != null && Math.abs(nada - nadaTabel) <= 0.002)
            return;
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
                        : MesinResample.besselI0(
                                8.0 * Math.sqrt(1 - u * u)) / i0;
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

    int ambil(float[] keluar, int frameMaks, double faktorNada,
              double tempoF) {
        double nada = MesinKolomSaklar.jepitAman(faktorNada,
                0.25, 4.0, 1.0);
        double tempo = MesinKolomSaklar.jepitAman(tempoF,
                0.1, 4.0, 1.0);
        siapkanSinc(nada);
        jadwalkan(nada, tempo);
        int lebar = 2 * radiusSinc + 1;
        int n = 0;
        while (n < frameMaks) {
            if (siram && posRegang >= regangAkhir) break;
            if (!sintesisSelesai
                    && oposButir <= posRegang + radiusSinc + WIN)
                break;
            long utuh = (long) Math.floor(posRegang);
            int q = Math.min(FASE_SINC - 1,
                    (int) ((posRegang - utuh) * FASE_SINC));
            double jumlahL = 0, jumlahR = 0;
            for (int t = -radiusSinc; t <= radiusSinc; t++) {
                double bobotK = tabelSinc[q * lebar + t + radiusSinc];
                jumlahL += bobotK * sampelRegang(utuh + t, 0);
                jumlahR += bobotK * sampelRegang(utuh + t, 1);
            }
            keluar[n * 2] = (float) jumlahL;
            keluar[n * 2 + 1] = (float) jumlahR;
            n++;
            posRegang += nada;
            sumberPos += tempo;
            long bersih = (long) Math.floor(posRegang)
                    - radiusSinc - 2;
            while (bersihSampai < bersih) {
                int idx = indeksOla(++bersihSampai);
                ola[idx * 2] = 0; ola[idx * 2 + 1] = 0;
                olaBobot[idx] = 0;
            }
        }
        return n;
    }
}
