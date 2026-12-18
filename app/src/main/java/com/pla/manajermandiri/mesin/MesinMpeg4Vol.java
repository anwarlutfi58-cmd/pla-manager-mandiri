package com.pla.manajermandiri.mesin;

/** Pembaca kepala VOL MPEG-4 Part 2 (ISO/IEC 14496-2). */
final class MesinMpeg4Vol {
    private MesinMpeg4Vol() {}

    static void bacaVol(MesinMpeg4 m, MesinBit b) throws Exception {
        b.baca(1); // random_accessible_vol
        b.baca(8); // video_object_type_indication
        m.verid = 1;
        if (b.baca(1) == 1) { m.verid = b.baca(4); b.baca(3); }
        int aspek = b.baca(4);
        if (aspek == 15) { b.baca(8); b.baca(8); }
        if (b.baca(1) == 1) { // vol_control_parameters
            int kroma = b.baca(2);
            if (kroma != 1)
                throw new Exception("MPEG-4 kroma format " + kroma
                        + " belum didukung (hanya 4:2:0)");
            b.baca(1); // low_delay
            if (b.baca(1) == 1) { // vbv_parameters
                b.baca(15); b.baca(1); b.baca(15); b.baca(1);
                b.baca(15); b.baca(1); b.baca(3);
                b.baca(11); b.baca(1); b.baca(15); b.baca(1);
            }
        }
        int bentuk = b.baca(2);
        if (bentuk != 0)
            throw new Exception("MPEG-4 bentuk objek bukan persegi "
                    + "belum didukung");
        b.baca(1);
        m.resolusiWaktu = Math.max(1, b.baca(16));
        b.baca(1);
        if (b.baca(1) == 1) b.baca(bitWaktu(m));
        b.baca(1); m.lebar = b.baca(13); b.baca(1);
        m.tinggi = b.baca(13); b.baca(1);
        m.interlace = b.baca(1) == 1;
        m.obmcMati = b.baca(1) == 1;
        m.spriteUsage = m.verid == 1 ? b.baca(1) : b.baca(2);
        m.lebarVop = m.lebar; m.tinggiVop = m.tinggi;
        if (m.spriteUsage == 1) { // sprite statis
            m.spriteLebar = b.baca(13); b.baca(1);
            m.spriteTinggi = b.baca(13); b.baca(1);
            m.spriteKiri = b.baca(13); b.baca(1);
            m.spriteAtas = b.baca(13); b.baca(1);
        }
        if (m.spriteUsage == 1 || m.spriteUsage == 2) {
            m.titikWarp = b.baca(6);
            if (m.titikWarp > 4)
                throw new Exception("MPEG-4 titik warp sprite "
                        + m.titikWarp + " belum didukung");
            m.akurasiWarp = b.baca(2);
            m.kecerahanSprite = b.baca(1) == 1;
            if (m.spriteUsage == 1)
                m.spriteLatensiRendah = b.baca(1) == 1;
        } else if (m.spriteUsage != 0)
            throw new Exception("MPEG-4 sprite usage "
                    + m.spriteUsage + " belum didukung");
        if (b.baca(1) == 1) { // not_8_bit
            m.presisiKuant = b.baca(4); b.baca(4);
            throw new Exception("MPEG-4 bukan 8-bit belum didukung");
        }
        m.jenisKuant = b.baca(1);
        if (m.jenisKuant == 1) {
            if (b.baca(1) == 1) m.matriksIntra = bacaMatriks(b);
            if (b.baca(1) == 1) m.matriksNon = bacaMatriks(b);
        }
        if (m.verid != 1) m.quarterPel = b.baca(1) == 1;
        if (b.baca(1) == 0)
            throw new Exception("MPEG-4 complexity-estimation "
                    + "belum didukung");
        m.resyncMati = b.baca(1) == 1;
        m.dataPartisi = b.baca(1) == 1;
        if (m.dataPartisi) m.rvlc = b.baca(1) == 1;
        if (m.verid != 1) {
            if (b.baca(1) == 1) { // newpred_enable
                b.baca(2); b.baca(1);
                throw new Exception("MPEG-4 newpred belum didukung");
            }
            if (b.baca(1) == 1)
                throw new Exception("MPEG-4 reduced-resolution "
                        + "belum didukung");
        }
        if (b.baca(1) == 1)
            throw new Exception("MPEG-4 scalability belum didukung");
        m.volDibaca = true;
    }

    private static int[] bacaMatriks(MesinBit b) {
        int[] m = new int[64];
        int terakhir = 8;
        for (int i = 0; i < 64; i++) {
            int v = b.baca(8);
            if (v == 0) { // sisa diisi nilai nonzero terakhir
                for (int k = i; k < 64; k++)
                    m[MesinH263Tabel.ZIGZAG[k]] = terakhir;
                break;
            }
            terakhir = v;
            m[MesinH263Tabel.ZIGZAG[i]] = v;
        }
        return m;
    }

    static int bitWaktu(MesinMpeg4 m) {
        int n = 0, r = m.resolusiWaktu - 1;
        while (r > 0) { n++; r >>= 1; }
        return Math.max(1, n);
    }
}
