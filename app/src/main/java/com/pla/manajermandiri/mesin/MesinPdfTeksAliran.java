package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Bagian MesinPdfTeks: parse aliran isi halaman PDF.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinPdfTeks, bukan kelas tersendiri. */
abstract class MesinPdfTeksAliran extends MesinPdfTeksHuruf {

    /**
     * Token aliran isi: byte[] string, String nama/operator/kamus,
     * Double, List. Selain Tj/TJ, ditangani: Do ke Form XObject
     * (teks di dalamnya ikut terbaca persis pembaca lama, dengan
     * sumber/huruf XObject itu sendiri), /ActualText pada BDC
     * (teks pengganti yang dibaca, glif aslinya ditekan), dan celah
     * mendatar antar Tm/Td pada baris yang sama menjadi spasi
     * supaya kata tidak lengket.
     */
    static void parseAliranIsi(byte[] data, Map<String, Huruf> petaHuruf,
                               StringBuilder hasil, Map<Integer, Objek> objek,
                               String sumber, int kedalaman,
                               Set<Integer> xobjectAktif) {
        String s = new String(data, StandardCharsets.ISO_8859_1);
        List<Object> tumpukan = new ArrayList<>();
        Huruf hurufKini = null;
        double ukuranKini = 12;
        double xTerakhir = Double.NaN, yTerakhir = Double.NaN;
        double lebarBarisPerkiraan = 0;
        // Tumpukan konten bertanda: isi /ActualText atau null.
        List<String> tumpukanAktual = new ArrayList<>();
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) { i++; continue; }
            if (c == '%') {
                while (i < s.length() && s.charAt(i) != '\n') i++;
                continue;
            }
            if (c == '(') {
                int[] akhir = new int[1];
                tumpukan.add(bacaStringLiteral(s, i, akhir));
                i = akhir[0];
                continue;
            }
            if (c == '<' && i + 1 < s.length() && s.charAt(i + 1) == '<') {
                int akhir = akhirKamus(s, i);
                tumpukan.add(s.substring(i, akhir));
                i = akhir;
                continue;
            }
            if (c == '<') {
                int tutup = s.indexOf('>', i);
                if (tutup < 0) break;
                tumpukan.add(hexKeByte(s.substring(i + 1, tutup)));
                i = tutup + 1;
                continue;
            }
            if (c == '[') {
                int[] akhir = new int[1];
                tumpukan.add(bacaArray(s, i, akhir));
                i = akhir[0];
                continue;
            }
            if (c == '/') {
                int j = i + 1;
                while (j < s.length() && !Character.isWhitespace(s.charAt(j))
                        && "/<>[](){}".indexOf(s.charAt(j)) < 0) j++;
                tumpukan.add("/" + s.substring(i + 1, j));
                i = j;
                continue;
            }
            int j = i;
            while (j < s.length() && !Character.isWhitespace(s.charAt(j))
                    && "/<>[](){}".indexOf(s.charAt(j)) < 0) j++;
            if (j == i) { i++; continue; }
            String token = s.substring(i, j);
            i = j;
            Double angka = cobaAngka(token);
            if (angka != null) {
                tumpukan.add(angka);
                continue;
            }
            boolean ditekan = false;
            for (String a : tumpukanAktual) if (a != null) ditekan = true;
            // Operator.
            switch (token) {
                case "Tf":
                    for (Object o : tumpukan) {
                        if (o instanceof String && ((String) o).startsWith("/"))
                            hurufKini = petaHuruf.get(((String) o).substring(1));
                        if (o instanceof Double) ukuranKini = (Double) o;
                    }
                    break;
                case "Tj":
                case "'":
                case "\"": {
                    if (!token.equals("Tj")) tambahBarisBaru(hasil);
                    byte[] teks = stringTerakhir(tumpukan);
                    if (teks != null && !ditekan) {
                        String terbaca = dekodeTeksHuruf(teks, hurufKini);
                        hasil.append(terbaca);
                        lebarBarisPerkiraan += terbaca.length() * 0.5 * ukuranKini;
                    }
                    break;
                }
                case "TJ": {
                    for (Object o : tumpukan) {
                        if (o instanceof List) {
                            for (Object bagian : (List<?>) o) {
                                if (bagian instanceof byte[] && !ditekan) {
                                    String terbaca = dekodeTeksHuruf(
                                            (byte[]) bagian, hurufKini);
                                    hasil.append(terbaca);
                                    lebarBarisPerkiraan += terbaca.length()
                                            * 0.5 * ukuranKini;
                                } else if (bagian instanceof Double
                                        && (Double) bagian <= -120
                                        && hasil.length() > 0 && !ditekan) {
                                    char akhir = hasil.charAt(hasil.length() - 1);
                                    if (akhir != ' ' && akhir != '\n') {
                                        hasil.append(' ');
                                        lebarBarisPerkiraan += 0.28 * ukuranKini;
                                    }
                                }
                            }
                        }
                    }
                    break;
                }
                case "Td":
                case "TD": {
                    List<Double> angkaDaftar = angkaDiTumpukan(tumpukan);
                    if (angkaDaftar.size() >= 2) {
                        double tx = angkaDaftar.get(0), ty = angkaDaftar.get(1);
                        if (ty != 0) {
                            tambahBarisBaru(hasil);
                            lebarBarisPerkiraan = 0;
                        } else if (tx > ukuranKini * 0.8 && hasil.length() > 0) {
                            char akhir = hasil.charAt(hasil.length() - 1);
                            if (akhir != ' ' && akhir != '\n') hasil.append(' ');
                        }
                        if (!Double.isNaN(xTerakhir)) xTerakhir += tx;
                        if (!Double.isNaN(yTerakhir)) yTerakhir += ty;
                    }
                    break;
                }
                case "T*":
                    tambahBarisBaru(hasil);
                    lebarBarisPerkiraan = 0;
                    break;
                case "Tm": {
                    List<Double> angkaDaftar = angkaDiTumpukan(tumpukan);
                    if (angkaDaftar.size() >= 6) {
                        double x = angkaDaftar.get(4), y = angkaDaftar.get(5);
                        if (!Double.isNaN(yTerakhir)
                                && Math.abs(y - yTerakhir) > 1) {
                            tambahBarisBaru(hasil);
                        } else if (!Double.isNaN(xTerakhir)
                                && x > xTerakhir + lebarBarisPerkiraan
                                        + ukuranKini * 0.3
                                && hasil.length() > 0) {
                            char akhir = hasil.charAt(hasil.length() - 1);
                            if (akhir != ' ' && akhir != '\n') hasil.append(' ');
                        }
                        xTerakhir = x;
                        yTerakhir = y;
                        lebarBarisPerkiraan = 0;
                    }
                    break;
                }
                case "BT":
                    xTerakhir = Double.NaN;
                    yTerakhir = Double.NaN;
                    lebarBarisPerkiraan = 0;
                    break;
                case "BDC": {
                    String aktual = null;
                    for (Object o : tumpukan)
                        if (o instanceof String && ((String) o).startsWith("<<"))
                            aktual = actualTextDariKamus((String) o);
                    tumpukanAktual.add(aktual);
                    if (aktual != null && !ditekan) {
                        hasil.append(aktual);
                        lebarBarisPerkiraan += aktual.length() * 0.5 * ukuranKini;
                    }
                    break;
                }
                case "BMC":
                    tumpukanAktual.add(null);
                    break;
                case "EMC":
                    if (!tumpukanAktual.isEmpty())
                        tumpukanAktual.remove(tumpukanAktual.size() - 1);
                    break;
                case "Do": {
                    String nama = null;
                    for (Object o : tumpukan)
                        if (o instanceof String && ((String) o).startsWith("/"))
                            nama = ((String) o).substring(1);
                    if (nama != null && kedalaman < 10 && !ditekan)
                        bacaFormXObject(nama, objek, sumber, petaHuruf,
                                hasil, kedalaman, xobjectAktif);
                    break;
                }
                default:
                    break;
            }
            tumpukan.clear();
        }
    }

    /** /ActualText dari kamus konten bertanda, atau null. */
    static String actualTextDariKamus(String kamus) {
        byte[] mentah = stringDariKamus(kamus, "ActualText");
        if (mentah == null) return null;
        if (mentah.length >= 2 && (mentah[0] & 0xFF) == 0xFE
                && (mentah[1] & 0xFF) == 0xFF)
            return new String(mentah, 2, mentah.length - 2,
                    StandardCharsets.UTF_16BE);
        return dekodeTeksHuruf(mentah, null);
    }

    /** Baca teks Form XObject yang dipanggil operator Do. */
    static void bacaFormXObject(String nama, Map<Integer, Objek> objek,
                                String sumber, Map<String, Huruf> hurufInduk,
                                StringBuilder hasil, int kedalaman,
                                Set<Integer> xobjectAktif) {
        if (objek == null || sumber == null) return;
        String kamusX = null;
        int[] refX = refDariKamus(sumber, "XObject");
        if (refX != null) {
            Objek o = objek.get(refX[0]);
            if (o != null) kamusX = o.kamus;
        } else {
            int idx = sumber.indexOf("/XObject");
            if (idx >= 0) {
                int buka = sumber.indexOf("<<", idx);
                if (buka >= 0) kamusX = potongKamus(sumber, buka);
            }
        }
        if (kamusX == null) return;
        int[] ref = refDariKamus(kamusX, nama);
        if (ref == null) return;
        Objek x = objek.get(ref[0]);
        if (x == null || !x.adaAliran) return;
        String sub = namaDariKamus(x.kamus, "Subtype");
        if (!sub.isEmpty() && !sub.equals("Form")) return; // gambar dsb.
        if (!xobjectAktif.add(x.nomor)) return; // siklus
        try {
            String sumberX = sumberDariKamus(objek, x.kamus);
            Map<String, Huruf> huruf = new HashMap<>(hurufInduk);
            huruf.putAll(petaHurufDariSumber(objek,
                    sumberX == null ? sumber : sumberX));
            parseAliranIsi(dekodeAliran(x), huruf, hasil, objek,
                    sumberX == null ? sumber : sumberX, kedalaman + 1,
                    xobjectAktif);
        } catch (Exception ignored) {
            // XObject rusak: teks halaman lain tetap jalan.
        } finally {
            xobjectAktif.remove(x.nomor);
        }
    }

    static int akhirKamus(String s, int buka) {
        int dalam = 0;
        boolean dalamString = false;
        for (int i = buka; i + 1 < s.length(); i++) {
            char c = s.charAt(i), d = s.charAt(i + 1);
            if (dalamString) {
                if (c == '\\') i++;
                else if (c == ')') dalamString = false;
                continue;
            }
            if (c == '(') dalamString = true;
            else if (c == '<' && d == '<') { dalam++; i++; }
            else if (c == '>' && d == '>') {
                dalam--; i++;
                if (dalam == 0) return i + 1;
            }
        }
        return s.length();
    }

    static List<Object> bacaArray(String s, int mulai, int[] akhir) {
        List<Object> hasil = new ArrayList<>();
        int i = mulai + 1;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) { i++; continue; }
            if (c == ']') { i++; break; }
            if (c == '(') {
                int[] a = new int[1];
                hasil.add(bacaStringLiteral(s, i, a));
                i = a[0];
                continue;
            }
            if (c == '<' && !(i + 1 < s.length() && s.charAt(i + 1) == '<')) {
                int tutup = s.indexOf('>', i);
                if (tutup < 0) break;
                hasil.add(hexKeByte(s.substring(i + 1, tutup)));
                i = tutup + 1;
                continue;
            }
            int j = i;
            while (j < s.length() && !Character.isWhitespace(s.charAt(j))
                    && s.charAt(j) != ']' && s.charAt(j) != '[') j++;
            if (j == i) { i++; continue; }
            Double angka = cobaAngka(s.substring(i, j));
            if (angka != null) hasil.add(angka);
            i = j;
        }
        akhir[0] = i;
        return hasil;
    }

    static Double cobaAngka(String token) {
        if (token.isEmpty()) return null;
        char awal = token.charAt(0);
        if (!(Character.isDigit(awal) || awal == '-' || awal == '+' || awal == '.'))
            return null;
        try { return Double.parseDouble(token); } catch (Exception e) { return null; }
    }

    static byte[] stringTerakhir(List<Object> tumpukan) {
        for (int i = tumpukan.size() - 1; i >= 0; i--)
            if (tumpukan.get(i) instanceof byte[]) return (byte[]) tumpukan.get(i);
        return null;
    }

    static List<Double> angkaDiTumpukan(List<Object> tumpukan) {
        List<Double> hasil = new ArrayList<>();
        for (Object o : tumpukan) if (o instanceof Double) hasil.add((Double) o);
        return hasil;
    }

    static void tambahBarisBaru(StringBuilder hasil) {
        if (hasil.length() == 0) return;
        if (hasil.charAt(hasil.length() - 1) != '\n') hasil.append('\n');
    }
}
