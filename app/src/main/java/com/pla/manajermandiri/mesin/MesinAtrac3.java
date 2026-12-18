package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;

/**
 * Dekoder ATRAC3 tulisan sendiri: satuan bunyi per kanal,
 * komponen tonal, spektrum Huffman/CLC; sintesisnya di
 * MesinAtrac3Sintesis. Dipakai WAV tag 0x0270 dan OMA/AA3
 * codec 0; data RealMedia teracak juga bisa dibuka.
 * ATRAC3+ dan Advanced Lossless bukan codec ini.
 */
final class MesinAtrac3 {
    private MesinAtrac3() {}

    private static final int SAMPEL_PER_BINGKAI = 1024;
    private static final int[][][] PETA_HUFF = buatPetaHuff();

    private static int[][][] buatPetaHuff() {
        int[][][] peta = new int[MesinAtrac3Tabel.HUFF.length][9][256];
        for (int t = 0; t < peta.length; t++) {
            for (int i = 0; i < peta[t].length; i++)
                Arrays.fill(peta[t][i], Integer.MIN_VALUE);
            int berikut = 0;
            int panjangSebelumnya = 0;
            for (int[] e : MesinAtrac3Tabel.HUFF[t]) {
                if (e[1] > panjangSebelumnya) {
                    berikut <<= e[1] - panjangSebelumnya;
                    panjangSebelumnya = e[1];
                }
                peta[t][e[1]][berikut] = e[0] - 31;
                berikut++;
            }
        }
        return peta;
    }

    /** Pembaca bit MSB ATRAC3; lewat akhir dibaca nol. */
    private static final class Bit {
        private final byte[] data;
        private final int mulai;
        private final int panjang;
        private int posisiBit;

        Bit(byte[] data, int mulai, int panjang) {
            this.data = data;
            this.mulai = mulai;
            this.panjang = Math.max(0, panjang);
        }

        int ambil(int n) {
            int v = 0;
            for (int i = 0; i < n; i++) {
                int p = posisiBit++;
                int bit = 0;
                if (p < panjang * 8) {
                    int b = data[mulai + (p >> 3)] & 0xFF;
                    bit = (b >> (7 - (p & 7))) & 1;
                }
                v = (v << 1) | bit;
            }
            return v;
        }

        int ambilBertanda(int n) {
            if (n == 0) return 0;
            int v = ambil(n);
            return (v & (1 << (n - 1))) != 0 ? v - (1 << n) : v;
        }
    }

    static final class Gain {
        int jumlah;
        final int[] tingkat = new int[7];
        final int[] lokasi = new int[7];
    }

    static final class Komponen {
        int posisi;
        int jumlah;
        final float[] koef = new float[8];
    }

    private static final class Satuan {
        int bandBerkode;
        int jumlahKomponen;
        final float[] bingkaiSebelumnya =
                new float[SAMPEL_PER_BINGKAI];
        int tukarGain;
        final Komponen[] komponen = new Komponen[64];
        final Gain[][] gain = new Gain[2][4];
        final float[] spektrum = new float[SAMPEL_PER_BINGKAI];
        final float[] bufImdct = new float[512];
        final float[] tunda1 = new float[46];
        final float[] tunda2 = new float[46];
        final float[] tunda3 = new float[46];

        Satuan() {
            for (int i = 0; i < komponen.length; i++)
                komponen[i] = new Komponen();
            for (int i = 0; i < 2; i++)
                for (int j = 0; j < 4; j++)
                    gain[i][j] = new Gain();
        }
    }

    private static final class Keadaan {
        final Satuan[] satuan;
        final int[][] matriksSebelumnya;
        final int[][] matriksSekarang;
        final int[][] matriksBerikut;
        final int[][] tundaBobot;
        final float[] sementara = new float[1070];

        Keadaan(int kanal) {
            satuan = new Satuan[kanal];
            for (int i = 0; i < kanal; i++) satuan[i] = new Satuan();
            int pasangan = Math.max(1, kanal / 2);
            matriksSebelumnya = new int[pasangan][4];
            matriksSekarang = new int[pasangan][4];
            matriksBerikut = new int[pasangan][4];
            tundaBobot = new int[pasangan][6];
            for (int i = 0; i < pasangan; i++) {
                Arrays.fill(matriksSebelumnya[i], 3);
                Arrays.fill(matriksSekarang[i], 3);
                Arrays.fill(matriksBerikut[i], 3);
                tundaBobot[i][1] = 7;
                tundaBobot[i][3] = 7;
                tundaBobot[i][5] = 7;
            }
        }
    }

    /**
     * Dekode bingkai ATRAC3 berukuran tetap. blok adalah ukuran
     * satu bingkai semua kanal; jointStereo hanya untuk kanal
     * genap; teracak untuk muatan RealMedia atrc.
     */
    static MesinDekodePcm.Hasil dekode(byte[] data, int mulai,
                                       int panjang, int kanal,
                                       int fs, int blok,
                                       boolean jointStereo,
                                       boolean teracak,
                                       String format)
            throws IOException {
        if (kanal < 1 || kanal > 8 || fs <= 0 || blok <= 0
                || blok % kanal != 0)
            throw new IOException("ATRAC3 " + fs + " Hz, " + kanal
                    + " kanal, blok " + blok
                    + " byte tidak dikenal");
        if (jointStereo && (kanal & 1) != 0)
            throw new IOException("ATRAC3 joint-stereo dengan "
                    + kanal + " kanal tidak sah");
        int jumlahBingkai = panjang / blok;
        if (jumlahBingkai <= 0)
            throw new IOException("ATRAC3 " + fs
                    + " Hz tidak punya bingkai utuh");
        Keadaan keadaan = new Keadaan(kanal);
        float[] antar = new float[jumlahBingkai
                * SAMPEL_PER_BINGKAI * kanal];
        float[][] keluar = new float[kanal][SAMPEL_PER_BINGKAI];
        byte[] bingkai = new byte[blok];
        for (int f = 0; f < jumlahBingkai; f++) {
            System.arraycopy(data, mulai + f * blok, bingkai, 0,
                    blok);
            if (teracak) bukaAcakan(bingkai);
            dekodeBingkai(keadaan, bingkai, kanal, blok,
                    jointStereo, keluar);
            for (int i = 0; i < SAMPEL_PER_BINGKAI; i++)
                for (int c = 0; c < kanal; c++)
                    antar[(f * SAMPEL_PER_BINGKAI + i) * kanal + c]
                            = MesinDekodePcm.jepit(keluar[c][i]);
        }
        return MesinDekodePcm.hasilStereo(antar, kanal, fs,
                format, 0);
    }

    private static void bukaAcakan(byte[] b) {
        int[] kunci = {0x53, 0x7F, 0x61, 0x03};
        for (int i = 0; i < b.length; i++)
            b[i] ^= (byte) kunci[i & 3];
    }

    private static void dekodeBingkai(Keadaan keadaan,
                                      byte[] data, int kanal,
                                      int blok,
                                      boolean jointStereo,
                                      float[][] keluar)
            throws IOException {
        if (jointStereo) {
            int blokPasangan = blok / kanal * 2;
            for (int ch = 0; ch < kanal; ch += 2) {
                int pasangan = ch / 2;
                int awal = pasangan * blokPasangan;
                Bit bit = new Bit(data, awal, blokPasangan);
                dekodeSatuan(bit, keadaan.satuan[ch],
                        keluar[ch], ch, true);
                byte[] terbalik = new byte[blokPasangan];
                for (int i = 0; i < blokPasangan; i++)
                    terbalik[i] = data[awal + blokPasangan - 1 - i];
                int p = 0;
                for (int i = 4; p < terbalik.length
                        && (terbalik[p] & 0xFF) == 0xF8; i++, p++) {
                    if (i >= blokPasangan)
                        throw new IOException(
                                "ATRAC3 joint-stereo rusak: "
                                        + "sinkronisasi kedua hilang");
                }
                Bit bit2 = new Bit(terbalik, p,
                        terbalik.length - p);
                System.arraycopy(keadaan.tundaBobot[pasangan], 2,
                        keadaan.tundaBobot[pasangan], 0, 4);
                keadaan.tundaBobot[pasangan][4] = bit2.ambil(1);
                keadaan.tundaBobot[pasangan][5] = bit2.ambil(3);
                for (int i = 0; i < 4; i++) {
                    keadaan.matriksSebelumnya[pasangan][i]
                            = keadaan.matriksSekarang[pasangan][i];
                    keadaan.matriksSekarang[pasangan][i]
                            = keadaan.matriksBerikut[pasangan][i];
                    keadaan.matriksBerikut[pasangan][i]
                            = bit2.ambil(2);
                }
                dekodeSatuan(bit2, keadaan.satuan[ch + 1],
                        keluar[ch + 1], ch + 1, true);
                MesinAtrac3Sintesis.matriksBalik(keluar[ch], keluar[ch + 1],
                        keadaan.matriksSebelumnya[pasangan],
                        keadaan.matriksSekarang[pasangan]);
                MesinAtrac3Sintesis.bobotKanal(keluar[ch], keluar[ch + 1],
                        keadaan.tundaBobot[pasangan]);
            }
        } else {
            int blokKanal = blok / kanal;
            for (int ch = 0; ch < kanal; ch++) {
                Bit bit = new Bit(data, ch * blokKanal, blokKanal);
                dekodeSatuan(bit, keadaan.satuan[ch],
                        keluar[ch], ch, false);
            }
        }
        for (int ch = 0; ch < kanal; ch++) {
            float[] p = keluar[ch];
            MesinAtrac3Sintesis.iqmf(p, 0, p, 256, 256, p, 0,
                    keadaan.satuan[ch].tunda1, keadaan.sementara);
            MesinAtrac3Sintesis.iqmf(p, 768, p, 512, 256, p, 512,
                    keadaan.satuan[ch].tunda2, keadaan.sementara);
            MesinAtrac3Sintesis.iqmf(p, 0, p, 512, 512, p, 0,
                    keadaan.satuan[ch].tunda3, keadaan.sementara);
        }
    }

    private static void dekodeSatuan(Bit bit, Satuan satuan,
                                     float[] keluar,
                                     int nomorKanal,
                                     boolean jointStereo)
            throws IOException {
        if (jointStereo && (nomorKanal & 1) != 0) {
            if (bit.ambil(2) != 3)
                throw new IOException("ATRAC3 rusak: id satuan "
                        + "mono joint-stereo bukan 3");
        } else if (bit.ambil(6) != 0x28) {
            throw new IOException("ATRAC3 rusak: id satuan "
                    + "bukan 0x28");
        }
        satuan.bandBerkode = bit.ambil(2);
        Gain[] gainLama = satuan.gain[satuan.tukarGain];
        Gain[] gainBaru = satuan.gain[1 - satuan.tukarGain];
        bacaGain(bit, gainBaru, satuan.bandBerkode);
        satuan.jumlahKomponen = bacaKomponenTonal(bit,
                satuan.komponen, satuan.bandBerkode);
        int subband = bacaSpektrum(bit, satuan.spektrum);
        int tonalTerakhir = MesinAtrac3Sintesis.tambahKomponenTonal(satuan.spektrum,
                satuan.jumlahKomponen, satuan.komponen);
        int bandDipakai = (MesinAtrac3Tabel.SUBBAND[subband + 1]
                - 1) >> 8;
        if (tonalTerakhir >= 0)
            bandDipakai = Math.max((tonalTerakhir + 256) >> 8,
                    bandDipakai);
        for (int band = 0; band < 4; band++) {
            if (band <= bandDipakai) {
                MesinAtrac3Sintesis.imlt(satuan.spektrum, band * 256,
                        satuan.bufImdct, (band & 1) != 0);
            } else {
                Arrays.fill(satuan.bufImdct, 0);
            }
            MesinAtrac3Sintesis.kompensasiGain(satuan.bufImdct,
                    satuan.bingkaiSebelumnya, band * 256,
                    gainLama[band], gainBaru[band], keluar,
                    band * 256);
        }
        satuan.tukarGain ^= 1;
    }

    private static void bacaGain(Bit bit, Gain[] blok,
                                 int bandBerkode)
            throws IOException {
        for (int b = 0; b <= bandBerkode; b++) {
            Gain g = blok[b];
            g.jumlah = bit.ambil(3);
            for (int j = 0; j < g.jumlah; j++) {
                g.tingkat[j] = bit.ambil(4);
                g.lokasi[j] = bit.ambil(5);
                if (j > 0 && g.lokasi[j] <= g.lokasi[j - 1])
                    throw new IOException("ATRAC3 rusak: lokasi "
                            + "gain tidak naik");
            }
        }
        for (int b = bandBerkode + 1; b < 4; b++)
            blok[b].jumlah = 0;
    }

    private static int bacaKomponenTonal(Bit bit,
                                         Komponen[] komponen,
                                         int bandBerkode)
            throws IOException {
        int jumlahKelompok = bit.ambil(5);
        if (jumlahKelompok == 0) return 0;
        int pemilihMode = bit.ambil(2);
        if (pemilihMode == 2)
            throw new IOException("ATRAC3 rusak: mode komponen "
                    + "tonal 2 tidak sah");
        int mode = pemilihMode & 1;
        int hitung = 0;
        int[] benderaBand = new int[4];
        int[] mantissa = new int[8];
        for (int i = 0; i < jumlahKelompok; i++) {
            for (int b = 0; b <= bandBerkode; b++)
                benderaBand[b] = bit.ambil(1);
            int nilaiPerKomponen = bit.ambil(3);
            int indeksLangkah = bit.ambil(3);
            if (indeksLangkah <= 1)
                throw new IOException("ATRAC3 rusak: langkah "
                        + "kuantisasi tonal tidak sah");
            if (pemilihMode == 3) mode = bit.ambil(1);
            for (int b = 0; b < (bandBerkode + 1) * 4; b++) {
                if (benderaBand[b >> 2] == 0) continue;
                int berkode = bit.ambil(3);
                for (int c = 0; c < berkode; c++) {
                    int indeksSkala = bit.ambil(6);
                    if (hitung >= komponen.length)
                        throw new IOException("ATRAC3 rusak: "
                                + "komponen tonal terlalu banyak");
                    Komponen cmp = komponen[hitung];
                    cmp.posisi = b * 64 + bit.ambil(6);
                    int nilai = Math.min(
                            SAMPEL_PER_BINGKAI - cmp.posisi,
                            nilaiPerKomponen + 1);
                    double skala = MesinAtrac3Tabel
                            .FAKTOR_SKALA[indeksSkala]
                            * MesinAtrac3Tabel
                            .BALIK_KUANTISASI[indeksLangkah];
                    bacaMantissa(bit, indeksLangkah, mode,
                            mantissa, nilai);
                    cmp.jumlah = nilai;
                    for (int m = 0; m < nilai; m++)
                        cmp.koef[m] = (float) (mantissa[m]
                                * skala);
                    hitung++;
                }
            }
        }
        return hitung;
    }

    private static int bacaSpektrum(Bit bit, float[] keluar) {
        int jumlahSubband = bit.ambil(5);
        int mode = bit.ambil(1);
        int[] pemilih = new int[32];
        int[] indeksSkala = new int[32];
        for (int i = 0; i <= jumlahSubband && i < pemilih.length;
                i++)
            pemilih[i] = bit.ambil(3);
        for (int i = 0; i <= jumlahSubband && i < pemilih.length;
                i++)
            if (pemilih[i] != 0) indeksSkala[i] = bit.ambil(6);
        int[] mantissa = new int[128];
        int batas = Math.min(jumlahSubband, 31);
        for (int i = 0; i <= batas; i++) {
            int awal = MesinAtrac3Tabel.SUBBAND[i];
            int akhir = MesinAtrac3Tabel.SUBBAND[i + 1];
            if (pemilih[i] != 0) {
                bacaMantissa(bit, pemilih[i], mode, mantissa,
                        akhir - awal);
                double skala = MesinAtrac3Tabel
                        .FAKTOR_SKALA[indeksSkala[i]]
                        * MesinAtrac3Tabel
                        .BALIK_KUANTISASI[pemilih[i]];
                for (int j = awal; j < akhir; j++)
                    keluar[j] = (float) (mantissa[j - awal]
                            * skala);
            } else {
                Arrays.fill(keluar, awal, akhir, 0);
            }
        }
        int awalKosong = MesinAtrac3Tabel.SUBBAND[batas + 1];
        Arrays.fill(keluar, awalKosong, keluar.length, 0);
        return jumlahSubband;
    }

    private static void bacaMantissa(Bit bit, int pemilih,
                                     int modeClc, int[] keluar,
                                     int jumlah) {
        int kode = jumlah;
        if (pemilih == 1) kode /= 2;
        if (modeClc != 0) {
            int bitPanjang = MesinAtrac3Tabel.PANJANG_CLC[pemilih];
            if (pemilih > 1) {
                for (int i = 0; i < kode; i++)
                    keluar[i] = bit.ambilBertanda(bitPanjang);
            } else {
                for (int i = 0; i < kode; i++) {
                    int v = bit.ambil(bitPanjang);
                    keluar[i * 2] = MesinAtrac3Tabel
                            .MANTISSA_CLC[v >> 2];
                    keluar[i * 2 + 1] = MesinAtrac3Tabel
                            .MANTISSA_CLC[v & 3];
                }
            }
        } else if (pemilih != 1) {
            for (int i = 0; i < kode; i++)
                keluar[i] = bacaHuffman(bit, pemilih - 1);
        } else {
            for (int i = 0; i < kode; i++) {
                int simbol = bacaHuffman(bit, 0);
                keluar[i * 2] = MesinAtrac3Tabel
                        .MANTISSA_VLC[simbol * 2];
                keluar[i * 2 + 1] = MesinAtrac3Tabel
                        .MANTISSA_VLC[simbol * 2 + 1];
            }
        }
    }

    private static int bacaHuffman(Bit bit, int tabel) {
        int kode = 0;
        for (int panjang = 1; panjang <= 8; panjang++) {
            kode = (kode << 1) | bit.ambil(1);
            int hasil = PETA_HUFF[tabel][panjang][kode];
            if (hasil != Integer.MIN_VALUE) return hasil;
        }
        return 0;
    }

}
