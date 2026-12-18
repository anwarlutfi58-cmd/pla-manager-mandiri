package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dekoder WMA 1 (0x160) dan WMA 2 (0x161) tulisan sendiri dari
 * nol: superframe dengan/tanpa reservoir bit, blok tetap/
 * variabel, eksponen berkode VLC (codebook scalefactor AAC)
 * atau LSP, koefisien run/level Huffman, pengkodean derau pita
 * tinggi, stereo M/S, IMDCT sine-window tumpang-tindih.
 * Konstanta formatnya di MesinWmaTabel*; logikanya di sini.
 * Masukan berupa daftar superframe (objek media ASF atau
 * potongan blockAlign WAV), keluar PCM stereo lewat
 * MesinDekodePcm.hasilStereo. WMA Pro/Lossless/Voice codec
 * lain, bukan berkas ini.
 */
final class MesinWma {
    private MesinWma() {}

    /** Pembaca bit MSB-dulu; lewat akhir dibaca nol. */
    static final class Bit {
        final byte[] b;
        int p;

        Bit(byte[] b, int mulaiBit, int panjangBit) {
            this.b = b;
            this.p = mulaiBit;
            this.batas = mulaiBit + panjangBit;
        }

        final int batas;

        int ambil(int n) {
            int v = 0;
            for (int i = 0; i < n; i++) {
                int bit = p < batas && p < b.length * 8
                        ? (b[p >> 3] >> (7 - (p & 7))) & 1 : 0;
                v = (v << 1) | bit;
                p++;
            }
            return v;
        }

        int sisa() { return batas - p; }
    }

    int versi, kanal, fs, blockAlign;
    boolean pakaiExpVlc, pakaiReservoir, blokVariabel;
    boolean pakaiDerau;
    int bitOffsetByte, frameLen, frameLenBits, jumlahUkuranBlok;
    int koefMulai;
    final int[] ukuranEksponen = new int[5];
    final int[][] pitaEksponen = new int[5][25];
    final int[] awalPitaTinggi = new int[5];
    final int[] koefAkhir = new int[5];
    final int[] ukuranTinggi = new int[5];
    final int[][] pitaTinggi = new int[5][16];
    Map<Integer, Integer>[] petaKoef;
    int[][] tabelRun;
    float[][] tabelLevel;
    Map<Integer, Integer> petaHgain;
    float[] tabelDerau;
    int indeksDerau;
    double pengaliDerau;
    // Keadaan blok/frame.
    boolean resetPanjangBlok = true;
    int bitBlok, bitBlokBerikut, bitBlokSebelum, panjangBlok;
    int posisiBlok;
    boolean msStereo;
    final boolean[] kanalTerkode = new boolean[2];
    final int[] ukuranBsizeEksponen = new int[2];
    final boolean[] eksponenSiap = new boolean[2];
    final float[][] eksponen = new float[2][2048];
    final double[] maksEksponen = {1, 1};
    final float[][] koef1 = new float[2][2048];
    final float[][] koef = new float[2][2048];
    final int[][] tinggiTerkode = new int[2][16];
    final int[][] nilaiTinggi = new int[2][16];
    float[][] frameKeluar;
    // Buffer keluaran IMDCT bersama kedua kanal (sama seperti
    // dekoder acuan: kanal kanan tak terkode pada blok M/S
    // memakai ulang isi buffer kanal kiri blok ini).
    float[] bufferImdct = new float[4096];
    byte[] superTerakhir = new byte[0];
    int bitTerakhir, panjangSuperTerakhir;
    final List<float[]> keluarKanal = new ArrayList<>();

    static MesinDekodePcm.Hasil dekode(List<byte[]> superframe,
            int versi, int kanal, int fs, int bytePerDetik,
            int blockAlign, byte[] ekstra, String wadah)
            throws IOException {
        MesinWma w = new MesinWma();
        w.siapkan(versi, kanal, fs, bytePerDetik, blockAlign, ekstra);
        int indeks = 0;
        for (byte[] sf : superframe) {
            // Objek yang lebih besar dari blockAlign dipecah;
            // yang lebih kecil diabaikan (paket ASF rusak).
            for (int o = 0; o + blockAlign <= sf.length;
                    o += blockAlign, indeks++) {
                try {
                    w.dekodeSuperframe(Arrays.copyOfRange(
                            sf, o, o + blockAlign));
                } catch (IOException e) {
                    throw new IOException(wadah + " WMA " + versi
                            + " superframe " + indeks + ": "
                            + e.getMessage());
                }
            }
        }
        w.selesai();
        if (w.keluarKanal.isEmpty())
            throw new IOException(wadah + " WMA " + versi
                    + " tidak menghasilkan bunyi");
        int total = 0;
        for (float[] f : w.keluarKanal) total += f.length / kanal;
        // Buang priming 2 frame pertama (tumpang-tindih IMDCT).
        int buang = Math.min(total, w.frameLen * 2);
        float[] antar = new float[(total - buang) * kanal];
        int pos = 0, lewati = buang;
        for (float[] f : w.keluarKanal) {
            int frame = f.length / kanal;
            int dari = Math.min(frame, lewati);
            lewati -= dari;
            int salin = (frame - dari) * kanal;
            System.arraycopy(f, dari * kanal, antar, pos, salin);
            pos += salin;
        }
        return MesinDekodePcm.hasilStereo(antar, kanal, fs,
                wadah + " WMA " + versi, 0);
    }

    private void siapkan(int versi, int kanal, int fs,
            int bytePerDetik, int blockAlign, byte[] ekstra)
            throws IOException {
        this.versi = versi;
        this.kanal = kanal;
        this.fs = fs;
        this.blockAlign = blockAlign;
        if (kanal < 1 || kanal > 2 || fs <= 0 || fs > 50000
                || blockAlign <= 0 || bytePerDetik <= 0)
            throw new IOException("Parameter WMA tidak dikenal: "
                    + fs + " Hz, " + kanal + " kanal");
        int flags2 = 0;
        if (versi == 1 && ekstra != null && ekstra.length >= 4)
            flags2 = MesinDekodePcm.le16(ekstra, 2);
        else if (versi == 2 && ekstra != null && ekstra.length >= 6)
            flags2 = MesinDekodePcm.le16(ekstra, 4);
        pakaiExpVlc = (flags2 & 1) != 0;
        pakaiReservoir = (flags2 & 2) != 0;
        blokVariabel = (flags2 & 4) != 0;
        if (versi == 2 && ekstra != null && ekstra.length >= 8
                && MesinDekodePcm.le16(ekstra, 4) == 0xd
                && blokVariabel)
            blokVariabel = false; // berkas lama yang dikenal rusak
        frameLenBits = fs <= 16000 ? 9
                : fs <= 22050 || (fs <= 32000 && versi == 1) ? 10 : 11;
        frameLen = 1 << frameLenBits;
        bitBlok = bitBlokBerikut = bitBlokSebelum = frameLenBits;
        int bitrate = bytePerDetik * 8;
        if (blokVariabel) {
            int nb = ((flags2 >> 3) & 3) + 1;
            if (bitrate / kanal >= 32000) nb += 2;
            nb = Math.min(nb, frameLenBits - 7);
            jumlahUkuranBlok = nb + 1;
        } else jumlahUkuranBlok = 1;
        double bps = (double) bitrate / (kanal * fs);
        bitOffsetByte = log2((int) (bps * frameLen / 8.0 + 0.5)) + 2;
        MesinWmaSiap.siapkanPita(this, bps);
        MesinWmaSiap.siapkanTabelKoef(this, bps);
        if (pakaiDerau) {
            pengaliDerau = pakaiExpVlc ? 0.02 : 0.04;
            tabelDerau = new float[8192];
            int benih = 1;
            double norm = (1.0 / (1L << 31)) * Math.sqrt(3)
                    * pengaliDerau;
            for (int i = 0; i < tabelDerau.length; i++) {
                benih = benih * 314159 + 1;
                tabelDerau[i] = (float) (benih * norm);
            }
            // Kode Huffman kanonis menurut urutan tabel:
            // akumulator 32-bit, kode entri = bit teratasnya,
            // lalu akumulator naik sebesar 2^(32-panjang).
            // Simbol terbaca dikurangi 18.
            petaHgain = new HashMap<>();
            long akumulator = 0;
            for (int[] pasangan : MesinWmaTabel.HGAIN) {
                int panjang = pasangan[1];
                int kode = (int) (akumulator >> (32 - panjang));
                petaHgain.put((panjang << 24) | kode, pasangan[0]);
                akumulator += 1L << (32 - panjang);
            }
        }
        frameKeluar = new float[kanal][frameLen * 2];
    }

    static int log2(int v) {
        return v <= 0 ? 0 : 31 - Integer.numberOfLeadingZeros(v);
    }

    // ===== Superframe / reservoir =====

    private void dekodeSuperframe(byte[] buf) throws IOException {
        if (!pakaiReservoir) {
            dekodeFrame(new Bit(buf, 0, buf.length * 8));
            return;
        }
        Bit br = new Bit(buf, 0, buf.length * 8);
        br.ambil(4); // indeks superframe
        int jumlahFrame = br.ambil(4)
                - (panjangSuperTerakhir <= 0 ? 1 : 0);
        if (jumlahFrame <= 0) {
            if (jumlahFrame < 0 || br.sisa() <= 8)
                throw new IOException("Superframe WMA rusak");
            byte[] gabung = Arrays.copyOf(superTerakhir,
                    panjangSuperTerakhir + buf.length - 1);
            for (int i = 0; i < buf.length - 1; i++)
                gabung[panjangSuperTerakhir + i] =
                        (byte) br.ambil(8);
            superTerakhir = gabung;
            panjangSuperTerakhir += buf.length - 1;
            return;
        }
        int bitOffset = br.ambil(bitOffsetByte + 3);
        if (bitOffset > br.sisa())
            throw new IOException("Offset reservoir WMA rusak");
        if (panjangSuperTerakhir > 0) {
            int tambah = (bitOffset + 7) >> 3;
            byte[] gabung = Arrays.copyOf(superTerakhir,
                    panjangSuperTerakhir + tambah);
            int sisa = bitOffset;
            int q = panjangSuperTerakhir;
            while (sisa > 7) {
                gabung[q++] = (byte) br.ambil(8);
                sisa -= 8;
            }
            if (sisa > 0)
                gabung[q] = (byte) (br.ambil(sisa) << (8 - sisa));
            Bit brLama = new Bit(gabung, bitTerakhir,
                    panjangSuperTerakhir * 8 + bitOffset
                            - bitTerakhir);
            dekodeFrame(brLama);
            jumlahFrame--;
        }
        int pos = bitOffset + 8 + bitOffsetByte + 3;
        Bit brBaru = new Bit(buf, pos, buf.length * 8 - pos);
        resetPanjangBlok = true;
        for (int i = 0; i < jumlahFrame; i++)
            dekodeFrame(brBaru);
        int akhirBit = brBaru.p;
        bitTerakhir = akhirBit & 7;
        int posByte = akhirBit >> 3;
        int len = buf.length - posByte;
        if (len < 0) throw new IOException("Superframe WMA rusak");
        superTerakhir = Arrays.copyOfRange(buf, posByte,
                posByte + len);
        panjangSuperTerakhir = len;
    }

    /** Keluarkan sisa tumpang-tindih sesudah superframe habis. */
    private void selesai() {
        float[] f = new float[frameLen * kanal];
        for (int ch = 0; ch < kanal; ch++)
            for (int i = 0; i < frameLen; i++)
                f[i * kanal + ch] = frameKeluar[ch][i];
        keluarKanal.add(f);
    }

    private void dekodeFrame(Bit br) throws IOException {
        posisiBlok = 0;
        while (true) {
            boolean akhir = MesinWmaBlok.dekodeBlok(this, br);
            if (akhir) break;
        }
        float[] f = new float[frameLen * kanal];
        for (int ch = 0; ch < kanal; ch++) {
            for (int i = 0; i < frameLen; i++)
                f[i * kanal + ch] = frameKeluar[ch][i];
            System.arraycopy(frameKeluar[ch], frameLen,
                    frameKeluar[ch], 0, frameLen);
            Arrays.fill(frameKeluar[ch], frameLen,
                    frameLen * 2, 0);
        }
        keluarKanal.add(f);
    }

}
