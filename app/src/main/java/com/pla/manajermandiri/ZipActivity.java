package com.pla.manajermandiri;

import android.app.Activity;
import android.os.Bundle;

/**
 * Layar ZIP terpisah sudah dibuang: persis pla-Manager lama, ZIP
 * dikerjakan dari menu berkas (Ekstrak ZIP / Lihat Isi ZIP / Jadikan
 * ZIP / Ekstrak Arsip di BerkasActivity lewat MesinBerkas dan
 * MesinArsip). Activity ini hanya menutup dirinya sendiri bila
 * masih ada yang membukanya.
 *
 * Sudah tidak didaftarkan di AndroidManifest.xml; berkas ini
 * sendiri tidak dihapus.
 */
public class ZipActivity extends Activity {
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        finish();
    }
}
