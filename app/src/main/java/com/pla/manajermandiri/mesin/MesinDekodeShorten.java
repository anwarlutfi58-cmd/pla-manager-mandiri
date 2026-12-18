package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Dekoder Shorten (.shn) tulisan sendiri dari nol: aliran bit
 * MSB-dulu sesudah penanda ajkg, perintah DIFF0-DIFF3, QLPC,
 * ZERO, BLOCKSIZE, BITSHIFT, VERBATIM, QUIT, penaksir rerata
 * berjalan, dan semua tipe sampel 0-10 (termasuk mu-law/A-law
 * lossless AU1/AU2/AU3 dan lossy ULAW/ALAW). Laju sampel
 * diambil dari kepala WAV/AIFF yang tersimpan di VERBATIM,
 * karena aliran Shorten sendiri tidak menyimpannya.
 */
final class MesinDekodeShorten {
    private MesinDekodeShorten() {}

    static MesinDekodePcm.Hasil dekode(byte[] b, int mulai)
            throws IOException {
        if (!MesinDekodePcm.teks(b, mulai, "ajkg")
                || mulai + 5 > b.length)
            throw new IOException("Bukan berkas Shorten");
        int versi = b[mulai + 4] & 0xFF;
        if (versi > 3)
            throw new IOException("Shorten versi " + versi
                    + " tidak bisa didekode");
        PembacaBit bit = new PembacaBit(b, mulai + 5);
        int tipe, kanal, ukuranBlok, maksLpc, blokRerata, lewati;
        if (versi == 0) {
            tipe = bit.uvar(4);
            kanal = bit.uvar(0);
            ukuranBlok = 256;
            maksLpc = 0;
            blokRerata = 0;
            lewati = 0;
        } else {
            tipe = bit.ulong();
            kanal = bit.ulong();
            ukuranBlok = bit.ulong();
            maksLpc = bit.ulong();
            blokRerata = bit.ulong();
            lewati = bit.ulong();
        }
        if (tipe > 10 || kanal < 1 || kanal > 16
                || ukuranBlok < 1 || ukuranBlok > 65535
                || maksLpc > 256 || blokRerata > 1024 || lewati > 1_000_000)
            throw new IOException("Kepala Shorten tidak masuk akal: tipe "
                    + tipe + ", kanal " + kanal);
        ByteArrayOutputStream kepalaAsli = new ByteArrayOutputStream();
        for (int i = 0; i < lewati; i++) kepalaAsli.write(bit.uvar(7));
        int bungkus = Math.max(3, maksLpc);
        int tengah = tipe == 2 ? 128 : tipe == 4 || tipe == 6 ? 32768 : 0;
        List<List<Integer>> riwayat = new ArrayList<>();
        List<List<Integer>> rerata = new ArrayList<>();
        List<List<Float>> keluaran = new ArrayList<>();
        for (int c = 0; c < kanal; c++) {
            riwayat.add(new ArrayList<>());
            List<Integer> r = new ArrayList<>();
            for (int i = 0; i < blokRerata; i++) r.add(tengah);
            rerata.add(r);
            keluaran.add(new ArrayList<>());
        }
        int geserBit = 0;
        int kanalBerikut = 0;
        boolean sudahAudio = false;
        while (true) {
            int perintah = bit.uvar(2);
            if (perintah == 4) break; // QUIT
            if (perintah == 5) { // BLOCKSIZE
                ukuranBlok = versi == 0
                        ? bit.uvar(31 - Integer.numberOfLeadingZeros(
                                ukuranBlok))
                        : bit.ulong();
                if (ukuranBlok < 1 || ukuranBlok > 65535)
                    throw new IOException(
                            "Ukuran blok Shorten tidak masuk akal");
                continue;
            }
            if (perintah == 6) { // BITSHIFT
                geserBit = bit.uvar(2);
                if (geserBit > 32)
                    throw new IOException(
                            "Geser bit Shorten tidak masuk akal");
                continue;
            }
            if (perintah == 9) { // VERBATIM
                int panjang = bit.uvar(5);
                for (int i = 0; i < panjang; i++) {
                    int v = bit.uvar(8);
                    if (!sudahAudio) kepalaAsli.write(v);
                }
                continue;
            }
            if (perintah > 9)
                throw new IOException("Perintah Shorten " + perintah
                        + " tidak dikenal");
            sudahAudio = true;
            int c = kanalBerikut;
            kanalBerikut = (kanalBerikut + 1) % kanal;
            int taksiran = taksiranRerata(rerata.get(c), tengah,
                    versi, geserBit);
            int[] blok = new int[ukuranBlok];
            if (perintah == 8) { // ZERO
                // blok tetap nol semua
            } else {
                int energi = bit.uvar(3);
                int k = versi == 0 ? energi - 1 : energi;
                if (k > 30)
                    throw new IOException("Energi Shorten tidak masuk akal");
                int[] koef = null;
                if (perintah == 7) { // QLPC
                    int orde = bit.uvar(2);
                    if (orde > bungkus)
                        throw new IOException(
                                "Orde QLPC Shorten terlalu besar");
                    koef = new int[orde];
                    for (int i = 0; i < orde; i++) koef[i] = bit.svar(5);
                    // Keanehan program aslinya: rerata dikurangkan
                    // dari riwayat itu sendiri dan tidak dikembalikan.
                    List<Integer> h = riwayat.get(c);
                    for (int i = 1; i <= orde && i <= h.size(); i++)
                        h.set(h.size() - i, h.get(h.size() - i) - taksiran);
                }
                List<Integer> kerja = new ArrayList<>(riwayat.get(c));
                for (int i = 0; i < ukuranBlok; i++) {
                    int residu = bit.svar(k);
                    int ramal;
                    if (perintah == 0) {
                        ramal = taksiran;
                    } else if (perintah == 7) {
                        int jumlah = versi >= 2 ? 32 : 0;
                        for (int j = 0; j < koef.length; j++)
                            jumlah += koef[j] * belakang(kerja, j);
                        ramal = (jumlah >> 5) + taksiran;
                        // Nilai kerja tanpa rerata; blok ditambah
                        // rerata sesudahnya di bawah.
                        int nilaiKerja = residu + (jumlah >> 5);
                        blok[i] = nilaiKerja + taksiran;
                        kerja.add(nilaiKerja);
                        continue;
                    } else if (perintah == 1) {
                        ramal = belakang(kerja, 0);
                    } else if (perintah == 2) {
                        ramal = 2 * belakang(kerja, 0)
                                - belakang(kerja, 1);
                    } else {
                        ramal = 3 * (belakang(kerja, 0)
                                - belakang(kerja, 1))
                                + belakang(kerja, 2);
                    }
                    blok[i] = residu + ramal;
                    kerja.add(blok[i]);
                }
            }
            // Simpan rerata blok (sebelum geser bit) dan riwayat.
            if (blokRerata > 0) {
                long jumlah = 0;
                for (int v : blok) jumlah += v;
                int tersimpan;
                if (versi >= 2) {
                    tersimpan = (int) bagiPotong(
                            jumlah + ukuranBlok / 2, ukuranBlok);
                    tersimpan = geserBit >= 32 ? 0
                            : tersimpan << geserBit;
                } else {
                    tersimpan = (int) bagiPotong(jumlah, ukuranBlok);
                }
                List<Integer> r = rerata.get(c);
                r.remove(0);
                r.add(tersimpan);
            }
            List<Integer> h = riwayat.get(c);
            if (ukuranBlok >= bungkus) {
                h.clear();
                for (int i = ukuranBlok - bungkus; i < ukuranBlok; i++)
                    h.add(blok[i]);
            } else {
                for (int v : blok) h.add(v);
                while (h.size() > bungkus) h.remove(0);
            }
            for (int v : blok)
                keluaran.get(c).add(keFloat(v, tipe, geserBit));
        }
        int frame = keluaran.get(0).size();
        for (int c = 1; c < kanal; c++)
            if (keluaran.get(c).size() != frame)
                throw new IOException(
                        "Blok Shorten antar kanal tidak sejajar");
        if (frame == 0) throw new IOException("Shorten tanpa sampel");
        int fs = lajuDariKepala(kepalaAsli.toByteArray());
        if (fs <= 0)
            throw new IOException("Laju sampel Shorten tidak ada di "
                    + "kepala WAV/AIFF tersimpan, jadi tidak bisa diputar");
        float[] antar = new float[frame * kanal];
        for (int c = 0; c < kanal; c++)
            for (int i = 0; i < frame; i++)
                antar[i * kanal + c] = keluaran.get(c).get(i);
        return MesinDekodePcm.hasilStereo(antar, kanal, fs,
                "Shorten tipe " + tipe, 0);
    }

    private static int belakang(List<Integer> kerja, int j) {
        int idx = kerja.size() - 1 - j;
        return idx >= 0 ? kerja.get(idx) : 0;
    }

    private static long bagiPotong(long a, long b) {
        return a / b; // Java memotong ke nol, sama seperti C
    }

    private static int taksiranRerata(List<Integer> rerata, int tengah,
                                      int versi, int geserBit) {
        if (rerata.isEmpty()) return tengah;
        long jumlah = 0;
        for (int v : rerata) jumlah += v;
        int n = rerata.size();
        if (versi >= 2) {
            int taksiran = (int) bagiPotong(jumlah + n / 2, n);
            return geserBit >= 32 ? (taksiran < 0 ? -1 : 0)
                    : taksiran >> geserBit;
        }
        return (int) bagiPotong(jumlah, n);
    }

    private static float keFloat(int v, int tipe, int geserBit) {
        switch (tipe) {
            case 0: case 8: // AU1/AU2 mu-law lossless
                return MesinDekodePcm.dekodeMulaw(
                        byteMuLaw(v, tipe, geserBit)) / 32768f;
            case 1: // S8
                return jepit(v, geserBit) / 128f;
            case 2: // U8
                return (jepit(v, geserBit) - 128) / 128f;
            case 3: case 5: // S16
                return jepit(v, geserBit) / 32768f;
            case 4: case 6: // U16
                return (jepit(v, geserBit) - 32768) / 32768f;
            case 7: case 10: // ULAW/ALAW lossy: linear dibagi 8
                return Math.max(-32768, Math.min(32767,
                        jepit(v, geserBit) * 8)) / 32768f;
            case 9: { // AU3 A-law lossless
                int nilai = jepit(v, geserBit);
                int b = nilai < 0 ? (127 - nilai) ^ 0xD5
                        : (nilai + 128) ^ 0x55;
                return MesinDekodePcm.dekodeAlaw(b & 0xFF) / 32768f;
            }
            default:
                return 0;
        }
    }

    private static int jepit(int v, int geserBit) {
        return geserBit >= 32 ? 0 : v << geserBit;
    }

    // Tabel mu-law AU1/AU2 dibangun menurut aturan formatnya:
    // maxshift tiap byte, penomoran inward, kebalikannya outward.
    private static int[][] tabelMuLaw;

    private static int byteMuLaw(int v, int tipe, int geserBit) {
        if (tabelMuLaw == null) tabelMuLaw = bangunTabelMuLaw();
        int s = Math.min(12, geserBit);
        if (tipe == 8) { // AU2
            if (v == -1) return 0x7F;
            if (v < 0) return tabelMuLaw[s][Math.max(0, v + 129)];
        }
        int idx = Math.max(0, Math.min(255, v + 128));
        return tabelMuLaw[s][idx];
    }

    private static int[][] bangunTabelMuLaw() {
        int[] maksGeser = new int[256];
        for (int s = 0; s <= 12; s++) {
            int langkah = 1 << (s + 3);
            for (int linear = -32768; linear <= 32767;
                 linear += langkah) {
                int b = kodeMuLaw(linear);
                if (s > maksGeser[b]) maksGeser[b] = s;
            }
        }
        int[][] outward = new int[13][256];
        for (int s = 0; s <= 12; s++) {
            int[] inward = new int[256];
            int nomor = 0;
            for (int b = 255; b >= 128; b--)
                if (maksGeser[b] >= s) inward[b] = nomor++;
            for (int b = 255; b >= 128; b--)
                if (maksGeser[b] < s) inward[b] = nomor++;
            nomor = -1;
            for (int b = 126; b >= 0; b--)
                if (maksGeser[b] >= s) inward[b] = nomor--;
            inward[127] = nomor--;
            for (int b = 126; b >= 0; b--)
                if (maksGeser[b] < s) inward[b] = nomor--;
            for (int b = 0; b < 256; b++) {
                int idx = inward[b] + 128;
                if (idx >= 0 && idx < 256) outward[s][idx] = b;
            }
        }
        return outward;
    }

    /** Encoder mu-law G.711 baku (bias 0x84, jepit 32635). */
    private static int kodeMuLaw(int linear) {
        int tanda = linear < 0 ? 0x80 : 0;
        int v = Math.min(32635, Math.abs(linear)) + 0x84;
        int eksponen = 7;
        for (int mask = 0x4000; (v & mask) == 0 && eksponen > 0;
             mask >>= 1) eksponen--;
        int mantissa = (v >> (eksponen + 3)) & 0xF;
        return ~(tanda | (eksponen << 4) | mantissa) & 0xFF;
    }

    /** Laju sampel dari kepala WAV (fmt) atau AIFF (COMM) tersimpan. */
    private static int lajuDariKepala(byte[] k) {
        for (int i = 0; i + 8 <= k.length; i++) {
            if (MesinDekodePcm.teks(k, i, "fmt ")
                    && i + 16 <= k.length) {
                int fs = MesinDekodePcm.le32(k, i + 12);
                if (fs > 0) return fs;
            }
            if (MesinDekodePcm.teks(k, i, "COMM")
                    && i + 18 <= k.length) {
                // Laju AIFF: float 80-bit; ambil eksponen+mantissa.
                int eksponen = MesinDekodePcm.be16(k, i + 16) - 16383;
                long mantissa = MesinDekodePcm.be64(k, i + 18);
                if (eksponen < 0 || eksponen > 31) continue;
                return (int) (mantissa >>> (63 - eksponen));
            }
        }
        return 0;
    }

    /** Pembaca bit MSB-dulu dengan kode angka Shorten. */
    private static final class PembacaBit {
        private final byte[] b;
        private int posisi; // bit, dari awal aliran

        PembacaBit(byte[] b, int mulaiByte) {
            this.b = b;
            this.posisi = mulaiByte * 8;
        }

        private int bit() throws IOException {
            if (posisi / 8 >= b.length)
                throw new IOException("Aliran Shorten terpotong");
            int v = (b[posisi / 8] >> (7 - posisi % 8)) & 1;
            posisi++;
            return v;
        }

        private int bit(int jumlah) throws IOException {
            int v = 0;
            for (int i = 0; i < jumlah; i++) v = (v << 1) | bit();
            return v;
        }

        int uvar(int k) throws IOException {
            int q = 0;
            while (bit() == 0) {
                if (++q > 64)
                    throw new IOException("Aliran Shorten rusak (uvar)");
            }
            if (q > 31)
                throw new IOException("Aliran Shorten rusak (uvar besar)");
            return (q << k) + (k == 0 ? 0 : bit(k));
        }

        int svar(int k) throws IOException {
            int u = uvar(k + 1);
            return (u & 1) != 0 ? -1 - (u >> 1) : u >> 1;
        }

        int ulong() throws IOException {
            int n = uvar(2);
            if (n > 31)
                throw new IOException("Aliran Shorten rusak (ulong)");
            return uvar(n);
        }
    }
}
