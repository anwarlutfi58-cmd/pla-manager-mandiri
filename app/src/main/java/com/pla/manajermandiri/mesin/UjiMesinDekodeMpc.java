package com.pla.manajermandiri.mesin;

import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Uji Musepack SV7/SV8. SV7: aliran nada dibuat enkoder uji sendiri
 * (analisis polyphase MesinMp3Dasar -> kuantisasi resolusi 7 ->
 * Huffman SV7), lalu dekoder harus mengonsumsi bit tiap bingkai
 * persis dan menghasilkan nada 440 Hz terukur. Ini bukan fixture
 * alat resmi Musepack (tidak ada di VM); buktinya konsumsi bit
 * persis + nada, bukan kesamaan dengan mpcdec.
 */
final class UjiMesinDekodeMpc {
    private UjiMesinDekodeMpc() {}

    static void jalankan() throws Exception {
        // Kelengkapan kode awalan semua tabel Huffman SV7.
        String[] semua = {MesinDekodeMpcTabel.HDR,
                MesinDekodeMpcTabel.SCFI, MesinDekodeMpcTabel.DSCF,
                MesinDekodeMpcTabel.Q1T0, MesinDekodeMpcTabel.Q1T1,
                MesinDekodeMpcTabel.Q2T0, MesinDekodeMpcTabel.Q2T1,
                MesinDekodeMpcTabel.Q3T0, MesinDekodeMpcTabel.Q3T1,
                MesinDekodeMpcTabel.Q4T0, MesinDekodeMpcTabel.Q4T1,
                MesinDekodeMpcTabel.Q5T0, MesinDekodeMpcTabel.Q5T1,
                MesinDekodeMpcTabel.Q6T0, MesinDekodeMpcTabel.Q6T1,
                MesinDekodeMpcTabel.Q7T0, MesinDekodeMpcTabel.Q7T1};
        boolean lengkap = true;
        for (String s : semua) {
            double total = 0;
            for (String e : s.split(","))
                total += Math.pow(2, -e.indexOf(':'));
            lengkap &= Math.abs(total - 1) < 1e-9;
        }
        UjiMesin.cek(lengkap,
                "tabel Huffman MPC SV7 lengkap (jumlah 2^-panjang=1)");

        byte[] berkas = buatAliranNada();
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(berkas);
        double e440 = MesinAudio.energiFrek(h.pcm, h.fs, 440);
        double e880 = MesinAudio.energiFrek(h.pcm, h.fs, 880);
        double rms = 0;
        for (float v : h.pcm) rms += v * v;
        rms = Math.sqrt(rms / Math.max(1, h.pcm.length));
        UjiMesin.cek(h.fs == 44100 && h.pcm.length == 20 * 1152 * 2,
                "MPC SV7 panjang gapless persis (" + h.pcm.length
                        + " sampel stereo)");
        UjiMesin.cek(e440 > 20 * Math.max(e880, 1e-12),
                "MPC SV7 nada 440 Hz dominan terukur (energi "
                        + e440 + " lawan 880 Hz " + e880 + ")");
        UjiMesin.cek(rms > 0.2 && rms < 0.5,
                "MPC SV7 amplitudo nada masuk akal (RMS " + rms
                        + ", asal 0,354)");

        ujiSv8();
    }


    /**
     * SV8 fixture mpcenc resmi 1.30.1: pendek = nada 440 Hz
     * amp 0,5 stereo 1152 sampel kualitas standar; senyap =
     * 44100 sampel hening. Sisa bit tiap blok AP diperiksa
     * dekoder sendiri (hanya bantalan byte yang boleh sisa).
     */
    private static void ujiSv8() throws Exception {
        String[] tabelSv8 = {MesinDekodeMpcSv8Tabel.BANDS,
                MesinDekodeMpcSv8Tabel.RES1,
                MesinDekodeMpcSv8Tabel.RES2,
                MesinDekodeMpcSv8Tabel.SCFI1,
                MesinDekodeMpcSv8Tabel.SCFI2,
                MesinDekodeMpcSv8Tabel.DSCF23,
                MesinDekodeMpcSv8Tabel.DSCF1,
                MesinDekodeMpcSv8Tabel.Q1,
                MesinDekodeMpcSv8Tabel.Q2T0,
                MesinDekodeMpcSv8Tabel.Q2T1,
                MesinDekodeMpcSv8Tabel.Q3,
                MesinDekodeMpcSv8Tabel.Q4,
                MesinDekodeMpcSv8Tabel.Q5T0,
                MesinDekodeMpcSv8Tabel.Q5T1,
                MesinDekodeMpcSv8Tabel.Q6T0,
                MesinDekodeMpcSv8Tabel.Q6T1,
                MesinDekodeMpcSv8Tabel.Q7T0,
                MesinDekodeMpcSv8Tabel.Q7T1,
                MesinDekodeMpcSv8Tabel.Q8T0,
                MesinDekodeMpcSv8Tabel.Q8T1,
                MesinDekodeMpcSv8Tabel.Q9};
        boolean lengkap = true;
        for (String t : tabelSv8) {
            double total = 0;
            for (String e : t.split(","))
                total += Math.pow(2, -e.indexOf(':'));
            lengkap &= Math.abs(total - 1) < 1e-9;
        }
        UjiMesin.cek(lengkap,
                "tabel Huffman MPC SV8 lengkap (jumlah 2^-panjang=1)");

        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(
                Base64.getDecoder().decode(SV8_PENDEK));
        double e440 = MesinAudio.energiFrek(h.pcm, h.fs, 440);
        double e1000 = MesinAudio.energiFrek(h.pcm, h.fs, 1000);
        double rms = 0;
        for (float v : h.pcm) rms += v * v;
        rms = Math.sqrt(rms / Math.max(1, h.pcm.length));
        UjiMesin.cek(h.format.equals("Musepack SV8") && h.fs == 44100
                        && h.kanalAsli == 2 && h.pcm.length == 1152 * 2,
                "MPC SV8 resmi panjang persis (" + h.pcm.length
                        + " sampel stereo)");
        UjiMesin.cek(e440 > 20 * Math.max(e1000, 1e-12),
                "MPC SV8 nada 440 Hz dominan terukur (energi "
                        + e440 + " lawan 1000 Hz " + e1000 + ")");
        UjiMesin.cek(rms > 0.3 && rms < 0.42,
                "MPC SV8 amplitudo nada masuk akal (RMS " + rms
                        + ", asal 0,354)");

        MesinDekodePcm.Hasil senyap = MesinDekodePcm.dekode(
                Base64.getDecoder().decode(SV8_SENYAP));
        double puncak = 0;
        for (float v : senyap.pcm)
            puncak = Math.max(puncak, Math.abs(v));
        UjiMesin.cek(senyap.pcm.length == 44100 * 2 && puncak == 0,
                "MPC SV8 senyap resmi tetap senyap ("
                        + senyap.pcm.length + " sampel)");

        // Fixture panjang resmi: 2 blok AP (bingkai kunci
        // kedua) dan mono; sisa bit AP harus tetap bantalan.
        MesinDekodePcm.Hasil stereo2 = MesinDekodePcm.dekode(
                Base64.getDecoder().decode(
                        UjiMesinDekodeMpcFixture.SV8_STEREO2));
        double e440Panjang = MesinAudio.energiFrek(
                stereo2.pcm, stereo2.fs, 440);
        double e1000Panjang = MesinAudio.energiFrek(
                stereo2.pcm, stereo2.fs, 1000);
        double rmsPanjang = 0;
        for (float v : stereo2.pcm) rmsPanjang += v * v;
        rmsPanjang = Math.sqrt(rmsPanjang / stereo2.pcm.length);
        UjiMesin.cek(stereo2.fs == 44100 && stereo2.kanalAsli == 2
                        && stereo2.pcm.length == 88200 * 2
                        && e440Panjang > 20 * Math.max(e1000Panjang, 1e-12)
                        && rmsPanjang > 0.3 && rmsPanjang < 0.42,
                "MPC SV8 stereo 2 blok AP nada 440 Hz dominan "
                        + "(RMS " + rmsPanjang + ")");

        MesinDekodePcm.Hasil mono = MesinDekodePcm.dekode(
                Base64.getDecoder().decode(
                        UjiMesinDekodeMpcFixture.SV8_MONO));
        double e880 = MesinAudio.energiFrek(mono.pcm, mono.fs, 880);
        double e440Mono = MesinAudio.energiFrek(mono.pcm, mono.fs, 440);
        double rmsMono = 0;
        for (float v : mono.pcm) rmsMono += v * v;
        rmsMono = Math.sqrt(rmsMono / mono.pcm.length);
        UjiMesin.cek(mono.fs == 44100 && mono.kanalAsli == 1
                        && mono.pcm.length == 44100 * 2
                        && e880 > 20 * Math.max(e440Mono, 1e-12)
                        && rmsMono > 0.3 && rmsMono < 0.42,
                "MPC SV8 mono nada 880 Hz dominan (RMS "
                        + rmsMono + ")");

        // Kepala MPCK rusak ditolak jelas, bukan bunyi asal.
        String pesan = "";
        try {
            MesinDekodePcm.dekode("MPCKxxxxxxxxxxxx".getBytes("US-ASCII"));
        } catch (Exception e) {
            pesan = e.getMessage();
        }
        UjiMesin.cek(pesan.contains("SV8"),
                "MPC SV8 rusak ditolak jelas: " + pesan);
    }

    private static final String SV8_PENDEK =
            "TVBDS1NIDcI081sIiQAAGxtSRwwBAAAAAAAAAABFSQegAR4BU08Ij0YAAABBUI8+"
            + "2oSbrtbr9ddrrrfgSAAAASSSQSCSMUVBh8AGAdAACBiYAcC0oFASqABkqAAOVoA4"
            + "tWABdeADWgATEAGvAAGIAViAEYgDswESxACNABmIACrQBC8AdsAliAFYgBfv/v/z"
            + "fsP+c22b9qpHhG3MN/CmZxtJm5gKMzCMj8nSIhWDloMVRFhXlHmBuuoUEC1P/N+h"
            + "53W4EZQxs5DhXD778D7PTxgxcFzNUlNr77w/cR+8GhthIQEDcXgsTcVOr6iDO5HC"
            + "YhBvLrQKiwp7+wOrRKmwgEPs8xRNCKWsA/ffv/ma88jmz1EaIu5H4cN/RGwgACng"
            + "Dkho1/E+7+J1B/OfdaHNQVLIh4Y25ekARkWJbDUbMLcWuXlpnn4Pq/2zP3XthgLA"
            + "4F9WF30s15P4Oh4RqLhX7vuXizxBg9nJpxFzrilIRA9sVx2TASn4DBJE29oPwfW/"
            + "vn/zdooK9GRwVK2ix7Ownzdj+jX/Q3KDVPN7On/mz+cbedTFoqZFisWHLiAWuWCB"
            + "FtD5+X3fp9GtsvdQZdJT7M4v92tTfSWnKlc+1t0aJtX3b6102twG8/PlTQTpyH3C"
            + "mUcLp1XJzJ9346O/u5GiAxrwxHHg3jNKEes5OP6V3l07PTKPNrrZ55b4w7bwGES6"
            + "x9TV7b/EpWdysL/f6fnNdOvLkQW9jwPSM2b+DN32zftgmM7i1bD6w1N/Un+wTkJ1"
            + "lV4f3QidOkxv7+9J+9nZD55QJczY/sD7m72sMbatD98Zpv68bJ9fCUhTow1remPn"
            + "K4AA+/371v3z9UAEs3JzmtWIi6uORlsi5ieKowOaid7oAcxhvKBDqIb+Apal5fv3"
            + "Q0LfDCtJj/o92gS+1yXPjh9ui99Rwt9SNbCvbexE3EkPp7Nz78+5mfeWYFOW+2Mw"
            + "lFIcJDRUVqyiLLqY9sTfNrmTuuwbWadTsb/33+rrzHA0J9trUfQc0y5OStcenRFa"
            + "ty4u5Mawvgd02KzJ9/ftbX5XWS6p5cfVA6AKRiIDMbx2dHAsHw1mztljjQdCbLXu"
            + "BjUn37o5t/eGwm0DF5M68Toz4XfLspV7Hox2N3329iMBIPLg5moCtp99ozY7yaBp"
            + "K9wzASEUePTLwsTmN6N7LzTG2aPx8ee7Z3sfff6t3KHHybuxaydwSvD026ebxvsW"
            + "90Dv2e290MpzVqzfff6uHGdIpVxu6iZr8etkS8srb6vNoFT3WVNK83Z49cf2fx0B"
            + "sKaX65BIY83V9m5K6wm1YVx3G7KsWn8TKK/EsChIVPFEjh0gZOF2Jm/yM/5A8jGa"
            + "g02v2uaFxvSwDDtjRXyoXBokwlRtaOpwJs2v7g3hLioPnMuGvKN4+aeHz/zK/5A7"
            + "n73L8UNcPsby1aSS7f9yRPBX+Ct0FlCIs99B/dpOStB/dpOStU4Nutts36622Yf8"
            + "BAAAAAAAAAAAANBYFABQKKANzACAUUAbsACgUAAbsAFAoQA3sAEAAgDfQAoFAAG/"
            + "AAYA4BvoAAADAN/AAwAUAMAAAHACAAYGABgAAAGAGAAgNACgAIBwBQAIGAEAAACA"
            + "AoAEAMAMAAAIAGAAAKAAHABCQBwAILAUAFAHAGACgBAAoAABoAUAAA2kw+zCO400"
            + "wwH/bhyx+ovPegOiiWcloJRyUclHJRyUclHJRyUclHJRyUclHJRyUclHJRyUclHJ"
            + "RyUclHJR8cvBf4XH3nfcgRLmSXmf1uewj7UAcU+S6EfvPvPvPvPvPvPvPvPvAaKD"
            + "RQaKDRQaKDRQaKDRQaKDRQaKDRfv+/1r+d76uEABFWbn1+wgN297P9/v9/v9/v9/"
            + "v9wfwfwfwfwfwfwfwfwfwfwfwf/vz/mclnMwlXGLmZuWATM+fPnz58+fPgCAEAIA"
            + "QAgBACAEAIAQAgBH359zdnGgROPFtf5gMr7I+/fv379+/fpKkqSpKkqSpKkqSpKk"
            + "qSv39o6193GsAKI8G3rDGQfN+/fv379+/fiJIkiSJIkiSJIkiSJIkifv75q4+8oR"
            + "6lXRw6o+O7X+fPnz58+fPgGgaBoGgaBoGgaBoGgaBv35/zOK4mIIpjCxs0IBMu8/"
            + "Pz8/Pz8/PzwEgJASAkBICQEgJASAkBICftH+bdhiAggXcGYBVbN////////+QCAQ"
            + "CAQCAQCAQCAQCB9/o1YOSGPobft1D2d5fffffffffEkkkkkkkkkkkkkkkkk5/VpB"
            + "8kg876AR/trrqxjGMYGIFAoFAoFAoFAoFAoF+0f5t92RCCZhxZgDO8WzZs2bNmzZ"
            + "sIZDIZDIZDIZDIZDIZD+0fZ92GLBqDewZgihf6NGjRo0aNGgHg8Hg8Hg8Hg8Hg8H"
            + "g+v1lBYCUvewDXnSlJJJAQBgYGBgYGBgYGBgdfrOKDFMXsHq4ta1ttoTDg4ODg4O"
            + "Dg4ODg6vx0iIGbOdAAJjOc5zZmYEggICAgICAgICAgJX47CIAKlOgKdS1rW22hMO"
            + "Dg4ODg4ODg4ODq/WcUEo3vYiritf/8BAYGBgYGBgYGBgYGr9Zw4MTvewUNra1rbb"
            + "QIIkSJEiRIkSJEjX9g4M0zQDia//8BAgQIECBAgQIECr+wYIaZoEN27u7u7ocOHD"
            + "hw4cOHDhw9fymG67yfmZJJJAyEIQhCEIQn8PeP/+AEAIAQAv4R8z/wBQCgFAKTIA"
            + "//8AAmQB//4AAFNUBgESwFNFAw==";
    private static final String SV8_SENYAP =
            "TVBDS1NIDnNb3U4IgthEABsbUkcMAQAAAAAAAAAARUkHoAEeAVNPCBEAAAAAQVAJ"
            + "D//////AU1QGARLQU0UD";
    /** Penulis bit kata-terbalik seperti aliran SV7. */
    private static final class Tulis {
        final byte[] b = new byte[1 << 20];
        long pos;
        void bit(int v) {
            int kata = (int) (pos / 32);
            int idx = kata * 4 + (3 - (int) ((pos % 32) / 8));
            if (v != 0) b[idx] |= (byte) (1 << (7 - (int) (pos % 8)));
            pos++;
        }
        void bit(int v, int n) {
            for (int i = n - 1; i >= 0; i--) bit((v >> i) & 1);
        }
        void kode(String kode) {
            for (char c : kode.toCharArray()) bit(c == '1' ? 1 : 0);
        }
        void tulisDi(long posisi, int v, int n) {
            long simpan = pos;
            pos = posisi;
            bit(v, n);
            pos = simpan;
        }
    }

    private static Map<Integer, String> balik(String s) {
        Map<Integer, String> m = new HashMap<>();
        for (String e : s.split(",")) {
            int t = e.indexOf(':');
            m.put(Integer.valueOf(e.substring(t + 1)),
                    e.substring(0, t));
        }
        return m;
    }

    private static byte[] buatAliranNada() {
        int fs = 44100, bingkai = 20, bandMaks = 15;
        // Analisis nada 440 Hz amp 0,5 kedua kanal.
        MesinMp3Dasar.Analisis[] analisis = {
                new MesinMp3Dasar.Analisis(),
                new MesinMp3Dasar.Analisis()};
        // sub[bingkai][kanal][band][36]
        double[][][][] sub = new double[bingkai + 1][2][32][36];
        for (int f = 0; f <= bingkai; f++)
            for (int n = 0; n < 36; n++) {
                double[] x = new double[32];
                int dasar = (f * 36 + n) * 32;
                for (int i = 0; i < 32; i++)
                    x[i] = 0.5 * Math.sin(2 * Math.PI * 440
                            * (dasar + i) / fs);
                for (int ch = 0; ch < 2; ch++) {
                    double[] s = analisis[ch].blok(x);
                    for (int band = 0; band < 32; band++)
                        sub[f][ch][band][n] = s[band];
                }
            }
        Map<Integer, String> hdr = balik(MesinDekodeMpcTabel.HDR);
        Map<Integer, String> scfi = balik(MesinDekodeMpcTabel.SCFI);
        Map<Integer, String> dscf = balik(MesinDekodeMpcTabel.DSCF);
        Map<Integer, String> q7 = balik(MesinDekodeMpcTabel.Q7T0);
        double cc = 1040.253968253968; // CC resolusi 7
        Tulis t = new Tulis();
        // Kepala 25 byte ditulis langsung.
        t.b[0] = 'M'; t.b[1] = 'P'; t.b[2] = '+'; t.b[3] = 7;
        for (int i = 0; i < 4; i++)
            t.b[4 + i] = (byte) (bingkai >> (8 * i));
        long bendera = ((long) bandMaks << 24) | (10L << 20);
        for (int i = 0; i < 4; i++)
            t.b[8 + i] = (byte) (bendera >> (8 * i));
        // Gapless=1, bingkai terakhir 1152: bit 160..171.
        t.pos = 160;
        t.bit(1);
        t.bit(1152, 11);
        t.pos = 200;
        int[][] scfLama = new int[2][32];
        for (int f = 0; f <= bingkai; f++) {
            long posisiPanjang = t.pos;
            t.bit(0, 20);
            long awalIsi = t.pos;
            int[][] res = new int[32][2];
            int[][] scf = new int[32][2];
            int[][][] q = new int[32][2][36];
            int bandTerpakai = -1;
            for (int band = 0; band <= bandMaks; band++)
                for (int ch = 0; ch < 2; ch++) {
                    double maks = 0;
                    for (int i = 0; i < 36; i++)
                        maks = Math.max(maks,
                                Math.abs(sub[f][ch][band][i]));
                    if (maks < 0.002) continue;
                    res[band][ch] = 7;
                    bandTerpakai = Math.max(bandTerpakai, band);
                    double idx = 1 + Math.log(maks / (cc * 31)
                            * 32768) / Math.log(0.8329806647658267);
                    scf[band][ch] = Math.max(0,
                            Math.min(63, (int) Math.round(idx)));
                    double faktor = cc * Math.pow(
                            0.8329806647658267, scf[band][ch] - 1)
                            / 32768;
                    for (int i = 0; i < 36; i++)
                        q[band][ch][i] = Math.max(-31, Math.min(31,
                                (int) Math.round(
                                        sub[f][ch][band][i] / faktor)));
                }
            for (int band = 0; band <= bandMaks; band++)
                for (int ch = 0; ch < 2; ch++) {
                    if (band == 0) {
                        t.bit(res[band][ch], 4);
                    } else {
                        int beda = res[band][ch] - res[band - 1][ch];
                        if (beda != 4 && hdr.containsKey(beda))
                            t.kode(hdr.get(beda));
                        else {
                            t.kode(hdr.get(4));
                            t.bit(res[band][ch], 4);
                        }
                    }
                }
            for (int band = 0; band <= bandTerpakai; band++)
                for (int ch = 0; ch < 2; ch++)
                    if (res[band][ch] != 0) t.kode(scfi.get(3));
            for (int band = 0; band <= bandTerpakai; band++)
                for (int ch = 0; ch < 2; ch++) {
                    if (res[band][ch] == 0) continue;
                    int beda = scf[band][ch] - scfLama[ch][band];
                    if (beda != 8 && dscf.containsKey(beda))
                        t.kode(dscf.get(beda));
                    else {
                        t.kode(dscf.get(8));
                        t.bit(scf[band][ch], 6);
                    }
                    scfLama[ch][band] = scf[band][ch];
                }
            for (int band = 0; band < 32; band++)
                for (int ch = 0; ch < 2; ch++) {
                    if (res[band][ch] == 0) continue;
                    t.bit(0); // tabel 0
                    for (int i = 0; i < 36; i++)
                        t.kode(q7.get(q[band][ch][i]));
                }
            int panjang = (int) (t.pos - awalIsi);
            t.tulisDi(posisiPanjang, panjang, 20);
            if (f == bingkai - 1) t.bit(1152, 11); // ekor gapless
        }
        int byteTotal = (int) ((t.pos + 31) / 32) * 4;
        byte[] hasil = new byte[byteTotal];
        System.arraycopy(t.b, 0, hasil, 0, byteTotal);
        return hasil;
    }
}
