package com.pla.manajermandiri.mesin;

import java.util.Base64;

/**
 * Uji varian dekoder: TTA terenkripsi kata sandi dan float,
 * WavPack hibrida dengan/tanpa koreksi .wvc. Fixture nada
 * 256 frame stereo 8000 Hz sama seperti UjiMesinDekodeLanjut.
 * TTA terenkripsi dibuat encoder uji sendiri dan divalidasi
 * ffmpeg -password (PCM persis); WavPack dibuat alat resmi.
 */
final class UjiMesinDekodeVarian {
    private UjiMesinDekodeVarian() {}

    static void jalankan() throws Exception {
        byte[] sandi = Base64.getDecoder().decode(TTA_SANDI);
        boolean diminta = false;
        try {
            MesinDekodePcm.dekode(sandi);
        } catch (MesinDekodeOpsi.PerluKataSandiException e) {
            diminta = e.getMessage().contains("kata sandi");
        }
        UjiMesin.cek(diminta,
                "TTA terenkripsi meminta kata sandi");
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(sandi,
                new MesinDekodeOpsi("ffmpeg".toCharArray(), null));
        UjiMesin.cek(persisNada(h) && h.format.contains("kata sandi"),
                "TTA kata sandi benar PCM persis (" + h.format + ")");
        MesinDekodePcm.Hasil salah = MesinDekodePcm.dekode(sandi,
                new MesinDekodeOpsi("salah".toCharArray(), null));
        UjiMesin.cek(!persisNada(salah),
                "TTA kata sandi salah jadi derau (tak terdeteksi)");
        MesinDekodePcm.Hasil apung = MesinDekodePcm.dekode(
                Base64.getDecoder().decode(TTA_FLOAT));
        boolean floatPersis = apung.fs == 8000
                && apung.pcm.length == 512;
        for (int i = 0; i < 256 && floatPersis; i++) {
            float kiri = (float) (0.5 * Math.sin(
                    2 * Math.PI * 440 * i / 8000));
            float kanan = (float) (0.3 * Math.sin(
                    2 * Math.PI * 660 * i / 8000 + 0.5));
            floatPersis = apung.pcm[i * 2] == kiri
                    && apung.pcm[i * 2 + 1] == kanan;
        }
        UjiMesin.cek(floatPersis
                        && apung.format.contains("float"),
                "TTA float PCM persis (" + apung.format + ")");
        byte[] wv = Base64.getDecoder().decode(WV_HIBRIDA);
        byte[] wvc = Base64.getDecoder().decode(WVC_HIBRIDA);
        MesinDekodePcm.Hasil tanpa = MesinDekodePcm.dekode(wv);
        UjiMesin.cek(tanpa.format.contains("tanpa koreksi")
                        && galatMaks(tanpa) > 0
                        && galatMaks(tanpa) <= 256,
                "WavPack hibrida tanpa .wvc lossy terukur ("
                        + tanpa.format + ", maks "
                        + galatMaks(tanpa) + " LSB)");
        MesinDekodePcm.Hasil dengan = MesinDekodePcm.dekode(wv,
                new MesinDekodeOpsi(null, wvc));
        UjiMesin.cek(persisNada(dengan)
                        && dengan.format.contains("lossless"),
                "WavPack hibrida + .wvc PCM persis ("
                        + dengan.format + ")");
        MesinDekodePcm.Hasil dsd = MesinDekodePcm.dekode(
                Base64.getDecoder().decode(WV_DSD));
        double rmsDsd = 0;
        for (float v : dsd.pcm) rmsDsd += v * v;
        rmsDsd = Math.sqrt(rmsDsd / dsd.pcm.length);
        UjiMesin.cek(dsd.format.contains("DSD ke PCM")
                        && dsd.fs == 88200 && rmsDsd > 0.15
                        && rmsDsd < 0.45,
                "WavPack DSD cepat ke PCM terukur (" + dsd.format
                        + ", RMS " + rmsDsd + ")");
        ujiShorten();
    }

    /** Shorten tipe 0-10 + kepala AIFF, encoder uji DIFF0. */
    private static void ujiShorten() throws Exception {
        for (int tipe = 0; tipe <= 10; tipe++) {
            boolean aiff = tipe == 3;
            byte[] berkas = buatShorten(tipe, aiff);
            MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(berkas);
            double rms = 0, galat = 0;
            for (int i = 0; i < 256; i++) {
                rms += h.pcm[i * 2] * h.pcm[i * 2];
                double nada = 0.5 * Math.sin(
                        2 * Math.PI * 440 * i / 8000);
                galat = Math.max(galat,
                        Math.abs(h.pcm[i * 2] - nada));
            }
            rms = Math.sqrt(rms / 256);
            boolean linear = tipe >= 1 && tipe <= 6;
            UjiMesin.cek(h.fs == 8000 && h.pcm.length == 512
                            && (linear ? galat < 0.01 : rms > 0.005),
                    "Shorten tipe " + tipe
                            + (aiff ? " kepala AIFF" : "")
                            + " terbaca (" + h.format + ")");
        }
    }

    private static byte[] buatShorten(int tipe, boolean aiff) {
        PenulisBit w = new PenulisBit();
        w.ulong(tipe); w.ulong(2); w.ulong(256);
        w.ulong(0); w.ulong(0); w.ulong(0);
        byte[] kepala = aiff ? kepalaAiff() : kepalaWav();
        w.uvar(2, 9); w.uvar(5, kepala.length);
        for (byte b : kepala) w.uvar(8, b & 0xFF);
        int tengah = tipe == 2 ? 128
                : tipe == 4 || tipe == 6 ? 32768 : 0;
        int skala = tipe == 3 || tipe == 4 || tipe == 5
                || tipe == 6 ? 32767 : 127;
        for (int c = 0; c < 2; c++) {
            w.uvar(2, 0);
            int k = skala > 1000 ? 15 : 7;
            w.uvar(3, k);
            for (int i = 0; i < 256; i++) {
                double amp = c == 0 ? 0.5 : 0.3;
                double frek = c == 0 ? 440 : 660;
                double fase = c == 0 ? 0 : 0.5;
                int nilai = tengah + (int) Math.round(amp * skala
                        * Math.sin(2 * Math.PI * frek * i / 8000
                                + fase));
                w.svar(k, nilai - tengah);
            }
        }
        w.uvar(2, 4);
        byte[] isi = w.keByte();
        byte[] hasil = new byte[5 + isi.length];
        System.arraycopy("ajkg".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII),
                0, hasil, 0, 4);
        hasil[4] = 2;
        System.arraycopy(isi, 0, hasil, 5, isi.length);
        return hasil;
    }

    private static byte[] kepalaWav() {
        java.io.ByteArrayOutputStream o =
                new java.io.ByteArrayOutputStream();
        o.writeBytes("RIFF".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII));
        tulisLe32(o, 36 + 1024);
        o.writeBytes("WAVEfmt ".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII));
        tulisLe32(o, 16); tulisLe16(o, 1); tulisLe16(o, 2);
        tulisLe32(o, 8000); tulisLe32(o, 32000);
        tulisLe16(o, 4); tulisLe16(o, 16);
        o.writeBytes("data".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII));
        tulisLe32(o, 1024);
        return o.toByteArray();
    }

    private static byte[] kepalaAiff() {
        java.io.ByteArrayOutputStream o =
                new java.io.ByteArrayOutputStream();
        o.writeBytes("FORM".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII));
        tulisBe32(o, 4 + 26 + 16 + 1024);
        o.writeBytes("AIFFCOMM".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII));
        tulisBe32(o, 18); tulisBe16(o, 2); tulisBe32(o, 256);
        tulisBe16(o, 16); tulisBe16(o, 16383 + 12);
        long mantissa = 0xFA00000000000000L; // 8000 Hz float 80-bit
        for (int i = 7; i >= 0; i--)
            o.write((int) (mantissa >>> (i * 8)) & 0xFF);
        o.writeBytes("SSND".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII));
        tulisBe32(o, 8 + 1024); tulisBe32(o, 0); tulisBe32(o, 0);
        return o.toByteArray();
    }

    private static void tulisLe16(
            java.io.ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF); o.write(v >>> 8 & 0xFF);
    }

    private static void tulisLe32(
            java.io.ByteArrayOutputStream o, int v) {
        tulisLe16(o, v); tulisLe16(o, v >>> 16);
    }

    private static void tulisBe16(
            java.io.ByteArrayOutputStream o, int v) {
        o.write(v >>> 8 & 0xFF); o.write(v & 0xFF);
    }

    private static void tulisBe32(
            java.io.ByteArrayOutputStream o, int v) {
        tulisBe16(o, v >>> 16); tulisBe16(o, v);
    }

    /** Penulis bit MSB-dulu kode angka Shorten. */
    private static final class PenulisBit {
        private final java.util.List<Integer> bit =
                new java.util.ArrayList<>();
        void uvar(int k, int v) {
            int q = v >>> k;
            for (int i = 0; i < q; i++) bit.add(0);
            bit.add(1);
            for (int i = k - 1; i >= 0; i--) bit.add(v >>> i & 1);
        }
        void svar(int k, int v) {
            uvar(k + 1, v >= 0 ? 2 * v : 2 * (-v - 1) + 1);
        }
        void ulong(int v) {
            int n = 32 - Integer.numberOfLeadingZeros(v);
            uvar(2, n); uvar(n, v);
        }
        byte[] keByte() {
            byte[] hasil = new byte[(bit.size() + 7) / 8];
            for (int i = 0; i < bit.size(); i++)
                hasil[i / 8] |= (byte) (bit.get(i) << (7 - i % 8));
            return hasil;
        }
    }

    private static boolean persisNada(MesinDekodePcm.Hasil h) {
        return galatMaks(h) <= 1;
    }

    private static int galatMaks(MesinDekodePcm.Hasil h) {
        if (h.fs != 8000 || h.pcm.length != 512) return 999999;
        int maks = 0;
        for (int i = 0; i < 256; i++) {
            int kiri = (int) Math.round(0.5 * 32767
                    * Math.sin(2 * Math.PI * 440 * i / 8000));
            int kanan = (int) Math.round(0.3 * 32767
                    * Math.sin(2 * Math.PI * 660 * i / 8000 + 0.5));
            maks = Math.max(maks, Math.abs(
                    Math.round(h.pcm[i * 2] * 32768) - kiri));
            maks = Math.max(maks, Math.abs(
                    Math.round(h.pcm[i * 2 + 1] * 32768) - kanan));
        }
        return maks;
    }

    private static final String WV_DSD =
            ""
            + "d3ZwazwFAAAQBAAAAAQAAAAAAAAABAAAABgclssU/yNoAmRzZgAjLkRTRCAcAAAAAAAA"
            + "AFwgAAAAAAAAAAAAAAAAAABmbXQgNAAAAAAAAAABAAAAAAAAAAIAAAACAAAAABErAAEA"
            + "AAAAIAAAAAAAAAAQAAAAAAAAZGF0YQwgAAAAAAAAZQIAAAAAKgEEUM5WAgACAQKg5Cuj"
            + "CgTeDwynDC+hGa8ZGaMQEwH/phAJrw2hMhujKxu+EzCnEqERVQ+jE68fF6Ec3AsRoTun"
            + "HzQGow+/FKEx5BOhCr8NowQrF6c5oREM3BuhFxWvFaMRVxKhFKcrGL4dNqMcPKEVrxAi"
            + "/6cXCKMdIa8WoTkSpxI03gcOoxjkAP7y4LiuQND5XuBI8gEMjXBIKtyWjJR084TfHOWb"
            + "rNA8wMAVTSeKqGS/uWtyY8npyEJcG3pKklNCiWdgU8MwsRSJmk4gsDGjjzFqum15j1oF"
            + "D6uesg4tSSMMw0LNLYSmOYVtGMLcA7O4pvoCAkpvOR7HEhNQEz7S7hY/OjbuZqUKaf9A"
            + "JnhTO3d5ThrLRfTMSQPP4jl0KZh7G7naECvyPAtWB3FKXLtiRd/yFfxRYUrDsjKbpdb3"
            + "cnyiiNpHm+5ItdWnjUsHf3EcfQ7TyOMru9fh3dpj/pILiPEPMF2jaLmuZaHKFFi78uUN"
            + "4Iw0dIq0L+wDMgz3MrzLSABiKIhiQMTJhhI9m66Cx9xzKGS9suS9BSX6dJrmb6j3EUoj"
            + "8lDAKSLyZQ5slb9akBkj6WuWmo1JQs9Nw4L1XMtjhvRgY+zQ9zd1cmSM/1bu7Dj+x+ym"
            + "yq1pv/8UkMLDKukP69TRNBwUgHmylGHixNkZ3FCY86J0agyjnobTIn6qP0rRlXV5Zinz"
            + "5IHBbnyI2zZkGCTR07GSykQ8dDGoJw6G0rHK/COyURkKhjMJj/Ece+dmraH1HVwlFNzF"
            + "+hguoD8o9/IKzv3jduyV5FB3PllU8Oox4/CzaRmOTrTPG5kM17ISlMTObIObdZTLvZHU"
            + "pR+ws1ZQ5TNCMCLx6JsWgeUGzKLu6vLSA0uxXLCbEfj3Zm6yvMdwkUanvtRDjbOF0EgZ"
            + "1Jb0NZBnfwlHUvKldD47oAH+ROy002cR9mSF94YCK0tLZ+e+Jm8pdwww9dJfiUQAfsUV"
            + "EEQyjrDiAHknlFDADIj8CMrZgw3UDdjQN0TJye85WqyN86HDiKvLSvFp0xpPxXrJu/+S"
            + "5jTSzsCzZc1546bkRW7UBcwVVH+BwYLxuKzHYgBQoi6Su/nduq9dT+Y3XiiPlyN0X0MT"
            + "RfGnZQGaMyMyqax5ZQWQH5tF7VuEXTLzmMk8ZjkEA1dtyWgjO+SObZQ8xuOdpGQwTJ9F"
            + "kWhiCytTfSlPBv3X6d355A4LBS35ugsCTwac9T9s+GUlj+nWAbyOp9yXB1q1af2NwZay"
            + "U5Zid5CBQ5zbVCM3uTRbqXag1CxYW7m+dyEQRITR9gow5dxW0+Xd1/+sKKwQ9CrfUBjy"
            + "ZmYIqSYSn6WiDhdCkZcCkpnoLl7J8zVAjn/Iyp/SAQmtqicR0D6gz5SEcJ2FupotTu/N"
            + "/F+DioCZBEdu93Hr560UuMTs/oH2Isin5ghKqD9GlmRUIuxKxqbGkdP6UvzoVOaa55pQ"
            + "D1kVzVZ/S4E4I/Z3fe+5SBfmlOMCF6jUZbT68hboCD7J1EQov/Yw+U/q0WJJ0S41lRJD"
            + "kPA4NPVgonSa1r81DxQJVWGsk1NOlodd03G4hqPmrK6DfOQ0KBSq3ssadFzy/kODwV4X"
            + "6ezxTr2U8edEd5cNtroAAC8CljiaMQ==";
    private static final String TTA_SANDI =
            ""
            + "VFRBMQIAAgAQAEAfAAAAAQAAAG36p1UDAADVntHf/0Xz0pwi/1U8sP5Xz///KbKafqDN"
            + "bJ/PZ988Nsp9+Dgl7JnPWV+0BvF/X8u4380h5XcvNnSjLquOu6XCSU42IPeMZ6cA8DBQ"
            + "ep48KfWRSicNtfY3omRpN5j37259OVkSavQODNrb1NFWk35kUZ8e4cmJp2asaNhlkIg9"
            + "xuJHuEVL0wCXC0Jzr6e4V/FMbmefrRSqgajZmXwS0vlAekTZc4yTHUW2Thnx1pQ7vyvj"
            + "Va+sRMJGTuxo8D4IRBArlN8yxoMEcMQlKCdepjmqLEHZTWWnlNYwnW9d60kaexts5+Uw"
            + "6nVHcd4HPtoYWMd6eeC4j60cf4AZfqdBDIJDdFIncJ/AIzd0fLjsBxq7VBjbPUYaZmpq"
            + "AsUSXdbOsfOc5YqAVWnC2A9j2gs4ZnXHBxI7bzvqYmVLuwhPrmUQs00mOMVyjTM3lRuL"
            + "633aXQnxZlG3m6W/R6yiCwfb3m9QT1sc07qagc9dHlL0xYGIxsy/7CfKwhJ6AgIlxCrs"
            + "Udji+oDOLjGge+ENryp03KqpoS7oZWhBC+LmbquT44udkLoZSSXbWZ5cHPPGPkpUujTB"
            + "UToOwvkZIMjHhcGkPoxS7WoK5MIJXrFFgBVRw3XNUqRT1Y6KW3QySc8ND+U+osXdaS4u"
            + "nhycY0yBIlELL4CRgFBrQ9mCQHGPwue1Hcf2iMGleQ27ujc949eIFAWBJZYlK9TLetpd"
            + "qfD6BYfU3qVYYq10jVqiHebEDhAyUSYDxIz2NjhpmHCoa52w0/nca/H5q0VpsddGXSqM"
            + "rgUmqx+4yvQM8E8HtHA40ynk2KEKqrcM9NCdqtOdHWwAFyTkLdbIsR6CstiPR4I0j7FW"
            + "/A/K2DEfHGRSFLR43S4z4tJGuasoBa4jatkMNGGJ3IgHCJqEMHToQMO5ymNzuvqDfonS"
            + "8t5Qr8XTXIq8yNZEhcZEX0yiCjG8hPE0MZWTiwdmujtkuL8AUJZUb0erQiDWNmjdD3y+"
            + "UeNeGcd0s84DQMu08QH5CWkOSdoy8mt3gPnqC7XVHRDroiSqKRQkDjEYDapIjKiBjR9T"
            + "po4moHYKf+3NjftIuIrc2NuyEdm8bkGipkSDHY+3kD0hsjFwXWBWeUXa+RCjnEzbAi5Z"
            + "XW0gzC2vxOv/YVhDHmigtQ==";
    private static final String TTA_FLOAT =
            ""
            + "VFRBMQMAAgAgAEAfAAAAAQAATg4GUu8GAADA8tWrAAAAbf///////////////////xWf"
            + "Kf///////////////////9rX7f/ZyLr///////+Pr1r8/3+EK87///+WBInffNDj8DFi"
            + "D1QIkFCQWPv54RiD38r/xGtuCD7WbfamTdomRg5ceJvgcTjhq55/UhBcf3+YfAKAmPGk"
            + "qbM9tzpf6i7IWW/WBT6W4JAdO6zowVj5jUI5I2gz37HSjGP8VfhROUgqy5OnPD9FqI9f"
            + "2OBfXGgLqPQMgcxSd3UxCOUbRUieQMXANFBQZrEICcvKY33Z90WMcLYKoglsExhZqlRL"
            + "ZpoFBhWvAkWpgJw12oaUkLBJoLkbYuj9DxF0hHzdiss3TOyfFzWYBUpNLQNdY1yeRght"
            + "XoEexRCm2fg5S0cT+P8iQ8P/m6AKApjeE7B7Wwo17uqWEDi6gyXsFnaXsFLh2hGfkJg8"
            + "YldiHgWZ1fK7LSbROQCGMUZyl0pJBwFMc8X/Bxtgb51cwIrKkQ8B5j76BcrviqN5N5vi"
            + "ZW/paNlYg3rhMLwYnCaN8whBvBvL8W92kbKenAQGT+b9wKNsv3HeFhoYttKJwZxcVgFi"
            + "KA6uMzzxsEk1MnWwvIKNPM3CjRHROk+UyivrUSuEzyOib8aTs6K8REXzbD6NKKK6+KZK"
            + "XoSJatzDuhPJHuJGlMxofVCKRimwCkgSRzKTgEVoFkItajghfvRew/nVb02zlsZEbvWW"
            + "fT2L9er6rrc/Qgdxb+uoaqSR08hTfpeqSIbSEF+RWcpjqCkO9jRJfEaq13FIBOxZy2qw"
            + "m81Qy05j/9BZnoOAZ7rvS+nZmdbKp51MHH9aBvmiPc9uVRHQKWaYx3Y/DL0VLUBCs7VW"
            + "BtHFAjr0V0opzXJjHHh000ye7cU934sd59ugEpcYJsMq2pCC7tuW3iMAIu9Z1dOjm26K"
            + "QCnpD8+Fncs5+q/2Bqq8p25RtllQWvfpARGM7v//////j/Pj9RkxzP3//6/SxBY42RUx"
            + "vRXWoMW+hMmZUTZtREMLWPxKBP5QgJCRCbN2TbQAdEAgaAFREJ554InBUBN+flfw08ZX"
            + "/b0rpX0tSqktADxjqeGCHEMU4cgEYGh60ZuWZe8aBeqO5rauBxLp0zp5OE5WSr3pjWGN"
            + "1sTvOmJDJUlfSgFW4v0wZj5FBFjvxNLyWPBLlfG0Kl1JwQxDRd0WuhI4gjph0SRiRDUC"
            + "TdxB0XzlxxGPtMRR4EWJYqnvRDX/x0q1SX8L+ZvjdkCBCy05g2T1OAaQ2UuNOzd5WSAN"
            + "8ecnErwDSMgxx+8QhAlMqcu91jhepaBGCxoyFXkA2Juy/+c8QWdvbgif7eQ34ZcVWMP5"
            + "GbblKJg0m7jLA7mFHQoTDMAtAsA8SMDgtJ67/NxN0hYQSySMAZ2rZbv6zf+KTlxTPylW"
            + "DfePlrU7AQGotdypSTBtjVSwlhJuGgQjrUP1JxYEvPVO7dYS3FMJSG4XnD4FXAHGvGf6"
            + "Ic4Ib0NVS/AzoYKnNSatCKCIuJ0S9Co6LJm4nnmS3yFRcSAY6QuPoATNTQl0I40gudUi"
            + "hioeG1B0KL7n5q4UTtqKrm+qIuc99ghA7mI59yEmiBGZ1ljRxbMEWW8h7ndVY4OK3mZp"
            + "a+Qgxarj7+QoGwqBV2Dq0mHA6LXWPFJCWstz2EdVmtKfQEsNSnjdDS1l9suSLcyOAfmH"
            + "cBA6MIBXCmE+uNuXZSSHHB5mtdl/HeYY3wzg0hB4bEhkRlWEQgVY4ZzBV8Qs5JWCTqlN"
            + "A6pwWEwgQuyd8MlToTJvvxLKNdbaYJIIYvLiNoCBdHmwDsPpQvZnQ2WZM4GP0Dd6+gBv"
            + "sSWFj/KNhSawiYunBHQIgdYJR+kTHrZoNUL2lHc4odidISQHPHmg7kr//3+Yv7zZC/9T"
            + "0P5/3e1040SSMqFOx8Vh+1yM3QZETLg5OpC68ivTwwAapZNJ9maY1IPX8yrT9oATsZUB"
            + "ygVmMgKcazNDb91HDViNHyER4FlAnYIlM1ADJS9UX1viSdSESCHrrhOrAdFTHcCmo1CD"
            + "zEVGI0Jym8EDFCRqrfGxrKuSJDn/Gl+YpCxWYxdahsw0PCwPgmFuLCDlgaxGCWQ7cKRj"
            + "CjC05h6EhIWF4qrLSQsI7apiXAmUkiCZyFcTSpk4LGCaFUtsDOKizubTdQwGs0tPmOUO"
            + "X3XHCYZ4aUniJXRvd+mNyKIgmwScLx4PJ1iyV4CnIQRfVj5hkhLL+BFXpf8vcWpR+bYb"
            + "SH512Fj0FH4wuKiCFCIPzmMYWZCAiLqLIwnLL81XGKZjHt4rfys3SIeQlFsagSEIeNI7"
            + "+yH5EKdd7p4aj/Eu62QXlN7hxwdxus5EzSziPGy7nESykNAUAdy7jewUN2yhy3hrwidK"
            + "YSd5IlcifuNJmF+6qvdQYXFxTiU=";
    private static final String WV_HIBRIDA =
            ""
            + "d3Zwa2wBAAAQBAAAAAEAAAAAAAAAAQAAWR68MCapfVVoAndhdgAhFlJJRkYkBAAAV0FW"
            + "RWZtdCAQAAAAAQACAEAfAAAAfQAABAAQAGRhdGEABAAAQgNXV0dWSAADBXl5bm4+PWZi"
            + "BBMEBIjyavLBBuf0BQaoCyALtAkyC04KNA4GBMETmBMAAAABZQJACgAAKgCKbQAA//9e"
            + "/Mbf/v9H+/+d/+/lPP6H1hqx4/H/CFzpA7PEe/BhWLPJ0mTQGuXIuPP/W7UHXP83I4Xj"
            + "YCfLGPh1XD6D6w8CWZ6/Axa62f1ssd5oc8i9iHrS5oCr5u348aYefp5fEAvcHvT4Dzh8"
            + "+vAi3B94aR+GtineC8KDHet1yKEP8KhMaDdCzMLxuONiQmapLCnsTbLbh1Y3P/bwXjm4"
            + "kGwm5dJmhxc634lP5Wf+S6A3lCPC7Ap87BCN5tGCEfjRLuJfhRXAP0h5k3ZiOeoPvp12"
            + "mONfcB/ymb/aoP8vAS3j";
    private static final String WVC_HIBRIDA =
            ""
            + "d3Zwa74BAAAQBAAAAAEAAAAAAAAAAQAAWR68MGtuLaEHBAAAMeUAADHli8oAADr6b+y+"
            + "7/BwW9otZ4+OYALdNhQyvV1464o4U1OpHzXOzAwjT71+18s5slg4wdAUlifWDEym6Nbs"
            + "NyspBiUzT4f3yBNNpRe7sjP2QyXtfKWafyKxQQ7blY6SL77omWWTTovEIun1h0r8MTT4"
            + "4UZDtz3Ot5WxHZ5nD4THXaLrMHRFXtVZxOQwInxHIsyhxDHb8Qdf4eJxvcD2T2CoE4y5"
            + "OREXejNBwrutbsWgXif5BLlAKYnnYuigSKxuJQ9hNIfnfHi2ip2by6WtX5N7lXUWInVw"
            + "JXG49itDdwTTLzCSwOqLy8ITBLWNWdncQDcvO60yzdfdd0tJ7p+1DVSWfPuTVhmivck/"
            + "6MKJ1bUzcUUopNp29EE/fp9q6aNTR6AJwOTJ2GFs3lpw60DxTNSs5d1aYVGmBDE70Ej1"
            + "3TgtzuORqd5EMpqOTSb5XqFlXmU+6+Git/qldtMlFrmsZSwEtrQFLUq9iTiet4dS444Z"
            + "7z4jCiCaElg7uajers3qw1G8ttoUS/mwZZe8asOGdH2dQilqKakpWdzkLwGynQ==";
}
