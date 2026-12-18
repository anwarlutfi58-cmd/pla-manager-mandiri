package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.util.*;

/**
 * Kepala packet JPEG2000: pohon tag inklusi dan bit-plane
 * kosong, pembaca bit berstuffing, grid kode-blok subband,
 * dan dekuantisasi koefisien EBCOT.
 */
final class MesinDokumenDjvuJpeg2000Packet {
    private MesinDokumenDjvuJpeg2000Packet() {}

    static final class Blok {
        int x, y, lebar, tinggi, orientasi, indeksEks, gx, gy;
        boolean pernah;
        int lblock = 3, nol = -1, lintasan;
        final ByteArrayOutputStream data = new ByteArrayOutputStream();
    }

    static final class Subband {
        int lebar, tinggi, orientasi, indeksEks, gain;
        Blok[][] blok;
        final List<Presink> presink = new ArrayList<>();
        double[][] koef;
    }

    /** Satu presink: kode-bloknya dan pohon tagnya sendiri. */
    static final class Presink {
        final List<Blok> blok = new ArrayList<>();
        PohonTag pohonMasuk, pohonNol;
    }

    /** Satu tingkat resolusi beserta kisi presinknya. */
    static final class Resolusi {
        Subband[] subband;
        int nx, ny, ppx, ppy;
    }

    static final class PohonTag {
        private final int lebar, tinggi, tingkat;
        private final int[][][] nilai, rendah;
        private final boolean[][][] diketahui;

        PohonTag(int lebar, int tinggi) {
            this.lebar = lebar;
            this.tinggi = tinggi;
            int t = 1, w = lebar, h = tinggi;
            while (w > 1 || h > 1) {
                w = (w + 1) / 2;
                h = (h + 1) / 2;
                t++;
            }
            tingkat = t;
            nilai = new int[t][][];
            rendah = new int[t][][];
            diketahui = new boolean[t][][];
            w = lebar;
            h = tinggi;
            for (int i = 0; i < t; i++) {
                nilai[i] = new int[h][w];
                rendah[i] = new int[h][w];
                diketahui[i] = new boolean[h][w];
                w = (w + 1) / 2;
                h = (h + 1) / 2;
            }
        }

        int dekode(PembacaBit br, int x, int y, int ambang) {
            int nilaiInduk = 0;
            for (int i = tingkat - 1; i >= 0; i--) {
                int nx = x >> i, ny = y >> i;
                if (!diketahui[i][ny][nx]) {
                    if (rendah[i][ny][nx] < nilaiInduk)
                        rendah[i][ny][nx] = nilaiInduk;
                    while (rendah[i][ny][nx] < ambang) {
                        if (br.baca() != 0) {
                            diketahui[i][ny][nx] = true;
                            nilai[i][ny][nx] = rendah[i][ny][nx];
                            break;
                        }
                        rendah[i][ny][nx]++;
                    }
                    if (!diketahui[i][ny][nx])
                        return rendah[i][ny][nx];
                }
                nilaiInduk = nilai[i][ny][nx];
            }
            return nilaiInduk;
        }
    }

    static final class PembacaBit {
        private final byte[] data;
        int posisi;
        private int bit, kini;

        PembacaBit(byte[] data, int posisi) {
            this.data = data;
            this.posisi = posisi;
        }

        int baca() {
            if (bit == 0) {
                kini = posisi < data.length ? data[posisi] & 0xFF : 0;
                posisi++;
                bit = 8;
                if (posisi >= 2 && (data[posisi - 2] & 0xFF) == 0xFF)
                    bit = 7;
            }
            bit--;
            return (kini >> bit) & 1;
        }

        int bacaBanyak(int n) {
            int v = 0;
            for (int i = 0; i < n; i++) v = (v << 1) | baca();
            return v;
        }

        void sejajarByte() {
            bit = 0;
        }
    }

    static List<Resolusi> buatSubband(MesinDokumenDjvuJpeg2000.Komponen k, int w, int h) {
        int level = k.cod.level;
        int[][] ukuranLevel = new int[level][];
        int cw = w, ch = h;
        for (int i = 0; i < level; i++) {
            int lw = (cw + 1) / 2, hw = cw / 2;
            int lh = (ch + 1) / 2, hh = ch / 2;
            ukuranLevel[i] = new int[]{lw, hw, lh, hh};
            cw = lw;
            ch = lh;
        }
        List<Resolusi> hasil = new ArrayList<>();
        for (int r = 0; r <= level; r++) {
            Resolusi res = new Resolusi();
            res.ppx = k.cod.presinkX != null && r < k.cod.presinkX.length
                    ? k.cod.presinkX[r] : 15;
            res.ppy = k.cod.presinkY != null && r < k.cod.presinkY.length
                    ? k.cod.presinkY[r] : 15;
            int geser = level - r;
            int wr = (w + (1 << geser) - 1) >> geser;
            int hr = (h + (1 << geser) - 1) >> geser;
            res.nx = Math.max(1, (wr + (1 << res.ppx) - 1) >> res.ppx);
            res.ny = Math.max(1, (hr + (1 << res.ppy) - 1) >> res.ppy);
            if (r == 0) {
                res.subband = new Subband[]{buatSubband(k, cw, ch, 0, 0, 0,
                        r, res)};
            } else {
                int[] u = ukuranLevel[level - r];
                int indeksEks = 1 + (r - 1) * 3;
                res.subband = new Subband[]{
                        buatSubband(k, u[1], u[2], 1, indeksEks, 1, r, res),
                        buatSubband(k, u[0], u[3], 0, indeksEks + 1, 1, r, res),
                        buatSubband(k, u[1], u[3], 2, indeksEks + 2, 2, r, res)};
            }
            hasil.add(res);
        }
        return hasil;
    }

    private static Subband buatSubband(MesinDokumenDjvuJpeg2000.Komponen k, int w, int h,
                                       int orientasi, int indeksEks,
                                       int gain, int r, Resolusi res) {
        Subband sb = new Subband();
        sb.lebar = w;
        sb.tinggi = h;
        sb.orientasi = orientasi;
        sb.indeksEks = indeksEks;
        sb.gain = gain;
        sb.koef = new double[h][w];
        // Ukuran presink dalam koordinat subband: resolusi 0
        // memakai 2^pp, subband rincian separuhnya. Kode-blok
        // tidak boleh melewati batas presink.
        int expPw = r == 0 ? res.ppx : Math.max(0, res.ppx - 1);
        int expPh = r == 0 ? res.ppy : Math.max(0, res.ppy - 1);
        int pw = 1 << expPw;
        int ph = 1 << expPh;
        int cbW = 1 << Math.min(k.cod.cbX + 2, expPw);
        int cbH = 1 << Math.min(k.cod.cbY + 2, expPh);
        int gridW = Math.max(1, (w + cbW - 1) / cbW);
        int gridH = Math.max(1, (h + cbH - 1) / cbH);
        sb.blok = new Blok[gridH][gridW];
        for (int i = 0; i < res.nx * res.ny; i++)
            sb.presink.add(new Presink());
        for (int gy = 0; gy < gridH; gy++) {
            for (int gx = 0; gx < gridW; gx++) {
                Blok b = new Blok();
                b.x = gx * cbW;
                b.y = gy * cbH;
                b.lebar = Math.min(cbW, w - b.x);
                b.tinggi = Math.min(cbH, h - b.y);
                b.orientasi = orientasi;
                b.indeksEks = indeksEks;
                int px = Math.min(res.nx - 1, b.x / pw);
                int py = Math.min(res.ny - 1, b.y / ph);
                b.gx = (b.x - px * pw) / cbW;
                b.gy = (b.y - py * ph) / cbH;
                sb.blok[gy][gx] = b;
                sb.presink.get(py * res.nx + px).blok.add(b);
            }
        }
        for (Presink pr : sb.presink) {
            int gw = 1, gh = 1;
            for (Blok b : pr.blok) {
                gw = Math.max(gw, b.gx + 1);
                gh = Math.max(gh, b.gy + 1);
            }
            pr.pohonMasuk = new PohonTag(gw, gh);
            pr.pohonNol = new PohonTag(gw, gh);
        }
        return sb;
    }

    static int bacaPacket(byte[] data, int posisi, int lapisan,
                                  Resolusi resolusi, int presinkKe) {
        PembacaBit br = new PembacaBit(data, posisi);
        List<Blok> termasuk = new ArrayList<>();
        List<Integer> panjangSegmen = new ArrayList<>();
        if (br.baca() != 0) {
            for (Subband sb : resolusi.subband) {
                if (sb.lebar == 0 || sb.tinggi == 0) continue;
                if (presinkKe >= sb.presink.size()) continue;
                Presink pr = sb.presink.get(presinkKe);
                {
                    for (Blok b : pr.blok) {
                        int gx = b.gx, gy = b.gy;
                        boolean masuk;
                        if (b.pernah) {
                            masuk = br.baca() != 0;
                        } else {
                            int nilai = pr.pohonMasuk.dekode(br, gx, gy,
                                    lapisan + 1);
                            masuk = nilai <= lapisan;
                        }
                        if (!masuk) continue;
                        if (!b.pernah) {
                            b.nol = pr.pohonNol.dekode(br, gx, gy,
                                    Integer.MAX_VALUE);
                            b.pernah = true;
                        }
                        int lintasan = bacaLintasan(br);
                        b.lintasan += lintasan;
                        while (br.baca() != 0) b.lblock++;
                        int bitPanjang = b.lblock
                                + (31 - Integer.numberOfLeadingZeros(
                                Math.max(1, lintasan)));
                        int panjang = br.bacaBanyak(bitPanjang);
                        termasuk.add(b);
                        panjangSegmen.add(panjang);
                    }
                }
            }
        }
        br.sejajarByte();
        int p = br.posisi;
        for (int i = 0; i < termasuk.size(); i++) {
            int panjang = panjangSegmen.get(i);
            int ambil = Math.min(panjang, Math.max(0, data.length - p));
            termasuk.get(i).data.write(data, p, ambil);
            p += panjang;
        }
        return p;
    }

    private static int bacaLintasan(PembacaBit br) {
        if (br.baca() == 0) return 1;
        if (br.baca() == 0) return 2;
        int bit = br.bacaBanyak(2);
        if (bit != 3) return 3 + bit;
        bit = br.bacaBanyak(5);
        if (bit != 31) return 6 + bit;
        return 37 + br.bacaBanyak(7);
    }

    static void dekodeSubband(MesinDokumenDjvuJpeg2000.Komponen k, Subband sb) {
        int eksponen = eksponen(k, sb);
        int mb = k.qcd.guard + eksponen - 1;
        double langkah = langkahKuantisasi(k, sb, eksponen);
        for (Blok[] baris : sb.blok) {
            for (Blok b : baris) {
                if (!b.pernah || b.lebar <= 0 || b.tinggi <= 0) continue;
                double[][] koef = MesinDokumenDjvuJpeg2000Ebcot.dekodeBlok(
                        b.data.toByteArray(), b.lebar, b.tinggi,
                        b.orientasi, mb, Math.max(0, b.nol), b.lintasan,
                        k.qcd.gaya != 0);
                for (int y = 0; y < b.tinggi; y++)
                    for (int x = 0; x < b.lebar; x++) {
                        double v = koef[y][x] * langkah;
                        sb.koef[b.y + y][b.x + x] = v;
                    }
            }
        }
    }

    private static int eksponen(MesinDokumenDjvuJpeg2000.Komponen k, Subband sb) {
        if (k.qcd.eksponen.length == 0) return k.kedalaman + sb.gain;
        if (k.qcd.gaya == 1) {
            // Scalar derived: hanya eksponen LL yang disimpan.
            int tingkat = sb.indeksEks == 0 ? 0
                    : (sb.indeksEks - 1) / 3 + 1;
            return k.qcd.eksponen[0] - (k.cod.level - tingkat);
        }
        int indeks = Math.min(sb.indeksEks, k.qcd.eksponen.length - 1);
        return k.qcd.eksponen[indeks];
    }

    private static double langkahKuantisasi(MesinDokumenDjvuJpeg2000.Komponen k, Subband sb,
                                            int eksponen) {
        int mantisa = 0;
        if (k.qcd.gaya == 2 && k.qcd.mantisa.length > 0) {
            int indeks = Math.min(sb.indeksEks,
                    k.qcd.mantisa.length - 1);
            mantisa = k.qcd.mantisa[indeks];
        } else if (k.qcd.gaya == 1 && k.qcd.mantisa.length > 0) {
            mantisa = k.qcd.mantisa[0];
        }
        int rb = k.kedalaman + sb.gain;
        return Math.pow(2.0, rb - eksponen) * (1.0 + mantisa / 2048.0);
    }


}
