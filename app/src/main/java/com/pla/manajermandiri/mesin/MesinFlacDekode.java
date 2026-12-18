package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Dekoder FLAC tulisan sendiri dari spesifikasi formatnya:
 * metadata dilewati, bingkai didekode (subbingkai konstan,
 * verbatim, LPC tetap, LPC penuh, residual Rice termasuk
 * partisi lolos), dekorelasi antar-kanal (kiri+sisi, kanan+sisi,
 * tengah+sisi) dibalik. Dipakai untuk inti FLAC di dalam MQA
 * (unfold/render MQA yang berlisensi tidak dilakukan dan disebut
 * apa adanya) dan sebagai cadangan FLAC biasa.
 */
final class MesinFlacDekode {
    private MesinFlacDekode() {}

    private static final int[] LAJU_TABEL = {0, 88200, 176400, 192000,
            8000, 16000, 22050, 24000, 32000, 44100, 48000, 96000};
    private static final int[] BIT_TABEL = {0, 8, 12, 0, 16, 20, 24};

    private static final class BacaBit {
        final byte[] b;
        int pos; // bit
        BacaBit(byte[] b, int byteMulai) { this.b = b; pos = byteMulai * 8; }
        int ambil(int bit) throws IOException {
            int nilai = 0;
            for (int i = 0; i < bit; i++) {
                if (pos >> 3 >= b.length)
                    throw new IOException("FLAC terpotong");
                nilai = (nilai << 1)
                        | ((b[pos >> 3] >> (7 - (pos & 7))) & 1);
                pos++;
            }
            return nilai;
        }
        int ambilBertanda(int bit) throws IOException {
            int v = ambil(bit);
            if (bit > 0 && (v & (1 << (bit - 1))) != 0) v -= 1 << bit;
            return v;
        }
        long ambilUnary() throws IOException {
            long n = 0;
            while (ambil(1) == 0) {
                if (++n > 1000000) throw new IOException("FLAC rusak");
            }
            return n;
        }
        void sejajarByte() { pos = (pos + 7) & ~7; }
    }

    static MesinDekodePcm.Hasil dekode(byte[] b, boolean mqa)
            throws IOException {
        if (!MesinDekodePcm.teks(b, 0, "fLaC"))
            throw new IOException(mqa
                    ? "MQA ini bukan wadah FLAC yang dikenal"
                    : "Bukan berkas FLAC");
        int pos = 4, fsInfo = 0, kanalInfo = 0, bitInfo = 0;
        while (pos + 4 <= b.length) {
            int kepala = b[pos] & 0xFF;
            int len = ((b[pos + 1] & 0xFF) << 16)
                    | ((b[pos + 2] & 0xFF) << 8) | (b[pos + 3] & 0xFF);
            int isi = pos + 4;
            if ((kepala & 0x7F) == 0 && isi + 34 <= b.length) {
                fsInfo = ((b[isi + 10] & 0xFF) << 12)
                        | ((b[isi + 11] & 0xFF) << 4)
                        | ((b[isi + 12] & 0xFF) >> 4);
                kanalInfo = ((b[isi + 12] >> 1) & 7) + 1;
                bitInfo = (((b[isi + 12] & 1) << 4)
                        | ((b[isi + 13] & 0xFF) >> 4)) + 1;
            }
            pos = isi + len;
            if ((kepala & 0x80) != 0) break;
        }
        List<float[]> potongan = new ArrayList<>();
        int fs = fsInfo, kanal = kanalInfo, totalFrame = 0;
        while (pos + 6 <= b.length) {
            // Sinkronisasi bingkai: 14 bit 11111111111110.
            if ((b[pos] & 0xFF) != 0xFF || (b[pos + 1] & 0xFC) != 0xF8) {
                pos++;
                continue;
            }
            try {
                HasilBingkai hb = dekodeBingkai(b, pos, fsInfo, kanalInfo,
                        bitInfo);
                potongan.add(hb.antar);
                totalFrame += hb.frame;
                fs = hb.fs;
                kanal = hb.kanal;
                pos = hb.berikut;
            } catch (IOException e) {
                if (potongan.isEmpty()) throw e;
                break; // bingkai rusak di ekor: pakai yang sudah utuh
            }
        }
        if (totalFrame == 0 || fs <= 0)
            throw new IOException("FLAC tanpa bingkai yang bisa didekode");
        float[] antar = new float[totalFrame * kanal];
        int tulis = 0;
        for (float[] p : potongan) {
            System.arraycopy(p, 0, antar, tulis, p.length);
            tulis += p.length;
        }
        String nama = mqa
                ? "MQA inti FLAC (unfold MQA tidak dilakukan)"
                : "FLAC";
        return MesinDekodePcm.hasilStereo(antar, kanal, fs, nama, 0);
    }

    private static final class HasilBingkai {
        float[] antar;
        int frame, fs, kanal, berikut;
    }

    private static HasilBingkai dekodeBingkai(byte[] b, int mulai,
            int fsInfo, int kanalInfo, int bitInfo) throws IOException {
        BacaBit bit = new BacaBit(b, mulai);
        bit.ambil(14);                       // sinkronisasi
        bit.ambil(1);                        // cadangan
        bit.ambil(1);                        // strategi penomoran
        int kodeBlok = bit.ambil(4);
        int kodeLaju = bit.ambil(4);
        int kodeKanal = bit.ambil(4);
        int kodeBit = bit.ambil(3);
        bit.ambil(1);                        // cadangan
        // Nomor bingkai/sampel UTF-8 ala FLAC.
        int pertama = bit.ambil(8);
        int tambahan = 0;
        if ((pertama & 0x80) != 0) {
            int topeng = 0x40;
            while ((pertama & topeng) != 0) { tambahan++; topeng >>= 1; }
        }
        for (int i = 0; i < tambahan; i++) bit.ambil(8);
        int frame;
        if (kodeBlok == 0) frame = 0;
        else if (kodeBlok == 1) frame = 192;
        else if (kodeBlok <= 5) frame = 576 << (kodeBlok - 2);
        else if (kodeBlok == 6) frame = bit.ambil(8) + 1;
        else if (kodeBlok == 7) frame = bit.ambil(16) + 1;
        else frame = 256 << (kodeBlok - 8);
        if (frame <= 0) throw new IOException("FLAC ukuran blok tidak sah");
        int fs = kodeLaju == 0 ? fsInfo
                : kodeLaju < LAJU_TABEL.length ? LAJU_TABEL[kodeLaju] : 0;
        if (kodeLaju == 12) fs = bit.ambil(8) * 1000;
        else if (kodeLaju == 13) fs = bit.ambil(16);
        else if (kodeLaju == 14) fs = bit.ambil(16) * 10;
        if (fs <= 0) fs = fsInfo;
        int kanal = kodeKanal < 8 ? kodeKanal + 1 : 2;
        int bps = kodeBit == 0 ? bitInfo
                : kodeBit < BIT_TABEL.length ? BIT_TABEL[kodeBit] : 0;
        if (bps <= 0) bps = bitInfo > 0 ? bitInfo : 16;
        bit.ambil(8);                        // CRC-8 kepala
        int[][] sampel = new int[kanal][frame];
        for (int c = 0; c < kanal; c++) {
            int bitKanal = bps + (kodeKanal >= 8
                    && ((kodeKanal == 8 && c == 1)
                    || (kodeKanal == 9 && c == 0)
                    || (kodeKanal == 10 && c == 1)) ? 1 : 0);
            dekodeSubbingkai(bit, sampel[c], frame, bitKanal);
        }
        bit.sejajarByte();
        bit.ambil(16);                       // CRC-16 bingkai
        // Balik dekorelasi antar-kanal.
        if (kodeKanal == 8) {                // kiri + sisi
            for (int i = 0; i < frame; i++)
                sampel[1][i] = sampel[0][i] - sampel[1][i];
        } else if (kodeKanal == 9) {         // sisi + kanan
            for (int i = 0; i < frame; i++)
                sampel[0][i] = sampel[0][i] + sampel[1][i];
        } else if (kodeKanal == 10) {        // tengah + sisi
            for (int i = 0; i < frame; i++) {
                int tengah = (sampel[0][i] << 1) | (sampel[1][i] & 1);
                int sisi = sampel[1][i];
                sampel[0][i] = (tengah + sisi) >> 1;
                sampel[1][i] = (tengah - sisi) >> 1;
            }
        }
        HasilBingkai hb = new HasilBingkai();
        hb.frame = frame;
        hb.fs = fs;
        hb.kanal = kanal;
        hb.berikut = bit.pos / 8;
        hb.antar = new float[frame * kanal];
        double skala = 1.0 / (1L << (bps - 1));
        for (int i = 0; i < frame; i++)
            for (int c = 0; c < kanal; c++)
                hb.antar[i * kanal + c] = MesinDekodePcm.jepit(
                        (float) (sampel[c][i] * skala));
        return hb;
    }

    private static void dekodeSubbingkai(BacaBit bit, int[] keluar,
                                         int frame, int bps)
            throws IOException {
        if (bit.ambil(1) != 0)
            throw new IOException("FLAC subbingkai rusak");
        int tipe = bit.ambil(6);
        int terbuang = 0;
        if (bit.ambil(1) != 0) {
            terbuang = 1;
            while (bit.ambil(1) == 0) terbuang++;
        }
        int bitIsi = bps - terbuang;
        if (tipe == 0) {                     // konstan
            int v = bit.ambilBertanda(bitIsi) << terbuang;
            java.util.Arrays.fill(keluar, v);
        } else if (tipe == 1) {              // verbatim
            for (int i = 0; i < frame; i++)
                keluar[i] = bit.ambilBertanda(bitIsi) << terbuang;
        } else if (tipe >= 8 && tipe <= 12) { // LPC tetap orde 0..4
            int orde = tipe - 8;
            for (int i = 0; i < orde; i++)
                keluar[i] = bit.ambilBertanda(bitIsi);
            int[] residual = residual(bit, frame, orde);
            for (int i = orde; i < frame; i++) {
                long ramal;
                switch (orde) {
                    case 0: ramal = 0; break;
                    case 1: ramal = keluar[i - 1]; break;
                    case 2: ramal = 2L * keluar[i - 1] - keluar[i - 2]; break;
                    case 3: ramal = 3L * keluar[i - 1]
                            - 3L * keluar[i - 2] + keluar[i - 3]; break;
                    default: ramal = 4L * keluar[i - 1]
                            - 6L * keluar[i - 2] + 4L * keluar[i - 3]
                            - keluar[i - 4]; break;
                }
                keluar[i] = (int) (ramal + residual[i - orde]);
            }
            for (int i = 0; i < frame; i++) keluar[i] <<= terbuang;
        } else if (tipe >= 32) {             // LPC penuh orde 1..32
            int orde = tipe - 31;
            for (int i = 0; i < orde; i++)
                keluar[i] = bit.ambilBertanda(bitIsi);
            int presisi = bit.ambil(4) + 1;
            if (presisi == 16)
                throw new IOException("FLAC presisi koefisien tidak sah");
            int geser = bit.ambilBertanda(5);
            int[] koef = new int[orde];
            for (int i = 0; i < orde; i++)
                koef[i] = bit.ambilBertanda(presisi);
            int[] residual = residual(bit, frame, orde);
            for (int i = orde; i < frame; i++) {
                long acc = 0;
                for (int j = 0; j < orde; j++)
                    acc += (long) koef[j] * keluar[i - 1 - j];
                keluar[i] = (int) ((acc >> geser) + residual[i - orde]);
            }
            for (int i = 0; i < frame; i++) keluar[i] <<= terbuang;
        } else {
            throw new IOException("FLAC tipe subbingkai " + tipe
                    + " tidak dikenal");
        }
    }

    /** Residual Rice (atau lolos) sesudah sampel pemanasan. */
    private static int[] residual(BacaBit bit, int frame, int orde)
            throws IOException {
        int metode = bit.ambil(2);
        if (metode > 1)
            throw new IOException("FLAC metode residual tidak dikenal");
        int bitParam = metode == 0 ? 4 : 5;
        int lolos = metode == 0 ? 15 : 31;
        int ordePartisi = bit.ambil(4);
        int partisi = 1 << ordePartisi;
        int[] hasil = new int[Math.max(0, frame - orde)];
        int tulis = 0;
        for (int p = 0; p < partisi; p++) {
            int jumlah = frame / partisi - (p == 0 ? orde : 0);
            int param = bit.ambil(bitParam);
            if (param == lolos) {
                int bitMentah = bit.ambil(5);
                for (int i = 0; i < jumlah; i++)
                    hasil[tulis++] = bitMentah == 0 ? 0
                            : bit.ambilBertanda(bitMentah);
            } else {
                for (int i = 0; i < jumlah; i++) {
                    long q = bit.ambilUnary();
                    long r = param == 0 ? 0 : bit.ambil(param);
                    long v = (q << param) | r;
                    hasil[tulis++] = (int) ((v & 1) != 0
                            ? -((v >> 1) + 1) : v >> 1);
                }
            }
        }
        return hasil;
    }
}
