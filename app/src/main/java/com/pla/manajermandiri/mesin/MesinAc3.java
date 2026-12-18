package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;

/**
 * Dekoder AC-3 (Dolby Digital) tulisan sendiri dari nol menurut
 * ATSC A/52: syncframe, BSI, enam blok audio, coupling,
 * rematrixing, eksponen, alokasi bit parametrik, mantissa,
 * dither, rentang dinamis, IMDCT blok panjang/pendek, dan
 * campur turun Lo/Ro ke stereo. E-AC-3 (bsid di atas 8)
 * disebut apa adanya, tidak diklaim sebagai AC-3 biasa.
 */
final class MesinAc3 {
    private MesinAc3() {}

    private static final int[] JUMLAH_KANAL = {2, 1, 2, 3, 3, 4, 4, 5};
    private static final double[] CAMPUR_TENGAH = {
        0.7071, 0.5946, 0.5, 0.5946};
    private static final double[] CAMPUR_BELAKANG = {
        0.7071, 0.5, 0.0, 0.5};

    private final double[][] tunda = new double[6][256];
    private int modeTunda = -1;
    private long acak = 0x2545F4914F6CDD1DL;

    static MesinDekodePcm.Hasil dekode(byte[] b, int mulai,
            int panjang, String wadah) throws IOException {
        MesinAc3 dekoder = new MesinAc3();
        float[] keluar = new float[8192];
        int jumlah = 0;
        int fs = 0, kanalAsli = 0, bingkai = 0;
        int akhir = Math.min(b.length, mulai + panjang);
        int pos = mulai;
        while (pos + 6 <= akhir) {
            if ((b[pos] & 0xFF) != 0x0B || (b[pos + 1] & 0xFF) != 0x77) {
                pos++;
                continue;
            }
            int fscod = (b[pos + 4] >> 6) & 3;
            int kodeUkuran = b[pos + 4] & 0x3F;
            if (fscod == 3 || kodeUkuran >= 38) {
                pos++;
                continue;
            }
            int panjangBingkai = MesinAc3Tabel.KATA_BINGKAI[fscod]
                    [kodeUkuran] * 2;
            if (pos + panjangBingkai > akhir) break;
            HasilBingkai h = dekoder.dekodeBingkai(
                    b, pos, panjangBingkai, fscod);
            if (fs == 0) {
                fs = h.fs;
                kanalAsli = h.kanalAsli;
            }
            if (jumlah + h.pcm.length > keluar.length)
                keluar = Arrays.copyOf(keluar,
                        Math.max(keluar.length * 2,
                                jumlah + h.pcm.length));
            System.arraycopy(h.pcm, 0, keluar, jumlah, h.pcm.length);
            jumlah += h.pcm.length;
            bingkai++;
            pos += panjangBingkai;
        }
        if (bingkai == 0)
            throw new IOException(wadah
                    + " AC-3 tidak ditemukan syncframe yang sah");
        MesinDekodePcm.Hasil hasil = new MesinDekodePcm.Hasil();
        hasil.pcm = Arrays.copyOf(keluar, jumlah);
        hasil.fs = fs;
        hasil.kanalAsli = kanalAsli;
        hasil.format = wadah + " AC-3 " + kanalAsli + " kanal";
        return hasil;
    }

    private static final class HasilBingkai {
        float[] pcm;
        int fs;
        int kanalAsli;
    }

    private HasilBingkai dekodeBingkai(byte[] b, int mulai,
            int panjang, int fscod) throws IOException {
        MesinAc3Sintesis.Bit bit = new MesinAc3Sintesis.Bit(
                b, mulai, mulai + panjang);
        bit.lewati(16 + 16 + 2 + 6);
        MesinAc3Keadaan k = new MesinAc3Keadaan();
        k.fscod = fscod;
        int bsid = bit.baca(5);
        if (bsid > 8)
            throw new IOException("Aliran ini E-AC-3/AC-3 Annex "
                    + "(bsid " + bsid + "), bukan AC-3 biasa");
        bit.lewati(3); // bsmod
        k.acmod = bit.baca(3);
        k.nfchans = JUMLAH_KANAL[k.acmod];
        if ((k.acmod & 1) != 0 && k.acmod != 1)
            k.campurTengah = CAMPUR_TENGAH[bit.baca(2)];
        if ((k.acmod & 4) != 0)
            k.campurBelakang = CAMPUR_BELAKANG[bit.baca(2)];
        if (k.acmod == 2) bit.lewati(2); // dsurmod
        k.lfe = bit.baca(1) != 0;
        MesinAc3Bantu.bacaInfoProgram(bit, true);
        if (k.acmod == 0) MesinAc3Bantu.bacaInfoProgram(bit, false);
        bit.lewati(2); // copyrightb, origbs
        if (bit.baca(1) != 0) bit.lewati(14);
        if (bit.baca(1) != 0) bit.lewati(14);
        if (bit.baca(1) != 0) bit.lewati((bit.baca(6) + 1) * 8);

        int mode = k.acmod * 2 + (k.lfe ? 1 : 0);
        if (mode != modeTunda) {
            for (double[] d : tunda) Arrays.fill(d, 0);
            modeTunda = mode;
        }
        float[] keluar = new float[6 * 256 * 2];
        for (int blok = 0; blok < 6; blok++) {
            float[] stereo = dekodeBlok(bit, k, blok);
            System.arraycopy(stereo, 0, keluar, blok * 512, 512);
        }
        HasilBingkai h = new HasilBingkai();
        h.pcm = keluar;
        h.fs = MesinAc3Tabel.LAJU[fscod];
        h.kanalAsli = k.nfchans + (k.lfe ? 1 : 0);
        return h;
    }

    private float[] dekodeBlok(MesinAc3Sintesis.Bit bit, MesinAc3Keadaan k,
            int blok) throws IOException {
        boolean[] blokPendek = new boolean[k.nfchans];
        boolean[] dither = new boolean[k.nfchans];
        for (int ch = 0; ch < k.nfchans; ch++)
            blokPendek[ch] = bit.baca(1) != 0;
        for (int ch = 0; ch < k.nfchans; ch++)
            dither[ch] = bit.baca(1) != 0;
        if (bit.baca(1) != 0) k.dynrng = bit.baca(8);
        else if (blok == 0) k.dynrng = 0;
        if (k.acmod == 0) {
            if (bit.baca(1) != 0) k.dynrng2 = bit.baca(8);
            else if (blok == 0) k.dynrng2 = 0;
        }

        boolean[] koordinatBaru = new boolean[5];
        if (bit.baca(1) != 0) { // cplstre
            k.coupling = bit.baca(1) != 0;
            if (k.coupling) {
                for (int ch = 0; ch < k.nfchans; ch++)
                    k.dalamCoupling[ch] = bit.baca(1) != 0;
                if (k.acmod == 2) k.faseDipakai = bit.baca(1) != 0;
                k.couplingMulai = bit.baca(4);
                k.couplingAkhir = bit.baca(4);
                int subband = 3 + k.couplingAkhir - k.couplingMulai;
                if (subband < 1 || subband > 18)
                    throw new IOException(
                            "Rentang coupling AC-3 tidak sah");
                Arrays.fill(k.strukturBand, false);
                k.jumlahBandCoupling = 1;
                for (int sb = 1; sb < subband; sb++) {
                    k.strukturBand[sb] = bit.baca(1) != 0;
                    if (!k.strukturBand[sb]) k.jumlahBandCoupling++;
                }
            }
        }
        if (k.coupling) {
            for (int ch = 0; ch < k.nfchans; ch++) {
                if (!k.dalamCoupling[ch]) continue;
                koordinatBaru[ch] = bit.baca(1) != 0;
                if (!koordinatBaru[ch]) continue;
                int master = bit.baca(2);
                int band = 0;
                for (int sb = 0; sb < 3 + k.couplingAkhir
                        - k.couplingMulai; sb++) {
                    if (sb > 0 && !k.strukturBand[sb]) band++;
                    if (sb == 0 || !k.strukturBand[sb]) {
                        int exp = bit.baca(4);
                        int mant = bit.baca(4);
                        double nilai = exp == 15 ? mant / 16.0
                                : (mant + 16) / 32.0;
                        nilai /= 1 << (exp + 3 * master);
                        k.koordinat[ch][sb] = nilai;
                    } else {
                        k.koordinat[ch][sb] = k.koordinat[ch][sb - 1];
                    }
                }
            }
            if (k.acmod == 2 && k.faseDipakai
                    && (koordinatBaru[0] || koordinatBaru[1])) {
                int band = 0;
                for (int sb = 0; sb < 3 + k.couplingAkhir
                        - k.couplingMulai; sb++) {
                    if (sb == 0 || !k.strukturBand[sb])
                        k.fase[sb] = bit.baca(1) != 0;
                    else k.fase[sb] = k.fase[sb - 1];
                    band++;
                }
            }
        }

        if (k.acmod == 2 && bit.baca(1) != 0) {
            int jumlah = !k.coupling || k.couplingMulai > 2 ? 4
                    : k.couplingMulai > 0 ? 3 : 2;
            for (int i = 0; i < jumlah; i++)
                k.rematriks[i] = bit.baca(1) != 0;
        }

        int strategiCoupling = k.coupling ? bit.baca(2) : 0;
        int[] strategi = new int[k.nfchans];
        for (int ch = 0; ch < k.nfchans; ch++) strategi[ch] = bit.baca(2);
        int strategiLfe = k.lfe ? bit.baca(1) : 0;
        for (int ch = 0; ch < k.nfchans; ch++) {
            if (strategi[ch] != 0
                    && !(k.coupling && k.dalamCoupling[ch]))
                k.kodeLebar[ch] = bit.baca(6);
        }
        int couplingMulaiBin = k.couplingMulai * 12 + 37;
        int couplingAkhirBin = (k.couplingAkhir + 3) * 12 + 37;
        // Akhir mantissa mengikuti coupling sekarang walau
        // eksponen dipakai ulang; kanal tak-coupled kembali ke
        // chbwcod terakhirnya.
        for (int ch = 0; ch < k.nfchans; ch++) {
            if (k.coupling && k.dalamCoupling[ch])
                k.akhirMantissa[ch] = couplingMulaiBin;
            else if (k.kodeLebar[ch] >= 0)
                k.akhirMantissa[ch] = Math.min(253,
                        (k.kodeLebar[ch] + 12) * 3 + 37);
        }
        if (k.coupling && strategiCoupling != 0) {
            int acuan = bit.baca(4) << 1;
            int jumlah = couplingAkhirBin - couplingMulaiBin;
            int grup = jumlah / (3 << (strategiCoupling - 1));
            MesinAc3Bantu.bacaEksponenGrup(bit, k.eksponenCoupling,
                    couplingMulaiBin, acuan, grup, strategiCoupling);
        }
        for (int ch = 0; ch < k.nfchans; ch++) {
            if (strategi[ch] == 0) continue;
            int akhir = k.akhirMantissa[ch];
            int pertama = bit.baca(4);
            k.eksponen[ch][0] = pertama;
            int grup = strategi[ch] == 1 ? (akhir - 1) / 3
                    : strategi[ch] == 2 ? (akhir + 2) / 6
                    : (akhir + 8) / 12;
            MesinAc3Bantu.bacaEksponenGrup(bit, k.eksponen[ch], 1, pertama,
                    grup, strategi[ch]);
            bit.lewati(2); // gainrng
        }
        if (k.lfe && strategiLfe != 0) {
            int pertama = bit.baca(4);
            k.eksponenLfe[0] = pertama;
            MesinAc3Bantu.bacaEksponenGrup(bit, k.eksponenLfe, 1, pertama, 2, 1);
        }

        if (bit.baca(1) != 0) { // baie
            k.sdcycod = bit.baca(2);
            k.fdcycod = bit.baca(2);
            k.sgaincod = bit.baca(2);
            k.dbpbcod = bit.baca(2);
            k.floorcod = bit.baca(3);
        }
        if (bit.baca(1) != 0) { // snroffste
            k.csnroffst = bit.baca(6);
            if (k.coupling) {
                k.cplfsnroffst = bit.baca(4);
                k.cplfgaincod = bit.baca(3);
            }
            for (int ch = 0; ch < k.nfchans; ch++) {
                k.fsnroffst[ch] = bit.baca(4);
                k.fgaincod[ch] = bit.baca(3);
            }
            if (k.lfe) {
                k.lfefsnroffst = bit.baca(4);
                k.lfefgaincod = bit.baca(3);
            }
        }
        if (k.coupling && bit.baca(1) != 0) {
            k.cplfleak = bit.baca(3);
            k.cplsleak = bit.baca(3);
        }
        MesinAc3Bantu.bacaDelta(bit, k, blok);
        if (bit.baca(1) != 0) bit.lewati(bit.baca(9) * 8);

        boolean semuaNol = k.csnroffst == 0 && k.cplfsnroffst == 0
                && k.lfefsnroffst == 0;
        for (int ch = 0; ch < k.nfchans; ch++)
            semuaNol &= k.fsnroffst[ch] == 0;
        int[][] bap = new int[k.nfchans][];
        int[] bapCoupling = new int[256];
        int[] bapLfe = new int[256];
        if (!semuaNol) {
            if (k.coupling)
                bapCoupling = MesinAc3Alokasi.hitung(
                        k.eksponenCoupling, couplingMulaiBin,
                        couplingAkhirBin, MesinAc3Bantu.parameter(k, 5));
            for (int ch = 0; ch < k.nfchans; ch++)
                bap[ch] = MesinAc3Alokasi.hitung(k.eksponen[ch], 0,
                        k.akhirMantissa[ch], MesinAc3Bantu.parameter(k, ch));
            if (k.lfe)
                bapLfe = MesinAc3Alokasi.hitung(k.eksponenLfe, 0, 7,
                        MesinAc3Bantu.parameter(k, 6));
        } else {
            for (int ch = 0; ch < k.nfchans; ch++) bap[ch] = new int[256];
        }

        double[][] koef = new double[6][256];
        double[] koefCoupling = new double[256];
        MesinAc3Sintesis.Mantissa mantissa =
                new MesinAc3Sintesis.Mantissa();
        boolean couplingSudah = false;
        for (int ch = 0; ch < k.nfchans; ch++) {
            for (int bin = 0; bin < k.akhirMantissa[ch]; bin++)
                koef[ch][bin] = mantissa.baca(bit, bap[ch][bin])
                        / (1 << Math.min(24, k.eksponen[ch][bin]));
            if (k.coupling && k.dalamCoupling[ch] && !couplingSudah) {
                for (int bin = couplingMulaiBin;
                        bin < couplingAkhirBin; bin++)
                    koefCoupling[bin] = mantissa.baca(
                            bit, bapCoupling[bin])
                            / (1 << Math.min(24,
                                    k.eksponenCoupling[bin]));
                couplingSudah = true;
            }
        }
        if (k.lfe)
            for (int bin = 0; bin < 7; bin++)
                koef[5][bin] = mantissa.baca(bit, bapLfe[bin])
                        / (1 << Math.min(24, k.eksponenLfe[bin]));

        if (k.coupling) {
            for (int ch = 0; ch < k.nfchans; ch++) {
                if (!k.dalamCoupling[ch]) continue;
                for (int sb = k.couplingMulai;
                        sb < k.couplingAkhir + 3; sb++) {
                    double koordinat = k.koordinat[ch]
                            [sb - k.couplingMulai] * 8;
                    if (k.acmod == 2 && ch == 1 && k.faseDipakai
                            && k.fase[sb - k.couplingMulai])
                        koordinat = -koordinat;
                    for (int bin = sb * 12 + 37;
                            bin < sb * 12 + 49; bin++)
                        koef[ch][bin] = koefCoupling[bin] * koordinat;
                }
            }
        }
        if (k.acmod == 2) MesinAc3Bantu.rematriks(k, koef);
        for (int ch = 0; ch < k.nfchans; ch++) {
            if (!dither[ch]) continue;
            for (int bin = 0; bin < k.akhirMantissa[ch]; bin++)
                if (bap[ch][bin] == 0)
                    koef[ch][bin] += ditherAcak()
                            / (1 << Math.min(24, k.eksponen[ch][bin]));
            if (k.coupling && k.dalamCoupling[ch])
                for (int bin = couplingMulaiBin;
                        bin < couplingAkhirBin; bin++)
                    if (bapCoupling[bin] == 0)
                        koef[ch][bin] += ditherAcak()
                                / (1 << Math.min(24,
                                        k.eksponenCoupling[bin]));
        }

        float[][] kanalPcm = new float[6][];
        for (int ch = 0; ch < k.nfchans; ch++) {
            kanalPcm[ch] = MesinAc3Sintesis.imdct(
                    koef[ch], blokPendek[ch], tunda[ch]);
            double gain = MesinAc3Bantu.gainDinamis(k.acmod == 0 && ch == 1
                    ? k.dynrng2 : k.dynrng);
            if (gain != 1)
                for (int i = 0; i < 256; i++)
                    kanalPcm[ch][i] *= (float) gain;
        }
        if (k.lfe)
            kanalPcm[5] = MesinAc3Sintesis.imdct(
                    koef[5], false, tunda[5]);
        return MesinAc3Bantu.campurTurun(k, kanalPcm);
    }

    private double ditherAcak() {
        acak = acak * 6364136223846793005L + 1442695040888963407L;
        return (((acak >>> 40) & 0xFFFFFF) / 8388608.0 - 1.0) * 0.7071;
    }

}
