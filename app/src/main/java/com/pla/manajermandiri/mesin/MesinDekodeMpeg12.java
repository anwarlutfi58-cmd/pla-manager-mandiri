package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Dekoder MPEG Audio Layer I dan II tulisan sendiri (MPEG-1,
 * MPEG-2 LSF, dan MPEG-2.5): alokasi bit, scalefactor
 * 2 x 2^(-indeks/3), scfsi Layer II, sampel tergrup 3/5/9
 * tingkat, stereo intensitas di atas bound, lalu sintesis
 * polyphase yang sama dengan Layer III. Tabel alokasi Layer II
 * mengikuti ISO/IEC 11172-3 Tabel B.2a-d dan tabel LSF
 * ISO/IEC 13818-3.
 */
final class MesinDekodeMpeg12 {
    private MesinDekodeMpeg12() {}

    static final class PembacaBit {
        final byte[] b;
        int posBit;
        final int akhirBit;

        PembacaBit(byte[] b, int mulaiByte, int panjangByte) {
            this.b = b;
            posBit = mulaiByte * 8;
            akhirBit = Math.min(b.length,
                    mulaiByte + panjangByte) * 8;
        }

        int baca(int n) {
            int v = 0;
            for (int i = 0; i < n; i++) {
                v <<= 1;
                if (posBit < akhirBit)
                    v |= (b[posBit / 8] >> (7 - posBit % 8)) & 1;
                posBit++;
            }
            return v;
        }
    }

    /**
     * Dekode satu frame Layer I/II menjadi PCM stereo
     * selang-seling. Sintesis per kanal diteruskan antarframe
     * oleh pemanggil.
     */
    static float[] dekodeFrame(byte[] b, int pos, int panjangFrame,
                               int layer, int versi, int kbps,
                               int fs, int mode, int modeExt,
                               boolean crc,
                               MesinDekodeMp3Sintesis.Sintesis[] sintesis)
            throws IOException {
        int kanal = mode == 3 ? 1 : 2;
        int bound = mode == 1 ? (modeExt + 1) * 4 : 32;
        PembacaBit pb = new PembacaBit(b, pos + 4 + (crc ? 2 : 0),
                panjangFrame - 4 - (crc ? 2 : 0));
        return layer == 3
                ? dekodeLayer1(pb, kanal, bound, sintesis)
                : dekodeLayer2(pb, kanal, bound, versi, kbps, fs,
                        sintesis);
    }

    private static double scalefactor(int indeks) {
        return 2.0 * Math.pow(2, -indeks / 3.0);
    }

    /** Nilai kode v dari tingkat L menjadi sampel -1..1. */
    private static double requantisasi(int v, int tingkat) {
        return (2.0 * v + 1 - tingkat) / tingkat;
    }

    private static float[] gabungStereo(float[][] pcmCh, int kanal,
                                        int sampel) {
        float[] out = new float[sampel * 2];
        for (int i = 0; i < sampel; i++) {
            out[i * 2] = MesinDekodePcm.jepit(pcmCh[0][i]);
            out[i * 2 + 1] = MesinDekodePcm.jepit(
                    kanal == 2 ? pcmCh[1][i] : pcmCh[0][i]);
        }
        return out;
    }

    // ===== Layer I: 384 sampel, 12 slot x 32 subband =====

    private static float[] dekodeLayer1(PembacaBit pb, int kanal,
                                        int bound,
                                        MesinDekodeMp3Sintesis
                                                .Sintesis[] sintesis)
            throws IOException {
        int[][] alokasi = new int[kanal][32];
        for (int sb = 0; sb < 32; sb++)
            for (int ch = 0; ch < kanal; ch++) {
                if (sb >= bound && ch == 1) {
                    alokasi[ch][sb] = alokasi[0][sb];
                } else {
                    alokasi[ch][sb] = pb.baca(4);
                    if (alokasi[ch][sb] == 15)
                        throw new IOException("Alokasi Layer I "
                                + "15 tidak sah menurut spesifikasi");
                }
            }
        double[][] sf = new double[kanal][32];
        for (int sb = 0; sb < 32; sb++)
            for (int ch = 0; ch < kanal; ch++)
                if (alokasi[ch][sb] > 0)
                    sf[ch][sb] = scalefactor(pb.baca(6));
        double[][] sub = new double[kanal][32 * 12];
        for (int t = 0; t < 12; t++)
            for (int sb = 0; sb < 32; sb++)
                for (int ch = 0; ch < kanal; ch++) {
                    int a = alokasi[ch][sb];
                    if (a == 0) continue;
                    if (sb >= bound && ch == 1) {
                        // Satu kode bersama, scalefactor sendiri.
                        sub[ch][sb * 12 + t] = sub[0][sb * 12 + t]
                                / sf[0][sb] * sf[ch][sb];
                        continue;
                    }
                    int tingkat = (1 << (a + 1)) - 1;
                    int v = pb.baca(a + 1);
                    sub[ch][sb * 12 + t] =
                            requantisasi(v, tingkat) * sf[ch][sb];
                }
        float[][] pcmCh = new float[kanal][];
        for (int ch = 0; ch < kanal; ch++)
            pcmCh[ch] = sintesis[ch].prosesSlot(sub[ch], 12, 12);
        return gabungStereo(pcmCh, kanal, 384);
    }

    // ===== Layer II: 1152 sampel, 36 slot x 32 subband =====

    /**
     * Tabel alokasi: {subband maks, lebar alokasi per kelompok,
     * tingkat per nilai alokasi}. Kelompok subband ditentukan
     * tabelnya; di sini diratakan per subband saat dipakai.
     */
    private static int[] lebarAlokasi(int tabel, int sb) {
        switch (tabel) {
            case 0: case 1: // a, b
                return new int[]{sb < 11 ? 4 : sb < 23 ? 3 : 2};
            case 2: case 3: // c, d
                return new int[]{sb < 2 ? 4 : 3};
            default: // LSF
                return new int[]{sb < 4 ? 4 : sb < 11 ? 3 : 2};
        }
    }

    private static int tingkatAlokasi(int tabel, int sb, int nilai) {
        if (nilai == 0) return 0;
        int[] kelas;
        if (tabel <= 1) {
            if (sb < 3) kelas = new int[]{3, 7, 15, 31, 63, 127,
                    255, 511, 1023, 2047, 4095, 8191, 16383, 32767,
                    65535};
            else if (sb < 11) kelas = new int[]{3, 5, 7, 9, 15, 31,
                    63, 127, 255, 511, 1023, 2047, 4095, 8191,
                    65535};
            else if (sb < 23) kelas = new int[]{3, 5, 7, 9, 15, 31,
                    65535};
            else kelas = new int[]{3, 5, 65535};
        } else if (tabel <= 3) {
            kelas = sb < 2 ? new int[]{3, 5, 9, 15, 31, 63, 127,
                    255, 511, 1023, 2047, 4095, 8191, 16383, 32767}
                    : new int[]{3, 5, 9, 15, 31, 63, 127};
        } else {
            if (sb < 4) kelas = new int[]{3, 5, 7, 9, 15, 31, 63,
                    127, 255, 511, 1023, 2047, 4095, 8191, 16383};
            else if (sb < 11) kelas = new int[]{3, 5, 9, 15, 31,
                    63, 127};
            else kelas = new int[]{3, 5, 9};
        }
        return nilai - 1 < kelas.length ? kelas[nilai - 1] : 0;
    }

    /** Pilih tabel alokasi B.2a-d / LSF dan batas subbandnya. */
    private static int[] pilihTabel(int versi, int kbps, int fs,
                                    int kanal) {
        if (versi != 3) return new int[]{4, 30};
        int perKanal = kbps / kanal;
        // 56-80 kbps per kanal memakai tabel a di semua laju;
        // di atas itu 48 kHz tetap a, laju lain b.
        if (perKanal >= 56 && perKanal <= 80)
            return new int[]{0, 27};
        if (fs == 48000 && perKanal > 80) return new int[]{0, 27};
        if (fs != 48000 && perKanal >= 96) return new int[]{1, 30};
        if (fs != 32000 && perKanal <= 48) return new int[]{2, 8};
        return new int[]{3, 12};
    }

    private static float[] dekodeLayer2(PembacaBit pb, int kanal,
                                        int bound, int versi,
                                        int kbps, int fs,
                                        MesinDekodeMp3Sintesis
                                                .Sintesis[] sintesis) {
        int[] pilihan = pilihTabel(versi, kbps, fs, kanal);
        int tabel = pilihan[0], sbMaks = pilihan[1];
        int[][] tingkat = new int[kanal][32];
        for (int sb = 0; sb < sbMaks; sb++)
            for (int ch = 0; ch < kanal; ch++) {
                if (sb >= bound && ch == 1) {
                    tingkat[ch][sb] = tingkat[0][sb];
                } else {
                    int nilai = pb.baca(lebarAlokasi(tabel, sb)[0]);
                    tingkat[ch][sb] =
                            tingkatAlokasi(tabel, sb, nilai);
                }
            }
        int[][] scfsi = new int[kanal][32];
        for (int sb = 0; sb < sbMaks; sb++)
            for (int ch = 0; ch < kanal; ch++)
                if (tingkat[ch][sb] > 0) scfsi[ch][sb] = pb.baca(2);
        // Scalefactor tiga bagian (masing-masing 12 slot).
        double[][][] sf = new double[kanal][32][3];
        for (int sb = 0; sb < sbMaks; sb++)
            for (int ch = 0; ch < kanal; ch++) {
                if (tingkat[ch][sb] == 0) continue;
                switch (scfsi[ch][sb]) {
                    case 0:
                        for (int p = 0; p < 3; p++)
                            sf[ch][sb][p] =
                                    scalefactor(pb.baca(6));
                        break;
                    case 1: {
                        double a = scalefactor(pb.baca(6));
                        double c = scalefactor(pb.baca(6));
                        sf[ch][sb][0] = a;
                        sf[ch][sb][1] = a;
                        sf[ch][sb][2] = c;
                        break;
                    }
                    case 2: {
                        double a = scalefactor(pb.baca(6));
                        sf[ch][sb][0] = a;
                        sf[ch][sb][1] = a;
                        sf[ch][sb][2] = a;
                        break;
                    }
                    default: {
                        double a = scalefactor(pb.baca(6));
                        double c = scalefactor(pb.baca(6));
                        sf[ch][sb][0] = a;
                        sf[ch][sb][1] = c;
                        sf[ch][sb][2] = c;
                        break;
                    }
                }
            }
        double[][] sub = new double[kanal][32 * 36];
        // 12 grup, tiap grup 3 slot; bagian = grup / 4.
        for (int grup = 0; grup < 12; grup++)
            for (int sb = 0; sb < sbMaks; sb++)
                for (int ch = 0; ch < kanal; ch++) {
                    int t = tingkat[ch][sb];
                    if (t == 0) continue;
                    int bagian = grup / 4;
                    if (sb >= bound && ch == 1) {
                        for (int i = 0; i < 3; i++) {
                            int slot = grup * 3 + i;
                            sub[ch][sb * 36 + slot] =
                                    sub[0][sb * 36 + slot]
                                            / sf[0][sb][bagian]
                                            * sf[ch][sb][bagian];
                        }
                        continue;
                    }
                    int[] v = new int[3];
                    if (t == 3 || t == 5 || t == 9) {
                        int bit = t == 3 ? 5 : t == 5 ? 7 : 10;
                        int kode = pb.baca(bit);
                        v[0] = kode % t;
                        v[1] = (kode / t) % t;
                        v[2] = kode / (t * t);
                    } else {
                        int bit = 0;
                        while ((1 << bit) <= t) bit++;
                        for (int i = 0; i < 3; i++) v[i] = pb.baca(bit);
                    }
                    for (int i = 0; i < 3; i++) {
                        int slot = grup * 3 + i;
                        sub[ch][sb * 36 + slot] =
                                requantisasi(v[i], t)
                                        * sf[ch][sb][bagian];
                    }
                }
        float[][] pcmCh = new float[kanal][];
        for (int ch = 0; ch < kanal; ch++)
            pcmCh[ch] = sintesis[ch].prosesSlot(sub[ch], 36, 36);
        return gabungStereo(pcmCh, kanal, 1152);
    }
}
