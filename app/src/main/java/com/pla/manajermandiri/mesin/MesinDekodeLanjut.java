package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Penyalur dekoder lossless/lossy tulisan sendiri di luar wadah
 * PCM: APE, TTA, WavPack, Shorten, Musepack SV7/SV8, TAK.
 * Dipanggil MesinDekodePcm.dekode untuk kepala yang bukan wadah
 * PCM, supaya pemutar (cache WAV) dan editor sama-sama bisa
 * memuatnya menjadi PCM.
 *
 * Format yang dikenali tetapi dekodernya belum ada disebut apa
 * adanya di pesan galatnya, termasuk yang ber-DRM dan yang
 * formatnya tertutup tanpa spesifikasi aliran (OptimFROG,
 * LA). Kepala OptimFROG dibaca untuk laporan
 * laju/kanal/tipe, tetapi aliran COMP-nya tidak terdokumentasi.
 */
final class MesinDekodeLanjut {
    private MesinDekodeLanjut() {}

    static boolean punyaDekoder(String ext) {
        return ext.equals("tta") || ext.equals("wv")
                || ext.equals("shn") || ext.equals("ape")
                || ext.equals("mac") || ext.equals("tak")
                || ext.equals("mpc")
                || ext.equals("mp+") || ext.equals("mpp");
    }

    static MesinDekodePcm.Hasil dekode(String ext, byte[] b,
            MesinDekodeOpsi opsi)
            throws IOException {
        switch (ext) {
            case "tta":
                return MesinDekodeTta.dekode(b, cari(b, "TTA1", true), opsi);
            case "wv":
                return MesinDekodeWavpack.dekode(b, cari(b, "wvpk", false), opsi);
            case "shn":
                return MesinDekodeShorten.dekode(b, cari(b, "ajkg", false));
            case "ape": case "mac":
                return MesinDekodeApe.dekode(b, cariApe(b));
            case "mpc": case "mp+": case "mpp":
                return MesinDekodeMpc.dekode(b, cariMpc(b));
            case "tak":
                return MesinDekodeTak.dekode(b, cariDiam(b, "tBaK"));
            case "ofr": case "ofs": case "off":
                throw new IOException(pesanOptimFrog(ext, b));
            default:
                break;
        }
        // Kepala tidak dikenal: mungkin ada tag di depan. Pindai
        // tanda tangan dekoder sendiri di awal berkas.
        int p;
        if ((p = cariDiam(b, "TTA1")) >= 0)
            return MesinDekodeTta.dekode(b, p, opsi);
        if ((p = cariDiam(b, "wvpk")) >= 0)
            return MesinDekodeWavpack.dekode(b, p, opsi);
        if ((p = cariDiam(b, "ajkg")) >= 0)
            return MesinDekodeShorten.dekode(b, p);
        if ((p = cariDiam(b, "MAC ")) >= 0
                || (p = cariDiam(b, "MACF")) >= 0)
            return MesinDekodeApe.dekode(b, p);
        if ((p = cariDiam(b, "MP+")) >= 0
                || (p = cariDiam(b, "MPCK")) >= 0)
            return MesinDekodeMpc.dekode(b, p);
        if ((p = cariDiam(b, "tBaK")) >= 0)
            return MesinDekodeTak.dekode(b, p);
        throw new IOException(pesanBelum(ext));
    }

    /** Pesan jujur untuk format dikenali yang belum ada dekodernya. */
    static String pesanBelum(String ext) {
        switch (ext) {
            case "mpc": case "mp+": case "mpp":
                return "Musepack dikenali, tetapi versi alirannya "
                        + "belum bisa didekode sendiri di aplikasi "
                        + "ini (SV7/SV8 sudah bisa)";
            case "tak":
                return "TAK dikenali, tetapi varian alirannya "
                        + "belum bisa didekode sendiri di aplikasi "
                        + "ini (mono/stereo/multikanal PCM sudah bisa)";
            case "ofr": case "ofs": case "off":
                return "OptimFROG dikenali, tetapi aliran COMP-nya "
                        + "tertutup tanpa spesifikasi resmi dan "
                        + "dekodernya belum ada di aplikasi ini";
            case "la":
                return "LA (Lossless Audio) dikenali, tetapi "
                        + "formatnya tertutup tanpa spesifikasi "
                        + "resmi dan dekodernya belum ada di "
                        + "aplikasi ini";
            case "m4p": case "aa": case "aax": case "aaxc":
                return "Berkas ini ber-DRM, jadi memang tidak boleh "
                        + "dibuka aplikasi lain";
            default:
                return "Format " + (ext.isEmpty() ? "tidak dikenal" : ext)
                        + " tidak punya dekoder sendiri";
        }
    }

    /**
     * Kepala OptimFROG menurut format.txt resmi: blok utama
     * 'OFR '/'OFRX', ukuran, total sampel 6 byte, tipe sampel,
     * konfigurasi kanal, laju, ID enkoder, kompresi. Aliran
     * COMP sesudahnya tidak terdokumentasi, jadi hanya
     * dilaporkan, tidak diklaim bisa dibuka.
     */
    private static String pesanOptimFrog(String ext, byte[] b) {
        String jenis = ext.equals("ofs")
                ? "OptimFROG DualStream (.ofs, lossy + koreksi "
                        + ".ofc terpisah)"
                : ext.equals("off")
                        ? "OptimFROG float (.off)"
                        : "OptimFROG (.ofr)";
        int p = cariDiam(b, "OFRX");
        if (p < 0) p = cariDiam(b, "OFR ");
        if (p < 0 || p + 8 + 15 > b.length)
            return jenis + " dikenali, tetapi kepala blok "
                    + "utamanya tidak terbaca dan aliran COMP-nya "
                    + "tertutup tanpa spesifikasi resmi";
        int isi = p + 8;
        long total = 0;
        for (int i = 5; i >= 0; i--)
            total = (total << 8) | (b[isi + i] & 0xFFL);
        String[] tipe = {"uint8", "sint8", "uint16", "sint16",
                "uint24", "sint24", "uint32", "sint32",
                "float32", "float32/16", "float32/24"};
        int t = b[isi + 6] & 0xFF;
        int kanalCfg = b[isi + 7] & 0xFF;
        long fs = MesinDekodePcm.le32u(b, isi + 8);
        int enkoder = MesinDekodePcm.le16(b, isi + 12);
        int versiEnkoder = (enkoder >> 4) + 4500;
        return jenis + " dikenali: " + total + " sampel, "
                + (t < tipe.length ? tipe[t] : "tipe " + t) + ", "
                + (kanalCfg == 0 ? "mono"
                        : kanalCfg == 1 ? "stereo"
                                : "konfigurasi kanal " + kanalCfg)
                + ", " + fs + " Hz, enkoder "
                + (versiEnkoder / 1000) + "."
                + String.format("%03d", versiEnkoder % 1000)
                + "; tetapi aliran COMP-nya tertutup tanpa "
                + "spesifikasi resmi, jadi belum bisa dibuka "
                + "di aplikasi ini";
    }

    private static int cariMpc(byte[] b) throws IOException {
        int p = cariDiam(b, "MP+");
        if (p < 0) p = cariDiam(b, "MPCK");
        if (p < 0)
            throw new IOException("Tanda MP+/MPCK tidak ditemukan "
                    + "di berkas");
        return p;
    }

    private static int cariApe(byte[] b) throws IOException {
        int p = cariDiam(b, "MAC ");
        if (p < 0) p = cariDiam(b, "MACF");
        if (p < 0)
            throw new IOException("Tanda MAC tidak ditemukan di berkas");
        return p;
    }

    private static int cari(byte[] b, String tanda, boolean id3)
            throws IOException {
        int p = cariDiam(b, tanda);
        if (p < 0)
            throw new IOException("Tanda " + tanda.trim()
                    + " tidak ditemukan di berkas");
        // TTA ber-ID3: dekodernya sendiri yang melewati tagnya,
        // jadi kembalikan awal berkas bila tagnya di depan.
        if (id3 && MesinDekodePcm.teks(b, 0, "ID3")) return 0;
        return p;
    }

    /** Cari tanda tangan di 1 MiB pertama; -1 bila tidak ada. */
    private static int cariDiam(byte[] b, String tanda) {
        int batas = Math.min(b.length, 1 << 20);
        luar:
        for (int i = 0; i + tanda.length() <= batas; i++) {
            for (int j = 0; j < tanda.length(); j++)
                if (b[i + j] != (byte) tanda.charAt(j)) continue luar;
            return i;
        }
        return -1;
    }
}
