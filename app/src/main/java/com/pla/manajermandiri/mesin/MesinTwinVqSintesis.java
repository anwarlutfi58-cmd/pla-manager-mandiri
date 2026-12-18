package com.pla.manajermandiri.mesin;

/**
 * Amplop LPC dan IMDCT berjendela TwinVQ tulisan
 * sendiri (lanjutan MesinTwinVq): amplop dievaluasi
 * sebagian lalu diinterpolasi, IMDCT setengah panjang
 * memakai IMDCT AAC yang sudah ada, jendela sinus
 * tumpang-tindih antar-bingkai.
 */
final class MesinTwinVqSintesis {
    private MesinTwinVqSintesis() {}

    private static final int[] WTYPE_KE_WSIZE =
            {0, 0, 2, 2, 2, 1, 0, 1, 1};

    private static float evaluasiSpektrumLpc(float[] lsp,
            float cosNilai, int orde) {
        float p = 0.5f, q = 0.5f;
        float duaCos = 2 * cosNilai;
        for (int j = 0; j + 1 < orde; j += 4) {
            q *= lsp[j] - duaCos;
            p *= lsp[j + 1] - duaCos;
            q *= lsp[j + 2] - duaCos;
            p *= lsp[j + 3] - duaCos;
        }
        p *= p * (2 - duaCos);
        q *= q * (2 + duaCos);
        return 0.5f / (p + q);
    }

    private static void interpolasi(float[] keluar, int off,
            float v1, float v2, int ukuran) {
        float langkah = (v1 - v2) / (ukuran + 1);
        for (int i = 0; i < ukuran; i++) {
            v2 += langkah;
            keluar[off + i] = v2;
        }
    }

    private static float ambilCos(int idx, int bagian,
            float[] cosTab, int ukuran) {
        return bagian != 0 ? -cosTab[ukuran - idx - 1]
                : cosTab[idx];
    }

    private static void evaluasiAtauInterpolasi(
            MesinTwinVq.Keadaan k, int ftype, float[] keluar,
            int off, float[] masuk, int ukuran, int langkah,
            int bagian) {
        float[] cosTab = k.cosTab[ftype];
        for (int i = 0; i < ukuran; i += langkah)
            keluar[off + i] = evaluasiSpektrumLpc(masuk,
                    ambilCos(i, bagian, cosTab, ukuran),
                    k.moda[3]);
        for (int i = langkah; i <= ukuran - 2 * langkah;
                i += langkah) {
            if (keluar[off + i + langkah]
                    + keluar[off + i - langkah]
                    > 1.95f * keluar[off + i]
                    || keluar[off + i + langkah]
                            >= keluar[off + i - langkah]) {
                interpolasi(keluar, off + i - langkah + 1,
                        keluar[off + i],
                        keluar[off + i - langkah], langkah - 1);
            } else {
                keluar[off + i - langkah / 2] =
                        evaluasiSpektrumLpc(masuk,
                                ambilCos(i - langkah / 2, bagian,
                                        cosTab, ukuran),
                                k.moda[3]);
                interpolasi(keluar, off + i - langkah + 1,
                        keluar[off + i - langkah / 2],
                        keluar[off + i - langkah],
                        langkah / 2 - 1);
                interpolasi(keluar,
                        off + i - langkah / 2 + 1,
                        keluar[off + i],
                        keluar[off + i - langkah / 2],
                        langkah / 2 - 1);
            }
        }
        interpolasi(keluar, off + ukuran - 2 * langkah + 1,
                keluar[off + ukuran - langkah],
                keluar[off + ukuran - 2 * langkah], langkah - 1);
    }

    private static void evaluasiDuaBagian(MesinTwinVq.Keadaan k,
            int ftype, float[] masuk, float[] lpc, int ukuran,
            int langkah) {
        evaluasiAtauInterpolasi(k, ftype, lpc, 0, masuk,
                ukuran / 2, langkah, 0);
        evaluasiAtauInterpolasi(k, ftype, lpc, ukuran / 2, masuk,
                ukuran / 2, 2 * langkah, 1);
        interpolasi(lpc, ukuran / 2 - langkah + 1,
                lpc[ukuran / 2], lpc[ukuran / 2 - langkah],
                langkah);
        for (int i = 0; i < 2 * langkah - 1; i++)
            lpc[ukuran - 2 * langkah + 1 + i] =
                    lpc[ukuran - 2 * langkah];
    }

    static void spektrumLpcBalik(MesinTwinVq.Keadaan k,
            float[] lsp, int ftype, float[] lpc) {
        int ukuran = k.ukuran / k.sub(ftype);
        for (int i = 0; i < k.moda[3]; i++)
            lsp[i] = (float) (2 * Math.cos(lsp[i]));
        switch (ftype) {
            case MesinTwinVq.PANJANG:
                evaluasiDuaBagian(k, ftype, lsp, lpc, ukuran, 8);
                break;
            case MesinTwinVq.SEDANG:
                evaluasiDuaBagian(k, ftype, lsp, lpc, ukuran, 2);
                break;
            default: {
                int ukuranS = k.ukuran
                        / k.sub(MesinTwinVq.PENDEK);
                for (int i = 0; i < ukuranS / 2; i++) {
                    float cosI = k.cosTab[0][i];
                    lpc[i] = evaluasiSpektrumLpc(lsp, cosI,
                            k.moda[3]);
                    lpc[ukuranS - i - 1] = evaluasiSpektrumLpc(
                            lsp, -cosI, k.moda[3]);
                }
                break;
            }
        }
    }

    static float[] keluaran(MesinTwinVq.Keadaan k, int ftype,
            int tipeJendela) {
        int posisiLama = k.posisiBlokTerakhir[0];
        for (int ch = 0; ch < k.kanal; ch++)
            imdctJendela(k, ftype, tipeJendela, ch, posisiLama);
        int ukuran2 = k.posisiBlokTerakhir[0];
        int ukuran1 = k.ukuran - ukuran2;
        float[][] kanalKeluar = new float[k.kanal][k.ukuran];
        for (int ch = 0; ch < k.kanal; ch++) {
            System.arraycopy(k.bingkaiLalu,
                    posisiLama + 2 * ch * k.ukuran,
                    kanalKeluar[ch], 0, ukuran1);
            System.arraycopy(k.bingkaiKini, 2 * ch * k.ukuran,
                    kanalKeluar[ch], ukuran1, ukuran2);
        }
        if (k.kanal == 2)
            for (int i = 0; i < k.ukuran; i++) {
                float t = kanalKeluar[1][i];
                kanalKeluar[1][i] = kanalKeluar[0][i] - t;
                kanalKeluar[0][i] += t;
            }
        float[] hasil = new float[k.ukuran * k.kanal];
        for (int i = 0; i < k.ukuran; i++)
            for (int ch = 0; ch < k.kanal; ch++)
                hasil[i * k.kanal + ch] = kanalKeluar[ch][i];
        return hasil;
    }

    private static void imdctJendela(MesinTwinVq.Keadaan k,
            int ftype, int tipeJendela, int ch, int posisiLama) {
        int ukuranBlok = k.ukuran / k.sub(ftype);
        int[] ukuranTipe = {
            k.ukuran / k.sub(MesinTwinVq.PANJANG),
            k.ukuran / k.sub(MesinTwinVq.SEDANG),
            k.ukuran / (k.sub(MesinTwinVq.PENDEK) * 2)};
        float[] buf = new float[k.ukuran];
        // IMDCT setengah panjang format ini adalah paruh
        // tengah IMDCT penuh, berskala akar(1/blok)/32768
        // terhadap jumlah kosinusnya (IMDCT AAC berskala
        // 2/blok, jadi faktornya blok/2 kali itu).
        double faktor = Math.sqrt(1.0 / ukuranBlok) / 32768
                * (ukuranBlok / 2.0);
        int keluarPos = 2 * ch * k.ukuran;
        int prevPos = posisiLama + 2 * ch * k.ukuran
                + (k.ukuran - ukuranBlok) / 2;
        boolean prevDariBuf = false;
        int wsizePertama = ukuranTipe[WTYPE_KE_WSIZE[tipeJendela]];
        for (int j = 0; j < k.sub(ftype); j++) {
            int subWtype = ftype == MesinTwinVq.SEDANG
                    ? 8 : tipeJendela;
            if (j == 0 && tipeJendela == 4) subWtype = 4;
            else if (j == k.sub(ftype) - 1 && tipeJendela == 7)
                subWtype = 7;
            int wsize = ukuranTipe[WTYPE_KE_WSIZE[subWtype]];
            float[] koef = new float[ukuranBlok];
            System.arraycopy(k.spektrum,
                    ch * k.ukuran + ukuranBlok * j, koef, 0,
                    ukuranBlok);
            float[] x = MesinAacSintesis.imdct(koef);
            for (int i = 0; i < ukuranBlok; i++)
                buf[ukuranBlok * j + i] =
                        (float) (x[i + ukuranBlok / 2] * faktor);
            // Jendela sinus tumpang-tindih.
            int len = wsize / 2;
            float[] src0 = prevDariBuf ? buf : k.bingkaiLalu;
            int src0Pos = prevPos + (ukuranBlok - wsize) / 2;
            for (int p = 0; p < len; p++) {
                float winP = (float) Math.sin((p + 0.5)
                        * Math.PI / (2.0 * wsize));
                float winCermin = (float) Math.cos((p + 0.5)
                        * Math.PI / (2.0 * wsize));
                float s0 = src0[src0Pos + p];
                float s1 = buf[ukuranBlok * j + len - 1 - p];
                k.bingkaiKini[keluarPos + p] =
                        s0 * winCermin - s1 * winP;
                k.bingkaiKini[keluarPos + 2 * len - 1 - p] =
                        s0 * winP + s1 * winCermin;
            }
            keluarPos += wsize;
            System.arraycopy(buf, ukuranBlok * j + wsize / 2,
                    k.bingkaiKini, keluarPos,
                    ukuranBlok - wsize / 2);
            keluarPos += ftype == MesinTwinVq.SEDANG
                    ? (ukuranBlok - wsize) / 2
                    : ukuranBlok - wsize;
            prevPos = ukuranBlok * j + ukuranBlok / 2;
            prevDariBuf = true;
        }
        k.posisiBlokTerakhir[ch] = (k.ukuran + wsizePertama) / 2;
    }
}
