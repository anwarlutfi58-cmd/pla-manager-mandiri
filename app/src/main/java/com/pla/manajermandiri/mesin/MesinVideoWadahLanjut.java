package com.pla.manajermandiri.mesin;

import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.pla.manajermandiri.mesin.MesinVideoWadah.Info;
import com.pla.manajermandiri.mesin.MesinVideoWadah.Sampel;

/**
 * Demuxer lanjutan tulisan sendiri: MKV/WebM (EBML), MP4/MOV/3GP
 * (kotak ISO), ASF/WMV. Pasangan MesinVideoWadah (AVI/FLV/TS/PS);
 * hasil dan cara pakainya sama: daftar sampel + keterangan codec
 * untuk MediaCodec bawaan HP.
 */
final class MesinVideoWadahLanjut {
    private MesinVideoWadahLanjut() {}

    static Info baca(RandomAccessFile raf, String jenis) throws Exception {
        switch (jenis) {
            case "mkv": return MesinVideoWadahMkv.bacaMkv(raf);
            case "asf": return MesinVideoWadahAsf.bacaAsf(raf);
            default: return MesinVideoWadahMp4.bacaMp4(raf, jenis);
        }
    }

    // ===== MKV / WebM (EBML) =====
}
