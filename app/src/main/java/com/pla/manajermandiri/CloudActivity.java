package com.pla.manajermandiri;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;
/** Cloud: buka Drive dan OneDrive lewat peramban HP. */
public class CloudActivity extends Activity {
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "Cloud");
        Ui.tombol(this, isi, "Google Drive", v -> buka("https://drive.google.com"));
        Ui.tombol(this, isi, "OneDrive", v -> buka("https://onedrive.live.com"));
        Ui.tombol(this, isi, "Dropbox", v -> buka("https://www.dropbox.com"));
        setContentView(Ui.layar(this, isi));
    }
    void buka(String alamat) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(alamat))); }
        catch (Exception e) { Ui.toast(this, "Tidak ada peramban: " + e.getMessage()); }
    }
}
