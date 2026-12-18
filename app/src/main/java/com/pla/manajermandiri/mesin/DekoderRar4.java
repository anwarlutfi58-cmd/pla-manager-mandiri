package com.pla.manajermandiri.mesin;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
/**
 * Dekoder RAR4 terkompresi (algoritma RAR3) dari nol.
 *
 * Satu instance dipakai untuk satu arsip: keadaan kamus, tabel Huffman,
 * riwayat jarak, dan program saringan persisten antarberkas
 * solid. Blok PPM didekode model PPM yang sama dengan PPMd
 * 7z, termasuk escape ganti blok/EscChar harfiah/akhir/saringan/
 * match/RLE; saringan VM standar (Delta/E8/E8E9/Itanium/RGB/
 * Audio) dikenali dari panjang+CRC bytecode-nya.
 * untuk arsip solid. Untuk arsip tidak solid, buat instance baru atau
 * panggil {@link #aturUlang()} sebelum berkas pertama.
 *
 * Metode 0x30 (tersimpan) dan 0x31-0x35 (terkompresi) ditangani.
 * versiUnp yang didukung adalah 29 (RAR3); versi lain ditolak.
 */
public final class DekoderRar4 {
    private static final int UKURAN_KAMUS = 4 * 1024 * 1024;
    private static final int[] PANJANG_DEKODE =
            {0,1,2,3,4,5,6,7,8,10,12,14,16,20,24,28,32,40,48,56,64,80,96,112,128,160,192,224};
    private static final int[] PANJANG_BIT =
            {0,0,0,0,0,0,0,0,1,1,1,1,2,2,2,2,3,3,3,3,4,4,4,4,5,5,5,5};
    private static final int[] JARAK_DEKODE =
            {0,1,2,3,4,6,8,12,16,24,32,48,64,96,128,192,256,384,512,768,
             1024,1536,2048,3072,4096,6144,8192,12288,16384,24576,32768,49152,
             65536,98304,131072,196608,
             262144,327680,393216,458752,524288,589824,655360,720896,
             786432,851968,917504,983040,
             1048576,1310720,1572864,1835008,2097152,2359296,2621440,2883584,
             3145728,3407872,3670016,3932160};
    private static final int[] JARAK_BIT =
            {0,0,0,0,1,1,2,2,3,3,4,4,5,5,6,6,7,7,8,8,9,9,10,10,11,11,
             12,12,13,13,14,14,15,15,16,16,
             16,16,16,16,16,16,16,16,16,16,16,16,
             18,18,18,18,18,18,18,18,18,18,18,18};
    private static final int TOTAL_PANJANG = 299 + 60 + 17 + 28;
    private final byte[] kamus = new byte[UKURAN_KAMUS];
    private long posisiKamus;
    private boolean sudahPernah;
    private int[] panjangLama = new int[TOTAL_PANJANG];
    private TabelHuffmanRar4 tabelLD, tabelDD, tabelLDD, tabelRD;
    private final int[] jarakLama = new int[4];
    private int panjangTerakhir, jarakTerakhir;
    private int lowRep, lowCount;
    private final PenguraiSaringanRar4 penguraiSaringan = new PenguraiSaringanRar4();
    private MesinPpm modelPpm;
    private PembacaRentangPpm rentangPpm;
    private int escChar = 2;
    private boolean modePpm;
    private boolean akhirBerkasPpm;
    // Keadaan per berkas.
    private PembacaBitRar4 bit;
    private OutputStream keluar;
    private long ukuranAsliBerkas;
    private long posisiBerkas;
    private byte[] tertunda = new byte[65536];
    private int tertundaPanjang;
    private long tertundaAwal;
    private final List<long[]> wilayahSaringan = new ArrayList<>();
    private final List<int[]> registerSaringan = new ArrayList<>();
    private final List<Integer> jenisSaringan = new ArrayList<>();
    public DekoderRar4() {
    }
    /** Atur ulang semua keadaan persisten, untuk arsip baru. */
    public void aturUlang() {
        posisiKamus = 0;
        sudahPernah = false;
        panjangLama = new int[TOTAL_PANJANG];
        tabelLD = tabelDD = tabelLDD = tabelRD = null;
        java.util.Arrays.fill(jarakLama, 0);
        panjangTerakhir = jarakTerakhir = 0;
        lowRep = lowCount = 0;
        penguraiSaringan.aturUlang();
        modelPpm = null;
        rentangPpm = null;
        escChar = 2;
        modePpm = false;
    }

    /**
     * Dekode satu berkas.
     *
     * @param masuk aliran tepat di awal data paket berkas ini
     * @param ukuranPaket jumlah byte paket yang boleh dibaca dari masuk
     * @param ukuranAsli ukuran berkas hasil
     * @param metode metode kompresi kepala berkas, 0x30-0x35
     * @param versiUnp versi algoritma kepala berkas, harus 29
     * @param solid true bila berkas ini lanjutan solid (bendera berkas
     *              0x0010); keadaan instance diteruskan dari berkas
     *              sebelumnya dalam arsip yang sama
     * @param keluar tujuan byte hasil
     */
    public void dekode(InputStream masuk, long ukuranPaket, long ukuranAsli,
                       int metode, int versiUnp, boolean solid,
                       OutputStream keluar) throws IOException {
        if (versiUnp != 29) {
            throw new IOException("RAR4 terkompresi versi algoritma RAR "
                    + versiUnp + " belum bisa diekstrak mesin mandiri; "
                    + "yang didukung versi 29 (RAR3) dan tersimpan.");
        }
        if (metode < 0x30 || metode > 0x35) {
            throw new IOException("RAR4 metode kompresi 0x"
                    + Integer.toHexString(metode) + " tidak dikenal; "
                    + "belum bisa diekstrak mesin mandiri.");
        }
        if (!solid) aturUlang();
        this.keluar = keluar;
        ukuranAsliBerkas = ukuranAsli;
        posisiBerkas = 0;
        tertundaPanjang = 0;
        tertundaAwal = 0;
        wilayahSaringan.clear();
        registerSaringan.clear();
        jenisSaringan.clear();

        if (metode == 0x30) {
            salinTersimpan(masuk, ukuranPaket, ukuranAsli);
            sudahPernah = true;
            return;
        }
        if (ukuranAsli == 0) {
            // Berkas kosong di dalam solid dapat membawa simbol akhir
            // blok (mis. 2 byte); konsumsi paketnya tanpa keluaran.
            buangPaket(masuk, ukuranPaket);
            sudahPernah = true;
            return;
        }

        akhirBerkasPpm = false;
        boolean lanjutanSolid = solid && sudahPernah && tabelLD != null
                && !modePpm;
        if (lanjutanSolid && ukuranPaket <= 64L * 1024 * 1024) {
            byte[] paket = bacaSeluruhPaket(masuk, ukuranPaket);
            bit = new PembacaBitRar4(new ByteArrayInputStream(paket),
                    paket.length);
            if (mulaiBlokBaru(paket)) {
                bacaKepalaBlok();
            } else {
                modePpm = false;
            }
        } else {
            bit = new PembacaBitRar4(masuk, ukuranPaket);
            bacaKepalaBlok();
        }
        dekodeAliran();
        if (modePpm && !akhirBerkasPpm) konsumsiAkhirPpm();
        bit.buangSisa();
        siramTertunda(true);
        sudahPernah = true;
    }

    private void salinTersimpan(InputStream masuk, long ukuranPaket, long ukuranAsli)
            throws IOException {
        long sisa = Math.min(ukuranPaket, ukuranAsli);
        byte[] buf = new byte[8192];
        while (sisa > 0) {
            int n = masuk.read(buf, 0, (int) Math.min(buf.length, sisa));
            if (n < 0) throw new IOException("Data RAR terpotong");
            for (int i = 0; i < n; i++) tulisKamus(buf[i]);
            keluar.write(buf, 0, n);
            sisa -= n;
            posisiBerkas += n;
        }
        if (ukuranPaket > ukuranAsli) buangPaket(masuk, ukuranPaket - ukuranAsli);
        if (ukuranPaket < ukuranAsli) throw new IOException("Data RAR terpotong");
    }

    private void buangPaket(InputStream masuk, long jumlah) throws IOException {
        byte[] buf = new byte[8192];
        long sisa = jumlah;
        while (sisa > 0) {
            int n = masuk.read(buf, 0, (int) Math.min(buf.length, sisa));
            if (n < 0) throw new IOException("Data RAR terpotong");
            sisa -= n;
        }
    }

    private byte[] bacaSeluruhPaket(InputStream masuk, long ukuranPaket) throws IOException {
        byte[] paket = new byte[(int) ukuranPaket];
        int pos = 0;
        while (pos < paket.length) {
            int n = masuk.read(paket, pos, paket.length - pos);
            if (n < 0) throw new IOException("Data RAR terpotong");
            pos += n;
        }
        return paket;
    }

    /**
     * Di dalam solid, berkas berikutnya dapat meneruskan blok yang sama
     * (simbol langsung dengan tabel lama) atau memulai blok baru (kepala
     * tabel). Kepala tabel yang sah mempunyai Kraft tepat 1 pada semua
     * tabel; data lanjutan praktis tidak pernah memenuhinya. Kepala PPM
     * dikenali dari bit pertama 1.
     */
    private boolean mulaiBlokBaru(byte[] paket) {
        if (paket.length == 0) return false;
        int bit0 = (paket[0] >>> 7) & 1;
        if (bit0 == 1) return true;
        try {
            PembacaBitRar4 uji = new PembacaBitRar4(new ByteArrayInputStream(paket), paket.length);
            return PembacaTabelRar4.baca(uji, true, panjangLama) != null;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Baca kepala blok pada batas byte: byte pertama bit
     * tertinggi 1 = blok PPM (byte itu flags-nya), 0 = tabel
     * LZ yang bit-bitnya mulai dari sisa byte yang sama.
     */
    private void bacaKepalaBlok() throws IOException {
        bit.sejajarkanByte();
        int flags = bit.byteMentah();
        if (flags < 0) throw new IOException("Data RAR terpotong");
        if ((flags & 0x80) != 0) {
            boolean reset = (flags & 0x20) != 0;
            int maxMb = -1;
            if (reset) {
                maxMb = bit.byteMentah();
                if (maxMb < 0)
                    throw new IOException("Data RAR terpotong");
            } else if (modelPpm == null) {
                throw new IOException("Blok PPM RAR4 tanpa reset "
                        + "sebelum model PPM ada; arsip rusak.");
            }
            if ((flags & 0x40) != 0) {
                escChar = bit.byteMentah();
                if (escChar < 0)
                    throw new IOException("Data RAR terpotong");
            }
            rentangPpm = new PembacaRentangPpm(bit::byteMentah, true);
            if (reset) {
                int order = (flags & 0x1F) + 1;
                if (order > 16) order = 16 + (order - 16) * 3;
                if (order == 1)
                    throw new IOException("Order PPM RAR4 1 rusak.");
                modelPpm = new MesinPpm(order, (maxMb + 1) << 20,
                        false);
            }
            modePpm = true;
            return;
        }
        modePpm = false;
        bit = new PembacaBitRar4(bit.aliran(), bit.sisaPaket(),
                flags & 0x7F, 7);
        PembacaTabelRar4.Hasil hasil =
                PembacaTabelRar4.baca(bit, false, panjangLama);
        if (hasil == null) throw new IOException("Tabel Huffman RAR rusak");
        panjangLama = hasil.panjangLama;
        tabelLD = hasil.tabel[0];
        tabelDD = hasil.tabel[1];
        tabelLDD = hasil.tabel[2];
        tabelRD = hasil.tabel[3];
    }

    private int simbolPpm() throws IOException {
        int simbol = modelPpm.dekodeSimbol(rentangPpm);
        if (simbol < 0)
            throw new IOException("Aliran PPM RAR4 rusak "
                    + "(escape melewati akar model).");
        return simbol;
    }

    /** Ukuran berkas tercapai di PPM: konsumsi escape akhir berkas. */
    private void konsumsiAkhirPpm() throws IOException {
        int ch = simbolPpm();
        if (ch != escChar)
            throw new IOException("Aliran PPM RAR4 rusak (akhir "
                    + "berkas bukan escape).");
        int kode = simbolPpm();
        if (kode != 2)
            throw new IOException("Aliran PPM RAR4 rusak (kode "
                    + "akhir berkas " + kode + ").");
        akhirBerkasPpm = true;
    }

    private void dekodeSimbolPpm() throws IOException {
        int ch = simbolPpm();
        if (ch != escChar) {
            tulisResidual((byte) ch);
            return;
        }
        int kode = simbolPpm();
        switch (kode) {
            case 0: // ganti blok: kepala blok berikut
                bacaKepalaBlok();
                break;
            case 1: // EscChar harfiah
                tulisResidual((byte) escChar);
                break;
            case 2: // akhir berkas
                akhirBerkasPpm = true;
                if (posisiBerkas < ukuranAsliBerkas)
                    throw new IOException("Berkas PPM RAR4 berakhir "
                            + "sebelum ukuran aslinya tercapai.");
                break;
            case 3: { // kode saringan VM
                int pertama = simbolPpm();
                int panjang = (pertama & 7) + 1;
                if (panjang == 7) panjang = simbolPpm() + 7;
                else if (panjang == 8)
                    panjang = simbolPpm() * 256 + simbolPpm();
                if (panjang < 1 || panjang > 65536)
                    throw new IOException("Panjang kode saringan "
                            + "PPM RAR4 rusak");
                byte[] kodeSaringan = new byte[panjang];
                for (int i = 0; i < panjang; i++)
                    kodeSaringan[i] = (byte) simbolPpm();
                penguraiSaringan.parseSaringan(pertama, kodeSaringan,
                        wilayahSaringan, registerSaringan,
                        jenisSaringan, posisiBerkas);
                siramTertunda(false);
                break;
            }
            case 4: { // match LZ dari PPM
                int jarak = 0;
                for (int i = 0; i < 3; i++)
                    jarak = (jarak << 8) | simbolPpm();
                int panjang = simbolPpm() + 32;
                salinMatch(jarak + 2, panjang);
                break;
            }
            case 5: // RLE jarak 1
                salinMatch(1, simbolPpm() + 4);
                break;
            default:
                throw new IOException("Kode escape PPM RAR4 " + kode
                        + " rusak.");
        }
    }


    private void dekodeAliran() throws IOException {
        while (posisiBerkas < ukuranAsliBerkas && !akhirBerkasPpm) {
            if (modePpm) dekodeSimbolPpm();
            else dekodeSimbolLz();
        }
    }

    private void dekodeSimbolLz() throws IOException {
        int s = tabelLD.dekode(bit);
        if (s < 256) {
            tulisResidual((byte) s);
        } else if (s == 256) {
            if (posisiBerkas >= ukuranAsliBerkas) return;
            int bitBerikut = bit.baca(1);
            bit.sejajarkanByte();
            if (bitBerikut == 1 || posisiBerkas < ukuranAsliBerkas) {
                bacaKepalaBlok();
            }
        } else if (s == 257) {
            bacaSaringan();
        } else if (s == 258) {
            if (panjangTerakhir == 0) throw new IOException("Pengulangan match RAR rusak");
            salinMatch(jarakTerakhir, panjangTerakhir);
        } else if (s < 263) {
            int jarak = jarakLama[s - 259];
            if (jarak == 0) throw new IOException("Jarak pengulangan RAR rusak");
            int slot = tabelRD.dekode(bit);
            int panjang = PANJANG_DEKODE[slot] + 2;
            if (PANJANG_BIT[slot] > 0) panjang += bit.baca(PANJANG_BIT[slot]);
            salinMatch(jarak, panjang);
            panjangTerakhir = panjang;
            jarakTerakhir = jarak;
            pindahJarakKeDepan(jarak);
        } else if (s < 271) {
            int[] basis = {1, 5, 9, 17, 33, 65, 129, 193};
            int[] nbit = {2, 2, 3, 4, 5, 6, 6, 6};
            int idx = s - 263;
            int jarak = basis[idx] + bit.baca(nbit[idx]);
            salinMatch(jarak, 2);
            panjangTerakhir = 2;
            jarakTerakhir = jarak;
            dorongJarak(jarak);
        } else {
            int slot = s - 271;
            int panjang = PANJANG_DEKODE[slot] + 3;
            if (PANJANG_BIT[slot] > 0) panjang += bit.baca(PANJANG_BIT[slot]);
            int slotJarak = tabelDD.dekode(bit);
            int jarak = bacaJarak(slotJarak);
            if (jarak >= 0x2000) panjang++;
            if (jarak >= 0x40000) panjang++;
            salinMatch(jarak, panjang);
            panjangTerakhir = panjang;
            jarakTerakhir = jarak;
            dorongJarak(jarak);
        }
    }

    private int bacaJarak(int slot) throws IOException {
        if (slot < 0 || slot >= 60) throw new IOException("Slot jarak RAR rusak");
        int jarak = JARAK_DEKODE[slot] + 1;
        if (slot >= 4) {
            if (slot >= 10) {
                jarak += bit.baca(JARAK_BIT[slot] - 4) << 4;
                if (lowCount > 0) {
                    lowCount--;
                    jarak += lowRep;
                } else {
                    int low = tabelLDD.dekode(bit);
                    if (low == 16) {
                        lowCount = 15;
                        jarak += lowRep;
                    } else {
                        jarak += low;
                        lowRep = low;
                    }
                }
            } else {
                jarak += bit.baca(JARAK_BIT[slot]);
            }
        }
        return jarak;
    }

    private void dorongJarak(int jarak) {
        System.arraycopy(jarakLama, 0, jarakLama, 1, 3);
        jarakLama[0] = jarak;
    }

    private void pindahJarakKeDepan(int jarak) {
        int i = 0;
        while (i < 4 && jarakLama[i] != jarak) i++;
        if (i >= 4) return;
        System.arraycopy(jarakLama, 0, jarakLama, 1, i);
        jarakLama[0] = jarak;
    }

    private void tulisKamus(byte b) {
        kamus[(int) (posisiKamus % UKURAN_KAMUS)] = b;
        posisiKamus++;
    }

    private void tulisResidual(byte b) throws IOException {
        tulisKamus(b);
        if (tertundaPanjang == tertunda.length) {
            byte[] baru = new byte[tertunda.length * 2];
            System.arraycopy(tertunda, 0, baru, 0, tertundaPanjang);
            tertunda = baru;
        }
        tertunda[tertundaPanjang++] = b;
        posisiBerkas++;
        siramTertunda(false);
    }

    private void salinMatch(int jarak, int panjang) throws IOException {
        if (jarak <= 0 || jarak > UKURAN_KAMUS || jarak > posisiKamus) {
            throw new IOException("Jarak match RAR rusak: " + jarak);
        }
        for (int i = 0; i < panjang && posisiBerkas < ukuranAsliBerkas; i++) {
            byte b = kamus[(int) ((posisiKamus - jarak) % UKURAN_KAMUS)];
            tulisResidual(b);
        }
    }

    /** Terapkan saringan yang wilayahnya sudah lengkap, siram awalan aman. */
    private void siramTertunda(boolean akhir) throws IOException {
        boolean berubah = true;
        while (berubah) {
            berubah = false;
            for (int i = 0; i < wilayahSaringan.size(); i++) {
                long[] w = wilayahSaringan.get(i);
                if (w[0] + w[1] <= tertundaAwal + tertundaPanjang) {
                    if (w[0] < tertundaAwal)
                        throw new IOException("Wilayah saringan RAR "
                                + "mulai sebelum data yang sudah "
                                + "dikeluarkan; arsip rusak.");
                    int awal = (int) (w[0] - tertundaAwal);
                    SaringanRar4.terapkan(jenisSaringan.get(i), tertunda, awal,
                            (int) w[1], w[0], registerSaringan.get(i));
                    wilayahSaringan.remove(i);
                    registerSaringan.remove(i);
                    jenisSaringan.remove(i);
                    berubah = true;
                    break;
                }
            }
        }
        long batasAman = tertundaAwal + tertundaPanjang;
        if (!akhir) {
            for (long[] w : wilayahSaringan) {
                if (w[0] < batasAman) batasAman = w[0];
            }
            // Sisakan ekor untuk wilayah saringan yang mungkin baru
            // diumumkan mulai sebelum posisi sekarang.
            long sisakan = Math.min(tertundaPanjang, 65536L);
            if (batasAman > tertundaAwal + tertundaPanjang - sisakan) {
                batasAman = tertundaAwal + tertundaPanjang - sisakan;
            }
        }
        int siram = (int) Math.max(0, batasAman - tertundaAwal);
        if (siram > 0 && (akhir || siram >= 8192)) {
            keluar.write(tertunda, 0, siram);
            System.arraycopy(tertunda, siram, tertunda, 0, tertundaPanjang - siram);
            tertundaPanjang -= siram;
            tertundaAwal += siram;
        }
        if (akhir && !wilayahSaringan.isEmpty()) {
            throw new IOException("Wilayah saringan RAR tidak lengkap");
        }
    }

    private void bacaSaringan() throws IOException {
        penguraiSaringan.baca(bit, wilayahSaringan, registerSaringan, jenisSaringan, posisiBerkas);
        siramTertunda(false);
    }
}
