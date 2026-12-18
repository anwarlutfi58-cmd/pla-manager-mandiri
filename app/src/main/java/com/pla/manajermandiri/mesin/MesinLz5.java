package com.pla.manajermandiri.mesin;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Dekoder frame LZ5 (v1.x, proyek inikep/lz5) tulisan sendiri dari
 * nol, untuk penyandi 7z LZ5 (id 04 F7 11 05, sifat 3/5 byte
 * versi+level yang tidak dipakai dekoder) dan berkas .lz5 biasa.
 * Tercakup: frame standar (05 22 4D 18), blok terkompresi/tersimpan,
 * blok mandiri/terikat (jendela 4 MiB), ukuran isi, checksum
 * kepala/blok/isi xxHash32 yang diperiksa, frame skippable
 * (50..5F 2A 4D 18, dipakai pembungkus multithread 7-Zip ZS), dan
 * frame berurutan. DictID bukan nol diterima: dengan kamus yang
 * disediakan pemanggil (dekode(..., kamus)) ekor kamus menjadi
 * riwayat awal frame; tanpa kamus frame tetap dicoba dan hanya
 * gagal bila match benar-benar merujuk kamus. Blok LZ5: empat
 * jenis token dengan offset 10 bit,
 * 16 bit, 24 bit, atau offset terakhir (awal 1); panjang literal dan
 * match lanjutan per byte 255; match minimum 3 byte.
 */
public final class MesinLz5 {
    private MesinLz5() {}
    private static final int JENDELA = 1 << 22; // 4 MiB
    private static final int[] MAKS_BLOK = {0, 1 << 16, 1 << 18,
            1 << 20, 1 << 22, 1 << 24, 1 << 26, 1 << 28};

    /** Pembaca aliran masuk dengan batas ukuranMasuk (-1 = bebas). */
    private static final class Pembaca {
        private final InputStream masuk;
        private long sisa; // -1 bila bebas
        private final byte[] buang = new byte[8192];
        Pembaca(InputStream masuk, long ukuranMasuk) {
            this.masuk = masuk; this.sisa = ukuranMasuk;
        }
        int byteBerikut() throws IOException {
            if (sisa == 0) return -1;
            int v = masuk.read();
            if (v >= 0 && sisa > 0) sisa--;
            return v;
        }
        int byteWajib() throws IOException {
            int v = byteBerikut();
            if (v < 0) throw new IOException(
                    "Aliran LZ5 terpotong (data habis di tengah frame).");
            return v;
        }
        void bacaTepat(byte[] b, int awal, int panjang)
                throws IOException {
            if (sisa >= 0 && panjang > sisa) throw new IOException(
                    "Aliran LZ5 terpotong (melebihi ukuran masuk).");
            int dibaca = 0;
            while (dibaca < panjang) {
                int n = masuk.read(b, awal + dibaca, panjang - dibaca);
                if (n < 0) throw new IOException(
                        "Aliran LZ5 terpotong (data habis di tengah blok).");
                dibaca += n;
            }
            if (sisa > 0) sisa -= panjang;
        }
        long u32le() throws IOException {
            return byteWajib() | (byteWajib() << 8)
                    | (byteWajib() << 16) | ((long) byteWajib() << 24);
        }
        void lewati(long panjang) throws IOException {
            if (sisa >= 0 && panjang > sisa) throw new IOException(
                    "Aliran LZ5 terpotong (melebihi ukuran masuk).");
            long tertinggal = panjang;
            while (tertinggal > 0) {
                int n = masuk.read(buang, 0,
                        (int) Math.min(buang.length, tertinggal));
                if (n < 0) throw new IOException(
                        "Aliran LZ5 terpotong (frame skippable habis).");
                tertinggal -= n;
            }
            if (sisa > 0) sisa -= panjang;
        }
    }

    /**
     * Penulis hasil dengan cincin riwayat yang tumbuh sampai 4 MiB,
     * batas ukuran keluar, batas hasil per blok, dan checksum isi.
     */
    private static final class Penulis {
        private final OutputStream keluar;
        private final long ukuranKeluar; // -1 bila tidak diketahui
        private byte[] cincin = new byte[65536];
        private final byte[] tampung = new byte[8192];
        private int isiTampung;
        final XxHash32Arsip checksumIsi = new XxHash32Arsip();
        long total, totalBingkai;
        private long dasarBingkai, dasarBlok, sisaBlok;
        private final byte[] kamus;
        private final long geser; // posisi cincin = total + geser
        private long idKamusBingkai;
        Penulis(OutputStream keluar, long ukuranKeluar, byte[] kamus) {
            this.keluar = keluar; this.ukuranKeluar = ukuranKeluar;
            this.kamus = kamus;
            this.geser = kamus == null ? 0
                    : Math.min(kamus.length, JENDELA);
        }
        void mulaiBingkai(long idKamus) {
            totalBingkai = 0;
            checksumIsi.aturUlang();
            idKamusBingkai = idKamus;
            long posisi = total + geser;
            dasarBingkai = posisi;
            if (kamus != null && kamus.length > 0) {
                int riwayat = Math.min(kamus.length, JENDELA);
                tumbuh(0);
                for (int i = 0; i < riwayat; i++)
                    cincin[(int) ((posisi - riwayat + i)
                            % cincin.length)] =
                            kamus[kamus.length - riwayat + i];
                dasarBingkai = posisi - riwayat;
            }
        }
        void mulaiBlok(long maksBlok, boolean mandiri,
                boolean pertama) {
            sisaBlok = maksBlok;
            dasarBlok = (mandiri && !pertama) ? total + geser
                    : dasarBingkai;
        }
        private void periksa(long panjang) throws IOException {
            if (panjang > sisaBlok) throw new IOException(
                    "Aliran LZ5 rusak (hasil blok melebihi ukuran "
                    + "blok maksimum).");
            if (ukuranKeluar >= 0 && total + panjang > ukuranKeluar)
                throw new IOException("Aliran LZ5 rusak (keluaran "
                        + "melebihi ukuran yang dinyatakan).");
            sisaBlok -= panjang;
        }
        private void tumbuh(long tambahan) {
            long posisiAkhir = total + geser;
            while (cincin.length < JENDELA
                    && posisiAkhir + tambahan > cincin.length) {
                int baru = (int) Math.min(JENDELA, Math.max(
                        cincin.length * 2L, posisiAkhir + tambahan));
                byte[] ganti = new byte[baru];
                long jumlah = Math.min(posisiAkhir, cincin.length);
                for (long i = 0; i < jumlah; i++) {
                    long posisi = posisiAkhir - jumlah + i;
                    ganti[(int) (posisi % baru)] =
                            cincin[(int) (posisi % cincin.length)];
                }
                cincin = ganti;
            }
        }
        private void tulisMentah(byte[] b, int awal, int panjang)
                throws IOException {
            tumbuh(panjang);
            int i = 0;
            while (i < panjang) {
                int tempat = (int) ((total + geser + i)
                        % cincin.length);
                int ambil = Math.min(panjang - i, cincin.length - tempat);
                System.arraycopy(b, awal + i, cincin, tempat, ambil);
                i += ambil;
            }
            checksumIsi.tambah(b, awal, panjang);
            i = 0;
            while (i < panjang) {
                int ambil = Math.min(panjang - i,
                        tampung.length - isiTampung);
                System.arraycopy(b, awal + i, tampung, isiTampung,
                        ambil);
                isiTampung += ambil; i += ambil;
                if (isiTampung == tampung.length) siramTampung();
            }
            total += panjang; totalBingkai += panjang;
        }
        void tulis(byte[] b, int awal, int panjang) throws IOException {
            periksa(panjang);
            tulisMentah(b, awal, panjang);
        }
        void salin(int jarak, long panjang) throws IOException {
            if (jarak <= 0 || jarak > total + geser - dasarBlok
                    || jarak > cincin.length
                            && total + geser > cincin.length) {
                if (idKamusBingkai != 0 && jarak > totalBingkai)
                    throw new MesinArsipRar7z.PerluKamusException(
                            "LZ5", idKamusBingkai,
                            "Frame LZ5 memakai kamus DictID "
                            + idKamusBingkai
                            + " yang tidak ikut di dalam aliran; "
                            + "pilih berkas kamus LZ5 itu untuk "
                            + "mengekstrak.");
                throw new IOException("Aliran LZ5 rusak (offset "
                        + jarak + " di luar riwayat).");
            }
            periksa(panjang);
            byte[] potong = new byte[8192];
            long tertinggal = panjang;
            while (tertinggal > 0) {
                int ambil = (int) Math.min(potong.length, tertinggal);
                for (int i = 0; i < ambil; i++)
                    potong[i] = i < jarak
                            ? cincin[(int) ((total + geser + i - jarak)
                                    % cincin.length)]
                            : potong[i - jarak];
                tulisMentah(potong, 0, ambil);
                tertinggal -= ambil;
            }
        }
        private void siramTampung() throws IOException {
            if (isiTampung > 0) {
                keluar.write(tampung, 0, isiTampung);
                isiTampung = 0;
            }
        }
        void siram() throws IOException {
            siramTampung();
            keluar.flush();
        }
    }

    /**
     * Dekode aliran frame LZ5. ukuranMasuk adalah batas byte yang
     * boleh dibaca (-1 bila bebas); ukuranKeluar adalah ukuran hasil
     * yang dinyatakan (-1 bila bebas, selain itu diperiksa persis).
     * Aliran masuk dan keluar tidak ditutup; keluar hanya disiram.
     */
    public static void dekode(InputStream masuk, long ukuranMasuk,
            long ukuranKeluar, OutputStream keluar) throws IOException {
        dekode(masuk, ukuranMasuk, ukuranKeluar, keluar, null);
    }

    /** Sama seperti di atas, dengan kamus eksternal (null = tanpa
     *  kamus); ekor kamus 4 MiB menjadi riwayat awal tiap frame. */
    public static void dekode(InputStream masuk, long ukuranMasuk,
            long ukuranKeluar, OutputStream keluar, byte[] kamus)
            throws IOException {
        if (masuk == null || keluar == null)
            throw new IOException("Aliran LZ5 kosong.");
        Pembaca pembaca = new Pembaca(masuk, ukuranMasuk);
        Penulis penulis = new Penulis(keluar, ukuranKeluar, kamus);
        boolean adaBingkai = false;
        while (true) {
            int b0 = pembaca.byteBerikut();
            if (b0 < 0) break;
            int b1 = pembaca.byteWajib();
            int b2 = pembaca.byteWajib();
            int b3 = pembaca.byteWajib();
            if (b0 == 0x05 && b1 == 0x22 && b2 == 0x4D && b3 == 0x18) {
                dekodeBingkai(pembaca, penulis);
                adaBingkai = true;
            } else if (b0 >= 0x50 && b0 <= 0x5F && b1 == 0x2A
                    && b2 == 0x4D && b3 == 0x18) {
                pembaca.lewati(pembaca.u32le());
            } else {
                throw new IOException("Aliran LZ5 rusak (magic frame "
                        + "tidak dikenal).");
            }
        }
        penulis.siram();
        if (!adaBingkai && penulis.total == 0 && ukuranKeluar > 0)
            throw new IOException("Aliran LZ5 terpotong (tidak ada "
                    + "frame).");
        if (ukuranKeluar >= 0 && penulis.total != ukuranKeluar)
            throw new IOException("Aliran LZ5 terpotong (keluaran "
                    + penulis.total + " byte, seharusnya "
                    + ukuranKeluar + " byte).");
    }

    private static void dekodeBingkai(Pembaca pembaca, Penulis penulis)
            throws IOException {
        int flg = pembaca.byteWajib();
        int bd = pembaca.byteWajib();
        if ((flg & 0xC0) != 0x40 || (flg & 0x02) != 0
                || (bd & 0x8F) != 0)
            throw new IOException("Aliran LZ5 rusak (deskriptor frame "
                    + "tidak sah).");
        boolean mandiri = (flg & 0x20) != 0;
        boolean checksumBlok = (flg & 0x10) != 0;
        boolean adaUkuranIsi = (flg & 0x08) != 0;
        boolean checksumIsi = (flg & 0x04) != 0;
        int maksBlok = MAKS_BLOK[(bd >>> 4) & 7];
        if (maksBlok == 0) throw new IOException(
                "Aliran LZ5 rusak (ukuran blok maksimum tidak sah).");
        byte[] deskriptor = new byte[14];
        deskriptor[0] = (byte) flg; deskriptor[1] = (byte) bd;
        int isiDeskriptor = 2;
        long ukuranIsi = -1;
        if (adaUkuranIsi) {
            ukuranIsi = 0;
            for (int i = 0; i < 8; i++) {
                int b = pembaca.byteWajib();
                deskriptor[isiDeskriptor++] = (byte) b;
                ukuranIsi |= (long) b << (8 * i);
            }
            if (ukuranIsi < 0) throw new IOException(
                    "Aliran LZ5 rusak (ukuran isi terlalu besar).");
        }
        long dictId = 0;
        if ((flg & 0x01) != 0) { // DictID 4 byte
            for (int i = 0; i < 4; i++) {
                int b = pembaca.byteWajib();
                deskriptor[isiDeskriptor++] = (byte) b;
                dictId |= (long) b << (8 * i);
            }
        }
        int hc = pembaca.byteWajib();
        int hcHitung = (XxHash32Arsip.hitung(deskriptor, 0, isiDeskriptor)
                >>> 8) & 0xFF;
        if (hc != hcHitung) throw new IOException(
                "Aliran LZ5 rusak (checksum kepala frame salah).");
        penulis.mulaiBingkai(dictId);
        boolean pertama = true;
        while (true) {
            long kepalaBlok = pembaca.u32le();
            boolean tersimpan = (kepalaBlok & 0x80000000L) != 0;
            long ukuranBlok = kepalaBlok & 0x7FFFFFFFL;
            if (ukuranBlok == 0) break; // EndMark
            if (ukuranBlok > maksBlok) throw new IOException(
                    "Aliran LZ5 rusak (blok lebih besar dari ukuran "
                    + "blok maksimum).");
            byte[] blok = new byte[(int) ukuranBlok];
            pembaca.bacaTepat(blok, 0, blok.length);
            if (checksumBlok) {
                long tercatat = pembaca.u32le();
                if (tercatat != (XxHash32Arsip.hitung(blok, 0, blok.length)
                        & 0xFFFFFFFFL))
                    throw new IOException("Aliran LZ5 rusak (checksum "
                            + "blok salah).");
            }
            penulis.mulaiBlok(maksBlok, mandiri, pertama);
            pertama = false;
            if (tersimpan) penulis.tulis(blok, 0, blok.length);
            else dekodeBlok(blok, penulis);
        }
        if (checksumIsi) {
            long tercatat = pembaca.u32le();
            if (tercatat != (penulis.checksumIsi.nilai()
                    & 0xFFFFFFFFL))
                throw new IOException("Aliran LZ5 rusak (checksum isi "
                        + "salah).");
        }
        if (ukuranIsi >= 0 && penulis.totalBingkai != ukuranIsi)
            throw new IOException("Aliran LZ5 rusak (ukuran isi frame "
                    + penulis.totalBingkai + " byte, seharusnya "
                    + ukuranIsi + " byte).");
    }

    /** Satu blok terkompresi LZ5: urutan token/literal/offset/match. */
    private static void dekodeBlok(byte[] blok, Penulis penulis)
            throws IOException {
        int i = 0, akhir = blok.length, offsetTerakhir = 1;
        while (i < akhir) {
            int token = blok[i++] & 0xFF;
            int jenis; // 0=offset 10 bit, 1=16 bit, 2=24 bit, 3=terakhir
            int panjangLiteral, batasLiteral;
            if ((token & 0x80) != 0) {
                jenis = 0;
                panjangLiteral = (token >>> 3) & 3;
                batasLiteral = 3;
            } else if ((token & 0xC0) == 0) {
                jenis = 1;
                panjangLiteral = (token >>> 3) & 7;
                batasLiteral = 7;
            } else if ((token & 0xE0) == 0x40) {
                jenis = 2;
                panjangLiteral = (token >>> 3) & 3;
                batasLiteral = 3;
            } else {
                jenis = 3;
                panjangLiteral = (token >>> 3) & 3;
                batasLiteral = 3;
            }
            if (panjangLiteral == batasLiteral) {
                int tambahan;
                do {
                    if (i >= akhir) throw rusakBlok();
                    tambahan = blok[i++] & 0xFF;
                    panjangLiteral += tambahan;
                } while (tambahan == 255);
            }
            if (panjangLiteral > akhir - i) throw rusakBlok();
            penulis.tulis(blok, i, panjangLiteral);
            i += panjangLiteral;
            if (i >= akhir) break; // literal terakhir, tanpa match
            int offset;
            if (jenis == 0) {
                offset = (((token >>> 5) & 3) << 8) | (blok[i++] & 0xFF);
            } else if (jenis == 1) {
                if (akhir - i < 2) throw rusakBlok();
                offset = (blok[i] & 0xFF) | ((blok[i + 1] & 0xFF) << 8);
                i += 2;
            } else if (jenis == 2) {
                if (akhir - i < 3) throw rusakBlok();
                offset = (blok[i] & 0xFF) | ((blok[i + 1] & 0xFF) << 8)
                        | ((blok[i + 2] & 0xFF) << 16);
                i += 3;
            } else {
                offset = offsetTerakhir;
            }
            if (offset <= 0) throw new IOException(
                    "Aliran LZ5 rusak (offset nol).");
            offsetTerakhir = offset;
            long panjangMatch = (token & 7) + 3;
            if ((token & 7) == 7) {
                int tambahan;
                do {
                    if (i >= akhir) throw rusakBlok();
                    tambahan = blok[i++] & 0xFF;
                    panjangMatch += tambahan;
                } while (tambahan == 255);
            }
            penulis.salin(offset, panjangMatch);
        }
    }

    private static IOException rusakBlok() {
        return new IOException("Aliran LZ5 rusak (blok terkompresi "
                + "terpotong).");
    }
}
