package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;
import java.util.Map;

/**
 * Dekode blok WMA 1/2: kepala blok, gain total, derau pita
 * tinggi, eksponen VLC/LSP, koefisien run/level, penskalaan,
 * stereo M/S, IMDCT dan jendela tumpang-tindih. Keadaan dan
 * superframe ada di MesinWma.
 */
final class MesinWmaBlok {
    private MesinWmaBlok() {}


    static boolean dekodeBlok(MesinWma w, MesinWma.Bit br) throws IOException {
        if (w.blokVariabel) {
            int n = MesinWma.log2(w.jumlahUkuranBlok - 1) + 1;
            if (w.resetPanjangBlok) {
                w.resetPanjangBlok = false;
                int v = br.ambil(n);
                if (v >= w.jumlahUkuranBlok)
                    throw new IOException("Ukuran blok WMA rusak");
                w.bitBlokSebelum = w.frameLenBits - v;
                v = br.ambil(n);
                if (v >= w.jumlahUkuranBlok)
                    throw new IOException("Ukuran blok WMA rusak");
                w.bitBlok = w.frameLenBits - v;
            } else {
                w.bitBlokSebelum = w.bitBlok;
                w.bitBlok = w.bitBlokBerikut;
            }
            int v = br.ambil(n);
            if (v >= w.jumlahUkuranBlok)
                throw new IOException("Ukuran blok WMA rusak");
            w.bitBlokBerikut = w.frameLenBits - v;
        } else {
            w.bitBlokBerikut = w.bitBlokSebelum = w.bitBlok = w.frameLenBits;
        }
        w.panjangBlok = 1 << w.bitBlok;
        if (w.posisiBlok + w.panjangBlok > w.frameLen)
            throw new IOException("Blok WMA melewati frame");
        w.msStereo = w.kanal == 2 && br.ambil(1) != 0;
        int ada = 0;
        for (int ch = 0; ch < w.kanal; ch++) {
            w.kanalTerkode[ch] = br.ambil(1) != 0;
            if (w.kanalTerkode[ch]) ada = 1;
        }
        int bsize = w.frameLenBits - w.bitBlok;
        if (ada != 0) dekodeIsiBlok(w, br, bsize);
        // IMDCT + jendela tumpang-tindih ke w.frameKeluar.
        for (int ch = 0; ch < w.kanal; ch++) {
            float[] keluar;
            if (w.kanalTerkode[ch]) {
                float[] masukan = Arrays.copyOf(w.koef[ch],
                        w.panjangBlok);
                keluar = MesinAacSintesis.imdct(masukan);
                // Tanda negatif: konvensi MDCT WMA berlawanan tanda
                // dengan IMDCT AAC; terbukti lawan ffmpeg (derau
                // korelasi -1 sebelum dibalik).
                double skala = -w.panjangBlok / 65536.0;
                for (int i = 0; i < keluar.length; i++)
                    keluar[i] *= skala;
            } else if (!(w.msStereo && ch == 1)) {
                keluar = new float[w.panjangBlok * 2];
            } else {
                // Kanal kanan tak terkode pada blok M/S: buffer
                // IMDCT bersama masih berisi hasil kanal kiri
                // blok ini dan dijendela lagi apa adanya.
                keluar = Arrays.copyOf(w.bufferImdct,
                        w.panjangBlok * 2);
            }
            System.arraycopy(keluar, 0, w.bufferImdct, 0,
                    keluar.length);
            int indeks = w.frameLen / 2 + w.posisiBlok - w.panjangBlok / 2;
            terapkanJendela(w, keluar, w.frameKeluar[ch], indeks);
        }
        w.posisiBlok += w.panjangBlok;
        return w.posisiBlok >= w.frameLen;
    }

    static void terapkanJendela(MesinWma w, float[] in, float[] out, int awal) {
        // Kiri: jendela naik; kanan: jendela turun terbalik.
        if (w.bitBlok <= w.bitBlokSebelum) {
            for (int i = 0; i < w.panjangBlok; i++)
                out[awal + i] += in[i] * jendela(w.panjangBlok, i);
        } else {
            int kecil = 1 << w.bitBlokSebelum;
            int n = (w.panjangBlok - kecil) / 2;
            for (int i = 0; i < kecil; i++)
                out[awal + n + i] += in[n + i] * jendela(kecil, i);
            for (int i = 0; i < n; i++)
                out[awal + n + kecil + i] += in[n + kecil + i];
        }
        int awalKanan = awal + w.panjangBlok;
        if (w.bitBlok <= w.bitBlokBerikut) {
            for (int i = 0; i < w.panjangBlok; i++)
                out[awalKanan + i] = in[w.panjangBlok + i]
                        * jendela(w.panjangBlok, w.panjangBlok - 1 - i);
        } else {
            int kecil = 1 << w.bitBlokBerikut;
            int n = (w.panjangBlok - kecil) / 2;
            for (int i = 0; i < n; i++)
                out[awalKanan + i] = in[w.panjangBlok + i];
            for (int i = 0; i < kecil; i++)
                out[awalKanan + n + i] = in[w.panjangBlok + n + i]
                        * jendela(kecil, kecil - 1 - i);
            for (int i = 0; i < n; i++)
                out[awalKanan + n + kecil + i] = 0;
        }
    }

    private static float jendela(int panjang, int i) {
        return (float) Math.sin(Math.PI * (i + 0.5)
                / (2.0 * panjang));
    }

    static void dekodeIsiBlok(MesinWma w, MesinWma.Bit br, int bsize)
            throws IOException {
        int totalGain = 1;
        while (true) {
            if (br.sisa() < 7)
                throw new IOException("Gain WMA terpotong");
            int a = br.ambil(7);
            totalGain += a;
            if (a != 127) break;
        }
        int bitKoef = totalGain < 15 ? 13 : totalGain < 32 ? 12
                : totalGain < 40 ? 11 : totalGain < 45 ? 10 : 9;
        int[] jumlahKoef = new int[w.kanal];
        Arrays.fill(jumlahKoef, w.koefAkhir[bsize] - w.koefMulai);
        if (w.pakaiDerau) {
            for (int ch = 0; ch < w.kanal; ch++) {
                if (!w.kanalTerkode[ch]) continue;
                for (int i = 0; i < w.ukuranTinggi[bsize]; i++) {
                    int a = br.ambil(1);
                    w.tinggiTerkode[ch][i] = a;
                    if (a != 0)
                        jumlahKoef[ch] -= w.pitaTinggi[bsize][i];
                }
            }
            for (int ch = 0; ch < w.kanal; ch++) {
                if (!w.kanalTerkode[ch]) continue;
                int val = Integer.MIN_VALUE;
                for (int i = 0; i < w.ukuranTinggi[bsize]; i++) {
                    if (w.tinggiTerkode[ch][i] == 0) continue;
                    if (val == Integer.MIN_VALUE)
                        val = br.ambil(7) - 19;
                    else
                        val += huffman(w, br, w.petaHgain, "gain pita tinggi") - 18;
                    w.nilaiTinggi[ch][i] = val;
                }
            }
        }
        if (w.bitBlok == w.frameLenBits || br.ambil(1) != 0) {
            for (int ch = 0; ch < w.kanal; ch++) {
                if (!w.kanalTerkode[ch]) continue;
                if (w.pakaiExpVlc) dekodeEksponenVlc(w, br, ch, bsize);
                else dekodeEksponenLsp(w, br, ch);
                w.ukuranBsizeEksponen[ch] = bsize;
                w.eksponenSiap[ch] = true;
            }
        }
        for (int ch = 0; ch < w.kanal; ch++)
            if (w.kanalTerkode[ch] && !w.eksponenSiap[ch])
                throw new IOException("Eksponen WMA belum ada");
        for (int ch = 0; ch < w.kanal; ch++) {
            if (w.kanalTerkode[ch]) {
                Arrays.fill(w.koef1[ch], 0, w.panjangBlok, 0);
                dekodeRunLevel(w, br, ch, jumlahKoef[ch], bitKoef);
            }
            if (w.versi == 1 && w.kanal >= 2)
                br.p = (br.p + 7) & ~7; // sejajarkan byte
        }
        double normMdct = 1.0 / (w.panjangBlok / 2);
        if (w.versi == 1) normMdct *= Math.sqrt(w.panjangBlok / 2);
        for (int ch = 0; ch < w.kanal; ch++)
            if (w.kanalTerkode[ch])
                skalaKoef(w, ch, bsize, totalGain, normMdct);
        if (w.msStereo && w.kanalTerkode[1]) {
            if (!w.kanalTerkode[0]) {
                Arrays.fill(w.koef[0], 0, w.panjangBlok, 0);
                w.kanalTerkode[0] = true;
            }
            for (int i = 0; i < w.panjangBlok; i++) {
                float a = w.koef[0][i], b = w.koef[1][i];
                w.koef[0][i] = a + b;
                w.koef[1][i] = a - b;
            }
        }
    }

    static void skalaKoef(MesinWma w, int ch, int bsize, int totalGain,
            double normMdct) {
        int esize = w.ukuranBsizeEksponen[ch];
        double mult = Math.pow(10, totalGain * 0.05)
                / w.maksEksponen[ch] * normMdct;
        float[] keluar = w.koef[ch];
        int pos = 0;
        if (!w.pakaiDerau) {
            for (int i = 0; i < w.koefMulai; i++) keluar[pos++] = 0;
            int n = w.koefAkhir[bsize] - w.koefMulai;
            for (int i = 0; i < n; i++)
                keluar[pos++] = (float) (w.koef1[ch][i]
                        * w.eksponen[ch][i << bsize >> esize]
                        * mult);
            for (int i = w.koefAkhir[bsize]; i < w.panjangBlok; i++)
                keluar[pos++] = 0;
            return;
        }
        double mult1 = mult;
        for (int i = 0; i < w.koefMulai; i++) {
            keluar[pos++] = (float) (derauBerikut(w)
                    * w.eksponen[ch][i << bsize >> esize] * mult1);
        }
        int n1 = w.ukuranTinggi[bsize];
        double[] daya = new double[16];
        int pitaTerakhir = 0;
        int awalExp = w.awalPitaTinggi[bsize] << bsize >> esize;
        for (int j = 0; j < n1; j++) {
            int n = w.pitaTinggi[bsize][j];
            if (w.tinggiTerkode[ch][j] != 0) {
                double e2 = 0;
                for (int i = 0; i < n; i++) {
                    double v = w.eksponen[ch][awalExp
                            + (i << bsize >> esize)];
                    e2 += v * v;
                }
                daya[j] = e2 / n;
                pitaTerakhir = j;
            }
            awalExp += n << bsize >> esize;
        }
        int expPos = w.koefMulai << bsize >> esize;
        int koefPos = 0;
        for (int j = -1; j < n1; j++) {
            int n = j < 0 ? w.awalPitaTinggi[bsize] - w.koefMulai
                    : w.pitaTinggi[bsize][j];
            if (j >= 0 && w.tinggiTerkode[ch][j] != 0) {
                double m1 = Math.sqrt(daya[j] / daya[pitaTerakhir])
                        * Math.pow(10, w.nilaiTinggi[ch][j] * 0.05)
                        / (w.maksEksponen[ch] * w.pengaliDerau)
                        * normMdct;
                for (int i = 0; i < n; i++)
                    keluar[pos++] = (float) (derauBerikut(w)
                            * w.eksponen[ch][expPos
                                    + (i << bsize >> esize)] * m1);
            } else {
                for (int i = 0; i < n; i++)
                    keluar[pos++] = (float) ((w.koef1[ch][koefPos++]
                            + derauBerikut(w))
                            * w.eksponen[ch][expPos
                                    + (i << bsize >> esize)] * mult);
            }
            expPos += n << bsize >> esize;
        }
        int n = w.panjangBlok - w.koefAkhir[bsize];
        double mAkhir = mult * w.eksponen[ch][expPos
                + ((-(1 << bsize)) >> esize)];
        for (int i = 0; i < n; i++)
            keluar[pos++] = (float) (derauBerikut(w) * mAkhir);
    }

    static float derauBerikut(MesinWma w) {
        float v = w.tabelDerau[w.indeksDerau];
        w.indeksDerau = (w.indeksDerau + 1) & 8191;
        return v;
    }

    static void dekodeRunLevel(MesinWma w, MesinWma.Bit br, int ch, int jumlah,
            int bitKoef) throws IOException {
        int t = (ch == 1 && w.msStereo) ? 1 : 0;
        int offset = 0;
        int mask = w.panjangBlok - 1;
        while (offset < jumlah) {
            int kode = huffman(w, br, w.petaKoef[t], "koefisien");
            if (kode > 1) {
                offset += w.tabelRun[t][kode];
                int tanda = br.ambil(1);
                w.koef1[ch][offset & mask] = tanda != 0
                        ? w.tabelLevel[t][kode] : -w.tabelLevel[t][kode];
            } else if (kode == 1) {
                break;
            } else {
                int level = br.ambil(bitKoef);
                offset += br.ambil(w.frameLenBits);
                int tanda = br.ambil(1);
                w.koef1[ch][offset & mask] = tanda != 0 ? level : -level;
            }
            offset++;
        }
        if (offset > jumlah)
            throw new IOException("Koefisien WMA meluap");
    }

    static void dekodeEksponenVlc(MesinWma w, MesinWma.Bit br, int ch, int bsize)
            throws IOException {
        int pos = 0;
        int terakhir;
        double maks = 0;
        int pita = 0;
        if (w.versi == 1) {
            terakhir = br.ambil(5) + 10;
            double v = Math.pow(10, terakhir / 16.0);
            maks = v;
            int n = w.pitaEksponen[bsize][pita++];
            for (int i = 0; i < n; i++)
                w.eksponen[ch][pos++] = (float) v;
        } else terakhir = 36;
        while (pos < w.panjangBlok) {
            int kode = huffman(w, br, MesinAacBit.PETA_SF, "eksponen");
            terakhir += kode - 60;
            if (terakhir < -60 || terakhir > 95)
                throw new IOException("Eksponen WMA di luar rentang");
            double v = Math.pow(10, terakhir / 16.0);
            if (v > maks) maks = v;
            int n = w.pitaEksponen[bsize][pita++];
            for (int i = 0; i < n; i++)
                w.eksponen[ch][pos++] = (float) v;
        }
        w.maksEksponen[ch] = maks;
    }

    static void dekodeEksponenLsp(MesinWma w, MesinWma.Bit br, int ch) {
        float[] lsp = new float[10];
        for (int i = 0; i < 10; i++) {
            int val = (i == 0 || i >= 8) ? br.ambil(3) : br.ambil(4);
            lsp[i] = MesinWmaTabel.LSP[i][val];
        }
        double maks = 0;
        for (int i = 0; i < w.panjangBlok; i++) {
            double omega = 2.0 * Math.cos(Math.PI * i / w.frameLen);
            double p = 0.5, q = 0.5;
            for (int j = 1; j < 10; j += 2) {
                q *= omega - lsp[j - 1];
                p *= omega - lsp[j];
            }
            p *= p * (2.0 - omega);
            q *= q * (2.0 + omega);
            double v = Math.pow(p + q, -0.25);
            if (v > maks) maks = v;
            w.eksponen[ch][i] = (float) v;
        }
        w.maksEksponen[ch] = maks;
    }

    static int huffman(MesinWma w, MesinWma.Bit br,
            Map<Integer, Integer> peta, String nama)
            throws IOException {
        int kode = 0;
        for (int panjang = 1; panjang <= 24; panjang++) {
            kode = (kode << 1) | br.ambil(1);
            Integer v = peta.get((panjang << 24) | kode);
            if (v != null) return v;
        }
        throw new IOException("Kode Huffman WMA " + nama
                    + " tidak dikenal di bit " + br.p);
    }
}
