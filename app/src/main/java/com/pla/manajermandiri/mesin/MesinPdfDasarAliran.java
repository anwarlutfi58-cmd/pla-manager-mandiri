package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Bagian aliran MesinPdfDasar: dekode aliran isi (Flate/prediktor/
 * ASCII85/LZW/RunLength) dan pengembangan object stream.
 * Ubah dekode aliran hanya di berkas ini.
 * Kelas induk MesinPdfDasar, bukan kelas tersendiri. */
abstract class MesinPdfDasarAliran extends MesinPdfDasarParse {
    /** Objek di dalam object stream menjadi objek biasa. */
    static void kembangkanObjStm(Map<Integer, Objek> objek) {
        List<Objek> daftar = new ArrayList<>(objek.values());
        for (Objek o : daftar) {
            if (!"ObjStm".equals(namaDariKamus(o.kamus, "Type")) || !o.adaAliran)
                continue;
            try {
                byte[] isi = dekodeAliran(o);
                int pertama = intDariKamus(o.kamus, "First", 0);
                int jumlah = intDariKamus(o.kamus, "N", 0);
                if (pertama <= 0 || pertama > isi.length || jumlah <= 0) continue;
                String kepala = new String(isi, 0, pertama, StandardCharsets.ISO_8859_1);
                String[] token = kepala.trim().split("\\s+");
                for (int i = 0; i + 1 < token.length && i / 2 < jumlah; i += 2) {
                    int nomor = Integer.parseInt(token[i]);
                    int off = Integer.parseInt(token[i + 1]);
                    int mulai = pertama + off;
                    int akhir = isi.length;
                    if (i + 3 < token.length)
                        akhir = pertama + Integer.parseInt(token[i + 3]);
                    if (mulai < 0 || mulai > isi.length) continue;
                    akhir = Math.max(mulai, Math.min(akhir, isi.length));
                    if (!objek.containsKey(nomor)) {
                        Objek baru = new Objek();
                        baru.nomor = nomor;
                        baru.generasi = 0;
                        baru.kamus = new String(isi, mulai, akhir - mulai,
                                StandardCharsets.ISO_8859_1).trim();
                        objek.put(nomor, baru);
                    }
                }
                objek.remove(o.nomor);
            } catch (Exception ignored) {
                // Object stream rusak: biarkan, halaman lain tetap jalan.
            }
        }
    }

    static void tulisByte(ByteArrayOutputStream o, byte[] b) {
        try { o.write(b); } catch (IOException e) { throw new RuntimeException(e); }
    }

    // ---------- dekode aliran isi ----------

    static byte[] dekodeAliran(Objek o) throws IOException {
        byte[] data = o.aliran == null ? new byte[0] : o.aliran;
        List<String> saring = daftarSaring(o.kamus);
        for (String nama : saring) {
            if (nama.equals("FlateDecode") || nama.equals("Fl")) {
                data = bukaFlate(data);
                data = terapkanPrediktor(data, o.kamus);
            } else if (nama.equals("LZWDecode") || nama.equals("LZW")) {
                data = bukaLzw(data, intDariKamus(o.kamus, "EarlyChange", 1));
                data = terapkanPrediktor(data, o.kamus);
            } else if (nama.equals("ASCII85Decode") || nama.equals("A85")) {
                data = bukaAscii85(data);
            } else if (nama.equals("ASCIIHexDecode") || nama.equals("AHx")) {
                data = hexKeByte(new String(data, StandardCharsets.ISO_8859_1)
                        .replace(">", ""));
            } else if (nama.equals("RunLengthDecode") || nama.equals("RL")) {
                data = bukaRunLength(data);
            } else if (nama.equals("Crypt")) {
                // Saring Crypt identitas: isi sudah didekripsi di
                // jalur kata sandi, lewatkan apa adanya.
            } else {
                // Gambar (DCT/CCITT/JBIG2/JPX) dan saring tak dikenal:
                // bukan teks yang bisa dibaca — kembalikan kosong
                // supaya pemanggil jujur "tidak ada teks", bukan
                // menampilkan byte sampah sebagai isi dokumen.
                return new byte[0];
            }
        }
        return data;
    }

    static List<String> daftarSaring(String kamus) {
        List<String> hasil = new ArrayList<>();
        int idx = kamus.indexOf("/Filter");
        if (idx < 0) return hasil;
        String sisa = kamus.substring(idx + 7);
        Matcher m = Pattern.compile("^\\s*(\\[[^\\]]*\\]|/[A-Za-z0-9_.\\-]+)").matcher(sisa);
        if (!m.find()) return hasil;
        Matcher nama = Pattern.compile("/([A-Za-z0-9_.\\-]+)").matcher(m.group(1));
        while (nama.find()) hasil.add(nama.group(1));
        return hasil;
    }

    static byte[] bukaFlate(byte[] data) throws IOException {
        for (boolean mentah : new boolean[]{false, true}) {
            try {
                Inflater inf = new Inflater(mentah);
                inf.setInput(data);
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] buf = new byte[65536];
                int n;
                while ((n = inf.inflate(buf)) > 0) o.write(buf, 0, n);
                inf.end();
                if (o.size() > 0 || data.length == 0) return o.toByteArray();
            } catch (Exception ignored) {
                // coba varian berikutnya
            }
        }
        throw new IOException("Aliran FlateDecode tidak bisa dibuka.");
    }

    static byte[] terapkanPrediktor(byte[] data, String kamus) {
        int prediktor = intDariKamus(kamus, "Predictor", 1);
        if (prediktor <= 1) return data;
        int kolom = intDariKamus(kamus, "Columns", 1);
        int warna = intDariKamus(kamus, "Colors", 1);
        int bit = intDariKamus(kamus, "BitsPerComponent", 8);
        int bytePerPiksel = Math.max(1, (warna * bit + 7) / 8);
        int bytePerBaris = Math.max(1, (kolom * warna * bit + 7) / 8);
        if (prediktor == 2) { // TIFF
            byte[] hasil = data.clone();
            for (int baris = 0; baris * bytePerBaris < hasil.length; baris++) {
                int awal = baris * bytePerBaris;
                for (int i = bytePerPiksel; i < bytePerBaris
                        && awal + i < hasil.length; i++)
                    hasil[awal + i] = (byte) (hasil[awal + i] + hasil[awal + i - bytePerPiksel]);
            }
            return hasil;
        }
        // PNG: tiap baris diawali byte jenis saring.
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] sebelumnya = new byte[bytePerBaris];
        int pos = 0;
        while (pos < data.length) {
            int jenis = data[pos++] & 0xFF;
            int ambil = Math.min(bytePerBaris, data.length - pos);
            byte[] baris = new byte[bytePerBaris];
            System.arraycopy(data, pos, baris, 0, ambil);
            pos += ambil;
            for (int i = 0; i < bytePerBaris; i++) {
                int kiri = i >= bytePerPiksel ? baris[i - bytePerPiksel] & 0xFF : 0;
                int atas = sebelumnya[i] & 0xFF;
                int kiriAtas = i >= bytePerPiksel ? sebelumnya[i - bytePerPiksel] & 0xFF : 0;
                int nilai = baris[i] & 0xFF;
                switch (jenis) {
                    case 1: nilai += kiri; break;
                    case 2: nilai += atas; break;
                    case 3: nilai += (kiri + atas) / 2; break;
                    case 4: nilai += paeth(kiri, atas, kiriAtas); break;
                    default: break;
                }
                baris[i] = (byte) nilai;
            }
            o.write(baris, 0, bytePerBaris);
            sebelumnya = baris;
        }
        return o.toByteArray();
    }

    static int paeth(int a, int b, int c) {
        int p = a + b - c;
        int pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c);
        if (pa <= pb && pa <= pc) return a;
        if (pb <= pc) return b;
        return c;
    }

    static byte[] bukaAscii85(byte[] data) {
        // Pembungkus Adobe "<~" di awal dan "~>" di akhir saja yang
        // dibuang: '<' dan '>' di tengah adalah aksara data sah
        // (rentang '!'..'u'), membuangnya merusak isi.
        String teks = new String(data, StandardCharsets.ISO_8859_1).trim();
        if (teks.startsWith("<~")) teks = teks.substring(2);
        int akhir = teks.indexOf("~>");
        if (akhir >= 0) teks = teks.substring(0, akhir);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        long nilai = 0;
        int jumlah = 0;
        for (int idx = 0; idx < teks.length(); idx++) {
            char c = teks.charAt(idx);
            if (Character.isWhitespace(c)) continue;
            if (c == 'z' && jumlah == 0) {
                o.write(new byte[4], 0, 4);
                continue;
            }
            if (c < '!' || c > 'u') continue;
            nilai = nilai * 85 + (c - '!');
            jumlah++;
            if (jumlah == 5) {
                for (int i = 3; i >= 0; i--) o.write((int) (nilai >> (8 * i)) & 0xFF);
                nilai = 0;
                jumlah = 0;
            }
        }
        if (jumlah > 1) {
            for (int i = jumlah; i < 5; i++) nilai = nilai * 85 + 84;
            for (int i = 3; i >= 5 - jumlah; i--)
                o.write((int) (nilai >> (8 * i)) & 0xFF);
        }
        return o.toByteArray();
    }

    /**
     * LZWDecode PDF ditulis sendiri: kode 256 = bersihkan tabel,
     * 257 = akhir data, entri pertama 258, panjang kode 9..12 bit.
     * EarlyChange 1 (bawaan PDF): panjang kode naik satu kode lebih
     * awal daripada GIF, yaitu saat kode berikutnya mencapai
     * 2^panjang - 1; EarlyChange 0: saat mencapai 2^panjang.
     */
    static byte[] bukaLzw(byte[] data, int earlyChange) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        List<byte[]> tabel = new ArrayList<>();
        for (int i = 0; i < 256; i++) tabel.add(new byte[]{(byte) i});
        tabel.add(null); // 256 bersihkan
        tabel.add(null); // 257 akhir
        int panjangKode = 9;
        byte[] sebelumnya = null;
        long penampung = 0;
        int bitTersedia = 0;
        int pos = 0;
        while (true) {
            while (bitTersedia < panjangKode && pos < data.length) {
                penampung = (penampung << 8) | (data[pos++] & 0xFFL);
                bitTersedia += 8;
            }
            if (bitTersedia < panjangKode) break;
            int kode = (int) (penampung >> (bitTersedia - panjangKode))
                    & ((1 << panjangKode) - 1);
            bitTersedia -= panjangKode;
            penampung &= bitTersedia == 0 ? 0 : (1L << bitTersedia) - 1;
            if (kode == 256) {
                tabel = new ArrayList<>();
                for (int i = 0; i < 256; i++) tabel.add(new byte[]{(byte) i});
                tabel.add(null);
                tabel.add(null);
                panjangKode = 9;
                sebelumnya = null;
                continue;
            }
            if (kode == 257) break;
            byte[] entri;
            if (kode < tabel.size() && tabel.get(kode) != null) {
                entri = tabel.get(kode);
            } else if (kode == tabel.size() && sebelumnya != null) {
                entri = Arrays.copyOf(sebelumnya, sebelumnya.length + 1);
                entri[sebelumnya.length] = sebelumnya[0];
            } else {
                throw new IOException("Aliran LZWDecode rusak.");
            }
            o.write(entri, 0, entri.length);
            if (sebelumnya != null && tabel.size() < 4096) {
                byte[] baru = Arrays.copyOf(sebelumnya, sebelumnya.length + 1);
                baru[sebelumnya.length] = entri[0];
                tabel.add(baru);
                int batas = earlyChange == 0
                        ? (1 << panjangKode) : (1 << panjangKode) - 1;
                if (tabel.size() >= batas && panjangKode < 12) panjangKode++;
            }
            sebelumnya = entri;
        }
        return o.toByteArray();
    }

    static byte[] bukaRunLength(byte[] data) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int i = 0;
        while (i < data.length) {
            int panjang = data[i++] & 0xFF;
            if (panjang == 128) break;
            if (panjang < 128) {
                int ambil = Math.min(panjang + 1, data.length - i);
                o.write(data, i, ambil);
                i += ambil;
            } else if (i < data.length) {
                byte b = data[i++];
                for (int k = 0; k < 257 - panjang; k++) o.write(b);
            }
        }
        return o.toByteArray();
    }
}
