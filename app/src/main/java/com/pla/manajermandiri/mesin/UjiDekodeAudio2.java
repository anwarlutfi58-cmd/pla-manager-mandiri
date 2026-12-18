package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;

/**
 * Uji dekode audio gelombang 2: GSM mentah + WAV GSM, MMF, DSD
 * DSF/DFF, tracker MOD/XM/IT/S3M, PCM mentah, MQA inti FLAC, VOC
 * ADPCM, dan pesan jujur wadah yang codec-nya belum didekode
 * (WMA/RealAudio/QCP/EVRC/VQF/DVF/MSV + DRM).
 * Fixture GSM/MMF dibuat ffmpeg di VM (nada 440 Hz); tracker,
 * DSD, dan VOC dibuat sendiri di UjiDekodeAudio2Fixture.
 * Dijalankan UjiMesin.main.
 */
final class UjiDekodeAudio2 extends UjiMesin {
    private UjiDekodeAudio2() {}

    static void jalankan() throws Exception {
        ujiDaftarFormat();
        ujiGsmMmf();
        ujiDsd();
        ujiTracker();
        ujiPcmMqaVoc();
        ujiWadahBelumDekode();
        UjiDekodeAudio3.jalankan();
        UjiDekodeAudio4.jalankan();
        UjiDekodeAudio5.jalankan();
        UjiDekodeAudio6.jalankan();
        UjiDekodeAudio7.jalankan();
        UjiDekodeAudio8.jalankan();
        UjiDekodeAudio9.jalankan();
        UjiDekodeAudio10.jalankan();
        UjiDekodeAudio11.jalankan();
        UjiDekodeAudio12.jalankan();
        UjiDekodeAudio13.jalankan();
        UjiDekodeAudio14.jalankan();
        UjiDekodeAudio15.jalankan();
        UjiDekodeAudio16.jalankan();
        UjiDekodeAudio17.jalankan();
        UjiDekodeAudio18.jalankan();
        UjiDekodeAudio19.jalankan();
        UjiDekodeAudio20.jalankan();
    }

    private static double rms(float[] pcm) {
        double s = 0;
        for (float v : pcm) s += (double) v * v;
        return Math.sqrt(s / Math.max(1, pcm.length));
    }

    /** Amplitudo nada f (Goertzel) pada kanal kiri. */
    private static double amplitudoNada(float[] pcm, int fs, double f) {
        double w = 2 * Math.PI * f / fs;
        double koef = 2 * Math.cos(w), s1 = 0, s2 = 0;
        int n = pcm.length / 2;
        for (int i = 0; i < n; i++) {
            double s = pcm[i * 2] + koef * s1 - s2;
            s2 = s1; s1 = s;
        }
        return Math.sqrt(Math.max(0, s1 * s1 + s2 * s2 - koef * s1 * s2))
                / Math.max(1, n) * 2;
    }

    private static void cekNada440(String nama, MesinDekodePcm.Hasil h,
                                   double rmsMin) {
        double a440 = amplitudoNada(h.pcm, h.fs, 440);
        double a880 = amplitudoNada(h.pcm, h.fs, 880);
        cek(h.pcm.length > h.fs / 4 && rms(h.pcm) > rmsMin
                && a440 > a880 * 3,
                nama + " bunyi nada 440 (" + h.format + ", fs " + h.fs
                        + ", frame " + h.pcm.length / 2 + ", RMS "
                        + String.format(Locale.US, "%.4f", rms(h.pcm))
                        + ", 440=" + String.format(Locale.US, "%.4f", a440)
                        + " 880=" + String.format(Locale.US, "%.4f", a880)
                        + ")");
    }

    private static void ujiDaftarFormat() {
        for (String ext : new String[]{"gsm", "mmf", "dsf", "dff",
                "mod", "xm", "it", "s3m", "pcm", "raw", "mqa", "spx",
                "evrc", "vqf"})
            cek(MesinFormatAudio.bisaPutar("lagu." + ext)
                    && MesinFormatAudio.bisaEdit("lagu." + ext),
                    ext.toUpperCase() + " bisa diputar+diedit");
        for (String ext : new String[]{"wma", "ra", "qcp",
                "oma", "aa3", "dvf", "msv"})
            cek(MesinFormatAudio.dikenali("lagu." + ext)
                    && !MesinFormatAudio.bisaPutar("lagu." + ext),
                    ext.toUpperCase()
                            + " dikenali, tidak diklaim bisa diputar");
    }

    private static void ujiGsmMmf() throws Exception {
        MesinDekodePcm.Hasil gsm = MesinDekodePcm.dekode(
                Base64.getDecoder().decode(GSM_B64), "gsm");
        cek(gsm.fs == 8000 && gsm.pcm.length / 2 == 4000,
                "GSM mentah 0,5 dtk = 4000 frame 8000 Hz");
        cekNada440("GSM mentah", gsm, 0.03);
        MesinDekodePcm.Hasil wavGsm = MesinDekodePcm.dekode(
                Base64.getDecoder().decode(WAV_GSM_B64), "wav");
        cek(wavGsm.fs == 8000 && wavGsm.format.contains("GSM"),
                "WAV GSM 6.10 dikenali: " + wavGsm.format);
        cekNada440("WAV GSM 6.10", wavGsm, 0.03);
        // Dua pengemasan GSM yang sama harus menghasilkan PCM sama.
        double beda = 0;
        int n = Math.min(gsm.pcm.length, wavGsm.pcm.length);
        for (int i = 0; i < n; i++)
            beda = Math.max(beda, Math.abs(gsm.pcm[i] - wavGsm.pcm[i]));
        cek(beda < 1e-6, "GSM mentah = WAV GSM persis, beda maks " + beda);
        cekNada440("MMF mono", MesinDekodePcm.dekode(
                Base64.getDecoder().decode(MMF_B64), "mmf"), 0.03);
        MesinDekodePcm.Hasil mmfSt = MesinDekodePcm.dekode(
                Base64.getDecoder().decode(MMF_ST_B64), "mmf");
        cek(mmfSt.kanalAsli == 2, "MMF stereo 2 kanal");
        cekNada440("MMF stereo", mmfSt, 0.02);
    }

    private static void ujiDsd() throws Exception {
        for (String ext : new String[]{"dsf", "dff"}) {
            MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(
                    UjiDekodeAudio2Fixture.buatDsd(ext.equals("dsf")),
                    ext);
            cek(h.fs == 44100 && Math.abs(h.pcm.length / 2 - 11025) < 100,
                    ext.toUpperCase() + " DSD64 -> 44100 Hz 0,25 dtk");
            cekNada440(ext.toUpperCase(), h, 0.2);
            double a = amplitudoNada(h.pcm, h.fs, 440);
            cek(Math.abs(a - 0.5) < 0.05,
                    ext.toUpperCase() + " amplitudo 440 dekat 0,5: " + a);
        }
    }

    private static void ujiTracker() throws Exception {
        for (String ext : new String[]{"mod", "s3m", "xm", "it"}) {
            byte[] berkas = UjiDekodeAudio2Fixture.buatTracker(ext);
            String dariKepala = MesinFormatAudio.kenaliDariKepala(
                    java.util.Arrays.copyOf(berkas,
                            Math.min(berkas.length, 2048)));
            cek(dariKepala.equals(ext),
                    "kepala " + ext.toUpperCase() + " dikenali: "
                            + dariKepala);
            MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(berkas, ext);
            cek(h.fs == 44100 && h.pcm.length / 2 > 44100 * 7,
                    ext.toUpperCase() + " render 64 baris: "
                            + h.pcm.length / 2 + " frame");
            if (ext.equals("mod")) {
                // Laju Amiga periode 428 = 8287 Hz, nada sampel
                // 440@8363 terdengar 436 Hz.
                double a436 = amplitudoNada(h.pcm, h.fs, 436);
                cek(rms(h.pcm) > 0.05 && a436 > 0.05,
                        "Tracker MOD bunyi nada 436 (laju Amiga), RMS "
                                + rms(h.pcm) + ", 436=" + a436);
            } else {
                cekNada440("Tracker " + ext.toUpperCase(), h, 0.05);
            }
        }
    }

    private static void ujiPcmMqaVoc() throws Exception {
        // PCM mentah: nada 440 stereo s16le 44100.
        ByteArrayOutputStream pcm = new ByteArrayOutputStream();
        for (int i = 0; i < 22050; i++) {
            short v = (short) (12000 * Math.sin(
                    2 * Math.PI * 440 * i / 44100));
            pcm.write(v & 0xFF); pcm.write((v >> 8) & 0xFF);
            pcm.write(v & 0xFF); pcm.write((v >> 8) & 0xFF);
        }
        cekNada440("PCM mentah", MesinDekodePcm.dekode(
                pcm.toByteArray(), "pcm"), 0.1);
        // MQA: inti FLAC dari encoder FLAC sendiri.
        byte[] flac = MesinFlac.enkodeFlac(a440, fs, 16);
        MesinDekodePcm.Hasil mqa = MesinDekodePcm.dekode(flac, "mqa");
        cek(mqa.format.contains("MQA") && mqa.fs == fs,
                "MQA inti FLAC: " + mqa.format);
        cekNada440("MQA", mqa, 0.1);
        cek(Math.abs(rms(mqa.pcm) - rms(a440)) < 0.01,
                "MQA inti FLAC RMS sama asal: " + rms(mqa.pcm)
                        + " vs " + rms(a440));
        // VOC ADPCM 4 / 2,6 / 2-bit.
        for (int codec = 1; codec <= 3; codec++) {
            MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(
                    UjiDekodeAudio2Fixture.buatVocAdpcm(codec), "voc");
            cek(h.format.contains("ADPCM"),
                    "VOC codec " + codec + ": " + h.format);
            cekNada440("VOC ADPCM codec " + codec, h, 0.1);
        }
    }

    /** Wadah yang codec-nya belum didekode: pesan harus menyebutnya. */
    private static void cekPesan(String nama, byte[] berkas, String ext,
                                 String harusAda) {
        try {
            MesinDekodePcm.dekode(berkas, ext);
            cek(false, nama + " seharusnya ditolak jujur");
        } catch (Exception e) {
            cek(e.getMessage() != null
                    && e.getMessage().contains(harusAda),
                    nama + " ditolak dengan pesan: " + e.getMessage());
        }
    }

    private static byte[] evrcRusak() {
        byte[] b = new byte[64];
        b[0] = 9; // byte laju tidak dikenal
        return b;
    }

    private static void ujiWadahBelumDekode() throws Exception {
        cekPesan("WMA", UjiDekodeAudio2Fixture.buatAsf(false), "wma",
                "WMA 2");
        cekPesan("WMA DRM", UjiDekodeAudio2Fixture.buatAsf(true), "wma",
                "DRM");
        cekPesan("RealMedia rusak",
                "....MDPR....cook".getBytes(StandardCharsets.US_ASCII),
                "ra", "RealMedia");
        cekPesan("Speex rusak", UjiDekodeAudio2Fixture.buatSpeex(),
                "spx", "Speex");
        cekPesan("QCP EVRC tanpa data", UjiDekodeAudio2Fixture.buatQcp(), "qcp",
                "EVRC");
        cekPesan("EVRC mentah rusak", evrcRusak(), "evrc",
                "EVRC");
        cekPesan("VQF tanpa DATA", UjiDekodeAudio2Fixture.buatVqf(), "vqf",
                "TwinVQ");
        cekPesan("OMA ATRAC3 rusak", UjiDekodeAudio2Fixture.buatOma(false),
                "oma", "ATRAC3");
        cekPesan("OMA terenkripsi",
                UjiDekodeAudio2Fixture.buatOma(true), "oma", "DRM");
        cekPesan("DVF", "MS_VOICE\0\0\0\0SONY".getBytes(StandardCharsets.US_ASCII),
                "dvf", "LPEC");
        cekPesan("MSV", "MS_VOICE\0\0\0\0SONY".getBytes(StandardCharsets.US_ASCII),
                "msv", "LPEC");
    }
    private static final String GSM_B64 =
            "0jbsbaJQT3yAm0SdUAd45Y05I6gCNg39ku3wQgO/ZLti0jbsbeLwAKbSlrSmtsAwZs0ZtGyAIq6ou6KRQCdjSlrS0jbsbaJvIDsR" +
            "dsaTb0BWnLW07ZMgRp2xOWxtIDTljTlj0jfsKaK3IDkkbcsatyA5JG3JG9sgORtyVtzbAEjTkjcc0jXsbeJtoETlaUtZbSCpq05a" +
            "020gXRlS1Ey1IGqKmqKm0jjsKaJuoDJdtibcusBI3JHG5eCAONuRuSPggDkjbkrS0jbsbeKNQEkadjTt1UBCptCntG1AJS1pSxpt" +
            "QCkiSlrS0jbsbaLZADljTliKlUBWnbWnLW1gNKWtKSORIDTliLtj0jfsKaLbIDcjaktjksBLY25YlNqgSRN2xqXagFiTtjTl0jXs" +
            "beKRIETmhM2ZbcA94StY0W1gasmawl2TQFZUtac10jjsKaKUwCJlsbjk4OBG5JHG5eJgNyxt2tLegDckbdrS0jbsbeKNQFjTlrbt" +
            "bWAQtqypa2ygIzaIzaK2oCurSmzJ0jbsLaKRQEtbUtZLbyBYlJYk5W9ANOWxuWu3QCclaUtj0jfsKaJxADlrTlrbuqBLWnLW3N0g" +
            "NuRxuOTawEactads0jXsbeOPIDTmhL3gbcA/4QtqyW1gbMl7RF2TAFqKmiT20jjsKaLaoDJVtabd4OBI25JG3eCgSNySNyPkQDtb" +
            "TujT0jbsbeJo4FjTuiU1sQBUVdmVLWrgFXVFXVJvICtqKlrS0jfsbaKSoE0aUtablqBYlJY25d7gNOWxuSPaoDTljTtj0jfsKaK4" +
            "oClsSlrRbUA7Y3LY05FAWNOWtqRswESd1ads0jbsbeO3QDctaU1ZbcA7YS7Yk21gWNJ3RpRtAFrTlsSl0jfsKaLaoERVtict3KA0" +
            "5Y05Y96gNytKSxK3ADcbckjb0jbsbeKRwEkjkkbtbWAita0pY20gJS6NO2K3IDlrTlrS0jbsLaKRADkjSlrS2yBa03bGpd0gNJ2x" +
            "KWxsoCLuiL2i0jfsKaK2oClzSlsS2oA5Y05Y0tsASyNOSNzdIDbcsbcj0jXsbeJt4CckadrKa4AntCVbmW8gXQl7VJW3AFqLmqSm";
    private static final String WAV_GSM_B64 =
            "UklGRqQDAABXQVZFZm10IBQAAAAxAAEAQB8AAFkGAABBAAAAAgBAAWZhY3QEAAAAoA8AAExJU1QaAAAASU5GT0lTRlQOAAAATGF2" +
            "ZjYyLjEyLjEwMgBkYXRhTQMAAIjd4xqFQu8WQJvSigLnHMtpJEcFYkP6L1mLRwLxv2Qthdg97lF4CLRJbCfR2wSG0J5Cm7YAFNVV" +
            "VlNIBbRyEttJiN3jGnUzYKWylpN2U6DT2G5amzSA01pqbGkzYBrLaSyH3B2qUVsDRpLbWE5bA0aS20hubQNGbiO7jW0ByGkkN45I" +
            "3eMeZTuAGjuJ7WKzQHSnsZ1mM6DmIrZKqDXAVURXEY3gHapRtwKWrC21jd0EyI3kuLHwAMZt5EZy8ABGchvZSYjd4x5lVIDktHJa" +
            "q1aAEW1Gs2lTQGI7ieVkU0AkJbGdhNg9rlFsAcZyGktFSgU6re00tjYHJrGdRHJIA6axVNZyyN2hGtU2YCM3kS2XTIAtt7GU2C6A" +
            "pLaWE9sOoJTWchqL1D3uUUgDqNFMaC+2BeYzkcspNgfcJXSZrEkFuojtNLoI3qEapUxACVtuHAlvgBtJjhsbZ2Bjua2d9A5gI7mt" +
            "nYTYPe5RRgXKaWy3tTYHAtldxHa2AhTaVGhT2wJUdxLtJYjd4RqFVIDtJrZLdjOglMhSGntTYBpbbmy3VUAjO4kth9wdqlE4AcZ2" +
            "Gttt3QLYTmO7jW4DtpHjxpHtBDiN7bSWSN3jHnc0YBrNZD5hW2A/A9ldYnPAXjKbypoUoFVEU5qN4B2qUe0ClqjttK3wBshtJLmt" +
            "8ALIjSQ3cnIE1m5azWmI3eMeRWugnFZToosVoIpqL2JbayCqq6iudDNAbRWxnYTcPa5RyQJoTmI7bcsCSokst7HvBqax5UZy7QKm" +
            "sZzWcsjdoRrFLUBsKbGdYlNgLTe2nIZUoJzGdhNpS4DS6k5ridg97nFbBTa2k+gutgXWMllLaTYHykmrOYk2AdppbCmxyN2hGtUu" +
            "gIraUmPrLmAay2ks9y5gYyeRpbQVYOM2ktyG2D3uUcgFSHIkubU2BxS5ncRyNgMk1pzWUlsDxnYa20mI3eEahRRgJCexndQ2oJ22" +
            "lhPrNmDSWkpsaStAWU1lNoXcHapR2wLEehJbSu0AxnIay0ltAVhyGsmNbgO2jeU2ckjd4x5le0AjOa1dVBtAs5mo9XIzoGYyu5K6" +
            "FaBVRlcSDYJ0IU3VS3JuJLeRMQI4HiNJkkwAMJIkSZJ0ADCSJEmSAA==";
    private static final String MMF_B64 =
            "TU1NRAAADFRDTlRJAAAABQABAQAAT1BEQQAAABFWTjpMYXZmNjIuMTIuMTAyLEFUUgAAAAwmAAATAAICQXRzcQAAABAAAUVF/wAA" +
            "AAAAAAAAAAAAQXdhAQAADABwNyMjIhIBqczMzLuty7q7uquZAFJTUzNEMzQzQyISAKjry7ytrLu8u6urighSU1MzRDM0QyIjEoGY" +
            "zOu7zMu7vMqqmpkIMlRDRDMlM0MyIiIAmLzNvLzMu8u7uquaCEJERDREQjJDIiMSAajavL3bu7y7vKurmQkyRURDNDRDMzMzIwGY" +
            "zNzL27q8u6y7qpoIMUVTQzRDQyMkIhIBmMrMzMvLy7vLuqqaCCFUUzM1MyUzMjMiEZjLzbzMy7u8y7qqmQkhREQ0RDM0JDMjEwKI" +
            "y729vMy7y7vLqpkJEUQ0NTREMkMyIyIRiMrcy9u727q6rJqaiCBTU0M0NEMzQyITApDJzOu6vLzLu7u6qokhVFNDNEM0MzMkEwKA" +
            "us28vcusrKu7q6qJEURERENDQzMzMzMRgMrc28u7rcu6uquaiRBjQzQ1Q0MyJDIiEYCqvb3My8vKuqurqokQU0RTMyVDMjNDEgKB" +
            "uczMvK3Luqyrq6qJEFNTU0IzNEMzMzISgLnNzMu8vLy7y7qaiRhDVENTQjJDIzMjEgC53Ly927qsu6yqqokYQkREQ0M0QjIjIxKB" +
            "qdzbu73Ly7u7u6qaEFJEU0NDQzNDIyMSAKnr28vLrKy7u6yaihhBYzM1UzJDMjMjIgC467y928q6u6yrq5kAMjZENDQ0NEIiIhIB" +
            "qMvNy7y8vLusq6uZCDI2RDQ0NDQzMzMjAajc29vKyrrLq6urihkxRURDNDRDMzMzIgGo69vbysq6rLurq4oJMkU0NTQ0QzMzMyMB" +
            "mMzcy8u8y8u6q6uZCSI1RUNDJCQzMzMiEZjry8zbury7rLuqmgkxVFNDUzJDMzMzIgKQ28zMy8usy7q6q6mIMUQ1RENDQzIzMyMR" +
            "kNvru73LrKyru6qqiCFENURDJCQzMzMyEZDavL2trKy7y6u6qYggREQ0JUMzNDIzIxGAy9zLzLu8vMuqq5qIIFM0NUQzNDM0MyIC" +
            "gMrMzLy8vKzLqqqqiCBSU0M0NDQzJDMiAoC5vszbu7ysy6qrmokgUlNDNDQ0MyQzIhKAuc28vbzLrLu7u5uKIGNTQzQ0QyQjMzIR" +
            "garNvL3buqy7u6ypiRBCRERDNEMzQyMjIYC53NvLy8vLq7u7q4kYU0RTQ0NDMzMkIxGBqczMzMu7vLy6u6qKGEM1NUQzJTMzMyQR" +
            "gZnMzNu7zMqqu6uqihhCVEM0NDQ0MzMjE4G43Ly9vLzLy7qrqpkYMkVEU0IyQzMyMyKBqNzby8u8y7vLqpuKCDJFU0M0QzMkMyMT" +
            "AZnMzMzLy8urrLqaiggxNTVEQ0MzQyMjIgGZ28y8zLvMuru7q5oZQURERDM0NEMyIiIBqNrbvNu7vKy7u7qpCDJFRFMzNENDIiMi" +
            "EJjL3Mu8vMvLq7u6qQgxVDQ1UzIkQyIyIQGYyszMy7zLu8urq5qIMVRTQ0MkJDMzMyICkNvM28vLy7usq6upCCBUQ0QzNUIyMzMi" +
            "ApDKzdu7rcu7u8uqmgkgRERTMyUzJDMjIxGQytzLvMy7y7usqpoJIFNjQjNEM0MzIyMCgMrcy8y7vLzLqquaCRA0RVMzNDRDIzMy" +
            "EYDKzMzbu7zLu8uqmgkQQzU1UzNDQzIjIwKAuc3My7zLrLu7u6qKIERERFMyQzMkIyMRgLncvMzLrKyru7uqmSBTRDQ1QzM0JDIi" +
            "AoG5zL28vbu8vLqrq4kQQ0VTMyVDMkMiIhKAuOvbu8zLu6y7q6uJGENFUzMlQzIkMiIRganry8zLy7vLu7uqihhDRVMzJUMzM0Mi" +
            "EoGZzMy8zLu8y7u6qpoQQlRDNERCMjNDIhEBmbzN28q726q7uqqKCEJERDRTQjIyQyIRgZjb28vbury7y7qqmRgxRTQ1QzQzNDIz" +
            "IgGp69vLvMu8u8urqpoIMkU0NUM0MzQzIyMBmczcu73burvLuqqZCDFUNERDJCQjMzMiAZjbzMzLy7u8rLqqmYgiVENEQzMlMjMy" +
            "IgGg2ry9rcu7vLu7u5oJMTY1NDUzRDIjMyICmNq8va3Lu7y7rKqaiCFERDREMzRDIzMiAZDa28u8vLy8q6yqmQkgNDZTM0QzMzQj" +
            "IwGQytzLvMzKuru7u5uJMVQ0NTQ0NDM0MiIRkLq+vdu7vLy7u6ypiBFTNDU0NDRDMiMiEpC6zcy827u7raqqmgkQQzVENEM0M0My" +
            "IhGAus3by7zLy7q7q5uJEERERENDQzMzJCICgKm9va28u8y6q7uqiSBTRFNDQzM0MzMzEoDJzL28zLu8rLu6mpkgUlM0NERCMjMz" +
            "IxKBuc3MvLy8vLusq6qJEEI1RDQ0NEMyMyMSgbncvL2827q7y6qqiRhCRERDNENDMiMjEoG4zL3MrLy7vLusmpkAQmMzNTRDQzIz" +
            "MhKBuMy9zNu6y7u7u7uZGFI0NkM0UzIyMyMTAanMvb3LvMu7u6yqmRgxRTQ1Q0NDMjMyEgGozMzMy8vLu7u7q5oZQlQ0REMzNCQz" +
            "MhIBqNvM28u7vLy7u7qaCEJEVEIzRDIkIzISAZjb27y8vLysu7u6qQgyRURTMzRDQzIiEgGQy73MvLzbqrurq5qIIkVTNEM0QzMz" +
            "MyICoNvMzMu8y7vLq6upCCFUU0NDQ0MjMzMjEZjazNvLy8u7u6yrqQggVEM0JSQzNCMzIgKQ2tvbu8y7vLvLqpqIIVNENDREQjIy" +
            "IyISmLrOy8y7rbu7rLqpiBFERFMzREIyMjMiAoDK3Mu8vLysy6qqmokRU1M0UzNDQzIjIxGAyuvLvLy8vLvLqpqJIENFQzQ0NEMy" +
            "IyMRgLm+zLy8zLq7rKuaiRBTU1NCM1MyMjMyIYC6zczbysq6u7usmokQQ1RDQzQkJCMzIhKAudy8vcu8u7y7rKmJEEJERENDQzMk" +
            "IyMRgbnMvczLy7u8u6uriRhTNCY0Q0MzJCMjEgCp3Nu7vcu7vLu7qooYQ0U0RENDMzMkIxIAqevby8vLy7qsqpqKADJFU0NDQzMz" +
            "NCISAanr27u9y8urrKqqmQBBUzREQ0MzQzIyEoGo28y8ray7vLurq5oYMkZTQ0MzRDIyMhIBqOvLzMvLy7u7u7uaCEI1NURDQzND" +
            "IzMSAajbzNvLy7u8yqqqmQgxRDU0RDM0QzIjIhCo2ry9vK27rLu7q5oJMkVENDQ0NDNDMhIBoMq9vdu727q6u7qaCDFUREM0NEMz" +
            "QyIiAYjLzMzbury7rLuqqgghVFNDUzJDMzMzIxGY28y8vcusy7q6q5qIIUQ1RENDQzIzJBIBkMnbvMzLy7vLuqqaiSFjUzM1Q0My" +
            "JCIiAYC6vc27vbutuqurmgkgY0MlNENDMzMzMxGAy73Ny8vLu6y7upqJEURENDUzJTMzMyMSgMrc27utrLvLq6uqiBBTRDREM0Qy" +
            "MzMjEoC6vr3My8u7y7qrm4kQU0RTMyVDMjMkEhKAuczMvMy7vLusq6qJEEM1NTQ0NCQzMyMSALrsy7zMu7zLuquqiRBSU0NEQjND" +
            "MzMyEoG57Mu8vK27y7qrqooQQjU1NDQ0NDMzIyIAuc3ryrutu8u7uqqKGENUQ0QzNCRDIiISAKjry9vLu7ysu6urmQBCNTVTM0Qy" +
            "MyQiEoGo27y9vLy8y6urq5kYMjY1NEQzQ0MyIhKBmLzN27u8vMuru7qZCEJERDQ0NEMzQyISAJjLvb3bu8vLuruqmQgxRURDNCOA" +
            "gICAgIAICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgI" +
            "CAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgI" +
            "CAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgI" +
            "CAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgI" +
            "CAgICAgICAgICAgICAg=";
    private static final String MMF_ST_B64 =
            "TU1NRAAADFRDTlRJAAAABQABAQAAT1BEQQAAABFWTjpMYXZmNjIuMTIuMTAyLEFUUgAAAAwmAACTAAICQXRzcQAAABAAQUVF/wAA" +
            "AAAAAAAAAAAAQXdhAQAADAAAd2YiESIzIhEiIhEAiIiqu8zdzLvMu92qu8yqu7vMqruqqpmqiIgRIjNVRDNVM0QzRDMzREQiIjMz" +
            "IiIiEREAmaq73cy73bvMu8y7u8y7zKq7u6qqqpmZiBERREREREQzREQzM0QzRDMzIjMzMyIiAACIqszMzMy73bu73aq7zKq7u7u7" +
            "qruqqpmIESIzVTNVM0REM0QzRDMzM0QiMyIzIhERAIiqu8zdzLvMzLu73aq7u8yqu7uqu6qZmYgAIjNEVTNVMzNVIkQiMzNEIjMz" +
            "IjMiEREAiJm73bvdu8zMu8y7u8y7zKq7u7uqqqqZiBERM0RVM0RERDNEMzNERCIzIjMzIiIiEQCImbvM3bvdu7vMzLvMu7u7zLuq" +
            "u7uqmaqIACIiVTNEVTMzREQzRDMzM0QzIjMzIiIRAIiZu8zM3bvMu92qzKq7u8yqu7u7qruZmZkAETNERERVMzNERDMzVSIiMzMz" +
            "IjMiIhERiJm7zMzMzMzMu7vdqru7zLuqu7uqu6qZiIgRM0RERERERDMzREQzMzNEMzMzIiIiIgAAmbu73czMu8zMu8y7zLu7u7vM" +
            "qruqqpmIiBEiREREREQzVSIzRDMzRCIzMzMzIiIREQCZu7vdzLvdu8y7zLvMqsyqu6q7qqqqmZkAACJERERERDNERDMzVSIiMzMz" +
            "MzMiIiIAAIi7u9273cy7u927u7vMu8yqu6q7qqqZmYgAIkREREQzVTNEMzNEM0QzMyIzMzMiIgAAiKq73cy73bu73bu7u8y7zKq7" +
            "u6qqqqqZAAAiM0RVM1UzRDNEMzNEM0QiMzMiMyIREQCZmbvdu927zMy7zLvMqsyqu6q7u6qqqoiIABEzVTNVM0REM0QzM0REIjMi" +
            "MzMiIiIAEZmZu8zdu927u92qzKq7u8yqu7uqu6qqmYgAIjNEVTNEREQzRDMzRDNEMyIzMyIiIhEAiJm7zN27zMzMu8y7u8y7zLuq" +
            "u7uqqqqZiIgiIlUzRFUzM0REM0QzMzNEMyIzMyIiEQCImardu8zMzMy7zLu7zLvMu6q7u6q7maqIABEiRFUzREREMzNVIjMzRDMi" +
            "MzMiMyIRAACZu8zMzN2qzLvMu7vMu8y7qru7qruqmYiIETMzVUREM0REM0QzRDMzMzNEIjMiIhEAiIiqzMzMzMzMu7vdqru7zLuq" +
            "u7u7qqqZmYgRMzNVREQzREQzRDNEIkQiIjMzIiIiERGIiLu73cy73bvMu8y7u8zMqqq7u6qqqpmZiBEiREREREQzREQzM0QzRDMz" +
            "IjMzMyIREQCZqrvdzLvdu8y7zLu7zLvMqru7qqqqmZmIACJEREREM1UzRDMzRDNEMyIzMzMzIiIRiIiqu9273bvdqsyqu8y7u7vM" +
            "u6q7qqqqmQAAIjNEVTNVM0QzM1UiM0QiMyIzIjMiEREAiKq7zN273bu73bu7u8y7zKq7u6q7qpmZiAARM1UzVTNERDNEMzNERCIz" +
            "IjMzIiIiEQCZmbvM3bvdu7vMzLvMu7u7zLuqu6q7mZmZEREzRFUzREREM0QzM0QzRDMiMzMiIiIRAIiZu8zdu8zMzLvMu7vMu8yq" +
            "u7u7qqqqmZkAIiJEVTNEREQzRDMzRDNEIjMzMyIzESIAiJm7zMzdu8y73aq7zLu7zKq7u7uqqqqqiAARIkRVM0REM1UiRCIzM0Qz" +
            "IjMzIjMiEQAAmbvMzMzMzMy7u92qu7vMu6q7u6q7qpmIiBEiREREVSJEM0QzM0QzRDMiMzMzIiIREYiZqszMzMzMu92qu8y7u8yq" +
            "u7u7qruqmZmIETMzVUQzVTNEM0QzRCJEIjMiMyIiIhERiIiqzMzMzMy7zMy7zKrMqru7u7uqu6qZmYgRIkREREQzVTNEMzNEM0Qz" +
            "MyIzMzMiEREAmaq73bvdu92qzKrMqru7zKq7qruqqpmZiAAiM1VEM1UzM1UzMzNEM0QiMzMiIiIiEYiImczMzMy73bu73aq7u8y7" +
            "u7u7qruqqpmIACIzVTNVM0REM0QzRCJEIjMiMzMiIhERAIiZu9273bvMzLvMu7vdqqq7u6q7qqqqmYgAIjNEVTNEREQzRDMzVSIi" +
            "MzMiMyIzEREAiJm7zN273bu73arMqru7zKq7u6q7qqqZiAARM1UzVTNEM1UzMzNEM0QiMzMzIiIiEQAAqqrdu8zdu7vMzLvMu7u7" +
            "zLuqu7uqqpmIABEzREREVTMzREQzRCJEIjMzIjMzIhEiAIiZqszdu8zMzLu73aq7u8y7qru7qruqmYiIETNERFUzRDNERDNEMzMz" +
            "RDMiMzMiIhERiJmqzMzMzMzMu7vdqru7zLuqu7u7qqqZmQARIkRERERERDMzVSIzM0QzIjMzMyIiERGIiLu73czMu8zMu8y7zKrM" +
            "qruqqruqqpmZABEiM1VEM1UzRDNEMzNERCIiMzMiIiIREYiIqszMzMzMu8zMu7vMzKq7u6q7u7uqmZmIESIzVUQzVTNEM0QzM0Qz" +
            "RCIzMyIiIhERAIiqzMzMzLvdu8y7u8y7zLuqu7u7u6qqmQAAIjNVM1UzVSJEIjNEMzMzRDMiMyIiIgAAiJnMzMy77qrMqsyqzKq7" +
            "u7u7u7u7u6qZiBERM1UzVTNERDNEM0QzMzNEIjMzIiIiAACImbvdu927zMy7zLu7zLvMu6q7qruqqoiZEREzRFUzVTMzVSJEIjMz" +
            "RCIzMyIzIiIRAIiqu8zdu8zMzLvMu7vMu8y7qru7qqqqmYgAETNEVTNEREQzRDMzRDNEIjMzMyIiIhERiKqqzN27zMzMu8y7u8y7" +
            "zKq7u7uqu5mqiAARM0REVTNEM1UiRCIzM0QiMzMzIjMRIgCImarM3bvMzLvdu7u7zLvMqru7u6q7qpmIiBEzREREREREMzNVIjMz" +
            "RDMiMzMzIiIRAACZqszM3bvMu8zMu8y7u7vMu6q7u6qqqoiIESJEREREREQzM0REiACIAACIAIiIAIgAAIgAiACIAIgAiACIAIgA" +
            "iACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACI" +
            "AIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgA" +
            "iACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACI" +
            "AIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgA" +
            "iACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACI" +
            "AIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgA" +
            "iACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACI" +
            "AIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgA" +
            "iACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACI" +
            "AIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgA" +
            "iACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACIAIgAiACI" +
            "AIgAiACIAIgAiACIAIg=";
}
