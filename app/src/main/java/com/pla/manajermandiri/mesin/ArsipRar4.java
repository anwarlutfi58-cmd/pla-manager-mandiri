package com.pla.manajermandiri.mesin;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.CheckedOutputStream;

/** Ekstrak RAR4 (tersimpan + terkompresi LZ/PPM, solid,
 *  multi-volume, enkripsi sandi); pintu masuknya
 *  {@link MesinArsipRar7z}, kepala bloknya di
 *  {@link ArsipRar4Kepala}. */
final class ArsipRar4 {
    private ArsipRar4() {}

    /**
     * Ekstrak RAR4, termasuk multi-volume dan enkripsi sandi:
     * semua volume dibaca dulu kepalanya (berkas terbelah
     * dicatat bagian-bagiannya, bahan dekripsi berkas
     * terenkripsi dicatat dari kepala bagiannya yang pertama),
     * baru isinya didekode dari aliran gabungan antar volume
     * supaya kamus solid, aliran terkompresi, dan aliran
     * AES-CBC berkas terenkripsi yang terbelah di tengah jalan
     * tetap utuh. Kepala terenkripsi (-hp): kepala utama polos
     * di awal tiap volume menandai kepala berikutnya
     * terenkripsi AES-128. Volume berikutnya yang hilang
     * melempar {@link MesinArsipRar7z.PerluVolumeBerikutnya} sebelum ada berkas
     * yang ditulis; sandi yang belum ada melempar
     * {@link MesinArsipRar7z.PerluSandiException} saat kepala terenkripsi atau
     * berkas terenkripsi pertama ditemui.
     */
    static int ekstrakRar4(File arsip, File tujuan, MesinArsipRar7z.Konteks konteks)
            throws IOException {
        List<VolumeRar.Entri> daftar = new ArrayList<>();
        Map<VolumeRar.Entri, MesinArsipRar7z.EnkripsiEntri> enkripsiEntri =
                new IdentityHashMap<>();
        Map<String, MesinEnkripsiRar.KunciRar4> cacheKunci =
                new HashMap<>();
        VolumeRar.Entri tertunda = null;
        boolean arsipSolid = false;
        boolean gayaPart = false;
        File volumeKini = arsip;
        Set<String> dikunjungi = new HashSet<>();
        int nomorVolume = 0;
        while (true) {
            if (!dikunjungi.add(volumeKini.getCanonicalPath()))
                throw new IOException("Arsip RAR4 rusak: volume "
                        + volumeKini.getName() + " berputar kembali.");
            boolean lanjutVolume = false;
            // Tiap volume diawali tanda tangan dan kepala utama
            // polos; kepala terenkripsi baru mulai sesudahnya.
            boolean kepalaTerenkripsi = false;
            try (VolumeRar.AliranHitung in = new VolumeRar.AliranHitung(
                    new BufferedInputStream(
                            new FileInputStream(volumeKini), 65536))) {
                byte[] tanda = MesinArsipRar7z.bacaTepat(in, 7);
                if (tanda[0] != 0x52 || tanda[1] != 0x61
                        || tanda[2] != 0x72 || tanda[3] != 0x21
                        || tanda[4] != 0x1A || tanda[5] != 0x07
                        || tanda[6] != 0x00)
                    throw new IOException("Volume " + volumeKini.getName()
                            + " bukan volume RAR4; berkas volume itu "
                            + "salah atau rusak.");
                while (true) {
                    byte[] kepala = ArsipRar4Kepala.bacaKepalaRar4(in, kepalaTerenkripsi,
                            konteks, cacheKunci);
                    if (kepala == null) break; // habis tanpa blok akhir
                    int jenis = kepala[2] & 0xFF;
                    int bendera = MesinArsipRar7z.u16le(kepala, 3);
                    long ukuranTambahan = 0;
                    int awalSisa = 7;
                    if ((bendera & 0x8000) != 0) {
                        if (kepala.length < 11)
                            throw new IOException("Kepala blok RAR4 rusak.");
                        ukuranTambahan = MesinArsipRar7z.u32le(kepala, 7);
                        awalSisa = 11;
                    }
                    byte[] sisaKepala = new byte[kepala.length - awalSisa];
                    System.arraycopy(kepala, awalSisa, sisaKepala, 0,
                            sisaKepala.length);
                    if (jenis == 0x7B) { // blok akhir volume
                        lanjutVolume = (bendera & 0x0001) != 0;
                        MesinArsipRar7z.lewatiTepat(in, ukuranTambahan);
                        break;
                    }
                    if (jenis == 0x73) { // kepala utama
                        arsipSolid = (bendera & 0x0008) != 0;
                        gayaPart = (bendera & 0x0010) != 0;
                        if ((bendera & 0x0080) != 0) {
                            // Kepala berikutnya terenkripsi AES-128.
                            konteks.adaTerenkripsi = true;
                            if (konteks.sandi == null)
                                throw new MesinArsipRar7z.PerluSandiException("Arsip RAR4 "
                                        + "dengan kepala terenkripsi kata "
                                        + "sandi (AES-128); kata sandi "
                                        + "diperlukan untuk membukanya.");
                            kepalaTerenkripsi = true;
                        }
                        MesinArsipRar7z.lewatiTepat(in, ukuranTambahan);
                        continue;
                    }
                    if (jenis != 0x74) { // komentar/subblok/lainnya
                        MesinArsipRar7z.lewatiTepat(in, ukuranTambahan);
                        continue;
                    }
                    // Kepala berkas: ADD_SIZE adalah PACK_SIZE bagian
                    // ini, jadi sisaKepala mulai di UNP_SIZE.
                    if (sisaKepala.length < 21)
                        throw new IOException("Kepala berkas RAR4 rusak.");
                    long ukuranPaket = ukuranTambahan;
                    long ukuranAsli = MesinArsipRar7z.u32le(sisaKepala, 0);
                    long crcBerkas = MesinArsipRar7z.u32le(sisaKepala, 5);
                    int versiUnp = sisaKepala[13] & 0xFF;
                    int metode = sisaKepala[14] & 0xFF;
                    int ukuranNama = MesinArsipRar7z.u16le(sisaKepala, 15);
                    int pos = 21;
                    if ((bendera & 0x0100) != 0) { // berkas besar
                        if (sisaKepala.length < pos + 8 + ukuranNama)
                            throw new IOException("Kepala berkas RAR4 rusak.");
                        ukuranPaket |= MesinArsipRar7z.u32le(sisaKepala, pos) << 32;
                        ukuranAsli |= MesinArsipRar7z.u32le(sisaKepala, pos + 4) << 32;
                        pos += 8;
                    }
                    if (sisaKepala.length < pos + ukuranNama)
                        throw new IOException("Kepala berkas RAR4 rusak "
                                + "(nama).");
                    byte[] namaMentah = new byte[ukuranNama];
                    System.arraycopy(sisaKepala, pos, namaMentah, 0,
                            ukuranNama);
                    String nama = ArsipRar4Kepala.namaRar4(namaMentah,
                            (bendera & 0x0200) != 0);
                    boolean folder = (bendera & 0xE000) == 0xE000
                            || nama.endsWith("/") || nama.endsWith("\\");
                    // Berkas terenkripsi AES-128: salt 8 byte sesudah
                    // nama (sebelum waktu tambahan bila ada), data
                    // paket termasuk bantalan nol ke kelipatan 16.
                    // Kepala bagian lanjutan mengulang bendera dan
                    // salt yang sama; bahan dekripsi cukup dicatat
                    // dari bagian pertama yang menampakkannya.
                    boolean terenkripsi = (bendera & 0x0004) != 0
                            && !folder;
                    byte[] salt = null;
                    if (terenkripsi && (bendera & 0x0400) != 0) {
                        int awalSalt = pos + ukuranNama;
                        if (sisaKepala.length < awalSalt + 8)
                            throw new IOException("Kepala berkas RAR4 "
                                    + "rusak (salt enkripsi).");
                        salt = new byte[8];
                        System.arraycopy(sisaKepala, awalSalt, salt, 0, 8);
                    }
                    boolean terbelahSebelum = (bendera & 0x0001) != 0;
                    boolean terbelahSesudah = (bendera & 0x0002) != 0;
                    // Kepala bagian yang masih berlanjut menyimpan
                    // CRC data paket bagian itu; kepala bagian
                    // terakhir menyimpan CRC32 berkas utuh.
                    VolumeRar.Bagian bagian = new VolumeRar.Bagian(
                            volumeKini, in.posisi, ukuranPaket,
                            crcBerkas, terbelahSesudah);
                    MesinArsipRar7z.lewatiTepat(in, ukuranPaket);
                    if (terbelahSebelum) {
                        if (tertunda == null) {
                            if (daftar.isEmpty() && nomorVolume == 0) {
                                String sebelum = VolumeRar
                                        .namaSebelumnya(volumeKini.getName());
                                if (sebelum != null)
                                    throw new MesinArsipRar7z.PerluVolumeBerikutnya(
                                            sebelum, true);
                            }
                            throw new IOException("Arsip RAR4 rusak: "
                                    + "berkas \"" + nama + "\" lanjutan "
                                    + "dari volume sebelumnya, tetapi "
                                    + "bagian sebelumnya tidak ada.");
                        }
                        if (!tertunda.nama.equals(nama))
                            throw new IOException("Arsip RAR4 rusak: "
                                    + "lanjutan berkas \"" + nama
                                    + "\" tidak cocok dengan berkas \""
                                    + tertunda.nama + "\" yang terbelah "
                                    + "dari volume sebelumnya; berkas "
                                    + "volume salah atau rusak.");
                        tertunda.bagian.add(bagian);
                        if (terenkripsi && !enkripsiEntri
                                .containsKey(tertunda))
                            catatEnkripsiRar4(konteks, cacheKunci,
                                    enkripsiEntri, tertunda, nama, salt);
                        if (!terbelahSesudah) {
                            tertunda.crcBerkas = crcBerkas;
                            tertunda = null;
                        }
                    } else {
                        if (tertunda != null)
                            throw new IOException("Arsip RAR4 rusak: "
                                    + "berkas \"" + tertunda.nama
                                    + "\" terbelah ke volume berikutnya "
                                    + "tetapi lanjutannya tidak ada; "
                                    + "berkas volume salah atau rusak.");
                        VolumeRar.Entri entri = new VolumeRar.Entri();
                        entri.nama = nama;
                        entri.folder = folder;
                        entri.ukuranAsli = ukuranAsli;
                        entri.metode = metode;
                        entri.versiUnp = versiUnp;
                        entri.solid = arsipSolid
                                && (bendera & 0x0010) != 0;
                        entri.bagian.add(bagian);
                        daftar.add(entri);
                        if (terenkripsi)
                            catatEnkripsiRar4(konteks, cacheKunci,
                                    enkripsiEntri, entri, nama, salt);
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
                throw new IOException("Arsip RAR4 rusak: volume "
                        + "terlalu banyak.");
            volumeKini = VolumeRar.cariBerikutnya(volumeKini,
                    konteks.volumePilihan, gayaPart);
        }
        int jumlah = 0;
        DekoderRar4 dekoder = new DekoderRar4();
        for (VolumeRar.Entri entri : daftar) {
            if (entri.folder) {
                MesinArsipRar7z.berkasAman(tujuan, entri.nama).mkdirs();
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
            CRC32 crc = new CRC32();
            OutputStream dasarKeluar = buang ? MesinArsipRar7z.aliranBuang()
                    : new FileOutputStream(keluar);
            long totalPaket = entri.totalPaket();
            InputStream sumber = VolumeRar.aliranBagian(entri);
            if (enkripsi != null)
                sumber = MesinEnkripsiRar.aliranDekripsi(sumber,
                        enkripsi.kunci, enkripsi.iv);
            try {
                try (InputStream in = sumber;
                        OutputStream out = new CheckedOutputStream(
                                dasarKeluar, crc)) {
                    if (entri.metode == 0x30 && entri.versiUnp != 29) {
                        // Tersimpan versi lama: salin apa adanya
                        // (terenkripsi: sebesar ukuran asli,
                        // bantalan enkripsi tidak ikut disalin).
                        if (enkripsi == null
                                && totalPaket != entri.ukuranAsli)
                            throw new IOException("Arsip RAR4 rusak: "
                                    + "ukuran tersimpan tidak sama dengan "
                                    + "ukuran asli berkas \"" + entri.nama
                                    + "\".");
                        MesinArsipRar7z.salinTepat(in, out, enkripsi != null
                                ? entri.ukuranAsli : totalPaket);
                    } else {
                        dekoder.dekode(in, totalPaket, entri.ukuranAsli,
                                entri.metode, entri.versiUnp, entri.solid,
                                out);
                    }
                }
            } catch (IOException e) {
                // Hasil dekripsi sandi salah tidak ditinggalkan.
                if (enkripsi != null && !buang) keluar.delete();
                throw e;
            }
            if (crc.getValue() != entri.crcBerkas) {
                if (enkripsi != null) {
                    if (!buang) keluar.delete();
                    throw new MesinArsipRar7z.SandiSalahException("Kata sandi arsip "
                            + "salah atau arsip RAR4 terenkripsi "
                            + "rusak; arsip belum bisa dibuka.");
                }
                throw new IOException("CRC32 berkas \"" + entri.nama
                        + "\" tidak cocok; arsip RAR4 rusak.");
            }
            if (!buang) jumlah++;
        }
        if (jumlah == 0)
            throw new IOException("Arsip RAR4 tidak berisi berkas.");
        return jumlah;
    }

    /** Catat bahan dekripsi berkas RAR4 terenkripsi; sandi wajib ada. */
    private static void catatEnkripsiRar4(MesinArsipRar7z.Konteks konteks,
            Map<String, MesinEnkripsiRar.KunciRar4> cacheKunci,
            Map<VolumeRar.Entri, MesinArsipRar7z.EnkripsiEntri> enkripsiEntri,
            VolumeRar.Entri entri, String nama, byte[] salt)
            throws IOException {
        konteks.adaTerenkripsi = true;
        if (konteks.sandi == null)
            throw new MesinArsipRar7z.PerluSandiException("Arsip RAR4 "
                    + "terenkripsi kata sandi (AES-128, "
                    + "berkas \"" + nama + "\"); kata sandi "
                    + "diperlukan untuk membukanya.");
        MesinEnkripsiRar.KunciRar4 kunci =
                kunciRar4(konteks, cacheKunci, salt);
        enkripsiEntri.put(entri, new MesinArsipRar7z.EnkripsiEntri(
                kunci.kunci, kunci.iv, null, false));
    }

    /** Kunci RAR4 dari cache per salt (salt sama dipakai ulang RAR). */
    static MesinEnkripsiRar.KunciRar4 kunciRar4(MesinArsipRar7z.Konteks konteks,
            Map<String, MesinEnkripsiRar.KunciRar4> cache, byte[] salt) {
        String id = MesinArsipRar7z.kunciSalt(salt);
        MesinEnkripsiRar.KunciRar4 kunci = cache.get(id);
        if (kunci == null) {
            kunci = MesinEnkripsiRar.kunciRar4(konteks.sandi, salt);
            cache.put(id, kunci);
        }
        return kunci;
    }
}
