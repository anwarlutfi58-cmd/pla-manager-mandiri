package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Perender urutan nada MMF (SMAF) tulisan sendiri: trek skor
 * MTR format 0 (Handy Phone), 1 (Mobile terkompresi Huffman),
 * dan 2 (Mobile tak terkompresi) diurai menurut spesifikasi
 * SMAF, lalu nada-nadanya disintesis FM dua operator rancangan
 * sendiri (preset per program, volume/pan/ekspresi/bend/
 * modulasi dihormati, kanal ritme jadi bunyi perkusi sintesis).
 * Timbre chip MA asli (definisi voice eksklusif Yamaha) tidak
 * ditiru persis; yang dijanjikan nada, waktu, dan gate-nya
 * benar dan bisa diputar+diedit sebagai PCM.
 */
final class MesinDekodeMmfFm {
    private MesinDekodeMmfFm() {}

    private static final int FS = 44100;
    private static final int[] BASIS_MS = basisMs();

    private static int[] basisMs() {
        int[] t = new int[256];
        int[] nilai = {1, 2, 4, 5};
        for (int i = 0; i < 256; i++) {
            int kelompok = i >> 4;
            t[i] = i < 4 ? nilai[i]
                    : kelompok == 1 && (i & 15) < 4
                    ? nilai[i & 15] * 10 : 10;
        }
        return t;
    }

    private static final class Nada {
        double mulaiMs, gateMs;
        int kanal, nada, velocity, program, bank;
        double volume, pan, bendSemitone, modulasi;
        boolean ritme;
    }

    private static final class Kanal {
        int program, bank, volume = 100, ekspresi = 127, pan = 64;
        int modulasi, geserOktaf, velocityTerakhir = 64;
        double bend; // -1..1
    }

    /** Ada trek skor MTR dengan nada? Null bila tidak ada. */
    static MesinDekodePcm.Hasil render(byte[] b) throws IOException {
        List<Nada> nada = new ArrayList<>();
        boolean adaMtr = false;
        int pos = 8;
        while (pos + 8 <= b.length) {
            String id = MesinDekodePcm.ascii(b, pos, 3);
            long len = MesinDekodePcm.be32u(b, pos + 4);
            int isi = pos + 8;
            if (len > b.length) break;
            if (id.equals("MTR") && isi + 4 <= b.length) {
                adaMtr = true;
                bacaTrekSkor(b, isi, (int) Math.min(len,
                        b.length - isi), nada);
            }
            long berikut = (long) isi + len;
            if (berikut <= pos || berikut > b.length) break;
            pos = (int) berikut;
        }
        if (!adaMtr || nada.isEmpty()) return null;
        return sintesis(nada);
    }

    private static void bacaTrekSkor(byte[] b, int isi, int len,
                                     List<Nada> nada) throws IOException {
        int format = b[isi] & 0xFF;
        int basisD = BASIS_MS[b[isi + 2] & 0xFF];
        int basisG = BASIS_MS[b[isi + 3] & 0xFF];
        int kepala = format == 0 ? 6 : 20;
        int[] tipeKanal = new int[16];
        if (format == 0) {
            for (int ch = 0; ch < 4; ch++) {
                int v = (b[isi + 4 + ch / 2] >> (ch % 2 == 0 ? 4 : 0))
                        & 0xF;
                tipeKanal[ch] = v & 3;
            }
        } else {
            for (int ch = 0; ch < 16 && isi + 4 + ch < b.length; ch++)
                tipeKanal[ch] = b[isi + 4 + ch] & 3;
        }
        int q = isi + kepala;
        int akhir = isi + len;
        while (q + 8 <= akhir) {
            String sub = MesinDekodePcm.ascii(b, q, 4);
            long subLen = MesinDekodePcm.be32u(b, q + 4);
            int subIsi = q + 8;
            if (subLen > b.length) break;
            int subAkhir = (int) Math.min(akhir, subIsi + subLen);
            if (sub.equals("Mtsq")) {
                byte[] urutan = java.util.Arrays.copyOfRange(
                        b, subIsi, subAkhir);
                if (format == 1) urutan = bukaHuffman(urutan);
                if (format == 0)
                    bacaUrutan0(urutan, basisD, basisG, tipeKanal, nada);
                else if (format == 2 || format == 1)
                    bacaUrutan2(urutan, basisD, basisG, tipeKanal, nada);
                else
                    throw new IOException("MMF trek skor format "
                            + format + " belum bisa dirender sendiri");
            }
            long berikut = (long) subIsi + subLen;
            if (berikut <= q || berikut > akhir) break;
            q = (int) berikut;
        }
    }

    // ===== Format 1: Huffman dengan tabel di aliran =====

    private static final class Simpul {
        Simpul kiri, kanan;
        int daun = -1;
    }

    private static final class PembacaBit {
        final byte[] b;
        int posBit;
        PembacaBit(byte[] b, int mulaiByte) {
            this.b = b;
            posBit = mulaiByte * 8;
        }
        int bit() {
            if (posBit / 8 >= b.length) return 0;
            int v = (b[posBit / 8] >> (7 - posBit % 8)) & 1;
            posBit++;
            return v;
        }
        int baca(int n) {
            int v = 0;
            for (int i = 0; i < n; i++) v = (v << 1) | bit();
            return v;
        }
    }

    private static Simpul bacaPohon(PembacaBit pb, int dalam) {
        Simpul s = new Simpul();
        if (dalam > 32 || pb.bit() == 0) {
            s.daun = pb.baca(8);
            return s;
        }
        s.kiri = bacaPohon(pb, dalam + 1);
        s.kanan = bacaPohon(pb, dalam + 1);
        return s;
    }

    private static byte[] bukaHuffman(byte[] b) throws IOException {
        if (b.length < 5)
            throw new IOException("MMF format 1 terlalu kecil");
        int ukuran = MesinDekodePcm.be32(b, 0);
        if (ukuran < 0 || ukuran > 16 * 1024 * 1024)
            throw new IOException("MMF format 1 ukuran tidak sah");
        PembacaBit pb = new PembacaBit(b, 4);
        Simpul akar = bacaPohon(pb, 0);
        byte[] keluar = new byte[ukuran];
        for (int i = 0; i < ukuran; i++) {
            Simpul s = akar;
            while (s.daun < 0)
                s = pb.bit() == 0 ? s.kiri : s.kanan;
            keluar[i] = (byte) s.daun;
        }
        return keluar;
    }

    // ===== Format 2 (dan hasil buka format 1) =====

    private static final class Kursor {
        final byte[] b;
        int p;
        Kursor(byte[] b) { this.b = b; }
        int u8() { return p < b.length ? b[p++] & 0xFF : 0; }
        int vlq() {
            int v = 0;
            for (int i = 0; i < 4; i++) {
                int x = u8();
                v = (v << 7) | (x & 0x7F);
                if ((x & 0x80) == 0) break;
            }
            return v;
        }
    }

    private static void bacaUrutan2(byte[] u, int basisD, int basisG,
                                    int[] tipeKanal, List<Nada> nada) {
        Kursor k = new Kursor(u);
        Kanal[] kanal = buatKanal();
        double waktu = 0;
        while (k.p < u.length) {
            waktu += k.vlq() * (double) basisD;
            if (k.p >= u.length) break;
            int status = k.u8();
            int ch = status & 0x0F;
            switch (status & 0xF0) {
                case 0x80: case 0x90: {
                    int no = k.u8() & 0x7F;
                    int vel = (status & 0xF0) == 0x90
                            ? k.u8() & 0x7F
                            : kanal[ch].velocityTerakhir;
                    if ((status & 0xF0) == 0x90)
                        kanal[ch].velocityTerakhir = vel;
                    int gate = k.vlq();
                    tambahNada(nada, waktu, gate * (double) basisG,
                            ch, no, vel, kanal[ch], tipeKanal[ch]);
                    break;
                }
                case 0xB0: {
                    int cc = k.u8() & 0x7F, nilai = k.u8() & 0x7F;
                    kontrol(kanal[ch], cc, nilai);
                    break;
                }
                case 0xC0:
                    kanal[ch].program = k.u8() & 0x7F;
                    break;
                case 0xE0: {
                    int lsb = k.u8() & 0x7F, msb = k.u8() & 0x7F;
                    kanal[ch].bend = ((msb << 7 | lsb) - 8192) / 8192.0;
                    break;
                }
                case 0xA0: case 0xD0:
                    k.u8();
                    if ((status & 0xF0) == 0xA0) k.u8();
                    break;
                default:
                    if (status == 0xF0) {
                        int ukuran = k.vlq();
                        k.p = Math.min(u.length, k.p + ukuran);
                    } else if (status == 0xFF) {
                        int jenis = k.u8();
                        if (jenis == 0x2F) { k.u8(); return; }
                        // NOP FF 00; lain diabaikan satu byte.
                    } else {
                        return; // aliran rusak: berhenti jujur
                    }
            }
        }
    }

    // ===== Format 0 (Handy Phone) =====

    private static int durasi0(Kursor k) {
        int x = k.u8();
        if ((x & 0x80) == 0) return x;
        return 128 + ((x & 0x7F) << 7 | (k.u8() & 0x7F));
    }

    private static void bacaUrutan0(byte[] u, int basisD, int basisG,
                                    int[] tipeKanal, List<Nada> nada) {
        Kursor k = new Kursor(u);
        Kanal[] kanal = buatKanal();
        double waktu = 0;
        while (k.p < u.length) {
            if (k.p + 4 <= u.length && u[k.p] == 0 && u[k.p + 1] == 0
                    && u[k.p + 2] == 0 && u[k.p + 3] == 0) return;
            waktu += durasi0(k) * (double) basisD;
            if (k.p >= u.length) break;
            int d0 = k.u8();
            if (d0 == 0xFF) {
                int d1 = k.u8();
                if (d1 == 0xF0) {
                    int ukuran = k.u8();
                    k.p = Math.min(u.length, k.p + ukuran);
                }
                continue;
            }
            if (d0 == 0) {
                int d1 = k.u8();
                int ch = (d1 >> 6) & 3;
                int jenis = d1 & 0x3F;
                if ((jenis & 0x30) == 0x30) {
                    int nilai = k.u8();
                    switch (jenis & 0x0F) {
                        case 0: kanal[ch].program = nilai & 0x7F; break;
                        case 1: kanal[ch].bank = nilai; break;
                        case 2:
                            kanal[ch].geserOktaf = nilai <= 4 ? nilai
                                    : nilai >= 0x81 ? -(nilai - 0x80) : 0;
                            break;
                        case 3: kanal[ch].modulasi = nilai & 0x7F; break;
                        case 4:
                            kanal[ch].bend = ((nilai & 0x7F) - 64) / 64.0;
                            break;
                        case 7: kanal[ch].volume = nilai & 0x7F; break;
                        case 0xA: kanal[ch].pan = nilai & 0x7F; break;
                        case 0xB: kanal[ch].ekspresi = nilai & 0x7F; break;
                        default: break;
                    }
                } else if ((jenis & 0x30) == 0x20) {
                    kanal[ch].modulasi = pendekKePenuh(jenis & 0x0F);
                } else if ((jenis & 0x30) == 0x10) {
                    kanal[ch].bend =
                            (pendekKePenuh(jenis & 0x0F) - 64) / 64.0;
                } else {
                    kanal[ch].ekspresi = pendekKePenuh(jenis & 0x0F);
                }
                continue;
            }
            int ch = (d0 >> 6) & 3;
            int oktaf = (d0 >> 4) & 3;
            int no = d0 & 0x0F;
            int gate = durasi0(k);
            if (no < 1 || no > 12 || gate == 0) continue;
            int midi = 36 + oktaf * 12 + no
                    + kanal[ch].geserOktaf * 12;
            tambahNada(nada, waktu, gate * (double) basisG, ch,
                    Math.max(0, Math.min(127, midi)), 96, kanal[ch],
                    tipeKanal[ch]);
        }
    }

    private static int pendekKePenuh(int v) {
        int[] tabel = {0, 0, 31, 39, 47, 55, 63, 71, 79, 87, 95, 103,
                111, 119, 127, 127};
        return tabel[Math.max(0, Math.min(15, v))];
    }

    private static Kanal[] buatKanal() {
        Kanal[] kanal = new Kanal[16];
        for (int i = 0; i < 16; i++) kanal[i] = new Kanal();
        return kanal;
    }

    private static void kontrol(Kanal k, int cc, int nilai) {
        switch (cc) {
            case 0: case 32: k.bank = nilai; break;
            case 1: k.modulasi = nilai; break;
            case 7: k.volume = nilai; break;
            case 10: k.pan = nilai; break;
            case 11: k.ekspresi = nilai; break;
            case 120: case 123: break;
            default: break;
        }
    }

    private static void tambahNada(List<Nada> daftar, double mulai,
                                   double gate, int ch, int no, int vel,
                                   Kanal k, int tipeKanal) {
        if (gate <= 0 || vel <= 0) return;
        Nada n = new Nada();
        n.mulaiMs = mulai;
        n.gateMs = gate;
        n.kanal = ch;
        n.nada = no;
        n.velocity = vel;
        n.program = k.program;
        n.bank = k.bank;
        n.volume = (k.volume / 127.0) * (k.ekspresi / 127.0);
        n.pan = k.pan / 127.0;
        n.bendSemitone = k.bend * 2;
        n.modulasi = k.modulasi / 127.0;
        n.ritme = tipeKanal == 3 || k.bank >= 0x80 || ch == 9;
        daftar.add(n);
    }

    // ===== Sintesis FM dua operator =====

    private static MesinDekodePcm.Hasil sintesis(List<Nada> daftar) {
        double akhirMs = 0;
        for (Nada n : daftar)
            akhirMs = Math.max(akhirMs, n.mulaiMs + n.gateMs + 300);
        int frame = (int) Math.min(FS * 600L,
                Math.ceil(akhirMs / 1000 * FS));
        float[] pcm = new float[frame * 2];
        for (Nada n : daftar) bunyikan(pcm, n);
        // Normalisasi lembut bila tumpukan nada melebihi skala.
        float maks = 0;
        for (float v : pcm) maks = Math.max(maks, Math.abs(v));
        if (maks > 0.95f) {
            float skala = 0.95f / maks;
            for (int i = 0; i < pcm.length; i++) pcm[i] *= skala;
        }
        MesinDekodePcm.Hasil h = new MesinDekodePcm.Hasil();
        h.pcm = pcm;
        h.fs = FS;
        h.kanalAsli = 2;
        h.format = "MMF urutan nada FM/MA (sintesis FM sendiri, "
                + daftar.size() + " nada)";
        return h;
    }

    private static void bunyikan(float[] pcm, Nada n) {
        int mulai = (int) (n.mulaiMs / 1000 * FS);
        int gate = Math.max(1, (int) (n.gateMs / 1000 * FS));
        int lepas = FS * 3 / 10;
        double frek = 440 * Math.pow(2,
                (n.nada - 69 + n.bendSemitone) / 12.0);
        // Preset FM per keluarga program GM: rasio modulator,
        // indeks modulasi, dan laju redam amplop.
        double rasio, indeks, redam;
        int keluarga = n.program / 8;
        switch (keluarga) {
            case 0: rasio = 1; indeks = 1.2; redam = 2.5; break;
            case 1: rasio = 3.01; indeks = 2.5; redam = 4; break;
            case 2: rasio = 2; indeks = 1.5; redam = 6; break;
            case 3: rasio = 1; indeks = 0.8; redam = 1.2; break;
            case 4: rasio = 1.5; indeks = 2; redam = 3; break;
            case 5: rasio = 2; indeks = 1; redam = 0.8; break;
            case 6: rasio = 1; indeks = 0.6; redam = 0.7; break;
            case 7: rasio = 1; indeks = 1.8; redam = 1.5; break;
            default: rasio = 2.99; indeks = 2.2; redam = 3.5; break;
        }
        double amp = 0.35 * (n.velocity / 127.0)
                * Math.max(0.05, n.volume);
        double kiri = Math.cos(n.pan * Math.PI / 2);
        double kanan = Math.sin(n.pan * Math.PI / 2);
        long benih = 1234567L + n.nada * 7919L;
        for (int i = 0; i < gate + lepas; i++) {
            int pos = mulai + i;
            if (pos < 0 || pos * 2 + 1 >= pcm.length) continue;
            double t = i / (double) FS;
            double amplop;
            if (i < gate) {
                double serang = Math.min(1, i / (0.005 * FS));
                amplop = serang * (0.35 + 0.65
                        * Math.exp(-redam * t));
            } else {
                double tGate = gate / (double) FS;
                double dasar = 0.35 + 0.65 * Math.exp(-redam * tGate);
                amplop = dasar * Math.exp(-12 * (t - tGate));
            }
            double nilai;
            if (n.ritme) {
                benih = benih * 6364136223846793005L + 1442695040888963407L;
                double derau = ((benih >>> 33) / (double) (1L << 31)) - 1;
                double badan = Math.sin(2 * Math.PI
                        * Math.max(50, frek / 4) * Math.exp(-30 * t) * t);
                nilai = (derau * 0.6 + badan * 0.7)
                        * Math.exp(-18 * t);
            } else {
                double vibrato = 1 + n.modulasi * 0.01
                        * Math.sin(2 * Math.PI * 5.5 * t);
                double fase = 2 * Math.PI * frek * vibrato * t;
                double indeksSaat = indeks * Math.exp(-2 * t);
                nilai = Math.sin(fase + indeksSaat
                        * Math.sin(rasio * fase));
            }
            pcm[pos * 2] += (float) (amp * amplop * nilai * kiri);
            pcm[pos * 2 + 1] += (float) (amp * amplop * nilai * kanan);
        }
    }
}
