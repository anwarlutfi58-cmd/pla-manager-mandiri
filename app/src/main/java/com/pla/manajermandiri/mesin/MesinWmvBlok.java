package com.pla.manajermandiri.mesin;

/**
 * Blok MS-MPEG4/WMV: prediksi DC/AC/pola terkode, VLC
 * run/level + tiga escape, dekuantisasi, IDCT 8x8 dan
 * ABT 8x4/4x8 (WMV2).
 */
final class MesinWmvBlok {
    private MesinWmvBlok() {}

    // Pindai ABT (32 koefisien sub-blok), raster baris-mayor.
    private static final int[] PINDAI_ABT_A = {
        0, 1, 2, 8, 3, 9, 10, 16, 4, 11, 17, 24, 18, 12, 5, 19,
        25, 13, 20, 26, 27, 6, 21, 28, 14, 22, 29, 7, 30, 15,
        23, 31};
    private static final int[] PINDAI_ABT_B = {
        0, 8, 1, 16, 9, 24, 17, 2, 32, 10, 25, 40, 18, 48, 33,
        26, 56, 41, 34, 3, 49, 57, 11, 42, 19, 50, 27, 58, 35,
        43, 51, 59};

    private static int komp(int blk) { return blk < 4 ? 0 : blk - 3; }

    private static int lebarBlok(MesinWmv m, int blk) {
        return blk < 4 ? m.mbW * 2 : m.mbW;
    }

    private static int bx(MesinWmv m, int mbX, int blk) {
        return blk < 4 ? mbX * 2 + blk % 2 : mbX;
    }

    private static int by(MesinWmv m, int mbY, int blk) {
        return blk < 4 ? mbY * 2 + blk / 2 : mbY;
    }

    private static int indeks(MesinWmv m, int mbX, int mbY, int blk) {
        return by(m, mbY, blk) * lebarBlok(m, blk) + bx(m, mbX, blk);
    }

    static int predPola(MesinWmv m, int mbX, int mbY, int blk) {
        int x = bx(m, mbX, blk), y = by(m, mbY, blk);
        int a = pola(m, x - 1, y), bb = pola(m, x - 1, y - 1);
        int c = pola(m, x, y - 1);
        return bb == c ? a : c;
    }

    private static int pola(MesinWmv m, int x, int y) {
        if (x < 0 || y < 0 || x >= m.mbW * 2 || y >= m.mbH * 2)
            return 0;
        // Batas slice: tetangga di atas awal slice tidak
        // dipakai sebagai prediktor pola.
        if (m.versi < 5 && y / 2 < m.mbYKini
                && m.barisSliceAwal(m.mbYKini))
            return 0;
        return m.terkodeBlok[0][y * m.mbW * 2 + x] ? 1 : 0;
    }

    static void simpanPola(MesinWmv m, int mbX, int mbY, int blk,
            int v) {
        m.terkodeBlok[0][indeks(m, mbX, mbY, blk)] = v != 0;
    }

    private static int skalaDc(MesinWmv m, int blk) {
        int q = Math.max(1, Math.min(31, m.kuant));
        if (m.versi == 3)
            return blk < 4 ? MesinWmvTabelDc.SKALA_Y_MPEG4[q]
                    : MesinWmvTabelDc.SKALA_C_MPEG4[q];
        return blk < 4 ? MesinWmvTabelDc.SKALA_Y_WMV[q]
                : MesinWmvTabelDc.SKALA_C_WMV[q];
    }

    /** Nilai DC tetangga tersimpan; 1024 bila tak tersedia. */
    private static int dcTetangga(MesinWmv m, int blk, int x, int y) {
        int k = komp(blk), w = lebarBlok(m, blk);
        int h = blk < 4 ? m.mbH * 2 : m.mbH;
        if (x < 0 || y < 0 || x >= w || y >= h) return 1024;
        int mbY = blk < 4 ? y / 2 : y;
        if (m.versi < 5 && mbY < m.mbYKini
                && m.barisSliceAwal(m.mbYKini)
                && (blk >= 4 || (blk & 2) == 0))
            return 1024;
        int i = y * w + x;
        return m.intraBlok[k][i] ? m.dcSimpan[k][i] : 1024;
    }

    static void blokIntra(MesinWmv m, MesinBit b, int mbX, int mbY,
            int blk, boolean terkode) throws Exception {
        int k = komp(blk), idx = indeks(m, mbX, mbY, blk);
        int x = bx(m, mbX, blk), y = by(m, mbY, blk);
        int skala = skalaDc(m, blk);
        int a = dcTetangga(m, blk, x - 1, y);
        int bb = dcTetangga(m, blk, x - 1, y - 1);
        int c = dcTetangga(m, blk, x, y - 1);
        a = (a + skala / 2) / skala;
        bb = (bb + skala / 2) / skala;
        c = (c + skala / 2) / skala;
        boolean dariAtas;
        int pred;
        if (m.antarIntra) {
            // Arah antar-intra menentukan prediktor DC/AC;
            // blok 1/2/3 mengikuti tetangga dalam makroblok.
            if (blk == 1) { pred = a; dariAtas = false; }
            else if (blk == 2) { pred = c; dariAtas = true; }
            else if (blk == 3) {
                dariAtas = Math.abs(a - bb) < Math.abs(bb - c);
                pred = dariAtas ? c : a;
            } else if (m.aicDir == 0) { pred = a; dariAtas = false; }
            else if (m.aicDir == 1) {
                dariAtas = blk == 0;
                pred = dariAtas ? c : a;
            } else if (m.aicDir == 2) {
                dariAtas = blk != 0;
                pred = dariAtas ? c : a;
            } else { pred = c; dariAtas = true; }
        } else {
            dariAtas = m.versi > 3
                    ? Math.abs(a - bb) < Math.abs(bb - c)
                    : Math.abs(a - bb) <= Math.abs(bb - c);
            pred = dariAtas ? c : a;
        }
        int s = b.vlc(MesinWmvTabelDc.DC[m.dcIdx][blk < 4 ? 0 : 1]);
        if (s < 0) throw new Exception("DC WMV rusak");
        int level;
        if (s == 119) {
            level = b.baca(8);
            if (b.baca(1) == 1) level = -level;
        } else if (s != 0) {
            level = b.baca(1) == 1 ? -s : s;
        } else level = 0;
        int[] qf = new int[64];
        qf[0] = level + pred;
        m.dcSimpan[k][idx] = qf[0] * skala;
        m.intraBlok[k][idx] = true;
        if (terkode) {
            int tabel = blk < 4 ? m.rlIdx : 3 + m.rlKromaIdx;
            int[] pindai = !m.acPred
                    ? (m.versi == 3 ? MesinH263Tabel.ZIGZAG
                            : MesinWmvTabelDc.PINDAI[1])
                    : dariAtas ? MesinWmvTabelDc.PINDAI[2]
                            : MesinWmvTabelDc.PINDAI[3];
            if (m.versi == 3 && m.acPred)
                pindai = dariAtas ? MesinMpeg4PindaiAlt.H
                        : MesinMpeg4PindaiAlt.V;
            bacaRl(m, b, qf, 0, tabel, pindai, true);
        }
        if (m.acPred) prediksiAc(m, qf, blk, x, y, dariAtas);
        simpanAc(m, qf, blk, idx);
        double[] koef = new double[64];
        koef[0] = qf[0] * skala;
        int qmul = 2 * m.kuant, qadd = (m.kuant - 1) | 1;
        for (int i = 1; i < 64; i++)
            if (qf[i] != 0)
                koef[i] = qf[i] > 0 ? qf[i] * qmul + qadd
                        : qf[i] * qmul - qadd;
        int[] p = posisi(m, mbX, mbY, blk);
        byte[] bid = bidang(m, blk);
        for (int yy = 0; yy < 8; yy++)
            for (int xx = 0; xx < 8; xx++)
                bid[(p[1] + yy) * p[2] + p[0] + xx] = 0;
        MesinVideoInti.idctTambah(koef, bid, p[2], p[0], p[1]);
    }

    private static void prediksiAc(MesinWmv m, int[] qf, int blk,
            int x, int y, boolean dariAtas) {
        int k = komp(blk), w = lebarBlok(m, blk);
        int nx = dariAtas ? x : x - 1, ny = dariAtas ? y - 1 : y;
        int h = blk < 4 ? m.mbH * 2 : m.mbH;
        if (nx < 0 || ny < 0 || nx >= w || ny >= h) return;
        int i = ny * w + nx;
        if (!m.intraBlok[k][i]) return;
        for (int j = 1; j < 8; j++) {
            if (dariAtas) qf[j] += m.acSimpan[k][i * 14 + 7 + j - 1];
            else qf[j * 8] += m.acSimpan[k][i * 14 + j - 1];
        }
    }

    private static void simpanAc(MesinWmv m, int[] qf, int blk,
            int idx) {
        int k = komp(blk);
        for (int j = 1; j < 8; j++) {
            m.acSimpan[k][idx * 14 + j - 1] = qf[j * 8];
            m.acSimpan[k][idx * 14 + 7 + j - 1] = qf[j];
        }
    }

    static void blokInter(MesinWmv m, MesinBit b, int mbX, int mbY,
            int blk, int[] pindaiKhusus) throws Exception {
        int[] qf = new int[64];
        int[] pindai = pindaiKhusus != null ? pindaiKhusus
                : m.versi == 3 ? MesinH263Tabel.ZIGZAG
                        : MesinWmvTabelDc.PINDAI[0];
        bacaRl(m, b, qf, -1, 3 + m.rlIdx, pindai, false);
        double[] koef = new double[64];
        for (int i = 0; i < 64; i++) koef[i] = qf[i];
        int[] p = posisi(m, mbX, mbY, blk);
        MesinVideoInti.idctTambah(koef, bidang(m, blk), p[2],
                p[0], p[1]);
    }

    static void blokInterAbt(MesinWmv m, MesinBit b, int mbX,
            int mbY, int blk) throws Exception {
        if (m.perBlokAbt) m.abtType = MesinWmv.decode012(b);
        if (m.abtType == 0) {
            blokInter(m, b, mbX, mbY, blk, null);
            return;
        }
        int sub = new int[]{2, 3, 1}[MesinWmv.decode012(b)];
        int[] pindai = m.abtType == 1 ? PINDAI_ABT_A : PINDAI_ABT_B;
        int[] p = posisi(m, mbX, mbY, blk);
        byte[] bid = bidang(m, blk);
        if ((sub & 1) != 0) {
            int[] qf = new int[64];
            bacaRl(m, b, qf, -1, 3 + m.rlIdx, pindai, false);
            idctAbt(qf, bid, p[2], p[0], p[1], m.abtType);
        }
        if ((sub & 2) != 0) {
            int[] qf = new int[64];
            bacaRl(m, b, qf, -1, 3 + m.rlIdx, pindai, false);
            if (m.abtType == 1)
                idctAbt(qf, bid, p[2], p[0], p[1] + 4, 1);
            else
                idctAbt(qf, bid, p[2], p[0] + 4, p[1], 2);
        }
    }

    /** IDCT ABT: tipe1 8 lebar x 4 tinggi, tipe2 4x8. */
    private static void idctAbt(int[] qf, byte[] bid, int langkah,
            int x0, int y0, int tipe) {
        int w = tipe == 1 ? 8 : 4, h = tipe == 1 ? 4 : 8;
        double[] tmp = new double[64];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                double s = 0;
                for (int u = 0; u < w; u++) {
                    double cu = u == 0 ? Math.sqrt(0.5) : 1;
                    s += cu * qf[y * 8 + u]
                            * Math.cos((2 * x + 1) * u * Math.PI
                                    / (2 * w));
                }
                tmp[y * 8 + x] = s * Math.sqrt(2.0 / w);
            }
        for (int x = 0; x < w; x++)
            for (int y = 0; y < h; y++) {
                double s = 0;
                for (int v = 0; v < h; v++) {
                    double cv = v == 0 ? Math.sqrt(0.5) : 1;
                    s += cv * tmp[v * 8 + x]
                            * Math.cos((2 * y + 1) * v * Math.PI
                                    / (2 * h));
                }
                int i = (y0 + y) * langkah + x0 + x;
                int nilai = (bid[i] & 0xFF)
                        + (int) Math.round(s * Math.sqrt(2.0 / h));
                bid[i] = (byte) Math.max(0, Math.min(255, nilai));
            }
    }

    private static int[] posisi(MesinWmv m, int mbX, int mbY,
            int blk) {
        if (blk < 4) return new int[]{mbX * 16 + (blk % 2) * 8,
                mbY * 16 + (blk / 2) * 8, m.langkahY};
        return new int[]{mbX * 8, mbY * 8, m.langkahC};
    }

    private static byte[] bidang(MesinWmv m, int blk) {
        return blk < 4 ? m.curY : blk == 4 ? m.curU : m.curV;
    }

    /**
     * Baca run/level sampai "terakhir". Intra: level mentah
     * (dekuant belakangan), mulai indeks 0 (DC sudah ada,
     * run pertama menggeser dari 0). Inter: level langsung
     * terdekuantisasi qmul/qadd, mulai -1.
     */
    private static void bacaRl(MesinWmv m, MesinBit b, int[] qf,
            int mulai, int tabel, int[] pindai, boolean intra)
            throws Exception {
        int qmul = intra ? 1 : 2 * m.kuant;
        int qadd = intra ? 0 : (m.kuant - 1) | 1;
        int runDiff = intra ? (m.versi >= 4 ? 1 : 0) : 1;
        int i = mulai;
        while (true) {
            int s = b.vlc(MesinWmvTabelRl.RL_VLC[tabel]);
            if (s < 0) throw new Exception("RL WMV rusak");
            int level, run;
            boolean terakhir;
            if (s == MesinWmvTabelRl.RL_RUN[tabel].length) {
                // Escape: bit berikut memilih jenis 1/2/3.
                if (b.baca(1) == 0) {
                    if (b.baca(1) == 0) {
                        // Jenis 3: last/run/level langsung.
                        terakhir = b.baca(1) == 1;
                        if (m.versi >= 4) {
                            // Panjang run/level adaptif,
                            // ditentukan sekali per gambar.
                            if (m.esc3Level == 0) {
                                int ll;
                                if (m.kuant < 8) {
                                    ll = b.baca(3);
                                    if (ll == 0) ll = 8 + b.baca(1);
                                } else {
                                    ll = 2;
                                    while (ll < 8
                                            && b.baca(1) == 0)
                                        ll++;
                                    // bit 1 penutup sudah
                                    // terbaca kecuali ll==8.
                                }
                                m.esc3Level = ll;
                                m.esc3Run = b.baca(2) + 3;
                            }
                            run = b.baca(m.esc3Run);
                            int tanda = b.baca(1);
                            level = b.baca(m.esc3Level);
                            if (tanda == 1) level = -level;
                        } else {
                            run = b.baca(6);
                            level = b.bacaTanda(8);
                        }
                        level = level > 0 ? level * qmul + qadd
                                : level * qmul - qadd;
                        i += run + 1;
                        simpan(m, qf, pindai, i, level);
                        if (terakhir) return;
                        continue;
                    }
                    // Jenis 2: run diperpanjang.
                    int[] t = satuRl(b, tabel);
                    run = t[0]; level = t[1]; terakhir = t[2] != 0;
                    i += run + maksRun(tabel, terakhir,
                            Math.abs(level)) + runDiff;
                    level = level * qmul + qadd;
                    if (b.baca(1) == 1) level = -level;
                } else {
                    // Jenis 1: level diperpanjang.
                    int[] t = satuRl(b, tabel);
                    run = t[0]; level = t[1]; terakhir = t[2] != 0;
                    i += run;
                    level = (level + maksLevel(tabel, terakhir,
                            run - 1)) * qmul + qadd;
                    if (b.baca(1) == 1) level = -level;
                }
            } else {
                run = MesinWmvTabelRl.RL_RUN[tabel][s] + 1;
                level = MesinWmvTabelRl.RL_LEVEL[tabel][s] * qmul
                        + qadd;
                terakhir = s >= MesinWmvTabelRl.RL_TERAKHIR[tabel];
                i += run;
                if (b.baca(1) == 1) level = -level;
            }
            simpan(m, qf, pindai, i, level);
            if (terakhir || i >= 63) return;
        }
    }

    private static void simpan(MesinWmv m, int[] qf, int[] pindai,
            int i, int level) throws Exception {
        if (i < 0 || i >= pindai.length)
            throw new Exception("koefisien WMV melampaui blok " + i);
        qf[pindai[i]] = level;
    }

    private static int[] satuRl(MesinBit b, int tabel)
            throws Exception {
        int s = b.vlc(MesinWmvTabelRl.RL_VLC[tabel]);
        if (s < 0 || s == MesinWmvTabelRl.RL_RUN[tabel].length)
            throw new Exception("RL escape WMV rusak");
        return new int[]{MesinWmvTabelRl.RL_RUN[tabel][s] + 1,
                MesinWmvTabelRl.RL_LEVEL[tabel][s],
                s >= MesinWmvTabelRl.RL_TERAKHIR[tabel] ? 1 : 0};
    }

    private static int maksLevel(int tabel, boolean terakhir,
            int run) {
        int awal = terakhir ? MesinWmvTabelRl.RL_TERAKHIR[tabel] : 0;
        int akhir = terakhir ? MesinWmvTabelRl.RL_RUN[tabel].length
                : MesinWmvTabelRl.RL_TERAKHIR[tabel];
        int maks = 0;
        for (int i = awal; i < akhir; i++)
            if (MesinWmvTabelRl.RL_RUN[tabel][i] == run)
                maks = Math.max(maks,
                        MesinWmvTabelRl.RL_LEVEL[tabel][i]);
        return maks;
    }

    private static int maksRun(int tabel, boolean terakhir,
            int level) {
        int awal = terakhir ? MesinWmvTabelRl.RL_TERAKHIR[tabel] : 0;
        int akhir = terakhir ? MesinWmvTabelRl.RL_RUN[tabel].length
                : MesinWmvTabelRl.RL_TERAKHIR[tabel];
        int maks = 0;
        for (int i = awal; i < akhir; i++)
            if (MesinWmvTabelRl.RL_LEVEL[tabel][i] == level)
                maks = Math.max(maks,
                        MesinWmvTabelRl.RL_RUN[tabel][i]);
        return maks;
    }
}
