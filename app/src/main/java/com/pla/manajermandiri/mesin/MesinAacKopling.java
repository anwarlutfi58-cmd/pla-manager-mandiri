package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.List;

/** Unsur kopling AAC (CCE) (pecahan MesinAac). */
final class MesinAacKopling {
    private MesinAacKopling() {}

    static void tambahKeluaran(float[] tujuan, float[] sumber,
                                       float gain) {
        for (int i = 0; i < 1024; i++)
            tujuan[i] += gain * sumber[i];
    }

    /**
     * Baca coupling_channel_element: bendera mandiri, daftar
     * target, domain, tanda/skala gain, aliran kanal kopling,
     * lalu daftar gain (gain pertama selalu 1; berikutnya gain
     * bersama atau per band).
     */
    static MesinAac.Unsur bacaKopling(MesinAac.Dekoder dekoder,
                                     MesinAacBit.Bit br, int tag)
            throws IOException {
        MesinAac.Unsur u = new MesinAac.Unsur();
        u.id = 2;
        u.tag = tag;
        int mandiri = br.ambil(1);
        int jumlahTarget = br.ambil(3) + 1;
        u.target = new int[jumlahTarget][3];
        int jumlahGain = 0;
        for (int c = 0; c < jumlahTarget; c++) {
            jumlahGain++;
            u.target[c][0] = br.ambil(1) != 0 ? 1 : 0;
            u.target[c][1] = br.ambil(4);
            if (u.target[c][0] == 1) {
                u.target[c][2] = br.ambil(2);
                if (u.target[c][2] == 3) jumlahGain++;
            } else {
                u.target[c][2] = 2;
            }
        }
        int domain = br.ambil(1);
        u.titikKopling = mandiri != 0 ? 3 : domain;
        int tanda = br.ambil(1);
        double skala = new double[]{1.0905077326652577,
                1.189207115002721, 1.4142135623730951, 2.0}[
                br.ambil(2)];
        MesinAacKanal.Kanal k = MesinAacKanal.bacaKanal(br,
                dekoder.indeksLaju, null, dekoder.profil);
        MesinAacKanal.dekuantisasi(k, dekoder.acak);
        u.kanal = new MesinAacKanal.Kanal[]{k};
        u.keadaan = new MesinAacSintesis.Keadaan[]{
                dekoder.keadaanUntuk(2, tag, 0)};
        MesinAacAlat.terapkanPrediktorMain(dekoder, u, 0);
        int maksSfb = k.seksi.length == 0 ? 0 : k.seksi[0].length;
        int jumlahBand = k.grup.length * maksSfb;
        u.gain = new float[jumlahGain][Math.max(1, jumlahBand)];
        for (int c = 0; c < jumlahGain; c++) {
            int gain = 0;
            boolean bersama = true;
            float cache = 1f;
            if (c > 0) {
                bersama = u.titikKopling == 3 || br.ambil(1) != 0;
                if (bersama) {
                    gain = MesinAacBit.huffman(br,
                            MesinAacBit.PETA_SF) - 60;
                    cache = (float) Math.pow(skala, -gain);
                }
            }
            if (u.titikKopling == 3) {
                u.gain[c][0] = cache;
                continue;
            }
            int indeks = 0;
            for (int g = 0; g < k.grup.length; g++) {
                for (int s = 0; s < maksSfb; s++, indeks++) {
                    if (k.seksi[g][s] == 0) continue;
                    if (!bersama) {
                        int t = MesinAacBit.huffman(br,
                                MesinAacBit.PETA_SF) - 60;
                        if (t != 0) {
                            int sgn = 1;
                            gain += t;
                            t = gain;
                            if (tanda != 0) {
                                sgn -= 2 * (t & 1);
                                t >>= 1;
                            }
                            cache = (float) (Math.pow(skala, -t)
                                    * sgn);
                        }
                    }
                    u.gain[c][indeks] = cache;
                }
            }
        }
        return u;
    }

    /** Tambahkan spektrum kopling bergantung ke unsur target. */
    static void terapkanKoplingSpektrum(
            List<MesinAac.Unsur> unsur, List<MesinAac.Unsur> kopling, MesinAac.Unsur target,
            int titik) {
        for (MesinAac.Unsur cc : kopling) {
            if (cc.titikKopling != titik) continue;
            MesinAacKanal.Kanal sumber = cc.kanal[0];
            boolean pendek = sumber.info.urutan == 2;
            int maksSfb = sumber.seksi.length == 0 ? 0
                    : sumber.seksi[0].length;
            int indeksGain = 0;
            for (int[] t : cc.target) {
                if (t[0] == target.id && t[1] == target.tag) {
                    if (t[2] != 1) {
                        tambahSpektrumKopling(target.kanal[0],
                                sumber, cc.gain[indeksGain],
                                pendek, maksSfb);
                        if (t[2] != 0) indeksGain++;
                    }
                    if (t[2] != 2 && target.kanal.length > 1)
                        tambahSpektrumKopling(target.kanal[1],
                                sumber, cc.gain[indeksGain++],
                                pendek, maksSfb);
                    else if (t[2] != 2)
                        indeksGain++;
                } else {
                    indeksGain += 1 + (t[2] == 3 ? 1 : 0);
                }
            }
        }
    }

    static void tambahSpektrumKopling(
            MesinAacKanal.Kanal tujuan, MesinAacKanal.Kanal sumber,
            float[] gain, boolean pendek, int maksSfb) {
        int indeks = 0;
        for (int g = 0; g < sumber.grup.length; g++) {
            for (int s = 0; s < maksSfb; s++, indeks++) {
                if (sumber.seksi[g][s] == 0) continue;
                float gn = gain[indeks];
                if (gn == 0) continue;
                for (int w : sumber.grup[g]) {
                    int dasar = pendek ? w * 128 : 0;
                    for (int i = sumber.swb[s];
                         i < sumber.swb[s + 1]; i++)
                        tujuan.spektrum[dasar + i] += gn
                                * sumber.spektrum[dasar + i];
                }
            }
        }
    }
}
