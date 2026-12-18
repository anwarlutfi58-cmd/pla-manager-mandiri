package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Tabel dekode FSE (Finite State Entropy) Zstandard, dibangun dari nol
 * mengikuti RFC 8878 bagian 4.1.
 *
 * Satu tabel berisi, untuk tiap state: simbolnya, berapa bit dibaca untuk
 * pindah state, dan baseline yang ditambahkan ke bit itu. Mode RLE
 * diwakili simbolRle >= 0 (satu simbol untuk semua sekuens, tanpa bit).
 */
final class ZstdFse {
    final int logAkurasi;
    final int[] simbol;
    final int[] jumlahBit;
    final int[] baseline;
    final int simbolRle; // -1 bila bukan RLE

    private ZstdFse(int logAkurasi, int[] simbol, int[] jumlahBit,
                    int[] baseline, int simbolRle) {
        this.logAkurasi = logAkurasi;
        this.simbol = simbol;
        this.jumlahBit = jumlahBit;
        this.baseline = baseline;
        this.simbolRle = simbolRle;
    }

    static ZstdFse rle(int simbol) {
        return new ZstdFse(0, new int[]{simbol}, new int[]{0},
                new int[]{0}, simbol);
    }

    /** State awal dari bitstream; RLE tidak membaca bit. */
    int stateAwal(ZstdBitTerbalik bit) throws IOException {
        if (simbolRle >= 0) {
            return 0;
        }
        return bit.baca(logAkurasi);
    }

    /** Pindah state sesudah simbol state ini dipakai. */
    int stateBerikut(int state, ZstdBitTerbalik bit) throws IOException {
        if (simbolRle >= 0) {
            return 0;
        }
        return baseline[state] + bit.baca(jumlahBit[state]);
    }

    /**
     * Bangun tabel dari distribusi ternormalisasi. Nilai -1 berarti
     * peluang "kurang dari 1" (satu state, reset penuh), 0 berarti
     * simbol tidak muncul, nilai positif adalah jumlah state simbol itu.
     * Jumlah semua peluang (dengan -1 dihitung 1) harus 1<<logAkurasi.
     */
    static ZstdFse dariDistribusi(int[] peluang, int logAkurasi)
            throws IOException {
        int ukuran = 1 << logAkurasi;
        int jumlah = 0;
        int bukanNol = 0;
        for (int p : peluang) {
            if (p < -1) {
                throw new IOException("Distribusi FSE Zstandard rusak");
            }
            if (p != 0) {
                bukanNol++;
                jumlah += (p == -1) ? 1 : p;
            }
        }
        if (jumlah != ukuran || bukanNol < 2) {
            throw new IOException("Distribusi FSE Zstandard rusak");
        }
        int[] simbol = new int[ukuran];
        int[] jumlahBit = new int[ukuran];
        int[] baseline = new int[ukuran];
        boolean[] terisi = new boolean[ukuran];

        // Simbol berpeluang -1 menempati state dari ujung tabel mundur.
        int ujung = ukuran - 1;
        for (int s = 0; s < peluang.length; s++) {
            if (peluang[s] == -1) {
                simbol[ujung] = s;
                jumlahBit[ujung] = logAkurasi;
                baseline[ujung] = 0;
                terisi[ujung] = true;
                ujung--;
            }
        }
        // Simbol lain disebar dengan langkah tetap, melewati state -1.
        int langkah = (ukuran >> 1) + (ukuran >> 3) + 3;
        int posisi = 0;
        for (int s = 0; s < peluang.length; s++) {
            for (int i = 0; i < peluang[s]; i++) {
                while (terisi[posisi]) {
                    posisi = (posisi + langkah) & (ukuran - 1);
                }
                simbol[posisi] = s;
                terisi[posisi] = true;
                posisi = (posisi + langkah) & (ukuran - 1);
            }
        }
        // Jumlah bit dan baseline per simbol: state-state simbol itu
        // diurutkan; state rendah membaca satu bit lebih banyak daripada
        // state tinggi, baseline diberikan mulai dari state tinggi.
        for (int s = 0; s < peluang.length; s++) {
            int c = peluang[s];
            if (c <= 0) {
                continue;
            }
            int[] state = new int[c];
            int k = 0;
            for (int i = 0; i < ukuran; i++) {
                if (simbol[i] == s) {
                    state[k++] = i;
                }
            }
            int bitMaks = logAkurasi - (31 - Integer.numberOfLeadingZeros(c));
            boolean pangkatDua = (c & (c - 1)) == 0;
            int jumlahBitMaks = pangkatDua ? c
                    : (Integer.highestOneBit(c) << 1) - c;
            int dasar = 0;
            for (int i = jumlahBitMaks; i < c; i++) {
                jumlahBit[state[i]] = bitMaks - 1;
                baseline[state[i]] = dasar;
                dasar += 1 << (bitMaks - 1);
            }
            for (int i = 0; i < jumlahBitMaks; i++) {
                jumlahBit[state[i]] = bitMaks;
                baseline[state[i]] = dasar;
                dasar += 1 << bitMaks;
            }
        }
        return new ZstdFse(logAkurasi, simbol, jumlahBit, baseline, -1);
    }

    /** Hasil membaca deskripsi tabel: tabelnya dan byte yang terpakai. */
    static final class HasilBaca {
        final ZstdFse tabel;
        final int byteTerpakai;

        HasilBaca(ZstdFse tabel, int byteTerpakai) {
            this.tabel = tabel;
            this.byteTerpakai = byteTerpakai;
        }
    }

    /**
     * Baca deskripsi tabel FSE (RFC 8878 bagian 4.1.1) dari data[awal..],
     * bitstream maju LSB-dulu. logMaks membatasi log akurasi, simbolMaks
     * adalah nilai simbol terbesar yang diizinkan konteks ini.
     */
    static HasilBaca bacaDeskripsi(byte[] data, int awal, int akhir,
                                   int logMaks, int simbolMaks)
            throws IOException {
        PembacaMaju bit = new PembacaMaju(data, awal, akhir);
        int logAkurasi = bit.baca(4) + 5;
        if (logAkurasi > logMaks) {
            throw new IOException("Log akurasi FSE Zstandard terlalu besar: "
                    + logAkurasi);
        }
        int ukuran = 1 << logAkurasi;
        int[] peluang = new int[simbolMaks + 1];
        int teralokasi = 0;
        int s = 0;
        while (teralokasi < ukuran) {
            if (s > simbolMaks) {
                throw new IOException("Simbol FSE Zstandard melebihi batas");
            }
            int sisaPeluang = ukuran - teralokasi;
            int nilaiMaks = sisaPeluang + 1; // nilai terbaca = peluang + 1
            int nilai = bacaNilaiPeluang(bit, nilaiMaks);
            int p = nilai - 1;
            peluang[s++] = p;
            teralokasi += (p == -1) ? 1 : p;
            if (teralokasi > ukuran) {
                throw new IOException("Distribusi FSE Zstandard rusak");
            }
            if (p == 0) {
                // Bendera ulang 2 bit: berapa nol lagi yang mengikuti.
                int ulang;
                do {
                    ulang = bit.baca(2);
                    for (int i = 0; i < ulang; i++) {
                        if (s > simbolMaks) {
                            throw new IOException(
                                    "Simbol FSE Zstandard melebihi batas");
                        }
                        peluang[s++] = 0;
                    }
                } while (ulang == 3);
            }
        }
        int byteTerpakai = (bit.posisiBit() + 7) / 8;
        return new HasilBaca(dariDistribusi(peluang, logAkurasi), byteTerpakai);
    }

    /**
     * Satu nilai peluang: nilai kecil memakai satu bit lebih sedikit.
     * Dengan nilaiMaks M dan n bit penuh, ambang T = (1<<n)-1-M nilai
     * pertama (0..T-1) ditulis n-1 bit; nilai T..M ditulis n bit, yang
     * di atas (1<<(n-1))-1 digeser naik sebesar T supaya tidak bentrok
     * dengan pola n-1 bit (contoh tabel 20 RFC 8878).
     */
    private static int bacaNilaiPeluang(PembacaMaju bit, int nilaiMaks)
            throws IOException {
        int n = 32 - Integer.numberOfLeadingZeros(nilaiMaks);
        if (n <= 1) {
            return bit.baca(1);
        }
        int ambang = (1 << n) - 1 - nilaiMaks;
        int intip = bit.intip(n);
        int bawah = intip & ((1 << (n - 1)) - 1);
        if (bawah < ambang) {
            bit.buang(n - 1);
            return bawah;
        }
        bit.buang(n);
        if (intip >= (1 << (n - 1)) + ambang) {
            return intip - ambang;
        }
        return intip;
    }

    /** Pembaca bit maju LSB-dulu untuk deskripsi tabel FSE. */
    private static final class PembacaMaju {
        private final byte[] data;
        private final int awal;
        private final int akhir;
        private int posisi; // dalam bit, dari awal

        PembacaMaju(byte[] data, int awal, int akhir) {
            this.data = data;
            this.awal = awal;
            this.akhir = akhir;
        }

        int posisiBit() {
            return posisi;
        }

        int intip(int n) throws IOException {
            int nilai = 0;
            for (int i = 0; i < n; i++) {
                int p = posisi + i;
                int idx = awal + (p >> 3);
                if (idx >= akhir) {
                    throw new IOException("Deskripsi FSE Zstandard terpotong");
                }
                nilai |= ((data[idx] >> (p & 7)) & 1) << i;
            }
            return nilai;
        }

        void buang(int n) {
            posisi += n;
        }

        int baca(int n) throws IOException {
            int nilai = intip(n);
            posisi += n;
            return nilai;
        }
    }

    // Distribusi bawaan (predefined) RFC 8878 bagian 3.1.1.3.2.2.
    private static final int[] DIST_PANJANG_LITERAL = {
            4, 3, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 1, 1, 1,
            2, 2, 2, 2, 2, 2, 2, 2, 2, 3, 2, 1, 1, 1, 1, 1,
            -1, -1, -1, -1};
    private static final int[] DIST_PANJANG_COCOK = {
            1, 4, 3, 2, 2, 2, 2, 2, 2, 1, 1, 1, 1, 1, 1, 1,
            1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1,
            1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, -1, -1,
            -1, -1, -1, -1, -1};
    private static final int[] DIST_OFFSET = {
            1, 1, 1, 1, 1, 1, 2, 2, 2, 1, 1, 1, 1, 1, 1, 1,
            1, 1, 1, 1, 1, 1, 1, 1, -1, -1, -1, -1, -1};

    static ZstdFse bawaanPanjangLiteral() throws IOException {
        return dariDistribusi(DIST_PANJANG_LITERAL, 6);
    }

    static ZstdFse bawaanPanjangCocok() throws IOException {
        return dariDistribusi(DIST_PANJANG_COCOK, 6);
    }

    static ZstdFse bawaanOffset() throws IOException {
        return dariDistribusi(DIST_OFFSET, 5);
    }
}
