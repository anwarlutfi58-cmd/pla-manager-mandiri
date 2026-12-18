package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * Wadah audio lain tulisan sendiri: PCM mentah didekode langsung;
 * ASF diurai paketnya dan isi MP3/PCM/AAC/ATRAC3/WMA 1/2/Pro-nya
 * didekode (Lossless/Voice disebut apa adanya, DRM ditolak
 * jujur); RealMedia di MesinDekodeReal. Speex/QCP/VQF/
 * OMA/DVF ada di MesinDekodeWadahLain.
 */
final class MesinDekodeLain {
    private MesinDekodeLain() {}

    // ===== PCM mentah =====

    /**
     * PCM mentah tanpa kepala: laju/kanal tidak tertulis di berkas,
     * jadi dianggap 16-bit little-endian stereo 44100 Hz (anggapan
     * paling lazim untuk .pcm/.raw hasil ekspor) dan anggapan itu
     * disebut di nama formatnya.
     */
    static MesinDekodePcm.Hasil dekodePcmMentah(byte[] b)
            throws IOException {
        if (b.length < 4)
            throw new IOException("Berkas PCM mentah terlalu kecil");
        float[] antar = MesinDekodePcmSampel.bacaPcm(b, 0,
                b.length - (b.length & 3), 2, 16, false, false);
        return MesinDekodePcm.hasilStereo(antar, 2, 44100,
                "PCM mentah (dianggap 16-bit LE stereo 44100 Hz)", 0);
    }

    // ===== WMA / ASF =====

    // GUID objek ASF (urutan byte berkas).
    private static final byte[] GUID_DRM_KONTEN = guidAsf(
            "2211b3fb-bd23-11d2-b4b7-00a0c955fc6e");
    private static final byte[] GUID_DRM_LANJUT = guidAsf(
            "298ae614-2622-4c17-b935-da1e65f8c5a5");
    private static final byte[] GUID_PROPERTI_BERKAS = guidAsf(
            "8cabdca1-a947-11cf-8ee4-00c00c205365");
    private static final byte[] GUID_PROPERTI_ALIRAN = guidAsf(
            "b7dc0791-a9b7-11cf-8ee6-00c00c205365");
    private static final byte[] GUID_DATA = guidAsf(
            "75b22636-668e-11cf-a6d9-00aa0062ce6c");

    static byte[] guidAsf(String teks) {
        String hex = teks.replace("-", "");
        byte[] g = new byte[16];
        // Tiga bagian pertama GUID disimpan little-endian di berkas.
        int[] urutan = {3, 2, 1, 0, 5, 4, 7, 6, 8, 9, 10, 11, 12, 13, 14, 15};
        for (int i = 0; i < 16; i++)
            g[i] = (byte) Integer.parseInt(
                    hex.substring(urutan[i] * 2, urutan[i] * 2 + 2), 16);
        return g;
    }

    private static boolean samaGuid(byte[] b, int pos, byte[] guid) {
        if (pos + 16 > b.length) return false;
        for (int i = 0; i < 16; i++) if (b[pos + i] != guid[i]) return false;
        return true;
    }

    static MesinDekodePcm.Hasil dekodeAsf(byte[] b) throws IOException {
        return dekodeAsf(b, "ASF");
    }

    static MesinDekodePcm.Hasil dekodeAsf(byte[] b, String wadah)
            throws IOException {
        int jumlahObjek = b.length >= 28
                ? MesinDekodePcm.le32(b, 24) : 0;
        int pos = 30;
        int tagCodec = -1, kanal = 0, fs = 0, bit = 0, nomorAliran = -1;
        int blockAlign = 0, bytePerDetik = 0;
        byte[] ekstraFmt = null;
        int[] konfigAac = null; // {profil, indeks laju, kanal}
        int ukuranPaket = 0;
        boolean drm = false;
        int dataMulai = -1;
        long dataPanjang = 0;
        for (int i = 0; i < jumlahObjek && pos + 24 <= b.length; i++) {
            long len = MesinDekodePcm.le64(b, pos + 16);
            if (len < 24 || pos + len > b.length + 24) break;
            if (samaGuid(b, pos, GUID_DRM_KONTEN)
                    || samaGuid(b, pos, GUID_DRM_LANJUT)) drm = true;
            if (samaGuid(b, pos, GUID_PROPERTI_BERKAS)
                    && pos + 24 + 76 <= b.length)
                ukuranPaket = MesinDekodePcm.le32(b, pos + 24 + 68);
            if (samaGuid(b, pos, GUID_PROPERTI_ALIRAN)
                    && pos + 24 + 54 <= b.length) {
                int isi = pos + 24;
                // Bendera aliran di isi+48: nomor aliran 7 bit.
                nomorAliran = MesinDekodePcm.le16(b, isi + 48) & 0x7F;
                int o = isi + 54; // WAVEFORMATEX
                if (o + 18 <= b.length) {
                    tagCodec = MesinDekodePcm.le16(b, o);
                    kanal = MesinDekodePcm.le16(b, o + 2);
                    fs = MesinDekodePcm.le32(b, o + 4);
                    bytePerDetik = MesinDekodePcm.le32(b, o + 8);
                    blockAlign = MesinDekodePcm.le16(b, o + 12);
                    bit = MesinDekodePcm.le16(b, o + 14);
                    int cbEkstra = MesinDekodePcm.le16(b, o + 16);
                    if (cbEkstra > 0 && o + 18 + cbEkstra <= b.length)
                        ekstraFmt = java.util.Arrays.copyOfRange(b,
                                o + 18, o + 18 + cbEkstra);
                    // Data tambahan WAVEFORMATEX AAC dapat memuat
                    // AudioSpecificConfig di awalnya.
                    int cb = MesinDekodePcm.le16(b, o + 16);
                    if (cb >= 2 && o + 20 <= b.length)
                        konfigAac = MesinAac.bacaKonfigSpesifik(
                                b, o + 18);
                }
            }
            pos += (int) len;
        }
        // Objek Data sesudah kepala ASF.
        int p = pos;
        while (p + 24 <= b.length) {
            long len = MesinDekodePcm.le64(b, p + 16);
            if (len < 24) break;
            if (samaGuid(b, p, GUID_DATA)) {
                // Isi: id berkas 16, total paket 8, cadangan 2.
                dataMulai = p + 24 + 26;
                dataPanjang = Math.min(len - 24 - 26,
                        b.length - dataMulai);
                break;
            }
            p += (int) len;
        }
        String nama = namaTagWav(tagCodec);
        if (drm)
            throw new IOException(wadah + " ini terkunci DRM (" + nama
                    + "), tidak bisa dibuka aplikasi lain");
        boolean aac = tagCodec == 0x00FF || tagCodec == 0x1610
                || tagCodec == 0xA106;
        boolean wma = tagCodec == 0x0160 || tagCodec == 0x0161;
        boolean wmaPro = tagCodec == 0x0162;
        boolean wmaLossless = tagCodec == 0x0163;
        boolean wmaVoice = tagCodec == 0x000A;
        if (tagCodec != 0x55 && tagCodec != 0x50 && tagCodec != 0x01
                && tagCodec != 0x03 && tagCodec != 0x0270
                && tagCodec != 0x2000 && !aac && !wma && !wmaPro
                && !wmaLossless && !wmaVoice)
            throw new IOException(wadah + " berisi "
                    + MesinSisaRincian.rincianWma(tagCodec, kanal,
                            fs, bytePerDetik, blockAlign, ekstraFmt)
                    + " yang belum punya dekoder sendiri di aplikasi ini");
        if (dataMulai < 0 || ukuranPaket <= 0)
            throw new IOException(wadah + " berisi " + nama
                    + " tetapi paket datanya tidak ditemukan");
        java.util.List<byte[]> objek = new java.util.ArrayList<>();
        byte[] isi = kumpulkanPaketAsf(b, dataMulai,
                (int) dataPanjang, ukuranPaket, nomorAliran, objek);
        if (isi.length == 0)
            throw new IOException(wadah + " berisi " + nama
                    + " tetapi tidak ada muatan aliran audionya");
        if (aac) {
            if (isi.length >= 2 && (isi[0] & 0xFF) == 0xFF
                    && (isi[1] & 0xF6) == 0xF0)
                return MesinAac.dekodeAdts(isi, wadah);
            int profil = konfigAac != null ? konfigAac[0] : 1;
            int indeksLaju = konfigAac != null ? konfigAac[1]
                    : MesinAacAlat.indeksLajuDariHz(fs);
            int konfigurasi = konfigAac != null && konfigAac[2] > 0
                    ? konfigAac[2] : kanal;
            if (indeksLaju < 0)
                throw new IOException(wadah + " berisi AAC "
                        + "mentah tanpa laju yang dikenal");
            return MesinAac.dekodeUnitMentah(objek, indeksLaju,
                    konfigurasi, profil, wadah,
                    konfigAac != null ? konfigAac[3] : 0);
        }
        if (tagCodec == 0x2000)
            return MesinAc3.dekode(isi, 0, isi.length, wadah);
        if (wmaPro)
            return MesinWmaPro.dekode(objek, kanal, fs,
                    blockAlign, ekstraFmt, wadah);
        if (wmaLossless)
            return MesinWmaLossless.dekode(objek, kanal, fs,
                    blockAlign, ekstraFmt, wadah);
        if (wmaVoice)
            return MesinWmaVoice.dekode(objek, kanal, fs,
                    blockAlign, ekstraFmt, wadah);
        if (wma)
            return MesinWma.dekode(objek,
                    tagCodec == 0x0160 ? 1 : 2, kanal, fs,
                    bytePerDetik, blockAlign, ekstraFmt, wadah);
        if (tagCodec == 0x55 || tagCodec == 0x50)
            return MesinDekodeMp3.dekode(isi, wadah);
        if (tagCodec == 0x0270) {
            boolean joint = kanal == 2;
            if (ekstraFmt != null && ekstraFmt.length >= 8)
                joint = MesinDekodePcm.le16(ekstraFmt, 6) != 0;
            return MesinAtrac3.dekode(isi, 0, isi.length,
                    kanal, fs, blockAlign, joint, false,
                    wadah + " ATRAC3");
        }
        float[] antar = MesinDekodePcmSampel.bacaPcm(isi, 0, isi.length,
                kanal, tagCodec == 0x03 ? -32 : (bit > 0 ? bit : 16),
                false, bit == 8);
        return MesinDekodePcm.hasilStereo(antar, kanal, fs,
                wadah + " " + nama, 0);
    }

    /**
     * Rakit muatan satu aliran dari paket-paket ASF: kepala koreksi
     * galat, info penguraian muatan, lalu muatan tunggal/ganda.
     * Fragmen objek media digabung menurut urutan kedatangannya
     * (offset fragmen dipakai untuk membuang fragmen yatim).
     */
    private static byte[] kumpulkanPaketAsf(
            byte[] b, int mulai, int panjang, int ukuranPaket,
            int nomorAliran, java.util.List<byte[]> objekKeluar) {
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        Map<Integer, byte[]> objek = new HashMap<>();
        int akhir = Math.min(b.length, mulai + panjang);
        for (int p = mulai; p + 8 <= akhir; p += ukuranPaket) {
            int q = p;
            int batasPaket = Math.min(akhir, p + ukuranPaket);
            if ((b[q] & 0x80) != 0) q += 1 + (b[q] & 0x0F);
            if (q + 2 > batasPaket) continue;
            int benderaPanjang = b[q++] & 0xFF;
            int benderaProperti = b[q++] & 0xFF;
            boolean ganda = (benderaPanjang & 1) != 0;
            int tipePanjangPaket = (benderaPanjang >> 5) & 3;
            int tipeUrutan = (benderaPanjang >> 3) & 3;
            int tipeIsi = (benderaPanjang >> 1) & 3;
            int panjangPaket = bacaTipe(b, q, tipePanjangPaket);
            q += tipePanjangPaket == 3 ? 4 : tipePanjangPaket;
            q += tipeUrutan == 3 ? 4 : tipeUrutan;
            int isiAkhir = bacaTipe(b, q, tipeIsi);
            q += tipeIsi == 3 ? 4 : tipeIsi;
            q += 6; // waktu kirim 4 + durasi 2
            int jumlahMuatan = 1, tipePanjangMuatan = 0;
            if (ganda && q < batasPaket) {
                int v = b[q++] & 0xFF;
                jumlahMuatan = v & 0x3F;
                tipePanjangMuatan = (v >> 6) & 3;
            }
            int tipeReplika = benderaProperti & 3;
            int tipeOffset = (benderaProperti >> 2) & 3;
            int tipeNomorObjek = (benderaProperti >> 4) & 3;
            int tipeNomorAliran = (benderaProperti >> 6) & 3;
            int akhirMuatan = batasPaket - isiAkhir;
            if (panjangPaket > 0)
                akhirMuatan = Math.min(akhirMuatan, p + panjangPaket
                        - isiAkhir);
            for (int m = 0; m < jumlahMuatan && q < akhirMuatan; m++) {
                int aliran = b[q] & 0x7F;
                q += tipeNomorAliran == 3 ? 4
                        : Math.max(1, tipeNomorAliran);
                int nomorObjek = bacaTipe(b, q, tipeNomorObjek);
                q += tipeNomorObjek == 3 ? 4 : tipeNomorObjek;
                int offset = bacaTipe(b, q, tipeOffset);
                q += tipeOffset == 3 ? 4 : tipeOffset;
                int panjangReplika = bacaTipe(b, q, tipeReplika);
                q += tipeReplika == 3 ? 4 : tipeReplika;
                int ukuranObjek = panjangReplika >= 4
                        ? MesinDekodePcm.le32(b, q) : 0;
                q += Math.max(0, panjangReplika);
                int panjangMuatan;
                if (ganda) {
                    panjangMuatan = bacaTipe(b, q, tipePanjangMuatan);
                    q += tipePanjangMuatan == 3 ? 4 : tipePanjangMuatan;
                } else {
                    panjangMuatan = akhirMuatan - q;
                }
                panjangMuatan = Math.min(panjangMuatan, akhirMuatan - q);
                if (panjangMuatan <= 0) break;
                if (nomorAliran < 0 || aliran == nomorAliran) {
                    if (ukuranObjek > 0 && offset == 0) {
                        byte[] buf = new byte[ukuranObjek];
                        System.arraycopy(b, q, buf, 0,
                                Math.min(panjangMuatan, ukuranObjek));
                        objek.put(nomorObjek, buf);
                        if (panjangMuatan >= ukuranObjek) {
                            keluar.write(buf, 0, ukuranObjek);
                            if (objekKeluar != null)
                                objekKeluar.add(buf);
                            objek.remove(nomorObjek);
                        }
                    } else if (ukuranObjek > 0
                            && objek.containsKey(nomorObjek)) {
                        byte[] buf = objek.get(nomorObjek);
                        int salin = Math.min(panjangMuatan,
                                buf.length - offset);
                        if (salin > 0)
                            System.arraycopy(b, q, buf, offset, salin);
                        if (offset + panjangMuatan >= buf.length) {
                            keluar.write(buf, 0, buf.length);
                            if (objekKeluar != null)
                                objekKeluar.add(buf);
                            objek.remove(nomorObjek);
                        }
                    } else if (ukuranObjek <= 0) {
                        keluar.write(b, q, panjangMuatan);
                        if (objekKeluar != null)
                            objekKeluar.add(java.util.Arrays
                                    .copyOfRange(b, q,
                                            q + panjangMuatan));
                    }
                }
                q += panjangMuatan;
            }
        }
        return keluar.toByteArray();
    }

    private static int bacaTipe(byte[] b, int pos, int tipe) {
        switch (tipe) {
            case 1: return pos < b.length ? b[pos] & 0xFF : 0;
            case 2: return pos + 2 <= b.length
                    ? MesinDekodePcm.le16(b, pos) : 0;
            case 3: return pos + 4 <= b.length
                    ? MesinDekodePcm.le32(b, pos) : 0;
            default: return 0;
        }
    }

    static String namaTagWav(int tag) {
        switch (tag) {
            case 0x0001: return "PCM";
            case 0x0003: return "PCM float";
            case 0x0050: return "MPEG Audio Layer I/II";
            case 0x0055: return "MP3";
            case 0x00FF: case 0x1610: return "AAC";
            case 0x2000: return "AC-3";
            case 0x2001: return "DTS";
            case 0x0271: return "ATRAC3+";
            case 0xA106: return "AAC (Nero)";
            case 0x0160: return "WMA 1";
            case 0x0161: return "WMA 2";
            case 0x0162: return "WMA Pro";
            case 0x0163: return "WMA Lossless";
            case 0x000A: return "WMA Voice";
            case 0x0270: return "ATRAC3";
            case 0xFFFE: return "WAVE_FORMAT_EXTENSIBLE";
            default: return "codec 0x" + Integer.toHexString(tag);
        }
    }

    // ===== RealAudio (.rm/.ra/.ram) =====

    static MesinDekodePcm.Hasil dekodeReal(byte[] b)
            throws IOException {
        return MesinDekodeReal.dekode(b);
    }
}
