package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Fondasi struktur PDF: parse objek/trailer/kamus dan dekode aliran isi.
 * Diwarisi MesinPdfDekripsi dan MesinPdfTeks. */
/** Berkas ini hanya nama fondasi MesinPdfDasar; isi terpisah per bagian:
 * MesinPdfDasarKamus, MesinPdfDasarParse, MesinPdfDasarAliran.
 * Perbaikan satu bagian cukup membuka berkas bagiannya saja. */
abstract class MesinPdfDasar extends MesinPdfDasarAliran {
}
