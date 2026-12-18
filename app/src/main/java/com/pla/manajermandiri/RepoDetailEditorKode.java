package com.pla.manajermandiri;

import android.app.AlertDialog;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.pla.manajermandiri.mesin.MesinProyek;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Bagian sunting kode langsung dan PIN proyek (menu 38-39), pengingat rilis,
 * salin pengaturan. */
abstract class RepoDetailEditorKode extends RepoDetailAlatProfesional {
    void pengingatRilis() {
        String[] pilihan = {"Besok", "3 hari lagi", "7 hari lagi"};
        new AlertDialog.Builder(this).setTitle("Pengingat Jadwal Rilis")
                .setItems(pilihan, (d, w) -> {
                    int hari = new int[]{1, 3, 7}[w];
                    long picu = System.currentTimeMillis() + hari * 24 * 3600000L;
                    pasangAlarm(picu, "com.pla.manajer.REMIND_RELEASE",
                            ("remind" + repoOwner + repoName).hashCode());
                    toastPanjang("Pengingat rilis dipasang " + hari
                            + " hari lagi untuk " + repoName + ".");
                }).show();
    }

    void salinPengaturan() {
        EditText kolom = kolomDialog(null, "Repo tujuan (format: pemilik/nama-repo)");
        kolom.setContentDescription("Repo tujuan salin pengaturan");
        new AlertDialog.Builder(this).setTitle("Salin Pengaturan Proyek")
                .setView(kolom)
                .setPositiveButton("Salin", (d, w) -> {
                    String[] bagian = kolom.getText().toString().trim().split("/");
                    if (bagian.length != 2) {
                        Ui.toast(this, "Format harus pemilik/nama-repo.");
                        return;
                    }
                    toastPanjang("Menyalin workflow & build.gradle...");
                    latar(() -> {
                        int ok = 0;
                        for (String path : new String[]{".github/workflows/build.yml",
                                "app/build.gradle", "gradle.properties"}) {
                            String isiB64 = isiBerkasBase64(path);
                            if (isiB64 == null) continue;
                            if (GitHubApi.upsertBerkas(this, bagian[0], bagian[1], path,
                                    isiB64, "Salin pengaturan dari "
                                            + repoOwner + "/" + repoName))
                                ok++;
                        }
                        return ok;
                    }, ok -> toastPanjang("Selesai: " + ok
                            + " berkas pengaturan tersalin ke " + bagian[1] + "."));
                })
                .setNegativeButton("Batal", null).show();
    }

    void pilihBerkasSunting() {
        Ui.toast(this, "Memuat daftar berkas...");
        latar(() -> daftarIsiRepo(""), daftar -> {
            if (daftar == null || daftar.isEmpty()) {
                Ui.toast(this, "Tidak ada berkas.");
                return;
            }
            List<BerkasRepo> berkasSaja = new ArrayList<>();
            for (BerkasRepo f : daftar)
                if ("file".equals(f.jenis)) berkasSaja.add(f);
            String[] label = new String[berkasSaja.size()];
            for (int i = 0; i < berkasSaja.size(); i++) label[i] = berkasSaja.get(i).nama;
            new AlertDialog.Builder(this).setTitle("Pilih Berkas untuk Disunting")
                    .setItems(label, (d, w) -> tampilEditorKode(berkasSaja.get(w).path))
                    .setNegativeButton("Batal", null).show();
        });
    }

    /** Layar Sunting Kode Langsung persis lama: judul path, status,
     *  nomor baris, kolom kode, Simpan, Kembali. */
    void tampilEditorKode(String path) {
        layarKini = "kode";
        isi.removeAllViews();
        setTitle(path);
        Ui.judul(this, isi, path);
        TextView status = Ui.teks(this, isi, "Memuat berkas...");
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        isi.addView(baris, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(360)));
        TextView nomorBaris = new TextView(this);
        nomorBaris.setText("1");
        nomorBaris.setGravity(android.view.Gravity.TOP | android.view.Gravity.END);
        baris.addView(nomorBaris, new LinearLayout.LayoutParams(
                dp(48), ViewGroup.LayoutParams.MATCH_PARENT));
        EditText kolomKode = new EditText(this);
        kolomKode.setContentDescription("Isi kode berkas");
        kolomKode.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        kolomKode.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        WarnaAksen.terapkan(this, kolomKode);
        baris.addView(kolomKode, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        Button simpan = Ui.tombol(this, isi, "Simpan", v -> {
            String teks = kolomKode.getText().toString();
            status.setText("Menyimpan...");
            latar(() -> GitHubApi.upsertBerkas(this, repoOwner, repoName, path,
                    GitHubApi.base64(teks.getBytes(StandardCharsets.UTF_8)),
                    "Sunting langsung dari PLA Manajer: " + path), ok -> {
                status.setText(Boolean.TRUE.equals(ok) ? "Tersimpan." : "Gagal menyimpan.");
                toastPanjang(Boolean.TRUE.equals(ok)
                        ? path + " tersimpan ke GitHub."
                        : "Gagal menyimpan " + path + ".");
                if (Boolean.TRUE.equals(ok)) tampilUtama();
            });
        });
        simpan.setContentDescription("Simpan berkas ke GitHub");
        Button kembali = Ui.tombol(this, isi, "Kembali", v -> tampilUtama());
        kembali.setContentDescription("Kembali");
        latar(() -> isiBerkasBase64(path), b64 -> {
            if (!"kode".equals(layarKini)) return;
            if (b64 == null) {
                status.setText("Gagal memuat berkas.");
                toastPanjang("Gagal memuat " + path);
                return;
            }
            String teks = teksDariBase64(b64);
            kolomKode.setText(teks);
            perbaruiNomorBaris(nomorBaris, teks);
            status.setText("Siap disunting: " + teks.split("\n", -1).length + " baris");
            kolomKode.addTextChangedListener(new TextWatcher() {
                public void afterTextChanged(Editable s) {
                    perbaruiNomorBaris(nomorBaris, s == null ? "" : s.toString());
                }
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                public void onTextChanged(CharSequence s, int a, int b, int c) {}
            });
        });
    }

    void perbaruiNomorBaris(TextView nomor, String teks) {
        int jumlah = 1;
        for (int i = 0; i < teks.length(); i++)
            if (teks.charAt(i) == '\n') jumlah++;
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= jumlah; i++) {
            if (i > 1) sb.append("\n");
            sb.append(i);
        }
        nomor.setText(sb.toString());
    }

    // ---------- menu 39: PIN proyek global persis lama ----------
    void dialogPin() {
        android.content.SharedPreferences prefs =
                getSharedPreferences("project_pin", MODE_PRIVATE);
        String hash = prefs.getString("pin_hash", null);
        boolean adaPin = hash != null && !hash.isEmpty();
        EditText kolom = new EditText(this);
        kolom.setHint(adaPin ? "PIN baru (atau kosongkan lewat tombol Hapus)"
                : "Buat PIN proyek (angka/huruf)");
        kolom.setContentDescription("PIN proyek");
        kolom.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        WarnaAksen.terapkan(this, kolom);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("Kunci Proyek dengan PIN")
                .setMessage(adaPin
                        ? "Proyek ini SUDAH terkunci PIN. PIN diminta setiap membuka halaman repo ini."
                        : "Pasang PIN agar halaman proyek ini tidak bisa dibuka sembarang orang.")
                .setView(kolom)
                .setPositiveButton("Simpan PIN", (d, w) -> {
                    String pin = kolom.getText().toString();
                    if (pin.length() >= 4) {
                        prefs.edit().putString("pin_hash", MesinProyek.hashPin(pin))
                                .apply();
                        Ui.toast(this, "PIN proyek dipasang.");
                    } else {
                        Ui.toast(this, "PIN minimal 4 karakter.");
                    }
                })
                .setNegativeButton("Batal", null);
        if (adaPin)
            b.setNeutralButton("Hapus PIN", (d, w) -> {
                prefs.edit().remove("pin_hash").apply();
                Ui.toast(this, "PIN proyek dihapus.");
            });
        b.show();
    }

    void periksaPinProyek() {
        android.content.SharedPreferences prefs =
                getSharedPreferences("project_pin", MODE_PRIVATE);
        String hash = prefs.getString("pin_hash", null);
        if (hash == null || hash.isEmpty()) return;
        EditText kolom = new EditText(this);
        kolom.setHint("Masukkan PIN proyek");
        kolom.setContentDescription("Masukkan PIN proyek");
        kolom.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        WarnaAksen.terapkan(this, kolom);
        new AlertDialog.Builder(this).setTitle("Proyek Terkunci")
                .setMessage("Masukkan PIN untuk membuka proyek " + repoName + ".")
                .setView(kolom)
                .setCancelable(false)
                .setPositiveButton("Buka", (d, w) -> {
                    if (!MesinProyek.hashPin(kolom.getText().toString()).equals(hash)) {
                        toastPanjang("PIN salah. Halaman ditutup.");
                        finish();
                    }
                })
                .setNegativeButton("Tutup", (d, w) -> finish())
                .show();
    }
}
