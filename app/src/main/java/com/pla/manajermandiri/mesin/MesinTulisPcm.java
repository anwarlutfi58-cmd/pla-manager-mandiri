package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Penulis wadah PCM stereo tulisan sendiri untuk ekspor tambahan:
 * AU (.au), CAF (.caf), Wave64 (.w64), VOC (.voc). Pasangannya
 * MesinDekodePcm/MesinDekodePcmWadah; WAV/AIFF tetap di
 * MesinWav/MesinFlacAiff. bit mengikuti pola ekspor lama:
 * 8/16/24/32 PCM, -32 float32, -64 float64.
 */
public final class MesinTulisPcm {
    private MesinTulisPcm() {}

    private static void periksa(float[] pcm, int fs, int bit) {
        if (pcm == null) throw new IllegalArgumentException("PCM kosong");
        if (fs <= 0) throw new IllegalArgumentException("Laju sampel tidak sah: " + fs);
        if (bit != 8 && bit != 16 && bit != 24 && bit != 32
                && bit != -32 && bit != -64)
            throw new IllegalArgumentException(
                    "Bit hanya 8/16/24/32/-32/-64, bukan " + bit);
    }

    /** AU big-endian; 8-bit bertanda, float encoding 6/7. */
    public static byte[] tulisAu(float[] pcmStereo, int fs, int bit) {
        periksa(pcmStereo, fs, bit);
        int encoding = bit == 8 ? 2 : bit == 16 ? 3 : bit == 24 ? 4
                : bit == 32 ? 5 : bit == -32 ? 6 : 7;
        int bytePer = Math.abs(bit) / 8;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        tulisAscii(o, ".snd");
        be32(o, 24);
        be32(o, (long) pcmStereo.length * bytePer);
        be32(o, encoding);
        be32(o, fs);
        be32(o, 2);
        for (float v : pcmStereo) tulisSampel(o, v, bit, true, false);
        return o.toByteArray();
    }

    /** CAF lpcm little-endian (flags=2, float flag 1 bila float). */
    public static byte[] tulisCaf(float[] pcmStereo, int fs, int bit) {
        periksa(pcmStereo, fs, bit);
        int bytePer = Math.abs(bit) / 8;
        long dataLen = (long) pcmStereo.length * bytePer;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        tulisAscii(o, "caff");
        be16(o, 1); be16(o, 0); // versi, flags berkas
        tulisAscii(o, "desc");
        be64(o, 32);
        be64(o, Double.doubleToLongBits(fs));
        tulisAscii(o, "lpcm");
        be32(o, bit < 0 ? 3 : 2); // float|LE atau LE
        be32(o, bytePer * 2);     // byte per paket (1 frame stereo)
        be32(o, 1);               // frame per paket
        be32(o, 2);               // kanal
        be32(o, Math.abs(bit));   // bit per kanal
        tulisAscii(o, "data");
        be64(o, dataLen + 4);
        be32(o, 0);               // edit count
        for (float v : pcmStereo) tulisSampel(o, v, bit, false, false);
        return o.toByteArray();
    }

    /** Wave64: GUID riff/wave/fmt/data, ukuran u64, sejajar 8. */
    public static byte[] tulisW64(float[] pcmStereo, int fs, int bit) {
        periksa(pcmStereo, fs, bit);
        int bytePer = Math.abs(bit) / 8;
        long dataLen = (long) pcmStereo.length * bytePer;
        long ukuranFmt = 24 + 16;
        long ukuranData = 24 + dataLen;
        long total = 40 + ukuranFmt + ukuranData
                + ((ukuranData & 7) != 0 ? 8 - (ukuranData & 7) : 0);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        tulisGuid(o, "riff");
        le64(o, total);
        tulisGuid(o, "wave");
        tulisGuid(o, "fmt ");
        le64(o, ukuranFmt);
        le16(o, bit < 0 ? 3 : 1);
        le16(o, 2);
        le32(o, fs);
        le32(o, (long) fs * 2 * bytePer);
        le16(o, 2 * bytePer);
        le16(o, Math.abs(bit));
        tulisGuid(o, "data");
        le64(o, ukuranData);
        for (float v : pcmStereo) tulisSampel(o, v, bit, false, bit == 8);
        while (o.size() < total) o.write(0);
        return o.toByteArray();
    }

    /**
     * VOC blok tipe 9 (fs/bit/kanal eksplisit). VOC hanya jujur
     * untuk 8-bit tak bertanda dan 16-bit; bit lain ditolak jelas.
     */
    public static byte[] tulisVoc(float[] pcmStereo, int fs, int bit) {
        if (bit != 8 && bit != 16)
            throw new IllegalArgumentException(
                    "VOC hanya 8/16-bit, bukan " + bit);
        periksa(pcmStereo, fs, bit);
        int bytePer = bit / 8;
        long dataLen = (long) pcmStereo.length * bytePer;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        tulisAscii(o, "Creative Voice File");
        o.write(0x1A);            // penanda akhir tanda tangan (20 byte)
        le16(o, 26);              // ukuran kepala
        le16(o, 0x0114);          // versi 1.20
        le16(o, (~0x0114 + 0x1234) & 0xFFFF); // checksum versi
        o.write(9);               // blok data tipe 9
        long lenBlok = 12 + dataLen;
        o.write((int) lenBlok & 0xFF);
        o.write((int) (lenBlok >> 8) & 0xFF);
        o.write((int) (lenBlok >> 16) & 0xFF);
        le32(o, fs);
        o.write(bit);
        o.write(2);               // kanal
        le16(o, bit == 16 ? 4 : 0); // codec
        le32(o, 0);               // cadangan
        for (float v : pcmStereo) tulisSampel(o, v, bit, false, bit == 8);
        o.write(0);               // terminator
        return o.toByteArray();
    }

    private static void tulisGuid(ByteArrayOutputStream o, String empat) {
        tulisAscii(o, empat);
        byte[] sisa = {(byte) 0xF3, (byte) 0xAC, (byte) 0xD3, 0x11,
                (byte) 0x8C, (byte) 0xD1, 0x00, (byte) 0xC0,
                0x4F, (byte) 0x8E, (byte) 0xDB, (byte) 0x8A};
        // GUID riff memakai sisa berbeda dari GUID chunk lain.
        if (empat.equals("riff"))
            sisa = new byte[]{0x2E, (byte) 0x91, (byte) 0xCF, 0x11,
                    (byte) 0xA5, (byte) 0xD6, 0x28, (byte) 0xDB,
                    0x04, (byte) 0xC1, 0x00, 0x00};
        o.write(sisa, 0, 12);
    }

    private static void tulisSampel(ByteArrayOutputStream o, float v,
                                    int bit, boolean bigEndian,
                                    boolean delapanTakBertanda) {
        double c = Math.max(-1, Math.min(1, v));
        if (bit == -32) {
            int x = Float.floatToIntBits((float) c);
            if (bigEndian) be32(o, x & 0xFFFFFFFFL); else le32(o, x & 0xFFFFFFFFL);
            return;
        }
        if (bit == -64) {
            long x = Double.doubleToLongBits(c);
            if (bigEndian) be64(o, x); else le64(o, x);
            return;
        }
        if (bit == 8) {
            o.write(delapanTakBertanda
                    ? (int) Math.round((c + 1) * 127.5)
                    : (int) Math.round(c * 127) & 0xFF);
            return;
        }
        long skala = (1L << (bit - 1)) - 1;
        long s = Math.round(c * skala);
        int bytePer = bit / 8;
        if (bigEndian) {
            for (int i = bytePer - 1; i >= 0; i--)
                o.write((int) (s >> (8 * i)) & 0xFF);
        } else {
            for (int i = 0; i < bytePer; i++)
                o.write((int) (s >> (8 * i)) & 0xFF);
        }
    }

    private static void tulisAscii(ByteArrayOutputStream o, String s) {
        byte[] b = s.getBytes(StandardCharsets.US_ASCII);
        o.write(b, 0, b.length);
    }

    private static void le16(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF); o.write((v >> 8) & 0xFF);
    }

    private static void be16(ByteArrayOutputStream o, int v) {
        o.write((v >> 8) & 0xFF); o.write(v & 0xFF);
    }

    private static void le32(ByteArrayOutputStream o, long v) {
        for (int i = 0; i < 4; i++) o.write((int) (v >> (8 * i)) & 0xFF);
    }

    private static void be32(ByteArrayOutputStream o, long v) {
        for (int i = 3; i >= 0; i--) o.write((int) (v >> (8 * i)) & 0xFF);
    }

    private static void le64(ByteArrayOutputStream o, long v) {
        for (int i = 0; i < 8; i++) o.write((int) (v >> (8 * i)) & 0xFF);
    }

    private static void be64(ByteArrayOutputStream o, long v) {
        for (int i = 7; i >= 0; i--) o.write((int) (v >> (8 * i)) & 0xFF);
    }
}
