package com.pla.manajermandiri.mesin;

/** Bagian MesinMp3: rencana Huffman, kuantisasi dengan pembentukan
 * derau (noise shaping) per band, dan tulis granule.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinMp3, bukan layar/kelas tersendiri.
 *
 * Cara kerja kuantisasi satu granule-kanal:
 * 1. Ambang masking per band dari ATH + penyebaran energi band.
 *    Band yang energinya jauh di bawah ambang dinolkan (derau
 *    kuantisasi di sana lebih besar daripada bunyinya sendiri).
 * 2. Scalefactor efektif s2 per band (langkah derau -3 dB per
 *    +1 s2) dimulai dari ambang, lalu disesuaikan iteratif:
 *    distorsi terukur per band dibandingkan ambang, s2 band yang
 *    distorsinya menonjol diperhalus, yang tenggelam dikasarkan.
 * 3. Global gain dicari dengan langkah secant dari kemiringan
 *    bit, bukan pencarian biner penuh; sisa bit sesudah langkah
 *    gain bulat dipakai memperhalus band terburuk.
 * 4. Representasi s2 ke scalefactor dipilih termurah di antara
 *    scalefac_compress/skala/preflag yang sah, jadi bit
 *    scalefactor tidak selalu 63.
 */
abstract class MesinMp3HuffmanKuantisasi extends MesinMp3TabelPilih {
    /** Penyangga kerja kuantisasi, dipakai ulang semua granule. */
    static final class Ruang {
        final float[] a34 = new float[576];   // |X|^(3/4), nol bila band dinolkan
        final int[] isCoba = new int[576];
        final double[] energiBand = new double[22];
        final double[] thrBand = new double[22];
        final double[] distBand = new double[22];
        final int[] s2 = new int[21];
        final int[] s2Pakai = new int[21];
        final boolean[] bandNol = new boolean[22];
        // Rencana Huffman: prefix bit per region/tabel calon.
        final int[][][] prefix = new int[3][8][289];
        final int[][] tabelCalon = new int[3][8];
        final int[] jumlahCalon = new int[3];
        // Goresan lain supaya tidak ada alokasi per granule.
        final float[] faktor = new float[22];
        final double[] level = new double[22];
        final double[] langkah = new double[22];
        final double[] s2Mentah = new double[21];
        final int[] delta = new int[21];
        final int[] sfCoba = new int[21];
        final int[] s2Coba = new int[21];
        final int[] sfTerbaik = new int[21];
        final int[] s2Terbaik = new int[21];
        final int[] isSimpan = new int[576];
        final int[] tabelSimpan = new int[3];
    }

    // ------------------------------------------------------------------
    // Rencana Huffman.
    // ------------------------------------------------------------------
    /** Rencana Huffman untuk nilai is: isi hasil, kembalikan bit.
     *  Sama optimumnya dengan mencoba semua big_values dan tabel,
     *  tetapi biaya region dihitung sekali sebagai prefix-sum. */
    static int rencanaHuffman(int[] is, int[] batas, HasilGranul hasil,
                              Ruang ruang) {
        int terakhir = -1, terakhirBesar = -1;
        for (int i = 575; i >= 0; i--) {
            if (is[i] != 0 && terakhir < 0) terakhir = i;
            if (Math.abs(is[i]) > 1) { terakhirBesar = i; break; }
        }
        if (terakhir < 0) {
            hasil.bigValues = 0;
            hasil.count1Quad = 0;
            hasil.tabel[0] = hasil.tabel[1] = hasil.tabel[2] = 1;
            hasil.count1Select = 0;
            hasil.bitHuffman = 0;
            return 0;
        }
        int b0 = Math.min(288, (terakhir + 2) / 2);
        // big terkecil yang sah: garis sesudahnya semua -1/0/1.
        int bigMin = Math.max(0, Math.max(b0 - 32, terakhirBesar / 2 + 1));
        int[] awalRegion = {0, batas[8] / 2, batas[16] / 2};
        int[] akhirRegion = {batas[8] / 2, batas[16] / 2, 288};
        for (int region = 0; region < 3; region++) {
            int p0 = awalRegion[region];
            int p1 = Math.min(akhirRegion[region], b0);
            int maks = 0;
            for (int p = p0; p < p1; p++)
                maks = Math.max(maks, Math.max(Math.abs(is[2 * p]),
                        Math.abs(is[2 * p + 1])));
            int n = calonTabel(maks, ruang.tabelCalon[region]);
            ruang.jumlahCalon[region] = n;
            for (int c = 0; c < n; c++) {
                int tabel = ruang.tabelCalon[region][c];
                int[] pref = ruang.prefix[region][c];
                pref[0] = 0;
                if (tabel == 0) {
                    for (int p = p0; p < p1; p++) pref[p - p0 + 1] = 0;
                    continue;
                }
                int[] huff = tabelHuffman(tabel);
                int lin = linbitsTabel(tabel);
                int maksTabel = MAKS_TABEL[tabel];
                int bit = 0;
                for (int p = p0; p < p1; p++) {
                    int x = Math.abs(is[2 * p]), y = Math.abs(is[2 * p + 1]);
                    if (x > maksTabel || y > maksTabel) {
                        bit += 10000; // tabel tidak sanggup, jangan dipilih
                    } else {
                        bit += huff[Math.min(x, 15) * 16 + Math.min(y, 15)] & 31;
                        if (x >= 15) bit += lin;
                        if (x != 0) bit++;
                        if (y >= 15) bit += lin;
                        if (y != 0) bit++;
                    }
                    pref[p - p0 + 1] = bit;
                }
            }
        }
        int bitTerbaik = Integer.MAX_VALUE;
        int bigTerbaik = b0, quadTerbaik = 0, selTerbaik = 0;
        int tabelTerbaik0 = 1, tabelTerbaik1 = 1, tabelTerbaik2 = 1;
        for (int big = bigMin; big <= b0; big++) {
            int quad = terakhir + 1 > 2 * big
                    ? (terakhir + 1 - 2 * big + 3) / 4 : 0;
            if (2 * big + 4 * quad > 576) continue;
            int bit = 0;
            int tabel0 = 1, tabel1 = 1, tabel2 = 1;
            for (int region = 0; region < 3; region++) {
                int p0 = awalRegion[region];
                int p1 = Math.min(akhirRegion[region], big);
                if (p1 <= p0) continue;
                int bitRegionTerbaik = Integer.MAX_VALUE, tabelTerbaikR = 1;
                for (int c = 0; c < ruang.jumlahCalon[region]; c++) {
                    int b = ruang.prefix[region][c][p1 - p0];
                    if (b < bitRegionTerbaik) {
                        bitRegionTerbaik = b;
                        tabelTerbaikR = ruang.tabelCalon[region][c];
                    }
                }
                if (region == 0) tabel0 = tabelTerbaikR;
                else if (region == 1) tabel1 = tabelTerbaikR;
                else tabel2 = tabelTerbaikR;
                bit += bitRegionTerbaik;
            }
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
                tabelTerbaik0 = tabel0;
                tabelTerbaik1 = tabel1;
                tabelTerbaik2 = tabel2;
            }
        }
        hasil.bigValues = bigTerbaik;
        hasil.count1Quad = quadTerbaik;
        hasil.tabel[0] = tabelTerbaik0;
        hasil.tabel[1] = tabelTerbaik1;
        hasil.tabel[2] = tabelTerbaik2;
        hasil.count1Select = selTerbaik;
        hasil.bitHuffman = bitTerbaik;
        return bitTerbaik;
    }

    /** Tabel calon untuk nilai terbesar region; kembalikan jumlahnya.
     *  Semua tabel baku yang sanggup dipertimbangkan, termasuk
     *  2/5/7/8/10/11/13 yang dulu tidak pernah dipilih. Keluarga
     *  16/24 memakai linbits terkecil yang cukup. */
    static int calonTabel(int maks, int[] keluar) {
        if (maks == 0) { keluar[0] = 0; return 1; }
        int[] dasar;
        if (maks <= 1) dasar = new int[]{1, 2, 3};
        else if (maks <= 2) dasar = new int[]{2, 3, 5, 6};
        else if (maks <= 3) dasar = new int[]{3, 5, 6, 7};
        else if (maks <= 5) dasar = new int[]{6, 7, 8, 9, 10};
        else if (maks <= 7) dasar = new int[]{9, 10, 11, 12, 13};
        else if (maks <= 15) dasar = new int[]{12, 13, 15, 16, 24};
        else {
            int t16 = 16, t24 = 24;
            while (t16 < 23 && MAKS_TABEL[t16] < maks) t16++;
            while (t24 < 31 && MAKS_TABEL[t24] < maks) t24++;
            keluar[0] = 13; // cadangan bila big_values menyusut
            keluar[1] = t16;
            keluar[2] = t24;
            return 3;
        }
        System.arraycopy(dasar, 0, keluar, 0, dasar.length);
        return dasar.length;
    }

    // ------------------------------------------------------------------
    // Ambang masking dan bobot kebutuhan bit.
    // ------------------------------------------------------------------
    /** Isi energiBand dan thrBand (ambang masking) dari garis X. */
    static void hitungAmbang(float[] X, int[] batas, int idxFs,
                             Ruang ruang) {
        double[] level = ruang.level;
        for (int band = 0; band < 22; band++) {
            double e = 0;
            for (int i = batas[band]; i < batas[band + 1]; i++)
                e += (double) X[i] * X[i];
            ruang.energiBand[band] = e;
            int n = batas[band + 1] - batas[band];
            level[band] = 10 * Math.log10(e / n + 1e-18);
        }
        for (int band = 0; band < 22; band++) {
            int n = batas[band + 1] - batas[band];
            double thrDb = 10 * Math.log10(ATH_BAND[idxFs][band]);
            for (int j = 0; j < 22; j++) {
                // Penyebaran masking: ke atas landai, ke bawah curam.
                double mask = level[j] - 15
                        - (j < band ? 11.0 * (band - j) : 24.0 * (j - band));
                if (mask > thrDb) thrDb = mask;
            }
            ruang.thrBand[band] = n * Math.pow(10, thrDb / 10);
        }
    }

    /** Perkiraan kebutuhan bit satu granule-kanal untuk membagi
     *  anggaran frame: entropi garis di atas ambang masking. */
    static double bobotKebutuhan(float[] X, int[] batas, int idxFs,
                                 Ruang ruang) {
        hitungAmbang(X, batas, idxFs, ruang);
        double bobot = 8;
        for (int band = 0; band < 22; band++) {
            double rasio = ruang.energiBand[band] / ruang.thrBand[band];
            if (rasio > 1) {
                int n = batas[band + 1] - batas[band];
                bobot += n * 0.5 * (Math.log(rasio) / Math.log(2));
            }
        }
        return bobot;
    }

    // ------------------------------------------------------------------
    // Kuantisasi satu granule-kanal.
    // ------------------------------------------------------------------
    /**
     * Kuantisasi garis MDCT X ke hasil dengan anggaran bit total
     * (scalefactor + Huffman). ggHint adalah global gain granule
     * sejenis sebelumnya untuk memulai pencarian; kembalikan
     * global gain terpakai sebagai hint berikutnya.
     * Dekoder membalik: xr = tanda*|is|^(4/3) * 2^((gg-210)/4)
     * * 2^(-s2/2), jadi is = bulat((|X|*2^(-(gg-210)/4+s2/2))^(3/4)).
     */
    static int kuantisasi(float[] X, int[] batas, int idxFs,
                          int anggaranBit, HasilGranul hasil,
                          Ruang ruang, int ggHint) {
        hitungAmbang(X, batas, idxFs, ruang);
        int[] bandGaris = BAND_GARIS[idxFs];
        double maks = 0;
        for (int i = 0; i < 576; i++) maks = Math.max(maks, Math.abs(X[i]));
        if (maks == 0 || anggaranBit < 24) {
            java.util.Arrays.fill(hasil.is, 0);
            java.util.Arrays.fill(hasil.sf, 0);
            hasil.globalGain = 210;
            hasil.kompresSf = 0;
            hasil.skalaSf = 0;
            hasil.preflag = 0;
            hasil.bitSf = 0;
            rencanaHuffman(hasil.is, batas, hasil, ruang);
            return ggHint;
        }
        // Band jauh di bawah ambang dinolkan: mengkodekannya hanya
        // menambah derau yang lebih besar dari bunyinya.
        // Anggaran besar: band pelan (termasuk HF) dipertahankan
        // lebih banyak supaya suara asli tidak dibuang percuma.
        double faktorNol = anggaranBit > 1600 ? 0.05
                : anggaranBit > 1000 ? 0.15 : 0.35;
        for (int band = 0; band < 22; band++)
            ruang.bandNol[band] = ruang.energiBand[band]
                    < ruang.thrBand[band] * faktorNol;
        for (int i = 0; i < 576; i++) {
            if (ruang.bandNol[bandGaris[i]]) { ruang.a34[i] = 0; continue; }
            double a = Math.abs(X[i]);
            // |X|^(3/4) = sqrt(|X| * sqrt(|X|)), tanpa Math.pow.
            ruang.a34[i] = a == 0 ? 0
                    : (float) Math.sqrt(a * Math.sqrt(a));
        }
        // s2 awal dari ambang: distorsi band ~ n*2^(-s2) disetarakan
        // ambang; band terdengar terkeras jadi patokan s2=2.
        double[] s2Mentah = ruang.s2Mentah;
        double s2Min = Double.MAX_VALUE;
        for (int band = 0; band < 21; band++) {
            int n = batas[band + 1] - batas[band];
            s2Mentah[band] = Math.log(n / ruang.thrBand[band]) / Math.log(2);
            if (!ruang.bandNol[band]) s2Min = Math.min(s2Min, s2Mentah[band]);
        }
        if (s2Min == Double.MAX_VALUE) s2Min = 0;
        for (int band = 0; band < 21; band++)
            ruang.s2[band] = ruang.bandNol[band] ? 0
                    : clamp((int) Math.round(s2Mentah[band] - s2Min) + 2, 0, 15);
        // Batas bawah global gain supaya is terbesar tidak jenuh di
        // batas linbits (8206); target longgar supaya bit tidak
        // terbuang pada materi sederhana.
        int ggMin = ggMinimum(X, batas, ruang);
        int gg = clamp(ggHint, ggMin, 255);
        for (int iter = 0; iter < 2; iter++) {
            pilihRepresentasi(ruang, batas, anggaranBit, hasil);
            int anggaranHuffman = Math.max(0, anggaranBit - hasil.bitSf);
            gg = cariGain(X, bandGaris, batas, ruang, hasil,
                    anggaranHuffman, gg, ggMin);
            hasil.globalGain = gg;
            hitungDistorsi(X, bandGaris, ruang, hasil);
            if (iter == 1) break;
            if (!sesuaikanS2(X, bandGaris, batas, ruang)) break;
            ggMin = ggMinimum(X, batas, ruang);
            gg = clamp(gg, ggMin, 255);
        }
        // Bit sisa besar (biasanya gain mentok di ggMin): coba gain
        // lebih halus melewati ggMin, terima hanya bila distorsi
        // total terukur benar-benar turun (garis keras yang jenuh
        // di batas linbits ikut terhitung).
        for (int coba = 0; coba < 6; coba++) {
            int sisa = anggaranBit - hasil.part23();
            // Anggaran besar tidak ikut: garis jenuh merusak
            // pembatalan alias dekoder lebih daripada keuntungan
            // halusnya (terukur SNR PCM turun di 256/320 kbps).
            if (sisa < 60 || gg <= 0 || anggaranBit > 1500) break;
            double distSebelum = 0;
            for (int band = 0; band < 22; band++)
                distSebelum += ruang.distBand[band];
            int[] isSimpan = ruang.isSimpan;
            System.arraycopy(hasil.is, 0, isSimpan, 0, 576);
            int bigSimpan = hasil.bigValues, quadSimpan = hasil.count1Quad;
            int selSimpan = hasil.count1Select;
            int bitHuffSimpan = hasil.bitHuffman;
            System.arraycopy(hasil.tabel, 0, ruang.tabelSimpan, 0, 3);
            int ggBaru = gg - (sisa > 220 ? 2 : 1);
            cobaGain(X, bandGaris, ruang, ggBaru, hasil.is);
            rencanaHuffman(hasil.is, batas, hasil, ruang);
            boolean terima = false;
            if (hasil.part23() <= anggaranBit) {
                hasil.globalGain = ggBaru;
                hitungDistorsi(X, bandGaris, ruang, hasil);
                double distBaru = 0;
                for (int band = 0; band < 22; band++)
                    distBaru += ruang.distBand[band];
                terima = distBaru < distSebelum * 0.98;
            }
            if (terima) {
                gg = ggBaru;
            } else {
                System.arraycopy(isSimpan, 0, hasil.is, 0, 576);
                hasil.bigValues = bigSimpan;
                hasil.count1Quad = quadSimpan;
                hasil.count1Select = selSimpan;
                hasil.bitHuffman = bitHuffSimpan;
                System.arraycopy(ruang.tabelSimpan, 0, hasil.tabel, 0, 3);
                hasil.globalGain = gg;
                hitungDistorsi(X, bandGaris, ruang, hasil);
                break;
            }
        }
        hasil.globalGain = gg;
        return gg;
    }

    static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : Math.min(v, hi);
    }

    /** Global gain terkecil supaya is terbesar <= kisaran aman.
     *  Cukup dari nilai terbesar per band (22 log, bukan 576). */
    static int ggMinimum(float[] X, int[] batas, Ruang ruang) {
        double perlu = -1e9;
        for (int band = 0; band < 22; band++) {
            if (ruang.bandNol[band]) continue;
            double maks = 0;
            for (int i = batas[band]; i < batas[band + 1]; i++)
                maks = Math.max(maks, Math.abs(X[i]));
            if (maks == 0) continue;
            int bandSf = Math.min(band, 20);
            // log2(is) = 0.75*(log2|X| - (gg-210)/4 + s2/2) <= log2(5000)
            double ggPerlu = 210 + 4 * (Math.log(maks) / Math.log(2)
                    + ruang.s2[bandSf] / 2.0 - (4.0 / 3) * 12.29);
            if (ggPerlu > perlu) perlu = ggPerlu;
        }
        if (perlu == -1e9) return 0;
        return clamp((int) Math.ceil(perlu), 0, 255);
    }

    /** Pilih representasi s2 termurah (bit scalefactor + galat
     *  pembulatan s2) di antara kompres/skala/preflag yang sah. */
    static void pilihRepresentasi(Ruang ruang, int[] batas,
                                  int anggaranBit, HasilGranul hasil) {
        double skorTerbaik = Double.MAX_VALUE;
        int kompresTerbaik = 13, skalaTerbaik = 0, preTerbaik = 0;
        int[] sfTerbaik = ruang.sfTerbaik;
        int[] s2Terbaik = ruang.s2Terbaik;
        int bitSfTerbaik = BIT_SF;
        int batasBitSf = Math.max(16, anggaranBit - 24);
        // scalefac_scale=1 tidak dipakai: langkah s2-nya 2 (6 dB)
        // terlalu kasar dan terukur menurunkan kualitas.
        for (int skala = 0; skala < 1; skala++) {
            for (int pre = 0; pre < 2; pre++) {
                for (int kompres = 0; kompres < 16; kompres++) {
                    int slen1 = SLEN[kompres][0], slen2 = SLEN[kompres][1];
                    int bitSf = 11 * slen1 + 10 * slen2;
                    if (bitSf > batasBitSf) continue;
                    double skor = bitSf;
                    int[] sf = ruang.sfCoba;
                    int[] s2p = ruang.s2Coba;
                    for (int band = 0; band < 21; band++) {
                        boolean penting = !ruang.bandNol[band]
                                || (band == 20 && !ruang.bandNol[21]);
                        if (!penting) { sf[band] = 0; s2p[band] = 0; continue; }
                        int slen = band < 11 ? slen1 : slen2;
                        int sfMaks = (1 << slen) - 1;
                        // s2 terpakai dibatasi 8: rentang lebih lebar
                        // mengejar ambang band pelan dan mengorbankan
                        // band keras. s2 keinginan boleh sampai 15
                        // sebagai bobot prioritas penyesuaian.
                        int s2Target = Math.min(ruang.s2[band], 8);
                        int target = s2Target
                                - (pre == 1 ? PRETAB[band] : 0);
                        sf[band] = clamp(target, 0, sfMaks);
                        s2p[band] = sf[band]
                                + (pre == 1 ? PRETAB[band] : 0);
                        int n = batas[band + 1] - batas[band];
                        // Galat s2 sebesar 1 ~ 3/8 bit per garis.
                        skor += Math.abs(s2p[band] - s2Target) * n * 0.5;
                    }
                    if (skor < skorTerbaik) {
                        skorTerbaik = skor;
                        kompresTerbaik = kompres;
                        skalaTerbaik = skala;
                        preTerbaik = pre;
                        System.arraycopy(sf, 0, sfTerbaik, 0, 21);
                        System.arraycopy(s2p, 0, s2Terbaik, 0, 21);
                        bitSfTerbaik = bitSf;
                    }
                }
            }
        }
        hasil.kompresSf = kompresTerbaik;
        hasil.skalaSf = skalaTerbaik;
        hasil.preflag = preTerbaik;
        hasil.bitSf = bitSfTerbaik;
        System.arraycopy(sfTerbaik, 0, hasil.sf, 0, 21);
        System.arraycopy(s2Terbaik, 0, ruang.s2Pakai, 0, 21);
    }

    /** Cari global gain terkecil yang muat dengan langkah secant
     *  dari kemiringan bit (~0,19 bit per garis bukan nol per +1
     *  gain); hasil akhir ditulis ke hasil.is. */
    static int cariGain(float[] X, int[] bandGaris, int[] batas,
                        Ruang ruang, HasilGranul hasil,
                        int anggaranHuffman, int ggAwal, int ggMin) {
        int gg = clamp(ggAwal, ggMin, 255);
        int ggMuat = -1;
        for (int coba = 0; coba < 8; coba++) {
            int bukanNol = cobaGain(X, bandGaris, ruang, gg, ruang.isCoba);
            int bit = rencanaHuffman(ruang.isCoba, batas, hasil, ruang);
            double kemiringan = Math.max(16, 0.19 * bukanNol);
            if (bit <= anggaranHuffman) {
                ggMuat = gg;
                int langkah = (int) ((anggaranHuffman - bit) / kemiringan);
                if (langkah == 0 || gg <= ggMin) break;
                gg = Math.max(ggMin, gg - langkah);
                if (gg == ggMuat) break;
            } else {
                int langkah = Math.max(1,
                        (int) Math.ceil((bit - anggaranHuffman) / kemiringan));
                if (gg >= 255) { ggMuat = 255; break; }
                gg = Math.min(255, gg + langkah);
            }
        }
        if (ggMuat < 0) ggMuat = 255;
        // Tulis hasil akhir pada gain terpilih (sekali lagi, murah,
        // supaya is/rencana pasti pasangan yang sama).
        cobaGain(X, bandGaris, ruang, ggMuat, hasil.is);
        rencanaHuffman(hasil.is, batas, hasil, ruang);
        // Pengaman terakhir: naikkan gain sampai muat.
        while (hasil.bitHuffman > anggaranHuffman && ggMuat < 255) {
            ggMuat++;
            cobaGain(X, bandGaris, ruang, ggMuat, hasil.is);
            rencanaHuffman(hasil.is, batas, hasil, ruang);
        }
        return ggMuat;
    }

    /** Kuantisasi pada gain tertentu ke isOut; kembalikan jumlah
     *  garis bukan nol. Tanpa Math.pow per garis: |X|^(3/4) sudah
     *  dihitung sekali, faktor band dari tabel 2^(e/16). */
    static int cobaGain(float[] X, int[] bandGaris, Ruang ruang,
                        int gg, int[] isOut) {
        float[] faktor = ruang.faktor;
        for (int band = 0; band < 21; band++)
            faktor[band] = pow2per16(-3 * (gg - 210) + 6 * ruang.s2Pakai[band]);
        faktor[21] = faktor[20];
        int bukanNol = 0;
        for (int i = 0; i < 576; i++) {
            float a = ruang.a34[i];
            if (a == 0) { isOut[i] = 0; continue; }
            float q = a * faktor[bandGaris[i]];
            int v;
            if (q >= 8207) v = 8206;
            else {
                v = (int) q;
                // Pilih is yang hasil dekodenya paling dekat.
                if (q > AMBANG_Q[v]) v++;
            }
            isOut[i] = X[i] < 0 ? -v : v;
            if (v != 0) bukanNol++;
        }
        return bukanNol;
    }

    /** Distorsi kuantisasi terukur per band (ranah garis MDCT). */
    static void hitungDistorsi(float[] X, int[] bandGaris, Ruang ruang,
                               HasilGranul hasil) {
        java.util.Arrays.fill(ruang.distBand, 0);
        double[] langkah = ruang.langkah;
        for (int band = 0; band < 21; band++)
            langkah[band] = pow2per16(
                    4 * (hasil.globalGain - 210 - 2 * ruang.s2Pakai[band]));
        langkah[21] = langkah[20];
        for (int i = 0; i < 576; i++) {
            int v = hasil.is[i];
            double xr = v == 0 ? 0
                    : (v < 0 ? -PANGKAT43[-v] : PANGKAT43[v])
                            * langkah[bandGaris[i]];
            double d = xr - X[i];
            ruang.distBand[bandGaris[i]] += d * d;
        }
    }

    /** Sesuaikan s2 dari distorsi/ambang; kembalikan true bila ada
     *  perubahan relatif yang berarti. */
    static boolean sesuaikanS2(float[] X, int[] bandGaris, int[] batas,
                               Ruang ruang) {
        int[] delta = ruang.delta;
        java.util.Arrays.fill(delta, 0);
        double jumlahBobot = 0, jumlahDelta = 0;
        boolean ubah = false;
        for (int band = 0; band < 21; band++) {
            if (ruang.bandNol[band] && band < 20) continue;
            if (band == 20 && ruang.bandNol[20] && ruang.bandNol[21])
                continue;
            double dist = ruang.distBand[band];
            double thr = ruang.thrBand[band];
            if (band == 20 && !ruang.bandNol[21]) {
                dist += ruang.distBand[21];
                thr += ruang.thrBand[21];
            }
            // Derau lebih besar dari bunyi dan dekat ambang: nolkan.
            if (dist > ruang.energiBand[band] * 1.2
                    && ruang.energiBand[band] < ruang.thrBand[band] * 3
                    && band < 20) {
                ruang.bandNol[band] = true;
                for (int i = batas[band]; i < batas[band + 1]; i++)
                    ruang.a34[i] = 0;
                ruang.s2[band] = 0;
                ubah = true;
                continue;
            }
            double rasio = dist / Math.max(thr, 1e-18);
            int d = clamp((int) Math.round(Math.log(rasio) / Math.log(2)),
                    -3, 4);
            delta[band] = d;
            int n = batas[band + 1] - batas[band];
            jumlahBobot += n;
            jumlahDelta += d * n;
        }
        if (jumlahBobot == 0) return ubah;
        double rata = jumlahDelta / jumlahBobot;
        for (int band = 0; band < 21; band++) {
            if (ruang.bandNol[band] && band < 20) continue;
            if (band == 20 && ruang.bandNol[20] && ruang.bandNol[21])
                continue;
            int d = (int) Math.round(delta[band] - rata);
            if (d == 0) continue;
            int baru = clamp(ruang.s2[band] + d, 0, 15);
            if (baru != ruang.s2[band]) {
                ruang.s2[band] = baru;
                ubah = true;
            }
        }
        // Band 21 derau melebihi bunyi: nolkan garisnya saja.
        if (!ruang.bandNol[21]
                && ruang.distBand[21] > ruang.energiBand[21] * 1.2
                && ruang.energiBand[21] < ruang.thrBand[21] * 3) {
            ruang.bandNol[21] = true;
            for (int i = batas[21]; i < 576; i++) ruang.a34[i] = 0;
            ubah = true;
        }
        return ubah;
    }

    /** Tulis scalefactor dan Huffman satu granule; kembalikan bit tertulis. */
    static long tulisGranul(PenulisBit bw, HasilGranul g, int[] batas) {
        long awal = bw.totalBit;
        int slen1 = SLEN[g.kompresSf][0], slen2 = SLEN[g.kompresSf][1];
        for (int band = 0; band < 21; band++)
            bw.tulis(g.sf[band], band < 11 ? slen1 : slen2);
        int batasRegion0 = batas[8] / 2;
        int batasRegion1 = batas[16] / 2;
        for (int p = 0; p < g.bigValues; p++) {
            int region = p < batasRegion0 ? 0 : p < batasRegion1 ? 1 : 2;
            int tabel = g.tabel[region];
            if (tabel == 0) continue; // pasangan nol tanpa bit
            int x = g.is[2 * p], y = g.is[2 * p + 1];
            int kode = tabelHuffman(tabel)[Math.min(Math.abs(x), 15) * 16
                    + Math.min(Math.abs(y), 15)];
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
