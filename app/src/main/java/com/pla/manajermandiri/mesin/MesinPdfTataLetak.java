package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Bagian MesinPdf: tata letak halaman dan pembungkusan baris PDF.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinPdf, bukan kelas tersendiri. */
abstract class MesinPdfTataLetak extends MesinPdfBuatDasar {

    /**
     * Tata letak persis TxtPdfHelper lama: kepala dokumen hanya di
     * halaman pertama, kiri, tebal, ukuran huruf+6, garis 0,8 di
     * bawahnya; kepala bagian (gabungan) tebal ukuran+3 di awal tiap
     * bagian yang selalu mulai halaman baru; baris isi turun sebesar
     * leading; halaman baru bila sisa ruang kurang dari kebutuhan.
     */
    static List<Halaman> susunHalaman(List<Dokumen> daftar, Opsi o) {
        double[] kertas = ukuranKertasPt(o);
        double lebarKertas = kertas[0], tinggiKertas = kertas[1];
        double margin = marginPt(o);
        double lebarIsi = lebarKertas - 2 * margin;
        double ukuran = ukuranHuruf(o);
        double leading = ukuran * spasiBaris(o);
        double ukuranJudul = ukuran + 6;
        double ukuranKepala = ukuran + 3;
        String perataan = o.perataan == null ? "Kiri" : o.perataan.trim();
        String judulDokumen = o.judulDokumen != null
                && !bersih(o.judulDokumen).trim().isEmpty()
                ? bersih(o.judulDokumen).trim() : bersih(daftar.get(0).judul).trim();

        List<Halaman> semua = new ArrayList<>();
        Halaman kini = null;
        double y = 0;
        for (int d = 0; d < daftar.size(); d++) {
            Dokumen dok = daftar.get(d);
            if (d == 0) {
                kini = new Halaman();
                semua.add(kini);
                y = tinggiKertas - margin;
                if (o.judulKepala && !judulDokumen.isEmpty()) {
                    y -= ukuranJudul;
                    Baris b = new Baris();
                    b.teks = judulDokumen;
                    b.ukuran = ukuranJudul;
                    b.judul = true;
                    b.x = margin;
                    b.y = y;
                    kini.baris.add(b);
                    y -= 6;
                    Baris g = new Baris();
                    g.teks = "";
                    g.garis = true;
                    g.x = margin;
                    g.y = y;
                    kini.baris.add(g);
                    y -= 4;
                }
            } else {
                // Tiap bagian gabungan mulai di halaman baru.
                kini = new Halaman();
                semua.add(kini);
                y = tinggiKertas - margin;
            }

            if (o.kepalaBagian && !bersih(dok.judul).trim().isEmpty()) {
                if (y - (ukuranKepala + leading) < margin) {
                    kini = new Halaman();
                    semua.add(kini);
                    y = tinggiKertas - margin;
                }
                y -= ukuranKepala;
                Baris b = new Baris();
                b.teks = bersih(dok.judul).trim();
                b.ukuran = ukuranKepala;
                b.judul = true;
                b.x = margin;
                b.y = y;
                kini.baris.add(b);
                y -= leading * 0.6;
            }

            List<BarisMentah> barisIsi = bungkus(bersih(dok.teks), lebarIsi, o, ukuran, o.tebal);
            for (BarisMentah bm : barisIsi) {
                if (y - leading < margin) {
                    kini = new Halaman();
                    semua.add(kini);
                    y = tinggiKertas - margin;
                }
                y -= leading;
                if (bm.teks.isEmpty()) continue; // baris kosong: hanya jarak
                Baris b = new Baris();
                b.teks = bm.teks;
                b.ukuran = ukuran;
                b.y = y;
                double lebar = lebarTeks(b.teks, ukuran, o, o.tebal);
                if (perataan.equalsIgnoreCase("Tengah"))
                    b.x = margin + Math.max(0, (lebarIsi - lebar) / 2);
                else if (perataan.equalsIgnoreCase("Kanan"))
                    b.x = margin + Math.max(0, lebarIsi - lebar);
                else {
                    b.x = margin;
                    if (perataan.equalsIgnoreCase("Rata") && !bm.akhirParagraf) {
                        int spasi = 0;
                        for (char c : b.teks.toCharArray()) if (c == ' ') spasi++;
                        // Rata kanan-kiri penuh sampai tepi kanan.
                        if (spasi > 0 && lebar < lebarIsi)
                            b.tw = (lebarIsi - lebar) / spasi;
                    }
                }
                kini.baris.add(b);
            }
        }
        if (semua.isEmpty()) semua.add(new Halaman());
        return semua;
    }

    /**
     * Bungkus teks per kata sesuai lebar pakai, persis wrap lama:
     * paragraf dipangkas, kata dipisah spasi beruntun apa pun dan
     * disambung satu spasi (indentasi tidak dipertahankan, sama
     * seperti lama), baris kosong menjadi jarak satu baris, kata
     * yang lebih lebar dari satu baris dipotong per aksara.
     */
    static List<BarisMentah> bungkus(String teks, double lebarMaks, Opsi o,
                                             double ukuran, boolean tebal) {
        List<BarisMentah> hasil = new ArrayList<>();
        double lebarSpasi = Math.max(1, lebarTeks(" ", ukuran, o, tebal));
        for (String mentah : teks.split("\n", -1)) {
            String paragraf = mentah.trim();
            if (paragraf.isEmpty()) {
                hasil.add(barisMentah("", true));
                continue;
            }
            List<String> kini = new ArrayList<>();
            double lebarKini = 0;
            for (String kataAwal : paragraf.split("\\s+")) {
                if (kataAwal.isEmpty()) continue;
                String kata = kataAwal;
                while (lebarTeks(kata, ukuran, o, tebal) > lebarMaks
                        && kata.length() > 1) {
                    int potongDi = kata.length() - 1;
                    while (potongDi > 1 && lebarTeks(
                            kata.substring(0, potongDi), ukuran, o, tebal)
                            > lebarMaks) potongDi--;
                    if (!kini.isEmpty()) {
                        hasil.add(barisMentah(gabungKata(kini), false));
                        kini = new ArrayList<>();
                        lebarKini = 0;
                    }
                    hasil.add(barisMentah(kata.substring(0, potongDi), false));
                    kata = kata.substring(potongDi);
                }
                double lebarKata = lebarTeks(kata, ukuran, o, tebal);
                double tambah = kini.isEmpty() ? lebarKata
                        : lebarKini + lebarSpasi + lebarKata;
                if (tambah > lebarMaks && !kini.isEmpty()) {
                    hasil.add(barisMentah(gabungKata(kini), false));
                    kini = new ArrayList<>();
                    kini.add(kata);
                    lebarKini = lebarKata;
                } else {
                    kini.add(kata);
                    lebarKini = tambah;
                }
            }
            if (!kini.isEmpty())
                hasil.add(barisMentah(gabungKata(kini), true));
        }
        while (!hasil.isEmpty() && hasil.get(hasil.size() - 1).teks.isEmpty())
            hasil.remove(hasil.size() - 1);
        return hasil;
    }

    static String gabungKata(List<String> kata) {
        StringBuilder sb = new StringBuilder();
        for (String k : kata) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(k);
        }
        return sb.toString();
    }

    static BarisMentah barisMentah(String teks, boolean akhir) {
        BarisMentah b = new BarisMentah();
        b.teks = teks;
        b.akhirParagraf = akhir;
        return b;
    }

    /** Perkiraan lebar teks dalam poin untuk huruf bawaan PDF. */
    static double lebarTeks(String s, double ukuran, Opsi o, boolean tebal) {
        String jenis = o.jenisHuruf == null ? "Biasa" : o.jenisHuruf.trim();
        if (jenis.equalsIgnoreCase("Courier"))
            return s.length() * 0.6 * ukuran;
        double jumlah = 0;
        for (char c : s.toCharArray()) jumlah += faktorHuruf(c);
        double lebar = jumlah * ukuran;
        if (jenis.equalsIgnoreCase("Times")) lebar *= 0.94;
        return lebar;
    }

    /** Lebar relatif per huruf, metrik Helvetica (AFM) dalam em. */
    static double faktorHuruf(char c) {
        switch (c) {
            case ' ': case '!': case 'I': case 'i': case 'j': case 'l':
                return 0.278;
            case '"': return 0.355;
            case '#': case '$': case '0': case '1': case '2': case '3':
            case '4': case '5': case '6': case '7': case '8': case '9':
                return 0.556;
            case '%': return 0.889;
            case '&': return 0.667;
            case '\'': return 0.180;
            case '(': case ')': return 0.333;
            case '*': return 0.389;
            case '+': case '<': case '=': case '>': return 0.584;
            case ',': case '.': case '/': case ':': case ';': case 'f':
            case 't': case '[': case ']':
                return 0.278;
            case 'r': return 0.333;
            case '-': return 0.333;
            case '?': return 0.556;
            case '@': return 1.015;
            case 'A': case 'B': case 'E': case 'K': case 'P': case 'S':
            case 'V': case 'X': case 'Y':
                return 0.667;
            case 'C': case 'D': case 'H': case 'N': case 'R': case 'U':
                return 0.722;
            case 'F': case 'T': case 'Z': return 0.611;
            case 'G': case 'O': case 'Q': return 0.778;
            case 'J': return 0.500;
            case 'L': return 0.556;
            case 'M': return 0.833;
            case 'W': return 0.944;
            case '\\': return 0.278;
            case '^': return 0.469;
            case '_': return 0.556;
            case '`': return 0.222;
            case 'a': case 'b': case 'd': case 'e': case 'g': case 'h':
            case 'n': case 'o': case 'p': case 'q': case 'u':
                return 0.556;
            case 'c': case 'k': case 's': case 'v': case 'x': case 'y':
            case 'z':
                return 0.500;
            case 'm': return 0.833;
            case 'w': return 0.722;
            case '{': case '}': return 0.334;
            case '|': return 0.260;
            case '~': return 0.541;
            case '\u20AC': return 0.556; // euro WinAnsi 0x80
            default:
                if (c >= 0xA0 && c <= 0xFF) return 0.556;
                return 0.556;
        }
    }
}
