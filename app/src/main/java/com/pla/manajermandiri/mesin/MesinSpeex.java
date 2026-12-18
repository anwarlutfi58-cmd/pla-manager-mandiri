package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Dekoder Speex sendiri (narrowband/wideband/ultra-wideband)
 * dalam wadah Ogg, mengikuti spesifikasi terbuka Speex dan
 * RFC 5574. Paket Ogg diurai sendiri, frame CELP didekode
 * MesinSpeexNb/MesinSpeexSb, stereo intensitas (permintaan
 * in-band 9) disebarkan ke dua kanal. Data in-band lain
 * dilewati dengan panjang yang benar. Skala sinyal internal
 * dekoder 1,5 kali skala 16-bit, jadi keluaran dibagi 49152
 * (terukur lawan ffmpeg: RMS nada/suara NB/WB/UWB cocok).
 */
final class MesinSpeex {
    private MesinSpeex() {}

    // Bit muatan permintaan in-band Speex per kode 0..15.
    private static final int[] BIT_INBAND = {
            1, 1, 4, 4, 4, 4, 4, 4, 8, 8, 16, 16, 32, 32, 64, 64};
    private static final float[] RASIO_STEREO = {
            0.25f, 0.315f, 0.397f, 0.5f};

    static MesinDekodePcm.Hasil dekode(byte[] b) throws IOException {
        List<byte[]> paket = uraiOgg(b);
        if (paket.isEmpty() || paket.get(0).length < 80
                || !MesinDekodePcm.teks(paket.get(0), 0, "Speex   "))
            throw new IOException("Kepala Speex tidak ditemukan");
        byte[] kepala = paket.get(0);
        int fs = MesinDekodePcm.le32(kepala, 36);
        int mode = MesinDekodePcm.le32(kepala, 40);
        int kanal = MesinDekodePcm.le32(kepala, 48);
        int framePerPaket = MesinDekodePcm.le32(kepala, 64);
        int kepalaEkstra = MesinDekodePcm.le32(kepala, 68);
        if (mode < 0 || mode > 2 || fs <= 0)
            throw new IOException("Mode Speex " + mode
                    + " tidak dikenal");
        if (kanal < 1 || kanal > 2)
            throw new IOException("Speex " + kanal
                    + " kanal belum didukung");
        MesinSpeexLapisan lapisan = new MesinSpeexNb();
        if (mode >= 1) lapisan = new MesinSpeexSb(lapisan, false);
        if (mode >= 2) lapisan = new MesinSpeexSb(lapisan, true);
        String[] namaMode = {"narrowband", "wideband",
                "ultra-wideband"};
        List<Float> mono = new ArrayList<>();
        Stereo stereo = new Stereo();
        int mulai = 1 + 1 + Math.max(0, kepalaEkstra);
        for (int p = mulai; p < paket.size(); p++) {
            MesinSpeexBit bit = new MesinSpeexBit(paket.get(p));
            int batas = framePerPaket > 0 ? framePerPaket : 100;
            for (int f = 0; f < batas; f++) {
                if (!lewatiInband(bit, stereo)) break;
                float[] frame = lapisan.dekodeFrame(bit);
                if (kanal == 2) stereo.sebar(frame, mono);
                else for (float v : frame) mono.add(v / 49152f);
            }
        }
        if (mono.isEmpty())
            throw new IOException("Speex " + namaMode[mode]
                    + " tidak berisi frame bunyi");
        float[] antar = new float[mono.size()];
        for (int i = 0; i < antar.length; i++)
            antar[i] = MesinDekodePcm.jepit(mono.get(i));
        return MesinDekodePcm.hasilStereo(antar, kanal, fs,
                "Speex " + namaMode[mode], 0);
    }

    /**
     * Lewati data/permintaan in-band sebelum frame. Kembalikan
     * false bila terminator paket tercapai.
     */
    private static boolean lewatiInband(MesinSpeexBit bit,
            Stereo stereo) throws IOException {
        while (true) {
            if (bit.sisa() < 5) return false;
            int intip = bit.intip(5);
            if ((intip & 16) != 0) return true; // bukan narrowband
            int mode = intip & 15;
            if (mode <= 8) return true;
            bit.baca(5);
            if (mode == 15) return false;
            if (mode == 13) {
                int ukuran = bit.baca(4);
                bit.lewati(8 * ukuran);
            } else if (mode == 14) {
                int kode = bit.baca(4);
                if (kode == 9) stereo.atur(bit.baca(8));
                else bit.lewati(BIT_INBAND[kode]);
            } else {
                throw new IOException("Frame Speex rusak (mode "
                        + mode + ")");
            }
        }
    }

    /** Urai halaman Ogg menjadi daftar paket aliran pertama. */
    private static List<byte[]> uraiOgg(byte[] b) {
        List<byte[]> paket = new ArrayList<>();
        List<Byte> berjalan = new ArrayList<>();
        int serial = 0;
        boolean adaSerial = false;
        int pos = 0;
        while (pos + 27 <= b.length) {
            if (!MesinDekodePcm.teks(b, pos, "OggS")) {
                pos++;
                continue;
            }
            int segmen = b[pos + 26] & 0xFF;
            if (pos + 27 + segmen > b.length) break;
            int seriHalaman = MesinDekodePcm.le32(b, pos + 14);
            int data = pos + 27 + segmen;
            int total = 0;
            for (int i = 0; i < segmen; i++)
                total += b[pos + 27 + i] & 0xFF;
            if (data + total > b.length) break;
            if (!adaSerial) {
                serial = seriHalaman;
                adaSerial = true;
            }
            if (seriHalaman == serial) {
                int q = data;
                for (int i = 0; i < segmen; i++) {
                    int len = b[pos + 27 + i] & 0xFF;
                    for (int j = 0; j < len; j++)
                        berjalan.add(b[q + j]);
                    q += len;
                    if (len < 255) {
                        byte[] p = new byte[berjalan.size()];
                        for (int j = 0; j < p.length; j++)
                            p[j] = berjalan.get(j);
                        paket.add(p);
                        berjalan.clear();
                    }
                }
            }
            pos = data + total;
        }
        return paket;
    }

    /** Stereo intensitas: satu sinyal mono disebar dua kanal. */
    private static final class Stereo {
        private float gainKiri = 1, gainKanan = 1;
        private float targetKiri = 1, targetKanan = 1;

        void atur(int nilai) {
            int tanda = (nilai >> 7) & 1;
            int e = (nilai >> 2) & 31;
            float rasio = RASIO_STEREO[nilai & 3];
            float seimbang = (float) Math.exp(
                    (tanda == 1 ? -1 : 1) * e / 4.0);
            targetKanan = (float) (Math.sqrt(2 / (rasio
                    * (1 + seimbang))));
            targetKiri = (float) (Math.sqrt(seimbang) * targetKanan);
        }

        void sebar(float[] frame, List<Float> keluar) {
            for (float v : frame) {
                gainKiri += (targetKiri - gainKiri) * 0.01f;
                gainKanan += (targetKanan - gainKanan) * 0.01f;
                keluar.add(v * gainKiri / 49152f);
                keluar.add(v * gainKanan / 49152f);
            }
        }
    }
}
