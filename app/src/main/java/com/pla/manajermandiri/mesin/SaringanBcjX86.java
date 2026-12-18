package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.OutputStream;

/**
 * Saringan BCJ x86 (penyandi 7z 03 03 01 03), sisi dekode.
 * Encoder mengubah alamat relatif 32 bit sesudah opcode CALL
 * (0xE8) / JMP (0xE9) menjadi alamat mutlak
 * (relatif + posisi opcode + 5 + offset awal); di sini diubah
 * kembali menjadi relatif. Encoder hanya mengonversi alamat
 * relatif yang byte tertingginya 0x00 atau 0xFF (alamat relatif
 * kecil yang masuk akal untuk CALL/JMP), dan byte tertinggi
 * alamat mutlak yang tersimpan selalu 0x00 atau 0xFF pula:
 * bila alamat mutlak sebenarnya menyeberang batas 16 MiB
 * (byte tertinggi 0x01, 0x02, dan seterusnya), yang disimpan
 * adalah perluasan tanda bit ke-24-nya. Karena itu hasil
 * pengurangan sederhana di sini bisa berbyte tertinggi bukan
 * 0x00/0xFF; alamat mutlak sebenarnya lalu dibangun kembali
 * dari 25 bit rendahnya (alamat mutlak sama dengan nilai
 * tersimpan modulo 0x02000000) dengan syarat alamat relatif
 * hasil berbyte tertinggi 0x00/0xFF.
 *
 * <p>Byte 0xE8/0xE9 yang muncul berdekatan (di dalam operand
 * instruksi sebelumnya atau pola tumpang tindih) tidak semuanya
 * boleh dikonversi: keadaan {@code prevMask} mengingat pola
 * kandidat terakhir dan tabel {@code MASK_KE_DIIZINKAN}
 * menentukan kandidat berikutnya boleh dikonversi atau harus
 * dilewati. Kandidat yang dilewati menggeser prevMask dengan
 * bit 1; konversi yang berhasil mengosongkan prevMask dan
 * melompati kelima byte instruksi.
 *
 * <p>Kasus tumpang tindih khusus: bila kandidat sebelumnya
 * hanya berjarak 1-3 byte dan byte alamat mutlak yang menjadi
 * byte tertinggi operand kandidat sebelumnya itu bernilai
 * 0x00/0xFF, konversi biasa akan membuat kandidat sebelumnya
 * tampak boleh dikonversi saat dekode. Encoder menghindari
 * itu dengan menyimpan bentuk lain yang byte tumpang
 * tindihnya aman; tandanya di sisi dekode adalah byte tumpang
 * tindih alamat relatif hasil pengurangan sederhana bernilai
 * 0x00/0xFF (pada konversi biasa byte itu tidak pernah
 * 0x00/0xFF, karena kandidat sebelumnya gagal justru oleh
 * byte tersebut). Bentuk khusus itu dibalik dengan
 * mengomplemenkan byte-byte rendah alamat relatif sampai byte
 * tumpang tindih, lalu membangun kembali alamat mutlak
 * seperti di atas.
 *
 * <p>Aliran diproses bertahap: ekor kurang dari 5 byte ditahan
 * sampai data berikutnya tiba (operand belum lengkap), dan
 * posisi mutlak serta prevMask/prevPos diteruskan lintas batas
 * potongan tulis, jadi hasil sama seperti pemrosesan sekali
 * jalan atas seluruh folder. Sifat penyandi boleh kosong
 * (offset awal 0) atau 4 byte offset awal little-endian.
 */
final class SaringanBcjX86 extends Saringan7z {
    // Indeks mask 0..7; diizinkan bila paling banyak satu bit
    // kandidat terakhir menyala.
    private static final boolean[] MASK_KE_DIIZINKAN = {
            true, true, true, false, true, false, false, false};

    private final int offsetAwal;
    private byte[] tertahan = new byte[0];
    private long posisi; // posisi mutlak tertahan[0] dalam aliran
    private int prevMask;
    private long prevPos = -5; // posisi kandidat terakhir

    SaringanBcjX86(OutputStream tujuan, byte[] sifat)
            throws IOException {
        super(tujuan);
        if (sifat == null || sifat.length == 0) {
            offsetAwal = 0;
        } else if (sifat.length == 4) {
            offsetAwal = (sifat[0] & 0xFF)
                    | ((sifat[1] & 0xFF) << 8)
                    | ((sifat[2] & 0xFF) << 16)
                    | ((sifat[3] & 0xFF) << 24);
        } else {
            throw new IOException("Arsip 7z rusak (sifat BCJ x86 "
                    + sifat.length + " byte).");
        }
    }

    @Override public void write(int b) throws IOException {
        write(new byte[]{(byte) b}, 0, 1);
    }

    @Override public void write(byte[] b, int off, int len)
            throws IOException {
        if (len <= 0) return;
        byte[] gabung = new byte[tertahan.length + len];
        System.arraycopy(tertahan, 0, gabung, 0, tertahan.length);
        System.arraycopy(b, off, gabung, tertahan.length, len);
        int i = proses(gabung);
        if (i > 0) tujuan.write(gabung, 0, i);
        int sisa = gabung.length - i;
        tertahan = new byte[sisa];
        System.arraycopy(gabung, i, tertahan, 0, sisa);
        posisi += i;
    }

    /**
     * Pindai buf dari awal; kembalikan jumlah byte awal yang
     * sudah final (sisanya ekor &lt; 5 byte yang operandnya
     * belum lengkap). Byte yang dikonversi diubah di tempat.
     */
    private int proses(byte[] buf) {
        int i = 0;
        while (i + 5 <= buf.length) {
            int opcode = buf[i] & 0xFF;
            if ((opcode & 0xFE) != 0xE8) { // bukan CALL/JMP
                i++;
                continue;
            }
            long pos = posisi + i;
            long jarak = pos - prevPos;
            prevPos = pos;
            if (jarak > 3) {
                prevMask = 0;
            } else {
                prevMask = (prevMask << (jarak - 1)) & 7;
                if (!MASK_KE_DIIZINKAN[prevMask]) {
                    prevMask = ((prevMask << 1) | 1) & 7;
                    i++;
                    continue;
                }
            }
            int tersimpan = (buf[i + 1] & 0xFF)
                    | ((buf[i + 2] & 0xFF) << 8)
                    | ((buf[i + 3] & 0xFF) << 16)
                    | ((buf[i + 4] & 0xFF) << 24);
            int posisiEfektif = offsetAwal + (int) pos;
            int relatif = tersimpan - (posisiEfektif + 5);
            // Byte alamat yang menjadi byte tertinggi operand
            // kandidat sebelumnya (jarak 1: byte 2, 2: byte 1,
            // 3: byte 0); -1 bila tidak tumpang tindih.
            int indeksTumpang = jarak <= 3 ? 3 - (int) jarak : -1;
            boolean tandaKhusus = indeksTumpang >= 0
                    && (((relatif >>> (8 * indeksTumpang)) & 0xFF)
                            == 0x00
                        || ((relatif >>> (8 * indeksTumpang)) & 0xFF)
                            == 0xFF);
            int hasil = relatif;
            boolean konversi = false;
            if (!tandaKhusus
                    && ((tersimpan >>> 24) == 0x00
                        || (tersimpan >>> 24) == 0xFF)
                    && ((relatif >>> 24) == 0x00
                        || (relatif >>> 24) == 0xFF)) {
                // Konversi biasa. Byte tertinggi tersimpan
                // harus 0x00/0xFF: kandidat yang dilewati
                // encoder (alamat relatif asli berbyte
                // tertinggi lain) tersimpan apa adanya dan
                // tidak boleh dikonversi di sini.
                konversi = true;
            } else if ((tersimpan >>> 24) == 0x00
                    || (tersimpan >>> 24) == 0xFF) {
                // Kasus khusus (tumpang tindih dan/atau alamat
                // mutlak menyeberang batas 16 MiB): bangun
                // kembali alamat mutlak sebenarnya. Nilainya
                // sama dengan dasar berikut modulo 0x02000000;
                // pilih kelipatan yang membuat alamat relatif
                // berbyte tertinggi 0x00/0xFF.
                int dasar = tandaKhusus
                        ? relatif ^ ((1 << (8 * (4 - (int) jarak)))
                                - 1)
                        : tersimpan;
                int calon = (dasar & 0x01FFFFFF)
                        + ((posisiEfektif + 5) & 0xFE000000)
                        - 0x02000000;
                for (int k = 0; k < 4 && !konversi; k++) {
                    int calonRelatif = calon - (posisiEfektif + 5);
                    if ((calonRelatif >>> 24) == 0x00
                            || (calonRelatif >>> 24) == 0xFF) {
                        hasil = calonRelatif;
                        konversi = true;
                    }
                    calon += 0x02000000;
                }
            }
            if (konversi) {
                buf[i + 1] = (byte) hasil;
                buf[i + 2] = (byte) (hasil >> 8);
                buf[i + 3] = (byte) (hasil >> 16);
                buf[i + 4] = (byte) (hasil >> 24);
                prevMask = 0;
                i += 5;
            } else {
                prevMask = ((prevMask << 1) | 1) & 7;
                i++;
            }
        }
        return i;
    }

    @Override void selesai() throws IOException {
        // Ekor < 5 byte tidak bisa berisi CALL/JMP beroperand
        // lengkap; encoder pun membiarkannya, tulis apa adanya.
        if (tertahan.length > 0) {
            tujuan.write(tertahan, 0, tertahan.length);
            posisi += tertahan.length;
            tertahan = new byte[0];
        }
        tujuan.flush();
    }
}
