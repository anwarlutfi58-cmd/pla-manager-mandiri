package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Muxer Ogg/Opus ditulis sendiri dari nol (RFC 3533 Ogg, RFC 7845
 * enkapsulasi Opus). Murni Java tanpa Android dan tanpa pustaka orang
 * lain: halaman Ogg, lacing values, CRC Ogg (polinomial 0x04c11db7),
 * header OpusHead dan OpusTags semua disusun di sini.
 *
 * Batas jujur: berkas ini hanya membungkus paket Opus yang sudah jadi.
 * Yang meng-encode PCM menjadi paket Opus adalah encoder Opus bawaan
 * Android (MediaCodec, API platform sejak Android 10/API 29), bukan
 * encoder tulisan sendiri — sama seperti M4A yang memakai AAC bawaan.
 * Bila perangkat tidak punya encoder itu, ekspor Opus gagal dengan
 * pesan jelas; tidak ada tombol palsu.
 */
public final class MesinOgg {
    private MesinOgg() {}

    /** Pre-skip Opus baku: 312 sampel pada 48 kHz (6,5 ms). */
    static final int PRE_SKIP = 312;
    /** Nomor seri aliran tunggal berkas ini ("PLAO"). */
    static final int NOMOR_SERI = 0x504C414F;

    // Tabel CRC Ogg: polinomial 0x04c11db7, tanpa refleksi, awal 0.
    private static final int[] TABEL_CRC = buatTabelCrc();

    private static int[] buatTabelCrc() {
        int[] tabel = new int[256];
        for (int i = 0; i < 256; i++) {
            int r = i << 24;
            for (int j = 0; j < 8; j++)
                r = (r & 0x80000000) != 0 ? (r << 1) ^ 0x04c11db7 : r << 1;
            tabel[i] = r;
        }
        return tabel;
    }

    private static int crcOgg(byte[] data, int mulai, int panjang) {
        int crc = 0;
        for (int i = mulai; i < mulai + panjang; i++)
            crc = (crc << 8) ^ TABEL_CRC[((crc >>> 24) ^ data[i]) & 0xFF];
        return crc;
    }

    /**
     * Bungkus paket-paket Opus menjadi berkas Ogg Opus (.opus) utuh.
     *
     * @param paket          paket Opus mentah berurutan (tanpa header
     *                       OpusHead/OpusTags; keduanya dibuat di sini)
     * @param fsMasuk        sample rate asal PCM, ditulis di OpusHead
     * @param kanal          1 (mono) atau 2 (stereo), mapping family 0
     * @param totalSampel48k jumlah sampel PCM asli pada 48 kHz; dipakai
     *                       sebagai granule akhir agar padding frame
     *                       terakhir dipotong pemutar. 0 atau negatif
     *                       berarti tidak diketahui: granule akhir
     *                       memakai jumlah durasi semua paket.
     */
    public static byte[] bungkusOpus(List<byte[]> paket, int fsMasuk, int kanal,
                                     long totalSampel48k) {
        if (kanal != 1 && kanal != 2)
            throw new IllegalArgumentException(
                    "Kanal Opus harus 1 atau 2, bukan " + kanal);
        if (fsMasuk <= 0)
            throw new IllegalArgumentException("Sample rate tidak sah: " + fsMasuk);

        // Kumpulkan paket audio yang tidak kosong.
        List<byte[]> audio = new ArrayList<>();
        if (paket != null)
            for (byte[] p : paket)
                if (p != null && p.length > 0) audio.add(p);

        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        int urut = 0;

        // Halaman 1: OpusHead sendirian, BOS, granule 0.
        tulisHalaman(keluar, 0x02, 0, urut++, satuPaket(buatOpusHead(fsMasuk, kanal)));

        // Halaman 2: OpusTags sendirian, granule 0. EOS di sini hanya
        // bila tidak ada paket audio sama sekali.
        tulisHalaman(keluar, audio.isEmpty() ? 0x04 : 0, 0, urut++,
                satuPaket(buatOpusTags()));
        if (audio.isEmpty()) return keluar.toByteArray();

        // Pecah semua paket menjadi segmen lacing. Segmen terakhir tiap
        // paket membawa granule akhir paket itu: durasi kumulatif paket
        // pada 48 kHz (pre-skip sudah termasuk di dalamnya, jadi posisi
        // keluaran = granule - pre-skip); segmen lain granule-nya -1
        // (paket belum selesai di halaman itu).
        List<byte[]> segmen = new ArrayList<>();
        List<Long> granuleSegmen = new ArrayList<>();
        long kumulatif = 0;
        for (byte[] p : audio) {
            kumulatif += durasiSampel48k(p);
            int sisa = p.length, posisi = 0;
            while (sisa >= 255) {
                segmen.add(potong(p, posisi, 255));
                granuleSegmen.add(-1L);
                posisi += 255; sisa -= 255;
            }
            // Sisa 0..254: paket tepat kelipatan 255 berakhir dengan
            // segmen 0, sesuai aturan lacing Ogg.
            segmen.add(potong(p, posisi, sisa));
            granuleSegmen.add(kumulatif);
        }

        // Susun halaman, maks 255 segmen per halaman. Paket besar yang
        // tidak muat diteruskan ke halaman berikut (bendera continued).
        // Granule akhir = pre-skip + sampel asli, agar padding frame
        // terakhir dipotong; tidak boleh melebihi durasi semua paket.
        long granuleAkhir = totalSampel48k > 0
                ? Math.min(PRE_SKIP + totalSampel48k, kumulatif) : kumulatif;
        int i = 0;
        while (i < segmen.size()) {
            int ambil = Math.min(255, segmen.size() - i);
            boolean terakhir = i + ambil == segmen.size();
            int bendera = 0;
            if (i > 0 && granuleSegmen.get(i - 1) < 0) bendera |= 0x01; // continued
            if (terakhir) bendera |= 0x04; // EOS
            long granule = -1;
            for (int j = i; j < i + ambil; j++)
                if (granuleSegmen.get(j) >= 0) granule = granuleSegmen.get(j);
            if (terakhir) granule = granuleAkhir;
            tulisHalaman(keluar, bendera, granule, urut++,
                    segmen.subList(i, i + ambil));
            i += ambil;
        }
        return keluar.toByteArray();
    }

    /**
     * Bungkus paket Vorbis menjadi berkas Ogg Vorbis (.ogg) utuh:
     * halaman BOS hanya paket identifikasi, halaman berikut paket
     * komentar+setup, lalu paket audio. Encoder Vorbis-nya bawaan
     * Android (MediaCodec); yang tulisan sendiri muxer Ogg ini,
     * sama batas jujurnya dengan Opus di atas.
     *
     * @param kepala  3 paket header Vorbis (identifikasi, komentar,
     *                setup) dari codec-config encoder
     * @param paket   paket audio mentah berurutan
     * @param granule granule akhir tiap paket audio (jumlah sampel
     *                per kanal sampai akhir paket itu); boleh null
     *                bila tidak diketahui (granule ditulis -1,
     *                halaman terakhir tetap EOS)
     */
    public static byte[] bungkusVorbis(List<byte[]> kepala,
                                       List<byte[]> paket,
                                       List<Long> granule) {
        if (kepala == null || kepala.size() != 3)
            throw new IllegalArgumentException(
                    "Vorbis butuh 3 paket header, bukan "
                            + (kepala == null ? 0 : kepala.size()));
        List<byte[]> audio = new ArrayList<>();
        List<Long> granuleAudio = new ArrayList<>();
        if (paket != null)
            for (int i = 0; i < paket.size(); i++) {
                byte[] p = paket.get(i);
                if (p == null || p.length == 0) continue;
                audio.add(p);
                granuleAudio.add(granule != null && i < granule.size()
                        && granule.get(i) != null ? granule.get(i) : -1L);
            }
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        int urut = 0;
        tulisHalaman(keluar, 0x02, 0, urut++, satuPaket(kepala.get(0)));
        // Komentar + setup boleh satu halaman (aturan Vorbis I).
        List<byte[]> segmenKepala = new ArrayList<>(satuPaket(kepala.get(1)));
        segmenKepala.addAll(satuPaket(kepala.get(2)));
        // Halaman maks 255 segmen; header setup besar bisa melewati
        // itu, jadi pecah dengan bendera continued bila perlu.
        int i = 0;
        while (i < segmenKepala.size()) {
            int ambil = Math.min(255, segmenKepala.size() - i);
            int bendera = i > 0 ? 0x01 : 0;
            if (audio.isEmpty() && i + ambil == segmenKepala.size())
                bendera |= 0x04;
            tulisHalaman(keluar, bendera, 0, urut++,
                    segmenKepala.subList(i, i + ambil));
            i += ambil;
        }
        if (audio.isEmpty()) return keluar.toByteArray();
        // Paket audio: segmen lacing + granule akhir paket.
        List<byte[]> segmen = new ArrayList<>();
        List<Long> granuleSegmen = new ArrayList<>();
        for (int p = 0; p < audio.size(); p++) {
            List<byte[]> s = satuPaket(audio.get(p));
            for (int j = 0; j < s.size(); j++) {
                segmen.add(s.get(j));
                granuleSegmen.add(j == s.size() - 1 ? granuleAudio.get(p) : -1L);
            }
        }
        i = 0;
        while (i < segmen.size()) {
            int ambil = Math.min(255, segmen.size() - i);
            boolean terakhir = i + ambil == segmen.size();
            int bendera = 0;
            if (i > 0 && granuleSegmen.get(i - 1) < 0) bendera |= 0x01;
            if (terakhir) bendera |= 0x04;
            long g = -1;
            for (int j = i; j < i + ambil; j++)
                if (granuleSegmen.get(j) >= 0) g = granuleSegmen.get(j);
            tulisHalaman(keluar, bendera, g, urut++,
                    segmen.subList(i, i + ambil));
            i += ambil;
        }
        return keluar.toByteArray();
    }

    /**
     * Pecah codec-config Vorbis gaya Matroska/Android (csd-0):
     * byte pertama jumlah header-1 (=2), lalu panjang header 1 dan 2
     * dengan lacing xiph (byte 255 berlanjut), sisanya header 3.
     * Mengembalikan null bila bentuknya bukan itu.
     */
    public static List<byte[]> pecahKepalaVorbis(byte[] csd) {
        if (csd == null || csd.length < 2 || csd[0] != 2) return null;
        int pos = 1;
        int[] panjang = new int[2];
        for (int h = 0; h < 2; h++) {
            int n = 0;
            while (pos < csd.length) {
                int v = csd[pos++] & 0xFF;
                n += v;
                if (v < 255) break;
            }
            panjang[h] = n;
        }
        if (pos + panjang[0] + panjang[1] > csd.length) return null;
        List<byte[]> hasil = new ArrayList<>();
        hasil.add(potong(csd, pos, panjang[0]));
        hasil.add(potong(csd, pos + panjang[0], panjang[1]));
        hasil.add(potong(csd, pos + panjang[0] + panjang[1],
                csd.length - pos - panjang[0] - panjang[1]));
        return hasil;
    }

    /** OpusHead 19 byte: versi 1, pre-skip 312, gain 0, mapping family 0. */
    private static byte[] buatOpusHead(int fsMasuk, int kanal) {
        ByteArrayOutputStream b = new ByteArrayOutputStream(19);
        tulisAscii(b, "OpusHead");
        b.write(1);                 // versi
        b.write(kanal);             // jumlah kanal
        tulisLe16(b, PRE_SKIP);     // pre-skip
        tulisLe32(b, fsMasuk);      // input sample rate
        tulisLe16(b, 0);            // output gain
        b.write(0);                 // channel mapping family 0
        return b.toByteArray();
    }

    /** OpusTags: vendor "PLA Manajer Mandiri", tanpa komentar. */
    private static byte[] buatOpusTags() {
        byte[] vendor = "PLA Manajer Mandiri".getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        tulisAscii(b, "OpusTags");
        tulisLe32(b, vendor.length);
        b.write(vendor, 0, vendor.length);
        tulisLe32(b, 0);            // jumlah komentar
        return b.toByteArray();
    }

    /** Segmen lacing untuk satu paket utuh dalam satu halaman. */
    private static List<byte[]> satuPaket(byte[] paket) {
        List<byte[]> segmen = new ArrayList<>();
        int sisa = paket.length, posisi = 0;
        while (sisa >= 255) {
            segmen.add(potong(paket, posisi, 255));
            posisi += 255; sisa -= 255;
        }
        segmen.add(potong(paket, posisi, sisa));
        return segmen;
    }

    /**
     * Tulis satu halaman Ogg: capture pattern "OggS", versi 0, bendera,
     * granule 64-bit, nomor seri, nomor urut halaman, CRC, tabel segmen,
     * lalu data segmen. CRC dihitung atas seluruh halaman dengan kolom
     * CRC dianggap nol, lalu disisipkan.
     */
    private static void tulisHalaman(ByteArrayOutputStream keluar, int bendera,
                                     long granule, int urut, List<byte[]> segmen) {
        int panjangData = 0;
        for (byte[] s : segmen) panjangData += s.length;
        byte[] halaman = new byte[27 + segmen.size() + panjangData];
        halaman[0] = 'O'; halaman[1] = 'g'; halaman[2] = 'g'; halaman[3] = 'S';
        halaman[4] = 0;                       // versi struktur
        halaman[5] = (byte) bendera;          // 1=continued 2=BOS 4=EOS
        for (int i = 0; i < 8; i++)
            halaman[6 + i] = (byte) (granule >>> (8 * i));
        for (int i = 0; i < 4; i++)
            halaman[14 + i] = (byte) (NOMOR_SERI >>> (8 * i));
        for (int i = 0; i < 4; i++)
            halaman[18 + i] = (byte) (urut >>> (8 * i));
        // Byte 22..25 kolom CRC, nol dulu selama penghitungan.
        halaman[26] = (byte) segmen.size();
        int posisi = 27;
        for (byte[] s : segmen) halaman[posisi++] = (byte) s.length;
        for (byte[] s : segmen) {
            System.arraycopy(s, 0, halaman, posisi, s.length);
            posisi += s.length;
        }
        int crc = crcOgg(halaman, 0, halaman.length);
        for (int i = 0; i < 4; i++)
            halaman[22 + i] = (byte) (crc >>> (8 * i));
        keluar.write(halaman, 0, halaman.length);
    }

    /**
     * Durasi satu paket Opus dalam sampel 48 kHz, dibaca dari byte TOC:
     * config menentukan durasi frame, code menentukan jumlah frame.
     */
    static int durasiSampel48k(byte[] paket) {
        int toc = paket[0] & 0xFF;
        int config = toc >>> 3;
        int code = toc & 0x03;
        int perFrame;
        if (config < 12) {           // SILK: 10/20/40/60 ms
            perFrame = new int[]{480, 960, 1920, 2880}[config & 3];
        } else if (config < 16) {    // Hybrid: 10/20 ms
            perFrame = (config & 1) == 0 ? 480 : 960;
        } else {                     // CELT: 2,5/5/10/20 ms
            perFrame = new int[]{120, 240, 480, 960}[config & 3];
        }
        int frame;
        if (code == 0) frame = 1;
        else if (code == 3) frame = paket.length > 1 ? paket[1] & 0x3F : 1;
        else frame = 2;
        if (frame <= 0) frame = 1;
        return perFrame * frame;
    }

    private static byte[] potong(byte[] data, int mulai, int panjang) {
        byte[] hasil = new byte[panjang];
        System.arraycopy(data, mulai, hasil, 0, panjang);
        return hasil;
    }

    private static void tulisAscii(ByteArrayOutputStream b, String teks) {
        for (int i = 0; i < teks.length(); i++) b.write(teks.charAt(i));
    }

    private static void tulisLe16(ByteArrayOutputStream b, int nilai) {
        b.write(nilai & 0xFF);
        b.write((nilai >>> 8) & 0xFF);
    }

    private static void tulisLe32(ByteArrayOutputStream b, int nilai) {
        for (int i = 0; i < 4; i++) b.write((nilai >>> (8 * i)) & 0xFF);
    }

    /** Penulis Ogg bertahap: paket audio dialirkan satu per satu,
     *  halaman disusun dari penyangga segmen maks 255 (<=65 KB).
     *  Lagu berapa pun panjangnya tidak ditampung utuh. */
    public static final class PenulisAliran {
        private final OutputStream keluar;
        private int urut = 0;
        private final List<byte[]> segmen = new ArrayList<>();
        private final List<Long> granuleSegmen = new ArrayList<>();
        private boolean halamanBerikutLanjutan = false;
        private long kumulatifOpus = 0;
        private boolean adaAudio = false;

        public PenulisAliran(OutputStream keluar) { this.keluar = keluar; }

        private void halaman(int bendera, long granule,
                             List<byte[]> isi) throws IOException {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            tulisHalaman(o, bendera, granule, urut++, isi);
            keluar.write(o.toByteArray());
        }

        public void mulaiOpus(int fsMasuk, int kanal) throws IOException {
            halaman(0x02, 0, satuPaket(buatOpusHead(fsMasuk, kanal)));
            halaman(0, 0, satuPaket(buatOpusTags()));
        }

        public void mulaiVorbis(List<byte[]> kepala) throws IOException {
            halaman(0x02, 0, satuPaket(kepala.get(0)));
            List<byte[]> seg = new ArrayList<>(satuPaket(kepala.get(1)));
            seg.addAll(satuPaket(kepala.get(2)));
            int i = 0;
            while (i < seg.size()) {
                int ambil = Math.min(255, seg.size() - i);
                halaman(i > 0 ? 0x01 : 0, 0, seg.subList(i, i + ambil));
                i += ambil;
            }
        }

        /** Paket Opus: granule kumulatif dihitung dari TOC. */
        public void paketOpus(byte[] p) throws IOException {
            if (p == null || p.length == 0) return;
            kumulatifOpus += durasiSampel48k(p);
            tambahPaket(p, kumulatifOpus);
        }

        public long kumulatifOpus() { return kumulatifOpus; }

        /** Paket Vorbis dengan granule akhir paket itu. */
        public void paketVorbis(byte[] p, long granuleAkhir)
                throws IOException {
            if (p == null || p.length == 0) return;
            tambahPaket(p, granuleAkhir);
        }

        private void tambahPaket(byte[] p, long granuleAkhir)
                throws IOException {
            adaAudio = true;
            List<byte[]> s = satuPaket(p);
            for (int j = 0; j < s.size(); j++) {
                segmen.add(s.get(j));
                granuleSegmen.add(j == s.size() - 1 ? granuleAkhir : -1L);
                if (segmen.size() == 255) siram(false, -1);
            }
        }

        private void siram(boolean terakhir, long granuleAkhir)
                throws IOException {
            if (segmen.isEmpty() && !terakhir) return;
            int bendera = halamanBerikutLanjutan ? 0x01 : 0;
            if (terakhir) bendera |= 0x04;
            long g = -1;
            for (long v : granuleSegmen) if (v >= 0) g = v;
            if (terakhir && granuleAkhir >= 0) g = granuleAkhir;
            halaman(bendera, g, new ArrayList<>(segmen));
            halamanBerikutLanjutan = !granuleSegmen.isEmpty()
                    && granuleSegmen.get(granuleSegmen.size() - 1) < 0;
            segmen.clear(); granuleSegmen.clear();
        }

        /** Tutup aliran. granuleAkhir >= 0 dipakai halaman EOS
         *  (Opus: PRE_SKIP + sampel asli, dipotong kumulatif). */
        public void selesai(long granuleAkhir) throws IOException {
            if (!adaAudio && segmen.isEmpty()) {
                // Halaman kepala terakhir perlu EOS: tulis halaman
                // kosong EOS supaya berkas tetap sah.
                halaman(0x04, 0, new ArrayList<byte[]>());
                return;
            }
            siram(true, granuleAkhir);
        }
    }
}
