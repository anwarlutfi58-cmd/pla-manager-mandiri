package com.pla.manajermandiri.mesin;

/**
 * Suara selesai operasi, berbeda-beda per aktivitas supaya telinga
 * langsung tahu pekerjaan apa yang baru selesai tanpa melihat layar.
 * Tiap jenis melodinya sendiri: arah nada, ritme, jumlah nada dan
 * tinggi-rendahnya berbeda nyata, tetapi bunyinya tetap satu keluarga
 * dengan nada lama — harmonik oktaf + nada ketiga, serangan 10 ms,
 * peluruhan eksponensial, ujung 60 ms diheningkan, puncak dinormalkan
 * 0,72, 44100 Hz mono 16-bit. Disintesis sendiri, tanpa berkas suara.
 *
 * Jenis UMUM adalah nada lama persis pla-Manager lama
 * (CompletionSound): arpeggio C mayor naik empat nada C5 523,25 Hz,
 * E5 659,25 Hz, G5 783,99 Hz, C6 1046,50 Hz berjarak 130 ms, akord
 * penutup lembut C4+G4+E5 mulai bersama nada terakhir, total
 * 1,05 detik. Jenis yang tidak dikenal jatuh ke UMUM.
 */
public final class MesinSuara {
    private MesinSuara() {}
    public static final int SAMPLE_RATE = 44100;
    /** Total nada UMUM (lama), milidetik. */
    public static final int TOTAL_MS = 1050;

    // Nama jenis nada selesai per aktivitas.
    public static final String UMUM = "umum";
    public static final String SALIN = "salin";
    public static final String PINDAH = "pindah";
    public static final String GANTI_NAMA = "ganti_nama";
    public static final String HAPUS = "hapus";
    public static final String KIRIM = "kirim";
    public static final String BUAT = "buat";
    public static final String EKSTRAK = "ekstrak";
    public static final String ZIP = "zip";
    public static final String EDITOR_AUDIO = "editor_audio";
    public static final String EDITOR_FOTO = "editor_foto";
    public static final String EDITOR_VIDEO = "editor_video";
    public static final String PDF = "pdf";
    public static final String SEGARKAN = "segarkan";
    public static final String PEMISAH = "pemisah";
    public static final String APLIKASI = "aplikasi";
    public static final String SAMPAH = "sampah";
    public static final String REPO_UNDUH = "repo_unduh";
    public static final String REPO_UNGGAH = "repo_unggah";
    // Kirim/bagikan dibedakan per jenis berkas supaya Bos tahu
    // dari bunyinya apa yang terkirim (audio vs APK dst).
    public static final String KIRIM_AUDIO = "kirim_audio";
    public static final String KIRIM_APK = "kirim_apk";
    public static final String KIRIM_FOTO = "kirim_foto";
    public static final String KIRIM_VIDEO = "kirim_video";
    public static final String KIRIM_DOKUMEN = "kirim_dokumen";
    public static final String KIRIM_ARSIP = "kirim_arsip";
    public static final String KIRIM_LAINNYA = "kirim_lainnya";

    /** Semua jenis nada yang dikenal, UMUM pertama. */
    public static final String[] DAFTAR_JENIS = {
        UMUM, SALIN, PINDAH, GANTI_NAMA, HAPUS, KIRIM, BUAT, EKSTRAK,
        ZIP, EDITOR_AUDIO, EDITOR_FOTO, EDITOR_VIDEO, PDF, SEGARKAN,
        PEMISAH, APLIKASI, SAMPAH, REPO_UNDUH, REPO_UNGGAH,
        KIRIM_AUDIO, KIRIM_APK, KIRIM_FOTO, KIRIM_VIDEO, KIRIM_DOKUMEN,
        KIRIM_ARSIP, KIRIM_LAINNYA,
    };

    // Total tiap jenis (ms), sejajar DAFTAR_JENIS.
    private static final int[] TOTAL_JENIS = {
        1050, 680, 900, 720, 920, 620, 560, 960,
        660, 960, 620, 1080, 1060, 820, 950, 920, 960, 920, 960,
        780, 860, 700, 980, 900, 920, 740,
    };

    // Peristiwa nada tiap jenis, sejajar DAFTAR_JENIS.
    // mulaiMs, frekuensi, gain, tauMs, lembut(1/0).
    private static final double[][][] EVENTS_JENIS = {
        // UMUM — arpeggio C mayor lama, persis tidak diubah.
        {
            {0,   523.25,  0.50, 200, 0},
            {130, 659.25,  0.50, 200, 0},
            {260, 783.99,  0.50, 220, 0},
            {390, 1046.50, 0.55, 300, 0},
            {390, 261.63,  0.16, 320, 1},
            {390, 392.00,  0.13, 320, 1},
            {390, 659.25,  0.11, 320, 1},
        },
        // SALIN — nada sama diulang dua kali (berkas jadi dua),
        // lalu naik: mi-mi-la.
        {
            {0,   659.25, 0.50, 180, 0},
            {140, 659.25, 0.50, 180, 0},
            {280, 880.00, 0.55, 260, 0},
        },
        // PINDAH — tiga lompatan besar naik, lambat: la-mi-la tinggi.
        {
            {0,   440.00, 0.50, 220, 0},
            {200, 659.25, 0.50, 220, 0},
            {400, 880.00, 0.55, 300, 0},
        },
        // GANTI NAMA — naik-turun kembali ke nada awal: fa-re-fa.
        {
            {0,   698.46, 0.50, 190, 0},
            {150, 587.33, 0.50, 190, 0},
            {300, 698.46, 0.55, 270, 0},
        },
        // HAPUS — turun pelan ke rendah, lembut: la-fa-re.
        {
            {0,   440.00, 0.45, 240, 1},
            {190, 349.23, 0.45, 240, 1},
            {380, 293.66, 0.50, 330, 1},
        },
        // KIRIM/BAGIKAN — meluncur naik cepat ke tinggi: sol-la-re.
        {
            {0,   783.99,  0.50, 170, 0},
            {110, 880.00,  0.50, 170, 0},
            {220, 1174.66, 0.55, 250, 0},
        },
        // BUAT folder/berkas — dua nada pendek ceria naik: do-sol.
        {
            {0,   523.25, 0.50, 190, 0},
            {170, 783.99, 0.55, 280, 0},
        },
        // EKSTRAK arsip — membuka zigzag melebar: do-sol rendah-
        // mi-la, isi arsip keluar menyebar.
        {
            {0,   523.25, 0.50, 200, 0},
            {140, 392.00, 0.50, 200, 0},
            {280, 659.25, 0.50, 220, 0},
            {420, 880.00, 0.55, 300, 0},
        },
        // BUAT ZIP — memampat: empat nada turun rapat cepat:
        // do tinggi-la-fa-re.
        {
            {0,   1046.50, 0.50, 150, 0},
            {90,  880.00,  0.50, 150, 0},
            {180, 698.46,  0.50, 170, 0},
            {270, 587.33,  0.55, 250, 0},
        },
        // EDITOR AUDIO — tangga nada lima naik mulus:
        // do-re-mi-sol-la.
        {
            {0,   523.25, 0.48, 190, 0},
            {120, 587.33, 0.48, 190, 0},
            {240, 659.25, 0.48, 190, 0},
            {360, 783.99, 0.48, 210, 0},
            {480, 880.00, 0.55, 290, 0},
        },
        // EDITOR FOTO — kilat kamera: dua nada sangat tinggi
        // pendek, lalu turun: si-si-sol.
        {
            {0,   987.77, 0.45, 140, 1},
            {120, 987.77, 0.45, 140, 1},
            {260, 783.99, 0.55, 270, 0},
        },
        // EDITOR VIDEO — bolak-balik rendah-tinggi seperti adegan
        // berganti, ditutup paling tinggi: do-sol-do-sol-do.
        {
            {0,   523.25,  0.50, 190, 0},
            {150, 783.99,  0.50, 190, 0},
            {300, 523.25,  0.50, 190, 0},
            {450, 783.99,  0.50, 210, 0},
            {600, 1046.50, 0.55, 300, 0},
        },
        // PDF — arpeggio F mayor lambat dan resmi dari rendah:
        // fa-la-do-fa.
        {
            {0,   349.23, 0.50, 240, 1},
            {200, 440.00, 0.50, 240, 1},
            {400, 523.25, 0.50, 250, 0},
            {600, 698.46, 0.55, 320, 0},
        },
        // SEGARKAN — putaran naik-turun-naik lebih tinggi:
        // sol-mi-sol-si.
        {
            {0,   783.99, 0.50, 180, 0},
            {130, 659.25, 0.50, 180, 0},
            {260, 783.99, 0.50, 190, 0},
            {390, 987.77, 0.55, 280, 0},
        },
        // PEMISAH SUARA/pairing — dua nada berbalas lalu menyatu
        // jadi akord bertiga: re-la, lalu re+fa#+la bersama.
        {
            {0,   587.33, 0.50, 200, 0},
            {180, 880.00, 0.50, 200, 0},
            {400, 587.33, 0.40, 330, 1},
            {400, 739.99, 0.45, 330, 0},
            {400, 880.00, 0.40, 330, 1},
        },
        // APLIKASI (cadangkan/copot) — mantap dari paling rendah:
        // do rendah-sol-do.
        {
            {0,   261.63, 0.55, 260, 1},
            {180, 392.00, 0.50, 260, 0},
            {360, 523.25, 0.55, 330, 0},
        },
        // SAMPAH pulihkan — bangkit dari rendah naik bertahap:
        // re-fa-la-re.
        {
            {0,   293.66, 0.50, 230, 1},
            {160, 349.23, 0.50, 230, 0},
            {320, 440.00, 0.50, 240, 0},
            {480, 587.33, 0.55, 300, 0},
        },
        // REPO UNDUH — turun lebar masuk ke ponsel: si-sol-mi.
        {
            {0,   987.77, 0.50, 230, 0},
            {200, 783.99, 0.50, 230, 0},
            {400, 659.25, 0.55, 320, 0},
        },
        // REPO UNGGAH — naik lebar keluar ke repo:
        // mi-sol-si-mi paling tinggi.
        {
            {0,   659.25,  0.50, 210, 0},
            {160, 783.99,  0.50, 210, 0},
            {320, 987.77,  0.50, 230, 0},
            {480, 1318.51, 0.45, 300, 1},
        },
        // KIRIM AUDIO — melodi bernyanyi naik-turun lembut:
        // mi-sol-la-sol, seperti lagu terkirim.
        {
            {0,   739.99, 0.48, 150, 1},
            {120, 880.00, 0.48, 150, 1},
            {240, 739.99, 0.48, 150, 1},
            {360, 880.00, 0.50, 170, 1},
            {490, 1108.73, 0.55, 260, 1},
        },
        // KIRIM APK — mantap rendah dua ketukan lalu naik tegas:
        // do-do-sol, seperti paket aplikasi terkirim.
        {
            {0,   196.00, 0.55, 240, 0},
            {200, 196.00, 0.55, 240, 0},
            {400, 146.83, 0.55, 340, 0},
        },
        // KIRIM FOTO — kilat tinggi sekali lalu turun ceria:
        // si-sol-mi.
        {
            {0,   1567.98, 0.50, 140, 1},
            {130, 1318.51, 0.50, 180, 1},
            {300, 1567.98, 0.55, 240, 1},
        },
        // KIRIM VIDEO — bolak-balik rendah-tinggi dua kali:
        // do-sol-do-sol.
        {
            {0,   329.63, 0.50, 210, 0},
            {190, 659.25, 0.50, 210, 0},
            {380, 329.63, 0.50, 210, 0},
            {570, 659.25, 0.55, 320, 0},
        },
        // KIRIM DOKUMEN — turun resmi bertahap lalu mantap:
        // re-la-fa-fa.
        {
            {0,   587.33, 0.50, 220, 1},
            {180, 440.00, 0.50, 220, 1},
            {360, 349.23, 0.50, 240, 1},
            {560, 349.23, 0.55, 300, 1},
        },
        // KIRIM ARSIP — memampat turun rapat lalu mantap:
        // la-fa-re-re, seperti isi arsip terkemas terkirim.
        {
            {0,   440.00, 0.52, 160, 0},
            {150, 440.00, 0.52, 160, 0},
            {300, 440.00, 0.52, 180, 0},
            {470, 659.25, 0.55, 300, 0},
        },
        // KIRIM LAINNYA — dua nada netral berjarak lebar:
        // sol-do, tidak menyerupai jenis lain.
        {
            {0,   554.37, 0.50, 240, 1},
            {260, 415.30, 0.55, 320, 1},
        },
    };

    /** Jenis nada kirim dari nama berkas: audio, APK, foto,
     *  video, dokumen, selain itu kirim umum. */
    public static String jenisKirim(String namaBerkas) {
        if (namaBerkas == null) return KIRIM_LAINNYA;
        String n = namaBerkas.toLowerCase(java.util.Locale.ROOT);
        int titik = n.lastIndexOf('.');
        String ext = titik >= 0 ? n.substring(titik + 1) : "";
        switch (ext) {
            case "mp3": case "wav": case "flac": case "ogg":
            case "opus": case "m4a": case "aac": case "amr":
            case "wma": case "aiff": case "aif": case "mid":
            case "midi": case "ape": case "tta": case "wv":
            case "mpc": case "ac3": case "dts": case "mka":
                return KIRIM_AUDIO;
            case "apk": case "apks": case "xapk": case "aab":
                return KIRIM_APK;
            case "jpg": case "jpeg": case "png": case "gif":
            case "webp": case "bmp": case "heic": case "heif":
            case "tif": case "tiff": case "svg":
                return KIRIM_FOTO;
            case "mp4": case "mkv": case "avi": case "mov":
            case "webm": case "3gp": case "ts": case "flv":
            case "wmv": case "mpg": case "mpeg": case "m4v":
                return KIRIM_VIDEO;
            case "pdf": case "doc": case "docx": case "xls":
            case "xlsx": case "ppt": case "pptx": case "txt":
            case "rtf": case "odt": case "epub": case "chm":
                return KIRIM_DOKUMEN;
            case "zip": case "rar": case "7z": case "tar":
            case "gz": case "tgz": case "bz2": case "xz":
            case "zst": case "lz4": case "iso": case "cab":
                return KIRIM_ARSIP;
            default:
                return KIRIM_LAINNYA;
        }
    }

    /** Nama jenis baku; null/kosong/asing menjadi UMUM. */
    public static String jenisNada(String jenis) {
        if (jenis != null) {
            String j = jenis.trim().toLowerCase(java.util.Locale.ROOT);
            for (String dikenal : DAFTAR_JENIS)
                if (dikenal.equals(j)) return dikenal;
        }
        return UMUM;
    }

    /** PCM 16-bit mono nada selesai umum, persis sintesis lama. */
    public static short[] pcmNadaSelesai() {
        return pcmNada(UMUM);
    }

    /** PCM 16-bit mono nada selesai untuk satu jenis aktivitas. */
    public static short[] pcmNada(String jenis) {
        int idx = 0;
        String baku = jenisNada(jenis);
        for (int i = 0; i < DAFTAR_JENIS.length; i++)
            if (DAFTAR_JENIS[i].equals(baku)) { idx = i; break; }
        return sintesis(EVENTS_JENIS[idx], TOTAL_JENIS[idx]);
    }

    private static short[] sintesis(double[][] events, int totalMs) {
        int totalSamples = SAMPLE_RATE * totalMs / 1000;
        double[] acc = new double[totalSamples];
        int attackSamples = SAMPLE_RATE * 10 / 1000;
        for (double[] ev : events) {
            int start = (int) (SAMPLE_RATE * ev[0] / 1000);
            double freq = ev[1], gain = ev[2], tau = ev[3];
            boolean soft = ev[4] != 0;
            double h2 = soft ? 0.16 : 0.32;
            double h3 = soft ? 0.05 : 0.10;
            for (int i = start; i < totalSamples; i++) {
                int n = i - start;
                double t = n / (double) SAMPLE_RATE;
                double attack = Math.min(1.0, n / (double) attackSamples);
                double env = gain * attack * Math.exp(-1000.0 * t / tau);
                acc[i] += env * (Math.sin(2 * Math.PI * freq * t)
                        + h2 * Math.sin(2 * Math.PI * 2 * freq * t)
                        + h3 * Math.sin(2 * Math.PI * 3 * freq * t));
            }
        }
        int fadeSamples = SAMPLE_RATE * 60 / 1000;
        for (int i = totalSamples - fadeSamples; i < totalSamples; i++)
            acc[i] *= (totalSamples - i) / (double) fadeSamples;
        double peak = 0;
        for (double v : acc) peak = Math.max(peak, Math.abs(v));
        double scale = peak > 0 ? 0.72 / peak : 0;
        short[] out = new short[totalSamples];
        for (int i = 0; i < totalSamples; i++) {
            long v = (long) (acc[i] * scale * Short.MAX_VALUE); // potong, persis lama
            if (v > Short.MAX_VALUE) v = Short.MAX_VALUE;
            if (v < Short.MIN_VALUE) v = Short.MIN_VALUE;
            out[i] = (short) v;
        }
        return out;
    }
}
