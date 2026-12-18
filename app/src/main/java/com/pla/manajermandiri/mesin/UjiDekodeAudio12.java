package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;

/**
 * Uji sisa codec: koreksi ATRAC Advanced Lossless inti
 * ATRAC3/ATRAC3+ (plain + Rice) dan penguraian rincian
 * WMA Pro/Lossless/Voice, QCP SMV, ATRAC9, dan DVF/MSV
 * (SIPR, QCELP, EVRC, RALF, TwinVQ, dan ATRAC3+ sudah
 * bunyi, diuji di UjiDekodeAudio13/14/15).
 * Yang belum punya dekoder bunyi harus ditolak
 * jujur dengan rincian hasil urai dan gerbang isi tertutup.
 */
final class UjiDekodeAudio12 extends UjiMesin {
    private UjiDekodeAudio12() {}

    /** Penulis bit MSB untuk paket koreksi AAL sintetik. */
    private static final class TulisBit {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        int cur;
        int n;

        void tulis(int nilai, int bit) {
            for (int i = bit - 1; i >= 0; i--) {
                cur = (cur << 1) | ((nilai >> i) & 1);
                if (++n == 8) {
                    out.write(cur);
                    cur = 0;
                    n = 0;
                }
            }
        }

        byte[] selesai() {
            if (n > 0) out.write(cur << (8 - n));
            return out.toByteArray();
        }
    }

    private static String pesanGalat(byte[] b, String ext) {
        try {
            MesinDekodePcm.dekode(b, ext);
            return "";
        } catch (Exception e) {
            return String.valueOf(e.getMessage());
        }
    }

    static void jalankan() throws Exception {
        ujiKoreksiAalPlain();
        ujiKoreksiAalRice();
        ujiOmaAal();
        ujiRincianWma();
        ujiRincianReal();
        ujiQcpEvrcVqf();
        ujiAtracPlus9Dvf();
    }

    private static void ujiKoreksiAalPlain() throws Exception {
        TulisBit w = new TulisBit();
        w.tulis(0, 1); // cadangan
        w.tulis(2, 2); // dua kanal
        w.tulis(1, 2); // coding plain
        int[] kiri = {100, -200, 300, -400};
        int[] kanan = {-1, 2, -3, 4};
        for (int v : kiri) w.tulis(v & 0xFFFF, 16);
        for (int v : kanan) w.tulis(v & 0xFFFF, 16);
        int[][] hasil = MesinAtracAl.uraiKoreksi(w.selesai(), 4);
        boolean ok = true;
        for (int i = 0; i < 4; i++)
            ok &= hasil[0][i] == kiri[i] && hasil[1][i] == kanan[i];
        cek(ok, "koreksi AAL plain 16-bit terurai persis");
    }

    private static void ujiKoreksiAalRice() throws Exception {
        // Residu [0,1,-1,2] -> zigzag u [0,2,1,4], k=1:
        // kuosien [0,1,0,2], sisa [0,0,1,0].
        int[] kodeKuosien = {0b1, 0b00, 0b1, 0b011};
        int[] panjangKuosien = {1, 2, 1, 3};
        int[] sisa = {0, 0, 1, 0};
        TulisBit w = new TulisBit();
        w.tulis(0, 1);
        w.tulis(2, 2);
        w.tulis(0, 2); // coding prediktor+Rice
        w.tulis(0, 2); // dekolerasi L/R
        for (int sinyal = 0; sinyal < 2; sinyal++) {
            w.tulis(0, 4); // mode prediktor 0
            w.tulis(0, 2); // 1 partisi
            w.tulis(1, 5); // k Rice = 1
            for (int i = 0; i < 4; i++)
                w.tulis(kodeKuosien[i], panjangKuosien[i]);
            for (int i = 0; i < 4; i++) w.tulis(sisa[i], 1);
        }
        int[][] hasil = MesinAtracAl.uraiKoreksi(w.selesai(), 4);
        int[] harap = {0, 1, -1, 2};
        boolean ok = true;
        for (int i = 0; i < 4; i++)
            ok &= hasil[0][i] == harap[i]
                    && hasil[1][i] == harap[i];
        cek(ok, "koreksi AAL Rice mode-0 terurai persis");
    }

    /** OMA AAL sintetik: inti senyap + koreksi plain. */
    private static byte[] buatOmaAal(int idCodec) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] kepala = new byte[96];
        System.arraycopy("EA3".getBytes(), 0, kepala, 0, 3);
        kepala[5] = 0x60;
        kepala[6] = (byte) 0xFF;
        kepala[7] = (byte) 0xFF;
        kepala[32] = (byte) idCodec;
        kepala[33] = (byte) (idCodec == 34 ? 0x52 : 0x91);
        kepala[48] = (byte) (idCodec == 34 ? 0 : 1);
        boolean plus = idCodec == 33;
        int sampel = plus ? 2048 : 1024;
        byte[] inti;
        if (plus) {
            // Kata parameter inti ATRAC3+: paket 200 byte,
            // 44100 Hz, stereo.
            kepala[49] = 0x00;
            kepala[50] = 0x28;
            kepala[51] = 0x18;
            out.write(kepala, 0, kepala.length);
            // Bingkai ATRAC3+ senyap: satuan stereo bisu
            // 1 unit kuantisasi, lalu terminator.
            TulisBit b = new TulisBit();
            b.tulis(0, 1);      // bit awal
            b.tulis(1, 2);      // satuan stereo
            b.tulis(0, 5);      // 1 unit kuantisasi
            b.tulis(1, 1);      // bisu
            b.tulis(0, 2); b.tulis(0, 3); // panjang kata kiri
            b.tulis(0, 2); b.tulis(0, 3); // panjang kata kanan
            b.tulis(0, 1); b.tulis(0, 1); // tukar/balik
            b.tulis(0, 1); b.tulis(0, 1); // bentuk jendela
            b.tulis(0, 1); b.tulis(0, 1); // gain
            b.tulis(0, 1);      // nada
            b.tulis(0, 1);      // derau
            b.tulis(3, 2);      // terminator
            inti = new byte[200];
            byte[] bitInti = b.selesai();
            System.arraycopy(bitInti, 0, inti, 0,
                    bitInti.length);
        } else {
            // Kata parameter inti sama dengan fixture WAV
            // ATRAC3 nyata: paket 192 byte, 44100 Hz,
            // joint-stereo.
            kepala[49] = 0x02;
            kepala[50] = 0x20;
            kepala[51] = 0x18;
            out.write(kepala, 0, kepala.length);
            // Bingkai inti nyata dari fixture WAV ATRAC3
            // (data mulai byte 60, paket joint-stereo
            // 192 byte).
            byte[] wav = java.util.Base64.getDecoder().decode(
                    UjiDekodeAudio7Fixture.ATRAC3_WAV);
            inti = java.util.Arrays.copyOfRange(wav, 60,
                    60 + 192);
        }
        // Chunk 0: inti saja.
        tulisChunk(out, inti, null, sampel, false);
        // Chunk 1: inti + koreksi plain bernilai tetap.
        TulisBit w = new TulisBit();
        w.tulis(0, 1);
        w.tulis(2, 2);
        w.tulis(1, 2);
        for (int i = 0; i < sampel; i++) w.tulis(1000, 16);
        for (int i = 0; i < sampel; i++)
            w.tulis(-1000 & 0xFFFF, 16);
        tulisChunk(out, inti, w.selesai(), sampel, true);
        return out.toByteArray();
    }

    private static void tulisChunk(ByteArrayOutputStream out,
            byte[] inti, byte[] koreksi, int sampel,
            boolean terakhir) {
        int isi = inti.length + (koreksi == null ? 0 : koreksi.length);
        int padding = (8 - (isi & 7)) & 7;
        byte[] kepala = new byte[24];
        System.arraycopy("BLK".getBytes(), 0, kepala, 0, 3);
        kepala[3] = (byte) padding;
        int ukuran = isi + padding;
        kepala[4] = (byte) (ukuran >> 8);
        kepala[5] = (byte) ukuran;
        int s = sampel | (terakhir ? 0x8000 : 0);
        kepala[12] = (byte) (s >> 8);
        kepala[13] = (byte) s;
        out.write(kepala, 0, kepala.length);
        out.write(inti, 0, inti.length);
        if (koreksi != null) out.write(koreksi, 0, koreksi.length);
        for (int i = 0; i < padding; i++) out.write(0);
    }

    private static void ujiOmaAal() throws Exception {
        byte[] aal34 = buatOmaAal(34);
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(aal34, "oma");
        cek(h.fs == 44100 && h.kanalAsli == 2
                        && h.pcm.length / 2 == 1024
                        && h.format.contains("Advanced Lossless")
                        && h.format.contains("+ koreksi"),
                "OMA AAL inti ATRAC3 + koreksi bunyi (" + h.format
                        + ", frame " + h.pcm.length / 2 + ")");
        cek(MesinFormatAudio.bisaPutarIsi("lagu.oma", aal34)
                        && MesinFormatAudio.bisaEditIsi("lagu.oma", aal34),
                "gerbang isi OMA AAL inti ATRAC3 bisa putar+edit");
        byte[] aal33 = buatOmaAal(33);
        MesinDekodePcm.Hasil h33 =
                MesinDekodePcm.dekode(aal33, "oma");
        cek(h33.fs == 44100 && h33.kanalAsli == 2
                        && h33.pcm.length / 2 == 2048
                        && h33.format.contains("inti ATRAC3+")
                        && h33.format.contains("+ koreksi")
                        && Math.abs(h33.pcm[0]
                                - 1000 / 32768f) < 0.00001
                        && Math.abs(h33.pcm[1]
                                + 1000 / 32768f) < 0.00001,
                "OMA AAL inti ATRAC3+ + koreksi bunyi ("
                        + h33.format + ", frame "
                        + h33.pcm.length / 2 + ")");
        cek(MesinFormatAudio.bisaPutarIsi("lagu.oma", aal33)
                        && MesinFormatAudio.bisaEditIsi("lagu.oma",
                                aal33),
                "gerbang isi OMA AAL inti ATRAC3+ bisa putar+edit");
    }

    private static void ujiRincianWma() {
        String pro = MesinSisaRincian.rincianWma(0x0162, 6, 48000,
                48000, 8192, new byte[18]);
        cek(pro.contains("WMA Pro") && pro.contains("48000 Hz")
                        && pro.contains("6 kanal")
                        && pro.contains("384 kbps")
                        && pro.contains("blok 8192")
                        && pro.contains("data tambahan 18"),
                "rincian WMA Pro terurai: " + pro);
        String lossless = MesinSisaRincian.rincianWma(0x0163, 2,
                44100, 88200, 4096, new byte[18]);
        cek(lossless.contains("WMA Lossless"),
                "rincian WMA Lossless terurai: " + lossless);
        String voice = MesinSisaRincian.rincianWma(0x000A, 1, 16000,
                2000, 512, new byte[8]);
        cek(voice.contains("WMA Voice")
                        && voice.contains("16000 Hz"),
                "rincian WMA Voice terurai: " + voice);
    }

    private static void ujiRincianReal() {
        String sipr = MesinSisaRincian.rincianSipr(2, 8000, 1, 50);
        cek(sipr.contains("SIPR") && sipr.contains("flavor 2")
                        && sipr.contains("bingkai 37 byte"),
                "rincian SIPR terurai: " + sipr);
        byte[] lsd = new byte[24];
        System.arraycopy("LSD:".getBytes(), 0, lsd, 0, 4);
        lsd[5] = 1; // versi 1
        lsd[7] = 2; // kanal 2
        lsd[9] = 16; // 16 bit
        String ralf = MesinSisaRincian.rincianRalf(lsd, 44100, 2, 10);
        cek(ralf.contains("RALF") && ralf.contains("versi 1")
                        && ralf.contains("16 bit"),
                "rincian RALF terurai: " + ralf);
    }

    private static void ujiQcpEvrcVqf() {
        byte[] qcp = UjiDekodeAudio2Fixture.buatQcp();
        String pesanQcp = pesanGalat(qcp, "qcp");
        cek(pesanQcp.contains("EVRC") && pesanQcp.contains("chunk"),
                "QCP EVRC tanpa chunk data ditolak: " + pesanQcp);
        cek(MesinFormatAudio.bisaPutarIsi("suara.qcp", qcp),
                "gerbang isi QCP EVRC terbuka");
        byte[] evrc = new byte[1 + 22 + 1 + 2];
        evrc[0] = 4;
        evrc[23] = 1;
        try {
            MesinDekodePcm.Hasil h =
                    MesinDekodePcm.dekode(evrc, "evrc");
            cek(h.format.contains("EVRC mentah")
                            && h.pcm.length / 2 == 320,
                    "EVRC mentah bunyi 2 bingkai (" + h.format
                            + ")");
        } catch (Exception e) {
            cek(false, "EVRC mentah bunyi: " + e.getMessage());
        }
        byte[] vqf = UjiDekodeAudio2Fixture.buatVqf();
        String pesanVqf = pesanGalat(vqf, "vqf");
        cek(pesanVqf.contains("TwinVQ")
                        && pesanVqf.contains("96 kbps"),
                "VQF TwinVQ tanpa DATA ditolak: " + pesanVqf);
        cek(MesinFormatAudio.bisaPutarIsi("lagu.vqf", vqf),
                "gerbang isi VQF TwinVQ terbuka");
    }

    private static void ujiAtracPlus9Dvf() {
        // ATRAC9 RIFF fmt tag 0xFFFC.
        byte[] at9 = new byte[12 + 8 + 16 + 8];
        System.arraycopy("RIFF".getBytes(), 0, at9, 0, 4);
        System.arraycopy("WAVE".getBytes(), 0, at9, 8, 4);
        System.arraycopy("fmt ".getBytes(), 0, at9, 12, 4);
        at9[16] = 16;
        at9[20] = (byte) 0xFC;
        at9[21] = (byte) 0xFF;
        at9[22] = 2;
        at9[24] = (byte) (48000 & 0xFF);
        at9[25] = (byte) ((48000 >> 8) & 0xFF);
        at9[26] = (byte) ((48000 >> 16) & 0xFF);
        at9[32] = 0x00;
        at9[33] = 0x10; // blok 4096
        String pesanAt9 = pesanGalat(at9, "at9");
        cek(pesanAt9.contains("ATRAC9")
                        && pesanAt9.contains("48000 Hz"),
                "ATRAC9 ditolak dengan rincian: " + pesanAt9);
        byte[] dvf = new byte[64];
        System.arraycopy("MS_VOICE".getBytes(), 0, dvf, 0, 8);
        dvf[12] = 3;
        String pesanDvf = pesanGalat(dvf, "dvf");
        cek(pesanDvf.contains("LPEC Sony")
                        && pesanDvf.contains("mode kepala 3"),
                "DVF LPEC ditolak dengan rincian: " + pesanDvf);
        String pesanMsv = pesanGalat(new byte[64], "msv");
        cek(pesanMsv.contains("TRC/LPEC Sony"),
                "MSV TRC/LPEC ditolak jujur: " + pesanMsv);
        cek(!MesinFormatAudio.bisaPutarIsi("rekam.dvf", dvf),
                "gerbang isi DVF tertutup");
    }
}
