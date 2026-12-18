package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Pengurai nada GHA ATRAC3+ tulisan sendiri: amplop,
 * jumlah, frekuensi, amplitudo, dan fase per band nada,
 * termasuk berbagi/master/balik fase antar kanal.
 */
final class MesinAtrac3PlusNada {
    private MesinAtrac3PlusNada() {}

    static void uraiNada(MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Satuan s, int jumlahKanal)
            throws IOException {
        for (int ch = 0; ch < jumlahKanal; ch++)
            for (MesinAtrac3PlusKeadaan.GrupNada g
                    : s.kanal[ch].nadaKini())
                g.kosongkan();
        MesinAtrac3PlusKeadaan.Gelombang w = s.gelombang();
        w.ada = bit.ambil1() != 0;
        if (!w.ada) return;
        for (MesinAtrac3PlusKeadaan.Nada n : w.nada) {
            n.frekuensi = 0;
            n.amplitudo = 0;
            n.fase = 0;
        }
        w.modeAmplitudo = bit.ambil1() != 0;
        if (!w.modeAmplitudo)
            throw new IOException("ATRAC3+ mode amplitudo "
                    + "nada GHA 0 belum punya dekoder sendiri "
                    + "di aplikasi ini");
        w.jumlahBand = MesinAtrac3PlusKeadaan.HUFF_NADA[0]
                .dekode(bit) + 1;
        if (jumlahKanal == 2) {
            MesinAtrac3PlusUrai.benderaSubband(bit, w.berbagi,
                    w.jumlahBand);
            MesinAtrac3PlusUrai.benderaSubband(bit, w.master,
                    w.jumlahBand);
            MesinAtrac3PlusUrai.benderaSubband(bit, w.balikFase,
                    w.jumlahBand);
        }
        w.indeks = 0;
        for (int ch = 0; ch < jumlahKanal; ch++) {
            boolean[] ada = new boolean[16];
            for (int i = 0; i < w.jumlahBand; i++)
                ada[i] = ch == 0 || w.berbagi[i] == 0;
            amplopNada(bit, s, ch, ada);
            jumlahNada(bit, s, ch, ada);
            frekuensiNada(bit, s, ch, ada);
            amplitudoNada(bit, s, ch, ada);
            faseNada(bit, s, ch, ada);
        }
        if (jumlahKanal == 2) {
            for (int i = 0; i < w.jumlahBand; i++) {
                if (w.berbagi[i] != 0)
                    s.kanal[1].nadaKini()[i].salinDari(
                            s.kanal[0].nadaKini()[i]);
                if (w.master[i] != 0) {
                    MesinAtrac3PlusKeadaan.GrupNada t =
                            new MesinAtrac3PlusKeadaan.GrupNada();
                    t.salinDari(s.kanal[0].nadaKini()[i]);
                    s.kanal[0].nadaKini()[i].salinDari(
                            s.kanal[1].nadaKini()[i]);
                    s.kanal[1].nadaKini()[i].salinDari(t);
                }
            }
        }
    }

    private static void amplopNada(
            MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Satuan s, int ch,
            boolean[] ada) throws IOException {
        MesinAtrac3PlusKeadaan.GrupNada[] tujuan =
                s.kanal[ch].nadaKini();
        MesinAtrac3PlusKeadaan.GrupNada[] acuan =
                s.kanal[0].nadaKini();
        int band = s.gelombang().jumlahBand;
        if (ch == 0 || bit.ambil1() == 0) {
            for (int sb = 0; sb < band; sb++) {
                if (!ada[sb]) continue;
                MesinAtrac3PlusKeadaan.Amplop a =
                        tujuan[sb].tertunda;
                a.adaAwal = bit.ambil1() != 0;
                a.awal = a.adaAwal ? bit.ambil(5) : -1;
                a.adaAkhir = bit.ambil1() != 0;
                a.akhir = a.adaAkhir ? bit.ambil(5) : 32;
            }
        } else {
            for (int sb = 0; sb < band; sb++)
                if (ada[sb])
                    tujuan[sb].tertunda
                            .salinDari(acuan[sb].tertunda);
        }
    }

    private static void jumlahNada(
            MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Satuan s, int ch,
            boolean[] ada) throws IOException {
        MesinAtrac3PlusKeadaan.GrupNada[] tujuan =
                s.kanal[ch].nadaKini();
        MesinAtrac3PlusKeadaan.GrupNada[] acuan =
                s.kanal[0].nadaKini();
        int band = s.gelombang().jumlahBand;
        int mode = bit.ambil(ch + 1);
        for (int sb = 0; sb < band; sb++) {
            if (!ada[sb]) continue;
            if (mode == 0) {
                tujuan[sb].jumlah = bit.ambil(4);
            } else if (mode == 1) {
                tujuan[sb].jumlah = MesinAtrac3PlusKeadaan
                        .HUFF_NADA[1].dekode(bit);
            } else if (mode == 2) {
                int delta = MesinAtrac3PlusKeadaan.tandaLebar(
                        MesinAtrac3PlusKeadaan.HUFF_NADA[2]
                                .dekode(bit), 3);
                tujuan[sb].jumlah =
                        (acuan[sb].jumlah + delta) & 15;
            } else {
                tujuan[sb].jumlah = acuan[sb].jumlah;
            }
        }
        MesinAtrac3PlusKeadaan.Gelombang w = s.gelombang();
        for (int sb = 0; sb < band; sb++) {
            if (!ada[sb]) continue;
            if (w.indeks + tujuan[sb].jumlah > 48)
                throw new IOException("ATRAC3+ rusak: nada "
                        + "GHA melebihi 48");
            tujuan[sb].indeksAwal = w.indeks;
            w.indeks += tujuan[sb].jumlah;
        }
    }

    private static void frekuensiNada(
            MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Satuan s, int ch,
            boolean[] ada) throws IOException {
        MesinAtrac3PlusKeadaan.Gelombang w = s.gelombang();
        MesinAtrac3PlusKeadaan.GrupNada[] tujuan =
                s.kanal[ch].nadaKini();
        MesinAtrac3PlusKeadaan.GrupNada[] acuan =
                s.kanal[0].nadaKini();
        if (ch == 0 || bit.ambil1() == 0) {
            for (int sb = 0; sb < w.jumlahBand; sb++) {
                if (!ada[sb] || tujuan[sb].jumlah == 0) continue;
                int awal = tujuan[sb].indeksAwal;
                int n = tujuan[sb].jumlah;
                int arah = n > 1 ? bit.ambil1() : 0;
                if (arah != 0) {
                    w.nada[awal + n - 1].frekuensi =
                            bit.ambil(10);
                    for (int i = n - 2; i >= 0; i--) {
                        int lebar = MesinAtrac3PlusKeadaan.log2(
                                w.nada[awal + i + 1].frekuensi)
                                + 1;
                        w.nada[awal + i].frekuensi =
                                bit.ambil(lebar);
                    }
                } else {
                    for (int i = 0; i < n; i++) {
                        if (i == 0 || w.nada[awal + i - 1]
                                .frekuensi < 512) {
                            w.nada[awal + i].frekuensi =
                                    bit.ambil(10);
                        } else {
                            int lebar = MesinAtrac3PlusKeadaan
                                    .log2(1023 - w.nada[awal + i - 1]
                                            .frekuensi) + 1;
                            w.nada[awal + i].frekuensi =
                                    bit.ambil(lebar) + 1024
                                            - (1 << lebar);
                        }
                    }
                }
            }
        } else {
            for (int sb = 0; sb < w.jumlahBand; sb++) {
                if (!ada[sb] || tujuan[sb].jumlah == 0) continue;
                int awalAcuan = acuan[sb].indeksAwal;
                int awal = tujuan[sb].indeksAwal;
                for (int i = 0; i < tujuan[sb].jumlah; i++) {
                    int delta = MesinAtrac3PlusKeadaan.tandaLebar(
                            MesinAtrac3PlusKeadaan.HUFF_NADA[6]
                                    .dekode(bit), 8);
                    int pred = i < acuan[sb].jumlah
                            ? w.nada[awalAcuan + i].frekuensi
                            : acuan[sb].jumlah > 0
                                    ? w.nada[awalAcuan
                                            + acuan[sb].jumlah - 1]
                                            .frekuensi : 0;
                    w.nada[awal + i].frekuensi =
                            (pred + delta) & 1023;
                }
            }
        }
    }

    private static void amplitudoNada(
            MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Satuan s, int ch,
            boolean[] ada) throws IOException {
        MesinAtrac3PlusKeadaan.Gelombang w = s.gelombang();
        MesinAtrac3PlusKeadaan.GrupNada[] tujuan =
                s.kanal[ch].nadaKini();
        MesinAtrac3PlusKeadaan.GrupNada[] acuan =
                s.kanal[0].nadaKini();
        int[] acuanNada = new int[48];
        if (ch != 0) {
            for (int sb = 0; sb < w.jumlahBand; sb++) {
                if (!ada[sb] || tujuan[sb].jumlah == 0) continue;
                int awal = tujuan[sb].indeksAwal;
                int awalAcuan = acuan[sb].indeksAwal;
                for (int j = 0; j < tujuan[sb].jumlah; j++) {
                    int fi = 0, bedaMin = 1024;
                    for (int i = 0; i < acuan[sb].jumlah; i++) {
                        int beda = Math.abs(
                                w.nada[awal + j].frekuensi
                                        - w.nada[awalAcuan + i]
                                                .frekuensi);
                        if (beda < bedaMin) {
                            bedaMin = beda;
                            fi = i;
                        }
                    }
                    acuanNada[awal + j] = bedaMin < 8
                            ? fi + awalAcuan
                            : j < acuan[sb].jumlah
                                    ? j + awalAcuan : -1;
                }
            }
        }
        int mode = bit.ambil(ch + 1);
        for (int sb = 0; sb < w.jumlahBand; sb++) {
            if (!ada[sb] || tujuan[sb].jumlah == 0) continue;
            int awal = tujuan[sb].indeksAwal;
            if (mode == 0) {
                for (int i = 0; i < tujuan[sb].jumlah; i++)
                    w.nada[awal + i].amplitudo = bit.ambil(6);
            } else if (mode == 1) {
                for (int i = 0; i < tujuan[sb].jumlah; i++)
                    w.nada[awal + i].amplitudo =
                            MesinAtrac3PlusKeadaan.HUFF_NADA[3]
                                    .dekode(bit) + 20;
            } else if (mode == 2) {
                for (int i = 0; i < tujuan[sb].jumlah; i++) {
                    int delta = MesinAtrac3PlusKeadaan.tandaLebar(
                            MesinAtrac3PlusKeadaan.HUFF_NADA[5]
                                    .dekode(bit), 5);
                    int pred = acuanNada[awal + i] >= 0
                            ? w.nada[acuanNada[awal + i]].amplitudo
                            : 34;
                    w.nada[awal + i].amplitudo =
                            (pred + delta) & 63;
                }
            } else {
                for (int i = 0; i < tujuan[sb].jumlah; i++)
                    w.nada[awal + i].amplitudo =
                            acuanNada[awal + i] >= 0
                                    ? w.nada[acuanNada[awal + i]]
                                            .amplitudo : 32;
            }
        }
    }

    private static void faseNada(MesinAtrac3PlusKeadaan.Bit bit,
            MesinAtrac3PlusKeadaan.Satuan s, int ch,
            boolean[] ada) throws IOException {
        MesinAtrac3PlusKeadaan.Gelombang w = s.gelombang();
        MesinAtrac3PlusKeadaan.GrupNada[] tujuan =
                s.kanal[ch].nadaKini();
        for (int sb = 0; sb < w.jumlahBand; sb++) {
            if (!ada[sb]) continue;
            int awal = tujuan[sb].indeksAwal;
            for (int i = 0; i < tujuan[sb].jumlah; i++)
                w.nada[awal + i].fase = bit.ambil(5);
        }
    }
}
