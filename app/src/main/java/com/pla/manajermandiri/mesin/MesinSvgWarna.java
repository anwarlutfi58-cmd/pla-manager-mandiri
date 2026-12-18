package com.pla.manajermandiri.mesin;

import java.util.HashMap;
import java.util.Map;

/** Warna SVG/CSS: nama, #rgb/#rrggbb/#rrggbbaa, rgb()/rgba(),
 * hsl()/hsla(), transparent, currentColor (hitam). */
final class MesinSvgWarna {
    private MesinSvgWarna() {}

    private static final Map<String, Integer> NAMA = new HashMap<>();
    static {
        Object[][] daftar = {
            {"black",0x000000},{"silver",0xC0C0C0},{"gray",0x808080},
            {"grey",0x808080},{"white",0xFFFFFF},{"maroon",0x800000},
            {"red",0xFF0000},{"purple",0x800080},{"fuchsia",0xFF00FF},
            {"magenta",0xFF00FF},{"green",0x008000},{"lime",0x00FF00},
            {"olive",0x808000},{"yellow",0xFFFF00},{"navy",0x000080},
            {"blue",0x0000FF},{"teal",0x008080},{"aqua",0x00FFFF},
            {"cyan",0x00FFFF},{"orange",0xFFA500},{"pink",0xFFC0CB},
            {"brown",0xA52A2A},{"gold",0xFFD700},{"violet",0xEE82EE},
            {"indigo",0x4B0082},{"coral",0xFF7F50},{"salmon",0xFA8072},
            {"khaki",0xF0E68C},{"beige",0xF5F5DC},{"ivory",0xFFFFF0},
            {"turquoise",0x40E0D0},{"tan",0xD2B48C},{"skyblue",0x87CEEB},
            {"lavender",0xE6E6FA},{"plum",0xDDA0DD},{"orchid",0xDA70D6},
            {"crimson",0xDC143C},{"tomato",0xFF6347},{"hotpink",0xFF69B4},
            {"deeppink",0xFF1493},{"darkred",0x8B0000},
            {"darkgreen",0x006400},{"darkblue",0x00008B},
            {"darkgray",0xA9A9A9},{"darkgrey",0xA9A9A9},
            {"lightgray",0xD3D3D3},{"lightgrey",0xD3D3D3},
            {"lightblue",0xADD8E6},{"lightgreen",0x90EE90},
            {"forestgreen",0x228B22},{"seagreen",0x2E8B57},
            {"royalblue",0x4169E1},{"steelblue",0x4682B4},
            {"slategray",0x708090},{"dimgray",0x696969},
            {"firebrick",0xB22222},{"chocolate",0xD2691E},
            {"peru",0xCD853F},{"sienna",0xA0522D},{"saddlebrown",0x8B4513},
            {"sandybrown",0xF4A460},{"wheat",0xF5DEB3},
            {"snow",0xFFFAFA},{"mintcream",0xF5FFFA},
            {"honeydew",0xF0FFF0},{"azure",0xF0FFFF},
            {"aliceblue",0xF0F8FF},{"ghostwhite",0xF8F8FF},
            {"whitesmoke",0xF5F5F5},{"linen",0xFAF0E6},
            {"oldlace",0xFDF5E6},{"papayawhip",0xFFEFD5},
            {"peachpuff",0xFFDAB9},{"mistyrose",0xFFE4E1},
            {"lavenderblush",0xFFF0F5},{"seashell",0xFFF5EE},
            {"cornsilk",0xFFF8DC},{"lemonchiffon",0xFFFACD},
            {"floralwhite",0xFFFAF0},{"antiquewhite",0xFAEBD7},
            {"bisque",0xFFE4C4},{"blanchedalmond",0xFFEBCD},
            {"burlywood",0xDEB887},{"darkkhaki",0xBDB76B},
            {"goldenrod",0xDAA520},{"darkgoldenrod",0xB8860B},
            {"rosybrown",0xBC8F8F},{"indianred",0xCD5C5C},
            {"lightcoral",0xF08080},{"darksalmon",0xE9967A},
            {"lightsalmon",0xFFA07A},{"orangered",0xFF4500},
            {"darkorange",0xFF8C00},{"limegreen",0x32CD32},
            {"mediumseagreen",0x3CB371},{"springgreen",0x00FF7F},
            {"mediumspringgreen",0x00FA9A},{"palegreen",0x98FB98},
            {"darkseagreen",0x8FBC8F},{"mediumaquamarine",0x66CDAA},
            {"aquamarine",0x7FFFD4},{"paleturquoise",0xAFEEEE},
            {"lightcyan",0xE0FFFF},{"powderblue",0xB0E0E6},
            {"lightsteelblue",0xB0C4DE},{"cornflowerblue",0x6495ED},
            {"deepskyblue",0x00BFFF},{"dodgerblue",0x1E90FF},
            {"mediumblue",0x0000CD},{"midnightblue",0x191970},
            {"darkslateblue",0x483D8B},{"slateblue",0x6A5ACD},
            {"mediumslateblue",0x7B68EE},{"mediumpurple",0x9370DB},
            {"blueviolet",0x8A2BE2},{"darkviolet",0x9400D3},
            {"darkorchid",0x9932CC},{"mediumorchid",0xBA55D3},
            {"thistle",0xD8BFD8},{"lightpink",0xFFB6C1},
            {"palevioletred",0xDB7093},{"mediumvioletred",0xC71585},
            {"darkmagenta",0x8B008B},{"darkcyan",0x008B8B},
            {"lightseagreen",0x20B2AA},{"cadetblue",0x5F9EA0},
            {"darkturquoise",0x00CED1},{"mediumturquoise",0x48D1CC},
            {"lightslategray",0x778899},{"darkslategray",0x2F4F4F},
            {"darkolivegreen",0x556B2F},{"olivedrab",0x6B8E23},
            {"yellowgreen",0x9ACD32},{"chartreuse",0x7FFF00},
            {"lawngreen",0x7CFC00},{"greenyellow",0xADFF2F},
            {"darkslategrey",0x2F4F4F},{"lightslategrey",0x778899},
            {"slategrey",0x708090},{"dimgrey",0x696969},
            {"rebeccapurple",0x663399},
        };
        for (Object[] e : daftar)
            NAMA.put((String) e[0], 0xFF000000 | (Integer) e[1]);
    }

    static int urai(String nilai) {
        if (nilai == null) return 0xFF000000;
        nilai = nilai.trim().toLowerCase(java.util.Locale.US);
        if (nilai.equals("none") || nilai.equals("transparent"))
            return 0;
        if (nilai.equals("currentcolor")) return 0xFF000000;
        Integer nama = NAMA.get(nilai);
        if (nama != null) return nama;
        if (nilai.startsWith("#")) {
            String hex = nilai.substring(1);
            try {
                if (hex.length() == 3)
                    return 0xFF000000
                            | (ganda(hex.charAt(0)) << 16)
                            | (ganda(hex.charAt(1)) << 8)
                            | ganda(hex.charAt(2));
                if (hex.length() == 4)
                    return (ganda(hex.charAt(3)) << 24)
                            | (ganda(hex.charAt(0)) << 16)
                            | (ganda(hex.charAt(1)) << 8)
                            | ganda(hex.charAt(2));
                if (hex.length() == 6)
                    return 0xFF000000 | Integer.parseInt(hex, 16);
                if (hex.length() == 8) {
                    long v = Long.parseLong(hex, 16);
                    return (int) ((v & 0xFF) << 24 | (v >> 8));
                }
            } catch (Exception ignored) {}
            return 0xFF000000;
        }
        if (nilai.startsWith("rgb")) {
            double[] a = MesinSvgJalur.angka(nilai);
            if (a.length >= 3) {
                boolean persen = nilai.contains("%");
                int r = kanal(a[0], persen), g = kanal(a[1], persen);
                int b = kanal(a[2], persen);
                int alfa = a.length >= 4
                        ? (int) Math.round(Math.max(0, Math.min(1,
                                a[3] > 1 ? a[3] / 100 : a[3])) * 255)
                        : 255;
                return (alfa << 24) | (r << 16) | (g << 8) | b;
            }
        }
        if (nilai.startsWith("hsl")) {
            double[] a = MesinSvgJalur.angka(nilai);
            if (a.length >= 3) {
                double h = ((a[0] % 360) + 360) % 360 / 360;
                double s = Math.max(0, Math.min(1, a[1] / 100));
                double l = Math.max(0, Math.min(1, a[2] / 100));
                double c = (1 - Math.abs(2 * l - 1)) * s;
                double x = c * (1 - Math.abs(h * 6 % 2 - 1));
                double m = l - c / 2;
                double r, g, b;
                if (h < 1.0 / 6) { r = c; g = x; b = 0; }
                else if (h < 2.0 / 6) { r = x; g = c; b = 0; }
                else if (h < 3.0 / 6) { r = 0; g = c; b = x; }
                else if (h < 4.0 / 6) { r = 0; g = x; b = c; }
                else if (h < 5.0 / 6) { r = x; g = 0; b = c; }
                else { r = c; g = 0; b = x; }
                int alfa = a.length >= 4
                        ? (int) Math.round(Math.max(0, Math.min(1,
                                a[3] > 1 ? a[3] / 100 : a[3])) * 255)
                        : 255;
                return (alfa << 24)
                        | ((int) Math.round((r + m) * 255) << 16)
                        | ((int) Math.round((g + m) * 255) << 8)
                        | (int) Math.round((b + m) * 255);
            }
        }
        return 0xFF000000;
    }

    private static int ganda(char c) {
        int v = Character.digit(c, 16);
        return v < 0 ? 0 : v * 17;
    }

    private static int kanal(double v, boolean persen) {
        double hasil = persen ? v * 255 / 100 : v;
        return Math.max(0, Math.min(255, (int) Math.round(hasil)));
    }
}
