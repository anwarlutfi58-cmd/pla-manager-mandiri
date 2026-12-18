package com.pla.manajermandiri.mesin;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Map;
import java.util.zip.CRC32;

/**
 * Ekstrak RAR dan 7z buatan sendiri (nol pustaka orang), pelengkap
 * {@link MesinArsip} yang menangani ZIP/TAR/GZ. Yang didukung:
 * RAR4 tersimpan dan terkompresi LZ/PPM (metode 0x30-0x35, versi
 * algoritma 29, solid, saringan Delta/E8/E8E9/Itanium/RGB/Audio),
 * RAR5 tersimpan dan terkompresi (metode 0-5, solid), keduanya
 * juga multi-volume (berkas terbelah antar volume diteruskan,
 * solid maupun tidak, terkompresi maupun tersimpan; nama volume
 * berikutnya dicari otomatis pola .part1.rar/.part2.rar dan
 * .rar/.r00/.r01, dan bila tidak ada di folder yang sama dilempar
 * {@link PerluVolumeBerikutnya} supaya pengguna memilih berkas
 * bagian itu), dan 7z folder graf penyandi umum multi-aliran
 * dengan penyandi Copy, LZMA, LZMA2, Deflate, BZip2 (termasuk
 * blok acak lama), BCJ2, PPMd, saringan Delta, BCJ x86 dan
 * BCJ IA64, serta AES-256 berkunci sandi (termasuk kepala
 * terenkripsi) bila sandi diberikan. RAR4 berkas/kepala
 * terenkripsi AES-128 dan RAR5 berkas/kepala terenkripsi
 * AES-256 juga dibuka bila sandi diberikan (lihat
 * {@link MesinEnkripsiRar}), termasuk gabungannya dengan
 * multi-volume: data berkas terenkripsi adalah satu aliran
 * AES-CBC utuh yang terbelah antar volume, dan kepala
 * terenkripsi berlanjut di volume berikutnya (RAR4 kepala utama
 * polos di awal tiap volume lalu kepala berikutnya terenkripsi;
 * RAR5 kepala enkripsi polos di awal tiap volume lalu kepala
 * berikutnya terenkripsi).
 * RAR5 terkompresi ukuran asli tidak diketahui dan 7z aliran
 * tambahan (AdditionalStreamsInfo) dengan nama/folder/atribut
 * eksternal juga dibuka. Penyandi 7z yang didukung: Copy, LZMA,
 * LZMA2 (termasuk Fast LZMA2), Deflate, Deflate64, BZip2,
 * Zstandard, Brotli, LZ4, LZ5, Lizard, PPMd, Delta, Swap2,
 * Swap4, BCJ x86/BCJ2/PowerPC/IA64/ARM/ARM Thumb/SPARC/ARM64,
 * LZHAM, dan AES-256/XChaCha20/XChaCha20-Poly1305/cascade
 * AES+XChaCha20-Poly1305/AES+XChaCha20+Ascon/
 * XChaCha20+AES+AEGIS berkunci sandi. Frame
 * Zstandard/LZ4/LZ5/Lizard dan aliran LZHAM delta yang
 * benar-benar
 * merujuk kamus eksternal melempar {@link PerluKamusException}
 * bila kamus format itu belum disediakan, supaya antarmuka
 * meminta pengguna memilih berkas kamusnya lalu mengulang
 * ekstrak dengan kamus pilihan (pola yang sama dengan sandi
 * dan volume berikutnya).
 * Varian yang sungguh masih ditolak dengan IOException
 * berbahasa Indonesia yang menyebut variannya persis: tanda
 * tangan RAR selain RAR4/RAR5, RAR4 terkompresi versi algoritma
 * selain 29 atau metode di luar 0x30-0x35, RAR5 versi enkripsi
 * selain 0, dan penyandi 7z di luar yang disebut di atas.
 * Jalur keluar folder tujuan (../, zip-slip) ditolak dan tautan
 * RAR5 tidak dibuat. CRC32 berkas diperiksa bila arsip
 * menyediakannya. Ekstrak menggabung ke folder tujuan dan
 * menimpa berkas yang sudah ada, persis MesinArsip.
 * Berkas ini pintu masuknya (ekstrak, konteks, exception,
 * penolong bersama); alatnya terpecah per berkas pendek:
 * ArsipRar4/ArsipRar4Kepala, ArsipRar5/ArsipRar5Kepala,
 * Arsip7z/Arsip7zInfo/Arsip7zDekode/Arsip7zLzma dan tipe
 * 7z-nya, PembacaVintArsip, PemisahBerkas7z, saringan 7z,
 * dan DekoderLzma.
 */
public final class MesinArsipRar7z {
    private MesinArsipRar7z() {}

    /** Arsip terenkripsi memerlukan kata sandi yang belum diberikan. */
    public static final class PerluSandiException extends IOException {
        public PerluSandiException(String pesan) { super(pesan); }
    }

    /** Kata sandi yang diberikan tidak membuka arsip terenkripsi. */
    public static final class SandiSalahException extends IOException {
        public SandiSalahException(String pesan) { super(pesan); }
    }

    /**
     * Arsip RAR multi-volume memerlukan berkas volume lain yang
     * tidak ada di folder yang sama. {@link #namaBerkas} adalah
     * nama berkas yang dicari; antarmuka meminta pengguna memilih
     * berkas itu lalu mengulang ekstrak dengan berkas pilihan
     * (pola yang sama dengan {@link PerluSandiException}).
     * {@link #sebelumnya} true berarti yang dicari adalah volume
     * sebelumnya (ekstrak dimulai dari volume tengah), sehingga
     * berkas pilihan menjadi volume awal ekstrak ulangan.
     */
    public static final class PerluVolumeBerikutnya extends IOException {
        public final String namaBerkas;
        public final boolean sebelumnya;

        public PerluVolumeBerikutnya(String namaBerkas,
                boolean sebelumnya) {
            super(sebelumnya
                    ? "Ekstrak perlu berkas bagian sebelumnya \""
                            + namaBerkas + "\"; berkas ini bukan "
                            + "volume pertama arsipnya."
                    : "Ekstrak perlu berkas bagian berikutnya \""
                            + namaBerkas + "\" yang tidak ada di "
                            + "folder yang sama.");
            this.namaBerkas = namaBerkas;
            this.sebelumnya = sebelumnya;
        }
    }

    /**
     * Frame/arsip merujuk kamus eksternal yang belum disediakan
     * (atau kamus pilihan tidak cocok/kurang panjang).
     * {@link #format} adalah
     * "Zstandard"/"LZ4"/"LZ5"/"Lizard"/"LZHAM" (seed delta),
     * {@link #idKamus} ID kamus yang dinyatakan frame (0 bila
     * frame tidak menyatakan ID); antarmuka meminta pengguna
     * memilih berkas kamus format itu lalu mengulang ekstrak
     * dengan kamus pilihan.
     */
    public static final class PerluKamusException
            extends IOException {
        public final String format;
        public final long idKamus;

        public PerluKamusException(String format, long idKamus,
                String pesan) {
            super(pesan);
            this.format = format;
            this.idKamus = idKamus;
        }
    }

    /** Keadaan bersama satu ekstrak: sandi, tanda enkripsi
     *  ditemui, berkas volume pilihan pengguna (kunci nama
     *  dicari), dan kamus eksternal pilihan pengguna per format
     *  ("Zstandard"/"LZ4"/"LZ5"/"Lizard" -> byte kamus). */
    static final class Konteks {
        final char[] sandi;
        final Map<String, File> volumePilihan;
        final Map<String, byte[]> kamusPilihan;
        boolean adaTerenkripsi;
        Konteks(char[] sandi, Map<String, File> volumePilihan) {
            this(sandi, volumePilihan, null);
        }
        Konteks(char[] sandi, Map<String, File> volumePilihan,
                Map<String, byte[]> kamusPilihan) {
            this.sandi = sandi;
            this.volumePilihan = volumePilihan;
            this.kamusPilihan = kamusPilihan;
        }
        /** Kamus pilihan untuk format itu, atau null. */
        byte[] kamus(String format) {
            return kamusPilihan == null ? null
                    : kamusPilihan.get(format);
        }
    }

    /** Ekstrak arsip RAR/7z ke folder tujuan. Mengembalikan jumlah berkas. */
    public static int ekstrak(File arsip, File tujuan) throws IOException {
        return ekstrak(arsip, tujuan, null);
    }

    /**
     * Ekstrak dengan kata sandi untuk arsip terenkripsi 7z
     * AES-256 / RAR4 AES-128 / RAR5 AES-256 (null = belum ada
     * sandi; arsip terkunci lalu melempar {@link PerluSandiException},
     * sandi yang tidak membuka melempar {@link SandiSalahException}).
     */
    public static int ekstrak(File arsip, File tujuan, char[] sandi)
            throws IOException {
        return ekstrak(arsip, tujuan, sandi, null);
    }

    /**
     * Ekstrak dengan kata sandi dan berkas volume pilihan pengguna
     * untuk RAR multi-volume (kunci nama berkas yang dicari, isi
     * berkas pilihan pengguna; null = belum ada pilihan, volume
     * berikutnya yang tidak ada di folder yang sama lalu melempar
     * {@link PerluVolumeBerikutnya}).
     */
    public static int ekstrak(File arsip, File tujuan, char[] sandi,
            Map<String, File> volumePilihan) throws IOException {
        return ekstrak(arsip, tujuan, sandi, volumePilihan, null);
    }

    /**
     * Ekstrak dengan sandi, volume pilihan, dan kamus eksternal
     * pilihan pengguna per format untuk frame Zstandard/LZ4/
     * LZ5/Lizard di dalam folder 7z (null = belum ada pilihan;
     * frame yang merujuk kamus lalu melempar
     * {@link PerluKamusException}).
     */
    public static int ekstrak(File arsip, File tujuan, char[] sandi,
            Map<String, File> volumePilihan,
            Map<String, byte[]> kamusPilihan) throws IOException {
        Konteks konteks = new Konteks(sandi, volumePilihan,
                kamusPilihan);
        try {
            return ekstrakDalam(arsip, tujuan, konteks);
        } catch (PerluSandiException | SandiSalahException
                | PerluVolumeBerikutnya | PerluKamusException e) {
            throw e;
        } catch (IOException e) {
            // Enkripsi dibuka dengan sandi tetapi isinya tidak
            // utuh: penyebabnya sandi salah (atau arsip rusak).
            // Penolakan varian, jalur berbahaya, dan berkas
            // volume yang salah pilih tetap apa adanya.
            String pesan = e.getMessage() == null ? "" : e.getMessage();
            if (sandi != null && konteks.adaTerenkripsi
                    && !pesan.contains("belum bisa")
                    && !pesan.contains("jalur berbahaya")
                    && !pesan.contains("volume itu")
                    && !pesan.contains("bukan volume"))
                throw new SandiSalahException("Kata sandi arsip salah "
                        + "atau arsip terenkripsi rusak; arsip belum "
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
            if (tanda[6] == 0x00) return ArsipRar4.ekstrakRar4(arsip, tujuan, konteks);
            if (baca >= 8 && tanda[6] == 0x01 && tanda[7] == 0x00)
                return ArsipRar5.ekstrakRar5(arsip, tujuan, konteks);
            throw new IOException("Varian RAR tidak dikenal (tanda tangan "
                    + "52 61 72 21 1A 07 " + hex(tanda[6]) + ") belum bisa "
                    + "diekstrak mesin mandiri.");
        }
        // 7z: 37 7A BC AF 27 1C
        if (baca >= 6 && tanda[0] == 0x37 && tanda[1] == 0x7A
                && tanda[2] == (byte) 0xBC && tanda[3] == (byte) 0xAF
                && tanda[4] == 0x27 && tanda[5] == 0x1C)
            return Arsip7z.ekstrak7z(arsip, tujuan, konteks);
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

    /**
     * Bahan dekripsi data satu berkas RAR terenkripsi, dicatat
     * saat kepalanya dibaca (tahap pertama multi-volume) dan
     * dipakai saat isinya didekode (tahap kedua). Data berkas
     * adalah satu aliran AES-CBC utuh; bagian-bagiannya antar
     * volume disambung dulu baru didekripsi sekali. kunciHash
     * dan crcSamaran hanya untuk RAR5.
     */
    static final class EnkripsiEntri {
        final byte[] kunci;
        final byte[] iv;
        final byte[] kunciHash;
        final boolean crcSamaran;

        EnkripsiEntri(byte[] kunci, byte[] iv, byte[] kunciHash,
                boolean crcSamaran) {
            this.kunci = kunci;
            this.iv = iv;
            this.kunciHash = kunciHash;
            this.crcSamaran = crcSamaran;
        }
    }

    // ================= RAR4 (tersimpan + terkompresi LZ) =================
    /** Identitas salt untuk cache kunci (null = tanpa salt). */
    static String kunciSalt(byte[] salt) {
        if (salt == null) return "";
        StringBuilder sb = new StringBuilder(salt.length * 2);
        for (byte b : salt) sb.append(hex(b));
        return sb.toString();
    }
}
