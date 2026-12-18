package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.InputStream;

/** Aliran masuk terbatas pada sejumlah byte dari aliran dasar. */
final class AliranTerbatas extends InputStream {
    private final InputStream dasar;
    long sisa;

    AliranTerbatas(InputStream dasar, long ukuran) {
        this.dasar = dasar;
        this.sisa = ukuran;
    }

    @Override public void close() throws IOException {
        dasar.close();
    }

    @Override public int read() throws IOException {
        if (sisa <= 0) return -1;
        int b = dasar.read();
        if (b >= 0) sisa--;
        return b;
    }

    @Override public int read(byte[] b, int off, int len)
            throws IOException {
        if (sisa <= 0) return -1;
        int r = dasar.read(b, off, (int) Math.min(len, sisa));
        if (r > 0) sisa -= r;
        return r;
    }

    /** Buang sisa byte yang belum terbaca (baca-buang, bukan lompat). */
    void buangSisa() throws IOException {
        byte[] buf = new byte[8192];
        while (sisa > 0) {
            int r = read(buf, 0, (int) Math.min(buf.length, sisa));
            if (r < 0) break;
        }
    }
}
