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
    private static final int CARI = 192;    // jangkauan cari korelasi
    private static final int CINCIN = 1 << 16;   // frame masukan disimpan
    private static final int OLA = 1 << 14;      // frame keluaran disimpan

    private final float[] cincin = new float[CINCIN * 2];
    private final float[] ola = new float[OLA * 2];
    private final float[] olaBobot = new float[OLA];
    private final float[] jendela = new float[BUTIR];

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

    private float sampelMasukan(double pos, int kanal) {
        long utuh = (long) Math.floor(pos);
        double pecah = pos - utuh;
        if (utuh < 0 || utuh < tulisAbs - CINCIN + 2) return 0f;
        if (utuh >= tulisAbs) return 0f;               // belum ditulis
        float a = cincin[(int) (utuh % CINCIN) * 2 + kanal];
        if (pecah == 0 || utuh + 1 >= tulisAbs) return a;
        float b = cincin[(int) ((utuh + 1) % CINCIN) * 2 + kanal];
        return (float) (a + (b - a) * pecah);
    }

    /** Cari geseran pusat butir (-CARI..CARI) yang awal butirnya
     * paling cocok dengan ekor keluaran pada wilayah tumpang
     * tindih, supaya fase gelombang nyambung (inti WSOLA). */
    private double cariGeser(double nada) {
        int tumpang = BUTIR - LOMPAT;
        double terbaik = -Double.MAX_VALUE;
        int geserTerbaik = 0;
        for (int geser = -CARI; geser <= CARI; geser += 2) {
            double kor = 0, energi = 0;
            for (int i = 0; i < tumpang; i += 4) {
                long f = butirAbs + i;
                int idx = (int) (f % OLA);
                float bobot = olaBobot[idx];
                if (bobot < 0.01f) continue;
                double ekor = (ola[idx * 2] + ola[idx * 2 + 1]) * 0.5 / bobot;
                double pos = posBaca + geser + (i - BUTIR / 2.0) * nada;
                double calon = (sampelMasukan(pos, 0)
                        + sampelMasukan(pos, 1)) * 0.5;
                kor += ekor * calon;
                energi += calon * calon;
            }
            double skor = energi > 1e-12 ? kor / Math.sqrt(energi) : kor;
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
            double butuh = posBaca + CARI + (BUTIR / 2.0) * nada + 2;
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
                ola[idx * 2] += w * sampelMasukan(pos, 0);
                ola[idx * 2 + 1] += w * sampelMasukan(pos, 1);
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
