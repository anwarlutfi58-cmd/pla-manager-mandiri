package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;

/**
 * Wadah Speex/QCP/VQF/OMA/DVF tulisan sendiri. Speex
 * NB/WB/UWB dan OMA/AA3 berisi LPCM, MP3, AAC, ASF,
 * ATRAC3, ATRAC3+, atau ATRAC Advanced Lossless
 * (inti ATRAC3/ATRAC3+ + koreksi) dibunyikan lewat
 * dekoder sendiri; SMV dan LPEC/TRC Sony disebut apa
 * adanya karena dekodernya belum ada di aplikasi ini.
 * Yang terenkripsi OpenMG ditolak jujur sebagai DRM.
 */
final class MesinDekodeWadahLain {
    private MesinDekodeWadahLain() {}

    // ===== Speex (Ogg) =====

    static MesinDekodePcm.Hasil dekodeSpeex(byte[] b) throws IOException {
        return MesinSpeex.dekode(b);
    }

    static int indeksTeks(byte[] b, String pola, int batasMaks) {
        int batas = Math.min(b.length, batasMaks);
        luar:
        for (int i = 0; i + pola.length() <= batas; i++) {
            for (int j = 0; j < pola.length(); j++)
                if (b[i + j] != (byte) pola.charAt(j)) continue luar;
            return i;
        }
        return -1;
    }

    // ===== QCP / EVRC =====

    static MesinDekodePcm.Hasil dekodeQcp(byte[] b) throws IOException {
        String codec = "QCELP/EVRC";
        // GUID codec di chunk fmt (RFC 3625), urutan byte berkas.
        if (mengandungGuid(b, "5e7f6d41-b115-11d0-ba91-00805fb4b97e")
                || mengandungGuid(b,
                "5e7f6d42-b115-11d0-ba91-00805fb4b97e"))
            codec = "QCELP 13K";
        else if (mengandungGuid(b,
                "e689d48d-9076-46b5-91ef-736a5100ceb4"))
            codec = "EVRC";
        else if (mengandungGuid(b,
                "8d7c2b75-a797-ed49-985e-d53c8cc75f84"))
            codec = "SMV";
        if (codec.equals("QCELP 13K")) {
            java.util.List<byte[]> paket = paketQcp(b,
                    new int[]{1, 4, 8, 17, 35});
            if (!paket.isEmpty()) return MesinQcelp.dekode(paket);
        } else if (codec.equals("EVRC")) {
            java.util.List<byte[]> paket = paketQcp(b,
                    new int[]{1, 3, 6, 11, 23});
            if (!paket.isEmpty())
                return MesinEvrc.dekode(paket, "QCP EVRC");
        }
        throw new IOException(MesinSisaRincian.rincianQcp(b, codec)
                + " yang belum punya dekoder sendiri di aplikasi ini");
    }

    /** Paket QCP dari chunk data: byte laju + muatan tetap. */
    static java.util.List<byte[]> paketQcp(byte[] b,
            int[] ukuranPerLaju) {
        java.util.List<byte[]> paket = new java.util.ArrayList<>();
        int pos = 12;
        while (pos + 8 <= b.length) {
            String id = MesinDekodePcm.ascii(b, pos, 4);
            long len = MesinDekodePcm.le32u(b, pos + 4);
            int isi = pos + 8;
            if (id.equals("data")) {
                int akhir = (int) Math.min(b.length, isi + len);
                int p = isi;
                while (p < akhir) {
                    int laju = b[p] & 0xFF;
                    if (laju >= ukuranPerLaju.length
                            || ukuranPerLaju[laju] <= 0
                            || p + ukuranPerLaju[laju] > akhir)
                        break;
                    paket.add(java.util.Arrays.copyOfRange(b, p,
                            p + ukuranPerLaju[laju]));
                    p += ukuranPerLaju[laju];
                }
                break;
            }
            if (len < 0 || isi + len > b.length + 8) break;
            pos = isi + (int) len + ((int) len & 1);
        }
        return paket;
    }

    private static boolean mengandungGuid(byte[] b, String guid) {
        byte[] pola = MesinDekodeLain.guidAsf(guid);
        int batas = Math.min(b.length, 4096) - 16;
        luar:
        for (int i = 0; i <= batas; i++) {
            for (int j = 0; j < 16; j++)
                if (b[i + j] != pola[j]) continue luar;
            return true;
        }
        return false;
    }

    static MesinDekodePcm.Hasil dekodeEvrcMentah(byte[] b)
            throws IOException {
        int[] ukuran = {1, 3, 6, 11, 23};
        java.util.List<byte[]> paket =
                new java.util.ArrayList<>();
        int pos = 0;
        while (pos < b.length) {
            int laju = b[pos] & 0xFF;
            if (laju >= ukuran.length
                    || pos + ukuran[laju] > b.length) break;
            paket.add(java.util.Arrays.copyOfRange(b, pos,
                    pos + ukuran[laju]));
            pos += ukuran[laju];
        }
        if (!paket.isEmpty() && pos == b.length)
            return MesinEvrc.dekode(paket, "EVRC mentah");
        throw new IOException(MesinSisaRincian.rincianEvrcMentah(b)
                + " tidak terbagi rapi menjadi paket EVRC");
    }

    // ===== VQF (TwinVQ) =====

    static MesinDekodePcm.Hasil dekodeVqf(byte[] b)
            throws IOException {
        int kanal = 0, kbps = 0, isampf = 0, dataMulai = -1;
        if (b.length >= 16 && MesinDekodePcm.teks(b, 0, "TWIN")) {
            int pos = 16;
            while (pos + 8 <= b.length) {
                String id = MesinDekodePcm.ascii(b, pos, 4);
                if (id.equals("DATA")) {
                    dataMulai = pos + 4;
                    break;
                }
                long len = MesinDekodePcm.be32u(b, pos + 4);
                if (len < 0 || pos + 8 + len > b.length) break;
                if (id.equals("COMM") && len >= 12) {
                    kanal = MesinDekodePcm.be32(b, pos + 8) + 1;
                    kbps = MesinDekodePcm.be32(b, pos + 12);
                    isampf = MesinDekodePcm.be32(b, pos + 16);
                }
                pos += 8 + (int) len;
            }
        }
        if (dataMulai < 0 || kanal == 0)
            throw new IOException("VQF TwinVQ"
                    + (kbps > 0 ? " " + kbps + " kbps" : "")
                    + ", chunk "
                    + MesinSisaRincian.rincianChunkVqf(b)
                    + " tidak lengkap");
        return MesinTwinVq.dekode(b, dataMulai, kanal, kbps,
                isampf);
    }

    // ===== ATRAC / OMA / AA3 / AT9 =====

    /**
     * Kepala EA3 Sony 96 byte sesudah tag "ea3" (ID3v2): id
     * enkripsi di byte 6-7 (-1/-128 = tidak terenkripsi), id codec
     * di byte 32 (0 ATRAC3, 1 ATRAC3+, 2 AAC, 3 MP3, 4 LPCM,
     * 5 WMA/ASF, 33/34 ATRAC Advanced Lossless), kata parameter
     * 24-bit di byte 33-35. Data bunyi mulai sesudah kepala.
     */
    static MesinDekodePcm.Hasil dekodeOma(byte[] b) throws IOException {
        int p = cariKepalaEa3(b);
        if (p < 0 || p + 96 > b.length)
            throw new IOException("Kepala EA3 OMA tidak ditemukan");
        int idEnkripsi = (short) MesinDekodePcm.be16(b, p + 6);
        int idCodec = b[p + 32] & 0xFF;
        int param = ((b[p + 33] & 0xFF) << 16)
                | ((b[p + 34] & 0xFF) << 8) | (b[p + 35] & 0xFF);
        byte[] data = Arrays.copyOfRange(b, p + 96, b.length);
        String codec = namaCodecOma(idCodec);
        if (idEnkripsi != -1 && idEnkripsi != -128)
            throw new IOException(codec + " ini terenkripsi OpenMG "
                    + "(DRM Sony), tidak bisa dibuka aplikasi lain");
        switch (idCodec) {
            case 4: { // LPCM 16-bit BE stereo 44100
                float[] antar = MesinDekodePcmSampel.bacaPcm(data, 0,
                        data.length - (data.length & 3), 2, 16,
                        true, false);
                return MesinDekodePcm.hasilStereo(antar, 2, 44100,
                        "OMA LPCM", 0);
            }
            case 3:
                return MesinDekodeMp3.dekode(data, "OMA");
            case 5:
                return MesinDekodeLain.dekodeAsf(data, "OMA berisi ASF");
            case 2: { // AAC: ADTS atau unit mentah paket tetap
                if (data.length >= 2 && (data[0] & 0xFF) == 0xFF
                        && (data[1] & 0xF6) == 0xF0)
                    return MesinAac.dekodeAdts(data, "OMA");
                int paket = (param & 0x3FF) * 8;
                int[] laju = {32000, 44100, 48000, 88200, 96000};
                int idxLaju = (param >> 13) & 7;
                int fs = idxLaju < laju.length ? laju[idxLaju] : 0;
                int indeksLaju = MesinAacAlat.indeksLajuDariHz(fs);
                int kanal = new int[]{2, 1, 2, 3, 4, 6, 7, 8}[
                        (param >> 10) & 7];
                if (paket <= 0 || indeksLaju < 0)
                    throw new IOException("AAC dalam OMA tanpa "
                            + "ukuran paket/laju yang dikenal");
                return MesinAac.dekodeUnitMentah(
                        MesinAacAlat.unitUkuranTetap(data, paket),
                        indeksLaju, kanal, 1, "OMA");
            }
            case 0: { // ATRAC3 stereo; bit 17 = joint-stereo
                int paket = (param & 0x3FF) * 8;
                int[] laju = {32000, 44100, 48000, 88200, 96000};
                int idxLaju = (param >> 13) & 7;
                int fs = idxLaju < laju.length ? laju[idxLaju] : 0;
                if (paket <= 0 || fs <= 0)
                    throw new IOException("ATRAC3 dalam OMA "
                            + "tanpa ukuran paket/laju yang dikenal");
                return MesinAtrac3.dekode(data, 0, data.length,
                        2, fs, paket, ((param >> 17) & 1) != 0,
                        false, "OMA ATRAC3");
            }
            case 1: {
                int paket = (param & 0x3FF) * 8 + 8;
                int[] laju = {32000, 44100, 48000, 88200, 96000};
                int idxLaju = (param >> 13) & 7;
                int fs = idxLaju < laju.length ? laju[idxLaju] : 0;
                int kanal = new int[]{0, 1, 2, 3, 4, 6, 7, 8}[
                        (param >> 10) & 7];
                if (paket <= 0 || fs <= 0 || kanal <= 0)
                    throw new IOException("ATRAC3+ dalam OMA "
                            + "tanpa ukuran paket/laju/kanal "
                            + "yang dikenal");
                return MesinAtrac3Plus.dekode(data, 0,
                        data.length, kanal, fs, paket,
                        "OMA ATRAC3+");
            }
            case 34: // Advanced Lossless inti ATRAC3 + koreksi
            case 33: { // Advanced Lossless inti ATRAC3+ + koreksi
                byte[] kepala = Arrays.copyOfRange(b, p, p + 96);
                return MesinAtracAl.dekode(kepala, data);
            }
            default:
                throw new IOException(codec
                        + " belum punya dekoder sendiri di aplikasi ini");
        }
    }

    private static String namaCodecOma(int id) {
        switch (id) {
            case 0: return "ATRAC3";
            case 1: return "ATRAC3+";
            case 2: return "AAC dalam OMA";
            case 3: return "MP3 dalam OMA";
            case 4: return "LPCM dalam OMA";
            case 5: return "WMA dalam OMA";
            case 33: return "ATRAC Advanced Lossless (inti ATRAC3+)";
            case 34: return "ATRAC Advanced Lossless (inti ATRAC3)";
            default: return "codec OMA id " + id;
        }
    }

    private static int cariKepalaEa3(byte[] b) {
        // Tag ea3/ID3: ukuran sinkron-aman di byte 6-9.
        if ((MesinDekodePcm.teks(b, 0, "ea3")
                || MesinDekodePcm.teks(b, 0, "ID3")) && b.length >= 10) {
            int ukuran = ((b[6] & 127) << 21) | ((b[7] & 127) << 14)
                    | ((b[8] & 127) << 7) | (b[9] & 127);
            int p = 10 + ukuran;
            if (MesinDekodePcm.teks(b, p, "EA3")) return p;
        }
        if (MesinDekodePcm.teks(b, 0, "EA3")) return 0;
        int p = indeksTeks(b, "EA3", 65536);
        return p;
    }

    /**
     * ATRAC9 dalam RIFF/WAVE (.at9): chunk fmt dibaca
     * (tag 0xFFFE/0xFFFC, kanal, laju, byte per detik,
     * block align) lalu disebut jujur, belum didekode.
     */
    static MesinDekodePcm.Hasil dekodeAt9(byte[] b) throws IOException {
        if (MesinDekodePcm.teks(b, 0, "RIFF")) {
            int[] fmt = null;
            for (int pos = 12; pos + 8 <= b.length; ) {
                int ukuran = MesinDekodePcm.le32(b, pos + 4);
                if (MesinDekodePcm.teks(b, pos, "fmt ")) {
                    fmt = new int[]{pos + 8, ukuran};
                    break;
                }
                if (ukuran < 0) break;
                pos += 8 + ukuran + (ukuran & 1);
            }
            String rincian = "";
            if (fmt != null && fmt[1] >= 16
                    && fmt[0] + 16 <= b.length) {
                int tag = MesinDekodePcm.le16(b, fmt[0]);
                int kanal = MesinDekodePcm.le16(b, fmt[0] + 2);
                int fs = MesinDekodePcm.le32(b, fmt[0] + 4);
                int bps = MesinDekodePcm.le32(b, fmt[0] + 8) * 8;
                int blok = MesinDekodePcm.le16(b, fmt[0] + 12);
                rincian = " tag 0x" + Integer.toHexString(tag)
                        + ", " + fs + " Hz, " + kanal + " kanal, "
                        + bps + " bit/detik, blok " + blok + " byte";
            }
            throw new IOException("ATRAC9" + rincian
                    + " belum punya dekoder sendiri "
                    + "di aplikasi ini");
        }
        return dekodeOma(b);
    }

    // ===== DVF / MSV (Sony IC recorder) =====

    /**
     * DVF/MSV perekam Sony: kepala MS_VOICE (DVF, LPEC)
     * dibedakan dari MSV (TRC/LPEC); mode dan ukuran data
     * disebut sejauh kepala terbaca. Codec-nya tertutup
     * tanpa spesifikasi terbuka, jadi tetap ditolak jujur
     * dengan rincian, bukan dibunyikan asal.
     */
    static MesinDekodePcm.Hasil dekodeDvfMsv(byte[] b, String ext)
            throws IOException {
        String codec = "LPEC/TRC Sony";
        String rincian = "";
        if (MesinDekodePcm.teks(b, 0, "MS_VOICE")) {
            codec = "LPEC Sony";
            // Sesudah tanda MS_VOICE ada byte mode perekaman
            // dan ukuran berkas; mode disebut apa adanya.
            if (b.length > 16) {
                int mode = b[12] & 0xFF;
                rincian = ", mode kepala " + mode + ", "
                        + b.length + " byte";
            }
        } else if (ext.equalsIgnoreCase("msv")) {
            codec = "TRC/LPEC Sony";
            rincian = ", " + b.length + " byte";
        }
        throw new IOException(ext.toUpperCase() + " berisi " + codec
                + rincian + " (codec perekam Sony yang tertutup "
                + "tanpa spesifikasi terbuka), belum bisa "
                + "didekode sendiri");
    }
}
