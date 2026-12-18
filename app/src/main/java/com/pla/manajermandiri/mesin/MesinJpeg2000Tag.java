package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.List;

/** Pohon tag dan pembaca bit kepala paket JPEG2000. */
final class MesinJpeg2000Tag {
    private MesinJpeg2000Tag() {}

    static final class PohonTag {
        private final int w, h;
        private final int[] nilai;
        private final boolean[] diketahui;
        private final int[] tingkatW;
        private final int tingkat;

        PohonTag(int w, int h) {
            this.w = Math.max(1, w);
            this.h = Math.max(1, h);
            List<Integer> lebar = new ArrayList<>();
            int cw = this.w, ch = this.h;
            while (true) {
                lebar.add(cw);
                if (cw == 1 && ch == 1) break;
                cw = (cw + 1) / 2;
                ch = (ch + 1) / 2;
            }
            tingkat = lebar.size();
            tingkatW = new int[tingkat];
            int total = 0;
            // Tingkat 0 = daun, terakhir = akar.
            int[] tinggi = new int[tingkat];
            cw = this.w;
            ch = this.h;
            for (int i = 0; i < tingkat; i++) {
                tingkatW[i] = cw;
                tinggi[i] = ch;
                total += cw * ch;
                cw = (cw + 1) / 2;
                ch = (ch + 1) / 2;
            }
            nilai = new int[total];
            diketahui = new boolean[total];
            this.tinggiTingkat = tinggi;
        }

        private final int[] tinggiTingkat;

        private int offset(int t) {
            int o = 0;
            for (int i = 0; i < t; i++)
                o += tingkatW[i] * tinggiTingkat[i];
            return o;
        }

        int dekode(Bio bio, int x, int y, int ambang) {
            int[] jalurX = new int[tingkat];
            int[] jalurY = new int[tingkat];
            int cx = x, cy = y;
            for (int t = 0; t < tingkat; t++) {
                jalurX[t] = cx;
                jalurY[t] = cy;
                cx /= 2;
                cy /= 2;
            }
            int bawah = 0;
            for (int t = tingkat - 1; t >= 0; t--) {
                int idx = offset(t) + jalurY[t] * tingkatW[t]
                        + jalurX[t];
                if (nilai[idx] < bawah) nilai[idx] = bawah;
                while (!diketahui[idx] && nilai[idx] < ambang) {
                    if (bio.bit() != 0) diketahui[idx] = true;
                    else nilai[idx]++;
                }
                bawah = nilai[idx];
                if (nilai[idx] >= ambang) return nilai[idx];
            }
            return nilai[offset(0) + y * tingkatW[0] + x];
        }
    }

    static final class Bio {
        final byte[] d;
        int pos;
        private int sisa, kini, sebelum;

        Bio(byte[] d, int pos) {
            this.d = d;
            this.pos = pos;
        }

        int bit() {
            if (sisa == 0) {
                kini = pos < d.length ? d[pos] & 0xFF : 0xFF;
                pos++;
                sisa = sebelum == 0xFF ? 7 : 8;
                sebelum = kini;
            }
            sisa--;
            return (kini >> sisa) & 1;
        }

        int baca(int n) {
            int v = 0;
            for (int i = 0; i < n; i++) v = (v << 1) | bit();
            return v;
        }

        void sejajar() {
            sisa = 0;
            if (sebelum == 0xFF) pos++;
            sebelum = 0;
        }
    }

}
