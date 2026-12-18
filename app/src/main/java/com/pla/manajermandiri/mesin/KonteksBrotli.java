package com.pla.manajermandiri.mesin;

import java.io.IOException;

/** Mode konteks, ID konteks, dan peta konteks (RFC 7932 pasal 7). */
final class KonteksBrotli {
    private KonteksBrotli() {
    }

    /** ID konteks literal dari dua byte terakhir p1 (terbaru) dan p2. */
    static int idLiteral(int mode, int p1, int p2) {
        switch (mode) {
            case 0: // LSB6
                return p1 & 0x3F;
            case 1: // MSB6
                return p1 >> 2;
            case 2: // UTF8
                return TabelKonteksBrotli.LUT0[p1]
                        | TabelKonteksBrotli.LUT1[p2];
            default: // Signed
                return (TabelKonteksBrotli.LUT2[p1] << 3)
                        | TabelKonteksBrotli.LUT2[p2];
        }
    }

    /** ID konteks jarak dari panjang salin. */
    static int idJarak(int panjangSalin) {
        if (panjangSalin <= 2) return 0;
        if (panjangSalin == 3) return 1;
        if (panjangSalin == 4) return 2;
        return 3;
    }

    /**
     * Baca peta konteks sebesar ukuran entri dengan NTREES pohon.
     * Mencakup RLEMAX (pengulangan nol) dan IMTF (inverse
     * move-to-front).
     */
    static int[] bacaPeta(PembacaBitBrotli pb, int ukuran, int ntrees)
            throws IOException {
        int rlemax;
        if (pb.baca1() == 0) {
            rlemax = 0;
        } else {
            rlemax = pb.baca(4) + 1;
        }
        KodeAwalanBrotli kode = KodeAwalanBrotli.baca(pb, ntrees + rlemax);
        int[] peta = new int[ukuran];
        int terisi = 0;
        while (terisi < ukuran) {
            int simbol = kode.dekode(pb);
            if (simbol == 0) {
                peta[terisi++] = 0;
            } else if (simbol <= rlemax) {
                int ulang = (1 << simbol) + pb.baca(simbol);
                if (terisi + ulang > ukuran)
                    throw new IOException("Peta konteks Brotli berlebih.");
                terisi += ulang; // entri sudah nol
            } else {
                int nilai = simbol - rlemax;
                if (nilai >= ntrees)
                    throw new IOException("Nilai peta konteks Brotli tidak sah.");
                peta[terisi++] = nilai;
            }
        }
        if (pb.baca1() != 0) { // IMTF
            int[] mtf = new int[256];
            for (int i = 0; i < 256; i++) mtf[i] = i;
            for (int i = 0; i < ukuran; i++) {
                int indeks = peta[i];
                int nilai = mtf[indeks];
                peta[i] = nilai;
                for (int j = indeks; j > 0; j--) mtf[j] = mtf[j - 1];
                mtf[0] = nilai;
            }
            for (int nilai : peta)
                if (nilai >= ntrees)
                    throw new IOException("Hasil IMTF Brotli tidak sah.");
        }
        return peta;
    }
}
