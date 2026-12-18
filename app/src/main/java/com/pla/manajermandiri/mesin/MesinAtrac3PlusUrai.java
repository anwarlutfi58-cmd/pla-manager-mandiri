package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;

/**
 * Pengurai bitstream satu satuan kanal ATRAC3+ tulisan
 * sendiri: panjang kata unit kuantisasi, faktor skala,
 * indeks tabel kode dan spektrum Huffman (di
 * MesinAtrac3PlusSpektrum), bendera subband, bentuk
 * jendela, lalu gain/nada dan info derau global.
 */
final class MesinAtrac3PlusUrai {
    private MesinAtrac3PlusUrai() {}

    static void urai(MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Satuan s, int jumlahKanal)
            throws IOException {
        s.jumlahQu = bit.ambil(5) + 1;
        if (s.jumlahQu > 28 && s.jumlahQu < 32)
            throw new IOException("ATRAC3+ rusak: jumlah unit "
                    + "kuantisasi " + s.jumlahQu);
        s.bisu = bit.ambil1() != 0;
        uraiPanjangKata(bit, s, jumlahKanal);
        s.jumlahSubband = MesinAtrac3PlusKeadaan.tabel(
                MesinAtrac3PlusTabel.QU_SUBBAND
                        + s.jumlahQu - 1) + 1;
        s.subbandTerkode = s.quTerpakai > 0
                ? MesinAtrac3PlusKeadaan.tabel(
                        MesinAtrac3PlusTabel.QU_SUBBAND
                                + s.quTerpakai - 1) + 1 : 0;
        uraiFaktorSkala(bit, s, jumlahKanal);
        MesinAtrac3PlusSpektrum.uraiIndeksTabel(bit, s, jumlahKanal);
        MesinAtrac3PlusSpektrum.uraiSpektrum(bit, s, jumlahKanal);
        if (jumlahKanal == 2) {
            benderaSubband(bit, s.tukarKanal, s.subbandTerkode);
            benderaSubband(bit, s.balikKoef, s.subbandTerkode);
        }
        for (int ch = 0; ch < jumlahKanal; ch++)
            benderaSubband(bit, s.kanal[ch].jendela(),
                    s.jumlahSubband);
        MesinAtrac3PlusGain.uraiGain(bit, s, jumlahKanal);
        MesinAtrac3PlusNada.uraiNada(bit, s, jumlahKanal);
        s.adaDerau = bit.ambil1() != 0;
        if (s.adaDerau) {
            s.tingkatDerau = bit.ambil(4);
            s.tabelDerau = bit.ambil(4);
        }
    }

    private static void jumlahTerkode(
            MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Satuan s,
            MesinAtrac3PlusKeadaan.Kanal k) throws IOException {
        k.modeIsi = bit.ambil(2);
        if (k.modeIsi == 0) {
            k.jumlahTerkode = s.jumlahQu;
        } else {
            k.jumlahTerkode = bit.ambil(5);
            if (k.jumlahTerkode > s.jumlahQu)
                throw new IOException("ATRAC3+ rusak: unit "
                        + "terkode melebihi jumlah unit");
            if (k.modeIsi == 3)
                k.titikBelah = bit.ambil(2) + (k.nomor << 1) + 1;
        }
    }

    private static void tambahBobotPanjang(
            MesinAtrac3PlusKeadaan.Satuan s,
            MesinAtrac3PlusKeadaan.Kanal k, int indeksBobot)
            throws IOException {
        int awal = MesinAtrac3PlusTabel.WL_BOBOT
                + (k.nomor * 3 + indeksBobot - 1) * 32;
        for (int i = 0; i < s.jumlahQu; i++) {
            k.panjangKata[i] += MesinAtrac3PlusKeadaan
                    .tabelBertanda(awal + i);
            if (k.panjangKata[i] < 0 || k.panjangKata[i] > 7)
                throw new IOException("ATRAC3+ rusak: panjang "
                        + "kata di luar 0..7");
        }
    }

    private static void bukaBentuk(int nilaiAwal, int bentukPos,
            int[] tujuan, int jumlah) {
        if (jumlah <= 0) return;
        tujuan[0] = tujuan[1] = tujuan[2] = nilaiAwal;
        for (int i = 3; i < jumlah; i++) {
            int segmen = MesinAtrac3PlusKeadaan.tabel(
                    MesinAtrac3PlusTabel.QU_SEGMEN + i);
            tujuan[i] = nilaiAwal - MesinAtrac3PlusKeadaan
                    .tabelBertanda(bentukPos + segmen - 1);
        }
    }

    private static void uraiPanjangKata(
            MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Satuan s, int jumlahKanal)
            throws IOException {
        for (int ch = 0; ch < jumlahKanal; ch++) {
            MesinAtrac3PlusKeadaan.Kanal k = s.kanal[ch];
            MesinAtrac3PlusKeadaan.Kanal acuan = s.kanal[0];
            Arrays.fill(k.panjangKata, 0);
            k.modeIsi = 0;
            int indeksBobot = 0;
            switch (bit.ambil(2)) {
                case 0:
                    for (int i = 0; i < s.jumlahQu; i++)
                        k.panjangKata[i] = bit.ambil(3);
                    break;
                case 1:
                    if (ch != 0) {
                        jumlahTerkode(bit, s, k);
                        if (k.jumlahTerkode > 0) {
                            MesinAtrac3PlusKeadaan.Huffman h =
                                    MesinAtrac3PlusKeadaan
                                            .HUFF_WL[bit.ambil(2)];
                            for (int i = 0;
                                    i < k.jumlahTerkode; i++)
                                k.panjangKata[i] =
                                        (acuan.panjangKata[i]
                                                + h.dekode(bit)) & 7;
                        }
                    } else {
                        indeksBobot = bit.ambil(2);
                        jumlahTerkode(bit, s, k);
                        if (k.jumlahTerkode > 0) {
                            int pos = bit.ambil(5);
                            if (pos > k.jumlahTerkode)
                                throw new IOException(
                                        "ATRAC3+ rusak: posisi "
                                                + "panjang kata");
                            int bitDelta = bit.ambil(2);
                            int min = bit.ambil(3);
                            for (int i = 0; i < pos; i++)
                                k.panjangKata[i] = bit.ambil(3);
                            for (int i = pos;
                                    i < k.jumlahTerkode; i++)
                                k.panjangKata[i] = (min
                                        + bit.ambil(bitDelta)) & 7;
                        }
                    }
                    break;
                case 2:
                    jumlahTerkode(bit, s, k);
                    if (ch != 0 && k.jumlahTerkode > 0) {
                        MesinAtrac3PlusKeadaan.Huffman h =
                                MesinAtrac3PlusKeadaan
                                        .HUFF_WL[bit.ambil(2)];
                        k.panjangKata[0] = (acuan.panjangKata[0]
                                + h.dekode(bit)) & 7;
                        for (int i = 1; i < k.jumlahTerkode; i++) {
                            int beda = acuan.panjangKata[i]
                                    - acuan.panjangKata[i - 1];
                            k.panjangKata[i] =
                                    (k.panjangKata[i - 1] + beda
                                            + h.dekode(bit)) & 7;
                        }
                    } else if (k.jumlahTerkode > 0) {
                        int bendera = bit.ambil1();
                        MesinAtrac3PlusKeadaan.Huffman h =
                                MesinAtrac3PlusKeadaan
                                        .HUFF_WL[bit.ambil1()];
                        int awal = bit.ambil(3);
                        int bentuk = MesinAtrac3PlusTabel.WL_BENTUK
                                + (awal * 16 + bit.ambil(4)) * 9;
                        bukaBentuk(awal, bentuk, k.panjangKata,
                                k.jumlahTerkode);
                        if (bendera == 0) {
                            for (int i = 0;
                                    i < k.jumlahTerkode; i++)
                                k.panjangKata[i] =
                                        (k.panjangKata[i]
                                                + h.dekode(bit)) & 7;
                        } else {
                            int i = 0;
                            for (; i < (k.jumlahTerkode & -2);
                                    i += 2) {
                                if (bit.ambil1() == 0) {
                                    k.panjangKata[i] =
                                            (k.panjangKata[i]
                                                    + h.dekode(bit))
                                                    & 7;
                                    k.panjangKata[i + 1] =
                                            (k.panjangKata[i + 1]
                                                    + h.dekode(bit))
                                                    & 7;
                                }
                            }
                            if ((k.jumlahTerkode & 1) != 0)
                                k.panjangKata[i] =
                                        (k.panjangKata[i]
                                                + h.dekode(bit)) & 7;
                        }
                    }
                    break;
                default:
                    indeksBobot = bit.ambil(2);
                    jumlahTerkode(bit, s, k);
                    if (k.jumlahTerkode > 0) {
                        MesinAtrac3PlusKeadaan.Huffman h =
                                MesinAtrac3PlusKeadaan
                                        .HUFF_WL[bit.ambil(2)];
                        k.panjangKata[0] = bit.ambil(3);
                        for (int i = 1; i < k.jumlahTerkode; i++)
                            k.panjangKata[i] =
                                    (k.panjangKata[i - 1]
                                            + h.dekode(bit)) & 7;
                    }
                    break;
            }
            if (k.modeIsi == 2) {
                for (int i = k.jumlahTerkode; i < s.jumlahQu; i++)
                    k.panjangKata[i] = ch != 0 ? bit.ambil1() : 1;
            } else if (k.modeIsi == 3) {
                int pos = ch != 0
                        ? k.jumlahTerkode + k.titikBelah
                        : s.jumlahQu - k.titikBelah;
                pos = Math.min(pos, 32);
                for (int i = k.jumlahTerkode; i < pos; i++)
                    k.panjangKata[i] = 1;
            }
            if (indeksBobot != 0)
                tambahBobotPanjang(s, k, indeksBobot);
        }
        int i = s.jumlahQu - 1;
        for (; i >= 0; i--)
            if (s.kanal[0].panjangKata[i] != 0
                    || (jumlahKanal == 2
                            && s.kanal[1].panjangKata[i] != 0))
                break;
        s.quTerpakai = i + 1;
    }

    private static void kurangBobotSf(
            MesinAtrac3PlusKeadaan.Satuan s,
            MesinAtrac3PlusKeadaan.Kanal k, int indeksBobot)
            throws IOException {
        int awal = MesinAtrac3PlusTabel.SF_BOBOT
                + (indeksBobot - 1) * 32;
        for (int i = 0; i < s.quTerpakai; i++) {
            k.indeksSf[i] -= MesinAtrac3PlusKeadaan
                    .tabelBertanda(awal + i);
            if (k.indeksSf[i] < 0 || k.indeksSf[i] > 63)
                throw new IOException("ATRAC3+ rusak: indeks "
                        + "faktor skala di luar 0..63");
        }
    }

    private static void bukaBentukSf(
            MesinAtrac3PlusKeadaan.Bit bit, int[] tujuan,
            int jumlah) throws IOException {
        int awal = bit.ambil(6);
        int bentuk = MesinAtrac3PlusTabel.SF_BENTUK
                + bit.ambil(6) * 9;
        bukaBentuk(awal, bentuk, tujuan, jumlah);
    }

    private static void uraiFaktorSkala(
            MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Satuan s, int jumlahKanal)
            throws IOException {
        if (s.quTerpakai == 0) return;
        for (int ch = 0; ch < jumlahKanal; ch++) {
            MesinAtrac3PlusKeadaan.Kanal k = s.kanal[ch];
            MesinAtrac3PlusKeadaan.Kanal acuan = s.kanal[0];
            Arrays.fill(k.indeksSf, 0);
            int indeksBobot = 0;
            switch (bit.ambil(2)) {
                case 0:
                    for (int i = 0; i < s.quTerpakai; i++)
                        k.indeksSf[i] = bit.ambil(6);
                    break;
                case 1:
                    if (ch != 0) {
                        MesinAtrac3PlusKeadaan.Huffman h =
                                MesinAtrac3PlusKeadaan
                                        .HUFF_SF[bit.ambil(2)];
                        for (int i = 0; i < s.quTerpakai; i++)
                            k.indeksSf[i] = (acuan.indeksSf[i]
                                    + h.dekode(bit)) & 63;
                    } else {
                        indeksBobot = bit.ambil(2);
                        if (indeksBobot == 3) {
                            bukaBentukSf(bit, k.indeksSf,
                                    s.quTerpakai);
                            int panjang = bit.ambil(5);
                            int bitDelta = bit.ambil(2);
                            int min = bit.ambil(4) - 7;
                            for (int i = 0; i < panjang; i++)
                                k.indeksSf[i] = (k.indeksSf[i]
                                        + bit.ambil(4) - 7) & 63;
                            for (int i = panjang;
                                    i < s.quTerpakai; i++)
                                k.indeksSf[i] = (k.indeksSf[i]
                                        + min
                                        + bit.ambil(bitDelta)) & 63;
                        } else {
                            int panjang = bit.ambil(5);
                            int bitDelta = bit.ambil(3);
                            int min = bit.ambil(6);
                            if (panjang > s.quTerpakai
                                    || bitDelta == 7)
                                throw new IOException(
                                        "ATRAC3+ rusak: parameter "
                                                + "faktor skala");
                            for (int i = 0; i < panjang; i++)
                                k.indeksSf[i] = bit.ambil(6);
                            for (int i = panjang;
                                    i < s.quTerpakai; i++)
                                k.indeksSf[i] = (min
                                        + bit.ambil(bitDelta)) & 63;
                        }
                    }
                    break;
                case 2:
                    if (ch != 0) {
                        MesinAtrac3PlusKeadaan.Huffman h =
                                MesinAtrac3PlusKeadaan
                                        .HUFF_SF[bit.ambil(2)];
                        k.indeksSf[0] = (acuan.indeksSf[0]
                                + h.dekode(bit)) & 63;
                        for (int i = 1; i < s.quTerpakai; i++) {
                            int beda = acuan.indeksSf[i]
                                    - acuan.indeksSf[i - 1];
                            k.indeksSf[i] = (k.indeksSf[i - 1]
                                    + beda + h.dekode(bit)) & 63;
                        }
                    } else {
                        MesinAtrac3PlusKeadaan.Huffman h =
                                MesinAtrac3PlusKeadaan
                                        .HUFF_SF[bit.ambil(2) + 4];
                        bukaBentukSf(bit, k.indeksSf,
                                s.quTerpakai);
                        for (int i = 0; i < s.quTerpakai; i++)
                            k.indeksSf[i] = (k.indeksSf[i]
                                    + MesinAtrac3PlusKeadaan
                                            .tandaLebar(
                                                    h.dekode(bit), 4))
                                    & 63;
                    }
                    break;
                default:
                    if (ch != 0) {
                        System.arraycopy(acuan.indeksSf, 0,
                                k.indeksSf, 0, s.quTerpakai);
                    } else {
                        indeksBobot = bit.ambil(2);
                        int pilih = bit.ambil(2);
                        if (indeksBobot == 3) {
                            MesinAtrac3PlusKeadaan.Huffman h =
                                    MesinAtrac3PlusKeadaan
                                            .HUFF_SF[pilih + 4];
                            bukaBentukSf(bit, k.indeksSf,
                                    s.quTerpakai);
                            int beda = (bit.ambil(4) + 56) & 63;
                            k.indeksSf[0] =
                                    (k.indeksSf[0] + beda) & 63;
                            for (int i = 1; i < s.quTerpakai; i++) {
                                beda = (beda
                                        + MesinAtrac3PlusKeadaan
                                                .tandaLebar(
                                                        h.dekode(bit),
                                                        4)) & 63;
                                k.indeksSf[i] =
                                        (beda + k.indeksSf[i]) & 63;
                            }
                        } else {
                            MesinAtrac3PlusKeadaan.Huffman h =
                                    MesinAtrac3PlusKeadaan
                                            .HUFF_SF[pilih];
                            k.indeksSf[0] = bit.ambil(6);
                            for (int i = 1; i < s.quTerpakai; i++)
                                k.indeksSf[i] =
                                        (k.indeksSf[i - 1]
                                                + h.dekode(bit)) & 63;
                        }
                    }
                    break;
            }
            if (indeksBobot != 0 && indeksBobot < 3)
                kurangBobotSf(s, k, indeksBobot);
        }
    }

    static void benderaSubband(MesinAtrac3PlusKeadaan.Bit bit,
            int[] keluar, int jumlah) throws IOException {
        Arrays.fill(keluar, 0, jumlah, 0);
        if (bit.ambil1() != 0) {
            if (bit.ambil1() != 0) {
                for (int i = 0; i < jumlah; i++)
                    keluar[i] = bit.ambil1();
            } else {
                Arrays.fill(keluar, 0, jumlah, 1);
            }
        }
    }
}
