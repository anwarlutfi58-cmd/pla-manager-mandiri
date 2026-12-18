package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;

/**
 * Model Huffman adaptif semu LZHAM tulisan sendiri. Frekuensi
 * simbol dimulai semua 1; tiap simbol terdekode menaikkan
 * frekuensinya, dan sesudah selang yang membesar perlahan
 * (mulai 16 simbol, tumbuh dengan laju adaptasi yang
 * dinyatakan update-rate aliran dibagi 32, paling lama
 * (maks(24, jumlah simbol)+6)*interval maksimum update-rate
 * itu dan paling lama 32767; bawaan interval 64 laju 64)
 * tabel kode dibangun ulang dari frekuensi saat itu. Bila total
 * frekuensi mencapai 32768, semua frekuensi diskalakan turun
 * ((f+1)/2) sebelum tabel dibangun. Panjang kode Huffman
 * dibatasi 16 bit. Kode kanonis: simbol diurutkan menurut
 * panjang kode lalu nomor simbol, bit paling berarti dulu.
 */
final class LzhamHuffman {
    private static final int PANJANG_MAKS = 16;
    private final int lajuAdaptasi;

    private final int jumlahSimbol;
    private final int siklusMaks;
    private final int[] frekuensi;
    private final int[] panjangKode;
    private final int[] jumlahPerPanjang = new int[PANJANG_MAKS + 1];
    private final int[] kodePertama = new int[PANJANG_MAKS + 1];
    private final int[] awalUrut = new int[PANJANG_MAKS + 1];
    private int[] simbolUrut;
    private int[] tabelCari; // simbol<<4|panjang, -1 = jalan bit
    private int totalHitungan;
    private int siklusPerbarui;
    private int simbolSampaiPerbarui;

    LzhamHuffman(int jumlahSimbol) {
        this(jumlahSimbol, 64, 64);
    }

    LzhamHuffman(int jumlahSimbol, int intervalMaks,
            int lajuAdaptasi) {
        this.jumlahSimbol = jumlahSimbol;
        this.lajuAdaptasi = lajuAdaptasi;
        this.siklusMaks = Math.min(32767,
                (Math.max(24, jumlahSimbol) + 6) * intervalMaks);
        this.frekuensi = new int[jumlahSimbol];
        this.panjangKode = new int[jumlahSimbol];
        reset();
    }

    /** Kembalikan model ke frekuensi awal semua 1. */
    void reset() {
        Arrays.fill(frekuensi, 1);
        siklusPerbarui = jumlahSimbol;
        totalHitungan = 0;
        simbolSampaiPerbarui = 0;
        perbaruiTabel(Math.min(siklusMaks, 16), true);
    }

    /**
     * Atur ulang laju pembaruan tabel tanpa membuang frekuensi:
     * total disamakan dengan jumlah frekuensi sebenarnya (diskala
     * turun bila melebihi jumlah simbol), selang berikutnya 8.
     */
    void resetLaju() {
        totalHitungan += siklusPerbarui - simbolSampaiPerbarui;
        if (totalHitungan > jumlahSimbol) skalaTurun();
        simbolSampaiPerbarui = siklusPerbarui
                = Math.min(8, siklusPerbarui);
    }

    private void skalaTurun() {
        int total = 0;
        for (int i = 0; i < jumlahSimbol; i++) {
            frekuensi[i] = (frekuensi[i] + 1) >> 1;
            total += frekuensi[i];
        }
        totalHitungan = total;
    }

    private void perbaruiTabel(int paksaSiklus, boolean semuaSatu) {
        totalHitungan += siklusPerbarui;
        while (totalHitungan >= 32768) skalaTurun();
        if (semuaSatu && jumlahSimbol >= 2) {
            int dasar = 31 - Integer.numberOfLeadingZeros(
                    jumlahSimbol);
            int lebih = (jumlahSimbol - (1 << dasar)) * 2;
            if (lebih > jumlahSimbol) lebih = jumlahSimbol;
            Arrays.fill(panjangKode, 0, lebih, dasar + 1);
            Arrays.fill(panjangKode, lebih, jumlahSimbol, dasar);
        } else {
            hitungPanjangKode();
            batasiPanjangKode();
        }
        if (paksaSiklus >= 0) {
            simbolSampaiPerbarui = siklusPerbarui = paksaSiklus;
        } else {
            siklusPerbarui = (31 + siklusPerbarui
                    * Math.max(32, lajuAdaptasi)) >> 5;
            if (siklusPerbarui > siklusMaks)
                siklusPerbarui = siklusMaks;
            simbolSampaiPerbarui = siklusPerbarui;
        }
        bangunTabelDekode();
    }

    private void bangunTabelDekode() {
        Arrays.fill(jumlahPerPanjang, 0);
        for (int panjang : panjangKode)
            if (panjang > 0) jumlahPerPanjang[panjang]++;
        int kode = 0;
        int awal = 0;
        for (int panjang = 1; panjang <= PANJANG_MAKS; panjang++) {
            kodePertama[panjang] = kode;
            awalUrut[panjang] = awal;
            awal += jumlahPerPanjang[panjang];
            kode = (kode + jumlahPerPanjang[panjang]) << 1;
        }
        simbolUrut = new int[awal];
        int[] tempat = awalUrut.clone();
        for (int simbol = 0; simbol < jumlahSimbol; simbol++) {
            int panjang = panjangKode[simbol];
            if (panjang > 0) simbolUrut[tempat[panjang]++] = simbol;
        }
        // Tabel cari 11 bit hanya bila selang pembaruan cukup
        // panjang untuk menebus biaya membangunnya.
        tabelCari = null;
        if (simbolSampaiPerbarui >= 1024) {
            tabelCari = new int[2048];
            Arrays.fill(tabelCari, -1);
            for (int panjang = 1; panjang <= 11; panjang++) {
                for (int i = 0; i < jumlahPerPanjang[panjang]; i++) {
                    int simbol = simbolUrut[awalUrut[panjang] + i];
                    int kodeSimbol = kodePertama[panjang] + i;
                    int awalCari = kodeSimbol << (11 - panjang);
                    int akhirCari = awalCari + (1 << (11 - panjang));
                    for (int j = awalCari; j < akhirCari; j++)
                        tabelCari[j] = (simbol << 4) | panjang;
                }
            }
        }
    }

    /** Dekode satu simbol lalu catat ke model adaptif. */
    int dekode(LzhamBit bit) throws IOException {
        int simbol = -1;
        if (tabelCari != null) {
            int intip = bit.intipTanpaBantalan(11);
            if (intip >= 0 && tabelCari[intip] >= 0) {
                simbol = tabelCari[intip] >> 4;
                bit.buang(tabelCari[intip] & 15);
            }
        }
        if (simbol < 0) {
        int kode = 0;
        for (int panjang = 1; panjang <= PANJANG_MAKS; panjang++) {
            kode = (kode << 1) | bit.ambil(1);
            int selisih = kode - kodePertama[panjang];
            if (selisih >= 0 && selisih < jumlahPerPanjang[panjang]) {
                simbol = simbolUrut[awalUrut[panjang] + selisih];
                break;
            }
        }
        }
        if (simbol < 0)
            throw new IOException("Aliran LZHAM rusak (kode "
                    + "Huffman tidak dikenal).");
        frekuensi[simbol]++;
        if (--simbolSampaiPerbarui == 0)
            perbaruiTabel(-1, false);
        return simbol;
    }

    /**
     * Panjang kode Huffman optimum dari frekuensi: simbol terpakai
     * diurutkan naik menurut frekuensi (seri: nomor simbol lebih
     * dulu), lalu kedalaman daun dihitung dengan algoritma
     * in-place Moffat-Katajainen.
     */
    private void hitungPanjangKode() {
        Arrays.fill(panjangKode, 0);
        int[] terpakai = new int[jumlahSimbol];
        int n = 0;
        for (int i = 0; i < jumlahSimbol; i++)
            if (frekuensi[i] > 0) terpakai[n++] = i;
        if (n == 0) return;
        if (n == 1) {
            panjangKode[terpakai[0]] = 1;
            return;
        }
        // Radix sort stabil dua lintasan byte menurut frekuensi
        // (frekuensi selalu di bawah 32768 sesudah skala turun);
        // seri mempertahankan urutan nomor simbol.
        int[] sementara = new int[n];
        for (int lintasan = 0; lintasan < 2; lintasan++) {
            int[] hitung = new int[256];
            for (int i = 0; i < n; i++)
                hitung[(frekuensi[terpakai[i]] >> (lintasan * 8))
                        & 0xFF]++;
            int tempat = 0;
            for (int i = 0; i < 256; i++) {
                int c = hitung[i];
                hitung[i] = tempat;
                tempat += c;
            }
            for (int i = 0; i < n; i++) {
                int simbol = terpakai[i];
                sementara[hitung[(frekuensi[simbol]
                        >> (lintasan * 8)) & 0xFF]++] = simbol;
            }
            int[] tukar = terpakai;
            terpakai = sementara;
            sementara = tukar;
        }
        int[] a = new int[n];
        for (int i = 0; i < n; i++) a[i] = frekuensi[terpakai[i]];
        int akar = 0;
        int daun = 2;
        a[0] += a[1];
        for (int berikut = 1; berikut < n - 1; berikut++) {
            if (daun >= n || a[akar] < a[daun]) {
                a[berikut] = a[akar];
                a[akar++] = berikut;
            } else {
                a[berikut] = a[daun++];
            }
            if (daun >= n || (akar < berikut && a[akar] < a[daun])) {
                a[berikut] += a[akar];
                a[akar++] = berikut;
            } else {
                a[berikut] += a[daun++];
            }
        }
        a[n - 2] = 0;
        for (int berikut = n - 3; berikut >= 0; berikut--)
            a[berikut] = a[a[berikut]] + 1;
        int tersedia = 1;
        int terpakaiInternal = 0;
        int kedalaman = 0;
        akar = n - 2;
        int berikut = n - 1;
        while (tersedia > 0) {
            while (akar >= 0 && a[akar] == kedalaman) {
                terpakaiInternal++;
                akar--;
            }
            while (tersedia > terpakaiInternal) {
                a[berikut--] = kedalaman;
                tersedia--;
            }
            tersedia = 2 * terpakaiInternal;
            kedalaman++;
            terpakaiInternal = 0;
        }
        for (int i = 0; i < n; i++)
            panjangKode[terpakai[i]] = a[i];
    }

    /**
     * Batasi panjang kode ke 16 dengan cara LHArc: hitung ulang
     * jumlah kode per panjang, lalu bagi panjang baru menurut
     * urutan panjang lama (simbol yang tadinya terpendek tetap
     * mendapat yang terpendek).
     */
    private void batasiPanjangKode() {
        int[] jumlah = new int[35];
        boolean perlu = false;
        for (int panjang : panjangKode) {
            jumlah[panjang]++;
            if (panjang > PANJANG_MAKS) perlu = true;
        }
        if (!perlu) return;
        int[] awalBaru = new int[35];
        int geser = 0;
        for (int i = 1; i < jumlah.length; i++) {
            awalBaru[i] = geser;
            geser += jumlah[i];
        }
        for (int i = PANJANG_MAKS + 1; i < jumlah.length; i++)
            jumlah[PANJANG_MAKS] += jumlah[i];
        int total = 0;
        for (int i = PANJANG_MAKS; i >= 1; i--)
            total += jumlah[i] << (PANJANG_MAKS - i);
        while (total != (1 << PANJANG_MAKS)) {
            jumlah[PANJANG_MAKS]--;
            int i;
            for (i = PANJANG_MAKS - 1; i >= 1; i--) {
                if (jumlah[i] == 0) continue;
                jumlah[i]--;
                jumlah[i + 1] += 2;
                break;
            }
            if (i < 1)
                throw new IllegalStateException(
                        "panjang kode LZHAM tidak bisa dibatasi");
            total--;
        }
        int[] panjangBaru = new int[geser];
        int tempat = 0;
        for (int i = 1; i <= PANJANG_MAKS; i++)
            for (int j = 0; j < jumlah[i]; j++)
                panjangBaru[tempat++] = i;
        for (int simbol = 0; simbol < jumlahSimbol; simbol++) {
            int lama = panjangKode[simbol];
            if (lama > 0)
                panjangKode[simbol] = panjangBaru[awalBaru[lama]++];
        }
    }
}
