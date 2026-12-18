package com.pla.manajermandiri.mesin;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Peta format AUDIO tulisan sendiri, melengkapi (melebihi) daftar
 * pla-Manager lama. Acuan lama, persis:
 * - MediaBrowser.audioExts (kategori Audio): mp3 wav aac m4a ogg
 *   flac opus amr mid (9).
 * - FileMenuHelper.audioExts (menu Putar/Edit): mp3 wav aac m4a ogg
 *   flac opus (7) — amr/mid masuk kategori tetapi menunya bukan
 *   menu audio, dan AIFF yang bisa diekspor lama tidak dikenali
 *   sama sekali sebagai audio.
 * - Ekspor lama: MP3 WAV AAC M4A FLAC AIFF MP3 VBR Opus (8 label).
 *
 * Di sini tiga lapis dibedakan terus terang, tidak dicampur:
 * 1. BISA_PUTAR: MediaPlayer bawaan Android umumnya memutarnya,
 *    ATAU dekoder sendiri (MesinDekodePcm) sanggup mendekodenya
 *    sehingga pemutar memutar hasil dekode dari cache WAV.
 * 2. BISA_EDIT: editor audio sanggup memuatnya menjadi PCM —
 *    MediaExtractor+MediaCodec bawaan Android, atau dekoder
 *    sendiri. MIDI tidak masuk lapis ini: MIDI adalah partitur,
 *    bukan gelombang; memutarnya bisa (synth bawaan Android),
 *    mengeditnya sebagai PCM tidak jujur dijanjikan.
 * 3. DIKENALI: ekstensi/kepala berkasnya dikenali sebagai audio
 *    (MIME benar untuk Bagikan/Buka dengan), tetapi belum ada
 *    dekoder yang terbukti di aplikasi ini (OptimFROG, LA,
 *    DRM, tracker lain, dsb).
 *    Berkas lapis 3 TIDAK diberi menu Putar/Edit palsu.
 *
 * Catatan ketergantungan perangkat: AC-3/E-AC-3/DTS dan ALAC
 * hanya bisa bila HP punya dekodernya (sebagian HP hanya
 * passthrough ke perangkat luar); kegagalannya dilaporkan jelas
 * oleh pemutar/editor, bukan diam-diam.
 */
public final class MesinFormatAudio {
    private MesinFormatAudio() {}

    private static Set<String> himpunan(String... isi) {
        return new HashSet<>(Arrays.asList(isi));
    }

    /** MediaBrowser.audioExts lama: 9 ekstensi kategori Audio. */
    public static final Set<String> KATEGORI_LAMA = himpunan(
            "mp3", "wav", "aac", "m4a", "ogg", "flac", "opus", "amr", "mid");
    /** FileMenuHelper.audioExts lama: 7 ekstensi menu Putar/Edit. */
    public static final Set<String> MENU_LAMA = himpunan(
            "mp3", "wav", "aac", "m4a", "ogg", "flac", "opus");
    /** Label ekspor lama (AudioFormatConfig.FORMAT_LABELS). */
    public static final String[] EKSPOR_LAMA = {"MP3", "WAV", "AAC", "M4A",
            "FLAC (Lossless)", "AIFF", "MP3 VBR", "Opus"};

    /**
     * Bisa diputar pemutar aplikasi ini. Kelompok:
     * - Bawaan Android: mp3/mp2/mp1/mpa, aac/adts, m4a/m4b/m4r/alac
     *   (ALAC tergantung HP), ogg/oga/opus (Vorbis/Opus), flac,
     *   wav/wave, amr/awb, mid/midi/kar, mka/weba (Matroska/WebM
     *   khusus audio), 3ga (3GP khusus audio), ac3/eac3/ec3/dts
     *   (tergantung dekoder HP).
     * - Dekoder sendiri MesinDekodePcm: aiff/aif/aifc, au/snd,
     *   caf, voc (termasuk ADPCM Creative), w64, rf64, wav
     *   ADPCM/G.711/GSM 6.10/float/multikanal, gsm mentah, mmf
     *   (ADPCM Yamaha), spx (Speex NB/WB/UWB), dsf/dff/dsd,
 *   tracker mod/xm/it/s3m,
     *   pcm/raw mentah, mqa (inti FLAC), evrc mentah,
 *   vqf (TwinVQ).
     */
    public static final Set<String> BISA_PUTAR = himpunan(
            "mp3", "mp2", "mp1", "mpa", "aac", "adts", "m4a", "m4b",
            "m4r", "alac", "ogg", "oga", "opus", "flac", "wav", "wave",
            "amr", "awb", "mid", "midi", "kar", "rmi", "mka", "weba",
            "3ga", "ac3", "eac3", "ec3", "dts", "aiff", "aif", "aifc",
            "au", "snd", "caf", "voc", "w64", "rf64",
            "gsm", "mmf", "spx", "dsf", "dff", "dsd", "mod", "xm", "it",
            "s3m", "pcm", "raw", "mqa", "evrc", "vqf",
            "tta", "wv", "shn", "ape", "mac", "mpc", "mp+", "mpp", "tak");

    /**
     * Bisa dimuat editor audio menjadi PCM: semua BISA_PUTAR kecuali
     * MIDI (partitur) dan kar/rmi. AC-3/E-AC-3/DTS/ALAC tergantung
     * dekoder HP, sama seperti putar.
     */
    public static final Set<String> BISA_EDIT = tanpa(BISA_PUTAR,
            "mid", "midi", "kar", "rmi");

    /** Menu Putar/Edit + antrean pemutar: gabungan putar dan edit. */
    public static final Set<String> BISA_PUTAR_EDIT =
            gabung(BISA_PUTAR, BISA_EDIT);

    /**
     * Dikenali sebagai audio tetapi BELUM bisa diputar/diedit di
     * aplikasi ini. Alasan per kelompok di komentar kelas; daftar
     * ini supaya MIME dan pengenalan kepala berkasnya benar dan
     * kekurangannya tercatat, bukan supaya diklaim bisa.
     */
    public static final Set<String> DIKENALI_SAJA = himpunan(
            // Lossless lain: dekodernya belum ditulis sendiri.
            // OptimFROG/LA formatnya tertutup tanpa spesifikasi.
            "ofr", "ofs", "off", "la", "aifc-ima",
            // Lossy lama/berlisensi: wadahnya diurai dan codec/DRM
            // disebut apa adanya, dekodernya belum ditulis sendiri.
            "wma", "asf", "ra", "ram", "rm", "dvf",
            "msv", "oma", "aa3", "at3", "at9", "son", "qcp",
            "smv", "ivs", "mp3pro",
            // Ber-DRM: memang tidak boleh dibuka aplikasi lain.
            "m4p", "aa", "aax", "aaxc",
            // Tracker lain / chiptune / musik gim.
            "mtm", "669", "far", "ult",
            "sid", "spc", "nsf", "nsfe", "gbs", "hes", "kss", "ay",
            "vgm", "vgz", "psf", "psf2", "minipsf", "usf", "gsf",
            // Mentah lain tanpa kepala yang jelas.
            "sph", "nist", "ircam", "sf", "pvf",
            "fap", "wve", "txw", "prc", "htk");

    /** Semua ekstensi audio yang dikenali aplikasi ini. */
    public static final Set<String> DIKENALI =
            gabung(BISA_PUTAR_EDIT, DIKENALI_SAJA);

    private static Set<String> gabung(Set<String>... daftar) {
        Set<String> hasil = new HashSet<>();
        for (Set<String> s : daftar) hasil.addAll(s);
        return hasil;
    }

    private static Set<String> tanpa(Set<String> asal, String... buang) {
        Set<String> hasil = new HashSet<>(asal);
        hasil.removeAll(Arrays.asList(buang));
        return hasil;
    }

    public static String ekstensi(String nama) {
        return MesinDaftar.ekstensiNama(nama == null ? "" : nama);
    }

    public static boolean bisaPutar(String nama) {
        return BISA_PUTAR.contains(ekstensi(nama));
    }

    public static boolean bisaEdit(String nama) {
        return BISA_EDIT.contains(ekstensi(nama));
    }

    /** Alasan jujur format dikenali ini belum bisa dibuka. */
    public static String pesanBelumBisa(String ext) {
        return MesinDekodeLanjut.pesanBelum(ext == null ? "" : ext);
    }

    /**
     * Bisa putar menurut isi berkas (kepala sekitar 256 KB
     * pertama): wadah campuran dinilai dari codec di dalamnya,
     * bukan ekstensinya saja. Lihat MesinFormatAudioIsi.
     */
    public static boolean bisaPutarIsi(String nama, byte[] kepala) {
        return MesinFormatAudioIsi.bisaPutarIsi(nama, kepala);
    }

    /** Bisa edit menurut isi berkas; MIDI hanya bisa diputar. */
    public static boolean bisaEditIsi(String nama, byte[] kepala) {
        return MesinFormatAudioIsi.bisaEditIsi(nama, kepala);
    }

    public static boolean dikenali(String nama) {
        return DIKENALI.contains(ekstensi(nama));
    }

    // ===== MIME =====

    private static final Map<String, String> MIME = new HashMap<>();
    static {
        String[][] isi = {
            {"mp3", "audio/mpeg"}, {"mp2", "audio/mpeg"},
            {"mp1", "audio/mpeg"}, {"mpa", "audio/mpeg"},
            {"aac", "audio/aac"}, {"adts", "audio/aac"},
            {"m4a", "audio/mp4"}, {"m4b", "audio/mp4"},
            {"m4r", "audio/mp4"}, {"m4p", "audio/mp4"},
            {"alac", "audio/mp4"},
            {"ogg", "audio/ogg"}, {"oga", "audio/ogg"},
            {"opus", "audio/opus"}, {"spx", "audio/ogg"},
            {"flac", "audio/flac"},
            {"wav", "audio/x-wav"}, {"wave", "audio/x-wav"},
            {"rf64", "audio/x-wav"}, {"w64", "audio/x-wav"},
            {"aiff", "audio/aiff"}, {"aif", "audio/aiff"},
            {"aifc", "audio/aiff"},
            {"amr", "audio/amr"}, {"awb", "audio/amr-wb"},
            {"mid", "audio/midi"}, {"midi", "audio/midi"},
            {"kar", "audio/midi"}, {"rmi", "audio/midi"},
            {"mka", "audio/x-matroska"}, {"weba", "audio/webm"},
            {"3ga", "audio/3gpp"},
            {"ac3", "audio/ac3"}, {"eac3", "audio/eac3"},
            {"ec3", "audio/eac3"}, {"dts", "audio/vnd.dts"},
            {"au", "audio/basic"}, {"snd", "audio/basic"},
            {"caf", "audio/x-caf"}, {"voc", "audio/x-voc"},
            {"wma", "audio/x-ms-wma"}, {"asf", "audio/x-ms-asf"}, {"ra", "audio/x-realaudio"},
            {"ram", "audio/x-pn-realaudio"}, {"rm", "audio/x-pn-realaudio"},
            {"ape", "audio/x-ape"}, {"mac", "audio/x-ape"},
            {"wv", "audio/x-wavpack"}, {"tta", "audio/x-tta"},
            {"mpc", "audio/x-musepack"}, {"mp+", "audio/x-musepack"},
            {"mpp", "audio/x-musepack"}, {"shn", "audio/x-shorten"},
            {"tak", "audio/x-tak"}, {"ofr", "audio/x-ofr"},
            {"ofs", "audio/x-ofs"}, {"off", "audio/x-off"},
            {"la", "audio/x-la"}, {"dsf", "audio/x-dsf"},
            {"dff", "audio/x-dff"}, {"gsm", "audio/x-gsm"},
            {"mmf", "application/vnd.smaf"}, {"qcp", "audio/qcelp"},
            {"aa", "audio/audible"}, {"aax", "audio/vnd.audible.aax"},
            {"oma", "audio/x-oma"}, {"aa3", "audio/x-oma"},
            {"mod", "audio/x-mod"}, {"xm", "audio/x-xm"},
            {"it", "audio/x-it"}, {"s3m", "audio/x-s3m"},
            {"sid", "audio/prs.sid"},
            {"spx", "audio/ogg"}, {"dvf", "audio/x-dvf"},
            {"msv", "audio/x-msv"}, {"evrc", "audio/evrc"},
            {"vqf", "audio/x-twinvq"}, {"aa3", "audio/x-oma"},
            {"at3", "audio/ATRAC3"}, {"at9", "audio/ATRAC9"},
            {"dsd", "audio/x-dsf"}, {"mqa", "audio/flac"},
            {"pcm", "audio/x-raw"}, {"raw", "audio/x-raw"},
        };
        for (String[] p : isi) MIME.put(p[0], p[1]);
    }

    /** MIME audio dari ekstensi; null bila bukan audio dikenal. */
    public static String mimeDariEkstensi(String ext) {
        if (ext == null) return null;
        return MIME.get(ext.toLowerCase(Locale.US));
    }

    // ===== Kepala berkas AMR (framing ekspor sendiri) =====

    /** Kepala berkas AMR-NB "#!AMR\n" / AMR-WB "#!AMR-WB\n". */
    public static byte[] kepalaAmr(boolean wb) {
        return (wb ? "#!AMR-WB\n" : "#!AMR\n")
                .getBytes(StandardCharsets.US_ASCII);
    }

    // ===== Kenali dari isi (magic bytes) =====

    /**
     * Ekstensi audio menurut kepala berkas, "" bila tidak dikenal
     * sebagai audio. Dipakai bila nama berkas tanpa/salah ekstensi
     * (unduhan WhatsApp/Telegram), supaya dekoder yang benar dipilih
     * dari isinya, bukan namanya.
     */
    public static String kenaliDariKepala(byte[] k) {
        if (k == null || k.length < 4) return "";
        if (teks(k, 0, "#!AMR-WB\n")) return "awb";
        if (teks(k, 0, "#!AMR\n")) return "amr";
        if (teks(k, 0, "MThd")) return "mid";
        if (teks(k, 0, "fLaC")) return "flac";
        if (teks(k, 0, "FORM") && (teks(k, 8, "AIFF") || teks(k, 8, "AIFC")))
            return "aiff";
        if (teks(k, 0, ".snd") || cocok(k, 0, 0x64, 0x6E, 0x73, 0x2E))
            return "au";
        if (teks(k, 0, "caff")) return "caf";
        if (teks(k, 0, "Creative Voice File")) return "voc";
        if (teks(k, 0, "RIFF") && teks(k, 8, "WAVE")) {
            // WavPack 1-3 menyamar sebagai WAV: kepala wvpk
            // di awal chunk data (byte 44 pada kepala baku).
            // Jangan dibaca sebagai PCM (bunyi derau).
            if (teks(k, 36, "data") && teks(k, 44, "wvpk"))
                return "wv";
            return "wav";
        }
        if (teks(k, 0, "RF64") && teks(k, 8, "WAVE")) return "rf64";
        if (teks(k, 0, "RIFX") && teks(k, 8, "WAVE")) return "wav";
        // Wave64: GUID riff {72 69 66 66 2E 91 CF 11 ...}.
        if (cocok(k, 0, 0x72, 0x69, 0x66, 0x66, 0x2E, 0x91, 0xCF, 0x11))
            return "w64";
        if (teks(k, 0, "OggS")) {
            // Isi halaman pertama menentukan codec-nya.
            if (mengandung(k, "OpusHead")) return "opus";
            if (mengandung(k, "vorbis")) return "ogg";
            if (mengandung(k, "Speex")) return "spx";
            if (mengandung(k, "fLaC")) return "flac";
            return "ogg";
        }
        if (teks(k, 0, "ID3")) return "mp3";
        // Bingkai MPEG audio / ADTS: sync 11 bit.
        if ((k[0] & 0xFF) == 0xFF && (k[1] & 0xE0) == 0xE0) {
            int layer = (k[1] >> 1) & 3;
            if (layer == 0) return "aac";       // ADTS: layer selalu 00
            if (layer == 1) return "mp3";       // Layer III
            if (layer == 2) return "mp2";       // Layer II
            return "mp1";                       // Layer I
        }
        // AC-3 / E-AC-3: sync 0x0B77.
        if ((k[0] & 0xFF) == 0x0B && (k[1] & 0xFF) == 0x77) return "ac3";
        // DTS: sync 0x7FFE8001 (atau terbalik byte).
        if (cocok(k, 0, 0x7F, 0xFE, 0x80, 0x01)
                || cocok(k, 0, 0xFE, 0x7F, 0x01, 0x80)) return "dts";
        if (teks(k, 0, "MAC ") || teks(k, 0, "MACF")) return "ape";
        if (teks(k, 0, "wvpk")) return "wv";
        if (teks(k, 0, "TTA1")) return "tta";
        if (teks(k, 0, "MP+") || teks(k, 0, "MPCK")) return "mpc";
        if (teks(k, 0, "ajkg")) return "shn";
        if (teks(k, 0, "tBaK")) return "tak";
        if (teks(k, 0, "OFRX")) return "off";
        if (teks(k, 0, "OFR ") || teks(k, 0, "*RIFF")) return "ofr";
        if (teks(k, 0, "LA0")) return "la";
        if (teks(k, 0, "DSD ")) return "dsf";
        if (teks(k, 0, "FRM8")) return "dff";
        if (teks(k, 0, ".ra")) return "ra";
        // ASF/WMA: GUID kepala ASF.
        if (cocok(k, 0, 0x30, 0x26, 0xB2, 0x75, 0x8E, 0x66, 0xCF, 0x11))
            return "wma";
        if (teks(k, 0, "MMMD")) return "mmf";
        if (teks(k, 0, "Extended Module:")) return "xm";
        if (teks(k, 0, "IMPM")) return "it";
        if (teks(k, 44, "SCRM")) return "s3m";
        // MOD: tanda kanal di offset 1080.
        if (k.length >= 1084) {
            String tanda = new String(k, 1080, 4,
                    StandardCharsets.US_ASCII);
            if (tanda.equals("M.K.") || tanda.equals("M!K!")
                    || tanda.equals("FLT4") || tanda.equals("FLT8")
                    || tanda.endsWith("CHN") || tanda.endsWith("CH")
                    || tanda.endsWith("CN"))
                return "mod";
        }
        if (teks(k, 0, "RIFF") && teks(k, 8, "QLCM")) return "qcp";
        if (teks(k, 0, "TWIN")) return "vqf";
        if (teks(k, 0, ".RMF") || teks(k, 0, ".ra")) return "ra";
        if (teks(k, 0, "MS_VOICE")) return "dvf";
        if (mengandung(k, "EA3") && mengandung(k, "ea3")) return "oma";
        // MP4/M4A: merek ftyp audio.
        if (k.length >= 12 && teks(k, 4, "ftyp")) {
            String merek = new String(k, 8, 4, StandardCharsets.US_ASCII);
            if (merek.startsWith("M4A") || merek.startsWith("M4B")
                    || merek.startsWith("M4R") || merek.startsWith("m4a"))
                return "m4a";
            if (merek.startsWith("3gp") || merek.startsWith("3g2"))
                return ""; // wadah 3GP bisa video; bukan dipastikan audio
            return "";
        }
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

    private static boolean mengandung(byte[] k, String pola) {
        int batas = Math.min(k.length, 512);
        luar:
        for (int i = 0; i + pola.length() <= batas; i++) {
            for (int j = 0; j < pola.length(); j++)
                if (k[i + j] != (byte) pola.charAt(j)) continue luar;
            return true;
        }
        return false;
    }
}
