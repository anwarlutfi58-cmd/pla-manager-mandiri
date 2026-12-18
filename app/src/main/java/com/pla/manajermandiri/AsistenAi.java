package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.pla.manajermandiri.mesin.MesinProyek;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Asisten AI persis lama (AiHelper + menu Builder/RepoDetail):
 * token GitHub pengguna sendiri ke GitHub Models, tanpa kunci API
 * terpisah. Menu umum 5 butir, menu proyek 10 butir termasuk
 * pemecah error build, penulis rilis, pemeriksa kode, pemberi
 * nama & ikon, dan penerjemah strings — semuanya benar-benar
 * membaca/menulis repo lewat GitHubApi. Perintah langsung tanpa
 * riwayat (stateless); obrolan umum dan proyek riwayatnya
 * terpisah. Jawaban dialog tanpa nada selesai.
 *
 * Cara panggil dari layar lain:
 *   AsistenAi.tampilkanUmum(this, GitHubApi.token(this));
 *   AsistenAi.tampilkanProyek(this, GitHubApi.token(this), owner, repo);
 * atau dengan kode suara layar pemanggil:
 *   AsistenAi.tampilkanUmum(this, 77);
 *   AsistenAi.tampilkanProyek(this, owner, repo, 78);
 * dan di onActivityResult:
 *   AsistenAi.hasilSuara(this, requestCode, resultCode, data, 77);
 * Parameter token hanya gerbang masuk; permintaan memakai token
 * tersimpan GitHubApi (belum ada varian token eksplisit di sana).
 */
/** Berkas ini hanya nama publik AsistenAi; isi terpisah per bagian:
 * AsistenAiDasar, AsistenAiPintuMasuk, AsistenAiIntiPerintah, AsistenAiObrolanModel, AsistenAiRepoPembuat, AsistenAiPembuatProyek, AsistenAiPemecahError, AsistenAiRilisKode, AsistenAiNamaIkon, AsistenAiTerjemahGalat.
 * Perbaikan satu bagian cukup membuka berkas bagiannya saja. */
public class AsistenAi extends AsistenAiTerjemahGalat {
    private AsistenAi() {}
}
