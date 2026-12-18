package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.OutputStream;

/**
 * Saringan BCJ IA64 (Itanium) penyandi 7z 03 03 04 01, sisi
 * dekode, tulisan sendiri. Data diproses per bundel 16 byte:
 * 5 bit template di awal bundel menentukan slot mana yang
 * berisi instruksi cabang (slot 41 bit mulai bit 5, 46, 87).
 * Pada slot cabang beropcode mayor 5 dengan bit 9-11 nol,
 * encoder menyimpan alamat tujuan mutlak pada bidang imm21
 * (imm20 di bit 13-32 instruksi, bit tanda di bit 36, alamat
 * digeser 4); di sini alamat itu dikurangi posisi bundel
 * dalam aliran folder menjadi alamat relatif kembali.
 * Syarat bit 9-11 nol itu perilaku penyandi 7z sendiri,
 * terbukti fixture 7-Zip nyata (UjiSisaArsip
 * FIXTURE_7Z_IA64_TEPI): pola bit 9-11 1-7 tidak dikonversi
 * penyandi, sedangkan qp/bit 6-8/bit 12/bit 33-35 apa pun
 * tetap dikonversi, imm21 utuh termasuk bit tanda (tanda
 * bisa berbalik karena limpahan imm20), dan bundel penuh
 * terakhir pun dikonversi. Ini berbeda dari saringan
 * Itanium RAR4 yang mengonversi apa pun bit 9-11, hanya
 * imm20, dan melewati bundel penuh terakhir; jangan
 * samakan keduanya.
 * Ekor akhir kurang dari 16 byte diteruskan apa adanya.
 * Sifat penyandi harus kosong.
 */
final class SaringanIa64 extends Saringan7z {
    // Mask slot cabang per template 0-31 (bit slot = 1<<slot).
    private static final int[] MASK_SLOT = {
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            4, 4, 6, 6, 0, 0, 7, 7, 4, 4, 0, 0, 4, 4, 0, 0};

    private final byte[] tertahan = new byte[16];
    private int tertahanPanjang;
    private long posisi; // posisi mutlak bundel berikutnya

    SaringanIa64(OutputStream tujuan, byte[] sifat) throws IOException {
        super(tujuan);
        if (sifat != null && sifat.length != 0)
            throw new IOException("Arsip 7z rusak (sifat BCJ IA64 "
                    + sifat.length + " byte).");
    }

    @Override public void write(int b) throws IOException {
        tertahan[tertahanPanjang++] = (byte) b;
        if (tertahanPanjang == 16) siramBundel();
    }

    @Override public void write(byte[] b, int off, int len)
            throws IOException {
        int i = off;
        int sisa = len;
        if (tertahanPanjang > 0) {
            int ambil = Math.min(16 - tertahanPanjang, sisa);
            System.arraycopy(b, i, tertahan, tertahanPanjang, ambil);
            tertahanPanjang += ambil;
            i += ambil;
            sisa -= ambil;
            if (tertahanPanjang == 16) siramBundel();
        }
        while (sisa >= 16) {
            System.arraycopy(b, i, tertahan, 0, 16);
            tertahanPanjang = 16;
            siramBundel();
            i += 16;
            sisa -= 16;
        }
        if (sisa > 0) {
            System.arraycopy(b, i, tertahan, 0, sisa);
            tertahanPanjang = sisa;
        }
    }

    /** Akhiri aliran: ekor bukan kelipatan 16 diteruskan apa adanya. */
    void selesai() throws IOException {
        if (tertahanPanjang > 0) {
            tujuan.write(tertahan, 0, tertahanPanjang);
            posisi += tertahanPanjang;
            tertahanPanjang = 0;
        }
        tujuan.flush();
    }

    private void siramBundel() throws IOException {
        int mask = MASK_SLOT[tertahan[0] & 0x1F];
        for (int slot = 0; slot < 3; slot++) {
            if ((mask & (1 << slot)) != 0) konversiSlot(5 + 41 * slot);
        }
        tujuan.write(tertahan, 0, 16);
        posisi += 16;
        tertahanPanjang = 0;
    }

    private long bacaBit(int mulai, int jumlah) {
        long nilai = 0;
        for (int i = jumlah - 1; i >= 0; i--) {
            int bit = mulai + i;
            nilai = (nilai << 1)
                    | ((tertahan[bit >> 3] >> (bit & 7)) & 1);
        }
        return nilai;
    }

    private void tulisBit(int mulai, int jumlah, long nilai) {
        for (int i = 0; i < jumlah; i++) {
            int bit = mulai + i;
            if (((nilai >> i) & 1) != 0)
                tertahan[bit >> 3] |= (byte) (1 << (bit & 7));
            else
                tertahan[bit >> 3] &= (byte) ~(1 << (bit & 7));
        }
    }

    private void konversiSlot(int mulai) {
        long instruksi = bacaBit(mulai, 41);
        int opcode = (int) (instruksi >>> 37);
        if (opcode != 5 || ((instruksi >>> 9) & 7) != 0) return;
        int imm20 = (int) ((instruksi >>> 13) & 0xFFFFF);
        int tanda = (int) ((instruksi >>> 36) & 1);
        int alamat = ((tanda << 20) | imm20) << 4;
        int relatif = (alamat - (int) posisi) >> 4;
        tulisBit(mulai + 13, 20, relatif & 0xFFFFF);
        tulisBit(mulai + 36, 1, (relatif >>> 20) & 1);
    }
}
