package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Bagian MesinPdfTeks: pintu masuk ekstraksi teks PDF per halaman.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinPdfTeks, bukan kelas tersendiri. */
abstract class MesinPdfTeksEkstrak extends MesinPdfTeksAliran {
    /** Teks seluruh dokumen; PDF berkatasandi kosong dicoba dibuka. */
    public static String ekstrakTeksPdf(byte[] pdf) {
        try {
            return ekstrakTeksPdf(pdf, "");
        } catch (Exception e) {
            return "";
        }
    }

    /** Teks seluruh dokumen dengan kata sandi (boleh kosong). */
    public static String ekstrakTeksPdf(byte[] pdf, String kataSandi) throws IOException {
        List<String> perHalaman = ekstrakTeksPdfPerHalaman(pdf, kataSandi);
        StringBuilder sb = new StringBuilder();
        for (String halaman : perHalaman) {
            if (halaman.isEmpty()) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(halaman);
        }
        return sb.toString().trim();
    }

    /** Teks tiap halaman, urut pohon /Pages (halaman kosong = ""). */
    public static List<String> ekstrakTeksPdfPerHalaman(byte[] pdf) {
        try {
            return ekstrakTeksPdfPerHalaman(pdf, "");
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public static List<String> ekstrakTeksPdfPerHalaman(byte[] pdf, String kataSandi)
            throws IOException {
        byte[] terbuka = MesinPdfDekripsi.dekripsiPdf(pdf, kataSandi == null ? "" : kataSandi);
        Map<Integer, Objek> objek = parseObjek(terbuka);
        kembangkanObjStm(objek);
        List<Objek> halaman = urutanHalaman(terbuka, objek);
        List<String> hasil = new ArrayList<>();
        for (Objek h : halaman) hasil.add(teksSatuHalaman(objek, h));
        return hasil;
    }

    /** Jumlah halaman dari struktur PDF hasil (0 bila tidak terbaca). */
    public static int jumlahHalamanPdf(byte[] pdf) {
        return jumlahHalamanPdf(pdf, "");
    }

    public static int jumlahHalamanPdf(byte[] pdf, String kataSandi) {
        try {
            byte[] terbuka = MesinPdfDekripsi.dekripsiPdf(pdf, kataSandi == null ? "" : kataSandi);
            Map<Integer, Objek> objek = parseObjek(terbuka);
            kembangkanObjStm(objek);
            return urutanHalaman(terbuka, objek).size();
        } catch (Exception e) {
            return 0;
        }
    }

    static String teksSatuHalaman(Map<Integer, Objek> objek, Objek halaman) {
        try {
            Map<String, Huruf> huruf = petaHuruf(objek, halaman);
            List<Objek> isi = new ArrayList<>();
            int[] refIsi = refDariKamus(halaman.kamus, "Contents");
            if (refIsi != null) {
                Objek o = objek.get(refIsi[0]);
                if (o != null) isi.add(o);
            } else {
                int idx = halaman.kamus.indexOf("/Contents");
                if (idx >= 0) {
                    int buka = halaman.kamus.indexOf('[', idx);
                    int tutup = buka < 0 ? -1 : halaman.kamus.indexOf(']', buka);
                    if (buka >= 0 && tutup > buka) {
                        Matcher m = Pattern.compile("(\\d+)\\s+(\\d+)\\s+R")
                                .matcher(halaman.kamus.substring(buka, tutup));
                        while (m.find()) {
                            Objek o = objek.get(Integer.parseInt(m.group(1)));
                            if (o != null) isi.add(o);
                        }
                    }
                }
            }
            StringBuilder hasil = new StringBuilder();
            for (Objek o : isi) {
                if (!o.adaAliran) continue;
                byte[] data;
                try {
                    data = dekodeAliran(o);
                } catch (Exception e) {
                    continue;
                }
                parseAliranIsi(data, huruf, hasil, objek,
                        sumberDariKamus(objek, halaman.kamus), 0,
                        new HashSet<>());
            }
            return rapikanTeks(hasil.toString());
        } catch (Exception e) {
            return "";
        }
    }

    static String rapikanTeks(String teks) {
        String[] baris = teks.split("\n", -1);
        StringBuilder sb = new StringBuilder();
        int kosongBeruntun = 0;
        for (String b : baris) {
            String bersih = b.replaceAll("[ \\t]+$", "");
            if (bersih.trim().isEmpty()) {
                kosongBeruntun++;
                if (kosongBeruntun <= 1 && sb.length() > 0) sb.append('\n');
            } else {
                kosongBeruntun = 0;
                if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n')
                    sb.append('\n');
                sb.append(bersih);
                sb.append('\n');
            }
        }
        return sb.toString().trim();
    }
}
