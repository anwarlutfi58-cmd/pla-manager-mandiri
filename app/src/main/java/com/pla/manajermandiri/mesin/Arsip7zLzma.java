package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Penyandi LZMA dan LZMA2 7z di atas {@link DekoderLzma};
 *  dipakai {@link Arsip7zDekode}. */
final class Arsip7zLzma {
    private Arsip7zLzma() {}

    /** Penyandi LZMA 7z: sifat 5 byte (lc/lp/pb + ukuran kamus LE). */
    static void dekodeLzma7z(InputStream masuk, long ukuranPaket,
            long ukuranBongkar, byte[] sifat, OutputStream keluar)
            throws IOException {
        if (sifat == null || sifat.length != 5)
            throw new IOException("Arsip 7z rusak (sifat LZMA).");
        int b = sifat[0] & 0xFF;
        if (b >= 9 * 5 * 5)
            throw new IOException("Sifat LZMA 7z tidak sah (" + b + ").");
        int lc = b % 9;
        int sisa = b / 9;
        int lp = sisa % 5;
        int pb = sisa / 5;
        DekoderLzma dekoder = new DekoderLzma();
        dekoder.aturSifat(lc, lp, pb);
        dekoder.aturKamus(MesinArsipRar7z.u32le(sifat, 1));
        dekoder.aturUlangKamus();
        dekoder.aturUlangKeadaan();
        dekoder.aturUlangProbabilitas();
        dekoder.mulaiAliran(masuk, keluar);
        long hasil = dekoder.dekode(ukuranBongkar);
        if (hasil != ukuranBongkar)
            throw new IOException("Aliran LZMA 7z berhenti di " + hasil
                    + " dari " + ukuranBongkar + " byte.");
    }

    /** Penyandi LZMA2 7z: sifat 1 byte ukuran kamus, aliran berpotongan. */
    static void dekodeLzma2(AliranTerbatas masuk, long ukuranPaket,
            long ukuranBongkar, byte[] sifat, OutputStream keluar)
            throws IOException {
        if (sifat == null || sifat.length != 1)
            throw new IOException("Arsip 7z rusak (sifat LZMA2).");
        int b = sifat[0] & 0xFF;
        long ukuranKamus;
        if (b == 40) ukuranKamus = 0xFFFFFFFFL;
        else if (b > 40)
            throw new IOException("Sifat LZMA2 7z tidak sah (" + b + ").");
        else ukuranKamus = (2L | (b & 1)) << (b / 2 + 11);
        DekoderLzma dekoder = new DekoderLzma();
        dekoder.aturKamus(ukuranKamus);
        boolean sifatSiap = false;
        boolean kamusSiap = false;
        long dihasilkan = 0;
        while (true) {
            if (masuk.sisa <= 0) break;
            int kontrol = masuk.read();
            if (kontrol < 0) break;
            if (kontrol == 0x00) break; // penanda akhir LZMA2
            if (kontrol == 0x01 || kontrol == 0x02) {
                // Potongan tak terkompresi.
                int ukuran = (bacaWajib(masuk) << 8) + bacaWajib(masuk) + 1;
                if (kontrol == 0x01) {
                    dekoder.aturUlangKamus();
                    kamusSiap = true;
                }
                if (!kamusSiap)
                    throw new IOException("Aliran LZMA2 rusak (potongan "
                            + "pertama tanpa atur ulang kamus).");
                byte[] buf = new byte[Math.min(ukuran, 65536)];
                int sisa = ukuran;
                // Keluaran dekoder harus menunjuk aliran akhir juga
                // untuk potongan mentah.
                dekoder.keluar = keluar;
                while (sisa > 0) {
                    int r = masuk.read(buf, 0, Math.min(buf.length, sisa));
                    if (r < 0)
                        throw new IOException("Aliran LZMA2 terpotong.");
                    dekoder.tulisMentah(buf, 0, r);
                    sisa -= r;
                }
                dekoder.siram();
                dihasilkan += ukuran;
                continue;
            }
            if (kontrol < 0x80)
                throw new IOException("Aliran LZMA2 rusak (byte kontrol 0x"
                        + MesinArsipRar7z.hex((byte) kontrol) + ").");
            // Potongan LZMA.
            int ukuranBongkarPotongan = ((kontrol & 0x1F) << 16)
                    + (bacaWajib(masuk) << 8) + bacaWajib(masuk) + 1;
            int ukuranPaketPotongan = (bacaWajib(masuk) << 8)
                    + bacaWajib(masuk) + 1;
            int aturUlang = (kontrol >> 5) & 0x3;
            if (aturUlang >= 2) {
                int sifatPotongan = bacaWajib(masuk);
                if (sifatPotongan >= 225)
                    throw new IOException("Sifat potongan LZMA2 tidak sah ("
                            + sifatPotongan + ").");
                int lc = sifatPotongan % 9;
                int sisaSifat = sifatPotongan / 9;
                dekoder.aturSifat(lc, sisaSifat % 5, sisaSifat / 5);
                sifatSiap = true;
            }
            if (!sifatSiap)
                throw new IOException("Aliran LZMA2 rusak (potongan LZMA "
                        + "pertama tanpa sifat).");
            if (aturUlang == 3) {
                dekoder.aturUlangKamus();
                kamusSiap = true;
            }
            if (!kamusSiap)
                throw new IOException("Aliran LZMA2 rusak (potongan "
                        + "pertama tanpa atur ulang kamus).");
            if (aturUlang >= 1) {
                dekoder.aturUlangKeadaan();
                dekoder.aturUlangProbabilitas();
            }
            if (ukuranPaketPotongan > masuk.sisa)
                throw new IOException("Aliran LZMA2 terpotong (potongan).");
            AliranTerbatas potongan =
                    new AliranTerbatas(masuk, ukuranPaketPotongan);
            dekoder.mulaiAliran(potongan, keluar);
            long hasil = dekoder.dekode(ukuranBongkarPotongan);
            if (hasil != ukuranBongkarPotongan)
                throw new IOException("Potongan LZMA2 berhenti di " + hasil
                        + " dari " + ukuranBongkarPotongan + " byte.");
            // Buang sisa byte potongan yang tidak terpakai decoder
            // dengan membaca (aliran AES tidak bisa dilompati).
            potongan.buangSisa();
            dihasilkan += hasil;
        }
        if (dihasilkan != ukuranBongkar)
            throw new IOException("Aliran LZMA2 menghasilkan " + dihasilkan
                    + " dari " + ukuranBongkar + " byte.");
    }

    static int bacaWajib(InputStream in) throws IOException {
        int b = in.read();
        if (b < 0) throw new IOException("Aliran terpotong.");
        return b;
    }
}
