package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.List;

/**
 * Uji struktural enkoder ekspor tambahan (WavPack, TTA, ALAC,
 * MP2, MIDI). Bukti dekode ffmpeg dilakukan di luar CI; di sini
 * kepala berkas, ukuran frame/blok, dan nada MIDI diperiksa
 * agar regresi format tertangkap sebelum build.
 */
final class UjiEksporAudio extends UjiMesin {
    private UjiEksporAudio() {}

    private static boolean ascii(byte[] b, int pos, String s) {
        if (b.length < pos + s.length()) return false;
        for (int i = 0; i < s.length(); i++)
            if (b[pos + i] != (byte) s.charAt(i)) return false;
        return true;
    }

    private static boolean mengandung(byte[] b, String s) {
        for (int i = 0; i + s.length() <= b.length; i++)
            if (ascii(b, i, s)) return true;
        return false;
    }

    private static long le32(byte[] b, int pos) {
        long v = 0;
        for (int i = 3; i >= 0; i--) v = (v << 8) | (b[pos + i] & 0xFF);
        return v;
    }

    static void jalankan() {
        float[] nada = nada(fs, 440, 1, 0.5);

        byte[] wv = MesinWavpack.enkode(nada, fs, 16);
        cek(ascii(wv, 0, "wvpk") && le32(wv, 12) == fs
                        && le32(wv, 20) == 16384,
                "WavPack kepala blok dan jumlah sampel");
        byte[] wv24 = MesinWavpack.enkode(nada, fs, 24);
        cek(ascii(wv24, 0, "wvpk") && wv24.length > wv.length,
                "WavPack 24-bit terbentuk");

        byte[] tta = MesinTta.enkode(nada, fs, 16);
        cek(ascii(tta, 0, "TTA1") && tta.length > 1000,
                "TTA kepala TTA1 terbentuk");
        byte[] tta24 = MesinTta.enkode(nada, fs, 24);
        cek(ascii(tta24, 0, "TTA1") && tta24.length > tta.length,
                "TTA 24-bit terbentuk");

        byte[] alac = MesinAlac.enkode(nada, fs, 16);
        cek(ascii(alac, 4, "ftyp") && mengandung(alac, "alac")
                        && mengandung(alac, "mdat"),
                "ALAC wadah MP4 dan kotak alac");
        byte[] alac32 = MesinAlac.enkode(nada, fs, 32);
        cek(mengandung(alac32, "alac") && alac32.length > alac.length,
                "ALAC 32-bit terbentuk");

        byte[] mp2 = MesinMp2.enkode(nada, fs, 128);
        int hdr = ((mp2[0] & 0xFF) << 24) | ((mp2[1] & 0xFF) << 16)
                | ((mp2[2] & 0xFF) << 8) | (mp2[3] & 0xFF);
        cek((hdr >>> 21) == 0x7FF && ((hdr >> 17) & 3) == 2
                        && ((hdr >> 12) & 15) == 8
                        && ((hdr >> 10) & 3) == 0,
                "MP2 kepala MPEG-1 Layer II 128 kbps 44100 Hz");
        int frame = 144 * 128000 / fs;
        cek(mp2.length >= frame * 38 && mp2.length <= (frame + 1) * 39,
                "MP2 ukuran frame sesuai bitrate");

        byte[] ac3 = MesinAc3Ekspor.enkode(nada, fs, 640);
        cek((ac3[0] & 0xFF) == 0x0B && (ac3[1] & 0xFF) == 0x77
                        && ac3.length % (1393 * 2) == 0,
                "AC-3 syncword dan ukuran frame 640 kbps");

        // Melodi 440, 660, senyap, 330 Hz masing-masing 0,5 detik.
        float[] melodi = new float[fs * 2 * 2];
        double[] frek = {440, 660, 0, 330};
        for (int seg = 0; seg < 4; seg++)
            for (int i = 0; i < fs / 2; i++) {
                float v = frek[seg] == 0 ? 0
                        : (float) (0.5 * Math.sin(
                                2 * Math.PI * frek[seg] * i / fs));
                int pos = (seg * fs / 2 + i) * 2;
                melodi[pos] = v;
                melodi[pos + 1] = v;
            }
        byte[] mid = MesinMidi.enkode(melodi, fs);
        cek(ascii(mid, 0, "MThd") && ascii(mid, 14, "MTrk"),
                "MIDI kepala SMF dan trek");
        List<Integer> nadaOn = new ArrayList<>();
        int nadaOff = 0;
        for (int i = 0; i + 2 < mid.length; i++) {
            if (mid[i] == (byte) 0x90 && mid[i + 2] != 0)
                nadaOn.add(mid[i + 1] & 0xFF);
            if (mid[i] == (byte) 0x80) nadaOff++;
        }
        cek(nadaOn.equals(java.util.Arrays.asList(69, 76, 64)),
                "MIDI nada melodi 69, 76, 64 terdeteksi: " + nadaOn);
        cek(nadaOff >= nadaOn.size(), "MIDI note-off berpasangan");
        cek(mid[mid.length - 3] == (byte) 0xFF
                        && mid[mid.length - 2] == 0x2F
                        && mid[mid.length - 1] == 0,
                "MIDI meta akhir trek");

        byte[] wma = MesinWmaEkspor.enkode(nada, fs, 128);
        cek((wma[0] & 0xFF) == 0x30 && (wma[1] & 0xFF) == 0x26
                        && (wma[2] & 0xFF) == 0xB2 && (wma[3] & 0xFF) == 0x75
                        && le32(wma, 16) == 248,
                "WMA kepala ASF dan ukuran kepala");
        // Tag WMA2 0x161 di WAVEFORMATEX (offset 30+104+78).
        int tagWma = (wma[212] & 0xFF) | ((wma[213] & 0xFF) << 8);
        cek(tagWma == 0x161 && le32(wma, 216) == fs,
                "WMA tag 0x161 dan laju sampel");
        cek((wma.length - 248 - 50) % (743 + 30) == 0,
                "WMA paket ASF kelipatan blockAlign+30");
        // 48k memakai tabel Huffman 1 (koreksi entri 2026-12-19;
        // sebelumnya dekoder ffmpeg membuang frame).
        byte[] wma48 = MesinWmaEkspor.enkode(nada, fs, 48);
        cek((wma48.length - 248 - 50) % (278 + 30) == 0,
                "WMA 48k paket ASF kelipatan blockAlign+30");
        cek(MesinWmaHuffman.kode(1, 1, 5) == (360 << 5 | 9)
                        && MesinWmaHuffman.kode(1, 5, 2) == (467 << 5 | 9),
                "WMA tabel1 entri koreksi run/level");
        // Daun dalam hasil penjelajahan pohon berpenanda unik.
        cek(MesinWmaHuffman.kode(2, 0, 59) == (927164 << 5 | 21)
                        && MesinWmaHuffman.kode(2, 37, 5)
                                == (424640 << 5 | 19)
                        && (MesinWmaHuffman.kode(1, 0, 44) & 31) == 13
                        && (MesinWmaHuffman.kode(0, 0, 22) & 31) > 12,
                "WMA daun Huffman dalam tabel0/1/2");

        byte[] ape = MesinApe.enkode(nada, fs, 16);
        cek(ascii(ape, 0, "MAC ")
                        && ((ape[4] & 0xFF) | ((ape[5] & 0xFF) << 8)) == 3980
                        && le32(ape, 8) == 52 && le32(ape, 12) == 24,
                "APE deskriptor MAC versi 3980");
        cek(le32(ape, 52 + 4) == 8192 && le32(ape, 52 + 20) == fs,
                "APE blok per bingkai dan laju sampel");
        byte[] ape24 = MesinApe.enkode(nada, fs, 24);
        cek(ascii(ape24, 0, "MAC ") && ape24.length > ape.length,
                "APE 24-bit terbentuk");

        byte[] mpc = MesinMpc.enkode(nada, fs, 192);
        cek(ascii(mpc, 0, "MP+") && (mpc[3] & 0xFF) == 7,
                "MPC penanda MP+ SV7");
        cek(mpc.length > 1000 && mpc.length < fs * 2,
                "MPC ukuran masuk akal untuk 192 kbps: " + mpc.length);

        byte[] dts = MesinDts.enkode(nada, fs, 768);
        cek((dts[0] & 0xFF) == 0x7F && (dts[1] & 0xFF) == 0xFE
                        && (dts[2] & 0xFF) == 0x80 && (dts[3] & 0xFF) == 0x01,
                "DTS syncword 7FFE8001");
        int byteFrame = (int) Math.round(768000.0 * 512 / fs / 8);
        // 86 frame penuh + frame terakhir pendek setengahnya.
        cek(dts.length == 86 * byteFrame + byteFrame / 2,
                "DTS frame terakhir pendek 768 kbps");
        // SEL Huffman di bawah maksimum: kode q0 ABITS2 SEL0
        // adalah 1 bit nol (probe dekoder ffmpeg).
        cek(MesinDtsHuffman.kode(2, 0, 0) == (0 << 5 | 1)
                        && MesinDtsHuffman.kode(2, 0, 1) == (2 << 5 | 2)
                        && MesinDtsHuffman.kode(2, 0, -1) == (6 << 5 | 3),
                "DTS SEL Huffman ABITS2 SEL0 q -1/0/1");
    }
}
