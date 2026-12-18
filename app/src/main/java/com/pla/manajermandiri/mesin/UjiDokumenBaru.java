package com.pla.manajermandiri.mesin;

/**
 * Uji dokumen baru: kantor dengan tata letak/gambar/formula, CHM,
 * DjVu, Pages, XLSB, dan MOBI HUFF/CDIC. Fixture CHM/DjVu asli
 * dibuat alat VM; fixture lain dibangun UjiDokumenFixture(2).
 */
final class UjiDokumenBaru {
    private UjiDokumenBaru() {}

    private static String baca(byte[] data, String ext) throws Exception {
        return MesinTeksDokumen.ekstrakTeksDokumen(data, ext);
    }

    private static void berisi(String hasil, String potongan, String nama) {
        UjiMesin.cek(hasil.contains(potongan),
                nama + " berisi '" + potongan + "'");
    }

    private static void galatBerisi(byte[] data, String ext,
                                    String potongan, String nama) {
        try {
            baca(data, ext);
            UjiMesin.cek(false, nama + " harus gagal");
        } catch (Exception e) {
            UjiMesin.cek(e.getMessage() != null
                    && e.getMessage().contains(potongan),
                    nama + " menyebut '" + potongan + "'");
        }
    }

    static void jalankan() throws Exception {
        // Ekstensi baru terdaftar di kedua daftar.
        for (String ext : new String[]{"chm", "djvu", "djv", "pages",
                "xlsb"}) {
            UjiMesin.cek(MesinTeksDokumen.dokumenBisaBaca(ext),
                    "dokumenBisaBaca " + ext);
            UjiMesin.cek(MesinFormat.DOKUMEN_BISA_BACA.contains(ext),
                    "DOKUMEN_BISA_BACA " + ext);
            UjiMesin.cek(MesinFormat.mimeDariEkstensi(ext) != null,
                    "MIME " + ext);
        }
        UjiMesin.cek("chm".equals(MesinFormat.kenaliDariKepala(
                UjiDokumenFixture.chmAsli())), "magic CHM ITSF");
        UjiMesin.cek("djvu".equals(MesinFormat.kenaliDariKepala(
                UjiDokumenFixture.djvuAsli())), "magic DjVu AT&T FORM");

        // DOCX: judul, paragraf, daftar, tabel, tautan, gambar, kaki.
        String docx = baca(UjiDokumenFixture.docx(), "docx");
        berisi(docx, "Judul 1: Judul Laporan Bos", "docx judul");
        berisi(docx, "Paragraf pertama sambel tempe.", "docx paragraf");
        berisi(docx, "- Butir satu", "docx daftar");
        berisi(docx, "Nama\tHarga", "docx tabel kepala");
        berisi(docx, "Tempe\t5000", "docx tabel isi");
        berisi(docx, "[tautan: https://contoh.id/bos]", "docx tautan");
        berisi(docx, "[Gambar: word/media/image1.png, PNG, 40×25 piksel",
                "docx gambar");
        berisi(docx, "teks alternatif: gambar merah", "docx alt gambar");
        berisi(docx, "Catatan kaki:", "docx label catatan kaki");
        berisi(docx, "Catatan kaki tempe", "docx isi catatan kaki");

        // XLSX: lembar, tabel, formula+hasil, gabungan, komentar, gambar.
        String xlsx = baca(UjiDokumenFixture.xlsx(), "xlsx");
        berisi(xlsx, "Lembar: Harga", "xlsx nama lembar");
        berisi(xlsx, "Tempe\t5000", "xlsx tabel");
        berisi(xlsx, "=SUM(B2:B3) (hasil: 8000)", "xlsx formula SUM");
        berisi(xlsx, "=B2*2+100 (hasil: 10100)", "xlsx formula aritmetika");
        berisi(xlsx, "Sel gabungan: A6:B6", "xlsx sel gabungan");
        berisi(xlsx, "Lembar: Kedua", "xlsx lembar kedua");
        berisi(xlsx, "Lembar kedua isi", "xlsx isi lembar kedua");
        berisi(xlsx, "Komentar harga naik", "xlsx komentar");
        berisi(xlsx, "[Gambar: xl/media/image1.png, PNG, 40×25 piksel",
                "xlsx gambar");

        // PPTX: slide, tabel, gambar, catatan pembicara.
        String pptx = baca(UjiDokumenFixture.pptx(), "pptx");
        berisi(pptx, "Slide 1:", "pptx slide 1");
        berisi(pptx, "Judul Slide Bos", "pptx judul");
        berisi(pptx, "Kolom A\tKolom B", "pptx tabel");
        berisi(pptx, "[Gambar: ppt/media/image1.png, PNG, 40×25 piksel",
                "pptx gambar");
        berisi(pptx, "Catatan pembicara slide 1:", "pptx label catatan");
        berisi(pptx, "Catatan pembicara rahasia", "pptx isi catatan");
        berisi(pptx, "Slide 2:", "pptx slide 2");
        berisi(pptx, "Slide Kedua", "pptx judul slide 2");

        // ODT/ODS.
        String odt = baca(UjiDokumenFixture.odt(), "odt");
        berisi(odt, "Judul 1: Judul ODT Bos", "odt judul");
        berisi(odt, "Tempe\t5000", "odt tabel");
        berisi(odt, "[Gambar: Pictures/gambar.png, PNG, 40×25 piksel",
                "odt gambar");
        String ods = baca(UjiDokumenFixture.ods(), "ods");
        berisi(ods, "Lembar: Harga", "ods nama lembar");
        berisi(ods, "Tempe\t5000", "ods tabel");
        berisi(ods, "(hasil: 8000)", "ods formula hasil");

        String odp = baca(UjiDokumenFixture.odp(), "odp");
        berisi(odp, "Slide: Pembuka", "odp nama slide");
        berisi(odp, "Judul ODP Bos", "odp judul");
        berisi(odp, "Isi slide kedua", "odp slide kedua");
        berisi(odp, "[Gambar: Pictures/gambar.png, PNG, 40\u00d725 piksel",
                "odp gambar");

        // EPUB biasa dan ber-DRM disebut apa adanya.
        String epub = baca(UjiDokumenFixture.epub(false), "epub");
        berisi(epub, "Bab Satu Bos", "epub judul bab");
        berisi(epub, "Isi epub sambel tempe.", "epub isi");
        berisi(epub, "gambar merah", "epub gambar alt");
        String epubDrm = baca(UjiDokumenFixture.epub(true), "epub");
        berisi(epubDrm.toLowerCase(java.util.Locale.US), "drm",
                "epub DRM disebut");

        // XLSB biner: lembar, string bersama, angka, formula, gambar.
        String xlsb = baca(UjiDokumenFixture2.xlsb(), "xlsb");
        berisi(xlsb, "Lembar: Harga", "xlsb nama lembar");
        berisi(xlsb, "Barang\tHarga", "xlsb kepala tabel");
        berisi(xlsb, "Tempe\t5000", "xlsb angka RK");
        berisi(xlsb, "=SUM(B2:B3) (hasil: 8000)", "xlsb formula SUM");
        berisi(xlsb, "=B2*2+100 (hasil: 10100)", "xlsb formula aritmetika");
        berisi(xlsb, "Sel gabungan: A6:B6", "xlsb sel gabungan");
        berisi(xlsb, "Lembar: Kedua", "xlsb lembar kedua");
        berisi(xlsb, "Lembar kedua isi", "xlsb isi lembar kedua");
        berisi(xlsb, "[Gambar: xl/media/image1.png, PNG, 40×25 piksel",
                "xlsb gambar");
        // XLSB terenkripsi (paket OLE) disebut terkunci.
        byte[] ole = new byte[]{(byte) 0xD0, (byte) 0xCF, 0x11,
                (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1,
                0, 0, 0, 0};
        galatBerisi(ole, "xlsb", "terkunci", "xlsb OLE terkunci");
        galatBerisi(ole, "docx", "terkunci", "docx OLE terkunci");

        // CHM asli (chmcmd): judul, urutan halaman, tabel.
        String chm = baca(UjiDokumenFixture.chmAsli(), "chm");
        berisi(chm, "Judul: Bantuan Bos", "chm judul");
        berisi(chm, "Judul 1: Judul CHM Bos", "chm judul halaman");
        berisi(chm, "Isi halaman pertama sambel tempe.", "chm isi satu");
        berisi(chm, "Sel A\tSel B", "chm tabel");
        berisi(chm, "Isi halaman kedua CHM.", "chm isi dua");
        UjiMesin.cek(chm.indexOf("halaman pertama")
                        < chm.indexOf("halaman kedua"),
                "chm halaman awal lebih dulu");

        // DjVu asli multi-halaman (cjb2/djvused/djvm): teks TXTz.
        String djvu = baca(UjiDokumenFixture.djvuAsli(), "djvu");
        berisi(djvu, "Halaman 1 (hal1.djvu) (850×1100 piksel, 100 dpi):",
                "djvu kepala halaman 1");
        berisi(djvu, "Halo DjVu Bos", "djvu teks baris 1");
        berisi(djvu, "Baris kedua tempe", "djvu teks baris 2");
        berisi(djvu, "Halaman 2", "djvu halaman 2");
        berisi(djvu, "HalamanKedua", "djvu teks halaman 2");

        // Pages IWA dan Pages lama index.xml.gz.
        String pages = baca(UjiDokumenFixture2.pagesIwa(), "pages");
        berisi(pages, "Judul Pages Bos", "pages IWA judul");
        berisi(pages, "Paragraf isi Pages sambel tempe.", "pages IWA isi");
        berisi(pages, "Baris kedua Pages.", "pages IWA baris kedua");
        berisi(pages, "[Gambar: Data/gambar.png, PNG, 40×25 piksel",
                "pages gambar");
        UjiMesin.cek(!pages.contains("com.apple"),
                "pages identifier tersaring");
        String pagesPratinjau = baca(UjiDokumenFixture.zip(
                "QuickLook/Preview.pdf", UjiDokumenFixture.pdfPratinjau(),
                "Data/gambar.png", UjiDokumenFixture.pngMerah()), "pages");
        berisi(pagesPratinjau, "Judul Pratinjau Bos",
                "pages pratinjau PDF");
        String pagesLama = baca(UjiDokumenFixture2.pagesLama(), "pages");
        berisi(pagesLama, "Judul Lama Bos", "pages lama judul");
        berisi(pagesLama, "Isi lama tempe.", "pages lama isi");

        // MOBI HUFF/CDIC: frasa rekursif, kode 9 bit, gambar.
        String mobi = baca(UjiDokumenFixture2.mobiHuff(0), "mobi");
        berisi(mobi, "Judul 1: Judul MOBI Bos", "mobi judul");
        berisi(mobi, "Paragraf sambel tempe.", "mobi frasa rekursif");
        berisi(mobi, "Baris kedua MOBI.", "mobi kode 9 bit");
        berisi(mobi, "[Gambar: rekaman gambar 1, PNG, 40×25 piksel",
                "mobi gambar");
        galatBerisi(UjiDokumenFixture2.mobiHuff(2), "mobi", "ber-DRM",
                "mobi terenkripsi disebut DRM");
        UjiDokumenLanjut.jalankan();
        UjiDokumenSisa27.jalankan();
    }
}
