package com.pla.manajermandiri.mesin;

import java.util.Arrays;

/**
 * Dekoder RealVideo RV30/RV40 tulisan sendiri. Masukan satu
 * bingkai dalam format paket slice Real: byte jumlah slice-1,
 * per slice 8 byte (penanda 1 + offset), lalu data slice.
 * Tanpa kepala paket itu data dianggap satu slice utuh.
 * Ber-DRM ditolak pemanggil apa adanya.
 */
final class MesinRv34 implements MesinVideoDekoder {
    // Bendera tipe makroblok (untuk ketersediaan tetangga).
    static final int F_INTRA = 1, F_INTRA16 = 2, F_16 = 8,
            F_16X8 = 16, F_8X16 = 32, F_8X8 = 64,
            F_DIRECT = 256, F_MAJU = 4096, F_MUNDUR = 8192,
            F_LEWAT = 131072, F_DC_PISAH = 0x01000000;
    static final int[] TIPE_KE_BENDERA = {
        F_INTRA, F_INTRA16 | F_DC_PISAH, F_16 | F_MAJU,
        F_8X8 | F_MAJU, F_16 | F_MAJU, F_16 | F_MUNDUR,
        F_LEWAT, F_DIRECT | F_16, F_16X8 | F_MAJU,
        F_8X16 | F_MAJU, F_16 | F_MAJU | F_MUNDUR,
        F_16 | F_MAJU | F_DC_PISAH};
    static final int[] JUMLAH_MV = {
        0, 0, 1, 4, 1, 1, 0, 0, 2, 2, 2, 1};
    static final int[] LEBAR_PARTISI = {
        2, 2, 2, 1, 2, 2, 2, 2, 2, 1, 2, 2};
    static final int[] TINGGI_PARTISI = {
        2, 2, 2, 1, 2, 2, 2, 2, 1, 2, 2, 2};
    static final int[] SKALA_KUANT = {
        60, 67, 76, 85, 96, 108, 121, 136, 152, 171, 192,
        216, 242, 272, 305, 341, 383, 432, 481, 544, 606,
        683, 767, 854, 963, 1074, 1212, 1392, 1566, 1708,
        1978, 2211};
    static final int[][] KUANT_KROMA = {
        {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14,
         15, 16, 17, 17, 18, 19, 20, 20, 21, 22, 22, 23,
         23, 24, 24, 25, 25},
        {0, 0, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12,
         13, 14, 15, 15, 16, 17, 18, 18, 19, 20, 20, 21,
         21, 22, 22, 23, 23}};
    private static final int[][] KUANT_DC_LUMA_RV40 = {
        {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14,
         15, 16, 17, 17, 18, 18, 18, 19, 19, 19, 20, 20,
         20, 22, 22, 22, 22},
        {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14,
         15, 16, 17, 18, 19, 20, 20, 21, 21, 22, 23, 23,
         23, 24, 24, 24, 24}};
    private static final int[] KUANT_DC_LUMA_RV30 = {
        0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14,
        15, 16, 17, 18, 19, 20, 21, 22, 22, 22, 23, 23, 23,
        24, 24, 25, 25};
    private static final int[][] KUANT_KE_SET = {
        {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1,
         2, 2, 2, 2, 3, 3, 3, 3, 3, 4, 4, 4, 4, 4, 0, 0},
        {0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3,
         3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 6, 6, 6, 6, 6}};

    final boolean rv30;
    private final byte[] extra;
    private final int lebarAsli, tinggiAsli, rprMaks;
    int lebar, tinggi, mbW, mbH, langkahY, langkahC;
    byte[] curY, curU, curV;
    // Acuan: lalu = non-B sebelum berikut, berikut = non-B
    // terakhir (masa depan bagi bingkai B).
    byte[] laluY, laluU, laluV;
    byte[] berikutY, berikutU, berikutV;
    int[][] mvBerikut;
    int[] tipeBerikut;
    int[] tipeMb, benderaMb, cbpLuma, cbpKroma, deblock;
    int[] kuantMb;
    int[][][] mv; // [arah][blok8][2]
    int mbX, mbY, tipeBingkai, kuant, setVlcSlice;
    int blokTipe, lumaVlc, kromaVlc;
    boolean is16, barisPertamaSlice;
    MesinRv34Vlc.Set setKini;
    MesinBit bit;
    int sisaLewat, resyncX, resyncY;
    final int[][] dmv = new int[4][2];
    final int[] avail = new int[16];
    // Riwayat tipe intra dua baris makroblok.
    int langkahTipe;
    byte[] riwayatTipe;
    private long ptsLalu, ptsBerikut;
    int bobot1, bobot2, bobotMv1, bobotMv2;
    boolean bobotDiskala;
    int hitungBingkai;
    int ptsTerakhir;

    MesinRv34(boolean rv30, int w, int h, byte[] config) {
        this.rv30 = rv30;
        lebarAsli = lebar = w;
        tinggiAsli = tinggi = h;
        extra = extraDariConfig(config);
        rprMaks = rv30 && extra != null && extra.length > 1
                ? extra[1] & 7 : 0;
        siapkanUkuran(w, h);
    }

    /** Extradata codec dari config RM (sesudah kepala VIDO). */
    static byte[] extraDariConfig(byte[] config) {
        if (config == null) return null;
        if (config.length > 26 && config[4] == 'V'
                && config[5] == 'I' && config[6] == 'D'
                && config[7] == 'O')
            return Arrays.copyOfRange(config, 26,
                    config.length);
        return config;
    }

    private void siapkanUkuran(int w, int h) {
        lebar = w; tinggi = h;
        mbW = (w + 15) / 16;
        mbH = (h + 15) / 16;
        langkahY = mbW * 16;
        langkahC = mbW * 8;
        int n = mbW * mbH;
        tipeMb = new int[n];
        benderaMb = new int[n];
        cbpLuma = new int[n];
        cbpKroma = new int[n];
        deblock = new int[n];
        kuantMb = new int[n];
        mv = new int[2][mbW * 2 * mbH * 2][2];
        langkahTipe = mbW * 4 + 4;
        riwayatTipe = new byte[langkahTipe * 8];
        laluY = laluU = laluV = null;
        berikutY = berikutU = berikutV = null;
        mvBerikut = null;
        tipeBerikut = null;
    }

    int kuantDcLuma(boolean intra) {
        if (rv30) return KUANT_DC_LUMA_RV30[kuant];
        return KUANT_DC_LUMA_RV40[intra ? 0 : 1][kuant];
    }

    MesinRv34Vlc.Set pilihSet(boolean inter) {
        int q = kuant;
        if (setVlcSlice == 2 && q < 19) q += 10;
        else if (setVlcSlice != 0 && q < 26) q += 5;
        q = Math.max(0, Math.min(31, q));
        return inter
                ? MesinRv34Vlc.INTER[KUANT_KE_SET[1][q]]
                : MesinRv34Vlc.INTRA[KUANT_KE_SET[0][q]];
    }

    // ---- kepala slice ----

    private static final class Kepala {
        int tipe, kuant, setVlc, pts, mulai, lebar, tinggi;
    }

    private Kepala bacaKepala(byte[] data, int awal, int akhir)
            throws Exception {
        MesinBit b = new MesinBit(
                Arrays.copyOfRange(data, awal, akhir));
        Kepala k = new Kepala();
        k.lebar = lebar; k.tinggi = tinggi;
        if (rv30) {
            if (b.baca(3) != 0) throw new Exception(
                    "kepala slice RV30 rusak");
            k.tipe = b.baca(2);
            if (k.tipe == 1) k.tipe = 0;
            if (b.baca(1) != 0) throw new Exception(
                    "kepala slice RV30 rusak");
            k.kuant = b.baca(5);
            b.baca(1);
            k.pts = b.baca(13);
            int bitRpr = 32 - Integer.numberOfLeadingZeros(
                    rprMaks);
            int rpr = b.baca(bitRpr);
            if (rpr != 0) {
                if (rpr > rprMaks || extra == null
                        || extra.length < 8 + 2 * rpr)
                    throw new Exception("RPR RV30 rusak");
                k.lebar = (extra[6 + 2 * rpr] & 0xFF) << 2;
                k.tinggi = (extra[7 + 2 * rpr] & 0xFF) << 2;
            } else {
                k.lebar = lebarAsli;
                k.tinggi = tinggiAsli;
            }
            k.mulai = bacaMba(b, k.lebar, k.tinggi);
            b.baca(1);
        } else {
            if (b.baca(1) != 0) throw new Exception(
                    "kepala slice RV40 rusak");
            k.tipe = b.baca(2);
            if (k.tipe == 1) k.tipe = 0;
            k.kuant = b.baca(5);
            if (b.baca(2) != 0) throw new Exception(
                    "kepala slice RV40 rusak");
            k.setVlc = b.baca(2);
            b.baca(1);
            k.pts = b.baca(13);
            if (k.tipe == 0 || b.baca(1) == 0) {
                k.lebar = bacaDimensi(b, new int[]{
                        160, 172, 240, 320, 352, 640, 704, 0});
                k.tinggi = bacaDimensi(b, new int[]{
                        120, 132, 144, 240, 288, 480, -8,
                        -10, 180, 360, 576, 0});
            }
            k.mulai = bacaMba(b, k.lebar, k.tinggi);
        }
        bit = b;
        return k;
    }

    private static int bacaDimensi(MesinBit b, int[] tabel)
            throws Exception {
        int t = b.baca(3);
        int v = tabel[t];
        if (v < 0) v = tabel[b.baca(1) - v];
        if (v == 0) {
            int bagian;
            do {
                bagian = b.baca(8);
                v += bagian << 2;
            } while (bagian == 0xFF);
        }
        if (v <= 0 || v > 8192)
            throw new Exception("ukuran RV40 rusak");
        return v;
    }

    private static int bacaMba(MesinBit b, int w, int h) {
        int total = ((w + 15) / 16) * ((h + 15) / 16);
        int[] maks = {0x2F, 0x62, 0x18B, 0x62F, 0x18BF};
        int[] bitMba = {6, 7, 9, 11, 13, 14};
        int i = 0;
        while (i < 5 && maks[i] < total - 1) i++;
        return b.baca(bitMba[i]);
    }

    // ---- bingkai ----

    public MesinGambarFormat.Gambar dekode(byte[] data,
            boolean kunci) throws Exception {
        int[][] slice = pisahSlice(data);
        Kepala pertama = bacaKepala(data, slice[0][0],
                slice[0][1]);
        if (pertama.mulai != 0)
            throw new Exception("slice pertama RV34 bukan "
                    + "awal bingkai");
        if (pertama.lebar != lebar || pertama.tinggi != tinggi)
            siapkanUkuran(pertama.lebar, pertama.tinggi);
        tipeBingkai = pertama.tipe;
        ptsTerakhir = pertama.pts;
        if (tipeBingkai == 3 && berikutY == null)
            throw new Exception("bingkai B RV34 tanpa acuan");
        curY = new byte[langkahY * mbH * 16];
        curU = new byte[langkahC * mbH * 8];
        curV = new byte[langkahC * mbH * 8];
        Arrays.fill(curY, (byte) 16);
        Arrays.fill(curU, (byte) 128);
        Arrays.fill(curV, (byte) 128);
        for (int[][] arah : mv)
            for (int[] v : arah) v[0] = v[1] = 0;
        if (tipeBingkai != 3) {
            laluY = berikutY; laluU = berikutU;
            laluV = berikutV;
            ptsLalu = ptsBerikut;
            ptsBerikut = pertama.pts;
        } else {
            hitungBobot(pertama.pts);
        }
        int total = mbW * mbH;
        for (int s = 0; s < slice.length; s++) {
            Kepala k = s == 0 ? pertama
                    : bacaKepala(data, slice[s][0], slice[s][1]);
            if (k.tipe != tipeBingkai)
                throw new Exception("tipe slice RV34 beda");
            int akhirMb = total;
            if (s + 1 < slice.length) {
                MesinBit simpan = bit;
                Kepala berikut = bacaKepala(data,
                        slice[s + 1][0], slice[s + 1][1]);
                akhirMb = berikut.mulai;
                bit = simpan;
            }
            dekodeSlice(k, akhirMb);
        }
        MesinRv34Filter.terapkan(rv30, curY, curU, curV,
                langkahY, langkahC, mbW, mbH, lebar, tinggi,
                tipeMb, cbpLuma, cbpKroma, deblock, kuantMb);
        hitungBingkai++;
        MesinGambarFormat.Gambar g =
                MesinVideoInti.bidangKeGambar(curY, curU, curV,
                        lebar, tinggi, langkahY, langkahC,
                        false, false);
        if (tipeBingkai != 3) {
            berikutY = curY; berikutU = curU; berikutV = curV;
            mvBerikut = new int[mv[0].length][2];
            for (int i = 0; i < mv[0].length; i++)
                mvBerikut[i] = mv[0][i].clone();
            tipeBerikut = benderaMb.clone();
        }
        return g;
    }

    public java.util.List<BingkaiTampil> dekodeTampil(
            byte[] data, boolean kunci) throws Exception {
        MesinGambarFormat.Gambar g = dekode(data, kunci);
        java.util.List<BingkaiTampil> hasil =
                new java.util.ArrayList<>();
        // PTS slice RV34 dalam milidetik; tipe 2 = B di
        // antarmuka tampil (tipeBingkai 3 = B di sini).
        hasil.add(new BingkaiTampil(g, ptsTerakhir * 1000L,
                tipeBingkai == 3 ? 2 : 1));
        return hasil;
    }

    private void hitungBobot(int pts) {
        int jarak = (int) ((ptsBerikut - ptsLalu + 8192)
                & 0x1FFF);
        int d0 = (int) ((pts - ptsLalu + 8192) & 0x1FFF);
        int d1 = (int) ((ptsBerikut - pts + 8192) & 0x1FFF);
        if (jarak == 0) {
            bobotMv1 = bobotMv2 = bobot1 = bobot2 = 8192;
            bobotDiskala = false;
            return;
        }
        bobotMv1 = (d0 << 14) / jarak;
        bobotMv2 = (d1 << 14) / jarak;
        if (((bobotMv1 | bobotMv2) & 511) != 0) {
            bobot1 = bobotMv1;
            bobot2 = bobotMv2;
            bobotDiskala = false;
        } else {
            bobot1 = bobotMv1 >> 9;
            bobot2 = bobotMv2 >> 9;
            bobotDiskala = true;
        }
    }

    /** Pisah paket slice; tanpa kepala paket = satu slice. */
    private int[][] pisahSlice(byte[] data) {
        if (data.length > 9) {
            int jumlah = (data[0] & 0xFF) + 1;
            int awalData = 1 + 8 * jumlah;
            if (jumlah <= 64 && awalData < data.length) {
                int[] offset = new int[jumlah + 1];
                boolean ok = true;
                for (int i = 0; i < jumlah; i++) {
                    int penanda = bacaLe32(data, 1 + i * 8);
                    offset[i] = penanda == 1
                            ? bacaLe32(data, 5 + i * 8)
                            : bacaBe32(data, 5 + i * 8);
                    if (offset[i] < 0 || (i > 0
                            && offset[i] < offset[i - 1]))
                        ok = false;
                }
                offset[jumlah] = data.length - awalData;
                if (ok && offset[0] == 0
                        && offset[jumlah - 1]
                                < offset[jumlah]) {
                    int[][] hasil = new int[jumlah][2];
                    for (int i = 0; i < jumlah; i++) {
                        hasil[i][0] = awalData + offset[i];
                        hasil[i][1] = awalData + offset[i + 1];
                    }
                    return hasil;
                }
            }
        }
        return new int[][]{{0, data.length}};
    }

    private static int bacaLe32(byte[] d, int p) {
        return (d[p] & 0xFF) | (d[p + 1] & 0xFF) << 8
                | (d[p + 2] & 0xFF) << 16
                | (d[p + 3] & 0xFF) << 24;
    }

    private static int bacaBe32(byte[] d, int p) {
        return (d[p] & 0xFF) << 24 | (d[p + 1] & 0xFF) << 16
                | (d[p + 2] & 0xFF) << 8 | (d[p + 3] & 0xFF);
    }

    private void dekodeSlice(Kepala k, int akhirMb)
            throws Exception {
        kuant = k.kuant;
        setVlcSlice = k.setVlc;
        mbX = k.mulai % mbW;
        mbY = k.mulai / mbW;
        resyncX = mbX; resyncY = mbY;
        sisaLewat = 0;
        barisPertamaSlice = true;
        Arrays.fill(riwayatTipe, (byte) -1);
        int sisa = akhirMb - k.mulai;
        while (sisa > 0 && mbY < mbH) {
            if (sisaLewat <= 1 && bit.posisi
                    >= bit.data.length * 8)
                break;
            MesinRv34Blok.dekodeMb(this);
            sisa--;
            if (++mbX == mbW) {
                mbX = 0;
                mbY++;
                System.arraycopy(riwayatTipe, langkahTipe * 4,
                        riwayatTipe, 0, langkahTipe * 4);
                Arrays.fill(riwayatTipe, langkahTipe * 4,
                        riwayatTipe.length, (byte) -1);
            }
            if (mbX == resyncX) barisPertamaSlice = false;
        }
    }
}
