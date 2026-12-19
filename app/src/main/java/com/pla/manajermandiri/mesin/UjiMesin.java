package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Uji terukur mesin mandiri. Dijalankan di CI sebelum build APK.
 * Isi uji terpisah per mesin di UjiMesin*.java; berkas ini hanya
 * penghitung, pembantu bersama, dan urutan menjalankan uji. */
public class UjiMesin {
    // Keadaan bersama antar-kelas uji (dulu variabel lokal main):
    // fs/bass/tinggi disiapkan main, a440 disiapkan UjiMesinAudio.
    static int fs;
    static float[] bass, tinggi, a440;

    static int lulus = 0;

    static void cek(boolean ok, String nama) {
        if (!ok) throw new AssertionError("GAGAL: " + nama);
        lulus++; System.out.println("LULUS " + nama);
    }

    static byte[] hexKeByte(String hex) {
        byte[] b = new byte[hex.length() / 2];
        for (int i = 0; i < b.length; i++)
            b[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        return b;
    }

    static String byteKeHex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    static byte[] gabungUji(byte[] a, byte[] b) {
        byte[] hasil = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, hasil, a.length, b.length);
        return hasil;
    }

    static float[] nada(int fs, double f, double detik, double amp) {
        int n = (int) (fs * detik);
        float[] o = new float[n * 2];
        for (int i = 0; i < n; i++) {
            float v = (float) (amp * Math.sin(2 * Math.PI * f * i / fs));
            o[i * 2] = v; o[i * 2 + 1] = v;
        }
        return o;
    }

    /** Gain crossover terukur pada satu frekuensi nada murni. */
    static double gainNada(boolean editor, int fs, double frek,
                           double[] frekPersen, double[] volPersen) {
        float[] x = nada(fs, frek, 1, 0.25);
        float[] y = editor
                ? MesinAudio.crossoverEditor(x, fs, frekPersen, volPersen)
                : MesinAudio.crossover(x, fs, frekPersen, volPersen);
        return MesinAudio.energiFrek(y, fs, frek)
                / MesinAudio.energiFrek(x, fs, frek);
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("java.net.preferIPv4Stack", "true");
        Locale.setDefault(Locale.US); // format desimal titik di uji ukuran
        fs = 44100;
        bass = nada(fs, 60, 1, 0.5);
        tinggi = nada(fs, 8000, 1, 0.5);
        UjiMesinAudio.jalankan();
        UjiMesinBerkas.jalankan();
        UjiMesinFormatAudio.jalankan();
        UjiMesinDekodeLanjut.jalankan();
        UjiMesinDekodeVarian.jalankan();
        UjiDekodeAudio2.jalankan();
        UjiMesinPdf.jalankan();
        UjiMesinRuteProyek.jalankan();
        UjiMesinKripto.jalankan();
        UjiMesinPenyimpanan.jalankan();
        UjiMesinDaftar.jalankan();
        UjiMesinEditorAudio.jalankan();
        UjiMesinAliran.jalankan();
        UjiMesinEksporAliran.jalankan();
        UjiMesinNadaTempo.jalankan();
        UjiMesinKolomSaklar.jalankan();
        UjiMesinTransfer.jalankan();
        UjiMesinFormat.jalankan();
        UjiEksporAudio.jalankan();
        UjiDokumenBaru.jalankan();
        UjiSisaAudio.main(args); lulus++;
        UjiSisaArsip.main(args); lulus++;
        UjiSisaPdfR6.main(args); lulus++;
        UjiSisaNotif.main(args); lulus++;
        UjiSisaVideoGambar.jalankan();
        System.out.println("SEMUA UJI MESIN LULUS: " + lulus);
    }
}
