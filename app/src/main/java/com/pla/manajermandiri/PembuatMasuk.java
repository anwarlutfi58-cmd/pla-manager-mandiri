package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.pla.manajermandiri.mesin.MesinProyek;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Bagian PembuatActivity: daur hidup dan masuk dengan token GitHub.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PembuatActivity, bukan kelas tersendiri. */
abstract class PembuatMasuk extends PembuatDasar {

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        isi = new LinearLayout(this);
        setContentView(Ui.layar(this, isi));
        Ui.judul(this, isi, "PLA GitHub");

        layoutLogin = new LinearLayout(this);
        layoutLogin.setOrientation(LinearLayout.VERTICAL);
        isi.addView(layoutLogin, penuh());
        Ui.teks(this, layoutLogin, "Masukkan Personal Access Token GitHub Anda:");
        kolomToken = new EditText(this);
        kolomToken.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        WarnaAksen.terapkan(this, kolomToken);
        layoutLogin.addView(kolomToken, penuh());
        Button masuk = Ui.tombol(this, layoutLogin, "Simpan & Login", v -> {
            String token = kolomToken.getText().toString().trim();
            if (token.isEmpty()) Ui.toast(this, "Token tidak boleh kosong");
            else periksaDanSimpanToken(token);
        });
        masuk.setMinHeight(dp(60));
        Button buatToken = Ui.tombol(this, layoutLogin, "Buat Token di Web GitHub",
                v -> bukaHalamanToken());
        buatToken.setMinHeight(dp(60));

        layoutMain = new LinearLayout(this);
        layoutMain.setOrientation(LinearLayout.VERTICAL);
        isi.addView(layoutMain, penuh());
        bangunMenu();

        Button kembali = Ui.tombol(this, isi, "Kembali", v -> finish());
        kembali.setMinHeight(dp(60));

        segarkanKeadaan();
    }

    void bukaHalamanToken() {
        startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://github.com/settings/tokens/new")));
    }

    void periksaDanSimpanToken(String tokenCalon) {
        new Thread(() -> {
            boolean sah;
            try {
                sah = GitHubApi.getDenganToken(this, "/user", tokenCalon).ok();
            } catch (Exception e) { sah = false; }
            final boolean hasil = sah;
            runOnUiThread(() -> {
                if (hasil) {
                    GitHubApi.simpanToken(this, tokenCalon);
                    segarkanKeadaan();
                    Ui.toast(this, "Login Berhasil!");
                } else {
                    Toast.makeText(this, "Token tidak valid atau tidak ada internet",
                            Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    protected void onActivityResult(int kode, int hasil, Intent data) {
        super.onActivityResult(kode, hasil, data);
        AsistenAi.hasilSuara(this, kode, hasil, data, KODE_SUARA_AI);
    }
}
