package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dekoder RALF (RealAudio Lossless) tulisan sendiri:
 * paket berisi tabel ukuran blok lalu blok-blok LPC
 * per kanal. Tiga perangkat tabel Huffman kanonik
 * (parameter saringan, bias, mode pengkodean, koefisien
 * saringan, kode pendek/panjang) dipilih menurut mode
 * beda kanal (tunggal, beda, jumlah, selisih setengah).
 * Residu pasangan sampel diperluas kode Golomb, lalu
 * saringan LPC orde sampai 64 diterapkan persis bulat,
 * sehingga hasilnya lossless 16-bit. Paket 8192 byte
 * disambung dengan paket berikutnya seperti formatnya.
 */
final class MesinRalf {
    private MesinRalf() {}

    private static final int[] ELEMEN = {643, 255, 140, 43,
            169, 441};
    private static byte[] param;
    private static final byte[][] panjang = new byte[3][];
    // Peta Huffman per perangkat: kunci tabel -> peta kode.
    private static final Map<Integer, Map<Integer, Integer>>[]
            peta = new Map[3];

    private static final class Bit {
        final byte[] b;
        int pos;
        final int batasBit;

        Bit(byte[] b, int mulai, int bit) {
            this.b = b;
            this.pos = mulai * 8;
            this.batasBit = mulai * 8 + bit;
        }

        int ambil(int n) {
            int v = 0;
            for (int i = 0; i < n; i++) {
                v <<= 1;
                if (pos < batasBit && pos / 8 < b.length)
                    v |= (b[pos / 8] >> (7 - pos % 8)) & 1;
                pos++;
            }
            return v;
        }

        int sisa() { return batasBit - pos; }

        int unary() {
            int i = 0;
            while (i < 6 && ambil(1) != 0) i++;
            return i;
        }

        int golomb() {
            int n = 0;
            while (ambil(1) == 0) {
                if (++n > 30) break;
            }
            return (1 << n) - 1 + (n > 0 ? ambil(n) : 0);
        }
    }

    private static synchronized void siapkanTabel() {
        if (param != null) return;
        param = Base64.getDecoder().decode(MesinRalfTabel.PARAM);
        panjang[0] = Base64.getDecoder()
                .decode(MesinRalfTabel2.PANJANG0);
        panjang[1] = Base64.getDecoder()
                .decode(MesinRalfTabel3.PANJANG1);
        panjang[2] = Base64.getDecoder()
                .decode(MesinRalfTabel4.PANJANG2);
        for (int i = 0; i < 3; i++) peta[i] = new HashMap<>();
    }

    /** Tabel: 0 parameter, 1 bias, 2 mode, 3 koefisien
     *  (indeks j*11+k), 4 pendek, 5 panjang. */
    private static Map<Integer, Integer> tabel(int perangkat,
            int jenis, int indeks) {
        int kunci = jenis * 1000 + indeks;
        Map<Integer, Integer> hasil = peta[perangkat].get(kunci);
        if (hasil != null) return hasil;
        byte[] sumber;
        int mulai;
        switch (jenis) {
            case 0: sumber = param; mulai = perangkat * 324; break;
            case 1: sumber = param;
                mulai = 972 + perangkat * 128; break;
            case 2: sumber = param;
                mulai = 1356 + perangkat * 72; break;
            case 3: sumber = param;
                mulai = 1572 + (perangkat * 110 + indeks) * 24;
                break;
            case 4: sumber = param;
                mulai = 9492 + (perangkat * 15 + indeks) * 88;
                break;
            default: sumber = panjang[perangkat];
                mulai = indeks * 224; break;
        }
        int elemen = ELEMEN[jenis];
        int[] hitung = new int[18];
        int[] panjangKode = new int[elemen];
        for (int i = 0; i < elemen; i++) {
            int bait = sumber[mulai + i / 2] & 0xFF;
            int nibble = i % 2 == 0 ? bait >> 4 : bait & 0xF;
            panjangKode[i] = nibble + 1;
            hitung[panjangKode[i]]++;
        }
        int[] awalan = new int[18];
        for (int i = 1; i <= 16; i++)
            awalan[i + 1] = (awalan[i] + hitung[i]) << 1;
        hasil = new HashMap<>();
        for (int i = 0; i < elemen; i++) {
            int len = panjangKode[i];
            hasil.put((len << 17) | awalan[len]++, i);
        }
        peta[perangkat].put(kunci, hasil);
        return hasil;
    }

    private static int huffman(Bit bit, int perangkat,
            int jenis, int indeks) {
        Map<Integer, Integer> p = tabel(perangkat, jenis, indeks);
        int kode = 0;
        for (int len = 1; len <= 16; len++) {
            kode = (kode << 1) | bit.ambil(1);
            Integer simbol = p.get((len << 17) | kode);
            if (simbol != null) return simbol;
        }
        return 0;
    }

    private static int perluas(Bit bit, int nilai, int rentang,
            int bitTambah) {
        if (nilai == 0) nilai = -rentang - bit.golomb();
        else if (nilai == rentang * 2)
            nilai = rentang + bit.golomb();
        else nilai -= rentang;
        if (bitTambah != 0)
            nilai = (nilai << bitTambah) | bit.ambil(bitTambah);
        return nilai;
    }

    static MesinDekodePcm.Hasil dekode(List<byte[]> paket,
            byte[] ekstra, int kanal, int fs)
            throws IOException {
        siapkanTabel();
        if (ekstra == null || ekstra.length < 24
                || ekstra[0] != 'L' || ekstra[1] != 'S'
                || ekstra[2] != 'D' || ekstra[3] != ':')
            throw new IOException("RALF tanpa kepala LSD:");
        int versi = MesinDekodePcm.be16(ekstra, 4);
        if (versi != 0x103)
            throw new IOException("RALF versi " + versi
                    + " belum dikenal");
        kanal = MesinDekodePcm.be16(ekstra, 8);
        fs = (int) MesinDekodePcm.be32u(ekstra, 12);
        int maksBingkai = (int) MesinDekodePcm.be32u(ekstra, 16);
        if (kanal < 1 || kanal > 2 || fs < 8000 || fs > 96000
                || maksBingkai <= 0 || maksBingkai > (1 << 20))
            throw new IOException("RALF parameter tidak wajar");
        maksBingkai = Math.max(maksBingkai, fs);
        Keadaan k = new Keadaan(kanal, maksBingkai);
        List<Float> keluar = new ArrayList<>();
        byte[] tertahan = null;
        for (byte[] pkt : paket) {
            byte[] sumber;
            if (tertahan != null) {
                int baitTabel = ((pkt[0] & 0xFF) << 8
                        | (pkt[1] & 0xFF) + 7) >> 3;
                // Ukuran tabel paket penyambung harus cocok.
                int ukuranTabel = (pkt[0] & 0xFF) << 8
                        | (pkt[1] & 0xFF);
                baitTabel = (ukuranTabel + 7) >> 3;
                if (baitTabel + 3 > pkt.length
                        || pkt.length > 8192)
                    throw new IOException(
                            "RALF paket penyambung rusak");
                for (int i = 0; i < 2 + baitTabel; i++)
                    if (tertahan[i] != pkt[i])
                        throw new IOException(
                                "RALF ekor paket tidak cocok");
                sumber = new byte[8192 + pkt.length
                        - 2 - baitTabel];
                System.arraycopy(tertahan, 0, sumber, 0, 8192);
                System.arraycopy(pkt, 2 + baitTabel, sumber,
                        8192, pkt.length - 2 - baitTabel);
                tertahan = null;
            } else if (pkt.length == 8192) {
                tertahan = pkt;
                continue;
            } else {
                sumber = pkt;
            }
            k.dekodePaket(sumber, keluar);
        }
        float[] antar = new float[keluar.size()];
        for (int i = 0; i < antar.length; i++)
            antar[i] = keluar.get(i);
        return MesinDekodePcm.hasilStereo(antar, kanal, fs,
                "RealMedia RALF (RealAudio Lossless)", 0);
    }

    private static final class Keadaan {
        final int kanal;
        final int maksBingkai;
        final int[][] dataKanal = new int[2][4096];
        final int[] saringan = new int[64];
        final int[] bias = new int[2];
        int parameterSaringan;
        int panjangSaringan;
        int bitSaringan;
        int geserSampel;

        Keadaan(int kanal, int maksBingkai) {
            this.kanal = kanal;
            this.maksBingkai = maksBingkai;
        }

        void dekodePaket(byte[] sumber, List<Float> keluar)
                throws IOException {
            if (sumber.length < 5)
                throw new IOException("RALF paket terlalu pendek");
            int ukuranTabel = (sumber[0] & 0xFF) << 8
                    | (sumber[1] & 0xFF);
            int baitTabel = (ukuranTabel + 7) >> 3;
            if (sumber.length < baitTabel + 3)
                throw new IOException("RALF paket pendek");
            Bit bit = new Bit(sumber, 2, ukuranTabel);
            List<Integer> ukuranBlok = new ArrayList<>();
            while (bit.sisa() > 0) {
                if (ukuranBlok.size() >= 4096)
                    throw new IOException("RALF blok terlalu banyak");
                ukuranBlok.add(bit.ambil(13 + kanal));
                if (bit.ambil(1) != 0) bit.ambil(9);
            }
            int penunjuk = baitTabel + 2;
            int sisaBait = sumber.length - penunjuk;
            geserSampel = 0;
            short[][] bingkai = new short[2][maksBingkai];
            for (int ukuran : ukuranBlok) {
                if (sisaBait < ukuran) break;
                Bit blok = new Bit(sumber, penunjuk, ukuran * 8);
                if (!dekodeBlok(blok, bingkai)) break;
                penunjuk += ukuran;
                sisaBait -= ukuran;
            }
            for (int i = 0; i < geserSampel; i++)
                for (int ch = 0; ch < kanal; ch++)
                    keluar.add(bingkai[ch][i] / 32768.0f);
        }

        boolean dekodeBlok(Bit bit, short[][] bingkai) {
            int len = 12 - bit.unary();
            if (len <= 7) len ^= 1;
            len = 1 << len;
            if (geserSampel + len > maksBingkai) return false;
            int modeBeda = kanal > 1 ? bit.ambil(2) + 1 : 0;
            int[] mode = {modeBeda == 4 ? 1 : 0,
                    modeBeda >= 2 ? 2 : 0};
            int[] bitSampel = {16, mode[1] == 2 ? 17 : 16};
            for (int ch = 0; ch < kanal; ch++) {
                dekodeKanal(bit, ch, len, mode[ch],
                        bitSampel[ch]);
                if (parameterSaringan > 1
                        && parameterSaringan != 642) {
                    bitSaringan += 3;
                    terapkanLpc(ch, len, bitSampel[ch]);
                }
                if (bit.sisa() < 0) return false;
            }
            int[] ch0 = dataKanal[0], ch1 = dataKanal[1];
            for (int i = 0; i < len; i++) {
                int pos = geserSampel + i;
                switch (modeBeda) {
                    case 0:
                        bingkai[0][pos] = (short) (ch0[i] + bias[0]);
                        break;
                    case 1:
                        bingkai[0][pos] = (short) (ch0[i] + bias[0]);
                        bingkai[1][pos] = (short) (ch1[i] + bias[1]);
                        break;
                    case 2: {
                        int a = ch0[i] + bias[0];
                        bingkai[0][pos] = (short) a;
                        bingkai[1][pos] = (short) (a
                                - (ch1[i] + bias[1]));
                        break;
                    }
                    case 3: {
                        int t = ch0[i] + bias[0];
                        int t2 = ch1[i] + bias[1];
                        bingkai[0][pos] = (short) (t + t2);
                        bingkai[1][pos] = (short) t;
                        break;
                    }
                    default: {
                        long t = (ch1[i] + bias[1]) & 0xFFFFFFFFL;
                        long t2 = (((ch0[i] + bias[0]) * 2)
                                | (t & 1)) & 0xFFFFFFFFL;
                        bingkai[0][pos] = (short) ((t2 + t) / 2);
                        bingkai[1][pos] = (short) ((t2 - t) / 2);
                        break;
                    }
                }
            }
            geserSampel += len;
            return true;
        }

        void dekodeKanal(Bit bit, int ch, int len, int mode,
                int bitSampel) {
            int[] tujuan = dataKanal[ch];
            parameterSaringan = huffman(bit, mode, 0, 0);
            if (parameterSaringan > 1) {
                bitSaringan = (parameterSaringan - 2) >> 6;
                panjangSaringan = parameterSaringan
                        - (bitSaringan << 6) - 1;
            }
            if (parameterSaringan == 642) {
                for (int i = 0; i < len; i++)
                    tujuan[i] = bit.ambil(bitSampel);
                bias[ch] = 0;
                return;
            }
            bias[ch] = perluas(bit, huffman(bit, mode, 1, 0),
                    127, 4);
            if (parameterSaringan == 0) {
                java.util.Arrays.fill(tujuan, 0, len, 0);
                return;
            }
            if (parameterSaringan > 1) {
                int modeKoef = 0, koef = 0;
                int bitTambah = bitSaringan;
                for (int i = 0; i < panjangSaringan; i++) {
                    int t = huffman(bit, mode, 3,
                            bitSaringan * 11 + modeKoef + 5);
                    t = perluas(bit, t, 21, bitTambah);
                    if (modeKoef == 0) koef -= 12 << bitTambah;
                    koef = t - koef;
                    saringan[i] = koef;
                    modeKoef = koef >> bitTambah;
                    if (modeKoef < 0) {
                        modeKoef = -1 - log2(-modeKoef);
                        if (modeKoef < -5) modeKoef = -5;
                    } else if (modeKoef > 0) {
                        modeKoef = 1 + log2(modeKoef);
                        if (modeKoef > 5) modeKoef = 5;
                    }
                }
            }
            int parameterKode = huffman(bit, mode, 2, 0);
            int bitTambah, rentang, rentang2, jenis, indeks;
            if (parameterKode >= 15) {
                bitTambah = Math.max(0, Math.min(10,
                        (parameterKode / 5 - 3) / 2));
                if (bitTambah > 9 && parameterKode % 5 != 2)
                    bitTambah--;
                rentang = 10;
                rentang2 = 21;
                jenis = 5;
                indeks = parameterKode - 15;
            } else {
                bitTambah = 0;
                rentang = 6;
                rentang2 = 13;
                jenis = 4;
                indeks = parameterKode;
            }
            for (int i = 0; i < len; i += 2) {
                int t = huffman(bit, mode, jenis, indeks);
                tujuan[i] = perluas(bit, t / rentang2, rentang, 0)
                        << bitTambah;
                tujuan[i + 1] = perluas(bit, t % rentang2,
                        rentang, 0) << bitTambah;
                if (bitTambah != 0) {
                    tujuan[i] |= bit.ambil(bitTambah);
                    tujuan[i + 1] |= bit.ambil(bitTambah);
                }
            }
        }

        void terapkanLpc(int ch, int len, int bitSampel) {
            int[] audio = dataKanal[ch];
            int biasGeser = 1 << (bitSaringan - 1);
            int maks = (1 << bitSampel) - 1;
            int min = -maks - 1;
            for (int i = 1; i < len; i++) {
                int flen = Math.min(panjangSaringan, i);
                int akumulasi = 0;
                for (int j = 0; j < flen; j++)
                    akumulasi += saringan[j] * audio[i - j - 1];
                if (akumulasi < 0) {
                    akumulasi = (akumulasi + biasGeser - 1)
                            >> bitSaringan;
                    akumulasi = Math.max(akumulasi, min);
                } else {
                    akumulasi = (akumulasi + biasGeser)
                            >> bitSaringan;
                    akumulasi = Math.min(akumulasi, maks);
                }
                audio[i] += akumulasi;
            }
        }

        private int log2(int v) {
            return 31 - Integer.numberOfLeadingZeros(v);
        }
    }
}
