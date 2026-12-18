package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Uji sisa arsip: RAR5 terkompresi ukuran asli tidak diketahui,
 * 7z AdditionalStreamsInfo dengan nama eksternal dan folder
 * eksternal. Arsip 7z dibangun byte demi byte sesuai format dan
 * terverifikasi diterima 7-Zip; RAR5 memakai fixture kompresi
 * nyata yang kepalanya diubah menandai ukuran tak diketahui
 * (bendera berkas 0x0008, ukuran asli dinolkan, CRC kepala
 * dihitung ulang).
 */
final class UjiArsipTambahan extends UjiSisaArsip {
    private UjiArsipTambahan() {}

    static void ujiTambahan(File kerja) throws IOException {
        ujiRar5TakDiketahui(kerja);
        uji7zNamaEksternal(kerja);
        uji7zFolderEksternal(kerja);
        ujiSaringanTukarArm64();
    }

    // ---------- RAR5 ukuran asli tidak diketahui ----------

    static void ujiRar5TakDiketahui(File kerja) throws IOException {
        byte[] data = dariBase64(UjiArsipRar.FIXTURE_RAR5_KOMPRESI);
        int p = 8;
        while (p < data.length) {
            int awalCrc = p;
            p += 4;
            int awalUkuran = p;
            long[] v = vintBaca(data, p);
            long ukuranKepala = v[0];
            p = (int) v[1];
            int awalIsi = p;
            v = vintBaca(data, p);
            long jenis = v[0];
            p = (int) v[1];
            v = vintBaca(data, p);
            long benderaKepala = v[0];
            p = (int) v[1];
            long ekstra = 0;
            long ukuranData = 0;
            if ((benderaKepala & 1) != 0) {
                v = vintBaca(data, p);
                ekstra = v[0];
                p = (int) v[1];
            }
            if ((benderaKepala & 2) != 0) {
                v = vintBaca(data, p);
                ukuranData = v[0];
                p = (int) v[1];
            }
            if (jenis == 2) {
                int awalBendera = p;
                v = vintBaca(data, p);
                long benderaBerkas = v[0];
                p = (int) v[1];
                int awalAsli = p;
                v = vintBaca(data, p);
                p = (int) v[1];
                tulisVintPanjangSama(data, awalBendera, awalAsli,
                        benderaBerkas | 0x0008);
                tulisVintPanjangSama(data, awalAsli, p, 0);
                int totalKepala = (awalIsi - awalUkuran)
                        + (int) ukuranKepala;
                long crc = crc32(java.util.Arrays.copyOfRange(data,
                        awalUkuran, awalUkuran + totalKepala));
                for (int i = 0; i < 4; i++)
                    data[awalCrc + i] = (byte) (crc >> (8 * i));
            }
            p = awalIsi + (int) ukuranKepala + (int) ukuranData;
        }
        File arsip = tulis(kerja, "rar5-tak-diketahui.rar", data);
        File tujuan = new File(kerja, "keluar-rar5-tak-diketahui");
        int n = MesinArsipRar7z.ekstrak(arsip, tujuan);
        periksa(n == 2, "RAR5 ukuran tak diketahui jumlah berkas 2 (dapat "
                + n + ")");
        periksaCrc(tujuan, "audio.bin", 20000, 0x72e6db98L,
                "RAR5 ukuran tak diketahui");
        periksaCrc(tujuan, "teks.txt", 8600, 0xd01db920L,
                "RAR5 ukuran tak diketahui");
    }

    private static long[] vintBaca(byte[] d, int p) {
        long nilai = 0;
        int geser = 0;
        while (true) {
            int c = d[p++] & 0xFF;
            nilai |= (long) (c & 0x7F) << geser;
            if ((c & 0x80) == 0) return new long[]{nilai, p};
            geser += 7;
        }
    }

    private static void tulisVintPanjangSama(byte[] d, int awal, int akhir,
            long nilai) {
        for (int i = awal; i < akhir; i++) {
            int b = (int) (nilai & 0x7F);
            nilai >>>= 7;
            d[i] = (byte) (i < akhir - 1 ? b | 0x80 : b);
        }
        if (nilai != 0)
            throw new IllegalStateException("vint tidak muat");
    }

    // ---------- saringan Swap2/Swap4/ARM64 ----------
    // Fixture nyata 7z -m0=Swap2/Swap4/ARM64 -m1=Copy terverifikasi
    // di komputer; di sini transformasinya diuji langsung.

    private static void ujiSaringanTukarArm64() throws IOException {
        byte[] data = isiDua();
        for (int ukuran : new int[]{2, 4}) {
            ByteArrayOutputStream sekali = new ByteArrayOutputStream();
            SaringanTukar7z tukar = new SaringanTukar7z(sekali, ukuran);
            tukar.write(data, 0, data.length);
            tukar.selesai();
            ByteArrayOutputStream dua = new ByteArrayOutputStream();
            SaringanTukar7z balik = new SaringanTukar7z(dua, ukuran);
            byte[] terbalik = sekali.toByteArray();
            balik.write(terbalik, 0, terbalik.length);
            balik.selesai();
            periksa(java.util.Arrays.equals(dua.toByteArray(), data),
                    "saringan Swap" + ukuran + " bolak-balik sama");
        }
        // BL di posisi 2048 imm 0x10 tersimpan mutlak 0x210.
        byte[] kata = new byte[2048 + 8];
        kata[2048] = 0x10;
        kata[2049] = 0x02;
        kata[2052] = 0x20;
        kata[2051] = (byte) 0x94;
        kata[2055] = 0x14;
        ByteArrayOutputStream hasil = new ByteArrayOutputStream();
        SaringanArm64 arm64 = new SaringanArm64(hasil, null);
        arm64.write(kata, 0, kata.length);
        arm64.selesai();
        byte[] keluar = hasil.toByteArray();
        periksa(keluar[2048] == 0x10 && keluar[2049] == 0
                && keluar[2051] == (byte) 0x94 && keluar[2052] == 0x20,
                "saringan ARM64 BL mutlak kembali relatif");
    }

    // ---------- 7z aliran tambahan / eksternal ----------

    private static byte[] isiSatu() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 10; i++)
            sb.append("Halo Bos, ini isi berkas pertama. ");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] isiDua() {
        byte[] b = new byte[1024];
        for (int i = 0; i < b.length; i++) b[i] = (byte) i;
        return b;
    }

    private static byte[] namaUtf16() {
        return "halo.txt\0data/isi.bin\0"
                .getBytes(StandardCharsets.UTF_16LE);
    }

    private static void uji7zNamaEksternal(File kerja) throws IOException {
        byte[] nama = namaUtf16();
        byte[] paketUtama = gabung(isiSatu(), isiDua());
        ByteArrayOutputStream kepala = new ByteArrayOutputStream();
        kepala.write(0x01);
        kepala.write(0x03); // AdditionalStreamsInfo: nama
        kepala.write(infoAliran(0, nama.length, null, nama.length,
                crc32(nama)));
        kepala.write(0x04); // MainStreamsInfo
        kepala.write(infoAliran(nama.length, paketUtama.length,
                null, paketUtama.length, crc32(paketUtama), true));
        kepala.write(infoBerkas(new byte[]{0x01, 0x00}));
        kepala.write(0x00);
        File arsip = tulis(kerja, "nama-eksternal.7z",
                arsip7z(kepala.toByteArray(), gabung(nama, paketUtama)));
        File tujuan = new File(kerja, "keluar-nama-eksternal");
        int n = MesinArsipRar7z.ekstrak(arsip, tujuan);
        periksa(n == 2, "7z nama eksternal jumlah berkas 2 (dapat " + n
                + ")");
        periksaIsi(tujuan, "halo.txt", isiSatu(), "7z nama eksternal");
        periksaIsi(tujuan, "data/isi.bin", isiDua(), "7z nama eksternal");
    }

    private static void uji7zFolderEksternal(File kerja)
            throws IOException {
        byte[] definisiFolder = folderSalin();
        byte[] paketUtama = gabung(isiSatu(), isiDua());
        ByteArrayOutputStream kepala = new ByteArrayOutputStream();
        kepala.write(0x01);
        kepala.write(0x03); // AdditionalStreamsInfo: definisi folder
        kepala.write(infoAliran(0, definisiFolder.length, null,
                definisiFolder.length, crc32(definisiFolder)));
        kepala.write(0x04);
        kepala.write(infoAliran(definisiFolder.length,
                paketUtama.length, new byte[]{0x01, 0x00},
                paketUtama.length, crc32(paketUtama), true));
        ByteArrayOutputStream sifatNama = new ByteArrayOutputStream();
        sifatNama.write(0x00);
        sifatNama.write(namaUtf16());
        kepala.write(infoBerkas(sifatNama.toByteArray()));
        kepala.write(0x00);
        File arsip = tulis(kerja, "folder-eksternal.7z",
                arsip7z(kepala.toByteArray(),
                        gabung(definisiFolder, paketUtama)));
        File tujuan = new File(kerja, "keluar-folder-eksternal");
        int n = MesinArsipRar7z.ekstrak(arsip, tujuan);
        periksa(n == 2, "7z folder eksternal jumlah berkas 2 (dapat " + n
                + ")");
        periksaIsi(tujuan, "halo.txt", isiSatu(), "7z folder eksternal");
        periksaIsi(tujuan, "data/isi.bin", isiDua(),
                "7z folder eksternal");
    }

    private static byte[] folderSalin() {
        // 1 penyandi, id 1 byte Copy, tanpa pasangan ikat.
        return new byte[]{0x01, 0x01, 0x00};
    }

    private static byte[] infoAliran(long pos, long ukuranPaket,
            byte[] folderEksternal, long ukuranBongkar, long crcFolder)
            throws IOException {
        return infoAliran(pos, ukuranPaket, folderEksternal,
                ukuranBongkar, crcFolder, false);
    }

    /** StreamsInfo satu folder Copy; subaliran 2 bila diminta. */
    private static byte[] infoAliran(long pos, long ukuranPaket,
            byte[] folderEksternal, long ukuranBongkar, long crcFolder,
            boolean duaSub) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x06); // PackInfo
        out.write(u64(pos));
        out.write(u64(1));
        out.write(0x09);
        out.write(u64(ukuranPaket));
        out.write(0x00);
        out.write(0x07); // UnpackInfo
        out.write(0x0B);
        out.write(u64(1)); // jumlah folder
        if (folderEksternal == null) {
            out.write(0x00);
            out.write(folderSalin());
        } else {
            out.write(folderEksternal); // eksternal + indeks data
        }
        out.write(0x0C);
        out.write(u64(ukuranBongkar));
        out.write(0x0A);
        out.write(0x01);
        tulisU32le(out, crcFolder);
        out.write(0x00);
        if (duaSub) {
            out.write(0x08); // SubStreamsInfo
            out.write(0x0D);
            out.write(u64(2));
            out.write(0x09);
            out.write(u64(isiSatu().length));
            out.write(0x0A);
            out.write(0x01);
            tulisU32le(out, crc32(isiSatu()));
            tulisU32le(out, crc32(isiDua()));
            out.write(0x00);
        }
        out.write(0x00);
        return out.toByteArray();
    }

    private static byte[] infoBerkas(byte[] sifatNama) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x05);
        out.write(u64(2));
        out.write(0x11); // kName
        out.write(u64(sifatNama.length));
        out.write(sifatNama);
        out.write(0x00);
        return out.toByteArray();
    }

    private static byte[] arsip7z(byte[] kepala, byte[] paket)
            throws IOException {
        ByteArrayOutputStream awal = new ByteArrayOutputStream();
        tulisU64le(awal, paket.length);
        tulisU64le(awal, kepala.length);
        tulisU32le(awal, crc32(kepala));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[]{0x37, 0x7A, (byte) 0xBC, (byte) 0xAF, 0x27,
                0x1C, 0x00, 0x04});
        tulisU32le(out, crc32(awal.toByteArray()));
        out.write(awal.toByteArray());
        out.write(paket);
        out.write(kepala);
        return out.toByteArray();
    }

    /** UINT64 7z. */
    private static byte[] u64(long nilai) {
        if (nilai < 0x80) return new byte[]{(byte) nilai};
        for (int i = 1; i < 8; i++) {
            if (nilai < (1L << (7 * i))) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                out.write((int) (((0xFF << (8 - i)) & 0xFF)
                        | (nilai >> (8 * i))));
                for (int j = 0; j < i; j++)
                    out.write((int) (nilai >> (8 * j)) & 0xFF);
                return out.toByteArray();
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0xFF);
        tulisU64le(out, nilai);
        return out.toByteArray();
    }
}
