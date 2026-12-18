package com.pla.manajermandiri.mesin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Uji RAR4/RAR5 berkas dan kepala terenkripsi sandi
 *  (termasuk sandi panjang rar29); dijalankan
 *  UjiSisaArsip.main, fixture-nya di berkas ini. */
final class UjiArsipEnkripsi extends UjiSisaArsip {
    private UjiArsipEnkripsi() {}

    /**
     * RAR4/RAR5 berkas dan kepala terenkripsi sandi
     * (sandi SandiUji123): tanpa sandi perlu-sandi, sandi
     * salah sandi-salah, sandi benar isi sama persis + CRC.
     * Fixture RAR5 dibuat rar 7.00 asli (-hp/-p, berkas
     * terkompresi + tersimpan + kosong). Fixture RAR4 adalah
     * blok RAR4 polos (terkompresi dari rar CLI lama +
     * tersimpan) yang dienkripsi AES-128 sesuai format,
     * karena rar 7.00 tidak lagi membuat RAR4; kebenarannya
     * terbukti diekstrak rar 7.00 asli dengan sandi yang sama.
     * Diakhiri fixture RAR4 sandi 29/40/100 huruf (rar29).
     */
    static void ujiRarEnkripsi(File kerja) throws IOException {
        StringBuilder kompres = new StringBuilder();
        for (int i = 0; i < 60; i++)
            kompres.append("Halo Bos, arsip RAR terenkripsi sandi.\n");
        byte[] isiKompres = kompres.toString()
                .getBytes(StandardCharsets.UTF_8);
        StringBuilder simpan = new StringBuilder();
        for (int i = 0; i < 19; i++)
            simpan.append("Berkas tersimpan apa adanya untuk uji "
                    + "enkripsi RAR.\n");
        byte[] isiSimpan = simpan.toString()
                .getBytes(StandardCharsets.UTF_8);
        StringBuilder halo = new StringBuilder();
        for (int i = 0; i < 10; i++) halo.append("halo dunia\n");
        byte[] isiKecil = halo.toString()
                .getBytes(StandardCharsets.UTF_8);

        String[][] fixture = {
                {"RAR4 kepala terenkripsi", FIXTURE_RAR4_HP, "rar4"},
                {"RAR4 berkas terenkripsi", FIXTURE_RAR4_P, "rar4"},
                {"RAR5 kepala terenkripsi", FIXTURE_RAR5_HP, "rar5"},
                {"RAR5 berkas terenkripsi", FIXTURE_RAR5_P, "rar5"}};
        for (String[] f : fixture) {
            String label = f[0];
            File arsip = tulis(kerja,
                    label.replace(' ', '-') + ".rar", dariBase64(f[1]));
            try {
                MesinArsipRar7z.ekstrak(arsip,
                        new File(kerja, "keluar-enkripsi-tanpa-" + label));
                periksa(false, label + " tanpa sandi (seharusnya "
                        + "perlu sandi)");
            } catch (MesinArsipRar7z.PerluSandiException e) {
                periksa(e.getMessage().contains("kata sandi"),
                        label + " tanpa sandi perlu-sandi: "
                                + e.getMessage());
            }
            try {
                MesinArsipRar7z.ekstrak(arsip,
                        new File(kerja, "keluar-enkripsi-salah-" + label),
                        "SandiSalah123".toCharArray());
                periksa(false, label + " sandi salah (seharusnya "
                        + "sandi-salah)");
            } catch (MesinArsipRar7z.SandiSalahException e) {
                periksa(true, label + " sandi salah sandi-salah: "
                        + e.getMessage());
            }
            File tujuan = new File(kerja, "keluar-enkripsi-" + label);
            int n = MesinArsipRar7z.ekstrak(arsip, tujuan,
                    "SandiUji123".toCharArray());
            if (f[2].equals("rar4")) {
                periksa(n == 2, label + " jumlah berkas 2 (dapat "
                        + n + ")");
                periksaIsi(tujuan, "data/kecil.txt", isiKecil, label);
                periksaCrc(tujuan, "data/kecil.txt", isiKecil.length,
                        0xBE6D774CL, label);
            } else {
                periksa(n == 3, label + " jumlah berkas 3 (dapat "
                        + n + ")");
                periksaIsi(tujuan, "kompres.txt", isiKompres, label);
                periksaCrc(tujuan, "kompres.txt", isiKompres.length,
                        0x215AFADEL, label);
                periksaIsi(tujuan, "kosong.txt", new byte[0], label);
            }
            periksaIsi(tujuan, "simpan.txt", isiSimpan, label);
            periksaCrc(tujuan, "simpan.txt", isiSimpan.length,
                    0xC0180634L, label);
        }
        ujiRar4SandiPanjang(kerja, isiSimpan);
    }

    /**
     * RAR4 berkas terenkripsi bersandi lebih dari 28 huruf
     * (perilaku lama rar29): sandi 29, 40, dan 100 huruf.
     * Fixture adalah blok RAR4 tersimpan simpan.txt yang
     * dienkripsi AES-128 dengan kunci rar29; kebenarannya
     * terbukti diekstrak rar 7.00 asli dengan sandi yang
     * sama, isi byte-per-byte sama dan CRC c0180634.
     */
    static void ujiRar4SandiPanjang(File kerja, byte[] isiSimpan)
            throws IOException {
        String[][] fixture = {
                {"29", FIXTURE_RAR4_SANDI29,
                        "abcdefghijklmnopqrstuvwxyzABC"},
                {"40", FIXTURE_RAR4_SANDI40,
                        "wwwwwwwwwwwwwwwwwwwwwwwwwwwwwwwwwwwwwwww"},
                {"100", FIXTURE_RAR4_SANDI100,
                        "vvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvvv"}};
        for (String[] f : fixture) {
            String label = "RAR4 sandi " + f[0] + " huruf";
            File arsip = tulis(kerja, "rar4-sandi-" + f[0] + ".rar",
                    dariBase64(f[1]));
            try {
                MesinArsipRar7z.ekstrak(arsip,
                        new File(kerja, "keluar-sandi-panjang-salah-"
                                + f[0]),
                        "SandiSalah123".toCharArray());
                periksa(false, label + " sandi salah (seharusnya "
                        + "sandi-salah)");
            } catch (MesinArsipRar7z.SandiSalahException e) {
                periksa(true, label + " sandi salah sandi-salah: "
                        + e.getMessage());
            }
            File tujuan = new File(kerja,
                    "keluar-sandi-panjang-" + f[0]);
            int n = MesinArsipRar7z.ekstrak(arsip, tujuan,
                    f[2].toCharArray());
            periksa(n == 1, label + " jumlah berkas 1 (dapat "
                    + n + ")");
            periksaIsi(tujuan, "simpan.txt", isiSimpan, label);
            periksaCrc(tujuan, "simpan.txt", isiSimpan.length,
                    0xC0180634L, label);
        }
    }

    // Fixture RAR4 kepala+berkas terenkripsi AES-128, sandi SandiUji123.
    private static final String FIXTURE_RAR4_HP =
            "UmFyIRoHAM6Zc4AADQAAAAAAAAAhIiMkJSYnKKE+BBIrWDyJo128JzBs/4/BG/H3"
            + "RI9YTY7uLtjKccujmeIQTPoyTdPKbxfk64vR1ZCEBpHr5UXPIMRf7Qjkp59Vufjc"
            + "WEGAIJSvbypDa+MgTolyW1W1EdUI5ZMRUWaYgjEyMzQ1Njc4P25Nvyv6PS5CxFy4"
            + "xTVwMWcwdSug0+Y/gZlmX5wk7SD/4DzPXZ6XWK10xErgGwj2OnaXHxQTzcV/iVOw"
            + "4SH4Ii04XL8ll6Bw3QQclEful0aACpYcfNcx1qNqC0BTWF+GRSN97nfPtjydhFY5"
            + "NCZ2EKRc+JYMKr1VzhZfa9w3JWsOijC2n8OlQVpqNvt7ZFVMHkVDAPpdCWwykh24"
            + "+l2v5uIrtTP5MFWde9BD0+O2NGnYScLlVWTYVuMRBm2GtLgfRCO9sjEuyosykRuO"
            + "YeOBT02C0xUbbaNO7aMGXSP3wRr+KHAIcNAK+z3kb96O8c3gTsxdT1YsunXPwWqZ"
            + "3dNqoVopPX4/lDopiCsoudaVSFsfZqMV59mQM/U1ZvhkezzFfv3o81zlvYze+bi7"
            + "/+zDGO+AR6d5nHvJU4rJ911QGENqhqmTFGqV2XEwf8k0ucMPhI8zSZdY9k5egSzz"
            + "R5twfKAvfYmItwBe242in0Nl/uGnENzf7jafPibkImWF8SkYJa9xJkVqgnCX+OUo"
            + "6xaL/iGHJIcoa49YMGg4wkCblAZJnXgHljOF8NviLUfeu1zh60Tr137jIRvM1GEE"
            + "0ULeqFHD6u6qK85FFTleUemlU9cOuEWmdsBtl4jZoiNcW7CwahroTEmnfb0FHwrs"
            + "tGGY4Dgm2PuHP1XK2eeL4mfx8rOl8RNiSXg5w3ewWumOOxw/w0Hrpa7+dpYXZ7ba"
            + "mPQgTjiiukprWOKSfvSipMTnpqYDKgOz5Ux5CIK4uccCaZiY3outfX+G/qSUnp3k"
            + "+LkB4qQuwg9+3JS9puv+Ca4DX3R9qyUwdgsjCNDfYSM7E+WRvA+ATAQxKH82CBdw"
            + "KGEORtZhl6C8BMAscwP3AsgNFUL5AVDKSUyHChtizi7U5qu0fMjEJJkP0lyoCPm9"
            + "3V5qXcCVDZdQO2JqjpxBRhvr2bnAb/vaz6Gk0v2/KRl5FdU6dzlNiqXuD50/LEfx"
            + "5BqcI/NnmSDBydt/GZACrE0MqH94ViwLLNYjSmUyn2j7t7hfWKZh848W89yLBtYx"
            + "a/lYIg4+2tToFmrWeNGJd9UNtNZ3qB/Cr2NFk6FQQGVphATMsCQY1nVSV81z/Nhb"
            + "E6Pq2zBWtOgowswxNZHn6NMoyVfXszMV1uHnPrUWNJwvMazih3YlZn/m6snxZE2X"
            + "03yyLzAvXX4aQXGCTr/sakKQaP82eEEcXpXYiOScDRBTECB3R3PNze5k5butIx2P"
            + "VI77P4ciWPI8/GjlrGKamCVEzovrpgRUj5qEiisumvWggu0gHZgfN7ZnKY6rRY4r"
            + "UG+pFB6S+ncT3joJU6Wfkwuxe7mIhlYUHiAQowOmBDddXwUJXu3fqQbOC0OeedP+"
            + "F+iaEAML9vJ6wNGvGFQ/KdMG8GbM/ZN1rqiG6My97+YuJ2tQQUJDREVGR0imHfr6"
            + "FeMLAW/7/P5Lr3gE";
    // Fixture RAR4 berkas terenkripsi AES-128, sandi SandiUji123.
    private static final String FIXTURE_RAR4_P =
            "UmFyIRoHAM+QcwAADQAAAAAAAACI0HQklDsAIAAAAG4AAAADTHdtvoM9kl0dMQ4A"
            + "sIEAAGRhdGFca2VjaWwudHh0AQIDBAUGBwgAsMY7E1W5+NxYQYAglK9vKkNr4yBO"
            + "iXJbVbUR1QjlkxFRZpiCgtV0BIQyAOADAADcAwAAAzQGGMAAAAAAHTAKALSBAABz"
            + "aW1wYW4udHh0ERITFBUWFxgtOFy/JZegcN0EHJRH7pdGgAqWHHzXMdajagtAU1hf"
            + "hkUjfe53z7Y8nYRWOTQmdhCkXPiWDCq9Vc4WX2vcNyVrDoowtp/DpUFaajb7e2RV"
            + "TB5FQwD6XQlsMpIduPpdr+biK7Uz+TBVnXvQQ9PjtjRp2EnC5VVk2FbjEQZthrS4"
            + "H0QjvbIxLsqLMpEbjmHjgU9NgtMVG22jTu2jBl0j98Ea/ihwCHDQCvs95G/ejvHN"
            + "4E7MXU9WLLp1z8Fqmd3TaqFaKT1+P5Q6KYgrKLnWlUhbH2ajFefZkDP1NWb4ZHs8"
            + "xX796PNc5b2M3vm4u//swxjvgEeneZx7yVOKyfddUBhDaoapkxRqldlxMH/JNLnD"
            + "D4SPM0mXWPZOXoEs80ebcHygL32JiLcAXtuNop9DZf7hpxDc3+42nz4m5CJlhfEp"
            + "GCWvcSZFaoJwl/jlKOsWi/4hhySHKGuPWDBoOMJAm5QGSZ14B5YzhfDb4i1H3rtc"
            + "4etE69d+4yEbzNRhBNFC3qhRw+ruqivORRU5XlHppVPXDrhFpnbAbZeI2aIjXFuw"
            + "sGoa6ExJp329BR8K7LRhmOA4Jtj7hz9Vytnni+Jn8fKzpfETYkl4OcN3sFrpjjsc"
            + "P8NB66Wu/naWF2e22pj0IE44orpKa1jikn70oqTE56amAyoDs+VMeQiCuLnHAmmY"
            + "mN6LrX1/hv6klJ6d5Pi5AeKkLsIPftyUvabr/gmuA190faslMHYLIwjQ32EjOxPl"
            + "kbwPgEwEMSh/NggXcChhDkbWYZegvATALHMD9wLIDRVC+QFQyklMhwobYs4u1Oar"
            + "tHzIxCSZD9JcqAj5vd1eal3AlQ2XUDtiao6cQUYb69m5wG/72s+hpNL9vykZeRXV"
            + "Onc5TYql7g+dPyxH8eQanCPzZ5kgwcnbfxmQAqxNDKh/eFYsCyzWI0plMp9o+7e4"
            + "X1imYfOPFvPciwbWMWv5WCIOPtrU6BZq1njRiXfVDbTWd6gfwq9jRZOhUEBlaYQE"
            + "zLAkGNZ1UlfNc/zYWxOj6tswVrToKMLMMTWR5+jTKMlX17MzFdbh5z61FjScLzGs"
            + "4od2JWZ/5urJ8WRNl9N8si8wL11+GkFxgk6/7GpCkGj/NnhBHF6V2IjknA0QUxAg"
            + "d0dzzc3uZOW7rSMdj1SO+z+HIljyPPxo5aximpglRM6L66YEVI+ahIorLpr1oILt"
            + "IB2YHze2ZymOq0WOK1BvqRQekvp3E946CVOln5MLsXu5iIZWFB4gEKMDpgQ3XV8F"
            + "CV7t36kGzgtDnnnT/hfomhADC/byesDRrxhUPynTBvBmzP2Tda6ohujMve/mLidr"
            + "UMQ9ewBABwA=";
    // Fixture RAR5 kepala+berkas terenkripsi AES-256 (rar 7.00 -hp), sandi SandiUji123.
    private static final String FIXTURE_RAR5_HP =
            "UmFyIRoHAQBM9jBwIQQAAAEPTlWxUNfuNyr4eV7zN3YbJo9TFjL89XkEwsBVo7N7"
            + "263JxApUtDBwchrK077lhA1khQFAR7MTSRKaDQRlldNxMqMrB23PxN64X8Ypshd1"
            + "HZ0isoMzRmFpAplYY8CijNxzmy4UpaxdAmWZ/Z00qSJxGIN8qzEaciWDdFJTbi9+"
            + "BgOn+8JkcQvj+6lQudWxj9GFLT/jMfZYm9pnkZjxS20OspVn1rmVpZc2x7/xY+49"
            + "Kvg5xSfHU6Q/KM3JD7HY5QST7w0R/CQiPLKCk8yHIXKo+szc3ZvDkNZ598fcFkOF"
            + "7eRlxCTs3L/0ivc8GfcsMUfQY3Fc07d0/jmWhhIEoZMpw/2nefIjlf6RdpjXxHby"
            + "tC/eIzrgPM8Pbz7g9ub/NPpLNm2N23pZ66X+XKz3LPuzjqcohgBUFgzaVTfd3AzV"
            + "/I4auoVYyK2vvcbEjvKBm+bO9SMSnquAkDWrzL2yop1Fznl+T9F3Fu5P4iQnsMSF"
            + "4JLKcUxpIggqaVBsyRU+VCr+V6P1wBFlyeVp/Y0ygr/hjDc/EcGEh47gd8dBzOSn"
            + "/RENAc/G3BGI/3yyCeWF2GESXOL948IrmPdKnEROlowY2qrAxiFU7Qho5qE+jlLv"
            + "bYCIgBaFnzPoXOZz64KGw0k6V4R80aa9/zhqz7WrRZUIBgwV+03P49IkfsmAUefL"
            + "R5/Y8Yad0RceLCfQ2IgFWktVJCpGfv7mlmpG6ofaY0j5HjL74IdRsWRHPVGil/2b"
            + "wfsVxvQ8bb9f2Xlc8EzTFox9yy5hM0CTdMjR6m3e7fPYbqFzL53XM9+TaISBZAlP"
            + "U2IlGggqlWAEH9QAeMVVQXUAoPokbnTvqZjYCBoEJhGFen5y/gjW9SIOFmqKco6r"
            + "7a2cWQJ+SNiM2OZnouO0n2BSxDqs+RpsVe2R0teIjmSqUFC5gsc0JMcpBm8ZhL87"
            + "JQpqToZwxYh/UYYxlZoetGORIvbtkJVdL1uXF4AQ7X/4ZPMpIkphi7iAtyA4vUX2"
            + "XcN2n9Cu3bzSeXyWe0oqB5ujMUJidwH8GacIV10bEB+g0GiDq/ErFnQerDYQGY9+"
            + "1YH3f6fj8nqLBfhA0w+kYk4lUeXAHDNYX9jZb64fI2D8YsGPqsVWyODJ2D/A4V/Q"
            + "8fxzB3OrHfHr0t3x2eKoQ9IQ809sqZ0fk0m7DNbrt5iOPfaMSaOIXnBpPUlZt4hb"
            + "V0Qk0/aj0Z1aPZdeOegs6wKUP0KBjRgJGJ7mp4e5n+jyXBFkjUk74LCJ7uY6e9QW"
            + "h6FVzItBuO8kSwPyxh5VJN7Wq8EwvvjxD+YzKWx8UbpvxI7z6U/liv5jztBvboYR"
            + "B0b88nVRKzoBGwi8nqq0kE8nw0BSJg4MBG/QyZ8TtP768EIkVZ9zWPHf4ZgmHdcU"
            + "E3uTyNK0e322kBEYp+FYYah6dFrOHzwy1i2NL3wgOO32KYmK3v9h06sbhqo0bU0k"
            + "/jC1RfGaa6Z3V43MEUUFVaDARILzw0JOkHkLpmtyyQblA0ln6bH2TJtp6e20JgYr"
            + "ol6s+QYQPYVBvbe4OmHZakR07k5ms08zfKkh8x9akVyWm+zwbhsR5UwE521m9VJx"
            + "rvmSQIcvpuf66oeIuHsYLlKUsSwZJrJ3VPhWFeg74oSU9QuYFjN8w6EA5zAmSG1d"
            + "lUOm44l9KVNkDifW9ZmvmJWu7Tw1t7g9OgGq/lg9sF8XK0JMk3Y9afRzmKkRyg3P"
            + "3qZrEVTfrhQu/qPDipx/4ZrL6Hx/7iMHg+wVQzVswGSiPkm7/mW/G1VY9wIYieCb"
            + "idNAO79m8aPBexO8KHcDymx38PXsyJqX62g/J5OWvX7caYwzK4KidH9nZhLV1/4I"
            + "dL2k3PxdHvTEvlsXZRddq2vjhnILzj+7BtumZvSlCA7TQl5rzoQ9WOaT/c3HxjFz"
            + "EikOHSpRvpnNM6QjEYAdAOUW3x9itU4beXhAIGniyQUaxoIO/kVMqiTJv7Nn5xUj"
            + "pcnvscPPzKsc+cr4Poc=";
    // Fixture RAR5 berkas terenkripsi AES-256 (rar 7.00 -p), sandi SandiUji123.
    private static final String FIXTURE_RAR5_P =
            "UmFyIRoHAQDz4YLrCwEFBwAGAQGAgIAAHK2oYFoCAzzAAASkErCDAoJvOsuAAwEL"
            + "a29tcHJlcy50eHQwAQADD9bwNVKfCP3JoGZgE+YxL8LYkyLiRGdaareOTdnp/b7D"
            + "fglZg2oM6I7qFg3QCgMTWw8lax/RxQuQhdyZXOVAySbzhx+TKIAMsd9hX121nqkd"
            + "Dai/5VE9DoFfVU/UoWpAHJAMGVcv+XXxN3lJt0DVSA2Pli88F91Fvp+JYFkCAzzg"
            + "BwTcB7CDAm93vMOAAAEKc2ltcGFuLnR4dDABAAMP1vA1Up8I/cmgZmAT5jEvwvHu"
            + "opz8WZdHKGouJQfIzXF+CVmDagzojuoWDdAKAxM0ESVrfrnRBl3+DcjjvZeiOJPv"
            + "7WVsi439PFX/RNgavfon67JdVQgVfQmnE/h1bqcrW8/ZZ7QtWu0z9AIjYikIcfRL"
            + "5uO5xx8uw7xgLyiJNLThVrMhT9t5650httVqheDgUzMj8wcfBHuJHOaHx3efU/GV"
            + "LA8lvk0V0Dri6EoFXeo6XIqAPsO/A+81hCkbpZ7v7GGym2TdE/ZVpMSkUY4xCEEJ"
            + "AxU1i648R4huhJPeI3LWRnrUlEOmAocwzOv5Oha+e1QOvLMPPxwTSMn/cFooHgxl"
            + "BlxpG+oIBJKgINzVntjr4FTkFo90XSCfcl5lcNhfjk9z/YMD6HPqMNC5UmNt5fPG"
            + "t9DDS+WOQbGWUe53w1zsYYckCpKVe/b1DBZenrolMJJdXoZmDlMqDwIjOC5YdpDY"
            + "quBQ81B6hgmvYjgz0OnEUrZ+1S1kQwDFFGHaok547u5nCrxLyi/9+Pzr5JRvgAvX"
            + "Pk1MUGSffNuY0mPjo6alUcVfEKuLK+i/8F8GJlkgBwf8mBkFkTAIx5vWBY3a/iNk"
            + "fqN7cm7XQH8YGn0ndkVQLyzt/O3DSVTASBq6K92gqJcC7BegGbtsJZLyKsAquo+b"
            + "DIhWci/7rVtY2sslZer++MyuPmPK2Wo+xfhbOGCvoqI9ajJhjWW1ZOTHEHjyo/l9"
            + "cDBGq2tMgLyxB9I4Q6a7EGKBOf5GBMz7/QKn1eIhDnwkYPX1W8daAJp+bJfOUIMV"
            + "uBt4c+xPWwBLEDwcU2bALwpjzIjioMYnjMDgXGNjAXdnm70qGvW4e0SXm07CLR+/"
            + "kKBoIF0HjwGbs0q4jkk9trF6IjvlB01BLUdCB3k0tHdXg7lrmNACu28cISW8zFWt"
            + "K59zOfrPFa+jRKahBFBqK37Zj26muzhQNgfsw6I9KX1Ux7Mprw1ioKoSVDwRbykQ"
            + "CJefloP4LGKHloAa2Gh/du7g0EVRyoqYhgjH3cun79EhHQ7ybIrCQjLvDt47WQXn"
            + "3S3oy2fb2k537mxoGs+CICCVZ54waTXs2IAXNECZfydEq3JrZOr/YGqv/u5zY9b3"
            + "EqgII0knqOBHqs+4OhUBjp370CaLzjv3l2bDdOWok7WlSYkk6NvkfNGV34/UTrKV"
            + "ib4H+XDaRy4OP4BCwF2psHYWtHZdsnePEEkL4kbgg8FbOB2Qq03GMZ0ve7AdozUk"
            + "j+cK2dhVPb4sqroxN3Ev2NynuE5pGUMPqZ9PjKgeGw6LlMi9s5JqyMBT6F1EOSNz"
            + "bFcR0a7jLB0iYuerxt06DyEbbaW8yCZUykL/xRTwusaItD8COZ+VNVIOxR1YIt0F"
            + "vTAQe4UoKw36yM8bPHC6am0CGN2KoF84YlkCAzyAAASAALCDAnZd3eOAAAEKa29z"
            + "b25nLnR4dDABAAMP1vA1Up8I/cmgZmAT5jEvwvT6xL4g0NlEByIA8hQ2wpt+CVmD"
            + "agzojuoWDdAKAxM0ESVrfrnRBh13VlEDBQQA";
    // Fixture RAR4 berkas terenkripsi AES-128 sandi 29 huruf (rar29).
    private static final String FIXTURE_RAR4_SANDI29 =
            "UmFyIRoHAM+QcwAADQAAAAAAAACC1XQEhDIA4AMAANwDAAADNAYYwAAAAAAdMAoA"
            + "tIEAAHNpbXBhbi50eHQREhMUFRYXGMmZgDVhn6FNqUUa3jAL0Vocx1+Vdmn7UCj4"
            + "D6ybEE4az2cn+NMN2I3wBhEUWi8lQDt4YS5q6tkil8Ays3qgV67+FlgOJW/hKDXk"
            + "doZqwq5/5Keqi6J5zc7Ty5patwhgLSRbPMnhNAjVreQsfnf+TTN6qjPW2IVy0CQd"
            + "gJLGh6ZejxwJr0pg8XgSB3yYD9dcb528r4HquJkWVg8JcNNDUrk+8AHOK3ENmI7I"
            + "K3iV+TBXkcFzT4WXDpQPBQMIUdCqokG/Tot/Bpbk5BAZR8nOq+Re7wMYSbMCalwN"
            + "PqdD9V9G1QKobdiDsv/431U6XPA4FKtiz0LNLeSyseN+Pb7RbSscWwWGbEkuQafK"
            + "9wDA4OXqFNatWaR4x7Rg83psnYjl9Ldi7v3aD3o4LKcygsPScnSzqY5u0ClFamvE"
            + "Br/lrFlcH2EHibDtenwQjlOE+1y1HzTjfJ5hblex3a/SDr1RXWIjXRpoVCfYLnpD"
            + "DY3XzcqTsfUy5G0Dv/fvzaubpDtQKLHqZEgc+sBCOQXZNkvs2Cn/nlYqsKMQ2FEM"
            + "OPMljFozamcO1FDgiVKUYC6zuGcH0DTBmxa8Fm31g/sCiR3bWD0/KV0LsQV6oV18"
            + "MpR2g7/X0EXVs9z4vTv5SSmViyMui3NoufHDOC0D/XAfgQzud4Kk2a+UkxHr5PMV"
            + "JIbghb3w6NO952SWhaAfuXkonID9jhFGf5Y4dD14nI/PqnT8msOWMZpI3V79ytQw"
            + "f5J/EKbxzDojcG0kN0qPQ4TJBcuaKpDlIj8jUxPerePihc1Z6XHtEFmejtqxZrJC"
            + "B9PmatYtTQtE8FQa105cs/I07cE5sRnbAvH4rfPdzq5Yoi34Ql9Kdkts35b5JC3m"
            + "yzLh68FfJbmGwDLAF3QKrT9KE3HWHbI1dzzJQFzI9GkERCZpEN9dZFM/18JaJ/AU"
            + "F3Hia8CYeoZmZ0bxQpnrzgR3zeNb6/G3cdOkVmUqiWn24o0lFOIb+kRU/bOvUu8O"
            + "QFNVWqNr9gCe7he+9qSf6h4EawGBcQnD5k0qwUpzgVdps61zyeTNlPQ1olV5Q6+q"
            + "U/w2jOc1yf6tiCmaP4xq+4QuCSE9UXdqqZfL959G0LmMLlSke3enUXZsMlIzYHqF"
            + "GvP5vG/vWkyUJ6y1WEcl4h72pBdLcBY4yonLY4moq36Z2Khu266l6K0z8xjfdPSl"
            + "FfMuoRztFXL+f6exQ4cVSc2fNJMLD3a/mBb1VMI8Qv6DVPif967mvNiVRz7dGGCE"
            + "GA2thmYX7TlKOgl/h2B1HcfqyA/MoMiCrpBNYavVnOPs2ogIJpImsf8sR7WQAlG4"
            + "jXiQ7yZ+xD17AEAHAA==";
    // Fixture RAR4 berkas terenkripsi AES-128 sandi 40 huruf (rar29).
    private static final String FIXTURE_RAR4_SANDI40 =
            "UmFyIRoHAM+QcwAADQAAAAAAAACC1XQEhDIA4AMAANwDAAADNAYYwAAAAAAdMAoA"
            + "tIEAAHNpbXBhbi50eHQREhMUFRYXGBik8usIr6OtSO95T6oWjvoRNUkvJwcwpUYL"
            + "qUMJx8EFmvVNi9fc0v+PH2Hk1CUUggXys37uq9WgWU5zSBN2jUfK//vTpnugA4je"
            + "3FPVqCq0BywGwVJuCiDC/izIhcmRGp2+NZ+w9c7CqQU+NfZ2z1zpCAvaW57AkPAb"
            + "wOkBntL45VCaIqtcul/8vpQqe73UxH6CIZ9v0g7FlsjbgVKpRpfjdFcXG7vlhNdU"
            + "Sy1fB3NiQmZrX4XRurVeX8BodNQAunNwAFy+pBV2eaH0Vf0TX/I6yQZLOOAESvAs"
            + "gWu0jBp2xH+gn60xHk4lNXm4wtlP+E9wPy2777JO09GI/h+u4tpg9ijkR0kiAqAq"
            + "67M8FyUiSppJBnl5kpX183bDRYopcGH29jmnWjOYNNumfYsuAuNUcRxcI2LPJ5yG"
            + "eSjqGqM3Pbioo/b820bMAwJoZY8DkgZ6/m05omL86lDhHiVxtem/eik7U5pTM5Ai"
            + "D5woryfvZ2LFcEySxt5erYDxt20DUb/yasUQbnhq+ntIvqmSZ/GpEYWopEs4Z6Od"
            + "LwBPXpI8xLMRz3Vmp3m9pfmJ2gpx8rZ4RdWJ905euYvdXv/UXClXJ8NtD/rqx5nE"
            + "5cuJFynOdVH5RozkfFYQLblK2GNELvlMrU79lOmYmShBPok9a1iZO/tb9zd/9Zcv"
            + "SkES45V6KDIh+JhTGtFpNZBep1LsEBekPtPMvTHlsciJ0rr9TIiferrBqtisTv5H"
            + "dqHOnTmurREMCSVlfNp9rY91Lf/+JnwlxvZNCWZMs8VKYeUrV/F0b0OwqQhRijzi"
            + "Crwhbc0C1zXY8LaBeMfTN+HFs3hVlow95ky6q6CKEKF9dE6vBjffKKyZLf70RhMN"
            + "2iqnSwkPb1RdjadG4msMi7q4TLyHL103uT8/vlWA6OM7YdwMf8ZKKhPSQnZ+4+CG"
            + "8hfwdGd1XVy4WB0mtxXfzFfYiLq6JBlNFET/KtFXEhknIwc5iLMmkXeFnabR5bJS"
            + "4YeKJk56qBp301RA+dpX4sd/VZJ/a+ODTIDY1Smdn1qZZfSwzWLcNkWbe6BKESTa"
            + "fuKuYmUI3IsUorcOIwv4g2g6B1DGsX1GE/iVunK8nB6dtSRHKL9Xqiob8OIKOeM6"
            + "tuwz0J/s80atZoml+FVHCEVZcJlm10M9Q02rboN9caxjfT4LGHL5sgc8Dohi2pBO"
            + "/oYTTLAi9RMXXmQ1WmT/cgKxQR2BYjDnhGrADAjUCNjM7W33yBjZhcloMPNT36+0"
            + "PaVCqM+ktUQgBtjIt4JqOVWVCpNf9Ea2Y4NEDMNU5ozkLCIa7a9FUaalHYksQZV8"
            + "gs+xSL96xD17AEAHAA==";
    // Fixture RAR4 berkas terenkripsi AES-128 sandi 100 huruf (rar29).
    private static final String FIXTURE_RAR4_SANDI100 =
            "UmFyIRoHAM+QcwAADQAAAAAAAACC1XQEhDIA4AMAANwDAAADNAYYwAAAAAAdMAoA"
            + "tIEAAHNpbXBhbi50eHQREhMUFRYXGFN2litgme2K8MOS96OTh4RNaVh93R8h8R9Y"
            + "TQALlMmyUAk2zEhGcArcSf7A25mmx2Q53i/Wr145pebKQydLW5CMJ20B+336kUXZ"
            + "IYTkTqSTUv9G2K9str4lDp4FaMQVy79OhWHqrZEC1Zska8hI38s290l96w2QvNSV"
            + "jZuQ6HrIurCyvTF2WnuwuCSFIUpXY4Y6TNMIso7Vft14d0tUF9m+MC3TYy2VuTA3"
            + "FfdceETVGRrSJerU9+dgiNcErjE+ATwGbYKK6MiXOpQhgz+rk8o4e9kDI7TQB/ag"
            + "qdIw9eKtun5MC9aSGgeWZetUrI+GIg1CxylKrtVKxuWhGsJod36KCRLnB8qWDQJu"
            + "0PhxLfQW0k1XMhO57sYpALzLdOob9ph9Ackts2M5zdvBAIM+J71ZK8yB+bWmbUzj"
            + "vtajbgdR5R89gC8CY/VIkhV0bJjKNsx6gOE9Nv9dv6SQiwQIrZfieY8RBUwvOdRy"
            + "N6dFDkpU3r1TQPDDIohuk541K1c1Zk/kOtvROiZiHVUqidw/z3xZCUHzFUR2K09M"
            + "RAsx4QF3pli8jaKN4Rrgq4gAAYDNNLokUVNStKlheBmaOa2CtNd5qCS6Op+8aQvh"
            + "LMPYQtz/bWQafP6PwUgyrJ3/gWg2xhIbOtPPzo3K3M+Z/JLAChbogWA5fBHg3wyw"
            + "e8Zj7XgO3XGVqeXHOKcvYXuj2ZaCP2YgmCwYPDamqg2wHwC8PkbFQL4c0Njp6vFT"
            + "OUVcB8wVFae8t7Hf3VfQE7Akh0Wkq2lpDp3IARZORHId3n6A6+3w8AaqUlZ8dxvP"
            + "lFuop8Pglx+WvEBMO9Iv36Jmc5QXEaZfXfSJxrEfx3PwOKJDqD0XybrliTf3YzNP"
            + "HCZMaHqk6oPCcpNTncxJ86xKNXLamM01L2qw2qDjdg2PSvJu2E71EaZ3FqeR+BJO"
            + "EMkUW0y08vn0sKVVgVJ3Jhn/yKyg3S/avYFCom/a6fQqQIjO514YbvsvX+BFQ6n6"
            + "99y2ckaNlZfXwhNke8inKNGZ9dEG6aRG5pPvivSK/7sRD31cgoKi0UZRtYkiaKt1"
            + "WLrbq3WpF9gJ3ZTk2DoZOleJaVzM1J7Ng0QNKVo+1xkID5QtImyYpycr7PBZx8i/"
            + "Oj0zSCclwnpZ639ks9HlNa/8lDFqG6Ol0F9mFBZgYofByxCkrOV3rx9flFZAOszW"
            + "r4JVA0LZhmNhUadnARRlnCnRJflrvj2SAUCVX3i5aDzkV0H9OnKVwizXcfDhcIjB"
            + "ZXwq24tYtd6UHvlMuA13oX5uHmgBIF8+XgeIH+ghDc38fAhM0Y7j3f78wA9WerIv"
            + "OlbgzG0uxD17AEAHAA==";
}
