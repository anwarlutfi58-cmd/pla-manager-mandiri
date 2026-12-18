package com.pla.manajermandiri.mesin;

/** Prediksi gerak setengah-piksel MPEG-4 Part 2. */
final class MesinMpeg4Gerak {
    private MesinMpeg4Gerak() {}

    /** MV kroma (setengah piksel kroma) dari MV luma setengah
     *  piksel menurut tabel turunan MPEG-4 (fase kroma 4:2:0). */
    static int mvKroma(MesinMpeg4 m, int mv) {
        // Quarter-pel: MV luma seperempat piksel, turun ke
        // setengah piksel (potong ke nol) sebelum tabel kroma.
        if (m.quarterPel) mv /= 2;
        return (mv >> 1) | (mv & 1);
    }

    /** MV kroma inter4v: rata-rata empat MV luma dibulatkan,
     *  lalu tabel turunan kroma yang sama. */
    static int mvKroma4(MesinMpeg4 m, int jumlah) {
        int rata = (int) Math.rint(jumlah / 4.0);
        return mvKroma(m, rata);
    }

    static void prediksiMb(MesinMpeg4 m, int mbX, int mbY, int mvX, int mvY) {
        prediksi(m, m.refY, m.langkahY, m.curY, m.langkahY, mbX * 16, mbY * 16,
                16, 16, mvX, mvY, true);
        prediksiKroma(m, mbX, mbY, mvKroma(m, mvX), mvKroma(m, mvY));
    }

    /** Prediksi field 16x8 (interlace): paruh atas/bawah
     *  makroblok dari field acuan terpilih; MV y dalam
     *  setengah garis field. */
    static void prediksiField(MesinMpeg4 m, int mbX, int mbY,
            int[] mvAtas, int pilihAtas, int[] mvBawah,
            int pilihBawah, byte[] refY, byte[] refU, byte[] refV,
            byte[] curY, byte[] curU, byte[] curV) {
        int[][] mv = {mvAtas, mvBawah};
        int[] pilih = {pilihAtas, pilihBawah};
        for (int paruh = 0; paruh < 2; paruh++) {
            if (mv[paruh] == null) continue;
            fieldBidang(m, refY, m.langkahY, curY, m.langkahY,
                    mbX * 16, mbY * 16, 16, 8, paruh, pilih[paruh],
                    mv[paruh][0], mv[paruh][1]);
            int cx = mvKroma(m, mv[paruh][0]);
            int cy = mvKroma(m, mv[paruh][1]);
            fieldBidang(m, refU, m.langkahC, curU, m.langkahC,
                    mbX * 8, mbY * 8, 8, 4, paruh, pilih[paruh],
                    cx, cy);
            fieldBidang(m, refV, m.langkahC, curV, m.langkahC,
                    mbX * 8, mbY * 8, 8, 4, paruh, pilih[paruh],
                    cx, cy);
        }
    }

    private static void fieldBidang(MesinMpeg4 m, byte[] ref,
            int langkahRef, byte[] tujuan, int langkahTujuan,
            int x0, int y0, int w, int barisField, int paruh,
            int pilih, int mvX, int mvY) {
        int tinggiRef = ref.length / langkahRef;
        int asalX = x0 + (mvX >> 1), fx = mvX & 1, r = m.pembulatan;
        int geserField = Math.floorDiv(mvY, 2), fy = mvY & 1;
        for (int i = 0; i < barisField; i++) {
            int yTujuan = y0 + paruh + 2 * i;
            int garis = y0 / 2 + i + geserField;
            int sy = jepit(2 * garis + pilih, tinggiRef);
            int sy1 = jepit(2 * garis + pilih + 2, tinggiRef);
            for (int x = 0; x < w; x++) {
                int sx = jepit(asalX + x, langkahRef);
                int sx1 = jepit(asalX + x + 1, langkahRef);
                int a = ref[sy * langkahRef + sx] & 0xFF, v = a;
                if (fx != 0 && fy != 0) {
                    int bb = ref[sy * langkahRef + sx1] & 0xFF;
                    int c = ref[sy1 * langkahRef + sx] & 0xFF;
                    int d = ref[sy1 * langkahRef + sx1] & 0xFF;
                    v = (a + bb + c + d + 2 - r) >> 2;
                } else if (fx != 0) {
                    v = (a + (ref[sy * langkahRef + sx1] & 0xFF)
                            + 1 - r) >> 1;
                } else if (fy != 0) {
                    v = (a + (ref[sy1 * langkahRef + sx] & 0xFF)
                            + 1 - r) >> 1;
                }
                tujuan[yTujuan * langkahTujuan + x0 + x] = (byte) v;
            }
        }
    }

    /** Koreksi OBMC sesudah bingkai P/S terdekode: prediksi
     *  luma tiap blok 8x8 adalah gabungan berbobot prediksi
     *  MV sendiri dan MV blok tetangga atas/kiri/kanan/bawah
     *  (tetangga intra/luar diganti MV sendiri). Residual
     *  sudah ditambahkan, jadi yang ditambahkan di sini
     *  selisih prediksi OBMC terhadap prediksi biasa. */
    static void koreksiObmc(MesinMpeg4 m) {
        byte[][] temp = new byte[5][];
        for (int i = 0; i < 5; i++) temp[i] = new byte[m.curY.length];
        for (int mbY = 0; mbY < m.mbH; mbY++)
            for (int mbX = 0; mbX < m.mbW; mbX++) {
                int idx = mbY * m.mbW + mbX;
                if (!m.obmcMb[idx]) continue;
                for (int blk = 0; blk < 4; blk++) {
                    int bx = mbX * 2 + blk % 2;
                    int by = mbY * 2 + blk / 2;
                    int[] sendiri = m.mvBlok[idx * 4 + blk];
                    int[][] mv = {sendiri,
                            mvTetangga(m, bx, by - 1, sendiri),
                            mvTetangga(m, bx - 1, by, sendiri),
                            mvTetangga(m, bx + 1, by, sendiri),
                            mvTetangga(m, bx, by + 1, sendiri)};
                    int x0 = bx * 8, y0 = by * 8;
                    for (int i = 0; i < 5; i++)
                        prediksi(m, m.refY, m.langkahY, temp[i],
                                m.langkahY, x0, y0, 8, 8,
                                mv[i][0], mv[i][1], true);
                    for (int y = 0; y < 8; y++)
                        for (int x = 0; x < 8; x++) {
                            int[] w = bobotObmc(x, y);
                            int jumlah = 4;
                            for (int i = 0; i < 5; i++)
                                jumlah += w[i] * (temp[i][
                                        (y0 + y) * m.langkahY
                                        + x0 + x] & 0xFF);
                            int obmc = jumlah >> 3;
                            int biasa = temp[0][(y0 + y)
                                    * m.langkahY + x0 + x] & 0xFF;
                            int pos = (y0 + y) * m.langkahY + x0 + x;
                            int v = (m.curY[pos] & 0xFF)
                                    + obmc - biasa;
                            m.curY[pos] = (byte) Math.max(0,
                                    Math.min(255, v));
                        }
                }
            }
    }

    private static int[] mvTetangga(MesinMpeg4 m, int bx, int by,
            int[] sendiri) {
        if (bx < 0 || by < 0 || bx >= m.mbW * 2
                || by >= m.mbH * 2) return sendiri;
        int mb = (by / 2) * m.mbW + bx / 2;
        int blk = (by % 2) * 2 + bx % 2;
        if (m.intraMb[mb] || !m.mvValidBlok[mb * 4 + blk])
            return sendiri;
        return m.mvBlok[mb * 4 + blk];
    }

    // Bobot OBMC {sendiri, atas, kiri, kanan, bawah},
    // jumlah selalu 8.
    private static int[] bobotObmc(int x, int y) {
        int atas = y == 0 ? 2 : y == 1 ? (x >= 2 && x <= 5 ? 2 : 1)
                : y <= 3 ? 1 : 0;
        int bawah = y == 7 ? 2 : y == 6 ? (x >= 2 && x <= 5 ? 2 : 1)
                : y >= 4 ? 1 : 0;
        int kiri = x == 0 ? 2 : x == 1 ? (y >= 2 && y <= 5 ? 2 : 1)
                : x <= 3 ? 1 : 0;
        int kanan = x == 7 ? 2 : x == 6 ? (y >= 2 && y <= 5 ? 2 : 1)
                : x >= 4 ? 1 : 0;
        // Sudut: bobot tepi jauh tidak ikut.
        if (y <= 1) bawah = 0;
        if (y >= 6) atas = 0;
        if (x <= 1) kanan = 0;
        if (x >= 6) kiri = 0;
        int sendiri = 8 - atas - bawah - kiri - kanan;
        return new int[]{sendiri, atas, kiri, kanan, bawah};
    }

    static void prediksiKroma(MesinMpeg4 m, int mbX, int mbY, int mvX, int mvY) {
        prediksi(m, m.refU, m.langkahC, m.curU, m.langkahC, mbX * 8, mbY * 8,
                8, 8, mvX, mvY, false);
        prediksi(m, m.refV, m.langkahC, m.curV, m.langkahC, mbX * 8, mbY * 8,
                8, 8, mvX, mvY, false);
    }

    /** Prediksi gerak dengan rounding_control VOP. MV luma
     *  setengah piksel, atau seperempat piksel bila VOL
     *  quarter-pel; MV kroma selalu setengah piksel. */
    static void prediksi(MesinMpeg4 m, byte[] ref, int langkahRef, byte[] tujuan,
            int langkahTujuan, int x0, int y0, int w, int h,
            int mvX, int mvY, boolean luma) {
        if (luma && m.quarterPel) {
            prediksiQuarter(m, ref, langkahRef, tujuan,
                    langkahTujuan, x0, y0, w, h, mvX, mvY);
            return;
        }
        int tinggiRef = ref.length / langkahRef;
        int asalX = x0 + (mvX >> 1), asalY = y0 + (mvY >> 1);
        int fx = mvX & 1, fy = mvY & 1, r = m.pembulatan;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                // Replikasi tepi per sampel: posisi -0,5 adalah
                // rata-rata sampel tepi dengan dirinya sendiri.
                int sx = jepit(asalX + x, langkahRef);
                int sx1 = jepit(asalX + x + 1, langkahRef);
                int sy = jepit(asalY + y, tinggiRef);
                int sy1 = jepit(asalY + y + 1, tinggiRef);
                int a = ref[sy * langkahRef + sx] & 0xFF;
                int v = a;
                if (fx != 0 && fy != 0) {
                    int bb = ref[sy * langkahRef + sx1] & 0xFF;
                    int c = ref[sy1 * langkahRef + sx] & 0xFF;
                    int d = ref[sy1 * langkahRef + sx1] & 0xFF;
                    v = (a + bb + c + d + 2 - r) >> 2;
                } else if (fx != 0) {
                    int bb = ref[sy * langkahRef + sx1] & 0xFF;
                    v = (a + bb + 1 - r) >> 1;
                } else if (fy != 0) {
                    int c = ref[sy1 * langkahRef + sx] & 0xFF;
                    v = (a + c + 1 - r) >> 1;
                }
                tujuan[(y0 + y) * langkahTujuan + x0 + x] = (byte) v;
            }
    }


    private static int piksel(byte[] ref, int langkah, int tinggi,
            int x, int y) {
        return ref[jepit(y, tinggi) * langkah
                + jepit(x, langkah)] & 0xFF;
    }

    // Interpolasi quarter-pel mencerminkan sampel di luar
    // batas blok acuan (bukan memakai piksel tetangga blok).
    private static int cermin(int p, int awal, int ukuran) {
        int rel = p - awal;
        if (rel < 0) rel = -rel - 1;
        else if (rel > ukuran) rel = 2 * ukuran - rel + 1;
        return awal + rel;
    }

    private static int pikselCermin(byte[] ref, int langkah,
            int tinggi, int x, int y, int[] batas) {
        return piksel(ref, langkah, tinggi,
                cermin(x, batas[0], batas[2]),
                cermin(y, batas[1], batas[3]));
    }

    // Sampel setengah-piksel horizontal antara (x,y)-(x+1,y):
    // saringan 8-tap -1,3,-6,20,20,-6,3,-1 per 32.
    private static int setengahH(byte[] ref, int langkah,
            int tinggi, int x, int y, int r, int[] batas) {
        int[] tap = {-1, 3, -6, 20, 20, -6, 3, -1};
        int jumlah = 16 - r;
        for (int i = 0; i < 8; i++)
            jumlah += tap[i] * pikselCermin(ref, langkah, tinggi,
                    x - 3 + i, y, batas);
        return Math.max(0, Math.min(255, jumlah >> 5));
    }

    private static int setengahV(byte[] ref, int langkah,
            int tinggi, int x, int y, int r, int[] batas) {
        int[] tap = {-1, 3, -6, 20, 20, -6, 3, -1};
        int jumlah = 16 - r;
        for (int i = 0; i < 8; i++)
            jumlah += tap[i] * pikselCermin(ref, langkah, tinggi,
                    x, y - 3 + i, batas);
        return Math.max(0, Math.min(255, jumlah >> 5));
    }

    // Sampel kisi setengah-piksel dx,dy dalam {0,2,4} dari (x,y).
    private static int kisiSetengah(byte[] ref, int langkah,
            int tinggi, int x, int y, int dx, int dy, int r,
            int[] batas) {
        if (dx == 0 && dy == 0)
            return piksel(ref, langkah, tinggi, x, y);
        if (dx == 4 && dy == 0)
            return piksel(ref, langkah, tinggi, x + 1, y);
        if (dx == 0 && dy == 4)
            return piksel(ref, langkah, tinggi, x, y + 1);
        if (dx == 4 && dy == 4)
            return piksel(ref, langkah, tinggi, x + 1, y + 1);
        if (dy == 0) return setengahH(ref, langkah, tinggi, x, y, r, batas);
        if (dy == 4)
            return setengahH(ref, langkah, tinggi, x, y + 1, r, batas);
        if (dx == 0) return setengahV(ref, langkah, tinggi, x, y, r, batas);
        if (dx == 4)
            return setengahV(ref, langkah, tinggi, x + 1, y, r, batas);
        // Diagonal: saringan vertikal atas sampel horizontal.
        int[] tap = {-1, 3, -6, 20, 20, -6, 3, -1};
        int jumlah = 16 - r;
        for (int i = 0; i < 8; i++)
            jumlah += tap[i] * setengahH(ref, langkah, tinggi,
                    x, y - 3 + i, r, batas);
        return Math.max(0, Math.min(255, jumlah >> 5));
    }

    private static void prediksiQuarter(MesinMpeg4 m, byte[] ref,
            int langkahRef, byte[] tujuan, int langkahTujuan,
            int x0, int y0, int w, int h, int mvX, int mvY) {
        int tinggiRef = ref.length / langkahRef;
        int asalX = x0 + (mvX >> 2), asalY = y0 + (mvY >> 2);
        int fx = mvX & 3, fy = mvY & 3, r = m.pembulatan;
        int[] batas = {asalX, asalY, w, h};
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int sx = asalX + x, sy = asalY + y, v;
                if ((fx & 1) == 0 && (fy & 1) == 0) {
                    v = kisiSetengah(ref, langkahRef, tinggiRef,
                            sx, sy, fx, fy, r, batas);
                } else if ((fy & 1) == 0) {
                    v = (kisiSetengah(ref, langkahRef, tinggiRef,
                            sx, sy, fx - 1, fy, r, batas)
                            + kisiSetengah(ref, langkahRef,
                            tinggiRef, sx, sy, fx + 1, fy, r, batas)
                            + 1 - r) >> 1;
                } else if ((fx & 1) == 0) {
                    v = (kisiSetengah(ref, langkahRef, tinggiRef,
                            sx, sy, fx, fy - 1, r, batas)
                            + kisiSetengah(ref, langkahRef,
                            tinggiRef, sx, sy, fx, fy + 1, r, batas)
                            + 1 - r) >> 1;
                } else {
                    v = (kisiSetengah(ref, langkahRef, tinggiRef,
                            sx, sy, fx - 1, fy - 1, r, batas)
                            + kisiSetengah(ref, langkahRef,
                            tinggiRef, sx, sy, fx + 1, fy - 1, r, batas)
                            + kisiSetengah(ref, langkahRef,
                            tinggiRef, sx, sy, fx - 1, fy + 1, r, batas)
                            + kisiSetengah(ref, langkahRef,
                            tinggiRef, sx, sy, fx + 1, fy + 1, r, batas)
                            + 2 - r) >> 2;
                }
                tujuan[(y0 + y) * langkahTujuan + x0 + x] =
                        (byte) v;
            }
    }

    private static int jepit(int v, int maks) {
        return Math.max(0, Math.min(maks - 1, v));
    }

    static int[] prediktor(MesinMpeg4 m, int mbX, int mbY, int blk,
            boolean tunggal) {
        return prediktorDari(m, mbX, mbY, blk, tunggal,
                m.mvBlok, m.mvValidBlok);
    }

    static int[] prediktorDari(MesinMpeg4 m, int mbX, int mbY,
            int blk, boolean tunggal, int[][] mvArray,
            boolean[] validArray) {
        int bx = mbX * 2 + blk % 2, by = mbY * 2 + blk / 2;
        // Kandidat kiri/atas/atas-kanan; intra/luar = nol.
        int[] a = vektorBlok(m, bx - 1, by, mvArray, validArray);
        int[] b = vektorBlok(m, bx, by - 1, mvArray, validArray);
        int[] c = vektorBlok(m, bx + (tunggal ? 2 : 1), by - 1,
                mvArray, validArray);
        int resyncX = m.paketMulaiMb % m.mbW;
        int resyncY = m.paketMulaiMb / m.mbW;
        // Baris pertama paket video: prediktor khusus,
        // kandidat atas diabaikan untuk blok atas.
        if (mbY == resyncY && blk < 3) {
            if (blk == 0)
                return mbX == resyncX ? new int[2] : a.clone();
            if (blk == 1) return a.clone();
            if (mbX == resyncX) a = new int[2];
        }
        return new int[]{median(a[0], b[0], c[0]),
                median(a[1], b[1], c[1])};
    }

    private static int[] vektorBlok(MesinMpeg4 m, int bx, int by,
            int[][] mvArray, boolean[] validArray) {
        if (bx < 0 || by < 0 || bx >= m.mbW * 2 || by >= m.mbH * 2)
            return new int[2];
        int mb = (by / 2) * m.mbW + bx / 2;
        int blk = (by % 2) * 2 + bx % 2;
        if (!validArray[mb * 4 + blk]) return new int[2];
        return mvArray[mb * 4 + blk];
    }

    private static int median(int a, int b, int c) {
        return Math.max(Math.min(a, b), Math.min(Math.max(a, b), c));
    }

    static int[] bacaMv(MesinMpeg4 m, MesinBit b, int[] pred)
            throws Exception {
        return bacaMvF(m, b, pred, m.fcodeMaju);
    }

    static int[] bacaMvF(MesinMpeg4 m, MesinBit b, int[] pred,
            int fcode) throws Exception {
        int[] mv = new int[2];
        // Rentang MV melingkar: fcode 1 = -32..31 dalam
        // satuan MV terkode (setengah maupun seperempat
        // piksel sama, terbukti fixture qpel).
        int rendah = -(32 << (fcode - 1));
        int rentang = 64 << (fcode - 1);
        for (int i = 0; i < 2; i++) {
            int s = b.vlc(MesinMpeg4Tabel.MVD);
            if (s < 0) throw new Exception("MVD MPEG-4 tidak dikenal");
            int data = MesinMpeg4Tabel.MVD[s][2];
            int selisih = 0;
            if (data != 0) {
                int sisa = fcode > 1 ? b.baca(fcode - 1) : 0;
                int besar = ((Math.abs(data) - 1)
                        << (fcode - 1)) + sisa + 1;
                selisih = data < 0 ? -besar : besar;
            }
            int v = pred[i] + selisih;
            if (v < rendah) v += rentang;
            if (v >= rendah + rentang) v -= rentang;
            mv[i] = v;
        }
        return mv;
    }
}
