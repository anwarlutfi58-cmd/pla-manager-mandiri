package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Alat AAC: prediktor Main, LTP, PCE, stereo bersama, dan
 * campur turun (pecahan MesinAac).
 */
final class MesinAacAlat {
    private MesinAacAlat() {}

    // ===== Prediktor Main =====

    /**
     * Prediktor frekuensi profil Main: keadaan adaptif mundur
     * per koefisien di band bawah batas prediksi. Keadaan tetap
     * diperbarui walau band tidak memakai prediksi; jendela
     * pendek mereset semua keadaan. Skala spektrum dinaikkan
     * 2^16 selama prediksi karena ambang dan pembulatan 16-bit
     * rumusnya bekerja pada skala koefisien penuh.
     */
    static void terapkanPrediktorMain(MesinAac.Dekoder dekoder,
                                              MesinAac.Unsur u, int c) {
        if (dekoder.profil != 0) return;
        MesinAacKanal.Kanal k = u.kanal[c];
        MesinAacSintesis.Keadaan keadaan = u.keadaan[c];
        if (!keadaan.prediktorSiap) {
            resetPrediktor(keadaan, 0, 1);
            keadaan.prediktorSiap = true;
        }
        if (k.info.urutan == 2) {
            resetPrediktor(keadaan, 0, 1);
            return;
        }
        int maksBand = MesinAacBit.MAKS_BAND_PREDIKSI[
                dekoder.indeksLaju];
        for (int s = 0; s < maksBand; s++) {
            boolean pakai = k.info.prediktorAda
                    && k.info.prediksiDipakai[s];
            for (int i = k.swb[s]; i < k.swb[s + 1] && i < 672;
                 i++) {
                float[] kotak = {k.spektrum[i] * 65536f};
                prediksiSatu(keadaan.prediktor, i, kotak, pakai);
                k.spektrum[i] = kotak[0] / 65536f;
            }
        }
        if (k.info.grupResetPrediktor > 0)
            resetPrediktor(keadaan,
                    k.info.grupResetPrediktor - 1, 30);
    }

    static void resetPrediktor(
            MesinAacSintesis.Keadaan keadaan, int mulai, int langkah) {
        for (int i = mulai; i < 672; i += langkah) {
            int o = i * 6;
            keadaan.prediktor[o] = 0;
            keadaan.prediktor[o + 1] = 0;
            keadaan.prediktor[o + 2] = 0;
            keadaan.prediktor[o + 3] = 0;
            keadaan.prediktor[o + 4] = 1;
            keadaan.prediktor[o + 5] = 1;
        }
    }

    /** Satu langkah prediktor orde-2 dengan pembulatan 16-bit. */
    static void prediksiSatu(float[] keadaan, int indeks,
                                     float[] koef, boolean pakai) {
        int o = indeks * 6;
        float a = 0.953125f;   // 61/64
        float alfa = 0.90625f; // 29/32
        float r0 = keadaan[o], r1 = keadaan[o + 1];
        float cor0 = keadaan[o + 2], cor1 = keadaan[o + 3];
        float var0 = keadaan[o + 4], var1 = keadaan[o + 5];
        float k1 = var0 > 1 ? cor0 * bulat16Genap(a / var0) : 0;
        float k2 = var1 > 1 ? cor1 * bulat16Genap(a / var1) : 0;
        float pv = bulat16(k1 * r0 + k2 * r1);
        if (pakai) koef[0] += pv;
        float e0 = koef[0];
        float e1 = e0 - k1 * r0;
        keadaan[o + 3] = potong16(alfa * cor1 + r1 * e1);
        keadaan[o + 5] = potong16(alfa * var1
                + 0.5f * (r1 * r1 + e1 * e1));
        keadaan[o + 2] = potong16(alfa * cor0 + r0 * e0);
        keadaan[o + 4] = potong16(alfa * var0
                + 0.5f * (r0 * r0 + e0 * e0));
        keadaan[o + 1] = potong16(a * (r0 - k1 * e0));
        keadaan[o] = potong16(a * e0);
    }

    static float bulat16(float v) {
        int bit = Float.floatToRawIntBits(v);
        return Float.intBitsToFloat((bit + 0x8000) & 0xFFFF0000);
    }

    static float bulat16Genap(float v) {
        int bit = Float.floatToRawIntBits(v);
        return Float.intBitsToFloat(
                (bit + 0x7FFF + ((bit & 0x10000) >> 16))
                        & 0xFFFF0000);
    }

    static float potong16(float v) {
        int bit = Float.floatToRawIntBits(v);
        return Float.intBitsToFloat(bit & 0xFFFF0000);
    }

    // ===== LTP =====

    static final double[] KOEF_LTP = {
            0.570829, 0.696616, 0.813004, 0.911304,
            0.984900, 1.067894, 1.194601, 1.369533};

    /**
     * Prediksi jangka panjang: sinyal riwayat digeser lag,
     * diskalakan koefisien, dijendelai seperti bingkai ini,
     * di-MDCT, disaring TNS rata-rata bergerak bila ada, lalu
     * ditambahkan ke band yang memakai LTP.
     */
    static void terapkanLtp(MesinAac.Dekoder dekoder, MesinAac.Unsur u,
                                    int c) {
        if (dekoder.profil != 3) return;
        MesinAacKanal.Kanal k = u.kanal[c];
        if (!k.info.ltpAda || k.info.urutan == 2) return;
        MesinAacSintesis.Keadaan keadaan = u.keadaan[c];
        float[] waktu = new float[2048];
        int jumlah = k.info.ltpLag < 1024
                ? k.info.ltpLag + 1024 : 2048;
        double koef = KOEF_LTP[k.info.ltpKoef];
        for (int i = 0; i < jumlah; i++)
            waktu[i] = (float) (keadaan.riwayatLtp[
                    i + 2048 - k.info.ltpLag] * koef);
        if (k.info.urutan != 3) {
            float[] j = MesinAacSintesis.jendela(1024,
                    keadaan.bentukSebelumnya);
            for (int i = 0; i < 1024; i++) waktu[i] *= j[i];
        } else {
            float[] j = MesinAacSintesis.jendela(128,
                    keadaan.bentukSebelumnya);
            java.util.Arrays.fill(waktu, 0, 448, 0f);
            for (int i = 0; i < 128; i++)
                waktu[448 + i] *= j[i];
        }
        if (k.info.urutan != 1) {
            float[] j = MesinAacSintesis.jendela(1024, k.info.bentuk);
            for (int i = 0; i < 1024; i++)
                waktu[1024 + i] *= j[1024 + i];
        } else {
            float[] j = MesinAacSintesis.jendela(128, k.info.bentuk);
            for (int i = 0; i < 128; i++)
                waktu[1472 + i] *= j[128 + i];
            java.util.Arrays.fill(waktu, 1600, 2048, 0f);
        }
        float[] frekuensi = MesinAacSintesis.mdct(waktu);
        MesinAacKanal.terapkanTnsKe(k, dekoder.indeksLaju,
                frekuensi, true);
        int n = Math.min(k.info.maksSfb, 40);
        for (int s = 0; s < n; s++) {
            if (!k.info.ltpDipakai[s]) continue;
            for (int i = k.swb[s]; i < k.swb[s + 1]; i++)
                k.spektrum[i] += frekuensi[i];
        }
    }

    static void perbaruiRiwayatLtp(
            MesinAacSintesis.Keadaan keadaan, float[] keluaran) {
        System.arraycopy(keadaan.riwayatLtp, 1024,
                keadaan.riwayatLtp, 0, 1024);
        System.arraycopy(keluaran, 0, keadaan.riwayatLtp, 1024,
                1024);
        System.arraycopy(keadaan.sebelumnya, 0,
                keadaan.riwayatLtp, 2048, 1024);
    }

    static void bacaPce(MesinAac.Dekoder dekoder, MesinAacBit.Bit br)
            throws IOException {
        br.ambil(2); // object type
        br.ambil(4); // indeks laju
        int depan = br.ambil(4);
        int samping = br.ambil(4);
        int belakang = br.ambil(4);
        int lfe = br.ambil(2);
        int data = br.ambil(3);
        int kopling = br.ambil(4);
        if (br.ambil(1) != 0) br.ambil(4); // mono mixdown
        if (br.ambil(1) != 0) br.ambil(4); // stereo mixdown
        if (br.ambil(1) != 0) { br.ambil(2); br.ambil(1); }
        int kanal = 0;
        for (int i = 0; i < depan + samping + belakang; i++) {
            kanal += br.ambil(1) != 0 ? 2 : 1;
            br.ambil(4);
        }
        for (int i = 0; i < lfe; i++) { br.ambil(4); kanal++; }
        for (int i = 0; i < data; i++) br.ambil(4);
        for (int i = 0; i < kopling; i++) { br.ambil(1); br.ambil(4); }
        br.p = (br.p + 7) / 8 * 8;
        int komentar = br.ambil(8);
        for (int i = 0; i < komentar; i++) br.ambil(8);
        if (dekoder.konfigurasiKanal == 0 && kanal > 0)
            dekoder.konfigurasiKanal = kanal;
    }

    /**
     * MS dan intensitas stereo untuk CPE common_window. Band
     * intensitas kanan menyalin kiri diskalakan 0,5^(posisi/4),
     * dinegatifkan untuk codebook 14 dan sekali lagi bila bit MS
     * band itu menyala. MS hanya untuk band yang kedua kanal
     * bukan PNS/intensitas; band PNS kedua kanal dengan MS
     * memakai derau yang sama.
     */
    static void terapkanMsBersama(
            MesinAacKanal.Kanal kiri, MesinAacKanal.Kanal kanan,
            MesinAacBit.Info bersama) {
        terapkanStereoBersama(kiri, kanan, bersama, false);
    }

    static void terapkanIntensitasBersama(
            MesinAacKanal.Kanal kiri, MesinAacKanal.Kanal kanan,
            MesinAacBit.Info bersama) {
        terapkanStereoBersama(kiri, kanan, bersama, true);
    }

    static void terapkanStereoBersama(
            MesinAacKanal.Kanal kiri, MesinAacKanal.Kanal kanan,
            MesinAacBit.Info bersama, boolean intensitasSaja) {
        if (bersama == null) return;
        boolean pendek = bersama.urutan == 2;
        int maksSfb = kiri.seksi.length == 0 ? 0
                : kiri.seksi[0].length;
        for (int g = 0; g < kiri.grup.length; g++) {
            for (int s = 0; s < maksSfb; s++) {
                int cbKiri = kiri.seksi[g][s];
                int cbKanan = kanan.seksi[g][s];
                boolean ms = bersama.maskMs == 2
                        || bersama.maskMs == 1
                        && s < bersama.msDipakai[g].length
                        && bersama.msDipakai[g][s] != 0;
                for (int w : kiri.grup[g]) {
                    int dasar = pendek ? w * 128 : 0;
                    int a = dasar + kiri.swb[s];
                    int b = dasar + kiri.swb[s + 1];
                    if ((cbKanan == 14 || cbKanan == 15)
                            == intensitasSaja
                            && (cbKanan == 14 || cbKanan == 15)) {
                        double skala = Math.pow(0.5,
                                kanan.posisiIntensitas[g][s] / 4.0);
                        if (cbKanan == 14) skala = -skala;
                        if (ms) skala = -skala;
                        for (int i = a; i < b; i++)
                            kanan.spektrum[i] = (float)
                                    (kiri.spektrum[i] * skala);
                    } else if (!intensitasSaja && cbKiri == 13
                            && cbKanan == 13 && ms) {
                        System.arraycopy(kiri.spektrum, a,
                                kanan.spektrum, a, b - a);
                    } else if (!intensitasSaja && ms && cbKiri < 13
                            && cbKanan < 13) {
                        for (int i = a; i < b; i++) {
                            float tengah = kiri.spektrum[i];
                            float sisi = kanan.spektrum[i];
                            kiri.spektrum[i] = tengah + sisi;
                            kanan.spektrum[i] = tengah - sisi;
                        }
                    }
                }
            }
        }
    }

    static float[] campurTurun(MesinAac.Dekoder dekoder,
                                       List<float[]> kanal) {
        int sampel = kanal.get(0).length;
        float[] keluar = new float[sampel * 2];
        int konfigurasi = dekoder.konfigurasiKanal;
        int[] posisi = konfigurasi >= 0
                && konfigurasi < MesinAac.POSISI.length
                && MesinAac.POSISI[konfigurasi].length == kanal.size()
                ? MesinAac.POSISI[konfigurasi] : null;
        for (int c = 0; c < kanal.size(); c++) {
            double[] koef;
            if (kanal.size() == 1) koef = new double[]{1, 1};
            else if (kanal.size() == 2 && posisi == null)
                koef = MesinAac.CAMPUR[c];
            else if (posisi != null) koef = MesinAac.CAMPUR[posisi[c]];
            else koef = new double[]{0.5, 0.5};
            float[] masuk = kanal.get(c);
            for (int i = 0; i < sampel; i++) {
                keluar[i * 2] += (float) (masuk[i] * koef[0]);
                keluar[i * 2 + 1] += (float) (masuk[i] * koef[1]);
            }
        }
        for (int i = 0; i < keluar.length; i++)
            keluar[i] = MesinDekodePcm.jepit(keluar[i]);
        return keluar;
    }

    /** Kumpulkan unit mentah berukuran tetap dari aliran byte. */
    static List<byte[]> unitUkuranTetap(byte[] data, int ukuran) {
        List<byte[]> unit = new ArrayList<>();
        if (ukuran <= 0) return unit;
        for (int pos = 0; pos + ukuran <= data.length; pos += ukuran) {
            byte[] u = new byte[ukuran];
            System.arraycopy(data, pos, u, 0, ukuran);
            unit.add(u);
        }
        return unit;
    }

    /** Indeks laju AAC terdekat untuk laju Hz tertentu, -1 bila jauh. */
    static int indeksLajuDariHz(int fs) {
        for (int i = 0; i < MesinAacTabel.LAJU.length; i++)
            if (MesinAacTabel.LAJU[i] == fs) return i;
        return -1;
    }
}
