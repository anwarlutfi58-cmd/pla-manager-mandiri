package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/** Uji 7z Copy buatan sendiri, fixture LZMA/LZMA2 dan
 *  BCJ+LZMA2 nyata, dan saringan BCJ aliran; dijalankan
 *  UjiSisaArsip.main. Fixture LZMA ada di berkas ini,
 *  fixture BCJ besar di FixtureArsip7zBcj. */
final class UjiArsip7z extends UjiSisaArsip {
    private UjiArsip7z() {}

    // ---------- 7z Copy buatan sendiri ----------

    static void uji7zSalin(File kerja) throws IOException {
        List<String[]> daftar = new ArrayList<>();
        daftar.add(new String[]{"catatan", null}); // folder
        daftar.add(new String[]{"catatan/isi.txt", "isi"});
        daftar.add(new String[]{"kosong.txt", ""}); // kosong tanpa aliran
        daftar.add(new String[]{"data.bin", "data"});
        File berkas = tulis(kerja, "uji-salin.7z",
                bangun7zSederhana(new byte[]{0x00}, null, daftar));
        File tujuan = new File(kerja, "keluar-7z-salin");
        int n = MesinArsipRar7z.ekstrak(berkas, tujuan);
        periksa(n == 3, "7z Copy jumlah berkas 3 (dapat " + n + ")");
        periksaIsi(tujuan, "catatan/isi.txt", isiTxt(), "7z Copy");
        periksaIsi(tujuan, "kosong.txt", new byte[0], "7z Copy");
        periksaIsi(tujuan, "data.bin", dataBin(), "7z Copy");
    }

    /**
     * Bangun 7z satu folder satu penyandi, kepala polos. Entri
     * daftar: {nama, kunciIsi}; kunciIsi null = folder, "" = berkas
     * kosong tanpa aliran, "isi"/"data"/"lain" = isi berpola.
     * Data paket adalah gabungan isi beraliran (benar untuk Copy;
     * untuk penyandi lain hanya umpan penolakan).
     */
    static byte[] bangun7zSederhana(byte[] idPenyandi, byte[] sifat,
            List<String[]> daftar) throws IOException {
        ByteArrayOutputStream paket = new ByteArrayOutputStream();
        List<byte[]> isiBeraliran = new ArrayList<>();
        for (String[] entri : daftar) {
            if (entri[1] != null && !entri[1].isEmpty()) {
                byte[] isi = entri[1].equals("isi") ? isiTxt()
                        : entri[1].equals("data") ? dataBin() : lainTxt();
                isiBeraliran.add(isi);
                paket.write(isi);
            }
        }
        byte[] paketByte = paket.toByteArray();
        ByteArrayOutputStream kepala = new ByteArrayOutputStream();
        kepala.write(0x01); // kHeader
        kepala.write(0x04); // kMainStreamsInfo
        kepala.write(0x06); // kPackInfo
        kepala.write(uint64(0)); // PackPos
        kepala.write(uint64(1)); // NumPackStreams
        kepala.write(0x09); // kSize
        kepala.write(uint64(paketByte.length));
        kepala.write(0x00);
        kepala.write(0x07); // kUnpackInfo
        kepala.write(0x0B); // kFolder
        kepala.write(uint64(1)); // NumFolders
        kepala.write(0); // External
        kepala.write(uint64(1)); // NumCoders
        kepala.write(idPenyandi.length | (sifat != null ? 0x20 : 0));
        kepala.write(idPenyandi);
        if (sifat != null) {
            kepala.write(uint64(sifat.length));
            kepala.write(sifat);
        }
        kepala.write(0x0C); // kCodersUnpackSize
        kepala.write(uint64(paketByte.length));
        kepala.write(0x0A); // kCRC folder
        kepala.write(1); // AllAreDefined
        tulisU32le(kepala, crc32(paketByte));
        kepala.write(0x00);
        if (isiBeraliran.size() > 1) {
            kepala.write(0x08); // kSubStreamsInfo
            kepala.write(0x0D); // kNumUnpackStream
            kepala.write(uint64(isiBeraliran.size()));
            kepala.write(0x09); // kSize kecuali terakhir
            for (int i = 0; i < isiBeraliran.size() - 1; i++)
                kepala.write(uint64(isiBeraliran.get(i).length));
            kepala.write(0x0A); // kCRC
            kepala.write(1);
            for (byte[] isi : isiBeraliran) tulisU32le(kepala, crc32(isi));
            kepala.write(0x00);
        }
        kepala.write(0x00); // akhir StreamsInfo
        kepala.write(0x05); // kFilesInfo
        kepala.write(uint64(daftar.size()));
        // kEmptyStream + kEmptyFile bila ada entri tanpa aliran.
        boolean adaTanpaAliran = false;
        for (String[] e : daftar) if (e[1] == null || e[1].isEmpty())
            adaTanpaAliran = true;
        if (adaTanpaAliran) {
            byte[] bitAliran = bitset(daftar.size(), i ->
                    daftar.get(i)[1] == null || daftar.get(i)[1].isEmpty());
            kepala.write(0x0E);
            kepala.write(uint64(bitAliran.length));
            kepala.write(bitAliran);
            List<Integer> tanpa = new ArrayList<>();
            for (int i = 0; i < daftar.size(); i++)
                if (daftar.get(i)[1] == null || daftar.get(i)[1].isEmpty())
                    tanpa.add(i);
            byte[] bitBerkas = bitset(tanpa.size(), i ->
                    daftar.get(tanpa.get(i))[1] != null);
            kepala.write(0x0F);
            kepala.write(uint64(bitBerkas.length));
            kepala.write(bitBerkas);
        }
        ByteArrayOutputStream nama = new ByteArrayOutputStream();
        nama.write(0); // External
        for (String[] e : daftar) {
            for (char c : e[0].toCharArray()) {
                nama.write(c & 0xFF);
                nama.write((c >> 8) & 0xFF);
            }
            nama.write(0);
            nama.write(0);
        }
        kepala.write(0x11); // kName
        kepala.write(uint64(nama.size()));
        kepala.write(nama.toByteArray());
        kepala.write(0x00); // akhir FilesInfo
        kepala.write(0x00); // akhir Header
        byte[] kepalaByte = kepala.toByteArray();
        ByteArrayOutputStream arsip = new ByteArrayOutputStream();
        arsip.write(new byte[]{0x37, 0x7A, (byte) 0xBC, (byte) 0xAF,
                0x27, 0x1C, 0, 4});
        ByteArrayOutputStream kepalaAwal = new ByteArrayOutputStream();
        tulisU64le(kepalaAwal, paketByte.length); // NextHeaderOffset
        tulisU64le(kepalaAwal, kepalaByte.length); // NextHeaderSize
        tulisU32le(kepalaAwal, crc32(kepalaByte)); // NextHeaderCRC
        tulisU32le(arsip, crc32(kepalaAwal.toByteArray()));
        arsip.write(kepalaAwal.toByteArray());
        arsip.write(paketByte);
        arsip.write(kepalaByte);
        return arsip.toByteArray();
    }

    interface SyaratBit { boolean uji(int i); }

    static byte[] bitset(int n, SyaratBit syarat) {
        byte[] hasil = new byte[(n + 7) / 8];
        for (int i = 0; i < n; i++)
            if (syarat.uji(i)) hasil[i / 8] |= (byte) (0x80 >> (i % 8));
        return hasil;
    }

    static byte[] uint64(long nilai) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (nilai < 0x80) {
            out.write((int) nilai);
            return out.toByteArray();
        }
        int byteTambahan = 1;
        while (nilai >= (1L << (7 * byteTambahan + (7 - byteTambahan))))
            byteTambahan++;
        int pertama = 0;
        for (int i = 0; i < byteTambahan; i++) pertama |= 0x80 >> i;
        int bitPertama = 7 - byteTambahan;
        pertama |= (int) (nilai >> (8 * byteTambahan)) & ((1 << bitPertama) - 1);
        out.write(pertama);
        for (int i = 0; i < byteTambahan; i++)
            out.write((int) (nilai >> (8 * i)) & 0xFF);
        return out.toByteArray();
    }

    // ---------- fixture 7z nyata (py7zr/liblzma) ----------

    static void uji7zFixture(File kerja, String label, String base64)
            throws IOException {
        byte[] arsip = Base64.getDecoder().decode(
                base64.replaceAll("\\s", ""));
        File berkas = tulis(kerja, label.replaceAll("[^A-Za-z0-9]+", "-")
                + ".7z", arsip);
        File tujuan = new File(kerja, "keluar-" + berkas.getName());
        int n = MesinArsipRar7z.ekstrak(berkas, tujuan);
        periksa(n == 4, label + " jumlah berkas 4 (dapat " + n + ")");
        periksaIsi(tujuan, "catatan/isi.txt", isiTxt(), label);
        periksaIsi(tujuan, "catatan/lain.txt", lainTxt(), label);
        periksaIsi(tujuan, "data.bin", dataBin(), label);
        periksaIsi(tujuan, "kosong.txt", new byte[0], label);
    }

    static void uji7zBcjFixture(File kerja) throws IOException {
        byte[] arsip = Base64.getDecoder().decode(
                FixtureArsip7zBcj.FIXTURE_BCJ_LZMA2.replaceAll("\\s", ""));
        File berkas = tulis(kerja, "bcj-lzma2-fixture.7z", arsip);
        File tujuan = new File(kerja, "keluar-bcj-lzma2-fixture");
        int n = MesinArsipRar7z.ekstrak(berkas, tujuan);
        periksa(n == 3, "7z BCJ+LZMA2 (fixture py7zr) jumlah berkas 3"
                + " (dapat " + n + ")");
        periksaIsi(tujuan, "kode.bin", isiKodeBcj(),
                "7z BCJ+LZMA2 (fixture py7zr)");
        periksaIsi(tujuan, "acak.bin", isiAcakBcj(),
                "7z BCJ+LZMA2 (fixture py7zr)");
        periksaIsi(tujuan, "kecil.bin", isiKecilBcj(),
                "7z BCJ+LZMA2 (fixture py7zr)");
        periksa(crc32(isiKodeBcj()) == FixtureArsip7zBcj.CRC_KODE_BCJ
                        && crc32(isiAcakBcj()) == FixtureArsip7zBcj.CRC_ACAK_BCJ,
                "7z BCJ+LZMA2 CRC isi uji kode/acak sesuai fixture");
    }

    /**
     * Saringan BCJ harus memberi hasil sama berapa pun potongan
     * tulisnya (keadaan prevMask/prevPos dan ekor tertahan lintas
     * batas potongan), termasuk dengan offset awal bukan nol.
     */
    static void ujiBcjAliran() throws IOException {
        byte[] data = gabung(isiKodeBcj(), isiAcakBcj());
        byte[][] sifatDaftar = {null,
                new byte[]{0x00, 0x50, 0x34, 0x12}};
        for (byte[] sifat : sifatDaftar) {
            byte[] sekali = saringBcj(data, sifat, data.length);
            byte[] perByte = saringBcj(data, sifat, 1);
            byte[] perTujuh = saringBcj(data, sifat, 7);
            String label = sifat == null ? "offset 0" : "offset awal";
            periksa(java.util.Arrays.equals(sekali, perByte)
                            && java.util.Arrays.equals(sekali, perTujuh),
                    "BCJ aliran " + label
                            + " sama untuk potongan 1/7/sekali jalan ("
                            + data.length + " byte)");
        }
    }

    static byte[] saringBcj(byte[] data, byte[] sifat, int potong)
            throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        SaringanBcjX86 s =
                new SaringanBcjX86(out, sifat);
        for (int i = 0; i < data.length; i += potong)
            s.write(data, i, Math.min(potong, data.length - i));
        s.selesai();
        return out.toByteArray();
    }

    // Fixture ditulis py7zr 1.1.4 (encoder liblzma), isi berpola sama
    // dengan isiTxt()/lainTxt()/dataBin()/kosong.txt di atas, struktur
    // catatan/isi.txt, catatan/lain.txt, data.bin, kosong.txt.
    static final String FIXTURE_LZMA2 =
            "N3q8ryccAATR/EpPTQkAAAAAAAAXAAAAAAAAAIpGSbnh5QsIoF0AIRhKRquZPkE2"
            + "JVUj8bxMlSTNMcSAowBUDbZ+aN2d23cLhxo7gQ9dk2WKI6IUkRSRYycap1ZalUbI"
            + "yCXTf7BXfMK4M8b1ZoPiVeFajELSgBDPu/FoxHbKaSJmNyenpdTvDxdykeU7ldIV"
            + "5cuvhygI/W+qt1QJh8i06iK9NBXl+cfmivja37FWU+DIB+Wgv054DPpb0XCV2Va+"
            + "l5ZJ/9EPFb2VS6kDDGQh+6QOQo37OLyRCwnfGB90Fv1IdmdmziV6d9axewMPTKe4"
            + "Na4bqvL053B38PSkGuulpGZhuylFhkJ7nmWIAwJ9OXNBh6mK9eC/VqXQFXu8dSNx"
            + "OfrCS1HwhwPWePo06jTwN/7rezprSrKmEyJvqiiWxgrleEzbKyahyH26opM1yCRY"
            + "JRRAin8zy2Kxc8pq1xmBzUHchOd84HqNNGYk30KHpYJeH6v9Gmd5v2KL3MXgIquh"
            + "Lp7hJJbKOvQley047tkJdrqTpsssKnYNgpCh+h3DIApXq/PaJKTVR/GpvyLPOegV"
            + "qS8QWqAA8WMBny8H0KJH+EiHHS5jeyvzopHdvID9qNwVBexzg8cRw/o5K+O6/9/G"
            + "uOJQLMD5IML4QHBMGmwaKigiNmAmPQC1r721IrItfdxTLxJg60FcLz/W+nXv2QUS"
            + "ZmTCHozRnzHD3mz19QDsyhoG5DEdv+bZJbm4rlB7ohMnio7ra+PrVJeTzwzRNXLt"
            + "GRVudfL0+GQ7OgQknm4abQW3Su1yoU3THIQ2hYlwkFEBdK9NlITXzxIUIqtA0eRu"
            + "UQXLYMu6K5WmH74sUs2c2t2ckFbIoPkeA9CjEXvdXy5QIUWwKz8cm/Sa5n9A09mO"
            + "w/N/oSydxsfbEwIfqSQ+t217rfUjnLw2nYbmSed4FExFqxb520uxt29ASsjNwoNy"
            + "Q50H8RB/zGsUoBYnN97Wo+n8PB2B59MPakkT+sJ1UyB/cLHzmM2vGToIwi8FmjYP"
            + "ClEwccZNKk7oQBqqQz7l7YZOnC56m6X/1EY+IIYxnOLqS825zLYEQUVgNd3h2+Rh"
            + "3jWyOeGnxK2PFxlfGZHU0xYjRFM4BX3Vsp/uuOjVenFpqOQKmsvrh3+6P/1uF8K2"
            + "iJozOpjjH41fUwA9ppSWTFIUyXWzDKmqmLvgSaPLRl27r7ZoVr0aX7j6UM4aKIBL"
            + "YZzC/P1itwocOyctTcR17TIhuuI2n/8xSZDF49Ep5F1b/7z1oMsRm+dy8KRveDNG"
            + "Y+JO8NseJ05FnjETwl4Mz4FMq/5v9COfrOZxjIzou6mTHKbzyLEh9tbkQ7g/XY+m"
            + "HH1PIJHDdZM07/WT5ba3F1wDQJL6zxas4iCpF8flUHVKsu5id1aYDLHIcKFR67ND"
            + "UZIF7NMgz8yJWGr0j7byj9+y/8+jpFWaW17gCQ7Q3A9FSjrVNF7/lYBQmTKqRk0L"
            + "hyOLehacB5yv8Ny5FQ40V3uVzLJ5GKrf6XmzKgVhruPrPaJUl6WXfVHRSPXt0D2s"
            + "5j1AOVFVbt0SBwlNNNXSkZeQhK5u9jZh6xaOiXJSUEtJVvbHIenI+AGNCCTvzLMS"
            + "WeatowTLZul085Sy3dO7TpX7H+tKZgnOfGEdgQlvbJey6BgeEW2TBaS4ZqDfP1Hg"
            + "4Crs1CQpiUjZi6jYcXM1U70F9YW2kZ+ALnJ+AvgXbTPwIBTWATGPAWVbfrafOWZR"
            + "LccupL+Z3J0snNwPWOc+UNQF/Mi0zrRJnuAxz2cPGq7R6hsGeitCLSRzd8NYQ0tV"
            + "KVRMxIjEpV/oKQVKlpD3k5glUnmnB0aat5mKdq3tlx/TVpMtBM12lOOiRpO0SseF"
            + "xGqZ/pODfrYFYWXbIdQ8QaBH9Gwmh6SGz8lF5lXgPJNPYoxgGwpKPBHh/3OHJdEn"
            + "wRbAGnYFJEj3U56Apbz1NrtspDYNZaxGQMTirY+rLc2q//UdL4JT6l5Rphxzy+n/"
            + "q+6jYsGYz9RnpUpiDXz3lYyY8lL9LWUzTfIluE37G1kP3Wz4+50WS99mktNzxxq3"
            + "jMIXxxZWSfrelEWvwv86QFN7lid1yDbwaXKOsuz8lwCq+oE3Co3nL8xltYgVjzN9"
            + "XCyzSBgGhdob75YEAQE33IS2NYSKrc/7mPSnBL5YqT/OYjF6fbA6/OVuUiH5jB2D"
            + "rFzvMOjzfTOvbkcrRZFXt1O4hfPky8UWATJFOQK/15GImWqYTjyI7gYqxf1yGU1D"
            + "xvjjcrfXup9XJFz49+/nP8SByMQNYGlpCXALA7Ps8uQU9wxll61W8r8w82bG5Cgx"
            + "Q3FBbvRF3kB240c7ug2FJXUZ+au94w7Wc5GcoS3kfpE6AtpFCUoX02tPp0kEysNe"
            + "wLoXzYGr/yR80bh+iJDuILgBfR8kuJx5qHlTCbNcCjMyIX+DsMqx2xs23D+PTdi/"
            + "F+kfj/0U9M/d0y3lbIfrtencD6OpilXLAXgmkXEQc4oWUHhSEM7QBfk7IoPOrXXv"
            + "zyAt+3KhfnCAgZa+TzPnDIO+AmDaIR5b1n177BqRy8z29C5O/++0w5LFA6f6Akd0"
            + "ZOvyeMlAzouJMdUKGmw6oECc6Gze4mu+U050GYrYdPqbTkZmbt/KJwtuYFx5i4QD"
            + "wn2nWkvTU7Fl4qi7lsPTMewOBoWI5Vv15zT1HrqDQLs0HZvqsiaBmqtS6nu/4pkh"
            + "Z45sFivXNNLBP58b8Ydfz9o2A4kxShUOjiOgiE/7WsnRkKJ/3sscnBQUNpRl6FBI"
            + "MG1E9fpjuMlnTrUcZi8Q13mHvxCVScFDtIXphMgB2XX0/hDb/bn6+FTrrnKbYgbS"
            + "RQoG6u2JWdH0CYHpceAtSSre/w5bsBJlwa5tgEZgyoVZALbaOka5U6Ek9X0kbMm8"
            + "W6o2a8GHNl6e0YrcBjpwmv1Fbw27X1zGj3xC1wKXhD61gZxFL+MZq5G9jfXsM4GG"
            + "v2wJyM8O0odvdD1yzhwMwAwVvgrn6XciM5OLPuPWnaL0lb9bkiQAAOABEgCdXQAA"
            + "gTMHrg/ViI5bFyTT/rNwFrF92OENjY6qXVSOB3JHDcxu8r8rR9vbrR9RJt6sOv5G"
            + "Tf8LQ3Pkn/xggdR0vdOVaUqAjpwPaCIEadDaYQHScqa5a4NHWmvWRBWlm3lxOX39"
            + "/XzlFN65Dt4Tc2z8wcgANDgQnlxwiL2oeVoo6gXXMwgxNIvEDWINEtRnAz+MRSEI"
            + "iajFN+oRgCSQAAAAABcGiKgBCYClAAcLAQABISEBGAyBEwAA";
    static final String FIXTURE_LZMA1 =
            "N3q8ryccAARoQ7HdUAkAAAAAAAAXAAAAAAAAAL9N/WUAIRhKRquZPkE2JVUj8bxM"
            + "lSTNMcSAowBUDbZ+aN2d23cLhxo7gQ9dk2WKI6IUkRSRYycap1ZalUbIyCXTf7BX"
            + "fMK4M8b1ZoPiVeFajELSgBDPu/FoxHbKaSJmNyenpdTvDxdykeU7ldIV5cuvhygI"
            + "/W+qt1QJh8i06iK9NBXl+cfmivja37FWU+DIB+Wgv054DPpb0XCV2Va+l5ZJ/9EP"
            + "Fb2VS6kDDGQh+6QOQo37OLyRCwnfGB90Fv1IdmdmziV6d9axewMPTKe4Na4bqvL0"
            + "53B38PSkGuulpGZhuylFhkJ7nmWIAwJ9OXNBh6mK9eC/VqXQFXu8dSNxOfrCS1Hw"
            + "hwPWePo06jTwN/7rezprSrKmEyJvqiiWxgrleEzbKyahyH26opM1yCRYJRRAin8z"
            + "y2Kxc8pq1xmBzUHchOd84HqNNGYk30KHpYJeH6v9Gmd5v2KL3MXgIquhLp7hJJbK"
            + "OvQley047tkJdrqTpsssKnYNgpCh+h3DIApXq/PaJKTVR/GpvyLPOegVqS8QWqAA"
            + "8WMBny8H0KJH+EiHHS5jeyvzopHdvID9qNwVBexzg8cRw/o5K+O6/9/GuOJQLMD5"
            + "IML4QHBMGmwaKigiNmAmPQC1r721IrItfdxTLxJg60FcLz/W+nXv2QUSZmTCHozR"
            + "nzHD3mz19QDsyhoG5DEdv+bZJbm4rlB7ohMnio7ra+PrVJeTzwzRNXLtGRVudfL0"
            + "+GQ7OgQknm4abQW3Su1yoU3THIQ2hYlwkFEBdK9NlITXzxIUIqtA0eRuUQXLYMu6"
            + "K5WmH74sUs2c2t2ckFbIoPkeA9CjEXvdXy5QIUWwKz8cm/Sa5n9A09mOw/N/oSyd"
            + "xsfbEwIfqSQ+t217rfUjnLw2nYbmSed4FExFqxb520uxt29ASsjNwoNyQ50H8RB/"
            + "zGsUoBYnN97Wo+n8PB2B59MPakkT+sJ1UyB/cLHzmM2vGToIwi8FmjYPClEwccZN"
            + "Kk7oQBqqQz7l7YZOnC56m6X/1EY+IIYxnOLqS825zLYEQUVgNd3h2+Rh3jWyOeGn"
            + "xK2PFxlfGZHU0xYjRFM4BX3Vsp/uuOjVenFpqOQKmsvrh3+6P/1uF8K2iJozOpjj"
            + "H41fUwA9ppSWTFIUyXWzDKmqmLvgSaPLRl27r7ZoVr0aX7j6UM4aKIBLYZzC/P1i"
            + "twocOyctTcR17TIhuuI2n/8xSZDF49Ep5F1b/7z1oMsRm+dy8KRveDNGY+JO8Nse"
            + "J05FnjETwl4Mz4FMq/5v9COfrOZxjIzou6mTHKbzyLEh9tbkQ7g/XY+mHH1PIJHD"
            + "dZM07/WT5ba3F1wDQJL6zxas4iCpF8flUHVKsu5id1aYDLHIcKFR67NDUZIF7NMg"
            + "z8yJWGr0j7byj9+y/8+jpFWaW17gCQ7Q3A9FSjrVNF7/lYBQmTKqRk0LhyOLehac"
            + "B5yv8Ny5FQ40V3uVzLJ5GKrf6XmzKgVhruPrPaJUl6WXfVHRSPXt0D2s5j1AOVFV"
            + "bt0SBwlNNNXSkZeQhK5u9jZh6xaOiXJSUEtJVvbHIenI+AGNCCTvzLMSWeatowTL"
            + "Zul085Sy3dO7TpX7H+tKZgnOfGEdgQlvbJey6BgeEW2TBaS4ZqDfP1Hg4Crs1CQp"
            + "iUjZi6jYcXM1U70F9YW2kZ+ALnJ+AvgXbTPwIBTWATGPAWVbfrafOWZRLccupL+Z"
            + "3J0snNwPWOc+UNQF/Mi0zrRJnuAxz2cPGq7R6hsGeitCLSRzd8NYQ0tVKVRMxIjE"
            + "pV/oKQVKlpD3k5glUnmnB0aat5mKdq3tlx/TVpMtBM12lOOiRpO0SseFxGqZ/pOD"
            + "frYFYWXbIdQ8QaBH9Gwmh6SGz8lF5lXgPJNPYoxgGwpKPBHh/3OHJdEnwRbAGnYF"
            + "JEj3U56Apbz1NrtspDYNZaxGQMTirY+rLc2q//UdL4JT6l5Rphxzy+n/q+6jYsGY"
            + "z9RnpUpiDXz3lYyY8lL9LWUzTfIluE37G1kP3Wz4+50WS99mktNzxxq3jMIXxxZW"
            + "SfrelEWvwv86QFN7lid1yDbwaXKOsuz8lwCq+oE3Co3nL8xltYgVjzN9XCyzSBgG"
            + "hdob75YEAQE33IS2NYSKrc/7mPSnBL5YqT/OYjF6fbA6/OVuUiH5jB2DrFzvMOjz"
            + "fTOvbkcrRZFXt1O4hfPky8UWATJFOQK/15GImWqYTjyI7gYqxf1yGU1DxvjjcrfX"
            + "up9XJFz49+/nP8SByMQNYGlpCXALA7Ps8uQU9wxll61W8r8w82bG5CgxQ3FBbvRF"
            + "3kB240c7ug2FJXUZ+au94w7Wc5GcoS3kfpE6AtpFCUoX02tPp0kEysNewLoXzYGr"
            + "/yR80bh+iJDuILgBfR8kuJx5qHlTCbNcCjMyIX+DsMqx2xs23D+PTdi/F+kfj/0U"
            + "9M/d0y3lbIfrtencD6OpilXLAXgmkXEQc4oWUHhSEM7QBfk7IoPOrXXvzyAt+3Kh"
            + "fnCAgZa+TzPnDIO+AmDaIR5b1n177BqRy8z29C5O/++0w5LFA6f6Akd0ZOvyeMlA"
            + "zouJMdUKGmw6oECc6Gze4mu+U050GYrYdPqbTkZmbt/KJwtuYFx5i4QDwn2nWkvT"
            + "U7Fl4qi7lsPTMewOBoWI5Vv15zT1HrqDQLs0HZvqsiaBmqtS6nu/4pkhZ45sFivX"
            + "NNLBP58b8Ydfz9o2A4kxShUOjiOgiE/7WsnRkKJ/3sscnBQUNpRl6FBIMG1E9fpj"
            + "uMlnTrUcZi8Q13mHvxCVScFDtIXphMgB2XX0/hDb/bn6+FTrrnKbYgbSRQoG6u2J"
            + "WdH0CYHpceAtSSre/w5bsBJlwa5tgEZgyoVZALbaOka5U6Ek9X0kbMm8W6o2a8GH"
            + "Nl6e0YrcBjpwmv1Fbw27X1zGj3xC1wKXhD61gZxFL+MZq5G9jfXsM4GGv2wJyM8O"
            + "0odvdD1yzhwMwAwVvgrn6XciM5OLPuPWnaL0lb9e30aBH//KBb5g4AEWAKFdAACB"
            + "MweuD9WIiK7XJNP+s34viZK+vjzamGU1MPoyh1ubdD7u5jmOaEpxEfnTre+P5sxK"
            + "/5OTIMZwdSUSCyFcvts/+Rq4YEK3ThXutINW1y7MP7tUF0jFRsHM5WUboI2heRV/"
            + "z4Q0W4mgRF+GcXYu/B0EXVRDJMCe8NBl/JW85pnFPoL0ZnjkxloYPfTwzS62Lxsk"
            + "l3BIqlckNc2+niHwAAAAABcGiKcBCYCpAAcLAQABISEBGAyBFwAA";
}
