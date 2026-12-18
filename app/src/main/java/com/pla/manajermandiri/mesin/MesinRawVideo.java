package com.pla.manajermandiri.mesin;

/**
 * Dekoder video mentah (raw) tulisan sendiri menurut fourcc
 * wadahnya: planar YUV 4:2:0/4:2:2/4:4:4, semi-planar NV12/
 * NV21, packed UYVY/YUY2, abu-abu, RGB/BGR 24/32-bit, v210
 * dan r10k 10-bit. Format tak dikenal ditolak dengan nama
 * fourcc-nya, bukan ditebak dari ukuran saja kecuali fourcc
 * kosong khas AVI tak terkompresi (DIB BGR/BGRA).
 */
final class MesinRawVideo implements MesinVideoDekoder {
    private final String format;
    private final int lebar, tinggi, bitVideo;
    private final boolean terbalik;

    MesinRawVideo(String format, MesinVideoWadah.Info info) {
        this.format = format;
        this.lebar = info.lebar;
        this.tinggi = info.tinggi;
        this.bitVideo = info.bitVideo;
        this.terbalik = info.videoTerbalik;
    }

    /** True bila fourcc ini format mentah yang dikenal. */
    static boolean dikenal(String c) {
        switch (c) {
            case "": case "raw": case "i420": case "iyuv":
            case "yv12": case "nv12": case "nv21": case "uyvy":
            case "2vuy": case "y422": case "uynv": case "yuy2":
            case "yuyv": case "yuv2": case "y800": case "y8":
            case "gray": case "y42b": case "y444": case "24bg":
            case "32bg": case "bgra": case "argb": case "rgba":
            case "abgr": case "rgb24": case "bgr24": case "v210":
            case "r10k": case "yuv420p": case "yuv422p":
            case "yuv444p":
                return true;
            default:
                return false;
        }
    }

    /** Ukuran sampel pertama cocok dengan format mentahnya. */
    static boolean ukuranCocok(MesinVideoWadah.Info info) {
        if (info.video.isEmpty() || info.lebar <= 0
                || info.tinggi <= 0) return false;
        String c = info.codecVideo == null ? ""
                : info.codecVideo.trim()
                        .toLowerCase(java.util.Locale.US);
        if (!dikenal(c)) return false;
        // Fourcc kosong hanya dipercaya pada AVI (DIB).
        if (c.isEmpty() && !"avi".equals(info.wadah)) return false;
        long piksel = (long) info.lebar * info.tinggi;
        long ukuran = info.video.get(0).ukuran;
        return ukuran >= ukuranPerlu(c, info.lebar, info.tinggi,
                info.bitVideo)
                && ukuran <= piksel * 4 + info.tinggi * 128L;
    }

    private static long ukuranPerlu(String c, int w, int h,
            int bitVideo) {
        long piksel = (long) w * h;
        switch (c) {
            case "y800": case "y8": case "gray":
                return piksel;
            case "i420": case "iyuv": case "yv12":
            case "nv12": case "nv21": case "yuv420p":
                return piksel * 3 / 2;
            case "uyvy": case "2vuy": case "y422": case "uynv":
            case "yuy2": case "yuyv": case "yuv2":
            case "y42b": case "yuv422p":
                return piksel * 2;
            case "v210":
                return (long) ((w + 47) / 48 * 128) * h;
            case "32bg": case "bgra": case "argb": case "rgba":
            case "abgr": case "r10k":
                return piksel * 4;
            case "":
                return bitVideo == 32 ? piksel * 4
                        : bitVideo == 16 ? piksel * 2
                        : bitVideo == 8 ? piksel : piksel * 3;
            case "raw":
                return piksel * 3 / 2;
            default:
                return piksel * 3;
        }
    }

    public MesinGambarFormat.Gambar dekode(byte[] data,
            boolean kunci) throws Exception {
        int w = lebar, h = tinggi;
        if (w <= 0 || h <= 0)
            throw new Exception("ukuran video mentah tidak tahu");
        long perlu = ukuranPerlu(format, w, h, bitVideo);
        if (data.length < perlu)
            throw new Exception("data video mentah " + format
                    + " terlalu pendek: " + data.length
                    + " < " + perlu);
        MesinGambarFormat.Gambar g =
                new MesinGambarFormat.Gambar(w, h);
        switch (format) {
            case "i420": case "iyuv": case "yuv420p":
                planar420(data, g, false); break;
            case "yv12":
                planar420(data, g, true); break;
            case "nv12": case "nv21":
                semiPlanar(data, g, format.equals("nv21")); break;
            case "uyvy": case "2vuy": case "y422": case "uynv":
                packed422(data, g, true); break;
            case "yuy2": case "yuyv": case "yuv2":
                packed422(data, g, false); break;
            case "y800": case "y8": case "gray":
                abu(data, g); break;
            case "y42b": case "yuv422p":
                planar422(data, g); break;
            case "y444": case "yuv444p":
                planar444(data, g); break;
            case "v210":
                v210(data, g); break;
            case "r10k":
                r10k(data, g); break;
            case "raw":
                // 'raw ' QuickTime: tebak dari ukuran persis.
                if (data.length >= (long) w * h * 3)
                    planar444(data, g);
                else
                    planar420(data, g, false);
                break;
            case "":
                dib(data, g); break;
            default:
                rgbPacked(data, g); break;
        }
        return g;
    }

    private void planar420(byte[] d, MesinGambarFormat.Gambar g,
            boolean tukarUv) {
        int w = lebar, h = tinggi;
        int awalC1 = w * h;
        int awalC2 = awalC1 + (w / 2) * (h / 2);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int yy = d[y * w + x] & 0xFF;
                int ci = (y / 2) * (w / 2) + x / 2;
                int u = d[(tukarUv ? awalC2 : awalC1) + ci] & 0xFF;
                int v = d[(tukarUv ? awalC1 : awalC2) + ci] & 0xFF;
                g.argb[y * w + x] =
                        MesinVideoInti.yuvKeArgb(yy, u, v, false);
            }
    }

    private void semiPlanar(byte[] d, MesinGambarFormat.Gambar g,
            boolean tukarUv) {
        int w = lebar, h = tinggi;
        int awalC = w * h;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int yy = d[y * w + x] & 0xFF;
                int ci = awalC + (y / 2) * w + (x / 2) * 2;
                int u = d[ci + (tukarUv ? 1 : 0)] & 0xFF;
                int v = d[ci + (tukarUv ? 0 : 1)] & 0xFF;
                g.argb[y * w + x] =
                        MesinVideoInti.yuvKeArgb(yy, u, v, false);
            }
    }

    private void packed422(byte[] d, MesinGambarFormat.Gambar g,
            boolean uyvy) {
        int w = lebar, h = tinggi;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int i = (y * w + (x & ~1)) * 2;
                int u = d[i + (uyvy ? 0 : 1)] & 0xFF;
                int v = d[i + (uyvy ? 2 : 3)] & 0xFF;
                int yy = d[i + (uyvy ? 1 : 0) + (x & 1) * 2]
                        & 0xFF;
                g.argb[y * w + x] =
                        MesinVideoInti.yuvKeArgb(yy, u, v, false);
            }
    }

    private void planar422(byte[] d, MesinGambarFormat.Gambar g) {
        int w = lebar, h = tinggi;
        int awalU = w * h;
        int awalV = awalU + (w / 2) * h;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int yy = d[y * w + x] & 0xFF;
                int ci = y * (w / 2) + x / 2;
                int u = d[awalU + ci] & 0xFF;
                int v = d[awalV + ci] & 0xFF;
                g.argb[y * w + x] =
                        MesinVideoInti.yuvKeArgb(yy, u, v, false);
            }
    }

    private void planar444(byte[] d, MesinGambarFormat.Gambar g) {
        int w = lebar, h = tinggi;
        int awalU = w * h;
        int awalV = awalU + w * h;
        for (int i = 0; i < w * h; i++) {
            int yy = d[i] & 0xFF;
            int u = d[awalU + i] & 0xFF;
            int v = d[awalV + i] & 0xFF;
            g.argb[i] = MesinVideoInti.yuvKeArgb(yy, u, v, false);
        }
    }

    private void abu(byte[] d, MesinGambarFormat.Gambar g) {
        for (int i = 0; i < lebar * tinggi; i++) {
            int y = d[i] & 0xFF;
            g.argb[i] = 0xFF000000 | (y << 16) | (y << 8) | y;
        }
    }

    /** AVI tak terkompresi: DIB BGR(A), baris bisa terbalik. */
    private void dib(byte[] d, MesinGambarFormat.Gambar g)
            throws Exception {
        int w = lebar, h = tinggi;
        int bytePiksel = bitVideo == 32 ? 4
                : bitVideo == 24 ? 3
                : bitVideo == 16 ? 2
                : bitVideo == 8 ? 1 : 3;
        int langkah = ((w * bytePiksel + 3) / 4) * 4;
        if (d.length < (long) langkah * h)
            throw new Exception("data DIB AVI terlalu pendek");
        for (int y = 0; y < h; y++) {
            int baris = terbalik ? h - 1 - y : y;
            for (int x = 0; x < w; x++) {
                int i = baris * langkah + x * bytePiksel;
                int a = 0xFF, r, gg, b;
                if (bytePiksel == 1) {
                    r = gg = b = d[i] & 0xFF;
                } else if (bytePiksel == 2) {
                    int v = (d[i] & 0xFF)
                            | ((d[i + 1] & 0xFF) << 8);
                    r = ((v >> 10) & 31) * 255 / 31;
                    gg = ((v >> 5) & 31) * 255 / 31;
                    b = (v & 31) * 255 / 31;
                } else {
                    b = d[i] & 0xFF;
                    gg = d[i + 1] & 0xFF;
                    r = d[i + 2] & 0xFF;
                    if (bytePiksel == 4) a = d[i + 3] & 0xFF;
                }
                g.argb[y * w + x] = (a << 24) | (r << 16)
                        | (gg << 8) | b;
            }
        }
    }

    private void rgbPacked(byte[] d, MesinGambarFormat.Gambar g) {
        int w = lebar, h = tinggi;
        boolean empat = format.equals("32bg")
                || format.equals("bgra") || format.equals("argb")
                || format.equals("rgba") || format.equals("abgr");
        int bp = empat ? 4 : 3;
        for (int i = 0; i < w * h; i++) {
            int p = i * bp;
            int a = 0xFF, r, gg, b;
            switch (format) {
                case "rgb24": case "rgba":
                    r = d[p] & 0xFF; gg = d[p + 1] & 0xFF;
                    b = d[p + 2] & 0xFF;
                    if (empat) a = d[p + 3] & 0xFF;
                    break;
                case "argb":
                    a = d[p] & 0xFF; r = d[p + 1] & 0xFF;
                    gg = d[p + 2] & 0xFF; b = d[p + 3] & 0xFF;
                    break;
                case "abgr":
                    a = d[p] & 0xFF; b = d[p + 1] & 0xFF;
                    gg = d[p + 2] & 0xFF; r = d[p + 3] & 0xFF;
                    break;
                default: // 24bg, bgr24, 32bg, bgra
                    b = d[p] & 0xFF; gg = d[p + 1] & 0xFF;
                    r = d[p + 2] & 0xFF;
                    if (empat) a = d[p + 3] & 0xFF;
                    break;
            }
            g.argb[i] = (a << 24) | (r << 16) | (gg << 8) | b;
        }
    }

    /** v210: 10-bit 4:2:2 packed, 6 piksel per 16 byte. */
    private void v210(byte[] d, MesinGambarFormat.Gambar g) {
        int w = lebar, h = tinggi;
        int langkah = (w + 47) / 48 * 128;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int grup = x / 6;
                int i = y * langkah + grup * 16;
                int[] kata = new int[4];
                for (int k = 0; k < 4; k++)
                    kata[k] = (d[i + k * 4] & 0xFF)
                            | ((d[i + k * 4 + 1] & 0xFF) << 8)
                            | ((d[i + k * 4 + 2] & 0xFF) << 16)
                            | ((d[i + k * 4 + 3] & 0xFF) << 24);
                // Susunan kata: Cb0 Y0 Cr0 | Y1 Cb2 Y2 |
                // Cr2 Y3 Cb4 | Y4 Cr4 Y5 (10-bit per komponen).
                int[] komponen = {
                        kata[0] & 1023, (kata[0] >> 10) & 1023,
                        (kata[0] >> 20) & 1023, kata[1] & 1023,
                        (kata[1] >> 10) & 1023,
                        (kata[1] >> 20) & 1023, kata[2] & 1023,
                        (kata[2] >> 10) & 1023,
                        (kata[2] >> 20) & 1023, kata[3] & 1023,
                        (kata[3] >> 10) & 1023,
                        (kata[3] >> 20) & 1023};
                int dalam = x % 6;
                int yy = komponen[dalam * 2 + 1] >> 2;
                int u = komponen[(dalam / 2) * 4] >> 2;
                int v = komponen[(dalam / 2) * 4 + 2] >> 2;
                g.argb[y * w + x] =
                        MesinVideoInti.yuvKeArgb(yy, u, v, false);
            }
    }

    /** r10k: 10-bit RGB packed dalam kata 32-bit big-endian. */
    private void r10k(byte[] d, MesinGambarFormat.Gambar g) {
        for (int i = 0; i < lebar * tinggi; i++) {
            int p = i * 4;
            int kata = ((d[p] & 0xFF) << 24)
                    | ((d[p + 1] & 0xFF) << 16)
                    | ((d[p + 2] & 0xFF) << 8) | (d[p + 3] & 0xFF);
            int r = ((kata >> 22) & 1023) >> 2;
            int gg = ((kata >> 12) & 1023) >> 2;
            int b = ((kata >> 2) & 1023) >> 2;
            g.argb[i] = 0xFF000000 | (r << 16) | (gg << 8) | b;
        }
    }
}
