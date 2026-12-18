package com.pla.manajermandiri;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.view.View;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Aplikasi PLA Manajer Mandiri. Tugasnya satu: warna aksen pilihan
 * pengguna (Pengaturan > Editor Teks dan Aksesibilitas) berlaku di
 * SELURUH aplikasi, persis PlaApp lama. Setiap layar yang tampil
 * disapu pohon tampilannya dan diwarnai aksen — termasuk tampilan
 * yang dibuat langsung oleh layar itu (bukan lewat Ui). Bila warna
 * diganti saat layar ini sudah ada di tumpukan (mis. Beranda di
 * belakang Pengaturan), layar dibuat ulang sekali agar warna
 * barunya tampil, persis lama.
 */
public class PlaAppMandiri extends Application {
    private final Map<Activity, Integer> aksenTerpasang =
            Collections.synchronizedMap(new WeakHashMap<>());

    public void onCreate() {
        super.onCreate();
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            public void onActivityCreated(Activity a, Bundle b) {
                aksenTerpasang.put(a, WarnaAksen.indeks(a));
            }
            public void onActivityResumed(Activity a) {
                int kini = WarnaAksen.indeks(a);
                Integer terpasang = aksenTerpasang.get(a);
                if (terpasang != null && terpasang != kini && !a.isFinishing()) {
                    aksenTerpasang.put(a, kini);
                    a.recreate();
                    return;
                }
                aksenTerpasang.put(a, kini);
                // Sapu sesudah layar selesai digambar (daftar yang
                // digambar ulang di latar disapu lagi lewat Ui).
                try {
                    View decor = a.getWindow().getDecorView();
                    decor.post(() -> WarnaAksen.terapkanPohon(a, decor));
                } catch (Exception ignored) {}
            }
            public void onActivityStarted(Activity a) {}
            public void onActivityPaused(Activity a) {}
            public void onActivityStopped(Activity a) {}
            public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            public void onActivityDestroyed(Activity a) {
                aksenTerpasang.remove(a);
            }
        });
    }
}
