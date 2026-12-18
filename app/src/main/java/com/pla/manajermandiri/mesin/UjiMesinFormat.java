package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Uji cakupan format video/gambar/dokumen: daftar kategori persis
 * lama, kemampuan melebihi lama, dekode gambar/dokumen, demuxer
 * wadah video. Fixture dibuat di kode (berkas format sungguhan
 * skala kecil), tanpa berkas luar. */
final class UjiMesinFormat extends UjiMesin {
    private UjiMesinFormat() {}

    static void jalankan() throws Exception {
        Path tmp = Files.createTempDirectory("uji-format");

        // --- Kategori persis lama ---
        cek(MesinFormat.KATEGORI_GAMBAR.size() == 6
                && MesinFormat.KATEGORI_VIDEO.size() == 8
                && MesinFormat.DOKUMEN_HALAMAN.size() == 12
                && MesinFormat.DOKUMEN_HITUNG.size() == 14
                && MesinFormat.TEKS_LAMA.size() == 22
                && MesinFormat.KODE_LAMA.size() == 18,
                "daftar kategori/teks/kode persis lama");
        cek(!MesinFormat.DOKUMEN_HALAMAN.contains("xml")
                && MesinFormat.teksBisaEdit("catatan.xml")
                && MesinFormat.teksBisaEdit("skrip.sh")
                && MesinFormat.teksBisaEdit("README")
                && MesinFormat.TEKS_BISA_EDIT.size() > 100,
                "xml/kode bisa diedit teks, bukan kategori Dokumen");
        cek(MesinFormat.GAMBAR_BISA_EDIT.containsAll(Arrays.asList(
                        "gif", "heic", "avif", "tiff", "tga", "pcx", "dds"))
                && MesinFormat.VIDEO_BISA_EDIT.containsAll(Arrays.asList(
                        "3gp", "flv", "ts", "mpg", "wmv", "m2ts"))
                && MesinFormat.DOKUMEN_BISA_BACA.containsAll(Arrays.asList(
                        "docx", "xlsx", "pptx", "odt", "ods", "odp",
                        "epub", "rtf", "doc", "mobi")),
                "kemampuan format melebihi lama");
        cek("application/vnd.openxmlformats-officedocument"
                        .concat(".wordprocessingml.document")
                        .equals(MesinFormat.mimeDariEkstensi("docx"))
                && "video/x-matroska".equals(
                        MesinFormat.mimeDariEkstensi("mkv")),
                "MIME docx/mkv benar");

        // --- Teks: BOM, deklarasi XML, Windows-1252, simpan balik ---
        MesinTeksDokumen.HasilTeks h16 = MesinTeksDokumen.dekodeTeks(
                "Halo Bos é\n".getBytes(StandardCharsets.UTF_16));
        cek(h16.teks.contains("Halo Bos") && h16.bom
                && h16.charset.startsWith("UTF-16"),
                "txt UTF-16 BOM terbaca " + h16.charset);
        byte[] xml = ("<?xml version=\"1.0\" encoding=\"ISO-8859-1\"?>"
                + "<a>café</a>").getBytes("ISO-8859-1");
        MesinTeksDokumen.HasilTeks hx = MesinTeksDokumen.dekodeTeks(xml);
        cek(hx.teks.contains("café") && hx.charset.equals("ISO-8859-1")
                && Arrays.equals(MesinTeksDokumen.enkodeTeks(
                        hx.teks, hx.charset, hx.bom), xml),
                "xml deklarasi encoding + simpan balik sama");
        MesinTeksDokumen.HasilTeks h1252 = MesinTeksDokumen.dekodeTeks(
                "“kutip” é".getBytes("windows-1252"));
        cek(h1252.teks.contains("kutip")
                && h1252.charset.equals("windows-1252"),
                "txt Windows-1252 terbaca");

        // --- Dokumen paket ZIP+XML ---
        byte[] docx = zipDari(new String[][]{
                {"word/document.xml", "<w:document xmlns:w=\"urn:x\">"
                        + "<w:body><w:p><w:r><w:t>Halo docx Bos</w:t>"
                        + "</w:r></w:p></w:body></w:document>"}});
        cek(MesinTeksDokumen.ekstrakTeksDokumen(docx, "docx")
                .contains("Halo docx Bos"), "docx terbaca");
        byte[] xlsx = zipDari(new String[][]{
                {"xl/sharedStrings.xml", "<sst><si><t>tempe</t></si></sst>"},
                {"xl/worksheets/sheet1.xml", "<worksheet><sheetData>"
                        + "<row><c t=\"s\"><v>0</v></c><c><v>5000</v></c>"
                        + "</row></sheetData></worksheet>"}});
        cek(MesinTeksDokumen.ekstrakTeksDokumen(xlsx, "xlsx")
                .contains("tempe\t5000"), "xlsx terbaca");
        byte[] pptx = zipDari(new String[][]{
                {"ppt/slides/slide1.xml", "<p:sld><a:p><a:r>"
                        + "<a:t>Slide Bos</a:t></a:r></a:p></p:sld>"}});
        cek(MesinTeksDokumen.ekstrakTeksDokumen(pptx, "pptx")
                .contains("Slide Bos"), "pptx terbaca");
        byte[] odt = zipDari(new String[][]{
                {"content.xml", "<office><text:p>Halo odt</text:p>"
                        + "</office>"}});
        cek(MesinTeksDokumen.ekstrakTeksDokumen(odt, "odt")
                .contains("Halo odt"), "odt terbaca");
        byte[] epub = zipDari(new String[][]{
                {"META-INF/container.xml", "<container><rootfiles>"
                        + "<rootfile full-path=\"c.opf\"/></rootfiles>"
                        + "</container>"},
                {"c.opf", "<package><manifest>"
                        + "<item id=\"b1\" href=\"b1.xhtml\"/></manifest>"
                        + "<spine><itemref idref=\"b1\"/></spine></package>"},
                {"b1.xhtml", "<html><body><h1>Bab</h1><p>Isi epub</p>"
                        + "</body></html>"}});
        String teksEpub = MesinTeksDokumen.ekstrakTeksDokumen(epub, "epub");
        cek(teksEpub.contains("Bab") && teksEpub.contains("Isi epub"),
                "epub terbaca");
        cek(MesinTeksDokumen.ekstrakTeksDokumen(
                "{\\rtf1\\ansi Halo RTF.\\par Kedua caf\\'e9.}"
                        .getBytes(StandardCharsets.US_ASCII), "rtf")
                .contains("café"), "rtf terbaca");
        cek(MesinTeksDokumen.ekstrakTeksDokumen(
                "<FictionBook><body><section><p>Halo fb2</p></section>"
                        .concat("</body></FictionBook>")
                        .getBytes(StandardCharsets.UTF_8), "fb2")
                .contains("Halo fb2"), "fb2 terbaca");

        // --- Gambar: enkode sendiri -> dekode balik + format lain ---
        int[] px = new int[16 * 12];
        for (int i = 0; i < px.length; i++)
            px[i] = 0xFF000000 | (((i * 37) % 256) << 16)
                    | (((i * 91) % 256) << 8) | ((i * 53) % 256);
        cekGambar(MesinGambarFormat.enkodeBmp(px, 16, 12), "bmp");
        cekGambar(MesinGambarFormat.enkodePpm(px, 16, 12), "ppm");
        cekGambar(MesinGambarFormat.enkodeTiff(px, 16, 12), "tiff");
        cekGambar(MesinGambarFormat.enkodeGif(px, 16, 12), "gif");
        cekGambar(MesinGambarFormat.enkodeTga(px, 16, 12), "tga");
        MesinGambarFormat.Gambar bmp = MesinGambarFormat.dekode(
                MesinGambarFormat.enkodeBmp(px, 16, 12));
        cek(bmp != null && bmp.argb[5] == px[5], "bmp piksel persis");
        cekGambar(("#define x_width 8\n#define x_height 2\n"
                + "static unsigned char x_bits[] = { 0x81, 0x42 };")
                .getBytes(StandardCharsets.US_ASCII), "xbm");
        cekGambar(("/* XPM */ static char *x[] = {\"2 2 2 1\","
                + "\". c #FF0000\",\"X c #00FF00\",\".X\",\"X.\"};")
                .getBytes(StandardCharsets.US_ASCII), "xpm");
        cekGambar(buatPcx(), "pcx");
        cekGambar(buatDdsBc1(), "dds");
        cek(MesinFormat.kenaliDariKepala(new byte[]{
                        (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0})
                        .equals("jpg")
                && MesinFormat.kenaliDariKepala(
                        "RIFFxxxxAVI ".getBytes(StandardCharsets.US_ASCII))
                        .equals("avi"),
                "kenali format dari isi");

        // --- Video: demuxer wadah ---
        cekVideo(tmp, "uji.flv", buatFlv(), "flv", "video/avc");
        cekVideo(tmp, "uji.avi", buatAvi(), "avi", "video/avc");
        cekVideo(tmp, "uji.ts", buatTs(), "ts", "video/avc");
        cekVideo(tmp, "uji.mkv", buatMkv(), "mkv", "video/avc");
        cekVideo(tmp, "uji.mp4", buatMp4(), "mp4", "video/avc");
        cekVideo(tmp, "uji.mpg", buatMpg(), "mpg", "video/mpeg2");
        cekVideo(tmp, "uji.wmv", buatAsf(), "asf", "video/x-ms-wvc1");
    }

    private static void cekGambar(byte[] data, String nama) {
        MesinGambarFormat.Gambar g = MesinGambarFormat.dekode(data);
        cek(g != null && g.lebar > 0 && g.tinggi > 0,
                "gambar " + nama + " terdekode "
                        + (g == null ? "NULL" : g.lebar + "x" + g.tinggi));
    }

    private static void cekVideo(Path tmp, String nama, byte[] data,
                                 String wadah, String mime) throws Exception {
        Path berkas = tmp.resolve(nama);
        Files.write(berkas, data);
        MesinVideoWadah.Info info = MesinVideoWadah.baca(berkas.toFile());
        cek(info != null && info.wadah.equals(wadah)
                && mime.equals(info.mimeVideo) && !info.video.isEmpty(),
                "video " + nama + " terdemux "
                        + (info == null ? "NULL" : info.wadah + "/"
                                + info.mimeVideo + " sampel="
                                + info.video.size()));
        if (info != null && !info.video.isEmpty()) {
            byte[] sampel = MesinVideoWadah.bacaSampel(berkas.toFile(),
                    info.video.get(0));
            cek(sampel.length == info.video.get(0).ukuran
                    && sampel.length > 0,
                    "sampel " + nama + " terbaca " + sampel.length + "B");
        }
    }

    private static byte[] zipDari(String[][] isi) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(o)) {
            for (String[] pasangan : isi) {
                z.putNextEntry(new ZipEntry(pasangan[0]));
                z.write(pasangan[1].getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
        return o.toByteArray();
    }

    // PCX 2x2, 1 bidang 8 bit, palet ekor.
    private static byte[] buatPcx() {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] kepala = new byte[128];
        kepala[0] = 0x0A; kepala[1] = 5; kepala[2] = 1; kepala[3] = 8;
        kepala[8] = 1; kepala[10] = 1; // xMaks=1, yMaks=1
        kepala[65] = 1; kepala[66] = 2; // bidang, bytePerBaris
        o.write(kepala, 0, kepala.length);
        o.write(new byte[]{0, 1, 1, 0}, 0, 4);
        o.write(0x0C);
        for (int i = 0; i < 256; i++) {
            o.write(i); o.write(0); o.write(255 - i);
        }
        return o.toByteArray();
    }

    // DDS BC1 4x4 satu blok.
    private static byte[] buatDdsBc1() {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] kepala = new byte[128];
        System.arraycopy("DDS ".getBytes(StandardCharsets.US_ASCII), 0,
                kepala, 0, 4);
        tulis32leKe(kepala, 4, 124);
        tulis32leKe(kepala, 12, 4); // tinggi
        tulis32leKe(kepala, 16, 4); // lebar
        tulis32leKe(kepala, 76, 32);
        tulis32leKe(kepala, 80, 0x4); // DDPF_FOURCC
        System.arraycopy("DXT1".getBytes(StandardCharsets.US_ASCII), 0,
                kepala, 84, 4);
        o.write(kepala, 0, kepala.length);
        o.write(new byte[]{0x00, (byte) 0xF8, (byte) 0xE0, 0x07,
                0, 0x55, (byte) 0xAA, (byte) 0xFF}, 0, 8);
        return o.toByteArray();
    }

    // FLV: metadata + AVC config + 1 sampel + AAC config/sampel.
    private static byte[] buatFlv() throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write("FLV".getBytes(StandardCharsets.US_ASCII));
        o.write(1); o.write(5);
        tulis32be(o, 9);
        tulis32be(o, 0);
        byte[] avcC = {(byte) 0x17, 0, 0, 0, 0,
                1, 100, 0, 31, (byte) 0xFF, (byte) 0xE1, 0, 4,
                0x67, 100, 0, 31, 1, 0, 2, 0x68, (byte) 0xEE};
        tulisTagFlv(o, 9, 0, avcC);
        byte[] sampel = {0x17, 1, 0, 0, 0, 0, 0, 0, 2, 0x65, (byte) 0x88};
        tulisTagFlv(o, 9, 40, sampel);
        tulisTagFlv(o, 8, 0, new byte[]{(byte) 0xAF, 0, 0x12, 0x10});
        tulisTagFlv(o, 8, 23, new byte[]{(byte) 0xAF, 1, 1, 2, 3});
        return o.toByteArray();
    }

    private static void tulisTagFlv(ByteArrayOutputStream o, int jenis,
                                    int capWaktu, byte[] data)
            throws Exception {
        o.write(jenis);
        o.write((data.length >> 16) & 0xFF);
        o.write((data.length >> 8) & 0xFF);
        o.write(data.length & 0xFF);
        o.write((capWaktu >> 16) & 0xFF);
        o.write((capWaktu >> 8) & 0xFF);
        o.write(capWaktu & 0xFF);
        o.write((capWaktu >> 24) & 0xFF);
        o.write(new byte[3]);
        o.write(data);
        tulis32be(o, 11 + data.length);
    }

    // AVI: hdrl/strl vids H264 + movi 00dc.
    private static byte[] buatAvi() throws Exception {
        ByteArrayOutputStream strl = new ByteArrayOutputStream();
        ByteArrayOutputStream strh = new ByteArrayOutputStream();
        strh.write("vidsH264".getBytes(StandardCharsets.US_ASCII));
        strh.write(new byte[12]);
        tulis32le(strh, 1); // scale
        tulis32le(strh, 10); // rate
        strh.write(new byte[24]);
        tulisChunkRiff(strl, "strh", strh.toByteArray());
        ByteArrayOutputStream strf = new ByteArrayOutputStream();
        tulis32le(strf, 40); tulis32le(strf, 64); tulis32le(strf, 48);
        tulis16le(strf, 1); tulis16le(strf, 24);
        strf.write("H264".getBytes(StandardCharsets.US_ASCII));
        strf.write(new byte[20]);
        tulisChunkRiff(strl, "strf", strf.toByteArray());

        ByteArrayOutputStream hdrl = new ByteArrayOutputStream();
        hdrl.write(new byte[56]); // avih diabaikan parser
        tulisListRiff(hdrl, "strl", strl.toByteArray());

        ByteArrayOutputStream movi = new ByteArrayOutputStream();
        tulisChunkRiff(movi, "00dc",
                new byte[]{0, 0, 0, 1, 0x67, 100, 0, 31});

        ByteArrayOutputStream isi = new ByteArrayOutputStream();
        isi.write("AVI ".getBytes(StandardCharsets.US_ASCII));
        tulisListRiff(isi, "hdrl", hdrl.toByteArray());
        tulisListRiff(isi, "movi", movi.toByteArray());

        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write("RIFF".getBytes(StandardCharsets.US_ASCII));
        tulis32le(o, isi.size());
        o.write(isi.toByteArray());
        return o.toByteArray();
    }

    private static void tulisChunkRiff(ByteArrayOutputStream o, String id,
                                       byte[] data) throws Exception {
        o.write(id.getBytes(StandardCharsets.US_ASCII));
        tulis32le(o, data.length);
        o.write(data);
        if (data.length % 2 != 0) o.write(0);
    }

    private static void tulisListRiff(ByteArrayOutputStream o, String jenis,
                                      byte[] isi) throws Exception {
        o.write("LIST".getBytes(StandardCharsets.US_ASCII));
        tulis32le(o, isi.length + 4);
        o.write(jenis.getBytes(StandardCharsets.US_ASCII));
        o.write(isi);
        if ((isi.length + 4) % 2 != 0) o.write(0);
    }

    // TS: PAT + PMT (H264 pid 0x101, AAC pid 0x102) + PES.
    private static byte[] buatTs() {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        // PAT: program 1 -> PMT pid 0x100
        byte[] pat = new byte[188];
        pat[0] = 0x47; pat[1] = 0x40; pat[2] = 0; pat[3] = 0x10;
        byte[] patIsi = {0, 0, (byte) 0xB0, 13, 0, 1, (byte) 0xC1, 0, 0,
                0, 1, (byte) 0xE1, 0};
        System.arraycopy(patIsi, 0, pat, 4, patIsi.length);
        Arrays.fill(pat, 4 + patIsi.length, 188, (byte) 0xFF);
        o.write(pat, 0, 188);
        // PMT pid 0x100
        byte[] pmt = new byte[188];
        pmt[0] = 0x47; pmt[1] = 0x41; pmt[2] = 0; pmt[3] = 0x10;
        byte[] pmtIsi = {0, 2, (byte) 0xB0, 23, 0, 1, (byte) 0xC1, 0, 0,
                (byte) 0xE1, 0x01, (byte) 0xF0, 0,
                0x1B, (byte) 0xE1, 0x01, (byte) 0xF0, 0,
                0x0F, (byte) 0xE1, 0x02, (byte) 0xF0, 0};
        System.arraycopy(pmtIsi, 0, pmt, 4, pmtIsi.length);
        Arrays.fill(pmt, 4 + pmtIsi.length, 188, (byte) 0xFF);
        o.write(pmt, 0, 188);
        // PES video pid 0x101: kepala PES + annex-B SPS/IDR
        byte[] pes = new byte[188];
        Arrays.fill(pes, (byte) 0xFF);
        pes[0] = 0x47; pes[1] = 0x41; pes[2] = 0x01; pes[3] = 0x10;
        byte[] pesIsi = {0, 0, 1, (byte) 0xE0, 0, 0, (byte) 0x80,
                (byte) 0x80, 5, 0x21, 0, 1, 0, 1,
                0, 0, 0, 1, 0x67, 100, 0, 31, 0, 0, 0, 1, 0x65, (byte) 0x88};
        System.arraycopy(pesIsi, 0, pes, 4, pesIsi.length);
        o.write(pes, 0, 188);
        return o.toByteArray();
    }

    // MKV: EBML + Segment(Info, Tracks AVC, Cluster SimpleBlock).
    private static byte[] buatMkv() throws Exception {
        ByteArrayOutputStream trek = new ByteArrayOutputStream();
        tulisEbmlUint(trek, 0xD7, 1);
        tulisEbmlUint(trek, 0x83, 1);
        tulisEbml(trek, 0x86, "V_MPEG4/ISO/AVC"
                .getBytes(StandardCharsets.US_ASCII));
        ByteArrayOutputStream video = new ByteArrayOutputStream();
        tulisEbmlUint(video, 0xB0, 64);
        tulisEbmlUint(video, 0xBA, 48);
        tulisEbml(trek, 0xE0, video.toByteArray());
        ByteArrayOutputStream tracks = new ByteArrayOutputStream();
        tulisEbml(tracks, 0xAE, trek.toByteArray());

        ByteArrayOutputStream cluster = new ByteArrayOutputStream();
        tulisEbmlUint(cluster, 0xE7, 0);
        ByteArrayOutputStream blok = new ByteArrayOutputStream();
        blok.write(0x81); blok.write(0); blok.write(0); blok.write(0x80);
        blok.write(new byte[]{0, 0, 0, 2, 0x65, (byte) 0x88});
        tulisEbml(cluster, 0xA3, blok.toByteArray());

        ByteArrayOutputStream segment = new ByteArrayOutputStream();
        tulisEbml(segment, 0x1654AE6B, tracks.toByteArray());
        tulisEbml(segment, 0x1F43B675, cluster.toByteArray());

        ByteArrayOutputStream o = new ByteArrayOutputStream();
        tulisEbml(o, 0x1A45DFA3, new byte[]{0x42, (byte) 0x86, (byte) 0x81, 1});
        tulisEbml(o, 0x18538067, segment.toByteArray());
        return o.toByteArray();
    }

    private static void tulisEbml(ByteArrayOutputStream o, long id,
                                  byte[] data) throws Exception {
        // ID EBML ditulis apa adanya (bit penanda sudah termasuk).
        int panjangId = id > 0xFFFFFF ? 4 : id > 0xFFFF ? 3
                : id > 0xFF ? 2 : 1;
        for (int i = panjangId - 1; i >= 0; i--)
            o.write((int) (id >> (i * 8)) & 0xFF);
        int panjang = data.length;
        if (panjang < 127) {
            o.write(0x80 | panjang);
        } else {
            o.write(0x40 | (panjang >> 8));
            o.write(panjang & 0xFF);
        }
        o.write(data);
    }

    private static void tulisEbmlUint(ByteArrayOutputStream o, long id,
                                      long nilai) throws Exception {
        int n = nilai > 0xFFFFFF ? 4 : nilai > 0xFFFF ? 3
                : nilai > 0xFF ? 2 : 1;
        byte[] data = new byte[n];
        for (int i = n - 1; i >= 0; i--) {
            data[i] = (byte) nilai;
            nilai >>= 8;
        }
        tulisEbml(o, id, data);
    }

    // MP4: ftyp + mdat + moov(mvhd, trak vide avc1).
    private static byte[] buatMp4() throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        tulisKotak(o, "ftyp", "isom0000isom".getBytes(
                StandardCharsets.US_ASCII));
        int offsetMdat = o.size() + 8;
        tulisKotak(o, "mdat", new byte[]{0, 0, 0, 2, 0x65, (byte) 0x88});

        ByteArrayOutputStream stbl = new ByteArrayOutputStream();
        // stsd: versi/jumlah + entri avc1 78 byte + avcC
        ByteArrayOutputStream stsd = new ByteArrayOutputStream();
        tulis32be(stsd, 0); tulis32be(stsd, 1);
        ByteArrayOutputStream entri = new ByteArrayOutputStream();
        entri.write(new byte[24]);
        tulis16be(entri, 64); tulis16be(entri, 48);
        entri.write(new byte[50]);
        ByteArrayOutputStream avcC = new ByteArrayOutputStream();
        avcC.write(new byte[]{1, 100, 0, 31, (byte) 0xFF, (byte) 0xE1,
                0, 4, 0x67, 100, 0, 31, 1, 0, 2, 0x68, (byte) 0xEE});
        tulisKotak(entri, "avcC", avcC.toByteArray());
        tulisKotak(stsd, "avc1", entri.toByteArray());
        tulisKotak(stbl, "stsd", stsd.toByteArray());
        ByteArrayOutputStream stts = new ByteArrayOutputStream();
        tulis32be(stts, 0); tulis32be(stts, 1);
        tulis32be(stts, 1); tulis32be(stts, 100);
        tulisKotak(stbl, "stts", stts.toByteArray());
        ByteArrayOutputStream stsc = new ByteArrayOutputStream();
        tulis32be(stsc, 0); tulis32be(stsc, 1);
        tulis32be(stsc, 1); tulis32be(stsc, 1); tulis32be(stsc, 1);
        tulisKotak(stbl, "stsc", stsc.toByteArray());
        ByteArrayOutputStream stsz = new ByteArrayOutputStream();
        tulis32be(stsz, 0); tulis32be(stsz, 0); tulis32be(stsz, 1);
        tulis32be(stsz, 6);
        tulisKotak(stbl, "stsz", stsz.toByteArray());
        ByteArrayOutputStream stco = new ByteArrayOutputStream();
        tulis32be(stco, 0); tulis32be(stco, 1); tulis32be(stco, offsetMdat);
        tulisKotak(stbl, "stco", stco.toByteArray());

        ByteArrayOutputStream minf = new ByteArrayOutputStream();
        tulisKotak(minf, "stbl", stbl.toByteArray());
        ByteArrayOutputStream mdia = new ByteArrayOutputStream();
        ByteArrayOutputStream mdhd = new ByteArrayOutputStream();
        mdhd.write(new byte[12]);
        tulis32be(mdhd, 1000); tulis32be(mdhd, 100);
        mdhd.write(new byte[4]);
        tulisKotak(mdia, "mdhd", mdhd.toByteArray());
        ByteArrayOutputStream hdlr = new ByteArrayOutputStream();
        hdlr.write(new byte[8]);
        hdlr.write("vide".getBytes(StandardCharsets.US_ASCII));
        hdlr.write(new byte[12]);
        tulisKotak(mdia, "hdlr", hdlr.toByteArray());
        tulisKotak(mdia, "minf", minf.toByteArray());
        ByteArrayOutputStream trak = new ByteArrayOutputStream();
        tulisKotak(trak, "mdia", mdia.toByteArray());
        ByteArrayOutputStream moov = new ByteArrayOutputStream();
        ByteArrayOutputStream mvhd = new ByteArrayOutputStream();
        mvhd.write(new byte[12]);
        tulis32be(mvhd, 1000); tulis32be(mvhd, 100);
        mvhd.write(new byte[80]);
        tulisKotak(moov, "mvhd", mvhd.toByteArray());
        tulisKotak(moov, "trak", trak.toByteArray());
        tulisKotak(o, "moov", moov.toByteArray());
        return o.toByteArray();
    }

    private static void tulisKotak(ByteArrayOutputStream o, String jenis,
                                   byte[] data) throws Exception {
        tulis32be(o, data.length + 8);
        o.write(jenis.getBytes(StandardCharsets.US_ASCII));
        o.write(data);
    }

    // MPG MPEG-1 PS: pack + PES video gambar MPEG.
    private static byte[] buatMpg() throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(new byte[]{0, 0, 1, (byte) 0xBA, 0x21, 0, 1, 0, 1,
                (byte) 0xA1, (byte) 0xA1, (byte) 0xAD});
        ByteArrayOutputStream pes = new ByteArrayOutputStream();
        pes.write(new byte[]{0x21, 0, 1, 0, 1}); // PTS saja
        pes.write(new byte[]{0, 0, 1, (byte) 0xB3, 0x04, 0x00, 0x30,
                0x23}); // sequence header 64x48
        pes.write(new byte[]{0, 0, 1, 0, 0, 0x08, 0, 0, 0, 1, 1});
        byte[] isiPes = pes.toByteArray();
        o.write(new byte[]{0, 0, 1, (byte) 0xE0});
        tulis16be(o, isiPes.length);
        o.write(isiPes);
        o.write(new byte[]{0, 0, 1, (byte) 0xB9});
        return o.toByteArray();
    }

    // ASF: kepala (properti berkas + aliran video WVC1) + data 1 paket.
    private static byte[] buatAsf() throws Exception {
        ByteArrayOutputStream kepalaIsi = new ByteArrayOutputStream();
        // File Properties (80 byte isi)
        ByteArrayOutputStream properti = new ByteArrayOutputStream();
        properti.write(new byte[16]);
        tulis64le(properti, 0); tulis64le(properti, 0);
        tulis64le(properti, 1); // paket data
        tulis64le(properti, 10000000); // durasi 1 detik (100ns)
        tulis64le(properti, 10000000);
        tulis64le(properti, 0); // preroll
        tulis32le(properti, 2); // bendera broadcast? bit1 = seekable
        tulis32le(properti, 64); // ukuran paket min
        tulis32le(properti, 64); // maks
        tulis32le(properti, 0);
        tulisObjekAsf(kepalaIsi,
                "a1dcab8c47a9cf118ee400c00c205365", properti.toByteArray());
        // Stream Properties video
        ByteArrayOutputStream aliran = new ByteArrayOutputStream();
        aliran.write(hex("c0ef19bc4d5bcf11a8fd00805f5c442b"));
        aliran.write(new byte[16]);
        tulis64le(aliran, 0);
        ByteArrayOutputStream tipeVideo = new ByteArrayOutputStream();
        tulis32le(tipeVideo, 64); tulis32le(tipeVideo, 48);
        tipeVideo.write(2); tulis16le(tipeVideo, 44);
        ByteArrayOutputStream bih = new ByteArrayOutputStream();
        tulis32le(bih, 40); tulis32le(bih, 64); tulis32le(bih, 48);
        tulis16le(bih, 1); tulis16le(bih, 24);
        bih.write("WVC1".getBytes(StandardCharsets.US_ASCII));
        bih.write(new byte[20]);
        tipeVideo.write(bih.toByteArray());
        tulis32le(aliran, tipeVideo.size());
        tulis32le(aliran, 0);
        tulis16le(aliran, 1); // nomor aliran 1
        tulis32le(aliran, 0);
        aliran.write(tipeVideo.toByteArray());
        tulisObjekAsf(kepalaIsi,
                "9107dcb7b7a9cf118ee600c00c205365", aliran.toByteArray());

        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(hex("3026b2758e66cf11a6d900aa0062ce6c"));
        tulis64le(o, 30 + kepalaIsi.size());
        tulis32le(o, 2);
        o.write(1); o.write(2);
        o.write(kepalaIsi.toByteArray());
        // Data object: 1 paket 64 byte, 1 muatan aliran 1.
        ByteArrayOutputStream paket = new ByteArrayOutputStream();
        paket.write(0x20); // bendera: panjang paket 1 byte, satu muatan
        paket.write(0x5D); // sifat: replikasi 1 byte? susun di bawah
        // Sifat muatan: panjang replikasi jenis 3 (4 byte) tidak;
        // pakai: nomor media 1B, offset 1B, replikasi 1B -> 0x15?
        // Parser membaca: jenisPanjangMuatan=(sifat>>6), nomorMedia
        // (>>4)&3, offset (>>2)&3, replikasi &3. 0x15 = 00 01 01 01.
        byte[] paketBaku = paket.toByteArray();
        paketBaku[1] = 0x15;
        paket.reset();
        paket.write(paketBaku);
        paket.write(64); // panjang paket
        paket.write(0); // padding (jenis padding dari bendera 0x01:
        // (0x01>>3)&3=0 -> tidak ada; byte ini waktu kirim)
        paket.write(new byte[3]); // sisa waktu kirim
        tulis16le(paket, 100); // durasi
        paket.write(0x81); // aliran 1 + kunci
        paket.write(0); // nomor media
        paket.write(0); // offset
        paket.write(8); // panjang replikasi
        tulis32le(paket, 8); // ukuran media
        tulis32le(paket, 0); // waktu presentasi
        paket.write(new byte[]{1, 2, 3, 4, 5, 6, 7, 8});
        while (paket.size() < 64) paket.write(0);
        ByteArrayOutputStream dataIsi = new ByteArrayOutputStream();
        dataIsi.write(new byte[16]);
        tulis64le(dataIsi, 1);
        dataIsi.write(new byte[2]);
        dataIsi.write(paket.toByteArray());
        tulisObjekAsf(o, "3626b2758e66cf11a6d900aa0062ce6c",
                dataIsi.toByteArray());
        return o.toByteArray();
    }

    private static void tulisObjekAsf(ByteArrayOutputStream o, String guid,
                                      byte[] isi) throws Exception {
        o.write(hex(guid));
        tulis64le(o, isi.length + 24);
        o.write(isi);
    }

    private static byte[] hex(String s) {
        byte[] hasil = new byte[s.length() / 2];
        for (int i = 0; i < hasil.length; i++)
            hasil[i] = (byte) Integer.parseInt(
                    s.substring(i * 2, i * 2 + 2), 16);
        return hasil;
    }

    // Pembantu biner kecil.
    private static void tulis16le(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF); o.write((v >> 8) & 0xFF);
    }

    private static void tulis16be(ByteArrayOutputStream o, int v) {
        o.write((v >> 8) & 0xFF); o.write(v & 0xFF);
    }

    private static void tulis32le(ByteArrayOutputStream o, long v) {
        o.write((int) (v & 0xFF)); o.write((int) ((v >> 8) & 0xFF));
        o.write((int) ((v >> 16) & 0xFF)); o.write((int) ((v >> 24) & 0xFF));
    }

    private static void tulis32be(ByteArrayOutputStream o, long v) {
        o.write((int) ((v >> 24) & 0xFF)); o.write((int) ((v >> 16) & 0xFF));
        o.write((int) ((v >> 8) & 0xFF)); o.write((int) (v & 0xFF));
    }

    private static void tulis64le(ByteArrayOutputStream o, long v) {
        for (int i = 0; i < 8; i++) o.write((int) ((v >> (i * 8)) & 0xFF));
    }

    private static void tulis32leKe(byte[] d, int o, long v) {
        d[o] = (byte) v; d[o + 1] = (byte) (v >> 8);
        d[o + 2] = (byte) (v >> 16); d[o + 3] = (byte) (v >> 24);
    }
}
