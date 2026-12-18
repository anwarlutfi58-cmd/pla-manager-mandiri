package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Dekoder MMF (Yamaha SMAF) tulisan sendiri: chunk ATR berisi
 * gelombang di chunk Awa (ADPCM Yamaha, PCM, MP3, AAC,
 * atau TwinVQ menurut Wave Type-nya), dan urutan nada
 * FM/MA di chunk MTR dirender MesinDekodeMmfFm menjadi PCM
 * supaya bisa diputar+diedit.
 *
 * ADPCM Yamaha: nibble rendah dulu, selisih
 * ((2*magnitudo+1)*langkah)>>3 bertanda bit 3, langkah awal 127,
 * adaptasi x230/307/409/512/614 per 256 menurut magnitudo,
 * langkah dijepit 127..24576, prediktor dijepit 16-bit.
 */
final class MesinDekodeMmf {
    private MesinDekodeMmf() {}

    private static final int[] LAJU = {4000, 8000, 11025, 22050, 44100};
    private static final int[] SKALA = {230, 230, 230, 230, 307, 409, 512, 614};

    static MesinDekodePcm.Hasil dekode(byte[] b) throws IOException {
        if (!MesinDekodePcm.teks(b, 0, "MMMD"))
            throw new IOException("Bukan berkas MMF (SMAF)");
        int fs = 0, kanal = 1, formatGelombang = 1, bitDasar = 4;
        List<int[]> gelombang = new ArrayList<>(); // {mulai, panjang}
        boolean adaUrutanNada = false;
        int pos = 8;
        int akhir = b.length;
        while (pos + 8 <= akhir) {
            String id = MesinDekodePcm.ascii(b, pos, 4);
            long len = MesinDekodePcm.be32u(b, pos + 4);
            int isi = pos + 8;
            if (len > b.length) break;
            if (id.startsWith("ATR") && isi + 6 <= b.length) {
                int bendera = b[isi + 2] & 0xFF;
                kanal = (bendera & 0x80) != 0 ? 2 : 1;
                formatGelombang = (bendera >> 4) & 7;
                bitDasar = new int[]{4, 8, 12, 16}[
                        (b[isi + 3] >> 5) & 3];
                int kodeLaju = bendera & 0x07;
                fs = kodeLaju < LAJU.length ? LAJU[kodeLaju] : 44100;
                // Subchunk di dalam ATR sesudah kepala 6 byte.
                int q = isi + 6;
                long akhirAtr = Math.min(b.length, isi + len);
                while (q + 8 <= akhirAtr) {
                    String sub = MesinDekodePcm.ascii(b, q, 3);
                    long subLen = MesinDekodePcm.be32u(b, q + 4);
                    if (sub.equals("Awa"))
                        gelombang.add(new int[]{q + 8,
                                (int) Math.min(subLen,
                                        b.length - (q + 8))});
                    long berikut = (long) q + 8 + subLen;
                    if (berikut <= q || berikut > akhirAtr) break;
                    q = (int) berikut;
                }
            } else if (id.startsWith("MTR")) {
                adaUrutanNada = true;
            }
            long berikut = (long) isi + len;
            if (berikut <= pos || berikut > akhir) break;
            pos = (int) berikut;
        }
        if (gelombang.isEmpty()) {
            MesinDekodePcm.Hasil fm = MesinDekodeMmfFm.render(b);
            if (fm != null) return fm;
            if (adaUrutanNada)
                throw new IOException("MMF ini urutan nada FM/MA "
                        + "tanpa nada yang bisa dirender sendiri");
            throw new IOException("MMF tanpa gelombang Awa yang bisa "
                    + "didekode");
        }
        if (fs <= 0) fs = 44100;
        // Gelombang pertama adalah trek PCM utama; Awa berikutnya
        // adalah gelombang lain untuk urutan nada, bukan lanjutan.
        int[] g = gelombang.get(0);
        byte[] isiGelombang = java.util.Arrays.copyOfRange(
                b, g[0], g[0] + g[1]);
        boolean kepalaMp3 = MesinDekodePcm.teks(isiGelombang, 0, "ID3")
                || isiGelombang.length >= 2
                && (isiGelombang[0] & 0xFF) == 0xFF
                && (isiGelombang[1] & 0xE6) == 0xE2;
        boolean kepalaAac = isiGelombang.length >= 2
                && (isiGelombang[0] & 0xFF) == 0xFF
                && (isiGelombang[1] & 0xF6) == 0xF0;
        if (formatGelombang == 3 || kepalaMp3)
            return MesinDekodeMp3.dekode(isiGelombang, "MMF");
        if (kepalaAac)
            return MesinAac.dekodeAdts(isiGelombang, "MMF Awa");
        if (formatGelombang == 2)
            return dekodeTwinVq(isiGelombang, kanal, fs);
        if (formatGelombang == 0) {
            float[] antar = MesinDekodePcmSampel.bacaPcm(isiGelombang, 0,
                    isiGelombang.length, kanal, bitDasar, true, false);
            return MesinDekodePcm.hasilStereo(antar, kanal, fs,
                    "MMF PCM " + bitDasar + "-bit", 0);
        }
        float[] antar = dekodeAdpcmYamaha(b, g[0], g[1], kanal);
        return MesinDekodePcm.hasilStereo(antar, kanal, fs,
                "MMF ADPCM Yamaha", 0);
    }

    /**
     * TwinVQ di Awa: kepala ATR hanya memberi kanal dan
     * laju sampel, bitrate tidak ditulis. Mode TwinVQ
     * yang cocok laju sampelnya dicoba satu-satu; mode
     * yang benar membagi Awa menjadi bingkai utuh dan
     * semua tipe jendelanya sah (0..8), lalu didekode
     * MesinTwinVq yang sama dengan VQF.
     */
    private static MesinDekodePcm.Hasil dekodeTwinVq(
            byte[] isi, int kanal, int fs) throws IOException {
        int isampf = fs == 44100 ? 44 : fs == 22050 ? 22
                : fs == 11025 ? 11 : fs == 8000 ? 8 : 0;
        // Dua putaran: Awa habis dibagi bingkai dulu, baru
        // yang menyisakan potongan bingkai terakhir.
        for (int putaran = 0; putaran < 2 && isampf != 0;
                putaran++)
            for (int[] moda : MesinTwinVqMode.MODA) {
                if (moda[0] != isampf) continue;
                int kbps = moda[1] * kanal;
                int bitBingkai = kbps * 1000 * moda[2] / fs;
                if (bitBingkai <= 0 || (putaran == 0
                        && isi.length * 8 % bitBingkai != 0))
                    continue;
                int jml = isi.length * 8 / bitBingkai;
                if (jml < 3) continue;
                boolean sah = true;
                for (int f = 0; f < jml && sah; f++) {
                    int p = f * bitBingkai;
                    int tipe = 0;
                    for (int i = 0; i < 4; i++)
                        tipe = (tipe << 1) | ((isi[(p + i) / 8]
                                >> (7 - (p + i) % 8)) & 1);
                    sah = tipe <= 8;
                }
                if (!sah) continue;
                try {
                    MesinDekodePcm.Hasil h = MesinTwinVq.dekode(
                            isi, 0, kanal, kbps, isampf);
                    h.format = "MMF TwinVQ " + kbps + " kbps";
                    return h;
                } catch (IOException e) {
                    // Mode ini bukan yang benar; coba berikutnya.
                }
            }
        throw new IOException("MMF TwinVQ " + fs + " Hz, "
                + kanal + " kanal, " + isi.length
                + " byte gelombang tidak cocok mode TwinVQ "
                + "yang dikenal aplikasi ini");
    }

    /** Nibble rendah dulu; stereo selang-seling per nibble. */
    static float[] dekodeAdpcmYamaha(byte[] b, int mulai, int panjang,
                                     int kanal) {
        int sampel = panjang * 2;
        float[] out = new float[sampel];
        int[] langkah = new int[kanal];
        int[] prediktor = new int[kanal];
        for (int c = 0; c < kanal; c++) langkah[c] = 127;
        for (int i = 0; i < sampel; i++) {
            int by = b[mulai + i / 2] & 0xFF;
            int nibble = (i % 2 == 0) ? by & 0xF : by >> 4;
            int c = kanal == 2 ? i % 2 : 0;
            int selisih = ((2 * (nibble & 7) + 1) * langkah[c]) >> 3;
            int nilai = prediktor[c]
                    + ((nibble & 8) != 0 ? -selisih : selisih);
            nilai = Math.max(-32768, Math.min(32767, nilai));
            prediktor[c] = nilai;
            langkah[c] = Math.max(127, Math.min(24576,
                    langkah[c] * SKALA[nibble & 7] >> 8));
            out[i] = nilai / 32768f;
        }
        return out;
    }
}
