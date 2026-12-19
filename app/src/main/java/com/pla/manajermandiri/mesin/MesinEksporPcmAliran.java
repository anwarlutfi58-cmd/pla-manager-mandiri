package com.pla.manajermandiri.mesin;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** Penulis wadah PCM bertahap (WAV/AIFF/AU/CAF/W64/VOC): kepala
 * ditulis dari total frame yang sudah diketahui, sampel dialirkan
 * blok demi blok dari Sumber. Lagu berapa pun panjangnya tidak
 * ditampung utuh di RAM dan tidak ada batas buatan durasi/ukuran
 * (ukuran WAV/AIFF di atas 4 GB tetap ditulis apa adanya pada
 * medan 32-bit sesuai formatnya; W64/CAF 64-bit penuh). */
public final class MesinEksporPcmAliran {
    private MesinEksporPcmAliran() {}

    private static OutputStream buka(File tujuan) throws IOException {
        return new BufferedOutputStream(new FileOutputStream(tujuan), 65536);
    }

    private static void ascii(OutputStream o, String s) throws IOException {
        o.write(s.getBytes(StandardCharsets.US_ASCII));
    }
    private static void le16(OutputStream o, int v) throws IOException {
        o.write(v & 0xFF); o.write((v >> 8) & 0xFF);
    }
    private static void be16(OutputStream o, int v) throws IOException {
        o.write((v >> 8) & 0xFF); o.write(v & 0xFF);
    }
    private static void le32(OutputStream o, long v) throws IOException {
        for (int i = 0; i < 4; i++) o.write((int) (v >> (8 * i)) & 0xFF);
    }
    private static void be32(OutputStream o, long v) throws IOException {
        for (int i = 3; i >= 0; i--) o.write((int) (v >> (8 * i)) & 0xFF);
    }
    private static void le64(OutputStream o, long v) throws IOException {
        for (int i = 0; i < 8; i++) o.write((int) (v >> (8 * i)) & 0xFF);
    }
    private static void be64(OutputStream o, long v) throws IOException {
        for (int i = 7; i >= 0; i--) o.write((int) (v >> (8 * i)) & 0xFF);
    }

    /** Sampel dialirkan blok demi blok: satu blok 8192 frame
     * dibaca sekali lalu dikonversi ke satu buffer byte besar dan
     * ditulis sekali (bukan OutputStream.write per byte, yang
     * membuat WAV lagu panjang lambat). Konversi per format
     * dipilih SEKALI di luar lingkaran sampel; jepit/pembulatan/
     * urutan byte sama persis penulis lama, jadi byte hasil
     * identik untuk semua format PCM (WAV/AIFF/AU/CAF/W64/VOC,
     * 8/16/24/32-bit dan float 32/64, LE/BE). Memori tetap:
     * buffer float 64 KB + buffer byte maks 128 KB (64-bit),
     * berapa pun panjang lagu. */
    private static void aliranSampel(MesinSumberPcm.Sumber s, OutputStream o,
                                     int bit, boolean be,
                                     boolean delapanTakBertanda,
                                     MesinSumberPcm.Kemajuan kemajuan)
            throws IOException {
        final int blok = 8192;
        float[] buf = new float[blok * 2];
        int bytePer = Math.abs(bit) / 8;
        byte[] keluar = new byte[blok * 2 * bytePer];
        long skala = bit > 8 ? (1L << (bit - 1)) - 1 : 0;
        long total = s.totalFrame(), pos = 0;
        while (pos < total) {
            int n = s.baca(pos, buf, blok);
            if (n <= 0) break;
            int sampel = n * 2, j = 0;
            if (bit == 8) {
                if (delapanTakBertanda) {
                    for (int i = 0; i < sampel; i++) {
                        double c = Math.max(-1, Math.min(1, buf[i]));
                        keluar[j++] = (byte) Math.round((c + 1) * 127.5);
                    }
                } else {
                    for (int i = 0; i < sampel; i++) {
                        double c = Math.max(-1, Math.min(1, buf[i]));
                        keluar[j++] = (byte) Math.round(c * 127);
                    }
                }
            } else if (bit == -32) {
                for (int i = 0; i < sampel; i++) {
                    double c = Math.max(-1, Math.min(1, buf[i]));
                    int x = Float.floatToIntBits((float) c);
                    if (be) {
                        keluar[j++] = (byte) (x >> 24);
                        keluar[j++] = (byte) (x >> 16);
                        keluar[j++] = (byte) (x >> 8);
                        keluar[j++] = (byte) x;
                    } else {
                        keluar[j++] = (byte) x;
                        keluar[j++] = (byte) (x >> 8);
                        keluar[j++] = (byte) (x >> 16);
                        keluar[j++] = (byte) (x >> 24);
                    }
                }
            } else if (bit == -64) {
                for (int i = 0; i < sampel; i++) {
                    double c = Math.max(-1, Math.min(1, buf[i]));
                    long x = Double.doubleToLongBits(c);
                    if (be) {
                        for (int b = 7; b >= 0; b--)
                            keluar[j++] = (byte) (x >> (8 * b));
                    } else {
                        for (int b = 0; b < 8; b++)
                            keluar[j++] = (byte) (x >> (8 * b));
                    }
                }
            } else if (bytePer == 2) {
                for (int i = 0; i < sampel; i++) {
                    double c = Math.max(-1, Math.min(1, buf[i]));
                    long v = Math.round(c * skala);
                    if (be) {
                        keluar[j++] = (byte) (v >> 8);
                        keluar[j++] = (byte) v;
                    } else {
                        keluar[j++] = (byte) v;
                        keluar[j++] = (byte) (v >> 8);
                    }
                }
            } else if (bytePer == 3) {
                for (int i = 0; i < sampel; i++) {
                    double c = Math.max(-1, Math.min(1, buf[i]));
                    long v = Math.round(c * skala);
                    if (be) {
                        keluar[j++] = (byte) (v >> 16);
                        keluar[j++] = (byte) (v >> 8);
                        keluar[j++] = (byte) v;
                    } else {
                        keluar[j++] = (byte) v;
                        keluar[j++] = (byte) (v >> 8);
                        keluar[j++] = (byte) (v >> 16);
                    }
                }
            } else if (bytePer == 4) { // 32-bit bulat
                for (int i = 0; i < sampel; i++) {
                    double c = Math.max(-1, Math.min(1, buf[i]));
                    long v = Math.round(c * skala);
                    if (be) {
                        keluar[j++] = (byte) (v >> 24);
                        keluar[j++] = (byte) (v >> 16);
                        keluar[j++] = (byte) (v >> 8);
                        keluar[j++] = (byte) v;
                    } else {
                        keluar[j++] = (byte) v;
                        keluar[j++] = (byte) (v >> 8);
                        keluar[j++] = (byte) (v >> 16);
                        keluar[j++] = (byte) (v >> 24);
                    }
                }
            } else { // bit tak lazim: jalur umum persis lama
                for (int i = 0; i < sampel; i++) {
                    double c = Math.max(-1, Math.min(1, buf[i]));
                    long v = Math.round(c * skala);
                    if (be) {
                        for (int b = bytePer - 1; b >= 0; b--)
                            keluar[j++] = (byte) (v >> (8 * b));
                    } else {
                        for (int b = 0; b < bytePer; b++)
                            keluar[j++] = (byte) (v >> (8 * b));
                    }
                }
            }
            o.write(keluar, 0, j);
            pos += n;
            if (kemajuan != null && total > 0)
                kemajuan.lapor((int) (pos * 100 / total));
        }
    }

    public static void tulisWav(MesinSumberPcm.Sumber s, int fs, int bit,
                                File tujuan, MesinSumberPcm.Kemajuan k)
            throws IOException {
        int bitNyata = Math.abs(bit), bytePer = bitNyata / 8;
        long dataLen = s.totalFrame() * 2L * bytePer;
        try (OutputStream o = buka(tujuan)) {
            ascii(o, "RIFF"); le32(o, 36 + dataLen);
            ascii(o, "WAVEfmt "); le32(o, 16);
            le16(o, bit < 0 ? 3 : 1); le16(o, 2); le32(o, fs);
            le32(o, (long) fs * 2 * bytePer); le16(o, 2 * bytePer);
            le16(o, bitNyata);
            ascii(o, "data"); le32(o, dataLen);
            aliranSampel(s, o, bit, false, bit == 8, k);
        }
    }

    public static void tulisAiff(MesinSumberPcm.Sumber s, int fs, int bit,
                                 File tujuan, MesinSumberPcm.Kemajuan k)
            throws IOException {
        if (bit != 8 && bit != 16 && bit != 24 && bit != 32
                && bit != -32 && bit != -64)
            throw new IllegalArgumentException("AIFF bit tidak sah: " + bit);
        boolean aifc = bit < 0;
        int bitNyata = Math.abs(bit), bytePer = bitNyata / 8;
        long totalFrame = s.totalFrame();
        long panjangData = totalFrame * 2L * bytePer;
        java.io.ByteArrayOutputStream comm = new java.io.ByteArrayOutputStream();
        be16(comm, 2); be32(comm, totalFrame); be16(comm, bitNyata);
        comm.write(MesinFlac.extended80(fs), 0, 10);
        if (aifc) {
            ascii(comm, bit == -32 ? "fl32" : "fl64");
            String nama = bit == -32 ? "Float 32" : "Float 64";
            comm.write(nama.length()); ascii(comm, nama);
            if ((1 + nama.length()) % 2 != 0) comm.write(0);
        }
        byte[] isiComm = comm.toByteArray();
        long ukuranForm = 4 + (aifc ? 12 : 0) + 8 + isiComm.length
                + 8 + 8 + panjangData + (panjangData % 2);
        try (OutputStream o = buka(tujuan)) {
            ascii(o, "FORM"); be32(o, ukuranForm);
            ascii(o, aifc ? "AIFC" : "AIFF");
            if (aifc) { ascii(o, "FVER"); be32(o, 4); be32(o, 0xA2805140L); }
            ascii(o, "COMM"); be32(o, isiComm.length);
            o.write(isiComm);
            ascii(o, "SSND"); be32(o, 8 + panjangData);
            be32(o, 0); be32(o, 0);
            aliranSampel(s, o, bit, true, false, k);
            if (panjangData % 2 != 0) o.write(0);
        }
    }

    public static void tulisAu(MesinSumberPcm.Sumber s, int fs, int bit,
                               File tujuan, MesinSumberPcm.Kemajuan k)
            throws IOException {
        int encoding = bit == 8 ? 2 : bit == 16 ? 3 : bit == 24 ? 4
                : bit == 32 ? 5 : bit == -32 ? 6 : 7;
        int bytePer = Math.abs(bit) / 8;
        try (OutputStream o = buka(tujuan)) {
            ascii(o, ".snd"); be32(o, 24);
            be32(o, s.totalFrame() * 2L * bytePer);
            be32(o, encoding); be32(o, fs); be32(o, 2);
            aliranSampel(s, o, bit, true, false, k);
        }
    }

    public static void tulisCaf(MesinSumberPcm.Sumber s, int fs, int bit,
                                File tujuan, MesinSumberPcm.Kemajuan k)
            throws IOException {
        int bytePer = Math.abs(bit) / 8;
        long dataLen = s.totalFrame() * 2L * bytePer;
        try (OutputStream o = buka(tujuan)) {
            ascii(o, "caff"); be16(o, 1); be16(o, 0);
            ascii(o, "desc"); be64(o, 32);
            be64(o, Double.doubleToLongBits(fs));
            ascii(o, "lpcm");
            be32(o, bit < 0 ? 3 : 2);
            be32(o, bytePer * 2); be32(o, 1); be32(o, 2);
            be32(o, Math.abs(bit));
            ascii(o, "data"); be64(o, dataLen + 4); be32(o, 0);
            aliranSampel(s, o, bit, false, false, k);
        }
    }

    private static void guid(OutputStream o, String empat) throws IOException {
        ascii(o, empat);
        byte[] sisa = empat.equals("riff")
                ? new byte[]{0x2E, (byte) 0x91, (byte) 0xCF, 0x11,
                        (byte) 0xA5, (byte) 0xD6, 0x28, (byte) 0xDB,
                        0x04, (byte) 0xC1, 0x00, 0x00}
                : new byte[]{(byte) 0xF3, (byte) 0xAC, (byte) 0xD3, 0x11,
                        (byte) 0x8C, (byte) 0xD1, 0x00, (byte) 0xC0,
                        0x4F, (byte) 0x8E, (byte) 0xDB, (byte) 0x8A};
        o.write(sisa);
    }

    public static void tulisW64(MesinSumberPcm.Sumber s, int fs, int bit,
                                File tujuan, MesinSumberPcm.Kemajuan k)
            throws IOException {
        int bytePer = Math.abs(bit) / 8;
        long dataLen = s.totalFrame() * 2L * bytePer;
        long ukuranFmt = 40, ukuranData = 24 + dataLen;
        long total = 40 + ukuranFmt + ukuranData
                + ((ukuranData & 7) != 0 ? 8 - (ukuranData & 7) : 0);
        try (OutputStream o = buka(tujuan)) {
            guid(o, "riff"); le64(o, total); guid(o, "wave");
            guid(o, "fmt "); le64(o, ukuranFmt);
            le16(o, bit < 0 ? 3 : 1); le16(o, 2); le32(o, fs);
            le32(o, (long) fs * 2 * bytePer); le16(o, 2 * bytePer);
            le16(o, Math.abs(bit));
            guid(o, "data"); le64(o, ukuranData);
            aliranSampel(s, o, bit, false, bit == 8, k);
            long tertulis = 40 + ukuranFmt + ukuranData;
            while (tertulis++ < total) o.write(0);
        }
    }

    public static void tulisVoc(MesinSumberPcm.Sumber s, int fs, int bit,
                                File tujuan, MesinSumberPcm.Kemajuan k)
            throws IOException {
        if (bit != 8 && bit != 16)
            throw new IllegalArgumentException("VOC hanya 8/16-bit: " + bit);
        long dataLen = s.totalFrame() * 2L * (bit / 8);
        try (OutputStream o = buka(tujuan)) {
            ascii(o, "Creative Voice File");
            o.write(0x1A); le16(o, 26); le16(o, 0x0114);
            le16(o, (~0x0114 + 0x1234) & 0xFFFF);
            o.write(9);
            long lenBlok = 12 + dataLen;
            o.write((int) lenBlok & 0xFF);
            o.write((int) (lenBlok >> 8) & 0xFF);
            o.write((int) (lenBlok >> 16) & 0xFF);
            le32(o, fs); o.write(bit); o.write(2);
            le16(o, bit == 16 ? 4 : 0); le32(o, 0);
            aliranSampel(s, o, bit, false, bit == 8, k);
            o.write(0);
        }
    }
}
