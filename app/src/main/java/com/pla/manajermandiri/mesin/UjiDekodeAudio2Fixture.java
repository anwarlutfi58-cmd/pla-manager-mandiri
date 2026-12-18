package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Pembangun fixture uji dekode gelombang 2: tracker MOD/S3M/XM/IT
 * berisi sampel nada 440 Hz ber-loop, DSD DSF/DFF hasil modulator
 * sigma-delta sendiri, VOC ADPCM hasil enkoder rakus sendiri, dan
 * kepala wadah WMA/Speex/QCP/VQF/OMA untuk uji pesan jujur.
 * Fixture tracker yang sama diterima libopenmpt (ffmpeg) dan
 * DSF/DFF/VOC diterima ffmpeg sebagai pembanding di VM.
 */
final class UjiDekodeAudio2Fixture {
    private UjiDekodeAudio2Fixture() {}

    private static void le16(byte[] b, int p, int v) {
        b[p] = (byte) v; b[p + 1] = (byte) (v >> 8);
    }

    private static void le32(byte[] b, int p, int v) {
        le16(b, p, v); le16(b, p + 2, v >> 16);
    }

    private static void be16(byte[] b, int p, int v) {
        b[p] = (byte) (v >> 8); b[p + 1] = (byte) v;
    }

    private static void be32(byte[] b, int p, int v) {
        be16(b, p, v >> 16); be16(b, p + 2, v);
    }

    private static void teks(byte[] b, int p, String s) {
        byte[] t = s.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(t, 0, b, p, t.length);
    }

    /** Sampel nada 440 Hz pada 8363 Hz, 8-bit bertanda. */
    private static byte[] sampelNada() {
        int n = 8363 / 2;
        byte[] s = new byte[n];
        for (int i = 0; i < n; i++)
            s[i] = (byte) (100 * Math.sin(2 * Math.PI * 440 * i / 8363));
        return s;
    }

    static byte[] buatTracker(String ext) {
        switch (ext) {
            case "mod": return buatMod();
            case "s3m": return buatS3m();
            case "xm": return buatXm();
            default: return buatIt();
        }
    }

    private static byte[] buatMod() {
        byte[] s = sampelNada();
        byte[] b = new byte[1084 + 64 * 4 * 4 + s.length];
        teks(b, 0, "NADA440");
        teks(b, 20, "nada");
        be16(b, 42, s.length / 2);
        b[45] = 64;
        be16(b, 46, 0);
        be16(b, 48, s.length / 2);
        b[950] = 1; b[951] = 127; b[952] = 0;
        teks(b, 1080, "M.K.");
        int pola = 1084;
        b[pola] = (byte) (428 >> 8);
        b[pola + 1] = (byte) 428;
        b[pola + 2] = 0x10;
        System.arraycopy(s, 0, b, pola + 64 * 4 * 4, s.length);
        return b;
    }

    private static byte[] buatS3m() {
        byte[] s = sampelNada();
        int insOff = 112, polaOff = 192, dataOff = 256;
        byte[] b = new byte[dataOff + s.length];
        teks(b, 0, "NADA440");
        b[28] = 0x1A; b[29] = 16;
        le16(b, 32, 1); le16(b, 34, 1); le16(b, 36, 1);
        le16(b, 40, 0x1300); le16(b, 42, 2);
        teks(b, 44, "SCRM");
        b[48] = 64; b[49] = 6; b[50] = 125; b[51] = (byte) 0xC0;
        for (int i = 0; i < 32; i++) b[64 + i] = (byte) 255;
        b[64] = 0; b[65] = 8;
        b[96] = 0;
        le16(b, 97, insOff / 16);
        le16(b, 99, polaOff / 16);
        int ins = insOff;
        b[ins] = 1;
        teks(b, ins + 1, "nada");
        le16(b, ins + 14, dataOff / 16);
        le32(b, ins + 16, s.length);
        le32(b, ins + 20, 0);
        le32(b, ins + 24, s.length);
        b[ins + 28] = 64; b[ins + 31] = 1;
        le32(b, ins + 32, 8363);
        teks(b, ins + 76, "SCRS");
        byte[] packed = new byte[66];
        packed[0] = 0x20; packed[1] = 0x40; packed[2] = 1;
        le16(b, polaOff, packed.length + 2);
        System.arraycopy(packed, 0, b, polaOff + 2, packed.length);
        for (int i = 0; i < s.length; i++)
            b[dataOff + i] = (byte) (s[i] ^ 0x80);
        return b;
    }

    private static byte[] buatXm() {
        byte[] s = sampelNada();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] hdr = new byte[80 + 256];
        teks(hdr, 0, "Extended Module: ");
        teks(hdr, 17, "NADA440");
        hdr[37] = 0x1A;
        teks(hdr, 38, "UjiSendiri");
        le16(hdr, 58, 0x0104);
        le32(hdr, 60, 276);
        le16(hdr, 64, 1); le16(hdr, 68, 4); le16(hdr, 70, 1);
        le16(hdr, 72, 1); le16(hdr, 74, 1);
        le16(hdr, 76, 6); le16(hdr, 78, 125);
        out.write(hdr, 0, hdr.length);
        byte[] data = new byte[4 + 255];
        data[0] = (byte) 0x87; data[1] = 49; data[2] = 1; data[3] = 0x50;
        Arrays.fill(data, 4, data.length, (byte) 0x80);
        byte[] pola = new byte[9 + data.length];
        le32(pola, 0, 9);
        le16(pola, 5, 64);
        le16(pola, 7, data.length);
        System.arraycopy(data, 0, pola, 9, data.length);
        out.write(pola, 0, pola.length);
        byte[] ins = new byte[263];
        le32(ins, 0, 263);
        teks(ins, 4, "nada");
        le16(ins, 27, 1);
        le32(ins, 29, 40);
        out.write(ins, 0, ins.length);
        byte[] sh = new byte[40];
        le32(sh, 0, s.length);
        le32(sh, 8, s.length);
        sh[12] = 64; sh[14] = 1; sh[15] = (byte) 128;
        out.write(sh, 0, sh.length);
        int prev = 0;
        for (byte v : s) {
            out.write((v - prev) & 0xFF);
            prev = v;
        }
        return out.toByteArray();
    }

    private static byte[] buatIt() {
        byte[] s = sampelNada();
        int sampOff = 208, polaOff = 288, dataOff = 352;
        byte[] b = new byte[dataOff + s.length];
        teks(b, 0, "IMPM");
        teks(b, 4, "NADA440");
        le16(b, 32, 1); le16(b, 36, 1); le16(b, 38, 1);
        le16(b, 40, 0x0214); le16(b, 42, 1);
        b[48] = (byte) 128; b[49] = 48; b[50] = (byte) 128;
        b[51] = 6; b[52] = 125;
        for (int i = 0; i < 64; i++) {
            b[64 + i] = (byte) (128 | 32);
            b[128 + i] = 64;
        }
        b[64] = 32; b[65] = 32;
        b[192] = 0;
        le32(b, 193, sampOff);
        le32(b, 197, polaOff);
        int sh = sampOff;
        teks(b, sh, "IMPS");
        b[sh + 17] = 64;
        b[sh + 18] = 1 | 16;
        b[sh + 19] = 64;
        le32(b, sh + 48, s.length);
        le32(b, sh + 56, s.length);
        le32(b, sh + 60, 8363);
        le32(b, sh + 72, dataOff);
        b[sh + 76] = 1;
        byte[] packed = new byte[68];
        packed[0] = (byte) 0x81; packed[1] = 0x03;
        packed[2] = 60; packed[3] = 1;
        le16(b, polaOff, packed.length);
        le16(b, polaOff + 2, 64);
        System.arraycopy(packed, 0, b, polaOff + 8, packed.length);
        System.arraycopy(s, 0, b, dataOff, s.length);
        return b;
    }

    // ===== DSD =====

    /** DSF (lsbDulu) atau DFF, nada 440 amp 0,5, DSD64 stereo. */
    static byte[] buatDsd(boolean dsf) {
        int fs = 2822400, n = fs / 4;
        byte[][] per = new byte[2][n / 8];
        double[] acc = new double[2];
        for (int i = 0; i < n; i++) {
            double v = 0.5 * Math.sin(2 * Math.PI * 440.0 * i / fs);
            for (int c = 0; c < 2; c++) {
                acc[c] += v;
                int bit = acc[c] >= 0 ? 1 : 0;
                acc[c] += bit != 0 ? -1 : 1;
                if (dsf) per[c][i / 8] |= (byte) (bit << (i % 8));
                else per[c][i / 8] |= (byte) (bit << (7 - i % 8));
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (dsf) {
            tulisChunkLe(out, "DSD ", new byte[16]);
            byte[] fmt = new byte[44];
            le32(fmt, 0, 1); le32(fmt, 8, 2); le32(fmt, 12, 2);
            le32(fmt, 16, fs); le32(fmt, 20, 1);
            le32(fmt, 24, n); le32(fmt, 32, 4096);
            tulisChunkLe(out, "fmt ", fmt);
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            for (int p = 0; p < per[0].length; p += 4096)
                for (int c = 0; c < 2; c++) {
                    int ambil = Math.min(4096, per[c].length - p);
                    data.write(per[c], p, ambil);
                    for (int i = ambil; i < 4096; i++) data.write(0);
                }
            tulisChunkLe(out, "data", data.toByteArray());
        } else {
            ByteArrayOutputStream prop = new ByteArrayOutputStream();
            prop.writeBytes("SND ".getBytes(StandardCharsets.US_ASCII));
            byte[] fsChunk = new byte[4];
            be32(fsChunk, 0, fs);
            tulisChunkBe(prop, "FS  ", fsChunk);
            byte[] chnl = new byte[10];
            be16(chnl, 0, 2);
            teks(chnl, 2, "MLFT"); teks(chnl, 6, "MRGT");
            tulisChunkBe(prop, "CHNL", chnl);
            tulisChunkBe(prop, "CMPR",
                    new byte[]{'D', 'S', 'D', ' ', 0});
            ByteArrayOutputStream isi = new ByteArrayOutputStream();
            byte[] fver = new byte[4];
            be32(fver, 0, 0x01050000);
            tulisChunkBe(isi, "FVER", fver);
            tulisChunkBe(isi, "PROP", prop.toByteArray());
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            for (int i = 0; i < per[0].length; i++) {
                data.write(per[0][i]);
                data.write(per[1][i]);
            }
            tulisChunkBe(isi, "DSD ", data.toByteArray());
            out.writeBytes("FRM8".getBytes(StandardCharsets.US_ASCII));
            tulisBe64(out, isi.size() + 4);
            out.writeBytes("DSD ".getBytes(StandardCharsets.US_ASCII));
            out.writeBytes(isi.toByteArray());
        }
        return out.toByteArray();
    }

    private static void tulisChunkLe(ByteArrayOutputStream out,
                                     String id, byte[] data) {
        out.writeBytes(id.getBytes(StandardCharsets.US_ASCII));
        long len = data.length + 12L;
        for (int i = 0; i < 8; i++) out.write((int) (len >> (8 * i)) & 0xFF);
        out.write(data, 0, data.length);
    }

    private static void tulisBe64(ByteArrayOutputStream out, long v) {
        for (int i = 7; i >= 0; i--) out.write((int) (v >> (8 * i)) & 0xFF);
    }

    private static void tulisChunkBe(ByteArrayOutputStream out,
                                     String id, byte[] data) {
        out.writeBytes(id.getBytes(StandardCharsets.US_ASCII));
        tulisBe64(out, data.length);
        out.write(data, 0, data.length);
        if ((data.length & 1) != 0) out.write(0);
    }

    // ===== VOC ADPCM =====

    /** Enkoder rakus mengikuti aturan ADPCM Creative terukur. */
    static byte[] buatVocAdpcm(int codec) {
        int fs = 22050, n = fs / 2;
        int[] target = new int[n];
        for (int i = 0; i < n; i++)
            target[i] = 128 + (int) (90 * Math.sin(
                    2 * Math.PI * 440.0 * i / fs));
        int pred = target[0], langkah = codec == 3 ? 4 : 1;
        int maks = codec == 1 ? 7 : codec == 2 ? 3 : 1;
        int[][] kode = new int[n - 1][2];
        for (int i = 1; i < n; i++) {
            int terbaikMag = 0, terbaikTanda = 0, terbaikNilai = pred;
            int terbaikBeda = Integer.MAX_VALUE;
            for (int mag = 0; mag <= maks; mag++)
                for (int tanda = 0; tanda <= 1; tanda++) {
                    if (mag == 0 && tanda != 0) continue;
                    int v = Math.max(0, Math.min(255, pred
                            + (tanda != 0 ? -mag * langkah
                            : mag * langkah)));
                    if (Math.abs(v - target[i]) < terbaikBeda) {
                        terbaikBeda = Math.abs(v - target[i]);
                        terbaikMag = mag; terbaikTanda = tanda;
                        terbaikNilai = v;
                    }
                }
            kode[i - 1] = new int[]{terbaikMag, terbaikTanda};
            pred = terbaikNilai;
            if (terbaikMag == 0)
                langkah = Math.max(codec == 3 ? 4 : 1, langkah / 2);
            else if ((codec == 1 && terbaikMag >= 5)
                    || (codec == 2 && terbaikMag >= 3)
                    || (codec == 3 && terbaikMag >= 1))
                langkah = Math.min(codec == 3 ? 32 : 8, langkah * 2);
        }
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        data.write(target[0]);
        int perByte = codec == 1 ? 2 : codec == 2 ? 3 : 4;
        for (int i = 0; i < kode.length; i += perByte) {
            int by = 0;
            for (int j = 0; j < perByte; j++) {
                int[] k = i + j < kode.length ? kode[i + j]
                        : new int[]{0, 0};
                if (codec == 1)
                    by |= ((k[1] << 3 | k[0]) << (j == 0 ? 4 : 0));
                else if (codec == 3)
                    by |= (k[1] << 1 | k[0]) << (6 - 2 * j);
                else if (j < 2)
                    by |= (k[1] << 2 | k[0]) << (5 - 3 * j);
                else
                    by |= k[1] << 1 | (k[0] & 1);
            }
            data.write(by);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes("Creative Voice File\u001a\u001a"
                .getBytes(StandardCharsets.ISO_8859_1));
        out.write(0); out.write(0x14); out.write(1); out.write(0x1F);
        out.write(0x11);
        byte[] isi = data.toByteArray();
        out.write(1);
        int len = isi.length + 2;
        out.write(len & 0xFF); out.write((len >> 8) & 0xFF);
        out.write((len >> 16) & 0xFF);
        out.write(256 - Math.round(1000000f / fs));
        out.write(codec);
        out.write(isi, 0, isi.length);
        out.write(0);
        return out.toByteArray();
    }

    // ===== Kepala wadah belum-dekode =====

    private static byte[] guidBerkas(String teksGuid) {
        String hex = teksGuid.replace("-", "");
        int[] urutan = {3, 2, 1, 0, 5, 4, 7, 6, 8, 9, 10, 11, 12, 13, 14, 15};
        byte[] g = new byte[16];
        for (int i = 0; i < 16; i++)
            g[i] = (byte) Integer.parseInt(
                    hex.substring(urutan[i] * 2, urutan[i] * 2 + 2), 16);
        return g;
    }

    /** ASF minimal: properti aliran WMA2 + objek DRM bila diminta. */
    static byte[] buatAsf(boolean drm) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] kepala = new byte[30];
        System.arraycopy(guidBerkas(
                "75b22630-668e-11cf-a6d9-00aa0062ce6c"), 0, kepala, 0, 16);
        le32(kepala, 24, drm ? 2 : 1);
        out.write(kepala, 0, kepala.length);
        byte[] aliran = new byte[24 + 78];
        System.arraycopy(guidBerkas(
                "b7dc0791-a9b7-11cf-8ee6-00c00c205365"), 0, aliran, 0, 16);
        le32(aliran, 16, aliran.length);
        int o = 24 + 16 + 16 + 8 + 4 + 4 + 2 + 4;
        le16(aliran, o, 0x0161);
        le16(aliran, o + 2, 2);
        le32(aliran, o + 4, 44100);
        out.write(aliran, 0, aliran.length);
        if (drm) {
            byte[] objek = new byte[24 + 32];
            System.arraycopy(guidBerkas(
                    "2211b3fb-bd23-11d2-b4b7-00a0c955fc6e"),
                    0, objek, 0, 16);
            le32(objek, 16, objek.length);
            out.write(objek, 0, objek.length);
        }
        return out.toByteArray();
    }

    static byte[] buatSpeex() {
        byte[] b = new byte[128];
        teks(b, 0, "OggS");
        teks(b, 28, "Speex   ");
        le32(b, 28 + 36, 16000);
        le32(b, 28 + 40, 1);
        le32(b, 28 + 48, 1);
        return b;
    }

    static byte[] buatQcp() {
        byte[] b = new byte[256];
        teks(b, 0, "RIFF");
        teks(b, 8, "QLCM");
        teks(b, 12, "fmt ");
        System.arraycopy(guidBerkas(
                "e689d48d-9076-46b5-91ef-736a5100ceb4"), 0, b, 32, 16);
        return b;
    }

    static byte[] buatVqf() {
        byte[] b = new byte[128];
        teks(b, 0, "TWIN");
        teks(b, 16, "COMM");
        be32(b, 20, 12);
        be32(b, 24, 1);
        be32(b, 28, 96);
        be32(b, 32, 44);
        return b;
    }

    static byte[] buatOma(boolean terenkripsi) {
        // Tag ea3 ukuran 6, lalu kepala EA3 96 byte: id enkripsi
        // di byte 6-7, id codec 0 (ATRAC3) di byte 32, parameter
        // paket 384 byte/44100 Hz/joint stereo di byte 33-35.
        byte[] b = new byte[16 + 96 + 384];
        teks(b, 0, "ea3");
        b[9] = 6;
        teks(b, 16, "EA3");
        b[16 + 5] = 0x60;
        b[16 + 6] = (byte) (terenkripsi ? 0 : 0xFF);
        b[16 + 7] = (byte) (terenkripsi ? 1 : 0xFF);
        b[16 + 32] = 0; // ATRAC3
        b[16 + 33] = 0x02;
        b[16 + 34] = 0x20;
        b[16 + 35] = 0x30;
        return b;
    }
}
