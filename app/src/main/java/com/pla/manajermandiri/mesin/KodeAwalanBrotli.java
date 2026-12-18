package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Kode awalan (Huffman) kanonis Brotli, RFC 7932 pasal 3:
 * bentuk sederhana (HSKIP=1) dan kompleks dengan kode panjang-kode
 * termasuk pengulangan 16/17 yang berurutan.
 */
final class KodeAwalanBrotli {
    private static final int[] URUTAN_PANJANG = {
            1, 2, 3, 4, 0, 5, 17, 6, 16, 7, 8, 9, 10, 11, 12, 13, 14, 15};

    private final int[] hitung = new int[16]; // jumlah kode per panjang
    private final int[] simbol; // simbol urut (panjang, simbol)
    private final int simbolTunggal; // >=0 bila kode 0-bit satu simbol

    private KodeAwalanBrotli(int[] panjangKode, int simbolTunggal) {
        this.simbolTunggal = simbolTunggal;
        int total = 0;
        for (int p : panjangKode) {
            if (p > 0) {
                hitung[p]++;
                total++;
            }
        }
        simbol = new int[total];
        int[] posisi = new int[16];
        int jalan = 0;
        for (int p = 1; p < 16; p++) {
            posisi[p] = jalan;
            jalan += hitung[p];
        }
        for (int s = 0; s < panjangKode.length; s++) {
            int p = panjangKode[s];
            if (p > 0) simbol[posisi[p]++] = s;
        }
    }

    int dekode(PembacaBitBrotli pb) throws IOException {
        if (simbolTunggal >= 0) return simbolTunggal;
        int kode = 0;
        int pertama = 0;
        int indeks = 0;
        for (int p = 1; p < 16; p++) {
            kode = (kode << 1) | pb.baca1();
            int n = hitung[p];
            if (kode - pertama < n) return simbol[indeks + kode - pertama];
            indeks += n;
            pertama = (pertama + n) << 1;
        }
        throw new IOException("Kode awalan Brotli tidak sah.");
    }

    private static void periksaKraft(int[] panjangKode) throws IOException {
        long ruang = 32768;
        int bukanNol = 0;
        for (int p : panjangKode) {
            if (p > 0) {
                bukanNol++;
                ruang -= 32768 >> p;
            }
        }
        if (ruang != 0 || bukanNol < 2)
            throw new IOException("Panjang kode awalan Brotli tidak sah.");
    }

    /** Baca satu kode awalan untuk alfabet sebesar ukuranAlfabet. */
    static KodeAwalanBrotli baca(PembacaBitBrotli pb, int ukuranAlfabet)
            throws IOException {
        int hskip = pb.baca(2);
        if (hskip == 1) return bacaSederhana(pb, ukuranAlfabet);
        return bacaKompleks(pb, ukuranAlfabet, hskip);
    }

    private static KodeAwalanBrotli bacaSederhana(PembacaBitBrotli pb,
            int ukuranAlfabet) throws IOException {
        int nsym = pb.baca(2) + 1;
        int bitAlfabet = 0;
        while ((1 << bitAlfabet) < ukuranAlfabet) bitAlfabet++;
        int[] lambang = new int[nsym];
        for (int i = 0; i < nsym; i++) {
            lambang[i] = pb.baca(bitAlfabet);
            if (lambang[i] >= ukuranAlfabet)
                throw new IOException("Simbol kode sederhana Brotli di luar alfabet.");
            for (int j = 0; j < i; j++)
                if (lambang[j] == lambang[i])
                    throw new IOException("Simbol kode sederhana Brotli ganda.");
        }
        if (nsym == 1)
            return new KodeAwalanBrotli(new int[ukuranAlfabet], lambang[0]);
        int[] panjang = new int[ukuranAlfabet];
        if (nsym == 2) {
            panjang[lambang[0]] = 1;
            panjang[lambang[1]] = 1;
        } else if (nsym == 3) {
            panjang[lambang[0]] = 1;
            panjang[lambang[1]] = 2;
            panjang[lambang[2]] = 2;
        } else {
            int pilih = pb.baca1();
            if (pilih == 0) {
                for (int s : lambang) panjang[s] = 2;
            } else {
                panjang[lambang[0]] = 1;
                panjang[lambang[1]] = 2;
                panjang[lambang[2]] = 3;
                panjang[lambang[3]] = 3;
            }
        }
        periksaKraft(panjang);
        return new KodeAwalanBrotli(panjang, -1);
    }

    private static KodeAwalanBrotli bacaKompleks(PembacaBitBrotli pb,
            int ukuranAlfabet, int hskip) throws IOException {
        // Panjang kode untuk alfabet panjang-kode (18 simbol).
        int[] panjangKk = new int[18];
        int ruang = 32;
        int bukanNol = 0;
        int tunggal = -1;
        for (int i = hskip; i < 18 && ruang > 0; i++) {
            int nilai = bacaNilaiPanjangTetap(pb);
            panjangKk[URUTAN_PANJANG[i]] = nilai;
            if (nilai > 0) {
                bukanNol++;
                tunggal = URUTAN_PANJANG[i];
                ruang -= 32 >> nilai;
            }
        }
        if (ruang < 0)
            throw new IOException("Kode panjang-kode Brotli tidak sah.");
        KodeAwalanBrotli kodeKk;
        if (ruang > 0) {
            // Hanya sah bila tepat satu panjang bukan nol: kode 0-bit.
            if (bukanNol != 1)
                throw new IOException("Kode panjang-kode Brotli tidak lengkap.");
            kodeKk = new KodeAwalanBrotli(new int[18], tunggal);
        } else {
            if (bukanNol < 2)
                throw new IOException("Kode panjang-kode Brotli tidak sah.");
            kodeKk = new KodeAwalanBrotli(panjangKk, -1);
        }
        int[] panjang = bacaPanjangKode(pb, kodeKk, ukuranAlfabet);
        periksaKraft(panjang);
        return new KodeAwalanBrotli(panjang, -1);
    }

    /** Nilai 0..5 dengan kode tetap pasal 3.5 (bit dibaca berurutan). */
    private static int bacaNilaiPanjangTetap(PembacaBitBrotli pb)
            throws IOException {
        // Urutan baca: 0->0,0 ; 4->1,0 ; 3->0,1 ; 2->1,1,0 ;
        // 1->1,1,1,0 ; 5->1,1,1,1.
        int b1 = pb.baca1();
        int b2 = pb.baca1();
        if (b1 == 0) return b2 == 0 ? 0 : 3;
        if (b2 == 0) return 4;
        int b3 = pb.baca1();
        if (b3 == 0) return 2;
        return pb.baca1() == 0 ? 1 : 5;
    }

    private static int[] bacaPanjangKode(PembacaBitBrotli pb,
            KodeAwalanBrotli kodeKk, int ukuranAlfabet) throws IOException {
        int[] panjang = new int[ukuranAlfabet];
        int terisi = 0;
        int ruang = 32768;
        int sebelum = 8; // panjang bukan-nol sebelumnya, awal 8
        int kodeTunda = 0; // 16/17 yang belum dikeluarkan, 0 = tidak ada
        int ulangTunda = 0;
        while (terisi < ukuranAlfabet && ruang > 0) {
            int kode = kodeKk.dekode(pb);
            if (kode < 16) {
                if (kodeTunda != 0) {
                    int nilai = kodeTunda == 16 ? sebelum : 0;
                    terisi = keluarkan(panjang, terisi, nilai, ulangTunda);
                    if (nilai > 0) ruang -= ulangTunda * (32768 >> nilai);
                    kodeTunda = 0;
                    ulangTunda = 0;
                    if (ruang < 0 || terisi >= ukuranAlfabet) break;
                }
                panjang[terisi++] = kode;
                if (kode > 0) {
                    sebelum = kode;
                    ruang -= 32768 >> kode;
                }
            } else {
                int delta = pb.baca(kode == 16 ? 2 : 3) + 3;
                if (kodeTunda == kode) {
                    int faktor = kode == 16 ? 4 : 8;
                    ulangTunda = faktor * (ulangTunda - 2) + delta;
                } else {
                    if (kodeTunda != 0) {
                        int nilai = kodeTunda == 16 ? sebelum : 0;
                        terisi = keluarkan(panjang, terisi, nilai, ulangTunda);
                        if (nilai > 0) ruang -= ulangTunda * (32768 >> nilai);
                        if (ruang < 0)
                            throw new IOException("Panjang kode Brotli berlebih.");
                    }
                    kodeTunda = kode;
                    ulangTunda = delta;
                }
                // Keluarkan sekarang bila sudah memenuhi alfabet/ruang,
                // karena sesudah itu tidak ada simbol lagi yang dibaca.
                int nilai = kode == 16 ? sebelum : 0;
                boolean penuh = terisi + ulangTunda >= ukuranAlfabet
                        || (nilai > 0
                                && ruang - ulangTunda * (32768 >> nilai) == 0);
                if (penuh) {
                    terisi = keluarkan(panjang, terisi, nilai, ulangTunda);
                    if (nilai > 0) ruang -= ulangTunda * (32768 >> nilai);
                    kodeTunda = 0;
                    ulangTunda = 0;
                }
            }
        }
        if (kodeTunda != 0)
            throw new IOException("Pengulangan panjang kode Brotli menggantung.");
        if (ruang != 0)
            throw new IOException("Panjang kode awalan Brotli tidak lengkap.");
        return panjang;
    }

    private static int keluarkan(int[] panjang, int terisi, int nilai,
            int ulang) throws IOException {
        if (terisi + ulang > panjang.length)
            throw new IOException("Panjang kode Brotli melebihi alfabet.");
        for (int i = 0; i < ulang; i++) panjang[terisi++] = nilai;
        return terisi;
    }
}
