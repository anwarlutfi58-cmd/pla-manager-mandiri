package com.pla.manajermandiri.mesin;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Mesin proyek murni Java (tanpa Android, bisa diuji di CI):
 *  struktur template Android/Web/Python, workflow YAML bangun APK,
 *  hash PIN, dan jawaban asisten lokal berbasis aturan. */
public final class MesinProyek {
    private MesinProyek() {}

    // ---------- nama ----------
    /** Nama folder/repo aman: huruf, angka, titik, strip, garis bawah. */
    public static String bersihkanNama(String nama) {
        if (nama == null) return "";
        String s = nama.trim().replaceAll("[^A-Za-z0-9._-]+", "-");
        s = s.replaceAll("^-+|-+$", "");
        return s;
    }
    /** Nama paket Java dari nama proyek, mis. "Aplikasi Saya" -> com.pla.aplikasisaya */
    public static String namaPaketDari(String nama) {
        String s = (nama == null ? "" : nama).toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9]", "");
        if (s.isEmpty()) s = "aplikasi";
        if (Character.isDigit(s.charAt(0))) s = "a" + s;
        return "com.pla." + s;
    }
    public static boolean namaRepoSah(String nama) {
        return nama != null && nama.matches("[A-Za-z0-9._-]{1,100}")
                && !nama.equals(".") && !nama.equals("..");
    }

    // ---------- hash PIN ----------
    /** SHA-256(garam + ":" + pin) dalam hex. PIN asli tidak pernah disimpan. */
    public static String hashPin(String pin, String garam) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest(((garam == null ? "" : garam) + ":" + (pin == null ? "" : pin))
                    .getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : h) sb.append(String.format(Locale.US, "%02x", b));
            return sb.toString();
        } catch (Exception e) { throw new RuntimeException(e); }
    }
    public static boolean pinCocok(String pin, String garam, String hashTersimpan) {
        if (hashTersimpan == null || hashTersimpan.isEmpty()) return false;
        String h = hashPin(pin, garam);
        // banding waktu-tetap sederhana
        if (h.length() != hashTersimpan.length()) return false;
        int beda = 0;
        for (int i = 0; i < h.length(); i++) beda |= h.charAt(i) ^ hashTersimpan.charAt(i);
        return beda == 0;
    }

    // ---------- workflow YAML ----------
    /** Workflow bangun APK: checkout, JDK 17, Gradle, assembleRelease, unggah artefak. */
    public static String workflowYaml(String namaAplikasi) {
        String nama = (namaAplikasi == null || namaAplikasi.trim().isEmpty())
                ? "aplikasi" : bersihkanNama(namaAplikasi);
        return "name: Bangun APK\n"
                + "on:\n"
                + "  workflow_dispatch:\n"
                + "  push:\n"
                + "    branches: [ main ]\n"
                + "permissions:\n"
                + "  contents: read\n"
                + "jobs:\n"
                + "  bangun:\n"
                + "    runs-on: ubuntu-latest\n"
                + "    steps:\n"
                + "      - uses: actions/checkout@v4\n"
                + "      - uses: actions/setup-java@v4\n"
                + "        with:\n"
                + "          distribution: temurin\n"
                + "          java-version: '17'\n"
                + "      - uses: gradle/actions/setup-gradle@v4\n"
                + "      - name: Bangun APK rilis\n"
                + "        run: gradle assembleRelease --stacktrace\n"
                + "      - name: Unggah APK sebagai artefak\n"
                + "        uses: actions/upload-artifact@v4\n"
                + "        with:\n"
                + "          name: " + nama + "-apk\n"
                + "          path: '**/*.apk'\n"
                + "          if-no-files-found: error\n";
    }
    /** Workflow profesional: bertahap (uji lalu bangun), varian, cache, lingkungan. */
    public static String workflowProfesional(boolean bertahap, boolean varian,
                                             boolean cache, boolean lingkungan) {
        StringBuilder y = new StringBuilder();
        y.append("name: Workflow Profesional\n")
         .append("on:\n  workflow_dispatch:\n")
         .append("permissions:\n  contents: read\n")
         .append("jobs:\n");
        if (bertahap) {
            y.append("  uji:\n    runs-on: ubuntu-latest\n    steps:\n")
             .append("      - uses: actions/checkout@v4\n")
             .append("      - uses: actions/setup-java@v4\n        with:\n")
             .append("          distribution: temurin\n          java-version: '17'\n")
             .append("      - uses: gradle/actions/setup-gradle@v4\n")
             .append("      - name: Uji unit\n        run: gradle test --stacktrace\n");
        }
        y.append("  bangun:\n    runs-on: ubuntu-latest\n");
        if (bertahap) y.append("    needs: uji\n");
        if (lingkungan) y.append("    environment: production\n");
        if (varian) {
            y.append("    strategy:\n      fail-fast: false\n      matrix:\n")
             .append("        varian: [assembleDebug, assembleRelease]\n");
        }
        y.append("    steps:\n")
         .append("      - uses: actions/checkout@v4\n")
         .append("      - uses: actions/setup-java@v4\n        with:\n")
         .append("          distribution: temurin\n          java-version: '17'\n");
        if (cache) {
            y.append("      - uses: actions/cache@v4\n        with:\n")
             .append("          path: |\n            ~/.gradle/caches\n            ~/.gradle/wrapper\n")
             .append("          key: gradle-${{ hashFiles('**/*.gradle.kts') }}\n");
        }
        y.append("      - uses: gradle/actions/setup-gradle@v4\n")
         .append("      - name: Bangun APK\n        run: gradle ")
         .append(varian ? "${{ matrix.varian }}" : "assembleRelease")
         .append(" --stacktrace\n")
         .append("      - name: Unggah APK sebagai artefak\n")
         .append("        uses: actions/upload-artifact@v4\n        with:\n")
         .append("          name: apk-${{ github.run_number }}\n")
         .append("          path: '**/*.apk'\n          if-no-files-found: error\n");
        return y.toString();
    }

    // ---------- struktur template ----------
    /** Peta path relatif -> isi berkas. jenis: android / web / python. */
    public static LinkedHashMap<String, String> strukturTemplate(String jenis, String nama) {
        String j = jenis == null ? "android" : jenis.trim().toLowerCase(Locale.US);
        String n = (nama == null || nama.trim().isEmpty()) ? "ProyekSaya" : nama.trim();
        LinkedHashMap<String, String> m = new LinkedHashMap<>();
        if (j.equals("web")) {
            m.put("index.html",
                    "<!DOCTYPE html>\n<html lang=\"id\">\n<head>\n<meta charset=\"utf-8\">\n"
                    + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n"
                    + "<title>" + escapeHtml(n) + "</title>\n"
                    + "<link rel=\"stylesheet\" href=\"gaya.css\">\n</head>\n<body>\n"
                    + "<h1>" + escapeHtml(n) + "</h1>\n<p>Halo, ini halaman pertama saya.</p>\n"
                    + "<button id=\"tombol\">Ketuk saya</button>\n"
                    + "<script src=\"skrip.js\"></script>\n</body>\n</html>\n");
            m.put("gaya.css",
                    "body { font-family: sans-serif; margin: 24px; line-height: 1.6; }\n"
                    + "button { font-size: 18px; padding: 12px 20px; }\n");
            m.put("skrip.js",
                    "document.getElementById('tombol').addEventListener('click', function () {\n"
                    + "  alert('Halo dari " + n.replace("'", "") + "');\n});\n");
            m.put("README.md", "# " + n + "\n\nSitus web sederhana. Buka index.html di peramban.\n");
            return m;
        }
        if (j.equals("python")) {
            m.put("main.py",
                    "# " + n + "\n# Jalankan: python3 main.py\n\n\n"
                    + "def sapa(nama):\n    return 'Halo, ' + nama + '!'\n\n\n"
                    + "if __name__ == '__main__':\n    print(sapa('dunia'))\n");
            m.put("README.md", "# " + n + "\n\nProgram Python. Jalankan: python3 main.py\n");
            return m;
        }
        // android (bawaan)
        String paket = namaPaketDari(n);
        String jalurPaket = paket.replace('.', '/');
        m.put("settings.gradle.kts",
                "pluginManagement {\n    repositories {\n        google()\n"
                + "        mavenCentral()\n        gradlePluginPortal()\n    }\n}\n"
                + "dependencyResolutionManagement {\n    repositories {\n"
                + "        google()\n        mavenCentral()\n    }\n}\n"
                + "rootProject.name = \"" + bersihkanNama(n) + "\"\ninclude(\":app\")\n");
        m.put("build.gradle.kts",
                "plugins {\n    id(\"com.android.application\") version \"8.5.2\" apply false\n}\n");
        m.put("gradle.properties",
                "org.gradle.jvmargs=-Xmx2048m\nandroid.useAndroidX=false\n");
        m.put("app/build.gradle.kts",
                "plugins { id(\"com.android.application\") }\n\n"
                + "android {\n    namespace = \"" + paket + "\"\n    compileSdk = 34\n"
                + "    defaultConfig {\n        applicationId = \"" + paket + "\"\n"
                + "        minSdk = 24\n        targetSdk = 34\n"
                + "        versionCode = 1\n        versionName = \"1.0\"\n    }\n"
                + "    buildTypes {\n        release { isMinifyEnabled = false }\n    }\n"
                + "    compileOptions {\n        sourceCompatibility = JavaVersion.VERSION_17\n"
                + "        targetCompatibility = JavaVersion.VERSION_17\n    }\n}\n"
                + "// Tanpa pustaka orang lain: hanya API Android standar.\n");
        m.put("app/src/main/AndroidManifest.xml",
                "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                + "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\">\n"
                + "    <application android:label=\"" + escapeHtml(n) + "\"\n"
                + "        android:allowBackup=\"false\">\n"
                + "        <activity android:name=\".MainActivity\" android:exported=\"true\">\n"
                + "            <intent-filter>\n"
                + "                <action android:name=\"android.intent.action.MAIN\" />\n"
                + "                <category android:name=\"android.intent.category.LAUNCHER\" />\n"
                + "            </intent-filter>\n        </activity>\n"
                + "    </application>\n</manifest>\n");
        m.put("app/src/main/java/" + jalurPaket + "/MainActivity.java",
                "package " + paket + ";\n\n"
                + "import android.app.Activity;\nimport android.os.Bundle;\n"
                + "import android.widget.Button;\nimport android.widget.LinearLayout;\n"
                + "import android.widget.TextView;\nimport android.widget.Toast;\n\n"
                + "/** Layar utama " + n + ": daftar vertikal, label jelas untuk TalkBack. */\n"
                + "public class MainActivity extends Activity {\n"
                + "    protected void onCreate(Bundle b) {\n        super.onCreate(b);\n"
                + "        LinearLayout isi = new LinearLayout(this);\n"
                + "        isi.setOrientation(LinearLayout.VERTICAL);\n"
                + "        isi.setPadding(24, 24, 24, 24);\n"
                + "        TextView judul = new TextView(this);\n"
                + "        judul.setText(\"" + n.replace("\"", "") + "\");\n"
                + "        judul.setTextSize(20);\n"
                + "        judul.setContentDescription(\"" + n.replace("\"", "") + "\");\n"
                + "        isi.addView(judul);\n"
                + "        Button tombol = new Button(this);\n"
                + "        tombol.setText(\"Ketuk saya\");\n"
                + "        tombol.setContentDescription(\"Ketuk saya\");\n"
                + "        tombol.setOnClickListener(v ->\n"
                + "                Toast.makeText(this, \"Halo!\", Toast.LENGTH_SHORT).show());\n"
                + "        isi.addView(tombol);\n"
                + "        setContentView(isi);\n    }\n}\n");
        m.put(".github/workflows/bangun-apk.yml", workflowYaml(n));
        m.put("README.md", "# " + n + "\n\nAplikasi Android Java murni, nama paket " + paket
                + ".\nBangun APK lewat GitHub Actions: menu Actions, workflow Bangun APK.\n");
        m.put(".gitignore", "build/\napp/build/\n.gradle/\nlocal.properties\n*.keystore\n");
        return m;
    }
    static String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    /** Baris struktur path buatan pengguna: satu baris per path.
     *  Baris berakhir "/" = folder kosong (isi null), selain itu berkas kosong. */
    public static LinkedHashMap<String, String> strukturDariBaris(String teks) {
        LinkedHashMap<String, String> m = new LinkedHashMap<>();
        if (teks == null) return m;
        for (String baris : teks.split("\n")) {
            String p = baris.trim().replace('\\', '/');
            if (p.isEmpty() || p.startsWith("#")) continue;
            while (p.startsWith("/")) p = p.substring(1);
            if (p.contains("..")) continue; // jangan keluar folder proyek
            if (p.endsWith("/")) m.put(p, null);
            else m.put(p, "");
        }
        return m;
    }

    // ---------- asisten lokal (aturan, tanpa internet) ----------
    /** Jawaban lokal berbasis kata kunci. Jujur: bukan AI internet. */
    public static String jawabanAsisten(String pertanyaan, String konteks) {
        String q = pertanyaan == null ? "" : pertanyaan.toLowerCase(Locale.US);
        String ctx = (konteks == null || konteks.isEmpty()) ? "" : " (" + konteks + ")";
        if (q.trim().isEmpty())
            return "Tulis pertanyaannya dulu, contoh: bagaimana cara bangun APK?";
        if (mengandung(q, "bangun", "build", "apk", "kompil"))
            return "Cara bangun APK" + ctx + ": buka menu 4. Bangun APK dari repo ini. "
                    + "Bila belum ada workflow, ketuk Pasang workflow bangun APK, lalu Jalankan. "
                    + "Cek hasilnya di menu 5. Cek status pembangunan APK, unduh di menu 7. Unduh APK terbaru. "
                    + "Workflow memakai perintah gradle assembleRelease di GitHub Actions.";
        if (mengandung(q, "token", "login", "masuk akun"))
            return "Token GitHub dibuat di menu 7. Buat token di web (atau tombol Buat Token di Web GitHub), "
                    + "beri izin repo dan workflow, salin tokennya, tempel di kolom token, ketuk Simpan & Login. "
                    + "Token disimpan hanya di HP ini dan tidak ditampilkan lagi. "
                    + "Untuk hapus repo, token juga butuh izin delete_repo.";
        if (mengandung(q, "rilis", "release", "unggah apk"))
            return "Rilis: menu 12. Buat rilis & unggah APK membuat tag dan rilis, lalu pilih berkas APK dari HP "
                    + "untuk diunggah sebagai aset. Daftar dan hapus rilis ada di menu 13. "
                    + "Menghapus rilis tidak menghapus tag-nya.";
        if (mengandung(q, "gagal", "error", "merah", "log"))
            return "Pembangunan gagal: buka menu 8. Lihat workflow dan log, ketuk pembangunan yang gagal, "
                    + "baca langkah yang gagal, atau unduh log-nya. Penyebab tersering: nama paket tidak sama "
                    + "di manifest dan build.gradle.kts, versi Java bukan 17, atau berkas gradle belum lengkap. "
                    + "Saya jawaban lokal, tidak bisa membaca log repo Anda langsung; log aslinya di menu 8.";
        if (mengandung(q, "tanda tangan", "signing", "keystore", "kunci"))
            return "Tanda tangan: kunci penandatangan (keystore) jangan pernah diunggah ke repo publik. "
                    + "Simpan sebagai Secrets di GitHub (menu 15), catat sidik jari SHA-256 sertifikat di menu 11 "
                    + "supaya APK palsu hasil tanda tangan ulang bisa dikenali. Statusnya dicek di menu 33.";
        if (mengandung(q, "secret", "rahasia", "variable"))
            return "Secrets dan Variables ada di menu 15. Nilai secret tidak pernah bisa dibaca kembali dari GitHub, "
                    + "hanya namanya. Membuat secret baru harus lewat web GitHub karena GitHub mewajibkan enkripsi "
                    + "khusus; tombolnya ada di menu 15. Variable bisa dibuat dan dihapus dari aplikasi ini.";
        if (mengandung(q, "pages", "situs", "website", "web"))
            return "Situs web GitHub Pages: menu 22 di dalam repo (atau menu 5 di PLA GitHub). "
                    + "Aktifkan dari cabang main folder akar, tunggu beberapa menit, alamatnya "
                    + "https://namapengguna.github.io/namarepo/. Repo privat butuh paket berbayar untuk Pages.";
        if (mengandung(q, "hapus repo", "hapus repositori"))
            return "Hapus repo ada di menu 24 dan permanen. Anda harus mengetik nama repo persis sebagai pengaman, "
                    + "dan token harus punya izin delete_repo. Unduh ZIP cadangan dulu lewat menu 17.";
        if (mengandung(q, "unggah", "upload", "folder proyek"))
            return "Unggah folder proyek: menu 40 mengunggah semua berkas folder di PlaProjects ke repo ini, "
                    + "dilaporkan berhasil atau gagal per berkas. Satu berkas dari HP lewat menu 3, "
                    + "berkas teks yang diketik lewat menu 2.";
        if (mengandung(q, "pin", "kunci proyek"))
            return "Kunci proyek dengan PIN ada di menu 39. PIN disimpan sebagai hash, bukan PIN asli. "
                    + "Bila PIN lupa, satu-satunya jalan adalah menghapus data aplikasi, jadi catat PIN-nya.";
        if (mengandung(q, "versi", "nama paket", "package"))
            return "Nama paket dan versi diatur di menu 29: aplikasi membaca app/build.gradle.kts, "
                    + "Anda mengubah applicationId, versionCode, dan versionName, lalu ketuk Terapkan. "
                    + "versionCode harus naik setiap rilis supaya bisa memperbarui aplikasi lama.";
        if (mengandung(q, "izin", "permission"))
            return "Izin aplikasi diatur di menu 31: daftar izin dari AndroidManifest.xml bisa ditambah "
                    + "(contoh INTERNET) atau dihapus, lalu ditulis kembali ke repo.";
        if (mengandung(q, "ikon", "icon", "logo"))
            return "Ikon: menu 30 memilih gambar dari HP, memotong tengah jadi persegi 512x512, "
                    + "lalu mengunggahnya ke folder mipmap. Pratinjau nama aplikasi ada di menu 26.";
        if (mengandung(q, "cabang", "branch"))
            return "Cabang diatur di menu 32: daftar, buat cabang baru dari cabang lain, dan hapus cabang. "
                    + "Cabang bawaan repo biasanya main.";
        if (mengandung(q, "commit", "kembalikan", "riwayat"))
            return "Riwayat commit ada di menu 14. Dari sana bisa membuat cabang dari commit lama (aman) "
                    + "atau mengembalikan cabang ke commit itu (paksa, commit sesudahnya hilang dari cabang).";
        if (mengandung(q, "jadwal", "antre", "antrean"))
            return "Antrean pembuatan (menu 28) dan jadwal (menu 34) tersimpan lokal di HP ini. "
                    + "Jujur: keduanya tidak berjalan sendiri saat aplikasi tertutup; jalankan dengan ketukan "
                    + "saat waktunya tiba. Pembangunan terjadwal sungguhan bisa ditulis sebagai cron di workflow YAML.";
        if (mengandung(q, "template", "proyek baru", "buat proyek"))
            return "Proyek baru dibuat di layar Proyek: pilih Template Cepat Android, Web, atau Python, "
                    + "isi nama proyek, ketuk Buat Proyek Otomatis. Hasilnya di folder PlaProjects, "
                    + "lalu unggah ke repo lewat menu 40.";
        if (mengandung(q, "limit", "batas", "pemakaian", "kuota"))
            return "Pemakaian dan batas API dilihat di menu 11 PLA GitHub: sisa panggilan API, "
                    + "waktu reset, dan paket akun. Token biasa dibatasi 5000 panggilan per jam.";
        return "Saya asisten lokal tanpa internet" + ctx + ", menjawab dari aturan yang tertanam di aplikasi. "
                + "Saya belum punya jawaban pasti untuk pertanyaan itu. Coba kata kunci: bangun APK, token, rilis, "
                + "gagal, tanda tangan, secret, pages, unggah folder, PIN, versi, izin, ikon, cabang, commit, jadwal. "
                + "Pusat Bantuan luring ada di menu 10 PLA GitHub.";
    }
    static boolean mengandung(String q, String... kata) {
        for (String k : kata) if (q.contains(k)) return true;
        return false;
    }

    /** Teks Pusat Bantuan luring (tanpa internet). */
    public static String teksBantuan() {
        return "PUSAT BANTUAN PLA GITHUB (luring, tanpa internet)\n\n"
                + "1. MASUK DENGAN TOKEN\n"
                + "Ketuk Buat Token di Web GitHub, masuk ke akun GitHub, buat token klasik dengan izin "
                + "repo dan workflow (tambah delete_repo bila ingin bisa menghapus repo). Salin token, "
                + "tempel di kolom token, ketuk Simpan & Login. Token hanya disimpan di HP ini.\n\n"
                + "2. REPOSITORI\n"
                + "Menu 1 daftar repo Anda, menu 2 cari repo orang lain, menu 4 buat repo baru. "
                + "Ketuk repo untuk membuka 40 menu repo.\n\n"
                + "3. BANGUN APK\n"
                + "Di dalam repo: menu 4 Bangun APK. Bila belum ada workflow, pasang workflow bangun APK "
                + "dari aplikasi, lalu jalankan. Status di menu 5, riwayat di menu 6, unduh APK di menu 7, "
                + "log di menu 8.\n\n"
                + "4. BERKAS\n"
                + "Menu 1 buka berkas, menu 2 tambah berkas ketik teks, menu 3 unggah berkas dari HP, "
                + "menu 40 unggah satu folder proyek sekaligus dengan laporan per berkas.\n\n"
                + "5. RILIS\n"
                + "Menu 12 buat rilis dan unggah APK, menu 13 daftar dan hapus rilis. "
                + "Menghapus rilis tidak menghapus tag.\n\n"
                + "6. KEAMANAN\n"
                + "Jangan unggah keystore atau kata sandi ke repo. Pakai Secrets (menu 15). "
                + "Catat sidik jari sertifikat di menu 11. Kunci proyek dengan PIN di menu 39.\n\n"
                + "7. BATAS JUJUR APLIKASI INI\n"
                + "Membuat secret baru harus lewat web GitHub (enkripsi khusus GitHub). "
                + "Antrean dan jadwal tersimpan lokal dan tidak berjalan saat aplikasi tertutup. "
                + "Asisten AI menjawab lokal dari aturan, tanpa internet dan tanpa kunci API. "
                + "Bila GitHub menolak, aplikasi menampilkan sebab dari GitHub apa adanya.\n\n"
                + "8. KELUAR\n"
                + "Menu 13 Keluar akun menghapus token dari HP ini. Repo di GitHub tidak ikut terhapus.";
    }
}
