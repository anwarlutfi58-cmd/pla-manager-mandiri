package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Transformasi balik saringan standar RAR3.
 * Program dikenali dari panjang + CRC32 bytecode; bytecode sembarang
 * tidak dieksekusi dan ditolak dengan IOException.
 */
final class SaringanRar4 {
    static final int TIDAK_DIKENAL = 0;
    static final int E8 = 1;
    static final int E8E9 = 2;
    static final int ITANIUM = 3;
    static final int DELTA = 4;
    static final int RGB = 5;
    static final int AUDIO = 6;

    private SaringanRar4() {
    }

    static int kenali(int panjangBytecode, long crc32) {
        if (panjangBytecode == 53 && crc32 == 0xad576887L) return E8;
        if (panjangBytecode == 57 && crc32 == 0x3cd7e57eL) return E8E9;
        if (panjangBytecode == 120 && crc32 == 0x3769893fL) return ITANIUM;
        if (panjangBytecode == 29 && crc32 == 0x0e06077dL) return DELTA;
        if (panjangBytecode == 149 && crc32 == 0x1c2c5dc8L) return RGB;
        if (panjangBytecode == 216 && crc32 == 0xbc85e701L) return AUDIO;
        return TIDAK_DIKENAL;
    }

    static void terapkan(int program, byte[] data, int awal, int panjang,
                         long posisiBerkas, int[] register) throws IOException {
        switch (program) {
            case DELTA:
                delta(data, awal, panjang, register.length > 0 ? register[0] : 1);
                break;
            case E8:
                e8(data, awal, panjang, posisiBerkas, false);
                break;
            case E8E9:
                e8(data, awal, panjang, posisiBerkas, true);
                break;
            case RGB:
                rgb(data, awal, panjang, register);
                break;
            case AUDIO:
                audio(data, awal, panjang, register.length > 0 ? register[0] : 1);
                break;
            case ITANIUM:
                itanium(data, awal, panjang, posisiBerkas);
                break;
            default:
                throw new IOException("Program saringan RAR tidak dikenal");
        }
    }

    private static void delta(byte[] data, int awal, int panjang, int kanal)
            throws IOException {
        if (kanal < 1 || kanal > 31) throw new IOException("Jumlah kanal saringan delta RAR rusak");
        byte[] asal = new byte[panjang];
        System.arraycopy(data, awal, asal, 0, panjang);
        int indeks = 0;
        for (int c = 0; c < kanal; c++) {
            int sebelum = 0;
            for (int p = c; p < panjang; p += kanal) {
                int nilai = (sebelum - (asal[indeks++] & 0xff)) & 0xff;
                data[awal + p] = (byte) nilai;
                sebelum = nilai;
            }
        }
    }

    private static void e8(byte[] data, int awal, int panjang, long posisiBerkas,
                           boolean jugaE9) {
        int i = 0;
        while (i <= panjang - 5) {
            int b = data[awal + i] & 0xff;
            if (b == 0xe8 || (jugaE9 && b == 0xe9)) {
                long alamat = (data[awal + i + 1] & 0xffL)
                        | ((data[awal + i + 2] & 0xffL) << 8)
                        | ((data[awal + i + 3] & 0xffL) << 16)
                        | ((data[awal + i + 4] & 0xffL) << 24);
                long posisi = posisiBerkas + i;
                long hasil = alamat;
                if (alamat < 0x1000000L) {
                    hasil = (alamat - (posisi + 1)) & 0xffffffffL;
                } else if (alamat >= 0xff000000L
                        && (alamat & 0xffffffL) + posisi + 1 >= 0x1000000L) {
                    hasil = alamat & 0xffffffL;
                }
                data[awal + i + 1] = (byte) hasil;
                data[awal + i + 2] = (byte) (hasil >>> 8);
                data[awal + i + 3] = (byte) (hasil >>> 16);
                data[awal + i + 4] = (byte) (hasil >>> 24);
                i += 5;
            } else {
                i++;
            }
        }
    }

    /**
     * RGB: residual tersimpan planar per residu posisi byte (p%3).
     * Nilai antara u adalah hijau apa adanya dan merah/biru selisih
     * terhadap hijau piksel yang sama, tetapi hanya untuk piksel utuh
     * di dalam wilayah; byte piksel parsial di awal/akhir wilayah apa
     * adanya. Register[0] adalah panjang baris penyangga melingkar R,
     * register[1] posisi byte merah pertama. Baris pertama (p<R)
     * prediksi adalah byte kiri (tiga byte sebelumnya); sesudah itu
     * Paeth(kiri, penyangga[(indeks+3)%R], penyangga[indeks]).
     * Terbukti byte-per-byte pada rgb-c dan variasi rgb64/100/256.
     */
    private static void rgb(byte[] data, int awal, int panjang, int[] register)
            throws IOException {
        if (register.length < 2) throw new IOException("Register saringan RGB RAR rusak");
        int r = register[0];
        int posisiMerah = register[1];
        if (r < 1) throw new IOException("Lebar saringan RGB RAR rusak");
        byte[] asal = new byte[panjang];
        System.arraycopy(data, awal, asal, 0, panjang);
        int[] residual = new int[panjang];
        int geser = 0;
        for (int c = 0; c < 3; c++) {
            for (int p = c; p < panjang; p += 3) {
                residual[p] = asal[geser++] & 0xff;
            }
        }
        int[] ubah = new int[panjang];
        int[] penyangga = new int[r];
        int indeks = 0;
        for (int p = 0; p < panjang; p++) {
            int kiri = p >= 3 ? ubah[p - 3]
                    : penyangga[(indeks - 3 + r) % r];
            int prediksi = p < r ? kiri
                    : paeth(kiri, penyangga[(indeks + 3) % r], penyangga[indeks]);
            ubah[p] = (prediksi - residual[p]) & 0xff;
            penyangga[indeks] = ubah[p];
            indeks++;
            if (indeks >= r) indeks = 0;
        }
        for (int p = 0; p < panjang; p++) {
            int awalPiksel = p - Math.floorMod(p - posisiMerah, 3);
            int posisiHijau = awalPiksel + 1;
            if (p == posisiHijau || awalPiksel < 0 || awalPiksel + 2 >= panjang) {
                data[awal + p] = (byte) ubah[p];
            } else {
                data[awal + p] = (byte) ((ubah[p] + ubah[posisiHijau]) & 0xff);
            }
        }
    }

    private static int paeth(int kiri, int atas, int atasKiri) {
        int p = kiri + atas - atasKiri;
        int pa = Math.abs(p - kiri);
        int pb = Math.abs(p - atas);
        int pc = Math.abs(p - atasKiri);
        if (pa <= pb && pa <= pc) return kiri;
        if (pb <= pc) return atas;
        return atasKiri;
    }

    /**
     * Audio: residual planar per kanal, prediktor adaptif
     * PCh = ((8*Last + K1*D1 + K2*D2 + K3*D3) >> 3) & 255 dengan
     * D1, D2, D3 delta byte bertanda sebelumnya. Sesudah 33 simbol
     * pertama lalu tiap 32 simbol, satu dari tujuh arah perubahan K
     * dipilih: (0,0,0), (1,0,0), (-1,0,0), (1,-1,0), (-1,1,0),
     * (0,1,-1), (0,-1,1). Arah m dinilai Dif[m] = jumlah
     * |8*e - arah[m]| selama blok, e = negatif residual bertanda (residual 128 memberi e=128), dan
     * arah dengan Dif terkecil diterapkan hanya bila jumlah
     * K1+K2+K3 sesudahnya di antara -17 dan 16; Dif lalu
     * dinolkan. Terbukti byte-per-byte pada audio1/2/4,
     * audio-m5, audio-a, arsip terkendali, dan teks 64K kanal 2
     * paksa -mc2a+ (tanpa batas jumlah K itu divergensi mulai
     * sampel 5761 kanal 1).
     */
    private static void audio(byte[] data, int awal, int panjang, int kanal)
            throws IOException {
        if (kanal < 1 || kanal > 31) throw new IOException("Jumlah kanal saringan audio RAR rusak");
        byte[] asal = new byte[panjang];
        System.arraycopy(data, awal, asal, 0, panjang);
        int[][] arah = {{0,0,0},{1,0,0},{-1,0,0},{1,-1,0},{-1,1,0},{0,1,-1},{0,-1,1}};
        int indeks = 0;
        for (int c = 0; c < kanal; c++) {
            int[] k = new int[3];
            int d1 = 0, d2 = 0, d3 = 0, charTerakhir = 0;
            int[] dif = new int[7];
            int hitungByte = -1;
            for (int p = c; p < panjang; p += kanal) {
                int prediksi = ((8 * charTerakhir + k[0] * d1 + k[1] * d2 + k[2] * d3) >> 3) & 0xff;
                int residual = asal[indeks++] & 0xff;
                int ch = (prediksi - residual) & 0xff;
                data[awal + p] = (byte) ch;
                // e adalah negatif residual bertanda; residual 128 memberi e=128.
                int e = -(byte) residual;
                int[] nilaiArah = {0, d1, -d1, d1 - d2, -(d1 - d2), d2 - d3, -(d2 - d3)};
                for (int m = 0; m < 7; m++) {
                    dif[m] += Math.abs(8 * e - nilaiArah[m]);
                }
                hitungByte++;
                if (hitungByte >= 32) {
                    hitungByte = 0;
                    int terbaik = 0;
                    for (int m = 1; m < 7; m++) {
                        if (dif[m] < dif[terbaik]) terbaik = m;
                    }
                    int jumlahBaru = k[0] + k[1] + k[2]
                            + arah[terbaik][0] + arah[terbaik][1]
                            + arah[terbaik][2];
                    if (jumlahBaru >= -17 && jumlahBaru <= 16) {
                        for (int j = 0; j < 3; j++)
                            k[j] += arah[terbaik][j];
                    }
                    dif = new int[7];
                }
                int d = (byte) (ch - charTerakhir);
                d3 = d2;
                d2 = d1;
                d1 = d;
                charTerakhir = ch;
            }
        }
    }

    // Mask slot cabang IA-64 per template 0-31 (bit slot = 1<<slot).
    private static final int[] MASK_SLOT_IA64 = {
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            4, 4, 6, 6, 0, 0, 7, 7, 4, 4, 0, 0, 4, 4, 0, 0};

    /**
     * Itanium (IA-64): data per bundel 16 byte, 5 bit template di
     * awal bundel menentukan slot cabang (slot 41 bit mulai bit 5,
     * 46, 87). Pada slot cabang beropcode mayor 5 (bit lain apa
     * pun; terbukti varian qp/bit6-12/bit33-36/tanda semua
     * dikonversi penyandi), penyandi menambahkan posisi bundel
     * di dalam berkas (digeser 4) ke bidang imm20 (bit 13-32
     * instruksi) saja;
     * bit tanda di bit 36 tidak disentuh. Di sini posisi bundel
     * itu dikurangkan kembali dari imm20 (modulo 2^20). Bundel
     * penuh terakhir wilayah tidak diubah penyandi, jadi di sini
     * juga dilewati; ekor kurang dari 16 byte apa adanya.
     * Terbukti byte-per-byte pada fixture rar 5.91 -ma4 -mci+
     * (lihat UjiSisaArsip FIXTURE_RAR4_ITANIUM).
     */
    private static void itanium(byte[] data, int awal, int panjang,
                                long posisiBerkas) {
        for (int geser = 0; geser + 16 < panjang; geser += 16) {
            int mask = MASK_SLOT_IA64[data[awal + geser] & 0x1f];
            if (mask == 0) continue;
            long posisiBundel = posisiBerkas + geser;
            for (int slot = 0; slot < 3; slot++) {
                if ((mask & (1 << slot)) == 0) continue;
                int mulai = 5 + 41 * slot;
                long instruksi = bacaBit(data, awal + geser, mulai, 41);
                if ((instruksi >>> 37) != 5) continue;
                int imm20 = (int) ((instruksi >>> 13) & 0xfffff);
                int relatif = (int) (imm20 - (posisiBundel >> 4))
                        & 0xfffff;
                tulisBit(data, awal + geser, mulai + 13, 20, relatif);
            }
        }
    }

    private static long bacaBit(byte[] data, int awalBundel, int mulai,
                                int jumlah) {
        long nilai = 0;
        for (int i = jumlah - 1; i >= 0; i--) {
            int bit = mulai + i;
            nilai = (nilai << 1)
                    | ((data[awalBundel + (bit >> 3)] >> (bit & 7)) & 1);
        }
        return nilai;
    }

    private static void tulisBit(byte[] data, int awalBundel, int mulai,
                                 int jumlah, long nilai) {
        for (int i = 0; i < jumlah; i++) {
            int bit = mulai + i;
            if (((nilai >> i) & 1) != 0)
                data[awalBundel + (bit >> 3)] |= (byte) (1 << (bit & 7));
            else
                data[awalBundel + (bit >> 3)] &= (byte) ~(1 << (bit & 7));
        }
    }
}
