package com.pla.manajermandiri.mesin;

import java.io.IOException;

/** Baca info aliran, folder, subaliran, dan berkas dari
 *  kepala 7z; dipakai {@link Arsip7z}. */
final class Arsip7zInfo {
    private Arsip7zInfo() {}

    static InfoAliran7z bacaInfoAliran7z(PembacaVintArsip p)
            throws IOException {
        return bacaInfoAliran7z(p, null);
    }

    static InfoAliran7z bacaInfoAliran7z(PembacaVintArsip p,
            byte[][] dataTambahan) throws IOException {
        InfoAliran7z info = new InfoAliran7z();
        while (true) {
            int id = p.byteBerikut();
            if (id == 0x00) break;
            if (id == 0x06) { // kPackInfo
                info.posPaket = p.uint64();
                long jumlahPaket = p.uint64();
                if (jumlahPaket > 1000000)
                    throw new IOException("Arsip 7z rusak (aliran paket).");
                info.ukuranPaket = new long[(int) jumlahPaket];
                while (true) {
                    int sub = p.byteBerikut();
                    if (sub == 0x00) break;
                    if (sub == 0x09) { // kSize
                        for (int i = 0; i < jumlahPaket; i++)
                            info.ukuranPaket[i] = p.uint64();
                    } else if (sub == 0x0A) { // kCRC aliran paket: lewati
                        lewatiCrc7z(p, (int) jumlahPaket);
                    } else {
                        throw new IOException("Arsip 7z rusak (PackInfo 0x"
                                + MesinArsipRar7z.hex((byte) sub) + ").");
                    }
                }
            } else if (id == 0x07) { // kUnpackInfo
                int penanda = p.byteBerikut();
                if (penanda != 0x0B)
                    throw new IOException("Arsip 7z rusak (UnpackInfo).");
                long jumlahFolder = p.uint64();
                if (jumlahFolder > 100000)
                    throw new IOException("Arsip 7z rusak (jumlah folder).");
                int eksternal = p.byteBerikut();
                if (eksternal == 0) {
                    for (int i = 0; i < jumlahFolder; i++)
                        info.folder.add(bacaFolder7z(p));
                } else {
                    // Definisi folder ada di aliran tambahan.
                    long indeks = p.uint64();
                    if (dataTambahan == null || indeks < 0
                            || indeks >= dataTambahan.length)
                        throw new IOException("Arsip 7z rusak (indeks "
                                + "folder eksternal).");
                    PembacaVintArsip luar = new PembacaVintArsip(
                            dataTambahan[(int) indeks]);
                    for (int i = 0; i < jumlahFolder; i++)
                        info.folder.add(bacaFolder7z(luar));
                }
                penanda = p.byteBerikut();
                if (penanda != 0x0C)
                    throw new IOException("Arsip 7z rusak (CodersUnpackSize).");
                for (Folder7z f : info.folder) {
                    int totalKeluar = 0;
                    for (Penyandi7z s : f.penyandi) totalKeluar += s.aliranKeluar;
                    f.ukuranKeluarPenyandi = new long[totalKeluar];
                    for (int i = 0; i < totalKeluar; i++)
                        f.ukuranKeluarPenyandi[i] = p.uint64();
                }
                int berikut = p.byteBerikut();
                if (berikut == 0x0A) { // kCRC folder
                    boolean[] ada = new boolean[info.folder.size()];
                    long[] crc = bacaCrc7z(p, info.folder.size(), ada);
                    for (int i = 0; i < crc.length; i++) {
                        info.folder.get(i).crc = crc[i];
                        info.folder.get(i).adaCrc = ada[i];
                    }
                    berikut = p.byteBerikut();
                }
                if (berikut != 0x00)
                    throw new IOException("Arsip 7z rusak (akhir UnpackInfo).");
            } else if (id == 0x08) { // kSubStreamsInfo
                bacaInfoSubaliran7z(p, info);
            } else {
                throw new IOException("Arsip 7z rusak (StreamsInfo 0x"
                        + MesinArsipRar7z.hex((byte) id) + ").");
            }
        }
        // Ukuran bongkar folder = ukuran aliran keluar yang tidak terikat;
        // subaliran bawaan: satu, sebesar folder, CRC folder.
        for (Folder7z f : info.folder) {
            boolean[] keluarTerikat =
                    new boolean[f.ukuranKeluarPenyandi.length];
            for (int[] pasangan : f.pasanganIkat)
                if (pasangan[1] < keluarTerikat.length)
                    keluarTerikat[pasangan[1]] = true;
            for (int i = 0; i < keluarTerikat.length; i++)
                if (!keluarTerikat[i]) {
                    f.ukuranBongkar = f.ukuranKeluarPenyandi[i];
                    break;
                }
            if (f.ukuranSub == null) {
                f.ukuranSub = new long[]{f.ukuranBongkar};
                f.crcSub = new long[]{f.crc};
                f.adaCrcSub = new boolean[]{f.adaCrc};
            }
        }
        return info;
    }

    static Folder7z bacaFolder7z(PembacaVintArsip p) throws IOException {
        Folder7z f = new Folder7z();
        long jumlahPenyandi = p.uint64();
        if (jumlahPenyandi < 1 || jumlahPenyandi > 64)
            throw new IOException("Arsip 7z rusak (jumlah penyandi).");
        int totalMasuk = 0;
        int totalKeluar = 0;
        for (int i = 0; i < jumlahPenyandi; i++) {
            Penyandi7z s = new Penyandi7z();
            int utama = p.byteBerikut();
            int panjangId = utama & 0x0F;
            s.id = p.ambil(panjangId);
            if ((utama & 0x10) != 0) { // kompleks
                s.aliranMasuk = (int) p.uint64();
                s.aliranKeluar = (int) p.uint64();
            }
            if ((utama & 0x20) != 0) { // ada sifat
                long ukuranSifat = p.uint64();
                if (ukuranSifat > 1024)
                    throw new IOException("Arsip 7z rusak (sifat penyandi).");
                s.sifat = p.ambil((int) ukuranSifat);
            }
            f.penyandi.add(s);
            totalMasuk += s.aliranMasuk;
            totalKeluar += s.aliranKeluar;
        }
        int jumlahPasangan = totalKeluar - 1;
        f.pasanganIkat = new int[Math.max(0, jumlahPasangan)][2];
        boolean[] masukTerikat = new boolean[totalMasuk];
        for (int i = 0; i < jumlahPasangan; i++) {
            f.pasanganIkat[i][0] = (int) p.uint64();
            f.pasanganIkat[i][1] = (int) p.uint64();
            if (f.pasanganIkat[i][0] < totalMasuk)
                masukTerikat[f.pasanganIkat[i][0]] = true;
        }
        int jumlahPaket = totalMasuk - jumlahPasangan;
        if (jumlahPaket < 1)
            throw new IOException("Arsip 7z rusak (folder tanpa aliran "
                    + "paket).");
        f.daftarMasukPaket = new int[jumlahPaket];
        if (jumlahPaket == 1) {
            for (int i = 0; i < totalMasuk; i++)
                if (!masukTerikat[i]) f.daftarMasukPaket[0] = i;
        } else {
            // Banyak aliran paket: indeks masukan globalnya tersimpan
            // di kepala folder, urutan berkas.
            boolean[] sudah = new boolean[totalMasuk];
            for (int i = 0; i < jumlahPaket; i++) {
                long indeks = p.uint64();
                if (indeks < 0 || indeks >= totalMasuk
                        || masukTerikat[(int) indeks] || sudah[(int) indeks])
                    throw new IOException("Arsip 7z rusak (indeks aliran "
                            + "paket).");
                sudah[(int) indeks] = true;
                f.daftarMasukPaket[i] = (int) indeks;
            }
        }
        return f;
    }

    static void bacaInfoSubaliran7z(PembacaVintArsip p, InfoAliran7z info)
            throws IOException {
        // Ukuran bongkar folder dibutuhkan di sini; hitung dulu.
        for (Folder7z f : info.folder) {
            boolean[] keluarTerikat =
                    new boolean[f.ukuranKeluarPenyandi.length];
            for (int[] pasangan : f.pasanganIkat)
                if (pasangan[1] < keluarTerikat.length)
                    keluarTerikat[pasangan[1]] = true;
            for (int i = 0; i < keluarTerikat.length; i++)
                if (!keluarTerikat[i]) {
                    f.ukuranBongkar = f.ukuranKeluarPenyandi[i];
                    break;
                }
        }
        while (true) {
            int id = p.byteBerikut();
            if (id == 0x00) break;
            if (id == 0x0D) { // kNumUnpackStream
                for (Folder7z f : info.folder) {
                    long n = p.uint64();
                    if (n < 1 || n > 1000000)
                        throw new IOException("Arsip 7z rusak (subaliran).");
                    f.jumlahSub = (int) n;
                }
            } else if (id == 0x09) { // kSize: semua kecuali terakhir per folder
                for (Folder7z f : info.folder) {
                    f.ukuranSub = new long[f.jumlahSub];
                    long jumlah = 0;
                    for (int i = 0; i < f.jumlahSub - 1; i++) {
                        f.ukuranSub[i] = p.uint64();
                        jumlah += f.ukuranSub[i];
                    }
                    f.ukuranSub[f.jumlahSub - 1] = f.ukuranBongkar - jumlah;
                    if (f.ukuranSub[f.jumlahSub - 1] < 0)
                        throw new IOException("Arsip 7z rusak (ukuran subaliran).");
                }
            } else if (id == 0x0A) { // kCRC subaliran
                int total = 0;
                for (Folder7z f : info.folder) {
                    f.crcSub = new long[f.jumlahSub];
                    f.adaCrcSub = new boolean[f.jumlahSub];
                    total += f.jumlahSub;
                }
                int semuaAda = p.byteBerikut();
                boolean[][] ada = new boolean[info.folder.size()][];
                int jumlahAda = 0;
                for (int fi = 0; fi < info.folder.size(); fi++) {
                    Folder7z f = info.folder.get(fi);
                    ada[fi] = new boolean[f.jumlahSub];
                    if (semuaAda != 0) {
                        java.util.Arrays.fill(ada[fi], true);
                        jumlahAda += f.jumlahSub;
                    } else if (f.jumlahSub != 1 || !f.adaCrc) {
                        ada[fi] = bacaBitset7z(p, f.jumlahSub);
                        for (boolean a : ada[fi]) if (a) jumlahAda++;
                    } else {
                        // Satu subaliran: CRC-nya adalah CRC folder.
                        f.crcSub[0] = f.crc;
                        f.adaCrcSub[0] = true;
                    }
                }
                for (int fi = 0; fi < info.folder.size(); fi++) {
                    Folder7z f = info.folder.get(fi);
                    for (int si = 0; si < f.jumlahSub; si++) {
                        if (ada[fi][si]) {
                            f.crcSub[si] = MesinArsipRar7z.u32le(p.ambil(4), 0);
                            f.adaCrcSub[si] = true;
                        }
                    }
                }
            } else {
                throw new IOException("Arsip 7z rusak (SubStreamsInfo 0x"
                        + MesinArsipRar7z.hex((byte) id) + ").");
            }
        }
        for (Folder7z f : info.folder) {
            if (f.ukuranSub == null) {
                f.ukuranSub = new long[f.jumlahSub];
                if (f.jumlahSub == 1) f.ukuranSub[0] = f.ukuranBongkar;
            }
            if (f.crcSub == null) {
                f.crcSub = new long[f.jumlahSub];
                f.adaCrcSub = new boolean[f.jumlahSub];
                if (f.jumlahSub == 1) {
                    f.crcSub[0] = f.crc;
                    f.adaCrcSub[0] = f.adaCrc;
                }
            }
        }
    }

    static boolean[] bacaBitset7z(PembacaVintArsip p, int n) throws IOException {
        boolean[] hasil = new boolean[n];
        int topeng = 0;
        int b = 0;
        for (int i = 0; i < n; i++) {
            if (topeng == 0) {
                b = p.byteBerikut();
                topeng = 0x80;
            }
            hasil[i] = (b & topeng) != 0;
            topeng >>= 1;
        }
        return hasil;
    }

    static long[] bacaCrc7z(PembacaVintArsip p, int n, boolean[] ada)
            throws IOException {
        int semuaAda = p.byteBerikut();
        boolean[] bitset = semuaAda != 0 ? null : bacaBitset7z(p, n);
        long[] crc = new long[n];
        for (int i = 0; i < n; i++) {
            ada[i] = semuaAda != 0 || bitset[i];
            if (ada[i]) crc[i] = MesinArsipRar7z.u32le(p.ambil(4), 0);
        }
        return crc;
    }

    static void lewatiCrc7z(PembacaVintArsip p, int n) throws IOException {
        bacaCrc7z(p, n, new boolean[n]);
    }

    static void bacaInfoBerkas7z(PembacaVintArsip p, Kepala7z kepala)
            throws IOException {
        long jumlahBerkas = p.uint64();
        if (jumlahBerkas > 1000000)
            throw new IOException("Arsip 7z rusak (jumlah berkas).");
        int n = (int) jumlahBerkas;
        String[] nama = new String[n];
        boolean[] aliranKosong = new boolean[n];
        byte[] berkasKosongMentah = null;
        byte[] antiMentah = null;
        long[] atribut = new long[n];
        boolean[] adaAtribut = new boolean[n];
        while (true) {
            int id = p.byteBerikut();
            if (id == 0x00) break;
            long ukuran = p.uint64();
            if (ukuran > p.sisa())
                throw new IOException("Arsip 7z rusak (sifat berkas).");
            PembacaVintArsip sub = new PembacaVintArsip(p.b, p.pos, p.pos + (int) ukuran);
            p.pos += (int) ukuran;
            if (id == 0x11) { // kName
                int eksternal = sub.byteBerikut();
                PembacaVintArsip sumberNama = sub;
                if (eksternal != 0) {
                    // Nama UTF-16 ada di aliran tambahan.
                    long indeks = sub.uint64();
                    if (kepala.dataTambahan == null || indeks < 0
                            || indeks >= kepala.dataTambahan.length)
                        throw new IOException("Arsip 7z rusak (indeks "
                                + "nama eksternal).");
                    sumberNama = new PembacaVintArsip(
                            kepala.dataTambahan[(int) indeks]);
                }
                for (int i = 0; i < n; i++) {
                    StringBuilder sb = new StringBuilder();
                    while (true) {
                        if (sumberNama.sisa() < 2)
                            throw new IOException("Arsip 7z rusak (nama).");
                        int c = sumberNama.byteBerikut()
                                | (sumberNama.byteBerikut() << 8);
                        if (c == 0) break;
                        sb.append((char) c);
                    }
                    nama[i] = sb.toString();
                }
            } else if (id == 0x0E) { // kEmptyStream
                aliranKosong = bacaBitset7z(sub, n);
            } else if (id == 0x0F) { // kEmptyFile (ditafsirkan nanti)
                berkasKosongMentah = sub.ambil(sub.sisa());
            } else if (id == 0x10) { // kAnti (ditafsirkan nanti)
                antiMentah = sub.ambil(sub.sisa());
            } else if (id == 0x15) { // kWinAttrib
                int semuaAda = sub.byteBerikut();
                boolean[] bitset = semuaAda != 0 ? null
                        : bacaBitset7z(sub, n);
                int eksternal = sub.byteBerikut();
                PembacaVintArsip sumberAtribut = sub;
                if (eksternal != 0) {
                    long indeks = sub.uint64();
                    if (kepala.dataTambahan == null || indeks < 0
                            || indeks >= kepala.dataTambahan.length)
                        throw new IOException("Arsip 7z rusak (indeks "
                                + "atribut eksternal).");
                    sumberAtribut = new PembacaVintArsip(
                            kepala.dataTambahan[(int) indeks]);
                }
                for (int i = 0; i < n; i++) {
                    if (semuaAda != 0 || bitset[i]) {
                        atribut[i] = MesinArsipRar7z.u32le(
                                sumberAtribut.ambil(4), 0);
                        adaAtribut[i] = true;
                    }
                }
            }
            // Sifat lain (waktu, dummy, dst.) dilewati lewat ukuran.
        }
        int jumlahKosong = 0;
        for (boolean a : aliranKosong) if (a) jumlahKosong++;
        boolean[] berkasKosong = berkasKosongMentah == null
                ? new boolean[0]
                : bacaBitset7z(new PembacaVintArsip(berkasKosongMentah), jumlahKosong);
        boolean[] anti = antiMentah == null ? new boolean[0]
                : bacaBitset7z(new PembacaVintArsip(antiMentah), jumlahKosong);
        int indeksKosong = 0;
        for (int i = 0; i < n; i++) {
            Berkas7z b = new Berkas7z();
            b.nama = nama[i] == null ? "" : nama[i];
            b.adaAliran = !aliranKosong[i];
            if (aliranKosong[i]) {
                boolean kosong = indeksKosong < berkasKosong.length
                        && berkasKosong[indeksKosong];
                b.anti = indeksKosong < anti.length && anti[indeksKosong];
                indeksKosong++;
                b.folder = !kosong && !b.anti;
            }
            if (adaAtribut[i] && (atribut[i] & 0x10) != 0 && !b.adaAliran)
                b.folder = true;
            if (b.nama.endsWith("/") || b.nama.endsWith("\\"))
                b.folder = true;
            kepala.berkas.add(b);
        }
    }
}
