package com.pla.manajermandiri.mesin;

/**
 * Gerbang Putar/Edit berdasarkan ISI berkas, bukan ekstensi saja,
 * untuk wadah campuran: ASF/WMA (MP3/PCM/AAC/ATRAC3/WMA 1/2
 * dan WMA Pro berawalan panjang maupun tanpa/Lossless/Voice bisa,
 * DRM tidak), RealMedia (lpcJ/Cook/
 * ATRAC3/AAC/SIPR/RALF bisa, codec Real lain tidak),
 * OMA (LPCM/MP3/AAC/ASF/ATRAC3/ATRAC3+/Advanced
 * Lossless bisa, OpenMG tidak), DFF (DSD mentah dan DST bisa), MMF (ADPCM/PCM/MP3/
 * AAC/TwinVQ/FM-MA bisa), WAV (tag fmt menentukan), Ogg
 * (Speex/Vorbis/Opus/FLAC bisa), dan berkas salah
 * ekstensi yang isinya format yang terbukti bisa didekode.
 * MIDI hanya bisa diputar, tidak bisa diedit sebagai PCM.
 *
 * Putusan isi yang jelas menang atas ekstensi. Bila isi tidak
 * terbukti dari kepala yang terbaca, kembali ke gerbang
 * ekstensi lama (MesinFormatAudio.bisaPutar/bisaEdit) supaya
 * format tanpa kepala jelas (PCM/GSM mentah, tracker) tidak
 * kehilangan menunya. Kepala yang dibaca pemanggil cukup
 * sekitar 256 KB pertama.
 */
final class MesinFormatAudioIsi {
    private MesinFormatAudioIsi() {}

    // Putusan isi: 2 bisa putar+edit, 1 putar saja, 0 tidak
    // bisa, -1 tidak terbukti dari kepala ini.
    static boolean bisaPutarIsi(String nama, byte[] kepala) {
        int v = putusan(nama, kepala);
        return v >= 0 ? v >= 1 : MesinFormatAudio.bisaPutar(nama);
    }

    static boolean bisaEditIsi(String nama, byte[] kepala) {
        int v = putusan(nama, kepala);
        return v >= 0 ? v >= 2 : MesinFormatAudio.bisaEdit(nama);
    }

    private static int putusan(String nama, byte[] k) {
        if (k == null || k.length < 4) return -1;
        String ext = MesinFormatAudio.ekstensi(nama);
        // Ekstensi yang jelas bukan audio tidak dioverride isi.
        if (!ext.isEmpty() && !MesinFormatAudio.dikenali(nama)
                && !ext.equals("asf") && !ext.equals("bin")
                && !ext.equals("dat") && !ext.equals("tmp"))
            return -1;
        if (teks(k, 0, "MThd")) return 1; // MIDI: partitur
        if (asf(k)) return putusanAsf(k);
        if (teks(k, 0, "FRM8")) return putusanDff(k);
        if (teks(k, 0, "MMMD")) return putusanMmf(k);
        if (teks(k, 0, "RIFF") && teks(k, 8, "WAVE")) {
            // WavPack 1-3 menyamar sebagai WAV.
            if (teks(k, 36, "data") && teks(k, 44, "wvpk"))
                return 2;
            return putusanWav(k, false);
        }
        if (teks(k, 0, "RIFX") && teks(k, 8, "WAVE"))
            return putusanWav(k, true);
        if (teks(k, 0, "RF64") && teks(k, 8, "WAVE"))
            return putusanWav(k, false);
        if (teks(k, 0, "RIFF") && teks(k, 8, "QLCM"))
            return mengandungGuid(k,
                    "5e7f6d41-b115-11d0-ba91-00805fb4b97e")
                    || mengandungGuid(k,
                    "5e7f6d42-b115-11d0-ba91-00805fb4b97e")
                    || mengandungGuid(k,
                    "e689d48d-9076-46b5-91ef-736a5100ceb4")
                    ? 2 : 0; // QCP QCELP/EVRC bisa, SMV belum
        if (teks(k, 0, "OggS")) {
            if (mengandung(k, "Speex")) return 2;
            if (mengandung(k, "OpusHead") || mengandung(k, "vorbis")
                    || mengandung(k, "fLaC")) return 2;
            return -1;
        }
        // OMA/AA3/AT3: kepala EA3 menentukan codec/enkripsi.
        int ea3 = cariEa3(k);
        if (ea3 >= 0) return putusanOma(k, ea3);
        if (teks(k, 0, "TWIN")) return 2;       // VQF TwinVQ
        if (teks(k, 0, "MS_VOICE")) return 0;   // DVF/MSV LPEC/TRC
        if (teks(k, 0, ".RMF") || teks(k, 0, ".ra"))
            return mengandung(k, "cook") || mengandung(k, "lpcJ")
                    || mengandung(k, "14_4")
                    || mengandung(k, "28_8")
                    || mengandung(k, "atrc")
                    || mengandung(k, "raac")
                    || mengandung(k, "racp")
                    || mengandung(k, "dnet")
                    || mengandung(k, "sipr")
                    || mengandung(k, "ralf") ? 2 : 0;
        if (teks(k, 0, "MAC ") || teks(k, 0, "MACF")
                || teks(k, 0, "wvpk")
                || teks(k, 0, "TTA1") || teks(k, 0, "MP+")
                || teks(k, 0, "MPCK") || teks(k, 0, "ajkg")
                || teks(k, 0, "tBaK")) return 2;
        if (teks(k, 0, "OFR") || teks(k, 0, "*RIFF")
                || teks(k, 0, "LA0")) return 0; // tertutup
        // ADTS profil SSR (2) didekode dengan gain PQF
        // MesinAacSsr, gerbangnya sama dengan LC di bawah.
        // Isi yang terbukti bisa, apa pun ekstensinya.
        String isi = MesinFormatAudio.kenaliDariKepala(k);
        if (!isi.isEmpty())
            return MesinFormatAudio.BISA_EDIT.contains(isi) ? 2
                    : MesinFormatAudio.BISA_PUTAR.contains(isi) ? 1
                    : 0;
        return -1;
    }

    // ===== ASF/WMA =====

    private static boolean asf(byte[] k) {
        return cocok(k, 0, 0x30, 0x26, 0xB2, 0x75, 0x8E, 0x66,
                0xCF, 0x11);
    }

    private static int putusanAsf(byte[] k) {
        byte[] drmKonten = MesinDekodeLain.guidAsf(
                "2211b3fb-bd23-11d2-b4b7-00a0c955fc6e");
        byte[] drmLanjut = MesinDekodeLain.guidAsf(
                "298ae614-2622-4c17-b935-da1e65f8c5a5");
        byte[] propertiAliran = MesinDekodeLain.guidAsf(
                "b7dc0791-a9b7-11cf-8ee6-00c00c205365");
        int jumlahObjek = k.length >= 28
                ? MesinDekodePcm.le32(k, 24) : 0;
        int pos = 30, tag = -1, benderaPro = 0;
        for (int i = 0; i < jumlahObjek && pos + 24 <= k.length;
                i++) {
            long len = MesinDekodePcm.le64(k, pos + 16);
            if (len < 24) break;
            if (samaGuid(k, pos, drmKonten)
                    || samaGuid(k, pos, drmLanjut)) return 0;
            if (samaGuid(k, pos, propertiAliran)
                    && pos + 24 + 54 + 18 <= k.length) {
                tag = MesinDekodePcm.le16(k, pos + 24 + 54);
                if (pos + 24 + 54 + 36 <= k.length)
                    benderaPro = MesinDekodePcm.le16(k,
                            pos + 24 + 54 + 32);
            }
            if (pos + len > k.length && tag < 0) break;
            pos += (int) Math.min(len, k.length - pos);
            if (len > k.length) break;
        }
        if (tag < 0) return 0; // tidak terbukti bisa: jangan palsu
        return tag == 0x55 || tag == 0x50 || tag == 0x01
                || tag == 0x03 || tag == 0x00FF || tag == 0x1610
                || tag == 0xA106 || tag == 0x0270
                || tag == 0x2000
                || tag == 0x0160 || tag == 0x0161
                || tag == 0x0163 || tag == 0x000A
                || tag == 0x0162
                ? 2 : 0;
    }

    private static boolean samaGuid(byte[] k, int pos, byte[] g) {
        if (pos + 16 > k.length) return false;
        for (int i = 0; i < 16; i++)
            if (k[pos + i] != g[i]) return false;
        return true;
    }

    // ===== OMA =====

    private static int cariEa3(byte[] k) {
        if ((teks(k, 0, "ea3") || teks(k, 0, "ID3"))
                && k.length >= 10) {
            int ukuran = ((k[6] & 127) << 21) | ((k[7] & 127) << 14)
                    | ((k[8] & 127) << 7) | (k[9] & 127);
            if (teks(k, 10 + ukuran, "EA3")) return 10 + ukuran;
        }
        if (teks(k, 0, "EA3")) return 0;
        return -1;
    }

    private static int putusanOma(byte[] k, int p) {
        if (p + 96 > k.length) return 0;
        int idEnkripsi = (short) MesinDekodePcm.be16(k, p + 6);
        if (idEnkripsi != -1 && idEnkripsi != -128) return 0;
        int idCodec = k[p + 32] & 0xFF;
        if (idCodec == 0 || idCodec == 1 || idCodec == 2
                || idCodec == 3 || idCodec == 4
                || idCodec == 33 || idCodec == 34)
            return 2; // ATRAC3/3+, AAC, MP3, LPCM, AAL
        if (idCodec == 5) { // ASF di dalam OMA: isi ASF menentukan
            byte[] dalam = new byte[k.length - (p + 96)];
            System.arraycopy(k, p + 96, dalam, 0, dalam.length);
            return asf(dalam) ? putusanAsf(dalam) : 0;
        }
        return 0; // codec OMA lain
    }

    // ===== DFF =====

    private static int putusanDff(byte[] k) {
        int pos = 16;
        while (pos + 12 <= k.length) {
            String id = MesinDekodePcm.ascii(k, pos, 4);
            long len = MesinDekodePcm.be64(k, pos + 4);
            int isi = pos + 12;
            if (len < 0) break;
            if (id.equals("DST ")) return 2;
            if (id.equals("PROP") && teks(k, isi, "SND")) {
                int q = isi + 4;
                long akhir = Math.min(k.length, isi + len);
                while (q + 12 <= akhir) {
                    String sub = MesinDekodePcm.ascii(k, q, 4);
                    long subLen = MesinDekodePcm.be64(k, q + 4);
                    if (sub.equals("CMPR") && q + 16 <= k.length
                            && MesinDekodePcm.ascii(k, q + 12, 4)
                                    .startsWith("DST"))
                        return 2;
                    long berikut = (long) q + 12 + subLen
                            + (subLen & 1);
                    if (berikut <= q || berikut > akhir) break;
                    q = (int) berikut;
                }
            }
            if (id.equals("DSD ")) return 2;
            long berikut = (long) isi + len + (len & 1);
            if (berikut <= pos || berikut > k.length) break;
            pos = (int) berikut;
        }
        return -1;
    }

    // ===== MMF =====

    private static int putusanMmf(byte[] k) {
        int formatGelombang = 1;
        boolean adaAwa = false, adaUrutan = false;
        int pos = 8;
        while (pos + 8 <= k.length) {
            String id = MesinDekodePcm.ascii(k, pos, 4);
            long len = MesinDekodePcm.be32u(k, pos + 4);
            int isi = pos + 8;
            if (len > k.length) break;
            if (id.startsWith("ATR") && isi + 6 <= k.length) {
                formatGelombang = ((k[isi + 2] & 0xFF) >> 4) & 7;
                int q = isi + 6;
                long akhir = Math.min(k.length, isi + len);
                while (q + 8 <= akhir) {
                    String sub = MesinDekodePcm.ascii(k, q, 3);
                    long subLen = MesinDekodePcm.be32u(k, q + 4);
                    if (sub.equals("Awa")) {
                        adaAwa = true;
                        int d = q + 8;
                        boolean aac = d + 2 <= k.length
                                && (k[d] & 0xFF) == 0xFF
                                && (k[d + 1] & 0xF6) == 0xF0;
                        if (aac) return 2;
                    }
                    long berikut = (long) q + 8 + subLen;
                    if (berikut <= q || berikut > akhir) break;
                    q = (int) berikut;
                }
            } else if (id.startsWith("MTR")) {
                adaUrutan = true;
            }
            long berikut = (long) isi + len;
            if (berikut <= pos || berikut > k.length) break;
            pos = (int) berikut;
        }
        if (adaAwa || adaUrutan) return 2;  // ADPCM/PCM/MP3/TwinVQ/FM-MA
        return -1;
    }

    // ===== WAV =====

    private static int putusanWav(byte[] k, boolean rifx) {
        int pos = 12;
        while (pos + 8 <= k.length) {
            String id = MesinDekodePcm.ascii(k, pos, 4);
            long len = rifx ? MesinDekodePcm.be32u(k, pos + 4)
                    : MesinDekodePcm.le32(k, pos + 4)
                            & 0xFFFFFFFFL;
            int isi = pos + 8;
            if (id.equals("fmt ") && isi + 16 <= k.length) {
                int fmt = rifx ? MesinDekodePcm.be16(k, isi)
                        : MesinDekodePcm.le16(k, isi);
                if (fmt == 0xFFFE && isi + 40 <= k.length)
                    fmt = MesinDekodePcm.le16(k, isi + 24);
                switch (fmt) {
                    case 1: case 3: case 6: case 7: case 2:
                    case 0x11: case 0x31: case 0x50: case 0x55:
                    case 0x00FF: case 0x1610: case 0xA106:
                    case 0x0270: case 0x2000:
                    case 0x0160: case 0x0161: case 0x0163:
                    case 0x000A:
                        return 2;
                    case 0x0162:
                        // WMA Pro berawalan panjang maupun
                        // tanpa awalan sama-sama terbukti.
                        return 2;
                    default:
                        return 0;
                }
            }
            long berikut = (long) isi + len + (len & 1);
            if (berikut <= pos || berikut > k.length) break;
            pos = (int) berikut;
        }
        return -1;
    }

    // ===== Pembantu =====

    private static boolean teks(byte[] k, int dari, String pola) {
        if (k.length < dari + pola.length()) return false;
        for (int i = 0; i < pola.length(); i++)
            if (k[dari + i] != (byte) pola.charAt(i)) return false;
        return true;
    }

    private static boolean cocok(byte[] k, int dari, int... pola) {
        if (k.length < dari + pola.length) return false;
        for (int i = 0; i < pola.length; i++)
            if ((k[dari + i] & 0xFF) != pola[i]) return false;
        return true;
    }

    private static boolean mengandungGuid(byte[] k, String guid) {
        byte[] pola = MesinDekodeLain.guidAsf(guid);
        int batas = Math.min(k.length, 4096) - 16;
        luar:
        for (int i = 0; i <= batas; i++) {
            for (int j = 0; j < 16; j++)
                if (k[i + j] != pola[j]) continue luar;
            return true;
        }
        return false;
    }

    private static boolean mengandung(byte[] k, String pola) {
        int batas = Math.min(k.length, 65536);
        luar:
        for (int i = 0; i + pola.length() <= batas; i++) {
            for (int j = 0; j < pola.length(); j++)
                if (k[i + j] != (byte) pola.charAt(j)) continue luar;
            return true;
        }
        return false;
    }
}
