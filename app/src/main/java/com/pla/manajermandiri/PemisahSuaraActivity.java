package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import com.pla.manajermandiri.mesin.MesinRute;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Layar Pemisah Suara per aplikasi, urutan persis pla-Manager lama.
 * Saklar utama "Pisahkan suara aplikasi" tersimpan di prefs
 * "pemisah_aktif" dan bekerja langsung dari layar ini, tanpa gerbang
 * Pengaturan.
 *
 * Mode lanjutan ini butuh Android 12 ke atas; di bawah itu diumumkan jujur
 * dan penolong tidak dijalankan.
 */
/** Berkas ini hanya nama publik PemisahSuaraActivity; isi terpisah per bagian:
 * PemisahSuaraDasar, PemisahSuaraLayar, PemisahSuaraKeluaran, PemisahSuaraAdbDialog, PemisahSuaraStatusKoneksi, PemisahSuaraPemilih, PemisahSuaraSaklar, PemisahSuaraPairing, PemisahSuaraStatusAplikasi.
 * Perbaikan satu bagian cukup membuka berkas bagiannya saja. */
public class PemisahSuaraActivity extends PemisahSuaraStatusAplikasi {
    // ------------------------------------------------------------- receiver

    /**
     * Penerima kode pairing dari notifikasi berkode isian.
     * Daftarkan di manifest sebagai:
     *   <receiver android:name=".PemisahSuaraActivity$PenerimaKodePairing"
     *       android:exported="false"/>
     */
    public static class PenerimaKodePairing extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Bundle hasil = RemoteInput.getResultsFromIntent(intent);
            CharSequence kode = hasil != null
                    ? hasil.getCharSequence(AdbMandiri.KUNCI_ISIAN_KODE) : null;
            if (kode == null || kode.toString().trim().isEmpty()) return;
            final PendingResult tertunda = goAsync();
            AdbMandiri.cobaKodePairing(context, kode.toString().trim(), (ok, pesan) -> {
                if (ok) Ui.nadaSelesai(context, Ui.NADA_PEMISAH);
                AdbMandiri.tutupNotifikasiPairing(context);
                NotificationManager nm = (NotificationManager)
                        context.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) {
                    Notification.Builder pembangun = Build.VERSION.SDK_INT >= 26
                            ? new Notification.Builder(context, "pemisah_pairing")
                            : new Notification.Builder(context);
                    nm.notify(7102, pembangun
                            .setSmallIcon(android.R.drawable.ic_dialog_info)
                            .setContentTitle("Sambungkan ADB")
                            .setContentText(pesan)
                            .setStyle(new Notification.BigTextStyle().bigText(pesan))
                            .build());
                }
                tertunda.finish();
            });
        }
    }
}
