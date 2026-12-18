package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;

/**
 * Dekoder Musepack SV8 (MPCK) tulisan sendiri: paket SH/AP,
 * bingkai 1152 sampel, 32 subband x 36 sampel, resolusi turun
 * dari band tertinggi, bendera mid/side berkode enumerasi,
 * pemilih+selisih scalefactor (absolut pada bingkai kunci tiap
 * blok AP), sampel Huffman/enumerasi/plain, substitusi noise,
 * matriks mid/side, lalu sintesis polyphase yang sama dengan
 * SV7 (prototipe rancangan sendiri, bukan jendela resmi, jadi
 * keluaran lossy ini terukur nada/amplitudonya, bukan
 * bit-persis dekoder resmi). Terbukti pada fixture mpcenc
 * resmi: sisa bit tiap blok AP hanya bantalan 0-7 bit, nada
 * 100/440/1000/15000 Hz dominan, senyap tetap senyap, mono
 * dan tanpa-mid/side ikut terbaca. Batas jujur: kanal > 2
 * belum didekode. CRC kepala SH diperiksa.
 */
final class MesinDekodeMpcSv8 {
    private MesinDekodeMpcSv8() {}

    private static final int[] FS = {44100, 48000, 37800, 32000};
    private static final long[][] COMB = buatComb();

    private static long[][] buatComb() {
        long[][] c = new long[33][33];
        for (int n = 0; n < 33; n++) {
            c[n][0] = c[n][n] = 1;
            for (int k = 1; k < n; k++)
                c[n][k] = c[n - 1][k - 1] + c[n - 1][k];
        }
        return c;
    }

    private static long comb(int n, int k) {
        return k < 0 || k > n ? 0 : COMB[n][k];
    }

    /** Pembaca bit SV8: byte berurutan, bit dari MSB. */
    private static final class Bit {
        final byte[] b;
        final int akhir;
        int pos; // posisi bit dari awal larik
        Bit(byte[] b, int awal, int akhir) {
            this.b = b; this.pos = awal * 8; this.akhir = akhir * 8;
        }
        int baca(int n) throws IOException {
            int v = 0;
            for (int i = 0; i < n; i++) {
                if (pos >= akhir)
                    throw new IOException("Aliran MPC SV8 terpotong");
                v = (v << 1) | ((b[pos / 8] >> (7 - pos % 8)) & 1);
                pos++;
            }
            return v;
        }
        int huff(Map<Integer, Integer> tabel) throws IOException {
            int kode = 1;
            for (int i = 0; i < 20; i++) {
                kode = (kode << 1) | baca(1);
                Integer v = tabel.get(kode);
                if (v != null) return v;
            }
            throw new IOException("Kode Huffman MPC SV8 tidak dikenal");
        }
        /** Nilai 0..maks, biner terpotong. */
        int log(int maks) throws IOException {
            if (maks == 0) return 0;
            int w = 32 - Integer.numberOfLeadingZeros(maks);
            int hilang = (1 << w) - (maks + 1);
            int v = w > 1 ? baca(w - 1) : 0;
            if (v >= hilang) v = 2 * v + baca(1) - hilang;
            return v;
        }
        /** Pola k bit menyala dari n, sebagai bitmask. */
        int enumerasi(int k, int n) throws IOException {
            if (k == 0) return 0;
            long total = comb(n, k);
            int w = 64 - Long.numberOfLeadingZeros(total - 1);
            long hilang = (1L << w) - total;
            long idx = w > 1 ? baca(w - 1) : 0;
            if (idx >= hilang) idx = 2 * idx + baca(1) - hilang;
            int pola = 0, kk = k;
            for (int p = n - 1; p >= 0 && kk > 0; p--) {
                if (idx >= comb(p, kk)) {
                    pola |= 1 << p;
                    idx -= comb(p, kk);
                    kk--;
                }
            }
            return pola;
        }
    }

    private static Map<Integer, Integer> tabel(String s) {
        Map<Integer, Integer> m = new HashMap<>();
        for (String e : s.split(",")) {
            int titik = e.indexOf(':');
            String kode = e.substring(0, titik);
            int kunci = 1;
            for (int i = 0; i < kode.length(); i++)
                kunci = (kunci << 1) | (kode.charAt(i) - '0');
            m.put(kunci, Integer.valueOf(e.substring(titik + 1)));
        }
        return m;
    }

    private static final Map<Integer, Integer> BANDS =
            tabel(MesinDekodeMpcSv8Tabel.BANDS);
    private static final Map<Integer, Integer> RES1 =
            tabel(MesinDekodeMpcSv8Tabel.RES1);
    private static final Map<Integer, Integer> RES2 =
            tabel(MesinDekodeMpcSv8Tabel.RES2);
    private static final Map<Integer, Integer> SCFI1 =
            tabel(MesinDekodeMpcSv8Tabel.SCFI1);
    private static final Map<Integer, Integer> SCFI2 =
            tabel(MesinDekodeMpcSv8Tabel.SCFI2);
    private static final Map<Integer, Integer> DSCF23 =
            tabel(MesinDekodeMpcSv8Tabel.DSCF23);
    private static final Map<Integer, Integer> DSCF1 =
            tabel(MesinDekodeMpcSv8Tabel.DSCF1);
    private static final Map<Integer, Integer> Q1 =
            tabel(MesinDekodeMpcSv8Tabel.Q1);
    private static final Map<Integer, Integer> Q9 =
            tabel(MesinDekodeMpcSv8Tabel.Q9);
    @SuppressWarnings("unchecked")
    private static final Map<Integer, Integer>[][] Q = new Map[9][2];
    static {
        Q[2] = new Map[]{tabel(MesinDekodeMpcSv8Tabel.Q2T0),
                tabel(MesinDekodeMpcSv8Tabel.Q2T1)};
        Q[3] = new Map[]{tabel(MesinDekodeMpcSv8Tabel.Q3), null};
        Q[4] = new Map[]{tabel(MesinDekodeMpcSv8Tabel.Q4), null};
        Q[5] = new Map[]{tabel(MesinDekodeMpcSv8Tabel.Q5T0),
                tabel(MesinDekodeMpcSv8Tabel.Q5T1)};
        Q[6] = new Map[]{tabel(MesinDekodeMpcSv8Tabel.Q6T0),
                tabel(MesinDekodeMpcSv8Tabel.Q6T1)};
        Q[7] = new Map[]{tabel(MesinDekodeMpcSv8Tabel.Q7T0),
                tabel(MesinDekodeMpcSv8Tabel.Q7T1)};
        Q[8] = new Map[]{tabel(MesinDekodeMpcSv8Tabel.Q8T0),
                tabel(MesinDekodeMpcSv8Tabel.Q8T1)};
    }

    private static long varint(byte[] b, int[] p, int akhir)
            throws IOException {
        long v = 0;
        while (true) {
            if (p[0] >= akhir)
                throw new IOException("Paket MPC SV8 terpotong");
            int x = b[p[0]++] & 0xFF;
            v = (v << 7) | (x & 0x7F);
            if ((x & 0x80) == 0) return v;
            if (v > (1L << 56))
                throw new IOException("Ukuran paket MPC SV8 rusak");
        }
    }

    static MesinDekodePcm.Hasil dekode(byte[] b, int mulai)
            throws IOException {
        if (!MesinDekodePcm.teks(b, mulai, "MPCK"))
            throw new IOException("Bukan berkas Musepack SV8");
        long sampel = -1, senyapAwal = 0;
        int fs = 0, bandMaks = 0, kanal = 0, pangkatBlok = 0;
        boolean midSide = false;
        List<int[]> blokAudio = new ArrayList<>();
        int pos = mulai + 4;
        while (pos + 2 <= b.length) {
            String kunci = "" + (char) b[pos] + (char) b[pos + 1];
            int[] p = {pos + 2};
            long ukuran = varint(b, p, b.length);
            if (ukuran < p[0] - pos || pos + ukuran > b.length)
                throw new IOException("Paket MPC SV8 terpotong");
            int isi = p[0], akhirPaket = pos + (int) ukuran;
            if (kunci.equals("SH")) {
                if (akhirPaket - isi < 8)
                    throw new IOException("Kepala MPC SV8 rusak");
                CRC32 crc = new CRC32();
                crc.update(b, isi + 4, akhirPaket - isi - 4);
                long tersimpan = ((long) (b[isi] & 0xFF) << 24)
                        | ((b[isi + 1] & 0xFF) << 16)
                        | ((b[isi + 2] & 0xFF) << 8)
                        | (b[isi + 3] & 0xFF);
                if (crc.getValue() != tersimpan)
                    throw new IOException("CRC kepala MPC SV8 salah");
                int[] q = {isi + 4};
                int versi = b[q[0]++] & 0xFF;
                if (versi != 8)
                    throw new IOException("Musepack versi aliran "
                            + versi + " belum bisa didekode sendiri");
                sampel = varint(b, q, akhirPaket);
                senyapAwal = varint(b, q, akhirPaket);
                if (q[0] + 2 > akhirPaket)
                    throw new IOException("Kepala MPC SV8 rusak");
                int kata = ((b[q[0]] & 0xFF) << 8) | (b[q[0] + 1] & 0xFF);
                int fsIdx = kata >> 13;
                if (fsIdx >= FS.length)
                    throw new IOException("Laju MPC SV8 tidak dikenal");
                fs = FS[fsIdx];
                bandMaks = ((kata >> 8) & 31) + 1;
                kanal = ((kata >> 4) & 15) + 1;
                midSide = ((kata >> 3) & 1) != 0;
                pangkatBlok = (kata & 7) * 2;
            } else if (kunci.equals("AP")) {
                blokAudio.add(new int[]{isi, akhirPaket});
            } else if (kunci.equals("SE")) {
                break;
            }
            pos = akhirPaket;
        }
        if (sampel < 0 || fs == 0)
            throw new IOException("Kepala SH MPC SV8 tidak ada");
        if (kanal > 2)
            throw new IOException("Musepack SV8 " + kanal
                    + " kanal belum bisa didekode sendiri "
                    + "(baru mono/stereo)");
        if (sampel > 200_000_000L || senyapAwal > sampel)
            throw new IOException("Jumlah sampel MPC SV8 tidak masuk akal");
        // Bingkai menutup sampel + tunda sintesis 481.
        long totalBingkai = (sampel + 481 + 1151) / 1152;
        double[] semua = new double[(int) totalBingkai * 1152 * 2];
        MesinDekodeMpc.Sintesis sintesis = new MesinDekodeMpc.Sintesis();
        Keadaan keadaan = new Keadaan();
        long bingkaiSelesai = 0;
        for (int[] blok : blokAudio) {
            if (bingkaiSelesai >= totalBingkai) break;
            Bit bit = new Bit(b, blok[0], blok[1]);
            long dalamBlok = Math.min(1L << pangkatBlok,
                    totalBingkai - bingkaiSelesai);
            for (long f = 0; f < dalamBlok; f++) {
                double[][][] sub = dekodeBingkai(bit, f == 0,
                        bandMaks, midSide, keadaan);
                if (kanal == 1)
                    for (int band = 0; band < 32; band++)
                        sub[1][band] = sub[0][band].clone();
                sintesis.bingkai(sub, semua);
                bingkaiSelesai++;
            }
            int sisaBit = blok[1] * 8 - bit.pos;
            if (sisaBit < 0 || sisaBit >= 8)
                throw new IOException("Blok MPC SV8 sisa " + sisaBit
                        + " bit, bukan bantalan byte");
        }
        if (bingkaiSelesai < totalBingkai)
            throw new IOException("Berkas MPC SV8 terpotong di "
                    + "bingkai " + bingkaiSelesai);
        int keluar = (int) (sampel - senyapAwal);
        float[] pcm = new float[keluar * 2];
        for (int i = 0; i < keluar * 2; i++)
            pcm[i] = MesinDekodePcm.jepit(
                    (float) semua[(int) senyapAwal * 2 + i]);
        MesinDekodePcm.Hasil h = new MesinDekodePcm.Hasil();
        h.pcm = pcm;
        h.fs = fs;
        h.kanalAsli = kanal;
        h.format = "Musepack SV8";
        return h;
    }

    private static final class Keadaan {
        int bandTerpakaiLalu;
        final int[][][] scfLalu = new int[2][32][3];
        final boolean[][] scfAbsolut = new boolean[2][32];
        long acak = 0xDEADBEEFL;
    }

    private static double[][][] dekodeBingkai(Bit bit, boolean kunci,
            int bandMaks, boolean midSide, Keadaan k)
            throws IOException {
        int terpakai;
        if (kunci) {
            // Bingkai kunci: nilai 0..bandMaks+1 (terbukti
            // fixture mpcenc; bandMaks = isian kepala + 1).
            terpakai = bit.log(bandMaks + 1);
            for (int c = 0; c < 2; c++)
                java.util.Arrays.fill(k.scfAbsolut[c], true);
        } else {
            terpakai = k.bandTerpakaiLalu + bit.huff(BANDS);
            if (terpakai > 32) terpakai -= 33;
        }
        k.bandTerpakaiLalu = terpakai;
        int[][] res = new int[32][2];
        boolean[] ms = new boolean[32];
        if (terpakai > 0) {
            for (int c = 0; c < 2; c++) {
                int v = bit.huff(RES1);
                res[terpakai - 1][c] = v > 15 ? v - 17 : v;
            }
            for (int band = terpakai - 2; band >= 0; band--)
                for (int c = 0; c < 2; c++) {
                    int v = res[band + 1][c] + bit.huff(
                            res[band + 1][c] > 2 ? RES2 : RES1);
                    res[band][c] = v > 15 ? v - 17 : v;
                }
            if (midSide) {
                int tot = 0;
                for (int band = 0; band < terpakai; band++)
                    if (res[band][0] != 0 || res[band][1] != 0) tot++;
                int cnt = bit.log(tot);
                int pola = 0;
                if (cnt != 0 && cnt != tot)
                    pola = bit.enumerasi(Math.min(cnt, tot - cnt), tot);
                if (cnt * 2 > tot) pola = ~pola;
                for (int band = terpakai - 1; band >= 0; band--)
                    if (res[band][0] != 0 || res[band][1] != 0) {
                        ms[band] = (pola & 1) != 0;
                        pola >>= 1;
                    }
            }
        }
        int[][] scfi = new int[32][2];
        for (int band = 0; band < terpakai; band++) {
            int cnt = (res[band][0] != 0 ? 1 : 0)
                    + (res[band][1] != 0 ? 1 : 0) - 1;
            if (cnt < 0) continue;
            int tmp = bit.huff(cnt == 1 ? SCFI2 : SCFI1);
            if (res[band][0] != 0) scfi[band][0] = tmp >> (2 * cnt);
            if (res[band][1] != 0) scfi[band][1] = tmp & 3;
        }
        int[][][] scf = new int[32][2][3];
        for (int band = 0; band < terpakai; band++)
            for (int c = 0; c < 2; c++) {
                if (res[band][c] == 0) continue;
                int[] nilai = new int[3];
                if (k.scfAbsolut[c][band]) {
                    nilai[0] = bit.baca(7) - 6;
                    k.scfAbsolut[c][band] = false;
                } else {
                    int tmp = bit.huff(DSCF1);
                    if (tmp == 64) tmp += bit.baca(6);
                    nilai[0] = ((k.scfLalu[c][band][2] - 25 + tmp)
                            & 127) - 6;
                }
                for (int m = 0; m < 2; m++) {
                    if (((scfi[band][c] << m) & 2) == 0) {
                        int tmp = bit.huff(DSCF23);
                        if (tmp == 31) tmp = 64 + bit.baca(6);
                        nilai[m + 1] = ((nilai[m] - 25 + tmp) & 127) - 6;
                    } else {
                        nilai[m + 1] = nilai[m];
                    }
                }
                scf[band][c] = nilai;
                k.scfLalu[c][band] = nilai;
            }
        double[][][] nilaiBand = new double[32][2][36];
        for (int band = 0; band < terpakai; band++)
            for (int c = 0; c < 2; c++) {
                int r = res[band][c];
                if (r == 0) continue;
                int[] q = new int[36];
                k.acak = sampel(bit, r, q, k.acak);
                for (int g = 0; g < 3; g++) {
                    double faktor = MesinDekodeMpc.CC[r + 1]
                            * Math.pow(0.8329806647658267,
                                    scf[band][c][g] - 1) / 32768.0;
                    for (int i = 0; i < 12; i++)
                        nilaiBand[band][c][g * 12 + i] =
                                faktor * q[g * 12 + i];
                }
            }
        double[][][] sub = new double[2][32][36];
        for (int band = 0; band < terpakai; band++)
            for (int i = 0; i < 36; i++) {
                double kiri = nilaiBand[band][0][i];
                double kanan = nilaiBand[band][1][i];
                if (ms[band]) {
                    if (res[band][0] != 0 && res[band][1] != 0) {
                        sub[0][band][i] = kiri + kanan;
                        sub[1][band][i] = kiri - kanan;
                    } else if (res[band][0] != 0) {
                        sub[0][band][i] = kiri;
                        sub[1][band][i] = kiri;
                    } else {
                        sub[0][band][i] = -kanan;
                        sub[1][band][i] = kanan;
                    }
                } else {
                    sub[0][band][i] = kiri;
                    sub[1][band][i] = kanan;
                }
            }
        return sub;
    }

    private static long sampel(Bit bit, int r, int[] q, long acak)
            throws IOException {
        if (r == -1) {
            for (int i = 0; i < 36; i++) {
                acak = acak * 6364136223846793005L
                        + 1442695040888963407L;
                q[i] = (int) ((acak >>> 33) & 0x3FC) - 510;
            }
        } else if (r == 1) {
            for (int separuh = 0; separuh < 2; separuh++) {
                int nz = bit.huff(Q1);
                int pola = 0;
                if (nz > 0 && nz < 18)
                    pola = bit.enumerasi(nz <= 9 ? nz : 18 - nz, 18);
                if (nz > 9) pola = ~pola;
                for (int i = 0; i < 18; i++) {
                    if ((pola & (1 << 17)) != 0)
                        q[separuh * 18 + i] = bit.baca(1) != 0 ? 1 : -1;
                    pola <<= 1;
                }
            }
        } else if (r == 2) {
            int ukuran = 6;
            for (int i = 0; i < 36; i += 3) {
                int s = bit.huff(Q[2][ukuran > 3 ? 1 : 0]);
                q[i] = s % 5 - 2;
                q[i + 1] = s / 5 % 5 - 2;
                q[i + 2] = s / 25 - 2;
                ukuran = ukuran / 2 + Math.abs(q[i])
                        + Math.abs(q[i + 1]) + Math.abs(q[i + 2]);
            }
        } else if (r == 3 || r == 4) {
            for (int i = 0; i < 36; i += 2) {
                int s = bit.huff(Q[r][0]) & 0xFF;
                int lo = s & 15, hi = s >> 4;
                q[i] = lo >= 8 ? lo - 16 : lo;
                q[i + 1] = hi >= 8 ? hi - 16 : hi;
            }
        } else if (r >= 5 && r <= 8) {
            int ambang = r == 5 ? 1 : r == 6 ? 3 : r == 7 ? 4 : 8;
            int ukuran = 2 * ambang;
            for (int i = 0; i < 36; i++) {
                q[i] = bit.huff(Q[r][ukuran > ambang ? 1 : 0]);
                ukuran = ukuran / 2 + Math.abs(q[i]);
            }
        } else if (r >= 9) {
            int dc = (1 << (r - 2)) - 1;
            for (int i = 0; i < 36; i++) {
                int s = bit.huff(Q9) & 0xFF;
                if (r != 9) s = (s << (r - 9)) | bit.baca(r - 9);
                q[i] = s - dc;
            }
        } else {
            throw new IOException("Resolusi MPC SV8 tidak masuk akal: " + r);
        }
        return acak;
    }
}
