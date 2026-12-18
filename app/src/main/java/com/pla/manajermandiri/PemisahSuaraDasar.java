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

/** Bagian dasar PemisahSuaraActivity: field/keadaan pemisah suara dan tipe AplikasiPilihan.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Deklarasi abstrak di bawah hanya jembatan antar-bagian:
 * isinya tetap di berkas bagiannya masing-masing. */
abstract class PemisahSuaraDasar extends Activity {
    // ---------- jembatan antar-bagian (isi di berkas bagiannya) ----------
    abstract void terapkanKeluaranPemutar(String nilai);
    abstract void tanyaFokusGandaLaluNyalakan();
    abstract void segarkanTombolKelompok();
    abstract void tombolAdb();
    abstract void dialogCadangan();
    abstract void bukaShizuku();
    abstract void segarkanStatusKoneksi(boolean awal);
    abstract String namaDariUid(int uid);
    abstract void bukaPemilih(String kelompok);
    abstract void nyalakan();
    abstract void matikan();
    abstract void sambungkanPairing();
    abstract void bukaPengaturanPengembang();
    abstract void periksaStatusAplikasi();

    MesinRute rute = new MesinRute();

    TextView status;

    TextView statusPisah, statusBluetooth, statusAdb, statusShizuku;

    Button bAdb;

    CheckBox cPisah;

    Button bSpeaker, bHeadset;

    boolean pisahMenyala = false;

    boolean abaikanCentang = false;

    boolean pemilihTerbuka = false;

    boolean pairingMenungguIzin = false;

    // ------------------------------------------------------------- pemilih

    static final class AplikasiPilihan {
        final int uid;
        final String nama;
        AplikasiPilihan(int uid, String nama) { this.uid = uid; this.nama = nama; }
    }
}
