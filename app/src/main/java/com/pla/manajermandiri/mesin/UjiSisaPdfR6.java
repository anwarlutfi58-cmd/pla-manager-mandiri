package com.pla.manajermandiri.mesin;

/** Contoh nyata AES-256 R6 (dibuat pikepdf/qpdf, /V 5 /R 6 AESV3):
 *  sandi pengguna dan pemilik membuka, sandi salah ditolak. */
public final class UjiSisaPdfR6 {
    public static void main(String[] a) throws Exception {
        byte[] pdf = java.util.Base64.getDecoder().decode(
            "JVBERi0xLjcKJb/3ov4KMSAwIG9iago8PCAvRXh0ZW5zaW9ucyA8PCAvQURCRSA8PCAvQmFzZVZl"
            + "cnNpb24gLzEuNyAvRXh0ZW5zaW9uTGV2ZWwgOCA+PiA+PiAvUGFnZXMgMiAwIFIgL1R5cGUgL0Nh"
            + "dGFsb2cgPj4KZW5kb2JqCjIgMCBvYmoKPDwgL0NvdW50IDEgL0tpZHMgWyAzIDAgUiBdIC9UeXBl"
            + "IC9QYWdlcyA+PgplbmRvYmoKMyAwIG9iago8PCAvQ29udGVudHMgNCAwIFIgL01lZGlhQm94IFsg"
            + "MCAwIDMwMCAyMDAgXSAvUGFyZW50IDIgMCBSIC9SZXNvdXJjZXMgPDwgPj4gL1R5cGUgL1BhZ2Ug"
            + "Pj4KZW5kb2JqCjQgMCBvYmoKPDwgL0xlbmd0aCAzMiAvRmlsdGVyIC9GbGF0ZURlY29kZSA+Pgpz"
            + "dHJlYW0K+6AHaoL+VwDwquGUwG8uSF5RWxolfo0wJcvh6mQE1w0KZW5kc3RyZWFtCmVuZG9iago1"
            + "IDAgb2JqCjw8IC9DRiA8PCAvU3RkQ0YgPDwgL0F1dGhFdmVudCAvRG9jT3BlbiAvQ0ZNIC9BRVNW"
            + "MyAvTGVuZ3RoIDMyID4+ID4+IC9GaWx0ZXIgL1N0YW5kYXJkIC9MZW5ndGggMjU2IC9PIDwwZGQ3"
            + "MTE0MzQ5ZWNkYzg0NmY5NzdhMTBhYzQ0ZTI5MzMyNTgzNzAwZTdlODcxZjFkYWE3ZGE1OGM1ODdl"
            + "ZjdkZDRlYjRiZjIxOGY0YThiMjkxNTk1ZWY4ZDkwZDNmZGE+IC9PRSA8M2JmMWUwODU1MDEzNzJm"
            + "MDAxZWQxYzU2NjY2ZjY4NDBkZmE1ZDgzMDkzZThjYjY5NTc3ZWViYzc2ZjdlYTJlOD4gL1AgLTEw"
            + "MjggL1Blcm1zIDxhMWJmYTQyZTQ1NDQwMjU4ODQxZWQyOTIwODQ3NDRmOD4gL1IgNiAvU3RtRiAv"
            + "U3RkQ0YgL1N0ckYgL1N0ZENGIC9VIDw1OWY5YmM3MjQ0MzUwMWU1ZTYzOWE1ZjI4MmQ5YmVjMGNh"
            + "YmExNzg5ODY2NmY0YjcwMzM4OWUzNzQ4MjUxNzFmYzBlZGQ0YjBiNTBkMGI0NTY0OTRlNmFhMDFj"
            + "ZWZhZWY+IC9VRSA8ZDA1MmI4NDU1MGVmZGE2OTJhNGYzOWExYjUxM2YwZmFhMGMwYmJlZGQ0ZWJl"
            + "YWQ5MDUzODY1NDVhMmMzMDQwOD4gL1YgNSA+PgplbmRvYmoKeHJlZgowIDYKMDAwMDAwMDAwMCA2"
            + "NTUzNSBmIAowMDAwMDAwMDE1IDAwMDAwIG4gCjAwMDAwMDAxMzAgMDAwMDAgbiAKMDAwMDAwMDE4"
            + "OSAwMDAwMCBuIAowMDAwMDAwMjk1IDAwMDAwIG4gCjAwMDAwMDAzOTggMDAwMDAgbiAKdHJhaWxl"
            + "ciA8PCAvUm9vdCAxIDAgUiAvU2l6ZSA2IC9JRCBbPDg5MjhiY2FhYzlhN2FiYmZkZmE0ZmI4NDlj"
            + "ZDA4ZmI3Pjw4OTI4YmNhYWM5YTdhYmJmZGZhNGZiODQ5Y2QwOGZiNz5dIC9FbmNyeXB0IDUgMCBS"
            + "ID4+CnN0YXJ0eHJlZgo5NDgKJSVFT0YK");
        byte[] out = MesinPdfDekripsi.dekripsiPdf(pdf, "rahasia123");
        if (!new String(out, 0, 5).equals("%PDF-"))
            throw new AssertionError("R6 pengguna");
        byte[] out2 = MesinPdfDekripsi.dekripsiPdf(pdf, "pemilik456");
        if (out2.length != out.length) throw new AssertionError("R6 pemilik");
        boolean ditolak = false;
        try { MesinPdfDekripsi.dekripsiPdf(pdf, "salah"); }
        catch (Exception e) { ditolak = true; }
        if (!ditolak) throw new AssertionError("R6 sandi salah diterima");
        System.out.println("UjiSisaPdfR6 LULUS: AES-256 R6 nyata terbuka "
                + out.length + " byte, pemilik terbuka, salah ditolak");
    }
}
