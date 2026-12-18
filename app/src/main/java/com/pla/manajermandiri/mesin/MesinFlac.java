package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/**
 * Encoder FLAC dan AIFF/AIFC ditulis sendiri dari nol, tanpa pustaka
 * orang lain. Masukan selalu stereo interleaved -1..1.
 *
 * FLAC: marker fLaC, satu blok metadata STREAMINFO, lalu frame-frame
 * berisi subframe per kanal. Tiap subframe dipilih yang terkecil di
 * antara constant, verbatim, dan fixed predictor orde 0-4 dengan
 * residual Rice (termasuk partisi residual dan parameter Rice 5-bit
 * untuk residual besar). Lossless: hasil dekode persis sampel integer
 * hasil kuantisasi masukan. MD5 STREAMINFO diisi MD5 PCM asli.
 *
 * AIFF: FORM/COMM/SSND big-endian, sample rate extended 80-bit.
 * bit 8/16/24/32 PCM (8-bit signed sesuai AIFF), bit -32 float32 dan
 * bit -64 float64 sebagai AIFC (FVER + compression type fl32/fl64).
 */
public final class MesinFlac {
    private MesinFlac() {}

    // ---------- kuantisasi bersama ----------
    // Sama seperti WAV di MesinBerkas: jepit -1..1 lalu
    // round(c * (2^(bit-1)-1)).
    static long kuantisasi(float v, int bit) {
        double c = Math.max(-1, Math.min(1, v));
        double skala = (double) ((1L << (bit - 1)) - 1);
        return Math.round(c * skala);
    }

    static int jumlahFrame(float[] pcmStereo) {
        return (pcmStereo.length + 1) / 2;
    }

    static float sampel(float[] pcmStereo, int indeks) {
        return indeks < pcmStereo.length ? pcmStereo[indeks] : 0f;
    }

    // ================= FLAC =================

    /**
     * Enkode FLAC stereo. bit 16 atau 24, fs sampai 192000
     * (diterima sampai batas format 655350).
     */
    public static byte[] enkodeFlac(float[] pcmStereo, int fs, int bit) {
        return enkodeFlac(pcmStereo, fs, bit, 12);
    }

    /**
     * Enkode FLAC dengan tingkat kompresi 0-12 persis
     * -compression_level lama (Mutu Keluaran persen x 12 / 100).
     * Tingkat rendah = usaha kecil (orde prediktor dan partisi
     * residual dibatasi, berkas lebih besar, lebih cepat); tingkat
     * tinggi = pencarian penuh. Lossless di semua tingkat.
     */
    public static byte[] enkodeFlac(float[] pcmStereo, int fs, int bit,
                                    int tingkat) {
        int tingkatJepit = Math.max(0, Math.min(12, tingkat));
        if (bit != 16 && bit != 24)
            throw new IllegalArgumentException("FLAC hanya bit 16 atau 24, bukan " + bit);
        if (fs <= 0 || fs > 655350)
            throw new IllegalArgumentException("Sample rate FLAC tidak sah: " + fs);
        int totalFrame = jumlahFrame(pcmStereo);
        int blokTarget = fs > 48000 ? 8192 : 4096;

        // Kuantisasi semua sampel dulu: kanal kiri dan kanan terpisah,
        // sekalian bahan MD5 (PCM interleaved little-endian).
        int[] kiri = new int[totalFrame];
        int[] kanan = new int[totalFrame];
        MessageDigest md5;
        try { md5 = MessageDigest.getInstance("MD5"); }
        catch (Exception e) { throw new RuntimeException(e); }
        int bytePer = bit / 8;
        byte[] bahanMd5 = new byte[Math.max(1, totalFrame * 2 * bytePer)];
        int pMd5 = 0;
        for (int i = 0; i < totalFrame; i++) {
            kiri[i] = (int) kuantisasi(sampel(pcmStereo, 2 * i), bit);
            kanan[i] = (int) kuantisasi(sampel(pcmStereo, 2 * i + 1), bit);
            for (int s : new int[]{kiri[i], kanan[i]})
                for (int b = 0; b < bytePer; b++)
                    bahanMd5[pMd5++] = (byte) (s >> (8 * b));
        }
        md5.update(bahanMd5, 0, pMd5);
        byte[] ringkasanMd5 = md5.digest();

        // Enkode frame-frame dulu supaya STREAMINFO bisa diisi persis
        // (min/max blocksize dan framesize yang sebenarnya).
        List<byte[]> frameFrame = new ArrayList<>();
        int minBlok = Integer.MAX_VALUE, maxBlok = 0;
        int minFrame = Integer.MAX_VALUE, maxFrame = 0;
        for (int awal = 0; awal < totalFrame; awal += blokTarget) {
            int n = Math.min(blokTarget, totalFrame - awal);
            byte[] f = enkodeFrameFlac(kiri, kanan, awal, n, fs, bit,
                    tingkatJepit);
            frameFrame.add(f);
            minBlok = Math.min(minBlok, n);
            maxBlok = Math.max(maxBlok, n);
            minFrame = Math.min(minFrame, f.length);
            maxFrame = Math.max(maxFrame, f.length);
        }
        if (totalFrame == 0) { minBlok = blokTarget; maxBlok = blokTarget; minFrame = 0; maxFrame = 0; }

        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write('f'); o.write('L'); o.write('a'); o.write('C');
        // Header blok metadata: blok terakhir + tipe 0 (STREAMINFO).
        o.write(0x80);
        o.write(0); o.write(0); o.write(34);
        // STREAMINFO 34 byte.
        PenulisBit s = new PenulisBit();
        s.tulis(minBlok, 16);
        s.tulis(maxBlok, 16);
        s.tulis(minFrame, 24);
        s.tulis(maxFrame, 24);
        s.tulis(fs, 20);          // sample rate
        s.tulis(2 - 1, 3);        // kanal - 1
        s.tulis(bit - 1, 5);      // bit per sampel - 1
        s.tulis(totalFrame, 36);  // total sampel per kanal
        byte[] kepala = s.selesai();
        o.write(kepala, 0, kepala.length);
        o.write(ringkasanMd5, 0, 16);
        for (byte[] f : frameFrame) o.write(f, 0, f.length);
        return o.toByteArray();
    }

    static byte[] enkodeFrameFlac(int[] kiri, int[] kanan, int awal, int n,
                                  int fs, int bit, int tingkat) {
        PenulisBit w = new PenulisBit();
        w.tulis(0x3FFE, 14);      // sync
        w.tulis(0, 1);            // reserved
        w.tulis(1, 1);            // blocking strategy: variabel, nomor sampel
        // Kode blocksize.
        int kodeBlok = kodeBlocksize(n);
        w.tulis(kodeBlok, 4);
        // Kode sample rate.
        int kodeFs = kodeSampleRate(fs);
        w.tulis(kodeFs, 4);
        w.tulis(1, 4);            // kanal: 2 kanal kiri/kanan mandiri
        w.tulis(bit == 16 ? 4 : 6, 3); // ukuran sampel
        w.tulis(0, 1);            // reserved
        tulisNomorUtf8(w, awal);  // nomor sampel pertama frame ini
        if (kodeBlok == 6) w.tulis(n - 1, 8);
        else if (kodeBlok == 7) w.tulis(n - 1, 16);
        if (kodeFs == 12) w.tulis(fs / 1000, 8);
        else if (kodeFs == 13) w.tulis(fs, 16);
        else if (kodeFs == 14) w.tulis(fs / 10, 16);
        // CRC-8 atas byte header sebelum CRC ini.
        byte[] header = w.sampaiKini();
        w.tulis(crc8(header, header.length), 8);

        tulisSubframe(w, kiri, awal, n, bit, tingkat);
        tulisSubframe(w, kanan, awal, n, bit, tingkat);

        w.sejajarkan();
        byte[] isi = w.sampaiKini();
        int crc = crc16(isi, isi.length);
        w.tulis(crc, 16);
        return w.selesai();
    }

    static int kodeBlocksize(int n) {
        if (n == 192) return 1;
        int[] tabel = {576, 1152, 2304, 4608};
        for (int i = 0; i < tabel.length; i++) if (n == tabel[i]) return 2 + i;
        for (int i = 0; i < 8; i++) if (n == (256 << i)) return 8 + i;
        if (n - 1 <= 0xFF) return 6;
        return 7;
    }

    static int kodeSampleRate(int fs) {
        int[] tabel = {88200, 176400, 192000, 8000, 16000, 22050, 24000,
                       32000, 44100, 48000, 96000};
        for (int i = 0; i < tabel.length; i++) if (fs == tabel[i]) return 1 + i;
        if (fs % 1000 == 0 && fs / 1000 <= 0xFF) return 12;
        if (fs <= 0xFFFF) return 13;
        if (fs % 10 == 0 && fs / 10 <= 0xFFFF) return 14;
        return 0; // ambil dari STREAMINFO
    }

    /** Nomor gaya UTF-8 FLAC (bisa sampai 36 bit). */
    static void tulisNomorUtf8(PenulisBit w, long nilai) {
        if (nilai < 0x80) { w.tulis(nilai, 8); return; }
        int bitPerlu = 64 - Long.numberOfLeadingZeros(nilai);
        // Jumlah byte lanjutan: kapasitas 7,11,16,21,26,31,36 bit.
        int[] kapasitas = {7, 11, 16, 21, 26, 31, 36};
        int byteTotal = 2;
        while (kapasitas[byteTotal - 1] < bitPerlu) byteTotal++;
        int lanjutan = byteTotal - 1;
        int bitKepala = kapasitas[byteTotal - 1] - 6 * lanjutan;
        long sisa = nilai;
        // Byte kepala: lanjutan+1 bit satu, satu bit nol, lalu bit teratas.
        int pola = (0xFF << (8 - (lanjutan + 1))) & 0xFF;
        long kepala = sisa >> (6 * lanjutan);
        w.tulis(pola | (kepala & ((1L << bitKepala) - 1)), 8);
        for (int i = lanjutan - 1; i >= 0; i--)
            w.tulis(0x80 | ((sisa >> (6 * i)) & 0x3F), 8);
    }

    // ---------- subframe ----------

    static final class RencanaSub {
        int jenis;            // 0 constant, 1 verbatim, 2 fixed
        int orde;             // orde fixed predictor
        int ordePartisi;
        int[] parameter;      // parameter Rice per partisi
        int[] zigzag;         // residual ter-zigzag (untuk fixed)
        long totalBit;
    }

    static void tulisSubframe(PenulisBit w, int[] kanal, int awal, int n,
                              int bit, int tingkat) {
        RencanaSub r = rencanakanSubframe(kanal, awal, n, bit, tingkat);
        w.tulis(0, 1); // padding
        if (r.jenis == 0) {
            w.tulis(0, 6);
            w.tulis(0, 1); // tanpa wasted bits
            w.tulis(kanal[awal], bit);
        } else if (r.jenis == 1) {
            w.tulis(1, 6);
            w.tulis(0, 1);
            for (int i = 0; i < n; i++) w.tulis(kanal[awal + i], bit);
        } else {
            w.tulis(0x08 | r.orde, 6);
            w.tulis(0, 1);
            for (int i = 0; i < r.orde; i++) w.tulis(kanal[awal + i], bit);
            int bitParam = 4;
            for (int p : r.parameter) if (p > 14) bitParam = 5;
            w.tulis(bitParam == 4 ? 0 : 1, 2); // metode Rice 4/5-bit
            w.tulis(r.ordePartisi, 4);
            int ukuranPartisi = n >> r.ordePartisi;
            int pos = 0;
            for (int partisi = 0; partisi < r.parameter.length; partisi++) {
                int jumlah = ukuranPartisi - (partisi == 0 ? r.orde : 0);
                int param = r.parameter[partisi];
                w.tulis(param, bitParam);
                for (int i = 0; i < jumlah; i++) {
                    int u = r.zigzag[pos++];
                    w.tulisUnary(u >> param);
                    if (param > 0) w.tulis(u & ((1 << param) - 1), param);
                }
            }
        }
    }

    static RencanaSub rencanakanSubframe(int[] kanal, int awal, int n,
                                         int bit, int tingkat) {
        RencanaSub terbaik = new RencanaSub();
        // Verbatim sebagai patokan awal.
        terbaik.jenis = 1;
        terbaik.totalBit = 8L + (long) n * bit;
        // Constant bila semua sampel sama.
        boolean sama = true;
        for (int i = 1; i < n; i++) if (kanal[awal + i] != kanal[awal]) { sama = false; break; }
        if (sama) {
            terbaik.jenis = 0;
            terbaik.totalBit = 8L + bit;
            return terbaik;
        }
        // Fixed predictor orde 0..4, mula-mula satu partisi.
        // Tingkat kompresi membatasi usaha: 0 = orde 0 saja,
        // 1-3 = sampai orde 2, 4-12 = orde penuh 0..4.
        int ordeMaks = Math.min(tingkat <= 0 ? 0 : tingkat <= 3 ? 2 : 4,
                n - 1);
        for (int orde = 0; orde <= ordeMaks; orde++) {
            int[] u = residualZigzag(kanal, awal, n, orde);
            int[] param = new int[1];
            long bitResidual = nilaiPartisi(u, 0, u.length, param, 0);
            int bitParam = param[0] > 14 ? 5 : 4;
            long total = 8L + (long) orde * bit + 2 + 4 + bitParam + bitResidual;
            if (total < terbaik.totalBit) {
                terbaik.jenis = 2;
                terbaik.orde = orde;
                terbaik.ordePartisi = 0;
                terbaik.parameter = param;
                terbaik.zigzag = u;
                terbaik.totalBit = total;
            }
        }
        if (terbaik.jenis != 2) return terbaik;
        // Haluskan orde terpilih dengan partisi residual.
        // Tingkat 0-1 tanpa partisi, 2-5 sampai orde partisi 3,
        // 6-12 penuh sampai 6.
        int partisiMaks = tingkat <= 1 ? 0 : tingkat <= 5 ? 3 : 6;
        for (int po = 1; po <= partisiMaks; po++) {
            if ((n & ((1 << po) - 1)) != 0) break;
            int ukuranPartisi = n >> po;
            if (ukuranPartisi <= terbaik.orde) break;
            int jumlahPartisi = 1 << po;
            int[] param = new int[jumlahPartisi];
            long bitResidual = 0;
            int pos = 0;
            int paramMaks = 0;
            for (int partisi = 0; partisi < jumlahPartisi; partisi++) {
                int jumlah = ukuranPartisi - (partisi == 0 ? terbaik.orde : 0);
                bitResidual += nilaiPartisi(terbaik.zigzag, pos, jumlah, param, partisi);
                paramMaks = Math.max(paramMaks, param[partisi]);
                pos += jumlah;
            }
            int bitParam = paramMaks > 14 ? 5 : 4;
            long total = 8L + (long) terbaik.orde * bit + 2 + 4
                    + (long) jumlahPartisi * bitParam + bitResidual;
            if (total < terbaik.totalBit) {
                terbaik.ordePartisi = po;
                terbaik.parameter = param;
                terbaik.totalBit = total;
            }
        }
        return terbaik;
    }

    /** Residual fixed predictor, langsung di-zigzag jadi tak bertanda. */
    static int[] residualZigzag(int[] kanal, int awal, int n, int orde) {
        // Koefisien binomial berganti tanda: r = sum (-1)^k C(orde,k) x[i-k].
        int[][] koef = {{1}, {1, -1}, {1, -2, 1}, {1, -3, 3, -1}, {1, -4, 6, -4, 1}};
        int[] k = koef[orde];
        int[] u = new int[n - orde];
        for (int i = orde; i < n; i++) {
            long r = 0;
            for (int j = 0; j <= orde; j++) r += (long) k[j] * kanal[awal + i - j];
            u[i - orde] = (int) (r >= 0 ? 2 * r : -2 * r - 1);
        }
        return u;
    }

    /**
     * Cari parameter Rice termurah untuk satu partisi dan kembalikan
     * jumlah bit residualnya (tanpa bit parameter itu sendiri).
     */
    static long nilaiPartisi(int[] u, int awal, int jumlah, int[] paramKeluar, int indeks) {
        if (jumlah <= 0) { paramKeluar[indeks] = 0; return 0; }
        long jumlahU = 0;
        for (int i = 0; i < jumlah; i++) jumlahU += u[awal + i] & 0xFFFFFFFFL;
        double rata = (double) jumlahU / jumlah;
        int tengah = rata <= 1 ? 0 : (int) Math.round(Math.log(rata) / Math.log(2));
        int dari = Math.max(0, tengah - 2), sampai = Math.min(30, tengah + 2);
        long[] biaya = new long[sampai - dari + 1];
        for (int i = 0; i < jumlah; i++) {
            long v = u[awal + i] & 0xFFFFFFFFL;
            for (int p = dari; p <= sampai; p++)
                biaya[p - dari] += (v >> p) + 1 + p;
        }
        int paramTerbaik = dari;
        for (int p = dari + 1; p <= sampai; p++)
            if (biaya[p - dari] < biaya[paramTerbaik - dari]) paramTerbaik = p;
        paramKeluar[indeks] = paramTerbaik;
        return biaya[paramTerbaik - dari];
    }

    // ---------- CRC FLAC ----------

    static final int[] TABEL_CRC8 = buatTabelCrc8();
    static int[] buatTabelCrc8() {
        int[] t = new int[256];
        for (int i = 0; i < 256; i++) {
            int c = i;
            for (int j = 0; j < 8; j++)
                c = (c & 0x80) != 0 ? ((c << 1) ^ 0x07) & 0xFF : (c << 1) & 0xFF;
            t[i] = c;
        }
        return t;
    }
    static int crc8(byte[] b, int panjang) {
        int c = 0;
        for (int i = 0; i < panjang; i++) c = TABEL_CRC8[c ^ (b[i] & 0xFF)];
        return c;
    }

    static final int[] TABEL_CRC16 = buatTabelCrc16();
    static int[] buatTabelCrc16() {
        int[] t = new int[256];
        for (int i = 0; i < 256; i++) {
            int c = i << 8;
            for (int j = 0; j < 8; j++)
                c = (c & 0x8000) != 0 ? ((c << 1) ^ 0x8005) & 0xFFFF : (c << 1) & 0xFFFF;
            t[i] = c;
        }
        return t;
    }
    static int crc16(byte[] b, int panjang) {
        int c = 0;
        for (int i = 0; i < panjang; i++)
            c = ((c << 8) ^ TABEL_CRC16[((c >> 8) ^ b[i]) & 0xFF]) & 0xFFFF;
        return c;
    }

    // ================= AIFF / AIFC =================

    /**
     * Enkode AIFF stereo big-endian. bit 8/16/24/32 PCM (8-bit signed),
     * bit -32 float32 dan -64 float64 sebagai AIFC fl32/fl64.
     */
    public static byte[] enkodeAiff(float[] pcmStereo, int fs, int bit) {
        if (bit != 8 && bit != 16 && bit != 24 && bit != 32 && bit != -32 && bit != -64)
            throw new IllegalArgumentException(
                    "AIFF hanya bit 8/16/24/32/-32/-64, bukan " + bit);
        if (fs <= 0)
            throw new IllegalArgumentException("Sample rate AIFF tidak sah: " + fs);
        boolean aifc = bit < 0;
        int bitNyata = Math.abs(bit);
        int totalFrame = jumlahFrame(pcmStereo);
        int bytePerSampel = bitNyata / 8;
        long panjangData = (long) totalFrame * 2 * bytePerSampel;

        // Isi COMM.
        ByteArrayOutputStream comm = new ByteArrayOutputStream();
        be16(comm, 2);                 // kanal
        be32(comm, totalFrame);        // jumlah frame sampel
        be16(comm, bitNyata);          // bit per sampel
        byte[] rate = extended80(fs);
        comm.write(rate, 0, 10);
        if (aifc) {
            String tipe = bit == -32 ? "fl32" : "fl64";
            String nama = bit == -32 ? "Float 32" : "Float 64";
            tulisAscii(comm, tipe);
            comm.write(nama.length()); // nama Pascal: panjang lalu isi
            tulisAscii(comm, nama);
            if ((1 + nama.length()) % 2 != 0) comm.write(0);
        }
        byte[] isiComm = comm.toByteArray();

        long ukuranForm = 4 // "AIFF"/"AIFC"
                + (aifc ? 8 + 4 : 0)              // FVER
                + 8 + isiComm.length              // COMM
                + 8 + 8 + panjangData             // SSND + offset/blockSize + data
                + (panjangData % 2);              // byte padding bila ganjil

        ByteArrayOutputStream o = new ByteArrayOutputStream();
        tulisAscii(o, "FORM");
        be32(o, ukuranForm);
        tulisAscii(o, aifc ? "AIFC" : "AIFF");
        if (aifc) {
            tulisAscii(o, "FVER");
            be32(o, 4);
            be32(o, 0xA2805140L); // versi AIFC 1
        }
        tulisAscii(o, "COMM");
        be32(o, isiComm.length);
        o.write(isiComm, 0, isiComm.length);
        tulisAscii(o, "SSND");
        be32(o, 8 + panjangData);
        be32(o, 0); // offset
        be32(o, 0); // blockSize
        for (int i = 0; i < totalFrame * 2; i++) {
            float v = sampel(pcmStereo, i);
            if (bit == -32) {
                double c = Math.max(-1, Math.min(1, v));
                be32(o, Float.floatToIntBits((float) c) & 0xFFFFFFFFL);
            } else if (bit == -64) {
                double c = Math.max(-1, Math.min(1, v));
                long l = Double.doubleToLongBits(c);
                for (int b = 7; b >= 0; b--) o.write((int) (l >> (8 * b)) & 0xFF);
            } else {
                long s = kuantisasi(v, bit);
                for (int b = bytePerSampel - 1; b >= 0; b--)
                    o.write((int) (s >> (8 * b)) & 0xFF);
            }
        }
        if (panjangData % 2 != 0) o.write(0);
        return o.toByteArray();
    }

    /** Sample rate sebagai extended float 80-bit big-endian. */
    static byte[] extended80(double nilai) {
        byte[] b = new byte[10];
        if (nilai == 0) return b;
        long bitDouble = Double.doubleToLongBits(nilai);
        int tanda = (int) (bitDouble >>> 63);
        int eksponen = (int) ((bitDouble >>> 52) & 0x7FF) - 1023 + 16383;
        long mantissa = (1L << 63) | ((bitDouble & 0xFFFFFFFFFFFFFL) << 11);
        b[0] = (byte) ((tanda << 7) | (eksponen >> 8));
        b[1] = (byte) eksponen;
        for (int i = 0; i < 8; i++) b[2 + i] = (byte) (mantissa >> (56 - 8 * i));
        return b;
    }

    static void tulisAscii(ByteArrayOutputStream o, String s) {
        byte[] b = s.getBytes(StandardCharsets.US_ASCII);
        o.write(b, 0, b.length);
    }
    static void be16(ByteArrayOutputStream o, int v) {
        o.write((v >> 8) & 0xFF); o.write(v & 0xFF);
    }
    static void be32(ByteArrayOutputStream o, long v) {
        for (int i = 3; i >= 0; i--) o.write((int) (v >> (8 * i)) & 0xFF);
    }

    // ---------- penulis bit (MSB dulu) ----------

    static final class PenulisBit {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        int acc = 0, n = 0; // bit yang belum genap satu byte

        void tulis(long nilai, int bit) {
            for (int i = bit - 1; i >= 0; i--) {
                acc = (acc << 1) | (int) ((nilai >> i) & 1);
                if (++n == 8) { out.write(acc); acc = 0; n = 0; }
            }
        }

        /** Kode unary Rice: q bit nol lalu satu bit satu. */
        void tulisUnary(long q) {
            while (q > 0) {
                if (n == 0 && q >= 8) {
                    long byteNol = q / 8;
                    for (long i = 0; i < byteNol; i++) out.write(0);
                    q -= byteNol * 8;
                } else {
                    tulis(0, 1);
                    q--;
                }
            }
            tulis(1, 1);
        }

        void sejajarkan() {
            if (n > 0) { out.write(acc << (8 - n)); acc = 0; n = 0; }
        }

        /** Byte yang sudah tertulis; hanya sah saat sejajar byte. */
        byte[] sampaiKini() {
            if (n != 0) throw new IllegalStateException("belum sejajar byte");
            return out.toByteArray();
        }

        byte[] selesai() {
            sejajarkan();
            return out.toByteArray();
        }
    }
}
