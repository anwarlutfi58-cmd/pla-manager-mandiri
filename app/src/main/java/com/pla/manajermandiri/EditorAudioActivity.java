package com.pla.manajermandiri;

import android.app.Activity;
import android.content.Intent;
import android.media.*;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.widget.*;
import com.pla.manajermandiri.mesin.*;
import java.io.*;
import java.nio.file.Files;

/** Editor audio mandiri: tiap alat centang sendiri, kolom langsung berlaku,
 *  pratinjau real time, ekspor WAV/M4A berisi sungguhan. */
public class EditorAudioActivity extends Activity {
    float[] pcm; int fs = 44100; String judul = "";
    TextView info;
    CheckBox cVolume, cEq, cBass, cXo, cGema, cPitch, cTempo, cMaster, cFade;
    EditText kVolume, kBass, kPitch, kTempo, kPotongAwal, kPotongAkhir;
    EditText[] kEq = new EditText[5], kXoF = new EditText[4], kXoV = new EditText[4];
    volatile boolean memutar = false;
    int bitrateMp3 = 192;
    Button tombolBitrateMp3;
    Thread utasPutar;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "Editor Audio");
        info = Ui.teks(this, isi, "Belum ada berkas");
        Ui.tombol(this, isi, "Pilih berkas audio", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.setType("audio/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i, 10);
        });
        cVolume = Ui.centang(this, isi, "Aktifkan Volume");
        kVolume = Ui.kolom(this, isi, "Volume", "0", "dB", null);
        cEq = Ui.centang(this, isi, "Aktifkan Equalizer");
        String[] namaEq = {"Rendah 60 Hz", "250 Hz", "Menengah 1000 Hz", "4000 Hz", "Tinggi 12000 Hz"};
        for (int i = 0; i < 5; i++) kEq[i] = Ui.kolom(this, isi, "EQ " + namaEq[i], "0", "dB", null);
        cBass = Ui.centang(this, isi, "Aktifkan Bass");
        kBass = Ui.kolom(this, isi, "Bass", "0", "dB", null);
        cXo = Ui.centang(this, isi, "Aktifkan Crossover 4-Way");
        String[] way = {"1W Subwoofer 20-120 Hz", "2W Bass 60-250 Hz",
                "3W Menengah 300-950 Hz", "4W Tinggi 1000-20000 Hz"};
        for (int i = 0; i < 4; i++) {
            kXoF[i] = Ui.kolom(this, isi, "Frekuensi " + way[i], "0", "persen", null);
            kXoV[i] = Ui.kolom(this, isi, "Volume " + way[i], "0", "persen", null);
        }
        Ui.tombol(this, isi, "Segarkan crossover", v -> {
            for (int i = 0; i < 4; i++) { kXoF[i].setText("0"); kXoV[i].setText("0"); }
            Ui.toast(this, "Crossover nol semua");
        });
        cGema = Ui.centang(this, isi, "Aktifkan Gema");
        cPitch = Ui.centang(this, isi, "Aktifkan Pitch");
        kPitch = Ui.kolom(this, isi, "Pitch", "0", "semitone", null);
        cTempo = Ui.centang(this, isi, "Aktifkan Tempo");
        kTempo = Ui.kolom(this, isi, "Tempo", "100", "persen", null);
        cFade = Ui.centang(this, isi, "Aktifkan Fade masuk keluar 2 detik");
        cMaster = Ui.centang(this, isi, "Aktifkan Mastering");
        kPotongAwal = Ui.kolom(this, isi, "Potong mulai", "0", "detik", null);
        kPotongAkhir = Ui.kolom(this, isi, "Potong akhir, 0 sampai habis", "0", "detik", null);
        Ui.tombol(this, isi, "Putar pratinjau real time", v -> putar());
        Ui.tombol(this, isi, "Berhenti", v -> memutar = false);
        Ui.tombol(this, isi, "Ekspor WAV 16-bit", v -> ekspor("wav"));
        Ui.tombol(this, isi, "Ekspor M4A", v -> ekspor("m4a"));
        tombolBitrateMp3 = Ui.tombol(this, isi, "Bitrate MP3: 192 kbps", v -> {
            int[] pilihan = {128, 160, 192, 224, 256, 320};
            int kini = 0;
            for (int i = 0; i < pilihan.length; i++) if (pilihan[i] == bitrateMp3) kini = i;
            bitrateMp3 = pilihan[(kini + 1) % pilihan.length];
            tombolBitrateMp3.setText("Bitrate MP3: " + bitrateMp3 + " kbps");
            tombolBitrateMp3.setContentDescription("Bitrate MP3: " + bitrateMp3 + " kbps");
        });
        Ui.tombol(this, isi, "Ekspor MP3", v -> ekspor("mp3"));
        setContentView(Ui.layar(this, isi));
    }
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 10 || res != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        new Thread(() -> {
            try {
                File salin = new File(getCacheDir(), "sumber-audio");
                try (InputStream in = getContentResolver().openInputStream(uri);
                     OutputStream o = new FileOutputStream(salin)) {
                    byte[] buf = new byte[8192]; int n;
                    while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
                }
                DekoderAudio.Hasil h = DekoderAudio.dekode(salin);
                pcm = h.pcm; fs = h.fs;
                judul = uri.getLastPathSegment();
                runOnUiThread(() -> info.setText("Termuat: " + judul + ", "
                        + (pcm.length / 2 / fs) + " detik, " + fs + " Hz"));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal memuat: " + e.getMessage()));
            }
        }).start();
    }
    float[] proses() {
        float[] cur = MesinAudio.potong(pcm, fs,
                Ui.nilai(kPotongAwal, 0), Ui.nilai(kPotongAkhir, 0));
        if (cTempo.isChecked()) cur = MesinAudio.tempo(cur, fs, Ui.nilai(kTempo, 100));
        if (cPitch.isChecked()) cur = MesinAudio.pitch(cur, fs, Ui.nilai(kPitch, 0));
        if (cEq.isChecked()) {
            double[] db = new double[5];
            for (int i = 0; i < 5; i++) db[i] = Ui.nilai(kEq[i], 0);
            cur = MesinAudio.equalizer(cur, fs, db);
        }
        if (cBass.isChecked()) cur = MesinAudio.bassBoost(cur, fs, Ui.nilai(kBass, 0));
        if (cXo.isChecked()) {
            double[] f = new double[4], v = new double[4];
            for (int i = 0; i < 4; i++) { f[i] = Ui.nilai(kXoF[i], 0); v[i] = Ui.nilai(kXoV[i], 0); }
            cur = MesinAudio.crossover(cur, fs, f, v);
        }
        if (cGema.isChecked()) cur = MesinAudio.gema(cur, fs, 250, 0.4, 0.5);
        if (cFade.isChecked()) cur = MesinAudio.fade(cur, fs, 2, 2);
        if (cVolume.isChecked()) cur = MesinAudio.volume(cur, Ui.nilai(kVolume, 0));
        if (cMaster.isChecked()) cur = MesinAudio.mastering(cur, -14, -1);
        return cur;
    }
    void putar() {
        if (pcm == null) { Ui.toast(this, "Pilih berkas dulu"); return; }
        memutar = false;
        if (utasPutar != null) try { utasPutar.join(300); } catch (Exception ignored) {}
        memutar = true;
        utasPutar = new Thread(() -> {
            float[] hasil = proses();
            int minBuf = AudioTrack.getMinBufferSize(fs, AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_FLOAT);
            AudioTrack t = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(fs)
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                    .setBufferSizeInBytes(Math.max(minBuf, fs * 4))
                    .setTransferMode(AudioTrack.MODE_STREAM).build();
            t.play();
            int pos = 0, blok = 4096;
            while (memutar && pos < hasil.length) {
                int ambil = Math.min(blok, hasil.length - pos);
                t.write(hasil, pos, ambil, AudioTrack.WRITE_BLOCKING);
                pos += ambil;
                // real time: proses ulang dari posisi sama bila kolom berubah
                float[] baru = proses();
                if (baru.length == hasil.length) hasil = baru;
            }
            t.stop(); t.release();
        });
        utasPutar.start();
    }
    void ekspor(String format) {
        if (pcm == null) { Ui.toast(this, "Pilih berkas dulu"); return; }
        new Thread(() -> {
            try {
                float[] hasil = proses();
                File folder = new File(Environment.getExternalStorageDirectory(), "PlaMandiri");
                folder.mkdirs();
                File tujuan = new File(folder, "hasil-edit." + format);
                if (format.equals("wav"))
                    Files.write(tujuan.toPath(), MesinBerkas.tulisWav(hasil, fs, 16));
                else if (format.equals("mp3")) {
                    int fsMp3 = (fs == 32000 || fs == 44100 || fs == 48000) ? fs : 44100;
                    float[] pcmMp3 = fsMp3 == fs ? hasil : MesinAudio.resample(hasil, fs, fsMp3);
                    byte[] mp3 = MesinMp3.enkode(pcmMp3, fsMp3, bitrateMp3);
                    if (mp3.length == 0) throw new IOException("Hasil MP3 kosong");
                    Files.write(tujuan.toPath(), mp3);
                } else DekoderAudio.encodeM4a(hasil, fs, 192000, tujuan);
                long ukuran = tujuan.length();
                runOnUiThread(() -> {
                    Ui.toast(this, "Tersimpan " + tujuan.getAbsolutePath() + ", " + ukuran + " byte");
                    Ui.nadaSelesai(this);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Ekspor gagal: " + e.getMessage()));
            }
        }).start();
    }
    protected void onDestroy() { memutar = false; super.onDestroy(); }
}
