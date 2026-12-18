package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Bagian parse MesinPdfDasar: tipe Objek, parse objek dan trailer PDF.
 * Ubah parse struktur hanya di berkas ini.
 * Kelas induk MesinPdfDasar, bukan kelas tersendiri. */
abstract class MesinPdfDasarParse extends MesinPdfDasarKamus {
    static final class Objek {
        int nomor;
        int generasi;
        String kamus = "";
        byte[] aliran;
        boolean adaAliran;
    }

    // ---------- parse objek & trailer ----------

    static final Pattern POLA_OBJEK =
            Pattern.compile("(?m)(\\d+)\\s+(\\d+)\\s+obj\\b");

    static Map<Integer, Objek> parseObjek(byte[] pdf) {
        String s = new String(pdf, StandardCharsets.ISO_8859_1);
        Map<Integer, Objek> hasil = new LinkedHashMap<>();
        Matcher m = POLA_OBJEK.matcher(s);
        int pos = 0;
        while (m.find(pos)) {
            int nomor, generasi;
            try {
                nomor = Integer.parseInt(m.group(1));
                generasi = Integer.parseInt(m.group(2));
            } catch (Exception e) {
                pos = m.end();
                continue;
            }
            int mulai = m.end();
            int idxEndobj = s.indexOf("endobj", mulai);
            if (idxEndobj < 0) break;
            int idxStream = indeksKataStream(s, mulai, idxEndobj);
            Objek o = new Objek();
            o.nomor = nomor;
            o.generasi = generasi;
            if (idxStream >= 0) {
                o.kamus = s.substring(mulai, idxStream).trim();
                int dataMulai = idxStream + 6;
                if (dataMulai < s.length() && s.charAt(dataMulai) == '\r') dataMulai++;
                if (dataMulai < s.length() && s.charAt(dataMulai) == '\n') dataMulai++;
                int panjang = panjangAliranLangsung(o.kamus);
                int dataAkhir = -1;
                if (panjang >= 0 && dataMulai + panjang <= pdf.length) {
                    int sesudah = dataMulai + panjang;
                    // Sesudah data harus ada endstream (boleh diawali EOL).
                    int cek = sesudah;
                    if (cek < s.length() && s.charAt(cek) == '\r') cek++;
                    if (cek < s.length() && s.charAt(cek) == '\n') cek++;
                    if (s.startsWith("endstream", cek)) dataAkhir = sesudah;
                }
                if (dataAkhir < 0) {
                    int idxEndstream = s.indexOf("endstream", dataMulai);
                    if (idxEndstream < 0) break;
                    dataAkhir = idxEndstream;
                    if (dataAkhir > dataMulai && s.charAt(dataAkhir - 1) == '\n') dataAkhir--;
                    if (dataAkhir > dataMulai && s.charAt(dataAkhir - 1) == '\r') dataAkhir--;
                    idxEndobj = s.indexOf("endobj", idxEndstream);
                    if (idxEndobj < 0) idxEndobj = s.length();
                } else {
                    int idxEndstream = s.indexOf("endstream", dataAkhir);
                    idxEndobj = idxEndstream < 0 ? s.length()
                            : s.indexOf("endobj", idxEndstream);
                    if (idxEndobj < 0) idxEndobj = s.length();
                }
                o.aliran = Arrays.copyOfRange(pdf, dataMulai, Math.max(dataMulai, dataAkhir));
                o.adaAliran = true;
            } else {
                o.kamus = s.substring(mulai, idxEndobj).trim();
            }
            hasil.put(nomor, o); // revisi terakhir menang
            pos = Math.min(s.length(), idxEndobj + 6);
        }
        return hasil;
    }

    /** Indeks kata "stream" pembuka aliran (bukan "endstream"). */
    static int indeksKataStream(String s, int mulai, int batas) {
        int idx = mulai;
        while (true) {
            idx = s.indexOf("stream", idx);
            if (idx < 0 || idx >= batas) return -1;
            boolean endstream = idx >= 3 && s.regionMatches(idx - 3, "end", 0, 3);
            if (!endstream) return idx;
            idx += 6;
        }
    }

    static int panjangAliranLangsung(String kamus) {
        Matcher m = Pattern.compile("/Length\\s+(\\d+)(\\s+\\d+\\s+R)?").matcher(kamus);
        if (!m.find()) return -1;
        if (m.group(2) != null) return -1; // rujukan tidak langsung
        try { return Integer.parseInt(m.group(1)); } catch (Exception e) { return -1; }
    }

    /** Kamus trailer terakhir, atau kamus xref stream bila tidak ada. */
    static String kamusTrailer(byte[] pdf, Map<Integer, Objek> objek) {
        String s = new String(pdf, StandardCharsets.ISO_8859_1);
        int idx = s.lastIndexOf("trailer");
        if (idx >= 0) {
            int akhir = s.indexOf("startxref", idx);
            return s.substring(idx, akhir < 0 ? s.length() : akhir);
        }
        for (Objek o : objek.values())
            if (o.kamus.contains("/Type") && namaDariKamus(o.kamus, "Type").equals("XRef"))
                return o.kamus;
        return "";
    }

    /** Potong kamus <<...>> seimbang mulai di indeks buka. */
    static String potongKamus(String s, int buka) {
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
                if (dalam == 0) return s.substring(buka, i + 1);
            }
        }
        return s.substring(buka);
    }
}
