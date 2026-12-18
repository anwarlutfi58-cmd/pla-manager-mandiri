package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Bagian dasar MesinPdfTeks: tipe huruf dan urutan halaman untuk ekstraksi teks PDF.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Kelas induk MesinPdfTeks, bukan kelas tersendiri. */
abstract class MesinPdfTeksDasar extends MesinPdfDasar {

    // ---------- urutan halaman & teks ----------

    static List<Objek> urutanHalaman(byte[] pdf, Map<Integer, Objek> objek) {
        List<Objek> hasil = new ArrayList<>();
        String trailer = kamusTrailer(pdf, objek);
        int[] rootRef = refDariKamus(trailer, "Root");
        Objek root = rootRef == null ? null : objek.get(rootRef[0]);
        if (root == null)
            for (Objek o : objek.values())
                if ("Catalog".equals(namaDariKamus(o.kamus, "Type"))) { root = o; break; }
        if (root != null) {
            int[] pagesRef = refDariKamus(root.kamus, "Pages");
            Objek pages = pagesRef == null ? null : objek.get(pagesRef[0]);
            if (pages != null)
                kumpulkanHalaman(objek, pages, null, hasil, new HashSet<>(), 0);
        }
        if (hasil.isEmpty()) {
            List<Objek> semua = new ArrayList<>(objek.values());
            semua.sort(Comparator.comparingInt(o -> o.nomor));
            for (Objek o : semua)
                if ("Page".equals(namaDariKamus(o.kamus, "Type"))) hasil.add(o);
        }
        return hasil;
    }

    static void kumpulkanHalaman(Map<Integer, Objek> objek, Objek simpul,
                                         String sumberDiturunkan, List<Objek> hasil,
                                         Set<Integer> dikunjungi, int dalam) {
        if (simpul == null || dalam > 40) return;
        // Objek halaman yang sama boleh muncul dua kali di pohon
        // (halaman bersama): hitung tiap kemunculannya persis
        // pembaca lama. Penjaga siklus hanya untuk simpul Pages
        // yang sedang ditelusuri.
        boolean halaman = "Page".equals(namaDariKamus(simpul.kamus, "Type"))
                || simpul.kamus.indexOf("/Kids") < 0;
        if (!halaman && !dikunjungi.add(simpul.nomor)) return;
        try {
            kumpulkanHalamanIsi(objek, simpul, sumberDiturunkan, hasil,
                    dikunjungi, dalam);
        } finally {
            if (!halaman) dikunjungi.remove(simpul.nomor);
        }
    }

    static void kumpulkanHalamanIsi(Map<Integer, Objek> objek, Objek simpul,
                                         String sumberDiturunkan, List<Objek> hasil,
                                         Set<Integer> dikunjungi, int dalam) {
        String sumber = sumberDariKamus(objek, simpul.kamus);
        if (sumber == null) sumber = sumberDiturunkan;
        if ("Page".equals(namaDariKamus(simpul.kamus, "Type"))) {
            // Simpan sumber warisan di kamus salinan agar teks bisa memakai.
            if (sumber != null && sumberDariKamus(objek, simpul.kamus) == null) {
                Objek salinan = new Objek();
                salinan.nomor = simpul.nomor;
                salinan.generasi = simpul.generasi;
                salinan.kamus = simpul.kamus + " /Resources " + sumber;
                salinan.aliran = simpul.aliran;
                salinan.adaAliran = simpul.adaAliran;
                hasil.add(salinan);
            } else {
                hasil.add(simpul);
            }
            return;
        }
        int idxKids = simpul.kamus.indexOf("/Kids");
        if (idxKids < 0) {
            if (simpul.adaAliran || simpul.kamus.contains("/Contents")) hasil.add(simpul);
            return;
        }
        int buka = simpul.kamus.indexOf('[', idxKids);
        int tutup = buka < 0 ? -1 : simpul.kamus.indexOf(']', buka);
        if (buka < 0 || tutup < 0) return;
        Matcher m = Pattern.compile("(\\d+)\\s+(\\d+)\\s+R")
                .matcher(simpul.kamus.substring(buka, tutup));
        while (m.find()) {
            try {
                Objek anak = objek.get(Integer.parseInt(m.group(1)));
                kumpulkanHalaman(objek, anak, sumber, hasil, dikunjungi, dalam + 1);
            } catch (Exception ignored) {}
        }
    }

    /** Teks kamus /Resources (langsung atau lewat rujukan), atau null. */
    static String sumberDariKamus(Map<Integer, Objek> objek, String kamus) {
        int[] ref = refDariKamus(kamus, "Resources");
        if (ref != null) {
            Objek o = objek.get(ref[0]);
            return o == null ? null : o.kamus;
        }
        int idx = kamus.indexOf("/Resources");
        if (idx < 0) return null;
        int buka = kamus.indexOf("<<", idx);
        return buka < 0 ? null : potongKamus(kamus, buka);
    }

    static final class Huruf {
        Map<Integer, String> keUnicode; // ToUnicode, boleh null
        Map<Integer, String> beda;      // Differences, boleh null
        boolean duaByte;
    }
}
