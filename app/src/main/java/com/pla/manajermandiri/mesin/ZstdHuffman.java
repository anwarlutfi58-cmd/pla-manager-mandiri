package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Huffman untuk literal Zstandard (RFC 8878 bagian 4.2), dari nol.
 *
 * Pohon dinyatakan sebagai bobot per simbol; bobot simbol terakhir tidak
 * dikirim melainkan disimpulkan. Bobot dikirim langsung 4 bit per bobot
 * atau terkompresi FSE dengan dua state berselang-seling. Aliran Huffman
 * dibaca mundur; satu aliran (1X1) atau empat aliran (4X1) dengan tabel
 * lompat.
 */
final class ZstdHuffman {
    private final int bitMaks;
    private final int[] simbolDi;   // tabel intip 1<<bitMaks
    private final int[] panjangDi;  // panjang kode entri tabel itu

    private ZstdHuffman(int bitMaks, int[] simbolDi, int[] panjangDi) {
        this.bitMaks = bitMaks;
        this.simbolDi = simbolDi;
        this.panjangDi = panjangDi;
    }

    /** Hasil membaca deskripsi pohon: pohonnya dan byte yang terpakai. */
    static final class HasilBaca {
        final ZstdHuffman pohon;
        final int byteTerpakai;

        HasilBaca(ZstdHuffman pohon, int byteTerpakai) {
            this.pohon = pohon;
            this.byteTerpakai = byteTerpakai;
        }
    }

    /**
     * Baca deskripsi pohon dari data[awal..akhir). Byte pertama >= 128
     * berarti bobot langsung; di bawah itu adalah panjang aliran FSE
     * bobot yang mengikutinya.
     */
    static HasilBaca bacaPohon(byte[] data, int awal, int akhir)
            throws IOException {
        if (awal >= akhir) {
            throw new IOException("Deskripsi Huffman Zstandard terpotong");
        }
        int kepala = data[awal] & 0xFF;
        int[] bobot;
        int terpakai;
        if (kepala >= 128) {
            int jumlah = kepala - 127;
            terpakai = 1 + (jumlah + 1) / 2;
            if (awal + terpakai > akhir) {
                throw new IOException("Deskripsi Huffman Zstandard terpotong");
            }
            bobot = new int[jumlah];
            for (int i = 0; i < jumlah; i++) {
                int b = data[awal + 1 + i / 2] & 0xFF;
                bobot[i] = (i % 2 == 0) ? (b >> 4) : (b & 0xF);
            }
        } else {
            terpakai = 1 + kepala;
            if (kepala == 0 || awal + terpakai > akhir) {
                throw new IOException("Deskripsi Huffman Zstandard terpotong");
            }
            bobot = bacaBobotFse(data, awal + 1, awal + terpakai);
        }
        return new HasilBaca(dariBobot(bobot), terpakai);
    }

    /**
     * Bobot terkompresi FSE: deskripsi tabel FSE (log akurasi maks 6)
     * lalu bitstream mundur dengan dua state, state pertama untuk bobot
     * indeks genap, kedua untuk ganjil. Jumlah bobot diketahui dari
     * habisnya bitstream: bila pindah state butuh bit lebih banyak dari
     * yang tersisa, simbol state sekarang adalah yang terakhir dari
     * paritasnya dan simbol state sebelah menjadi bobot penutup.
     */
    private static int[] bacaBobotFse(byte[] data, int awal, int akhir)
            throws IOException {
        ZstdFse.HasilBaca hasil = ZstdFse.bacaDeskripsi(
                data, awal, akhir, 6, 11);
        ZstdFse tabel = hasil.tabel;
        int mulaiAliran = awal + hasil.byteTerpakai;
        if (mulaiAliran >= akhir) {
            throw new IOException("Aliran bobot Huffman Zstandard kosong");
        }
        ZstdBitTerbalik bit = new ZstdBitTerbalik(
                data, mulaiAliran, akhir - mulaiAliran);
        int state1 = tabel.stateAwal(bit);
        int state2 = tabel.stateAwal(bit);
        int[] bobot = new int[255];
        int n = 0;
        while (true) {
            if (n >= 255) {
                throw new IOException("Bobot Huffman Zstandard terlalu banyak");
            }
            bobot[n++] = tabel.simbol[state1];
            if (bit.sisaBit() < tabel.jumlahBit[state1]) {
                if (n >= 255) {
                    throw new IOException(
                            "Bobot Huffman Zstandard terlalu banyak");
                }
                bobot[n++] = tabel.simbol[state2];
                break;
            }
            state1 = tabel.stateBerikut(state1, bit);
            if (n >= 255) {
                throw new IOException("Bobot Huffman Zstandard terlalu banyak");
            }
            bobot[n++] = tabel.simbol[state2];
            if (bit.sisaBit() < tabel.jumlahBit[state2]) {
                if (n >= 255) {
                    throw new IOException(
                            "Bobot Huffman Zstandard terlalu banyak");
                }
                bobot[n++] = tabel.simbol[state1];
                break;
            }
            state2 = tabel.stateBerikut(state2, bit);
        }
        int[] pas = new int[n];
        System.arraycopy(bobot, 0, pas, 0, n);
        return pas;
    }

    /**
     * Ubah bobot (tanpa simbol terakhir) menjadi tabel dekode. Bobot
     * terakhir disimpulkan dengan melengkapi jumlah 2^(bobot-1) ke
     * pangkat dua berikutnya; pangkat itu menentukan kedalaman pohon.
     * Kode awalan dibagikan mulai bobot terkecil, simbol se-bobot urut
     * menaik.
     */
    private static ZstdHuffman dariBobot(int[] bobotTanpaTerakhir)
            throws IOException {
        int n = bobotTanpaTerakhir.length;
        if (n < 1 || n > 255) {
            throw new IOException("Jumlah bobot Huffman Zstandard rusak");
        }
        int jumlah = 0;
        for (int w : bobotTanpaTerakhir) {
            if (w < 0 || w > 11) {
                throw new IOException("Bobot Huffman Zstandard rusak: " + w);
            }
            if (w > 0) {
                jumlah += 1 << (w - 1);
            }
        }
        if (jumlah == 0) {
            throw new IOException("Pohon Huffman Zstandard kosong");
        }
        // Pangkat dua pertama yang lebih besar dari jumlah.
        int target = Integer.highestOneBit(jumlah) << 1;
        int selisih = target - jumlah;
        if ((selisih & (selisih - 1)) != 0) {
            throw new IOException("Bobot Huffman Zstandard tidak melengkapi "
                    + "pohon");
        }
        int bobotTerakhir = Integer.numberOfTrailingZeros(selisih) + 1;
        int bitMaks = Integer.numberOfTrailingZeros(target);
        if (bitMaks < 1 || bitMaks > 11 || bobotTerakhir > bitMaks) {
            throw new IOException("Kedalaman Huffman Zstandard rusak");
        }
        int[] bobot = new int[n + 1];
        System.arraycopy(bobotTanpaTerakhir, 0, bobot, 0, n);
        bobot[n] = bobotTerakhir;
        for (int w : bobot) {
            if (w > bitMaks) {
                throw new IOException("Bobot Huffman Zstandard rusak: " + w);
            }
        }
        int ukuranTabel = 1 << bitMaks;
        int[] simbolDi = new int[ukuranTabel];
        int[] panjangDi = new int[ukuranTabel];
        java.util.Arrays.fill(simbolDi, -1);
        int kode = 0;
        int bitSebelum = -1;
        for (int w = 1; w <= bitMaks; w++) {
            int panjangKode = bitMaks + 1 - w;
            for (int s = 0; s < bobot.length; s++) {
                if (bobot[s] != w) {
                    continue;
                }
                if (bitSebelum >= 0) {
                    kode = (kode + 1) >> (bitSebelum - panjangKode);
                }
                bitSebelum = panjangKode;
                int dasar = kode << (bitMaks - panjangKode);
                int lebar = 1 << (bitMaks - panjangKode);
                for (int i = dasar; i < dasar + lebar; i++) {
                    simbolDi[i] = s;
                    panjangDi[i] = panjangKode;
                }
            }
        }
        for (int s : simbolDi) {
            if (s < 0) {
                throw new IOException("Pohon Huffman Zstandard tidak penuh");
            }
        }
        return new ZstdHuffman(bitMaks, simbolDi, panjangDi);
    }

    /**
     * Dekode literal Huffman dari data[awal..awal+panjangAliran) ke
     * keluaran[0..ukuranRegenerasi). empatAliran berarti ada tabel
     * lompat 6 byte di awal dan empat aliran mandiri.
     */
    void dekodeLiteral(byte[] data, int awal, int panjangAliran,
                       boolean empatAliran, byte[] keluaran,
                       int ukuranRegenerasi) throws IOException {
        if (!empatAliran) {
            dekodeAliran(data, awal, panjangAliran, keluaran, 0,
                    ukuranRegenerasi);
            return;
        }
        if (panjangAliran < 6) {
            throw new IOException("Tabel lompat Huffman Zstandard terpotong");
        }
        int[] ukuranAliran = new int[4];
        int totalTiga = 0;
        for (int i = 0; i < 3; i++) {
            ukuranAliran[i] = (data[awal + 2 * i] & 0xFF)
                    | ((data[awal + 2 * i + 1] & 0xFF) << 8);
            totalTiga += ukuranAliran[i];
        }
        ukuranAliran[3] = panjangAliran - 6 - totalTiga;
        if (ukuranAliran[3] < 0) {
            throw new IOException("Tabel lompat Huffman Zstandard rusak");
        }
        int perAliran = (ukuranRegenerasi + 3) / 4;
        int posisiData = awal + 6;
        int posisiKeluar = 0;
        for (int i = 0; i < 4; i++) {
            int jumlah = (i < 3) ? perAliran
                    : ukuranRegenerasi - 3 * perAliran;
            if (jumlah < 0) {
                throw new IOException("Ukuran literal Zstandard rusak");
            }
            dekodeAliran(data, posisiData, ukuranAliran[i], keluaran,
                    posisiKeluar, jumlah);
            posisiData += ukuranAliran[i];
            posisiKeluar += jumlah;
        }
    }

    private void dekodeAliran(byte[] data, int awal, int panjang,
                              byte[] keluaran, int keluarAwal, int jumlah)
            throws IOException {
        if (jumlah == 0) {
            if (panjang != 0) {
                throw new IOException("Aliran Huffman Zstandard berlebih");
            }
            return;
        }
        if (panjang <= 0) {
            throw new IOException("Aliran Huffman Zstandard kosong");
        }
        ZstdBitTerbalik bit = new ZstdBitTerbalik(data, awal, panjang);
        for (int i = 0; i < jumlah; i++) {
            int intip = bit.intip(bitMaks);
            int simbol = simbolDi[intip];
            if (simbol < 0) {
                throw new IOException("Kode Huffman Zstandard rusak");
            }
            bit.buang(panjangDi[intip]);
            keluaran[keluarAwal + i] = (byte) simbol;
        }
        if (bit.sisaBit() != 0) {
            throw new IOException("Aliran Huffman Zstandard tidak habis "
                    + "tepat");
        }
    }
}
