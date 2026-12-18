package com.pla.manajermandiri;

import android.os.Build;

/** Bagian layar utama detail repo (40 menu) dan sambungan Asisten AI.
 * Urutan/judul menu di berkas ini. Kelas induk RepoDetailActivity. */
abstract class RepoDetailUtama extends RepoDetailDasar {
    // ---------- layar utama 40 menu ----------
    void tampilUtama() {
        layarKini = "utama";
        isi.removeAllViews();
        setTitle("Repo: " + repoName);
        Ui.judul(this, isi, "Repo: " + repoName);
        Ui.teks(this, isi, "Status: " + (repoPrivate ? "Privat" : "Publik")
                + "\nNama lengkap: " + repoFullName);
        menu("1. Buka berkas", v -> tampilBerkas(""));
        menu("2. Tambah berkas (ketik teks)", v -> dialogTambahBerkasTeks());
        menu("3. Pindah Arah / Unggah berkas dari HP", v -> pilihBerkas(PILIH_UNGGAH, "*/*", false));
        menu("4. Bangun APK dari repo ini", v -> dialogMetodeBangun());
        menu("5. Cek status pembangunan APK", v -> dialogStatusTerbaru());
        menu("6. Riwayat pembangunan", v -> dialogRiwayatBangun());
        menu("7. Unduh APK terbaru", v -> unduhApkTerbaru());
        menu("8. Lihat workflow dan log", v -> tampilLogBangun());
        menu("9. Hapus artefak", v -> dialogArtefak());
        menu("10. Lindungi dari tanda tangan ulang", v -> dialogLindungiTandaTangan());
        menu("11. Kunci terikat tanda tangan", v -> tanyaKeystore("MANUAL"));
        menu("12. Buat rilis & unggah APK", v -> dialogSaluranRilis());
        menu("13. Daftar rilis & hapus rilis", v -> dialogKelolaRilis());
        menu("14. Riwayat commit (lihat & kembalikan)", v -> dialogRiwayatCommit());
        menu("15. Secrets dan Variables", v -> dialogSecrets());
        menu("16. Info repositori", v -> tampilInfoRepo());
        menu("17. Unduh repositori (ZIP)", v -> unduhZipRepo());
        menu("18. Ubah status privasi", v -> dialogPrivasi());
        menu("19. Ganti nama repositori", v -> dialogGantiNamaRepo());
        menu("20. Salin tautan repositori", v -> salinTautan());
        menu("21. Bagikan tautan repositori", v -> bagikanTautan());
        menu("22. Situs web (GitHub Pages)", v -> tampilPages());
        menu("23. Tautan repositori (lihat & salin)", v -> dialogTautan());
        menu("24. Hapus repositori", v -> dialogHapusRepo());
        menu("25. Duplikat repositori (fork)", v -> dialogFork());
        menu("26. Pratinjau ikon & nama aplikasi", v -> tampilPratinjau());
        menu("27. Pulihkan proyek dari ZIP cadangan",
                v -> pilihBerkas(PILIH_ZIP_PULIH, null, true));
        menu("28. Antrean pembuatan", v -> tampilAntrean());
        menu("29. Atur nama paket & versi aplikasi", v -> dialogPaketVersi());
        menu("30. Unggah & potong ikon aplikasi", v -> pilihBerkas(PILIH_IKON, "image/*", false));
        menu("31. Atur izin aplikasi", v -> dialogIzinAplikasi());
        menu("32. Daftar cabang (branch)", v -> tampilCabang());
        menu("33. Tanda tangan aplikasi (status)", v -> tampilStatusTandaTangan());
        menu("34. Jadwalkan pembuatan", v -> dialogJadwal());
        menu("35. Workflow Profesional (bertahap, varian, cache, lingkungan)",
                v -> dialogWorkflowProfesional());
        menu("36. Bandingkan Dua Build", v -> bandingkanBuild());
        menu("37. Alat Profesional (laporan, audit, versi, arsip, draf)",
                v -> dialogAlatProfesional());
        menu("38. Asisten AI Proyek (tanpa kunci API)", v -> {
            pasangAksiAi(); // pastikan aksi menunjuk layar ini
            AsistenAi.tampilkanProyek(this, repoOwner, repoName, KODE_SUARA_AI);
        });
        menu("39. Kunci Proyek dengan PIN", v -> dialogPin());
        menu("40. Unggah Folder Proyek ke Repo", v -> pemilihFolderUnggah());
        Ui.tombol(this, isi, "Kembali", v -> finish());
    }

    /**
     * Sambungkan Asisten AI ke layar ini: editor kode (menu 1),
     * dialog rilis (menu 12, saluran sudah dipilih di Asisten),
     * dan pemantau build (menu 4).
     */
    void pasangAksiAi() {
        AsistenAi.pasangAksiProyek(new AsistenAi.AksiProyek() {
            public void bukaEditorKode(String path) {
                String bersih = path == null ? "" : path.trim();
                while (bersih.startsWith("/")) bersih = bersih.substring(1);
                if (bersih.isEmpty()) {
                    Ui.toast((RepoDetailActivity) RepoDetailUtama.this,
                            "Path berkas dari AI kosong.");
                    return;
                }
                final String pathBerkas = bersih;
                Ui.toast((RepoDetailActivity) RepoDetailUtama.this, "Memuat isi file...");
                latar(() -> {
                    try {
                        GitHubApi.Hasil h = GitHubApi.get(
                                (RepoDetailActivity) RepoDetailUtama.this,
                                jalurRepo() + "/contents/"
                                        + GitHubApi.pathRepo(pathBerkas));
                        if (!h.ok()) return null;
                        BerkasRepo f = new BerkasRepo();
                        f.path = pathBerkas;
                        f.nama = GitHubApi.ambilString(h.isi, "name");
                        if (f.nama.isEmpty())
                            f.nama = pathBerkas.substring(
                                    pathBerkas.lastIndexOf('/') + 1);
                        f.jenis = GitHubApi.ambilString(h.isi, "type");
                        f.ukuran = GitHubApi.ambilAngka(h.isi, "size", 0);
                        f.sha = GitHubApi.ambilString(h.isi, "sha");
                        return f;
                    } catch (Exception e) {
                        return null;
                    }
                }, f -> {
                    if (f == null || !"file".equals(f.jenis)) {
                        toastPanjang("Berkas " + pathBerkas
                                + " tidak ditemukan di repo.");
                        return;
                    }
                    lihatEditBerkas(f);
                });
            }

            public void pakaiCatatanRilis(String catatan, boolean draf,
                                          boolean prarilis) {
                pendingCatatan = catatan == null ? "" : catatan;
                pendingDraft = draf;
                pendingPrarilis = prarilis;
                dialogBuatRilis();
            }

            public void pantauBuild() {
                (RepoDetailActivity) RepoDetailUtama.this.pantauBuild();
            }
        });
    }
}
