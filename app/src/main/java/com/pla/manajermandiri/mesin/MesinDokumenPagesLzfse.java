package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Dekoder LZFSE tulisan sendiri untuk komponen IWA Pages
 * mode kolaborasi: blok mentah bvx-, blok LZVN bvxn, blok
 * FSE bvx1/bvx2 (MesinDokumenPagesLzfseFse), dan penanda
 * akhir bvx$ didekode byte demi byte. Kepala blok: magic
 * 4 byte lalu
 * ukuran little-endian u32 (mentah: n_raw; LZVN: n_payload
 * lalu n_raw). LZVN memakai opcode sml_d/med_d/lrg_d/pre_d,
 * sml_m/lrg_m, sml_l/lrg_l, nop, dan eos.
 */
final class MesinDokumenPagesLzfse {
    private MesinDokumenPagesLzfse() {}

    static boolean apakahLzfse(byte[] data) {
        return data != null && data.length >= 4
                && data[0] == 'b' && data[1] == 'v' && data[2] == 'x'
                && (data[3] == '$' || data[3] == '-' || data[3] == 'n'
                || data[3] == '1' || data[3] == '2');
    }

    static byte[] buka(byte[] data) throws Exception {
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        int i = 0;
        while (i + 4 <= data.length) {
            String magic = new String(data, i, 4,
                    StandardCharsets.US_ASCII);
            i += 4;
            if (magic.equals("bvx$")) {
                break;
            } else if (magic.equals("bvx-")) {
                long n = u32le(data, i);
                i += 4;
                if (n < 0 || n > 128 * 1024 * 1024
                        || i + n > data.length)
                    throw new Exception("blok LZFSE mentah terpotong");
                keluar.write(data, i, (int) n);
                i += (int) n;
            } else if (magic.equals("bvxn")) {
                long nPayload = u32le(data, i);
                long nRaw = u32le(data, i + 4);
                i += 8;
                if (nPayload < 0 || nRaw < 0
                        || nRaw > 128 * 1024 * 1024
                        || i + nPayload > data.length)
                    throw new Exception("blok LZVN terpotong");
                byte[] hasil = bukaLzvn(data, i,
                        i + (int) nPayload, (int) nRaw);
                keluar.write(hasil, 0, hasil.length);
                i += (int) nPayload;
            } else if (magic.equals("bvx1") || magic.equals("bvx2")) {
                int terpakai = MesinDokumenPagesLzfseFse
                        .dekodeBlok(data, i, magic.equals("bvx2"),
                                keluar);
                i += terpakai - 4;
            } else {
                throw new Exception("magic LZFSE tidak dikenal: "
                        + magic);
            }
            if (keluar.size() > 128 * 1024 * 1024)
                throw new Exception("isi LZFSE terlalu besar");
        }
        return keluar.toByteArray();
    }

    private static long u32le(byte[] d, int i) throws Exception {
        if (i < 0 || i + 4 > d.length)
            throw new Exception("kepala LZFSE terpotong");
        return (d[i] & 0xFFL) | ((d[i + 1] & 0xFFL) << 8)
                | ((d[i + 2] & 0xFFL) << 16)
                | ((d[i + 3] & 0xFFL) << 24);
    }

    /**
     * LZVN: opcode byte-aligned. L literal disalin dulu, lalu
     * match M byte dari jarak D (d_prev untuk pre_d/sml_m/
     * lrg_m). Bentuk opcode:
     * sml_d LLMMMDDD DDDDDDDD; med_d 101LLMMM DDDDDDMM
     * DDDDDDDD; lrg_d LLMMM111 + D u16le; pre_d LLMMM110;
     * sml_l 1110LLLL; lrg_l 11100000 + L-16;
     * sml_m 1111MMMM; lrg_m 11110000 + M-16; eos 0x06.
     */
    static byte[] bukaLzvn(byte[] d, int mulai, int akhir,
                           int nRaw) throws Exception {
        byte[] hasil = new byte[nRaw];
        int keluar = 0;
        int i = mulai;
        int dPrev = 0;
        while (i < akhir && keluar < nRaw) {
            int op = d[i] & 0xFF;
            int literal = 0, match = 0, jarak = 0;
            if (op == 0x06) { // eos, penanda 8 byte
                break;
            } else if (op == 0x0E || op == 0x16) { // nop
                i++;
                continue;
            } else if (op >= 0xE0 && op < 0xF0) { // sml_l / lrg_l
                if (op == 0xE0) {
                    if (i + 1 >= akhir) throw terpotong();
                    literal = (d[i + 1] & 0xFF) + 16;
                    i += 2;
                } else {
                    literal = op & 0x0F;
                    i++;
                }
            } else if (op >= 0xF0) { // sml_m / lrg_m
                if (op == 0xF0) {
                    if (i + 1 >= akhir) throw terpotong();
                    match = (d[i + 1] & 0xFF) + 16;
                    i += 2;
                } else {
                    match = op & 0x0F;
                    i++;
                }
                jarak = dPrev;
            } else if (op >= 0xA0 && op < 0xC0) { // med_d
                if (i + 2 >= akhir) throw terpotong();
                literal = (op >>> 3) & 3;
                match = ((op & 7) << 2)
                        + ((d[i + 1] & 0xFF) >>> 6) + 3;
                jarak = ((d[i + 1] & 0x3F) << 8)
                        | (d[i + 2] & 0xFF);
                i += 3;
            } else if ((op & 7) == 6) { // pre_d
                literal = op >>> 6;
                match = ((op >>> 3) & 7) + 3;
                jarak = dPrev;
                i++;
            } else if ((op & 7) == 7) { // lrg_d
                if (i + 2 >= akhir) throw terpotong();
                literal = op >>> 6;
                match = ((op >>> 3) & 7) + 3;
                jarak = (d[i + 1] & 0xFF)
                        | ((d[i + 2] & 0xFF) << 8);
                i += 3;
            } else { // sml_d
                if (i + 1 >= akhir) throw terpotong();
                literal = op >>> 6;
                match = ((op >>> 3) & 7) + 3;
                jarak = ((op & 7) << 8) | (d[i + 1] & 0xFF);
                i += 2;
            }
            if (literal > 0) {
                if (i + literal > akhir
                        || keluar + literal > nRaw)
                    throw terpotong();
                System.arraycopy(d, i, hasil, keluar, literal);
                i += literal;
                keluar += literal;
            }
            if (match > 0) {
                if (jarak <= 0 || jarak > keluar
                        || keluar + match > nRaw)
                    throw new Exception(
                            "jarak match LZVN tidak sah: " + jarak);
                for (int k = 0; k < match; k++) {
                    hasil[keluar] = hasil[keluar - jarak];
                    keluar++;
                }
                dPrev = jarak;
            }
        }
        if (keluar != nRaw)
            throw new Exception("hasil LZVN tidak lengkap: "
                    + keluar + " dari " + nRaw + " byte");
        return hasil;
    }

    private static Exception terpotong() {
        return new Exception("opcode LZVN terpotong");
    }

    /** Salinan rentang untuk pemanggil uji. */
    static byte[] salin(byte[] d, int mulai, int akhir) {
        return Arrays.copyOfRange(d, mulai, akhir);
    }
}
