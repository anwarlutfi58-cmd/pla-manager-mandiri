package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.List;

/** Satu folder 7z: graf penyandi dan ukuran/CRC subaliran. */
final class Folder7z {
    final List<Penyandi7z> penyandi = new ArrayList<>();
    int[][] pasanganIkat = new int[0][]; // [indeksMasuk, indeksKeluar]
    int[] daftarMasukPaket = new int[0]; // masukan global penerima paket, urutan berkas
    long[] ukuranKeluarPenyandi = new long[0];
    long ukuranBongkar;
    long crc;
    boolean adaCrc;
    int jumlahSub = 1;
    long[] ukuranSub;
    long[] crcSub;
    boolean[] adaCrcSub;
}
