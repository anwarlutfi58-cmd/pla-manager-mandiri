package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Satu kanal AAC (individual_channel_stream) tulisan sendiri:
 * ics_info, section_data, scale_factor_data, pulse, TNS, gain
 * control, dan spectral_data menurut sintaks ISO/IEC 14496-3,
 * lalu dekuantisasi, PNS, dan filter TNS. Codebook Huffman
 * spektral 1-11 dan scalefactor serta tepi band semua laju ada
 * di MesinAacTabel. Wadah/unsur dan sintesis IMDCT ada di
 * MesinAac.
 */
final class MesinAacKanal {
    private MesinAacKanal() {}

    /** Hasil uraian satu kanal: spektrum siap sintesis. */
    static final class Kanal {
        MesinAacBit.Info info;
        int[][] grup;    // jendela per grup
        int[][] seksi;   // codebook per grup/band
        int[][] sf;
        int[][] posisiIntensitas;
        int[][] energiDerau;
        int[] koef = new int[1024];
        float[] spektrum = new float[1024];
        int[] swb;
        // TNS: {jendela, panjang band, orde, arah, kompres, resolusi,
        //       koefisien mentah...}
        final List<int[]> tns = new ArrayList<>();
        final List<int[]> pulsa = new ArrayList<>(); // {posisi, amplitudo}
        // Gain SSR: [band PQF-1][jendela]{alev,aloc,...}.
        int[][][] gainSsr;
    }

    /**
     * Urai satu individual_channel_stream. infoBersama tidak null
     * untuk CPE common_window; profil ADTS (0 Main, 1 LC, 2 SSR,
     * 3 LTP).
     */
    static Kanal bacaKanal(MesinAacBit.Bit br, int indeksLaju,
                           MesinAacBit.Info infoBersama,
                           int profil) throws IOException {
        Kanal k = new Kanal();
        int gainGlobal = br.ambil(8);
        k.info = infoBersama != null ? infoBersama
                : MesinAacBit.bacaInfo(br, profil, indeksLaju);
        boolean pendek = k.info.urutan == 2;
        int jumlahSwb = pendek
                ? MesinAacTabel.JUMLAH_SWB_PENDEK[indeksLaju]
                : MesinAacTabel.JUMLAH_SWB_PANJANG[indeksLaju];
        k.swb = pendek ? MesinAacTabel.SWB_PENDEK[indeksLaju]
                : MesinAacTabel.SWB_PANJANG[indeksLaju];
        int maksSfb = Math.min(k.info.maksSfb, jumlahSwb);
        k.grup = MesinAacBit.grupDari(k.info);
        int jumlahGrup = k.grup.length;
        k.seksi = new int[jumlahGrup][maksSfb];
        k.sf = new int[jumlahGrup][maksSfb];
        k.posisiIntensitas = new int[jumlahGrup][maksSfb];
        k.energiDerau = new int[jumlahGrup][maksSfb];

        // section_data: run codebook per grup. Panjang run adalah
        // jumlah increment; increment maksimum (7/31) berarti ada
        // increment berikutnya, termasuk increment 0 penutup.
        for (int g = 0; g < jumlahGrup; g++) {
            int sfb = 0;
            while (sfb < maksSfb) {
                int cb = br.ambil(4);
                int maks = pendek ? 7 : 31;
                int bitPanjang = pendek ? 3 : 5;
                int panjang = 0, increment;
                do {
                    increment = br.ambil(bitPanjang);
                    panjang += increment;
                } while (increment == maks);
                for (int j = 0; j < panjang && sfb < maksSfb; j++)
                    k.seksi[g][sfb++] = cb;
                if (panjang == 0)
                    throw new IOException("Section AAC kosong");
            }
        }

        // scale_factor_data: selisih Huffman dari nilai berjalan.
        int nilaiSf = gainGlobal;
        int posisiIntensitas = 0;
        int energiDerau = gainGlobal - 90;
        boolean derauPertama = true;
        for (int g = 0; g < jumlahGrup; g++) {
            for (int s = 0; s < maksSfb; s++) {
                int cb = k.seksi[g][s];
                if (cb >= 1 && cb <= 11) {
                    nilaiSf += MesinAacBit.huffman(br, MesinAacBit.PETA_SF) - 60;
                    k.sf[g][s] = nilaiSf;
                } else if (cb == 13) { // PNS
                    if (derauPertama) {
                        energiDerau += br.ambil(9) - 256;
                        derauPertama = false;
                    } else {
                        energiDerau += MesinAacBit.huffman(br, MesinAacBit.PETA_SF) - 60;
                    }
                    k.energiDerau[g][s] = energiDerau;
                    k.sf[g][s] = energiDerau;
                } else if (cb == 14 || cb == 15) { // intensitas
                    posisiIntensitas += MesinAacBit.huffman(br, MesinAacBit.PETA_SF) - 60;
                    k.posisiIntensitas[g][s] = posisiIntensitas;
                    k.sf[g][s] = posisiIntensitas;
                }
            }
        }

        // pulse_data (tidak untuk delapan jendela pendek).
        if (br.ambil(1) != 0) {
            int jumlah = br.ambil(2) + 1;
            int sfbAwal = br.ambil(6);
            int posisi = sfbAwal < k.swb.length ? k.swb[sfbAwal] : 0;
            for (int i = 0; i < jumlah; i++) {
                posisi += br.ambil(5);
                int amplitudo = br.ambil(4);
                k.pulsa.add(new int[]{posisi, amplitudo});
            }
        }

        // tns_data: satu set per jendela (8 untuk pendek).
        if (br.ambil(1) != 0) {
            int jendela = pendek ? 8 : 1;
            for (int w = 0; w < jendela; w++) {
                int jumlahSaring = br.ambil(pendek ? 1 : 2);
                if (jumlahSaring == 0) continue;
                int resolusi = br.ambil(1); // 0 = 3 bit, 1 = 4 bit
                for (int f = 0; f < jumlahSaring; f++) {
                    int panjang = br.ambil(pendek ? 4 : 6);
                    int orde = br.ambil(pendek ? 3 : 5);
                    if (orde == 0) continue;
                    int arah = br.ambil(1);
                    int kompres = br.ambil(1);
                    int bitKoef = resolusi + 3 - kompres;
                    int[] data = new int[6 + orde];
                    data[0] = w; data[1] = panjang; data[2] = orde;
                    data[3] = arah; data[4] = kompres;
                    data[5] = resolusi;
                    for (int i = 0; i < orde; i++)
                        data[6 + i] = br.ambil(bitKoef);
                    k.tns.add(data);
                }
            }
        }

        // gain_control_data (SSR): disimpan untuk MesinAacSsr,
        // diterapkan sesudah IMDCT per band PQF.
        if (br.ambil(1) != 0)
            k.gainSsr = bacaGainControl(br, k.info.urutan);

        // spectral_data: grup, band, jendela dalam grup, koefisien.
        for (int g = 0; g < jumlahGrup; g++) {
            for (int s = 0; s < maksSfb; s++) {
                int cb = k.seksi[g][s];
                if (cb == 0 || cb >= 13) continue;
                if (cb == 12)
                    throw new IOException("Codebook AAC 12 cadangan "
                            + "tidak dikenal");
                int langkah = cb <= 4 ? 4 : 2;
                for (int w : k.grup[g]) {
                    int dasar = pendek ? w * 128 : 0;
                    for (int i = k.swb[s]; i < k.swb[s + 1];
                         i += langkah)
                        bacaSpektral(br, cb, k.koef, dasar + i);
                }
            }
        }
        return k;
    }

    /**
     * gain_control_data: max_band (band PQF 1..max_band),
     * per band/jendela adjust_num lalu pasangan
     * alevcode/aloccode. Hasil [band-1][jendela] datar
     * {alev, aloc, ...} untuk MesinAacSsr.
     */
    private static int[][][] bacaGainControl(MesinAacBit.Bit br,
                                             int urutan)
            throws IOException {
        int maksBand = br.ambil(2);
        int jendela = urutan == 2 ? 8 : urutan == 0 ? 1 : 2;
        int[][][] gain = new int[maksBand][jendela][];
        for (int band = 0; band < maksBand; band++) {
            for (int w = 0; w < jendela; w++) {
                int jumlah = br.ambil(3);
                int bitPosisi = MesinAacSsr.bitAloc(urutan, w);
                int[] ubah = new int[jumlah * 2];
                for (int i = 0; i < jumlah; i++) {
                    ubah[i * 2] = br.ambil(4); // alevcode
                    ubah[i * 2 + 1] = br.ambil(bitPosisi); // aloccode
                }
                gain[band][w] = ubah;
            }
        }
        return gain;
    }

    // Bentuk tuple per codebook: {radiks, bertanda, empat, maks}.
    private static final int[][] BENTUK = {
            null,
            {3, 1, 1, 1}, {3, 1, 1, 1}, {3, 0, 1, 2}, {3, 0, 1, 2},
            {9, 1, 0, 4}, {9, 1, 0, 4}, {8, 0, 0, 7}, {8, 0, 0, 7},
            {13, 0, 0, 12}, {13, 0, 0, 12}, {17, 0, 0, 16}};

    private static void bacaSpektral(MesinAacBit.Bit br, int cb, int[] keluar,
                                     int posisi) throws IOException {
        int radiks = BENTUK[cb][0];
        boolean bertanda = BENTUK[cb][1] != 0;
        int n = BENTUK[cb][2] != 0 ? 4 : 2;
        int indeks = MesinAacBit.huffman(br, MesinAacBit.PETA_SPEKTRAL.get(cb - 1));
        int[] nilai = new int[n];
        for (int i = n - 1; i >= 0; i--) {
            nilai[i] = indeks % radiks;
            indeks /= radiks;
        }
        if (bertanda) {
            for (int i = 0; i < n; i++) nilai[i] -= radiks / 2;
        } else {
            // Bit tanda per nilai bukan nol, lalu escape codebook
            // 11 untuk nilai 16: bit 1 berurutan, bit 0, sufiks.
            for (int i = 0; i < n; i++)
                if (nilai[i] != 0 && br.ambil(1) != 0)
                    nilai[i] = -nilai[i];
            if (cb == 11) {
                for (int i = 0; i < n; i++) {
                    if (Math.abs(nilai[i]) != 16) continue;
                    int hitung = 0;
                    while (br.ambil(1) != 0) hitung++;
                    int besar = (1 << (hitung + 4))
                            + br.ambil(hitung + 4);
                    nilai[i] = nilai[i] > 0 ? besar : -besar;
                }
            }
        }
        for (int i = 0; i < n; i++) keluar[posisi + i] = nilai[i];
    }

    /**
     * Dekuantisasi: pulsa ditambahkan ke koefisien terkuantisasi
     * dulu (menjauhi nol; nol menjadi negatif), lalu
     * tanda(q) * |q|^(4/3) * 2^((sf-100)/4), diskalakan 2^-16
     * supaya IMDCT menghasilkan PCM float -1..1. Band PNS diisi
     * derau deterministik sendiri berenergi total 2^(energi/2)
     * dalam domain yang sama sebelum skala 2^-16.
     */
    static void dekuantisasi(Kanal k, long[] keadaanAcak) {
        for (int[] pulsa : k.pulsa) {
            int posisi = pulsa[0];
            if (posisi < 0 || posisi >= 1024) continue;
            int q = k.koef[posisi];
            k.koef[posisi] = q > 0 ? q + pulsa[1]
                    : q < 0 ? q - pulsa[1] : -pulsa[1];
        }
        boolean pendek = k.info.urutan == 2;
        int maksSfb = k.seksi.length == 0 ? 0 : k.seksi[0].length;
        for (int g = 0; g < k.grup.length; g++) {
            for (int s = 0; s < maksSfb; s++) {
                int cb = k.seksi[g][s];
                if (cb == 0 || cb == 14 || cb == 15) continue;
                for (int w : k.grup[g]) {
                    int dasar = pendek ? w * 128 : 0;
                    int a = dasar + k.swb[s];
                    int b = dasar + k.swb[s + 1];
                    if (cb == 13) {
                        isiDerau(k, a, b, k.energiDerau[g][s],
                                keadaanAcak);
                    } else {
                        double gain = Math.pow(2.0,
                                0.25 * (k.sf[g][s] - 100));
                        for (int i = a; i < b; i++) {
                            int q = k.koef[i];
                            double v = Math.signum(q)
                                    * Math.pow(Math.abs(q), 4.0 / 3.0)
                                    * gain;
                            k.spektrum[i] = (float) (v * 0x1.0p-16);
                        }
                    }
                }
            }
        }
    }

    private static void isiDerau(Kanal k, int a, int b, int energi,
                                 long[] keadaanAcak) {
        int n = b - a;
        if (n <= 0) return;
        double[] derau = new double[n];
        double jumlahKuadrat = 0;
        for (int i = 0; i < n; i++) {
            // Gauss kasar dari tiga uniform xorshift sendiri.
            double u = acak(keadaanAcak) + acak(keadaanAcak)
                    + acak(keadaanAcak) - 1.5;
            derau[i] = u;
            jumlahKuadrat += u * u;
        }
        if (jumlahKuadrat <= 0) return;
        double skala = Math.pow(2.0, energi / 4.0)
                / Math.sqrt(jumlahKuadrat) * 0x1.0p-16;
        for (int i = 0; i < n; i++)
            k.spektrum[a + i] = (float) (derau[i] * skala);
    }

    private static double acak(long[] keadaan) {
        long x = keadaan[0];
        x ^= x << 13;
        x ^= x >>> 7;
        x ^= x << 17;
        keadaan[0] = x;
        return (x >>> 11) * 0x1.0p-53;
    }

    // Peta koefisien refleksi TNS [kompres][resolusi] dari
    // spesifikasi: indeks koefisien mentah -> koefisien refleksi.
    private static final double[][][] PETA_TNS = {
            {{0, -0.43388373, -0.78183150, -0.97492790,
              0.98480773, 0.86602539, 0.64278758, 0.34202015},
             {0, -0.20791170, -0.40673664, -0.58778524,
              -0.74314481, -0.86602539, -0.95105654, -0.99452192,
              0.99573416, 0.96182561, 0.89516330, 0.79801720,
              0.67369562, 0.52643216, 0.36124167, 0.18374951}},
            {{0, -0.43388373, 0.64278758, 0.34202015},
             {0, -0.20791170, -0.40673664, -0.58778524,
              0.67369562, 0.52643216, 0.36124167, 0.18374951}}};

    /** Terapkan saringan semua-kutub TNS ke spektrum kanal. */
    static void terapkanTns(Kanal k, int indeksLaju) {
        terapkanTnsKe(k, indeksLaju, k.spektrum, false);
    }

    /**
     * TNS ke larik spektrum tertentu. ma=false: saringan
     * semua-kutub (dekode biasa); ma=true: saringan rata-rata
     * bergerak kebalikannya, untuk spektrum prediksi LTP sebelum
     * ditambahkan ke residu.
     */
    static void terapkanTnsKe(Kanal k, int indeksLaju,
                              float[] spektrum, boolean ma) {
        if (k.tns.isEmpty()) return;
        boolean pendek = k.info.urutan == 2;
        int batasBand = pendek
                ? MesinAacTabel.JUMLAH_SWB_PENDEK[indeksLaju]
                : MesinAacTabel.TNS_MAKS_BAND_PANJANG[indeksLaju];
        int maksSfb = k.seksi.length == 0 ? 0 : k.seksi[0].length;
        for (int w = 0; w < (pendek ? 8 : 1); w++) {
            int bandAkhir = Math.min(maksSfb, batasBand);
            for (int[] data : k.tns) {
                if (data[0] != w) continue;
                int panjang = data[1], orde = data[2];
                int arah = data[3], kompres = data[4];
                int resolusi = data[5];
                int bandAwal = Math.max(0, bandAkhir - panjang);
                double[] peta = PETA_TNS[kompres][resolusi];
                double[] refleksi = new double[orde];
                for (int i = 0; i < orde; i++) {
                    int mentah = data[6 + i];
                    refleksi[i] = mentah < peta.length
                            ? peta[mentah] : 0;
                }
                // Rekursi Levinson: refleksi -> koefisien LPC.
                double[] lpc = new double[orde + 1];
                lpc[0] = 1;
                for (int i = 0; i < orde; i++) {
                    double[] baru = lpc.clone();
                    for (int j = 1; j <= i + 1; j++)
                        baru[j] = lpc[j] + refleksi[i] * lpc[i + 1 - j];
                    lpc = baru;
                }
                int dasar = pendek ? w * 128 : 0;
                int a = dasar + (bandAwal < k.swb.length
                        ? k.swb[bandAwal] : (pendek ? 128 : 1024));
                int b = dasar + (bandAkhir < k.swb.length
                        ? k.swb[bandAkhir] : (pendek ? 128 : 1024));
                if (pendek) b = Math.min(b, dasar + 128);
                if (b <= a) { bandAkhir = bandAwal; continue; }
                float[] segmen = new float[b - a];
                for (int i = 0; i < segmen.length; i++)
                    segmen[i] = spektrum[arah != 0 ? b - 1 - i
                            : a + i];
                float[] keluar = new float[segmen.length];
                for (int i = 0; i < segmen.length; i++) {
                    double nilai = segmen[i];
                    for (int j = 1; j <= orde && j <= i; j++)
                        nilai += (ma ? 1 : -1) * lpc[j]
                                * (ma ? segmen[i - j]
                                        : keluar[i - j]);
                    keluar[i] = (float) nilai;
                }
                for (int i = 0; i < segmen.length; i++)
                    spektrum[arah != 0 ? b - 1 - i : a + i]
                            = keluar[i];
                bandAkhir = bandAwal;
            }
        }
    }
}
