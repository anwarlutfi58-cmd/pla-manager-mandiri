package com.pla.manajermandiri.mesin;
/**
 * Dekoder MPEG-1/2 tulisan sendiri: gambar I/P/B, kroma
 * 4:2:0/4:2:2/4:4:4, gambar bingkai dan field/interlace
 * (prediksi field, 16x8, dual-prime, DCT field), VLC
 * Annex B, dekuantisasi, IDCT, kompensasi gerak
 * setengah-piksel. Dua field berurutan dianyam jadi satu
 * bingkai untuk ditampilkan.
 */
final class MesinMpeg implements MesinVideoDekoder {
    int lebar, tinggi, mbW, mbHBingkai, langkahY, langkahC;
    boolean mpeg2;
    int[] kuantIntra = MesinMpegTabel.KUANT_INTRA.clone();
    int[] kuantNon = new int[64];
    private boolean kuantNonDiisi;
    int kroma = 1, presisiDc, strukturGambar = 3, tipeGambar;
    boolean bingkaiPredDct = true, sembunyiMv, pindaiAlt;
    boolean fieldPertamaAtas = true;
    private boolean progresifUrutan = true;
    int tipeSkalaQ, formatVlcIntra;
    // Penghitung bukti mode gerak benar-benar terpakai.
    int pakaiField, pakai16x8, pakaiDualPrime;
    final int[][] kodeF = {{1, 1}, {1, 1}};
    final boolean[] pikselPenuh = new boolean[2];
    byte[][] acuanLama, acuanBaru, kini;
    byte[][] parsial; // field pertama pasangan berikutnya
    private int parsialParitas = -1;
    private int mbH; // baris makroblok gambar ini

    MesinMpeg(int w, int h) {
        lebar = w; tinggi = h;
        java.util.Arrays.fill(kuantNon, 16);
        siapkanBidang();
    }

    int tinggiBidangY() { return mbHBingkai * 16; }
    int tinggiBidangC() { return mbHBingkai * (kroma == 1 ? 8 : 16); }

    private void siapkanBidang() {
        if (lebar <= 0 || tinggi <= 0) return;
        int mbWBaru = (lebar + 15) / 16;
        // Urutan interlace: tinggi makroblok dibulatkan ke
        // kelipatan 32 garis (dua field utuh).
        int mbHBaru = progresifUrutan ? (tinggi + 15) / 16
                : 2 * ((tinggi + 31) / 32);
        int langkahCBaru = mbWBaru * (kroma == 3 ? 16 : 8);
        if (mbWBaru != mbW || mbHBaru != mbHBingkai
                || langkahCBaru != langkahC) {
            acuanLama = acuanBaru = parsial = null;
            parsialParitas = -1;
        }
        mbW = mbWBaru; mbHBingkai = mbHBaru;
        langkahY = mbW * 16; langkahC = langkahCBaru;
    }

    byte[][] bidangBaru() {
        byte[][] b = {new byte[langkahY * tinggiBidangY()],
                new byte[langkahC * tinggiBidangC()],
                new byte[langkahC * tinggiBidangC()]};
        java.util.Arrays.fill(b[1], (byte) 128);
        java.util.Arrays.fill(b[2], (byte) 128);
        return b;
    }

    public MesinGambarFormat.Gambar dekode(byte[] data, boolean kunci)
            throws Exception {
        java.util.List<int[]> awal = cariKodeAwal(data);
        MesinGambarFormat.Gambar hasil = null;
        for (int i = 0; i < awal.size(); i++) {
            int id = awal.get(i)[1];
            if (id == 0xB3) bacaKepalaUrutan(data, awal.get(i)[0]);
            else if (id == 0xB5) bacaEkstensi(data, awal.get(i)[0], false);
            else if (id == 0x00) {
                hasil = bacaGambar(data, awal, i);
                while (i + 1 < awal.size() && awal.get(i + 1)[1] >= 1
                        && awal.get(i + 1)[1] <= 0xAF) i++;
            }
        }
        if (hasil == null)
            throw new Exception("sampel MPEG-1/2 tanpa gambar");
        return hasil;
    }

    private java.util.List<int[]> cariKodeAwal(byte[] d) {
        java.util.List<int[]> r = new java.util.ArrayList<>();
        for (int i = 0; i + 3 < d.length; i++)
            if (d[i] == 0 && d[i + 1] == 0 && d[i + 2] == 1) {
                r.add(new int[]{i, d[i + 3] & 0xFF});
                i += 3;
            }
        return r;
    }

    private MesinBit bitDi(byte[] d, int offset) {
        MesinBit b = new MesinBit(d);
        b.posisi = (offset + 4) * 8;
        return b;
    }

    private void bacaKepalaUrutan(byte[] d, int off) {
        MesinBit bit = bitDi(d, off);
        lebar = bit.baca(12); tinggi = bit.baca(12);
        bit.lewati(4 + 4 + 18 + 1 + 10 + 1);
        if (bit.baca(1) == 1)
            for (int k = 0; k < 64; k++)
                kuantIntra[MesinMpegTabel.ZIGZAG[k]] = bit.baca(8);
        if (bit.baca(1) == 1) {
            for (int k = 0; k < 64; k++)
                kuantNon[MesinMpegTabel.ZIGZAG[k]] = bit.baca(8);
            kuantNonDiisi = true;
        }
        siapkanBidang();
    }

    private void bacaEkstensi(byte[] d, int off, boolean gambar) {
        MesinBit bit = bitDi(d, off);
        int id = bit.baca(4);
        if (id == 1) { // ekstensi urutan: MPEG-2
            mpeg2 = true;
            bit.lewati(8);
            progresifUrutan = bit.baca(1) == 1;
            kroma = bit.baca(2);
            lebar |= bit.baca(2) << 12;
            tinggi |= bit.baca(2) << 12;
            // Matriks non-intra bawaan MPEG-2 semua 16
            // (sudah diisi konstruktor), bukan gradasi.
            siapkanBidang();
        } else if (id == 8 && gambar) { // ekstensi pengkodean gambar
            kodeF[0][0] = bit.baca(4); kodeF[0][1] = bit.baca(4);
            kodeF[1][0] = bit.baca(4); kodeF[1][1] = bit.baca(4);
            presisiDc = bit.baca(2);
            strukturGambar = bit.baca(2);
            fieldPertamaAtas = bit.baca(1) == 1;
            bingkaiPredDct = bit.baca(1) == 1;
            sembunyiMv = bit.baca(1) == 1;
            tipeSkalaQ = bit.baca(1);
            formatVlcIntra = bit.baca(1);
            pindaiAlt = bit.baca(1) == 1;
        }
    }

    private int skalaQ(int kode) {
        if (!mpeg2) return kode;
        if (tipeSkalaQ == 0) return kode * 2;
        int[] tab = {0, 1, 2, 3, 4, 5, 6, 7, 8, 10, 12, 14, 16, 18,
                20, 22, 24, 28, 32, 36, 40, 44, 48, 52, 56, 64, 72,
                80, 88, 96, 104, 112};
        return kode < tab.length ? tab[kode] : 112;
    }

    private MesinGambarFormat.Gambar bacaGambar(byte[] d,
            java.util.List<int[]> awal, int idx) throws Exception {
        if (lebar <= 0 || tinggi <= 0)
            throw new Exception("ukuran MPEG-1/2 tidak tahu");
        MesinBit bit = bitDi(d, awal.get(idx)[0]);
        bit.lewati(10);
        tipeGambar = bit.baca(3);
        bit.lewati(16);
        pikselPenuh[0] = pikselPenuh[1] = false;
        kodeF[0][0] = kodeF[0][1] = kodeF[1][0] = kodeF[1][1] = 1;
        if (tipeGambar == 2 || tipeGambar == 3) {
            pikselPenuh[0] = bit.baca(1) == 1;
            kodeF[0][0] = kodeF[0][1] = bit.baca(3);
        }
        if (tipeGambar == 3) {
            pikselPenuh[1] = bit.baca(1) == 1;
            kodeF[1][0] = kodeF[1][1] = bit.baca(3);
        }
        while (bit.baca(1) == 1) bit.lewati(8);
        strukturGambar = 3; presisiDc = 0; tipeSkalaQ = 0;
        formatVlcIntra = 0; pindaiAlt = false; sembunyiMv = false;
        bingkaiPredDct = true;
        int j = idx + 1;
        while (j < awal.size() && awal.get(j)[1] == 0xB5) {
            bacaEkstensi(d, awal.get(j)[0], true);
            j++;
        }
        boolean field = strukturGambar != 3;
        mbH = field ? (progresifUrutan
                ? (((tinggi + 1) / 2) + 15) / 16 : mbHBingkai / 2)
                : mbHBingkai;
        kini = bidangBaru();
        if (field && parsial != null
                && parsialParitas != strukturGambar - 1)
            salinParsial();
        MesinMpegGerak.Gerak[] gerakSebelum =
                {new MesinMpegGerak.Gerak()};
        int[] benderaSebelum = {0};
        while (j < awal.size() && awal.get(j)[1] >= 1
                && awal.get(j)[1] <= 0xAF) {
            int berikut = j + 1 < awal.size()
                    ? awal.get(j + 1)[0] : d.length;
            bacaIrisan(d, awal.get(j)[0], awal.get(j)[1], berikut,
                    benderaSebelum, gerakSebelum);
            j++;
        }
        byte[][] tampil = kini;
        if (field) {
            if (parsial != null
                    && parsialParitas != strukturGambar - 1) {
                parsial = null; parsialParitas = -1;
                if (tipeGambar == 1 || tipeGambar == 2) {
                    acuanLama = acuanBaru; acuanBaru = kini;
                }
            } else {
                // Field pertama: simpan, tampilkan digandakan.
                tampil = bidangBaru();
                for (int c = 0; c < 3; c++)
                    System.arraycopy(kini[c], 0, tampil[c], 0,
                            kini[c].length);
                gandakanField(tampil, strukturGambar - 1);
                if (tipeGambar == 1 || tipeGambar == 2) {
                    parsial = kini;
                    parsialParitas = strukturGambar - 1;
                }
            }
        } else if (tipeGambar == 1 || tipeGambar == 2) {
            acuanLama = acuanBaru; acuanBaru = kini;
            parsial = null; parsialParitas = -1;
        }
        return MesinVideoInti.bidangKeGambarKroma(tampil[0], tampil[1],
                tampil[2], lebar, tinggi, langkahY, langkahC, kroma,
                false);
    }

    private void salinParsial() {
        int paritasLain = parsialParitas;
        for (int c = 0; c < 3; c++) {
            int langkah = c == 0 ? langkahY : langkahC;
            int tinggiBidang = c == 0 ? tinggiBidangY()
                    : tinggiBidangC();
            for (int y = paritasLain; y < tinggiBidang; y += 2)
                System.arraycopy(parsial[c], y * langkah, kini[c],
                        y * langkah, langkah);
        }
    }

    private void gandakanField(byte[][] bidang, int paritas) {
        for (int c = 0; c < 3; c++) {
            int langkah = c == 0 ? langkahY : langkahC;
            int tinggiBidang = c == 0 ? tinggiBidangY()
                    : tinggiBidangC();
            for (int y = 1 - paritas; y < tinggiBidang; y += 2) {
                int asal = y - 1 >= 0 ? y - 1 : y + 1;
                if (asal < tinggiBidang)
                    System.arraycopy(bidang[c], asal * langkah,
                            bidang[c], y * langkah, langkah);
            }
        }
    }

    /** Acuan maju: field pasangan yang baru didekode ikut dipakai. */
    byte[][] acuanMaju() {
        if (strukturGambar != 3 && parsial != null
                && acuanBaru != null) {
            byte[][] gabung = bidangBaru();
            for (int c = 0; c < 3; c++) {
                System.arraycopy(acuanBaru[c], 0, gabung[c], 0,
                        acuanBaru[c].length);
                int langkah = c == 0 ? langkahY : langkahC;
                int tinggiBidang = c == 0 ? tinggiBidangY()
                        : tinggiBidangC();
                for (int y = parsialParitas; y < tinggiBidang; y += 2)
                    System.arraycopy(parsial[c], y * langkah,
                            gabung[c], y * langkah, langkah);
            }
            return gabung;
        }
        return acuanBaru;
    }

    private void bacaIrisan(byte[] d, int off, int kodeIrisan,
            int berikut, int[] benderaSebelum,
            MesinMpegGerak.Gerak[] gerakSebelum) throws Exception {
        MesinBit bit = bitDi(d, off);
        int barisIrisan = kodeIrisan - 1;
        if (tinggi > 2800) barisIrisan += bit.baca(3) << 7;
        int skala = skalaQ(bit.baca(5));
        if (mpeg2 && bit.intip(1) == 1) {
            bit.lewati(1 + 1 + 7);
            while (bit.baca(1) == 1) bit.lewati(8);
            bit.lewati(1);
        } else {
            while (bit.baca(1) == 1) bit.lewati(8);
        }
        int alamat = barisIrisan * mbW - 1;
        int resetDc = mpeg2 ? 128 << presisiDc : 128;
        int[] predDc = {resetDc, resetDc, resetDc};
        int[][][] predMv = new int[2][2][2];
        while (true) {
            if (alamat >= mbW * mbH - 1 && alamat >= 0) break;
            if (bantalanNol(d, bit.posisi, berikut * 8)) break;
            int incIdx = bit.vlc(MesinMpegTabel.MBA);
            if (incIdx < 0)
                throw new Exception("alamat makroblok MPEG rusak");
            int inc = MesinMpegTabel.MBA[incIdx][2];
            if (inc == 35) continue;
            if (inc == 34) { alamat += 33; continue; }
            for (int s = 0; s < inc - 1; s++) {
                alamat++;
                if (alamat >= mbW * mbH)
                    throw new Exception("makroblok MPEG melampaui gambar");
                MesinMpegGerak.lewatiMb(this, alamat % mbW,
                        alamat / mbW, gerakSebelum[0]);
                predDc = new int[]{resetDc, resetDc, resetDc};
                if (tipeGambar == 2) predMv = new int[2][2][2];
            }
            alamat++;
            if (alamat >= mbW * mbH)
                throw new Exception("makroblok MPEG melampaui gambar");
            int mbX = alamat % mbW, mbY = alamat / mbW;
            skala = bacaMakroblok(bit, mbX, mbY, skala, predDc,
                    resetDc, predMv, benderaSebelum, gerakSebelum);
        }
    }

    private int bacaMakroblok(MesinBit bit, int mbX, int mbY,
            int skala, int[] predDc, int resetDc, int[][][] predMv,
            int[] benderaSebelum, MesinMpegGerak.Gerak[] gerakSebelum)
            throws Exception {
        int[][] tabelTipe = tipeGambar == 1 ? MesinMpegTabel.MB_I
                : tipeGambar == 2 ? MesinMpegTabel.MB_P
                : MesinMpegTabel.MB_B;
        int tipeIdx = bit.vlc(tabelTipe);
        if (tipeIdx < 0)
            throw new Exception("tipe makroblok MPEG rusak");
        int bendera = tabelTipe[tipeIdx][2];
        boolean kuant = (bendera & 16) != 0;
        boolean maju = (bendera & 8) != 0;
        boolean mundur = (bendera & 4) != 0;
        boolean pola = (bendera & 2) != 0;
        boolean intra = (bendera & 1) != 0;
        MesinMpegGerak.Gerak g = new MesinMpegGerak.Gerak();
        g.maju = maju; g.mundur = mundur;
        boolean dctField = false;
        if (mpeg2 && (maju || mundur)
                && (strukturGambar != 3 || !bingkaiPredDct))
            g.tipe = bit.baca(2);
        if (mpeg2 && strukturGambar == 3 && !bingkaiPredDct
                && (intra || pola))
            dctField = bit.baca(1) == 1;
        if (kuant) skala = skalaQ(bit.baca(5));
        if (maju || (intra && sembunyiMv)) {
            MesinMpegGerak.bacaGerakArah(this, bit, g, 0, predMv);
            if (intra && sembunyiMv) bit.lewati(1);
        }
        if (mundur) MesinMpegGerak.bacaGerakArah(this, bit, g, 1, predMv);
        if (intra) {
            predMv[0] = new int[2][2]; predMv[1] = new int[2][2];
            MesinMpegBlok.kosongkanMb(this, mbX, mbY);
        } else {
            predDc[0] = predDc[1] = predDc[2] = resetDc;
            MesinMpegGerak.prediksiMb(this, mbX, mbY, g);
            if (tipeGambar == 2 && !maju) predMv[0] = new int[2][2];
        }
        int jumlahBlok = kroma == 1 ? 6 : kroma == 2 ? 8 : 12;
        int cbp = intra ? (1 << jumlahBlok) - 1
                : pola ? bacaCbp(bit) : 0;
        for (int b = 0; b < jumlahBlok; b++) {
            if ((cbp >> (jumlahBlok - 1 - b) & 1) == 0) continue;
            int komponen = MesinMpegBlok.komponenBlok(this, b);
            double[] koef = new double[64];
            predDc[komponen] = MesinMpegBlok.bacaBlok(this, bit, intra, b,
                    predDc[komponen], skala, koef);
            MesinMpegBlok.tambahBlok(this, koef, mbX, mbY, b, dctField);
        }
        benderaSebelum[0] = bendera;
        gerakSebelum[0] = g;
        return skala;
    }

    private int bacaCbp(MesinBit bit) throws Exception {
        int cbp6 = nilaiVlc(bit, MesinMpegTabel.CBP,
                "pola blok MPEG rusak");
        if (kroma == 1) return cbp6;
        int ext = bit.baca(kroma == 2 ? 2 : 6);
        return (cbp6 << (kroma == 2 ? 2 : 6)) | ext;
    }



    private boolean bantalanNol(byte[] d, int dariBit, int sampaiBit) {
        for (int p = dariBit; p < sampaiBit; p++)
            if (((d[p >> 3] >> (7 - (p & 7))) & 1) != 0) return false;
        return true;
    }

    int nilaiVlc(MesinBit bit, int[][] tabel, String pesan)
            throws Exception {
        int i = bit.vlc(tabel);
        if (i < 0) throw new Exception(pesan);
        return tabel[i][2];
    }






    /** Tambah residu blok ke bidang, hormati DCT field/field. */

    /** {x, y, langkahBaris} blok b di bidangnya. */


}
