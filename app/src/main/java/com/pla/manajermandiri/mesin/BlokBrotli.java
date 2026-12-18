package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Status satu kategori blok (literal/perintah/jarak) dalam metablock:
 * jumlah tipe, tipe sekarang/sebelumnya, sisa hitung blok, dan kode
 * awalan ganti-blok. RFC 7932 pasal 6 dan 9.2.
 */
final class BlokBrotli {
    int jumlahTipe = 1;
    int tipe;
    private int tipeSebelum = 1;
    private long sisaHitung = 16777216L;
    private KodeAwalanBrotli kodeTipe;
    private KodeAwalanBrotli kodeHitung;

    /** Baca NBLTYPES dan, bila >=2, kode ganti-blok + hitung pertama. */
    void bacaKepala(PembacaBitBrotli pb) throws IOException {
        jumlahTipe = bacaJumlah(pb);
        tipe = 0;
        tipeSebelum = 1;
        if (jumlahTipe >= 2) {
            kodeTipe = KodeAwalanBrotli.baca(pb, jumlahTipe + 2);
            kodeHitung = KodeAwalanBrotli.baca(pb, 26);
            sisaHitung = bacaHitung(pb);
        } else {
            sisaHitung = 16777216L;
        }
    }

    /** Kode jumlah variabel 1..256 (NBLTYPES/NTREES, pasal 9.2). */
    static int bacaJumlah(PembacaBitBrotli pb) throws IOException {
        if (pb.baca1() == 0) return 1;
        int n = pb.baca(3);
        if (n == 0) return 2;
        int dasar = 1 + (1 << n); // n=1->3, 2->5, 3->9, ..., 7->129
        return dasar + pb.baca(n);
    }

    private long bacaHitung(PembacaBitBrotli pb) throws IOException {
        int kode = kodeHitung.dekode(pb);
        return TabelBrotli.BLOK_DASAR[kode]
                + pb.baca(TabelBrotli.BLOK_BIT[kode]);
    }

    /** Pakai satu satuan blok; ganti tipe bila hitung habis. */
    void pakai(PembacaBitBrotli pb) throws IOException {
        if (sisaHitung == 0) {
            int simbol = kodeTipe.dekode(pb);
            int baru;
            if (simbol == 0) {
                baru = tipeSebelum;
            } else if (simbol == 1) {
                baru = tipe + 1;
                if (baru >= jumlahTipe) baru = 0;
            } else {
                baru = simbol - 2;
            }
            if (baru >= jumlahTipe)
                throw new IOException("Tipe blok Brotli tidak sah.");
            tipeSebelum = tipe;
            tipe = baru;
            sisaHitung = bacaHitung(pb);
        }
        sisaHitung--;
    }
}
