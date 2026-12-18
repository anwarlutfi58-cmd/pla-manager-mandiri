package com.pla.manajermandiri.mesin;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Base64;

/**
 * Tabel fakta format WMA Voice, dibuka sekali dari empat
 * berkas data terkemas. Isinya berurutan: delapan tabel
 * byte dekuantisasi LSP (3840+1600+960+768+5120+1280+
 * 1280+1536 byte), koefisien interpolasi LSP float
 * big-endian (640+640+1024+1024), rata-rata LSF double
 * big-endian (20+32), lalu float big-endian codebook
 * baku 1000, gain senyap 256, gain universal 64, gain
 * ACB/FCB masing-masing 128, interpolasi 153+32, energi
 * 128, dan daya denoise 12x64. Dekodernya tulisan
 * sendiri; tabel ini fakta format/codebook.
 */
final class MesinWmaVoiceTabel {
    private MesinWmaVoiceTabel() {}

    static final byte[] DQ_LSP10I;
    static final byte[] DQ_LSP16I1;
    static final byte[] DQ_LSP16I2;
    static final byte[] DQ_LSP16I3;
    static final byte[] DQ_LSP10R;
    static final byte[] DQ_LSP16R1;
    static final byte[] DQ_LSP16R2;
    static final byte[] DQ_LSP16R3;
    static final float[] INTER_LSP10_A;
    static final float[] INTER_LSP10_B;
    static final float[] INTER_LSP16_A;
    static final float[] INTER_LSP16_B;
    static final double[] RATA_LSF10;
    static final double[] RATA_LSF16;
    static final float[] CODEBOOK_BAKU;
    static final float[] GAIN_SENYAP;
    static final float[] GAIN_UNIVERSAL;
    static final float[] GAIN_ACB;
    static final float[] GAIN_FCB;
    static final float[] IPOL1;
    static final float[] IPOL2;
    static final float[] ENERGI;
    static final float[] DAYA_DENOISE;

    static {
        byte[] mentah = Base64.getDecoder().decode(
                MesinWmaVoiceTabel1.DATA
                        + MesinWmaVoiceTabel2.DATA
                        + MesinWmaVoiceTabel3.DATA
                        + MesinWmaVoiceTabel4.DATA);
        ByteBuffer buf = ByteBuffer.wrap(mentah)
                .order(ByteOrder.BIG_ENDIAN);
        DQ_LSP10I = ambilByte(buf, 3840);
        DQ_LSP16I1 = ambilByte(buf, 1600);
        DQ_LSP16I2 = ambilByte(buf, 960);
        DQ_LSP16I3 = ambilByte(buf, 768);
        DQ_LSP10R = ambilByte(buf, 5120);
        DQ_LSP16R1 = ambilByte(buf, 1280);
        DQ_LSP16R2 = ambilByte(buf, 1280);
        DQ_LSP16R3 = ambilByte(buf, 1536);
        INTER_LSP10_A = ambilFloat(buf, 640);
        INTER_LSP10_B = ambilFloat(buf, 640);
        INTER_LSP16_A = ambilFloat(buf, 1024);
        INTER_LSP16_B = ambilFloat(buf, 1024);
        RATA_LSF10 = ambilDouble(buf, 20);
        RATA_LSF16 = ambilDouble(buf, 32);
        CODEBOOK_BAKU = ambilFloat(buf, 1000);
        GAIN_SENYAP = ambilFloat(buf, 256);
        GAIN_UNIVERSAL = ambilFloat(buf, 64);
        GAIN_ACB = ambilFloat(buf, 128);
        GAIN_FCB = ambilFloat(buf, 128);
        IPOL1 = ambilFloat(buf, 153);
        IPOL2 = ambilFloat(buf, 32);
        ENERGI = ambilFloat(buf, 128);
        DAYA_DENOISE = ambilFloat(buf, 768);
    }

    private static byte[] ambilByte(ByteBuffer buf, int n) {
        byte[] hasil = new byte[n];
        buf.get(hasil);
        return hasil;
    }

    private static float[] ambilFloat(ByteBuffer buf, int n) {
        float[] hasil = new float[n];
        for (int i = 0; i < n; i++) hasil[i] = buf.getFloat();
        return hasil;
    }

    private static double[] ambilDouble(ByteBuffer buf, int n) {
        double[] hasil = new double[n];
        for (int i = 0; i < n; i++) hasil[i] = buf.getDouble();
        return hasil;
    }
}
