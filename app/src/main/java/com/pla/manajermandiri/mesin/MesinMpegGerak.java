package com.pla.manajermandiri.mesin;

/**
 * Kompensasi gerak MPEG-1/2: prediksi bingkai, field,
 * 16x8, dan dual-prime untuk kroma 4:2:0/4:2:2/4:4:4.
 * Vektor gerak dalam satuan setengah piksel bidangnya;
 * untuk gerak field satuan vertikalnya setengah garis field.
 */
final class MesinMpegGerak {
    private MesinMpegGerak() {}

    /** Keterangan gerak satu makroblok (untuk makroblok lewati B). */
    static final class Gerak {
        int tipe; // 0 bingkai, 1 field, 2 bingkai, 3 dual/16x8
        boolean maju, mundur;
        final int[][][] mv = new int[2][2][2]; // arah, bagian, xy
        final int[][] pilihField = new int[2][2];
        final int[] dmv = new int[2];
    }

    /**
     * Salin daerah prediksi. Baris tujuan berjarak langkahTujuan
     * (1 bingkai, 2 field di bidang bingkai); baris sumber
     * berjarak langkahSumber mulai paritasSumber, barisAwalSumber
     * adalah indeks baris sumber (dalam satuan langkahSumber)
     * yang sejajar baris tujuan pertama sebelum gerak.
     */
    static void salin(byte[] sumber, int langkahS, int lebarS,
            int tinggiS, byte[] tujuan, int langkahT, int xTujuan,
            int yTujuan, int lebar, int tinggi, int langkahTujuan,
            int mvX2, int mvY2, int paritasSumber, int langkahSumber,
            int barisAwalSumber) {
        int barisSumber = Math.max(1,
                (tinggiS - paritasSumber + langkahSumber - 1)
                        / langkahSumber);
        for (int y = 0; y < tinggi; y++) {
            int posY2 = 2 * (barisAwalSumber + y) + mvY2;
            int baris = Math.floorDiv(posY2, 2);
            int pecahY = Math.floorMod(posY2, 2);
            int b0 = jepit(baris, barisSumber);
            int b1 = jepit(baris + 1, barisSumber);
            int garis0 = paritasSumber + b0 * langkahSumber;
            int garis1 = paritasSumber + b1 * langkahSumber;
            for (int x = 0; x < lebar; x++) {
                int posX2 = 2 * (xTujuan + x) + mvX2;
                int kolom = Math.floorDiv(posX2, 2);
                int pecahX = Math.floorMod(posX2, 2);
                int k0 = jepit(kolom, lebarS);
                int k1 = jepit(kolom + 1, lebarS);
                int v = contoh(sumber, langkahS, garis0, k0);
                if (pecahX != 0 && pecahY != 0)
                    v = (v + contoh(sumber, langkahS, garis0, k1)
                            + contoh(sumber, langkahS, garis1, k0)
                            + contoh(sumber, langkahS, garis1, k1)
                            + 2) >> 2;
                else if (pecahX != 0)
                    v = (v + contoh(sumber, langkahS, garis0, k1)
                            + 1) >> 1;
                else if (pecahY != 0)
                    v = (v + contoh(sumber, langkahS, garis1, k0)
                            + 1) >> 1;
                int indeks = (yTujuan + y * langkahTujuan) * langkahT
                        + xTujuan + x;
                if (indeks >= 0 && indeks < tujuan.length)
                    tujuan[indeks] = (byte) v;
            }
        }
    }

    private static int contoh(byte[] b, int langkah, int y, int x) {
        int i = y * langkah + x;
        return i >= 0 && i < b.length ? b[i] & 0xFF : 128;
    }

    private static int jepit(int v, int maks) {
        return Math.max(0, Math.min(maks - 1, v));
    }

    /** Rata-rata daerah makroblok kini dengan bidang lain. */
    static void rata(MesinMpeg m, byte[][] lain, int mbX, int mbY) {
        int paritas = m.strukturGambar == 3 ? 0
                : m.strukturGambar - 1;
        int langkah = m.strukturGambar == 3 ? 1 : 2;
        int tinggiY = m.strukturGambar == 3 ? 16 : 32;
        rataBidang(m.kini[0], lain[0], m.langkahY, mbX * 16,
                mbY * tinggiY + paritas, 16, 16, langkah);
        int lebarC = m.kroma == 3 ? 16 : 8;
        int tinggiC = m.kroma == 1 ? 8 : 16;
        int yC = m.strukturGambar == 3 ? mbY * tinggiC
                : mbY * tinggiC * 2 + paritas;
        for (int c = 1; c < 3; c++)
            rataBidang(m.kini[c], lain[c], m.langkahC, mbX * lebarC,
                    yC, lebarC, tinggiC, langkah);
    }

    private static void rataBidang(byte[] a, byte[] b, int langkah,
            int x0, int y0, int w, int h, int langkahBaris) {
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int i = (y0 + y * langkahBaris) * langkah + x0 + x;
                if (i >= 0 && i < a.length && i < b.length)
                    a[i] = (byte) (((a[i] & 0xFF) + (b[i] & 0xFF) + 1)
                            >> 1);
            }
    }

    /**
     * Prediksi satu makroblok dari satu acuan menurut gerak.
     * arah 0 maju, 1 mundur. Dual-prime hanya arah maju P.
     */
    static void prediksi(MesinMpeg m, byte[][] acuan, int mbX,
            int mbY, Gerak g, int arah) throws Exception {
        if (acuan == null)
            throw new Exception("gambar MPEG antar tanpa acuan");
        boolean field = m.strukturGambar != 3;
        int paritas = field ? m.strukturGambar - 1 : 0;
        if (!field && (g.tipe == 0 || g.tipe == 2)) {
            prediksiBingkai(m, acuan, mbX, mbY, g.mv[arah][0]);
        } else if (!field && g.tipe == 1) {
            m.pakaiField++;
            for (int bagian = 0; bagian < 2; bagian++)
                prediksiFieldDiBingkai(m, acuan, mbX, mbY, bagian,
                        g.pilihField[arah][bagian], g.mv[arah][bagian]);
        } else if (!field && g.tipe == 3 && arah == 0
                && m.tipeGambar == 2) {
            m.pakaiDualPrime++;
            prediksiDualBingkai(m, acuan, mbX, mbY, g);
        } else if (!field && g.tipe == 3) {
            m.pakai16x8++;
            for (int bagian = 0; bagian < 2; bagian++)
                prediksi16x8Bingkai(m, acuan, mbX, mbY, bagian,
                        g.pilihField[arah][bagian], g.mv[arah][bagian]);
        } else if (field && g.tipe == 1) {
            m.pakaiField++;
            prediksiField(m, acuan, mbX, mbY, paritas,
                    g.pilihField[arah][0], g.mv[arah][0], 0, 16);
        } else if (field && g.tipe == 2) {
            m.pakai16x8++;
            for (int bagian = 0; bagian < 2; bagian++)
                prediksiField(m, acuan, mbX, mbY, paritas,
                        g.pilihField[arah][bagian], g.mv[arah][bagian],
                        bagian * 8, 8);
        } else if (field && g.tipe == 3) {
            m.pakaiDualPrime++;
            prediksiDualField(m, acuan, mbX, mbY, paritas, g);
        } else {
            // Gambar field tanpa tipe gerak (lewati): field sama.
            prediksiField(m, acuan, mbX, mbY, paritas, paritas,
                    g.mv[arah][0], 0, 16);
        }
    }

    private static int mvKromaX(MesinMpeg m, int mvX) {
        return m.kroma == 3 ? mvX : mvX / 2;
    }

    private static void prediksiBingkai(MesinMpeg m, byte[][] acuan,
            int mbX, int mbY, int[] mv) {
        salin(acuan[0], m.langkahY, m.langkahY, m.tinggiBidangY(),
                m.kini[0], m.langkahY, mbX * 16, mbY * 16, 16, 16, 1,
                mv[0], mv[1], 0, 1, mbY * 16);
        int lebarC = m.kroma == 3 ? 16 : 8;
        int tinggiC = m.kroma == 1 ? 8 : 16;
        int mvCy = m.kroma == 1
                ? mv[1] / 2 : mv[1];
        for (int c = 1; c < 3; c++)
            salin(acuan[c], m.langkahC, m.langkahC, m.tinggiBidangC(),
                    m.kini[c], m.langkahC, mbX * lebarC, mbY * tinggiC,
                    lebarC, tinggiC, 1, mvKromaX(m, mv[0]), mvCy, 0, 1,
                    mbY * tinggiC);
    }

    /** Satu field (paritas) makroblok bingkai dari field acuan. */
    private static void prediksiFieldDiBingkai(MesinMpeg m,
            byte[][] acuan, int mbX, int mbY, int paritasTujuan,
            int paritasSumber, int[] mv) {
        salin(acuan[0], m.langkahY, m.langkahY, m.tinggiBidangY(),
                m.kini[0], m.langkahY, mbX * 16,
                mbY * 16 + paritasTujuan, 16, 8, 2, mv[0], mv[1],
                paritasSumber, 2, mbY * 8);
        prediksiKromaField(m, acuan, mbX, mbY, paritasTujuan,
                paritasSumber, mv, false);
    }

    private static void prediksiKromaField(MesinMpeg m,
            byte[][] acuan, int mbX, int mbY, int paritasTujuan,
            int paritasSumber, int[] mv, boolean gambarField) {
        int lebarC = m.kroma == 3 ? 16 : 8;
        int tinggiC = m.kroma == 1 ? 4 : 8;
        int yTujuan = gambarField ? mbY * tinggiC * 4 + paritasTujuan
                : mbY * (m.kroma == 1 ? 8 : 16) + paritasTujuan;
        int barisAwal = gambarField ? mbY * tinggiC * 2
                : mbY * tinggiC;
        int mvCy = m.kroma == 1
                ? mv[1] / 2 : mv[1];
        if (m.kroma == 3) mvCy = mv[1];
        for (int c = 1; c < 3; c++)
            salin(acuan[c], m.langkahC, m.langkahC, m.tinggiBidangC(),
                    m.kini[c], m.langkahC, mbX * lebarC, yTujuan,
                    lebarC, tinggiC, 2, mvKromaX(m, mv[0]), mvCy,
                    paritasSumber, 2, barisAwal);
    }

    /** 16x8 di gambar bingkai B: separuh bingkai dari satu field. */
    private static void prediksi16x8Bingkai(MesinMpeg m,
            byte[][] acuan, int mbX, int mbY, int bagian,
            int paritasSumber, int[] mv) {
        salin(acuan[0], m.langkahY, m.langkahY, m.tinggiBidangY(),
                m.kini[0], m.langkahY, mbX * 16, mbY * 16 + bagian * 8,
                16, 8, 1, mv[0], mv[1], paritasSumber, 2,
                mbY * 8 + bagian * 4);
        int lebarC = m.kroma == 3 ? 16 : 8;
        int tinggiC = m.kroma == 1 ? 4 : 8;
        int mvCy = m.kroma == 1
                ? mv[1] / 2 : mv[1];
        for (int c = 1; c < 3; c++)
            salin(acuan[c], m.langkahC, m.langkahC, m.tinggiBidangC(),
                    m.kini[c], m.langkahC, mbX * lebarC,
                    mbY * (m.kroma == 1 ? 8 : 16) + bagian * tinggiC,
                    lebarC, tinggiC, 1, mvKromaX(m, mv[0]), mvCy,
                    paritasSumber, 2, mbY * tinggiC + bagian * (tinggiC / 2));
    }

    /** Makroblok gambar field (atau separuhnya) dari field acuan. */
    private static void prediksiField(MesinMpeg m, byte[][] acuan,
            int mbX, int mbY, int paritas, int paritasSumber,
            int[] mv, int geserField, int tinggiField) {
        salin(acuan[0], m.langkahY, m.langkahY, m.tinggiBidangY(),
                m.kini[0], m.langkahY, mbX * 16,
                (mbY * 16 + geserField) * 2 + paritas, 16, tinggiField,
                2, mv[0], mv[1], paritasSumber, 2,
                mbY * 16 + geserField);
        int lebarC = m.kroma == 3 ? 16 : 8;
        int tinggiC = (m.kroma == 1 ? 8 : 16) * tinggiField / 16;
        int geserC = (m.kroma == 1 ? 8 : 16) * geserField / 16;
        int mvCy = m.kroma == 1
                ? mv[1] / 2 : mv[1];
        for (int c = 1; c < 3; c++)
            salin(acuan[c], m.langkahC, m.langkahC, m.tinggiBidangC(),
                    m.kini[c], m.langkahC, mbX * lebarC,
                    (mbY * (m.kroma == 1 ? 8 : 16) + geserC) * 2
                            + paritas,
                    lebarC, tinggiC, 2, mvKromaX(m, mv[0]), mvCy,
                    paritasSumber, 2,
                    mbY * (m.kroma == 1 ? 8 : 16) + geserC);
    }

    private static void prediksiDualBingkai(MesinMpeg m,
            byte[][] acuan, int mbX, int mbY, Gerak g) {
        int[] mv = g.mv[0][0];
        int[] mvField = {mv[0], (int) Math.round(mv[1] / 2.0)};
        for (int paritas = 0; paritas < 2; paritas++) {
            prediksiFieldDiBingkai(m, acuan, mbX, mbY, paritas,
                    paritas, mvField);
            // Dual-prime bingkai: field pertama hanya dari
            // field sejenis; field kedua dirata-rata dengan
            // prediksi field lawan (vektor turunan +dmv).
            if (paritas == (m.fieldPertamaAtas ? 0 : 1))
                continue;
            int[] mvLawan = {mv[0] + g.dmv[0] + 1,
                    (int) Math.round((mv[1] + g.dmv[1]) / 2.0)
                            + (paritas == 1 ? 1 : -1)};
            byte[][] simpan = m.kini;
            byte[][] sementara = m.bidangBaru();
            m.kini = sementara;
            prediksiFieldDiBingkai(m, acuan, mbX, mbY, paritas,
                    1 - paritas, mvLawan);
            m.kini = simpan;
            rataSatuField(m, sementara, mbX, mbY, paritas);
        }
    }

    private static void prediksiDualField(MesinMpeg m,
            byte[][] acuan, int mbX, int mbY, int paritas, Gerak g) {
        int[] mv = g.mv[0][0];
        prediksiField(m, acuan, mbX, mbY, paritas, paritas, mv, 0, 16);
        // Field pertama belum punya field lawan seframe:
        // dual-prime hanya dari field sejenis acuan.
        if (m.parsial == null) return;
        byte[][] simpan = m.kini;
        byte[][] sementara = m.bidangBaru();
        m.kini = sementara;
        int[] mvLawan = {(int) Math.round(mv[0] / 2.0) + g.dmv[0],
                (int) Math.round((mv[1] + g.dmv[1]) / 2.0)
                        + (paritas == 0 ? 1 : -1)};
        prediksiField(m, acuan, mbX, mbY, paritas, 1 - paritas,
                mvLawan, 0, 16);
        m.kini = simpan;
        rata(m, sementara, mbX, mbY);
    }

    private static void rataSatuField(MesinMpeg m, byte[][] lain,
            int mbX, int mbY, int paritas) {
        rataBidang(m.kini[0], lain[0], m.langkahY, mbX * 16,
                mbY * 16 + paritas, 16, 8, 2);
        int lebarC = m.kroma == 3 ? 16 : 8;
        int tinggiC = m.kroma == 1 ? 4 : 8;
        for (int c = 1; c < 3; c++)
            rataBidang(m.kini[c], lain[c], m.langkahC, mbX * lebarC,
                    mbY * (m.kroma == 1 ? 8 : 16) + paritas, lebarC,
                    tinggiC, 2);
    }

    static void bacaGerakArah(MesinMpeg m, MesinBit bit, Gerak g,
            int arah, int[][][] predMv) throws Exception {
        boolean field = m.strukturGambar != 3;
        boolean duaVektor = (!field && (g.tipe == 1 || g.tipe == 3
                && m.tipeGambar == 3))
                || (field && g.tipe == 2);
        boolean dual = g.tipe == 3 && m.tipeGambar == 2;
        int jumlah = duaVektor ? 2 : 1;
        // Prediktor disimpan dalam satuan bingkai; vektor field
        // di gambar bingkai memakai separuh komponen vertikalnya.
        boolean skalaField = !field && duaVektor;
        for (int bagian = 0; bagian < jumlah; bagian++) {
            if (duaVektor || (field && g.tipe == 1))
                g.pilihField[arah][bagian] = bit.baca(1);
            int[] pred = predMv[arah][bagian];
            if (skalaField) pred = new int[]{pred[0], pred[1] >> 1};
            int[] mv = bacaGerak(m, bit, pred, arah,
                    dual ? g.dmv : null);
            g.mv[arah][bagian] = kompensasi(m, mv, arah);
            int[] simpan = skalaField
                    ? new int[]{mv[0], mv[1] << 1} : mv;
            predMv[arah][bagian] = simpan;
            if (jumlah == 1) predMv[arah][1] = simpan;
        }
    }

    static int[] bacaGerak(MesinMpeg m, MesinBit bit, int[] pred,
            int arah, int[] dmv)
            throws Exception {
        int[] mv = new int[2];
        for (int i = 0; i < 2; i++) {
            int kode = m.nilaiVlc(bit, MesinMpegTabel.GERAK,
                    "kode gerak MPEG rusak");
            int f = Math.max(1, m.kodeF[arah][i]);
            int selisih = 0;
            if (kode != 0) {
                int sisa = f > 1 ? bit.baca(f - 1) : 0;
                selisih = ((Math.abs(kode) - 1) << (f - 1)) + sisa + 1;
                if (kode < 0) selisih = -selisih;
            }
            int v = pred[i] + selisih;
            int batas = 8 << f; // rentang vektor -16*2^(f-1)..+16*2^(f-1)-1
            if (v >= batas) v -= 2 * batas;
            else if (v < -batas) v += 2 * batas;
            mv[i] = v;
            // dmvector dual-prime disisipkan sesudah tiap
            // komponen vektor gerak, bukan di akhir.
            if (dmv != null && bit.baca(1) == 1)
                dmv[i] = bit.baca(1) == 1 ? -1 : 1;
        }
        return mv;
    }

    static int[] kompensasi(MesinMpeg m, int[] mv, int arah) {
        return m.pikselPenuh[arah]
                ? new int[]{mv[0] * 2, mv[1] * 2} : mv;
    }

    static void lewatiMb(MesinMpeg m, int mbX, int mbY,
            Gerak gerakSebelum) throws Exception {
        if (m.tipeGambar == 2) {
            Gerak g = new Gerak();
            g.tipe = m.strukturGambar == 3 ? 2 : 1;
            g.pilihField[0][0] = m.strukturGambar == 3 ? 0
                    : m.strukturGambar - 1;
            prediksi(m, m.acuanMaju(), mbX, mbY, g, 0);
        } else if (m.tipeGambar == 3) {
            prediksiMb(m,mbX, mbY, gerakSebelum);
        }
    }

    static void prediksiMb(MesinMpeg m, int mbX, int mbY, Gerak g) throws Exception {
        if (m.tipeGambar == 2) {
            prediksi(m, m.acuanMaju(), mbX, mbY, g, 0);
            return;
        }
        if (g.maju && g.mundur) {
            prediksi(m, m.acuanLama != null ? m.acuanLama
                    : m.acuanBaru, mbX, mbY, g, 0);
            byte[][] sementara = m.bidangBaru();
            byte[][] simpan = m.kini;
            m.kini = sementara;
            prediksi(m, m.acuanBaru, mbX, mbY, g, 1);
            m.kini = simpan;
            rata(m, sementara, mbX, mbY);
        } else if (g.maju) {
            prediksi(m, m.acuanLama != null ? m.acuanLama
                    : m.acuanBaru, mbX, mbY, g, 0);
        } else if (g.mundur) {
            prediksi(m, m.acuanBaru, mbX, mbY, g, 1);
        }
    }
}
