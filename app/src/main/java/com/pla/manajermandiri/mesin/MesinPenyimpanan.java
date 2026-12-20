package com.pla.manajermandiri.mesin;

import java.util.List;
import java.util.Locale;

/**
 * Mesin penyimpanan tulisan sendiri, meniru persis pla-Manager lama
 * (StorageHelper): format ukuran basis DESIMAL (1 GB = 1.000.000.000
 * byte) koma desimal Indonesia, total internal ditampilkan sebagai
 * kapasitas NOMINAL perangkat (16/32/64/128/256/512/1024 GB) dengan
 * terpakai = total nominal - ruang bebas ASLI, kartu SD menampilkan
 * total ASLI volumenya. Pemilihan volume SD: volume removable yang
 * terpasang (mounted/mounted_ro) lebih dulu, cadangan dari folder
 * berkas eksternal kedua.
 */
public final class MesinPenyimpanan {
    private MesinPenyimpanan() {}

    /** Satu volume penyimpanan sebagaimana dilaporkan sistem. */
    public static final class Volume {
        public final boolean removable;
        public final String state;      // mounted, mounted_ro, unmounted, ...
        public final String directory;  // akar volume, boleh null
        public Volume(boolean removable, String state, String directory) {
            this.removable = removable;
            this.state = state;
            this.directory = directory;
        }
    }

    /** "50,5 GB", "64 GB", "811 MB", "66,7 MB" — desimal, koma, nol dibuang. */
    public static String formatUkuran(long bytes) {
        if (bytes <= 0) return "0 B";
        Locale locale = Locale.forLanguageTag("id-ID");
        double tb = bytes / 1_000_000_000_000.0;
        double gb = bytes / 1_000_000_000.0;
        double mb = bytes / 1_000_000.0;
        double kb = bytes / 1_000.0;
        if (tb >= 1.0) return fmt(locale, tb, "TB");
        if (gb >= 1.0) return fmt(locale, gb, "GB");
        if (mb >= 1.0) return fmt(locale, mb, "MB");
        if (kb >= 1.0) return fmt(locale, kb, "KB");
        return bytes + " B";
    }
    private static String fmt(Locale locale, double value, String unit) {
        String raw = value >= 100.0
                ? String.format(locale, "%.0f", value)
                : String.format(locale, "%.1f", value);
        if (raw.endsWith(",0")) raw = raw.substring(0, raw.length() - 2);
        return raw + " " + unit;
    }

    /**
     * Info internal nominal ala pla-Manager lama: total asli diubah ke
     * GiB, dibulatkan ke kelas kapasitas nominal terdekat, total tampil
     * = kelas x 1.000.000.000, terpakai tampil = total tampil - bebas
     * asli. HP 64 GB tampil "50,8 GB / 64 GB", bukan "47,3 / 59,6 GB".
     */
    public static String infoInternalNominal(long totalBytes, long freeBytes) {
        double gib = totalBytes / 1_073_741_824.0;
        long[] classes = {16, 32, 64, 128, 256, 512, 1024};
        long nominal = 0;
        double selisihTerbaik = Double.MAX_VALUE;
        for (long c : classes) {
            double s = Math.abs(c - gib);
            if (s < selisihTerbaik) { selisihTerbaik = s; nominal = c; }
        }
        if (nominal > 0) {
            long displayTotal = nominal * 1_000_000_000L;
            long displayUsed = displayTotal - freeBytes;
            if (displayUsed >= 0)
                return formatUkuran(displayUsed) + " / " + formatUkuran(displayTotal);
        }
        return infoAsli(totalBytes, freeBytes);
    }

    /** Info volume apa adanya (kartu SD): total asli, format desimal. */
    public static String infoAsli(long totalBytes, long freeBytes) {
        return formatUkuran(totalBytes - freeBytes) + " / " + formatUkuran(totalBytes);
    }

    /**
     * Pilih akar kartu SD dari daftar volume sistem: volume removable
     * yang terpasang dan punya direktori. Volume internal (emulated)
     * tidak pernah dipilih. Null bila tidak ada SD terpasang.
     */
    public static String pilihAkarSd(List<Volume> volumes) {
        if (volumes != null) for (Volume v : volumes) {
            if (!v.removable) continue;
            if (v.directory == null || v.directory.isEmpty()) continue;
            if (v.state != null && !v.state.equals("mounted")
                    && !v.state.equals("mounted_ro")) continue;
            return v.directory;
        }
        return null;
    }

    /**
     * Cadangan lama: dari getExternalFilesDirs, entri kedua adalah SD;
     * potong di "/Android" untuk mendapat akar volumenya.
     */
    public static String akarSdDariFolderEksternal(String[] dirs) {
        if (dirs == null || dirs.length < 2 || dirs[1] == null) return null;
        String sd = dirs[1];
        int idx = sd.indexOf("/Android");
        if (idx != -1) sd = sd.substring(0, idx);
        return sd.isEmpty() ? null : sd;
    }

    /** Apakah jalur berada di folder aplikasi yang dikecualikan lama.
     * Pengecualian penting: hasil editor sendiri di PlaProjects
     * TIDAK pernah dikecualikan. Tanpa izin semua berkas, hasil
     * editor jatuh ke folder khusus aplikasi
     * (Android/data/<paket>/files/PlaProjects/Edit_Audio/...);
     * mengecualikannya membuat folder Edit_Audio hilang sama
     * sekali dari Beranda Audio walau berkasnya ada dan sudah
     * terdaftar MediaStore (temuan uji HP v1.0.41). */
    public static boolean jalurAplikasiDikecualikan(String path) {
        if (path == null) return false;
        if (path.contains("/PlaProjects/")) return false;
        return path.contains("/Android/data/")
                || path.contains("/Android/obb/");
    }

    /** Hasil editor sendiri (PlaProjects di akar volume maupun
     * folder khusus aplikasi) selalu masuk kategori. */
    public static boolean hasilEditorSendiri(String path) {
        return path != null && path.contains("/PlaProjects/");
    }

    /** Baris tersembunyi: nama tampilan / jalur relatif / jalur bertitik. */
    public static boolean barisTersembunyi(String nama, String jalurRelatif, String path) {
        if (nama != null && nama.startsWith(".")) return true;
        if (jalurRelatif != null) {
            for (String seg : jalurRelatif.split("/"))
                if (seg.startsWith(".") && seg.length() > 1) return true;
        }
        if (path != null) {
            for (String seg : path.split("/"))
                if (seg.startsWith(".") && seg.length() > 1) return true;
        }
        return false;
    }

    /**
     * Ukuran berkas di daftar (FileUtils.humanSize lama): basis 1024,
     * satu desimal, hanya B/KB/MB/GB. Berbeda dari formatUkuran
     * desimal untuk angka penyimpanan/kategori Beranda.
     */
    public static String formatUkuran1024(long bytes) {
        double kb = 1024.0;
        if (bytes < kb) return bytes + " B";
        if (bytes < kb * kb) return String.format("%.1f KB", bytes / kb);
        if (bytes < kb * kb * kb) return String.format("%.1f MB", bytes / kb / kb);
        return String.format("%.1f GB", bytes / kb / kb / kb);
    }

    /** Label sederhana jalur: "Memori Internal/…" / "Kartu SD/…" / apa adanya. */
    public static String labelPenyimpanan(String path, String akarInternal,
                                          String akarSd) {
        if (path == null) return "";
        if (akarInternal != null) {
            if (path.equals(akarInternal)) return "Memori Internal";
            if (path.startsWith(akarInternal + "/"))
                return "Memori Internal" + path.substring(akarInternal.length());
        }
        if (akarSd != null) {
            if (path.equals(akarSd)) return "Kartu SD";
            if (path.startsWith(akarSd + "/"))
                return "Kartu SD" + path.substring(akarSd.length());
        }
        return path;
    }
}
