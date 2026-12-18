package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Dekoder wadah PCM/ADPCM/G.711 ditulis sendiri dari nol, murni
 * Java: WAV (termasuk RF64, WAVE_FORMAT_EXTENSIBLE, float,
 * A-law/mu-law, IMA ADPCM, MS ADPCM, multikanal), Wave64 (.w64),
 * AIFF/AIFC, AU/SND, CAF, dan VOC. Format-format ini tidak semua
 * bisa dibuka MediaExtractor Android (AIFF/AU/CAF/VOC/W64 umumnya
 * tidak), jadi editor dan pemutar memakainya sebagai jalur sendiri
 * sebelum/sesudah jalur bawaan Android.
 *
 * Hasil selalu PCM stereo float -1..1 (mono diduplikasi, multikanal
 * dicampur turun), sama seperti hasil DekoderAudio lain.
 * AIFF/AU/CAF/VOC ada di MesinDekodePcmWadah; berkas ini WAV/W64
 * plus pembantu bersama.
 */
public final class MesinDekodePcm {
    private MesinDekodePcm() {}

    public static final class Hasil {
        public float[] pcm;      // stereo selang-seling
        public int fs;
        public int kanalAsli;
        public String format;    // nama wadah+codec, untuk laporan
    }

    /** Ada dekoder sendiri untuk kepala berkas ini? */
    public static boolean punyaDekoderSendiri(byte[] kepala) {
        String ext = MesinFormatAudio.kenaliDariKepala(kepala);
        return ext.equals("wav") || ext.equals("rf64") || ext.equals("w64")
                || ext.equals("aiff") || ext.equals("au") || ext.equals("caf")
                || ext.equals("voc");
    }

    /**
     * Dekode dari isi berkas (kepala menentukan wadah, bukan nama).
     * Melempar IOException berpesan jelas bila wadah/codec di
     * dalamnya memang belum sanggup didekode sendiri.
     */
    public static Hasil dekode(byte[] b) throws IOException {
        if (b == null || b.length < 12)
            throw new IOException("Berkas audio terlalu kecil");
        String ext = MesinFormatAudio.kenaliDariKepala(
                Arrays.copyOf(b, Math.min(b.length, 512)));
        switch (ext) {
            case "wav": case "rf64": return dekodeWav(b);
            case "w64": return dekodeW64(b);
            case "aiff": return MesinDekodePcmWadah.dekodeAiff(b);
            case "au": return MesinDekodePcmWadah.dekodeAu(b);
            case "caf": return MesinDekodePcmWadah.dekodeCaf(b);
            case "voc": return MesinDekodePcmWadah.dekodeVoc(b);
            default:
                throw new IOException("Format " + (ext.isEmpty() ? "tidak dikenal" : ext)
                        + " tidak punya dekoder sendiri");
        }
    }

    // ===== WAV / RF64 =====

    static Hasil dekodeWav(byte[] b) throws IOException {
        boolean rf64 = teks(b, 0, "RF64");
        boolean rifx = teks(b, 0, "RIFX"); // WAV big-endian langka
        if (!rf64 && !rifx && !teks(b, 0, "RIFF") || !teks(b, 8, "WAVE"))
            throw new IOException("Bukan berkas WAV");
        int fmt = -1, kanal = 0, fs = 0, bit = 0, blockAlign = 0;
        int sampelPerBlok = 0;
        int[] koefMs = null;
        long maskKanal = 0;
        int dataMulai = -1;
        long dataPanjang = -1, ds64Data = -1;
        int pos = 12;
        while (pos + 8 <= b.length) {
            String id = ascii(b, pos, 4);
            long len = rifx ? be32u(b, pos + 4) : le32u(b, pos + 4);
            int isi = pos + 8;
            if (id.equals("ds64") && isi + 28 <= b.length) {
                ds64Data = le64(b, isi + 8);
            } else if (id.equals("fmt ") && isi + 16 <= b.length) {
                fmt = u16(b, isi, rifx);
                kanal = u16(b, isi + 2, rifx);
                fs = (int) u32(b, isi + 4, rifx);
                blockAlign = u16(b, isi + 12, rifx);
                bit = u16(b, isi + 14, rifx);
                if (fmt == 0xFFFE && isi + 40 <= b.length) {
                    // WAVE_FORMAT_EXTENSIBLE: mask kanal + GUID subformat;
                    // 2 byte pertama GUID = kode format aslinya.
                    maskKanal = le32u(b, isi + 20);
                    fmt = le16(b, isi + 24);
                }
                if (len >= 20 && isi + 20 <= b.length) {
                    int cb = u16(b, isi + 16, rifx);
                    if (cb >= 2 && isi + 20 <= b.length)
                        sampelPerBlok = u16(b, isi + 18, rifx);
                    if (fmt == 2 && cb >= 32 && isi + 18 + 32 <= b.length) {
                        int jumlah = u16(b, isi + 20, rifx);
                        koefMs = new int[Math.max(0, jumlah) * 2];
                        for (int i = 0; i < koefMs.length; i++)
                            koefMs[i] = (short) le16(b, isi + 22 + i * 2);
                    }
                }
            } else if (id.equals("data")) {
                dataMulai = isi;
                dataPanjang = len == 0xFFFFFFFFL
                        ? (ds64Data >= 0 ? ds64Data : b.length - isi)
                        : len;
                // Data biasanya terakhir; chunk sesudahnya tidak perlu.
                if (fmt >= 0) break;
            }
            if (len == 0xFFFFFFFFL) break;
            long berikut = (long) isi + len + (len & 1);
            if (berikut <= pos || berikut > b.length) break;
            pos = (int) berikut;
        }
        if (fmt < 0 || kanal <= 0 || fs <= 0 || dataMulai < 0)
            throw new IOException("WAV tidak lengkap (fmt/data hilang)");
        int tersedia = b.length - dataMulai;
        int panjang = (int) Math.min(dataPanjang < 0 ? tersedia : dataPanjang,
                tersedia);
        return dekodeIsiWav(b, dataMulai, panjang, fmt, kanal, fs, bit,
                blockAlign, sampelPerBlok, koefMs, maskKanal, rifx,
                rf64 ? "RF64" : "WAV");
    }

    /** Isi fmt+data WAV, dipakai juga Wave64 (fmt-nya sama persis). */
    static Hasil dekodeIsiWav(byte[] b, int mulai, int panjang, int fmt,
                              int kanal, int fs, int bit, int blockAlign,
                              int sampelPerBlok, int[] koefMs, long maskKanal,
                              boolean bigEndian, String wadah)
            throws IOException {
        float[] antar; // selang-seling per kanal asli
        String codec;
        switch (fmt) {
            case 1: // PCM
                antar = bacaPcm(b, mulai, panjang, kanal, bit,
                        bigEndian, bit == 8);
                codec = "PCM " + bit + "-bit";
                break;
            case 3: // float
                antar = bacaPcm(b, mulai, panjang, kanal, bit == 64 ? -64 : -32,
                        bigEndian, false);
                codec = "float " + bit + "-bit";
                break;
            case 6: case 7: // A-law / mu-law G.711
                antar = bacaG711(b, mulai, panjang, kanal, fmt == 6);
                codec = fmt == 6 ? "A-law" : "mu-law";
                break;
            case 0x11: // IMA ADPCM
                antar = dekodeImaWav(b, mulai, panjang, kanal, blockAlign,
                        sampelPerBlok);
                codec = "IMA ADPCM";
                break;
            case 2: // MS ADPCM
                antar = dekodeMsAdpcm(b, mulai, panjang, kanal, blockAlign,
                        sampelPerBlok, koefMs);
                codec = "MS ADPCM";
                break;
            default:
                throw new IOException(wadah + " codec 0x"
                        + Integer.toHexString(fmt)
                        + " belum bisa didekode sendiri");
        }
        return hasilStereo(antar, kanal, fs, wadah + " " + codec, maskKanal);
    }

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

    static Hasil dekodeW64(byte[] b) throws IOException {
        // Kepala: GUID riff (16) + ukuran u64 LE + GUID wave (16).
        if (b.length < 40) throw new IOException("Bukan berkas Wave64");
        int fmt = -1, kanal = 0, fs = 0, bit = 0, blockAlign = 0;
        int sampelPerBlok = 0;
        int dataMulai = -1, dataPanjang = 0;
        long pos = 40;
        while (pos + 24 <= b.length) {
            int p = (int) pos;
            long ukuran = le64(b, p + 16); // termasuk kepala 24 byte
            if (ukuran < 24) break;
            int isi = p + 24;
            long isiPanjang = ukuran - 24;
            if (samaGuid(b, p, GUID_FMT) && isi + 16 <= b.length) {
                fmt = le16(b, isi);
                kanal = le16(b, isi + 2);
                fs = (int) le32u(b, isi + 4);
                blockAlign = le16(b, isi + 12);
                bit = le16(b, isi + 14);
                if (fmt == 0xFFFE && isi + 40 <= b.length) fmt = le16(b, isi + 24);
                if (isiPanjang >= 20 && isi + 20 <= b.length)
                    sampelPerBlok = le16(b, isi + 18);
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
        return dekodeIsiWav(b, dataMulai, dataPanjang, fmt, kanal, fs, bit,
                blockAlign, sampelPerBlok, null, 0, false, "Wave64");
    }

    private static boolean samaGuid(byte[] b, int pos, byte[] guid) {
        if (pos + 16 > b.length) return false;
        for (int i = 0; i < 16; i++) if (b[pos + i] != guid[i]) return false;
        return true;
    }

    // ===== ADPCM =====

    private static final int[] TABEL_INDEKS_IMA = {
            -1, -1, -1, -1, 2, 4, 6, 8, -1, -1, -1, -1, 2, 4, 6, 8};
    private static final int[] TABEL_LANGKAH_IMA = {
            7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31,
            34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118,
            130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371,
            408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166,
            1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024,
            3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845,
            8630, 9493, 10442, 11487, 12635, 13899, 15289, 16818, 18500,
            20350, 22385, 24623, 27086, 29794, 32767};

    /** Satu langkah IMA ADPCM; keadaan [prediktor, indeks] diubah. */
    static int langkahIma(int[] keadaan, int nibble) {
        int langkah = TABEL_LANGKAH_IMA[keadaan[1]];
        int beda = langkah >> 3;
        if ((nibble & 4) != 0) beda += langkah;
        if ((nibble & 2) != 0) beda += langkah >> 1;
        if ((nibble & 1) != 0) beda += langkah >> 2;
        int nilai = keadaan[0] + ((nibble & 8) != 0 ? -beda : beda);
        nilai = Math.max(-32768, Math.min(32767, nilai));
        keadaan[0] = nilai;
        keadaan[1] = Math.max(0, Math.min(88,
                keadaan[1] + TABEL_INDEKS_IMA[nibble]));
        return nilai;
    }

    /**
     * IMA ADPCM gaya WAV: tiap blok diawali kepala 4 byte per kanal
     * (prediktor s16, indeks u8, cadangan), lalu nibble berkelompok
     * 8 sampel per kanal bergantian (4 byte per kelompok).
     */
    static float[] dekodeImaWav(byte[] b, int mulai, int panjang, int kanal,
                                int blockAlign, int sampelPerBlok)
            throws IOException {
        if (blockAlign <= 0) blockAlign = 256 * kanal;
        if (sampelPerBlok <= 0)
            sampelPerBlok = (blockAlign - 4 * kanal) * 2 / kanal + 1;
        int blok = panjang / blockAlign;
        int sisa = panjang % blockAlign;
        int totalFrame = blok * sampelPerBlok;
        // Blok terakhir boleh pendek: hitung sampelnya dari sisa byte.
        int frameSisa = 0;
        if (sisa > 4 * kanal)
            frameSisa = Math.min(sampelPerBlok,
                    (sisa - 4 * kanal) * 2 / kanal + 1);
        totalFrame += frameSisa;
        float[] out = new float[totalFrame * kanal];
        int frameTulis = 0;
        for (int bl = 0; bl <= blok; bl++) {
            int dasar = mulai + bl * blockAlign;
            int frameBlok = bl < blok ? sampelPerBlok : frameSisa;
            if (frameBlok <= 0) break;
            if (dasar + 4 * kanal > mulai + panjang) break;
            int[][] keadaan = new int[kanal][2];
            for (int c = 0; c < kanal; c++) {
                keadaan[c][0] = (short) le16(b, dasar + c * 4);
                keadaan[c][1] = Math.min(88, b[dasar + c * 4 + 2] & 0xFF);
                out[frameTulis * kanal + c] = keadaan[c][0] / 32768f;
            }
            frameTulis++;
            int p = dasar + 4 * kanal;
            int akhirBlok = Math.min(dasar + blockAlign, mulai + panjang);
            int frameKe = 1;
            while (frameKe < frameBlok && p < akhirBlok) {
                for (int c = 0; c < kanal && frameKe < frameBlok; c++) {
                    // Kelompok 8 nibble = 4 byte untuk kanal ini.
                    for (int n = 0; n < 8 && frameKe + n < frameBlok; n++) {
                        int bytePos = p + c * 4 + n / 2;
                        if (bytePos >= akhirBlok) break;
                        int nib = (n % 2 == 0) ? b[bytePos] & 0xF
                                : (b[bytePos] >> 4) & 0xF;
                        out[(frameTulis + n) * kanal + c] =
                                langkahIma(keadaan[c], nib) / 32768f;
                    }
                }
                p += 4 * kanal;
                frameKe += 8;
                frameTulis += Math.min(8, frameBlok - (frameKe - 8));
            }
            // frameTulis sudah maju frameBlok-1 sesudah kepala;
            // samakan ke batas blok berikutnya.
            frameTulis = (bl + 1) * sampelPerBlok;
            if (bl == blok) frameTulis = totalFrame;
        }
        return out;
    }

    /** MS ADPCM: koefisien baku bila fmt tidak membawanya. */
    private static final int[] KOEF_MS_BAKU = {
            256, 0, 512, -256, 0, 0, 192, 64, 240, 0, 460, -208, 392, -232};

    static float[] dekodeMsAdpcm(byte[] b, int mulai, int panjang, int kanal,
                                 int blockAlign, int sampelPerBlok,
                                 int[] koef) throws IOException {
        if (blockAlign <= 0) blockAlign = 256 * kanal;
        if (sampelPerBlok <= 0)
            sampelPerBlok = (blockAlign - 7 * kanal) * 2 / kanal + 2;
        if (koef == null || koef.length < 14) koef = KOEF_MS_BAKU;
        int[] tabelAdaptasi = {230, 230, 230, 230, 307, 409, 512, 614,
                768, 614, 512, 409, 307, 230, 230, 230};
        int blok = (panjang + blockAlign - 1) / blockAlign;
        float[] out = new float[blok * sampelPerBlok * kanal];
        int frameTulis = 0;
        for (int bl = 0; bl < blok; bl++) {
            int dasar = mulai + bl * blockAlign;
            int akhirBlok = Math.min(dasar + blockAlign, mulai + panjang);
            if (dasar + 7 * kanal > akhirBlok) break;
            int[] prediktor = new int[kanal];
            int[] delta = new int[kanal];
            int[] samp1 = new int[kanal];
            int[] samp2 = new int[kanal];
            for (int c = 0; c < kanal; c++) {
                prediktor[c] = Math.min(koef.length / 2 - 1,
                        b[dasar + c] & 0xFF);
                delta[c] = (short) le16(b, dasar + kanal + c * 2);
                samp1[c] = (short) le16(b, dasar + kanal + kanal * 2 + c * 2);
                samp2[c] = (short) le16(b, dasar + kanal + kanal * 4 + c * 2);
            }
            int frameBlok = Math.min(sampelPerBlok,
                    2 + (akhirBlok - dasar - 7 * kanal) * 2 / kanal);
            for (int c = 0; c < kanal; c++) {
                out[frameTulis * kanal + c] = samp2[c] / 32768f;
                if (frameBlok > 1)
                    out[(frameTulis + 1) * kanal + c] = samp1[c] / 32768f;
            }
            int p = dasar + 7 * kanal;
            for (int f = 2; f < frameBlok; f++) {
                for (int c = 0; c < kanal; c++) {
                    int nib;
                    if (kanal == 1) {
                        int byteKe = (f - 2) / 2;
                        if (p + byteKe >= akhirBlok) { nib = 0; }
                        else nib = ((f - 2) % 2 == 0)
                                ? (b[p + byteKe] >> 4) & 0xF
                                : b[p + byteKe] & 0xF;
                    } else {
                        int bytePos = p + (f - 2) * kanal + c / 2;
                        // Stereo: satu byte per frame, nibble atas kiri.
                        bytePos = p + (f - 2) + (kanal > 2 ? c / 2 : 0);
                        if (bytePos >= akhirBlok) nib = 0;
                        else nib = (c % 2 == 0)
                                ? (b[bytePos] >> 4) & 0xF
                                : b[bytePos] & 0xF;
                    }
                    int bertanda = nib >= 8 ? nib - 16 : nib;
                    int ramal = (samp1[c] * koef[prediktor[c] * 2]
                            + samp2[c] * koef[prediktor[c] * 2 + 1]) >> 8;
                    int nilai = Math.max(-32768, Math.min(32767,
                            ramal + bertanda * delta[c]));
                    samp2[c] = samp1[c];
                    samp1[c] = nilai;
                    delta[c] = Math.max(16,
                            tabelAdaptasi[nib] * delta[c] >> 8);
                    out[(frameTulis + f) * kanal + c] = nilai / 32768f;
                }
            }
            frameTulis += sampelPerBlok;
        }
        return Arrays.copyOf(out, Math.min(out.length, frameTulis * kanal));
    }

    // ===== Pembantu bersama =====

    /**
     * Baca PCM selang-seling. bit 8/16/24/32/64 integer, -32/-64
     * float. delapanTakBertanda: 8-bit WAV/VOC tak bertanda;
     * AIFF/AU 8-bit bertanda.
     */
    static float[] bacaPcm(byte[] b, int mulai, int panjang, int kanal,
                           int bit, boolean bigEndian,
                           boolean delapanTakBertanda) {
        int bytePer = Math.max(1, Math.abs(bit) / 8);
        int sampel = panjang / bytePer;
        float[] out = new float[sampel];
        for (int i = 0; i < sampel; i++) {
            int p = mulai + i * bytePer;
            out[i] = bacaSampelPcm(b, p, bit, bigEndian, delapanTakBertanda);
        }
        return out;
    }

    static float bacaSampelPcm(byte[] b, int p, int bit, boolean bigEndian,
                               boolean delapanTakBertanda) {
        switch (bit) {
            case 8:
                return delapanTakBertanda
                        ? ((b[p] & 0xFF) - 128) / 128f : b[p] / 128f;
            case 16: {
                int v = bigEndian ? (short) be16(b, p) : (short) le16(b, p);
                return v / 32768f;
            }
            case 24: {
                int v = bigEndian
                        ? (b[p] << 16) | ((b[p + 1] & 0xFF) << 8) | (b[p + 2] & 0xFF)
                        : (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8) | (b[p + 2] << 16);
                return v / 8388608f;
            }
            case 32: {
                int v = bigEndian ? be32(b, p) : le32(b, p);
                return v / 2147483648f;
            }
            case 64: {
                long v = 0;
                if (bigEndian) {
                    for (int j = 0; j < 8; j++) v = (v << 8) | (b[p + j] & 0xFFL);
                } else {
                    for (int j = 7; j >= 0; j--) v = (v << 8) | (b[p + j] & 0xFFL);
                }
                return (float) (v / 9223372036854775808.0);
            }
            case -32: {
                int v = bigEndian ? be32(b, p) : le32(b, p);
                return jepit(Float.intBitsToFloat(v));
            }
            case -64: {
                long v = 0;
                if (bigEndian) {
                    for (int j = 0; j < 8; j++) v = (v << 8) | (b[p + j] & 0xFFL);
                } else {
                    for (int j = 7; j >= 0; j--) v = (v << 8) | (b[p + j] & 0xFFL);
                }
                return jepit((float) Double.longBitsToDouble(v));
            }
            default: {
                // Kedalaman ganjil (12/20-bit dalam wadah byte utuh):
                // baca bytePer byte bertanda lalu geser ke skala penuh.
                int bytePer = Math.max(1, (Math.abs(bit) + 7) / 8);
                long v = 0;
                if (bigEndian) {
                    v = b[p];
                    for (int j = 1; j < bytePer; j++) v = (v << 8) | (b[p + j] & 0xFFL);
                } else {
                    v = b[p + bytePer - 1];
                    for (int j = bytePer - 2; j >= 0; j--)
                        v = (v << 8) | (b[p + j] & 0xFFL);
                }
                int geser = bytePer * 8 - Math.abs(bit);
                return (float) (v / (double) (1L << (bytePer * 8 - 1 - geser)));
            }
        }
    }

    static float[] bacaG711(byte[] b, int mulai, int panjang, int kanal,
                            boolean aLaw) {
        float[] out = new float[panjang];
        for (int i = 0; i < panjang; i++)
            out[i] = (aLaw ? dekodeAlaw(b[mulai + i])
                    : dekodeMulaw(b[mulai + i])) / 32768f;
        return out;
    }

    /** G.711 A-law -> PCM 16-bit. */
    static int dekodeAlaw(int kode) {
        int a = (kode & 0xFF) ^ 0x55;
        int tanda = a & 0x80;
        int eksponen = (a >> 4) & 7;
        int mantissa = a & 0xF;
        int nilai = eksponen == 0
                ? (mantissa << 4) + 8
                : ((mantissa << 4) + 0x108) << (eksponen - 1);
        return tanda != 0 ? nilai : -nilai;
    }

    /** G.711 mu-law -> PCM 16-bit. */
    static int dekodeMulaw(int kode) {
        int u = ~(kode & 0xFF);
        int tanda = u & 0x80;
        int eksponen = (u >> 4) & 7;
        int mantissa = u & 0xF;
        int nilai = (((mantissa << 3) + 0x84) << eksponen) - 0x84;
        return tanda != 0 ? -nilai : nilai;
    }

    /**
     * Selang-seling kanal asli -> stereo. Multikanal dicampur turun
     * dengan koefisien lazim (tengah 0,707 ke dua sisi, belakang ke
     * sisi sama, LFE dibuang); maskKanal WAVE dipakai bila ada.
     */
    /** Campur turun ke stereo untuk hasil dekoder Android. */
    public static Hasil hasilStereoPublik(float[] antar, int kanal, int fs,
                                          String format) {
        return hasilStereo(antar, kanal, fs, format, 0);
    }

    static Hasil hasilStereo(float[] antar, int kanal, int fs,
                             String format, long maskKanal) {
        Hasil h = new Hasil();
        h.fs = fs;
        h.kanalAsli = kanal;
        h.format = format;
        if (kanal == 2) { h.pcm = antar; return h; }
        int frame = kanal > 0 ? antar.length / kanal : 0;
        float[] out = new float[frame * 2];
        if (kanal == 1) {
            for (int i = 0; i < frame; i++)
                out[i * 2] = out[i * 2 + 1] = antar[i];
            h.pcm = out;
            return h;
        }
        // Urutan posisi baku WAVE: FL FR FC LFE BL BR FLC FRC BC SL SR...
        // Koefisien [kiri, kanan] per posisi.
        double[][] koefPosisi = {
                {1, 0}, {0, 1}, {0.707, 0.707}, {0, 0},
                {0.707, 0}, {0, 0.707}, {1, 0}, {0, 1},
                {0.5, 0.5}, {0.707, 0}, {0, 0.707}};
        double[] koefKiri = new double[kanal];
        double[] koefKanan = new double[kanal];
        if (maskKanal != 0) {
            int c = 0;
            for (int posisi = 0; posisi < 18 && c < kanal; posisi++) {
                if ((maskKanal & (1L << posisi)) == 0) continue;
                double[] k = posisi < koefPosisi.length
                        ? koefPosisi[posisi] : new double[]{0.5, 0.5};
                koefKiri[c] = k[0];
                koefKanan[c] = k[1];
                c++;
            }
            for (; c < kanal; c++) { koefKiri[c] = 0.5; koefKanan[c] = 0.5; }
        } else {
            for (int c = 0; c < kanal; c++) {
                double[] k = c < koefPosisi.length
                        ? koefPosisi[c] : new double[]{0.5, 0.5};
                koefKiri[c] = k[0];
                koefKanan[c] = k[1];
            }
        }
        for (int i = 0; i < frame; i++) {
            double l = 0, r = 0;
            for (int c = 0; c < kanal; c++) {
                float v = antar[i * kanal + c];
                l += v * koefKiri[c];
                r += v * koefKanan[c];
            }
            out[i * 2] = jepit((float) l);
            out[i * 2 + 1] = jepit((float) r);
        }
        h.pcm = out;
        return h;
    }

    static float jepit(float v) {
        if (Float.isNaN(v)) return 0;
        return Math.max(-1f, Math.min(1f, v));
    }

    // ===== Baca angka =====

    static boolean teks(byte[] b, int dari, String pola) {
        if (b.length < dari + pola.length()) return false;
        for (int i = 0; i < pola.length(); i++)
            if (b[dari + i] != (byte) pola.charAt(i)) return false;
        return true;
    }

    static String ascii(byte[] b, int dari, int panjang) {
        if (dari + panjang > b.length) return "";
        return new String(b, dari, panjang, StandardCharsets.US_ASCII);
    }

    static int le16(byte[] b, int p) {
        return (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8);
    }

    static int be16(byte[] b, int p) {
        return ((b[p] & 0xFF) << 8) | (b[p + 1] & 0xFF);
    }

    static int u16(byte[] b, int p, boolean bigEndian) {
        return bigEndian ? be16(b, p) : le16(b, p);
    }

    static int le32(byte[] b, int p) {
        return (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8)
                | ((b[p + 2] & 0xFF) << 16) | (b[p + 3] << 24);
    }

    static int be32(byte[] b, int p) {
        return (b[p] << 24) | ((b[p + 1] & 0xFF) << 16)
                | ((b[p + 2] & 0xFF) << 8) | (b[p + 3] & 0xFF);
    }

    static long le32u(byte[] b, int p) { return le32(b, p) & 0xFFFFFFFFL; }

    static long be32u(byte[] b, int p) { return be32(b, p) & 0xFFFFFFFFL; }

    static long u32(byte[] b, int p, boolean bigEndian) {
        return bigEndian ? be32u(b, p) : le32u(b, p);
    }

    static long le64(byte[] b, int p) {
        long v = 0;
        for (int j = 7; j >= 0; j--) v = (v << 8) | (b[p + j] & 0xFFL);
        return v;
    }

    static long be64(byte[] b, int p) {
        long v = 0;
        for (int j = 0; j < 8; j++) v = (v << 8) | (b[p + j] & 0xFFL);
        return v;
    }
}
