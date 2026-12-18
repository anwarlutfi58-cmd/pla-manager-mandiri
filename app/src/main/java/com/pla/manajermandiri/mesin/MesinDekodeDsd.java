package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Dekoder DSD tulisan sendiri: DSF (Sony) dan DFF (Philips DSDIFF).
 * Aliran 1-bit pada laju MHz diturunkan menjadi PCM dengan saringan
 * lolos-rendah FIR jendela-sinc rancangan sendiri lalu desimasi,
 * sehingga derau kuantisasi ultrasonik modulator sigma-delta
 * dibuang dan nada dengar tersisa pada amplitudo aslinya.
 * DST (DSD terkompresi di dalam DFF) didekode MesinDst lalu
 * didesimasi dengan jalan yang sama.
 */
final class MesinDekodeDsd {
    private MesinDekodeDsd() {}

    static MesinDekodePcm.Hasil dekode(byte[] b) throws IOException {
        if (MesinDekodePcm.teks(b, 0, "DSD ")) return dekodeDsf(b);
        if (MesinDekodePcm.teks(b, 0, "FRM8")) return dekodeDff(b);
        throw new IOException("Bukan berkas DSD (DSF/DFF)");
    }

    // ===== DSF =====
    // Kepala: chunk "DSD " (ukuran, total, penunjuk metadata),
    // chunk "fmt " (versi, id format 0=mentah, tipe kanal, jumlah
    // kanal, laju sampel, bit per sampel=1, jumlah sampel, ukuran
    // blok per kanal), chunk "data" berisi blok-blok per kanal
    // bergantian; bit di dalam byte urutan-terendah-dulu.

    private static MesinDekodePcm.Hasil dekodeDsf(byte[] b)
            throws IOException {
        int kanal = 0, fs = 0, blokPerKanal = 4096;
        long sampel = 0;
        int dataMulai = -1;
        long dataPanjang = 0;
        int pos = 0;
        while (pos + 12 <= b.length) {
            String id = MesinDekodePcm.ascii(b, pos, 4);
            long len = MesinDekodePcm.le64(b, pos + 4);
            int isi = pos + 12;
            if (len < 12) break;
            if (id.equals("fmt ") && isi + 40 <= b.length) {
                int idFormat = MesinDekodePcm.le32(b, isi + 4);
                if (idFormat != 0)
                    throw new IOException("DSF format " + idFormat
                            + " bukan DSD mentah, belum bisa didekode");
                kanal = MesinDekodePcm.le32(b, isi + 12);
                fs = MesinDekodePcm.le32(b, isi + 16);
                sampel = MesinDekodePcm.le64(b, isi + 24);
                blokPerKanal = MesinDekodePcm.le32(b, isi + 32);
            } else if (id.equals("data")) {
                dataMulai = isi;
                dataPanjang = Math.min(len - 12, b.length - isi);
                break;
            }
            long berikut = (long) pos + len;
            if (berikut <= pos || berikut > b.length) break;
            pos = (int) berikut;
        }
        if (kanal <= 0 || fs <= 0 || dataMulai < 0)
            throw new IOException("DSF tidak lengkap (fmt/data hilang)");
        if (blokPerKanal <= 0) blokPerKanal = 4096;
        // Susun bit per kanal dari blok-blok bergantian.
        long bytePerKanal = sampel > 0 ? (sampel + 7) / 8
                : dataPanjang / kanal;
        byte[][] perKanal = new byte[kanal][(int) Math.min(bytePerKanal,
                Integer.MAX_VALUE - 8)];
        int[] tulis = new int[kanal];
        long p = dataMulai;
        long akhir = dataMulai + dataPanjang;
        while (p < akhir) {
            for (int c = 0; c < kanal && p < akhir; c++) {
                int ambil = (int) Math.min(blokPerKanal, akhir - p);
                ambil = Math.min(ambil, perKanal[c].length - tulis[c]);
                if (ambil > 0) {
                    System.arraycopy(b, (int) p, perKanal[c], tulis[c],
                            ambil);
                    tulis[c] += ambil;
                }
                p += blokPerKanal;
            }
        }
        return desimasi(perKanal, tulis, kanal, fs, true, "DSF DSD");
    }

    // ===== DFF (DSDIFF) =====
    // Chunk besar-endian: FRM8/DSD, PROP (SND: FS, CHNL, CMPR),
    // lalu chunk "DSD " berisi byte kanal selang-seling, bit
    // urutan-tertinggi-dulu, atau chunk "DST " berisi subchunk
    // FRTE/DSTF (bingkai DST) bila CMPR "DST ".

    private static MesinDekodePcm.Hasil dekodeDff(byte[] b)
            throws IOException {
        if (!MesinDekodePcm.teks(b, 12, "DSD"))
            throw new IOException("Bukan berkas DFF (FRM8 bukan DSD)");
        int kanal = 0, fs = 0;
        String kompresi = "DSD ";
        int dataMulai = -1;
        long dataPanjang = 0;
        java.util.List<byte[]> bingkaiDst = new java.util.ArrayList<>();
        int pos = 16;
        while (pos + 12 <= b.length) {
            String id = MesinDekodePcm.ascii(b, pos, 4);
            long len = MesinDekodePcm.be64(b, pos + 4);
            int isi = pos + 12;
            if (len < 0) break;
            if (id.equals("PROP") && MesinDekodePcm.teks(b, isi, "SND")) {
                int q = isi + 4;
                long akhirProp = Math.min(b.length, isi + len);
                while (q + 12 <= akhirProp) {
                    String sub = MesinDekodePcm.ascii(b, q, 4);
                    long subLen = MesinDekodePcm.be64(b, q + 4);
                    int subIsi = q + 12;
                    if (sub.equals("FS  ") && subIsi + 4 <= b.length)
                        fs = MesinDekodePcm.be32(b, subIsi);
                    else if (sub.equals("CHNL") && subIsi + 2 <= b.length)
                        kanal = MesinDekodePcm.be16(b, subIsi);
                    else if (sub.equals("CMPR") && subIsi + 4 <= b.length)
                        kompresi = MesinDekodePcm.ascii(b, subIsi, 4);
                    long berikut = (long) q + 12 + subLen + (subLen & 1);
                    if (berikut <= q || berikut > akhirProp) break;
                    q = (int) berikut;
                }
            } else if (id.equals("DSD ")) {
                dataMulai = isi;
                dataPanjang = Math.min(len, b.length - isi);
                break;
            } else if (id.equals("DST ")) {
                // Subchunk FRTE (jumlah bingkai), DSTF (bingkai
                // DST), DSTI (tabel indeks, dilewati).
                int q = isi;
                long akhirDst = Math.min(b.length, isi + len);
                while (q + 12 <= akhirDst) {
                    String sub = MesinDekodePcm.ascii(b, q, 4);
                    long subLen = MesinDekodePcm.be64(b, q + 4);
                    if (subLen < 0 || q + 12 + subLen > b.length)
                        break;
                    if (sub.equals("DSTF"))
                        bingkaiDst.add(java.util.Arrays.copyOfRange(
                                b, q + 12, (int) (q + 12 + subLen)));
                    long berikut = (long) q + 12 + subLen
                            + (subLen & 1);
                    if (berikut <= q || berikut > akhirDst) break;
                    q = (int) berikut;
                }
                break;
            }
            long berikut = (long) isi + len + (len & 1);
            if (berikut <= pos || berikut > b.length) break;
            pos = (int) berikut;
        }
        if (kanal <= 0 || fs <= 0
                || (dataMulai < 0 && bingkaiDst.isEmpty()))
            throw new IOException("DFF tidak lengkap (PROP/data hilang)");
        if (!bingkaiDst.isEmpty() || kompresi.startsWith("DST")) {
            if (bingkaiDst.isEmpty())
                throw new IOException("DFF berisi DST tetapi "
                        + "bingkai DSTF-nya tidak ditemukan");
            byte[][] perKanal = null;
            int[] tulis = new int[kanal];
            for (byte[] bingkai : bingkaiDst) {
                byte[][] hasil = MesinDst.dekodeBingkai(
                        bingkai, kanal, fs);
                if (perKanal == null) {
                    perKanal = new byte[kanal][hasil[0].length
                            * bingkaiDst.size()];
                }
                for (int c = 0; c < kanal; c++) {
                    System.arraycopy(hasil[c], 0, perKanal[c],
                            tulis[c], hasil[c].length);
                    tulis[c] += hasil[c].length;
                }
            }
            return desimasi(perKanal, tulis, kanal, fs, false,
                    "DFF DST");
        }
        long bytePerKanal = dataPanjang / kanal;
        byte[][] perKanal = new byte[kanal][(int) bytePerKanal];
        int[] tulis = new int[kanal];
        for (long i = 0; i < bytePerKanal; i++)
            for (int c = 0; c < kanal; c++) {
                perKanal[c][tulis[c]++] =
                        b[(int) (dataMulai + i * kanal + c)];
            }
        return desimasi(perKanal, tulis, kanal, fs, false, "DFF DSD");
    }

    // ===== Desimasi 1-bit -> PCM =====

    /**
     * Saringan FIR lolos-rendah (sinc berjendela Hann, potong
     * 0,45 x laju keluar) diterapkan pada aliran bit +-1 lalu
     * diambil tiap faktor sampel. Faktor dipilih supaya laju
     * keluar 44100..176400 Hz (DSD64 -> 44100).
     */
    private static MesinDekodePcm.Hasil desimasi(byte[][] perKanal,
            int[] byteTulis, int kanal, int fsDsd, boolean lsbDulu,
            String nama) {
        int faktor = 1;
        while (fsDsd / (faktor * 2) >= 44100) faktor *= 2;
        int fsKeluar = fsDsd / faktor;
        int tap = faktor * 16 + 1;
        double[] koef = new double[tap];
        double potong = 0.45 / faktor; // siklus per sampel DSD
        double jumlah = 0;
        for (int i = 0; i < tap; i++) {
            double x = i - (tap - 1) / 2.0;
            double sinc = x == 0 ? 2 * potong
                    : Math.sin(2 * Math.PI * potong * x) / (Math.PI * x);
            double jendela = 0.5 - 0.5 * Math.cos(
                    2 * Math.PI * i / (tap - 1));
            koef[i] = sinc * jendela;
            jumlah += koef[i];
        }
        for (int i = 0; i < tap; i++) koef[i] /= jumlah;
        long bitPerKanal = (long) byteTulis[0] * 8;
        int frame = (int) (bitPerKanal / faktor);
        float[] antar = new float[frame * kanal];
        for (int c = 0; c < kanal; c++) {
            byte[] data = perKanal[c];
            int bitTotal = byteTulis[c] * 8;
            for (int f = 0; f < frame; f++) {
                long tengah = (long) f * faktor + faktor / 2;
                double acc = 0;
                for (int t = 0; t < tap; t++) {
                    long idx = tengah + t - (tap - 1) / 2;
                    if (idx < 0 || idx >= bitTotal) continue;
                    int byteKe = (int) (idx >> 3);
                    int bitKe = lsbDulu ? (int) (idx & 7)
                            : 7 - (int) (idx & 7);
                    acc += koef[t] * (((data[byteKe] >> bitKe) & 1) != 0
                            ? 1.0 : -1.0);
                }
                antar[f * kanal + c] = MesinDekodePcm.jepit((float) acc);
            }
        }
        return MesinDekodePcm.hasilStereo(antar, kanal, fsKeluar,
                nama + " " + (fsDsd / 44100) + "x -> PCM " + fsKeluar
                        + " Hz", 0);
    }
}
