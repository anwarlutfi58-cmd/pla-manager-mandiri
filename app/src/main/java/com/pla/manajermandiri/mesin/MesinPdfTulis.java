package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** PDF tulis sederhana (teks ke PDF) untuk pemanggil lama. */
public final class MesinPdfTulis {
    private MesinPdfTulis() {}
    // ---------- PDF tulis sederhana (tetap untuk pemanggil lama) ----------
    public static byte[] teksKePdf(String judul, String teks) {
        List<String> baris = new ArrayList<>();
        for (String p : teks.split("\n", -1)) {
            String s = p;
            while (s.length() > 92) { baris.add(s.substring(0, 92)); s = s.substring(92); }
            baris.add(s);
        }
        int perHalaman = 46;
        int halaman = Math.max(1, (baris.size() + perHalaman - 1) / perHalaman);
        List<byte[]> objek = new ArrayList<>();
        StringBuilder kids = new StringBuilder();
        for (int h = 0; h < halaman; h++) kids.append(4 + h * 2).append(" 0 R ");
        objek.add(("<< /Type /Catalog /Pages 2 0 R >>").getBytes(StandardCharsets.US_ASCII));
        objek.add(("<< /Type /Pages /Kids [" + kids + "] /Count " + halaman + " >>").getBytes(StandardCharsets.US_ASCII));
        objek.add(("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>").getBytes(StandardCharsets.US_ASCII));
        for (int h = 0; h < halaman; h++) {
            int isiId = 5 + h * 2;
            objek.add(("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595.28 841.89] "
                    + "/Resources << /Font << /F1 3 0 R >> >> /Contents " + isiId + " 0 R >>")
                    .getBytes(StandardCharsets.US_ASCII));
            StringBuilder c = new StringBuilder("BT /F1 11 Tf 50 790 Td 15 TL\n");
            if (h == 0 && judul != null && !judul.isEmpty())
                c.append("/F1 16 Tf (").append(escapePdf(judul)).append(") Tj T* /F1 11 Tf\n");
            for (int i = h * perHalaman; i < Math.min(baris.size(), (h + 1) * perHalaman); i++)
                c.append("(").append(escapePdf(baris.get(i))).append(") Tj T*\n");
            c.append("ET\nBT /F1 9 Tf 260 30 Td (Halaman ").append(h + 1)
             .append(" dari ").append(halaman).append(") Tj ET");
            byte[] isi = c.toString().getBytes(StandardCharsets.ISO_8859_1);
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            try {
                o.write(("<< /Length " + isi.length + " >>\nstream\n").getBytes(StandardCharsets.US_ASCII));
                o.write(isi); o.write("\nendstream".getBytes(StandardCharsets.US_ASCII));
            } catch (IOException e) { throw new RuntimeException(e); }
            objek.add(o.toByteArray());
        }
        ByteArrayOutputStream pdf = new ByteArrayOutputStream();
        try {
            pdf.write("%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII));
            int[] offset = new int[objek.size() + 1];
            for (int i = 0; i < objek.size(); i++) {
                offset[i + 1] = pdf.size();
                pdf.write(((i + 1) + " 0 obj\n").getBytes(StandardCharsets.US_ASCII));
                pdf.write(objek.get(i));
                pdf.write("\nendobj\n".getBytes(StandardCharsets.US_ASCII));
            }
            int xref = pdf.size();
            pdf.write(("xref\n0 " + (objek.size() + 1) + "\n0000000000 65535 f \n").getBytes(StandardCharsets.US_ASCII));
            for (int i = 1; i <= objek.size(); i++)
                pdf.write(String.format(Locale.US, "%010d 00000 n \n", offset[i]).getBytes(StandardCharsets.US_ASCII));
            pdf.write(("trailer\n<< /Size " + (objek.size() + 1) + " /Root 1 0 R >>\nstartxref\n"
                    + xref + "\n%%EOF").getBytes(StandardCharsets.US_ASCII));
        } catch (IOException e) { throw new RuntimeException(e); }
        return pdf.toByteArray();
    }

    static String escapePdf(String s) {
        StringBuilder o = new StringBuilder();
        for (char ch : s.toCharArray()) {
            if (ch == '(' || ch == ')' || ch == '\\') o.append('\\').append(ch);
            else if (ch < 32 || ch > 255) o.append('?');
            else o.append(ch);
        }
        return o.toString();
    }
}
