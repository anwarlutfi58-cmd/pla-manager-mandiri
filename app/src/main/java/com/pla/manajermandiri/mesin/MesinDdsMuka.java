package com.pla.manajermandiri.mesin;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * DDS semua muka dan mipmap: cubemap (6 muka, juga array
 * cubemap DX10), tekstur array/volume, dan rantai mipmap
 * tiap muka. Urutan hasil muka-mayor, lalu tingkat mipmap
 * dari besar ke kecil, sesuai tata letak data DDS.
 */
final class MesinDdsMuka {
    private MesinDdsMuka() {}

    static List<MesinGambarFormat.Gambar> dekodeSemua(byte[] d)
            throws Exception {
        if (d.length < 128 || d[0] != 'D' || d[1] != 'D'
                || d[2] != 'S' || d[3] != ' ')
            throw new Exception("bukan DDS");
        int tinggi = (int) MesinBmpDds.u32le(d, 12);
        int lebar = (int) MesinBmpDds.u32le(d, 16);
        long bendera = MesinBmpDds.u32le(d, 8);
        int mip = (bendera & 0x20000) != 0
                ? (int) MesinBmpDds.u32le(d, 28) : 1;
        if (mip < 1) mip = 1;
        if (mip > 32) mip = 32;
        long caps2 = MesinBmpDds.u32le(d, 112);
        int kedalaman = (int) MesinBmpDds.u32le(d, 24);
        String fourcc = new String(d, 84, 4,
                StandardCharsets.US_ASCII);
        int offset = 128;
        int formatDxgi = -1;
        int muka = 1;
        if (fourcc.equals("DX10")) {
            if (d.length < 148) throw new Exception("DDS DX10 terpotong");
            formatDxgi = (int) MesinBmpDds.u32le(d, 128);
            int dimensi = (int) MesinBmpDds.u32le(d, 132);
            int misc = (int) MesinBmpDds.u32le(d, 136);
            int array = (int) MesinBmpDds.u32le(d, 140);
            offset = 148;
            if ((misc & 4) != 0) muka = 6 * Math.max(1, array);
            else if (dimensi == 4) muka = Math.max(1, kedalaman);
            else muka = Math.max(1, array);
        } else if ((caps2 & 0x200) != 0) { // cubemap klasik
            int hitung = 0;
            for (int bit = 0x400; bit <= 0x8000; bit <<= 1)
                if ((caps2 & bit) != 0) hitung++;
            muka = hitung > 0 ? hitung : 6;
        } else if ((caps2 & 0x200000) != 0 && kedalaman > 1) {
            muka = kedalaman; // volume
        }
        List<MesinGambarFormat.Gambar> hasil = new ArrayList<>();
        int posisi = offset;
        for (int f = 0; f < muka; f++) {
            for (int tingkat = 0; tingkat < mip; tingkat++) {
                int w = Math.max(1, lebar >> tingkat);
                int h = Math.max(1, tinggi >> tingkat);
                hasil.add(dekodePermukaan(d, posisi, w, h, fourcc,
                        formatDxgi));
                posisi += ukuranPermukaan(d, w, h, fourcc, formatDxgi);
            }
        }
        return hasil;
    }

    /**
     * Keterangan tiap hasil dekodeSemua: "muka N tingkat M"
     * (1-based), urutan sama persis dengan daftar gambarnya.
     */
    static java.util.List<String> keterangan(byte[] d)
            throws Exception {
        // Hitung muka/mipmap dengan aturan yang sama seperti
        // dekodeSemua, tanpa mendekode piksel.
        if (d.length < 128 || d[0] != 'D' || d[1] != 'D'
                || d[2] != 'S' || d[3] != ' ')
            throw new Exception("bukan DDS");
        long bendera = MesinBmpDds.u32le(d, 8);
        int mip = (bendera & 0x20000) != 0
                ? (int) MesinBmpDds.u32le(d, 28) : 1;
        if (mip < 1) mip = 1;
        if (mip > 32) mip = 32;
        long caps2 = MesinBmpDds.u32le(d, 112);
        int kedalaman = (int) MesinBmpDds.u32le(d, 24);
        String fourcc = new String(d, 84, 4,
                StandardCharsets.US_ASCII);
        int muka = 1;
        if (fourcc.equals("DX10")) {
            if (d.length < 148) throw new Exception("DDS DX10 terpotong");
            int dimensi = (int) MesinBmpDds.u32le(d, 132);
            int misc = (int) MesinBmpDds.u32le(d, 136);
            int array = (int) MesinBmpDds.u32le(d, 140);
            if ((misc & 4) != 0) muka = 6 * Math.max(1, array);
            else if (dimensi == 4) muka = Math.max(1, kedalaman);
            else muka = Math.max(1, array);
        } else if ((caps2 & 0x200) != 0) {
            int hitung = 0;
            for (int bit = 0x400; bit <= 0x8000; bit <<= 1)
                if ((caps2 & bit) != 0) hitung++;
            muka = hitung > 0 ? hitung : 6;
        } else if ((caps2 & 0x200000) != 0 && kedalaman > 1) {
            muka = kedalaman;
        }
        java.util.List<String> hasil = new ArrayList<>();
        String[] namaKubus = {"kanan (+X)", "kiri (-X)",
                "atas (+Y)", "bawah (-Y)", "depan (+Z)",
                "belakang (-Z)"};
        for (int f = 0; f < muka; f++)
            for (int tingkat = 0; tingkat < mip; tingkat++) {
                String namaMuka = muka == 6
                        ? "muka " + (f + 1) + " " + namaKubus[f]
                        : "muka " + (f + 1);
                hasil.add(namaMuka + ", mipmap tingkat "
                        + (tingkat + 1));
            }
        return hasil;
    }

    private static int byteBlok(String fourcc, int formatDxgi) {
        if (formatDxgi >= 0) {
            switch (formatDxgi) {
                case 71: case 72: case 80: case 81: return 8;
                case 74: case 77: case 78: case 83: case 84:
                case 95: case 96: case 98: case 99: return 16;
                default: return 0;
            }
        }
        switch (fourcc) {
            case "DXT1": case "ATI1": case "BC4U": case "BC4S":
                return 8;
            case "DXT3": case "DXT5": case "ATI2": case "BC5U":
            case "BC5S": return 16;
            default: return 0;
        }
    }

    private static int bytePikselMentah(byte[] d, int formatDxgi) {
        if (formatDxgi >= 0) {
            switch (formatDxgi) {
                case 28: case 29: case 87: case 91: return 4;
                case 61: return 1;
                case 10: return 8;
                case 56: return 2;
                default: return 4;
            }
        }
        int bit = (int) MesinBmpDds.u32le(d, 88);
        return Math.max(1, bit / 8);
    }

    private static int ukuranPermukaan(byte[] d, int w, int h,
            String fourcc, int formatDxgi) {
        int blok = byteBlok(fourcc, formatDxgi);
        if (blok > 0)
            return ((w + 3) / 4) * ((h + 3) / 4) * blok;
        return w * h * bytePikselMentah(d, formatDxgi);
    }

    private static MesinGambarFormat.Gambar dekodePermukaan(byte[] d,
            int mulai, int w, int h, String fourcc, int formatDxgi)
            throws Exception {
        MesinGambarFormat.Gambar g = MesinBmpDds.buat(w, h);
        if (formatDxgi >= 0) {
            switch (formatDxgi) {
                case 71: case 72:
                    MesinGambarFormat.dekodeBc(d, mulai, g, 1);
                    return g;
                case 74: case 75:
                    MesinGambarFormat.dekodeBc(d, mulai, g, 2);
                    return g;
                case 77: case 78:
                    MesinGambarFormat.dekodeBc(d, mulai, g, 3);
                    return g;
                case 80: case 81:
                    MesinBmpDds.dekodeBc4(d, mulai, g,
                            formatDxgi == 81, false);
                    return g;
                case 83: case 84:
                    MesinBmpDds.dekodeBc5(d, mulai, g,
                            formatDxgi == 84);
                    return g;
                case 95: case 96:
                    MesinBc67.dekodeBc6h(d, mulai, g,
                            formatDxgi == 96);
                    return g;
                case 98: case 99:
                    MesinBc67.dekodeBc7(d, mulai, g);
                    return g;
                case 28: case 29: // R8G8B8A8
                    for (int p = 0; p < w * h; p++) {
                        int o = mulai + p * 4;
                        if (o + 3 >= d.length) break;
                        g.argb[p] = ((d[o + 3] & 0xFF) << 24)
                                | ((d[o] & 0xFF) << 16)
                                | ((d[o + 1] & 0xFF) << 8)
                                | (d[o + 2] & 0xFF);
                    }
                    return g;
                case 87: case 91: // B8G8R8A8
                    for (int p = 0; p < w * h; p++) {
                        int o = mulai + p * 4;
                        if (o + 3 >= d.length) break;
                        g.argb[p] = ((d[o + 3] & 0xFF) << 24)
                                | ((d[o + 2] & 0xFF) << 16)
                                | ((d[o + 1] & 0xFF) << 8)
                                | (d[o] & 0xFF);
                    }
                    return g;
                case 61: // R8
                    for (int p = 0; p < w * h && mulai + p < d.length;
                            p++) {
                        int v = d[mulai + p] & 0xFF;
                        g.argb[p] = 0xFF000000 | (v << 16) | (v << 8) | v;
                    }
                    return g;
                case 10: // R16G16B16A16 float
                    for (int p = 0; p < w * h; p++) {
                        int o = mulai + p * 8;
                        if (o + 7 >= d.length) break;
                        int r = MesinBmpDds.jepit(
                                MesinBmpDds.half(
                                        MesinBmpDds.u16le(d, o)) * 255);
                        int gg = MesinBmpDds.jepit(
                                MesinBmpDds.half(
                                        MesinBmpDds.u16le(d, o + 2))
                                        * 255);
                        int b = MesinBmpDds.jepit(
                                MesinBmpDds.half(
                                        MesinBmpDds.u16le(d, o + 4))
                                        * 255);
                        int a = MesinBmpDds.jepit(
                                MesinBmpDds.half(
                                        MesinBmpDds.u16le(d, o + 6))
                                        * 255);
                        g.argb[p] = (a << 24) | (r << 16) | (gg << 8) | b;
                    }
                    return g;
                default:
                    throw new Exception("DDS DX10 format DXGI "
                            + formatDxgi + " belum didukung");
            }
        }
        long benderaFormat = MesinBmpDds.u32le(d, 80);
        if ((benderaFormat & 0x4) != 0) {
            switch (fourcc) {
                case "DXT1":
                    MesinGambarFormat.dekodeBc(d, mulai, g, 1);
                    return g;
                case "DXT3":
                    MesinGambarFormat.dekodeBc(d, mulai, g, 2);
                    return g;
                case "DXT5":
                    MesinGambarFormat.dekodeBc(d, mulai, g, 3);
                    return g;
                case "ATI1": case "BC4U":
                    MesinBmpDds.dekodeBc4(d, mulai, g, false, false);
                    return g;
                case "BC4S":
                    MesinBmpDds.dekodeBc4(d, mulai, g, true, false);
                    return g;
                case "ATI2": case "BC5U":
                    MesinBmpDds.dekodeBc5(d, mulai, g, false);
                    return g;
                case "BC5S":
                    MesinBmpDds.dekodeBc5(d, mulai, g, true);
                    return g;
                default:
                    throw new Exception("DDS " + fourcc
                            + " belum didukung mesin sendiri");
            }
        }
        // Mentah bermasker / luminansi.
        int bit = (int) MesinBmpDds.u32le(d, 88);
        int bytePiksel = Math.max(1, bit / 8);
        long maskR = MesinBmpDds.u32le(d, 92);
        long maskG = MesinBmpDds.u32le(d, 96);
        long maskB = MesinBmpDds.u32le(d, 100);
        long maskA = MesinBmpDds.u32le(d, 104);
        for (int p = 0; p < w * h; p++) {
            int o = mulai + p * bytePiksel;
            if (o + bytePiksel > d.length) break;
            if ((benderaFormat & 0x20000) != 0 || maskR == 0) {
                int v = d[o] & 0xFF;
                int a = bytePiksel >= 2 ? d[o + 1] & 0xFF : 255;
                g.argb[p] = (a << 24) | (v << 16) | (v << 8) | v;
            } else {
                long v = 0;
                for (int k = bytePiksel - 1; k >= 0; k--)
                    v = (v << 8) | (d[o + k] & 0xFF);
                int a = maskA == 0 ? 255 : kanalMask(v, maskA);
                g.argb[p] = (a << 24) | (kanalMask(v, maskR) << 16)
                        | (kanalMask(v, maskG) << 8)
                        | kanalMask(v, maskB);
            }
        }
        return g;
    }

    private static int kanalMask(long v, long mask) {
        if (mask == 0) return 0;
        int geser = Long.numberOfTrailingZeros(mask);
        int bit = Long.bitCount(mask);
        long nilai = (v & mask) >> geser;
        long maks = (1L << bit) - 1;
        return (int) (nilai * 255 / maks);
    }
}
