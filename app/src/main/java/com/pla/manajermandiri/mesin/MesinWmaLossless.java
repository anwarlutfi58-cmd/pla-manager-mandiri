package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Dekoder WMA Lossless (tag 0x163) tulisan sendiri dari nol:
 * paket blockAlign dengan reservoir bit antar-paket, ubin
 * subbingkai, residu Rice adaptif (rata-rata bergerak),
 * filter CDLMS/MCLMS/AC dan dekorelasi antar-kanal di
 * MesinWmaLosslessFilter, ubin PCM mentah. Pengkodean
 * aritmetik dan LPC bV3RTM ditolak jujur (belum terbukti).
 */
final class MesinWmaLossless {
    private MesinWmaLossless() {}

    int kanal, fs, blockAlign, bitPerSampel, bendera;
    int log2UkuranBingkai, sampelPerBingkai, maksSubbingkai;
    boolean awalanPanjang, drc, v3rtm;
    int minSampelSub, kanalLfe = -1;
    // Ubin bingkai.
    final int[] jumlahSub = new int[8];
    final int[][] panjangSub = new int[8][32];
    final int[] subKini = new int[8];
    final int[] sampelTerurai = new int[8];
    final int[] penghitungTransien = new int[8];
    // Keadaan subbingkai.
    boolean ubinCari, aritmetik, saringAc, dekorelasiAntar;
    boolean mclms, lpc;
    final boolean[] kanalTerkode = new boolean[8];
    final int[][] residu = new int[8][16384];
    int skalaRataBergerak, langkahKuant = 1;
    final int[] jumlahRata = new int[8];
    final int[] transien = new int[8];
    final int[] posisiTransien = new int[8];
    // Filter.
    int ordeAc, skalaAc;
    final short[] koefAc = new short[16];
    final int[][] nilaiLaluAc = new int[8][16];
    int ordeMclms, skalaMclms, mclmsTerkini;
    final short[] koefMclms = new short[2048];
    final short[] koefMclmsKini = new short[64];
    final int[] nilaiLaluMclms = new int[512];
    final int[] pembaruanMclms = new int[512];
    final int[] ttlCdlms = new int[8];
    final int[][] ordeCdlms = new int[8][9];
    final int[][] skalaCdlms = new int[8][9];
    final short[][][] koefCdlms = new short[8][9][272];
    final int[][][] nilaiLaluCdlms = new int[8][9][528];
    final short[][][] pembaruanCdlms = new short[8][9][528];
    final int[][] cdlmsTerkini = new int[8][9];
    final int[] kecepatanPembaruan = new int[8];
    // Reservoir.
    byte[] bitBingkai = new byte[262144];
    int panjangBitBingkai;
    boolean kehilanganPaket = true;
    int urutanPaket = -1;
    final List<float[]> keluarBingkai = new ArrayList<>();
    float[][] bingkaiKini;
    int potongAkhir;

    static MesinDekodePcm.Hasil dekode(List<byte[]> paket,
            int kanalWav, int fs, int blockAlign, byte[] ekstra,
            String wadah) throws IOException {
        MesinWmaLossless w = new MesinWmaLossless();
        w.siapkan(kanalWav, fs, blockAlign, ekstra);
        for (byte[] p : paket)
            for (int o = 0; o + blockAlign <= p.length;
                    o += blockAlign)
                w.dekodePaket(Arrays.copyOfRange(p, o,
                        o + blockAlign));
        w.selesai();
        if (w.keluarBingkai.isEmpty())
            throw new IOException(wadah
                    + " WMA Lossless tidak menghasilkan bunyi");
        int total = 0;
        for (float[] f : w.keluarBingkai) total += f.length;
        float[] antar = new float[total];
        int pos = 0;
        for (float[] f : w.keluarBingkai) {
            System.arraycopy(f, 0, antar, pos, f.length);
            pos += f.length;
        }
        return MesinDekodePcm.hasilStereo(antar, w.kanal, fs,
                wadah + " WMA Lossless", 0);
    }

    private void siapkan(int kanalWav, int fs, int blockAlign,
            byte[] ekstra) throws IOException {
        this.fs = fs;
        this.blockAlign = blockAlign;
        if (ekstra == null || ekstra.length < 18)
            throw new IOException("WMA Lossless tanpa data "
                    + "tambahan WAVEFORMATEX yang lengkap");
        bitPerSampel = MesinDekodePcm.le16(ekstra, 0);
        int mask = MesinDekodePcm.le32(ekstra, 2);
        bendera = MesinDekodePcm.le16(ekstra, 14);
        if (bitPerSampel != 16 && bitPerSampel != 24)
            throw new IOException("WMA Lossless bit per sampel "
                    + bitPerSampel + " tidak dikenal");
        kanal = mask != 0 ? Integer.bitCount(mask) : kanalWav;
        if (kanal < 1 || kanal > 8 || fs <= 0 || blockAlign <= 0)
            throw new IOException("Parameter WMA Lossless tidak "
                    + "dikenal: " + fs + " Hz, " + kanal
                    + " kanal");
        log2UkuranBingkai = MesinWma.log2(blockAlign) + 4;
        awalanPanjang = (bendera & 0x40) != 0;
        int bitBingkai = fs <= 16000 ? 9
                : fs <= 22050 ? 10
                : fs <= 48000 ? 11
                : fs <= 96000 ? 12 : 13;
        int tmp = bendera & 0x6;
        if (tmp == 0x2) bitBingkai++;
        else if (tmp == 0x4) bitBingkai--;
        else if (tmp == 0x6) bitBingkai -= 2;
        sampelPerBingkai = 1 << bitBingkai;
        if (sampelPerBingkai > 16384)
            throw new IOException("WMA Lossless bingkai terlalu "
                    + "besar");
        int log2MaksSub = (bendera & 0x38) >> 3;
        maksSubbingkai = 1 << log2MaksSub;
        minSampelSub = sampelPerBingkai / maksSubbingkai;
        drc = (bendera & 0x80) != 0;
        v3rtm = (bendera & 0x100) != 0;
        if (maksSubbingkai > 32)
            throw new IOException("WMA Lossless subbingkai "
                    + "tidak dikenal");
        if ((mask & 8) != 0) {
            kanalLfe = -1;
            for (int m = 1; m < 16; m <<= 1)
                if ((mask & m) != 0) kanalLfe++;
        }
    }

    // ===== Paket / reservoir =====

    private void dekodePaket(byte[] paket) throws IOException {
        MesinWmaPro.Bit br = new MesinWmaPro.Bit(paket, 0,
                paket.length * 8);
        int urutan = br.ambil(4);
        br.ambil(1); // ubin cari di paket
        if (br.ambil(1) != 0)
            throw new IOException("Penyambungan bitstream WMA "
                    + "Lossless belum punya dekoder sendiri");
        int bitSebelum = br.ambil(log2UkuranBingkai);
        if (!kehilanganPaket
                && ((urutanPaket + 1) & 0xF) != urutan)
            kehilanganPaket = true;
        urutanPaket = urutan;
        if (bitSebelum > 0) {
            int ambil = Math.min(bitSebelum, br.sisa());
            tambahBit(br, ambil);
            if (ambil >= br.sisa() + ambil - ambil
                    && ambil == bitSebelum && br.sisa() == 0)
                return; // seluruh paket milik bingkai sebelum
            if (!kehilanganPaket) dekodeSemuaBingkaiTersimpan();
            panjangBitBingkai = 0;
            if (br.sisa() <= 0) return;
        } else {
            panjangBitBingkai = 0; // sisa lama diabaikan
        }
        if (kehilanganPaket) {
            kehilanganPaket = false;
            panjangBitBingkai = 0;
        }
        if (awalanPanjang) {
            while (br.sisa() > log2UkuranBingkai) {
                int ukuran = br.intip(log2UkuranBingkai);
                if (ukuran == 0 || ukuran > br.sisa()) break;
                tambahBit(br, ukuran);
                boolean lagi = dekodeBingkai(
                        new MesinWmaPro.Bit(bitBingkai, 0,
                                panjangBitBingkai));
                panjangBitBingkai = 0;
                if (!lagi) break;
            }
        }
        if (br.sisa() > 0) tambahBit(br, br.sisa());
    }

    private void tambahBit(MesinWmaPro.Bit br, int n)
            throws IOException {
        if (panjangBitBingkai + n > bitBingkai.length * 8)
            throw new IOException("Bingkai WMA Lossless "
                    + "terlalu besar");
        for (int i = 0; i < n; i++) {
            int bit = br.ambil(1);
            int p = panjangBitBingkai++;
            if (bit != 0)
                bitBingkai[p >> 3] |= (byte) (1 << (7 - (p & 7)));
            else
                bitBingkai[p >> 3] &= (byte) ~(1 << (7 - (p & 7)));
        }
    }

    /** Urai semua bingkai utuh di buffer tersimpan. */
    private void dekodeSemuaBingkaiTersimpan()
            throws IOException {
        MesinWmaPro.Bit br = new MesinWmaPro.Bit(bitBingkai, 0,
                panjangBitBingkai);
        while (br.sisa() > 0) {
            if (!dekodeBingkai(br)) break;
        }
    }

    private void selesai() {
        if (panjangBitBingkai <= 0) return;
        try {
            dekodeSemuaBingkaiTersimpan();
        } catch (IOException e) {
            // Bingkai terakhir terpotong: bunyi yang sudah
            // terurai tetap dipakai.
        }
        panjangBitBingkai = 0;
    }

    // ===== Bingkai =====

    /** @return true bila masih ada bingkai berikutnya. */
    boolean dekodeBingkai(MesinWmaPro.Bit br)
            throws IOException {
        int panjang = awalanPanjang
                ? br.ambil(log2UkuranBingkai) : 0;
        int mulai = br.p - (awalanPanjang
                ? log2UkuranBingkai : 0);
        uraiUbin(br);
        if (drc) br.ambil(8);
        potongAkhir = 0;
        if (br.ambil(1) != 0) {
            int bitPotong = MesinWma.log2(sampelPerBingkai * 2);
            if (br.ambil(1) != 0) br.ambil(bitPotong);
            if (br.ambil(1) != 0)
                potongAkhir = br.ambil(bitPotong);
        }
        for (int c = 0; c < kanal; c++) {
            sampelTerurai[c] = 0;
            subKini[c] = 0;
        }
        bingkaiKini = new float[kanal][sampelPerBingkai];
        boolean semua = false;
        while (!semua) semua = dekodeSubbingkai(br);
        keluarkanBingkai();
        if (awalanPanjang) {
            if (panjang != br.p - mulai + 2)
                throw new IOException("Panjang bingkai WMA "
                        + "Lossless tidak cocok");
            br.ambil(panjang - (br.p - mulai) - 1);
        }
        return br.sisa() > 0 && br.ambil(1) != 0;
    }

    private void keluarkanBingkai() {
        int n = sampelPerBingkai - Math.min(potongAkhir,
                sampelPerBingkai);
        if (n <= 0) return;
        float[] f = new float[n * kanal];
        for (int c = 0; c < kanal; c++)
            for (int i = 0; i < n; i++)
                f[i * kanal + c] = bingkaiKini[c][i];
        keluarBingkai.add(f);
    }

    private void uraiUbin(MesinWmaPro.Bit br)
            throws IOException {
        int[] jumlahSampel = new int[8];
        boolean[] berisi = new boolean[8];
        int kanalUntukSub = kanal;
        int panjangKanalMin = 0;
        for (int c = 0; c < kanal; c++) jumlahSub[c] = 0;
        boolean tataTetap = maksSubbingkai == 1
                || br.ambil(1) != 0;
        do {
            boolean terpakai = false;
            for (int c = 0; c < kanal; c++) {
                if (jumlahSampel[c] == panjangKanalMin) {
                    berisi[c] = tataTetap || kanalUntukSub == 1
                            || panjangKanalMin
                                    == sampelPerBingkai
                                            - minSampelSub
                            || br.ambil(1) != 0;
                    terpakai |= berisi[c];
                } else berisi[c] = false;
            }
            if (!terpakai)
                throw new IOException("Subbingkai WMA Lossless "
                        + "kosong");
            int panjang;
            if (panjangKanalMin
                    == sampelPerBingkai - minSampelSub) {
                panjang = minSampelSub;
            } else {
                int bitRasio = MesinWma.log2(
                        maksSubbingkai - 1) + 1;
                panjang = minSampelSub * (br.ambil(bitRasio) + 1);
            }
            if (panjang < minSampelSub
                    || panjang > sampelPerBingkai)
                throw new IOException("Panjang subbingkai WMA "
                        + "Lossless rusak: " + panjang);
            panjangKanalMin += panjang;
            for (int c = 0; c < kanal; c++) {
                if (berisi[c]) {
                    if (jumlahSub[c] >= 32)
                        throw new IOException("Subbingkai WMA "
                                + "Lossless terlalu banyak");
                    panjangSub[c][jumlahSub[c]++] = panjang;
                    jumlahSampel[c] += panjang;
                    if (jumlahSampel[c] > sampelPerBingkai)
                        throw new IOException("Ubin WMA "
                                + "Lossless meluap");
                } else if (jumlahSampel[c] <= panjangKanalMin) {
                    if (jumlahSampel[c] < panjangKanalMin) {
                        kanalUntukSub = 0;
                        panjangKanalMin = jumlahSampel[c];
                    }
                    kanalUntukSub++;
                }
            }
        } while (panjangKanalMin < sampelPerBingkai);
    }

    // ===== Subbingkai =====

    private boolean dekodeSubbingkai(MesinWmaPro.Bit br)
            throws IOException {
        int geser = sampelPerBingkai;
        int panjang = sampelPerBingkai;
        int totalSampel = sampelPerBingkai * kanal;
        for (int c = 0; c < kanal; c++)
            if (geser > sampelTerurai[c]) {
                geser = sampelTerurai[c];
                panjang = panjangSub[c][subKini[c]];
            }
        int[] kanalSub = new int[8];
        int jumlahKanalSub = 0;
        for (int c = 0; c < kanal; c++) {
            totalSampel -= sampelTerurai[c];
            if (geser == sampelTerurai[c]
                    && panjang == panjangSub[c][subKini[c]]) {
                totalSampel -= panjang;
                sampelTerurai[c] += panjang;
                kanalSub[jumlahKanalSub++] = c;
            }
        }
        boolean semua = totalSampel == 0;
        ubinCari = br.ambil(1) != 0;
        if (ubinCari) {
            MesinWmaLosslessFilter.bersihkan(this);
            aritmetik = br.ambil(1) != 0;
            if (aritmetik)
                throw new IOException("Pengkodean aritmetik WMA "
                        + "Lossless belum punya dekoder sendiri");
            saringAc = br.ambil(1) != 0;
            dekorelasiAntar = br.ambil(1) != 0;
            mclms = br.ambil(1) != 0;
            if (saringAc) MesinWmaLosslessUrai.uraiSaringAc(this, br);
            if (mclms) MesinWmaLosslessUrai.uraiMclms(this, br);
            MesinWmaLosslessUrai.uraiCdlms(this, br);
            skalaRataBergerak = br.ambil(3);
            langkahKuant = br.ambil(8) + 1;
            MesinWmaLosslessFilter.aturUlang(this);
        }
        boolean mentah = br.ambil(1) != 0;
        if (!mentah && ordeCdlms[0][0] == 0)
            throw new IOException("WMA Lossless menunggu ubin "
                    + "cari pertama");
        for (int c = 0; c < kanal; c++) kanalTerkode[c] = true;
        if (!mentah) {
            for (int c = 0; c < kanal; c++)
                kanalTerkode[c] = br.ambil(1) != 0;
            if (v3rtm) {
                lpc = br.ambil(1) != 0;
                if (lpc)
                    throw new IOException("LPC WMA Lossless "
                            + "bV3RTM belum punya dekoder "
                            + "sendiri");
            } else lpc = false;
        }
        if (br.sisa() < 1)
            throw new IOException("Subbingkai WMA Lossless "
                    + "terpotong");
        int nolIsian = br.ambil(1) != 0 ? br.ambil(5) : 0;
        if (mentah) {
            int bit = bitPerSampel - nolIsian;
            if (bit <= 0)
                throw new IOException("Bit isian PCM mentah WMA "
                        + "Lossless rusak");
            for (int c = 0; c < kanal; c++)
                for (int j = 0; j < panjang; j++)
                    residu[c][j] = br.ambilTanda(bit);
        } else {
            if (bitPerSampel < nolIsian)
                throw new IOException("Bit isian WMA Lossless "
                        + "rusak");
            for (int c = 0; c < kanal; c++) {
                if (kanalTerkode[c]) {
                    MesinWmaLosslessUrai.uraiResidu(this, br, c, panjang);
                    MesinWmaLosslessFilter.kecepatan(this, c,
                            ubinCari);
                    MesinWmaLosslessFilter.cdlms(this, c,
                            panjang);
                } else {
                    Arrays.fill(residu[c], 0, panjang, 0);
                }
            }
            if (mclms)
                MesinWmaLosslessFilter.mclms(this, panjang);
            if (dekorelasiAntar)
                MesinWmaLosslessFilter.dekorelasi(this, panjang);
            if (saringAc)
                MesinWmaLosslessFilter.saringAc(this, panjang);
            if (langkahKuant != 1)
                for (int c = 0; c < kanal; c++)
                    for (int j = 0; j < panjang; j++)
                        residu[c][j] *= langkahKuant;
        }
        double skala = (1 << nolIsian)
                / (double) (1L << (bitPerSampel - 1));
        for (int i = 0; i < jumlahKanalSub; i++) {
            int c = kanalSub[i];
            for (int j = 0; j < panjang; j++)
                bingkaiKini[c][geser + j] =
                        (float) (residu[c][j] * skala);
            if (subKini[c] >= jumlahSub[c])
                throw new IOException("Subbingkai WMA Lossless "
                        + "rusak");
            subKini[c]++;
        }
        return semua;
    }

}
