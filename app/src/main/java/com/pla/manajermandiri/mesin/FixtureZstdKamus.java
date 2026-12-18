package com.pla.manajermandiri.mesin;

import java.nio.charset.StandardCharsets;

/**
 * Fixture kamus Zstandard asli dari zstd CLI 1.5.5 di VM
 * (2026-12-18): kamus terformat hasil --train (3665 byte, ID
 * kamus 2136885997), bingkai kecil terkompresi -19 dengan kamus
 * itu (dengan dan tanpa ID kamus), dan bingkai dengan kamus
 * mentah 2000 byte pertama teks pola. Isi hasil ada di isiKecil.
 */
final class FixtureZstdKamus {
    private FixtureZstdKamus() {}

    static byte[] isiKecil() {
        String baris = "pijat lutfi anwar babat lamongan sehat bugar "
                + "terapi urut tradisional jawa pijat lutfi anwar "
                + "babat lamongan\n";
        return (baris + baris + baris).getBytes(
                StandardCharsets.UTF_8);
    }

    static final String KAMUS_ZSTD =
"N6Qw7O1KXn8xEIBOOvz///////////////////8/3ExuCZFfN7Hx0LO7zexuM7vbzO42s7vN7G4j"
            + "H2MAABgUEhJM6FWLFQAEAECBAgIYTIyMUa4aEeJkZ5AxhgAAAAAAAAAAAAAAAAAA1H0AAAAAAAAA"
            + "AAAAAAAAAAAAAQAAAAQAAAAIAAAAYXIgcGlqYXQgbHV0ZmkgcGlqYXQgdXJ1dCBidWdhciB0cmFk"
            + "aXNpb25hbCB1cnV0IGp1dGZpIHRlcmFwaSBqYXdhIHNlaGF0IGx1dGZpIGJhYmF0IGxhbW9uZ2Fu"
            + "IGphd2EgcyBsdXRmaSBhbndhciB0cmFkaXNpb25hbCB0ZXJhcGkgdHJhZGlzaW9uYWwgamF3YSBh"
            + "ZGlzaW9uYWwgcGlqYXQgdXJ1dCBidWdhciBzZWhhdCB0cmFkaXNpb25hbCB1cnV0IGFyYWRpc2lv"
            + "bmFsIGphd2EgcGlqYXQgYnVnYXIgamF3YSBidWdhciBqYXdhIGphd2EgcyBqYXdhIGFud2FyIGJ1"
            + "Z2FyIHNlaGF0IGx1dGZpIGphd2EgbGFtb25nYW4gdXJ1dCBqd2FyIGJ1Z2FyIGxhbW9uZ2FuIHBp"
            + "amF0IHRlcmFwaSB0cmFkaXNpb25hbCBqYXdhIHNqYXdhIGx1dGZpIHVydXQgdGVyYXBpIHRlcmFw"
            + "aSBqYXdhIGxhbW9uZ2FuIHVydXQgdW9uZ2FuIGFud2FyIGJhYmF0IGxhbW9uZ2FuIHBpamF0IGFu"
            + "d2FyIGphd2EgdXJ1dCBsIGFud2FyIGx1dGZpIHVydXQgYW53YXIgcGlqYXQgamF3YSBsYW1vbmdh"
            + "biB1cnV0IHNyIHRlcmFwaSBiYWJhdCBiYWJhdCBiYWJhdCBhbndhciBwaWphdCBqYXdhIGphd2Eg"
            + "anV0IGJ1Z2FyIGxhbW9uZ2FuIGphd2EgdGVyYXBpIGxhbW9uZ2FuIGphd2EgdXJ1dCBzdCBidWdh"
            + "ciBzZWhhdCBzZWhhdCB0cmFkaXNpb25hbCB0cmFkaXNpb25hbCB1cnV0IHR0IHRyYWRpc2lvbmFs"
            + "IGJhYmF0IGJhYmF0IHBpamF0IHRyYWRpc2lvbmFsIGphd2EgdG4gdXJ1dGxhbW9uZ2FuIGphd2Eg"
            + "dXJ1dCBhbiB0cmFkaXNpb25hbCBwaWphdCBidWdhciB0ZXJhcGkgdXJ1dCBsdXRmaSB1cnV0IHNi"
            + "YXQgYW53YXIgamF3YSBwaWphdCBidWdhciBwaWphdCBwaWphdCBqYXdhIGphd2EgbHV0IHRyYWRp"
            + "c2lvbmFsIGJ1Z2FyIHRyYWRpc2lvbmFsIGFud2FyIGphd2EgamF3YSB0bndhciBzZWhhdCBwaWph"
            + "dCBhbndhciBsYW1vbmdhbiB1cnV0IHRlcmFwaSBqYXdhIHVuZ2FuIHVydXQgcGlqYXQgYnVnYXIg"
            + "dXJ1dCBidWdhciBqYXdhIGx1dGZpIGphd2EganJhcGkgYnVnYXIgamF3YSB1cnV0IGJhYmF0IGx1"
            + "dGZpIGJhYmF0IGphd2EgamF3YSBwIHRlcmFwaSBzZWhhdCBsdXRmaSB1cnV0IHRlcmFwaSBzZWhh"
            + "dCBidWdhciB1cnV0IHB0IHRlcmFwaSB0cmFkaXNpb25hbCB1cnV0IHNlaGF0IHRyYWRpc2lvbmFs"
            + "IGphd2EgYnNlaGF0IHNlaGF0IGx1dGZpIGxhbW9uZ2FuIHVydXQgYW53YXIgbHV0ZmkgamF3YSBs"
            + "aXNpb25hbCBsYW1vbmdhbiB1cnV0IGx1dGZpIHRlcmFwaSBsYW1vbmdhbiBqYXdhIGp1cnV0IHBp"
            + "amF0IHRyYWRpc2lvbmFsIGx1dGZpIGxhbW9uZ2FuIGx1dGZpIHVydXQgcHVnYXIgdHJhZGlzaW9u"
            + "YWwgYnVnYXIgdXJ1dCB1cnV0IGFud2FyIGphd2EgdXJ1dCBqdWdhciBiYWJhdCBsYW1vbmdhbiBi"
            + "dWdhciBidWdhciBsdXRmaSBidWdhciB1cnV0IGFsYW1vbmdhbiBzZWhhdCBwaWphdCBwaWphdCBs"
            + "dXRmaSB1cnV0IGFud2FyIHVydXQgYmFkaXNpb25hbCB0cmFkaXNpb25hbCB0ZXJhcGkgdXJ1dCB1"
            + "IGxhbW9uZ2FuIGphd2EgYnVnYXIgc2VoYXQgamF3YSBsdXRmaSBhbndhciBqYXdhIHQgdGVyYXBp"
            + "IGx1dGZpIHBpamF0IHVydXQgcGlqYXQgbHV0ZmkgdGVyYXBpIGphd2EgYW1vbmdhbiBqYXdhIHVy"
            + "dXQgcGlqYXQgYnVnYXIgcGlqYXQgbGFtb25nYW4gdXJ1dCB0dCBsdXRmaSBqYXdhIGJ1Z2FyIGx1"
            + "dGZpIGFud2FyIGJhYmF0IHRlcmFwaSBqYXdhIHB3YSBsYW1vbmdhbiBqYXdhIGFud2FyIGJhYmF0"
            + "IGxhbW9uZ2FuIGJ1Z2FyIHVydXQgc29uZ2FuIGphd2EgbHV0ZmkgYmFiYXQgamF3YSB0ZXJhcGkg"
            + "bGFtb25nYW4gdXJ1dCBsbmFsIGphd2EgamF3YSBiYWJhdCBsdXRmaSBwaWphdCBwaWphdCBhbndh"
            + "ciBqYXdhIHN1dGZpIHVydXQgamF3YSB1cnV0IGJhYmF0IGJ1Z2FyIGJhYmF0IGx1dGZpIGphd2Eg"
            + "cyBsdXRmaSBwaWphdCB1cnV0IHVhdCBwaWphdCB0cmFkaXNpb25hbCBwaWphdCBqYXdhIHNlaGF0"
            + "IGx1dGZpIHVydXQgdGF0IGJhYmF0IGxhbW9uZ2FuIGJ1Z2FyIGphd2EgbGFtb25nYW4gYnVnYXIg"
            + "amF3YSBhIGJ1Z2FyIHRlcmFwaSBwaWphdCBwaWphdCBidWdhciBidWdhciBiYWJhdCB1cnV0IGog"
            + "amF3YSBqYXdhIGFud2FyIGxhbW9uZ2FuIGFud2FyIHBpamF0IHNlaGF0IGphd2EganQgbGFtb25n"
            + "YW4gamF3YSBwaWphdCBzZWhhdCBhbndhciBiYWJhdCBhbndhciBsdXRmaWphdCBqYXdhIHRyYWRp"
            + "c2lvbmFsIHRyYWRpc2lvbmFsIGx1dGZpIHNlaGF0IHRyYWRhIGx1dGZpIHBpamF0IGJhYmF0IGx1"
            + "dGZpIHRlcmFwaSB0ZXJhcGkgYnVnYXIgbGFtb3QgcGlqYXQgYW53YXIgYnVnYXIgdGVyYXBpIHNl"
            + "aGF0IGx1dGZpIGx1dGZpIGFud2FyYXIgdXJ1dCB0ZXJhcGkgdGVyYXBpIGJhYmF0IGx1dGZpIGJh"
            + "YmF0IGFud2FyIGFud2FzZWhhdCBiYWJhdCBidWdhciB1cnV0IGxhbW9uZ2FuIHRyYWRpc2lvbmFs"
            + "IHRyYWRpc2x1dGZpIGx1dGZpIHVydXQgYmFiYXQgdHJhZGlzaW9uYWwgdXJ1dCBsdXRmaSBhbndh"
            + "bGFtb25nYW4gYW53YXIgYnVnYXIgc2VoYXQgYmFiYXQgbHV0ZmkgamF3YSB0ZXJhcGl0IGFud2Fy"
            + "IHRyYWRpc2lvbmFsIGJhYmF0IHRyYWRpc2lvbmFsIGJ1Z2FyIHVydXQgdWF0IHVydXQgdHJhZGlz"
            + "aW9uYWwgbGFtb25nYW4gbHV0ZmkgbGFtb25nYW4gdHJhZGlzYXBpIHNlaGF0IGx1dGZpIHRyYWRp"
            + "c2lvbmFsIGFud2FyIHNlaGF0IGJ1Z2FyIHNlaGF0cmFkaXNpb25hbCBqYXdhIGxhbW9uZ2FuIGxh"
            + "bW9uZ2FuIHVydXQgYmFiYXQgbGFtb3VnYXIgdHJhZGlzaW9uYWwgbHV0ZmkgamF3YSB0cmFkaXNp"
            + "b25hbCB1cnV0IHBpamF0b25hbCB1cnV0IGJhYmF0IHNlaGF0IHNlaGF0IHBpamF0IGJhYmF0IGFu"
            + "d2FyIGJ1Z2FpamF0IHNlaGF0IGphd2EgYmFiYXQgYnVnYXIgYnVnYXIgYmFiYXQgcGlqYXQgYnVn"
            + "YXQgbHV0Zmkgc2VoYXQgdXJ1dCBhbndhciB0ZXJhcGkgdHJhZGlzaW9uYWwgbGFtb25ncGlqYXQg"
            + "bHV0ZmkgdXJ1dCBidWdhciBwaWphdCB1cnV0IHNlaGF0IHNlaGF0IGxhbW9qYXQgYW53YXIgYmFi"
            + "YXQgbHV0ZmkgdHJhZGlzaW9uYWwgc2VoYXQgYW53YXIgdGVyYSBqYXdhIHNlaGF0IHRlcmFwaSB0"
            + "cmFkaXNpb25hbCBwaWphdCB0ZXJhcGkgamF3YSB0c2lvbmFsIGJhYmF0IGJhYmF0IGphd2EgcGlq"
            + "YXQgcGlqYXQgYW53YXIgdXJ1dCB0cmF0ZXJhcGkgcGlqYXQgamF3YSBsYW1vbmdhbiBqYXdhIHVy"
            + "dXQgdGVyYXBpIHVydXQgbCB0ZXJhcGkgYW53YXIgbGFtb25nYW4gcGlqYXQgbGFtb25nYW4gdGVy"
            + "YXBpIGJhYmF0YWwgbHV0ZmkgbGFtb25nYW4gbGFtb25nYW4gc2VoYXQgamF3YSBsdXRmaSB0ZXJh"
            + "cGltb25nYW4gYmFiYXQgamF3YSBhbndhciBqYXdhIGphd2EgdXJ1dCB1cnV0IGxhbW9uZ2FyIGxh"
            + "bW9uZ2FuIGJ1Z2FyIHRlcmFwaSBidWdhciBhbndhciBzZWhhdCBwaWphdCBiIGFud2FyIHNlaGF0"
            + "IGJ1Z2FyIGphd2EgYnVnYXIgbHV0ZmkgYnVnYXIgYmFiYXQgdXIgdXJ1dCBiYWJhdCBzZWhhdCBs"
            + "dXRmaSBiYWJhdCB0ZXJhcGkgbHV0ZmkgbHV0Zmkgc2F0IHNlaGF0IGFud2FyIHBpamF0IGx1dGZp"
            + "IHBpamF0IHVydXQgYnVnYXIgdHJhZGlzcGlqYXQgdHJhZGlzaW9uYWwgdGVyYXBpIGxhbW9uZ2Fu"
            + "IGFud2FyIHVydXQgamF3YSA=";

    static final String KECIL_DICT_ZST =
"KLUv/WftSl5/QQC9AAAQcAoH/FNX6ZvdwEVzldu4dG2H1RrQGz67+2c=";

    static final String KECIL_DICT_NOID_ZST =
"KLUv/WRBAL0AABBwCgf8U1fpm93ARXOV27h0bYfVGtAbPrv7Zw==";

    static final String KECIL_RAWDICT_ZST =
"KLUv/WRBAM0AABBwCgeAwA9TN6gm4IGlN0g5WDma6dgcESQ+u/tn";

    static final String KAMUS_MENTAH =
"QmFyaXMgMDogamF3YSBsdXRmaSBwaWphdCB0aW11ciBsYW1vbmdhbiBiYWJhdCBiYWJhdCBhbndh"
            + "ciB0aW11ciBsdXRmaSBqYXdhIHRpbXVyIHVydXQgbHV0ZmkKQmFyaXMgMTogdHJhZGlzaW9uYWwg"
            + "YnVnYXIgcGlqYXQgcGlqYXQgbHV0ZmkgYmFiYXQgYmFiYXQgdXJ1dCB0cmFkaXNpb25hbCBwaWph"
            + "dCB1cnV0IGJhYmF0IHRpbXVyIGphd2EKQmFyaXMgMjogdGltdXIgdXJ1dCBidWdhciBiYWJhdCB0"
            + "ZXJhcGkgdHJhZGlzaW9uYWwgbGFtb25nYW4gcGlqYXQgYW53YXIgdGltdXIgYnVnYXIgc2VoYXQg"
            + "bGFtb25nYW4gYW53YXIKQmFyaXMgMzogYmFiYXQgc2VoYXQgbHV0ZmkgbHV0ZmkgYnVnYXIgbHV0"
            + "Zmkgc2VoYXQgc2VoYXQgdHJhZGlzaW9uYWwgbGFtb25nYW4gcGlqYXQgdGltdXIgdGVyYXBpIHVy"
            + "dXQKQmFyaXMgNDogbHV0ZmkgYnVnYXIgbHV0ZmkgdXJ1dCBsYW1vbmdhbiBqYXdhIHRyYWRpc2lv"
            + "bmFsIHNlaGF0IHRyYWRpc2lvbmFsIGJhYmF0IHRpbXVyIGx1dGZpIHBpamF0IGphd2EKQmFyaXMg"
            + "NTogYmFiYXQgbGFtb25nYW4gbHV0ZmkgYmFiYXQgbHV0ZmkgYnVnYXIgbGFtb25nYW4gdGVyYXBp"
            + "IGphd2Egc2VoYXQgYW53YXIgc2VoYXQgc2VoYXQgYmFiYXQKQmFyaXMgNjogamF3YSBsYW1vbmdh"
            + "biB0aW11ciBqYXdhIGphd2EgbHV0ZmkgdHJhZGlzaW9uYWwgamF3YSBhbndhciB1cnV0IHRpbXVy"
            + "IGJhYmF0IGFud2FyIHRlcmFwaQpCYXJpcyA3OiBidWdhciBsYW1vbmdhbiBqYXdhIHRpbXVyIHVy"
            + "dXQgYmFiYXQgamF3YSBzZWhhdCBwaWphdCBiYWJhdCBwaWphdCBzZWhhdCBidWdhciBsYW1vbmdh"
            + "bgpCYXJpcyA4OiBsdXRmaSBiYWJhdCB0cmFkaXNpb25hbCB0aW11ciBzZWhhdCBiYWJhdCBqYXdh"
            + "IHRlcmFwaSBidWdhciBqYXdhIHRlcmFwaSBhbndhciBsYW1vbmdhbiBhbndhcgpCYXJpcyA5OiBi"
            + "YWJhdCB0aW11ciB1cnV0IHVydXQgbGFtb25nYW4gdGltdXIgdHJhZGlzaW9uYWwgYnVnYXIgdHJh"
            + "ZGlzaW9uYWwgYnVnYXIgc2VoYXQgYmFiYXQgYW53YXIgdXJ1dApCYXJpcyAxMDogdGVyYXBpIGx1"
            + "dGZpIHBpamF0IGx1dGZpIGFud2FyIGphd2EgYW53YXIgamF3YSBidWdhciB0cmFkaXNpb25hbCBs"
            + "dXRmaSBidWdhciBidWdhciB0cmFkaXNpb25hbApCYXJpcyAxMTogdGVyYXBpIHVydXQgbGFtb25n"
            + "YW4gdXJ1dCBwaWphdCBqYXdhIHRpbXVyIGx1dGZpIGphd2EgdXJ1dCBsYW1vbmdhbiBqYXdhIHNl"
            + "aGF0IGx1dGZpCkJhcmlzIDEyOiBsYW1vbmdhbiBidWdhciBhbndhciB0ZXJhcGkgcGlqYXQgdGlt"
            + "dXIgdGltdXIgbGFtb25nYW4gdXJ1dCBhbndhciB1cnV0IGx1dGZpIGphd2EgbGFtb25nYW4KQmFy"
            + "aXMgMTM6IGphd2EgdXJ1dCB0cmFkaXNpb25hbCBiYWJhdCBhbndhciBzZWhhdCBhbndhciB1cnV0"
            + "IHVydXQgcGlqYXQgdHJhZGlzaW9uYWwgc2VoYXQgdGVyYXBpIHBpamF0CkJhcmlzIDE0OiBsdXRm"
            + "aSBzZWhhdCBsYW1vbmdhbiBiYWJhdCBwaWphdCBiYWJhdCB0cmFkaXNpb25hbCBsdXRmaSBsdXRm"
            + "aSB0aW11ciB0ZXJhcGkgbHV0ZmkgdXJ1dCBhbndhcgpCYXJpcyAxNTogYW53YXIgamF3YSB0ZXJh"
            + "cGkgdXJ1dCBhbndhciBsYW1vbmdhbiB1cnV0IHRyYWRpc2lvbmFsIGJ1Z2FyIGJhYmF0IHVydXQg"
            + "dGltdXIgdGltdXIgYmFiYXQKQmFyaXMgMTY6IHRpbXVyIGxhbW9uZ2FuIGJ1Z2FyIGphd2EgamF3"
            + "YSBzZWhhdCB0ZXJhcGkgdXJ1dCB0ZXJhcGkgbHV0ZmkgYmFiYXQgYmFiYXQgbHV0Zmkgc2VoYXQK"
            + "QmFyaXMgMTc6IHBpamF0IHRyYWRpc2lvbmFsIHVydXQgYmFiYXQgdHJhZGlzaW9uYWwgYmFiYXQg"
            + "cGlqYXQgbHV0ZmkgdGltdXIgamF3YSBwaWphdCBiYWJhdCBsdXRmaSBwaWphdApCYXJpcyAxODog"
            + "c2VoYXQgbHV0ZmkgdXJ1dCBiYWJhdCBsYW1vbmdhbiBqYXdhIHRlcmFwaSBiYWJhdCB1cnV0IGFu"
            + "d2FyIHRpbXVyIHRyYWRpc2lvbmFsIHRyYWRpc2lvbmFsIHRlcmFwaQpCYXJpcyAxOTogYmFiYXQg"
            + "dGVyYXBpIGJ1Z2FyIGJhYmF0IGx1dGZpIGx1dGZpIGphd2EgYnVnYXIgc2VoYXQgYnVnYXIgYnVn"
            + "YXIgdGU=";
}
