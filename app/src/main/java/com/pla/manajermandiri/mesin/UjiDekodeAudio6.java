package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.Locale;

/**
 * Uji dekoder AAC sendiri: ADTS mono/stereo/jendela pendek/
 * laju rendah lawan RMS acuan ffmpeg, plus AAC di dalam Awa
 * MMF, OMA (ADTS dan unit mentah paket tetap), dan WAV.
 * Fixture ADTS hasil enkode ffmpeg ada di
 * UjiDekodeAudio6Fixture; wadah lain dirakit di sini dari
 * fixture yang sama.
 */
final class UjiDekodeAudio6 extends UjiMesin {
    private UjiDekodeAudio6() {}

    static void jalankan() throws Exception {
        ujiAdts();
        ujiWadah();
    }

    private static double rms(float[] pcm) {
        double s = 0;
        for (float v : pcm) s += (double) v * v;
        return Math.sqrt(s / Math.max(1, pcm.length));
    }

    private static double amplitudoNada(float[] pcm, int fs,
                                        double f) {
        double w = 2 * Math.PI * f / fs;
        double koef = 2 * Math.cos(w), s1 = 0, s2 = 0;
        int n = pcm.length / 2;
        for (int i = 0; i < n; i++) {
            double s = pcm[i * 2] + koef * s1 - s2;
            s2 = s1; s1 = s;
        }
        return Math.sqrt(Math.max(0,
                s1 * s1 + s2 * s2 - koef * s1 * s2))
                / Math.max(1, n) * 2;
    }

    private static void cekAac(String nama, MesinDekodePcm.Hasil h,
                               int fs, int kanal, double rmsAcuan,
                               double toleransi) {
        double r = rms(h.pcm);
        cek(h.fs == fs && h.kanalAsli == kanal
                && Math.abs(r - rmsAcuan) < toleransi,
                nama + " bunyi (" + h.format + ", fs " + h.fs
                        + ", kanal " + h.kanalAsli + ", RMS "
                        + String.format(Locale.US, "%.4f", r)
                        + " acuan ffmpeg "
                        + String.format(Locale.US, "%.4f", rmsAcuan)
                        + ")");
    }

    private static void ujiAdts() throws Exception {
        // RMS acuan: keluaran ffmpeg fixture utuh; potongan
        // 8 bingkai pertama RMS-nya dihitung dari dekode ffmpeg
        // potongan yang sama.
        MesinDekodePcm.Hasil mono = MesinDekodePcm.dekode(
                Base64.getDecoder().decode(
                        UjiDekodeAudio6Fixture.AAC_MONO22_B64), "aac");
        cekAac("AAC ADTS mono 22050", mono, 22050, 1, 0.30, 0.05);
        double a440 = amplitudoNada(mono.pcm, mono.fs, 440);
        cek(a440 > 0.2, "AAC mono amplitudo 440 Hz "
                + String.format(Locale.US, "%.4f", a440));

        MesinDekodePcm.Hasil stereo = MesinDekodePcm.dekode(
                Base64.getDecoder().decode(
                        UjiDekodeAudio6Fixture.AAC_STEREO44_B64),
                "adts");
        cekAac("AAC ADTS stereo 44100", stereo, 44100, 2,
                0.043, 0.02);

        MesinDekodePcm.Hasil klik = MesinDekodePcm.dekode(
                Base64.getDecoder().decode(
                        UjiDekodeAudio6Fixture.AAC_KLIK22_B64), "aac");
        cekAac("AAC jendela pendek klik 22050", klik, 22050, 1,
                0.20, 0.05);

        MesinDekodePcm.Hasil rendah = MesinDekodePcm.dekode(
                Base64.getDecoder().decode(
                        UjiDekodeAudio6Fixture.AAC_S8000_B64), "aac");
        cekAac("AAC stereo 8000", rendah, 8000, 2, 0.055, 0.02);

        cek(MesinDekodePcm.punyaDekoderSendiriEkstensi("aac")
                && MesinDekodePcm.punyaDekoderSendiriEkstensi("adts"),
                "AAC/ADTS tercatat punya dekoder sendiri");
    }

    private static void tulisBe32(ByteArrayOutputStream keluar,
                                  long v) {
        keluar.write((int) (v >> 24) & 0xFF);
        keluar.write((int) (v >> 16) & 0xFF);
        keluar.write((int) (v >> 8) & 0xFF);
        keluar.write((int) v & 0xFF);
    }

    private static void ujiWadah() throws Exception {
        byte[] adts = Base64.getDecoder().decode(
                UjiDekodeAudio6Fixture.AAC_STEREO44_B64);

        // MMF: MMMD + ATR (kepala 6) + Awa berisi ADTS.
        ByteArrayOutputStream mmf = new ByteArrayOutputStream();
        mmf.write(new byte[]{'M', 'M', 'M', 'D'});
        tulisBe32(mmf, 8 + 8 + 6 + 8 + adts.length);
        mmf.write(new byte[]{'A', 'T', 'R', ' '});
        tulisBe32(mmf, 6 + 8 + adts.length);
        mmf.write(new byte[]{0, 0, (byte) 0x84, 0, 0, 0});
        mmf.write(new byte[]{'A', 'w', 'a', 0});
        tulisBe32(mmf, adts.length);
        mmf.write(adts);
        MesinDekodePcm.Hasil hMmf = MesinDekodePcm.dekode(
                mmf.toByteArray(), "mmf");
        cekAac("AAC dalam Awa MMF", hMmf, 44100, 2, 0.043, 0.02);
        cek(MesinFormatAudio.bisaPutarIsi("lagu.mmf",
                mmf.toByteArray()),
                "MMF berisi AAC bisa diputar menurut isi");

        // OMA berisi ADTS.
        MesinDekodePcm.Hasil hOmaAdts = MesinDekodePcm.dekode(
                buatOma(2, 0, adts), "oma");
        cekAac("AAC ADTS dalam OMA", hOmaAdts, 44100, 2,
                0.043, 0.02);

        // OMA berisi unit mentah paket tetap 512 byte: unit AAC
        // stereo44 tanpa kepala ADTS, dipadatkan nol.
        ByteArrayOutputStream mentah = new ByteArrayOutputStream();
        int pos = 0;
        while (pos + 7 <= adts.length) {
            int panjang = ((adts[pos + 3] & 3) << 11)
                    | ((adts[pos + 4] & 0xFF) << 3)
                    | ((adts[pos + 5] >> 5) & 7);
            int kepala = (adts[pos + 1] & 1) != 0 ? 7 : 9;
            byte[] paket = new byte[512];
            System.arraycopy(adts, pos + kepala, paket, 0,
                    Math.min(panjang - kepala, 512));
            mentah.write(paket);
            pos += panjang;
        }
        int param = (1 << 13) | (2 << 10) | 64; // 44100, stereo,
        // paket 64*8 = 512 byte
        MesinDekodePcm.Hasil hOmaMentah = MesinDekodePcm.dekode(
                buatOma(2, param, mentah.toByteArray()), "oma");
        cekAac("AAC mentah paket tetap dalam OMA", hOmaMentah,
                44100, 2, 0.043, 0.02);
        cek(MesinFormatAudio.bisaPutarIsi("lagu.oma",
                buatOma(2, param, mentah.toByteArray())),
                "OMA berisi AAC bisa diputar menurut isi");

        // WAV tag AAC berisi ADTS.
        MesinDekodePcm.Hasil hWav = MesinDekodePcm.dekode(
                buatWavAac(adts), "wav");
        cekAac("AAC ADTS dalam WAV", hWav, 44100, 2, 0.043, 0.02);
    }

    private static byte[] buatOma(int idCodec, int param,
                                  byte[] data) throws Exception {
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        byte[] kepala = new byte[96];
        kepala[0] = 'E'; kepala[1] = 'A'; kepala[2] = '3';
        kepala[6] = (byte) 0xFF; kepala[7] = (byte) 0xFF;
        kepala[32] = (byte) idCodec;
        kepala[33] = (byte) (param >> 16);
        kepala[34] = (byte) (param >> 8);
        kepala[35] = (byte) param;
        keluar.write(kepala);
        keluar.write(data);
        return keluar.toByteArray();
    }

    private static byte[] buatWavAac(byte[] adts) throws Exception {
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        keluar.write(new byte[]{'R', 'I', 'F', 'F'});
        tulisLe32(keluar, 36 + adts.length);
        keluar.write(new byte[]{'W', 'A', 'V', 'E',
                'f', 'm', 't', ' '});
        tulisLe32(keluar, 16);
        tulisLe16(keluar, 0x00FF); // tag AAC
        tulisLe16(keluar, 2);      // kanal
        tulisLe32(keluar, 44100);  // laju
        tulisLe32(keluar, 16000);  // byte per detik
        tulisLe16(keluar, 1);      // block align
        tulisLe16(keluar, 16);     // bit
        keluar.write(new byte[]{'d', 'a', 't', 'a'});
        tulisLe32(keluar, adts.length);
        keluar.write(adts);
        return keluar.toByteArray();
    }

    private static void tulisLe16(ByteArrayOutputStream keluar,
                                  int v) {
        keluar.write(v & 0xFF);
        keluar.write((v >> 8) & 0xFF);
    }

    private static void tulisLe32(ByteArrayOutputStream keluar,
                                  long v) {
        keluar.write((int) v & 0xFF);
        keluar.write((int) (v >> 8) & 0xFF);
        keluar.write((int) (v >> 16) & 0xFF);
        keluar.write((int) (v >> 24) & 0xFF);
    }
}
