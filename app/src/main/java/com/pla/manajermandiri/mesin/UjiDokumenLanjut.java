package com.pla.manajermandiri.mesin;

/**
 * Uji lanjutan dokumen: urutan daftar isi CHM dan interval reset
 * LZX, zona/indirect/INCL DjVu, gambar/label ODS asli, nama
 * terdefinisi XLSB, tabel Pages IWA, KF8/AZW3, dan E8 LZX.
 * Fixture asli alat VM ada di UjiDokumenFixture3, fixture
 * spesifikasi di UjiDokumenFixture4.
 */
final class UjiDokumenLanjut {
    private UjiDokumenLanjut() {}

    private static String baca(byte[] data, String ext) throws Exception {
        return MesinTeksDokumen.ekstrakTeksDokumen(data, ext);
    }

    private static void berisi(String hasil, String potongan, String nama) {
        UjiMesin.cek(hasil.contains(potongan),
                nama + " berisi '" + potongan + "'");
    }

    private static void urut(String hasil, String a, String b, String nama) {
        UjiMesin.cek(hasil.indexOf(a) >= 0
                        && hasil.indexOf(a) < hasil.indexOf(b),
                nama + ": '" + a + "' sebelum '" + b + "'");
    }

    static void jalankan() throws Exception {
        // CHM besar chmcmd: .hhc menentukan urutan, bukan abjad
        // dan bukan halaman awal (alpha); 4 chunk direktori dan
        // isi melewati banyak interval reset LZX sampai halaman
        // isian terakhir.
        String chm = baca(UjiDokumenFixture3.chmBesar(), "chm");
        berisi(chm, "Judul: Bantuan Urutan Bos", "chm besar judul");
        berisi(chm, "Daftar isi:", "chm daftar isi label");
        berisi(chm, "- Zeta Awal (/zeta.htm)", "chm daftar isi zeta");
        berisi(chm, "> - Tengah Anak (/tengah.htm)",
                "chm daftar isi tingkat anak");
        urut(chm, "Isi zeta pertama", "Isi alpha kedua",
                "chm urutan daftar isi zeta-alpha");
        urut(chm, "Isi alpha kedua", "Isi tengah anak",
                "chm urutan daftar isi alpha-tengah");
        urut(chm, "Isi tengah anak", "Isi omega terakhir",
                "chm urutan daftar isi tengah-omega");
        urut(chm, "Isi omega terakhir", "halaman isian 000",
                "chm halaman di luar daftar isi sesudahnya");
        berisi(chm, "halaman isian 419",
                "chm reset LZX sampai halaman terakhir");

        // E8 LZX: alamat mutlak 0x20 di posisi 2 menjadi relatif 0x1E.
        byte[] e8 = MesinLzx.dekompresi(UjiDokumenFixture4.lzxE8(), 15, 0,
                UjiDokumenFixture4.panjangPayloadE8());
        UjiMesin.cek(e8[0] == 'A' && e8[1] == 'B'
                        && (e8[2] & 0xFF) == 0xE8 && e8[3] == 0x1E
                        && e8[7] == 'C' && e8[8] == 'D',
                "lzx translasi E8 dibalik");

        // DjVu bundled bersama: zona berkoordinat, INCL, outline,
        // judul halaman, berkas bersama bukan halaman.
        String djvu = baca(UjiDokumenFixture3.djvuBersama(), "djvu");
        berisi(djvu, "Judul: Buku DjVu Bos", "djvu judul metadata");
        berisi(djvu, "- Bab Satu (#1)", "djvu outline bab");
        berisi(djvu, "- > Anak Bab (#2)", "djvu outline anak");
        berisi(djvu, "Halaman 1: Halaman Pembuka (hal1.djvu)",
                "djvu judul halaman 1");
        berisi(djvu, "Baris (x 90-760, y 950-1010): Halo DjVu Bos",
                "djvu zona baris koordinat");
        berisi(djvu, "> Kata (x 320-520, y 950-1010): DjVu",
                "djvu zona kata koordinat");
        berisi(djvu, "Baris (x 90-600, y 900-945): Baris kedua",
                "djvu zona baris kedua");
        berisi(djvu, "[Gambar halaman terdekode: Sjbz JB2 "
                + "850\u00d71100 piksel, 11 tanda, piksel hitam "
                + "42291 dari 935000",
                "djvu JB2 halaman bersama terdekode pikselnya");
        berisi(djvu, "[Berkas bersama (INCL): shared_anno.iff]",
                "djvu INCL disebut");
        berisi(djvu, "[Berkas bersama DjVu: ANTz",
                "djvu DJVI bersama bukan halaman");
        UjiMesin.cek(!djvu.contains("Halaman 3"),
                "djvu berkas bersama tidak jadi halaman 3");
        berisi(djvu, "Halaman 2: Halaman Penutup (hal2.djvu)",
                "djvu judul halaman 2");

        // DjVu indirect: halaman di berkas terpisah disebut namanya.
        String indirect = baca(UjiDokumenFixture3.djvuIndirect(), "djvu");
        berisi(indirect, "tidak langsung (indirect)",
                "djvu indirect disebut");
        berisi(indirect, "- Halaman 1: hal1.djvu (Halaman Pembuka)",
                "djvu indirect halaman 1");
        berisi(indirect, "- Halaman 2: hal2.djvu (Halaman Penutup)",
                "djvu indirect halaman 2");
        berisi(indirect, "- Bab Satu (#1)", "djvu indirect outline");

        // DjVu gambar nyata alat VM 64x48 (UjiDokumenFixture5):
        // JPEG, MMR, dan JB2 pikselnya terdekode terukur lawan
        // ddjvu, FGbz palet terbaca, IW44 terdekode, JPEG2000
        // disebut jujur.
        String bgJpeg = baca(UjiDokumenFixture5.djvuBgJpeg(), "djvu");
        berisi(bgJpeg, "[Gambar halaman terdekode: BGjp JPEG 64\u00d748 "
                + "piksel, rata-rata RGB 126.0/117.6/109.9",
                "djvu BGjp JPEG terdekode rata-rata lawan ddjvu");
        String bgJpeg420 = baca(UjiDokumenFixture5.djvuBgJpeg420(),
                "djvu");
        berisi(bgJpeg420, "BGjp JPEG 64\u00d748 piksel, rata-rata RGB "
                + "126.0/117.5/109.9",
                "djvu BGjp JPEG 4:2:0 terdekode");
        String smmr = baca(UjiDokumenFixture5.djvuSmmr(), "djvu");
        berisi(smmr, "[Gambar halaman terdekode: Smmr MMR/G4 64\u00d748 "
                + "piksel", "djvu Smmr terdekode ukuran");
        berisi(smmr, "piksel hitam 1554 dari 3072",
                "djvu Smmr piksel hitam persis masker/ddjvu");
        String smmrGaris = baca(UjiDokumenFixture5.djvuSmmrGaris(),
                "djvu");
        berisi(smmrGaris, "Smmr MMR/G4 64\u00d748 piksel",
                "djvu Smmr bergaris terdekode ukuran");
        berisi(smmrGaris, "piksel hitam 1554 dari 3072",
                "djvu Smmr bergaris piksel hitam persis");
        String fgbz = baca(UjiDokumenFixture5.djvuFgbz(), "djvu");
        berisi(fgbz, "[Warna latar depan FGbz: 1 warna palet #FF0000",
                "djvu FGbz palet terbaca");
        berisi(fgbz, "[Gambar halaman terdekode: BG44 IW44 "
                + "hitam-putih 6\u00d74 piksel, versi 1.2, 97 irisan, "
                + "rata-rata RGB 255.0/255.0/255.0",
                "djvu BG44 hitam-putih terdekode putih");
        String iw44 = baca(UjiDokumenFixture5.djvuIw44(), "djvu");
        berisi(iw44, "[Gambar halaman terdekode: BG44 IW44 warna "
                + "64\u00d748 piksel, versi 1.2, 74 irisan",
                "djvu IW44 chunk pertama terdekode");
        berisi(iw44, "BG44 IW44 lanjutan serial 2, 10 irisan, "
                + "64\u00d748 piksel, rata-rata RGB "
                + "143.2/118.1/122.6",
                "djvu IW44 lanjutan rata-rata kanal persis ddjvu");
        String bg2k = baca(UjiDokumenFixture5.djvuBg2k(), "djvu");
        berisi(bg2k, "BG2k JPEG2000 64\u00d748 piksel, rata-rata RGB 126.0/117.5/110.0",
                "djvu JPEG2000 piksel terdekode cocok ddjvu");
        String jb2 = baca(UjiDokumenFixture5.djvuJb2(), "djvu");
        berisi(jb2, "[Gambar halaman terdekode: Sjbz JB2 64\u00d748 "
                + "piksel, 1 tanda, piksel hitam 1554 dari 3072",
                "djvu JB2 masker identik ddjvu");

        // DjVu BGjp JPEG progresif Pillow (UjiDokumenFixture7):
        // rata-rata dan piksel hitam terukur lawan ddjvu/Pillow.
        String bgProg = baca(UjiDokumenFixture7.djvuBgJpegProgresif(),
                "djvu");
        berisi(bgProg, "[Gambar halaman terdekode: BGjp JPEG 64\u00d748 "
                + "piksel, rata-rata RGB 125.9/117.6/109.9, "
                + "piksel hitam 14 dari 3072",
                "djvu BGjp JPEG progresif terdekode lawan ddjvu");

        // DjVu FGbz berindeks cpaldjvu: palet, indeks warna per
        // tanda, penempatan tanda JB2, dan latar BG44 terdekode.
        String palet = baca(UjiDokumenFixture7.djvuPaletFgbz(), "djvu");
        berisi(palet, "[Warna latar depan FGbz: 3 warna palet "
                + "#0000FF, #FF0000, #FFFFFF",
                "djvu FGbz palet tiga warna terbaca");
        berisi(palet, "indeks warna per tanda terdekode: 32 tanda "
                + "(16 tanda warna 0 #0000FF, "
                + "16 tanda warna 1 #FF0000",
                "djvu FGbz indeks per tanda terdekode BZZ");
        berisi(palet, "[Gambar halaman terdekode: Sjbz JB2 "
                + "200\u00d7120 piksel, 32 tanda, piksel hitam "
                + "1664 dari 24000",
                "djvu JB2 palet 32 tanda terdekode");
        berisi(palet, "penempatan tanda JB2 terdekode: "
                + "832 piksel warna 0 #0000FF, "
                + "832 piksel warna 1 #FF0000",
                "djvu FGbz penempatan tanda lawan ddjvu");
        berisi(palet, "[Gambar halaman terdekode: BG44 IW44 warna "
                + "17\u00d710 piksel, versi 1.2, 97 irisan, "
                + "rata-rata RGB 255.0/255.0/255.0",
                "djvu palet BG44 latar putih terdekode");

        // ODS asli LibreOffice: gambar berlabel rapi di barisnya,
        // sel gabungan, nama terdefinisi, tanpa banjir tab berulang.
        String ods = baca(UjiDokumenFixture3.odsAsli(), "ods");
        berisi(ods, "Lembar: Harga", "ods asli lembar");
        berisi(ods, "Tempe\t5000", "ods asli tabel");
        berisi(ods, "[Gambar: Image 1, Pictures/", "ods gambar nama bingkai");
        berisi(ods, "teks alternatif: Picture", "ods gambar deskripsi");
        berisi(ods, "ukuran tampil 0.4161in", "ods gambar ukuran tampil");
        berisi(ods, "[Sel gabungan: A6:B6]", "ods sel gabungan");
        berisi(ods, "Nama dan label terdefinisi:", "ods label nama");
        berisi(ods, "- HargaTempe = $Harga.$B$2", "ods nama terdefinisi");
        UjiMesin.cek(!ods.contains("\t\t\t"),
                "ods sel berulang tidak membanjiri tab");

        // XLSB nama terdefinisi dan fungsi tak dikenal.
        String xlsb = baca(UjiDokumenFixture4.xlsbNama(), "xlsb");
        berisi(xlsb, "=HargaTempe*2 (hasil: 10000)",
                "xlsb PtgName jadi nama");
        berisi(xlsb, "=XLOOKUP(A2;A2:A3;B2:B3)",
                "xlsb fungsi masa depan _xlfn");
        berisi(xlsb, "[fungsi tak dikenal 999](B2)",
                "xlsb fungsi tak dikenal disebut");
        berisi(xlsb, "token Ptg 0x3F tidak dikenal",
                "xlsb token tak dikenal disebut");
        berisi(xlsb, "Nama terdefinisi:", "xlsb daftar nama label");
        berisi(xlsb, "- HargaTempe = =5000", "xlsb nama HargaTempe");
        berisi(xlsb, "_xlfn.XLOOKUP (fungsi masa depan XLOOKUP)",
                "xlsb nama _xlfn disebut");

        // XLSB rujukan 3D XTI/supbook dan PtgNameX buku luar.
        String xlsbLuar = baca(UjiDokumenFixture5.xlsbLuar(), "xlsb");
        berisi(xlsbLuar, "=SUM(Harga:Cadangan!B2)",
                "xlsb 3D rentang lembar sendiri");
        berisi(xlsbLuar, "=Cadangan!B2",
                "xlsb 3D satu lembar sendiri");
        berisi(xlsbLuar, "='[luar.xlsx]DataLuar'!A1",
                "xlsb rujukan sel buku luar");
        berisi(xlsbLuar, "='[luar.xlsx]'!NamaLuar",
                "xlsb PtgNameX nama luar");
        berisi(xlsbLuar, "=SUM('[luar.xlsx]DataLuar'!A1:B2)",
                "xlsb area 3D buku luar");
        berisi(xlsbLuar, "=Cadangan!#REF!",
                "xlsb galat 3D berawalan lembar");

        // Pages IWA: urutan Storage, tabel bertab, objek tertanam,
        // paragraf berulang dipertahankan.
        String pages = baca(UjiDokumenFixture4.pagesTabel(), "pages");
        urut(pages, "Judul Pages Bos", "Paragraf isi Pages",
                "pages urutan judul-paragraf");
        berisi(pages, "[objek tertanam: tabel/gambar]",
                "pages objek tertanam di tempatnya");
        berisi(pages, "Tabel:\nNama\tHarga\nTempe\t5000",
                "pages tabel bertab berlabel");
        int pertama = pages.indexOf("Paragraf isi Pages");
        int kedua = pages.indexOf("Paragraf isi Pages", pertama + 1);
        UjiMesin.cek(pertama >= 0 && kedua > pertama,
                "pages paragraf berulang dipertahankan");
        urut(pages, "Tempe\t5000", "Penutup Pages",
                "pages urutan tabel-penutup");

        // Pages graf IWA: urutan dari body_storage, gaya judul,
        // posisi tabel tertanam/melayang, kotak teks sesudah isi.
        String graf = baca(UjiDokumenFixture6.pagesGraf(), "pages");
        berisi(graf, "[Halaman: lebar 612 poin, tinggi 792 poin",
                "pages graf ukuran halaman");
        berisi(graf, "margin kiri 72", "pages graf margin");
        berisi(graf, "[Gaya: Heading 1, rata tengah] Judul Bos",
                "pages graf gaya judul rata tengah");
        urut(graf, "Judul Bos", "Paragraf isi sambel.",
                "pages graf urutan judul-paragraf");
        berisi(graf, "[objek tertanam: tabel, posisi x 72, y 144 poin, "
                + "ukuran 200\u00d7100 poin]",
                "pages graf tabel tertanam posisi ukuran");
        urut(graf, "Paragraf isi sambel.", "[objek tertanam: tabel",
                "pages graf lampiran di tempatnya");
        urut(graf, "[objek tertanam: tabel", "Penutup tempe.",
                "pages graf urutan lampiran-penutup");
        berisi(graf, "Tabel \"Harga Bos\" (4 baris \u00d7 3 kolom):",
                "pages tabel nama dan ukuran");
        berisi(graf, "Nama\tHarga\tCatatan",
                "pages tabel baris string");
        berisi(graf, "Tempe\t5000\tSambel tempe",
                "pages tabel decimal128 dan teks kaya");
        berisi(graf, "TRUE\t2026-12-18 12:00:00 UTC\t=(5000*2)",
                "pages tabel boolean tanggal rumus AST");
        berisi(graf, "=(5000*2)\nTempe", "pages tabel Tile versi 4 pra-BNC");
        berisi(graf, "Objek melayang:", "pages graf melayang label");
        berisi(graf, "- tabel, posisi x 10, y 20 poin, ukuran "
                + "50\u00d760 poin", "pages graf melayang posisi");
        urut(graf, "Penutup tempe.", "[Kotak teks]",
                "pages graf kotak teks sesudah isi");
        berisi(graf, "Kotak teks sambel.", "pages graf isi kotak teks");
        urut(graf, "[Kotak teks]", "[Kepala/kaki halaman]",
                "pages graf urutan kotak teks-kepala");
        berisi(graf, "Kepala halaman Bos", "pages graf isi kepala");
        String lzfse = baca(UjiDokumenFixture6.pagesLzfse(), "pages");
        berisi(lzfse, "Judul LZFSE Bos", "pages LZFSE LZVN judul");
        berisi(lzfse, "Paragraf LZFSE sambel tempe.",
                "pages LZFSE mentah isi");
        boolean terkunci = false;
        try {
            baca(UjiDokumenFixture6.pagesTerkunci(), "pages");
        } catch (Exception e) {
            terkunci = e.getMessage() != null
                    && e.getMessage().contains("terkunci/berkatasandi")
                    && e.getMessage().contains(".iwph");
        }
        UjiMesin.cek(terkunci, "pages .iwph disebut terkunci");

        // MOBI KF8/AZW3: EXTH, FDST aliran utama, CSS disebut,
        // INDX disebut belum direkonstruksi persis.
        for (String ext : new String[]{"azw3", "azw"}) {
            UjiMesin.cek(MesinTeksDokumen.dokumenBisaBaca(ext),
                    "dokumenBisaBaca " + ext);
            UjiMesin.cek(MesinFormat.DOKUMEN_BISA_BACA.contains(ext),
                    "DOKUMEN_BISA_BACA " + ext);
            UjiMesin.cek(MesinFormat.mimeDariEkstensi(ext) != null,
                    "MIME " + ext);
        }
        String kf8 = baca(UjiDokumenFixture4.mobiKf8(), "azw3");
        berisi(kf8, "Format: KF8/AZW3", "kf8 dikenali");
        berisi(kf8, "Judul: Buku KF8 Bos", "kf8 judul EXTH");
        berisi(kf8, "Penulis: Lutfi Anwar", "kf8 penulis EXTH");
        berisi(kf8, "Penerbit: Penerbit Bos", "kf8 penerbit EXTH");
        berisi(kf8, "Bahasa: id", "kf8 bahasa EXTH");
        berisi(kf8, "Judul 1: Judul KF8 Bos", "kf8 isi judul");
        berisi(kf8, "Paragraf KF8 sambel tempe.", "kf8 isi paragraf");
        berisi(kf8, "Aliran KF8 1 (biasanya CSS)",
                "kf8 aliran CSS disebut");
        UjiMesin.cek(!kf8.contains("margin: 1em"),
                "kf8 CSS tidak jadi teks");
        berisi(kf8, "urutan sisipan belum direkonstruksi persis",
                "kf8 INDX jujur");

        // KF8 INDX lengkap: fragment disisipkan persis sebelum
        // penutup babnya, bukan menurut urutan mentah aliran.
        String kf8Indx = baca(UjiDokumenFixture5.mobiKf8Indx(), "azw3");
        berisi(kf8Indx, "label diterjemahkan tabel ORDT 256 entri",
                "kf8 INDX ORDT label");
        berisi(kf8Indx, "tabel ligatur LIGT 1 entri",
                "kf8 INDX LIGT ligatur");
        berisi(kf8Indx, "2 skeleton dan 3 fragment INDX",
                "kf8 INDX jumlah skeleton fragment");
        berisi(kf8Indx, "urutan sisipan direkonstruksi persis",
                "kf8 INDX rekonstruksi disebut");
        urut(kf8Indx, "Bab Satu", "Isi A sambel.",
                "kf8 urutan bab satu-isi A");
        urut(kf8Indx, "Isi A sambel.", "Isi B tempe.",
                "kf8 urutan isi A-isi B");
        urut(kf8Indx, "Isi B tempe.", "Penutup satu.",
                "kf8 urutan isi B-penutup satu");
        urut(kf8Indx, "Penutup satu.", "Bab Dua",
                "kf8 urutan penutup satu-bab dua");
        urut(kf8Indx, "Bab Dua", "Isi C kopi.",
                "kf8 urutan bab dua-isi C");
        urut(kf8Indx, "Isi C kopi.", "Penutup dua.",
                "kf8 urutan isi C-penutup dua");
        // JPEG2000 Pillow 96x80 (UjiDokumenFixture8): tile
        // sebagian, COC/QCC kepala tile, presink kecil, dan
        // kode-blok kecil; rata-rata lawan referensi Pillow.
        cekJ2k(UjiDokumenFixture8.j2kTileSebagian(),
                127.170, 123.850, 133.418, "jpeg2000 tile sebagian");
        cekJ2k(UjiDokumenFixture8.j2kCocQccKepalaTile(),
                127.596, 125.550, 136.250, "jpeg2000 COC QCC tile");
        cekJ2k(UjiDokumenFixture8.j2kPresinkKecil(),
                117.991, 123.039, 136.112, "jpeg2000 presink kecil");
        cekJ2k(UjiDokumenFixture8.j2kKodeBlokKecil(),
                119.274, 123.701, 136.281, "jpeg2000 kode-blok kecil");

        // LZFSE FSE bvx1/bvx2 encoder tANS tulisan sendiri:
        // L=5 dari delapan literal A, bantalan tidak keluar.
        UjiMesin.cek(new String(MesinDokumenPagesLzfse.buka(
                        UjiDokumenFixture8.lzfseBvx1()),
                        java.nio.charset.StandardCharsets.US_ASCII)
                        .equals("AAAAA"),
                "pages LZFSE bvx1 FSE byte persis");
        UjiMesin.cek(new String(MesinDokumenPagesLzfse.buka(
                        UjiDokumenFixture8.lzfseBvx2()),
                        java.nio.charset.StandardCharsets.US_ASCII)
                        .equals("AAAAA"),
                "pages LZFSE bvx2 FSE byte persis");

        // Nama fungsi rumus Pages terverifikasi dan tak dikenal.
        UjiMesin.cek("=SUM(5000; 2)".equals(
                        MesinDokumenPagesRumus.teksRumus(
                                rumusFungsi(168))),
                "pages rumus indeks 168 SUM");
        UjiMesin.cek("=FIND.CASEINSENSITIVE(5000; 2)".equals(
                        MesinDokumenPagesRumus.teksRumus(
                                rumusFungsi(296))),
                "pages rumus indeks 296 FIND.CASEINSENSITIVE");
        UjiMesin.cek("=FUNGSI999(5000; 2)".equals(
                        MesinDokumenPagesRumus.teksRumus(
                                rumusFungsi(999))),
                "pages rumus indeks tak dikenal disebut nomornya");

        // Ligatur LIGT tanpa ORDT benar-benar diperluas.
        int[] diperluas = {0};
        String label = MesinMobiKf8.labelEntri(
                new byte[]{1, 'E', 2, 'e', 3, 'E', 4, 'e', 5, 's'},
                0, 10, null, true, diperluas);
        UjiMesin.cek(label.equals("\u0152\u0153\u00c6\u00e6\u00df")
                        && diperluas[0] == 5,
                "kf8 INDX ligatur LIGT diperluas lima kali");

    }
    private static void cekJ2k(byte[] data, double r, double g,
                               double b, String nama) throws Exception {
        MesinGambarFormat.Gambar gambar =
                MesinDokumenDjvuJpeg2000.dekode(data);
        double[] jumlah = new double[3];
        for (int argb : gambar.argb) {
            jumlah[0] += (argb >> 16) & 255;
            jumlah[1] += (argb >> 8) & 255;
            jumlah[2] += argb & 255;
        }
        int n = gambar.argb.length;
        UjiMesin.cek(gambar.lebar == 96 && gambar.tinggi == 80
                        && Math.abs(jumlah[0] / n - r) < 0.05
                        && Math.abs(jumlah[1] / n - g) < 0.05
                        && Math.abs(jumlah[2] / n - b) < 0.05,
                nama + " rata-rata RGB lawan Pillow");
    }

    /** FormulaArchive AST: 5000, 2, lalu fungsi berindeks. */
    private static byte[] rumusFungsi(int indeks) throws Exception {
        java.io.ByteArrayOutputStream larik =
                new java.io.ByteArrayOutputStream();
        for (double nilai : new double[]{5000, 2}) {
            java.io.ByteArrayOutputStream simpul =
                    new java.io.ByteArrayOutputStream();
            tulisVarintBidang(simpul, 1, 17);
            simpul.write((4 << 3) | 1);
            long bit = Double.doubleToLongBits(nilai);
            for (int i = 0; i < 8; i++) simpul.write((int) (bit >>> (8 * i)));
            tulisByteBidang(larik, 1, simpul.toByteArray());
        }
        java.io.ByteArrayOutputStream fungsi =
                new java.io.ByteArrayOutputStream();
        tulisVarintBidang(fungsi, 1, 16);
        tulisVarintBidang(fungsi, 2, indeks);
        tulisVarintBidang(fungsi, 3, 2);
        tulisByteBidang(larik, 1, fungsi.toByteArray());
        java.io.ByteArrayOutputStream formula =
                new java.io.ByteArrayOutputStream();
        tulisByteBidang(formula, 1, larik.toByteArray());
        return formula.toByteArray();
    }

    private static void tulisVarintBidang(
            java.io.ByteArrayOutputStream keluar, int nomor, long nilai)
            throws Exception {
        tulisVarint(keluar, (nomor << 3));
        tulisVarint(keluar, nilai);
    }

    private static void tulisByteBidang(
            java.io.ByteArrayOutputStream keluar, int nomor, byte[] isi)
            throws Exception {
        tulisVarint(keluar, (nomor << 3) | 2);
        tulisVarint(keluar, isi.length);
        keluar.write(isi);
    }

    private static void tulisVarint(
            java.io.ByteArrayOutputStream keluar, long nilai) {
        long v = nilai;
        do {
            int b = (int) (v & 127);
            v >>>= 7;
            keluar.write(v == 0 ? b : b | 128);
        } while (v != 0);
    }

}
