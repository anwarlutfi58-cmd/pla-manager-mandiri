package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.Locale;

/**
 * Uji QCELP laju seperempat (fixture susunan sendiri,
 * korelasi 0,997157 lawan ffmpeg) dan MMF TwinVQ
 * (wadah MMF susunan sendiri membungkus bingkai TwinVQ
 * fixture VQF publik; PCM-nya sama persis dengan VQF
 * yang berkorelasi 1,000000 lawan ffmpeg). Sampel
 * enkoder nyata keduanya belum ditemukan publik.
 */
final class UjiDekodeAudio19 extends UjiMesin {
    private UjiDekodeAudio19() {}

    static void jalankan() throws Exception {
        byte[] isi = Base64.getDecoder().decode(
                UjiDekodeAudio19Fixture.QCELP_SEPEREMPAT);
        MesinDekodePcm.Hasil h =
                MesinDekodePcm.dekode(isi, "qcp");
        double rms = rms(h.pcm);
        cek(h.fs == 8000 && h.kanalAsli == 1
                        && h.pcm.length / 2 == 32000
                        && h.format.contains("QCELP")
                        && Math.abs(rms - 0.043973) < 0.00001,
                "QCELP seperempat bunyi (" + h.format
                        + ", frame " + h.pcm.length / 2
                        + ", RMS " + String.format(Locale.US,
                                "%.6f", rms) + ")");
        cek(MesinFormatAudio.bisaPutarIsi("suara.qcp", isi)
                        && MesinFormatAudio.bisaEditIsi(
                                "suara.qcp", isi),
                "gerbang isi QCELP seperempat bisa putar+edit");
        ujiMmfTwinVq();
        ujiAalOrde8();
    }

    /**
     * Paket koreksi AAL susunan sendiri: sinyal pertama
     * prediktor orde-8 berkode refleksi nol, sinyal
     * kedua tanpa prediktor, residu Rice nol semua,
     * jadi koreksinya nol. Hanya membuktikan urutan
     * medan orde-8 terurai; sampel nyata belum ada.
     */
    private static void ujiAalOrde8() throws Exception {
        StringBuilder bit = new StringBuilder();
        bit.append("0").append("10").append("00")
                .append("00"); // cadangan, kanal, coding, dekolerasi
        bit.append("1000"); // mode 8
        bit.append("01111111111"); // refleksi 1023 -> 0
        bit.append("01111111111");
        for (int i = 0; i < 6; i++) bit.append("100000");
        bit.append("01"); // dua partisi
        for (int p = 0; p < 2; p++)
            bit.append("00000").append("11"); // k=0, kuosien 0
        bit.append("0000").append("01"); // mode 0, dua partisi
        for (int p = 0; p < 2; p++)
            bit.append("00000").append("11");
        bit.append("00"); // penanda akhir
        while (bit.length() % 8 != 0) bit.append('0');
        byte[] paket = new byte[bit.length() / 8];
        for (int i = 0; i < bit.length(); i++)
            if (bit.charAt(i) == '1')
                paket[i / 8] |= (byte) (1 << (7 - i % 8));
        int[][] koreksi = MesinAtracAl.uraiKoreksi(paket, 4);
        boolean nol = true;
        for (int[] kanal : koreksi)
            for (int v : kanal) nol &= v == 0;
        cek(nol, "koreksi AAL orde-8 susunan terurai nol");
    }

    private static void ujiMmfTwinVq() throws Exception {
        byte[] vqf = Base64.getDecoder().decode(
                UjiDekodeAudio14Fixture.VQF_MONO);
        int pos = 16, dataMulai = -1;
        while (pos + 8 <= vqf.length) {
            if (MesinDekodePcm.teks(vqf, pos, "DATA")) {
                dataMulai = pos + 4;
                break;
            }
            pos += 8 + (int) MesinDekodePcm.be32u(vqf, pos + 4);
        }
        int panjangData = vqf.length - dataMulai;
        ByteArrayOutputStream mmf = new ByteArrayOutputStream();
        mmf.write(new byte[]{'M', 'M', 'M', 'D'});
        tulisBe32(mmf, 8 + 6 + 8 + panjangData);
        mmf.write(new byte[]{'A', 'T', 'R', 0});
        tulisBe32(mmf, 6 + 8 + panjangData);
        // format, urutan, mono+ TwinVQ (2<<4) + laju
        // 22050 (kode 3), bit dasar, basis waktu.
        mmf.write(new byte[]{0, 0, 0x23, 0, 2, 2});
        mmf.write(new byte[]{'A', 'w', 'a', 1});
        tulisBe32(mmf, panjangData);
        mmf.write(vqf, dataMulai, panjangData);
        byte[] isi = mmf.toByteArray();
        MesinDekodePcm.Hasil h =
                MesinDekodePcm.dekode(isi, "mmf");
        MesinDekodePcm.Hasil v =
                MesinDekodePcm.dekode(vqf, "vqf");
        boolean sama = h.pcm.length == v.pcm.length;
        for (int i = 0; sama && i < h.pcm.length; i++)
            sama = h.pcm[i] == v.pcm[i];
        cek(h.fs == 22050 && h.kanalAsli == 1 && sama
                        && h.format.contains("MMF TwinVQ"),
                "MMF TwinVQ bunyi sama VQF (" + h.format
                        + ", frame " + h.pcm.length / 2 + ")");
        cek(MesinFormatAudio.bisaPutarIsi("nada.mmf", isi)
                        && MesinFormatAudio.bisaEditIsi(
                                "nada.mmf", isi),
                "gerbang isi MMF TwinVQ bisa putar+edit");
    }

    private static void tulisBe32(ByteArrayOutputStream o,
                                  int v) {
        o.write(v >> 24);
        o.write(v >> 16);
        o.write(v >> 8);
        o.write(v);
    }

    private static double rms(float[] pcm) {
        double jumlah = 0;
        for (float v : pcm) jumlah += (double) v * v;
        return Math.sqrt(jumlah / Math.max(1, pcm.length));
    }
}
