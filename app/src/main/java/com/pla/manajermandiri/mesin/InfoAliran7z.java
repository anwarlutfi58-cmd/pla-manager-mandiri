package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.List;

/** Info aliran paket 7z: posisi, ukuran paket, folder. */
final class InfoAliran7z {
    long posPaket;
    long[] ukuranPaket = new long[0];
    final List<Folder7z> folder = new ArrayList<>();
}
