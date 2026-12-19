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
import java.io.File;

/** Bagian Proses & Simpan Audio: pilihan format/bit/bitrate/laju/mutu,
 * dialog ekspor dan penulisan hasil. Label/nilai awal ekspor di berkas ini. */
abstract class EditorAudioEkspor extends EditorAudioPratinjau {
    // ================= folder hasil =================
    /** Folder hasil: PlaProjects di akar penyimpanan bila benar
     *  bisa ditulis (diuji menulis berkas kecil, bukan sekadar
     *  mkdirs/canWrite yang bisa berbohong tanpa izin semua
     *  berkas); bila tidak, folder khusus aplikasi yang selalu
     *  bisa ditulis tanpa izin apa pun, supaya Simpan tidak
     *  pernah gagal hanya karena izin folder. */
    File folderHasil(String sub) throws Exception {
        File utama = new File(new File(
                Environment.getExternalStorageDirectory(),
                "PlaProjects"), sub);
        if (bisaDitulis(utama)) return utama;
        File khusus = getExternalFilesDir(null);
        if (khusus != null) {
            File f = new File(new File(khusus, "PlaProjects"), sub);
            if (bisaDitulis(f)) return f;
        }
        File dalam = new File(new File(getFilesDir(),
                "PlaProjects"), sub);
        if (bisaDitulis(dalam)) return dalam;
        throw new Exception("Folder hasil tidak bisa dibuat/ditulis");
    }

    static boolean bisaDitulis(File f) {
        try {
            if (!f.isDirectory() && !f.mkdirs()) return false;
            File uji = new File(f, ".uji-tulis");
            java.io.FileOutputStream o =
                    new java.io.FileOutputStream(uji);
            o.write(1);
            o.close();
            return uji.delete() || !uji.exists();
        } catch (Throwable t) {
            return false;
        }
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
    // Sesudah VOC: enkoder tulisan sendiri WavPack/TTA/ALAC
    // (lossless), MP2, MIDI (partitur melodi satu suara), AC-3,
    // lalu WMA, APE (lossless), MPC, dan DTS.
    static final String[] FORMAT_EKSPOR = {"MP3", "WAV", "AAC", "M4A",
            "FLAC (Lossless)", "AIFF", "MP3 VBR", "Opus",
            "OGG (Vorbis)", "AMR", "AMR-WB", "AU", "CAF", "W64", "VOC",
            "WavPack (Lossless)", "TTA (Lossless)", "ALAC (Lossless)",
            "MP2", "MIDI", "AC-3",
            "WMA", "APE (Lossless)", "MPC", "DTS"};

    static final String[] FORMAT_ID = {"mp3", "wav", "aac", "m4a", "flac",
            "aiff", "mp3vbr", "opus", "ogg", "amr", "awb", "au", "caf",
            "w64", "voc", "wv", "tta", "alac", "mp2", "mid", "ac3",
            "wma", "ape", "mpc", "dts"};

    static final String[] FORMAT_EXT = {"mp3", "wav", "aac", "m4a", "flac",
            "aiff", "mp3", "opus", "ogg", "amr", "awb", "au", "caf",
            "w64", "voc", "wv", "tta", "alac", "mp2", "mid", "ac3",
            "wma", "ape", "mpc", "dts"};

    boolean formatBit() {
        return formatIdx == 1 || formatIdx == 4 || formatIdx == 5
                || (formatIdx >= 11 && formatIdx <= 17) || formatIdx == 22;
    }

    boolean formatBitrate() {
        return formatIdx == 0 || formatIdx == 2 || formatIdx == 3
                || (formatIdx >= 7 && formatIdx <= 10) || formatIdx == 18
                || formatIdx == 20 || formatIdx == 21 || formatIdx == 23
                || formatIdx == 24;
    }

    int[] pilihanBit() {
        if (formatIdx == 4 || formatIdx == 15 || formatIdx == 16
                || formatIdx == 22)
            return new int[]{16, 24};
        if (formatIdx == 17) return new int[]{16, 24, 32}; // ALAC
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
        if (formatIdx == 18) // MP2 stereo
            return new int[]{64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384};
        if (formatIdx == 20) return new int[]{512, 576, 640}; // AC-3
        if (formatIdx == 21) // WMA
            return new int[]{40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};
        if (formatIdx == 23) // MPC
            return new int[]{64, 96, 128, 160, 192, 224, 256, 320, 384};
        if (formatIdx == 24) // DTS
            return new int[]{128, 192, 256, 320, 384, 448, 512, 640, 768, 960, 1152, 1536};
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
        if (formatIdx == 18 || formatIdx == 20 || formatIdx == 23
                || formatIdx == 24)
            return new int[]{0, 32000, 44100, 48000};
        if (formatIdx == 21) return new int[]{0, 44100, 48000}; // WMA
        if (formatIdx == 19) return new int[]{0}; // MIDI ikuti sumber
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
            bitrate = formatIdx == 9 ? 12 : formatIdx == 10 ? 24
                    : formatIdx == 20 ? 640 : formatIdx == 24 ? 768 : 192;
        if (!adaDi(pilihanLaju(), lajuEkspor))
            lajuEkspor = lajuTetapFormat();
    }

    /** Laju sumber efektif: hasil Resample TIDAK dibatalkan ekspor. */
    int fsSumberEfektif() {
        return c("tab_resample") ? TARGET_FS[targetFsIdx] : fs;
    }

    /** Sama, tetapi dari potret keadaan ekspor (bukan keadaan
     *  hidup yang bisa berubah sesudah Simpan ditekan). */
    int fsSumberEfektif(Potret potret, int fsSumber) {
        return potret.c("tab_resample")
                ? TARGET_FS[potret.targetFsIdx] : fsSumber;
    }

    int lajuAktualEkspor(Potret potret, int fsSumber) {
        int sumber = fsSumberEfektif(potret, fsSumber);
        int tetap = lajuTetapFormat();
        if (tetap != 0) return tetap;
        if (lajuEkspor != 0) return lajuEkspor;
        if (formatIdx == 0 || formatIdx == 6 || formatIdx == 18
                || formatIdx == 20 || formatIdx == 23 || formatIdx == 24)
            return fsMp3(sumber);
        if (formatIdx == 21)
            return sumber == 48000 ? 48000 : 44100;
        if (formatIdx == 8) return Math.min(sumber, 48000);
        return sumber;
    }

    int lajuAktualEkspor() {
        int tetap = lajuTetapFormat();
        if (tetap != 0) return tetap;
        if (lajuEkspor != 0) return lajuEkspor;
        int sumber = fsSumberEfektif();
        if (formatIdx == 0 || formatIdx == 6 || formatIdx == 18
                || formatIdx == 20 || formatIdx == 23 || formatIdx == 24)
            return fsMp3(sumber);
        // WMA hanya 44,1/48 kHz.
        if (formatIdx == 21)
            return sumber == 48000 ? 48000 : 44100;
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
        if (formatIdx == 19) return "melodi";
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
                            : formatIdx == 10 ? 24
                            : formatIdx == 20 ? 640
                            : formatIdx == 24 ? 768 : 192;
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

    /** Ditulis di EditorAudioEksporTulis. */
    abstract void ekspor(String nama, boolean hapusMetadata,
            boolean namaManual);
}
