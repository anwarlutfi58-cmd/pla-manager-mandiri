package com.pla.manajermandiri.mesin;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.CRC32;

/**
 * Logika multi-volume RAR4/RAR5 buatan sendiri: pola nama volume
 * berikutnya/sebelumnya, pencarian volume di folder yang sama atau
 * dari berkas pilihan pengguna, dan aliran data paket yang
 * menyambung bagian-bagian berkas terbelah antar volume menjadi
 * satu aliran utuh untuk dekoder.
 *
 * Pola nama yang dikenali: gaya baru "arsip.part1.rar" ->
 * "arsip.part2.rar" (lebar angka dipertahankan, mis. part01 ->
 * part02, part001 -> part002) dan gaya lama "arsip.rar" ->
 * "arsip.r00" -> "arsip.r01" ... -> "arsip.r99" -> "arsip.s00".
 * Bila volume berikutnya tidak ada, dilempar
 * {@link MesinArsipRar7z.PerluVolumeBerikutnya} berisi nama berkas
 * yang dicari, persis pola PerluSandiException: antarmuka meminta
 * pengguna memilih berkas itu lalu ekstrak diulang dengan berkas
 * pilihan tersebut.
 */
final class VolumeRar {
    private VolumeRar() {}

    /** Satu bagian data paket berkas di dalam satu volume. */
    static final class Bagian {
        final File berkas;
        final long geser;
        final long ukuran;
        /** CRC32 data paket bagian ini dari kepala berkas; -1 bila
         *  kepala tidak menyediakannya. Hanya bermakna bila
         *  {@link #crcPaketAda}: pada berkas terbelah, kepala bagian
         *  yang masih berlanjut ke volume berikutnya menyimpan CRC
         *  data paket bagian itu, sedangkan kepala bagian terakhir
         *  menyimpan CRC32 berkas utuh. */
        final long crcPaket;
        final boolean crcPaketAda;

        Bagian(File berkas, long geser, long ukuran, long crcPaket,
                boolean crcPaketAda) {
            this.berkas = berkas;
            this.geser = geser;
            this.ukuran = ukuran;
            this.crcPaket = crcPaket;
            this.crcPaketAda = crcPaketAda;
        }
    }

    /** Satu berkas di dalam arsip, mungkin terbelah antar volume. */
    static final class Entri {
        String nama;
        boolean folder;
        boolean tautan;
        long ukuranAsli;
        /** CRC32 berkas utuh dari kepala bagian terakhir; -1 bila
         *  arsip tidak menyediakannya (RAR5). */
        long crcBerkas = -1;
        int metode;
        int versiUnp;
        long infoKompresi;
        boolean solid;
        boolean ukuranTakDiketahui;
        final List<Bagian> bagian = new ArrayList<>();

        long totalPaket() {
            long total = 0;
            for (Bagian b : bagian) total += b.ukuran;
            return total;
        }
    }

    // ---------- pola nama volume ----------

    /** Nama volume berikutnya menurut pola nama volume kini. */
    static String namaBerikutnya(String nama, boolean gayaPart) {
        return calonBerikutnya(nama, gayaPart).get(0);
    }

    /**
     * Calon nama volume berikutnya, urutan dari yang paling mungkin.
     * gayaPart true berarti arsip memakai penamaan .partN.rar
     * (RAR5 selalu, RAR4 bila bendera penomoran baru menyala);
     * dipakai bila nama volume kini polos "arsip.rar".
     */
    static List<String> calonBerikutnya(String nama, boolean gayaPart) {
        List<String> calon = new ArrayList<>();
        String rendah = nama.toLowerCase(Locale.US);
        int part = rendah.lastIndexOf(".part");
        if (part > 0) {
            String ekor = nama.substring(part + 5);
            String angka = angkaAwal(ekor);
            if (!angka.isEmpty()) {
                String sisa = ekor.substring(angka.length());
                if (sisa.isEmpty() || sisa.equalsIgnoreCase(".rar")) {
                    long berikut = Long.parseLong(angka) + 1;
                    String awalan = nama.substring(0, part + 5);
                    calon.add(awalan + pad(berikut, angka.length()) + sisa);
                    String tanpaPad = awalan + berikut + sisa;
                    if (!tanpaPad.equals(calon.get(0))) calon.add(tanpaPad);
                    return calon;
                }
            }
        }
        if (rendah.endsWith(".rar") && nama.length() > 4) {
            String dasar = nama.substring(0, nama.length() - 4);
            String ekstensi = nama.substring(nama.length() - 4);
            boolean hurufBesar = ekstensi.charAt(1) == 'R';
            if (gayaPart) {
                calon.add(dasar + ".part2" + ekstensi);
                calon.add(dasar + ".part02" + ekstensi);
                calon.add(dasar + (hurufBesar ? ".R00" : ".r00"));
            } else {
                calon.add(dasar + (hurufBesar ? ".R00" : ".r00"));
                calon.add(dasar + ".part2" + ekstensi);
                calon.add(dasar + ".part02" + ekstensi);
            }
            return calon;
        }
        // Gaya lama: .r00 -> .r01 ... .r99 -> .s00 (juga dicoba
        // .r100, lalu .r101 dan seterusnya).
        int titik = nama.lastIndexOf('.');
        if (titik > 0 && nama.length() - titik >= 4) {
            char huruf = nama.charAt(titik + 1);
            String angka = nama.substring(titik + 2);
            if (Character.isLetter(huruf) && angkaSemua(angka)) {
                int nilai = Integer.parseInt(angka);
                String dasar = nama.substring(0, titik + 1);
                if (nilai == 99 && angka.length() == 2) {
                    calon.add(dasar + (char) (huruf + 1) + "00");
                    calon.add(dasar + huruf + "100");
                } else {
                    calon.add(dasar + huruf
                            + pad(nilai + 1, angka.length()));
                }
                return calon;
            }
        }
        // Nama tidak dikenal (diganti pengguna): tebak gaya part,
        // pengguna tetap bisa memilih berkasnya sendiri.
        String dasar = titik > 0 ? nama.substring(0, titik) : nama;
        calon.add(dasar + ".part2.rar");
        return calon;
    }

    /** Nama volume sebelumnya, atau null bila ini volume pertama. */
    static String namaSebelumnya(String nama) {
        String rendah = nama.toLowerCase(Locale.US);
        int part = rendah.lastIndexOf(".part");
        if (part > 0) {
            String ekor = nama.substring(part + 5);
            String angka = angkaAwal(ekor);
            if (!angka.isEmpty()) {
                String sisa = ekor.substring(angka.length());
                if (sisa.isEmpty() || sisa.equalsIgnoreCase(".rar")) {
                    long nilai = Long.parseLong(angka);
                    if (nilai <= 1) return null;
                    return nama.substring(0, part + 5)
                            + pad(nilai - 1, angka.length()) + sisa;
                }
            }
        }
        int titik = nama.lastIndexOf('.');
        if (titik > 0 && nama.length() - titik >= 4) {
            char huruf = nama.charAt(titik + 1);
            String angka = nama.substring(titik + 2);
            if (Character.isLetter(huruf) && angkaSemua(angka)) {
                int nilai = Integer.parseInt(angka);
                String dasar = nama.substring(0, titik);
                if (nilai == 100 && angka.length() == 3)
                    return dasar + "." + huruf + "99";
                if (nilai > 0)
                    return dasar + "." + huruf
                            + pad(nilai - 1, angka.length());
                if (huruf == 'r' || huruf == 'R')
                    return dasar + (huruf == 'R' ? ".RAR" : ".rar");
                return dasar + "." + (char) (huruf - 1) + "99";
            }
        }
        return null;
    }

    private static String angkaAwal(String s) {
        int i = 0;
        while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
        return s.substring(0, i);
    }

    private static boolean angkaSemua(String s) {
        if (s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++)
            if (!Character.isDigit(s.charAt(i))) return false;
        return true;
    }

    private static String pad(long nilai, int lebar) {
        String s = Long.toString(nilai);
        while (s.length() < lebar) s = "0" + s;
        return s;
    }

    // ---------- pencarian volume berikutnya ----------

    /**
     * Cari berkas volume berikutnya: pertama dari berkas pilihan
     * pengguna (kunci nama yang dicari), lalu di folder yang sama
     * dengan volume kini (peka huruf besar/kecil dicoba juga).
     * Tidak ketemu: lempar PerluVolumeBerikutnya berisi nama yang
     * dicari supaya antarmuka meminta pengguna memilihnya.
     */
    static File cariBerikutnya(File kini, Map<String, File> pilihan,
            boolean gayaPart)
            throws MesinArsipRar7z.PerluVolumeBerikutnya {
        List<String> calon = calonBerikutnya(kini.getName(), gayaPart);
        if (pilihan != null) {
            for (String nama : calon) {
                File f = pilihan.get(nama);
                if (f != null && f.isFile()) return f;
            }
            for (Map.Entry<String, File> e : pilihan.entrySet()) {
                for (String nama : calon) {
                    if (e.getKey().equalsIgnoreCase(nama)
                            && e.getValue() != null
                            && e.getValue().isFile())
                        return e.getValue();
                }
            }
        }
        File folder = kini.getParentFile();
        if (folder != null) {
            for (String nama : calon) {
                File f = new File(folder, nama);
                if (f.isFile()) return f;
            }
            File[] isi = folder.listFiles();
            if (isi != null) {
                for (String nama : calon) {
                    for (File f : isi) {
                        if (f.isFile()
                                && f.getName().equalsIgnoreCase(nama))
                            return f;
                    }
                }
            }
        }
        throw new MesinArsipRar7z.PerluVolumeBerikutnya(calon.get(0),
                false);
    }

    // ---------- aliran data paket antar volume ----------

    /** Aliran masuk yang menghitung posisi baca logisnya. */
    static final class AliranHitung extends InputStream {
        private final InputStream dasar;
        long posisi;

        AliranHitung(InputStream dasar) { this.dasar = dasar; }

        @Override public int read() throws IOException {
            int b = dasar.read();
            if (b >= 0) posisi++;
            return b;
        }

        @Override public int read(byte[] b, int off, int len)
                throws IOException {
            int r = dasar.read(b, off, len);
            if (r > 0) posisi += r;
            return r;
        }

        @Override public long skip(long n) throws IOException {
            long r = dasar.skip(n);
            if (r > 0) posisi += r;
            return r;
        }

        @Override public void close() throws IOException {
            dasar.close();
        }
    }

    /**
     * Aliran data paket satu berkas yang menyambung bagian-bagiannya
     * antar volume. CRC data paket bagian yang berlanjut diperiksa
     * saat bagian itu habis dibaca, sehingga berkas volume yang
     * salah pilih ketahuan dengan pesan yang jelas.
     */
    static InputStream aliranBagian(Entri entri) {
        return new BufferedInputStream(new AliranBagian(entri), 65536);
    }

    private static final class AliranBagian extends InputStream {
        private final Entri entri;
        private int indeks;
        private InputStream kini;
        private Bagian bagianKini;
        private CRC32 crcKini;
        private boolean habis;

        AliranBagian(Entri entri) { this.entri = entri; }

        private boolean bukaBerikutnya() throws IOException {
            tutupKini();
            if (indeks >= entri.bagian.size()) {
                habis = true;
                return false;
            }
            bagianKini = entri.bagian.get(indeks++);
            FileInputStream masuk = new FileInputStream(bagianKini.berkas);
            try {
                long sisaGeser = bagianKini.geser;
                while (sisaGeser > 0) {
                    long r = masuk.skip(sisaGeser);
                    if (r <= 0) {
                        if (masuk.read() < 0)
                            throw new IOException("Arsip terpotong: "
                                    + "bagian berkas \"" + entri.nama
                                    + "\" di volume "
                                    + bagianKini.berkas.getName()
                                    + " tidak ada.");
                        r = 1;
                    }
                    sisaGeser -= r;
                }
            } catch (IOException e) {
                masuk.close();
                throw e;
            }
            kini = new AliranTerbatas(masuk,
                    bagianKini.ukuran);
            crcKini = new CRC32();
            return true;
        }

        private void periksaCrcBagian() throws IOException {
            if (bagianKini != null && bagianKini.crcPaketAda
                    && bagianKini.crcPaket >= 0
                    && crcKini.getValue() != bagianKini.crcPaket)
                throw new IOException("Data paket berkas \""
                        + entri.nama + "\" di volume "
                        + bagianKini.berkas.getName()
                        + " tidak cocok CRC-nya; berkas volume itu "
                        + "salah atau rusak.");
        }

        private void tutupKini() throws IOException {
            if (kini != null) {
                kini.close();
                kini = null;
            }
        }

        @Override public int read() throws IOException {
            while (true) {
                if (habis) return -1;
                if (kini == null && !bukaBerikutnya()) return -1;
                int b = kini.read();
                if (b >= 0) {
                    crcKini.update(b);
                    return b;
                }
                periksaCrcBagian();
                tutupKini();
            }
        }

        @Override public int read(byte[] b, int off, int len)
                throws IOException {
            if (len == 0) return 0;
            while (true) {
                if (habis) return -1;
                if (kini == null && !bukaBerikutnya()) return -1;
                int r = kini.read(b, off, len);
                if (r > 0) {
                    crcKini.update(b, off, r);
                    return r;
                }
                if (r < 0) {
                    periksaCrcBagian();
                    tutupKini();
                }
            }
        }

        @Override public void close() throws IOException {
            habis = true;
            tutupKini();
        }
    }
}
