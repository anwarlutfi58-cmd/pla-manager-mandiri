package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;

/** Ekstrak 7z dan baca kepalanya (kepala terkode dibongkar
 *  lalu dibaca ulang); pintu masuknya
 *  {@link MesinArsipRar7z}, rincian info kepala di
 *  {@link Arsip7zInfo}, dekode folder di
 *  {@link Arsip7zDekode}. */
final class Arsip7z {
    private Arsip7z() {}

    static int ekstrak7z(File arsip, File tujuan, MesinArsipRar7z.Konteks konteks)
            throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(arsip, "r")) {
            if (raf.length() < 32)
                throw new IOException("Arsip 7z terpotong (kepala tanda tangan).");
            byte[] kepalaTanda = new byte[32];
            raf.readFully(kepalaTanda);
            long geserKepala = MesinArsipRar7z.u64le(kepalaTanda, 12);
            long ukuranKepala = MesinArsipRar7z.u64le(kepalaTanda, 20);
            if (ukuranKepala < 1 || ukuranKepala > 256L * 1024 * 1024
                    || 32 + geserKepala + ukuranKepala > raf.length())
                throw new IOException("Arsip 7z rusak (letak kepala berikutnya).");
            byte[] kepalaMentah = new byte[(int) ukuranKepala];
            raf.seek(32 + geserKepala);
            raf.readFully(kepalaMentah);
            Kepala7z kepala = bacaKepala7z(arsip, raf, kepalaMentah, 0, konteks);
            if (kepala.aliran == null) {
                // Hanya folder/berkas kosong tanpa aliran data.
                int jumlahKosong = 0;
                for (Berkas7z b : kepala.berkas) {
                    if (b.anti) continue;
                    File keluar = MesinArsipRar7z.berkasAman(tujuan, b.nama);
                    if (b.folder) {
                        keluar.mkdirs();
                    } else {
                        File induk = keluar.getParentFile();
                        if (induk != null) induk.mkdirs();
                        try (OutputStream out = new FileOutputStream(keluar)) {
                            // berkas kosong
                        }
                        jumlahKosong++;
                    }
                }
                if (jumlahKosong == 0)
                    throw new IOException("Arsip 7z tidak berisi berkas.");
                return jumlahKosong;
            }
            // Bagi subaliran folder ke berkas yang punya aliran, berurutan.
            int indeksBerkasAliran = 0;
            List<Berkas7z> beraliran = new ArrayList<>();
            for (Berkas7z b : kepala.berkas)
                if (b.adaAliran && !b.anti) beraliran.add(b);
            for (int fi = 0; fi < kepala.aliran.folder.size(); fi++) {
                Folder7z f = kepala.aliran.folder.get(fi);
                for (int si = 0; si < f.jumlahSub; si++) {
                    if (indeksBerkasAliran >= beraliran.size())
                        throw new IOException("Arsip 7z rusak (subaliran "
                                + "lebih banyak daripada berkas).");
                    Berkas7z b = beraliran.get(indeksBerkasAliran++);
                    b.ukuran = f.ukuranSub[si];
                    b.crc = f.crcSub[si];
                    b.adaCrc = f.adaCrcSub[si];
                    b.indeksFolder = fi;
                }
            }
            if (indeksBerkasAliran != beraliran.size())
                throw new IOException("Arsip 7z rusak (berkas beraliran "
                        + "lebih banyak daripada subaliran).");
            // Periksa semua nama dulu sebelum menulis apa pun.
            int jumlah = 0;
            for (Berkas7z b : kepala.berkas) {
                if (b.anti) continue;
                File keluar = MesinArsipRar7z.berkasAman(tujuan, b.nama);
                if (b.folder) {
                    keluar.mkdirs();
                } else if (!b.adaAliran) {
                    File induk = keluar.getParentFile();
                    if (induk != null) induk.mkdirs();
                    try (OutputStream out = new FileOutputStream(keluar)) {
                        // berkas kosong tanpa aliran
                    }
                    jumlah++;
                }
            }
            long geserPaket = 0;
            int indeksPaketGlobal = 0;
            for (int fi = 0; fi < kepala.aliran.folder.size(); fi++) {
                Folder7z f = kepala.aliran.folder.get(fi);
                int jumlahPaket = f.daftarMasukPaket.length;
                if (indeksPaketGlobal + jumlahPaket
                        > kepala.aliran.ukuranPaket.length)
                    throw new IOException("Arsip 7z rusak (aliran paket kurang).");
                long[] posisiPaket = new long[jumlahPaket];
                long[] ukuranPaket = new long[jumlahPaket];
                for (int i = 0; i < jumlahPaket; i++) {
                    ukuranPaket[i] =
                            kepala.aliran.ukuranPaket[indeksPaketGlobal++];
                    posisiPaket[i] = 32 + kepala.aliran.posPaket + geserPaket;
                    geserPaket += ukuranPaket[i];
                }
                List<Berkas7z> isiFolder = new ArrayList<>();
                for (Berkas7z b : beraliran)
                    if (b.indeksFolder == fi) isiFolder.add(b);
                PemisahBerkas7z pemisah = new PemisahBerkas7z(tujuan, isiFolder);
                Arsip7zDekode.dekodeFolder7z(arsip, posisiPaket, ukuranPaket, f, pemisah,
                        konteks);
                long crcFolder = pemisah.selesai();
                if (f.adaCrc && crcFolder != f.crc)
                    throw new IOException("CRC32 folder 7z tidak cocok; "
                            + "arsip rusak.");
                jumlah += isiFolder.size();
            }
            if (jumlah == 0)
                throw new IOException("Arsip 7z tidak berisi berkas.");
            return jumlah;
        }
    }

    /** Baca kepala 7z; kepala terkode (0x17) dibongkar lalu dibaca ulang. */
    static Kepala7z bacaKepala7z(File arsip, RandomAccessFile raf,
            byte[] mentah, int kedalaman, MesinArsipRar7z.Konteks konteks)
            throws IOException {
        if (kedalaman > 4)
            throw new IOException("Kepala 7z terkode bertumpuk terlalu dalam.");
        PembacaVintArsip p = new PembacaVintArsip(mentah);
        int id = p.byteBerikut();
        if (id == 0x17) { // kEncodedHeader
            InfoAliran7z aliran = Arsip7zInfo.bacaInfoAliran7z(p);
            ByteArrayOutputStream hasil = new ByteArrayOutputStream();
            long geserPaket = 0;
            int indeksPaket = 0;
            for (int fi = 0; fi < aliran.folder.size(); fi++) {
                Folder7z f = aliran.folder.get(fi);
                if (f.ukuranBongkar > 256L * 1024 * 1024)
                    throw new IOException("Kepala 7z terkode terlalu besar.");
                int jumlahPaket = f.daftarMasukPaket.length;
                if (indeksPaket + jumlahPaket > aliran.ukuranPaket.length)
                    throw new IOException("Arsip 7z rusak (aliran paket kepala).");
                long[] posisiPaket = new long[jumlahPaket];
                long[] ukuranPaket = new long[jumlahPaket];
                for (int i = 0; i < jumlahPaket; i++) {
                    ukuranPaket[i] = aliran.ukuranPaket[indeksPaket++];
                    posisiPaket[i] = 32 + aliran.posPaket + geserPaket;
                    geserPaket += ukuranPaket[i];
                }
                CRC32 crc = new CRC32();
                OutputStream pembungkus = new OutputStream() {
                    @Override public void write(int b) {
                        hasil.write(b);
                        crc.update(b);
                    }
                    @Override public void write(byte[] b, int off, int len) {
                        hasil.write(b, off, len);
                        crc.update(b, off, len);
                    }
                };
                Arsip7zDekode.dekodeFolder7z(arsip, posisiPaket, ukuranPaket, f,
                        pembungkus, konteks);
                if (f.adaCrc && crc.getValue() != f.crc)
                    throw new IOException("CRC32 kepala 7z terkode tidak "
                            + "cocok; arsip rusak.");
            }
            return bacaKepala7z(arsip, raf, hasil.toByteArray(),
                    kedalaman + 1, konteks);
        }
        if (id != 0x01) // kHeader
            throw new IOException("Arsip 7z rusak (kepala diawali 0x"
                    + MesinArsipRar7z.hex((byte) id) + ").");
        Kepala7z kepala = new Kepala7z();
        while (true) {
            int sub = p.byteBerikut();
            if (sub == 0x00) break;
            if (sub == 0x04) { // kMainStreamsInfo
                kepala.aliran = Arsip7zInfo.bacaInfoAliran7z(p,
                        kepala.dataTambahan);
            } else if (sub == 0x05) { // kFilesInfo
                Arsip7zInfo.bacaInfoBerkas7z(p, kepala);
            } else if (sub == 0x02) { // kArchiveProperties
                while (true) {
                    int idSifat = p.byteBerikut();
                    if (idSifat == 0x00) break;
                    long ukuran = p.uint64();
                    p.ambil((int) ukuran);
                }
            } else if (sub == 0x03) { // kAdditionalStreamsInfo
                // Aliran tambahan memuat data eksternal (nama,
                // folder, atribut); bongkar foldernya sekarang.
                InfoAliran7z tambahan =
                        Arsip7zInfo.bacaInfoAliran7z(p);
                kepala.dataTambahan = new byte[tambahan.folder.size()][];
                long geser = 0;
                int indeksPaket = 0;
                for (int fi = 0; fi < tambahan.folder.size(); fi++) {
                    Folder7z f = tambahan.folder.get(fi);
                    if (f.ukuranBongkar > 256L * 1024 * 1024)
                        throw new IOException("Aliran tambahan 7z "
                                + "terlalu besar.");
                    int jumlahPaket = f.daftarMasukPaket.length;
                    if (indeksPaket + jumlahPaket
                            > tambahan.ukuranPaket.length)
                        throw new IOException("Arsip 7z rusak (aliran "
                                + "paket tambahan).");
                    long[] posisiPaket = new long[jumlahPaket];
                    long[] ukuranPaket = new long[jumlahPaket];
                    for (int i = 0; i < jumlahPaket; i++) {
                        ukuranPaket[i] =
                                tambahan.ukuranPaket[indeksPaket++];
                        posisiPaket[i] = 32 + tambahan.posPaket + geser;
                        geser += ukuranPaket[i];
                    }
                    ByteArrayOutputStream hasil =
                            new ByteArrayOutputStream();
                    CRC32 crc = new CRC32();
                    OutputStream pembungkus = new OutputStream() {
                        @Override public void write(int b) {
                            hasil.write(b);
                            crc.update(b);
                        }
                        @Override public void write(byte[] b, int off,
                                int len) {
                            hasil.write(b, off, len);
                            crc.update(b, off, len);
                        }
                    };
                    Arsip7zDekode.dekodeFolder7z(arsip, posisiPaket,
                            ukuranPaket, f, pembungkus, konteks);
                    if (f.adaCrc && crc.getValue() != f.crc)
                        throw new IOException("CRC32 aliran tambahan 7z "
                                + "tidak cocok; arsip rusak.");
                    kepala.dataTambahan[fi] = hasil.toByteArray();
                }
            } else {
                throw new IOException("Arsip 7z rusak (bagian kepala 0x"
                        + MesinArsipRar7z.hex((byte) sub) + " tidak dikenal).");
            }
        }
        return kepala;
    }
}
