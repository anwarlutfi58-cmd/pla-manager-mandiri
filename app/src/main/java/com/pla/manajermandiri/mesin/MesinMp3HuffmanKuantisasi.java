package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;

/** Bagian MesinMp3: rencana Huffman, kuantisasi, coba gain dan tulis granule.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinMp3, bukan layar/kelas tersendiri. */
abstract class MesinMp3HuffmanKuantisasi extends MesinMp3TabelPilih {
    /** Rencana Huffman untuk nilai is tertentu: isi hasil, kembalikan bit. */
    static int rencanaHuffman(int[] is, int[] batas, HasilGranul hasil) {
        int terakhir = -1;
        for (int i = 575; i >= 0; i--) if (is[i] != 0) { terakhir = i; break; }
        if (terakhir < 0) {
            hasil.bigValues = 0;
            hasil.count1Quad = 0;
            hasil.tabel = new int[]{1, 1, 1};
            hasil.count1Select = 0;
            hasil.bitHuffman = 0;
            return 0;
        }
        int b0 = Math.min(288, (terakhir + 2) / 2);
        int batasRegion0 = batas[8] / 2;   // pasangan big values region 0
        int batasRegion1 = batas[16] / 2;  // pasangan sampai akhir region 1
        int bitTerbaik = Integer.MAX_VALUE;
        int bigTerbaik = b0, quadTerbaik = 0, selTerbaik = 0;
        int[] tabelTerbaik = {1, 1, 1};
        for (int big = b0; big >= Math.max(0, b0 - 32); big--) {
            // Garis sesudah big values harus -1/0/1 untuk count1.
            boolean sah = true;
            for (int i = 2 * big; i <= terakhir; i++)
                if (Math.abs(is[i]) > 1) { sah = false; break; }
            if (!sah) break;
            int quad = terakhir + 1 > 2 * big ? (terakhir + 1 - 2 * big + 3) / 4 : 0;
            if (2 * big + 4 * quad > 576) continue;
            int[] tabel = new int[3];
            int bit = 0;
            for (int region = 0; region < 3; region++) {
                int p0 = region == 0 ? 0 : region == 1 ? batasRegion0 : batasRegion1;
                int p1 = region == 0 ? batasRegion0 : region == 1 ? batasRegion1 : 288;
                p0 = Math.min(p0, big);
                p1 = Math.min(p1, big);
                if (p1 <= p0) { tabel[region] = 1; continue; }
                int maks = 0;
                for (int p = p0; p < p1; p++)
                    maks = Math.max(maks, Math.max(Math.abs(is[2 * p]), Math.abs(is[2 * p + 1])));
                if (maks == 0) { tabel[region] = 0; continue; } // tabel 0: tanpa bit
                // Calon tabel: kecil, 15, keluarga 16, keluarga 24.
                int[][] calon = {
                    {1, 1}, {3, 2}, {6, 3}, {9, 5}, {12, 7}, {15, 15},
                };
                int bitRegionTerbaik = Integer.MAX_VALUE, tabelRegionTerbaik = 15;
                for (int[] c : calon) {
                    if (maks > c[1]) continue;
                    int b = bitRegion(is, p0, p1, c[0]);
                    if (b < bitRegionTerbaik) { bitRegionTerbaik = b; tabelRegionTerbaik = c[0]; }
                }
                for (int keluarga = 0; keluarga < 2; keluarga++) {
                    int dasar = keluarga == 0 ? 16 : 24;
                    for (int t = dasar; t < dasar + 8; t++) {
                        int lin = linbitsTabel(t);
                        if (maks > 15 + (1 << lin) - 1) continue;
                        int b = bitRegion(is, p0, p1, t);
                        if (b < bitRegionTerbaik) { bitRegionTerbaik = b; tabelRegionTerbaik = t; }
                        break; // linbits terkecil yang cukup untuk keluarga ini
                    }
                }
                tabel[region] = tabelRegionTerbaik;
                bit += bitRegionTerbaik;
            }
            // Count1: pilih tabel A atau B yang lebih hemat.
            int bitA = 0, bitB = 0;
            for (int q = 0; q < quad; q++) {
                int pola = 0, tanda = 0;
                for (int j = 0; j < 4; j++) {
                    int idx = 2 * big + 4 * q + j;
                    int v = idx < 576 ? is[idx] : 0;
                    pola = (pola << 1) | (v != 0 ? 1 : 0);
                    if (v != 0) tanda++;
                }
                bitA += (COUNT1_A[pola] & 31) + tanda;
                bitB += 4 + tanda;
            }
            int sel = bitB < bitA ? 1 : 0;
            bit += Math.min(bitA, bitB);
            if (bit < bitTerbaik) {
                bitTerbaik = bit;
                bigTerbaik = big;
                quadTerbaik = quad;
                selTerbaik = sel;
                tabelTerbaik = tabel;
            }
        }
        hasil.bigValues = bigTerbaik;
        hasil.count1Quad = quadTerbaik;
        hasil.tabel = tabelTerbaik;
        hasil.count1Select = selTerbaik;
        hasil.bitHuffman = bitTerbaik;
        return bitTerbaik;
    }

    static int bitRegion(int[] is, int p0, int p1, int tabel) {
        int[] huff = tabelHuffman(tabel);
        int lin = linbitsTabel(tabel);
        int bit = 0;
        for (int p = p0; p < p1; p++) {
            int x = Math.abs(is[2 * p]), y = Math.abs(is[2 * p + 1]);
            bit += huff[Math.min(x, 15) * 16 + Math.min(y, 15)] & 31;
            if (x >= 15 && lin > 0) bit += lin;
            if (x != 0) bit++;
            if (y >= 15 && lin > 0) bit += lin;
            if (y != 0) bit++;
        }
        return bit;
    }

    /**
     * Kuantisasi garis MDCT X menjadi is dengan global gain dicari
     * (pencarian biner) supaya bit Huffman muat di anggaran.
     * Dekoder membalik: xr = tanda*|is|^(4/3) * 2^((gg-210)/4) * 2^(-sf/2),
     * jadi is = bulat((|X| * 2^(-(gg-210)/4) * 2^(sf/2))^(3/4)).
     */
    static HasilGranul kuantisasi(double[] X, int[] batas, int anggaranBit) {
        HasilGranul hasil = new HasilGranul();
        double[] maksBand = new double[22];
        double maks = 0;
        for (int band = 0; band < 22; band++)
            for (int i = batas[band]; i < batas[band + 1]; i++) {
                maksBand[band] = Math.max(maksBand[band], Math.abs(X[i]));
                maks = Math.max(maks, Math.abs(X[i]));
            }
        if (maks == 0) {
            hasil.is = new int[576];
            hasil.globalGain = 210;
            rencanaHuffman(hasil.is, batas, hasil);
            return hasil;
        }
        // Scalefactor per band: band lebih pelan dari band terkeras
        // mendapat langkah lebih halus supaya SNR relatifnya terjaga,
        // tetapi band di bawah lantai mutlak tidak diperkuat.
        for (int band = 0; band < 21; band++) {
            if (maksBand[band] < 0.002) { hasil.sf[band] = 0; continue; }
            double rasio = maksBand[band] / maks;
            int sf = (int) Math.round(-0.5 * (Math.log(rasio) / Math.log(2)));
            hasil.sf[band] = Math.max(0, Math.min(6, sf));
        }
        int[] bandGaris = new int[576];
        for (int band = 0; band < 22; band++)
            for (int i = batas[band]; i < batas[band + 1]; i++)
                bandGaris[i] = Math.min(band, 20); // band 21 memakai sf band 20
        int anggaranHuffman = Math.max(0, anggaranBit - BIT_SF);
        // Batas bawah global gain: nilai is terbesar ditargetkan tidak
        // melebihi kisaran yang masuk akal untuk anggaran ini. Tanpa
        // batas ini pencarian bit bisa turun terlalu halus sampai is
        // jenuh di batas linbits dan amplitudo hasil dekode runtuh.
        int bandMaks = 0;
        for (int band = 0; band < 22; band++)
            if (maksBand[band] == maks) { bandMaks = Math.min(band, 20); break; }
        double targetIs = Math.max(128, Math.min(1024, anggaranBit / 2.0));
        double ggMinHitung = 210 + 4 * (Math.log(maks) / Math.log(2)
                + hasil.sf[bandMaks] / 2.0 - (4.0 / 3) * Math.log(targetIs) / Math.log(2));
        int ggMin = Math.max(0, Math.min(255, (int) Math.ceil(ggMinHitung)));
        // Pencarian biner global gain terkecil yang muat, mulai ggMin.
        int lo = ggMin, hi = 255;
        HasilGranul terbaik = null;
        while (lo <= hi) {
            int gg = (lo + hi) / 2;
            HasilGranul coba = cobaGain(X, bandGaris, batas, hasil.sf, gg);
            if (coba.bitHuffman <= anggaranHuffman) {
                terbaik = coba;
                hi = gg - 1;
            } else {
                lo = gg + 1;
            }
        }
        if (terbaik == null) terbaik = cobaGain(X, bandGaris, batas, hasil.sf, 255);
        for (int i = 0; i < 24 && terbaik.bitHuffman > anggaranHuffman && terbaik.globalGain < 255; i++)
            terbaik = cobaGain(X, bandGaris, batas, hasil.sf, terbaik.globalGain + 1);
        return terbaik;
    }

    static HasilGranul cobaGain(double[] X, int[] bandGaris, int[] batas, int[] sf, int gg) {
        HasilGranul hasil = new HasilGranul();
        hasil.sf = sf;
        hasil.globalGain = gg;
        hasil.is = new int[576];
        double dasar = Math.pow(2, -(gg - 210) / 4.0);
        double[] penguat = new double[21];
        for (int band = 0; band < 21; band++) penguat[band] = dasar * Math.pow(2, sf[band] / 2.0);
        for (int i = 0; i < 576; i++) {
            double a = Math.abs(X[i]);
            if (a == 0) continue;
            double q = Math.pow(a * penguat[bandGaris[i]], 0.75);
            // Pilih is yang hasil dekodenya, is^(4/3), paling dekat ke
            // q^(4/3). Membulatkan q begitu saja menaikkan terlalu
            // banyak garis kecil ke 1 dan membengkakkan RMS materi padat.
            int v = (int) Math.floor(q);
            if (v < 8206) {
                double target = Math.pow(q, 4.0 / 3);
                if (Math.abs(PANGKAT43[v + 1] - target) < Math.abs(PANGKAT43[v] - target)) v++;
            }
            if (v > 8206) v = 8206;
            hasil.is[i] = X[i] < 0 ? -v : v;
        }
        rencanaHuffman(hasil.is, batas, hasil);
        return hasil;
    }

    /** Tulis scalefactor dan Huffman satu granule; kembalikan bit tertulis. */
    static long tulisGranul(PenulisBit bw, HasilGranul g, int[] batas) {
        long awal = bw.totalBit;
        for (int band = 0; band < 21; band++) bw.tulis(g.sf[band], 3);
        int batasRegion0 = batas[8] / 2;
        int batasRegion1 = batas[16] / 2;
        for (int p = 0; p < g.bigValues; p++) {
            int region = p < batasRegion0 ? 0 : p < batasRegion1 ? 1 : 2;
            int tabel = g.tabel[region];
            if (tabel == 0) continue; // pasangan nol tanpa bit
            int x = g.is[2 * p], y = g.is[2 * p + 1];
            int kode = tabelHuffman(tabel)[Math.min(Math.abs(x), 15) * 16 + Math.min(Math.abs(y), 15)];
            bw.tulis(kode >> 5, kode & 31);
            int lin = linbitsTabel(tabel);
            if (Math.abs(x) >= 15 && lin > 0) bw.tulis(Math.abs(x) - 15, lin);
            if (x != 0) bw.tulis(x < 0 ? 1 : 0, 1);
            if (Math.abs(y) >= 15 && lin > 0) bw.tulis(Math.abs(y) - 15, lin);
            if (y != 0) bw.tulis(y < 0 ? 1 : 0, 1);
        }
        for (int q = 0; q < g.count1Quad; q++) {
            int pola = 0;
            int[] v = new int[4];
            for (int j = 0; j < 4; j++) {
                int idx = 2 * g.bigValues + 4 * q + j;
                v[j] = idx < 576 ? g.is[idx] : 0;
                pola = (pola << 1) | (v[j] != 0 ? 1 : 0);
            }
            if (g.count1Select == 0) {
                int kode = COUNT1_A[pola];
                bw.tulis(kode >> 5, kode & 31);
            } else {
                bw.tulis(15 - pola, 4);
            }
            for (int j = 0; j < 4; j++)
                if (v[j] != 0) bw.tulis(v[j] < 0 ? 1 : 0, 1);
        }
        return bw.totalBit - awal;
    }
}
