package com.pla.manajermandiri.mesin;

/** Pembaca bit MSB-dulu untuk dekoder video tulisan sendiri. */
final class MesinBit {
    final byte[] data;
    int posisi; // bit

    MesinBit(byte[] data) { this.data = data; }

    int baca(int n) {
        int v = 0;
        for (int i = 0; i < n; i++) {
            int byteIdx = posisi >> 3;
            int bit = byteIdx < data.length
                    ? (data[byteIdx] >> (7 - (posisi & 7))) & 1 : 0;
            v = (v << 1) | bit;
            posisi++;
        }
        return v;
    }

    int bacaTanda(int n) {
        int v = baca(n);
        return v >= (1 << (n - 1)) ? v - (1 << n) : v;
    }

    int intip(int n) {
        int simpan = posisi;
        int v = baca(n);
        posisi = simpan;
        return v;
    }

    void lewati(int n) { posisi += n; }

    boolean habis() { return posisi >= data.length * 8; }

    /** Cocokkan VLC: tabel {kode, panjang} -> indeks, -1 gagal. */
    int vlc(int[][] tabel) {
        for (int i = 0; i < tabel.length; i++) {
            int panjang = tabel[i][1];
            if (panjang <= 0) continue;
            if (intip(panjang) == tabel[i][0]) {
                // Pastikan bukan awalan kode lain yang lebih
                // panjang: tabel standar bebas awalan, jadi
                // kecocokan terpanjang yang menang.
                int terbaik = i, terbaikPanjang = panjang;
                for (int j = 0; j < tabel.length; j++) {
                    int pj = tabel[j][1];
                    if (pj > terbaikPanjang
                            && intip(pj) == tabel[j][0]) {
                        terbaik = j;
                        terbaikPanjang = pj;
                    }
                }
                posisi += terbaikPanjang;
                return terbaik;
            }
        }
        return -1;
    }
}
