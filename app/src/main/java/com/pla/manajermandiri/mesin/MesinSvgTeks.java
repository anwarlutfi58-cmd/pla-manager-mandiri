package com.pla.manajermandiri.mesin;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Huruf garis tulisan sendiri untuk teks SVG: kisi 6x10
 * (garis dasar y=10, turun sampai 13), dirender sebagai
 * jalur garis oleh perender SVG. Huruf beraksen Latin
 * disederhanakan ke huruf dasarnya.
 */
final class MesinSvgTeks {
    private MesinSvgTeks() {}

    private static final Map<Character, String> GLIF = new HashMap<>();
    static {
        String[] data = {
            "A|0,10 3,0 6,10;1.2,6.5 4.8,6.5",
            "B|0,0 0,10;0,0 3.5,0 5,1.5 5,3.5 3.5,5 0,5;"
                    + "3.5,5 5.5,6.5 5.5,8.5 3.5,10 0,10",
            "C|5.5,2 3.5,0 1.5,1 0,3 0,7 1.5,9 3.5,10 5.5,8",
            "D|0,0 0,10;0,0 3,0 5.5,2.5 5.5,7.5 3,10 0,10",
            "E|5.5,0 0,0 0,10 5.5,10;0,5 4,5",
            "F|5.5,0 0,0 0,10;0,5 4,5",
            "G|5.5,2 3.5,0 1,1 0,3.5 0,7 1.5,9.5 4,10 6,8.5 6,6 3.5,6",
            "H|0,0 0,10;6,0 6,10;0,5 6,5",
            "I|3,0 3,10;1,0 5,0;1,10 5,10",
            "J|6,0 6,7.5 4.5,10 2,10 0.5,8.5",
            "K|0,0 0,10;5.5,0 0.5,5.5;1.8,4.2 5.5,10",
            "L|0,0 0,10 5.5,10",
            "M|0,10 0,0 3,5 6,0 6,10",
            "N|0,10 0,0 6,10 6,0",
            "O|3,0 5.5,1.5 6,5 5.5,8.5 3,10 0.5,8.5 0,5 0.5,1.5 3,0",
            "P|0,10 0,0 4,0 6,2 6,4 4,6 0,6",
            "Q|3,0 5.5,1.5 6,5 5.5,8.5 3,10 0.5,8.5 0,5 0.5,1.5 3,0;"
                    + "4,7.5 6.5,10.5",
            "R|0,10 0,0 4,0 6,2 6,4 4,6 0,6;3.5,6 6,10",
            "S|5.5,1.5 3.5,0 1,1 0.5,3 2,5 4.5,6 5.5,8 4,10 1,9.5 0,8",
            "T|0,0 6,0;3,0 3,10",
            "U|0,0 0,7.5 1.5,10 4.5,10 6,7.5 6,0",
            "V|0,0 3,10 6,0",
            "W|0,0 1.5,10 3,4 4.5,10 6,0",
            "X|0,0 6,10;6,0 0,10",
            "Y|0,0 3,4.5 6,0;3,4.5 3,10",
            "Z|0,0 6,0 0,10 6,10",
            "a|5.5,3.5 5.5,10;5.5,5.5 3.5,3.5 1,4.5 0.5,7 1.5,9.5 4,10 5.5,8.5",
            "b|0,0 0,10;0,5.5 2.5,3.5 5,4.5 5.5,7 4.5,9.5 1.5,10 0,8.5",
            "c|5,4.5 3,3.5 1,4.5 0.5,7 1.5,9.5 3.5,10 5.5,8.5",
            "d|5.5,0 5.5,10;5.5,5.5 3,3.5 0.8,4.5 0.5,7 1.5,9.5 4,10 5.5,8.5",
            "e|0.5,6.5 5.5,6.5 5,4.2 2.5,3.5 0.8,5 0.5,8 2,10 5,9",
            "f|5,1 3.5,0 2,1 2,10;0.5,4 4,4",
            "g|5.5,3.5 5.5,9 4,12.5 1,12.5 0,11;"
                    + "5.5,5.5 3,3.5 0.8,4.5 0.5,7 1.5,9.5 4,10 5.5,8.5",
            "h|0,0 0,10;0,5.5 2.5,3.5 5,4 5.5,6 5.5,10",
            "i|3,3.5 3,10;3,0.6 3,1.4",
            "j|4.5,3.5 4.5,10 3,12.5 0.5,12;4.5,0.6 4.5,1.4",
            "k|0,0 0,10;5,3.5 0.8,7;2,6 5.5,10",
            "l|3,0 3,10",
            "m|0,10 0,3.5;0,5.5 1.8,3.5 3,5 3,10;"
                    + "3,5.5 4.5,3.5 6,5 6,10",
            "n|0,10 0,3.5;0,5.5 2.5,3.5 5,4 5.5,6 5.5,10",
            "o|3,3.5 5.5,4.8 5.5,8 3,10 0.5,8.5 0.5,4.8 3,3.5",
            "p|0,13 0,3.5;0,5.5 2.5,3.5 5,4.5 5.5,7 4,9.5 1.5,10 0,8.5",
            "q|5.5,13 5.5,3.5;5.5,5.5 3,3.5 0.8,4.5 0.5,7 1.5,9.5 4,10 5.5,8.5",
            "r|0,10 0,3.5;0,6 2,4 4.5,3.5",
            "s|5,4.5 3,3.4 1,4.2 1.2,6.2 4.5,7.2 5,9 3,10.2 0.8,9",
            "t|3,1.5 3,9 4.5,10;0.8,4 5.2,4",
            "u|0,3.5 0,8.5 2,10 4.5,9.5 5.5,7.5 5.5,3.5;5.5,10 5.5,8",
            "v|0,3.5 3,10 6,3.5",
            "w|0,3.5 1.5,10 3,5.5 4.5,10 6,3.5",
            "x|0.5,3.5 5.5,10;5.5,3.5 0.5,10",
            "y|0,3.5 3,7.5 6,3.5;3,7.5 2,12.5 0,13",
            "z|0.5,3.5 5.5,3.5 0.5,10 5.5,10",
            "0|3,0 5.5,1.5 6,5 5.5,8.5 3,10 0.5,8.5 0,5 0.5,1.5 3,0",
            "1|2,2 4,0 4,10;1.5,10 5.5,10",
            "2|1,2 3,0 5.5,1.5 5.5,4 0.5,10 6,10",
            "3|1,1.5 3.5,0 5.5,2 4,5 2,5;4,5 5.8,7 4.5,10 1,9.5",
            "4|4.5,10 4.5,0 0,7 6,7",
            "5|5.5,0 1,0 0.8,4.5 3.5,4 5.8,6 5,9.5 1,10 0.2,8.5",
            "6|5,1.5 2.5,0.5 0.8,4 0.5,8 2.5,10 5,9.5 5.8,7 4,4.8 1,5.5",
            "7|0,0 6,0 3,10",
            "8|3,5 1,3.5 1.5,0.8 4.5,0.8 5,3.5 3,5 5.5,7 5,9.5 1,9.5 0.5,7 3,5",
            "9|1,8.5 3.5,9.5 5.2,6 5.5,2 3.5,0.2 0.8,1 0.2,3.5 2,5.2 5,4.5",
            ".|3,9.4 3,10.2",
            ",|3.4,9.2 2.6,11",
            ":|3,4 3,4.8;3,9.2 3,10",
            ";|3,4 3,4.8;3.4,9.2 2.6,11",
            "!|3,0.5 3,7.5;3,9.4 3,10.2",
            "?|1,2 3,0.2 5.2,1.5 5,4 3,5.5 3,7.5;3,9.4 3,10.2",
            "'|3.4,0.5 2.8,2.5",
            "\"|1.8,0.5 1.4,2.5;4.2,0.5 3.8,2.5",
            "-|0.8,5.5 5.2,5.5",
            "_|0,11 6,11",
            "/|1,10.5 5,0",
            "\\|1,0 5,10.5",
            "(|4.5,0 2,2.5 2,7.5 4.5,10.5",
            ")|1.5,0 4,2.5 4,7.5 1.5,10.5",
            "[|4.5,0 2,0 2,10.5 4.5,10.5",
            "]|1.5,0 4,0 4,10.5 1.5,10.5",
            "{|4.5,0 2.5,1 2.5,4 1,5.2 2.5,6.4 2.5,9.5 4.5,10.5",
            "}|1.5,0 3.5,1 3.5,4 5,5.2 3.5,6.4 3.5,9.5 1.5,10.5",
            "@|5.5,8.5 5.5,4 4,2 1.5,3 1,6.5 2.5,8.5 4.5,8 5,6 3.8,5 2.8,6.2 3.8,7.5 6,9.5 4,11 0.5,10 0,5 2,0.5 5.5,1.5",
            "#|2,0 1.4,10;4.8,0 4.2,10;0,3.5 6,3.5;0,7 6,7",
            "%|5.5,0.5 0.5,10;1.8,0.5 3.2,1.8 1.8,3.2 0.6,1.8 1.8,0.5;"
                    + "4.2,7 5.6,8.4 4.2,9.8 3,8.4 4.2,7",
            "&|5.5,9.5 1.5,5.5 1,2 3,0.2 4.8,2 3,5 0.5,8 2,10.2 4.5,9 6,7",
            "*|3,1 3,8;0.8,2.8 5.2,6.2;5.2,2.8 0.8,6.2",
            "+|3,1.5 3,9;0.5,5.2 5.5,5.2",
            "=|0.5,3.8 5.5,3.8;0.5,7 5.5,7",
            "<|5.5,1 0.5,5.2 5.5,9.5",
            ">|0.5,1 5.5,5.2 0.5,9.5",
            "||3,0 3,10.5",
            "~|0,5.5 1.8,3.8 3.8,7 6,5",
            "^|1,4 3,1.5 5,4",
            "`|2.6,0.5 3.4,2.5",
            "$|5.2,1.8 3.2,0.2 1,1.5 1.2,4 4.8,6 5,8.8 2.8,10.2 0.6,8.5;3,0 3,10.5",
        };
        for (String s : data) GLIF.put(s.charAt(0), s.substring(2));
    }

    static double maju(char c, double ukuran, double jarakHuruf) {
        double satuan = ukuran / 10.0;
        double lebar;
        if (c == ' ') lebar = 4;
        else if ("ijl.,:;!'|".indexOf(c) >= 0) lebar = 4;
        else if ("mwMW".indexOf(c) >= 0) lebar = 8;
        else lebar = 7;
        return lebar * satuan + jarakHuruf;
    }

    static double lebarTeks(String teks, double ukuran,
            double jarakHuruf) {
        double total = 0;
        for (int i = 0; i < teks.length(); i++)
            total += maju(teks.charAt(i), ukuran, jarakHuruf);
        return total;
    }

    private static char dasar(char c) {
        if (GLIF.containsKey(c)) return c;
        String s = Normalizer.normalize(String.valueOf(c),
                Normalizer.Form.NFD);
        for (int i = 0; i < s.length(); i++)
            if (GLIF.containsKey(s.charAt(i))) return s.charAt(i);
        if (c == '–' || c == '—') return '-';
        if (c == '‘' || c == '’') return '\'';
        if (c == '“' || c == '”') return '"';
        if (c == '•' || c == '·') return '.';
        return '?';
    }

    /** Jalur satu baris teks; (x,y) titik garis dasar jangkar. */
    static List<MesinSvgJalur.Subpath> jalur(String teks, double x,
            double y, double ukuran, double jarakHuruf,
            boolean miring, String jangkar) {
        double lebar = lebarTeks(teks, ukuran, jarakHuruf);
        double mulaiX = x;
        if ("middle".equals(jangkar)) mulaiX = x - lebar / 2;
        else if ("end".equals(jangkar)) mulaiX = x - lebar;
        List<MesinSvgJalur.Subpath> hasil = new ArrayList<>();
        double kursor = mulaiX;
        for (int i = 0; i < teks.length(); i++) {
            char c = teks.charAt(i);
            hasil.addAll(jalurHuruf(c, kursor, y, ukuran, 0, miring));
            kursor += maju(c, ukuran, jarakHuruf);
        }
        return hasil;
    }

    /** Jalur satu huruf di (x,y garis dasar), putar derajat. */
    static List<MesinSvgJalur.Subpath> jalurHuruf(char c, double x,
            double y, double ukuran, double putarDerajat,
            boolean miring) {
        List<MesinSvgJalur.Subpath> hasil = new ArrayList<>();
        String glif = GLIF.get(dasar(c));
        if (glif == null || c == ' ') return hasil;
        double satuan = ukuran / 10.0;
        double rad = Math.toRadians(putarDerajat);
        double cos = Math.cos(rad), sin = Math.sin(rad);
        for (String garis : glif.split(";")) {
            MesinSvgJalur.Subpath s = new MesinSvgJalur.Subpath();
            for (String titik : garis.trim().split("\\s+")) {
                String[] xy = titik.split(",");
                double gx = Double.parseDouble(xy[0]);
                double gy = Double.parseDouble(xy[1]);
                if (miring) gx += (10 - gy) * 0.18;
                double lx = gx * satuan;
                double ly = (gy - 10) * satuan;
                s.titik.add(new double[]{
                        x + lx * cos - ly * sin,
                        y + lx * sin + ly * cos});
            }
            if (s.titik.size() >= 2) hasil.add(s);
        }
        return hasil;
    }
}
