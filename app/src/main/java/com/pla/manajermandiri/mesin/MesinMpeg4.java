package com.pla.manajermandiri.mesin;

/**
 * Dekoder MPEG-4 Part 2 (DivX/Xvid/FMP4) tulisan sendiri:
 * VOL/VOP, I/P/B/S-VOP, quarter-pel, interlace, GMC,
 * data-partitioned/RVLC, OBMC, sprite statis/GMC sampai
 * 4 titik warp. Bentuk bukan persegi ditolak jujur.
 */
final class MesinMpeg4 implements MesinVideoDekoder {
    int lebar, tinggi, mbW, mbH, langkahY, langkahC;
    byte[] refY, refU, refV, curY, curU, curV;
    byte[] refMajuY, refMajuU, refMajuV; // acuan maju B-VOP
    int[][] mvBlok, mvCo, mvMajuBlok, mvMundurBlok;
    boolean[] intraMb, mvValidBlok, mvCoValid;
    boolean[] lewatiMb, lewatiAcuan; // not_coded acuan B
    boolean[] mvMajuValid, mvMundurValid;
    int waktuVop, waktuAcuan, waktuAcuanLama, tipeVop, bitAkhirVop;
    boolean vopNvop;
    private int waktuTerakhirAntre = Integer.MIN_VALUE;
    private int basisWaktu;
    int kuant = 8, kuantPrev, thrDc;
    boolean adaKuantPrev;
    int verid = 1, resolusiWaktu = 1, presisiKuant = 5;
    int jenisKuant, pembulatan, fcodeMaju = 1, fcodeMundur = 1;
    boolean obmcMati = true, volDibaca, resyncMati = true;
    boolean quarterPel, dataPartisi, rvlc;
    boolean interlace, topFieldFirst, alternateScan, dctField;
    int[][][] mvFieldMb, mvFieldCo; int[][] pilihFieldMb, pilihFieldCo;
    boolean[] fieldMb, fieldMbCo, obmcMb;
    int spriteUsage, titikWarp, akurasiWarp, spriteLebar;
    int spriteTinggi, spriteKiri, spriteAtas, lebarVop;
    int tinggiVop, faktorKecerahan, langkahSpriteY, langkahSpriteC;
    boolean kecerahanSprite, spriteLatensiRendah;
    byte[] spriteY, spriteU, spriteV;
    double[] gmcAfin = {1, 0, 0, 0, 1, 0}, gmcPerspektif;
    MesinGambarFormat.Gambar gambarTerakhir;
    int[] dcPartisi; // DC intra partisi per blok MB ini
    // Bingkai packed antre FIFO + waktu tampil/tipe sejajar.
    final java.util.ArrayDeque<MesinGambarFormat.Gambar> antre =
            new java.util.ArrayDeque<>();
    final java.util.ArrayDeque<Long> antreWaktu =
            new java.util.ArrayDeque<>();
    final java.util.ArrayDeque<Integer> antreTipe =
            new java.util.ArrayDeque<>(); // sejajar antre
    int paketMulaiMb; boolean paketBaru;
    int[] matriksIntra = MesinMpeg4Tabel.KUANT_INTRA.clone();
    int[] matriksNon = MesinMpeg4Tabel.KUANT_NON.clone();
    // Prediksi intra per blok: komponen 0 luma,1 U,2 V.
    int[][] dcF, qpBlok; boolean[][] intraBlok;
    int[][][] acBlok; // baris0[1..7], kolom0[1..7]

    MesinMpeg4(int w, int h, byte[] cfg) throws Exception {
        lebar = w; tinggi = h;
        if (cfg != null && cfg.length > 0) pindai(cfg, true);
        siapkan();
    }

    void siapkan() {
        if (lebar <= 0 || tinggi <= 0) return;
        mbW = (lebar + 15) / 16; mbH = (tinggi + 15) / 16;
        langkahY = mbW * 16; langkahC = mbW * 8;
        refY = new byte[langkahY * mbH * 16];
        refU = new byte[langkahC * mbH * 8]; refV = new byte[langkahC * mbH * 8];
        java.util.Arrays.fill(refU, (byte) 128); java.util.Arrays.fill(refV, (byte) 128);
        curY = refY.clone(); curU = refU.clone(); curV = refV.clone();
        refMajuY = refY.clone(); refMajuU = refU.clone();
        refMajuV = refV.clone();
    }

    public MesinGambarFormat.Gambar dekode(byte[] data, boolean kunci)
            throws Exception {
        pindai(data, false);
        if (antre.isEmpty()) {
            // Sampel kosong penanda packed B-frame Xvid:
            // tampilkan gambar terakhir, bukan gagal.
            if (gambarTerakhir != null) return gambarTerakhir;
            throw new Exception("sampel MPEG-4 tanpa VOP terdekode");
        }
        gambarTerakhir = antre.poll();
        antreWaktu.poll(); antreTipe.poll();
        return gambarTerakhir;
    }

    /** Semua VOP satu sampel dengan waktu tampil VOP-nya. */
    public java.util.List<BingkaiTampil> dekodeTampil(
            byte[] data, boolean kunci) throws Exception {
        pindai(data, false);
        java.util.List<BingkaiTampil> hasil =
                new java.util.ArrayList<>();
        while (!antre.isEmpty()) {
            MesinGambarFormat.Gambar g = antre.poll();
            long w = antreWaktu.poll();
            int t = antreTipe.poll();
            gambarTerakhir = g;
            hasil.add(new BingkaiTampil(g,
                    w * 1000000L / Math.max(1, resolusiWaktu), t));
        }
        return hasil;
    }

    /** Pindai start code; kembalikan gambar VOP pertama. */
    private MesinGambarFormat.Gambar pindai(byte[] d, boolean hanyaVol)
            throws Exception {
        MesinGambarFormat.Gambar hasil = null;
        for (int i = 0; i + 3 < d.length; i++) {
            if (d[i] != 0 || d[i + 1] != 0 || d[i + 2] != 1) continue;
            int kode = d[i + 3] & 0xFF;
            if (kode >= 0x20 && kode <= 0x2F) {
                MesinMpeg4Vol.bacaVol(this, new MesinBit(java.util.Arrays.copyOfRange(
                        d, i + 4, d.length)));
                if (refY == null || mbW != (lebar + 15) / 16
                        || mbH != (tinggi + 15) / 16) siapkan();
            } else if (kode == 0xB6 && !hanyaVol) {
                MesinGambarFormat.Gambar g = bacaVop(new MesinBit(
                        java.util.Arrays.copyOfRange(d, i + 4,
                                d.length)));
                if (hasil == null) hasil = g;
                if (!hanyaVol) {
                    // NVOP (vop_coded=0) penanda packed yang
                    // waktunya sama dengan VOP terdekode
                    // sebelumnya bukan bingkai baru.
                    if (!(vopNvop && waktuVop == waktuTerakhirAntre)) {
                        antre.add(g);
                        antreWaktu.add((long) waktuVop);
                        antreTipe.add(tipeVop);
                        waktuTerakhirAntre = waktuVop;
                    }
                }
                // VOP berikutnya dalam sampel yang sama (packed)
                // tetap didekode agar acuan benar, hasil pertama
                // yang dikembalikan. Pindai lanjut dari akhir VOP
                // ini, bukan menembus datanya (penanda resync di
                // dalam data bisa mirip start code).
                i = i + 4 + (bitAkhirVop + 7) / 8 - 1;
            }
        }
        if (!volDibaca && !hanyaVol && hasil == null)
            throw new Exception("MPEG-4 tanpa VOL/VOP dikenal "
                    + "(short-header belum didukung)");
        return hasil;
    }

    private MesinGambarFormat.Gambar bacaVop(MesinBit b)
            throws Exception {
        try {
            return bacaVopIsi(b);
        } finally {
            bitAkhirVop = b.posisi;
        }
    }

    private MesinGambarFormat.Gambar bacaVopIsi(MesinBit b)
            throws Exception {
        if (!volDibaca) { /* VOL di config mungkin tak ada; pakai
                ukuran wadah dan bawaan Simple Profile. */ }
        if (refY == null) siapkan();
        int tipe = b.baca(2); // 0 I,1 P,2 B,3 S
        tipeVop = tipe;
        int modulo = 0;
        while (b.baca(1) == 1) modulo++;
        b.baca(1);
        int inkremen = b.baca(MesinMpeg4Vol.bitWaktu(this));
        b.baca(1);
        int mentah = modulo * resolusiWaktu + inkremen;
        if (tipe != 2 && mentah + basisWaktu
                < waktuAcuan - resolusiWaktu / 2)
            basisWaktu += resolusiWaktu;
        waktuVop = mentah + basisWaktu;
        vopNvop = b.baca(1) == 0;
        if (vopNvop) { // vop_coded = 0: salin acuan
            curY = refY.clone(); curU = refU.clone();
            curV = refV.clone();
            return gambar();
        }
        if (tipe == 3 && spriteUsage == 0)
            throw new Exception("MPEG-4 S-VOP tanpa sprite "
                    + "belum didukung");
        pembulatan = tipe == 1 || tipe == 3 ? b.baca(1) : 0;
        thrDc = b.baca(3);
        if (interlace) {
            topFieldFirst = b.baca(1) == 1;
            alternateScan = b.baca(1) == 1;
        }
        if (tipe == 3) MesinMpeg4Gmc.bacaLintasan(this, b);
        kuant = Math.max(1, b.baca(presisiKuant));
        if (tipe == 1 || tipe == 2 || tipe == 3)
            fcodeMaju = Math.max(1, b.baca(3));
        if (tipe == 2) fcodeMundur = Math.max(1, b.baca(3));
        // OBMC dikoreksi sesudah semua MV bingkai dikenal.
        if (tipe == 2) {
            MesinMpeg4B.dekode(this, b);
            return gambar();
        }
        // I-VOP pertama sprite statis: dekode bidang sprite
        // pada ukuran sprite, bukan ukuran tampil.
        boolean spriteI = tipe == 0 && spriteUsage == 1
                && spriteY == null && !dataPartisi
                && spriteLebar > 0 && spriteTinggi > 0;
        if (spriteI) { lebar = spriteLebar;
            tinggi = spriteTinggi; siapkan(); }
        // I/P menjadi acuan baru; acuan lama jadi acuan maju B.
        refMajuY = refY; refMajuU = refU; refMajuV = refV;
        waktuAcuanLama = waktuAcuan;
        waktuAcuan = waktuVop;
        mulaiBingkai();
        paketMulaiMb = 0;
        if (dataPartisi) {
            MesinMpeg4Partisi.dekode(this, b, tipe);
            if (!obmcMati && tipe != 0)
                MesinMpeg4Gerak.koreksiObmc(this);
            refY = curY; refU = curU; refV = curV;
            mvCo = mvBlok; mvCoValid = mvValidBlok;
            mvFieldCo = mvFieldMb; pilihFieldCo = pilihFieldMb;
            fieldMbCo = fieldMb;
            lewatiAcuan = lewatiMb;
            return gambar();
        }
        int totalMb = mbW * mbH;
        for (int idx = 0; idx < totalMb; idx++) {
            int lompat = bacaPaketVideo(b, tipe, idx, totalMb);
            if (lompat > idx) { // makroblok hilang: salin acuan
                for (int k = idx; k < lompat && k < totalMb; k++)
                    MesinMpeg4Gerak.prediksiMb(this, k % mbW,
                            k / mbW, 0, 0);
                idx = lompat;
                if (idx >= totalMb) break;
            }
            dekodeMb(b, idx % mbW, idx / mbW, tipe == 0);
        }
        if (!obmcMati && tipe != 0)
            MesinMpeg4Gerak.koreksiObmc(this);
        if (spriteI) MesinMpeg4Gmc.selesaiSpriteI(this);
        refY = curY; refU = curU; refV = curV;
        mvCo = mvBlok; mvCoValid = mvValidBlok;
        mvFieldCo = mvFieldMb; pilihFieldCo = pilihFieldMb;
        fieldMbCo = fieldMb; lewatiAcuan = lewatiMb;
        return gambar();
    }

    private MesinGambarFormat.Gambar gambar() {
        return MesinVideoInti.bidangKeGambar(curY, curU, curV,
                lebar, tinggi, langkahY, langkahC, false, false);
    }

    void mulaiBingkai() {
        curY = new byte[refY.length];
        curU = new byte[refU.length]; curV = new byte[refV.length];
        mvBlok = new int[mbW * mbH * 4][2];
        intraMb = new boolean[mbW * mbH];
        lewatiMb = new boolean[mbW * mbH];
        mvValidBlok = new boolean[mbW * mbH * 4];
        mvMajuBlok = new int[mbW * mbH * 4][2];
        mvMundurBlok = new int[mbW * mbH * 4][2];
        mvFieldMb = new int[mbW * mbH][2][2];
        pilihFieldMb = new int[mbW * mbH][2];
        fieldMb = new boolean[mbW * mbH];
        obmcMb = new boolean[mbW * mbH];
        mvMajuValid = new boolean[mbW * mbH * 4];
        mvMundurValid = new boolean[mbW * mbH * 4];
        adaKuantPrev = false;
        dcF = new int[3][]; qpBlok = new int[3][];
        intraBlok = new boolean[3][]; acBlok = new int[3][][];
        int[] jumlah = {mbW * mbH * 4, mbW * mbH, mbW * mbH};
        for (int c = 0; c < 3; c++) {
            dcF[c] = new int[jumlah[c]];
            qpBlok[c] = new int[jumlah[c]];
            intraBlok[c] = new boolean[jumlah[c]];
            acBlok[c] = new int[jumlah[c]][14];
        }
    }

    /** Paket video (resync marker) sebelum makroblok, bila ada.
     *  Kembalikan nomor makroblok awal paket, atau idx bila
     *  tidak ada paket. */
    int bacaPaketVideo(MesinBit b, int tipe, int idx,
            int totalMb) throws Exception {
        paketBaru = false;
        if (resyncMati || idx == 0) return idx;
        int simpan = b.posisi;
        int selaras = (simpan + 7) & ~7;
        // Bit pengisi menuju selaras byte (0 lalu 1 beruntun,
        // sebagian enkoder mengisi 1 semua): yang menentukan
        // adalah resync marker tepat di batas byte.
        int nol = tipe == 0 ? 16 : tipe == 2
                ? 15 + Math.max(2, Math.max(fcodeMaju, fcodeMundur))
                : 15 + fcodeMaju;
        // Pengisi menuju batas byte berpola 0 lalu 1 beruntun;
        // pola lain berarti makroblok berikutnya, bukan paket.
        if (simpan % 8 != 0) {
            b.posisi = simpan;
            if (b.baca(1) != 0) { b.posisi = simpan; return idx; }
            while (b.posisi < selaras)
                if (b.baca(1) != 1) { b.posisi = simpan; return idx; }
        }
        b.posisi = selaras;
        if (b.intip(nol + 1) != 1) {
            // Makroblok berakhir tepat di batas byte: satu byte
            // pengisi 01111111 mendahului resync marker.
            if (simpan % 8 == 0 && b.intip(8) == 0x7F) {
                b.posisi = selaras + 8;
                if (b.intip(nol + 1) != 1) {
                    b.posisi = simpan; return idx;
                }
            } else { b.posisi = simpan; return idx; }
        }
        b.baca(nol + 1);
        int bitNomor = 0, t = totalMb - 1;
        while (t > 0) { bitNomor++; t >>= 1; }
        int nomor = b.baca(Math.max(1, bitNomor));
        kuant = Math.max(1, b.baca(presisiKuant));
        if (b.baca(1) == 1) { // header_extension_code
            while (b.baca(1) == 1) { }
            b.baca(1); b.baca(MesinMpeg4Vol.bitWaktu(this)); b.baca(1);
            b.baca(2); // vop_coding_type sama
            thrDc = b.baca(3);
            if (interlace) {
                topFieldFirst = b.baca(1) == 1;
                alternateScan = b.baca(1) == 1;
            }
            if (tipe == 1 || tipe == 2 || tipe == 3)
                fcodeMaju = Math.max(1, b.baca(3));
            if (tipe == 2) fcodeMundur = Math.max(1, b.baca(3));
        }
        paketMulaiMb = nomor;
        paketBaru = true;
        adaKuantPrev = false;
        return nomor;
    }

    private void dekodeMb(MesinBit b, int mbX, int mbY,
            boolean intraBingkai) throws Exception {
        int idx = mbY * mbW + mbX;
        if (!intraBingkai && b.baca(1) == 1) { // not_coded
            if (tipeVop == 3 && spriteUsage != 0) {
                // Terlewat di S-VOP GMC: prediksi global.
                int[] mv = MesinMpeg4Gmc.vektorRata(this, mbX, mbY);
                for (int k = 0; k < 4; k++) {
                    mvBlok[idx * 4 + k] = mv;
                    mvValidBlok[idx * 4 + k] = true;
                }
                MesinMpeg4Gmc.prediksiMb(this, mbX, mbY);
            } else {
                lewatiMb[idx] = true;
                obmcMb[idx] = true;
                for (int k = 0; k < 4; k++)
                    mvValidBlok[idx * 4 + k] = true;
                MesinMpeg4Gerak.prediksiMb(this, mbX, mbY, 0, 0);
            }
            kuantPrev = kuant; adaKuantPrev = true;
            return;
        }
        int nilai;
        while (true) {
            int s = b.vlc(intraBingkai ? MesinMpeg4Tabel.MCBPC_I
                    : MesinMpeg4Tabel.MCBPC_P);
            if (s < 0) throw new Exception("MCBPC MPEG-4 tidak dikenal");
            nilai = (intraBingkai ? MesinMpeg4Tabel.MCBPC_I
                    : MesinMpeg4Tabel.MCBPC_P)[s][2];
            if (nilai >= 0) break; // stuffing: baca ulang
        }
        int tipe = nilai / 4, cbpc = nilai % 4;
        boolean intra = tipe >= 3;
        boolean mcsel = tipeVop == 3 && spriteUsage != 0
                && !intra && tipe != 2 && b.baca(1) == 1;
        int acPred = intra ? b.baca(1) : 0;
        int cbpy = b.vlc(MesinH263Tabel.CBPY);
        if (cbpy < 0) throw new Exception("CBPY MPEG-4 tidak dikenal");
        if (!intra) cbpy ^= 0xF;
        if (tipe == 1 || tipe == 4)
            kuant = Math.max(1, Math.min(31, kuant
                    + MesinH263Tabel.DQUANT[b.baca(2)]));
        intraMb[idx] = intra;
        int cbp = (cbpy << 2) | cbpc;
        dctField = false;
        if (interlace && (intra || cbp != 0)) dctField = b.baca(1) == 1;
        if (intra) {
            for (int blk = 0; blk < 6; blk++)
                MesinMpeg4Blok.blokIntra(this, b, mbX, mbY, blk,
                        (cbp >> (5 - blk) & 1) != 0, acPred == 1);
        } else if (mcsel) {
            int[] mv = MesinMpeg4Gmc.vektorRata(this, mbX, mbY);
            for (int blk = 0; blk < 4; blk++) {
                mvBlok[idx * 4 + blk] = mv;
                mvValidBlok[idx * 4 + blk] = true;
            }
            MesinMpeg4Gmc.prediksiMb(this, mbX, mbY);
            blokInterSemua(b, mbX, mbY, cbp);
        } else if (tipe == 2) { // inter4v
            obmcMb[idx] = true;
            int jumlahX = 0, jumlahY = 0;
            for (int blk = 0; blk < 4; blk++) {
                int[] mv = MesinMpeg4Gerak.bacaMv(this, b, MesinMpeg4Gerak.prediktor(this, mbX, mbY, blk, false));
                mvBlok[idx * 4 + blk] = mv;
                mvValidBlok[idx * 4 + blk] = true;
                jumlahX += mv[0]; jumlahY += mv[1];
                MesinMpeg4Gerak.prediksi(this, refY, langkahY, curY, langkahY,
                        mbX * 16 + (blk % 2) * 8,
                        mbY * 16 + (blk / 2) * 8, 8, 8, mv[0], mv[1],
                        true);
            }
            MesinMpeg4Gerak.prediksiKroma(this, mbX, mbY,
                    MesinMpeg4Gerak.mvKroma4(this, jumlahX),
                    MesinMpeg4Gerak.mvKroma4(this, jumlahY));
            blokInterSemua(b, mbX, mbY, cbp);
        } else if (interlace && b.baca(1) == 1) {
            // Prediksi field 16x8: pilihan field acuan atas/
            // bawah, lalu dua MV (prediktor y dibagi dua).
            int pilihAtas = b.baca(1), pilihBawah = b.baca(1);
            int[] pred = MesinMpeg4Gerak.prediktor(this, mbX, mbY, 0, true);
            int[] mvAtas = MesinMpeg4Gerak.bacaMv(this, b,
                    new int[]{pred[0], pred[1] / 2});
            int[] mvBawah = MesinMpeg4Gerak.bacaMv(this, b,
                    new int[]{pred[0], pred[1] / 2});
            int jumlahX = mvAtas[0] + mvBawah[0];
            int[] mvSimpan = {(jumlahX >> 1) | (jumlahX & 1),
                    mvAtas[1] + mvBawah[1]};
            for (int blk = 0; blk < 4; blk++) {
                mvBlok[idx * 4 + blk] = mvSimpan;
                mvValidBlok[idx * 4 + blk] = true;
            }
            fieldMb[idx] = true;
            mvFieldMb[idx][0] = mvAtas; mvFieldMb[idx][1] = mvBawah;
            pilihFieldMb[idx][0] = pilihAtas;
            pilihFieldMb[idx][1] = pilihBawah;
            MesinMpeg4Gerak.prediksiField(this, mbX, mbY,
                    mvAtas, pilihAtas, mvBawah, pilihBawah,
                    refY, refU, refV, curY, curU, curV);
            blokInterSemua(b, mbX, mbY, cbp);
        } else {
            obmcMb[idx] = true;
            int[] mv = MesinMpeg4Gerak.bacaMv(this, b, MesinMpeg4Gerak.prediktor(this, mbX, mbY, 0, true));
            for (int blk = 0; blk < 4; blk++) {
                mvBlok[idx * 4 + blk] = mv;
                mvValidBlok[idx * 4 + blk] = true;
            }
            MesinMpeg4Gerak.prediksiMb(this, mbX, mbY, mv[0], mv[1]);
            blokInterSemua(b, mbX, mbY, cbp);
        }
        kuantPrev = kuant; adaKuantPrev = true;
    }

    void blokInterSemua(MesinBit b, int mbX, int mbY, int cbp)
            throws Exception {
        for (int blk = 0; blk < 6; blk++)
            if ((cbp >> (5 - blk) & 1) != 0)
                MesinMpeg4Blok.blokInter(this, b, mbX, mbY, blk);
    }

}
