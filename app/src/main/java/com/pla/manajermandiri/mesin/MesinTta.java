package com.pla.manajermandiri.mesin;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;

/**
 * Enkoder TTA (True Audio, TTA1) tulisan sendiri dari nol.
 * Rantai persis formatnya: dekorelasi kanal (samping + tengah),
 * prediktor tetap orde satu, filter hibrida adaptif 8 tap
 * sign-sign LMS, lalu kode Rice dua parameter (k0/k1) per kanal.
 * Frame mandiri sepanjang 256*fs/245 sampel, kepala + tabel seek
 * + CRC-32 per bagian. Lossless: PCM 16/24-bit kembali persis.
 */
public final class MesinTta extends MesinEksporBantu {
    private MesinTta() {}

    private static long geser1(int k) {
        return k >= 32 ? 0xFFFFFFFFL : (1L << k);
    }

    /** Keadaan satu kanal: filter hibrida + prediktor + Rice. */
    private static final class Kanal {
        final int shift;
        final int[] qm = new int[8];
        final int[] dl = new int[8];
        final int[] dx = new int[8];
        int err = 0;        // nilai v sebelumnya
        int prediktor = 0;  // hasil d sebelumnya
        int k0 = 10, k1 = 10;
        long sum0 = 1L << 14, sum1 = 1L << 14;

        Kanal(int bit) { shift = bit == 16 ? 9 : 10; }

        /** d (hasil dekorelasi) -> v (yang dikode Rice). */
        int enkodeNilai(int d) {
            int ramal = (int) (((long) prediktor * 31) >> 5);
            int y = d - ramal;
            prediktor = d;
            // 1. Adaptasi bobot oleh tanda err sebelumnya.
            if (err < 0) for (int i = 0; i < 8; i++) qm[i] -= dx[i];
            else if (err > 0) for (int i = 0; i < 8; i++) qm[i] += dx[i];
            // 2. Jumlah filter.
            int sum = 1 << (shift - 1);
            for (int i = 0; i < 8; i++) sum += dl[i] * qm[i];
            // 3. Geser dx/dl bawah, dx atas dari dl lama.
            int[] dlLama = dl.clone();
            int[] dxLama = dx.clone();
            for (int i = 0; i < 4; i++) { dx[i] = dxLama[i + 1]; dl[i] = dlLama[i + 1]; }
            dx[4] = dlLama[4] >= 0 ? 1 : -1;
            dx[5] = dlLama[5] >= 0 ? 2 : -2;
            dx[6] = dlLama[6] >= 0 ? 2 : -2;
            dx[7] = dlLama[7] >= 0 ? 4 : -4;
            // 4-5. Nilai terkode.
            int v = y - (sum >> shift);
            err = v;
            // 6. Garis tunda dari y.
            dl[4] = -dlLama[5];
            dl[5] = -dlLama[6];
            dl[6] = y - dlLama[7];
            dl[7] = y;
            dl[5] += dl[6];
            dl[4] += dl[5];
            return v;
        }

        private void perbarui(long nilai, boolean kedua) {
            if (kedua) {
                sum1 = (sum1 + nilai - (sum1 >> 4)) & 0xFFFFFFFFL;
                if (k1 > 0 && sum1 < geser1(k1 + 4)) k1--;
                else if (sum1 > geser1(k1 + 5)) k1++;
            } else {
                sum0 = (sum0 + nilai - (sum0 >> 4)) & 0xFFFFFFFFL;
                if (k0 > 0 && sum0 < geser1(k0 + 4)) k0--;
                else if (sum0 > geser1(k0 + 5)) k0++;
            }
        }

        void tulisRice(BitLsb w, int v) {
            long x = v > 0 ? 2L * v - 1 : -2L * v;
            long batas = geser1(k0);
            if (x < batas) {
                w.tulisSatu(0);
                w.tulis(x, k0);
                perbarui(x, false);
            } else {
                long y = x - batas;
                long unary = 1 + (y >> k1);
                for (long i = 0; i < unary; i++) w.tulisSatu(1);
                w.tulisSatu(0);
                w.tulis(y & ((1L << k1) - 1), k1);
                perbarui(y, true);
                perbarui(x, false);
            }
        }
    }

    /** Enkode PCM stereo menjadi berkas .tta utuh. */
    public static byte[] enkode(float[] pcmStereo, int fs, int bit) {
        periksa(pcmStereo, fs);
        if (bit != 16 && bit != 24)
            throw new IllegalArgumentException(
                    "TTA hanya 16/24-bit, bukan " + bit);
        int total = jumlahFrame(pcmStereo);
        int panjangFrame = Math.max(1, 256 * fs / 245);
        List<byte[]> frameFrame = new ArrayList<>();
        for (int awal = 0; awal < total; awal += panjangFrame) {
            int n = Math.min(panjangFrame, total - awal);
            Kanal[] kanal = {new Kanal(bit), new Kanal(bit)};
            BitLsb w = new BitLsb();
            for (int i = 0; i < n; i++) {
                int l = (int) kuantisasi(sampel(pcmStereo, (awal + i) * 2), bit);
                int r = (int) kuantisasi(sampel(pcmStereo, (awal + i) * 2 + 1), bit);
                int d0 = r - l;
                int d1 = r - d0 / 2;
                kanal[0].tulisRice(w, kanal[0].enkodeNilai(d0));
                kanal[1].tulisRice(w, kanal[1].enkodeNilai(d1));
            }
            byte[] isi = w.selesai();
            CRC32 crc = new CRC32();
            crc.update(isi);
            ByteArrayOutputStream f = new ByteArrayOutputStream();
            f.write(isi, 0, isi.length);
            le32(f, crc.getValue());
            frameFrame.add(f.toByteArray());
        }
        if (frameFrame.isEmpty()) { // audio kosong: satu frame senyap 1 sampel
            return enkode(new float[2], fs, bit);
        }
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        ByteArrayOutputStream kepala = new ByteArrayOutputStream();
        ascii(kepala, "TTA1");
        le16(kepala, 1);        // format sederhana
        le16(kepala, 2);        // kanal
        le16(kepala, bit);
        le32(kepala, fs);
        le32(kepala, total);
        byte[] kb = kepala.toByteArray();
        o.write(kb, 0, kb.length);
        CRC32 crcKepala = new CRC32();
        crcKepala.update(kb);
        le32(o, crcKepala.getValue());
        ByteArrayOutputStream seek = new ByteArrayOutputStream();
        for (byte[] f : frameFrame) le32(seek, f.length);
        byte[] sb = seek.toByteArray();
        o.write(sb, 0, sb.length);
        CRC32 crcSeek = new CRC32();
        crcSeek.update(sb);
        le32(o, crcSeek.getValue());
        for (byte[] f : frameFrame) o.write(f, 0, f.length);
        return o.toByteArray();
    }

    /** Enkode TTA bertahap: frame ditulis ke berkas sementara,
     *  kepala+tabel seek sesudah ukuran frame diketahui. */
    public static void enkodeAliran(MesinSumberPcm.Sumber sumber, int fs,
            int bit, File tujuan, MesinSumberPcm.Kemajuan kemajuan)
            throws IOException {
        periksa(sumber, fs);
        if (bit != 16 && bit != 24)
            throw new IllegalArgumentException("TTA hanya 16/24-bit, bukan " + bit);
        long total = sumber.totalFrame();
        if (total == 0) {
            enkodeAliran(MesinSumberPcm.dariArray(new float[2]), fs, bit,
                    tujuan, kemajuan);
            return;
        }
        int panjangFrame = Math.max(1, 256 * fs / 245);
        File sementara = new File(tujuan.getParentFile(),
                tujuan.getName() + ".bingkai");
        java.util.List<Long> ukuran = new java.util.ArrayList<>();
        try {
            try (OutputStream o = new BufferedOutputStream(
                    new FileOutputStream(sementara), 65536)) {
                float[] buf = new float[panjangFrame * 2];
                long pos = 0;
                while (pos < total) {
                    int n = (int) Math.min(panjangFrame, total - pos);
                    sumber.baca(pos, buf, n);
                    Kanal[] kanal = {new Kanal(bit), new Kanal(bit)};
                    BitLsb w = new BitLsb();
                    for (int i = 0; i < n; i++) {
                        int l = (int) kuantisasi(buf[i * 2], bit);
                        int r = (int) kuantisasi(buf[i * 2 + 1], bit);
                        int d0 = r - l;
                        int d1 = r - d0 / 2;
                        kanal[0].tulisRice(w, kanal[0].enkodeNilai(d0));
                        kanal[1].tulisRice(w, kanal[1].enkodeNilai(d1));
                    }
                    byte[] isi = w.selesai();
                    java.util.zip.CRC32 crc = new java.util.zip.CRC32();
                    crc.update(isi);
                    o.write(isi);
                    ByteArrayOutputStream ekor = new ByteArrayOutputStream();
                    le32(ekor, crc.getValue());
                    o.write(ekor.toByteArray());
                    ukuran.add((long) isi.length + 4);
                    pos += n;
                    if (kemajuan != null)
                        kemajuan.lapor((int) (pos * 100 / total));
                }
            }
            try (OutputStream o = new BufferedOutputStream(
                    new FileOutputStream(tujuan), 65536)) {
                ByteArrayOutputStream kepala = new ByteArrayOutputStream();
                ascii(kepala, "TTA1");
                le16(kepala, 1); le16(kepala, 2); le16(kepala, bit);
                le32(kepala, fs); le32(kepala, total);
                byte[] kb = kepala.toByteArray();
                o.write(kb);
                java.util.zip.CRC32 crcKepala = new java.util.zip.CRC32();
                crcKepala.update(kb);
                ByteArrayOutputStream tmp = new ByteArrayOutputStream();
                le32(tmp, crcKepala.getValue());
                ByteArrayOutputStream seek = new ByteArrayOutputStream();
                for (long u : ukuran) le32(seek, u);
                byte[] sb = seek.toByteArray();
                tmp.write(sb, 0, sb.length);
                java.util.zip.CRC32 crcSeek = new java.util.zip.CRC32();
                crcSeek.update(sb);
                le32(tmp, crcSeek.getValue());
                o.write(tmp.toByteArray());
                try (java.io.InputStream in = new java.io.BufferedInputStream(
                        new FileInputStream(sementara), 65536)) {
                    byte[] salin = new byte[65536]; int n;
                    while ((n = in.read(salin)) > 0) o.write(salin, 0, n);
                }
            }
        } finally {
            if (sementara.exists() && !sementara.delete())
                sementara.deleteOnExit();
        }
    }
}
