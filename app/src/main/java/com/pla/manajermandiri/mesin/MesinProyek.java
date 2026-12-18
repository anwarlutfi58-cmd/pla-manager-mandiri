package com.pla.manajermandiri.mesin;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/** Mesin proyek murni Java (tanpa Android): template struktur Proyek,
 *  workflow YAML persis pla-Manager lama (ApkBuilderHelper), hash PIN
 *  proyek persis lama, penjelasan log build, dan teks Pusat Bantuan. */
public final class MesinProyek {
    private MesinProyek() {}

    // ---------- template Proyek (mengisi kolom struktur, persis lama) ----------
    public static final String TEMPLATE_ANDROID =
            "app/build.gradle.kts\n"
            + "app/src/main/AndroidManifest.xml\n"
            + "app/src/main/java/com/pla/agent/MainActivity.kt\n"
            + "app/src/main/java/com/pla/agent/PlAiEngine.kt\n"
            + "app/src/main/res/layout/activity_main.xml\n"
            + "app/src/main/res/values/strings.xml\n"
            + "build.gradle.kts\n"
            + "settings.gradle.kts";
    public static final String TEMPLATE_WEB =
            "index.html\n"
            + "css/style.css\n"
            + "js/app.js\n"
            + "assets/img/\n"
            + "README.md";
    public static final String TEMPLATE_PYTHON =
            "src/main.py\n"
            + "src/utils/__init__.py\n"
            + "src/utils/helper.py\n"
            + "requirements.txt\n"
            + "README.md";

    // ---------- hash PIN proyek persis lama: SHA-256("pla_pin_" + pin) ----------
    public static String hashPin(String pin) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest(("pla_pin_" + (pin == null ? "" : pin))
                    .getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : h) sb.append(String.format(Locale.US, "%02x", b));
            return sb.toString();
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    // ---------- workflow YAML persis ApkBuilderHelper lama ----------
    /** Workflow standar menu 4/11 dan Template Standar: build release,
     *  tanda tangan dari Secrets, buat GitHub Release. */
    public static String workflowBangun() {
        return "name: Build Android APK\n"
                + "on:\n"
                + "  push:\n"
                + "    branches: [ \"main\", \"master\" ]\n"
                + "  workflow_dispatch:\n"
                + "jobs:\n"
                + "  build:\n"
                + "    runs-on: ubuntu-latest\n"
                + "    steps:\n"
                + "    - uses: actions/checkout@v3\n"
                + "    - name: set up JDK 17\n"
                + "      uses: actions/setup-java@v3\n"
                + "      with:\n"
                + "        java-version: '17'\n"
                + "        distribution: 'temurin'\n"
                + "    - name: Build with Gradle\n"
                + "      run: |\n"
                + "        chmod +x ./gradlew\n"
                + "        ./gradlew assembleRelease\n"
                + "    - name: Sign APK\n"
                + "      uses: r0adkll/sign-android-release@v1\n"
                + "      id: sign_app\n"
                + "      with:\n"
                + "        releaseDirectory: app/build/outputs/apk/release\n"
                + "        signingKeyBase64: ${{ secrets.KEYSTORE_BASE64 }}\n"
                + "        alias: ${{ secrets.KEY_ALIAS }}\n"
                + "        keyStorePassword: ${{ secrets.KEY_STORE_PASSWORD }}\n"
                + "        keyPassword: ${{ secrets.KEY_PASSWORD }}\n"
                + "    - name: Create Release\n"
                + "      uses: softprops/action-gh-release@v1\n"
                + "      with:\n"
                + "        files: ${{steps.sign_app.outputs.signedReleaseFile}}\n"
                + "      env:\n"
                + "        GITHUB_TOKEN: ${{ secrets.GITHUB_TOKEN }}\n";
    }

    static String langkahBangun(String varian) {
        return "      - uses: actions/checkout@v3\n"
                + "      - name: set up JDK 17\n"
                + "        uses: actions/setup-java@v3\n"
                + "        with:\n"
                + "          java-version: '17'\n"
                + "          distribution: 'temurin'\n"
                + "      - name: Build " + varian + "\n"
                + "        run: |\n"
                + "          chmod +x ./gradlew\n"
                + "          ./gradlew assemble" + varian + "\n"
                + "      - name: Upload APK\n"
                + "        uses: actions/upload-artifact@v4\n"
                + "        with:\n"
                + "          name: APK-" + varian + "\n"
                + "          path: app/build/outputs/apk/\n";
    }

    /** 35.1 Jalur bertahap: periksa -> bangun -> terbitkan. */
    public static String workflowBertahap() {
        return "name: Build Bertahap PLA\n"
                + "on:\n"
                + "  push:\n"
                + "    branches: [ \"main\", \"master\" ]\n"
                + "  workflow_dispatch:\n"
                + "jobs:\n"
                + "  periksa:\n"
                + "    runs-on: ubuntu-latest\n"
                + "    steps:\n"
                + "      - uses: actions/checkout@v3\n"
                + "      - name: Periksa struktur proyek\n"
                + "        run: ls app/src/main && test -f app/build.gradle || test -f app/build.gradle.kts\n"
                + "  bangun:\n"
                + "    needs: periksa\n"
                + "    runs-on: ubuntu-latest\n"
                + "    steps:\n"
                + langkahBangun("Release")
                + "  terbitkan:\n"
                + "    needs: bangun\n"
                + "    runs-on: ubuntu-latest\n"
                + "    steps:\n"
                + "      - name: Tahap terbit (placeholder)\n"
                + "        run: echo \"Hasil build tersedia sebagai artefak di tahap bangun.\"\n";
    }

    /** 35.2 Varian bersamaan: Debug & Release paralel (matrix). */
    public static String workflowVarian() {
        return "name: Build Varian PLA\n"
                + "on:\n"
                + "  push:\n"
                + "    branches: [ \"main\", \"master\" ]\n"
                + "  workflow_dispatch:\n"
                + "jobs:\n"
                + "  bangun:\n"
                + "    runs-on: ubuntu-latest\n"
                + "    strategy:\n"
                + "      matrix:\n"
                + "        variant: [Debug, Release]\n"
                + "    steps:\n"
                + "      - uses: actions/checkout@v3\n"
                + "      - name: set up JDK 17\n"
                + "        uses: actions/setup-java@v3\n"
                + "        with:\n"
                + "          java-version: '17'\n"
                + "          distribution: 'temurin'\n"
                + "      - name: Build varian\n"
                + "        run: |\n"
                + "          chmod +x ./gradlew\n"
                + "          ./gradlew assemble${{ matrix.variant }}\n"
                + "      - name: Upload APK\n"
                + "        uses: actions/upload-artifact@v4\n"
                + "        with:\n"
                + "          name: APK-${{ matrix.variant }}\n"
                + "          path: app/build/outputs/apk/\n";
    }

    /** 35.3 Cache cerdas: cache Gradle disimpan antar build. */
    public static String workflowCache() {
        return "name: Build Cache PLA\n"
                + "on:\n"
                + "  push:\n"
                + "    branches: [ \"main\", \"master\" ]\n"
                + "  workflow_dispatch:\n"
                + "jobs:\n"
                + "  bangun:\n"
                + "    runs-on: ubuntu-latest\n"
                + "    steps:\n"
                + "      - uses: actions/checkout@v3\n"
                + "      - name: Cache Gradle\n"
                + "        uses: actions/cache@v3\n"
                + "        with:\n"
                + "          path: |\n"
                + "            ~/.gradle/caches\n"
                + "            ~/.gradle/wrapper\n"
                + "          key: gradle-${{ runner.os }}-${{ hashFiles('**/*.gradle*', '**/gradle-wrapper.properties') }}\n"
                + "          restore-keys: |\n"
                + "            gradle-${{ runner.os }}-\n"
                + "      - name: set up JDK 17\n"
                + "        uses: actions/setup-java@v3\n"
                + "        with:\n"
                + "          java-version: '17'\n"
                + "          distribution: 'temurin'\n"
                + "      - name: Build Release\n"
                + "        run: |\n"
                + "          chmod +x ./gradlew\n"
                + "          ./gradlew assembleRelease\n"
                + "      - name: Upload APK\n"
                + "        uses: actions/upload-artifact@v4\n"
                + "        with:\n"
                + "          name: APK-Release\n"
                + "          path: app/build/outputs/apk/\n";
    }

    /** 35.4 Pilih lingkungan: input lingkungan saat memicu manual. */
    public static String workflowLingkungan() {
        return "name: Build Lingkungan PLA\n"
                + "on:\n"
                + "  workflow_dispatch:\n"
                + "    inputs:\n"
                + "      lingkungan:\n"
                + "        description: 'Lingkungan build'\n"
                + "        required: true\n"
                + "        default: 'produksi'\n"
                + "        type: choice\n"
                + "        options: [pengembangan, pengujian, produksi]\n"
                + "jobs:\n"
                + "  bangun:\n"
                + "    runs-on: ubuntu-latest\n"
                + "    environment: ${{ inputs.lingkungan }}\n"
                + "    steps:\n"
                + "      - uses: actions/checkout@v3\n"
                + "      - name: set up JDK 17\n"
                + "        uses: actions/setup-java@v3\n"
                + "        with:\n"
                + "          java-version: '17'\n"
                + "          distribution: 'temurin'\n"
                + "      - name: Build untuk lingkungan terpilih\n"
                + "        run: |\n"
                + "          echo \"Lingkungan: ${{ inputs.lingkungan }}\"\n"
                + "          chmod +x ./gradlew\n"
                + "          ./gradlew assembleRelease\n"
                + "      - name: Upload APK\n"
                + "        uses: actions/upload-artifact@v4\n"
                + "        with:\n"
                + "          name: APK-${{ inputs.lingkungan }}\n"
                + "          path: app/build/outputs/apk/\n";
    }

    /** 35.5 Mode hemat: manual saja + cache + batalkan antrean lama. */
    public static String workflowHemat() {
        return "name: Build Hemat PLA\n"
                + "on:\n"
                + "  workflow_dispatch:\n"
                + "concurrency:\n"
                + "  group: build-hemat\n"
                + "  cancel-in-progress: true\n"
                + "jobs:\n"
                + "  bangun:\n"
                + "    runs-on: ubuntu-latest\n"
                + "    steps:\n"
                + "      - uses: actions/checkout@v3\n"
                + "      - name: Cache Gradle\n"
                + "        uses: actions/cache@v3\n"
                + "        with:\n"
                + "          path: |\n"
                + "            ~/.gradle/caches\n"
                + "            ~/.gradle/wrapper\n"
                + "          key: gradle-hemat-${{ runner.os }}\n"
                + "      - name: set up JDK 17\n"
                + "        uses: actions/setup-java@v3\n"
                + "        with:\n"
                + "          java-version: '17'\n"
                + "          distribution: 'temurin'\n"
                + "      - name: Build Release\n"
                + "        run: |\n"
                + "          chmod +x ./gradlew\n"
                + "          ./gradlew assembleRelease\n"
                + "      - name: Upload APK\n"
                + "        uses: actions/upload-artifact@v4\n"
                + "        with:\n"
                + "          name: APK-Hemat\n"
                + "          path: app/build/outputs/apk/\n";
    }

    /** Penjelasan sederhana log build persis lama (menu 8). */
    public static String jelaskanLog(String log) {
        String rendah = log == null ? "" : log.toLowerCase(Locale.US);
        String petunjuk = null;
        if (rendah.contains("compilation error") || rendah.contains("e: file:"))
            petunjuk = "Penjelasan sederhana: ada KESALAHAN DI KODE program sehingga build berhenti. Baris yang diawali 'e: file:' menunjukkan berkas dan baris yang salah.";
        else if (rendah.contains("could not resolve") || rendah.contains("failed to resolve"))
            petunjuk = "Penjelasan sederhana: ada PUSTAKA (dependency) yang gagal diunduh — biasanya internet server atau nama pustaka salah tulis di build.gradle.";
        else if (rendah.contains("aapt") || rendah.contains("resource linking failed"))
            petunjuk = "Penjelasan sederhana: ada masalah pada BERKAS TAMPILAN (layout/gambar) — nama berkas atau isi XML ada yang tidak cocok.";
        else if (rendah.contains("keystore") || rendah.contains("signing"))
            petunjuk = "Penjelasan sederhana: masalah pada TANDA TANGAN aplikasi (keystore) — periksa menu 10/11 dan Secrets.";
        else if (rendah.contains("success"))
            petunjuk = "Penjelasan sederhana: build terakhir BERHASIL. Hasilnya ada di menu 7 (Unduh APK terbaru).";
        return petunjuk == null ? "" : "📖 " + petunjuk;
    }

    /** Pusat Bantuan luring persis lama (menu 10 halaman utama). */
    public static String teksBantuan() {
        return "PUSAT BANTUAN PLA MANAJER — PEMBUAT APLIKASI\n"
                + "(Berfungsi tanpa internet)\n\n"
                + "MEMULAI\n"
                + "• Masukkan token GitHub (menu 3 di halaman repo / tombol token). Token tersimpan TERENKRIPSI di HP.\n"
                + "• Membuat token adalah SATU-SATUNYA langkah yang membuka situs web.\n\n"
                + "ALUR MEMBUAT APLIKASI\n"
                + "1. Buat repositori baru (menu 4) — pilih Template Profesional agar workflow + README langsung terpasang.\n"
                + "2. Buka repo → menu 4 memasang workflow build; pantau status + durasi di dialog menunggu.\n"
                + "3. Menu 7 mengunduh APK hasil dan bisa langsung dipasang (tanpa keluar aplikasi).\n"
                + "4. Menu 12/13 mengelola rilis: saluran Draf/Uji Coba/Stabil, isi rilis, unduh & ganti berkas.\n\n"
                + "MENU PROFESIONAL (35-37)\n"
                + "• Workflow bertahap/varian/cache/lingkungan/hemat (35).\n"
                + "• Bandingkan dua build (36).\n"
                + "• Laporan build, kesiapan rilis, versi otomatis, optimasi ukuran, arsip berlabel, draf luring, audit keamanan, cari teks, statistik, pengingat rilis, salin pengaturan, sunting kode langsung (37).\n\n"
                + "ASISTEN AI (38)\n"
                + "• Tanpa kunci API: memakai GitHub Models dengan token GitHub milikmu sendiri.\n"
                + "• Ada perintah ketik, perintah suara, obrolan, pemecah error, penulis rilis, pemeriksa kode, penerjemah.\n\n"
                + "BILA BUILD GAGAL\n"
                + "• Buka menu 8: log asli + penjelasan sederhana.\n"
                + "• Atau menu 38 → AI Pemecah Error Build.\n"
                + "• Jalankan ulang dari detail run (menu 5/6), batalkan dari tempat yang sama.\n\n"
                + "KEAMANAN\n"
                + "• Kunci proyek dengan PIN (menu 39).\n"
                + "• Rahasia build hanya berupa NAMA di aplikasi; nilainya tidak pernah terbaca.";
    }
}
