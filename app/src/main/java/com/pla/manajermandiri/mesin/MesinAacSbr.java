package com.pla.manajermandiri.mesin;

import java.util.List;

/**
 * Penerapan SBR/PS ke unsur kanal AAC tulisan sendiri:
 * keluaran unsur target diganti laju ganda 2048 sampel.
 */
final class MesinAacSbr {
    private MesinAacSbr() {}

    /**
     * Terapkan SBR (dan PS bila ada) ke unsur targetnya:
     * keluaran kanal unsur diganti 2048 sampel laju ganda.
     * Kegagalan uraian SBR tidak menggagalkan inti LC; nama
     * format menyebut apa adanya lewat adaSbr/sbrDiterapkan.
     */
    static void terapkanSbr(MesinAac.Dekoder dekoder,
                                    List<byte[]> fillSbr,
                                    List<MesinAac.Unsur> targetSbr) {
        if (fillSbr.isEmpty()) return;
        int fsSbr = MesinAacTabel.LAJU[dekoder.indeksLaju] * 2;
        for (int i = 0; i < fillSbr.size(); i++) {
            MesinAac.Unsur target = targetSbr.get(i);
            try {
                MesinSbr.Unsur u = MesinSbr.urai(fillSbr.get(i),
                        target.keluaran.length, fsSbr,
                        dekoder.kepalaSbr);
                dekoder.kepalaSbr = u.kepala;
                if (dekoder.keadaanSbr == null)
                    dekoder.keadaanSbr =
                            new MesinSbrSintesis.Keadaan();
                float[][] hasil = MesinSbrSintesis.proses(
                        dekoder.keadaanSbr, u, target.keluaran);
                if (u.dataPs != null && hasil.length == 2
                        && target.keluaran.length == 1) {
                    dekoder.psDiterapkan = true;
                    dekoder.kanalTerbesar = Math.max(
                            dekoder.kanalTerbesar, 2);
                }
                target.keluaran = hasil;
                target.kanal = new MesinAacKanal.Kanal[hasil.length];
                dekoder.sbrDiterapkan = true;
            } catch (Exception e) {
                // Inti LC tetap dibunyikan; nama format jujur
                // lewat adaSbr/sbrDiterapkan di MesinAac.rakit.
            }
        }
    }

}
