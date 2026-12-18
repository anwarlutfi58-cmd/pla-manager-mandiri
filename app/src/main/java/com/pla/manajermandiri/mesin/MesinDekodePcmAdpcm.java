package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;

/**
 * ADPCM WAV tulisan sendiri (IMA dan Microsoft), dipisah dari
 * MesinDekodePcm supaya berkas tetap pendek; perilaku sama persis.
 */
final class MesinDekodePcmAdpcm {
    private MesinDekodePcmAdpcm() {}

    // ===== ADPCM =====

    private static final int[] TABEL_INDEKS_IMA = {
            -1, -1, -1, -1, 2, 4, 6, 8, -1, -1, -1, -1, 2, 4, 6, 8};
    private static final int[] TABEL_LANGKAH_IMA = {
            7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31,
            34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118,
            130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371,
            408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166,
            1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024,
            3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845,
            8630, 9493, 10442, 11487, 12635, 13899, 15289, 16818, 18500,
            20350, 22385, 24623, 27086, 29794, 32767};

    /** Satu langkah IMA ADPCM; keadaan [prediktor, indeks] diubah. */
    static int langkahIma(int[] keadaan, int nibble) {
        int langkah = TABEL_LANGKAH_IMA[keadaan[1]];
        int beda = langkah >> 3;
        if ((nibble & 4) != 0) beda += langkah;
        if ((nibble & 2) != 0) beda += langkah >> 1;
        if ((nibble & 1) != 0) beda += langkah >> 2;
        int nilai = keadaan[0] + ((nibble & 8) != 0 ? -beda : beda);
        nilai = Math.max(-32768, Math.min(32767, nilai));
        keadaan[0] = nilai;
        keadaan[1] = Math.max(0, Math.min(88,
                keadaan[1] + TABEL_INDEKS_IMA[nibble]));
        return nilai;
    }

    /**
     * IMA ADPCM gaya WAV: tiap blok diawali kepala 4 byte per kanal
     * (prediktor s16, indeks u8, cadangan), lalu nibble berkelompok
     * 8 sampel per kanal bergantian (4 byte per kelompok).
     */
    static float[] dekodeImaWav(byte[] b, int mulai, int panjang, int kanal,
                                int blockAlign, int sampelPerBlok)
            throws IOException {
        if (blockAlign <= 0) blockAlign = 256 * kanal;
        if (sampelPerBlok <= 0)
            sampelPerBlok = (blockAlign - 4 * kanal) * 2 / kanal + 1;
        int blok = panjang / blockAlign;
        int sisa = panjang % blockAlign;
        int totalFrame = blok * sampelPerBlok;
        // Blok terakhir boleh pendek: hitung sampelnya dari sisa byte.
        int frameSisa = 0;
        if (sisa > 4 * kanal)
            frameSisa = Math.min(sampelPerBlok,
                    (sisa - 4 * kanal) * 2 / kanal + 1);
        totalFrame += frameSisa;
        float[] out = new float[totalFrame * kanal];
        int frameTulis = 0;
        for (int bl = 0; bl <= blok; bl++) {
            int dasar = mulai + bl * blockAlign;
            int frameBlok = bl < blok ? sampelPerBlok : frameSisa;
            if (frameBlok <= 0) break;
            if (dasar + 4 * kanal > mulai + panjang) break;
            int[][] keadaan = new int[kanal][2];
            for (int c = 0; c < kanal; c++) {
                keadaan[c][0] = (short) MesinDekodePcm.le16(b, dasar + c * 4);
                keadaan[c][1] = Math.min(88, b[dasar + c * 4 + 2] & 0xFF);
                out[frameTulis * kanal + c] = keadaan[c][0] / 32768f;
            }
            frameTulis++;
            int p = dasar + 4 * kanal;
            int akhirBlok = Math.min(dasar + blockAlign, mulai + panjang);
            int frameKe = 1;
            while (frameKe < frameBlok && p < akhirBlok) {
                for (int c = 0; c < kanal && frameKe < frameBlok; c++) {
                    // Kelompok 8 nibble = 4 byte untuk kanal ini.
                    for (int n = 0; n < 8 && frameKe + n < frameBlok; n++) {
                        int bytePos = p + c * 4 + n / 2;
                        if (bytePos >= akhirBlok) break;
                        int nib = (n % 2 == 0) ? b[bytePos] & 0xF
                                : (b[bytePos] >> 4) & 0xF;
                        out[(frameTulis + n) * kanal + c] =
                                langkahIma(keadaan[c], nib) / 32768f;
                    }
                }
                p += 4 * kanal;
                frameKe += 8;
                frameTulis += Math.min(8, frameBlok - (frameKe - 8));
            }
            // frameTulis sudah maju frameBlok-1 sesudah kepala;
            // samakan ke batas blok berikutnya.
            frameTulis = (bl + 1) * sampelPerBlok;
            if (bl == blok) frameTulis = totalFrame;
        }
        return out;
    }

    /** MS ADPCM: koefisien baku bila fmt tidak membawanya. */
    private static final int[] KOEF_MS_BAKU = {
            256, 0, 512, -256, 0, 0, 192, 64, 240, 0, 460, -208, 392, -232};

    static float[] dekodeMsAdpcm(byte[] b, int mulai, int panjang, int kanal,
                                 int blockAlign, int sampelPerBlok,
                                 int[] koef) throws IOException {
        if (blockAlign <= 0) blockAlign = 256 * kanal;
        if (sampelPerBlok <= 0)
            sampelPerBlok = (blockAlign - 7 * kanal) * 2 / kanal + 2;
        if (koef == null || koef.length < 14) koef = KOEF_MS_BAKU;
        int[] tabelAdaptasi = {230, 230, 230, 230, 307, 409, 512, 614,
                768, 614, 512, 409, 307, 230, 230, 230};
        int blok = (panjang + blockAlign - 1) / blockAlign;
        float[] out = new float[blok * sampelPerBlok * kanal];
        int frameTulis = 0;
        for (int bl = 0; bl < blok; bl++) {
            int dasar = mulai + bl * blockAlign;
            int akhirBlok = Math.min(dasar + blockAlign, mulai + panjang);
            if (dasar + 7 * kanal > akhirBlok) break;
            int[] prediktor = new int[kanal];
            int[] delta = new int[kanal];
            int[] samp1 = new int[kanal];
            int[] samp2 = new int[kanal];
            for (int c = 0; c < kanal; c++) {
                prediktor[c] = Math.min(koef.length / 2 - 1,
                        b[dasar + c] & 0xFF);
                delta[c] = (short) MesinDekodePcm.le16(b, dasar + kanal + c * 2);
                samp1[c] = (short) MesinDekodePcm.le16(b, dasar + kanal + kanal * 2 + c * 2);
                samp2[c] = (short) MesinDekodePcm.le16(b, dasar + kanal + kanal * 4 + c * 2);
            }
            int frameBlok = Math.min(sampelPerBlok,
                    2 + (akhirBlok - dasar - 7 * kanal) * 2 / kanal);
            for (int c = 0; c < kanal; c++) {
                out[frameTulis * kanal + c] = samp2[c] / 32768f;
                if (frameBlok > 1)
                    out[(frameTulis + 1) * kanal + c] = samp1[c] / 32768f;
            }
            int p = dasar + 7 * kanal;
            for (int f = 2; f < frameBlok; f++) {
                for (int c = 0; c < kanal; c++) {
                    int nib;
                    if (kanal == 1) {
                        int byteKe = (f - 2) / 2;
                        if (p + byteKe >= akhirBlok) { nib = 0; }
                        else nib = ((f - 2) % 2 == 0)
                                ? (b[p + byteKe] >> 4) & 0xF
                                : b[p + byteKe] & 0xF;
                    } else {
                        int bytePos = p + (f - 2) * kanal + c / 2;
                        // Stereo: satu byte per frame, nibble atas kiri.
                        bytePos = p + (f - 2) + (kanal > 2 ? c / 2 : 0);
                        if (bytePos >= akhirBlok) nib = 0;
                        else nib = (c % 2 == 0)
                                ? (b[bytePos] >> 4) & 0xF
                                : b[bytePos] & 0xF;
                    }
                    int bertanda = nib >= 8 ? nib - 16 : nib;
                    int ramal = (samp1[c] * koef[prediktor[c] * 2]
                            + samp2[c] * koef[prediktor[c] * 2 + 1]) >> 8;
                    int nilai = Math.max(-32768, Math.min(32767,
                            ramal + bertanda * delta[c]));
                    samp2[c] = samp1[c];
                    samp1[c] = nilai;
                    delta[c] = Math.max(16,
                            tabelAdaptasi[nib] * delta[c] >> 8);
                    out[(frameTulis + f) * kanal + c] = nilai / 32768f;
                }
            }
            frameTulis += sampelPerBlok;
        }
        return Arrays.copyOf(out, Math.min(out.length, frameTulis * kanal));
    }

}
