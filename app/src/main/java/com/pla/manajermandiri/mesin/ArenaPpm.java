package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Arena memori model PPM varian H, tulisan sendiri: satu blok
 * byte sebesar memori yang dinyatakan arsip, teks tumbuh dari
 * bawah, unit state 12 byte dari seperdelapan memori ke atas,
 * konteks 12 byte dari ujung atas ke bawah. Offset dipakai
 * sebagai pointer; successor state berupa offset teks
 * (&lt;= teks) atau offset konteks (&gt; teks), 0 kosong.
 * Tata letak konteks: +0 jumlah state u16 LE, +2 jumlah
 * frekuensi u16 (atau state tunggal: simbol, frekuensi,
 * successor u32 di +4), +4 offset state, +8 offset suffix.
 * State 6 byte: simbol, frekuensi, successor u32 di +2.
 * Alokator unit 38 kelas ukuran dengan daftar bebas, pemecah
 * sisa blok, dan penggabung blok bebas berdekatan; tata letak
 * persis ini menentukan kapan model dimulai ulang, jadi harus
 * sama dengan encoder.
 */
final class ArenaPpm {
    static final int UNIT = 12;
    static final int KELAS = 38;
    static final int[] INDX_KE_UNIT = new int[KELAS];
    static final int[] UNIT_KE_INDX = new int[128];

    static {
        int k = 0;
        for (int index = 0; index < KELAS; index++) {
            int langkah = index < 12 ? index / 4 + 1 : 4;
            for (int i = 0; i < langkah; i++) UNIT_KE_INDX[k++] = index;
            INDX_KE_UNIT[index] = k;
        }
    }

    final byte[] mem;
    final int ukuran;
    private final int sejajar;
    int teks;
    int lo;
    int hi;
    int awalUnit;
    private int atas;
    private int hitungGabung;
    private final int[] bebas = new int[KELAS];

    ArenaPpm(int ukuran, boolean sejajarEmpat) throws IOException {
        if (ukuran < 2048)
            throw new IOException("Memori model PPM terlalu kecil: "
                    + ukuran + " byte.");
        this.ukuran = ukuran;
        this.sejajar = sejajarEmpat ? 4 - (ukuran & 3) : 0;
        try {
            this.mem = new byte[sejajar + ukuran + UNIT];
        } catch (OutOfMemoryError e) {
            throw new IOException("Memori model PPM " + ukuran
                    + " byte tidak muat di memori ponsel.");
        }
    }

    int u16(int at) {
        return (mem[at] & 0xFF) | ((mem[at + 1] & 0xFF) << 8);
    }

    void put16(int at, int v) {
        mem[at] = (byte) v;
        mem[at + 1] = (byte) (v >> 8);
    }

    int u32(int at) {
        return (mem[at] & 0xFF) | ((mem[at + 1] & 0xFF) << 8)
                | ((mem[at + 2] & 0xFF) << 16)
                | ((mem[at + 3] & 0xFF) << 24);
    }

    void put32(int at, int v) {
        mem[at] = (byte) v;
        mem[at + 1] = (byte) (v >> 8);
        mem[at + 2] = (byte) (v >> 16);
        mem[at + 3] = (byte) (v >> 24);
    }

    int jumlah(int ctx) { return u16(ctx); }
    int jumlahFreq(int ctx) { return u16(ctx + 2); }
    int state(int ctx) { return u32(ctx + 4); }
    int suffix(int ctx) { return u32(ctx + 8); }
    int simbol(int st) { return mem[st] & 0xFF; }
    int freq(int st) { return mem[st + 1] & 0xFF; }
    void setFreq(int st, int v) { mem[st + 1] = (byte) v; }
    int penerus(int st) { return u32(st + 2); }
    void setPenerus(int st, int v) { put32(st + 2, v); }

    void salinState(int tujuan, int asal) {
        System.arraycopy(mem, asal, mem, tujuan, 6);
    }

    void tukarState(int a, int b) {
        for (int i = 0; i < 6; i++) {
            byte t = mem[a + i];
            mem[a + i] = mem[b + i];
            mem[b + i] = t;
        }
    }

    private int indeksDari(int unit) { return UNIT_KE_INDX[unit - 1]; }
    private int unitDari(int indeks) { return INDX_KE_UNIT[indeks]; }

    private void sisipNode(int blok, int indeks) {
        put32(blok, bebas[indeks]);
        bebas[indeks] = blok;
    }

    private int ambilNode(int indeks) {
        int blok = bebas[indeks];
        bebas[indeks] = u32(blok);
        return blok;
    }

    private void pecahBlok(int blok, int indeksLama, int indeksBaru) {
        int sisa = unitDari(indeksLama) - unitDari(indeksBaru);
        blok += unitDari(indeksBaru) * UNIT;
        int indeks = indeksDari(sisa);
        if (unitDari(indeks) != sisa) {
            indeks--;
            int k = unitDari(indeks);
            sisipNode(blok + k * UNIT, sisa - k - 1);
        }
        sisipNode(blok, indeks);
    }

    private void gabungBebas() {
        int kepala = atas;
        int n = kepala;
        hitungGabung = 255;
        for (int indeks = 0; indeks < KELAS; indeks++) {
            int nu = unitDari(indeks);
            int berikut = bebas[indeks];
            bebas[indeks] = 0;
            while (berikut != 0) {
                int node = berikut;
                put32(node + 4, n);
                put32(n + 8, node);
                n = node;
                berikut = u32(node);
                put16(node, 0);
                put16(node + 2, nu);
            }
        }
        put16(kepala, 1);
        put32(kepala + 4, n);
        put32(n + 8, kepala);
        if (lo != hi) put16(lo, 1);
        while (n != kepala) {
            int node = n;
            int nu = u16(node + 2);
            while (true) {
                int node2 = node + nu * UNIT;
                nu += u16(node2 + 2);
                if (u16(node2) != 0 || nu >= 0x10000) break;
                put32(u32(node2 + 8) + 4, u32(node2 + 4));
                put32(u32(node2 + 4) + 8, u32(node2 + 8));
                put16(node + 2, nu);
            }
            n = u32(node + 4);
        }
        n = u32(kepala + 4);
        while (n != kepala) {
            int node = n;
            int berikut = u32(node + 4);
            int nu = u16(node + 2);
            while (nu > 128) {
                sisipNode(node, KELAS - 1);
                nu -= 128;
                node += 128 * UNIT;
            }
            int indeks = indeksDari(nu);
            if (unitDari(indeks) != nu) {
                indeks--;
                int k = unitDari(indeks);
                sisipNode(node + k * UNIT, nu - k - 1);
            }
            sisipNode(node, indeks);
            n = berikut;
        }
    }

    private int alokasiLangka(int indeks) {
        if (hitungGabung == 0) {
            gabungBebas();
            if (bebas[indeks] != 0) return ambilNode(indeks);
        }
        int at = indeks;
        while (true) {
            at++;
            if (at == KELAS) {
                int nbyte = unitDari(indeks) * UNIT;
                hitungGabung--;
                if (awalUnit - teks > nbyte) {
                    awalUnit -= nbyte;
                    return awalUnit;
                }
                return 0;
            }
            if (bebas[at] != 0) break;
        }
        int blok = ambilNode(at);
        pecahBlok(blok, at, indeks);
        return blok;
    }

    int alokasiUnit(int indeks) {
        if (bebas[indeks] != 0) return ambilNode(indeks);
        int nbyte = unitDari(indeks) * UNIT;
        if (nbyte <= hi - lo) {
            int blok = lo;
            lo += nbyte;
            return blok;
        }
        return alokasiLangka(indeks);
    }

    int kecilkanUnit(int lama, int unitLama, int unitBaru) {
        int i0 = indeksDari(unitLama);
        int i1 = indeksDari(unitBaru);
        if (i0 == i1) return lama;
        if (bebas[i1] != 0) {
            int blok = ambilNode(i1);
            System.arraycopy(mem, lama, mem, blok, unitBaru * UNIT);
            sisipNode(lama, i0);
            return blok;
        }
        pecahBlok(lama, i0, i1);
        return lama;
    }

    int alokasiKonteks() {
        if (hi != lo) {
            hi -= UNIT;
            return hi;
        }
        if (bebas[0] != 0) return ambilNode(0);
        return alokasiLangka(0);
    }

    void sisipBebas(int blok, int unit) {
        sisipNode(blok, indeksDari(unit));
    }

    /** Tata ulang arena dan konteks akar; kembalikan offset akar. */
    int mulaiUlang() {
        java.util.Arrays.fill(bebas, 0);
        teks = sejajar;
        int unit = ukuran / 8 / UNIT * 7 * UNIT;
        lo = teks + (ukuran - unit);
        hi = sejajar + ukuran;
        atas = hi;
        awalUnit = lo;
        hitungGabung = 0;
        hi -= UNIT;
        int akar = hi;
        put32(akar + 8, 0);
        put16(akar, 256);
        put16(akar + 2, 257);
        put32(akar + 4, lo);
        for (int i = 0; i < 256; i++) {
            int st = lo + i * 6;
            mem[st] = (byte) i;
            mem[st + 1] = 1;
            put32(st + 2, 0);
        }
        return akar;
    }

    /** Offset state akar sebelum lo maju melewatinya. */
    int stateAkar() {
        return teks + (ukuran - ukuran / 8 / UNIT * 7 * UNIT);
    }

    void lewatiStateAkar() {
        lo += 128 * UNIT;
    }
}
