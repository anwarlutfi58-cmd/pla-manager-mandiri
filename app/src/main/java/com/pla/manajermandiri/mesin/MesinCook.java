package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dekoder Cook (RealAudio G2) tulisan sendiri: subpaket mono/
 * stereo/joint-stereo/multikanal dari extradata RM, byte
 * ter-XOR pola tetap, gain domain waktu, envelope kuantisasi
 * Huffman, kategorisasi bit, vektor SQVH, dither derau LFG,
 * decoupling joint-stereo, dan IMLT sine-window tumpang-tindih
 * dengan kompensasi gain. Dua bingkai pertama dibuang (belum
 * ada bunyi sah). Konstanta format di MesinCookTabel.
 */
final class MesinCook {
    private MesinCook() {}

    static final class Subpaket {
        int versi, subband, awalJs, bitJs, sampelPerKanal;
        int log2Vektor = 5, totalSubband, jumlahKanal = 1;
        boolean joint;
        int pembagiBit;
        int ukuran;
        final float[] sebelum1 = new float[1024];
        final float[] sebelum2 = new float[1024];
        int[] gain1Sekarang = new int[9];
        int[] gain1Sebelum = new int[9];
        int[] gain2Sekarang = new int[9];
        int[] gain2Sebelum = new int[9];
        Map<Integer, Integer> petaCoupling;
    }

    int kanal, fs, blockAlign, sampelPerKanal;
    private final List<Subpaket> subpaket = new ArrayList<>();
    final List<Map<Integer, Integer>> petaEnvelope =
            new ArrayList<>();
    final List<Map<Integer, Integer>> petaVektor =
            new ArrayList<>();
    private final int[] keadaanAcak = new int[64];
    private int indeksAcak;
    int jumlahVektor;
    MesinWma.Bit br;
    int bitPerSubpaket;
    private final float[] bufferMono = new float[2048];
    private final float[] buffer1 = new float[1024];
    private final float[] buffer2 = new float[1024];
    private final float[] buffer0 = new float[1060];
    private float[] jendela;
    private float[] tabelGain;

    static MesinDekodePcm.Hasil dekode(List<byte[]> paket,
            int kanal, int fs, int blockAlign, byte[] ekstra,
            String wadah) throws IOException {
        MesinCook c = new MesinCook();
        c.siapkan(kanal, fs, blockAlign, ekstra);
        List<float[]> keluar = new ArrayList<>();
        int dibuang = 0;
        for (byte[] pkt : paket) {
            if (pkt.length < blockAlign) continue;
            float[][] sampel = new float[kanal][c.sampelPerKanal];
            c.dekodeBingkai(pkt, sampel);
            if (dibuang < 2) { dibuang++; continue; }
            float[] antar = new float[c.sampelPerKanal * kanal];
            for (int i = 0; i < c.sampelPerKanal; i++)
                for (int ch = 0; ch < kanal; ch++)
                    antar[i * kanal + ch] = sampel[ch][i];
            keluar.add(antar);
        }
        if (keluar.isEmpty())
            throw new IOException(wadah + " Cook tanpa bingkai sah");
        int total = 0;
        for (float[] f : keluar) total += f.length;
        float[] antar = new float[total];
        int pos = 0;
        for (float[] f : keluar) {
            System.arraycopy(f, 0, antar, pos, f.length);
            pos += f.length;
        }
        return MesinDekodePcm.hasilStereo(antar, kanal, fs,
                wadah + " Cook (G2)", 0);
    }

    private void siapkan(int kanal, int fs, int blockAlign,
            byte[] ekstra) throws IOException {
        this.kanal = kanal;
        this.fs = fs;
        this.blockAlign = blockAlign;
        if (ekstra == null || ekstra.length < 8 || kanal <= 0
                || blockAlign <= 0)
            throw new IOException("Cook tanpa extradata yang perlu");
        siapkanAcak();
        int p = 0;
        while (p + 16 <= ekstra.length) {
            Subpaket s = new Subpaket();
            s.versi = MesinDekodePcm.be32(ekstra, p);
            int sampelPerBingkai = MesinDekodePcm.be16(ekstra, p + 4);
            s.subband = MesinDekodePcm.be16(ekstra, p + 6);
            s.awalJs = MesinDekodePcm.be16(ekstra, p + 12);
            s.bitJs = MesinDekodePcm.be16(ekstra, p + 14);
            p += 16;
            s.sampelPerKanal = sampelPerBingkai / kanal;
            s.totalSubband = s.subband;
            switch (s.versi) {
                case 0x1000001: // mono
                    break;
                case 0x1000002: // stereo
                    if (kanal != 1) {
                        s.pembagiBit = 1;
                        s.jumlahKanal = 2;
                    }
                    break;
                case 0x1000003: // joint stereo
                    if (ekstra.length >= 16) {
                        s.totalSubband = s.subband + s.awalJs;
                        s.joint = true;
                        s.jumlahKanal = 2;
                    }
                    if (s.sampelPerKanal > 256) s.log2Vektor = 6;
                    if (s.sampelPerKanal > 512) s.log2Vektor = 7;
                    break;
                case 0x2000000: { // multikanal
                    if (p + 4 > ekstra.length)
                        throw new IOException("Extradata Cook "
                                + "multikanal terpotong");
                    int mask = MesinDekodePcm.be32(ekstra, p);
                    p += 4;
                    if (Integer.bitCount(mask) > 1) {
                        s.totalSubband = s.subband + s.awalJs;
                        s.joint = true;
                        s.jumlahKanal = 2;
                        s.sampelPerKanal = sampelPerBingkai >> 1;
                        if (s.sampelPerKanal > 256) s.log2Vektor = 6;
                        if (s.sampelPerKanal > 512) s.log2Vektor = 7;
                    } else {
                        s.sampelPerKanal = sampelPerBingkai;
                    }
                    break;
                }
                default:
                    throw new IOException("Versi Cook tidak dikenal: "
                            + Integer.toHexString(s.versi));
            }
            if (s.totalSubband > 53 || s.subband > 50
                    || s.subband == 0 || s.awalJs >= 51)
                throw new IOException("Parameter Cook tidak sah");
            sampelPerKanal = subpaket.isEmpty()
                    ? s.sampelPerKanal : sampelPerKanal;
            subpaket.add(s);
        }
        if (sampelPerKanal != 256 && sampelPerKanal != 512
                && sampelPerKanal != 1024)
            throw new IOException("Cook dengan " + sampelPerKanal
                    + " sampel per kanal belum didukung");
        for (int i = 0; i < 13; i++)
            petaEnvelope.add(buatPeta(
                    MesinCookTabel.HITUNG_ENVELOPE[i],
                    MesinCookTabel.SIMBOL_ENVELOPE[i], -12));
        int[][] simbolVektor = {
                MesinCookTabel.SIMBOL_VEKTOR0,
                MesinCookTabel.SIMBOL_VEKTOR1,
                MesinCookTabel.SIMBOL_VEKTOR2,
                MesinCookTabel.SIMBOL_VEKTOR3,
                MesinCookTabel.SIMBOL_VEKTOR4,
                MesinCookTabel.SIMBOL_VEKTOR5,
                MesinCookTabel.SIMBOL_VEKTOR6};
        for (int i = 0; i < 7; i++)
            petaVektor.add(buatPeta(MesinCookTabel.HITUNG_VEKTOR[i],
                    simbolVektor[i], 0));
        int[][] simbolCoupling = {null, null,
                MesinCookTabel.SIMBOL_COUPLING2,
                MesinCookTabel.SIMBOL_COUPLING3,
                MesinCookTabel.SIMBOL_COUPLING4,
                MesinCookTabel.SIMBOL_COUPLING5,
                MesinCookTabel.SIMBOL_COUPLING6};
        for (Subpaket s : subpaket)
            if (s.joint)
                s.petaCoupling = buatPeta(
                        MesinCookTabel.HITUNG_COUPLING[s.bitJs - 2],
                        simbolCoupling[s.bitJs], 0);
        jendela = new float[sampelPerKanal];
        double skalaJendela = Math.sqrt(2.0 / sampelPerKanal);
        for (int i = 0; i < sampelPerKanal; i++)
            jendela[i] = (float) (Math.sin(Math.PI * (i + 0.5)
                    / (2.0 * sampelPerKanal)) * skalaJendela);
        tabelGain = new float[31];
        int faktorGain = sampelPerKanal / 8;
        for (int i = 0; i < 31; i++)
            tabelGain[i] = (float) Math.pow(
                    Math.pow(2, i - 15), 1.0 / faktorGain);
    }

    /** Peta Huffman kanonis dari hitungan per panjang bit. */
    private static Map<Integer, Integer> buatPeta(int[] hitung,
            int[] simbol, int offset) {
        Map<Integer, Integer> peta = new HashMap<>();
        long akumulator = 0;
        int indeks = 0;
        for (int panjang = 1; panjang <= 16; panjang++) {
            for (int i = 0; i < hitung[panjang - 1]; i++) {
                int kode = (int) (akumulator >> (32 - panjang));
                peta.put((panjang << 24) | kode,
                        simbol[indeks++] + offset);
                akumulator += 1L << (32 - panjang);
            }
        }
        return peta;
    }

    private void siapkanAcak() {
        try {
            MessageDigest md5 = MessageDigest.getInstance("MD5");
            for (int i = 8; i < 64; i += 4) {
                byte[] tmp = new byte[16];
                tmp[4] = (byte) i;
                byte[] h = md5.digest(tmp);
                for (int j = 0; j < 4; j++)
                    keadaanAcak[i + j] = MesinDekodePcm.le32(h, j * 4);
            }
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    int acakBerikut() {
        int a = keadaanAcak[(indeksAcak - 24) & 63]
                + keadaanAcak[(indeksAcak - 55) & 63];
        keadaanAcak[indeksAcak & 63] = a;
        indeksAcak++;
        return a;
    }

    private void dekodeBingkai(byte[] buf, float[][] keluar)
            throws IOException {
        subpaket.get(0).ukuran = blockAlign;
        for (int i = 1; i < subpaket.size(); i++) {
            subpaket.get(i).ukuran =
                    2 * (buf[blockAlign - subpaket.size() + i] & 0xFF);
            subpaket.get(0).ukuran -= subpaket.get(i).ukuran + 1;
            if (subpaket.get(0).ukuran < 0)
                throw new IOException("Ukuran subpaket Cook rusak");
        }
        int offset = 0, indeksKanal = 0;
        for (Subpaket s : subpaket) {
            bitPerSubpaket = (s.ukuran * 8) >> s.pembagiBit;
            dekodeSubpaket(s, buf, offset, keluar, indeksKanal);
            offset += s.ukuran;
            indeksKanal += s.jumlahKanal;
        }
    }

    private void dekodeSubpaket(Subpaket s, byte[] buf, int offset,
            float[][] keluar, int indeksKanal) throws IOException {
        Arrays.fill(buffer1, 0);
        bukaByteDanGain(s, buf, offset, true);
        if (s.joint) {
            dekodeJoint(s);
        } else {
            MesinCookMono.dekodeMono(this, s, buffer1);
            if (s.jumlahKanal == 2) {
                bukaByteDanGain(s, buf, offset + s.ukuran / 2, false);
                MesinCookMono.dekodeMono(this, s, buffer2);
            }
        }
        kompensasi(s, buffer1, true, s.sebelum1,
                keluar[indeksKanal]);
        if (s.jumlahKanal == 2)
            kompensasi(s, buffer2, s.joint, s.sebelum2,
                    keluar[indeksKanal + 1]);
    }

    private void bukaByteDanGain(Subpaket s, byte[] buf, int offset,
            boolean pertama) {
        int byteJumlah = bitPerSubpaket / 8;
        byte[] terbuka = new byte[byteJumlah + 8];
        int[] kunci = {0x37, 0xc5, 0x11, 0xf2};
        for (int i = 0; i < byteJumlah; i++)
            terbuka[i] = (byte) (buf[offset + i]
                    ^ kunci[(offset + i) & 3]);
        br = new MesinWma.Bit(terbuka, 0, bitPerSubpaket);
        int[] gain = pertama ? s.gain1Sekarang : s.gain2Sekarang;
        bacaGain(gain);
        if (pertama) {
            int[] tukar = s.gain1Sekarang;
            s.gain1Sekarang = s.gain1Sebelum;
            s.gain1Sebelum = tukar;
        } else {
            int[] tukar = s.gain2Sekarang;
            s.gain2Sekarang = s.gain2Sebelum;
            s.gain2Sebelum = tukar;
        }
    }

    private void bacaGain(int[] gaininfo) {
        int n = 0;
        while (br.ambil(1) != 0) n++; // unary: hitung satu
        int i = 0;
        while (n-- > 0) {
            int indeks = br.ambil(3);
            int gain = br.ambil(1) != 0 ? br.ambil(4) - 7 : -1;
            while (i <= indeks) gaininfo[i++] = gain;
        }
        while (i <= 8) gaininfo[i++] = 0;
    }

    private void dekodeJoint(Subpaket s) throws IOException {
        int[] tabelDecouple = new int[20];
        Arrays.fill(buffer0, 0);
        Arrays.fill(buffer1, 0);
        Arrays.fill(buffer2, 0);
        bacaDecouple(s, tabelDecouple);
        MesinCookMono.dekodeMono(this, s, buffer0);
        for (int i = 0; i < s.awalJs; i++) {
            for (int j = 0; j < 20; j++) {
                buffer1[i * 20 + j] = buffer0[i * 40 + j];
                buffer2[i * 20 + j] = buffer0[i * 40 + 20 + j];
            }
        }
        float[][] skalaCoupling = {null, null,
                MesinCookTabel.SKALA_COUPLING2,
                MesinCookTabel.SKALA_COUPLING3,
                MesinCookTabel.SKALA_COUPLING4,
                MesinCookTabel.SKALA_COUPLING5,
                MesinCookTabel.SKALA_COUPLING6};
        int idx = (1 << s.bitJs) - 1;
        for (int i = s.awalJs; i < s.subband; i++) {
            int cplTmp = MesinCookTabel.PITA_COUPLING[i];
            idx -= tabelDecouple[cplTmp];
            float[] skala = skalaCoupling[s.bitJs];
            float f1 = skala[tabelDecouple[cplTmp] + 1];
            float f2 = skala[idx];
            for (int j = 0; j < 20; j++) {
                int tmpIdx = (s.awalJs + i) * 20 + j;
                buffer1[20 * i + j] = f1 * buffer0[tmpIdx];
                buffer2[20 * i + j] = f2 * buffer0[tmpIdx];
            }
            idx = (1 << s.bitJs) - 1;
        }
    }

    private void bacaDecouple(Subpaket s, int[] tabel)
            throws IOException {
        int vlc = br.ambil(1);
        int awal = MesinCookTabel.PITA_COUPLING[s.awalJs];
        int akhir = MesinCookTabel.PITA_COUPLING[s.subband - 1];
        int panjang = akhir - awal + 1;
        if (awal > akhir) return;
        if (vlc != 0) {
            for (int i = 0; i < panjang; i++)
                tabel[awal + i] = huffman(s.petaCoupling);
        } else {
            for (int i = 0; i < panjang; i++) {
                int v = br.ambil(s.bitJs);
                if (v == (1 << s.bitJs) - 1)
                    throw new IOException("Nilai decouple Cook "
                            + "terlalu besar");
                tabel[awal + i] = v;
            }
        }
    }

    private void kompensasi(Subpaket s, float[] mlt, boolean pertama,
            float[] sebelum, float[] keluar) {
        float[] masukan = Arrays.copyOf(mlt, sampelPerKanal);
        float[] hasil = MesinAacSintesis.imdct(masukan);
        double skala = -sampelPerKanal / 65536.0;
        for (int i = 0; i < hasil.length; i++)
            bufferMono[i] = (float) (hasil[i] * skala);
        int[] gainSebelum = pertama ? s.gain1Sebelum : s.gain2Sebelum;
        int[] gainSekarang = pertama ? s.gain1Sekarang
                : s.gain2Sekarang;
        // gain1Sekarang/Sebelum sudah ditukar sesudah bacaGain:
        // "sebelum" di sini adalah gain bingkai ini untuk
        // jendela, "sekarang" gain bingkai lalu untuk profil.
        // (Penamaan mengikuti pertukaran di bukaByteDanGain.)
        double fc = Math.pow(2, gainSebelum[0]);
        for (int i = 0; i < sampelPerKanal; i++)
            bufferMono[sampelPerKanal + i] =
                    (float) (bufferMono[sampelPerKanal + i] * fc
                            * jendela[i]
                            - sebelum[i]
                            * jendela[sampelPerKanal - 1 - i]);
        int faktorGain = sampelPerKanal / 8;
        for (int i = 0; i < 8; i++) {
            if (gainSekarang[i] != 0 || gainSekarang[i + 1] != 0)
                interpolasi(bufferMono,
                        sampelPerKanal + faktorGain * i,
                        gainSekarang[i], gainSekarang[i + 1],
                        faktorGain);
        }
        System.arraycopy(bufferMono, 0, sebelum, 0, sampelPerKanal);
        for (int i = 0; i < sampelPerKanal; i++)
            keluar[i] = Math.max(-1f, Math.min(1f,
                    bufferMono[sampelPerKanal + i]));
    }

    private void interpolasi(float[] buffer, int awal, int gain,
            int gainBerikut, int faktorGain) {
        double fc1 = Math.pow(2, gain);
        if (gain == gainBerikut) {
            for (int i = 0; i < faktorGain; i++)
                buffer[awal + i] *= fc1;
        } else {
            double fc2 = tabelGain[15 + (gainBerikut - gain)];
            for (int i = 0; i < faktorGain; i++) {
                buffer[awal + i] *= fc1;
                fc1 *= fc2;
            }
        }
    }

    int huffman(Map<Integer, Integer> peta)
            throws IOException {
        int kode = 0;
        for (int panjang = 1; panjang <= 16; panjang++) {
            kode = (kode << 1) | br.ambil(1);
            Integer v = peta.get((panjang << 24) | kode);
            if (v != null) return v;
        }
        throw new IOException("Kode Huffman Cook tidak dikenal");
    }
}
