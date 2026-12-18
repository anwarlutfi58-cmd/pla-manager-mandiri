package com.pla.manajermandiri.mesin;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.List;
import java.util.zip.CRC32;

/** Keluaran folder yang dibagi ke berkas-berkas subaliran berurutan. */
final class PemisahBerkas7z extends OutputStream {
    private final File tujuan;
    private final List<Berkas7z> berkas;
    private int indeks;
    private long sisaBerkas;
    private OutputStream keluarBerkas;
    private CRC32 crcBerkas;
    private final CRC32 crcFolder = new CRC32();

    PemisahBerkas7z(File tujuan, List<Berkas7z> berkas) {
        this.tujuan = tujuan;
        this.berkas = berkas;
    }

    private void bukaBerikutnya() throws IOException {
        while (indeks < berkas.size()) {
            Berkas7z b = berkas.get(indeks);
            File keluar = MesinArsipRar7z.berkasAman(tujuan, b.nama);
            File induk = keluar.getParentFile();
            if (induk != null) induk.mkdirs();
            keluarBerkas = new FileOutputStream(keluar);
            crcBerkas = new CRC32();
            sisaBerkas = b.ukuran;
            if (sisaBerkas > 0) return;
            tutupBerkas(); // berkas kosong beraliran
        }
    }

    private void tutupBerkas() throws IOException {
        Berkas7z b = berkas.get(indeks);
        keluarBerkas.close();
        keluarBerkas = null;
        if (b.adaCrc && crcBerkas.getValue() != b.crc)
            throw new IOException("CRC32 berkas \"" + b.nama
                    + "\" tidak cocok; arsip 7z rusak.");
        indeks++;
    }

    @Override public void write(int b) throws IOException {
        write(new byte[]{(byte) b}, 0, 1);
    }

    @Override public void write(byte[] b, int off, int len)
            throws IOException {
        crcFolder.update(b, off, len);
        while (len > 0) {
            if (keluarBerkas == null) {
                bukaBerikutnya();
                if (keluarBerkas == null)
                    throw new IOException("Arsip 7z rusak (keluaran "
                            + "folder melebihi ukuran berkas).");
            }
            int ambil = (int) Math.min(len, sisaBerkas);
            keluarBerkas.write(b, off, ambil);
            crcBerkas.update(b, off, ambil);
            off += ambil;
            len -= ambil;
            sisaBerkas -= ambil;
            if (sisaBerkas == 0) tutupBerkas();
        }
    }

    long selesai() throws IOException {
        if (keluarBerkas != null) {
            if (sisaBerkas > 0)
                throw new IOException("Arsip 7z terpotong (berkas \""
                        + berkas.get(indeks).nama + "\" kurang "
                        + sisaBerkas + " byte).");
            tutupBerkas();
        }
        // Berkas kosong beraliran di ekor folder.
        while (indeks < berkas.size()) {
            Berkas7z b = berkas.get(indeks);
            if (b.ukuran != 0)
                throw new IOException("Arsip 7z terpotong (berkas \""
                        + b.nama + "\" tidak ada isinya).");
            File keluar = MesinArsipRar7z.berkasAman(tujuan, b.nama);
            File induk = keluar.getParentFile();
            if (induk != null) induk.mkdirs();
            try (OutputStream out = new FileOutputStream(keluar)) {
                // kosong
            }
            if (b.adaCrc && b.crc != 0)
                throw new IOException("CRC32 berkas \"" + b.nama
                        + "\" tidak cocok; arsip 7z rusak.");
            indeks++;
        }
        return crcFolder.getValue();
    }
}
