package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Pilihan tambahan dekode sendiri: kata sandi TTA format 2 dan
 * berkas koreksi WavPack .wvc yang menyertai .wv hibrida.
 * Kata sandi tidak disimpan aplikasi; pemanggil memberikannya
 * sesudah meminta ke pengguna.
 */
public final class MesinDekodeOpsi {
    public char[] kataSandi;
    public byte[] koreksiWvc;

    public MesinDekodeOpsi() {
    }

    public MesinDekodeOpsi(char[] kataSandi, byte[] koreksiWvc) {
        this.kataSandi = kataSandi;
        this.koreksiWvc = koreksiWvc;
    }

    /** Berkas perlu kata sandi yang belum diberikan pengguna. */
    public static final class PerluKataSandiException
            extends IOException {
        public PerluKataSandiException(String pesan) {
            super(pesan);
        }
    }
}
