package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.List;

/** Pengurai XML sederhana untuk SVG (tag, atribut, komentar). */
final class MesinSvgXml {
    private MesinSvgXml() {}

    // ===== Pengurai XML sederhana =====

    static MesinSvg.Elemen urai(String teks) {
        List<MesinSvg.Elemen> tumpukan = new ArrayList<>();
        MesinSvg.Elemen akar = null;
        int i = 0;
        while (i < teks.length()) {
            int buka = teks.indexOf('<', i);
            if (buka < 0) break;
            if (buka > i && !tumpukan.isEmpty()) {
                MesinSvg.Elemen atas = tumpukan.get(tumpukan.size() - 1);
                atas.teks += bukaEntitas(teks.substring(i, buka));
            }
            if (teks.startsWith("<!--", buka)) {
                int tutup = teks.indexOf("-->", buka);
                i = tutup < 0 ? teks.length() : tutup + 3;
                continue;
            }
            if (teks.startsWith("<![CDATA[", buka)) {
                int tutup = teks.indexOf("]]>", buka);
                if (tutup > 0 && !tumpukan.isEmpty())
                    tumpukan.get(tumpukan.size() - 1).teks +=
                            teks.substring(buka + 9, tutup);
                i = tutup < 0 ? teks.length() : tutup + 3;
                continue;
            }
            int tutup = cariTutupTag(teks, buka);
            if (tutup < 0) break;
            String isiTag = teks.substring(buka + 1, tutup).trim();
            i = tutup + 1;
            if (isiTag.startsWith("?") || isiTag.startsWith("!")) continue;
            if (isiTag.startsWith("/")) {
                if (!tumpukan.isEmpty())
                    tumpukan.remove(tumpukan.size() - 1);
                continue;
            }
            boolean tutupSendiri = isiTag.endsWith("/");
            if (tutupSendiri)
                isiTag = isiTag.substring(0, isiTag.length() - 1).trim();
            MesinSvg.Elemen e = new MesinSvg.Elemen();
            int spasi = indeksSpasi(isiTag);
            e.nama = spasi < 0 ? isiTag : isiTag.substring(0, spasi);
            int titikDua = e.nama.indexOf(':');
            if (titikDua >= 0) e.nama = e.nama.substring(titikDua + 1);
            if (spasi >= 0) uraiAtribut(isiTag.substring(spasi + 1), e);
            if (tumpukan.isEmpty()) {
                if (akar == null) akar = e;
            } else {
                tumpukan.get(tumpukan.size() - 1).anak.add(e);
            }
            if (!tutupSendiri) tumpukan.add(e);
        }
        return akar;
    }

    private static int cariTutupTag(String teks, int buka) {
        char kutip = 0;
        for (int i = buka + 1; i < teks.length(); i++) {
            char c = teks.charAt(i);
            if (kutip != 0) {
                if (c == kutip) kutip = 0;
            } else if (c == '"' || c == '\'') kutip = c;
            else if (c == '>') return i;
        }
        return -1;
    }

    private static int indeksSpasi(String s) {
        for (int i = 0; i < s.length(); i++)
            if (Character.isWhitespace(s.charAt(i))) return i;
        return -1;
    }

    private static void uraiAtribut(String s, MesinSvg.Elemen e) {
        int i = 0;
        while (i < s.length()) {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
            if (i >= s.length()) break;
            int sama = s.indexOf('=', i);
            if (sama < 0) break;
            String nama = s.substring(i, sama).trim();
            int j = sama + 1;
            while (j < s.length() && Character.isWhitespace(s.charAt(j))) j++;
            if (j >= s.length()) break;
            char kutip = s.charAt(j);
            String nilai;
            if (kutip == '"' || kutip == '\'') {
                int akhir = s.indexOf(kutip, j + 1);
                if (akhir < 0) break;
                nilai = s.substring(j + 1, akhir);
                i = akhir + 1;
            } else {
                int akhir = j;
                while (akhir < s.length()
                        && !Character.isWhitespace(s.charAt(akhir))) akhir++;
                nilai = s.substring(j, akhir);
                i = akhir;
            }
            e.atribut.put(nama, bukaEntitas(nilai));
        }
    }

    static String bukaEntitas(String s) {
        String hasil = s.replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&apos;", "'");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < hasil.length(); i++) {
            if (hasil.startsWith("&#", i)) {
                int titikKoma = hasil.indexOf(';', i);
                if (titikKoma > i) {
                    try {
                        String kode = hasil.substring(i + 2, titikKoma);
                        int nilai = kode.startsWith("x")
                                || kode.startsWith("X")
                                ? Integer.parseInt(kode.substring(1), 16)
                                : Integer.parseInt(kode);
                        sb.append((char) nilai);
                        i = titikKoma;
                        continue;
                    } catch (Exception abaikan) {}
                }
            }
            sb.append(hasil.charAt(i));
        }
        return sb.toString().replace("&amp;", "&");
    }
}
