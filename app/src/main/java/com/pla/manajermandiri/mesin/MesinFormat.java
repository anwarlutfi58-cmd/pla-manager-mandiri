package com.pla.manajermandiri.mesin;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Peta format tulisan sendiri. Dua lapis yang TIDAK dicampur:
 *
 * 1. Pengenalan kategori/menu PERSIS pla-Manager lama (MediaBrowser,
 *    MediaScannerHelper, FileMenuHelper, TextEditorActivity lama):
 *    kategori Gambar/Audio/Video dari koleksi MediaStore, halaman
 *    Dokumen 12 ekstensi, hitungan Dokumen Beranda 14 ekstensi,
 *    menu Edit Gambar 5, Edit Video 5, Edit Kode/Teks 18, teks 22.
 *    Lapis ini tidak diubah supaya angka dan isi kategori sama lama.
 *
 * 2. Kemampuan buka/edit/simpan yang lebih luas dari lapis 1, sejauh
 *    Android bawaan + mesin sendiri (MesinGambarFormat,
 *    MesinVideoWadah, MesinTeksDokumen): gif/heic/avif/tiff/ppm bisa
 *    diedit gambar, 3gp/flv/ts/m4v/m2ts bisa diedit video, puluhan
 *    jenis teks/kode tambahan bisa dibuka PLA Teks, dan dokumen
 *    kantor (docx/xlsx/pptx/odt/ods/odp/epub/rtf/doc/xls/ppt) bisa
 *    dibaca isinya sebagai teks tanpa aplikasi lain.
 */
public final class MesinFormat {
    private MesinFormat() {}

    private static Set<String> himpunan(String... isi) {
        return new HashSet<>(Arrays.asList(isi));
    }

    // ===== Lapis 1: persis lama =====

    /** MediaBrowser.imageExts lama (pindai ulang + acuan kategori). */
    public static final Set<String> KATEGORI_GAMBAR = himpunan(
            "jpg", "jpeg", "png", "webp", "gif", "bmp");
    /** MediaBrowser.audioExts lama. */
    public static final Set<String> KATEGORI_AUDIO = himpunan(
            "mp3", "wav", "aac", "m4a", "ogg", "flac", "opus", "amr", "mid");
    /** MediaBrowser.videoExts lama. */
    public static final Set<String> KATEGORI_VIDEO = himpunan(
            "mp4", "mkv", "avi", "mov", "webm", "3gp", "flv", "ts");
    /** MediaBrowser.docExts lama: isi halaman Dokumen. */
    public static final Set<String> DOKUMEN_HALAMAN = himpunan(
            "pdf", "doc", "docx", "txt", "xls", "xlsx", "ppt", "pptx",
            "csv", "epub", "rtf", "odt");
    /** MediaScannerHelper.DOC_EXTS lama: hitungan Dokumen Beranda. */
    public static final Set<String> DOKUMEN_HITUNG = himpunan(
            "pdf", "doc", "docx", "txt", "xls", "xlsx", "ppt", "pptx",
            "csv", "epub", "rtf", "odt", "ods", "odp");
    /** FileMenuHelper lama. */
    public static final Set<String> MENU_GAMBAR_LAMA = himpunan(
            "jpg", "jpeg", "png", "webp", "bmp");
    public static final Set<String> MENU_VIDEO_LAMA = himpunan(
            "mp4", "mkv", "avi", "mov", "webm");
    public static final Set<String> MENU_AUDIO_LAMA = himpunan(
            "mp3", "wav", "aac", "m4a", "ogg", "flac", "opus");
    public static final Set<String> KODE_LAMA = himpunan(
            "kt", "java", "py", "js", "html", "css", "json", "md", "xml",
            "gradle", "kts", "txt", "properties", "yml", "yaml", "cpp",
            "c", "h");
    /** TextEditorActivity.TEXT_EXTS lama: 22 jenis. */
    public static final Set<String> TEKS_LAMA = himpunan(
            "txt", "text", "log", "md", "markdown", "csv", "tsv", "json",
            "xml", "html", "htm", "css", "ini", "cfg", "conf", "properties",
            "yml", "yaml", "srt", "vtt", "nfo", "readme");

    // ===== Lapis 2: kemampuan buka/edit/simpan =====

    /**
     * Gambar yang bisa dibuka editor foto: BitmapFactory Android
     * (jpg/png/webp/gif/bmp/heic/heif/avif sesuai versi HP) ditambah
     * dekoder sendiri MesinGambarFormat (bmp/gif/tiff/ppm/pgm/pbm).
     */
    public static final Set<String> GAMBAR_BISA_EDIT = himpunan(
            "jpg", "jpeg", "jpe", "jfif", "png", "webp", "gif", "bmp",
            "dib", "heic", "heif", "avif", "tif", "tiff",
            "ppm", "pgm", "pbm", "pnm", "ico", "cur", "tga", "pcx",
            "xbm", "xpm", "dds", "svg");

    /**
     * Video yang bisa dibuka editor video: MediaMetadataRetriever/
     * MediaExtractor Android (mp4/mov/3gp/webm/mkv sebagian) ditambah
     * demuxer sendiri MesinVideoWadah (avi/flv/ts/m2ts/mkv/mp4/mov)
     * yang menyerahkan sampel H.264/H.265/VP8/VP9/MPEG-4 ke
     * MediaCodec bawaan HP.
     */
    public static final Set<String> VIDEO_BISA_EDIT = himpunan(
            "mp4", "m4v", "mkv", "avi", "mov", "webm", "3gp", "3gpp",
            "3g2", "flv", "ts", "m2ts", "mts", "mpg", "mpeg", "vob",
            "wmv", "asf", "rm", "rmvb");

    /**
     * Teks/kode yang bisa dibuka-disunting PLA Teks: 22 lama + 18 kode
     * lama + jenis teks umum lain yang memang isinya teks polos.
     * Ini BUKAN kategori Dokumen (kategori tetap persis lama);
     * xml/json/kode memang sengaja tidak masuk kategori Dokumen lama.
     */
    public static final Set<String> TEKS_BISA_EDIT = gabung(TEKS_LAMA,
            KODE_LAMA, himpunan(
            "sh", "bash", "zsh", "fish", "bat", "cmd", "ps1", "psm1",
            "ts", "tsx", "jsx", "mjs", "cjs", "vue", "svelte", "php",
            "rb", "pl", "pm", "lua", "swift", "dart", "go", "rs", "sql",
            "toml", "env", "gitignore", "dockerignore", "editorconfig",
            "svg", "xhtml", "plist", "reg", "ass", "ssa", "lrc", "cue",
            "m3u", "m3u8", "pls", "url", "desktop", "service", "timer",
            "socket", "mount", "diff", "patch", "tex", "bib", "org",
            "rst", "adoc", "r", "jl", "ex", "exs", "erl", "clj", "hs",
            "ml", "fs", "vb", "cs", "xaml", "axml", "strings", "proto",
            "graphql", "gql", "sol", "zig", "nim", "cr", "d", "pas",
            "asm", "s", "cmake", "mk", "ninja", "bzl", "bazel", "spec",
            "list", "repo", "hpp", "hh", "cxx", "cc", "m", "mm",
            "groovy", "scala", "sc", "ktm", "aidl", "pro", "pri",
            "qml", "glsl", "vert", "frag", "hlsl", "wgsl", "cu", "cuh",
            "lock", "sum", "mod", "work", "toml", "cfg", "cnf", "inf",
            "url", "webloc", "gpx", "kml", "tcx", "ics", "vcf", "eml",
            "mbox", "asc", "pem", "crt", "key", "pub", "sig"));

    /** Nama berkas tanpa ekstensi yang isinya teks polos. */
    public static final Set<String> NAMA_TEKS_TANPA_EKSTENSI = himpunan(
            "readme", "license", "licence", "copying", "authors",
            "changelog", "news", "todo", "makefile", "dockerfile",
            "cmakelists", "rakefile", "gemfile", "podfile", "vagrantfile",
            "jenkinsfile", "brewfile", "procfile", "guardfile");

    /**
     * Dokumen yang isinya bisa dibaca sendiri sebagai teks
     * (MesinTeksDokumen): paket ZIP+XML kantor, epub, rtf, dan
     * dokumen biner lama doc/xls/ppt (ekstrak teks dasar).
     * Menyimpan kembali ke format kantor aslinya tidak dilakukan;
     * suntingan disimpan sebagai salinan .txt (dijelaskan di layar).
     */
    public static final Set<String> DOKUMEN_BISA_BACA = himpunan(
            "doc", "docx", "docm", "dotx", "dotm",
            "xls", "xlsx", "xlsm", "xltx", "xltm",
            "ppt", "pptx", "pptm", "ppsx", "ppsm", "potx", "potm",
            "odt", "ods", "odp", "ott", "ots", "otp", "sxw",
            "fodt", "fods", "fodp", "epub", "fb2", "abw",
            "rtf", "mobi", "prc", "azw", "azw3", "chm", "djvu", "djv",
            "pages",
            "xlsb");

    private static Set<String> gabung(Set<String>... daftar) {
        Set<String> hasil = new HashSet<>();
        for (Set<String> s : daftar) hasil.addAll(s);
        return hasil;
    }

    public static String ekstensi(String nama) {
        return MesinDaftar.ekstensiNama(nama);
    }

    public static boolean teksBisaEdit(String nama) {
        if (nama == null) return false;
        String dasar = nama.toLowerCase(Locale.US);
        int garis = Math.max(dasar.lastIndexOf('/'), dasar.lastIndexOf('\\'));
        if (garis >= 0) dasar = dasar.substring(garis + 1);
        if (NAMA_TEKS_TANPA_EKSTENSI.contains(dasar)) return true;
        return TEKS_BISA_EDIT.contains(ekstensi(dasar));
    }

    // ===== MIME untuk Bagikan / Buka dengan =====

    private static final Map<String, String> MIME = new HashMap<>();
    static {
        String[][] isi = {
            {"jpg", "image/jpeg"}, {"jpeg", "image/jpeg"},
            {"jpe", "image/jpeg"}, {"jfif", "image/jpeg"},
            {"png", "image/png"}, {"webp", "image/webp"},
            {"gif", "image/gif"}, {"bmp", "image/bmp"},
            {"dib", "image/bmp"}, {"heic", "image/heic"},
            {"heif", "image/heif"}, {"avif", "image/avif"},
            {"tif", "image/tiff"}, {"tiff", "image/tiff"},
            {"ppm", "image/x-portable-pixmap"},
            {"pgm", "image/x-portable-graymap"},
            {"pbm", "image/x-portable-bitmap"},
            {"svg", "image/svg+xml"}, {"ico", "image/x-icon"},
            {"mp4", "video/mp4"}, {"m4v", "video/x-m4v"},
            {"mkv", "video/x-matroska"}, {"avi", "video/x-msvideo"},
            {"mov", "video/quicktime"}, {"webm", "video/webm"},
            {"3gp", "video/3gpp"}, {"3gpp", "video/3gpp"},
            {"3g2", "video/3gpp2"}, {"flv", "video/x-flv"},
            {"ts", "video/mp2t"}, {"m2ts", "video/mp2t"},
            {"mts", "video/mp2t"}, {"mpg", "video/mpeg"},
            {"mpeg", "video/mpeg"}, {"wmv", "video/x-ms-wmv"},
            {"pdf", "application/pdf"}, {"txt", "text/plain"},
            {"text", "text/plain"}, {"log", "text/plain"},
            {"md", "text/markdown"}, {"markdown", "text/markdown"},
            {"csv", "text/csv"}, {"tsv", "text/tab-separated-values"},
            {"json", "application/json"}, {"xml", "text/xml"},
            {"html", "text/html"}, {"htm", "text/html"},
            {"css", "text/css"}, {"js", "text/javascript"},
            {"mjs", "text/javascript"}, {"ts", "video/mp2t"},
            {"kt", "text/x-kotlin"}, {"java", "text/x-java-source"},
            {"py", "text/x-python"}, {"sh", "application/x-sh"},
            {"yml", "application/x-yaml"}, {"yaml", "application/x-yaml"},
            {"toml", "application/toml"}, {"ini", "text/plain"},
            {"srt", "application/x-subrip"}, {"vtt", "text/vtt"},
            {"doc", "application/msword"},
            {"docx", "application/vnd.openxmlformats-officedocument"
                    + ".wordprocessingml.document"},
            {"xls", "application/vnd.ms-excel"},
            {"xlsx", "application/vnd.openxmlformats-officedocument"
                    + ".spreadsheetml.sheet"},
            {"ppt", "application/vnd.ms-powerpoint"},
            {"pptx", "application/vnd.openxmlformats-officedocument"
                    + ".presentationml.presentation"},
            {"odt", "application/vnd.oasis.opendocument.text"},
            {"ods", "application/vnd.oasis.opendocument.spreadsheet"},
            {"odp", "application/vnd.oasis.opendocument.presentation"},
            {"epub", "application/epub+zip"},
            {"rtf", "application/rtf"},
            {"zip", "application/zip"},
            {"rar", "application/x-rar-compressed"},
            {"7z", "application/x-7z-compressed"},
            {"tar", "application/x-tar"}, {"gz", "application/gzip"},
            {"apk", "application/vnd.android.package-archive"},
            {"mp3", "audio/mpeg"}, {"wav", "audio/x-wav"},
            {"aac", "audio/aac"}, {"m4a", "audio/mp4"},
            {"ogg", "audio/ogg"}, {"flac", "audio/flac"},
            {"opus", "audio/opus"}, {"amr", "audio/amr"},
            {"mid", "audio/midi"}, {"midi", "audio/midi"},
            {"ico", "image/x-icon"}, {"cur", "image/x-icon"},
            {"tga", "image/x-tga"}, {"pcx", "image/x-pcx"},
            {"xbm", "image/x-xbitmap"}, {"xpm", "image/x-xpixmap"},
            {"dds", "image/vnd.ms-dds"},
            {"vob", "video/dvd"}, {"asf", "video/x-ms-asf"},
            {"docm", "application/vnd.ms-word.document.macroEnabled.12"},
            {"xlsm", "application/vnd.ms-excel.sheet.macroEnabled.12"},
            {"pptm", "application/vnd.ms-powerpoint.presentation.macroEnabled.12"},
            {"ppsx", "application/vnd.openxmlformats-officedocument.presentationml.slideshow"},
            {"ott", "application/vnd.oasis.opendocument.text-template"},
            {"ots", "application/vnd.oasis.opendocument.spreadsheet-template"},
            {"otp", "application/vnd.oasis.opendocument.presentation-template"},
            {"fb2", "application/x-fictionbook+xml"},
            {"mobi", "application/x-mobipocket-ebook"},
            {"prc", "application/x-mobipocket-ebook"},
            {"azw", "application/vnd.amazon.ebook"},
            {"azw3", "application/vnd.amazon.ebook"},
            {"chm", "application/vnd.ms-htmlhelp"},
            {"djvu", "image/vnd.djvu"}, {"djv", "image/vnd.djvu"},
            {"pages", "application/vnd.apple.pages"},
            {"xlsb", "application/vnd.ms-excel.sheet.binary.macroEnabled.12"},
        };
        for (String[] p : isi) MIME.put(p[0], p[1]);
    }

    /** MIME dari ekstensi; null bila tidak dikenal (pemanggil cadangan). */
    public static String mimeDariEkstensi(String ext) {
        if (ext == null) return null;
        return MIME.get(ext.toLowerCase(Locale.US));
    }

    // ===== Kenali dari isi (magic bytes) =====

    /**
     * Ekstensi menurut kepala berkas, "" bila tidak dikenal. Dipakai
     * bila nama berkas tidak punya ekstensi/salah ekstensi (mis.
     * unduhan WhatsApp), supaya tetap bisa dibuka editor yang benar.
     * Paket ZIP kantor tidak dibedakan di sini (docx/xlsx/pptx/odt/
     * epub semua "zip"); pembedanya nama ekstensi/MesinTeksDokumen.
     */
    public static String kenaliDariKepala(byte[] k) {
        if (k == null || k.length < 4) return "";
        if (cocok(k, 0, 0xFF, 0xD8, 0xFF)) return "jpg";
        if (cocok(k, 0, 0x89, 'P', 'N', 'G')) return "png";
        if (teks(k, 0, "GIF8")) return "gif";
        if (teks(k, 0, "RIFF") && teks(k, 8, "WEBP")) return "webp";
        if (teks(k, 0, "RIFF") && teks(k, 8, "AVI ")) return "avi";
        if (teks(k, 0, "RIFF") && teks(k, 8, "WAVE")) return "wav";
        if (k[0] == 'B' && k[1] == 'M') return "bmp";
        if (cocok(k, 0, 'I', 'I', 42, 0) || cocok(k, 0, 'M', 'M', 0, 42)
                || cocok(k, 0, 'I', 'I', 43, 0)
                || cocok(k, 0, 'M', 'M', 0, 43))
            return "tiff"; // termasuk BigTIFF
        if (new String(k, 0, Math.min(k.length, 512),
                java.nio.charset.StandardCharsets.UTF_8).contains("<svg"))
            return "svg";
        if (k.length >= 12 && teks(k, 4, "ftyp")) {
            String merek = new String(k, 8, 4, java.nio.charset.StandardCharsets.US_ASCII);
            if (merek.startsWith("heic") || merek.startsWith("heix")
                    || merek.startsWith("heim") || merek.startsWith("heis"))
                return "heic";
            if (merek.startsWith("mif1") || merek.startsWith("mif2")
                    || merek.startsWith("hevc") || merek.startsWith("hevx"))
                return "heif";
            if (merek.startsWith("avif") || merek.startsWith("avis"))
                return "avif";
            if (merek.startsWith("3gp")) return "3gp";
            if (merek.startsWith("3g2")) return "3g2";
            if (merek.startsWith("qt")) return "mov";
            if (merek.startsWith("M4V") || merek.startsWith("m4v"))
                return "m4v";
            return "mp4";
        }
        if (cocok(k, 0, 0x1A, 0x45, 0xDF, 0xA3)) return "mkv"; // EBML
        if (teks(k, 0, "FLV")) return "flv";
        if (k.length >= 376 && (k[0] & 0xFF) == 0x47
                && (k[188] & 0xFF) == 0x47) return "ts";
        if (k.length >= 384 && (k[4] & 0xFF) == 0x47
                && (k[196] & 0xFF) == 0x47) return "m2ts";
        if (teks(k, 0, "%PDF")) return "pdf";
        if (teks(k, 0, "ITSF")) return "chm";
        if (teks(k, 0, "AT&T") && teks(k, 4, "FORM")) return "djvu";
        if (cocok(k, 0, 'P', 'K', 3, 4)) return "zip";
        if (cocok(k, 0, 0xD0, 0xCF, 0x11, 0xE0)) return "ole"; // doc/xls/ppt
        if (teks(k, 0, "{\\rtf")) return "rtf";
        if (k[0] == 'P' && k[1] >= '1' && k[1] <= '6') return "pnm";
        if (teks(k, 0, "ID3") || cocok(k, 0, 0xFF, 0xFB)) return "mp3";
        if (teks(k, 0, "fLaC")) return "flac";
        if (teks(k, 0, "OggS")) return "ogg";
        if (cocok(k, 0, 0, 0, 1, 0)) return "ico";
        if (cocok(k, 0, 0, 0, 2, 0)) return "cur";
        if (teks(k, 0, "DDS ")) return "dds";
        if (k[0] == 0x0A && k.length > 2 && k[2] >= 1 && k[2] <= 5)
            return "pcx";
        if (cocok(k, 0, 0, 0, 1, 0xBA)) return "mpg"; // MPEG-PS pack
        if (cocok(k, 0, 0x30, 0x26, 0xB2, 0x75)) return "asf"; // ASF/WMV
        if (teks(k, 0, ".RMF")) return "rm"; // RealMedia
        return "";
    }

    private static boolean cocok(byte[] k, int dari, int... pola) {
        if (k.length < dari + pola.length) return false;
        for (int i = 0; i < pola.length; i++)
            if ((k[dari + i] & 0xFF) != pola[i]) return false;
        return true;
    }

    private static boolean teks(byte[] k, int dari, String pola) {
        if (k.length < dari + pola.length()) return false;
        for (int i = 0; i < pola.length(); i++)
            if (k[dari + i] != (byte) pola.charAt(i)) return false;
        return true;
    }
}
