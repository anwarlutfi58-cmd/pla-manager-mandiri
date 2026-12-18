package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Mesin rute pemisah suara, Java murni buatan sendiri (tanpa Android),
 * supaya bisa diuji di JVM biasa.
 *
 * Kelompok yang dikenal pengguna hanya dua:
 *   SPEAKER = "speaker"  -> suara aplikasi ke speaker HP
 *   HEADSET = "headset"  -> suara aplikasi ke Bluetooth / headset kabel
 *
 * Berkas peta rute (dibaca penolong shell PlaRouteHelper), satu baris satu rute:
 *   speaker:<uid>
 *   bt:<uid>
 *   wired:<uid>
 * Kelompok HEADSET sengaja ditulis sebagai DUA baris (bt: dan wired:)
 * supaya ke mana pun headset tersambung (Bluetooth atau kabel) suara
 * aplikasi itu tetap ke headset, bukan bocor ke speaker.
 *
 * Satu aplikasi (satu uid) hanya boleh ada di satu kelompok: menetapkan
 * uid ke kelompok baru otomatis mengeluarkannya dari kelompok lama.
 *
 * Berkas status (ditulis penolong, dibaca aplikasi), format kunci=nilai:
 *   pid=<pid penolong>
 *   rute=speaker:<uid>        (boleh banyak baris)
 *   rute=bt:<uid>
 *   galat=<sebab gagal, bila ada>
 *   waktu=<epoch millis terakhir penolong menulis status>
 */
public final class MesinRute {
    public static final String SPEAKER = "speaker";
    public static final String HEADSET = "headset";

    /** uid -> kelompok (SPEAKER atau HEADSET), urutan tetap seperti dimasukkan. */
    private final LinkedHashMap<Integer, String> peta = new LinkedHashMap<>();

    /** Tetapkan uid ke kelompok; uid yang sama dikeluarkan dari kelompok lama. */
    public void tetapkan(int uid, String kelompok) {
        if (uid < 0) return;
        if (!SPEAKER.equals(kelompok) && !HEADSET.equals(kelompok)) return;
        peta.remove(uid);          // selesaikan konflik: satu aplikasi satu kelompok
        peta.put(uid, kelompok);
    }

    public void hapus(int uid) { peta.remove(uid); }

    /** Kelompok uid ini, atau null bila tidak diatur. */
    public String kelompok(int uid) { return peta.get(uid); }

    public boolean kosong() { return peta.isEmpty(); }

    public int jumlah() { return peta.size(); }

    /** Daftar uid dalam satu kelompok, urutan seperti dimasukkan. */
    public List<Integer> daftar(String kelompok) {
        List<Integer> hasil = new ArrayList<>();
        for (Map.Entry<Integer, String> e : peta.entrySet())
            if (e.getValue().equals(kelompok)) hasil.add(e.getKey());
        return hasil;
    }

    /** Isi berkas peta rute untuk penolong. HEADSET -> baris bt: dan wired:. */
    public String keTeksPeta() {
        StringBuilder sb = new StringBuilder();
        for (int uid : daftar(SPEAKER)) sb.append("speaker:").append(uid).append('\n');
        for (int uid : daftar(HEADSET)) {
            sb.append("bt:").append(uid).append('\n');
            sb.append("wired:").append(uid).append('\n');
        }
        return sb.toString();
    }

    /**
     * Baca kembali berkas peta rute. Baris rusak / tidak dikenal dilewati.
     * Bila satu uid muncul di dua kelompok (berkas diubah tangan), baris
     * TERAKHIR yang menang, sama seperti aturan konflik tetapkan().
     * Baris bt: dan wired: untuk uid yang sama sama-sama berarti HEADSET.
     */
    public static MesinRute parsePeta(String teks) {
        MesinRute m = new MesinRute();
        if (teks == null) return m;
        for (String barisMentah : teks.split("\n")) {
            String baris = barisMentah.trim();
            int titik = baris.indexOf(':');
            if (titik <= 0) continue;
            String jenis = baris.substring(0, titik).trim();
            int uid;
            try { uid = Integer.parseInt(baris.substring(titik + 1).trim()); }
            catch (NumberFormatException e) { continue; }
            if (jenis.equals("speaker")) m.tetapkan(uid, SPEAKER);
            else if (jenis.equals("bt") || jenis.equals("wired")) m.tetapkan(uid, HEADSET);
        }
        return m;
    }

    /** Daftar uid satu kelompok sebagai teks "10001,10002" untuk disimpan di prefs. */
    public String keTeksPrefs(String kelompok) {
        StringBuilder sb = new StringBuilder();
        for (int uid : daftar(kelompok)) {
            if (sb.length() > 0) sb.append(',');
            sb.append(uid);
        }
        return sb.toString();
    }

    /** Muat dari dua teks prefs (speaker dan headset). Konflik: headset dimuat
     *  terakhir jadi menang; keadaan normal tidak pernah konflik karena
     *  tetapkan() menjaga satu aplikasi satu kelompok saat menyimpan. */
    public static MesinRute dariPrefs(String teksSpeaker, String teksHeadset) {
        MesinRute m = new MesinRute();
        muatCsv(m, teksSpeaker, SPEAKER);
        muatCsv(m, teksHeadset, HEADSET);
        return m;
    }

    private static void muatCsv(MesinRute m, String teks, String kelompok) {
        if (teks == null) return;
        for (String potong : teks.split(",")) {
            potong = potong.trim();
            if (potong.isEmpty()) continue;
            try { m.tetapkan(Integer.parseInt(potong), kelompok); }
            catch (NumberFormatException ignored) { }
        }
    }

    /** Hasil baca berkas status penolong. */
    public static final class Status {
        public int pid = -1;
        /** Rute yang benar-benar terpasang, bentuk "speaker:10001" / "bt:10002". */
        public final Set<String> ruteTerpasang = new LinkedHashSet<>();
        public String galat = "";
        public long waktu = 0;

        /** Apakah uid ini rutenya terpasang sesuai kelompoknya? */
        public boolean terpasang(int uid, String kelompok) {
            if (SPEAKER.equals(kelompok)) return ruteTerpasang.contains("speaker:" + uid);
            if (HEADSET.equals(kelompok))
                return ruteTerpasang.contains("bt:" + uid)
                        || ruteTerpasang.contains("wired:" + uid);
            return false;
        }
    }

    public static Status parseStatus(String teks) {
        Status s = new Status();
        if (teks == null) return s;
        for (String barisMentah : teks.split("\n")) {
            String baris = barisMentah.trim();
            int sama = baris.indexOf('=');
            if (sama <= 0) continue;
            String kunci = baris.substring(0, sama).trim();
            String nilai = baris.substring(sama + 1).trim();
            switch (kunci) {
                case "pid":
                    try { s.pid = Integer.parseInt(nilai); }
                    catch (NumberFormatException ignored) { }
                    break;
                case "rute":
                    if (!nilai.isEmpty()) s.ruteTerpasang.add(nilai);
                    break;
                case "galat":
                    s.galat = nilai;
                    break;
                case "waktu":
                    try { s.waktu = Long.parseLong(nilai); }
                    catch (NumberFormatException ignored) { }
                    break;
                default:
                    break; // kunci tak dikenal dilewati, bukan gagal
            }
        }
        return s;
    }

    /** Susun isi berkas status (dipakai penolong; di sini supaya formatnya satu tempat). */
    public static String keTeksStatus(int pid, Iterable<String> ruteTerpasang,
                                      String galat, long waktu) {
        StringBuilder sb = new StringBuilder();
        sb.append("pid=").append(pid).append('\n');
        if (ruteTerpasang != null)
            for (String r : ruteTerpasang) sb.append("rute=").append(r).append('\n');
        if (galat != null && !galat.isEmpty())
            sb.append("galat=").append(galat.replace('\n', ' ')).append('\n');
        sb.append("waktu=").append(waktu).append('\n');
        return sb.toString();
    }
}
