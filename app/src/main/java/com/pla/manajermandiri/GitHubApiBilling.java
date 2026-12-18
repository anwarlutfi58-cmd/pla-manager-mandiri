package com.pla.manajermandiri;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.util.*;

/** Bagian GitHubApi: pemakaian, limit dan langganan GitHub.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk GitHubApi, bukan layar/kelas tersendiri. */
abstract class GitHubApiBilling extends GitHubApiOperasi {
    /** Pemakaian, limit & langganan persis lama (menu 11 halaman utama). */
    public static String pemakaianBilling(Context c) {
        String login = loginSaya(c);
        if (login.isEmpty()) return "Tidak bisa membaca akun dari token.";
        StringBuilder sb = new StringBuilder();
        try {
            Hasil pengguna = get(c, "/user");
            if (pengguna.ok()) {
                String paket = ambilString(ambilMentah(pengguna.isi, "plan"), "name");
                sb.append("Paket langganan saat ini: ")
                        .append(paket.isEmpty() ? "free" : paket).append("\n\n");
            }
            Hasil aksi = get(c, "/users/" + seg(login) + "/settings/billing/actions");
            if (aksi.ok()) {
                double terpakai = ambilDesimal(aksi.isi, "total_minutes_used", 0);
                double jatah = ambilDesimal(aksi.isi, "included_minutes", 0);
                double berbayar = ambilDesimal(aksi.isi, "total_paid_minutes_used", 0);
                double sisa = Math.max(0, jatah - terpakai);
                int persen = jatah > 0 ? (int) (terpakai * 100 / jatah) : 0;
                sb.append("PEMAKAIAN GITHUB ACTIONS (build):\n");
                sb.append("• Terpakai: ").append((int) terpakai)
                        .append(" menit dari jatah ").append((int) jatah)
                        .append(" menit (").append(persen).append("%)\n");
                sb.append("• Sisa kuota: ").append((int) sisa).append(" menit\n");
                sb.append("• Menit berbayar (di luar jatah): ")
                        .append((int) berbayar).append(" menit\n");
                if (jatah <= 0)
                    sb.append("• Status limit: paket ini tidak memberi jatah menit gratis.\n");
                else if (terpakai >= jatah)
                    sb.append("• Status limit: SUDAH MELEWATI batas jatah — build berikutnya bisa ditagih/dibatasi.\n");
                else if (persen >= 80)
                    sb.append("• Status limit: MENDEKATI batas (sudah ")
                            .append(persen).append("%).\n");
                else sb.append("• Status limit: aman, masih jauh dari batas.\n");
            } else {
                sb.append("Pemakaian Actions tidak terbaca (HTTP ").append(aksi.kode)
                        .append("). Pada sebagian akun pribadi, GitHub hanya menampilkan "
                                + "angka ini di halaman Billing situs.\n");
            }
            Hasil simpan = get(c, "/users/" + seg(login)
                    + "/settings/billing/shared-storage");
            if (simpan.ok()) {
                double pakaiGb = ambilDesimal(simpan.isi,
                        "total_gigabytes_bandwidth_used", 0);
                double jatahGb = ambilDesimal(simpan.isi,
                        "included_gigabytes_bandwidth", 0);
                double sisaGb = Math.max(0, jatahGb - pakaiGb);
                sb.append("\nPENYIMPANAN BERSAMA (artefak & rilis):\n");
                sb.append("• Terpakai: ")
                        .append(String.format(Locale.US, "%.2f", pakaiGb))
                        .append(" GB dari ")
                        .append(String.format(Locale.US, "%.0f", jatahGb)).append(" GB\n");
                sb.append("• Sisa: ")
                        .append(String.format(Locale.US, "%.2f", sisaGb)).append(" GB\n");
            }
        } catch (Exception e) { sb.append("Error: ").append(e.getMessage()); }
        return sb.toString();
    }
}
