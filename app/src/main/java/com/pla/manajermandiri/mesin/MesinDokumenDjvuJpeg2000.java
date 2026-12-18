package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.util.*;

/**
 * Dekoder JPEG2000 (BG2k/FG2k) tulisan sendiri: penanda
 * SIZ/COD/COC/QCD/QCC/SOT, kepala packet dengan pohon tag,
 * EBCOT/MQ (MesinDokumenDjvuJpeg2000Ebcot), dekuantisasi,
 * wavelet invers 5/3 dan 9/7, transformasi komponen
 * RCT/ICT, presink kecil, banyak tile/lapisan, kelima
 * urutan progresi, dan penggantian COD/COC/QCD/QCC di
 * kepala tile. Gaya kode-blok bukan nol disebut apa
 * adanya sebagai belum didukung, bukan dikarang pikselnya.
 */
final class MesinDokumenDjvuJpeg2000 {
    private MesinDokumenDjvuJpeg2000() {}

    static final class Cod {
        int progresi, lapisan = 1, mct, level = 5, cbX = 4, cbY = 4;
        int gaya, transformasi = 1;
        int[] presinkX, presinkY;
        Cod salin() {
            Cod c = new Cod();
            c.progresi = progresi; c.lapisan = lapisan; c.mct = mct;
            c.level = level; c.cbX = cbX; c.cbY = cbY; c.gaya = gaya;
            c.transformasi = transformasi;
            c.presinkX = presinkX; c.presinkY = presinkY;
            return c;
        }
    }

    static final class Qcd {
        int guard = 2, gaya;
        int[] eksponen = new int[0], mantisa = new int[0];
    }

    static final class Komponen {
        int kedalaman = 8, subX = 1, subY = 1;
        boolean bertanda;
        Cod cod;
        Qcd qcd;
    }

    static MesinGambarFormat.Gambar dekode(byte[] isi) throws Exception {
        int mulai = cariSoc(isi);
        if (mulai < 0) throw new Exception("aliran kode JPEG2000 tidak ditemukan");
        int lebar = 0, tinggi = 0, asalX = 0, asalY = 0;
        int tileLebar = 0, tileTinggi = 0, tileAsalX = 0, tileAsalY = 0;
        List<Komponen> komponen = new ArrayList<>();
        Cod codBawaan = new Cod();
        Qcd qcdBawaan = new Qcd();
        Map<Integer, ByteArrayOutputStream> dataTile = new TreeMap<>();
        Map<Integer, List<Komponen>> komponenTile = new TreeMap<>();
        int p = mulai;
        while (p + 4 <= isi.length) {
            if ((isi[p] & 0xFF) != 0xFF)
                throw new Exception("penanda JPEG2000 rusak");
            int penanda = isi[p + 1] & 0xFF;
            if (penanda == 0x4F) { p += 2; continue; }
            if (penanda == 0xD9) break;
            int panjang = MesinDokumenUtil.be16(isi, p + 2);
            if (panjang < 2 || p + 2 + panjang > isi.length)
                throw new Exception("segmen JPEG2000 terpotong");
            int seg = p + 4;
            int segPanjang = panjang - 2;
            if (penanda == 0x51) {
                lebar = MesinDokumenUtil.be32(isi, seg + 2);
                tinggi = MesinDokumenUtil.be32(isi, seg + 6);
                asalX = MesinDokumenUtil.be32(isi, seg + 10);
                asalY = MesinDokumenUtil.be32(isi, seg + 14);
                tileLebar = MesinDokumenUtil.be32(isi, seg + 18);
                tileTinggi = MesinDokumenUtil.be32(isi, seg + 22);
                tileAsalX = MesinDokumenUtil.be32(isi, seg + 26);
                tileAsalY = MesinDokumenUtil.be32(isi, seg + 30);
                int jumlah = MesinDokumenUtil.be16(isi, seg + 34);
                komponen.clear();
                for (int i = 0; i < jumlah; i++) {
                    Komponen k = new Komponen();
                    int ssiz = isi[seg + 36 + i * 3] & 0xFF;
                    k.kedalaman = (ssiz & 0x7F) + 1;
                    k.bertanda = (ssiz & 0x80) != 0;
                    k.subX = isi[seg + 37 + i * 3] & 0xFF;
                    k.subY = isi[seg + 38 + i * 3] & 0xFF;
                    komponen.add(k);
                }
                lebar -= asalX;
                tinggi -= asalY;
            } else if (penanda == 0x52) {
                codBawaan = bacaCod(isi, seg, segPanjang);
            } else if (penanda == 0x53) {
                int indeks = indeksKomponen(isi, seg, komponen.size());
                int geser = komponen.size() < 257 ? 1 : 2;
                komponen.get(indeks).cod = bacaCodKomponen(isi,
                        seg + geser, segPanjang - geser, codBawaan);
            } else if (penanda == 0x5C) {
                qcdBawaan = bacaQcd(isi, seg, segPanjang);
            } else if (penanda == 0x5D) {
                int indeks = indeksKomponen(isi, seg, komponen.size());
                int geser = komponen.size() < 257 ? 1 : 2;
                komponen.get(indeks).qcd = bacaQcd(isi, seg + geser,
                        segPanjang - geser);
            } else if (penanda == 0x90) {
                int indeksTile = MesinDokumenUtil.be16(isi, seg);
                int psot = MesinDokumenUtil.be32(isi, seg + 2);
                int akhirTile = psot == 0 ? isi.length : p + psot;
                int q = p + 2 + panjang;
                // Salinan komponen untuk tile ini; COD/COC/QCD/
                // QCC di kepala tile mengganti bawaan utama.
                List<Komponen> salinan = new ArrayList<>();
                for (Komponen k : komponen) {
                    Komponen t = new Komponen();
                    t.kedalaman = k.kedalaman;
                    t.subX = k.subX;
                    t.subY = k.subY;
                    t.bertanda = k.bertanda;
                    t.cod = k.cod;
                    t.qcd = k.qcd;
                    salinan.add(t);
                }
                Cod codTile = codBawaan;
                Qcd qcdTile = qcdBawaan;
                while (q + 4 <= isi.length && q < akhirTile) {
                    if ((isi[q] & 0xFF) != 0xFF)
                        throw new Exception("kepala tile JPEG2000 rusak");
                    int penandaTile = isi[q + 1] & 0xFF;
                    if (penandaTile == 0x93) { q += 2; break; }
                    int panjangTile = MesinDokumenUtil.be16(isi, q + 2);
                    int segTile = q + 4;
                    int segTilePanjang = panjangTile - 2;
                    if (penandaTile == 0x52) {
                        codTile = bacaCod(isi, segTile, segTilePanjang);
                        for (Komponen t : salinan) t.cod = codTile;
                    } else if (penandaTile == 0x53) {
                        int indeks = indeksKomponen(isi, segTile,
                                salinan.size());
                        int geser = salinan.size() < 257 ? 1 : 2;
                        salinan.get(indeks).cod = bacaCodKomponen(isi,
                                segTile + geser,
                                segTilePanjang - geser, codTile);
                    } else if (penandaTile == 0x5C) {
                        qcdTile = bacaQcd(isi, segTile, segTilePanjang);
                        for (Komponen t : salinan) t.qcd = qcdTile;
                    } else if (penandaTile == 0x5D) {
                        int indeks = indeksKomponen(isi, segTile,
                                salinan.size());
                        int geser = salinan.size() < 257 ? 1 : 2;
                        salinan.get(indeks).qcd = bacaQcd(isi,
                                segTile + geser,
                                segTilePanjang - geser);
                    }
                    q += 2 + panjangTile;
                }
                komponenTile.putIfAbsent(indeksTile, salinan);
                int akhirData = Math.min(akhirTile, isi.length);
                // Buang EOC bila tile terakhir tanpa Psot.
                if (psot == 0 && akhirData >= 2
                        && (isi[akhirData - 2] & 0xFF) == 0xFF
                        && (isi[akhirData - 1] & 0xFF) == 0xD9)
                    akhirData -= 2;
                dataTile.computeIfAbsent(indeksTile,
                        k -> new ByteArrayOutputStream())
                        .write(isi, q, Math.max(0, akhirData - q));
                p = akhirTile;
                continue;
            }
            p += 2 + panjang;
        }
        if (lebar <= 0 || tinggi <= 0 || komponen.isEmpty())
            throw new Exception("ukuran JPEG2000 tidak wajar");
        for (Komponen k : komponen) {
            if (k.cod == null) k.cod = codBawaan;
            if (k.qcd == null) k.qcd = qcdBawaan;
        }
        MesinGambarFormat.Gambar gambar =
                new MesinGambarFormat.Gambar(lebar, tinggi);
        int tileX = Math.max(1, (asalX - tileAsalX + lebar + tileLebar - 1)
                / tileLebar);
        int tileY = Math.max(1, (asalY - tileAsalY + tinggi + tileTinggi - 1)
                / tileTinggi);
        for (int ty = 0; ty < tileY; ty++) {
            for (int tx = 0; tx < tileX; tx++) {
                int indeks = ty * tileX + tx;
                ByteArrayOutputStream aliran = dataTile.get(indeks);
                if (aliran == null) continue;
                int x0 = Math.max(asalX, tileAsalX + tx * tileLebar);
                int y0 = Math.max(asalY, tileAsalY + ty * tileTinggi);
                int x1 = Math.min(asalX + lebar,
                        tileAsalX + (tx + 1) * tileLebar);
                int y1 = Math.min(asalY + tinggi,
                        tileAsalY + (ty + 1) * tileTinggi);
                List<Komponen> kompTile = komponenTile.getOrDefault(
                        indeks, komponen);
                for (Komponen k : kompTile) {
                    if (k.cod == null) k.cod = codBawaan;
                    if (k.qcd == null) k.qcd = qcdBawaan;
                    if (k.cod.gaya != 0)
                        throw new Exception("gaya kode-blok JPEG2000 "
                                + k.cod.gaya + " belum didukung");
                }
                double[][][] bidang = dekodeTile(aliran.toByteArray(),
                        kompTile, x1 - x0, y1 - y0);
                MesinDokumenDjvuJpeg2000Wavelet.isiGambar(gambar, bidang, kompTile, kompTile.get(0).cod.mct,
                        x0 - asalX, y0 - asalY, x1 - x0, y1 - y0);
            }
        }
        return gambar;
    }

    private static int cariSoc(byte[] isi) {
        for (int i = 0; i + 1 < isi.length; i++)
            if ((isi[i] & 0xFF) == 0xFF && (isi[i + 1] & 0xFF) == 0x4F)
                return i;
        return -1;
    }

    private static int indeksKomponen(byte[] d, int seg, int jumlah) {
        return jumlah < 257 ? d[seg] & 0xFF
                : MesinDokumenUtil.be16(d, seg);
    }

    private static Cod bacaCod(byte[] d, int seg, int panjang) {
        Cod cod = new Cod();
        int scod = d[seg] & 0xFF;
        cod.progresi = d[seg + 1] & 0xFF;
        cod.lapisan = MesinDokumenUtil.be16(d, seg + 2);
        cod.mct = d[seg + 4] & 0xFF;
        bacaSpCod(cod, d, seg + 5, panjang - 5, scod);
        return cod;
    }

    private static Cod bacaCodKomponen(byte[] d, int seg, int panjang,
                                       Cod bawaan) {
        Cod cod = bawaan.salin();
        int scoc = d[seg] & 0xFF;
        bacaSpCod(cod, d, seg + 1, panjang - 1, scoc);
        return cod;
    }

    private static void bacaSpCod(Cod cod, byte[] d, int seg,
                                  int panjang, int scod) {
        cod.level = d[seg] & 0xFF;
        cod.cbX = d[seg + 1] & 0xFF;
        cod.cbY = d[seg + 2] & 0xFF;
        cod.gaya = d[seg + 3] & 0xFF;
        cod.transformasi = d[seg + 4] & 0xFF;
        if ((scod & 1) != 0 && panjang > 5) {
            int n = Math.min(cod.level + 1, panjang - 5);
            cod.presinkX = new int[n];
            cod.presinkY = new int[n];
            for (int i = 0; i < n; i++) {
                int b = d[seg + 5 + i] & 0xFF;
                cod.presinkX[i] = b & 0x0F;
                cod.presinkY[i] = (b >> 4) & 0x0F;
            }
        }
    }

    private static Qcd bacaQcd(byte[] d, int seg, int panjang) {
        Qcd qcd = new Qcd();
        int sqcd = d[seg] & 0xFF;
        qcd.guard = (sqcd >> 5) & 7;
        qcd.gaya = sqcd & 0x1F;
        if (qcd.gaya == 0) {
            qcd.eksponen = new int[panjang - 1];
            qcd.mantisa = new int[panjang - 1];
            for (int i = 0; i < panjang - 1; i++)
                qcd.eksponen[i] = (d[seg + 1 + i] & 0xFF) >> 3;
        } else {
            int n = (panjang - 1) / 2;
            qcd.eksponen = new int[n];
            qcd.mantisa = new int[n];
            for (int i = 0; i < n; i++) {
                int v = MesinDokumenUtil.be16(d, seg + 1 + i * 2);
                qcd.eksponen[i] = v >> 11;
                qcd.mantisa[i] = v & 0x7FF;
            }
        }
        return qcd;
    }

    private static double[][][] dekodeTile(byte[] data,
                                           List<Komponen> komponen,
                                           int lebarTile,
                                           int tinggiTile)
            throws Exception {
        int jumlah = komponen.size();
        List<List<MesinDokumenDjvuJpeg2000Packet.Resolusi>>
                semuaResolusi = new ArrayList<>();
        for (int c = 0; c < jumlah; c++) {
            Komponen k = komponen.get(c);
            int w = (lebarTile + k.subX - 1) / k.subX;
            int h = (tinggiTile + k.subY - 1) / k.subY;
            semuaResolusi.add(
                    MesinDokumenDjvuJpeg2000Packet.buatSubband(k, w, h));
        }
        int progresi = komponen.get(0).cod.progresi;
        if (progresi < 0 || progresi > 4)
            throw new Exception("urutan progresi JPEG2000 "
                    + progresi + " belum didukung");
        // Satu entri per packet: lapisan, resolusi, komponen,
        // presink, dan posisi presink di kisi rujukan.
        List<long[]> urutan = new ArrayList<>();
        for (int c = 0; c < jumlah; c++) {
            Komponen k = komponen.get(c);
            for (int r = 0; r < semuaResolusi.get(c).size(); r++) {
                MesinDokumenDjvuJpeg2000Packet.Resolusi res =
                        semuaResolusi.get(c).get(r);
                for (int py = 0; py < res.ny; py++)
                    for (int px = 0; px < res.nx; px++) {
                        long posX = (long) px << Math.min(30,
                                res.ppx + k.cod.level - r);
                        long posY = (long) py << Math.min(30,
                                res.ppy + k.cod.level - r);
                        for (int l = 0; l < k.cod.lapisan; l++)
                            urutan.add(new long[]{l, r, c,
                                    py * res.nx + px, posX, posY});
                    }
            }
        }
        urutan.sort((a, b) -> {
            long[] ka = kunciProgresi(progresi, a);
            long[] kb = kunciProgresi(progresi, b);
            for (int i = 0; i < ka.length; i++)
                if (ka[i] != kb[i]) return Long.compare(ka[i], kb[i]);
            return 0;
        });
        int posisi = 0;
        for (long[] packet : urutan) {
            int lapisan = (int) packet[0];
            int r = (int) packet[1];
            int c = (int) packet[2];
            int presink = (int) packet[3];
            posisi = MesinDokumenDjvuJpeg2000Packet.bacaPacket(data,
                    posisi, lapisan, semuaResolusi.get(c).get(r),
                    presink);
        }
        double[][][] bidang = new double[jumlah][][];
        for (int c = 0; c < jumlah; c++) {
            Komponen k = komponen.get(c);
            List<MesinDokumenDjvuJpeg2000Packet.Subband[]> subband =
                    new ArrayList<>();
            for (MesinDokumenDjvuJpeg2000Packet.Resolusi res
                    : semuaResolusi.get(c)) {
                for (MesinDokumenDjvuJpeg2000Packet.Subband sb
                        : res.subband)
                    MesinDokumenDjvuJpeg2000Packet.dekodeSubband(k, sb);
                subband.add(res.subband);
            }
            bidang[c] = MesinDokumenDjvuJpeg2000Wavelet.waveletInvers(
                    subband, k.cod.transformasi);
        }
        return bidang;
    }

    /** Kunci urut packet menurut urutan progresi COD. */
    private static long[] kunciProgresi(int progresi, long[] p) {
        long l = p[0], r = p[1], c = p[2], presink = p[3];
        long posX = p[4], posY = p[5];
        switch (progresi) {
            case 0: return new long[]{l, r, c, presink};
            case 1: return new long[]{r, l, c, presink};
            case 2: return new long[]{r, posY, posX, c, l};
            case 3: return new long[]{posY, posX, c, r, l};
            default: return new long[]{c, posY, posX, r, l};
        }
    }
}
