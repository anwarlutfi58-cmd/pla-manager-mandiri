package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Bagian kamus MesinPdfDasar: baca kunci kamus PDF (ref/int/nama/string)
 * dan ubah hex. Akar rantai MesinPdfDasar; ubah baca kamus hanya di sini.
 * Kelas induk MesinPdfDasar, bukan kelas tersendiri. */
abstract class MesinPdfDasarKamus {
    // Batas nama kunci wajib: /O tidak boleh cocok dengan /OE, /U
    // dengan /UE, /P dengan /Perms, /Type dengan /Type1, dsb.
    static final String BATAS_KUNCI = "(?![A-Za-z0-9_.\\-])";

    static int[] refDariKamus(String kamus, String kunci) {
        if (kamus == null) return null;
        Matcher m = Pattern.compile("/" + kunci + BATAS_KUNCI
                + "\\s+(\\d+)\\s+(\\d+)\\s+R\\b").matcher(kamus);
        if (!m.find()) return null;
        try {
            return new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))};
        } catch (Exception e) { return null; }
    }

    static int intDariKamus(String kamus, String kunci, int bawaan) {
        if (kamus == null) return bawaan;
        Matcher m = Pattern.compile("/" + kunci + BATAS_KUNCI
                + "\\s+(-?\\d+)(?!\\s+\\d+\\s+R\\b)").matcher(kamus);
        if (!m.find()) return bawaan;
        try { return Integer.parseInt(m.group(1)); } catch (Exception e) { return bawaan; }
    }

    static String namaDariKamus(String kamus, String kunci) {
        if (kamus == null) return "";
        Matcher m = Pattern.compile("/" + kunci + BATAS_KUNCI
                + "\\s*/([A-Za-z0-9_.\\-]+)").matcher(kamus);
        return m.find() ? m.group(1) : "";
    }

    /** Byte string PDF (literal atau hex) untuk kunci di kamus. */
    static byte[] stringDariKamus(String kamus, String kunci) {
        if (kamus == null) return null;
        Matcher m = Pattern.compile("/" + kunci + BATAS_KUNCI + "\\s*").matcher(kamus);
        if (!m.find()) return null;
        int i = m.end();
        if (i >= kamus.length()) return null;
        if (kamus.charAt(i) == '(') {
            int[] akhir = new int[1];
            return bacaStringLiteral(kamus, i, akhir);
        }
        if (kamus.charAt(i) == '<' && (i + 1 >= kamus.length() || kamus.charAt(i + 1) != '<')) {
            int tutup = kamus.indexOf('>', i);
            if (tutup < 0) return null;
            return hexKeByte(kamus.substring(i + 1, tutup));
        }
        return null;
    }

    /** Baca string literal PDF mulai '('; akhir[0] = indeks sesudah ')'. */
    static byte[] bacaStringLiteral(String s, int mulai, int[] akhir) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int dalam = 1;
        int i = mulai + 1;
        while (i < s.length() && dalam > 0) {
            char c = s.charAt(i++);
            if (c == '\\' && i < s.length()) {
                char e = s.charAt(i++);
                switch (e) {
                    case 'n': o.write('\n'); break;
                    case 'r': o.write('\r'); break;
                    case 't': o.write('\t'); break;
                    case 'b': o.write('\b'); break;
                    case 'f': o.write('\f'); break;
                    case '(': o.write('('); break;
                    case ')': o.write(')'); break;
                    case '\\': o.write('\\'); break;
                    case '\r':
                        if (i < s.length() && s.charAt(i) == '\n') i++;
                        break;
                    case '\n': break;
                    default:
                        if (e >= '0' && e <= '7') {
                            int nilai = e - '0';
                            for (int k = 0; k < 2 && i < s.length(); k++) {
                                char d = s.charAt(i);
                                if (d < '0' || d > '7') break;
                                nilai = nilai * 8 + (d - '0');
                                i++;
                            }
                            o.write(nilai & 0xFF);
                        } else {
                            o.write(e & 0xFF);
                        }
                }
            } else if (c == '(') {
                dalam++;
                o.write('(');
            } else if (c == ')') {
                dalam--;
                if (dalam > 0) o.write(')');
            } else {
                o.write(c & 0xFF);
            }
        }
        if (akhir != null) akhir[0] = i;
        return o.toByteArray();
    }

    static byte[] hexKeByte(String hex) {
        String bersih = hex.replaceAll("\\s", "");
        if (bersih.length() % 2 == 1) bersih += "0";
        byte[] hasil = new byte[bersih.length() / 2];
        for (int i = 0; i < hasil.length; i++) {
            try {
                hasil[i] = (byte) Integer.parseInt(bersih.substring(i * 2, i * 2 + 2), 16);
            } catch (Exception e) {
                hasil[i] = 0;
            }
        }
        return hasil;
    }

    static String byteKeHex(byte[] b) {
        StringBuilder sb = new StringBuilder(b.length * 2);
        for (byte nilai : b) sb.append(String.format(Locale.US, "%02X", nilai & 0xFF));
        return sb.toString();
    }

}
