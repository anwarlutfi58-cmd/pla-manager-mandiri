package com.pla.manajermandiri.mesin;

import java.util.*;

/**
 * Dekoder masker MMR/G4 DjVu (Smmr) tulisan sendiri:
 * CCITT T.6 biasa dan bergaris, tabel kode MH T.4.
 */
final class MesinDokumenDjvuMmr {
    private MesinDokumenDjvuMmr() {}


// Tabel kode MH T.4; diturunkan terukur dari encoder alat VM
// (PIL/libtiff) untuk tiap panjang larian, bukan disalin.
private static final String[] PUTIH_AKHIR = {
        "00110101", "000111", "0111", "1000", "1011", "1100", "1110",
        "1111", "10011", "10100", "00111", "01000", "001000", "000011",
        "110100", "110101", "101010", "101011", "0100111", "0001100",
        "0001000", "0010111", "0000011", "0000100", "0101000", "0101011",
        "0010011", "0100100", "0011000", "00000010", "00000011",
        "00011010", "00011011", "00010010", "00010011", "00010100",
        "00010101", "00010110", "00010111", "00101000", "00101001",
        "00101010", "00101011", "00101100", "00101101", "00000100",
        "00000101", "00001010", "00001011", "01010010", "01010011",
        "01010100", "01010101", "00100100", "00100101", "01011000",
        "01011001", "01011010", "01011011", "01001010", "01001011",
        "00110010", "00110011", "00110100"};
private static final String[] HITAM_AKHIR = {
        "0000110111", "010", "11", "10", "011", "0011", "0010", "00011",
        "000101", "000100", "0000100", "0000101", "0000111", "00000100",
        "00000111", "000011000", "0000010111", "0000011000", "0000001000",
        "00001100111", "00001101000", "00001101100", "00000110111",
        "00000101000", "00000010111", "00000011000", "000011001010",
        "000011001011", "000011001100", "000011001101", "000001101000",
        "000001101001", "000001101010", "000001101011", "000011010010",
        "000011010011", "000011010100", "000011010101", "000011010110",
        "000011010111", "000001101100", "000001101101", "000011011010",
        "000011011011", "000001010100", "000001010101", "000001010110",
        "000001010111", "000001100100", "000001100101", "000001010010",
        "000001010011", "000000100100", "000000110111", "000000111000",
        "000000100111", "000000101000", "000001011000", "000001011001",
        "000000101011", "000000101100", "000001011010", "000001100110",
        "000001100111"};
private static final String[] PUTIH_BUAT = {
        "11011", "10010", "010111", "0110111", "00110110", "00110111",
        "01100100", "01100101", "01101000", "01100111", "011001100",
        "011001101", "011010010", "011010011", "011010100", "011010101",
        "011010110", "011010111", "011011000", "011011001", "011011010",
        "011011011", "010011000", "010011001", "010011010", "011000",
        "010011011"};
private static final String[] HITAM_BUAT = {
        "0000001111", "000011001000", "000011001001", "000001011011",
        "000000110011", "000000110100", "000000110101", "0000001101100",
        "0000001101101", "0000001001010", "0000001001011", "0000001001100",
        "0000001001101", "0000001110010", "0000001110011", "0000001110100",
        "0000001110101", "0000001110110", "0000001110111", "0000001010010",
        "0000001010011", "0000001010100", "0000001010101", "0000001011010",
        "0000001011011", "0000001100100", "0000001100101"};
private static final String[] UMUM_BUAT = {
        "00000001000", "00000001100", "00000001101", "000000010010",
        "000000010011", "000000010100", "000000010101", "000000010110",
        "000000010111", "000000011100", "000000011101", "000000011110",
        "000000011111"};

private static final class PembacaBitMmr {
    final byte[] d;
    int posBit;
    final int akhirBit;
    PembacaBitMmr(byte[] d, int mulai, int panjang) {
        this.d = d;
        this.posBit = mulai * 8;
        this.akhirBit = (mulai + panjang) * 8;
    }
    int bit() throws Exception {
        if (posBit >= akhirBit) throw new Exception("aliran MMR terpotong");
        int b = (d[posBit >>> 3] >>> (7 - (posBit & 7))) & 1;
        posBit++;
        return b;
    }
    /** Cocokkan kode awalan dari tabel; kembalikan indeks atau -1. */
    int cocok(String[] tabel) throws Exception {
        StringBuilder kode = new StringBuilder();
        for (int panjang = 1; panjang <= 13; panjang++) {
            kode.append((char) ('0' + bit()));
            for (int i = 0; i < tabel.length; i++)
                if (tabel[i].contentEquals(kode)) return i;
            boolean mungkin = false;
            for (String t : tabel)
                if (t.startsWith(kode.toString())) { mungkin = true; break; }
            if (!mungkin) return -1;
        }
        return -1;
    }
}

/**
 * Kepala Smmr: "MMR", bendera (bit1 bergaris, bit0 terbalik),
 * lebar/tinggi u16be, lalu aliran G4. Bentuk bergaris:
 * baris-per-garis u16be, lalu tiap garis [panjang u32be][data].
 */
static MesinGambarFormat.Gambar dekode(byte[] isi) throws Exception {
    if (isi.length < 8 || isi[0] != 'M' || isi[1] != 'M' || isi[2] != 'R')
        throw new Exception("kepala Smmr MMR tidak terbaca");
    int bendera = isi[3] & 0xFF;
    int lebar = MesinDokumenUtil.be16(isi, 4);
    int tinggi = MesinDokumenUtil.be16(isi, 6);
    if (lebar <= 0 || tinggi <= 0 || (long) lebar * tinggi > 60_000_000L)
        throw new Exception("ukuran MMR tidak wajar");
    MesinGambarFormat.Gambar g =
            new MesinGambarFormat.Gambar(lebar, tinggi);
    Arrays.fill(g.argb, 0xFFFFFFFF);
    boolean terbalik = (bendera & 1) != 0;
    if ((bendera & 2) == 0) {
        dekodeG4(new PembacaBitMmr(isi, 8, isi.length - 8),
                g, 0, tinggi, terbalik);
    } else {
        if (isi.length < 10) throw new Exception("Smmr bergaris terpotong");
        int perGaris = MesinDokumenUtil.be16(isi, 8);
        int p = 10, baris = 0;
        while (baris < tinggi && p + 4 <= isi.length) {
            int panjang = (int) MesinDokumenUtil.be32(isi, p);
            p += 4;
            if (panjang < 0 || p + panjang > isi.length)
                throw new Exception("garis Smmr terpotong");
            int jumlah = Math.min(perGaris, tinggi - baris);
            dekodeG4(new PembacaBitMmr(isi, p, panjang),
                    g, baris, jumlah, terbalik);
            p += panjang;
            baris += jumlah;
        }
    }
    return g;
}

/**
 * Dekode G4 (CCITT T.6): tiap baris menurut baris acuan di
 * atasnya. a0 adalah awal larian kini dan hitam warnanya;
 * b1 unsur berubah acuan pertama sesudah a0 yang warnanya
 * berlawanan, b2 unsur berubah berikutnya. Warna mulai
 * putih; bendera terbalik menukar arti hitam/putih aliran.
 */
private static void dekodeG4(PembacaBitMmr bit,
                             MesinGambarFormat.Gambar g,
                             int barisMulai, int jumlahBaris,
                             boolean terbalik) throws Exception {
    int lebar = g.lebar;
    boolean[] acuan = new boolean[lebar]; // true = hitam
    for (int r = 0; r < jumlahBaris; r++) {
        boolean[] kini = new boolean[lebar];
        int a0 = 0;
        boolean hitam = false;
        int pengaman = 0;
        while (a0 < lebar) {
            if (++pengaman > lebar * 4 + 100)
                throw new Exception("aliran MMR tidak maju");
            int b1 = unsurBerubah(acuan, a0, hitam);
            int b2 = b1 >= lebar ? lebar
                    : unsurBerubah(acuan, b1, !hitam);
            String kode = "";
            int mode = -1; // 0 lulus, 1 mendatar, 2 tegak (geser)
            int geser = 0;
            while (mode < 0) {
                kode += (char) ('0' + bit.bit());
                switch (kode) {
                    case "0001": mode = 0; break;
                    case "001": mode = 1; break;
                    case "1": mode = 2; geser = 0; break;
                    case "011": mode = 2; geser = 1; break;
                    case "010": mode = 2; geser = -1; break;
                    case "000011": mode = 2; geser = 2; break;
                    case "000010": mode = 2; geser = -2; break;
                    case "0000011": mode = 2; geser = 3; break;
                    case "0000010": mode = 2; geser = -3; break;
                    default:
                        if (kode.length() > 7
                                || kode.equals("0000000"))
                            throw new Exception(
                                    "kode MMR tidak dikenal " + kode);
                }
            }
            if (mode == 0) { // lulus: larian kini sampai b2
                isiRentang(kini, a0, b2, hitam);
                a0 = b2;
            } else if (mode == 1) { // mendatar: dua larian MH
                int larian1 = larian(bit, hitam);
                int larian2 = larian(bit, !hitam);
                isiRentang(kini, a0, a0 + larian1, hitam);
                isiRentang(kini, a0 + larian1,
                        a0 + larian1 + larian2, !hitam);
                a0 = a0 + larian1 + larian2;
            } else { // tegak: unsur berubah berikut a1 = b1+geser
                int a1 = b1 + geser;
                if (a1 < a0 || a1 > lebar)
                    throw new Exception("posisi tegak MMR di luar baris");
                isiRentang(kini, a0, a1, hitam);
                a0 = a1;
                hitam = !hitam;
            }
        }
        int y = barisMulai + r;
        for (int x = 0; x < lebar; x++) {
            boolean pikselHitam = kini[x] != terbalik;
            g.argb[y * lebar + x] =
                    pikselHitam ? 0xFF000000 : 0xFFFFFFFF;
        }
        acuan = kini;
    }
}

private static void isiRentang(boolean[] baris, int dari, int sampai,
                               boolean hitam) {
    for (int x = Math.max(0, dari);
         x < Math.min(baris.length, sampai); x++)
        baris[x] = hitam;
}

/**
 * Unsur berubah acuan pertama sesudah a0 yang warnanya
 * berlawanan dari warna kini. Di awal baris (a0=0) unsur
 * berubah di x=0 ikut dihitung karena sebelum baris dianggap
 * putih khayalan. Mengembalikan lebar bila tidak ada.
 */
private static int unsurBerubah(boolean[] acuan, int a0, boolean hitam) {
    for (int x = a0; x < acuan.length; x++) {
        boolean berubah = x == 0 ? acuan[0] : acuan[x] != acuan[x - 1];
        if (!berubah) continue;
        if (x == a0 && a0 != 0) continue;
        if (acuan[x] != hitam) return x;
    }
    return acuan.length;
}

/** Satu larian MH: kode buat (boleh berulang) + kode akhir. */
private static int larian(PembacaBitMmr bit, boolean hitam)
        throws Exception {
    int total = 0;
    while (true) {
        // Coba semua tabel dengan mengintip: baca kode terpanjang
        // yang cocok di salah satu tabel memakai salinan posisi.
        int simpan = bit.posBit;
        int akhir = bit.cocok(hitam ? HITAM_AKHIR : PUTIH_AKHIR);
        if (akhir >= 0) return total + akhir;
        bit.posBit = simpan;
        int buat = bit.cocok(hitam ? HITAM_BUAT : PUTIH_BUAT);
        if (buat >= 0) { total += (buat + 1) * 64; continue; }
        bit.posBit = simpan;
        int umum = bit.cocok(UMUM_BUAT);
        if (umum >= 0) { total += 1792 + umum * 64; continue; }
        throw new Exception("kode larian MMR tidak dikenal");
    }
}
}
