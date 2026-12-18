package com.pla.manajermandiri.mesin;

import java.util.Base64;

/**
 * Uji dekoder APE/TTA/WavPack/Shorten: fixture nada 256 frame
 * stereo 8000 Hz (kiri 440 Hz amp 0,5; kanan 660 Hz amp 0,3
 * fase 0,5) dibuat alat VM (ffmpeg untuk TTA/WavPack, encoder
 * uji sendiri yang hasilnya divalidasi ffmpeg untuk APE dan
 * Shorten). PCM hasil dekode harus persis sampel nada asal.
 * OptimFROG/LA dan DRM harus tetap jujur belum bisa;
 * MPC SV7/SV8 diuji di UjiMesinDekodeMpc.
 */
final class UjiMesinDekodeLanjut {
    private UjiMesinDekodeLanjut() {}

    static void jalankan() throws Exception {
        ujiFormat("APE", APE);
        UjiMesinDekodeApeResmi.jalankan();
        UjiMesinDekodeApeLama.jalankan();
        ujiFormat("TTA", TTA);
        ujiFormat("WavPack", WAVPACK);
        UjiMesinDekodeWavpackLegacy.jalankan();
        ujiFormat("Shorten", SHORTEN);
        UjiMesinDekodeMpc.jalankan();
        UjiMesinDekodeTak.jalankan();
        for (String ext : new String[]{"ape", "mac", "tta", "wv",
                "shn", "mpc", "mp+", "mpp", "tak"}) {
            UjiMesin.cek(MesinFormatAudio.bisaPutar("x." + ext),
                    "bisa putar " + ext);
            UjiMesin.cek(MesinFormatAudio.bisaEdit("x." + ext),
                    "bisa edit " + ext);
        }
        for (String ext : new String[]{"ofr", "ofs",
                "off", "la", "m4p", "aa", "aax", "aaxc"}) {
            UjiMesin.cek(!MesinFormatAudio.bisaPutar("x." + ext),
                    "belum bisa putar " + ext);
            UjiMesin.cek(!MesinFormatAudio.bisaEdit("x." + ext),
                    "belum bisa edit " + ext);
        }
        UjiMesin.cek(MesinFormatAudio.pesanBelumBisa("ofr")
                        .contains("tertutup"),
                "pesan OptimFROG tertutup");
        UjiMesin.cek(MesinFormatAudio.pesanBelumBisa("la")
                        .contains("tertutup"),
                "pesan LA tertutup");
        UjiMesin.cek(MesinFormatAudio.pesanBelumBisa("m4p")
                        .contains("DRM"),
                "pesan DRM apa adanya");
        UjiMesin.cek("ofr".equals(MesinFormatAudio.kenaliDariKepala(
                        "OFR ".getBytes("US-ASCII"))),
                "kepala OFR dikenali");
        UjiMesin.cek("la".equals(MesinFormatAudio.kenaliDariKepala(
                        "LA0\0".getBytes("US-ASCII"))),
                "kepala LA0 dikenali");
        UjiMesin.cek("ape".equals(MesinFormatAudio.kenaliDariKepala(
                        "MAC ".getBytes("US-ASCII"))),
                "kepala MAC dikenali");
        UjiMesin.cek("tak".equals(MesinFormatAudio.kenaliDariKepala(
                        "tBaK".getBytes("US-ASCII"))),
                "kepala tBaK dikenali tak");
        UjiMesin.cek("off".equals(MesinFormatAudio.kenaliDariKepala(
                        "OFRX".getBytes("US-ASCII"))),
                "kepala OFRX dikenali sebagai off");
        // Kepala OptimFROG resmi: OFR , ukuran 17, total
        // 88200 sampel, sint16, stereo, 44100 Hz, enkoder 5.100.
        byte[] ofr = new byte[64];
        System.arraycopy("OFR ".getBytes("US-ASCII"), 0, ofr, 0, 4);
        ofr[4] = 17;
        ofr[8] = (byte) 0x88; ofr[9] = 0x58; ofr[10] = 0x01;
        ofr[14] = 3; ofr[15] = 1;
        ofr[16] = 0x44; ofr[17] = (byte) 0xAC;
        ofr[20] = (byte) 0x82; ofr[21] = 0x25; ofr[22] = 0x02;
        String pesanOfr = "";
        try {
            MesinDekodePcm.dekode(ofr);
        } catch (Exception e) {
            pesanOfr = e.getMessage();
        }
        UjiMesin.cek(pesanOfr.contains("44100 Hz")
                        && pesanOfr.contains("stereo")
                        && pesanOfr.contains("tertutup"),
                "kepala OptimFROG terbaca, COMP tertutup: "
                        + pesanOfr);
        // WavPack legacy menyamar WAV: tidak boleh jadi derau.
        byte[] legacy = new byte[128];
        System.arraycopy("RIFF".getBytes("US-ASCII"), 0, legacy, 0, 4);
        System.arraycopy("WAVE".getBytes("US-ASCII"), 0, legacy, 8, 4);
        System.arraycopy("data".getBytes("US-ASCII"), 0, legacy, 36, 4);
        System.arraycopy("wvpk".getBytes("US-ASCII"), 0, legacy, 44, 4);
        legacy[48] = 0x1C;
        legacy[52] = 3; // versi 3.0
        UjiMesin.cek("wv".equals(
                        MesinFormatAudio.kenaliDariKepala(legacy)),
                "WavPack legacy di dalam WAV dikenali wv");
        String pesanLegacy = "";
        try {
            MesinDekodePcm.dekode(legacy);
        } catch (Exception e) {
            pesanLegacy = e.getMessage();
        }
        UjiMesin.cek(pesanLegacy.contains("legacy")
                        && pesanLegacy.contains("derau"),
                "WavPack legacy ditolak jelas, bukan derau: "
                        + pesanLegacy);
    }

    private static void ujiFormat(String nama, String b64)
            throws Exception {
        byte[] berkas = Base64.getDecoder().decode(b64);
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(berkas);
        boolean persis = h.fs == 8000 && h.kanalAsli == 2
                && h.pcm.length == 512;
        for (int i = 0; i < 256 && persis; i++) {
            int kiri = (int) Math.round(
                    0.5 * 32767 * Math.sin(2 * Math.PI * 440 * i / 8000));
            int kanan = (int) Math.round(0.3 * 32767
                    * Math.sin(2 * Math.PI * 660 * i / 8000 + 0.5));
            // Toleransi 1 LSB: pembulatan rumus nada di pembuat
            // fixture bisa beda setengah langkah dari Math.round.
            persis = Math.abs(Math.round(h.pcm[i * 2] * 32768)
                            - kiri) <= 1
                    && Math.abs(Math.round(h.pcm[i * 2 + 1] * 32768)
                            - kanan) <= 1;
        }
        UjiMesin.cek(persis, "dekode " + nama + " PCM persis ("
                + h.format + ")");
    }

    private static final String APE =
            "TUFDIJYPAAA0AAAAGAAAAAQAAAAsAAAAAAMAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
            + "AAAAANAHAAAAIAEAAAEAAAEAAAAQAAIAQB8AAHwAAABSSUZGJAQAAFdBVkVmbXQg"
            + "EAAAAAEAAgBAHwAAAH0AAAQAEABkYXRhAAQAAKHTsn1o0v8A+RV0//qamsRopdqE"
            + "naBGexW80GVrPYAxIn4l9ibaEInK2HCLEPqrCxkMJ+3hEmO9HeDbqPNrSEnUqmAy"
            + "AVJXQ6sbrCVB8p1GatfsCbn1Kj0MNq76uCF/H6r+fpUK5dMKibdXj+v37kwr9De7"
            + "ThOzt+ptwpeGTwwBYmiNW9MKm+Bfgmm3LfqXheEGBlNqU0GvbixBM8gMjQXhzCWJ"
            + "sVouh55xFkx6Qabp/tMx+C7SIfwlEm49D89qZAFlMPPxrBICyk5VwzoIcuoFV9VK"
            + "0Cyy4UtN7ZxVpNZ6+w+JxyGACKSzg+GPLWneBdY3IMTzca1u0NiRNT6zlKimUtv1"
            + "3wCQWEMq4vSf2BwACUVVhZd2C1ypIerFcv+VmHrJJCIcLouDAJOHPVlVXnjR84ty"
            + "w4URJL1oxz0J7OIyz+3Bb0cO6mtmFiFtOT7YEL/IZLMBG77UsTo4pbrxjI8AAxoX"
            + "w2CuF9Cyo0Ex2Jd3yfcNoERqz0C/pDdXgssreQerVfjYI3vpESkfZXBE4fakufT4"
            + "BqXBdjg5MgqcatfCZ/eF4e0X6pHiSiiAWpPyoixhnCxJc+Ht4+KEFvKQEshISwwy"
            + "m09PfkT0ONvPTR3nqk0+4XzlcT5ThkJgrOMM2DJfxP1PJjM6nxlZ0t5Sx4EqV/UN"
            + "VuC4mwOXKH3E0Xq0c1FreAlIMfA5kA24r9bt/Ft1qC7gBhBjfrilVW9XxZaroLuc"
            + "aGuJ4o/SDM5M6W31rDdE2Di1AjZQGpqXXlWhBRVsJZkUlWslEfsmaTsDZ7monZEY"
            + "tzEhnDQaqLmkTJ7MxpUsKYi1dTgjeY9sBq/xnvvLk+mcLsGuCtcQAUpdEw1g73wH"
            + "CjFa7BZnFDs7VdNvMuVXqY5SiPtJsQKfxZ1t4bvMmAk/ke27PfIrPM9lPV42svzT"
            + "N1Y/fFaDHZDqJYmMxWEXdtgB+Ppxenfi/LZqvJgonTMqzjA2XT4cd8kC//UnuAqj"
            + "/0gV0nXfRZSsuV91aP4wWtdE3e0AAAAAAAAAAA==";
    private static final String TTA =
            "VFRBMQEAAgAQAEAfAAAAAQAA20ib20IDAADz8R8S/0Xz0jwm/6vhZ+Fvuv8k3ASf"
            + "wMjrU8C5fSZ73jPqx+T6OK9/wZ06/rIQO/5ODzRvKxxtM26ipYYeUnT1GecSwaMB"
            + "jHgW6C1PRjrOIKG1s7trpbaxyZWi+9SyspLW52ZXiIYB9/50tw3PlZrHUwWROj+z"
            + "xDmZ0iUaXCOhsmCHshFXR1LycsE9L9YhUCfPsM3v7IUTDDQCV0I4MPG9cVVGD3ub"
            + "DgB/GYISLzap6dLMfDaHplecqBunE5w4HgDOIDDiNNI0zsNscF7ZKpDYKkoZen4n"
            + "0uEb+D63FvLFnQZ/9pbhWacPxIroCMRhDiAUbBhjVXmFmsiRPeiiOmK/JRaXICR3"
            + "QwHyu17oVtAyXneJbbE9WUq0THBykIKZvkxMhIswQN8+k9PG1kR2FD7VJFgUuJGU"
            + "BIwEZk4EMTl2h8mse40/ZDqvKcpQpWaK4/bZtXWjClcq61DUaoMilPYdULzPQAo5"
            + "RlAGNGdAnZCCLlzAMdQQPXGJIMYbBlM3zWC3g8xClWlCdqhpGTWnlTQE82NGVAfJ"
            + "lhSC91hCftcDp9uaOSx9auPd3YY/eAbkJ4TxjySHKzscnOw41RVSXNgJfGYxusat"
            + "2UD2RFd1f8OEXlNIfPN5NEmdBwVyeGCA1GDCJGLHCRiQkirWlluED3Y4Aa7riLIf"
            + "IrSOjz9WMg6xYSKme1QOMe3LpBpM4bs2Dl72IOX25pZdVlGdTT/cYYToB5g5FDhH"
            + "KQycqtw2z7ZB7CxS2toLxrwm6mKLlnkDl3Ootb58FPLxaFKnCE2cHLwy5FgjkjRC"
            + "HAbTVhaztRRg2ePYzsf0jRbuai1u+yi64zdeBhljR663BGunyaSthL57M3e2d29s"
            + "fUqpi45wKFbQPGOCOWVmRRSMqrKOQx0V7toa+taNvu2nflCFXUzYpY0YNSUYxTfZ"
            + "dWo6WsLAJYlxJQjhJyrsciA/665gZbGVuLnh8m9hTLTuOhOkd4IgbCgSPZViR2Nx"
            + "bP1U3GREfWnh6PIDwcYVRMOwwT3gwmwcZwB/s5qSaa7hSKkXse8Oqqy1DO67Yy9Y"
            + "C/TG+sEy4lSb2yGRkAcBG0+KCCbOLvz3HivEWk9drrFuVg9wK5g+ZZ4JTgagBV9A"
            + "QVBFVEFHRVjQBwAAPQAAAAEAAAAAAACgAAAAAAAAAAANAAAAAAAAAGVuY29kZXIA"
            + "TGF2ZjYyLjEyLjEwMkFQRVRBR0VY0AcAAD0AAAABAAAAAAAAgAAAAAAAAAAA";
    private static final String WAVPACK =
            "d3ZwazgDAAAQBAAAAAEAAAAAAAAAAQAAMRi8AGtuLaECAVdWAwI1NT08BASI8mry"
            + "wQbn9AUGmxD7Dy8PgQ/uDhYOin0BANF6WKEkv/cQko0D532/C0Hildhxvu3Piu3S"
            + "KijhEbiDxa1AKc5OM3f2fVViH8rJ/Z05WSewxG6o9rpetFSNDL7bAS1uOJQz57q7"
            + "m4CqJK+pZcLsMo5gC9meFifZio0GN6NEfFBm8B0XfL5iiefaWzwnzeEpWAs3VVZr"
            + "IxaOaI9VrV7vbAbBOLeAhTKXdZVwaH58EN5O2r7yTh8TR1FaKZ18H+kivkbX6i1O"
            + "/MIolg7jirNCLS7TunJ5XApIMilkCpAHeYEWediO0dIU1gdBdQziZhocjqp1XNDT"
            + "8fVbRvd4Mbq2v3H3S8dROxHj58Pyzj8KuenQPgRtSdw6vaN+EhnMqDKuhxeoTCsx"
            + "jGwd6I512TLPm1yeopO8+uaY6N8x4a5i3Alf40JWEaaP3E4vQB8SkTt6K89xAIZW"
            + "w1xgnm/kMUHllL81zeQVbu7diNQ7bLl3kbqv3M1ewq5bysxTJZlDsoIFpSMfjEfk"
            + "Ch0EwNZoIBw35wqT4kMcQU7c/FSaDkz6K83tFZybpzwZbsAJOUL1Ir6dFDLBCZnk"
            + "LhGhkxFfZxnCQp/wgwYn4bwfAttNCUO4vXqe5Nqg9E+jW9TL5+Ohur2lk2me+lK/"
            + "pnklq9XD6USFb/CmztEA2AaBgzxOG5olQQXJkldPNfG4Gt9qh0x+x0CUJX3Tuoy1"
            + "KsLML9lqFh/xnByqDicU15yu5KG24M8nPMcAPrIiGqrpV3ZiPKX2j9jJPF/vbbKw"
            + "12xUGQNBsL76oc72BBeV0SV3WQIFb9jPEkKTwr4QqAAAesPkWZr0O3VOvBvwM4XT"
            + "3FWyeI/ojmGXs8pJammDbstFMQOOWU5PTAEHkIHAXjiwmSHVK5S+kxsI7BQ2XfGP"
            + "F6hrEQg9OjojxUm2QeOV29QaF7AMDxvGwUORQ0gTAlw9IfMG6PfgRoS4C5t6fGOj"
            + "RpdG+ToCj3CaQSaloLqwKFtOgJHjikQ5Djp6JgAfQghrB+0pjGIDg/jmCOLreGDN"
            + "TJeSb2lCHbEfBVMDonLEAUFQRVRBR0VY0AcAAD0AAAABAAAAAAAAoAAAAAAAAAAA"
            + "DQAAAAAAAABlbmNvZGVyAExhdmY2Mi4xMi4xMDJBUEVUQUdFWNAHAAA9AAAAAQAA"
            + "AAAAAIAAAAAAAAAAAA==";
    private static final String SHORTEN =
            "YWprZwL7sXAPnySrKlSaNRpJBIBAKvQatRbNbbpIIhAIBAIDAIFAKBH4BAIBfYBA"
            + "IJAIhALJYbpYYBBIBAKuAAbXCx05LfjoWXkFuDKw5sXNyZbldnUNeQjzwabimQaz"
            + "DeAXhnqBIem6bnWU0oAmnM3vmB1+bTW6aekZgqJmRoSN+xiqIRykxYyx1rf5JXM0"
            + "ZwBMlZF3VzbyN5JXOIvBksOARmkJLC4BjssYqS5CNMVJv1NCJMxYKdItNRNcfnDA"
            + "8b4DToUAmU7c9NzSHXp8vCm781llMdpt53yEkNh2eLcxuUNjBWIbhPIULH8a5Klj"
            + "k2tm1sscuSv42Fj5CbhCsQbGDcoW5nZ5DYkJc72m0pjmss3fl4V6fSHZue55lOKA"
            + "Rp0N8BgefnE1ymppFYKSZiaETfqYqSEapL2Mcdi4ASWDNIcAjJYReFc68leRVzSL"
            + "uZKzgCZoySut/467GSkwQjjFUb9jQkTMmCrSNTTTW35swOm9805lAFlN3OzdEh56"
            + "gLwxvANZhTIabueEhFDXdnS3KbkzYuVh24PyDCy/HOSxY6NrhtcLHTkt+OhZeQW4"
            + "MrDmxc3JluV2dQ15CPPBpuKZBrMN4BeGeoEh6bpudZTSgCacze+YHX5tNbpp6RmC"
            + "omZGhI37GKohHKTFjLHWt/klczRnAEyVkXdXNvI3klc4i8GSw4BVZTScjtsGMdql"
            + "Kv5aBdY+Rt5Rm4Kjha+eMu3VltjFKVZbxe+fb9SJfMKGxcafukASfOtmk7MuckHF"
            + "EhlWK5RMqLqBEgSPouKl6Sly6yRx01OBonYEfwuuEmZRkiFJTJFZLqZL5VcZIaMA"
            + "QrC6ETiFnicAgwv+5clKBa7vS7+hPnRcAKQzDpX28NvOpbPKe7LPct55O1RaWKsD"
            + "Sxhi3huapZTK3rZ/mV1LN/RYGLCjhBrIywtjJWtLL7nzv3wXNGBVQLUDud0kt7sn"
            + "5TlLa70v5NrgMJRRyLhD619ypCrpZP1LlZAXQkZpSyYTcC6MQykbKQeqhkuEuqkX"
            + "VLHhpKGxJMLrxIWT3oNSZKRqS6ySsVOuNKkHEQQumE0JX2lxIeJBTLmZPLW96Dv9"
            + "J+aLihRKX+KrHq17ZLdJS/Y7bSPYh4QLWhUuZ4L5HFt0/LOpWPay8fuy5xoLFxXq"
            + "bstGGftuLK7ZY5cjdr+MhqmKwBaCdZOR15Nm3KjZa9eMe3NlxjGKVhbye+vcFSFf"
            + "LKGpcZfuUAOfQtnE7QudEHJEilVq5JMpLp5EfSPYuSl8SmC60RyE1SBmnXkfsutk"
            + "mVRjiEpTRFaLqhL6SA==";
}
