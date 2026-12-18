package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Uji terukur mesin mandiri. Dijalankan di CI sebelum build APK. */
public final class UjiMesin {
    static int lulus = 0;
    static void cek(boolean ok, String nama) {
        if (!ok) throw new AssertionError("GAGAL: " + nama);
        lulus++; System.out.println("LULUS " + nama);
    }
    static byte[] hexKeByte(String hex) {
        byte[] b = new byte[hex.length() / 2];
        for (int i = 0; i < b.length; i++)
            b[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        return b;
    }
    static String byteKeHex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }
    static byte[] gabungUji(byte[] a, byte[] b) {
        byte[] hasil = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, hasil, a.length, b.length);
        return hasil;
    }
    static float[] nada(int fs, double f, double detik, double amp) {
        int n = (int) (fs * detik);
        float[] o = new float[n * 2];
        for (int i = 0; i < n; i++) {
            float v = (float) (amp * Math.sin(2 * Math.PI * f * i / fs));
            o[i * 2] = v; o[i * 2 + 1] = v;
        }
        return o;
    }
    public static void main(String[] args) throws Exception {
        System.setProperty("java.net.preferIPv4Stack", "true");
        Locale.setDefault(Locale.US); // format desimal titik di uji ukuran
        int fs = 44100;
        float[] bass = nada(fs, 60, 1, 0.5);
        float[] tinggi = nada(fs, 8000, 1, 0.5);

        // Volume
        cek(Math.abs(MesinAudio.rms(MesinAudio.volume(bass, 6)) / MesinAudio.rms(bass) - 2) < 0.05,
                "volume +6dB dua kali");
        // EQ: pita rendah naik, wilayah tinggi tidak ikut
        double[] eq = {12, 0, 0, 0, 0};
        double naikBass = MesinAudio.energiFrek(MesinAudio.equalizer(bass, fs, eq), fs, 60)
                / MesinAudio.energiFrek(bass, fs, 60);
        double ikutTinggi = MesinAudio.energiFrek(MesinAudio.equalizer(tinggi, fs, eq), fs, 8000)
                / MesinAudio.energiFrek(tinggi, fs, 8000);
        cek(naikBass > 1.8, "EQ 60Hz +12 naik terukur " + naikBass);
        cek(ikutTinggi < 1.3, "EQ rendah tidak mengangkat tinggi " + ikutTinggi);
        // Bass boost
        cek(MesinAudio.rms(MesinAudio.bassBoost(bass, fs, 12)) > MesinAudio.rms(bass) * 1.8,
                "bass boost naik");
        // Crossover: semua nol datar; 1W volume naik hanya bass
        double[] f0 = {0,0,0,0}, v0 = {0,0,0,0};
        cek(Arrays.equals(MesinAudio.crossover(bass, fs, f0, v0), bass), "crossover nol datar persis");
        double[] v1 = {100,0,0,0};
        double[] f1 = {100,0,0,0};
        double xoBass = MesinAudio.energiFrek(MesinAudio.crossover(bass, fs, f1, v1), fs, 60)
                / MesinAudio.energiFrek(bass, fs, 60);
        double xoTinggi = MesinAudio.energiFrek(MesinAudio.crossover(tinggi, fs, f1, v1), fs, 8000)
                / MesinAudio.energiFrek(tinggi, fs, 8000);
        cek(xoBass > 1.6, "crossover 1W mengangkat bass " + xoBass);
        cek(xoTinggi < 1.2, "crossover 1W tidak mengangkat tinggi " + xoTinggi);
        cek(Math.abs(MesinAudio.xoFrekuensi(0, 0) - 20) < 0.01
                && Math.abs(MesinAudio.xoFrekuensi(0, 100) - 120) < 0.01
                && Math.abs(MesinAudio.xoFrekuensi(3, 100) - 20000) < 1,
                "rentang crossover 1W 20-120 4W s.d. 20000");
        // EQ 16 pita: nol datar persis, pita 60 Hz naik sendiri
        cek(MesinAudio.EQ16_FREK.length == 16
                && MesinAudio.EQ16_FREK[0] == 31
                && MesinAudio.EQ16_FREK[15] == 12000,
                "EQ16 16 pita 31 sampai 12000 Hz");
        cek(Arrays.equals(MesinAudio.equalizer16(bass, fs, new double[16]), bass),
                "EQ16 semua nol datar persis");
        double[] eq16 = new double[16];
        eq16[2] = 15; // pita 60 Hz
        double naik16 = MesinAudio.energiFrek(
                MesinAudio.equalizer16(bass, fs, eq16), fs, 60)
                / MesinAudio.energiFrek(bass, fs, 60);
        double ikut16 = MesinAudio.energiFrek(
                MesinAudio.equalizer16(tinggi, fs, eq16), fs, 8000)
                / MesinAudio.energiFrek(tinggi, fs, 8000);
        cek(naik16 > 2, "EQ16 pita 60Hz +15 naik terukur " + naik16);
        cek(ikut16 < 1.3, "EQ16 pita rendah tidak mengangkat tinggi " + ikut16);
        // Crossover EDITOR: 4W 1000-16000, nol datar, 1W hanya bass
        cek(MesinAudio.xoHzEditor(0, 0) == 20
                && MesinAudio.xoHzEditor(0, 100) == 120
                && MesinAudio.xoHzEditor(3, 0) == 1000
                && MesinAudio.xoHzEditor(3, 100) == 16000,
                "rentang crossover editor 1W 20-120 4W 1000-16000");
        cek(Arrays.equals(MesinAudio.crossoverEditor(bass, fs, f0, v0), bass),
                "crossover editor semua nol datar persis");
        double xoEdBass = MesinAudio.energiFrek(
                MesinAudio.crossoverEditor(bass, fs, f1, v1), fs, 60)
                / MesinAudio.energiFrek(bass, fs, 60);
        double xoEdTinggi = MesinAudio.energiFrek(
                MesinAudio.crossoverEditor(tinggi, fs, f1, v1), fs, 8000)
                / MesinAudio.energiFrek(tinggi, fs, 8000);
        cek(xoEdBass > 1.6, "crossover editor 1W mengangkat bass " + xoEdBass);
        cek(xoEdTinggi < 1.2,
                "crossover editor 1W tidak mengangkat tinggi " + xoEdTinggi);
        // Loudness BS.1770: LUFS, LRA, true peak; senyap -70
        double[] loud = MesinAudio.ukurLoudness(bass, fs);
        cek(loud[0] > -25 && loud[0] < -5,
                "loudness nada 60Hz amp 0,5 LUFS wajar " + loud[0]);
        cek(loud[1] >= 0 && loud[1] < 3, "LRA nada tetap kecil " + loud[1]);
        cek(Math.abs(loud[2] + 6.02) < 1,
                "true peak amp 0,5 dekat -6 dBFS " + loud[2]);
        double[] senyap = MesinAudio.ukurLoudness(new float[fs * 2], fs);
        cek(senyap[0] == -70 && senyap[2] == -70,
                "loudness senyap -70 LUFS dan -70 dBTP");
        float[] normLufs = MesinAudio.normalisasiLufs(bass, fs, -14, -1);
        double lufsSesudah = MesinAudio.ukurLoudness(normLufs, fs)[0];
        cek(Math.abs(lufsSesudah + 14) < 1.5,
                "normalisasi LUFS mendekati -14: " + lufsSesudah);
        cek(MesinAudio.puncak(normLufs) <= Math.pow(10, -1 / 20.0) + 0.02,
                "normalisasi LUFS langit -1 dBTP");
        // Gema: ada ekor sesudah bunyi berhenti
        float[] pendek = nada(fs, 440, 0.1, 0.5);
        float[] panjang = Arrays.copyOf(pendek, fs * 2);
        float[] bergema = MesinAudio.gema(panjang, fs, 200, 0.5, 0.6);
        double ekor = 0; for (int i = fs; i < bergema.length; i++) ekor = Math.max(ekor, Math.abs(bergema[i]));
        cek(ekor > 0.05, "gema menghasilkan ekor " + ekor);
        // Pitch naik oktaf: energi pindah 440 -> 880
        float[] a440 = nada(fs, 440, 1, 0.5);
        float[] naik = MesinAudio.pitch(a440, fs, 12);
        cek(MesinAudio.energiFrek(naik, fs, 880) > MesinAudio.energiFrek(naik, fs, 440),
                "pitch +12 semitone pindah ke 880Hz");
        cek(naik.length == a440.length, "pitch durasi tetap");
        // Tempo 200% separuh durasi
        cek(Math.abs(MesinAudio.tempo(a440, fs, 200).length - a440.length / 2) < 4096,
                "tempo 200 persen separuh durasi");
        // Potong + gabung
        cek(MesinAudio.potong(a440, fs, 0.25, 0.75).length == fs, "potong 0,5 detik persis");
        cek(MesinAudio.gabung(a440, a440).length == a440.length * 2, "gabung dua kali");
        // Mastering: RMS target dan langit-langit
        float[] mast = MesinAudio.mastering(bass, -14, -1);
        double rmsDb = 20 * Math.log10(MesinAudio.rms(mast));
        cek(Math.abs(rmsDb + 14) < 2.5, "mastering RMS dekat -14dB: " + rmsDb);
        cek(MesinAudio.puncak(mast) <= Math.pow(10, -1 / 20.0) + 0.01, "mastering langit-langit -1dB");
        // Robot mengubah bunyi
        cek(!Arrays.equals(MesinAudio.robot(a440, fs, 50), a440), "robot mengubah bunyi");
        // WAV bolak-balik 16/24/float
        for (int bit : new int[]{16, 24, 32}) {
            byte[] w = MesinBerkas.tulisWav(a440, fs, bit);
            MesinBerkas.Wav baca = MesinBerkas.bacaWav(w);
            cek(baca.fs == fs && Math.abs(MesinAudio.rms(baca.pcm) - MesinAudio.rms(a440)) < 0.01,
                    "WAV " + bit + "bit bolak-balik ukuran " + w.length);
        }
        // PDF tulis + ekstrak
        byte[] pdf = MesinBerkas.teksKePdf("Judul Uji", "Baris pertama isi dokumen.\nBaris kedua.");
        cek(new String(pdf, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-") && pdf.length > 500,
                "PDF tertulis " + pdf.length + " byte");
        String teksPdf = MesinBerkas.ekstrakTeksPdf(pdf);
        cek(teksPdf.contains("Baris pertama"), "teks PDF terbaca kembali");
        // ZIP bolak-balik + anti zip-slip
        Path tmp = Files.createTempDirectory("uji-pla");
        Path folder = tmp.resolve("isi"); Files.createDirectories(folder);
        Files.write(folder.resolve("a.txt"), "halo pla".getBytes(StandardCharsets.UTF_8));
        File zip = tmp.resolve("uji.zip").toFile();
        MesinBerkas.kompresZip(folder.toFile(), zip);
        Path keluar = tmp.resolve("keluar"); Files.createDirectories(keluar);
        int n = MesinBerkas.ekstrakZip(zip, keluar.toFile());
        cek(n == 1 && new String(Files.readAllBytes(keluar.resolve("isi/a.txt")),
                StandardCharsets.UTF_8).equals("halo pla"), "ZIP kompres ekstrak bolak-balik");
        // Foto piksel
        int[] px = new int[100];
        Arrays.fill(px, 0xFF646464);
        int[] cerah = MesinBerkas.terangKontras(px, 50, 1.0);
        cek(((cerah[0] >> 16) & 0xFF) == 150, "foto terang +50");
        cek(MesinBerkas.putar90(px, 10, 10).length == 100, "foto putar 90");
        cek(MesinBerkas.potongTengah(px, 10, 10, 50).length == 25, "foto potong tengah 50 persen");
        cek(MesinBerkas.ubahUkuran(px, 10, 10, 5, 5).length == 25, "foto ubah ukuran");
        // MP3 encoder sendiri: header, bitrate, durasi, ukuran berisi
        byte[] mp3 = MesinMp3.enkode(a440, fs, 192);
        MesinMp3.Info infoMp3 = MesinMp3.periksa(mp3);
        cek(mp3.length > 20000 && infoMp3.kbps == 192 && infoMp3.fs == fs
                && Math.abs(infoMp3.detik - 1.0) < 0.05,
                "MP3 192kbps tertulis " + mp3.length + " byte durasi " + infoMp3.detik);
        byte[] mp3kecil = MesinMp3.enkode(a440, fs, 128);
        cek(mp3kecil.length < mp3.length, "MP3 128kbps lebih kecil dari 192kbps");
        cek(infoMp3.layer == 3, "MP3 Layer III bukan Layer I");
        // FLAC mandiri 16/24-bit: marker, STREAMINFO, ukuran berisi
        for (int bit : new int[]{16, 24}) {
            byte[] fl = MesinFlac.enkodeFlac(a440, fs, bit);
            cek(fl.length > 1000 && fl[0] == 'f' && fl[1] == 'L' && fl[2] == 'a' && fl[3] == 'C',
                    "FLAC " + bit + "bit tertulis " + fl.length + " byte");
        }
        // FLAC tingkat kompresi 0-12 (Mutu Keluaran x 12 / 100):
        // tingkat tinggi tidak lebih besar, di luar rentang dijepit.
        byte[] flac0 = MesinFlac.enkodeFlac(a440, fs, 16, 0);
        byte[] flac12 = MesinFlac.enkodeFlac(a440, fs, 16, 12);
        cek(flac0[0] == 'f' && flac12[0] == 'f' && flac12.length <= flac0.length,
                "FLAC tingkat 12 tidak lebih besar dari tingkat 0: "
                        + flac12.length + " <= " + flac0.length);
        cek(Arrays.equals(MesinFlac.enkodeFlac(a440, fs, 16, -5), flac0)
                && Arrays.equals(MesinFlac.enkodeFlac(a440, fs, 16, 99), flac12),
                "FLAC tingkat di luar 0-12 dijepit");
        // AIFF mandiri 8/16/24/32/float: FORM/AIFF(AIFC), ukuran berisi
        for (int bit : new int[]{8, 16, 24, 32, -32, -64}) {
            byte[] ai = MesinFlac.enkodeAiff(a440, fs, bit);
            String kepala = new String(ai, 0, 4, StandardCharsets.US_ASCII);
            cek(ai.length > 1000 && kepala.equals("FORM"),
                    "AIFF bit " + bit + " tertulis " + ai.length + " byte");
        }
        // Muxer Ogg/Opus mandiri: OpusHead terbaca, halaman OggS, CRC ada
        java.util.List<byte[]> paketUji = new java.util.ArrayList<>();
        paketUji.add(new byte[300]);
        paketUji.add(new byte[120]);
        byte[] ogg = MesinOgg.bungkusOpus(paketUji, 48000, 2, 960);
        String oggTeks = new String(ogg, StandardCharsets.ISO_8859_1);
        cek(ogg.length > 500 && oggTeks.startsWith("OggS") && oggTeks.contains("OpusHead")
                && oggTeks.contains("OpusTags"), "Ogg Opus tertulis " + ogg.length + " byte");
        // Resample untuk MP3
        cek(Math.abs(MesinAudio.resample(a440, fs, 48000).length - 48000 * 2) < 4,
                "resample 44100 ke 48000");
        // TXT ke PDF berwatermark + gabung + kata sandi
        MesinPdf.Opsi opsiPdf = new MesinPdf.Opsi();
        opsiPdf.tandaAir = "PIJAT LUTFI ANWAR";
        opsiPdf.nomorHalaman = true;
        opsiPdf.penulis = "Lutfi Anwar";
        byte[] pdfWm = MesinPdf.buatPdfSatu("Daftar Harga", "Pijat satu jam enam puluh ribu.", opsiPdf);
        String mentahPdf = new String(pdfWm, StandardCharsets.ISO_8859_1);
        cek(mentahPdf.contains("(PIJAT LUTFI ANWAR) Tj"), "tanda air diagonal tertulis");
        cek(mentahPdf.contains("(Halaman 1 dari 1)"), "footer Halaman X dari Y");
        cek(mentahPdf.contains("Lutfi Anwar"), "metadata penulis tertulis");
        java.util.List<MesinPdf.Dokumen> duaDok = java.util.Arrays.asList(
                new MesinPdf.Dokumen("Satu", "Isi dokumen satu."),
                new MesinPdf.Dokumen("Dua", "Isi dokumen dua."));
        cek(MesinPdf.hitungHalaman(duaDok, opsiPdf) == 2, "gabung dua dokumen dua halaman");
        MesinPdf.Opsi opsiSandi = new MesinPdf.Opsi();
        opsiSandi.kataSandi = "rahasia123";
        byte[] pdfSandi = MesinPdf.buatPdfSatu("Rahasia", "Isi rahasia.", opsiSandi);
        String mentahSandi = new String(pdfSandi, StandardCharsets.ISO_8859_1);
        cek(mentahSandi.contains("/Encrypt") && !mentahSandi.contains("Isi rahasia"),
                "PDF kata sandi terenkripsi, isi tidak terbaca mentah");
        cek(mentahSandi.contains("/V 4 /R 4 /Length 128")
                && mentahSandi.contains("/CFM /AESV2"),
                "PDF kata sandi Standard V4 R4 AES-128 AESV2");
        // Legal/F4 persis lama 612x936; A4 595,28x841,89
        MesinPdf.Opsi opsiLegal = new MesinPdf.Opsi();
        opsiLegal.ukuranKertas = "Legal";
        String mentahLegal = new String(
                MesinPdf.buatPdfSatu("Legal", "Isi legal.", opsiLegal),
                StandardCharsets.ISO_8859_1);
        cek(mentahLegal.contains("/MediaBox [0 0 612 936]"),
                "kertas Legal MediaBox 612x936");
        cek(new String(pdfWm, StandardCharsets.ISO_8859_1)
                .contains("/MediaBox [0 0 595.28 841.89]"),
                "kertas A4 MediaBox 595.28x841.89");
        // Kepala gabungan: judul dokumen + kepala tiap bagian,
        // tiap bagian halaman baru, ekstrak per halaman terpisah.
        MesinPdf.Opsi opsiGabung = new MesinPdf.Opsi();
        opsiGabung.judulKepala = true;
        opsiGabung.kepalaBagian = true;
        opsiGabung.judulDokumen = "Gabungan Uji";
        java.util.List<MesinPdf.Dokumen> bagian = java.util.Arrays.asList(
                new MesinPdf.Dokumen("Bagian Satu", "Isi bagian pertama."),
                new MesinPdf.Dokumen("Bagian Dua", "Isi bagian kedua."));
        byte[] pdfGabung = MesinPdf.buatPdf(bagian, opsiGabung);
        cek(MesinPdf.hitungHalaman(bagian, opsiGabung) == 2
                && MesinBerkas.jumlahHalamanPdf(pdfGabung) == 2,
                "gabungan kepala bagian dua halaman");
        java.util.List<String> perHalaman =
                MesinBerkas.ekstrakTeksPdfPerHalaman(pdfGabung);
        cek(perHalaman.size() == 2
                && perHalaman.get(0).contains("Gabungan Uji")
                && perHalaman.get(0).contains("Bagian Satu")
                && perHalaman.get(0).contains("Isi bagian pertama")
                && !perHalaman.get(0).contains("Bagian Dua")
                && perHalaman.get(1).contains("Bagian Dua")
                && perHalaman.get(1).contains("Isi bagian kedua")
                && !perHalaman.get(1).contains("Bagian Satu"),
                "ekstrak per halaman gabungan terpisah: " + perHalaman);
        // Tanpa kepala: judul tidak dicetak sebagai isi.
        String tanpaKepala = MesinBerkas.ekstrakTeksPdf(
                MesinPdf.buatPdfSatu("Judul Sembunyi", "Isi saja.",
                        new MesinPdf.Opsi()));
        cek(tanpaKepala.contains("Isi saja")
                && !tanpaKepala.contains("Judul Sembunyi"),
                "tanpa judulKepala judul tidak dicetak");
        // Dekripsi AES-128 MesinBerkas: sandi benar membuka, salah ditolak.
        cek(MesinBerkas.pdfTerkunci(pdfSandi), "PDF sandi terdeteksi terkunci");
        byte[] pdfTerbuka = MesinBerkas.dekripsiPdf(pdfSandi, "rahasia123");
        cek(!MesinBerkas.pdfTerkunci(pdfTerbuka)
                && MesinBerkas.ekstrakTeksPdf(pdfTerbuka).contains("Isi rahasia"),
                "dekripsi sandi benar membuka isi");
        cek(MesinBerkas.ekstrakTeksPdf(pdfSandi, "rahasia123")
                .contains("Isi rahasia")
                && MesinBerkas.jumlahHalamanPdf(pdfSandi, "rahasia123") == 1,
                "ekstrak langsung dengan sandi benar");
        java.util.List<String> halamanSandi =
                MesinBerkas.ekstrakTeksPdfPerHalaman(pdfSandi, "rahasia123");
        cek(halamanSandi.size() == 1
                && halamanSandi.get(0).contains("Isi rahasia"),
                "ekstrak per halaman dengan sandi benar");
        boolean sandiSalahDitolak = false;
        try {
            MesinBerkas.dekripsiPdf(pdfSandi, "salah123");
        } catch (MesinBerkas.SandiSalahException e) {
            sandiSalahDitolak = true;
        }
        cek(sandiSalahDitolak, "dekripsi sandi salah SandiSalahException");
        cek(MesinBerkas.jumlahHalamanPdf(pdfSandi, "salah123") == 0
                && MesinBerkas.ekstrakTeksPdf(pdfSandi).isEmpty(),
                "sandi salah/kosong tidak membocorkan isi");
        // Pemisah suara: peta rute satu aplikasi satu kelompok, bt+wired sekaligus
        MesinRute rute = new MesinRute();
        rute.tetapkan(10001, MesinRute.SPEAKER);
        rute.tetapkan(10002, MesinRute.HEADSET);
        rute.tetapkan(10001, MesinRute.HEADSET);
        String teksPeta = rute.keTeksPeta();
        cek(teksPeta.contains("bt:10001") && teksPeta.contains("wired:10001")
                && !teksPeta.contains("speaker:10001"),
                "peta rute konflik pindah kelompok, bt dan wired sekaligus");
        MesinRute ruteBaca = MesinRute.parsePeta(teksPeta);
        cek(ruteBaca.jumlah() == 2 && MesinRute.HEADSET.equals(ruteBaca.kelompok(10002)),
                "peta rute bolak-balik");
        // Pembuat aplikasi: template proyek, workflow, PIN (API baru)
        cek(MesinProyek.TEMPLATE_ANDROID.contains("app/build.gradle.kts")
                && MesinProyek.TEMPLATE_ANDROID.contains("AndroidManifest.xml")
                && MesinProyek.TEMPLATE_WEB.contains("index.html")
                && MesinProyek.TEMPLATE_PYTHON.contains("src/main.py")
                && !MesinProyek.TEMPLATE_ANDROID.equals(MesinProyek.TEMPLATE_WEB),
                "template Android/Web/Python persis lama");
        cek(MesinProyek.workflowBangun().contains("assembleRelease")
                && MesinProyek.workflowBangun().contains("secrets.KEYSTORE_BASE64"),
                "workflow bangun assembleRelease + secrets tanda tangan");
        cek(MesinProyek.workflowBertahap().contains("needs: periksa")
                && MesinProyek.workflowBertahap().contains("assembleRelease"),
                "workflow bertahap periksa lalu bangun");
        cek(MesinProyek.workflowVarian().contains("variant: [Debug, Release]")
                && MesinProyek.workflowVarian().contains("assemble${{ matrix.variant }}"),
                "workflow varian matrix Debug Release");
        cek(MesinProyek.workflowCache().contains("actions/cache")
                && MesinProyek.workflowCache().contains("assembleRelease"),
                "workflow cache Gradle");
        cek(MesinProyek.workflowLingkungan().contains("inputs.lingkungan")
                && MesinProyek.workflowLingkungan()
                        .contains("options: [pengembangan, pengujian, produksi]"),
                "workflow lingkungan pilihan produksi");
        cek(MesinProyek.workflowHemat().contains("cancel-in-progress: true")
                && !MesinProyek.workflowHemat().contains("push:"),
                "workflow hemat manual saja batalkan antrean lama");
        String hashPin = MesinProyek.hashPin("123456");
        cek(hashPin.length() == 64 && hashPin.matches("[0-9a-f]{64}")
                && hashPin.equals(MesinProyek.hashPin("123456"))
                && !hashPin.equals(MesinProyek.hashPin("654321"))
                && MesinProyek.hashPin(null).equals(MesinProyek.hashPin("")),
                "hash PIN satu argumen SHA-256 stabil dan beda per PIN");
        cek(MesinProyek.jelaskanLog("Compilation error e: file: Main.kt")
                .contains("KESALAHAN DI KODE")
                && MesinProyek.jelaskanLog("BUILD SUCCESS").contains("BERHASIL")
                && MesinProyek.jelaskanLog("log asing").isEmpty()
                && MesinProyek.teksBantuan().contains("PUSAT BANTUAN"),
                "penjelasan log dan teks bantuan persis lama");

        // X25519 vektor RFC 7748
        byte[] xSkalar = hexKeByte("a546e36bf0527c9d3b16154b82465edd62144c0ac1fc5a18506a2244ba449ac4");
        byte[] xU = hexKeByte("e6db6867583030db3594c1a424b15f7c726624ec26b3353b10a903a6d0ab1c4c");
        cek(byteKeHex(MesinTls.x25519(xSkalar, xU)).equals(
                        "c3da55379de9c6908e94ea4df28d084f32eccf03491c71f754b4075577a28552"),
                "X25519 cocok vektor RFC 7748");
        // HKDF-SHA256 vektor RFC 5869 kasus 1
        byte[] ikm = new byte[22];
        Arrays.fill(ikm, (byte) 0x0b);
        byte[] okm = MesinSpake2.hkdfSha256(ikm,
                hexKeByte("000102030405060708090a0b0c"),
                hexKeByte("f0f1f2f3f4f5f6f7f8f9"), 42);
        cek(byteKeHex(okm).equals(
                "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865"),
                "HKDF-SHA256 cocok vektor RFC 5869");
        // SPAKE2: titik buta orde prima, Alice dan Bob kunci sama
        // Titik M/N adbd punya komponen kofaktor; sesudah dikali kofaktor
        // 8 hasilnya orde prima (kunci efemeral di-clamp kelipatan 8).
        cek(MesinSpake2.sama(MesinSpake2.kali(
                        MesinSpake2.kali(MesinSpake2.TITIK_M, java.math.BigInteger.valueOf(8)),
                        MesinSpake2.ORDE), MesinSpake2.identitas())
                && MesinSpake2.sama(MesinSpake2.kali(
                        MesinSpake2.kali(MesinSpake2.TITIK_N, java.math.BigInteger.valueOf(8)),
                        MesinSpake2.ORDE), MesinSpake2.identitas()),
                "titik M dan N SPAKE2 di kurva, kofaktor terbunuh");
        byte[] namaAlice = "adb pair client\0".getBytes(StandardCharsets.UTF_8);
        byte[] namaBob = "adb pair server\0".getBytes(StandardCharsets.UTF_8);
        byte[] kataSandi = gabungUji("123456".getBytes(StandardCharsets.UTF_8), new byte[64]);
        MesinSpake2.Konteks alice = new MesinSpake2.Konteks(true, namaAlice, namaBob, kataSandi);
        MesinSpake2.Konteks bob = new MesinSpake2.Konteks(false, namaAlice, namaBob, kataSandi);
        byte[] pesanAlice = alice.buatPesan();
        byte[] pesanBob = bob.buatPesan();
        cek(pesanAlice.length == 32 && pesanBob.length == 32, "pesan SPAKE2 32 byte");
        byte[] kunciAlice = alice.prosesPesan(pesanBob);
        byte[] kunciBob = bob.prosesPesan(pesanAlice);
        cek(Arrays.equals(kunciAlice, kunciBob), "SPAKE2 Alice Bob kunci sesi sama");
        byte[] peerAlice = MesinSpake2.buatPeerInfo(0,
                "KUNCI-PUBLIK-UJI pla@mandiri\0".getBytes(StandardCharsets.UTF_8));
        byte[] sandiPeer = alice.enkripsi(peerAlice);
        cek(sandiPeer.length == 8192 + 16, "PeerInfo terenkripsi 8192+tag");
        cek(Arrays.equals(bob.dekripsi(sandiPeer), peerAlice),
                "PeerInfo Alice terbaca Bob");
        byte[] peerBob = MesinSpake2.buatPeerInfo(0,
                "GUID-PERANGKAT-UJI".getBytes(StandardCharsets.UTF_8));
        cek(Arrays.equals(alice.dekripsi(bob.enkripsi(peerBob)), peerBob),
                "PeerInfo Bob terbaca Alice");
        // Kode salah: kunci beda dan dekripsi PeerInfo gagal
        MesinSpake2.Konteks aliceSalah = new MesinSpake2.Konteks(true, namaAlice, namaBob,
                gabungUji("654321".getBytes(StandardCharsets.UTF_8), new byte[64]));
        MesinSpake2.Konteks bob2 = new MesinSpake2.Konteks(false, namaAlice, namaBob, kataSandi);
        byte[] pesanSalah = aliceSalah.buatPesan();
        byte[] pesanBob2 = bob2.buatPesan();
        aliceSalah.prosesPesan(pesanBob2);
        bob2.prosesPesan(pesanSalah);
        boolean dekripsiGagal = false;
        try {
            bob2.dekripsi(aliceSalah.enkripsi(peerAlice));
        } catch (Exception e) {
            dekripsiGagal = true;
        }
        cek(dekripsiGagal, "kode pairing salah dekripsi PeerInfo gagal");
        // Sertifikat tanda tangan sendiri terbaca CertificateFactory
        java.security.KeyPairGenerator genRsa = java.security.KeyPairGenerator.getInstance("RSA");
        genRsa.initialize(2048);
        java.security.KeyPair kunciKlien = genRsa.generateKeyPair();
        java.security.KeyPair kunciServer = genRsa.generateKeyPair();
        byte[] sertKlien = MesinTls.buatSertifikatSendiri(kunciKlien, "pla@mandiri");
        byte[] sertServer = MesinTls.buatSertifikatSendiri(kunciServer, "adbd-uji");
        java.security.cert.Certificate sertBaca = java.security.cert.CertificateFactory
                .getInstance("X.509").generateCertificate(new ByteArrayInputStream(sertKlien));
        cek(sertBaca.getPublicKey().equals(kunciKlien.getPublic()),
                "sertifikat sendiri terbaca, kunci publik cocok");
        // Jabat tangan TLS 1.3 melawan server Java, sertifikat klien diminta
        String[] hasilServer = new String[1];
        Exception[] galatServer = new Exception[1];
        java.net.ServerSocket soketServer = new java.net.ServerSocket(0, 50,
                java.net.InetAddress.getByName("127.0.0.1"));
        Thread utasServer = new Thread(() -> {
            try {
                java.security.KeyStore ks = java.security.KeyStore.getInstance("PKCS12");
                ks.load(null, null);
                java.security.cert.Certificate sertSrv = java.security.cert.CertificateFactory
                        .getInstance("X.509")
                        .generateCertificate(new ByteArrayInputStream(sertServer));
                ks.setKeyEntry("server", kunciServer.getPrivate(), "uji".toCharArray(),
                        new java.security.cert.Certificate[]{sertSrv});
                javax.net.ssl.KeyManagerFactory kmf = javax.net.ssl.KeyManagerFactory
                        .getInstance(javax.net.ssl.KeyManagerFactory.getDefaultAlgorithm());
                kmf.init(ks, "uji".toCharArray());
                javax.net.ssl.SSLContext konteks = javax.net.ssl.SSLContext.getInstance("TLSv1.3");
                konteks.init(kmf.getKeyManagers(),
                        new javax.net.ssl.TrustManager[]{new javax.net.ssl.X509TrustManager() {
                            public void checkClientTrusted(
                                    java.security.cert.X509Certificate[] c, String a) { }
                            public void checkServerTrusted(
                                    java.security.cert.X509Certificate[] c, String a) { }
                            public java.security.cert.X509Certificate[] getAcceptedIssuers() {
                                return new java.security.cert.X509Certificate[0];
                            }
                        }}, null);
                javax.net.ssl.SSLSocket ss = (javax.net.ssl.SSLSocket)
                        konteks.getSocketFactory().createSocket(soketServer.accept(),
                                "127.0.0.1", soketServer.getLocalPort(), true);
                ss.setUseClientMode(false);
                ss.setNeedClientAuth(true);
                ss.startHandshake();
                byte[] buf = new byte[64];
                int nSrv = ss.getInputStream().read(buf);
                hasilServer[0] = new String(buf, 0, nSrv, StandardCharsets.UTF_8);
                ss.getOutputStream().write("BALASAN-UJI".getBytes(StandardCharsets.UTF_8));
                ss.getOutputStream().flush();
                Thread.sleep(300);
                ss.close();
            } catch (Exception e) {
                galatServer[0] = e;
            }
        });
        utasServer.start();
        java.net.Socket soketKlien = new java.net.Socket("127.0.0.1",
                soketServer.getLocalPort());
        soketKlien.setSoTimeout(10000);
        MesinTls.Sambungan tls = MesinTls.sambung(soketKlien, kunciKlien, sertKlien);
        cek(Arrays.equals(tls.sertifikatServer, sertServer),
                "TLS sertifikat server diterima persis");
        byte[] material = tls.eksporMaterial("adb-label\0".getBytes(StandardCharsets.UTF_8), 64);
        cek(material.length == 64, "material ekspor TLS 64 byte");
        tls.keluar.write("HALO-UJI".getBytes(StandardCharsets.UTF_8));
        tls.keluar.flush();
        byte[] balasan = new byte[64];
        int nBalas = tls.masuk.read(balasan);
        cek(new String(balasan, 0, nBalas, StandardCharsets.UTF_8).equals("BALASAN-UJI"),
                "TLS data aplikasi bolak-balik");
        utasServer.join(10000);
        soketServer.close();
        soketKlien.close();
        cek(galatServer[0] == null && "HALO-UJI".equals(hasilServer[0]),
                "server TLS menerima data dan sertifikat klien"
                        + (galatServer[0] != null ? ": " + galatServer[0] : ""));

        // --- Penyimpanan persis lama: nominal, desimal koma, SD removable ---
        cek(MesinPenyimpanan.formatUkuran(64_000_000_000L).equals("64 GB"),
                "format 64 GB desimal");
        cek(MesinPenyimpanan.formatUkuran(50_800_000_000L).equals("50,8 GB"),
                "format koma desimal 50,8 GB");
        cek(MesinPenyimpanan.formatUkuran(811_000_000L).equals("811 MB"),
                "format 811 MB");
        // HP 64 GB: total asli 68,7 GB desimal, bebas 13,2 GB -> 50,8 / 64
        cek(MesinPenyimpanan.infoInternalNominal(68_719_476_736L, 13_200_000_000L)
                        .equals("50,8 GB / 64 GB"),
                "memori internal nominal 64 GB persis lama: "
                        + MesinPenyimpanan.infoInternalNominal(68_719_476_736L, 13_200_000_000L));
        cek(MesinPenyimpanan.infoInternalNominal(137_438_953_472L, 20_000_000_000L)
                        .equals("108 GB / 128 GB"),
                "memori internal nominal 128 GB");
        cek(MesinPenyimpanan.infoAsli(127_000_000_000L, 6_000_000_000L)
                        .equals("121 GB / 127 GB"),
                "kartu SD total asli 121/127 GB persis lama");
        java.util.List<MesinPenyimpanan.Volume> vols = java.util.Arrays.asList(
                new MesinPenyimpanan.Volume(false, "mounted", "/storage/emulated/0"),
                new MesinPenyimpanan.Volume(true, "unmounted", "/storage/1234-ABCD"),
                new MesinPenyimpanan.Volume(true, "mounted", "/storage/1234-ABCD"));
        cek("/storage/1234-ABCD".equals(MesinPenyimpanan.pilihAkarSd(vols)),
                "SD dipilih dari volume removable terpasang, bukan emulated");
        cek(MesinPenyimpanan.pilihAkarSd(java.util.Collections.singletonList(
                new MesinPenyimpanan.Volume(false, "mounted", "/storage/emulated/0"))) == null,
                "tanpa SD removable hasilnya null");
        cek("/storage/1234-ABCD".equals(MesinPenyimpanan.akarSdDariFolderEksternal(
                new String[]{"/storage/emulated/0/Android/data/x/files",
                        "/storage/1234-ABCD/Android/data/x/files"})),
                "cadangan SD dari folder eksternal kedua");
        cek(MesinPenyimpanan.jalurAplikasiDikecualikan("/storage/emulated/0/Android/data/a/b.mp3")
                && !MesinPenyimpanan.jalurAplikasiDikecualikan("/storage/emulated/0/Musik/b.mp3"),
                "Android/data dikecualikan dari hitungan");
        cek(MesinPenyimpanan.barisTersembunyi(".lagu.mp3", null, null)
                && MesinPenyimpanan.barisTersembunyi("lagu.mp3", ".hidden/", null)
                && !MesinPenyimpanan.barisTersembunyi("lagu.mp3", "Musik/", "/storage/emulated/0/Musik/lagu.mp3"),
                "saringan berkas titik dua lapis");

        cek(MesinPenyimpanan.formatUkuran1024(512).equals("512 B")
                && MesinPenyimpanan.formatUkuran1024(1024).equals("1.0 KB")
                && MesinPenyimpanan.formatUkuran1024(1536).equals("1.5 KB")
                && MesinPenyimpanan.formatUkuran1024(1048576).equals("1.0 MB")
                && MesinPenyimpanan.formatUkuran1024(1073741824L).equals("1.0 GB"),
                "format ukuran daftar basis 1024 persis lama");
        cek(MesinPenyimpanan.labelPenyimpanan(
                        "/storage/emulated/0", "/storage/emulated/0",
                        "/storage/1234-ABCD").equals("Memori Internal")
                && MesinPenyimpanan.labelPenyimpanan(
                        "/storage/emulated/0/Musik", "/storage/emulated/0",
                        "/storage/1234-ABCD").equals("Memori Internal/Musik")
                && MesinPenyimpanan.labelPenyimpanan(
                        "/storage/1234-ABCD/Musik", "/storage/emulated/0",
                        "/storage/1234-ABCD").equals("Kartu SD/Musik")
                && MesinPenyimpanan.labelPenyimpanan(
                        "/lain/Musik", "/storage/emulated/0", null)
                        .equals("/lain/Musik")
                && MesinPenyimpanan.labelPenyimpanan(null, "/x", "/y").isEmpty(),
                "label penyimpanan internal SD dan jalur lain");

        // --- Daftar: urutan folder asal, rotasi antrean, tandai semua ---
        java.util.List<String> folderAsal = new java.util.ArrayList<>(
                java.util.Arrays.asList("/x/Beta", "/x/alpha", "/x/Gamma"));
        java.util.Map<String, Long> terbaru = new java.util.HashMap<>();
        terbaru.put("/x/Beta", 300L);
        terbaru.put("/x/alpha", 100L);
        terbaru.put("/x/Gamma", 200L);
        java.util.Map<String, Long> totalUkuran = new java.util.HashMap<>();
        totalUkuran.put("/x/Beta", 10L);
        totalUkuran.put("/x/alpha", 30L);
        totalUkuran.put("/x/Gamma", 20L);
        MesinDaftar.urutkanFolderAsal(folderAsal, terbaru, totalUkuran, 2);
        cek(folderAsal.equals(java.util.Arrays.asList(
                        "/x/Beta", "/x/Gamma", "/x/alpha")),
                "folder asal tanggal berkas terbaru di dalam " + folderAsal);
        MesinDaftar.urutkanFolderAsal(folderAsal, terbaru, totalUkuran, 3);
        cek(folderAsal.equals(java.util.Arrays.asList(
                        "/x/alpha", "/x/Gamma", "/x/Beta")),
                "folder asal tanggal terlama");
        MesinDaftar.urutkanFolderAsal(folderAsal, terbaru, totalUkuran, 4);
        cek(folderAsal.equals(java.util.Arrays.asList(
                        "/x/alpha", "/x/Gamma", "/x/Beta")),
                "folder asal total ukuran terbesar");
        MesinDaftar.urutkanFolderAsal(folderAsal, terbaru, totalUkuran, 5);
        cek(folderAsal.equals(java.util.Arrays.asList(
                        "/x/Beta", "/x/Gamma", "/x/alpha")),
                "folder asal total ukuran terkecil");
        MesinDaftar.urutkanFolderAsal(folderAsal, terbaru, totalUkuran, 0);
        cek(folderAsal.equals(java.util.Arrays.asList(
                        "/x/alpha", "/x/Beta", "/x/Gamma")),
                "folder asal nama A-Z");
        MesinDaftar.urutkanFolderAsal(folderAsal, terbaru, totalUkuran, 1);
        cek(folderAsal.equals(java.util.Arrays.asList(
                        "/x/Gamma", "/x/Beta", "/x/alpha")),
                "folder asal nama Z-A");
        java.util.List<String> antreanUji =
                java.util.Arrays.asList("a.mp3", "b.mp3", "c.mp3", "d.mp3");
        cek(MesinDaftar.rotasiAntrean(antreanUji, "c.mp3").equals(
                        java.util.Arrays.asList("c.mp3", "d.mp3", "a.mp3", "b.mp3"))
                && MesinDaftar.rotasiAntrean(antreanUji, "a.mp3")
                        .equals(antreanUji)
                && MesinDaftar.rotasiAntrean(antreanUji, "tidak-ada.mp3")
                        .equals(antreanUji)
                && MesinDaftar.rotasiAntrean(
                        java.util.Collections.emptyList(), "a.mp3").isEmpty(),
                "rotasi antrean mulai lagu pilihan");
        cek(MesinDaftar.indeksBerikutnya(4, 3, false, null) == 0
                && MesinDaftar.indeksBerikutnya(4, 1, false, null) == 2
                && MesinDaftar.indeksSebelumnya(4, 0, false, null) == 3
                && MesinDaftar.indeksSebelumnya(4, 2, false, null) == 1,
                "indeks berikut sebelum melingkar");
        // Saklar Tandai Semua: sebagian -> semua, semua -> kosong.
        java.util.Set<String> sebagian = new java.util.HashSet<>(
                java.util.Collections.singletonList("a.mp3"));
        cek(MesinDaftar.saklarTandaiSemua(antreanUji, sebagian)
                        .equals(new java.util.HashSet<>(antreanUji))
                && MesinDaftar.saklarTandaiSemua(antreanUji,
                        new java.util.HashSet<>(antreanUji)).isEmpty()
                && MesinDaftar.saklarTandaiSemua(antreanUji, null)
                        .equals(new java.util.HashSet<>(antreanUji))
                && MesinDaftar.saklarTandaiSemua(
                        java.util.Collections.emptyList(), sebagian).isEmpty(),
                "saklar tandai semua dua arah");
        cek(MesinDaftar.ekstensiNama("Lagu.MP3").equals("mp3")
                && MesinDaftar.ekstensiNama("tanpa-ekstensi").isEmpty()
                && MesinDaftar.dokumenDari("a.pdf", null)
                && MesinDaftar.dokumenDari("a.bin", "application/pdf")
                && !MesinDaftar.dokumenDari("a.mp3", "audio/mpeg")
                && MesinDaftar.diFolderUnduhanAkar(
                        "/storage/emulated/0/Download/a.pdf")
                && MesinDaftar.diFolderUnduhanAkar(
                        "/storage/1234-ABCD/Downloads/a.pdf")
                && !MesinDaftar.diFolderUnduhanAkar(
                        "/storage/emulated/0/Musik/Download/a.pdf")
                && MesinDaftar.tersembunyiOlehPengguna("/x/rahasia/a.txt",
                        new java.util.HashSet<>(
                                java.util.Collections.singletonList("/x/rahasia")))
                && !MesinDaftar.tersembunyiOlehPengguna("/x/rahasia2/a.txt",
                        new java.util.HashSet<>(
                                java.util.Collections.singletonList("/x/rahasia"))),
                "dokumen unduhan akar dan tersembunyi pengguna");

        // --- Ekstrak gagal jujur: ZIP kosong, RAR, 7z asli ---
        Path zipKosong = tmp.resolve("kosong.zip");
        try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(
                Files.newOutputStream(zipKosong))) { }
        boolean zipKosongGagal = false;
        try {
            MesinBerkas.ekstrakZip(zipKosong.toFile(),
                    tmp.resolve("keluar-kosong").toFile());
        } catch (IOException e) {
            zipKosongGagal = true;
        }
        cek(zipKosongGagal, "ZIP kosong ekstrak gagal bukan sukses");
        Path rar = tmp.resolve("uji.rar");
        Files.write(rar, new byte[]{0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00});
        String galatRar = "";
        try {
            MesinArsip.ekstrak(rar.toFile(), tmp.resolve("keluar-rar").toFile());
        } catch (IOException e) {
            galatRar = e.getMessage();
        }
        cek(galatRar.contains("RAR"), "RAR asli gagal jujur: " + galatRar);
        Path tujuhZ = tmp.resolve("uji.7z");
        Files.write(tujuhZ, new byte[]{0x37, 0x7A, (byte) 0xBC, (byte) 0xAF,
                0x27, 0x1C, 0x00, 0x04});
        String galat7z = "";
        try {
            MesinArsip.ekstrak(tujuhZ.toFile(),
                    tmp.resolve("keluar-7z").toFile());
        } catch (IOException e) {
            galat7z = e.getMessage();
        }
        cek(galat7z.contains("7z"), "7z asli gagal jujur: " + galat7z);

        // --- Daftar lagu besar bertahap: 20000 lagu, halaman 200 ---
        java.util.List<String> lagu = new java.util.ArrayList<>();
        for (int i = 0; i < 20000; i++) lagu.add("lagu-" + i + ".mp3");
        cek(MesinDaftar.halaman(lagu, 0).size() == 200
                && MesinDaftar.halaman(lagu, 99).size() == 200
                && MesinDaftar.halaman(lagu, 100).isEmpty(),
                "20000 lagu digambar 200 per halaman, 100 halaman");
        cek(MesinDaftar.sudahTampil(7065, 1) == 200 && MesinDaftar.masihAda(7065, 1)
                && MesinDaftar.sudahTampil(7065, 36) == 7065 && !MesinDaftar.masihAda(7065, 36),
                "7065 lagu tampil bertahap sampai habis");

        // --- Nada selesai persis lama: 1,05 detik, 4 nada C mayor ---
        short[] nada = MesinSuara.pcmNadaSelesai();
        cek(nada.length == 44100 * 1050 / 1000, "nada selesai 1,05 detik persis lama");
        double puncak = 0;
        for (short v : nada) puncak = Math.max(puncak, Math.abs(v / 32768.0));
        cek(Math.abs(puncak - 0.72) < 0.01, "puncak nada selesai 0,72 persis lama " + puncak);
        // Energi tiap nada di jendelanya sendiri (Goertzel sederhana)
        double[][] jendela = {{0, 523.25}, {130, 659.25}, {260, 783.99}, {390, 1046.50}};
        for (double[] j : jendela) {
            int mulai = (int) (44100 * j[0] / 1000);
            double re = 0, im = 0;
            for (int i = mulai; i < Math.min(nada.length, mulai + 4410); i++) {
                double ph = 2 * Math.PI * j[1] * (i - mulai) / 44100.0;
                re += nada[i] * Math.cos(ph); im -= nada[i] * Math.sin(ph);
            }
            double energi = Math.sqrt(re * re + im * im) / 4410;
            cek(energi > 500, "nada " + j[1] + " Hz berbunyi di " + (int) j[0] + " ms energi " + (int) energi);
        }

        // --- Alat editor lama: karaoke, tukar kanal, kompresor, eko ---
        float[] stereo = new float[44100 * 2];
        for (int i = 0; i < 44100; i++) {
            double v = Math.sin(2 * Math.PI * 440 * i / 44100.0) * 0.8;
            stereo[i * 2] = (float) v; stereo[i * 2 + 1] = (float) v;
        }
        cek(MesinAudio.rms(MesinAudio.karaoke(stereo)) < 0.001,
                "karaoke menghilangkan vokal tengah");
        float[] tukar = MesinAudio.tukarKanal(new float[]{1, 2, 3, 4});
        cek(tukar[0] == 2 && tukar[1] == 1, "tukar kanal kiri-kanan");
        cek(MesinAudio.puncak(MesinAudio.kompresor(stereo, 44100, -30, 5.5))
                < MesinAudio.puncak(stereo), "kompresor menekan puncak");
        cek(MesinAudio.puncak(MesinAudio.limiter(stereo, -6)) <= 0.51,
                "limiter menahan ceiling");
        float[] eko = MesinAudio.eko(stereo, 44100, 100, 50);
        cek(eko.length == stereo.length && MesinAudio.rms(eko) > 0,
                "eko berbunyi");
        cek(Math.abs(MesinAudio.loudnessDb(MesinAudio.normalisasi(stereo, -14)) + 14) < 3,
                "normalisasi loudness mendekati target");

        // --- Gain staging editor: nilai awal normal & tidak pecah ---
        // Sinyal mirip musik: tiga nada bertumpuk, puncak terukur sekitar 0,67.
        {
            float[] asliGain = new float[fs * 2];
            for (int i = 0; i < fs; i++) {
                double v = 0.50 * Math.sin(2 * Math.PI * 220 * i / (double) fs)
                        + 0.30 * Math.sin(2 * Math.PI * 440 * i / (double) fs)
                        + 0.15 * Math.sin(2 * Math.PI * 880 * i / (double) fs);
                asliGain[i * 2] = (float) v;
                asliGain[i * 2 + 1] = (float) (v * 0.9);
            }
            double puncakAsli = MesinAudio.puncak(asliGain);
            double rmsAsli = MesinAudio.rms(asliGain);
            // Tanpa alat: penahan & jaga level tidak menyentuh sampel,
            // puncak dan RMS identik persis (proses() editor pun
            // mengembalikan sumber apa adanya bila tiada alat mengolah).
            float[] tanpaAlat = MesinAudio.penahanPuncak(
                    MesinAudio.jagaLevel(asliGain, puncakAsli, rmsAsli),
                    MesinAudio.LANGIT_AMAN);
            cek(Arrays.equals(tanpaAlat, asliGain)
                            && MesinAudio.puncak(tanpaAlat) == puncakAsli
                            && MesinAudio.rms(tanpaAlat) == rmsAsli,
                    "tanpa alat puncak/RMS identik persis puncak=" + puncakAsli
                            + " rms=" + rmsAsli);
            // Nada +2 semitone saja: puncak tidak melewati asli+0,5 dB,
            // RMS tidak naik, nol sampel jenuh.
            float[] nadaNaik = MesinAudio.jagaLevel(
                    MesinAudio.pitch(asliGain, fs, 2), puncakAsli, rmsAsli);
            cek(MesinAudio.puncak(nadaNaik)
                            <= puncakAsli * Math.pow(10, 0.5 / 20)
                            && MesinAudio.rms(nadaNaik) <= rmsAsli * 1.0001
                            && MesinAudio.hitungJenuh(nadaNaik) == 0,
                    "nada +2 puncak terjaga " + MesinAudio.puncak(nadaNaik)
                            + " dari asli " + puncakAsli
                            + " rms " + MesinAudio.rms(nadaNaik)
                            + " dari " + rmsAsli + " jenuh 0");
            // Kecepatan 1,5x saja: sama terjaganya.
            float[] tempoNaik = MesinAudio.jagaLevel(
                    MesinAudio.tempo(asliGain, fs, 150), puncakAsli, rmsAsli);
            cek(MesinAudio.puncak(tempoNaik)
                            <= puncakAsli * Math.pow(10, 0.5 / 20)
                            && MesinAudio.rms(tempoNaik) <= rmsAsli * 1.0001
                            && MesinAudio.hitungJenuh(tempoNaik) == 0,
                    "kecepatan 1,5x puncak terjaga "
                            + MesinAudio.puncak(tempoNaik)
                            + " dari asli " + puncakAsli
                            + " rms " + MesinAudio.rms(tempoNaik)
                            + " dari " + rmsAsli + " jenuh 0");
            // Limiter langit menahan ledakan mendadak sejak sampel
            // pertama (limiter lama meloloskan 2,47 pada kasus ini).
            float[] ledakan = new float[fs * 2];
            ledakan[2000] = 4.0f; ledakan[2001] = -4.0f;
            cek(MesinAudio.puncak(MesinAudio.limiterLangit(ledakan, 0.95, 5, 80))
                            <= 0.95
                            && MesinAudio.hitungJenuh(
                                    MesinAudio.limiterLangit(ledakan, 0.95, 5, 80)) == 0,
                    "limiter menahan ledakan 4,0 di langit 0,95 puncak="
                            + MesinAudio.puncak(
                                    MesinAudio.limiterLangit(ledakan, 0.95, 5, 80)));
            // Semua alat pendorong gain menyala sekaligus: volume 200
            // persen, mastering 100, EQ 16 pita +15 dB semua, crossover
            // volume 200 semua way, eko feedback 85, gema basah 0,5,
            // pelebaran stereo 200. Sebelum penahan memang pecah;
            // sesudah penahan akhir -1 dBTP tidak ada sampel jenuh.
            double[] eqPenuh = new double[16];
            Arrays.fill(eqPenuh, 15);
            float[] tumpuk = MesinAudio.volume(asliGain,
                    20 * Math.log10(2.0));
            tumpuk = MesinAudio.masteringPersen(tumpuk, fs, 100);
            tumpuk = MesinAudio.equalizer16(tumpuk, fs, eqPenuh);
            tumpuk = MesinAudio.crossoverEditor(tumpuk, fs,
                    new double[]{100, 100, 100, 100},
                    new double[]{200, 200, 200, 200});
            tumpuk = MesinAudio.ekoStudio(tumpuk, fs, 1000, 85);
            tumpuk = MesinAudio.gemaRuangan(tumpuk, fs, 3.0, 43, 3500, 0.5);
            tumpuk = MesinAudio.pelebaranStereo(tumpuk, 200);
            double puncakTumpuk = MesinAudio.puncak(tumpuk);
            float[] aman = MesinAudio.penahanPuncak(tumpuk,
                    MesinAudio.LANGIT_AMAN);
            cek(puncakTumpuk > 1.0
                            && MesinAudio.puncak(aman)
                                    <= MesinAudio.LANGIT_AMAN + 1e-6
                            && MesinAudio.hitungJenuh(aman) == 0,
                    "semua alat menyala: sebelum penahan puncak="
                            + puncakTumpuk + " sesudah="
                            + MesinAudio.puncak(aman) + " jenuh 0");
            // Penahan tidak pernah menaikkan sinyal pelan.
            float[] pelan = MesinAudio.volume(asliGain, -20);
            cek(Arrays.equals(MesinAudio.penahanPuncak(pelan,
                            MesinAudio.LANGIT_AMAN), pelan),
                    "penahan tidak menaikkan sinyal pelan");
        }
        // --- Nada/tempo phase vocoder: bukti terukur ---
        // ukur: {frekuensi dominan Hz, artefak terkuat di luar harmonik
        // nada harapan dalam dB terhadap nada harapan} kanal kiri,
        // segmen tengah sinyal (Goertzel pindai berjendela Hann).
        // Jendela Hann WAJIB: Goertzel polos = jendela persegi, bocor
        // spektralnya sendiri -49,4 dB pada sinus murni sempurna
        // 493,88 Hz (sidelobe di 530 Hz, tepat di luar zona harmonik
        // +-35 Hz) sehingga artefak sungguhan mustahil terukur di
        // bawah -50 dB; itulah angka -49,64 dB yang dulu menggagalkan
        // uji ini, bukan artefak mesinnya (berjendela Hann terukur
        // -99,8 dB untuk nada +2). Ambang -50 dB tidak dilonggarkan.
        java.util.function.BiFunction<float[], Double, double[]> ntUkur =
                (sinyal, fHarap) -> {
                    int ntMulai = sinyal.length / 4;
                    float[] ntSeg = Arrays.copyOfRange(sinyal, ntMulai,
                            ntMulai + sinyal.length / 2);
                    int ntFrames = ntSeg.length / 2;
                    for (int ntI = 0; ntI < ntFrames; ntI++) {
                        double ntW = ntFrames > 1
                                ? 0.5 - 0.5 * Math.cos(
                                        2 * Math.PI * ntI / (ntFrames - 1))
                                : 1;
                        ntSeg[ntI * 2] *= ntW;
                        ntSeg[ntI * 2 + 1] *= ntW;
                    }
                    double ntDom = 0, ntDomE = -1;
                    for (double ntF = 30; ntF <= 2000; ntF += 2) {
                        double ntE = MesinAudio.energiFrek(ntSeg, fs, ntF);
                        if (ntE > ntDomE) { ntDomE = ntE; ntDom = ntF; }
                    }
                    for (double ntF = ntDom - 2; ntF <= ntDom + 2; ntF += 0.25) {
                        double ntE = MesinAudio.energiFrek(ntSeg, fs, ntF);
                        if (ntE > ntDomE) { ntDomE = ntE; ntDom = ntF; }
                    }
                    double ntAcuan = MesinAudio.energiFrek(ntSeg, fs, fHarap);
                    double ntArt = 0;
                    for (double ntF = 30; ntF <= 4000; ntF += 4) {
                        boolean ntHarmonik = false;
                        for (int ntH = 1; ntH * fHarap < 4200; ntH++)
                            if (Math.abs(ntF - ntH * fHarap) <= 35)
                                ntHarmonik = true;
                        if (!ntHarmonik)
                            ntArt = Math.max(ntArt,
                                    MesinAudio.energiFrek(ntSeg, fs, ntF));
                    }
                    return new double[]{ntDom,
                            20 * Math.log10(ntArt / Math.max(1e-12, ntAcuan))};
                };
        float[] nt440 = nada(fs, 440, 1, 0.5);
        // +2 semitone: 440 -> 493,88 Hz, durasi tetap, bersih, level utuh
        float[] ntNaik2 = MesinAudio.pitch(nt440, fs, 2);
        double[] ntU2 = ntUkur.apply(ntNaik2, 493.88);
        cek(Math.abs(ntU2[0] - 493.88) <= 3 && ntNaik2.length == nt440.length,
                "nada +2 semitone 440 ke " + ntU2[0] + " Hz (target 493,88) durasi tetap");
        cek(ntU2[1] < -50,
                "nada +2 artefak di luar harmonik " + ntU2[1] + " dB");
        cek(MesinAudio.puncak(ntNaik2) <= MesinAudio.puncak(nt440) + 1e-6
                        && Math.abs(MesinAudio.rms(ntNaik2)
                                / MesinAudio.rms(nt440) - 1) < 0.1,
                "nada +2 puncak tidak naik " + MesinAudio.puncak(ntNaik2)
                        + " RMS terjaga " + MesinAudio.rms(ntNaik2));
        // Posisi penggeser 60 = (60-50)/10 = +1 semitone -> 466,16 Hz
        double[] ntU1 = ntUkur.apply(
                MesinAudio.pitch(nt440, fs, (60 - 50) / 10.0), 466.16);
        cek(Math.abs(ntU1[0] - 466.16) <= 3 && ntU1[1] < -50,
                "posisi 60 = +1 semitone ke " + ntU1[0]
                        + " Hz (target 466,16) artefak " + ntU1[1] + " dB");
        // Ujung rentang editor -5/+5 semitone
        double[] ntUm5 = ntUkur.apply(MesinAudio.pitch(nt440, fs, -5), 329.63);
        double[] ntUp5 = ntUkur.apply(MesinAudio.pitch(nt440, fs, 5), 587.33);
        cek(Math.abs(ntUm5[0] - 329.63) <= 3 && ntUm5[1] < -50,
                "nada -5 semitone ke " + ntUm5[0] + " Hz artefak " + ntUm5[1] + " dB");
        cek(Math.abs(ntUp5[0] - 587.33) <= 3 && ntUp5[1] < -50,
                "nada +5 semitone ke " + ntUp5[0] + " Hz artefak " + ntUp5[1] + " dB");
        // Nilai normal 50/50: tidak diolah sama sekali
        cek(Arrays.equals(MesinAudio.pitch(nt440, fs, (50 - 50) / 10.0), nt440)
                        && Arrays.equals(MesinAudio.nadaTempo(nt440, fs, 0, 1.0), nt440)
                        && Arrays.equals(MesinAudio.tempo(nt440, fs, 100), nt440),
                "nada/kecepatan normal 50/50 suara asli persis");
        // Tempo 0,5x: durasi 2x, nada tetap 440; 1,5x: durasi 0,67x
        float[] ntTempo50 = MesinAudio.tempo(nt440, fs, 50);
        double[] ntUT50 = ntUkur.apply(ntTempo50, 440.0);
        cek(Math.abs(ntTempo50.length - nt440.length * 2) <= 4
                        && Math.abs(ntUT50[0] - 440) <= 3 && ntUT50[1] < -50,
                "tempo 0,5x durasi 2x nada tetap " + ntUT50[0]
                        + " Hz artefak " + ntUT50[1] + " dB");
        float[] ntTempo150 = MesinAudio.tempo(nt440, fs, 150);
        double[] ntUT150 = ntUkur.apply(ntTempo150, 440.0);
        cek(Math.abs(ntTempo150.length / (double) nt440.length - 0.667) < 0.01
                        && Math.abs(ntUT150[0] - 440) <= 3 && ntUT150[1] < -50,
                "tempo 1,5x durasi 0,67x nada tetap " + ntUT150[0]
                        + " Hz artefak " + ntUT150[1] + " dB");
        // Nada + tempo bersamaan satu lintasan: +2 semitone, 1,25x
        float[] ntGabung = MesinAudio.nadaTempo(nt440, fs, 2, 1.25);
        double[] ntUG = ntUkur.apply(ntGabung, 493.88);
        cek(Math.abs(ntGabung.length / (double) nt440.length - 0.8) < 0.01
                        && Math.abs(ntUG[0] - 493.88) <= 3 && ntUG[1] < -50,
                "nada+tempo +2 semitone 1,25x: " + ntUG[0]
                        + " Hz durasi 0,8x artefak " + ntUG[1] + " dB");
        // Multi-nada harmonik 220 Hz (8 harmonik) +2 semitone tetap bersih
        float[] ntHarm = new float[fs * 2];
        for (int ntI = 0; ntI < fs; ntI++) {
            double ntV = 0;
            for (int ntH = 1; ntH <= 8; ntH++)
                ntV += 0.4 / ntH * Math.sin(2 * Math.PI * 220 * ntH * ntI / fs);
            ntHarm[ntI * 2] = (float) ntV;
            ntHarm[ntI * 2 + 1] = (float) ntV;
        }
        double[] ntUH = ntUkur.apply(MesinAudio.pitch(ntHarm, fs, 2), 246.94);
        cek(Math.abs(ntUH[0] - 246.94) <= 3 && ntUH[1] < -50,
                "multi-nada harmonik +2 semitone dominan " + ntUH[0]
                        + " Hz artefak non-harmonik " + ntUH[1] + " dB");
        // Akor 3 nada sama kuat: keseimbangan nada tidak dirusak formant
        float[] ntAkor = new float[fs * 2];
        double[] ntAkorF = {261.63, 329.63, 392.0};
        for (int ntI = 0; ntI < fs; ntI++) {
            double ntV = 0;
            for (double ntF : ntAkorF)
                ntV += 0.3 * Math.sin(2 * Math.PI * ntF * ntI / fs);
            ntAkor[ntI * 2] = (float) ntV;
            ntAkor[ntI * 2 + 1] = (float) ntV;
        }
        float[] ntAkorNaik = MesinAudio.pitch(ntAkor, fs, 2);
        double ntAkorMaks = 0;
        double[] ntAkorE = new double[3];
        for (int ntI = 0; ntI < 3; ntI++) {
            ntAkorE[ntI] = MesinAudio.energiFrek(ntAkorNaik, fs,
                    ntAkorF[ntI] * Math.pow(2, 2 / 12.0));
            ntAkorMaks = Math.max(ntAkorMaks, ntAkorE[ntI]);
        }
        cek(ntAkorE[0] / ntAkorMaks > 0.6 && ntAkorE[1] / ntAkorMaks > 0.6
                        && ntAkorE[2] / ntAkorMaks > 0.6,
                "akor +2 semitone keseimbangan terjaga "
                        + (ntAkorE[0] / ntAkorMaks) + "/"
                        + (ntAkorE[1] / ntAkorMaks) + "/"
                        + (ntAkorE[2] / ntAkorMaks));
        // Stereo beda isi: kiri 440 kanan 660, +2 semitone, tanpa bocor
        float[] ntStereo = new float[fs * 2];
        for (int ntI = 0; ntI < fs; ntI++) {
            ntStereo[ntI * 2] = (float) (0.5 * Math.sin(2 * Math.PI * 440 * ntI / fs));
            ntStereo[ntI * 2 + 1] = (float) (0.5 * Math.sin(2 * Math.PI * 660 * ntI / fs));
        }
        float[] ntStereoNaik = MesinAudio.pitch(ntStereo, fs, 2);
        double[] ntUL = ntUkur.apply(ntStereoNaik, 493.88);
        double[] ntUR = ntUkur.apply(MesinAudio.tukarKanal(ntStereoNaik), 740.83);
        cek(Math.abs(ntUL[0] - 493.88) <= 3 && Math.abs(ntUR[0] - 740.83) <= 3
                        && ntUL[1] < -50 && ntUR[1] < -50,
                "stereo kiri " + ntUL[0] + " Hz kanan " + ntUR[0]
                        + " Hz artefak " + ntUL[1] + "/" + ntUR[1] + " dB");
        // Transient crisp: letupan 20 ms di 0,5 detik, tidak bocor
        // sebelum serangan (pre-echo) pada nada maupun tempo.
        float[] ntLetup = new float[fs * 2];
        int ntPanjangLetup = (int) (0.02 * fs);
        for (int ntI = 0; ntI < ntPanjangLetup; ntI++) {
            double ntV = 0.8 * Math.sin(2 * Math.PI * 1000 * ntI / fs)
                    * (0.5 - 0.5 * Math.cos(2 * Math.PI * ntI / ntPanjangLetup));
            ntLetup[(fs / 2 + ntI) * 2] = (float) ntV;
            ntLetup[(fs / 2 + ntI) * 2 + 1] = (float) ntV;
        }
        float[] ntLetupNada = MesinAudio.pitch(ntLetup, fs, 2);
        double ntPraNada = 0;
        for (int ntI = (int) (0.40 * fs); ntI < (int) (0.47 * fs); ntI++)
            ntPraNada = Math.max(ntPraNada, Math.abs(ntLetupNada[ntI * 2]));
        double ntPraNadaDb = 20 * Math.log10(
                ntPraNada / Math.max(1e-12, MesinAudio.puncak(ntLetupNada)));
        float[] ntLetupTempo = MesinAudio.tempo(ntLetup, fs, 50);
        double ntPraTempo = 0;
        for (int ntI = (int) (0.80 * fs); ntI < (int) (0.94 * fs); ntI++)
            ntPraTempo = Math.max(ntPraTempo, Math.abs(ntLetupTempo[ntI * 2]));
        double ntPraTempoDb = 20 * Math.log10(
                ntPraTempo / Math.max(1e-12, MesinAudio.puncak(ntLetupTempo)));
        cek(ntPraNadaDb < -40 && ntPraTempoDb < -40,
                "transient crisp pre-echo nada " + ntPraNadaDb
                        + " dB tempo 0,5x " + ntPraTempoDb + " dB");
        // Multiband subtraktif: sinyal pelan di bawah ambang = asli persis
        float[] ntPelan = nada(fs, 440, 1, 0.01);
        float[] ntMb = MesinAudio.multibandIntensitas(ntPelan, fs, 50);
        double ntMbBeda = 0;
        for (int ntI = 0; ntI < ntPelan.length; ntI++)
            ntMbBeda = Math.max(ntMbBeda, Math.abs(ntMb[ntI] - ntPelan[ntI]));
        cek(ntMbBeda < 0.001,
                "multiband tanpa kompresi rata persis beda maks " + ntMbBeda);
        // De-esser: sibilan 6 kHz diturunkan, badan 440 Hz utuh
        float[] ntSibilan = new float[fs * 2];
        for (int ntI = 0; ntI < fs; ntI++) {
            double ntV = 0.3 * Math.sin(2 * Math.PI * 440 * ntI / fs)
                    + 0.5 * Math.sin(2 * Math.PI * 6000 * ntI / fs);
            ntSibilan[ntI * 2] = (float) ntV;
            ntSibilan[ntI * 2 + 1] = (float) ntV;
        }
        float[] ntDeEss = MesinAudio.deEsser(ntSibilan, fs);
        double ntRasioSib = MesinAudio.energiFrek(ntDeEss, fs, 6000)
                / MesinAudio.energiFrek(ntSibilan, fs, 6000);
        double ntRasioBadan = MesinAudio.energiFrek(ntDeEss, fs, 440)
                / MesinAudio.energiFrek(ntSibilan, fs, 440);
        cek(ntRasioSib < 0.85 && ntRasioBadan > 0.7,
                "de-esser sibilan turun ke " + ntRasioSib
                        + " badan terjaga " + ntRasioBadan);
        // Mastering tanpa tanh: langit-langit tidak pernah terlampaui
        float[] ntMast = MesinAudio.mastering(nt440, -6, -1);
        cek(MesinAudio.puncak(ntMast) <= Math.pow(10, -1 / 20.0) + 1e-6,
                "mastering langit -1 dB persis puncak "
                        + MesinAudio.puncak(ntMast));
        System.out.println("SEMUA UJI MESIN LULUS: " + lulus);
    }
}
