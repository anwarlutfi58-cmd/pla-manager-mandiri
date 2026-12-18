package com.pla.manajermandiri.mesin; import java.io.IOException;
import java.io.InputStream; import java.io.OutputStream;
/**
 * Dekoder frame Lizard (proyek inikep/lizard, penerus LZ5) tulisan
 * sendiri dari nol, untuk penyandi 7z Lizard (id 04 F7 11 06, sifat
 * 3 byte versi+level yang tidak dipakai dekoder) dan berkas .liz
 * biasa. Tercakup: frame standar (06 22 4D 18), blok
 * terkompresi/tersimpan, blok mandiri/terikat (jendela 16 MiB),
 * ukuran isi, checksum kepala/blok/isi xxHash32 yang diperiksa,
 * frame skippable (50..5F 2A 4D 18) dan frame berurutan. Isi blok:
 * satu byte level 10-49 lalu subblok maks 128 KiB; level 10-19 dan
 * 30-39 memakai codeword tipe LZ4, level 20-29 dan 40-49 codeword
 * LIZv1 (offset 16/24 bit dan offset terakhir). Tiap subblok punya
 * lima aliran (panjang, offset16, offset24, token, literal); aliran
 * selain panjang dapat terkompresi Huffman keluarga FSE (deskripsi
 * bobot langsung/FSE, empat aliran bit, RLE, atau mentah).
 */
public final class MesinLizard { private MesinLizard() {}
    private static final int JENDELA = 1 << 24; // 16 MiB
    private static final int[] MAKS_BLOK = {0, 1 << 17, 1 << 18,
        1 << 20, 1 << 22, 1 << 24, 1 << 26, 1 << 28};
    /** xxHash32 (seed 0) bertahap, untuk checksum kepala/blok/isi. */
    private static final class XxHash32 { private static final int P1 = 0x9E3779B1, P2 = 0x85EBCA77;
        private static final int P3 = 0xC2B2AE3D, P4 = 0x27D4EB2F;
        private static final int P5 = 0x165667B1; private int v1, v2, v3, v4, isiSisa;
        private final byte[] sisa = new byte[16]; private long total;
        XxHash32() { aturUlang(); } void aturUlang() { v1 = P1 + P2; v2 = P2; v3 = 0; v4 = -P1;
        isiSisa = 0; total = 0; } private static int putar(int x, int r) {
        return (x << r) | (x >>> (32 - r)); } private static int u32(byte[] b, int i) {
        return (b[i] & 0xFF) | ((b[i + 1] & 0xFF) << 8)
        | ((b[i + 2] & 0xFF) << 16) | (b[i + 3] << 24);
        } private void ronde16(byte[] b, int i) { v1 = putar(v1 + u32(b, i) * P2, 13) * P1;
        v2 = putar(v2 + u32(b, i + 4) * P2, 13) * P1; v3 = putar(v3 + u32(b, i + 8) * P2, 13) * P1;
        v4 = putar(v4 + u32(b, i + 12) * P2, 13) * P1; }
        void tambah(byte[] b, int awal, int panjang) { total += panjang;
        int i = awal, akhir = awal + panjang; if (isiSisa > 0) {
        int ambil = Math.min(16 - isiSisa, panjang); System.arraycopy(b, i, sisa, isiSisa, ambil);
        isiSisa += ambil; i += ambil; if (isiSisa == 16) { ronde16(sisa, 0); isiSisa = 0; }
        } while (i + 16 <= akhir) { ronde16(b, i); i += 16; }
        if (i < akhir) { System.arraycopy(b, i, sisa, 0, akhir - i);
        isiSisa = akhir - i; } } int nilai() { int h; if (total >= 16) {
        h = putar(v1, 1) + putar(v2, 7) + putar(v3, 12) + putar(v4, 18);
        h = (h ^ (putar(v1 * P2, 13) * P1)) * P1 + P4;
        h = (h ^ (putar(v2 * P2, 13) * P1)) * P1 + P4;
        h = (h ^ (putar(v3 * P2, 13) * P1)) * P1 + P4;
        h = (h ^ (putar(v4 * P2, 13) * P1)) * P1 + P4; } else h = P5;
        h += (int) total; int i = 0; while (i + 4 <= isiSisa) {
        h = putar(h + u32(sisa, i) * P3, 17) * P4; i += 4;
        } while (i < isiSisa) h = putar(h + (sisa[i++] & 0xFF) * P5, 11) * P1;
        h ^= h >>> 15; h *= P2; h ^= h >>> 13; h *= P3;
        return h ^ (h >>> 16); } static int dari(byte[] b, int awal, int panjang) {
        XxHash32 x = new XxHash32(); x.tambah(b, awal, panjang);
        return x.nilai(); } }
    /** Pembaca aliran masuk dengan batas ukuranMasuk (-1 = bebas). */
    private static final class Pembaca { private final InputStream masuk;
        private long sisa; private final byte[] buang = new byte[8192];
        Pembaca(InputStream masuk, long ukuranMasuk) { this.masuk = masuk; this.sisa = ukuranMasuk;
        } int byteBerikut() throws IOException { if (sisa == 0) return -1;
        int v = masuk.read(); if (v >= 0 && sisa > 0) sisa--;
        return v; } int byteWajib() throws IOException {
        int v = byteBerikut(); if (v < 0) throw new IOException(
        "Aliran Lizard terpotong (habis di tengah frame).");
        return v; } void bacaTepat(byte[] b, int awal, int panjang) throws IOException {
        if (sisa >= 0 && panjang > sisa) throw new IOException(
        "Aliran Lizard terpotong (melebihi ukuran masuk).");
        int dibaca = 0; while (dibaca < panjang) {
        int n = masuk.read(b, awal + dibaca, panjang - dibaca);
        if (n < 0) throw new IOException( "Aliran Lizard terpotong (habis di tengah blok).");
        dibaca += n; } if (sisa > 0) sisa -= panjang; }
        long u32le() throws IOException { return byteWajib() | (byteWajib() << 8)
        | (byteWajib() << 16) | ((long) byteWajib() << 24);
        } void lewati(long panjang) throws IOException {
        if (sisa >= 0 && panjang > sisa) throw new IOException(
        "Aliran Lizard terpotong (melebihi ukuran masuk).");
        long tertinggal = panjang; while (tertinggal > 0) {
        int n = masuk.read(buang, 0, (int) Math.min(buang.length, tertinggal));
        if (n < 0) throw new IOException( "Aliran Lizard terpotong (skippable habis).");
        tertinggal -= n; } if (sisa > 0) sisa -= panjang;
        } }
    /**
     * Penulis hasil dengan cincin riwayat yang tumbuh sampai 16 MiB,
     * batas ukuran keluar, batas hasil per blok, dan checksum isi.
     */
    private static final class Penulis { private final OutputStream keluar;
        private final long ukuranKeluar; private byte[] cincin = new byte[65536];
        private final byte[] tampung = new byte[8192]; private int isiTampung;
        final XxHash32 checksumIsi = new XxHash32(); long total, totalBingkai;
        private long dasarBingkai, dasarBlok, sisaBlok;
        Penulis(OutputStream keluar, long ukuranKeluar) {
        this.keluar = keluar; this.ukuranKeluar = ukuranKeluar;
        } void mulaiBingkai() { totalBingkai = 0; dasarBingkai = total;
        checksumIsi.aturUlang(); } void mulaiBlok(long maksBlok, boolean mandiri) {
        sisaBlok = maksBlok; dasarBlok = mandiri ? total : dasarBingkai;
        } private void periksa(long panjang) throws IOException {
        if (panjang > sisaBlok) throw new IOException(
        "Aliran Lizard rusak (hasil blok melebihi ukuran " + "blok maksimum).");
        if (ukuranKeluar >= 0 && total + panjang > ukuranKeluar)
        throw new IOException("Aliran Lizard rusak (keluaran "
        + "melebihi ukuran yang dinyatakan)."); sisaBlok -= panjang;
        } private void tumbuh(long tambahan) { while (cincin.length < JENDELA
        && total + tambahan > cincin.length) { int baru = (int) Math.min(JENDELA,
        Math.max(cincin.length * 2L, total + tambahan));
        byte[] ganti = new byte[baru]; long jumlah = Math.min(total, cincin.length);
        for (long i = 0; i < jumlah; i++) { long posisi = total - jumlah + i;
        ganti[(int) (posisi % baru)] = cincin[(int) (posisi % cincin.length)];
        } cincin = ganti; } } private void tulisMentah(byte[] b, int awal, int panjang)
        throws IOException { tumbuh(panjang); int i = 0;
        while (i < panjang) { int tempat = (int) ((total + i) % cincin.length);
        int ambil = Math.min(panjang - i, cincin.length - tempat);
        System.arraycopy(b, awal + i, cincin, tempat, ambil);
        i += ambil; } checksumIsi.tambah(b, awal, panjang);
        i = 0; while (i < panjang) { int ambil = Math.min(panjang - i, tampung.length - isiTampung);
        System.arraycopy(b, awal + i, tampung, isiTampung, ambil);
        isiTampung += ambil; i += ambil; if (isiTampung == tampung.length) siramTampung();
        } total += panjang; totalBingkai += panjang; }
        void tulis(byte[] b, int awal, int panjang) throws IOException {
        periksa(panjang); tulisMentah(b, awal, panjang);
        } void salin(int jarak, long panjang) throws IOException {
        if (jarak <= 0 || jarak > total - dasarBlok
        || (jarak > cincin.length && total > cincin.length))
        throw new IOException("Aliran Lizard rusak (offset " + jarak + " di luar riwayat).");
        periksa(panjang); byte[] potong = new byte[8192];
        long tertinggal = panjang; while (tertinggal > 0) {
        int ambil = (int) Math.min(potong.length, tertinggal);
        for (int i = 0; i < ambil; i++) potong[i] = i < jarak ? cincin[(int) ((total + i - jarak)
        % cincin.length)] : potong[i - jarak]; tulisMentah(potong, 0, ambil);
        tertinggal -= ambil; } } private void siramTampung() throws IOException {
        if (isiTampung > 0) { keluar.write(tampung, 0, isiTampung);
        isiTampung = 0; } } void siram() throws IOException {
        siramTampung(); keluar.flush(); } }
    /**
     * Dekode aliran frame Lizard. ukuranMasuk adalah batas byte yang
     * boleh dibaca (-1 bila bebas); ukuranKeluar adalah ukuran hasil
     * yang dinyatakan (-1 bila bebas, selain itu diperiksa persis).
     * Aliran masuk dan keluar tidak ditutup; keluar hanya disiram.
     */
    public static void dekode(InputStream masuk, long ukuranMasuk,
        long ukuranKeluar, OutputStream keluar) throws IOException {
        if (masuk == null || keluar == null) throw new IOException("Aliran Lizard kosong.");
        Pembaca pembaca = new Pembaca(masuk, ukuranMasuk);
        Penulis penulis = new Penulis(keluar, ukuranKeluar);
        boolean adaBingkai = false; while (true) { int b0 = pembaca.byteBerikut();
        if (b0 < 0) break; int b1 = pembaca.byteWajib();
        int b2 = pembaca.byteWajib(); int b3 = pembaca.byteWajib();
        if (b0 == 0x06 && b1 == 0x22 && b2 == 0x4D && b3 == 0x18) {
        dekodeBingkai(pembaca, penulis); adaBingkai = true;
        } else if (b0 >= 0x50 && b0 <= 0x5F && b1 == 0x2A && b2 == 0x4D && b3 == 0x18) {
        pembaca.lewati(pembaca.u32le()); } else throw new IOException("Aliran Lizard rusak (magic "
        + "frame tidak dikenal)."); } penulis.siram();
        if (!adaBingkai && penulis.total == 0 && ukuranKeluar > 0) throw new IOException(
        "Aliran Lizard terpotong (tidak ada frame).");
        if (ukuranKeluar >= 0 && penulis.total != ukuranKeluar)
        throw new IOException("Aliran Lizard terpotong (keluaran "
        + penulis.total + " byte, seharusnya " + ukuranKeluar + " byte).");
    }
    private static void dekodeBingkai(Pembaca pembaca, Penulis penulis) throws IOException {
        int flg = pembaca.byteWajib(); int bd = pembaca.byteWajib();
        if ((flg & 0xC0) != 0x40 || (flg & 0x03) != 0 || (bd & 0x8F) != 0)
        throw new IOException("Aliran Lizard rusak (deskriptor " + "frame tidak sah).");
        boolean mandiri = (flg & 0x20) != 0; boolean checksumBlok = (flg & 0x10) != 0;
        boolean adaUkuranIsi = (flg & 0x08) != 0; boolean checksumIsi = (flg & 0x04) != 0;
        int maksBlok = MAKS_BLOK[(bd >>> 4) & 7]; if (maksBlok == 0) throw new IOException(
        "Aliran Lizard rusak (ukuran blok maksimum tidak sah).");
        byte[] deskriptor = new byte[10]; deskriptor[0] = (byte) flg; deskriptor[1] = (byte) bd;
        int isiDeskriptor = 2; long ukuranIsi = -1; if (adaUkuranIsi) {
        ukuranIsi = 0; for (int i = 0; i < 8; i++) { int b = pembaca.byteWajib();
        deskriptor[isiDeskriptor++] = (byte) b; ukuranIsi |= (long) b << (8 * i);
        } if (ukuranIsi < 0) throw new IOException(
        "Aliran Lizard rusak (ukuran isi terlalu besar).");
        } int hc = pembaca.byteWajib();
        if (hc != ((XxHash32.dari(deskriptor, 0, isiDeskriptor) >>> 8) & 0xFF))
        throw new IOException("Aliran Lizard rusak (checksum " + "kepala frame salah).");
        penulis.mulaiBingkai(); while (true) { long kepalaBlok = pembaca.u32le();
        boolean tersimpan = (kepalaBlok & 0x80000000L) != 0;
        long ukuranBlok = kepalaBlok & 0x7FFFFFFFL; if (ukuranBlok == 0) break; // EndMark
            // Blok terkompresi boleh sedikit di atas maksBlok karena
            // byte level dan kepala subblok; hasil tetap dibatasi.
        if (ukuranBlok > maksBlok + (maksBlok >> 4) + 1024)
        throw new IOException("Aliran Lizard rusak (blok jauh "
        + "lebih besar dari ukuran blok maksimum)."); byte[] blok = new byte[(int) ukuranBlok];
        pembaca.bacaTepat(blok, 0, blok.length); if (checksumBlok) {
        long tercatat = pembaca.u32le(); if (tercatat != (XxHash32.dari(blok, 0, blok.length)
        & 0xFFFFFFFFL)) throw new IOException("Aliran Lizard rusak " + "(checksum blok salah).");
        } penulis.mulaiBlok(maksBlok, mandiri); if (tersimpan) {
        if (blok.length > maksBlok) throw new IOException(
        "Aliran Lizard rusak (blok tersimpan terlalu " + "besar).");
        penulis.tulis(blok, 0, blok.length); } else dekodeBlok(blok, penulis);
        } if (checksumIsi) { long tercatat = pembaca.u32le();
        if (tercatat != (penulis.checksumIsi.nilai() & 0xFFFFFFFFL))
        throw new IOException("Aliran Lizard rusak (checksum " + "isi salah).");
        } if (ukuranIsi >= 0 && penulis.totalBingkai != ukuranIsi)
        throw new IOException("Aliran Lizard rusak (ukuran isi "
        + "frame " + penulis.totalBingkai + " byte, " + "seharusnya " + ukuranIsi + " byte).");
    }
    /** Isi blok terkompresi: byte level lalu subblok-subblok. */
    private static void dekodeBlok(byte[] blok, Penulis penulis) throws IOException {
        int level = blok[0] & 0xFF; if (level < 10 || level > 49) throw new IOException(
        "Aliran Lizard rusak (level blok " + level + ").");
        boolean lizv1 = ((level / 10) & 1) == 0; int[] i = {1};
        while (i[0] < blok.length) { long awalSub = penulis.total;
        int kepala = blok[i[0]++] & 0xFF; if (kepala == 128) { // subblok mentah
        int panjang = u24(blok, i); if (panjang > 131072 || panjang > blok.length - i[0])
        throw rusakBlok(); penulis.tulis(blok, i[0], panjang);
        i[0] += panjang; } else { if ((kepala & 0xF0) != 0) throw new IOException(
        "Aliran Lizard rusak (bendera subblok " + kepala + ").");
                // Urutan aliran: panjang, offset16, offset24, token,
                // literal. Bendera Huffman: literal 1, token 2,
                // offset16 4, offset24 8; aliran panjang selalu mentah
                // dan isinya tidak dipakai (panjang lanjutan disisipkan
                // di aliran literal).
        byte[][] aliran = new byte[5][]; aliran[0] = bacaAliran(blok, i, false);
        aliran[1] = bacaAliran(blok, i, (kepala & 4) != 0);
        aliran[2] = bacaAliran(blok, i, (kepala & 8) != 0);
        aliran[3] = bacaAliran(blok, i, (kepala & 2) != 0);
        aliran[4] = bacaAliran(blok, i, (kepala & 1) != 0);
        if (lizv1) dekodeLizv1(aliran, penulis); else dekodeTipeLz4(aliran, penulis);
        } if (penulis.total - awalSub > 131072) throw new IOException(
        "Aliran Lizard rusak (hasil subblok melebihi " + "128 KiB).");
        } }
    private static int u24(byte[] b, int[] i) throws IOException {
        if (b.length - i[0] < 3) throw rusakBlok();
        int v = (b[i[0]] & 0xFF) | ((b[i[0] + 1] & 0xFF) << 8) | ((b[i[0] + 2] & 0xFF) << 16);
        i[0] += 3; return v; }
    private static byte[] bacaAliran(byte[] blok, int[] i, boolean huffman) throws IOException {
        int panjangAsli = u24(blok, i); int panjangData = huffman ? u24(blok, i) : panjangAsli;
        if (panjangData > blok.length - i[0]) throw rusakBlok();
        byte[] hasil; if (huffman) { hasil = hufDekode(blok, i[0], panjangData, panjangAsli);
        } else { hasil = new byte[panjangAsli]; System.arraycopy(blok, i[0], hasil, 0, panjangAsli);
        } i[0] += panjangData; return hasil; }
    /** Panjang lanjutan dari aliran literal: <254, 254+u16, 255+u24. */
    private static long panjangTambahan(byte[] literal, int[] p) throws IOException {
        if (p[0] >= literal.length) throw rusakBlok(); int b = literal[p[0]++] & 0xFF;
        if (b < 254) return b; if (b == 254) { if (literal.length - p[0] < 2) throw rusakBlok();
        int v = (literal[p[0]] & 0xFF) | ((literal[p[0] + 1] & 0xFF) << 8);
        p[0] += 2; return v; } return u24(literal, p); }
    private static void tulisLiteral(byte[] literal, int[] p,
        long panjang, Penulis penulis) throws IOException {
        if (panjang > literal.length - p[0]) throw rusakBlok();
        penulis.tulis(literal, p[0], (int) panjang); p[0] += (int) panjang;
    }
    /** Codeword tipe LZ4 (level 10-19, 30-39): nibble literal rendah. */
    private static void dekodeTipeLz4(byte[][] aliran, Penulis penulis) throws IOException {
        byte[] token = aliran[3], literal = aliran[4]; int[] p = {0};
        for (int t = 0; t < token.length; t++) { int tok = token[t] & 0xFF;
        long panjangLiteral = tok & 15; if (panjangLiteral == 15)
        panjangLiteral += panjangTambahan(literal, p);
        tulisLiteral(literal, p, panjangLiteral, penulis);
        if (literal.length - p[0] < 2) throw rusakBlok();
        int offset = (literal[p[0]] & 0xFF) | ((literal[p[0] + 1] & 0xFF) << 8);
        p[0] += 2; long panjangMatch = tok >>> 4; if (panjangMatch == 15)
        panjangMatch += panjangTambahan(literal, p); penulis.salin(offset, panjangMatch + 4);
        } tulisLiteral(literal, p, literal.length - p[0], penulis);
    }
    /** Codeword LIZv1 (level 20-29, 40-49). */
    private static void dekodeLizv1(byte[][] aliran, Penulis penulis) throws IOException {
        byte[] off16 = aliran[1], off24 = aliran[2]; byte[] token = aliran[3], literal = aliran[4];
        int[] p = {0}, p16 = {0}, p24 = {0}; int offsetTerakhir = 0;
        for (int t = 0; t < token.length; t++) { int tok = token[t] & 0xFF;
        if (tok < 31) { // match panjang, offset 24 bit, tanpa literal
        offsetTerakhir = u24(off24, p24); penulis.salin(offsetTerakhir, tok + 16L);
        } else if (tok == 31) { long panjangMatch = 47 + panjangTambahan(literal, p);
        offsetTerakhir = u24(off24, p24); penulis.salin(offsetTerakhir, panjangMatch);
        } else { long panjangLiteral = tok & 7; if (panjangLiteral == 7)
        panjangLiteral += panjangTambahan(literal, p);
        tulisLiteral(literal, p, panjangLiteral, penulis);
        int offset; if (tok < 128) { // offset 16 bit baru
        if (off16.length - p16[0] < 2) throw rusakBlok();
        offset = (off16[p16[0]] & 0xFF) | ((off16[p16[0] + 1] & 0xFF) << 8);
        p16[0] += 2; offsetTerakhir = offset; } else offset = offsetTerakhir; // offset terakhir
        long panjangMatch = (tok >>> 3) & 15; if (panjangMatch == 15)
        panjangMatch += panjangTambahan(literal, p);
        if (panjangMatch > 0) penulis.salin(offset, panjangMatch);
        } } tulisLiteral(literal, p, literal.length - p[0], penulis);
    }
    private static IOException rusakBlok() { return new IOException(
        "Aliran Lizard rusak (blok terkompresi terpotong).");
    }
    /** Pembaca bitstream mundur dengan bit penanda akhir. */
    private static final class BitBalik { private final byte[] data;
        private final int awal; int sisa;
        BitBalik(byte[] data, int awal, int panjang) throws IOException {
        int akhirByte = panjang > 0 ? data[awal + panjang - 1] & 0xFF : 0;
        if (akhirByte == 0) throw rusakHuf(); this.data = data; this.awal = awal;
        sisa = (panjang - 1) * 8 + (31 - Integer.numberOfLeadingZeros(akhirByte));
        } private int bitDi(int posisi) { return (data[awal + (posisi >> 3)] >> (posisi & 7)) & 1;
        } int baca(int n) throws IOException { if (n > sisa) throw rusakHuf();
        int v = 0; for (int k = 0; k < n; k++) v = (v << 1) | bitDi(--sisa);
        return v; } int intip(int n) { int v = 0; for (int k = 0; k < n; k++) {
        int posisi = sisa - 1 - k; v = (v << 1) | (posisi >= 0 ? bitDi(posisi) : 0);
        } return v; } }
    private static IOException rusakHuf() { return new IOException(
        "Aliran Lizard rusak (aliran Huffman tidak sah).");
    }
    /**
     * Huffman keluarga FSE: panjang terkompresi 1 berarti RLE, sama
     * dengan panjang asli berarti mentah; selain itu deskripsi bobot
     * lalu empat aliran bit (tabel lompat 6 byte). Bila bentuk empat
     * aliran tidak cocok, dicoba satu aliran.
     */
    private static byte[] hufDekode(byte[] data, int awal,
        int panjang, int panjangAsli) throws IOException {
        byte[] hasil = new byte[panjangAsli]; if (panjangAsli == 0) {
        if (panjang != 0) throw rusakHuf(); return hasil;
        } if (panjang == 1) { for (int k = 0; k < panjangAsli; k++) hasil[k] = data[awal];
        return hasil; } if (panjang == panjangAsli) {
        System.arraycopy(data, awal, hasil, 0, panjangAsli);
        return hasil; } int[] bobot = bacaBobot(data, awal, awal + panjang);
        int terpakai = bobot[256]; int jumlah = 0; for (int s = 0; s < 256; s++)
        if (bobot[s] > 0) jumlah += 1 << (bobot[s] - 1);
        if (jumlah == 0) throw rusakHuf(); int target = Integer.highestOneBit(jumlah) << 1;
        int bitMaks = 31 - Integer.numberOfLeadingZeros(target);
        if (bitMaks < 1 || bitMaks > 12) throw rusakHuf();
        int simbolTerakhir = bobot[257]; bobot[simbolTerakhir] =
        32 - Integer.numberOfLeadingZeros(target - jumlah);
        int[] simbolDi = new int[1 << bitMaks]; int[] panjangDi = new int[1 << bitMaks];
        int kode = 0; for (int w = 1; w <= bitMaks; w++) for (int s = 0; s <= simbolTerakhir; s++)
        if (bobot[s] == w) { int entri = 1 << (w - 1); for (int k = 0; k < entri; k++) {
        simbolDi[kode + k] = s; panjangDi[kode + k] = bitMaks + 1 - w;
        } kode += entri; } if (kode != (1 << bitMaks)) throw rusakHuf();
        int mulai = awal + terpakai, sisaData = panjang - terpakai;
        int segmen = (panjangAsli + 3) / 4; if (sisaData >= 7 && panjangAsli - 3 * segmen >= 0) {
        int s1 = u16le(data, mulai), s2 = u16le(data, mulai + 2);
        int s3 = u16le(data, mulai + 4); int s4 = sisaData - 6 - s1 - s2 - s3;
        if (s4 >= 0 && dekodeSegmen(data, mulai + 6, s1, hasil, 0,
        segmen, bitMaks, simbolDi, panjangDi) && dekodeSegmen(data, mulai + 6 + s1, s2, hasil,
        segmen, segmen, bitMaks, simbolDi, panjangDi)
        && dekodeSegmen(data, mulai + 6 + s1 + s2, s3, hasil, 2 * segmen, segmen, bitMaks, simbolDi,
        panjangDi) && dekodeSegmen(data, mulai + 6 + s1 + s2 + s3, s4,
        hasil, 3 * segmen, panjangAsli - 3 * segmen, bitMaks, simbolDi, panjangDi)) return hasil;
        } if (dekodeSegmen(data, mulai, sisaData, hasil, 0, panjangAsli,
        bitMaks, simbolDi, panjangDi)) return hasil; throw rusakHuf();
    }
    private static int u16le(byte[] b, int i) { return (b[i] & 0xFF) | ((b[i + 1] & 0xFF) << 8);
    }
    private static boolean dekodeSegmen(byte[] data, int awal,
        int panjang, byte[] hasil, int awalHasil, int jumlah,
        int bitMaks, int[] simbolDi, int[] panjangDi) {
        try { BitBalik bit = new BitBalik(data, awal, panjang);
        for (int k = 0; k < jumlah; k++) { int idx = bit.intip(bitMaks);
        if (panjangDi[idx] > bit.sisa) return false; bit.sisa -= panjangDi[idx];
        hasil[awalHasil + k] = (byte) simbolDi[idx]; } return bit.sisa == 0;
        } catch (IOException e) { return false; } }
    /**
     * Bobot pohon: byte pertama >=128 berarti bobot langsung 4 bit
     * (jumlahnya byte-127), di bawah itu panjang aliran FSE bobot.
     * Bobot simbol terakhir tidak dikirim. Hasil: bobot[0..255],
     * bobot[256]=byte deskripsi terpakai, bobot[257]=simbol terakhir.
     */
    private static int[] bacaBobot(byte[] data, int awal, int akhir) throws IOException {
        if (awal >= akhir) throw rusakHuf(); int kepala = data[awal] & 0xFF;
        int[] bobot = new int[258]; int jumlah; if (kepala >= 128) {
        jumlah = kepala - 127; int terpakai = 1 + (jumlah + 1) / 2;
        if (awal + terpakai > akhir) throw rusakHuf(); for (int s = 0; s < jumlah; s++) {
        int b = data[awal + 1 + s / 2] & 0xFF; bobot[s] = (s % 2 == 0) ? b >> 4 : b & 15;
        } bobot[256] = terpakai; } else { if (kepala == 0 || awal + 1 + kepala > akhir)
        throw rusakHuf(); jumlah = bacaBobotFse(data, awal + 1, awal + 1 + kepala, bobot);
        bobot[256] = 1 + kepala; } if (jumlah < 1 || jumlah > 255) throw rusakHuf();
        bobot[257] = jumlah; return bobot; }
    /** Bobot terkompresi FSE, dua state berselang-seling. */
    private static int bacaBobotFse(byte[] data, int awal, int akhir,
        int[] bobot) throws IOException { int[] posisiBit = {0};
        int logAkurasi = bacaBitMaju(data, awal, akhir, posisiBit, 4) + 5;
        if (logAkurasi > 6) throw rusakHuf(); int ukuran = 1 << logAkurasi;
        int[] peluang = new int[13]; // nilai bobot 0..12
        int teralokasi = 0, s = 0; while (teralokasi < ukuran) {
        if (s > 12) throw rusakHuf(); int nilai = bacaNilaiPeluang(data, awal, akhir, posisiBit,
        ukuran - teralokasi + 1); int p = nilai - 1; peluang[s++] = p;
        teralokasi += (p == -1) ? 1 : p; if (teralokasi > ukuran) throw rusakHuf();
        if (p == 0) { int ulang; do { ulang = bacaBitMaju(data, awal, akhir, posisiBit, 2);
        for (int k = 0; k < ulang; k++) { if (s > 12) throw rusakHuf();
        peluang[s++] = 0; } } while (ulang == 3); } } int bukanNol = 0;
        for (int p : peluang) if (p != 0) bukanNol++; if (bukanNol < 2) throw rusakHuf();
        // Tabel FSE: simbol -1 dari ujung, sisanya disebar berlangkah.
        int[] simbol = new int[ukuran], jumlahBit = new int[ukuran];
        int[] baseline = new int[ukuran]; boolean[] terisi = new boolean[ukuran];
        int ujung = ukuran - 1; for (int v = 0; v < peluang.length; v++) if (peluang[v] == -1) {
        simbol[ujung] = v; jumlahBit[ujung] = logAkurasi;
        terisi[ujung--] = true; } int langkah = (ukuran >> 1) + (ukuran >> 3) + 3, pos = 0;
        for (int v = 0; v < peluang.length; v++) for (int k = 0; k < peluang[v]; k++) {
        while (terisi[pos]) pos = (pos + langkah) & (ukuran - 1);
        simbol[pos] = v; terisi[pos] = true; pos = (pos + langkah) & (ukuran - 1);
        } for (int v = 0; v < peluang.length; v++) { int c = peluang[v];
        if (c <= 0) continue; int bitMaks = logAkurasi - (31 - Integer.numberOfLeadingZeros(c));
        int jumlahBitMaks = (c & (c - 1)) == 0 ? c : (Integer.highestOneBit(c) << 1) - c;
        int dasar = 0, terlihat = 0; for (int st = 0; st < ukuran; st++) if (simbol[st] == v) {
                    // State rendah membaca bit lebih banyak; baseline
                    // diberikan mulai dari state tinggi, jadi dua
                    // putaran: lewati dulu state rendah.
        if (terlihat++ < jumlahBitMaks) continue; jumlahBit[st] = bitMaks - 1;
        baseline[st] = dasar; dasar += 1 << (bitMaks - 1);
        } terlihat = 0; for (int st = 0; st < ukuran; st++) if (simbol[st] == v) {
        if (terlihat++ >= jumlahBitMaks) break; jumlahBit[st] = bitMaks;
        baseline[st] = dasar; dasar += 1 << bitMaks; } }
        int mulaiAliran = awal + (posisiBit[0] + 7) / 8;
        if (mulaiAliran >= akhir) throw rusakHuf();
        BitBalik bit = new BitBalik(data, mulaiAliran, akhir - mulaiAliran);
        int state1 = bit.baca(logAkurasi); int state2 = bit.baca(logAkurasi);
        int n = 0; while (true) { if (n >= 255) throw rusakHuf();
        bobot[n++] = simbol[state1]; if (bit.sisa < jumlahBit[state1]) {
        if (n >= 255) throw rusakHuf(); bobot[n++] = simbol[state2];
        return n; } state1 = baseline[state1] + bit.baca(jumlahBit[state1]);
        if (n >= 255) throw rusakHuf(); bobot[n++] = simbol[state2];
        if (bit.sisa < jumlahBit[state2]) { if (n >= 255) throw rusakHuf();
        bobot[n++] = simbol[state1]; return n; }
        state2 = baseline[state2] + bit.baca(jumlahBit[state2]);
        } }
    /** Bit maju LSB-dulu untuk deskripsi tabel FSE. */
    private static int bacaBitMaju(byte[] data, int awal, int akhir,
        int[] posisiBit, int n) throws IOException { int v = 0;
        for (int k = 0; k < n; k++) { int p = posisiBit[0] + k;
        if (awal + (p >> 3) >= akhir) throw rusakHuf();
        v |= ((data[awal + (p >> 3)] >> (p & 7)) & 1) << k;
        } posisiBit[0] += n; return v; }
    /** Satu nilai peluang FSE: nilai kecil memakai bit lebih sedikit. */
    private static int bacaNilaiPeluang(byte[] data, int awal, int akhir,
        int[] posisiBit, int nilaiMaks) throws IOException {
        int n = 32 - Integer.numberOfLeadingZeros(nilaiMaks);
        if (n <= 1) return bacaBitMaju(data, awal, akhir, posisiBit, 1);
        int ambang = (1 << n) - 1 - nilaiMaks; int simpan = posisiBit[0];
        int intip = bacaBitMaju(data, awal, akhir, posisiBit, n);
        int bawah = intip & ((1 << (n - 1)) - 1); if (bawah < ambang) {
        posisiBit[0] = simpan + n - 1; return bawah; }
        if (intip >= (1 << (n - 1)) + ambang) return intip - ambang;
        return intip; } }
