package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dekoder WMA Pro (tag 0x162) tulisan sendiri dari nol:
 * paket ASF blockAlign dengan reservoir bit antar-paket,
 * bingkai berawalan panjang (len-prefix), ubin subbingkai
 * per kanal, transformasi/dekorelasi kanal, faktor skala
 * DPCM/run-level, koefisien vektor + run/level Huffman,
 * IMDCT jendela sine tumpang-tindih. Tabel fakta format di
 * MesinWmaProTabel; subbingkai di MesinWmaProSub. WMA
 * Lossless/Voice codec lain, bukan berkas ini.
 */
final class MesinWmaPro {
    private MesinWmaPro() {}

    /** Pembaca bit MSB-dulu; lewat akhir dibaca nol. */
    static final class Bit {
        final byte[] b;
        int p;
        final int batas;

        Bit(byte[] b, int mulaiBit, int panjangBit) {
            this.b = b;
            this.p = mulaiBit;
            this.batas = mulaiBit + panjangBit;
        }

        int ambil(int n) {
            return (int) ambilPanjang(n);
        }

        long ambilPanjang(int n) {
            long v = 0;
            for (int i = 0; i < n; i++) {
                int bit = p < batas && p < b.length * 8
                        ? (b[p >> 3] >> (7 - (p & 7))) & 1 : 0;
                v = (v << 1) | bit;
                p++;
            }
            return v;
        }

        /** Bilangan bertanda n bit (sign-extended). */
        int ambilTanda(int n) {
            int v = ambil(n);
            return (v << (32 - n)) >> (32 - n);
        }

        int intip(int n) {
            int simpan = p;
            int v = ambil(n);
            p = simpan;
            return v;
        }

        int sisa() { return batas - p; }
    }

    static final class Kanal {
        float[] keluar;            // buffer tumpang-tindih
        int panjangBlokSebelum;
        boolean kirimKoef, pakaiUlangSf, berkelompok;
        int jumlahSubbingkai, subbingkaiKini, sampelTerurai;
        final int[] panjangSub = new int[32];
        int langkahKuant, jumlahKoefVektor;
        int langkahSf = 1, maksSf, indeksSf, indeksTabelSf;
        final int[][] sfSimpan = new int[2][29];
        int[] faktorSkala;
        int geserKoef;             // offset koef di keluar
    }

    static final class Grup {
        int jumlahKanal;
        final int[] kanal = new int[8];
        boolean transformasi;
        final boolean[] pitaTransformasi = new boolean[29];
        final float[] matriks = new float[64];
    }

    int kanal, fs, blockAlign, bitPerSampel, bendera;
    int log2UkuranBingkai, sampelPerBingkai, maksSubbingkai;
    boolean bitPanjangMaks, drc, awalanPanjang;
    int bitPanjangSub, minSampelSub, kanalLfe = -1;
    int jumlahUkuranBlok;
    final int[] jumlahPita = new int[8];
    final int[][] geserPita = new int[8][30];
    final int[][][] geserSf = new int[8][8][29];
    final int[] batasSubwoofer = new int[8];
    final Kanal[] ch = new Kanal[8];
    final Grup[] grup = new Grup[8];
    int jumlahGrup;
    // Keadaan subbingkai kini.
    int[] kanalSub = new int[8];
    int jumlahKanalSub, panjangSubKini, indeksTabelKini;
    int jumlahPitaKini, panjangEsc;
    boolean kirimJumlahVektor;
    final float[] tmp = new float[8192];
    // Reservoir bingkai.
    byte[] bitBingkai = new byte[32768];
    int panjangBitBingkai;
    int posisiBaca; // bit reservoir tanpa awalan yang sudah diurai
    boolean kehilanganPaket = true, lewatiBingkai = true;
    int urutanPaket = -1, potongAwal, potongAkhir;
    final List<float[]> keluarBingkai = new ArrayList<>();
    @SuppressWarnings("unchecked")
    final Map<Integer, Integer>[] petaHuff = new Map[7];

    static MesinDekodePcm.Hasil dekode(List<byte[]> paket,
            int kanalWav, int fs, int blockAlign, byte[] ekstra,
            String wadah) throws IOException {
        MesinWmaPro w = new MesinWmaPro();
        w.siapkan(kanalWav, fs, blockAlign, ekstra);
        for (byte[] p : paket)
            for (int o = 0; o + blockAlign <= p.length;
                    o += blockAlign)
                MesinWmaProPaket.dekodePaket(w, Arrays.copyOfRange(p, o,
                        o + blockAlign));
        w.selesai();
        if (w.keluarBingkai.isEmpty())
            throw new IOException(wadah
                    + " WMA Pro tidak menghasilkan bunyi");
        int total = 0;
        for (float[] f : w.keluarBingkai) total += f.length;
        float[] antar = new float[total];
        int pos = 0;
        for (float[] f : w.keluarBingkai) {
            System.arraycopy(f, 0, antar, pos, f.length);
            pos += f.length;
        }
        return MesinDekodePcm.hasilStereo(antar, w.kanal, fs,
                wadah + " WMA Pro", 0);
    }

    private void siapkan(int kanalWav, int fs, int blockAlign,
            byte[] ekstra) throws IOException {
        this.fs = fs;
        this.blockAlign = blockAlign;
        if (ekstra == null || ekstra.length < 18)
            throw new IOException("WMA Pro tanpa data tambahan "
                    + "WAVEFORMATEX yang lengkap");
        bitPerSampel = MesinDekodePcm.le16(ekstra, 0);
        int mask = MesinDekodePcm.le32(ekstra, 2);
        bendera = MesinDekodePcm.le16(ekstra, 14);
        if (bitPerSampel < 1 || bitPerSampel > 32)
            throw new IOException("WMA Pro bit per sampel "
                    + bitPerSampel + " tidak dikenal");
        // Bendera 0x40: bingkai berawalan panjangnya sendiri.
        // Tanpa awalan itu panjang bingkai tidak diketahui
        // dari kepala; batasnya hanya bit penutup sesudah
        // subbingkai (lihat dekodeBingkai) dan bit
        // bingkai-sebelumnya di kepala paket berikutnya;
        // reservoirnya di MesinWmaProPaket.
        awalanPanjang = (bendera & 0x40) != 0;
        kanal = mask != 0 ? Integer.bitCount(mask) : kanalWav;
        if (kanal < 1 || kanal > 8 || fs <= 0 || blockAlign <= 0)
            throw new IOException("Parameter WMA Pro tidak "
                    + "dikenal: " + fs + " Hz, " + kanal
                    + " kanal");
        log2UkuranBingkai = MesinWma.log2(blockAlign) + 4;
        if (log2UkuranBingkai > 25)
            throw new IOException("WMA Pro blockAlign terlalu "
                    + "besar");
        int bitBingkai = fs <= 16000 ? 9
                : fs <= 22050 ? 10
                : fs <= 48000 ? 11
                : fs <= 96000 ? 12 : 13;
        int tmpBendera = bendera & 0x6;
        if (tmpBendera == 0x2) bitBingkai++;
        else if (tmpBendera == 0x4) bitBingkai--;
        else if (tmpBendera == 0x6) bitBingkai -= 2;
        if (bitBingkai > 13)
            throw new IOException("WMA Pro ukuran blok 14-bit "
                    + "belum punya dekoder sendiri");
        sampelPerBingkai = 1 << bitBingkai;
        int log2MaksSub = (bendera & 0x38) >> 3;
        maksSubbingkai = 1 << log2MaksSub;
        bitPanjangMaks = maksSubbingkai == 16
                || maksSubbingkai == 4;
        bitPanjangSub = MesinWma.log2(log2MaksSub) + 1;
        jumlahUkuranBlok = log2MaksSub + 1;
        minSampelSub = sampelPerBingkai / maksSubbingkai;
        drc = (bendera & 0x80) != 0;
        if (maksSubbingkai > 32 || minSampelSub < 64)
            throw new IOException("WMA Pro subbingkai tidak "
                    + "dikenal");
        for (int c = 0; c < kanal; c++) {
            ch[c] = new Kanal();
            ch[c].keluar = new float[sampelPerBingkai * 3 + 16];
            ch[c].panjangBlokSebelum = sampelPerBingkai;
        }
        for (int i = 0; i < 8; i++) grup[i] = new Grup();
        if ((mask & 8) != 0) {
            kanalLfe = -1;
            for (int m = 1; m < 16; m <<= 1)
                if ((mask & m) != 0) kanalLfe++;
        }
        siapkanPita();
        for (int t = 0; t < 7; t++) petaHuff[t] = buatPeta(t);
    }

    private void siapkanPita() {
        for (int i = 0; i < jumlahUkuranBlok; i++) {
            int panjang = sampelPerBingkai >> i;
            int pita = 1;
            geserPita[i][0] = 0;
            for (int x = 0; x < 28
                    && geserPita[i][pita - 1] < panjang; x++) {
                int geser = (panjang * 2
                        * MesinWmaProTabel.FREQ_KRITIS[x]) / fs + 2;
                geser &= ~3;
                if (geser > geserPita[i][pita - 1])
                    geserPita[i][pita++] = geser;
                if (geser >= panjang) break;
            }
            geserPita[i][pita - 1] = panjang;
            jumlahPita[i] = pita - 1;
            int batas = (440 * panjang
                    + 3 * (fs >> 1) - 1) / fs;
            batasSubwoofer[i] = Math.max(4,
                    Math.min(panjang, batas));
        }
        for (int i = 0; i < jumlahUkuranBlok; i++)
            for (int b = 0; b < jumlahPita[i]; b++) {
                int geser = ((geserPita[i][b]
                        + geserPita[i][b + 1] - 1) << i) >> 1;
                for (int x = 0; x < jumlahUkuranBlok; x++) {
                    int v = 0;
                    while ((geserPita[x][v + 1] << x) < geser) v++;
                    geserSf[i][x][b] = v;
                }
            }
    }

    /** Peta Huffman kanonis menurut urutan tabel format. */
    private static Map<Integer, Integer> buatPeta(int tabel) {
        Map<Integer, Integer> peta = new HashMap<>();
        long akumulator = 0;
        int n = MesinWmaProTabel.H_JUMLAH[tabel];
        for (int i = 0; i < n; i++) {
            int panjang = MesinWmaProTabel.panjangKode(tabel, i);
            int kode = (int) (akumulator >> (32 - panjang));
            peta.put((panjang << 24) | kode,
                    MesinWmaProTabel.simbol(tabel, i)
                            + MesinWmaProTabel.H_GESER[tabel]);
            akumulator += 1L << (32 - panjang);
        }
        return peta;
    }

    int huffman(Bit br, int tabel) throws IOException {
        int kode = 0;
        for (int panjang = 1; panjang <= 24; panjang++) {
            kode = (kode << 1) | br.ambil(1);
            Integer v = petaHuff[tabel].get(
                    (panjang << 24) | kode);
            if (v != null) return v;
        }
        throw new IOException("Kode Huffman WMA Pro tabel "
                + tabel + " tidak dikenal");
    }

    // ===== Paket / reservoir =====

    /** Keluarkan sisa tumpang-tindih sesudah paket habis. */
    private void selesai() throws IOException {
        if (!awalanPanjang)
            MesinWmaProPaket.uraiAliranTanpaAwalan(this);
        if (keluarBingkai.isEmpty() && lewatiBingkai) return;
        float[] f = new float[sampelPerBingkai * kanal];
        for (int c = 0; c < kanal; c++)
            for (int i = 0; i < sampelPerBingkai / 2; i++)
                f[i * kanal + c] = ch[c].keluar[i];
        keluarBingkai.add(f);
    }

    // ===== Bingkai =====

    /** @return true bila masih ada bingkai berikutnya. */
    boolean dekodeBingkai() throws IOException {
        return dekodeBingkai(new Bit(bitBingkai, 0,
                panjangBitBingkai));
    }

    boolean dekodeBingkai(Bit br) throws IOException {
        int awalBingkai = br.p;
        int panjang = awalanPanjang
                ? br.ambil(log2UkuranBingkai) : 0;
        uraiUbin(br);
        if (kanal > 1 && br.ambil(1) != 0) {
            if (br.ambil(1) != 0) br.ambil(kanal * kanal * 4);
        }
        if (drc) br.ambil(8); // gain DRC tidak diterapkan
        if (br.ambil(1) != 0) {
            int bitPotong = MesinWma.log2(sampelPerBingkai * 2);
            if (br.ambil(1) != 0) potongAwal = br.ambil(bitPotong);
            if (br.ambil(1) != 0)
                potongAkhir = br.ambil(bitPotong);
        } else potongAwal = potongAkhir = 0;
        for (int c = 0; c < kanal; c++) {
            ch[c].sampelTerurai = 0;
            ch[c].subbingkaiKini = 0;
            ch[c].pakaiUlangSf = false;
        }
        boolean semua = false;
        while (!semua)
            semua = MesinWmaProSub.dekodeSubbingkai(this, br);
        keluarkanBingkai();
        if (awalanPanjang) {
            if (panjang != br.p - awalBingkai + 2)
                throw new IOException("Panjang bingkai WMA Pro "
                        + "tidak cocok: " + panjang + " lawan "
                        + (br.p - awalBingkai + 2));
            br.ambil(panjang - (br.p - awalBingkai) - 1);
        } else {
            // Bantalan bit nol diakhiri satu bit 1, lalu bit
            // penutup menyatakan masih ada bingkai berikutnya.
            while (br.sisa() > 0 && br.ambil(1) == 0) {
            }
        }
        return br.ambil(1) != 0;
    }

    private void keluarkanBingkai() {
        if (lewatiBingkai) {
            lewatiBingkai = false;
        } else {
            int awal = Math.min(potongAwal, sampelPerBingkai);
            int akhir = Math.min(potongAkhir,
                    sampelPerBingkai - awal);
            int n = sampelPerBingkai - awal - akhir;
            if (n > 0) {
                float[] f = new float[n * kanal];
                for (int c = 0; c < kanal; c++)
                    for (int i = 0; i < n; i++)
                        f[i * kanal + c] =
                                ch[c].keluar[awal + i];
                keluarBingkai.add(f);
            }
        }
        potongAwal = potongAkhir = 0;
        for (int c = 0; c < kanal; c++)
            System.arraycopy(ch[c].keluar, sampelPerBingkai,
                    ch[c].keluar, 0, sampelPerBingkai / 2);
    }

    /** Ubin: pembagian subbingkai tiap kanal. */
    private void uraiUbin(Bit br) throws IOException {
        int[] jumlahSampel = new int[8];
        boolean[] berisi = new boolean[8];
        int kanalUntukSub = kanal;
        int panjangKanalMin = 0;
        for (int c = 0; c < kanal; c++)
            ch[c].jumlahSubbingkai = 0;
        boolean tataTetap = maksSubbingkai == 1
                || br.ambil(1) != 0;
        do {
            for (int c = 0; c < kanal; c++) {
                if (jumlahSampel[c] == panjangKanalMin) {
                    berisi[c] = tataTetap || kanalUntukSub == 1
                            || panjangKanalMin
                                    == sampelPerBingkai
                                            - minSampelSub
                            || br.ambil(1) != 0;
                } else berisi[c] = false;
            }
            int panjangSub = uraiPanjangSub(br, panjangKanalMin);
            panjangKanalMin += panjangSub;
            for (int c = 0; c < kanal; c++) {
                if (berisi[c]) {
                    if (ch[c].jumlahSubbingkai >= 32)
                        throw new IOException("Subbingkai WMA "
                                + "Pro terlalu banyak");
                    ch[c].panjangSub[ch[c].jumlahSubbingkai++]
                            = panjangSub;
                    jumlahSampel[c] += panjangSub;
                    if (jumlahSampel[c] > sampelPerBingkai)
                        throw new IOException("Ubin WMA Pro "
                                + "meluap");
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

    private int uraiPanjangSub(Bit br, int geser)
            throws IOException {
        if (geser == sampelPerBingkai - minSampelSub)
            return minSampelSub;
        int geserBingkai = 0;
        if (bitPanjangMaks) {
            if (br.ambil(1) != 0)
                geserBingkai = 1 + br.ambil(bitPanjangSub - 1);
        } else geserBingkai = br.ambil(bitPanjangSub);
        int panjang = sampelPerBingkai >> geserBingkai;
        if (panjang < minSampelSub
                || panjang > sampelPerBingkai)
            throw new IOException("Panjang subbingkai WMA Pro "
                    + "rusak: " + panjang);
        return panjang;
    }
}
