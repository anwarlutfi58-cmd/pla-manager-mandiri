package com.pla.manajermandiri.mesin;

import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** ZIP: kompres dan ekstrak (anti zip-slip). */
public final class MesinZip {
    private MesinZip() {}
    // ---------- ZIP ----------
    public static void kompresZip(File sumber, File tujuan) throws IOException {
        if (!sumber.exists()) throw new FileNotFoundException(sumber.getPath());
        try (ZipOutputStream z = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(tujuan)))) {
            tambahKeZip(z, sumber, sumber.getName());
        }
    }

    static void tambahKeZip(ZipOutputStream z, File f, String nama) throws IOException {
        if (f.isDirectory()) {
            File[] anak = f.listFiles();
            if (anak != null) for (File a : anak) tambahKeZip(z, a, nama + "/" + a.getName());
        } else {
            z.putNextEntry(new ZipEntry(nama));
            try (InputStream in = new BufferedInputStream(new FileInputStream(f))) {
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) > 0) z.write(buf, 0, n);
            }
            z.closeEntry();
        }
    }

    /**
     * Ekstrak ZIP ke folder tujuan persis lama: folder tujuan digabung
     * dan berkas yang sudah ada ditimpa (tanpa nama unik), tetapi
     * entri yang melarikan diri keluar folder (zip-slip) dilewati.
     * Nol berkas terekstrak = galat, supaya pemanggil tidak membunyikan
     * nada sukses.
     */
    public static int ekstrakZip(File zip, File folderTujuan) throws IOException {
        int jumlah = 0;
        folderTujuan.mkdirs();
        String akar = folderTujuan.getCanonicalPath();
        try (ZipInputStream z = new ZipInputStream(new BufferedInputStream(new FileInputStream(zip)))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                File out = new File(folderTujuan, e.getName());
                String jalur = out.getCanonicalPath();
                if (!jalur.equals(akar) && !jalur.startsWith(akar + File.separator))
                    continue; // anti zip-slip
                if (e.isDirectory()) { out.mkdirs(); continue; }
                if (out.getParentFile() != null) out.getParentFile().mkdirs();
                try (OutputStream o = new BufferedOutputStream(new FileOutputStream(out))) {
                    byte[] buf = new byte[8192]; int n;
                    while ((n = z.read(buf)) > 0) o.write(buf, 0, n);
                }
                jumlah++;
            }
        }
        if (jumlah == 0)
            throw new IOException("ZIP tidak berisi berkas yang bisa diekstrak.");
        return jumlah;
    }
}
