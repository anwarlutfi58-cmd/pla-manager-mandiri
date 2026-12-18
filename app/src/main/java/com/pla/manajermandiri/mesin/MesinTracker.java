package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Pemutar tracker tulisan sendiri (MOD/XM/IT/S3M): sampel PCM di
 * dalam berkas dimainkan ulang menurut pola, nada, volume, pan,
 * dan efek lazimnya, dirender menjadi PCM stereo 44100 Hz.
 * Berkas ini mesin campur bersama + pembaca MOD; S3M/XM/IT di
 * MesinTrackerLain memakai mesin yang sama.
 *
 * Batas jujur: efek yang sangat jarang (mis. filter IT, NNA
 * selain potong, makro MIDI) tidak ditiru; lagu yang memakainya
 * tetap bunyi dengan nada/volume/pan yang benar.
 */
final class MesinTracker {
    private MesinTracker() {}

    static final int FS = 44100;
    static final int MAKS_DETIK = 600;

    /** Satu sampel instrumen. */
    static final class Sampel {
        float[] data = new float[0];
        int loopMulai, loopPanjang;
        boolean loop, loopPingPong;
        int volume = 64;          // 0..64
        int pan = -1;             // 0..255, -1 = ikut kanal
        double penalaan = 1.0;    // pengali frekuensi (finetune)
        int nadaRelatif;          // geser semitone (XM/IT)
    }

    /** Satu sel pola yang sudah dinormalkan antar-format. */
    static final class Sel {
        int nada = -1;            // semitone mutlak (C-4 = 48) / -1
        int instrumen;            // 1-based, 0 = tidak ganti
        int volume = -1;          // 0..64, -1 = tidak ada
        int efek, param;
        int efekVolume;           // kolom volume XM/IT (kode mentah)
    }

    /** Keadaan satu kanal saat render. */
    static final class Kanal {
        Sampel sampel;
        double posisi, langkah;
        double frekuensi;
        int volume = 64, pan = 128;
        boolean bunyi;
        int nadaTerakhir = 48;
        int instrumenTerakhir;
        // Keadaan efek.
        int portaTujuan, portaKecepatan, vibratoPos, vibratoKecepatan,
                vibratoDalam, tremoloPos, tremoloKecepatan, tremoloDalam;
        double frekuensiDasar;
        int tundaPotong = -1, tundaNada = -1;
        Sel selTunda;
        int loopPolaBaris, loopPolaSisa;
    }

    /** Lagu ternormalkan: pola[indeks][baris][kanal]. */
    static final class Lagu {
        String format;
        int kanal;
        List<Sampel> sampel = new ArrayList<>(); // indeks 0 kosong
        List<Sel[][]> pola = new ArrayList<>();
        int[] urutan = new int[0];
        int barisPerPola = 64;
        int kecepatan = 6;        // tick per baris
        int tempo = 125;          // BPM
        int[] panKanal;
        int volumeGlobal = 64;
        boolean efekGayaS3m;      // huruf efek S3M/IT, bukan angka MOD
    }

    static MesinDekodePcm.Hasil dekode(byte[] b, String ext)
            throws IOException {
        Lagu lagu;
        switch (ext) {
            case "mod": lagu = MesinTrackerMod.baca(b); break;
            case "s3m": lagu = MesinTrackerLain.bacaS3m(b); break;
            case "xm": lagu = MesinTrackerLain.bacaXm(b); break;
            case "it": lagu = MesinTrackerIt.baca(b); break;
            default: throw new IOException("Tracker " + ext
                    + " tidak dikenal");
        }
        float[] pcm = render(lagu);
        if (pcm.length == 0)
            throw new IOException("Tracker " + lagu.format
                    + " tidak menghasilkan suara");
        MesinDekodePcm.Hasil h = new MesinDekodePcm.Hasil();
        h.pcm = pcm;
        h.fs = FS;
        h.kanalAsli = lagu.kanal;
        h.format = "Tracker " + lagu.format + " " + lagu.kanal
                + " kanal";
        return h;
    }

    // ===== Render =====

    private static float[] render(Lagu lagu) {
        List<float[]> potongan = new ArrayList<>();
        Kanal[] kanal = new Kanal[lagu.kanal];
        for (int i = 0; i < kanal.length; i++) {
            kanal[i] = new Kanal();
            kanal[i].pan = lagu.panKanal != null && i < lagu.panKanal.length
                    ? lagu.panKanal[i] : (i % 4 == 0 || i % 4 == 3 ? 64 : 192);
        }
        int kecepatan = lagu.kecepatan, tempo = lagu.tempo;
        int volumeGlobal = lagu.volumeGlobal;
        long totalFrame = 0;
        int lompatUrutan = -1, lompatBaris = -1;
        // Urutan dimainkan sekali; lompatan lagu (B) dihormati
        // tetapi tidak boleh berputar selamanya.
        boolean[] urutanPernah = new boolean[Math.max(1, lagu.urutan.length)];
        for (int u = 0; u < lagu.urutan.length; u++) {
            if (u < urutanPernah.length && urutanPernah[u]
                    && lompatUrutan >= 0) break;
            if (u < urutanPernah.length) urutanPernah[u] = true;
            lompatUrutan = -1;
            int indeksPola = lagu.urutan[u];
            if (indeksPola < 0 || indeksPola >= lagu.pola.size()) continue;
            Sel[][] pola = lagu.pola.get(indeksPola);
            int barisMulai = lompatBaris >= 0 ? lompatBaris : 0;
            lompatBaris = -1;
            for (int baris = barisMulai; baris < pola.length; baris++) {
                int tundaPola = 0;
                for (int c = 0; c < lagu.kanal; c++) {
                    Sel sel = pola[baris][c];
                    if (sel == null) continue;
                    int[] hasil = terapkanSel(lagu, kanal[c], sel, true);
                    if (hasil[0] >= 0) lompatUrutan = hasil[0];
                    if (hasil[1] >= 0) lompatBaris = hasil[1];
                    if (hasil[2] > 0) kecepatan = hasil[2];
                    if (hasil[3] > 0) tempo = hasil[3];
                    if (hasil[4] > 0) tundaPola = hasil[4];
                    if (hasil[5] >= 0) volumeGlobal = hasil[5];
                }
                int tickPerBaris = kecepatan * (1 + tundaPola);
                for (int tick = 0; tick < tickPerBaris; tick++) {
                    if (tick > 0)
                        for (int c = 0; c < lagu.kanal; c++) {
                            Sel sel = pola[baris][c];
                            if (sel != null)
                                terapkanTick(lagu, kanal[c], sel, tick);
                        }
                    int frameTick = Math.max(1,
                            (int) Math.round(FS * 2.5 / tempo));
                    float[] buf = new float[frameTick * 2];
                    campur(kanal, buf, volumeGlobal);
                    potongan.add(buf);
                    totalFrame += frameTick;
                    if (totalFrame > (long) FS * MAKS_DETIK) {
                        u = lagu.urutan.length;
                        baris = pola.length;
                        break;
                    }
                }
                if (lompatUrutan >= 0 || lompatBaris >= 0) {
                    if (lompatUrutan >= 0) u = lompatUrutan - 1;
                    break;
                }
            }
        }
        float[] pcm = new float[(int) Math.min(totalFrame, Integer.MAX_VALUE / 2) * 2];
        int tulis = 0;
        for (float[] p : potongan) {
            int ambil = Math.min(p.length, pcm.length - tulis);
            System.arraycopy(p, 0, pcm, tulis, ambil);
            tulis += ambil;
            if (tulis >= pcm.length) break;
        }
        // Normalkan lembut bila campuran melampaui 1.
        float puncak = 0;
        for (float v : pcm) puncak = Math.max(puncak, Math.abs(v));
        if (puncak > 1)
            for (int i = 0; i < pcm.length; i++) pcm[i] /= puncak;
        return pcm;
    }

    private static void campur(Kanal[] kanal, float[] buf,
                               int volumeGlobal) {
        int frame = buf.length / 2;
        double skala = 0.7 / Math.sqrt(Math.max(1, kanal.length))
                * (volumeGlobal / 64.0);
        for (Kanal k : kanal) {
            if (!k.bunyi || k.sampel == null
                    || k.sampel.data.length == 0 || k.volume == 0)
                continue;
            double gainKiri = skala * (k.volume / 64.0)
                    * (255 - k.pan) / 255.0 * 1.4;
            double gainKanan = skala * (k.volume / 64.0)
                    * k.pan / 255.0 * 1.4;
            int arah = 1;
            for (int i = 0; i < frame; i++) {
                int idx = (int) k.posisi;
                if (idx < 0 || idx >= k.sampel.data.length) {
                    if (!putarLoop(k)) { k.bunyi = false; break; }
                    idx = (int) k.posisi;
                    if (idx < 0 || idx >= k.sampel.data.length) break;
                }
                // Interpolasi linear antar-sampel.
                float a = k.sampel.data[idx];
                float b2 = idx + 1 < k.sampel.data.length
                        ? k.sampel.data[idx + 1] : a;
                double frac = k.posisi - idx;
                double v = a + (b2 - a) * frac;
                buf[i * 2] += (float) (v * gainKiri);
                buf[i * 2 + 1] += (float) (v * gainKanan);
                k.posisi += arah * k.langkah;
                if (k.sampel.loop && k.sampel.loopPanjang > 0) {
                    double akhirLoop = k.sampel.loopMulai
                            + k.sampel.loopPanjang;
                    if (k.posisi >= akhirLoop) {
                        if (k.sampel.loopPingPong) {
                            k.posisi = akhirLoop
                                    - (k.posisi - akhirLoop);
                            arah = -1;
                        } else {
                            k.posisi = k.sampel.loopMulai
                                    + (k.posisi - akhirLoop)
                                    % k.sampel.loopPanjang;
                        }
                    } else if (k.posisi < k.sampel.loopMulai && arah < 0) {
                        k.posisi = k.sampel.loopMulai
                                + (k.sampel.loopMulai - k.posisi);
                        arah = 1;
                    }
                }
            }
            k.langkah = Math.abs(k.langkah);
        }
    }

    private static boolean putarLoop(Kanal k) {
        if (k.sampel.loop && k.sampel.loopPanjang > 0) {
            k.posisi = k.sampel.loopMulai;
            return true;
        }
        return false;
    }

    /** Frekuensi nada semitone mutlak untuk sampel ini. */
    private static double frekuensiNada(Sampel s, int nada) {
        // C-4 (48) dimainkan pada 8363 Hz (acuan tracker lazim);
        // penalaan sampel menggesernya.
        return 8363.0 * Math.pow(2, (nada - 48 + s.nadaRelatif) / 12.0)
                * s.penalaan;
    }

    /**
     * Terapkan sel pada tick 0. Hasil: {lompatUrutan, lompatBaris,
     * kecepatan, tempo, tundaPola, volumeGlobal}, -1/0 = tidak ada.
     * Efek dinormalkan ke penomoran MOD (0..15, E=14 sub-efek);
     * pembaca S3M/IT menerjemahkan hurufnya ke nomor ini.
     */
    private static int[] terapkanSel(Lagu lagu, Kanal k, Sel sel,
                                     boolean tick0) {
        int[] hasil = {-1, -1, 0, 0, 0, -1};
        k.tundaPotong = -1;
        if (sel.instrumen > 0 && sel.instrumen < lagu.sampel.size()
                && lagu.sampel.get(sel.instrumen) != null) {
            k.sampel = lagu.sampel.get(sel.instrumen);
            k.instrumenTerakhir = sel.instrumen;
            k.volume = k.sampel.volume;
            if (k.sampel.pan >= 0) k.pan = k.sampel.pan;
        }
        boolean porta = sel.efek == 3 || sel.efek == 5;
        if (sel.nada >= 0 && sel.nada < 120 && k.sampel != null) {
            k.nadaTerakhir = sel.nada;
            double f = frekuensiNada(k.sampel, sel.nada);
            if (porta) {
                k.portaTujuan = (int) Math.round(f);
                if (sel.param > 0) k.portaKecepatan = sel.param;
            } else if (sel.efek == 14 && (sel.param >> 4) == 0xD) {
                k.tundaNada = sel.param & 0xF;
                k.selTunda = sel;
                k.frekuensiDasar = f;
            } else {
                k.frekuensi = k.frekuensiDasar = f;
                k.posisi = 0;
                k.bunyi = true;
            }
        } else if (sel.nada == 120) { // nada potong (XM/IT)
            k.bunyi = false;
        }
        if (sel.volume >= 0) k.volume = Math.min(64, sel.volume);
        int p = sel.param;
        switch (sel.efek) {
            case 8: k.pan = p; break;
            case 9: // offset sampel
                if (k.sampel != null && sel.nada >= 0)
                    k.posisi = Math.min(p * 256,
                            Math.max(0, k.sampel.data.length - 1));
                break;
            case 11: hasil[0] = p; break;
            case 12: k.volume = Math.min(64, p); break;
            case 13: hasil[1] = (p >> 4) * 10 + (p & 0xF); break;
            case 15:
                if (p > 0 && p < 32) hasil[2] = p;
                else if (p >= 32) hasil[3] = p;
                break;
            case 14:
                switch (p >> 4) {
                    case 0x8: k.pan = (p & 0xF) * 17; break;
                    case 0xA: k.volume = Math.min(64, k.volume + (p & 0xF)); break;
                    case 0xB: k.volume = Math.max(0, k.volume - (p & 0xF)); break;
                    case 0xC: k.tundaPotong = p & 0xF; break;
                    case 0xE: hasil[4] = p & 0xF; break;
                    default: break;
                }
                break;
            default: break;
        }
        if (k.bunyi && k.frekuensi > 0)
            k.langkah = k.frekuensi / FS;
        return hasil;
    }

    /** Efek per-tick (tick > 0): slide, vibrato, arpeggio, dsb. */
    private static void terapkanTick(Lagu lagu, Kanal k, Sel sel,
                                     int tick) {
        if (k.tundaNada == tick && k.selTunda != null) {
            k.frekuensi = k.frekuensiDasar;
            k.posisi = 0;
            k.bunyi = true;
            k.tundaNada = -1;
        }
        if (k.tundaPotong == tick) k.volume = 0;
        int p = sel.param;
        double f = k.frekuensi;
        switch (sel.efek) {
            case 0: // arpeggio
                if (p > 0) {
                    int geser = tick % 3 == 1 ? p >> 4
                            : tick % 3 == 2 ? p & 0xF : 0;
                    f = k.frekuensiDasar * Math.pow(2, geser / 12.0);
                }
                break;
            case 1: f = k.frekuensi * Math.pow(2, p / 192.0); break;
            case 2: f = k.frekuensi / Math.pow(2, p / 192.0); break;
            case 3: case 5: { // tone portamento menuju tujuan
                int kecepatan = p > 0 ? p : k.portaKecepatan;
                if (k.portaTujuan > 0 && kecepatan > 0) {
                    double rasio = Math.pow(2, kecepatan / 192.0);
                    if (f < k.portaTujuan)
                        f = Math.min(k.portaTujuan, f * rasio);
                    else if (f > k.portaTujuan)
                        f = Math.max(k.portaTujuan, f / rasio);
                    k.frekuensiDasar = f;
                }
                if (sel.efek == 5) geserVolume(k, p);
                break;
            }
            case 4: case 6: { // vibrato
                if ((p >> 4) > 0) k.vibratoKecepatan = p >> 4;
                if ((p & 0xF) > 0) k.vibratoDalam = p & 0xF;
                k.vibratoPos = (k.vibratoPos + k.vibratoKecepatan) & 63;
                double dalam = Math.sin(k.vibratoPos * Math.PI / 32)
                        * k.vibratoDalam / 128.0;
                f = k.frekuensiDasar * Math.pow(2, dalam);
                if (sel.efek == 6) geserVolume(k, p);
                break;
            }
            case 7: { // tremolo
                if ((p >> 4) > 0) k.tremoloKecepatan = p >> 4;
                if ((p & 0xF) > 0) k.tremoloDalam = p & 0xF;
                k.tremoloPos = (k.tremoloPos + k.tremoloKecepatan) & 63;
                break;
            }
            case 10: geserVolume(k, p); break;
            case 14:
                if ((p >> 4) == 1) f = k.frekuensi
                        * Math.pow(2, (p & 0xF) / 192.0);
                else if ((p >> 4) == 2) f = k.frekuensi
                        / Math.pow(2, (p & 0xF) / 192.0);
                break;
            default: break;
        }
        if (f > 0) {
            k.frekuensi = f;
            k.langkah = f / FS;
        }
    }

    private static void geserVolume(Kanal k, int p) {
        if ((p >> 4) > 0) k.volume = Math.min(64, k.volume + (p >> 4));
        else k.volume = Math.max(0, k.volume - (p & 0xF));
    }
}
