package com.pla.manajermandiri.mesin;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Enkoder WMA2 (Windows Media Audio) dalam wadah ASF, ditulis
     * sendiri dari nol: MDCT 2048 koefisien berjendela sinus
     * (tanda dibalik mengikuti IMDCT dekoder, terbukti korelasi
     * dekode ffmpeg), eksponen per pita (25 pita kritis, delta
     * berkode VLC baku format; kode delta -5..+5 dan skala
     * 10^(0,0625 per langkah) terbukti probe dekode ffmpeg),
     * koefisien dipilih menurut hemat galat per bit dan ditulis
     * lewat kode Huffman run/level hasil probe dekoder
     * (MesinWmaHuffman) atau kode escape baku format untuk
     * pasangan di luar tabel probe, satu
     * superframe per paket ASF, satu bingkai bantalan di depan
     * agar sampel pertama sejajar. Tanpa pustaka orang lain.
     * Laju 44,1/48 kHz, bitrate 40-320 kbps (di bawah itu
     * pengkodean derau format menyala). Batas jujurnya: tanpa
     * subbingkai/stereo tengah-sisi, jadi mutu masih di bawah
     * enkoder WMA penuh pada bitrate sama. Penalti koefisien
     * kecil 2 (di bawah 96 kbps) dan 6 (96 kbps ke atas) dan
     * galat nyata tanpa penalti untuk memilih mode eksponen
     * terbukti harness ffmpeg dua sinyal.
     */
    public final class MesinWmaEkspor extends MesinEksporBantu {
    private MesinWmaEkspor() { }

    private static final int FRAME = 2048;
    private static final int KOEF = 1864; // coefs_end baku format
    private static final int PITA_EKSPONEN = 25;
    /** Batas atas frekuensi pita eksponen 0..23 (Hz). */
    private static final int[] BATAS_PITA = {
        100, 200, 300, 400, 510, 630, 770, 920, 1080, 1270,
        1480, 1720, 2000, 2320, 2700, 3150, 3700, 4400, 5300,
        6400, 7700, 9500, 12000, 15500
    };
    /** Kode VLC delta eksponen untuk delta -5..+5 (nilai, bit). */
    private static final int[][] KODE_DELTA = {
        {0x3A, 6}, {0x38, 6}, {0x1A, 5}, {0x0B, 4}, {0x4, 3},
        {0x0, 1}, {0xA, 4}, {0xC, 4}, {0x1B, 5}, {0x39, 6},
        {0x3B, 6}
    };
    /** Kode escape dan akhir blok per tabel koefisien 0/1/2. */
    private static final int[][] KODE = {
        {0x258, 11, 0x3D, 6}, {0x3E6, 11, 0xF6, 9}, {0xF01, 12, 0x1E, 6}
    };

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
        if (fs != 44100 && fs != 48000) throw new IllegalArgumentException(
                "Laju WMA harus 44100 atau 48000: " + fs);
        kbps = Math.max(40, Math.min(320, kbps));
        long jumlah = Math.max(1, jumlahFrame(pcmStereo));
        long nBingkai = (jumlah + FRAME - 1) / FRAME + 1;
        int blockAlign = (int) (kbps * 1000L * FRAME / fs / 8);
        MesinWmaAsf.tulisKepala(hasil, nBingkai, kbps, fs, blockAlign, jumlah);
        double[] jendela = new double[2 * FRAME];
        for (int i = 0; i < 2 * FRAME; i++)
            jendela[i] = Math.sin(Math.PI * (i + 0.5) / (2 * FRAME));
        // Satu bingkai bantalan ekstra di depan: dekoder
        // membuang bingkai pertama, jadi sampel pertama
        // sejajar di keluaran.
        for (long f = -1; f < nBingkai - 1; f++) {
            double[][] spektrum = new double[2][];
            for (int ch = 0; ch < 2; ch++) {
                double[] seg = new double[2 * FRAME];
                for (int i = 0; i < 2 * FRAME; i++) {
                    long pos = f * FRAME + i - FRAME; // bantalan depan
                    seg[i] = (pos >= 0 && pos < jumlah)
                            ? sampel(pcmStereo, 2 * pos + ch) : 0;
                }
                spektrum[ch] = mdct(seg, jendela);
            }
            MesinWmaAsf.tulisPaket(hasil, f + 1,
                    enkodeBingkaiPilih(spektrum, kbps, fs, blockAlign),
                    fs, blockAlign);
            if (kemajuan != null)
                kemajuan.lapor((int) ((f + 2) * 100 / nBingkai));
        }
    }

    /** MDCT 2048 koefisien lewat FFT 8192 titik (bin ganjil). */
    private static double[] mdct(double[] x, double[] jendela) {
        int n = 4 * FRAME;
        double[] re = new double[n], im = new double[n];
        for (int i = 0; i < 2 * FRAME; i++) re[i] = x[i] * jendela[i];
        fft(re, im);
        double[] keluar = new double[KOEF];
        for (int k = 0; k < KOEF; k++) {
            int m = 2 * k + 1;
            double phi = 2 * Math.PI * (FRAME / 2 + 0.5) * m / n;
            // Tanda berlawanan dengan IMDCT dekoder WMA (terbukti
            // korelasi dekode ffmpeg -0,993 sebelum dibalik).
            keluar[k] = -(Math.cos(phi) * re[m] + Math.sin(phi) * im[m]);
        }
        return keluar;
    }

    private static void fft(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                double t = re[i]; re[i] = re[j]; re[j] = t;
                t = im[i]; im[i] = im[j]; im[j] = t;
            }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double sudut = -2 * Math.PI / len;
            double wr = Math.cos(sudut), wi = Math.sin(sudut);
            for (int i = 0; i < n; i += len) {
                double cr = 1, ci = 0;
                for (int j = 0; j < len / 2; j++) {
                    int a = i + j, b = a + len / 2;
                    double vr = re[b] * cr - im[b] * ci;
                    double vi = re[b] * ci + im[b] * cr;
                    re[b] = re[a] - vr; im[b] = im[a] - vi;
                    re[a] += vr; im[a] += vi;
                    double t = cr * wr - ci * wi;
                    ci = cr * wi + ci * wr; cr = t;
                }
            }
        }
    }

    private static int tabelKoef(int kbps, int fs) {
        double bps1 = kbps * 1000.0 / (2.0 * fs) * 1.6;
        return bps1 < 0.72 ? 0 : bps1 < 1.16 ? 1 : 2;
    }

    // Galat model terakhir + lereng aktif (pilih mode/bingkai).
    private static double galatTerakhir;
    private static int lerengAktif = 1;

    /**
     * Enkode satu bingkai dengan dua mode eksponen (lereng 1
     * dan rata/lereng 0), pilih galat model terkecil
     * (harness 128k: 21,94 ke 22,78 dB, akor tidak turun).
     */
    private static byte[] enkodeBingkaiPilih(double[][] spektrum,
            int kbps, int fs, int blockAlign) {
        lerengAktif = 1;
        byte[] a = enkodeBingkai(spektrum, kbps, fs, blockAlign);
        double ga = galatTerakhir;
        lerengAktif = 0;
        byte[] b = enkodeBingkai(spektrum, kbps, fs, blockAlign);
        double gb = galatTerakhir;
        lerengAktif = 1;
        return ga <= gb ? a : b;
    }

    private static byte[] enkodeBingkai(double[][] spektrum, int kbps,
            int fs, int blockAlign) {
        double maks = 0;
        for (double[] sp : spektrum)
            for (double v : sp) maks = Math.max(maks, Math.abs(v));
        BitMsb bw = new BitMsb();
        if (maks == 0) { // senyap: kedua kanal tidak dikode
            bw.tulis(0, 3);
            return bw.selesai(blockAlign);
        }
        // Penguatan total dipilih agar level terbesar sekitar 400
        // (muat 9 bit escape) di pita terkeras.
        int tg = (int) Math.round(20 * Math.log10(maks * 32768 / 400));
        tg = Math.max(45, Math.min(240, tg));
        double skala = 32768 / Math.pow(10, tg * 0.05);
        // Pita eksponen tiap koefisien dari frekuensi tengahnya.
        int[] pitaKoef = new int[KOEF];
        for (int i = 0; i < KOEF; i++) {
            double f = (i + 0.5) * fs / (2.0 * FRAME);
            int pita = 0;
            while (pita < BATAS_PITA.length && f >= BATAS_PITA[pita])
                pita++;
            pitaKoef[i] = pita;
        }
        // Eksponen per pita: puncak pita dinormalkan ke level
        // sekitar 400, rentang dibatasi 8 langkah dan lereng
        // antar pita 1 langkah (lereng curam terbukti menurunkan
        // SNR dekode ffmpeg pada sinyal kompleks, lereng 1
        // hampir menyamai eksponen rata sambil tetap memberi
        // kuantisasi lebih halus di pita tenang). Dekoder
        // menormalkan skala terhadap eksponen terbesar, jadi
        // yang dipakai untuk level adalah eksponen relatif
        // terhadap maksimumnya.
        int[][] deltaExp = new int[2][PITA_EKSPONEN];
        double[][] faktorPita = new double[2][PITA_EKSPONEN];
        int bitEksponen = 0;
        for (int ch = 0; ch < 2; ch++) {
            double[] puncak = new double[PITA_EKSPONEN];
            for (int i = 0; i < KOEF; i++)
                puncak[pitaKoef[i]] = Math.max(puncak[pitaKoef[i]],
                        Math.abs(spektrum[ch][i]));
            int[] ingin = new int[PITA_EKSPONEN];
            for (int pita = 0; pita < PITA_EKSPONEN; pita++) {
                double rasio = puncak[pita] / maks;
                ingin[pita] = rasio <= 0 ? -8 : Math.max(-8,
                        Math.min(0, (int) Math.round(
                                Math.log10(rasio) / 0.0625)));
            }
            // Aktual tidak boleh di bawah ingin (level puncak
            // akan jenuh 511) dan lerengnya dibatasi 1 per pita:
            // selubung atas ingin dengan lereng terbatas, dihitung
            // sapuan maju-mundur sampai stabil.
            int[] aktual = ingin.clone();
            for (int ulang = 0; ulang < PITA_EKSPONEN; ulang++) {
                for (int pita = 1; pita < PITA_EKSPONEN; pita++)
                    aktual[pita] = Math.max(aktual[pita],
                            aktual[pita - 1] - lerengAktif);
                for (int pita = PITA_EKSPONEN - 2; pita >= 0; pita--)
                    aktual[pita] = Math.max(aktual[pita],
                            aktual[pita + 1] - lerengAktif);
            }
            int maksAktual = aktual[0];
            for (int pita = 1; pita < PITA_EKSPONEN; pita++) {
                int d = aktual[pita] - aktual[pita - 1];
                deltaExp[ch][pita] = d;
                maksAktual = Math.max(maksAktual, aktual[pita]);
                bitEksponen += KODE_DELTA[d + 5][1];
            }
            bitEksponen += 1; // kode pita pertama selalu nol
            for (int pita = 0; pita < PITA_EKSPONEN; pita++)
                faktorPita[ch][pita] = Math.pow(10,
                        (aktual[pita] - maksAktual) * 0.0625);
        }
        int tabel = tabelKoef(kbps, fs);
        int[] kode = KODE[tabel];
        int bitEscape = kode[1] + 9 + 11 + 1;
        int anggaran = blockAlign * 8 - 3 - 14 - bitEksponen
                - 2 * kode[3] - 8;
        // Penguatan total disapu: penguatan lebih besar membuat
        // level kecil sehingga kode Huffman run/level (2-12 bit
        // + tanda, hasil probe MesinWmaHuffman) menggantikan
        // escape 32 bit dan jauh lebih banyak koefisien muat.
        // Calon dipilih serakah menurut hemat galat per bit,
        // lalu dibuang/ditambah sampai bit sungguhannya (run
        // antar koefisien terpilih) pas anggaran; calon
        // penguatan dengan galat total terkecil yang dipakai.
        int[][] level = null;
        boolean[][] simpan = null;
        int tgPilih = tg;
        double galatTerbaik = Double.MAX_VALUE;
        double energi = 0;
        for (double[] sp : spektrum)
            for (double v : sp) energi += v * v;
        for (int geserDb : new int[]{0, 6, 12, 18, 24, 30}) {
            if (tg + geserDb > 250) continue;
            double skalaD = skala / Math.pow(10, geserDb / 20.0);
            int[][] levD = new int[2][KOEF];
            double[][] hemat = new double[2][KOEF];
            double[][] hematNyata = new double[2][KOEF];
            double[][] rasio = new double[2][KOEF];
            Integer[] calon = new Integer[2 * KOEF];
            int nCalon = 0;
            for (int ch = 0; ch < 2; ch++)
                for (int i = 0; i < KOEF; i++) {
                    double faktor = faktorPita[ch][pitaKoef[i]];
                    long v = Math.round(
                            spektrum[ch][i] * skalaD / faktor);
                    int lev = (int) Math.max(-511,
                            Math.min(511, v));
                    levD[ch][i] = lev;
                    if (lev == 0) continue;
                    double langkah = faktor / skalaD;
                    double c = spektrum[ch][i];
                    double sisaGalat = c - lev * langkah;
                    hematNyata[ch][i] = c * c - sisaGalat * sisaGalat;
                    hemat[ch][i] = hematNyata[ch][i]
                            // Penalti langkah^2 membuang
                            // koefisien level kecil berhemat
                            // semu (aliasing MDCT tidak pulih);
                            // besarnya per bitrate dari harness:
                            // 40k/44,1kHz penalti 3, selain itu
                            // di bawah 96k tanpa penalti, 96k
                            // ke atas penalti 6.
                            - (kbps >= 96 ? 6 : kbps <= 40 && fs <= 44100 ? 3 : 0)
                            * langkah * langkah;
                    if (hemat[ch][i] <= 0) continue;
                    int huff = MesinWmaHuffman.kode(tabel, 0,
                            Math.abs(lev));
                    int biaya = huff >= 0 ? (huff & 31) + 5
                            : bitEscape;
                    rasio[ch][i] = hemat[ch][i] / biaya;
                    calon[nCalon++] = ch * KOEF + i;
                }
            Arrays.sort(calon, 0, nCalon, (x, y) -> Double.compare(
                    rasio[y / KOEF][y % KOEF],
                    rasio[x / KOEF][x % KOEF]));
            boolean[][] simD = new boolean[2][KOEF];
            int taksiran = 0;
            for (int i = 0; i < nCalon; i++) {
                int ch = calon[i] / KOEF, pos = calon[i] % KOEF;
                int huff = MesinWmaHuffman.kode(tabel, 0,
                        Math.abs(levD[ch][pos]));
                int biaya = huff >= 0 ? (huff & 31) + 5 : bitEscape;
                if (taksiran + biaya > anggaran) continue;
                taksiran += biaya;
                simD[ch][pos] = true;
            }
            // Bit sungguhan menurut run antar koefisien
            // terpilih, dihitung inkremental dari tetangga
            // terpilih agar buang/tambah akurat dan tuntas
            // (bukan hanya 150 calon pertama).
            int[][] sebelum = new int[2][KOEF];
            int[][] sesudah = new int[2][KOEF];
            for (int ch = 0; ch < 2; ch++) {
                int akhir = -1;
                for (int i = 0; i < KOEF; i++) {
                    sebelum[ch][i] = akhir;
                    if (simD[ch][i]) akhir = i;
                }
                akhir = -1;
                for (int i = KOEF - 1; i >= 0; i--) {
                    sesudah[ch][i] = akhir;
                    if (simD[ch][i]) akhir = i;
                }
            }
            java.util.function.IntBinaryOperator biayaRun =
                    (run, lev) -> {
                        int huff = MesinWmaHuffman.kode(tabel,
                                run, lev);
                        return huff >= 0 ? (huff & 31) + 1
                                : bitEscape;
                    };
            int bitKini = 0;
            for (int ch = 0; ch < 2; ch++)
                for (int i = 0; i < KOEF; i++)
                    if (simD[ch][i]) bitKini += biayaRun.applyAsInt(
                            i - sebelum[ch][i] - 1,
                            Math.abs(levD[ch][i]));
            while (bitKini > anggaran) {
                int chBuang = -1, posBuang = -1;
                double rasioTerburuk = Double.MAX_VALUE;
                for (int ch = 0; ch < 2; ch++)
                    for (int i = 0; i < KOEF; i++)
                        if (simD[ch][i]
                                && rasio[ch][i] < rasioTerburuk) {
                            rasioTerburuk = rasio[ch][i];
                            chBuang = ch; posBuang = i;
                        }
                if (chBuang < 0) break;
                int prev = sebelum[chBuang][posBuang];
                int next = sesudah[chBuang][posBuang];
                bitKini -= biayaRun.applyAsInt(
                        posBuang - prev - 1,
                        Math.abs(levD[chBuang][posBuang]));
                if (next >= 0) {
                    bitKini -= biayaRun.applyAsInt(
                            next - posBuang - 1,
                            Math.abs(levD[chBuang][next]));
                    bitKini += biayaRun.applyAsInt(
                            next - prev - 1,
                            Math.abs(levD[chBuang][next]));
                    sebelum[chBuang][next] = prev;
                }
                if (prev >= 0) sesudah[chBuang][prev] = next;
                simD[chBuang][posBuang] = false;
            }
            for (int i = 0; i < nCalon; i++) {
                int ch = calon[i] / KOEF, pos = calon[i] % KOEF;
                if (simD[ch][pos]) continue;
                int prev = sebelum[ch][pos];
                int next = sesudah[ch][pos];
                int delta = biayaRun.applyAsInt(pos - prev - 1,
                        Math.abs(levD[ch][pos]));
                if (next >= 0) {
                    delta -= biayaRun.applyAsInt(next - prev - 1,
                            Math.abs(levD[ch][next]));
                    delta += biayaRun.applyAsInt(next - pos - 1,
                            Math.abs(levD[ch][next]));
                }
                if (bitKini + delta > anggaran) continue;
                bitKini += delta;
                simD[ch][pos] = true;
                if (prev >= 0) sesudah[ch][prev] = pos;
                if (next >= 0) sebelum[ch][next] = pos;
                // Tetangga calon di antara prev dan next
                // harus menunjuk koefisien baru ini.
                for (int j = prev + 1; j < pos; j++)
                    sesudah[ch][j] = pos;
                for (int j = pos + 1; j < (next < 0 ? KOEF : next);
                        j++)
                    sebelum[ch][j] = pos;
            }
            double galat = energi;
            for (int ch = 0; ch < 2; ch++)
                for (int i = 0; i < KOEF; i++)
                    if (simD[ch][i]) galat -= hematNyata[ch][i];
            if (galat < galatTerbaik) {
                galatTerbaik = galat;
                level = levD;
                simpan = simD;
                tgPilih = tg + geserDb;
            }
        }
        tg = tgPilih;
        bw.tulis(0, 1); // bukan stereo tengah/sisi
        bw.tulis(1, 1); // kanal kiri dikode
        bw.tulis(1, 1); // kanal kanan dikode
        int sisa = tg - 1;
        while (sisa >= 127) { bw.tulis(127, 7); sisa -= 127; }
        bw.tulis(sisa, 7);
        // Eksponen per pita: pita pertama kode nol, berikutnya
        // delta berkode VLC.
        for (int ch = 0; ch < 2; ch++) {
            bw.tulis(0, 1);
            for (int pita = 1; pita < PITA_EKSPONEN; pita++) {
                int[] kd = KODE_DELTA[deltaExp[ch][pita] + 5];
                bw.tulis(kd[0], kd[1]);
            }
        }
        for (int ch = 0; ch < 2; ch++) {
            int offset = 0;
            for (int i = 0; i < KOEF; i++) {
                if (!simpan[ch][i]) continue;
                int lev = level[ch][i];
                int huff = MesinWmaHuffman.kode(tabel, i - offset,
                        Math.abs(lev));
                if (huff >= 0) {
                    bw.tulis(huff >> 5, huff & 31);  // Huffman
                } else {
                    bw.tulis(kode[0], kode[1]);      // escape
                    bw.tulis(Math.abs(lev), 9);      // level
                    bw.tulis(i - offset, 11);        // run
                }
                bw.tulis(lev > 0 ? 1 : 0, 1);        // tanda
                offset = i + 1;
            }
            bw.tulis(kode[2], kode[3]);              // akhir blok
        }
        galatTerakhir = galatTerbaik;
        return bw.selesai(blockAlign);
    }
}
