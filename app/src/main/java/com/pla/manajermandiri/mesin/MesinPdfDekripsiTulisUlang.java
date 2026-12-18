package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Bagian MesinPdfDekripsi: dekripsi per objek dan tulis ulang PDF tanpa enkripsi.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinPdfDekripsi, bukan kelas tersendiri. */
abstract class MesinPdfDekripsiTulisUlang extends MesinPdfDekripsiKunci {

    // ---------- dekripsi per objek & tulis ulang ----------

    static byte[] dekripsiData(byte[] data, Objek o, KonteksSandi ctx,
                                       boolean aliran) throws IOException {
        String namaSaring = aliran ? ctx.saringAliran : ctx.saringString;
        String metode = ctx.metodeSaring.get(namaSaring);
        if (metode == null) metode = ctx.r >= 5 ? "AESV3" : "V2";
        if (metode.equals("None") || namaSaring.equals("Identity")) return data;
        if (metode.equals("V2")) {
            return rc4(kunciObjek(o, ctx, false), data);
        }
        if (metode.equals("AESV2") || metode.equals("AESV3")) {
            // AESV2/AESV3: IV 16 byte di depan + isi kelipatan 16
            // (bantalan PKCS7), jadi minimum 32 byte. String kosong/
            // pendek yang ditinggal polos sebagian penulis diterima
            // apa adanya; yang >= 32 tetapi bukan kelipatan 16 tidak
            // mungkin ciphertext AES — laporkan apa adanya, jangan
            // diteruskan ke cipher jadi pesan yang menyesatkan.
            if (data.length < 32) return data;
            if ((data.length - 16) % 16 != 0)
                throw new IOException("Data " + metode + " objek " + o.nomor
                        + " rusak: " + data.length
                        + " byte, sesudah IV 16 byte sisanya bukan kelipatan 16.");
            byte[] iv = Arrays.copyOf(data, 16);
            byte[] isi = Arrays.copyOfRange(data, 16, data.length);
            byte[] kunci = metode.equals("AESV2")
                    ? kunciObjek(o, ctx, true) : ctx.kunciBerkas;
            return aesCbc(kunci, iv, isi, false, true);
        }
        throw new IOException("Metode enkripsi PDF tidak didukung: " + metode);
    }

    /** Algoritme 3.1: kunci per objek (AESV2 menambah "sAlT"). */
    static byte[] kunciObjek(Objek o, KonteksSandi ctx, boolean aes) {
        ByteArrayOutputStream bahan = new ByteArrayOutputStream();
        tulisByte(bahan, ctx.kunciBerkas);
        tulisByte(bahan, new byte[]{(byte) o.nomor, (byte) (o.nomor >> 8),
                (byte) (o.nomor >> 16), (byte) o.generasi, (byte) (o.generasi >> 8)});
        if (aes) tulisByte(bahan, "sAlT".getBytes(StandardCharsets.US_ASCII));
        return Arrays.copyOf(md5(bahan.toByteArray()),
                Math.min(ctx.panjangKunci + 5, 16));
    }

    /**
     * Dekripsi string-string di kamus objek (di luar aliran), per
     * objek dengan kunci objeknya. Yang didekripsi hanya string
     * sungguhan — literal "(...)" dan hex "<...>" satu kurung sudut.
     * Pembatas kamus "<<"/">>" bukan string: "<" kedua dari "<<"
     * diikuti spasi/nama, dan memperlakukannya sebagai awal string
     * hex membuat seluruh isi kamus sampai ">" pertama ter-hex-decode
     * jadi byte sampah lalu gagal AES (bukan kelipatan 16) atau,
     * untuk kamus pendek/RC4, diam-diam merusak kamus. Komentar "%"
     * sampai akhir baris juga bukan string. String di kamus
     * enkripsi tidak sampai ke sini (objeknya dibuang di
     * tulisUlangTanpaEnkripsi), /ID trailer tidak pernah diproses,
     * dan /Contents tanda tangan tidak terenkripsi (spesifikasi).
     */
    static String dekripsiStringKamus(String kamus, Objek o, KonteksSandi ctx)
            throws IOException {
        boolean tandaTangan = kamus.contains("/ByteRange");
        StringBuilder hasil = new StringBuilder(kamus.length());
        String namaTerakhir = "";
        int i = 0;
        while (i < kamus.length()) {
            char c = kamus.charAt(i);
            char d = i + 1 < kamus.length() ? kamus.charAt(i + 1) : '\0';
            if (c == '<' && d == '<') {
                hasil.append("<<");
                namaTerakhir = "";
                i += 2;
            } else if (c == '>' && d == '>') {
                hasil.append(">>");
                namaTerakhir = "";
                i += 2;
            } else if (c == '%') {
                int akhirBaris = i;
                while (akhirBaris < kamus.length()
                        && kamus.charAt(akhirBaris) != '\n'
                        && kamus.charAt(akhirBaris) != '\r') akhirBaris++;
                hasil.append(kamus, i, akhirBaris);
                namaTerakhir = "";
                i = akhirBaris;
            } else if (c == '/') {
                int j = i + 1;
                while (j < kamus.length()
                        && !Character.isWhitespace(kamus.charAt(j))
                        && "/<>[](){}%".indexOf(kamus.charAt(j)) < 0) j++;
                namaTerakhir = kamus.substring(i + 1, j);
                hasil.append(kamus, i, j);
                i = j;
            } else if (c == '(') {
                int[] akhir = new int[1];
                byte[] mentah = bacaStringLiteral(kamus, i, akhir);
                if (tandaTangan && namaTerakhir.equals("Contents")) {
                    hasil.append(kamus, i, akhir[0]);
                } else {
                    hasil.append('<')
                            .append(byteKeHex(dekripsiData(mentah, o, ctx, false)))
                            .append('>');
                }
                namaTerakhir = "";
                i = akhir[0];
            } else if (c == '<') {
                int tutup = kamus.indexOf('>', i);
                if (tutup < 0) { hasil.append(kamus.substring(i)); break; }
                byte[] mentah = hexKeByte(kamus.substring(i + 1, tutup));
                if (tandaTangan && namaTerakhir.equals("Contents")) {
                    hasil.append(kamus, i, tutup + 1);
                } else {
                    hasil.append('<')
                            .append(byteKeHex(dekripsiData(mentah, o, ctx, false)))
                            .append('>');
                }
                namaTerakhir = "";
                i = tutup + 1;
            } else {
                hasil.append(c);
                if (!Character.isWhitespace(c)) namaTerakhir = "";
                i++;
            }
        }
        return hasil.toString();
    }

    static byte[] tulisUlangTanpaEnkripsi(byte[] pdf,
                                                  Map<Integer, Objek> objek,
                                                  KonteksSandi ctx)
            throws IOException {
        // Kembangkan object stream sesudah aliran didekripsi: string di
        // dalamnya tidak terenkripsi sendiri-sendiri.
        Map<Integer, Objek> keluar = new TreeMap<>();
        for (Objek o : objek.values()) {
            if (o.nomor == ctx.nomorObjekEnkripsi) continue;
            if ("XRef".equals(namaDariKamus(o.kamus, "Type"))) continue;
            Objek baru = new Objek();
            baru.nomor = o.nomor;
            baru.generasi = o.generasi;
            baru.kamus = dekripsiStringKamus(o.kamus, o, ctx);
            baru.adaAliran = o.adaAliran;
            if (o.adaAliran) {
                boolean metadataPolos = !ctx.enkripsiMetadata
                        && "Metadata".equals(namaDariKamus(o.kamus, "Type"));
                baru.aliran = metadataPolos ? o.aliran
                        : dekripsiData(o.aliran, o, ctx, true);
            }
            keluar.put(baru.nomor, baru);
        }
        kembangkanObjStm(keluar);

        String trailer = kamusTrailer(pdf, objek);
        int[] root = refDariKamus(trailer, "Root");
        if (root == null) {
            for (Objek o : keluar.values())
                if ("Catalog".equals(namaDariKamus(o.kamus, "Type"))) {
                    root = new int[]{o.nomor, o.generasi};
                    break;
                }
        }
        int[] info = refDariKamus(trailer, "Info");

        ByteArrayOutputStream hasil = new ByteArrayOutputStream();
        String kepala = new String(pdf, 0, Math.min(16, pdf.length),
                StandardCharsets.ISO_8859_1);
        String versi = kepala.startsWith("%PDF-") && kepala.length() >= 8
                ? kepala.substring(0, 8) : "%PDF-1.7";
        tulisByte(hasil, (versi + "\n%\u00E2\u00E3\u00CF\u00D3\n")
                .getBytes(StandardCharsets.ISO_8859_1));
        int maks = 0;
        Map<Integer, Integer> offset = new HashMap<>();
        Map<Integer, Integer> generasi = new HashMap<>();
        for (Objek o : keluar.values()) {
            maks = Math.max(maks, o.nomor);
            offset.put(o.nomor, hasil.size());
            generasi.put(o.nomor, o.generasi);
            tulisByte(hasil, (o.nomor + " " + o.generasi + " obj\n")
                    .getBytes(StandardCharsets.US_ASCII));
            String kamus = o.kamus.trim();
            if (kamus.isEmpty()) kamus = "<< >>";
            if (o.adaAliran) {
                kamus = aturPanjangAliran(kamus, o.aliran.length);
                tulisByte(hasil, kamus.getBytes(StandardCharsets.ISO_8859_1));
                tulisByte(hasil, "\nstream\n".getBytes(StandardCharsets.US_ASCII));
                tulisByte(hasil, o.aliran);
                tulisByte(hasil, "\nendstream".getBytes(StandardCharsets.US_ASCII));
            } else {
                tulisByte(hasil, kamus.getBytes(StandardCharsets.ISO_8859_1));
            }
            tulisByte(hasil, "\nendobj\n".getBytes(StandardCharsets.US_ASCII));
        }
        int xref = hasil.size();
        StringBuilder ekor = new StringBuilder();
        ekor.append("xref\n0 ").append(maks + 1).append('\n');
        ekor.append("0000000000 65535 f \n");
        for (int i = 1; i <= maks; i++) {
            Integer off = offset.get(i);
            if (off == null) ekor.append("0000000000 65535 f \n");
            else ekor.append(String.format(Locale.US, "%010d %05d n \n",
                    off, generasi.getOrDefault(i, 0)));
        }
        ekor.append("trailer\n<< /Size ").append(maks + 1);
        if (root != null) ekor.append(" /Root ").append(root[0]).append(' ')
                .append(root[1]).append(" R");
        if (info != null && keluar.containsKey(info[0]))
            ekor.append(" /Info ").append(info[0]).append(' ')
                    .append(info[1]).append(" R");
        byte[] id = idBerkasPdf(pdf, objek);
        if (id.length > 0)
            ekor.append(" /ID [<").append(byteKeHex(id)).append("><")
                    .append(byteKeHex(id)).append(">]");
        ekor.append(" >>\nstartxref\n").append(xref).append("\n%%EOF");
        tulisByte(hasil, ekor.toString().getBytes(StandardCharsets.US_ASCII));
        return hasil.toByteArray();
    }

    static String aturPanjangAliran(String kamus, int panjang) {
        Matcher m = Pattern.compile("/Length\\s+\\d+(\\s+\\d+\\s+R)?").matcher(kamus);
        if (m.find()) return m.replaceFirst("/Length " + panjang);
        int tutup = kamus.lastIndexOf(">>");
        if (tutup < 0) return "<< /Length " + panjang + " >>";
        return kamus.substring(0, tutup) + " /Length " + panjang + " >>"
                + kamus.substring(tutup + 2);
    }
}
