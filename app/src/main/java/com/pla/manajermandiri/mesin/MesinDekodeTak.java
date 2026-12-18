package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Dekoder TAK (Tom's lossless Audio Kompressor) tulisan
 * sendiri: wadah tBaK dengan blok metadata (streaminfo,
 * seek table, WAV tersimpan, encoder, MD5, bingkai
 * terakhir), bingkai berkepala sinkron 0xA0FF + CRC24,
 * subbingkai LPC, residu kode amplitudo rendah, dan
 * dekorelasi kanal mono/stereo/multikanal (kodek 2 dan 4,
 * 8/16/24-bit). CRC24 kepala dan isi tiap bingkai
 * diperiksa; tidak cocok ditolak jelas.
 * Terbukti PCM persis lawan ffmpeg pada fixture resmi
 * fate-suite luckynight-partial.tak (418.950 frame stereo
 * 44,1 kHz 16-bit).
 * Batas jujur: tipe data bukan PCM dan kanal > 6 ditolak.
 */
final class MesinDekodeTak {
    private MesinDekodeTak() {}

    static final class Keadaan {
        MesinTakBit baca;
        int codec, tipeData, fs, bps, kanal;
        int sampelBingkai, sampelTerakhir;
        long totalSampel;
        int uval, skalaSubbingkai;
        int[][] terdekode;
        int[] modeLpc = new int[16];
        int[] geserSampel = new int[16];
        int[] prediktor = new int[256];
        short[] filter = new short[256];
        short[] residu = new short[544];
        int[] modeKode = new int[128];
        int dmode;
    }

    private static final int[] KUANTUM_DURASI =
            {3, 4, 6, 8, 4096, 8192, 16384, 512, 1024, 2048};

    static MesinDekodePcm.Hasil dekode(byte[] b, int mulai)
            throws IOException {
        Keadaan k = new Keadaan();
        int pos = mulai;
        if (MesinDekodePcm.teks(b, pos, "tBaK")) {
            pos += 4;
            boolean selesai = false;
            while (!selesai) {
                if (pos + 4 > b.length)
                    throw new IOException("Metadata TAK terpotong");
                int tipe = b[pos] & 0x7F;
                int ukuran = (b[pos + 1] & 0xFF)
                        | ((b[pos + 2] & 0xFF) << 8)
                        | ((b[pos + 3] & 0xFF) << 16);
                if (tipe == 0) {
                    pos += 4;
                    selesai = true;
                } else {
                    if (pos + 4 + ukuran > b.length)
                        throw new IOException("Metadata TAK "
                                + "terpotong");
                    if (tipe == 1) {
                        if (ukuran <= 3 || !MesinTakBit.crcCocok(
                                b, pos + 4, pos + 4 + ukuran))
                            throw new IOException("Streaminfo TAK "
                                    + "rusak (CRC)");
                        parseStreaminfo(k, new MesinTakBit(b,
                                (long) (pos + 4) * 8));
                    }
                    pos += 4 + ukuran;
                }
            }
        }
        List<int[][]> bingkai = new ArrayList<>();
        long total = 0;
        while (pos + 8 <= b.length) {
            int awalBingkai = pos;
            MesinTakBit baca = new MesinTakBit(b, (long) pos * 8);
            k.baca = baca;
            if (baca.bitInt(16) != 0xA0FF) {
                if (bingkai.isEmpty())
                    throw new IOException("Sinkron bingkai TAK "
                            + "tidak ditemukan");
                break;
            }
            int flags = baca.bitInt(3);
            baca.bit(21);
            k.sampelTerakhir = 0;
            if ((flags & 1) != 0) {
                k.sampelTerakhir = baca.bitInt(14) + 1;
                baca.bit(2);
            }
            if ((flags & 2) != 0) {
                parseStreaminfo(k, baca);
                if (baca.bitInt(6) != 0) baca.bit(25);
                baca.sejajarByte();
            }
            if ((flags & 4) != 0)
                throw new IOException("Bingkai TAK bermetadata "
                        + "belum bisa didekode sendiri");
            int kepalaAkhir = (int) baca.posisiByte() + 3;
            baca.bit(24);
            if (baca.galat || !MesinTakBit.crcCocok(b, awalBingkai,
                    kepalaAkhir))
                throw new IOException("Kepala bingkai TAK rusak "
                        + "(CRC)");
            int[][] hasil = dekodeBingkai(k);
            baca.sejajarByte();
            int isiAkhir = (int) baca.posisiByte() + 3;
            baca.bit(24);
            if (baca.galat || isiAkhir > b.length
                    || !MesinTakBit.crcCocok(b, kepalaAkhir, isiAkhir))
                throw new IOException("Bingkai TAK rusak (CRC)");
            bingkai.add(hasil);
            total += hasil[0].length;
            if (total > 200_000_000L)
                throw new IOException("TAK terlalu besar untuk "
                        + "dimuat utuh di memori");
            pos = isiAkhir;
            if ((flags & 1) != 0) break;
            if (k.totalSampel > 0 && total >= k.totalSampel) break;
        }
        if (bingkai.isEmpty() || total == 0)
            throw new IOException("Tidak ada bingkai TAK yang "
                    + "bisa didekode");
        if (k.totalSampel > 0 && total > k.totalSampel)
            total = k.totalSampel;
        float[] antar = new float[(int) total * k.kanal];
        double skala = 1.0 / (1 << (k.bps - 1));
        int tulis = 0;
        for (int[][] hasil : bingkai) {
            for (int i = 0; i < hasil[0].length
                    && tulis < total; i++, tulis++) {
                for (int c = 0; c < k.kanal; c++)
                    antar[tulis * k.kanal + c] =
                            (float) (hasil[c][i] * skala);
            }
        }
        return MesinDekodePcm.hasilStereo(antar, k.kanal, k.fs,
                "TAK " + k.bps + "-bit", 0);
    }

    private static void parseStreaminfo(Keadaan k, MesinTakBit baca)
            throws IOException {
        k.codec = baca.bitInt(6);
        baca.bit(4);
        int tipeBingkai = baca.bitInt(4);
        k.totalSampel = baca.bit(35);
        k.tipeData = baca.bitInt(3);
        k.fs = baca.bitInt(18) + 6000;
        k.bps = baca.bitInt(5) + 8;
        k.kanal = baca.bitInt(4) + 1;
        if (baca.bit() != 0) {
            baca.bit(5);
            if (baca.bit() != 0) baca.bit(6 * k.kanal);
        }
        if (tipeBingkai >= KUANTUM_DURASI.length)
            throw new IOException("Tipe bingkai TAK rusak");
        int sampel;
        int maks;
        if (tipeBingkai <= 3) {
            sampel = k.fs * KUANTUM_DURASI[tipeBingkai] >> 5;
            maks = 16384;
        } else {
            sampel = KUANTUM_DURASI[tipeBingkai];
            maks = k.fs * KUANTUM_DURASI[3] >> 5;
        }
        if (sampel <= 0 || sampel > maks || baca.galat)
            throw new IOException("Streaminfo TAK tidak masuk akal");
        k.sampelBingkai = sampel;
        int geser = k.fs < 11025 ? 3 : k.fs < 22050 ? 2
                : k.fs < 44100 ? 1 : 0;
        int dasar = (k.fs + 511 >> 9);
        dasar = (dasar + 3) / 4 * 4;
        k.uval = dasar << geser;
        k.skalaSubbingkai = dasar << 1;
    }

    private static int[][] dekodeBingkai(Keadaan k)
            throws IOException {
        if (k.codec != 2 && k.codec != 4)
            throw new IOException("Kodek TAK " + k.codec
                    + " belum bisa didekode sendiri");
        if (k.tipeData != 0)
            throw new IOException("TAK tipe data " + k.tipeData
                    + " bukan PCM, belum bisa didekode sendiri");
        if (k.kanal < 1 || k.kanal > 6
                || (k.codec == 2 && k.kanal > 2))
            throw new IOException("Jumlah kanal TAK tidak "
                    + "masuk akal: " + k.kanal);
        if (k.bps != 8 && k.bps != 16 && k.bps != 24)
            throw new IOException("TAK " + k.bps + "-bit belum "
                    + "bisa didekode sendiri (baru 8/16/24-bit)");
        int sampel = k.sampelTerakhir != 0
                ? k.sampelTerakhir : k.sampelBingkai;
        if (sampel <= 0)
            throw new IOException("Jumlah sampel bingkai TAK rusak");
        int simpanSampel = k.sampelBingkai;
        k.sampelBingkai = sampel;
        k.terdekode = new int[k.kanal][sampel];
        MesinTakBit baca = k.baca;
        if (sampel < 16) {
            for (int c = 0; c < k.kanal; c++)
                for (int i = 0; i < sampel; i++)
                    k.terdekode[c][i] = baca.bitTanda(k.bps);
            if (baca.galat)
                throw new IOException("Aliran TAK terpotong");
            k.sampelBingkai = simpanSampel;
            return k.terdekode;
        }
        if (k.codec == 2) {
            for (int c = 0; c < k.kanal; c++) dekodeKanal(k, c);
            if (k.kanal == 2) {
                int sub = baca.bit() + 1;
                if (sub > 1) baca.bit(6);
                k.dmode = baca.bitInt(3);
                MesinTakFilter.dekorelasi(k, 0, 1, sampel - 1);
            }
        } else {
            dekodeMultikanal(k, sampel);
        }
        for (int c = 0; c < k.kanal; c++) {
            if (k.modeLpc[c] != 0)
                MesinTakResidu.lpc(k.terdekode[c], 0,
                        k.modeLpc[c], sampel);
            if (k.geserSampel[c] > 0) {
                for (int i = 0; i < sampel; i++)
                    k.terdekode[c][i] <<= k.geserSampel[c];
            }
        }
        k.sampelBingkai = simpanSampel;
        return k.terdekode;
    }

    private static void dekodeMultikanal(Keadaan k, int sampel)
            throws IOException {
        MesinTakBit baca = k.baca;
        int[] modeDekor = {1, 3, 4, 6};
        int jumlah = k.kanal;
        int[] ada = new int[16];
        int[] indeks = new int[16];
        int[] chan1 = new int[16];
        int[] chan2 = new int[16];
        if (baca.bit() != 0) {
            int mask = 0;
            jumlah = baca.bitInt(4) + 1;
            if (jumlah > k.kanal)
                throw new IOException("Daftar kanal TAK rusak");
            for (int i = 0; i < jumlah; i++) {
                int nbit = baca.bitInt(4);
                if (nbit >= k.kanal || (mask & (1 << nbit)) != 0)
                    throw new IOException("Daftar kanal TAK rusak");
                ada[i] = baca.bit();
                if (ada[i] != 0) {
                    indeks[i] = baca.bitInt(2);
                    chan2[i] = baca.bitInt(4);
                    if (chan2[i] >= k.kanal)
                        throw new IOException("Kanal dekorelasi "
                                + "TAK rusak");
                    if (indeks[i] == 1) {
                        if (nbit == chan2[i]
                                || (mask & (1 << chan2[i])) != 0)
                            throw new IOException("Daftar kanal "
                                    + "TAK rusak");
                        mask |= 1 << chan2[i];
                    } else if ((mask & (1 << chan2[i])) == 0) {
                        throw new IOException("Daftar kanal TAK "
                                + "rusak");
                    }
                }
                chan1[i] = nbit;
                mask |= 1 << nbit;
            }
            if (mask != (1 << k.kanal) - 1)
                throw new IOException("Daftar kanal TAK tidak "
                        + "mencakup semua kanal");
        } else {
            for (int i = 0; i < jumlah; i++) chan1[i] = i;
        }
        for (int i = 0; i < jumlah; i++) {
            if (ada[i] != 0 && indeks[i] == 1)
                dekodeKanal(k, chan2[i]);
            dekodeKanal(k, chan1[i]);
            if (ada[i] != 0) {
                k.dmode = modeDekor[indeks[i]];
                MesinTakFilter.dekorelasi(k, chan2[i], chan1[i],
                        sampel - 1);
            }
        }
    }

    private static void dekodeKanal(Keadaan k, int chan)
            throws IOException {
        MesinTakBit baca = k.baca;
        int sampel = k.sampelBingkai;
        int[] nilai = k.terdekode[chan];
        k.geserSampel[chan] = baca.esc4();
        if (k.geserSampel[chan] >= k.bps)
            throw new IOException("Geser sampel TAK rusak");
        nilai[0] = baca.bitTanda(k.bps - k.geserSampel[chan]);
        k.modeLpc[chan] = baca.bitInt(2);
        int sub = baca.bitInt(3) + 1;
        int[] panjangSub = new int[8];
        int sisa = sampel - 1;
        int i = 0;
        if (sub > 1) {
            int sebelum = 0;
            for (; i < sub - 1; i++) {
                int v = baca.bitInt(6);
                panjangSub[i] = (v - sebelum) * k.skalaSubbingkai;
                if (panjangSub[i] <= 0)
                    throw new IOException("Panjang subbingkai "
                            + "TAK rusak");
                sisa -= panjangSub[i];
                sebelum = v;
            }
            if (sisa <= 0)
                throw new IOException("Panjang subbingkai TAK "
                        + "rusak");
        }
        panjangSub[i] = sisa;
        int pos = 1;
        int sebelum = 0;
        for (i = 0; i < sub; i++) {
            MesinTakFilter.subbingkai(k, nilai, pos,
                    panjangSub[i], sebelum);
            pos += panjangSub[i];
            sebelum = panjangSub[i];
        }
        if (baca.galat)
            throw new IOException("Aliran TAK terpotong");
    }
}
