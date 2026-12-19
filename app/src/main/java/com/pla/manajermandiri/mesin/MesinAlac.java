package com.pla.manajermandiri.mesin;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Enkoder ALAC (Apple Lossless) tulisan sendiri dari nol, dalam
 * wadah MPEG-4 (.alac, isi sama dengan .m4a ALAC). Setiap paket
 * 4096 sampel memakai elemen CPE terkompresi sungguhan:
 * dekorelasi antar-kanal (mandiri atau tengah/selisih dipilih
 * per paket menurut ukuran terkecil), prediktor dinamis orde
 * tinggi berkoefisien adaptif (orde 1/2/4/8/16/24 dipilih per
 * kanal menurut panjang entropi persis, lihat
 * MesinAlacPrediktor), lalu entropi Golomb adaptif baku ALAC
 * (parameter k dari riwayat, kode escape 9 satu + nilai mentah,
 * dan run nol saat riwayat runtuh). Untuk 24/32-bit byte rendah
 * disimpan apa adanya (32-bit: bytesShifted 1 atau 2 dipilih
 * per paket menurut ukuran terkecil, termasuk dekorelasi
 * tengah/selisih bila bytesShifted 2) dan bagian atasnya yang
 * diramalkan. Paket yang hasil kompresinya tidak lebih kecil
 * dari escape memakai escapeFlag. Lossless persis
 * (16/24/32-bit).
 */
public final class MesinAlac extends MesinEksporBantu {
    private MesinAlac() {}

    static final int FRAME = 4096;

    private static byte[] kotak(String jenis, byte[] isi) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        be32(o, isi.length + 8);
        ascii(o, jenis);
        o.write(isi, 0, isi.length);
        return o.toByteArray();
    }

    private static byte[] gabung(byte[]... bagian) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] b : bagian) o.write(b, 0, b.length);
        return o.toByteArray();
    }

    private static byte[] kotakPenuh(String jenis, int versi, int flags,
                                     byte[] isi) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(versi);
        o.write((flags >> 16) & 0xFF);
        o.write((flags >> 8) & 0xFF);
        o.write(flags & 0xFF);
        o.write(isi, 0, isi.length);
        return kotak(jenis, o.toByteArray());
    }

    /** Satu paket ALAC terkompresi, atau escape bila lebih kecil. */
    private static byte[] paket(MesinSumberPcm.Sumber pcm, long awal, int n, int bit) {
        long[][] lr = new long[2][n];
        for (int i = 0; i < n; i++) {
            lr[0][i] = kuantisasi(sampel(pcm, (awal + i) * 2), bit);
            lr[1][i] = kuantisasi(sampel(pcm, (awal + i) * 2 + 1), bit);
        }
        // Dekorelasi pada bagian atas sampel; byte rendah L/R
        // disimpan apa adanya. Cara 0 mandiri, cara 1
        // tengah/selisih (mixBits 2 mixRes 2). bytesShifted
        // 32-bit dipilih per paket menurut ukuran sungguhan.
        int geserTerbaik = bit == 16 ? 0 : 1;
        int bpsTerbaik = bit - geserTerbaik * 8;
        int caraTerbaik = 0;
        int[][] koefTerbaik = {{128}, {128}};
        long[][] resTerbaik = null;
        long bitTerbaik = Long.MAX_VALUE;
        // Geser 2 hanya 32-bit: pada 24-bit dekoder ffmpeg
        // menolak sebagian paket (terbukti uji dekode).
        int[] calonGeser = bit == 32 ? new int[]{1, 2}
                : new int[]{bit == 16 ? 0 : 1};
        for (int geser : calonGeser) {
            int bps = bit - geser * 8;
            long[][][] calonUv = new long[2][2][n];
            for (int i = 0; i < n; i++) {
                long atasL = lr[0][i] >> (geser * 8);
                long atasR = lr[1][i] >> (geser * 8);
                calonUv[0][0][i] = atasL;
                calonUv[0][1][i] = atasR;
                long v = atasL - atasR;
                calonUv[1][1][i] = v;
                calonUv[1][0][i] = atasR + (v >> 1);
            }
            // 32-bit geser 1: tengah/selisih membuat bps dekoder
            // 33 yang tidak didukung ffmpeg, jadi mandiri saja;
            // geser 2 bagian atasnya 16-bit sehingga aman.
            int maksCara = bit == 32 && geser == 1 ? 1 : 2;
            for (int cara = 0; cara < maksCara; cara++) {
                long totalBit = (long) geser * 8 * 2 * n;
                int[][] koef = new int[2][];
                long[][] res = new long[2][];
                for (int ch = 0; ch < 2; ch++) {
                    MesinAlacPrediktor.Hasil h =
                            MesinAlacPrediktor.pilih(
                                    calonUv[cara][ch], bps);
                    koef[ch] = h.koef;
                    res[ch] = h.residual;
                    totalBit += h.bit;
                }
                if (totalBit < bitTerbaik) {
                    bitTerbaik = totalBit;
                    geserTerbaik = geser;
                    bpsTerbaik = bps;
                    caraTerbaik = cara;
                    koefTerbaik = koef;
                    resTerbaik = res;
                }
            }
        }
        int geser = geserTerbaik;
        int bps = bpsTerbaik;
        byte[] escape = paketEscape(lr, n, bit);
        // Kepala CPE + dua kepala prediktor + END sekitar 96 bit.
        // Escape 32-bit juga bps 33 di dekoder ffmpeg, jadi
        // untuk 32-bit paket terkompresi selalu dipakai.
        if (bit != 32 && (bitTerbaik + 96 + 7) / 8 >= escape.length)
            return escape;
        BitMsb w = new BitMsb();
        w.tulis(1, 3);              // CPE
        w.tulis(0, 4);              // tag elemen
        w.tulis(0, 12);             // tak terpakai, wajib 0
        w.tulis(n < FRAME ? 1 : 0, 1); // partialFrame
        w.tulis(geser, 2);          // bytesShifted
        w.tulis(0, 1);              // escapeFlag: terkompresi
        if (n < FRAME) w.tulis(n, 32);
        if (caraTerbaik == 0) {
            w.tulis(0, 8);          // mixBits
            w.tulis(0, 8);          // mixRes
        } else {
            w.tulis(2, 8);          // mixBits
            w.tulis(2, 8);          // mixRes
        }
        for (int ch = 0; ch < 2; ch++) {
            w.tulis(0, 4);          // jenis prediktor
            w.tulis(7, 4);          // quantFactor
            w.tulis(4, 3);          // riceModifier
            w.tulis(koefTerbaik[ch].length, 5); // koefisien aktif
            for (int c : koefTerbaik[ch])
                w.tulis(c & 0xFFFF, 16);
        }
        if (geser > 0)
            for (int i = 0; i < n; i++)
                for (int ch = 0; ch < 2; ch++)
                    w.tulis(lr[ch][i] & ((1L << (geser * 8)) - 1),
                            geser * 8);
        for (int ch = 0; ch < 2; ch++)
            MesinAlacPrediktor.entropi(w, resTerbaik[ch], bps);
        w.tulis(7, 3);              // END
        return w.selesai();
    }

    /** Paket escape: sampel apa adanya, untuk frame tak termampat. */
    private static byte[] paketEscape(long[][] lr, int n, int bit) {
        BitMsb w = new BitMsb();
        w.tulis(1, 3);
        w.tulis(0, 4);
        w.tulis(0, 12);
        w.tulis(n < FRAME ? 1 : 0, 1);
        w.tulis(0, 2);
        w.tulis(1, 1);              // escapeFlag
        if (n < FRAME) w.tulis(n, 32);
        long topeng = (1L << bit) - 1;
        for (int i = 0; i < n; i++) {
            w.tulis(lr[0][i] & topeng, bit);
            w.tulis(lr[1][i] & topeng, bit);
        }
        w.tulis(7, 3);              // END
        return w.selesai();
    }

    /** Enkode PCM stereo menjadi berkas ALAC (MPEG-4) utuh. */
    public static byte[] enkode(float[] pcmStereo, int fs, int bit) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try { enkodeAliran(MesinSumberPcm.dariArray(pcmStereo), fs, bit, o, null); }
        catch (IOException e) { throw new RuntimeException(e); }
        return o.toByteArray();
    }
    public static void enkodeAliran(MesinSumberPcm.Sumber pcmStereo, int fs,
            int bit, File tujuan, MesinSumberPcm.Kemajuan k) throws IOException {
        try (OutputStream o = new BufferedOutputStream(new FileOutputStream(tujuan), 65536)) {
            enkodeAliran(pcmStereo, fs, bit, o, k);
        }
    }
    public static void enkodeAliran(MesinSumberPcm.Sumber pcmStereo, int fs,
            int bit, OutputStream hasil, MesinSumberPcm.Kemajuan kemajuan)
            throws IOException {
        periksa(pcmStereo, fs);
        if (bit != 16 && bit != 24 && bit != 32)
            throw new IllegalArgumentException(
                    "ALAC hanya 16/24/32-bit, bukan " + bit);
        long total = Math.max(1, jumlahFrame(pcmStereo));
        // Paket ditulis ke berkas sementara; yang tinggal di RAM
        // hanya daftar ukuran paket (kecil).
        File sementara = File.createTempFile("alac-paket", ".tmp");
        List<Integer> ukuranPaket = new ArrayList<>();
        int maksPaket = 0;
        long totalByte = 0;
        try {
        try (OutputStream po = new BufferedOutputStream(
                new FileOutputStream(sementara), 65536)) {
            for (long awal = 0; awal < total; awal += FRAME) {
                int n = (int) Math.min(FRAME, total - awal);
                byte[] p = paket(pcmStereo, awal, n, bit);
                po.write(p, 0, p.length);
                ukuranPaket.add(p.length);
                maksPaket = Math.max(maksPaket, p.length);
                totalByte += p.length;
                if (kemajuan != null)
                    kemajuan.lapor((int) ((awal + n) * 100 / total));
            }
        }
        int jumlahPaket = ukuranPaket.size();
        long durasi = total; // skala waktu media = laju sampel

        // ftyp
        ByteArrayOutputStream ftypIsi = new ByteArrayOutputStream();
        ascii(ftypIsi, "M4A ");
        be32(ftypIsi, 0);
        ascii(ftypIsi, "M4A ");
        ascii(ftypIsi, "mp42");
        ascii(ftypIsi, "isom");
        byte[] ftyp = kotak("ftyp", ftypIsi.toByteArray());

        // mdat sesudah ftyp: offset datanya diketahui sebelum moov.
        long offsetData = ftyp.length + 8L;

        // Cookie ALAC (ALACSpecificConfig 24 byte).
        ByteArrayOutputStream cookie = new ByteArrayOutputStream();
        be32(cookie, FRAME);        // frameLength
        cookie.write(0);            // compatibleVersion
        cookie.write(bit);          // bitDepth
        cookie.write(40);           // pb
        cookie.write(10);           // mb
        cookie.write(14);           // kb
        cookie.write(2);            // numChannels
        be16(cookie, 255);          // maxRun
        be32(cookie, maksPaket);    // maxFrameBytes
        long avgBitrate = total > 0 ? totalByte * 8L * fs / total : 0;
        be32(cookie, avgBitrate);
        be32(cookie, fs);
        byte[] kotakAlac = kotakPenuh("alac", 0, 0, cookie.toByteArray());

        // Entri sampel 'alac' di stsd.
        ByteArrayOutputStream entri = new ByteArrayOutputStream();
        entri.write(new byte[6], 0, 6); // cadangan
        be16(entri, 1);             // indeks referensi data
        be16(entri, 0);             // versi
        be16(entri, 0);             // revisi
        be32(entri, 0);             // vendor
        be16(entri, 2);             // kanal
        be16(entri, bit);           // ukuran sampel
        be16(entri, 0);             // compression ID
        be16(entri, 0);             // ukuran paket
        be32(entri, (long) fs << 16); // laju 16.16
        entri.write(kotakAlac, 0, kotakAlac.length);
        byte[] entriKotak = kotak("alac", entri.toByteArray());

        ByteArrayOutputStream stsdIsi = new ByteArrayOutputStream();
        be32(stsdIsi, 1);
        stsdIsi.write(entriKotak, 0, entriKotak.length);
        byte[] stsd = kotakPenuh("stsd", 0, 0, stsdIsi.toByteArray());

        // stts: paket penuh FRAME, paket terakhir sisanya.
        ByteArrayOutputStream sttsIsi = new ByteArrayOutputStream();
        long sisa = total - (long) (jumlahPaket - 1) * FRAME;
        if (sisa == FRAME) {
            be32(sttsIsi, 1);
            be32(sttsIsi, jumlahPaket);
            be32(sttsIsi, FRAME);
        } else {
            be32(sttsIsi, jumlahPaket > 1 ? 2 : 1);
            if (jumlahPaket > 1) {
                be32(sttsIsi, jumlahPaket - 1);
                be32(sttsIsi, FRAME);
            }
            be32(sttsIsi, 1);
            be32(sttsIsi, sisa);
        }
        byte[] stts = kotakPenuh("stts", 0, 0, sttsIsi.toByteArray());

        ByteArrayOutputStream stscIsi = new ByteArrayOutputStream();
        be32(stscIsi, 1);
        be32(stscIsi, 1);           // chunk pertama
        be32(stscIsi, jumlahPaket); // sampel per chunk
        be32(stscIsi, 1);           // deskripsi
        byte[] stsc = kotakPenuh("stsc", 0, 0, stscIsi.toByteArray());

        ByteArrayOutputStream stszIsi = new ByteArrayOutputStream();
        be32(stszIsi, 0);           // ukuran tidak tetap
        be32(stszIsi, jumlahPaket);
        for (int u : ukuranPaket) be32(stszIsi, u);
        byte[] stsz = kotakPenuh("stsz", 0, 0, stszIsi.toByteArray());

        ByteArrayOutputStream stcoIsi = new ByteArrayOutputStream();
        be32(stcoIsi, 1);
        be32(stcoIsi, offsetData);
        byte[] stco = kotakPenuh("stco", 0, 0, stcoIsi.toByteArray());

        byte[] stbl = kotak("stbl", gabung(stsd, stts, stsc, stsz, stco));

        ByteArrayOutputStream urlIsi = new ByteArrayOutputStream();
        byte[] url = kotakPenuh("url ", 0, 1, urlIsi.toByteArray());
        ByteArrayOutputStream drefIsi = new ByteArrayOutputStream();
        be32(drefIsi, 1);
        drefIsi.write(url, 0, url.length);
        byte[] dinf = kotak("dinf",
                kotakPenuh("dref", 0, 0, drefIsi.toByteArray()));
        ByteArrayOutputStream smhdIsi = new ByteArrayOutputStream();
        be16(smhdIsi, 0);           // balance
        be16(smhdIsi, 0);
        byte[] smhd = kotakPenuh("smhd", 0, 0, smhdIsi.toByteArray());
        byte[] minf = kotak("minf", gabung(smhd, dinf, stbl));

        ByteArrayOutputStream mdhdIsi = new ByteArrayOutputStream();
        be32(mdhdIsi, 0);           // dibuat
        be32(mdhdIsi, 0);           // diubah
        be32(mdhdIsi, fs);          // skala waktu
        be32(mdhdIsi, durasi);
        be16(mdhdIsi, 0x55C4);      // bahasa und
        be16(mdhdIsi, 0);
        byte[] mdhd = kotakPenuh("mdhd", 0, 0, mdhdIsi.toByteArray());

        ByteArrayOutputStream hdlrIsi = new ByteArrayOutputStream();
        be32(hdlrIsi, 0);
        ascii(hdlrIsi, "soun");
        be32(hdlrIsi, 0); be32(hdlrIsi, 0); be32(hdlrIsi, 0);
        ascii(hdlrIsi, "PLA ALAC\0");
        byte[] hdlr = kotakPenuh("hdlr", 0, 0, hdlrIsi.toByteArray());
        byte[] mdia = kotak("mdia", gabung(mdhd, hdlr, minf));

        ByteArrayOutputStream tkhdIsi = new ByteArrayOutputStream();
        be32(tkhdIsi, 0); be32(tkhdIsi, 0);
        be32(tkhdIsi, 1);           // id trek
        be32(tkhdIsi, 0);
        be32(tkhdIsi, (long) durasi * 1000 / fs); // durasi skala film
        be32(tkhdIsi, 0); be32(tkhdIsi, 0);
        be16(tkhdIsi, 0);           // layer
        be16(tkhdIsi, 0);           // alternate group
        be16(tkhdIsi, 0x0100);      // volume 1.0
        be16(tkhdIsi, 0);
        int[] matriks = {0x00010000, 0, 0, 0, 0x00010000, 0, 0, 0, 0x40000000};
        for (int m : matriks) be32(tkhdIsi, m);
        be32(tkhdIsi, 0);           // lebar
        be32(tkhdIsi, 0);           // tinggi
        byte[] tkhd = kotakPenuh("tkhd", 0, 7, tkhdIsi.toByteArray());
        byte[] trak = kotak("trak", gabung(tkhd, mdia));

        ByteArrayOutputStream mvhdIsi = new ByteArrayOutputStream();
        be32(mvhdIsi, 0); be32(mvhdIsi, 0);
        be32(mvhdIsi, 1000);        // skala waktu film
        be32(mvhdIsi, (long) durasi * 1000 / fs);
        be32(mvhdIsi, 0x00010000);  // rate 1.0
        be16(mvhdIsi, 0x0100);      // volume
        be16(mvhdIsi, 0);
        be32(mvhdIsi, 0); be32(mvhdIsi, 0);
        for (int m : matriks) be32(mvhdIsi, m);
        for (int i = 0; i < 6; i++) be32(mvhdIsi, 0);
        be32(mvhdIsi, 2);           // id trek berikutnya
        byte[] mvhd = kotakPenuh("mvhd", 0, 0, mvhdIsi.toByteArray());
        byte[] moov = kotak("moov", gabung(mvhd, trak));

        hasil.write(ftyp, 0, ftyp.length);
        ByteArrayOutputStream kepalaMdat = new ByteArrayOutputStream();
        be32(kepalaMdat, totalByte + 8);
        ascii(kepalaMdat, "mdat");
        hasil.write(kepalaMdat.toByteArray());
        try (java.io.InputStream in = new java.io.BufferedInputStream(
                new FileInputStream(sementara), 65536)) {
            byte[] salin = new byte[65536]; int n;
            while ((n = in.read(salin)) > 0) hasil.write(salin, 0, n);
        }
        hasil.write(moov, 0, moov.length);
        } finally {
            if (sementara.exists() && !sementara.delete())
                sementara.deleteOnExit();
        }
    }
}
