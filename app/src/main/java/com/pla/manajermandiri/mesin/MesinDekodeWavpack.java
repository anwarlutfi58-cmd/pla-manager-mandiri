package com.pla.manajermandiri.mesin;
import java.io.IOException;
import java.util.*;
/** Dekoder WavPack 4/5 tulisan sendiri: dekorelasi, entropi
 * median, istilah silang, joint stereo, multikanal, hibrida
 * + koreksi .wvc lossless persis, DSD ke PCM, CRC diperiksa.
 * WavPack 1-3 legacy: MesinDekodeWavpackLegacy. */
final class MesinDekodeWavpack {
    private MesinDekodeWavpack() {}
    private static final int[] LAJU = {6000, 8000, 9600, 11025, 12000,
            16000, 22050, 24000, 32000, 44100, 48000, 64000, 88200, 96000, 192000};
    static MesinDekodePcm.Hasil dekode(byte[] b, int mulai,
            MesinDekodeOpsi opsi) throws IOException {
        if (MesinDekodeWavpackLegacy.legacy(b, mulai))
            return MesinDekodeWavpackLegacy.dekode(b, mulai, opsi);
        List<MesinWavpackKoreksi> koreksi = opsi != null
                && opsi.koreksiWvc != null
                ? MesinWavpackKoreksi.urai(opsi.koreksiWvc) : null;
        int indeksKoreksi = 0;
        boolean adaKoreksi = false, adaDsd = false;
        List<float[]> rentang = new ArrayList<>();
        List<Integer> kanalRentang = new ArrayList<>();
        int fs = 0, kanalTotal = 0, bytePer = 0;
        long maskKanal = 0;
        boolean hibrida = false;
        int pos = mulai;
        List<int[]> blokRentang = new ArrayList<>();
        List<float[]> apungRentang = new ArrayList<>();
        int sampelRentang = -1;
        while (pos + 32 <= b.length
                && MesinDekodePcm.teks(b, pos, "wvpk")) {
            long ukuranBlok = MesinDekodePcm.le32u(b, pos + 4);
            int versi = MesinDekodePcm.le16(b, pos + 8);
            if (versi < 0x400)
                throw new IOException("WavPack versi " + versi
                        + ".x (legacy, sebelum 4.0) belum bisa "
                        + "didekode sendiri; berkasnya menyamar "
                        + "sebagai WAV, jadi tidak dibunyikan "
                        + "sebagai derau PCM");
            if (versi < 0x402 || versi > 0x410)
                throw new IOException("WavPack versi 0x"
                        + Integer.toHexString(versi)
                        + " belum bisa didekode sendiri");
            long sampelBlok = MesinDekodePcm.le32u(b, pos + 20);
            int flags = MesinDekodePcm.le32(b, pos + 24);
            int crc = MesinDekodePcm.le32(b, pos + 28);
            long akhirBlok = pos + 8 + ukuranBlok;
            if (ukuranBlok < 24 || akhirBlok > b.length)
                throw new IOException("Blok WavPack terpotong");
            if (sampelBlok > 0) {
                Blok hasil;
                if ((flags & 0x80000000) != 0) {
                    adaDsd = true;
                    MesinDekodeWavpackDsd.Hasil dsd =
                            MesinDekodeWavpackDsd.dekodeBlok(b,
                                    pos + 32, (int) akhirBlok,
                                    (int) sampelBlok, flags, crc, LAJU);
                    hasil = new Blok();
                    hasil.apung = dsd.apung;
                    hasil.sampel = new int[dsd.apung.length];
                    hasil.kanal = dsd.kanal;
                    hasil.fs = dsd.fs;
                    hasil.frame = dsd.frame;
                    hasil.bytePer = 2;
                    hasil.maskKanal = dsd.maskKanal;
                } else {
                    hibrida |= (flags & 8) != 0;
                    MesinWavpackKoreksi k = null;
                    if (koreksi != null && (flags & 8) != 0) {
                        if (indeksKoreksi >= koreksi.size())
                            throw new IOException("Berkas koreksi "
                                    + "WavPack (.wvc) tidak cocok: "
                                    + "blok koreksi kurang");
                        k = koreksi.get(indeksKoreksi);
                        if (k.sampel != sampelBlok)
                            throw new IOException("Berkas koreksi "
                                    + "WavPack (.wvc) tidak cocok "
                                    + "dengan berkas utamanya");
                        adaKoreksi = true;
                    }
                    if (koreksi != null) indeksKoreksi++;
                    hasil = dekodeBlok(b, pos + 32, (int) akhirBlok,
                            (int) sampelBlok, flags, crc, versi, k);
                }
                if (fs == 0) {
                    fs = hasil.fs;
                    bytePer = hasil.bytePer;
                }
                if (hasil.maskKanal != 0) maskKanal = hasil.maskKanal;
                if (sampelRentang < 0) sampelRentang = hasil.frame;
                if (hasil.frame != sampelRentang)
                    throw new IOException(
                            "Blok WavPack multikanal tidak sejajar");
                blokRentang.add(hasil.sampel);
                apungRentang.add(hasil.apung);
                kanalRentang.add(hasil.kanal);
                boolean akhir = (flags & 0x1000) != 0
                        || (flags & 0x800) == 0 && blokRentang.size() == 1
                        && (flags & 0x1000) == 0;
                // Blok tunggal lama tanpa bendera urutan.
                if (!akhir && akhirBlok + 32 <= b.length
                        && MesinDekodePcm.teks(b, (int) akhirBlok, "wvpk")
                        && (MesinDekodePcm.le32(b, (int) akhirBlok + 24)
                                & 0x800) != 0)
                    akhir = true;
                if (akhir) {
                    int kanal = 0;
                    for (int k : kanalRentang) kanal += k;
                    if (kanalTotal == 0) kanalTotal = kanal;
                    if (kanal != kanalTotal)
                        throw new IOException(
                                "Jumlah kanal WavPack berubah di tengah");
                    float[] antar = new float[sampelRentang * kanal];
                    double skala = 1.0 / (1L << (bytePer * 8 - 1));
                    int tulisKanal = 0;
                    for (int i = 0; i < blokRentang.size(); i++) {
                        int k = kanalRentang.get(i);
                        float[] apung = apungRentang.get(i);
                        int[] s = blokRentang.get(i);
                        for (int f = 0; f < sampelRentang; f++)
                            for (int c = 0; c < k; c++)
                                antar[f * kanal + tulisKanal + c] =
                                        apung != null ? apung[f * k + c]
                                                : (float) (s[f * k + c]
                                                        * skala);
                        tulisKanal += k;
                    }
                    rentang.add(antar);
                    blokRentang.clear();
                    apungRentang.clear();
                    kanalRentang.clear();
                    sampelRentang = -1;
                }
            }
            pos = (int) akhirBlok;
        }
        if (rentang.isEmpty() || fs <= 0)
            throw new IOException("Tidak ada blok audio WavPack");
        if (!blokRentang.isEmpty())
            throw new IOException("Rentang multikanal WavPack terpotong");
        int total = 0;
        for (float[] r : rentang) total += r.length;
        float[] antar = new float[total];
        int p = 0;
        for (float[] r : rentang) {
            System.arraycopy(r, 0, antar, p, r.length);
            p += r.length;
        }
        String nama = adaDsd ? "WavPack DSD ke PCM " + fs + " Hz"
                : "WavPack " + bytePer * 8 + "-bit" + (hibrida
                        ? adaKoreksi ? " hibrida + koreksi .wvc lossless"
                                : " hibrida (tanpa koreksi .wvc)"
                        : " lossless");
        return MesinDekodePcm.hasilStereo(antar, kanalTotal, fs,
                nama, maskKanal);
    }
    private static final class Blok {
        int[] sampel; float[] apung;
        int kanal, fs, bytePer, frame;
        long maskKanal;
    }
    private static Blok dekodeBlok(byte[] b, int mulai, int akhir,
                                   int sampel, int flags, int crc,
                                   int versi,
                                   MesinWavpackKoreksi koreksi)
            throws IOException {
        boolean mono = (flags & 4) != 0, palsu = (flags & 0x40000000) != 0;
        int kanalKode = mono || palsu ? 1 : 2;
        int bytePer = (flags & 3) + 1;
        int geser = (flags >> 13) & 0x1F;
        int indeksLaju = (flags >> 23) & 0xF;
        int fs = indeksLaju < 15 ? LAJU[indeksLaju] : 0;
        byte[] istilah = null, bobot = null, riwayat = null;
        byte[] vars = null, profil = null, aliran = null, shaping = null;
        int shapingMulai = 0, shapingPanjang = 0;
        byte[] infoPresisi = null, wvx = null;
        int infoPresisiMulai = 0, wvxMulai = 0, wvxPanjang = 0;
        boolean wvxBaru = false;
        int istilahMulai = 0, bobotMulai = 0, riwayatMulai = 0;
        int varsMulai = 0, profilMulai = 0, aliranMulai = 0;
        int istilahPanjang = 0, bobotPanjang = 0, riwayatPanjang = 0;
        int varsPanjang = 0, profilPanjang = 0, aliranPanjang = 0;
        long maskKanal = 0;
        int pos = mulai;
        while (pos + 2 <= akhir) {
            int idByte = b[pos] & 0xFF;
            int id = idByte & 0x3F;
            boolean ganjil = (idByte & 0x40) != 0;
            boolean besar = (idByte & 0x80) != 0;
            int kepala = besar ? 4 : 2;
            if (pos + kepala > akhir) break;
            int kata = besar
                    ? (b[pos + 1] & 0xFF) | ((b[pos + 2] & 0xFF) << 8)
                            | ((b[pos + 3] & 0xFF) << 16)
                    : b[pos + 1] & 0xFF;
            int panjang = kata * 2 - (ganjil ? 1 : 0);
            int isi = pos + kepala;
            if (panjang < 0 || isi + panjang > akhir)
                throw new IOException("Sub-blok WavPack terpotong");
            switch (id) {
                case 0x02:
                    istilah = b; istilahMulai = isi;
                    istilahPanjang = panjang; break;
                case 0x03:
                    bobot = b; bobotMulai = isi;
                    bobotPanjang = panjang; break;
                case 0x04:
                    riwayat = b; riwayatMulai = isi;
                    riwayatPanjang = panjang; break;
                case 0x05:
                    vars = b; varsMulai = isi;
                    varsPanjang = panjang; break;
                case 0x06:
                    profil = b; profilMulai = isi;
                    profilPanjang = panjang; break;
                case 0x07:
                    shaping = b; shapingMulai = isi;
                    shapingPanjang = panjang; break;
                case 0x0A:
                    aliran = b; aliranMulai = isi;
                    aliranPanjang = panjang; break;
                case 0x0D:
                    if (panjang >= 1) {
                        int c = b[isi] & 0xFF;
                        if (panjang >= 6) {
                            c = (c | ((b[isi + 2] & 0xF) << 8)) + 1;
                            maskKanal = (b[isi + 3] & 0xFFL)
                                    | ((b[isi + 4] & 0xFFL) << 8)
                                    | ((b[isi + 5] & 0xFFL) << 16);
                            if (panjang >= 7)
                                maskKanal |= (b[isi + 6] & 0xFFL) << 24;
                        } else {
                            for (int i = 1; i < panjang && i <= 4; i++)
                                maskKanal |= (b[isi + i] & 0xFFL)
                                        << ((i - 1) * 8);
                        }
                    }
                    break;
                case 0x27:
                    if (panjang >= 3) {
                        fs = (b[isi] & 0xFF) | ((b[isi + 1] & 0xFF) << 8)
                                | ((b[isi + 2] & 0xFF) << 16);
                        if (panjang >= 4)
                            fs |= (b[isi + 3] & 0x7F) << 24;
                    }
                    break;
                case 0x08: case 0x09:
                    infoPresisi = b; infoPresisiMulai = isi; break;
                case 0x0B:
                    throw new IOException("Berkas ini koreksi WavPack "
                            + "(.wvc), bukan berkas utama .wv");
                case 0x0C: case 0x2C:
                    wvx = b; wvxMulai = isi; wvxPanjang = panjang;
                    wvxBaru = id == 0x2C; break;
                case 0x0E:
                    throw new IOException("Sub-blok DSD di blok "
                            + "WavPack bukan DSD");
                default:
                    break; // metadata lain dilewati menurut ukurannya
            }
            pos = isi + kata * 2;
        }
        if (aliran == null || vars == null || fs <= 0)
            throw new IOException("Blok WavPack tidak lengkap");
        int jumlahPass = istilah == null ? 0 : istilahPanjang;
        if (jumlahPass > 16)
            throw new IOException("Pass dekorelasi WavPack terlalu banyak");
        MesinWavpackPass[] pass = new MesinWavpackPass[jumlahPass];
        int[] istilahNilai = new int[jumlahPass];
        int[] delta = new int[jumlahPass];
        for (int i = 0; i < jumlahPass; i++) {
            int v = istilah[istilahMulai + i] & 0xFF;
            istilahNilai[i] = (v & 31) - 5;
            delta[i] = v >> 5;
            int t = istilahNilai[i];
            if (!(t >= 1 && t <= 8 || t == 17 || t == 18
                    || t >= -3 && t <= -1))
                throw new IOException("Istilah dekorelasi WavPack "
                        + t + " tidak dikenal");
            if (t < 0 && kanalKode == 1)
                throw new IOException(
                        "Istilah silang WavPack di blok mono");
        }
        // Bobot/riwayat tersimpan mundur; pass jalan terbalik.
        int[][] bobotPass = new int[jumlahPass][kanalKode];
        int wi = 0;
        for (int i = 0; i < jumlahPass; i++)
            for (int c = 0; c < kanalKode; c++) {
                int v = wi < bobotPanjang
                        ? bobot[bobotMulai + wi] : 0;
                wi++;
                int w = v * 8;
                if (w > 0) w += (w + 64) >> 7;
                bobotPass[i][c] = w;
            }
        int[][][] riwayatPass = new int[jumlahPass][kanalKode][];
        int hp = 0;
        int[] galatAwal = null;
        if (versi == 0x402 && (flags & 8) != 0 && riwayat != null
                && riwayatPanjang >= kanalKode * 2) {
            galatAwal = new int[kanalKode];
            for (int c = 0; c < kanalKode; c++) {
                galatAwal[c] = MesinEntropiWavpack.exp2s(
                        (short) MesinDekodePcm.le16(
                                riwayat, riwayatMulai + hp));
                hp += 2;
            }
        }
        for (int i = 0; i < jumlahPass; i++) {
            int t = istilahNilai[i];
            for (int c = 0; c < kanalKode; c++) {
                int jumlah = t < 0 ? 1 : t >= 17 ? 2 : t;
                riwayatPass[i][c] = new int[jumlah];
                for (int j = 0; j < jumlah; j++) {
                    if (hp + 2 <= riwayatPanjang) {
                        riwayatPass[i][c][j] = MesinEntropiWavpack
                                .exp2s((short) MesinDekodePcm.le16(
                                        riwayat, riwayatMulai + hp));
                        hp += 2;
                    }
                }
            }
        }
        for (int i = 0; i < jumlahPass; i++) {
            int sumber = jumlahPass - 1 - i;
            pass[i] = new MesinWavpackPass(istilahNilai[sumber], delta[sumber],
                    bobotPass[sumber], riwayatPass[sumber]);
        }
        MesinEntropiWavpack entropi = new MesinEntropiWavpack(
                aliran, aliranMulai, aliranPanjang, kanalKode,
                vars, varsMulai, varsPanjang,
                (flags & 8) != 0, (flags & 0x200) != 0,
                (flags & 0x400) != 0, profil, profilMulai,
                profilPanjang,
                koreksi == null ? null : koreksi.aliran,
                koreksi == null ? 0 : koreksi.aliranMulai,
                koreksi == null ? 0 : koreksi.aliranPanjang);
        int kanalKeluar = palsu ? 2 : kanalKode;
        int[] keluar = new int[sampel * kanalKeluar];
        boolean apung = (flags & 0x80) != 0;
        boolean int32 = (flags & 0x100) != 0;
        float[] keluarApung = apung
                ? new float[sampel * kanalKeluar] : null;
        if (wvx == null && koreksi != null && koreksi.wvx != null) {
            wvx = koreksi.wvx;
            wvxMulai = koreksi.wvxMulai;
            wvxPanjang = koreksi.wvxPanjang;
            wvxBaru = koreksi.wvxBaru;
        }
        MesinWavpackPresisi presisi = wvx != null
                ? new MesinWavpackPresisi(wvx, wvxMulai, wvxPanjang,
                        wvxBaru, apung)
                : null;
        if ((apung || int32) && infoPresisi == null)
            throw new IOException("Info presisi WavPack hilang");
        if (shaping == null && koreksi != null
                && koreksi.shaping != null) {
            shaping = koreksi.shaping;
            shapingMulai = koreksi.shapingMulai;
            shapingPanjang = koreksi.shapingPanjang;
        }
        MesinWavpackKoreksi.Shaping bentuk = koreksi == null
                ? null : new MesinWavpackKoreksi.Shaping(
                        shaping, shapingMulai, shapingPanjang,
                        kanalKode, (flags & 0x20000000) != 0,
                        galatAwal);
        boolean silang = (flags & 0x20) != 0;
        for (MesinWavpackPass p : pass)
            if (p.istilah < 0) silang = true;
        int crcHitung = 0xFFFFFFFF;
        int[] nilai = new int[kanalKode];
        int[] persis = koreksi == null ? null : new int[kanalKode];
        int[] koreksiNilai = new int[kanalKode];
        for (int f = 0; f < sampel; f++) {
            for (int c = 0; c < kanalKode; c++) {
                nilai[c] = entropi.baca(c);
                koreksiNilai[c] = entropi.koreksiTerakhir();
                if (persis != null)
                    persis[c] = nilai[c] + koreksiNilai[c];
            }
            for (MesinWavpackPass p : pass)
                p.terapkan(nilai, silang ? persis : null);
            if (persis != null && !silang)
                for (int c = 0; c < kanalKode; c++)
                    persis[c] = nilai[c] + koreksiNilai[c];
            if ((flags & 0x10) != 0 && kanalKode == 2) {
                nilai[1] = nilai[1] - (nilai[0] >> 1);
                nilai[0] = nilai[0] + nilai[1];
                if (persis != null) {
                    persis[1] = persis[1] - (persis[0] >> 1);
                    persis[0] = persis[0] + persis[1];
                }
            }
            if (persis != null) {
                if (bentuk != null && (flags & 0x40) != 0)
                    for (int c = 0; c < kanalKode; c++)
                        persis[c] = bentuk.terapkan(c, persis[c],
                                persis[c] - nilai[c]);
                System.arraycopy(persis, 0, nilai, 0, kanalKode);
            }
            if (kanalKode == 1) crcHitung = crcHitung * 3 + nilai[0];
            else crcHitung = crcHitung * 9 + nilai[0] * 3 + nilai[1];
            for (int c = 0; c < kanalKeluar; c++) {
                int x = nilai[palsu ? 0 : c];
                // Stereo palsu: presisi dibaca sekali, lalu disalin.
                if (palsu && c == 1) {
                    keluar[f * kanalKeluar + c] =
                            keluar[f * kanalKeluar];
                    if (keluarApung != null)
                        keluarApung[f * kanalKeluar + c] =
                                keluarApung[f * kanalKeluar];
                    continue;
                }
                if (apung) {
                    keluarApung[f * kanalKeluar + c] = presisi != null
                            ? presisi.bangunFloat(x, infoPresisi,
                                    infoPresisiMulai)
                            : MesinWavpackPresisi.bangunFloatTanpaWvx(
                                    x, infoPresisi, infoPresisiMulai);
                } else if (int32) {
                    int[] geserTambahan = {0};
                    int y = presisi != null
                            ? presisi.bangunInt32(x, infoPresisi,
                                    infoPresisiMulai)
                            : MesinWavpackPresisi.bangunInt32TanpaWvx(
                                    x, infoPresisi, infoPresisiMulai,
                                    geserTambahan);
                    keluar[f * kanalKeluar + c] =
                            y << (geser + geserTambahan[0]);
                } else {
                    keluar[f * kanalKeluar + c] = x << geser;
                }
            }
        }
        int crcBanding = koreksi == null ? crc : koreksi.crc;
        if (crcHitung != crcBanding)
            throw new IOException("Blok WavPack rusak (CRC tidak cocok)");
        if (presisi != null) presisi.periksaCrc();
        Blok hasil = new Blok();
        hasil.sampel = keluar;
        hasil.apung = keluarApung;
        hasil.kanal = kanalKeluar;
        hasil.frame = sampel;
        hasil.fs = fs;
        hasil.bytePer = bytePer;
        hasil.maskKanal = maskKanal;
        return hasil;
    }
}
