package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Pembaca kata residu WavPack 1-3 tulisan sendiri. Empat
 * pengkode entropi lama dibedakan menurut versi/mode kepala:
 * kata1 (tiga level rata-rata adaptif, deretan nol khusus
 * mode extreme), kata1 lama (k adaptif per 128 sampel),
 * kata2 (selisih dbits bertanda bergantian, versi 1-2), dan
 * kata3/kata4 (dbits adaptif; kata4 untuk hibrida 3.x dengan
 * anggaran bit dari level cepat/lambat dan koreksi .wvc
 * mentah). Bit dibaca dari ujung kecil (LSB) tiap byte.
 * Terbukti PCM persis pada fixture resmi test suite WavPack
 * legacy 1.0, 2.0, 3.0 (normal/fast/lossy) dan 3.97
 * (lossless/hibrida+.wvc).
 */
final class MesinWavpackLegacyKata {
    static final int EOF = Integer.MIN_VALUE;

    // Bendera kepala versi 3 yang dipakai di sini.
    static final int MONO = 1, FAST = 2, HIGH = 0x10, BYTES3 = 0x20,
            OVER20 = 0x40, WVC = 0x80, SHAPE = 0x100,
            NEW_HIGH = 0x400, CANCEL_EXTREME = 0x800,
            CROSS = 0x1000, NEW_DECORR = 0x2000,
            JOINT = 0x4000, EXTREME = 0x8000;

    private final byte[] b;
    private long posisiBit;
    private final byte[] koreksi;
    private long koreksiBit;
    final int flags;
    final int bits; // 0 lossless; >0 lossy/hibrida (anggaran)
    int koreksiTerakhir;

    // Keadaan kata1 / kata1 lama.
    private final long[][] levelRata = new long[3][2];
    private long sisaNol;
    private final int[] indeks = new int[2];
    private final int[] kNilai = new int[2];
    private final int[] kRata = new int[2];
    // Keadaan kata2 / kata3.
    private final int[] dbitsLalu = new int[2];
    private final int[] tandaLalu = new int[2];
    private final int[] dbitsRata = new int[2];
    // Keadaan kata4.
    private final long[] levelCepat = new long[2];
    private final long[] levelLambat = new long[2];
    private final int[] bitAcc = new int[2];
    private final int bitrate;

    MesinWavpackLegacyKata(byte[] b, int mulai, int flags, int bits,
                           byte[] koreksi) {
        this.b = b;
        this.posisiBit = mulai * 8L;
        this.flags = flags;
        this.bits = bits;
        this.koreksi = koreksi;
        bitrate = (flags & MONO) != 0 ? bits - 768 : bits / 2 - 768;
    }

    private int bit() {
        long bytePos = posisiBit / 8;
        // Lewat akhir berkas bitnya 1 terus, sehingga hitungan
        // unary menabrak batasnya dan menjadi EOF yang jelas.
        int v = bytePos >= b.length ? 1
                : (b[(int) bytePos] >> (int) (posisiBit % 8)) & 1;
        posisiBit++;
        return v;
    }

    int bit(int jumlah) {
        int v = 0;
        for (int i = 0; i < jumlah; i++) v |= bit() << i;
        return v;
    }

    private int bitKoreksi() {
        long bytePos = koreksiBit / 8;
        int v = koreksi == null || bytePos >= koreksi.length ? 1
                : (koreksi[(int) bytePos]
                        >> (int) (koreksiBit % 8)) & 1;
        koreksiBit++;
        return v;
    }

    private int bitKoreksi(int jumlah) {
        int v = 0;
        for (int i = 0; i < jumlah; i++) v |= bitKoreksi() << i;
        return v;
    }

    private int hitungSatu(int maks) {
        int n = 0;
        while (n < maks && bit() == 1) n++;
        return n;
    }

    private static int jumlahBit(long v) {
        return 64 - Long.numberOfLeadingZeros(v);
    }

    /** Kata1: residu lossless mode high 3.x (baru). */
    int kata1(int chan) throws IOException {
        if ((flags & EXTREME) != 0 && (flags & OVER20) == 0) {
            if (sisaNol > 0) {
                if (--sisaNol > 0) return 0;
            } else if (levelRata[0][0] < 0x20
                    && levelRata[0][1] < 0x20) {
                int c = hitungSatu(33);
                if (c > 30) throw eof();
                if (c < 2) {
                    sisaNol = c;
                } else {
                    long mask = 1;
                    sisaNol = 0;
                    for (int i = c - 1; i > 0; i--) {
                        if (bit() == 1) sisaNol |= mask;
                        mask <<= 1;
                    }
                    sisaNol |= mask;
                }
                if (sisaNol > 0) return 0;
            }
        }
        int satu = hitungSatu(25);
        if (satu == 25) throw eof();
        int k = jumlahBit((levelRata[0][chan]
                + (levelRata[0][chan] >> 3) + 0x40) >> 7);
        long nilai;
        if (satu == 0) {
            nilai = bit(k);
        } else {
            long tmp1 = 1L << k;
            k = jumlahBit((levelRata[1][chan]
                    + (levelRata[1][chan] >> 4) + 0x20) >> 6);
            if (satu == 1) {
                nilai = bit(k);
            } else {
                long tmp2 = 1L << k;
                if (satu == 24) {
                    nilai = bit(24);
                } else {
                    k = jumlahBit((levelRata[2][chan] + 0x10) >> 5);
                    nilai = bit(k) + (1L << k) * (satu - 2);
                }
                levelRata[2][chan] -= (levelRata[2][chan] + 8) >> 4;
                levelRata[2][chan] += nilai;
                nilai += tmp2;
            }
            levelRata[1][chan] -= (levelRata[1][chan] + 0x10) >> 5;
            levelRata[1][chan] += nilai;
            nilai += tmp1;
        }
        levelRata[0][chan] -= (levelRata[0][chan] + 0x20) >> 6;
        levelRata[0][chan] += nilai;
        int v = (int) nilai;
        return nilai != 0 && bit() == 1 ? -v : v;
    }

    /** Kata1 lama: mode high sebelum NEW_HIGH. */
    int kata1Lama(int chan) throws IOException {
        if (indeks[chan] == 0) {
            int tebak = (kRata[chan] + 128) >> 8;
            int satu = hitungSatu(72);
            if (satu == 72) throw eof();
            kNilai[chan] = satu % 3 == 1
                    ? tebak - satu / 3 - 1
                    : tebak + satu - (satu + 1) / 3;
            kRata[chan] -= (kRata[chan] + 0x10) >> 5;
            kRata[chan] += kNilai[chan] * 8;
        }
        if (++indeks[chan] == 128) indeks[chan] = 0;
        int k = kNilai[chan];
        if (k < 0 || k > 31) throw eof();
        long nilai = bit(k);
        int bc = hitungSatu(32);
        if (bc == 32) throw eof();
        nilai += (1L << k) * bc;
        int v = (int) nilai;
        return nilai != 0 && bit() == 1 ? -v : v;
    }

    /** Kata2: residu versi 1-2. */
    int kata2(int chan) throws IOException {
        int c = 0;
        while (bit() == 1) {
            c += 2;
            if (c == 50) throw eof();
        }
        if (bit() == 1) c++;
        int delta;
        if (c == 0) {
            delta = 0;
        } else if ((c & 1) != 0) {
            delta = (c + 1) / 2;
            if (tandaLalu[chan] > 0) delta = -delta;
            tandaLalu[chan] = delta;
        } else {
            delta = c / 2;
            if (tandaLalu[chan] <= 0) delta = -delta;
        }
        dbitsLalu[chan] += delta;
        int dbits = dbitsLalu[chan];
        if (dbits < 0 || dbits > 20) throw eof();
        if (dbits == 0) return 0;
        int nilai = 1 << (dbits - 1), mask = 1;
        for (int d = dbits - 1; d > 0; d--) {
            // Mode lossy lama: bit di bawah anggaran tidak
            // disimpan (nol), bit selebihnya dibaca.
            if (bits == 0 || d < bits) {
                if (bit() == 1) nilai |= mask;
            }
            mask <<= 1;
        }
        return bit() == 1 ? -nilai : nilai;
    }

    /** Kata3: residu 3.x normal/fast dan lossy lama. */
    int kata3(int chan) throws IOException {
        int c = hitungSatu(72);
        if (c == 72) throw eof();
        if (c > 0 || bit() == 1) c++;
        int delta = (c + 1) % 3 == 0 ? (c + 1) / 3 : -(c - c / 3);
        int dbits = (dbitsRata[chan] >> 8) + 1 + delta;
        dbitsRata[chan] -= (dbitsRata[chan] + 0x10) >> 5;
        dbitsRata[chan] += dbits * 8;
        if (dbits < 0 || dbits > 24) throw eof();
        if (dbits == 0) return 0;
        if (bits > 0 && dbits > bits) {
            int v = bit(bits);
            if ((v & (1 << (bits - 1))) != 0)
                return (-(v & ((1 << bits) - 1)))
                        << (dbits - bits);
            return ((v & ((1 << (bits - 1)) - 1))
                    | (1 << (bits - 1))) << (dbits - bits);
        }
        int v = bit(dbits);
        if ((v & (1 << (dbits - 1))) != 0)
            return -(v & ((1 << dbits) - 1));
        return (v & ((1 << (dbits - 1)) - 1)) | (1 << (dbits - 1));
    }

    /** Log2 pendekatan 8 bit pecahan, aturan formatnya. */
    private static int log2(long nilai) {
        long av = (nilai + (nilai >> 9)) & 0xFFFFFFFFL;
        if (av < 256) {
            int d = jumlahBit(av);
            return d == 0 ? 0 : (d << 8) + (int) ((av << (9 - d)) & 0xFF);
        }
        int d;
        if (av < 65536) d = jumlahBit(av >> 8) + 8;
        else if (av < 1 << 24) d = jumlahBit(av >> 16) + 16;
        else d = jumlahBit(av >> 24) + 24;
        return (d << 8) + (int) ((av >> (d - 9)) & 0xFF);
    }

    /**
     * Kata4: residu hibrida NEW_HIGH. Koreksi persis dari
     * aliran .wvc mentah ditaruh di koreksiTerakhir.
     */
    int kata4(int chan) throws IOException {
        koreksiTerakhir = 0;
        long satu = hitungSatu(25);
        if (satu == 25) throw eof();
        if (satu == 24) {
            int c = hitungSatu(33);
            if (c == 33) throw eof();
            if (c < 2) {
                satu = c;
            } else {
                long mask = 1;
                satu = 0;
                for (int i = c - 1; i > 0; i--) {
                    if (bit() == 1) satu |= mask;
                    mask <<= 1;
                }
                satu |= mask;
            }
            satu += 24;
        }
        if (chan == 0) anggaranBit();
        long dasar = (levelCepat[chan] + 48) / 96;
        int bitcount = bitAcc[chan] >> 8;
        bitAcc[chan] &= 0xFF;
        long rendah, tengah, tinggi;
        if (dasar == 0) {
            tengah = satu == 0 ? 0 : bit() == 1 ? -satu : satu;
            rendah = tinggi = tengah;
        } else {
            tengah = (satu * 2 + 1) * dasar;
            if (bit() == 1) tengah = -tengah;
            rendah = tengah - dasar;
            tinggi = tengah + dasar - 1;
            while (bitcount-- > 0) {
                if (bit() == 1) {
                    rendah = tengah;
                    tengah = (tinggi + rendah + 1) >> 1;
                } else {
                    tinggi = tengah - 1;
                    tengah = (tinggi + rendah + 1) >> 1;
                }
                if (tinggi == rendah) break;
            }
        }
        long besar = Math.abs(tengah);
        levelCepat[chan] -= (levelCepat[chan] + 0x10) >> 5;
        levelCepat[chan] += besar;
        levelLambat[chan] -= (levelLambat[chan] + 0x80) >> 8;
        levelLambat[chan] += besar;
        if (koreksi != null && tinggi != rendah) {
            long maks = tinggi - rendah;
            int bc = jumlahBit(maks);
            long ekstra = (1L << bc) - maks - 1;
            long av = bitKoreksi(bc - 1);
            if (av >= ekstra) {
                av = av * 2 - ekstra + bitKoreksi();
            }
            long persis = tengah < 0 ? tinggi - av : av + rendah;
            koreksiTerakhir = (int) (persis - tengah);
        }
        return (int) tengah;
    }

    private void anggaranBit() {
        if ((flags & MONO) != 0) {
            bitAcc[0] += bitrate + log2(levelCepat[0])
                    - log2(levelLambat[0]) + (3 << 8);
            if (bitAcc[0] < 0) bitAcc[0] = 0;
            return;
        }
        int lambat0 = log2(levelLambat[0]);
        int lambat1 = log2(levelLambat[1]);
        int seimbang = (flags & JOINT) != 0
                ? (lambat1 - lambat0 + 257) >> 1
                : (lambat1 - lambat0 + 1) >> 1;
        bitAcc[0] += bitrate - seimbang + log2(levelCepat[0])
                - lambat0 + (3 << 8);
        bitAcc[1] += bitrate + seimbang + log2(levelCepat[1])
                - lambat1 + (3 << 8);
        if (bitAcc[0] + bitAcc[1] < 0) {
            bitAcc[0] = bitAcc[1] = 0;
        } else if (bitAcc[0] < 0) {
            bitAcc[1] += bitAcc[0];
            bitAcc[0] = 0;
        } else if (bitAcc[1] < 0) {
            bitAcc[0] += bitAcc[1];
            bitAcc[1] = 0;
        }
    }

    private static IOException eof() {
        return new IOException("Aliran WavPack legacy terpotong "
                + "atau rusak, tidak dibunyikan sebagai derau PCM");
    }
}
