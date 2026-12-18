package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * ATRAC Advanced Lossless inti ATRAC3/ATRAC3+ (OMA
 * codec 34/33) tulisan sendiri: chunk BLK berisi
 * bingkai inti (didekode MesinAtrac3/MesinAtrac3Plus)
 * plus paket koreksi lossless.
 * Koreksi diurai di sini (plain 16-bit, atau prediktor
 * dua-tap/orde-8 + Rice per partisi, dekolerasi L/R)
 * dan ditambahkan sebagai bilangan 16-bit melingkar ke
 * bunyi inti. Chunk pertama hanya memulai dekoder inti
 * dan keluarannya dibuang; koreksi chunk n milik
 * bingkai inti n. Koreksi yang tidak terurai membuat
 * bunyi inti dibunyikan apa adanya dan nama format
 * menyebutnya. Prediktor orde-8 belum terbukti sampel
 * nyata: tabel sinusnya dibangkitkan
 * floor(1024*sin(pi*i/64)) sesuai rentang 0..1022
 * keterangan formatnya.
 */
final class MesinAtracAl {
    private MesinAtracAl() {}

    private static final class Chunk {
        byte[] inti;
        byte[] koreksi; // null pada chunk pertama
        int sampel;
        boolean terakhir;
    }

    /**
     * Dekode data bunyi OMA codec 33/34. kepalaEa3 adalah
     * 96 byte kepala EA3; byte 48 id inti (0 ATRAC3,
     * 1 ATRAC3+), 49-51 kata parameter inti (paket, laju,
     * kanal/joint-stereo).
     */
    static MesinDekodePcm.Hasil dekode(byte[] kepalaEa3, byte[] data)
            throws IOException {
        int paramInti = ((kepalaEa3[49] & 0xFF) << 16)
                | ((kepalaEa3[50] & 0xFF) << 8)
                | (kepalaEa3[51] & 0xFF);
        boolean plus = (kepalaEa3[48] & 0xFF) == 1
                || (kepalaEa3[32] & 0xFF) == 33;
        int paketInti = (paramInti & 0x3FF) * 8 + (plus ? 8 : 0);
        int[] laju = {32000, 44100, 48000, 88200, 96000};
        int idxLaju = (paramInti >> 13) & 7;
        int fs = idxLaju < laju.length ? laju[idxLaju] : 44100;
        boolean joint = ((paramInti >> 17) & 1) != 0;
        int kanal = plus ? new int[]{0, 1, 2, 3, 4, 6, 7, 8}[
                (paramInti >> 10) & 7] : 2;
        int sampelBingkai = plus ? 2048 : 1024;
        if (paketInti <= 0 || kanal <= 0)
            throw new IOException("ATRAC Advanced Lossless "
                    + "tanpa ukuran paket inti yang dikenal");
        List<Chunk> chunk = uraiChunk(data, paketInti);
        if (chunk.isEmpty())
            throw new IOException("ATRAC Advanced Lossless "
                    + "tanpa chunk BLK");
        ByteArrayOutputStream inti = new ByteArrayOutputStream();
        for (Chunk c : chunk) inti.write(c.inti, 0, c.inti.length);
        MesinDekodePcm.Hasil hasilInti = plus
                ? MesinAtrac3Plus.dekode(inti.toByteArray(), 0,
                        inti.size(), kanal, fs, paketInti,
                        "OMA ATRAC3+")
                : MesinAtrac3.dekode(inti.toByteArray(), 0,
                        inti.size(), 2, fs, paketInti, joint,
                        false, "OMA ATRAC3");
        float[] pcmInti = hasilInti.pcm;
        int bingkai = Math.min(chunk.size(),
                pcmInti.length / (sampelBingkai * 2));
        boolean koreksiDiterapkan = chunk.size() > 1;
        // Keluaran mulai bingkai inti kedua; chunk terakhir
        // dipotong ke jumlah sampel ekornya.
        int sampelKeluar = 0;
        for (int i = 1; i < bingkai; i++)
            sampelKeluar += i == bingkai - 1
                    && chunk.get(i).terakhir
                    && chunk.get(i).sampel > 0
                    && chunk.get(i).sampel < sampelBingkai
                    ? chunk.get(i).sampel : sampelBingkai;
        if (bingkai <= 1) sampelKeluar = Math.min(sampelBingkai,
                pcmInti.length / 2);
        float[] keluar = new float[sampelKeluar * 2];
        int posKeluar = 0;
        for (int i = bingkai <= 1 ? 0 : 1; i < bingkai; i++) {
            int sampel = i == bingkai - 1 && bingkai > 1
                    && chunk.get(i).terakhir
                    && chunk.get(i).sampel > 0
                    && chunk.get(i).sampel < sampelBingkai
                    ? chunk.get(i).sampel : sampelBingkai;
            int[][] koreksi = null;
            if (chunk.get(i).koreksi != null && kanal == 2) {
                try {
                    koreksi = uraiKoreksi(chunk.get(i).koreksi,
                            sampelBingkai);
                } catch (Exception e) {
                    koreksiDiterapkan = false;
                }
            }
            for (int n = 0; n < sampel; n++) {
                for (int ch = 0; ch < 2; ch++) {
                    float v = pcmInti[(i * sampelBingkai + n) * 2
                            + ch];
                    if (koreksi != null) {
                        int jumlah = Math.round(v * 32768)
                                + koreksi[ch][n];
                        jumlah = (short) jumlah; // melingkar 16-bit
                        v = jumlah / 32768f;
                    }
                    keluar[posKeluar++] = v;
                }
            }
        }
        MesinDekodePcm.Hasil h = new MesinDekodePcm.Hasil();
        h.pcm = keluar;
        h.fs = fs;
        h.kanalAsli = kanal;
        h.format = "OMA ATRAC Advanced Lossless (inti ATRAC3"
                + (plus ? "+" : "")
                + (koreksiDiterapkan ? " + koreksi" :
                        "; koreksi tidak diterapkan") + ")";
        return h;
    }

    private static List<Chunk> uraiChunk(byte[] data, int paketInti)
            throws IOException {
        List<Chunk> hasil = new ArrayList<>();
        int pos = 0;
        while (pos + 24 <= data.length) {
            if (data[pos] == 0 && data[pos + 1] == 0
                    && data[pos + 2] == 0) break;
            if (!MesinDekodePcm.teks(data, pos, "BLK"))
                throw new IOException("Chunk ATRAC Advanced "
                        + "Lossless tanpa tanda BLK di byte " + pos);
            int padding = data[pos + 3] & 0xFF;
            int ukuran = MesinDekodePcm.be16(data, pos + 4);
            int sampelMentah = MesinDekodePcm.be16(data, pos + 12);
            int isi = pos + 24;
            int isiAkhir = Math.min(data.length, isi + ukuran);
            if (isiAkhir - isi < paketInti) break;
            Chunk c = new Chunk();
            c.inti = java.util.Arrays.copyOfRange(data, isi,
                    isi + paketInti);
            int koreksiAkhir = Math.max(isi + paketInti,
                    isiAkhir - padding);
            if (!hasil.isEmpty() && koreksiAkhir > isi + paketInti)
                c.koreksi = java.util.Arrays.copyOfRange(data,
                        isi + paketInti, koreksiAkhir);
            c.sampel = sampelMentah & 0x7FFF;
            c.terakhir = (sampelMentah & 0x8000) != 0;
            hasil.add(c);
            pos = isi + ukuran;
        }
        return hasil;
    }

    /** Pembaca bit MSB paket koreksi. */
    private static final class Bit {
        final byte[] b;
        int p;

        Bit(byte[] b) { this.b = b; }

        int ambil(int n) throws IOException {
            if (p + n > b.length * 8)
                throw new IOException("Paket koreksi AAL terpotong");
            int v = 0;
            for (int i = 0; i < n; i++) {
                v = (v << 1) | ((b[p >> 3] >> (7 - (p & 7))) & 1);
                p++;
            }
            return v;
        }
    }

    /**
     * Urai paket koreksi menjadi [2][sampel] bilangan
     * bertanda. Coding 1: sampel plain 16-bit kiri lalu
     * kanan. Coding 0: dua sinyal terkode dengan prediktor
     * dan Rice, lalu dekolerasi.
     */
    static int[][] uraiKoreksi(byte[] paket, int sampel)
            throws IOException {
        Bit br = new Bit(paket);
        br.ambil(1); // cadangan
        int kodeKanal = br.ambil(2);
        if (kodeKanal != 2)
            throw new IOException("Koreksi AAL bukan dua kanal: "
                    + kodeKanal);
        int coding = br.ambil(2);
        int[][] hasil = new int[2][sampel];
        if (coding == 1) {
            for (int kanal = 0; kanal < 2; kanal++)
                for (int n = 0; n < sampel; n++)
                    hasil[kanal][n] = (short) br.ambil(16);
            return hasil;
        }
        if (coding != 0)
            throw new IOException("Coding koreksi AAL tidak "
                    + "dikenal: " + coding);
        int dekolerasi = br.ambil(2);
        int[][] sinyal = new int[2][];
        for (int s = 0; s < 2; s++)
            sinyal[s] = uraiSinyal(br, sampel);
        switch (dekolerasi) {
            case 0:
                hasil[0] = sinyal[0];
                hasil[1] = sinyal[1];
                break;
            case 1: // kiri dan (kiri-kanan)
                hasil[0] = sinyal[0];
                for (int n = 0; n < sampel; n++)
                    hasil[1][n] = (short) (sinyal[0][n]
                            - sinyal[1][n]);
                break;
            case 2: // kanan dan (kiri-kanan)
                hasil[1] = sinyal[0];
                for (int n = 0; n < sampel; n++)
                    hasil[0][n] = (short) (sinyal[0][n]
                            + sinyal[1][n]);
                break;
            default:
                throw new IOException("Dekolerasi koreksi AAL "
                        + "tidak dikenal: " + dekolerasi);
        }
        return hasil;
    }

    private static final int[] KOEF_PREDIKSI =
            {0, 32, 28, 16, 0, -16, -28, -32};

    /** Satu sinyal terkode: prediktor + Rice per partisi. */
    private static int[] uraiSinyal(Bit br, int sampel)
            throws IOException {
        int mode = br.ambil(4);
        int[] koef8 = mode == 8 ? bacaKoefOrde8(br) : null;
        if (mode > 8)
            throw new IOException("Mode prediktor koreksi AAL "
                    + "tidak dikenal: " + mode);
        int partisi = br.ambil(2) + 1;
        int[] residu = new int[sampel];
        int perPartisi = sampel / partisi;
        for (int p = 0; p < partisi; p++) {
            int awal = p * perPartisi;
            int jumlah = p == partisi - 1
                    ? sampel - awal : perPartisi;
            int k = br.ambil(5);
            if (k > 15)
                throw new IOException("Parameter Rice koreksi "
                        + "AAL tidak sah: " + k);
            int[] kuosien = new int[jumlah];
            for (int i = 0; i < jumlah; i++)
                kuosien[i] = bacaKuosienRice(br);
            for (int i = 0; i < jumlah; i++) {
                int u = (kuosien[i] << k) | br.ambil(k);
                residu[awal + i] = (u & 1) != 0
                        ? -(u + 1) / 2 : u / 2;
            }
        }
        int[] keluar = new int[sampel];
        for (int n = 0; n < sampel; n++) {
            int prediksi = 0;
            if (mode >= 1 && mode <= 7) {
                int sebelum = n > 0 ? keluar[n - 1] : 0;
                int sebelum2 = n > 1 ? keluar[n - 2] : 0;
                prediksi = (KOEF_PREDIKSI[mode] * sebelum
                        - 16 * sebelum2 + 8) >> 4;
            } else if (koef8 != null) {
                long jumlah = 512;
                for (int i = 0; i < 8 && i < n; i++)
                    jumlah += (long) koef8[i] * keluar[n - 1 - i];
                prediksi = (int) (jumlah >> 10);
            }
            keluar[n] = (short) (prediksi + residu[n]);
        }
        return keluar;
    }

    /**
     * Koefisien prediktor orde-8: dua kode refleksi
     * 11-bit (nilai dikurangi 1023, atau 1024 bila
     * >=1024), lalu enam kode 6-bit lewat tabel sinus
     * 32 entri (kode <32 negatif entri 31-kode, kode
     * >=32 entri kode-32). Nilai refleksi menjadi
     * koefisien lewat rekursi step-up, pembulatan
     * tambah 512 geser 10.
     */
    private static int[] bacaKoefOrde8(Bit br)
            throws IOException {
        int[] refleksi = new int[8];
        for (int i = 0; i < 2; i++) {
            int v = br.ambil(11);
            refleksi[i] = v >= 1024 ? v - 1024 : v - 1023;
        }
        for (int i = 2; i < 8; i++) {
            int kode = br.ambil(6);
            refleksi[i] = kode < 32
                    ? -sinusAal(31 - kode) : sinusAal(kode - 32);
        }
        int[] koef = new int[8];
        for (int m = 0; m < 8; m++) {
            int[] baru = new int[8];
            for (int i = 0; i < m; i++)
                baru[i] = koef[i] + (int) (((long) refleksi[m]
                        * koef[m - 1 - i] + 512) >> 10);
            baru[m] = refleksi[m];
            koef = baru;
        }
        return koef;
    }

    private static int sinusAal(int i) {
        return (int) Math.floor(
                1024 * Math.sin(Math.PI * i / 64));
    }

    /**
     * Kuosien Rice AAL: bit yang cocok dengan pola
     * 0,1,0,1,... dihitung; sesudah 15 bit cocok, bit
     * berikutnya 0 lalu 16 bit kuosien plain (pelarian).
     */
    private static int bacaKuosienRice(Bit br) throws IOException {
        int cocok = 0;
        while (true) {
            int bit = br.ambil(1);
            int pola = cocok & 1;
            if (bit != pola) return cocok;
            cocok++;
            if (cocok == 15) {
                int berikut = br.ambil(1);
                if (berikut != 0)
                    throw new IOException("Pelarian Rice koreksi "
                            + "AAL rusak");
                return br.ambil(16);
            }
        }
    }
}
