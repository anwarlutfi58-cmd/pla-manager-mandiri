package com.pla.manajermandiri.mesin;

/** Tahap nada/tempo REAL TIME model WSOLA: butir tumpang-tindih
 * yang posisi bacanya dicari paling cocok (korelasi) dengan ekor
 * keluaran yang sudah ada, jadi fase nyambung, level utuh, dan
 * nada/tempo berubah tanpa bunyi pecah. Masukan dialirkan blok
 * demi blok, keluaran diambil blok demi blok; faktor nada dan
 * tempo dibaca ulang tiap butir, jadi mengubah kolom Nada/
 * Kecepatan (juga Chipmunk/Deep/Tape/Auto-Tune) saat berbunyi
 * langsung terdengar pada butir berikutnya (~6 ms) tanpa
 * mengulang lagu dari awal dan tanpa render vocoder seluruh
 * berkas yang menghabiskan memori. Latensi ~setengah butir. */
final class MesinAliranNada {
    static final int BUTIR = 1024;          // panjang butir frame
    static final int LOMPAT = 256;          // jarak antar butir keluaran
    private static final int CARI = 256;    // jangkauan cari korelasi
    private static final int CINCIN = 1 << 16;   // frame masukan disimpan
    private static final int OLA = 1 << 14;      // frame keluaran disimpan

    private final float[] cincin = new float[CINCIN * 2];
    private final float[] ola = new float[OLA * 2];
    private final float[] olaBobot = new float[OLA];
    private final float[] jendela = new float[BUTIR];
    // Tabel sinc polifase untuk baca butir bernada: interpolasi
    // lurus lama membunuh HF (nada turun) dan melipat alias ke
    // bawah (artefak terukur +10 dB di atas nada 9 kHz pitch +5).
    private float[] tabelSinc;
    private int radiusSinc;
    private double nadaTabel = -1;
    private static final int FASE_SINC = 128;

    private long tulisAbs = 0;      // frame masukan berikutnya ditulis
    private double posBaca = 0;     // pusat nominal butir berikutnya
    private long butirAbs = 0;      // awal butir berikutnya di keluaran
    private long ambilAbs = 0;      // frame keluaran berikutnya diambil
    private boolean siram = false;  // masukan habis: siram ekor butir
    private long akhirMasukan = -1; // frame masukan terakhir (saat siram)

    MesinAliranNada() {
        for (int i = 0; i < BUTIR; i++)
            jendela[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / BUTIR));
    }

    /** Mulai dari posisi sumber tertentu (posisi absolut masukan
     * dianggap sama dengan posisi sumber lagu). */
    void mulaiDari(long frameSumber) {
        java.util.Arrays.fill(cincin, 0f);
        java.util.Arrays.fill(ola, 0f);
        java.util.Arrays.fill(olaBobot, 0f);
        tulisAbs = frameSumber;
        posBaca = frameSumber;
        butirAbs = 0;
        ambilAbs = 0;
        siram = false;
        akhirMasukan = -1;
    }

    /** Posisi sumber yang sedang dibaca butir (untuk sinkron
     * kembali ke aliran langsung bila nada/tempo kembali normal). */
    long posisiBaca() { return Math.round(posBaca); }

    long posisiTulis() { return tulisAbs; }

    void tulis(float[] buf, int frame) {
        for (int i = 0; i < frame; i++) {
            int idx = (int) (tulisAbs % CINCIN) * 2;
            cincin[idx] = buf[i * 2];
            cincin[idx + 1] = buf[i * 2 + 1];
            tulisAbs++;
        }
    }

    /** Tandai masukan habis pada posisi tulis kini; ekor butir
     * tetap disiram sampai posisi baca melewati akhir. */
    void habis() {
        if (!siram) { siram = true; akhirMasukan = tulisAbs; }
    }

    boolean tuntas() {
        return siram && posBaca >= akhirMasukan && ambilAbs >= butirAbs;
    }

    /** Baca satu sampel interpolasi sinc berjendela Kaiser,
     *  anti-alias bila nada > 1 (kernel melebar sebanding nada,
     *  potong di Nyquist/nada). Tabel polifase 128 fase dibangun
     *  ulang hanya bila faktor nada berubah nyata. */
    private float sampelSinc(double pos, int kanal, double nada) {
        if (tabelSinc == null || Math.abs(nada - nadaTabel) > 0.002) {
            nadaTabel = nada;
            double potong = Math.min(1.0, 1.0 / nada) * 0.92;
            radiusSinc = (int) Math.ceil(8 / potong);
            int lebar = 2 * radiusSinc + 1;
            tabelSinc = new float[FASE_SINC * lebar];
            double i0 = MesinResample.besselI0(7.0);
            for (int q = 0; q < FASE_SINC; q++) {
                double frac = (double) q / FASE_SINC, jumlah = 0;
                for (int t = -radiusSinc; t <= radiusSinc; t++) {
                    double d = frac - t, u = d / radiusSinc;
                    double w = Math.abs(u) >= 1 ? 0
                            : MesinResample.besselI0(
                                    7.0 * Math.sqrt(1 - u * u)) / i0;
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
        long utuh = (long) Math.floor(pos);
        int q = Math.min(FASE_SINC - 1,
                (int) ((pos - utuh) * FASE_SINC));
        int lebar = 2 * radiusSinc + 1;
        double jumlah = 0;
        long awal = Math.max(Math.max(utuh - radiusSinc, 0),
                tulisAbs - CINCIN + 2);
        long akhir = Math.min(utuh + radiusSinc, tulisAbs - 1);
        for (long p = awal; p <= akhir; p++) {
            int t = (int) (p - utuh);
            jumlah += tabelSinc[q * lebar + t + radiusSinc]
                    * cincin[(int) (p % CINCIN) * 2 + kanal];
        }
        return (float) jumlah;
    }

    /** Cari geseran pusat butir (-CARI..CARI) yang awal butirnya
     * paling cocok dengan ekor keluaran pada wilayah tumpang
     * tindih, supaya fase gelombang nyambung (inti WSOLA).
     * Skor = -(galat kuadrat) berbobot = 2*korelasi - energi
     * calon: skor lama korelasi/sqrt(energi) buta amplitudo,
     * segmen pelan yang sefase menang atas segmen selevel, lalu
     * level keluaran anjlok sesaat = hilang-timbul. Skor galat
     * memilih calon yang fase DAN levelnya menyambung ekor.
     * Kasar langkah 2 lalu halus langkah 1 di sekitar terbaik:
     * langkah 2 saja meleset sampai 1 sampel, cukup untuk saling
     * meniadakan HF di tumpang-tindih (denyut tiap butir). */
    private double cariGeser(double nada) {
        int tumpang = BUTIR - LOMPAT;
        // Ekor mono + bobot keandalan, dihitung sekali per butir.
        double[] ekor = new double[tumpang];
        double[] bobotW = new double[tumpang];
        for (int i = 0; i < tumpang; i++) {
            int idx = (int) ((butirAbs + i) % OLA);
            float bobot = olaBobot[idx];
            if (bobot < 0.01f) continue;
            ekor[i] = (ola[idx * 2] + ola[idx * 2 + 1]) * 0.5 / bobot;
            bobotW[i] = Math.min(1.0, bobot);
        }
        int terbaik = skorGeser(nada, -CARI, CARI, 2, 2,
                ekor, bobotW);
        return skorGeser(nada, terbaik - 3, terbaik + 3, 1, 1,
                ekor, bobotW);
    }

    private int skorGeser(double nada, int dari, int sampai,
            int langkah, int stride, double[] ekor, double[] bobotW) {
        int tumpang = BUTIR - LOMPAT;
        double terbaik = -Double.MAX_VALUE;
        int geserTerbaik = Math.max(-CARI, Math.min(CARI, dari));
        long batasBawah = Math.max(0, tulisAbs - CINCIN + 2);
        for (int geser = Math.max(-CARI, dari);
                geser <= Math.min(CARI, sampai); geser += langkah) {
            double kor = 0, energi = 0;
            for (int i = 0; i < tumpang; i += stride) {
                double w = bobotW[i];
                if (w == 0) continue;
                long p = Math.round(posBaca + geser
                        + (i - BUTIR / 2.0) * nada);
                double calon = 0;
                if (p >= batasBawah && p < tulisAbs) {
                    int idx = (int) (p % CINCIN) * 2;
                    calon = (cincin[idx] + cincin[idx + 1]) * 0.5;
                }
                kor += w * ekor[i] * calon;
                energi += w * calon * calon;
            }
            double skor = 2 * kor - energi;
            if (skor > terbaik) { terbaik = skor; geserTerbaik = geser; }
        }
        return geserTerbaik;
    }

    /** Jadwalkan butir sebanyak masukan memungkinkan. Faktor nada
     * dan tempo dijepit aman; nilai tak sah jadi 1 (asli). */
    private void jadwalkan(double faktorNada, double tempo) {
        double nada = MesinKolomSaklar.jepitAman(faktorNada, 0.25, 4.0, 1.0);
        double laju = MesinKolomSaklar.jepitAman(tempo, 0.1, 4.0, 1.0);
        while (true) {
            // Butir butuh masukan sampai pusat + cari + setengah butir*nada.
            double butuh = posBaca + CARI + (BUTIR / 2.0) * nada
                    + 8 * Math.max(1.0, nada) + 2;
            if (!siram && butuh > tulisAbs) return;
            if (siram && posBaca >= akhirMasukan + BUTIR / 2.0) return;
            // Jangan jadwalkan jauh mendahului pengambilan (OLA penuh).
            if (butirAbs - ambilAbs > OLA - BUTIR - LOMPAT) return;
            double pusat = posBaca + (butirAbs == 0 ? 0 : cariGeser(nada));
            for (int i = 0; i < BUTIR; i++) {
                double pos = pusat + (i - BUTIR / 2.0) * nada;
                long keluar = butirAbs + i;
                int idx = (int) (keluar % OLA);
                float w = jendela[i];
                ola[idx * 2] += w * sampelSinc(pos, 0, nada);
                ola[idx * 2 + 1] += w * sampelSinc(pos, 1, nada);
                olaBobot[idx] += w;
            }
            posBaca += LOMPAT * laju;
            butirAbs += LOMPAT;
        }
    }

    /** Ambil frame keluaran yang sudah tumpang-tindih penuh.
     * Mengembalikan jumlah frame terisi (bisa 0 bila masukan
     * belum cukup; pemanggil memberi masukan lagi). */
    int ambil(float[] keluar, int frameMaks, double faktorNada, double tempo) {
        jadwalkan(faktorNada, tempo);
        // Frame f tuntas bila semua butir berawal <= f terjadwal,
        // yaitu f < butirAbs.
        long siap = butirAbs;
        int n = (int) Math.min(frameMaks, Math.max(0, siap - ambilAbs));
        for (int i = 0; i < n; i++) {
            long f = ambilAbs + i;
            int idx = (int) (f % OLA);
            float bobot = olaBobot[idx];
            float bagi = bobot > 0.001f ? 1f / bobot : 0f;
            keluar[i * 2] = ola[idx * 2] * bagi;
            keluar[i * 2 + 1] = ola[idx * 2 + 1] * bagi;
            ola[idx * 2] = 0; ola[idx * 2 + 1] = 0; olaBobot[idx] = 0;
        }
        ambilAbs += n;
        return n;
    }
}
