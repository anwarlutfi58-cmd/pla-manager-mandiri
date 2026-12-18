package com.pla.manajermandiri.mesin;

import java.util.Base64;
import java.util.HashMap;

/**
 * Tabel VLC RV30/RV40 tulisan sendiri. Panjang kode adalah
 * konstanta format (dipadatkan di MesinRv34Data1..4, urutan:
 * intra 5 set [cbppat 2x1296, pola2 2x108, pola3 2x108,
 * cbp 8x16, pola1 4x864, koef 32], inter 7 set [cbppat 1296,
 * cbp 4x16, pola1 2x864, pola2 2x108, pola3 2x108, koef 32]);
 * kode dibangun berurutan dari panjangnya. Data kecil di
 * MesinRv34DataKecil: AIC atas 16 pasang, AIC mode2 simbol
 * 20x81, AIC mode2 panjang 20x81, AIC mode1 90x9 pasang,
 * tipe P 7x8 pasang, tipe B 6x7 pasang, kode intra RV30 162,
 * konteks intra RV30 900, batas filter RV30 32.
 */
final class MesinRv34Vlc {
    /** Satu set VLC koefisien/CBP untuk satu kuantizer. */
    static final class Set {
        final Vlc[] cbppat, pola1, pola2, pola3;
        final Vlc[][] cbp;
        final Vlc koef;
        Set(Vlc[] a, Vlc[][] b, Vlc[] c, Vlc[] d, Vlc[] e,
                Vlc f) {
            cbppat = a; cbp = b; pola1 = c; pola2 = d;
            pola3 = e; koef = f;
        }
    }

    /** VLC berurutan: peta (panjang<<16|kode) ke simbol. */
    static final class Vlc {
        private final HashMap<Integer, Integer> peta =
                new HashMap<>();
        private final int maks;

        Vlc(int[] panjang, int[] simbol) {
            this(panjang, simbol, false);
        }

        /**
         * berurutan=false: kode kanonis menurut panjang
         * (tabel koefisien/CBP). berurutan=true: kode
         * diberikan mengikuti urutan tabel mulai 0, tiap
         * simbol mengambil bit atas kode berjalan lalu kode
         * maju 2^(32-panjang) (tabel AIC/tipe RV40).
         */
        Vlc(int[] panjang, int[] simbol, boolean berurutan) {
            int m = 0;
            if (berurutan) {
                long kode = 0;
                for (int i = 0; i < panjang.length; i++) {
                    int p = panjang[i];
                    if (p <= 0) continue;
                    m = Math.max(m, p);
                    peta.put((p << 16)
                            | (int) (kode >>> (32 - p)),
                            simbol[i]);
                    kode += 1L << (32 - p);
                }
            } else {
                int[] hitung = new int[17];
                for (int p : panjang)
                    if (p > 0) {
                        hitung[p]++;
                        m = Math.max(m, p);
                    }
                int[] kode = new int[18];
                for (int i = 0; i < 17; i++)
                    kode[i + 1] = (kode[i] + hitung[i]) << 1;
                for (int i = 0; i < panjang.length; i++) {
                    int p = panjang[i];
                    if (p <= 0) continue;
                    peta.put((p << 16) | kode[p]++, simbol[i]);
                }
            }
            maks = m;
        }

        int baca(MesinBit bit) throws Exception {
            int kode = 0;
            for (int p = 1; p <= maks; p++) {
                kode = (kode << 1) | bit.baca(1);
                Integer s = peta.get((p << 16) | kode);
                if (s != null) return s;
            }
            throw new Exception("kode VLC RV34 rusak");
        }
    }

    static final Set[] INTRA = new Set[5];
    static final Set[] INTER = new Set[7];
    static final Vlc AIC_ATAS;
    static final Vlc[] AIC_MODE1 = new Vlc[90];
    static final Vlc[] AIC_MODE2 = new Vlc[20];
    static final Vlc[] TIPE_P = new Vlc[7];
    static final Vlc[] TIPE_B = new Vlc[6];
    static final int[] KODE_INTRA_RV30 = new int[162];
    static final int[] KONTEKS_RV30 = new int[900];
    static final int[] BATAS_FILTER_RV30 = new int[32];

    // Indeks pola AIC mode2 RV40 (konstanta format).
    static final int[] INDEKS_AIC = {
        0x000, 0x100, 0x200, 0x011, 0x111, 0x211, 0x511,
        0x611, 0x022, 0x122, 0x222, 0x722, 0x272, 0x227,
        0x822, 0x282, 0x228, 0x112, 0x116, 0x221};

    private static final int[] KODE_CBP = {
        0x00, 0x20, 0x10, 0x30, 0x02, 0x22, 0x12, 0x32,
        0x01, 0x21, 0x11, 0x31, 0x03, 0x23, 0x13, 0x33};

    private static int posisiPanjang;
    private static byte[] dataPanjang;
    private static int posisiKecil;
    private static byte[] dataKecil;

    static {
        dataPanjang = Base64.getDecoder().decode(
                MesinRv34Data1.DATA + MesinRv34Data2.DATA
                + MesinRv34Data3.DATA + MesinRv34Data4.DATA);
        for (int i = 0; i < 5; i++) {
            Vlc[] cbppat = {vlc(1296, 4), vlc(1296, 4)};
            Vlc[] pola2 = {vlc(108, 0), vlc(108, 0)};
            Vlc[] pola3 = {vlc(108, 0), vlc(108, 0)};
            Vlc[] cbpMentah = new Vlc[8];
            for (int j = 0; j < 8; j++) cbpMentah[j] = vlcCbp();
            Vlc[][] cbp = new Vlc[2][4];
            for (int j = 0; j < 2; j++)
                for (int k = 0; k < 4; k++)
                    cbp[j][k] = cbpMentah[j + k * 2];
            Vlc[] pola1 = {vlc(864, 3), vlc(864, 3),
                    vlc(864, 3), vlc(864, 3)};
            INTRA[i] = new Set(cbppat, cbp, pola1, pola2,
                    pola3, vlc(32, -1));
        }
        for (int i = 0; i < 7; i++) {
            Vlc[] cbppat = {vlc(1296, 4)};
            Vlc[][] cbp = new Vlc[1][4];
            for (int k = 0; k < 4; k++) cbp[0][k] = vlcCbp();
            Vlc[] pola1 = {vlc(864, 3), vlc(864, 3)};
            Vlc[] pola2 = {vlc(108, 0), vlc(108, 0)};
            Vlc[] pola3 = {vlc(108, 0), vlc(108, 0)};
            INTER[i] = new Set(cbppat, cbp, pola1, pola2,
                    pola3, vlc(32, -1));
        }
        dataKecil = Base64.getDecoder().decode(
                MesinRv34DataKecil.DATA);
        AIC_ATAS = vlcPasangan(16);
        int[] simbol2 = ambilKecil(20 * 81);
        int[] panjang2 = ambilKecil(20 * 81);
        for (int i = 0; i < 20; i++) {
            int[] p = new int[81], s = new int[81];
            for (int j = 0; j < 81; j++) {
                p[j] = panjang2[i * 81 + j];
                int v = simbol2[i * 81 + j];
                s[j] = ((v >> 4) & 0xF) | ((v & 0xF) << 8);
            }
            AIC_MODE2[i] = new Vlc(p, s, true);
        }
        for (int i = 0; i < 90; i++) {
            if (i % 10 == 9) {
                // Tabel kosong: di data hanya sisa literalnya
                // (1 byte, khusus indeks 19 empat byte).
                posisiKecil += i == 19 ? 4 : 1;
                AIC_MODE1[i] = null;
            } else {
                AIC_MODE1[i] = vlcPasangan(9);
            }
        }
        for (int i = 0; i < 7; i++) TIPE_P[i] = vlcPasangan(8);
        for (int i = 0; i < 6; i++) TIPE_B[i] = vlcPasangan(7);
        System.arraycopy(ambilKecil(162), 0, KODE_INTRA_RV30,
                0, 162);
        System.arraycopy(ambilKecil(900), 0, KONTEKS_RV30,
                0, 900);
        System.arraycopy(ambilKecil(32), 0,
                BATAS_FILTER_RV30, 0, 32);
        dataPanjang = null;
        dataKecil = null;
    }

    private MesinRv34Vlc() {}

    /** Empat-tupel basis-3 menjadi nibble per komponen. */
    private static int moduloTiga(int v) {
        return ((v / 27) << 6) | (((v / 9) % 3) << 4)
                | (((v / 3) % 3) << 2) | (v % 3);
    }

    private static int panjangBerikut() {
        int bitPos = posisiPanjang * 5;
        int idx = bitPos >> 3, geser = bitPos & 7;
        int v = (dataPanjang[idx] & 0xFF) << 8;
        if (idx + 1 < dataPanjang.length)
            v |= dataPanjang[idx + 1] & 0xFF;
        posisiPanjang++;
        return (v >> (11 - geser)) & 31;
    }

    /**
     * VLC dari panjang berikutnya. geser>0: simbol =
     * moduloTiga(i>>geser)<<geser | sisa; geser==0: simbol =
     * moduloTiga(i); geser<0: simbol = i.
     */
    private static Vlc vlc(int jumlah, int geser) {
        int[] p = new int[jumlah], s = new int[jumlah];
        for (int i = 0; i < jumlah; i++) {
            p[i] = panjangBerikut();
            if (geser > 0)
                s[i] = (moduloTiga(i >> geser) << geser)
                        | (i & ((1 << geser) - 1));
            else if (geser == 0) s[i] = moduloTiga(i);
            else s[i] = i;
        }
        return new Vlc(p, s);
    }

    private static Vlc vlcCbp() {
        int[] p = new int[16];
        for (int i = 0; i < 16; i++) p[i] = panjangBerikut();
        return new Vlc(p, KODE_CBP.clone());
    }

    private static int[] ambilKecil(int jumlah) {
        int[] hasil = new int[jumlah];
        for (int i = 0; i < jumlah; i++)
            hasil[i] = dataKecil[posisiKecil++] & 0xFF;
        return hasil;
    }

    /** Pasangan (simbol,panjang) dari data kecil. */
    private static Vlc vlcPasangan(int jumlah) {
        int[] p = new int[jumlah], s = new int[jumlah];
        for (int i = 0; i < jumlah; i++) {
            s[i] = dataKecil[posisiKecil++] & 0xFF;
            p[i] = dataKecil[posisiKecil++] & 0xFF;
        }
        return new Vlc(p, s, true);
    }
}
