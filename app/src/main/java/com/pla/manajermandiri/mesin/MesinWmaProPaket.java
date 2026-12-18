package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;

/**
 * Paket dan reservoir bit WMA Pro tulisan sendiri: kepala
 * paket (nomor urut, bit bingkai sebelumnya), bingkai
 * berawalan panjang yang bisa melintasi paket, dan bingkai
 * tanpa awalan panjang yang batasnya hanya diketahui dari
 * bit bingkai-sebelumnya di kepala paket berikutnya plus
 * bit penutup tiap bingkai. Isi bingkai
 * di MesinWmaPro/MesinWmaProSub.
 */
final class MesinWmaProPaket {
    private MesinWmaProPaket() {}

    static void dekodePaket(MesinWmaPro w, byte[] paket) throws IOException {
        MesinWmaPro.Bit br = new MesinWmaPro.Bit(paket, 0, paket.length * 8);
        int urutan = br.ambil(4);
        br.ambil(2);
        int bitBingkaiSebelum = br.ambil(w.log2UkuranBingkai);
        if (!w.kehilanganPaket
                && ((w.urutanPaket + 1) & 0xF) != urutan)
            w.kehilanganPaket = true;
        w.urutanPaket = urutan;
        if (!w.awalanPanjang) {
            dekodePaketTanpaAwalan(w, br, bitBingkaiSebelum);
            return;
        }
        if (bitBingkaiSebelum > 0) {
            int ambil = Math.min(bitBingkaiSebelum, br.sisa());
            tambahBit(w, br, ambil);
            if (!w.kehilanganPaket) w.dekodeBingkai();
            w.panjangBitBingkai = 0;
            if (ambil >= bitBingkaiSebelum
                    && br.sisa() <= 0) return;
            if (br.sisa() <= 0) return;
        } else {
            w.panjangBitBingkai = 0; // sisa lama diabaikan
        }
        if (w.kehilanganPaket) {
            w.kehilanganPaket = false;
            w.panjangBitBingkai = 0;
        }
        // Bingkai utuh berikutnya di dalam paket ini.
        while (br.sisa() > w.log2UkuranBingkai) {
            int ukuran = br.intip(w.log2UkuranBingkai);
            if (ukuran == 0 || ukuran > br.sisa()) break;
            tambahBit(w, br, ukuran);
            boolean lagi = w.dekodeBingkai();
            w.panjangBitBingkai = 0;
            if (!lagi) break;
        }
        // Sisa bit awal bingkai lintas paket berikutnya.
        if (br.sisa() > 0) tambahBit(w, br, br.sisa());
    }

    /** Salin n bit dari pembaca paket ke buffer bingkai. */
    private static void tambahBit(MesinWmaPro w, MesinWmaPro.Bit br, int n) throws IOException {
        if (w.panjangBitBingkai + n > w.bitBingkai.length * 8) {
            // Reservoir tanpa awalan panjang bisa menampung
            // bingkai lintas banyak paket; buffer tumbuh.
            if (!w.awalanPanjang) {
                int baru = w.bitBingkai.length;
                while (w.panjangBitBingkai + n > baru * 8)
                    baru *= 2;
                w.bitBingkai = Arrays.copyOf(w.bitBingkai, baru);
            } else
                throw new IOException(
                        "Bingkai WMA Pro terlalu besar");
        }
        for (int i = 0; i < n; i++) {
            int bit = br.ambil(1);
            int p = w.panjangBitBingkai++;
            if (bit != 0)
                w.bitBingkai[p >> 3] |= (byte) (1 << (7 - (p & 7)));
            else
                w.bitBingkai[p >> 3] &= (byte) ~(1 << (7 - (p & 7)));
        }
    }

    /**
     * Paket tanpa awalan panjang: bitBingkaiSebelum bit
     * pertama paket ini melengkapi bingkai yang tertahan
     * di reservoir dari paket sebelumnya, sehingga
     * reservoir sesudah ditambah tepat berisi bingkai
     * utuh (diakhiri bit penutup 0). Sisa paket menjadi
     * reservoir berikutnya. Paket pertama hanya ditahan.
     */
    private static void dekodePaketTanpaAwalan(MesinWmaPro w,
            MesinWmaPro.Bit br, int bitBingkaiSebelum)
            throws IOException {
        if (bitBingkaiSebelum >= br.sisa()
                && w.panjangBitBingkai > w.posisiBaca) {
            // Seluruh paket ini masih milik bingkai
            // sebelumnya yang melintasi lebih dari dua
            // paket; reservoir belum utuh, jangan diurai.
            tambahBit(w, br, br.sisa());
            return;
        }
        if (w.panjangBitBingkai > w.posisiBaca) {
            int ambil = Math.min(bitBingkaiSebelum, br.sisa());
            if (ambil > 0) tambahBit(w, br, ambil);
            uraiReservoir(w);
            // Bantalan sesudah bit penutup 0 dibuang; sisa
            // paket ini reservoir untuk paket berikutnya.
            w.panjangBitBingkai = 0;
            w.posisiBaca = 0;
        }
        if (br.sisa() > 0) tambahBit(w, br, br.sisa());
    }

    /**
     * Urai bingkai utuh di reservoir berurutan sampai bit
     * penutup 0, reservoir habis, atau sisa bantalan nol.
     * Bingkai terakhir yang terpotong (berkas terpotong)
     * dibuang, bukan dibunyikan dari bit nol karangan.
     */
    private static void uraiReservoir(MesinWmaPro w)
            throws IOException {
        MesinWmaPro.Bit br = new MesinWmaPro.Bit(
                w.bitBingkai, 0, w.panjangBitBingkai);
        br.p = w.posisiBaca;
        boolean lagi = true;
        while (lagi && br.sisa() > w.log2UkuranBingkai) {
            boolean adaSatu = false;
            for (int i = br.p; i < br.batas; i++)
                if (((w.bitBingkai[i >> 3]
                        >> (7 - (i & 7))) & 1) != 0) {
                    adaSatu = true;
                    break;
                }
            if (!adaSatu) break;
            int keluarSebelum = w.keluarBingkai.size();
            boolean lewatiSebelum = w.lewatiBingkai;
            lagi = w.dekodeBingkai(br);
            if (br.p > br.batas + 2) {
                // Bingkai terpotong: tarik kembali keluarannya.
                while (w.keluarBingkai.size() > keluarSebelum)
                    w.keluarBingkai.remove(
                            w.keluarBingkai.size() - 1);
                w.lewatiBingkai = lewatiSebelum;
                break;
            }
        }
        w.posisiBaca = Math.min(br.p, br.batas);
    }

    /** Sisa reservoir di akhir berkas tanpa awalan panjang. */
    static void uraiAliranTanpaAwalan(MesinWmaPro w)
            throws IOException {
        uraiReservoir(w);
        w.panjangBitBingkai = 0;
        w.posisiBaca = 0;
    }

}
