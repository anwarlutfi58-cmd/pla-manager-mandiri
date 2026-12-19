package com.pla.manajermandiri;

import android.content.ContentValues;
import android.content.Intent;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import com.pla.manajermandiri.mesin.MesinAudio;
import com.pla.manajermandiri.mesin.MesinMp3;
import java.io.File;
import java.nio.file.Files;

/** Bagian Jadikan Nada Dering editor audio. */
abstract class EditorAudioNadaDering extends EditorAudioPenanda {
    // ================= Jadikan Nada Dering =================
    void jadikanNadaDering() {
        if (pcm == null) { Ui.toast(this, "Pilih berkas dulu"); return; }
        Ui.toast(this, "Membuat nada dering...");
        // Potret keadaan di utas layar, sama seperti ekspor:
        // utas latar tidak membaca keadaan hidup di tengah jalan.
        final Potret potret = potretKeadaan();
        final float[] sumber = pcm;
        final int fsSumber = fs;
        final String judulSnap = judul;
        final int mutuSnap = mutuEkspor;
        new Thread(() -> {
            try {
                Hasil h = proses(sumber, fsSumber, false, potret, null);
                float[] siap = h.fs == 44100 ? h.pcm
                        : MesinAudio.resampleBerkualitas(h.pcm, h.fs, 44100);
                if (h.adaAlat || h.fs != 44100)
                    siap = MesinAudio.penahanPuncak(siap, MesinAudio.LANGIT_AMAN);
                int mutu = Math.max(10, Math.min(100, mutuSnap));
                byte[] mp3 = MesinMp3.enkode(siap, 44100, kbpsMp3(192 * mutu / 100));
                if (mp3.length == 0) throw new Exception("Hasil nada dering kosong");
                File folder = Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_RINGTONES);
                if (!folder.exists() && !folder.mkdirs())
                    throw new Exception("Folder Ringtones tidak bisa dibuat");
                String dasar = namaAman(judulSnap.isEmpty() ? "Audio" : judulSnap)
                        + " Mastering 192 kbps";
                File tujuan = berkasUnik(folder, dasar, ".mp3");
                Files.write(tujuan.toPath(), mp3);
                runOnUiThread(() -> pasangNadaDering(tujuan));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this,
                        "Nada dering gagal: " + e.getMessage()));
            }
        }).start();
    }

    void pasangNadaDering(File berkas) {
        if (!Settings.System.canWrite(this)) {
            Ui.toast(this, "Nada dering dibuat di folder Ringtones. Untuk "
                    + "memasang, izinkan ubah pengaturan sistem.");
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception ignored) {}
            return;
        }
        try {
            ContentValues nilai = new ContentValues();
            nilai.put(MediaStore.Audio.Media.DATA, berkas.getAbsolutePath());
            nilai.put(MediaStore.Audio.Media.TITLE,
                    berkas.getName().replace(".mp3", ""));
            nilai.put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg");
            nilai.put(MediaStore.Audio.Media.IS_RINGTONE, true);
            nilai.put(MediaStore.Audio.Media.IS_NOTIFICATION, false);
            nilai.put(MediaStore.Audio.Media.IS_ALARM, false);
            nilai.put(MediaStore.Audio.Media.IS_MUSIC, false);
            Uri uri = getContentResolver().insert(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, nilai);
            if (uri == null) throw new Exception("MediaStore menolak berkas");
            RingtoneManager.setActualDefaultRingtoneUri(this,
                    RingtoneManager.TYPE_RINGTONE, uri);
            Ui.toast(this, "Nada dering dibuat dan DIPASANG sebagai nada "
                    + "dering utama.");
            Ui.nadaSelesai(this, Ui.NADA_EDITOR_AUDIO);
        } catch (Exception e) {
            Ui.toast(this, "Berkas tersimpan di Ringtones/" + berkas.getName()
                    + ", tapi memasang nada dering gagal: " + e.getMessage());
        }
    }
}
