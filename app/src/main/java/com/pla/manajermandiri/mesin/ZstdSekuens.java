package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Bagian sekuens blok terkompresi Zstandard (RFC 8878 3.1.1.3.2):
 * tiga tabel FSE (panjang literal, offset, panjang cocok) dengan mode
 * bawaan/RLE/FSE/ulang, satu bitstream mundur bersama, lalu pelaksanaan
 * sekuens termasuk kode offset berulang.
 */
final class ZstdSekuens {
    /** Keadaan antarblok dalam satu bingkai. */
    static final class Keadaan {
        ZstdFse tabelLiteral;
        ZstdFse tabelOffset;
        ZstdFse tabelCocok;
        final long[] offsetUlang = {1, 4, 8};
        long idKamusBingkai; // untuk pesan kesalahan kamus
        boolean kamusDisediakan;
    }

    // Kode panjang literal 0..35: baseline dan bit tambahan.
    private static final int[] LL_DASAR = {
            0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15,
            16, 18, 20, 22, 24, 28, 32, 40, 48, 64, 128, 256, 512,
            1024, 2048, 4096, 8192, 16384, 32768, 65536};
    private static final int[] LL_BIT = {
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            1, 1, 1, 1, 2, 2, 3, 3, 4, 6, 7, 8, 9, 10, 11, 12,
            13, 14, 15, 16};
    // Kode panjang cocok 0..52: baseline dan bit tambahan.
    private static final int[] ML_DASAR = {
            3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18,
            19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32,
            33, 34, 35, 37, 39, 41, 43, 47, 51, 59, 67, 83, 99, 131,
            259, 515, 1027, 2051, 4099, 8195, 16387, 32771, 65539};
    private static final int[] ML_BIT = {
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            1, 1, 1, 1, 2, 2, 3, 3, 4, 4, 5, 7, 8, 9, 10, 11,
            12, 13, 14, 15, 16};

    private ZstdSekuens() {
    }

    /**
     * Jalankan bagian sekuens blok[awal..akhir) memakai literal yang
     * sudah didekode. batasBlok adalah byte terbanyak yang boleh
     * dihasilkan blok ini; ukuranJendela jendela yang dinyatakan bingkai.
     */
    static void jalankan(byte[] blok, int awal, int akhir, byte[] literal,
                         JendelaZstd jendela, Keadaan keadaan,
                         int batasBlok, long ukuranJendela)
            throws IOException {
        long mulaiBlok = jendela.totalBingkai();
        if (awal >= akhir) {
            throw new IOException("Bagian sekuens Zstandard kosong");
        }
        int pos = awal;
        int byte0 = blok[pos++] & 0xFF;
        int jumlahSekuens;
        if (byte0 == 0) {
            if (pos != akhir) {
                throw new IOException("Bagian sekuens Zstandard berlebih");
            }
            tulisLiteralSisa(literal, 0, jendela, mulaiBlok, batasBlok);
            return;
        } else if (byte0 < 128) {
            jumlahSekuens = byte0;
        } else if (byte0 < 255) {
            if (pos >= akhir) {
                throw new IOException("Bagian sekuens Zstandard terpotong");
            }
            jumlahSekuens = ((byte0 - 128) << 8) + (blok[pos++] & 0xFF);
        } else {
            if (pos + 1 >= akhir) {
                throw new IOException("Bagian sekuens Zstandard terpotong");
            }
            jumlahSekuens = (blok[pos] & 0xFF)
                    + ((blok[pos + 1] & 0xFF) << 8) + 0x7F00;
            pos += 2;
        }
        // Tiap sekuens menghasilkan match minimal 3 byte.
        if (jumlahSekuens > batasBlok / 3 + 1) {
            throw new IOException("Jumlah sekuens Zstandard tidak masuk akal");
        }
        if (pos >= akhir) {
            throw new IOException("Bagian sekuens Zstandard terpotong");
        }
        int mode = blok[pos++] & 0xFF;
        if ((mode & 0x03) != 0) {
            throw new IOException("Mode sekuens Zstandard rusak");
        }
        int[] penunjuk = {pos};
        ZstdFse tabelLl = pilihTabel((mode >> 6) & 3, 0, blok, penunjuk,
                akhir, keadaan);
        ZstdFse tabelOf = pilihTabel((mode >> 4) & 3, 1, blok, penunjuk,
                akhir, keadaan);
        ZstdFse tabelMl = pilihTabel((mode >> 2) & 3, 2, blok, penunjuk,
                akhir, keadaan);
        keadaan.tabelLiteral = tabelLl;
        keadaan.tabelOffset = tabelOf;
        keadaan.tabelCocok = tabelMl;
        pos = penunjuk[0];
        if (pos >= akhir) {
            throw new IOException("Bitstream sekuens Zstandard kosong");
        }
        ZstdBitTerbalik bit = new ZstdBitTerbalik(blok, pos, akhir - pos);
        int stateLl = tabelLl.stateAwal(bit);
        int stateOf = tabelOf.stateAwal(bit);
        int stateMl = tabelMl.stateAwal(bit);
        int literalTerpakai = 0;
        for (int i = 0; i < jumlahSekuens; i++) {
            int kodeLl = tabelLl.simbol[stateLl];
            int kodeOf = tabelOf.simbol[stateOf];
            int kodeMl = tabelMl.simbol[stateMl];
            // Bit tambahan dibaca berurutan: offset, cocok, literal.
            long nilaiOffset = (1L << kodeOf) + bit.bacaPanjang(kodeOf);
            int panjangCocok = ML_DASAR[kodeMl] + bit.baca(ML_BIT[kodeMl]);
            int panjangLiteral = LL_DASAR[kodeLl] + bit.baca(LL_BIT[kodeLl]);
            if (panjangLiteral > literal.length - literalTerpakai) {
                throw new IOException("Literal Zstandard tidak cukup");
            }
            if (jendela.totalBingkai() - mulaiBlok + panjangLiteral
                    + panjangCocok > batasBlok) {
                throw new IOException("Blok Zstandard melebihi ukuran "
                        + "maksimum blok");
            }
            jendela.tulis(literal, literalTerpakai, panjangLiteral);
            literalTerpakai += panjangLiteral;
            long offset = selesaikanOffset(nilaiOffset, panjangLiteral,
                    keadaan.offsetUlang);
            if (offset > ukuranJendela && ukuranJendela > 0) {
                throw new IOException("Offset match Zstandard melebihi "
                        + "jendela bingkai");
            }
            jendela.salinMatch(offset, panjangCocok);
            if (i + 1 < jumlahSekuens) {
                // Urutan pembaruan state: literal, cocok, offset.
                stateLl = tabelLl.stateBerikut(stateLl, bit);
                stateMl = tabelMl.stateBerikut(stateMl, bit);
                stateOf = tabelOf.stateBerikut(stateOf, bit);
            }
        }
        if (bit.sisaBit() != 0) {
            throw new IOException("Bitstream sekuens Zstandard tidak habis "
                    + "tepat");
        }
        tulisLiteralSisa(literal, literalTerpakai, jendela, mulaiBlok,
                batasBlok);
    }

    private static void tulisLiteralSisa(byte[] literal, int terpakai,
                                         JendelaZstd jendela, long mulaiBlok,
                                         int batasBlok) throws IOException {
        int sisa = literal.length - terpakai;
        if (jendela.totalBingkai() - mulaiBlok + sisa > batasBlok) {
            throw new IOException("Blok Zstandard melebihi ukuran "
                    + "maksimum blok");
        }
        jendela.tulis(literal, terpakai, sisa);
    }

    /**
     * Mode tabel: 0 bawaan, 1 RLE (satu byte simbol), 2 deskripsi FSE,
     * 3 ulang tabel blok sebelumnya. Jenis: 0 literal, 1 offset, 2 cocok.
     * Urutan tabel di aliran: literal, offset, cocok.
     */
    private static ZstdFse pilihTabel(int mode, int jenis, byte[] blok,
                                      int[] penunjuk, int akhir,
                                      Keadaan keadaan) throws IOException {
        int simbolMaks = (jenis == 0) ? 35 : (jenis == 1) ? 31 : 52;
        int logMaks = (jenis == 1) ? 8 : 9;
        switch (mode) {
            case 0:
                if (jenis == 0) {
                    return ZstdFse.bawaanPanjangLiteral();
                }
                return (jenis == 1) ? ZstdFse.bawaanOffset()
                        : ZstdFse.bawaanPanjangCocok();
            case 1: {
                if (penunjuk[0] >= akhir) {
                    throw new IOException("Tabel RLE Zstandard terpotong");
                }
                int simbol = blok[penunjuk[0]++] & 0xFF;
                if (simbol > simbolMaks) {
                    throw new IOException("Simbol RLE Zstandard melebihi "
                            + "batas");
                }
                return ZstdFse.rle(simbol);
            }
            case 2: {
                ZstdFse.HasilBaca hasil = ZstdFse.bacaDeskripsi(
                        blok, penunjuk[0], akhir, logMaks, simbolMaks);
                penunjuk[0] += hasil.byteTerpakai;
                return hasil.tabel;
            }
            default: {
                ZstdFse sebelum = (jenis == 0) ? keadaan.tabelLiteral
                        : (jenis == 1) ? keadaan.tabelOffset
                        : keadaan.tabelCocok;
                if (sebelum == null) {
                    if (keadaan.idKamusBingkai != 0)
                        throw new MesinArsipRar7z
                                .PerluKamusException("Zstandard",
                                keadaan.idKamusBingkai,
                                "Bingkai Zstandard membutuhkan "
                                + "kamus eksternal ID "
                                + keadaan.idKamusBingkai
                                + (keadaan.kamusDisediakan
                                        ? ", kamus yang disediakan "
                                                + "tidak cocok"
                                        : " yang tidak tersedia")
                                + "; pilih berkas kamus Zstandard "
                                + "itu untuk mengekstrak.");
                    throw new IOException("Mode ulang FSE Zstandard "
                            + "tanpa tabel sebelumnya");
                }
                return sebelum;
            }
        }
    }

    /**
     * Nilai offset 1..3 adalah kode berulang. Bila panjang literal 0,
     * kodenya bergeser: 1 berarti offset ulang kedua, 2 ketiga, dan 3
     * berarti offset ulang pertama dikurangi 1 (diperlakukan sebagai
     * offset baru). Nilai di atas 3 adalah offset sebenarnya + 3.
     * Daftar offset ulang selalu diperbarui menurut recency.
     */
    private static long selesaikanOffset(long nilaiOffset,
                                         int panjangLiteral,
                                         long[] ulang) throws IOException {
        if (nilaiOffset > 3 || (nilaiOffset == 3 && panjangLiteral == 0)) {
            long offset = (nilaiOffset > 3) ? nilaiOffset - 3 : ulang[0] - 1;
            if (offset < 1) {
                throw new IOException("Offset berulang Zstandard rusak");
            }
            ulang[2] = ulang[1];
            ulang[1] = ulang[0];
            ulang[0] = offset;
            return offset;
        }
        int indeks = (int) nilaiOffset - 1;
        if (panjangLiteral == 0) {
            indeks++; // nilai 1 -> ulang[1], nilai 2 -> ulang[2]
        }
        long offset = ulang[indeks];
        // Putar daftar sampai offset terpilih menjadi yang pertama.
        for (int i = indeks; i > 0; i--) {
            ulang[i] = ulang[i - 1];
        }
        ulang[0] = offset;
        return offset;
    }
}
