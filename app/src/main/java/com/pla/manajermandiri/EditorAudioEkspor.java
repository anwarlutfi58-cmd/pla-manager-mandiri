package com.pla.manajermandiri;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.os.Environment;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.view.View;
import com.pla.manajermandiri.mesin.MesinAudio;
import com.pla.manajermandiri.mesin.MesinBerkas;
import com.pla.manajermandiri.mesin.MesinFlac;
import com.pla.manajermandiri.mesin.MesinMp3;
import com.pla.manajermandiri.mesin.MesinTulisPcm;
import java.io.File;
import java.nio.file.Files;

/** Bagian Proses & Simpan Audio: pilihan format/bit/bitrate/laju/mutu,
 * dialog ekspor dan penulisan hasil. Label/nilai awal ekspor di berkas ini. */
abstract class EditorAudioEkspor extends EditorAudioPratinjau {
    // ================= folder hasil =================
    static File folderHasil(String sub) throws Exception {
        File f = new File(new File(Environment.getExternalStorageDirectory(),
                "PlaProjects"), sub);
        if (!f.exists() && !f.mkdirs())
            throw new Exception("Folder PlaProjects/" + sub + " tidak bisa dibuat");
        return f;
    }

    static File berkasUnik(File folder, String nama, String ext) {
        File t = new File(folder, nama + ext);
        int i = 1;
        while (t.exists()) t = new File(folder, nama + " (" + (i++) + ")" + ext);
        return t;
    }

    static String namaAman(String nama) {
        String s = nama.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        return s.isEmpty() ? "Audio" : s;
    }

    // ================= Proses & Simpan Audio =================
    // Delapan format pertama persis lama urutan/labelnya; sesudah
    // Opus tambahan format umum yang encoder-nya terbukti:
    // OGG Vorbis + AMR/AMR-WB (encoder bawaan Android, framing/
    // muxer sendiri) dan AU/CAF/W64/VOC (penulis PCM sendiri).
    static final String[] FORMAT_EKSPOR = {"MP3", "WAV", "AAC", "M4A",
            "FLAC (Lossless)", "AIFF", "MP3 VBR", "Opus",
            "OGG (Vorbis)", "AMR", "AMR-WB", "AU", "CAF", "W64", "VOC"};

    static final String[] FORMAT_ID = {"mp3", "wav", "aac", "m4a", "flac",
            "aiff", "mp3vbr", "opus", "ogg", "amr", "awb", "au", "caf",
            "w64", "voc"};

    static final String[] FORMAT_EXT = {"mp3", "wav", "aac", "m4a", "flac",
            "aiff", "mp3", "opus", "ogg", "amr", "awb", "au", "caf",
            "w64", "voc"};

    boolean formatBit() {
        return formatIdx == 1 || formatIdx == 4 || formatIdx == 5
                || formatIdx >= 11;
    }

    boolean formatBitrate() {
        return formatIdx == 0 || formatIdx == 2 || formatIdx == 3
                || (formatIdx >= 7 && formatIdx <= 10);
    }

    int[] pilihanBit() {
        if (formatIdx == 4) return new int[]{16, 24};
        if (formatIdx == 14) return new int[]{8, 16}; // VOC
        return new int[]{8, 16, 24, 32, -32, -64};
    }

    int[] pilihanBitrate() {
        // Tangga lengkap persis lama per format.
        if (formatIdx == 0)
            return new int[]{32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};
        if (formatIdx == 2 || formatIdx == 3)
            return new int[]{32, 48, 64, 80, 96, 112, 128, 160, 192, 224, 256};
        if (formatIdx == 8)
            return new int[]{32, 48, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};
        if (formatIdx == 9) return new int[]{5, 6, 7, 8, 10, 12};
        if (formatIdx == 10) return new int[]{7, 9, 12, 14, 16, 18, 20, 24};
        return new int[]{16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 256, 320};
    }

    int[] pilihanLaju() {
        if (formatIdx == 7) return new int[]{48000};
        if (formatIdx == 9) return new int[]{8000};
        if (formatIdx == 10) return new int[]{16000};
        if (formatIdx == 8)
            return new int[]{0, 8000, 11025, 16000, 22050, 32000, 44100, 48000};
        if (formatIdx == 0 || formatIdx == 6)
            return new int[]{0, 8000, 11025, 12000, 16000, 22050, 24000, 32000, 44100, 48000};
        if (formatIdx == 2 || formatIdx == 3)
            return new int[]{0, 8000, 11025, 12000, 16000, 22050, 24000, 32000,
                    44100, 48000, 64000, 88200, 96000};
        return new int[]{0, 8000, 11025, 12000, 16000, 22050, 24000, 32000,
                44100, 48000, 88200, 96000, 176400, 192000};
    }

    static boolean adaDi(int[] pilihan, int nilai) {
        for (int p : pilihan) if (p == nilai) return true;
        return false;
    }

    int lajuTetapFormat() {
        return formatIdx == 7 ? 48000 : formatIdx == 9 ? 8000
                : formatIdx == 10 ? 16000 : 0;
    }

    void sesuaikanPilihanEkspor() {
        if (!adaDi(pilihanBit(), bitWav))
            bitWav = formatIdx == 14 ? 16 : 24;
        if (formatBitrate() && !adaDi(pilihanBitrate(), bitrate))
            bitrate = formatIdx == 9 ? 12 : formatIdx == 10 ? 24 : 192;
        if (!adaDi(pilihanLaju(), lajuEkspor))
            lajuEkspor = lajuTetapFormat();
    }

    /** Laju sumber efektif: hasil Resample TIDAK dibatalkan ekspor. */
    int fsSumberEfektif() {
        return c("tab_resample") ? TARGET_FS[targetFsIdx] : fs;
    }

    int lajuAktualEkspor() {
        int tetap = lajuTetapFormat();
        if (tetap != 0) return tetap;
        if (lajuEkspor != 0) return lajuEkspor;
        int sumber = fsSumberEfektif();
        if (formatIdx == 0 || formatIdx == 6) return fsMp3(sumber);
        // Vorbis bawaan Android: laju sumber di atas 48 kHz diturunkan.
        if (formatIdx == 8) return Math.min(sumber, 48000);
        return sumber;
    }

    static String labelBit(int bit) {
        if (bit == -32) return "32-bit float";
        if (bit == -64) return "64-bit float";
        return bit + "-bit";
    }

    String rincianEkspor() {
        if (formatBit())
            return labelBit(bitWav).replace("-bit", " bit")
                    + " " + lajuAktualEkspor() + " khz";
        if (formatIdx == 6)
            return "VBR" + (lajuEkspor != 0 ? " " + lajuEkspor + " khz" : "");
        return bitrate + " kbps"
                + (lajuEkspor != 0 ? " " + lajuEkspor + " khz" : "");
    }

    String namaBawaanEkspor() {
        // Nama bawaan termasuk ekstensi, persis lama.
        return namaAman(judul.isEmpty() ? "Audio" : judul)
                + " Mastering " + rincianEkspor() + "." + FORMAT_EXT[formatIdx];
    }

    void muatPilihanEkspor(SharedPreferences p) {
        String id = p.getString("export_format_id", "mp3");
        formatIdx = 0;
        for (int i = 0; i < FORMAT_ID.length; i++)
            if (FORMAT_ID[i].equals(id)) formatIdx = i;
        String bit = p.getString("export_bit_depth", "");
        bitWav = bit.startsWith("8-") ? 8 : bit.startsWith("16-") ? 16
                : bit.startsWith("32-bit float") ? -32
                : bit.startsWith("64-bit float") ? -64
                : bit.startsWith("32-") ? 32 : 24;
        String br = p.getString("export_bitrate", "");
        try { bitrate = Integer.parseInt(br.replace("k", "")); }
        catch (Exception e) { bitrate = 192; }
        String laju = p.getString("export_sample_rate", "Ikuti Sumber");
        try { lajuEkspor = Integer.parseInt(laju); }
        catch (Exception e) { lajuEkspor = 0; }
        mutuEkspor = Math.max(0, Math.min(100, p.getInt("export_quality", 100)));
        sesuaikanPilihanEkspor();
    }

    void simpanPilihanEkspor(boolean hapusMetadata) {
        Ui.prefs(this).edit()
                .putString("export_format_id", FORMAT_ID[formatIdx])
                .putString("export_bit_depth", labelBit(bitWav))
                .putString("export_bitrate", bitrate + "k")
                .putString("export_sample_rate",
                        lajuEkspor == 0 ? "Ikuti Sumber" : String.valueOf(lajuEkspor))
                .putInt("export_quality", mutuEkspor)
                .putBoolean("export_remove_meta", hapusMetadata)
                .apply();
    }

    void dialogEkspor() {
        if (pcm == null) { Ui.toast(this, "Pilih berkas dulu"); return; }
        sesuaikanPilihanEkspor();
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        // Dialog ekspor lama: padding samping 20dp, atas 8dp.
        isi.setPadding(Ui.dp(this, 20), Ui.dp(this, 8),
                Ui.dp(this, 20), Ui.dp(this, 8));
        final boolean[] namaManual = {false};
        final EditText kolomNama = new EditText(this);
        Ui.teks(this, isi, "Format:");
        Button bFormat = Ui.tombol(this, isi, FORMAT_EKSPOR[formatIdx], null);
        bFormat.setContentDescription("Format, kini " + FORMAT_EKSPOR[formatIdx]);
        TextView labelBitBaris = Ui.teks(this, isi, "Kedalaman Bit:");
        Button bBit = Ui.tombol(this, isi, labelBit(bitWav), null);
        bBit.setContentDescription("Kedalaman bit, kini " + labelBit(bitWav));
        TextView labelBitrateBaris = Ui.teks(this, isi, "Bitrate:");
        Button bBitrate = Ui.tombol(this, isi, bitrate + "k", null);
        bBitrate.setContentDescription("Bitrate, kini " + bitrate + "k");
        Ui.teks(this, isi, "Laju Sampel:");
        Button bLaju = Ui.tombol(this, isi, labelLaju(), null);
        TextView labelMutu = Ui.teks(this, isi, "Mutu Keluaran: " + mutuEkspor + "%");
        EditText kolomMutu = new EditText(this);
        kolomMutu.setText(String.valueOf(mutuEkspor));
        kolomMutu.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        kolomMutu.setContentDescription("Mutu keluaran dalam persen "
                + "0 sampai 100, kini " + mutuEkspor);
        kolomMutu.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s2, int a, int b, int c) {}
            public void onTextChanged(CharSequence s2, int a, int b, int c) {}
            public void afterTextChanged(android.text.Editable s2) {
                try {
                    mutuEkspor = Math.max(0, Math.min(100,
                            Integer.parseInt(s2.toString().trim())));
                    labelMutu.setText("Mutu Keluaran: " + mutuEkspor + "%");
                    kolomMutu.setContentDescription(
                            "Mutu keluaran dalam persen 0 sampai 100, kini "
                                    + mutuEkspor);
                } catch (Exception ignored) {}
            }
        });
        isi.addView(kolomMutu);
        CheckBox cPrivasi = Ui.centang(this, isi, "Hapus Metadata Privasi");
        cPrivasi.setChecked(Ui.prefs(this)
                .getBoolean("export_remove_meta", false));
        Ui.teks(this, isi, "Simpan Sebagai (nama berkas hasil):");
        kolomNama.setText(namaBawaanEkspor());
        kolomNama.setHint("Nama berkas hasil");
        kolomNama.setContentDescription("Kolom nama berkas hasil. Nama bawaan "
                + "mengikuti judul dan format yang dipilih, tanpa angka panjang. "
                + "Boleh diganti dengan mengetik nama sendiri sebelum menyimpan.");
        kolomNama.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(android.text.Editable s) { namaManual[0] = true; }
        });
        isi.addView(kolomNama);
        Runnable segarkan = () -> {
            sesuaikanPilihanEkspor();
            perbaruiLabel(bFormat, FORMAT_EKSPOR[formatIdx]);
            bFormat.setContentDescription("Format, kini " + FORMAT_EKSPOR[formatIdx]);
            perbaruiLabel(bBit, labelBit(bitWav));
            bBit.setContentDescription("Kedalaman bit, kini " + labelBit(bitWav));
            perbaruiLabel(bBitrate, bitrate + "k");
            bBitrate.setContentDescription("Bitrate, kini " + bitrate + "k");
            perbaruiLabel(bLaju, labelLaju());
            // Baris yang tidak berlaku hilang sepenuhnya, persis lama.
            bBit.setVisibility(formatBit() ? View.VISIBLE : View.GONE);
            labelBitBaris.setVisibility(formatBit() ? View.VISIBLE : View.GONE);
            bBitrate.setVisibility(formatBitrate() ? View.VISIBLE : View.GONE);
            labelBitrateBaris.setVisibility(
                    formatBitrate() ? View.VISIBLE : View.GONE);
            if (!namaManual[0]) {
                kolomNama.setText(namaBawaanEkspor());
                namaManual[0] = false;
            }
        };
        segarkan.run();
        bFormat.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Format")
                .setItems(FORMAT_EKSPOR, (d, w) -> {
                    formatIdx = w;
                    // Format diganti: tangga kembali ke bawaan format itu.
                    bitWav = formatIdx == 14 ? 16 : 24;
                    bitrate = formatIdx == 9 ? 12
                            : formatIdx == 10 ? 24 : 192;
                    lajuEkspor = lajuTetapFormat();
                    segarkan.run();
                }).show());
        bBit.setOnClickListener(v -> {
            int[] pilihan = pilihanBit();
            int kini = 0;
            for (int i = 0; i < pilihan.length; i++)
                if (pilihan[i] == bitWav) kini = i;
            bitWav = pilihan[(kini + 1) % pilihan.length];
            segarkan.run();
        });
        bBitrate.setOnClickListener(v -> {
            int[] pilihan = pilihanBitrate();
            int kini = 0;
            for (int i = 0; i < pilihan.length; i++)
                if (pilihan[i] == bitrate) kini = i;
            bitrate = pilihan[(kini + 1) % pilihan.length];
            segarkan.run();
        });
        bLaju.setOnClickListener(v -> {
            int[] pilihan = pilihanLaju();
            int kini = 0;
            for (int i = 0; i < pilihan.length; i++)
                if (pilihan[i] == lajuEkspor) kini = i;
            lajuEkspor = pilihan[(kini + 1) % pilihan.length];
            segarkan.run();
        });
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Ekspor Audio")
                .setView(bungkusGulir(isi))
                .create();
        Ui.tombol(this, isi, "Simpan", v -> {
            dialog.dismiss();
            simpanPilihanEkspor(cPrivasi.isChecked());
            ekspor(kolomNama.getText().toString(), cPrivasi.isChecked(),
                    namaManual[0]);
        });
        Ui.tombol(this, isi, "Batal", v -> dialog.dismiss());
        dialog.show();
    }

    String labelLaju() {
        int tetap = lajuTetapFormat();
        if (tetap != 0) return String.valueOf(tetap);
        if (lajuEkspor == 0) return "Ikuti Sumber";
        return String.valueOf(lajuEkspor);
    }

    ScrollView bungkusGulir(LinearLayout isi) {
        ScrollView s = new ScrollView(this);
        s.addView(isi);
        return s;
    }

    /** Label kbps dialog -> bitrate AMR tepat yang dikenal encoder. */
    static int bitrateAmrTepat(int kbpsLabel, boolean wb) {
        if (!wb) {
            switch (kbpsLabel) {
                case 5: return 4750;
                case 6: return 5900;
                case 7: return 6700;
                case 8: return 7950;
                case 10: return 10200;
                default: return 12200;
            }
        }
        switch (kbpsLabel) {
            case 7: return 6600;
            case 9: return 8850;
            case 12: return 12650;
            case 14: return 14250;
            case 16: return 15850;
            case 18: return 18250;
            case 20: return 19850;
            default: return 23850;
        }
    }

    void ekspor(String nama, boolean hapusMetadata, boolean namaManual) {
        Ui.toast(this, "Memproses dan menyimpan audio...");
        final int fmt = formatIdx, bit = bitWav, br = bitrate, mutu = mutuEkspor;
        new Thread(() -> {
            try {
                Hasil h = proses(pcm, fs);
                float[] cur = h.pcm;
                int laju = h.fs;
                int lajuTujuan = lajuAktualEkspor();
                boolean lajuBerubah = lajuTujuan != laju;
                if (lajuBerubah) {
                    cur = MesinAudio.resampleBerkualitas(cur, laju, lajuTujuan);
                    laju = lajuTujuan;
                }
                // Resample sinc bisa overshoot di atas puncak proses;
                // penahan -1 dBTP sebelum enkoder agar PCM tidak jenuh.
                // Tanpa alat dan tanpa ganti laju: tidak disentuh.
                if (h.adaAlat || lajuBerubah)
                    cur = MesinAudio.penahanPuncak(cur, MesinAudio.LANGIT_AMAN);
                // Penulis format sendiri tidak menulis metadata pribadi,
                // jadi hasil selalu bersih; centang privasi tidak mengubah isi.
                File folder = folderHasil("Edit_Audio");
                String dasar;
                if (namaManual && !nama.trim().isEmpty()) {
                    dasar = namaAman(nama.trim().replaceAll(
                            "(?i)\\.(wav|wave|mp3|mp2|aac|adts|m4a|m4b|flac|aiff|aif|opus|ogg|oga|amr|awb|au|snd|caf|w64|voc|wma)$", ""));
                } else {
                    dasar = namaAman(judul.isEmpty() ? "Audio" : judul)
                            + " Mastering " + rincianEkspor();
                }
                String ext = FORMAT_EXT[fmt];
                File tujuan = berkasUnik(folder, dasar, "." + ext);
                int effKbps = Math.max(32, Math.min(320, br * mutu / 100));
                switch (fmt) {
                    case 1:
                        Files.write(tujuan.toPath(),
                                MesinBerkas.tulisWav(cur, laju, bit));
                        break;
                    case 4:
                        Files.write(tujuan.toPath(),
                                // Tingkat kompresi FLAC persis lama:
                                // Mutu Keluaran persen x 12 / 100.
                                MesinFlac.enkodeFlac(cur, laju, bit,
                                        mutu * 12 / 100));
                        break;
                    case 5:
                        Files.write(tujuan.toPath(),
                                MesinFlac.enkodeAiff(cur, laju, bit));
                        break;
                    case 0: {
                        // Enkoder MP3 sendiri MPEG-1 (32/44,1/48 kHz):
                        // laju pilihan lain disesuaikan ke yang terdekat.
                        if (laju != fsMp3(laju))
                            cur = MesinAudio.penahanPuncak(
                                    MesinAudio.resampleBerkualitas(cur, laju, fsMp3(laju)),
                                    MesinAudio.LANGIT_AMAN);
                        byte[] mp3 = MesinMp3.enkode(cur, fsMp3(laju),
                                kbpsMp3(effKbps));
                        if (mp3.length == 0) throw new Exception("Hasil MP3 kosong");
                        Files.write(tujuan.toPath(), mp3);
                        break;
                    }
                    case 6: {
                        if (laju != fsMp3(laju))
                            cur = MesinAudio.penahanPuncak(
                                    MesinAudio.resampleBerkualitas(cur, laju, fsMp3(laju)),
                                    MesinAudio.LANGIT_AMAN);
                        byte[] mp3 = enkodeMp3Vbr(cur, fsMp3(laju), mutu);
                        if (mp3.length == 0) throw new Exception("Hasil MP3 kosong");
                        Files.write(tujuan.toPath(), mp3);
                        break;
                    }
                    case 2:
                        enkodeAacAdts(cur, laju, effKbps * 1000, tujuan);
                        break;
                    case 7:
                        DekoderAudio.encodeOpus(cur, 48000, effKbps * 1000, tujuan);
                        break;
                    case 8:
                        DekoderAudio.encodeOggVorbis(cur, laju,
                                effKbps * 1000, tujuan);
                        break;
                    case 9:
                        DekoderAudio.encodeAmr(cur, 8000,
                                bitrateAmrTepat(br, false), false, tujuan);
                        break;
                    case 10:
                        DekoderAudio.encodeAmr(cur, 16000,
                                bitrateAmrTepat(br, true), true, tujuan);
                        break;
                    case 11:
                        Files.write(tujuan.toPath(),
                                MesinTulisPcm.tulisAu(cur, laju, bit));
                        break;
                    case 12:
                        Files.write(tujuan.toPath(),
                                MesinTulisPcm.tulisCaf(cur, laju, bit));
                        break;
                    case 13:
                        Files.write(tujuan.toPath(),
                                MesinTulisPcm.tulisW64(cur, laju, bit));
                        break;
                    case 14:
                        Files.write(tujuan.toPath(),
                                MesinTulisPcm.tulisVoc(cur, laju, bit));
                        break;
                    default:
                        DekoderAudio.encodeM4a(cur, laju, effKbps * 1000, tujuan);
                        break;
                }
                if (!tujuan.exists() || tujuan.length() == 0)
                    throw new Exception("Berkas hasil kosong");
                final String pesan = "Audio berhasil diproses! Tersimpan di "
                        + "PlaProjects/Edit_Audio/" + tujuan.getName();
                runOnUiThread(() -> { Ui.toast(this, pesan); Ui.nadaSelesai(this, Ui.NADA_EDITOR_AUDIO); });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Ekspor gagal: " + e.getMessage()));
            }
        }).start();
    }
}
