package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/**
 * Enkoder WavPack lossless tulisan sendiri dari nol. Per blok
 * (16384 sampel) dicoba beberapa konfigurasi dekorelasi dan
 * yang hasil entropinya terkecil yang dipakai: term 18
 * (ramalan (3*s0-s1)/2), term 17 (2*s0-s1), term 1 (s0),
 * gabungan dua pass, masing-masing mandiri per kanal atau
 * joint stereo (selisih + tengah). Entropinya median adaptif
 * tiga zona baku WavPack (ones_count berpasangan, kode biner
 * terpotong, bit tanda, escape unary 16 + gamma, dan run nol
 * sungguhan saat median runtuh). PCM kembali sama persis.
 */
public final class MesinWavpack extends MesinEksporBantu {
    private MesinWavpack() {}

    private static final int[] LAJU_BAKU = {6000, 8000, 9600, 11025,
            12000, 16000, 22050, 24000, 32000, 44100, 48000, 64000,
            88200, 96000, 192000};
    private static final int[] DIV = {128, 64, 32};

    /** Enkode PCM stereo menjadi WavPack utuh (16/24-bit). */
    public static byte[] enkode(float[] pcmStereo, int fs, int bit) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try { enkodeAliran(MesinSumberPcm.dariArray(pcmStereo), fs, bit, o, null); }
        catch (IOException e) { throw new RuntimeException(e); }
        return o.toByteArray();
    }
    public static void enkodeAliran(MesinSumberPcm.Sumber pcmStereo, int fs,
            int bit, File tujuan, MesinSumberPcm.Kemajuan k) throws IOException {
        try (OutputStream o = new BufferedOutputStream(new FileOutputStream(tujuan), 65536)) {
            enkodeAliran(pcmStereo, fs, bit, o, k);
        }
    }
    public static void enkodeAliran(MesinSumberPcm.Sumber pcmStereo, int fs,
            int bit, OutputStream hasil, MesinSumberPcm.Kemajuan kemajuan)
            throws IOException {
        periksa(pcmStereo, fs);
        if (bit != 16 && bit != 24) throw new IllegalArgumentException(
                "WavPack hanya 16/24-bit, bukan " + bit);
        long total = jumlahFrame(pcmStereo);
        int perBlok = 16384;
        long awal = 0;
        do {
            int n = (int) Math.min(perBlok, Math.max(0, total - awal));
            byte[] blok = blok(pcmStereo, fs, bit, total, awal, n);
            hasil.write(blok, 0, blok.length);
            awal += n;
            if (kemajuan != null && total > 0)
                kemajuan.lapor((int) (awal * 100 / total));
        } while (awal < total);
    }

    /** Konfigurasi dekorelasi yang dicoba per blok. */
    private static final int[][] KONFIG = {{18}, {1}, {17},
            {18, 1}, {1, 18}, {17, 1}};

    private static byte[] blok(MesinSumberPcm.Sumber pcm, int fs, int bit,
                               long total, long awal, int n) {
        long[][] lr = new long[2][n];
        int crc = 0xFFFFFFFF;
        for (int i = 0; i < n; i++) {
            lr[0][i] = kuantisasi(sampel(pcm, (awal + i) * 2), bit);
            lr[1][i] = kuantisasi(sampel(pcm, (awal + i) * 2 + 1), bit);
            crc = (int) (crc * 9L + lr[0][i] * 3 + lr[1][i]);
        }
        // Coba tiap konfigurasi (mandiri dan joint stereo),
        // pakai aliran entropi terkecil.
        byte[] aliranTerbaik = null;
        int[] termTerbaik = KONFIG[0];
        boolean jointTerbaik = false;
        int eksponenTerbaik = bit - 1;
        for (boolean joint : new boolean[]{false, true}) {
            long[][] masuk = new long[2][n];
            for (int i = 0; i < n; i++) {
                if (joint) {
                    masuk[0][i] = lr[0][i] - lr[1][i];
                    masuk[1][i] = (lr[0][i] + lr[1][i]) >> 1;
                } else {
                    masuk[0][i] = lr[0][i];
                    masuk[1][i] = lr[1][i];
                }
            }
            // Dekoder menolak nilai antara di luar rentang
            // sampel (mis. selisih joint stereo dua kali
            // amplitudo), jadi konfigurasi seperti itu dilewati.
            long batasNilai = 1L << (bit - 1);
            boolean masukSah = true;
            for (int ch = 0; ch < 2 && masukSah; ch++)
                for (long v : masuk[ch])
                    if (v > batasNilai || v < -batasNilai) {
                        masukSah = false;
                        break;
                    }
            if (!masukSah) continue;
            for (int[] term : KONFIG) {
                long[][] residu = residu(masuk, term, batasNilai);
                if (residu == null) continue;
                // Median awal dari rerata magnitudo residual:
                // lebar zona pertama (median/16) sekitar rerata.
                long jumlah = 0;
                for (int ch = 0; ch < 2; ch++)
                    for (long v : residu[ch]) jumlah += Math.abs(v);
                long rerata = n == 0 ? 0 : jumlah / (2L * n);
                // Eksponen median di bawah 8 belum terbukti
                // pemetaan metadata-nya, jadi batas bawah 8.
                int eksponen = 8;
                while (eksponen < bit - 1
                        && (1L << (eksponen + 3)) <= rerata)
                    eksponen++;
                for (int e : new int[]{eksponen, bit - 1}) {
                    byte[] aliran = entropi(residu, 1L << (e - 1));
                    if (aliranTerbaik == null
                            || aliran.length < aliranTerbaik.length) {
                        aliranTerbaik = aliran;
                        termTerbaik = term;
                        jointTerbaik = joint;
                        eksponenTerbaik = e;
                    }
                    if (e == bit - 1) break;
                }
            }
        }
        byte[] aliran = aliranTerbaik;
        if ((aliran.length & 1) != 0) {
            byte[] genap = new byte[aliran.length + 1];
            System.arraycopy(aliran, 0, genap, 0, aliran.length);
            aliran = genap;
        }

        // Sub-blok metadata + bitstream.
        ByteArrayOutputStream sub = new ByteArrayOutputStream();
        byte[] termByte = new byte[termTerbaik.length];
        for (int i = 0; i < termByte.length; i++)
            termByte[i] = (byte) (termTerbaik[i] + 5); // delta 0
        subBlok(sub, 0x02, termByte);
        byte[] bobot = new byte[termTerbaik.length * 2];
        java.util.Arrays.fill(bobot, (byte) 127); // bobot penuh
        subBlok(sub, 0x03, bobot);
        subBlok(sub, 0x04, new byte[termTerbaik.length * 8]);
        ByteArrayOutputStream ent = new ByteArrayOutputStream();
        for (int ch = 0; ch < 2; ch++)
            for (int k = 0; k < 3; k++) le16(ent, eksponenTerbaik << 8);
        subBlok(sub, 0x05, ent.toByteArray());
        int idxLaju = 15;
        for (int i = 0; i < LAJU_BAKU.length; i++)
            if (LAJU_BAKU[i] == fs) idxLaju = i;
        if (idxLaju == 15) {
            ByteArrayOutputStream lajuByte = new ByteArrayOutputStream();
            lajuByte.write(fs & 0xFF);
            lajuByte.write((fs >> 8) & 0xFF);
            lajuByte.write((fs >> 16) & 0xFF);
            subBlok(sub, 0x27, lajuByte.toByteArray());
        }
        subBlok(sub, 0x0A, aliran);

        int flags = (bit / 8 - 1) | 32 /* cross decorr */
                | (jointTerbaik ? 16 : 0) /* joint stereo */
                | 0x800 /* initial */ | 0x1000 /* final */
                | ((bit - 1) << 18) | (idxLaju << 23);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        ascii(o, "wvpk");
        le32(o, 24 + sub.size());
        le16(o, 0x407);
        o.write(0); o.write(0);
        le32(o, total);
        le32(o, awal);
        le32(o, n);
        le32(o, flags);
        le32(o, crc);
        byte[] sb = sub.toByteArray();
        o.write(sb, 0, sb.length);
        return o.toByteArray();
    }

    /** Residual sesudah pass-pass dekorelasi berurutan. */
    private static long[][] residu(long[][] masuk, int[] term,
                                   long batasNilai) {
        long[][] kini = masuk;
        for (int t : term) {
            long[][] keluar = new long[2][kini[0].length];
            for (int ch = 0; ch < 2; ch++) {
                long s0 = 0, s1 = 0;
                for (int i = 0; i < kini[ch].length; i++) {
                    long x = kini[ch][i];
                    long ramal = t == 18 ? (3 * s0 - s1) >> 1
                            : t == 17 ? 2 * s0 - s1 : s0;
                    keluar[ch][i] = x - ramal;
                    if (keluar[ch][i] > batasNilai
                            || keluar[ch][i] < -batasNilai)
                        return null;
                    s1 = s0;
                    s0 = x;
                }
            }
            kini = keluar;
        }
        return kini;
    }

    /** Entropi median adaptif WavPack untuk residual stereo. */
    private static byte[] entropi(long[][] residu, long medianAwal) {
        int n = residu[0].length;
        BitLsb w = new BitLsb();
        long[][] median = new long[2][3];
        for (int ch = 0; ch < 2; ch++)
            for (int k = 0; k < 3; k++) median[ch][k] = medianAwal;
        long[] nilai = new long[n * 2];
        for (int i = 0; i < n; i++) {
            nilai[i * 2] = residu[0][i];
            nilai[i * 2 + 1] = residu[1][i];
        }
        int[] ones = new int[n * 2];
        boolean[] onesSiap = new boolean[n * 2];
        boolean memegang = false; // count kini dijanjikan > 0
        boolean tanpaMedan = false; // count kini nol tanpa medan
        int lewatiRun = 0; // pasangan sesudah run: tanpa kode run
        int i = 0;
        while (i < nilai.length) {
            int ch = i & 1;
            if (!onesSiap[i]) {
                ones[i] = onesCount(median[ch], magnitudo(nilai[i]));
                onesSiap[i] = true;
            }
            if (lewatiRun > 0) lewatiRun--;
            else if (!memegang && !tanpaMedan
                    && median[0][0] <= 1 && median[1][0] <= 1) {
                // Median runtuh: dekoder menunggu kode run nol.
                int run = 0;
                // Run dihitung berpasangan mulai kanal kiri.
                if ((i & 1) == 0)
                    while (i + run * 2 + 1 < nilai.length
                            && nilai[i + run * 2] == 0
                            && nilai[i + run * 2 + 1] == 0) run++;
                // Sisakan pasangan terakhir untuk kata biasa,
                // supaya blok tidak berakhir tepat di run nol.
                if (run > 0 && i + run * 2 >= nilai.length) run--;
                if (run > 0) {
                    // Gamma memuat jumlah nilai nol (dua per
                    // pasangan); sesudah run semua median dekoder
                    // kembali nol dan pasangan berikut tanpa
                    // kode run.
                    tulisGamma(w, run * 2L);
                    for (int c = 0; c < 2; c++)
                        java.util.Arrays.fill(median[c], 0);
                    i += run * 2;
                    lewatiRun = 2;
                    continue;
                }
                tulisGamma(w, 0);
                median[0][0] = median[1][0] = 0;
                ones[i] = onesCount(median[ch], magnitudo(nilai[i]));
            }
            long[] rentang = rentang(median[ch], ones[i]);
            adaptasi(median[ch], ones[i]);
            if (tanpaMedan) {
                tanpaMedan = false;
            } else {
                boolean berikutAda = i + 1 < nilai.length;
                int onesBerikut = 0;
                if (berikutAda) {
                    int chB = (i + 1) & 1;
                    onesBerikut = onesCount(median[chB],
                            magnitudo(nilai[i + 1]));
                    ones[i + 1] = onesBerikut;
                    onesSiap[i + 1] = true;
                }
                int dasar = memegang ? ones[i] - 1 : ones[i];
                int medan = dasar * 2 + (onesBerikut > 0 ? 1 : 0);
                tulisMedanCount(w, medan);
                tanpaMedan = berikutAda && onesBerikut == 0;
                memegang = berikutAda && onesBerikut > 0;
            }
            tulisSisa(w, nilai[i], rentang[0], rentang[1]);
            i++;
        }
        // Bantalan dua byte nol: dekoder membaca satu bit
        // sesudah run nol yang menghabiskan blok.
        byte[] aliran = w.selesai();
        byte[] bantalan = new byte[aliran.length + 2];
        System.arraycopy(aliran, 0, bantalan, 0, aliran.length);
        return bantalan;
    }

    private static void subBlok(ByteArrayOutputStream o, int id,
                                byte[] isi) {
        int kata = (isi.length + 1) / 2;
        boolean ganjil = (isi.length & 1) != 0;
        boolean besar = kata > 255;
        o.write(id | (ganjil ? 0x40 : 0) | (besar ? 0x80 : 0));
        if (besar) {
            o.write(kata & 0xFF);
            o.write((kata >> 8) & 0xFF);
            o.write((kata >> 16) & 0xFF);
        } else o.write(kata & 0xFF);
        o.write(isi, 0, isi.length);
        if (ganjil) o.write(0);
    }

    private static long magnitudo(long v) {
        return v >= 0 ? v : -v - 1;
    }

    private static long med(long[] median, int k) {
        return (median[k] >> 4) + 1;
    }

    private static int onesCount(long[] median, long mag) {
        long m0 = med(median, 0), m1 = med(median, 1),
                m2 = med(median, 2);
        if (mag < m0) return 0;
        if (mag < m0 + m1) return 1;
        if (mag < m0 + m1 + m2) return 2;
        return (int) (2 + (mag - m0 - m1) / m2);
    }

    private static void adaptasi(long[] median, int ones) {
        if (ones == 0) {
            turun(median, 0);
        } else if (ones == 1) {
            naik(median, 0); turun(median, 1);
        } else if (ones == 2) {
            naik(median, 0); naik(median, 1); turun(median, 2);
        } else {
            naik(median, 0); naik(median, 1); naik(median, 2);
        }
    }

    private static void naik(long[] median, int k) {
        median[k] += ((median[k] + DIV[k]) / DIV[k]) * 5;
    }

    private static void turun(long[] median, int k) {
        median[k] -= ((median[k] + DIV[k] - 2) / DIV[k]) * 2;
        if (median[k] < 0) median[k] = 0;
    }

    /** Rentang magnitudo [rendah, lebar] untuk ones_count ini. */
    private static long[] rentang(long[] median, int ones) {
        long m0 = med(median, 0), m1 = med(median, 1),
                m2 = med(median, 2);
        if (ones == 0) return new long[]{0, m0};
        if (ones == 1) return new long[]{m0, m1};
        if (ones == 2) return new long[]{m0 + m1, m2};
        return new long[]{m0 + m1 + (ones - 2) * m2, m2};
    }

    /**
     * Kode biner terpotong sesuai prosedur baca dekoder: baca
     * bits-1 bit (terendah dulu); di bawah extras selesai,
     * selain itu satu bit lagi dan nilainya 2*v-extras+bit.
     * Lalu bit tanda.
     */
    private static void tulisSisa(BitLsb w, long v, long rendah,
                                  long lebar) {
        long selisih = magnitudo(v) - rendah;
        long maks = lebar - 1;
        if (maks > 0) {
            int bit = 64 - Long.numberOfLeadingZeros(maks);
            long extras = (1L << bit) - maks - 1;
            if (selisih < extras) {
                for (int i = 0; i < bit - 1; i++)
                    w.tulisSatu((int) (selisih >> i) & 1);
            } else {
                long nilai = (selisih + extras) >> 1;
                for (int i = 0; i < bit - 1; i++)
                    w.tulisSatu((int) (nilai >> i) & 1);
                w.tulisSatu((int) (selisih + extras) & 1);
            }
        }
        w.tulisSatu(v < 0 ? 1 : 0);
    }

    private static void tulisMedanCount(BitLsb w, int medan) {
        if (medan < 16) {
            for (int i = 0; i < medan; i++) w.tulisSatu(1);
            w.tulisSatu(0);
        } else {
            for (int i = 0; i < 16; i++) w.tulisSatu(1);
            w.tulisSatu(0);
            tulisGamma(w, medan - 16);
        }
    }

    /**
     * Gamma Elias WavPack: 0 = "0", 1 = "10", selain itu
     * bitlen(n) satu, nol, lalu bit bawah n terendah dulu.
     */
    private static void tulisGamma(BitLsb w, long nilai) {
        if (nilai < 2) {
            for (long i = 0; i < nilai; i++) w.tulisSatu(1);
            w.tulisSatu(0);
            return;
        }
        int bit = 64 - Long.numberOfLeadingZeros(nilai);
        for (int i = 0; i < bit; i++) w.tulisSatu(1);
        w.tulisSatu(0);
        for (int i = 0; i < bit - 1; i++)
            w.tulisSatu((int) (nilai >> i) & 1);
    }
}
