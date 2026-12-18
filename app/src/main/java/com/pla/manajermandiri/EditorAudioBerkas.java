package com.pla.manajermandiri;

import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.widget.EditText;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** Bagian muat berkas editor audio: pilih berkas, terima hasil pilihan,
 * muat dan terima PCM hasil dekode. */
abstract class EditorAudioBerkas extends EditorAudioEfekSendiri {
    // ================= muat berkas =================
    void pilihBerkas(int req) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("audio/*");
        // MIME format yang bisa diedit tetapi tidak dikenal
        // pemilih berkas Android (AIFF/AU/CAF/VOC/W64/MKA/dsb),
        // supaya berkasnya tidak abu-abu/tidak bisa dipilih.
        java.util.Set<String> mime = new java.util.HashSet<>();
        mime.add("audio/*");
        for (String ext : com.pla.manajermandiri.mesin.MesinFormatAudio
                .BISA_EDIT) {
            String m = com.pla.manajermandiri.mesin.MesinFormatAudio
                    .mimeDariEkstensi(ext);
            if (m != null) mime.add(m);
        }
        i.putExtra(Intent.EXTRA_MIME_TYPES,
                mime.toArray(new String[0]));
        i.addCategory(Intent.CATEGORY_OPENABLE);
        if (req == REQ_GABUNG) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, req);
    }

    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        if (req == REQ_GABUNG) {
            java.util.List<Uri> daftar = new java.util.ArrayList<>();
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++)
                    daftar.add(data.getClipData().getItemAt(i).getUri());
            } else if (data.getData() != null) {
                daftar.add(data.getData());
            }
            if (daftar.size() < 2) {
                Ui.toast(this, "Pilih minimal 2 berkas audio untuk digabung.");
            } else {
                new AlertDialog.Builder(this)
                        .setTitle("Cara Menggabung")
                        .setItems(new String[]{
                                "Jeda hening 2 detik antar berkas",
                                "Pudar silang (crossfade) 2 detik"},
                                (d, w) -> gabungBanyak(daftar, w == 1))
                        .show();
            }
            return;
        }
        if (data.getData() == null) return;
        Uri uri = data.getData();
        if (req == REQ_UTAMA) {
            new Thread(() -> {
                String nama = namaDariUri(uri);
                File salin = null;
                try {
                    salin = salinUri(uri, nama);
                    DekoderAudio.Hasil h = DekoderAudio.dekode(salin);
                    runOnUiThread(() -> terimaBerkas(h, nama));
                } catch (com.pla.manajermandiri.mesin.MesinDekodeOpsi
                        .PerluKataSandiException e) {
                    File berkasSandi = salin;
                    runOnUiThread(() -> dialogSandiTta(berkasSandi,
                            nama, e.getMessage()));
                } catch (Exception e) {
                    runOnUiThread(() -> Ui.toast(this, "Gagal memuat: " + e.getMessage()));
                }
            }).start();
        }
    }

    String namaDariUri(Uri uri) {
        try (Cursor cur = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cur != null && cur.moveToFirst()) {
                String nama = cur.getString(0);
                if (nama != null && !nama.isEmpty()) return nama;
            }
        } catch (Exception ignored) {}
        String seg = uri.getLastPathSegment();
        return seg != null ? seg : "audio";
    }

    File salinUri(Uri uri, String nama) throws Exception {
        String ext = "";
        int titik = nama.lastIndexOf('.');
        if (titik >= 0) ext = nama.substring(titik);
        File salin = new File(getCacheDir(), "sumber-audio" + ext);
        try (InputStream in = getContentResolver().openInputStream(uri);
             OutputStream o = new FileOutputStream(salin)) {
            if (in == null) throw new Exception("Berkas tidak bisa dibuka");
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        }
        return salin;
    }

    void muatBerkas(File berkas) {
        memuat = true;
        gambar();
        new Thread(() -> {
            try {
                DekoderAudio.Hasil h = DekoderAudio.dekode(berkas);
                runOnUiThread(() -> {
                    terimaBerkas(h, berkas.getName());
                    kunciBerkas = berkas.getAbsolutePath();
                    muatPenanda();
                });
            } catch (com.pla.manajermandiri.mesin.MesinDekodeOpsi
                    .PerluKataSandiException e) {
                runOnUiThread(() -> dialogSandiTta(berkas,
                        berkas.getName(), e.getMessage()));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    memuat = false;
                    gambar();
                    Ui.toast(this, "Gagal memuat: " + e.getMessage());
                });
            }
        }).start();
    }

    /** Minta kata sandi TTA terenkripsi, lalu muat ulang. */
    void dialogSandiTta(File berkas, String nama, String pesan) {
        EditText kolom = new EditText(this);
        kolom.setHint("Kata sandi TTA");
        kolom.setContentDescription("Kata sandi untuk membuka "
                + "berkas TTA ini");
        kolom.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        kolom.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("TTA Terkunci Kata Sandi")
                .setMessage(pesan)
                .setView(kolom)
                .setPositiveButton("Buka", (d, w) -> {
                    char[] sandi = kolom.getText().toString()
                            .toCharArray();
                    memuat = true;
                    gambar();
                    new Thread(() -> {
                        try {
                            DekoderAudio.Hasil h = DekoderAudio
                                    .dekode(berkas, sandi);
                            runOnUiThread(() -> {
                                terimaBerkas(h, nama);
                                kunciBerkas = berkas
                                        .getAbsolutePath();
                                muatPenanda();
                            });
                        } catch (Exception e) {
                            runOnUiThread(() -> {
                                memuat = false;
                                gambar();
                                Ui.toast(this, "Gagal memuat: "
                                        + e.getMessage());
                            });
                        } finally {
                            java.util.Arrays.fill(sandi, '\0');
                        }
                    }).start();
                })
                .setNegativeButton("Batal", (d, w) -> {
                    memuat = false;
                    gambar();
                    Ui.toast(this, "Dibatalkan: TTA terkunci kata "
                            + "sandi, belum dimuat.");
                })
                .show();
    }

    void terimaBerkas(DekoderAudio.Hasil h, String nama) {
        hentikanPutar();
        pcm = h.pcm;
        fs = h.fs;
        namaBerkas = nama;
        judul = nama;
        int titik = judul.lastIndexOf('.');
        if (titik > 0) judul = judul.substring(0, titik);
        memuat = false;
        aliran = null;
        hasilLoudness = "Belum diukur";
        kunciBerkas = nama;
        muatPenanda();
        gambar();
        Ui.toast(this, "Termuat: " + namaBerkas);
    }
}
