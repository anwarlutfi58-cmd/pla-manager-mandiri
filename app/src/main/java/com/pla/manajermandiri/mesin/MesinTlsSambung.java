package com.pla.manajermandiri.mesin;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import java.util.Date;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Bagian MesinTls: sambungan dan jabat tangan TLS 1.3.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinTls, bukan layar/kelas tersendiri. */
abstract class MesinTlsSambung extends MesinTlsPssJadwal {
    static byte[] bacaPenuh(InputStream in, int jumlah) throws Exception {
        byte[] buf = new byte[jumlah];
        int terbaca = 0;
        while (terbaca < jumlah) {
            int n = in.read(buf, terbaca, jumlah - terbaca);
            if (n < 0) throw new IOException("sambungan diputus di tengah record TLS");
            terbaca += n;
        }
        return buf;
    }

    // --------------------------------------------------------------- jabat tangan

    /**
     * Jabat tangan TLS 1.3 sebagai klien di atas soket yang sudah
     * tersambung. Sertifikat klien disajikan bila server memintanya.
     */
    public static Sambungan sambung(Socket soket, KeyPair kunciRsa, byte[] sertifikatDer)
            throws Exception {
        return sambungAliran(soket.getInputStream(), soket.getOutputStream(),
                kunciRsa, sertifikatDer);
    }

    /** Sama seperti sambung, tetapi di atas aliran byte apa pun (untuk uji). */
    public static Sambungan sambungAliran(InputStream masuk, OutputStream keluar,
            KeyPair kunciRsa, byte[] sertifikatDer) throws Exception {
        LapisanRecord lapisan = new LapisanRecord(masuk, keluar);
        SecureRandom acak = new SecureRandom();
        byte[] kunciPribadiX = new byte[32];
        acak.nextBytes(kunciPribadiX);
        byte[] publikX = x25519(kunciPribadiX, MesinSpake2.keLittleEndian(
                BigInteger.valueOf(9), 32));

        byte[] clientHello = MesinTlsPesanJabat.buatClientHello(acak, publikX);
        ByteArrayOutputStream transkripMentah = new ByteArrayOutputStream();
        transkripMentah.write(clientHello);
        lapisan.kirimRecord(22, clientHello);

        // ServerHello (lewati ChangeCipherSpec bila ada)
        byte[] serverHello;
        while (true) {
            LapisanRecord.Record r = lapisan.bacaRecord();
            if (r.jenis == 20) continue;
            if (r.jenis == 21) throw new IOException("alert TLS dari server: "
                    + Arrays.toString(r.muatan));
            if (r.jenis != 22) throw new IOException("record awal bukan jabat tangan");
            serverHello = r.muatan;
            break;
        }
        byte[] publikServerX = MesinTlsPesanJabat.uraiServerHello(serverHello);
        transkripMentah.write(serverHello);
        byte[] hashChSh = hashSha256(transkripMentah.toByteArray());

        byte[] bersama = x25519(kunciPribadiX, publikServerX);
        boolean semuaNol = true;
        for (byte b : bersama) if (b != 0) { semuaNol = false; break; }
        if (semuaNol) throw new IOException("hasil X25519 nol");

        byte[] nol32 = new byte[32];
        byte[] rahasiaAwal = hkdfEkstrak(nol32, nol32);
        byte[] turunan = turunkanRahasia(rahasiaAwal, "derived", hashSha256(new byte[0]));
        byte[] rahasiaJabat = hkdfEkstrak(turunan, bersama);
        byte[] rahasiaKirimJabat = turunkanRahasia(rahasiaJabat, "c hs traffic", hashChSh);
        byte[] rahasiaTerimaJabat = turunkanRahasia(rahasiaJabat, "s hs traffic", hashChSh);
        lapisan.pasangKunciTerima(rahasiaTerimaJabat);

        // Pesan jabat tangan server terenkripsi sampai Finished.
        byte[] sertifikatServer = null;
        boolean dimintaSertifikat = false;
        boolean selesaiServer = false;
        byte[] sisa = new byte[0];
        while (!selesaiServer) {
            LapisanRecord.Record r = lapisan.bacaRecord();
            if (r.jenis == 20) continue;
            if (r.jenis == 21) throw new IOException("alert TLS dari server: "
                    + Arrays.toString(r.muatan));
            if (r.jenis != 22) throw new IOException("record jabat tangan tidak dikenal: "
                    + r.jenis);
            sisa = gabung(sisa, r.muatan);
            while (sisa.length >= 4) {
                int panjangPesan = ((sisa[1] & 0xff) << 16) | ((sisa[2] & 0xff) << 8)
                        | (sisa[3] & 0xff);
                if (sisa.length < 4 + panjangPesan) break;
                byte[] pesan = Arrays.copyOf(sisa, 4 + panjangPesan);
                sisa = Arrays.copyOfRange(sisa, 4 + panjangPesan, sisa.length);
                int jenisPesan = pesan[0] & 0xff;
                if (jenisPesan == 8) {           // EncryptedExtensions
                    transkripMentah.write(pesan);
                } else if (jenisPesan == 13) {   // CertificateRequest
                    dimintaSertifikat = true;
                    transkripMentah.write(pesan);
                } else if (jenisPesan == 11) {   // Certificate
                    sertifikatServer = MesinTlsPesanJabat.uraiSertifikatPertama(pesan);
                    transkripMentah.write(pesan);
                } else if (jenisPesan == 15) {   // CertificateVerify
                    byte[] hashSampaiSertifikat = hashSha256(transkripMentah.toByteArray());
                    MesinTlsPesanJabat.periksaCertificateVerify(pesan, sertifikatServer, hashSampaiSertifikat);
                    transkripMentah.write(pesan);
                } else if (jenisPesan == 20) {   // Finished
                    byte[] kunciSelesai = hkdfExpandLabel(rahasiaTerimaJabat,
                            "finished".getBytes(StandardCharsets.US_ASCII), new byte[0], 32);
                    byte[] harap = MesinSpake2.hmacSha256(kunciSelesai,
                            hashSha256(transkripMentah.toByteArray()));
                    byte[] terima = Arrays.copyOfRange(pesan, 4, pesan.length);
                    if (!MessageDigest.isEqual(harap, terima))
                        throw new IOException("Finished server tidak cocok");
                    transkripMentah.write(pesan);
                    selesaiServer = true;
                } else {
                    throw new IOException("pesan jabat tangan server tidak dikenal: "
                            + jenisPesan);
                }
            }
        }
        byte[] hashSampaiSelesaiServer = hashSha256(transkripMentah.toByteArray());

        byte[] turunan2 = turunkanRahasia(rahasiaJabat, "derived", hashSha256(new byte[0]));
        byte[] rahasiaInduk = hkdfEkstrak(turunan2, nol32);
        byte[] rahasiaKirimApp = turunkanRahasia(rahasiaInduk, "c ap traffic",
                hashSampaiSelesaiServer);
        byte[] rahasiaTerimaApp = turunkanRahasia(rahasiaInduk, "s ap traffic",
                hashSampaiSelesaiServer);
        byte[] rahasiaEkspor = turunkanRahasia(rahasiaInduk, "exp master",
                hashSampaiSelesaiServer);

        // Penerbangan klien, terenkripsi kunci jabat tangan klien.
        lapisan.pasangKunciKirim(rahasiaKirimJabat);
        ByteArrayOutputStream penerbangan = new ByteArrayOutputStream();
        if (dimintaSertifikat) {
            byte[] pesanSertifikat = MesinTlsPesanJabat.buatPesanSertifikat(sertifikatDer);
            penerbangan.write(pesanSertifikat);
            transkripMentah.write(pesanSertifikat);
            // CertificateVerify klien menandatangani transkrip sampai
            // Finished server TERMASUK pesan sertifikat klien (RFC 8446 4.4.3).
            byte[] hashSampaiSertifikatKlien = hashSha256(transkripMentah.toByteArray());
            byte[] pesanVerifikasi = MesinTlsPesanJabat.buatCertificateVerify(kunciRsa,
                    hashSampaiSertifikatKlien);
            penerbangan.write(pesanVerifikasi);
            transkripMentah.write(pesanVerifikasi);
        }
        byte[] hashUntukSelesaiKlien = hashSha256(transkripMentah.toByteArray());
        byte[] kunciSelesaiKlien = hkdfExpandLabel(rahasiaKirimJabat,
                "finished".getBytes(StandardCharsets.US_ASCII), new byte[0], 32);
        byte[] dataSelesai = MesinSpake2.hmacSha256(kunciSelesaiKlien, hashUntukSelesaiKlien);
        penerbangan.write(MesinTlsPesanJabat.buatPesanJabat(20, dataSelesai));
        lapisan.kirimRecord(22, penerbangan.toByteArray());

        // Beralih ke kunci aplikasi.
        lapisan.pasangKunciKirim(rahasiaKirimApp);
        lapisan.pasangKunciTerima(rahasiaTerimaApp);

        InputStream masukApp = new InputStream() {
            byte[] buf = new byte[0];
            int pos = 0;
            boolean tutup = false;

            boolean isi() throws IOException {
                while (pos >= buf.length) {
                    if (tutup) return false;
                    LapisanRecord.Record r;
                    try {
                        r = lapisan.bacaRecord();
                    } catch (IOException e) {
                        throw e;
                    } catch (Exception e) {
                        throw new IOException(e.getMessage(), e);
                    }
                    if (r.jenis == 23) {
                        buf = r.muatan;
                        pos = 0;
                    } else if (r.jenis == 21) {
                        tutup = true;
                        return false;
                    } else if (r.jenis == 22 && r.muatan.length > 0
                            && (r.muatan[0] & 0xff) == 4) { // NewSessionTicket, abaikan
                        continue;
                    } else if (r.jenis == 22 && r.muatan.length > 0
                            && (r.muatan[0] & 0xff) == 24) { // KeyUpdate
                        try {
                            boolean mintaBalas = r.muatan.length > 4 && r.muatan[4] == 1;
                            byte[] rahasiaBaruTerima = hkdfExpandLabel(lapisan.rahasiaTerima,
                                    "traffic upd".getBytes(StandardCharsets.US_ASCII),
                                    new byte[0], 32);
                            lapisan.pasangKunciTerima(rahasiaBaruTerima);
                            if (mintaBalas) {
                                lapisan.kirimRecord(22, MesinTlsPesanJabat.buatPesanJabat(24, new byte[]{0}));
                                byte[] rahasiaBaruKirim = hkdfExpandLabel(
                                        lapisan.rahasiaKirim,
                                        "traffic upd".getBytes(StandardCharsets.US_ASCII),
                                        new byte[0], 32);
                                lapisan.pasangKunciKirim(rahasiaBaruKirim);
                            }
                        } catch (Exception e) {
                            throw new IOException(e.getMessage(), e);
                        }
                    } else if (r.jenis == 20) {
                        continue;
                    } else {
                        throw new IOException("record aplikasi tidak dikenal: " + r.jenis);
                    }
                }
                return true;
            }

            public int read() throws IOException {
                if (!isi()) return -1;
                return buf[pos++] & 0xff;
            }

            public int read(byte[] b, int off, int len) throws IOException {
                if (len == 0) return 0;
                if (!isi()) return -1;
                int n = Math.min(len, buf.length - pos);
                System.arraycopy(buf, pos, b, off, n);
                pos += n;
                return n;
            }
        };
        OutputStream keluarApp = new OutputStream() {
            public void write(int b) throws IOException {
                write(new byte[]{(byte) b}, 0, 1);
            }

            public void write(byte[] b, int off, int len) throws IOException {
                int pos = off;
                int sisa = len;
                while (sisa > 0) {
                    int n = Math.min(sisa, 8192);
                    try {
                        lapisan.kirimRecord(23, Arrays.copyOfRange(b, pos, pos + n));
                    } catch (Exception e) {
                        throw new IOException(e.getMessage(), e);
                    }
                    pos += n;
                    sisa -= n;
                }
            }

            public void flush() throws IOException {
                lapisan.keluarMentah.flush();
            }
        };
        return new Sambungan(masukApp, keluarApp, sertifikatServer, rahasiaEkspor);
    }
}
