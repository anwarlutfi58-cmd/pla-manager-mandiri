package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * Parametric Stereo (HE-AAC v2) tulisan sendiri: uraian
 * ps_data (kepala, envelope, IID/ICC selisih frekuensi/
 * waktu, ekstensi IPD/OPD) menurut sintaks ISO/IEC
 * 14496-3, lalu sintesis stereo dari subband QMF SBR mono
 * dengan matriks campur IID/ICC dan sinyal terdekorelasi
 * dari riwayat subband tertunda berputar fase. Tabel
 * Huffman dan kuantisasi konstanta format di MesinPsTabel.
 * Kegagalan uraian mengembalikan null; pemanggil lalu
 * membunyikan mono SBR apa adanya.
 */
final class MesinPs {
    private MesinPs() {}

    /** Keadaan PS antar-bingkai. */
    static final class Keadaan {
        boolean iidAktif, iccAktif, extAktif, faseAktif;
        int modeIid = 1, modeIcc = 1;
        int[] iidLama, iccLama, ipdLama, opdLama;
        final float[][] sejarahRe = new float[128][64];
        final float[][] sejarahIm = new float[128][64];
        long slotTotal;
    }

    private static final Map<Integer, Integer>[] PETA = buatPeta();

    @SuppressWarnings("unchecked")
    private static Map<Integer, Integer>[] buatPeta() {
        Map<Integer, Integer>[] peta =
                new Map[MesinPsTabel.HUFF.length];
        for (int t = 0; t < peta.length; t++) {
            peta[t] = new HashMap<>();
            int kode = 0, panjangLama = MesinPsTabel.HUFF[t][0][1];
            for (int[] pasangan : MesinPsTabel.HUFF[t]) {
                int panjang = pasangan[1];
                if (panjang > panjangLama)
                    kode <<= panjang - panjangLama;
                else if (panjang < panjangLama)
                    kode >>= panjangLama - panjang;
                peta[t].put((panjang << 24) | kode, pasangan[0]);
                kode++;
                panjangLama = panjang;
            }
        }
        return peta;
    }

    private static int huffman(MesinAacBit.Bit br, int tabel)
            throws IOException {
        int kode = 0;
        for (int panjang = 1; panjang <= 20; panjang++) {
            kode = (kode << 1) | br.ambil(1);
            Integer simbol = PETA[tabel].get((panjang << 24) | kode);
            if (simbol != null)
                return simbol + MesinPsTabel.GESER[tabel];
        }
        throw new IOException("Kode Huffman PS tidak dikenal");
    }

    /** Parameter satu bingkai hasil uraian ps_data. */
    private static final class Param {
        int numEnv;
        int[] batas;
        int[][] iid, icc, ipd, opd;
    }

    /**
     * Terapkan PS ke subband SBR mono y[slot][band] dan
     * sintesiskan stereo 2048 sampel per kanal. Null bila
     * ps_data tidak terurai.
     */
    static float[][] prosesSubband(MesinSbrSintesis.Keadaan keadaan,
                                   MesinSbr.Unsur u,
                                   float[][] yRe, float[][] yIm) {
        if (keadaan.ps == null) keadaan.ps = new Keadaan();
        Keadaan ps = keadaan.ps;
        Param param;
        try {
            param = urai(ps, u);
        } catch (Exception e) {
            return null;
        }
        float[][] kiriRe = new float[32][64];
        float[][] kiriIm = new float[32][64];
        float[][] kananRe = new float[32][64];
        float[][] kananIm = new float[32][64];
        int bandIid = MesinPsTabel.BAND_MODE[ps.modeIid & 5];
        int bandIcc = MesinPsTabel.BAND_MODE[ps.modeIcc & 5];
        int bandFase = MesinPsTabel.BAND_FASE_MODE[ps.modeIid & 5];
        boolean halus = ps.modeIid >= 3;
        for (int l = 0; l < 32; l++) {
            int cincin = (int) ((ps.slotTotal + l) & 127);
            System.arraycopy(yRe[l], 0, ps.sejarahRe[cincin], 0, 64);
            System.arraycopy(yIm[l], 0, ps.sejarahIm[cincin], 0, 64);
            int env = envelopeUntuk(param, l);
            double campur = campurWaktu(param, env, l);
            for (int k = 0; k < 64; k++) {
                double iidDb = nilaiWaktu(param.iid, ps.iidLama,
                        env, campur, k, bandIid,
                        halus ? MesinPsTabel.IID_HALUS
                                : MesinPsTabel.IID_KASAR,
                        halus ? 15 : 7);
                double rho = nilaiWaktu(param.icc, ps.iccLama,
                        env, campur, k, bandIcc,
                        MesinPsTabel.ICC, 0);
                double rasio = Math.pow(10.0, iidDb / 20.0);
                double penyebut = Math.sqrt(1 + rasio * rasio);
                double gainKiri = Math.sqrt(2) * rasio / penyebut;
                double gainKanan = Math.sqrt(2) / penyebut;
                rho = Math.max(-0.5, Math.min(1.0, rho));
                double a = Math.sqrt((1 + rho) / 2);
                double b = Math.sqrt((1 - rho) / 2);
                double[] d = terdekorelasi(ps, l, k);
                double sRe = yRe[l][k], sIm = yIm[l][k];
                double lRe = gainKiri * (a * sRe + b * d[0]);
                double lIm = gainKiri * (a * sIm + b * d[1]);
                double rRe = gainKanan * (a * sRe - b * d[0]);
                double rIm = gainKanan * (a * sIm - b * d[1]);
                if (ps.faseAktif && param.ipd != null) {
                    double ipd = nilaiFase(param.ipd, ps.ipdLama,
                            env, campur, k, bandFase);
                    double opd = nilaiFase(param.opd, ps.opdLama,
                            env, campur, k, bandFase);
                    double[] kiri = putar(lRe, lIm,
                            (opd + ipd / 2) * Math.PI / 4);
                    double[] kanan = putar(rRe, rIm,
                            (opd - ipd / 2) * Math.PI / 4);
                    lRe = kiri[0]; lIm = kiri[1];
                    rRe = kanan[0]; rIm = kanan[1];
                }
                kiriRe[l][k] = (float) lRe;
                kiriIm[l][k] = (float) lIm;
                kananRe[l][k] = (float) rRe;
                kananIm[l][k] = (float) rIm;
            }
        }
        ps.slotTotal += 32;
        ps.iidLama = param.iid[param.numEnv - 1];
        ps.iccLama = param.icc[param.numEnv - 1];
        if (param.ipd != null) {
            ps.ipdLama = param.ipd[param.numEnv - 1];
            ps.opdLama = param.opd[param.numEnv - 1];
        }
        return new float[][]{
                MesinSbrQmf.sintesis(keadaan.qmf[0], kiriRe, kiriIm),
                MesinSbrQmf.sintesis(keadaan.qmf[1], kananRe, kananIm)};
    }

    private static int envelopeUntuk(Param param, int slot) {
        int env = 0;
        while (env < param.numEnv - 1 && slot >= param.batas[env + 1])
            env++;
        return env;
    }

    private static double campurWaktu(Param param, int env, int slot) {
        int awal = param.batas[env], akhir = param.batas[env + 1];
        if (akhir <= awal) return 1;
        return Math.min(1.0, (slot - awal + 1.0) / (akhir - awal));
    }

    private static double nilaiWaktu(int[][] nilai, int[] lama,
                                     int env, double campur, int k,
                                     int band, double[] tabel,
                                     int geserIndeks) {
        double kini = nilaiBand(nilai[env], k, band, tabel,
                geserIndeks);
        int[] sebelum = env > 0 ? nilai[env - 1] : lama;
        if (sebelum == null) return kini;
        double dulu = nilaiBand(sebelum, k, band, tabel, geserIndeks);
        return dulu + (kini - dulu) * campur;
    }

    private static double nilaiBand(int[] indeks, int k, int band,
                                    double[] tabel, int geserIndeks) {
        double posisi = MesinPsTabel.posisiParam(k, band);
        int b0 = Math.max(0, Math.min(indeks.length - 1,
                (int) Math.floor(posisi)));
        int b1 = Math.min(indeks.length - 1, b0 + 1);
        double pecahan = posisi - Math.floor(posisi);
        double v0 = tabel[Math.max(0, Math.min(tabel.length - 1,
                indeks[b0] + geserIndeks))];
        double v1 = tabel[Math.max(0, Math.min(tabel.length - 1,
                indeks[b1] + geserIndeks))];
        return v0 + (v1 - v0) * pecahan;
    }

    private static double nilaiFase(int[][] nilai, int[] lama,
                                    int env, double campur, int k,
                                    int band) {
        double posisi = MesinPsTabel.posisiParam(k, band * 2 - 1)
                / 2.0;
        int b = Math.max(0, Math.min(nilai[env].length - 1,
                (int) Math.round(posisi)));
        double kini = nilai[env][b] & 7;
        int[] sebelum = env > 0 ? nilai[env - 1] : lama;
        if (sebelum == null || b >= sebelum.length) return kini;
        double dulu = sebelum[b] & 7;
        double selisih = kini - dulu;
        if (selisih > 4) selisih -= 8;
        if (selisih < -4) selisih += 8;
        return dulu + selisih * campur;
    }

    /**
     * Sinyal terdekorelasi: subband mono tertunda beberapa
     * slot (lebih lama di band rendah) dan diputar fasenya
     * per band (kuadratur plus kemiringan fase), meniru
     * peran penyaring all-pass dekorelator.
     */
    private static double[] terdekorelasi(Keadaan ps, int slot,
                                          int k) {
        int tunda = k < 2 ? 5 : k < 4 ? 4 : k < 8 ? 3
                : k < 16 ? 2 : 1;
        if (ps.slotTotal + slot < tunda) return new double[]{0, 0};
        int cincin = (int) ((ps.slotTotal + slot - tunda) & 127);
        return putar(ps.sejarahRe[cincin][k],
                ps.sejarahIm[cincin][k], k * 3.0 + Math.PI / 2);
    }

    private static double[] putar(double re, double im, double sudut) {
        double cos = Math.cos(sudut), sin = Math.sin(sudut);
        return new double[]{re * cos - im * sin,
                re * sin + im * cos};
    }

    // ===== Penguraian ps_data =====

    private static Param urai(Keadaan ps, MesinSbr.Unsur u)
            throws IOException {
        MesinAacBit.Bit br = new MesinAacBit.Bit(u.dataPs);
        if (br.ambil(1) != 0) { // enable_ps_header
            ps.iidAktif = br.ambil(1) != 0;
            if (ps.iidAktif) ps.modeIid = br.ambil(3);
            ps.iccAktif = br.ambil(1) != 0;
            if (ps.iccAktif) ps.modeIcc = br.ambil(3);
            ps.extAktif = br.ambil(1) != 0;
            if (ps.modeIid > 5 || ps.modeIcc > 5)
                throw new IOException("Mode PS tidak dikenal");
        }
        Param param = new Param();
        int bandIid = MesinPsTabel.BAND_MODE[ps.modeIid & 5];
        int bandIcc = MesinPsTabel.BAND_MODE[ps.modeIcc & 5];
        if (!ps.iidAktif && !ps.iccAktif) {
            param.numEnv = 1;
            param.batas = new int[]{0, 32};
            param.iid = new int[][]{new int[bandIid]};
            param.icc = new int[][]{new int[bandIcc]};
            return param;
        }
        int kelasBingkai = br.ambil(1);
        int[][] tabelEnv = {{0, 1, 2, 4}, {1, 2, 3, 4}};
        param.numEnv = tabelEnv[kelasBingkai][br.ambil(2)];
        if (param.numEnv == 0) {
            param.numEnv = 1;
            param.batas = new int[]{0, 32};
            param.iid = new int[][]{ps.iidLama != null
                    ? ps.iidLama : new int[bandIid]};
            param.icc = new int[][]{ps.iccLama != null
                    ? ps.iccLama : new int[bandIcc]};
            bacaEkstensi(br, ps, param);
            return param;
        }
        param.batas = new int[param.numEnv + 1];
        param.batas[param.numEnv] = 32;
        if (kelasBingkai == 1) {
            for (int e = 1; e < param.numEnv; e++)
                param.batas[e] = Math.max(param.batas[e - 1] + 1,
                        Math.min(31, br.ambil(5)));
        } else {
            for (int e = 1; e < param.numEnv; e++)
                param.batas[e] = e * 32 / param.numEnv;
        }
        param.iid = new int[param.numEnv][];
        param.icc = new int[param.numEnv][];
        for (int e = 0; e < param.numEnv; e++) {
            if (ps.iidAktif) {
                boolean dt = br.ambil(1) != 0;
                int tabel = (ps.modeIid >= 3 ? 0 : 2) + (dt ? 1 : 0);
                int batas = ps.modeIid >= 3 ? 15 : 7;
                param.iid[e] = bacaDelta(br, tabel, bandIid, dt,
                        e > 0 ? param.iid[e - 1] : ps.iidLama,
                        -batas, batas);
            } else {
                param.iid[e] = new int[bandIid];
            }
            if (ps.iccAktif) {
                boolean dt = br.ambil(1) != 0;
                param.icc[e] = bacaDelta(br, 4 + (dt ? 1 : 0),
                        bandIcc, dt,
                        e > 0 ? param.icc[e - 1] : ps.iccLama, 0, 7);
            } else {
                param.icc[e] = new int[bandIcc];
            }
        }
        bacaEkstensi(br, ps, param);
        return param;
    }

    private static int[] bacaDelta(MesinAacBit.Bit br, int tabel,
                                   int band, boolean dt, int[] lama,
                                   int min, int maks)
            throws IOException {
        int[] nilai = new int[band];
        for (int b = 0; b < band; b++) {
            int delta = huffman(br, tabel);
            int dasar = dt ? nilaiLama(lama, b, band)
                    : b > 0 ? nilai[b - 1] : 0;
            nilai[b] = Math.max(min, Math.min(maks, dasar + delta));
        }
        return nilai;
    }

    private static int nilaiLama(int[] lama, int b, int band) {
        if (lama == null || lama.length == 0) return 0;
        if (lama.length == band) return lama[b];
        return lama[Math.min(lama.length - 1,
                b * lama.length / Math.max(1, band))];
    }

    /**
     * Ekstensi PS id 0 membawa enable_ipdopd dan vektor
     * IPD/OPD per envelope. Kegagalan di sini tidak
     * menggagalkan IID/ICC yang sudah terurai.
     */
    private static void bacaEkstensi(MesinAacBit.Bit br, Keadaan ps,
                                     Param param) {
        if (!ps.extAktif) return;
        try {
            int hitung = br.ambil(4);
            if (hitung == 15) hitung += br.ambil(8);
            if (hitung <= 0 || br.ambil(2) != 0) return;
            ps.faseAktif = br.ambil(1) != 0;
            if (!ps.faseAktif) return;
            int bandFase = MesinPsTabel.BAND_FASE_MODE[ps.modeIid & 5];
            param.ipd = new int[param.numEnv][];
            param.opd = new int[param.numEnv][];
            for (int e = 0; e < param.numEnv; e++) {
                boolean dtIpd = br.ambil(1) != 0;
                param.ipd[e] = bacaDeltaFase(br, 6 + (dtIpd ? 1 : 0),
                        bandFase, dtIpd,
                        e > 0 ? param.ipd[e - 1] : ps.ipdLama);
                boolean dtOpd = br.ambil(1) != 0;
                param.opd[e] = bacaDeltaFase(br, 8 + (dtOpd ? 1 : 0),
                        bandFase, dtOpd,
                        e > 0 ? param.opd[e - 1] : ps.opdLama);
            }
        } catch (Exception e) {
            param.ipd = null;
            param.opd = null;
            ps.faseAktif = false;
        }
    }

    private static int[] bacaDeltaFase(MesinAacBit.Bit br, int tabel,
                                       int band, boolean dt,
                                       int[] lama) throws IOException {
        int[] nilai = new int[band];
        for (int b = 0; b < band; b++) {
            int delta = huffman(br, tabel);
            int dasar = dt ? nilaiLama(lama, b, band)
                    : b > 0 ? nilai[b - 1] : 0;
            nilai[b] = (dasar + delta) & 7;
        }
        return nilai;
    }
}
