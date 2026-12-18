package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;

/**
 * Subbingkai WMA Pro tulisan sendiri: kepala tambahan,
 * transformasi/dekorelasi kanal, langkah kuantisasi, faktor
 * skala DPCM/run-level, koefisien vektor + run/level,
 * kuantisasi balik, IMDCT, jendela sine tumpang-tindih.
 * Keadaan dan paket/bingkai di MesinWmaPro.
 */
final class MesinWmaProSub {
    private MesinWmaProSub() {}

    /** @return true bila semua subbingkai bingkai selesai. */
    static boolean dekodeSubbingkai(MesinWmaPro w,
            MesinWmaPro.Bit br) throws IOException {
        int geser = w.sampelPerBingkai;
        int panjangSub = w.sampelPerBingkai;
        int totalSampel = w.sampelPerBingkai * w.kanal;
        for (int c = 0; c < w.kanal; c++) {
            w.ch[c].berkelompok = false;
            if (geser > w.ch[c].sampelTerurai) {
                geser = w.ch[c].sampelTerurai;
                panjangSub = w.ch[c].panjangSub[
                        w.ch[c].subbingkaiKini];
            }
        }
        w.jumlahKanalSub = 0;
        for (int c = 0; c < w.kanal; c++) {
            int kini = w.ch[c].subbingkaiKini;
            totalSampel -= w.ch[c].sampelTerurai;
            if (geser == w.ch[c].sampelTerurai
                    && panjangSub == w.ch[c].panjangSub[kini]) {
                totalSampel -= panjangSub;
                w.ch[c].sampelTerurai += panjangSub;
                w.kanalSub[w.jumlahKanalSub++] = c;
            }
        }
        boolean semua = totalSampel == 0;
        w.indeksTabelKini = MesinWma.log2(
                w.sampelPerBingkai / panjangSub);
        w.jumlahPitaKini = w.jumlahPita[w.indeksTabelKini];
        int batasSubwoofer = w.batasSubwoofer[w.indeksTabelKini];
        geser += w.sampelPerBingkai >> 1;
        for (int i = 0; i < w.jumlahKanalSub; i++)
            w.ch[w.kanalSub[i]].geserKoef = geser;
        w.panjangSubKini = panjangSub;
        w.panjangEsc = MesinWma.log2(panjangSub - 1) + 1;

        // Kepala tambahan: bit isian.
        if (br.ambil(1) != 0) {
            int isian = br.ambil(2);
            if (isian == 0) {
                int len = br.ambil(4);
                isian = br.ambil(len) + 1;
            }
            if (br.p + isian > br.batas)
                throw new IOException("Bit isian WMA Pro rusak");
            br.ambil(isian);
        }
        if (br.ambil(1) != 0)
            throw new IOException("Bit cadangan WMA Pro terisi, "
                    + "belum punya dekoder sendiri");
        MesinWmaProTransform.uraiTransformasi(w, br);
        boolean kirimKoef = false;
        for (int i = 0; i < w.jumlahKanalSub; i++) {
            int c = w.kanalSub[i];
            w.ch[c].kirimKoef = br.ambil(1) != 0;
            if (w.ch[c].kirimKoef) kirimKoef = true;
        }
        if (kirimKoef) uraiKuantisasi(w, br);
        for (int i = 0; i < w.jumlahKanalSub; i++) {
            int c = w.kanalSub[i];
            Arrays.fill(w.ch[c].keluar, w.ch[c].geserKoef,
                    w.ch[c].geserKoef + panjangSub, 0);
            if (w.ch[c].kirimKoef && br.p < br.batas)
                uraiKoefisien(w, br, c);
        }
        if (kirimKoef) {
            MesinWmaProTransform.transformasiBalik(w);
            for (int i = 0; i < w.jumlahKanalSub; i++) {
                int c = w.kanalSub[i];
                if (c == w.kanalLfe)
                    Arrays.fill(w.tmp, batasSubwoofer,
                            panjangSub, 0);
                for (int pita = 0; pita < w.jumlahPitaKini;
                        pita++) {
                    int awal = w.geserPita[w.indeksTabelKini][pita];
                    int akhir = Math.min(
                            w.geserPita[w.indeksTabelKini]
                                    [pita + 1], panjangSub);
                    int exp = w.ch[c].langkahKuant
                            - (w.ch[c].maksSf
                                    - w.ch[c].faktorSkala[pita])
                                    * w.ch[c].langkahSf;
                    double kuant = Math.pow(10, exp / 20.0);
                    for (int y = awal; y < akhir; y++)
                        w.tmp[y] = (float) (w.ch[c].keluar[
                                w.ch[c].geserKoef + y] * kuant);
                }
                float[] koef = Arrays.copyOf(w.tmp, panjangSub);
                float[] x = MesinAacSintesis.imdct(koef);
                // IMDCT paruh format ini: paruh tengah IMDCT
                // penuh bertanda negatif, skala
                // 1/2^(bitPerSampel-1); terbukti korelasi
                // 1,000000 lawan ffmpeg.
                double skala = -1.0 / (1L << (w.bitPerSampel - 1));
                for (int y = 0; y < panjangSub; y++)
                    w.ch[c].keluar[w.ch[c].geserKoef + y]
                            = (float) (x[panjangSub / 2 + y]
                                    * skala);
            }
        }
        jendela(w);
        for (int i = 0; i < w.jumlahKanalSub; i++) {
            int c = w.kanalSub[i];
            if (w.ch[c].subbingkaiKini
                    >= w.ch[c].jumlahSubbingkai)
                throw new IOException("Subbingkai WMA Pro rusak");
            w.ch[c].subbingkaiKini++;
        }
        return semua;
    }

    private static void uraiKuantisasi(MesinWmaPro w,
            MesinWmaPro.Bit br) throws IOException {
        w.kirimJumlahVektor = br.ambil(1) != 0;
        if (w.kirimJumlahVektor) {
            int bitJumlah = MesinWma.log2(
                    (w.panjangSubKini + 3) / 4) + 1;
            for (int i = 0; i < w.jumlahKanalSub; i++) {
                int c = w.kanalSub[i];
                int jumlah = br.ambil(bitJumlah) << 2;
                if (jumlah > w.panjangSubKini)
                    throw new IOException("Jumlah koefisien "
                            + "vektor WMA Pro terlalu besar");
                w.ch[c].jumlahKoefVektor = jumlah;
            }
        } else {
            for (int i = 0; i < w.jumlahKanalSub; i++)
                w.ch[w.kanalSub[i]].jumlahKoefVektor
                        = w.panjangSubKini;
        }
        int langkah = 90 * w.bitPerSampel >> 4;
        int langkahBit = br.ambilTanda(6);
        langkah += langkahBit;
        if (langkahBit == -32 || langkahBit == 31) {
            int tanda = (langkahBit == 31 ? 1 : 0) - 1;
            int kuant = 0;
            while (br.p + 5 < br.batas
                    && (langkahBit = br.ambil(5)) == 31)
                kuant += 31;
            langkah += ((kuant + langkahBit) ^ tanda) - tanda;
        }
        if (w.jumlahKanalSub == 1) {
            w.ch[w.kanalSub[0]].langkahKuant = langkah;
        } else {
            int panjangPengubah = br.ambil(3);
            for (int i = 0; i < w.jumlahKanalSub; i++) {
                int c = w.kanalSub[i];
                w.ch[c].langkahKuant = langkah;
                if (br.ambil(1) != 0) {
                    if (panjangPengubah != 0)
                        w.ch[c].langkahKuant += br.ambil(
                                panjangPengubah) + 1;
                    else w.ch[c].langkahKuant++;
                }
            }
        }
        uraiFaktorSkala(w, br);
    }

    private static void uraiFaktorSkala(MesinWmaPro w,
            MesinWmaPro.Bit br) throws IOException {
        for (int i = 0; i < w.jumlahKanalSub; i++) {
            int c = w.kanalSub[i];
            MesinWmaPro.Kanal ch = w.ch[c];
            ch.faktorSkala = ch.sfSimpan[ch.indeksSf == 0 ? 1 : 0];
            if (ch.pakaiUlangSf) {
                int[] geser = w.geserSf[w.indeksTabelKini]
                        [ch.indeksTabelSf];
                for (int pita = 0; pita < w.jumlahPitaKini; pita++)
                    ch.faktorSkala[pita] =
                            ch.sfSimpan[ch.indeksSf][geser[pita]];
            }
            if (ch.subbingkaiKini == 0 || br.ambil(1) != 0) {
                if (!ch.pakaiUlangSf) {
                    ch.langkahSf = br.ambil(2) + 1;
                    int nilai = 45 / ch.langkahSf;
                    for (int pita = 0; pita < w.jumlahPitaKini;
                            pita++) {
                        nilai += w.huffman(br,
                                MesinWmaProTabel.H_SF);
                        ch.faktorSkala[pita] = nilai;
                    }
                } else {
                    for (int pita = 0; pita < w.jumlahPitaKini;
                            pita++) {
                        int idx = w.huffman(br,
                                MesinWmaProTabel.H_SFRL);
                        int lewati, nilai, tanda;
                        if (idx == 0) {
                            int kode = br.ambil(14);
                            nilai = kode >> 6;
                            tanda = (kode & 1) - 1;
                            lewati = (kode & 0x3F) >> 1;
                        } else if (idx == 1) {
                            break;
                        } else {
                            lewati = MesinWmaProTabel.rl(idx);
                            nilai = MesinWmaProTabel.rl(120 + idx);
                            tanda = br.ambil(1) - 1;
                        }
                        pita += lewati;
                        if (pita >= w.jumlahPitaKini)
                            throw new IOException("Faktor skala "
                                    + "WMA Pro rusak");
                        ch.faktorSkala[pita] +=
                                (nilai ^ tanda) - tanda;
                    }
                }
                ch.indeksSf = ch.indeksSf == 0 ? 1 : 0;
                ch.indeksTabelSf = w.indeksTabelKini;
                ch.pakaiUlangSf = true;
            }
            ch.maksSf = ch.faktorSkala[0];
            for (int pita = 1; pita < w.jumlahPitaKini; pita++)
                ch.maksSf = Math.max(ch.maksSf,
                        ch.faktorSkala[pita]);
        }
    }

    private static void uraiKoefisien(MesinWmaPro w,
            MesinWmaPro.Bit br, int c) throws IOException {
        MesinWmaPro.Kanal ch = w.ch[c];
        float[] koef = ch.keluar;
        int dasar = ch.geserKoef;
        int tabel = br.ambil(1);
        boolean modeRl = false;
        int kini = 0, jumlahNol = 0;
        while ((w.kirimJumlahVektor || !modeRl)
                && kini + 3 < ch.jumlahKoefVektor) {
            float[] nilai = new float[4];
            int idx = w.huffman(br, MesinWmaProTabel.H_VEC4);
            if (idx < 0) {
                for (int i = 0; i < 4; i += 2) {
                    int idx2 = w.huffman(br,
                            MesinWmaProTabel.H_VEC2);
                    if (idx2 < 0) {
                        int v0 = w.huffman(br,
                                MesinWmaProTabel.H_VEC1);
                        if (v0 == 100) v0 += nilaiBesar(br);
                        int v1 = w.huffman(br,
                                MesinWmaProTabel.H_VEC1);
                        if (v1 == 100) v1 += nilaiBesar(br);
                        nilai[i] = v0;
                        nilai[i + 1] = v1;
                    } else {
                        nilai[i] = idx2 >> 4;
                        nilai[i + 1] = idx2 & 0xF;
                    }
                }
            } else {
                nilai[0] = idx >> 12;
                nilai[1] = (idx >> 8) & 0xF;
                nilai[2] = (idx >> 4) & 0xF;
                nilai[3] = idx & 0xF;
            }
            for (int i = 0; i < 4; i++) {
                if (nilai[i] != 0) {
                    koef[dasar + kini] = br.ambil(1) != 0
                            ? nilai[i] : -nilai[i];
                    jumlahNol = 0;
                } else {
                    koef[dasar + kini] = 0;
                    if (++jumlahNol > (w.panjangSubKini >> 8))
                        modeRl = true;
                }
                kini++;
            }
        }
        if (kini < w.panjangSubKini)
            uraiRunLevel(w, br, c, tabel, kini);
    }

    private static int nilaiBesar(MesinWmaPro.Bit br) {
        int bit = 8;
        if (br.ambil(1) != 0) {
            bit += 8;
            if (br.ambil(1) != 0) {
                bit += 8;
                if (br.ambil(1) != 0) bit += 7;
            }
        }
        return (int) br.ambilPanjang(bit);
    }

    private static void uraiRunLevel(MesinWmaPro w,
            MesinWmaPro.Bit br, int c, int tabel, int geser)
            throws IOException {
        MesinWmaPro.Kanal ch = w.ch[c];
        int dasarRl = tabel == 0 ? 240 : 240 + 544;
        int mask = w.panjangSubKini - 1;
        for (; geser < w.panjangSubKini; geser++) {
            int kode = w.huffman(br, tabel == 0
                    ? MesinWmaProTabel.H_COEF0
                    : MesinWmaProTabel.H_COEF1);
            if (kode > 1) {
                geser += MesinWmaProTabel.rl(dasarRl + kode);
                int level = MesinWmaProTabel.rl(
                        dasarRl + (tabel == 0 ? 272 : 244) + kode);
                ch.keluar[ch.geserKoef + (geser & mask)] =
                        br.ambil(1) != 0 ? level : -level;
            } else if (kode == 1) {
                break;
            } else {
                long level = nilaiBesar(br) & 0xFFFFFFFFL;
                if (br.ambil(1) != 0) {
                    if (br.ambil(1) != 0) {
                        if (br.ambil(1) != 0)
                            throw new IOException("Urutan "
                                    + "jalan-keluar WMA Pro rusak");
                        geser += br.ambil(w.panjangEsc) + 4;
                    } else geser += br.ambil(2) + 1;
                }
                ch.keluar[ch.geserKoef + (geser & mask)] =
                        (float) (br.ambil(1) != 0
                                ? level : -level);
            }
        }
        if (geser > w.panjangSubKini)
            throw new IOException("Koefisien WMA Pro meluap");
    }

    /** Jendela sine + tumpang-tindih separuh blok. */
    private static void jendela(MesinWmaPro w) {
        for (int i = 0; i < w.jumlahKanalSub; i++) {
            int c = w.kanalSub[i];
            MesinWmaPro.Kanal ch = w.ch[c];
            int panjangJendela = ch.panjangBlokSebelum;
            int mulai = ch.geserKoef - (panjangJendela >> 1);
            if (w.panjangSubKini < panjangJendela) {
                mulai += (panjangJendela - w.panjangSubKini) >> 1;
                panjangJendela = w.panjangSubKini;
            }
            int separuh = panjangJendela >> 1;
            float[] src0 = Arrays.copyOfRange(ch.keluar, mulai,
                    mulai + separuh);
            float[] src1 = Arrays.copyOfRange(ch.keluar,
                    mulai + separuh, mulai + panjangJendela);
            for (int y = 0; y < separuh; y++) {
                double wi = Math.sin((y + 0.5) * Math.PI
                        / (2.0 * panjangJendela));
                double wj = Math.sin((panjangJendela - 1 - y + 0.5)
                        * Math.PI / (2.0 * panjangJendela));
                float s0 = src0[y];
                float s1 = src1[separuh - 1 - y];
                ch.keluar[mulai + y] = (float) (s0 * wj - s1 * wi);
                ch.keluar[mulai + panjangJendela - 1 - y] =
                        (float) (s0 * wi + s1 * wj);
            }
            ch.panjangBlokSebelum = w.panjangSubKini;
        }
    }
}
