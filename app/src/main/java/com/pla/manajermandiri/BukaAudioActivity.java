package com.pla.manajermandiri;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * Pintu masuk "PLA Audio" dari aplikasi lain ("Buka dengan"/
 * "Bagikan" berkas audio), persis AudioEditorActivity lama yang
 * terdaftar di manifest. Berkas masuk (content:// dari WhatsApp/
 * Telegram/penjelajah lain) disalin ke cache lalu diteruskan ke
 * EditorAudioActivity lewat extra "path" yang memang dibacanya.
 */
public class BukaAudioActivity extends Activity {
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String path = Ui.pathDariIntent(this, "audio-masuk.mp3");
        Intent i = new Intent(this, EditorAudioActivity.class);
        if (path != null) i.putExtra("path", path);
        startActivity(i);
        finish();
    }
}
