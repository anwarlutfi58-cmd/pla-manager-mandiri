package com.pla.manajermandiri.mesin;

import java.util.*;

/**
 * Lapisan gambar halaman DjVu tulisan sendiri. Yang pikselnya
 * didekode mesin sendiri: JPEG BGjp/FGjp (MesinJpegDasar,
 * termasuk JPEG progresif SOF2), masker MMR/G4 Smmr
 * (CCITT T.6, biasa dan bergaris), dan masker JB2
 * Sjbz/Djbz (MesinDokumenDjvuJb2) termasuk penempatan tanda
 * untuk palet FGbz berindeks, IW44 BG44/FG44
 * (MesinDokumenDjvuIw44, berlanjut antar-chunk), dan
 * JPEG2000 BG2k/FG2k (MesinDokumenDjvuJpeg2000, EBCOT/MQ
 * dan wavelet invers). Varian JPEG2000 yang belum didukung
 * disebut apa adanya; tidak ada piksel karangan.
 */
final class MesinDokumenDjvuGambar {
    private MesinDokumenDjvuGambar() {}

    /** Keadaan lapisan satu halaman: masker JB2 dan kamus bersama. */
    static final class Lapisan {
        MesinDokumenDjvuJb2.Hasil jb2;
        final List<MesinDokumenDjvuJb2.Simbol> kamus =
                new ArrayList<>();
        final MesinDokumenDjvuIw44 iw44Latar =
                new MesinDokumenDjvuIw44();
        final MesinDokumenDjvuIw44 iw44Depan =
                new MesinDokumenDjvuIw44();
        String keterangan(String id, byte[] isi, int lebarHalaman,
                          int tinggiHalaman) {
            return MesinDokumenDjvuGambar.keterangan(this, id, isi,
                    lebarHalaman, tinggiHalaman);
        }
    }

    static String keterangan(String id, byte[] isi, int lebarHalaman,
                             int tinggiHalaman) {
        return keterangan(new Lapisan(), id, isi, lebarHalaman,
                tinggiHalaman);
    }

    /** Keterangan satu chunk gambar, dengan statistik piksel bila terdekode. */
    private static String keterangan(Lapisan lapisan, String id,
                                     byte[] isi, int lebarHalaman,
                                     int tinggiHalaman) {
        try {
            switch (id) {
                case "BGjp": case "FGjp": {
                    MesinGambarFormat.Gambar g = MesinJpegDasar.dekode(isi);
                    return "[Gambar halaman terdekode: " + id + " JPEG "
                            + g.lebar + "\u00d7" + g.tinggi + " piksel, "
                            + statistik(g.argb) + "]";
                }
                case "Smmr": {
                    MesinGambarFormat.Gambar g = MesinDokumenDjvuMmr.dekode(isi);
                    return "[Gambar halaman terdekode: Smmr MMR/G4 "
                            + g.lebar + "\u00d7" + g.tinggi + " piksel, "
                            + statistik(g.argb) + "]";
                }
                case "Sjbz": case "Djbz": {
                    MesinDokumenDjvuJb2.Hasil hasil =
                            MesinDokumenDjvuJb2.dekode(isi,
                                    lapisan.kamus);
                    if (id.equals("Djbz")) {
                        lapisan.kamus.clear();
                        lapisan.kamus.addAll(hasil.pustaka);
                        return "[Kamus bentuk JB2 terdekode: Djbz, "
                                + hasil.pustaka.size() + " simbol, "
                                + isi.length + " byte]";
                    }
                    lapisan.jb2 = hasil;
                    return "[Gambar halaman terdekode: Sjbz JB2 "
                            + hasil.lebar + "\u00d7" + hasil.tinggi
                            + " piksel, " + hasil.tanda.size()
                            + " tanda, piksel hitam "
                            + hasil.hitamMasker() + " dari "
                            + hasil.masker.length + "]";
                }
                case "FGbz":
                    return keteranganFgbz(lapisan, isi);
                case "BG44": case "FG44":
                    return keteranganIw44(lapisan, id, isi);
                case "BG2k": case "FG2k":
                    return keteranganJpeg2000(id, isi);
                default:
                    return "[Gambar halaman: " + id + ", "
                            + isi.length + " byte]";
            }
        } catch (Exception e) {
            return "[Gambar halaman: " + id + ", " + isi.length
                    + " byte; piksel belum terdekode: " + e.getMessage()
                    + "]";
        }
    }

    private static String statistik(int[] argb) {
        long r = 0, g = 0, b = 0;
        int hitam = 0;
        for (int p : argb) {
            r += (p >>> 16) & 0xFF;
            g += (p >>> 8) & 0xFF;
            b += p & 0xFF;
            if (((p >>> 16) & 0xFF) + ((p >>> 8) & 0xFF) + (p & 0xFF) < 30)
                hitam++;
        }
        int n = Math.max(1, argb.length);
        return "rata-rata RGB " + bulat(r, n) + "/" + bulat(g, n) + "/"
                + bulat(b, n) + ", piksel hitam " + hitam + " dari "
                + argb.length;
    }

    private static String bulat(long jumlah, int n) {
        return String.format(Locale.US, "%.1f", (double) jumlah / n);
    }

    // ===== FGbz: palet warna latar depan =====

    /**
     * FGbz: [versi][jumlah warna u16be][warna BGR...] lalu, bila
     * bit 7 versi menyala, [jumlah tanda u24be][indeks u16be per
     * tanda yang dikompresi BZZ]. Indeks dihitung per warna
     * dan, bila masker JB2 halaman sudah terdekode, piksel
     * tiap warna dihitung dari penempatan tandanya.
     */
    private static String keteranganFgbz(Lapisan lapisan, byte[] isi) {
        if (isi.length < 3) return "[Gambar halaman: FGbz terlalu kecil]";
        int versi = isi[0] & 0xFF;
        int jumlah = MesinDokumenUtil.be16(isi, 1);
        List<String> warna = new ArrayList<>();
        int p = 3;
        for (int i = 0; i < jumlah && p + 3 <= isi.length; i++, p += 3)
            warna.add(String.format("#%02X%02X%02X",
                    isi[p + 2] & 0xFF, isi[p + 1] & 0xFF, isi[p] & 0xFF));
        String indeks = "";
        if ((versi & 0x80) != 0) {
            if (p + 3 > isi.length) {
                indeks = ", tabel indeks warna per tanda terpotong";
            } else {
                int tanda = ((isi[p] & 0xFF) << 16)
                        | ((isi[p + 1] & 0xFF) << 8) | (isi[p + 2] & 0xFF);
                indeks = keteranganIndeksFgbz(lapisan, isi, p + 3, tanda, warna);
            }
        }
        return "[Warna latar depan FGbz: " + jumlah + " warna palet"
                + (warna.isEmpty() ? "" : " " + String.join(", ", warna))
                + indeks + "]";
    }

    /** Dekode BZZ tabel indeks FGbz dan hitung tanda per warna. */
    private static String keteranganIndeksFgbz(Lapisan lapisan,
                                               byte[] isi, int mulai,
                                               int tanda,
                                               List<String> warna) {
        if (tanda < 0 || tanda > 10_000_000)
            return ", jumlah tanda FGbz tidak wajar: " + tanda;
        try {
            byte[] bzz = Arrays.copyOfRange(isi, mulai, isi.length);
            byte[] mentah = MesinBzz.dekompresi(bzz, tanda * 2);
            if (mentah.length < tanda * 2)
                return ", tabel indeks warna per tanda terpotong: "
                        + tanda + " tanda";
            Map<Integer, Integer> hitung = new TreeMap<>();
            for (int i = 0; i < tanda; i++) {
                int indeks = MesinDokumenUtil.be16(mentah, i * 2);
                hitung.merge(indeks, 1, Integer::sum);
            }
            List<String> bagian = new ArrayList<>();
            for (Map.Entry<Integer, Integer> e : hitung.entrySet()) {
                String nama = e.getKey() < warna.size()
                        ? " " + warna.get(e.getKey()) : " (di luar palet)";
                bagian.add(e.getValue() + " tanda warna " + e.getKey()
                        + nama);
            }
            String penempatan = penempatanFgbz(lapisan, mentah, tanda,
                    warna);
            return ", indeks warna per tanda terdekode: " + tanda
                    + " tanda (" + String.join(", ", bagian)
                    + penempatan + ")";
        } catch (Exception e) {
            return ", tabel indeks warna per tanda belum terdekode: "
                    + e.getMessage();
        }
    }

    /** Hitung piksel tiap warna dari tanda JB2 yang ditempatkan. */
    private static String penempatanFgbz(Lapisan lapisan, byte[] mentah,
                                         int tanda, List<String> warna) {
        MesinDokumenDjvuJb2.Hasil jb2 = lapisan.jb2;
        if (jb2 == null)
            return "; penempatan tanda JB2 belum tersedia";
        if (jb2.tanda.size() != tanda)
            return "; penempatan tanda JB2 " + jb2.tanda.size()
                    + " tanda tidak sama dengan indeks FGbz";
        int[] warnaPiksel = new int[jb2.lebar * jb2.tinggi];
        Arrays.fill(warnaPiksel, -1);
        for (int i = 0; i < tanda; i++) {
            int indeks = MesinDokumenUtil.be16(mentah, i * 2);
            MesinDokumenDjvuJb2.Tanda t = jb2.tanda.get(i);
            for (int y = 0; y < t.simbol.tinggi; y++)
                for (int x = 0; x < t.simbol.lebar; x++)
                    if (t.simbol.pada(x, y)) {
                        int px = t.x + x, py = t.y + y;
                        if (px >= 0 && py >= 0 && px < jb2.lebar
                                && py < jb2.tinggi)
                            warnaPiksel[py * jb2.lebar + px] = indeks;
                    }
        }
        Map<Integer, Integer> hitung = new TreeMap<>();
        for (int indeks : warnaPiksel)
            if (indeks >= 0) hitung.merge(indeks, 1, Integer::sum);
        List<String> bagian = new ArrayList<>();
        for (Map.Entry<Integer, Integer> e : hitung.entrySet()) {
            String nama = e.getKey() < warna.size()
                    ? " " + warna.get(e.getKey()) : "";
            bagian.add(e.getValue() + " piksel warna " + e.getKey()
                    + nama);
        }
        return "; penempatan tanda JB2 terdekode: "
                + String.join(", ", bagian);
    }

    // ===== IW44: piksel wavelet terdekode, berlanjut antar-chunk =====

    private static String keteranganIw44(Lapisan lapisan, String id,
                                         byte[] isi) throws Exception {
        MesinDokumenDjvuIw44 iw44 = id.equals("FG44")
                ? lapisan.iw44Depan : lapisan.iw44Latar;
        int serial = isi.length > 0 ? isi[0] & 0xFF : -1;
        int irisan = isi.length > 1 ? isi[1] & 0xFF : 0;
        iw44.makan(isi);
        String warna = iw44.hitamPutih ? " hitam-putih" : " warna";
        String kepala = serial == 0
                ? id + " IW44" + warna + " " + iw44.lebar + "\u00d7"
                + iw44.tinggi + " piksel, versi " + iw44.versiMayor
                + "." + iw44.versiMinor + ", " + irisan + " irisan"
                : id + " IW44 lanjutan serial " + serial + ", "
                + irisan + " irisan, " + iw44.lebar + "\u00d7"
                + iw44.tinggi + " piksel";
        return "[Gambar halaman terdekode: " + kepala + ", "
                + statistik(iw44.argb()) + "]";
    }

    // ===== JPEG2000: piksel EBCOT/MQ dan wavelet terdekode =====

    private static String keteranganJpeg2000(String id, byte[] isi)
            throws Exception {
        MesinGambarFormat.Gambar g =
                MesinDokumenDjvuJpeg2000.dekode(isi);
        return "[Gambar halaman terdekode: " + id + " JPEG2000 "
                + g.lebar + "\u00d7" + g.tinggi + " piksel, "
                + statistik(g.argb) + "]";
    }

}
