package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/**
 * Enkoder AC-3 (Dolby Digital) stereo tulisan sendiri dari nol.
 * Tanpa coupling/LFE; rematrixing 4 pita dinilai per frame
 * melawan tanpa rematrixing dari galat sungguhan. MDCT 512 jendela
 * Kaiser-Bessel alpha 5. Eksponen nyata per kelompok 4 bin
 * (strategi D45, delta antar eksponen dijaga dalam -2..+2
 * seperti yang bisa dikirim format), dan bap bervariasi per
 * bin dari model masker/eksitasi eksak dekoder
 * (MesinAc3AlokasiEkspor). Per frame dipilih lebar pita sejajar
 * pita kritis (73..253 bin, jadi lebar pita penuh tercapai)
 * dan offset SNR csnroffst/fsnroffst terbesar yang muat,
 * dinilai dari galat kuantisasi mantissa sungguhan termasuk
 * bin yang terpotong. Karena itu bitrate baku 32..640 kbps
 * semuanya bunyi. Mantissa berkelompok bap 1/2/4 digabung
 * lintas kanal dalam satu blok persis urutan dekoder.
 * Mode eksponen bersama satu frame ikut dinilai dan dipilih
 * bila galatnya lebih kecil (menang di bitrate rendah).
 * Delta bit allocation dinilai per frame dari calon pola
 * segmen melawan tanpa delta (MesinAc3Delta). Batas
 * jujurnya: tanpa coupling/LFE; eksponen D45 saja.
 */
public final class MesinAc3Ekspor extends MesinEksporBantu {
    private MesinAc3Ekspor() {}

    static final int[] BITRATE = {32, 40, 48, 56, 64, 80, 96,
            112, 128, 160, 192, 224, 256, 320, 384, 448, 512,
            576, 640};
    // Kata frame 44,1 kHz; 48 kHz=kbps*2, 32 kHz=kbps*3.
    private static final int[] KATA_441 = {69, 87, 104, 121, 139,
            174, 208, 243, 278, 348, 417, 487, 557, 696, 835,
            975, 1114, 1253, 1393};
    private static final int[] CALON_AKHIR = {73, 85, 97, 109,
            121, 133, 157, 181, 205, 229, 253};
    private static int indeksFs(int fs) {
        if (fs == 48000) return 0;
        if (fs == 44100) return 1;
        if (fs == 32000) return 2;
        throw new IllegalArgumentException(
                "AC-3 hanya 32000/44100/48000 Hz, bukan " + fs);
    }

    private static int indeksBitrate(int kbps) {
        for (int i = 0; i < BITRATE.length; i++)
            if (BITRATE[i] == kbps) return i;
        throw new IllegalArgumentException(
                "Bitrate AC-3 harus salah satu baku 32..640, bukan "
                        + kbps);
    }

    /** Enkode PCM stereo menjadi AC-3 utuh. */
    public static byte[] enkode(float[] pcmStereo, int fs, int kbps) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try { enkodeAliran(MesinSumberPcm.dariArray(pcmStereo), fs, kbps, o, null); }
        catch (IOException e) { throw new RuntimeException(e); }
        return o.toByteArray();
    }
    public static void enkodeAliran(MesinSumberPcm.Sumber pcmStereo, int fs,
            int kbps, File tujuan, MesinSumberPcm.Kemajuan k) throws IOException {
        try (OutputStream o = new BufferedOutputStream(new FileOutputStream(tujuan), 65536)) {
            enkodeAliran(pcmStereo, fs, kbps, o, k);
        }
    }
    public static void enkodeAliran(MesinSumberPcm.Sumber pcmStereo, int fs,
            int kbps, OutputStream hasil, MesinSumberPcm.Kemajuan kemajuan)
            throws IOException {
        periksa(pcmStereo, fs);
        int idxFs = indeksFs(fs);
        int idxBr = indeksBitrate(kbps);
        long total = jumlahFrame(pcmStereo);
        if (total == 0) return;
        int kata = idxFs == 0 ? kbps * 2
                : idxFs == 1 ? KATA_441[idxBr] : kbps * 3;
        int byteFrame = kata * 2;
        long jumlahFrame = (total + 1535) / 1536;
        double[][] riwayat = new double[2][256];
        for (long frame = 0; frame < jumlahFrame; frame++) {
            double[][][] koef = new double[6][2][253];
            for (int blok = 0; blok < 6; blok++)
                for (int ch = 0; ch < 2; ch++) {
                    double[] x = new double[512];
                    System.arraycopy(riwayat[ch], 0, x, 0, 256);
                    for (int i = 0; i < 256; i++) {
                        long pos = frame * 1536 + blok * 256 + i;
                        x[256 + i] = pos < total
                                ? sampel(pcmStereo, pos * 2 + ch) : 0;
                    }
                    System.arraycopy(x, 256, riwayat[ch], 0, 256);
                    MesinAc3Mdct.mdct(x, koef[blok][ch]);
                }
            byte[] b = frameAc3(koef, idxFs, idxBr, byteFrame);
            hasil.write(b, 0, b.length);
            if (kemajuan != null)
                kemajuan.lapor((int) ((frame + 1) * 100 / jumlahFrame));
        }
    }

    /** Eksponen target satu nilai dari magnitudo terbesar. */
    private static int expTarget(double maks, int batas) {
        if (maks <= 0) return batas;
        int e = (int) Math.floor(-Math.log(maks) / Math.log(2));
        return Math.max(0, Math.min(batas, e));
    }

    /**
     * Rangkaian eksponen [0]=bin0, [1..63]=kelompok 4 bin,
     * dirapikan agar delta berurutan dalam -2..+2 dengan hanya
     * menurunkan eksponen (mantissa mengecil, tidak jenuh).
     */
    private static int[] rangkaianExp(double[] koef) {
        int[] s = new int[64];
        s[0] = expTarget(Math.abs(koef[0]), 15);
        for (int g = 0; g < 63; g++) {
            double maks = 0;
            for (int i = 1 + 4 * g; i < Math.min(253, 5 + 4 * g); i++)
                maks = Math.max(maks, Math.abs(koef[i]));
            s[g + 1] = expTarget(maks, 24);
        }
        for (int ulang = 0; ulang < 64; ulang++) {
            boolean berubah = false;
            for (int i = 1; i < 64; i++)
                if (s[i] > s[i - 1] + 2) {
                    s[i] = s[i - 1] + 2; berubah = true;
                }
            for (int i = 62; i >= 0; i--)
                if (s[i] > s[i + 1] + 2) {
                    s[i] = s[i + 1] + 2; berubah = true;
                }
            if (!berubah) break;
        }
        return s;
    }

    private static int[] expPerBin(int[] s) {
        int[] exp = new int[253];
        exp[0] = s[0];
        for (int i = 1; i < 253; i++) exp[i] = s[1 + (i - 1) / 4];
        return exp;
    }

    /** Offset SNR terbesar yang bit mantissanya muat. */
    private static int cariU(int[][][] mask, int[][][] exp,
                             int akhir, int anggaran,
                             int[][] segmen) {
        int lo = -240, hi = 783, u = -240;
        while (lo <= hi) {
            int tengah = (lo + hi) / 2;
            if (bitMantissaFrame(mask, exp, akhir, tengah,
                    segmen) <= anggaran) {
                u = tengah; lo = tengah + 1;
            } else hi = tengah - 1;
        }
        return u;
    }

    private static byte[] frameAc3(double[][][] koefAsli, int idxFs,
                                   int idxBr, int byteFrame) {
        // Tiga calon rematrixing (mati/heuristik/semua menyala)
        // dinilai galat sungguhannya; yang terkecil dipakai,
        // jadi rematrixing tidak pernah memperburuk frame.
        boolean[][] calonFlag = {new boolean[4],
                MesinAc3Rematriks.flagHeuristik(koefAsli),
                {true, true, true, true}};
        double[][][] koef = koefAsli;
        int[][][] rangkaian = null, exp = null, mask = null;
        boolean[] flagPilih = new boolean[4];
        int akhirPilih = 73, uPilih = -240;
        boolean bersamaPilih = false;
        double galatPilih = Double.MAX_VALUE;
        for (int strategi = 0; strategi < 3; strategi++) {
            boolean[] flag = calonFlag[strategi];
            if (strategi == 1 && (java.util.Arrays.equals(flag,
                    calonFlag[0]) || java.util.Arrays.equals(flag,
                    calonFlag[2]))) continue;
            double[][][] koefT = strategi == 0 ? koefAsli
                    : MesinAc3Rematriks.koefRemat(koefAsli, flag);
            int[][][] rangkaianT = new int[6][2][];
            int[][][] expT = new int[6][2][];
            int[][][] maskT = new int[6][2][];
            for (int blok = 0; blok < 6; blok++)
                for (int ch = 0; ch < 2; ch++) {
                    rangkaianT[blok][ch] =
                            rangkaianExp(koefT[blok][ch]);
                    expT[blok][ch] =
                            expPerBin(rangkaianT[blok][ch]);
                    maskT[blok][ch] = MesinAc3AlokasiEkspor.masker(
                            expT[blok][ch], idxFs);
                }
            // Calon eksponen bersama satu frame (dari magnitudo
            // terbesar antarblok) dipakai ulang blok 1-5; hemat
            // kepala besar, penting di bitrate rendah.
            int[][] rangkaianB = new int[2][];
            int[][][] expB = new int[6][2][];
            int[][][] maskB = new int[6][2][];
            for (int ch = 0; ch < 2; ch++) {
                double[] maks = new double[253];
                for (int blok = 0; blok < 6; blok++)
                    for (int k = 0; k < 253; k++)
                        maks[k] = Math.max(maks[k],
                                Math.abs(koefT[blok][ch][k]));
                rangkaianB[ch] = rangkaianExp(maks);
                int[] e = expPerBin(rangkaianB[ch]);
                int[] m = MesinAc3AlokasiEkspor.masker(e, idxFs);
                for (int blok = 0; blok < 6; blok++) {
                    expB[blok][ch] = e; maskB[blok][ch] = m;
                }
            }
            // Pilih mode + lebar pita + offset SNR:
            // u=16*(cs-15)+fs, snroffset=4u; bit mantissa naik
            // monoton terhadap u.
            for (int mode = 0; mode < 2; mode++) {
                int[][][] expM = mode == 0 ? expT : expB;
                int[][][] maskM = mode == 0 ? maskT : maskB;
                for (int akhir : CALON_AKHIR) {
                    int grup = (akhir + 8) / 12;
                    int hemat = mode == 0 ? 0
                            : 5 * (60 + 14 * grup);
                    int anggaran = byteFrame * 8 - 67 - 18
                            - 6 * (75 + 14 * grup) + hemat;
                    if (anggaran < 0) continue;
                    int u = cariU(maskM, expM, akhir, anggaran,
                            MesinAc3Delta.POLA[0]);
                    double galat = galatFrame(koefAsli, koefT,
                            flag, maskM, expM, akhir, u,
                            MesinAc3Delta.POLA[0]);
                    if (galat < galatPilih) {
                        galatPilih = galat; akhirPilih = akhir;
                        uPilih = u; bersamaPilih = mode == 1;
                        koef = koefT; flagPilih = flag;
                        exp = expM; mask = maskM;
                        rangkaian = rangkaianT;
                        if (bersamaPilih)
                            for (int ch = 0; ch < 2; ch++)
                                rangkaian[0][ch] = rangkaianB[ch];
                    }
                }
            }
        }
        // Nilai pola delta BA pada strategi/mode/lebar pita
        // terbaik; overhead segmen diperhitungkan.
        int[][] segmenPilih = MesinAc3Delta.POLA[0];
        {
            int grupPilih = (akhirPilih + 8) / 12;
            int hemat = bersamaPilih
                    ? 5 * (60 + 14 * grupPilih) : 0;
            for (int pola = 1; pola < MesinAc3Delta.POLA.length; pola++) {
                int[][] segmen = MesinAc3Delta.POLA[pola];
                int overhead = MesinAc3Delta.overhead(segmen);
                int anggaran = byteFrame * 8 - 67 - 18
                        - 6 * (75 + 14 * grupPilih) + hemat
                        - overhead;
                if (anggaran < 0) continue;
                int u = cariU(mask, exp, akhirPilih, anggaran,
                        segmen);
                double galat = galatFrame(koefAsli, koef,
                        flagPilih, mask, exp, akhirPilih, u, segmen);
                if (galat < galatPilih) {
                    galatPilih = galat; uPilih = u;
                    segmenPilih = segmen;
                }
            }
        }
        int akhir = akhirPilih;
        int chbwcod = (akhir - 73) / 3;
        int grup = (akhir + 8) / 12;
        int cs = 15 + Math.floorDiv(uPilih, 16);
        int fsOff = uPilih - 16 * Math.floorDiv(uPilih, 16);
        BitMsb w = new BitMsb();
        w.tulis(0x0B77, 16);
        w.tulis(0, 16); // crc1 diisi belakangan
        w.tulis(idxFs, 2);
        w.tulis(idxBr * 2, 6); // frmsizecod
        // BSI: bsid8 bsmod0 acmod2 dsurmod0 lfe0 dialnorm31
        w.tulis(8, 5); w.tulis(0, 3); w.tulis(2, 3); w.tulis(0, 2);
        w.tulis(0, 1); w.tulis(31, 5);
        w.tulis(0, 1); w.tulis(0, 1); w.tulis(0, 1);
        w.tulis(0, 1); w.tulis(1, 1);
        w.tulis(0, 1); w.tulis(0, 1); w.tulis(0, 1);
        for (int blok = 0; blok < 6; blok++) {
            int[][] bapBlok = bapBlok(mask[blok], exp[blok],
                    akhir, uPilih, segmenPilih);
            w.tulis(0, 2); // blksw per kanal
            w.tulis(0, 2); // dithflag per kanal
            w.tulis(0, 1); // dynrnge
            boolean pakaiUlang = bersamaPilih && blok > 0;
            if (pakaiUlang) {
                w.tulis(0, 1); // cplstre pakai ulang
                w.tulis(0, 1); // rematstr pakai ulang
                w.tulis(0, 2); w.tulis(0, 2); // chexpstr pakai ulang
            } else {
                w.tulis(1, 1); w.tulis(0, 1); // cplstre, cplinu=0
                w.tulis(1, 1); // rematstr
                for (int pita = 0; pita < 4; pita++)
                    w.tulis(flagPilih[pita] ? 1 : 0, 1); // rematflg
                w.tulis(3, 2); w.tulis(3, 2); // chexpstr D45
                w.tulis(chbwcod, 6); w.tulis(chbwcod, 6);
            }
            for (int ch = 0; ch < 2 && !pakaiUlang; ch++) {
                int[] s = rangkaian[blok][ch];
                w.tulis(s[0], 4);
                for (int g = 0; g < grup; g++) {
                    int gexp = 0;
                    for (int j = 0; j < 3; j++) {
                        int i = g * 3 + j;
                        gexp = gexp * 5 + (s[i + 1] - s[i] + 2);
                    }
                    w.tulis(gexp, 7);
                }
                w.tulis(0, 2); // gainrng
            }
            if (pakaiUlang) {
                w.tulis(0, 1); // baie pakai ulang
                w.tulis(0, 1); // snroffste pakai ulang
            } else {
                w.tulis(1, 1); // baie
                w.tulis(0, 2); w.tulis(0, 2); w.tulis(3, 2);
                w.tulis(0, 2); w.tulis(7, 3);
                w.tulis(1, 1); // snroffste
                w.tulis(cs, 6);
                w.tulis(fsOff, 4); w.tulis(7, 3);
                w.tulis(fsOff, 4); w.tulis(7, 3);
            }
            MesinAc3Delta.tulis(w, blok, segmenPilih);
            w.tulis(0, 1); // skiple
            MesinAc3AlokasiEkspor.tulisMantissa(w, koef[blok], exp[blok], bapBlok, akhir);
        }
        int sisa = byteFrame * 8 - (int) w.totalBit - 18;
        if (sisa < 0) throw new IllegalStateException(
                "Frame AC-3 kelebihan bit: " + (-sisa));
        for (int i = 0; i < sisa; i++) w.tulis(0, 1);
        w.tulis(0, 1); w.tulis(0, 1);
        w.tulis(0, 16); // crc2 diisi belakangan
        byte[] b = w.selesai(byteFrame);
        MesinAc3AlokasiEkspor.isiCrc(b);
        return b;
    }

    private static int[][] bapBlok(int[][] mask, int[][] exp,
                                   int akhir, int u,
                                   int[][] segmen) {
        int[] delta = segmen.length == 0 ? null
                : MesinAc3Delta.deltaMask(segmen);
        int[][] hasil = new int[2][];
        for (int ch = 0; ch < 2; ch++)
            hasil[ch] = u == -240 ? new int[akhir]
                    : MesinAc3AlokasiEkspor.bap(mask[ch], exp[ch],
                            akhir, 4 * u, delta);
        return hasil;
    }

    private static int bitMantissaFrame(int[][][] mask,
                                        int[][][] exp, int akhir,
                                        int u, int[][] segmen) {
        int total = 0;
        for (int blok = 0; blok < 6; blok++)
            total += MesinAc3AlokasiEkspor.bitMantissa(
                    bapBlok(mask[blok], exp[blok], akhir, u, segmen));
        return total;
    }

    /** Galat kuantisasi + pemotongan lebar pita satu frame,
     *  dihitung sesudah invers rematrixing melawan koefisien
     *  asli, agar calon rematrixing dibandingkan adil. */
    private static double galatFrame(double[][][] koefAsli,
                                     double[][][] koef,
                                     boolean[] flag,
                                     int[][][] mask, int[][][] exp,
                                     int akhir, int u,
                                     int[][] segmen) {
        double galat = 0;
        double[] nilai = new double[1];
        for (int blok = 0; blok < 6; blok++) {
            int[][] bapBlok = bapBlok(mask[blok], exp[blok],
                    akhir, u, segmen);
            double[][] rek = new double[2][253];
            for (int ch = 0; ch < 2; ch++)
                for (int k = 0; k < akhir; k++) {
                    MesinAc3AlokasiEkspor.kodeMantissa(koef[blok][ch][k],
                            exp[blok][ch][k], bapBlok[ch][k], nilai);
                    rek[ch][k] = -nilai[0] * Math.pow(2,
                            -exp[blok][ch][k]);
                }
            for (int k = 0; k < 253; k++) {
                int pita = k < 13 ? -1 : k < 25 ? 0 : k < 37 ? 1
                        : k < 61 ? 2 : 3;
                double l = pita >= 0 && flag[pita]
                        ? rek[0][k] + rek[1][k]
                        : rek[0][k];
                double r = pita >= 0 && flag[pita]
                        ? rek[0][k] - rek[1][k]
                        : rek[1][k];
                double dl = koefAsli[blok][0][k] - l;
                double dr = koefAsli[blok][1][k] - r;
                galat += dl * dl + dr * dr;
            }
        }
        return galat;
    }

}
