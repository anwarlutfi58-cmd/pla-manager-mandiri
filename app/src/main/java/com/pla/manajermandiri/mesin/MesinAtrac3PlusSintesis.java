package com.pla.manajermandiri.mesin;

import java.util.Arrays;

/**
 * Sintesis ATRAC3+ tulisan sendiri: dekuantisasi
 * spektrum, kompensasi daya/derau, tukar/balik subband,
 * IMDCT 128 berjendela sine/curam, kompensasi gain dan
 * tumpang-tindih, nada GHA, lalu IPQF 16 subband.
 */
final class MesinAtrac3PlusSintesis {
    private MesinAtrac3PlusSintesis() {}

    private static final double[] SINUS_NADA = new double[2048];
    private static final double[] JENDELA_HANN = new double[256];
    private static final double[] JENDELA_128 = new double[128];
    private static final double[] JENDELA_64 = new double[64];

    static {
        for (int i = 0; i < 2048; i++)
            SINUS_NADA[i] = Math.sin(2 * Math.PI * i / 2048);
        for (int i = 0; i < 256; i++)
            JENDELA_HANN[i] = (1 - Math.cos(
                    2 * Math.PI * i / 256)) * 0.5;
        for (int i = 0; i < 128; i++)
            JENDELA_128[i] = Math.sin(
                    (i + 0.5) * Math.PI / 256);
        for (int i = 0; i < 64; i++)
            JENDELA_64[i] = Math.sin(
                    (i + 0.5) * Math.PI / 128);
    }

    /**
     * Rekonstruksi satu satuan menjadi keluar[kanal][2048].
     * Riwayat satuan diperbarui di akhir, persis urutan
     * bingkai formatnya.
     */
    static void rekonstruksi(MesinAtrac3PlusKeadaan.Satuan s,
            int jumlahKanal, float[][] keluar) {
        float[][] spektrum = new float[2][2048];
        // 16 subband x 128, tiap IMDCT menulis 256 sampel:
        // subband terakhir melewati 2048 sebanyak 128.
        float[][] imdct = new float[2][2176];
        float[][] waktu = new float[2][2048];
        spektrumSisa(s, jumlahKanal, spektrum);
        for (int ch = 0; ch < jumlahKanal; ch++) {
            MesinAtrac3PlusKeadaan.Kanal k = s.kanal[ch];
            for (int sb = 0; sb < s.jumlahSubband; sb++) {
                imdct(spektrum[ch], sb * 128, imdct[ch],
                        sb * 128,
                        (k.jendelaLalu()[sb] << 1)
                                + k.jendela()[sb], sb);
                kompensasiGain(imdct[ch], sb * 128,
                        s.sebelumnya[ch], sb * 128,
                        k.gainLalu()[sb], k.gainKini()[sb],
                        waktu[ch], sb * 128);
            }
            Arrays.fill(s.sebelumnya[ch],
                    s.jumlahSubband * 128, 2048, 0);
            Arrays.fill(waktu[ch], s.jumlahSubband * 128,
                    2048, 0);
            if (s.gelombang().ada || s.gelombangLalu().ada) {
                for (int sb = 0; sb < s.jumlahSubband; sb++)
                    if (k.nadaKini()[sb].jumlah > 0
                            || k.nadaLalu()[sb].jumlah > 0)
                        hasilkanNada(s, ch, sb, waktu[ch],
                                sb * 128);
            }
            ipqf(k, waktu[ch], keluar[ch]);
        }
        for (int ch = 0; ch < jumlahKanal; ch++) {
            MesinAtrac3PlusKeadaan.Kanal k = s.kanal[ch];
            k.jendelaKini ^= 1;
            k.gainKini ^= 1;
            k.nadaKini ^= 1;
        }
        s.gelombangKini ^= 1;
    }

    private static void spektrumSisa(
            MesinAtrac3PlusKeadaan.Satuan s, int jumlahKanal,
            float[][] keluar) {
        if (s.bisu) return;
        int indeksDerau = 0;
        for (int qu = 0; qu < s.quTerpakai; qu++)
            indeksDerau += s.kanal[0].indeksSf[qu]
                    + s.kanal[1].indeksSf[qu];
        int[] indeksSubband = new int[16];
        for (int sb = 0; sb < s.subbandTerkode; sb++) {
            indeksSubband[sb] = indeksDerau & 0x3FC;
            indeksDerau += 128;
        }
        for (int ch = 0; ch < jumlahKanal; ch++) {
            MesinAtrac3PlusKeadaan.Kanal k = s.kanal[ch];
            for (int qu = 0; qu < s.quTerpakai; qu++) {
                if (k.panjangKata[qu] <= 0) continue;
                double q = MesinAtrac3PlusTabel.FAKTOR_SKALA[
                        k.indeksSf[qu]]
                        * MesinAtrac3PlusTabel.MANTISA[
                                k.panjangKata[qu]];
                int mulai = MesinAtrac3PlusKeadaan
                        .POS_SPEKTRUM[qu];
                int jumlah = MesinAtrac3PlusKeadaan
                        .POS_SPEKTRUM[qu + 1] - mulai;
                for (int i = 0; i < jumlah; i++)
                    keluar[ch][mulai + i] = (float) (
                            k.spektrum[mulai + i] * q);
            }
            for (int sb = 0; sb < s.subbandTerkode; sb++)
                kompensasiDaya(s, ch, keluar[ch],
                        indeksSubband[sb], sb);
        }
        if (s.jenis == 1) {
            for (int sb = 0; sb < s.subbandTerkode; sb++) {
                if (s.tukarKanal[sb] != 0) {
                    for (int i = 0; i < 128; i++) {
                        float t = keluar[0][sb * 128 + i];
                        keluar[0][sb * 128 + i] =
                                keluar[1][sb * 128 + i];
                        keluar[1][sb * 128 + i] = t;
                    }
                }
                if (s.balikKoef[sb] != 0)
                    for (int i = 0; i < 128; i++)
                        keluar[1][sb * 128 + i] =
                                -keluar[1][sb * 128 + i];
            }
        }
    }

    private static void kompensasiDaya(
            MesinAtrac3PlusKeadaan.Satuan s, int ch,
            float[] spektrum, int indeksDerau, int sb) {
        int tukar = s.jenis == 1 && s.tukarKanal[sb] != 0
                ? 1 : 0;
        MesinAtrac3PlusKeadaan.Kanal sumber = s.kanal[ch ^ tukar];
        int grup = MesinAtrac3PlusKeadaan.GRUP_DAYA_SUBBAND[sb];
        if (sumber.tingkatDaya[grup] == 15) return;
        float[] derau = new float[128];
        for (int i = 0; i < 128; i++)
            derau[i] = MesinAtrac3PlusKeadaan
                    .derau(indeksDerau + i);
        MesinAtrac3PlusKeadaan.Gain gKini =
                sumber.gainKini()[sb];
        MesinAtrac3PlusKeadaan.Gain gLalu =
                sumber.gainLalu()[sb];
        int tingkatGain = gKini.jumlah > 0
                ? 6 - gKini.tingkat[0] : 0;
        int gcv = 0;
        for (int i = 0; i < gLalu.jumlah; i++)
            gcv = Math.max(gcv,
                    tingkatGain - (gLalu.tingkat[i] - 6));
        for (int i = 0; i < gKini.jumlah; i++)
            gcv = Math.max(gcv, 6 - gKini.tingkat[i]);
        double tingkatGrup = MesinAtrac3PlusTabel.TINGKAT_DAYA[
                sumber.tingkatDaya[grup]] / (1 << gcv);
        MesinAtrac3PlusKeadaan.Kanal k = s.kanal[ch];
        int quAwal = MesinAtrac3PlusKeadaan.SUBBAND_KE_QU[sb]
                + (sb == 0 ? 2 : 0);
        int quAkhir = MesinAtrac3PlusKeadaan.SUBBAND_KE_QU[sb + 1];
        for (int qu = quAwal; qu < quAkhir; qu++) {
            if (k.panjangKata[qu] <= 0) continue;
            double tingkatQu = MesinAtrac3PlusTabel.FAKTOR_SKALA[
                    k.indeksSf[qu]]
                    * MesinAtrac3PlusTabel.MANTISA[
                            k.panjangKata[qu]]
                    / (1 << k.panjangKata[qu]) * tingkatGrup;
            int mulai = MesinAtrac3PlusKeadaan.POS_SPEKTRUM[qu];
            int jumlah = MesinAtrac3PlusKeadaan
                    .POS_SPEKTRUM[qu + 1] - mulai;
            for (int i = 0; i < jumlah; i++)
                spektrum[mulai + i] +=
                        (float) (derau[i] * tingkatQu);
        }
    }

    private static void imdct(float[] masuk, int mulaiMasuk,
            float[] keluar, int mulaiKeluar, int bentuk, int sb) {
        float[] koef = new float[128];
        System.arraycopy(masuk, mulaiMasuk, koef, 0, 128);
        if ((sb & 1) != 0) {
            for (int i = 0; i < 64; i++) {
                float t = koef[i];
                koef[i] = koef[127 - i];
                koef[127 - i] = t;
            }
        }
        float[] x = MesinAacSintesis.imdct(koef);
        // IMDCT AAC berskala 2/128 dengan tanda berlawanan
        // dari jumlah kosinus format; skala ATRAC3+ -1
        // berarti hasil AAC dikali 64.
        for (int i = 0; i < 256; i++)
            keluar[mulaiKeluar + i] = x[i] * 64f;
        if ((bentuk & 2) != 0) {
            Arrays.fill(keluar, mulaiKeluar,
                    mulaiKeluar + 32, 0);
            for (int i = 0; i < 64; i++)
                keluar[mulaiKeluar + 32 + i] *= JENDELA_64[i];
        } else {
            for (int i = 0; i < 128; i++)
                keluar[mulaiKeluar + i] *= JENDELA_128[i];
        }
        if ((bentuk & 1) != 0) {
            for (int i = 0; i < 64; i++)
                keluar[mulaiKeluar + 160 + i] *=
                        JENDELA_64[63 - i];
            Arrays.fill(keluar, mulaiKeluar + 224,
                    mulaiKeluar + 256, 0);
        } else {
            for (int i = 0; i < 128; i++)
                keluar[mulaiKeluar + 128 + i] *=
                        JENDELA_128[127 - i];
        }
    }

    private static void kompensasiGain(float[] masuk,
            int mulaiMasuk, float[] sebelumnya,
            int mulaiSebelum, MesinAtrac3PlusKeadaan.Gain kini,
            MesinAtrac3PlusKeadaan.Gain berikut, float[] keluar,
            int mulaiKeluar) {
        double skalaBerikut = berikut.jumlah > 0
                ? Math.pow(2, 6 - berikut.tingkat[0]) : 1;
        if (kini.jumlah == 0) {
            for (int pos = 0; pos < 128; pos++)
                keluar[mulaiKeluar + pos] = (float) (
                        masuk[mulaiMasuk + pos] * skalaBerikut
                                + sebelumnya[mulaiSebelum + pos]);
        } else {
            int pos = 0;
            for (int i = 0; i < kini.jumlah; i++) {
                int lokasi = kini.lokasi[i] << 2;
                double tingkat = Math.pow(2, 6 - kini.tingkat[i]);
                int tingkatBerikut = i + 1 < kini.jumlah
                        ? kini.tingkat[i + 1] : 6;
                double naik = Math.pow(2,
                        -(tingkatBerikut - kini.tingkat[i]) / 4.0);
                for (; pos < lokasi && pos < 128; pos++)
                    keluar[mulaiKeluar + pos] = (float) ((
                            masuk[mulaiMasuk + pos] * skalaBerikut
                                    + sebelumnya[mulaiSebelum
                                            + pos]) * tingkat);
                for (; pos < lokasi + 4 && pos < 128; pos++) {
                    keluar[mulaiKeluar + pos] = (float) ((
                            masuk[mulaiMasuk + pos] * skalaBerikut
                                    + sebelumnya[mulaiSebelum
                                            + pos]) * tingkat);
                    tingkat *= naik;
                }
            }
            for (; pos < 128; pos++)
                keluar[mulaiKeluar + pos] = (float) (
                        masuk[mulaiMasuk + pos] * skalaBerikut
                                + sebelumnya[mulaiSebelum + pos]);
        }
        System.arraycopy(masuk, mulaiMasuk + 128, sebelumnya,
                mulaiSebelum, 128);
    }

    private static void sintesisGelombang(
            MesinAtrac3PlusKeadaan.Gelombang w,
            MesinAtrac3PlusKeadaan.GrupNada grup,
            MesinAtrac3PlusKeadaan.Amplop amplop,
            boolean balikFase, int geser, float[] keluar) {
        for (int wn = 0; wn < grup.jumlah; wn++) {
            MesinAtrac3PlusKeadaan.Nada n =
                    w.nada[grup.indeksAwal + wn];
            double amp = Math.pow(2, (n.amplitudo - 3) / 4.0);
            int naik = n.frekuensi;
            int pos = ((n.fase & 31) << 6)
                    - (geser ^ 128) * naik & 2047;
            for (int i = 0; i < 128; i++) {
                keluar[i] += (float) (SINUS_NADA[pos] * amp);
                pos = (pos + naik) & 2047;
            }
        }
        if (balikFase)
            for (int i = 0; i < 128; i++) keluar[i] = -keluar[i];
        if (amplop.adaAwal) {
            int pos = (amplop.awal << 2) - geser;
            if (pos > 0 && pos <= 128) {
                Arrays.fill(keluar, 0, pos, 0);
                if (!amplop.adaAkhir
                        || amplop.awal != amplop.akhir) {
                    keluar[pos] *= JENDELA_HANN[0];
                    keluar[pos + 1] *= JENDELA_HANN[32];
                    keluar[pos + 2] *= JENDELA_HANN[64];
                    keluar[pos + 3] *= JENDELA_HANN[96];
                }
            }
        }
        if (amplop.adaAkhir) {
            int pos = ((amplop.akhir + 1) << 2) - geser;
            if (pos > 0 && pos <= 128) {
                keluar[pos - 4] *= JENDELA_HANN[96];
                keluar[pos - 3] *= JENDELA_HANN[64];
                keluar[pos - 2] *= JENDELA_HANN[32];
                keluar[pos - 1] *= JENDELA_HANN[0];
                Arrays.fill(keluar, pos, 128, 0);
            }
        }
    }

    private static void hasilkanNada(
            MesinAtrac3PlusKeadaan.Satuan s, int ch, int sb,
            float[] keluar, int mulai) {
        float[] wilayah1 = new float[128];
        float[] wilayah2 = new float[128];
        MesinAtrac3PlusKeadaan.GrupNada kini =
                s.kanal[ch].nadaLalu()[sb];
        MesinAtrac3PlusKeadaan.GrupNada berikut =
                s.kanal[ch].nadaKini()[sb];
        if (berikut.tertunda.adaAwal
                && berikut.tertunda.awal
                        < berikut.tertunda.akhir) {
            berikut.kini.adaAwal = true;
            berikut.kini.awal = berikut.tertunda.awal + 32;
        } else if (kini.tertunda.adaAwal) {
            berikut.kini.adaAwal = true;
            berikut.kini.awal = kini.tertunda.awal;
        } else {
            berikut.kini.adaAwal = false;
            berikut.kini.awal = 0;
        }
        if (kini.tertunda.adaAkhir
                && kini.tertunda.akhir >= berikut.kini.awal) {
            berikut.kini.adaAkhir = true;
            berikut.kini.akhir = kini.tertunda.akhir;
        } else if (berikut.tertunda.adaAkhir) {
            berikut.kini.adaAkhir = true;
            berikut.kini.akhir = berikut.tertunda.akhir + 32;
        } else {
            berikut.kini.adaAkhir = false;
            berikut.kini.akhir = 64;
        }
        boolean wilayah1Bunyi = kini.kini.akhir >= 32;
        boolean wilayah2Bunyi = berikut.kini.awal < 32;
        if (kini.jumlah > 0 && wilayah1Bunyi)
            sintesisGelombang(s.gelombangLalu(), kini,
                    kini.kini,
                    s.gelombangLalu().balikFase[sb] != 0
                            && ch != 0,
                    128, wilayah1);
        if (berikut.jumlah > 0 && wilayah2Bunyi)
            sintesisGelombang(s.gelombang(), berikut,
                    berikut.kini,
                    s.gelombang().balikFase[sb] != 0 && ch != 0,
                    0, wilayah2);
        if (kini.jumlah > 0 && berikut.jumlah > 0
                && wilayah1Bunyi && wilayah2Bunyi) {
            for (int i = 0; i < 128; i++) {
                wilayah1[i] *= JENDELA_HANN[128 + i];
                wilayah2[i] *= JENDELA_HANN[i];
            }
        } else {
            if (kini.jumlah > 0 && !kini.kini.adaAkhir)
                for (int i = 0; i < 128; i++)
                    wilayah1[i] *= JENDELA_HANN[128 + i];
            if (berikut.jumlah > 0 && !berikut.kini.adaAwal)
                for (int i = 0; i < 128; i++)
                    wilayah2[i] *= JENDELA_HANN[i];
        }
        for (int i = 0; i < 128; i++)
            keluar[mulai + i] += wilayah1[i] + wilayah2[i];
    }

    private static int mod23(int v) {
        int r = v % 23;
        return r < 0 ? r + 23 : r;
    }

    private static void ipqf(MesinAtrac3PlusKeadaan.Kanal k,
            float[] masuk, float[] keluar) {
        Arrays.fill(keluar, 0);
        float[] koef = new float[16];
        for (int sampel = 0; sampel < 128; sampel++) {
            for (int sb = 0; sb < 16; sb++)
                koef[sb] = masuk[sb * 128 + sampel];
            float[] x = MesinAacSintesis.imdct(koef);
            // Separuh tengah IMDCT 16, skala format
            // 32/32768: hasil AAC dibagi -128.
            float[] dct = new float[16];
            for (int i = 0; i < 16; i++)
                dct[i] = -x[i + 8] / 128f;
            for (int i = 0; i < 8; i++) {
                k.ipqf1[k.ipqfPos][i] = dct[i + 8];
                k.ipqf2[k.ipqfPos][i] = dct[7 - i];
            }
            int posKini = k.ipqfPos;
            int posBerikut = mod23(posKini + 1);
            for (int t = 0; t < 12; t++) {
                for (int i = 0; i < 8; i++) {
                    keluar[sampel * 16 + i] +=
                            k.ipqf1[posKini][i]
                                    * MesinAtrac3PlusKeadaan
                                            .ipqf(0, t, i)
                                    + k.ipqf2[posBerikut][i]
                                            * MesinAtrac3PlusKeadaan
                                                    .ipqf(1, t, i);
                    keluar[sampel * 16 + i + 8] +=
                            k.ipqf1[posKini][7 - i]
                                    * MesinAtrac3PlusKeadaan
                                            .ipqf(0, t, i + 8)
                                    + k.ipqf2[posBerikut][7 - i]
                                            * MesinAtrac3PlusKeadaan
                                                    .ipqf(1, t,
                                                            i + 8);
                }
                posKini = mod23(posBerikut + 1);
                posBerikut = mod23(posKini + 1);
            }
            k.ipqfPos = mod23(k.ipqfPos - 1);
        }
    }
}
