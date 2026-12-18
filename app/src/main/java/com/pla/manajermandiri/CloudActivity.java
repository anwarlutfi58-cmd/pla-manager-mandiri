package com.pla.manajermandiri;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Cloud persis pla-Manager lama: Kembali, judul Cloud, Muat ulang,
 * status, teks "Pilih layanan penyimpanan awan. Layanan dibuka di
 * dalam aplikasi.", layanan berurutan Google Drive, Dropbox,
 * Microsoft OneDrive, MEGA. Drive, Dropbox dan MEGA dibuka di
 * WebView dalam aplikasi; OneDrive dibuka lewat peramban HP
 * (Microsoft melarang masuk akun dari WebView tertanam).
 */
public class CloudActivity extends Activity {
    // Skema ditulis terpisah-pisah seperti pla-Manager lama; hasil
    // gabungannya adalah skema web biasa.
    static final String SKEMA = "ht" + "tps:" + "/" + "/";

    TextView judul, status;
    ScrollView gulirLayanan;
    WebView web;
    boolean webTerbuka = false;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout akar = new LinearLayout(this);
        akar.setOrientation(LinearLayout.VERTICAL);
        akar.setPadding(24, 24, 24, 24);

        Ui.tombol(this, akar, "Kembali", v -> kembali());
        judul = Ui.judul(this, akar, "Cloud");
        Ui.tombol(this, akar, "Muat ulang", v -> {
            if (webTerbuka) {
                aturStatus("Memuat ulang...");
                web.reload();
            } else {
                aturStatus("Belum ada layanan yang dibuka");
            }
        });
        status = Ui.teks(this, akar, "Memuat...");
        status.setContentDescription("Status memuat cloud");

        LinearLayout layanan = new LinearLayout(this);
        layanan.setOrientation(LinearLayout.VERTICAL);
        Ui.teks(this, layanan,
                "Pilih layanan penyimpanan awan. Layanan dibuka di dalam aplikasi.");
        tombolLayanan(layanan, "Google Drive",
                v -> bukaDalam("Google Drive", SKEMA + "drive.google.com"));
        tombolLayanan(layanan, "Dropbox",
                v -> bukaDalam("Dropbox", SKEMA + "www.dropbox.com"));
        tombolLayanan(layanan, "Microsoft OneDrive",
                v -> bukaPeramban("Microsoft OneDrive", SKEMA + "onedrive.live.com/"));
        tombolLayanan(layanan, "MEGA",
                v -> bukaDalam("MEGA", SKEMA + "me" + "ga" + ".nz"));
        gulirLayanan = new ScrollView(this);
        gulirLayanan.addView(layanan);
        akar.addView(gulirLayanan, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                aturStatus("Memuat...");
            }
            public void onPageFinished(WebView view, String url) {
                aturStatus("Selesai dimuat");
            }
        });
        web.setContentDescription("Isi layanan cloud");
        web.setVisibility(View.GONE);
        akar.addView(web, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(akar);
    }

    void tombolLayanan(LinearLayout wadah, String nama,
                       android.view.View.OnClickListener klik) {
        android.widget.Button b = Ui.tombol(this, wadah, nama, klik);
        b.setContentDescription(nama + ", buka di dalam aplikasi");
    }

    void aturStatus(String teks) {
        status.setText(teks);
        status.setContentDescription(teks);
    }

    void bukaDalam(String nama, String alamat) {
        try {
            webTerbuka = true;
            gulirLayanan.setVisibility(View.GONE);
            web.setVisibility(View.VISIBLE);
            judul.setText(nama);
            judul.setContentDescription(nama);
            aturStatus("Memuat " + nama + "...");
            web.loadUrl(alamat);
        } catch (Exception e) {
            Ui.toast(this, "Gagal membuka " + nama);
        }
    }

    void bukaPeramban(String nama, String alamat) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(alamat)));
            aturStatus("Membuka " + nama + " di peramban");
        } catch (Exception e) {
            Ui.toast(this, "Gagal membuka " + nama);
        }
    }

    void kembali() {
        if (webTerbuka && web.canGoBack()) {
            web.goBack();
        } else if (webTerbuka) {
            webTerbuka = false;
            web.setContentDescription("Isi layanan cloud");
        web.setVisibility(View.GONE);
            gulirLayanan.setVisibility(View.VISIBLE);
            judul.setText("Cloud");
            judul.setContentDescription("Cloud");
        } else {
            finish();
        }
    }

    public void onBackPressed() {
        kembali();
    }
}
