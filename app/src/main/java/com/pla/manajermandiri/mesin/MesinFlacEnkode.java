package com.pla.manajermandiri.mesin;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/** Bagian MesinFlac: pintu masuk enkode FLAC.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinFlac, bukan kelas tersendiri. */
abstract class MesinFlacEnkode extends MesinFlacBingkai {

    // ================= FLAC =================

    /**
     * Enkode FLAC stereo. bit 16 atau 24, fs sampai 192000
     * (diterima sampai batas format 655350).
     */
    public static byte[] enkodeFlac(float[] pcmStereo, int fs, int bit) {
        return enkodeFlac(pcmStereo, fs, bit, 12);
    }

    /**
     * Enkode FLAC dengan tingkat kompresi 0-12 persis
     * -compression_level lama (Mutu Keluaran persen x 12 / 100).
     * Tingkat rendah = usaha kecil (orde prediktor dan partisi
     * residual dibatasi, berkas lebih besar, lebih cepat); tingkat
     * tinggi = pencarian penuh. Lossless di semua tingkat.
     */
    public static byte[] enkodeFlac(float[] pcmStereo, int fs, int bit,
                                    int tingkat) {
        int tingkatJepit = Math.max(0, Math.min(12, tingkat));
        if (bit != 16 && bit != 24)
            throw new IllegalArgumentException("FLAC hanya bit 16 atau 24, bukan " + bit);
        if (fs <= 0 || fs > 655350)
            throw new IllegalArgumentException("Sample rate FLAC tidak sah: " + fs);
        int totalFrame = jumlahFrame(pcmStereo);
        int blokTarget = fs > 48000 ? 8192 : 4096;

        // Kuantisasi semua sampel dulu: kanal kiri dan kanan terpisah,
        // sekalian bahan MD5 (PCM interleaved little-endian).
        int[] kiri = new int[totalFrame];
        int[] kanan = new int[totalFrame];
        MessageDigest md5;
        try { md5 = MessageDigest.getInstance("MD5"); }
        catch (Exception e) { throw new RuntimeException(e); }
        int bytePer = bit / 8;
        byte[] bahanMd5 = new byte[Math.max(1, totalFrame * 2 * bytePer)];
        int pMd5 = 0;
        for (int i = 0; i < totalFrame; i++) {
            kiri[i] = (int) kuantisasi(sampel(pcmStereo, 2 * i), bit);
            kanan[i] = (int) kuantisasi(sampel(pcmStereo, 2 * i + 1), bit);
            for (int s : new int[]{kiri[i], kanan[i]})
                for (int b = 0; b < bytePer; b++)
                    bahanMd5[pMd5++] = (byte) (s >> (8 * b));
        }
        md5.update(bahanMd5, 0, pMd5);
        byte[] ringkasanMd5 = md5.digest();

        // Enkode frame-frame dulu supaya STREAMINFO bisa diisi persis
        // (min/max blocksize dan framesize yang sebenarnya).
        List<byte[]> frameFrame = new ArrayList<>();
        int minBlok = Integer.MAX_VALUE, maxBlok = 0;
        int minFrame = Integer.MAX_VALUE, maxFrame = 0;
        for (int awal = 0; awal < totalFrame; awal += blokTarget) {
            int n = Math.min(blokTarget, totalFrame - awal);
            byte[] f = enkodeFrameFlac(kiri, kanan, awal, n, fs, bit,
                    tingkatJepit);
            frameFrame.add(f);
            minBlok = Math.min(minBlok, n);
            maxBlok = Math.max(maxBlok, n);
            minFrame = Math.min(minFrame, f.length);
            maxFrame = Math.max(maxFrame, f.length);
        }
        if (totalFrame == 0) { minBlok = blokTarget; maxBlok = blokTarget; minFrame = 0; maxFrame = 0; }

        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write('f'); o.write('L'); o.write('a'); o.write('C');
        // Header blok metadata: blok terakhir + tipe 0 (STREAMINFO).
        o.write(0x80);
        o.write(0); o.write(0); o.write(34);
        // STREAMINFO 34 byte.
        PenulisBit s = new PenulisBit();
        s.tulis(minBlok, 16);
        s.tulis(maxBlok, 16);
        s.tulis(minFrame, 24);
        s.tulis(maxFrame, 24);
        s.tulis(fs, 20);          // sample rate
        s.tulis(2 - 1, 3);        // kanal - 1
        s.tulis(bit - 1, 5);      // bit per sampel - 1
        s.tulis(totalFrame, 36);  // total sampel per kanal
        byte[] kepala = s.selesai();
        o.write(kepala, 0, kepala.length);
        o.write(ringkasanMd5, 0, 16);
        for (byte[] f : frameFrame) o.write(f, 0, f.length);
        return o.toByteArray();
    }

    /** Enkode FLAC bertahap: MD5 dipindai blok demi blok, frame
     *  dienkode per blok ke berkas sementara, lalu kepala
     *  STREAMINFO + frame disalin mengalir ke tujuan. Memori
     *  tetap kecil berapa pun panjang lagu. */
    public static void enkodeFlacAliran(MesinSumberPcm.Sumber s, int fs,
            int bit, int tingkat, File tujuan,
            MesinSumberPcm.Kemajuan kemajuan) throws IOException {
        int tingkatJepit = Math.max(0, Math.min(12, tingkat));
        if (bit != 16 && bit != 24)
            throw new IllegalArgumentException("FLAC hanya bit 16 atau 24, bukan " + bit);
        if (fs <= 0 || fs > 655350)
            throw new IllegalArgumentException("Sample rate FLAC tidak sah: " + fs);
        long totalFrame = s.totalFrame();
        int blokTarget = fs > 48000 ? 8192 : 4096;
        MessageDigest md5;
        try { md5 = MessageDigest.getInstance("MD5"); }
        catch (Exception e) { throw new RuntimeException(e); }
        int bytePer = bit / 8;
        float[] buf = new float[blokTarget * 2];
        byte[] bahan = new byte[blokTarget * 2 * bytePer];
        long pos = 0;
        while (pos < totalFrame) {
            int n = s.baca(pos, buf, blokTarget);
            if (n <= 0) break;
            int p = 0;
            for (int i = 0; i < n * 2; i++) {
                long v = kuantisasi(buf[i], bit);
                for (int b = 0; b < bytePer; b++)
                    bahan[p++] = (byte) (v >> (8 * b));
            }
            md5.update(bahan, 0, p);
            pos += n;
        }
        byte[] ringkasanMd5 = md5.digest();
        File sementara = new File(tujuan.getParentFile(),
                tujuan.getName() + ".bingkai");
        int minBlok = Integer.MAX_VALUE, maxBlok = 0;
        int minFrame = Integer.MAX_VALUE, maxFrame = 0;
        try {
            try (OutputStream o = new BufferedOutputStream(
                    new FileOutputStream(sementara), 65536)) {
                int[] kiri = new int[blokTarget];
                int[] kanan = new int[blokTarget];
                pos = 0;
                while (pos < totalFrame) {
                    int n = s.baca(pos, buf, blokTarget);
                    if (n <= 0) break;
                    for (int i = 0; i < n; i++) {
                        kiri[i] = (int) kuantisasi(buf[i * 2], bit);
                        kanan[i] = (int) kuantisasi(buf[i * 2 + 1], bit);
                    }
                    byte[] f = enkodeFrameFlac(kiri, kanan, 0, pos, n, fs, bit,
                            tingkatJepit);
                    o.write(f, 0, f.length);
                    minBlok = Math.min(minBlok, n);
                    maxBlok = Math.max(maxBlok, n);
                    minFrame = Math.min(minFrame, f.length);
                    maxFrame = Math.max(maxFrame, f.length);
                    pos += n;
                    if (kemajuan != null && totalFrame > 0)
                        kemajuan.lapor((int) (pos * 100 / totalFrame));
                }
            }
            if (totalFrame == 0) { minBlok = blokTarget; maxBlok = blokTarget; minFrame = 0; maxFrame = 0; }
            try (OutputStream o = new BufferedOutputStream(
                    new FileOutputStream(tujuan), 65536)) {
                o.write('f'); o.write('L'); o.write('a'); o.write('C');
                o.write(0x80); o.write(0); o.write(0); o.write(34);
                PenulisBit pb = new PenulisBit();
                pb.tulis(minBlok, 16); pb.tulis(maxBlok, 16);
                pb.tulis(minFrame, 24); pb.tulis(maxFrame, 24);
                pb.tulis(fs, 20); pb.tulis(1, 3); pb.tulis(bit - 1, 5);
                pb.tulis(totalFrame, 36);
                byte[] kepala = pb.selesai();
                o.write(kepala, 0, kepala.length);
                o.write(ringkasanMd5, 0, 16);
                try (java.io.InputStream in = new java.io.BufferedInputStream(
                        new FileInputStream(sementara), 65536)) {
                    byte[] salin = new byte[65536];
                    int n;
                    while ((n = in.read(salin)) > 0) o.write(salin, 0, n);
                }
            }
        } finally {
            if (sementara.exists() && !sementara.delete())
                sementara.deleteOnExit();
        }
    }
}
