package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Kamus eksternal Zstandard (RFC 8878 bagian 5), diurai dari nol.
 *
 * Dua bentuk: kamus terformat (magic 37 A4 30 EC, ID kamus 4 byte,
 * tabel entropi Huffman + FSE offset/panjang cocok/panjang literal,
 * tiga offset berulang u32 LE, lalu isi kamus) dan kamus mentah
 * (seluruh byte adalah isi, tanpa ID dan tanpa tabel entropi).
 * Isi kamus menjadi riwayat awal bingkai: match boleh merujuk ke
 * dalamnya, tetapi isi kamus tidak dikeluarkan dan tidak ikut
 * checksum. Tabel entropi kamus menjadi tabel "sebelumnya" untuk
 * mode ulang FSE dan literal treeless pada blok pertama.
 */
final class KamusZstd {
    final long idKamus; // 0 untuk kamus mentah
    final byte[] isi;
    final int isiAwal;
    final int isiPanjang;
    final ZstdHuffman pohon; // null untuk kamus mentah
    final ZstdFse tabelLiteral;
    final ZstdFse tabelOffset;
    final ZstdFse tabelCocok;
    final long[] offsetUlang;

    private KamusZstd(long idKamus, byte[] isi, int isiAwal,
            int isiPanjang, ZstdHuffman pohon, ZstdFse tabelLiteral,
            ZstdFse tabelOffset, ZstdFse tabelCocok,
            long[] offsetUlang) {
        this.idKamus = idKamus;
        this.isi = isi;
        this.isiAwal = isiAwal;
        this.isiPanjang = isiPanjang;
        this.pohon = pohon;
        this.tabelLiteral = tabelLiteral;
        this.tabelOffset = tabelOffset;
        this.tabelCocok = tabelCocok;
        this.offsetUlang = offsetUlang;
    }

    static KamusZstd urai(byte[] kamus) throws IOException {
        if (kamus == null || kamus.length == 0)
            throw new IOException("Kamus Zstandard kosong");
        boolean terformat = kamus.length >= 8
                && (kamus[0] & 0xFF) == 0x37
                && (kamus[1] & 0xFF) == 0xA4
                && (kamus[2] & 0xFF) == 0x30
                && (kamus[3] & 0xFF) == 0xEC;
        if (!terformat) {
            return new KamusZstd(0, kamus, 0, kamus.length, null,
                    null, null, null, new long[]{1, 4, 8});
        }
        long id = u32le(kamus, 4);
        int pos = 8;
        try {
            ZstdHuffman.HasilBaca huf =
                    ZstdHuffman.bacaPohon(kamus, pos, kamus.length);
            pos += huf.byteTerpakai;
            // Urutan tabel FSE kamus: offset, panjang cocok,
            // panjang literal (RFC 8878 bagian 5.1).
            ZstdFse.HasilBaca of = ZstdFse.bacaDeskripsi(
                    kamus, pos, kamus.length, 8, 31);
            pos += of.byteTerpakai;
            ZstdFse.HasilBaca ml = ZstdFse.bacaDeskripsi(
                    kamus, pos, kamus.length, 9, 52);
            pos += ml.byteTerpakai;
            ZstdFse.HasilBaca ll = ZstdFse.bacaDeskripsi(
                    kamus, pos, kamus.length, 9, 35);
            pos += ll.byteTerpakai;
            if (pos + 12 > kamus.length)
                throw new IOException("offset berulang terpotong");
            long[] ulang = {u32le(kamus, pos), u32le(kamus, pos + 4),
                    u32le(kamus, pos + 8)};
            pos += 12;
            return new KamusZstd(id, kamus, pos, kamus.length - pos,
                    huf.pohon, ll.tabel, of.tabel, ml.tabel, ulang);
        } catch (IOException e) {
            throw new IOException("Kamus Zstandard terformat rusak: "
                    + e.getMessage());
        }
    }

    private static long u32le(byte[] b, int i) {
        return (b[i] & 0xFFL) | ((b[i + 1] & 0xFFL) << 8)
                | ((b[i + 2] & 0xFFL) << 16)
                | ((b[i + 3] & 0xFFL) << 24);
    }
}
