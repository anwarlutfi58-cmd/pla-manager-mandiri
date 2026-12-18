package com.pla.manajermandiri.mesin;

/** Satu entri berkas/folder dalam kepala 7z. */
final class Berkas7z {
    String nama;
    boolean adaAliran;
    boolean folder;
    boolean anti;
    long ukuran;
    long crc;
    boolean adaCrc;
    int indeksFolder = -1;
}
