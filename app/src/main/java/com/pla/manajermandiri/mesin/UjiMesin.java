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
        // Pembuat aplikasi: template proyek, workflow, PIN
        java.util.Map<String, String> templateAndroid =
                MesinProyek.strukturTemplate("Android", "Aplikasi Uji");
        cek(templateAndroid.containsKey("app/build.gradle.kts")
                && templateAndroid.toString().contains("assembleRelease"),
                "template Android berisi gradle dan workflow bangun APK");
        cek(MesinProyek.workflowYaml("Aplikasi Uji").contains("assembleRelease"),
                "workflow YAML berisi assembleRelease");
        String hashPin = MesinProyek.hashPin("123456", "garam-uji");
        cek(MesinProyek.pinCocok("123456", "garam-uji", hashPin)
                && !MesinProyek.pinCocok("654321", "garam-uji", hashPin),
                "PIN proyek cocok dan salah ditolak");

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
        System.out.println("SEMUA UJI MESIN LULUS: " + lulus);
    }
}
