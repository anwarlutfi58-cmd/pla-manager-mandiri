package com.pla.manajermandiri.mesin;

import java.util.*;

/**
 * Pembaca EPUB; ODF (ODT/ODS/ODP) diteruskan ke MesinDokumenOdf.
 * Tata letak dibuat terbaca TalkBack: judul berlabel tingkat,
 * daftar, tabel tab, gambar tertanam disebut nama/format/ukuran/
 * teks alternatif, dan enkripsi/DRM disebut apa adanya.
 */
final class MesinDokumenOdfEpub {
    private MesinDokumenOdfEpub() {}

    // ===== ODF (ODT/ODS/ODP) =====

    static String bacaOdf(Map<String, byte[]> isi, String ext)
            throws Exception {
        return MesinDokumenOdf.baca(isi, ext);
    }

    // ===== EPUB =====

    static String bacaEpub(Map<String, byte[]> isi) throws Exception {
        StringBuilder sb = new StringBuilder();
        if (isi.containsKey("META-INF/encryption.xml"))
            sb.append("[EPUB ini memakai enkripsi/DRM; bagian terenkripsi "
                    + "tidak bisa dibaca tanpa kunci]\n\n");
        List<String> urutan = urutanEpub(isi);
        Set<String> disebut = new HashSet<>();
        for (String nama : urutan) {
            byte[] b = isi.get(nama);
            if (b == null) continue;
            MesinDokumenUtil.tambahBagian(sb,
                    htmlKeTeks(MesinDokumenUtil.utf8(b), nama, isi, disebut));
        }
        // Gambar tertanam yang belum disebut.
        StringBuilder gambar = new StringBuilder();
        for (String nama : isi.keySet()) {
            String n = nama.toLowerCase(Locale.US);
            if ((n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg")
                    || n.endsWith(".gif") || n.endsWith(".svg"))
                    && !disebut.contains(nama))
                gambar.append(MesinDokumenUtil.keteranganGambar(
                        nama, isi.get(nama), null)).append('\n');
        }
        if (gambar.length() > 0)
            MesinDokumenUtil.tambahBagian(sb,
                    "Gambar tertanam:\n" + gambar.toString().trim());
        return sb.toString();
    }

    private static List<String> urutanEpub(Map<String, byte[]> isi) {
        List<String> hasil = new ArrayList<>();
        String opf = null;
        byte[] wadah = isi.get("META-INF/container.xml");
        if (wadah != null) {
            String xml = MesinDokumenUtil.utf8(wadah);
            int i = xml.indexOf("full-path");
            if (i >= 0) {
                int q1 = xml.indexOf('"', i);
                int q2 = q1 < 0 ? -1 : xml.indexOf('"', q1 + 1);
                if (q2 > q1) opf = xml.substring(q1 + 1, q2);
            }
        }
        if (opf != null && isi.containsKey(opf)) {
            String folder = opf.contains("/")
                    ? opf.substring(0, opf.lastIndexOf('/') + 1) : "";
            Map<String, String> manifest = new HashMap<>();
            List<String> spine = new ArrayList<>();
            MesinDokumenKantor.uraiXml(MesinDokumenUtil.utf8(isi.get(opf)), new MesinDokumenKantor.Penangan() {
                public void mulai(String lokal, String tag, boolean kosong) {
                    if (lokal.equals("item")) {
                        String id = MesinDokumenUtil.atribut(tag, "id");
                        String href = MesinDokumenUtil.atribut(tag, "href");
                        if (id != null && href != null)
                            manifest.put(id, MesinDokumenKantor.selesaikan(folder, href));
                    } else if (lokal.equals("itemref")) {
                        String idref = MesinDokumenUtil.atribut(tag, "idref");
                        if (idref != null) spine.add(idref);
                    }
                }
                public void teks(String teks) {}
                public void akhir(String lokal) {}
            });
            for (String id : spine) {
                String target = manifest.get(id);
                if (target != null && isi.containsKey(target))
                    hasil.add(target);
            }
        }
        if (hasil.isEmpty())
            for (String nama : isi.keySet()) {
                String n = nama.toLowerCase(Locale.US);
                if (n.endsWith(".xhtml") || n.endsWith(".html")
                        || n.endsWith(".htm"))
                    hasil.add(nama);
            }
        Collections.sort(hasil);
        return hasil;
    }

    /** HTML/XHTML ke teks untuk EPUB (judul, tabel, tautan, gambar). */
    private static String htmlKeTeks(String html, String namaBab,
                                     Map<String, byte[]> isi,
                                     Set<String> disebut) {
        String folder = namaBab.contains("/")
                ? namaBab.substring(0, namaBab.lastIndexOf('/') + 1) : "";
        StringBuilder sb = new StringBuilder();
        String[] lewati = {null};
        MesinDokumenKantor.uraiXml(html, new MesinDokumenKantor.Penangan() {
            public void mulai(String lokal, String tag, boolean kosong) {
                String n = lokal.toLowerCase(Locale.US);
                if (lewati[0] != null) return;
                switch (n) {
                    case "script": case "style": case "head":
                        lewati[0] = n;
                        break;
                    case "h1": case "h2": case "h3": case "h4": case "h5":
                    case "h6":
                        sb.append("\nJudul ").append(n.charAt(1)).append(": ");
                        break;
                    case "p": case "div": case "li": case "tr": case "br":
                    case "table": case "blockquote":
                        sb.append('\n');
                        if (n.equals("li")) sb.append("- ");
                        break;
                    case "td": case "th":
                        break;
                    case "img": {
                        String src = MesinDokumenUtil.atribut(tag, "src");
                        String alt = MesinDokumenUtil.atribut(tag, "alt");
                        String target = src == null ? null
                                : MesinDokumenKantor.selesaikan(folder, src);
                        if (target != null) disebut.add(target);
                        sb.append('\n').append(
                                MesinDokumenUtil.keteranganGambar(
                                        target == null ? src : target,
                                        target == null ? null
                                                : isi.get(target), alt))
                                .append('\n');
                        break;
                    }
                    case "a": {
                        String href = MesinDokumenUtil.atribut(tag, "href");
                        if (href != null && href.contains("://"))
                            sb.append(" [tautan: ").append(href).append("] ");
                        break;
                    }
                    default: break;
                }
            }
            public void teks(String teks) {
                if (lewati[0] == null) sb.append(teks);
            }
            public void akhir(String lokal) {
                String n = lokal.toLowerCase(Locale.US);
                if (n.equals(lewati[0])) {
                    lewati[0] = null;
                    return;
                }
                if (n.equals("td") || n.equals("th")) sb.append('\t');
                else if (n.startsWith("h") && n.length() == 2)
                    sb.append('\n');
            }
        });
        return MesinDokumenUtil.rapikan(sb.toString());
    }
}
