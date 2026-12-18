package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pembaca bit, peta Huffman, dan ics_info AAC tulisan sendiri.
 * Codebook-nya konstanta ISO/IEC 14496-3 di MesinAacTabel;
 * uraian kanal ada di MesinAacKanal, wadah di MesinAac.
 */
final class MesinAacBit {
    private MesinAacBit() {}

    /** Pembaca bit MSB-dulu untuk aliran AAC. */
    static final class Bit {
        final byte[] b;
        int p; // posisi bit

        Bit(byte[] b) { this.b = b; }

        int ambil(int n) throws IOException {
            if (p + n > b.length * 8)
                throw new IOException("Aliran AAC terpotong");
            int v = 0;
            for (int i = 0; i < n; i++) {
                v = (v << 1) | ((b[p >> 3] >> (7 - (p & 7))) & 1);
                p++;
            }
            return v;
        }

        int sisa() { return b.length * 8 - p; }
    }

    // Peta Huffman: kunci (panjang<<24)|kode -> indeks codebook.
    static final Map<Integer, Integer> PETA_SF = buatPeta(
            MesinAacTabel.KODE_SF, MesinAacTabel.BIT_SF);
    static final List<Map<Integer, Integer>> PETA_SPEKTRAL =
            new ArrayList<>();
    static {
        for (int i = 0; i < 11; i++)
            PETA_SPEKTRAL.add(buatPeta(MesinAacTabel.KODE_SPEKTRAL[i],
                    MesinAacTabel.BIT_SPEKTRAL[i]));
    }

    static Map<Integer, Integer> buatPeta(int[] kode, int[] bit) {
        Map<Integer, Integer> peta = new HashMap<>();
        for (int i = 0; i < kode.length; i++)
            peta.put((bit[i] << 24) | kode[i], i);
        return peta;
    }

    static int huffman(Bit br, Map<Integer, Integer> peta)
            throws IOException {
        int kode = 0;
        for (int panjang = 1; panjang <= 24; panjang++) {
            kode = (kode << 1) | br.ambil(1);
            Integer v = peta.get((panjang << 24) | kode);
            if (v != null) return v;
        }
        throw new IOException("Kode Huffman AAC tidak dikenal");
    }

    // Batas band prediktor Main per indeks laju (konstanta
    // spesifikasi): prediction_used hanya untuk band di bawahnya.
    static final int[] MAKS_BAND_PREDIKSI = {
            33, 33, 38, 40, 40, 40, 41, 41, 37, 37, 37, 34, 34};

    /** Info jendela bersama (ics_info) satu unsur kanal. */
    static final class Info {
        int urutan;      // 0 panjang, 1 mulai, 2 delapan pendek, 3 berhenti
        int bentuk;      // 0 sinus, 1 Kaiser-Bessel
        int maksSfb;
        int pengelompokan;
        int maskMs;      // khusus CPE bersama: 0, 1, atau 2
        int[][] msDipakai;
        // Prediktor Main / LTP (jendela panjang saja).
        boolean prediktorAda;
        int grupResetPrediktor;
        boolean[] prediksiDipakai = new boolean[64];
        boolean ltpAda;
        int ltpLag;
        int ltpKoef;
        boolean[] ltpDipakai = new boolean[64];

        Info salin() {
            Info i = new Info();
            i.urutan = urutan;
            i.bentuk = bentuk;
            i.maksSfb = maksSfb;
            i.pengelompokan = pengelompokan;
            i.maskMs = maskMs;
            i.msDipakai = msDipakai;
            i.prediktorAda = prediktorAda;
            i.grupResetPrediktor = grupResetPrediktor;
            i.prediksiDipakai = prediksiDipakai.clone();
            i.ltpAda = ltpAda;
            i.ltpLag = ltpLag;
            i.ltpKoef = ltpKoef;
            i.ltpDipakai = ltpDipakai.clone();
            return i;
        }
    }

    static Info bacaInfo(Bit br, int profil, int indeksLaju)
            throws IOException {
        Info info = new Info();
        br.ambil(1); // bit cadangan
        info.urutan = br.ambil(2);
        info.bentuk = br.ambil(1);
        if (info.urutan == 2) {
            info.maksSfb = br.ambil(4);
            info.pengelompokan = br.ambil(7);
        } else {
            info.maksSfb = br.ambil(6);
            info.prediktorAda = br.ambil(1) != 0;
            if (info.prediktorAda)
                bacaPrediktor(br, info, profil, indeksLaju);
        }
        return info;
    }

    /**
     * Data prediktor di ics_info: profil Main membawa
     * predictor_reset dan prediction_used per band, profil LTP
     * membawa bit hadir LTP lalu lag, koefisien, dan band yang
     * memakai prediksi jangka panjang. Profil LC tidak boleh
     * membawa prediktor.
     */
    private static void bacaPrediktor(Bit br, Info info, int profil,
                                      int indeksLaju)
            throws IOException {
        if (profil == 3) { // LTP
            if (br.ambil(1) != 0) bacaLtp(br, info);
        } else if (profil == 0) { // Main
            if (br.ambil(1) != 0) {
                info.grupResetPrediktor = br.ambil(5);
                if (info.grupResetPrediktor < 1
                        || info.grupResetPrediktor > 30)
                    throw new IOException("Grup reset prediktor "
                            + "AAC Main tidak sah: "
                            + info.grupResetPrediktor);
            }
            int n = Math.min(info.maksSfb,
                    MAKS_BAND_PREDIKSI[indeksLaju]);
            for (int i = 0; i < n; i++)
                info.prediksiDipakai[i] = br.ambil(1) != 0;
        } else if (profil == 1) {
            throw new IOException("Prediktor tidak diizinkan di "
                    + "AAC LC");
        }
        // Profil SSR: bit prediktor tidak membawa data tambahan
        // di sintaks GA; gain control-nya ditolak di MesinAacKanal.
    }

    /** Data LTP satu kanal (juga kanal kanan CPE bersama). */
    static void bacaLtp(Bit br, Info info) throws IOException {
        info.ltpAda = true;
        info.ltpLag = br.ambil(11);
        info.ltpKoef = br.ambil(3);
        int n = Math.min(info.maksSfb, 40);
        for (int i = 0; i < n; i++)
            info.ltpDipakai[i] = br.ambil(1) != 0;
    }

    static int[][] grupDari(Info info) {
        if (info.urutan != 2) return new int[][]{{0}};
        List<int[]> grup = new ArrayList<>();
        List<Integer> kini = new ArrayList<>();
        kini.add(0);
        for (int i = 0; i < 7; i++) {
            if ((info.pengelompokan & (1 << (6 - i))) != 0) {
                kini.add(i + 1);
            } else {
                grup.add(keArray(kini));
                kini = new ArrayList<>();
                kini.add(i + 1);
            }
        }
        grup.add(keArray(kini));
        return grup.toArray(new int[0][]);
    }

    private static int[] keArray(List<Integer> daftar) {
        int[] a = new int[daftar.size()];
        for (int i = 0; i < a.length; i++) a[i] = daftar.get(i);
        return a;
    }

}
