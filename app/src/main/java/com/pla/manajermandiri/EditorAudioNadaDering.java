package com.pla.manajermandiri;

import android.content.ContentValues;
import android.content.Intent;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import com.pla.manajermandiri.mesin.MesinAliran;
import com.pla.manajermandiri.mesin.MesinAudio;
import com.pla.manajermandiri.mesin.MesinSumberPcm;
import com.pla.manajermandiri.mesin.MesinMp3;
import java.io.File;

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
            MesinSumberPcm.BerkasMentah mentah = null;
            MesinSumberPcm.BerkasMentah mentah44 = null;
            try {
                // Render bertahap sama seperti ekspor/pratinjau.
                MesinAliran.Parameter par = buatParameterDari(potret);
                int fsRender = fsSumberEfektif(potret, fsSumber);
                par.targetFs = fsRender != fsSumber ? fsRender : 0;
                MesinAliran aliran = new MesinAliran(
                        MesinSumberPcm.dariArray(sumber), fsSumber);
                aliran.aturParameter(par);
                aliran.mulaiDari(0);
                mentah = new MesinSumberPcm.BerkasMentah(
                        new File(getCacheDir(), "nada-dering.raw"));
                mentah.mulaiTulis();
                float[] buf = new float[8192 * 2];
                int n;
                while ((n = aliran.isiBlok(buf, 8192)) > 0)
                    mentah.tulis(buf, n);
                mentah.selesaiTulis();
                if (mentah.totalFrame() == 0)
                    throw new Exception("Hasil nada dering kosong");
                MesinSumberPcm.Sumber siap = mentah;
                if (fsRender != 44100) {
                    mentah44 = new MesinSumberPcm.BerkasMentah(
                            new File(getCacheDir(), "nada-dering-44100.raw"));
                    MesinSumberPcm.resampleKeBerkas(mentah, fsRender,
                            44100, mentah44, null);
                    siap = mentah44;
                }
                double[] pr = MesinSumberPcm.puncakRms(siap);
                double gain = pr[0] > MesinAudio.LANGIT_AMAN
                        ? MesinAudio.LANGIT_AMAN / pr[0] : 1.0;
                int mutu = Math.max(10, Math.min(100, mutuSnap));
                File folder = Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_RINGTONES);
                if (!folder.exists() && !folder.mkdirs())
                    throw new Exception("Folder Ringtones tidak bisa dibuat");
                String dasar = namaAman(judulSnap.isEmpty() ? "Audio" : judulSnap)
                        + " Mastering 192 kbps";
                File tujuan = berkasUnik(folder, dasar, ".mp3");
                MesinMp3.enkodeAliran(MesinSumberPcm.gain(siap, gain),
                        44100, kbpsMp3(192 * mutu / 100), tujuan, null);
                if (!tujuan.isFile() || tujuan.length() == 0)
                    throw new Exception("Hasil nada dering kosong");
                runOnUiThread(() -> pasangNadaDering(tujuan));
            } catch (Throwable e) {
                String sebab = e instanceof OutOfMemoryError
                        ? "memori kerja aplikasi tidak cukup (bukan ruang "
                                + "penyimpanan)"
                        : String.valueOf(e.getMessage());
                runOnUiThread(() -> Ui.toast(this,
                        "Nada dering gagal: " + sebab));
            } finally {
                if (mentah != null) {
                    mentah.tutup();
                    if (mentah.berkas().exists()
                            && !mentah.berkas().delete())
                        mentah.berkas().deleteOnExit();
                }
                if (mentah44 != null) {
                    mentah44.tutup();
                    if (mentah44.berkas().exists()
                            && !mentah44.berkas().delete())
                        mentah44.berkas().deleteOnExit();
                }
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
