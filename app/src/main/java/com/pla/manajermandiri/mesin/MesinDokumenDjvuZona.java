package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.List;

/**
 * Pengurai zona teks DjVu (bagian sesudah teks pada TXTa/TXTz)
 * tulisan sendiri, dibuktikan terhadap fixture djvused asli.
 *
 * Bentuk: 1 byte versi, lalu pohon zona; tiap simpul 17 byte:
 * jenis (1 halaman, 2 kolom, 3 wilayah, 4 paragraf, 5 baris,
 * 6 kata, 7 huruf), empat koordinat u16 berbias 0x8000
 * (geser-x, geser-atas, lebar, tinggi), bidang awal teks u16
 * berbias, panjang teks u24, dan jumlah anak u24.
 *
 * Koordinat relatif: anak pertama terhadap induk; anak berikut
 * geser-atas terhadap ymin saudara sebelumnya, dan geser-x
 * terhadap xmax saudara sebelumnya untuk jenis mendatar
 * (kolom/wilayah/kata/huruf) atau xmin saudara sebelumnya
 * untuk jenis menurun (paragraf/baris). Teks simpul adalah
 * potongan teks halaman menurut panjangnya, berurutan.
 */
final class MesinDokumenDjvuZona {
    private MesinDokumenDjvuZona() {}

    private static final String[] NAMA = {"", "Halaman", "Kolom",
            "Wilayah", "Paragraf", "Baris", "Kata", "Huruf"};

    private static final class Zona {
        int jenis, xmin, ymin, xmax, ymax, mulaiTeks, panjangTeks;
        final List<Zona> anak = new ArrayList<>();
    }

    /** Baris keterangan zona baris/kata (atau paragraf) berkoordinat. */
    static List<String> keterangan(byte[] isi, String teks) {
        List<String> hasil = new ArrayList<>();
        if (isi == null || teks == null) return hasil;
        int panjangTeks = isi.length >= 3
                ? ((isi[0] & 0xFF) << 16) | ((isi[1] & 0xFF) << 8)
                | (isi[2] & 0xFF) : -1;
        if (panjangTeks < 0 || 3 + panjangTeks >= isi.length) return hasil;
        int[] pos = {3 + panjangTeks};
        if (isi[pos[0]++] != 1) return hasil; // versi zona
        Zona akar;
        try {
            akar = bacaZona(isi, pos, null, null, 0, 0);
        } catch (Exception rusak) {
            return hasil;
        }
        if (akar == null) return hasil;
        List<Zona> semua = new ArrayList<>();
        kumpulkan(akar, semua);
        boolean adaBaris = false;
        for (Zona z : semua) if (z.jenis == 5) adaBaris = true;
        for (Zona z : semua) {
            boolean tampil = z.jenis == 5 || z.jenis == 6
                    || (!adaBaris && z.jenis == 4);
            if (!tampil) continue;
            String potongan = potonganTeks(teks, z);
            if (potongan.isEmpty() && z.jenis == 6) continue;
            StringBuilder sb = new StringBuilder();
            if (z.jenis == 6) sb.append("> ");
            sb.append(NAMA[z.jenis])
                    .append(" (x ").append(z.xmin).append('-').append(z.xmax)
                    .append(", y ").append(z.ymin).append('-').append(z.ymax)
                    .append("): ").append(potongan);
            hasil.add(sb.toString());
        }
        return hasil;
    }

    private static void kumpulkan(Zona z, List<Zona> semua) {
        semua.add(z);
        for (Zona a : z.anak) kumpulkan(a, semua);
    }

    private static String potonganTeks(String teks, Zona z) {
        int mulai = Math.max(0, Math.min(z.mulaiTeks, teks.length()));
        int akhir = Math.max(mulai,
                Math.min(z.mulaiTeks + z.panjangTeks, teks.length()));
        return teks.substring(mulai, akhir)
                .replaceAll("[\\u001f\\u000b\\f\\r\\n]+", " ")
                .replaceAll(" +", " ").trim();
    }

    private static int koordinat(byte[] d, int pos) {
        return MesinDokumenUtil.be16(d, pos) - 0x8000;
    }

    private static Zona bacaZona(byte[] d, int[] pos, Zona induk,
                                 Zona saudaraSebelum, int mulaiTeks,
                                 int kedalaman) throws Exception {
        if (kedalaman > 16 || pos[0] + 17 > d.length) return null;
        int p = pos[0];
        Zona z = new Zona();
        z.jenis = d[p] & 0xFF;
        if (z.jenis < 1 || z.jenis > 7)
            throw new Exception("jenis zona DjVu tidak dikenal");
        int geserX = koordinat(d, p + 1);
        int geserAtas = koordinat(d, p + 3);
        int lebar = koordinat(d, p + 5);
        int tinggi = koordinat(d, p + 7);
        // Bidang awal teks berbias di p+9 tidak dipakai; potongan
        // teks ditentukan urutan dan panjang tiap simpul.
        z.panjangTeks = ((d[p + 11] & 0xFF) << 16)
                | ((d[p + 12] & 0xFF) << 8) | (d[p + 13] & 0xFF);
        int jumlahAnak = ((d[p + 14] & 0xFF) << 16)
                | ((d[p + 15] & 0xFF) << 8) | (d[p + 16] & 0xFF);
        pos[0] += 17;
        z.mulaiTeks = mulaiTeks;
        if (induk == null) {
            z.xmin = geserX;
            z.ymax = geserAtas + tinggi;
        } else if (saudaraSebelum == null) {
            z.xmin = induk.xmin + geserX;
            z.ymax = induk.ymax - geserAtas;
        } else {
            boolean mendatar = z.jenis <= 3 || z.jenis >= 6;
            z.xmin = (mendatar ? saudaraSebelum.xmax
                    : saudaraSebelum.xmin) + geserX;
            z.ymax = (mendatar ? saudaraSebelum.ymax
                    : saudaraSebelum.ymin) - geserAtas;
        }
        z.xmax = z.xmin + lebar;
        z.ymin = z.ymax - tinggi;
        int mulaiAnak = mulaiTeks;
        Zona sebelum = null;
        for (int i = 0; i < jumlahAnak; i++) {
            Zona anak = bacaZona(d, pos, z, sebelum, mulaiAnak,
                    kedalaman + 1);
            if (anak == null) break;
            z.anak.add(anak);
            mulaiAnak += anak.panjangTeks;
            sebelum = anak;
        }
        return z;
    }
}
