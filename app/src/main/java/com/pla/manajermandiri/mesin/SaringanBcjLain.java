package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.OutputStream;

/**
 * Saringan BCJ PowerPC (03 03 02 05), ARM (03 03 05 01),
 * ARM Thumb (03 03 07 01), dan SPARC (03 03 08 05), sisi dekode.
 * Encoder mengubah alamat tujuan relatif instruksi BL/CALL
 * menjadi alamat mutlak; di sini diubah kembali menjadi relatif.
 * Terverifikasi terhadap arsip nyata 7z -m0=PPC/ARM/ARMT/SPARC.
 * Sifat boleh kosong atau offset awal u32 LE.
 */
final class SaringanBcjLain extends Saringan7z {
    static final int PPC = 0;
    static final int ARM = 1;
    static final int ARMT = 2;
    static final int SPARC = 3;

    private final int jenis;
    private final byte[] antre = new byte[8192];
    private int antrePanjang;
    private long posisi;

    SaringanBcjLain(OutputStream tujuan, int jenis, byte[] sifat)
            throws IOException {
        super(tujuan);
        this.jenis = jenis;
        if (sifat == null || sifat.length == 0) {
            posisi = 0;
        } else if (sifat.length == 4) {
            posisi = MesinArsipRar7z.u32le(sifat, 0);
        } else {
            throw new IOException("Arsip 7z rusak (sifat BCJ).");
        }
    }

    @Override public void write(int b) throws IOException {
        antre[antrePanjang++] = (byte) b;
        if (antrePanjang == antre.length) proses(false);
    }

    @Override public void write(byte[] b, int off, int len)
            throws IOException {
        int pos = off;
        int sisa = len;
        while (sisa > 0) {
            int ambil = Math.min(antre.length - antrePanjang, sisa);
            System.arraycopy(b, pos, antre, antrePanjang, ambil);
            antrePanjang += ambil;
            pos += ambil;
            sisa -= ambil;
            if (antrePanjang == antre.length) proses(false);
        }
    }

    /**
     * Proses antre: jenis 4 byte sejajar kata; ARMT memindai tiap
     * 2 byte (instruksi Thumb bisa di posisi 2 mod 4).
     */
    private void proses(boolean akhir) throws IOException {
        int langkah = jenis == ARMT ? 2 : 4;
        int batas = akhir ? antrePanjang : antrePanjang - 4;
        int pos = 0;
        while (pos + 4 <= antrePanjang && pos <= batas) {
            // antre tetap byte paket asli: pemindaian ARMT berikutnya
            // membaca hw1 dari byte asli, bukan hasil konversi.
            byte[] kata = new byte[4];
            System.arraycopy(antre, pos, kata, 0, 4);
            byte[] awal = new byte[4];
            System.arraycopy(antre, 0, awal, 0, 4);
            System.arraycopy(kata, 0, antre, 0, 4);
            boolean terkonversi = ubah();
            // ARMT terkonversi: keempat byte hasil dikirim dan
            // pemindaian melompatinya; tidak terkonversi maju 2.
            int kirim = jenis == ARMT && terkonversi ? 4 : langkah;
            tujuan.write(antre, 0, kirim);
            System.arraycopy(awal, 0, antre, 0, 4);
            posisi += kirim;
            pos += kirim;
        }
        if (akhir) {
            if (pos < antrePanjang) {
                tujuan.write(antre, pos, antrePanjang - pos);
                posisi += antrePanjang - pos;
            }
            antrePanjang = 0;
        } else if (pos > 0) {
            System.arraycopy(antre, pos, antre, 0, antrePanjang - pos);
            antrePanjang -= pos;
        }
    }

    private void kirimKata() throws IOException {
        ubah();
        tujuan.write(antre, 0, 4);
        posisi += 4;
        antrePanjang = 0;
    }

    private long kataBe() {
        return ((long) (antre[0] & 0xFF) << 24)
                | ((antre[1] & 0xFF) << 16) | ((antre[2] & 0xFF) << 8)
                | (antre[3] & 0xFF);
    }

    private long kataLe() {
        return MesinArsipRar7z.u32le(antre, 0);
    }

    private void simpanBe(long kata) {
        for (int i = 0; i < 4; i++)
            antre[i] = (byte) (kata >> (8 * (3 - i)));
    }

    private void simpanLe(long kata) {
        for (int i = 0; i < 4; i++)
            antre[i] = (byte) (kata >> (8 * i));
    }

    /** Perluas tanda nilai lebar bit. */
    private static long tanda(long nilai, int bit) {
        long topeng = (1L << bit) - 1;
        nilai &= topeng;
        if ((nilai & (1L << (bit - 1))) != 0) nilai -= 1L << bit;
        return nilai;
    }

    private boolean ubah() {
        switch (jenis) {
            case PPC: {
                long kata = kataBe();
                if ((kata & 0xFC000003L) == 0x48000001L) {
                    long mutlak = tanda(kata & 0x03FFFFFCL, 26);
                    long relatif = mutlak - posisi;
                    simpanBe(0x48000001L | (relatif & 0x03FFFFFCL));
                    return true;
                }
                break;
            }
            case SPARC: {
                long kata = kataBe();
                if ((kata & 0xFFC00000L) == 0x40000000L) {
                    long mutlak = tanda(kata & 0x3FFFFFFFL, 30) << 2;
                    long relatif = (mutlak - posisi) >> 2;
                    simpanBe(0x40000000L | (relatif & 0x3FFFFFFFL));
                    return true;
                }
                break;
            }
            case ARM: {
                long kata = kataLe();
                if ((kata & 0xFF000000L) == 0xEB000000L) {
                    long mutlak = tanda(kata & 0x00FFFFFFL, 24) << 2;
                    long relatif = (mutlak - posisi - 8) >> 2;
                    simpanLe(0xEB000000L | (relatif & 0x00FFFFFFL));
                    return true;
                }
                break;
            }
            case ARMT: {
                int hw1 = (antre[0] & 0xFF) | ((antre[1] & 0xFF) << 8);
                int hw2 = (antre[2] & 0xFF) | ((antre[3] & 0xFF) << 8);
                if ((hw1 & 0xF800) == 0xF000
                        && (hw2 & 0xF800) == 0xF800) {
                    int s = (hw1 >> 10) & 1;
                    int j1 = (hw2 >> 13) & 1;
                    int j2 = (hw2 >> 11) & 1;
                    int i1 = (j1 ^ s) ^ 1;
                    int i2 = (j2 ^ s) ^ 1;
                    long ladang = ((long) s << 24) | ((long) i1 << 23)
                            | ((long) i2 << 22)
                            | ((long) (hw1 & 0x3FF) << 12)
                            | ((long) (hw2 & 0x7FF) << 1);
                    long mutlak = tanda(ladang, 25);
                    long relatif = mutlak - posisi - 4;
                    long baru = relatif & 0x1FFFFFFL;
                    int sBaru = (int) (baru >> 24) & 1;
                    int i1Baru = (int) (baru >> 23) & 1;
                    int i2Baru = (int) (baru >> 22) & 1;
                    int j1Baru = (i1Baru ^ sBaru) ^ 1;
                    int j2Baru = (i2Baru ^ sBaru) ^ 1;
                    int hw1Baru = 0xF000 | (sBaru << 10)
                            | (int) ((baru >> 12) & 0x3FF);
                    int hw2Baru = 0xD000 | (j1Baru << 13)
                            | (j2Baru << 11)
                            | (int) ((baru >> 1) & 0x7FF);
                    antre[0] = (byte) hw1Baru;
                    antre[1] = (byte) (hw1Baru >> 8);
                    antre[2] = (byte) hw2Baru;
                    antre[3] = (byte) (hw2Baru >> 8);
                    return true;
                }
                break;
            }
            default:
                break;
        }
        return false;
    }

    @Override void selesai() throws IOException {
        proses(true);
        tujuan.flush();
    }
}
