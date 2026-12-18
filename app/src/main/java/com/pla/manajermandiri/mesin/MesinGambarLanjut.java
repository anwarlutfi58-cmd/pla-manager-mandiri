package com.pla.manajermandiri.mesin;

/**
 * Pintu dekoder gambar lanjut: TIFF lengkap (MesinTiff),
 * varian BMP/DDS (MesinBmpDds), SVG (MesinSvg), PNG sendiri.
 * Null bila bukan format mesin ini; lempar bila format dikenal
 * tetapi variannya belum didukung (pesan jujur ke pemanggil
 * yang memilih menampilkannya).
 */
final class MesinGambarLanjut {
    private MesinGambarLanjut() {}

    static MesinGambarFormat.Gambar dekode(byte[] d) throws Exception {
        if (d.length >= 4 && ((d[0] == 'I' && d[1] == 'I')
                || (d[0] == 'M' && d[1] == 'M')))
            return MesinTiff.dekode(d);
        if (MesinJpeg2000.adalahJpeg2000(d))
            return MesinJpeg2000.dekode(d);
        MesinGambarFormat.Gambar bmpDds = MesinBmpDds.dekode(d);
        if (bmpDds != null) return bmpDds;
        if (MesinSvg.kenali(d)) return MesinSvg.render(d, 2400);
        return null;
    }
}
