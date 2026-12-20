package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Uji penyimpanan nominal, desimal koma, SD removable.
 * Dijalankan UjiMesin.main dengan urutan yang sama seperti semula;
 * penghitung dan pembantu bersama di UjiMesin. */
final class UjiMesinPenyimpanan extends UjiMesin {
    private UjiMesinPenyimpanan() {}
    static void jalankan() throws Exception {
        // --- Penyimpanan persis lama: nominal, desimal koma, SD removable ---
        cek(MesinPenyimpanan.formatUkuran(64_000_000_000L).equals("64 GB"),
                "format 64 GB desimal");
        cek(MesinPenyimpanan.formatUkuran(50_800_000_000L).equals("50,8 GB"),
                "format koma desimal 50,8 GB");
        cek(MesinPenyimpanan.formatUkuran(811_000_000L).equals("811 MB"),
                "format 811 MB");
        // HP 64 GB: total asli 68,7 GB desimal, bebas 13,2 GB -> 50,8 / 64
        cek(MesinPenyimpanan.infoInternalNominal(68_719_476_736L, 13_200_000_000L)
                        .equals("50,8 GB / 64 GB"),
                "memori internal nominal 64 GB persis lama: "
                        + MesinPenyimpanan.infoInternalNominal(68_719_476_736L, 13_200_000_000L));
        cek(MesinPenyimpanan.infoInternalNominal(137_438_953_472L, 20_000_000_000L)
                        .equals("108 GB / 128 GB"),
                "memori internal nominal 128 GB");
        cek(MesinPenyimpanan.infoAsli(127_000_000_000L, 6_000_000_000L)
                        .equals("121 GB / 127 GB"),
                "kartu SD total asli 121/127 GB persis lama");
        java.util.List<MesinPenyimpanan.Volume> vols = java.util.Arrays.asList(
                new MesinPenyimpanan.Volume(false, "mounted", "/storage/emulated/0"),
                new MesinPenyimpanan.Volume(true, "unmounted", "/storage/1234-ABCD"),
                new MesinPenyimpanan.Volume(true, "mounted", "/storage/1234-ABCD"));
        cek("/storage/1234-ABCD".equals(MesinPenyimpanan.pilihAkarSd(vols)),
                "SD dipilih dari volume removable terpasang, bukan emulated");
        cek(MesinPenyimpanan.pilihAkarSd(java.util.Collections.singletonList(
                new MesinPenyimpanan.Volume(false, "mounted", "/storage/emulated/0"))) == null,
                "tanpa SD removable hasilnya null");
        cek("/storage/1234-ABCD".equals(MesinPenyimpanan.akarSdDariFolderEksternal(
                new String[]{"/storage/emulated/0/Android/data/x/files",
                        "/storage/1234-ABCD/Android/data/x/files"})),
                "cadangan SD dari folder eksternal kedua");
        cek(MesinPenyimpanan.jalurAplikasiDikecualikan("/storage/emulated/0/Android/data/a/b.mp3")
                && !MesinPenyimpanan.jalurAplikasiDikecualikan("/storage/emulated/0/Musik/b.mp3"),
                "Android/data dikecualikan dari hitungan");
        // Temuan uji HP v1.0.41: hasil editor di folder khusus
        // aplikasi tidak boleh dikecualikan, folder Edit_Audio
        // harus selalu ada di Beranda Audio.
        cek(!MesinPenyimpanan.jalurAplikasiDikecualikan(
                        "/storage/emulated/0/Android/data/com.pla.manajermandiri/files/PlaProjects/Edit_Audio/lagu.mp3")
                && !MesinPenyimpanan.jalurAplikasiDikecualikan(
                        "/storage/emulated/0/PlaProjects/Edit_Audio/lagu.wma")
                && MesinPenyimpanan.hasilEditorSendiri(
                        "/storage/emulated/0/Android/data/com.pla.manajermandiri/files/PlaProjects/Edit_Audio/lagu.mp3")
                && MesinPenyimpanan.jalurAplikasiDikecualikan(
                        "/storage/emulated/0/Android/data/com.lain/files/lagu.mp3"),
                "hasil editor PlaProjects/Edit_Audio tidak dikecualikan");
        cek(MesinPenyimpanan.barisTersembunyi(".lagu.mp3", null, null)
                && MesinPenyimpanan.barisTersembunyi("lagu.mp3", ".hidden/", null)
                && !MesinPenyimpanan.barisTersembunyi("lagu.mp3", "Musik/", "/storage/emulated/0/Musik/lagu.mp3"),
                "saringan berkas titik dua lapis");

        cek(MesinPenyimpanan.formatUkuran1024(512).equals("512 B")
                && MesinPenyimpanan.formatUkuran1024(1024).equals("1.0 KB")
                && MesinPenyimpanan.formatUkuran1024(1536).equals("1.5 KB")
                && MesinPenyimpanan.formatUkuran1024(1048576).equals("1.0 MB")
                && MesinPenyimpanan.formatUkuran1024(1073741824L).equals("1.0 GB"),
                "format ukuran daftar basis 1024 persis lama");
        cek(MesinPenyimpanan.labelPenyimpanan(
                        "/storage/emulated/0", "/storage/emulated/0",
                        "/storage/1234-ABCD").equals("Memori Internal")
                && MesinPenyimpanan.labelPenyimpanan(
                        "/storage/emulated/0/Musik", "/storage/emulated/0",
                        "/storage/1234-ABCD").equals("Memori Internal/Musik")
                && MesinPenyimpanan.labelPenyimpanan(
                        "/storage/1234-ABCD/Musik", "/storage/emulated/0",
                        "/storage/1234-ABCD").equals("Kartu SD/Musik")
                && MesinPenyimpanan.labelPenyimpanan(
                        "/lain/Musik", "/storage/emulated/0", null)
                        .equals("/lain/Musik")
                && MesinPenyimpanan.labelPenyimpanan(null, "/x", "/y").isEmpty(),
                "label penyimpanan internal SD dan jalur lain");
    }
}
