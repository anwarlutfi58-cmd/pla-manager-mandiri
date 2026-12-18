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
        return punyaDekoderSendiriEkstensi(ext);
    }

    /** Ada dekoder sendiri (atau pengurai wadah) untuk ekstensi ini? */
    public static boolean punyaDekoderSendiriEkstensi(String ext) {
        if (ext == null) return false;
        switch (ext) {
            case "wav": case "rf64": case "w64": case "aiff":
            case "au": case "caf": case "voc":
            case "gsm": case "mmf": case "dsf": case "dff": case "dsd":
            case "mod": case "xm": case "it": case "s3m":
            case "pcm": case "raw": case "mqa":
            case "aac": case "adts":
            case "wma": case "asf": case "ra": case "ram": case "rm":
            case "ac3": case "eac3": case "ec3":
            case "spx":
            case "qcp": case "evrc": case "vqf":
            case "oma": case "aa3": case "at3": case "at9":
            case "dvf": case "msv":
                return true;
            default:
                // APE/TTA/WavPack/Shorten/Musepack/TAK (audio1).
                return MesinDekodeLanjut.punyaDekoder(ext);
        }
    }

    /**
     * Dekode dari isi berkas (kepala menentukan wadah, bukan nama).
     * Melempar IOException berpesan jelas bila wadah/codec di
     * dalamnya memang belum sanggup didekode sendiri.
     */
    public static Hasil dekode(byte[] b) throws IOException {
        return dekode(b, "");
    }

    /**
     * Dekode dengan petunjuk ekstensi nama berkas, untuk format
     * tanpa kepala yang bisa dikenali (GSM mentah, PCM mentah,
     * MOD) dan MQA (kepalanya FLAC).
     */
    public static Hasil dekode(byte[] b, String ekstensiNama)
            throws IOException {
        return MesinDekodePcmRute.dekode(b, ekstensiNama, null);
    }

    /** Dekode dengan kata sandi TTA dan/atau koreksi .wvc. */
    public static Hasil dekode(byte[] b, MesinDekodeOpsi opsi)
            throws IOException {
        return MesinDekodePcmRute.dekode(b, "", opsi);
    }

    /** Dekode dengan petunjuk ekstensi sekaligus opsi TTA/.wvc. */
    public static Hasil dekode(byte[] b, String ekstensiNama,
            MesinDekodeOpsi opsi) throws IOException {
        return MesinDekodePcmRute.dekode(b, ekstensiNama, opsi);
    }

    // ===== WAV / RF64 =====

    static Hasil dekodeWav(byte[] b) throws IOException {
        boolean rf64 = teks(b, 0, "RF64");
        boolean rifx = teks(b, 0, "RIFX"); // WAV big-endian langka
        if (!rf64 && !rifx && !teks(b, 0, "RIFF") || !teks(b, 8, "WAVE"))
            throw new IOException("Bukan berkas WAV");
        int fmt = -1, kanal = 0, fs = 0, bit = 0, blockAlign = 0;
        int bytePerDetik = 0;
        int sampelPerBlok = 0;
        int[] koefMs = null;
        byte[] ekstraFmt = null;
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
                bytePerDetik = (int) u32(b, isi + 8, rifx);
                blockAlign = u16(b, isi + 12, rifx);
                bit = u16(b, isi + 14, rifx);
                if (fmt == 0xFFFE && isi + 40 <= b.length) {
                    // WAVE_FORMAT_EXTENSIBLE: mask kanal + GUID subformat;
                    // 2 byte pertama GUID = kode format aslinya.
                    maskKanal = le32u(b, isi + 20);
                    fmt = le16(b, isi + 24);
                }
                if (len > 18 && isi + 18 <= b.length) {
                    int nEkstra = (int) Math.min(len - 18,
                            b.length - (isi + 18));
                    ekstraFmt = java.util.Arrays.copyOfRange(b,
                            isi + 18, isi + 18 + nEkstra);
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
                rf64 ? "RF64" : "WAV", ekstraFmt, bytePerDetik);
    }

    /** Isi fmt+data WAV, dipakai juga Wave64 (fmt-nya sama persis). */
    static Hasil dekodeIsiWav(byte[] b, int mulai, int panjang, int fmt,
                              int kanal, int fs, int bit, int blockAlign,
                              int sampelPerBlok, int[] koefMs, long maskKanal,
                              boolean bigEndian, String wadah,
                              byte[] ekstraFmt, int bytePerDetik)
            throws IOException {
        float[] antar; // selang-seling per kanal asli
        String codec;
        switch (fmt) {
            case 1: // PCM
                antar = MesinDekodePcmSampel.bacaPcm(b, mulai, panjang, kanal, bit,
                        bigEndian, bit == 8);
                codec = "PCM " + bit + "-bit";
                break;
            case 3: // float
                antar = MesinDekodePcmSampel.bacaPcm(b, mulai, panjang, kanal, bit == 64 ? -64 : -32,
                        bigEndian, false);
                codec = "float " + bit + "-bit";
                break;
            case 6: case 7: // A-law / mu-law G.711
                antar = MesinDekodePcmSampel.bacaG711(b, mulai, panjang, kanal, fmt == 6);
                codec = fmt == 6 ? "A-law" : "mu-law";
                break;
            case 0x11: // IMA ADPCM
                antar = MesinDekodePcmAdpcm.dekodeImaWav(b, mulai, panjang, kanal, blockAlign,
                        sampelPerBlok);
                codec = "IMA ADPCM";
                break;
            case 2: // MS ADPCM
                antar = MesinDekodePcmAdpcm.dekodeMsAdpcm(b, mulai, panjang, kanal, blockAlign,
                        sampelPerBlok, koefMs);
                codec = "MS ADPCM";
                break;
            case 0x31: // GSM 6.10 Microsoft
                antar = MesinGsm610.dekodeWavMs(b, mulai, panjang,
                        kanal, blockAlign);
                codec = "GSM 6.10";
                break;
            case 0x50: case 0x55: // MPEG Audio di dalam WAV
                return MesinDekodeMp3.dekode(java.util.Arrays
                        .copyOfRange(b, mulai, mulai + panjang),
                        wadah);
            case 0x00FF: case 0x1610: case 0xA106: {
                // AAC di dalam WAV: muatan ADTS atau unit mentah
                // berukuran blockAlign.
                byte[] isi = java.util.Arrays.copyOfRange(
                        b, mulai, mulai + panjang);
                if (isi.length >= 2 && (isi[0] & 0xFF) == 0xFF
                        && (isi[1] & 0xF6) == 0xF0)
                    return MesinAac.dekodeAdts(isi, wadah);
                int indeksLaju = MesinAacAlat.indeksLajuDariHz(fs);
                if (indeksLaju < 0 || blockAlign <= 0)
                    throw new IOException(wadah + " berisi AAC "
                            + "mentah tanpa laju/ukuran bingkai "
                            + "yang dikenal");
                return MesinAac.dekodeUnitMentah(
                        MesinAacAlat.unitUkuranTetap(isi, blockAlign),
                        indeksLaju, kanal, 1, wadah);
            }
            case 0x0160: case 0x0161: { // WMA 1/2
                java.util.List<byte[]> superframe =
                        new java.util.ArrayList<>();
                superframe.add(java.util.Arrays.copyOfRange(
                        b, mulai, mulai + panjang));
                return MesinWma.dekode(superframe,
                        fmt == 0x0160 ? 1 : 2, kanal, fs,
                        bytePerDetik, blockAlign, ekstraFmt, wadah);
            }
            case 0x0162: { // WMA Pro
                java.util.List<byte[]> paket =
                        new java.util.ArrayList<>();
                paket.add(java.util.Arrays.copyOfRange(
                        b, mulai, mulai + panjang));
                return MesinWmaPro.dekode(paket, kanal, fs,
                        blockAlign, ekstraFmt, wadah);
            }
            case 0x0163: { // WMA Lossless
                java.util.List<byte[]> paket =
                        new java.util.ArrayList<>();
                paket.add(java.util.Arrays.copyOfRange(
                        b, mulai, mulai + panjang));
                return MesinWmaLossless.dekode(paket, kanal, fs,
                        blockAlign, ekstraFmt, wadah);
            }
            case 0x000A: { // WMA Voice
                java.util.List<byte[]> paket =
                        new java.util.ArrayList<>();
                paket.add(java.util.Arrays.copyOfRange(
                        b, mulai, mulai + panjang));
                return MesinWmaVoice.dekode(paket, kanal, fs,
                        blockAlign, ekstraFmt, wadah);
            }
            case 0x2000: // AC-3
                return MesinAc3.dekode(b, mulai, panjang, wadah);
            case 0x0270: { // ATRAC3
                boolean joint = kanal == 2;
                if (ekstraFmt != null && ekstraFmt.length >= 8)
                    joint = le16(ekstraFmt, 6) != 0;
                return MesinAtrac3.dekode(b, mulai, panjang,
                        kanal, fs, blockAlign, joint, false,
                        wadah + " ATRAC3");
            }
            default:
                throw new IOException(wadah + " berisi "
                        + MesinSisaRincian.rincianWma(fmt, kanal, fs,
                                bytePerDetik, blockAlign, ekstraFmt)
                        + " yang belum bisa didekode sendiri");
        }
        return hasilStereo(antar, kanal, fs, wadah + " " + codec, maskKanal);
    }

    // ===== Pembantu bersama =====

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

    static int dekodeAlaw(int kode) {
        return MesinDekodePcmSampel.dekodeAlaw(kode);
    }

    static int dekodeMulaw(int kode) {
        return MesinDekodePcmSampel.dekodeMulaw(kode);
    }

    static int langkahIma(int[] keadaan, int nibble) {
        return MesinDekodePcmAdpcm.langkahIma(keadaan, nibble);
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
