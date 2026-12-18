package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;

/**
 * Pembaca tracker S3M, XM, dan IT tulisan sendiri, dinormalkan ke
 * lagu bersama MesinTracker. Efek huruf diterjemahkan ke penomoran
 * MOD yang dimengerti mesin campur; efek khas format yang tidak
 * ada padanannya dilewati (nada/volume/pan tetap benar).
 */
final class MesinTrackerLain {
    private MesinTrackerLain() {}

    static int le16(byte[] b, int p) {
        return p + 2 <= b.length ? MesinDekodePcm.le16(b, p) : 0;
    }

    static int le32(byte[] b, int p) {
        return p + 4 <= b.length ? MesinDekodePcm.le32(b, p) : 0;
    }

    static int u8(byte[] b, int p) {
        return p < b.length ? b[p] & 0xFF : 0;
    }

    /** Efek huruf S3M/IT (A=1..) -> nomor efek MOD; -1 = lewati. */
    static int efekHuruf(int huruf) {
        switch (huruf) {
            case 1: return 15;   // A kecepatan
            case 2: return 11;   // B lompat urutan
            case 3: return 13;   // C putus pola
            case 4: return 10;   // D geser volume
            case 5: return 2;    // E portamento turun
            case 6: return 1;    // F portamento naik
            case 7: return 3;    // G tone portamento
            case 8: return 4;    // H vibrato
            case 10: return 0;   // J arpeggio
            case 11: return 6;   // K vibrato+geser volume
            case 12: return 5;   // L porta+geser volume
            case 15: return 9;   // O offset sampel
            case 18: return 7;   // R tremolo
            case 20: return 15;  // T tempo
            case 24: return 8;   // X pan (param digeser pemanggil)
            default: return -1;
        }
    }

    // ===== S3M (Scream Tracker 3) =====

    static MesinTracker.Lagu bacaS3m(byte[] b) throws IOException {
        if (b.length < 96 || !MesinDekodePcm.teks(b, 44, "SCRM"))
            throw new IOException("Bukan berkas S3M");
        int jumlahUrutan = le16(b, 32);
        int jumlahInstrumen = le16(b, 34);
        int jumlahPola = le16(b, 36);
        MesinTracker.Lagu lagu = new MesinTracker.Lagu();
        lagu.format = "S3M";
        lagu.kecepatan = Math.max(1, u8(b, 49));
        lagu.tempo = Math.max(32, u8(b, 50));
        lagu.volumeGlobal = Math.min(64, u8(b, 48));
        // Peta kanal: 32 byte di 64; 255 = mati, bit7 = AdLib.
        int[] petaKanal = new int[32];
        Arrays.fill(petaKanal, -1);
        int kanal = 0;
        lagu.panKanal = new int[32];
        for (int i = 0; i < 32; i++) {
            int v = u8(b, 64 + i);
            if (v == 255 || (v & 0x80) != 0) continue;
            petaKanal[i] = kanal++;
            lagu.panKanal[petaKanal[i]] = (v & 0xF) < 8 ? 64 : 192;
        }
        lagu.kanal = Math.max(1, kanal);
        lagu.panKanal = Arrays.copyOf(lagu.panKanal, lagu.kanal);
        boolean panDefault = u8(b, 53) == 252;
        int pos = 96;
        lagu.urutan = new int[jumlahUrutan];
        for (int i = 0; i < jumlahUrutan; i++)
            lagu.urutan[i] = u8(b, pos + i);
        // Urutan 254/255 adalah penanda; buang dari daftar main.
        lagu.urutan = Arrays.stream(lagu.urutan)
                .filter(v -> v < 254).toArray();
        pos += jumlahUrutan;
        int[] paraInstrumen = new int[jumlahInstrumen];
        for (int i = 0; i < jumlahInstrumen; i++)
            paraInstrumen[i] = le16(b, pos + i * 2);
        pos += jumlahInstrumen * 2;
        int[] paraPola = new int[jumlahPola];
        for (int i = 0; i < jumlahPola; i++)
            paraPola[i] = le16(b, pos + i * 2);
        pos += jumlahPola * 2;
        if (panDefault && pos + 32 <= b.length)
            for (int i = 0; i < 32; i++) {
                int v = u8(b, pos + i);
                if (petaKanal[i] >= 0 && (v & 0x20) != 0)
                    lagu.panKanal[petaKanal[i]] = (v & 0xF) * 17;
            }
        lagu.sampel.add(null);
        for (int i = 0; i < jumlahInstrumen; i++) {
            lagu.sampel.add(bacaInstrumenS3m(b, paraInstrumen[i] * 16));
        }
        for (int p = 0; p < jumlahPola; p++) {
            MesinTracker.Sel[][] pola =
                    new MesinTracker.Sel[64][lagu.kanal];
            for (int r = 0; r < 64; r++)
                for (int c = 0; c < lagu.kanal; c++)
                    pola[r][c] = new MesinTracker.Sel();
            int o = paraPola[p] * 16;
            if (o > 0 && o + 2 <= b.length) {
                int panjang = le16(b, o);
                int q = o + 2, akhir = Math.min(b.length, o + panjang);
                int baris = 0;
                while (q < akhir && baris < 64) {
                    int kepala = u8(b, q++);
                    if (kepala == 0) { baris++; continue; }
                    int cAsli = kepala & 31;
                    int c = cAsli < 32 ? petaKanal[cAsli] : -1;
                    MesinTracker.Sel sel = c >= 0
                            ? pola[baris][c] : new MesinTracker.Sel();
                    if ((kepala & 32) != 0) {
                        int nada = u8(b, q++);
                        sel.instrumen = u8(b, q++);
                        if (nada == 254) sel.nada = 120;
                        else if (nada != 255)
                            sel.nada = (nada >> 4) * 12 + (nada & 0xF);
                    }
                    if ((kepala & 64) != 0)
                        sel.volume = Math.min(64, u8(b, q++));
                    if ((kepala & 128) != 0) {
                        int efek = u8(b, q++);
                        int param = u8(b, q++);
                        sel.efek = Math.max(0, efekHuruf(efek));
                        sel.param = efek == 20
                                ? Math.max(32, param)
                                : efek == 24 ? param : param;
                        if (efek == 1) sel.param = Math.max(1, param);
                    }
                }
            }
            lagu.pola.add(pola);
        }
        return lagu;
    }

    private static MesinTracker.Sampel bacaInstrumenS3m(byte[] b,
                                                        int dasar) {
        MesinTracker.Sampel s = new MesinTracker.Sampel();
        if (dasar <= 0 || dasar + 80 > b.length || u8(b, dasar) != 1)
            return s; // bukan sampel PCM (AdLib/kosong)
        int paraData = (u8(b, dasar + 13) << 16) | le16(b, dasar + 14);
        int panjang = le32(b, dasar + 16);
        s.loopMulai = le32(b, dasar + 20);
        int loopAkhir = le32(b, dasar + 24);
        s.volume = Math.min(64, u8(b, dasar + 28));
        int bendera = u8(b, dasar + 31);
        s.loop = (bendera & 1) != 0;
        boolean stereo = (bendera & 2) != 0;
        boolean bit16 = (bendera & 4) != 0;
        int c2spd = le32(b, dasar + 32);
        if (c2spd > 0) s.penalaan = c2spd / 8363.0;
        s.loopPanjang = Math.max(0, loopAkhir - s.loopMulai);
        int mulai = paraData * 16;
        int bytePer = (bit16 ? 2 : 1) * (stereo ? 2 : 1);
        int frame = Math.min(panjang,
                Math.max(0, (b.length - mulai) / bytePer));
        s.data = new float[frame];
        for (int i = 0; i < frame; i++) {
            int o = mulai + i * bytePer;
            if (bit16) s.data[i] = (short) le16(b, o) / 32768f;
            else s.data[i] = ((b[o] & 0xFF) - 128) / 128f;
        }
        return s;
    }

    // ===== XM (FastTracker II) =====

    static MesinTracker.Lagu bacaXm(byte[] b) throws IOException {
        if (b.length < 80
                || !MesinDekodePcm.teks(b, 0, "Extended Module:"))
            throw new IOException("Bukan berkas XM");
        int ukuranKepala = le32(b, 60);
        int jumlahUrutan = le16(b, 64);
        int kanal = le16(b, 68);
        int jumlahPola = le16(b, 70);
        int jumlahInstrumen = le16(b, 72);
        MesinTracker.Lagu lagu = new MesinTracker.Lagu();
        lagu.format = "XM";
        lagu.kanal = Math.max(1, kanal);
        lagu.kecepatan = Math.max(1, le16(b, 76));
        lagu.tempo = Math.max(32, le16(b, 78));
        lagu.urutan = new int[jumlahUrutan];
        for (int i = 0; i < jumlahUrutan; i++)
            lagu.urutan[i] = u8(b, 80 + i);
        int pos = 80 + 256; // urutan selalu 256 byte
        for (int p = 0; p < jumlahPola; p++) {
            int kepalaPola = le32(b, pos);
            int baris = le16(b, pos + 5);
            int ukuranData = le16(b, pos + 7);
            int q = pos + kepalaPola;
            int akhir = Math.min(b.length, q + ukuranData);
            MesinTracker.Sel[][] pola =
                    new MesinTracker.Sel[baris][lagu.kanal];
            for (int r = 0; r < baris; r++)
                for (int c = 0; c < lagu.kanal; c++)
                    pola[r][c] = new MesinTracker.Sel();
            int r = 0, c = 0;
            while (q < akhir && r < baris) {
                int kepala = u8(b, q++);
                MesinTracker.Sel sel = pola[r][c];
                if ((kepala & 0x80) != 0) {
                    if ((kepala & 1) != 0) sel.nada = nadaXm(u8(b, q++));
                    if ((kepala & 2) != 0) sel.instrumen = u8(b, q++);
                    if ((kepala & 4) != 0)
                        sel.volume = volumeXm(u8(b, q++), sel);
                    if ((kepala & 8) != 0) sel.efek = u8(b, q++);
                    if ((kepala & 16) != 0) sel.param = u8(b, q++);
                } else {
                    sel.nada = nadaXm(kepala);
                    sel.instrumen = u8(b, q++);
                    sel.volume = volumeXm(u8(b, q++), sel);
                    sel.efek = u8(b, q++);
                    sel.param = u8(b, q++);
                }
                if (++c >= lagu.kanal) { c = 0; r++; }
            }
            lagu.pola.add(pola);
            pos = q;
        }
        lagu.sampel.add(null);
        for (int i = 0; i < jumlahInstrumen; i++) {
            int kepalaIns = le32(b, pos);
            int jumlahSampel = kepalaIns >= 29 ? le16(b, pos + 27) : 0;
            MesinTracker.Sampel terpilih = new MesinTracker.Sampel();
            int q = pos + kepalaIns;
            if (jumlahSampel > 0) {
                int ukuranKepalaSampel = le32(b, pos + 29);
                // Peta nada->sampel ada di kepala instrumen; sampel
                // pertama dipakai (peta penuh jarang mengubah nada
                // dasar lagu satu-sampel per instrumen).
                int[][] kepalaSampel = new int[jumlahSampel][];
                for (int sIdx = 0; sIdx < jumlahSampel; sIdx++) {
                    kepalaSampel[sIdx] = new int[]{
                            le32(b, q), le32(b, q + 4), le32(b, q + 8),
                            u8(b, q + 12), (byte) u8(b, q + 13),
                            u8(b, q + 14), u8(b, q + 15),
                            (byte) u8(b, q + 16)};
                    q += ukuranKepalaSampel;
                }
                for (int sIdx = 0; sIdx < jumlahSampel; sIdx++) {
                    int[] ks = kepalaSampel[sIdx];
                    MesinTracker.Sampel s = bacaSampelXm(b, q, ks);
                    if (sIdx == 0) terpilih = s;
                    q += ks[0];
                }
            }
            lagu.sampel.add(terpilih);
            pos = q;
        }
        return lagu;
    }

    private static int nadaXm(int nada) {
        if (nada == 0) return -1;
        if (nada == 97) return 120;      // key off
        return nada - 1;                 // XM 49 = C-4 -> semitone 48
    }

    private static int volumeXm(int kolom, MesinTracker.Sel sel) {
        if (kolom >= 0x10 && kolom <= 0x50) return kolom - 0x10;
        sel.efekVolume = kolom;
        return -1;
    }

    private static MesinTracker.Sampel bacaSampelXm(byte[] b, int mulai,
                                                    int[] ks) {
        MesinTracker.Sampel s = new MesinTracker.Sampel();
        int panjang = ks[0];
        s.loopMulai = ks[1];
        s.loopPanjang = ks[2];
        s.volume = Math.min(64, ks[3]);
        int finetune = ks[4];
        int tipe = ks[5];
        s.pan = ks[6];
        s.nadaRelatif = ks[7];
        s.penalaan = Math.pow(2, finetune / 1536.0);
        s.loop = (tipe & 3) != 0;
        s.loopPingPong = (tipe & 3) == 2;
        boolean bit16 = (tipe & 16) != 0;
        int frame = bit16 ? panjang / 2 : panjang;
        frame = Math.min(frame, Math.max(0,
                (b.length - mulai) / (bit16 ? 2 : 1)));
        s.data = new float[frame];
        int nilai = 0;
        for (int i = 0; i < frame; i++) {
            if (bit16) {
                nilai += (short) le16(b, mulai + i * 2);
                s.data[i] = (short) nilai / 32768f;
            } else {
                nilai += b[mulai + i];
                s.data[i] = (byte) nilai / 128f;
            }
        }
        if (bit16) { s.loopMulai /= 2; s.loopPanjang /= 2; }
        return s;
    }
}
