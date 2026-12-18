package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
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
}
