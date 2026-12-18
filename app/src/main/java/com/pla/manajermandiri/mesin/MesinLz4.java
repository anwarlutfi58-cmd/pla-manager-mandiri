package com.pla.manajermandiri.mesin;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Dekoder frame LZ4 tulisan sendiri dari nol, untuk penyandi 7z LZ4
 * (id 04 F7 11 04, sifat 3/5 byte versi+level yang tidak dipakai
 * dekoder) dan berkas .lz4 biasa. Tercakup: frame standar
 * (04 22 4D 18) blok terkompresi/tersimpan, blok mandiri/terikat
 * (jendela 64 KiB), ukuran isi, DictID nol, checksum kepala/blok/isi
 * xxHash32 yang diperiksa, frame skippable (50..5F 2A 4D 18, dipakai
 * pembungkus multithread 7-Zip ZS), frame berurutan, dan frame
 * legacy (02 21 4C 18). DictID bukan nol ditolak: kamusnya tidak
 * ikut di dalam aliran.
 */
public final class MesinLz4 {
    private MesinLz4() {}

    /** xxHash32 (seed 0) bertahap, untuk checksum kepala/blok/isi. */
    private static final class XxHash32 {
        private static final int P1 = 0x9E3779B1;
        private static final int P2 = 0x85EBCA77;
        private static final int P3 = 0xC2B2AE3D;
        private static final int P4 = 0x27D4EB2F;
        private static final int P5 = 0x165667B1;
        private int v1 = P1 + P2;
        private int v2 = P2;
        private int v3;
        private int v4 = -P1;
        private final byte[] sisa = new byte[16];
        private int isiSisa;
        private long total;
        void aturUlang() {
            v1 = P1 + P2;
            v2 = P2;
            v3 = 0;
            v4 = -P1;
            isiSisa = 0;
            total = 0;
        }
        private static int putar(int x, int r) { return (x << r) | (x >>> (32 - r)); }
        private static int u32(byte[] b, int i) {
            return (b[i] & 0xFF) | ((b[i + 1] & 0xFF) << 8)
                    | ((b[i + 2] & 0xFF) << 16) | (b[i + 3] << 24);
        }
        private void ronde16(byte[] b, int i) {
            v1 = putar(v1 + u32(b, i) * P2, 13) * P1;
            v2 = putar(v2 + u32(b, i + 4) * P2, 13) * P1;
            v3 = putar(v3 + u32(b, i + 8) * P2, 13) * P1;
            v4 = putar(v4 + u32(b, i + 12) * P2, 13) * P1;
        }
        void tambah(byte[] b, int awal, int panjang) {
            total += panjang;
            int i = awal;
            int akhir = awal + panjang;
            if (isiSisa > 0) {
                int ambil = Math.min(16 - isiSisa, panjang);
                System.arraycopy(b, i, sisa, isiSisa, ambil);
                isiSisa += ambil;
                i += ambil;
                if (isiSisa == 16) {
                    ronde16(sisa, 0);
                    isiSisa = 0;
                }
            }
            while (i + 16 <= akhir) {
                ronde16(b, i);
                i += 16;
            }
            if (i < akhir) {
                System.arraycopy(b, i, sisa, 0, akhir - i);
                isiSisa = akhir - i;
            }
        }
        void tambah(int satuByte) {
            sisa[isiSisa++] = (byte) satuByte;
            total++;
            if (isiSisa == 16) {
                ronde16(sisa, 0);
                isiSisa = 0;
            }
        }
        int nilai() {
            int h;
            if (total >= 16) {
                h = putar(v1, 1) + putar(v2, 7) + putar(v3, 12)
                        + putar(v4, 18);
            } else {
                h = P5;
            }
            h += (int) total;
            int i = 0;
            while (i + 4 <= isiSisa) {
                h = putar(h + u32(sisa, i) * P3, 17) * P4;
                i += 4;
            }
            while (i < isiSisa) {
                h = putar(h + (sisa[i] & 0xFF) * P5, 11) * P1;
                i++;
            }
            h ^= h >>> 15;
            h *= P2;
            h ^= h >>> 13;
            h *= P3;
            h ^= h >>> 16;
            return h;
        }
        static int hitung(byte[] b, int awal, int panjang) {
            XxHash32 x = new XxHash32();
            x.tambah(b, awal, panjang);
            return x.nilai();
        }
    }

    /** Pembaca terbatas: menghormati batas ukuran masuk bila ada. */
    private static final class Pembaca {
        private final InputStream masuk;
        private long sisa; // -1 bila tidak diketahui
        private final int[] dorong = new int[8];
        private int isiDorong;
        Pembaca(InputStream masuk, long ukuranMasuk) {
            this.masuk = masuk; this.sisa = ukuranMasuk;
        }
        /** Satu byte, atau -1 di akhir aliran/batas. */
        int byteBerikut() throws IOException {
            if (isiDorong > 0) return dorong[--isiDorong];
            if (sisa == 0) return -1;
            int b = masuk.read();
            if (b >= 0 && sisa > 0) sisa--;
            return b;
        }
        int byteWajib() throws IOException {
            int b = byteBerikut();
            if (b < 0)
                throw new IOException("Aliran LZ4 terpotong.");
            return b;
        }
        void bacaTepat(byte[] b, int awal, int panjang)
                throws IOException {
            int sudah = 0;
            while (sudah < panjang && isiDorong > 0)
                b[awal + sudah++] = (byte) byteBerikut();
            while (sudah < panjang) {
                if (sisa == 0)
                    throw new IOException("Aliran LZ4 terpotong.");
                int mau = panjang - sudah;
                if (sisa > 0) mau = (int) Math.min(mau, sisa);
                int n = masuk.read(b, awal + sudah, mau);
                if (n < 0)
                    throw new IOException("Aliran LZ4 terpotong.");
                sudah += n;
                if (sisa > 0) sisa -= n;
            }
        }
        long u32le() throws IOException {
            return (long) byteWajib() | ((long) byteWajib() << 8)
                    | ((long) byteWajib() << 16)
                    | ((long) byteWajib() << 24);
        }
        void lewati(long jumlah) throws IOException {
            byte[] buang = new byte[8192];
            while (jumlah > 0) {
                int n = (int) Math.min(buang.length, jumlah);
                bacaTepat(buang, 0, n);
                jumlah -= n;
            }
        }
        boolean habis() {
            return sisa == 0 && isiDorong == 0;
        }
        /** Kembalikan byte yang sudah dibaca (magic frame berikut). */
        void dorongKembali(int b0, int b1, int b2, int b3) {
            dorong[isiDorong++] = b3;
            dorong[isiDorong++] = b2;
            dorong[isiDorong++] = b1;
            dorong[isiDorong++] = b0;
        }
    }

    /** Penulis keluaran berjendela 64 KiB + checksum isi per frame. */
    private static final class Penulis {
        private final OutputStream keluar;
        private final long ukuranKeluar; // -1 bila tidak diketahui
        private final byte[] jendela = new byte[65536];
        private final byte[] tampung = new byte[8192];
        private int isiTampung;
        final XxHash32 checksumIsi = new XxHash32();
        long total;
        long totalBingkai;
        private long sisaBlok;
        Penulis(OutputStream keluar, long ukuranKeluar) {
            this.keluar = keluar; this.ukuranKeluar = ukuranKeluar;
        }
        void mulaiBingkai() { totalBingkai = 0; checksumIsi.aturUlang(); }
        void mulaiBlok(long maksBlok) { sisaBlok = maksBlok; }
        private void periksa(int panjang) throws IOException {
            if (panjang > sisaBlok)
                throw new IOException("Aliran LZ4 rusak (hasil blok "
                        + "melebihi ukuran blok maksimum).");
            if (ukuranKeluar >= 0 && total + panjang > ukuranKeluar)
                throw new IOException("Aliran LZ4 rusak (keluaran "
                        + "melebihi ukuran yang dinyatakan).");
            sisaBlok -= panjang;
        }
        void byteKeluar(int b) throws IOException {
            periksa(1);
            jendela[(int) (totalBingkai & 65535)] = (byte) b;
            tampung[isiTampung++] = (byte) b;
            checksumIsi.tambah(b);
            total++;
            totalBingkai++;
            if (isiTampung == tampung.length) siram();
        }
        void tulis(byte[] b, int awal, int panjang) throws IOException {
            periksa(panjang);
            checksumIsi.tambah(b, awal, panjang);
            int i = awal;
            int akhir = awal + panjang;
            while (i < akhir) {
                int posisi = (int) (totalBingkai & 65535);
                int n = Math.min(akhir - i, 65536 - posisi);
                System.arraycopy(b, i, jendela, posisi, n);
                i += n;
                totalBingkai += n;
            }
            total += panjang;
            if (isiTampung > 0) siram();
            keluar.write(b, awal, panjang);
        }
        void salin(int jarak, int panjang) throws IOException {
            if (jarak < 1 || jarak > 65535 || jarak > totalBingkai)
                throw new IOException("Aliran LZ4 rusak (jarak "
                        + "salinan " + jarak + " di luar data yang "
                        + "sudah keluar).");
            for (int i = 0; i < panjang; i++)
                byteKeluar(jendela[(int) ((totalBingkai - jarak)
                        & 65535)] & 0xFF);
        }
        void siram() throws IOException {
            if (isiTampung > 0) {
                keluar.write(tampung, 0, isiTampung);
                isiTampung = 0;
            }
        }
    }

    /** Dekode satu blok LZ4 mentah (rangkaian sequence). */
    private static void dekodeBlok(byte[] blok, Penulis penulis)
            throws IOException {
        int i = 0;
        while (i < blok.length) {
            int token = blok[i++] & 0xFF;
            int literal = token >>> 4;
            if (literal == 15) {
                int tambahan;
                do {
                    if (i >= blok.length)
                        throw new IOException("Aliran LZ4 rusak "
                                + "(panjang literal terpotong).");
                    tambahan = blok[i++] & 0xFF;
                    literal += tambahan;
                } while (tambahan == 255);
            }
            if (literal > blok.length - i)
                throw new IOException("Aliran LZ4 rusak (literal "
                        + "melebihi blok).");
            penulis.tulis(blok, i, literal);
            i += literal;
            if (i == blok.length) return; // sequence terakhir
            if (i + 2 > blok.length)
                throw new IOException("Aliran LZ4 rusak (jarak "
                        + "salinan terpotong).");
            int jarak = (blok[i] & 0xFF) | ((blok[i + 1] & 0xFF) << 8);
            i += 2;
            int panjang = (token & 0x0F) + 4;
            if ((token & 0x0F) == 15) {
                int tambahan;
                do {
                    if (i >= blok.length)
                        throw new IOException("Aliran LZ4 rusak "
                                + "(panjang salinan terpotong).");
                    tambahan = blok[i++] & 0xFF;
                    panjang += tambahan;
                } while (tambahan == 255);
            }
            penulis.salin(jarak, panjang);
        }
    }
    private static void dekodeBingkaiStandar(Pembaca pembaca,
            Penulis penulis) throws IOException {
        int flg = pembaca.byteWajib();
        int bd = pembaca.byteWajib();
        if ((flg >>> 6) != 1 || (flg & 0x02) != 0 || (bd & 0x8F) != 0)
            throw new IOException("Aliran LZ4 rusak (descriptor "
                    + "frame).");
        int kodeMaks = (bd >>> 4) & 0x07;
        if (kodeMaks < 4)
            throw new IOException("Aliran LZ4 rusak (ukuran blok "
                    + "maksimum dicadangkan).");
        int maksBlok = 65536 << (kodeMaks - 4); // 64K..4M
        byte[] descriptor = new byte[15];
        descriptor[0] = (byte) flg;
        descriptor[1] = (byte) bd;
        int isiDescriptor = 2;
        long ukuranIsi = -1;
        if ((flg & 0x08) != 0) { // ukuran isi 8 byte
            ukuranIsi = 0;
            for (int i = 0; i < 8; i++) {
                int b = pembaca.byteWajib();
                descriptor[isiDescriptor++] = (byte) b;
                ukuranIsi |= (long) b << (8 * i);
            }
        }
        if ((flg & 0x01) != 0) { // DictID 4 byte
            long dictId = 0;
            for (int i = 0; i < 4; i++) {
                int b = pembaca.byteWajib();
                descriptor[isiDescriptor++] = (byte) b;
                dictId |= (long) b << (8 * i);
            }
            if (dictId != 0)
                throw new IOException("Frame LZ4 memakai kamus "
                        + "DictID " + dictId + " yang tidak ikut di "
                        + "dalam aliran; belum bisa diekstrak mesin "
                        + "mandiri.");
        }
        int hc = pembaca.byteWajib();
        int hcSeharusnya = (XxHash32.hitung(descriptor, 0,
                isiDescriptor) >>> 8) & 0xFF;
        if (hc != hcSeharusnya)
            throw new IOException("Aliran LZ4 rusak (checksum "
                    + "kepala frame).");
        boolean checksumBlok = (flg & 0x10) != 0;
        penulis.mulaiBingkai();
        while (true) {
            long ukuran = pembaca.u32le();
            if (ukuran == 0) break; // tanda akhir frame
            boolean mentah = (ukuran & 0x80000000L) != 0;
            int ukuranBlok = (int) (ukuran & 0x7FFFFFFFL);
            if (ukuranBlok > maksBlok)
                throw new IOException("Aliran LZ4 rusak (blok "
                        + "melebihi ukuran blok maksimum).");
            byte[] blok = new byte[ukuranBlok];
            pembaca.bacaTepat(blok, 0, ukuranBlok);
            if (checksumBlok) {
                long tersimpan = pembaca.u32le();
                int hitung = XxHash32.hitung(blok, 0, ukuranBlok);
                if ((hitung & 0xFFFFFFFFL) != tersimpan)
                    throw new IOException("Aliran LZ4 rusak "
                            + "(checksum blok).");
            }
            penulis.mulaiBlok(maksBlok);
            if (mentah) penulis.tulis(blok, 0, ukuranBlok);
            else dekodeBlok(blok, penulis);
        }
        if ((flg & 0x04) != 0) { // checksum isi
            long tersimpan = pembaca.u32le();
            if ((penulis.checksumIsi.nilai() & 0xFFFFFFFFL)
                    != tersimpan)
                throw new IOException("Aliran LZ4 rusak (checksum "
                        + "isi).");
        }
        if (ukuranIsi >= 0 && penulis.totalBingkai != ukuranIsi)
            throw new IOException("Aliran LZ4 rusak (ukuran isi "
                    + penulis.totalBingkai + " byte, seharusnya "
                    + ukuranIsi + " byte).");
    }
    private static void dekodeBingkaiLegacy(Pembaca pembaca,
            Penulis penulis) throws IOException {
        // Blok 8 MiB, selalu terkompresi, akhir frame = akhir aliran.
        final int maksBlok = 8 * 1024 * 1024;
        final int maksTersimpan = maksBlok + maksBlok / 255 + 16;
        penulis.mulaiBingkai();
        while (!pembaca.habis()) {
            int awal = pembaca.byteBerikut();
            if (awal < 0) return;
            int b1 = pembaca.byteWajib();
            int b2 = pembaca.byteWajib();
            int b3 = pembaca.byteWajib();
            boolean magicBerikut = b2 == 0x4D && b3 == 0x18
                    && ((awal == 0x04 && b1 == 0x22)
                    || (awal >= 0x50 && awal <= 0x5F && b1 == 0x2A));
            if (magicBerikut) {
                pembaca.dorongKembali(awal, b1, b2, b3);
                return;
            }
            long ukuran = awal | ((long) b1 << 8) | ((long) b2 << 16)
                    | ((long) b3 << 24);
            if (ukuran == 0 || ukuran > maksTersimpan)
                throw new IOException("Aliran LZ4 legacy rusak "
                        + "(ukuran blok " + ukuran + ").");
            byte[] blok = new byte[(int) ukuran];
            pembaca.bacaTepat(blok, 0, (int) ukuran);
            penulis.mulaiBlok(maksBlok);
            dekodeBlok(blok, penulis);
        }
    }

    /**
     * Dekode aliran frame LZ4 (boleh frame berurutan + skippable).
     * @param ukuranMasuk batas byte yang boleh dibaca, -1 bila bebas
     * @param ukuranKeluar ukuran hasil dinyatakan, -1 bila bebas;
     *        bila ada diperiksa persis
     * @param keluar tujuan hasil (tidak ditutup, hanya disiram)
     */
    public static void dekode(InputStream masuk, long ukuranMasuk,
            long ukuranKeluar, OutputStream keluar) throws IOException {
        if (masuk == null || keluar == null)
            throw new IOException("Aliran LZ4 kosong.");
        Pembaca pembaca = new Pembaca(masuk, ukuranMasuk);
        Penulis penulis = new Penulis(keluar, ukuranKeluar);
        boolean adaBingkai = false;
        while (true) {
            int b0 = pembaca.byteBerikut();
            if (b0 < 0) break;
            int b1 = pembaca.byteWajib();
            int b2 = pembaca.byteWajib();
            int b3 = pembaca.byteWajib();
            if (b0 == 0x04 && b1 == 0x22 && b2 == 0x4D && b3 == 0x18) {
                dekodeBingkaiStandar(pembaca, penulis);
                adaBingkai = true;
            } else if (b0 == 0x02 && b1 == 0x21 && b2 == 0x4C
                    && b3 == 0x18) {
                dekodeBingkaiLegacy(pembaca, penulis);
                adaBingkai = true;
            } else if (b0 >= 0x50 && b0 <= 0x5F && b1 == 0x2A
                    && b2 == 0x4D && b3 == 0x18) {
                pembaca.lewati(pembaca.u32le());
            } else {
                throw new IOException("Aliran LZ4 rusak (magic "
                        + "frame tidak dikenal).");
            }
        }
        penulis.siram();
        keluar.flush();
        if (!adaBingkai && penulis.total == 0 && ukuranKeluar > 0)
            throw new IOException("Aliran LZ4 terpotong (tidak ada "
                    + "frame).");
        if (ukuranKeluar >= 0 && penulis.total != ukuranKeluar)
            throw new IOException("Aliran LZ4 terpotong (keluaran "
                    + penulis.total + " byte, seharusnya "
                    + ukuranKeluar + " byte).");
    }
}
