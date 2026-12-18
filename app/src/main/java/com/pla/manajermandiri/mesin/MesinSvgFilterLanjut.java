package com.pla.manajermandiri.mesin;

/** Primitif filter SVG lanjut: morfologi, konvolusi, turbulensi. */
final class MesinSvgFilterLanjut {
    private MesinSvgFilterLanjut() {}

    private static int jepit(double v) {
        return Math.max(0, Math.min(255, (int) Math.round(v)));
    }

    private static double angka(String s, double bawaan) {
        if (s == null) return bawaan;
        try { return Double.parseDouble(s.trim()); }
        catch (Exception e) { return bawaan; }
    }

    static int[] morfologi(int[] masuk, int w, int h,
            int rx, int ry, boolean dilate) {
        if (rx <= 0 && ry <= 0) return masuk.clone();
        int[] hasil = new int[w * h];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int[] terbaik = null;
                for (int dy = -ry; dy <= ry; dy++)
                    for (int dx = -rx; dx <= rx; dx++) {
                        int sx = x + dx, sy = y + dy;
                        if (sx < 0 || sx >= w || sy < 0 || sy >= h)
                            continue;
                        int c = masuk[sy * w + sx];
                        if (terbaik == null) {
                            terbaik = new int[]{(c >> 16) & 0xFF,
                                    (c >> 8) & 0xFF, c & 0xFF,
                                    (c >> 24) & 0xFF};
                        } else {
                            int[] v = {(c >> 16) & 0xFF,
                                    (c >> 8) & 0xFF, c & 0xFF,
                                    (c >> 24) & 0xFF};
                            for (int k = 0; k < 4; k++)
                                terbaik[k] = dilate
                                        ? Math.max(terbaik[k], v[k])
                                        : Math.min(terbaik[k], v[k]);
                        }
                    }
                if (terbaik != null)
                    hasil[y * w + x] = (terbaik[3] << 24)
                            | (terbaik[0] << 16) | (terbaik[1] << 8)
                            | terbaik[2];
            }
        return hasil;
    }

    static int[] konvolusi(MesinSvg.Elemen e, int[] masuk,
            int w, int h) {
        double[] urutan = MesinSvgJalur.angka(
                e.atribut.getOrDefault("order", "3"));
        int ox = urutan.length > 0 ? (int) urutan[0] : 3;
        int oy = urutan.length > 1 ? (int) urutan[1] : ox;
        double[] inti = MesinSvgJalur.angka(
                e.atribut.getOrDefault("kernelMatrix", ""));
        double pembagi = angka(e.atribut.get("divisor"), 0);
        if (pembagi == 0) {
            for (double v : inti) pembagi += v;
            if (pembagi == 0) pembagi = 1;
        }
        double bias = angka(e.atribut.get("bias"), 0) * 255;
        int targetX = (int) angka(e.atribut.get("targetX"), ox / 2);
        int targetY = (int) angka(e.atribut.get("targetY"), oy / 2);
        boolean jagaAlfa = "true".equals(
                e.atribut.get("preserveAlpha"));
        int[] hasil = new int[w * h];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                double[] acc = new double[4];
                for (int ky = 0; ky < oy; ky++)
                    for (int kx = 0; kx < ox; kx++) {
                        int idx = ky * ox + kx;
                        if (idx >= inti.length) continue;
                        // Kernel dibalik seperti spesifikasi.
                        double bobot = inti[(oy - 1 - ky) * ox
                                + (ox - 1 - kx)];
                        int sx = Math.max(0, Math.min(w - 1,
                                x + kx - targetX));
                        int sy = Math.max(0, Math.min(h - 1,
                                y + ky - targetY));
                        int c = masuk[sy * w + sx];
                        acc[0] += ((c >> 16) & 0xFF) * bobot;
                        acc[1] += ((c >> 8) & 0xFF) * bobot;
                        acc[2] += (c & 0xFF) * bobot;
                        acc[3] += ((c >> 24) & 0xFF) * bobot;
                    }
                int a = jagaAlfa ? (masuk[y * w + x] >> 24) & 0xFF
                        : jepit(acc[3] / pembagi + bias);
                hasil[y * w + x] = (a << 24)
                        | (jepit(acc[0] / pembagi + bias) << 16)
                        | (jepit(acc[1] / pembagi + bias) << 8)
                        | jepit(acc[2] / pembagi + bias);
            }
        return hasil;
    }

    static int[] pindah(int[] masuk, int[] peta, int w, int h,
            double skala, int kanalX, int kanalY) {
        int[] hasil = new int[w * h];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int c = peta[y * w + x];
                double dx = skala * (((c >> kanalX) & 0xFF) / 255.0 - 0.5);
                double dy = skala * (((c >> kanalY) & 0xFF) / 255.0 - 0.5);
                int sx = Math.max(0, Math.min(w - 1,
                        (int) Math.round(x + dx)));
                int sy = Math.max(0, Math.min(h - 1,
                        (int) Math.round(y + dy)));
                hasil[y * w + x] = masuk[sy * w + sx];
            }
        return hasil;
    }

    static int[] turbulensi(MesinSvg.Elemen e, int w, int h,
            double skala) {
        double[] bf = MesinSvgJalur.angka(
                e.atribut.getOrDefault("baseFrequency", "0"));
        double fx = bf.length > 0 ? bf[0] : 0;
        double fy = bf.length > 1 ? bf[1] : fx;
        int oktaf = (int) angka(e.atribut.get("numOctaves"), 1);
        long benih = (long) angka(e.atribut.get("seed"), 0);
        boolean fraktal = !"turbulence".equals(e.atribut.get("type"));
        int[] hasil = new int[w * h];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int[] c = new int[4];
                for (int kanal = 0; kanal < 4; kanal++) {
                    double total = 0, amp = 1, norm = 0;
                    double frekX = fx / Math.max(0.001, skala);
                    double frekY = fy / Math.max(0.001, skala);
                    for (int o = 0; o < Math.max(1, oktaf); o++) {
                        double n = derau(x * frekX, y * frekY,
                                benih + kanal * 131L + o * 17L);
                        total += amp * (fraktal ? n : Math.abs(n * 2 - 1));
                        norm += amp;
                        amp /= 2;
                        frekX *= 2;
                        frekY *= 2;
                    }
                    c[kanal] = jepit(total / norm * 255);
                }
                hasil[y * w + x] = (c[3] << 24) | (c[0] << 16)
                        | (c[1] << 8) | c[2];
            }
        return hasil;
    }

    static double derau(double x, double y, long benih) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        double fx = x - ix, fy = y - iy;
        double ux = fx * fx * (3 - 2 * fx);
        double uy = fy * fy * (3 - 2 * fy);
        double a = acak(ix, iy, benih), b = acak(ix + 1, iy, benih);
        double c = acak(ix, iy + 1, benih);
        double d = acak(ix + 1, iy + 1, benih);
        return a + (b - a) * ux + (c - a) * uy
                + (a - b - c + d) * ux * uy;
    }

    static double acak(int x, int y, long benih) {
        long v = benih + x * 374761393L + y * 668265263L;
        v = (v ^ (v >> 13)) * 1274126177L;
        return ((v ^ (v >> 16)) & 0xFFFF) / 65535.0;
    }}
