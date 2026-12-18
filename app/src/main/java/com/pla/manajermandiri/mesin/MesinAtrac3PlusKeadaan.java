package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Base64;

/**
 * Keadaan dan pembantu bit/Huffman dekoder ATRAC3+
 * tulisan sendiri. Satu satuan kanal berisi satu kanal
 * mono atau dua kanal stereo bersama; riwayat bentuk
 * jendela, gain, nada, tumpang-tindih IMDCT, dan IPQF
 * disimpan per satuan supaya bingkai berikutnya
 * menyambung persis.
 */
final class MesinAtrac3PlusKeadaan {
    private MesinAtrac3PlusKeadaan() {}

    static final int[] POS_SPEKTRUM = {
            0, 16, 32, 48, 64, 80, 96, 112, 128, 160, 192,
            224, 256, 288, 320, 352, 384, 448, 512, 576,
            640, 704, 768, 896, 1024, 1152, 1280, 1408,
            1536, 1664, 1792, 1920, 2048};
    static final int[] SUBBAND_KE_QU = {
            0, 8, 12, 16, 18, 20, 22, 23, 24, 25, 26, 27,
            28, 29, 30, 31, 32};
    static final int[] GRUP_DAYA_SUBBAND = {
            0, 1, 1, 2, 2, 2, 3, 3, 3, 3, 3, 4, 4, 4, 4, 4};

    private static final byte[] TABEL = Base64.getDecoder()
            .decode(MesinAtrac3PlusTabel.DATA);
    private static final float[] TABEL_FLOAT = bacaFloat();

    static int tabel(int pos) {
        return TABEL[pos] & 0xFF;
    }

    static int tabelBertanda(int pos) {
        return TABEL[pos];
    }

    static float derau(int i) {
        return TABEL_FLOAT[i & 1023];
    }

    static float ipqf(int separuh, int t, int i) {
        return TABEL_FLOAT[1024 + separuh * 192 + t * 16 + i];
    }

    private static float[] bacaFloat() {
        byte[] b = Base64.getDecoder()
                .decode(MesinAtrac3PlusTabel.DATA_FLOAT);
        float[] f = new float[b.length / 4];
        for (int i = 0; i < f.length; i++) {
            int v = ((b[i * 4] & 0xFF) << 24)
                    | ((b[i * 4 + 1] & 0xFF) << 16)
                    | ((b[i * 4 + 2] & 0xFF) << 8)
                    | (b[i * 4 + 3] & 0xFF);
            f[i] = Float.intBitsToFloat(v);
        }
        return f;
    }

    /** Pembaca bit MSB satu paket ATRAC3+. */
    static final class Bit {
        final byte[] data;
        int pos;

        Bit(byte[] data) { this.data = data; }

        int sisa() { return data.length * 8 - pos; }

        int ambil(int n) throws IOException {
            if (n == 0) return 0;
            if (pos + n > data.length * 8)
                throw new IOException("Paket ATRAC3+ terpotong");
            int v = 0;
            for (int i = 0; i < n; i++) {
                v = (v << 1)
                        | ((data[pos >> 3] >> (7 - (pos & 7))) & 1);
                pos++;
            }
            return v;
        }

        int ambil1() throws IOException { return ambil(1); }
    }

    /**
     * Huffman kanonik format: tabel deskriptor berisi
     * jumlah kode untuk panjang 1..12, simbol menyusul
     * dalam urutan panjang kode yang sama.
     */
    static final class Huffman {
        final int[] jumlah = new int[13];
        final int[] kodeAwal = new int[13];
        final int[] indeksAwal = new int[13];
        final int[] simbol;

        Huffman(int cbPos, int xlatPos) {
            int total = 0;
            for (int len = 1; len <= 12; len++) {
                jumlah[len] = tabel(cbPos + len - 1);
                indeksAwal[len] = total;
                total += jumlah[len];
            }
            simbol = new int[total];
            for (int i = 0; i < total; i++)
                simbol[i] = tabel(xlatPos + i);
            int kode = 0;
            for (int len = 1; len <= 12; len++) {
                kodeAwal[len] = kode;
                kode = (kode + jumlah[len]) << 1;
            }
        }

        int dekode(Bit bit) throws IOException {
            int kode = 0;
            for (int len = 1; len <= 12; len++) {
                kode = (kode << 1) | bit.ambil1();
                int selisih = kode - kodeAwal[len];
                if (selisih >= 0 && selisih < jumlah[len])
                    return simbol[indeksAwal[len] + selisih];
            }
            throw new IOException("Kode Huffman ATRAC3+ tidak sah");
        }
    }

    static final Huffman[] HUFF_WL = new Huffman[4];
    static final Huffman[] HUFF_CT = new Huffman[4];
    static final Huffman[] HUFF_SF = new Huffman[8];
    static final Huffman[] HUFF_SPEC = new Huffman[112];
    static final Huffman[] HUFF_GAIN = new Huffman[11];
    static final Huffman[] HUFF_NADA = new Huffman[7];

    static {
        int xlat = MesinAtrac3PlusTabel.WL_CT_XLAT;
        for (int i = 0; i < 4; i++) {
            HUFF_WL[i] = new Huffman(
                    MesinAtrac3PlusTabel.WL_CB + i * 12, xlat);
            xlat += HUFF_WL[i].simbol.length;
            HUFF_CT[i] = new Huffman(
                    MesinAtrac3PlusTabel.CT_CB + i * 12, xlat);
            xlat += HUFF_CT[i].simbol.length;
        }
        xlat = MesinAtrac3PlusTabel.SF_XLAT;
        for (int i = 0; i < 8; i++) {
            HUFF_SF[i] = new Huffman(
                    MesinAtrac3PlusTabel.SF_CB + i * 12, xlat);
            xlat += HUFF_SF[i].simbol.length;
        }
        xlat = MesinAtrac3PlusTabel.SPEC_XLAT;
        for (int i = 0; i < 112; i++) {
            int pertama = tabelBertanda(
                    MesinAtrac3PlusTabel.SPEC_CB + i * 12);
            if (pertama < 0) {
                HUFF_SPEC[i] = HUFF_SPEC[-pertama];
            } else {
                HUFF_SPEC[i] = new Huffman(
                        MesinAtrac3PlusTabel.SPEC_CB + i * 12,
                        xlat);
                xlat += HUFF_SPEC[i].simbol.length;
            }
        }
        xlat = MesinAtrac3PlusTabel.GAIN_XLAT;
        for (int i = 0; i < 11; i++) {
            HUFF_GAIN[i] = new Huffman(
                    MesinAtrac3PlusTabel.GAIN_CB + i * 12, xlat);
            xlat += HUFF_GAIN[i].simbol.length;
        }
        xlat = MesinAtrac3PlusTabel.NADA_XLAT;
        for (int i = 0; i < 7; i++) {
            HUFF_NADA[i] = new Huffman(
                    MesinAtrac3PlusTabel.NADA_CB + i * 12, xlat);
            xlat += HUFF_NADA[i].simbol.length;
        }
    }

    static int tandaLebar(int v, int bit) {
        return v >= (1 << (bit - 1)) ? v - (1 << bit) : v;
    }

    static int log2(int v) {
        int n = 0;
        while ((v >>= 1) != 0) n++;
        return n;
    }

    /** Titik kontrol gain satu subband. */
    static final class Gain {
        int jumlah;
        final int[] tingkat = new int[7];
        final int[] lokasi = new int[7];

        void salinDari(Gain lain) {
            jumlah = lain.jumlah;
            System.arraycopy(lain.tingkat, 0, tingkat, 0, 7);
            System.arraycopy(lain.lokasi, 0, lokasi, 0, 7);
        }

        void kosongkan() { jumlah = 0; }
    }

    /** Amplop sekelompok nada GHA satu subband. */
    static final class Amplop {
        boolean adaAwal;
        boolean adaAkhir;
        int awal;
        int akhir;

        void salinDari(Amplop lain) {
            adaAwal = lain.adaAwal;
            adaAkhir = lain.adaAkhir;
            awal = lain.awal;
            akhir = lain.akhir;
        }

        void kosongkan() {
            adaAwal = adaAkhir = false;
            awal = akhir = 0;
        }
    }

    /** Kelompok nada GHA satu subband. */
    static final class GrupNada {
        final Amplop tertunda = new Amplop();
        final Amplop kini = new Amplop();
        int jumlah;
        int indeksAwal;

        void salinDari(GrupNada lain) {
            tertunda.salinDari(lain.tertunda);
            kini.salinDari(lain.kini);
            jumlah = lain.jumlah;
            indeksAwal = lain.indeksAwal;
        }

        void kosongkan() {
            tertunda.kosongkan();
            kini.kosongkan();
            jumlah = 0;
            indeksAwal = 0;
        }
    }

    /** Satu nada sinus GHA. */
    static final class Nada {
        int frekuensi;
        int amplitudo;
        int fase;
    }

    /** Parameter nada bersama satu satuan kanal. */
    static final class Gelombang {
        boolean ada;
        boolean modeAmplitudo;
        int jumlahBand;
        final int[] berbagi = new int[16];
        final int[] master = new int[16];
        final int[] balikFase = new int[16];
        int indeks;
        final Nada[] nada = new Nada[48];

        Gelombang() {
            for (int i = 0; i < nada.length; i++)
                nada[i] = new Nada();
        }
    }

    /** Keadaan satu kanal dalam satuan. */
    static final class Kanal {
        final int nomor;
        int jumlahTerkode;
        int modeIsi;
        int titikBelah;
        int jenisTabel;
        final int[] panjangKata = new int[32];
        final int[] indeksSf = new int[32];
        final int[] indeksTabel = new int[32];
        final int[] spektrum = new int[2048];
        final int[] tingkatDaya = new int[5];
        final int[][] bentukJendela = new int[2][16];
        int jendelaKini;
        final Gain[][] gain = new Gain[2][16];
        int gainKini;
        int jumlahSubbandGain;
        final GrupNada[][] grupNada = new GrupNada[2][16];
        int nadaKini;
        final float[][] ipqf1 = new float[24][8];
        final float[][] ipqf2 = new float[24][8];
        int ipqfPos;

        Kanal(int nomor) {
            this.nomor = nomor;
            for (int i = 0; i < 2; i++)
                for (int sb = 0; sb < 16; sb++) {
                    gain[i][sb] = new Gain();
                    grupNada[i][sb] = new GrupNada();
                }
        }

        int[] jendela() { return bentukJendela[jendelaKini]; }
        int[] jendelaLalu() {
            return bentukJendela[1 - jendelaKini];
        }
        Gain[] gainKini() { return gain[gainKini]; }
        Gain[] gainLalu() { return gain[1 - gainKini]; }
        GrupNada[] nadaKini() { return grupNada[nadaKini]; }
        GrupNada[] nadaLalu() { return grupNada[1 - nadaKini]; }
    }

    /** Satu satuan mono/stereo beserta riwayatnya. */
    static final class Satuan {
        int jenis;
        int jumlahQu;
        int jumlahSubband;
        int quTerpakai;
        int subbandTerkode;
        boolean bisu;
        boolean tabelPenuh;
        boolean adaDerau;
        int tingkatDerau;
        int tabelDerau;
        final int[] tukarKanal = new int[16];
        final int[] balikKoef = new int[16];
        final Kanal[] kanal = {new Kanal(0), new Kanal(1)};
        final Gelombang[] gelombang = {
                new Gelombang(), new Gelombang()};
        int gelombangKini;
        final float[][] sebelumnya = new float[2][2048];

        Gelombang gelombang() { return gelombang[gelombangKini]; }
        Gelombang gelombangLalu() {
            return gelombang[1 - gelombangKini];
        }
    }
}
