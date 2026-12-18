package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Ekstraksi teks PDF per halaman: urutan halaman, huruf/CMap, token aliran isi.
 * Ubah ekstraksi teks hanya di berkas ini. */
/** Berkas ini hanya nama publik MesinPdfTeks; isi terpisah per bagian:
 * MesinPdfTeksDasar, MesinPdfTeksHuruf, MesinPdfTeksAliran, MesinPdfTeksEkstrak.
 * Perbaikan satu bagian cukup membuka berkas bagiannya saja. */
public final class MesinPdfTeks extends MesinPdfTeksEkstrak {
    private MesinPdfTeks() {}
}
