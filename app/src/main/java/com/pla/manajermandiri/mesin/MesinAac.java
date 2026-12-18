package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Dekoder AAC tulisan sendiri (profil LC terutama; unsur SCE,
 * CPE, LFE, DSE, FIL, PCE): ADTS lepas, dan unit akses mentah
 * dari wadah lain (Awa MMF, OMA, ASF, WAV). MS/intensitas/PNS,
 * TNS, pulsa, jendela sinus/Kaiser-Bessel, IMDCT berbasis FFT
 * sendiri, dan tumpang-tindih tambah. SBR (HE-AAC) di unsur
 * FIL diterapkan di atas inti LC (MesinSbr/MesinSbrSintesis)
 * dan PS HE-AAC v2 memperluas mono SBR jadi stereo
 * (MesinPs); nama format menyebut apa adanya bila SBR/PS
 * gagal diurai.
 * Coupling channel element (mandiri dan bergantung, sebelum/
 * sesudah TNS), prediktor frekuensi profil Main, dan prediksi
 * jangka panjang profil LTP diterapkan. Gain control SSR
 * diterapkan per band PQF di MesinAacSsr.
 */
final class MesinAac {
    private MesinAac() {}

    /** Satu dekoder berjalan: keadaan per kanal + acak PNS. */
    static final class Dekoder {
        final int indeksLaju;
        final int profil; // 0 Main, 1 LC, 2 SSR, 3 LTP
        int konfigurasiKanal;
        final List<MesinAacSintesis.Keadaan> keadaan = new ArrayList<>();
        final long[] acak = {0x9E3779B97F4A7C15L};
        boolean adaSbr;
        int sbrTipe; // 0 tidak, 1 SBR, 2 PS (dari ASC eksplisit)
        boolean sbrDiterapkan;
        boolean psDiterapkan;
        MesinSbr.Kepala kepalaSbr;
        MesinSbrSintesis.Keadaan keadaanSbr;
        int kanalTerbesar;

        Dekoder(int indeksLaju, int konfigurasiKanal, int profil) {
            this.indeksLaju = indeksLaju;
            this.konfigurasiKanal = konfigurasiKanal;
            this.profil = profil;
        }

        final java.util.Map<Integer, MesinAacSintesis.Keadaan>
                keadaanPerUnsur = new java.util.HashMap<>();

        /** Keadaan tetap per unsur+tag+kanal antar-bingkai. */
        MesinAacSintesis.Keadaan keadaanUntuk(int id, int tag,
                                              int kanal) {
            int kunci = (id << 8) | (tag << 2) | kanal;
            MesinAacSintesis.Keadaan k = keadaanPerUnsur.get(kunci);
            if (k == null) {
                k = new MesinAacSintesis.Keadaan();
                keadaanPerUnsur.put(kunci, k);
                keadaan.add(k);
            }
            return k;
        }
    }

    // Posisi kanal per konfigurasi: 0 kiri, 1 kanan, 2 tengah,
    // 3 LFE, 4 belakang kiri, 5 belakang kanan, 6 samping kiri,
    // 7 samping kanan, 8 belakang tengah.
    static final int[][] POSISI = {
            {}, {2}, {0, 1}, {2, 0, 1}, {2, 0, 1, 8},
            {2, 0, 1, 4, 5}, {2, 0, 1, 4, 5, 3},
            {2, 0, 1, 6, 7, 4, 5, 3},
            {}, {}, {}, {2, 0, 1, 4, 5, 6, 7},
            {2, 0, 1, 4, 5, 6, 7, 3}, {}, {2, 0, 1, 6, 7, 4, 5, 3}};
    static final double[][] CAMPUR = {
            {1, 0}, {0, 1}, {0.707, 0.707}, {0, 0},
            {0.707, 0}, {0, 0.707}, {0.707, 0}, {0, 0.707},
            {0.5, 0.5}};

    /**
     * Dekode ADTS lepas (juga isi Awa MMF berisi AAC). Bingkai
     * rusak di tengah dilewati dengan mencari sinkron berikutnya;
     * bingkai pertama yang gagal membuat seluruhnya gagal.
     */
    static MesinDekodePcm.Hasil dekodeAdts(byte[] b, String wadah)
            throws IOException {
        Dekoder dekoder = null;
        List<float[]> bingkai = new ArrayList<>();
        int pos = cariSinkronAdts(b, 0);
        int gagal = 0;
        while (pos >= 0 && pos + 7 <= b.length) {
            int profil = (b[pos + 2] >> 6) & 3;
            int indeksLaju = (b[pos + 2] >> 2) & 0xF;
            int konfigurasi = ((b[pos + 2] & 1) << 2)
                    | ((b[pos + 3] >> 6) & 3);
            int panjang = ((b[pos + 3] & 3) << 11)
                    | ((b[pos + 4] & 0xFF) << 3)
                    | ((b[pos + 5] >> 5) & 7);
            int kepala = (b[pos + 1] & 1) != 0 ? 7 : 9;
            if (indeksLaju >= 13 || panjang < kepala
                    || pos + panjang > b.length) {
                pos = cariSinkronAdts(b, pos + 1);
                continue;
            }
            if (dekoder == null)
                dekoder = new Dekoder(indeksLaju, konfigurasi, profil);
            byte[] muatan = new byte[panjang - kepala];
            System.arraycopy(b, pos + kepala, muatan, 0,
                    muatan.length);
            try {
                bingkai.add(dekodeUnit(dekoder, muatan));
            } catch (IOException e) {
                if (bingkai.isEmpty()) throw e;
                gagal++;
                bingkai.add(new float[dekoder.sbrDiterapkan ? 4096 : 2048]);
                for (MesinAacSintesis.Keadaan k : dekoder.keadaan)
                    java.util.Arrays.fill(k.sebelumnya, 0);
            }
            pos += panjang;
            if (pos < b.length
                    && cariSinkronAdts(b, pos) != pos)
                pos = cariSinkronAdts(b, pos);
        }
        if (dekoder == null || bingkai.isEmpty())
            throw new IOException(wadah + " berisi AAC tetapi "
                    + "bingkai ADTS-nya tidak ditemukan");
        return rakit(dekoder, bingkai, wadah, gagal);
    }

    private static int cariSinkronAdts(byte[] b, int dari) {
        for (int i = Math.max(0, dari); i + 2 <= b.length; i++)
            if ((b[i] & 0xFF) == 0xFF && (b[i + 1] & 0xF6) == 0xF0)
                return i;
        return -1;
    }

    /**
     * Dekode unit akses mentah berurutan (tanpa kepala ADTS)
     * dari wadah lain. konfigurasiKanal 0 berarti PCE di aliran
     * yang menentukan.
     */
    static MesinDekodePcm.Hasil dekodeUnitMentah(
            List<byte[]> unit, int indeksLaju, int konfigurasiKanal,
            int profil, String wadah) throws IOException {
        return dekodeUnitMentah(unit, indeksLaju, konfigurasiKanal,
                profil, wadah, 0);
    }

    /** Unit mentah dengan tipe SBR/PS eksplisit dari ASC. */
    static MesinDekodePcm.Hasil dekodeUnitMentah(
            List<byte[]> unit, int indeksLaju, int konfigurasiKanal,
            int profil, String wadah, int sbrTipe)
            throws IOException {
        if (indeksLaju < 0 || indeksLaju >= 13)
            throw new IOException(wadah + " berisi AAC dengan "
                    + "indeks laju tidak dikenal");
        Dekoder dekoder = new Dekoder(indeksLaju, konfigurasiKanal,
                profil);
        dekoder.sbrTipe = sbrTipe;
        List<float[]> bingkai = new ArrayList<>();
        int gagal = 0;
        for (byte[] muatan : unit) {
            if (muatan == null || muatan.length == 0) continue;
            try {
                bingkai.add(dekodeUnit(dekoder, muatan));
            } catch (IOException e) {
                if (bingkai.isEmpty()) throw e;
                gagal++;
                bingkai.add(new float[dekoder.sbrDiterapkan ? 4096 : 2048]);
                for (MesinAacSintesis.Keadaan k : dekoder.keadaan)
                    java.util.Arrays.fill(k.sebelumnya, 0);
            }
        }
        if (bingkai.isEmpty())
            throw new IOException(wadah + " berisi AAC tetapi "
                    + "tidak ada unit aksesnya");
        return rakit(dekoder, bingkai, wadah, gagal);
    }

    private static MesinDekodePcm.Hasil rakit(
            Dekoder dekoder, List<float[]> bingkai, String wadah,
            int gagal) {
        int total = 0;
        for (float[] b : bingkai) total += b.length;
        float[] pcm = new float[total];
        int pos = 0;
        for (float[] b : bingkai) {
            System.arraycopy(b, 0, pcm, pos, b.length);
            pos += b.length;
        }
        MesinDekodePcm.Hasil h = new MesinDekodePcm.Hasil();
        h.pcm = pcm;
        h.fs = MesinAacTabel.LAJU[dekoder.indeksLaju]
                * (dekoder.sbrDiterapkan ? 2 : 1);
        h.kanalAsli = Math.max(1, dekoder.kanalTerbesar);
        String profil = new String[]{"Main", "LC", "SSR", "LTP"}[
                dekoder.profil & 3];
        h.format = wadah + (dekoder.psDiterapkan
                        ? " HE-AAC v2 (SBR+PS)"
                        : dekoder.sbrDiterapkan
                                ? " HE-AAC (SBR)"
                                : " AAC " + profil)
                + (dekoder.adaSbr && !dekoder.sbrDiterapkan
                        ? " (inti LC; SBR tidak diterapkan)"
                        : "")
                + (gagal > 0 ? " (" + gagal + " bingkai rusak "
                        + "dilewati)" : "");
        return h;
    }

    /** Satu unsur kanal bingkai ini beserta keadaan sintesisnya. */
    static final class Unsur {
        int id; // 0 SCE, 1 CPE, 2 CCE, 3 LFE
        int tag;
        MesinAacKanal.Kanal[] kanal;
        MesinAacSintesis.Keadaan[] keadaan;
        float[][] keluaran;
        // Khusus CCE:
        int titikKopling; // 0 sebelum TNS, 1 sesudah TNS, 3 sesudah IMDCT
        int[][] target;   // {id unsur target, tag, pilih kanal}
        float[][] gain;   // per daftar gain, per band (atau [0])
    }

    /**
     * Dekode satu raw_data_block menjadi 1024 sampel stereo.
     * Unsur SCE/CPE/LFE menjadi kanal keluaran menurut urutan
     * unsur di aliran, lalu dicampur turun menurut posisi
     * konfigurasi. CCE ditambahkan ke targetnya pada titik
     * koplingnya; prediktor Main dan LTP diterapkan per kanal.
     */
    private static float[] dekodeUnit(Dekoder dekoder, byte[] muatan)
            throws IOException {
        MesinAacBit.Bit br = new MesinAacBit.Bit(muatan);
        List<Unsur> unsur = new ArrayList<>();
        List<Unsur> kopling = new ArrayList<>();
        List<byte[]> fillSbr = new ArrayList<>();
        List<Unsur> targetSbr = new ArrayList<>();
        while (br.sisa() > 7) {
            int id = br.ambil(3);
            if (id == 7) break; // END
            if (id == 6) { // FIL
                int hitung = br.ambil(4);
                if (hitung == 15) hitung += br.ambil(8) - 1;
                byte[] isi = new byte[hitung];
                for (int i = 0; i < hitung; i++)
                    isi[i] = (byte) br.ambil(8);
                if (hitung > 0 && ((isi[0] >> 4) & 15) >= 13
                        && ((isi[0] >> 4) & 15) <= 14) {
                    dekoder.adaSbr = true; // EXT_SBR_DATA(_CRC)
                    Unsur target = null;
                    for (int i = unsur.size() - 1; i >= 0; i--)
                        if (unsur.get(i).id != 2) {
                            target = unsur.get(i);
                            break;
                        }
                    if (target != null) {
                        fillSbr.add(isi);
                        targetSbr.add(target);
                    }
                }
                continue;
            }
            int tag = br.ambil(4); // element_instance_tag
            switch (id) {
                case 0: case 3: { // SCE / LFE
                    Unsur u = new Unsur();
                    u.id = id;
                    u.tag = tag;
                    MesinAacKanal.Kanal k = MesinAacKanal.bacaKanal(
                            br, dekoder.indeksLaju, null,
                            dekoder.profil);
                    MesinAacKanal.dekuantisasi(k, dekoder.acak);
                    u.kanal = new MesinAacKanal.Kanal[]{k};
                    u.keadaan = new MesinAacSintesis.Keadaan[]{
                            dekoder.keadaanUntuk(id, tag, 0)};
                    MesinAacAlat.terapkanPrediktorMain(dekoder, u, 0);
                    unsur.add(u);
                    break;
                }
                case 1: { // CPE
                    Unsur u = new Unsur();
                    u.id = id;
                    u.tag = tag;
                    MesinAacBit.Info bersama = null;
                    MesinAacBit.Info bersamaKanan = null;
                    if (br.ambil(1) != 0) {
                        bersama = MesinAacBit.bacaInfo(br,
                                dekoder.profil, dekoder.indeksLaju);
                        bersamaKanan = bersama.salin();
                        if (bersama.prediktorAda
                                && dekoder.profil == 3
                                && br.ambil(1) != 0)
                            MesinAacBit.bacaLtp(br, bersamaKanan);
                        bersama.maskMs = br.ambil(2);
                        bersamaKanan.maskMs = bersama.maskMs;
                        if (bersama.maskMs == 1) {
                            int[][] grup = MesinAacBit.grupDari(
                                    bersama);
                            bersama.msDipakai =
                                    new int[grup.length]
                                            [bersama.maksSfb];
                            for (int g = 0; g < grup.length; g++)
                                for (int s = 0;
                                     s < bersama.maksSfb; s++)
                                    bersama.msDipakai[g][s] =
                                            br.ambil(1);
                            bersamaKanan.msDipakai =
                                    bersama.msDipakai;
                        }
                    }
                    MesinAacKanal.Kanal kiri =
                            MesinAacKanal.bacaKanal(br,
                                    dekoder.indeksLaju, bersama,
                                    dekoder.profil);
                    MesinAacKanal.Kanal kanan =
                            MesinAacKanal.bacaKanal(br,
                                    dekoder.indeksLaju,
                                    bersamaKanan, dekoder.profil);
                    MesinAacKanal.dekuantisasi(kiri, dekoder.acak);
                    MesinAacKanal.dekuantisasi(kanan, dekoder.acak);
                    u.kanal = new MesinAacKanal.Kanal[]{kiri, kanan};
                    u.keadaan = new MesinAacSintesis.Keadaan[]{
                            dekoder.keadaanUntuk(id, tag, 0),
                            dekoder.keadaanUntuk(id, tag, 1)};
                    if (bersama != null) {
                        MesinAacAlat.terapkanMsBersama(kiri, kanan, bersama);
                        MesinAacAlat.terapkanPrediktorMain(dekoder, u, 0);
                        MesinAacAlat.terapkanPrediktorMain(dekoder, u, 1);
                        MesinAacAlat.terapkanIntensitasBersama(kiri, kanan,
                                bersama);
                    } else {
                        MesinAacAlat.terapkanPrediktorMain(dekoder, u, 0);
                        MesinAacAlat.terapkanPrediktorMain(dekoder, u, 1);
                    }
                    unsur.add(u);
                    break;
                }
                case 2: { // CCE
                    Unsur u = MesinAacKopling.bacaKopling(dekoder, br, tag);
                    kopling.add(u);
                    unsur.add(u);
                    break;
                }
                case 4: { // DSE
                    int sejajar = br.ambil(1);
                    int hitung = br.ambil(8);
                    if (hitung == 255) hitung += br.ambil(8);
                    if (sejajar != 0)
                        br.p = (br.p + 7) / 8 * 8;
                    for (int i = 0; i < hitung; i++) br.ambil(8);
                    break;
                }
                case 5: // PCE
                    MesinAacAlat.bacaPce(dekoder, br);
                    break;
                default:
                    throw new IOException("Unsur AAC tidak dikenal: "
                            + id);
            }
        }
        List<float[]> kanal = new ArrayList<>();
        for (Unsur u : unsur)
            if (u.id != 2)
                for (int c = 0; c < u.kanal.length; c++)
                    kanal.add(null);
        if (kanal.isEmpty())
            throw new IOException("Bingkai AAC tanpa unsur kanal");
        // TNS kanal kopling dulu: spektrumnya yang ditambahkan
        // ke target sudah tersaring.
        for (Unsur u : kopling) {
            MesinAacAlat.terapkanLtp(dekoder, u, 0);
            MesinAacKanal.terapkanTns(u.kanal[0],
                    dekoder.indeksLaju);
        }
        for (Unsur u : unsur) {
            if (u.id == 2) continue;
            MesinAacKopling.terapkanKoplingSpektrum(unsur, kopling, u, 0);
            for (int c = 0; c < u.kanal.length; c++)
                MesinAacAlat.terapkanLtp(dekoder, u, c);
            for (int c = 0; c < u.kanal.length; c++)
                MesinAacKanal.terapkanTns(u.kanal[c],
                        dekoder.indeksLaju);
            MesinAacKopling.terapkanKoplingSpektrum(unsur, kopling, u, 1);
        }
        // Sintesis kanal keluaran dan kanal kopling mandiri.
        for (Unsur u : unsur) {
            if (u.id == 2 && u.titikKopling != 3) continue;
            u.keluaran = new float[u.kanal.length][];
            for (int c = 0; c < u.kanal.length; c++) {
                u.keluaran[c] = MesinAacSintesis.sintesis(
                        u.keadaan[c], u.kanal[c]);
                if (dekoder.profil == 3)
                    MesinAacAlat.perbaruiRiwayatLtp(u.keadaan[c], u.keluaran[c]);
            }
        }
        // Kopling mandiri ditambahkan sesudah IMDCT.
        for (Unsur u : unsur) {
            if (u.id == 2) continue;
            for (Unsur cc : kopling) {
                if (cc.titikKopling != 3) continue;
                int indeksGain = 0;
                for (int[] t : cc.target) {
                    if (t[0] == u.id && t[1] == u.tag) {
                        if (t[2] != 1) {
                            MesinAacKopling.tambahKeluaran(u.keluaran[0],
                                    cc.keluaran[0],
                                    cc.gain[indeksGain][0]);
                            if (t[2] != 0) indeksGain++;
                        }
                        if (t[2] != 2 && u.keluaran.length > 1)
                            MesinAacKopling.tambahKeluaran(u.keluaran[1],
                                    cc.keluaran[0],
                                    cc.gain[indeksGain++][0]);
                        else if (t[2] != 2)
                            indeksGain++;
                    } else {
                        indeksGain += 1 + (t[2] == 3 ? 1 : 0);
                    }
                }
            }
        }
        MesinAacSbr.terapkanSbr(dekoder, fillSbr, targetSbr);
        kanal.clear();
        for (Unsur u : unsur)
            if (u.id != 2)
                for (int c = 0; c < u.keluaran.length; c++)
                    kanal.add(null);
        int posisi = 0;
        for (Unsur u : unsur)
            if (u.id != 2)
                for (int c = 0; c < u.keluaran.length; c++)
                    kanal.set(posisi++, u.keluaran[c]);
        dekoder.kanalTerbesar = Math.max(dekoder.kanalTerbesar,
                kanal.size());
        return MesinAacAlat.campurTurun(dekoder, kanal);
    }

    /** Lihat MesinAacKonfig.bacaKonfigSpesifik. */
    static int[] bacaKonfigSpesifik(byte[] asc, int mulai) {
        return MesinAacKonfig.bacaKonfigSpesifik(asc, mulai);
    }

    /** ByteArrayOutputStream dipakai wadah lain untuk muatan. */
    static byte[] gabung(List<byte[]> bagian) {
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        for (byte[] b : bagian) keluar.write(b, 0, b.length);
        return keluar.toByteArray();
    }
}
