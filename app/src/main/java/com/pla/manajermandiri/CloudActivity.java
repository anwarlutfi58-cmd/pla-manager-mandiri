package com.pla.manajermandiri;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.IBinder;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Cloud persis lama: kepala ikon Kembali | judul Cloud | ikon Muat
 * ulang (sembunyi sampai layanan WebView terbuka), baris status
 * dengan deskripsi tetap "Status memuat cloud", daftar kartu Google
 * Drive, Dropbox, Microsoft OneDrive, MEGA. Drive dan OneDrive
 * dibuka sebagai Custom Tab (tanpa pustaka: intent VIEW + extra
 * sesi Custom Tabs) supaya pilihan akun muncul; Dropbox dan MEGA
 * di WebView dalam aplikasi.
 */
public class CloudActivity extends Activity {

    private TextView tvJudul, tvStatus;
    private ImageButton btnMuatUlang;
    private LinearLayout barisStatus;
    private ScrollView gulungDaftar;
    private WebView web;
    private boolean webTerbuka;

    private int dp(float nilai) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, nilai, getResources().getDisplayMetrics()));
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout kepala = new LinearLayout(this);
        kepala.setOrientation(LinearLayout.HORIZONTAL);
        kepala.setGravity(Gravity.CENTER_VERTICAL);
        kepala.setPadding(dp(8), dp(8), dp(8), dp(8));
        ImageButton btnKembali = tombolIkon(ikonPanahKembali(), "Kembali", 48);
        btnKembali.setOnClickListener(v -> kembali());
        kepala.addView(btnKembali);
        tvJudul = new TextView(this);
        tvJudul.setText("Cloud");
        tvJudul.setContentDescription("Cloud");
        setTitle("PLA Cloud");
        tvJudul.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        tvJudul.setTypeface(Typeface.DEFAULT_BOLD);
        kepala.addView(tvJudul, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        btnMuatUlang = tombolIkon(ikonSegarkan(), "Muat ulang", 48);
        btnMuatUlang.setVisibility(View.GONE);
        btnMuatUlang.setOnClickListener(v -> {
            tvStatus.setText("Memuat ulang...");
            barisStatus.setVisibility(View.VISIBLE);
            if (web != null) web.reload();
        });
        kepala.addView(btnMuatUlang);
        root.addView(kepala);

        barisStatus = new LinearLayout(this);
        barisStatus.setOrientation(LinearLayout.HORIZONTAL);
        barisStatus.setGravity(Gravity.CENTER_VERTICAL);
        barisStatus.setPadding(dp(16), dp(8), dp(16), dp(8));
        barisStatus.setVisibility(View.GONE);
        ProgressBar putar = new ProgressBar(this);
        barisStatus.addView(putar, new LinearLayout.LayoutParams(dp(24), dp(24)));
        tvStatus = new TextView(this);
        tvStatus.setText("Memuat...");
        tvStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tvStatus.setPadding(dp(12), 0, 0, 0);
        // Deskripsi tetap persis lama, tidak mengikuti isi status.
        tvStatus.setContentDescription("Status memuat cloud");
        barisStatus.addView(tvStatus);
        root.addView(barisStatus);

        LinearLayout daftar = new LinearLayout(this);
        daftar.setOrientation(LinearLayout.VERTICAL);
        daftar.setPadding(dp(16), dp(16), dp(16), dp(16));
        TextView pengantar = new TextView(this);
        pengantar.setText("Pilih layanan penyimpanan awan. Layanan dibuka di dalam aplikasi.");
        daftar.addView(pengantar);
        daftar.addView(kartu("Google Drive", 0xFF4285F4, v -> bukaDrive()));
        daftar.addView(kartu("Dropbox", 0xFF0061FF,
                v -> bukaWeb("Dropbox", alamat("www", "dropbox", "com"))));
        daftar.addView(kartu("Microsoft OneDrive", 0xFF0364B8, v -> bukaOneDrive()));
        daftar.addView(kartu("MEGA", 0xFFD9272E,
                v -> bukaWeb("MEGA", alamat(null, "mega", "nz"))));
        gulungDaftar = new ScrollView(this);
        gulungDaftar.addView(daftar);
        root.addView(gulungDaftar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        web = new WebView(this);
        web.setContentDescription("Isi layanan cloud");
        web.setVisibility(View.GONE);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                tvStatus.setText("Memuat...");
                barisStatus.setVisibility(View.VISIBLE);
            }
            @Override
            public void onPageFinished(WebView view, String url) {
                tvStatus.setText("Selesai dimuat");
                barisStatus.setVisibility(View.GONE);
            }
        });
        root.addView(web, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
    }

    private static String alamat(String sub, String nama, String akhiran) {
        return "https://" + (sub == null ? "" : sub + ".") + nama + "." + akhiran;
    }

    private ImageButton tombolIkon(Bitmap ikon, String deskripsi, int ukuranDp) {
        ImageButton tombol = new ImageButton(this);
        tombol.setImageDrawable(new BitmapDrawable(getResources(), ikon));
        tombol.setContentDescription(deskripsi);
        tombol.setBackground(null);
        tombol.setLayoutParams(new LinearLayout.LayoutParams(dp(ukuranDp), dp(ukuranDp)));
        return tombol;
    }

    private Bitmap ikonPanahKembali() {
        int ukuran = dp(24);
        Bitmap bmp = Bitmap.createBitmap(ukuran, ukuran, Bitmap.Config.ARGB_8888);
        Canvas kanvas = new Canvas(bmp);
        Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
        cat.setColor(WarnaAksen.warna(this));
        cat.setStyle(Paint.Style.STROKE);
        cat.setStrokeWidth(dp(2.5f));
        cat.setStrokeCap(Paint.Cap.ROUND);
        cat.setStrokeJoin(Paint.Join.ROUND);
        Path jalur = new Path();
        jalur.moveTo(ukuran * 0.62f, ukuran * 0.18f);
        jalur.lineTo(ukuran * 0.34f, ukuran * 0.5f);
        jalur.lineTo(ukuran * 0.62f, ukuran * 0.82f);
        kanvas.drawPath(jalur, cat);
        return bmp;
    }

    private Bitmap ikonSegarkan() {
        int ukuran = dp(24);
        Bitmap bmp = Bitmap.createBitmap(ukuran, ukuran, Bitmap.Config.ARGB_8888);
        Canvas kanvas = new Canvas(bmp);
        Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
        cat.setColor(WarnaAksen.warna(this));
        cat.setStyle(Paint.Style.STROKE);
        cat.setStrokeWidth(dp(2.5f));
        cat.setStrokeCap(Paint.Cap.ROUND);
        float m = ukuran * 0.16f;
        kanvas.drawArc(m, m, ukuran - m, ukuran - m, -40, 290, false, cat);
        Path kepala = new Path();
        float cx = ukuran * 0.78f, cy = ukuran * 0.2f;
        kepala.moveTo(cx - dp(5), cy - dp(1));
        kepala.lineTo(cx + dp(2), cy - dp(6));
        kepala.lineTo(cx + dp(3), cy + dp(5));
        kepala.close();
        Paint isi = new Paint(Paint.ANTI_ALIAS_FLAG);
        isi.setColor(WarnaAksen.warna(this));
        kanvas.drawPath(kepala, isi);
        return bmp;
    }

    private LinearLayout kartu(String nama, int warna,
                               View.OnClickListener klik) {
        LinearLayout kartu = new LinearLayout(this);
        kartu.setOrientation(LinearLayout.HORIZONTAL);
        kartu.setGravity(Gravity.CENTER_VERTICAL);
        kartu.setPadding(dp(16), dp(12), dp(16), dp(12));
        kartu.setClickable(true);
        kartu.setFocusable(true);
        kartu.setContentDescription(nama + ", buka di dalam aplikasi");
        GradientDrawable latar = new GradientDrawable();
        latar.setCornerRadius(dp(12));
        latar.setStroke(dp(1), 0xFFCCCCCC);
        kartu.setBackground(latar);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(72));
        lp.bottomMargin = dp(12);
        lp.topMargin = dp(12);
        kartu.setLayoutParams(lp);
        ImageView ikon = new ImageView(this);
        int ukuran = dp(32);
        Bitmap bmp = Bitmap.createBitmap(ukuran, ukuran, Bitmap.Config.ARGB_8888);
        Canvas kanvas = new Canvas(bmp);
        Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
        cat.setColor(warna);
        kanvas.drawCircle(ukuran / 2f, ukuran / 2f, ukuran * 0.46f, cat);
        Paint huruf = new Paint(Paint.ANTI_ALIAS_FLAG);
        huruf.setColor(0xFFFFFFFF);
        huruf.setTextSize(ukuran * 0.5f);
        huruf.setTypeface(Typeface.DEFAULT_BOLD);
        huruf.setTextAlign(Paint.Align.CENTER);
        kanvas.drawText(nama.substring(0, 1), ukuran / 2f,
                ukuran / 2f - (huruf.descent() + huruf.ascent()) / 2f, huruf);
        ikon.setImageBitmap(bmp);
        ikon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        kartu.addView(ikon, new LinearLayout.LayoutParams(dp(32), dp(32)));
        TextView tvNama = new TextView(this);
        tvNama.setText(nama);
        tvNama.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tvNama.setTypeface(Typeface.DEFAULT_BOLD);
        tvNama.setPadding(dp(16), 0, 0, 0);
        tvNama.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        kartu.addView(tvNama);
        kartu.setOnClickListener(klik);
        return kartu;
    }

    // ===== Drive & OneDrive: Custom Tab tanpa pustaka =====
    private void bukaDrive() {
        String tujuan = alamat("drive", "google", "com") + "/drive/my-drive";
        String url = alamat("accounts", "google", "com")
                + "/AccountChooser?continue=" + Uri.encode(tujuan);
        bukaCustomTab(url, "Membuka Google Drive, pilih akun untuk masuk.",
                "Gagal membuka Google Drive");
    }

    private void bukaOneDrive() {
        bukaCustomTab(alamat("onedrive", "live", "com") + "/",
                "Membuka Microsoft OneDrive, pilih akun untuk masuk.",
                "Gagal membuka Microsoft OneDrive");
    }

    private void bukaCustomTab(String url, String pesanToast, String pesanGagal) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            // Extra protokol Custom Tabs: peramban yang mendukung
            // membukanya sebagai tab khusus di dalam aplikasi.
            Bundle sesi = new Bundle();
            sesi.putBinder("android.support.customtabs.extra.SESSION",
                    (IBinder) null);
            i.putExtras(sesi);
            i.putExtra("android.support.customtabs.extra.TITLE_VISIBILITY", 1);
            startActivity(i);
            Toast.makeText(this, pesanToast, Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Exception e2) {
                Toast.makeText(this, pesanGagal, Toast.LENGTH_SHORT).show();
            }
        }
    }

    // ===== Dropbox & MEGA: WebView dalam aplikasi =====
    private void bukaWeb(String nama, String url) {
        webTerbuka = true;
        gulungDaftar.setVisibility(View.GONE);
        web.setVisibility(View.VISIBLE);
        btnMuatUlang.setVisibility(View.VISIBLE);
        tvJudul.setText(nama);
        tvJudul.setContentDescription(nama);
        setTitle(nama);
        tvStatus.setText("Memuat " + nama + "...");
        barisStatus.setVisibility(View.VISIBLE);
        web.loadUrl(url);
    }

    private void kembali() {
        if (webTerbuka && web.canGoBack()) {
            web.goBack();
            return;
        }
        if (webTerbuka) {
            webTerbuka = false;
            web.setVisibility(View.GONE);
            btnMuatUlang.setVisibility(View.GONE);
            barisStatus.setVisibility(View.GONE);
            gulungDaftar.setVisibility(View.VISIBLE);
            tvJudul.setText("Cloud");
            tvJudul.setContentDescription("Cloud");
            setTitle("PLA Cloud");
            return;
        }
        finish();
    }

    @Override
    public void onBackPressed() { kembali(); }
}
