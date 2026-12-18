package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Pembaca MOBI/PRC/AZW3 tulisan sendiri: PalmDB, kepala
 * PalmDOC/MOBI, kompresi tanpa kompresi, PalmDOC, dan HUFF/CDIC
 * (jenis 17480). KF8/AZW3 dikenali dari versi MOBI dan EXTH;
 * aliran utama FDST dipakai (CSS aliran lain disebut ukurannya),
 * metadata EXTH ditampilkan. Urutan skeleton/fragment INDX KF8
 * direkonstruksi persis menurut posisi sisipnya; bila INDX
 * tidak lengkap, teks menurut aliran utama dan disebut apa
 * adanya. MOBI
 * terenkripsi/ber-DRM disebut apa adanya dan tidak dibuka.
 * Entri ekor (trailing entries) rekaman teks dibuang sebelum
 * dekompresi. Gambar rekaman disebut nama/format/ukuran.
 */
final class MesinMobiHuff {
    private MesinMobiHuff() {}

    static String baca(byte[] data) throws Exception {
        if (data.length < 78)
            throw new Exception("berkas MOBI terlalu kecil");
        int jumlahRekaman = MesinDokumenUtil.be16(data, 76);
        if (jumlahRekaman < 2 || 78 + jumlahRekaman * 8 > data.length)
            throw new Exception("kepala MOBI tidak terbaca");
        int[] offset = new int[jumlahRekaman + 1];
        for (int i = 0; i < jumlahRekaman; i++)
            offset[i] = (int) MesinDokumenUtil.be32(data, 78 + i * 8);
        offset[jumlahRekaman] = data.length;
        byte[] rekaman0 = rekaman(data, offset, 0);
        if (rekaman0.length < 16)
            throw new Exception("rekaman MOBI tidak terbaca");
        int kompresi = MesinDokumenUtil.be16(rekaman0, 0);
        long panjangTeks = MesinDokumenUtil.be32(rekaman0, 4);
        int jumlahRekamanTeks = MesinDokumenUtil.be16(rekaman0, 8);
        int enkripsi = MesinDokumenUtil.be16(rekaman0, 12);
        if (enkripsi != 0)
            throw new Exception("dokumen MOBI terenkripsi/ber-DRM "
                    + "(jenis enkripsi " + enkripsi + "); isi tidak "
                    + "bisa dibaca tanpa kunci");
        boolean adaMobi = rekaman0.length >= 20
                && rekaman0[16] == 'M' && rekaman0[17] == 'O'
                && rekaman0[18] == 'B' && rekaman0[19] == 'I';
        int pengkodean = adaMobi && rekaman0.length >= 32
                ? (int) MesinDokumenUtil.be32(rekaman0, 28) : 65001;
        int versiMobi = adaMobi && rekaman0.length >= 40
                ? (int) MesinDokumenUtil.be32(rekaman0, 36) : 0;
        Map<Integer, List<byte[]>> exth = adaMobi
                ? bacaExth(rekaman0) : new HashMap<>();
        boolean kf8 = versiMobi >= 8 || exth.containsKey(121);
        int indeksGambarPertama = adaMobi && rekaman0.length >= 112
                ? (int) MesinDokumenUtil.be32(rekaman0, 108) : -1;
        int benderaEkor = 0;
        if (adaMobi && rekaman0.length >= 244) {
            int panjangKepala = (int) MesinDokumenUtil.be32(rekaman0, 20);
            if (panjangKepala >= 0xE4)
                benderaEkor = MesinDokumenUtil.be16(rekaman0, 242);
        }

        PenguraiHuff huff = null;
        if (kompresi == 17480) {
            if (!adaMobi || rekaman0.length < 120)
                throw new Exception("kepala HUFF/CDIC MOBI tidak terbaca");
            int indeksHuff = (int) MesinDokumenUtil.be32(rekaman0, 112);
            int jumlahHuff = (int) MesinDokumenUtil.be32(rekaman0, 116);
            huff = new PenguraiHuff(data, offset, indeksHuff, jumlahHuff);
        } else if (kompresi != 1 && kompresi != 2) {
            throw new Exception("kompresi MOBI jenis " + kompresi
                    + " tidak terbaca mesin sendiri");
        }

        ByteArrayOutputStream teks = new ByteArrayOutputStream();
        for (int i = 1; i <= jumlahRekamanTeks && i < jumlahRekaman; i++) {
            byte[] rekaman = buangEkor(rekaman(data, offset, i),
                    benderaEkor);
            if (rekaman.length == 0) continue;
            byte[] hasil;
            if (kompresi == 1) hasil = rekaman;
            else if (kompresi == 2) hasil = dekompresiPalmDoc(rekaman);
            else hasil = huff.dekode(rekaman);
            teks.write(hasil, 0, hasil.length);
            if (panjangTeks > 0 && teks.size() >= panjangTeks) break;
        }
        byte[] mentah = teks.toByteArray();
        if (panjangTeks > 0 && mentah.length > panjangTeks)
            mentah = Arrays.copyOf(mentah, (int) panjangTeks);
        List<String> catatanKf8 = new ArrayList<>();
        if (kf8) mentah = aliranUtamaKf8(data, offset, mentah, catatanKf8);
        String html = pengkodean == 1252
                ? new String(mentah, java.nio.charset.Charset
                        .forName("windows-1252"))
                : new String(mentah, StandardCharsets.UTF_8);
        StringBuilder sb = new StringBuilder();
        if (kf8) sb.append("Format: KF8/AZW3 (versi MOBI ")
                .append(versiMobi).append(")\n");
        tambahMetadataExth(sb, exth, rekaman0);
        for (String c : catatanKf8) sb.append(c).append('\n');
        if (sb.length() > 0) sb.append('\n');
        sb.append(MesinDokumenChm.htmlKeTeks(html, new HashMap<>(), data, 0,
                null, new HashSet<>()));
        // Gambar rekaman mulai indeks gambar pertama.
        if (indeksGambarPertama > 0
                && indeksGambarPertama < jumlahRekaman) {
            List<String> gambar = new ArrayList<>();
            for (int i = indeksGambarPertama; i < jumlahRekaman; i++) {
                byte[] rekaman = rekaman(data, offset, i);
                if (MesinDokumenUtil.formatGambar("", rekaman) != null)
                    gambar.add(MesinDokumenUtil.keteranganGambar(
                            "rekaman gambar " + (i - indeksGambarPertama + 1),
                            rekaman, null));
            }
            if (!gambar.isEmpty()) {
                sb.append("\nGambar tertanam:\n");
                for (String g : gambar) sb.append(g).append('\n');
            }
        }
        String hasil = MesinDokumenUtil.rapikan(sb.toString());
        if (hasil.isEmpty())
            throw new Exception("isi MOBI tidak ditemukan");
        return hasil;
    }

    /** EXTH sesudah kepala MOBI: "EXTH", panjang, jumlah, catatan. */
    private static Map<Integer, List<byte[]>> bacaExth(byte[] rekaman0) {
        Map<Integer, List<byte[]>> hasil = new HashMap<>();
        if (rekaman0.length < 132) return hasil;
        long benderaExth = MesinDokumenUtil.be32(rekaman0, 128);
        int panjangKepala = (int) MesinDokumenUtil.be32(rekaman0, 20);
        int mulai = 16 + panjangKepala;
        if ((benderaExth & 0x40) == 0 || mulai < 16
                || mulai + 12 > rekaman0.length
                || rekaman0[mulai] != 'E' || rekaman0[mulai + 1] != 'X'
                || rekaman0[mulai + 2] != 'T' || rekaman0[mulai + 3] != 'H')
            return hasil;
        int jumlah = (int) MesinDokumenUtil.be32(rekaman0, mulai + 8);
        int p = mulai + 12;
        for (int i = 0; i < jumlah && p + 8 <= rekaman0.length; i++) {
            int jenis = (int) MesinDokumenUtil.be32(rekaman0, p);
            int panjang = (int) MesinDokumenUtil.be32(rekaman0, p + 4);
            if (panjang < 8 || p + panjang > rekaman0.length) break;
            hasil.computeIfAbsent(jenis, k -> new ArrayList<>())
                    .add(Arrays.copyOfRange(rekaman0, p + 8, p + panjang));
            p += (panjang + 3) & ~3;
        }
        return hasil;
    }

    private static String exthTeks(Map<Integer, List<byte[]>> exth,
                                   int jenis) {
        List<byte[]> daftar = exth.get(jenis);
        if (daftar == null || daftar.isEmpty()) return null;
        String s = new String(daftar.get(0), StandardCharsets.UTF_8)
                .replace("\0", "").trim();
        return s.isEmpty() ? null : s;
    }

    private static void tambahMetadataExth(StringBuilder sb,
                                           Map<Integer, List<byte[]>> exth,
                                           byte[] rekaman0) {
        String judul = exthTeks(exth, 503);
        if (judul == null && rekaman0.length >= 92) {
            int offsetNama = (int) MesinDokumenUtil.be32(rekaman0, 84);
            int panjangNama = (int) MesinDokumenUtil.be32(rekaman0, 88);
            if (offsetNama > 0 && panjangNama > 0
                    && offsetNama + panjangNama <= rekaman0.length)
                judul = new String(rekaman0, offsetNama, panjangNama,
                        StandardCharsets.UTF_8).trim();
        }
        if (judul != null && !judul.isEmpty())
            sb.append("Judul: ").append(judul).append('\n');
        String[][] bidang = {{"100", "Penulis"}, {"101", "Penerbit"},
                {"104", "ISBN"}, {"106", "Tanggal terbit"},
                {"524", "Bahasa"}};
        for (String[] b : bidang) {
            String nilai = exthTeks(exth, Integer.parseInt(b[0]));
            if (nilai != null)
                sb.append(b[1]).append(": ").append(nilai).append('\n');
        }
    }

    /**
     * FDST membagi aliran KF8: aliran 0 isi utama, aliran lain
     * biasanya CSS. Rekaman FDST/INDX dicari dari magic-nya.
     */
    private static byte[] aliranUtamaKf8(byte[] data, int[] offset,
                                         byte[] mentah,
                                         List<String> catatan) {
        int jumlahIndx = 0;
        byte[] hasil = mentah;
        List<byte[]> semuaRekaman = new ArrayList<>();
        for (int i = 0; i < offset.length - 1; i++)
            semuaRekaman.add(rekaman(data, offset, i));
        for (int i = 1; i < offset.length - 1; i++) {
            byte[] r = rekaman(data, offset, i);
            if (r.length >= 4 && r[0] == 'I' && r[1] == 'N'
                    && r[2] == 'D' && r[3] == 'X') jumlahIndx++;
            if (r.length < 20 || r[0] != 'F' || r[1] != 'D'
                    || r[2] != 'S' || r[3] != 'T') continue;
            int jumlahAliran = (int) MesinDokumenUtil.be32(r, 8);
            if (jumlahAliran <= 0 || 12 + jumlahAliran * 8 > r.length)
                continue;
            int mulai0 = (int) MesinDokumenUtil.be32(r, 12);
            int akhir0 = (int) MesinDokumenUtil.be32(r, 16);
            if (mulai0 >= 0 && akhir0 > mulai0 && akhir0 <= mentah.length)
                hasil = Arrays.copyOfRange(mentah, mulai0, akhir0);
            for (int a = 1; a < jumlahAliran; a++) {
                int mulai = (int) MesinDokumenUtil.be32(r, 12 + a * 8);
                int akhir = (int) MesinDokumenUtil.be32(r, 16 + a * 8);
                if (akhir > mulai)
                    catatan.add("[Aliran KF8 " + a + " (biasanya CSS): "
                            + (akhir - mulai) + " byte, tidak ditampilkan"
                            + " sebagai teks]");
            }
        }
        if (jumlahIndx > 0) {
            MesinMobiKf8.Hasil rekonstruksi =
                    MesinMobiKf8.rekonstruksi(semuaRekaman, hasil);
            if (rekonstruksi != null) {
                hasil = rekonstruksi.html;
                catatan.add("[KF8: " + rekonstruksi.skeleton + " skeleton dan "
                        + rekonstruksi.fragment + " fragment INDX"
                        + (rekonstruksi.ordt > 0 ? "; label diterjemahkan tabel ORDT "
                        + rekonstruksi.ordt + " entri" : "")
                        + (rekonstruksi.ligaturDiperluas > 0 ? "; ligatur LIGT diperluas "
                        + rekonstruksi.ligaturDiperluas + " kali" : rekonstruksi.ligt > 0
                        ? "; tabel ligatur LIGT " + rekonstruksi.ligt + " entri" : "")
                        + "; urutan sisipan direkonstruksi persis menurut INDX]");
            } else {
                catatan.add("[KF8: " + jumlahIndx + " rekaman INDX "
                        + "skeleton/fragment; urutan sisipan belum "
                        + "direkonstruksi persis, teks menurut "
                        + "aliran utama]");
            }
        }
        return hasil;
    }

    private static byte[] rekaman(byte[] data, int[] offset, int indeks) {
        int mulai = offset[indeks];
        int akhir = Math.min(offset[indeks + 1], data.length);
        if (mulai < 0 || akhir <= mulai) return new byte[0];
        return Arrays.copyOfRange(data, mulai, akhir);
    }

    /** Buang entri ekor rekaman teks menurut bendera kepala MOBI. */
    private static byte[] buangEkor(byte[] rekaman, int bendera) {
        if (bendera == 0 || rekaman.length == 0) return rekaman;
        int buang = 0;
        int benderaGeser = bendera >>> 1;
        while (benderaGeser != 0) {
            if ((benderaGeser & 1) != 0)
                buang += ukuranVarintBelakang(rekaman, buang);
            benderaGeser >>>= 1;
        }
        if ((bendera & 1) != 0)
            buang += (rekaman[rekaman.length - 1] & 3) + 1;
        if (buang <= 0 || buang >= rekaman.length) return rekaman;
        return Arrays.copyOf(rekaman, rekaman.length - buang);
    }

    private static int ukuranVarintBelakang(byte[] rekaman, int sudahBuang) {
        int ukuran = 0;
        for (int i = rekaman.length - 1 - sudahBuang; i >= 0; i--) {
            ukuran++;
            if ((rekaman[i] & 0x80) != 0) break;
            if (ukuran > 4) break;
        }
        return ukuran;
    }

    private static byte[] dekompresiPalmDoc(byte[] data) {
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        int i = 0;
        while (i < data.length) {
            int b = data[i++] & 0xFF;
            if (b == 0) {
                keluar.write(0);
            } else if (b >= 1 && b <= 8) {
                for (int k = 0; k < b && i < data.length; k++)
                    keluar.write(data[i++]);
            } else if (b <= 0x7F) {
                keluar.write(b);
            } else if (b <= 0xBF) {
                if (i >= data.length) break;
                int b2 = data[i++] & 0xFF;
                int jarak = (((b << 8) | b2) >> 3) & 0x7FF;
                int panjang = (b2 & 7) + 3;
                for (int k = 0; k < panjang; k++) {
                    byte[] sejauhIni = keluar.toByteArray();
                    int idx = sejauhIni.length - jarak;
                    keluar.write(idx >= 0 && idx < sejauhIni.length
                            ? sejauhIni[idx] : ' ');
                }
            } else {
                keluar.write(' ');
                keluar.write(b ^ 0x80);
            }
        }
        return keluar.toByteArray();
    }

    /** Pengurai HUFF/CDIC: tabel kode Huffman + kamus frasa. */
    private static final class PenguraiHuff {
        private final long[] tabelPertama = new long[256];
        private final long[] kodeMin = new long[33];
        private final long[] kodeMaks = new long[33];
        private final List<byte[]> frasaMentah = new ArrayList<>();
        private final List<Boolean> frasaLiteral = new ArrayList<>();
        private final byte[][] frasaHasil;
        private final boolean[] frasaSelesai;

        PenguraiHuff(byte[] data, int[] offset, int indeksHuff,
                     int jumlahHuff) throws Exception {
            if (indeksHuff <= 0 || jumlahHuff < 2
                    || indeksHuff + jumlahHuff > offset.length - 1)
                throw new Exception("rekaman HUFF/CDIC MOBI tidak terbaca");
            byte[] huff = rekaman(data, offset, indeksHuff);
            if (huff.length < 24 || huff[0] != 'H' || huff[1] != 'U'
                    || huff[2] != 'F' || huff[3] != 'F')
                throw new Exception("rekaman HUFF MOBI tidak terbaca");
            int tabel1 = (int) MesinDokumenUtil.be32(huff, 8);
            int tabel2 = (int) MesinDokumenUtil.be32(huff, 12);
            if (tabel1 + 256 * 4 > huff.length
                    || tabel2 + 64 * 4 > huff.length)
                throw new Exception("tabel HUFF MOBI terpotong");
            for (int i = 0; i < 256; i++)
                tabelPertama[i] = MesinDokumenUtil.be32(huff, tabel1 + i * 4);
            for (int panjang = 1; panjang <= 32; panjang++) {
                long min = MesinDokumenUtil.be32(huff,
                        tabel2 + (panjang - 1) * 8);
                long maks = MesinDokumenUtil.be32(huff,
                        tabel2 + (panjang - 1) * 8 + 4);
                kodeMin[panjang] = min << (32 - panjang);
                kodeMaks[panjang] = ((maks + 1) << (32 - panjang)) - 1;
            }
            for (int r = 1; r < jumlahHuff; r++) {
                byte[] cdic = rekaman(data, offset, indeksHuff + r);
                if (cdic.length < 16 || cdic[0] != 'C' || cdic[1] != 'D'
                        || cdic[2] != 'I' || cdic[3] != 'C')
                    throw new Exception("rekaman CDIC MOBI tidak terbaca");
                long totalFrasa = MesinDokumenUtil.be32(cdic, 8);
                int bit = (int) MesinDokumenUtil.be32(cdic, 12);
                if (bit < 0 || bit > 24)
                    throw new Exception("kepala CDIC MOBI tidak terbaca");
                int dalamRekaman = (int) Math.min(1 << bit,
                        totalFrasa - frasaMentah.size());
                for (int i = 0; i < dalamRekaman; i++) {
                    int geser = MesinDokumenUtil.be16(cdic, 16 + i * 2);
                    int posisi = 16 + geser;
                    if (posisi + 2 > cdic.length)
                        throw new Exception("frasa CDIC MOBI terpotong");
                    int kepala = MesinDokumenUtil.be16(cdic, posisi);
                    int panjang = kepala & 0x7FFF;
                    boolean literal = (kepala & 0x8000) != 0;
                    if (posisi + 2 + panjang > cdic.length)
                        throw new Exception("frasa CDIC MOBI terpotong");
                    frasaMentah.add(Arrays.copyOfRange(cdic, posisi + 2,
                            posisi + 2 + panjang));
                    frasaLiteral.add(literal);
                }
            }
            if (frasaMentah.isEmpty())
                throw new Exception("kamus CDIC MOBI kosong");
            frasaHasil = new byte[frasaMentah.size()][];
            frasaSelesai = new boolean[frasaMentah.size()];
        }

        byte[] dekode(byte[] aliran) throws Exception {
            ByteArrayOutputStream keluar = new ByteArrayOutputStream();
            long[] bit = {0};
            int totalBit = aliran.length * 8;
            while (bit[0] < totalBit) {
                int nomor = bacaKode(aliran, bit);
                if (nomor < 0) break;
                byte[] frasa = frasa(nomor, 0);
                keluar.write(frasa, 0, frasa.length);
                if (keluar.size() > 16 * 1024 * 1024)
                    throw new Exception("hasil HUFF/CDIC terlalu besar");
            }
            return keluar.toByteArray();
        }

        private byte[] frasa(int nomor, int kedalaman) throws Exception {
            if (nomor < 0 || nomor >= frasaMentah.size())
                throw new Exception("nomor frasa CDIC di luar kamus");
            if (frasaSelesai[nomor]) return frasaHasil[nomor];
            if (kedalaman > 16)
                throw new Exception("frasa CDIC berputar terlalu dalam");
            byte[] hasil;
            if (frasaLiteral.get(nomor)) {
                hasil = frasaMentah.get(nomor);
            } else {
                // Isi frasa adalah aliran kode HUFF tersendiri.
                byte[] aliran = frasaMentah.get(nomor);
                ByteArrayOutputStream keluar = new ByteArrayOutputStream();
                long[] bit = {0};
                while (bit[0] < (long) aliran.length * 8) {
                    int anak = bacaKode(aliran, bit);
                    if (anak < 0) break;
                    byte[] bagian = frasa(anak, kedalaman + 1);
                    keluar.write(bagian, 0, bagian.length);
                    if (keluar.size() > 1024 * 1024)
                        throw new Exception("frasa CDIC terlalu besar");
                }
                hasil = keluar.toByteArray();
            }
            frasaHasil[nomor] = hasil;
            frasaSelesai[nomor] = true;
            return hasil;
        }

        /** Baca satu kode; kembalikan nomor frasa, -1 bila bit habis. */
        private int bacaKode(byte[] aliran, long[] bit) {
            long sisa = (long) aliran.length * 8 - bit[0];
            if (sisa <= 0) return -1;
            long kode = 0;
            for (int k = 0; k < 32; k++) {
                kode <<= 1;
                long posisi = bit[0] + k;
                if (posisi < (long) aliran.length * 8) {
                    int b = aliran[(int) (posisi >>> 3)] & 0xFF;
                    kode |= (b >>> (7 - (int) (posisi & 7))) & 1;
                }
            }
            long entri = tabelPertama[(int) (kode >>> 24)];
            int panjang = (int) (entri & 0x1F);
            boolean selesai = (entri & 0x80) != 0;
            long maks;
            if (selesai) {
                maks = (((entri >>> 8) + 1) << (32 - panjang)) - 1;
            } else {
                while (panjang < 32 && kode < kodeMin[panjang]) panjang++;
                maks = kodeMaks[panjang];
            }
            if (panjang <= 0 || panjang > 32 || panjang > sisa)
                return -1;
            if (kode > maks) return -1;
            long nomor = (maks - kode) >>> (32 - panjang);
            if (nomor >= frasaMentah.size()) return -1;
            bit[0] += panjang;
            return (int) nomor;
        }
    }
}
