package com.pla.manajermandiri.mesin;

import java.io.IOException;

/** Pembaca MOD (ProTracker) tulisan sendiri untuk MesinTracker. */
final class MesinTrackerMod {
    private MesinTrackerMod() {}

    // ===== MOD (ProTracker) =====

    private static final int[] PERIODE_MOD = {
            1712, 1616, 1524, 1440, 1356, 1280, 1208, 1140, 1076, 1016, 960, 906,
            856, 808, 762, 720, 678, 640, 604, 570, 538, 508, 480, 453,
            428, 404, 381, 360, 339, 320, 302, 285, 269, 254, 240, 226,
            214, 202, 190, 180, 170, 160, 151, 143, 135, 127, 120, 113};

    static int nadaDariPeriode(int periode) {
        if (periode <= 0) return -1;
        int terbaik = 0;
        double selisihTerbaik = Double.MAX_VALUE;
        for (int i = 0; i < PERIODE_MOD.length; i++) {
            double s = Math.abs(Math.log((double) periode
                    / PERIODE_MOD[i]));
            if (s < selisihTerbaik) { selisihTerbaik = s; terbaik = i; }
        }
        return 24 + terbaik; // periode 428 = C-2 -> semitone 48
    }

    static MesinTracker.Lagu baca(byte[] b) throws IOException {
        if (b.length < 1084)
            throw new IOException("Berkas MOD terlalu kecil");
        String magic = MesinDekodePcm.ascii(b, 1080, 4);
        int kanal;
        switch (magic) {
            case "M.K.": case "M!K!": case "FLT4": case "4CHN":
                kanal = 4; break;
            case "6CHN": kanal = 6; break;
            case "8CHN": case "FLT8": kanal = 8; break;
            default:
                if (magic.endsWith("CH") || magic.endsWith("CN")) {
                    try {
                        kanal = Integer.parseInt(magic.substring(0, 2));
                    } catch (NumberFormatException e) { kanal = 4; }
                } else {
                    // MOD 15-sampel lama tanpa magic tidak didukung;
                    // berkas tanpa magic yang dikenal ditolak jelas.
                    throw new IOException("MOD tanpa tanda kanal yang "
                            + "dikenal ('" + magic + "')");
                }
        }
        MesinTracker.Lagu lagu = new MesinTracker.Lagu();
        lagu.format = "MOD";
        lagu.kanal = kanal;
        lagu.sampel.add(null);
        int[] panjangSampel = new int[32];
        for (int i = 1; i <= 31; i++) {
            int dasar = 20 + (i - 1) * 30;
            MesinTracker.Sampel s = new MesinTracker.Sampel();
            panjangSampel[i] = MesinDekodePcm.be16(b, dasar + 22) * 2;
            int finetune = b[dasar + 24] & 0xF;
            if (finetune > 7) finetune -= 16;
            s.penalaan = Math.pow(2, finetune / 96.0) * (3546895.0 / 428 / 8363.0);
            s.volume = Math.min(64, b[dasar + 25] & 0xFF);
            s.loopMulai = MesinDekodePcm.be16(b, dasar + 26) * 2;
            s.loopPanjang = MesinDekodePcm.be16(b, dasar + 28) * 2;
            s.loop = s.loopPanjang > 2;
            lagu.sampel.add(s);
        }
        int jumlahUrutan = b[950] & 0xFF;
        lagu.urutan = new int[Math.max(0, jumlahUrutan)];
        int polaTerbesar = 0;
        for (int i = 0; i < lagu.urutan.length; i++) {
            lagu.urutan[i] = b[952 + i] & 0xFF;
            polaTerbesar = Math.max(polaTerbesar, lagu.urutan[i]);
        }
        int posPola = 1084;
        int ukuranPola = 64 * kanal * 4;
        for (int p = 0; p <= polaTerbesar; p++) {
            MesinTracker.Sel[][] pola = new MesinTracker.Sel[64][kanal];
            for (int baris = 0; baris < 64; baris++)
                for (int c = 0; c < kanal; c++) {
                    int o = posPola + (baris * kanal + c) * 4;
                    MesinTracker.Sel sel = new MesinTracker.Sel();
                    if (o + 4 <= b.length) {
                        int periode = ((b[o] & 0xF) << 8) | (b[o + 1] & 0xFF);
                        sel.instrumen = (b[o] & 0xF0) | ((b[o + 2] >> 4) & 0xF);
                        sel.nada = nadaDariPeriode(periode);
                        sel.efek = b[o + 2] & 0xF;
                        sel.param = b[o + 3] & 0xFF;
                    }
                    pola[baris][c] = sel;
                }
            lagu.pola.add(pola);
            posPola += ukuranPola;
        }
        int posSampel = posPola;
        for (int i = 1; i <= 31; i++) {
            MesinTracker.Sampel s = lagu.sampel.get(i);
            int len = Math.min(panjangSampel[i],
                    Math.max(0, b.length - posSampel));
            s.data = new float[len];
            for (int j = 0; j < len; j++)
                s.data[j] = b[posSampel + j] / 128f;
            if (s.loopMulai + s.loopPanjang > len)
                s.loopPanjang = Math.max(0, len - s.loopMulai);
            posSampel += panjangSampel[i];
        }
        return lagu;
    }

}
