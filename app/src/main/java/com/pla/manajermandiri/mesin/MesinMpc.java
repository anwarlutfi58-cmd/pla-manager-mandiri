package com.pla.manajermandiri.mesin;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/**
 * Enkoder Musepack SV7 tulisan sendiri dari nol. Analisis
 * polyphase 32 subband yang sama dengan MP2/MP3 sendiri,
 * resolusi band 8-15 (sampel polos tanpa Huffman, jalur sah
 * SV7), scalefactor per grup 12 sampel lewat kode escape
 * dscf (nilai polos 6-bit), tanpa mid/side dan tanpa
 * substitusi derau. Alokasi resolusi serakah menurut energi
 * band agar bitrate pilihan dihormati. Kata Huffman yang
 * dipakai hanya tiga tabel kecil baku SV7 (selisih resolusi,
 * pemilih scalefactor, escape scalefactor).
 */
public final class MesinMpc extends MesinEksporBantu {
    private MesinMpc() {}

    // CC (langkah kuantisasi) dan DC (offset) per resolusi 8-15,
    // konstanta baku Musepack.
    private static final double[] CC = {516.031496062992,
            257.003921568627, 128.25048923679, 64.062561094819,
            32.015632633121, 16.003907203907, 8.000976681723,
            4.000244155527};
    private static final int[] DC = {63, 127, 255, 511, 1023,
            2047, 4095, 8191};
    private static final double RASIO_SCF = 0.8329806647658267;

    private static int indeksFs(int fs) {
        if (fs == 44100) return 0;
        if (fs == 48000) return 1;
        if (fs == 37800) return 2;
        if (fs == 32000) return 3;
        throw new IllegalArgumentException(
                "MPC hanya 32000/37800/44100/48000 Hz, bukan " + fs);
    }

    private static double scf(int idx) {
        return Math.pow(RASIO_SCF, idx - 1) / 32768.0;
    }

    /** Indeks scalefactor agar puncak grup memakai rentang q. */
    private static int indeksScf(double puncak, int res) {
        if (puncak <= 0) return 63;
        double perlu = puncak / (CC[res - 8] * DC[res - 8]);
        int idx = 1 + (int) Math.ceil(
                Math.log(perlu * 32768.0) / Math.log(RASIO_SCF));
        return Math.max(0, Math.min(63, idx));
    }

    // Kode selisih resolusi SV7: {selisih, kode, panjang}.
    private static final int[][] KODE_SELISIH = {
            {0, 1, 1}, {-1, 0, 2}, {1, 3, 3}, {-2, 4, 4},
            {-3, 10, 5}, {2, 22, 6}, {-4, 47, 7}, {-5, 92, 8},
            {3, 187, 9}};

    private static int bitSelisih(int selisih) {
        for (int[] k : KODE_SELISIH) if (k[0] == selisih) return k[2];
        return 9 + 4; // escape + resolusi polos 4-bit
    }

    private static void tulisSelisih(BitMsb w, int selisih, int res) {
        for (int[] k : KODE_SELISIH)
            if (k[0] == selisih) { w.tulis(k[1], k[2]); return; }
        w.tulis(0b010111010, 9); // escape
        w.tulis(res, 4);
    }

    /** Enkode PCM stereo menjadi Musepack SV7 utuh. */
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
        if (kbps < 32 || kbps > 384) throw new IllegalArgumentException(
                "Bitrate MPC 32-384 kbps, bukan " + kbps);
        long total = jumlahFrame(pcmStereo);
        if (total == 0) return;
        // Filterbank menunda suara 481 sampel di dekoder (tidak
        // dibuang): suara mulai pada sampel 481 keluaran dan
        // ekornya selesai 481 sampel sesudah akhir masukan.
        // Karena itu TIDAK ada bantalan senyap di depan (bantalan
        // lama menggeser suara jadi 962 sampel dan pemutar
        // gapless memotong 481 sampel terakhir); yang ditambah
        // hanya frame ekor secukupnya, dan kepala gapless
        // menyatakan sampel frame terakhir termasuk penundaan
        // itu, jadi pemutar yang menghormati gapless memangkas
        // 481 di depan + bantalan ekor dan durasinya persis
        // masukan. ffmpeg mengabaikan gapless MPC: keluarannya
        // tetap jumlahFrame*1152 sampel dengan lag 481.
        long totalKode = total + 481;
        long jumlahFrame = (totalKode + 1151) / 1152;
        long sisaAkhir = totalKode - (jumlahFrame - 1) * 1152;
        if (sisaAkhir > 1152) sisaAkhir = 1152;

        hasil.write('M'); hasil.write('P'); hasil.write('+'); hasil.write(7);
        BitMsb w = new BitMsb();
        w.tujuanAliran = hasil; w.tukarKata = true; w.lewatiByte = 4;
        // Kepala SV7 200 bit. Empat byte pertama ditulis ulang
        // harfiah "MP+" + versi sesudah penukaran kata.
        w.tulis(0, 32);
        w.tulis(jumlahFrame, 32);
        w.tulis(0, 1);          // intensity stereo tidak
        w.tulis(0, 1);          // mid/side tidak
        w.tulis(31, 6);         // band maksimum
        w.tulis(10, 4);         // profil Standard
        w.tulis(0, 2);          // link
        w.tulis(idxFs, 2);
        w.tulis(32767, 16);     // taksiran puncak
        w.tulis(0, 64);         // replay gain judul/album
        w.tulis(1, 1);          // gapless
        w.tulis(sisaAkhir == 1152 ? 0 : sisaAkhir, 11);
        w.tulis(0, 1);          // fast seeking tidak
        w.tulis(0, 19);
        w.tulis(0, 8);          // versi enkoder

        MesinMp3Dasar.Analisis[] analisis = {
                new MesinMp3Dasar.Analisis(),
                new MesinMp3Dasar.Analisis()};
        int anggaranFrame = kbps * 1000 * 1152 / fs;
        for (long frame = 0; frame < jumlahFrame; frame++) {
            double[][][] sub = new double[2][32][36];
            for (int t = 0; t < 36; t++) {
                double[][] x = new double[2][32];
                for (int i = 0; i < 32; i++) {
                    long pos = frame * 1152 + t * 32 + i;
                    if (pos >= 0 && pos < total) {
                        x[0][i] = sampel(pcmStereo, pos * 2);
                        x[1][i] = sampel(pcmStereo, pos * 2 + 1);
                    }
                }
                for (int ch = 0; ch < 2; ch++) {
                    double[] s = analisis[ch].blok(x[ch]);
                    for (int k = 0; k < 32; k++) sub[ch][k][t] = s[k];
                }
            }
            tulisFrame(w, sub, anggaranFrame,
                    frame == jumlahFrame - 1 ? (int) sisaAkhir : -1);
            if (kemajuan != null)
                kemajuan.lapor((int) ((frame + 1) * 100 / jumlahFrame));
        }
        w.selesaiAliran();
    }

    private static void tulisFrame(BitMsb w, double[][][] sub,
                                   int anggaran, int sisaAkhir) {
        double[][] energi = new double[2][32];
        double[][][] puncakGrup = new double[2][32][3];
        for (int ch = 0; ch < 2; ch++)
            for (int b = 0; b < 32; b++)
                for (int t = 0; t < 36; t++) {
                    double v = sub[ch][b][t];
                    energi[ch][b] += v * v / 36;
                    int g = t / 12;
                    puncakGrup[ch][b][g] = Math.max(
                            puncakGrup[ch][b][g], Math.abs(v));
                }
        // Alokasi serakah resolusi 0 atau 8-15 per band-kanal.
        int[][] res = new int[2][32];
        int terpakai = 20 + 8; // panjang frame + resolusi band 0
        for (int b = 1; b < 32; b++) terpakai += 2; // selisih 0
        while (true) {
            double untungTerbaik = 0;
            int chT = -1, bT = -1, biayaT = 0;
            for (int ch = 0; ch < 2; ch++)
                for (int b = 0; b < 32; b++) {
                    if (energi[ch][b] <= 1e-12) continue;
                    int kini = res[ch][b];
                    if (kini >= 15) continue;
                    int baru = kini == 0 ? 8 : kini + 1;
                    int biaya = 36 * (baru - 1)
                            - (kini == 0 ? 0 : 36 * (kini - 1))
                            + (kini == 0 ? 3 + 30 : 0);
                    if (terpakai + biaya > anggaran) continue;
                    double langkahKini = kini == 0 ? 0
                            : CC[kini - 8] * scf(indeksScf(
                                    maksGrup(puncakGrup[ch][b]), kini));
                    double langkahBaru = CC[baru - 8] * scf(indeksScf(
                            maksGrup(puncakGrup[ch][b]), baru));
                    double galatKini = kini == 0 ? energi[ch][b]
                            : langkahKini * langkahKini / 12;
                    double galatBaru = langkahBaru * langkahBaru / 12;
                    double untung = (galatKini - galatBaru) / biaya;
                    if (untung > untungTerbaik) {
                        untungTerbaik = untung;
                        chT = ch; bT = b; biayaT = biaya;
                    }
                }
            if (chT < 0) break;
            res[chT][bT] = res[chT][bT] == 0 ? 8 : res[chT][bT] + 1;
            terpakai += biayaT;
        }
        int bandPakai = 0;
        for (int b = 0; b < 32; b++)
            if (res[0][b] > 0 || res[1][b] > 0) bandPakai = b + 1;

        // Isi frame ditulis dulu ke penulis sementara agar
        // panjang 20-bitnya diketahui.
        BitMsb f = new BitMsb();
        f.tulis(res[0][0], 4);
        f.tulis(res[1][0], 4);
        for (int b = 1; b < 32; b++)
            for (int ch = 0; ch < 2; ch++)
                tulisSelisih(f, res[ch][b] - res[ch][b - 1], res[ch][b]);
        // Pemilih scalefactor: 0 = tiga scalefactor sendiri.
        for (int b = 0; b < bandPakai; b++)
            for (int ch = 0; ch < 2; ch++)
                if (res[ch][b] > 0) f.tulis(0b010, 3);
        int[][][] idxScf = new int[2][32][3];
        for (int b = 0; b < bandPakai; b++)
            for (int ch = 0; ch < 2; ch++) {
                if (res[ch][b] == 0) continue;
                for (int g = 0; g < 3; g++) {
                    idxScf[ch][b][g] = indeksScf(
                            puncakGrup[ch][b][g], res[ch][b]);
                    f.tulis(0b1100, 4); // escape dscf
                    f.tulis(idxScf[ch][b][g], 6);
                }
            }
        for (int b = 0; b < bandPakai; b++)
            for (int ch = 0; ch < 2; ch++) {
                int r = res[ch][b];
                if (r == 0) continue;
                for (int t = 0; t < 36; t++) {
                    double langkah = CC[r - 8]
                            * scf(idxScf[ch][b][t / 12]);
                    long q = Math.round(sub[ch][b][t] / langkah);
                    q = Math.max(-DC[r - 8], Math.min(DC[r - 8], q));
                    f.tulis(q + DC[r - 8], r - 1);
                }
            }
        w.tulis((int) f.totalBit, 20);
        byte[] isi = f.selesai();
        // Salin bit isi apa adanya lewat penulis utama.
        for (long i = 0; i < f.totalBit; i++) {
            int bit = (isi[(int) (i / 8)] >> (7 - (int) (i % 8))) & 1;
            w.tulis(bit, 1);
        }
        if (sisaAkhir >= 0)
            w.tulis(sisaAkhir == 1152 ? 0 : sisaAkhir, 11);
    }

    private static double maksGrup(double[] puncak) {
        return Math.max(puncak[0], Math.max(puncak[1], puncak[2]));
    }
}
