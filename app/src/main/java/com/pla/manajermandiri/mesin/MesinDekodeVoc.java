package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Dekoder VOC (Creative Voice File) tulisan sendiri, termasuk
 * ADPCM Creative 4/2,6/2-bit. Dipisah dari MesinDekodePcmWadah
 * supaya berkas tetap pendek.
 */
final class MesinDekodeVoc {
    private MesinDekodeVoc() {}

    // ===== VOC =====

    /**
     * Keadaan ADPCM Creative antar-blok: byte pertama blok data
     * adalah sampel acuan 8-bit tak bertanda, kode berikutnya
     * mengubahnya sebesar magnitudo x langkah; langkah beradaptasi
     * (magnitudo 0 mengecilkan, magnitudo terbesar membesarkan).
     * Blok lanjutan (tipe 2) meneruskan keadaan ini.
     */
    private static final class KeadaanVoc {
        int codec = 0, bit = 8;
        int prediktor = 128; // ranah 8-bit tak bertanda 0..255
        int langkah = 1;
        boolean acuanDibaca;
    }

    static MesinDekodePcm.Hasil dekode(byte[] b) throws IOException {
        if (!MesinDekodePcm.teks(b, 0, "Creative Voice File") || b.length < 26)
            throw new IOException("Bukan berkas VOC");
        int kepala = MesinDekodePcm.le16(b, 20);
        List<float[]> potongan = new ArrayList<>();
        int fs = 0, kanal = 1, totalSampel = 0;
        String namaCodec = "PCM";
        KeadaanVoc keadaan = new KeadaanVoc();
        // Keadaan dari blok extended (8) untuk blok data berikut.
        int fsBerikut = 0, kanalBerikut = 1, codecBerikut = -1, bitBerikut = 8;
        int pos = kepala;
        while (pos < b.length) {
            int tipe = b[pos] & 0xFF;
            if (tipe == 0) break;
            if (pos + 4 > b.length) break;
            int len = (b[pos + 1] & 0xFF) | ((b[pos + 2] & 0xFF) << 8)
                    | ((b[pos + 3] & 0xFF) << 16);
            int isi = pos + 4;
            int isiPanjang = Math.min(len, b.length - isi);
            if (isiPanjang < 0) break;
            switch (tipe) {
                case 1: { // data: pembagi laju + codec, atau lanjutan blok 8
                    if (isiPanjang < 2) break;
                    int pembagi = b[isi] & 0xFF;
                    int codec = b[isi + 1] & 0xFF;
                    int fsBlok, kanalBlok, bitBlok;
                    if (codecBerikut >= 0) {
                        fsBlok = fsBerikut; kanalBlok = kanalBerikut;
                        codec = codecBerikut; bitBlok = bitBerikut;
                        codecBerikut = -1;
                    } else {
                        fsBlok = 1000000 / (256 - pembagi);
                        kanalBlok = 1; bitBlok = codec == 4 ? 16 : 8;
                    }
                    keadaan = new KeadaanVoc();
                    keadaan.codec = codec;
                    keadaan.bit = bitBlok;
                    float[] s = bacaBlokVoc(b, isi + 2, isiPanjang - 2,
                            keadaan);
                    if (s != null) {
                        if (fs == 0) { fs = fsBlok; kanal = kanalBlok; }
                        namaCodec = namaCodecVoc(codec);
                        potongan.add(s);
                        totalSampel += s.length;
                    }
                    break;
                }
                case 2: { // lanjutan data, codec+keadaan sama
                    float[] s = bacaBlokVoc(b, isi, isiPanjang, keadaan);
                    if (s != null) { potongan.add(s); totalSampel += s.length; }
                    break;
                }
                case 3: { // hening: panjang u16 + pembagi laju
                    if (isiPanjang < 3) break;
                    int sampelHening = MesinDekodePcm.le16(b, isi) + 1;
                    potongan.add(new float[sampelHening * kanal]);
                    totalSampel += sampelHening * kanal;
                    break;
                }
                case 8: { // extended: pembagi, codec, kanal-1
                    if (isiPanjang < 4) break;
                    int pembagi = MesinDekodePcm.le16(b, isi);
                    codecBerikut = b[isi + 2] & 0xFF;
                    kanalBerikut = (b[isi + 3] & 0xFF) + 1;
                    bitBerikut = codecBerikut == 4 ? 16 : 8;
                    fsBerikut = 256000000 / (65536 - pembagi) / kanalBerikut;
                    break;
                }
                case 9: { // data baru: fs u32, bit, kanal, codec u16
                    if (isiPanjang < 12) break;
                    int fsBlok = MesinDekodePcm.le32(b, isi);
                    int bitBlok = b[isi + 4] & 0xFF;
                    int kanalBlok = b[isi + 5] & 0xFF;
                    int codec = MesinDekodePcm.le16(b, isi + 6);
                    keadaan = new KeadaanVoc();
                    keadaan.codec = codec;
                    keadaan.bit = bitBlok;
                    float[] s = bacaBlokVoc(b, isi + 12, isiPanjang - 12,
                            keadaan);
                    if (s != null) {
                        if (fs == 0) { fs = fsBlok; kanal = kanalBlok; }
                        namaCodec = namaCodecVoc(codec);
                        potongan.add(s);
                        totalSampel += s.length;
                    }
                    break;
                }
                default:
                    break; // penanda/teks/ulang: lewati
            }
            pos = isi + len;
        }
        if (fs <= 0 || totalSampel == 0)
            throw new IOException("VOC tanpa blok data yang bisa didekode");
        float[] antar = new float[totalSampel];
        int tulis = 0;
        for (float[] s : potongan) {
            System.arraycopy(s, 0, antar, tulis, s.length);
            tulis += s.length;
        }
        return MesinDekodePcm.hasilStereo(antar, kanal, fs,
                "VOC " + namaCodec, 0);
    }

    private static String namaCodecVoc(int codec) {
        switch (codec) {
            case 1: return "ADPCM Creative 4-bit";
            case 2: return "ADPCM Creative 2,6-bit";
            case 3: return "ADPCM Creative 2-bit";
            case 4: return "PCM 16-bit";
            case 6: return "A-law";
            case 7: return "mu-law";
            default: return "PCM 8-bit";
        }
    }

    /**
     * Blok data VOC: codec 0 PCM8 tak bertanda, 1/2/3 ADPCM
     * Creative 4/2,6/2-bit, 4 PCM16, 6/7 G.711.
     */
    private static float[] bacaBlokVoc(byte[] b, int mulai, int panjang,
                                       KeadaanVoc k) {
        if (panjang <= 0) return null;
        switch (k.codec) {
            case 0:
                return MesinDekodePcmSampel.bacaPcm(b, mulai, panjang, 1,
                        k.bit == 16 ? 16 : 8, false, k.bit != 16);
            case 4:
                return MesinDekodePcmSampel.bacaPcm(b, mulai, panjang, 1,
                        16, false, false);
            case 6:
                return MesinDekodePcmSampel.bacaG711(b, mulai, panjang, 1, true);
            case 7:
                return MesinDekodePcmSampel.bacaG711(b, mulai, panjang, 1, false);
            case 1: case 2: case 3:
                return dekodeAdpcmCreative(b, mulai, panjang, k);
            default:
                return null;
        }
    }

    /**
     * ADPCM Creative (Sound Blaster DSP), terukur melawan
     * pembanding: prediktor 8-bit, selisih = magnitudo x langkah.
     * - 4-bit: 2 kode/byte (tinggi dulu), langkah awal 1, magnitudo
     *   0 langkah/2 (min 1), magnitudo >=5 langkah x2 (maks 8).
     * - 2,6-bit: 3 kode/byte (bit 7-5, 4-2, lalu 1-0 yang hanya
     *   tanda+magnitudo 1 bit), langkah awal 1, magnitudo 0
     *   langkah/2 (min 1), magnitudo 3 langkah x2 (maks 8).
     * - 2-bit: 4 kode/byte (tinggi dulu), langkah awal 4,
     *   magnitudo 0 langkah/2 (min 4), magnitudo 1 langkah x2
     *   (maks 32).
     */
    private static float[] dekodeAdpcmCreative(byte[] b, int mulai,
                                               int panjang,
                                               KeadaanVoc k) {
        int kodePerByte = k.codec == 1 ? 2 : k.codec == 2 ? 3 : 4;
        if (!k.acuanDibaca) {
            k.prediktor = b[mulai] & 0xFF;
            k.langkah = k.codec == 3 ? 4 : 1;
            k.acuanDibaca = true;
            float acuan = (k.prediktor - 128) / 128f;
            float[] sisa = dekodeAdpcmCreative(b, mulai + 1,
                    panjang - 1, k);
            float[] out = new float[sisa.length + 1];
            out[0] = acuan;
            System.arraycopy(sisa, 0, out, 1, sisa.length);
            return out;
        }
        float[] out = new float[panjang * kodePerByte];
        int tulis = 0;
        for (int i = 0; i < panjang; i++) {
            int by = b[mulai + i] & 0xFF;
            for (int j = 0; j < kodePerByte; j++) {
                int kode, magnitudo, tanda;
                if (k.codec == 1) {
                    kode = j == 0 ? by >> 4 : by & 0xF;
                    magnitudo = kode & 7;
                    tanda = kode & 8;
                } else if (k.codec == 2) {
                    if (j == 0) kode = by >> 5;
                    else if (j == 1) kode = (by >> 2) & 7;
                    else kode = by & 3;
                    magnitudo = j == 2 ? kode & 1 : kode & 3;
                    tanda = j == 2 ? kode & 2 : kode & 4;
                } else {
                    kode = (by >> (6 - 2 * j)) & 3;
                    magnitudo = kode & 1;
                    tanda = kode & 2;
                }
                int selisih = magnitudo * k.langkah;
                k.prediktor += tanda != 0 ? -selisih : selisih;
                k.prediktor = Math.max(0, Math.min(255, k.prediktor));
                if (magnitudo == 0)
                    k.langkah = Math.max(k.codec == 3 ? 4 : 1,
                            k.langkah / 2);
                else if ((k.codec == 1 && magnitudo >= 5)
                        || (k.codec == 2 && magnitudo >= 3)
                        || (k.codec == 3 && magnitudo >= 1))
                    k.langkah = Math.min(k.codec == 3 ? 32 : 8,
                            k.langkah * 2);
                out[tulis++] = (k.prediktor - 128) / 128f;
            }
        }
        return out;
    }

}
