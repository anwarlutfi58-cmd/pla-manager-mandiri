package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
/**
 * Dekoder JPEG2000 tulisan sendiri: wadah JP2/codestream,
 * kepala utama/ubin; paket EBCOT/wavelet di berkas pendamping.
 */
final class MesinJpeg2000 {
    private MesinJpeg2000() {}

    static final class Komp {
        int bit;
        boolean tanda;
        int xr = 1, yr = 1;
    }

    static final class Gaya {
        int urutan, lapisan = 1;
        boolean mct, sop, eph;
        int tingkat, cbX = 6, cbY = 6, gayaBlok, transformasi = 1;
        int[] presinkX, presinkY;

        Gaya salin() {
            Gaya g = new Gaya();
            g.urutan = urutan;
            g.lapisan = lapisan;
            g.mct = mct;
            g.sop = sop;
            g.eph = eph;
            g.tingkat = tingkat;
            g.cbX = cbX;
            g.cbY = cbY;
            g.gayaBlok = gayaBlok;
            g.transformasi = transformasi;
            g.presinkX = presinkX;
            g.presinkY = presinkY;
            return g;
        }
    }

    static final class Kuant {
        int penjaga, gaya;
        int[] exp = new int[64];
        double[] mant = new double[64];
        int jumlah;
    }

    static final class Poc {
        int rs, cs, lye, re, ce, urutan;
    }

    static final class Ubin {
        int indeks;
        final ByteArrayOutputStream data = new ByteArrayOutputStream();
        Gaya gaya;
        Gaya[] gayaKomp;
        Kuant kuant;
        Kuant[] kuantKomp;
        int[] roi;
        List<Poc> poc;
        byte[] kepalaPaket;
    }

    static final class Hasil {
        int lebar, tinggi, ruangWarna;
        int[][] komponen;
        int[] bit;
        boolean[] tanda;
    }

    private byte[] d;
    int xsiz, ysiz, xosiz, yosiz, xtsiz, ytsiz, xtosiz, ytosiz;
    Komp[] komp;
    Gaya gayaUtama;
    Gaya[] gayaKompUtama;
    Kuant kuantUtama;
    Kuant[] kuantKompUtama;
    int[] roiUtama;
    List<Poc> pocUtama;
    byte[] ppm;
    int ruangWarna;
    final List<Ubin> ubin = new ArrayList<>();

    static boolean adalahJpeg2000(byte[] d) {
        if (d == null || d.length < 4) return false;
        if ((d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0x4F) return true;
        return d.length >= 12
                && (d[0] & 0xFF) == 0 && (d[1] & 0xFF) == 0
                && (d[2] & 0xFF) == 0 && (d[3] & 0xFF) == 0x0C
                && d[4] == 'j' && d[5] == 'P';
    }

    static MesinGambarFormat.Gambar dekode(byte[] data)
            throws Exception {
        return MesinJpeg2000Gambar.dekode(data);
    }

    static Hasil dekodeKomponen(byte[] data) throws Exception {
        MesinJpeg2000 j = new MesinJpeg2000();
        j.d = ekstrakCodestream(data, j);
        j.urai();
        Hasil h = MesinJpeg2000Rakit.rakit(j);
        h.ruangWarna = j.ruangWarna;
        return h;
    }

    private static byte[] ekstrakCodestream(byte[] data,
            MesinJpeg2000 j) throws Exception {
        if (data.length >= 2 && (data[0] & 0xFF) == 0xFF
                && (data[1] & 0xFF) == 0x4F) return data;
        int pos = 0;
        while (pos + 8 <= data.length) {
            long panjang = u32(data, pos);
            String jenis = new String(data, pos + 4, 4,
                    java.nio.charset.StandardCharsets.US_ASCII);
            int kepala = 8;
            if (panjang == 1) {
                panjang = ((long) u32(data, pos + 8) << 32)
                        | u32(data, pos + 12);
                kepala = 16;
            } else if (panjang == 0) {
                panjang = data.length - pos;
            }
            if (panjang < kepala || pos + panjang > data.length + 1)
                break;
            if (jenis.equals("jp2h")) {
                int p2 = pos + kepala;
                int akhir2 = (int) Math.min(data.length,
                        pos + panjang);
                while (p2 + 8 <= akhir2) {
                    long pj = u32(data, p2);
                    String j2 = new String(data, p2 + 4, 4,
                            java.nio.charset.StandardCharsets
                            .US_ASCII);
                    if (pj < 8) break;
                    if (j2.equals("colr") && pj >= 15
                            && data[p2 + 8] == 1) {
                        j.ruangWarna = (int) u32(data, p2 + 11);
                    }
                    p2 += (int) pj;
                }
            }
            if (jenis.equals("jp2c")) {
                return Arrays.copyOfRange(data, pos + kepala,
                        (int) Math.min(data.length, pos + panjang));
            }
            pos += (int) panjang;
        }
        throw new Exception("codestream JPEG2000 tidak ditemukan");
    }

    private static int u16(byte[] d, int p) {
        return ((d[p] & 0xFF) << 8) | (d[p + 1] & 0xFF);
    }

    private static long u32(byte[] d, int p) {
        return ((long) (d[p] & 0xFF) << 24)
                | ((d[p + 1] & 0xFF) << 16)
                | ((d[p + 2] & 0xFF) << 8) | (d[p + 3] & 0xFF);
    }

    private void urai() throws Exception {
        if (d.length < 4 || u16(d, 0) != 0xFF4F)
            throw new Exception("bukan codestream JPEG2000");
        int pos = 2;
        List<byte[]> ppmBagian = new ArrayList<>();
        List<Integer> ppmUrutan = new ArrayList<>();
        while (pos + 2 <= d.length) {
            int penanda = u16(d, pos);
            if (penanda == 0xFFD9) break;
            if (penanda == 0xFF90) {
                pos = uraiUbin(pos);
                continue;
            }
            if (pos + 4 > d.length) break;
            int panjang = u16(d, pos + 2);
            int isi = pos + 4;
            int akhir = Math.min(d.length, pos + 2 + panjang);
            switch (penanda) {
                case 0xFF51: uraiSiz(isi); break;
                case 0xFF52: gayaUtama = uraiCod(isi); break;
                case 0xFF53: {
                    int c = indeksKomp(isi);
                    gayaKompUtama[c] = uraiCoc(
                            isi + (komp.length < 257 ? 1 : 2));
                    break;
                }
                case 0xFF5C: kuantUtama = uraiQcd(isi, akhir); break;
                case 0xFF5D: {
                    int c = indeksKomp(isi);
                    kuantKompUtama[c] = uraiQcd(
                            isi + (komp.length < 257 ? 1 : 2), akhir);
                    break;
                }
                case 0xFF5E: {
                    int c = indeksKomp(isi);
                    int p = isi + (komp.length < 257 ? 1 : 2);
                    if (d[p] == 0) roiUtama[c] = d[p + 1] & 0xFF;
                    break;
                }
                case 0xFF5F: pocUtama = uraiPoc(isi, akhir); break;
                case 0xFF60: {
                    int z = d[isi] & 0xFF;
                    int p = isi + 1;
                    ByteArrayOutputStream gabung =
                            new ByteArrayOutputStream();
                    while (p + 4 <= akhir) {
                        int n = (int) u32(d, p);
                        p += 4;
                        int ambil = Math.min(n, akhir - p);
                        gabung.write(d, p, ambil);
                        p += ambil;
                    }
                    ppmBagian.add(gabung.toByteArray());
                    ppmUrutan.add(z);
                    break;
                }
                default: break;
            }
            pos = akhir;
        }
        if (!ppmBagian.isEmpty()) {
            Integer[] urut = new Integer[ppmBagian.size()];
            for (int i = 0; i < urut.length; i++) urut[i] = i;
            Arrays.sort(urut, (a, b) ->
                    ppmUrutan.get(a) - ppmUrutan.get(b));
            ByteArrayOutputStream gabung = new ByteArrayOutputStream();
            for (int i : urut) {
                byte[] b = ppmBagian.get(i);
                gabung.write(b, 0, b.length);
            }
            ppm = gabung.toByteArray();
        }
    }

    private int indeksKomp(int p) {
        return komp.length < 257 ? d[p] & 0xFF : u16(d, p);
    }

    private void uraiSiz(int p) {
        xsiz = (int) u32(d, p + 2);
        ysiz = (int) u32(d, p + 6);
        xosiz = (int) u32(d, p + 10);
        yosiz = (int) u32(d, p + 14);
        xtsiz = (int) u32(d, p + 18);
        ytsiz = (int) u32(d, p + 22);
        xtosiz = (int) u32(d, p + 26);
        ytosiz = (int) u32(d, p + 30);
        int csiz = u16(d, p + 34);
        komp = new Komp[csiz];
        for (int i = 0; i < csiz; i++) {
            Komp k = new Komp();
            int s = d[p + 36 + i * 3] & 0xFF;
            k.tanda = (s & 0x80) != 0;
            k.bit = (s & 0x7F) + 1;
            k.xr = d[p + 37 + i * 3] & 0xFF;
            k.yr = d[p + 38 + i * 3] & 0xFF;
            komp[i] = k;
        }
        gayaKompUtama = new Gaya[csiz];
        kuantKompUtama = new Kuant[csiz];
        roiUtama = new int[csiz];
    }

    private Gaya uraiCod(int p) {
        Gaya g = new Gaya();
        int scod = d[p] & 0xFF;
        g.sop = (scod & 2) != 0;
        g.eph = (scod & 4) != 0;
        g.urutan = d[p + 1] & 0xFF;
        g.lapisan = u16(d, p + 2);
        g.mct = d[p + 4] != 0;
        uraiSp(g, p + 5, (scod & 1) != 0);
        return g;
    }

    private Gaya uraiCoc(int p) {
        Gaya g = gayaUtama == null ? new Gaya() : gayaUtama.salin();
        int scoc = d[p] & 0xFF;
        uraiSp(g, p + 1, (scoc & 1) != 0);
        return g;
    }

    private void uraiSp(Gaya g, int p, boolean presink) {
        g.tingkat = d[p] & 0xFF;
        g.cbX = (d[p + 1] & 0xFF) + 2;
        g.cbY = (d[p + 2] & 0xFF) + 2;
        g.gayaBlok = d[p + 3] & 0xFF;
        g.transformasi = d[p + 4] & 0xFF;
        if (presink) {
            g.presinkX = new int[g.tingkat + 1];
            g.presinkY = new int[g.tingkat + 1];
            for (int i = 0; i <= g.tingkat; i++) {
                int v = d[p + 5 + i] & 0xFF;
                g.presinkX[i] = v & 0x0F;
                g.presinkY[i] = (v >> 4) & 0x0F;
            }
        } else {
            g.presinkX = null;
            g.presinkY = null;
        }
    }

    private Kuant uraiQcd(int p, int akhir) {
        Kuant q = new Kuant();
        int sq = d[p] & 0xFF;
        q.penjaga = sq >> 5;
        q.gaya = sq & 0x1F;
        int q2 = p + 1;
        int i = 0;
        if (q.gaya == 0) {
            while (q2 < akhir && i < 64) {
                q.exp[i] = (d[q2] & 0xFF) >> 3;
                q.mant[i] = 0;
                i++;
                q2++;
            }
        } else {
            while (q2 + 1 < akhir && i < 64) {
                int v = u16(d, q2);
                q.exp[i] = v >> 11;
                q.mant[i] = v & 0x7FF;
                i++;
                q2 += 2;
                if (q.gaya == 1) break;
            }
        }
        q.jumlah = i;
        return q;
    }

    private List<Poc> uraiPoc(int p, int akhir) {
        List<Poc> hasil = new ArrayList<>();
        int lebarKomp = komp.length < 257 ? 1 : 2;
        int ukuran = 1 + lebarKomp + 2 + 1 + lebarKomp + 1;
        while (p + ukuran <= akhir) {
            Poc poc = new Poc();
            poc.rs = d[p] & 0xFF;
            p++;
            poc.cs = lebarKomp == 1 ? d[p] & 0xFF : u16(d, p);
            p += lebarKomp;
            poc.lye = u16(d, p);
            p += 2;
            poc.re = d[p] & 0xFF;
            p++;
            poc.ce = lebarKomp == 1 ? d[p] & 0xFF : u16(d, p);
            p += lebarKomp;
            poc.urutan = d[p] & 0xFF;
            p++;
            hasil.add(poc);
        }
        return hasil;
    }

    private int uraiUbin(int pos) throws Exception {
        int mulaiSot = pos;
        int indeks = u16(d, pos + 4);
        long psot = u32(d, pos + 6);
        Ubin u = null;
        for (Ubin x : ubin) if (x.indeks == indeks) u = x;
        if (u == null) {
            u = new Ubin();
            u.indeks = indeks;
            u.gayaKomp = new Gaya[komp.length];
            u.kuantKomp = new Kuant[komp.length];
            u.roi = new int[komp.length];
            ubin.add(u);
        }
        pos += 12;
        List<byte[]> pptBagian = new ArrayList<>();
        List<Integer> pptUrutan = new ArrayList<>();
        while (pos + 2 <= d.length) {
            int penanda = u16(d, pos);
            if (penanda == 0xFF93) {
                pos += 2;
                break;
            }
            int panjang = u16(d, pos + 2);
            int isi = pos + 4;
            int akhir = Math.min(d.length, pos + 2 + panjang);
            switch (penanda) {
                case 0xFF52: u.gaya = uraiCod(isi); break;
                case 0xFF53: {
                    int c = indeksKomp(isi);
                    u.gayaKomp[c] = uraiCoc(
                            isi + (komp.length < 257 ? 1 : 2));
                    break;
                }
                case 0xFF5C: u.kuant = uraiQcd(isi, akhir); break;
                case 0xFF5D: {
                    int c = indeksKomp(isi);
                    u.kuantKomp[c] = uraiQcd(
                            isi + (komp.length < 257 ? 1 : 2), akhir);
                    break;
                }
                case 0xFF5E: {
                    int c = indeksKomp(isi);
                    int p = isi + (komp.length < 257 ? 1 : 2);
                    if (d[p] == 0) u.roi[c] = d[p + 1] & 0xFF;
                    break;
                }
                case 0xFF5F: u.poc = uraiPoc(isi, akhir); break;
                case 0xFF61:
                    pptUrutan.add(d[isi] & 0xFF);
                    pptBagian.add(Arrays.copyOfRange(d, isi + 1,
                            akhir));
                    break;
                default: break;
            }
            pos = akhir;
        }
        int akhirUbin;
        if (psot == 0) {
            akhirUbin = d.length;
            // Potong EOC di ujung bila ada.
            if (akhirUbin >= 2 && u16(d, akhirUbin - 2) == 0xFFD9)
                akhirUbin -= 2;
        } else {
            akhirUbin = (int) Math.min(d.length, mulaiSot + psot);
        }
        if (akhirUbin > pos) u.data.write(d, pos, akhirUbin - pos);
        if (!pptBagian.isEmpty()) {
            Integer[] urut = new Integer[pptBagian.size()];
            for (int i = 0; i < urut.length; i++) urut[i] = i;
            Arrays.sort(urut, (a, b) ->
                    pptUrutan.get(a) - pptUrutan.get(b));
            ByteArrayOutputStream gabung = new ByteArrayOutputStream();
            if (u.kepalaPaket != null)
                gabung.write(u.kepalaPaket, 0, u.kepalaPaket.length);
            for (int i : urut) {
                byte[] b = pptBagian.get(i);
                gabung.write(b, 0, b.length);
            }
            u.kepalaPaket = gabung.toByteArray();
        }
        return akhirUbin;
    }

    static int ceilDiv(int a, int b) {
        return -Math.floorDiv(-a, b);
    }
}
