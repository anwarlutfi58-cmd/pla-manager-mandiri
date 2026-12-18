package com.pla.manajermandiri.mesin;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Pembunyian codec RealMedia (pecahan MesinDekodeReal). */
final class MesinDekodeRealBunyi {
    private MesinDekodeRealBunyi() {}

    static MesinDekodePcm.Hasil bunyikan(MesinDekodeReal.Aliran a,
            List<byte[]> paket) throws IOException {
        switch (a.empat) {
            case "lpcJ": case "14_4": {
                List<byte[]> bingkai = new ArrayList<>();
                for (byte[] pkt : paket)
                    for (int p = 0; p + 20 <= pkt.length; p += 20)
                        bingkai.add(Arrays.copyOfRange(pkt, p,
                                p + 20));
                return MesinReal144.dekode(bingkai, "RealMedia");
            }
            case "atrc": {
                int gabung = 0;
                for (byte[] pkt : paket) gabung += pkt.length;
                byte[] isi = new byte[gabung];
                int q = 0;
                for (byte[] pkt : paket) {
                    System.arraycopy(pkt, 0, isi, q, pkt.length);
                    q += pkt.length;
                }
                int paketUkuran = a.subPaketUkuran > 0
                        ? a.subPaketUkuran : a.ukuranBingkai;
                // Ekstra RM: versi, sampel/bingkai, tunda,
                // mode pengkodean (0x12 joint, 0x2 tunggal);
                // muatannya teracak XOR pola tetap.
                boolean joint = a.ekstra != null
                        && a.ekstra.length >= 10
                        && MesinDekodePcm.be16(a.ekstra, 8) == 0x12;
                return MesinAtrac3.dekode(isi, 0, isi.length,
                        a.kanal, a.fs, paketUkuran, joint, true,
                        "RealMedia ATRAC3");
            }
            case "raac": case "racp": {
                int[] konfig = a.ekstra != null
                        ? MesinAac.bacaKonfigSpesifik(a.ekstra, 0)
                        : null;
                if (konfig == null)
                    throw new IOException("RealMedia AAC tanpa "
                            + "konfigurasi yang dikenal");
                return MesinAac.dekodeUnitMentah(paket, konfig[1],
                        konfig[2], konfig[0], "RealMedia", konfig[3]);
            }
            case "28_8": return MesinReal288.dekode(paket, "RealMedia");
            case "dnet": {
                int gabung = 0;
                for (byte[] pkt : paket) gabung += pkt.length;
                byte[] isi = new byte[gabung];
                int q = 0;
                for (byte[] pkt : paket) {
                    System.arraycopy(pkt, 0, isi, q, pkt.length);
                    q += pkt.length;
                }
                // Muatan dnet di RealMedia tersimpan tertukar
                // per kata 16-bit: 77 0b ... untuk sync 0b 77.
                for (int i = 0; i + 1 < isi.length; i += 2) {
                    byte tmp = isi[i];
                    isi[i] = isi[i + 1];
                    isi[i + 1] = tmp;
                }
                return MesinAc3.dekode(isi, 0, isi.length,
                        "RealMedia");
            }
            case "sipr":
                return MesinSipr.dekode(paket, a.flavor, a.fs);
            case "ralf":
                return MesinRalf.dekode(paket, a.ekstra, a.kanal,
                        a.fs);
            case "cook":
                return MesinCook.dekode(paket, a.kanal, a.fs,
                        a.subPaketUkuran > 0 ? a.subPaketUkuran
                                : a.ukuranBingkai,
                        a.ekstra, "RealMedia");
            default: {
                String rincian = namaCodec(a.empat) + " (" + a.fs
                        + " Hz, " + a.kanal + " kanal, "
                        + paket.size() + " paket)";
                throw new IOException(rincian
                        + " belum punya dekoder sendiri di aplikasi ini");
            }
        }
    }

    static String namaCodec(String empat) {
        switch (empat) {
            case "lpcJ": case "14_4": return "RealAudio 1 (14.4K)";
            case "28_8": return "RealAudio 2 (28.8K)";
            case "cook": return "RealAudio Cook (G2)";
            case "sipr": return "RealAudio SIPR/ACELP";
            case "atrc": return "RealAudio ATRAC3";
            case "ralf": return "RealAudio Lossless (RALF)";
            case "raac": case "racp": return "RealAudio AAC";
            case "dnet": return "RealAudio AC-3";
            default: return "RealAudio " + empat;
        }
    }
}
