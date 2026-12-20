package com.pla.manajermandiri;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.widget.Button;

import java.util.HashMap;
import java.util.Map;

/**
 * Ikon menu Beranda digambar sendiri dari nol (Canvas/Bitmap),
 * nol pustaka dan nol berkas gambar orang lain. Bentuk, warna dan
 * ukuran mengikuti pla-Manager lama (activity_main.xml lama):
 * ikon kategori/fitur 40dp di atas label 12sp, ikon penyimpanan
 * 48dp, ikon Segarkan 40dp; warna tint tiap menu sama persis
 * dengan tint lama. Ikon hanya hiasan visual: label TalkBack
 * tetap nama menunya (contentDescription tombol tidak diubah
 * di sini), persis lama yang ikonnya importantForAccessibility=no.
 */
public final class IkonGambar {
    private IkonGambar() {}

    private static final Map<String, Drawable> SIMPANAN = new HashMap<>();

    /**
     * Pasang ikon di atas teks tombol kartu Beranda. Label boleh
     * membawa angka di belakang koma ("Gambar, 0 MB (0)"); nama
     * menu diambil dari bagian sebelum koma pertama.
     */
    public static void pasangKartu(Context c, Button b, String label) {
        String nama = label;
        int koma = label.indexOf(',');
        if (koma > 0) nama = label.substring(0, koma);
        int ukuranDp = (nama.equals("Memori Internal") || nama.equals("Kartu SD"))
                ? 48 : 40;
        Drawable ikon = untuk(c, nama, ukuranDp);
        if (ikon == null) return;
        b.setCompoundDrawables(null, ikon, null, null);
        // Jarak ikon ke label persis lama: marginTop label 4dp.
        b.setCompoundDrawablePadding(Ui.dp(c, 4));
    }

    /** Pasang ikon Segarkan (tombol ikon 40dp persis lama, tanpa teks). */
    public static void pasangSegarkan(Context c, Button b) {
        Drawable ikon = untuk(c, "Segarkan", 24);
        if (ikon != null) b.setCompoundDrawables(ikon, null, null, null);
    }

    /** Drawable ikon satu menu, atau null bila menu tidak dikenal. */
    public static Drawable untuk(Context c, String nama, int ukuranDp) {
        int warna = warnaMenu(nama);
        if (warna == 0) return null;
        String kunci = nama + "@" + ukuranDp + "@"
                + c.getResources().getDisplayMetrics().densityDpi;
        Drawable ada = SIMPANAN.get(kunci);
        if (ada != null) return ada;
        int px = Math.max(1, Ui.dp(c, ukuranDp));
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas kanvas = new Canvas(bmp);
        kanvas.scale(px / 100f, px / 100f);
        Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
        cat.setColor(warna);
        cat.setStrokeCap(Paint.Cap.ROUND);
        cat.setStrokeJoin(Paint.Join.ROUND);
        gambar(kanvas, cat, nama);
        BitmapDrawable d = new BitmapDrawable(c.getResources(), bmp);
        d.setBounds(0, 0, px, px);
        SIMPANAN.put(kunci, d);
        return d;
    }

    /** Warna tint persis activity_main.xml lama; 0 = menu tak dikenal. */
    static int warnaMenu(String nama) {
        switch (nama) {
            case "Memori Internal": return 0xFF4CAF50;
            case "Kartu SD": return 0xFF2196F3;
            case "Gambar": return 0xFF9C27B0;
            case "Audio": return 0xFF4CAF50;
            case "Video": return 0xFFF44336;
            case "Dokumen": return 0xFFFF9800;
            case "Download": return 0xFF00BCD4;
            case "Aplikasi": return 0xFF4CAF50;
            case "PLA Proyek": return 0xFF2196F3;
            case "PLA Favorit": return 0xFFFFC107;
            case "PLA Sampah": return 0xFFF44336;
            case "PLA Pengaturan": return 0xFF607D8B;
            case "PLA Cloud": return 0xFF03A9F4;
            case "PLA Buat APK": return 0xFF333333;
            case "PLA Edit Foto": return 0xFF9C27B0;
            case "PLA Edit Audio": return 0xFF4CAF50;
            // Pengubah Suara tidak ada di layout lama; warna teal
            // sekeluarga Pemisah Suara.
            case "PLA Pengubah Suara": return 0xFF009688;
            case "PLA Edit Video": return 0xFFF44336;
            case "PLA TXT ke PDF": return 0xFFFF9800;
            case "PLA Equalizer": return 0xFFE91E63;
            case "PLA Pemisah Suara": return 0xFF009688;
            case "Segarkan": return 0xFF333333;
            default: return 0;
        }
    }

    // Semua gambar di kotak 100x100, digambar dari bentuk dasar.
    private static void gambar(Canvas k, Paint p, String nama) {
        switch (nama) {
            case "Memori Internal": { // keping penyimpanan
                isi(p); kotak(k, p, 22, 22, 56, 56, 8);
                lubang(k, p, 38, 38, 24, 24);
                garis(p, 7);
                for (int i = 0; i < 4; i++) {
                    float t = 32 + i * 12;
                    k.drawLine(t, 8, t, 22, p);
                    k.drawLine(t, 78, t, 92, p);
                    k.drawLine(8, t, 22, t, p);
                    k.drawLine(78, t, 92, t, p);
                }
                break;
            }
            case "Kartu SD": { // kartu memori, sudut terpotong
                isi(p);
                Path jalur = new Path();
                jalur.moveTo(28, 8); jalur.lineTo(58, 8); jalur.lineTo(76, 26);
                jalur.lineTo(76, 92); jalur.lineTo(28, 92); jalur.close();
                k.drawPath(jalur, p);
                lubang(k, p, 36, 16, 7, 22);
                lubang(k, p, 48, 16, 7, 22);
                lubang(k, p, 60, 16, 7, 14);
                break;
            }
            case "Gambar": { // bingkai, matahari, gunung
                garis(p, 8); kotakGaris(k, p, 12, 18, 76, 64, 6);
                isi(p); k.drawCircle(32, 36, 7, p);
                Path gunung = new Path();
                gunung.moveTo(16, 78); gunung.lineTo(40, 48);
                gunung.lineTo(56, 66); gunung.lineTo(68, 54);
                gunung.lineTo(84, 78); gunung.close();
                k.drawPath(gunung, p);
                break;
            }
            case "Audio": // nada musik
            case "PLA Edit Audio":
                nadaMusik(k, p);
                break;
            case "Video": // layar + segitiga putar
            case "PLA Edit Video": {
                garis(p, 8); kotakGaris(k, p, 10, 20, 80, 60, 8);
                isi(p);
                Path segitiga = new Path();
                segitiga.moveTo(42, 34); segitiga.lineTo(42, 66);
                segitiga.lineTo(68, 50); segitiga.close();
                k.drawPath(segitiga, p);
                break;
            }
            case "Dokumen":
            case "PLA TXT ke PDF": { // lembar kertas berlipat + baris teks
                garis(p, 8);
                Path kertas = new Path();
                kertas.moveTo(26, 10); kertas.lineTo(56, 10);
                kertas.lineTo(76, 30); kertas.lineTo(76, 90);
                kertas.lineTo(26, 90); kertas.close();
                k.drawPath(kertas, p);
                k.drawLine(56, 10, 56, 30, p);
                k.drawLine(56, 30, 76, 30, p);
                garis(p, 7);
                k.drawLine(36, 48, 66, 48, p);
                k.drawLine(36, 62, 66, 62, p);
                k.drawLine(36, 76, 56, 76, p);
                break;
            }
            case "Download": { // panah turun ke nampan
                garis(p, 10);
                k.drawLine(50, 12, 50, 58, p);
                Path panah = new Path();
                panah.moveTo(30, 42); panah.lineTo(50, 64); panah.lineTo(70, 42);
                k.drawPath(panah, p);
                k.drawLine(16, 76, 16, 88, p);
                k.drawLine(16, 88, 84, 88, p);
                k.drawLine(84, 88, 84, 76, p);
                break;
            }
            case "Aplikasi": { // empat kotak aplikasi
                isi(p);
                kotak(k, p, 14, 14, 32, 32, 7);
                kotak(k, p, 54, 14, 32, 32, 7);
                kotak(k, p, 14, 54, 32, 32, 7);
                kotak(k, p, 54, 54, 32, 32, 7);
                break;
            }
            case "PLA Proyek": { // map/folder proyek
                isi(p);
                Path map = new Path();
                map.moveTo(10, 26); map.lineTo(38, 26); map.lineTo(48, 38);
                map.lineTo(90, 38); map.lineTo(90, 82); map.lineTo(10, 82);
                map.close();
                k.drawPath(map, p);
                break;
            }
            case "PLA Favorit": { // bintang
                isi(p);
                Path bintang = new Path();
                for (int i = 0; i < 10; i++) {
                    double sudut = -Math.PI / 2 + i * Math.PI / 5;
                    double jari = (i % 2 == 0) ? 42 : 17;
                    float x = (float) (50 + jari * Math.cos(sudut));
                    float y = (float) (52 + jari * Math.sin(sudut));
                    if (i == 0) bintang.moveTo(x, y); else bintang.lineTo(x, y);
                }
                bintang.close();
                k.drawPath(bintang, p);
                break;
            }
            case "PLA Sampah": { // tempat sampah
                garis(p, 8);
                k.drawLine(18, 26, 82, 26, p);
                k.drawLine(40, 26, 40, 16, p);
                k.drawLine(40, 16, 60, 16, p);
                k.drawLine(60, 16, 60, 26, p);
                Path badan = new Path();
                badan.moveTo(26, 34); badan.lineTo(74, 34);
                badan.lineTo(69, 88); badan.lineTo(31, 88); badan.close();
                k.drawPath(badan, p);
                k.drawLine(42, 46, 44, 76, p);
                k.drawLine(58, 46, 56, 76, p);
                break;
            }
            case "PLA Pengaturan": { // roda gigi: lingkaran + jari-jari
                garis(p, 11);
                for (int i = 0; i < 8; i++) {
                    double sudut = i * Math.PI / 4;
                    k.drawLine((float) (50 + 26 * Math.cos(sudut)),
                            (float) (50 + 26 * Math.sin(sudut)),
                            (float) (50 + 40 * Math.cos(sudut)),
                            (float) (50 + 40 * Math.sin(sudut)), p);
                }
                isi(p); k.drawCircle(50, 50, 24, p);
                lubangLingkaran(k, p, 50, 50, 10);
                break;
            }
            case "PLA Cloud": { // awan
                isi(p);
                k.drawCircle(34, 62, 18, p);
                k.drawCircle(54, 48, 24, p);
                k.drawCircle(72, 64, 15, p);
                kotak(k, p, 22, 58, 62, 22, 10);
                break;
            }
            case "PLA Buat APK": { // kurung kode </> + titik
                garis(p, 10);
                Path kiri = new Path();
                kiri.moveTo(38, 28); kiri.lineTo(18, 50); kiri.lineTo(38, 72);
                k.drawPath(kiri, p);
                Path kanan = new Path();
                kanan.moveTo(62, 28); kanan.lineTo(82, 50); kanan.lineTo(62, 72);
                k.drawPath(kanan, p);
                k.drawLine(56, 22, 44, 78, p);
                break;
            }
            case "PLA Edit Foto": { // sudut potong (crop)
                garis(p, 9);
                Path a = new Path();
                a.moveTo(28, 10); a.lineTo(28, 72); a.lineTo(90, 72);
                k.drawPath(a, p);
                Path b = new Path();
                b.moveTo(72, 90); b.lineTo(72, 28); b.lineTo(10, 28);
                k.drawPath(b, p);
                break;
            }
            case "PLA Pengubah Suara": { // gelombang suara berubah nada
                garis(p, 9);
                int[] tinggi = {18, 34, 52, 70, 52, 34, 18};
                for (int i = 0; i < tinggi.length; i++) {
                    float x = 14 + i * 12;
                    k.drawLine(x, 50 - tinggi[i] / 2f, x, 50 + tinggi[i] / 2f, p);
                }
                break;
            }
            case "PLA Equalizer": { // tiga penggeser vertikal
                garis(p, 7);
                float[] x = {26, 50, 74};
                float[] kenop = {34, 62, 44};
                isi(p);
                for (int i = 0; i < 3; i++) {
                    garis(p, 7);
                    k.drawLine(x[i], 14, x[i], 86, p);
                    isi(p);
                    k.drawCircle(x[i], kenop[i], 10, p);
                }
                break;
            }
            case "PLA Pemisah Suara": { // satu masuk, bercabang dua keluar
                garis(p, 9);
                k.drawLine(14, 50, 44, 50, p);
                Path cabang = new Path();
                cabang.moveTo(44, 50); cabang.lineTo(72, 26);
                cabang.moveTo(44, 50); cabang.lineTo(72, 74);
                k.drawPath(cabang, p);
                isi(p);
                k.drawCircle(82, 24, 9, p);
                k.drawCircle(82, 76, 9, p);
                k.drawCircle(14, 50, 8, p);
                break;
            }
            case "Segarkan": { // panah melingkar
                garis(p, 10);
                RectF busur = new RectF(18, 18, 82, 82);
                k.drawArc(busur, -60, 290, false, p);
                isi(p);
                Path kepala = new Path();
                kepala.moveTo(82, 8); kepala.lineTo(88, 34); kepala.lineTo(62, 30);
                kepala.close();
                k.drawPath(kepala, p);
                break;
            }
            default:
                break;
        }
    }

    private static void nadaMusik(Canvas k, Paint p) {
        isi(p);
        k.drawCircle(34, 74, 13, p);
        k.drawCircle(72, 66, 13, p);
        garis(p, 8);
        k.drawLine(46, 74, 46, 24, p);
        k.drawLine(84, 66, 84, 16, p);
        isi(p);
        Path bendera = new Path();
        bendera.moveTo(42, 16); bendera.lineTo(88, 8);
        bendera.lineTo(88, 26); bendera.lineTo(42, 34);
        bendera.close();
        k.drawPath(bendera, p);
    }

    private static void isi(Paint p) { p.setStyle(Paint.Style.FILL); }

    private static void garis(Paint p, float tebal) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(tebal);
    }

    private static void kotak(Canvas k, Paint p, float x, float y,
                              float lebar, float tinggi, float sudut) {
        k.drawRoundRect(new RectF(x, y, x + lebar, y + tinggi), sudut, sudut, p);
    }

    private static void kotakGaris(Canvas k, Paint p, float x, float y,
                                   float lebar, float tinggi, float sudut) {
        k.drawRoundRect(new RectF(x, y, x + lebar, y + tinggi), sudut, sudut, p);
    }

    /** Lubang tembus (dihapus dari gambar) untuk keping/kartu/gigi. */
    private static void lubang(Canvas k, Paint p, float x, float y,
                               float lebar, float tinggi) {
        Paint hapus = new Paint(Paint.ANTI_ALIAS_FLAG);
        hapus.setXfermode(new android.graphics.PorterDuffXfermode(
                android.graphics.PorterDuff.Mode.CLEAR));
        k.drawRect(x, y, x + lebar, y + tinggi, hapus);
    }

    private static void lubangLingkaran(Canvas k, Paint p,
                                        float x, float y, float jari) {
        Paint hapus = new Paint(Paint.ANTI_ALIAS_FLAG);
        hapus.setXfermode(new android.graphics.PorterDuffXfermode(
                android.graphics.PorterDuff.Mode.CLEAR));
        k.drawCircle(x, y, jari, hapus);
    }
}
