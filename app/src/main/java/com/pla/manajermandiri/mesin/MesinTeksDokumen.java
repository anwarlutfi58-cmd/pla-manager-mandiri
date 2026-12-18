package com.pla.manajermandiri.mesin;

import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Mesin teks & dokumen tulisan sendiri.
 *
 * - Dekode teks dengan pengenalan BOM (UTF-8/16/32), deklarasi
 *   encoding XML (&lt;?xml encoding="..."?&gt;), UTF-8 ketat, dan
 *   cadangan Windows-1252 untuk txt lama dari Windows. Hasil simpan
 *   memakai charset+BOM yang sama, jadi berkas tidak berubah jenis.
 * - Baca isi dokumen kantor sebagai teks polos tanpa aplikasi lain:
 *   docx/docm/dotx, xlsx/xlsm/xltx, pptx/pptm/ppsx/potx,
 *   odt/ods/odp/ott/ots/otp/sxw, fodt/fods/fodp (XML datar), epub,
 *   fb2, abw, rtf, mobi (PalmDOC), dan dokumen biner lama
 *   doc/xls/ppt (ekstrak rentetan teks dasar dari wadah OLE).
 *   Ini kemampuan BACA; suntingan disimpan sebagai salinan .txt,
 *   bukan menimpa format kantornya (dijelaskan di layar PLA Teks).
 */
public final class MesinTeksDokumen {
    private MesinTeksDokumen() {}

    public static final class HasilTeks {
        public String teks = "";
        public String charset = "UTF-8";
        public boolean bom = false;
    }

    // ===== Dekode / enkode teks =====

    public static HasilTeks dekodeTeks(byte[] data) {
        HasilTeks h = new HasilTeks();
        if (data == null || data.length == 0) return h;
        // BOM menentukan charset dengan pasti.
        if (data.length >= 3 && (data[0] & 0xFF) == 0xEF
                && (data[1] & 0xFF) == 0xBB && (data[2] & 0xFF) == 0xBF) {
            h.charset = "UTF-8"; h.bom = true;
            h.teks = new String(data, 3, data.length - 3, StandardCharsets.UTF_8);
            return h;
        }
        if (data.length >= 4 && (data[0] & 0xFF) == 0xFF
                && (data[1] & 0xFF) == 0xFE && data[2] == 0 && data[3] == 0) {
            h.charset = "UTF-32LE"; h.bom = true;
            h.teks = new String(data, 4, data.length - 4, charsetAman("UTF-32LE"));
            return h;
        }
        if (data.length >= 4 && data[0] == 0 && data[1] == 0
                && (data[2] & 0xFF) == 0xFE && (data[3] & 0xFF) == 0xFF) {
            h.charset = "UTF-32BE"; h.bom = true;
            h.teks = new String(data, 4, data.length - 4, charsetAman("UTF-32BE"));
            return h;
        }
        if (data.length >= 2 && (data[0] & 0xFF) == 0xFF
                && (data[1] & 0xFF) == 0xFE) {
            h.charset = "UTF-16LE"; h.bom = true;
            h.teks = new String(data, 2, data.length - 2, StandardCharsets.UTF_16LE);
            return h;
        }
        if (data.length >= 2 && (data[0] & 0xFF) == 0xFE
                && (data[1] & 0xFF) == 0xFF) {
            h.charset = "UTF-16BE"; h.bom = true;
            h.teks = new String(data, 2, data.length - 2, StandardCharsets.UTF_16BE);
            return h;
        }
        // XML tanpa BOM: deklarasi encoding di kepala berkas.
        String deklarasi = encodingDeklarasiXml(data);
        if (deklarasi != null) {
            Charset cs = charsetAman(deklarasi);
            if (cs != null) {
                h.charset = cs.name();
                h.teks = new String(data, cs);
                return h;
            }
        }
        // UTF-16 tanpa BOM: pola nol berselang yang kuat.
        String pola = polaUtf16(data);
        if (pola != null) {
            h.charset = pola;
            h.teks = new String(data, charsetAman(pola));
            return h;
        }
        // UTF-8 ketat; gagal berarti teks lama satu-byte.
        try {
            h.teks = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(data)).toString();
            h.charset = "UTF-8";
        } catch (Exception e) {
            h.charset = "windows-1252";
            h.teks = new String(data, charsetAman("windows-1252"));
        }
        return h;
    }

    public static byte[] enkodeTeks(String teks, String charset, boolean bom) {
        Charset cs = charsetAman(charset == null ? "UTF-8" : charset);
        if (cs == null) cs = StandardCharsets.UTF_8;
        byte[] isi = (teks == null ? "" : teks).getBytes(cs);
        if (!bom) return isi;
        byte[] tanda;
        String nama = cs.name().toUpperCase(Locale.US);
        if (nama.equals("UTF-8")) tanda = new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        else if (nama.equals("UTF-16LE")) tanda = new byte[]{(byte) 0xFF, (byte) 0xFE};
        else if (nama.equals("UTF-16BE")) tanda = new byte[]{(byte) 0xFE, (byte) 0xFF};
        else if (nama.equals("UTF-32LE")) tanda = new byte[]{(byte) 0xFF, (byte) 0xFE, 0, 0};
        else if (nama.equals("UTF-32BE")) tanda = new byte[]{0, 0, (byte) 0xFE, (byte) 0xFF};
        else return isi;
        byte[] hasil = new byte[tanda.length + isi.length];
        System.arraycopy(tanda, 0, hasil, 0, tanda.length);
        System.arraycopy(isi, 0, hasil, tanda.length, isi.length);
        return hasil;
    }

    static Charset charsetAman(String nama) {
        try { return Charset.forName(nama); } catch (Exception e) { return null; }
    }

    private static String encodingDeklarasiXml(byte[] data) {
        int n = Math.min(data.length, 256);
        String kepala = new String(data, 0, n, StandardCharsets.US_ASCII);
        String rendah = kepala.toLowerCase(Locale.US);
        if (!rendah.contains("<?xml")) return null;
        int i = rendah.indexOf("encoding");
        if (i < 0) return null;
        int sama = kepala.indexOf('=', i);
        if (sama < 0) return null;
        int p = sama + 1;
        while (p < kepala.length() && Character.isWhitespace(kepala.charAt(p))) p++;
        if (p >= kepala.length()) return null;
        char kutip = kepala.charAt(p);
        if (kutip != '"' && kutip != '\'') return null;
        int akhir = kepala.indexOf(kutip, p + 1);
        if (akhir < 0) return null;
        return kepala.substring(p + 1, akhir).trim();
    }

    private static String polaUtf16(byte[] data) {
        int n = Math.min(data.length, 512);
        if (n < 8) return null;
        int nolGenap = 0, nolGanjil = 0, pasangan = 0;
        for (int i = 0; i + 1 < n; i += 2) {
            pasangan++;
            if (data[i] == 0 && data[i + 1] != 0) nolGenap++;
            if (data[i + 1] == 0 && data[i] != 0) nolGanjil++;
        }
        if (pasangan == 0) return null;
        if (nolGanjil > pasangan * 0.6) return "UTF-16LE";
        if (nolGenap > pasangan * 0.6) return "UTF-16BE";
        return null;
    }

    // ===== Baca dokumen sebagai teks =====

    /** true bila ekstensi dokumen yang bisa dibaca sendiri. */
    public static boolean dokumenBisaBaca(String ext) {
        return ext != null && DOKUMEN_BACA.contains(ext.toLowerCase(Locale.US));
    }

    private static final java.util.Set<String> DOKUMEN_BACA =
            new java.util.HashSet<>(java.util.Arrays.asList(
                    "doc", "docx", "docm", "dotx", "dotm",
                    "xls", "xlsx", "xlsm", "xltx", "xltm",
                    "ppt", "pptx", "pptm", "ppsx", "ppsm", "potx", "potm",
                    "odt", "ods", "odp", "ott", "ots", "otp", "sxw",
                    "fodt", "fods", "fodp", "epub", "fb2", "abw",
                    "rtf", "mobi", "prc", "azw", "azw3", "chm", "djvu", "djv",
                    "pages", "xlsb"));

    /**
     * Isi dokumen sebagai teks polos. Melempar Exception dengan pesan
     * Bahasa Indonesia bila formatnya tidak terbaca.
     */
    public static String ekstrakTeksDokumen(byte[] data, String ext)
            throws Exception {
        if (data == null || data.length == 0)
            throw new Exception("dokumen kosong");
        String e = ext == null ? "" : ext.toLowerCase(Locale.US);
        switch (e) {
            case "rtf":
                return teksRtf(new String(data, charsetAman("windows-1252")));
            case "fb2": case "abw": case "fodt": case "fods": case "fodp":
                return teksDariXml(dekodeTeks(data).teks);
            case "doc": case "xls": case "ppt":
                return teksDokumenBinerLama(data);
            case "mobi": case "prc": case "azw": case "azw3":
                return MesinMobiHuff.baca(data);
            case "chm":
                return MesinDokumenChm.baca(data);
            case "djvu": case "djv":
                return MesinDokumenDjvu.baca(data);
            case "pages":
                return MesinDokumenPages.baca(data);
            case "xlsb":
                return MesinDokumenXlsb.baca(data);
            case "docx": case "docm": case "dotx": case "dotm":
            case "xlsx": case "xlsm": case "xltx": case "xltm":
            case "pptx": case "pptm": case "ppsx": case "ppsm":
            case "potx": case "potm":
            case "odt": case "ods": case "odp":
            case "ott": case "ots": case "otp": case "sxw":
            case "epub":
                return MesinDokumenKantor.baca(data, e);
            default:
                if (data.length >= 4 && data[0] == 'P' && data[1] == 'K')
                    return MesinTeksDokumenZip.teksPaketZip(data, e);
                // Cadangan: mungkin teks polos salah ekstensi.
                HasilTeks h = dekodeTeks(data);
                if (tampakTeks(h.teks)) return h.teks;
                throw new Exception("format dokumen " + e
                        + " tidak terbaca mesin sendiri");
        }
    }

    private static boolean tampakTeks(String s) {
        if (s.isEmpty()) return false;
        int baik = 0, n = Math.min(s.length(), 2000);
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            if (c == '\n' || c == '\r' || c == '\t' || c >= 0x20) baik++;
        }
        return baik > n * 0.95;
    }


    // Delegasi ke berkas pecahan; perilaku sama persis seperti semula.

    public static String teksDariXml(String xml) {
        return MesinTeksDokumenXml.teksDariXml(xml);
    }

    static String entitasXml(String s) {
        return MesinTeksDokumenXml.entitasXml(s);
    }

    static String teksRtf(String rtf) {
        return MesinTeksDokumenXml.teksRtf(rtf);
    }

    static String teksDokumenBinerLama(byte[] data) throws Exception {
        return MesinTeksDokumenXml.teksDokumenBinerLama(data);
    }

    static String teksMobi(byte[] data) throws Exception {
        return MesinTeksDokumenXml.teksMobi(data);
    }
}
