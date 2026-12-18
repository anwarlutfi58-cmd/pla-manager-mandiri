package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;

/**
 * Rute dekode audio gelombang-2: kepala berkas (atau petunjuk
 * ekstensi untuk format tanpa kepala) memilih dekoder sendiri
 * yang tepat. Dipisah dari MesinDekodePcm supaya berkas tetap
 * pendek; MesinDekodePcm.dekode mendelegasikan ke sini.
 */
final class MesinDekodePcmRute {
    private MesinDekodePcmRute() {}

    /**
     * Dekode dengan petunjuk ekstensi nama berkas, untuk format
     * tanpa kepala yang bisa dikenali (GSM mentah, PCM mentah,
     * MOD) dan MQA (kepalanya FLAC). Kepala yang jelas tetap
     * menang atas nama, kecuali ekstensi-petunjuk di atas.
     */
    static MesinDekodePcm.Hasil dekode(byte[] b, String ekstensiNama,
            MesinDekodeOpsi opsi)
            throws IOException {
        if (b == null || b.length < 12)
            throw new IOException("Berkas audio terlalu kecil");
        String ext = MesinFormatAudio.kenaliDariKepala(
                Arrays.copyOf(b, Math.min(b.length, 2048)));
        String nama = ekstensiNama == null ? ""
                : ekstensiNama.toLowerCase(java.util.Locale.US);
        if (nama.equals("mqa") && ext.equals("flac"))
            return MesinFlacDekode.dekode(b, true);
        // ATRAC9 berkepala RIFF dan MSV berkepala sama dengan DVF:
        // petunjuk nama yang membedakannya.
        if (nama.equals("at9") || nama.equals("msv")) ext = nama;
        if (ext.isEmpty()) ext = nama;
        // APE/TTA/WavPack/Shorten/Musepack/TAK: penyalur audio1,
        // termasuk yang kepalanya tertutup tag (ID3) di depan dan
        // format tertutup OptimFROG/LA yang ditolak apa adanya.
        if (MesinDekodeLanjut.punyaDekoder(ext)
                || ext.equals("ofr") || ext.equals("ofs")
                || ext.equals("off") || ext.equals("la"))
            return MesinDekodeLanjut.dekode(ext, b, opsi);
        if (MesinDekodeLanjut.punyaDekoder(nama)
                && (ext.equals("mp3") || ext.isEmpty()))
            return MesinDekodeLanjut.dekode(nama, b, opsi);
        switch (ext) {
            case "wav": case "rf64": return MesinDekodePcm.dekodeWav(b);
            case "w64": return MesinDekodePcmW64.dekodeW64(b);
            case "aiff": return MesinDekodePcmWadah.dekodeAiff(b);
            case "au": return MesinDekodePcmWadah.dekodeAu(b);
            case "caf": return MesinDekodePcmWadah.dekodeCaf(b);
            case "voc": return MesinDekodeVoc.dekode(b);
            case "gsm": return MesinGsm610.dekodeMentah(b);
            case "mmf": return MesinDekodeMmf.dekode(b);
            case "dsf": case "dff": case "dsd":
                return MesinDekodeDsd.dekode(b);
            case "mod": case "xm": case "it": case "s3m":
                return MesinTracker.dekode(b, ext);
            case "pcm": case "raw":
                return MesinDekodeLain.dekodePcmMentah(b);
            case "mqa": return MesinFlacDekode.dekode(b, true);
            case "mp3": case "mp2": case "mp1": case "mpa":
                return MesinDekodeMp3.dekode(b,
                        ext.equals("mpa") ? "MP3" : ext.toUpperCase(
                                java.util.Locale.US));
            case "flac": return MesinFlacDekode.dekode(b, false);
            case "aac": case "adts":
                return MesinAac.dekodeAdts(b, "ADTS");
            case "wma": case "asf":
                return MesinDekodeLain.dekodeAsf(b);
            case "ra": case "ram": case "rm":
                return MesinDekodeLain.dekodeReal(b);
            case "ac3": case "eac3": case "ec3":
                return MesinAc3.dekode(b, 0, b.length, "Berkas");
            case "spx": return MesinDekodeWadahLain.dekodeSpeex(b);
            case "qcp": return MesinDekodeWadahLain.dekodeQcp(b);
            case "evrc": return MesinDekodeWadahLain.dekodeEvrcMentah(b);
            case "vqf": return MesinDekodeWadahLain.dekodeVqf(b);
            case "oma": case "aa3": case "at3":
                return MesinDekodeWadahLain.dekodeOma(b);
            case "at9": return MesinDekodeWadahLain.dekodeAt9(b);
            case "dvf": case "msv":
                return MesinDekodeWadahLain.dekodeDvfMsv(b, ext);
            default:
                // Pindai tanda tangan dekoder sendiri di awal
                // berkas (tag di depan), lalu pesan jujur.
                return MesinDekodeLanjut.dekode(ext, b, opsi);
        }
    }
}
