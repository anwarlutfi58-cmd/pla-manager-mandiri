package com.pla.manajermandiri.mesin;

import java.util.HashMap;
import java.util.Map;

/**
 * Dekoder CCITT faks tulisan sendiri untuk TIFF kompresi 2
 * (Modified Huffman 1D), 3 (T.4 Group 3, 1D/2D MR), dan 4
 * (T.6 Group 4 MMR). Hasil: boolean per piksel, true = hitam.
 * Mode tak-terkompresi T.4 (bit opsi 1) ditolak jujur.
 */
final class MesinCcitt {
    private MesinCcitt() {}

    private static final Map<String, Integer> PETA_PUTIH = buatPeta(true);
    private static final Map<String, Integer> PETA_HITAM = buatPeta(false);

    private static Map<String, Integer> buatPeta(boolean putih) {
        Map<String, Integer> peta = new HashMap<>();
        String[] term = putih ? TabelCcitt.PUTIH : TabelCcitt.HITAM;
        String[] makeup = putih ? TabelCcitt.MAKEUP_PUTIH
                : TabelCcitt.MAKEUP_HITAM;
        for (int i = 0; i < term.length; i++) peta.put(term[i], i);
        for (int i = 0; i < makeup.length; i++)
            peta.put(makeup[i], -(64 + i * 64));
        for (int i = 0; i < TabelCcitt.COMMON.length; i++)
            peta.put(TabelCcitt.COMMON[i], -(1792 + i * 64));
        return peta;
    }

    private static final class Pembaca {
        final byte[] d;
        final boolean lsbDulu;
        int posisiBit;
        Pembaca(byte[] d, boolean lsbDulu) {
            this.d = d; this.lsbDulu = lsbDulu;
        }
        int bit() {
            int byteIdx = posisiBit / 8;
            if (byteIdx >= d.length) return -1;
            int dalam = posisiBit % 8;
            posisiBit++;
            int geser = lsbDulu ? dalam : 7 - dalam;
            return (d[byteIdx] >> geser) & 1;
        }
        int intip(int n) {
            int simpan = posisiBit, v = 0;
            for (int i = 0; i < n; i++) {
                int b = bit();
                if (b < 0) { posisiBit = simpan; return -1; }
                v = (v << 1) | b;
            }
            posisiBit = simpan;
            return v;
        }
    }

    /**
     * Dekode satu strip/ubin. kompresi 2/3/4, opsi = T4Options/
     * T6Options, lebar/tinggi bidang ini.
     */
    static boolean[] dekode(byte[] data, int kompresi, int opsi,
            boolean lsbDulu, int lebar, int tinggi) throws Exception {
        if (kompresi == 3 && (opsi & 2) != 0)
            throw new Exception("CCITT T.4 tak-terkompresi "
                    + "belum didukung mesin sendiri");
        Pembaca baca = new Pembaca(data, lsbDulu);
        // Kompresi 2 (MH): tiap baris mulai sejajar byte.
        boolean[] hasil = new boolean[lebar * tinggi];
        boolean[] barisAcuan = new boolean[lebar]; // putih semua
        for (int y = 0; y < tinggi; y++) {
            boolean duaDimensi;
            if (kompresi == 4) duaDimensi = true;
            else if (kompresi == 3 && (opsi & 1) != 0) {
                // EOL + bit penanda: 1 = baris 1D berikut, 0 = 2D.
                lewatiEol(baca);
                int penanda = baca.bit();
                duaDimensi = penanda == 0;
                if (penanda < 0) break;
            } else {
                if (kompresi == 3) lewatiEol(baca);
                duaDimensi = false;
            }
            if (kompresi == 2)
                baca.posisiBit = (baca.posisiBit + 7) / 8 * 8;
            boolean[] baris = duaDimensi
                    ? dekodeBaris2d(baca, barisAcuan, lebar)
                    : dekodeBaris1d(baca, lebar);
            System.arraycopy(baris, 0, hasil, y * lebar, lebar);
            barisAcuan = baris;
        }
        return hasil;
    }

    private static void lewatiEol(Pembaca baca) {
        // EOL = 000000000001, mungkin didahului bit pengisi nol.
        int nol = 0;
        while (true) {
            int b = baca.bit();
            if (b < 0) return;
            if (b == 0) nol++;
            else if (nol >= 11) return;
            else nol = 0;
        }
    }

    private static int bacaRun(Pembaca baca, boolean putih)
            throws Exception {
        Map<String, Integer> peta = putih ? PETA_PUTIH : PETA_HITAM;
        int total = 0;
        while (true) {
            StringBuilder kode = new StringBuilder();
            Integer nilai = null;
            for (int panjang = 1; panjang <= 13; panjang++) {
                int b = baca.bit();
                if (b < 0) throw new Exception("data CCITT terpotong");
                kode.append(b == 1 ? '1' : '0');
                nilai = peta.get(kode.toString());
                if (nilai != null) break;
            }
            if (nilai == null)
                throw new Exception("kode run CCITT tidak dikenal");
            if (nilai >= 0) return total + nilai;
            total += -nilai; // makeup/common, lanjut terminating
        }
    }

    private static boolean[] dekodeBaris1d(Pembaca baca, int lebar)
            throws Exception {
        boolean[] baris = new boolean[lebar];
        int x = 0;
        boolean hitam = false; // run pertama putih
        while (x < lebar) {
            int run = bacaRun(baca, !hitam);
            for (int i = 0; i < run && x < lebar; i++, x++)
                baris[x] = hitam;
            hitam = !hitam;
            if (run == 0 && x == 0) {
                // Run putih 0 sah; run 0 berikutnya berarti baris
                // mulai hitam, tetap lanjut.
            }
        }
        return baris;
    }

    private static boolean[] dekodeBaris2d(Pembaca baca,
            boolean[] acuan, int lebar) throws Exception {
        // Koordinat T.6: a0 = elemen perubahan terakhir di baris
        // ini (awal run berjalan), mulai -1 (run putih khayalan).
        // b1 = elemen perubahan pertama di baris acuan di kanan
        // a0 yang warnanya berlawanan dengan run berjalan.
        boolean[] baris = new boolean[lebar];
        int a0 = -1;
        boolean hitam = false;
        while (a0 < lebar) {
            int b1 = cariB1(acuan, a0, hitam);
            int b2 = b1 >= lebar ? lebar : cariPerubahan(acuan, b1);
            String kode = bacaKode2d(baca);
            switch (kode) {
                case "pass": {
                    isi(baris, Math.max(a0, 0), Math.min(b2, lebar),
                            hitam);
                    a0 = b2;
                    break;
                }
                case "horizontal": {
                    int run1 = bacaRun(baca, !hitam);
                    int run2 = bacaRun(baca, hitam);
                    int mulai = Math.max(a0, 0);
                    isi(baris, mulai, Math.min(mulai + run1, lebar),
                            hitam);
                    isi(baris, mulai + run1,
                            Math.min(mulai + run1 + run2, lebar), !hitam);
                    a0 = mulai + run1 + run2;
                    break;
                }
                default: { // vertikal -3..+3
                    int geser = Integer.parseInt(kode);
                    int a1 = Math.max(0, Math.min(b1 + geser, lebar));
                    isi(baris, Math.max(a0, 0), a1, hitam);
                    a0 = a1;
                    hitam = !hitam;
                    break;
                }
            }
            if (a0 >= lebar) break;
        }
        return baris;
    }

    private static void isi(boolean[] baris, int dari, int sampai,
            boolean hitam) {
        for (int x = Math.max(0, dari); x < Math.min(sampai, baris.length);
                x++)
            baris[x] = hitam;
    }

    private static int cariPerubahan(boolean[] acuan, int dari) {
        if (dari >= acuan.length) return acuan.length;
        boolean warna = acuan[dari];
        int i = dari;
        while (i < acuan.length && acuan[i] == warna) i++;
        return i;
    }

    private static int cariB1(boolean[] acuan, int a0, boolean hitam) {
        // Elemen perubahan di acuan: posisi pertama > a0 yang
        // warnanya berlawanan dengan warna berjalan, dan piksel
        // sebelumnya (bila ada) berwarna sama dengan berjalan.
        int i = Math.max(0, a0 + 1);
        while (i < acuan.length) {
            if (acuan[i] != hitam && (i == 0 || acuan[i - 1] == hitam))
                return i;
            i++;
        }
        return acuan.length;
    }

    private static String bacaKode2d(Pembaca baca) throws Exception {
        // pass=0001 horizontal=001 V0=1 VR1=011 VR2=000011
        // VR3=0000011 VL1=010 VL2=000010 VL3=0000010
        int b = baca.bit();
        if (b < 0) throw new Exception("data CCITT 2D terpotong");
        if (b == 1) return "0";
        int b2 = baca.bit();
        if (b2 == 1) {
            int b3 = baca.bit();
            return b3 == 1 ? "1" : "-1";
        }
        int b3 = baca.bit();
        if (b3 == 1) return "horizontal";
        int b4 = baca.bit();
        if (b4 == 1) return "pass";
        int b5 = baca.bit();
        if (b5 == 1) {
            int b6 = baca.bit();
            return b6 == 1 ? "2" : "-2";
        }
        int b6 = baca.bit();
        if (b6 == 1) {
            int b7 = baca.bit();
            return b7 == 1 ? "3" : "-3";
        }
        throw new Exception("kode CCITT 2D tidak dikenal "
                + "(mungkin EOFB/ekstensi)");
    }
}
