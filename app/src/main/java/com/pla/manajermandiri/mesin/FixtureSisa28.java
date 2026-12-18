package com.pla.manajermandiri.mesin;

import java.nio.charset.StandardCharsets;

/**
 * Fixture sisa arsip gelombang LZHAM/Poly1305/kamus, tertanam
 * Base64. Arsip XChaCha20-Poly1305 dibuat 7-Zip ZS 26.05 resmi
 * (biner Linux rilis v26.05-v1.5.7-R1) di VM 2026-12-18:
 * -mem=xchacha20-poly1305 sandi "SandiUji123" atas teks.txt
 * FixtureZsAsli, dan yang sama dengan kepala terenkripsi
 * (-mhe=on). Aliran LZHAM dibuat enkoder LZHAM resmi
 * richgel999/lzham_codec (diunduh ke /tmp khusus membuat
 * fixture, tidak ikut ke aplikasi): gabungan solid
 * teks.txt+pola.bin kamus 2^23 level 3, acak LCG 3000 byte
 * kamus 2^15 level 1 (blok mentah), teks kamus 2^18 level 0,
 * kecil kamus 2^20 level 2 deterministik, kosong, dan
 * 100000 byte 'A' kamus 2^26 level 4 ekstrem (match
 * raksasa), dan aliran sinkron kamus 2^18 level 3 empat
 * potong SYNC/FULL/SYNC/FINISH (blok sinkronisasi kode 3
 * dan 2; kode 1 atur-ulang-laju terbukti lewat blok
 * terkompresi bendera tradeoff di luar fixture, sedangkan
 * TABLE_FLUSH enkoder resmi sendiri rusak: dekoder resmi
 * pun menolak alirannya BAD_CODE). Wadah 7z dua arsip LZHAM disusun byte demi byte
 * mengikuti format 7z dengan sifat penyandi plugin LZHAM
 * (versi 0x10, log2 kamus, level, bendera, cadangan) dan
 * dikenali 7-Zip ZS sebagai metode 04F71001; aliran
 * terkompresinya sendiri asli dari enkoder resmi di atas.
 */
final class FixtureSisa28 {
    private FixtureSisa28() {}

    static byte[] isiKecil() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 3; i++)
            sb.append("halo pijat lutfi anwar ");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    static byte[] isiAcakKecil() {
        byte[] b = new byte[3000];
        int s = 123456789;
        for (int i = 0; i < b.length; i++) {
            s = s * 1103515245 + 12345;
            b[i] = (byte) (s >> 16);
        }
        return b;
    }

    static byte[] isiSatu() {
        byte[] b = new byte[100000];
        java.util.Arrays.fill(b, (byte) 'A');
        return b;
    }

    static final String LZHAM_SOLID_7Z =
            "N3q8ryccAAQBsVW6pAQAAAAAAABiAAAAAAAAAD1jGYNAAEOFhCYXJpcyAwOiBwgmlqYX"
            + "QgbHJxZAQAC1uirZnSWACwRtoIUamxrZR5XcGMcZq/hzlXgfHApBwLAN6YgZiAwJiD4B"
            + "iAmIGYGICYh/gYgJiEb06HSfenI8B705H/zvTkgGP3vTkh/W9OSIG3pyRtf83pySf3en"
            + "JKD705JgUqZAjIFgGQIyBG5kCMgRkC1AgQQIIDVCACACABwgAgAgAgC4IAIAIGCBpAIG"
            + "CBggYIQIQSCECECECAEAIAQwAIAQCbAvPGQAgBACCiAICAgICAgICAgBAAAAAAAAAAAA"
            + "ABwDgHAODoHAOAcA4BwDgAAAAAAAAAAAAABR31zpq4OudNYFkHrnTXgeudNei/XOmvhj"
            + "rnTX4z3dc6a2J1zprgrrha6NACaFfXPLBGn8V653Y51zux3rndj2b1zux/rndi+ud2M6"
            + "53Y3rnVlC8uuGypdcNli64bLl1w2YKx64bMl1w2QXXDZJdcNmi64bPC64bPUXXDZ8iVO"
            + "uGz9F1w2bRAGziIA2dRAG0CIA2hRAG0SIA2jRXoBtIkANpUgBtMkANp0gBtQkANqUgBt"
            + "UkANq0gBtYkANrUgBtcjAWvRsIC2CMBbFGAtkjAWzRgLaIwFtUYC2yMBbdGAtwYBbkwC"
            + "3RgFuzALeGAW9MAt8bbEMmG2OgdXAMAuCYBcJKAuGlAXESgLipQFxkp0AuOlAXISgLkp"
            + "QFykoC5aUBcxMAuamAXOTALnpgF0EwC6KYBdJMAummAXUTALqpgF1kAF10AF2EAF2UAF"
            + "2kAF20AF3EAF3UAXeQBd9AF4C7/IXkLyF5C8heQvIXkLyF5C8heQj7yF5C8heQvIXkLy"
            + "F5C8hb+KJC8heQkJCQkJCQkJCQkJCQkJCQkJCQkJCQvZCQkJChQoUKFChQoUKFChQoUK"
            + "FChQoUKFChQoaz3FhQoUKFChQoUKFChQoUJMhQoUKFChQIECBAgQIECBAgQIECBAgQIE"
            + "CBAgQIECBAgQIECBAgQIECBAgQIECBAgQIECBAhCEIQhCK1CEIQhCEIQhCEIQhCEIQiU"
            + "54IEIQhCEIQhCESukg9oHCo4RFJg2G58ipicqhQzM1OLw/w0bKTdFU2FvfYuZp7WLw9H"
            + "f6Rf6fobISgvNgiGlKKwusYhtdHuCiZCXnqWss7rByM/W3eTr8vZ8fL6vd8zD+Gx4hpS"
            + "iCuMDG0uDu/QsZJzVDUV9te4mXpbPBz9rveLz+z4fX8mhyfoyaqLK8xMrY5vUDER8tO0"
            + "lXZXOBj52rucfV3PB5PT7fl9/3/ztCSVBXWxaHFyNvdn2Ei5KZoKeutbzDytHY3+bs93"
            + "w+b1+/6fj+nB8ipimsLrCyNbk8wEP5/T6/b7/j8/r9/z+/7/+bp9Tq9YH1+x2e12+53e"
            + "933x+J+DxePyeXzej1ez3fD5fT7fj9fz/cTw+v8k4jV1JRYizRf+zRVqzRbM4RQTQAEB"
            + "WnAoAwBABAxAQAQCwEAEAEnABABABpgAQJwKlQBAQEBjAEBAQEBC6EBAiQAaYBAQEBAQ"
            + "EBAQEB6QIkAEBAQEMUQEBAggghFAABBBBBBBBBBBCIAgCCCCCCCCDkE8wK12bRQBBAYA"
            + "AQmEpAAHCwEAASQE9xABBRAXAwAADMAypQoB7WnTAQAIDQIJwBJXCgHI+GEqM9MsygAA"
            + "BQIRJQB0AGUAawBzAC4AdAB4AHQAAABwAG8AbABhAC4AYgBpAG4AAAAAAA==";

    static final String LZHAM_ACAK_7Z =
            "N3q8ryccAAR/aB70wgsAAAAAAAA9AAAAAAAAAFnrzgyAAu3vANAryLltJ0+5ipR+4Y+W"
            + "awsLKmTdhAKYDQAkhVZQQSU5H9bYdL4EEEOtML5a6VqAnfg+h6W1LUrz26js8lTBbq8/"
            + "MpRXwzqYdJc7kudNFaKkYUDjMAWsD9yqWPK+TrSQdIm4FZhVwIECoC4QwZO+atagp4+2"
            + "TneAfsSsrvQXESRCU99zcUuPYaYhgFAflE1w7QzspG9nhzWSgRo5yoXRwc/3H8YYfZ7R"
            + "GHCqbDsmu0uf/YY6kyjTxtA5Hat6cusB1MvxJcbD5WgR5yN6TCMAlKbM7mlaaVTK8EUq"
            + "Gzq1WHoKKcyptPVdv0fdY5OKYhLjuM+bSPsCAdqq+7ujQyYPxCdpKWkY7P5uc6rjziy8"
            + "7NCOYAXwsMzSjra1SFjNngh55OF/fit+vgxMpxpEbAeD8uDWpXivnsB9zMpIVRDzPC/5"
            + "6kcAJYWYM4wqgQ2BHdHiZony+jJQw0CkkjOwRP+ifh7d+Ac+2IF56o2PQaLVzjfY0WWL"
            + "b7rSb/ZmgoKhmTMACxEKqq5Qc3YeJ7z3CAdxiu4HdUagtOWheZyt4l+Z5kt43vYCrcNm"
            + "w99QgUjsi7JzYIKbQfsX9W/njirqtti0+B2cMydyC1H452FWS4Q6iormmk6Vubr5cfeT"
            + "c7DeLJSesqQ6MDf+LK3tsLIaCerwZjinB1oTdOo/YAMATA5vftbvTYI2M3bweaiXDcuz"
            + "dd2gDQE8qD8gv3DcNkjYgHhrOIvuhFGdS5T10m3gdrqySNAfAGiWdpNwnSGFxGpqH1Nb"
            + "QOK3mK9TEbkhiqI1V3kqjSX9ATzwpvZd6EfrGgY8LNnEfpQkn2heXE5GzB6/onpw1k9/"
            + "tOUySEnq0zUCiqfxSNEbkg2nYHR3EfrVSS0GMBHsTlsUjQ5f+d2DGzgwOZdAHRIpa/0V"
            + "SqIj/DXQ2HxFCB1SDHUgEjMFeq8U1C7JGFpiutJV217YdTqmZcn43LDsIrMK7tUWugR5"
            + "rZnwvS9sLlZrBOR3FBeHD0/dTcX+alW0ys6Y5vLuj5LXIaIVQ4pUsn04LwoN/3BaTxRz"
            + "drpq3Ynu0IuKf8c+fYQkA2/eamMuSOVQzCOGytP/glRF6akaWneH3/iUPKjyDBsqAdYF"
            + "9IMlhFz1LacrMbWgCGhhHqXfvWuraglFZqnHfjAEBVKfZ2qMbr0DVywuy+WmGfzBFtAY"
            + "9QgWttsQWQ3ELbBCSvuTcXWcXH2QZYGYyUiOkYsE5eGcDjZz9T28N2U5PGXkor+RuP8K"
            + "dEpt4nTFBAH4dAjWbtjUABmMhomb2mviRhkpoiPMr/++fN0It1HyqApzuVsZI3Otf5eD"
            + "d5Oa3Nm+4Cv2fSrDcjUeTK265Cu8nYCxLDnyA3V9D8xAdh2kWaQxPnL5SVSdsClUh9T2"
            + "x3WLlIYAJ7+bkOvr+Jqd3NqZzwX7zu6iercHlItQXQDeC6um0JE5AVQ3oSSgPl5Pl9Ma"
            + "VPnBtKxN9xNYib6teYe21a4plckxRqB3sFvlE+3zPVoU0QWj4OSXqmzoihza267ipSfG"
            + "LsaIA0aKwkUTLgURaEAbUBO1V82myT5sApryK6iDYtrAOTSa5ahtF7aL5oUdzW9cXaPA"
            + "0t5mJB24MeRlAT90i9cBX5wsAvQTVHuu0lC1ZN/YIzXfKjsxU5UYyJTE0fOPy5ckQfOR"
            + "7vFGd3Qx2fCTktyszypiQf7H8ca28MkyeJ/1cpnBE0z0aeL2UdiQdZQuwbel7F9vIzEk"
            + "tMiw6FmadKsK11NiK54zgnBdAE08/mnfu9Fd+L44SYdaFA76PvLER9j2Mbongwd9XrDh"
            + "6T5q/I8xabUEJdTGcC6zQNbbGEghUw2R8jg8nSs4YbM7c3CfKJCFLF2dkGI5qryAUyWk"
            + "uI/0Na3iVWGt5XWJrhvRpwoBUD762x0D1DlGSQRMFi3M6jKFu2J2ie8BjT8KYVKo9XXq"
            + "rFdUnsbUyHlwBpalTDyLhhf1S5RNGtn5nP/l7gsY2dXne6IXcRk+u0m8CsuZwMlnAZF0"
            + "pkXoxDC4xICcaCqGigaenICcXfSF7V+Bf6sP/E5byLWkCQ8aq6uTCFVW5dWAI/ca0t5W"
            + "QU90J9K6G+N8sT/S5ocwSTPhjKNXD20AHTBTwPQE0L59j/ZM1XOB86ILw+ffR1NMaEp0"
            + "K0TFRzO2EbEvAg8KSwDAigZio3T2xNIAP3jbCdEPX3tlqG16NficU34d6iO2IldJjVFB"
            + "jaY8fg0SijvrkYKXuIdZ/5/APEhS4xyOtLc7zksZe0VkuWGIA5jsYJFCGGtEyzFzTorY"
            + "jcWY1vJVB6Sdp+K2qJDpi2f6CXZBk50qUjdnB8MeTCbkxdMmDp5ctDt3INxiquwTkwqd"
            + "ANeIWg7FqZSz5Ki/fcRqzeHbJm/DINALxGlKe0+FSotjGQkxHjuxig3QhJk1psy+4FCG"
            + "+CnFzdpHtwdOmbXTDXUArtqwLWiB7X5Jk6cBAt78ZlWvP6GExztEex5ImrxaEIMODR4S"
            + "5bEs55BlKU4lZQwULEtbLQ4Iegc8obSsHqkLmsKCwGJBUqED8ccVBEyL6FOjhtfggtfb"
            + "+eKQNmQRMz4+YvDslpScJMgDccKbkYhoGlIXCjP6ajYRBqMkOa0xgmaFEfwl9seNMV8b"
            + "iIwKlGVh0LZMnYv7Y0dAktijCdmtC8ScRoh+C7QznX2/Ts/ntSG2GvWWUMA7lCgUqRw+"
            + "ZJkkt0gkNkWgcshUT8Ba+rkyUpv9Xpdf8pTvVePvGWQLHar2z+2oYr2d6B1J4SehQbPr"
            + "GRXeF9HJSFFgtgIUkgQRlBjn+lXvnA+KkCJ8Lty5EOTGHM2Pvn0useFFOoTiiE3atkqh"
            + "tQJ0n6ZFlOjmxVgiNjrIg3Y9Rh4Hb0fw4mnPqnVnrjxBs3wmNdNVfchyVb/YD9JYRWdc"
            + "8EyjdnulQhH+XcTMInEc7nou0x+US/zpwcLb86RzVPd9eBWIM0aDhiOIZVyru1MAdYrc"
            + "qIPnek3/7TfhwHkbT5yCXDZwPEVm8PHiFi+acevtQIiqpBUFt1FRulUDztWcJWIROYsA"
            + "n+g9jdKzB4ON6LxIbdtOTLVgj+X9B8XqmhXwEcxH2gmqRuNWzumJ8MAtupsj9NkFooCS"
            + "oZivXkaC9NWGJRm3z363uERucA9ZIvO9MUStnrfjUDF+IwUnWaRwrbqzZ3nLM3KWTkkC"
            + "8DXKcp8AZr7z25EGRHM1wXacGcBOpA/peHTgsVRs+FaE/NLiNgMh4DLow9ujeWeapYb4"
            + "HpI80FgMQ56qypcTJCQnT3tcLw/IslaTByaHUEoLj1rAUHuQaY6vhZfRxzEkJi5cdel/"
            + "xjHLnhfBpZWJiAAwV99gWeXXVTGsrj/y6w3khw8Hs+jf0tU3Z0P5nKoL3OEHtJvMZ1m4"
            + "QCwo7hLZmbWsgWuTZPFjKZqdxPmUS434GYF118+vpxFVHT21H5N+8RXK2GLrlZwdPs98"
            + "fXQDxKtQ3lvuV1V5uOaWJWwQsHbwOQGG93RjNAucFqJdNGtqTf82nrdf8YYDbrAZ697J"
            + "NwuRP6wq9/PlSiuJcHHNGzU2naB2CtwaiExjg08LgHV6mJOchNNt3GYzZEEckjaq3r6j"
            + "NRvAyGk16j0mAKLuTfjxui9Ey823bhy+VuCXZ7EePYgNxa8bdkc1dbNjiiHpZ218ESXo"
            + "EBu3X7Hf8lhZyKsMxD+sscvZdIWCP7KaEOGAZVFaYAQtofdStvWLrQSHPoLQ5Aid0yl2"
            + "MtzlJKq0zPsvsiEr9hzh509EsONuX4WP9yQUEEsp/wOV/LvxkwRDkCUWgL+X1nM/rtQo"
            + "M3RiW1bDN+f+k8Xy1AVa2lAr+N73nfWMVL1T7rjF3XSxlQagSz+BdAlOn5uh2m1Ze0yJ"
            + "NOjxyGAiQYrrCO3YrZarQu0mwXrUaFOwkiJsrVKoza/eG3kHEmH8cwLofzzrGo0P2p6j"
            + "nB5VefBvDxOT2xGGYXRHiyi7ScUHyxDSgUV1E2T/bTxcawabVskgKJYM7FCXjSaBpnIS"
            + "dD3dOD4g1N8WOfNK5DTTtI7aOQ0BLv9zAUrCb8AB5cSpAQQGAAEJi8IABwsBAAEkBPcQ"
            + "AQUQDwEAAAyLuAoB6OTYMAAABQEREwBhAGMAYQBrAC4AYgBpAG4AAAAAAA==";

    static final String POLY_7Z =
            "N3q8ryccAAQNzTUv5AEAAAAAAACKAAAAAAAAAL7d3wzpCgB95ycpo43FoBfOADASLhsF"
            + "kc1MHSzx5ufxp3Qt/c203iZs3RZkWM2aS87dgV1ELY10L+4i+pApJZXZEdeAAIj/dxdd"
            + "sNpiKYaLooB5JmxC28Un+ysRu8INdtk5cpzn+pW8t42dY+sXctcD6P37wtIQEYP10dTm"
            + "BYD2U4CYqr9bl0Txvub4nDM3tKuwGbaTFoo7gxvlUIuqjmf98LEBTjw5mu3xJ2eUC0gG"
            + "mLGqYUN7oFF/7rczsxLUV+KnJAu5wQXQNhoteRARS8Mt/5TzvcR9VCckvoiLZ7UkwN2G"
            + "IQplCvJGxmQyLCq3ZAAcHTt2xrkPyxu3mXQ6kMoUN0rv2pCw1jFaMABzkMKpttdfuP10"
            + "Vjry8WCH36oKOTxDHRA8icy+s55g8ppUExtZNGonebXnBA182HMF3rREYGygeBs2LME1"
            + "h9y3Z+v+1+1rxsE0eqP+Sm00aO4W6Y9odGha/idYhn6q5+jHOwBsM3Mb2Ti07384i+qg"
            + "ozJgigTcQI7W+xwvWbGp5MNzm9Ln/ZRBn6wBfaq/5Kozjju2gRdDIEbkXhjfEylLYmf3"
            + "bvGOL//2DJLoops8TO3wuPQl7xEIjZ/bEaDlX8TV7DLlj01622qTw8kH9ZiePd+FYKCa"
            + "ggAuvsU7AQQGAAEJgeQABwsBAAIkBvEHAypTB63TyfbW4HItZf0L0cP+aZzEoDi2n8uT"
            + "wZMTdNqHeXDQoRpc43WBk/ghIQEFAQAMgeTAElcACAoByPhhKgAABQEZBQAAAAAAERMA"
            + "dABlAGsAcwAuAHQAeAB0AAAAGQAUCgEAXtcymuuO3QEVBgEAIICwgQAA";

    static final String POLY_HE_7Z =
            "N3q8ryccAARayfNEbgIAAAAAAABJAAAAAAAAANnEPYKcwqFeVa9yPF0DLejfMuHDuzlR"
            + "xWkhy2RfJPGkUVwztx9JLzLvBFn6y4JS3fu29FD4UEMuPJWEY1rc2u/Wb8PkUksw5n+i"
            + "1wLqEq48ofSWZ+shrT/cQsfumGcQct1dH5A9lTOPjSFBf/dW2ZweB+l2TTyD7wbUy0dQ"
            + "zUNevs9ROmdQ6fgDIPfELNN6xodl8xwYa8C0tjWyiUEVUw3EojZle4Mwa8NjNYS6CXzw"
            + "9DGmihzqabBPH7ExqjvSgbyjnlaPxG6C/aDfomaF59dvplRwoZPIgv4rsaZWNnPo28Oh"
            + "iQJwpUtbDyzde4QgvQ/csHtR5Lk9UucGngdesCKIuI+vjWdKunCLZuUagBgC8/NcqE4d"
            + "89xCfLO5OcFsxT3QsMJOsVp3kBLGHx1Uon6ovOAwggQRIrNn2XI7m9aJnBaUrGFsnAd/"
            + "UryA95Isdj6wNk2UVkDAGaZ3zUIv57FSDYnN6yK8Wl59RDbh3tvXXeOQRNUH5lFjEX3N"
            + "SFEIYboFEurn928yDRqKaoO5usx4FbE0foVYCz/9YVX5BhNg9yCuBR7gBvhSY70Q1ePK"
            + "H/TKybJ/Ni+fhV/js+0PDgel5X6zPaRB0CI3ZRGnrBXqfDmCZdftnuzCAzK/Ft/hj4KE"
            + "K/tP79lTMwMxkT0UWlmE1xJHjyIfB78p477s8Ysks3XrWsMvdu77ptIzpQnrN4X3BjW/"
            + "AVKa/vQ6Bb/Z+Gb++WYixrPEC2UAdS3knlysJal8WgWjsgX9LxJwqipkg0HBh8P7mB5K"
            + "8c/CKmQMoV08sIRfys3zwRLhgRxwqiNWn7M445GRULPz3sBBSTOfh93TFwaB5AEJgIoA"
            + "BwsBAAEkBvEHAypTBydNBhrXWhjpUfiDgC3+zqvYd9ful3PlfP3KUB9xy3OdijYQenr/"
            + "HOQMgIoKAW3Ljl0AAA==";

    static final String LZHAM_TEKS =
            "QABDhYQmFyaXMgMDogcIJpamF0IGxycWQEAAtboqgzpLABYI0IIUamxrZR5XcGMcZv/h"
            + "zl/gfHApBIWAb0xAzEBgTEHwDEBMQMwMQExD/AxATEIXTodJ105HgNdOR/8rpyQDH7XT"
            + "kh/S6ckQMunJG1/xdOST+rpySg66ckwKVMgRkCwDIEZAjcyBGQIyBagQIIEEBqhABABA"
            + "A4QAQAQAQBcEAEAEDBA0gEDBAwQMEIEIJBCBCBCBACAEAIYAEAIBMQvPGQAgBACCjAIC"
            + "AgICAgICAgGKAAAAAAAAAAAABwDgHAOH4HAOAcA4BwDgAAAAAAAAAAAAABS+A5JxiMsB"
            + "yVf4ByXND/AOS7/gQByXv8A5L+5/gHJX/qsByWf4ByW/6vAdGkKeWCNN4sZxsKd2Owp3"
            + "Y9Cndj8Kd2LhQrGNUKFY2FMbKBhTqyoXCFOrLBhTqy4YU6swGFOrMhWIU6sgMKdWSGFD"
            + "ZoMKGzwwobPVLThQ2fKUKGz9ShQ2bUhDZxSENnVIQ2gUl8Q2hUhDaJSENo1IQ2kVBDaV"
            + "UENplQQ2nVBEQ2oVBDalUENqlQQ2rVBDaxUENrVQQ2uUxDa9TENsFMQ2xUxDbJwUxDbN"
            + "TENtFMQ21UxDbZTENt1MRbhAi3KBFukCLdoEW8QIt6gRb5A8637MOIEXAfECLgoEXCVR"
            + "Fw1URcRVEXFVRFxlURcdVEXIVRFyVURcouVRFy1URcxWEXNVhFzlYRc9WEXQVhF0VYRd"
            + "JWEXTVhF1FYRdVWEXWUCLrqBF2FAi7KgRdpQIu2oEXcUCLuqAXeUAu+oBeA23kPkPkPk"
            + "PkPkPkPkPkPkPkNT5D5D5D5D5D5D5D5D5D5Dv1wkPkPkKFChQoUKFChQoUKFDvoUKFCh"
            + "QoUKFChQoUKFChQoUKFChQoUKFChQoUKFChQoUNZwSwoUKFIEoUKFChQoUKFChQoUKFC"
            + "hQoECBAgQIECBAgQIECBAgQIECBAgQIECBAgQIECBAgQIECBAgQIECBAgAECBAgQIEIQ"
            + "hCEIQhCEIQhCEIQhCEIQhCEIRKQAECEIQhCEIQgAQiVy4MAct4B7";

    static final String LZHAM_KECIL =
            "QABIAAaGFsbyBwaWphdAAgbHV0ZmkABanIC3AGYA5pg+MMB/lRls";

    static final String LZHAM_KOSONG =
            "wAAAAAE=";

    static final String LZHAM_SATU =
            "Xe7rV8QfZm/f39Pv39Bvf9/P39/Tf98f3m/f39BPAAAB4AHWDmAAAAA6wAADrADEAAAA"
            + "AAAD71gAAAAAgQAAAAABAAAAAKACAAAAAAQAAAAACAAAABAAAAI1wAAAQAAACAAAAQAA"
            + "ACAAAAQAAACAAAAQAAAAAgAAAEAAgACAAIAAgACAAIAAAIAAgACAAIAAgADFAMzA4gw0"
            + "bg==";

    /** Isi aliran sinkron: 900 baris kata berpola nomor. */
    static byte[] isiSinkron() {
        String[] kata = {"pijat", "lutfi", "anwar",
                "lamongan", "babat", "kebalanpelang",
                "capek", "perut", "anak", "saraf",
                "pinggang", "keseleo"};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 900; i++)
            sb.append("Baris ").append(i).append(": ")
                    .append(kata[i % 12]).append(' ')
                    .append(kata[(i * 5 + 3) % 12])
                    .append(' ')
                    .append(kata[(i * 7 + 1) % 12])
                    .append(' ')
                    .append(kata[(i * 11 + 2) % 12])
                    .append(' ')
                    .append(kata[(i * 3 + 8) % 12])
                    .append(". ");
        return sb.toString()
                .getBytes(StandardCharsets.UTF_8);
    }

    // Aliran kamus 2^18 level 3 isiSinkron(), empat potong
    // dengan SYNC_FLUSH, FULL_FLUSH, SYNC_FLUSH, FINISH
    // enkoder resmi: blok sinkronisasi kode 3 dan 2.
    static final String LZHAM_SINKRON =
            "QABYe8QmFyaXMgMDogcD5pamF0IGwC1NjWygWsr+yKOLICAMivziwe8LNBa7EYzQDYCRhK"
            + "8PphYBTG4MbSxsjYOQB3BFomxZgyPLAQ5YDVioa4mBbWPMaBdfy/qR1orr8gRA0gMIcnl1"
            + "guRkH7w7y6gsODMFYYh4IegjUFBxS4dMCIswOyNyIJnQXvOUCcDIBEPVSiyIIgBUYSYKj3"
            + "BEK4eDPgWUALDLGWjETwQtC0ASYxlMLP4JUEidpcDIks66JRmihC2ZfydAGn3cJ/mRiS5F"
            + "DJwIizFSLTkIUio6BMkzUi0/f00Ujo7QP8aqRsfwU2UjQ8BpA3UilG/5wpGSOElLqpFCaC"
            + "ipSNEAIVjRgCFncZghaSglyXEYIXjBMCGBmCGNKXghkWkH9KSL+lSyVgCtpHwBY1FoRaYB"
            + "FxOZhF5KEYRJGEYkwRkFmB0pKx0qBiSshIhJYUCS0hEl1+DEl4QSYBRJiFgRJkAHSkEOlQ"
            + "UIrEisIsBhFpEEXFARedEIRgDCMQgRkFEFIEQVKAABWCA5G+nfr11cjfSQORtpTkVaeCSH"
            + "Iz0sgcinT/ccjLTL8dLB0TLh0EfDpGOzpIOlw7chB0qHeAAd+wuPGiyQW5EosgLCF1JELI"
            + "xZDLFiCyQWAL/vsLGiyQWTEosgLCFkQsj+xZBIcjfVvkityNdX+W3Ik10F65Geo+WnIj12"
            + "FhyCan5bBnIy1Xy45GuvPlLkS6wF85FGvTwdIkEVoge5GutHlQ65BNffJOQTW/ltyItfhe"
            + "uQPXPlpyIdmIhYAJs4tgZbaFwDXYcQuuleqUkqGVJnAQrIyAa7P5CoAu0CYAm0iQmCMpTy"
            + "AY7WIkuzGkXQevBci6aa9OXTbXwFeMEBYRAWlxGC6bbCSF0z2Ge0LoPYiUYgA2gY7ugLSn"
            + "eGlAy3kSAZb0J6YDXexUBLvhGAR76RQE2/EaBrv4qALwAmAJwPhYYEXBESAPgxEBDwhEAE"
            + "4USAZcMJwNeHFQEvEWZGAR8SRQEnFEaBRxZSVvKPKRFDKAXXHl+5fwUjKCVp+ZfwUlKPKR"
            + "FDKBvlHl+5fwJGII/MfwJKKWPEiEMQB9JgKD9x/AkYgj7/MUhPEglipIUlEKYk2UEhific"
            + "0LhUQYhGDxFSBCRswaCow3RMXEKmQBCpTziIcIheLhIYugnNBUQeBGDxFEI2RoIhWcyiYA"
            + "JAAdIksEQ4AEQAEhHagDAAAP//c31fNIQiYoB8WKiBRIwk3lQhI0FGCovEwASDpE/ZYIhw"
            + "iAAkAifzBELQGpjB4iiEjQQqai8TABIOkSWCIcIgAykLj0cTghUOIwaRQpGhFSQQEwBIMI"
            + "n2lAWnIVUVIoimFTlSKeUhWwsoygKQqoqRRFMKnKkJ4kG7LEYgEgqhSEQmCnFITxIJYjEA"
            + "kFUKIFOwECku6ApEBSiAiogJgCQYRI99EQhEAB0NJXrw50NpXxUOcyMGkV6AizaWPYOizO"
            + "WQ6LByy0gQkvFhNxYKWcCvkKCLBy0hFmktWwEWbS1hFlktgRZXLYEWWy3wKos2ltSLM5fi"
            + "RYSX7F/eXSLAl1n4smlxFgy/osnl28ospl3i/zLxF/iXmL/UuYsol6AGxZnL22LAl8aLxZ"
            + "FL/bFi5fWvnpQOmxf+mOtKIsdMI2LCmFBI3iksSKbrvxUzxcXgSLBmIwRFgTEgFBekWLmK"
            + "CJXlSLAmMtBFjpj4iwpjXRc8IGBP8xZRMq6iwZkOosCZ8wgEm4qL/sy4QooIv/TMuJ8WOm"
            + "S5FhTNAkdxQ9zAn/osomdciwZrjkWBNdAACTcVF/2aV4bqgi/9NewHkWOmmeRYU04JHcV1"
            + "kwp0OLKJqnkWDNW8iwJrCcDF2EX/ZrQhRGxf+m+mLHTaGLCm1BI7in0mFOrRZRNu6PJHRH"
            + "RboboDojpU6SdCdGOtlO6SdHusx1sEARJ9roDoAI6VOknQnRjpO6SdHuiOi3Q3QHRHSp0k"
            + "6ABOjHSd0k6PdEdFuhugOiOlTpJ0J0Y6TuknR7ojot1fABmAIAAA//9AN3SzhydXQgYW53"
            + "YXLe+YRZQYm0KZadiHgYc3/Pni5cQISIHCkuYAzNDE5fxdhZoG1GMAGYIY1dvA/4Hbglx0"
            + "NgBQhNRNmZwLgFEzOt9FolT/wiCGQRsJA1AeyFuDRR2kOUcGbKEHV6BJA2AR8G9Efzp3ND"
            + "t/5sa//pEGz2GCnT/sG+AD1OmiMxiCIJIBfcRIRHl6YTpEFSAs7KQGtFey9R4K/gtfqRsH"
            + "WUMcm8Mhr9/i/tPh8QMyTI2jggi4CRIVEEpy9pHmChRH+MdswZ+bI3lGJKOSw8AjR7Coly"
            + "Z/jMiDv8aF3+NdEx/xsXGn+Nyb/AhwSf0v1Sf+mBoCGI6YAhkXAhmzkYIaFgIaxhECF5cC"
            + "GF+YghiDDQZLlBpaRhwQmDi6gBjQpcNDARodVIhpeVjTAANMZUCMBghhaDAEJQFxYRgCkw"
            + "AwMAcuAXtAEBgRAMSoAMHADYfoAAsIXVgl06QoBhPkPhQ+ah6AOgIfwSAPYAkwIfDQstIe"
            + "ALBYBaDHO8PABYAh2GAXD4eBscTjiSFRJoAtEgLRE4AtDBrNIkAQEAQAAQOCTCCwBAwAgA"
            + "Ag0AQIGQEEgCCAFwYD7DQBcCAuZwAFwYLBZeALgwC4ABcNAXBACkgkAUQAKKAFCAFBAFAA"
            + "FDgCiwBcsMAKAAMNAGCAwkDCAgoIEEBCABA4hkGVQPn1QlqlR/KoTf2qCmiqfiqfH5qn9q"
            + "gQNqhLVE0RVBlUMg9UJapR/yqCcMLqgqqbH4qn5qn9YTtJhRYRMMagwhYUWFSw8CthOYU7"
            + "CoYdtWwpMKLCJhQYQoTCiwqWEyChoKnxIKOQUZBRUFRREFBQUegoCCiILSQX+mQWNBYkFn"
            + "ILMgsqCw4iCwoLPQAEARAJIAyAGgBIDmOQBkAVAEQIKBHoEBAiIEkgRkCGgQkCvwsMQ6BG"
            + "QMqBkQMKBnoGBAyIGkgZkDGgYkEOQQyCFQQiCToUEPQQCCEQRJBFdUOqmAnqiiqK6oapVR"
            + "GqCqm0hVA1RGqACmqK6odVE9UUVQAx20AwAAD//2xOMlFDIb7cTjiaojDVQVUQYQsiwMpZ"
            + "WxzJ2UMrZJvhFhMgwWRZSytjmTsIKGMCigogKCCrs8FABRAUkCjAobqCjAtALEFrBYAsoL"
            + "SC9MgLAFsBYgDgDAEABALAa4ACgEgCAAAmAQgRwIwEgCECWBFQgfmAigSQMgGAGwDEDOBm"
            + "A0AYgawMAQoIkEIKyZNptGcfLSqILhdLTosKiYvHsKVF8tKCgOF0tLComLx2SlRfLSguF0"
            + "tLConxi8SlRfLSguF0tLComL0a9ZKJisaVGn402NIjTkadjTY0yNKjRo09GixpUafjTY03"
            + "ojTkadjTY0yNKjRo09GixpUafjTY0iNORp2NNjTI0qNGjT0aLGlRp+NNjSI05GnY02NMjS"
            + "o0aNPRosaVGn402NIjTkav3Y02NMjSo0aNPRosaVGigAYaxpEaAHI07GmxpkaVGjRp6NFj"
            + "So0/GmxpEacjTsabGmRpUaNGno0WNKjT8abGkRpyNOxpsaZGlRo0aejRY0qNPxpQBtDA9V"
            + "wdPg==";
}
