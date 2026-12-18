package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;

/**
 * Uji TAK. Fixture resmi fate-suite luckynight-partial.tak
 * (418.950 frame stereo 44,1 kHz 16-bit, dekorelasi mode
 * 1/3/4/5/6/7, subbingkai LPC orde 4-160) terlalu besar
 * ditanam; di VM dekoder dibuktikan PCM persis lawan
 * ffmpeg dan CRC24 kepala+isi cocok di semua bingkai.
 * Uji tertanam ini memakai enkoder uji sendiri mengikuti
 * aturan format: wadah tBaK + streaminfo + satu bingkai
 * terakhir senyap stereo, dan CRC yang dirusak ditolak.
 */
final class UjiMesinDekodeTak {
    private UjiMesinDekodeTak() {}

    /** Penulis bit LSB-dulu untuk enkoder uji. */
    private static final class PenulisBit {
        final ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        int tampung, bit;
        void tulis(long nilai, int jumlah) {
            for (int i = 0; i < jumlah; i++) {
                tampung |= (int) ((nilai >> i) & 1) << bit;
                if (++bit == 8) {
                    keluar.write(tampung);
                    tampung = 0;
                    bit = 0;
                }
            }
        }
        void sejajar() {
            if (bit > 0) {
                keluar.write(tampung);
                tampung = 0;
                bit = 0;
            }
        }
        byte[] selesai() {
            sejajar();
            return keluar.toByteArray();
        }
    }

    private static void streaminfo(PenulisBit w) {
        w.tulis(2, 6);        // kodek mono/stereo
        w.tulis(0, 4);        // profil
        w.tulis(7, 4);        // bingkai 512 sampel
        w.tulis(16, 35);      // total sampel
        w.tulis(0, 3);        // tipe data PCM
        w.tulis(44100 - 6000, 18);
        w.tulis(16 - 8, 5);
        w.tulis(2 - 1, 4);
        w.tulis(0, 1);        // tanpa bit valid/layout
    }

    private static byte[] denganCrc(byte[] data) {
        int crc = MesinTakBit.crc24(data, 0, data.length);
        byte[] hasil = java.util.Arrays.copyOf(data, data.length + 3);
        hasil[data.length] = (byte) crc;
        hasil[data.length + 1] = (byte) (crc >> 8);
        hasil[data.length + 2] = (byte) (crc >> 16);
        return hasil;
    }

    private static byte[] berkasSenyap() {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.writeBytes("tBaK".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII));
        PenulisBit si = new PenulisBit();
        streaminfo(si);
        byte[] siData = denganCrc(si.selesai());
        o.write(1);
        int ukuran = siData.length;
        o.write(ukuran & 0xFF);
        o.write((ukuran >> 8) & 0xFF);
        o.write((ukuran >> 16) & 0xFF);
        o.writeBytes(siData);
        o.writeBytes(new byte[]{0, 0, 0, 0}); // metadata akhir

        PenulisBit kepala = new PenulisBit();
        kepala.tulis(0xA0FF, 16);
        kepala.tulis(3, 3);   // terakhir + ada info
        kepala.tulis(0, 21);  // nomor bingkai
        kepala.tulis(15, 14); // 16 sampel terakhir
        kepala.tulis(0, 2);
        streaminfo(kepala);
        kepala.tulis(0, 6);
        o.writeBytes(denganCrc(kepala.selesai()));

        PenulisBit isi = new PenulisBit();
        for (int c = 0; c < 2; c++) {
            isi.tulis(0, 1);  // geser sampel 0
            isi.tulis(0, 16); // sampel pertama
            isi.tulis(0, 2);  // mode LPC 0
            isi.tulis(0, 3);  // satu subbingkai
            isi.tulis(0, 1);  // tanpa filter
            isi.tulis(0, 1);  // residu satu mode
            isi.tulis(0, 6);  // mode 0 = senyap
        }
        isi.tulis(0, 1);      // dekorelasi satu bagian
        isi.tulis(0, 3);      // mode dekorelasi 0
        o.writeBytes(denganCrc(isi.selesai()));
        return o.toByteArray();
    }

    static void jalankan() throws Exception {
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(berkasSenyap());
        boolean senyap = h.fs == 44100 && h.kanalAsli == 2
                && h.pcm.length == 32;
        for (float v : h.pcm) senyap &= v == 0;
        UjiMesin.cek(senyap, "TAK senyap stereo CRC cocok ("
                + h.format + ")");
        UjiMesin.cek(MesinFormatAudio.bisaPutar("x.tak")
                        && MesinFormatAudio.bisaEdit("x.tak"),
                "TAK bisa putar/edit");

        byte[] rusak = berkasSenyap();
        rusak[rusak.length - 1] ^= 1;
        String pesan = "";
        try {
            MesinDekodePcm.dekode(rusak);
        } catch (Exception e) {
            pesan = e.getMessage();
        }
        UjiMesin.cek(pesan.contains("CRC"),
                "TAK CRC rusak ditolak jelas: " + pesan);
    }
}
