package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.OutputStream;

/** Saringan aliran di rantai penyandi 7z (Delta, BCJ x86, BCJ IA64). */
abstract class Saringan7z extends OutputStream {
    final OutputStream tujuan;
    Saringan7z(OutputStream tujuan) { this.tujuan = tujuan; }
    void selesai() throws IOException { tujuan.flush(); }
}
