package com.pla.manajermandiri;
import android.app.Activity;
import android.media.*;
import android.os.Bundle;
import android.os.Environment;
import android.widget.*;
import com.pla.manajermandiri.mesin.*;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
/** Pengubah suara: rekam mikrofon, efek robot/tupai/berat/gema, simpan WAV. */
public class PengubahSuaraActivity extends Activity {
    float[] pcm; int fs = 44100;
    TextView info;
    volatile boolean merekam = false;
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "Pengubah Suara");
        info = Ui.teks(this, isi, "Belum ada rekaman");
        Ui.tombol(this, isi, "Mulai rekam", v -> rekam());
        Ui.tombol(this, isi, "Berhenti rekam", v -> merekam = false);
        String[] efek = {"Robot", "Tupai pitch naik", "Berat pitch turun", "Gema", "Asli"};
        for (String e : efek)
            Ui.tombol(this, isi, "Putar efek " + e, v -> putarEfek(e));
        Ui.tombol(this, isi, "Simpan efek Robot sebagai WAV", v -> simpan());
        setContentView(Ui.layar(this, isi));
    }
    void rekam() {
        merekam = true;
        info.setText("Merekam, ketuk Berhenti rekam bila selesai");
        new Thread(() -> {
            int minBuf = AudioRecord.getMinBufferSize(fs, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            AudioRecord r = new AudioRecord(MediaRecorder.AudioSource.MIC, fs,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(minBuf, 8192));
            List<Float> sampel = new ArrayList<>();
            short[] buf = new short[2048];
            r.startRecording();
            while (merekam) {
                int n = r.read(buf, 0, buf.length);
                for (int i = 0; i < n; i++) sampel.add(buf[i] / 32768f);
            }
            r.stop(); r.release();
            pcm = new float[sampel.size() * 2];
            for (int i = 0; i < sampel.size(); i++) {
                pcm[i * 2] = sampel.get(i); pcm[i * 2 + 1] = sampel.get(i);
            }
            runOnUiThread(() -> info.setText("Rekaman " + (pcm.length / 2 / fs) + " detik"));
        }).start();
    }
    float[] terapkan(String efek) {
        switch (efek) {
            case "Robot": return MesinAudio.robot(pcm, fs, 50);
            case "Tupai pitch naik": return MesinAudio.pitch(pcm, fs, 7);
            case "Berat pitch turun": return MesinAudio.pitch(pcm, fs, -7);
            case "Gema": return MesinAudio.gema(pcm, fs, 200, 0.5, 0.6);
            default: return pcm;
        }
    }
    void putarEfek(String efek) {
        if (pcm == null) { Ui.toast(this, "Rekam dulu"); return; }
        new Thread(() -> {
            float[] hasil = terapkan(efek);
            AudioTrack t = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(fs)
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                    .setBufferSizeInBytes(hasil.length * 4)
                    .setTransferMode(AudioTrack.MODE_STATIC).build();
            t.write(hasil, 0, hasil.length, AudioTrack.WRITE_BLOCKING);
            t.play();
            try { Thread.sleep(hasil.length / 2 * 1000L / fs + 300); } catch (Exception ignored) {}
            t.release();
        }).start();
    }
    void simpan() {
        if (pcm == null) { Ui.toast(this, "Rekam dulu"); return; }
        new Thread(() -> {
            try {
                File folder = new File(Environment.getExternalStorageDirectory(), "PlaMandiri");
                folder.mkdirs();
                File tujuan = new File(folder, "suara-robot.wav");
                Files.write(tujuan.toPath(),
                        MesinBerkas.tulisWav(MesinAudio.robot(pcm, fs, 50), fs, 16));
                runOnUiThread(() -> {
                    Ui.toast(this, "Tersimpan " + tujuan.getAbsolutePath());
                    Ui.nadaSelesai(this);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
            }
        }).start();
    }
}
