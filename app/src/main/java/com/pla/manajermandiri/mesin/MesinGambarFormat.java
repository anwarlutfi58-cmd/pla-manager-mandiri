package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dekoder/enkoder gambar tulisan sendiri untuk format yang tidak
 * (selalu) bisa BitmapFactory Android: BMP, GIF (bingkai pertama),
 * TIFF, PPM/PGM/PBM, TGA, PCX, ICO/CUR, XBM, XPM, DDS (tanpa
 * kompresi + BC1/BC2/BC3). Format arus utama jpg/png/webp/heic/avif
 * tetap lewat BitmapFactory bawaan HP di EditorFotoMuat.
 *
 * Enkoder sendiri: BMP, PPM, TIFF, GIF, TGA — melengkapi simpan
 * JPG/PNG/WEBP lama. Piksel selalu ARGB int[] baris-atas-dulu.
 */
public final class MesinGambarFormat {
    private MesinGambarFormat() {}

    public static final class Gambar {
        public int lebar, tinggi;
        public int[] argb;
        Gambar(int w, int h) {
            lebar = w; tinggi = h; argb = new int[w * h];
        }
    }

    private static final int MAKS_PIKSEL = 60_000_000;

    /** Semua bingkai GIF animasi (komposit penuh + jeda). */
    public static MesinGifAnimasi.Hasil dekodeSemuaBingkaiGif(byte[] d)
            throws Exception {
        return MesinGifAnimasi.dekode(d);
    }

    /** Render SVG menjadi gambar piksel. */
    public static Gambar renderSvg(byte[] d, int maksSisi) throws Exception {
        return MesinSvg.render(d, maksSisi);
    }

    /**
     * Semua muka DDS (cubemap/array/volume) dan semua tingkat
     * mipmap tiap muka, urutan muka-mayor lalu mipmap. DDS
     * biasa menghasilkan satu gambar per tingkat mipmap.
     */
    public static java.util.List<Gambar> dekodeSemuaMukaDds(byte[] d)
            throws Exception {
        return MesinDdsMuka.dekodeSemua(d);
    }

    /** Keterangan muka/mipmap tiap hasil dekodeSemuaMukaDds. */
    public static java.util.List<String> keteranganMukaDds(byte[] d)
            throws Exception {
        return MesinDdsMuka.keterangan(d);
    }

    /** True bila data berkas DDS (magic "DDS "). */
    public static boolean adalahDds(byte[] d) {
        return d != null && d.length >= 128 && d[0] == 'D'
                && d[1] == 'D' && d[2] == 'S' && d[3] == ' ';
    }

    /** Dekode menurut isi berkas; null bila bukan format mesin ini. */
    public static Gambar dekode(byte[] d) {
        if (d == null || d.length < 8) return null;
        try {
            // Mesin lanjut: TIFF lengkap/BigTIFF, BMP/DDS varian, SVG.
            try {
                Gambar lanjut = MesinGambarLanjut.dekode(d);
                if (lanjut != null) return lanjut;
            } catch (Exception abaikan) {
                // Jatuh ke dekoder lama di bawah bila ada.
            }
            String jenis = MesinFormat.kenaliDariKepala(d);
            switch (jenis) {
                case "bmp": return MesinGambarBmpPnm.dekodeBmp(d);
                case "gif": return MesinGambarGif.dekodeGif(d);
                case "tiff": return MesinGambarTiff.dekodeTiff(d);
                case "pnm": return MesinGambarBmpPnm.dekodePnm(d);
                case "ico": case "cur":
                    try { return MesinGambarTgaPcxIco.dekodeIco(d); }
                    catch (Exception e) { return MesinGambarTgaPcxIco.dekodeTga(d); }
                case "dds": return MesinGambarXbmXpmDds.dekodeDds(d);
                case "pcx": return MesinGambarTgaPcxIco.dekodePcx(d);
                default:
                    if (d[0] == '#' && d.length > 10
                            && new String(d, 0, Math.min(d.length, 64),
                                    StandardCharsets.US_ASCII)
                                    .contains("define")) return MesinGambarXbmXpmDds.dekodeXbm(d);
                    if (new String(d, 0, Math.min(d.length, 64),
                            StandardCharsets.US_ASCII).contains("XPM"))
                        return MesinGambarXbmXpmDds.dekodeXpm(d);
                    Gambar tga = MesinGambarTgaPcxIco.dekodeTga(d);
                    if (tga != null) return tga;
                    return null;
            }
        } catch (Exception e) {
            return null;
        }
    }

    static Gambar buat(int w, int h) throws Exception {
        if (w <= 0 || h <= 0 || (long) w * h > MAKS_PIKSEL)
            throw new Exception("ukuran gambar tidak wajar " + w + "x" + h);
        return new Gambar(w, h);
    }
    // ===== Pembantu biner =====

    static int u16le(byte[] d, int o) {
        return (d[o] & 0xFF) | ((d[o + 1] & 0xFF) << 8);
    }

    static long u32le(byte[] d, int o) {
        return (d[o] & 0xFFL) | ((d[o + 1] & 0xFFL) << 8)
                | ((d[o + 2] & 0xFFL) << 16) | ((d[o + 3] & 0xFFL) << 24);
    }

    static int u16(byte[] d, int o, boolean le) {
        return le ? u16le(d, o) : ((d[o] & 0xFF) << 8) | (d[o + 1] & 0xFF);
    }

    static long u32(byte[] d, int o, boolean le) {
        return le ? u32le(d, o)
                : ((long) (d[o] & 0xFF) << 24) | ((d[o + 1] & 0xFF) << 16)
                        | ((d[o + 2] & 0xFF) << 8) | (d[o + 3] & 0xFF);
    }

    static void tulis16le(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF); o.write((v >> 8) & 0xFF);
    }

    static void tulis32le(ByteArrayOutputStream o, long v) {
        o.write((int) (v & 0xFF)); o.write((int) ((v >> 8) & 0xFF));
        o.write((int) ((v >> 16) & 0xFF)); o.write((int) ((v >> 24) & 0xFF));
    }

    static void tulis32leKe(byte[] d, int o, long v) {
        d[o] = (byte) v; d[o + 1] = (byte) (v >> 8);
        d[o + 2] = (byte) (v >> 16); d[o + 3] = (byte) (v >> 24);
    }

    public static byte[] enkodeBmp(int[] argb, int w, int h) {
        return MesinGambarBmpPnm.enkodeBmp(argb, w, h);
    }
    public static byte[] enkodePpm(int[] argb, int w, int h) {
        return MesinGambarBmpPnm.enkodePpm(argb, w, h);
    }
    public static byte[] enkodeGif(int[] argb, int w, int h) {
        return MesinGambarGif.enkodeGif(argb, w, h);
    }
    public static byte[] enkodeTiff(int[] argb, int w, int h) {
        return MesinGambarTiff.enkodeTiff(argb, w, h);
    }
    public static byte[] enkodeTga(int[] argb, int w, int h) {
        return MesinGambarTgaPcxIco.enkodeTga(argb, w, h);
    }
    public static byte[] pngDalamIco(byte[] d) {
        return MesinGambarTgaPcxIco.pngDalamIco(d);
    }
    static Gambar dekodeBmp(byte[] d) throws Exception {
        return MesinGambarBmpPnm.dekodeBmp(d);
    }
    static Gambar dekodeGif(byte[] d) throws Exception {
        return MesinGambarGif.dekodeGif(d);
    }
    static Gambar dekodeTiff(byte[] d) throws Exception {
        return MesinGambarTiff.dekodeTiff(d);
    }
    static int[] dekodeLzwGif(byte[] data, int kodeMin, int jumlah) {
        return MesinGambarGif.dekodeLzwGif(data, kodeMin, jumlah);
    }
    static byte[] dekodePackBits(byte[] data) {
        return MesinGambarTiff.dekodePackBits(data);
    }
    static byte[] dekodeLzwTiff(byte[] data) {
        return MesinGambarTiff.dekodeLzwTiff(data);
    }
    static void dekodeBc(byte[] d, int mulai, Gambar g, int jenis) {
        MesinGambarXbmXpmDds.dekodeBc(d, mulai, g, jenis);
    }
}
