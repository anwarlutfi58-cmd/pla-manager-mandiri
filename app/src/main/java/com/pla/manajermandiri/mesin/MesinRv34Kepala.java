package com.pla.manajermandiri.mesin;

import java.util.Arrays;

/** Kepala makroblok RV30/RV40: ketersediaan tetangga, tipe
 * makroblok, tipe intra, dan Golomb interleaved. */
final class MesinRv34Kepala {
    private MesinRv34Kepala() {}

    static void siapkanAvail(MesinRv34 r) {
        Arrays.fill(r.avail, 0);
        r.avail[6] = r.avail[7] = r.avail[10] = r.avail[11] = 1;
        int pos = r.mbY * r.mbW + r.mbX;
        int dist = (r.mbX - r.resyncX) + (r.mbY - r.resyncY) * r.mbW;
        if (r.mbX != 0 && dist != 0)
            r.avail[5] = r.avail[9] = r.benderaMb[pos - 1];
        if (dist >= r.mbW)
            r.avail[2] = r.avail[3] = r.benderaMb[pos - r.mbW];
        if (r.mbX + 1 < r.mbW && dist >= r.mbW - 1)
            r.avail[4] = r.benderaMb[pos - r.mbW + 1];
        if (r.mbX != 0 && dist > r.mbW)
            r.avail[1] = r.benderaMb[pos - r.mbW - 1];
    }

    static int kepalaIntra(MesinRv34 r) throws Exception {
        r.is16 = r.bit.baca(1) != 0;
        if (r.is16) {
            r.blokTipe = 1;
            int t = r.bit.baca(2);
            isiTipeIntra(r, t);
            r.lumaVlc = 2;
        } else {
            if (!r.rv30) r.bit.baca(1); // penanda dquant
            r.blokTipe = 0;
            MesinRv34Blok.bacaTipeIntra(r);
            r.lumaVlc = 1;
        }
        r.kromaVlc = 0;
        r.setKini = r.pilihSet(false);
        return MesinRv34Blok.bacaCbp(r, r.is16 ? 1 : 0);
    }

    static int kepalaInter(MesinRv34 r) throws Exception {
        r.blokTipe = bacaInfoMb(r);
        int pos = r.mbY * r.mbW + r.mbX;
        r.tipeMb[pos] = r.blokTipe;
        if (r.blokTipe == 6) {
            if (r.tipeBingkai == 2) r.tipeMb[pos] = 2;
            if (r.tipeBingkai == 3) r.tipeMb[pos] = 7;
        }
        r.benderaMb[pos] = MesinRv34.TIPE_KE_BENDERA[r.blokTipe];
        if (r.blokTipe == 6 && r.tipeBingkai == 2)
            r.benderaMb[pos] = MesinRv34.F_16 | MesinRv34.F_MAJU;
        if (r.blokTipe == 6 && r.tipeBingkai == 3)
            r.benderaMb[pos] = MesinRv34.F_DIRECT | MesinRv34.F_16;
        MesinRv34Gerak.dekodeMv(r, r.blokTipe);
        if (r.blokTipe == 6) {
            isiTipeIntra(r, 0);
            return 0;
        }
        r.kromaVlc = 1;
        r.lumaVlc = 0;
        r.is16 = (r.benderaMb[pos] & MesinRv34.F_INTRA16) != 0;
        if ((r.benderaMb[pos] & 7) != 0) {
            if (r.is16) {
                isiTipeIntra(r, r.bit.baca(2));
                r.lumaVlc = 2;
            } else {
                MesinRv34Blok.bacaTipeIntra(r);
                r.lumaVlc = 1;
            }
            r.kromaVlc = 0;
            r.setKini = r.pilihSet(false);
        } else {
            isiTipeIntra(r, 0);
            r.setKini = r.pilihSet(true);
            if (r.tipeMb[pos] == 11) {
                r.is16 = true;
                r.kromaVlc = 1;
                r.lumaVlc = 2;
                r.setKini = r.pilihSet(false);
            }
        }
        return MesinRv34Blok.bacaCbp(r, r.is16 ? 1 : 0);
    }

    static void isiTipeIntra(MesinRv34 r, int t) {
        int dasar = r.langkahTipe * 4 + r.mbX * 4 + 4;
        for (int j = 0; j < 4; j++)
            for (int i = 0; i < 4; i++)
                r.riwayatTipe[dasar + j * r.langkahTipe + i] =
                        (byte) t;
    }

    static int tipeIntra(MesinRv34 r, int i, int j) {
        return r.riwayatTipe[r.langkahTipe * 4 + r.mbX * 4 + 4
                + j * r.langkahTipe + i];
    }

    static int bacaInfoMb(MesinRv34 r) throws Exception {
        if (r.rv30) {
            int[] tipeP = {6, 2, 3, -1, 0, 1};
            int[] tipeB = {6, 7, 4, 5, 0, 1};
            int kode = golombUe(r);
            if (kode > 11)
                throw new Exception("tipe MB RV30 rusak");
            if (kode > 5) kode -= 6; // dquant: r.kuant tetap
            int hasil = r.tipeBingkai == 3 ? tipeB[kode]
                    : tipeP[kode];
            if (hasil < 0)
                throw new Exception("tipe MB RV30 rusak");
            return hasil;
        }
        if (r.sisaLewat == 0) {
            r.sisaLewat = golombUe(r) + 1;
            if (r.sisaLewat > r.mbW * r.mbH)
                throw new Exception("lewat MB RV40 rusak");
        }
        if (--r.sisaLewat != 0) return 6;
        int pos = r.mbY * r.mbW + r.mbX;
        int sebelum = 0;
        if (r.avail[2] != 0) {
            int[] hitung = new int[12];
            int terbanyak = 0;
            if (r.avail[5] != 0) hitung[r.tipeMb[pos - 1]]++;
            hitung[r.tipeMb[pos - r.mbW]]++;
            if (r.avail[4] != 0)
                hitung[r.tipeMb[pos - r.mbW + 1]]++;
            if (r.avail[1] != 0)
                hitung[r.tipeMb[pos - r.mbW - 1]]++;
            for (int i = 0; i < 12; i++)
                if (hitung[i] > terbanyak) {
                    terbanyak = hitung[i];
                    sebelum = i;
                    if (terbanyak > 1) break;
                }
        } else if (r.avail[5] != 0) {
            sebelum = r.tipeMb[pos - 1];
        }
        int[] keP = {0, 1, 2, 3, 0, 0, 2, 0, 4, 5, 0, 6};
        int[] keB = {0, 1, 0, 0, 2, 3, 0, 5, 0, 0, 4, 0};
        MesinRv34Vlc.Vlc vlc = r.tipeBingkai == 2
                ? MesinRv34Vlc.TIPE_P[keP[sebelum]]
                : MesinRv34Vlc.TIPE_B[keB[sebelum]];
        int q = vlc.baca(r.bit);
        if (q < 255) return q;
        vlc.baca(r.bit); // dquant: tipe kedua, r.kuant tetap
        return 0;
    }

    static int golombUe(MesinRv34 r) throws Exception {
        int hasil = 1;
        while (r.bit.baca(1) == 0) {
            hasil = (hasil << 1) | r.bit.baca(1);
            if (hasil > 0x1000000)
                throw new Exception("Golomb RV34 rusak");
        }
        return hasil - 1;
    }

    static int golombSe(MesinRv34 r) throws Exception {
        int ue = golombUe(r);
        return (ue & 1) != 0 ? (ue + 1) / 2 : -ue / 2;
    }
}
