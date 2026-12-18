package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Dekoder wadah PCM lain tulisan sendiri: AIFF/AIFC, AU/SND, CAF,
 * VOC. Pembantu dan hasil bersama MesinDekodePcm.
 */
final class MesinDekodePcmWadah {
    private MesinDekodePcmWadah() {}

    // ===== AIFF / AIFC =====

    static MesinDekodePcm.Hasil dekodeAiff(byte[] b) throws IOException {
        if (!MesinDekodePcm.teks(b, 0, "FORM")
                || !(MesinDekodePcm.teks(b, 8, "AIFF")
                || MesinDekodePcm.teks(b, 8, "AIFC")))
            throw new IOException("Bukan berkas AIFF");
        boolean aifc = MesinDekodePcm.teks(b, 8, "AIFC");
        int kanal = 0, bit = 0, fs = 0;
        long frame = -1;
        String kompresi = "NONE";
        int dataMulai = -1, dataPanjang = 0;
        int pos = 12;
        while (pos + 8 <= b.length) {
            String id = MesinDekodePcm.ascii(b, pos, 4);
            long len = MesinDekodePcm.be32u(b, pos + 4);
            int isi = pos + 8;
            if (id.equals("COMM") && isi + 18 <= b.length) {
                kanal = (short) MesinDekodePcm.be16(b, isi);
                frame = MesinDekodePcm.be32u(b, isi + 2);
                bit = (short) MesinDekodePcm.be16(b, isi + 6);
                fs = (int) Math.round(extended80(b, isi + 8));
                if (aifc && len >= 22 && isi + 22 <= b.length)
                    kompresi = MesinDekodePcm.ascii(b, isi + 18, 4);
            } else if (id.equals("SSND") && isi + 8 <= b.length) {
                long offset = MesinDekodePcm.be32u(b, isi);
                dataMulai = (int) (isi + 8 + offset);
                dataPanjang = (int) Math.min(len - 8 - offset,
                        b.length - dataMulai);
                if (kanal > 0) break;
            }
            long berikut = (long) isi + len + (len & 1);
            if (berikut <= pos || berikut > b.length) break;
            pos = (int) berikut;
        }
        if (kanal <= 0 || fs <= 0 || dataMulai < 0 || dataPanjang < 0)
            throw new IOException("AIFF tidak lengkap (COMM/SSND hilang)");
        float[] antar;
        String codec;
        switch (kompresi) {
            case "NONE": case "twos":
                antar = MesinDekodePcmSampel.bacaPcm(b, dataMulai, dataPanjang,
                        kanal, bit, true, false);
                codec = "PCM " + bit + "-bit";
                break;
            case "sowt":
                antar = MesinDekodePcmSampel.bacaPcm(b, dataMulai, dataPanjang,
                        kanal, bit, false, false);
                codec = "PCM " + bit + "-bit LE";
                break;
            case "raw ":
                antar = MesinDekodePcmSampel.bacaPcm(b, dataMulai, dataPanjang,
                        kanal, 8, true, true);
                codec = "PCM 8-bit";
                break;
            case "fl32": case "FL32":
                antar = MesinDekodePcmSampel.bacaPcm(b, dataMulai, dataPanjang,
                        kanal, -32, true, false);
                codec = "float 32-bit";
                break;
            case "fl64": case "FL64":
                antar = MesinDekodePcmSampel.bacaPcm(b, dataMulai, dataPanjang,
                        kanal, -64, true, false);
                codec = "float 64-bit";
                break;
            case "alaw": case "ALAW":
                antar = MesinDekodePcmSampel.bacaG711(b, dataMulai, dataPanjang,
                        kanal, true);
                codec = "A-law";
                break;
            case "ulaw": case "ULAW":
                antar = MesinDekodePcmSampel.bacaG711(b, dataMulai, dataPanjang,
                        kanal, false);
                codec = "mu-law";
                break;
            case "ima4":
                antar = dekodeImaQt(b, dataMulai, dataPanjang, kanal);
                codec = "IMA ADPCM";
                break;
            case "in24":
                antar = MesinDekodePcmSampel.bacaPcm(b, dataMulai, dataPanjang,
                        kanal, 24, true, false);
                codec = "PCM 24-bit";
                break;
            case "in32":
                antar = MesinDekodePcmSampel.bacaPcm(b, dataMulai, dataPanjang,
                        kanal, 32, true, false);
                codec = "PCM 32-bit";
                break;
            default:
                throw new IOException("AIFF kompresi '" + kompresi
                        + "' belum bisa didekode sendiri");
        }
        // Untuk ima4, COMM menghitung paket (64 frame/paket), bukan
        // frame; memotong menurut angka itu membuang hampir semua.
        if (frame > 0 && !kompresi.equals("ima4")
                && antar.length > frame * kanal)
            antar = java.util.Arrays.copyOf(antar, (int) (frame * kanal));
        return MesinDekodePcm.hasilStereo(antar, kanal, fs,
                (aifc ? "AIFC " : "AIFF ") + codec, 0);
    }

    /** Extended float 80-bit big-endian (laju sampel AIFF). */
    static double extended80(byte[] b, int p) {
        int tanda = (b[p] & 0x80) != 0 ? -1 : 1;
        int eksponen = ((b[p] & 0x7F) << 8) | (b[p + 1] & 0xFF);
        long mantissa = MesinDekodePcm.be64(b, p + 2);
        if (eksponen == 0) return 0;
        // Mantissa tak bertanda dengan bit bulat di bit teratas:
        // geser dulu supaya tidak meluap sebagai long bertanda.
        double nilai = (mantissa >>> 1) / 4611686018427387904.0; // /2^62
        return tanda * nilai * Math.pow(2, eksponen - 16383);
    }

    /**
     * IMA ADPCM gaya QuickTime/CAF (ima4): paket 34 byte per kanal
     * = 64 sampel; kepala 2 byte (prediktor 9 bit atas + indeks
     * 7 bit bawah), lalu 32 byte nibble.
     */
    static float[] dekodeImaQt(byte[] b, int mulai, int panjang, int kanal) {
        int paketPerKanal = 34;
        int paket = panjang / (paketPerKanal * kanal);
        float[] out = new float[paket * 64 * kanal];
        for (int pk = 0; pk < paket; pk++) {
            for (int c = 0; c < kanal; c++) {
                int dasar = mulai + (pk * kanal + c) * paketPerKanal;
                int kepala = MesinDekodePcm.be16(b, dasar);
                int[] keadaan = {(short) (kepala & 0xFF80),
                        Math.min(88, kepala & 0x7F)};
                for (int n = 0; n < 64; n++) {
                    int bytePos = dasar + 2 + n / 2;
                    int nib = (n % 2 == 0) ? b[bytePos] & 0xF
                            : (b[bytePos] >> 4) & 0xF;
                    out[(pk * 64 + n) * kanal + c] =
                            MesinDekodePcmAdpcm.langkahIma(keadaan, nib) / 32768f;
                }
            }
        }
        return out;
    }

    // ===== AU / SND =====

    static MesinDekodePcm.Hasil dekodeAu(byte[] b) throws IOException {
        boolean be;
        if (MesinDekodePcm.teks(b, 0, ".snd")) be = true;
        else if (b.length >= 4 && (b[0] & 0xFF) == 0x64 && b[1] == 0x6E
                && b[2] == 0x73 && b[3] == 0x2E) be = false;
        else throw new IOException("Bukan berkas AU");
        if (b.length < 24) throw new IOException("AU tidak lengkap");
        long offset = MesinDekodePcm.u32(b, 4, be);
        long ukuran = MesinDekodePcm.u32(b, 8, be);
        int encoding = (int) MesinDekodePcm.u32(b, 12, be);
        int fs = (int) MesinDekodePcm.u32(b, 16, be);
        int kanal = (int) MesinDekodePcm.u32(b, 20, be);
        if (kanal <= 0 || fs <= 0 || offset >= b.length)
            throw new IOException("AU tidak lengkap (kepala tidak sah)");
        int mulai = (int) offset;
        int panjang = ukuran == 0xFFFFFFFFL
                ? b.length - mulai
                : (int) Math.min(ukuran, b.length - mulai);
        float[] antar;
        String codec;
        switch (encoding) {
            case 1:
                antar = MesinDekodePcmSampel.bacaG711(b, mulai, panjang, kanal, false);
                codec = "mu-law"; break;
            case 27:
                antar = MesinDekodePcmSampel.bacaG711(b, mulai, panjang, kanal, true);
                codec = "A-law"; break;
            case 2:
                antar = MesinDekodePcmSampel.bacaPcm(b, mulai, panjang, kanal, 8, be, false);
                codec = "PCM 8-bit"; break;
            case 3:
                antar = MesinDekodePcmSampel.bacaPcm(b, mulai, panjang, kanal, 16, be, false);
                codec = "PCM 16-bit"; break;
            case 4:
                antar = MesinDekodePcmSampel.bacaPcm(b, mulai, panjang, kanal, 24, be, false);
                codec = "PCM 24-bit"; break;
            case 5:
                antar = MesinDekodePcmSampel.bacaPcm(b, mulai, panjang, kanal, 32, be, false);
                codec = "PCM 32-bit"; break;
            case 6:
                antar = MesinDekodePcmSampel.bacaPcm(b, mulai, panjang, kanal, -32, be, false);
                codec = "float 32-bit"; break;
            case 7:
                antar = MesinDekodePcmSampel.bacaPcm(b, mulai, panjang, kanal, -64, be, false);
                codec = "float 64-bit"; break;
            default:
                throw new IOException("AU encoding " + encoding
                        + " belum bisa didekode sendiri");
        }
        return MesinDekodePcm.hasilStereo(antar, kanal, fs, "AU " + codec, 0);
    }

    // ===== CAF =====

    static MesinDekodePcm.Hasil dekodeCaf(byte[] b) throws IOException {
        if (!MesinDekodePcm.teks(b, 0, "caff") || b.length < 8)
            throw new IOException("Bukan berkas CAF");
        int fs = 0, kanal = 0, bit = 0;
        long flags = 0;
        String formatId = "";
        int dataMulai = -1, dataPanjang = 0;
        int pos = 8;
        while (pos + 12 <= b.length) {
            String id = MesinDekodePcm.ascii(b, pos, 4);
            long len = MesinDekodePcm.be64(b, pos + 4);
            int isi = pos + 12;
            if (id.equals("desc") && isi + 32 <= b.length) {
                fs = (int) Math.round(Double.longBitsToDouble(
                        MesinDekodePcm.be64(b, isi)));
                formatId = MesinDekodePcm.ascii(b, isi + 8, 4);
                flags = MesinDekodePcm.be32u(b, isi + 12);
                kanal = (int) MesinDekodePcm.be32u(b, isi + 24);
                bit = (int) MesinDekodePcm.be32u(b, isi + 28);
            } else if (id.equals("data") && isi + 4 <= b.length) {
                dataMulai = isi + 4; // lewati edit count
                long isiData = len < 0 ? b.length - isi : len - 4;
                dataPanjang = (int) Math.min(isiData, b.length - dataMulai);
                if (kanal > 0) break;
            }
            if (len < 0) break;
            long berikut = (long) isi + len;
            if (berikut <= pos || berikut > b.length) break;
            pos = (int) berikut;
        }
        if (kanal <= 0 || fs <= 0 || dataMulai < 0)
            throw new IOException("CAF tidak lengkap (desc/data hilang)");
        float[] antar;
        String codec;
        switch (formatId) {
            case "lpcm": {
                boolean float32 = (flags & 1) != 0;
                boolean le = (flags & 2) != 0;
                int bitBaca = float32 ? (bit == 64 ? -64 : -32) : bit;
                // 8-bit CAF bertanda bila flag signed (4) menyala;
                // tanpa flag pun Apple menulis 8-bit bertanda.
                antar = MesinDekodePcmSampel.bacaPcm(b, dataMulai, dataPanjang,
                        kanal, bitBaca, !le, false);
                codec = float32 ? "float " + bit + "-bit"
                        : "PCM " + bit + "-bit";
                break;
            }
            case "ulaw":
                antar = MesinDekodePcmSampel.bacaG711(b, dataMulai, dataPanjang, kanal, false);
                codec = "mu-law"; break;
            case "alaw":
                antar = MesinDekodePcmSampel.bacaG711(b, dataMulai, dataPanjang, kanal, true);
                codec = "A-law"; break;
            case "ima4":
                antar = dekodeImaQt(b, dataMulai, dataPanjang, kanal);
                codec = "IMA ADPCM"; break;
            default:
                throw new IOException("CAF format '" + formatId
                        + "' belum bisa didekode sendiri (coba jalur Android)");
        }
        return MesinDekodePcm.hasilStereo(antar, kanal, fs, "CAF " + codec, 0);
    }
}
