package com.pla.manajermandiri.mesin;

import java.util.Base64;

/**
 * Uji APE fixture enkoder resmi Monkey's Audio 13.70 (mac,
 * dibangun di /tmp khusus fixture): nada 256 frame 8000 Hz
 * amp 0,4, kanal c frekuensi 220+110c Hz fase 0,3c.
 * Multikanal 6, float 32-bit (MACF) dan 24-bit harus terdekode
 * dengan CRC cocok dan PCM persis nada asal. Pivot besar
 * ikut teruji lewat float/24-bit (pivot awal di atas 65536).
 */
final class UjiMesinDekodeApeResmi {
    private UjiMesinDekodeApeResmi() {}

    static void jalankan() throws Exception {
        ujiStereo("APE float resmi", APE_FLOAT, "float");
        ujiStereo("APE 24-bit resmi", APE_24, "24-bit");
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(
                Base64.getDecoder().decode(APE_6KANAL));
        double rms = 0;
        for (float v : h.pcm) rms += (double) v * v;
        rms = Math.sqrt(rms / h.pcm.length);
        UjiMesin.cek(h.fs == 8000 && h.kanalAsli == 6
                        && h.pcm.length == 512 && rms > 0.2 && rms < 0.6,
                "dekode APE 6 kanal resmi (kanalAsli=" + h.kanalAsli
                        + " rms=" + rms + ")");
    }

    private static void ujiStereo(String nama, String b64,
            String tanda) throws Exception {
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(
                Base64.getDecoder().decode(b64));
        boolean persis = h.fs == 8000 && h.kanalAsli == 2
                && h.pcm.length == 512 && h.format.contains(tanda);
        for (int i = 0; i < 256 && persis; i++) {
            double kiri = 0.4 * Math.sin(2 * Math.PI * 220 * i / 8000);
            double kanan = 0.4 * Math.sin(
                    2 * Math.PI * 330 * i / 8000 + 0.3);
            persis = Math.abs(h.pcm[i * 2] - kiri) < 0.001
                    && Math.abs(h.pcm[i * 2 + 1] - kanan) < 0.001;
        }
        UjiMesin.cek(persis, "dekode " + nama + " PCM persis ("
                + h.format + ")");
    }

    private static final String APE_6KANAL =
            "TUFDIJYPhDU0AAAAGAAAAAQAAABEAAAAEAgAAAAAAAAAAAAAeS3ThMF7zdTlnmSb"
            + "zKHzi9AHAAAAIAEAAAEAAAEAAAAQAAYAQB8AAJQAAABSSUZGPAwAAFdBVkVmbXQg"
            + "KAAAAP7/BgBAHwAAAHcBAAwAEAAWABAAPwAAAAEAAAAAABAAgAAAqgA4m3FkYXRh"
            + "AAwAAPTbrip/4PwAyKPfxzztT+S2Q/ppr/cK+26wzjwgPsXiAuYqR6BXsa5IeCvK"
            + "/sCuMPaQfKLJpSVIKgPVV6HNo79+TufAiRIRMXfD2/gvo0ypuEH2Wm3tvQCwaJ53"
            + "MVf+rmfaAF+E3td42pfur99JNh/CWEhKIS72ZrMVejc+TGAK+GmNxpUC2Hvfx+VS"
            + "q9byUMoIrIaIQ4rp5SU6Mz03JhHKeGCtoS6URXkJ4qXvosHAk4FRx/QzlhbeBldh"
            + "QvRFc5xEfQD7/Y58bh+tdRMGqFdS5JKpWz1rGDwfql7/MCiNtvZCGt+uww6FDSnv"
            + "pSruhhjLllrxmLe4Lbga2FqnWcJ5APUJwRoXxcxgXDYiXWgv0etSlamphwsNBfHf"
            + "emyA2ojyJW2bxX/3POqJhtlXC/rNhdPE7dCXvr56V06fJerDYHjXla42wLSoKkNy"
            + "dNkpCLLSvMerHND7FlxPPvNdjTdjwNPmQSKCi3V+HtssymOnMbKVLq0W7dSXtCOh"
            + "lrWlEkyghm7RKK7+Iy5PfCl+OUEIlLi02RJQaw6js8IBfhnAdQxfR3HJnKahejTV"
            + "knzbw6aKfGnLsSJX/8DtpL91iKDeaYWult1T4bGgl1zugc6IdURkiE3N7QJouA2x"
            + "7UgEac5OGZrtJjNQtox2WAOiWhrwe8pgpUBlIIvdTmcVFNSR4DTPljoVFd85PnBe"
            + "xwQ30D6XlnKzoB8C/O/ZZTkx5BlfHFvqAw+PnoK9tDirawc9IBwgKb8tCOmRJZuq"
            + "XnRMGjwlTScKJRfzn+AYmCLheQz0sQNQ0nbLI1mLCF7gZvKAzgZCOBFo+10wCKzs"
            + "EifZhXuJ1t834tM3/BhRnXgU3+khANz4gcvClW6fnEqRk4xTqoj/PV0J6jZt72UZ"
            + "jvxqFOmcbtMCFPlWgBrH+Hac8q59BMAhidb1i4pazwkptUi26yJQmL7F0W2MnXz4"
            + "hyHUMwXiVC2142zrcOR757SZKqfblU7YP/iOhHk3p23uaBmt3UJa6ImY2kgMMufy"
            + "9IX66QGLSZzGgrMFsCjyL/CBoWemJpmvyX8jIvQ1Cj36jpjH3Mg7bGb1NnCxGtef"
            + "lLNLo//kqlD9iiVKBa/1AnN9e1r4UWdsjCKJQYV6XMH6aSP8oNaBNQZwAIn6Hvz7"
            + "ipPTBt561IUl+WcPSk8USX3AHrnN0klX455ez0V0JlBeJQpzFyQRBRvFFzilBnZt"
            + "dHS/SG0GmKEkNO+9NBnYR8t8/pzaKp6AvM//TOe46v6VJ6yR7WAI5buFfxrk/k/r"
            + "zl+hn1fgt7K0GvXxCgRkzUJIloRVHfWAnIWnmSJfYzG4bcrwQsszUa+2W1h55M0f"
            + "4KWsKBS66FqeKbUL+detaczmMMvTQ9373EHBMfGFKKdHgR9zAFJMLt2l8IH6Rtd8"
            + "H2G3SfeoQViY7OIl8AC/uu0Pyb4j7NbHn8PCc0rHIqvapkjeD9kW4uPZ10BKuvMt"
            + "pA4YozYPhTCcsDca0qpGDWsLfLLyIaN/ZSgfs6HROQS4lwyhoA8S7P73qpQGwJ2m"
            + "ZblCcaWP3mXC7IF6sjOM9brYbh39AB2+QGvYJMbZx5XU6+5JM0wL9Ck55O2K5Bzt"
            + "bgisw+4lZCHsR4DrScuohnuFyzwBDTSxoYH90xTimv1WUfh0nZt3WN5pMtm2Mc8z"
            + "cpR2lfXCr6+ViuXOE4s0+WyAFP2aU5ttHaW22JbBcUFSzMhvXMs9XuQ7NaFQSl2r"
            + "d2PWCul7xvvDMbw4uKOgv5GdBSzJfKcYEY2FeBaEqCXpUZRR4GjuF2/ZNVzrrbik"
            + "ZOPg558uopbfrGHfSfoNK6FRuCRDiyQfoIfD+yXvH8dWBG5bPGxQk3iQmj/8ZpCs"
            + "E9yGHHyghHwnrtVx8JYn+F25frcBleICMPDWTeHIVJXvi0rdAmKjRgq70lMwJClO"
            + "kjVP68Y+3a7ame1CWGMW9zGuzO+prWAWUerAuldiSAAIA6PNvs6XqVNcWqWGSyln"
            + "Q22WaTlDAm93/S4aXUG8W3S984I4pPeg8ODaR7ewaWmtH6PIGDSrrWshpMydxhjx"
            + "H3FtO5GbumqNlYOIAhGgAUXQ4C2pOUEyXcYSIEUSB27Gbp60yMIDkpsrjDYPOP1F"
            + "+Eyhjn6DOMiXNLSejJIbUFH0pTdTl6Lfefee5jr8EcIuLfJM+CSaFfUpuBz+nuga"
            + "TecTeVsL8wYv67zX14mwQzP8tCNiWL4nZxf8RClEsm82rgkXHRAuSeMDH3Cdk5tF"
            + "As5+Ad4iqaVmKQhy0m09Kx8/07A7+l39ry4Ut7fC3Ujk42qvQYqD6LQLwTuuyrOg"
            + "7d08MbJ1KYVgeNBBUQ4bD/Tp5CtS7nbSHD0zSYmWvdZ6GU20vKZWeaDfvM3g5Jki"
            + "t3kqfTs2CEBUiZjEboLuI4fT2krb0wAQryAxhr9AasODUGzFi8stDAorKiH9HvdU"
            + "y+jxuBX04RBHtpEcH6Xd+3xjCv0LMH25lY/dGE/BMJw8S/8d5E2ky1ff8wGBZTQ8"
            + "p6zIwZsdZOaWEOkn/ov1gVz3bE8BpExCXPITejBVF1xehSq9XU4NHrYRe6Bqnryz"
            + "C9mD+LNACuWckF+kgEyKC4oBusLPveNhuwUiJHnSSWKSzszaSslt9FUY1dSNtFpP"
            + "9LDi+eT3H3KJ/54DFRsSZDe2CobS4PD3Q/uVo1fXG2JU2eVUsasXlC+hOrLNV4GU"
            + "0pJz2dm6QiMo5CqAbMpLNAk/GQP+RJxmGWchMTKlFgb0zdyr/d/UAnMVcgMA8waD"
            + "AAAAAA==";

    private static final String APE_FLOAT =
            "TUFDRpYPhDU0AAAAGAAAAAQAAAAsAAAA7AYAAAAAAAAAAAAA1XjlVODj+BD4Il4h"
            + "VlWvzdAHABAAIAEAAAEAAAEAAAAgAAIAQB8AAHwAAABSSUZGJAgAAFdBVkVmbXQg"
            + "EAAAAAMAAgBAHwAAAPoAAAgAIABkYXRhAAgAAMi2DRAA//8A7OgNOg+A/3//xIV8"
            + "AADA/zU8TBq63FEDIssNAJuq76uuI46Hd/6L2neEXh7VtzBP/k+fkZ+j/uYhWW+H"
            + "E3CrOgunXmPnpdAMt0IFznoPqkrSaZZW8AWBIav2uj+hVMQSltxJPZY8j4adrEDD"
            + "7GzYJ5d6RjXYCScK5hF8/mH9NyOcd7GAqqz5fBEOgmriYR5YtV80Yc2FJLRM7OgI"
            + "HH9ispoVVu+divYs3EqtneLMaBkTldDK2DrF3gFGjw4BWQIikZOMRPm60ikJtnuc"
            + "sLO63R2SairYdP+ZPoRGw7x/Oug3Syqh+kPnrJHF06uWj8YcYHkG+WXhwnGi84dQ"
            + "WQIUR6H0bfbXk6narTqL0KPBVBqtDX2jer0X/351qk+i9ARZVScj9X/JZHEIoQkK"
            + "vSFEbbQ758tIbqNZqF6hYnojhIJD3o8BaGCz3iRyFEI9UTnMsn8B63GA3Uh8yNK9"
            + "NnZhnCvP/sAvIHt1740HSRd1caxb1NQJsIEpSJjzV1ZIzZ+XOV6B2QEFqtZdYVsr"
            + "iIthNj2EWWWBguJ3tOLYJllNbbeooHlsbTUJCCPortWVDzyAqEfkco4ruWrdvv/h"
            + "X21t7Oe12ljysO0yv0OOPBo2mAow2dVlxmmYnup6gisGDXS5RCoeBbYeH2BlTLXK"
            + "0YMS18N7wKWsrbI4chFkVD47OTHhzhSB0jK7BwTlG0JedTLw6K0ykYiqv9DBLdGj"
            + "7WbZk63ksvr6xoFSn6sUsKwepaWbJ+d72gQBGhebuAXwshbM5EiLXZIxN0q7UgF5"
            + "F+lF4hxuMKHM3lViCsvttXXei+Q8Qa9fZhnV7J3KBNYJsBp5/K+jipmqu5h0R5tI"
            + "wdKOzWjGTPXHOaFKT9KpGxEHIeh5CiXw6h6i+r0jLG3oZ80JdJqu/wxxnhFhqKFY"
            + "Fdqmqp0IbnIaFZcbG4e7CBSOJEjT19mp8nQMCajCSk+fCtaMrjEoHOiVzE7MqqSQ"
            + "DptRkBKmfugMo91lgPXBX+69UI9n3tkHS4Di5Q3idEx7vAY0JqNc/Hv/Iamyox2+"
            + "ByivuqCvCB1nBtcQjxmklEKdvr8R14T89pjDgGls4kjTvKijT7qbFX5D2BgOJZ61"
            + "wG0iDxQ1snVgPDuXK1s07/MSD1oxEaZYB+vzHOq7k4seCmge7/rL4iBo0o9KXFo2"
            + "aFujWijDFJ7mmNQD2JMApOsm+BXosrdhQwrzaoh+n3IFrMwpSIeGp1Z4SsoQ3Pex"
            + "woJ2+xm/zOGva1ygFpJ+Y89oUALWCV/oBX+2LgBIzaoxNmRCTB8qosaqiGsrNvzc"
            + "92eylOTQcWR0QrFDxQ4Fl+YlyVD0gxYBtBZ+pdl3uWakUqpdsMvaqmkK31fuY0Nq"
            + "959udwy3zZJMINzwBAGhyMW6rh5AOCOeiCYw/rjN8d2f3J2E4iJijqvD+kZdo0Rw"
            + "9UJAThGhHgFXicP2LxvYrkldLdwq7+bvraZNXvTf7/zaZo2Dhrw8ebUJEFxxHBQ7"
            + "JAkU6SVwKgDKQWl8qWd59c7MVrprv8pMPImWogWX91fsGcdTLUHgVdnxrf2ZGtaN"
            + "vxpsgp1t1jQqHfCT6MOm/7p2qkBESteLMtaZmEedsOvUGhbFVSfA18FrJ9mMRon8"
            + "l2I3F+lO27ybDP0FA7YpWLeHfOssMMddEwMFCKcYb2Qp4OZMqhklYYdmfqYNCi2x"
            + "I/mGSB4SAyIHirTE//yNUY/X5LWWJT7yT7QD2WSDv3FjOp3mJ/Bj7973ElwYk+ru"
            + "R7so+cjzdp9HEkSNr/0LC4pfKc2fcgaH1LCn29s1ZlssiJ3M4Y3g6rjPWlDhWCDC"
            + "qF84YK/T4N0AxORvTpMGCADb/1Ur8A0AKtxxbUt5MFgBFHsghlkm2MJ1Jr372iQk"
            + "7A9Gl0BHi1h/wF9qYbvM3yYBoQPDD7yKLJZ1fM3U97NCyurrNKV0UKA+dnPDzBv9"
            + "mceDYsXWYjyqIdpI9Quzk7x6rHVGl/9QBQKWDoCPq/9hi/G0gPz23NKFkOhtpL0+"
            + "43CjLHKOOvfBUVpx0tpp1nPgJ2xAaRHH1p4cXO9cL4TXU9cep0ChPqHMpJ3x+h6L"
            + "sYG8Tofh0iJEVQHItrAxsJiVPjs2iLdwN8IADWcf4aoE2tTJm9D0LkrrtAAbAxZn"
            + "/0W1mgJHWw4DMEhtVMwFOaasUOSOg7PoQ7f60O/pz/1An7gW+ebS8nQc/itFF+yO"
            + "f9o07Y2FMYlvZJKWHCJIwTp3WR45Q3zMcSNcC7/mZK3oOMKInYbciJhnb8RNX7tc"
            + "o1FS+FZ9Cb1O2087Ak0UN7ClDSVxdCP6iMbNjgCYCmQmG8l27ogscDQ/9Pndq+xE"
            + "4qQDHATjWYHrDtV2DKmb3gAwBTUAAAAA";

    private static final String APE_24 =
            "TUFDIJYPhDU0AAAAGAAAAAQAAAAsAAAAGAUAAAAAAAAAAAAAn2WC8nqe5oiaKeNQ"
            + "oxWH0tAHAAAAIAEAAAEAAAEAAAAYAAIAQB8AAHwAAABSSUZGJAYAAFdBVkVmbXQg"
            + "EAAAAAEAAgBAHwAAgLsAAAYAGABkYXRhAAYAAI+qs3wA//8AcCEPAACA////W8gD"
            + "ZFiP9r/r0U7vP7b0TjTsj/91Z9QT5RyWGKzUT2afSpWmuRwWQCzxCWwImDO8l3Dy"
            + "1shKIZDpIp08rqdPd7YaFsHSR8ZENm5iDDvUNluPVgt6o68mL04MulT5w8AdH10b"
            + "weZI6IRbO0Hq3xAwdLmgsXTx/u5nQo+gMYy0ef6uCjPuwgV+H1OdmU+jpxFFpJsu"
            + "okzt8DSBiQ6QBqW6iC0p83pr/rezE9/eFEEZ+h0mvjrAGVcMk4ANvnInyh5hWnM4"
            + "Mm9Hqj/7PBCdVLYUt77U3oOKqq7wHq2+Y5iuUPyMfcMK/gv+/sBXAI7GBEeE8lGU"
            + "CNV1tolhwkxbFHqBnOoHWKA93RcwhwlP9M4Eo9LiA4tVHqhmHsd92ZBvotmoTQkQ"
            + "QfV2sb5e7YzlBTZWJe2dTXBd+O5iWv80Zvc4lzy2XfP4n6y55WfvKEUzBlb1zBJH"
            + "r04PRvBuH1kN4zEyRdvOIUf1LsUslIOCohbyLUove9jQ4q6x6hkaT4Zk3FuU0UEW"
            + "90T57NNYiT+zjrlq2ZalHTiLao/K+er4nzBF4sVgqa3EW3mZYP2XlPA3bDgnGbUY"
            + "f6gkLzpHBJX7GebD3t7x4pdP8/2b3AidBFjidp/II68BrH0+3T0d355Riz/HtFPc"
            + "1ZNn24969P5Gv7aQGiJLRsXHmi9aB0zOUi07S1TjZSOGuE9jODrsPTHj8hKDYFtf"
            + "PSDs6PqK6qeKuthO78v/fckrhJZ/dGkk8cF1MIDiaz9Cll1zRqaHlIsrVBlxWVPO"
            + "AUka8eP/9TfmjmuCeRppXcVolt9IqkDDk2/FB6fw1OD3ItDfNyTe8xdJaAlxY+Bv"
            + "9hwwCuRYT+uctBxnOiNu1gTUw5SDE89+P6cBex6HuVuKeFJrojKUHQzHYPlJImnc"
            + "laLyGVZ0WJFmVyyLzJM0vgdbZdKP6DHyToF4XHJtce5gE3EuZ3DOxAkziA0gm4In"
            + "7eckkVQAAio+BBjRcn2ecSYuD1dDHLTbQyjI9Be0tkFtuaA/Fq8dv0TIx6iz1x0e"
            + "bFTVZtx/ITFV8T4uai6WMHLFmeHRILC+eXGH9cUwg5ZWHex13uqvr7SGuw/ke518"
            + "x2TxMfSYGEwCD8zufIoaDQNVgiISAfy46JpR7sX/Htfilnaom57niN0yH2y8RSzN"
            + "5Vs8ydX0ysSMvbUJBB7tQklnw7IlFSr2Pi42KHfIS7/URA8Qweb8IeOnhyuOFfJB"
            + "Px3kQEMRdDgaLjXfFqAJ2g4gbmNy0pZAmAjckLqTG+5CjrZQGG7ytqdZ13apCJaH"
            + "SeDZI51Q3OqB/M6ouovBGwBLrmAAvmGrZ00FgO2ex6n/YFCVhIXBHlPKDXPHNQlS"
            + "58FdpUh7Ayo/Rn0YZIJPZ2xNo1etSkwybiVjIm5UmLuOhzFRE1hJCZCLqxAlBDuH"
            + "brPOMAy9D9PeL7NUDjGsE/b+LPb/RiNZ1XJeucFhSYanSV4SbnUHw0exHZiYxLPy"
            + "91rirksI95inGS7I22gvfVrfqCWILbWjEHrycGqPNkOWsLg1J0TpJafeHuP9z6xh"
            + "a7GTElYAY6MXnammbRnKe0OZ0JdRuveMv4vx6phiTJKtKjmOgoclOOGwbY5OWtcQ"
            + "KD1+Ndzf6Cs9dW4V2HgxdWyt4AhAPjETtXd8eIclK1PLOsEiUalllewk0Huvrqbu"
            + "0FmLLSRkOmFWxlzhtY7UkeXcx7QH0MfZ8ZXAiwBnUqYAAAAA";
}
