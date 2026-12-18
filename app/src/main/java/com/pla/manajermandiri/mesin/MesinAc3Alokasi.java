package com.pla.manajermandiri.mesin;

/**
 * Alokasi bit parametrik AC-3 tulisan sendiri menurut langkah
 * A/52: PSD dari eksponen, integrasi band 1/6 oktaf, kurva
 * eksitasi/masking, delta alokasi, lalu penunjuk bap tiap bin.
 */
final class MesinAc3Alokasi {
    private MesinAc3Alokasi() {}

    static final class Parameter {
        int fscod;
        int luruhLambat, luruhCepat, gainLambat, lututDb, lantai;
        int gainCepat, geserSnr;
        int bocorCepat, bocorLambat; // khusus kanal coupling
        int[] deltaOffset = new int[0];
        int[] deltaPanjang = new int[0];
        int[] deltaNilai = new int[0];
        boolean deltaDipakai;
    }

    static int[] hitung(int[] eksponen, int mulai, int akhir,
                        Parameter p) {
        int[] bap = new int[256];
        if (akhir <= mulai) return bap;
        int[] psd = new int[256];
        for (int i = mulai; i < akhir; i++)
            psd[i] = 3072 - (eksponen[i] << 7);
        int[] psdBand = new int[50];
        int bandAwal = MesinAc3Tabel.bandDariBin(mulai);
        int bandAkhir = MesinAc3Tabel.bandDariBin(akhir - 1) + 1;
        int j = mulai;
        for (int k = bandAwal; k < bandAkhir; k++) {
            int binAkhir = Math.min(
                    MesinAc3Tabel.AWAL_BAND[k]
                            + MesinAc3Tabel.UKURAN_BAND[k], akhir);
            // Integrasi PSD dalam band dari bin terendah ke
            // tertinggi, urutan persis A/52; log-add tidak
            // asosiatif, urutan terbalik menggeser ambang bap.
            psdBand[k] = psd[j];
            for (int i = j + 1; i < binAkhir; i++)
                psdBand[k] = tambahLog(psdBand[k], psd[i]);
            j = binAkhir;
        }

        int[] eksitasi = new int[50];
        int mulaiBand = bandAwal;
        if (bandAwal == 0) {
            int rendah = 0;
            rendah = kompensasiRendah(rendah, psdBand[0], psdBand[1], 0);
            eksitasi[0] = psdBand[0] - p.gainCepat - rendah;
            rendah = kompensasiRendah(rendah, psdBand[1], psdBand[2], 1);
            eksitasi[1] = psdBand[1] - p.gainCepat - rendah;
            int bocorCepat = 0, bocorLambat = 0;
            int berikut = 7;
            for (int band = 2; band < 7; band++) {
                if (bandAkhir != 7 || band != 6)
                    rendah = kompensasiRendah(
                            rendah, psdBand[band], psdBand[band + 1], band);
                bocorCepat = psdBand[band] - p.gainCepat;
                bocorLambat = psdBand[band] - p.gainLambat;
                eksitasi[band] = bocorCepat - rendah;
                if ((bandAkhir != 7 || band != 6)
                        && psdBand[band] <= psdBand[band + 1]) {
                    berikut = band + 1;
                    break;
                }
            }
            for (int band = berikut; band < Math.min(bandAkhir, 22); band++) {
                if (bandAkhir != 7 || band != 6)
                    rendah = kompensasiRendah(
                            rendah, psdBand[band], psdBand[band + 1], band);
                bocorCepat = Math.max(bocorCepat - p.luruhCepat,
                        psdBand[band] - p.gainCepat);
                bocorLambat = Math.max(bocorLambat - p.luruhLambat,
                        psdBand[band] - p.gainLambat);
                eksitasi[band] = Math.max(bocorCepat - rendah, bocorLambat);
            }
            mulaiBand = Math.max(22, berikut);
            // Bila putaran 2..6 berhenti awal, band 7..21 sudah
            // diisi putaran kedua; sisa mulai dari 22. Bila tidak
            // berhenti, berikut tetap 7 dan putaran kedua mengisi
            // 7..21, jadi mulaiBand yang benar tetap 22.
            mulaiBand = 22;
            for (int band = mulaiBand; band < bandAkhir; band++) {
                bocorCepat = Math.max(bocorCepat - p.luruhCepat,
                        psdBand[band] - p.gainCepat);
                bocorLambat = Math.max(bocorLambat - p.luruhLambat,
                        psdBand[band] - p.gainLambat);
                eksitasi[band] = Math.max(bocorCepat, bocorLambat);
            }
        } else {
            int bocorCepat = p.bocorCepat;
            int bocorLambat = p.bocorLambat;
            for (int band = mulaiBand; band < bandAkhir; band++) {
                bocorCepat = Math.max(bocorCepat - p.luruhCepat,
                        psdBand[band] - p.gainCepat);
                bocorLambat = Math.max(bocorLambat - p.luruhLambat,
                        psdBand[band] - p.gainLambat);
                eksitasi[band] = Math.max(bocorCepat, bocorLambat);
            }
        }

        int[] mask = new int[50];
        for (int band = bandAwal; band < bandAkhir; band++) {
            int e = eksitasi[band];
            if (psdBand[band] < p.lututDb)
                e += (p.lututDb - psdBand[band]) >> 2;
            mask[band] = Math.max(e, MesinAc3Tabel.AMBANG[p.fscod][band]);
        }
        if (p.deltaDipakai) {
            int band = 0;
            for (int seg = 0; seg < p.deltaOffset.length; seg++) {
                band += p.deltaOffset[seg];
                int nilai = p.deltaNilai[seg];
                int delta = nilai >= 4 ? (nilai - 3) << 7
                        : (nilai - 4) << 7;
                for (int k = 0; k < p.deltaPanjang[seg]; k++) {
                    if (band >= 0 && band < 50) mask[band] += delta;
                    band++;
                }
            }
        }

        int i = mulai;
        for (int band = bandAwal; band < bandAkhir; band++) {
            int binAkhir = Math.min(
                    MesinAc3Tabel.AWAL_BAND[band]
                            + MesinAc3Tabel.UKURAN_BAND[band], akhir);
            int m = mask[band] - p.geserSnr - p.lantai;
            if (m < 0) m = 0;
            m = (m & 0x1FE0) + p.lantai;
            while (i < binAkhir) {
                int alamat = (psd[i] - m) >> 5;
                if (alamat < 0) alamat = 0;
                if (alamat > 63) alamat = 63;
                bap[i++] = MesinAc3Tabel.BAP[alamat];
            }
        }
        return bap;
    }

    private static int tambahLog(int a, int b) {
        int beda = a - b;
        int alamat = Math.min(Math.abs(beda) >> 1, 255);
        int koreksi = alamat < MesinAc3Tabel.TAMBAH_LOG.length
                ? MesinAc3Tabel.TAMBAH_LOG[alamat] : 0;
        return Math.max(a, b) + koreksi;
    }

    private static int kompensasiRendah(int a, int b0, int b1, int band) {
        if (band < 7) {
            if (b0 + 256 == b1) return 384;
            if (b0 > b1) return Math.max(0, a - 64);
            return a;
        }
        if (band < 20) {
            if (b0 + 256 == b1) return 320;
            if (b0 > b1) return Math.max(0, a - 64);
            return a;
        }
        return Math.max(0, a - 128);
    }
}
