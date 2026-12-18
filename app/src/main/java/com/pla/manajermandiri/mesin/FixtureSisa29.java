package com.pla.manajermandiri.mesin;

import java.nio.charset.StandardCharsets;

/**
 * Fixture sisa arsip gelombang cascade/frame mandiri/LZHAM
 * seed, tertanam Base64. Aliran LZHAM dibuat enkoder LZHAM
 * resmi richgel999/lzham_codec di VM 2026-12-18 (sumber dan
 * biner pembuatnya hanya di /tmp): delta dengan seed
 * isiSeed kamus 2^18 level 3 atas isiDataSeed, dan teks
 * FixtureZsAsli.isiTeksZs kamus 2^18 level 3 dengan table
 * update-rate 2 dan 20. Kamus Zstandard lain hasil
 * zstd --train --maxdict=2048 atas contoh berbeda (ID kamus
 * terformat 2098693520), dan frame .zst polos zstd -19 atas
 * FixtureZstdKamus.isiKecil.
 */
final class FixtureSisa29 {
    private FixtureSisa29() {}

    static byte[] isiSeed() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 120; i++)
            sb.append("Benih ").append(i)
                    .append(": pijat lutfi anwar babat lamongan "
                            + "sehat bugar terapi urut\n");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    static byte[] isiDataSeed() {
        byte[] data = isiSeed().clone();
        for (int i = 0; i < data.length; i += 997)
            data[i] = (byte) 'X';
        StringBuilder sb = new StringBuilder(
                new String(data, StandardCharsets.UTF_8));
        for (int i = 0; i < 20; i++)
            sb.append("Tambahan akhir pijat lutfi anwar.\n");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    static final String LZHAM_SEED =
            "Vi7aUwWCckqE7kUfv7tNht++f6KAH7ivCJ+/v6c7pUmcn7+xn7GmDf+/v6i65v+qYAa8Eczo"
            + "AEADY0g/0FcDXeEUMGxYRaBz/h4k1gAQ5FoqgOHQhAAHvmDAPEcsew==";

    static final String LZHAM_RATE2 =
            "QABDhYQmFyaXMgMDogcIJpamF0IGxycWQEAAtboqgzpLABYI0IIUamxrZR5XcGMcYf/hzV/g"
            + "fHPoekLAN6YgZiAwJiD4BiAmIGYGICYh/gYgJiELp0Ok66cjwGunI/+V05IBj9rpyQ/pdOSI"
            + "GXTkja/4unJJ/V05JQddOSYFKmQIyBYBkCMgRuZAjIEZAtQIEECCC1QggggggcIIIIIIIIuC"
            + "CCCCDBBpAIMEGCDAGAMJAGAQCAAAAADAAAABoheeMgAAAAFEAIBAICAgICBAgCAAAAAAAAAA"
            + "AAwBgDAGA6DAGAMAYA4OAAAAAAAAAAEB3CnTVxCnTWEJBhTprwoU6a9Q4U6a+RIU6a/Re6FO"
            + "mtmhTpriCFC11MAE0K4U8sEafxWFO7HIU7sdhTux7NhTux+FO7Fwp3YwDuxoHVlC8gDZ8QBs"
            + "mQBs/IA2UKxANlSANliANkEAbLkAbMEAbMogDZpEqAGzaIA2cRAGzqIA2eRAFokQC15EAtGi"
            + "AWjRXoC0iQBaVeAtMvAWnXgLULwFqV4C1S8BateAtYvAWtXgLXLgFr1zCAtguAWxXAWyXAWz"
            + "XAW0XAW1XAW2XAW3XAW4SBblIFukgW7SBbxALeoBb5NsgyYbY6Dq4CAXBQC4ToC4boC4joC4"
            + "roC4zo6AuO6Bch0C5LoFynQLlugXMdgua7Bc52C57sF0HYLouwXSdgum7BdR2C6rgXWgAuvA"
            + "BdiAC7MAF2oAXbgBdyAF3YAXegBd+AF4D3+Q+QpCkKQpCkKQpCkKQpCfJCkKQpCkKQpCkKQ3"
            + "2KJCkKFChQoUKFChQoUKFChQoUKFChQ+yKKKKKKKKKKKKKKKKKKKKKEIQhCEIROfAsEIQhCE"
            + "IQhCEIRqoiIiIoooooooooooooooooooooooopSlKUpSlKUpSlKUpSlKUpSlKUpSlKUpQApS"
            + "lKUpSlKUpSlKUpSlKSUgAIIiIiIiIiJKwCfAwBy3gHs=";

    static final String LZHAM_RATE20 =
            "QABDhYQmFyaXMgMDogcIJpamF0IGxycWQEAAtboqgzpLABYI0IIUamxrZR5XcGMcZv/hzl/g"
            + "fHApBIWAb0xAzEBgTEHwDEBMQMwMQExD/AxATEIXTodJ105HgNdOR/8rpyQDH7XTkh/S6ckQ"
            + "MunJG1/xdOST+rpySg66ckwKVMgRkCwDIEZAjcyBGQIyBagQIIEEBqhABABAA4QAQAQAQBcE"
            + "AEAEDBA0gEDBAwQMEDBAwkEDBAwQMEAEAEAEMABABAExC88ZABABABAkQIEECCBBAggQQIIE"
            + "ECCBBAEAQAQAQAQAQAQAQAQAQAQWEFhBYQWOhBYQWEFhBYQWEFhABABABABABABABABABABA"
            + "53CnTVwIU6ax+UGFOmvAUKdNe/qFOmvv3CnTX/87oU6a2DQp01wHhQtd/oAmhXCnlgjT+Kwp"
            + "3Y5CndjsKd2PZsKd2Pwp3YuFO7GQp3Y2FOrKF4KFDZUFChssChQ2XBQobMArGFDZkFChsgFC"
            + "hskFChs0ChQ2eAoUNnv5hQ2fflUhQ2f/mFDZv8wobOfmFDZ38wobSfmFDaX8wobTfmFDaf83"
            + "sKG1H7hQ2p/cKG0P3ChtH9wobVfuFDa5+4UNrv7hQ2vfuFDa/+4UNq/3ChtZ+oUNrf0wwoba"
            + "fqFDbX9QobbfqFDbf9QobcfqFDbn9QobY/UKG2f1Cht0DQobfAaFDb6DQobfgaFDb+DQobdg"
            + "0KG3gNtgGTTbHYU6uIDQobig0KG438hQ3H/kKG5H8hQ3J/kKG4P4dQobh/kKG5X8hQ3OfyFD"
            + "c7/IUNz38hQ3P/2FDcv+wobmf2FDc3+wobqf2FDdX+wobrf2FDdf+wobsf2FDdn+woboB4UN"
            + "0g8KG7QPChu8B4UN3oPChu+B4UN34PChu2DwobuA8KG7oPChvIC7ykEUgikEUgikEUgikEUg"
            + "ikEUgikEUgj4pBFIIpBFIIpJSSklJKT94okJSSklJKSUkpJSSklJKSUkpJSSklJKSUkpJSSk"
            + "lJKSUn2KSUkpJSSklJKSUkpJSSklJKSUkpJSSklJKSUkpJSSklJKSUkpJSSklJKT7/AsJSSk"
            + "lJKSUkpJSSklJKSUkpJSSklJ1SklJKSUkpJSSklIKQUgpBSCkFIKQUgpBSCkFIKQUgpBSCkF"
            + "IKQUhCEIQhCEIQhCEIQhCEIQhCEIQhCEIQhCEIQAIQhCEIQhCEIQhCEIQhCESkABAhCEIQhC"
            + "EIQiVgG8wBy3gHs=";

    static final String KAMUS_ZSTD_LAIN =
            "N6Qw7JCFF30sEFhcB/yg/6D/oP+g/6D/oP+g/6B/RcQQMUQMEUPEENHj3lumJNMDzAAzIEQj"
            + "AwAAAIClWtscAAAkQMAWAYkfBwEBAYGcBQGBmodAICAIBASBQCAQCAQCgVEQJEEQBEEQ7pIk"
            + "HbR1bBiGYRhjjDHGGGOMMcaYmZmZ2bYBAQAAAAQAAAAIAAAAYWxpIHVudHVrIGthbXVzIGtl"
            + "ZHVhIDUKY29udG9oIGxhaW4gbm9tb3IgNTEga2F0YSBrYWxpIHVudHVrIGthbXVzIGtlZHVh"
            + "IDEKY29udG9oIGxhaW4gbm9tb3IgOCBrYXRhIGNvbnRvaCBsYWluIG5vbW9yIDEwIGthdGEg"
            + "YWxpIHVudHVrIGthbXVzIGtlZHVhIDEKY29udG9oIGxhaW4gbm9tb3IgNTAga2F0YSBhbGkg"
            + "dW50dWsga2FtdXMga2VkdWEgMwpjb250b2ggbGFpbiBub21vciA0NSBrYXRhIGFsaSB1bnR1"
            + "ayBrYW11cyBrZWR1YSA2CmNvbnRvaCBsYWluIG5vbW9yIDIwIGthdGEgYWxpIHVudHVrIGth"
            + "bXVzIGtlZHVhIDYKY29udG9oIGxhaW4gbm9tb3IgNDgga2F0YSBhbGkgdW50dWsga2FtdXMg"
            + "a2VkdWEgMgpjb250b2ggbGFpbiBub21vciAxNiBrYXRhIGFsaSB1bnR1ayBrYW11cyBrZWR1"
            + "YSAxCmNvbnRvaCBsYWluIG5vbW9yIDQzIGthdGEgYWxpIHVudHVrIGthbXVzIGtlZHVhIDIK"
            + "Y29udG9oIGxhaW4gbm9tb3IgMjMga2F0YSBhbGkgdW50dWsga2FtdXMga2VkdWEgMApjb250"
            + "b2ggbGFpbiBub21vciAyMiBrYXRhIGkgdW50dWsga2FtdXMga2VkdWEgNApjb250b2ggbGFp"
            + "biBub21vciAxOCBrYXRhIHVudHVrIGthbXVzIGtlZHVhIDUKY29udG9oIGxhaW4gbm9tb3Ig"
            + "NTQga2F0YSB0dWsga2FtdXMga2VkdWEgMQpjb250b2ggbGFpbiBub21vciAxNSBrYXRhIGsg"
            + "a2FtdXMga2VkdWEgNQpjb250b2ggbGFpbiBub21vciAxOSBrYXRhIGthbXVzIGtlZHVhIDQK"
            + "Y29udG9oIGxhaW4gbm9tb3IgNDYga2F0YSBtdXMga2VkdWEgMwpjb250b2ggbGFpbiBub21v"
            + "ciAzOCBrYXRhIHMga2VkdWEgMApjb250b2ggbGFpbiBub21vciAxNCBrYXRhIGtlZHVhIDEK"
            + "Y29udG9oIGxhaW4gbm9tb3IgMjEga2F0YSBkdWEgNgpjb250b2ggbGFpbiBub21vciA1NSBr"
            + "YXRhIGEgMwpjb250b2ggbGFpbiBub21vciA1MiBrYXRhIDMKY29udG9oIGxhaW4gbm9tb3Ig"
            + "MjQga2F0YSBjb250b2ggbGFpbiBub21vciAzNyBrYXRhIG50b2ggbGFpbiBub21vciAxMSBr"
            + "YXRhIG9oIGxhaW4gbm9tb3IgNDIga2F0YSAgbGFpbiBub21vciAzOSBrYXRhIGFpbiBub21v"
            + "ciAzMyBrYXRhIGFsaSB1bnR1ayBrYW11cyBrZWR1YSAyCmNvbnRvaCBsYWluIG5vbW9yIDQ3"
            + "IGthdGEga2FsaSB1bnR1ayBrYW11cyBrZWR1YSAwCmNvbnRvaCBsYWluIG5vbW9yIDIga2F0"
            + "YSBhbGkgdW50dWsga2FtdXMga2VkdWEgMApjb250b2ggbGFpbiBub21vciAzNSBrYXRhIGFs"
            + "aSB1bnR1ayBrYW11cyBrZWR1YSAwCmNvbnRvaCBsYWluIG5vbW9yIDAga2F0YSBibGkgdW50"
            + "dWsga2FtdXMga2VkdWEgNgpjb250b2ggbGFpbiBub21vciAxMyBrYXRhIGJsaSB1bnR1ayBr"
            + "YW11cyBrZWR1YSAzCmNvbnRvaCBsYWluIG5vbW9yIDMyIGthdGEgYmxpIHVudHVrIGthbXVz"
            + "IGtlZHVhIDIKY29udG9oIGxhaW4gbm9tb3IgMTcga2F0YSBibGkgdW50dWsga2FtdXMga2Vk"
            + "dWEgNQpjb250b2ggbGFpbiBub21vciAyNiBrYXRhIGJhbGkgdW50dWsga2FtdXMga2VkdWEg"
            + "Mwpjb250b2ggbGFpbiBub21vciAzMSBrYXRhIGxpIHVudHVrIGthbXVzIGtlZHVhIDQKY29u"
            + "dG9oIGxhaW4gbm9tb3IgMjUga2F0YSBibGkgdW50dWsga2FtdXMga2VkdWEgMgpjb250b2gg"
            + "bGFpbiBub21vciA0NCBrYXRhIGJrYWxpIHVudHVrIGthbXVzIGtlZHVhIDIKY29udG9oIGxh"
            + "aW4gbm9tb3IgOSBrYXRhIGxpIHVudHVrIGthbXVzIGtlZHVhIDIKY29udG9oIGxhaW4gbm9t"
            + "b3IgNTgga2F0YSBiYWxpIHVudHVrIGthbXVzIGtlZHVhIDEKY29udG9oIGxhaW4gbm9tb3Ig"
            + "MSBrYXRhIGJsaSB1bnR1ayBrYW11cyBrZWR1YSAxCmNvbnRvaCBsYWluIG5vbW9yIDI5IGth"
            + "dGEgYiBrYXRhIGJlcmJlZGEgc2FtYSBzZWthbGkgdW50dWsga2FtdXMga2VkdWEgMwpjb250";

    static final String KECIL_ZST =
            "KLUv/WRBACUCALLEDRDA60CkjKxwVZasbQDACDkswG8/Rkd17MRTrZvrW8+hzpcN1pvBjC+o"
            + "0pH14cH5hvcRXWT9uRUCAFM3KFEaPJgBPrv7Zw==";
}
