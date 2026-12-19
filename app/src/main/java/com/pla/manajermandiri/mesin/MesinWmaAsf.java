package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.List;

/**
 * Wadah ASF untuk enkoder WMA (MesinWmaEkspor): kepala berkas,
 * properti aliran WMA2, dan satu paket per superframe.
 * Dipisah agar tiap berkas di bawah 450 baris.
 */
final class MesinWmaAsf extends MesinEksporBantu {
    private MesinWmaAsf() {}

    private static final int FRAME = 2048;

    private static void guid(ByteArrayOutputStream o, String hex) {
        for (int i = 0; i < hex.length(); i += 2)
            o.write(Integer.parseInt(hex.substring(i, i + 2), 16));
    }

    private static void le64(ByteArrayOutputStream o, long v) {
        for (int i = 0; i < 8; i++) o.write((int) (v >> (8 * i)) & 0xFF);
    }

    static byte[] wadahAsf(List<byte[]> bingkai, int kbps, int fs,
            int blockAlign, long jumlahSampel) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try {
            tulisKepala(o, bingkai.size(), kbps, fs, blockAlign, jumlahSampel);
            for (int i = 0; i < bingkai.size(); i++)
                tulisPaket(o, i, bingkai.get(i), fs, blockAlign);
        } catch (IOException e) { throw new RuntimeException(e); }
        return o.toByteArray();
    }

    /** Kepala ASF (ukuran diketahui dari jumlah paket). */
    static void tulisKepala(OutputStream keluar, long n, int kbps, int fs,
            int blockAlign, long jumlahSampel) throws IOException {
        int ukuranPaket = blockAlign + 30;
        long durasi100 = jumlahSampel * 10000000L / fs;
        int ukuranKepala = 30 + 104 + 114;
        long ukuranData = 50L + (long) n * ukuranPaket;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        guid(o, "3026b2758e66cf11a6d900aa0062ce6c"); // Header
        le64(o, ukuranKepala); le32(o, 2); o.write(1); o.write(2);
        guid(o, "a1dcab8c47a9cf118ee400c00c205365"); // File Properties
        le64(o, 104);
        for (int i = 0; i < 16; i++) o.write(0);     // ID berkas
        le64(o, ukuranKepala + ukuranData);
        le64(o, 0);                                   // waktu buat
        le64(o, n);                                   // jumlah paket
        le64(o, durasi100);                           // durasi putar
        le64(o, durasi100);                           // durasi kirim
        le64(o, 0);                                   // preroll
        le32(o, 2);                                   // bendera: bisa dicari
        le32(o, ukuranPaket); le32(o, ukuranPaket);
        le32(o, kbps * 1000L);
        guid(o, "9107dcb7b7a9cf118ee600c00c205365"); // Stream Properties
        le64(o, 114);
        guid(o, "409e69f84d5bcf11a8fd00805f5c442b"); // jenis audio
        guid(o, "50cdc3bf8f61cf118bb200aa00b4e220"); // koreksi galat
        le64(o, 0); le32(o, 28); le32(o, 8);
        le16(o, 1); le32(o, 0);                       // nomor aliran 1
        le16(o, 0x161); le16(o, 2); le32(o, fs);      // WAVEFORMATEX WMA2
        le32(o, kbps * 1000L / 8); le16(o, blockAlign);
        le16(o, 16); le16(o, 10);
        le32(o, 0); le16(o, 1); le32(o, 0);           // flags2=1: eksponen VLC
        byte[] ec = {1, (byte) 0xE7, 2, (byte) 0xE7, 2, 1, 0, 0};
        o.write(ec, 0, ec.length);
        guid(o, "3626b2758e66cf11a6d900aa0062ce6c"); // Data
        le64(o, ukuranData);
        for (int i = 0; i < 16; i++) o.write(0);
        le64(o, n); le16(o, 0x0101);
        keluar.write(o.toByteArray());
    }

    static void tulisPaket(OutputStream keluar, long i, byte[] fr,
            int fs, int blockAlign) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int pts = (int) (i * FRAME * 1000 / fs);
        int dur = FRAME * 1000 / fs;
        o.write(0x82); o.write(0); o.write(0);
        o.write(0x09); o.write(0x5D); o.write(0);
        le32(o, pts); le16(o, dur);
        o.write(0x81);
        o.write(0x81);
        o.write((int) i & 0xFF);
        le32(o, 0);
        o.write(8);
        le32(o, blockAlign); le32(o, pts);
        le16(o, blockAlign);
        o.write(fr, 0, fr.length);
        keluar.write(o.toByteArray());
    }

}
