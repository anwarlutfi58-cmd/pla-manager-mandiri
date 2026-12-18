package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;

/**
 * Dekoder ATRAC3+ tulisan sendiri: bingkai 2048 sampel
 * berisi satuan kanal mono/stereo berurutan, diakhiri
 * penanda terminator. Mendukung susunan 1, 2, 3, 4, 6,
 * 7, dan 8 kanal sesuai definisi format; keluaran
 * dicampur turun ke stereo oleh MesinDekodePcm.
 */
final class MesinAtrac3Plus {
    private MesinAtrac3Plus() {}

    private static int[][] susunanKanal(int kanal)
            throws IOException {
        switch (kanal) {
            case 1: return new int[][]{{0}};
            case 2: return new int[][]{{1}};
            case 3: return new int[][]{{1}, {0}};
            case 4: return new int[][]{{1}, {0}, {0}};
            case 6: return new int[][]{{1}, {0}, {1}, {0}};
            case 7: return new int[][]{{1}, {0}, {1}, {0}, {0}};
            case 8: return new int[][]{{1}, {0}, {1}, {1}, {0}};
            default:
                throw new IOException("ATRAC3+ " + kanal
                        + " kanal tidak dikenal");
        }
    }

    private static int[] petaKanal(int kanal) {
        switch (kanal) {
            case 6: return new int[]{0, 1, 2, 4, 5, 3};
            case 7: return new int[]{0, 1, 2, 4, 5, 6, 3};
            case 8: return new int[]{0, 1, 2, 4, 5, 6, 7, 3};
            default:
                int[] peta = new int[kanal];
                for (int i = 0; i < kanal; i++) peta[i] = i;
                return peta;
        }
    }

    /**
     * Dekode paket-paket ATRAC3+ ukuran tetap.
     * data[mulai..mulai+panjang] adalah aliran paketnya.
     */
    static MesinDekodePcm.Hasil dekode(byte[] data, int mulai,
            int panjang, int kanal, int fs, int ukuranPaket,
            String format) throws IOException {
        if (ukuranPaket <= 0 || fs <= 0)
            throw new IOException("ATRAC3+ tanpa ukuran paket/"
                    + "laju yang dikenal");
        int[][] susunan = susunanKanal(kanal);
        int[] peta = petaKanal(kanal);
        MesinAtrac3PlusKeadaan.Satuan[] satuan =
                new MesinAtrac3PlusKeadaan.Satuan[susunan.length];
        for (int i = 0; i < satuan.length; i++)
            satuan[i] = new MesinAtrac3PlusKeadaan.Satuan();
        int bingkai = panjang / ukuranPaket;
        if (bingkai <= 0)
            throw new IOException("ATRAC3+ tanpa bingkai utuh");
        float[] antar = new float[bingkai * 2048 * kanal];
        float[][] keluarSatuan = new float[2][2048];
        for (int f = 0; f < bingkai; f++) {
            byte[] paket = Arrays.copyOfRange(data,
                    mulai + f * ukuranPaket,
                    mulai + (f + 1) * ukuranPaket);
            MesinAtrac3PlusKeadaan.Bit bit =
                    new MesinAtrac3PlusKeadaan.Bit(paket);
            if (bit.ambil1() != 0)
                throw new IOException("ATRAC3+ rusak: bit awal "
                        + "bingkai " + f + " bukan 0");
            int blok = 0;
            int kanalKeluar = 0;
            while (bit.sisa() >= 2) {
                int jenis = bit.ambil(2);
                if (jenis == 3) break;
                if (jenis == 2)
                    throw new IOException("ATRAC3+ satuan "
                            + "ekstensi belum punya dekoder "
                            + "sendiri di aplikasi ini");
                if (blok >= susunan.length
                        || susunan[blok][0] != jenis)
                    throw new IOException("ATRAC3+ rusak: satuan "
                            + "kanal tidak cocok susunan "
                            + kanal + " kanal");
                MesinAtrac3PlusKeadaan.Satuan s = satuan[blok];
                s.jenis = jenis;
                int jumlahKanal = jenis + 1;
                MesinAtrac3PlusUrai.urai(bit, s, jumlahKanal);
                MesinAtrac3PlusSintesis.rekonstruksi(s,
                        jumlahKanal, keluarSatuan);
                for (int i = 0; i < jumlahKanal; i++) {
                    int tujuan = peta[kanalKeluar + i];
                    for (int n = 0; n < 2048; n++)
                        antar[(f * 2048 + n) * kanal + tujuan] =
                                keluarSatuan[i][n];
                }
                blok++;
                kanalKeluar += jumlahKanal;
            }
            if (blok != susunan.length)
                throw new IOException("ATRAC3+ rusak: bingkai "
                        + f + " hanya berisi " + blok
                        + " satuan kanal");
        }
        return MesinDekodePcm.hasilStereo(antar, kanal, fs,
                format, 0);
    }
}
