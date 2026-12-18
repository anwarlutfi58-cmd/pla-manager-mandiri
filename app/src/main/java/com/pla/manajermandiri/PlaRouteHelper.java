package com.pla.manajermandiri;

import com.pla.manajermandiri.mesin.MesinRute;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Penolong rute suara, ditulis sendiri dari nol.
 *
 * Jalan sebagai proses shell lewat app_process, BUKAN di dalam aplikasi:
 *   CLASSPATH=<apk> app_process /system/bin com.pla.manajermandiri.PlaRouteHelper <peta> <status> [multifocus-on|multifocus-off]
 *
 * Argumen:
 *   <peta>   berkas peta rute, baris "speaker:<uid>", "bt:<uid>", "wired:<uid>"
 *   <status> berkas status yang ditulis penolong ini (format MesinRute.keTeksStatus)
 * Berkas turunan dari <status>: "<status>.pid" berisi pid penolong,
 * "<status>.stop" bila muncul = perintah berhenti bersih.
 * Argumen ketiga opsional adalah persetujuan Fokus Audio Ganda
 * pengguna (prefs pemisah_multifocus: 1=setuju, 2=menolak, belum
 * memutuskan = argumen tidak dikirim dan pengaturan sistem tidak
 * disentuh, persis lama). Hasilnya ditulis baris "multifocus=" di
 * berkas status.
 *
 * Cara kerja: mendaftarkan AudioPolicy berisi satu AudioMix per uid.
 * AudioMix/AudioMixingRule/AudioPolicy adalah API tersembunyi Android,
 * jadi semuanya dipanggil lewat refleksi. Setiap kegagalan refleksi /
 * pendaftaran ditangkap dan sebabnya ditulis ke berkas status (galat=...),
 * tidak ditelan diam-diam.
 *
 * Penolong menunggu: berkas peta berubah -> rute diterapkan ulang;
 * perangkat keluaran berubah (Bluetooth/headset sambung-putus) -> diterapkan
 * ulang dengan jenis perangkat yang benar-benar tersambung;
 * berkas .stop muncul -> policy dilepas, berkas pid dihapus, proses keluar.
 */
public final class PlaRouteHelper {

    // Nilai konstanta API tersembunyi / AudioDeviceInfo (ditulis sebagai angka
    // karena kelasnya tidak bisa diimpor dari SDK publik).
    private static final int RULE_MATCH_UID = 0x4;        // AudioMixingRule.RULE_MATCH_UID
    private static final int ROUTE_FLAG_RENDER = 0x1;     // AudioMix.ROUTE_FLAG_RENDER
    private static final int TYPE_BUILTIN_SPEAKER = 2;    // AudioDeviceInfo
    private static final int TYPE_WIRED_HEADPHONES = 3;
    private static final int TYPE_WIRED_HEADSET = 4;
    private static final int TYPE_BLUETOOTH_A2DP = 8;
    private static final int TYPE_USB_HEADSET = 22;
    private static final int TYPE_HEARING_AID = 23;
    private static final int TYPE_BLE_HEADSET = 26;
    private static final int GET_DEVICES_OUTPUTS = 2;     // AudioManager.GET_DEVICES_OUTPUTS

    private final File berkasPeta;
    private final File berkasStatus;
    private final File berkasPid;
    private final File berkasStop;
    private final int pid;
    private final String fokusGanda; // "on", "off", atau "" = belum memutuskan
    private String statusFokus = "";

    private Object audioManager;   // android.media.AudioManager (refleksi)
    private Object policyAktif;    // android.media.AudioPolicy yang sedang terpasang
    private String petaTerakhir = null;
    private String tandaPerangkatTerakhir = null;
    private final Set<String> ruteTerpasang = new LinkedHashSet<>();
    private String galatTerakhir = "";
    private String galatSiap = ""; // sebab gagal menyiapkan AudioManager, dipertahankan

    private PlaRouteHelper(File peta, File status, String fokusGanda) {
        this.fokusGanda = fokusGanda;
        this.berkasPeta = peta;
        this.berkasStatus = status;
        this.berkasPid = new File(status.getPath() + ".pid");
        this.berkasStop = new File(status.getPath() + ".stop");
        this.pid = pidSendiri();
    }

    public static void main(String[] args) {
        if (args.length < 2) {
            System.err.println("Pakai: PlaRouteHelper <berkasPeta> <berkasStatus>");
            System.exit(2);
            return;
        }
        String fokus = args.length > 2 && args[2].equals("multifocus-on") ? "on"
                : args.length > 2 && args[2].equals("multifocus-off") ? "off" : "";
        PlaRouteHelper h = new PlaRouteHelper(new File(args[0]),
                new File(args[1]), fokus);
        // Context sistem disiapkan di utas utama (systemMain menyiapkan Looper
        // utama di utas ini), pekerjaan menunggu di utas sendiri, lalu utas
        // utama menjalankan Looper (AudioPolicy mengantar callback lewat Looper).
        try {
            h.siapkanAudioManager();
        } catch (Throwable t) {
            h.galatSiap = "siap gagal: " + sebab(t);
            h.galatTerakhir = h.galatSiap;
        }
        Thread pekerja = new Thread(h::jalan, "pla-route-helper");
        pekerja.setDaemon(false);
        pekerja.start();
        try {
            Class<?> looper = Class.forName("android.os.Looper");
            Object utama = looper.getMethod("getMainLooper").invoke(null);
            if (utama != null) {
                looper.getMethod("loop").invoke(null); // tidak kembali; pekerja System.exit
                return;
            }
        } catch (Throwable ignored) {
            // Tanpa Looper pun penolong tetap jalan; tunggu utas pekerja.
        }
        try { pekerja.join(); } catch (InterruptedException ignored) { }
    }

    private void jalan() {
        try {
            tulisTeks(berkasPid, pid + "\n");
        } catch (Throwable ignored) { }
        terapkanFokusGanda();
        if (audioManager == null) tulisStatus();
        // Walau siap gagal, tetap menunggu berkas stop supaya aplikasi bisa
        // mematikan dengan bersih dan membaca sebab gagalnya, bukan proses
        // hilang tanpa kabar.
        long statusTerakhir = 0;
        while (!berkasStop.exists()) {
            try {
                String peta = berkasPeta.exists() ? bacaTeks(berkasPeta) : "";
                String tanda = tandaPerangkat();
                if (!peta.equals(petaTerakhir) || !tanda.equals(tandaPerangkatTerakhir)) {
                    petaTerakhir = peta;
                    tandaPerangkatTerakhir = tanda;
                    terapkan(peta);
                    tulisStatus();
                    statusTerakhir = System.currentTimeMillis();
                } else if (System.currentTimeMillis() - statusTerakhir > 5000) {
                    tulisStatus(); // detak: waktu= diperbarui, bukti penolong hidup
                    statusTerakhir = System.currentTimeMillis();
                }
            } catch (Throwable t) {
                galatTerakhir = sebab(t);
                tulisStatus();
            }
            tidur(700);
        }
        // Berhenti bersih: lepas policy dulu, baru kabari dan keluar.
        lepasPolicy();
        ruteTerpasang.clear();
        galatTerakhir = "";
        tulisStatus();
        try { Files.deleteIfExists(berkasPid.toPath()); } catch (Throwable ignored) { }
        System.exit(0);
    }

    /** Context sistem + AudioManager lewat refleksi (proses shell tidak punya Activity). */
    private void siapkanAudioManager() throws Exception {
        Object context = null;
        Class<?> activityThread = Class.forName("android.app.ActivityThread");
        try {
            Object thread = activityThread.getMethod("systemMain").invoke(null);
            context = activityThread.getMethod("getSystemContext").invoke(thread);
        } catch (Throwable ignored) { }
        if (context == null)
            context = activityThread.getMethod("currentApplication").invoke(null);
        if (context == null)
            throw new IllegalStateException("Context sistem tidak didapat");
        Method getSystemService = context.getClass().getMethod("getSystemService", String.class);
        audioManager = getSystemService.invoke(context, "audio");
        if (audioManager == null)
            throw new IllegalStateException("AudioManager tidak didapat");
        this.context = context;
    }

    private Object context;

    /** Jenis-jenis perangkat keluaran yang sedang tersambung, sebagai tanda perubahan. */
    private String tandaPerangkat() {
        try {
            if (audioManager == null) return "?";
            Method getDevices = audioManager.getClass().getMethod("getDevices", int.class);
            Object[] perangkat = (Object[]) getDevices.invoke(audioManager, GET_DEVICES_OUTPUTS);
            StringBuilder sb = new StringBuilder();
            if (perangkat != null)
                for (Object d : perangkat) {
                    int jenis = (Integer) d.getClass().getMethod("getType").invoke(d);
                    sb.append(jenis).append(',');
                }
            return sb.toString();
        } catch (Throwable t) {
            return "?"; // tidak bisa membaca perangkat: pakai jenis bawaan di bawah
        }
    }

    /** Jenis perangkat tujuan untuk satu jenis rute, utamakan yang benar-benar tersambung. */
    private int jenisPerangkat(String jenisRute, String tanda) {
        if (jenisRute.equals("speaker")) return TYPE_BUILTIN_SPEAKER;
        if (jenisRute.equals("bt")) {
            for (int calon : new int[]{TYPE_BLUETOOTH_A2DP, TYPE_BLE_HEADSET, TYPE_HEARING_AID})
                if (tanda.contains(calon + ",")) return calon;
            return TYPE_BLUETOOTH_A2DP;
        }
        // wired
        for (int calon : new int[]{TYPE_WIRED_HEADSET, TYPE_WIRED_HEADPHONES, TYPE_USB_HEADSET})
            if (tanda.contains(calon + ",")) return calon;
        return TYPE_WIRED_HEADSET;
    }

    /** Terapkan isi berkas peta: satu AudioMix per baris rute, satu AudioPolicy. */
    private void terapkan(String teksPeta) {
        ruteTerpasang.clear();
        galatTerakhir = "";
        lepasPolicy();
        List<String[]> barisRute = new ArrayList<>();
        for (String baris : teksPeta.split("\n")) {
            baris = baris.trim();
            int titik = baris.indexOf(':');
            if (titik <= 0) continue;
            String jenis = baris.substring(0, titik).trim();
            String uid = baris.substring(titik + 1).trim();
            if (jenis.equals("speaker") || jenis.equals("bt") || jenis.equals("wired"))
                barisRute.add(new String[]{jenis, uid});
        }
        if (barisRute.isEmpty()) return; // tidak ada yang diatur: tidak ada policy
        if (audioManager == null) {
            galatTerakhir = galatSiap.isEmpty() ? "AudioManager belum siap" : galatSiap;
            return; // sebab siap-gagal yang lebih rinci dipertahankan
        }
        try {
            Class<?> kelasRule = Class.forName("android.media.AudioMixingRule");
            Class<?> kelasRuleBuilder = Class.forName("android.media.AudioMixingRule$Builder");
            Class<?> kelasMix = Class.forName("android.media.AudioMix");
            Class<?> kelasMixBuilder = Class.forName("android.media.AudioMix$Builder");
            Class<?> kelasPolicy = Class.forName("android.media.AudioPolicy");
            Class<?> kelasPolicyBuilder = Class.forName("android.media.AudioPolicy$Builder");
            Class<?> kelasContext = Class.forName("android.content.Context");

            Object policyBuilder = kelasPolicyBuilder
                    .getConstructor(kelasContext).newInstance(context);
            Method addMix = kelasPolicyBuilder.getMethod("addMix", kelasMix);
            String tanda = tandaPerangkat();
            List<String> calonTerpasang = new ArrayList<>();

            for (String[] r : barisRute) {
                int uid = Integer.parseInt(r[1]);
                Object ruleBuilder = kelasRuleBuilder.getConstructor().newInstance();
                kelasRuleBuilder.getMethod("addRule", int.class, Object.class)
                        .invoke(ruleBuilder, RULE_MATCH_UID, uid);
                Object rule = kelasRuleBuilder.getMethod("build").invoke(ruleBuilder);

                Constructor<?> mixCtor = kelasMixBuilder.getConstructor(kelasRule);
                Object mixBuilder = mixCtor.newInstance(rule);
                kelasMixBuilder.getMethod("setRouteFlags", int.class)
                        .invoke(mixBuilder, ROUTE_FLAG_RENDER);
                kelasMixBuilder.getMethod("setDeviceType", int.class)
                        .invoke(mixBuilder, jenisPerangkat(r[0], tanda));
                Object mix = kelasMixBuilder.getMethod("build").invoke(mixBuilder);
                addMix.invoke(policyBuilder, mix);
                calonTerpasang.add(r[0] + ":" + uid);
            }

            Object policy = kelasPolicyBuilder.getMethod("build").invoke(policyBuilder);
            Method register = audioManager.getClass()
                    .getMethod("registerAudioPolicy", kelasPolicy);
            Object hasil = register.invoke(audioManager, policy);
            int kode = (hasil instanceof Integer) ? (Integer) hasil : 0;
            if (kode != 0) {
                galatTerakhir = "registerAudioPolicy menolak, kode " + kode;
                return;
            }
            policyAktif = policy;
            ruteTerpasang.addAll(calonTerpasang);
        } catch (Throwable t) {
            galatTerakhir = "terapkan rute gagal: " + sebab(t);
            policyAktif = null;
        }
    }

    /**
     * Fokus Audio Ganda (multi audio focus) persis lama: hanya
     * disentuh sesudah pengguna memutuskan di aplikasi. Tanpa ini
     * video/pesan suara aplikasi lain mengambil fokus dan musik
     * menjeda sendiri; panggilan tetap menjeda semuanya. Mengganti
     * pengaturan mengirim satu kehilangan fokus, jadi musik yang
     * tadinya berbunyi dilanjutkan lagi.
     */
    private void terapkanFokusGanda() {
        if (fokusGanda.isEmpty()) return; // belum memutuskan: jangan sentuh
        boolean on = fokusGanda.equals("on");
        try {
            boolean kini = "1".equals(sh(
                    "settings get system multi_audio_focus_enabled"));
            if (kini == on) { statusFokus = fokusGanda; return; }
            boolean was = adaYangBerbunyi();
            Object as = layananAudio();
            as.getClass().getMethod("setMultiAudioFocusEnabled", boolean.class)
                    .invoke(as, on);
            sh("settings put system multi_audio_focus_enabled " + (on ? 1 : 0));
            statusFokus = fokusGanda;
            for (int i = 0; was && i < 8; i++) {
                tidur(1000);
                if (!adaYangBerbunyi()) {
                    sh("cmd media_session dispatch play");
                    return;
                }
            }
        } catch (Throwable t) {
            statusFokus = "galat: " + sebab(t);
        }
    }

    private static Object layananAudio() throws Exception {
        Object binder = Class.forName("android.os.ServiceManager")
                .getMethod("getService", String.class).invoke(null, "audio");
        Class<?> iBinder = Class.forName("android.os.IBinder");
        return Class.forName("android.media.IAudioService$Stub")
                .getMethod("asInterface", iBinder).invoke(null, binder);
    }

    private boolean adaYangBerbunyi() {
        try {
            Object as = layananAudio();
            java.util.List<?> daftar = (java.util.List<?>) as.getClass()
                    .getMethod("getActivePlaybackConfigurations").invoke(as);
            for (Object c : daftar)
                if ((Integer) c.getClass().getMethod("getPlayerState")
                        .invoke(c) == 2) return true; // STARTED
        } catch (Throwable ignored) { }
        return false;
    }

    private static String sh(String perintah) {
        try {
            Process p = Runtime.getRuntime()
                    .exec(new String[]{"sh", "-c", perintah});
            String keluar = new java.io.BufferedReader(
                    new java.io.InputStreamReader(p.getInputStream()))
                    .readLine();
            p.waitFor();
            return keluar == null ? "" : keluar.trim();
        } catch (Throwable t) {
            return "";
        }
    }

    private void lepasPolicy() {
        if (policyAktif == null || audioManager == null) { policyAktif = null; return; }
        try {
            Class<?> kelasPolicy = Class.forName("android.media.AudioPolicy");
            audioManager.getClass().getMethod("unregisterAudioPolicy", kelasPolicy)
                    .invoke(audioManager, policyAktif);
        } catch (Throwable t) {
            galatTerakhir = "lepas policy gagal: " + sebab(t);
        }
        policyAktif = null;
    }

    private void tulisStatus() {
        try {
            String isi = MesinRute.keTeksStatus(
                    pid, ruteTerpasang, galatTerakhir, System.currentTimeMillis());
            if (!statusFokus.isEmpty())
                isi += "multifocus=" + statusFokus.replace('\n', ' ') + "\n";
            tulisTeks(berkasStatus, isi);
        } catch (Throwable ignored) {
            // Berkas status tidak bisa ditulis: tidak ada tempat lain untuk melapor.
        }
    }

    // ---- pembantu berkas & lain-lain, tulis sendiri ----

    private static String bacaTeks(File f) throws Exception {
        return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
    }

    /** Tulis lewat berkas sementara lalu ganti nama, supaya pembaca tidak
     *  pernah melihat isi separuh. */
    private static void tulisTeks(File f, String isi) throws Exception {
        File induk = f.getParentFile();
        if (induk != null) induk.mkdirs();
        File sementara = new File(f.getPath() + ".tmp");
        Files.write(sementara.toPath(), isi.getBytes(StandardCharsets.UTF_8));
        if (!sementara.renameTo(f)) {
            Files.write(f.toPath(), isi.getBytes(StandardCharsets.UTF_8));
            sementara.delete();
        }
    }

    private static int pidSendiri() {
        try {
            Class<?> proses = Class.forName("android.os.Process");
            return (Integer) proses.getMethod("myPid").invoke(null);
        } catch (Throwable ignored) { }
        try {
            String nama = new File("/proc/self").getCanonicalFile().getName();
            return Integer.parseInt(nama);
        } catch (Throwable ignored) { }
        return -1;
    }

    private static String sebab(Throwable t) {
        Throwable inti = t;
        while (inti.getCause() != null) inti = inti.getCause(); // kupas InvocationTargetException
        String pesan = inti.getMessage();
        return inti.getClass().getSimpleName() + (pesan != null ? ": " + pesan : "");
    }

    private static void tidur(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) { }
    }
}
