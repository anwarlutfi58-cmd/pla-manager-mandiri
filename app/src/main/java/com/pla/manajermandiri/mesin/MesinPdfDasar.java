package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Fondasi struktur PDF: parse objek/trailer/kamus dan dekode aliran isi.
 * Diwarisi MesinPdfDekripsi dan MesinPdfTeks. */
abstract class MesinPdfDasar {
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

    /** Objek di dalam object stream menjadi objek biasa. */
    static void kembangkanObjStm(Map<Integer, Objek> objek) {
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

    static void tulisByte(ByteArrayOutputStream o, byte[] b) {
        try { o.write(b); } catch (IOException e) { throw new RuntimeException(e); }
    }

    // ---------- dekode aliran isi ----------

    static byte[] dekodeAliran(Objek o) throws IOException {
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

    static List<String> daftarSaring(String kamus) {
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

    static byte[] bukaFlate(byte[] data) throws IOException {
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

    static byte[] terapkanPrediktor(byte[] data, String kamus) {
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

    static int paeth(int a, int b, int c) {
        int p = a + b - c;
        int pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c);
        if (pa <= pb && pa <= pc) return a;
        if (pb <= pc) return b;
        return c;
    }

    static byte[] bukaAscii85(byte[] data) {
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

    static byte[] bukaRunLength(byte[] data) {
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
}
