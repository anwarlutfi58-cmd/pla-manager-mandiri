package com.pla.manajermandiri.mesin;

import java.util.List;

/**
 * EBCOT tier-1 JPEG2000 tulisan sendiri: dekoder MQ, konteks
 * signifikansi/tanda/perbaikan magnitudo, lintasan propagasi,
 * perbaikan, dan bersih-bersih termasuk run-length.
 */
final class MesinJpeg2000Ebcot {
    private MesinJpeg2000Ebcot() {}

    /** Satu segmen kode: data + jumlah lintasan di dalamnya. */
    static final class Segmen {
        byte[] data = new byte[0];
        int lintasan;
        int maksLintasan = 109;
    }

    private static final class Mq {
        byte[] d;
        int bp;
        long c;
        int a, ct;
        final int[] keadaan = new int[19];
        boolean mentah;
        int bitMentah, sisaMentah, byteTerakhir;

        void aturUlangKonteks() {
            java.util.Arrays.fill(keadaan, 0);
            keadaan[18] = 46 << 1;
            keadaan[17] = 3 << 1;
            keadaan[0] = 4 << 1;
        }

        void mulai(byte[] data, boolean mentah) {
            d = data;
            this.mentah = mentah;
            bp = 0;
            sisaMentah = 0;
            byteTerakhir = 0;
            if (mentah) return;
            c = (d.length == 0 ? 0xFF : d[0] & 0xFF) << 16;
            byteMasuk();
            c <<= 7;
            ct -= 7;
            a = 0x8000;
        }

        private int bytePada(int i) {
            return i < d.length ? d[i] & 0xFF : 0xFF;
        }

        private void byteMasuk() {
            int berikut = bytePada(bp + 1);
            if (bytePada(bp) == 0xFF) {
                if (berikut > 0x8F) {
                    c += 0xFF00;
                    ct = 8;
                } else {
                    bp++;
                    c += berikut << 9;
                    ct = 7;
                }
            } else {
                bp++;
                c += berikut << 8;
                ct = 8;
            }
        }

        private void renorm() {
            do {
                if (ct == 0) byteMasuk();
                a <<= 1;
                c <<= 1;
                ct--;
            } while (a < 0x8000);
        }

        int dekode(int konteks) {
            if (mentah) return dekodeMentah();
            int st = keadaan[konteks];
            int qe = MesinJpeg2000Tabel.QE[st];
            int mps = MesinJpeg2000Tabel.MPS[st];
            int hasil;
            a -= qe;
            if ((c >> 16) < qe) {
                if (a < qe) {
                    a = qe;
                    hasil = mps;
                    keadaan[konteks] =
                            MesinJpeg2000Tabel.NMPS[st] & 0xFF;
                } else {
                    a = qe;
                    hasil = mps ^ 1;
                    keadaan[konteks] =
                            MesinJpeg2000Tabel.NLPS[st] & 0xFF;
                }
                renorm();
            } else {
                c -= (long) qe << 16;
                if ((a & 0x8000) == 0) {
                    if (a < qe) {
                        hasil = mps ^ 1;
                        keadaan[konteks] =
                                MesinJpeg2000Tabel.NLPS[st] & 0xFF;
                    } else {
                        hasil = mps;
                        keadaan[konteks] =
                                MesinJpeg2000Tabel.NMPS[st] & 0xFF;
                    }
                    renorm();
                } else {
                    hasil = mps;
                }
            }
            return hasil;
        }

        int dekodeMentah() {
            if (sisaMentah == 0) {
                if (byteTerakhir == 0xFF) {
                    int b = bytePada(bp);
                    if (b > 0x8F) {
                        bitMentah = 0xFF;
                        sisaMentah = 8;
                    } else {
                        bitMentah = b;
                        bp++;
                        sisaMentah = 7;
                    }
                } else {
                    bitMentah = bytePada(bp);
                    bp++;
                    sisaMentah = 8;
                }
                byteTerakhir = bitMentah;
            }
            sisaMentah--;
            return (bitMentah >> sisaMentah) & 1;
        }
    }

    private int w, h, orientasi, gaya;
    private int[] mag;
    private boolean[] tanda, sig, diperbaiki, dikunjungi;
    private Mq mq;

    /**
     * Dekode satu blok kode. Hasil: magnitudo bertanda dalam
     * satuan bitplane (koefisien = hasil * langkah kuantisasi),
     * sudah termasuk titik tengah bila lintasan terpotong.
     */
    static int[] dekode(int w, int h, int orientasi, int gaya,
            int bitplaneMaks, int bitplaneNol,
            List<Segmen> segmen) {
        MesinJpeg2000Ebcot e = new MesinJpeg2000Ebcot();
        e.w = w;
        e.h = h;
        e.orientasi = orientasi;
        e.gaya = gaya;
        int n = Math.max(0, w * h);
        e.mag = new int[n];
        e.tanda = new boolean[n];
        e.sig = new boolean[n];
        e.diperbaiki = new boolean[n];
        e.dikunjungi = new boolean[n];
        e.mq = new Mq();
        e.mq.aturUlangKonteks();
        int bpAwal = bitplaneMaks - 1 - bitplaneNol;
        int bp = bpAwal;
        int jenis = 2; // 0 propagasi, 1 perbaikan, 2 bersih
        int nomorLintasan = 0;
        int bpTerakhir = bpAwal + 1;
        for (Segmen s : segmen) {
            boolean mentah = (gaya & 0x01) != 0
                    && nomorLintasan >= 10 && jenis != 2;
            e.mq.mulai(s.data, mentah);
            for (int i = 0; i < s.lintasan && bp >= 0; i++) {
                if (jenis == 0) e.propasi(bp);
                else if (jenis == 1) e.perbaikan(bp);
                else e.bersih(bp);
                bpTerakhir = bp;
                nomorLintasan++;
                if ((gaya & 0x02) != 0) e.mq.aturUlangKonteks();
                jenis++;
                if (jenis == 3) {
                    jenis = 0;
                    bp--;
                }
            }
        }
        int[] hasil = new int[n];
        int tengah = bpTerakhir > 0 ? 1 << (bpTerakhir - 1) : 0;
        for (int i = 0; i < n; i++) {
            if (!e.sig[i]) continue;
            int v = e.mag[i] + tengah;
            hasil[i] = e.tanda[i] ? -v : v;
        }
        return hasil;
    }

    private boolean sigPada(int x, int y) {
        if (x < 0 || y < 0 || x >= w || y >= h) return false;
        // Konteks kausal vertikal: tetangga di bawah batas
        // stripe tidak dihitung (kecuali baris terakhir stripe).
        return sig[y * w + x];
    }

    private int indeksTetangga(int x, int y) {
        int idx = 0;
        if (sigPada(x - 1, y - 1)) idx |= 1;
        if (sigPada(x, y - 1)) idx |= 2;
        if (sigPada(x + 1, y - 1)) idx |= 4;
        if (sigPada(x - 1, y)) idx |= 8;
        if (sigPada(x + 1, y)) idx |= 32;
        boolean bawah = (gaya & 0x08) == 0 || (y % 4) != 3;
        if (bawah) {
            if (sigPada(x - 1, y + 1)) idx |= 64;
            if (sigPada(x, y + 1)) idx |= 128;
            if (sigPada(x + 1, y + 1)) idx |= 256;
        }
        return idx;
    }

    private void jadiSig(int x, int y, int bp) {
        int i = y * w + x;
        sig[i] = true;
        mag[i] |= 1 << bp;
        int lu = 0;
        if (sigPada(x - 1, y)) {
            lu |= 8;
            if (tanda[y * w + x - 1]) lu |= 1;
        }
        if (sigPada(x + 1, y)) {
            lu |= 32;
            if (tanda[y * w + x + 1]) lu |= 4;
        }
        if (sigPada(x, y - 1)) {
            lu |= 2;
            if (tanda[(y - 1) * w + x]) lu |= 16;
        }
        boolean bawah = (gaya & 0x08) == 0 || (y % 4) != 3;
        if (bawah && sigPada(x, y + 1)) {
            lu |= 128;
            if (tanda[(y + 1) * w + x]) lu |= 64;
        }
        int konteks = MesinJpeg2000Tabel.KONTEKS_TANDA[lu] & 0xFF;
        int bit = mq.dekode(konteks);
        tanda[i] = (bit ^ (MesinJpeg2000Tabel
                .TANDA_PREDIKSI[lu] & 0xFF)) != 0;
    }

    private void propasi(int bp) {
        java.util.Arrays.fill(dikunjungi, false);
        for (int y0 = 0; y0 < h; y0 += 4)
            for (int x = 0; x < w; x++)
                for (int y = y0; y < Math.min(y0 + 4, h); y++) {
                    int i = y * w + x;
                    if (sig[i]) continue;
                    int idx = indeksTetangga(x, y);
                    if (idx == 0) continue;
                    dikunjungi[i] = true;
                    int konteks = MesinJpeg2000Tabel.KONTEKS_SIG[
                            orientasi * 512 + idx] & 0xFF;
                    if (mq.dekode(konteks) != 0) jadiSig(x, y, bp);
                }
    }

    private void perbaikan(int bp) {
        for (int y0 = 0; y0 < h; y0 += 4)
            for (int x = 0; x < w; x++)
                for (int y = y0; y < Math.min(y0 + 4, h); y++) {
                    int i = y * w + x;
                    if (!sig[i] || (mag[i] & (1 << bp)) != 0
                            && bp == 30) continue;
                    // Hanya yang sudah signifikan sebelum bitplane ini.
                    if ((mag[i] >> (bp + 1)) == 0) continue;
                    int konteks = diperbaiki[i] ? 16
                            : indeksTetangga(x, y) != 0 ? 15 : 14;
                    if (mq.dekode(konteks) != 0) mag[i] |= 1 << bp;
                    diperbaiki[i] = true;
                }
    }

    private void bersih(int bp) {
        for (int y0 = 0; y0 < h; y0 += 4)
            for (int x = 0; x < w; x++) {
                int y = y0;
                // Run-length: 4 sebaris stripe belum sig, tanpa
                // tetangga signifikan.
                if (y0 + 4 <= h) {
                    boolean bisa = true;
                    for (int k = 0; k < 4; k++) {
                        int i = (y0 + k) * w + x;
                        if (sig[i] || dikunjungi[i]
                                || indeksTetangga(x, y0 + k) != 0) {
                            bisa = false;
                            break;
                        }
                    }
                    if (bisa) {
                        if (mq.dekode(17) == 0) {
                            y = y0 + 4;
                        } else {
                            int posisi = (mq.dekode(18) << 1)
                                    | mq.dekode(18);
                            jadiSig(x, y0 + posisi, bp);
                            y = y0 + posisi + 1;
                        }
                    }
                }
                for (; y < Math.min(y0 + 4, h); y++) {
                    int i = y * w + x;
                    if (sig[i] || dikunjungi[i]) continue;
                    int idx = indeksTetangga(x, y);
                    int konteks = MesinJpeg2000Tabel.KONTEKS_SIG[
                            orientasi * 512 + idx] & 0xFF;
                    if (mq.dekode(konteks) != 0) jadiSig(x, y, bp);
                }
            }
        if ((gaya & 0x20) != 0) {
            // Simbol segmentasi 1010 konteks seragam.
            for (int i = 0; i < 4; i++) mq.dekode(18);
        }
    }
}
