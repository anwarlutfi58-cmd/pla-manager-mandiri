package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;

/**
 * Pembantu dekoder AC-3: info program, eksponen berkelompok,
 * parameter alokasi bit, delta alokasi, rematrixing, gain
 * rentang dinamis, dan campur turun Lo/Ro ke stereo.
 */
final class MesinAc3Bantu {
    private MesinAc3Bantu() {}

    static void bacaInfoProgram(MesinAc3Sintesis.Bit bit,
            boolean utama) throws IOException {
        bit.lewati(5); // dialnorm
        if (bit.baca(1) != 0) bit.lewati(8); // compr
        if (bit.baca(1) != 0) bit.lewati(8); // langcod
        if (bit.baca(1) != 0) bit.lewati(7); // mixlevel+roomtyp
    }

    static void bacaEksponenGrup(MesinAc3Sintesis.Bit bit,
            int[] eksponen, int mulai, int acuan, int grup,
            int strategi) throws IOException {
        int langkah = strategi == 1 ? 1 : strategi == 2 ? 2 : 4;
        int posisi = mulai;
        int nilai = acuan;
        for (int g = 0; g < grup; g++) {
            int kode = bit.baca(7);
            if (kode > 124)
                throw new IOException("Grup eksponen AC-3 tidak sah");
            int[] beda = {kode / 25 - 2, (kode % 25) / 5 - 2,
                    kode % 5 - 2};
            for (int d : beda) {
                nilai += d;
                if (nilai < 0) nilai = 0;
                if (nilai > 24) nilai = 24;
                for (int r = 0; r < langkah && posisi < 256; r++)
                    eksponen[posisi++] = nilai;
            }
        }
    }

    static MesinAc3Alokasi.Parameter parameter(MesinAc3Keadaan k,
            int siapa) {
        MesinAc3Alokasi.Parameter p = new MesinAc3Alokasi.Parameter();
        p.fscod = k.fscod;
        p.luruhLambat = MesinAc3Tabel.LURUH_LAMBAT[k.sdcycod];
        p.luruhCepat = MesinAc3Tabel.LURUH_CEPAT[k.fdcycod];
        p.gainLambat = MesinAc3Tabel.GAIN_LAMBAT[k.sgaincod];
        p.lututDb = MesinAc3Tabel.LUTUT_DB[k.dbpbcod];
        p.lantai = MesinAc3Tabel.LANTAI[k.floorcod];
        int halus = siapa == 5 ? k.cplfsnroffst
                : siapa == 6 ? k.lfefsnroffst : k.fsnroffst[siapa];
        int gain = siapa == 5 ? k.cplfgaincod
                : siapa == 6 ? k.lfefgaincod : k.fgaincod[siapa];
        p.gainCepat = MesinAc3Tabel.GAIN_CEPAT[gain];
        p.geserSnr = (((k.csnroffst - 15) << 4) + halus) << 2;
        p.bocorCepat = (k.cplfleak << 8) + 768;
        p.bocorLambat = (k.cplsleak << 8) + 768;
        int indeksDelta = siapa == 5 ? 5 : siapa;
        int keadaanDelta = siapa == 5 ? k.cpldeltbae
                : siapa == 6 ? 2 : k.deltbae[siapa];
        p.deltaDipakai = keadaanDelta == 0 || keadaanDelta == 1;
        if (siapa != 6 && k.deltaOffset[indeksDelta] != null) {
            p.deltaOffset = k.deltaOffset[indeksDelta];
            p.deltaPanjang = k.deltaPanjang[indeksDelta];
            p.deltaNilai = k.deltaNilai[indeksDelta];
        }
        return p;
    }

    static void bacaDelta(MesinAc3Sintesis.Bit bit,
            MesinAc3Keadaan k, int blok) throws IOException {
        if (bit.baca(1) == 0) {
            if (blok == 0) {
                k.cpldeltbae = 2;
                Arrays.fill(k.deltbae, 2);
            }
            return;
        }
        if (k.coupling) k.cpldeltbae = bit.baca(2);
        for (int ch = 0; ch < k.nfchans; ch++)
            k.deltbae[ch] = bit.baca(2);
        boolean reserved = k.coupling && k.cpldeltbae == 3;
        for (int ch = 0; ch < k.nfchans; ch++)
            reserved |= k.deltbae[ch] == 3;
        if (reserved)
            throw new IOException(
                    "Keadaan delta alokasi AC-3 reserved");
        if (k.coupling && k.cpldeltbae == 1)
            bacaSegmenDelta(bit, k, 5);
        for (int ch = 0; ch < k.nfchans; ch++)
            if (k.deltbae[ch] == 1) bacaSegmenDelta(bit, k, ch);
    }

    static void bacaSegmenDelta(MesinAc3Sintesis.Bit bit,
            MesinAc3Keadaan k, int siapa) throws IOException {
        int jumlah = bit.baca(3) + 1;
        k.deltaOffset[siapa] = new int[jumlah];
        k.deltaPanjang[siapa] = new int[jumlah];
        k.deltaNilai[siapa] = new int[jumlah];
        for (int i = 0; i < jumlah; i++) {
            k.deltaOffset[siapa][i] = bit.baca(5);
            k.deltaPanjang[siapa][i] = bit.baca(4);
            k.deltaNilai[siapa][i] = bit.baca(3);
        }
    }

    static void rematriks(MesinAc3Keadaan k, double[][] koef) {
        int[][] band = {{13, 25}, {25, 37}, {37, 61}, {61, 253}};
        int jumlah = !k.coupling || k.couplingMulai > 2 ? 4
                : k.couplingMulai > 0 ? 3 : 2;
        if (k.coupling && jumlah == 4)
            band[3][1] = k.couplingMulai * 12 + 37;
        if (k.coupling && jumlah == 3)
            band[2][1] = k.couplingMulai * 12 + 37;
        int batas = Math.min(k.akhirMantissa[0], k.akhirMantissa[1]);
        if (k.coupling) batas = Math.max(batas,
                Math.min(253, (k.couplingAkhir + 3) * 12 + 37));
        for (int i = 0; i < jumlah; i++) {
            if (!k.rematriks[i]) continue;
            int akhir = Math.min(band[i][1], batas);
            for (int bin = band[i][0]; bin < akhir; bin++) {
                double kiri = koef[0][bin];
                double kanan = koef[1][bin];
                koef[0][bin] = kiri + kanan;
                koef[1][bin] = kiri - kanan;
            }
        }
    }

    static double gainDinamis(int kode) {
        if (kode == 0) return 1;
        int x = kode >> 5;
        if (x >= 4) x -= 8;
        double y = (32 + (kode & 31)) / 64.0;
        return Math.pow(2, x + 1) * y;
    }

    static float[] campurTurun(MesinAc3Keadaan k, float[][] kanal) {
        float[] keluar = new float[512];
        double[][] koef = koefisienCampur(k);
        double skala = 1;
        if (k.nfchans > 2) {
            double jumlahKiri = 0, jumlahKanan = 0;
            for (int ch = 0; ch < k.nfchans; ch++) {
                jumlahKiri += Math.abs(koef[ch][0]);
                jumlahKanan += Math.abs(koef[ch][1]);
            }
            if (k.lfe) {
                jumlahKiri += 0.7071;
                jumlahKanan += 0.7071;
            }
            skala = 1 / Math.max(jumlahKiri, jumlahKanan);
        }
        for (int i = 0; i < 256; i++) {
            double kiri = 0, kanan = 0;
            for (int ch = 0; ch < k.nfchans; ch++) {
                kiri += kanal[ch][i] * koef[ch][0];
                kanan += kanal[ch][i] * koef[ch][1];
            }
            if (k.lfe && kanal[5] != null) {
                kiri += kanal[5][i] * 0.7071;
                kanan += kanal[5][i] * 0.7071;
            }
            keluar[i * 2] = MesinDekodePcm.jepit((float) (kiri * skala));
            keluar[i * 2 + 1] = MesinDekodePcm.jepit(
                    (float) (kanan * skala));
        }
        return keluar;
    }

    static double[][] koefisienCampur(MesinAc3Keadaan k) {
        double c = k.campurTengah;
        double s = k.campurBelakang;
        switch (k.acmod) {
            case 0: case 2:
                return new double[][]{{1, 0}, {0, 1}};
            case 1:
                return new double[][]{{0.7071, 0.7071}};
            case 3:
                return new double[][]{{1, 0}, {c, c}, {0, 1}};
            case 4:
                return new double[][]{{1, 0}, {0, 1},
                        {0.7071 * s, 0.7071 * s}};
            case 5:
                return new double[][]{{1, 0}, {c, c}, {0, 1},
                        {0.7071 * s, 0.7071 * s}};
            case 6:
                return new double[][]{{1, 0}, {0, 1}, {s, 0}, {0, s}};
            default:
                return new double[][]{{1, 0}, {c, c}, {0, 1},
                        {s, 0}, {0, s}};
        }
    }
}
