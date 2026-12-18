package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.CRC32;

/** Kepala blok dan nama berkas RAR4 (termasuk kepala
 *  terenkripsi AES-128 dan nama unicode RAR); dipakai
 *  {@link ArsipRar4}. */
final class ArsipRar4Kepala {
    private ArsipRar4Kepala() {}

    /**
     * Baca satu kepala blok RAR4 utuh, atau null bila aliran
     * habis tepat di batas blok. Kepala terenkripsi diawali
     * salt 8 byte, lalu kepala AES-128-CBC dibantali nol ke
     * kelipatan 16; ukuran kepala terbaca dari blok pertama
     * hasil dekripsi dan HEAD_CRC memeriksanya (sandi salah
     * ketahuan di sini).
     */
    static byte[] bacaKepalaRar4(InputStream in,
            boolean terenkripsi, MesinArsipRar7z.Konteks konteks,
            Map<String, MesinEnkripsiRar.KunciRar4> cacheKunci)
            throws IOException {
        if (!terenkripsi) {
            byte[] dasar = new byte[7];
            int baca = 0;
            while (baca < 7) {
                int r = in.read(dasar, baca, 7 - baca);
                if (r < 0) break;
                baca += r;
            }
            if (baca == 0) return null; // habis tanpa blok akhir
            if (baca < 7)
                throw new IOException("Arsip RAR4 terpotong di kepala blok.");
            int ukuranKepala = MesinArsipRar7z.u16le(dasar, 5);
            if (ukuranKepala < 7)
                throw new IOException("Kepala blok RAR4 rusak (ukuran "
                        + ukuranKepala + ").");
            byte[] kepala = new byte[ukuranKepala];
            System.arraycopy(dasar, 0, kepala, 0, 7);
            byte[] sisa = MesinArsipRar7z.bacaTepat(in, ukuranKepala - 7);
            System.arraycopy(sisa, 0, kepala, 7, sisa.length);
            return kepala;
        }
        byte[] salt = new byte[8];
        int baca = 0;
        while (baca < 8) {
            int r = in.read(salt, baca, 8 - baca);
            if (r < 0) break;
            baca += r;
        }
        if (baca == 0) return null; // habis tanpa blok akhir
        if (baca < 8)
            throw new IOException("Arsip RAR4 terpotong di kepala "
                    + "terenkripsi.");
        MesinEnkripsiRar.KunciRar4 kunci = ArsipRar4.kunciRar4(konteks, cacheKunci,
                salt);
        byte[] sandiBlok = MesinArsipRar7z.bacaTepat(in, 16);
        byte[] polosBlok = MesinEnkripsiRar.dekripsiBlok(kunci.kunci,
                kunci.iv, sandiBlok, 0, 16);
        int ukuranKepala = MesinArsipRar7z.u16le(polosBlok, 5);
        if (ukuranKepala < 7)
            throw new MesinArsipRar7z.SandiSalahException("Kata sandi arsip salah atau "
                    + "arsip RAR4 kepala terenkripsi rusak; arsip belum "
                    + "bisa dibuka.");
        int totalSandi = ((ukuranKepala + 15) / 16) * 16;
        byte[] sandiKepala = new byte[totalSandi];
        System.arraycopy(sandiBlok, 0, sandiKepala, 0, 16);
        if (totalSandi > 16) {
            byte[] sisa = MesinArsipRar7z.bacaTepat(in, totalSandi - 16);
            System.arraycopy(sisa, 0, sandiKepala, 16, sisa.length);
        }
        byte[] polos = MesinEnkripsiRar.dekripsiBlok(kunci.kunci,
                kunci.iv, sandiKepala, 0, totalSandi);
        CRC32 crc = new CRC32();
        crc.update(polos, 2, ukuranKepala - 2);
        if ((crc.getValue() & 0xFFFF) != MesinArsipRar7z.u16le(polos, 0))
            throw new MesinArsipRar7z.SandiSalahException("Kata sandi arsip salah atau "
                    + "arsip RAR4 kepala terenkripsi rusak; arsip belum "
                    + "bisa dibuka.");
        byte[] kepala = new byte[ukuranKepala];
        System.arraycopy(polos, 0, kepala, 0, ukuranKepala);
        return kepala;
    }

    /**
     * Nama berkas RAR4. Tanpa bendera unicode nama dibaca apa adanya
     * (UTF-8, jatuh ke Latin-1 bila tidak sah). Dengan bendera unicode
     * nama berisi bagian ASCII, byte 0, lalu sandi unicode RAR:
     * byte tinggi bersama diikuti kelompok bendera 2 bit per huruf
     * (0 = byte rendah saja, 1 = byte rendah + byte tinggi bersama,
     * 2 = dua byte penuh, 3 = salin rentang dari bagian ASCII).
     */
    static String namaRar4(byte[] mentah, boolean unicode) {
        int nol = -1;
        for (int i = 0; i < mentah.length; i++)
            if (mentah[i] == 0) { nol = i; break; }
        if (!unicode || nol < 0) {
            int panjang = nol < 0 ? mentah.length : nol;
            return teksLonggar(mentah, 0, panjang);
        }
        if (nol + 1 >= mentah.length)
            return teksLonggar(mentah, 0, nol);
        int byteTinggi = mentah[nol + 1] & 0xFF;
        StringBuilder sb = new StringBuilder();
        int posSandi = nol + 2;
        int posAscii = 0;
        int bendera = 0;
        int bitBendera = 0;
        while (posSandi < mentah.length) {
            if (bitBendera == 0) {
                bendera = mentah[posSandi++] & 0xFF;
                bitBendera = 8;
            }
            bitBendera -= 2;
            int cara = (bendera >> bitBendera) & 3;
            if (cara == 0) {
                if (posSandi >= mentah.length) break;
                sb.append((char) (mentah[posSandi++] & 0xFF));
                posAscii++;
            } else if (cara == 1) {
                if (posSandi >= mentah.length) break;
                sb.append((char) ((mentah[posSandi++] & 0xFF)
                        | (byteTinggi << 8)));
                posAscii++;
            } else if (cara == 2) {
                if (posSandi + 1 >= mentah.length) break;
                sb.append((char) ((mentah[posSandi] & 0xFF)
                        | ((mentah[posSandi + 1] & 0xFF) << 8)));
                posSandi += 2;
                posAscii++;
            } else {
                if (posSandi >= mentah.length) break;
                int rentang = mentah[posSandi++] & 0xFF;
                for (int i = 0; i < rentang; i++) {
                    int c = posAscii < nol ? mentah[posAscii] & 0xFF : '?';
                    sb.append((char) (c | (byteTinggi << 8)));
                    posAscii++;
                }
            }
        }
        return sb.toString();
    }

    static String teksLonggar(byte[] b, int off, int panjang) {
        String s = new String(b, off, panjang, StandardCharsets.UTF_8);
        if (s.indexOf('\uFFFD') >= 0)
            s = new String(b, off, panjang, StandardCharsets.ISO_8859_1);
        return s;
    }
}
