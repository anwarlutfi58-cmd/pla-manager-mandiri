package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Rekonstruksi KF8 tulisan sendiri dari indeks INDX: grup
 * skeleton dan fragment dikenali dari bentuk TAGX/label/tag-nya
 * (skeleton label bukan angka dengan tag 1 dan 6; fragment label
 * angka posisi sisip dengan tag 3 dan 6), tanpa menebak offset
 * kepala MOBI. Aliran 0 berisi skeleton lalu fragment-nya;
 * fragment disisipkan ke skeleton pada posisi sisip persisnya
 * (memperhitungkan fragment sebelumnya), dan bagian XHTML
 * dikeluarkan menurut urutan skeleton. Label entri yang
 * dikodekan ORDT (tabel pemetaan byte ke titik kode BE16
 * di kepala INDX) diterjemahkan lewat tabel itu; bagian
 * LIGT ligatur diperluas pada label (byte kendali 1..5
 * berpasangan huruf E/e/s menjadi Œ/œ/Æ/æ/ß) bila ORDT
 * tidak ada. Bila INDX
 * tidak lengkap
 * atau di luar aliran, hasil null dan pemanggil memakai aliran
 * utama apa adanya. DRM tidak disentuh di sini.
 */
final class MesinMobiKf8 {
    private MesinMobiKf8() {}

    static final class Hasil {
        byte[] html;
        int skeleton, fragment;
        int ordt, ligt, ligaturDiperluas;
    }

    private static final class Entri {
        String label;
        final Map<Integer, List<Long>> tag = new HashMap<>();
        List<Long> nilai(int nomor) {
            List<Long> v = tag.get(nomor);
            return v == null ? Collections.emptyList() : v;
        }
    }

    private static final class TagDef {
        int nomor, jumlahNilai, masker, grup;
    }

    /**
     * Rekonstruksi aliran 0 menurut INDX. rekaman adalah semua
     * rekaman PalmDB berurutan. Null bila tidak terbukti lengkap.
     */
    static Hasil rekonstruksi(List<byte[]> rekaman, byte[] aliran0) {
        List<Entri> skeleton = new ArrayList<>();
        List<Entri> fragment = new ArrayList<>();
        int jumlahOrdt = 0, jumlahLigtTotal = 0;
        int[] ligaturDiperluas = {0};
        int i = 0;
        while (i < rekaman.size()) {
            byte[] r = rekaman.get(i);
            if (!magic(r, "INDX") || r.length < 56) { i++; continue; }
            int panjangKepala = (int) MesinDokumenUtil.be32(r, 4);
            if (panjangKepala < 56 || panjangKepala + 12 > r.length
                    || !magicPada(r, panjangKepala, "TAGX")) {
                i++;
                continue;
            }
            int jumlahData = (int) MesinDokumenUtil.be32(r, 24);
            int jumlahCncx = (int) MesinDokumenUtil.be32(r, 52);
            int[] ordt = bacaOrdt(r);
            int jumlahLigt = bacaLigt(r);
            if (ordt != null) jumlahOrdt = ordt.length;
            jumlahLigtTotal += jumlahLigt;
            List<TagDef> tagDef = bacaTagx(r, panjangKepala);
            if (tagDef == null || jumlahData < 0 || jumlahData > 10000
                    || jumlahCncx < 0 || jumlahCncx > 10000) {
                i++;
                continue;
            }
            // Rekaman CNCX sesudah data dilewati: teks selector
            // fragment tidak menentukan urutan sisipan.
            for (int k = 0; k < jumlahData; k++) {
                int indeks = i + 1 + k;
                if (indeks >= rekaman.size()) break;
                for (Entri e : bacaEntri(rekaman.get(indeks),
                        tagDef, ordt, jumlahLigt > 0,
                        ligaturDiperluas)) {
                    if (apakahSkeleton(e)) skeleton.add(e);
                    else if (apakahFragment(e)) fragment.add(e);
                }
            }
            i += 1 + jumlahData + jumlahCncx;
        }
        if (skeleton.isEmpty()) return null;
        Hasil hasil = susun(skeleton, fragment, aliran0);
        if (hasil != null) {
            hasil.ordt = jumlahOrdt;
            hasil.ligt = jumlahLigtTotal;
            hasil.ligaturDiperluas = ligaturDiperluas[0];
        }
        return hasil;
    }

    private static boolean apakahSkeleton(Entri e) {
        return !angka(e.label) && e.nilai(1).size() >= 1
                && e.nilai(6).size() >= 2;
    }

    private static boolean apakahFragment(Entri e) {
        return angka(e.label) && e.nilai(3).size() >= 1
                && e.nilai(6).size() >= 2;
    }

    private static boolean angka(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++)
            if (!Character.isDigit(s.charAt(i))) return false;
        return true;
    }

    /** Susun XHTML: skeleton berurutan, fragment disisipkan persis. */
    private static Hasil susun(List<Entri> skeleton, List<Entri> fragment,
                               byte[] aliran0) {
        // Fragment per skeleton (tag 3 = nomor skeleton), urut tag 4.
        Map<Integer, List<Entri>> perSkeleton = new HashMap<>();
        for (Entri f : fragment) {
            int tujuan = f.nilai(3).get(0).intValue();
            perSkeleton.computeIfAbsent(tujuan, k -> new ArrayList<>())
                    .add(f);
        }
        for (List<Entri> daftar : perSkeleton.values())
            daftar.sort(Comparator.comparingLong(
                    f -> f.nilai(4).isEmpty() ? 0 : f.nilai(4).get(0)));
        // Urutan bagian menurut posisi skeleton di aliran 0.
        List<Integer> urutan = new ArrayList<>();
        for (int i = 0; i < skeleton.size(); i++) urutan.add(i);
        urutan.sort(Comparator.comparingLong(
                i -> skeleton.get(i).nilai(6).get(0)));
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        int jumlahFragment = 0;
        for (int indeks : urutan) {
            Entri s = skeleton.get(indeks);
            long mulai = s.nilai(6).get(0);
            long panjang = s.nilai(6).get(1);
            if (mulai < 0 || panjang < 0
                    || mulai + panjang > aliran0.length) return null;
            ByteArrayOutputStream bagian = new ByteArrayOutputStream();
            bagian.write(aliran0, (int) mulai, (int) panjang);
            for (Entri f : perSkeleton.getOrDefault(indeks,
                    Collections.emptyList())) {
                long sisip = Long.parseLong(f.label) - mulai;
                long fMulai = f.nilai(6).get(0);
                long fPanjang = f.nilai(6).get(1);
                if (fMulai < 0 || fPanjang < 0
                        || fMulai + fPanjang > aliran0.length)
                    return null;
                byte[] kini = bagian.toByteArray();
                int posisi = (int) Math.max(0,
                        Math.min(sisip, kini.length));
                bagian.reset();
                bagian.write(kini, 0, posisi);
                bagian.write(aliran0, (int) fMulai, (int) fPanjang);
                bagian.write(kini, posisi, kini.length - posisi);
                jumlahFragment++;
            }
            if (keluar.size() > 0) keluar.write('\n');
            byte[] b = bagian.toByteArray();
            keluar.write(b, 0, b.length);
        }
        Hasil h = new Hasil();
        h.html = keluar.toByteArray();
        h.skeleton = skeleton.size();
        h.fragment = jumlahFragment;
        return h;
    }

    /** TAGX: magic, panjang, jumlah byte kendali, entri 4 byte. */
    private static List<TagDef> bacaTagx(byte[] r, int mulai) {
        int panjang = (int) MesinDokumenUtil.be32(r, mulai + 4);
        if (panjang < 12 || mulai + panjang > r.length) return null;
        List<TagDef> hasil = new ArrayList<>();
        int grup = 0;
        for (int p = mulai + 12; p + 4 <= mulai + panjang; p += 4) {
            TagDef t = new TagDef();
            t.nomor = r[p] & 0xFF;
            t.jumlahNilai = r[p + 1] & 0xFF;
            t.masker = r[p + 2] & 0xFF;
            t.grup = grup;
            hasil.add(t);
            if (r[p + 3] != 0) grup++;
        }
        return hasil.isEmpty() ? null : hasil;
    }

    /**
     * Entri rekaman data INDX: IDXT di offset kepala "start"
     * berisi offset BE16 tiap entri. Entri: panjang label, label,
     * byte kendali, lalu nilai VWI per tag yang maskernya menyala.
     */
    private static List<Entri> bacaEntri(byte[] r, List<TagDef> tagDef,
                                         int[] ordt, boolean adaLigt,
                                         int[] ligaturDiperluas) {
        List<Entri> hasil = new ArrayList<>();
        if (!magic(r, "INDX") || r.length < 24) return hasil;
        int idxt = (int) MesinDokumenUtil.be32(r, 20);
        if (idxt < 0 || idxt + 4 > r.length
                || !magicPada(r, idxt, "IDXT")) return hasil;
        int grupMaks = 0;
        for (TagDef t : tagDef) grupMaks = Math.max(grupMaks, t.grup);
        for (int p = idxt + 4; p + 2 <= r.length; p += 2) {
            int offset = MesinDokumenUtil.be16(r, p);
            if (offset <= 0 || offset >= idxt) break;
            Entri e = bacaSatuEntri(r, offset, tagDef,
                    grupMaks + 1, ordt, adaLigt, ligaturDiperluas);
            if (e == null) break;
            hasil.add(e);
        }
        return hasil;
    }

    private static Entri bacaSatuEntri(byte[] r, int offset,
                                       List<TagDef> tagDef,
                                       int jumlahKendali,
                                       int[] ordt, boolean adaLigt,
                                       int[] ligaturDiperluas) {
        int p = offset;
        if (p >= r.length) return null;
        int panjangLabel = r[p++] & 0xFF;
        if (panjangLabel == 0 || p + panjangLabel + jumlahKendali
                > r.length) return null;
        Entri e = new Entri();
        e.label = labelEntri(r, p, panjangLabel, ordt,
                adaLigt, ligaturDiperluas);
        p += panjangLabel;
        int[] kendali = new int[jumlahKendali];
        for (int i = 0; i < jumlahKendali; i++) kendali[i] = r[p++] & 0xFF;
        int[] posisi = {p};
        for (TagDef t : tagDef) {
            if (t.nomor == 0 || t.masker == 0) continue;
            if ((kendali[t.grup] & t.masker) == 0) continue;
            List<Long> nilai = new ArrayList<>();
            if (t.jumlahNilai > 0) {
                for (int k = 0; k < t.jumlahNilai; k++)
                    nilai.add(vwi(r, posisi));
            } else {
                long jumlah = vwi(r, posisi);
                for (long k = 0; k < jumlah && k < 1000; k++)
                    nilai.add(vwi(r, posisi));
            }
            e.tag.put(t.nomor, nilai);
        }
        return e;
    }


    /**
     * ORDT di kepala INDX: ekstensi offset 0xA4 berisi
     * [jumlah tabel][jumlah entri][offset ORDT1][offset
     * ORDT2][offset TAGX]. ORDT2 entri BE16 titik kode per
     * byte label; ORDT1 entri 1 byte tidak dipakai label.
     * Null bila tidak ada/rusak.
     */
    private static int[] bacaOrdt(byte[] r) {
        if (r.length < 0xA4 + 20) return null;
        long ocnt = MesinDokumenUtil.be32(r, 0xA4) & 0xFFFFFFFFL;
        long entri = MesinDokumenUtil.be32(r, 0xA8) & 0xFFFFFFFFL;
        long op2 = MesinDokumenUtil.be32(r, 0xB0) & 0xFFFFFFFFL;
        if (ocnt == 0 || entri == 0 || entri > 65536
                || op2 + 4 + entri * 2 > r.length
                || !magicPada(r, (int) op2, "ORDT"))
            return null;
        int[] tabel = new int[(int) entri];
        for (int i = 0; i < entri; i++)
            tabel[i] = MesinDokumenUtil.be16(r,
                    (int) op2 + 4 + i * 2);
        return tabel;
    }

    /** Jumlah entri LIGT dari kepala INDX (offset/nligt). */
    private static int bacaLigt(byte[] r) {
        if (r.length < 56) return 0;
        long offset = MesinDokumenUtil.be32(r, 44) & 0xFFFFFFFFL;
        long jumlah = MesinDokumenUtil.be32(r, 48) & 0xFFFFFFFFL;
        if (offset == 0 || jumlah == 0 || jumlah > 100000
                || offset + 4 > r.length
                || !magicPada(r, (int) offset, "LIGT"))
            return 0;
        return (int) jumlah;
    }

    /**
     * Label entri: lewat ORDT bila ada. Tanpa ORDT, byte
     * kendali ligatur LIGT 1..5 yang diikuti huruf pasangannya
     * diperluas (1E=Œ, 2e=œ, 3E=Æ, 4e=æ, 5s=ß); sisanya
     * dibaca UTF-8. Pasangan tidak sah menjadi '?'.
     */
    static String labelEntri(byte[] r, int mulai,
                                     int panjang, int[] ordt,
                                     boolean adaLigt,
                                     int[] ligaturDiperluas) {
        StringBuilder sb = new StringBuilder();
        if (ordt != null) {
            for (int i = 0; i < panjang; i++) {
                int b = r[mulai + i] & 0xFF;
                int titik = b < ordt.length ? ordt[b] : b;
                if (titik > 0) sb.appendCodePoint(titik);
            }
            return sb.toString();
        }
        if (!adaLigt)
            return new String(r, mulai, panjang,
                    StandardCharsets.UTF_8);
        int i = 0;
        while (i < panjang) {
            int b = r[mulai + i] & 0xFF;
            if (b >= 1 && b <= 5 && i + 1 < panjang) {
                int b2 = r[mulai + i + 1] & 0xFF;
                int titik = ligatur(b, b2);
                if (titik > 0) {
                    sb.appendCodePoint(titik);
                    ligaturDiperluas[0]++;
                    i += 2;
                    continue;
                }
                sb.append('?');
                i++;
                continue;
            }
            // Satu karakter UTF-8 utuh disalin apa adanya.
            int n = b < 0x80 ? 1 : b < 0xE0 ? 2 : b < 0xF0 ? 3 : 4;
            n = Math.min(n, panjang - i);
            sb.append(new String(r, mulai + i, n,
                    StandardCharsets.UTF_8));
            i += n;
        }
        return sb.toString();
    }

    private static int ligatur(int kendali, int huruf) {
        switch (kendali) {
            case 1: return huruf == 'E' ? 0x152 : 0;
            case 2: return huruf == 'e' ? 0x153 : 0;
            case 3: return huruf == 'E' ? 0xC6 : 0;
            case 4: return huruf == 'e' ? 0xE6 : 0;
            case 5: return huruf == 's' ? 0xDF : 0;
            default: return 0;
        }
    }

    /** VWI MOBI: 7 bit per byte, bit tinggi menyala di byte akhir. */
    private static long vwi(byte[] r, int[] posisi) {
        long nilai = 0;
        while (posisi[0] < r.length) {
            int b = r[posisi[0]++] & 0xFF;
            nilai = (nilai << 7) | (b & 0x7F);
            if ((b & 0x80) != 0) break;
        }
        return nilai;
    }

    private static boolean magic(byte[] r, String magic) {
        return magicPada(r, 0, magic);
    }

    private static boolean magicPada(byte[] r, int offset, String magic) {
        if (offset < 0 || offset + 4 > r.length) return false;
        for (int i = 0; i < 4; i++)
            if (r[offset + i] != (byte) magic.charAt(i)) return false;
        return true;
    }
}
