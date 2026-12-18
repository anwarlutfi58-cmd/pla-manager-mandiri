package com.pla.manajermandiri.mesin;

/**
 * Dekoder MS-MPEG4v3/WMV1/WMV2 tulisan sendiri: kepala
 * gambar, makroblok intra/inter (CBP terprediksi, RL/DC
 * terpilih, ABT+mspel WMV2), kompensasi gerak setengah
 * piksel, IDCT. Tabel format di MesinWmvTabel*.
 * Versi: 3 = MS-MPEG4v3, 4 = WMV1, 5 = WMV2.
 */
final class MesinWmv implements MesinVideoDekoder {
    final int versi, lebar, tinggi, mbW, mbH, langkahY, langkahC;
    byte[] refY, refU, refV, curY, curU, curV;
    int kuant, rlIdx, rlKromaIdx, dcIdx, mvIdx, cbpIdx;
    boolean perMbRl, pakaiSkip, intraBingkai, acPred;
    boolean noRounding = true, flipflop, antarIntra;
    int bitRate, tinggiSlice, esc3Level, esc3Run;
    // Keadaan prediksi per blok: DC tersimpan (x skala),
    // AC tepi atas/kiri, pola terkode, intra, MV makroblok.
    int[][] dcSimpan, acSimpan;
    boolean[][] intraBlok, terkodeBlok;
    int[][] mvMb;
    boolean[] intraMb, lewatiMb;
    int mbXKini, mbYKini, aicDir;
    // Bendera WMV2 dari config.
    boolean mspelBit, loopFilter, abtFlag, jBit, tlMvBit, perMbRlBit;
    boolean mspel, perMbAbt, perBlokAbt;
    int abtType, geserH;
    boolean[] petaLewati;

    MesinWmv(String codec, int w, int h, byte[] config) {
        versi = codec.equals("wmv2") ? 5
                : codec.equals("wmv1") ? 4 : 3;
        lebar = w; tinggi = h;
        mbW = (w + 15) / 16; mbH = (h + 15) / 16;
        langkahY = mbW * 16; langkahC = mbW * 8;
        refY = new byte[langkahY * mbH * 16];
        refU = new byte[langkahC * mbH * 8];
        refV = new byte[langkahC * mbH * 8];
        java.util.Arrays.fill(refU, (byte) 128);
        java.util.Arrays.fill(refV, (byte) 128);
        tinggiSlice = mbH;
        if (versi == 5 && config != null && config.length >= 4) {
            MesinBit b = new MesinBit(config);
            b.lewati(5); // fps
            bitRate = b.baca(11) * 1024;
            mspelBit = b.baca(1) == 1;
            loopFilter = b.baca(1) == 1;
            abtFlag = b.baca(1) == 1;
            jBit = b.baca(1) == 1;
            tlMvBit = b.baca(1) == 1;
            perMbRlBit = b.baca(1) == 1;
            int kode = b.baca(3);
            if (kode > 0) tinggiSlice = Math.max(1, mbH / kode);
        }
    }

    static int decode012(MesinBit b) {
        return b.baca(1) == 0 ? 0 : b.baca(1) == 0 ? 1 : 2;
    }

    boolean barisSliceAwal(int mbY) {
        return tinggiSlice > 0 && mbY % tinggiSlice == 0;
    }

    public MesinGambarFormat.Gambar dekode(byte[] data,
            boolean kunci) throws Exception {
        MesinBit b = new MesinBit(data);
        if (versi == 5) kepalaWmv2(b); else kepalaV34(b);
        mulaiBingkai();
        if (versi == 5) kepalaKeduaWmv2(b);
        for (int mbY = 0; mbY < mbH; mbY++)
            for (int mbX = 0; mbX < mbW; mbX++) {
                mbXKini = mbX; mbYKini = mbY;
                makroblok(b, mbX, mbY);
                if (loopFilter) MesinWmvGerak.saringTepi(this,
                        mbX, mbY);
            }
        if (versi == 3 && intraBingkai) {
            int sisa = data.length * 8 - b.posisi;
            if (sisa >= 17 && sisa < 25) {
                b.lewati(5);
                bitRate = b.baca(11) * 1024;
                flipflop = b.baca(1) == 1;
            }
        }
        MesinGambarFormat.Gambar g = MesinVideoInti
                .bidangKeGambar(curY, curU, curV, lebar, tinggi,
                        langkahY, langkahC, false, false);
        refY = curY; refU = curU; refV = curV;
        return g;
    }

    private void mulaiBingkai() {
        curY = new byte[refY.length];
        curU = new byte[refU.length];
        curV = new byte[refV.length];
        int blokY = mbW * 2 * mbH * 2, blokC = mbW * mbH;
        dcSimpan = new int[3][];
        acSimpan = new int[3][];
        intraBlok = new boolean[3][];
        terkodeBlok = new boolean[3][];
        for (int k = 0; k < 3; k++) {
            int n = k == 0 ? blokY : blokC;
            dcSimpan[k] = new int[n];
            java.util.Arrays.fill(dcSimpan[k], 1024);
            acSimpan[k] = new int[n * 14];
            intraBlok[k] = new boolean[n];
            terkodeBlok[k] = new boolean[n];
        }
        mvMb = new int[mbW * mbH][2];
        intraMb = new boolean[mbW * mbH];
        lewatiMb = new boolean[mbW * mbH];
        esc3Level = 0; esc3Run = 0;
    }

    private void kepalaV34(MesinBit b) throws Exception {
        int tipe = b.baca(2) + 1;
        if (tipe != 1 && tipe != 2)
            throw new Exception("tipe gambar MS-MPEG4 " + tipe);
        intraBingkai = tipe == 1;
        kuant = b.baca(5);
        if (kuant == 0)
            throw new Exception("kuantizer MS-MPEG4 nol");
        if (intraBingkai) {
            int kode = b.baca(5);
            if (kode < 0x17)
                throw new Exception("kode slice MS-MPEG4 " + kode);
            tinggiSlice = Math.max(1, mbH / (kode - 0x16));
            if (versi == 3) {
                rlKromaIdx = decode012(b);
                rlIdx = decode012(b);
                dcIdx = b.baca(1);
            } else {
                b.lewati(5); // fps ext-header
                bitRate = b.baca(11) * 1024;
                flipflop = b.baca(1) == 1;
                perMbRl = bitRate > 50 * 1024 && b.baca(1) == 1;
                if (!perMbRl) {
                    rlKromaIdx = decode012(b);
                    rlIdx = decode012(b);
                }
                dcIdx = b.baca(1);
                antarIntra = false;
            }
            noRounding = true;
        } else {
            pakaiSkip = b.baca(1) == 1;
            if (versi == 4) {
                perMbRl = bitRate > 50 * 1024 && b.baca(1) == 1;
                if (!perMbRl) {
                    rlIdx = decode012(b);
                    rlKromaIdx = rlIdx;
                }
                antarIntra = lebar * tinggi < 320 * 240
                        && bitRate <= 128 * 1024;
            } else {
                rlIdx = decode012(b);
                rlKromaIdx = rlIdx;
                antarIntra = false;
            }
            dcIdx = b.baca(1);
            mvIdx = b.baca(1);
            noRounding = flipflop ? !noRounding : false;
        }
    }

    private void kepalaWmv2(MesinBit b) throws Exception {
        intraBingkai = b.baca(1) == 0;
        if (intraBingkai) b.lewati(7);
        kuant = b.baca(5);
        if (kuant == 0)
            throw new Exception("kuantizer WMV2 nol");
    }

    private void kepalaKeduaWmv2(MesinBit b) throws Exception {
        if (intraBingkai) {
            boolean jType = jBit && b.baca(1) == 1;
            if (jType)
                throw new Exception("bingkai J WMV2 (IntraX8) "
                        + "belum ada dekoder sendiri");
            perMbRl = perMbRlBit && b.baca(1) == 1;
            if (!perMbRl) {
                rlKromaIdx = decode012(b);
                rlIdx = decode012(b);
            }
            dcIdx = b.baca(1);
            antarIntra = false;
            noRounding = true;
        } else {
            bacaPetaLewati(b);
            int idx = decode012(b);
            int[][] peta = {{0, 2, 1}, {1, 0, 2}, {2, 1, 0}};
            cbpIdx = peta[(kuant > 10 ? 1 : 0)
                    + (kuant > 20 ? 1 : 0)][idx];
            mspel = mspelBit && b.baca(1) == 1;
            if (abtFlag) {
                perMbAbt = b.baca(1) == 0;
                if (!perMbAbt) abtType = decode012(b);
            } else {
                perMbAbt = false; abtType = 0;
            }
            perMbRl = perMbRlBit && b.baca(1) == 1;
            if (!perMbRl) {
                rlIdx = decode012(b);
                rlKromaIdx = rlIdx;
            }
            dcIdx = b.baca(1);
            mvIdx = b.baca(1);
            antarIntra = false;
            noRounding = !noRounding;
        }
    }

    private void bacaPetaLewati(MesinBit b) {
        petaLewati = new boolean[mbW * mbH];
        int jenis = b.baca(2);
        if (jenis == 1) {
            for (int i = 0; i < petaLewati.length; i++)
                petaLewati[i] = b.baca(1) == 1;
        } else if (jenis == 2) {
            for (int y = 0; y < mbH; y++) {
                if (b.baca(1) == 1) {
                    for (int x = 0; x < mbW; x++)
                        petaLewati[y * mbW + x] = true;
                } else {
                    for (int x = 0; x < mbW; x++)
                        petaLewati[y * mbW + x] = b.baca(1) == 1;
                }
            }
        } else if (jenis == 3) {
            for (int x = 0; x < mbW; x++) {
                if (b.baca(1) == 1) {
                    for (int y = 0; y < mbH; y++)
                        petaLewati[y * mbW + x] = true;
                } else {
                    for (int y = 0; y < mbH; y++)
                        petaLewati[y * mbW + x] = b.baca(1) == 1;
                }
            }
        }
    }

    private void makroblok(MesinBit b, int mbX, int mbY)
            throws Exception {
        int idx = mbY * mbW + mbX;
        geserH = 0;
        if (!intraBingkai && versi == 5 && petaLewati[idx]) {
            lewatiMb[idx] = true;
            MesinWmvGerak.prediksi(this, mbX, mbY, 0, 0);
            return;
        }
        if (!intraBingkai && versi < 5 && pakaiSkip
                && b.baca(1) == 1) {
            lewatiMb[idx] = true;
            MesinWmvGerak.prediksi(this, mbX, mbY, 0, 0);
            return;
        }
        int cbp;
        boolean intra;
        if (!intraBingkai) {
            int tabel = versi == 5 ? cbpIdx : 3;
            int kode = b.vlc(MesinWmvTabelCbp.CBP[tabel]);
            if (kode < 0)
                throw new Exception("CBP WMV rusak di "
                        + mbX + "," + mbY);
            intra = (kode & 0x40) == 0;
            cbp = kode & 0x3F;
        } else {
            intra = true;
            int kode = b.vlc(MesinWmvTabelDc.MB_INTRA);
            if (kode < 0)
                throw new Exception("CBP intra WMV rusak");
            cbp = 0;
            for (int i = 0; i < 6; i++) {
                int v = (kode >> (5 - i)) & 1;
                if (i < 4) {
                    v ^= MesinWmvBlok.predPola(this, mbX, mbY, i);
                    MesinWmvBlok.simpanPola(this, mbX, mbY, i, v);
                }
                cbp |= v << (5 - i);
            }
        }
        intraMb[idx] = intra;
        if (!intra) {
            int[] pred = MesinWmvGerak.prediktor(this, b, mbX, mbY);
            if (versi == 5) {
                // Urutan WMV2: prediktor (bisa baca bit),
                // lalu RL/ABT per-MB, baru vektor gerak.
                if (cbp != 0) {
                    if (perMbRl) {
                        rlIdx = decode012(b);
                        rlKromaIdx = rlIdx;
                    }
                    if (abtFlag && perMbAbt) {
                        perBlokAbt = b.baca(1) == 1;
                        if (!perBlokAbt) abtType = decode012(b);
                    } else perBlokAbt = false;
                }
                int[] mv = MesinWmvGerak.bacaMv(this, b, pred);
                mvMb[idx] = mv;
                MesinWmvGerak.prediksi(this, mbX, mbY, mv[0], mv[1]);
                for (int i = 0; i < 6; i++)
                    if ((cbp >> (5 - i) & 1) != 0)
                        MesinWmvBlok.blokInterAbt(this, b,
                                mbX, mbY, i);
            } else {
                if (perMbRl && cbp != 0) {
                    rlIdx = decode012(b);
                    rlKromaIdx = rlIdx;
                }
                int[] mv = MesinWmvGerak.bacaMv(this, b, pred);
                mvMb[idx] = mv;
                MesinWmvGerak.prediksi(this, mbX, mbY, mv[0], mv[1]);
                for (int i = 0; i < 6; i++)
                    if ((cbp >> (5 - i) & 1) != 0)
                        MesinWmvBlok.blokInter(this, b,
                                mbX, mbY, i, null);
            }
        } else {
            acPred = b.baca(1) == 1;
            if (antarIntra) {
                int s = b.vlc(MesinWmvTabelDc.ANTAR_INTRA);
                if (s < 0)
                    throw new Exception("arah AIC WMV rusak");
                aicDir = s;
            }
            if (perMbRl && cbp != 0) {
                rlIdx = decode012(b);
                rlKromaIdx = rlIdx;
            }
            for (int i = 0; i < 6; i++)
                MesinWmvBlok.blokIntra(this, b, mbX, mbY, i,
                        (cbp >> (5 - i) & 1) != 0);
        }
    }
}
