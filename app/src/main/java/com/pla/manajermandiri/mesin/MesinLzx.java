package com.pla.manajermandiri.mesin;

/**
 * Dekoder LZX tulisan sendiri untuk isi CHM terkompresi MSCompressed.
 * Blok verbatim, aligned-offset, dan tak terkompresi; pohon Huffman
 * utama/panjang/aligned, offset berulang, dan reset berkala.
 * Aliran bit berupa kata 16-bit little-endian, bit dibaca MSB dulu.
 */
final class MesinLzx {
    private MesinLzx() {}

    private static final int[] BIT_EKSTRA = {
            0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7,
            8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13, 14, 14,
            15, 15, 16, 16, 17, 17, 17, 17, 17, 17};
    private static final int[] DASAR_POSISI = {
            0, 1, 2, 3, 4, 6, 8, 12, 16, 24, 32, 48, 64, 96, 128, 192,
            256, 384, 512, 768, 1024, 1536, 2048, 3072, 4096, 6144,
            8192, 12288, 16384, 24576, 32768, 49152, 65536, 98304,
            131072, 196608, 262144, 393216, 524288, 786432, 1048576,
            1572864};

    /** Pembaca bit kata 16-bit little-endian. */
    private static final class Bit {
        private final byte[] data;
        private int pos, kata, sisaBit;

        Bit(byte[] data) { this.data = data; }

        int baca(int jumlah) {
            int hasil = 0;
            while (jumlah > 0) {
                if (sisaBit == 0) {
                    int lo = pos < data.length ? data[pos++] & 0xFF : 0;
                    int hi = pos < data.length ? data[pos++] & 0xFF : 0;
                    kata = lo | (hi << 8);
                    sisaBit = 16;
                }
                int ambil = Math.min(jumlah, sisaBit);
                hasil = (hasil << ambil)
                        | ((kata >> (sisaBit - ambil)) & ((1 << ambil) - 1));
                sisaBit -= ambil;
                jumlah -= ambil;
            }
            return hasil;
        }

        /** Luruskan ke batas kata 16-bit berikutnya. */
        void luruskan() { sisaBit = 0; }

        /** Lompat ke offset byte tertentu (awal interval reset CHM). */
        void lompat(int offset) { pos = offset; sisaBit = 0; }

        int bacaByteMentah() {
            return pos < data.length ? data[pos++] & 0xFF : 0;
        }
    }

    /** Pohon Huffman kanonis dari panjang kode. */
    private static final class Pohon {
        private final int[] hitung = new int[17];
        private final int[] simbol;
        private final int maksBit;

        Pohon(int[] panjang) {
            int maks = 0;
            for (int p : panjang) {
                if (p > 0) {
                    if (p > 16) p = 16;
                    hitung[p]++;
                    if (p > maks) maks = p;
                }
            }
            maksBit = maks;
            int[] geser = new int[17];
            for (int i = 1; i < 17; i++)
                geser[i + 1 > 16 ? 16 : i + 1] =
                        (geser[i] + hitung[i]) << 1;
            // Susun simbol menurut panjang lalu nomor simbol.
            int total = 0;
            for (int c : hitung) total += c;
            simbol = new int[total];
            int[] posisi = new int[17];
            int jalan = 0;
            for (int i = 1; i <= 16; i++) {
                posisi[i] = jalan;
                jalan += hitung[i];
            }
            for (int s = 0; s < panjang.length; s++) {
                int p = Math.min(panjang[s], 16);
                if (p > 0) simbol[posisi[p]++] = s;
            }
        }

        int dekode(Bit bit) throws Exception {
            if (maksBit == 0) throw new Exception("pohon Huffman LZX kosong");
            int kode = 0, pertama = 0, indeks = 0;
            for (int len = 1; len <= maksBit; len++) {
                kode = (kode << 1) | bit.baca(1);
                int jumlah = hitung[len];
                if (kode - pertama < jumlah)
                    return simbol[indeks + (kode - pertama)];
                indeks += jumlah;
                pertama = (pertama + jumlah) << 1;
            }
            throw new Exception("kode Huffman LZX tidak sah");
        }
    }

    /**
     * Dekompresi aliran LZX.
     *
     * @param bitJendela 15..21 (ukuran jendela 2^bitJendela)
     * @param intervalReset byte hasil per reset, 0 bila tanpa reset
     * @param ukuranHasil ukuran hasil akhir yang diharapkan
     */
    static byte[] dekompresi(byte[] data, int bitJendela, int intervalReset,
                             int ukuranHasil) throws Exception {
        return dekompresi(data, bitJendela, intervalReset, ukuranHasil,
                null);
    }

    /**
     * Seperti di atas, dengan offset terkompresi tiap interval reset
     * (ResetTable CHM). Tiap interval reset adalah aliran LZX
     * tersendiri: mulai di offsetnya, bit E8 dibaca lagi, pohon dan
     * offset berulang direset. Tanpa tabel, aliran dibaca menerus.
     */
    static byte[] dekompresi(byte[] data, int bitJendela, int intervalReset,
                             int ukuranHasil, long[] offsetReset)
            throws Exception {
        if (bitJendela < 15 || bitJendela > 21)
            throw new Exception("ukuran jendela LZX tidak dikenal: "
                    + bitJendela);
        int slotPosisi = 30 + (bitJendela - 15) * 2;
        int simbolUtama = 256 + slotPosisi * 8;
        byte[] hasil = new byte[ukuranHasil];
        Bit bit = new Bit(data);
        int[] panjangUtama = new int[simbolUtama];
        int[] panjangPanjang = new int[249];
        int[] ulang = {1, 1, 1};
        int keluar = 0;
        // Bit pertama aliran: translasi E8 aktif atau tidak. Bila
        // aktif, dua bidang 16-bit berikutnya ukuran berkas E8.
        // Segmen E8 dicatat per interval reset: [mulai, ukuranE8].
        java.util.List<long[]> segmenE8 = new java.util.ArrayList<>();
        long ukuranE8 = bacaKepalaE8(bit);
        if (ukuranE8 > 0) segmenE8.add(new long[]{0, ukuranE8});
        int resetBerikut = intervalReset > 0 ? intervalReset : Integer.MAX_VALUE;
        while (keluar < ukuranHasil) {
            if (keluar >= resetBerikut) {
                java.util.Arrays.fill(panjangUtama, 0);
                java.util.Arrays.fill(panjangPanjang, 0);
                ulang = new int[]{1, 1, 1};
                bit.luruskan();
                int indeksReset = keluar / intervalReset;
                if (offsetReset != null
                        && indeksReset < offsetReset.length
                        && offsetReset[indeksReset] >= 0
                        && offsetReset[indeksReset] < data.length) {
                    bit.lompat((int) offsetReset[indeksReset]);
                    ukuranE8 = bacaKepalaE8(bit);
                    if (ukuranE8 > 0)
                        segmenE8.add(new long[]{keluar, ukuranE8});
                }
                resetBerikut += intervalReset;
            }
            int jenis = bit.baca(3);
            int ukuranBlok = bit.baca(24);
            if (ukuranBlok == 0)
                throw new Exception("ukuran blok LZX tidak masuk akal");
            // Blok terakhir boleh mengaku 32 KiB walau hasil lebih kecil.
            int akhirBlok = Math.min(ukuranHasil, keluar + ukuranBlok);
            if (jenis == 3) {
                bit.luruskan();
                for (int i = 0; i < 3; i++) {
                    int v = 0;
                    for (int j = 0; j < 4; j++)
                        v |= bit.bacaByteMentah() << (8 * j);
                    ulang[i] = v;
                }
                while (keluar < akhirBlok)
                    hasil[keluar++] = (byte) bit.bacaByteMentah();
                continue;
            }
            if (jenis != 1 && jenis != 2)
                throw new Exception("jenis blok LZX tidak dikenal: " + jenis);
            Pohon pohonSejajar = null;
            if (jenis == 2) {
                int[] panjangSejajar = new int[8];
                for (int i = 0; i < 8; i++) panjangSejajar[i] = bit.baca(3);
                pohonSejajar = new Pohon(panjangSejajar);
            }
            bacaPanjang(bit, panjangUtama, 0, 256);
            bacaPanjang(bit, panjangUtama, 256, simbolUtama);
            bacaPanjang(bit, panjangPanjang, 0, 249);
            Pohon pohonUtama = new Pohon(panjangUtama);
            Pohon pohonPanjang = new Pohon(panjangPanjang);
            while (keluar < akhirBlok) {
                int simbol = pohonUtama.dekode(bit);
                if (simbol < 256) {
                    hasil[keluar++] = (byte) simbol;
                    continue;
                }
                int slot = (simbol - 256) / 8;
                int kepalaPanjang = (simbol - 256) % 8;
                int panjang = kepalaPanjang + 2;
                if (kepalaPanjang == 7)
                    panjang += pohonPanjang.dekode(bit);
                int offset;
                if (slot < 3) {
                    offset = ulang[slot];
                    if (slot == 1) {
                        ulang[1] = ulang[0];
                        ulang[0] = offset;
                    } else if (slot == 2) {
                        ulang[2] = ulang[0];
                        ulang[0] = offset;
                    }
                } else {
                    int ekstra = BIT_EKSTRA[slot];
                    int nilaiEkstra;
                    if (jenis == 2 && ekstra >= 3) {
                        nilaiEkstra = (bit.baca(ekstra - 3) << 3)
                                | pohonSejajar.dekode(bit);
                    } else {
                        nilaiEkstra = ekstra == 0 ? 0 : bit.baca(ekstra);
                    }
                    offset = DASAR_POSISI[slot] + nilaiEkstra - 2;
                    ulang[2] = ulang[1];
                    ulang[1] = ulang[0];
                    ulang[0] = offset;
                }
                if (offset <= 0 || offset > keluar)
                    throw new Exception("offset salin LZX di luar jendela");
                for (int i = 0; i < panjang && keluar < akhirBlok; i++) {
                    hasil[keluar] = hasil[keluar - offset];
                    keluar++;
                }
            }
        }
        for (int i = 0; i < segmenE8.size(); i++) {
            int mulai = (int) segmenE8.get(i)[0];
            int akhir = i + 1 < segmenE8.size()
                    ? (int) segmenE8.get(i + 1)[0] : hasil.length;
            // Bila interval berikutnya tanpa E8, segmen berhenti di
            // batas reset berikutnya.
            if (intervalReset > 0)
                akhir = Math.min(akhir, mulai + intervalReset);
            balikE8(hasil, mulai, akhir, segmenE8.get(i)[1]);
        }
        return hasil;
    }

    /** Kepala E8: 1 bit aktif, lalu ukuran berkas 32 bit bila aktif. */
    private static long bacaKepalaE8(Bit bit) {
        if (bit.baca(1) == 0) return 0;
        return ((long) bit.baca(16) << 16) | bit.baca(16);
    }

    /**
     * Balik translasi E8 (panggilan x86) sesudah dekompresi, pada
     * segmen [mulai, akhir); posisi dihitung dari awal segmen.
     */
    private static void balikE8(byte[] hasil, int mulai, int akhir,
                                long ukuranE8) {
        int batas = (int) Math.min(akhir, mulai + ukuranE8);
        for (int i = mulai; i + 5 <= batas; i++) {
            if ((hasil[i] & 0xFF) != 0xE8) continue;
            int relatif = i - mulai;
            int nilai = MesinDokumenUtil.le32(hasil, i + 1);
            if (nilai >= -relatif && nilai < ukuranE8) {
                int geser = nilai >= 0 ? nilai - relatif
                        : (int) (nilai + ukuranE8);
                for (int j = 0; j < 4; j++)
                    hasil[i + 1 + j] = (byte) (geser >> (8 * j));
            }
            i += 4;
        }
    }

    /** Baca panjang kode satu bagian lewat pohon awal (pretree). */
    private static void bacaPanjang(Bit bit, int[] panjang, int dari,
                                    int sampai) throws Exception {
        int[] panjangAwal = new int[20];
        for (int i = 0; i < 20; i++) panjangAwal[i] = bit.baca(4);
        Pohon pohonAwal = new Pohon(panjangAwal);
        int i = dari;
        while (i < sampai) {
            int simbol = pohonAwal.dekode(bit);
            if (simbol <= 16) {
                panjang[i] = ((panjang[i] - simbol) % 17 + 17) % 17;
                i++;
            } else if (simbol == 17) {
                int jumlah = 4 + bit.baca(4);
                for (int j = 0; j < jumlah && i < sampai; j++)
                    panjang[i++] = 0;
            } else if (simbol == 18) {
                int jumlah = 20 + bit.baca(5);
                for (int j = 0; j < jumlah && i < sampai; j++)
                    panjang[i++] = 0;
            } else if (simbol == 19) {
                int jumlah = 4 + bit.baca(1);
                int delta = pohonAwal.dekode(bit);
                for (int j = 0; j < jumlah && i < sampai; j++) {
                    panjang[i] = ((panjang[i] - delta) % 17 + 17) % 17;
                    i++;
                }
            } else {
                throw new Exception("simbol pohon awal LZX tidak sah");
            }
        }
    }
}
