package com.pla.manajermandiri.mesin;

/** Pembacaan sampel PCM/G.711 mentah (pecahan MesinDekodePcm). */
final class MesinDekodePcmSampel {
    private MesinDekodePcmSampel() {}

    /**
     * Baca PCM selang-seling. bit 8/16/24/32/64 integer, -32/-64
     * float. delapanTakBertanda: 8-bit WAV/VOC tak bertanda;
     * AIFF/AU 8-bit bertanda.
     */
    static float[] bacaPcm(byte[] b, int mulai, int panjang, int kanal,
                           int bit, boolean bigEndian,
                           boolean delapanTakBertanda) {
        int bytePer = Math.max(1, Math.abs(bit) / 8);
        int sampel = panjang / bytePer;
        float[] out = new float[sampel];
        for (int i = 0; i < sampel; i++) {
            int p = mulai + i * bytePer;
            out[i] = bacaSampelPcm(b, p, bit, bigEndian, delapanTakBertanda);
        }
        return out;
    }

    static float bacaSampelPcm(byte[] b, int p, int bit, boolean bigEndian,
                               boolean delapanTakBertanda) {
        switch (bit) {
            case 8:
                return delapanTakBertanda
                        ? ((b[p] & 0xFF) - 128) / 128f : b[p] / 128f;
            case 16: {
                int v = bigEndian ? (short) MesinDekodePcm.be16(b, p) : (short) MesinDekodePcm.le16(b, p);
                return v / 32768f;
            }
            case 24: {
                int v = bigEndian
                        ? (b[p] << 16) | ((b[p + 1] & 0xFF) << 8) | (b[p + 2] & 0xFF)
                        : (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8) | (b[p + 2] << 16);
                return v / 8388608f;
            }
            case 32: {
                int v = bigEndian ? MesinDekodePcm.be32(b, p) : MesinDekodePcm.le32(b, p);
                return v / 2147483648f;
            }
            case 64: {
                long v = 0;
                if (bigEndian) {
                    for (int j = 0; j < 8; j++) v = (v << 8) | (b[p + j] & 0xFFL);
                } else {
                    for (int j = 7; j >= 0; j--) v = (v << 8) | (b[p + j] & 0xFFL);
                }
                return (float) (v / 9223372036854775808.0);
            }
            case -32: {
                int v = bigEndian ? MesinDekodePcm.be32(b, p) : MesinDekodePcm.le32(b, p);
                return MesinDekodePcm.jepit(Float.intBitsToFloat(v));
            }
            case -64: {
                long v = 0;
                if (bigEndian) {
                    for (int j = 0; j < 8; j++) v = (v << 8) | (b[p + j] & 0xFFL);
                } else {
                    for (int j = 7; j >= 0; j--) v = (v << 8) | (b[p + j] & 0xFFL);
                }
                return MesinDekodePcm.jepit((float) Double.longBitsToDouble(v));
            }
            default: {
                // Kedalaman ganjil (12/20-bit dalam wadah byte utuh):
                // baca bytePer byte bertanda lalu geser ke skala penuh.
                int bytePer = Math.max(1, (Math.abs(bit) + 7) / 8);
                long v = 0;
                if (bigEndian) {
                    v = b[p];
                    for (int j = 1; j < bytePer; j++) v = (v << 8) | (b[p + j] & 0xFFL);
                } else {
                    v = b[p + bytePer - 1];
                    for (int j = bytePer - 2; j >= 0; j--)
                        v = (v << 8) | (b[p + j] & 0xFFL);
                }
                int geser = bytePer * 8 - Math.abs(bit);
                return (float) (v / (double) (1L << (bytePer * 8 - 1 - geser)));
            }
        }
    }

    static float[] bacaG711(byte[] b, int mulai, int panjang, int kanal,
                            boolean aLaw) {
        float[] out = new float[panjang];
        for (int i = 0; i < panjang; i++)
            out[i] = (aLaw ? dekodeAlaw(b[mulai + i])
                    : dekodeMulaw(b[mulai + i])) / 32768f;
        return out;
    }

    /** G.711 A-law -> PCM 16-bit. */
    static int dekodeAlaw(int kode) {
        int a = (kode & 0xFF) ^ 0x55;
        int tanda = a & 0x80;
        int eksponen = (a >> 4) & 7;
        int mantissa = a & 0xF;
        int nilai = eksponen == 0
                ? (mantissa << 4) + 8
                : ((mantissa << 4) + 0x108) << (eksponen - 1);
        return tanda != 0 ? nilai : -nilai;
    }

    /** G.711 mu-law -> PCM 16-bit. */
    static int dekodeMulaw(int kode) {
        int u = ~(kode & 0xFF);
        int tanda = u & 0x80;
        int eksponen = (u >> 4) & 7;
        int mantissa = u & 0xF;
        int nilai = (((mantissa << 3) + 0x84) << eksponen) - 0x84;
        return tanda != 0 ? -nilai : nilai;
    }
}
