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

/** Bagian dasar PembuatActivity: field/keadaan bersama dan penolong bersama layar PLA GitHub.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Deklarasi abstrak di bawah hanya jembatan antar-bagian:
 * isinya tetap di berkas bagiannya masing-masing. */
abstract class PembuatDasar extends Activity {
    // ---------- jembatan antar-bagian (isi di berkas bagiannya) ----------
    abstract void bangunMenu();
    abstract void dialogLihatRilis();
    abstract void dialogBuatRepo();
    abstract void dialogPages();
    abstract void dialogPengaturanBangun();
    abstract void tampilPemakaian();
    LinearLayout isi;
    LinearLayout layoutLogin;
    LinearLayout layoutMain;
    EditText kolomToken;
    static final int KODE_SUARA_AI = 77;

    int dp(int nilai) {
        return (int) (nilai * getResources().getDisplayMetrics().density + 0.5f);
    }

    LinearLayout.LayoutParams penuh() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    void segarkanKeadaan() {
        boolean login = GitHubApi.sudahLogin(this);
        layoutLogin.setVisibility(login ? View.GONE : View.VISIBLE);
        layoutMain.setVisibility(login ? View.VISIBLE : View.GONE);
    }

    Button menu(String label, View.OnClickListener klik) {
        Button b = Ui.tombol(this, layoutMain, label, klik);
        b.setMinHeight(dp(60));
        return b;
    }

    // ---------- pembantu dialog & latar ----------
    interface KerjaLatar<T> { T jalan() throws Exception; }
    interface Selesai<T> { void terima(T hasil); }

    <T> void latar(KerjaLatar<T> kerja, Selesai<T> selesai) {
        new Thread(() -> {
            T hasil;
            try { hasil = kerja.jalan(); } catch (Exception e) { hasil = null; }
            final T akhir = hasil;
            runOnUiThread(() -> { if (!isFinishing()) selesai.terima(akhir); });
        }).start();
    }

    EditText kolomDialog(LinearLayout wadah, String petunjuk) {
        EditText e = new EditText(this);
        e.setHint(petunjuk);
        WarnaAksen.terapkan(this, e);
        if (wadah != null) wadah.addView(e, penuh());
        return e;
    }

    LinearLayout wadahDialog() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(24), dp(10), dp(24), dp(10));
        return l;
    }

    void bukaDetailRepo(String nama, String namaPenuh, boolean privat, String url) {
        Intent i = new Intent(this, RepoDetailActivity.class);
        i.putExtra("repo_name", nama);
        i.putExtra("repo_full_name", namaPenuh);
        i.putExtra("repo_private", privat);
        i.putExtra("repo_url", url);
        startActivity(i);
    }

    static final class Repo {
        String nama, namaPenuh, url;
        boolean privat;
        long bintang;
    }

    static Repo bacaRepo(String objek) {
        Repo r = new Repo();
        r.nama = GitHubApi.ambilString(objek, "name");
        r.namaPenuh = GitHubApi.ambilString(objek, "full_name");
        r.privat = GitHubApi.ambilBoolean(objek, "private", false);
        r.url = GitHubApi.ambilString(objek, "html_url");
        r.bintang = GitHubApi.ambilAngka(objek, "stargazers_count", 0);
        return r;
    }
}
