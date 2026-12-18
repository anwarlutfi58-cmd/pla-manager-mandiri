package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * WAV, PDF, ZIP, foto piksel — semua ditulis sendiri, Java murni
 * (tanpa API Android) supaya bisa diuji dengan javac biasa.
 *
 * PDF: pembaca struktur objek/trailer sendiri, dekripsi Standard
 * Security (RC4 V1/V2, AES-128 V4 AESV2, AES-256 V5 R5/R6) dengan
 * logika kunci ditulis sendiri (RC4 dan penurunan kunci di sini;
 * primitif AES/MD5/SHA dari platform, sama seperti MessageDigest),
 * dan ekstraksi teks per halaman urut pohon /Pages (stream isi
 * FlateDecode/ASCII85/ASCIIHex/RunLength, ToUnicode CMap, Differences,
 * WinAnsi, operator Tj/TJ/'/"/Td/Tm).
 */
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

    // =====================================================================
    // PDF: struktur, kata sandi (Standard Security), ekstraksi teks
    // =====================================================================

    /** Kata sandi yang diberikan tidak membuka PDF ini. */
    public static final class SandiSalahException extends IOException {
        public SandiSalahException(String pesan) { super(pesan); }
    }

    private static final byte[] BANTALAN = {
            0x28, (byte) 0xBF, 0x4E, 0x5E, 0x4E, 0x75, (byte) 0x8A, 0x41,
            0x64, 0x00, 0x4E, 0x56, (byte) 0xFF, (byte) 0xFA, 0x01, 0x08,
            0x2E, 0x2E, 0x00, (byte) 0xB6, (byte) 0xD0, 0x68, 0x3E, (byte) 0x80,
            0x2F, 0x0C, (byte) 0xA9, (byte) 0xFE, 0x64, 0x53, 0x69, 0x7A};

    private static final class Objek {
        int nomor;
        int generasi;
        String kamus = "";
        byte[] aliran;
        boolean adaAliran;
    }

    /**
     * PDF terkunci sungguhan: trailer (atau kamus xref stream) memuat
     * /Encrypt yang menunjuk kamus enkripsi. Kata "/Encrypt" di dalam
     * isi stream/teks halaman tidak dihitung.
     */
    public static boolean pdfTerkunci(byte[] pdf) {
        if (pdf == null || pdf.length == 0) return false;
        try {
            Map<Integer, Objek> objek = parseObjek(pdf);
            return kamusEnkripsi(pdf, objek) != null;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Buka kata sandi PDF: kembalikan byte PDF tanpa enkripsi yang
     * bisa digambar PdfRenderer dan diekstrak teksnya. PDF tanpa
     * enkripsi dikembalikan apa adanya. Kata sandi pengguna maupun
     * pemilik diterima (persis pembaca lama).
     *
     * @throws SandiSalahException bila kata sandi tidak cocok
     * @throws IOException bila berkas rusak / pengaman bukan Standard
     */
    public static byte[] dekripsiPdf(byte[] pdf, String kataSandi) throws IOException {
        if (pdf == null || pdf.length == 0)
            throw new IOException("Berkas PDF kosong.");
        Map<Integer, Objek> objek = parseObjek(pdf);
        String kamusEnc = kamusEnkripsi(pdf, objek);
        if (kamusEnc == null) return pdf;
        KonteksSandi ctx = bukaKunci(pdf, objek, kamusEnc,
                kataSandi == null ? "" : kataSandi);
        return tulisUlangTanpaEnkripsi(pdf, objek, ctx);
    }

    /** Teks seluruh dokumen; PDF berkatasandi kosong dicoba dibuka. */
    public static String ekstrakTeksPdf(byte[] pdf) {
        try {
            return ekstrakTeksPdf(pdf, "");
        } catch (Exception e) {
            return "";
        }
    }

    /** Teks seluruh dokumen dengan kata sandi (boleh kosong). */
    public static String ekstrakTeksPdf(byte[] pdf, String kataSandi) throws IOException {
        List<String> perHalaman = ekstrakTeksPdfPerHalaman(pdf, kataSandi);
        StringBuilder sb = new StringBuilder();
        for (String halaman : perHalaman) {
            if (halaman.isEmpty()) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(halaman);
        }
        return sb.toString().trim();
    }

    /** Teks tiap halaman, urut pohon /Pages (halaman kosong = ""). */
    public static List<String> ekstrakTeksPdfPerHalaman(byte[] pdf) {
        try {
            return ekstrakTeksPdfPerHalaman(pdf, "");
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public static List<String> ekstrakTeksPdfPerHalaman(byte[] pdf, String kataSandi)
            throws IOException {
        byte[] terbuka = dekripsiPdf(pdf, kataSandi == null ? "" : kataSandi);
        Map<Integer, Objek> objek = parseObjek(terbuka);
        kembangkanObjStm(objek);
        List<Objek> halaman = urutanHalaman(terbuka, objek);
        List<String> hasil = new ArrayList<>();
        for (Objek h : halaman) hasil.add(teksSatuHalaman(objek, h));
        return hasil;
    }

    /** Jumlah halaman dari struktur PDF hasil (0 bila tidak terbaca). */
    public static int jumlahHalamanPdf(byte[] pdf) {
        return jumlahHalamanPdf(pdf, "");
    }

    public static int jumlahHalamanPdf(byte[] pdf, String kataSandi) {
        try {
            byte[] terbuka = dekripsiPdf(pdf, kataSandi == null ? "" : kataSandi);
            Map<Integer, Objek> objek = parseObjek(terbuka);
            kembangkanObjStm(objek);
            return urutanHalaman(terbuka, objek).size();
        } catch (Exception e) {
            return 0;
        }
    }

    // ---------- parse objek & trailer ----------

    private static final Pattern POLA_OBJEK =
            Pattern.compile("(?m)(\\d+)\\s+(\\d+)\\s+obj\\b");

    private static Map<Integer, Objek> parseObjek(byte[] pdf) {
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
    private static int indeksKataStream(String s, int mulai, int batas) {
        int idx = mulai;
        while (true) {
            idx = s.indexOf("stream", idx);
            if (idx < 0 || idx >= batas) return -1;
            boolean endstream = idx >= 3 && s.regionMatches(idx - 3, "end", 0, 3);
            if (!endstream) return idx;
            idx += 6;
        }
    }

    private static int panjangAliranLangsung(String kamus) {
        Matcher m = Pattern.compile("/Length\\s+(\\d+)(\\s+\\d+\\s+R)?").matcher(kamus);
        if (!m.find()) return -1;
        if (m.group(2) != null) return -1; // rujukan tidak langsung
        try { return Integer.parseInt(m.group(1)); } catch (Exception e) { return -1; }
    }

    /** Kamus trailer terakhir, atau kamus xref stream bila tidak ada. */
    private static String kamusTrailer(byte[] pdf, Map<Integer, Objek> objek) {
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

    /** Kamus /Encrypt dari trailer/xref, atau null bila tidak terkunci. */
    private static String kamusEnkripsi(byte[] pdf, Map<Integer, Objek> objek) {
        String trailer = kamusTrailer(pdf, objek);
        String dariTrailer = kamusEnkripsiDari(trailer, objek);
        if (dariTrailer != null) return dariTrailer;
        // Hibrida: trailer ada tetapi /Encrypt hanya di xref stream.
        for (Objek o : objek.values())
            if ("XRef".equals(namaDariKamus(o.kamus, "Type"))) {
                String k = kamusEnkripsiDari(o.kamus, objek);
                if (k != null) return k;
            }
        return null;
    }

    private static String kamusEnkripsiDari(String kamus, Map<Integer, Objek> objek) {
        if (kamus == null || kamus.isEmpty()) return null;
        int[] ref = refDariKamus(kamus, "Encrypt");
        if (ref != null) {
            Objek o = objek.get(ref[0]);
            return o == null ? "" : o.kamus;
        }
        int idx = kamus.indexOf("/Encrypt");
        if (idx >= 0) {
            int buka = kamus.indexOf("<<", idx);
            if (buka >= 0) return potongKamus(kamus, buka);
        }
        return null;
    }

    /** Potong kamus <<...>> seimbang mulai di indeks buka. */
    private static String potongKamus(String s, int buka) {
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

    // Batas nama kunci wajib: /O tidak boleh cocok dengan /OE, /U
    // dengan /UE, /P dengan /Perms, /Type dengan /Type1, dsb.
    private static final String BATAS_KUNCI = "(?![A-Za-z0-9_.\\-])";

    private static int[] refDariKamus(String kamus, String kunci) {
        if (kamus == null) return null;
        Matcher m = Pattern.compile("/" + kunci + BATAS_KUNCI
                + "\\s+(\\d+)\\s+(\\d+)\\s+R\\b").matcher(kamus);
        if (!m.find()) return null;
        try {
            return new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))};
        } catch (Exception e) { return null; }
    }

    private static int intDariKamus(String kamus, String kunci, int bawaan) {
        if (kamus == null) return bawaan;
        Matcher m = Pattern.compile("/" + kunci + BATAS_KUNCI
                + "\\s+(-?\\d+)(?!\\s+\\d+\\s+R\\b)").matcher(kamus);
        if (!m.find()) return bawaan;
        try { return Integer.parseInt(m.group(1)); } catch (Exception e) { return bawaan; }
    }

    private static String namaDariKamus(String kamus, String kunci) {
        if (kamus == null) return "";
        Matcher m = Pattern.compile("/" + kunci + BATAS_KUNCI
                + "\\s*/([A-Za-z0-9_.\\-]+)").matcher(kamus);
        return m.find() ? m.group(1) : "";
    }

    /** Byte string PDF (literal atau hex) untuk kunci di kamus. */
    private static byte[] stringDariKamus(String kamus, String kunci) {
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
    private static byte[] bacaStringLiteral(String s, int mulai, int[] akhir) {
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

    private static byte[] hexKeByte(String hex) {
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

    private static String byteKeHex(byte[] b) {
        StringBuilder sb = new StringBuilder(b.length * 2);
        for (byte nilai : b) sb.append(String.format(Locale.US, "%02X", nilai & 0xFF));
        return sb.toString();
    }

    /** Elemen pertama /ID trailer (byte), atau kosong. */
    private static byte[] idBerkasPdf(byte[] pdf, Map<Integer, Objek> objek) {
        String trailer = kamusTrailer(pdf, objek);
        int idx = trailer.indexOf("/ID");
        if (idx < 0) return new byte[0];
        int i = idx + 3;
        while (i < trailer.length() && trailer.charAt(i) != '<' && trailer.charAt(i) != '(') i++;
        if (i >= trailer.length()) return new byte[0];
        if (trailer.charAt(i) == '(') return bacaStringLiteral(trailer, i, null);
        if (i + 1 < trailer.length() && trailer.charAt(i + 1) == '<') return new byte[0];
        int tutup = trailer.indexOf('>', i);
        return tutup < 0 ? new byte[0] : hexKeByte(trailer.substring(i + 1, tutup));
    }

    // ---------- Standard Security: buka kunci ----------

    private static final class KonteksSandi {
        int v, r, panjangKunci; // byte
        byte[] kunciBerkas;
        String saringAliran = "Identity";
        String saringString = "Identity";
        Map<String, String> metodeSaring = new HashMap<>();
        boolean enkripsiMetadata = true;
        int nomorObjekEnkripsi = -1;
    }

    private static KonteksSandi bukaKunci(byte[] pdf, Map<Integer, Objek> objek,
                                          String kamusEnc, String kataSandi)
            throws IOException {
        String saring = namaDariKamus(kamusEnc, "Filter");
        if (!saring.isEmpty() && !saring.equals("Standard"))
            throw new IOException("Pengaman PDF ini bukan kata sandi standar.");
        KonteksSandi ctx = new KonteksSandi();
        ctx.v = intDariKamus(kamusEnc, "V", 0);
        ctx.r = intDariKamus(kamusEnc, "R", 0);
        // String di kamus enkripsi sendiri (/O /U /OE /UE /Perms)
        // tidak terenkripsi dan tidak boleh didekripsi: catat nomor
        // objeknya dari trailer maupun kamus xref stream (hibrida),
        // supaya tulisUlang membuang objek itu apa adanya.
        int[] refEnc = refDariKamus(kamusTrailer(pdf, objek), "Encrypt");
        if (refEnc == null)
            for (Objek o : objek.values())
                if ("XRef".equals(namaDariKamus(o.kamus, "Type"))) {
                    refEnc = refDariKamus(o.kamus, "Encrypt");
                    if (refEnc != null) break;
                }
        if (refEnc != null) ctx.nomorObjekEnkripsi = refEnc[0];
        byte[] id = idBerkasPdf(pdf, objek);
        byte[] o = stringDariKamus(kamusEnc, "O");
        byte[] u = stringDariKamus(kamusEnc, "U");
        if (o == null || u == null)
            throw new IOException("Kamus enkripsi PDF tidak lengkap.");

        if (ctx.r >= 5) {
            ctx.panjangKunci = 32;
            ctx.kunciBerkas = bukaKunciR56(kamusEnc, o, u, kataSandi, ctx.r);
            ctx.saringAliran = namaDariKamus(kamusEnc, "StmF");
            ctx.saringString = namaDariKamus(kamusEnc, "StrF");
            if (ctx.saringAliran.isEmpty()) ctx.saringAliran = "StdCF";
            if (ctx.saringString.isEmpty()) ctx.saringString = "StdCF";
            bacaSaringKriptografi(kamusEnc, ctx);
            return ctx;
        }
        if (ctx.r < 2 || ctx.r > 4)
            throw new IOException("Revisi pengaman PDF tidak didukung: R" + ctx.r);
        int bit = intDariKamus(kamusEnc, "Length", 40);
        ctx.panjangKunci = ctx.v >= 2 ? Math.max(5, Math.min(16, bit / 8)) : 5;
        int izin = intDariKamus(kamusEnc, "P", 0);
        ctx.enkripsiMetadata = !kamusEnc.contains("/EncryptMetadata")
                || !Pattern.compile("/EncryptMetadata\\s+false").matcher(kamusEnc).find();

        byte[] sandiByte = kataSandi.getBytes(StandardCharsets.ISO_8859_1);
        // Coba sebagai kata sandi pengguna.
        byte[] kunci = kunciBerkasR34(bantal(sandiByte), o, izin, id, ctx);
        if (!cocokU(kunci, u, id, ctx.r)) {
            // Coba sebagai kata sandi pemilik: turunkan kata sandi
            // pengguna dari /O, lalu turunkan kunci berkas darinya.
            byte[] sandiPengguna = sandiPenggunaDariO(sandiByte, o, ctx);
            kunci = kunciBerkasR34(sandiPengguna, o, izin, id, ctx);
            if (!cocokU(kunci, u, id, ctx.r))
                throw new SandiSalahException("Kata sandi salah.");
        }
        ctx.kunciBerkas = kunci;
        if (ctx.v >= 4) {
            ctx.saringAliran = namaDariKamus(kamusEnc, "StmF");
            ctx.saringString = namaDariKamus(kamusEnc, "StrF");
            if (ctx.saringAliran.isEmpty()) ctx.saringAliran = "Identity";
            if (ctx.saringString.isEmpty()) ctx.saringString = "Identity";
            bacaSaringKriptografi(kamusEnc, ctx);
        } else {
            ctx.saringAliran = "StdCF";
            ctx.saringString = "StdCF";
            ctx.metodeSaring.put("StdCF", "V2");
        }
        return ctx;
    }

    private static void bacaSaringKriptografi(String kamusEnc, KonteksSandi ctx) {
        int idx = kamusEnc.indexOf("/CF");
        if (idx < 0) return;
        int buka = kamusEnc.indexOf("<<", idx);
        if (buka < 0) return;
        String cf = potongKamus(kamusEnc, buka);
        Matcher m = Pattern.compile("/([A-Za-z0-9_.\\-]+)\\s*<<").matcher(cf);
        while (m.find()) {
            String nama = m.group(1);
            String isi = potongKamus(cf, m.end() - 2);
            String cfm = namaDariKamus(isi, "CFM");
            if (!cfm.isEmpty()) ctx.metodeSaring.put(nama, cfm);
        }
        ctx.metodeSaring.put("Identity", "None");
    }

    private static byte[] bantal(byte[] sandi) {
        byte[] hasil = new byte[32];
        int ambil = Math.min(32, sandi.length);
        System.arraycopy(sandi, 0, hasil, 0, ambil);
        if (ambil < 32) System.arraycopy(BANTALAN, 0, hasil, ambil, 32 - ambil);
        return hasil;
    }

    /** Algoritme 3.2: kunci enkripsi berkas R2-R4. */
    private static byte[] kunciBerkasR34(byte[] sandiTerbantal, byte[] o, int izin,
                                         byte[] id, KonteksSandi ctx) {
        ByteArrayOutputStream bahan = new ByteArrayOutputStream();
        tulisByte(bahan, sandiTerbantal);
        tulisByte(bahan, o);
        tulisByte(bahan, new byte[]{(byte) izin, (byte) (izin >> 8),
                (byte) (izin >> 16), (byte) (izin >> 24)});
        tulisByte(bahan, id);
        if (ctx.r >= 4 && !ctx.enkripsiMetadata)
            tulisByte(bahan, new byte[]{(byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF});
        byte[] ringkas = md5(bahan.toByteArray());
        if (ctx.r >= 3)
            for (int i = 0; i < 50; i++)
                ringkas = md5(Arrays.copyOf(ringkas, ctx.panjangKunci));
        return Arrays.copyOf(ringkas, ctx.panjangKunci);
    }

    /** Periksa /U terhadap kunci berkas calon (Algoritme 3.4/3.5). */
    private static boolean cocokU(byte[] kunci, byte[] u, byte[] id, int r) {
        if (u.length < 32) return false;
        if (r == 2) return Arrays.equals(rc4(kunci, BANTALAN), Arrays.copyOf(u, 32));
        ByteArrayOutputStream bahan = new ByteArrayOutputStream();
        tulisByte(bahan, BANTALAN);
        tulisByte(bahan, id);
        byte[] data = md5(bahan.toByteArray());
        for (int i = 0; i <= 19; i++) data = rc4(xorKunci(kunci, i), data);
        return Arrays.equals(data, Arrays.copyOf(u, 16));
    }

    /** Algoritme 3.3 terbalik: kata sandi pemilik -> sandi pengguna terbantal. */
    private static byte[] sandiPenggunaDariO(byte[] sandiPemilik, byte[] o,
                                             KonteksSandi ctx) {
        byte[] ringkas = md5(bantal(sandiPemilik));
        if (ctx.r >= 3)
            for (int i = 0; i < 50; i++) ringkas = md5(ringkas);
        byte[] kunciPemilik = Arrays.copyOf(ringkas, ctx.panjangKunci);
        byte[] data = Arrays.copyOf(o, Math.min(32, o.length));
        if (ctx.r == 2) return rc4(kunciPemilik, data);
        for (int i = 19; i >= 0; i--) data = rc4(xorKunci(kunciPemilik, i), data);
        return data;
    }

    private static byte[] xorKunci(byte[] kunci, int nilai) {
        byte[] hasil = new byte[kunci.length];
        for (int i = 0; i < kunci.length; i++) hasil[i] = (byte) (kunci[i] ^ nilai);
        return hasil;
    }

    /** R5/R6 (AES-256): periksa /U lalu /O, turunkan kunci berkas. */
    private static byte[] bukaKunciR56(String kamusEnc, byte[] o, byte[] u,
                                       String kataSandi, int r) throws IOException {
        byte[] ue = stringDariKamus(kamusEnc, "UE");
        byte[] oe = stringDariKamus(kamusEnc, "OE");
        if (u.length < 48 || o.length < 48 || ue == null || oe == null)
            throw new IOException("Kamus enkripsi AES-256 tidak lengkap.");
        byte[] sandi = kataSandi.getBytes(StandardCharsets.UTF_8);
        if (sandi.length > 127) sandi = Arrays.copyOf(sandi, 127);
        // Pengguna: hash(sandi + garam validasi U) == U[0..32)
        byte[] hashU = hashR56(sandi, Arrays.copyOfRange(u, 32, 40), null, r);
        if (Arrays.equals(hashU, Arrays.copyOf(u, 32))) {
            byte[] kunciU = sha("SHA-256", sandi, Arrays.copyOfRange(u, 40, 48));
            return aesCbc(kunciU, new byte[16], ue, false, false);
        }
        // Pemilik: hash(sandi + garam validasi O + U[0..48)) == O[0..32)
        byte[] hashO = hashR56(sandi, Arrays.copyOfRange(o, 32, 40),
                Arrays.copyOf(u, 48), r);
        if (Arrays.equals(hashO, Arrays.copyOf(o, 32))) {
            byte[] kunciO = sha("SHA-256", sandi, Arrays.copyOfRange(o, 40, 48),
                    Arrays.copyOf(u, 48));
            return aesCbc(kunciO, new byte[16], oe, false, false);
        }
        throw new SandiSalahException("Kata sandi salah.");
    }

    private static byte[] hashR56(byte[] sandi, byte[] garam, byte[] kunciPengguna, int r)
            throws IOException {
        if (r == 5)
            return kunciPengguna == null
                    ? sha("SHA-256", sandi, garam)
                    : sha("SHA-256", sandi, garam, kunciPengguna);
        // R6 Algoritme 2.B: putaran hash + AES-128 sampai syarat berhenti.
        byte[] k = kunciPengguna == null
                ? sha("SHA-256", sandi, garam)
                : sha("SHA-256", sandi, garam, kunciPengguna);
        byte[] ekor = kunciPengguna == null ? new byte[0] : kunciPengguna;
        int putaran = 0;
        while (true) {
            ByteArrayOutputStream satu = new ByteArrayOutputStream();
            tulisByte(satu, sandi);
            tulisByte(satu, k);
            tulisByte(satu, ekor);
            byte[] k1Bahan = satu.toByteArray();
            byte[] k1 = new byte[k1Bahan.length * 64];
            for (int i = 0; i < 64; i++)
                System.arraycopy(k1Bahan, 0, k1, i * k1Bahan.length, k1Bahan.length);
            byte[] e = aesCbc(Arrays.copyOf(k, 16), Arrays.copyOfRange(k, 16, 32),
                    k1, true, false);
            int jumlah = 0;
            for (int i = 0; i < 16; i++) jumlah += e[i] & 0xFF;
            String alg = jumlah % 3 == 0 ? "SHA-256"
                    : jumlah % 3 == 1 ? "SHA-384" : "SHA-512";
            k = Arrays.copyOf(sha(alg, e), 32);
            putaran++;
            if (putaran >= 64 && (e[e.length - 1] & 0xFF) <= putaran - 32) break;
        }
        return k;
    }

    // ---------- dekripsi per objek & tulis ulang ----------

    private static byte[] dekripsiData(byte[] data, Objek o, KonteksSandi ctx,
                                       boolean aliran) throws IOException {
        String namaSaring = aliran ? ctx.saringAliran : ctx.saringString;
        String metode = ctx.metodeSaring.get(namaSaring);
        if (metode == null) metode = ctx.r >= 5 ? "AESV3" : "V2";
        if (metode.equals("None") || namaSaring.equals("Identity")) return data;
        if (metode.equals("V2")) {
            return rc4(kunciObjek(o, ctx, false), data);
        }
        if (metode.equals("AESV2") || metode.equals("AESV3")) {
            // AESV2/AESV3: IV 16 byte di depan + isi kelipatan 16
            // (bantalan PKCS7), jadi minimum 32 byte. String kosong/
            // pendek yang ditinggal polos sebagian penulis diterima
            // apa adanya; yang >= 32 tetapi bukan kelipatan 16 tidak
            // mungkin ciphertext AES — laporkan apa adanya, jangan
            // diteruskan ke cipher jadi pesan yang menyesatkan.
            if (data.length < 32) return data;
            if ((data.length - 16) % 16 != 0)
                throw new IOException("Data " + metode + " objek " + o.nomor
                        + " rusak: " + data.length
                        + " byte, sesudah IV 16 byte sisanya bukan kelipatan 16.");
            byte[] iv = Arrays.copyOf(data, 16);
            byte[] isi = Arrays.copyOfRange(data, 16, data.length);
            byte[] kunci = metode.equals("AESV2")
                    ? kunciObjek(o, ctx, true) : ctx.kunciBerkas;
            return aesCbc(kunci, iv, isi, false, true);
        }
        throw new IOException("Metode enkripsi PDF tidak didukung: " + metode);
    }

    /** Algoritme 3.1: kunci per objek (AESV2 menambah "sAlT"). */
    private static byte[] kunciObjek(Objek o, KonteksSandi ctx, boolean aes) {
        ByteArrayOutputStream bahan = new ByteArrayOutputStream();
        tulisByte(bahan, ctx.kunciBerkas);
        tulisByte(bahan, new byte[]{(byte) o.nomor, (byte) (o.nomor >> 8),
                (byte) (o.nomor >> 16), (byte) o.generasi, (byte) (o.generasi >> 8)});
        if (aes) tulisByte(bahan, "sAlT".getBytes(StandardCharsets.US_ASCII));
        return Arrays.copyOf(md5(bahan.toByteArray()),
                Math.min(ctx.panjangKunci + 5, 16));
    }

    /**
     * Dekripsi string-string di kamus objek (di luar aliran), per
     * objek dengan kunci objeknya. Yang didekripsi hanya string
     * sungguhan — literal "(...)" dan hex "<...>" satu kurung sudut.
     * Pembatas kamus "<<"/">>" bukan string: "<" kedua dari "<<"
     * diikuti spasi/nama, dan memperlakukannya sebagai awal string
     * hex membuat seluruh isi kamus sampai ">" pertama ter-hex-decode
     * jadi byte sampah lalu gagal AES (bukan kelipatan 16) atau,
     * untuk kamus pendek/RC4, diam-diam merusak kamus. Komentar "%"
     * sampai akhir baris juga bukan string. String di kamus
     * enkripsi tidak sampai ke sini (objeknya dibuang di
     * tulisUlangTanpaEnkripsi), /ID trailer tidak pernah diproses,
     * dan /Contents tanda tangan tidak terenkripsi (spesifikasi).
     */
    private static String dekripsiStringKamus(String kamus, Objek o, KonteksSandi ctx)
            throws IOException {
        boolean tandaTangan = kamus.contains("/ByteRange");
        StringBuilder hasil = new StringBuilder(kamus.length());
        String namaTerakhir = "";
        int i = 0;
        while (i < kamus.length()) {
            char c = kamus.charAt(i);
            char d = i + 1 < kamus.length() ? kamus.charAt(i + 1) : '\0';
            if (c == '<' && d == '<') {
                hasil.append("<<");
                namaTerakhir = "";
                i += 2;
            } else if (c == '>' && d == '>') {
                hasil.append(">>");
                namaTerakhir = "";
                i += 2;
            } else if (c == '%') {
                int akhirBaris = i;
                while (akhirBaris < kamus.length()
                        && kamus.charAt(akhirBaris) != '\n'
                        && kamus.charAt(akhirBaris) != '\r') akhirBaris++;
                hasil.append(kamus, i, akhirBaris);
                namaTerakhir = "";
                i = akhirBaris;
            } else if (c == '/') {
                int j = i + 1;
                while (j < kamus.length()
                        && !Character.isWhitespace(kamus.charAt(j))
                        && "/<>[](){}%".indexOf(kamus.charAt(j)) < 0) j++;
                namaTerakhir = kamus.substring(i + 1, j);
                hasil.append(kamus, i, j);
                i = j;
            } else if (c == '(') {
                int[] akhir = new int[1];
                byte[] mentah = bacaStringLiteral(kamus, i, akhir);
                if (tandaTangan && namaTerakhir.equals("Contents")) {
                    hasil.append(kamus, i, akhir[0]);
                } else {
                    hasil.append('<')
                            .append(byteKeHex(dekripsiData(mentah, o, ctx, false)))
                            .append('>');
                }
                namaTerakhir = "";
                i = akhir[0];
            } else if (c == '<') {
                int tutup = kamus.indexOf('>', i);
                if (tutup < 0) { hasil.append(kamus.substring(i)); break; }
                byte[] mentah = hexKeByte(kamus.substring(i + 1, tutup));
                if (tandaTangan && namaTerakhir.equals("Contents")) {
                    hasil.append(kamus, i, tutup + 1);
                } else {
                    hasil.append('<')
                            .append(byteKeHex(dekripsiData(mentah, o, ctx, false)))
                            .append('>');
                }
                namaTerakhir = "";
                i = tutup + 1;
            } else {
                hasil.append(c);
                if (!Character.isWhitespace(c)) namaTerakhir = "";
                i++;
            }
        }
        return hasil.toString();
    }

    private static byte[] tulisUlangTanpaEnkripsi(byte[] pdf,
                                                  Map<Integer, Objek> objek,
                                                  KonteksSandi ctx)
            throws IOException {
        // Kembangkan object stream sesudah aliran didekripsi: string di
        // dalamnya tidak terenkripsi sendiri-sendiri.
        Map<Integer, Objek> keluar = new TreeMap<>();
        for (Objek o : objek.values()) {
            if (o.nomor == ctx.nomorObjekEnkripsi) continue;
            if ("XRef".equals(namaDariKamus(o.kamus, "Type"))) continue;
            Objek baru = new Objek();
            baru.nomor = o.nomor;
            baru.generasi = o.generasi;
            baru.kamus = dekripsiStringKamus(o.kamus, o, ctx);
            baru.adaAliran = o.adaAliran;
            if (o.adaAliran) {
                boolean metadataPolos = !ctx.enkripsiMetadata
                        && "Metadata".equals(namaDariKamus(o.kamus, "Type"));
                baru.aliran = metadataPolos ? o.aliran
                        : dekripsiData(o.aliran, o, ctx, true);
            }
            keluar.put(baru.nomor, baru);
        }
        kembangkanObjStm(keluar);

        String trailer = kamusTrailer(pdf, objek);
        int[] root = refDariKamus(trailer, "Root");
        if (root == null) {
            for (Objek o : keluar.values())
                if ("Catalog".equals(namaDariKamus(o.kamus, "Type"))) {
                    root = new int[]{o.nomor, o.generasi};
                    break;
                }
        }
        int[] info = refDariKamus(trailer, "Info");

        ByteArrayOutputStream hasil = new ByteArrayOutputStream();
        String kepala = new String(pdf, 0, Math.min(16, pdf.length),
                StandardCharsets.ISO_8859_1);
        String versi = kepala.startsWith("%PDF-") && kepala.length() >= 8
                ? kepala.substring(0, 8) : "%PDF-1.7";
        tulisByte(hasil, (versi + "\n%\u00E2\u00E3\u00CF\u00D3\n")
                .getBytes(StandardCharsets.ISO_8859_1));
        int maks = 0;
        Map<Integer, Integer> offset = new HashMap<>();
        for (Objek o : keluar.values()) {
            maks = Math.max(maks, o.nomor);
            offset.put(o.nomor, hasil.size());
            tulisByte(hasil, (o.nomor + " " + o.generasi + " obj\n")
                    .getBytes(StandardCharsets.US_ASCII));
            String kamus = o.kamus.trim();
            if (kamus.isEmpty()) kamus = "<< >>";
            if (o.adaAliran) {
                kamus = aturPanjangAliran(kamus, o.aliran.length);
                tulisByte(hasil, kamus.getBytes(StandardCharsets.ISO_8859_1));
                tulisByte(hasil, "\nstream\n".getBytes(StandardCharsets.US_ASCII));
                tulisByte(hasil, o.aliran);
                tulisByte(hasil, "\nendstream".getBytes(StandardCharsets.US_ASCII));
            } else {
                tulisByte(hasil, kamus.getBytes(StandardCharsets.ISO_8859_1));
            }
            tulisByte(hasil, "\nendobj\n".getBytes(StandardCharsets.US_ASCII));
        }
        int xref = hasil.size();
        StringBuilder ekor = new StringBuilder();
        ekor.append("xref\n0 ").append(maks + 1).append('\n');
        ekor.append("0000000000 65535 f \n");
        for (int i = 1; i <= maks; i++) {
            Integer off = offset.get(i);
            if (off == null) ekor.append("0000000000 65535 f \n");
            else ekor.append(String.format(Locale.US, "%010d 00000 n \n", off));
        }
        ekor.append("trailer\n<< /Size ").append(maks + 1);
        if (root != null) ekor.append(" /Root ").append(root[0]).append(' ')
                .append(root[1]).append(" R");
        if (info != null && keluar.containsKey(info[0]))
            ekor.append(" /Info ").append(info[0]).append(' ')
                    .append(info[1]).append(" R");
        byte[] id = idBerkasPdf(pdf, objek);
        if (id.length > 0)
            ekor.append(" /ID [<").append(byteKeHex(id)).append("><")
                    .append(byteKeHex(id)).append(">]");
        ekor.append(" >>\nstartxref\n").append(xref).append("\n%%EOF");
        tulisByte(hasil, ekor.toString().getBytes(StandardCharsets.US_ASCII));
        return hasil.toByteArray();
    }

    private static String aturPanjangAliran(String kamus, int panjang) {
        Matcher m = Pattern.compile("/Length\\s+\\d+(\\s+\\d+\\s+R)?").matcher(kamus);
        if (m.find()) return m.replaceFirst("/Length " + panjang);
        int tutup = kamus.lastIndexOf(">>");
        if (tutup < 0) return "<< /Length " + panjang + " >>";
        return kamus.substring(0, tutup) + " /Length " + panjang + " >>"
                + kamus.substring(tutup + 2);
    }

    /** Objek di dalam object stream menjadi objek biasa. */
    private static void kembangkanObjStm(Map<Integer, Objek> objek) {
        List<Objek> daftar = new ArrayList<>(objek.values());
        for (Objek o : daftar) {
            if (!"ObjStm".equals(namaDariKamus(o.kamus, "Type")) || !o.adaAliran)
                continue;
            try {
                byte[] isi = dekodeAliran(o);
                int pertama = intDariKamus(o.kamus, "First", 0);
                int jumlah = intDariKamus(o.kamus, "N", 0);
                if (pertama <= 0 || pertama > isi.length || jumlah <= 0) continue;
                String kepala = new String(isi, 0, pertama, StandardCharsets.ISO_8859_1);
                String[] token = kepala.trim().split("\\s+");
                for (int i = 0; i + 1 < token.length && i / 2 < jumlah; i += 2) {
                    int nomor = Integer.parseInt(token[i]);
                    int off = Integer.parseInt(token[i + 1]);
                    int mulai = pertama + off;
                    int akhir = isi.length;
                    if (i + 3 < token.length)
                        akhir = pertama + Integer.parseInt(token[i + 3]);
                    if (mulai < 0 || mulai > isi.length) continue;
                    akhir = Math.max(mulai, Math.min(akhir, isi.length));
                    if (!objek.containsKey(nomor)) {
                        Objek baru = new Objek();
                        baru.nomor = nomor;
                        baru.generasi = 0;
                        baru.kamus = new String(isi, mulai, akhir - mulai,
                                StandardCharsets.ISO_8859_1).trim();
                        objek.put(nomor, baru);
                    }
                }
                objek.remove(o.nomor);
            } catch (Exception ignored) {
                // Object stream rusak: biarkan, halaman lain tetap jalan.
            }
        }
    }

    // ---------- primitif kripto ----------

    /** RC4 ditulis sendiri. */
    static byte[] rc4(byte[] kunci, byte[] data) {
        int[] s = new int[256];
        for (int i = 0; i < 256; i++) s[i] = i;
        int j = 0;
        for (int i = 0; i < 256; i++) {
            j = (j + s[i] + (kunci[i % kunci.length] & 0xFF)) & 0xFF;
            int t = s[i]; s[i] = s[j]; s[j] = t;
        }
        byte[] hasil = new byte[data.length];
        int a = 0, b = 0;
        for (int n = 0; n < data.length; n++) {
            a = (a + 1) & 0xFF;
            b = (b + s[a]) & 0xFF;
            int t = s[a]; s[a] = s[b]; s[b] = t;
            hasil[n] = (byte) (data[n] ^ s[(s[a] + s[b]) & 0xFF]);
        }
        return hasil;
    }

    private static byte[] md5(byte[] data) {
        try {
            return MessageDigest.getInstance("MD5").digest(data);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static byte[] sha(String alg, byte[]... bagian) {
        try {
            MessageDigest md = MessageDigest.getInstance(alg);
            for (byte[] b : bagian) md.update(b);
            return md.digest();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /** AES-CBC platform; bantalan PKCS7 bila diminta. */
    static byte[] aesCbc(byte[] kunci, byte[] iv, byte[] data,
                         boolean enkripsi, boolean bantalan) throws IOException {
        try {
            Cipher cipher = Cipher.getInstance(
                    bantalan ? "AES/CBC/PKCS5Padding" : "AES/CBC/NoPadding");
            cipher.init(enkripsi ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE,
                    new SecretKeySpec(kunci, "AES"), new IvParameterSpec(iv));
            return cipher.doFinal(data);
        } catch (Exception e) {
            throw new IOException("AES gagal: " + e.getMessage());
        }
    }

    private static void tulisByte(ByteArrayOutputStream o, byte[] b) {
        try { o.write(b); } catch (IOException e) { throw new RuntimeException(e); }
    }

    // ---------- dekode aliran isi ----------

    private static byte[] dekodeAliran(Objek o) throws IOException {
        byte[] data = o.aliran == null ? new byte[0] : o.aliran;
        List<String> saring = daftarSaring(o.kamus);
        for (String nama : saring) {
            if (nama.equals("FlateDecode") || nama.equals("Fl")) {
                data = bukaFlate(data);
                data = terapkanPrediktor(data, o.kamus);
            } else if (nama.equals("ASCII85Decode") || nama.equals("A85")) {
                data = bukaAscii85(data);
            } else if (nama.equals("ASCIIHexDecode") || nama.equals("AHx")) {
                data = hexKeByte(new String(data, StandardCharsets.ISO_8859_1)
                        .replace(">", ""));
            } else if (nama.equals("RunLengthDecode") || nama.equals("RL")) {
                data = bukaRunLength(data);
            } else if (nama.equals("DCTDecode") || nama.equals("CCITTFaxDecode")
                    || nama.equals("JBIG2Decode") || nama.equals("JPXDecode")) {
                return new byte[0]; // gambar: bukan teks
            }
            // Saring tak dikenal: kembalikan apa adanya, pemanggil menilai.
        }
        return data;
    }

    private static List<String> daftarSaring(String kamus) {
        List<String> hasil = new ArrayList<>();
        int idx = kamus.indexOf("/Filter");
        if (idx < 0) return hasil;
        String sisa = kamus.substring(idx + 7);
        Matcher m = Pattern.compile("^\\s*(\\[[^\\]]*\\]|/[A-Za-z0-9_.\\-]+)").matcher(sisa);
        if (!m.find()) return hasil;
        Matcher nama = Pattern.compile("/([A-Za-z0-9_.\\-]+)").matcher(m.group(1));
        while (nama.find()) hasil.add(nama.group(1));
        return hasil;
    }

    private static byte[] bukaFlate(byte[] data) throws IOException {
        for (boolean mentah : new boolean[]{false, true}) {
            try {
                Inflater inf = new Inflater(mentah);
                inf.setInput(data);
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] buf = new byte[65536];
                int n;
                while ((n = inf.inflate(buf)) > 0) o.write(buf, 0, n);
                inf.end();
                if (o.size() > 0 || data.length == 0) return o.toByteArray();
            } catch (Exception ignored) {
                // coba varian berikutnya
            }
        }
        throw new IOException("Aliran FlateDecode tidak bisa dibuka.");
    }

    private static byte[] terapkanPrediktor(byte[] data, String kamus) {
        int prediktor = intDariKamus(kamus, "Predictor", 1);
        if (prediktor <= 1) return data;
        int kolom = intDariKamus(kamus, "Columns", 1);
        int warna = intDariKamus(kamus, "Colors", 1);
        int bit = intDariKamus(kamus, "BitsPerComponent", 8);
        int bytePerPiksel = Math.max(1, (warna * bit + 7) / 8);
        int bytePerBaris = Math.max(1, (kolom * warna * bit + 7) / 8);
        if (prediktor == 2) { // TIFF
            byte[] hasil = data.clone();
            for (int baris = 0; baris * bytePerBaris < hasil.length; baris++) {
                int awal = baris * bytePerBaris;
                for (int i = bytePerPiksel; i < bytePerBaris
                        && awal + i < hasil.length; i++)
                    hasil[awal + i] = (byte) (hasil[awal + i] + hasil[awal + i - bytePerPiksel]);
            }
            return hasil;
        }
        // PNG: tiap baris diawali byte jenis saring.
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] sebelumnya = new byte[bytePerBaris];
        int pos = 0;
        while (pos < data.length) {
            int jenis = data[pos++] & 0xFF;
            int ambil = Math.min(bytePerBaris, data.length - pos);
            byte[] baris = new byte[bytePerBaris];
            System.arraycopy(data, pos, baris, 0, ambil);
            pos += ambil;
            for (int i = 0; i < bytePerBaris; i++) {
                int kiri = i >= bytePerPiksel ? baris[i - bytePerPiksel] & 0xFF : 0;
                int atas = sebelumnya[i] & 0xFF;
                int kiriAtas = i >= bytePerPiksel ? sebelumnya[i - bytePerPiksel] & 0xFF : 0;
                int nilai = baris[i] & 0xFF;
                switch (jenis) {
                    case 1: nilai += kiri; break;
                    case 2: nilai += atas; break;
                    case 3: nilai += (kiri + atas) / 2; break;
                    case 4: nilai += paeth(kiri, atas, kiriAtas); break;
                    default: break;
                }
                baris[i] = (byte) nilai;
            }
            o.write(baris, 0, bytePerBaris);
            sebelumnya = baris;
        }
        return o.toByteArray();
    }

    private static int paeth(int a, int b, int c) {
        int p = a + b - c;
        int pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c);
        if (pa <= pb && pa <= pc) return a;
        if (pb <= pc) return b;
        return c;
    }

    private static byte[] bukaAscii85(byte[] data) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        long nilai = 0;
        int jumlah = 0;
        for (byte b : data) {
            char c = (char) (b & 0xFF);
            if (Character.isWhitespace(c)) continue;
            if (c == '<' || c == '~' || c == '>') continue;
            if (c == 'z' && jumlah == 0) {
                o.write(new byte[4], 0, 4);
                continue;
            }
            if (c < '!' || c > 'u') continue;
            nilai = nilai * 85 + (c - '!');
            jumlah++;
            if (jumlah == 5) {
                for (int i = 3; i >= 0; i--) o.write((int) (nilai >> (8 * i)) & 0xFF);
                nilai = 0;
                jumlah = 0;
            }
        }
        if (jumlah > 1) {
            for (int i = jumlah; i < 5; i++) nilai = nilai * 85 + 84;
            for (int i = 3; i >= 5 - jumlah; i--)
                o.write((int) (nilai >> (8 * i)) & 0xFF);
        }
        return o.toByteArray();
    }

    private static byte[] bukaRunLength(byte[] data) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int i = 0;
        while (i < data.length) {
            int panjang = data[i++] & 0xFF;
            if (panjang == 128) break;
            if (panjang < 128) {
                int ambil = Math.min(panjang + 1, data.length - i);
                o.write(data, i, ambil);
                i += ambil;
            } else if (i < data.length) {
                byte b = data[i++];
                for (int k = 0; k < 257 - panjang; k++) o.write(b);
            }
        }
        return o.toByteArray();
    }

    // ---------- urutan halaman & teks ----------

    private static List<Objek> urutanHalaman(byte[] pdf, Map<Integer, Objek> objek) {
        List<Objek> hasil = new ArrayList<>();
        String trailer = kamusTrailer(pdf, objek);
        int[] rootRef = refDariKamus(trailer, "Root");
        Objek root = rootRef == null ? null : objek.get(rootRef[0]);
        if (root == null)
            for (Objek o : objek.values())
                if ("Catalog".equals(namaDariKamus(o.kamus, "Type"))) { root = o; break; }
        if (root != null) {
            int[] pagesRef = refDariKamus(root.kamus, "Pages");
            Objek pages = pagesRef == null ? null : objek.get(pagesRef[0]);
            if (pages != null)
                kumpulkanHalaman(objek, pages, null, hasil, new HashSet<>(), 0);
        }
        if (hasil.isEmpty()) {
            List<Objek> semua = new ArrayList<>(objek.values());
            semua.sort(Comparator.comparingInt(o -> o.nomor));
            for (Objek o : semua)
                if ("Page".equals(namaDariKamus(o.kamus, "Type"))) hasil.add(o);
        }
        return hasil;
    }

    private static void kumpulkanHalaman(Map<Integer, Objek> objek, Objek simpul,
                                         String sumberDiturunkan, List<Objek> hasil,
                                         Set<Integer> dikunjungi, int dalam) {
        if (simpul == null || dalam > 40 || !dikunjungi.add(simpul.nomor)) return;
        String sumber = sumberDariKamus(objek, simpul.kamus);
        if (sumber == null) sumber = sumberDiturunkan;
        if ("Page".equals(namaDariKamus(simpul.kamus, "Type"))) {
            // Simpan sumber warisan di kamus salinan agar teks bisa memakai.
            if (sumber != null && sumberDariKamus(objek, simpul.kamus) == null) {
                Objek salinan = new Objek();
                salinan.nomor = simpul.nomor;
                salinan.generasi = simpul.generasi;
                salinan.kamus = simpul.kamus + " /Resources " + sumber;
                salinan.aliran = simpul.aliran;
                salinan.adaAliran = simpul.adaAliran;
                hasil.add(salinan);
            } else {
                hasil.add(simpul);
            }
            return;
        }
        int idxKids = simpul.kamus.indexOf("/Kids");
        if (idxKids < 0) {
            if (simpul.adaAliran || simpul.kamus.contains("/Contents")) hasil.add(simpul);
            return;
        }
        int buka = simpul.kamus.indexOf('[', idxKids);
        int tutup = buka < 0 ? -1 : simpul.kamus.indexOf(']', buka);
        if (buka < 0 || tutup < 0) return;
        Matcher m = Pattern.compile("(\\d+)\\s+(\\d+)\\s+R")
                .matcher(simpul.kamus.substring(buka, tutup));
        while (m.find()) {
            try {
                Objek anak = objek.get(Integer.parseInt(m.group(1)));
                kumpulkanHalaman(objek, anak, sumber, hasil, dikunjungi, dalam + 1);
            } catch (Exception ignored) {}
        }
    }

    /** Teks kamus /Resources (langsung atau lewat rujukan), atau null. */
    private static String sumberDariKamus(Map<Integer, Objek> objek, String kamus) {
        int[] ref = refDariKamus(kamus, "Resources");
        if (ref != null) {
            Objek o = objek.get(ref[0]);
            return o == null ? null : o.kamus;
        }
        int idx = kamus.indexOf("/Resources");
        if (idx < 0) return null;
        int buka = kamus.indexOf("<<", idx);
        return buka < 0 ? null : potongKamus(kamus, buka);
    }

    private static final class Huruf {
        Map<Integer, String> keUnicode; // ToUnicode, boleh null
        Map<Integer, String> beda;      // Differences, boleh null
        boolean duaByte;
    }

    private static Map<String, Huruf> petaHuruf(Map<Integer, Objek> objek, Objek halaman) {
        Map<String, Huruf> hasil = new HashMap<>();
        String sumber = sumberDariKamus(objek, halaman.kamus);
        if (sumber == null) return hasil;
        String kamusHuruf = null;
        int[] refHuruf = refDariKamus(sumber, "Font");
        if (refHuruf != null) {
            Objek o = objek.get(refHuruf[0]);
            if (o != null) kamusHuruf = o.kamus;
        } else {
            int idx = sumber.indexOf("/Font");
            if (idx >= 0) {
                int buka = sumber.indexOf("<<", idx);
                if (buka >= 0) kamusHuruf = potongKamus(sumber, buka);
            }
        }
        if (kamusHuruf == null) return hasil;
        Matcher m = Pattern.compile("/([A-Za-z0-9_.\\-]+)\\s+(\\d+)\\s+(\\d+)\\s+R")
                .matcher(kamusHuruf);
        while (m.find()) {
            Objek font = objek.get(Integer.parseInt(m.group(2)));
            if (font != null) hasil.put(m.group(1), bacaHuruf(objek, font));
        }
        Matcher langsung = Pattern.compile("/([A-Za-z0-9_.\\-]+)\\s*<<").matcher(kamusHuruf);
        while (langsung.find()) {
            if (hasil.containsKey(langsung.group(1))) continue;
            Objek font = new Objek();
            font.kamus = potongKamus(kamusHuruf, langsung.end() - 2);
            hasil.put(langsung.group(1), bacaHuruf(objek, font));
        }
        return hasil;
    }

    private static Huruf bacaHuruf(Map<Integer, Objek> objek, Objek font) {
        Huruf h = new Huruf();
        String sub = namaDariKamus(font.kamus, "Subtype");
        h.duaByte = sub.equals("Type0") || sub.equals("CIDFontType0")
                || sub.equals("CIDFontType2");
        int[] refUnicode = refDariKamus(font.kamus, "ToUnicode");
        if (refUnicode != null) {
            Objek cmap = objek.get(refUnicode[0]);
            if (cmap != null && cmap.adaAliran) {
                try {
                    h.keUnicode = parseCMap(new String(dekodeAliran(cmap),
                            StandardCharsets.ISO_8859_1));
                } catch (Exception ignored) {}
            }
        }
        h.beda = parseDifferences(font.kamus);
        return h;
    }

    private static Map<Integer, String> parseCMap(String cmap) {
        Map<Integer, String> hasil = new HashMap<>();
        Matcher bfchar = Pattern.compile(
                "beginbfchar(.*?)endbfchar", Pattern.DOTALL).matcher(cmap);
        while (bfchar.find()) {
            Matcher pasangan = Pattern.compile("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>")
                    .matcher(bfchar.group(1));
            while (pasangan.find())
                hasil.put(Integer.parseInt(pasangan.group(1), 16),
                        utf16DariHex(pasangan.group(2)));
        }
        Matcher bfrange = Pattern.compile(
                "beginbfrange(.*?)endbfrange", Pattern.DOTALL).matcher(cmap);
        while (bfrange.find()) {
            String isi = bfrange.group(1);
            Matcher daftar = Pattern.compile(
                    "<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*\\[([^\\]]*)\\]")
                    .matcher(isi);
            while (daftar.find()) {
                int awal = Integer.parseInt(daftar.group(1), 16);
                Matcher nilai = Pattern.compile("<([0-9A-Fa-f]+)>").matcher(daftar.group(3));
                int kode = awal;
                while (nilai.find()) hasil.put(kode++, utf16DariHex(nilai.group(1)));
            }
            Matcher rentang = Pattern.compile(
                    "<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>")
                    .matcher(isi);
            while (rentang.find()) {
                int awal = Integer.parseInt(rentang.group(1), 16);
                int akhir = Integer.parseInt(rentang.group(2), 16);
                String dasar = utf16DariHex(rentang.group(3));
                if (dasar.length() == 1 && akhir - awal < 65536)
                    for (int kode = awal; kode <= akhir; kode++)
                        hasil.put(kode, String.valueOf((char) (dasar.charAt(0) + kode - awal)));
            }
        }
        return hasil;
    }

    private static String utf16DariHex(String hex) {
        byte[] b = hexKeByte(hex);
        if (b.length % 2 == 1) return new String(b, StandardCharsets.ISO_8859_1);
        return new String(b, StandardCharsets.UTF_16BE);
    }

    private static Map<Integer, String> parseDifferences(String kamusFont) {
        int idx = kamusFont.indexOf("/Differences");
        if (idx < 0) return null;
        int buka = kamusFont.indexOf('[', idx);
        int tutup = buka < 0 ? -1 : kamusFont.indexOf(']', buka);
        if (buka < 0 || tutup < 0) return null;
        Map<Integer, String> hasil = new HashMap<>();
        String[] token = kamusFont.substring(buka + 1, tutup).trim().split("\\s+");
        int kode = 0;
        for (String t : token) {
            if (t.startsWith("/")) {
                hasil.put(kode++, namaGlifKeTeks(t.substring(1)));
            } else {
                try { kode = Integer.parseInt(t); } catch (Exception ignored) {}
            }
        }
        return hasil.isEmpty() ? null : hasil;
    }

    private static String namaGlifKeTeks(String nama) {
        if (nama.length() == 1) return nama;
        String dasar = nama;
        int titik = dasar.indexOf('.');
        if (titik > 0) dasar = dasar.substring(0, titik);
        switch (dasar) {
            case "space": return " ";
            case "exclam": return "!";
            case "quotedbl": return "\"";
            case "numbersign": return "#";
            case "dollar": return "$";
            case "percent": return "%";
            case "ampersand": return "&";
            case "quotesingle": case "quoteright": return "\u2019";
            case "quoteleft": return "\u2018";
            case "parenleft": return "(";
            case "parenright": return ")";
            case "asterisk": return "*";
            case "plus": return "+";
            case "comma": return ",";
            case "hyphen": case "minus": return "-";
            case "period": return ".";
            case "slash": return "/";
            case "colon": return ":";
            case "semicolon": return ";";
            case "less": return "<";
            case "equal": return "=";
            case "greater": return ">";
            case "question": return "?";
            case "at": return "@";
            case "bracketleft": return "[";
            case "backslash": return "\\";
            case "bracketright": return "]";
            case "asciicircum": return "^";
            case "underscore": return "_";
            case "grave": return "`";
            case "braceleft": return "{";
            case "bar": return "|";
            case "braceright": return "}";
            case "asciitilde": return "~";
            case "Euro": return "\u20AC";
            case "bullet": return "\u2022";
            case "endash": return "\u2013";
            case "emdash": return "\u2014";
            case "quotedblleft": return "\u201C";
            case "quotedblright": return "\u201D";
            case "ellipsis": return "\u2026";
            case "trademark": return "\u2122";
            case "copyright": return "\u00A9";
            case "registered": return "\u00AE";
            case "degree": return "\u00B0";
            case "plusminus": return "\u00B1";
            case "multiply": return "\u00D7";
            case "divide": return "\u00F7";
            case "fi": return "fi";
            case "fl": return "fl";
            case "ff": return "ff";
            case "ffi": return "ffi";
            case "ffl": return "ffl";
            case "zero": return "0";
            case "one": return "1";
            case "two": return "2";
            case "three": return "3";
            case "four": return "4";
            case "five": return "5";
            case "six": return "6";
            case "seven": return "7";
            case "eight": return "8";
            case "nine": return "9";
            default: break;
        }
        // Huruf beraksen: eacute, Ntilde, ccedilla, ...
        String[][] aksen = {
                {"acute", "\u0301"}, {"grave", "\u0300"}, {"dieresis", "\u0308"},
                {"circumflex", "\u0302"}, {"tilde", "\u0303"}, {"cedilla", "\u0327"},
                {"ring", "\u030A"}, {"ogonek", "\u0328"}, {"caron", "\u030C"},
                {"breve", "\u0306"}, {"macron", "\u0304"}, {"dotaccent", "\u0307"},
                {"hungarumlaut", "\u030B"}};
        for (String[] a : aksen) {
            if (dasar.endsWith(a[0]) && dasar.length() > a[0].length()) {
                String huruf = dasar.substring(0, dasar.length() - a[0].length());
                if (huruf.length() == 1)
                    return java.text.Normalizer.normalize(huruf + a[1],
                            java.text.Normalizer.Form.NFC);
            }
        }
        if (dasar.startsWith("uni") && dasar.length() == 7) {
            try {
                return String.valueOf((char) Integer.parseInt(dasar.substring(3), 16));
            } catch (Exception ignored) {}
        }
        return "";
    }

    private static final char[] WINANSI_80_9F = {
            '\u20AC', '\uFFFD', '\u201A', '\u0192', '\u201E', '\u2026', '\u2020',
            '\u2021', '\u02C6', '\u2030', '\u0160', '\u2039', '\u0152', '\uFFFD',
            '\u017D', '\uFFFD', '\uFFFD', '\u2018', '\u2019', '\u201C', '\u201D',
            '\u2022', '\u2013', '\u2014', '\u02DC', '\u2122', '\u0161', '\u203A',
            '\u0153', '\uFFFD', '\u017E', '\u0178'};

    private static String dekodeTeksHuruf(byte[] data, Huruf huruf) {
        StringBuilder sb = new StringBuilder();
        if (huruf != null && huruf.keUnicode != null && !huruf.keUnicode.isEmpty()) {
            int i = 0;
            while (i < data.length) {
                String cocok = null;
                int ambil = 0;
                if (i + 1 < data.length) {
                    int kode2 = ((data[i] & 0xFF) << 8) | (data[i + 1] & 0xFF);
                    cocok = huruf.keUnicode.get(kode2);
                    if (cocok != null) ambil = 2;
                }
                if (cocok == null) {
                    cocok = huruf.keUnicode.get(data[i] & 0xFF);
                    if (cocok != null) ambil = 1;
                }
                if (cocok == null) {
                    ambil = huruf.duaByte && i + 1 < data.length ? 2 : 1;
                    int kode = ambil == 2
                            ? ((data[i] & 0xFF) << 8) | (data[i + 1] & 0xFF)
                            : data[i] & 0xFF;
                    if (kode >= 32 && kode < 0xD800) sb.append((char) kode);
                } else {
                    sb.append(cocok);
                }
                i += ambil;
            }
            return sb.toString();
        }
        if (huruf != null && huruf.duaByte) {
            for (int i = 0; i + 1 < data.length; i += 2) {
                int kode = ((data[i] & 0xFF) << 8) | (data[i + 1] & 0xFF);
                if (kode >= 32 && kode < 0xD800) sb.append((char) kode);
            }
            return sb.toString();
        }
        for (byte b : data) {
            int kode = b & 0xFF;
            if (huruf != null && huruf.beda != null && huruf.beda.containsKey(kode)) {
                sb.append(huruf.beda.get(kode));
            } else if (kode >= 0x80 && kode <= 0x9F) {
                char c = WINANSI_80_9F[kode - 0x80];
                if (c != '\uFFFD') sb.append(c);
            } else if (kode >= 32 || kode == '\t') {
                sb.append((char) kode);
            }
        }
        return sb.toString();
    }

    private static String teksSatuHalaman(Map<Integer, Objek> objek, Objek halaman) {
        try {
            Map<String, Huruf> huruf = petaHuruf(objek, halaman);
            List<Objek> isi = new ArrayList<>();
            int[] refIsi = refDariKamus(halaman.kamus, "Contents");
            if (refIsi != null) {
                Objek o = objek.get(refIsi[0]);
                if (o != null) isi.add(o);
            } else {
                int idx = halaman.kamus.indexOf("/Contents");
                if (idx >= 0) {
                    int buka = halaman.kamus.indexOf('[', idx);
                    int tutup = buka < 0 ? -1 : halaman.kamus.indexOf(']', buka);
                    if (buka >= 0 && tutup > buka) {
                        Matcher m = Pattern.compile("(\\d+)\\s+(\\d+)\\s+R")
                                .matcher(halaman.kamus.substring(buka, tutup));
                        while (m.find()) {
                            Objek o = objek.get(Integer.parseInt(m.group(1)));
                            if (o != null) isi.add(o);
                        }
                    }
                }
            }
            StringBuilder hasil = new StringBuilder();
            for (Objek o : isi) {
                if (!o.adaAliran) continue;
                byte[] data;
                try {
                    data = dekodeAliran(o);
                } catch (Exception e) {
                    continue;
                }
                parseAliranIsi(data, huruf, hasil);
            }
            return rapikanTeks(hasil.toString());
        } catch (Exception e) {
            return "";
        }
    }

    private static String rapikanTeks(String teks) {
        String[] baris = teks.split("\n", -1);
        StringBuilder sb = new StringBuilder();
        int kosongBeruntun = 0;
        for (String b : baris) {
            String bersih = b.replaceAll("[ \\t]+$", "");
            if (bersih.trim().isEmpty()) {
                kosongBeruntun++;
                if (kosongBeruntun <= 1 && sb.length() > 0) sb.append('\n');
            } else {
                kosongBeruntun = 0;
                if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n')
                    sb.append('\n');
                sb.append(bersih);
                sb.append('\n');
            }
        }
        return sb.toString().trim();
    }

    /** Token aliran isi: byte[] string, String nama/operator, Double, List. */
    private static void parseAliranIsi(byte[] data, Map<String, Huruf> petaHuruf,
                                       StringBuilder hasil) {
        String s = new String(data, StandardCharsets.ISO_8859_1);
        List<Object> tumpukan = new ArrayList<>();
        Huruf hurufKini = null;
        double yTerakhir = Double.NaN;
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
                i = akhirKamus(s, i);
                tumpukan.add("<<kamus>>");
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
            // Operator.
            switch (token) {
                case "Tf":
                    for (Object o : tumpukan)
                        if (o instanceof String && ((String) o).startsWith("/"))
                            hurufKini = petaHuruf.get(((String) o).substring(1));
                    break;
                case "Tj":
                case "'":
                case "\"": {
                    if (!token.equals("Tj")) tambahBarisBaru(hasil);
                    byte[] teks = stringTerakhir(tumpukan);
                    if (teks != null) hasil.append(dekodeTeksHuruf(teks, hurufKini));
                    break;
                }
                case "TJ": {
                    for (Object o : tumpukan) {
                        if (o instanceof List) {
                            for (Object bagian : (List<?>) o) {
                                if (bagian instanceof byte[]) {
                                    hasil.append(dekodeTeksHuruf((byte[]) bagian, hurufKini));
                                } else if (bagian instanceof Double
                                        && (Double) bagian <= -120
                                        && hasil.length() > 0) {
                                    char akhir = hasil.charAt(hasil.length() - 1);
                                    if (akhir != ' ' && akhir != '\n') hasil.append(' ');
                                }
                            }
                        }
                    }
                    break;
                }
                case "Td":
                case "TD": {
                    List<Double> angkaDaftar = angkaDiTumpukan(tumpukan);
                    if (angkaDaftar.size() >= 2 && angkaDaftar.get(1) != 0)
                        tambahBarisBaru(hasil);
                    break;
                }
                case "T*":
                    tambahBarisBaru(hasil);
                    break;
                case "Tm": {
                    List<Double> angkaDaftar = angkaDiTumpukan(tumpukan);
                    if (angkaDaftar.size() >= 6) {
                        double y = angkaDaftar.get(5);
                        if (!Double.isNaN(yTerakhir) && Math.abs(y - yTerakhir) > 1)
                            tambahBarisBaru(hasil);
                        yTerakhir = y;
                    }
                    break;
                }
                case "BT":
                    yTerakhir = Double.NaN;
                    break;
                default:
                    break;
            }
            tumpukan.clear();
        }
    }

    private static int akhirKamus(String s, int buka) {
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

    private static List<Object> bacaArray(String s, int mulai, int[] akhir) {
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

    private static Double cobaAngka(String token) {
        if (token.isEmpty()) return null;
        char awal = token.charAt(0);
        if (!(Character.isDigit(awal) || awal == '-' || awal == '+' || awal == '.'))
            return null;
        try { return Double.parseDouble(token); } catch (Exception e) { return null; }
    }

    private static byte[] stringTerakhir(List<Object> tumpukan) {
        for (int i = tumpukan.size() - 1; i >= 0; i--)
            if (tumpukan.get(i) instanceof byte[]) return (byte[]) tumpukan.get(i);
        return null;
    }

    private static List<Double> angkaDiTumpukan(List<Object> tumpukan) {
        List<Double> hasil = new ArrayList<>();
        for (Object o : tumpukan) if (o instanceof Double) hasil.add((Double) o);
        return hasil;
    }

    private static void tambahBarisBaru(StringBuilder hasil) {
        if (hasil.length() == 0) return;
        if (hasil.charAt(hasil.length() - 1) != '\n') hasil.append('\n');
    }

    // ---------- ZIP ----------
    public static void kompresZip(File sumber, File tujuan) throws IOException {
        if (!sumber.exists()) throw new FileNotFoundException(sumber.getPath());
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

    /**
     * Ekstrak ZIP ke folder tujuan persis lama: folder tujuan digabung
     * dan berkas yang sudah ada ditimpa (tanpa nama unik), tetapi
     * entri yang melarikan diri keluar folder (zip-slip) dilewati.
     * Nol berkas terekstrak = galat, supaya pemanggil tidak membunyikan
     * nada sukses.
     */
    public static int ekstrakZip(File zip, File folderTujuan) throws IOException {
        int jumlah = 0;
        folderTujuan.mkdirs();
        String akar = folderTujuan.getCanonicalPath();
        try (ZipInputStream z = new ZipInputStream(new BufferedInputStream(new FileInputStream(zip)))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                File out = new File(folderTujuan, e.getName());
                String jalur = out.getCanonicalPath();
                if (!jalur.equals(akar) && !jalur.startsWith(akar + File.separator))
                    continue; // anti zip-slip
                if (e.isDirectory()) { out.mkdirs(); continue; }
                if (out.getParentFile() != null) out.getParentFile().mkdirs();
                try (OutputStream o = new BufferedOutputStream(new FileOutputStream(out))) {
                    byte[] buf = new byte[8192]; int n;
                    while ((n = z.read(buf)) > 0) o.write(buf, 0, n);
                }
                jumlah++;
            }
        }
        if (jumlah == 0)
            throw new IOException("ZIP tidak berisi berkas yang bisa diekstrak.");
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
