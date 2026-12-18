package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.List;

/** Kepala 7z terbaca: info aliran dan daftar berkas. */
final class Kepala7z {
    InfoAliran7z aliran;
    /** Hasil bongkar folder AdditionalStreamsInfo per indeks. */
    byte[][] dataTambahan;
    final List<Berkas7z> berkas = new ArrayList<>();
}
