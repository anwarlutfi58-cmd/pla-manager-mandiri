package com.pla.manajermandiri.mesin;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
/**
 * Pengurai wadah RealMedia (.rm/.ra/.ram) tulisan sendiri:
 * chunk RMF/PROP/MDPR/CONT/DATA, kepala audio .ra versi 3/4/5,
 * paket DATA, deinterleave genr/Int4/sipr/vbrf/vbrs.
 * Dibunyikan: lpcJ, 28_8, atrc, raac/racp, cook, sipr. Codec lain
 * (RALF) disebut apa adanya; AC-3 dnet dibunyikan
 * lewat dekoder AC-3 sendiri; terenkripsi = DRM. */
final class MesinDekodeReal {
    private MesinDekodeReal() {}

    static final class Aliran {
        int nomor, kanal, fs, flavor;
        String mime = "", empat = "", deint = "Int0";
        int ukuranBingkaiKode, ukuranBingkai;
        int subPaketH, subPaketUkuran;
        byte[] ekstra;
    }

    static MesinDekodePcm.Hasil dekode(byte[] b) throws IOException {
        if (MesinDekodePcm.teks(b, 0, ".ra\u00fd"))
            return dekodeRaLama(b);
        List<Aliran> aliran = new ArrayList<>();
        int dataMulai = -1, pos = 0;
        while (pos + 8 <= b.length) {
            String id = MesinDekodePcm.ascii(b, pos, 4);
            long len = MesinDekodePcm.be32u(b, pos + 4);
            if (len < 8) break; // chunk terakhir boleh terpotong
            // Kepala chunk: id 4 + ukuran 4 + versi 2.
            int isi = pos + 10;
            int isiLen = (int) Math.min(len - 10, b.length - isi);
            if (id.equals("MDPR")) {
                Aliran a = uraiMdpr(b, isi, isiLen);
                if (a != null) aliran.add(a);
            } else if (id.equals("DATA")) {
                dataMulai = isi + 8; // jumlah paket + offset
                break;
            }
            pos += (int) len;
        }
        Aliran audio = null;
        for (Aliran a : aliran)
            if (!a.empat.isEmpty()) { audio = a; break; }
        if (audio == null)
            throw new IOException("RealMedia tanpa aliran audio yang dikenal");
        if (audio.mime.contains("encrypted"))
            throw new IOException(MesinDekodeRealBunyi.namaCodec(audio.empat)
                    + " ini terkunci (RealAudio terenkripsi), " + "tidak bisa dibuka aplikasi lain");
        if (dataMulai < 0)
            throw new IOException(MesinDekodeRealBunyi.namaCodec(audio.empat) + " tanpa chunk DATA");
        List<byte[]> paket = kumpulkanPaket(b, dataMulai, audio);
        return MesinDekodeRealBunyi.bunyikan(audio, paket);
    }

    /** Berkas .ra lama: kepala .ra langsung, lalu paket mentah. */
    private static MesinDekodePcm.Hasil dekodeRaLama(byte[] b)
            throws IOException {
        Aliran a = new Aliran();
        int akhirKepala = uraiKepalaAudio(b, 4, b.length - 4, a, true);
        if (a.empat.isEmpty()) a.empat = "lpcJ";
        List<byte[]> paket = new ArrayList<>();
        int ukuran = a.ukuranBingkaiKode > 0
                ? a.ukuranBingkaiKode : 20;
        for (int p = akhirKepala; p + ukuran <= b.length;
                p += ukuran)
            paket.add(Arrays.copyOfRange(b, p, p + ukuran));
        return MesinDekodeRealBunyi.bunyikan(a, paket);
    }

    private static Aliran uraiMdpr(byte[] b, int isi, int len) {
        if (len < 34) return null;
        Aliran a = new Aliran();
        a.nomor = MesinDekodePcm.be16(b, isi);
        int p = isi + 30; // nomor+bitrate+paket+waktu+durasi
        int namaLen = b[p++] & 0xFF;
        p += namaLen;
        if (p >= isi + len) return null;
        int mimeLen = b[p++] & 0xFF;
        a.mime = new String(b, p, Math.min(mimeLen, isi + len - p),
                StandardCharsets.ISO_8859_1);
        p += mimeLen;
        if (p + 4 > isi + len) return a;
        long khususLen = MesinDekodePcm.be32u(b, p);
        p += 4;
        int khususAkhir = (int) Math.min(isi + len, p + khususLen);
        if (khususAkhir - p >= 4
                && MesinDekodePcm.teks(b, p, ".ra\u00fd"))
            uraiKepalaAudio(b, p + 4, khususAkhir - p - 4, a, false);
        else if (khususAkhir - p >= 24
                && MesinDekodePcm.teks(b, p, "LSD:")) {
            // RALF: LSD: versi, kanal, bit, laju, ...
            a.empat = "ralf";
            a.kanal = MesinDekodePcm.be16(b, p + 8);
            a.fs = MesinDekodePcm.be32(b, p + 12);
            a.ekstra = Arrays.copyOfRange(b, p, khususAkhir);
        }
        return a;
    }

    /**
     * Kepala audio .ra sesudah tanda ".ra\xfd". Mengembalikan
     * posisi akhir kepala (untuk .ra lama). readAll=true berarti
     * sesudah fourcc ada metadata judul/penulis/hak cipta.
     */
    private static int uraiKepalaAudio(byte[] b, int p, int len,
            Aliran a, boolean readAll) {
        int akhir = p + len;
        if (p + 2 > akhir) return akhir;
        int versi = MesinDekodePcm.be16(b, p);
        p += 2;
        if (versi == 3) {
            if (p + 2 > akhir) return akhir;
            int ukuranKepala = MesinDekodePcm.be16(b, p);
            int mulai = p + 2;
            p = mulai + 8;
            p += 2 + 4; // byte per menit + cadangan
            p = lewatiMetadata(b, p, akhir);
            if (mulai + ukuranKepala >= p + 2 && p < akhir) {
                p++; // panjang string fourcc
                int n = b[p++] & 0xFF;
                a.empat = new String(b, p,
                        Math.min(n, akhir - p),
                        StandardCharsets.ISO_8859_1);
                p += n;
            }
            a.fs = 8000;
            a.kanal = 1;
            if (a.empat.isEmpty()) a.empat = "lpcJ";
            return Math.min(akhir, mulai + ukuranKepala);
        }
        // Versi 4/5.
        p += 2 + 4 + 4 + 2 + 4; // cadangan, .ra4, ukuran, versi2, kepala
        if (p + 2 + 4 + 4 + 4 + 4 > akhir) return akhir;
        a.flavor = MesinDekodePcm.be16(b, p);
        p += 2;
        a.ukuranBingkaiKode = MesinDekodePcm.be32(b, p);
        p += 4;
        p += 4; // ???
        p += 4; // byte per menit
        p += 4; // ???
        if (p + 8 > akhir) return akhir;
        a.subPaketH = MesinDekodePcm.be16(b, p);
        a.ukuranBingkai = MesinDekodePcm.be16(b, p + 2);
        a.subPaketUkuran = MesinDekodePcm.be16(b, p + 4);
        p += 8;
        if (versi == 5) p += 6;
        if (p + 2 + 4 + 2 > akhir) return akhir;
        a.fs = MesinDekodePcm.be16(b, p);
        p += 2 + 4;
        a.kanal = MesinDekodePcm.be16(b, p);
        p += 2;
        if (versi == 5) {
            a.deint = MesinDekodePcm.ascii(b, p, 4);
            p += 4;
            a.empat = MesinDekodePcm.ascii(b, p, 4);
            p += 4;
        } else {
            int n = b[p++] & 0xFF;
            a.deint = new String(b, p, Math.min(n, akhir - p),
                    StandardCharsets.ISO_8859_1);
            p += n;
            n = b[p++] & 0xFF;
            a.empat = new String(b, p, Math.min(n, akhir - p),
                    StandardCharsets.ISO_8859_1);
            p += n;
        }
        // Data codec tambahan untuk Cook/ATRAC3/SIPR/AAC.
        if (a.empat.equals("cook") || a.empat.equals("atrc")
                || a.empat.equals("sipr") || a.empat.equals("raac")
                || a.empat.equals("racp")) {
            p += 2 + 1;
            if (versi == 5) p += 1;
            if (p + 4 <= akhir) {
                long dataLen = MesinDekodePcm.be32u(b, p);
                p += 4;
                int dari = p;
                int n = (int) Math.min(dataLen, akhir - p);
                if ((a.empat.equals("raac")
                        || a.empat.equals("racp")) && n >= 1) {
                    dari++;
                    n--;
                }
                if (n > 0)
                    a.ekstra = Arrays.copyOfRange(b, dari, dari + n);
                p += dataLen;
            }
        }
        if (readAll) {
            p += 3;
            p = lewatiMetadata(b, p, akhir);
        }
        return Math.min(p, akhir);
    }

    private static int lewatiMetadata(byte[] b, int p, int akhir) {
        for (int i = 0; i < 3 && p + 2 <= akhir; i++) {
            int n = MesinDekodePcm.be16(b, p);
            p += 2 + n;
        }
        return Math.min(p, akhir);
    }

    /**
     * Kumpulkan muatan paket DATA aliran audio dan deinterleave
     * menurut deint-nya menjadi daftar bingkai codec.
     */
    private static List<byte[]> kumpulkanPaket(byte[] b, int mulai,
            Aliran a) throws IOException {
        List<byte[]> mentah = new ArrayList<>();
        List<Integer> bendera = new ArrayList<>();
        int p = mulai;
        while (p + 12 <= b.length) {
            int versiPaket = MesinDekodePcm.be16(b, p);
            int panjang = MesinDekodePcm.be16(b, p + 2);
            int nomor = MesinDekodePcm.be16(b, p + 4);
            if (versiPaket != 0 || panjang < 12
                    || p + panjang > b.length) break;
            if (nomor == a.nomor) {
                mentah.add(Arrays.copyOfRange(b, p + 12,
                        p + panjang));
                bendera.add(b[p + 11] & 0xFF);
            }
            p += panjang;
        }
        return deinterleave(a, mentah, bendera);
    }

    private static List<byte[]> deinterleave(Aliran a,
            List<byte[]> mentah, List<Integer> bendera)
            throws IOException {
        List<byte[]> keluar = new ArrayList<>();
        int h = a.subPaketH;
        int w = a.ukuranBingkai;
        switch (a.deint) {
            case "genr": {
                int sps = a.subPaketUkuran;
                if (sps <= 0 || w <= 0 || h <= 0) break;
                byte[] buf = new byte[w * h];
                int y = 0;
                for (int i = 0; i < mentah.size(); i++) {
                    if ((bendera.get(i) & 2) != 0) y = 0;
                    byte[] pkt = mentah.get(i);
                    int q = 0;
                    for (int x = 0; x < w / sps; x++) {
                        int tujuan = sps * (h * x
                                + ((h + 1) / 2) * (y & 1) + (y >> 1));
                        int n = Math.min(sps, pkt.length - q);
                        if (n > 0 && tujuan + n <= buf.length)
                            System.arraycopy(pkt, q, buf, tujuan, n);
                        q += sps;
                    }
                    if (++y >= h) {
                        y = 0;
                        potongBingkai(keluar, buf, a);
                        buf = new byte[w * h];
                    }
                }
                return keluar;
            }
            case "Int4": {
                int cfs = a.ukuranBingkaiKode;
                if (cfs <= 0 || w <= 0 || h <= 0) break;
                byte[] buf = new byte[w * h];
                int y = 0;
                for (int i = 0; i < mentah.size(); i++) {
                    if ((bendera.get(i) & 2) != 0) y = 0;
                    byte[] pkt = mentah.get(i);
                    int q = 0;
                    for (int x = 0; x < h / 2; x++) {
                        int tujuan = x * 2 * w + y * cfs;
                        int n = Math.min(cfs, pkt.length - q);
                        if (n > 0 && tujuan + n <= buf.length)
                            System.arraycopy(pkt, q, buf, tujuan, n);
                        q += cfs;
                    }
                    if (++y >= h) {
                        y = 0;
                        potongBingkai(keluar, buf, a);
                        buf = new byte[w * h];
                    }
                }
                return keluar;
            }
            case "sipr": {
                if (w <= 0 || h <= 0) break;
                byte[] buf = new byte[w * h];
                int y = 0;
                for (int i = 0; i < mentah.size(); i++) {
                    if ((bendera.get(i) & 2) != 0) y = 0;
                    byte[] pkt = mentah.get(i);
                    int n = Math.min(w, pkt.length);
                    System.arraycopy(pkt, 0, buf, y * w, n);
                    if (++y >= h) {
                        y = 0;
                        urutUlangSipr(buf, h, w);
                        potongBingkai(keluar, buf, a);
                        buf = new byte[w * h];
                    }
                }
                return keluar;
            }
            case "vbrf": case "vbrs": {
                // Muatan paket: jumlah subpaket di nibble atas
                // u16 pertama, panjang tiap subpaket, lalu data
                // subpaket berurutan di paket yang sama.
                for (byte[] pkt : mentah) {
                    if (pkt.length < 2) continue;
                    int jumlah = (MesinDekodePcm.be16(pkt, 0)
                            & 0xF0) >> 4;
                    int q = 2 + jumlah * 2;
                    for (int i = 0; i < jumlah; i++) {
                        int n = MesinDekodePcm.be16(pkt, 2 + i * 2);
                        int ambil = Math.min(n, pkt.length - q);
                        if (ambil > 0)
                            keluar.add(Arrays.copyOfRange(pkt, q,
                                    q + ambil));
                        q += n;
                    }
                }
                return keluar;
            }
            default:
                return mentah;
        }
        return mentah;
    }

    /** Potong buffer deinterleave menjadi bingkai codec. */
    private static void potongBingkai(List<byte[]> keluar, byte[] buf,
            Aliran a) {
        int ukuran = ukuranBingkaiCodec(a);
        if (ukuran <= 0) ukuran = buf.length;
        for (int p = 0; p + ukuran <= buf.length; p += ukuran)
            keluar.add(Arrays.copyOfRange(buf, p, p + ukuran));
    }

    private static int ukuranBingkaiCodec(Aliran a) {
        switch (a.empat) {
            case "cook": case "atrc":
                return a.subPaketUkuran;
            case "sipr":
                return a.flavor >= 0 && a.flavor < 4
                        ? new int[]{29, 19, 37, 20}[a.flavor] : 0;
            case "28_8":
                return a.ukuranBingkaiKode;
            default:
                return a.ukuranBingkai;
        }
    }

    // Pasangan blok nibble yang ditukar urutan SIPR.
    private static final int[][] TUKAR_SIPR = {
        {0, 63}, {1, 22}, {2, 44}, {3, 90}, {5, 81}, {7, 31},
        {8, 86}, {9, 58}, {10, 36}, {12, 68}, {13, 39}, {14, 73},
        {15, 53}, {16, 69}, {17, 57}, {19, 88}, {20, 34}, {21, 71},
        {24, 46}, {25, 94}, {26, 54}, {28, 75}, {29, 50}, {32, 70},
        {33, 92}, {35, 74}, {38, 85}, {40, 56}, {42, 87}, {43, 65},
        {45, 59}, {48, 79}, {49, 93}, {51, 89}, {55, 95}, {61, 76},
        {67, 83}, {77, 80},
    };

    private static void urutUlangSipr(byte[] buf, int h, int w) {
        int bs = h * w * 2 / 96; // nibble per subpaket
        for (int[] pasangan : TUKAR_SIPR) {
            int i = bs * pasangan[0];
            int o = bs * pasangan[1];
            for (int j = 0; j < bs; j++, i++, o++) {
                int x = (buf[i >> 1] >> (4 * (i & 1))) & 0xF;
                int y = (buf[o >> 1] >> (4 * (o & 1))) & 0xF;
                buf[o >> 1] = (byte) ((x << (4 * (o & 1)))
                        | (buf[o >> 1] & (0xF << (4 * (1 - (o & 1))))));
                buf[i >> 1] = (byte) ((y << (4 * (i & 1)))
                        | (buf[i >> 1] & (0xF << (4 * (1 - (i & 1))))));
            }
        }
    }
}
