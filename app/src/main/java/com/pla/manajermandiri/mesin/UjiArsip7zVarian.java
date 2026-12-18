package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Uji 7z varian penyandi fixture nyata (Deflate, BZip2,
 *  AES-256, BCJ2, BCJ IA64, berkas kosong saja);
 *  dijalankan UjiSisaArsip.main, fixture-nya di berkas ini. */
final class UjiArsip7zVarian extends UjiSisaArsip {
    private UjiArsip7zVarian() {}

    /** 7z varian penyandi fixture arsip nyata
     *  (bagian 7z dari uji varian terkompresi). */
    static void ujiVarian7z(File kerja) throws IOException {
        StringBuilder kecil = new StringBuilder();
        for (int i = 0; i < 3; i++)
            kecil.append("Halo Bos, ini berkas kecil untuk fixture 7z.\n");
        byte[] isiKecil = kecil.toString().getBytes(StandardCharsets.UTF_8);
        String[][] penyandi = {
                {"Deflate", FIXTURE_7Z_DEFLATE},
                {"BZip2", FIXTURE_7Z_BZIP2}};
        for (String[] pasangan : penyandi) {
            File arsip = tulis(kerja, "fixture-" + pasangan[0] + ".7z",
                    dariBase64(pasangan[1]));
            File tujuan = new File(kerja, "keluar-fixture-" + pasangan[0]);
            int n = MesinArsipRar7z.ekstrak(arsip, tujuan);
            periksa(n == 1, "7z " + pasangan[0] + " jumlah berkas 1 (dapat "
                    + n + ")");
            periksaIsi(tujuan, "kecil.txt", isiKecil, "7z " + pasangan[0]);
        }

        // 7z AES-256 kepala terenkripsi (sandi SandiUji123):
        // tanpa sandi perlu-sandi, sandi salah sandi-salah,
        // sandi benar isi sama persis.
        File aes = tulis(kerja, "fixture-aes.7z",
                dariBase64(FIXTURE_7Z_AES_KEPALA));
        try {
            MesinArsipRar7z.ekstrak(aes, new File(kerja, "keluar-aes-tanpa"));
            periksa(false, "7z AES tanpa sandi (seharusnya perlu sandi)");
        } catch (MesinArsipRar7z.PerluSandiException e) {
            periksa(e.getMessage().contains("AES-256"),
                    "7z AES tanpa sandi perlu-sandi: " + e.getMessage());
        }
        try {
            MesinArsipRar7z.ekstrak(aes, new File(kerja, "keluar-aes-salah"),
                    "SandiSalah123".toCharArray());
            periksa(false, "7z AES sandi salah (seharusnya sandi-salah)");
        } catch (MesinArsipRar7z.SandiSalahException e) {
            periksa(true, "7z AES sandi salah sandi-salah: " + e.getMessage());
        }
        File tujuanAes = new File(kerja, "keluar-fixture-aes");
        int nAes = MesinArsipRar7z.ekstrak(aes, tujuanAes,
                "SandiUji123".toCharArray());
        periksa(nAes == 1, "7z AES kepala terenkripsi jumlah berkas 1 "
                + "(dapat " + nAes + ")");
        periksaIsi(tujuanAes, "kecil.txt", isiKecil,
                "7z AES kepala terenkripsi");

        // 7z BCJ2 cabang LZMA2 (p7zip nyata): kode-mini.bin +
        // teks-mini.txt (kalimat x10).
        File bcj2 = tulis(kerja, "fixture-bcj2.7z", dariBase64(FIXTURE_BCJ2));
        File tujuanBcj2 = new File(kerja, "keluar-fixture-bcj2");
        int nBcj2 = MesinArsipRar7z.ekstrak(bcj2, tujuanBcj2);
        StringBuilder teksMini = new StringBuilder();
        for (int i = 0; i < 10; i++)
            teksMini.append("Pijat Lutfi Anwar di Babat Lamongan, "
                    + "pijat capek-capek satu jam. ");
        periksa(nBcj2 == 2, "7z BCJ2 jumlah berkas 2 (dapat " + nBcj2 + ")");
        periksaIsi(tujuanBcj2, "teks-mini.txt",
                teksMini.toString().getBytes(StandardCharsets.UTF_8),
                "7z BCJ2");
        periksaCrc(tujuanBcj2, "kode-mini.bin", 2000, 0x5D79C942L, "7z BCJ2");

        // 7z BCJ IA64+LZMA2 (7-Zip nyata) dan BZip2 blok acak lama.
        File ia64 = tulis(kerja, "fixture-ia64.7z",
                dariBase64(FIXTURE_7Z_IA64));
        File tujuanIa64 = new File(kerja, "keluar-fixture-ia64");
        int nIa64 = MesinArsipRar7z.ekstrak(ia64, tujuanIa64);
        periksa(nIa64 == 1, "7z BCJ IA64 jumlah berkas 1 (dapat "
                + nIa64 + ")");
        periksaCrc(tujuanIa64, "kode-ia64-kecil.bin", 4109,
                0xDF319E0BL, "7z BCJ IA64");
        // 7z BCJ IA64+LZMA2 tepi (7-Zip 23.01 nyata,
        // -m0=IA64 -m1=LZMA2): bit 9-11 semua pola, qp dan
        // bit lain nonzero, rel negatif, limpahan tanda
        // imm21, bundel penuh terakhir pas kelipatan 16.
        // Penyandi 7z hanya mengonversi bit 9-11 nol (beda
        // dari Itanium RAR4); isi diperiksa byte-per-byte.
        File ia64Tepi = tulis(kerja, "fixture-ia64-tepi.7z",
                dariBase64(FIXTURE_7Z_IA64_TEPI));
        File tujuanIa64Tepi = new File(kerja, "keluar-fixture-ia64-tepi");
        int nIa64Tepi = MesinArsipRar7z.ekstrak(ia64Tepi,
                tujuanIa64Tepi);
        periksa(nIa64Tepi == 1, "7z BCJ IA64 tepi jumlah berkas 1 "
                + "(dapat " + nIa64Tepi + ")");
        periksaIsi(tujuanIa64Tepi, "kode-ia64-tepi.bin",
                UjiArsipItaniumPpm.kodeIa64Tepi7z(), "7z BCJ IA64 tepi");
        periksaCrc(tujuanIa64Tepi, "kode-ia64-tepi.bin", 16480,
                0x10FC8BB3L, "7z BCJ IA64 tepi");
        File bzAcak = tulis(kerja, "fixture-bzip2-acak.7z",
                dariBase64(FIXTURE_7Z_BZIP2_ACAK));
        File tujuanBzAcak = new File(kerja, "keluar-fixture-bzip2-acak");
        int nBzAcak = MesinArsipRar7z.ekstrak(bzAcak, tujuanBzAcak);
        periksa(nBzAcak == 1, "7z BZip2 blok acak jumlah berkas 1 "
                + "(dapat " + nBzAcak + ")");
        periksaCrc(tujuanBzAcak, "kecil-asli.bin", 6467,
                0x105CF48EL, "7z BZip2 blok acak");

        // 7z hanya berkas kosong tanpa aliran data: tidak ditolak.
        List<String[]> kosongSaja = new ArrayList<>();
        kosongSaja.add(new String[]{"kosong.txt", ""});
        File kosong = tulis(kerja, "kosong-saja.7z",
                bangun7zHanyaKosong(kosongSaja));
        File tujuanKosong = new File(kerja, "keluar-kosong-saja");
        int nKosong = MesinArsipRar7z.ekstrak(kosong, tujuanKosong);
        periksa(nKosong == 1, "7z hanya berkas kosong jumlah 1 (dapat "
                + nKosong + ")");
        periksaIsi(tujuanKosong, "kosong.txt", new byte[0],
                "7z hanya berkas kosong");
    }

    /** 7z kepala polos tanpa aliran data, hanya entri kosong/folder. */
    static byte[] bangun7zHanyaKosong(List<String[]> daftar)
            throws IOException {
        ByteArrayOutputStream kepala = new ByteArrayOutputStream();
        kepala.write(0x01); // kHeader
        kepala.write(0x05); // kFilesInfo
        kepala.write(UjiArsip7z.uint64(daftar.size()));
        byte[] bitAliran = UjiArsip7z.bitset(daftar.size(), i -> true);
        kepala.write(0x0E); // kEmptyStream
        kepala.write(UjiArsip7z.uint64(bitAliran.length));
        kepala.write(bitAliran);
        byte[] bitBerkas = UjiArsip7z.bitset(daftar.size(),
                i -> daftar.get(i)[1] != null);
        kepala.write(0x0F); // kEmptyFile
        kepala.write(UjiArsip7z.uint64(bitBerkas.length));
        kepala.write(bitBerkas);
        ByteArrayOutputStream nama = new ByteArrayOutputStream();
        nama.write(0);
        for (String[] e : daftar) {
            for (char c : e[0].toCharArray()) {
                nama.write(c & 0xFF);
                nama.write((c >> 8) & 0xFF);
            }
            nama.write(0);
            nama.write(0);
        }
        kepala.write(0x11); // kName
        kepala.write(UjiArsip7z.uint64(nama.size()));
        kepala.write(nama.toByteArray());
        kepala.write(0x00);
        kepala.write(0x00);
        byte[] kepalaByte = kepala.toByteArray();
        ByteArrayOutputStream arsip = new ByteArrayOutputStream();
        arsip.write(new byte[]{0x37, 0x7A, (byte) 0xBC, (byte) 0xAF,
                0x27, 0x1C, 0, 4});
        ByteArrayOutputStream kepalaAwal = new ByteArrayOutputStream();
        tulisU64le(kepalaAwal, 0);
        tulisU64le(kepalaAwal, kepalaByte.length);
        tulisU32le(kepalaAwal, crc32(kepalaByte));
        tulisU32le(arsip, crc32(kepalaAwal.toByteArray()));
        arsip.write(kepalaAwal.toByteArray());
        arsip.write(kepalaByte);
        return arsip.toByteArray();
    }

    // Fixture 7z Deflate (7z nyata).
    private static final String FIXTURE_7Z_DEFLATE =
            "N3q8ryccAARyGAG1OQAAAAAAAABaAAAAAAAAAE0IuLK1ykEKABAQBdC9U/wDyNbe"
            + "yjXQqGlEYUpO7xTe+sXUBsJYFtwZmaakBaHCDdq3CiqfrZPgrzP/8gMBBAYAAQk5"
            + "AAcLAQABAwQBCAyAhwAICgHGr6PzAAAFARkLAAAAAAAAAAAAAAARFQBrAGUAYwBp"
            + "AGwALgB0AHgAdAAAABQKAQBAFL6Mxo7dARUGAQAggLCBAAA=";
    // Fixture 7z BZip2 (7z nyata).
    private static final String FIXTURE_7Z_BZIP2 =
            "N3q8ryccAATKs1CaXwAAAAAAAABaAAAAAAAAAFMbi19CWmg5MUFZJlNZiHruWQAA"
            + "El2AABBABQCAEEA7LZ5QIABB3/6qTSPU3qBpkaFAAAwE0Kt3CiyqTCPiG6iaF01W"
            + "a6zJd4om5dpM3Ltk2fVmrDCEkMPRdyRThQkIh67lkAEEBgABCV8ABwsBAAEDBAIC"
            + "DICHAAgKAcavo/MAAAUBGQsAAAAAAAAAAAAAABEVAGsAZQBjAGkAbAAuAHQAeAB0"
            + "AAAAFAoBAEAUvozGjt0BFQYBACCAsIEAAA==";
    // Fixture 7z AES-256 kepala terenkripsi, sandi SandiUji123.
    private static final String FIXTURE_7Z_AES_KEPALA =
            "N3q8ryccAAR8/DOosAAAAAAAAAAuAAAAAAAAAOrhltGHy15ijMxKEZNvOfxYDhqw"
            + "0Iv1Gqu54MGkzJkjyXz0c0JIiD4IeMbGo4+2Fgc6DkkCmmkbNDrkg3qiJonGvnHs"
            + "grvg+SAOh6a21bq6pmQJo+dkdi4/ntbRosX1UHvrhAvl7t9yrissCio3uZKbR4p9"
            + "lP+rI2E1sTWpNwrc61ISxBasjvCb0uW0AfTb8rT7gKjogmylx62l947CgEK0c6zi"
            + "XsseS6GhbIOH1C5km+KzohcGQAEJcAAHCwEAASQG8QcBElMPTQO2Qq9vfBbPltkB"
            + "srU0RAxqCgEOegMKAAA=";
    // Fixture 7z BCJ2 cabang LZMA2 (p7zip 23.01).
    private static final String FIXTURE_BCJ2 =
            "N3q8ryccAATYKTwxLQYAAAAAAAC+AAAAAAAAAF2/zMPgB+EEeV0AdKZbT/yR8ePN"
            + "LvI5CdiJVo18kEto5SVJ3kE3nkv4Avuw9PIOD+1Yv4KaQ+wIUj2LM6PFVHQq/MvM"
            + "PKrMslxw96WqC06Vomaz5bEyAej/XKX7laZkolUVTnhTMadWsplwrMEzuwtS62Xf"
            + "vsWotJeHBDxmecvRQUdvmB5bcf693Qxi8hIo24hBzJRpM6h0HMsJRgfjviAw5ZBa"
            + "PN3tQ7muU6Mjo2UfxNQLncSnwKsSLBB7aMXz+0r3UlMb2auZC7q8ILv5gjmUdtuS"
            + "PzxbI6BxG26plLoDVdwSElV9teKv33oWiDpTXdfXzE23hU8A6ZSU93K+zqkiATpx"
            + "zVeZg1lBaFL9KdnHbCbcsryPd6QtSW4u9JVAMuILJmiECforD6TlWnLH2s1MNA0+"
            + "TKMJj4DUTJZqFg7i3JcHYIe6jBsYzqVaWIXqznrG628OG+AUkdXU3x/7wNh1tXX8"
            + "O7Hvnbsf6Ttvw59aNN8tYmynnQ4KsNJh6hhgb0M6aBAnMsqfkOv5dXi19omQPdjt"
            + "/OGQVu6vpdq+dTWnGh6y8UY1PoXK+44wXiZJlRY+rrwY7pzV316G+C9dIYTKZOzl"
            + "YJut8dCfiwi3nEvO7XhTLK32FGgqP7KMRTyagpef1lnbzy7xHBuIDWGo1bepL4jc"
            + "xNHeZvsbigQFyFb/lBpefCsd6qED1liZLcF8yXDyfaclthVPziCl7nU1vViI6N8y"
            + "yp+2L47xseCHHsWcZkTt18+D9+UWCVNMQwAeIGrDHeUhQh69InO50GuoGzYRur2F"
            + "RJmFYNiGjxjV7XPFJbIytGkMkK+zITEo9P3ZlUL1yFwvtlFyHS2v4uUX5vzdPzvx"
            + "L0CU4p2+wWRPNCirpKYio+ju1ABbqHNUKN3AjzBCACL+lLTDuoEc8GZL9GLO/CEV"
            + "oDuV2FnK2pXHeH/G+cP0DcSCra5YvW4NLB2om2bEqlxpV1HumTdRovRMWA/9YJVV"
            + "tpS/uO87MdkQYqmWbSjUferoZ8+X0vgCetB95mTOXY+10D66ecsEz/AxvF0nmRBB"
            + "/hqwi+yR3zuLNBCE16oxr9T1+ztuW7pBqG4yKB572aBbtgrtlK9tR4LcRySDGkhp"
            + "TzOVsM2jeRBoILxAZOkGhvyBXb8rU7Vq+mUXJ4pzwvlH5FBgdA1q3pjcFcj80tIu"
            + "ZwA4rHldDa52rMsa6i86qbO+o56RxjCeM2lX/z5JcTxSaLdjc/50C/8c8sTVcQb/"
            + "TBXd8MdFFl5ay85Q5/H0B/xTOvdT7i+HUgWmeeapIb8gSI6P7jzscXpQk+jsCm2z"
            + "z89sE5Uxo3UtwCzdMpPM6PWT+cwLohTB7ddHnP55pBkZWK3AYqgSVwGNkybUaC08"
            + "Y3bfVYDUbeS0NuUGEPrZJtd1ZCPcFxmKslbgSfi1acc/ndinFE00oSBR5vWKtRRn"
            + "ppwIiGHO4CrMAuyLeuiaBN/163QfMchBdt9YFXQrq7MKLrS8oyu7Eurq5QpmgBtD"
            + "kHyBM4UXnhlkTjpz/nBHwuPQ5dcy8J99dx8s4VfESAAAADoLIoUMCcsgsbIUo8pL"
            + "fIyxt71wsl1SISYjT/gv09C6ZTN0bK6ssj54n8eO5uABYwDKXQAAaDK/NoMO0ssA"
            + "CrCjHA9e620ORfBxK6rDcSIAQn+SjMsaD8ZUKf6PfNKKjoMjmgtH6aNXrF3xIeuZ"
            + "SqBOVYd5k0hzyNZkKIegeT/ZREUiKKqT5BKD73VhjlOYgs6NTijttder1r72QbV/"
            + "Dr5hO5MZQ74LEiyVCYmlnVf0sfBQBCzelx6eAHeDAXJW8TuQOOEa2yqX1JrS9WZJ"
            + "iiquRzkoydybUiyGE3JFJxb3cxXcMl0PLy/Zy3D8oo4plBRA7NWvKw33gcoPHRbd"
            + "AOABEwCkXQAAYBBZ8PEkHl2OnQNsM3zl0LgbL4y4EfHQ92ygAG9ixvncBlPSu2YG"
            + "qn8RlVPrJAhuuL0XCUYc6vLL0Lkh4P0ctuSPQKPGgKO3E/toygdUEetgRd4lpt49"
            + "jGTOGZ8VE2NE2wZ3gAhfjwj9MBDtoycYn9gHoMxNYsNIzUonDhrOtJi2El6c78lQ"
            + "dpzvHAQLH3q9NFqCdQMyQFyiJ+WyR39bT7y0AAABBAYABAmEgS6A0oCsAAcLAQAE"
            + "ISEBACEhAQAhIQEAFAMDARsEAQUABAEDAgIGAQAMgRSBZIfiiloACA0CCYfQCgFC"
            + "yXldzbeFHAAABQIZDQAAAAAAAAAAAAAAAAAROQBrAG8AZABlAC0AbQBpAG4AaQAu"
            + "AGIAaQBuAAAAdABlAGsAcwAtAG0AaQBuAGkALgB0AHgAdAAAABkCAAAUEgEAY6o2"
            + "nc2O3QGQDzedzY7dARUKAQAggLCBIICwgQAA";
    // Fixture 7z BCJ IA64+LZMA2 (7-Zip nyata): kode-ia64-kecil.bin 4109 byte CRC DF319E0B.
    private static final String FIXTURE_7Z_IA64 =
            "N3q8ryccAATLocWu0wsAAAAAAAByAAAAAAAAACLdU7TgEAwLy10AGAAMjd9JAQx6"
            + "iN7iXVRm5lzmiJGHgvb+xsxDa+Yh4uYEzrCbUGfE/CBT3te4nLW5mLukYi4PtIa8"
            + "2iCp2Rk1rmerrSWN36xlEVxbm2Jq3gkWPXgUWbqq8Hq3efqpESxCrYBAblhh25qQ"
            + "wcZFS1VMXyfW5t5quTbSo9TdaUo3v2yjuGPY1XY7ET8dZfgqSK2Te22Lk+kYFZL1"
            + "Zc4WE+ZpmF03HErzuuWm5uzz8F1359JvDEbxPOV71lHAHt8NACa0b/OfwBRrAp96"
            + "wXdeJTkjd9AIWfOQVriv/aeiyXfImLUO7DLGTIqt11PnI3n5Z4gn+T1hoXqhy+vk"
            + "Opw92B9lrssvua1Jt6EzEoBlx9QfatzW6/4DDlMBjBS1QnDgDOgtq6he0e20LjCP"
            + "hlTTe5oLvOHhg13r/379o/dB9Uc2XZ8HGuB3t/Igj2ixSZUhojRaGkWzD/U3eq2a"
            + "VB3jPFY4Ioy7dqOMu9aBSiOaKQI363fxdRVF5vj+cQRemKuYjuh4bjAbL5TMmAY/"
            + "c0T1205gOOWFvaqyX9jNYaczU21J7/0n8e0MJvJojZeA/Iq9xFjucyUu+6I30ZrQ"
            + "QwXeQf49A3BFzEiyngh0xad1qcN9SIpF1qpKe6yUJCcXpbzV9+cBYaSl1krS5Oik"
            + "nlt0urZsrs4fb11B6rIqh90fRW3q0QjlTF/tBgi4aOltL0Bt7TW0hZVTm/hg3OlF"
            + "e0McyKva2sHYBszddITUJstj2HKS5DbDbbhRx9btJSkUejykvg/sbYpOeHK6ttQw"
            + "isF3SpCRhy0GhK1tultuFhmCNTrZwfZhwJmkD8u0GTn7jfvPpTH4oORDHT+7vSz4"
            + "WCSTF4gkTOlqpbvE0lr0YSyDcMsc0PM4j4bPDuRA9rc9ABghEYSTIjztAScfK8cQ"
            + "Oh179UsHGBQwFPWGaulWCnlViGhdtasKtYwdLGunvDf4SOnIadLRXtiIW+mpJIvk"
            + "vxHWCmqjQhFYAY+3yVJj5RG9U/Sxe0fktgIyLAlzBnG4DCfWPH6vHT2eLkzTU6vf"
            + "0GJwihVoBNFifChdn7qvTBu/NpMCNW0J8/lgBP+I3DhIFjJTW8Up+CnY8r3vWI93"
            + "e7jaVxeULdqO6IJKWtS4Y9Uh6n4ARF2p0Uf3ICZCZ/nAKC9L2YhybHrqQGvptfm1"
            + "3CPYk6OCoYqcOa+Q9x0cV8IIKQlbyQpV+iPQtiSMO4sbwfO0qzvMLCGn821UGG2v"
            + "+FrIMc6/OkWw5Q18msEHl/RloUeSgA5E23TVgpVsAq/rZBY9qu8hkYf8CALdctUH"
            + "62c+OOO/rL+KcIGyo9KfLZYk1E3m2c5eKEA8+CWJWdf5lv0atJ4LbR8PosFbk73z"
            + "xXdl5luDRxUzOlxmroxPtxumXGLf16YduFZuKjEh9NMkmceM1if2tpMtiMxma1+w"
            + "mxVGetpIuy5cUf9tvJFN9NCWM+TqH65ubgkYAUTZjfzDoou44cBIreCYPnYay9X0"
            + "QH4NRnC6u7l7HdmUSyTRsjKF41MMwRKOkfKDxMKF/Rp5Qxo24u9P+YFk3OXEIFTN"
            + "MEGJokaCSbZ0SZ8hginKSE8jM+AvsMNAH4xDWlCRve8ES6oN9Gtmp56c2pB9X+Z6"
            + "G/KDnsdGtks1kFldM+QEnJb3oMk4VE0IaBpbpoPekzP0/4DwyeBFGYV4NAKp+ge/"
            + "8kIQ+rafIv7fXZAKzhkxA1s2u6uIeqWHHpJY8NbkbbNFY/U004DigTZtlkjoA1IN"
            + "8DCBDmeacvk5iLykELQO1Nwp77IIlCIyTjS2VadQC0tZLAtzCFaUIgOQbcLvHndu"
            + "lZQzr2HckywlAQcgbVgVCEL+y6OnkKEa7e4wSMNVynvB0bM87d4s1YxRLnAoFUbQ"
            + "e2AsTHXQmdqP5s4/Ngb3nalyYzdICGKd6Tred8wseWOGlrsCJ/XB4UHU4uaGLHPy"
            + "VEOjMOGd5hbtDD5KH7b+WxPeeUWnI42pRwI8cRBh+uGoZWkqjNlKC6GrcD1BUMJv"
            + "gCtpd2cUxvQIwVYwbakjDo36DmQNkj2Nuq3STeznl0gAhoWBra92ytQAIPsVIyqW"
            + "Kfmwg8bE+e4/742Bc2hxvAfAKLMQzxozJxJ8Zxq+WQio8X8KmGrus4PScHiPzRSf"
            + "Rx0GyLY2lXiHDEpij5TFEogOjUo2ZUTMNbCvjiQEpd0URgEGgeiHDkmBlKY8N7w6"
            + "50omHcECHZNwRWN6y1qedmL17y7t26gXmSLOiGne364YRE5MMAHQaBPJNp9oz1SL"
            + "hfm4U1K0Lmiivj+TzD78R7bJxSXivLHoAueWqHUCo+x22Fkjbrvru9Zv6FO4tPKe"
            + "BYMisoVnpCV+xM4qUwthIIWRV07Vvu/yKJGQpkLcch2ZTiz3B5bK7xDMuq6ccRSV"
            + "dkluFCX/GqWuUfJefOaHLsle62iItpaIvaFOxUZ46MzvX7d4j6S25LzERMjWeW2+"
            + "ldG9xr7wGZMX6VPTDIPiuSQg9GWGEfSA7QEngoi0d8nQgXqj5oclzPCHLFxcCPbG"
            + "5CdI1GRnCEuwzd7uR8/BjUL/W0toALuxaob6nrPhY6rOqu+/fZfh33bS9CHb8xSl"
            + "qsDO0iODXx4MF16mx2MOpATz7SYQR46K3dlcnk99WZBdXTjp4zoWvhaAbxQBr2oV"
            + "fxsHwaWHjg01cOdzTJ4EzUad2vQrOW/dj5zEnxKscfL03lO/A120GMPP6Ut+QqTx"
            + "PaFRVIY3p9t6wIbOVfpTDTIFRZi8jdIqJhX5q24XHb3KWe5cPDChhM08Ol13eIs1"
            + "wJrbXbzC7Q7XCbsT6Kw19KqBucY2cFONz2ywVfgLxe6vM+JfGtfPM3/b2X94oNZG"
            + "+jHvzQaKqibwtthIbctFyvMiOM4z8XeFmuCINdKMGIpn7WjoR2ybROtFNObMsfhq"
            + "Ka6y+x0SCW9byQBG9HpekcCpPuUAvvi3nnapsO8j0mEQqXUiLeV/SoRurfw6CPyI"
            + "9r+jE8rMAJekPDM+GM2J5zXtn32WppceCj1jarRlW+lrpcJ0fIlPH7Ozz9KwxSry"
            + "0LW14gMt1AebAZ1BsNzt8ZiQJZ6deoziKGPE4njuS3UZByKI6DtAmB4sSa96mdwc"
            + "yyMSGGa0Px85MfiaSf82C5Vy2wMbPNCJxrijcEQzH2GHj4iAFdb97QbyfPrLP46Z"
            + "xlzdY72EUfQJCHrH5CXRA/6DE/r35cYFopkrmppxuugtvnNOWhzgI8nww/YEa/yL"
            + "KP8OZGpccAiqDDX1Z6XUwbgKHmNUkc5JdbcjCZo1tOPU9tbggWKSpE8sKd1hnrnp"
            + "RrWOQFgerNN22NwJj8MJ9l+Nho4bCSUQHy8UETL1gHCIyzNMWh67tu3cCRkdhDAC"
            + "kVTu8vaJkD4TeOcvVvayPkH3k2E32UyEQzdX2SoDUy3g/GfbRinBl2af0v9c7uUe"
            + "0ijDIjzYjaQil050YnpirrZhOcCX1D2ucADLIy2i1mYaTC9rFlQCXMdoE96LqvqE"
            + "R+WHRPVuUGX9KwjukgA5cfnxa5cdRDdz5y4ddCLecNuIlkSZfyNRD/iEXQQh+mIq"
            + "+w3aRM92plOwiMwv2OWjUCBuclh+ikwaJ+MHwXTqOIf1b6IBNDgCi4Z0DJBXzpO2"
            + "rExdioyubFDb9oRTSGb/SoNjUmYsZe/+UeZBu1V/OIp5RR0xPwsEeTc/gbSToZGR"
            + "7Pv5CMZ3pl99BngPSWfebK7Ggw+U+AjW1VKbv8FeYfUJuBxkn5fWZ4dsv9eUV/cH"
            + "nRQgOjoE1EG6vSNNgE6dAm3XJwAwsWT9E1tafVlY+VCwGr2dD3KQjaDWPaJOwAcN"
            + "SgL/VrZ5oNAAMEZCNN5pSa9n1PzXGwtUJIuzIK0dP6vOUjdV/aRMlmFb2euiFrnF"
            + "h48+/aoFI+7FcbbqriXh1rad1jEm1/zptN3Cy2JhuQ8VOsPF5emTtfMbR5pNxYgP"
            + "mTcvhx3YOwiAMM0gm7cJUFiaCwjxOtRGxG462x8rBsIHBtcT/wgFiiSKfSWOlyAY"
            + "KyM/wfbnT8ei4brFPAxdMpWvoiPoCKhwqKBa0o9CWHZ8pQABBAYAAQmL0wAHCwEA"
            + "AiEhAQEEAwMEAQEADJANkA0ACAoBC54x3wAABQEZAQARKQBrAG8AZABlAC0AaQBh"
            + "ADYANAAtAGsAZQBjAGkAbAAuAGIAaQBuAAAAGQIAABQKAQA2w4Qm2Y7dARUGAQAg"
            + "gLCBAAA=";
    // Fixture 7z BCJ IA64+LZMA2 tepi (7-Zip 23.01 nyata,
    // -m0=IA64 -m1=LZMA2): kode-ia64-tepi.bin 16480 byte CRC 10FC8BB3,
    // isi kodeIa64Tepi7z().
    private static final String FIXTURE_7Z_IA64_TEPI =
            "N3q8ryccAARWHDxzCQUAAAAAAACCAAAAAAAAAIHbI7vgQF8FAV0ACwAzjY93GKHM"
            + "cGq7A19xOufgbqtGw0kIhPryObKXvG0gUyDPbew+S0mDV7vcVfG8Th/yoIeBfuIz"
            + "hhEnTQ2l47zEasLReHTgU/IsdxUk4HZJtPzFySyQLwrS+0aizMtYAtLzbI9NpWQs"
            + "eCIpQu8UU+czVa6PcX6w2L/ztLLucLAptMdzFytSKSrPiDlC8VoCgubvEgxDVeCd"
            + "KrlZLKjlNfk2JmHCUToB2REGyH32FqE4m9WZJPkbWr+1p3qcwlcPVy693a1XuMq9"
            + "PVIzO5bfwruQj7hXxopcS/fBMAiUwNs2/PbzeMRG7Oqbj3gAJxqq/YauZDKH399h"
            + "NqsLpFiMbYfsP5HvNXJ6YyhanHlSi6QFqB3qlnxMD6wZbu3wk39N0q4z5l8w1Br9"
            + "cUdHzuCY0M+VDbbMh44b1E/L1bNbfD471oNlcVPLOMxkEBDZhq14i+htUQbwqZhS"
            + "ZzqLev2FYJcgKA27pb9ua1lPw7UhDq0/f7jOkhiHx2PRIKMkt90Al4RwWvGTptiD"
            + "wS+fI570i9Umh2v+OsS2PQMdM5wPPrvuHkXlAOGcczvVCW/FGCcDVSUKmO5i/+E1"
            + "eOTJlJbv05u+MVcV2S/D+vWGyYv729LXrGnG2Dh1j/FNwSjGtvBWvBwZfaCeoCfC"
            + "hDBLpEFmpMGiwe74dh5+OjbBbGz9ge3ZeUyVSaZDOIVBBUDYI9Ut0592YmWgxnwB"
            + "RE2Il5PezV1Y8jldoA1kmVEp0FF8teddY9iOqwpq1C9lGLqn5Kf1Gc8371R9wuKk"
            + "WP3eWQ34lgtfouBgA5ej13vqyCr98eREtnAkTccWo8ZqaTWGJEY+BLl2wM+iHpML"
            + "QtSII6prTJkBsQeqFlCzmD46lIzG757Ui2jo8gJ9A9I9yrG5ZGTY0c7bVlRcmYYf"
            + "8fX2gqv/qagbMwAfLlpuJHChXZDOCOxA4Bf1sFOt5axEf+CU7nXvghtjPetvW/v0"
            + "TEazPV5p33Lj+kDYYirfRyOMSPB7vRK8RfD9reh1zh1ResxHbUER+RjAZnShzusJ"
            + "CtjTHNuXQWUaBQsrzba0+dpXAcQnZSeVWr+aDjXO2Z2nMvqWXsadhvav4Y7UHc3L"
            + "aiz3pxaa9Ku5IizhiWQjKavjgiWwxRY42rWT0i/JHcIBFZZHobxpeD21aVm/1zct"
            + "W3q/IOD5X4XJ+6gOVNOYMUs6dZ6R6SkXNefru0asucZoPr4Oe0xCLCZsZdBoZ785"
            + "6Q/Q0FpG6OtOa58Utw4MXMoUPNkc55WtQ96AraRxev6J2THLvAqu1Dacilbm7km4"
            + "LmGUhF1QqMUpjiNG8dmQyFA27Ka0sXKg10l+So9jUcUsdNn/K/sBlzGtTl7VBWLi"
            + "nTIDkCwoBT2qdDxeKlvBqQKrc8/5dZ8HDN2ih9XjlfornNH6sdylQ+rfoK5eZot5"
            + "9Q5IzcGFIzW/sbOVZG5iGp4+//72wr9+OFndcmZUmHbXh2wFybCTrBiylI91vM0T"
            + "lGXYamQSvMIu7r7FJx6uPUZbySygCEVWB7U+wr+JtS5mTx6tCGmbxnPW1KKPaWwX"
            + "R2PRuHmPk2s7uTW2r3ZLpjo+vEFAfH4LdDdGkk8H8528hZXgYrG0ehY5SR8ghZJ7"
            + "fjKk/y4kU+he9/lucGlRIFWjOQfbqOoKggmUTXuEl5oqwGH2tGLcGUDB2mc+pY8U"
            + "75+mO+3l3HwcKKyz4vsWV5rnwthgaE8AAAEEBgABCYUJAAcLAQACISEBBQQDAwQB"
            + "AQAMwGBAwGBAAAgKAbOL/BAAAAUBGQ8AAAAAAAAAAAAAAAAAAAARJwBrAG8AZABl"
            + "AC0AaQBhADYANAAtAHQAZQBwAGkALgBiAGkAbgAAABkEAAAAABQKAQBZ0jBe4I7d"
            + "ARUGAQAggLCBAAA=";
    // Fixture 7z BZip2 blok acak lama: kecil-asli.bin 6467 byte CRC 105CF48E.
    private static final String FIXTURE_7Z_BZIP2_ACAK =
            "N3q8ryccAAQjJRsbqAEAAAAAAABCAAAAAAAAAO9I1E9CWmgxMUFZJlNZzWbLGIAD"
            + "t1+AgBJiB3/gMARAAD///oAAAKABgABQmmTQZAyNAAMRoUJpk0GQMjQADEaGCAIV"
            + "iCEAAiCAAA26BCEIQAeAAABCFwAAAB4ghCEDQBAAPoAACQQQhAFAAAAEHYAAAEBs"
            + "XBAAATCAEISAAAAQOAAAAgzCAAbBACFQAACBYABCIQQguAAAQXgAAIGAAAOAghCI"
            + "AABBiAAAgyAAAQZgAAIEhhgMGQAAAEAmBREAIcxBAAAAhjAAAAgUAIABjAAAAgaA"
            + "IABcAAAAUIIQhBuAAABA4IAgA4QAgCDwAAAAEEAAAAIGgAAAQFAAAABBwAAABByA"
            + "AABB4AAABAkAAAAEHwgBAAIghCEIAbdAAAAQCCEIQArCAAAtQAAABA8AAACAgAgA"
            + "F4AAAEBghCAAICAABwhCEAFgAAAAg+CAAAGEAIQhDFQEAAACADQAAAIHgCAAcgAA"
            + "AIIACAASPAAAAgEAAAACAoAAAEAgAAAIBAAAAQCAAAAhDUUAAACAYAAAEAwhCEAD"
            + "gCAAWAAAAQJAAAAgP+LuSKcKEhms2WMAAQQGAAEJgagABwsBAAEDBAICDJlDCgGO"
            + "9FwQAAAFAREfAGsAZQBjAGkAbAAtAGEAcwBsAGkALgBiAGkAbgAAAAAA";
}
