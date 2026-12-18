package com.pla.manajermandiri;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;

/**
 * Penerima binder Shizuku buatan sendiri (pengganti provider
 * pustaka Shizuku, nol pustaka). Didaftarkan di manifest dengan
 * authorities "${applicationId}.shizuku", exported, dan izin
 * INTERACT_ACROSS_USERS_FULL persis syarat publik Shizuku.
 *
 * Server Shizuku memanggil call("sendBinder", ...) dengan extra
 * "moe.shizuku.privileged.api.intent.extra.BINDER" berisi
 * Parcelable pembungkus binder. Binder hanya diterima dari
 * pemanggil ber-uid 0 (root) atau 2000 (shell/ADB) — identitas
 * server Shizuku — supaya aplikasi lain tidak bisa menitipkan
 * binder palsu ke provider yang terbuka ini.
 */
public class ShizukuProvider extends ContentProvider {
    @Override
    public boolean onCreate() { return true; }

    @Override
    public Bundle call(String metode, String argumen, Bundle extra) {
        if (!MesinShizuku.METODE_KIRIM_BINDER.equals(metode) || extra == null)
            return null;
        int uidPemanggil = Binder.getCallingUid();
        if (uidPemanggil != 0 && uidPemanggil != 2000) return null;
        try {
            extra.setClassLoader(MesinShizuku.pemuatPembungkus());
            MesinShizuku.BinderContainer wadah =
                    extra.getParcelable(MesinShizuku.EXTRA_BINDER);
            IBinder b = wadah != null ? wadah.binder : null;
            if (b != null && getContext() != null) {
                MesinShizuku.binderDiterima(getContext(), b);
                return new Bundle();
            }
        } catch (Exception ignored) {
            // Format kiriman tidak dikenal: jangan mengaku tersambung.
        }
        return null;
    }

    @Override
    public Cursor query(Uri uri, String[] proyeksi, String pilihan,
                        String[] argumenPilihan, String urutan) {
        return null;
    }

    @Override
    public String getType(Uri uri) { return null; }

    @Override
    public Uri insert(Uri uri, ContentValues nilai) { return null; }

    @Override
    public int delete(Uri uri, String pilihan, String[] argumen) { return 0; }

    @Override
    public int update(Uri uri, ContentValues nilai, String pilihan,
                      String[] argumen) {
        return 0;
    }
}
