package com.pla.manajermandiri.mesin;

import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;

/** Demuxer ASF/WMV tulisan sendiri. */
final class MesinVideoWadahAsf {
    private MesinVideoWadahAsf() {}

    static String guid(byte[] d, int o) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 16 && o + i < d.length; i++)
            sb.append(String.format("%02x", d[o + i] & 0xFF));
        return sb.toString();
    }

    static final String GUID_KEPALA =
            "3026b2758e66cf11a6d900aa0062ce6c";
    static final String GUID_PROPERTI_BERKAS =
            "a1dcab8c47a9cf118ee400c00c205365";
    static final String GUID_PROPERTI_ALIRAN =
            "9107dcb7b7a9cf118ee600c00c205365";
    static final String GUID_DATA =
            "3626b2758e66cf11a6d900aa0062ce6c";
    static final String GUID_VIDEO_MEDIA =
            "c0ef19bc4d5bcf11a8fd00805f5c442b";
    static final String GUID_AUDIO_MEDIA =
            "409e69f84d5bcf11a8fd00805f5c442b";

    static MesinVideoWadah.Info bacaAsf(RandomAccessFile raf) throws Exception {
        MesinVideoWadah.Info info = new MesinVideoWadah.Info();
        info.wadah = "asf";
        byte[] kepala = MesinVideoWadah.baca(raf, 0, 30);
        if (!guid(kepala, 0).equals(GUID_KEPALA)) return info;
        long ukuranKepala = u64le(kepala, 16);
        int jumlahObjek = (int) MesinVideoWadah.u32le(kepala, 24);
        long ukuranPaket = 0;
        int nomorVideo = -1, nomorAudio = -1;
        long dataMulai = -1, dataUkuran = 0;
        long p = 30;
        for (int objek = 0; objek < jumlahObjek && p + 24 <= ukuranKepala;
                objek++) {
            byte[] oh = MesinVideoWadah.baca(raf, p, 24);
            String g = guid(oh, 0);
            long ukuran = u64le(oh, 16);
            if (ukuran < 24) break;
            // Objek enkripsi konten ASF = ber-DRM.
            if (g.equals("fbb3112223bdd211b4b700a0c955fc6e")
                    || g.equals("14e68a292226174cb935dae07ee9289c"))
                info.berDrm = true;
            byte[] isi = MesinVideoWadah.baca(raf, p + 24,
                    (int) Math.min(ukuran - 24, 65536));
            if (g.equals(GUID_PROPERTI_BERKAS) && isi.length >= 80) {
                long durasi100ns = u64le(isi, 40);
                long prerollMs = u64le(isi, 56);
                info.durasiUs = durasi100ns / 10 - prerollMs * 1000;
                ukuranPaket = MesinVideoWadah.u32le(isi, 68);
            } else if (g.equals(GUID_PROPERTI_ALIRAN) && isi.length >= 54) {
                String jenisAliran = guid(isi, 0);
                int nomor = MesinVideoWadah.u16le(isi, 48) & 0x7F;
                int panjangTipe = (int) MesinVideoWadah.u32le(isi, 40);
                byte[] tipe = new byte[Math.min(panjangTipe,
                        isi.length - 54)];
                System.arraycopy(isi, 54, tipe, 0, tipe.length);
                if (jenisAliran.equals(GUID_VIDEO_MEDIA) && nomorVideo < 0
                        && tipe.length >= 51) {
                    nomorVideo = nomor;
                    info.lebar = (int) MesinVideoWadah.u32le(tipe, 0);
                    info.tinggi = (int) MesinVideoWadah.u32le(tipe, 4);
                    // BITMAPINFOHEADER di offset 11 data tipe.
                    String fourcc = MesinVideoWadah.teks(tipe, 11 + 16, 4);
                    info.codecVideo = fourcc;
                    info.mimeVideo =
                            MesinVideoWadah.mimeVideoDariFourcc(fourcc);
                    if (tipe.length > 11 + 40) {
                        info.configVideo = new byte[tipe.length - 51];
                        System.arraycopy(tipe, 51, info.configVideo, 0,
                                info.configVideo.length);
                    }
                } else if (jenisAliran.equals(GUID_AUDIO_MEDIA)
                        && nomorAudio < 0 && tipe.length >= 18) {
                    nomorAudio = nomor;
                    int tag = MesinVideoWadah.u16le(tipe, 0);
                    info.codecAudio = "tag-" + Integer.toHexString(tag);
                    info.mimeAudio = MesinVideoWadah.mimeAudioDariTag(tag);
                    info.kanal = MesinVideoWadah.u16le(tipe, 2);
                    info.sampleRate = (int) MesinVideoWadah.u32le(tipe, 4);
                    if (tipe.length > 18) {
                        int cb = MesinVideoWadah.u16le(tipe, 16);
                        if (cb > 0 && tipe.length >= 18 + cb) {
                            info.configAudio = new byte[cb];
                            System.arraycopy(tipe, 18, info.configAudio,
                                    0, cb);
                        }
                    }
                }
            }
            p += ukuran;
        }
        // Objek data sesudah kepala.
        long q = ukuranKepala;
        while (q + 24 <= raf.length()) {
            byte[] oh = MesinVideoWadah.baca(raf, q, 24);
            String g = guid(oh, 0);
            long ukuran = u64le(oh, 16);
            if (ukuran < 24) break;
            // Objek enkripsi konten ASF = ber-DRM.
            if (g.equals("fbb3112223bdd211b4b700a0c955fc6e")
                    || g.equals("14e68a292226174cb935dae07ee9289c"))
                info.berDrm = true;
            if (g.equals(GUID_DATA)) {
                dataMulai = q + 24 + 26; // GUID berkas + total paket + cadangan
                dataUkuran = ukuran - 24 - 26;
                break;
            }
            q += ukuran;
        }
        if (dataMulai < 0 || ukuranPaket <= 0) return info;
        // Paket data ASF ukuran tetap; muatan bisa terpecah/tergabung.
        // Kumpulkan per aliran menurut cap waktu presentasi.
        Map<Long, PesAsf> kumpul = new HashMap<>();
        long akhirData = Math.min(raf.length(), dataMulai + dataUkuran);
        for (long paket = dataMulai; paket + ukuranPaket <= akhirData;
                paket += ukuranPaket) {
            byte[] b = MesinVideoWadah.baca(raf, paket, (int) ukuranPaket);
            int i = 0;
            if ((b[i] & 0x80) != 0) { // koreksi galat
                int panjangKoreksi = b[i] & 0x0F;
                i += 1 + panjangKoreksi;
            }
            if (i >= b.length) continue;
            int bendera = b[i++] & 0xFF;
            int jenisPanjangPaket = (bendera >> 5) & 3;
            int jenisPadding = (bendera >> 3) & 3;
            int jenisUrutan = (bendera >> 1) & 3;
            boolean banyakMuatan = (bendera & 1) != 0;
            i += panjangJenis(jenisUrutan);
            i += panjangJenis(jenisPadding) == 0 ? 0
                    : 0; // padding dibaca di bawah dengan urutan benar
            // Urutan sebenarnya: panjang paket, urutan, padding, waktu
            // kirim, durasi. Baca ulang dari sesudah bendera.
            i = (b[0] & 0x80) != 0 ? 1 + (b[0] & 0x0F) : 0;
            i++; // bendera
            int benderaSifat = b[i++] & 0xFF;
            int jenisPanjangMuatan = (benderaSifat >> 6) & 3;
            int jenisNomorMedia = (benderaSifat >> 4) & 3;
            int jenisOffset = (benderaSifat >> 2) & 3;
            int jenisWaktuPresentasi = benderaSifat & 3;
            long panjangPaket = bacaJenis(b, i, jenisPanjangPaket);
            i += panjangJenis(jenisPanjangPaket);
            i += panjangJenis(jenisUrutan);
            long padding = bacaJenis(b, i, jenisPadding);
            i += panjangJenis(jenisPadding);
            i += 4; // waktu kirim
            i += 2; // durasi
            int jumlahMuatan = 1;
            int jenisPanjangMuatanBanyak = 0;
            if (banyakMuatan) {
                int bm = b[i++] & 0xFF;
                jumlahMuatan = bm & 0x3F;
                jenisPanjangMuatanBanyak = (bm >> 6) & 3;
            }
            long batasPaket = paket + (panjangPaket > 0
                    ? Math.min(panjangPaket, ukuranPaket) : ukuranPaket)
                    - padding;
            for (int m = 0; m < jumlahMuatan && paket + i < batasPaket; m++) {
                int nomorAliran = b[i++] & 0x7F;
                boolean kunci = (b[i - 1] & 0x80) != 0;
                long nomorMedia = bacaJenis(b, i, jenisNomorMedia);
                i += panjangJenis(jenisNomorMedia);
                long offset = bacaJenis(b, i, jenisOffset);
                i += panjangJenis(jenisOffset);
                // Panjang data replikasi (jenis dari bendera sifat).
                int panjangReplikasi = (int) bacaJenis(b, i,
                        jenisWaktuPresentasi);
                i += panjangJenis(jenisWaktuPresentasi);
                long waktuPresentasi = 0;
                long ukuranMedia = 0;
                if (offset == 0 && panjangReplikasi >= 8) {
                    ukuranMedia = MesinVideoWadah.u32le(b, i);
                    waktuPresentasi = MesinVideoWadah.u32le(b, i + 4);
                }
                i += panjangReplikasi;
                int panjangMuatan;
                if (banyakMuatan) {
                    panjangMuatan = (int) bacaJenis(b, i,
                            jenisPanjangMuatanBanyak);
                    i += panjangJenis(jenisPanjangMuatanBanyak);
                } else {
                    panjangMuatan = (int) (batasPaket - (paket + i));
                }
                long kunciKumpul = ((long) nomorAliran << 32)
                        | (nomorMedia & 0xFFFFFFFFL);
                PesAsf k = kumpul.get(kunciKumpul);
                if (k == null) {
                    k = new PesAsf();
                    kumpul.put(kunciKumpul, k);
                }
                if (offset == 0) {
                    k.waktuUs = waktuPresentasi * 1000;
                    k.kunci = kunci;
                    k.ukuranMedia = ukuranMedia;
                }
                tambahFragmenAsf(k, paket + i, panjangMuatan);
                i += panjangMuatan;
            }
        }
        List<Map.Entry<Long, PesAsf>> entri =
                new ArrayList<>(kumpul.entrySet());
        entri.sort((a, b) -> Long.compare(a.getValue().waktuUs,
                b.getValue().waktuUs));
        for (Map.Entry<Long, PesAsf> e : entri) {
            int nomorAliran = (int) (e.getKey() >> 32);
            PesAsf k = e.getValue();
            if (k.ukuran <= 0) continue;
            MesinVideoWadah.Sampel s = new MesinVideoWadah.Sampel(k.fragmen.get(0), k.ukuran,
                    k.waktuUs, k.kunci);
            s.fragmen = new long[k.fragmen.size()];
            for (int i = 0; i < s.fragmen.length; i++)
                s.fragmen[i] = k.fragmen.get(i);
            if (nomorAliran == nomorVideo) info.video.add(s);
            else if (nomorAliran == nomorAudio) info.audio.add(s);
        }
        info.video.sort((a, b) -> Long.compare(a.waktuUs, b.waktuUs));
        info.audio.sort((a, b) -> Long.compare(a.waktuUs, b.waktuUs));
        MesinVideoWadah.rapikanWaktu(info);
        return info;
    }

    static final class PesAsf {
        final List<Long> fragmen = new ArrayList<>();
        int ukuran;
        long waktuUs;
        boolean kunci;
        long ukuranMedia;
    }

    static void tambahFragmenAsf(PesAsf k, long offset, int ukuran) {
        if (ukuran <= 0) return;
        k.fragmen.add(offset);
        k.fragmen.add((long) ukuran);
        k.ukuran += ukuran;
    }

    static int panjangJenis(int jenis) {
        return jenis == 1 ? 1 : jenis == 2 ? 2 : jenis == 3 ? 4 : 0;
    }

    static long bacaJenis(byte[] b, int i, int jenis) {
        switch (jenis) {
            case 1: return b[i] & 0xFF;
            case 2: return MesinVideoWadah.u16le(b, i);
            case 3: return MesinVideoWadah.u32le(b, i);
            default: return 0;
        }
    }

    static long u64le(byte[] d, int o) {
        long v = 0;
        for (int i = 7; i >= 0; i--) v = (v << 8) | (d[o + i] & 0xFF);
        return v;
    }
}
