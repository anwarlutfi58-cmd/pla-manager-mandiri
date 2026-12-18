package com.pla.manajermandiri.mesin;

import java.util.*;

/**
 * Satu pindaian entropi JPEG tulisan sendiri, untuk sekuensial
 * maupun progresif: pindaian penuh (Ss=0, Se=63), DC pertama,
 * DC penyempurnaan, AC pertama dengan EOBRUN, dan AC
 * penyempurnaan dengan bit koreksi koefisien yang sudah aktif.
 * Koefisien disimpan di komponen (urutan zigzag) supaya
 * pindaian berikutnya menyempurnakannya. Penanda restart
 * mereset perkiraan DC dan EOBRUN di batas interval.
 */
final class MesinJpegPindaian {
    private MesinJpegPindaian() {}

    private static final class Keadaan {
        int eobrun;
    }

    static void dekode(MesinJpegDasar.PembacaBit bit, int lebar,
                       int tinggi,
                       List<MesinJpegDasar.Komponen> semua,
                       List<MesinJpegDasar.Komponen> pindai,
                       MesinJpegDasar.TabelHuffman[] tabelDc,
                       MesinJpegDasar.TabelHuffman[] tabelAc,
                       int restart, int ss, int se, int ah, int al)
            throws Exception {
        if (pindai.isEmpty() || ss < 0 || se > 63 || ss > se
                || ah < 0 || ah > 13 || al < 0 || al > 13)
            throw new Exception("kepala pindaian JPEG tidak sah");
        for (MesinJpegDasar.Komponen c : pindai) c.dc = 0;
        Keadaan keadaan = new Keadaan();
        if (pindai.size() > 1) {
            // Tersisip (interleaved): hanya DC atau pindaian penuh.
            int hMaks = MesinJpegDasar.hMaks(semua);
            int vMaks = MesinJpegDasar.vMaks(semua);
            int mcuX = (lebar + hMaks * 8 - 1) / (hMaks * 8);
            int mcuY = (tinggi + vMaks * 8 - 1) / (vMaks * 8);
            int mcu = 0;
            for (int my = 0; my < mcuY; my++) {
                for (int mx = 0; mx < mcuX; mx++, mcu++) {
                    if (restart > 0 && mcu > 0 && mcu % restart == 0) {
                        bit.lewatiRestart();
                        for (MesinJpegDasar.Komponen c : pindai) c.dc = 0;
                        keadaan.eobrun = 0;
                    }
                    for (MesinJpegDasar.Komponen c : pindai)
                        for (int by = 0; by < c.v; by++)
                            for (int bx = 0; bx < c.h; bx++)
                                dekodeBlok(bit, c,
                                        (my * c.v + by) * c.blokX
                                                + mx * c.h + bx,
                                        tabelDc, tabelAc,
                                        ss, se, ah, al, keadaan);
                }
            }
        } else {
            MesinJpegDasar.Komponen c = pindai.get(0);
            int blokX = (c.lebar + 7) / 8;
            int blokY = (c.tinggi + 7) / 8;
            int nomor = 0;
            for (int by = 0; by < blokY; by++) {
                for (int bx = 0; bx < blokX; bx++, nomor++) {
                    if (restart > 0 && nomor > 0
                            && nomor % restart == 0) {
                        bit.lewatiRestart();
                        c.dc = 0;
                        keadaan.eobrun = 0;
                    }
                    dekodeBlok(bit, c, by * c.blokX + bx,
                            tabelDc, tabelAc, ss, se, ah, al, keadaan);
                }
            }
        }
    }

    private static void dekodeBlok(
            MesinJpegDasar.PembacaBit bit,
            MesinJpegDasar.Komponen c, int indeksBlok,
            MesinJpegDasar.TabelHuffman[] tabelDc,
            MesinJpegDasar.TabelHuffman[] tabelAc,
            int ss, int se, int ah, int al, Keadaan keadaan)
            throws Exception {
        int[] koef = c.koef[indeksBlok];
        if (ss == 0) {
            if (ah == 0) {
                int kategori = MesinJpegDasar.simbol(bit,
                        tabelDc[c.tabelDc]);
                if (kategori > 0)
                    c.dc += MesinJpegDasar.terima(bit, kategori);
                koef[0] = c.dc << al;
            } else {
                // Penyempurnaan DC: bit berikutnya dari nilai DC.
                if (bit.bit() != 0 && (koef[0] & (1 << al)) == 0)
                    koef[0] += 1 << al;
            }
            if (se == 0) return;
            // Pindaian penuh sekuensial: AC sesudah DC.
            int k = 1;
            while (k < 64) {
                int rs = MesinJpegDasar.simbol(bit, tabelAc[c.tabelAc]);
                int jalan = rs >>> 4, ukuran = rs & 0xF;
                if (ukuran == 0) {
                    if (jalan != 15) break; // EOB
                    k += 16;
                } else {
                    k += jalan;
                    if (k >= 64) break;
                    koef[k] = MesinJpegDasar.terima(bit, ukuran);
                    k++;
                }
            }
            return;
        }
        if (ah == 0) acPertama(bit, c, koef, tabelAc, ss, se, al, keadaan);
        else acSempurna(bit, c, koef, tabelAc, ss, se, al, keadaan);
    }

    /** AC pertama: koefisien baru bernilai +-2^Al, EOBRUN. */
    private static void acPertama(
            MesinJpegDasar.PembacaBit bit,
            MesinJpegDasar.Komponen c, int[] koef,
            MesinJpegDasar.TabelHuffman[] tabelAc,
            int ss, int se, int al, Keadaan keadaan) throws Exception {
        if (keadaan.eobrun > 0) {
            keadaan.eobrun--;
            return;
        }
        int k = ss;
        while (k <= se) {
            int rs = MesinJpegDasar.simbol(bit, tabelAc[c.tabelAc]);
            int jalan = rs >>> 4, ukuran = rs & 0xF;
            if (ukuran == 0) {
                if (jalan < 15) {
                    keadaan.eobrun = (1 << jalan)
                            + (jalan > 0 ? bit.bitBanyak(jalan) : 0) - 1;
                    return;
                }
                k += 16; // ZRL
            } else {
                // Koefisien baru: nilai penuh sesudah geser Al
                // (ukuran 1 berarti tanda saja, nilai +-2^Al).
                k += jalan;
                if (k > se) break;
                koef[k] = MesinJpegDasar.terima(bit, ukuran) << al;
                k++;
            }
        }
    }

    /**
     * AC penyempurnaan: koefisien aktif menerima bit koreksi,
     * koefisien baru muncul sesudah larian nol yang dihitung
     * hanya pada posisi yang belum aktif.
     */
    private static void acSempurna(
            MesinJpegDasar.PembacaBit bit,
            MesinJpegDasar.Komponen c, int[] koef,
            MesinJpegDasar.TabelHuffman[] tabelAc,
            int ss, int se, int al, Keadaan keadaan) throws Exception {
        int p1 = 1 << al;
        if (keadaan.eobrun > 0) {
            for (int k = ss; k <= se; k++) koreksi(bit, koef, k, p1);
            keadaan.eobrun--;
            return;
        }
        int k = ss;
        while (k <= se) {
            int rs = MesinJpegDasar.simbol(bit, tabelAc[c.tabelAc]);
            int jalan = rs >>> 4, ukuran = rs & 0xF;
            if (ukuran == 0) {
                if (jalan < 15) {
                    keadaan.eobrun = (1 << jalan)
                            + (jalan > 0 ? bit.bitBanyak(jalan) : 0);
                    // Sisa blok ini ikut EOBRUN: koreksi sisanya.
                    for (; k <= se; k++) koreksi(bit, koef, k, p1);
                    keadaan.eobrun--;
                    return;
                }
                // ZRL: 16 posisi, koreksi yang aktif di antaranya.
                int sisa = 16;
                while (sisa > 0 && k <= se) {
                    if (koef[k] != 0) koreksi(bit, koef, k, p1);
                    else sisa--;
                    k++;
                }
            } else if (ukuran == 1) {
                int tanda = bit.bit() != 0 ? p1 : -p1;
                int sisa = jalan;
                while (k <= se) {
                    if (koef[k] != 0) {
                        koreksi(bit, koef, k, p1);
                    } else if (sisa == 0) {
                        koef[k] = tanda;
                        k++;
                        break;
                    } else {
                        sisa--;
                    }
                    k++;
                }
            } else {
                throw new Exception("ukuran AC penyempurnaan JPEG "
                        + ukuran + " tidak sah");
            }
        }
    }

    /** Bit koreksi koefisien aktif pada penyempurnaan AC. */
    private static void koreksi(MesinJpegDasar.PembacaBit bit,
                                int[] koef, int k, int p1)
            throws Exception {
        if (koef[k] == 0) return;
        if (bit.bit() != 0 && (koef[k] & p1) == 0)
            koef[k] += koef[k] > 0 ? p1 : -p1;
    }
}
