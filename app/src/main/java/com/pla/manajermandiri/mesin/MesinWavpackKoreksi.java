package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Blok koreksi WavPack (.wvc) dan keadaan noise shaping
 * hibrida. Tiap blok audio berkas utama .wv mempunyai satu
 * blok pasangan di .wvc; CRC blok pasangan adalah CRC sampel
 * lossless, dan sub-bloknya aliran koreksi 0x0B (plus WVX
 * 0x0C/0x2C untuk float/integer lebar hibrida).
 */
final class MesinWavpackKoreksi {
    byte[] aliran;
    int aliranMulai, aliranPanjang;
    byte[] wvx;
    int wvxMulai, wvxPanjang;
    boolean wvxBaru;
    byte[] shaping;
    int shapingMulai, shapingPanjang;
    int crc, sampel, flags;

    /** Urai semua blok audio .wvc menurut urutannya. */
    static List<MesinWavpackKoreksi> urai(byte[] b)
            throws IOException {
        List<MesinWavpackKoreksi> hasil = new ArrayList<>();
        if (b == null) return hasil;
        int pos = 0;
        // Tag di depan dilewati dengan mencari tanda blok pertama.
        while (pos + 32 <= b.length
                && !MesinDekodePcm.teks(b, pos, "wvpk")) pos++;
        while (pos + 32 <= b.length
                && MesinDekodePcm.teks(b, pos, "wvpk")) {
            long ukuran = MesinDekodePcm.le32u(b, pos + 4);
            long akhir = pos + 8 + ukuran;
            if (ukuran < 24 || akhir > b.length)
                throw new IOException("Blok koreksi WavPack (.wvc) "
                        + "terpotong");
            int sampel = (int) MesinDekodePcm.le32u(b, pos + 20);
            if (sampel > 0) {
                MesinWavpackKoreksi k = new MesinWavpackKoreksi();
                k.sampel = sampel;
                k.flags = MesinDekodePcm.le32(b, pos + 24);
                k.crc = MesinDekodePcm.le32(b, pos + 28);
                int p = pos + 32;
                while (p + 2 <= akhir) {
                    int idByte = b[p] & 0xFF;
                    int id = idByte & 0x3F;
                    boolean ganjil = (idByte & 0x40) != 0;
                    boolean besar = (idByte & 0x80) != 0;
                    int kepala = besar ? 4 : 2;
                    if (p + kepala > akhir) break;
                    int kata = besar
                            ? (b[p + 1] & 0xFF)
                                    | ((b[p + 2] & 0xFF) << 8)
                                    | ((b[p + 3] & 0xFF) << 16)
                            : b[p + 1] & 0xFF;
                    int panjang = kata * 2 - (ganjil ? 1 : 0);
                    int isi = p + kepala;
                    if (panjang < 0 || isi + panjang > akhir)
                        throw new IOException("Sub-blok koreksi "
                                + "WavPack (.wvc) terpotong");
                    if (id == 0x07) {
                        k.shaping = b;
                        k.shapingMulai = isi;
                        k.shapingPanjang = panjang;
                    } else if (id == 0x0B) {
                        k.aliran = b;
                        k.aliranMulai = isi;
                        k.aliranPanjang = panjang;
                    } else if (id == 0x0C || id == 0x2C) {
                        k.wvx = b;
                        k.wvxMulai = isi;
                        k.wvxPanjang = panjang;
                        k.wvxBaru = id == 0x2C;
                    }
                    p = isi + kata * 2;
                }
                if (k.aliran == null)
                    throw new IOException("Blok koreksi WavPack "
                            + "(.wvc) tanpa aliran koreksi");
                hasil.add(k);
            }
            pos = (int) akhir;
        }
        if (hasil.isEmpty())
            throw new IOException("Berkas koreksi WavPack (.wvc) "
                    + "tidak berisi blok koreksi");
        return hasil;
    }

    /**
     * Keadaan noise shaping satu blok: galat awal, akumulator
     * bobot, dan delta bobot per kanal dari sub-blok 0x07.
     * Bentuk 2 byte: dua byte bertanda menjadi bobot.
     */
    static final class Shaping {
        private final int[] galat;
        private final int[] akumulator;
        private final int[] delta;
        private final boolean baru;

        Shaping(byte[] b, int mulai, int panjang, int kanal,
                boolean baru, int[] galatAwal) throws IOException {
            this.baru = baru;
            galat = new int[kanal];
            akumulator = new int[kanal];
            delta = new int[kanal];
            if (galatAwal != null)
                System.arraycopy(galatAwal, 0, galat, 0,
                        Math.min(kanal, galatAwal.length));
            if (b == null || panjang == 0) return;
            if (panjang == 2) {
                for (int c = 0; c < kanal; c++) {
                    int v = b[mulai + Math.min(c, 1)];
                    int w = v * 8;
                    if (w > 0) w += (w + 64) >> 7;
                    akumulator[c] = w << 16;
                }
                return;
            }
            if (panjang != kanal * 4 && panjang != kanal * 6)
                throw new IOException("Sub-blok noise shaping "
                        + "WavPack rusak");
            for (int c = 0; c < kanal; c++) {
                galat[c] = MesinEntropiWavpack.exp2s(
                        (short) MesinDekodePcm.le16(
                                b, mulai + c * 4));
                akumulator[c] = MesinEntropiWavpack.exp2s(
                        (short) MesinDekodePcm.le16(
                                b, mulai + c * 4 + 2));
            }
            if (panjang == kanal * 6)
                for (int c = 0; c < kanal; c++)
                    delta[c] = MesinEntropiWavpack.exp2s(
                            (short) MesinDekodePcm.le16(
                                    b, mulai + kanal * 4 + c * 2));
        }

        /**
         * Batalkan shaping satu sampel: terkoreksi adalah
         * lossy+koreksi, koreksi selisih keduanya.
         */
        int terapkan(int c, int terkoreksi, int koreksi) {
            akumulator[c] += delta[c];
            int w = akumulator[c] >> 16;
            int temp = -MesinWavpackPass.terapkanBobot(w, galat[c]);
            if (baru && w < 0 && temp != 0) {
                if (temp == galat[c])
                    temp += temp > 0 ? -1 : 1;
                galat[c] = temp - koreksi;
            } else {
                galat[c] = -koreksi;
            }
            return terkoreksi - temp;
        }
    }
}
