package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** PDF terkunci: Standard Security R2-R6, buka kata sandi, dekripsi per objek,
 * tulis ulang tanpa enkripsi. Ubah dekripsi PDF hanya di berkas ini. */
/** Berkas ini hanya nama publik MesinPdfDekripsi; isi terpisah per bagian:
 * MesinPdfDekripsiDasar, MesinPdfDekripsiKripto, MesinPdfDekripsiKunci, MesinPdfDekripsiTulisUlang, MesinPdfDekripsiBuka.
 * Perbaikan satu bagian cukup membuka berkas bagiannya saja. */
public final class MesinPdfDekripsi extends MesinPdfDekripsiBuka {
    private MesinPdfDekripsi() {}
}
