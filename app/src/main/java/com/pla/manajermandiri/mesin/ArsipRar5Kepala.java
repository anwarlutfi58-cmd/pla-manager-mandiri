package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.zip.CRC32;

/** Kepala RAR5 dan bahan dekripsi berkas terenkripsinya
 *  (termasuk kepala terenkripsi AES-256); dipakai
 *  {@link ArsipRar5}. */
final class ArsipRar5Kepala {
    private ArsipRar5Kepala() {}

    /**
     * Catat bahan dekripsi berkas RAR5 terenkripsi dan periksa
     * sandi dari nilai periksanya sebelum berkas ditulis;
     * sandi wajib ada.
     */
    static void catatEnkripsiRar5(MesinArsipRar7z.Konteks konteks,
            Map<String, MesinEnkripsiRar.KunciRar5> cacheKunci,
            Map<VolumeRar.Entri, MesinArsipRar7z.EnkripsiEntri> enkripsiEntri,
            VolumeRar.Entri entri, String nama, long benderaEnkripsi,
            long hitunganKdf, byte[] salt, byte[] iv, byte[] periksa)
            throws IOException {
        konteks.adaTerenkripsi = true;
        if (konteks.sandi == null)
            throw new MesinArsipRar7z.PerluSandiException("Arsip RAR5 "
                    + "terenkripsi kata sandi (AES-256, "
                    + "berkas \"" + nama + "\"); kata sandi "
                    + "diperlukan untuk membukanya.");
        MesinEnkripsiRar.KunciRar5 kunci = kunciRar5(konteks,
                cacheKunci, salt, (int) hitunganKdf);
        if (periksa != null && !MesinEnkripsiRar
                .cocokPeriksaRar5(kunci, periksa))
            throw new MesinArsipRar7z.SandiSalahException("Kata sandi arsip "
                    + "salah atau arsip RAR5 terenkripsi "
                    + "rusak; arsip belum bisa dibuka.");
        enkripsiEntri.put(entri, new MesinArsipRar7z.EnkripsiEntri(kunci.kunci, iv,
                kunci.kunciHash, (benderaEnkripsi & 0x0002) != 0));
    }

    /** Kunci RAR5 dari cache per salt dan hitungan KDF. */
    static MesinEnkripsiRar.KunciRar5 kunciRar5(MesinArsipRar7z.Konteks konteks,
            Map<String, MesinEnkripsiRar.KunciRar5> cache, byte[] salt,
            int log2Iterasi) throws IOException {
        String id = MesinArsipRar7z.kunciSalt(salt) + "/" + log2Iterasi;
        MesinEnkripsiRar.KunciRar5 kunci = cache.get(id);
        if (kunci == null) {
            kunci = MesinEnkripsiRar.kunciRar5(konteks.sandi, salt,
                    log2Iterasi);
            cache.put(id, kunci);
        }
        return kunci;
    }

    /**
     * Baca isi satu kepala RAR5 (tanpa CRC dan vint ukuran),
     * atau null bila aliran habis tepat di batas kepala.
     * Kepala terenkripsi diawali IV 16 byte, lalu kepala
     * AES-256-CBC dibantali nol ke kelipatan 16; CRC32 kepala
     * (atas vint ukuran + isi kepala) memeriksanya.
     */
    static byte[] bacaKepalaRar5(InputStream in,
            MesinEnkripsiRar.KunciRar5 kunciKepala) throws IOException {
        if (kunciKepala == null) {
            byte[] crcKepala = new byte[4];
            int baca = 0;
            while (baca < 4) {
                int r = in.read(crcKepala, baca, 4 - baca);
                if (r < 0) break;
                baca += r;
            }
            if (baca == 0) return null;
            if (baca < 4)
                throw new IOException("Arsip RAR5 terpotong di kepala.");
            // Ukuran kepala adalah vint; baca byte demi byte.
            long ukuranKepala = 0;
            int geser = 0;
            while (true) {
                int c = in.read();
                if (c < 0)
                    throw new IOException("Arsip RAR5 terpotong di kepala.");
                ukuranKepala |= (long) (c & 0x7F) << geser;
                if ((c & 0x80) == 0) break;
                geser += 7;
                if (geser > 28)
                    throw new IOException("Kepala RAR5 rusak (ukuran).");
            }
            if (ukuranKepala < 2 || ukuranKepala > 16 * 1024 * 1024)
                throw new IOException("Kepala RAR5 rusak (ukuran "
                        + ukuranKepala + ").");
            return MesinArsipRar7z.bacaTepat(in, (int) ukuranKepala);
        }
        byte[] iv = new byte[16];
        int baca = 0;
        while (baca < 16) {
            int r = in.read(iv, baca, 16 - baca);
            if (r < 0) break;
            baca += r;
        }
        if (baca == 0) return null;
        if (baca < 16)
            throw new IOException("Arsip RAR5 terpotong di kepala "
                    + "terenkripsi.");
        byte[] sandiBlok = MesinArsipRar7z.bacaTepat(in, 16);
        byte[] polosBlok = MesinEnkripsiRar.dekripsiBlok(
                kunciKepala.kunci, iv, sandiBlok, 0, 16);
        // Vint ukuran kepala sesudah CRC32 4 byte.
        long ukuranKepala = 0;
        int geser = 0;
        int posVint = 4;
        while (true) {
            if (posVint >= 16 || geser > 28)
                throw new MesinArsipRar7z.SandiSalahException("Kata sandi arsip salah "
                        + "atau arsip RAR5 kepala terenkripsi rusak; "
                        + "arsip belum bisa dibuka.");
            int c = polosBlok[posVint++] & 0xFF;
            ukuranKepala |= (long) (c & 0x7F) << geser;
            if ((c & 0x80) == 0) break;
            geser += 7;
        }
        if (ukuranKepala < 2 || ukuranKepala > 16 * 1024 * 1024)
            throw new MesinArsipRar7z.SandiSalahException("Kata sandi arsip salah atau "
                    + "arsip RAR5 kepala terenkripsi rusak; arsip belum "
                    + "bisa dibuka.");
        int totalPolos = posVint + (int) ukuranKepala;
        int totalSandi = ((totalPolos + 15) / 16) * 16;
        byte[] sandiKepala = new byte[totalSandi];
        System.arraycopy(sandiBlok, 0, sandiKepala, 0, 16);
        if (totalSandi > 16) {
            byte[] sisa = MesinArsipRar7z.bacaTepat(in, totalSandi - 16);
            System.arraycopy(sisa, 0, sandiKepala, 16, sisa.length);
        }
        byte[] polos = MesinEnkripsiRar.dekripsiBlok(kunciKepala.kunci,
                iv, sandiKepala, 0, totalSandi);
        CRC32 crc = new CRC32();
        crc.update(polos, 4, totalPolos - 4);
        if (crc.getValue() != MesinArsipRar7z.u32le(polos, 0))
            throw new MesinArsipRar7z.SandiSalahException("Kata sandi arsip salah atau "
                    + "arsip RAR5 kepala terenkripsi rusak; arsip belum "
                    + "bisa dibuka.");
        byte[] kepala = new byte[(int) ukuranKepala];
        System.arraycopy(polos, posVint, kepala, 0, kepala.length);
        return kepala;
    }
}
