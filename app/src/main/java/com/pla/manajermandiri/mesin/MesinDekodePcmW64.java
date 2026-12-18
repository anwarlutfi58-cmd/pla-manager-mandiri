package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Wave64 (.w64) tulisan sendiri, dipisah dari MesinDekodePcm
 * supaya berkas tetap pendek; perilaku sama persis. Isi fmt+data
 * tetap didekode MesinDekodePcm.dekodeIsiWav.
 */
final class MesinDekodePcmW64 {
    private MesinDekodePcmW64() {}

    // ===== Wave64 =====

    // GUID chunk Wave64 (16 byte, urutan berkas).
    private static final byte[] GUID_WAVE = guid("wave");
    private static final byte[] GUID_FMT = guid("fmt ");
    private static final byte[] GUID_DATA = guid("data");

    private static byte[] guid(String empat) {
        byte[] g = new byte[16];
        for (int i = 0; i < 4; i++) g[i] = (byte) empat.charAt(i);
        byte[] sisa = {(byte) 0xF3, (byte) 0xAC, (byte) 0xD3, 0x11,
                (byte) 0x8C, (byte) 0xD1, 0x00, (byte) 0xC0,
                0x4F, (byte) 0x8E, (byte) 0xDB, (byte) 0x8A};
        System.arraycopy(sisa, 0, g, 4, 12);
        return g;
    }

    static MesinDekodePcm.Hasil dekodeW64(byte[] b) throws IOException {
        // Kepala: GUID riff (16) + ukuran u64 LE + GUID wave (16).
        if (b.length < 40) throw new IOException("Bukan berkas Wave64");
        int fmt = -1, kanal = 0, fs = 0, bit = 0, blockAlign = 0;
        int sampelPerBlok = 0;
        byte[] ekstraFmt = null;
        int dataMulai = -1, dataPanjang = 0;
        long pos = 40;
        while (pos + 24 <= b.length) {
            int p = (int) pos;
            long ukuran = MesinDekodePcm.le64(b, p + 16); // termasuk kepala 24 byte
            if (ukuran < 24) break;
            int isi = p + 24;
            long isiPanjang = ukuran - 24;
            if (samaGuid(b, p, GUID_FMT) && isi + 16 <= b.length) {
                fmt = MesinDekodePcm.le16(b, isi);
                kanal = MesinDekodePcm.le16(b, isi + 2);
                fs = (int) MesinDekodePcm.le32u(b, isi + 4);
                blockAlign = MesinDekodePcm.le16(b, isi + 12);
                bit = MesinDekodePcm.le16(b, isi + 14);
                if (fmt == 0xFFFE && isi + 40 <= b.length) fmt = MesinDekodePcm.le16(b, isi + 24);
                if (isiPanjang > 18 && isi + 18 <= b.length) {
                    int nEkstra = (int) Math.min(isiPanjang - 18,
                            b.length - (isi + 18));
                    ekstraFmt = java.util.Arrays.copyOfRange(b,
                            isi + 18, isi + 18 + nEkstra);
                }
                if (isiPanjang >= 20 && isi + 20 <= b.length)
                    sampelPerBlok = MesinDekodePcm.le16(b, isi + 18);
            } else if (samaGuid(b, p, GUID_DATA)) {
                dataMulai = isi;
                dataPanjang = (int) Math.min(isiPanjang, b.length - isi);
                if (fmt >= 0) break;
            }
            long berikut = pos + ukuran + (ukuran & 7); // sejajar 8 byte
            if (berikut <= pos) break;
            pos = berikut;
        }
        if (fmt < 0 || kanal <= 0 || fs <= 0 || dataMulai < 0)
            throw new IOException("Wave64 tidak lengkap (fmt/data hilang)");
        return MesinDekodePcm.dekodeIsiWav(b, dataMulai, dataPanjang, fmt, kanal, fs, bit,
                blockAlign, sampelPerBlok, null, 0, false, "Wave64",
                ekstraFmt, 0);
    }

    private static boolean samaGuid(byte[] b, int pos, byte[] guid) {
        if (pos + 16 > b.length) return false;
        for (int i = 0; i < 16; i++) if (b[pos + i] != guid[i]) return false;
        return true;
    }

}
