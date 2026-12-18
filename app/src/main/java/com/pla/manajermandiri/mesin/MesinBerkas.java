package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** WAV, PDF, ZIP, foto piksel — semua ditulis sendiri. */
public final class MesinBerkas {
    private MesinBerkas() {}

    // ---------- WAV ----------
    /** bit 8/16/24/32 PCM; bit -32 float 32; bit -64 float 64. */
    public static byte[] tulisWav(float[] pcmStereo, int fs, int bit) {
        int bitNyata = Math.abs(bit);
        int bytesPer = bitNyata / 8, dataLen = (pcmStereo.length) * bytesPer;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try {
            o.write("RIFF".getBytes(StandardCharsets.US_ASCII)); le32(o, 36 + dataLen);
            o.write("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)); le32(o, 16);
            le16(o, bit < 0 ? 3 : 1); le16(o, 2); le32(o, fs);
            le32(o, fs * 2 * bytesPer); le16(o, 2 * bytesPer); le16(o, bitNyata);
            o.write("data".getBytes(StandardCharsets.US_ASCII)); le32(o, dataLen);
            for (float v : pcmStereo) {
                double c = Math.max(-1, Math.min(1, v));
                if (bit == -32) le32(o, Float.floatToIntBits((float) c));
                else if (bit == -64) {
                    long l = Double.doubleToLongBits(c);
                    for (int i = 0; i < 8; i++) o.write((int) (l >> (8 * i)) & 0xFF);
                } else if (bit == 16) le16(o, (int) Math.round(c * 32767));
                else if (bit == 24) {
                    int s = (int) Math.round(c * 8388607);
                    o.write(s & 0xFF); o.write((s >> 8) & 0xFF); o.write((s >> 16) & 0xFF);
                } else if (bit == 32) le32(o, (int) Math.round(c * 2147483647.0));
                else o.write((int) Math.round((c + 1) * 127.5));
            }
        } catch (IOException e) { throw new RuntimeException(e); }
        return o.toByteArray();
    }
    public static final class Wav { public float[] pcm; public int fs; public int kanal; }
    public static Wav bacaWav(byte[] b) throws IOException {
        if (b.length < 44 || !"RIFF".equals(new String(b, 0, 4, StandardCharsets.US_ASCII)))
            throw new IOException("Bukan berkas WAV");
        int fmt = 1, kanal = 2, fs = 44100, bit = 16, pos = 12;
        byte[] data = null;
        while (pos + 8 <= b.length) {
            String id = new String(b, pos, 4, StandardCharsets.US_ASCII);
            int len = le32(b, pos + 4);
            if (id.equals("fmt ")) {
                fmt = le16(b, pos + 8); kanal = le16(b, pos + 10);
                fs = le32(b, pos + 12); bit = le16(b, pos + 22);
            } else if (id.equals("data")) {
                int avail = Math.min(len, b.length - pos - 8);
                data = Arrays.copyOfRange(b, pos + 8, pos + 8 + avail);
            }
            pos += 8 + len + (len % 2);
        }
        if (data == null) throw new IOException("WAV tanpa data");
        int bytesPer = Math.max(1, bit / 8);
        int sampel = data.length / bytesPer;
        float[] mono = new float[sampel];
        for (int i = 0; i < sampel; i++) {
            int p = i * bytesPer;
            if (fmt == 3 && bit == 64) {
                long l = 0;
                for (int j = 7; j >= 0; j--) l = (l << 8) | (data[p + j] & 0xFFL);
                mono[i] = (float) Double.longBitsToDouble(l);
            }
            else if (fmt == 3 && bit == 32) mono[i] = Float.intBitsToFloat(le32(data, p));
            else if (bit == 16) mono[i] = (short) le16(data, p) / 32768f;
            else if (bit == 24) {
                int s = (data[p] & 0xFF) | ((data[p + 1] & 0xFF) << 8) | (data[p + 2] << 16);
                mono[i] = s / 8388608f;
            } else if (bit == 32) mono[i] = le32(data, p) / 2147483648f;
            else mono[i] = ((data[p] & 0xFF) - 128) / 128f;
        }
        Wav w = new Wav(); w.fs = fs; w.kanal = kanal;
        if (kanal == 2) w.pcm = mono;
        else {
            w.pcm = new float[sampel * 2];
            for (int i = 0; i < sampel; i++) { w.pcm[i * 2] = mono[i]; w.pcm[i * 2 + 1] = mono[i]; }
        }
        return w;
    }
    static void le16(OutputStream o, int v) throws IOException { o.write(v & 0xFF); o.write((v >> 8) & 0xFF); }
    static void le32(OutputStream o, int v) throws IOException {
        o.write(v & 0xFF); o.write((v >> 8) & 0xFF); o.write((v >> 16) & 0xFF); o.write((v >> 24) & 0xFF);
    }
    static int le16(byte[] b, int p) { return (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8); }
    static int le32(byte[] b, int p) {
        return (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8) | ((b[p + 2] & 0xFF) << 16) | (b[p + 3] << 24);
    }

    // ---------- PDF tulis sendiri ----------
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
        // 1 katalog, 2 pages, 3 font, lalu per halaman: page + content
        StringBuilder kids = new StringBuilder();
        for (int h = 0; h < halaman; h++) kids.append(4 + h * 2).append(" 0 R ");
        objek.add(("<< /Type /Catalog /Pages 2 0 R >>").getBytes(StandardCharsets.US_ASCII));
        objek.add(("<< /Type /Pages /Kids [" + kids + "] /Count " + halaman + " >>").getBytes(StandardCharsets.US_ASCII));
        objek.add(("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>").getBytes(StandardCharsets.US_ASCII));
        for (int h = 0; h < halaman; h++) {
            int isiId = 5 + h * 2;
            objek.add(("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] "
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
    /** Ekstrak teks sederhana dari stream PDF tak terkompresi / FlateDecode. */
    public static String ekstrakTeksPdf(byte[] b) {
        StringBuilder hasil = new StringBuilder();
        String mentah = new String(b, StandardCharsets.ISO_8859_1);
        int idx = 0;
        while (true) {
            int s = mentah.indexOf("stream", idx);
            if (s < 0) break;
            int mulai = s + 6;
            if (mulai < b.length && b[mulai] == '\r') mulai++;
            if (mulai < b.length && b[mulai] == '\n') mulai++;
            int e = mentah.indexOf("endstream", mulai);
            if (e < 0) break;
            byte[] isi = Arrays.copyOfRange(b, mulai, e);
            String teks;
            try {
                Inflater inf = new Inflater();
                inf.setInput(isi);
                byte[] buf = new byte[65536];
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                int n; while ((n = inf.inflate(buf)) > 0) o.write(buf, 0, n);
                inf.end();
                teks = o.size() > 0 ? o.toString("ISO-8859-1") : new String(isi, StandardCharsets.ISO_8859_1);
            } catch (Exception ex) { teks = new String(isi, StandardCharsets.ISO_8859_1); }
            int p = 0;
            while (p < teks.length()) {
                int a = teks.indexOf('(', p);
                if (a < 0) break;
                StringBuilder sb = new StringBuilder();
                int q = a + 1;
                while (q < teks.length() && teks.charAt(q) != ')') {
                    if (teks.charAt(q) == '\\' && q + 1 < teks.length()) q++;
                    sb.append(teks.charAt(q)); q++;
                }
                if (teks.startsWith(" Tj", q) || teks.startsWith(") Tj", q - 1) || q < teks.length())
                    hasil.append(sb).append('\n');
                p = q + 1;
            }
            idx = e + 9;
        }
        return hasil.toString().trim();
    }

    // ---------- ZIP ----------
    public static void kompresZip(File sumber, File tujuan) throws IOException {
        try (ZipOutputStream z = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(tujuan)))) {
            tambahKeZip(z, sumber, sumber.getName());
        }
    }
    static void tambahKeZip(ZipOutputStream z, File f, String nama) throws IOException {
        if (f.isDirectory()) {
            File[] anak = f.listFiles();
            if (anak != null) for (File a : anak) tambahKeZip(z, a, nama + "/" + a.getName());
        } else {
            z.putNextEntry(new ZipEntry(nama));
            try (InputStream in = new BufferedInputStream(new FileInputStream(f))) {
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) > 0) z.write(buf, 0, n);
            }
            z.closeEntry();
        }
    }
    public static int ekstrakZip(File zip, File folderTujuan) throws IOException {
        int jumlah = 0;
        String akar = folderTujuan.getCanonicalPath();
        try (ZipInputStream z = new ZipInputStream(new BufferedInputStream(new FileInputStream(zip)))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                File out = new File(folderTujuan, e.getName());
                if (!out.getCanonicalPath().startsWith(akar)) continue; // anti zip-slip
                if (e.isDirectory()) { out.mkdirs(); continue; }
                if (out.getParentFile() != null) out.getParentFile().mkdirs();
                try (OutputStream o = new BufferedOutputStream(new FileOutputStream(out))) {
                    byte[] buf = new byte[8192]; int n;
                    while ((n = z.read(buf)) > 0) o.write(buf, 0, n);
                }
                jumlah++;
            }
        }
        return jumlah;
    }

    // ---------- Foto piksel ARGB ----------
    public static int[] terangKontras(int[] px, double terang, double kontras) {
        int[] out = new int[px.length];
        for (int i = 0; i < px.length; i++) {
            int a = px[i] & 0xFF000000;
            int r = clamp(((px[i] >> 16) & 0xFF) * kontras + terang);
            int g = clamp(((px[i] >> 8) & 0xFF) * kontras + terang);
            int b = clamp((px[i] & 0xFF) * kontras + terang);
            out[i] = a | (r << 16) | (g << 8) | b;
        }
        return out;
    }
    static int clamp(double v) { return Math.max(0, Math.min(255, (int) Math.round(v))); }
    public static int[] putar90(int[] px, int w, int h) {
        int[] out = new int[px.length];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++)
            out[x * h + (h - 1 - y)] = px[y * w + x];
        return out;
    }
    public static int[] potongTengah(int[] px, int w, int h, double persen) {
        int nw = Math.max(1, (int) (w * persen / 100)), nh = Math.max(1, (int) (h * persen / 100));
        int x0 = (w - nw) / 2, y0 = (h - nh) / 2;
        int[] out = new int[nw * nh];
        for (int y = 0; y < nh; y++) System.arraycopy(px, (y0 + y) * w + x0, out, y * nw, nw);
        return out;
    }
    public static int[] ubahUkuran(int[] px, int w, int h, int nw, int nh) {
        int[] out = new int[nw * nh];
        for (int y = 0; y < nh; y++) for (int x = 0; x < nw; x++)
            out[y * nw + x] = px[(y * h / nh) * w + (x * w / nw)];
        return out;
    }
}
