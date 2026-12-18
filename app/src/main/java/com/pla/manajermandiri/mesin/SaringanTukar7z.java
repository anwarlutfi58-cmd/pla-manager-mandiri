package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.OutputStream;

/**
 * Saringan Swap2 (02 03 02) dan Swap4 (02 03 04) 7z: urutan byte
 * tiap kelompok 2/4 byte dibalik; transformasinya simetris, jadi
 * sisi dekode sama dengan sisi enkode. Ekor tidak genap dilewatkan
 * apa adanya.
 */
final class SaringanTukar7z extends Saringan7z {
    private final int ukuran;
    private final byte[] antre;
    private int antrePanjang;

    SaringanTukar7z(OutputStream tujuan, int ukuran) {
        super(tujuan);
        this.ukuran = ukuran;
        this.antre = new byte[ukuran];
    }

    @Override public void write(int b) throws IOException {
        antre[antrePanjang++] = (byte) b;
        if (antrePanjang == ukuran) kirim();
    }

    @Override public void write(byte[] b, int off, int len)
            throws IOException {
        int pos = off;
        int sisa = len;
        if (antrePanjang > 0) {
            int ambil = Math.min(ukuran - antrePanjang, sisa);
            System.arraycopy(b, pos, antre, antrePanjang, ambil);
            antrePanjang += ambil;
            pos += ambil;
            sisa -= ambil;
            if (antrePanjang == ukuran) kirim();
        }
        while (sisa >= ukuran) {
            for (int i = ukuran - 1; i >= 0; i--)
                tujuan.write(b[pos + i]);
            pos += ukuran;
            sisa -= ukuran;
        }
        if (sisa > 0) {
            System.arraycopy(b, pos, antre, 0, sisa);
            antrePanjang = sisa;
        }
    }

    private void kirim() throws IOException {
        for (int i = ukuran - 1; i >= 0; i--) tujuan.write(antre[i]);
        antrePanjang = 0;
    }

    @Override void selesai() throws IOException {
        if (antrePanjang > 0) {
            tujuan.write(antre, 0, antrePanjang);
            antrePanjang = 0;
        }
        tujuan.flush();
    }
}
