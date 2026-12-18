package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Saringan keluaran RAR5: delta (0), E8 (1), E8E9 (2), dan ARM (3).
 * Daerah saringan ditahan sampai lengkap, lalu diubah dan dikirim.
 * Byte di luar daerah saringan dikirim segera.
 */
final class SaringanRar5 {

    static final class Daerah {
        final long mulai;
        final long panjang;
        final int jenis;
        final int kanal;

        Daerah(long mulai, long panjang, int jenis, int kanal) {
            this.mulai = mulai;
            this.panjang = panjang;
            this.jenis = jenis;
            this.kanal = kanal;
        }
    }

    private final List<Daerah> antreDaerah = new ArrayList<>();
    private byte[] antre = new byte[8192];
    private int antrePanjang;
    private long posisiKirim;
    private long ukuranAsli;

    void mulaiBerkas(long ukuranAsli) {
        this.ukuranAsli = ukuranAsli;
        antreDaerah.clear();
        antrePanjang = 0;
        posisiKirim = 0;
    }

    void tambahDaerah(long mulai, long panjang, int jenis, int kanal) throws IOException {
        if (jenis < 0 || jenis > 3) {
            throw new IOException("Data RAR5 rusak: jenis saringan tidak dikenal");
        }
        if (panjang <= 0 || mulai < posisiKirim
                || (ukuranAsli >= 0 && mulai + panjang > ukuranAsli)) {
            throw new IOException("Data RAR5 rusak: daerah saringan di luar berkas");
        }
        if (jenis == 0 && (kanal < 1 || kanal > 32)) {
            throw new IOException("Data RAR5 rusak: jumlah kanal delta tidak sah");
        }
        Daerah d = new Daerah(mulai, panjang, jenis, kanal);
        int tempat = antreDaerah.size();
        while (tempat > 0 && antreDaerah.get(tempat - 1).mulai > mulai) tempat--;
        antreDaerah.add(tempat, d);
    }

    void tambahByte(byte b, OutputStream keluar) throws IOException {
        if (antrePanjang == antre.length) {
            byte[] baru = new byte[antre.length * 2];
            System.arraycopy(antre, 0, baru, 0, antrePanjang);
            antre = baru;
        }
        antre[antrePanjang++] = b;
        kirimYangSiap(keluar);
    }

    void selesai(OutputStream keluar) throws IOException {
        kirimYangSiap(keluar);
        if (!antreDaerah.isEmpty()) {
            throw new IOException("Data RAR5 rusak: daerah saringan tidak lengkap");
        }
        if (antrePanjang > 0) {
            keluar.write(antre, 0, antrePanjang);
            posisiKirim += antrePanjang;
            antrePanjang = 0;
        }
        keluar.flush();
    }

    private void kirimYangSiap(OutputStream keluar) throws IOException {
        while (antrePanjang > 0) {
            if (antreDaerah.isEmpty()) {
                keluar.write(antre, 0, antrePanjang);
                posisiKirim += antrePanjang;
                antrePanjang = 0;
                return;
            }
            Daerah d = antreDaerah.get(0);
            if (posisiKirim < d.mulai) {
                int kirim = (int) Math.min(antrePanjang, d.mulai - posisiKirim);
                keluar.write(antre, 0, kirim);
                geser(kirim);
                posisiKirim += kirim;
                continue;
            }
            if (posisiKirim + antrePanjang < d.mulai + d.panjang) return;
            int awal = (int) (d.mulai - posisiKirim);
            terapkan(d, awal);
            antreDaerah.remove(0);
        }
    }

    private void geser(int jumlah) {
        antrePanjang -= jumlah;
        if (antrePanjang > 0) System.arraycopy(antre, jumlah, antre, 0, antrePanjang);
    }

    private void terapkan(Daerah d, int awal) {
        int panjang = (int) d.panjang;
        if (d.jenis == 0) {
            byte[] sumber = new byte[panjang];
            System.arraycopy(antre, awal, sumber, 0, panjang);
            int sumberPos = 0;
            for (int c = 0; c < d.kanal; c++) {
                int sebelum = 0;
                for (int tujuan = c; tujuan < panjang; tujuan += d.kanal) {
                    sebelum = (sebelum - (sumber[sumberPos++] & 0xFF)) & 0xFF;
                    antre[awal + tujuan] = (byte) sebelum;
                }
            }
        } else if (d.jenis == 1 || d.jenis == 2) {
            int i = 0;
            while (i + 4 < panjang) {
                int opcode = antre[awal + i] & 0xFF;
                if (opcode == 0xE8 || (d.jenis == 2 && opcode == 0xE9)) {
                    int alamat = bacaIntKecil(awal + i + 1);
                    int geser = (int) ((d.mulai + i + 1) & 0xFFFFFF);
                    if (alamat < 0) {
                        if (alamat + geser >= 0) alamat += 0x1000000;
                    } else if (alamat < 0x1000000) {
                        alamat -= geser;
                    }
                    tulisIntKecil(awal + i + 1, alamat);
                    i += 5;
                } else {
                    i++;
                }
            }
        } else {
            for (int i = 0; i + 3 < panjang; i += 4) {
                if ((antre[awal + i + 3] & 0xFF) == 0xEB) {
                    int offset = (antre[awal + i] & 0xFF)
                            | ((antre[awal + i + 1] & 0xFF) << 8)
                            | ((antre[awal + i + 2] & 0xFF) << 16);
                    offset -= (int) ((d.mulai + i) / 4);
                    antre[awal + i] = (byte) offset;
                    antre[awal + i + 1] = (byte) (offset >>> 8);
                    antre[awal + i + 2] = (byte) (offset >>> 16);
                }
            }
        }
    }

    private int bacaIntKecil(int pos) {
        return (antre[pos] & 0xFF)
                | ((antre[pos + 1] & 0xFF) << 8)
                | ((antre[pos + 2] & 0xFF) << 16)
                | ((antre[pos + 3] & 0xFF) << 24);
    }

    private void tulisIntKecil(int pos, int nilai) {
        antre[pos] = (byte) nilai;
        antre[pos + 1] = (byte) (nilai >>> 8);
        antre[pos + 2] = (byte) (nilai >>> 16);
        antre[pos + 3] = (byte) (nilai >>> 24);
    }
}
