package com.pla.manajermandiri.mesin;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;

/** Pengurai kepala saringan VM RAR3 dan keadaan programnya. */
final class PenguraiSaringanRar4 {
    final Map<Integer, Integer> programSaringan = new HashMap<>();
    int programTerakhir = -1;
    long panjangBlokSaringanLama;
    // Panjang wilayah terakhir per nomor program: pengumuman
    // tanpa bidang panjang memakai panjang terakhir program
    // itu sendiri, bukan program sebelumnya (terbukti fixture
    // teks+audio rar 6.24: wilayah audio 458752 memakai ulang
    // 65536 dari wilayah audio sebelumnya, bukan 1280 delta).
    final Map<Integer, Long> panjangLamaPerProgram = new HashMap<>();

    void aturUlang() {
        programSaringan.clear();
        programTerakhir = -1;
        panjangBlokSaringanLama = 0;
        panjangLamaPerProgram.clear();
    }

    void baca(PembacaBitRar4 bit, java.util.List<long[]> wilayahSaringan, java.util.List<int[]> registerSaringan, java.util.List<Integer> jenisSaringan, long posisiPengumuman) throws IOException {
        int pertama = bit.baca(8);
        int panjangKode = (pertama & 7) + 1;
        if (panjangKode == 7) panjangKode = bit.baca(8) + 7;
        else if (panjangKode == 8) panjangKode = bit.baca(16);
        if (panjangKode < 1 || panjangKode > 65536) {
            throw new IOException("Panjang kode saringan RAR rusak");
        }
        byte[] kode = new byte[panjangKode];
        for (int i = 0; i < panjangKode; i++) kode[i] = (byte) bit.baca(8);
        parseSaringan(pertama, kode, wilayahSaringan, registerSaringan, jenisSaringan, posisiPengumuman);
    }

    void parseSaringan(int pertama, byte[] kode, java.util.List<long[]> wilayahSaringan, java.util.List<int[]> registerSaringan, java.util.List<Integer> jenisSaringan, long posisiPengumuman) throws IOException {
        PembacaBitRar4 b = new PembacaBitRar4(new ByteArrayInputStream(kode), kode.length);
        int nomorSaringan = -1;
        if ((pertama & 0x80) != 0) nomorSaringan = bacaDataVm(b);
        long mulai = bacaDataVm(b);
        if ((pertama & 0x40) != 0) mulai += 258;
        // Mulai tertulis relatif terhadap posisi berkas saat
        // pengumuman dibaca, bukan mutlak: pengumuman di batas
        // kamus 65536/4194304 menulis mulai 0 untuk wilayah yang
        // mulai tepat di posisi itu, dan pengumuman LZ md64k di
        // posisi 196608 menulis 12032 untuk wilayah 208640
        // (terbukti fixture rar 6.24). Pengumuman awal berkas di
        // posisi 0 tidak berubah.
        mulai += posisiPengumuman;
        long panjang;
        if ((pertama & 0x20) != 0) {
            panjang = bacaDataVm(b);
        } else {
            int kunci = (pertama & 0x80) != 0
                    ? (nomorSaringan == 0 ? 1 : nomorSaringan)
                    : programTerakhir;
            Long lama = panjangLamaPerProgram.get(kunci);
            panjang = lama != null ? lama : panjangBlokSaringanLama;
        }
        int[] register = new int[0];
        if ((pertama & 0x10) != 0) {
            int mask = b.baca(7);
            List<Integer> regs = new ArrayList<>();
            for (int i = 6; i >= 0; i--) {
                if ((mask & (1 << i)) != 0) regs.add(bacaDataVm(b));
            }
            register = new int[regs.size()];
            for (int i = 0; i < regs.size(); i++) register[i] = regs.get(i);
        }
        int nomorProgram;
        if ((pertama & 0x80) != 0) {
            boolean baru = (nomorSaringan == 0 && programSaringan.isEmpty())
                    || (!programSaringan.containsKey(nomorSaringan)
                    && nomorSaringan > nomorProgramMaks());
            if (baru) {
                int panjangBytecode = bacaDataVm(b);
                if (panjangBytecode < 1 || panjangBytecode > 65536) {
                    throw new IOException("Panjang bytecode saringan RAR rusak");
                }
                byte[] bytecode = new byte[panjangBytecode];
                for (int i = 0; i < panjangBytecode; i++) bytecode[i] = (byte) b.baca(8);
                CRC32 crc = new CRC32();
                crc.update(bytecode);
                int jenis = SaringanRar4.kenali(panjangBytecode, crc.getValue());
                if (jenis == SaringanRar4.TIDAK_DIKENAL) {
                    throw new IOException("Program saringan RAR tidak dikenal");
                }
                nomorProgram = nomorSaringan == 0 ? 1 : nomorSaringan;
                programSaringan.put(nomorProgram, jenis);
            } else {
                nomorProgram = nomorSaringan;
            }
            programTerakhir = nomorProgram;
        } else {
            nomorProgram = programTerakhir;
        }
        Integer jenis = programSaringan.get(nomorProgram);
        if (jenis == null) throw new IOException("Program saringan RAR tidak dikenal");
        if ((pertama & 0x08) != 0) {
            int panjangGlobal = bacaDataVm(b);
            for (int i = 0; i < panjangGlobal; i++) b.baca(8);
        }
        if (panjang < 0 || mulai < 0) throw new IOException("Wilayah saringan RAR rusak");
        panjangBlokSaringanLama = panjang;
        panjangLamaPerProgram.put(nomorProgram, panjang);
        // Wilayah baru yang mulai sebelum wilayah pending
        // sebelumnya berakhir memotong wilayah lama itu: penyandi
        // mengumumkan ulang saringan dari batas blok berikutnya
        // dan ekor wilayah lama tidak pernah diterapkan (terbukti
        // pada fixture Itanium+Delta rar 5.91, wilayah tumpang
        // tindih di batas 65536).
        for (long[] w : wilayahSaringan) {
            if (mulai >= w[0] && mulai < w[0] + w[1])
                w[1] = mulai - w[0];
        }
        wilayahSaringan.add(new long[]{mulai, panjang});
        registerSaringan.add(register);
        jenisSaringan.add(jenis);
    }

    private int nomorProgramMaks() {
        int maks = 0;
        for (int n : programSaringan.keySet()) if (n > maks) maks = n;
        return maks;
    }

    /** Angka RarVM ReadData dari aliran bit kode saringan. */
    private int bacaDataVm(PembacaBitRar4 b) throws IOException {
        int awalan = b.baca(2);
        if (awalan == 0) return b.baca(4);
        if (awalan == 1) {
            int tinggi = b.baca(4);
            if (tinggi == 0) return b.baca(8) - 256;
            return (tinggi << 4) | b.baca(4);
        }
        if (awalan == 2) return b.baca(16);
        return b.baca(16) << 16 | b.baca(16);
    }

}
