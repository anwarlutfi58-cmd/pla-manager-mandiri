package com.pla.manajermandiri.mesin;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** Dekode folder 7z mengikuti graf ikat penyandinya dan
 *  dekode tiap penyandi (Copy, LZMA/LZMA2, Deflate, BZip2,
 *  BCJ2, PPMd, saringan Delta/BCJ, AES-256); dipakai
 *  {@link Arsip7z}. */
final class Arsip7zDekode {
    private Arsip7zDekode() {}

    static boolean idSama(byte[] id, int... pola) {
        if (id == null || id.length != pola.length) return false;
        for (int i = 0; i < pola.length; i++)
            if ((id[i] & 0xFF) != pola[i]) return false;
        return true;
    }

    static String namaPenyandi7z(byte[] id) {
        if (idSama(id, 0x00)) return "Copy";
        if (idSama(id, 0x03, 0x01, 0x01)) return "LZMA";
        if (idSama(id, 0x21)) return "LZMA2";
        if (idSama(id, 0x03)) return "Delta";
        if (idSama(id, 0x03, 0x03, 0x01, 0x03)) return "BCJ x86";
        if (idSama(id, 0x03, 0x03, 0x01, 0x1B)) return "BCJ2";
        if (idSama(id, 0x03, 0x03, 0x02, 0x05)) return "BCJ PowerPC";
        if (idSama(id, 0x03, 0x03, 0x04, 0x01)) return "BCJ IA64";
        if (idSama(id, 0x03, 0x03, 0x08, 0x05)) return "BCJ SPARC";
        if (idSama(id, 0x03, 0x03, 0x05, 0x01)) return "BCJ ARM";
        if (idSama(id, 0x03, 0x03, 0x07, 0x01)) return "BCJ ARM Thumb";
        if (idSama(id, 0x03, 0x04, 0x01)) return "PPMd";
        if (idSama(id, 0x02, 0x03, 0x02)) return "Swap2";
        if (idSama(id, 0x02, 0x03, 0x04)) return "Swap4";
        if (idSama(id, 0x0A)) return "BCJ ARM64";
        if (idSama(id, 0x04, 0x01, 0x08)) return "Deflate";
        if (idSama(id, 0x04, 0x01, 0x09)) return "Deflate64";
        if (idSama(id, 0x04, 0x02, 0x02)) return "BZip2";
        if (idSama(id, 0x06, 0xF1, 0x07, 0x01))
            return "AES-256 terenkripsi sandi";
        if (idSama(id, 0x06, 0xF1, 0x07, 0x02))
            return "XChaCha20 terenkripsi sandi";
        if (idSama(id, 0x06, 0xF1, 0x07, 0x03))
            return "XChaCha20-Poly1305 terenkripsi sandi";
        if (idSama(id, 0x06, 0xF1, 0x07, 0x04))
            return "AES+XChaCha20-Poly1305 terenkripsi sandi";
        if (idSama(id, 0x06, 0xF1, 0x07, 0x05))
            return "AES+XChaCha20+Ascon terenkripsi sandi";
        if (idSama(id, 0x06, 0xF1, 0x07, 0x06))
            return "XChaCha20+AES+AEGIS terenkripsi sandi";
        if (idSama(id, 0x06, 0xF0, 0x01, 0x81))
            return "AES256CBC kunci mentah";
        if (idSama(id, 0x04, 0xF7, 0x10, 0x01)) return "LZHAM";
        if (idSama(id, 0x04, 0xF7, 0x11, 0x01)) return "Zstandard";
        if (idSama(id, 0x04, 0xF7, 0x11, 0x02)) return "Brotli";
        if (idSama(id, 0x04, 0xF7, 0x11, 0x04)) return "LZ4";
        if (idSama(id, 0x04, 0xF7, 0x11, 0x05)) return "LZ5";
        if (idSama(id, 0x04, 0xF7, 0x11, 0x06)) return "Lizard";
        StringBuilder sb = new StringBuilder("penyandi id");
        if (id != null)
            for (byte b : id) sb.append(' ').append(MesinArsipRar7z.hex(b));
        return sb.toString();
    }

    static IOException penyandiTidakDidukung(Penyandi7z s) {
        return new IOException("7z dengan penyandi " + namaPenyandi7z(s.id)
                + " belum bisa diekstrak mesin mandiri; yang didukung "
                + "Copy, LZMA, LZMA2, Deflate, Deflate64, BZip2, "
                + "Zstandard, Brotli, LZ4, LZ5, Lizard, LZHAM, "
                + "BCJ2, Delta, Swap2, Swap4, BCJ x86, "
                + "BCJ PowerPC, BCJ IA64, BCJ ARM, BCJ ARM Thumb, "
                + "BCJ SPARC, BCJ ARM64, PPMd, "
                + "AES-256/XChaCha20/XChaCha20-Poly1305/cascade "
                + "AES+XChaCha20-Poly1305/AES+XChaCha20+Ascon/"
                + "XChaCha20+AES+AEGIS berkunci "
                + "sandi, dan AES256CBC kunci mentah.");
    }

    /**
     * Bongkar satu folder 7z ke aliran keluaran akhir mengikuti graf
     * ikat penyandinya: tiap masukan global diberi makan aliran paket
     * (posisi/ukuran sejajar {@code Folder7z.daftarMasukPaket}) atau
     * keluaran global yang terikat padanya. Penyandi didekode begitu
     * semua masukannya siap; keluaran antara lewat berkas sementara
     * supaya folder besar tidak ditampung di memori. Keluaran global
     * yang tidak terikat adalah hasil folder. Bentuk yang tercakup:
     * rantai seri (AES sisi paket, kompresor, saringan Delta/BCJ
     * sesudahnya, AES saja = Copy sesudah dekripsi) dan cabang BCJ2
     * empat masukan.
     */
    static void dekodeFolder7z(File arsip, long[] posisiPaket,
            long[] ukuranPaket, Folder7z f, OutputStream keluarAkhir,
            MesinArsipRar7z.Konteks konteks) throws IOException {
        int jumlahPenyandi = f.penyandi.size();
        int[] awalMasuk = new int[jumlahPenyandi];
        int[] awalKeluar = new int[jumlahPenyandi];
        int totalMasuk = 0;
        int totalKeluar = 0;
        for (int i = 0; i < jumlahPenyandi; i++) {
            awalMasuk[i] = totalMasuk;
            totalMasuk += f.penyandi.get(i).aliranMasuk;
            awalKeluar[i] = totalKeluar;
            totalKeluar += f.penyandi.get(i).aliranKeluar;
        }
        int[] ikatMasuk = new int[totalMasuk]; // masukan -> keluaran, -1 paket
        java.util.Arrays.fill(ikatMasuk, -1);
        boolean[] keluarTerikat = new boolean[totalKeluar];
        for (int[] pasangan : f.pasanganIkat) {
            if (pasangan[0] < 0 || pasangan[0] >= totalMasuk
                    || pasangan[1] < 0 || pasangan[1] >= totalKeluar)
                throw new IOException("Arsip 7z rusak (pasangan ikat).");
            ikatMasuk[pasangan[0]] = pasangan[1];
            keluarTerikat[pasangan[1]] = true;
        }
        int[] paketUntuk = new int[totalMasuk];
        java.util.Arrays.fill(paketUntuk, -1);
        for (int i = 0; i < f.daftarMasukPaket.length; i++)
            paketUntuk[f.daftarMasukPaket[i]] = i;
        int keluarAkhirIndeks = -1;
        for (int i = 0; i < totalKeluar; i++)
            if (!keluarTerikat[i]) keluarAkhirIndeks = i;
        if (keluarAkhirIndeks < 0)
            throw new IOException("Arsip 7z rusak (folder tanpa keluaran).");

        File[] sementara = new File[totalKeluar];
        boolean[] selesai = new boolean[totalKeluar];
        boolean[] penyandiSelesai = new boolean[jumlahPenyandi];
        int tersisa = jumlahPenyandi;
        try {
            while (tersisa > 0) {
                boolean maju = false;
                for (int i = 0; i < jumlahPenyandi; i++) {
                    if (penyandiSelesai[i]) continue;
                    Penyandi7z penyandi = f.penyandi.get(i);
                    boolean siap = true;
                    for (int j = 0; j < penyandi.aliranMasuk; j++) {
                        int masuk = awalMasuk[i] + j;
                        if (ikatMasuk[masuk] >= 0
                                && !selesai[ikatMasuk[masuk]]) siap = false;
                        if (ikatMasuk[masuk] < 0 && paketUntuk[masuk] < 0)
                            throw new IOException("Arsip 7z rusak "
                                    + "(masukan folder tanpa sumber).");
                    }
                    if (!siap) continue;
                    // Buka semua masukan penyandi ini.
                    InputStream[] masukAliran =
                            new InputStream[penyandi.aliranMasuk];
                    long[] masukUkuran = new long[penyandi.aliranMasuk];
                    for (int j = 0; j < penyandi.aliranMasuk; j++) {
                        int masuk = awalMasuk[i] + j;
                        if (ikatMasuk[masuk] >= 0) {
                            masukUkuran[j] = f.ukuranKeluarPenyandi[
                                    ikatMasuk[masuk]];
                            masukAliran[j] = new AliranTerbatas(
                                    new BufferedInputStream(
                                            new FileInputStream(sementara[
                                                    ikatMasuk[masuk]]), 65536),
                                    masukUkuran[j]);
                        } else {
                            // Aliran paket sendiri-sendiri: BCJ2
                            // membaca empat masukannya bergantian.
                            int pi = paketUntuk[masuk];
                            masukUkuran[j] = ukuranPaket[pi];
                            InputStream berkasMasuk =
                                    new FileInputStream(arsip);
                            long lewati = posisiPaket[pi];
                            while (lewati > 0) {
                                long dilompati = berkasMasuk.skip(lewati);
                                if (dilompati <= 0) {
                                    if (berkasMasuk.read() < 0) break;
                                    dilompati = 1;
                                }
                                lewati -= dilompati;
                            }
                            masukAliran[j] = new AliranTerbatas(
                                    new BufferedInputStream(berkasMasuk,
                                            65536),
                                    ukuranPaket[pi]);
                        }
                    }
                    int keluarIndeks = awalKeluar[i];
                    long ukuranKeluar =
                            f.ukuranKeluarPenyandi[keluarIndeks];
                    boolean akhir = keluarIndeks == keluarAkhirIndeks
                            && penyandi.aliranKeluar == 1;
                    OutputStream keluar;
                    if (akhir) {
                        keluar = keluarAkhir;
                    } else {
                        sementara[keluarIndeks] = File.createTempFile(
                                "pla-7z-", ".tmp");
                        keluar = new java.io.BufferedOutputStream(
                                new FileOutputStream(sementara[keluarIndeks]),
                                65536);
                    }
                    try {
                        dekodePenyandi7z(penyandi, masukAliran, masukUkuran,
                                ukuranKeluar, keluar, konteks);
                        keluar.flush();
                    } finally {
                        if (!akhir) keluar.close();
                        for (InputStream aliran : masukAliran) {
                            try { aliran.close(); } catch (IOException abaikan) {}
                        }
                    }
                    selesai[keluarIndeks] = true;
                    penyandiSelesai[i] = true;
                    tersisa--;
                    maju = true;
                }
                if (!maju)
                    throw new IOException("Arsip 7z rusak (graf penyandi "
                            + "folder tidak bisa diurai).");
            }
        } finally {
            for (File berkas : sementara)
                if (berkas != null) berkas.delete();
        }
        keluarAkhir.flush();
    }

    /** Dekode satu penyandi folder 7z dari masukannya ke keluaran. */
    static void dekodePenyandi7z(Penyandi7z s, InputStream[] masukAliran,
            long[] masukUkuran, long ukuranKeluar, OutputStream keluar,
            MesinArsipRar7z.Konteks konteks) throws IOException {
        if (idSama(s.id, 0x03, 0x03, 0x01, 0x1B)) { // BCJ2, 4 masukan
            if (masukAliran.length != 4 || s.aliranKeluar != 1)
                throw new IOException("Arsip 7z rusak (penyandi BCJ2 "
                        + "bukan 4 masukan 1 keluaran).");
            MesinBcj2.dekode(masukAliran, masukUkuran, ukuranKeluar, keluar);
            return;
        }
        if (masukAliran.length != 1 || s.aliranKeluar != 1)
            throw penyandiTidakDidukung(s);
        InputStream masuk = masukAliran[0];
        long ukuranMasuk = masukUkuran[0];
        if (idSama(s.id, 0x06, 0xF1, 0x07, 0x01)) { // AES-256
            konteks.adaTerenkripsi = true;
            if (konteks.sandi == null)
                throw new MesinArsipRar7z.PerluSandiException("Arsip 7z terenkripsi "
                        + "kata sandi (AES-256); kata sandi diperlukan "
                        + "untuk membuka.");
            InputStream terbuka = new AliranTerbatas(
                    MesinAes7z.dekripsi(masuk, s.sifat, konteks.sandi),
                    ukuranKeluar);
            MesinArsipRar7z.salinTepat(terbuka, keluar, ukuranKeluar);
        } else if (idSama(s.id, 0x06, 0xF1, 0x07, 0x02)) { // XChaCha20 ZS
            konteks.adaTerenkripsi = true;
            if (konteks.sandi == null)
                throw new MesinArsipRar7z.PerluSandiException("Arsip 7z terenkripsi "
                        + "kata sandi (XChaCha20); kata sandi diperlukan "
                        + "untuk membuka.");
            InputStream terbuka = new AliranTerbatas(
                    MesinChaCha.dekripsiXChaCha20(masuk, s.sifat,
                            konteks.sandi),
                    ukuranKeluar);
            MesinArsipRar7z.salinTepat(terbuka, keluar, ukuranKeluar);
        } else if (idSama(s.id, 0x06, 0xF1, 0x07, 0x03)
                || idSama(s.id, 0x06, 0xF1, 0x07, 0x04)
                || idSama(s.id, 0x06, 0xF1, 0x07, 0x05)
                || idSama(s.id, 0x06, 0xF1, 0x07, 0x06)) {
            // Terautentikasi: plaintext ditampung dulu dan
            // hanya diteruskan sesudah tag terbukti cocok.
            int jenis = s.id[3] & 0xFF;
            String nama = jenis == 3 ? "XChaCha20-Poly1305"
                    : MesinCascadeZs.nama(jenis);
            konteks.adaTerenkripsi = true;
            if (konteks.sandi == null)
                throw new MesinArsipRar7z.PerluSandiException(
                        "Arsip 7z terenkripsi kata sandi (" + nama
                        + "); kata sandi diperlukan untuk "
                        + "membuka.");
            InputStream terbuka = jenis == 3
                    ? MesinChaCha.dekripsiXChaCha20Poly1305(
                            masuk, s.sifat, konteks.sandi)
                    : MesinCascadeZs.dekripsi(masuk, s.sifat,
                            konteks.sandi, jenis);
            MesinCascadeZs.salinTerautentikasi(terbuka,
                    ukuranKeluar, keluar, nama);
        } else if (idSama(s.id, 0x06, 0xF0, 0x01, 0x81)) { // AES256CBC
            InputStream terbuka = new AliranTerbatas(
                    MesinAes7z.dekripsiAes256CbcMentah(masuk, s.sifat),
                    ukuranKeluar);
            MesinArsipRar7z.salinTepat(terbuka, keluar, ukuranKeluar);
        } else if (idSama(s.id, 0x00)) { // Copy
            if (ukuranMasuk != ukuranKeluar)
                throw new IOException("Arsip 7z rusak (ukuran Copy).");
            MesinArsipRar7z.salinTepat(masuk, keluar, ukuranKeluar);
        } else if (idSama(s.id, 0x03, 0x01, 0x01)) { // LZMA
            Arsip7zLzma.dekodeLzma7z(masuk, ukuranMasuk, ukuranKeluar, s.sifat, keluar);
        } else if (idSama(s.id, 0x21)) { // LZMA2
            Arsip7zLzma.dekodeLzma2((AliranTerbatas) masuk, ukuranMasuk, ukuranKeluar,
                    s.sifat, keluar);
        } else if (idSama(s.id, 0x04, 0x01, 0x08)) { // Deflate
            MesinDeflate.dekode(masuk, ukuranMasuk, ukuranKeluar, keluar);
        } else if (idSama(s.id, 0x04, 0x01, 0x09)) { // Deflate64
            if (s.sifat != null && s.sifat.length != 0)
                throw new IOException("Arsip 7z rusak (sifat Deflate64).");
            MesinDeflate64.dekode(masuk, ukuranMasuk, ukuranKeluar, keluar);
        } else if (idSama(s.id, 0x04, 0xF7, 0x11, 0x04)) { // LZ4
            if (s.sifat == null
                    || (s.sifat.length != 3 && s.sifat.length != 5))
                throw new IOException("Arsip 7z rusak (sifat LZ4).");
            MesinLz4.dekode(masuk, ukuranMasuk, ukuranKeluar, keluar,
                    konteks.kamus("LZ4"));
        } else if (idSama(s.id, 0x04, 0xF7, 0x11, 0x01)) { // Zstandard
            if (s.sifat == null
                    || (s.sifat.length != 3 && s.sifat.length != 5))
                throw new IOException("Arsip 7z rusak (sifat Zstandard).");
            MesinZstd.dekode(masuk, ukuranMasuk, ukuranKeluar,
                    keluar, konteks.kamus("Zstandard"));
        } else if (idSama(s.id, 0x04, 0xF7, 0x11, 0x02)) { // Brotli
            if (s.sifat == null || s.sifat.length != 3)
                throw new IOException("Arsip 7z rusak (sifat Brotli).");
            MesinBrotli.dekode(masuk, ukuranMasuk, ukuranKeluar, keluar);
        } else if (idSama(s.id, 0x04, 0xF7, 0x11, 0x05)) { // LZ5
            if (s.sifat == null
                    || (s.sifat.length != 3 && s.sifat.length != 5))
                throw new IOException("Arsip 7z rusak (sifat LZ5).");
            MesinLz5.dekode(masuk, ukuranMasuk, ukuranKeluar, keluar,
                    konteks.kamus("LZ5"));
        } else if (idSama(s.id, 0x04, 0xF7, 0x11, 0x06)) { // Lizard
            if (s.sifat == null || s.sifat.length != 3)
                throw new IOException("Arsip 7z rusak (sifat Lizard).");
            MesinLizard.dekode(masuk, ukuranMasuk, ukuranKeluar,
                    keluar, konteks.kamus("Lizard"));
        } else if (idSama(s.id, 0x04, 0xF7, 0x10, 0x01)) { // LZHAM
            MesinLzham.dekode(masuk, ukuranMasuk, ukuranKeluar,
                    keluar, s.sifat, konteks.kamus("LZHAM"));
        } else if (idSama(s.id, 0x04, 0x02, 0x02)) { // BZip2
            MesinBzip2.dekode(masuk, ukuranMasuk, ukuranKeluar, keluar);
        } else if (idSama(s.id, 0x03)) { // Delta
            SaringanDelta7z delta = new SaringanDelta7z(keluar, s.sifat);
            MesinArsipRar7z.salinTepat(masuk, delta, ukuranKeluar);
            delta.selesai();
        } else if (idSama(s.id, 0x03, 0x03, 0x01, 0x03)) { // BCJ x86
            SaringanBcjX86 bcj = new SaringanBcjX86(keluar, s.sifat);
            MesinArsipRar7z.salinTepat(masuk, bcj, ukuranKeluar);
            bcj.selesai();
        } else if (idSama(s.id, 0x03, 0x03, 0x04, 0x01)) { // BCJ IA64
            SaringanIa64 ia64 = new SaringanIa64(keluar, s.sifat);
            MesinArsipRar7z.salinTepat(masuk, ia64, ukuranKeluar);
            ia64.selesai();
        } else if (idSama(s.id, 0x02, 0x03, 0x02)
                || idSama(s.id, 0x02, 0x03, 0x04)) { // Swap2/Swap4
            SaringanTukar7z tukar = new SaringanTukar7z(keluar,
                    s.id[2] & 0xFF);
            MesinArsipRar7z.salinTepat(masuk, tukar, ukuranKeluar);
            tukar.selesai();
        } else if (idSama(s.id, 0x0A)) { // BCJ ARM64
            SaringanArm64 arm64 = new SaringanArm64(keluar, s.sifat);
            MesinArsipRar7z.salinTepat(masuk, arm64, ukuranKeluar);
            arm64.selesai();
        } else if (idSama(s.id, 0x03, 0x03, 0x02, 0x05)
                || idSama(s.id, 0x03, 0x03, 0x05, 0x01)
                || idSama(s.id, 0x03, 0x03, 0x07, 0x01)
                || idSama(s.id, 0x03, 0x03, 0x08, 0x05)) {
            int jenis = (s.id[2] & 0xFF) == 0x02 ? SaringanBcjLain.PPC
                    : (s.id[2] & 0xFF) == 0x05 ? SaringanBcjLain.ARM
                    : (s.id[2] & 0xFF) == 0x07 ? SaringanBcjLain.ARMT
                    : SaringanBcjLain.SPARC;
            SaringanBcjLain bcj = new SaringanBcjLain(keluar, jenis,
                    s.sifat);
            MesinArsipRar7z.salinTepat(masuk, bcj, ukuranKeluar);
            bcj.selesai();
        } else if (idSama(s.id, 0x03, 0x04, 0x01)) { // PPMd
            dekodePpmd7z(masuk, ukuranMasuk, ukuranKeluar, s.sifat,
                    keluar);
        } else {
            throw penyandiTidakDidukung(s);
        }
    }

    /**
     * Dekode penyandi PPMd 7z: sifat 5 byte = order lalu ukuran
     * memori model u32 LE. Simbol dibaca dari model PPM sampai
     * ukuran keluaran folder tercapai.
     */
    static void dekodePpmd7z(InputStream masuk, long ukuranMasuk,
            long ukuranKeluar, byte[] sifat, OutputStream keluar)
            throws IOException {
        if (sifat == null || sifat.length != 5)
            throw new IOException("Arsip 7z rusak (sifat PPMd "
                    + (sifat == null ? 0 : sifat.length) + " byte).");
        int order = sifat[0] & 0xFF;
        long memori = MesinArsipRar7z.u32le(sifat, 1);
        if (memori > Integer.MAX_VALUE)
            throw new IOException("Memori model PPMd 7z " + memori
                    + " byte melebihi batas mesin mandiri.");
        MesinPpm model = new MesinPpm(order, (int) memori, true);
        final long[] sisa = {ukuranMasuk};
        PembacaRentangPpm rc = new PembacaRentangPpm(() -> {
            if (sisa[0] <= 0) return -1;
            int b = masuk.read();
            if (b >= 0) sisa[0]--;
            return b;
        }, false);
        byte[] buf = new byte[8192];
        long sisaKeluar = ukuranKeluar;
        while (sisaKeluar > 0) {
            int n = (int) Math.min(buf.length, sisaKeluar);
            for (int i = 0; i < n; i++) {
                int simbol = model.dekodeSimbol(rc);
                if (simbol < 0)
                    throw new IOException("Aliran PPMd 7z rusak "
                            + "(escape melewati akar model).");
                buf[i] = (byte) simbol;
            }
            keluar.write(buf, 0, n);
            sisaKeluar -= n;
        }
    }
}
