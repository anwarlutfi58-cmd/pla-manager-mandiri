package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** WAV PCM/float: tulis dan baca. Tipe hasil tetap MesinBerkas.Wav. */
public final class MesinWav {
    private MesinWav() {}
    // ---------- WAV ----------
    /** bit 8/16/24/32 PCM; bit -32 float 32; bit -64 float 64. */
    public static byte[] tulisWav(float[] pcmStereo, int fs, int bit) {
        int bitNyata = Math.abs(bit);
        int bytesPer = bitNyata / 8, dataLen = (pcmStereo.length) * bytesPer;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try {
            o.write("RIFF".getBytes(StandardCharsets.US_ASCII)); le32(o, 36 + dataLen);
            o.write("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)); le32(o, 16);
            le16(o, bit < 0 ? 3 : 1); le16(o, 2); le32(o, fs);
            le32(o, fs * 2 * bytesPer); le16(o, 2 * bytesPer); le16(o, bitNyata);
            o.write("data".getBytes(StandardCharsets.US_ASCII)); le32(o, dataLen);
            for (float v : pcmStereo) {
                double c = Math.max(-1, Math.min(1, v));
                if (bit == -32) le32(o, Float.floatToIntBits((float) c));
                else if (bit == -64) {
                    long l = Double.doubleToLongBits(c);
                    for (int i = 0; i < 8; i++) o.write((int) (l >> (8 * i)) & 0xFF);
                } else if (bit == 16) le16(o, (int) Math.round(c * 32767));
                else if (bit == 24) {
                    int s = (int) Math.round(c * 8388607);
                    o.write(s & 0xFF); o.write((s >> 8) & 0xFF); o.write((s >> 16) & 0xFF);
                } else if (bit == 32) le32(o, (int) Math.round(c * 2147483647.0));
                else o.write((int) Math.round((c + 1) * 127.5));
            }
        } catch (IOException e) { throw new RuntimeException(e); }
        return o.toByteArray();
    }

    public static MesinBerkas.Wav bacaWav(byte[] b) throws IOException {
        if (b.length < 44 || !"RIFF".equals(new String(b, 0, 4, StandardCharsets.US_ASCII)))
            throw new IOException("Bukan berkas WAV");
        int fmt = 1, kanal = 2, fs = 44100, bit = 16, pos = 12;
        byte[] data = null;
        while (pos + 8 <= b.length) {
            String id = new String(b, pos, 4, StandardCharsets.US_ASCII);
            int len = le32(b, pos + 4);
            if (id.equals("fmt ")) {
                fmt = le16(b, pos + 8); kanal = le16(b, pos + 10);
                fs = le32(b, pos + 12); bit = le16(b, pos + 22);
            } else if (id.equals("data")) {
                int avail = Math.min(len, b.length - pos - 8);
                data = Arrays.copyOfRange(b, pos + 8, pos + 8 + avail);
            }
            pos += 8 + len + (len % 2);
        }
        if (data == null) throw new IOException("WAV tanpa data");
        int bytesPer = Math.max(1, bit / 8);
        int sampel = data.length / bytesPer;
        float[] mono = new float[sampel];
        for (int i = 0; i < sampel; i++) {
            int p = i * bytesPer;
            if (fmt == 3 && bit == 64) {
                long l = 0;
                for (int j = 7; j >= 0; j--) l = (l << 8) | (data[p + j] & 0xFFL);
                mono[i] = (float) Double.longBitsToDouble(l);
            }
            else if (fmt == 3 && bit == 32) mono[i] = Float.intBitsToFloat(le32(data, p));
            else if (bit == 16) mono[i] = (short) le16(data, p) / 32768f;
            else if (bit == 24) {
                int s = (data[p] & 0xFF) | ((data[p + 1] & 0xFF) << 8) | (data[p + 2] << 16);
                mono[i] = s / 8388608f;
            } else if (bit == 32) mono[i] = le32(data, p) / 2147483648f;
            else mono[i] = ((data[p] & 0xFF) - 128) / 128f;
        }
        MesinBerkas.Wav w = new MesinBerkas.Wav(); w.fs = fs; w.kanal = kanal;
        if (kanal == 2) w.pcm = mono;
        else {
            w.pcm = new float[sampel * 2];
            for (int i = 0; i < sampel; i++) { w.pcm[i * 2] = mono[i]; w.pcm[i * 2 + 1] = mono[i]; }
        }
        return w;
    }

    static void le16(OutputStream o, int v) throws IOException { o.write(v & 0xFF); o.write((v >> 8) & 0xFF); }

    static void le32(OutputStream o, int v) throws IOException {
        o.write(v & 0xFF); o.write((v >> 8) & 0xFF); o.write((v >> 16) & 0xFF); o.write((v >> 24) & 0xFF);
    }

    static int le16(byte[] b, int p) { return (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8); }

    static int le32(byte[] b, int p) {
        return (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8) | ((b[p + 2] & 0xFF) << 16) | (b[p + 3] << 24);
    }
}
