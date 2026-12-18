package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.List;

/**
 * Geometri SVG tulisan sendiri: pengurai path (M/L/H/V/C/S/Q/T/
 * A/Z), perataan kurva, transformasi afine, dan rasterisasi
 * isi (nonzero/evenodd) serta garis tepi ke piksel ARGB dengan
 * supersampling 2x2 untuk tepi halus.
 */
final class MesinSvgJalur {
    private MesinSvgJalur() {}

    /** Matriks afine [a c e; b d f]. */
    static double[] identitas() { return new double[]{1, 0, 0, 1, 0, 0}; }

    static double[] kali(double[] m, double[] n) {
        return new double[]{
            m[0] * n[0] + m[2] * n[1],
            m[1] * n[0] + m[3] * n[1],
            m[0] * n[2] + m[2] * n[3],
            m[1] * n[2] + m[3] * n[3],
            m[0] * n[4] + m[2] * n[5] + m[4],
            m[1] * n[4] + m[3] * n[5] + m[5]};
    }

    static double[] terapkan(double[] m, double x, double y) {
        return new double[]{m[0] * x + m[2] * y + m[4],
                m[1] * x + m[3] * y + m[5]};
    }

    static double skalaRata(double[] m) {
        return Math.sqrt(Math.abs(m[0] * m[3] - m[1] * m[2]));
    }

    /** Urai atribut transform SVG menjadi matriks. */
    static double[] uraiTransform(String s) {
        double[] hasil = identitas();
        if (s == null) return hasil;
        int i = 0;
        while (i < s.length()) {
            int buka = s.indexOf('(', i);
            if (buka < 0) break;
            String nama = s.substring(i, buka).trim();
            int tutup = s.indexOf(')', buka);
            if (tutup < 0) break;
            double[] a = angka(s.substring(buka + 1, tutup));
            double[] m = identitas();
            switch (nama) {
                case "matrix":
                    if (a.length >= 6) m = new double[]{a[0], a[1], a[2],
                            a[3], a[4], a[5]};
                    break;
                case "translate":
                    m[4] = a.length > 0 ? a[0] : 0;
                    m[5] = a.length > 1 ? a[1] : 0;
                    break;
                case "scale":
                    m[0] = a.length > 0 ? a[0] : 1;
                    m[3] = a.length > 1 ? a[1] : m[0];
                    break;
                case "rotate": {
                    double rad = Math.toRadians(a.length > 0 ? a[0] : 0);
                    double cos = Math.cos(rad), sin = Math.sin(rad);
                    m = new double[]{cos, sin, -sin, cos, 0, 0};
                    if (a.length >= 3) {
                        double[] ke = identitas();
                        ke[4] = a[1]; ke[5] = a[2];
                        double[] dari = identitas();
                        dari[4] = -a[1]; dari[5] = -a[2];
                        m = kali(kali(ke, m), dari);
                    }
                    break;
                }
                case "skewX":
                    m[2] = Math.tan(Math.toRadians(a.length > 0 ? a[0] : 0));
                    break;
                case "skewY":
                    m[1] = Math.tan(Math.toRadians(a.length > 0 ? a[0] : 0));
                    break;
                default: break;
            }
            hasil = kali(hasil, m);
            i = tutup + 1;
        }
        return hasil;
    }

    static double[] angka(String s) {
        List<Double> daftar = new ArrayList<>();
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '-' || c == '+' || c == '.' || Character.isDigit(c)) {
                int j = i + 1;
                boolean titik = c == '.', exp = false;
                while (j < s.length()) {
                    char k = s.charAt(j);
                    if (Character.isDigit(k)) j++;
                    else if (k == '.' && !titik && !exp) { titik = true; j++; }
                    else if ((k == 'e' || k == 'E') && !exp) {
                        exp = true; j++;
                        if (j < s.length() && (s.charAt(j) == '-'
                                || s.charAt(j) == '+')) j++;
                    } else if ((k == '-' || k == '+') && j > i
                            && (s.charAt(j - 1) == 'e'
                            || s.charAt(j - 1) == 'E')) j++;
                    else break;
                }
                try { daftar.add(Double.parseDouble(s.substring(i, j))); }
                catch (Exception ignored) {}
                i = j;
            } else i++;
        }
        double[] hasil = new double[daftar.size()];
        for (int k = 0; k < hasil.length; k++) hasil[k] = daftar.get(k);
        return hasil;
    }

    /** Subpath hasil urai: daftar titik [x,y,...] + tertutup. */
    static final class Subpath {
        final List<double[]> titik = new ArrayList<>();
        boolean tertutup;
    }

    static List<Subpath> uraiPath(String d) {
        List<Subpath> hasil = new ArrayList<>();
        if (d == null) return hasil;
        List<Object> token = new ArrayList<>();
        int i = 0;
        while (i < d.length()) {
            char c = d.charAt(i);
            if (Character.isLetter(c)) { token.add(c); i++; }
            else if (c == '-' || c == '+' || c == '.'
                    || Character.isDigit(c)) {
                int j = i + 1;
                boolean titik = c == '.', exp = false;
                while (j < d.length()) {
                    char k = d.charAt(j);
                    if (Character.isDigit(k)) j++;
                    else if (k == '.' && !titik && !exp) { titik = true; j++; }
                    else if ((k == 'e' || k == 'E') && !exp) {
                        exp = true; j++;
                        if (j < d.length() && (d.charAt(j) == '-'
                                || d.charAt(j) == '+')) j++;
                    } else break;
                }
                try { token.add(Double.parseDouble(d.substring(i, j))); }
                catch (Exception ignored) {}
                i = j;
            } else i++;
        }
        Subpath kini = null;
        double x = 0, y = 0, awalX = 0, awalY = 0;
        double kontrolX = 0, kontrolY = 0;
        char perintah = 0;
        int p = 0;
        while (p < token.size()) {
            if (token.get(p) instanceof Character) {
                perintah = (Character) token.get(p);
                p++;
                if (perintah == 'Z' || perintah == 'z') {
                    if (kini != null) {
                        kini.tertutup = true;
                        x = awalX; y = awalY;
                    }
                    perintah = 0;
                    continue;
                }
            }
            if (perintah == 0) break;
            boolean relatif = Character.isLowerCase(perintah);
            char cmd = Character.toUpperCase(perintah);
            int butuh = cmd == 'H' || cmd == 'V' ? 1
                    : cmd == 'C' ? 6 : cmd == 'S' || cmd == 'Q' ? 4
                    : cmd == 'A' ? 7 : 2;
            double[] a = new double[butuh];
            boolean cukup = true;
            for (int k = 0; k < butuh; k++) {
                if (p >= token.size()
                        || !(token.get(p) instanceof Double)) {
                    cukup = false; break;
                }
                a[k] = (Double) token.get(p++);
            }
            if (!cukup) break;
            double dx = relatif ? x : 0, dy = relatif ? y : 0;
            switch (cmd) {
                case 'M': {
                    x = a[0] + dx; y = a[1] + dy;
                    awalX = x; awalY = y;
                    kini = new Subpath();
                    kini.titik.add(new double[]{x, y});
                    hasil.add(kini);
                    perintah = relatif ? 'l' : 'L';
                    kontrolX = x; kontrolY = y;
                    break;
                }
                case 'L':
                    x = a[0] + dx; y = a[1] + dy;
                    tambah(kini, x, y);
                    kontrolX = x; kontrolY = y;
                    break;
                case 'H':
                    x = a[0] + dx;
                    tambah(kini, x, y);
                    kontrolX = x; kontrolY = y;
                    break;
                case 'V':
                    y = a[0] + dy;
                    tambah(kini, x, y);
                    kontrolX = x; kontrolY = y;
                    break;
                case 'C': {
                    double x1 = a[0] + dx, y1 = a[1] + dy;
                    double x2 = a[2] + dx, y2 = a[3] + dy;
                    double x3 = a[4] + dx, y3 = a[5] + dy;
                    kubik(kini, x, y, x1, y1, x2, y2, x3, y3);
                    kontrolX = x2; kontrolY = y2;
                    x = x3; y = y3;
                    break;
                }
                case 'S': {
                    double x1 = 2 * x - kontrolX, y1 = 2 * y - kontrolY;
                    double x2 = a[0] + dx, y2 = a[1] + dy;
                    double x3 = a[2] + dx, y3 = a[3] + dy;
                    kubik(kini, x, y, x1, y1, x2, y2, x3, y3);
                    kontrolX = x2; kontrolY = y2;
                    x = x3; y = y3;
                    break;
                }
                case 'Q': {
                    double x1 = a[0] + dx, y1 = a[1] + dy;
                    double x2 = a[2] + dx, y2 = a[3] + dy;
                    kuadrat(kini, x, y, x1, y1, x2, y2);
                    kontrolX = x1; kontrolY = y1;
                    x = x2; y = y2;
                    break;
                }
                case 'T': {
                    double x1 = 2 * x - kontrolX, y1 = 2 * y - kontrolY;
                    double x2 = a[0] + dx, y2 = a[1] + dy;
                    kuadrat(kini, x, y, x1, y1, x2, y2);
                    kontrolX = x1; kontrolY = y1;
                    x = x2; y = y2;
                    break;
                }
                case 'A': {
                    double x2 = a[5] + dx, y2 = a[6] + dy;
                    busur(kini, x, y, a[0], a[1], a[2], a[3] != 0,
                            a[4] != 0, x2, y2);
                    x = x2; y = y2;
                    kontrolX = x; kontrolY = y;
                    break;
                }
                default: break;
            }
            if (kini == null) {
                kini = new Subpath();
                kini.titik.add(new double[]{x, y});
                hasil.add(kini);
            }
        }
        return hasil;
    }

    private static void tambah(Subpath s, double x, double y) {
        if (s != null) s.titik.add(new double[]{x, y});
    }

    private static void kubik(Subpath s, double x0, double y0,
            double x1, double y1, double x2, double y2,
            double x3, double y3) {
        int langkah = 24;
        for (int i = 1; i <= langkah; i++) {
            double t = i / (double) langkah, u = 1 - t;
            double x = u * u * u * x0 + 3 * u * u * t * x1
                    + 3 * u * t * t * x2 + t * t * t * x3;
            double y = u * u * u * y0 + 3 * u * u * t * y1
                    + 3 * u * t * t * y2 + t * t * t * y3;
            tambah(s, x, y);
        }
    }

    private static void kuadrat(Subpath s, double x0, double y0,
            double x1, double y1, double x2, double y2) {
        int langkah = 20;
        for (int i = 1; i <= langkah; i++) {
            double t = i / (double) langkah, u = 1 - t;
            tambah(s, u * u * x0 + 2 * u * t * x1 + t * t * x2,
                    u * u * y0 + 2 * u * t * y1 + t * t * y2);
        }
    }

    private static void busur(Subpath s, double x1, double y1,
            double rx, double ry, double putarDerajat, boolean besar,
            boolean sapu, double x2, double y2) {
        if (rx == 0 || ry == 0) { tambah(s, x2, y2); return; }
        rx = Math.abs(rx); ry = Math.abs(ry);
        double phi = Math.toRadians(putarDerajat % 360);
        double cosPhi = Math.cos(phi), sinPhi = Math.sin(phi);
        double dx = (x1 - x2) / 2, dy = (y1 - y2) / 2;
        double x1p = cosPhi * dx + sinPhi * dy;
        double y1p = -sinPhi * dx + cosPhi * dy;
        double lambda = x1p * x1p / (rx * rx) + y1p * y1p / (ry * ry);
        if (lambda > 1) {
            rx *= Math.sqrt(lambda); ry *= Math.sqrt(lambda);
        }
        double tanda = besar != sapu ? 1 : -1;
        double atas = rx * rx * ry * ry - rx * rx * y1p * y1p
                - ry * ry * x1p * x1p;
        double bawah = rx * rx * y1p * y1p + ry * ry * x1p * x1p;
        double faktor = tanda * Math.sqrt(Math.max(0, atas / bawah));
        double cxp = faktor * rx * y1p / ry;
        double cyp = -faktor * ry * x1p / rx;
        double cx = cosPhi * cxp - sinPhi * cyp + (x1 + x2) / 2;
        double cy = sinPhi * cxp + cosPhi * cyp + (y1 + y2) / 2;
        double sudutAwal = sudut(1, 0, (x1p - cxp) / rx, (y1p - cyp) / ry);
        double sudutSapuan = sudut((x1p - cxp) / rx, (y1p - cyp) / ry,
                (-x1p - cxp) / rx, (-y1p - cyp) / ry);
        if (!sapu && sudutSapuan > 0) sudutSapuan -= 2 * Math.PI;
        if (sapu && sudutSapuan < 0) sudutSapuan += 2 * Math.PI;
        int langkah = Math.max(8, (int) (Math.abs(sudutSapuan) * 24));
        for (int i = 1; i <= langkah; i++) {
            double t = sudutAwal + sudutSapuan * i / langkah;
            double ex = rx * Math.cos(t), ey = ry * Math.sin(t);
            tambah(s, cx + cosPhi * ex - sinPhi * ey,
                    cy + sinPhi * ex + cosPhi * ey);
        }
    }

    private static double sudut(double ux, double uy, double vx, double vy) {
        double dot = ux * vx + uy * vy;
        double panjang = Math.sqrt((ux * ux + uy * uy)
                * (vx * vx + vy * vy));
        double a = Math.acos(Math.max(-1, Math.min(1, dot / panjang)));
        return ux * vy - uy * vx < 0 ? -a : a;
    }

}
