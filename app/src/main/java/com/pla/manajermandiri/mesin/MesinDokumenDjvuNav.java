package com.pla.manajermandiri.mesin;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Daftar isi NAVM dan direktori DIRM DjVu, dibuktikan terhadap
 * fixture djvused asli (outline bersarang, judul halaman,
 * bundled dan indirect).
 */
final class MesinDokumenDjvuNav {
    private MesinDokumenDjvuNav() {}


    /** NAVM: BZZ berisi jumlah entri u16 lalu entri bersarang. */
    static void bacaNavm(byte[] d, int mulai, int panjang,
                                 List<String> daftarIsi) {
        try {
            byte[] isi = MesinBzz.dekompresi(MesinDokumenDjvu.salin(d, mulai, panjang),
                    8 * 1024 * 1024);
            int[] pos = {0};
            int jumlah = bacaU16(isi, pos);
            for (int i = 0; i < jumlah && pos[0] < isi.length; i++)
                bacaNavmEntri(isi, pos, 0, daftarIsi);
        } catch (Exception abaikan) {
            // Daftar isi rusak tidak menggagalkan teks halaman.
        }
    }

    static void bacaNavmEntri(byte[] isi, int[] pos, int tingkat,
                                      List<String> daftarIsi) {
        if (pos[0] >= isi.length) return;
        int anak = isi[pos[0]++] & 0xFF;
        String judul = bacaStringPanjang(isi, pos);
        String tautan = bacaStringPanjang(isi, pos);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < tingkat; i++) sb.append("> ");
        sb.append(judul);
        if (!tautan.isEmpty()) sb.append(" (").append(tautan).append(')');
        daftarIsi.add(sb.toString());
        for (int i = 0; i < anak; i++)
            bacaNavmEntri(isi, pos, tingkat + 1, daftarIsi);
    }

    /** String NAVM: panjang u24be lalu isi UTF-8. */
    private static String bacaStringPanjang(byte[] isi, int[] pos) {
        if (pos[0] + 3 > isi.length) return "";
        int panjang = ((isi[pos[0]] & 0xFF) << 16)
                | ((isi[pos[0] + 1] & 0xFF) << 8)
                | (isi[pos[0] + 2] & 0xFF);
        pos[0] += 3;
        int ambil = Math.min(panjang, isi.length - pos[0]);
        String s = new String(isi, pos[0], Math.max(0, ambil),
                StandardCharsets.UTF_8);
        pos[0] += ambil;
        return s;
    }

    private static int bacaU16(byte[] d, int[] pos) {
        if (pos[0] + 2 > d.length) return 0;
        int v = MesinDokumenUtil.be16(d, pos[0]);
        pos[0] += 2;
        return v;
    }

    private static String bacaStringNol(byte[] d, int[] pos) {
        int mulai = pos[0];
        while (pos[0] < d.length && d[pos[0]] != 0) pos[0]++;
        String s = new String(d, mulai, pos[0] - mulai,
                StandardCharsets.UTF_8);
        if (pos[0] < d.length) pos[0]++;
        return s;
    }

    /**
     * DIRM: byte bendera (bit 7 = bundled), u16 jumlah berkas, lalu
     * (bundled: offset u32 per berkas) dan data BZZ berisi ukuran
     * u24 semua berkas, bendera semua berkas, lalu string tiap
     * berkas. Bendera berkas: bit 7 = ada nama, bit 6 = ada
     * judul, bit 0-5 = jenis (0 bersama, 1 halaman, 2 gambar
     * kecil, 3 anotasi bersama).
     */
    static void bacaDirm(byte[] d, int mulai, int panjang,
                                 List<MesinDokumenDjvu.EntriDirm> direktori) {
        try {
            if (panjang < 3) return;
            boolean bundled = (d[mulai] & 0x80) != 0;
            int jumlah = MesinDokumenUtil.be16(d, mulai + 1);
            int pos = mulai + 3 + (bundled ? jumlah * 4 : 0);
            if (pos >= mulai + panjang) return;
            byte[] isi = MesinBzz.dekompresi(
                    MesinDokumenDjvu.salin(d, pos, mulai + panjang - pos), 8 * 1024 * 1024);
            // Isi BZZ: ukuran u24 semua berkas, bendera semua
            // berkas, lalu string id/nama/judul tiap berkas.
            if (isi.length < jumlah * 4) return;
            int[] bendera = new int[jumlah];
            for (int i = 0; i < jumlah; i++)
                bendera[i] = isi[jumlah * 3 + i] & 0xFF;
            int[] p = {jumlah * 4};
            for (int i = 0; i < jumlah; i++) {
                MesinDokumenDjvu.EntriDirm e = new MesinDokumenDjvu.EntriDirm();
                e.bundled = bundled;
                e.jenis = bendera[i] & 0x3F;
                e.id = bacaStringNol(isi, p);
                e.nama = (bendera[i] & 0x80) != 0
                        ? bacaStringNol(isi, p) : e.id;
                e.judul = (bendera[i] & 0x40) != 0
                        ? bacaStringNol(isi, p) : null;
                direktori.add(e);
            }
        } catch (Exception abaikan) {
            // Direktori rusak: halaman bundled tetap dibaca dari FORM.
        }
    }
}
