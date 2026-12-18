package com.pla.manajermandiri.mesin;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.CheckedOutputStream;

/**
 * Ekstrak RAR dan 7z buatan sendiri (nol pustaka orang), pelengkap
 * {@link MesinArsip} yang menangani ZIP/TAR/GZ. Yang didukung:
 * RAR4 tersimpan dan terkompresi LZ/PPM (metode 0x30-0x35, versi
 * algoritma 29, solid, saringan Delta/E8/E8E9/RGB/Audio), RAR5
 * tersimpan dan terkompresi (metode 0-5, solid), dan 7z folder
 * graf penyandi umum multi-aliran dengan penyandi Copy, LZMA,
 * LZMA2, Deflate, BZip2 (termasuk blok acak lama), BCJ2, PPMd,
 * saringan Delta, BCJ x86 dan BCJ IA64, serta AES-256 berkunci
 * sandi (termasuk kepala terenkripsi) bila sandi diberikan.
 * Varian yang belum terbukti (saringan Itanium RAR4,
 * multi-volume, kepala RAR terenkripsi) ditolak dengan IOException
 * berbahasa Indonesia yang menyebut variannya persis. Jalur keluar
 * folder tujuan (../, zip-slip) ditolak. CRC32 berkas diperiksa
 * bila arsip menyediakannya. Ekstrak menggabung ke folder tujuan
 * dan menimpa berkas yang sudah ada, persis MesinArsip.
 */
public final class MesinArsipRar7z {
    private MesinArsipRar7z() {}

    /** Arsip 7z AES-256 memerlukan kata sandi yang belum diberikan. */
    public static final class PerluSandiException extends IOException {
        public PerluSandiException(String pesan) { super(pesan); }
    }

    /** Kata sandi yang diberikan tidak membuka arsip 7z AES-256. */
    public static final class SandiSalahException extends IOException {
        public SandiSalahException(String pesan) { super(pesan); }
    }

    /** Keadaan bersama satu ekstrak: sandi dan tanda AES ditemui. */
    static final class Konteks {
        final char[] sandi;
        boolean adaAes;
        Konteks(char[] sandi) { this.sandi = sandi; }
    }

    /** Ekstrak arsip RAR/7z ke folder tujuan. Mengembalikan jumlah berkas. */
    public static int ekstrak(File arsip, File tujuan) throws IOException {
        return ekstrak(arsip, tujuan, null);
    }

    /**
     * Ekstrak dengan kata sandi untuk 7z AES-256 (null = belum ada
     * sandi; arsip terkunci lalu melempar {@link PerluSandiException},
     * sandi yang tidak membuka melempar {@link SandiSalahException}).
     */
    public static int ekstrak(File arsip, File tujuan, char[] sandi)
            throws IOException {
        Konteks konteks = new Konteks(sandi);
        try {
            return ekstrakDalam(arsip, tujuan, konteks);
        } catch (PerluSandiException | SandiSalahException e) {
            throw e;
        } catch (IOException e) {
            // AES dibuka dengan sandi tetapi isinya tidak utuh:
            // penyebabnya sandi salah (atau arsip rusak). Penolakan
            // varian dan jalur berbahaya tetap apa adanya.
            String pesan = e.getMessage() == null ? "" : e.getMessage();
            if (sandi != null && konteks.adaAes
                    && !pesan.contains("belum bisa")
                    && !pesan.contains("jalur berbahaya"))
                throw new SandiSalahException("Kata sandi arsip salah "
                        + "atau arsip 7z AES-256 rusak; arsip belum "
                        + "bisa dibuka.");
            throw e;
        }
    }

    private static int ekstrakDalam(File arsip, File tujuan,
            Konteks konteks) throws IOException {
        byte[] tanda = new byte[8];
        int baca = 0;
        try (InputStream in = new FileInputStream(arsip)) {
            int n;
            while (baca < tanda.length
                    && (n = in.read(tanda, baca, tanda.length - baca)) > 0)
                baca += n;
        }
        tujuan.mkdirs();
        if (!tujuan.isDirectory())
            throw new IOException("Folder tujuan tidak bisa dibuat: " + tujuan);
        // RAR4: 52 61 72 21 1A 07 00 ; RAR5: ... 07 01 00
        if (baca >= 7 && tanda[0] == 0x52 && tanda[1] == 0x61
                && tanda[2] == 0x72 && tanda[3] == 0x21
                && tanda[4] == 0x1A && tanda[5] == 0x07) {
            if (tanda[6] == 0x00) return ekstrakRar4(arsip, tujuan);
            if (baca >= 8 && tanda[6] == 0x01 && tanda[7] == 0x00)
                return ekstrakRar5(arsip, tujuan);
            throw new IOException("Varian RAR tidak dikenal (tanda tangan "
                    + "52 61 72 21 1A 07 " + hex(tanda[6]) + ") belum bisa "
                    + "diekstrak mesin mandiri.");
        }
        // 7z: 37 7A BC AF 27 1C
        if (baca >= 6 && tanda[0] == 0x37 && tanda[1] == 0x7A
                && tanda[2] == (byte) 0xBC && tanda[3] == (byte) 0xAF
                && tanda[4] == 0x27 && tanda[5] == 0x1C)
            return ekstrak7z(arsip, tujuan, konteks);
        throw new IOException("Arsip ini bukan RAR/7z (tanda tangannya "
                + "tidak cocok) sehingga tidak bisa diekstrak mesin "
                + "arsip RAR/7z mandiri.");
    }

    static String hex(byte b) {
        return String.format("%02X", b & 0xFF);
    }

    /** Berkas di dalam folder tujuan; jalur melarikan diri ditolak. */
    static File berkasAman(File tujuan, String nama) throws IOException {
        String bersih = nama.replace('\\', '/');
        while (bersih.startsWith("/")) bersih = bersih.substring(1);
        File keluar = new File(tujuan, bersih);
        String akar = tujuan.getCanonicalPath();
        String jalur = keluar.getCanonicalPath();
        if (!jalur.equals(akar) && !jalur.startsWith(akar + File.separator))
            throw new IOException("Arsip berisi jalur berbahaya: " + nama);
        return keluar;
    }

    /** Salin tepat {@code ukuran} byte; kembalikan CRC32 isinya. */
    static long salinTepat(InputStream in, OutputStream out, long ukuran)
            throws IOException {
        CRC32 crc = new CRC32();
        byte[] buf = new byte[16384];
        long sisa = ukuran;
        while (sisa > 0) {
            int r = in.read(buf, 0, (int) Math.min(buf.length, sisa));
            if (r < 0)
                throw new IOException("Arsip terpotong: data berkas kurang "
                        + sisa + " byte.");
            out.write(buf, 0, r);
            crc.update(buf, 0, r);
            sisa -= r;
        }
        return crc.getValue();
    }

    /** Aliran keluaran yang membuang semua byte (keadaan solid tetap jalan). */
    static OutputStream aliranBuang() {
        return new OutputStream() {
            @Override public void write(int b) {}
            @Override public void write(byte[] b, int off, int len) {}
        };
    }

    static void lewatiTepat(InputStream in, long ukuran) throws IOException {
        byte[] buf = new byte[8192];
        long sisa = ukuran;
        while (sisa > 0) {
            long r = in.skip(sisa);
            if (r > 0) { sisa -= r; continue; }
            int b = in.read(buf, 0, (int) Math.min(buf.length, sisa));
            if (b < 0) return; // habis: blok berikut akan gagal dibaca
            sisa -= b;
        }
    }

    static byte[] bacaTepat(InputStream in, int ukuran) throws IOException {
        byte[] hasil = new byte[ukuran];
        int off = 0;
        while (off < ukuran) {
            int r = in.read(hasil, off, ukuran - off);
            if (r < 0)
                throw new IOException("Arsip terpotong di tengah kepala.");
            off += r;
        }
        return hasil;
    }

    static int u16le(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
    }

    static long u32le(byte[] b, int off) {
        return (b[off] & 0xFFL) | ((b[off + 1] & 0xFFL) << 8)
                | ((b[off + 2] & 0xFFL) << 16) | ((b[off + 3] & 0xFFL) << 24);
    }

    static long u64le(byte[] b, int off) {
        long v = 0;
        for (int i = 7; i >= 0; i--) v = (v << 8) | (b[off + i] & 0xFFL);
        return v;
    }

    // ================= RAR4 (tersimpan + terkompresi LZ) =================

    static int ekstrakRar4(File arsip, File tujuan) throws IOException {
        int jumlah = 0;
        boolean arsipSolid = false;
        DekoderRar4 dekoder = new DekoderRar4();
        try (InputStream in = new BufferedInputStream(
                new FileInputStream(arsip), 65536)) {
            lewatiTepat(in, 7); // tanda tangan = blok penanda 0x72
            while (true) {
                byte[] dasar = new byte[7];
                int baca = 0;
                while (baca < 7) {
                    int r = in.read(dasar, baca, 7 - baca);
                    if (r < 0) break;
                    baca += r;
                }
                if (baca == 0) break; // habis tanpa blok akhir: terima
                if (baca < 7)
                    throw new IOException("Arsip RAR4 terpotong di kepala blok.");
                int jenis = dasar[2] & 0xFF;
                int bendera = u16le(dasar, 3);
                int ukuranKepala = u16le(dasar, 5);
                if (ukuranKepala < 7)
                    throw new IOException("Kepala blok RAR4 rusak (ukuran "
                            + ukuranKepala + ").");
                long ukuranTambahan = 0;
                byte[] sisaKepala;
                if ((bendera & 0x8000) != 0) {
                    byte[] tambah = bacaTepat(in, 4);
                    ukuranTambahan = u32le(tambah, 0);
                    sisaKepala = bacaTepat(in, ukuranKepala - 7 - 4);
                } else {
                    sisaKepala = bacaTepat(in, ukuranKepala - 7);
                }
                if (jenis == 0x7B) break; // blok akhir
                if (jenis == 0x73) { // kepala utama
                    arsipSolid = (bendera & 0x0008) != 0;
                    if ((bendera & 0x0080) != 0)
                        throw new IOException("RAR4 dengan kepala terenkripsi "
                                + "(sandi) belum bisa diekstrak mesin mandiri.");
                    lewatiTepat(in, ukuranTambahan);
                    continue;
                }
                if (jenis != 0x74) { // komentar/subblok/lainnya: lewati
                    lewatiTepat(in, ukuranTambahan);
                    continue;
                }
                // Kepala berkas: ADD_SIZE adalah PACK_SIZE, jadi
                // sisaKepala mulai di UNP_SIZE (bukan PACK_SIZE).
                if (sisaKepala.length < 21)
                    throw new IOException("Kepala berkas RAR4 rusak.");
                long ukuranPaket = ukuranTambahan;
                long ukuranAsli = u32le(sisaKepala, 0);
                long crcBerkas = u32le(sisaKepala, 5);
                int versiUnp = sisaKepala[13] & 0xFF;
                int metode = sisaKepala[14] & 0xFF;
                int ukuranNama = u16le(sisaKepala, 15);
                int pos = 21;
                if ((bendera & 0x0100) != 0) { // berkas besar
                    if (sisaKepala.length < pos + 8 + ukuranNama)
                        throw new IOException("Kepala berkas RAR4 rusak.");
                    ukuranPaket |= u32le(sisaKepala, pos) << 32;
                    ukuranAsli |= u32le(sisaKepala, pos + 4) << 32;
                    pos += 8;
                }
                if (sisaKepala.length < pos + ukuranNama)
                    throw new IOException("Kepala berkas RAR4 rusak (nama).");
                byte[] namaMentah = new byte[ukuranNama];
                System.arraycopy(sisaKepala, pos, namaMentah, 0, ukuranNama);
                String nama = namaRar4(namaMentah, (bendera & 0x0200) != 0);
                boolean folder = (bendera & 0xE000) == 0xE000
                        || nama.endsWith("/") || nama.endsWith("\\");
                if ((bendera & 0x0004) != 0)
                    throw new IOException("RAR4 terenkripsi sandi (berkas \""
                            + nama + "\") belum bisa diekstrak mesin mandiri.");
                if ((bendera & 0x0003) != 0)
                    throw new IOException("RAR4 multi-volume (berkas \""
                            + nama + "\" terbelah antar volume) belum bisa "
                            + "diekstrak mesin mandiri.");
                if (folder) {
                    berkasAman(tujuan, nama).mkdirs();
                    lewatiTepat(in, ukuranPaket);
                    continue;
                }
                File keluar = berkasAman(tujuan, nama);
                boolean buang = keluar.getCanonicalPath()
                        .equals(tujuan.getCanonicalPath());
                if (!buang) {
                    File induk = keluar.getParentFile();
                    if (induk != null) induk.mkdirs();
                }
                // Semua berkas bukan folder lewat dekoder (termasuk
                // tersimpan dan kosong) supaya kamus solid utuh.
                boolean solid = arsipSolid && (bendera & 0x0010) != 0;
                CRC32 crc = new CRC32();
                OutputStream dasarKeluar = buang ? aliranBuang()
                        : new FileOutputStream(keluar);
                try (OutputStream out = new CheckedOutputStream(dasarKeluar, crc)) {
                    if (metode == 0x30 && versiUnp != 29) {
                        // Tersimpan versi lama: salin apa adanya.
                        if (ukuranPaket != ukuranAsli)
                            throw new IOException("Arsip RAR4 rusak: "
                                    + "ukuran tersimpan tidak sama dengan "
                                    + "ukuran asli berkas \"" + nama + "\".");
                        salinTepat(in, out, ukuranPaket);
                    } else {
                        dekoder.dekode(in, ukuranPaket, ukuranAsli, metode,
                                versiUnp, solid, out);
                    }
                }
                if (crc.getValue() != crcBerkas)
                    throw new IOException("CRC32 berkas \"" + nama
                            + "\" tidak cocok; arsip RAR4 rusak.");
                if (!buang) jumlah++;
            }
        }
        if (jumlah == 0)
            throw new IOException("Arsip RAR4 tidak berisi berkas.");
        return jumlah;
    }

    /**
     * Nama berkas RAR4. Tanpa bendera unicode nama dibaca apa adanya
     * (UTF-8, jatuh ke Latin-1 bila tidak sah). Dengan bendera unicode
     * nama berisi bagian ASCII, byte 0, lalu sandi unicode RAR:
     * byte tinggi bersama diikuti kelompok bendera 2 bit per huruf
     * (0 = byte rendah saja, 1 = byte rendah + byte tinggi bersama,
     * 2 = dua byte penuh, 3 = salin rentang dari bagian ASCII).
     */
    static String namaRar4(byte[] mentah, boolean unicode) {
        int nol = -1;
        for (int i = 0; i < mentah.length; i++)
            if (mentah[i] == 0) { nol = i; break; }
        if (!unicode || nol < 0) {
            int panjang = nol < 0 ? mentah.length : nol;
            return teksLonggar(mentah, 0, panjang);
        }
        if (nol + 1 >= mentah.length)
            return teksLonggar(mentah, 0, nol);
        int byteTinggi = mentah[nol + 1] & 0xFF;
        StringBuilder sb = new StringBuilder();
        int posSandi = nol + 2;
        int posAscii = 0;
        int bendera = 0;
        int bitBendera = 0;
        while (posSandi < mentah.length) {
            if (bitBendera == 0) {
                bendera = mentah[posSandi++] & 0xFF;
                bitBendera = 8;
            }
            bitBendera -= 2;
            int cara = (bendera >> bitBendera) & 3;
            if (cara == 0) {
                if (posSandi >= mentah.length) break;
                sb.append((char) (mentah[posSandi++] & 0xFF));
                posAscii++;
            } else if (cara == 1) {
                if (posSandi >= mentah.length) break;
                sb.append((char) ((mentah[posSandi++] & 0xFF)
                        | (byteTinggi << 8)));
                posAscii++;
            } else if (cara == 2) {
                if (posSandi + 1 >= mentah.length) break;
                sb.append((char) ((mentah[posSandi] & 0xFF)
                        | ((mentah[posSandi + 1] & 0xFF) << 8)));
                posSandi += 2;
                posAscii++;
            } else {
                if (posSandi >= mentah.length) break;
                int rentang = mentah[posSandi++] & 0xFF;
                for (int i = 0; i < rentang; i++) {
                    int c = posAscii < nol ? mentah[posAscii] & 0xFF : '?';
                    sb.append((char) (c | (byteTinggi << 8)));
                    posAscii++;
                }
            }
        }
        return sb.toString();
    }

    static String teksLonggar(byte[] b, int off, int panjang) {
        String s = new String(b, off, panjang, StandardCharsets.UTF_8);
        if (s.indexOf('\uFFFD') >= 0)
            s = new String(b, off, panjang, StandardCharsets.ISO_8859_1);
        return s;
    }

    // ================= RAR5 (tersimpan + terkompresi) =================

    /** Pembaca vint RAR5 / UINT64 7z dari larik byte. */
    static final class Pembaca {
        final byte[] b;
        int pos;
        final int akhir;

        Pembaca(byte[] b) { this(b, 0, b.length); }

        Pembaca(byte[] b, int pos, int akhir) {
            this.b = b; this.pos = pos; this.akhir = akhir;
        }

        int sisa() { return akhir - pos; }

        int byteBerikut() throws IOException {
            if (pos >= akhir)
                throw new IOException("Kepala arsip terpotong.");
            return b[pos++] & 0xFF;
        }

        byte[] ambil(int n) throws IOException {
            if (n < 0 || n > sisa())
                throw new IOException("Kepala arsip terpotong.");
            byte[] hasil = new byte[n];
            System.arraycopy(b, pos, hasil, 0, n);
            pos += n;
            return hasil;
        }

        /** Vint RAR5: 7 bit per byte, little-endian, bit tinggi = lanjut. */
        long vint() throws IOException {
            long nilai = 0;
            int geser = 0;
            while (true) {
                int c = byteBerikut();
                nilai |= (long) (c & 0x7F) << geser;
                if ((c & 0x80) == 0) return nilai;
                geser += 7;
                if (geser > 63)
                    throw new IOException("Kepala arsip rusak (vint terlalu panjang).");
            }
        }

        /** UINT64 7z: bit tinggi byte pertama menandai byte tambahan. */
        long uint64() throws IOException {
            int pertama = byteBerikut();
            int topeng = 0x80;
            long nilai = 0;
            for (int i = 0; i < 8; i++) {
                if ((pertama & topeng) == 0) {
                    nilai |= (long) (pertama & (topeng - 1)) << (8 * i);
                    return nilai;
                }
                nilai |= (long) byteBerikut() << (8 * i);
                topeng >>= 1;
            }
            return nilai;
        }
    }

    static int ekstrakRar5(File arsip, File tujuan) throws IOException {
        int jumlah = 0;
        DekoderRar5 dekoder = new DekoderRar5();
        try (InputStream in = new BufferedInputStream(
                new FileInputStream(arsip), 65536)) {
            lewatiTepat(in, 8); // tanda tangan
            while (true) {
                byte[] crcKepala = new byte[4];
                int baca = 0;
                while (baca < 4) {
                    int r = in.read(crcKepala, baca, 4 - baca);
                    if (r < 0) break;
                    baca += r;
                }
                if (baca == 0) break;
                if (baca < 4)
                    throw new IOException("Arsip RAR5 terpotong di kepala.");
                // Ukuran kepala adalah vint; baca byte demi byte.
                long ukuranKepala = 0;
                int geser = 0;
                while (true) {
                    int c = in.read();
                    if (c < 0)
                        throw new IOException("Arsip RAR5 terpotong di kepala.");
                    ukuranKepala |= (long) (c & 0x7F) << geser;
                    if ((c & 0x80) == 0) break;
                    geser += 7;
                    if (geser > 28)
                        throw new IOException("Kepala RAR5 rusak (ukuran).");
                }
                if (ukuranKepala < 2 || ukuranKepala > 16 * 1024 * 1024)
                    throw new IOException("Kepala RAR5 rusak (ukuran "
                            + ukuranKepala + ").");
                byte[] kepala = bacaTepat(in, (int) ukuranKepala);
                Pembaca p = new Pembaca(kepala);
                long jenis = p.vint();
                long benderaKepala = p.vint();
                long ukuranEkstra = (benderaKepala & 0x0001) != 0 ? p.vint() : 0;
                long ukuranData = (benderaKepala & 0x0002) != 0 ? p.vint() : 0;
                int batasEkstra = kepala.length - (int) ukuranEkstra;
                if (batasEkstra < p.pos)
                    throw new IOException("Kepala RAR5 rusak (area ekstra).");
                if (jenis == 5) break; // blok akhir
                if (jenis == 4) // kepala enkripsi
                    throw new IOException("RAR5 dengan kepala terenkripsi "
                            + "(sandi) belum bisa diekstrak mesin mandiri.");
                if (jenis != 2) { // utama/layanan: lewati datanya
                    lewatiTepat(in, ukuranData);
                    continue;
                }
                // Kepala berkas.
                long benderaBerkas = p.vint();
                long ukuranAsli = p.vint();
                p.vint(); // atribut berkas
                if ((benderaBerkas & 0x0002) != 0) p.ambil(4); // mtime
                long crcBerkas = (benderaBerkas & 0x0004) != 0
                        ? u32le(p.ambil(4), 0) : -1;
                long infoKompresi = p.vint();
                int metode = (int) ((infoKompresi >> 7) & 0x7);
                p.vint(); // sistem operasi tuan rumah
                long panjangNama = p.vint();
                if (panjangNama > p.sisa())
                    throw new IOException("Kepala berkas RAR5 rusak (nama).");
                String nama = new String(p.ambil((int) panjangNama),
                        StandardCharsets.UTF_8);
                // Area ekstra: cari enkripsi / pengalihan (tautan).
                boolean terenkripsi = false;
                boolean tautan = false;
                Pembaca ekstra = new Pembaca(kepala, batasEkstra, kepala.length);
                while (ekstra.sisa() > 0) {
                    long ukuranRekaman = ekstra.vint();
                    int awalRekaman = ekstra.pos;
                    long jenisRekaman = ekstra.vint();
                    if (jenisRekaman == 0x01) terenkripsi = true;
                    if (jenisRekaman == 0x05) tautan = true;
                    int lompat = (int) (awalRekaman + ukuranRekaman
                            - ekstra.pos);
                    if (lompat < 0 || lompat > ekstra.sisa())
                        throw new IOException("Kepala berkas RAR5 rusak "
                                + "(rekaman ekstra).");
                    ekstra.pos += lompat;
                }
                boolean folder = (benderaBerkas & 0x0001) != 0
                        || nama.endsWith("/") || nama.endsWith("\\");
                if (terenkripsi)
                    throw new IOException("RAR5 terenkripsi sandi (berkas \""
                            + nama + "\") belum bisa diekstrak mesin mandiri.");
                if (folder) {
                    berkasAman(tujuan, nama).mkdirs();
                    lewatiTepat(in, ukuranData);
                    continue;
                }
                if (tautan) {
                    // Tautan simbolik/keras tidak dibuat demi keamanan.
                    lewatiTepat(in, ukuranData);
                    continue;
                }
                if ((benderaBerkas & 0x0008) != 0 && metode != 0)
                    throw new IOException("RAR5 terkompresi dengan ukuran "
                            + "asli tidak diketahui di kepala berkas \""
                            + nama + "\" belum bisa diekstrak mesin "
                            + "mandiri.");
                File keluar = berkasAman(tujuan, nama);
                boolean buang = keluar.getCanonicalPath()
                        .equals(tujuan.getCanonicalPath());
                if (!buang) {
                    File induk = keluar.getParentFile();
                    if (induk != null) induk.mkdirs();
                }
                // Semua berkas bukan folder lewat dekoder (termasuk
                // tersimpan dan kosong) supaya kamus solid utuh.
                if ((benderaBerkas & 0x0008) != 0)
                    ukuranAsli = ukuranData; // tersimpan, ukuran tak diketahui
                boolean solid = (infoKompresi & 0x40) != 0;
                CRC32 crc = new CRC32();
                OutputStream dasarKeluar = buang ? aliranBuang()
                        : new FileOutputStream(keluar);
                try (OutputStream out = new CheckedOutputStream(dasarKeluar, crc)) {
                    dekoder.dekode(in, ukuranData, ukuranAsli,
                            infoKompresi, solid, out);
                }
                if (crcBerkas >= 0 && crc.getValue() != crcBerkas)
                    throw new IOException("CRC32 berkas \"" + nama
                            + "\" tidak cocok; arsip RAR5 rusak.");
                if (!buang) jumlah++;
            }
        }
        if (jumlah == 0)
            throw new IOException("Arsip RAR5 tidak berisi berkas.");
        return jumlah;
    }

    // ================= 7z =================

    static final class Penyandi7z {
        byte[] id;
        int aliranMasuk = 1;
        int aliranKeluar = 1;
        byte[] sifat;
    }

    static final class Folder7z {
        final List<Penyandi7z> penyandi = new ArrayList<>();
        int[][] pasanganIkat = new int[0][]; // [indeksMasuk, indeksKeluar]
        int[] daftarMasukPaket = new int[0]; // masukan global penerima paket, urutan berkas
        long[] ukuranKeluarPenyandi = new long[0];
        long ukuranBongkar;
        long crc;
        boolean adaCrc;
        int jumlahSub = 1;
        long[] ukuranSub;
        long[] crcSub;
        boolean[] adaCrcSub;
    }

    static final class InfoAliran7z {
        long posPaket;
        long[] ukuranPaket = new long[0];
        final List<Folder7z> folder = new ArrayList<>();
    }

    static final class Berkas7z {
        String nama;
        boolean adaAliran;
        boolean folder;
        boolean anti;
        long ukuran;
        long crc;
        boolean adaCrc;
        int indeksFolder = -1;
    }

    static final class Kepala7z {
        InfoAliran7z aliran;
        final List<Berkas7z> berkas = new ArrayList<>();
    }

    /** Aliran masuk terbatas pada sejumlah byte dari aliran dasar. */
    static final class AliranTerbatas extends InputStream {
        private final InputStream dasar;
        long sisa;

        AliranTerbatas(InputStream dasar, long ukuran) {
            this.dasar = dasar;
            this.sisa = ukuran;
        }

        @Override public void close() throws IOException {
            dasar.close();
        }

        @Override public int read() throws IOException {
            if (sisa <= 0) return -1;
            int b = dasar.read();
            if (b >= 0) sisa--;
            return b;
        }

        @Override public int read(byte[] b, int off, int len)
                throws IOException {
            if (sisa <= 0) return -1;
            int r = dasar.read(b, off, (int) Math.min(len, sisa));
            if (r > 0) sisa -= r;
            return r;
        }

        /** Buang sisa byte yang belum terbaca (baca-buang, bukan lompat). */
        void buangSisa() throws IOException {
            byte[] buf = new byte[8192];
            while (sisa > 0) {
                int r = read(buf, 0, (int) Math.min(buf.length, sisa));
                if (r < 0) break;
            }
        }
    }

    static int ekstrak7z(File arsip, File tujuan, Konteks konteks)
            throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(arsip, "r")) {
            if (raf.length() < 32)
                throw new IOException("Arsip 7z terpotong (kepala tanda tangan).");
            byte[] kepalaTanda = new byte[32];
            raf.readFully(kepalaTanda);
            long geserKepala = u64le(kepalaTanda, 12);
            long ukuranKepala = u64le(kepalaTanda, 20);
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
                    File keluar = berkasAman(tujuan, b.nama);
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
                File keluar = berkasAman(tujuan, b.nama);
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
                PemisahBerkas pemisah = new PemisahBerkas(tujuan, isiFolder);
                dekodeFolder7z(arsip, posisiPaket, ukuranPaket, f, pemisah,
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
            byte[] mentah, int kedalaman, Konteks konteks)
            throws IOException {
        if (kedalaman > 4)
            throw new IOException("Kepala 7z terkode bertumpuk terlalu dalam.");
        Pembaca p = new Pembaca(mentah);
        int id = p.byteBerikut();
        if (id == 0x17) { // kEncodedHeader
            InfoAliran7z aliran = bacaInfoAliran7z(p);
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
                dekodeFolder7z(arsip, posisiPaket, ukuranPaket, f,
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
                    + hex((byte) id) + ").");
        Kepala7z kepala = new Kepala7z();
        while (true) {
            int sub = p.byteBerikut();
            if (sub == 0x00) break;
            if (sub == 0x04) { // kMainStreamsInfo
                kepala.aliran = bacaInfoAliran7z(p);
            } else if (sub == 0x05) { // kFilesInfo
                bacaInfoBerkas7z(p, kepala);
            } else if (sub == 0x02) { // kArchiveProperties
                while (true) {
                    int idSifat = p.byteBerikut();
                    if (idSifat == 0x00) break;
                    long ukuran = p.uint64();
                    p.ambil((int) ukuran);
                }
            } else if (sub == 0x03) { // kAdditionalStreamsInfo
                throw new IOException("7z dengan aliran tambahan "
                        + "(AdditionalStreamsInfo) belum bisa diekstrak "
                        + "mesin mandiri.");
            } else {
                throw new IOException("Arsip 7z rusak (bagian kepala 0x"
                        + hex((byte) sub) + " tidak dikenal).");
            }
        }
        return kepala;
    }

    static InfoAliran7z bacaInfoAliran7z(Pembaca p) throws IOException {
        InfoAliran7z info = new InfoAliran7z();
        while (true) {
            int id = p.byteBerikut();
            if (id == 0x00) break;
            if (id == 0x06) { // kPackInfo
                info.posPaket = p.uint64();
                long jumlahPaket = p.uint64();
                if (jumlahPaket > 1000000)
                    throw new IOException("Arsip 7z rusak (aliran paket).");
                info.ukuranPaket = new long[(int) jumlahPaket];
                while (true) {
                    int sub = p.byteBerikut();
                    if (sub == 0x00) break;
                    if (sub == 0x09) { // kSize
                        for (int i = 0; i < jumlahPaket; i++)
                            info.ukuranPaket[i] = p.uint64();
                    } else if (sub == 0x0A) { // kCRC aliran paket: lewati
                        lewatiCrc7z(p, (int) jumlahPaket);
                    } else {
                        throw new IOException("Arsip 7z rusak (PackInfo 0x"
                                + hex((byte) sub) + ").");
                    }
                }
            } else if (id == 0x07) { // kUnpackInfo
                int penanda = p.byteBerikut();
                if (penanda != 0x0B)
                    throw new IOException("Arsip 7z rusak (UnpackInfo).");
                long jumlahFolder = p.uint64();
                if (jumlahFolder > 100000)
                    throw new IOException("Arsip 7z rusak (jumlah folder).");
                int eksternal = p.byteBerikut();
                if (eksternal != 0)
                    throw new IOException("7z dengan folder eksternal belum "
                            + "bisa diekstrak mesin mandiri.");
                for (int i = 0; i < jumlahFolder; i++)
                    info.folder.add(bacaFolder7z(p));
                penanda = p.byteBerikut();
                if (penanda != 0x0C)
                    throw new IOException("Arsip 7z rusak (CodersUnpackSize).");
                for (Folder7z f : info.folder) {
                    int totalKeluar = 0;
                    for (Penyandi7z s : f.penyandi) totalKeluar += s.aliranKeluar;
                    f.ukuranKeluarPenyandi = new long[totalKeluar];
                    for (int i = 0; i < totalKeluar; i++)
                        f.ukuranKeluarPenyandi[i] = p.uint64();
                }
                int berikut = p.byteBerikut();
                if (berikut == 0x0A) { // kCRC folder
                    boolean[] ada = new boolean[info.folder.size()];
                    long[] crc = bacaCrc7z(p, info.folder.size(), ada);
                    for (int i = 0; i < crc.length; i++) {
                        info.folder.get(i).crc = crc[i];
                        info.folder.get(i).adaCrc = ada[i];
                    }
                    berikut = p.byteBerikut();
                }
                if (berikut != 0x00)
                    throw new IOException("Arsip 7z rusak (akhir UnpackInfo).");
            } else if (id == 0x08) { // kSubStreamsInfo
                bacaInfoSubaliran7z(p, info);
            } else {
                throw new IOException("Arsip 7z rusak (StreamsInfo 0x"
                        + hex((byte) id) + ").");
            }
        }
        // Ukuran bongkar folder = ukuran aliran keluar yang tidak terikat;
        // subaliran bawaan: satu, sebesar folder, CRC folder.
        for (Folder7z f : info.folder) {
            boolean[] keluarTerikat =
                    new boolean[f.ukuranKeluarPenyandi.length];
            for (int[] pasangan : f.pasanganIkat)
                if (pasangan[1] < keluarTerikat.length)
                    keluarTerikat[pasangan[1]] = true;
            for (int i = 0; i < keluarTerikat.length; i++)
                if (!keluarTerikat[i]) {
                    f.ukuranBongkar = f.ukuranKeluarPenyandi[i];
                    break;
                }
            if (f.ukuranSub == null) {
                f.ukuranSub = new long[]{f.ukuranBongkar};
                f.crcSub = new long[]{f.crc};
                f.adaCrcSub = new boolean[]{f.adaCrc};
            }
        }
        return info;
    }

    static Folder7z bacaFolder7z(Pembaca p) throws IOException {
        Folder7z f = new Folder7z();
        long jumlahPenyandi = p.uint64();
        if (jumlahPenyandi < 1 || jumlahPenyandi > 64)
            throw new IOException("Arsip 7z rusak (jumlah penyandi).");
        int totalMasuk = 0;
        int totalKeluar = 0;
        for (int i = 0; i < jumlahPenyandi; i++) {
            Penyandi7z s = new Penyandi7z();
            int utama = p.byteBerikut();
            int panjangId = utama & 0x0F;
            s.id = p.ambil(panjangId);
            if ((utama & 0x10) != 0) { // kompleks
                s.aliranMasuk = (int) p.uint64();
                s.aliranKeluar = (int) p.uint64();
            }
            if ((utama & 0x20) != 0) { // ada sifat
                long ukuranSifat = p.uint64();
                if (ukuranSifat > 1024)
                    throw new IOException("Arsip 7z rusak (sifat penyandi).");
                s.sifat = p.ambil((int) ukuranSifat);
            }
            f.penyandi.add(s);
            totalMasuk += s.aliranMasuk;
            totalKeluar += s.aliranKeluar;
        }
        int jumlahPasangan = totalKeluar - 1;
        f.pasanganIkat = new int[Math.max(0, jumlahPasangan)][2];
        boolean[] masukTerikat = new boolean[totalMasuk];
        for (int i = 0; i < jumlahPasangan; i++) {
            f.pasanganIkat[i][0] = (int) p.uint64();
            f.pasanganIkat[i][1] = (int) p.uint64();
            if (f.pasanganIkat[i][0] < totalMasuk)
                masukTerikat[f.pasanganIkat[i][0]] = true;
        }
        int jumlahPaket = totalMasuk - jumlahPasangan;
        if (jumlahPaket < 1)
            throw new IOException("Arsip 7z rusak (folder tanpa aliran "
                    + "paket).");
        f.daftarMasukPaket = new int[jumlahPaket];
        if (jumlahPaket == 1) {
            for (int i = 0; i < totalMasuk; i++)
                if (!masukTerikat[i]) f.daftarMasukPaket[0] = i;
        } else {
            // Banyak aliran paket: indeks masukan globalnya tersimpan
            // di kepala folder, urutan berkas.
            boolean[] sudah = new boolean[totalMasuk];
            for (int i = 0; i < jumlahPaket; i++) {
                long indeks = p.uint64();
                if (indeks < 0 || indeks >= totalMasuk
                        || masukTerikat[(int) indeks] || sudah[(int) indeks])
                    throw new IOException("Arsip 7z rusak (indeks aliran "
                            + "paket).");
                sudah[(int) indeks] = true;
                f.daftarMasukPaket[i] = (int) indeks;
            }
        }
        return f;
    }

    static void bacaInfoSubaliran7z(Pembaca p, InfoAliran7z info)
            throws IOException {
        // Ukuran bongkar folder dibutuhkan di sini; hitung dulu.
        for (Folder7z f : info.folder) {
            boolean[] keluarTerikat =
                    new boolean[f.ukuranKeluarPenyandi.length];
            for (int[] pasangan : f.pasanganIkat)
                if (pasangan[1] < keluarTerikat.length)
                    keluarTerikat[pasangan[1]] = true;
            for (int i = 0; i < keluarTerikat.length; i++)
                if (!keluarTerikat[i]) {
                    f.ukuranBongkar = f.ukuranKeluarPenyandi[i];
                    break;
                }
        }
        while (true) {
            int id = p.byteBerikut();
            if (id == 0x00) break;
            if (id == 0x0D) { // kNumUnpackStream
                for (Folder7z f : info.folder) {
                    long n = p.uint64();
                    if (n < 1 || n > 1000000)
                        throw new IOException("Arsip 7z rusak (subaliran).");
                    f.jumlahSub = (int) n;
                }
            } else if (id == 0x09) { // kSize: semua kecuali terakhir per folder
                for (Folder7z f : info.folder) {
                    f.ukuranSub = new long[f.jumlahSub];
                    long jumlah = 0;
                    for (int i = 0; i < f.jumlahSub - 1; i++) {
                        f.ukuranSub[i] = p.uint64();
                        jumlah += f.ukuranSub[i];
                    }
                    f.ukuranSub[f.jumlahSub - 1] = f.ukuranBongkar - jumlah;
                    if (f.ukuranSub[f.jumlahSub - 1] < 0)
                        throw new IOException("Arsip 7z rusak (ukuran subaliran).");
                }
            } else if (id == 0x0A) { // kCRC subaliran
                int total = 0;
                for (Folder7z f : info.folder) {
                    f.crcSub = new long[f.jumlahSub];
                    f.adaCrcSub = new boolean[f.jumlahSub];
                    total += f.jumlahSub;
                }
                int semuaAda = p.byteBerikut();
                boolean[][] ada = new boolean[info.folder.size()][];
                int jumlahAda = 0;
                for (int fi = 0; fi < info.folder.size(); fi++) {
                    Folder7z f = info.folder.get(fi);
                    ada[fi] = new boolean[f.jumlahSub];
                    if (semuaAda != 0) {
                        java.util.Arrays.fill(ada[fi], true);
                        jumlahAda += f.jumlahSub;
                    } else if (f.jumlahSub != 1 || !f.adaCrc) {
                        ada[fi] = bacaBitset7z(p, f.jumlahSub);
                        for (boolean a : ada[fi]) if (a) jumlahAda++;
                    } else {
                        // Satu subaliran: CRC-nya adalah CRC folder.
                        f.crcSub[0] = f.crc;
                        f.adaCrcSub[0] = true;
                    }
                }
                for (int fi = 0; fi < info.folder.size(); fi++) {
                    Folder7z f = info.folder.get(fi);
                    for (int si = 0; si < f.jumlahSub; si++) {
                        if (ada[fi][si]) {
                            f.crcSub[si] = u32le(p.ambil(4), 0);
                            f.adaCrcSub[si] = true;
                        }
                    }
                }
            } else {
                throw new IOException("Arsip 7z rusak (SubStreamsInfo 0x"
                        + hex((byte) id) + ").");
            }
        }
        for (Folder7z f : info.folder) {
            if (f.ukuranSub == null) {
                f.ukuranSub = new long[f.jumlahSub];
                if (f.jumlahSub == 1) f.ukuranSub[0] = f.ukuranBongkar;
            }
            if (f.crcSub == null) {
                f.crcSub = new long[f.jumlahSub];
                f.adaCrcSub = new boolean[f.jumlahSub];
                if (f.jumlahSub == 1) {
                    f.crcSub[0] = f.crc;
                    f.adaCrcSub[0] = f.adaCrc;
                }
            }
        }
    }

    static boolean[] bacaBitset7z(Pembaca p, int n) throws IOException {
        boolean[] hasil = new boolean[n];
        int topeng = 0;
        int b = 0;
        for (int i = 0; i < n; i++) {
            if (topeng == 0) {
                b = p.byteBerikut();
                topeng = 0x80;
            }
            hasil[i] = (b & topeng) != 0;
            topeng >>= 1;
        }
        return hasil;
    }

    static long[] bacaCrc7z(Pembaca p, int n, boolean[] ada)
            throws IOException {
        int semuaAda = p.byteBerikut();
        boolean[] bitset = semuaAda != 0 ? null : bacaBitset7z(p, n);
        long[] crc = new long[n];
        for (int i = 0; i < n; i++) {
            ada[i] = semuaAda != 0 || bitset[i];
            if (ada[i]) crc[i] = u32le(p.ambil(4), 0);
        }
        return crc;
    }

    static void lewatiCrc7z(Pembaca p, int n) throws IOException {
        bacaCrc7z(p, n, new boolean[n]);
    }

    static void bacaInfoBerkas7z(Pembaca p, Kepala7z kepala)
            throws IOException {
        long jumlahBerkas = p.uint64();
        if (jumlahBerkas > 1000000)
            throw new IOException("Arsip 7z rusak (jumlah berkas).");
        int n = (int) jumlahBerkas;
        String[] nama = new String[n];
        boolean[] aliranKosong = new boolean[n];
        byte[] berkasKosongMentah = null;
        byte[] antiMentah = null;
        long[] atribut = new long[n];
        boolean[] adaAtribut = new boolean[n];
        while (true) {
            int id = p.byteBerikut();
            if (id == 0x00) break;
            long ukuran = p.uint64();
            if (ukuran > p.sisa())
                throw new IOException("Arsip 7z rusak (sifat berkas).");
            Pembaca sub = new Pembaca(p.b, p.pos, p.pos + (int) ukuran);
            p.pos += (int) ukuran;
            if (id == 0x11) { // kName
                int eksternal = sub.byteBerikut();
                if (eksternal != 0)
                    throw new IOException("7z dengan nama berkas eksternal "
                            + "belum bisa diekstrak mesin mandiri.");
                for (int i = 0; i < n; i++) {
                    StringBuilder sb = new StringBuilder();
                    while (true) {
                        if (sub.sisa() < 2)
                            throw new IOException("Arsip 7z rusak (nama).");
                        int c = sub.byteBerikut()
                                | (sub.byteBerikut() << 8);
                        if (c == 0) break;
                        sb.append((char) c);
                    }
                    nama[i] = sb.toString();
                }
            } else if (id == 0x0E) { // kEmptyStream
                aliranKosong = bacaBitset7z(sub, n);
            } else if (id == 0x0F) { // kEmptyFile (ditafsirkan nanti)
                berkasKosongMentah = sub.ambil(sub.sisa());
            } else if (id == 0x10) { // kAnti (ditafsirkan nanti)
                antiMentah = sub.ambil(sub.sisa());
            } else if (id == 0x15) { // kWinAttrib
                int semuaAda = sub.byteBerikut();
                boolean[] bitset = semuaAda != 0 ? null
                        : bacaBitset7z(sub, n);
                int eksternal = sub.byteBerikut();
                if (eksternal == 0) {
                    for (int i = 0; i < n; i++) {
                        if (semuaAda != 0 || bitset[i]) {
                            atribut[i] = u32le(sub.ambil(4), 0);
                            adaAtribut[i] = true;
                        }
                    }
                }
            }
            // Sifat lain (waktu, dummy, dst.) dilewati lewat ukuran.
        }
        int jumlahKosong = 0;
        for (boolean a : aliranKosong) if (a) jumlahKosong++;
        boolean[] berkasKosong = berkasKosongMentah == null
                ? new boolean[0]
                : bacaBitset7z(new Pembaca(berkasKosongMentah), jumlahKosong);
        boolean[] anti = antiMentah == null ? new boolean[0]
                : bacaBitset7z(new Pembaca(antiMentah), jumlahKosong);
        int indeksKosong = 0;
        for (int i = 0; i < n; i++) {
            Berkas7z b = new Berkas7z();
            b.nama = nama[i] == null ? "" : nama[i];
            b.adaAliran = !aliranKosong[i];
            if (aliranKosong[i]) {
                boolean kosong = indeksKosong < berkasKosong.length
                        && berkasKosong[indeksKosong];
                b.anti = indeksKosong < anti.length && anti[indeksKosong];
                indeksKosong++;
                b.folder = !kosong && !b.anti;
            }
            if (adaAtribut[i] && (atribut[i] & 0x10) != 0 && !b.adaAliran)
                b.folder = true;
            if (b.nama.endsWith("/") || b.nama.endsWith("\\"))
                b.folder = true;
            kepala.berkas.add(b);
        }
    }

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
        if (idSama(id, 0x04, 0x01, 0x08)) return "Deflate";
        if (idSama(id, 0x04, 0x01, 0x09)) return "Deflate64";
        if (idSama(id, 0x04, 0x02, 0x02)) return "BZip2";
        if (idSama(id, 0x06, 0xF1, 0x07, 0x01))
            return "AES-256 terenkripsi sandi";
        if (idSama(id, 0x04, 0xF7, 0x11, 0x01)) return "Zstandard";
        if (idSama(id, 0x04, 0xF7, 0x11, 0x02)) return "Brotli";
        StringBuilder sb = new StringBuilder("penyandi id");
        if (id != null)
            for (byte b : id) sb.append(' ').append(hex(b));
        return sb.toString();
    }

    static IOException penyandiTidakDidukung(Penyandi7z s) {
        return new IOException("7z dengan penyandi " + namaPenyandi7z(s.id)
                + " belum bisa diekstrak mesin mandiri; yang didukung "
                + "Copy, LZMA, LZMA2, Deflate, BZip2, BCJ2, Delta, "
                + "BCJ x86, BCJ IA64, PPMd, dan AES-256 berkunci sandi.");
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
            Konteks konteks) throws IOException {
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
            Konteks konteks) throws IOException {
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
            konteks.adaAes = true;
            if (konteks.sandi == null)
                throw new PerluSandiException("Arsip 7z terenkripsi "
                        + "kata sandi (AES-256); kata sandi diperlukan "
                        + "untuk membuka.");
            InputStream terbuka = new AliranTerbatas(
                    MesinAes7z.dekripsi(masuk, s.sifat, konteks.sandi),
                    ukuranKeluar);
            salinTepat(terbuka, keluar, ukuranKeluar);
        } else if (idSama(s.id, 0x00)) { // Copy
            if (ukuranMasuk != ukuranKeluar)
                throw new IOException("Arsip 7z rusak (ukuran Copy).");
            salinTepat(masuk, keluar, ukuranKeluar);
        } else if (idSama(s.id, 0x03, 0x01, 0x01)) { // LZMA
            dekodeLzma7z(masuk, ukuranMasuk, ukuranKeluar, s.sifat, keluar);
        } else if (idSama(s.id, 0x21)) { // LZMA2
            dekodeLzma2((AliranTerbatas) masuk, ukuranMasuk, ukuranKeluar,
                    s.sifat, keluar);
        } else if (idSama(s.id, 0x04, 0x01, 0x08)) { // Deflate
            MesinDeflate.dekode(masuk, ukuranMasuk, ukuranKeluar, keluar);
        } else if (idSama(s.id, 0x04, 0x02, 0x02)) { // BZip2
            MesinBzip2.dekode(masuk, ukuranMasuk, ukuranKeluar, keluar);
        } else if (idSama(s.id, 0x03)) { // Delta
            SaringanDelta delta = new SaringanDelta(keluar, s.sifat);
            salinTepat(masuk, delta, ukuranKeluar);
            delta.selesai();
        } else if (idSama(s.id, 0x03, 0x03, 0x01, 0x03)) { // BCJ x86
            SaringanBcjX86 bcj = new SaringanBcjX86(keluar, s.sifat);
            salinTepat(masuk, bcj, ukuranKeluar);
            bcj.selesai();
        } else if (idSama(s.id, 0x03, 0x03, 0x04, 0x01)) { // BCJ IA64
            SaringanIa64 ia64 = new SaringanIa64(keluar, s.sifat);
            salinTepat(masuk, ia64, ukuranKeluar);
            ia64.selesai();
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
        long memori = u32le(sifat, 1);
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

    /** Keluaran folder yang dibagi ke berkas-berkas subaliran berurutan. */
    static final class PemisahBerkas extends OutputStream {
        private final File tujuan;
        private final List<Berkas7z> berkas;
        private int indeks;
        private long sisaBerkas;
        private OutputStream keluarBerkas;
        private CRC32 crcBerkas;
        private final CRC32 crcFolder = new CRC32();

        PemisahBerkas(File tujuan, List<Berkas7z> berkas) {
            this.tujuan = tujuan;
            this.berkas = berkas;
        }

        private void bukaBerikutnya() throws IOException {
            while (indeks < berkas.size()) {
                Berkas7z b = berkas.get(indeks);
                File keluar = berkasAman(tujuan, b.nama);
                File induk = keluar.getParentFile();
                if (induk != null) induk.mkdirs();
                keluarBerkas = new FileOutputStream(keluar);
                crcBerkas = new CRC32();
                sisaBerkas = b.ukuran;
                if (sisaBerkas > 0) return;
                tutupBerkas(); // berkas kosong beraliran
            }
        }

        private void tutupBerkas() throws IOException {
            Berkas7z b = berkas.get(indeks);
            keluarBerkas.close();
            keluarBerkas = null;
            if (b.adaCrc && crcBerkas.getValue() != b.crc)
                throw new IOException("CRC32 berkas \"" + b.nama
                        + "\" tidak cocok; arsip 7z rusak.");
            indeks++;
        }

        @Override public void write(int b) throws IOException {
            write(new byte[]{(byte) b}, 0, 1);
        }

        @Override public void write(byte[] b, int off, int len)
                throws IOException {
            crcFolder.update(b, off, len);
            while (len > 0) {
                if (keluarBerkas == null) {
                    bukaBerikutnya();
                    if (keluarBerkas == null)
                        throw new IOException("Arsip 7z rusak (keluaran "
                                + "folder melebihi ukuran berkas).");
                }
                int ambil = (int) Math.min(len, sisaBerkas);
                keluarBerkas.write(b, off, ambil);
                crcBerkas.update(b, off, ambil);
                off += ambil;
                len -= ambil;
                sisaBerkas -= ambil;
                if (sisaBerkas == 0) tutupBerkas();
            }
        }

        long selesai() throws IOException {
            if (keluarBerkas != null) {
                if (sisaBerkas > 0)
                    throw new IOException("Arsip 7z terpotong (berkas \""
                            + berkas.get(indeks).nama + "\" kurang "
                            + sisaBerkas + " byte).");
                tutupBerkas();
            }
            // Berkas kosong beraliran di ekor folder.
            while (indeks < berkas.size()) {
                Berkas7z b = berkas.get(indeks);
                if (b.ukuran != 0)
                    throw new IOException("Arsip 7z terpotong (berkas \""
                            + b.nama + "\" tidak ada isinya).");
                File keluar = berkasAman(tujuan, b.nama);
                File induk = keluar.getParentFile();
                if (induk != null) induk.mkdirs();
                try (OutputStream out = new FileOutputStream(keluar)) {
                    // kosong
                }
                if (b.adaCrc && b.crc != 0)
                    throw new IOException("CRC32 berkas \"" + b.nama
                            + "\" tidak cocok; arsip 7z rusak.");
                indeks++;
            }
            return crcFolder.getValue();
        }
    }

    /** Saringan aliran (Delta) di rantai penyandi 7z. */
    static abstract class Saringan extends OutputStream {
        final OutputStream tujuan;
        Saringan(OutputStream tujuan) { this.tujuan = tujuan; }
        void selesai() throws IOException { tujuan.flush(); }
    }

    static final class SaringanDelta extends Saringan {
        private final byte[] riwayat;
        private int pos;

        SaringanDelta(OutputStream tujuan, byte[] sifat) throws IOException {
            super(tujuan);
            if (sifat == null || sifat.length != 1)
                throw new IOException("Arsip 7z rusak (sifat Delta).");
            riwayat = new byte[(sifat[0] & 0xFF) + 1];
        }

        @Override public void write(int b) throws IOException {
            int hasil = (b + riwayat[pos]) & 0xFF;
            riwayat[pos] = (byte) hasil;
            pos = (pos + 1) % riwayat.length;
            tujuan.write(hasil);
        }

        @Override public void write(byte[] b, int off, int len)
                throws IOException {
            byte[] hasil = new byte[len];
            for (int i = 0; i < len; i++) {
                int nilai = (b[off + i] + riwayat[pos]) & 0xFF;
                riwayat[pos] = (byte) nilai;
                pos = (pos + 1) % riwayat.length;
                hasil[i] = (byte) nilai;
            }
            tujuan.write(hasil, 0, len);
        }
    }

    /**
     * Saringan BCJ x86 (penyandi 7z 03 03 01 03), sisi dekode.
     * Encoder mengubah alamat relatif 32 bit sesudah opcode CALL
     * (0xE8) / JMP (0xE9) menjadi alamat mutlak
     * (relatif + posisi opcode + 5 + offset awal); di sini diubah
     * kembali menjadi relatif. Encoder hanya mengonversi alamat
     * relatif yang byte tertingginya 0x00 atau 0xFF (alamat relatif
     * kecil yang masuk akal untuk CALL/JMP), dan byte tertinggi
     * alamat mutlak yang tersimpan selalu 0x00 atau 0xFF pula:
     * bila alamat mutlak sebenarnya menyeberang batas 16 MiB
     * (byte tertinggi 0x01, 0x02, dan seterusnya), yang disimpan
     * adalah perluasan tanda bit ke-24-nya. Karena itu hasil
     * pengurangan sederhana di sini bisa berbyte tertinggi bukan
     * 0x00/0xFF; alamat mutlak sebenarnya lalu dibangun kembali
     * dari 25 bit rendahnya (alamat mutlak sama dengan nilai
     * tersimpan modulo 0x02000000) dengan syarat alamat relatif
     * hasil berbyte tertinggi 0x00/0xFF.
     *
     * <p>Byte 0xE8/0xE9 yang muncul berdekatan (di dalam operand
     * instruksi sebelumnya atau pola tumpang tindih) tidak semuanya
     * boleh dikonversi: keadaan {@code prevMask} mengingat pola
     * kandidat terakhir dan tabel {@code MASK_KE_DIIZINKAN}
     * menentukan kandidat berikutnya boleh dikonversi atau harus
     * dilewati. Kandidat yang dilewati menggeser prevMask dengan
     * bit 1; konversi yang berhasil mengosongkan prevMask dan
     * melompati kelima byte instruksi.
     *
     * <p>Kasus tumpang tindih khusus: bila kandidat sebelumnya
     * hanya berjarak 1-3 byte dan byte alamat mutlak yang menjadi
     * byte tertinggi operand kandidat sebelumnya itu bernilai
     * 0x00/0xFF, konversi biasa akan membuat kandidat sebelumnya
     * tampak boleh dikonversi saat dekode. Encoder menghindari
     * itu dengan menyimpan bentuk lain yang byte tumpang
     * tindihnya aman; tandanya di sisi dekode adalah byte tumpang
     * tindih alamat relatif hasil pengurangan sederhana bernilai
     * 0x00/0xFF (pada konversi biasa byte itu tidak pernah
     * 0x00/0xFF, karena kandidat sebelumnya gagal justru oleh
     * byte tersebut). Bentuk khusus itu dibalik dengan
     * mengomplemenkan byte-byte rendah alamat relatif sampai byte
     * tumpang tindih, lalu membangun kembali alamat mutlak
     * seperti di atas.
     *
     * <p>Aliran diproses bertahap: ekor kurang dari 5 byte ditahan
     * sampai data berikutnya tiba (operand belum lengkap), dan
     * posisi mutlak serta prevMask/prevPos diteruskan lintas batas
     * potongan tulis, jadi hasil sama seperti pemrosesan sekali
     * jalan atas seluruh folder. Sifat penyandi boleh kosong
     * (offset awal 0) atau 4 byte offset awal little-endian.
     */
    static final class SaringanBcjX86 extends Saringan {
        // Indeks mask 0..7; diizinkan bila paling banyak satu bit
        // kandidat terakhir menyala.
        private static final boolean[] MASK_KE_DIIZINKAN = {
                true, true, true, false, true, false, false, false};

        private final int offsetAwal;
        private byte[] tertahan = new byte[0];
        private long posisi; // posisi mutlak tertahan[0] dalam aliran
        private int prevMask;
        private long prevPos = -5; // posisi kandidat terakhir

        SaringanBcjX86(OutputStream tujuan, byte[] sifat)
                throws IOException {
            super(tujuan);
            if (sifat == null || sifat.length == 0) {
                offsetAwal = 0;
            } else if (sifat.length == 4) {
                offsetAwal = (sifat[0] & 0xFF)
                        | ((sifat[1] & 0xFF) << 8)
                        | ((sifat[2] & 0xFF) << 16)
                        | ((sifat[3] & 0xFF) << 24);
            } else {
                throw new IOException("Arsip 7z rusak (sifat BCJ x86 "
                        + sifat.length + " byte).");
            }
        }

        @Override public void write(int b) throws IOException {
            write(new byte[]{(byte) b}, 0, 1);
        }

        @Override public void write(byte[] b, int off, int len)
                throws IOException {
            if (len <= 0) return;
            byte[] gabung = new byte[tertahan.length + len];
            System.arraycopy(tertahan, 0, gabung, 0, tertahan.length);
            System.arraycopy(b, off, gabung, tertahan.length, len);
            int i = proses(gabung);
            if (i > 0) tujuan.write(gabung, 0, i);
            int sisa = gabung.length - i;
            tertahan = new byte[sisa];
            System.arraycopy(gabung, i, tertahan, 0, sisa);
            posisi += i;
        }

        /**
         * Pindai buf dari awal; kembalikan jumlah byte awal yang
         * sudah final (sisanya ekor &lt; 5 byte yang operandnya
         * belum lengkap). Byte yang dikonversi diubah di tempat.
         */
        private int proses(byte[] buf) {
            int i = 0;
            while (i + 5 <= buf.length) {
                int opcode = buf[i] & 0xFF;
                if ((opcode & 0xFE) != 0xE8) { // bukan CALL/JMP
                    i++;
                    continue;
                }
                long pos = posisi + i;
                long jarak = pos - prevPos;
                prevPos = pos;
                if (jarak > 3) {
                    prevMask = 0;
                } else {
                    prevMask = (prevMask << (jarak - 1)) & 7;
                    if (!MASK_KE_DIIZINKAN[prevMask]) {
                        prevMask = ((prevMask << 1) | 1) & 7;
                        i++;
                        continue;
                    }
                }
                int tersimpan = (buf[i + 1] & 0xFF)
                        | ((buf[i + 2] & 0xFF) << 8)
                        | ((buf[i + 3] & 0xFF) << 16)
                        | ((buf[i + 4] & 0xFF) << 24);
                int posisiEfektif = offsetAwal + (int) pos;
                int relatif = tersimpan - (posisiEfektif + 5);
                // Byte alamat yang menjadi byte tertinggi operand
                // kandidat sebelumnya (jarak 1: byte 2, 2: byte 1,
                // 3: byte 0); -1 bila tidak tumpang tindih.
                int indeksTumpang = jarak <= 3 ? 3 - (int) jarak : -1;
                boolean tandaKhusus = indeksTumpang >= 0
                        && (((relatif >>> (8 * indeksTumpang)) & 0xFF)
                                == 0x00
                            || ((relatif >>> (8 * indeksTumpang)) & 0xFF)
                                == 0xFF);
                int hasil = relatif;
                boolean konversi = false;
                if (!tandaKhusus
                        && ((tersimpan >>> 24) == 0x00
                            || (tersimpan >>> 24) == 0xFF)
                        && ((relatif >>> 24) == 0x00
                            || (relatif >>> 24) == 0xFF)) {
                    // Konversi biasa. Byte tertinggi tersimpan
                    // harus 0x00/0xFF: kandidat yang dilewati
                    // encoder (alamat relatif asli berbyte
                    // tertinggi lain) tersimpan apa adanya dan
                    // tidak boleh dikonversi di sini.
                    konversi = true;
                } else if ((tersimpan >>> 24) == 0x00
                        || (tersimpan >>> 24) == 0xFF) {
                    // Kasus khusus (tumpang tindih dan/atau alamat
                    // mutlak menyeberang batas 16 MiB): bangun
                    // kembali alamat mutlak sebenarnya. Nilainya
                    // sama dengan dasar berikut modulo 0x02000000;
                    // pilih kelipatan yang membuat alamat relatif
                    // berbyte tertinggi 0x00/0xFF.
                    int dasar = tandaKhusus
                            ? relatif ^ ((1 << (8 * (4 - (int) jarak)))
                                    - 1)
                            : tersimpan;
                    int calon = (dasar & 0x01FFFFFF)
                            + ((posisiEfektif + 5) & 0xFE000000)
                            - 0x02000000;
                    for (int k = 0; k < 4 && !konversi; k++) {
                        int calonRelatif = calon - (posisiEfektif + 5);
                        if ((calonRelatif >>> 24) == 0x00
                                || (calonRelatif >>> 24) == 0xFF) {
                            hasil = calonRelatif;
                            konversi = true;
                        }
                        calon += 0x02000000;
                    }
                }
                if (konversi) {
                    buf[i + 1] = (byte) hasil;
                    buf[i + 2] = (byte) (hasil >> 8);
                    buf[i + 3] = (byte) (hasil >> 16);
                    buf[i + 4] = (byte) (hasil >> 24);
                    prevMask = 0;
                    i += 5;
                } else {
                    prevMask = ((prevMask << 1) | 1) & 7;
                    i++;
                }
            }
            return i;
        }

        @Override void selesai() throws IOException {
            // Ekor < 5 byte tidak bisa berisi CALL/JMP beroperand
            // lengkap; encoder pun membiarkannya, tulis apa adanya.
            if (tertahan.length > 0) {
                tujuan.write(tertahan, 0, tertahan.length);
                posisi += tertahan.length;
                tertahan = new byte[0];
            }
            tujuan.flush();
        }
    }

    // ================= Decoder LZMA (tulisan sendiri) =================

    /**
     * Decoder LZMA1 dari spesifikasi format: range coder dengan
     * model probabilitas adaptif 11 bit, literal (termasuk literal
     * cocok sesudah match), match baru dengan slot posisi, dan rep
     * match (pendek/panjang, rep0..rep3). Kamus adalah jendela
     * geser yang tumbuh seperlunya sampai batas ukuran kamus.
     * Dipakai untuk penyandi LZMA 7z dan potongan LZMA di LZMA2
     * (keadaan/probabilitas/kamus bisa diatur ulang per potongan).
     */
    static final class DekoderLzma {
        private static final int JUMLAH_KEADAAN = 12;
        private static final int KEADAAN_PANJANG_POSISI = 4;
        private static final int BIT_SLOT_POSISI = 6;
        private static final int INDEKS_MODEL_POSISI_AWAL = 4;
        private static final int INDEKS_MODEL_POSISI_AKHIR = 14;
        private static final int BIT_PENYELARAS = 4;

        private InputStream masuk;
        private OutputStream keluar;
        private int lc;
        private int lp;
        private int pb;
        private int topengPosisi;
        private int topengLiteralPosisi;

        private long batasKamus;
        private byte[] jendela = new byte[0];
        private long totalKeluar; // sejak kamus diatur ulang
        private int byteTerakhir;
        private final byte[] bufKeluar = new byte[65536];
        private int bufPos;

        private int rentang;
        private int kode;
        private int byteNolEkstra;

        private int keadaan;
        private int rep0;
        private int rep1;
        private int rep2;
        private int rep3;

        private int[] probLiteral;
        private final int[] probCocok = new int[JUMLAH_KEADAAN << 4];
        private final int[] probRep = new int[JUMLAH_KEADAAN];
        private final int[] probRepG0 = new int[JUMLAH_KEADAAN];
        private final int[] probRepG1 = new int[JUMLAH_KEADAAN];
        private final int[] probRepG2 = new int[JUMLAH_KEADAAN];
        private final int[] probRepPanjang = new int[JUMLAH_KEADAAN << 4];
        private final int[][] probSlotPosisi =
                new int[KEADAAN_PANJANG_POSISI][1 << BIT_SLOT_POSISI];
        private final int[] probPosisiKhusus = new int[128];
        private final int[] probPenyelaras = new int[1 << BIT_PENYELARAS];
        private final PengkodePanjang panjangMatch = new PengkodePanjang();
        private final PengkodePanjang panjangRep = new PengkodePanjang();

        static final class PengkodePanjang {
            int pilihan;
            int pilihan2;
            final int[][] rendah = new int[16][8];
            final int[][] tengah = new int[16][8];
            final int[] tinggi = new int[256];

            void aturUlang() {
                pilihan = pilihan2 = 1024;
                for (int i = 0; i < 16; i++) {
                    java.util.Arrays.fill(rendah[i], 1024);
                    java.util.Arrays.fill(tengah[i], 1024);
                }
                java.util.Arrays.fill(tinggi, 1024);
            }
        }

        void aturSifat(int lc, int lp, int pb) throws IOException {
            if (lc < 0 || lc > 4 || lp < 0 || lp > 4 || lc + lp > 4
                    || pb < 0 || pb > 4)
                throw new IOException("Sifat LZMA tidak sah (lc=" + lc
                        + " lp=" + lp + " pb=" + pb + ").");
            this.lc = lc;
            this.lp = lp;
            this.pb = pb;
            topengPosisi = (1 << pb) - 1;
            topengLiteralPosisi = (1 << lp) - 1;
            probLiteral = new int[0x300 << (lc + lp)];
        }

        void aturKamus(long ukuranKamus) {
            batasKamus = Math.max(1L << 20,
                    Math.min(ukuranKamus, 1L << 28));
        }

        void aturUlangKamus() {
            totalKeluar = 0;
            byteTerakhir = 0;
        }

        void aturUlangKeadaan() {
            keadaan = 0;
            rep0 = rep1 = rep2 = rep3 = 0;
        }

        void aturUlangProbabilitas() {
            java.util.Arrays.fill(probLiteral, 1024);
            java.util.Arrays.fill(probCocok, 1024);
            java.util.Arrays.fill(probRep, 1024);
            java.util.Arrays.fill(probRepG0, 1024);
            java.util.Arrays.fill(probRepG1, 1024);
            java.util.Arrays.fill(probRepG2, 1024);
            java.util.Arrays.fill(probRepPanjang, 1024);
            for (int i = 0; i < KEADAAN_PANJANG_POSISI; i++)
                java.util.Arrays.fill(probSlotPosisi[i], 1024);
            java.util.Arrays.fill(probPosisiKhusus, 1024);
            java.util.Arrays.fill(probPenyelaras, 1024);
            panjangMatch.aturUlang();
            panjangRep.aturUlang();
        }

        /** Mulai aliran LZMA baru: range coder diisi 5 byte pertama. */
        void mulaiAliran(InputStream masuk, OutputStream keluar)
                throws IOException {
            this.masuk = masuk;
            this.keluar = keluar;
            rentang = 0xFFFFFFFF;
            kode = 0;
            byteNolEkstra = 0;
            for (int i = 0; i < 5; i++)
                kode = (kode << 8) | bacaByteMasukan();
        }

        private int bacaByteMasukan() throws IOException {
            int b = masuk.read();
            if (b < 0) {
                // Encoder menulis byte siram di akhir; sedikit byte nol
                // tambahan wajar, lebih dari itu aliran terpotong.
                if (++byteNolEkstra > 8)
                    throw new IOException("Aliran LZMA terpotong.");
                return 0;
            }
            return b;
        }

        private int dekodeBit(int[] prob, int indeks) throws IOException {
            int p = prob[indeks];
            int batas = (rentang >>> 11) * p;
            int bit;
            if (Integer.compareUnsigned(kode, batas) < 0) {
                rentang = batas;
                prob[indeks] = p + ((2048 - p) >> 5);
                bit = 0;
            } else {
                kode -= batas;
                rentang -= batas;
                prob[indeks] = p - (p >> 5);
                bit = 1;
            }
            if ((rentang & 0xFF000000) == 0) {
                rentang <<= 8;
                kode = (kode << 8) | bacaByteMasukan();
            }
            return bit;
        }

        private int dekodeBitLangsung(int jumlahBit) throws IOException {
            int nilai = 0;
            for (int i = 0; i < jumlahBit; i++) {
                rentang >>>= 1;
                nilai <<= 1;
                if (Integer.compareUnsigned(kode, rentang) >= 0) {
                    kode -= rentang;
                    nilai |= 1;
                }
                if ((rentang & 0xFF000000) == 0) {
                    rentang <<= 8;
                    kode = (kode << 8) | bacaByteMasukan();
                }
            }
            return nilai;
        }

        /** Pohon bit biasa (literal/panjang): hasil 0..(1<<bit)-1. */
        private int dekodePohon(int[] prob, int geser, int jumlahBit)
                throws IOException {
            int m = 1;
            for (int i = 0; i < jumlahBit; i++)
                m = (m << 1) | dekodeBit(prob, geser + m);
            return m - (1 << jumlahBit);
        }

        /** Pohon bit terbalik (jarak): bit pertama adalah bit terendah. */
        private int dekodePohonTerbalik(int[] prob, int geser, int jumlahBit)
                throws IOException {
            int m = 1;
            int nilai = 0;
            for (int i = 0; i < jumlahBit; i++) {
                int bit = dekodeBit(prob, geser + m);
                m = (m << 1) | bit;
                nilai |= bit << i;
            }
            return nilai;
        }

        private int dekodePanjang(PengkodePanjang pengkode, int keadaanPosisi)
                throws IOException {
            // Pilihan tunggal disimpan di larik kecil agar bisa diubah.
            int[] bungkus = {pengkode.pilihan};
            int bit = dekodeBit(bungkus, 0);
            pengkode.pilihan = bungkus[0];
            if (bit == 0)
                return dekodePohon(pengkode.rendah[keadaanPosisi], 0, 3);
            bungkus[0] = pengkode.pilihan2;
            bit = dekodeBit(bungkus, 0);
            pengkode.pilihan2 = bungkus[0];
            if (bit == 0)
                return 8 + dekodePohon(pengkode.tengah[keadaanPosisi], 0, 3);
            return 16 + dekodePohon(pengkode.tinggi, 0, 8);
        }

        private void tulisByte(int b) throws IOException {
            if (totalKeluar >= jendela.length
                    && jendela.length < batasKamus) {
                int baru = (int) Math.min(batasKamus,
                        Math.max(1 << 16, jendela.length * 2L));
                byte[] tumbuh = new byte[baru];
                System.arraycopy(jendela, 0, tumbuh, 0, jendela.length);
                jendela = tumbuh;
            }
            if (jendela.length > 0)
                jendela[(int) (totalKeluar % jendela.length)] = (byte) b;
            totalKeluar++;
            byteTerakhir = b;
            bufKeluar[bufPos++] = (byte) b;
            if (bufPos == bufKeluar.length) siram();
        }

        /** Tulis byte mentah (potongan tak terkompresi LZMA2). */
        void tulisMentah(byte[] b, int off, int len) throws IOException {
            for (int i = 0; i < len; i++) tulisByte(b[off + i] & 0xFF);
        }

        private int byteKamus(int jarakMinusSatu) throws IOException {
            long jarak = (long) jarakMinusSatu + 1;
            if (jarak > totalKeluar || jarak > jendela.length)
                throw new IOException("Aliran LZMA rusak (jarak match "
                        + jarak + " melebihi kamus).");
            return jendela[(int) ((totalKeluar - jarak)
                    % jendela.length)] & 0xFF;
        }

        void siram() throws IOException {
            if (bufPos > 0) {
                keluar.write(bufKeluar, 0, bufPos);
                bufPos = 0;
            }
        }

        /**
         * Dekode sampai {@code ukuranBongkar} byte dihasilkan atau
         * penanda akhir aliran ditemui. Mengembalikan jumlah byte
         * yang dihasilkan pada panggilan ini.
         */
        long dekode(long ukuranBongkar) throws IOException {
            long awal = totalKeluar;
            while (totalKeluar - awal < ukuranBongkar) {
                int keadaanPosisi = (int) (totalKeluar & topengPosisi);
                if (dekodeBit(probCocok,
                        (keadaan << 4) + keadaanPosisi) == 0) {
                    // Literal
                    int konteks = (int) ((totalKeluar
                            & topengLiteralPosisi) << lc)
                            + (lc == 0 ? 0 : byteTerakhir >> (8 - lc));
                    int geser = 0x300 * konteks;
                    int simbol;
                    if (keadaan >= 7) {
                        // Literal cocok: bit dibandingkan byte match.
                        int byteCocok = byteKamus(rep0);
                        simbol = 1;
                        while (true) {
                            int bitCocok = (byteCocok >> 7) & 1;
                            byteCocok <<= 1;
                            int bit = dekodeBit(probLiteral,
                                    geser + 0x100 + (bitCocok << 8) + simbol);
                            simbol = (simbol << 1) | bit;
                            if (bitCocok != bit) break;
                            if (simbol >= 0x100) break;
                        }
                        while (simbol < 0x100)
                            simbol = (simbol << 1)
                                    | dekodeBit(probLiteral, geser + simbol);
                        simbol -= 0x100;
                    } else {
                        simbol = dekodePohon(probLiteral, geser, 8);
                    }
                    tulisByte(simbol);
                    if (keadaan < 4) keadaan = 0;
                    else if (keadaan < 10) keadaan -= 3;
                    else keadaan -= 6;
                    continue;
                }
                // Match: bit IsRep dulu, baru panjang dengan pengkode
                // panjang yang sesuai (RepLen untuk rep, Len untuk baru).
                int panjang;
                if (dekodeBit(probRep, keadaan) == 1) {
                    // Rep match
                    if (dekodeBit(probRepG0, keadaan) == 0) {
                        if (dekodeBit(probRepPanjang,
                                (keadaan << 4) + keadaanPosisi) == 0) {
                            // Rep pendek: satu byte dari rep0.
                            keadaan = keadaan < 7 ? 9 : 11;
                            tulisByte(byteKamus(rep0));
                            continue;
                        }
                        // rep0 tetap
                    } else {
                        int jarak;
                        if (dekodeBit(probRepG1, keadaan) == 0) {
                            jarak = rep1;
                        } else {
                            if (dekodeBit(probRepG2, keadaan) == 0) {
                                jarak = rep2;
                            } else {
                                jarak = rep3;
                                rep3 = rep2;
                            }
                            rep2 = rep1;
                        }
                        rep1 = rep0;
                        rep0 = jarak;
                    }
                    panjang = dekodePanjang(panjangRep, keadaanPosisi);
                    keadaan = keadaan < 7 ? 8 : 11;
                } else {
                    // Match baru
                    panjang = dekodePanjang(panjangMatch, keadaanPosisi);
                    rep3 = rep2;
                    rep2 = rep1;
                    rep1 = rep0;
                    int keadaanPanjang = Math.min(panjang,
                            KEADAAN_PANJANG_POSISI - 1);
                    int slot = dekodePohon(
                            probSlotPosisi[keadaanPanjang], 0,
                            BIT_SLOT_POSISI);
                    if (slot < INDEKS_MODEL_POSISI_AWAL) {
                        rep0 = slot;
                    } else {
                        int bitLangsung = (slot >> 1) - 1;
                        rep0 = (2 | (slot & 1)) << bitLangsung;
                        if (slot >= INDEKS_MODEL_POSISI_AKHIR) {
                            rep0 += dekodeBitLangsung(
                                    bitLangsung - BIT_PENYELARAS)
                                    << BIT_PENYELARAS;
                            rep0 += dekodePohonTerbalik(probPenyelaras, 0,
                                    BIT_PENYELARAS);
                            if (rep0 == -1) { // 0xFFFFFFFF: penanda akhir
                                siram();
                                return totalKeluar - awal;
                            }
                        } else {
                            rep0 += dekodePohonTerbalik(probPosisiKhusus,
                                    rep0 - slot, bitLangsung);
                        }
                    }
                    keadaan = keadaan < 7 ? 7 : 10;
                }
                panjang += 2; // panjang match minimum
                if (panjang > ukuranBongkar - (totalKeluar - awal))
                    throw new IOException("Aliran LZMA rusak (match "
                            + "melebihi ukuran bongkar).");
                for (int i = 0; i < panjang; i++)
                    tulisByte(byteKamus(rep0));
            }
            siram();
            return totalKeluar - awal;
        }
    }

    /** Penyandi LZMA 7z: sifat 5 byte (lc/lp/pb + ukuran kamus LE). */
    static void dekodeLzma7z(InputStream masuk, long ukuranPaket,
            long ukuranBongkar, byte[] sifat, OutputStream keluar)
            throws IOException {
        if (sifat == null || sifat.length != 5)
            throw new IOException("Arsip 7z rusak (sifat LZMA).");
        int b = sifat[0] & 0xFF;
        if (b >= 9 * 5 * 5)
            throw new IOException("Sifat LZMA 7z tidak sah (" + b + ").");
        int lc = b % 9;
        int sisa = b / 9;
        int lp = sisa % 5;
        int pb = sisa / 5;
        DekoderLzma dekoder = new DekoderLzma();
        dekoder.aturSifat(lc, lp, pb);
        dekoder.aturKamus(u32le(sifat, 1));
        dekoder.aturUlangKamus();
        dekoder.aturUlangKeadaan();
        dekoder.aturUlangProbabilitas();
        dekoder.mulaiAliran(masuk, keluar);
        long hasil = dekoder.dekode(ukuranBongkar);
        if (hasil != ukuranBongkar)
            throw new IOException("Aliran LZMA 7z berhenti di " + hasil
                    + " dari " + ukuranBongkar + " byte.");
    }

    /** Penyandi LZMA2 7z: sifat 1 byte ukuran kamus, aliran berpotongan. */
    static void dekodeLzma2(AliranTerbatas masuk, long ukuranPaket,
            long ukuranBongkar, byte[] sifat, OutputStream keluar)
            throws IOException {
        if (sifat == null || sifat.length != 1)
            throw new IOException("Arsip 7z rusak (sifat LZMA2).");
        int b = sifat[0] & 0xFF;
        long ukuranKamus;
        if (b == 40) ukuranKamus = 0xFFFFFFFFL;
        else if (b > 40)
            throw new IOException("Sifat LZMA2 7z tidak sah (" + b + ").");
        else ukuranKamus = (2L | (b & 1)) << (b / 2 + 11);
        DekoderLzma dekoder = new DekoderLzma();
        dekoder.aturKamus(ukuranKamus);
        boolean sifatSiap = false;
        boolean kamusSiap = false;
        long dihasilkan = 0;
        while (true) {
            if (masuk.sisa <= 0) break;
            int kontrol = masuk.read();
            if (kontrol < 0) break;
            if (kontrol == 0x00) break; // penanda akhir LZMA2
            if (kontrol == 0x01 || kontrol == 0x02) {
                // Potongan tak terkompresi.
                int ukuran = (bacaWajib(masuk) << 8) + bacaWajib(masuk) + 1;
                if (kontrol == 0x01) {
                    dekoder.aturUlangKamus();
                    kamusSiap = true;
                }
                if (!kamusSiap)
                    throw new IOException("Aliran LZMA2 rusak (potongan "
                            + "pertama tanpa atur ulang kamus).");
                byte[] buf = new byte[Math.min(ukuran, 65536)];
                int sisa = ukuran;
                // Keluaran dekoder harus menunjuk aliran akhir juga
                // untuk potongan mentah.
                dekoder.keluar = keluar;
                while (sisa > 0) {
                    int r = masuk.read(buf, 0, Math.min(buf.length, sisa));
                    if (r < 0)
                        throw new IOException("Aliran LZMA2 terpotong.");
                    dekoder.tulisMentah(buf, 0, r);
                    sisa -= r;
                }
                dekoder.siram();
                dihasilkan += ukuran;
                continue;
            }
            if (kontrol < 0x80)
                throw new IOException("Aliran LZMA2 rusak (byte kontrol 0x"
                        + hex((byte) kontrol) + ").");
            // Potongan LZMA.
            int ukuranBongkarPotongan = ((kontrol & 0x1F) << 16)
                    + (bacaWajib(masuk) << 8) + bacaWajib(masuk) + 1;
            int ukuranPaketPotongan = (bacaWajib(masuk) << 8)
                    + bacaWajib(masuk) + 1;
            int aturUlang = (kontrol >> 5) & 0x3;
            if (aturUlang >= 2) {
                int sifatPotongan = bacaWajib(masuk);
                if (sifatPotongan >= 225)
                    throw new IOException("Sifat potongan LZMA2 tidak sah ("
                            + sifatPotongan + ").");
                int lc = sifatPotongan % 9;
                int sisaSifat = sifatPotongan / 9;
                dekoder.aturSifat(lc, sisaSifat % 5, sisaSifat / 5);
                sifatSiap = true;
            }
            if (!sifatSiap)
                throw new IOException("Aliran LZMA2 rusak (potongan LZMA "
                        + "pertama tanpa sifat).");
            if (aturUlang == 3) {
                dekoder.aturUlangKamus();
                kamusSiap = true;
            }
            if (!kamusSiap)
                throw new IOException("Aliran LZMA2 rusak (potongan "
                        + "pertama tanpa atur ulang kamus).");
            if (aturUlang >= 1) {
                dekoder.aturUlangKeadaan();
                dekoder.aturUlangProbabilitas();
            }
            if (ukuranPaketPotongan > masuk.sisa)
                throw new IOException("Aliran LZMA2 terpotong (potongan).");
            AliranTerbatas potongan =
                    new AliranTerbatas(masuk, ukuranPaketPotongan);
            dekoder.mulaiAliran(potongan, keluar);
            long hasil = dekoder.dekode(ukuranBongkarPotongan);
            if (hasil != ukuranBongkarPotongan)
                throw new IOException("Potongan LZMA2 berhenti di " + hasil
                        + " dari " + ukuranBongkarPotongan + " byte.");
            // Buang sisa byte potongan yang tidak terpakai decoder
            // dengan membaca (aliran AES tidak bisa dilompati).
            potongan.buangSisa();
            dihasilkan += hasil;
        }
        if (dihasilkan != ukuranBongkar)
            throw new IOException("Aliran LZMA2 menghasilkan " + dihasilkan
                    + " dari " + ukuranBongkar + " byte.");
    }

    static int bacaWajib(InputStream in) throws IOException {
        int b = in.read();
        if (b < 0) throw new IOException("Aliran terpotong.");
        return b;
    }
}
