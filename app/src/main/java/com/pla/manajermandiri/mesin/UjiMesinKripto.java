package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Uji X25519, HKDF, SPAKE2, sertifikat, jabat tangan TLS 1.3.
 * Dijalankan UjiMesin.main dengan urutan yang sama seperti semula;
 * penghitung dan pembantu bersama di UjiMesin. */
final class UjiMesinKripto extends UjiMesin {
    private UjiMesinKripto() {}
    static void jalankan() throws Exception {
        // X25519 vektor RFC 7748
        byte[] xSkalar = hexKeByte("a546e36bf0527c9d3b16154b82465edd62144c0ac1fc5a18506a2244ba449ac4");
        byte[] xU = hexKeByte("e6db6867583030db3594c1a424b15f7c726624ec26b3353b10a903a6d0ab1c4c");
        cek(byteKeHex(MesinTls.x25519(xSkalar, xU)).equals(
                        "c3da55379de9c6908e94ea4df28d084f32eccf03491c71f754b4075577a28552"),
                "X25519 cocok vektor RFC 7748");
        // HKDF-SHA256 vektor RFC 5869 kasus 1
        byte[] ikm = new byte[22];
        Arrays.fill(ikm, (byte) 0x0b);
        byte[] okm = MesinSpake2.hkdfSha256(ikm,
                hexKeByte("000102030405060708090a0b0c"),
                hexKeByte("f0f1f2f3f4f5f6f7f8f9"), 42);
        cek(byteKeHex(okm).equals(
                "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865"),
                "HKDF-SHA256 cocok vektor RFC 5869");
        // SPAKE2: titik buta orde prima, Alice dan Bob kunci sama
        // Titik M/N adbd punya komponen kofaktor; sesudah dikali kofaktor
        // 8 hasilnya orde prima (kunci efemeral di-clamp kelipatan 8).
        cek(MesinSpake2.sama(MesinSpake2.kali(
                        MesinSpake2.kali(MesinSpake2.TITIK_M, java.math.BigInteger.valueOf(8)),
                        MesinSpake2.ORDE), MesinSpake2.identitas())
                && MesinSpake2.sama(MesinSpake2.kali(
                        MesinSpake2.kali(MesinSpake2.TITIK_N, java.math.BigInteger.valueOf(8)),
                        MesinSpake2.ORDE), MesinSpake2.identitas()),
                "titik M dan N SPAKE2 di kurva, kofaktor terbunuh");
        byte[] namaAlice = "adb pair client\0".getBytes(StandardCharsets.UTF_8);
        byte[] namaBob = "adb pair server\0".getBytes(StandardCharsets.UTF_8);
        byte[] kataSandi = gabungUji("123456".getBytes(StandardCharsets.UTF_8), new byte[64]);
        MesinSpake2.Konteks alice = new MesinSpake2.Konteks(true, namaAlice, namaBob, kataSandi);
        MesinSpake2.Konteks bob = new MesinSpake2.Konteks(false, namaAlice, namaBob, kataSandi);
        byte[] pesanAlice = alice.buatPesan();
        byte[] pesanBob = bob.buatPesan();
        cek(pesanAlice.length == 32 && pesanBob.length == 32, "pesan SPAKE2 32 byte");
        byte[] kunciAlice = alice.prosesPesan(pesanBob);
        byte[] kunciBob = bob.prosesPesan(pesanAlice);
        cek(Arrays.equals(kunciAlice, kunciBob), "SPAKE2 Alice Bob kunci sesi sama");
        byte[] peerAlice = MesinSpake2.buatPeerInfo(0,
                "KUNCI-PUBLIK-UJI pla@mandiri\0".getBytes(StandardCharsets.UTF_8));
        byte[] sandiPeer = alice.enkripsi(peerAlice);
        cek(sandiPeer.length == 8192 + 16, "PeerInfo terenkripsi 8192+tag");
        cek(Arrays.equals(bob.dekripsi(sandiPeer), peerAlice),
                "PeerInfo Alice terbaca Bob");
        byte[] peerBob = MesinSpake2.buatPeerInfo(0,
                "GUID-PERANGKAT-UJI".getBytes(StandardCharsets.UTF_8));
        cek(Arrays.equals(alice.dekripsi(bob.enkripsi(peerBob)), peerBob),
                "PeerInfo Bob terbaca Alice");
        // Kode salah: kunci beda dan dekripsi PeerInfo gagal
        MesinSpake2.Konteks aliceSalah = new MesinSpake2.Konteks(true, namaAlice, namaBob,
                gabungUji("654321".getBytes(StandardCharsets.UTF_8), new byte[64]));
        MesinSpake2.Konteks bob2 = new MesinSpake2.Konteks(false, namaAlice, namaBob, kataSandi);
        byte[] pesanSalah = aliceSalah.buatPesan();
        byte[] pesanBob2 = bob2.buatPesan();
        aliceSalah.prosesPesan(pesanBob2);
        bob2.prosesPesan(pesanSalah);
        boolean dekripsiGagal = false;
        try {
            bob2.dekripsi(aliceSalah.enkripsi(peerAlice));
        } catch (Exception e) {
            dekripsiGagal = true;
        }
        cek(dekripsiGagal, "kode pairing salah dekripsi PeerInfo gagal");
        // Sertifikat tanda tangan sendiri terbaca CertificateFactory
        java.security.KeyPairGenerator genRsa = java.security.KeyPairGenerator.getInstance("RSA");
        genRsa.initialize(2048);
        java.security.KeyPair kunciKlien = genRsa.generateKeyPair();
        java.security.KeyPair kunciServer = genRsa.generateKeyPair();
        byte[] sertKlien = MesinTls.buatSertifikatSendiri(kunciKlien, "pla@mandiri");
        byte[] sertServer = MesinTls.buatSertifikatSendiri(kunciServer, "adbd-uji");
        java.security.cert.Certificate sertBaca = java.security.cert.CertificateFactory
                .getInstance("X.509").generateCertificate(new ByteArrayInputStream(sertKlien));
        cek(sertBaca.getPublicKey().equals(kunciKlien.getPublic()),
                "sertifikat sendiri terbaca, kunci publik cocok");
        // Jabat tangan TLS 1.3 melawan server Java, sertifikat klien diminta
        String[] hasilServer = new String[1];
        Exception[] galatServer = new Exception[1];
        java.net.ServerSocket soketServer = new java.net.ServerSocket(0, 50,
                java.net.InetAddress.getByName("127.0.0.1"));
        Thread utasServer = new Thread(() -> {
            try {
                java.security.KeyStore ks = java.security.KeyStore.getInstance("PKCS12");
                ks.load(null, null);
                java.security.cert.Certificate sertSrv = java.security.cert.CertificateFactory
                        .getInstance("X.509")
                        .generateCertificate(new ByteArrayInputStream(sertServer));
                ks.setKeyEntry("server", kunciServer.getPrivate(), "uji".toCharArray(),
                        new java.security.cert.Certificate[]{sertSrv});
                javax.net.ssl.KeyManagerFactory kmf = javax.net.ssl.KeyManagerFactory
                        .getInstance(javax.net.ssl.KeyManagerFactory.getDefaultAlgorithm());
                kmf.init(ks, "uji".toCharArray());
                javax.net.ssl.SSLContext konteks = javax.net.ssl.SSLContext.getInstance("TLSv1.3");
                konteks.init(kmf.getKeyManagers(),
                        new javax.net.ssl.TrustManager[]{new javax.net.ssl.X509TrustManager() {
                            public void checkClientTrusted(
                                    java.security.cert.X509Certificate[] c, String a) { }
                            public void checkServerTrusted(
                                    java.security.cert.X509Certificate[] c, String a) { }
                            public java.security.cert.X509Certificate[] getAcceptedIssuers() {
                                return new java.security.cert.X509Certificate[0];
                            }
                        }}, null);
                javax.net.ssl.SSLSocket ss = (javax.net.ssl.SSLSocket)
                        konteks.getSocketFactory().createSocket(soketServer.accept(),
                                "127.0.0.1", soketServer.getLocalPort(), true);
                ss.setUseClientMode(false);
                ss.setNeedClientAuth(true);
                ss.startHandshake();
                byte[] buf = new byte[64];
                int nSrv = ss.getInputStream().read(buf);
                hasilServer[0] = new String(buf, 0, nSrv, StandardCharsets.UTF_8);
                ss.getOutputStream().write("BALASAN-UJI".getBytes(StandardCharsets.UTF_8));
                ss.getOutputStream().flush();
                Thread.sleep(300);
                ss.close();
            } catch (Exception e) {
                galatServer[0] = e;
            }
        });
        utasServer.start();
        java.net.Socket soketKlien = new java.net.Socket("127.0.0.1",
                soketServer.getLocalPort());
        soketKlien.setSoTimeout(10000);
        MesinTls.Sambungan tls = MesinTls.sambung(soketKlien, kunciKlien, sertKlien);
        cek(Arrays.equals(tls.sertifikatServer, sertServer),
                "TLS sertifikat server diterima persis");
        byte[] material = tls.eksporMaterial("adb-label\0".getBytes(StandardCharsets.UTF_8), 64);
        cek(material.length == 64, "material ekspor TLS 64 byte");
        tls.keluar.write("HALO-UJI".getBytes(StandardCharsets.UTF_8));
        tls.keluar.flush();
        byte[] balasan = new byte[64];
        int nBalas = tls.masuk.read(balasan);
        cek(new String(balasan, 0, nBalas, StandardCharsets.UTF_8).equals("BALASAN-UJI"),
                "TLS data aplikasi bolak-balik");
        utasServer.join(10000);
        soketServer.close();
        soketKlien.close();
        cek(galatServer[0] == null && "HALO-UJI".equals(hasilServer[0]),
                "server TLS menerima data dan sertifikat klien"
                        + (galatServer[0] != null ? ": " + galatServer[0] : ""));
    }
}
