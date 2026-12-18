package com.pla.manajermandiri.mesin;

/**
 * Dekoder Sorenson Spark (FLV1) tulisan sendiri: kepala
 * bingkai pendek khas Spark + inti makroblok H.263.
 */
final class MesinSorenson implements MesinVideoDekoder {
    private final MesinH263 inti = new MesinH263();
    private final int lebarWadah, tinggiWadah;

    MesinSorenson(int w, int h) {
        lebarWadah = w; tinggiWadah = h;
    }

    public MesinGambarFormat.Gambar dekode(byte[] data, boolean kunci)
            throws Exception {
        MesinBit bit = new MesinBit(data);
        if (bit.baca(17) != 1)
            throw new Exception("bingkai Sorenson tidak dikenal");
        inti.versiEscape = bit.baca(5) == 1 ? 1 : 0;
        bit.lewati(8); // rujukan waktu
        int format = bit.baca(3);
        int w, h;
        switch (format) {
            case 0: w = bit.baca(8); h = bit.baca(8); break;
            case 1: w = bit.baca(16); h = bit.baca(16); break;
            case 2: w = 352; h = 288; break;
            case 3: w = 176; h = 144; break;
            case 4: w = 128; h = 96; break;
            case 5: w = 320; h = 240; break;
            case 6: w = 160; h = 120; break;
            default:
                throw new Exception("ukuran bingkai Sorenson asing");
        }
        if (w <= 0 || h <= 0) { w = lebarWadah; h = tinggiWadah; }
        int tipe = bit.baca(2); // 0 intra, 1 inter, 2 buang
        bit.lewati(1); // bendera deblocking (anjuran saja)
        inti.kuant = bit.baca(5);
        while (bit.baca(1) == 1) bit.lewati(8); // info tambahan
        if (inti.lebar != w || inti.tinggi != h) inti.siapkan(w, h);
        inti.mulaiBingkai();
        inti.dekodeMakroblok(bit, tipe == 0);
        MesinGambarFormat.Gambar g = inti.gambar();
        inti.selesaiBingkai(tipe != 2);
        return g;
    }
}
