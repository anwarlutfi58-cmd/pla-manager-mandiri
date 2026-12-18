package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;

/**
 * Pengurai indeks tabel kode dan spektrum Huffman
 * ATRAC3+ tulisan sendiri, termasuk klon spektrum kanal
 * master dan tingkat kompensasi daya per kanal.
 */
final class MesinAtrac3PlusSpektrum {
    private MesinAtrac3PlusSpektrum() {}

    private static final int DAYA_MATI = 15;

    private static int jumlahNilaiTabel(
            MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Satuan s) throws IOException {
        if (bit.ambil1() != 0) {
            int n = bit.ambil(5);
            if (n > s.quTerpakai)
                throw new IOException("ATRAC3+ rusak: indeks "
                        + "tabel melebihi unit terpakai");
            return n;
        }
        return s.quTerpakai;
    }

    static void uraiIndeksTabel(
            MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Satuan s, int jumlahKanal)
            throws IOException {
        if (s.quTerpakai == 0) return;
        s.tabelPenuh = bit.ambil1() != 0;
        int masker = s.tabelPenuh ? 7 : 3;
        for (int ch = 0; ch < jumlahKanal; ch++) {
            MesinAtrac3PlusKeadaan.Kanal k = s.kanal[ch];
            MesinAtrac3PlusKeadaan.Kanal acuan = s.kanal[0];
            Arrays.fill(k.indeksTabel, 0);
            k.jenisTabel = bit.ambil1();
            int mode = bit.ambil(2);
            if (mode == 3 && ch == 0) continue;
            int jumlah = jumlahNilaiTabel(bit, s);
            MesinAtrac3PlusKeadaan.Huffman h = null;
            MesinAtrac3PlusKeadaan.Huffman hDelta = null;
            if (mode == 1) {
                h = MesinAtrac3PlusKeadaan.HUFF_CT[
                        s.tabelPenuh ? 1 : 0];
            } else if (mode == 2) {
                h = MesinAtrac3PlusKeadaan.HUFF_CT[
                        s.tabelPenuh ? 1 : 0];
                hDelta = MesinAtrac3PlusKeadaan.HUFF_CT[
                        s.tabelPenuh ? 2 : 0];
            } else if (mode == 3) {
                h = MesinAtrac3PlusKeadaan.HUFF_CT[
                        s.tabelPenuh ? 3 : 0];
            }
            int pred = 0;
            for (int i = 0; i < jumlah; i++) {
                if (k.panjangKata[i] != 0) {
                    int v;
                    if (mode == 0) {
                        v = bit.ambil(s.tabelPenuh ? 3 : 2);
                    } else if (mode == 1) {
                        v = h.dekode(bit);
                    } else if (mode == 2) {
                        v = i == 0 ? h.dekode(bit)
                                : (pred + hDelta.dekode(bit))
                                        & masker;
                        pred = v;
                    } else {
                        v = (acuan.indeksTabel[i]
                                + h.dekode(bit)) & masker;
                    }
                    k.indeksTabel[i] = v;
                } else if (ch != 0
                        && acuan.panjangKata[i] != 0) {
                    k.indeksTabel[i] = bit.ambil1();
                }
            }
        }
    }

    private static void uraiSpektrumQu(
            MesinAtrac3PlusKeadaan.Bit bit, int tabPos,
            MesinAtrac3PlusKeadaan.Huffman h, int[] keluar,
            int mulai, int jumlah) throws IOException {
        int grup = MesinAtrac3PlusKeadaan.tabel(tabPos);
        int koef = MesinAtrac3PlusKeadaan.tabel(tabPos + 1);
        int lebar = MesinAtrac3PlusKeadaan.tabel(tabPos + 2);
        boolean bertanda = MesinAtrac3PlusKeadaan
                .tabel(tabPos + 3) != 0;
        int pos = 0;
        while (pos < jumlah) {
            if (grup == 1 || bit.ambil1() != 0) {
                for (int j = 0; j < grup; j++) {
                    int v = h.dekode(bit);
                    for (int i = 0; i < koef; i++) {
                        int cf = v & ((1 << lebar) - 1);
                        if (bertanda) {
                            cf = MesinAtrac3PlusKeadaan
                                    .tandaLebar(cf, lebar);
                        } else if (cf != 0 && bit.ambil1() != 0) {
                            cf = -cf;
                        }
                        if (mulai + pos < keluar.length)
                            keluar[mulai + pos] = cf;
                        pos++;
                        v >>= lebar;
                    }
                }
            } else {
                pos += grup * koef;
            }
        }
    }

    static void uraiSpektrum(
            MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Satuan s, int jumlahKanal)
            throws IOException {
        for (int ch = 0; ch < jumlahKanal; ch++) {
            MesinAtrac3PlusKeadaan.Kanal k = s.kanal[ch];
            Arrays.fill(k.spektrum, 0);
            Arrays.fill(k.tingkatDaya, DAYA_MATI);
            for (int qu = 0; qu < s.quTerpakai; qu++) {
                int mulai = MesinAtrac3PlusKeadaan
                        .POS_SPEKTRUM[qu];
                int jumlah = MesinAtrac3PlusKeadaan
                        .POS_SPEKTRUM[qu + 1] - mulai;
                int panjang = k.panjangKata[qu];
                int tabelKode = k.indeksTabel[qu];
                if (panjang != 0) {
                    if (!s.tabelPenuh) {
                        int pos = MesinAtrac3PlusTabel.CT_TERBATAS
                                + (k.jenisTabel * 7 + panjang - 1)
                                        * 4 + tabelKode;
                        tabelKode = MesinAtrac3PlusKeadaan
                                .tabel(pos);
                    }
                    int indeks = (k.jenisTabel * 8 + tabelKode)
                            * 7 + panjang - 1;
                    uraiSpektrumQu(bit,
                            MesinAtrac3PlusTabel.SPEC_TAB
                                    + indeks * 4,
                            MesinAtrac3PlusKeadaan
                                    .HUFF_SPEC[indeks],
                            k.spektrum, mulai, jumlah);
                } else if (ch != 0
                        && s.kanal[0].panjangKata[qu] != 0
                        && tabelKode == 0) {
                    System.arraycopy(s.kanal[0].spektrum, mulai,
                            k.spektrum, mulai, jumlah);
                    k.panjangKata[qu] =
                            s.kanal[0].panjangKata[qu];
                }
            }
            if (s.quTerpakai > 2) {
                int jumlah = MesinAtrac3PlusKeadaan.tabel(
                        MesinAtrac3PlusTabel.GRUP_DAYA
                                + s.subbandTerkode - 1);
                for (int i = 0; i < jumlah; i++)
                    k.tingkatDaya[i] = bit.ambil(4);
            }
        }
    }

}
