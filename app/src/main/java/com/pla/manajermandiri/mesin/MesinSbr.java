package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Pengurai data SBR (HE-AAC) tulisan sendiri menurut sintaks
 * ISO/IEC 14496-3: kepala, grid, dtdf, invf, envelope, noise,
 * sinusoidal, dan ekstensi (PS ditangkap mentah untuk
 * MesinPs). Tabel frekuensi master/tinggi/rendah/derau/
 * limiter dan tambalan (patch) dibangun dari kepala.
 * Sintesis QMF dan penyesuaian envelope ada di MesinSbrQmf
 * dan MesinSbrSintesis; tabel Huffman di MesinSbrTabel.
 */
final class MesinSbr {
    private MesinSbr() {}

    /** Kepala SBR; nilai bawaan bila ekstensi kepala absen. */
    static final class Kepala {
        int ampRes = 1;
        int startFreq = 5;
        int stopFreq = 9;
        int xoverBand = 0;
        int freqScale = 2;
        int alterScale = 1;
        int noiseBands = 2;
        int limiterBands = 2;
        int limiterGains = 2;
        int interpolFreq = 1;
        int smoothingMode = 1;
        boolean ada;

        Kepala salin() {
            Kepala k = new Kepala();
            k.ampRes = ampRes; k.startFreq = startFreq;
            k.stopFreq = stopFreq; k.xoverBand = xoverBand;
            k.freqScale = freqScale; k.alterScale = alterScale;
            k.noiseBands = noiseBands;
            k.limiterBands = limiterBands;
            k.limiterGains = limiterGains;
            k.interpolFreq = interpolFreq;
            k.smoothingMode = smoothingMode; k.ada = ada;
            return k;
        }

        boolean samaSpektrum(Kepala o) {
            return o != null && startFreq == o.startFreq
                    && stopFreq == o.stopFreq
                    && xoverBand == o.xoverBand
                    && freqScale == o.freqScale
                    && alterScale == o.alterScale
                    && noiseBands == o.noiseBands;
        }
    }

    /** Tabel frekuensi hasil kepala untuk satu laju SBR. */
    static final class Tabel {
        int k0, kx, k2, m;
        int[] fMaster, fHigh, fLow, fNoise, fLim;
        int nHigh, nLow, nQ;
        int[][] tambalan; // {band tujuan awal, band sumber awal, lebar}
    }

    /** Grid satu unsur: batas envelope/noise dan resolusi. */
    static final class Grid {
        int kelas; // 0 FIXFIX, 1 FIXVAR, 2 VARFIX, 3 VARVAR
        int le;    // jumlah envelope
        int lq;    // jumlah envelope derau
        int[] tE;  // batas envelope, satuan 2 slot QMF, 0..16+
        int[] tQ;
        int[] freqRes; // per envelope: 1 tinggi, 0 rendah
        int pointer;
        int[] dfEnv;   // per envelope: 0 frekuensi, 1 waktu
        int[] dfNoise;

        /** Salinan grid kopling; dtdf tiap kanal tetap sendiri. */
        Grid salin() {
            Grid g = new Grid();
            g.kelas = kelas; g.le = le; g.lq = lq;
            g.tE = tE; g.tQ = tQ; g.freqRes = freqRes;
            g.pointer = pointer;
            return g;
        }
    }

    /** Hasil uraian satu unsur SBR (1 atau 2 kanal). */
    static final class Unsur {
        Kepala kepala;
        Tabel tabel;
        boolean kopling;
        Grid[] grid;          // per kanal (kopling: sama)
        // [kanal][envelope][band] nilai mentah; pada kopling
        // env[0]/noise[0] adalah tengah dan env[1]/noise[1]
        // balance, digabung MesinSbrSintesis sesudah koreksi
        // delta-waktu masing-masing (offset balance tidak
        // boleh terhitung dua kali).
        int[][][] env;
        int[][][] noise;
        int[][] invf;         // [kanal][band derau]
        boolean[][] harmonik; // [kanal][band tinggi]
        byte[] dataPs;        // muatan ekstensi PS mentah, bila ada
        int bitPs;            // bit sah di dataPs
    }

    // ===== Penguraian =====

    /**
     * Urai muatan fill element EXT_SBR_DATA(_CRC): byte pertama
     * nibble tingginya jenis ekstensi. kanal = 1 (SCE) atau 2
     * (CPE). kepalaLama dipakai bila bendera kepala tidak ada.
     */
    static Unsur urai(byte[] muatan, int kanal, int fsSbr,
                      Kepala kepalaLama) throws IOException {
        MesinAacBit.Bit br = new MesinAacBit.Bit(muatan);
        int jenis = br.ambil(4);
        if (jenis == 14) br.ambil(10); // CRC SBR
        else if (jenis != 13)
            throw new IOException("Ekstensi AAC bukan SBR: " + jenis);
        Unsur u = new Unsur();
        if (br.ambil(1) != 0) {
            u.kepala = bacaKepala(br);
        } else if (kepalaLama != null) {
            u.kepala = kepalaLama.salin();
        } else {
            u.kepala = new Kepala();
        }
        u.tabel = MesinSbrTabelFrekuensi.buatTabel(fsSbr, u.kepala);
        if (kanal == 2) bacaPasangan(br, u);
        else bacaTunggal(br, u);
        return u;
    }

    private static Kepala bacaKepala(MesinAacBit.Bit br)
            throws IOException {
        Kepala k = new Kepala();
        k.ada = true;
        k.ampRes = br.ambil(1);
        k.startFreq = br.ambil(4);
        k.stopFreq = br.ambil(4);
        k.xoverBand = br.ambil(3);
        br.ambil(2); // cadangan
        int ekstra1 = br.ambil(1);
        int ekstra2 = br.ambil(1);
        if (ekstra1 != 0) {
            k.freqScale = br.ambil(2);
            k.alterScale = br.ambil(1);
            k.noiseBands = br.ambil(2);
        }
        if (ekstra2 != 0) {
            k.limiterBands = br.ambil(2);
            k.limiterGains = br.ambil(2);
            k.interpolFreq = br.ambil(1);
            k.smoothingMode = br.ambil(1);
        }
        return k;
    }

    private static void bacaTunggal(MesinAacBit.Bit br, Unsur u)
            throws IOException {
        if (br.ambil(1) != 0) br.ambil(4); // bs_data_extra
        u.grid = new Grid[]{bacaGrid(br)};
        bacaDtdf(br, u.grid[0]);
        u.invf = new int[][]{bacaInvf(br, u.tabel.nQ)};
        u.env = new int[1][][];
        u.env[0] = MesinSbrEnvelope.bacaEnvelope(br, u, 0, false);
        u.noise = new int[1][][];
        u.noise[0] = MesinSbrEnvelope.bacaNoise(br, u, 0, false);
        u.harmonik = new boolean[][]{bacaHarmonik(br, u.tabel.nHigh)};
        bacaEkstensi(br, u);
    }

    private static void bacaPasangan(MesinAacBit.Bit br, Unsur u)
            throws IOException {
        if (br.ambil(1) != 0) { br.ambil(4); br.ambil(4); }
        u.kopling = br.ambil(1) != 0;
        u.env = new int[2][][];
        u.noise = new int[2][][];
        u.harmonik = new boolean[2][];
        if (u.kopling) {
            // Grid dan invf dipakai bersama, tetapi dtdf tetap
            // dibaca untuk tengah dan balance masing-masing.
            Grid g = bacaGrid(br);
            u.grid = new Grid[]{g, g.salin()};
            bacaDtdf(br, u.grid[0]);
            bacaDtdf(br, u.grid[1]);
            u.invf = new int[][]{bacaInvf(br, u.tabel.nQ)};
            u.invf = new int[][]{u.invf[0], u.invf[0]};
            // Urutan kopling: tengah envelope, tengah derau,
            // balance envelope, balance derau. Tengah/balance
            // disimpan apa adanya; penggabungan kiri/kanan
            // dilakukan sintesis sesudah delta-waktu bingkai
            // lama ditambahkan ke masing-masing sinyal.
            u.env[0] = MesinSbrEnvelope.bacaEnvelope(br, u, 0, false);
            u.noise[0] = MesinSbrEnvelope.bacaNoise(br, u, 0, false);
            u.env[1] = MesinSbrEnvelope.bacaEnvelope(br, u, 1, true);
            u.noise[1] = MesinSbrEnvelope.bacaNoise(br, u, 1, true);
        } else {
            u.grid = new Grid[]{bacaGrid(br), bacaGrid(br)};
            bacaDtdf(br, u.grid[0]);
            bacaDtdf(br, u.grid[1]);
            u.invf = new int[][]{bacaInvf(br, u.tabel.nQ),
                    bacaInvf(br, u.tabel.nQ)};
            u.env[0] = MesinSbrEnvelope.bacaEnvelope(br, u, 0, false);
            u.env[1] = MesinSbrEnvelope.bacaEnvelope(br, u, 1, false);
            u.noise[0] = MesinSbrEnvelope.bacaNoise(br, u, 0, false);
            u.noise[1] = MesinSbrEnvelope.bacaNoise(br, u, 1, false);
        }
        u.harmonik[0] = bacaHarmonik(br, u.tabel.nHigh);
        u.harmonik[1] = bacaHarmonik(br, u.tabel.nHigh);
        bacaEkstensi(br, u);
    }

    private static Grid bacaGrid(MesinAacBit.Bit br)
            throws IOException {
        Grid g = new Grid();
        g.kelas = br.ambil(2);
        int[] rel0 = new int[0], rel1 = new int[0];
        int bord0 = 0, bord1 = 0;
        switch (g.kelas) {
            case 0: // FIXFIX
                g.le = 1 << br.ambil(2);
                break;
            case 1: // FIXVAR
                bord1 = br.ambil(2);
                rel1 = new int[br.ambil(2)];
                for (int i = 0; i < rel1.length; i++)
                    rel1[i] = br.ambil(2);
                g.le = rel1.length + 1;
                g.pointer = br.ambil(bitPointer(g.le));
                break;
            case 2: // VARFIX
                bord0 = br.ambil(2);
                rel0 = new int[br.ambil(2)];
                for (int i = 0; i < rel0.length; i++)
                    rel0[i] = br.ambil(2);
                g.le = rel0.length + 1;
                g.pointer = br.ambil(bitPointer(g.le));
                break;
            default: // VARVAR
                bord0 = br.ambil(2);
                bord1 = br.ambil(2);
                rel0 = new int[br.ambil(2)];
                rel1 = new int[br.ambil(2)];
                for (int i = 0; i < rel0.length; i++)
                    rel0[i] = br.ambil(2);
                for (int i = 0; i < rel1.length; i++)
                    rel1[i] = br.ambil(2);
                g.le = rel0.length + rel1.length + 1;
                g.pointer = br.ambil(bitPointer(g.le));
                break;
        }
        g.tE = new int[g.le + 1];
        switch (g.kelas) {
            case 0:
                for (int i = 0; i <= g.le; i++)
                    g.tE[i] = i * 16 / g.le;
                break;
            case 1:
                g.tE[g.le] = 16 + bord1;
                for (int i = 0; i < rel1.length; i++)
                    g.tE[g.le - 1 - i] = g.tE[g.le - i]
                            - 2 * (rel1[i] + 1);
                g.tE[0] = 0;
                break;
            case 2:
                g.tE[0] = bord0;
                for (int i = 0; i < rel0.length; i++)
                    g.tE[i + 1] = g.tE[i] + 2 * (rel0[i] + 1);
                g.tE[g.le] = 16;
                break;
            default:
                g.tE[0] = bord0;
                for (int i = 0; i < rel0.length; i++)
                    g.tE[i + 1] = g.tE[i] + 2 * (rel0[i] + 1);
                g.tE[g.le] = 16 + bord1;
                for (int i = 0; i < rel1.length; i++)
                    g.tE[g.le - 1 - i] = g.tE[g.le - i]
                            - 2 * (rel1[i] + 1);
                break;
        }
        g.freqRes = new int[g.le];
        if (g.kelas == 0) { // satu bit untuk semua envelope
            int fr = br.ambil(1);
            for (int i = 0; i < g.le; i++) g.freqRes[i] = fr;
        } else if (g.kelas == 1) { // FIXVAR: urutan terbalik
            for (int i = 0; i < g.le; i++)
                g.freqRes[g.le - 1 - i] = br.ambil(1);
        } else {
            for (int i = 0; i < g.le; i++) g.freqRes[i] = br.ambil(1);
        }
        // Batas derau: satu envelope bila LE=1, else dua dengan
        // batas tengah di envelope penunjuk transien.
        if (g.le == 1) {
            g.lq = 1;
            g.tQ = new int[]{g.tE[0], g.tE[1]};
        } else {
            g.lq = 2;
            int tengah;
            if (g.kelas == 0) tengah = g.le / 2;
            else if (g.pointer == 0) tengah = 1;
            else if (g.pointer == 1) tengah = g.le - 1;
            else tengah = g.pointer - 1;
            tengah = Math.max(1, Math.min(g.le - 1, tengah));
            g.tQ = new int[]{g.tE[0], g.tE[tengah], g.tE[g.le]};
        }
        return g;
    }

    /** Bit bs_pointer: ceil(log2(LE+1)). */
    private static int bitPointer(int le) {
        int bit = 0;
        while ((1 << bit) < le + 1) bit++;
        return Math.max(1, bit);
    }

    private static void bacaDtdf(MesinAacBit.Bit br, Grid g)
            throws IOException {
        g.dfEnv = new int[g.le];
        for (int i = 0; i < g.le; i++) g.dfEnv[i] = br.ambil(1);
        g.dfNoise = new int[g.lq];
        for (int i = 0; i < g.lq; i++) g.dfNoise[i] = br.ambil(1);
    }

    private static int[] bacaInvf(MesinAacBit.Bit br, int nQ)
            throws IOException {
        int[] invf = new int[nQ];
        for (int i = 0; i < nQ; i++) invf[i] = br.ambil(2);
        return invf;
    }

    private static boolean[] bacaHarmonik(MesinAacBit.Bit br,
                                          int nHigh)
            throws IOException {
        boolean[] h = new boolean[nHigh];
        if (br.ambil(1) != 0)
            for (int i = 0; i < nHigh; i++) h[i] = br.ambil(1) != 0;
        return h;
    }

    /**
     * Ekstensi SBR: bs_extended_data, lalu bs_extension_size
     * (byte, pelarian 15+bs_esc_count), lalu di dalamnya
     * bs_extension_id per ekstensi. PS (id 2) ditangkap
     * mentah sisa bloknya untuk MesinPs; lain dilewati.
     */
    private static void bacaEkstensi(MesinAacBit.Bit br, Unsur u)
            throws IOException {
        if (br.sisa() < 1 || br.ambil(1) == 0) return;
        int ukuran = br.ambil(4);
        if (ukuran == 15) ukuran += br.ambil(8);
        int sisaBlok = Math.min(ukuran * 8, br.sisa());
        while (sisaBlok > 7) {
            int id = br.ambil(2);
            sisaBlok -= 2;
            if (id == 2) { // PS: tangkap sisa blok
                int bit = sisaBlok;
                byte[] data = new byte[(bit + 7) / 8];
                for (int i = 0; i < bit; i++)
                    if (br.ambil(1) != 0)
                        data[i >> 3] |= (byte) (1 << (7 - (i & 7)));
                u.dataPs = data;
                u.bitPs = bit;
                return;
            }
            // Ekstensi tak dikenal memenuhi sisa blok.
            for (int i = 0; i < sisaBlok; i++) br.ambil(1);
            return;
        }
        for (int i = 0; i < sisaBlok; i++) br.ambil(1);
    }
}
