package com.pla.manajermandiri.mesin;

/**
 * Dekoder RealVideo RV10/RV20 tulisan sendiri di atas inti
 * H.263 (RV20: AIC + kuantisasi termodifikasi + deblocking
 * untuk bingkai I/P). RV30/RV40 ditolak jujur di pemanggil.
 */
final class MesinRealVideo implements MesinVideoDekoder {
    private final MesinH263 inti = new MesinH263();
    private final String codec;
    private final int lebar, tinggi;
    private final byte[] config;
    private final byte[] extra;
    private byte[] majuY, majuU, majuV;
    private int[][] mvSeletak;
    private boolean[] delapanSeletak;
    private long waktuMaju, waktuMundur;
    private boolean adaAcuan;

    MesinRealVideo(String codec, int w, int h, byte[] config) {
        this.codec = codec;
        lebar = w; tinggi = h;
        this.config = config;
        extra = MesinRv34.extraDariConfig(config);
        inti.siapkan(w, h);
    }

    public MesinGambarFormat.Gambar dekode(byte[] data, boolean kunci)
            throws Exception {
        if (codec.equals("rv20")) return dekodeRv20(data);
        return dekodeRv10(data);
    }

    private int subId() {
        // Sub-id di extradata+4 (config RM sesudah VIDO).
        if (extra != null && extra.length >= 8)
            return (extra[4] & 0xFF) << 24
                    | (extra[5] & 0xFF) << 16
                    | (extra[6] & 0xFF) << 8 | (extra[7] & 0xFF);
        if (config == null || config.length < 4) return 0;
        return (config[config.length - 4] & 0xFF) << 24
                | (config[config.length - 3] & 0xFF) << 16
                | (config[config.length - 2] & 0xFF) << 8
                | (config[config.length - 1] & 0xFF);
    }

    private int versiRv10() { // micro version
        return (subId() >> 12) & 0xFF;
    }

    /** Minor RV20 dari sub-id extradata. */
    private int minorRv20() {
        int id = subId();
        if ((id >>> 28) != 2) return 0;
        return (id >> 20) & 0xFF;
    }

    /** Pisah paket slice Real; tanpa kepala = satu slice. */
    private static int[][] pisahSlice(byte[] data) {
        if (data.length > 9) {
            int jumlah = (data[0] & 0xFF) + 1;
            int awal = 1 + 8 * jumlah;
            if (jumlah <= 64 && awal < data.length) {
                int[] off = new int[jumlah + 1];
                boolean ok = true;
                for (int i = 0; i < jumlah; i++) {
                    int penanda = le32(data, 1 + i * 8);
                    off[i] = penanda == 1 ? le32(data, 5 + i * 8)
                            : be32(data, 5 + i * 8);
                    if (off[i] < 0 || i > 0 && off[i] < off[i - 1])
                        ok = false;
                }
                off[jumlah] = data.length - awal;
                if (ok && off[0] == 0
                        && off[jumlah - 1] < off[jumlah]) {
                    int[][] hasil = new int[jumlah][2];
                    for (int i = 0; i < jumlah; i++) {
                        hasil[i][0] = awal + off[i];
                        hasil[i][1] = awal + off[i + 1];
                    }
                    return hasil;
                }
            }
        }
        return new int[][]{{0, data.length}};
    }

    private static int le32(byte[] d, int p) {
        return (d[p] & 0xFF) | (d[p + 1] & 0xFF) << 8
                | (d[p + 2] & 0xFF) << 16
                | (d[p + 3] & 0xFF) << 24;
    }

    private static int be32(byte[] d, int p) {
        return (d[p] & 0xFF) << 24 | (d[p + 1] & 0xFF) << 16
                | (d[p + 2] & 0xFF) << 8 | (d[p + 3] & 0xFF);
    }

    private MesinGambarFormat.Gambar dekodeRv10(byte[] data)
            throws Exception {
        MesinBit bit = new MesinBit(data);
        bit.lewati(1); // penanda
        boolean intra = bit.baca(1) == 0;
        if (bit.baca(1) == 1)
            throw new Exception("bingkai PB RealVideo belum didukung");
        inti.kuant = bit.baca(5);
        if (inti.kuant == 0)
            throw new Exception("kuantizer RealVideo nol");
        // Micro 0: DC polos 8-bit; micro 3 (rv13): DC selisih.
        inti.dcRv = versiRv10() >= 3;
        inti.versiEscape = 0;
        inti.dcTerakhir[0] = inti.dcTerakhir[1]
                = inti.dcTerakhir[2] = 128;
        if (intra && versiRv10() == 3) {
            inti.dcTerakhir[0] = bit.baca(8);
            inti.dcTerakhir[1] = bit.baca(8);
            inti.dcTerakhir[2] = bit.baca(8);
        }
        int mbX = 0, mbY = 0, jumlah = inti.mbW * inti.mbH;
        if (bit.intip(12) == 0) {
            mbX = bit.baca(6);
            mbY = bit.baca(6);
            jumlah = bit.baca(12);
        }
        bit.lewati(3);
        inti.mulaiBingkai();
        // Salin acuan dulu agar potongan sebagian tetap utuh.
        System.arraycopy(inti.refY, 0, inti.curY, 0, inti.refY.length);
        System.arraycopy(inti.refU, 0, inti.curU, 0, inti.refU.length);
        System.arraycopy(inti.refV, 0, inti.curV, 0, inti.refV.length);
        for (int i = 0; i < jumlah; i++) {
            int idx = mbY * inti.mbW + mbX + i;
            if (idx >= inti.mbW * inti.mbH) break;
            inti.dekodeSatuMb(bit, idx % inti.mbW, idx / inti.mbW,
                    intra);
        }
        MesinGambarFormat.Gambar g = inti.gambar();
        inti.selesaiBingkai(true);
        return g;
    }

    /**
     * RV20: kepala 2 bit tipe (1 I, 2 P, 3 B), 1 bit,
     * kuant 5 bit, nomor gambar 8 bit, MBA (lebar menurut
     * jumlah makroblok, Tabel K.2 H.263), 1 bit rounding.
     * I memakai AIC, semua memakai kuantisasi termodifikasi
     * dan deblocking Annex I/T/J.
     */
    private MesinGambarFormat.Gambar dekodeRv20(byte[] data)
            throws Exception {
        int[][] slice = pisahSlice(data);
        int minor = minorRv20();
        int tipe = -1;
        long seq = 0;
        boolean intra = false, bingkaiB = false;
        byte[] lamaY = null, lamaU = null, lamaV = null;
        long pb = 0, pp = 0;
        for (int si = 0; si < slice.length; si++) {
            MesinBit bit = new MesinBit(java.util.Arrays
                    .copyOfRange(data, slice[si][0], slice[si][1]));
            int tipeSlice = bit.baca(2);
            bit.baca(1);
            inti.kuant = bit.baca(5);
            if (inti.kuant == 0)
                throw new Exception("kuantizer RV20 nol");
            long seqSlice;
            if (minor >= 2) {
                bit.baca(1); // loop filter
                seqSlice = (long) bit.baca(13) << 2;
            } else {
                seqSlice = (long) bit.baca(8) << 7;
            }
            // RPR dari extradata[1]; ukuran extradata[6+2f..].
            if (extra != null && extra.length >= 2) {
                int rprMax = extra[1] & 7;
                if (rprMax != 0) {
                    int bitRpr = 32 - Integer
                            .numberOfLeadingZeros(rprMax);
                    int f = bit.baca(bitRpr);
                    if (f != 0 && extra.length >= 8 + 2 * f) {
                        int wBaru = 4 * (extra[6 + 2 * f] & 0xFF);
                        int hBaru = 4 * (extra[7 + 2 * f] & 0xFF);
                        if (wBaru > 0 && hBaru > 0
                                && (wBaru != inti.lebar
                                || hBaru != inti.tinggi)) {
                            inti.siapkan(wBaru, hBaru);
                            majuY = majuU = majuV = null;
                            mvSeletak = null;
                            adaAcuan = false;
                        }
                    }
                }
            }
            int total = inti.mbW * inti.mbH;
            int lebarMba = total <= 48 ? 6 : total <= 99 ? 7
                    : total <= 396 ? 9 : total <= 1584 ? 11
                    : total <= 6336 ? 13 : 14;
            int mulai = bit.baca(lebarMba);
            int rounding = bit.baca(1);
            if (si == 0) inti.bulatTambahSatu = rounding == 0;
            boolean intraSlice = tipeSlice == 0 || tipeSlice == 1;
            boolean bSlice = tipeSlice == 3;
            if (bSlice && minor <= 1) bit.lewati(5);
            if (si == 0) {
                tipe = tipeSlice;
                seq = seqSlice;
                intra = intraSlice;
                bingkaiB = bSlice;
                if (bingkaiB && !adaAcuan)
                    throw new Exception(
                            "bingkai B RV20 sebelum acuan");
                inti.aic = intra;
                inti.kuantModif = true;
                inti.mvBebas = true;
                inti.dcRv = false;
                inti.versiEscape = 0;
                lamaY = inti.refY; lamaU = inti.refU;
                lamaV = inti.refV;
                inti.mulaiBingkai();
                System.arraycopy(inti.refY, 0, inti.curY, 0,
                        inti.refY.length);
                System.arraycopy(inti.refU, 0, inti.curU, 0,
                        inti.refU.length);
                System.arraycopy(inti.refV, 0, inti.curV, 0,
                        inti.refV.length);
                if (bingkaiB) {
                    pp = waktuMundur - waktuMaju;
                    pb = seq - waktuMaju;
                    while (pb < 0) { seq += 0x8000; pb += 0x8000; }
                    while (pp > 0 && pb > pp
                            && seq - 0x8000 >= waktuMaju) {
                        seq -= 0x8000; pb -= 0x8000;
                    }
                }
            }
            // Akhir slice = MBA slice berikut (intip kepalanya
            // tanpa mengubah keadaan kuantizer kini).
            int akhir = total;
            if (si + 1 < slice.length)
                akhir = mbaSliceBerikut(data, slice[si + 1],
                        minor);
            if (akhir < mulai || akhir > total) akhir = total;
            inti.sliceMulai = mulai;
            inti.sliceMulaiX = mulai % inti.mbW;
            inti.sliceMulaiY = mulai / inti.mbW;
            if (bingkaiB) {
                for (int i = mulai; i < akhir; i++)
                    MesinRealVideoB.dekodeMb(inti, bit,
                            i % inti.mbW, i / inti.mbW,
                            majuY, majuU, majuV, mvSeletak,
                            delapanSeletak, pb, pp);
            } else {
                for (int i = mulai; i < akhir; i++)
                    inti.dekodeSatuMb(bit, i % inti.mbW,
                            i / inti.mbW, intra);
            }
        }
        MesinH263Aic.deblock(inti);
        MesinGambarFormat.Gambar g = inti.gambar();
        if (!bingkaiB) {
            majuY = lamaY; majuU = lamaU; majuV = lamaV;
            waktuMaju = waktuMundur;
            waktuMundur = seq;
            if (!adaAcuan) {
                majuY = inti.curY; majuU = inti.curU;
                majuV = inti.curV;
                waktuMaju = seq;
            }
            mvSeletak = new int[inti.mvBlok.length][];
            for (int i = 0; i < inti.mvBlok.length; i++)
                mvSeletak[i] = inti.mvBlok[i].clone();
            delapanSeletak = inti.delapanMb.clone();
            adaAcuan = true;
            inti.selesaiBingkai(true);
        }
        return g;
    }

    /** MBA pada kepala slice berikut (tanpa efek samping). */
    private int mbaSliceBerikut(byte[] data, int[] slice,
            int minor) {
        MesinBit bit = new MesinBit(java.util.Arrays
                .copyOfRange(data, slice[0], slice[1]));
        bit.baca(2); bit.baca(1); bit.baca(5);
        if (minor >= 2) { bit.baca(1); bit.baca(13); }
        else bit.baca(8);
        if (extra != null && extra.length >= 2
                && (extra[1] & 7) != 0)
            bit.baca(32 - Integer.numberOfLeadingZeros(
                    extra[1] & 7));
        int total = inti.mbW * inti.mbH;
        int lebarMba = total <= 48 ? 6 : total <= 99 ? 7
                : total <= 396 ? 9 : total <= 1584 ? 11
                : total <= 6336 ? 13 : 14;
        return bit.baca(lebarMba);
    }

}
