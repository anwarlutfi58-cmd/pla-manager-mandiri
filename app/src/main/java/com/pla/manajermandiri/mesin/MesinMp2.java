package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/**
 * Enkoder MP2 (MPEG-1 Audio Layer II) tulisan sendiri dari nol.
 * Analisis polyphase 32 subband memakai prototipe rancangan
 * sendiri yang sama dengan enkoder MP3 (MesinMp3Dasar.Analisis),
 * alokasi bit serakah menurut energi subband, satu scalefactor
 * per subband-kanal per frame (scfsi=2), dan kuantisasi kelas
 * baku tabel alokasi B.2a-B.2d (konstanta spesifikasi yang
 * dibaca dekoder mana pun). Stereo biasa, tanpa joint stereo.
 */
public final class MesinMp2 extends MesinEksporBantu {
    private MesinMp2() {}

    static final int[] BITRATE = {32, 48, 56, 64, 80, 96, 112, 128,
            160, 192, 224, 256, 320, 384};

    // Kelas kuantisasi (jumlah level) per kelompok subband.
    // Baris: {subbandTerakhir, lebarAlokasi, level...}
    private static final int[][] KELAS_AB = {
            {2, 4, 3, 7, 15, 31, 63, 127, 255, 511, 1023, 2047, 4095,
                    8191, 16383, 32767, 65535},
            {10, 4, 3, 5, 7, 9, 15, 31, 63, 127, 255, 511, 1023, 2047,
                    4095, 8191, 65535},
            {22, 3, 3, 5, 7, 9, 15, 31, 65535},
            {29, 2, 3, 5, 65535}};
    private static final int[][] KELAS_CD = {
            {1, 4, 3, 5, 9, 15, 31, 63, 127, 255, 511, 1023, 2047,
                    4095, 8191, 16383, 32767},
            {11, 3, 3, 5, 9, 15, 31, 63, 127}};

    private static int[] barisKelas(int tabel, int sb) {
        int[][] kelas = tabel <= 1 ? KELAS_AB : KELAS_CD;
        for (int[] b : kelas) if (sb <= b[0]) return b;
        return kelas[kelas.length - 1];
    }

    /** Bit untuk 3 sampel pada kelas level ini. */
    private static int bitTiga(int level) {
        switch (level) {
            case 3: return 5;
            case 5: return 7;
            case 9: return 10;
            case 7: return 9;
            default:
                int bit = 0;
                while ((1 << bit) < level + 1) bit++;
                return bit * 3;
        }
    }

    private static int indeksFs(int fs) {
        if (fs == 44100) return 0;
        if (fs == 48000) return 1;
        if (fs == 32000) return 2;
        throw new IllegalArgumentException(
                "MP2 hanya 32000/44100/48000 Hz, bukan " + fs);
    }

    private static int indeksBitrate(int kbps) {
        for (int i = 0; i < BITRATE.length; i++)
            if (BITRATE[i] == kbps) return i + 1;
        throw new IllegalArgumentException("Bitrate MP2 tidak sah: " + kbps);
    }

    // Pemilihan tabel alokasi baku: baris laju 48000/44100/32000,
    // kolom dari indeks bitrate per kanal stereo.
    private static final int[] LAJU_PER_KANAL =
            {1, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10};
    private static final int[][] TABEL_PILIH = {
            {0, 2, 2, 0, 0, 0, 0, 0, 0, 0, 0},
            {1, 2, 2, 0, 0, 0, 1, 1, 1, 1, 1},
            {1, 3, 3, 0, 0, 0, 1, 1, 1, 1, 1}};
    private static final int[] SUBBAND_TABEL = {27, 30, 8, 12};

    /** Tabel alokasi 0=a,1=b,2=c,3=d dan jumlah subband-nya. */
    private static int[] tabelDanSubband(int fs, int kbps) {
        if (kbps < 64) throw new IllegalArgumentException(
                "MP2 stereo mulai 64 kbps, bukan " + kbps);
        int barisFs = fs == 48000 ? 0 : fs == 44100 ? 1 : 2;
        int tabel = TABEL_PILIH[barisFs]
                [LAJU_PER_KANAL[indeksBitrate(kbps) - 4]];
        return new int[]{tabel, SUBBAND_TABEL[tabel]};
    }

    /** Enkode PCM stereo menjadi MP2 utuh. */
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
        int[] ts = tabelDanSubband(fs, kbps);
        int tabel = ts[0], jumlahSb = ts[1];
        long total = jumlahFrame(pcmStereo);
        if (total == 0) return;
        long jumlahFrame = (total + 1151) / 1152;
        MesinMp3Dasar.Analisis[] analisis = {
                new MesinMp3Dasar.Analisis(), new MesinMp3Dasar.Analisis()};
        int sisaPad = 0;
        for (long frame = 0; frame < jumlahFrame; frame++) {
            int dasar = 144 * kbps * 1000 / fs;
            sisaPad += (144 * kbps * 1000) % fs;
            int pad = 0;
            if (sisaPad >= fs) { pad = 1; sisaPad -= fs; }
            int byteFrame = dasar + pad;

            // Sampel subband: [kanal][subband][36]
            double[][][] sub = new double[2][32][36];
            for (int t = 0; t < 36; t++) {
                double[][] x = new double[2][32];
                for (int i = 0; i < 32; i++) {
                    long pos = frame * 1152 + t * 32 + i;
                    if (pos < total) {
                        x[0][i] = sampel(pcmStereo, pos * 2);
                        x[1][i] = sampel(pcmStereo, pos * 2 + 1);
                    }
                }
                for (int ch = 0; ch < 2; ch++) {
                    double[] s = analisis[ch].blok(x[ch]);
                    for (int k = 0; k < 32; k++) sub[ch][k][t] = s[k];
                }
            }

            // Scalefactor per subband-kanal dari puncak frame.
            int[][] sfIdx = new int[2][jumlahSb];
            double[][] sf = new double[2][jumlahSb];
            double[][] energi = new double[2][jumlahSb];
            for (int ch = 0; ch < 2; ch++)
                for (int sb = 0; sb < jumlahSb; sb++) {
                    double maks = 0, e = 0;
                    for (int t = 0; t < 36; t++) {
                        maks = Math.max(maks, Math.abs(sub[ch][sb][t]));
                        e += sub[ch][sb][t] * sub[ch][sb][t];
                    }
                    energi[ch][sb] = e / 36;
                    int idx = 62;
                    if (maks > 0) {
                        idx = (int) Math.floor(
                                -3 * Math.log(maks / 2) / Math.log(2));
                        idx = Math.max(0, Math.min(62, idx));
                    }
                    sfIdx[ch][sb] = idx;
                    sf[ch][sb] = 2 * Math.pow(2, -idx / 3.0);
                }

            // Anggaran bit: frame dikurangi kepala 32 bit dan
            // medan alokasi semua subband-kanal.
            int bitAlokasi = 0;
            for (int sb = 0; sb < jumlahSb; sb++)
                bitAlokasi += 2 * barisKelas(tabel, sb)[1];
            int anggaran = byteFrame * 8 - 32 - bitAlokasi;

            // Alokasi serakah: naikkan kelas dengan untung galat
            // per bit terbesar. Biaya naik dari 0 termasuk scfsi
            // (2 bit) + scalefactor (6 bit).
            int[][] alokasi = new int[2][jumlahSb];
            int terpakai = 0;
            while (true) {
                double untungTerbaik = 0;
                int chTerbaik = -1, sbTerbaik = -1, biayaTerbaik = 0;
                for (int ch = 0; ch < 2; ch++)
                    for (int sb = 0; sb < jumlahSb; sb++) {
                        int[] baris = barisKelas(tabel, sb);
                        int kini = alokasi[ch][sb];
                        if (kini + 2 >= baris.length) continue;
                        if (energi[ch][sb] <= 1e-12) continue;
                        int levelBaru = baris[kini + 2];
                        int biaya = 12 * bitTiga(levelBaru)
                                - (kini == 0 ? 0
                                        : 12 * bitTiga(baris[kini + 1]))
                                + (kini == 0 ? 8 : 0);
                        if (terpakai + biaya > anggaran) continue;
                        double galatKini = kini == 0 ? energi[ch][sb]
                                : Math.pow(sf[ch][sb]
                                        / baris[kini + 1], 2) / 3;
                        double galatBaru = Math.pow(
                                sf[ch][sb] / levelBaru, 2) / 3;
                        double untung = (galatKini - galatBaru) / biaya;
                        if (untung > untungTerbaik) {
                            untungTerbaik = untung;
                            chTerbaik = ch;
                            sbTerbaik = sb;
                            biayaTerbaik = biaya;
                        }
                    }
                if (chTerbaik < 0) break;
                alokasi[chTerbaik][sbTerbaik]++;
                terpakai += biayaTerbaik;
            }

            BitMsb w = new BitMsb();
            int hdr = (0x7FF << 21) | (3 << 19) | (2 << 17) | (1 << 16)
                    | (idxBr << 12) | (idxFs << 10) | (pad << 9)
                    | (0 << 6) | (1 << 2); // stereo, original
            w.tulis(hdr, 32);
            for (int sb = 0; sb < jumlahSb; sb++)
                for (int ch = 0; ch < 2; ch++)
                    w.tulis(alokasi[ch][sb], barisKelas(tabel, sb)[1]);
            for (int sb = 0; sb < jumlahSb; sb++)
                for (int ch = 0; ch < 2; ch++)
                    if (alokasi[ch][sb] > 0) w.tulis(2, 2); // scfsi
            for (int sb = 0; sb < jumlahSb; sb++)
                for (int ch = 0; ch < 2; ch++)
                    if (alokasi[ch][sb] > 0) w.tulis(sfIdx[ch][sb], 6);
            for (int grup = 0; grup < 12; grup++)
                for (int sb = 0; sb < jumlahSb; sb++)
                    for (int ch = 0; ch < 2; ch++) {
                        int a = alokasi[ch][sb];
                        if (a == 0) continue;
                        int level = barisKelas(tabel, sb)[a + 1];
                        int[] v = new int[3];
                        for (int i = 0; i < 3; i++) {
                            double s = sub[ch][sb][grup * 3 + i]
                                    / sf[ch][sb];
                            long q = Math.round(
                                    (s * level + level - 1) / 2.0);
                            v[i] = (int) Math.max(0,
                                    Math.min(level - 1, q));
                        }
                        if (level == 3 || level == 5 || level == 9) {
                            w.tulis(v[0] + level * v[1]
                                    + level * level * v[2],
                                    bitTiga(level));
                        } else {
                            int bit = bitTiga(level) / 3;
                            for (int i = 0; i < 3; i++) w.tulis(v[i], bit);
                        }
                    }
            if (w.totalBit > (long) byteFrame * 8)
                throw new IllegalStateException("Frame MP2 kelebihan bit: "
                        + w.totalBit + " > " + byteFrame * 8);
            byte[] b = w.selesai(byteFrame);
            hasil.write(b, 0, b.length);
            if (kemajuan != null) kemajuan.lapor((int) ((frame + 1) * 100 / jumlahFrame));
        }
        if (kemajuan != null) kemajuan.lapor(100);
    }
}
