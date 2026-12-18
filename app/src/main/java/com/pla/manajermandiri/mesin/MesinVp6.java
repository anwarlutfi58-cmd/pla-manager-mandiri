package com.pla.manajermandiri.mesin;

/**
 * Dekoder VP6/VP61 tulisan sendiri: boolean decoder dengan
 * probabilitas adaptif (tipe MB, vektor, koefisien), Huffman
 * untuk aliran koefisien terpisah, kompensasi gerak filter
 * 4-tap/bilinear, deblock sumber, IDCT VP3. VP6 biasa terbalik
 * vertikal (didekode apa adanya lalu dibalik saat tampil),
 * VP6F/VP6A tidak. Alfa VP6A adalah aliran VP6 kedua sesudah
 * aliran warna; bidang Y-nya jadi kanal alfa gambar.
 */
final class MesinVp6 implements MesinVideoDekoder {
    // Acuan: 0 kini, 1 sebelumnya, 2 emas; bidang Y,U,V
    static final int KINI = 0, LALU = 1, EMAS = 2, TAKADA = -1;
    final boolean balik;
    final boolean alfa;
    int lebarTampil, tinggiTampil;
    int lebarKode, tinggiKode, mbLebar, mbTinggi;
    int subVersi, kepalaFilter, selangSeling, ilProb, ilBlok;
    int kuantizer = -1, dekuantDc, dekuantAc;
    int modeFilter, ambangVarians, panjangVektorMaks, pilihFilter;
    // Deblock mati sampai kepala bingkai inter menyalakannya;
    // aliran tanpa kepala filter tidak pernah memakainya.
    boolean deblock, bingkaiEmas, pakaiHuffman;
    final MesinVp6Model model = new MesinVp6Model();
    final MesinVp6Boolean c = new MesinVp6Boolean();
    MesinVp6Boolean cc = c;
    final MesinVp6Bit gb = new MesinVp6Bit();
    byte[][][] bidang = new byte[3][][];
    final int[][] koefBlok = new int[6][64];
    final int[] pemilih = new int[6];
    final int[] mvX = new int[6], mvY = new int[6];
    final int[] calonX = new int[2], calonY = new int[2];
    int calonPos;
    int tipeMb;
    int[] tipeSemua = new int[0], mvSemuaX = new int[0];
    int[] mvSemuaY = new int[0];
    // Prediksi DC: atas per kolom blok, kiri per baris blok
    int[] atasDc = new int[0], atasRef = new int[0];
    int[] atasDcNol = new int[0];
    final int[] kiriDc = new int[4], kiriRef = new int[4];
    final int[] kiriDcNol = new int[4];
    final int[] atasIdx = new int[6];
    final int[][] prevDc = new int[3][3];
    final int[] pindai = new int[64];
    MesinVp6Koef.Simpul[] pohonDccv = new MesinVp6Koef.Simpul[2];
    MesinVp6Koef.Simpul[] pohonRunv = new MesinVp6Koef.Simpul[2];
    MesinVp6Koef.Simpul[][][] pohonRact =
            new MesinVp6Koef.Simpul[2][3][4];
    int[][] jmlNol = new int[2][2];
    // VP6F: selisih ukuran kode dan tampil (byte penyesuaian FLV)
    int potongLebar, potongTinggi;
    private MesinVp6 dekoderAlfa;
    private byte[] alfaY;
    private int alfaLebarKode;

    MesinVp6(int w, int h, boolean balik, boolean alfa) {
        lebarTampil = w;
        tinggiTampil = h;
        this.balik = balik;
        this.alfa = alfa;
        // Pindai koefisien: transpos zigzag
        for (int i = 0; i < 64; i++) {
            int z = MesinH263Tabel.ZIGZAG[i];
            pindai[i] = ((z >> 3) | ((z & 7) << 3));
        }
    }

    public MesinGambarFormat.Gambar dekode(byte[] data, boolean kunci)
            throws Exception {
        if (data == null || data.length < 2)
            throw new Exception("bingkai VP6 terlalu pendek");
        int awal = 0, panjang = data.length;
        byte[] paketAlfa = null;
        if (alfa) {
            if (panjang < 3) throw new Exception("VP6A rusak");
            int offsetAlfa = ((data[0] & 0xFF) << 16)
                    | ((data[1] & 0xFF) << 8) | (data[2] & 0xFF);
            if (offsetAlfa > data.length - 3)
                throw new Exception("VP6A rusak");
            awal = 3;
            panjang = offsetAlfa;
            if (data.length - 3 > offsetAlfa)
                paketAlfa = java.util.Arrays.copyOfRange(data,
                        3 + offsetAlfa, data.length);
        }
        boolean kunciBingkai = (data[awal] & 0x80) == 0;
        bacaKepala(data, awal, panjang, kunciBingkai);
        dekodeBingkai(kunciBingkai);
        alfaY = null;
        if (paketAlfa != null) {
            if (dekoderAlfa == null)
                dekoderAlfa = new MesinVp6(0, 0, false, false);
            dekoderAlfa.dekode(paketAlfa, kunci);
            alfaY = dekoderAlfa.bidangY();
            alfaLebarKode = dekoderAlfa.lebarKode;
        }
        if (kunciBingkai || bingkaiEmas) salinKe(EMAS, KINI);
        // Kini menjadi lalu untuk bingkai berikutnya; simpan salinan
        byte[][] hasil = bidang[KINI];
        bidang[LALU] = hasil;
        bidang[KINI] = alokasi();
        return keGambar(hasil);
    }

    private byte[][] alokasi() {
        return new byte[][] {
                new byte[lebarKode * tinggiKode],
                new byte[(lebarKode / 2) * (tinggiKode / 2)],
                new byte[(lebarKode / 2) * (tinggiKode / 2)]};
    }

    private void salinKe(int tujuan, int asal) {
        if (bidang[asal] == null) return;
        if (bidang[tujuan] == null) bidang[tujuan] = alokasi();
        for (int p = 0; p < 3; p++)
            System.arraycopy(bidang[asal][p], 0, bidang[tujuan][p],
                    0, bidang[asal][p].length);
    }

    private void bacaKepala(byte[] buf, int awal, int panjang,
            boolean kunci) throws Exception {
        int terpisah = buf[awal] & 1;
        kuantizer = (buf[awal] >> 1) & 0x3F;
        dekuantDc = MesinVp6Data.DCDQ[kuantizer] << 2;
        dekuantAc = MesinVp6Data.ACDQ[kuantizer] << 2;
        int offsetKoef = 0;
        int geserVrt = 0;
        boolean bacaFilter = false;
        int pos = awal;
        int sisa = panjang;
        if (kunci) {
            subVersi = (buf[awal + 1] & 0xFF) >> 3;
            if (subVersi > 8)
                throw new Exception("subversi VP6 tidak dikenal");
            kepalaFilter = buf[awal + 1] & 0x06;
            selangSeling = buf[awal + 1] & 1;
            if (terpisah != 0 || kepalaFilter == 0) {
                offsetKoef = (((buf[awal + 2] & 0xFF) << 8)
                        | (buf[awal + 3] & 0xFF)) - 2;
                pos += 2;
                sisa -= 2;
            }
            int baris = buf[pos + 2] & 0xFF;
            int kolom = buf[pos + 3] & 0xFF;
            if (baris == 0 || kolom == 0)
                throw new Exception("ukuran VP6 tidak sah");
            aturUkuran(kolom * 16, baris * 16);
            c.mulai(buf, pos + 6, sisa - 6);
            c.bitN(2);
            bacaFilter = kepalaFilter != 0;
            if (subVersi < 8) geserVrt = 5;
            bingkaiEmas = false;
        } else {
            if (subVersi == 0 || lebarKode == 0)
                throw new Exception("bingkai VP6 inter tanpa kunci");
            if (terpisah != 0 || kepalaFilter == 0) {
                offsetKoef = (((buf[awal + 1] & 0xFF) << 8)
                        | (buf[awal + 2] & 0xFF)) - 2;
                pos += 2;
                sisa -= 2;
            }
            c.mulai(buf, pos + 1, sisa - 1);
            bingkaiEmas = c.bit() != 0;
            if (kepalaFilter != 0) {
                deblock = c.bit() != 0;
                if (deblock) c.bit();
                if (subVersi > 7) bacaFilter = c.bit() != 0;
            }
        }
        if (bacaFilter) {
            if (c.bit() != 0) {
                modeFilter = 2;
                ambangVarians = c.bitN(5) << geserVrt;
                panjangVektorMaks = 2 << c.bitN(3);
            } else if (c.bit() != 0) {
                modeFilter = 1;
            } else {
                modeFilter = 0;
            }
            pilihFilter = subVersi > 7 ? c.bitN(4) : 16;
        }
        pakaiHuffman = c.bit() != 0;
        if (offsetKoef != 0) {
            int posKoef = pos + offsetKoef;
            int sisaKoef = sisa - offsetKoef;
            if (sisaKoef < 0)
                throw new Exception("offset koefisien VP6 rusak");
            if (pakaiHuffman) {
                gb.mulai(buf, posKoef, sisaKoef);
            } else {
                cc = new MesinVp6Boolean();
                cc.mulai(buf, posKoef, sisaKoef);
            }
        } else {
            cc = c;
            if (pakaiHuffman)
                throw new Exception("VP6 Huffman tanpa aliran terpisah");
        }
    }

    private void aturUkuran(int w, int h) {
        if (w == lebarKode && h == tinggiKode && bidang[KINI] != null)
            return;
        lebarKode = w;
        tinggiKode = h;
        mbLebar = w / 16;
        mbTinggi = h / 16;
        bidang = new byte[3][][];
        bidang[KINI] = alokasi();
        tipeSemua = new int[mbLebar * mbTinggi];
        mvSemuaX = new int[mbLebar * mbTinggi];
        mvSemuaY = new int[mbLebar * mbTinggi];
        atasDc = new int[4 * mbLebar + 6];
        atasRef = new int[4 * mbLebar + 6];
        atasDcNol = new int[4 * mbLebar + 6];
    }

    private void dekodeBingkai(boolean kunci) {
        if (kunci) {
            model.awal(selangSeling != 0, subVersi);
            java.util.Arrays.fill(tipeSemua, 1);
        } else {
            model.bacaModelTipe(c);
            model.bacaModelVektor(c);
            tipeMb = 0;
        }
        model.bacaModelKoef(c, kunci, pakaiHuffman, subVersi);
        if (pakaiHuffman) MesinVp6Koef.siapkanHuffman(this);
        if (selangSeling != 0) ilProb = c.bitN(8);
        for (int p = 0; p < 3; p++)
            java.util.Arrays.fill(prevDc[p], 0);
        prevDc[1][KINI] = 128;
        prevDc[2][KINI] = 128;
        java.util.Arrays.fill(atasRef, TAKADA);
        java.util.Arrays.fill(atasDc, 0);
        java.util.Arrays.fill(atasDcNol, 0);
        atasRef[2 * mbLebar + 2] = KINI;
        atasRef[3 * mbLebar + 4] = KINI;
        for (int baris = 0; baris < mbTinggi; baris++) {
            java.util.Arrays.fill(kiriRef, TAKADA);
            java.util.Arrays.fill(kiriDc, 0);
            java.util.Arrays.fill(kiriDcNol, 0);
            atasIdx[0] = 1;
            atasIdx[1] = 2;
            atasIdx[2] = 1;
            atasIdx[3] = 2;
            atasIdx[4] = 2 * mbLebar + 3;
            atasIdx[5] = 3 * mbLebar + 5;
            for (int kolom = 0; kolom < mbLebar; kolom++) {
                dekodeMb(baris, kolom, kunci);
                for (int b = 0; b < 4; b++) atasIdx[b] += 2;
                atasIdx[4]++;
                atasIdx[5]++;
            }
        }
    }

    private void dekodeMb(int baris, int kolom, boolean kunci) {
        if (selangSeling != 0) {
            int prob = ilProb;
            if (kolom > 0) {
                if (ilBlok != 0) prob -= prob >> 1;
                else prob += (256 - prob) >> 1;
            }
            ilBlok = c.prob(prob);
        }
        int tipe;
        if (kunci) {
            tipe = 1;
            java.util.Arrays.fill(mvX, 0);
            java.util.Arrays.fill(mvY, 0);
        } else {
            tipe = MesinVp6Mb.bacaVektor(this, baris, kolom);
        }
        for (int b = 0; b < 6; b++)
            java.util.Arrays.fill(koefBlok[b], 0);
        if (pakaiHuffman) MesinVp6Koef.bacaHuffman(this);
        else MesinVp6Koef.bacaBoolean(this);
        render(baris, kolom, tipe);
    }

    private void render(int baris, int kolom, int tipe) {
        int acuan = MesinVp6Mb.acuanTipe(tipe);
        // Prediksi DC
        for (int b = 0; b < 6; b++) {
            int bidangDc = MesinVp6Data.B2P[b];
            int jumlah = 0, dc = 0;
            int kiri = MesinVp6Data.B6TO4[b];
            if (acuan == kiriRef[kiri]) {
                dc += kiriDc[kiri];
                jumlah++;
            }
            if (acuan == atasRef[atasIdx[b]]) {
                dc += atasDc[atasIdx[b]];
                jumlah++;
            }
            if (jumlah == 0) dc = prevDc[bidangDc][acuan];
            else if (jumlah == 2) dc /= 2;
            koefBlok[b][0] += dc;
            prevDc[bidangDc][acuan] = koefBlok[b][0];
            atasDc[atasIdx[b]] = koefBlok[b][0];
            atasRef[atasIdx[b]] = acuan;
            kiriDc[kiri] = koefBlok[b][0];
            kiriRef[kiri] = acuan;
            koefBlok[b][0] *= dekuantDc;
        }
        boolean selang = selangSeling != 0 && ilBlok != 0;
        for (int b = 0; b < 6; b++) {
            int p = MesinVp6Data.B2P[b];
            int langkah = p == 0 ? lebarKode : lebarKode / 2;
            int x = kolom * (p == 0 ? 16 : 8)
                    + (b == 1 || b == 3 ? 8 : 0);
            int y = baris * (p == 0 ? 16 : 8)
                    + (b == 2 || b == 3 ? 8 : 0);
            if (selang && p == 0) {
                renderSelang(baris, kolom, b, tipe, acuan);
            } else if (tipe == 1) {
                MesinVp6Gerak.idct(bidang[KINI][p], langkah, x, y,
                        koefBlok[b], pemilih[b], false);
            } else if (bidang[acuan] == null) {
                java.util.Arrays.fill(koefBlok[b], 0);
            } else if (tipe == 0 || tipe == 5) {
                for (int yy = 0; yy < 8; yy++)
                    System.arraycopy(bidang[acuan][p],
                            (y + yy) * langkah + x,
                            bidang[KINI][p], (y + yy) * langkah + x, 8);
                MesinVp6Gerak.idct(bidang[KINI][p], langkah, x, y,
                        koefBlok[b], pemilih[b], true);
            } else {
                int pembagi = b < 4 ? 4 : 8;
                int tinggiBidang = p == 0 ? tinggiKode
                        : tinggiKode / 2;
                MesinVp6Gerak.kompensasi(this, bidang[acuan][p],
                        langkah, langkah, tinggiBidang,
                        bidang[KINI][p], langkah, x, y,
                        mvX[b], mvY[b],
                        pembagi, b < 4);
                MesinVp6Gerak.idct(bidang[KINI][p], langkah, x, y,
                        koefBlok[b], pemilih[b], true);
            }
        }
    }

    /**
     * Blok luma selang-seling: blok 0/1 menulis baris genap
     * makroblok, blok 2/3 baris ganjil (langkah tegak dua).
     * Prediksi gerak mengambil bidang paritas yang ditunjuk
     * bagian utuh vektor tegak (dipotong ke nol, bukan lantai);
     * pecahan menginterpolasi antar baris bidang itu. Baris
     * bantalan luar bidang adalah baris pertama/terakhir
     * bingkai utuh. IDCT di blok rapat, disebar selang-seling.
     */
    private void renderSelang(int baris, int kolom, int b,
            int tipe, int acuan) {
        int x = kolom * 16 + (b == 1 || b == 3 ? 8 : 0);
        int yDasar = baris * 16 + (b >= 2 ? 1 : 0);
        byte[] blok = new byte[8 * 8];
        if (tipe == 1) {
            MesinVp6Gerak.idct(blok, 8, 0, 0,
                    koefBlok[b], pemilih[b], false);
        } else if (bidang[acuan] == null) {
            java.util.Arrays.fill(koefBlok[b], 0);
            return;
        } else if (tipe == 0 || tipe == 5) {
            for (int yy = 0; yy < 8; yy++)
                System.arraycopy(bidang[acuan][0],
                        (yDasar + yy * 2) * lebarKode + x,
                        blok, yy * 8, 8);
            MesinVp6Gerak.idct(blok, 8, 0, 0,
                    koefBlok[b], pemilih[b], true);
        } else {
            int basisY = mvY[b] / 4;
            int pecahanY = mvY[b] - basisY * 4;
            int yAsal = yDasar + basisY;
            int par = yAsal & 1;
            int tinggiParitas = tinggiKode / 2;
            // Bidang paritas + bantalan baris pertama/terakhir.
            byte[] paritas = new byte[lebarKode * (tinggiParitas + 2)];
            System.arraycopy(bidang[acuan][0], 0, paritas, 0, lebarKode);
            for (int y = 0; y < tinggiParitas; y++)
                System.arraycopy(bidang[acuan][0],
                        (y * 2 + par) * lebarKode, paritas,
                        (y + 1) * lebarKode, lebarKode);
            System.arraycopy(bidang[acuan][0],
                    (tinggiKode - 1) * lebarKode, paritas,
                    (tinggiParitas + 1) * lebarKode, lebarKode);
            // Vektor bidang: baris bidang asal relatif baris
            // bidang blok ini, pecahan tetap seperempat bidang.
            int mvBidangY = (Math.floorDiv(yAsal, 2) - baris * 8) * 4
                    + pecahanY;
            byte[] sementara =
                    new byte[lebarKode * (tinggiParitas + 2)];
            MesinVp6Gerak.kompensasi(this, paritas, lebarKode,
                    lebarKode, tinggiParitas + 2, sementara,
                    lebarKode, x, baris * 8 + 1, mvX[b], mvBidangY,
                    4, true);
            for (int yy = 0; yy < 8; yy++)
                System.arraycopy(sementara,
                        (baris * 8 + 1 + yy) * lebarKode + x,
                        blok, yy * 8, 8);
            MesinVp6Gerak.idct(blok, 8, 0, 0,
                    koefBlok[b], pemilih[b], true);
        }
        for (int yy = 0; yy < 8; yy++)
            System.arraycopy(blok, yy * 8, bidang[KINI][0],
                    (yDasar + yy * 2) * lebarKode + x, 8);
    }

    private MesinGambarFormat.Gambar keGambar(byte[][] hasil) {
        int w = lebarTampil > 0 ? Math.min(lebarTampil, lebarKode)
                : Math.max(1, lebarKode - potongLebar);
        int h = tinggiTampil > 0 ? Math.min(tinggiTampil, tinggiKode)
                : Math.max(1, tinggiKode - potongTinggi);
        MesinGambarFormat.Gambar g = new MesinGambarFormat.Gambar(w, h);
        for (int y = 0; y < h; y++) {
            int ys = balik ? tinggiKode - 1 - y : y;
            int yc = balik ? tinggiKode / 2 - 1 - y / 2 : y / 2;
            for (int x = 0; x < w; x++) {
                int yy = hasil[0][ys * lebarKode + x] & 0xFF;
                int u = hasil[1][yc * (lebarKode / 2) + x / 2] & 0xFF;
                int v = hasil[2][yc * (lebarKode / 2) + x / 2] & 0xFF;
                int argb = MesinVideoInti.yuvKeArgb(yy, u, v, false);
                if (alfaY != null && y * alfaLebarKode + x
                        < alfaY.length)
                    argb = (argb & 0x00FFFFFF)
                            | ((alfaY[y * alfaLebarKode + x] & 0xFF)
                            << 24);
                g.argb[y * w + x] = argb;
            }
        }
        return g;
    }

    /** Bidang Y mentah urutan tampil (untuk uji PSNR). */
    byte[] bidangY() {
        byte[] y = new byte[lebarKode * tinggiKode];
        byte[][] hasil = bidang[LALU];
        for (int baris = 0; baris < tinggiKode; baris++) {
            int asal = balik ? tinggiKode - 1 - baris : baris;
            System.arraycopy(hasil[0], asal * lebarKode, y,
                    baris * lebarKode, lebarKode);
        }
        return y;
    }
}
