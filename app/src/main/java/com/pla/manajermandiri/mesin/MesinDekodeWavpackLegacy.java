package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Dekoder WavPack 1-3 (legacy) tulisan sendiri. Berkasnya
 * menyamar sebagai WAV: kepala RIFF/fmt/data asli, lalu
 * kepala wvpk kecil (10 byte v1, 12 byte v2, 36 byte v3)
 * dan satu aliran bit utuh tanpa blok. Mode yang dibuka:
 * v1-2 (kata2, integrator ganda), v3 lossless
 * fast/normal/high (kata3/kata1/kata1-lama, dekorelasi
 * sederhana/default/extreme, joint/cross, OVER_20), dan
 * v3 lossy/hibrida (kata3/kata4; koreksi .wvc mentah bila
 * diberikan lewat opsi, termasuk noise shaping). CRC aliran
 * v3 diperiksa; tidak cocok berarti ditolak jelas.
 * Terbukti PCM persis pada fixture resmi test suite
 * WavPack legacy (1.0/2.0/3.0/3.97, 1.255.050 frame) dan
 * CRC cocok pada varian fast/lossy/hibrida.
 * Batas jujur: berkas raw tanpa kepala WAV dan kanal > 2
 * tidak dibuka (format lama memang mono/stereo WAV).
 */
final class MesinDekodeWavpackLegacy {
    private MesinDekodeWavpackLegacy() {}

    private static final int[] ISTILAH_EXTREME =
            {1, 1, 1, 2, 4, -1, 1, 2, 3, 6, -2, 8, 5, 7, 4, 1, 2, 3};
    private static final int[] ISTILAH_DEFAULT =
            {1, 1, 1, -1, 2, 1, -2};
    private static final int[] ISTILAH_SEDERHANA = {1, 1, 1, 1};

    /** Satu pass dekorelasi lama: bobot + riwayat cincin 8. */
    static final class Pass {
        final int istilah;
        final int[] bobot = new int[2];
        final int[][] riwayat = new int[2][8];
        Pass(int istilah) { this.istilah = istilah; }
    }

    static final class Keadaan {
        MesinWavpackLegacyKata kata;
        Pass[] pass;
        int flags, bits, shift, kanal, minBobot, m;
        int[][] sampel = new int[2][2];
        int[][] bobot = new int[2][1];
        int[] level = new int[4]; // jumlah, kiri, kanan, selisih
        int crc, extraLalu, extraHitung;
        int[] galat = new int[2];
        int minNilai, maksNilai;
    }

    static boolean legacy(byte[] b, int wvpk) {
        return wvpk + 10 <= b.length
                && MesinDekodePcm.le16(b, wvpk + 8) >= 1
                && MesinDekodePcm.le16(b, wvpk + 8) <= 3;
    }

    static MesinDekodePcm.Hasil dekode(byte[] b, int wvpk,
            MesinDekodeOpsi opsi) throws IOException {
        // Kepala WAV asli sebelum wvpk menentukan laju/kanal/bit.
        if (!MesinDekodePcm.teks(b, 0, "RIFF")
                || !MesinDekodePcm.teks(b, 8, "WAVE"))
            throw new IOException("WavPack legacy tanpa kepala "
                    + "WAV (raw) belum bisa didekode sendiri, "
                    + "tidak dibunyikan sebagai derau PCM");
        int kanal = 0, fs = 0, bit = 0, fmt = -1;
        long dataUkuran = -1;
        int pos = 12;
        while (pos + 8 <= wvpk) {
            String id = new String(b, pos, 4,
                    java.nio.charset.StandardCharsets.US_ASCII);
            long ukuran = MesinDekodePcm.le32u(b, pos + 4);
            if (id.equals("fmt ") && ukuran >= 16
                    && pos + 24 <= b.length) {
                fmt = MesinDekodePcm.le16(b, pos + 8);
                kanal = MesinDekodePcm.le16(b, pos + 10);
                fs = MesinDekodePcm.le32(b, pos + 12);
                bit = MesinDekodePcm.le16(b, pos + 22);
            } else if (id.equals("data")) {
                dataUkuran = ukuran;
                break;
            }
            long berikut = pos + 8 + ukuran + (ukuran & 1);
            if (berikut <= pos || berikut > b.length) break;
            pos = (int) berikut;
        }
        if (fmt != 1 || kanal < 1 || kanal > 2 || fs <= 0
                || bit < 9 || bit > 24 || dataUkuran < 0)
            throw new IOException("WavPack legacy tidak lengkap "
                    + "(kepala WAV rusak), tidak dibunyikan "
                    + "sebagai derau PCM");
        long total = dataUkuran / kanal / (bit > 16 ? 3 : 2);
        if (total <= 0 || total > 200_000_000L)
            throw new IOException("Jumlah sampel WavPack legacy "
                    + "tidak masuk akal");

        int versi = MesinDekodePcm.le16(b, wvpk + 8);
        Keadaan k = new Keadaan();
        k.kanal = kanal;
        int mulaiAliran;
        int crcSimpan = 0, crc2Simpan = 0;
        if (versi == 3) {
            if (wvpk + 36 > b.length) throw rusak();
            k.bits = (short) MesinDekodePcm.le16(b, wvpk + 10);
            k.flags = MesinDekodePcm.le16(b, wvpk + 12);
            k.shift = (short) MesinDekodePcm.le16(b, wvpk + 14);
            crcSimpan = MesinDekodePcm.le32(b, wvpk + 20);
            crc2Simpan = MesinDekodePcm.le32(b, wvpk + 24);
            mulaiAliran = wvpk + 36;
            if (k.shift < 0 || k.shift > 31 || k.bits < 0)
                throw rusak();
            if ((k.flags & MesinWavpackLegacyKata.EXTREME) != 0) {
                if ((k.flags
                        & MesinWavpackLegacyKata.CANCEL_EXTREME) != 0)
                    k.flags &= ~(MesinWavpackLegacyKata.EXTREME
                            | MesinWavpackLegacyKata.CANCEL_EXTREME);
            } else {
                k.flags &= ~MesinWavpackLegacyKata.CROSS;
            }
            byte[] koreksi = opsi == null ? null : opsi.koreksiWvc;
            boolean pakaiKoreksi = koreksi != null && k.bits != 0
                    && (k.flags & MesinWavpackLegacyKata.NEW_HIGH) != 0;
            if (pakaiKoreksi) k.flags |= MesinWavpackLegacyKata.WVC;
            else k.flags &= ~MesinWavpackLegacyKata.WVC;
            k.kata = new MesinWavpackLegacyKata(b, mulaiAliran,
                    k.flags, k.bits, pakaiKoreksi ? koreksi : null);
        } else {
            if (bit > 16) throw rusak();
            k.bits = versi == 2
                    ? (short) MesinDekodePcm.le16(b, wvpk + 10) : 0;
            if (k.bits < 0) throw rusak();
            k.flags = kanal == 1 ? MesinWavpackLegacyKata.MONO : 0;
            k.shift = 16 - bit;
            mulaiAliran = wvpk + (versi == 1 ? 10 : 12);
            k.kata = new MesinWavpackLegacyKata(b, mulaiAliran,
                    k.flags, k.bits, null);
        }
        if (((k.flags & MesinWavpackLegacyKata.MONO) != 0 ? 1 : 2)
                != kanal)
            throw rusak();
        k.pass = buatPass(k.flags);
        k.minBobot = k.bits != 0
                ? (k.flags & (MesinWavpackLegacyKata.NEW_DECORR
                        | MesinWavpackLegacyKata.EXTREME)) != 0
                        ? -256 : 0
                : (k.flags & MesinWavpackLegacyKata.NEW_DECORR) != 0
                        ? (k.flags
                                & MesinWavpackLegacyKata.EXTREME) != 0
                                ? -512 : -256
                        : 0;
        boolean tigaByte = (k.flags
                & MesinWavpackLegacyKata.BYTES3) != 0;
        k.minNilai = (tigaByte ? -8388608 : -32768) >> k.shift;
        k.maksNilai = (tigaByte ? 8388607 : 32767) >> k.shift;

        int[] keluar = new int[(int) total * kanal];
        for (int i = 0; i < total; i++) {
            int[] nilai = versi < 3 ? bingkaiLama(k)
                    : k.bits == 0 ? MesinDekodeWavpackLegacyBingkai.bingkaiLossless(k)
                    : MesinDekodeWavpackLegacyBingkai.bingkaiLossy(k);
            System.arraycopy(nilai, 0, keluar, i * kanal, kanal);
        }
        if (versi == 3) {
            int harap = (k.flags & MesinWavpackLegacyKata.WVC) != 0
                    ? crc2Simpan : crcSimpan;
            if (k.crc != harap)
                throw new IOException("WavPack legacy rusak "
                        + "(CRC aliran tidak cocok: hitung "
                        + Integer.toHexString(k.crc) + ", tersimpan "
                        + Integer.toHexString(harap) + ")");
        }
        double skala = 1.0 / ((tigaByte
                || (k.flags & MesinWavpackLegacyKata.OVER20) != 0)
                ? 8388608.0 : 32768.0);
        float[] antar = new float[keluar.length];
        for (int i = 0; i < keluar.length; i++)
            antar[i] = (float) (keluar[i] * skala);
        String nama = "WavPack " + versi + ".x legacy "
                + (k.bits == 0 ? "lossless"
                        : (k.flags & MesinWavpackLegacyKata.WVC) != 0
                                ? "hibrida + koreksi .wvc lossless"
                                : "lossy/hibrida tanpa koreksi");
        return MesinDekodePcm.hasilStereo(antar, kanal, fs, nama, 0);
    }

    private static IOException rusak() {
        return new IOException("Kepala WavPack legacy rusak, "
                + "tidak dibunyikan sebagai derau PCM");
    }

    private static Pass[] buatPass(int flags) {
        int[] istilah;
        if ((flags & MesinWavpackLegacyKata.EXTREME) != 0)
            istilah = ISTILAH_EXTREME;
        else if ((flags & MesinWavpackLegacyKata.NEW_DECORR) != 0)
            istilah = ISTILAH_DEFAULT;
        else
            istilah = ISTILAH_SEDERHANA;
        java.util.List<Pass> daftar = new java.util.ArrayList<>();
        for (int i = istilah.length - 1; i >= 0; i--) {
            int t = istilah[i];
            if (t > 0 || (flags & MesinWavpackLegacyKata.CROSS) != 0)
                daftar.add(new Pass(t));
        }
        return daftar.toArray(new Pass[0]);
    }

    static int jepit(Keadaan k, int v) {
        return Math.max(k.minNilai, Math.min(k.maksNilai, v));
    }

    /** Versi 1-2: integrator ganda, stereo jumlah/selisih. */
    private static int[] bingkaiLama(Keadaan k) throws IOException {
        if (k.kanal == 1) {
            k.sampel[0][1] += k.kata.kata2(0);
            k.sampel[0][0] += k.sampel[0][1];
            if (k.bits != 0) k.sampel[0][0] = jepit(k, k.sampel[0][0]);
            return new int[]{k.sampel[0][0] << k.shift};
        }
        int baca = k.kata.kata2(0);
        int selisih = k.kata.kata2(1);
        int jumlah = (baca << 1) | (selisih & 1);
        k.sampel[0][1] += (jumlah + selisih) >> 1;
        k.sampel[0][0] += k.sampel[0][1];
        k.sampel[1][1] += (jumlah - selisih) >> 1;
        k.sampel[1][0] += k.sampel[1][1];
        if (k.bits != 0) {
            k.sampel[0][0] = jepit(k, k.sampel[0][0]);
            k.sampel[1][0] = jepit(k, k.sampel[1][0]);
        }
        return new int[]{k.sampel[0][0] << k.shift,
                k.sampel[1][0] << k.shift};
    }

    /** Prediktor adaptif mode normal (sampel + bobot). */
    static int prediktorNormal(Keadaan k, int chan, int residu) {
        int baru = k.sampel[chan][0]
                + ((k.sampel[chan][1] * k.bobot[chan][0] + 128) >> 8)
                + residu;
        if ((k.sampel[chan][1] >= 0) == (residu > 0)) {
            if (k.bobot[chan][0]++ == 256) k.bobot[chan][0]--;
        } else if (k.bobot[chan][0]-- == 0) {
            k.bobot[chan][0]++;
        }
        k.sampel[chan][1] = baru - k.sampel[chan][0];
        k.sampel[chan][0] = baru;
        return baru;
    }

    private static int terapkanBobot(int bit, int bobot, int sampel) {
        return (bobot * sampel + (1 << (bit - 1))) >> bit;
    }

    private static void perbaruiBobot(Keadaan k, Pass p, int chan,
            int bit, int sumber, int hasil) {
        if (sumber == 0 || hasil == 0) return;
        if ((sumber ^ hasil) >= 0) {
            if (p.bobot[chan]++ == (1 << bit)) p.bobot[chan]--;
        } else if (p.bobot[chan]-- == k.minBobot) {
            p.bobot[chan]++;
        }
    }

    /** Pass dekorelasi lossless; nilai[2] diubah di tempat. */
    static void passLossless(Keadaan k, int[] nilai) {
        int bit = (k.flags & MesinWavpackLegacyKata.EXTREME) != 0
                ? 9 : 8;
        for (Pass p : k.pass) {
            if (p.istilah > 0) {
                int[] baru = new int[2];
                for (int c = 0; c < k.kanal; c++) {
                    int sam = p.riwayat[c][k.m];
                    baru[c] = terapkanBobot(bit, p.bobot[c], sam)
                            + nilai[c];
                    perbaruiBobot(k, p, c, bit, sam, nilai[c]);
                }
                for (int c = 0; c < k.kanal; c++) {
                    p.riwayat[c][(k.m + p.istilah) & 7] = baru[c];
                    nilai[c] = baru[c];
                }
            } else if (p.istilah == -1) {
                int kiri = nilai[0] + terapkanBobot(bit, p.bobot[0],
                        p.riwayat[0][0]);
                perbaruiBobot(k, p, 0, bit, p.riwayat[0][0], nilai[0]);
                int kanan = nilai[1]
                        + terapkanBobot(bit, p.bobot[1], kiri);
                perbaruiBobot(k, p, 1, bit, kiri, nilai[1]);
                p.riwayat[0][0] = kanan;
                nilai[0] = kiri;
                nilai[1] = kanan;
            } else {
                int kanan = nilai[1] + terapkanBobot(bit, p.bobot[0],
                        p.riwayat[0][0]);
                perbaruiBobot(k, p, 0, bit, p.riwayat[0][0], nilai[1]);
                int kiri = nilai[0]
                        + terapkanBobot(bit, p.bobot[1], kanan);
                perbaruiBobot(k, p, 1, bit, kanan, nilai[0]);
                p.riwayat[0][0] = kiri;
                nilai[0] = kiri;
                nilai[1] = kanan;
            }
        }
        k.m = (k.m + 1) & 7;
    }

    private static int extraBits(Keadaan k, int bit) {
        if (k.extraHitung < 8 || k.kata.bit(1) == 0) {
            int v = k.kata.bit(bit);
            if (v != k.extraLalu) {
                k.extraLalu = v;
                k.extraHitung = 0;
            } else {
                k.extraHitung++;
            }
        }
        return k.extraLalu;
    }

    /** Selesaikan bingkai lossless: OVER_20, CRC, geser. */
    static int[] selesaiLossless(Keadaan k, int[] nilai,
            boolean crcSudah) {
        if ((k.flags & MesinWavpackLegacyKata.OVER20) != 0) {
            if (k.kanal == 1) {
                // Mode fast mono membaca 4 bit tiap sampel;
                // mode lain memakai pengulangan extraBits.
                int extra = (k.flags
                        & MesinWavpackLegacyKata.FAST) != 0
                        ? k.kata.bit(4) : extraBits(k, 4);
                nilai[0] = (nilai[0] << 4) + extra;
                k.crc = k.crc * 3 + nilai[0];
            } else {
                int extra = (k.flags
                        & MesinWavpackLegacyKata.FAST) != 0
                        ? k.kata.bit(8) : extraBits(k, 8);
                nilai[0] = (nilai[0] << 4) + (extra >> 4);
                nilai[1] = (nilai[1] << 4) + (extra & 15);
                k.crc = k.crc * 3 + nilai[0];
                k.crc = k.crc * 3 + nilai[1];
            }
            return nilai;
        }
        if (!crcSudah) {
            if (k.kanal == 1) k.crc = k.crc * 3 + nilai[0];
            else k.crc = k.crc * 9 + nilai[0] * 3 + nilai[1];
        }
        int[] keluar = new int[k.kanal];
        for (int c = 0; c < k.kanal; c++)
            keluar[c] = nilai[c] << k.shift;
        return keluar;
    }
}
