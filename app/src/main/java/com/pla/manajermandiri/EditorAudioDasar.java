package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.view.ViewGroup;
import com.pla.manajermandiri.mesin.MesinAudio;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/** Bagian dasar editor audio: field/keadaan alat, nilai awal kolom,
 * kerangka tampilan dan kontrol bersama (centang/kolom/tombol pilihan).
 * Nilai awal dan label bersama di berkas ini. Kelas induk EditorAudioActivity. */
/** Bagian kerangka tampilan editor audio: gambar layar dan kontrol
 * bersama (centang/kolom/tombol pilihan/dialog waktu/loudness).
 * Keadaan dan jembatan di EditorAudioDasarKeadaan.
 * Kelas induk EditorAudioActivity, bukan kelas tersendiri. */
abstract class EditorAudioDasar extends EditorAudioDasarKeadaan {
    // ================= tampilan =================
    void gambar() {
        // Susunan: kepala nama berkas + tombol Putar, deretan
        // alat + tab (gulir), lalu footer Proses & Simpan Audio
        // menempel di bawah. Putar real time seluruh berkas,
        // tanpa centang contoh 60 detik.
        LinearLayout akar = new LinearLayout(this);
        akar.setOrientation(LinearLayout.VERTICAL);
        LinearLayout kepala = new LinearLayout(this);
        kepala.setOrientation(LinearLayout.HORIZONTAL);
        int padKepala = Ui.dp(this, 16);
        kepala.setPadding(padKepala, padKepala, padKepala, Ui.dp(this, 8));
        teksNama = new TextView(this);
        teksNama.setText(namaBerkas.isEmpty() ? "Nama File" : namaBerkas);
        teksNama.setTextSize(16);
        teksNama.setTypeface(teksNama.getTypeface(),
                android.graphics.Typeface.BOLD);
        teksNama.setMaxLines(1);
        teksNama.setEllipsize(android.text.TextUtils.TruncateAt.END);
        teksNama.setContentDescription(teksNama.getText());
        kepala.addView(teksNama, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tombolPutar = new Button(this);
        WarnaAksen.terapkan(this, tombolPutar);
        Ui.rapikanTombol(this, tombolPutar);
        perbaruiLabel(tombolPutar, (memutar && !jeda) ? "Jeda" : "Putar");
        tombolPutar.setOnClickListener(v -> putarAtauJeda());
        kepala.addView(tombolPutar);
        akar.addView(kepala);

        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        int padIsi = Ui.dp(this, 16);
        isi.setPadding(padIsi, Ui.dp(this, 8), padIsi, padIsi);
        teksInfo = Ui.teks(this, isi, infoBerkas());
        if (pcm == null && !memuat) {
            Ui.tombol(this, isi, "Pilih berkas audio", v -> pilihBerkas(REQ_UTAMA));
        }
        // Deretan alat + tab PERSIS lama: satu baris mendatar yang
        // bisa digeser menyamping, tombol setinggi 48dp selebar
        // labelnya, teks 14sp (tab lama TabLayout gulir 14sp,
        // tombol alat lama 48dp jarak 8dp). Dulu alat dan 13 tab
        // bertumpuk selebar layar sehingga editor terlihat besar.
        LinearLayout deretAlat = deretMendatar(isi);
        Button bGabung = tombolDeret(deretAlat, "Gabung Berkas Audio",
                v -> mulaiGabung());
        bGabung.setContentDescription("Gabung berkas audio");
        Button bPenanda = tombolDeret(deretAlat, "Penanda Titik Waktu",
                v -> dialogPenanda());
        bPenanda.setContentDescription("Penanda titik waktu");
        Button bDering = tombolDeret(deretAlat, "Jadikan Nada Dering",
                v -> jadikanNadaDering());
        bDering.setContentDescription(
                "Jadikan nada dering dengan semua efek aktif");
        Button bXo = tombolDeret(deretAlat, "Crossover 4-Way",
                v -> dialogCrossover());
        bXo.setContentDescription("Crossover 4-Way");
        if (tabTerbuka < 0) {
            LinearLayout deretTab = deretMendatar(isi);
            for (int i = 0; i < NAMA_TAB.length; i++) {
                final int idx = i;
                tombolDeret(deretTab, NAMA_TAB[i],
                        v -> { tabTerbuka = idx; gambar(); });
            }
        } else {
            Ui.tombol(this, isi, "Kembali", v -> { tabTerbuka = -1; gambar(); });
            Ui.judul(this, isi, NAMA_TAB[tabTerbuka]);
            gambarTab(isi, tabTerbuka);
        }
        ScrollView gulir = new ScrollView(this);
        gulir.addView(isi);
        akar.addView(gulir, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        int padFooter = Ui.dp(this, 16);
        footer.setPadding(padFooter, Ui.dp(this, 8), padFooter, padFooter);
        Ui.tombol(this, footer, "Proses & Simpan Audio", v -> dialogEkspor());
        akar.addView(footer);
        setContentView(akar);
    }

    String infoBerkas() {
        if (memuat) return "Memuat berkas...";
        if (pcm == null) return "Pilih berkas audio untuk mulai mengedit.";
        long detik = pcm.length / 2 / Math.max(1, fs);
        return "Durasi " + detik + " detik, " + fs + " Hz, stereo.";
    }

    /** Baris mendatar bisa digeser menyamping (deretan alat/tab lama). */
    LinearLayout deretMendatar(LinearLayout isi) {
        HorizontalScrollView gulir = new HorizontalScrollView(this);
        gulir.setHorizontalScrollBarEnabled(false);
        LinearLayout deret = new LinearLayout(this);
        deret.setOrientation(LinearLayout.HORIZONTAL);
        deret.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        gulir.addView(deret);
        isi.addView(gulir, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return deret;
    }

    Button tombolDeret(LinearLayout deret, String label,
                       android.view.View.OnClickListener klik) {
        Button b = new Button(this);
        b.setText(label);
        b.setContentDescription(label);
        WarnaAksen.terapkan(this, b);
        Ui.rapikanTombol(this, b);
        b.setOnClickListener(klik);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 48));
        lp.rightMargin = Ui.dp(this, 8);
        deret.addView(b, lp);
        return b;
    }

    CheckBox centang(LinearLayout isi, String kunci, String label) {
        CheckBox cb = Ui.centang(this, isi, label);
        cb.setOnCheckedChangeListener((v, on) -> {
            // Tanpa ", tercentang" di contentDescription: TalkBack
            // mengumumkan keadaan kotak dari widgetnya sendiri,
            // menambahkannya membuat keadaan terbaca dobel (dan
            // menimpa keterangan khusus seperti penstabil).
            stateCentang.put(kunci, on);
            if (kunci.equals("tab_nada") && !on) {
                // Mematikan = kembali normal 100 (Bos 20 Des 2026):
                // nilai nada dan kecepatan direset, kolomnya ditulis
                // ulang tanpa menyalakan tabnya lagi.
                stateNilai.put("nada", 100.0);
                stateNilai.put("kecepatan", 100.0);
                abaikanKolomNada = true;
                android.widget.EditText kn = kolomNilai.get("nada");
                if (kn != null) kn.setText("100");
                android.widget.EditText kk = kolomNilai.get("kecepatan");
                if (kk != null) kk.setText("100");
                abaikanKolomNada = false;
                v.announceForAccessibility("Nada dan kecepatan mati, "
                        + "kembali normal 100");
            }
            tandaiKotor();
        });
        cb.setChecked(c(kunci));
        kotakCentang.put(kunci, cb);
        return cb;
    }

    EditText kolom(LinearLayout isi, String kunci, String label, String satuan) {
        EditText e = Ui.kolom(this, isi, label, fmt(n(kunci)), satuan, v -> {
            if (abaikanKolomNada && (kunci.equals("kecepatan")
                    || kunci.equals("nada")))
                return;
            stateNilai.put(kunci, v);
            // Persis lama: mengubah nada/kecepatan otomatis mencentang
            // kotak pengaktifnya dan mengumumkannya lewat TalkBack.
            if (kunci.equals("kecepatan") || kunci.equals("nada")) {
                // Mengubah kolom = mengaktifkan alatnya, selalu,
                // dan keadaan ini bertahan saat tab ditutup/pindah
                // (stateCentang tidak ikut hilang bersama tampilan).
                boolean sebelumnyaMati = !c("tab_nada");
                stateCentang.put("tab_nada", true);
                CheckBox cb = kotakCentang.get("tab_nada");
                if (cb != null && sebelumnyaMati) {
                    cb.setChecked(true);
                    cb.announceForAccessibility("Nada dan Kecepatan aktif");
                }
            }
            tandaiKotor();
        });
        kolomNilai.put(kunci, e);
        return e;
    }

    static String fmt(double v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e7)
            return String.valueOf((long) v);
        String s = String.format(Locale.US, "%.4f", v);
        while (s.contains(".") && (s.endsWith("0") || s.endsWith(".")))
            s = s.substring(0, s.length() - 1);
        return s;
    }

    Button tombolPilihan(LinearLayout isi, String label, ViewKlik klik) {
        Button b = Ui.tombol(this, isi, label, v -> klik.klik((Button) v));
        return b;
    }

    interface ViewKlik { void klik(Button b); }

    void perbaruiLabel(Button b, String label) {
        b.setText(label);
        b.setContentDescription(label);
    }

    static String formatJam(double detik) {
        long s = Math.max(0, Math.round(detik));
        return String.format(Locale.US, "%02d:%02d:%02d",
                s / 3600, (s % 3600) / 60, s % 60);
    }

    /** Pemilih waktu persis lama: kolom Jam : Menit : Detik, Simpan/Batal. */
    void dialogPilihWaktu(String judul, String kunci, Button tombol) {
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(48, 24, 48, 0);
        long total = Math.max(0, Math.round(n(kunci)));
        EditText eJam = new EditText(this);
        eJam.setHint("Jam");
        eJam.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        eJam.setText(String.format(Locale.US, "%02d", total / 3600));
        eJam.setContentDescription("Kolom Jam");
        isi.addView(eJam);
        EditText eMenit = new EditText(this);
        eMenit.setHint("Menit");
        eMenit.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        eMenit.setText(String.format(Locale.US, "%02d", (total % 3600) / 60));
        eMenit.setContentDescription("Kolom Menit");
        isi.addView(eMenit);
        EditText eDetik = new EditText(this);
        eDetik.setHint("Detik");
        eDetik.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        eDetik.setText(String.format(Locale.US, "%02d", total % 60));
        eDetik.setContentDescription("Kolom Detik");
        isi.addView(eDetik);
        new AlertDialog.Builder(this).setTitle(judul).setView(isi)
                .setPositiveButton("Simpan", (d, w) -> {
                    int jam = angkaAman(eJam), menit = angkaAman(eMenit),
                            detik = angkaAman(eDetik);
                    double nilai = jam * 3600.0 + menit * 60.0 + detik;
                    stateNilai.put(kunci, nilai);
                    perbaruiLabel(tombol, formatJam(nilai));
                    tandaiKotor();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    static int angkaAman(EditText e) {
        try { return Math.max(0, Integer.parseInt(e.getText().toString().trim())); }
        catch (Exception ex) { return 0; }
    }

    void ukurLoudness(LinearLayout isi) {
        if (pcm == null) { Ui.toast(this, "Pilih berkas dulu"); return; }
        hasilLoudness = "Mengukur...";
        gambar();
        final float[] asli = pcm;
        final int fsAsli = fs;
        new Thread(() -> {
            try {
                // Diukur berkas ASLI, bukan hasil proses/pratinjau.
                double[] u = MesinAudio.ukurLoudness(asli, fsAsli);
                hasilLoudness = "Loudness: "
                        + String.format(Locale.US, "%.1f", u[0]) + " LUFS\n"
                        + "LRA: " + String.format(Locale.US, "%.1f", u[1]) + " LU\n"
                        + "True Peak: "
                        + String.format(Locale.US, "%.1f", u[2]) + " dBFS";
                runOnUiThread(this::gambar);
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this,
                        "Ukur loudness gagal: " + e.getMessage()));
            }
        }).start();
    }
}
