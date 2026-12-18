package com.pla.manajermandiri.mesin;

import java.util.*;

/**
 * Helper protobuf generik untuk graf Pages IWA tulisan sendiri:
 * urai pesan jadi peta nomor field (varint, tetap32, byte), dan
 * baca rujukan TSP.Reference. Dipakai MesinDokumenPagesIwa.
 */
class MesinDokumenPagesProtobuf {
    MesinDokumenPagesProtobuf() {}

    static final class Bidang {
        int kawat;
        long varint;
        byte[] byteIsi;
        int tetap32;
        long tetap64;
    }

    static final class Objek {
        long id;
        int jenis;
        Map<Integer, List<Bidang>> bidang;
    }

    /** Urai pesan protobuf generik jadi peta nomor field. */
    static Map<Integer, List<Bidang>> uraiBidang(byte[] d,
                                                         int mulai,
                                                         int akhir) {
        Map<Integer, List<Bidang>> hasil = new HashMap<>();
        int[] pos = {mulai};
        while (pos[0] < akhir) {
            long kunci = varint(d, pos, akhir);
            if (kunci <= 0) return hasil.isEmpty() ? null : hasil;
            int nomor = (int) (kunci >>> 3);
            int kawat = (int) (kunci & 7);
            if (nomor == 0) return hasil.isEmpty() ? null : hasil;
            Bidang b = new Bidang();
            b.kawat = kawat;
            switch (kawat) {
                case 0:
                    b.varint = varint(d, pos, akhir);
                    if (b.varint < 0) return hasil;
                    break;
                case 1:
                    if (pos[0] + 8 > akhir) return hasil;
                    b.tetap64 = 0;
                    for (int i = 7; i >= 0; i--)
                        b.tetap64 = (b.tetap64 << 8)
                                | (d[pos[0] + i] & 0xFFL);
                    pos[0] += 8;
                    break;
                case 5:
                    if (pos[0] + 4 > akhir) return hasil;
                    b.tetap32 = MesinDokumenUtil.le32(d, pos[0]);
                    pos[0] += 4;
                    break;
                case 2: {
                    long panjang = varint(d, pos, akhir);
                    if (panjang < 0 || pos[0] + panjang > akhir)
                        return hasil;
                    b.byteIsi = Arrays.copyOfRange(d, pos[0],
                            pos[0] + (int) panjang);
                    pos[0] += (int) panjang;
                    break;
                }
                default:
                    return hasil.isEmpty() ? null : hasil;
            }
            hasil.computeIfAbsent(nomor, k -> new ArrayList<>()).add(b);
        }
        return hasil;
    }

    static long varint(byte[] d, int[] pos, int akhir) {
        long nilai = 0;
        int geser = 0;
        while (pos[0] < akhir && geser < 64) {
            int b = d[pos[0]++] & 0xFF;
            nilai |= (long) (b & 0x7F) << geser;
            geser += 7;
            if ((b & 0x80) == 0) return nilai;
        }
        return -1;
    }

    static List<Bidang> daftar(Map<Integer, List<Bidang>> bidang,
                                       int nomor) {
        List<Bidang> d = bidang == null ? null : bidang.get(nomor);
        return d == null ? Collections.emptyList() : d;
    }

    static long varintBidang(Map<Integer, List<Bidang>> bidang,
                                     int nomor, long bawaan) {
        List<Bidang> d = daftar(bidang, nomor);
        return d.isEmpty() ? bawaan : d.get(0).varint;
    }

    static Float floatBidang(Map<Integer, List<Bidang>> bidang,
                                     int nomor) {
        List<Bidang> d = daftar(bidang, nomor);
        if (d.isEmpty() || d.get(0).kawat != 5) return null;
        return Float.intBitsToFloat(d.get(0).tetap32);
    }

    /** Rujukan TSP.Reference { identifier = 1 } pada field nomor. */
    static Long rujukan(Objek o, int nomor) {
        List<Bidang> d = daftar(o.bidang, nomor);
        if (d.isEmpty() || d.get(0).byteIsi == null) return null;
        return rujukanDariByte(d.get(0).byteIsi);
    }

    static Long rujukanDariByte(byte[] byteIsi) {
        Map<Integer, List<Bidang>> ref = uraiBidang(byteIsi, 0,
                byteIsi.length);
        long id = varintBidang(ref, 1, -1);
        return id < 0 ? null : id;
    }

}
