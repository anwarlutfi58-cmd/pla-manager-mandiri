package com.pla.manajermandiri.mesin;

/**
 * Dekoder Apple ProRes tulisan sendiri menurut SMPTE RDD 36:
 * intra saja, 4:2:2/4:4:4, progresif/interlace, alpha opsional.
 * Koefisien DCT per komponen irisan: DC selisih lalu AC
 * run/level berselang antarblok, kode Rice/exp-Golomb adaptif.
 */
final class MesinProres implements MesinVideoDekoder {
    private static final int[] BUKU_DC = {0x04, 0x28, 0x28, 0x4D,
            0x4D, 0x70, 0x70};
    private static final int[] BUKU_RUN = {0x06, 0x06, 0x05, 0x05,
            0x04, 0x29, 0x29, 0x29, 0x29, 0x28, 0x28, 0x28, 0x28,
            0x28, 0x28, 0x4C};
    private static final int[] BUKU_LEVEL = {0x04, 0x0A, 0x05, 0x06,
            0x04, 0x28, 0x28, 0x28, 0x28, 0x4C};
    private static final int[] PINDAI_PROG = {
            0, 1, 8, 9, 2, 3, 10, 11, 16, 17, 24, 25, 18, 19, 26, 27,
            4, 5, 12, 20, 13, 6, 7, 14, 21, 28, 29, 22, 15, 23, 30, 31,
            32, 33, 40, 48, 41, 34, 35, 42, 49, 56, 57, 50, 43, 36, 37, 44,
            51, 58, 59, 52, 45, 38, 39, 46, 53, 60, 61, 54, 47, 55, 62, 63};
    private static final int[] PINDAI_INTER = {
            0, 8, 1, 9, 16, 24, 17, 25, 2, 10, 3, 11, 18, 26, 19, 27,
            32, 40, 33, 34, 41, 48, 56, 49, 42, 35, 43, 50, 57, 58, 51, 59,
            4, 12, 5, 6, 13, 20, 28, 21, 14, 7, 15, 22, 29, 36, 44, 37,
            30, 23, 31, 38, 45, 52, 60, 53, 46, 39, 47, 54, 61, 62, 55, 63};

    private byte[] data;
    private int lebar, tinggi, kroma444, jenisBingkai, matriksWarna;
    private int jenisAlpha;
    private int[] qLuma, qKroma;
    private int[][] bidang;
    private int[] bidangAlpha;
    private int langkahY, langkahC;

    public MesinGambarFormat.Gambar dekode(byte[] d, boolean kunci)
            throws Exception {
        data = d;
        int awal = 0;
        if (d.length > 8 && cocok(d, 4, "icpf")) awal = 8;
        else if (d.length > 4 && cocok(d, 0, "icpf")) awal = 4;
        if (d.length < awal + 20)
            throw new Exception("bingkai ProRes terlalu pendek");
        int ukuranKepala = u16(awal);
        if (ukuranKepala < 20 || awal + ukuranKepala > d.length)
            throw new Exception("kepala bingkai ProRes rusak");
        lebar = u16(awal + 8);
        tinggi = u16(awal + 10);
        int bendera = d[awal + 12] & 0xFF;
        kroma444 = (bendera >> 6) == 3 ? 1 : 0;
        if ((bendera >> 6) != 2 && kroma444 == 0)
            throw new Exception("format kroma ProRes tidak dikenal");
        jenisBingkai = (bendera >> 2) & 3;
        matriksWarna = d[awal + 16] & 0xFF;
        jenisAlpha = d[awal + 17] & 0x0F;
        int benderaQ = d[awal + 19] & 0xFF;
        qLuma = matriksBawaan();
        qKroma = matriksBawaan();
        int p = awal + 20;
        if ((benderaQ & 2) != 0) { qLuma = bacaMatriks(p); p += 64; }
        if ((benderaQ & 1) != 0) { qKroma = bacaMatriks(p); p += 64; }
        if (lebar <= 0 || tinggi <= 0 || lebar > 16384 || tinggi > 16384)
            throw new Exception("ukuran ProRes tidak masuk akal");

        int mbW = (lebar + 15) / 16;
        boolean interlace = jenisBingkai != 0;
        int mbHGambar = interlace ? (tinggi + 31) / 32
                : (tinggi + 15) / 16;
        int mbHBingkai = interlace ? mbHGambar * 2 : mbHGambar;
        langkahY = mbW * 16;
        langkahC = kroma444 != 0 ? langkahY : mbW * 8;
        bidang = new int[3][];
        bidang[0] = new int[langkahY * mbHBingkai * 16];
        bidang[1] = new int[langkahC * mbHBingkai * 16];
        bidang[2] = new int[langkahC * mbHBingkai * 16];
        bidangAlpha = jenisAlpha == 0 ? null
                : new int[langkahY * mbHBingkai * 16];

        int pos = awal + ukuranKepala;
        int jumlahGambar = interlace ? 2 : 1;
        for (int gambar = 0; gambar < jumlahGambar; gambar++) {
            int paritas = !interlace ? -1
                    : (jenisBingkai == 1 ? gambar : 1 - gambar);
            pos = dekodeGambar(pos, mbW, mbHGambar, paritas);
        }
        return keGambar();
    }

    private int dekodeGambar(int pos, int mbW, int mbH, int paritas)
            throws Exception {
        if (pos + 8 > data.length)
            throw new Exception("gambar ProRes terpotong");
        int ukuranKepala = (data[pos] & 0xFF) / 8;
        int ukuranData = (int) u32(pos + 1);
        int jumlahIrisan = u16(pos + 5);
        int lebarIrisanMb = 1 << ((data[pos + 7] & 0xFF) >> 4);
        if (ukuranKepala < 8 || pos + ukuranData > data.length
                || jumlahIrisan <= 0)
            throw new Exception("kepala gambar ProRes rusak");
        int tabel = pos + ukuranKepala;
        int[] ukuranIrisan = new int[jumlahIrisan];
        for (int i = 0; i < jumlahIrisan; i++)
            ukuranIrisan[i] = u16(tabel + i * 2);
        int p = tabel + jumlahIrisan * 2;
        int indeks = 0;
        for (int mbY = 0; mbY < mbH; mbY++) {
            for (int mbX = 0; mbX < mbW; mbX += lebarIrisanMb) {
                int mbIrisan = Math.min(lebarIrisanMb, mbW - mbX);
                if (indeks >= jumlahIrisan)
                    throw new Exception("irisan ProRes kurang");
                dekodeIrisan(p, ukuranIrisan[indeks++], mbX, mbY,
                        mbIrisan, paritas);
                p += ukuranIrisan[indeks - 1];
            }
        }
        return pos + ukuranData;
    }

    private void dekodeIrisan(int pos, int ukuran, int mbX, int mbY,
            int mbIrisan, int paritas) throws Exception {
        if (ukuran < 6 || pos + ukuran > data.length)
            throw new Exception("irisan ProRes terpotong");
        int ukuranKepala = (data[pos] & 0xFF) / 8;
        int skala = data[pos + 1] & 0xFF;
        if (skala == 0) throw new Exception("skala ProRes nol");
        if (skala > 128) skala = 128 + (skala - 128) * 4;
        int ukuranY = u16(pos + 2);
        int ukuranU = u16(pos + 4);
        int ukuranV, ukuranAlpha = 0;
        int p = pos + ukuranKepala;
        if (jenisAlpha != 0) {
            if (ukuranKepala < 8)
                throw new Exception("kepala irisan alpha ProRes rusak");
            ukuranV = u16(pos + 6);
            ukuranAlpha = ukuran - ukuranKepala - ukuranY - ukuranU
                    - ukuranV;
        } else {
            ukuranV = ukuran - ukuranKepala - ukuranY - ukuranU;
        }
        if (ukuranY < 0 || ukuranU < 0 || ukuranV < 0 || ukuranAlpha < 0)
            throw new Exception("ukuran komponen ProRes rusak");
        dekodeKomponen(p, ukuranY, 0, mbX, mbY, mbIrisan, paritas, skala);
        dekodeKomponen(p + ukuranY, ukuranU, 1, mbX, mbY, mbIrisan,
                paritas, skala);
        dekodeKomponen(p + ukuranY + ukuranU, ukuranV, 2, mbX, mbY,
                mbIrisan, paritas, skala);
        if (jenisAlpha != 0)
            dekodeAlpha(p + ukuranY + ukuranU + ukuranV, ukuranAlpha,
                    mbX, mbY, mbIrisan, paritas);
    }

    private void dekodeKomponen(int pos, int ukuran, int komponen,
            int mbX, int mbY, int mbIrisan, int paritas, int skala)
            throws Exception {
        int blokPerMb = komponen == 0 || kroma444 != 0 ? 4 : 2;
        int jumlahBlok = mbIrisan * blokPerMb;
        int[][] koef = new int[jumlahBlok][64];
        Bit bit = new Bit(data, pos, pos + ukuran);
        // DC: pertama mutlak, berikutnya selisih bertanda berganti.
        int kode = bit.kode(0xB8);
        int dc = (kode >> 1) ^ -(kode & 1);
        koef[0][0] = dc;
        int kodeSebelum = 5, tanda = 0;
        for (int i = 1; i < jumlahBlok; i++) {
            kode = bit.kode(BUKU_DC[Math.min(kodeSebelum, 6)]);
            kodeSebelum = kode;
            tanda ^= -(kode & 1);
            int delta = (((kode + 1) >> 1) ^ tanda) - tanda;
            dc += delta;
            // Selisih nol tidak mempunyai tanda untuk berikutnya.
            if (delta == 0) tanda = 0;
            koef[i][0] = dc;
        }
        // AC: satu aliran run/level untuk semua blok berselang.
        int[] pindai = paritas < 0 ? PINDAI_PROG : PINDAI_INTER;
        int posisi = jumlahBlok - 1;
        int run = 4, level = 2;
        int maks = 64 * jumlahBlok;
        while (posisi < maks && bit.masihAda()) {
            run = bit.kode(BUKU_RUN[Math.min(run, 15)]);
            level = bit.kode(BUKU_LEVEL[Math.min(level, 9)]) + 1;
            int negatif = bit.baca(1);
            posisi += run + 1;
            if (posisi >= maks) break;
            int blok = posisi % jumlahBlok;
            int indeks = pindai[posisi / jumlahBlok];
            koef[blok][indeks] = negatif != 0 ? -level : level;
        }
        int[] q = komponen == 0 ? qLuma : qKroma;
        for (int b = 0; b < jumlahBlok; b++) {
            double[] blok = new double[64];
            blok[0] = 4096 + ((koef[b][0] * q[0] * skala) >> 2);
            for (int i = 1; i < 64; i++)
                blok[i] = (koef[b][i] * q[i] * skala) >> 2;
            MesinJpegRakit.idct(blok);
            tulisBlok(blok, komponen, mbX, mbY, b, blokPerMb, paritas);
        }
    }

    private void tulisBlok(double[] blok, int komponen, int mbX,
            int mbY, int b, int blokPerMb, int paritas) {
        int mb = b / blokPerMb;
        int sub = b % blokPerMb;
        int langkah = komponen == 0 ? langkahY : langkahC;
        int x0, y0;
        if (blokPerMb == 4) {
            // Blok kroma 4:4:4 urut kolom: kiri atas, kiri
            // bawah, kanan atas, kanan bawah.
            if (komponen > 0 && kroma444 != 0)
                sub = new int[] {0, 2, 1, 3}[sub];
            x0 = (mbX + mb) * 16 + (sub % 2) * 8;
            y0 = mbY * 16 + (sub / 2) * 8;
        } else {
            x0 = (mbX + mb) * 8;
            y0 = mbY * 16 + sub * 8;
        }
        for (int y = 0; y < 8; y++) {
            int yy = paritas < 0 ? y0 + y : (y0 + y) * 2 + paritas;
            if (yy * langkah >= bidang[komponen].length) continue;
            for (int x = 0; x < 8; x++) {
                int v = (int) Math.round(blok[y * 8 + x]);
                bidang[komponen][yy * langkah + x0 + x] = v;
            }
        }
    }

    private void dekodeAlpha(int pos, int ukuran, int mbX, int mbY,
            int mbIrisan, int paritas) throws Exception {
        int bitAlpha = jenisAlpha == 2 ? 16 : 8;
        int jumlah = mbIrisan * 256;
        Bit bit = new Bit(data, pos, pos + ukuran);
        int nilai = (1 << bitAlpha) - 1;
        int n = 0;
        while (n < jumlah) {
            if (bit.baca(1) != 0) {
                nilai = (nilai + bit.baca(bitAlpha))
                        & ((1 << bitAlpha) - 1);
            } else {
                int v = bit.baca(bitAlpha == 16 ? 7 : 4);
                int tanda = v & 1;
                v = (v + 2) >> 1;
                nilai = (nilai + (tanda != 0 ? -v : v))
                        & ((1 << bitAlpha) - 1);
            }
            tulisAlpha(n++, mbX, mbY, mbIrisan, paritas, nilai, bitAlpha);
            if (n < jumlah && bit.baca(1) == 0) {
                int run = bit.baca(4);
                if (run == 0) run = bit.baca(11);
                for (int i = 0; i < run && n < jumlah; i++)
                    tulisAlpha(n++, mbX, mbY, mbIrisan, paritas, nilai,
                            bitAlpha);
            }
        }
    }

    private void tulisAlpha(int n, int mbX, int mbY, int mbIrisan,
            int paritas, int nilai, int bitAlpha) {
        int lebarIrisan = mbIrisan * 16;
        int x = mbX * 16 + n % lebarIrisan;
        int y = mbY * 16 + n / lebarIrisan;
        int yy = paritas < 0 ? y : y * 2 + paritas;
        if (yy < bidangAlpha.length / langkahY)
            bidangAlpha[yy * langkahY + x] = nilai >> (bitAlpha - 8);
    }

    private MesinGambarFormat.Gambar keGambar() {
        MesinGambarFormat.Gambar g =
                new MesinGambarFormat.Gambar(lebar, tinggi);
        int matriks = matriksWarna;
        for (int y = 0; y < tinggi; y++)
            for (int x = 0; x < lebar; x++) {
                int yy = ke8(bidang[0][y * langkahY + x]);
                int cx = kroma444 != 0 ? x : x / 2;
                int u = ke8(bidang[1][y * langkahC + cx]);
                int v = ke8(bidang[2][y * langkahC + cx]);
                int argb = yuvKeArgb(yy, u, v, matriks);
                if (bidangAlpha != null) {
                    int a = Math.max(0, Math.min(255,
                            bidangAlpha[y * langkahY + x]));
                    argb = (a << 24) | (argb & 0xFFFFFF);
                }
                g.argb[y * lebar + x] = argb;
            }
        return g;
    }

    private static int ke8(int v10) {
        return Math.max(0, Math.min(255, (v10 + 2) >> 2));
    }

    private static int yuvKeArgb(int y, int u, int v, int matriks) {
        double yy = 1.164 * (y - 16);
        double uu = u - 128, vv = v - 128;
        double r, g, b;
        if (matriks == 1) { // BT.709
            r = yy + 1.793 * vv;
            g = yy - 0.213 * uu - 0.533 * vv;
            b = yy + 2.115 * uu;
        } else if (matriks == 9) { // BT.2020 non-konstan
            r = yy + 1.679 * vv;
            g = yy - 0.187 * uu - 0.650 * vv;
            b = yy + 2.142 * uu;
        } else { // BT.601 / tidak dikenal
            r = yy + 1.596 * vv;
            g = yy - 0.391 * uu - 0.813 * vv;
            b = yy + 2.018 * uu;
        }
        return 0xFF000000 | (jepit(r) << 16) | (jepit(g) << 8) | jepit(b);
    }

    private static int jepit(double v) {
        return Math.max(0, Math.min(255, (int) Math.round(v)));
    }

    private static int[] matriksBawaan() {
        int[] q = new int[64];
        java.util.Arrays.fill(q, 4);
        return q;
    }

    private int[] bacaMatriks(int pos) throws Exception {
        if (pos + 64 > data.length)
            throw new Exception("matriks kuantisasi ProRes terpotong");
        int[] q = new int[64];
        for (int i = 0; i < 64; i++) q[i] = data[pos + i] & 0xFF;
        return q;
    }

    private boolean cocok(byte[] d, int pos, String s) {
        for (int i = 0; i < s.length(); i++)
            if (d[pos + i] != (byte) s.charAt(i)) return false;
        return true;
    }

    private int u16(int pos) {
        return ((data[pos] & 0xFF) << 8) | (data[pos + 1] & 0xFF);
    }

    private long u32(int pos) {
        return ((long) u16(pos) << 16) | u16(pos + 2);
    }

    /** Pembaca bit MSB + kode Rice/exp-Golomb ProRes. */
    private static final class Bit {
        private final byte[] d;
        private final int akhir;
        private int posBit;

        Bit(byte[] d, int awal, int akhir) {
            this.d = d;
            this.akhir = Math.min(akhir, d.length);
            posBit = awal * 8;
        }

        boolean masihAda() {
            return posBit < akhir * 8;
        }

        int baca(int n) {
            int v = 0;
            for (int i = 0; i < n; i++) {
                v <<= 1;
                int bytePos = posBit / 8;
                if (bytePos < akhir)
                    v |= (d[bytePos] >> (7 - posBit % 8)) & 1;
                posBit++;
            }
            return v;
        }

        int kode(int buku) {
            int mp = buku & 3;
            int g = (buku >> 2) & 7;
            int r = buku >> 5;
            int n = 0;
            while (masihAda() && baca(1) == 0) {
                n++;
                if (n > 31) break;
            }
            if (n <= mp) return (n << r) | (r == 0 ? 0 : baca(r));
            // Cabang exp-Golomb: panjang total kode g+2n-mp bit,
            // awalan nol+1 sudah terbaca, sisanya bit ekor.
            int sisa = g + n - mp - 1;
            int v = (1 << sisa) | baca(sisa);
            return v - (1 << g) + ((mp + 1) << r);
        }
    }
}
