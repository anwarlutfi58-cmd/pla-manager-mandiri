package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.pla.manajermandiri.mesin.MesinProyek;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * PLA GitHub persis pla-Manager lama: keadaan belum login dan sudah
 * login saling menggantikan (tidak tampil bersama), 13 menu, tombol
 * Kembali di akhir guliran, semua hasil berupa dialog (bukan panel di
 * bawah daftar, hasil tidak menumpuk). Token hanya disimpan terenkripsi
 * sesudah terbukti sah ke /user. Tanpa bunyi tambahan.
 */
/** Berkas ini hanya nama publik PembuatActivity; isi terpisah per bagian:
 * PembuatDasar, PembuatMasuk, PembuatMenu, PembuatRilis, PembuatBuatRepo, PembuatBangun.
 * Perbaikan satu bagian cukup membuka berkas bagiannya saja. */
public class PembuatActivity extends PembuatBangun {
}
