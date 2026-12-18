package com.pla.manajermandiri.mesin;

/** Dekoder JPEG sendiri: baseline+progresif, Huffman, restart,
 * subsampling, abu/YCbCr/RGB/CMYK Adobe. Untuk TIFF-JPEG,
 * BMP BI_JPEG, MJPEG. Aritmetik/12-bit ditolak jujur. */
public final class MesinJpeg {
    private MesinJpeg() {}

    static final int[] ZIGZAG = {
        0,1,8,16,9,2,3,10,17,24,32,25,18,11,4,5,
        12,19,26,33,40,48,41,34,27,20,13,6,7,14,21,28,
        35,42,49,56,57,50,43,36,29,22,15,23,30,37,44,51,
        58,59,52,45,38,31,39,46,53,60,61,54,47,55,62,63};

    static final class Komponen {
        int id, h, v, tq, td, ta;
        int lebarBlok, tinggiBlok; // blok 8x8 termasuk bantalan MCU
        int lebarBlokNyata, tinggiBlokNyata;
        int[] koef;                // koefisien per blok, urutan zigzag
        int dcPred;
    }

    private static final class Huffman {
        final int[] kodeMin = new int[17];
        final int[] kodeMaks = new int[17];
        final int[] indeksAwal = new int[17];
        int[] simbol;
    }

    private static final class PembacaBit {
        final byte[] d; int pos; long penampung; int bitIsi;
        PembacaBit(byte[] d, int pos) { this.d = d; this.pos = pos; }
        int bit() {
            if (bitIsi == 0) {
                if (pos >= d.length) { penampung = 0xFF; bitIsi = 8; }
                else {
                    int b = d[pos++] & 0xFF;
                    if (b == 0xFF) {
                        int berikut = pos < d.length ? d[pos] & 0xFF : 0;
                        if (berikut == 0) pos++;
                        else { pos--; b = 0xFF; } // marker: isi 1
                    }
                    penampung = b; bitIsi = 8;
                }
            }
            bitIsi--;
            return (int) (penampung >> bitIsi) & 1;
        }
        int bitBanyak(int n) {
            int v = 0;
            for (int i = 0; i < n; i++) v = (v << 1) | bit();
            return v;
        }
        void sejajarkan() { bitIsi = 0; }
    }

    private final int[][] tabelKuantisasi = new int[4][];
    private final Huffman[] huffDc = new Huffman[4];
    private final Huffman[] huffAc = new Huffman[4];
    private Komponen[] komponen;
    private int lebar, tinggi, progresif, restartInterval;
    private int transformasiAdobe = -1;
    private byte[] data;
    public static MesinGambarFormat.Gambar dekode(byte[] d) throws Exception {
        return new MesinJpeg().jalankan(d);
    }
    /** Strip JPEG TIFF: tabel JPEGTables (tag 347) + data strip. */
    public static MesinGambarFormat.Gambar dekodeStripTiff(byte[] tabel,
            byte[] strip) throws Exception {
        if (tabel == null || tabel.length < 4) return dekode(strip);
        // Buang EOI tabel dan SOI strip bila keduanya ada.
        int akhirTabel = tabel.length;
        if (akhirTabel >= 2 && (tabel[akhirTabel - 2] & 0xFF) == 0xFF
                && (tabel[akhirTabel - 1] & 0xFF) == 0xD9) akhirTabel -= 2;
        int awalStrip = 0;
        if (strip.length >= 2 && (strip[0] & 0xFF) == 0xFF
                && (strip[1] & 0xFF) == 0xD8) awalStrip = 2;
        byte[] gabung = new byte[akhirTabel + strip.length - awalStrip];
        System.arraycopy(tabel, 0, gabung, 0, akhirTabel);
        System.arraycopy(strip, awalStrip, gabung, akhirTabel,
                strip.length - awalStrip);
        return dekode(gabung);
    }
    private MesinGambarFormat.Gambar jalankan(byte[] d) throws Exception {
        data = d;
        if (d == null || d.length < 4 || (d[0] & 0xFF) != 0xFF
                || (d[1] & 0xFF) != 0xD8)
            throw new Exception("bukan JPEG (tidak ada SOI)");
        int i = 2;
        boolean sudahPindai = false;
        while (i + 1 < d.length) {
            if ((d[i] & 0xFF) != 0xFF) { i++; continue; }
            int penanda = d[i + 1] & 0xFF;
            if (penanda == 0xFF || penanda == 0x00) { i++; continue; }
            i += 2;
            if (penanda == 0xD9) break;                    // EOI
            if (penanda >= 0xD0 && penanda <= 0xD7) continue;
            if (penanda == 0x01) continue;
            if (i + 1 >= d.length) break;
            int panjang = u16(i);
            if (panjang < 2 || i + panjang > d.length + 2)
                throw new Exception("segmen JPEG rusak");
            int isi = i + 2, isiPanjang = panjang - 2;
            switch (penanda) {
                case 0xDB: bacaKuantisasi(isi, isiPanjang); break;
                case 0xC4: bacaHuffman(isi, isiPanjang); break;
                case 0xC0: case 0xC1: case 0xC2:
                    bacaSof(isi, penanda == 0xC2); break;
                case 0xC3: case 0xC5: case 0xC6: case 0xC7:
                case 0xC9: case 0xCA: case 0xCB:
                    throw new Exception("JPEG lossless/aritmetik "
                            + "belum didukung mesin sendiri");
                case 0xDD: restartInterval = u16(isi); break;
                case 0xEE:
                    if (isiPanjang >= 12 && teks(isi, 5).equals("Adobe"))
                        transformasiAdobe = d[isi + 11] & 0xFF;
                    break;
                case 0xDA: {
                    int sesudah = bacaPindai(isi, isiPanjang);
                    sudahPindai = true;
                    i = sesudah;
                    continue;
                }
                default: break; // APPn/COM/DNL dsb dilewati
            }
            i += panjang;
        }
        if (komponen == null || !sudahPindai)
            throw new Exception("JPEG tanpa data pindai");
        return rakit();
    }
    private int u16(int o) {
        return ((data[o] & 0xFF) << 8) | (data[o + 1] & 0xFF);
    }
    private String teks(int o, int n) {
        return new String(data, o, n,
                java.nio.charset.StandardCharsets.US_ASCII);
    }
    private void bacaKuantisasi(int isi, int panjang) throws Exception {
        int i = isi, akhir = isi + panjang;
        while (i < akhir) {
            int pq = (data[i] & 0xF0) >> 4, tq = data[i] & 0xF;
            i++;
            if (pq != 0) throw new Exception("JPEG 16-bit kuantisasi "
                    + "belum didukung");
            if (tq > 3 || i + 64 > akhir) throw new Exception("DQT rusak");
            int[] t = new int[64];
            for (int k = 0; k < 64; k++) t[k] = data[i + k] & 0xFF;
            tabelKuantisasi[tq] = t;
            i += 64;
        }
    }
    private void bacaHuffman(int isi, int panjang) throws Exception {
        int i = isi, akhir = isi + panjang;
        while (i < akhir) {
            int kelas = (data[i] & 0xF0) >> 4, id = data[i] & 0xF;
            i++;
            if (id > 3 || i + 16 > akhir) throw new Exception("DHT rusak");
            Huffman h = new Huffman();
            int total = 0;
            for (int k = 1; k <= 16; k++) {
                int jumlah = data[i + k - 1] & 0xFF;
                h.indeksAwal[k] = total;
                total += jumlah;
            }
            i += 16;
            if (i + total > akhir) throw new Exception("DHT terpotong");
            h.simbol = new int[total];
            for (int k = 0; k < total; k++) h.simbol[k] = data[i + k] & 0xFF;
            i += total;
            int kode = 0, indeks = 0;
            for (int k = 1; k <= 16; k++) {
                int jumlah = (k < 16 ? h.indeksAwal[k + 1] : total)
                        - h.indeksAwal[k];
                if (jumlah == 0) { h.kodeMaks[k] = -1; }
                else {
                    h.kodeMin[k] = kode;
                    h.kodeMaks[k] = kode + jumlah - 1;
                    kode += jumlah;
                }
                kode <<= 1;
                indeks += jumlah;
            }
            if (kelas == 0) huffDc[id] = h; else huffAc[id] = h;
        }
    }

    private void bacaSof(int isi, boolean prog) throws Exception {
        int bit = data[isi] & 0xFF;
        if (bit != 8) throw new Exception("JPEG " + bit
                + "-bit belum didukung mesin sendiri");
        tinggi = u16(isi + 1);
        lebar = u16(isi + 3);
        int jumlah = data[isi + 5] & 0xFF;
        if (lebar <= 0 || tinggi <= 0 || jumlah < 1 || jumlah > 4)
            throw new Exception("ukuran/komponen JPEG tidak wajar");
        progresif = prog ? 1 : 0;
        komponen = new Komponen[jumlah];
        int hMaks = 1, vMaks = 1;
        for (int k = 0; k < jumlah; k++) {
            Komponen c = new Komponen();
            c.id = data[isi + 6 + k * 3] & 0xFF;
            c.h = (data[isi + 7 + k * 3] & 0xF0) >> 4;
            c.v = data[isi + 7 + k * 3] & 0xF;
            c.tq = data[isi + 8 + k * 3] & 0xF;
            if (c.h < 1 || c.h > 4 || c.v < 1 || c.v > 4)
                throw new Exception("faktor sampling JPEG tidak wajar");
            hMaks = Math.max(hMaks, c.h);
            vMaks = Math.max(vMaks, c.v);
            komponen[k] = c;
        }
        int lebarPenuh = (lebar + 8 * hMaks - 1) / (8 * hMaks)
                * 8 * hMaks;
        int tinggiPenuh = (tinggi + 8 * vMaks - 1) / (8 * vMaks)
                * 8 * vMaks;
        for (Komponen c : komponen) {
            int wBidang = lebarPenuh * c.h / hMaks;
            int hBidang = tinggiPenuh * c.v / vMaks;
            c.lebarBlok = (wBidang + 7) / 8;
            c.tinggiBlok = (hBidang + 7) / 8;
            int wNyata = (lebar * c.h + hMaks - 1) / hMaks;
            int hNyata = (tinggi * c.v + vMaks - 1) / vMaks;
            c.lebarBlokNyata = (wNyata + 7) / 8;
            c.tinggiBlokNyata = (hNyata + 7) / 8;
            c.koef = new int[c.lebarBlok * c.tinggiBlok * 64];
        }
    }

    /** Baca satu SOS + data entropi; kembali posisi marker berikut. */
    private int bacaPindai(int isi, int panjang) throws Exception {
        int jumlah = data[isi] & 0xFF;
        Komponen[] aktif = new Komponen[jumlah];
        for (int k = 0; k < jumlah; k++) {
            int id = data[isi + 1 + k * 2] & 0xFF;
            int tabel = data[isi + 2 + k * 2] & 0xFF;
            for (Komponen c : komponen) if (c.id == id) aktif[k] = c;
            if (aktif[k] == null) throw new Exception("komponen SOS asing");
            aktif[k].td = (tabel & 0xF0) >> 4;
            aktif[k].ta = tabel & 0xF;
        }
        int ekor = isi + 1 + jumlah * 2;
        int ss = data[ekor] & 0xFF, se = data[ekor + 1] & 0xFF;
        int ah = (data[ekor + 2] & 0xF0) >> 4, al = data[ekor + 2] & 0xF;
        int awalData = isi + panjang;
        PembacaBit baca = new PembacaBit(data, awalData);
        for (Komponen c : komponen) c.dcPred = 0;
        int[] eobrun = {0};
        if (jumlah == 1) {
            Komponen c = aktif[0];
            int total = c.lebarBlokNyata * c.tinggiBlokNyata;
            for (int blok = 0; blok < total; blok++) {
                if (restartInterval > 0 && blok > 0
                        && blok % restartInterval == 0) {
                    lewatiRestart(baca); c.dcPred = 0; eobrun[0] = 0;
                }
                int bx = blok % c.lebarBlokNyata;
                int by = blok / c.lebarBlokNyata;
                dekodeBlok(baca, c, by * c.lebarBlok + bx,
                        ss, se, ah, al, eobrun);
            }
        } else {
            int hMaks = 1, vMaks = 1;
            for (Komponen c : komponen) {
                hMaks = Math.max(hMaks, c.h);
                vMaks = Math.max(vMaks, c.v);
            }
            int mcuX = (lebar + 8 * hMaks - 1) / (8 * hMaks);
            int mcuY = (tinggi + 8 * vMaks - 1) / (8 * vMaks);
            int mcu = 0;
            for (int my = 0; my < mcuY; my++)
                for (int mx = 0; mx < mcuX; mx++, mcu++) {
                    if (restartInterval > 0 && mcu > 0
                            && mcu % restartInterval == 0) {
                        lewatiRestart(baca);
                        for (Komponen c : komponen) c.dcPred = 0;
                        eobrun[0] = 0;
                    }
                    for (Komponen c : aktif)
                        for (int vy = 0; vy < c.v; vy++)
                            for (int hx = 0; hx < c.h; hx++) {
                                int bx = mx * c.h + hx, by = my * c.v + vy;
                                if (bx < c.lebarBlok && by < c.tinggiBlok)
                                    dekodeBlok(baca, c,
                                            by * c.lebarBlok + bx,
                                            ss, se, ah, al, eobrun);
                            }
                }
        }
        int i = Math.max(awalData, baca.pos - 2);
        while (i + 1 < data.length) {
            if ((data[i] & 0xFF) == 0xFF) {
                int m = data[i + 1] & 0xFF;
                if (m != 0x00 && m != 0xFF
                        && !(m >= 0xD0 && m <= 0xD7)) return i;
            }
            i++;
        }
        return data.length;
    }

    private void lewatiRestart(PembacaBit baca) {
        baca.sejajarkan();
        int i = Math.max(0, baca.pos - 2);
        while (i + 1 < data.length) {
            if ((data[i] & 0xFF) == 0xFF) {
                int m = data[i + 1] & 0xFF;
                if (m >= 0xD0 && m <= 0xD7) { baca.pos = i + 2; return; }
                if (m != 0x00 && m != 0xFF) { baca.pos = i; return; }
            }
            i++;
        }
        baca.pos = data.length;
    }

    private int dekodeHuffman(PembacaBit baca, Huffman h) throws Exception {
        if (h == null) throw new Exception("tabel Huffman JPEG hilang");
        int kode = 0;
        for (int panjang = 1; panjang <= 16; panjang++) {
            kode = (kode << 1) | baca.bit();
            if (h.kodeMaks[panjang] >= 0 && kode <= h.kodeMaks[panjang])
                return h.simbol[h.indeksAwal[panjang]
                        + kode - h.kodeMin[panjang]];
        }
        throw new Exception("kode Huffman JPEG tidak dikenal");
    }

    private static int terima(PembacaBit baca, int s) {
        if (s == 0) return 0;
        int v = baca.bitBanyak(s);
        if (v < (1 << (s - 1))) v -= (1 << s) - 1;
        return v;
    }

    private void dekodeBlok(PembacaBit baca, Komponen c, int blok,
            int ss, int se, int ah, int al, int[] eobrun) throws Exception {
        int[] koef = c.koef;
        int dasar = blok * 64;
        if (progresif == 0) {
            int s = dekodeHuffman(baca, huffDc[c.td]);
            c.dcPred += terima(baca, s);
            koef[dasar] = c.dcPred;
            int k = 1;
            while (k < 64) {
                int rs = dekodeHuffman(baca, huffAc[c.ta]);
                int r = rs >> 4, s2 = rs & 0xF;
                if (s2 == 0) {
                    if (r != 15) break;
                    k += 16;
                } else {
                    k += r;
                    if (k >= 64) break;
                    koef[dasar + k] = terima(baca, s2);
                    k++;
                }
            }
            return;
        }
        if (ss == 0) { // DC progresif
            if (ah == 0) {
                int s = dekodeHuffman(baca, huffDc[c.td]);
                c.dcPred += terima(baca, s);
                koef[dasar] = c.dcPred << al;
            } else if (baca.bit() == 1) {
                koef[dasar] |= 1 << al;
            }
            return;
        }
        // AC progresif, satu komponen.
        if (ah == 0) {
            if (eobrun[0] > 0) { eobrun[0]--; return; }
            int k = ss;
            while (k <= se) {
                int rs = dekodeHuffman(baca, huffAc[c.ta]);
                int r = rs >> 4, s = rs & 0xF;
                if (s == 0) {
                    if (r < 15) {
                        eobrun[0] = (1 << r) + (r > 0
                                ? baca.bitBanyak(r) : 0) - 1;
                        break;
                    }
                    k += 16;
                } else {
                    int nilai = terima(baca, s);
                    k += r;
                    if (k > se) break;
                    koef[dasar + k] = nilai << al;
                    k++;
                }
            }
        } else {
            if (eobrun[0] > 0) {
                eobrun[0]--;
                perbaikiKoef(baca, koef, dasar, ss, se, al, -1);
                return;
            }
            int k = ss;
            while (k <= se) {
                int rs = dekodeHuffman(baca, huffAc[c.ta]);
                int r = rs >> 4, s = rs & 0xF;
                if (s == 0) {
                    if (r < 15) {
                        eobrun[0] = (1 << r) + (r > 0
                                ? baca.bitBanyak(r) : 0) - 1;
                        perbaikiKoef(baca, koef, dasar, k, se, al, -1);
                        break;
                    }
                    int sisa = 16;
                    while (k <= se && sisa > 0) {
                        if (koef[dasar + k] != 0) perbaikiSatu(baca, koef,
                                dasar + k, al);
                        else sisa--;
                        k++;
                    }
                } else if (s == 1) {
                    int tanda = baca.bit() == 1 ? 1 : -1;
                    int sisa = r;
                    while (k <= se) {
                        if (koef[dasar + k] != 0) {
                            perbaikiSatu(baca, koef, dasar + k, al);
                        } else if (sisa == 0) {
                            koef[dasar + k] = tanda << al;
                            k++;
                            break;
                        } else sisa--;
                        k++;
                    }
                } else throw new Exception("simbol AC penyempurnaan rusak");
            }
        }
    }

    private void perbaikiKoef(PembacaBit baca, int[] koef, int dasar,
            int ss, int se, int al, int abaikan) {
        for (int k = ss; k <= se; k++)
            if (koef[dasar + k] != 0) perbaikiSatu(baca, koef, dasar + k, al);
    }

    private void perbaikiSatu(PembacaBit baca, int[] koef, int indeks, int al) {
        int bit = baca.bit();
        int v = koef[indeks];
        if (bit == 1 && (Math.abs(v) & (1 << al)) == 0)
            koef[indeks] = v > 0 ? v + (1 << al) : v - (1 << al);
    }

    private MesinGambarFormat.Gambar rakit() throws Exception {
        return MesinJpegRakit.rakit(komponen, lebar, tinggi,
                tabelKuantisasi, transformasiAdobe);
    }
}
