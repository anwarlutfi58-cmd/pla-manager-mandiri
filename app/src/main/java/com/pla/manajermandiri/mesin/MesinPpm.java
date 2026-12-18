package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Model PPM varian H (PPMd) tulisan sendiri untuk penyandi
 * PPMd 7z dan blok PPM RAR4: konteks suffix dengan warisan
 * frekuensi penerus, escape SEE2, konteks biner satu state,
 * dan restart model saat arena penuh. Aturan dan konstanta
 * formatnya mengikuti model PPMd yang sama di kedua arsip;
 * yang membedakan hanya range coder-nya
 * ({@link PembacaRentangPpm}).
 */
final class MesinPpm {
    private static final int FREQ_MAKS = 124;
    private static final int[] LARI_ESCAPE =
            {25, 14, 9, 7, 5, 5, 4, 4, 4, 3, 3, 3, 2, 2, 2, 2};
    private static final int[] AWAL_BIN_ESC =
            {0x3CDD, 0x1F3F, 0x59BF, 0x48F3, 0x64A1, 0x5ABC, 0x6632, 0x6051};
    private static final int[] NS_KE_INDX = new int[256];
    private static final int[] NS_KE_BS = new int[256];
    private static final int[] BIT_TINGGI = new int[256];

    static {
        for (int i = 0; i < 3; i++) NS_KE_INDX[i] = i;
        int m = 3;
        int k = 1;
        for (int i = 3; i < 256; i++) {
            NS_KE_INDX[i] = m;
            if (--k == 0) {
                m++;
                k = m - 2;
            }
        }
        NS_KE_BS[1] = 2;
        for (int i = 2; i < 11; i++) NS_KE_BS[i] = 4;
        for (int i = 11; i < 256; i++) NS_KE_BS[i] = 6;
        for (int i = 0x40; i < 256; i++) BIT_TINGGI[i] = 8;
    }

    private final ArenaPpm arena;
    private int order;
    private int min;
    private int maks;
    private int ditemukan;
    private int orderJatuh;
    private int rlAwal;
    private int runLength;
    private int suksesSebelum;
    private int bitTinggi;
    private int escAwal;
    private final int[][] binSumm = new int[128][64];
    // SEE2: [25][16] masing-masing summ, shift, count.
    private final int[][] seeSumm = new int[25][16];
    private final int[][] seeShift = new int[25][16];
    private final int[][] seeCount = new int[25][16];
    private final int[] mask = new int[256];
    private int tandaMask;

    MesinPpm(int order, int ukuranMemori, boolean sejajarEmpat)
            throws IOException {
        if (order < 2 || order > 64)
            throw new IOException("Order model PPM di luar 2-64: "
                    + order + ".");
        if (ukuranMemori > 256 * 1024 * 1024)
            throw new IOException("Memori model PPM " + ukuranMemori
                    + " byte melebihi batas 256 MiB mesin mandiri.");
        this.order = order;
        this.arena = new ArenaPpm(ukuranMemori, sejajarEmpat);
        mulaiUlang();
    }

    private void mulaiUlang() {
        int akar = arena.mulaiUlang();
        ditemukan = arena.stateAkar();
        arena.lewatiStateAkar();
        min = maks = akar;
        orderJatuh = order;
        rlAwal = -Math.min(order, 12) - 1;
        runLength = rlAwal;
        suksesSebelum = 0;
        bitTinggi = 0;
        escAwal = 0;
        for (int i = 0; i < 128; i++)
            for (int k = 0; k < 8; k++) {
                int v = 16384 - AWAL_BIN_ESC[k] / (i + 2);
                for (int n = 0; n < 64; n += 8) binSumm[i][k + n] = v;
            }
        for (int i = 0; i < 25; i++)
            for (int k = 0; k < 16; k++) {
                seeSumm[i][k] = (5 * i + 10) << 3;
                seeShift[i][k] = 3;
                seeCount[i][k] = 4;
            }
    }

    /** Ganti order tanpa reset penuh (blok PPM RAR lanjutan). */
    void gantiOrder(int orderBaru) {
        if (orderBaru == order) return;
        order = orderBaru;
        orderJatuh = orderBaru;
        rlAwal = -Math.min(orderBaru, 12) - 1;
        runLength = rlAwal;
        min = maks;
        while (arena.suffix(min) != 0) {
            min = arena.suffix(min);
            if (--orderJatuh == 0) break;
        }
        maks = min;
    }

    private int tandaBerikut() {
        if (++tandaMask > 255) {
            java.util.Arrays.fill(mask, 0);
            tandaMask = 1;
        }
        return tandaMask;
    }

    /** Dekode satu simbol; -1 bila escape melewati akar. */
    int dekodeSimbol(PembacaRentangPpm rc) throws IOException {
        ArenaPpm a = arena;
        int ctx = min;
        int simbol;
        if (a.jumlah(ctx) != 1) {
            int stats = a.state(ctx);
            int summ = a.jumlahFreq(ctx);
            long count = rc.ambang(summ);
            int hi = a.freq(stats);
            if (count < hi) {
                rc.dekode(0, hi);
                ditemukan = stats;
                simbol = a.simbol(stats);
                suksesSebelum = 2 * hi > summ ? 1 : 0;
                runLength += suksesSebelum;
                a.put16(ctx + 2, summ + 4);
                a.setFreq(stats, hi + 4);
                if (a.freq(stats) > FREQ_MAKS) rescale();
            } else {
                suksesSebelum = 0;
                int st = stats;
                int indeks = a.jumlah(ctx) - 1;
                while (indeks > 0) {
                    st += 6;
                    hi += a.freq(st);
                    if (hi > count) break;
                    indeks--;
                }
                if (indeks == 0) {
                    if (count >= summ)
                        throw new IOException("Aliran PPM rusak "
                                + "(count di luar jumlah frekuensi).");
                    bitTinggi = BIT_TINGGI[a.simbol(ditemukan)];
                    rc.dekode(hi, summ - hi);
                    escAwal = summ - a.jumlah(ctx);
                    int tanda = tandaBerikut();
                    int akhir = st;
                    while (true) {
                        mask[a.simbol(akhir)] = tanda;
                        if (akhir == stats) break;
                        akhir -= 6;
                    }
                    return escape(rc, tanda);
                }
                int freq = a.freq(st);
                rc.dekode(hi - freq, freq);
                ditemukan = st;
                simbol = a.simbol(st);
                a.setFreq(st, freq + 4);
                a.put16(ctx + 2, summ + 4);
                if (a.freq(st) > a.freq(st - 6)) {
                    a.tukarState(st, st - 6);
                    st -= 6;
                    ditemukan = st;
                    if (a.freq(st) > FREQ_MAKS) rescale();
                }
            }
        } else {
            int satu = ctx + 2;
            bitTinggi = BIT_TINGGI[a.simbol(ditemukan)];
            int idx = suksesSebelum
                    + NS_KE_BS[a.jumlah(a.suffix(ctx)) - 1]
                    + bitTinggi + 2 * BIT_TINGGI[a.simbol(satu)]
                    + ((runLength >> 26) & 0x20);
            int baris = a.freq(satu) - 1;
            int prob = binSumm[baris][idx];
            if (!rc.biner(prob)) {
                int prob2 = (prob - ((prob + 32) >> 7)) & 0xFFFF;
                binSumm[baris][idx] = prob2;
                escAwal = LARI_ESCAPE[prob2 >> 10];
                int tanda = tandaBerikut();
                mask[a.simbol(satu)] = tanda;
                suksesSebelum = 0;
                return escape(rc, tanda);
            }
            binSumm[baris][idx] =
                    (prob + 128 - ((prob + 32) >> 7)) & 0xFFFF;
            ditemukan = satu;
            simbol = a.simbol(satu);
            if (a.freq(satu) < 128) a.setFreq(satu, a.freq(satu) + 1);
            suksesSebelum = 1;
            runLength++;
        }
        konteksBerikut();
        return simbol;
    }

    private int escape(PembacaRentangPpm rc, int tanda)
            throws IOException {
        ArenaPpm a = arena;
        while (true) {
            int numMasked = a.jumlah(min);
            while (true) {
                orderJatuh++;
                if (a.suffix(min) == 0) return -1;
                min = a.suffix(min);
                if (a.jumlah(min) != numMasked) break;
            }
            int ctx = min;
            int num = a.jumlah(ctx);
            int[] bebas = new int[num];
            int nBebas = 0;
            int hi = 0;
            int st = a.state(ctx);
            for (int i = 0; i < num; i++, st += 6) {
                if (mask[a.simbol(st)] != tanda) {
                    bebas[nBebas++] = st;
                    hi += a.freq(st);
                }
            }
            int[] see = buatEsc(numMasked);
            int esc = see[2];
            int total = hi + esc;
            long target = rc.ambang(total);
            if (target < hi) {
                int jumlah = 0;
                int terpilih = bebas[0];
                for (int i = 0; i < nBebas; i++) {
                    terpilih = bebas[i];
                    jumlah += a.freq(terpilih);
                    if (jumlah > target) break;
                }
                rc.dekode(jumlah - a.freq(terpilih), a.freq(terpilih));
                perbaruiSee(see[0], see[1]);
                ditemukan = terpilih;
                int simbol = a.simbol(terpilih);
                perbaruiDua();
                return simbol;
            }
            if (target >= total)
                throw new IOException("Aliran PPM rusak "
                        + "(target escape di luar total).");
            rc.dekode(hi, total - hi);
            if (see[0] >= 0)
                seeSumm[see[0]][see[1]] =
                        (seeSumm[see[0]][see[1]] + total) & 0xFFFF;
            for (int i = 0; i < nBebas; i++)
                mask[a.simbol(bebas[i])] = tanda;
        }
    }

    /** SEE2: kembalikan {baris, kolom, escFreq}; baris -1 = dummy. */
    private int[] buatEsc(int numMasked) {
        ArenaPpm a = arena;
        int num = a.jumlah(min);
        if (num == 256) return new int[]{-1, 0, 1};
        int non = num - numMasked;
        int idx = 0;
        if (non < a.jumlah(a.suffix(min)) - num) idx += 1;
        if (a.jumlahFreq(min) < 11 * num) idx += 2;
        if (numMasked > non) idx += 4;
        idx += bitTinggi;
        int baris = NS_KE_INDX[non - 1];
        int r = seeSumm[baris][idx] >> seeShift[baris][idx];
        seeSumm[baris][idx] = (seeSumm[baris][idx] - r) & 0xFFFF;
        return new int[]{baris, idx, r == 0 ? 1 : r};
    }

    private void perbaruiSee(int baris, int kolom) {
        if (baris < 0) return;
        if (seeShift[baris][kolom] < 7
                && --seeCount[baris][kolom] == 0) {
            seeSumm[baris][kolom] =
                    (seeSumm[baris][kolom] << 1) & 0xFFFF;
            seeCount[baris][kolom] = 3 << seeShift[baris][kolom];
            seeShift[baris][kolom]++;
        }
    }

    private void perbaruiDua() {
        ArenaPpm a = arena;
        a.setFreq(ditemukan, a.freq(ditemukan) + 4);
        a.put16(min + 2, a.jumlahFreq(min) + 4);
        if (a.freq(ditemukan) > FREQ_MAKS) rescale();
        runLength = rlAwal;
        konteksBerikut();
    }

    private void konteksBerikut() {
        int penerus = arena.penerus(ditemukan);
        if (orderJatuh == 0 && penerus > arena.teks) {
            min = maks = penerus;
        } else {
            perbaruiModel();
        }
    }

    private void rescale() {
        ArenaPpm a = arena;
        int ctx = min;
        int stats = a.state(ctx);
        int st = ditemukan;
        byte[] tahan = new byte[6];
        System.arraycopy(a.mem, st, tahan, 0, 6);
        while (st != stats) {
            a.salinState(st, st - 6);
            st -= 6;
        }
        System.arraycopy(tahan, 0, a.mem, st, 6);
        int esc = a.jumlahFreq(ctx) - a.freq(st);
        int tambah = orderJatuh != 0 ? 1 : 0;
        a.setFreq(st, (a.freq(st) + 4 + tambah) >> 1);
        int total = a.freq(st);
        int sisa = a.jumlah(ctx) - 1;
        while (sisa > 0) {
            sisa--;
            st += 6;
            esc -= a.freq(st);
            a.setFreq(st, (a.freq(st) + tambah) >> 1);
            total += a.freq(st);
            if (a.freq(st) > a.freq(st - 6)) {
                System.arraycopy(a.mem, st, tahan, 0, 6);
                int pindah = st;
                while (true) {
                    a.salinState(pindah, pindah - 6);
                    pindah -= 6;
                    if (pindah == stats
                            || (tahan[1] & 0xFF) <= a.freq(pindah - 6))
                        break;
                }
                System.arraycopy(tahan, 0, a.mem, pindah, 6);
            }
        }
        if (a.freq(st) == 0) {
            int numStats = a.jumlah(ctx);
            int nol = 0;
            while (true) {
                nol++;
                st -= 6;
                if (a.freq(st) != 0) break;
            }
            esc += nol;
            a.put16(ctx, numStats - nol);
            if (a.jumlah(ctx) == 1) {
                byte[] satu = new byte[6];
                System.arraycopy(a.mem, stats, satu, 0, 6);
                while (true) {
                    satu[1] -= (byte) ((satu[1] & 0xFF) >> 1);
                    esc >>= 1;
                    if (esc <= 1) break;
                }
                a.sisipBebas(stats, (numStats + 1) >> 1);
                ditemukan = ctx + 2;
                System.arraycopy(satu, 0, a.mem, ditemukan, 6);
                return;
            }
            int n0 = (numStats + 1) >> 1;
            int n1 = (a.jumlah(ctx) + 1) >> 1;
            if (n0 != n1)
                a.put32(ctx + 4, a.kecilkanUnit(stats, n0, n1));
        }
        a.put16(ctx + 2, total + esc - (esc >> 1));
        ditemukan = a.state(ctx);
    }

    private int buatPenerus(boolean lewati) {
        ArenaPpm a = arena;
        int ctx = min;
        int atas = a.penerus(ditemukan);
        int[] tumpuk = new int[66];
        int nTumpuk = 0;
        if (!lewati) tumpuk[nTumpuk++] = ditemukan;
        int simbol = a.simbol(ditemukan);
        int konteks = ctx;
        boolean putus = false;
        while (a.suffix(ctx) != 0) {
            ctx = a.suffix(ctx);
            int st;
            if (a.jumlah(ctx) != 1) {
                st = a.state(ctx);
                while (a.simbol(st) != simbol) st += 6;
            } else {
                st = ctx + 2;
            }
            if (a.penerus(st) != atas) {
                konteks = a.penerus(st);
                if (nTumpuk == 0) return konteks;
                putus = true;
                break;
            }
            tumpuk[nTumpuk++] = st;
        }
        if (!putus) konteks = ctx;
        int simbolAtas = a.mem[atas] & 0xFF;
        int freqAtas;
        if (a.jumlah(konteks) == 1) {
            freqAtas = a.freq(konteks + 2);
        } else {
            int st = a.state(konteks);
            while (a.simbol(st) != simbolAtas) st += 6;
            int cf = a.freq(st) - 1;
            int s0 = a.jumlahFreq(konteks) - a.jumlah(konteks) - cf;
            if (2 * cf <= s0) {
                freqAtas = 5 * cf > s0 ? 2 : 1;
            } else {
                freqAtas = 1 + (2 * cf + 3 * s0 - 1) / (2 * s0);
            }
        }
        while (nTumpuk > 0) {
            int anak = a.alokasiKonteks();
            if (anak == 0) return 0;
            a.put16(anak, 1);
            int satu = anak + 2;
            a.mem[satu] = (byte) simbolAtas;
            a.mem[satu + 1] = (byte) freqAtas;
            a.setPenerus(satu, atas + 1);
            a.put32(anak + 8, konteks);
            int st = tumpuk[--nTumpuk];
            a.setPenerus(st, anak);
            konteks = anak;
        }
        return konteks;
    }

    private void perbaruiModel() {
        ArenaPpm a = arena;
        int simbol = a.simbol(ditemukan);
        int freqDitemukan = a.freq(ditemukan);
        int penerusLama = a.penerus(ditemukan);
        if (freqDitemukan < FREQ_MAKS / 4 && a.suffix(min) != 0) {
            int c = a.suffix(min);
            if (a.jumlah(c) == 1) {
                int st = c + 2;
                if (a.freq(st) < 32) a.setFreq(st, a.freq(st) + 1);
            } else {
                int st = a.state(c);
                if (a.simbol(st) != simbol) {
                    st += 6;
                    while (a.simbol(st) != simbol) st += 6;
                    if (a.freq(st) >= a.freq(st - 6)) {
                        a.tukarState(st, st - 6);
                        st -= 6;
                    }
                }
                if (a.freq(st) < FREQ_MAKS - 9) {
                    a.setFreq(st, a.freq(st) + 2);
                    a.put16(c + 2, a.jumlahFreq(c) + 2);
                }
            }
        }
        if (orderJatuh == 0) {
            int berikut = buatPenerus(true);
            min = maks = berikut;
            if (berikut == 0) {
                mulaiUlang();
                return;
            }
            a.setPenerus(ditemukan, berikut);
            return;
        }
        a.mem[a.teks] = (byte) simbol;
        a.teks++;
        int penerus = a.teks;
        if (a.teks >= a.awalUnit) {
            mulaiUlang();
            return;
        }
        int konteksBerikut;
        if (penerusLama != 0) {
            if (penerusLama <= penerus) {
                int dibuat = buatPenerus(false);
                if (dibuat == 0) {
                    mulaiUlang();
                    return;
                }
                penerusLama = dibuat;
            }
            orderJatuh--;
            if (orderJatuh == 0) {
                penerus = penerusLama;
                if (maks != min) a.teks--;
            }
            konteksBerikut = penerusLama;
        } else {
            a.setPenerus(ditemukan, penerus);
            konteksBerikut = min;
        }
        int ns = a.jumlah(min);
        int s0 = a.jumlahFreq(min) - ns - (freqDitemukan - 1);
        int c = maks;
        while (c != min) {
            int ns1 = a.jumlah(c);
            if (ns1 != 1) {
                if ((ns1 & 1) == 0) {
                    int unitLama = ns1 >> 1;
                    int indeks = ArenaPpm.UNIT_KE_INDX[unitLama - 1];
                    if (indeks != ArenaPpm.UNIT_KE_INDX[unitLama]) {
                        int blok = a.alokasiUnit(indeks + 1);
                        if (blok == 0) {
                            mulaiUlang();
                            return;
                        }
                        int lama = a.state(c);
                        System.arraycopy(a.mem, lama, a.mem, blok,
                                unitLama * ArenaPpm.UNIT);
                        a.sisipBebas(lama, unitLama);
                        a.put32(c + 4, blok);
                    }
                }
                int summ = a.jumlahFreq(c);
                if (2 * ns1 < ns) summ += 1;
                if (4 * ns1 <= ns && a.jumlahFreq(c) <= 8 * ns1)
                    summ += 2;
                a.put16(c + 2, summ);
            } else {
                int blok = a.alokasiUnit(0);
                if (blok == 0) {
                    mulaiUlang();
                    return;
                }
                a.salinState(blok, c + 2);
                a.put32(c + 4, blok);
                int freq = a.freq(blok);
                freq = freq < FREQ_MAKS / 4 - 1 ? freq << 1
                        : FREQ_MAKS - 4;
                a.setFreq(blok, freq);
                int summ = freq + escAwal;
                if (ns > 3) summ += 1;
                a.put16(c + 2, summ);
            }
            int cf = 2 * freqDitemukan * (a.jumlahFreq(c) + 6);
            int sf = s0 + a.jumlahFreq(c);
            if (cf < 6 * sf) {
                int nilai = 1;
                if (cf > sf) nilai++;
                if (cf >= 4 * sf) nilai++;
                cf = nilai;
                a.put16(c + 2, a.jumlahFreq(c) + 3);
            } else {
                int nilai = 4;
                if (cf >= 9 * sf) nilai++;
                if (cf >= 12 * sf) nilai++;
                if (cf >= 15 * sf) nilai++;
                cf = nilai;
                a.put16(c + 2, a.jumlahFreq(c) + cf);
            }
            int st = a.state(c) + ns1 * 6;
            a.setPenerus(st, penerus);
            a.mem[st] = (byte) simbol;
            a.mem[st + 1] = (byte) cf;
            a.put16(c, ns1 + 1);
            c = a.suffix(c);
        }
        min = maks = konteksBerikut;
    }
}
