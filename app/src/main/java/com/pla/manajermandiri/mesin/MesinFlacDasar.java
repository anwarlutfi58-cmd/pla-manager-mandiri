package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/** Bagian dasar MesinFlac: kuantisasi bersama dan penulis bit FLAC/AIFF.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Kelas induk MesinFlac, bukan kelas tersendiri. */
abstract class MesinFlacDasar {

    // ---------- kuantisasi bersama ----------
    // Sama seperti WAV di MesinBerkas: jepit -1..1 lalu
    // round(c * (2^(bit-1)-1)).
    static long kuantisasi(float v, int bit) {
        double c = Math.max(-1, Math.min(1, v));
        double skala = (double) ((1L << (bit - 1)) - 1);
        return Math.round(c * skala);
    }

    static int jumlahFrame(float[] pcmStereo) {
        return (pcmStereo.length + 1) / 2;
    }

    static float sampel(float[] pcmStereo, int indeks) {
        return indeks < pcmStereo.length ? pcmStereo[indeks] : 0f;
    }

    static void periksa(MesinSumberPcm.Sumber s, int fs) {
        if (s == null) throw new IllegalArgumentException("PCM kosong");
        if (fs <= 0) throw new IllegalArgumentException(
                "Laju sampel tidak sah: " + fs);
    }

    static long jumlahFrame(MesinSumberPcm.Sumber s) {
        return s.totalFrame();
    }

    static float sampel(MesinSumberPcm.Sumber s, long indeks) {
        return s.sampel(indeks);
    }

    // ---------- penulis bit (MSB dulu) ----------

    static final class PenulisBit {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        int acc = 0, n = 0; // bit yang belum genap satu byte

        void tulis(long nilai, int bit) {
            for (int i = bit - 1; i >= 0; i--) {
                acc = (acc << 1) | (int) ((nilai >> i) & 1);
                if (++n == 8) { out.write(acc); acc = 0; n = 0; }
            }
        }

        /** Kode unary Rice: q bit nol lalu satu bit satu. */
        void tulisUnary(long q) {
            while (q > 0) {
                if (n == 0 && q >= 8) {
                    long byteNol = q / 8;
                    for (long i = 0; i < byteNol; i++) out.write(0);
                    q -= byteNol * 8;
                } else {
                    tulis(0, 1);
                    q--;
                }
            }
            tulis(1, 1);
        }

        void sejajarkan() {
            if (n > 0) { out.write(acc << (8 - n)); acc = 0; n = 0; }
        }

        /** Byte yang sudah tertulis; hanya sah saat sejajar byte. */
        byte[] sampaiKini() {
            if (n != 0) throw new IllegalStateException("belum sejajar byte");
            return out.toByteArray();
        }

        byte[] selesai() {
            sejajarkan();
            return out.toByteArray();
        }
    }
}
