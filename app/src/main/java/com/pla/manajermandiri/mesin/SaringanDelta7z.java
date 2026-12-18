package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.OutputStream;

/** Saringan Delta 7z di rantai penyandi folder. */
final class SaringanDelta7z extends Saringan7z {
    private final byte[] riwayat;
    private int pos;

    SaringanDelta7z(OutputStream tujuan, byte[] sifat) throws IOException {
        super(tujuan);
        if (sifat == null || sifat.length != 1)
            throw new IOException("Arsip 7z rusak (sifat Delta).");
        riwayat = new byte[(sifat[0] & 0xFF) + 1];
    }

    @Override public void write(int b) throws IOException {
        int hasil = (b + riwayat[pos]) & 0xFF;
        riwayat[pos] = (byte) hasil;
        pos = (pos + 1) % riwayat.length;
        tujuan.write(hasil);
    }

    @Override public void write(byte[] b, int off, int len)
            throws IOException {
        byte[] hasil = new byte[len];
        for (int i = 0; i < len; i++) {
            int nilai = (b[off + i] + riwayat[pos]) & 0xFF;
            riwayat[pos] = (byte) nilai;
            pos = (pos + 1) % riwayat.length;
            hasil[i] = (byte) nilai;
        }
        tujuan.write(hasil, 0, len);
    }
}
