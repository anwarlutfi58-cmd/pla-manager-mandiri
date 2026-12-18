package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.zip.CRC32;

/**
 * Dekoder APE (Monkey's Audio) tulisan sendiri untuk versi
 * berkas 3.80-3.99 (4110 dibaca sebagai 3990), semua level
 * kompresi, 8/16/24/32-bit dan float 32-bit (MACF),
 * mono/stereo/multikanal. Pivot besar, multikanal, 24/32-bit
 * dan float terbukti fixture enkoder resmi (CRC cocok);
 * 3.80-3.92 didekode MesinApeLama dan terbukti CRC cocok
 * serta PCM persis pada bingkai utuh fixture resmi
 * fate-suite. Di bawah 3.80 ditolak.
 * CRC tiap bingkai diperiksa; bingkai 24-bit
 * yang gagal dicoba ulang dengan aritmetika 64-bit (bentuk
 * interim penulis lama).
 */
final class MesinDekodeApe {
    private MesinDekodeApe() {
    }

    static MesinDekodePcm.Hasil dekode(byte[] b, int mulai)
            throws IOException {
        if (mulai + 6 > b.length
                || !MesinDekodePcm.teks(b, mulai, "MAC"))
            throw new IOException("Bukan berkas APE");
        boolean apung = b[mulai + 3] == 'F';
        int versi = MesinDekodePcm.le16(b, mulai + 4);
        if (versi == 4110) versi = 3990;
        if (versi < 3800 || versi > 3990)
            throw new IOException("APE versi " + versi
                    + " belum bisa didekode sendiri (baru 3800-3990)");

        int level, flags, bit, kanal, fs;
        long blokPerBingkai, blokAkhir, totalBingkai;
        long[] seek;
        int awalBingkai;
        byte[] tabelBit = new byte[0];
        if (versi >= 3980) {
            long desc = MesinDekodePcm.le32u(b, mulai + 8);
            long kepala = MesinDekodePcm.le32u(b, mulai + 12);
            long seekByte = MesinDekodePcm.le32u(b, mulai + 16);
            long dataKepala = MesinDekodePcm.le32u(b, mulai + 20);
            int h = mulai + (int) desc;
            level = MesinDekodePcm.le16(b, h);
            flags = MesinDekodePcm.le16(b, h + 2);
            blokPerBingkai = MesinDekodePcm.le32u(b, h + 4);
            blokAkhir = MesinDekodePcm.le32u(b, h + 8);
            totalBingkai = MesinDekodePcm.le32u(b, h + 12);
            bit = MesinDekodePcm.le16(b, h + 16);
            kanal = MesinDekodePcm.le16(b, h + 18);
            fs = MesinDekodePcm.le32(b, h + 20);
            seek = bacaSeek(b, h + (int) kepala, (int) (seekByte / 4));
            awalBingkai = (int) (desc + kepala + seekByte + dataKepala);
        } else {
            level = MesinDekodePcm.le16(b, mulai + 6);
            flags = MesinDekodePcm.le16(b, mulai + 8);
            kanal = MesinDekodePcm.le16(b, mulai + 10);
            fs = MesinDekodePcm.le32(b, mulai + 12);
            long dataKepala = MesinDekodePcm.le32u(b, mulai + 16);
            totalBingkai = MesinDekodePcm.le32u(b, mulai + 24);
            blokAkhir = MesinDekodePcm.le32u(b, mulai + 28);
            bit = (flags & 1) != 0 ? 8 : ((flags & 8) != 0 ? 24 : 16);
            blokPerBingkai = versi >= 3950 ? 294912
                    : versi >= 3900 || level >= 4000 ? 73728 : 9216;
            int pos = mulai + 32;
            if ((flags & 4) != 0) pos += 4;
            long elemenSeek = totalBingkai;
            if ((flags & 16) != 0) {
                elemenSeek = MesinDekodePcm.le32u(b, pos);
                pos += 4;
            }
            if ((flags & 32) == 0) pos += (int) dataKepala;
            seek = bacaSeek(b, pos, (int) elemenSeek);
            awalBingkai = pos - mulai + (int) elemenSeek * 4;
            if (versi < 3810) {
                int bitPos = pos + (int) elemenSeek * 4;
                if (totalBingkai > 1_000_000
                        || bitPos + totalBingkai > b.length)
                    throw new IOException("Tabel bit APE rusak");
                tabelBit = java.util.Arrays.copyOfRange(b, bitPos,
                        bitPos + (int) totalBingkai);
                awalBingkai += (int) totalBingkai;
            }
        }
        if ((flags & 0x1000) != 0) apung = true;
        if (apung && bit != 32)
            throw new IOException("APE float bukan 32-bit");
        if (MesinApeFilter.tahapLevel(level) == null)
            throw new IOException("Level kompresi APE " + level
                    + " tidak dikenal");
        if (kanal < 1 || kanal > 32 || fs <= 0
                || (bit != 8 && bit != 16 && bit != 24 && bit != 32))
            throw new IOException("Kepala APE tidak masuk akal");
        if (level == 5000 && versi < 3930)
            throw new IOException("APE level 5000 sebelum 3.93 "
                    + "tidak dikenal formatnya");
        if (kanal > 2 && versi < 3990)
            throw new IOException("APE multikanal sebelum 3.99 "
                    + "belum bisa didekode sendiri");
        if (totalBingkai < 1 || totalBingkai > 1_000_000)
            throw new IOException("Jumlah bingkai APE tidak masuk akal");
        long totalBlok = blokAkhir
                + blokPerBingkai * (totalBingkai - 1);
        if (totalBlok < 0 || totalBlok > 200_000_000L)
            throw new IOException("APE terlalu besar untuk dimuat "
                    + "utuh di memori");

        // Aliran bingkai: tiap kata 4 byte dibalik urutannya.
        int awalFile = mulai + awalBingkai;
        if (awalFile < 0 || awalFile > b.length)
            throw new IOException("Berkas APE terpotong");
        byte[] aliran = new byte[b.length - awalFile];
        for (int i = 0; i + 4 <= aliran.length; i += 4) {
            aliran[i] = b[awalFile + i + 3];
            aliran[i + 1] = b[awalFile + i + 2];
            aliran[i + 2] = b[awalFile + i + 1];
            aliran[i + 3] = b[awalFile + i];
        }
        for (int i = aliran.length / 4 * 4; i < aliran.length; i++)
            aliran[i] = b[awalFile + i];

        int[][] sampel = new int[kanal][(int) totalBlok];
        for (int f = 0; f < totalBingkai; f++) {
            int blok = (int) (f == totalBingkai - 1
                    ? blokAkhir : blokPerBingkai);
            int geser = f == 0 || f >= seek.length ? 0
                    : (int) (seek[f] - awalBingkai);
            if (geser < 0) geser = 0;
            // Entri seek sudah menunjuk byte pertama bingkai
            // di aliran; sisa kata sebelumnya ada sebelum
            // entri itu. Hanya tabel bit (<3.81) menambah
            // lewatan bit di awal bingkai.
            int lewatiBit = f < tabelBit.length
                    ? tabelBit[f] & 0xFF : 0;
            int[][] hasil = dekodeBingkai(aliran, geser, lewatiBit,
                    blok, kanal, level, versi, bit, bit == 32);
            if (hasil == null && bit == 24 && versi >= 3930)
                hasil = dekodeBingkai(aliran, geser, lewatiBit, blok,
                        kanal, level, versi, bit, true);
            if (hasil == null)
                throw new IOException("Bingkai APE rusak (CRC)");
            int dasar = (int) (f * blokPerBingkai);
            for (int c = 0; c < kanal; c++)
                System.arraycopy(hasil[c], 0, sampel[c], dasar, blok);
        }

        float[] antar = new float[(int) totalBlok * kanal];
        if (apung) {
            // Sampel float dikode sebagai bilangan bulat hasil
            // transformasi bit IEEE: besarnya di-XOR 0x3c000000,
            // negatifnya dikomplemenkan. Balikkan di sini.
            for (int i = 0; i < totalBlok; i++)
                for (int c = 0; c < kanal; c++) {
                    int kode = sampel[c][i];
                    int besar = (kode >= 0 ? kode : ~kode)
                            ^ 0x3c000000;
                    int bitFloat = (kode >= 0 ? 0 : 0x80000000)
                            | besar;
                    antar[i * kanal + c] =
                            Float.intBitsToFloat(bitFloat);
                }
            return MesinDekodePcm.hasilStereo(antar, kanal, fs,
                    "APE float level " + level, 0);
        }
        double skala = 1.0 / (1L << (bit - 1));
        for (int i = 0; i < totalBlok; i++)
            for (int c = 0; c < kanal; c++)
                antar[i * kanal + c] = (float) (sampel[c][i] * skala);
        return MesinDekodePcm.hasilStereo(antar, kanal, fs,
                "APE " + bit + "-bit level " + level, 0);
    }

    private static long[] bacaSeek(byte[] b, int pos, int jumlah)
            throws IOException {
        if (jumlah < 0 || jumlah > 1_000_000
                || pos + jumlah * 4L > b.length)
            throw new IOException("Tabel seek APE rusak");
        long[] seek = new long[jumlah];
        long tambah = 0;
        for (int i = 0; i < jumlah; i++) {
            long v = MesinDekodePcm.le32u(b, pos + i * 4) + tambah;
            if (i > 0 && v < seek[i - 1]) {
                tambah += 1L << 32;
                v += 1L << 32;
            }
            seek[i] = v;
        }
        return seek;
    }

    /**
     * Dekode satu bingkai; null bila CRC tidak cocok.
     * Aliran berkode: stereo (selisih, tengah); multikanal
     * pasangan (0,1), (4,5), (6,7) berbentuk sama.
     */
    private static int[][] dekodeBingkai(byte[] aliran, int pos,
            int lewatiBit, int blok, int kanal, int level,
            int versi, int bit, boolean lebar64) throws IOException {
        long bitPos = (long) pos * 8 + lewatiBit;
        if (bitPos + 40 > (long) aliran.length * 8) return null;
        MesinApeLama.PembacaBit kepala =
                new MesinApeLama.PembacaBit(aliran, bitPos);
        long crcTersimpan = kepala.bit(32);
        boolean adaBendera = versi > 3820
                && (crcTersimpan & 0x80000000L) != 0;
        if (versi > 3820) crcTersimpan &= 0x7FFFFFFFL;
        int bendera = 0;
        if (adaBendera) bendera = (int) kepala.bit(32);
        if (kepala.galat) return null;
        long bitMulai = kepala.bitPos;
        int p = (int) (bitMulai / 8);
        if (versi >= 3900) {
            p++; // byte lewati sebelum range coder
            bitMulai = (long) p * 8;
        }

        int[][] keluar = new int[kanal][blok];
        boolean senyapSemua = kanal == 1
                ? (bendera & 3) != 0 : (bendera & 3) == 3;
        if (!senyapSemua && versi < 3930) {
            keluar = MesinApeLama.dekode(aliran, bitMulai, blok,
                    kanal, level, versi, bendera);
            if (keluar == null) return null;
        } else if (!senyapSemua) {
            boolean pseudo = kanal == 2 && (bendera & 4) != 0;
            int aliranKode = pseudo ? 1 : kanal;
            MesinApeFilter.Range range =
                    new MesinApeFilter.Range(aliran, p);
            MesinApeFilter.Rice[] rice =
                    new MesinApeFilter.Rice[aliranKode];
            MesinApeFilter.Nn[][] nn =
                    new MesinApeFilter.Nn[aliranKode][];
            MesinApeFilter.Prediktor[] pred =
                    new MesinApeFilter.Prediktor[aliranKode];
            int[][] tahap = MesinApeFilter.tahapLevel(level);
            for (int c = 0; c < aliranKode; c++) {
                rice[c] = new MesinApeFilter.Rice(range, versi, bit);
                nn[c] = new MesinApeFilter.Nn[tahap.length];
                for (int t = 0; t < tahap.length; t++)
                    nn[c][t] = new MesinApeFilter.Nn(
                            tahap[t][0], tahap[t][1], versi);
                pred[c] = new MesinApeFilter.Prediktor(versi, lebar64);
            }
            int[][] kode = new int[aliranKode][blok];
            // NN diterapkan atas seluruh bingkai per aliran
            // sebelum prediktor; entropi tetap selang-seling.
            int[][] mentah = new int[aliranKode][blok];
            // Semua kanal (termasuk multikanal) diambil satu
            // blok sekali jalan menurut urutan kanal, satu
            // range coder bersama, keadaan Rice sendiri-sendiri.
            for (int i = 0; i < blok; i++)
                for (int c = 0; c < aliranKode; c++)
                    mentah[c][i] = rice[c].dekode();
            for (int c = 0; c < aliranKode; c++) {
                int[] seq = mentah[c];
                for (int t = 0; t < tahap.length; t++) {
                    int[] berikut = new int[blok];
                    for (int i = 0; i < blok; i++)
                        berikut[i] = nn[c][t].langkah(seq[i]);
                    seq = berikut;
                }
                mentah[c] = seq;
            }
            for (int i = 0; i < blok; i++) {
                for (int c = 0; c < aliranKode; c++) {
                    long b = 0;
                    if (kanal == 2 && !pseudo)
                        b = c == 0
                                ? (i == 0 ? 0 : kode[1][i - 1])
                                : kode[0][i];
                    kode[c][i] = pred[c].langkah(mentah[c][i], b);
                }
            }
            if (pseudo) {
                keluar[0] = kode[0];
                keluar[1] = kode[0].clone();
            } else if (kanal == 1) {
                keluar[0] = kode[0];
            } else if (kanal == 2 && versi < 3950) {
                // 3.93-3.94: aliran bersilang, lalu
                // rekonstruksi tengah/selisih.
                for (int i = 0; i < blok; i++) {
                    int kiri = kode[0][i] - kode[1][i] / 2;
                    keluar[0][i] = kiri;
                    keluar[1][i] = kiri + kode[1][i];
                }
            } else if (kanal == 2) {
                for (int i = 0; i < blok; i++) {
                    int kiri = kode[1][i] - kode[0][i] / 2;
                    keluar[0][i] = kiri;
                    keluar[1][i] = kiri + kode[0][i];
                }
            } else {
                for (int c = 0; c < kanal; c++)
                    keluar[c] = kode[c];
                int[][] pasangan = kanal == 4
                        ? new int[][]{{0, 1}, {2, 3}}
                        : kanal == 6 ? new int[][]{{0, 1}, {4, 5}}
                        : new int[][]{{0, 1}, {4, 5}, {6, 7}};
                if (bit == 16 || bit == 24) {
                    for (int[] pas : pasangan) {
                        if (pas[1] >= kanal) continue;
                        for (int i = 0; i < blok; i++) {
                            int tengah = kode[pas[0]][i];
                            int selisih = kode[pas[1]][i];
                            int pertama = tengah - selisih / 2;
                            keluar[pas[0]][i] = pertama;
                            keluar[pas[1]][i] = pertama + selisih;
                        }
                    }
                }
            }
            if (kanal == 2 && !pseudo && versi >= 3950) {
                if ((bendera & 1) != 0)
                    java.util.Arrays.fill(keluar[0], 0);
                if ((bendera & 2) != 0)
                    java.util.Arrays.fill(keluar[1], 0);
            }
        }

        CRC32 crc = new CRC32();
        int bytePer = bit / 8;
        byte[] buf = new byte[4];
        for (int i = 0; i < blok; i++) {
            for (int c = 0; c < kanal; c++) {
                int v = keluar[c][i];
                if (bit == 8) {
                    crc.update((v + 128) & 0xFF);
                } else {
                    for (int k = 0; k < bytePer; k++)
                        buf[k] = (byte) (v >> (8 * k));
                    crc.update(buf, 0, bytePer);
                }
            }
        }
        long crcHitung = versi > 3820
                ? (crc.getValue() >>> 1) & 0x7FFFFFFFL
                : crc.getValue();
        if (crcHitung != crcTersimpan) return null;
        return keluar;
    }
}
