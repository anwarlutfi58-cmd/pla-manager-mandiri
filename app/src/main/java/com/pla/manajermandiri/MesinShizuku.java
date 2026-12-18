package com.pla.manajermandiri;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.ParcelFileDescriptor;
import android.os.Parcelable;
import android.os.RemoteException;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Klien Shizuku buatan sendiri dari nol, nol pustaka Shizuku.
 * Ditulis dari protokol publik Shizuku (API v11+):
 *
 *  - Aplikasi menyatakan uses-permission
 *    "moe.shizuku.manager.permission.API_V23" dan provider
 *    "${applicationId}.shizuku"; server Shizuku (jalan sebagai
 *    shell/root) mengirim binder-nya ke provider itu lewat
 *    ContentProvider.call("sendBinder", ...) dengan extra
 *    "moe.shizuku.privileged.api.intent.extra.BINDER" berisi
 *    Parcelable pembungkus binder (lihat ShizukuProvider).
 *  - Binder itu IShizukuService (descriptor
 *    "moe.shizuku.server.IShizukuService"). Nomor metode AIDL
 *    publiknya: getVersion=2, getUid=3, checkPermission=4,
 *    requestPermission=5, shouldShowRequestPermissionRationale=6,
 *    newProcess=7, getSystemProperty=9, addUserService=11,
 *    attachApplication=17. Kode transaksi Binder = nomor AIDL + 1
 *    (FIRST_CALL_TRANSACTION), jadi di bawah dipakai 3/4/5/6/8/18.
 *  - Sesudah binder diterima, klien wajib attachApplication
 *    dengan callback IShizukuApplication; server membalas lewat
 *    bindApplication(Bundle) berisi uid server, versi, konteks
 *    SELinux dan bendera "allowed" (izin aplikasi ini), dan
 *    mengirim hasil permintaan izin lewat
 *    dispatchPermissionConfirmationResult(requestCode, hasil).
 *  - newProcess(cmd, env, dir) mengembalikan IRemoteProcess
 *    (descriptor "moe.shizuku.server.IRemoteProcess"):
 *    getOutputStream=0 (stdin proses), getInputStream=1 (stdout),
 *    getErrorStream=2 (stderr), waitFor=3, exitValue=4,
 *    destroy=5; kode transaksi = nomor + 1.
 *
 * BATAS JUJUR — yang belum terbukti di HP sungguhan:
 *  - Nama kelas Parcelable pembungkus binder dari server tidak
 *    diandalkan: Bundle dibuka dengan classloader yang memetakan
 *    kelas apa pun berakhiran ".BinderContainer" ke kelas
 *    pembungkus buatan sendiri di berkas ini (isinya satu
 *    writeStrongBinder, format parcel publiknya). Bila format
 *    itu berubah, binder gagal diterima dan status mengaku
 *    belum tersambung, tidak mengarang.
 *  - Kunci Bundle attachApplication/bindApplication tidak
 *    diandalkan satu nama persis: nama paket dikirim di beberapa
 *    kunci calon, dan balasan dibaca dengan memindai kunci yang
 *    mengandung "allowed"/"uid"/"version". Izin juga dibuktikan
 *    lewat izin runtime API_V23 yang diberikan/dicabut server.
 *  - Kode transaksi requestPermission (6) disimpulkan dari urutan
 *    nomor AIDL publik di antara checkPermission dan newProcess
 *    yang keduanya terkonfirmasi; belum dibuktikan di HP.
 * Jalan ADB bawaan tetap cadangan utama bila Shizuku tidak ada,
 * tidak jalan, atau izinnya belum diberikan.
 */
public final class MesinShizuku {
    private MesinShizuku() {}

    static final String PAKET_SHIZUKU = "moe.shizuku.privileged.api";
    static final String IZIN_API = "moe.shizuku.manager.permission.API_V23";
    static final String METODE_KIRIM_BINDER = "sendBinder";
    static final String EXTRA_BINDER =
            "moe.shizuku.privileged.api.intent.extra.BINDER";

    private static final String DESKRIPTOR_LAYANAN =
            "moe.shizuku.server.IShizukuService";
    private static final String DESKRIPTOR_APLIKASI =
            "moe.shizuku.server.IShizukuApplication";
    private static final String DESKRIPTOR_PROSES =
            "moe.shizuku.server.IRemoteProcess";

    // Kode transaksi = nomor metode AIDL publik + 1.
    private static final int TRANSAKSI_GET_VERSION = 3;
    private static final int TRANSAKSI_GET_UID = 4;
    private static final int TRANSAKSI_CHECK_PERMISSION = 5;
    private static final int TRANSAKSI_REQUEST_PERMISSION = 6;
    private static final int TRANSAKSI_NEW_PROCESS = 8;
    private static final int TRANSAKSI_ATTACH_APPLICATION = 18;

    // IRemoteProcess: nomor AIDL 0..5, transaksi = nomor + 1.
    private static final int PROSES_GET_OUTPUT_STREAM = 1;
    private static final int PROSES_GET_INPUT_STREAM = 2;
    private static final int PROSES_GET_ERROR_STREAM = 3;
    private static final int PROSES_WAIT_FOR = 4;
    private static final int PROSES_DESTROY = 6;

    private static volatile IBinder binder;
    private static volatile String namaPaket;
    private static volatile Boolean diizinkan;
    private static volatile int uidServer = -1;
    private static volatile int versiServer = -1;
    private static volatile String galatTerakhir;

    /** Hasil perintah shell lewat Shizuku. */
    public interface Hasil {
        void selesai(boolean berhasil, String keluaran);
    }

    /** Pembungkus binder format parcel publik Shizuku: satu binder. */
    public static class BinderContainer implements Parcelable {
        public IBinder binder;

        public BinderContainer() {}

        BinderContainer(Parcel masuk) {
            binder = masuk.readStrongBinder();
        }

        public void writeToParcel(Parcel keluar, int flags) {
            keluar.writeStrongBinder(binder);
        }

        public int describeContents() { return 0; }

        public static final Creator<BinderContainer> CREATOR =
                new Creator<BinderContainer>() {
                    public BinderContainer createFromParcel(Parcel masuk) {
                        return new BinderContainer(masuk);
                    }
                    public BinderContainer[] newArray(int ukuran) {
                        return new BinderContainer[ukuran];
                    }
                };
    }

    /**
     * Classloader pembuka Bundle kiriman server: kelas pembungkus
     * binder apa pun namanya (berakhiran ".BinderContainer")
     * dipetakan ke BinderContainer buatan sendiri di atas, kelas
     * lain diteruskan ke classloader aplikasi.
     */
    static ClassLoader pemuatPembungkus() {
        final ClassLoader induk = MesinShizuku.class.getClassLoader();
        return new ClassLoader(induk) {
            @Override
            protected Class<?> loadClass(String nama, boolean selesaikan)
                    throws ClassNotFoundException {
                if (nama != null && nama.endsWith(".BinderContainer"))
                    return BinderContainer.class;
                return super.loadClass(nama, selesaikan);
            }
        };
    }

    /** Binder diterima dari ShizukuProvider; lampirkan aplikasi ini. */
    static void binderDiterima(Context c, IBinder b) {
        if (b == null) return;
        binder = b;
        namaPaket = c.getPackageName();
        diizinkan = null;
        try {
            b.linkToDeath(() -> {
                if (binder == b) {
                    binder = null;
                    diizinkan = null;
                    uidServer = -1;
                    versiServer = -1;
                }
            }, 0);
        } catch (RemoteException ignored) {}
        lampirkan();
    }

    /** attachApplication(callback, args) — wajib sebelum minta izin. */
    private static void lampirkan() {
        IBinder b = binder;
        if (b == null) return;
        Parcel data = Parcel.obtain();
        Parcel balasan = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESKRIPTOR_LAYANAN);
            data.writeStrongBinder(panggilanBalik);
            Bundle args = new Bundle();
            // Nama kunci persisnya belum terbukti; kirim di kunci
            // calon yang masuk akal, server membaca kuncinya sendiri
            // dan mengabaikan sisanya.
            args.putString("shizuku:package-name", namaPaket);
            args.putString("package-name", namaPaket);
            args.putString("packageName", namaPaket);
            args.putInt("shizuku:api-version", 13);
            args.putInt("api-version", 13);
            data.writeInt(1);
            args.writeToParcel(data, 0);
            b.transact(TRANSAKSI_ATTACH_APPLICATION, data, balasan, 0);
            balasan.readException();
        } catch (Exception e) {
            galatTerakhir = "attachApplication gagal: " + e;
        } finally {
            data.recycle();
            balasan.recycle();
        }
    }

    /** Callback IShizukuApplication: bindApplication + hasil izin. */
    private static final Binder panggilanBalik = new Binder() {
        @Override
        protected boolean onTransact(int kode, Parcel data, Parcel balasan,
                                     int flags) throws RemoteException {
            if (kode == 1) { // bindApplication(Bundle)
                data.enforceInterface(DESKRIPTOR_APLIKASI);
                Bundle isi = data.readInt() != 0
                        ? Bundle.CREATOR.createFromParcel(data) : null;
                if (isi != null) bacaBalasanLampiran(isi);
                if (balasan != null) balasan.writeNoException();
                return true;
            }
            if (kode == 2) { // dispatchPermissionConfirmationResult(int, int)
                data.enforceInterface(DESKRIPTOR_APLIKASI);
                data.readInt(); // requestCode
                int hasil = data.readInt();
                diizinkan = hasil == PackageManager.PERMISSION_GRANTED;
                if (balasan != null) balasan.writeNoException();
                return true;
            }
            return super.onTransact(kode, data, balasan, flags);
        }
    };

    /** Baca balasan lampiran dengan memindai nama kunci (lihat batas jujur). */
    private static void bacaBalasanLampiran(Bundle isi) {
        for (String kunci : isi.keySet()) {
            Object nilai = isi.get(kunci);
            String k = kunci.toLowerCase(java.util.Locale.ROOT);
            if (k.contains("allowed") && nilai instanceof Boolean)
                diizinkan = (Boolean) nilai;
            else if (k.contains("uid") && nilai instanceof Integer)
                uidServer = (Integer) nilai;
            else if (k.contains("version") && nilai instanceof Integer
                    && versiServer < 0)
                versiServer = (Integer) nilai;
        }
    }

    /** Binder Shizuku diterima dan masih hidup? */
    public static boolean hidup() {
        IBinder b = binder;
        return b != null && b.isBinderAlive() && b.pingBinder();
    }

    public static int uidServer() {
        if (uidServer >= 0) return uidServer;
        return bacaInt(TRANSAKSI_GET_UID, -1);
    }

    public static int versiServer() {
        if (versiServer >= 0) return versiServer;
        return bacaInt(TRANSAKSI_GET_VERSION, -1);
    }

    public static String galatTerakhir() { return galatTerakhir; }

    /**
     * Izin aplikasi ini memakai Shizuku: bendera allowed dari
     * server, atau izin runtime API_V23 yang diberikan server.
     */
    public static boolean izinAda(Context c) {
        if (!hidup()) return false;
        if (Boolean.TRUE.equals(diizinkan)) return true;
        try {
            return c.getPackageManager().checkPermission(IZIN_API,
                    c.getPackageName()) == PackageManager.PERMISSION_GRANTED;
        } catch (Exception e) {
            return false;
        }
    }

    /** Minta izin ke server; dialog konfirmasi ditampilkan Shizuku. */
    public static boolean mintaIzin(int kodePermintaan) {
        IBinder b = binder;
        if (b == null || !hidup()) return false;
        Parcel data = Parcel.obtain();
        Parcel balasan = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESKRIPTOR_LAYANAN);
            data.writeInt(kodePermintaan);
            b.transact(TRANSAKSI_REQUEST_PERMISSION, data, balasan, 0);
            balasan.readException();
            return true;
        } catch (Exception e) {
            galatTerakhir = "requestPermission gagal: " + e;
            return false;
        } finally {
            data.recycle();
            balasan.recycle();
        }
    }

    /** checkPermission(String): izin milik server sendiri (shell/root). */
    public static int periksaIzinServer(String izin) {
        IBinder b = binder;
        if (b == null) return PackageManager.PERMISSION_DENIED;
        Parcel data = Parcel.obtain();
        Parcel balasan = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESKRIPTOR_LAYANAN);
            data.writeString(izin);
            b.transact(TRANSAKSI_CHECK_PERMISSION, data, balasan, 0);
            balasan.readException();
            return balasan.readInt();
        } catch (Exception e) {
            galatTerakhir = "checkPermission gagal: " + e;
            return PackageManager.PERMISSION_DENIED;
        } finally {
            data.recycle();
            balasan.recycle();
        }
    }

    private static int bacaInt(int transaksi, int bawaan) {
        IBinder b = binder;
        if (b == null) return bawaan;
        Parcel data = Parcel.obtain();
        Parcel balasan = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESKRIPTOR_LAYANAN);
            b.transact(transaksi, data, balasan, 0);
            balasan.readException();
            return balasan.readInt();
        } catch (Exception e) {
            galatTerakhir = "transaksi " + transaksi + " gagal: " + e;
            return bawaan;
        } finally {
            data.recycle();
            balasan.recycle();
        }
    }

    /**
     * Jalankan satu perintah shell lewat newProcess({"sh","-c",...})
     * di utas latar; keluaran stdout+stderr digabung, berhasil =
     * kode keluar 0. Hasil dipanggil dari utas latar.
     */
    public static void jalankanShell(String perintah, Hasil hasil) {
        new Thread(() -> {
            try {
                hasil.selesai(true, jalankanShellTunggu(perintah));
            } catch (Exception e) {
                hasil.selesai(false, String.valueOf(e.getMessage() != null
                        ? e.getMessage() : e));
            }
        }, "shizuku-shell").start();
    }

    /** Seperti jalankanShell tetapi menunggu; melempar bila gagal. */
    static String jalankanShellTunggu(String perintah) throws Exception {
        IBinder proses = prosesBaru(new String[]{"sh", "-c", perintah});
        ParcelFileDescriptor keluarFd = aliranProses(proses,
                PROSES_GET_INPUT_STREAM);
        ParcelFileDescriptor galatFd = aliranProses(proses,
                PROSES_GET_ERROR_STREAM);
        StringBuilder tampung = new StringBuilder();
        Thread pembacaGalat = pembaca(galatFd, tampung);
        bacaHabis(keluarFd, tampung);
        if (pembacaGalat != null) pembacaGalat.join(3000);
        int kode = tungguProses(proses);
        String keluaran = tampung.toString();
        if (kode != 0)
            throw new Exception("perintah shell keluar dengan kode " + kode
                    + (keluaran.trim().isEmpty() ? ""
                            : ": " + keluaran.trim()));
        return keluaran;
    }

    /** newProcess(cmd, env=null, dir=null) -> binder IRemoteProcess. */
    private static IBinder prosesBaru(String[] perintah) throws Exception {
        IBinder b = binder;
        if (b == null || !hidup())
            throw new Exception("Shizuku belum tersambung");
        Parcel data = Parcel.obtain();
        Parcel balasan = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESKRIPTOR_LAYANAN);
            data.writeStringArray(perintah);
            data.writeStringArray(null);
            data.writeString(null);
            b.transact(TRANSAKSI_NEW_PROCESS, data, balasan, 0);
            balasan.readException();
            IBinder proses = balasan.readStrongBinder();
            if (proses == null)
                throw new Exception("newProcess tidak memberi proses");
            return proses;
        } finally {
            data.recycle();
            balasan.recycle();
        }
    }

    /** Satu aliran proses (stdout/stderr) sebagai ParcelFileDescriptor. */
    private static ParcelFileDescriptor aliranProses(IBinder proses, int kode)
            throws Exception {
        Parcel data = Parcel.obtain();
        Parcel balasan = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESKRIPTOR_PROSES);
            proses.transact(kode, data, balasan, 0);
            balasan.readException();
            if (balasan.readInt() == 0) return null;
            return ParcelFileDescriptor.CREATOR.createFromParcel(balasan);
        } finally {
            data.recycle();
            balasan.recycle();
        }
    }

    private static int tungguProses(IBinder proses) throws Exception {
        Parcel data = Parcel.obtain();
        Parcel balasan = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESKRIPTOR_PROSES);
            proses.transact(PROSES_WAIT_FOR, data, balasan, 0);
            balasan.readException();
            return balasan.readInt();
        } finally {
            data.recycle();
            balasan.recycle();
        }
    }

    /** Hentikan proses jauh (destroy) — dipakai bila perlu memaksa. */
    static void hancurkanProses(IBinder proses) {
        if (proses == null) return;
        Parcel data = Parcel.obtain();
        Parcel balasan = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESKRIPTOR_PROSES);
            proses.transact(PROSES_DESTROY, data, balasan, 0);
            balasan.readException();
        } catch (Exception ignored) {
        } finally {
            data.recycle();
            balasan.recycle();
        }
    }

    private static Thread pembaca(ParcelFileDescriptor fd,
                                  StringBuilder tampung) {
        if (fd == null) return null;
        Thread t = new Thread(() -> {
            try { bacaHabis(fd, tampung); } catch (Exception ignored) {}
        }, "shizuku-stderr");
        t.start();
        return t;
    }

    private static void bacaHabis(ParcelFileDescriptor fd,
                                  StringBuilder tampung) throws Exception {
        if (fd == null) return;
        try (InputStream masuk = new ParcelFileDescriptor.AutoCloseInputStream(fd);
             ByteArrayOutputStream keluar = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = masuk.read(buf)) > 0) keluar.write(buf, 0, n);
            synchronized (tampung) {
                tampung.append(new String(keluar.toByteArray(),
                        StandardCharsets.UTF_8));
            }
        }
    }
}
