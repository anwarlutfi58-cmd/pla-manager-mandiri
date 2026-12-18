package com.pla.manajermandiri.mesin;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.CheckedOutputStream;

/** Ekstrak RAR5 (tersimpan + terkompresi, solid,
 *  multi-volume, enkripsi sandi); pintu masuknya
 *  {@link MesinArsipRar7z}, kepala dan bahan enkripsinya
 *  di {@link ArsipRar5Kepala}. */
final class ArsipRar5 {
    private ArsipRar5() {}

    /**
     * Ekstrak RAR5, termasuk multi-volume: sama seperti RAR4,
     * semua volume dibaca dulu kepalanya, baru isinya didekode
     * dari aliran gabungan antar volume. Bendera kepala berkas
     * 0x0008 berarti data berkas lanjutan dari volume sebelumnya,
     * 0x0010 berarti berlanjut ke volume berikutnya.
     */
    /**
     * Ekstrak RAR5, termasuk multi-volume dan enkripsi sandi:
     * semua volume dibaca dulu kepalanya (berkas terbelah
     * dicatat bagian-bagiannya, bahan dekripsi berkas
     * terenkripsi dicatat dari rekaman enkripsi kepala
     * bagiannya yang pertama dan nilai periksa sandinya
     * diperiksa saat itu juga), baru isinya didekode dari
     * aliran gabungan antar volume supaya kamus solid, aliran
     * terkompresi, dan aliran AES-CBC berkas terenkripsi yang
     * terbelah di tengah jalan tetap utuh. Kepala terenkripsi
     * (-hp): kepala enkripsi polos di awal tiap volume memberi
     * kunci kepala volume itu, kepala berikutnya terenkripsi
     * AES-256. Volume berikutnya yang hilang melempar
     * {@link MesinArsipRar7z.PerluVolumeBerikutnya} sebelum ada berkas yang
     * ditulis; sandi yang belum ada melempar
     * {@link MesinArsipRar7z.PerluSandiException} saat kepala enkripsi atau
     * berkas terenkripsi pertama ditemui.
     */
    static int ekstrakRar5(File arsip, File tujuan, MesinArsipRar7z.Konteks konteks)
            throws IOException {
        List<VolumeRar.Entri> daftar = new ArrayList<>();
        Map<VolumeRar.Entri, MesinArsipRar7z.EnkripsiEntri> enkripsiEntri =
                new IdentityHashMap<>();
        Map<String, MesinEnkripsiRar.KunciRar5> cacheKunci =
                new HashMap<>();
        VolumeRar.Entri tertunda = null;
        File volumeKini = arsip;
        Set<String> dikunjungi = new HashSet<>();
        int nomorVolume = 0;
        while (true) {
            if (!dikunjungi.add(volumeKini.getCanonicalPath()))
                throw new IOException("Arsip RAR5 rusak: volume "
                        + volumeKini.getName() + " berputar kembali.");
            boolean lanjutVolume = false;
            // Tiap volume diawali tanda tangan; pada kepala
            // terenkripsi kepala enkripsi polos menyusul di awal
            // volume, jadi kunci kepala mulai kosong lagi.
            MesinEnkripsiRar.KunciRar5 kunciKepala = null;
            try (VolumeRar.AliranHitung in = new VolumeRar.AliranHitung(
                    new BufferedInputStream(
                            new FileInputStream(volumeKini), 65536))) {
                byte[] tanda = MesinArsipRar7z.bacaTepat(in, 8);
                if (tanda[0] != 0x52 || tanda[1] != 0x61
                        || tanda[2] != 0x72 || tanda[3] != 0x21
                        || tanda[4] != 0x1A || tanda[5] != 0x07
                        || tanda[6] != 0x01 || tanda[7] != 0x00)
                    throw new IOException("Volume " + volumeKini.getName()
                            + " bukan volume RAR5; berkas volume itu "
                            + "salah atau rusak.");
                while (true) {
                    byte[] kepala = ArsipRar5Kepala.bacaKepalaRar5(in, kunciKepala);
                    if (kepala == null) break; // habis tanpa blok akhir
                    PembacaVintArsip p = new PembacaVintArsip(kepala);
                    long jenis = p.vint();
                    long benderaKepala = p.vint();
                    long ukuranEkstra = (benderaKepala & 0x0001) != 0
                            ? p.vint() : 0;
                    long ukuranData = (benderaKepala & 0x0002) != 0
                            ? p.vint() : 0;
                    int batasEkstra = kepala.length - (int) ukuranEkstra;
                    if (batasEkstra < p.pos)
                        throw new IOException("Kepala RAR5 rusak "
                                + "(area ekstra).");
                    if (jenis == 5) { // blok akhir volume
                        long benderaAkhir = p.vint();
                        lanjutVolume = (benderaAkhir & 0x0001) != 0;
                        MesinArsipRar7z.lewatiTepat(in, ukuranData);
                        break;
                    }
                    if (jenis == 4) {
                        // Kepala enkripsi: kepala berikutnya
                        // terenkripsi AES-256 dengan kunci dari
                        // salt di sini.
                        konteks.adaTerenkripsi = true;
                        if (konteks.sandi == null)
                            throw new MesinArsipRar7z.PerluSandiException("Arsip RAR5 "
                                    + "dengan kepala terenkripsi kata "
                                    + "sandi (AES-256); kata sandi "
                                    + "diperlukan untuk membukanya.");
                        PembacaVintArsip isi = new PembacaVintArsip(kepala, p.pos,
                                batasEkstra);
                        long versiEnkripsi = isi.vint();
                        if (versiEnkripsi != 0)
                            throw new IOException("RAR5 versi enkripsi "
                                    + versiEnkripsi + " belum bisa "
                                    + "diekstrak mesin mandiri.");
                        long benderaEnkripsi = isi.vint();
                        long hitunganKdf = isi.vint();
                        byte[] salt = isi.ambil(16);
                        byte[] periksa = (benderaEnkripsi & 0x0001) != 0
                                ? isi.ambil(12) : null;
                        kunciKepala = ArsipRar5Kepala.kunciRar5(konteks, cacheKunci, salt,
                                (int) hitunganKdf);
                        if (periksa != null && !MesinEnkripsiRar
                                .cocokPeriksaRar5(kunciKepala, periksa))
                            throw new MesinArsipRar7z.SandiSalahException("Kata sandi arsip "
                                    + "salah atau arsip RAR5 kepala "
                                    + "terenkripsi rusak; arsip belum bisa "
                                    + "dibuka.");
                        MesinArsipRar7z.lewatiTepat(in, ukuranData);
                        continue;
                    }
                    if (jenis != 2) { // utama/layanan: lewati datanya
                        MesinArsipRar7z.lewatiTepat(in, ukuranData);
                        continue;
                    }
                    // Kepala berkas.
                    long benderaBerkas = p.vint();
                    long ukuranAsli = p.vint();
                    p.vint(); // atribut berkas
                    if ((benderaBerkas & 0x0002) != 0) p.ambil(4); // mtime
                    long crcBerkas = (benderaBerkas & 0x0004) != 0
                            ? MesinArsipRar7z.u32le(p.ambil(4), 0) : -1;
                    long infoKompresi = p.vint();
                    int metode = (int) ((infoKompresi >> 7) & 0x7);
                    p.vint(); // sistem operasi tuan rumah
                    long panjangNama = p.vint();
                    if (panjangNama > p.sisa())
                        throw new IOException("Kepala berkas RAR5 rusak "
                                + "(nama).");
                    String nama = new String(p.ambil((int) panjangNama),
                            StandardCharsets.UTF_8);
                    // Area ekstra: cari enkripsi / pengalihan (tautan).
                    // Rekaman enkripsi: versi, bendera (bit0 nilai
                    // periksa ada, bit1 CRC samaran), hitungan KDF,
                    // salt 16, IV 16, nilai periksa 12 bila ada.
                    // Kepala bagian lanjutan mengulang rekaman yang
                    // sama; bahan dekripsi cukup dicatat dari bagian
                    // pertama yang menampakkannya.
                    boolean terenkripsi = false;
                    boolean tautan = false;
                    long benderaEnkripsi = 0;
                    long hitunganKdf = 0;
                    byte[] saltBerkas = null;
                    byte[] ivBerkas = null;
                    byte[] periksaBerkas = null;
                    PembacaVintArsip ekstra = new PembacaVintArsip(kepala, batasEkstra,
                            kepala.length);
                    while (ekstra.sisa() > 0) {
                        long ukuranRekaman = ekstra.vint();
                        int awalRekaman = ekstra.pos;
                        long jenisRekaman = ekstra.vint();
                        if (jenisRekaman == 0x01) {
                            terenkripsi = true;
                            PembacaVintArsip isi = new PembacaVintArsip(kepala, ekstra.pos,
                                    (int) (awalRekaman + ukuranRekaman));
                            long versiEnkripsi = isi.vint();
                            if (versiEnkripsi != 0)
                                throw new IOException("RAR5 versi enkripsi "
                                        + versiEnkripsi + " belum bisa "
                                        + "diekstrak mesin mandiri.");
                            benderaEnkripsi = isi.vint();
                            hitunganKdf = isi.vint();
                            saltBerkas = isi.ambil(16);
                            ivBerkas = isi.ambil(16);
                            periksaBerkas = (benderaEnkripsi & 0x0001) != 0
                                    ? isi.ambil(12) : null;
                        }
                        if (jenisRekaman == 0x05) tautan = true;
                        int lompat = (int) (awalRekaman + ukuranRekaman
                                - ekstra.pos);
                        if (lompat < 0 || lompat > ekstra.sisa())
                            throw new IOException("Kepala berkas RAR5 "
                                    + "rusak (rekaman ekstra).");
                        ekstra.pos += lompat;
                    }
                    boolean folder = (benderaBerkas & 0x0001) != 0
                            || nama.endsWith("/") || nama.endsWith("\\");
                    boolean terbelahSebelum = (benderaKepala & 0x0008) != 0;
                    boolean terbelahSesudah = (benderaKepala & 0x0010) != 0;
                    // Kepala bagian yang masih berlanjut menyimpan
                    // CRC data paket bagian itu; kepala bagian
                    // terakhir menyimpan CRC32 berkas utuh (samaran
                    // bila berkas terenkripsi memintanya).
                    VolumeRar.Bagian bagian = new VolumeRar.Bagian(
                            volumeKini, in.posisi, ukuranData,
                            crcBerkas, terbelahSesudah);
                    MesinArsipRar7z.lewatiTepat(in, ukuranData);
                    if (terbelahSebelum) {
                        if (tertunda == null) {
                            if (daftar.isEmpty() && nomorVolume == 0) {
                                String sebelum = VolumeRar
                                        .namaSebelumnya(volumeKini.getName());
                                if (sebelum != null)
                                    throw new MesinArsipRar7z.PerluVolumeBerikutnya(
                                            sebelum, true);
                            }
                            throw new IOException("Arsip RAR5 rusak: "
                                    + "berkas \"" + nama + "\" lanjutan "
                                    + "dari volume sebelumnya, tetapi "
                                    + "bagian sebelumnya tidak ada.");
                        }
                        if (!tertunda.nama.equals(nama))
                            throw new IOException("Arsip RAR5 rusak: "
                                    + "lanjutan berkas \"" + nama
                                    + "\" tidak cocok dengan berkas \""
                                    + tertunda.nama + "\" yang terbelah "
                                    + "dari volume sebelumnya; berkas "
                                    + "volume salah atau rusak.");
                        tertunda.bagian.add(bagian);
                        if (terenkripsi && !tertunda.folder
                                && !tertunda.tautan && !enkripsiEntri
                                        .containsKey(tertunda))
                            ArsipRar5Kepala.catatEnkripsiRar5(konteks, cacheKunci,
                                    enkripsiEntri, tertunda, nama,
                                    benderaEnkripsi, hitunganKdf,
                                    saltBerkas, ivBerkas, periksaBerkas);
                        if (!terbelahSesudah) {
                            tertunda.crcBerkas = crcBerkas;
                            tertunda = null;
                        }
                    } else {
                        if (tertunda != null)
                            throw new IOException("Arsip RAR5 rusak: "
                                    + "berkas \"" + tertunda.nama
                                    + "\" terbelah ke volume berikutnya "
                                    + "tetapi lanjutannya tidak ada; "
                                    + "berkas volume salah atau rusak.");
                        if ((benderaBerkas & 0x0008) != 0 && metode != 0
                                && !folder && !tautan)
                            throw new IOException("RAR5 terkompresi "
                                    + "dengan ukuran asli tidak "
                                    + "diketahui di kepala berkas \""
                                    + nama + "\" belum bisa diekstrak "
                                    + "mesin mandiri.");
                        VolumeRar.Entri entri = new VolumeRar.Entri();
                        entri.nama = nama;
                        entri.folder = folder;
                        entri.tautan = tautan;
                        entri.ukuranAsli = ukuranAsli;
                        entri.metode = metode;
                        entri.infoKompresi = infoKompresi;
                        entri.solid = (infoKompresi & 0x40) != 0;
                        entri.ukuranTakDiketahui =
                                (benderaBerkas & 0x0008) != 0;
                        entri.bagian.add(bagian);
                        daftar.add(entri);
                        if (terenkripsi && !folder && !tautan)
                            ArsipRar5Kepala.catatEnkripsiRar5(konteks, cacheKunci,
                                    enkripsiEntri, entri, nama,
                                    benderaEnkripsi, hitunganKdf,
                                    saltBerkas, ivBerkas, periksaBerkas);
                        if (terbelahSesudah) tertunda = entri;
                        else entri.crcBerkas = crcBerkas;
                    }
                }
            }
            // Berkas terbelah berarti pasti ada volume berikutnya,
            // walaupun blok akhir tidak menandainya.
            if (tertunda != null) lanjutVolume = true;
            if (!lanjutVolume) break;
            if (++nomorVolume > 10000)
                throw new IOException("Arsip RAR5 rusak: volume "
                        + "terlalu banyak.");
            volumeKini = VolumeRar.cariBerikutnya(volumeKini,
                    konteks.volumePilihan, true);
        }
        int jumlah = 0;
        DekoderRar5 dekoder = new DekoderRar5();
        for (VolumeRar.Entri entri : daftar) {
            if (entri.folder) {
                MesinArsipRar7z.berkasAman(tujuan, entri.nama).mkdirs();
                continue;
            }
            if (entri.tautan) {
                // Tautan simbolik/keras tidak dibuat demi keamanan.
                continue;
            }
            File keluar = MesinArsipRar7z.berkasAman(tujuan, entri.nama);
            boolean buang = keluar.getCanonicalPath()
                    .equals(tujuan.getCanonicalPath());
            if (!buang) {
                File induk = keluar.getParentFile();
                if (induk != null) induk.mkdirs();
            }
            // Semua berkas bukan folder lewat dekoder (termasuk
            // tersimpan dan kosong) supaya kamus solid utuh.
            MesinArsipRar7z.EnkripsiEntri enkripsi = enkripsiEntri.get(entri);
            long totalPaket = entri.totalPaket();
            long ukuranAsli = entri.ukuranTakDiketahui
                    ? totalPaket : entri.ukuranAsli;
            CRC32 crc = new CRC32();
            OutputStream dasarKeluar = buang ? MesinArsipRar7z.aliranBuang()
                    : new FileOutputStream(keluar);
            InputStream sumber = VolumeRar.aliranBagian(entri);
            long ukuranPaketDekode = totalPaket;
            if (enkripsi != null) {
                // Ukuran data termasuk bantalan enkripsi ke
                // kelipatan 16. Tersimpan: dekoder menerima
                // ukuran asli; terkompresi: blok terakhir
                // mengakhiri dekode dan bantalan tidak dibaca.
                sumber = MesinEnkripsiRar.aliranDekripsi(sumber,
                        enkripsi.kunci, enkripsi.iv);
                if (entri.metode == 0) ukuranPaketDekode = ukuranAsli;
            }
            try {
                try (InputStream in = sumber;
                        OutputStream out = new CheckedOutputStream(
                                dasarKeluar, crc)) {
                    dekoder.dekode(in, ukuranPaketDekode, ukuranAsli,
                            entri.infoKompresi, entri.solid, out);
                }
            } catch (IOException e) {
                // Hasil dekripsi sandi salah tidak ditinggalkan.
                if (enkripsi != null && !buang) keluar.delete();
                throw e;
            }
            if (entri.crcBerkas >= 0) {
                long crcDiharapkan = crc.getValue();
                if (enkripsi != null && enkripsi.crcSamaran)
                    crcDiharapkan = MesinEnkripsiRar.crcSamaranRar5(
                            enkripsi.kunciHash, crcDiharapkan);
                if (crcDiharapkan != entri.crcBerkas) {
                    if (enkripsi != null) {
                        if (!buang) keluar.delete();
                        throw new MesinArsipRar7z.SandiSalahException("Kata sandi "
                                + "arsip salah atau arsip RAR5 "
                                + "terenkripsi rusak; arsip belum "
                                + "bisa dibuka.");
                    }
                    throw new IOException("CRC32 berkas \"" + entri.nama
                            + "\" tidak cocok; arsip RAR5 rusak.");
                }
            }
            if (!buang) jumlah++;
        }
        if (jumlah == 0)
            throw new IOException("Arsip RAR5 tidak berisi berkas.");
        return jumlah;
    }
}
