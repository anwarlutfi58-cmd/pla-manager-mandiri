package com.pla.manajermandiri.mesin;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Ekspor MIDI tulisan sendiri: berkas .mid sah (SMF format 0)
 * dari nada/melodi hasil edit. Sifatnya apa adanya: MIDI adalah
 * partitur, bukan gelombang suara. Yang ditulis hanya nada
 * dominan satu suara (monofonik) yang terdeteksi per jendela
 * 50 ms lewat autokorelasi FFT, dengan kecepatan dari kerasnya
 * suara. Akor, lirik, dan warna bunyi asli tidak ikut; pemain
 * MIDI akan membunyikannya dengan instrumen piano bawaan.
 */
public final class MesinMidi extends MesinEksporBantu {
    private MesinMidi() {}

    private static final int PPQ = 480;
    private static final int TIK_PER_DETIK = 960; // tempo 120 bpm

    /** FFT iteratif radix-2 di tempat. */
    private static void fft(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                double t = re[i]; re[i] = re[j]; re[j] = t;
                t = im[i]; im[i] = im[j]; im[j] = t;
            }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double sudut = -2 * Math.PI / len;
            double wr = Math.cos(sudut), wi = Math.sin(sudut);
            for (int i = 0; i < n; i += len) {
                double cr = 1, ci = 0;
                for (int j = 0; j < len / 2; j++) {
                    int a = i + j, b = i + j + len / 2;
                    double vr = re[b] * cr - im[b] * ci;
                    double vi = re[b] * ci + im[b] * cr;
                    re[b] = re[a] - vr; im[b] = im[a] - vi;
                    re[a] += vr; im[a] += vi;
                    double ncr = cr * wr - ci * wi;
                    ci = cr * wi + ci * wr;
                    cr = ncr;
                }
            }
        }
    }

    /** Nada dominan satu jendela: {midi atau -1, rms}. */
    private static double[] deteksi(float[] mono, int awal, int win, int fs) {
        int nfft = 1;
        while (nfft < win * 2) nfft <<= 1;
        double[] re = new double[nfft], im = new double[nfft];
        double energi = 0;
        for (int i = 0; i < win; i++) {
            double v = awal + i < mono.length ? mono[awal + i] : 0;
            double jendela = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (win - 1));
            re[i] = v * jendela;
            energi += v * v;
        }
        double rms = Math.sqrt(energi / win);
        if (rms < 0.01) return new double[]{-1, rms};
        fft(re, im);
        for (int i = 0; i < nfft; i++) {
            re[i] = re[i] * re[i] + im[i] * im[i];
            im[i] = 0;
        }
        // IFFT lewat FFT konjugat.
        for (int i = 1; i < nfft; i++) im[i] = -im[i];
        fft(re, im);
        int lagMin = Math.max(2, fs / 2000);
        int lagMax = Math.min(win - 2, fs / 50);
        int lagTerbaik = -1;
        double nilaiTerbaik = 0;
        for (int lag = lagMin; lag <= lagMax; lag++) {
            // Puncak lokal saja, supaya subharmonik tidak menang.
            if (re[lag] > re[lag - 1] && re[lag] >= re[lag + 1]
                    && re[lag] > nilaiTerbaik) {
                nilaiTerbaik = re[lag];
                lagTerbaik = lag;
            }
        }
        if (lagTerbaik < 0 || re[0] <= 0
                || nilaiTerbaik / re[0] < 0.35)
            return new double[]{-1, rms};
        // Puncak terpendek yang hampir sekuat puncak terbaik adalah
        // nada dasarnya; puncak yang lebih panjang adalah
        // subharmonik (misalnya campuran dua nada di peralihan).
        for (int lag = lagMin; lag < lagTerbaik; lag++) {
            if (re[lag] > re[lag - 1] && re[lag] >= re[lag + 1]
                    && re[lag] >= 0.85 * nilaiTerbaik) {
                lagTerbaik = lag;
                break;
            }
        }
        // Interpolasi parabola untuk lag pecahan.
        double a = re[lagTerbaik - 1], b = re[lagTerbaik],
                c = re[lagTerbaik + 1];
        double penyebut = a - 2 * b + c;
        double geser = penyebut < 0 ? 0.5 * (a - c) / penyebut : 0;
        geser = Math.max(-1, Math.min(1, geser));
        double frek = fs / (lagTerbaik + geser);
        double midi = 69 + 12 * Math.log(frek / 440.0) / Math.log(2);
        int nada = (int) Math.round(midi);
        if (nada < 24 || nada > 108) return new double[]{-1, rms};
        return new double[]{nada, rms};
    }

    private static void vlq(ByteArrayOutputStream o, long nilai) {
        long t = nilai & 0x7F;
        long sisa = nilai >> 7;
        while (sisa > 0) {
            t = (t << 8) | 0x80 | (sisa & 0x7F);
            sisa >>= 7;
        }
        while (true) {
            o.write((int) t & 0xFF);
            if ((t & 0x80) != 0) t >>= 8;
            else break;
        }
    }

    private static void meta(ByteArrayOutputStream o, long delta, int jenis,
                             byte[] isi) {
        vlq(o, delta);
        o.write(0xFF);
        o.write(jenis);
        vlq(o, isi.length);
        o.write(isi, 0, isi.length);
    }

    /** Enkode PCM stereo menjadi berkas .mid utuh. */
    public static byte[] enkode(float[] pcmStereo, int fs) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try { enkodeAliran(MesinSumberPcm.dariArray(pcmStereo), fs, o, null); }
        catch (IOException e) { throw new RuntimeException(e); }
        return o.toByteArray();
    }
    public static void enkodeAliran(MesinSumberPcm.Sumber pcmStereo, int fs,
            File tujuan, MesinSumberPcm.Kemajuan k) throws IOException {
        try (OutputStream o = new BufferedOutputStream(new FileOutputStream(tujuan), 65536)) {
            enkodeAliran(pcmStereo, fs, o, k);
        }
    }
    public static void enkodeAliran(MesinSumberPcm.Sumber pcmStereo, int fs,
            OutputStream hasil, MesinSumberPcm.Kemajuan kemajuan)
            throws IOException {
        periksa(pcmStereo, fs);
        long total = jumlahFrame(pcmStereo);
        int win = Math.max(256, fs / 20);       // 50 ms
        int hop = Math.max(128, win / 2);       // 25 ms
        List<int[]> jendela = new ArrayList<>(); // {nada, kecepatan}
        float[] bufStereo = new float[win * 2];
        float[] mono = new float[win];
        for (long awal = 0; awal < total; awal += hop) {
            int dapat = pcmStereo.baca(awal, bufStereo, win);
            java.util.Arrays.fill(mono, 0f);
            for (int i = 0; i < dapat; i++)
                mono[i] = 0.5f * (bufStereo[i * 2] + bufStereo[i * 2 + 1]);
            double[] d = deteksi(mono, 0, win, fs);
            if (kemajuan != null && total > 0)
                kemajuan.lapor((int) (Math.min(total, awal + hop) * 100 / total));
            int kecepatan = (int) Math.max(30,
                    Math.min(127, Math.round(30 + d[1] * 180)));
            jendela.add(new int[]{(int) d[0], kecepatan});
        }
        if (jendela.isEmpty()) jendela.add(new int[]{-1, 64});
        // Median 3 jendela untuk membuang lonjakan sesaat.
        int[] nada = new int[jendela.size()];
        for (int i = 0; i < nada.length; i++) {
            int a = jendela.get(Math.max(0, i - 1))[0];
            int b = jendela.get(i)[0];
            int c = jendela.get(Math.min(nada.length - 1, i + 1))[0];
            nada[i] = Math.max(Math.min(a, b),
                    Math.min(Math.max(a, b), c));
        }
        long tikPerHop = Math.max(1,
                Math.round((double) hop * TIK_PER_DETIK / fs));

        ByteArrayOutputStream trek = new ByteArrayOutputStream();
        meta(trek, 0, 0x03,
                "Melodi hasil edit".getBytes(StandardCharsets.US_ASCII));
        meta(trek, 0, 0x01, ("Nada dominan satu suara dari hasil edit; "
                + "bukan rekaman gelombang suara.")
                .getBytes(StandardCharsets.US_ASCII));
        meta(trek, 0, 0x51, new byte[]{0x07, (byte) 0xA1, 0x20}); // 500000 us
        vlq(trek, 0);
        trek.write(0xC0);           // program change kanal 0
        trek.write(0);              // piano akustik
        long delta = 0;
        int kini = -1;
        for (int i = 0; i < nada.length; i++) {
            if (nada[i] != kini) {
                if (kini >= 0) {
                    vlq(trek, delta);
                    trek.write(0x80);
                    trek.write(kini);
                    trek.write(0);
                    delta = 0;
                }
                kini = nada[i];
                if (kini >= 0) {
                    vlq(trek, delta);
                    trek.write(0x90);
                    trek.write(kini);
                    trek.write(jendela.get(i)[1]);
                    delta = 0;
                }
            }
            delta += tikPerHop;
        }
        if (kini >= 0) {
            vlq(trek, delta);
            trek.write(0x80);
            trek.write(kini);
            trek.write(0);
            delta = 0;
        }
        meta(trek, delta, 0x2F, new byte[0]);

        ByteArrayOutputStream o = new ByteArrayOutputStream();
        ascii(o, "MThd");
        be32(o, 6);
        be16(o, 0);                 // format 0
        be16(o, 1);                 // satu trek
        be16(o, PPQ);
        ascii(o, "MTrk");
        byte[] isiTrek = trek.toByteArray();
        be32(o, isiTrek.length);
        o.write(isiTrek, 0, isiTrek.length);
        hasil.write(o.toByteArray());
    }
}
