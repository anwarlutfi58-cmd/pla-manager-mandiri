package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Dekoder Brotli (RFC 7932) dari nol: kepala aliran (WBITS),
 * metablock terkompresi/tidak terkompresi/metadata, perintah
 * sisip-salin, jarak pendek/postfix/direct, konteks literal dan
 * jarak, ganti blok, dan rujukan kamus statis.
 */
final class DekoderBrotli {
    private final PembacaBitBrotli pb;
    private final boolean pakaiKamus;
    private PenulisJendelaBrotli penulis;
    private final int[] jarakTerakhir = {4, 11, 15, 16};

    private DekoderBrotli(InputStream masuk, long ukuranMasuk,
            boolean pakaiKamus) {
        this.pb = new PembacaBitBrotli(masuk, ukuranMasuk);
        this.pakaiKamus = pakaiKamus;
    }

    static void dekode(InputStream masuk, long ukuranMasuk,
            long ukuranKeluar, OutputStream keluar, boolean pakaiKamus)
            throws IOException {
        new DekoderBrotli(masuk, ukuranMasuk, pakaiKamus)
                .jalankan(ukuranKeluar, keluar);
    }

    private void jalankan(long ukuranKeluar, OutputStream keluar)
            throws IOException {
        int wbits = bacaWbits();
        int ukuranJendela = (1 << wbits) - 16;
        penulis = new PenulisJendelaBrotli(keluar, ukuranKeluar,
                ukuranJendela);
        boolean terakhir = false;
        while (!terakhir) {
            terakhir = pb.baca1() != 0;
            if (terakhir && pb.baca1() != 0) break; // ISLASTEMPTY
            int mnibbles = pb.baca(2);
            if (mnibbles == 3) { // metablock metadata/kosong
                bacaMetadata();
                continue;
            }
            int nibble = 4 + mnibbles;
            long mlenMinus1 = pb.baca(nibble * 4);
            if (nibble > 4 && (mlenMinus1 >> ((nibble - 1) * 4)) == 0)
                throw new IOException("MLEN Brotli tidak sah.");
            long mlen = mlenMinus1 + 1;
            if (!terakhir && pb.baca1() != 0) { // ISUNCOMPRESSED
                pb.sejajarByte();
                for (long i = 0; i < mlen; i++)
                    penulis.tulis(pb.bacaByteMentah());
                continue;
            }
            dekodeMetablock(mlen);
        }
        pb.sejajarByte();
        penulis.selesai();
    }

    private int bacaWbits() throws IOException {
        if (pb.baca1() == 0) return 16;
        int n = pb.baca(3);
        if (n != 0) return 17 + n; // 18..24
        n = pb.baca(3);
        if (n == 0) return 17;
        if (n == 1) throw new IOException("WBITS Brotli tidak sah.");
        return 8 + n; // 10..15
    }

    private void bacaMetadata() throws IOException {
        if (pb.baca1() != 0)
            throw new IOException("Bit cadangan metadata Brotli bukan nol.");
        int bytePanjang = pb.baca(2);
        long panjang = 0;
        if (bytePanjang > 0) {
            long nilai = pb.baca(bytePanjang * 8);
            if (bytePanjang > 1
                    && (nilai >> ((bytePanjang - 1) * 8)) == 0)
                throw new IOException("Panjang metadata Brotli tidak sah.");
            panjang = nilai + 1;
        }
        pb.sejajarByte();
        pb.lewatiByte(panjang);
    }

    private void dekodeMetablock(long mlen) throws IOException {
        BlokBrotli blokLiteral = new BlokBrotli();
        BlokBrotli blokPerintah = new BlokBrotli();
        BlokBrotli blokJarak = new BlokBrotli();
        blokLiteral.bacaKepala(pb);
        blokPerintah.bacaKepala(pb);
        blokJarak.bacaKepala(pb);
        int npostfix = pb.baca(2);
        int ndirect = pb.baca(4) << npostfix;
        int[] modeKonteks = new int[blokLiteral.jumlahTipe];
        for (int i = 0; i < modeKonteks.length; i++)
            modeKonteks[i] = pb.baca(2);
        int ntreesL = BlokBrotli.bacaJumlah(pb);
        int[] petaL = ntreesL >= 2
                ? KonteksBrotli.bacaPeta(pb, 64 * blokLiteral.jumlahTipe,
                        ntreesL)
                : new int[64 * blokLiteral.jumlahTipe];
        int ntreesD = BlokBrotli.bacaJumlah(pb);
        int[] petaD = ntreesD >= 2
                ? KonteksBrotli.bacaPeta(pb, 4 * blokJarak.jumlahTipe,
                        ntreesD)
                : new int[4 * blokJarak.jumlahTipe];
        KodeAwalanBrotli[] pohonLiteral = new KodeAwalanBrotli[ntreesL];
        for (int i = 0; i < ntreesL; i++)
            pohonLiteral[i] = KodeAwalanBrotli.baca(pb, 256);
        KodeAwalanBrotli[] pohonPerintah =
                new KodeAwalanBrotli[blokPerintah.jumlahTipe];
        for (int i = 0; i < pohonPerintah.length; i++)
            pohonPerintah[i] = KodeAwalanBrotli.baca(pb, 704);
        int alfabetJarak = 16 + ndirect + (48 << npostfix);
        KodeAwalanBrotli[] pohonJarak = new KodeAwalanBrotli[ntreesD];
        for (int i = 0; i < ntreesD; i++)
            pohonJarak[i] = KodeAwalanBrotli.baca(pb, alfabetJarak);

        long dihasilkan = 0;
        byte[] kataKamus = new byte[40];
        while (dihasilkan < mlen) {
            blokPerintah.pakai(pb);
            int kode = pohonPerintah[blokPerintah.tipe].dekode(pb);
            int[] sel = selSisipSalin(kode);
            int kodeSisip = sel[1] + ((kode >> 3) & 7);
            int kodeSalin = sel[2] + (kode & 7);
            long panjangSisip = TabelBrotli.SISIP_DASAR[kodeSisip]
                    + pb.baca(TabelBrotli.SISIP_BIT[kodeSisip]);
            long panjangSalin = TabelBrotli.SALIN_DASAR[kodeSalin]
                    + pb.baca(TabelBrotli.SALIN_BIT[kodeSalin]);
            if (panjangSisip > mlen - dihasilkan)
                throw new IOException("Sisipan Brotli melebihi metablock.");
            for (long i = 0; i < panjangSisip; i++) {
                blokLiteral.pakai(pb);
                int cid = KonteksBrotli.idLiteral(
                        modeKonteks[blokLiteral.tipe],
                        penulis.p1, penulis.p2);
                int pohon = petaL[64 * blokLiteral.tipe + cid];
                penulis.tulis(pohonLiteral[pohon].dekode(pb));
                dihasilkan++;
            }
            if (dihasilkan >= mlen) break; // salinan terakhir diabaikan
            boolean jarakImplisit = kode < 128;
            int kodeJarak = 0;
            long jarak;
            if (jarakImplisit) {
                jarak = jarakTerakhir[0];
            } else {
                blokJarak.pakai(pb);
                int cid = KonteksBrotli.idJarak((int) Math.min(
                        panjangSalin, Integer.MAX_VALUE));
                int pohon = petaD[4 * blokJarak.tipe + cid];
                kodeJarak = pohonJarak[pohon].dekode(pb);
                jarak = hitungJarak(kodeJarak, npostfix, ndirect);
            }
            if (jarak <= 0)
                throw new IOException("Jarak Brotli tidak sah.");
            long jarakMaks = penulis.jarakMaks();
            if (jarak <= jarakMaks) {
                if (panjangSalin > mlen - dihasilkan)
                    throw new IOException("Salinan Brotli melebihi metablock.");
                penulis.salinDariJarak((int) jarak, (int) panjangSalin);
                dihasilkan += panjangSalin;
                if (kodeJarak != 0) dorongJarak(jarak);
            } else {
                if (!pakaiKamus)
                    throw new IOException(
                            "Rujukan kamus Brotli dalam mode tanpa kamus.");
                if (panjangSalin < 4 || panjangSalin > 24)
                    throw new IOException(
                            "Panjang kata kamus Brotli tidak sah.");
                long idKata = jarak - (jarakMaks + 1);
                if (idKata > Integer.MAX_VALUE)
                    throw new IOException("Id kata kamus Brotli tidak sah.");
                int panjangKata = KamusBrotli.kata((int) panjangSalin,
                        (int) idKata, kataKamus, 0);
                if (panjangKata > mlen - dihasilkan)
                    throw new IOException(
                            "Kata kamus Brotli melebihi metablock.");
                penulis.tulis(kataKamus, 0, panjangKata);
                dihasilkan += panjangKata;
                // Rujukan kamus tidak didorong ke cincin jarak terakhir.
            }
        }
    }

    private int[] selSisipSalin(int kode) {
        int[] hasil = TabelBrotli.SEL_SISIP_SALIN[0];
        for (int[] sel : TabelBrotli.SEL_SISIP_SALIN)
            if (kode >= sel[0]) hasil = sel;
        return hasil;
    }

    private long hitungJarak(int kodeJarak, int npostfix, int ndirect)
            throws IOException {
        if (kodeJarak < 16) {
            // Kode jarak pendek dari cincin jarak terakhir.
            int[] indeks = {0, 1, 2, 3, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1};
            int[] geser = {0, 0, 0, 0, -1, 1, -2, 2, -3, 3,
                    -1, 1, -2, 2, -3, 3};
            return (long) jarakTerakhir[indeks[kodeJarak]]
                    + geser[kodeJarak];
        }
        if (kodeJarak < 16 + ndirect) return kodeJarak - 15;
        int sisa = kodeJarak - ndirect - 16;
        int bitJarak = 1 + (sisa >> (npostfix + 1));
        long ekstra = pb.baca(bitJarak);
        int hcode = sisa >> npostfix;
        int lcode = sisa & ((1 << npostfix) - 1);
        long offset = ((2L + (hcode & 1)) << bitJarak) - 4;
        return ((offset + ekstra) << npostfix) + lcode + ndirect + 1;
    }

    private void dorongJarak(long jarak) {
        if (jarak > Integer.MAX_VALUE)
            jarak = Integer.MAX_VALUE;
        jarakTerakhir[3] = jarakTerakhir[2];
        jarakTerakhir[2] = jarakTerakhir[1];
        jarakTerakhir[1] = jarakTerakhir[0];
        jarakTerakhir[0] = (int) jarak;
    }
}
