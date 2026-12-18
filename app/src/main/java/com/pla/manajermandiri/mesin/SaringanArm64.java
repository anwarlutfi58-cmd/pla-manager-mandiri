package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.OutputStream;

/**
 * Saringan BCJ ARM64 (penyandi 7z 0A), sisi dekode. Encoder
 * mengubah imm26 instruksi BL (0x94000000) dari relatif terhadap
 * posisi instruksi menjadi alamat mutlak dibagi 4; di sini diubah
 * kembali menjadi relatif. Instruksi lain dilewatkan apa adanya.
 * Sifat penyandi boleh kosong atau offset awal u32 LE.
 */
final class SaringanArm64 extends Saringan7z {
    private final byte[] antre = new byte[4];
    private int antrePanjang;
    private long posisi;

    SaringanArm64(OutputStream tujuan, byte[] sifat) throws IOException {
        super(tujuan);
        if (sifat == null || sifat.length == 0) {
            posisi = 0;
        } else if (sifat.length == 4) {
            posisi = MesinArsipRar7z.u32le(sifat, 0);
        } else {
            throw new IOException("Arsip 7z rusak (sifat ARM64).");
        }
    }

    @Override public void write(int b) throws IOException {
        antre[antrePanjang++] = (byte) b;
        if (antrePanjang == 4) kirimKata();
    }

    @Override public void write(byte[] b, int off, int len)
            throws IOException {
        int pos = off;
        int sisa = len;
        if (antrePanjang > 0) {
            int ambil = Math.min(4 - antrePanjang, sisa);
            System.arraycopy(b, pos, antre, antrePanjang, ambil);
            antrePanjang += ambil;
            pos += ambil;
            sisa -= ambil;
            if (antrePanjang == 4) kirimKata();
        }
        while (sisa >= 4) {
            long kata = MesinArsipRar7z.u32le(b, pos);
            tulisKata(ubah(kata));
            posisi += 4;
            pos += 4;
            sisa -= 4;
        }
        if (sisa > 0) {
            System.arraycopy(b, pos, antre, 0, sisa);
            antrePanjang = sisa;
        }
    }

    private void kirimKata() throws IOException {
        long kata = MesinArsipRar7z.u32le(antre, 0);
        tulisKata(ubah(kata));
        posisi += 4;
        antrePanjang = 0;
    }

    private long ubah(long kata) {
        if ((kata & 0xFC000000L) != 0x94000000L) return kata;
        long mutlak = (kata & 0x03FFFFFFL) << 2;
        // Perluas tanda dari bit 27 alamat mutlak tersimpan.
        if ((mutlak & 0x08000000L) != 0) mutlak -= 0x10000000L;
        long relatif = mutlak - posisi;
        return 0x94000000L | ((relatif >> 2) & 0x03FFFFFFL);
    }

    private void tulisKata(long kata) throws IOException {
        for (int i = 0; i < 4; i++)
            tujuan.write((int) (kata >> (8 * i)) & 0xFF);
    }

    @Override void selesai() throws IOException {
        if (antrePanjang > 0) {
            tujuan.write(antre, 0, antrePanjang);
            antrePanjang = 0;
        }
        tujuan.flush();
    }
}
