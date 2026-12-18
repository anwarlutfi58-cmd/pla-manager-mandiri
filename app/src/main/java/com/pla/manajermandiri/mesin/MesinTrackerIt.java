package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;

/** Pembaca IT (Impulse Tracker) tulisan sendiri untuk MesinTracker. */
final class MesinTrackerIt {
    private MesinTrackerIt() {}

    private static int le16(byte[] b, int p) {
        return MesinTrackerLain.le16(b, p);
    }

    private static int le32(byte[] b, int p) {
        return MesinTrackerLain.le32(b, p);
    }

    private static int u8(byte[] b, int p) {
        return MesinTrackerLain.u8(b, p);
    }

    private static int efekHuruf(int huruf) {
        return MesinTrackerLain.efekHuruf(huruf);
    }

    // ===== IT (Impulse Tracker) =====

    static MesinTracker.Lagu baca(byte[] b) throws IOException {
        if (b.length < 192 || !MesinDekodePcm.teks(b, 0, "IMPM"))
            throw new IOException("Bukan berkas IT");
        int jumlahUrutan = le16(b, 32);
        int jumlahInstrumen = le16(b, 34);
        int jumlahSampel = le16(b, 36);
        int jumlahPola = le16(b, 38);
        int bendera = le16(b, 42);
        boolean modeInstrumen = (bendera & 4) != 0;
        MesinTracker.Lagu lagu = new MesinTracker.Lagu();
        lagu.format = "IT";
        lagu.volumeGlobal = Math.min(64, u8(b, 48) / 2);
        lagu.kecepatan = Math.max(1, u8(b, 51));
        lagu.tempo = Math.max(32, u8(b, 52));
        lagu.panKanal = new int[64];
        int[] petaKanal = new int[64];
        Arrays.fill(petaKanal, -1);
        int kanal = 0;
        for (int i = 0; i < 64; i++) {
            int pan = u8(b, 64 + i);
            if ((pan & 0x80) != 0) continue;
            petaKanal[i] = kanal;
            lagu.panKanal[kanal++] = pan == 100 ? 128 : pan * 4;
        }
        lagu.kanal = Math.max(1, kanal);
        lagu.panKanal = Arrays.copyOf(lagu.panKanal, lagu.kanal);
        int pos = 192;
        lagu.urutan = new int[jumlahUrutan];
        for (int i = 0; i < jumlahUrutan; i++)
            lagu.urutan[i] = u8(b, pos + i);
        lagu.urutan = Arrays.stream(lagu.urutan)
                .filter(v -> v < 254).toArray();
        pos += jumlahUrutan;
        int[] paraInstrumen = new int[jumlahInstrumen];
        for (int i = 0; i < jumlahInstrumen; i++)
            paraInstrumen[i] = le32(b, pos + i * 4);
        pos += jumlahInstrumen * 4;
        int[] paraSampel = new int[jumlahSampel];
        for (int i = 0; i < jumlahSampel; i++)
            paraSampel[i] = le32(b, pos + i * 4);
        pos += jumlahSampel * 4;
        int[] paraPola = new int[jumlahPola];
        for (int i = 0; i < jumlahPola; i++)
            paraPola[i] = le32(b, pos + i * 4);
        // Sampel IT dibaca dulu; instrumen menunjuk sampelnya.
        MesinTracker.Sampel[] sampelIt =
                new MesinTracker.Sampel[jumlahSampel + 1];
        for (int i = 0; i < jumlahSampel; i++)
            sampelIt[i + 1] = bacaSampelIt(b, paraSampel[i]);
        lagu.sampel.add(null);
        if (modeInstrumen && jumlahInstrumen > 0) {
            for (int i = 0; i < jumlahInstrumen; i++) {
                int dasar = paraInstrumen[i];
                MesinTracker.Sampel terpilih = new MesinTracker.Sampel();
                if (dasar > 0 && dasar + 554 <= b.length
                        && MesinDekodePcm.teks(b, dasar, "IMPI")) {
                    // Peta nada->sampel 240 byte di 64; ambil sampel
                    // yang dipakai nada tengah (C-5 = 60).
                    int idxSampel = u8(b, dasar + 64 + 60 * 2 + 1);
                    if (idxSampel > 0 && idxSampel <= jumlahSampel)
                        terpilih = sampelIt[idxSampel];
                }
                lagu.sampel.add(terpilih);
            }
        } else {
            for (int i = 1; i <= jumlahSampel; i++)
                lagu.sampel.add(sampelIt[i]);
        }
        for (int p = 0; p < jumlahPola; p++) {
            int dasar = paraPola[p];
            int baris = dasar > 0 ? le16(b, dasar + 2) : 64;
            MesinTracker.Sel[][] pola =
                    new MesinTracker.Sel[baris][lagu.kanal];
            for (int r = 0; r < baris; r++)
                for (int c = 0; c < lagu.kanal; c++)
                    pola[r][c] = new MesinTracker.Sel();
            if (dasar > 0 && dasar + 8 <= b.length) {
                int panjang = le16(b, dasar);
                int q = dasar + 8;
                int akhir = Math.min(b.length, q + panjang);
                int[] topengTerakhir = new int[64];
                MesinTracker.Sel[] selTerakhir =
                        new MesinTracker.Sel[64];
                int barisKini = 0;
                while (q < akhir && barisKini < baris) {
                    int kepala = u8(b, q++);
                    if (kepala == 0) { barisKini++; continue; }
                    int cAsli = (kepala - 1) & 63;
                    int topeng;
                    if ((kepala & 0x80) != 0) {
                        topeng = u8(b, q++);
                        topengTerakhir[cAsli] = topeng;
                    } else topeng = topengTerakhir[cAsli];
                    int c = petaKanal[cAsli];
                    MesinTracker.Sel sel = c >= 0
                            ? pola[barisKini][c]
                            : new MesinTracker.Sel();
                    MesinTracker.Sel lama = selTerakhir[cAsli];
                    if ((topeng & 1) != 0) {
                        int nada = u8(b, q++);
                        sel.nada = nada < 120 ? nada - 12 : 120; // IT 60 = C-5
                    } else if ((topeng & 16) != 0 && lama != null)
                        sel.nada = lama.nada;
                    if ((topeng & 2) != 0) sel.instrumen = u8(b, q++);
                    else if ((topeng & 32) != 0 && lama != null)
                        sel.instrumen = lama.instrumen;
                    if ((topeng & 4) != 0) {
                        int kolom = u8(b, q++);
                        if (kolom <= 64) sel.volume = kolom;
                        else sel.efekVolume = kolom;
                    } else if ((topeng & 64) != 0 && lama != null)
                        sel.volume = lama.volume;
                    if ((topeng & 8) != 0) {
                        int efek = u8(b, q++);
                        int param = u8(b, q++);
                        sel.efek = Math.max(0, efekHuruf(efek));
                        sel.param = efek == 20
                                ? Math.max(32, param) : param;
                        if (efek == 1) sel.param = Math.max(1, param);
                        if (efek == 19) { // S: sub-efek
                            sel.efek = 14;
                            sel.param = param;
                        }
                    } else if ((topeng & 128) != 0 && lama != null) {
                        sel.efek = lama.efek;
                        sel.param = lama.param;
                    }
                    selTerakhir[cAsli] = sel;
                }
            }
            lagu.pola.add(pola);
        }
        return lagu;
    }

    private static MesinTracker.Sampel bacaSampelIt(byte[] b, int dasar) {
        MesinTracker.Sampel s = new MesinTracker.Sampel();
        if (dasar <= 0 || dasar + 80 > b.length
                || !MesinDekodePcm.teks(b, dasar, "IMPS")) return s;
        int volumeGlobal = u8(b, dasar + 17);
        int bendera = u8(b, dasar + 18);
        s.volume = Math.min(64, u8(b, dasar + 19));
        if (volumeGlobal < 64) s.volume = s.volume * volumeGlobal / 64;
        int panjang = le32(b, dasar + 48);
        s.loopMulai = le32(b, dasar + 52);
        int loopAkhir = le32(b, dasar + 56);
        int c5 = le32(b, dasar + 60);
        if (c5 > 0) s.penalaan = c5 / 8363.0;
        s.loopPanjang = Math.max(0, loopAkhir - s.loopMulai);
        s.loop = (bendera & 16) != 0;
        s.loopPingPong = (bendera & 64) != 0;
        boolean bit16 = (bendera & 2) != 0;
        boolean stereo = (bendera & 4) != 0;
        boolean terkompresi = (bendera & 8) != 0;
        int penunjuk = le32(b, dasar + 72);
        int benderaKonversi = u8(b, dasar + 76);
        boolean bertanda = (benderaKonversi & 1) != 0;
        boolean delta = (benderaKonversi & 4) != 0;
        if (terkompresi) {
            // Sampel IT terkompresi (IT214/215) belum didekode;
            // sampel dikosongkan supaya nada lain tetap bunyi.
            return s;
        }
        int bytePer = (bit16 ? 2 : 1) * (stereo ? 2 : 1);
        int frame = Math.min(panjang,
                Math.max(0, (b.length - penunjuk) / bytePer));
        s.data = new float[frame];
        int nilai = 0;
        for (int i = 0; i < frame; i++) {
            int o = penunjuk + i * bytePer;
            if (bit16) {
                int v = (short) le16(b, o);
                if (!bertanda) v -= 32768;
                if (delta) { nilai += v; v = (short) nilai; }
                s.data[i] = v / 32768f;
            } else {
                int v = b[o] & 0xFF;
                if (!bertanda) v -= 128;
                else v = b[o];
                if (delta) { nilai += v; v = (byte) nilai; }
                s.data[i] = v / 128f;
            }
        }
        return s;
    }

}
