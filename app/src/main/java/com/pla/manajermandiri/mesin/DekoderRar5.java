package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Dekoder data terkompresi RAR5 metode 1-5, ditulis dari nol dari
 * spesifikasi format: LZSS jendela geser, empat tabel Huffman,
 * cache empat jarak, dan saringan delta/E8/E8E9/ARM.
 *
 * Satu contoh dipakai untuk satu arsip. Keadaan kamus, tabel, dan
 * cache jarak bertahan antarberkas solid; berkas tidak solid atau
 * berkas pertama mengatur ulang keadaan itu. Metode 0 (tersimpan)
 * juga diterima di sini supaya byte tersimpan di tengah aliran
 * solid tetap masuk kamus untuk berkas solid berikutnya.
 */
public final class DekoderRar5 {

    private final JendelaRar5 jendela = new JendelaRar5();
    private final SaringanRar5 saringan = new SaringanRar5();
    private final long[] jarakLama = new long[4];
    private int panjangTerakhir;
    private boolean sudahAdaBerkas;

    private TabelHuffmanRar5 tabelUtama;
    private TabelHuffmanRar5 tabelJarak;
    private TabelHuffmanRar5 tabelJarakRendah;
    private TabelHuffmanRar5 tabelPanjangUlang;

    public DekoderRar5() {
    }

    /**
     * Mendekode satu berkas.
     *
     * @param masuk aliran arsip, tepat di awal data paket berkas ini
     * @param ukuranPaket jumlah byte data paket berkas ini
     * @param ukuranAsli jumlah byte hasil dekode
     * @param infoKompresi vint info kompresi kepala berkas RAR5
     * @param solid true bila berkas ini melanjutkan kamus berkas sebelumnya
     * @param keluar tujuan byte hasil, sudah sesudah saringan
     */
    public void dekode(InputStream masuk, long ukuranPaket, long ukuranAsli,
                       long infoKompresi, boolean solid, OutputStream keluar)
            throws IOException {
        if (masuk == null || keluar == null) {
            throw new IOException("Aliran RAR5 tidak boleh kosong");
        }
        if (ukuranPaket < 0 || ukuranAsli < -1) {
            throw new IOException("Data RAR5 rusak: ukuran berkas negatif");
        }
        int versi = (int) (infoKompresi & 0x3F);
        int metode = (int) ((infoKompresi >>> 7) & 0x7);
        int kodeKamus = (int) ((infoKompresi >>> 10) & 0x1F);
        if (versi > 1) {
            throw new IOException("Versi algoritma RAR tidak dikenal: " + versi);
        }
        if (metode > 5) {
            throw new IOException("Data RAR5 rusak: metode kompresi tidak sah");
        }
        long kamus = ukuranKamus(versi, kodeKamus, infoKompresi);
        if (!solid || !sudahAdaBerkas) {
            jendela.aturUlang(kamus);
            jarakLama[0] = jarakLama[1] = jarakLama[2] = jarakLama[3] = 0;
            panjangTerakhir = 0;
            tabelUtama = tabelJarak = tabelJarakRendah = tabelPanjangUlang = null;
        } else {
            jendela.aturKamus(kamus);
        }
        sudahAdaBerkas = true;
        saringan.mulaiBerkas(ukuranAsli);
        if (metode == 0) {
            // Tersimpan ukuran tak diketahui: hasil = data paket.
            dekodeTersimpan(masuk, ukuranPaket,
                    ukuranAsli < 0 ? ukuranPaket : ukuranAsli, keluar);
        } else {
            dekodeTerkompresi(masuk, ukuranPaket, ukuranAsli, keluar);
        }
        saringan.selesai(keluar);
    }

    private long ukuranKamus(int versi, int kodeKamus, long infoKompresi)
            throws IOException {
        if (versi == 0 && kodeKamus > 15) {
            throw new IOException("Data RAR5 rusak: kode kamus terlalu besar");
        }
        if (kodeKamus > 23) {
            throw new IOException("Data RAR5 rusak: kode kamus terlalu besar");
        }
        long kamus = 128L * 1024L << kodeKamus;
        if (versi == 1) {
            int pecahan = (int) ((infoKompresi >>> 15) & 0x1F);
            kamus += (kamus / 32) * pecahan;
        }
        return kamus;
    }

    private void dekodeTersimpan(InputStream masuk, long ukuranPaket,
                                 long ukuranAsli, OutputStream keluar)
            throws IOException {
        if (ukuranPaket != ukuranAsli) {
            throw new IOException("Data RAR5 rusak: ukuran tersimpan tidak sama dengan ukuran asli");
        }
        byte[] buf = new byte[8192];
        long sisa = ukuranPaket;
        while (sisa > 0) {
            int baca = masuk.read(buf, 0, (int) Math.min(buf.length, sisa));
            if (baca < 0) throw new IOException("Data RAR5 rusak: aliran paket terputus");
            for (int i = 0; i < baca; i++) jendela.tambah(buf[i]);
            keluar.write(buf, 0, baca);
            sisa -= baca;
        }
        keluar.flush();
    }

    private void dekodeTerkompresi(InputStream masuk, long ukuranPaket,
                                   long ukuranAsli, OutputStream keluar)
            throws IOException {
        long sisaPaket = ukuranPaket;
        long hasil = 0;
        boolean blokTerakhir = false;
        boolean takDiketahui = ukuranAsli < 0;
        while (!blokTerakhir) {
            if (sisaPaket == 0 && hasil == ukuranAsli) break;
            if (sisaPaket < 3) {
                throw new IOException("Data RAR5 rusak: kepala blok terkompresi terputus");
            }
            int bendera = bacaSatu(masuk);
            int cek = bacaSatu(masuk);
            sisaPaket -= 2;
            int jumlahByteUkuran = ((bendera >>> 3) & 0x7) + 1;
            if (jumlahByteUkuran > sisaPaket) {
                throw new IOException("Data RAR5 rusak: ukuran blok terputus");
            }
            long ukuranBlok = 0;
            int cekHitung = 0x5A ^ bendera;
            for (int i = 0; i < jumlahByteUkuran; i++) {
                int b = bacaSatu(masuk);
                sisaPaket--;
                cekHitung ^= b;
                ukuranBlok |= (long) b << (8 * i);
            }
            if (cekHitung != cek) {
                throw new IOException("Data RAR5 rusak: jumlah periksa kepala blok tidak cocok");
            }
            if (ukuranBlok > sisaPaket || ukuranBlok > 64L * 1024 * 1024) {
                throw new IOException("Data RAR5 rusak: ukuran blok melebihi data paket");
            }
            byte[] data = new byte[(int) ukuranBlok];
            bacaPenuh(masuk, data);
            sisaPaket -= ukuranBlok;
            blokTerakhir = (bendera & 0x40) != 0;
            int batasBit = (int) (ukuranBlok * 8 - (7 - (bendera & 0x7)));
            TabelHuffmanRar5.PembacaBit bit =
                    new TabelHuffmanRar5.PembacaBit(data, batasBit);
            if ((bendera & 0x80) != 0) {
                int[] tabel = TabelHuffmanRar5.bacaTabel(bit);
                tabelUtama = new TabelHuffmanRar5(tabel, 0, 306);
                tabelJarak = new TabelHuffmanRar5(tabel, 306, 64);
                tabelJarakRendah = new TabelHuffmanRar5(tabel, 370, 16);
                tabelPanjangUlang = new TabelHuffmanRar5(tabel, 386, 44);
            }
            if (tabelUtama == null) {
                throw new IOException("Data RAR5 rusak: blok tanpa tabel Huffman");
            }
            // Ukuran tak diketahui: dekode sampai bit blok terakhir
            // habis; blok terakhir menandai akhir berkas.
            while ((takDiketahui || hasil < ukuranAsli)
                    && bit.posisi() < bit.batas()) {
                hasil += dekodeSimbol(bit, hasil, ukuranAsli, keluar);
            }
            if (!takDiketahui && hasil < ukuranAsli && blokTerakhir) {
                throw new IOException("Data RAR5 rusak: hasil dekode kurang dari ukuran asli");
            }
        }
        if (!takDiketahui && hasil != ukuranAsli) {
            throw new IOException("Data RAR5 rusak: hasil dekode tidak sama dengan ukuran asli");
        }
        lewati(masuk, sisaPaket);
    }

    /** Mendekode satu simbol; mengembalikan jumlah byte hasil. */
    private long dekodeSimbol(TabelHuffmanRar5.PembacaBit bit, long hasil,
                              long ukuranAsli, OutputStream keluar)
            throws IOException {
        int simbol = tabelUtama.dekode(bit);
        if (simbol < 256) {
            keluarkan((byte) simbol, keluar);
            return 1;
        }
        if (simbol == 256) {
            long mulai = bacaAngkaSaringan(bit);
            long panjang = bacaAngkaSaringan(bit);
            int jenis = bit.ambil(3);
            int kanal = jenis == 0 ? bit.ambil(5) + 1 : 0;
            saringan.tambahDaerah(hasil + mulai, panjang, jenis, kanal);
            return 0;
        }
        int panjang;
        long jarak;
        if (simbol == 257) {
            panjang = panjangTerakhir;
            jarak = jarakLama[0];
            if (panjang <= 0 || jarak <= 0) {
                throw new IOException("Data RAR5 rusak: ulangan kecocokan tanpa kecocokan sebelumnya");
            }
        } else if (simbol < 262) {
            int indeks = simbol - 258;
            jarak = jarakLama[indeks];
            if (jarak <= 0) {
                throw new IOException("Data RAR5 rusak: jarak ulangan kosong");
            }
            int slot = tabelPanjangUlang.dekode(bit);
            panjang = panjangDariSlot(slot, bit);
            for (int i = indeks; i > 0; i--) jarakLama[i] = jarakLama[i - 1];
            jarakLama[0] = jarak;
            panjangTerakhir = panjang;
        } else {
            panjang = panjangDariSlot(simbol - 262, bit);
            int slotJarak = tabelJarak.dekode(bit);
            jarak = jarakDariSlot(slotJarak, bit);
            if (jarak > 256) panjang++;
            if (jarak > 8192) panjang++;
            if (jarak > 262144) panjang++;
            jarakLama[3] = jarakLama[2];
            jarakLama[2] = jarakLama[1];
            jarakLama[1] = jarakLama[0];
            jarakLama[0] = jarak;
            panjangTerakhir = panjang;
        }
        if (ukuranAsli >= 0 && panjang > ukuranAsli - hasil) {
            throw new IOException("Data RAR5 rusak: kecocokan melewati akhir berkas");
        }
        for (int i = 0; i < panjang; i++) {
            keluarkan(jendela.padaJarak(jarak), keluar);
        }
        return panjang;
    }

    private void keluarkan(byte b, OutputStream keluar) throws IOException {
        jendela.tambah(b);
        saringan.tambahByte(b, keluar);
    }

    private int panjangDariSlot(int slot, TabelHuffmanRar5.PembacaBit bit)
            throws IOException {
        if (slot < 0 || slot > 43) {
            throw new IOException("Data RAR5 rusak: slot panjang tidak sah");
        }
        if (slot < 8) return slot + 2;
        int bitTambahan = ((slot - 8) / 4) + 1;
        int dasar = (4 + (slot % 4)) << bitTambahan;
        return dasar + bit.ambil(bitTambahan) + 2;
    }

    private long jarakDariSlot(int slot, TabelHuffmanRar5.PembacaBit bit)
            throws IOException {
        if (slot < 0 || slot > 63) {
            throw new IOException("Data RAR5 rusak: slot jarak tidak sah");
        }
        if (slot < 4) return slot + 1L;
        int bitTambahan = ((slot - 4) / 2) + 1;
        long nilai = (long) (2 + (slot & 1)) << bitTambahan;
        if (bitTambahan >= 4) {
            nilai += (long) bit.ambil(bitTambahan - 4) << 4;
            nilai += tabelJarakRendah.dekode(bit);
        } else {
            nilai += bit.ambil(bitTambahan);
        }
        return nilai + 1;
    }

    private long bacaAngkaSaringan(TabelHuffmanRar5.PembacaBit bit)
            throws IOException {
        int jumlahByte = bit.ambil(2) + 1;
        long nilai = 0;
        for (int i = 0; i < jumlahByte; i++) {
            nilai |= (long) bit.ambil(8) << (8 * i);
        }
        return nilai;
    }

    private int bacaSatu(InputStream masuk) throws IOException {
        int b = masuk.read();
        if (b < 0) throw new IOException("Data RAR5 rusak: aliran paket terputus");
        return b;
    }

    private void bacaPenuh(InputStream masuk, byte[] data) throws IOException {
        int pos = 0;
        while (pos < data.length) {
            int baca = masuk.read(data, pos, data.length - pos);
            if (baca < 0) throw new IOException("Data RAR5 rusak: data blok terputus");
            pos += baca;
        }
    }

    private void lewati(InputStream masuk, long jumlah) throws IOException {
        byte[] buf = new byte[8192];
        long sisa = jumlah;
        while (sisa > 0) {
            int baca = masuk.read(buf, 0, (int) Math.min(buf.length, sisa));
            if (baca < 0) throw new IOException("Data RAR5 rusak: aliran paket terputus");
            sisa -= baca;
        }
    }
}
