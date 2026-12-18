package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Pengurai kontrol gain ATRAC3+ tulisan sendiri: jumlah
 * titik, tingkat, lalu lokasi per subband. Nada GHA di
 * MesinAtrac3PlusNada.
 */
final class MesinAtrac3PlusGain {
    private MesinAtrac3PlusGain() {}

    // ===== Kontrol gain =====

    static void uraiGain(MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Satuan s, int jumlahKanal)
            throws IOException {
        for (int ch = 0; ch < jumlahKanal; ch++) {
            MesinAtrac3PlusKeadaan.Kanal k = s.kanal[ch];
            for (MesinAtrac3PlusKeadaan.Gain g : k.gainKini())
                g.kosongkan();
            if (bit.ambil1() != 0) {
                int terkode = bit.ambil(4) + 1;
                k.jumlahSubbandGain = bit.ambil1() != 0
                        ? bit.ambil(4) + 1 : terkode;
                jumlahTitik(bit, s, ch, terkode);
                tingkat(bit, s, ch, terkode);
                lokasi(bit, s, ch, terkode);
                for (int sb = terkode;
                        sb < k.jumlahSubbandGain; sb++)
                    k.gainKini()[sb]
                            .salinDari(k.gainKini()[sb - 1]);
            } else {
                k.jumlahSubbandGain = 0;
            }
        }
    }

    private static void jumlahTitik(
            MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Satuan s, int ch, int band)
            throws IOException {
        MesinAtrac3PlusKeadaan.Kanal k = s.kanal[ch];
        MesinAtrac3PlusKeadaan.Kanal acuan = s.kanal[0];
        switch (bit.ambil(2)) {
            case 0:
                for (int i = 0; i < band; i++)
                    k.gainKini()[i].jumlah = bit.ambil(3);
                break;
            case 1:
                for (int i = 0; i < band; i++)
                    k.gainKini()[i].jumlah =
                            MesinAtrac3PlusKeadaan.HUFF_GAIN[0]
                                    .dekode(bit);
                break;
            case 2:
                if (ch != 0) {
                    for (int i = 0; i < band; i++)
                        k.gainKini()[i].jumlah =
                                (acuan.gainKini()[i].jumlah
                                        + MesinAtrac3PlusKeadaan
                                                .HUFF_GAIN[1]
                                                .dekode(bit)) & 7;
                } else {
                    k.gainKini()[0].jumlah =
                            MesinAtrac3PlusKeadaan.HUFF_GAIN[0]
                                    .dekode(bit);
                    for (int i = 1; i < band; i++)
                        k.gainKini()[i].jumlah =
                                (k.gainKini()[i - 1].jumlah
                                        + MesinAtrac3PlusKeadaan
                                                .HUFF_GAIN[1]
                                                .dekode(bit)) & 7;
                }
                break;
            default:
                if (ch != 0) {
                    for (int i = 0; i < band; i++)
                        k.gainKini()[i].jumlah =
                                acuan.gainKini()[i].jumlah;
                } else {
                    int bitDelta = bit.ambil(2);
                    int min = bit.ambil(3);
                    for (int i = 0; i < band; i++) {
                        k.gainKini()[i].jumlah =
                                min + bit.ambil(bitDelta);
                        if (k.gainKini()[i].jumlah > 7)
                            throw new IOException(
                                    "ATRAC3+ rusak: titik gain");
                    }
                }
                break;
        }
    }

    private static void tingkatMode1Master(
            MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Gain g) throws IOException {
        if (g.jumlah > 0)
            g.tingkat[0] = MesinAtrac3PlusKeadaan.HUFF_GAIN[2]
                    .dekode(bit);
        for (int i = 1; i < g.jumlah; i++)
            g.tingkat[i] = (g.tingkat[i - 1]
                    + MesinAtrac3PlusKeadaan.HUFF_GAIN[3]
                            .dekode(bit)) & 15;
    }

    private static void tingkatKlonMaster(
            MesinAtrac3PlusKeadaan.Gain tujuan,
            MesinAtrac3PlusKeadaan.Gain acuan) {
        for (int i = 0; i < tujuan.jumlah; i++)
            tujuan.tingkat[i] = i >= acuan.jumlah ? 7
                    : acuan.tingkat[i];
    }

    private static void tingkat(MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Satuan s, int ch, int band)
            throws IOException {
        MesinAtrac3PlusKeadaan.Kanal k = s.kanal[ch];
        MesinAtrac3PlusKeadaan.Kanal acuan = s.kanal[0];
        switch (bit.ambil(2)) {
            case 0:
                for (int sb = 0; sb < band; sb++)
                    for (int i = 0;
                            i < k.gainKini()[sb].jumlah; i++)
                        k.gainKini()[sb].tingkat[i] =
                                bit.ambil(4);
                break;
            case 1:
                if (ch != 0) {
                    for (int sb = 0; sb < band; sb++)
                        for (int i = 0;
                                i < k.gainKini()[sb].jumlah; i++) {
                            int pred = i >= acuan.gainKini()[sb]
                                    .jumlah ? 7
                                    : acuan.gainKini()[sb]
                                            .tingkat[i];
                            k.gainKini()[sb].tingkat[i] = (pred
                                    + MesinAtrac3PlusKeadaan
                                            .HUFF_GAIN[5]
                                            .dekode(bit)) & 15;
                        }
                } else {
                    for (int sb = 0; sb < band; sb++)
                        tingkatMode1Master(bit, k.gainKini()[sb]);
                }
                break;
            case 2:
                if (ch != 0) {
                    for (int sb = 0; sb < band; sb++) {
                        if (k.gainKini()[sb].jumlah > 0) {
                            if (bit.ambil1() != 0)
                                tingkatMode1Master(bit,
                                        k.gainKini()[sb]);
                            else
                                tingkatKlonMaster(k.gainKini()[sb],
                                        acuan.gainKini()[sb]);
                        }
                    }
                } else {
                    if (k.gainKini()[0].jumlah > 0)
                        tingkatMode1Master(bit, k.gainKini()[0]);
                    for (int sb = 1; sb < band; sb++)
                        for (int i = 0;
                                i < k.gainKini()[sb].jumlah; i++) {
                            int pred = i >= k.gainKini()[sb - 1]
                                    .jumlah ? 7
                                    : k.gainKini()[sb - 1]
                                            .tingkat[i];
                            k.gainKini()[sb].tingkat[i] = (pred
                                    + MesinAtrac3PlusKeadaan
                                            .HUFF_GAIN[4]
                                            .dekode(bit)) & 15;
                        }
                }
                break;
            default:
                if (ch != 0) {
                    for (int sb = 0; sb < band; sb++)
                        tingkatKlonMaster(k.gainKini()[sb],
                                acuan.gainKini()[sb]);
                } else {
                    int bitDelta = bit.ambil(2);
                    int min = bit.ambil(4);
                    for (int sb = 0; sb < band; sb++)
                        for (int i = 0;
                                i < k.gainKini()[sb].jumlah; i++) {
                            k.gainKini()[sb].tingkat[i] =
                                    min + bit.ambil(bitDelta);
                            if (k.gainKini()[sb].tingkat[i] > 15)
                                throw new IOException(
                                        "ATRAC3+ rusak: tingkat "
                                                + "gain");
                        }
                }
                break;
        }
    }

    private static void lokasiMode0(
            MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Gain g, int pos)
            throws IOException {
        if (pos == 0 || g.lokasi[pos - 1] < 15) {
            g.lokasi[pos] = bit.ambil(5);
        } else if (g.lokasi[pos - 1] >= 30) {
            g.lokasi[pos] = 31;
        } else {
            int bitDelta = MesinAtrac3PlusKeadaan
                    .log2(30 - g.lokasi[pos - 1]) + 1;
            g.lokasi[pos] = g.lokasi[pos - 1]
                    + bit.ambil(bitDelta) + 1;
        }
    }

    private static void lokasiMode1(
            MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Gain g) throws IOException {
        if (g.jumlah <= 0) return;
        g.lokasi[0] = bit.ambil(5);
        for (int i = 1; i < g.jumlah; i++) {
            MesinAtrac3PlusKeadaan.Huffman h =
                    MesinAtrac3PlusKeadaan.HUFF_GAIN[
                            g.tingkat[i] <= g.tingkat[i - 1]
                                    ? 7 : 9];
            g.lokasi[i] = g.lokasi[i - 1] + h.dekode(bit);
        }
    }

    private static void lokasi(MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Satuan s, int ch, int band)
            throws IOException {
        MesinAtrac3PlusKeadaan.Kanal k = s.kanal[ch];
        MesinAtrac3PlusKeadaan.Kanal acuan = s.kanal[0];
        switch (bit.ambil(2)) {
            case 0:
                for (int sb = 0; sb < band; sb++)
                    for (int i = 0;
                            i < k.gainKini()[sb].jumlah; i++)
                        lokasiMode0(bit, k.gainKini()[sb], i);
                break;
            case 1:
                if (ch != 0) {
                    for (int sb = 0; sb < band; sb++) {
                        MesinAtrac3PlusKeadaan.Gain g =
                                k.gainKini()[sb];
                        MesinAtrac3PlusKeadaan.Gain r =
                                acuan.gainKini()[sb];
                        if (g.jumlah <= 0) continue;
                        int pred = r.jumlah > 0 ? r.lokasi[0] : 0;
                        g.lokasi[0] = (pred
                                + MesinAtrac3PlusKeadaan
                                        .HUFF_GAIN[10]
                                        .dekode(bit)) & 31;
                        for (int i = 1; i < g.jumlah; i++) {
                            boolean lebih = i >= r.jumlah;
                            if (g.tingkat[i] > g.tingkat[i - 1]) {
                                if (lebih) {
                                    g.lokasi[i] = g.lokasi[i - 1]
                                            + MesinAtrac3PlusKeadaan
                                                    .HUFF_GAIN[9]
                                                    .dekode(bit);
                                } else if (bit.ambil1() != 0) {
                                    lokasiMode0(bit, g, i);
                                } else {
                                    g.lokasi[i] = r.lokasi[i];
                                }
                            } else {
                                MesinAtrac3PlusKeadaan.Huffman h =
                                        MesinAtrac3PlusKeadaan
                                                .HUFF_GAIN[lebih
                                                        ? 7 : 10];
                                int delta = h.dekode(bit);
                                g.lokasi[i] = lebih
                                        ? g.lokasi[i - 1] + delta
                                        : (r.lokasi[i] + delta)
                                                & 31;
                            }
                        }
                    }
                } else {
                    for (int sb = 0; sb < band; sb++)
                        lokasiMode1(bit, k.gainKini()[sb]);
                }
                break;
            case 2:
                if (ch != 0) {
                    for (int sb = 0; sb < band; sb++) {
                        MesinAtrac3PlusKeadaan.Gain g =
                                k.gainKini()[sb];
                        MesinAtrac3PlusKeadaan.Gain r =
                                acuan.gainKini()[sb];
                        if (g.jumlah <= 0) continue;
                        if (g.jumlah > r.jumlah
                                || bit.ambil1() != 0) {
                            lokasiMode1(bit, g);
                        } else {
                            for (int i = 0; i < g.jumlah; i++)
                                g.lokasi[i] = r.lokasi[i];
                        }
                    }
                } else {
                    for (int i = 0;
                            i < k.gainKini()[0].jumlah; i++)
                        lokasiMode0(bit, k.gainKini()[0], i);
                    for (int sb = 1; sb < band; sb++) {
                        MesinAtrac3PlusKeadaan.Gain g =
                                k.gainKini()[sb];
                        MesinAtrac3PlusKeadaan.Gain r =
                                k.gainKini()[sb - 1];
                        if (g.jumlah <= 0) continue;
                        int pred = r.jumlah > 0 ? r.lokasi[0] : 0;
                        g.lokasi[0] = (pred
                                + MesinAtrac3PlusKeadaan
                                        .HUFF_GAIN[6]
                                        .dekode(bit)) & 31;
                        for (int i = 1; i < g.jumlah; i++) {
                            boolean lebih = i >= r.jumlah;
                            int indeks = (g.tingkat[i]
                                    > g.tingkat[i - 1] ? 2 : 0)
                                    + (lebih ? 1 : 0) + 6;
                            int delta = MesinAtrac3PlusKeadaan
                                    .HUFF_GAIN[indeks].dekode(bit);
                            g.lokasi[i] = lebih
                                    ? g.lokasi[i - 1] + delta
                                    : (r.lokasi[i] + delta) & 31;
                        }
                    }
                }
                break;
            default:
                if (ch != 0) {
                    for (int sb = 0; sb < band; sb++)
                        for (int i = 0;
                                i < k.gainKini()[sb].jumlah; i++) {
                            if (i >= acuan.gainKini()[sb].jumlah)
                                lokasiMode0(bit,
                                        k.gainKini()[sb], i);
                            else
                                k.gainKini()[sb].lokasi[i] =
                                        acuan.gainKini()[sb]
                                                .lokasi[i];
                        }
                } else {
                    int bitDelta = bit.ambil(2) + 1;
                    int min = bit.ambil(5);
                    for (int sb = 0; sb < band; sb++)
                        for (int i = 0;
                                i < k.gainKini()[sb].jumlah; i++)
                            k.gainKini()[sb].lokasi[i] = min + i
                                    + bit.ambil(bitDelta);
                }
                break;
        }
        for (int sb = 0; sb < band; sb++) {
            MesinAtrac3PlusKeadaan.Gain g = k.gainKini()[sb];
            for (int i = 0; i < g.jumlah; i++)
                if (g.lokasi[i] < 0 || g.lokasi[i] > 31
                        || (i > 0
                                && g.lokasi[i] <= g.lokasi[i - 1]))
                    throw new IOException("ATRAC3+ rusak: "
                            + "lokasi gain tidak naik");
        }
    }

}
