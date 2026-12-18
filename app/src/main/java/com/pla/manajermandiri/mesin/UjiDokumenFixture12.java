package com.pla.manajermandiri.mesin;

/**
 * Fixture nyata sisa27 lanjutan dari c44 DjVuLibre 3.5.28:
 * gradien kecil yang dulu selisih dari ddjvu karena
 * register tetangga kanan jauh lintasan baris wavelet
 * invers pada kurang dari delapan sampel, dan dokumen
 * JB2 kamus bersama/komentar/non-simbol. Hash piksel
 * ddjvu-nya diuji di UjiDokumenSisa27.
 */
final class UjiDokumenFixture12 {
    private UjiDokumenFixture12() {}

    /** Gradien warna 32x32 (x*8, y*8, 128), c44 74+15+10 irisan. */
    static byte[] iw44Grad32() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AAAB2REpWVUlORk8AAAAKACAAIBgAZAAWAUJHNDQAAAApAEoBAgAgACCK" +
                "8+3CHXsM/pEMSyZxN+u//yAYl4MGlGQDn2iI313iv38AQkc0NAAAAA0BD/nZj8GbIJwD" +
                "ZI7vAEJHNDQAAAAQAgoXyA6CMBHdDAjRYVz6nA==");
    }

    /** Gradien abu-abu 64x64 ((x*4+y*2) mod 256), c44 74+15+10 irisan. */
    static byte[] iw44Abu64() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AAAH9REpWVUlORk8AAAAKAEAAQBgAZAAWAUJHNDQAAACfAEoBAgBAAECK" +
                "/O8rhYVCfpTdkklbH9ItBUEP76mNvbAh9y0l4wzOwcrA0acXNg7/y5oA2Ogicm2fWAO2" +
                "BeUNcCyw+Dw5waKjYtEOq5WHK9L+e4KMkWt7zGt0MvAP04kdXxBZxHioV5EWxHSwPPB/" +
                "Qsi6WtMfs6ynV2Xt0aLRJFPYcaD16V/XB+UC8g60ZEviKX+ZFlRhJ1TXl1XLnICgAEJH" +
                "NDQAAACzAQ/0tqFIRBa8wEyEuX5MfktOd2wrt+Rm+T1PX/lwbB7L+bR798inprW7iLeY" +
                "kGyqLauW8DZvHpdOEGC5GsXpGUksAVfK3DCrf/z0pL95CIiqgkatCSnVQ1CfrjdV3j2M" +
                "+qSX3RcQSmkBsKydAfDyY8vL03Oirc/Xu8KcTUdWv6tzedDzclGAuCGvTt3/MYUefD3Z" +
                "2zAArLVHzPd86BzcSWSrFGD4+xU+nbIpRrR74p59Ml8AQkc0NAAAAHsCCvDb5/jqh4S/" +
                "UqFlpkCvIi2SxNDVAZ4h9U7KgECq8y+0m0qcN/3OgOdOZ8zYLcZWBrO8kSaDX9ZndoeM" +
                "lKrOOYgE2Inipq+KrEWY47OKZAykqsEVt49hg1LKudfm35OK7rFYhj9JdVn/ScoZBhLZ" +
                "0JD/4FxfUIHwghk=");
    }

    /** Gradien warna 64x48 (x*4, y*5, 128), c44 74+15+10 irisan. */
    static byte[] iw44Grad64() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AAACkREpWVUlORk8AAAAKAEAAMBgAZAAWAUJHNDQAAAA9AEoBAgBAADCK" +
                "/MhPavG+I/4usnPzK0H/+Mbkq+ln//zGIVSZZ8wsFLcbzaV8wO+tJN0DBDCDyIjJ8Fti" +
                "fQBCRzQ0AAAAEQEP/EF+QnMNRacG2kiiaFG/AEJHNDQAAAAmAgr6FVB2hSq4KmzdhjH4" +
                "S5CjbsnVxRsNI7Pw7P7hzhsuRsoWuz8=");
    }

    /**
     * Dokumen bundled 120x80: FORM:DJVI Djbz kamus bersama
     * empat simbol (langsung, refinement pustaka, komentar,
     * reset bilangan) dirujuk INCL oleh halaman Sjbz yang
     * memakai warisan kamus, refinement cocok, non-simbol
     * mutlak, komentar, dan reset; dirakit djvumake/djvm
     * DjVuLibre 3.5.28, masker ddjvu 522 piksel hitam.
     */
    static byte[] jb2KamusBersama() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AAAFlREpWTURJUk0AAAArgQACAAAARAAAALj//96/iiADM8d9Uae4g0Ic" +
                "AfoOfy92OTkY7Zdi1IELPwBGT1JNAAAAa0RKVklEamJ6AAAAXxA6Bz07U3sVusf2ND0u" +
                "ITo+1eCQ3d8pD/LQ+IYWxiSegLfGgCYJomIeLk/ReEx4nrrQFH4rCbxXAanXa0J/htCY" +
                "ExRVWiBKMFj5S2i15SUbAArvkbp3gAL5X6qrLZIfAEZPUk0AAACxREpWVUlORk8AAAAK" +
                "AHgAUBgALAEWAUlOQ0wAAAAKc2hhcmVkLmlmZlNqYnoAAACBEDIHbTtWJtkBDKXTmyd9" +
                "PNz0sGB7aXFCII9hJSKRDOSd1/fQU5LOg5ApiUBxv5wCXwtzBhuAz69TB9jO97gS2Os6" +
                "K3G4pky9DoC63eV5XVcmFokTydlWCytSWcc9yzWchdCJGrAjLOgzBt/vuoCUMYuARtN+" +
                "2UtUm6gQQKxNmAy/");
    }
}
