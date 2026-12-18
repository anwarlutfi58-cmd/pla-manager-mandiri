package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Dekoder Zstandard (zstd, RFC 8878) dari nol untuk pla-manager-mandiri.
 * Nol pustaka orang lain; hanya java.io.
 *
 * Cakupan: bingkai zstd dan bingkai yang dapat dilewati (skippable),
 * bingkai berurutan, window descriptor, segmen tunggal, ukuran konten
 * ada/tidak, checksum xxHash64 diverifikasi, blok mentah/RLE/
 * terkompresi, literal mentah/RLE/Huffman 1X1 dan 4X1 (bobot langsung
 * maupun FSE, termasuk treeless), sekuens FSE mode bawaan/RLE/FSE/ulang,
 * dan kode offset berulang. Kamus eksternal ditolak dengan pesan jelas.
 *
 * Keluaran dialirkan; riwayat match disimpan dalam ring buffer terbatas
 * 8 MiB (lihat JendelaZstd), jadi berkas besar tidak ditampung utuh.
 */
public final class MesinZstd {
    private static final int MAGIC_ZSTD = 0xFD2FB528;
    private static final int MAGIC_LEWATI_AWAL = 0x184D2A50;
    private static final int MAGIC_LEWATI_AKHIR = 0x184D2A5F;
    private static final int BLOK_MAKS = 128 * 1024;

    private MesinZstd() {
    }

    /**
     * Dekode aliran zstd dari {@code masuk} ke {@code keluar}.
     *
     * @param ukuranMasuk byte terkompresi yang boleh dibaca, atau -1
     *                    bila tidak diketahui (baca sampai akhir aliran).
     *                    Bila diketahui, tidak satu byte pun di luar itu
     *                    dibaca, dan seluruhnya harus habis terpakai.
     * @param ukuranKeluar byte hasil yang diharapkan, atau -1 bila tidak
     *                     diketahui. Bila diketahui, hasil harus tepat
     *                     sebesar itu.
     * Kedua aliran tidak ditutup; itu urusan pemanggil.
     */
    public static void dekode(InputStream masuk, long ukuranMasuk,
                              long ukuranKeluar, OutputStream keluar)
            throws IOException {
        dekode(masuk, ukuranMasuk, ukuranKeluar, keluar, null);
    }

    /**
     * Sama seperti dekode di atas, dengan kamus eksternal yang
     * disediakan pemanggil (byte kamus terformat zstd atau isi kamus
     * mentah; null berarti tanpa kamus). Isi kamus menjadi riwayat
     * awal tiap bingkai dan tabel entropinya menjadi tabel
     * sebelumnya; ID kamus bingkai diperiksa cocok bila kamus
     * terformat dan bingkai menyatakan ID bukan nol.
     */
    public static void dekode(InputStream masuk, long ukuranMasuk,
                              long ukuranKeluar, OutputStream keluar,
                              byte[] kamus) throws IOException {
        if (masuk == null || keluar == null) {
            throw new IOException("Aliran Zstandard tidak boleh kosong");
        }
        if (ukuranMasuk < -1 || ukuranKeluar < -1) {
            throw new IOException("Ukuran Zstandard tidak masuk akal");
        }
        KamusZstd kamusUrai = kamus == null ? null
                : KamusZstd.urai(kamus);
        Pembaca pembaca = new Pembaca(masuk, ukuranMasuk);
        long totalKeluar = 0;
        int jumlahBingkai = 0;
        while (true) {
            int bytePertama = pembaca.bacaAwalBingkai();
            if (bytePertama < 0) {
                break;
            }
            int magic = bytePertama
                    | (pembaca.bacaPasti() << 8)
                    | (pembaca.bacaPasti() << 16)
                    | (pembaca.bacaPasti() << 24);
            if (magic >= MAGIC_LEWATI_AWAL && magic <= MAGIC_LEWATI_AKHIR) {
                long ukuranLewati = pembaca.bacaKecil(4);
                pembaca.lewati(ukuranLewati);
                jumlahBingkai++;
                continue;
            }
            if (magic != MAGIC_ZSTD) {
                throw new IOException("Bukan data Zstandard: magic "
                        + Integer.toHexString(magic));
            }
            long sisaKeluar = (ukuranKeluar >= 0)
                    ? ukuranKeluar - totalKeluar : -1;
            totalKeluar += dekodeBingkai(pembaca, keluar, sisaKeluar,
                    kamusUrai);
            jumlahBingkai++;
        }
        if (jumlahBingkai == 0 && ukuranKeluar != 0) {
            throw new IOException("Data Zstandard kosong");
        }
        if (ukuranKeluar >= 0 && totalKeluar != ukuranKeluar) {
            throw new IOException("Ukuran hasil Zstandard " + totalKeluar
                    + " tidak sama dengan yang diharapkan " + ukuranKeluar);
        }
        keluar.flush();
    }

    /** Satu bingkai zstd sesudah magic; mengembalikan byte hasilnya. */
    private static long dekodeBingkai(Pembaca pembaca, OutputStream keluar,
                                      long sisaKeluar, KamusZstd kamus)
            throws IOException {
        int deskriptor = pembaca.bacaPasti();
        if ((deskriptor & 0x08) != 0) {
            throw new IOException("Bit cadangan bingkai Zstandard terisi");
        }
        int benderaUkuranKonten = deskriptor >>> 6;
        boolean segmenTunggal = (deskriptor & 0x20) != 0;
        boolean adaChecksum = (deskriptor & 0x04) != 0;
        int benderaIdKamus = deskriptor & 0x03;

        long ukuranJendela = 0;
        if (!segmenTunggal) {
            int deskriptorJendela = pembaca.bacaPasti();
            int logJendela = 10 + (deskriptorJendela >>> 3);
            long dasar = 1L << logJendela;
            ukuranJendela = dasar + (dasar / 8) * (deskriptorJendela & 7);
        }
        int byteIdKamus = new int[]{0, 1, 2, 4}[benderaIdKamus];
        long idKamus = pembaca.bacaKecil(byteIdKamus);
        if (idKamus != 0 && kamus != null && kamus.idKamus != 0) {
            long topeng = byteIdKamus >= 4 ? 0xFFFFFFFFL
                    : (1L << (8 * byteIdKamus)) - 1;
            if ((kamus.idKamus & topeng) != idKamus) {
                throw new MesinArsipRar7z.PerluKamusException(
                        "Zstandard", idKamus,
                        "Kamus Zstandard tidak cocok: bingkai "
                        + "meminta ID kamus " + idKamus
                        + ", kamus yang disediakan ber-ID "
                        + kamus.idKamus + "; pilih berkas kamus "
                        + "Zstandard yang benar untuk mengekstrak.");
            }
        }
        int byteUkuranKonten;
        if (benderaUkuranKonten == 0) {
            byteUkuranKonten = segmenTunggal ? 1 : 0;
        } else {
            byteUkuranKonten = new int[]{0, 2, 4, 8}[benderaUkuranKonten];
        }
        boolean adaUkuranKonten = byteUkuranKonten > 0;
        long ukuranKonten = pembaca.bacaKecil(byteUkuranKonten);
        if (byteUkuranKonten == 2) {
            ukuranKonten += 256;
        }
        if (segmenTunggal) {
            ukuranJendela = ukuranKonten;
        }
        // Batas hasil satu blok: min(jendela, 128 KiB), dengan lantai
        // 1 KiB untuk segmen tunggal berukuran konten sangat kecil.
        // Ukuran terkompresi blok boleh melewati jendela kecil itu
        // (mis. deskripsi pohon Huffman), dibatasi 128 KiB saja.
        int blokMaks = (ukuranJendela < 0
                || ukuranJendela > BLOK_MAKS)
                ? BLOK_MAKS : (int) Math.max(1024, ukuranJendela);

        long batasKeluaran = sisaKeluar;
        if (adaUkuranKonten && ukuranKonten >= 0
                && (batasKeluaran < 0 || ukuranKonten < batasKeluaran)) {
            batasKeluaran = ukuranKonten;
        }
        MesinXxHash64 hash = new MesinXxHash64();
        long jendelaUntukRing = (ukuranJendela < 0)
                ? Long.MAX_VALUE : ukuranJendela;
        JendelaZstd jendela = new JendelaZstd(jendelaUntukRing, keluar,
                hash, batasKeluaran, kamus, idKamus);
        ZstdSekuens.Keadaan keadaan = new ZstdSekuens.Keadaan();
        keadaan.idKamusBingkai = idKamus;
        keadaan.kamusDisediakan = kamus != null;
        ZstdHuffman[] pohonSebelum = new ZstdHuffman[1];
        if (kamus != null) {
            keadaan.tabelLiteral = kamus.tabelLiteral;
            keadaan.tabelOffset = kamus.tabelOffset;
            keadaan.tabelCocok = kamus.tabelCocok;
            System.arraycopy(kamus.offsetUlang, 0,
                    keadaan.offsetUlang, 0, 3);
            pohonSebelum[0] = kamus.pohon;
        }
        try {

        while (true) {
            int kepalaBlok = (int) pembaca.bacaKecil(3);
            boolean blokTerakhir = (kepalaBlok & 1) != 0;
            int jenisBlok = (kepalaBlok >>> 1) & 3;
            int ukuranBlok = kepalaBlok >>> 3;
            if (jenisBlok == 3) {
                throw new IOException("Jenis blok Zstandard cadangan "
                        + "tidak dikenal");
            }
            int batasUkuranBlok = (jenisBlok == 2) ? BLOK_MAKS : blokMaks;
            if (ukuranBlok > batasUkuranBlok) {
                throw new IOException("Blok Zstandard melebihi ukuran "
                        + "maksimum blok bingkai ini");
            }
            if (jenisBlok == 0) {
                salinMentah(pembaca, jendela, ukuranBlok);
            } else if (jenisBlok == 1) {
                int b = pembaca.bacaPasti();
                jendela.tulisUlang((byte) b, ukuranBlok);
            } else {
                byte[] blok = new byte[ukuranBlok];
                pembaca.bacaPenuh(blok, 0, ukuranBlok);
                dekodeBlokTerkompresi(blok, jendela, keadaan, pohonSebelum,
                        blokMaks, ukuranJendela + jendela.riwayatAwal(),
                        idKamus);
            }
            if (blokTerakhir) {
                break;
            }
        }
        jendela.siram();
        long hasilBingkai = jendela.totalBingkai();
        if (adaUkuranKonten
                && Long.compareUnsigned(hasilBingkai, ukuranKonten) != 0) {
            throw new IOException("Ukuran konten Zstandard tidak cocok: "
                    + "dinyatakan " + Long.toUnsignedString(ukuranKonten)
                    + ", hasil " + hasilBingkai);
        }
        if (adaChecksum) {
            long checksum = pembaca.bacaKecil(4);
            if (checksum != (hash.hasil() & 0xFFFFFFFFL)) {
                throw new IOException("Checksum Zstandard tidak cocok, "
                        + "data rusak");
            }
        }
        return hasilBingkai;
        } finally {
            jendela.tutup();
        }
    }

    private static void salinMentah(Pembaca pembaca, JendelaZstd jendela,
                                    int ukuran) throws IOException {
        byte[] potongan = new byte[Math.min(8192, Math.max(1, ukuran))];
        int sisa = ukuran;
        while (sisa > 0) {
            int ambil = Math.min(potongan.length, sisa);
            pembaca.bacaPenuh(potongan, 0, ambil);
            jendela.tulis(potongan, 0, ambil);
            sisa -= ambil;
        }
    }

    /** Blok terkompresi: bagian literal lalu bagian sekuens. */
    private static void dekodeBlokTerkompresi(byte[] blok,
                                              JendelaZstd jendela,
                                              ZstdSekuens.Keadaan keadaan,
                                              ZstdHuffman[] pohonSebelum,
                                              int blokMaks,
                                              long ukuranJendela,
                                              long idKamus)
            throws IOException {
        if (blok.length == 0) {
            throw new IOException("Blok terkompresi Zstandard kosong");
        }
        int byte0 = blok[0] & 0xFF;
        int jenisLiteral = byte0 & 3;
        int formatUkuran = (byte0 >>> 2) & 3;
        int ukuranRegenerasi;
        int ukuranTerkompresi = -1;
        int byteKepala;
        boolean empatAliran = false;
        if (jenisLiteral <= 1) {
            if (formatUkuran == 0 || formatUkuran == 2) {
                ukuranRegenerasi = byte0 >>> 3;
                byteKepala = 1;
            } else if (formatUkuran == 1) {
                perluByte(blok, 2);
                ukuranRegenerasi = (byte0 >>> 4)
                        | ((blok[1] & 0xFF) << 4);
                byteKepala = 2;
            } else {
                perluByte(blok, 3);
                ukuranRegenerasi = (byte0 >>> 4)
                        | ((blok[1] & 0xFF) << 4)
                        | ((blok[2] & 0xFF) << 12);
                byteKepala = 3;
            }
        } else {
            int bitUkuran = (formatUkuran <= 1) ? 10
                    : (formatUkuran == 2) ? 14 : 18;
            byteKepala = (formatUkuran <= 1) ? 3
                    : (formatUkuran == 2) ? 4 : 5;
            perluByte(blok, byteKepala);
            long nilai = byte0 >>> 4;
            for (int i = 1; i < byteKepala; i++) {
                nilai |= (long) (blok[i] & 0xFF) << (4 + 8 * (i - 1));
            }
            int topeng = (1 << bitUkuran) - 1;
            ukuranRegenerasi = (int) (nilai & topeng);
            ukuranTerkompresi = (int) ((nilai >>> bitUkuran) & topeng);
            empatAliran = formatUkuran != 0;
        }
        if (ukuranRegenerasi > blokMaks) {
            throw new IOException("Literal Zstandard melebihi ukuran "
                    + "maksimum blok");
        }
        int isiLiteral;
        if (jenisLiteral == 0) {
            isiLiteral = ukuranRegenerasi;
        } else if (jenisLiteral == 1) {
            isiLiteral = 1;
        } else {
            isiLiteral = ukuranTerkompresi;
        }
        int akhirLiteral = byteKepala + isiLiteral;
        if (akhirLiteral > blok.length) {
            throw new IOException("Bagian literal Zstandard melebihi blok");
        }
        byte[] literal = new byte[ukuranRegenerasi];
        if (jenisLiteral == 0) {
            System.arraycopy(blok, byteKepala, literal, 0,
                    ukuranRegenerasi);
        } else if (jenisLiteral == 1) {
            java.util.Arrays.fill(literal, blok[byteKepala]);
        } else {
            ZstdHuffman pohon;
            int awalAliran;
            int panjangAliran;
            if (jenisLiteral == 2) {
                ZstdHuffman.HasilBaca hasil = ZstdHuffman.bacaPohon(
                        blok, byteKepala, akhirLiteral);
                pohon = hasil.pohon;
                pohonSebelum[0] = pohon;
                awalAliran = byteKepala + hasil.byteTerpakai;
                panjangAliran = akhirLiteral - awalAliran;
            } else {
                pohon = pohonSebelum[0];
                if (pohon == null) {
                    if (idKamus != 0)
                        throw new MesinArsipRar7z
                                .PerluKamusException("Zstandard",
                                idKamus, "Bingkai Zstandard "
                                + "membutuhkan kamus eksternal ID "
                                + idKamus + " yang tidak tersedia; "
                                + "pilih berkas kamus Zstandard itu "
                                + "untuk mengekstrak.");
                    throw new IOException("Literal treeless Zstandard "
                            + "tanpa pohon Huffman sebelumnya");
                }
                awalAliran = byteKepala;
                panjangAliran = isiLiteral;
            }
            pohon.dekodeLiteral(blok, awalAliran, panjangAliran,
                    empatAliran, literal, ukuranRegenerasi);
        }
        ZstdSekuens.jalankan(blok, akhirLiteral, blok.length, literal,
                jendela, keadaan, blokMaks, ukuranJendela);
    }

    private static void perluByte(byte[] blok, int jumlah)
            throws IOException {
        if (blok.length < jumlah) {
            throw new IOException("Kepala literal Zstandard terpotong");
        }
    }

    /**
     * Pembaca masuk yang menghormati batas ukuran masuk: tidak membaca
     * melewati batas (penting bila aliran zstd adalah satu penyandi di
     * tengah arsip), dan data terpotong dilaporkan jelas.
     */
    private static final class Pembaca {
        private final InputStream masuk;
        private final long batas; // -1 tidak diketahui
        private long terbaca = 0;

        Pembaca(InputStream masuk, long batas) {
            this.masuk = masuk;
            this.batas = batas;
        }

        /** Byte pertama bingkai berikutnya, atau -1 bila aliran habis. */
        int bacaAwalBingkai() throws IOException {
            if (batas >= 0 && terbaca >= batas) {
                return -1;
            }
            int b = masuk.read();
            if (b < 0) {
                if (batas >= 0) {
                    throw new IOException("Data Zstandard terpotong");
                }
                return -1;
            }
            terbaca++;
            return b;
        }

        int bacaPasti() throws IOException {
            if (batas >= 0 && terbaca >= batas) {
                throw new IOException("Data Zstandard terpotong");
            }
            int b = masuk.read();
            if (b < 0) {
                throw new IOException("Data Zstandard terpotong");
            }
            terbaca++;
            return b;
        }

        /** Baca n byte little-endian (0..8) sebagai long tak bertanda. */
        long bacaKecil(int n) throws IOException {
            long nilai = 0;
            for (int i = 0; i < n; i++) {
                nilai |= (long) bacaPasti() << (8 * i);
            }
            return nilai;
        }

        void bacaPenuh(byte[] tujuan, int awal, int panjang)
                throws IOException {
            if (batas >= 0 && terbaca + panjang > batas) {
                throw new IOException("Data Zstandard terpotong");
            }
            int sudah = 0;
            while (sudah < panjang) {
                int n = masuk.read(tujuan, awal + sudah, panjang - sudah);
                if (n < 0) {
                    throw new IOException("Data Zstandard terpotong");
                }
                sudah += n;
                terbaca += n;
            }
        }

        void lewati(long jumlah) throws IOException {
            if (batas >= 0 && terbaca + jumlah > batas) {
                throw new IOException("Bingkai lewati Zstandard terpotong");
            }
            byte[] buang = new byte[8192];
            long sisa = jumlah;
            while (sisa > 0) {
                int ambil = (int) Math.min(buang.length, sisa);
                int n = masuk.read(buang, 0, ambil);
                if (n < 0) {
                    throw new IOException("Bingkai lewati Zstandard "
                            + "terpotong");
                }
                terbaca += n;
                sisa -= n;
            }
        }
    }
}
