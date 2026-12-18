package com.pla.manajermandiri.mesin;

import java.io.*;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Mesin salin/pindah murni (tanpa Android), persis sifat
 * FileTransferManager pla-Manager lama:
 *  - Semua sumber diuraikan datar dulu (folder rekursif utuh,
 *    berkas tersembunyi ikut, folder kosong ikut dibuat), supaya
 *    "berkas ke-k dari N" dan total byte diketahui sejak awal.
 *  - Nama sama TIDAK pernah ditimpa: penanya konflik dipanggil per
 *    berkas; jawab true = tempel ganti nama ("lagu (1).mp3",
 *    "lagu (2).mp3", …), false/null = lewati. Keputusan "untuk
 *    semua" dipegang pemanggil (kotak centang dialog lama).
 *  - Pindah menghapus sumber hanya sesudah salinan tujuan lengkap
 *    (ukuran sama); folder sumber yang kosong dihapus sesudahnya,
 *    yang masih berisi (dilewati/gagal) tetap tinggal.
 *  - Berhenti (batal) dicek per potongan 64 KB; berkas yang sedang
 *    setengah tersalin dihapus, yang sudah selesai tetap tinggal.
 *  - Tujuan di dalam folder sumber sendiri (termasuk folder sumber
 *    itu sendiri) ditolak sebelum apa pun disalin; perbandingan
 *    jalur kanonis supaya alias jalur (tautan/simbolik) ikut kena.
 * Kemajuan dilaporkan per berkas dan per potongan; pemanggil yang
 * menipiskan pembaruan layar. */
public final class MesinTransfer {
    private MesinTransfer() {}

    /** Kemajuan: indeks berkas berjalan (1..jumlah), nama berkas,
     * byte tersalin dari total, berkasBaru true saat ganti berkas. */
    public interface Kemajuan {
        void maju(int indeks, int jumlah, String nama,
                  long tersalin, long total, boolean berkasBaru);
    }

    /** Tanya konflik nama sama: true tempel ganti nama,
     * false/null lewati berkas ini. */
    public interface PenanyaKonflik {
        Boolean tanya(String namaBerkas);
    }

    public static final class Hasil {
        public int selesai, dilewati, gagal;
        public boolean berhenti, tujuanDiDalamSumber;
    }

    private static final class Entri {
        final File sumber;
        final String relatif;
        Entri(File sumber, String relatif) {
            this.sumber = sumber;
            this.relatif = relatif;
        }
    }

    /** true bila folder tujuan adalah folder sumber itu sendiri
     * atau berada di dalamnya (sumber folder mana pun). */
    public static boolean tujuanDiDalamSumber(List<File> sumber,
                                              File folderTujuan) {
        String tujuan = kanonis(folderTujuan);
        for (File f : sumber) {
            if (!f.isDirectory()) continue;
            String asal = kanonis(f);
            if (tujuan.equals(asal) || tujuan.startsWith(asal + "/"))
                return true;
        }
        return false;
    }

    static String kanonis(File f) {
        try { return f.getCanonicalPath(); }
        catch (Exception e) { return f.getAbsolutePath(); }
    }

    /** Jalankan salin/pindah di utas pemanggil (latar). */
    public static Hasil jalankan(List<File> sumber, File folderTujuan,
                                 boolean pindah, BooleanSupplier berhenti,
                                 PenanyaKonflik penanya, Kemajuan kemajuan) {
        Hasil hasil = new Hasil();
        if (tujuanDiDalamSumber(sumber, folderTujuan)) {
            hasil.gagal = sumber.size();
            hasil.tujuanDiDalamSumber = true;
            return hasil;
        }
        List<Entri> entri = new ArrayList<>();
        List<String> folderDibuat = new ArrayList<>();
        Set<String> folderDikunjungi = new HashSet<>();
        for (File src : sumber) {
            if (src.isDirectory()) {
                folderDibuat.add(src.getName());
                kumpulkan(src, src.getName(), entri, folderDibuat,
                        folderDikunjungi);
            } else {
                entri.add(new Entri(src, src.getName()));
            }
        }
        long totalByte = 0;
        for (Entri e : entri) totalByte += e.sumber.length();
        for (String rel : folderDibuat) new File(folderTujuan, rel).mkdirs();

        long[] tersalin = {0};
        for (int i = 0; i < entri.size(); i++) {
            if (berhenti.getAsBoolean()) break;
            Entri e = entri.get(i);
            File tujuan = new File(folderTujuan, e.relatif);
            if (tujuan.exists()) {
                Boolean keputusan = penanya != null
                        ? penanya.tanya(e.sumber.getName()) : null;
                if (keputusan == null || !keputusan) {
                    hasil.dilewati++;
                    tersalin[0] += e.sumber.length();
                    continue;
                }
                tujuan = namaUnik(tujuan);
            }
            final int indeks = i + 1;
            if (kemajuan != null)
                kemajuan.maju(indeks, entri.size(), e.sumber.getName(),
                        tersalin[0], totalByte, true);
            final long totalAkhir = totalByte;
            boolean ok = salinSatu(e.sumber, tujuan, berhenti, n -> {
                tersalin[0] += n;
                if (kemajuan != null)
                    kemajuan.maju(indeks, entri.size(), e.sumber.getName(),
                            tersalin[0], totalAkhir, false);
            });
            if (berhenti.getAsBoolean()) {
                // Berkas setengah tersalin tidak ditinggalkan.
                try { tujuan.delete(); } catch (Exception ignored) {}
                break;
            }
            if (ok) {
                hasil.selesai++;
                if (pindah) try { e.sumber.delete(); }
                catch (Exception ignored) {}
            } else {
                hasil.gagal++;
                try { tujuan.delete(); } catch (Exception ignored) {}
            }
        }
        hasil.berhenti = berhenti.getAsBoolean();
        if (pindah && !hasil.berhenti) {
            // Hapus folder sumber yang sudah kosong (terdalam dulu
            // lewat rekursi); yang masih berisi tidak terhapus.
            for (File src : sumber)
                if (src.isDirectory()) hapusFolderKosong(src);
        }
        return hasil;
    }

    static void kumpulkan(File dir, String relPrefix, List<Entri> entri,
                          List<String> folderDibuat,
                          Set<String> folderDikunjungi) {
        // Tautan folder yang berputar balik tidak diikuti dua kali.
        if (!folderDikunjungi.add(kanonis(dir))) return;
        File[] anak = dir.listFiles();
        if (anak == null) return;
        Arrays.sort(anak, Comparator.comparing(File::getName));
        for (File a : anak) {
            String rel = relPrefix + "/" + a.getName();
            if (a.isDirectory()) {
                folderDibuat.add(rel);
                kumpulkan(a, rel, entri, folderDibuat, folderDikunjungi);
            } else {
                entri.add(new Entri(a, rel));
            }
        }
    }

    static void hapusFolderKosong(File dir) {
        File[] anak = dir.listFiles();
        if (anak != null) for (File a : anak)
            if (a.isDirectory()) hapusFolderKosong(a);
        try { dir.delete(); } catch (Exception ignored) {}
    }

    interface KemajuanPotongan { void maju(int byteCount); }

    /** Salin satu berkas per potongan 64 KB; false bila gagal/berhenti.
     * Lengkap hanya bila ukuran tujuan sama dengan sumber. */
    static boolean salinSatu(File src, File tujuan,
                             BooleanSupplier berhenti,
                             KemajuanPotongan kemajuan) {
        try {
            if (tujuan.getParentFile() != null)
                tujuan.getParentFile().mkdirs();
            try (InputStream masuk = new FileInputStream(src);
                 OutputStream keluar = new FileOutputStream(tujuan)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while (true) {
                    if (berhenti.getAsBoolean()) return false;
                    n = masuk.read(buf);
                    if (n <= 0) break;
                    keluar.write(buf, 0, n);
                    if (kemajuan != null) kemajuan.maju(n);
                }
                keluar.flush();
            }
            try { tujuan.setLastModified(src.lastModified()); }
            catch (Exception ignored) {}
            return tujuan.length() == src.length();
        } catch (Exception e) {
            return false;
        }
    }

    /** "lagu.mp3" → "lagu (1).mp3" → "lagu (2).mp3", angka menaik.
     * Berkas titik ".tersembunyi" → ".tersembunyi (1)" (tanpa
     * ekstensi palsu), persis nameWithoutExtension lama. */
    public static File namaUnik(File tujuan) {
        File induk = tujuan.getParentFile();
        String nama = tujuan.getName();
        int titik = nama.lastIndexOf('.');
        String dasar, ext;
        if (titik > 0) {
            dasar = nama.substring(0, titik);
            ext = nama.substring(titik + 1);
        } else {
            dasar = nama;
            ext = "";
        }
        int n = 1;
        while (true) {
            File calon = new File(induk, ext.isEmpty()
                    ? dasar + " (" + n + ")"
                    : dasar + " (" + n + ")." + ext);
            if (!calon.exists()) return calon;
            n++;
        }
    }
}
