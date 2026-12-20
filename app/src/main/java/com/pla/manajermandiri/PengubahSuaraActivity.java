package com.pla.manajermandiri;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Environment;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.pla.manajermandiri.mesin.MesinAudio;
import com.pla.manajermandiri.mesin.MesinBerkas;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pengubah suara: rekam mikrofon (izin runtime diminta dulu), efek
 * Robot/Tupai/Berat/Gema/Asli bisa diputar DAN disimpan semua, nama
 * berkas unik tidak menimpa. Nol pustaka orang lain.
 * Bukan menu Beranda bawaan (persis lama: efek robot/tupai/berat
 * ada di editor audio tab Efek Spesial); layar ini hanya terbuka
 * dari kartu Beranda bila Bos menyalakan sendiri saklar
 * "Tampilkan Menu Pengubah Suara" di Pengaturan, Fitur dan Editor.
 * Jangan tertukar dengan Pemisah Suara.
 */
public class PengubahSuaraActivity extends Activity {
    static final String[] EFEK = {"Robot", "Tupai pitch naik",
            "Berat pitch turun", "Gema", "Asli"};
    static final String[] EFEK_ID = {"robot", "tupai", "berat", "gema", "asli"};
    static final int REQ_IJIN_MIK = 77;

    float[] pcm;
    int fs = 44100;
    TextView info;
    volatile boolean merekam = false;
    String efekTerpilih = "Robot";

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        setTitle("PLA Pengubah Suara");
        Ui.judul(this, isi, "PLA Pengubah Suara");
        info = Ui.teks(this, isi, "Belum ada rekaman. Ketuk Mulai rekam, "
                + "bicara, lalu ketuk Berhenti rekam.");
        Ui.tombol(this, isi, "Mulai rekam", v -> mulaiRekam());
        Ui.tombol(this, isi, "Berhenti rekam", v -> berhentiRekam());
        for (String e : EFEK)
            Ui.tombol(this, isi, "Putar efek " + e, v -> putarEfek(e));
        for (int i = 0; i < EFEK.length; i++) {
            final int idx = i;
            Ui.tombol(this, isi, "Simpan efek " + EFEK[i] + " sebagai WAV",
                    v -> simpan(idx));
        }
        setContentView(Ui.layar(this, isi));
    }

    void mulaiRekam() {
        if (merekam) {
            Ui.toast(this, "Sedang merekam. Ketuk Berhenti rekam bila selesai.");
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            info.setText("Izin mikrofon belum diberikan. Izinkan pada "
                    + "permintaan yang muncul, lalu rekaman dimulai.");
            requestPermissions(
                    new String[]{Manifest.permission.RECORD_AUDIO}, REQ_IJIN_MIK);
            return;
        }
        rekam();
    }

    public void onRequestPermissionsResult(int req, String[] izin, int[] hasil) {
        super.onRequestPermissionsResult(req, izin, hasil);
        if (req != REQ_IJIN_MIK) return;
        if (hasil.length > 0 && hasil[0] == PackageManager.PERMISSION_GRANTED) {
            rekam();
        } else {
            info.setText("Izin mikrofon ditolak, jadi belum bisa merekam. "
                    + "Ketuk Mulai rekam dan izinkan mikrofon untuk merekam.");
            Ui.toast(this, "Izin mikrofon ditolak, rekaman tidak dimulai");
        }
    }

    void berhentiRekam() {
        if (!merekam) {
            Ui.toast(this, "Belum merekam. Ketuk Mulai rekam dulu.");
            return;
        }
        merekam = false;
        info.setText("Menghentikan rekaman...");
    }

    void rekam() {
        merekam = true;
        info.setText("Merekam, ketuk Berhenti rekam bila selesai");
        new Thread(() -> {
            AudioRecord r = null;
            try {
                int minBuf = AudioRecord.getMinBufferSize(fs,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT);
                if (minBuf <= 0) throw new Exception(
                        "mikrofon tidak mendukung laju rekam ini");
                r = new AudioRecord(MediaRecorder.AudioSource.MIC, fs,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        Math.max(minBuf, 8192));
                if (r.getState() != AudioRecord.STATE_INITIALIZED)
                    throw new Exception("mikrofon tidak siap, mungkin "
                            + "sedang dipakai aplikasi lain");
                List<Float> sampel = new ArrayList<>();
                short[] buf = new short[2048];
                r.startRecording();
                while (merekam) {
                    int n = r.read(buf, 0, buf.length);
                    if (n < 0) throw new Exception(
                            "membaca mikrofon gagal (kode " + n + ")");
                    for (int i = 0; i < n; i++) sampel.add(buf[i] / 32768f);
                }
                pcm = new float[sampel.size() * 2];
                for (int i = 0; i < sampel.size(); i++) {
                    pcm[i * 2] = sampel.get(i);
                    pcm[i * 2 + 1] = sampel.get(i);
                }
                final double detik = pcm.length / 2.0 / fs;
                runOnUiThread(() -> {
                    String teks = "Rekaman selesai, durasi "
                            + String.format(Locale.US, "%.1f", detik)
                            + " detik. Ketuk Putar efek untuk mendengar, "
                            + "atau Simpan efek untuk menyimpan.";
                    info.setText(teks);
                    Ui.toast(this, teks);
                });
            } catch (Exception e) {
                merekam = false;
                runOnUiThread(() -> {
                    String teks = "Rekam gagal: " + e.getMessage();
                    info.setText(teks);
                    Ui.toast(this, teks);
                });
            } finally {
                if (r != null) {
                    try { r.stop(); } catch (Exception ignored) {}
                    r.release();
                }
            }
        }).start();
    }

    float[] terapkan(String efek) {
        switch (efek) {
            case "Robot": return MesinAudio.phaser(pcm, fs, 0.4);
            case "Tupai pitch naik": return MesinAudio.pitchFaktor(pcm, fs, 1.5);
            case "Berat pitch turun": return MesinAudio.pitchFaktor(pcm, fs, 0.8);
            case "Gema": return MesinAudio.gemaRuangan(pcm, fs, 1.6, 20, 6500, 0.35);
            default: return pcm;
        }
    }

    void putarEfek(String efek) {
        if (pcm == null || pcm.length == 0) {
            Ui.toast(this, "Belum ada rekaman. Rekam dulu, lalu putar efeknya.");
            return;
        }
        efekTerpilih = efek;
        info.setText("Memutar efek " + efek);
        new Thread(() -> {
            try {
                float[] hasil = terapkan(efek);
                AudioTrack t = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA).build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setSampleRate(fs)
                                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                                .build())
                        .setBufferSizeInBytes(Math.max(4096, hasil.length * 4))
                        .setTransferMode(AudioTrack.MODE_STATIC).build();
                t.write(hasil, 0, hasil.length, AudioTrack.WRITE_BLOCKING);
                t.play();
                try {
                    Thread.sleep(hasil.length / 2 * 1000L / fs + 300);
                } catch (Exception ignored) {}
                t.release();
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this,
                        "Putar efek gagal: " + e.getMessage()));
            }
        }).start();
    }

    void simpan(int idx) {
        if (pcm == null || pcm.length == 0) {
            Ui.toast(this, "Belum ada rekaman. Rekam dulu, lalu simpan efeknya.");
            return;
        }
        final String efek = EFEK[idx];
        new Thread(() -> {
            try {
                File folder = new File(
                        Environment.getExternalStorageDirectory(), "PlaMandiri");
                if (!folder.exists() && !folder.mkdirs())
                    throw new Exception("folder PlaMandiri tidak bisa dibuat");
                File tujuan = new File(folder, "suara-" + EFEK_ID[idx] + "-"
                        + System.currentTimeMillis() + ".wav");
                Files.write(tujuan.toPath(),
                        MesinBerkas.tulisWav(terapkan(efek), fs, 16));
                Ui.daftarkanMedia(this, tujuan);
                runOnUiThread(() -> {
                    String teks = "Efek " + efek + " tersimpan di "
                            + tujuan.getAbsolutePath();
                    info.setText(teks);
                    Ui.toast(this, teks);
                    Ui.nadaSelesai(this, Ui.NADA_EDITOR_AUDIO);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this,
                        "Simpan gagal: " + e.getMessage()));
            }
        }).start();
    }
}
