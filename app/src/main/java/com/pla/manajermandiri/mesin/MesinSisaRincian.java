package com.pla.manajermandiri.mesin;

/**
 * Pengurai rincian codec sisa tulisan sendiri: WMA
 * Pro/Lossless/Voice, SIPR/RALF, QCP QCELP/EVRC/SMV,
 * EVRC mentah, dan VQF TwinVQ. Kelas ini membaca kepala,
 * chunk, dan ukuran bingkai supaya berkas dikenali persis
 * (codec, laju, kanal, bitrate, jumlah bingkai) walaupun
 * dekoder bunyinya belum ada di aplikasi ini; penolakan
 * tetap jujur dan menyebut rincian hasil urai, bukan
 * bunyi asal. Tabel codebook codec bicara/VQ itu besar
 * dan sebagian tertutup, jadi tidak dikarang di sini.
 */
final class MesinSisaRincian {
    private MesinSisaRincian() {}

    /** Rincian WMA Pro/Lossless/Voice dari WAVEFORMATEX. */
    static String rincianWma(int tag, int kanal, int fs,
            int bytePerDetik, int blockAlign, byte[] ekstra) {
        String nama = MesinDekodeLain.namaTagWav(tag);
        StringBuilder sb = new StringBuilder(nama);
        if (fs > 0) sb.append(", ").append(fs).append(" Hz");
        if (kanal > 0) sb.append(", ").append(kanal).append(" kanal");
        if (bytePerDetik > 0)
            sb.append(", ").append(bytePerDetik * 8 / 1000)
                    .append(" kbps");
        if (blockAlign > 0)
            sb.append(", blok ").append(blockAlign).append(" byte");
        if (ekstra != null && ekstra.length > 0) {
            sb.append(", data tambahan ").append(ekstra.length)
                    .append(" byte (");
            int n = Math.min(ekstra.length, 8);
            for (int i = 0; i < n; i++) {
                if (i > 0) sb.append(' ');
                sb.append(String.format("%02x", ekstra[i] & 0xFF));
            }
            if (ekstra.length > n) sb.append(" ...");
            sb.append(')');
        }
        return sb.toString();
    }

    /** Ukuran bingkai SIPR per flavor (byte, 8 kHz bicara). */
    static int ukuranBingkaiSipr(int flavor) {
        int[] ukuran = {29, 19, 37, 20};
        return flavor >= 0 && flavor < ukuran.length
                ? ukuran[flavor] : 0;
    }

    /** Rincian SIPR/ACELP.NET dari aliran RealMedia. */
    static String rincianSipr(int flavor, int fs, int kanal,
            int paket) {
        int ukuran = ukuranBingkaiSipr(flavor);
        return "RealAudio SIPR/ACELP.NET flavor " + flavor
                + (ukuran > 0 ? ", bingkai " + ukuran + " byte" : "")
                + ", " + fs + " Hz, " + kanal + " kanal, "
                + paket + " paket";
    }

    /**
     * Rincian RALF dari kepala LSD:: versi u16 di +4, kanal
     * u16 di +6, bit per sampel u16 di +8, laju u32 di +12
     * (big-endian, seperti yang sudah dibaca pengurai Real).
     */
    static String rincianRalf(byte[] ekstra, int fs, int kanal,
            int paket) {
        StringBuilder sb = new StringBuilder(
                "RealAudio Lossless (RALF)");
        if (ekstra != null && ekstra.length >= 16
                && MesinDekodePcm.teks(ekstra, 0, "LSD:")) {
            sb.append(" versi ")
                    .append(MesinDekodePcm.be16(ekstra, 4))
                    .append(", ").append(
                            MesinDekodePcm.be16(ekstra, 8))
                    .append(" bit");
        }
        sb.append(", ").append(fs).append(" Hz, ").append(kanal)
                .append(" kanal, ").append(paket).append(" paket");
        return sb.toString();
    }

    /**
     * Inventaris chunk QCP (RIFF): fmt/data/vrat/offs dan
     * ukuran data; perkiraan bingkai dari ukuran paket
     * laju penuh codec (QCELP 35, EVRC 23 byte per 20 ms).
     */
    static String rincianQcp(byte[] b, String codec) {
        long dataByte = 0;
        StringBuilder chunk = new StringBuilder();
        int pos = 12;
        while (pos + 8 <= b.length) {
            String id = MesinDekodePcm.ascii(b, pos, 4);
            long len = MesinDekodePcm.le32u(b, pos + 4);
            if (!id.matches("[A-Za-z0-9 ]{4}")
                    || pos + 8 + len > b.length + 8) break;
            if (chunk.length() > 0) chunk.append('/');
            chunk.append(id.trim()).append(' ').append(len);
            if (id.equals("data")) dataByte = len;
            pos += 8 + (int) len + ((int) len & 1);
        }
        StringBuilder sb = new StringBuilder("QCP berisi ")
                .append(codec).append(" 8000 Hz mono");
        if (chunk.length() > 0)
            sb.append(", chunk ").append(chunk);
        int paketPenuh = codec.startsWith("QCELP") ? 35
                : codec.equals("EVRC") ? 23 : 0;
        if (dataByte > 0 && paketPenuh > 0)
            sb.append(", sekitar ").append(dataByte / paketPenuh)
                    .append(" bingkai 20 ms");
        return sb.toString();
    }

    /**
     * EVRC mentah: tiap bingkai diawali byte laju 1-4
     * (1/8, 1/4, 1/2, penuh) diikuti muatan 2/5/10/22
     * byte. Menghitung bingkai bila pindaian pas sampai
     * akhir; bila tidak pas, menyebut ukuran berkas saja.
     */
    static String rincianEvrcMentah(byte[] b) {
        int[] muatan = {0, 2, 5, 10, 22};
        int pos = 0;
        int bingkai = 0;
        int[] hitungLaju = new int[5];
        while (pos < b.length) {
            int laju = b[pos] & 0xFF;
            if (laju < 1 || laju > 4) break;
            if (pos + 1 + muatan[laju] > b.length) break;
            hitungLaju[laju]++;
            bingkai++;
            pos += 1 + muatan[laju];
        }
        if (bingkai > 0 && pos == b.length)
            return "EVRC mentah 8000 Hz mono, " + bingkai
                    + " bingkai 20 ms (laju penuh "
                    + hitungLaju[4] + ", setengah " + hitungLaju[3]
                    + ", seperempat " + hitungLaju[2]
                    + ", seperdelapan " + hitungLaju[1] + ")";
        return "EVRC mentah 8000 Hz mono, " + b.length + " byte";
    }

    /**
     * Inventaris chunk VQF TwinVQ (TWIN/COMM/DATA dan
     * kawan-kawannya, ukuran big-endian) untuk rincian.
     */
    static String rincianChunkVqf(byte[] b) {
        StringBuilder sb = new StringBuilder();
        int pos = 0;
        // Chunk VQF: nama 4 huruf + ukuran BE32; kepala
        // berkas diawali TWIN. Pindai berurutan dari awal,
        // berhenti pada chunk yang tidak masuk akal.
        while (pos + 8 <= b.length && sb.length() < 120) {
            String id = MesinDekodePcm.ascii(b, pos, 4);
            if (!id.matches("[A-Z0-9 ]{4}")) break;
            long len = MesinDekodePcm.be32u(b, pos + 4);
            if (len < 0 || pos + 8 + len > b.length + 8) break;
            if (sb.length() > 0) sb.append('/');
            sb.append(id.trim()).append(' ').append(len);
            pos += 8 + (int) len;
            if (id.equals("DATA")) break;
        }
        return sb.toString();
    }
}
