package com.pla.manajermandiri.mesin;

import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Pengurai token Ptg formula XLSB (BIFF12) tulisan sendiri:
 * mengubah aliran token postfix jadi teks formula yang terbaca.
 * Nama terdefinisi dipakai untuk PtgName; fungsi masa depan
 * _xlfn dan fungsi buatan pengguna (id 255) ditampilkan dengan
 * nama aslinya; fungsi/token tak dikenal disebut apa adanya,
 * tidak membuat seluruh formula hilang.
 */
final class MesinDokumenXlsbFormula {
    private MesinDokumenXlsbFormula() {}

    /** Uraikan token Ptg postfix jadi teks formula. */
    static String uraikanPtg(byte[] d, int mulai, int panjang,
                             int barisSel, int kolomSel,
                             List<String> namaTerdefinisi,
                             MesinDokumenXlsbLuar.Konteks luar) {
        Deque<String> tumpuk = new ArrayDeque<>();
        int i = mulai;
        int akhir = mulai + panjang;
        while (i < akhir) {
            int token = d[i++] & 0xFF;
            int dasar = (token & 0x1F) | 0x20;
            boolean kelasNilai = token >= 0x20;
            if (token == 0x01 || token == 0x02) {
                // PtgExp/PtgTbl: rw u32 + col u32 sel induk bersama.
                if (i + 8 > akhir) break;
                String induk = namaSel(MesinDokumenUtil.le32(d, i),
                        MesinDokumenUtil.le32(d, i + 4), barisSel, kolomSel);
                i += 8;
                tumpuk.push(token == 0x01
                        ? "[rumus bersama dari " + induk + "]"
                        : "[tabel data dari " + induk + "]");
                continue;
            }
            if (token < 0x20) {
                i = tokenOperator(d, i, akhir, token, tumpuk);
                if (i < 0) {
                    tumpuk.push("[token Ptg 0x"
                            + Integer.toHexString(token).toUpperCase()
                            + " tidak dikenal]");
                    break;
                }
                continue;
            }
            switch (dasar) {
                case 0x21: { // PtgFunc
                    if (i + 2 > akhir) return null;
                    int id = MesinDokumenUtil.le16(d, i);
                    i += 2;
                    tumpuk.push(panggilFungsi(id, -1, tumpuk));
                    break;
                }
                case 0x22: { // PtgFuncVar
                    if (i + 3 > akhir) return null;
                    int jumlah = d[i] & 0xFF;
                    int id = MesinDokumenUtil.le16(d, i + 1);
                    i += 3;
                    tumpuk.push(panggilFungsi(id, jumlah, tumpuk));
                    break;
                }
                case 0x23: { // PtgName: indeks 1-based nama terdefinisi
                    if (i + 4 > akhir) return null;
                    int indeks = MesinDokumenUtil.le32(d, i);
                    i += 4;
                    tumpuk.push(namaDariIndeks(indeks, namaTerdefinisi));
                    break;
                }
                case 0x24: { // PtgRef
                    if (i + 8 > akhir) return null;
                    tumpuk.push(rujukan(d, i, barisSel, kolomSel));
                    i += 8;
                    break;
                }
                case 0x25: { // PtgArea
                    if (i + 16 > akhir) return null;
                    tumpuk.push(area(d, i, barisSel, kolomSel));
                    i += 16;
                    break;
                }
                case 0x2A: case 0x2B: // PtgRefErr/PtgAreaErr
                    i += dasar == 0x2A ? 8 : 16;
                    tumpuk.push("#REF!");
                    break;
                case 0x2C: { // PtgRefN
                    if (i + 8 > akhir) return null;
                    tumpuk.push(rujukan(d, i, barisSel, kolomSel));
                    i += 8;
                    break;
                }
                case 0x2D: { // PtgAreaN
                    if (i + 16 > akhir) return null;
                    tumpuk.push(area(d, i, barisSel, kolomSel));
                    i += 16;
                    break;
                }
                case 0x39: { // PtgNameX: ixti u16 + indeks nama u32
                    if (i + 6 > akhir) return null;
                    int ixti = MesinDokumenUtil.le16(d, i);
                    int indeks = MesinDokumenUtil.le32(d, i + 2);
                    i += 6;
                    String nama = luar == null ? null
                            : luar.namaLuar(ixti, indeks);
                    tumpuk.push(nama != null ? nama
                            : "[nama luar " + indeks + "]");
                    break;
                }
                case 0x20: // PtgArray: 7 byte cadangan, data di rgcb
                    i += 7;
                    tumpuk.push("[array]");
                    break;
                case 0x26: case 0x27: case 0x28: // PtgMemArea/Err/NoMem
                case 0x2E: case 0x2F: // PtgMemAreaN/MemNoMemN
                    i += 6; // penanda memori, token berikutnya isinya
                    break;
                case 0x29: // PtgMemFunc: panjang u16
                    i += 2;
                    break;
                case 0x3C: case 0x3D: { // PtgRefErr3d/PtgAreaErr3d
                    int ixti = i + 2 <= akhir
                            ? MesinDokumenUtil.le16(d, i) : -1;
                    i += dasar == 0x3C ? 10 : 18;
                    String awalan = luar == null ? null
                            : luar.awalan(ixti);
                    tumpuk.push((awalan == null ? "" : awalan) + "#REF!");
                    break;
                }
                case 0x3E: { // PtgSxName: indeks nama pivot u32
                    if (i + 4 > akhir) return null;
                    int indeks = MesinDokumenUtil.le32(d, i);
                    i += 4;
                    tumpuk.push("[nama pivot " + indeks + "]");
                    break;
                }
                case 0x3A: { // PtgRef3d: ixti u16 + rujukan
                    if (i + 10 > akhir) return null;
                    int ixti = MesinDokumenUtil.le16(d, i);
                    String awalan = luar == null ? null
                            : luar.awalan(ixti);
                    tumpuk.push((awalan == null ? "" : awalan)
                            + rujukan(d, i + 2, barisSel, kolomSel));
                    i += 10;
                    break;
                }
                case 0x3B: { // PtgArea3d: ixti u16 + area
                    if (i + 18 > akhir) return null;
                    int ixti = MesinDokumenUtil.le16(d, i);
                    String awalan = luar == null ? null
                            : luar.awalan(ixti);
                    tumpuk.push((awalan == null ? "" : awalan)
                            + area(d, i + 2, barisSel, kolomSel));
                    i += 18;
                    break;
                }
                default:
                    // Token tak dikenal: sebut apa adanya, formula
                    // yang sudah terurai tidak dibuang.
                    tumpuk.push("[token Ptg 0x"
                            + Integer.toHexString(token).toUpperCase()
                            + " tidak dikenal]");
                    i = akhir;
                    break;
            }
        }
        return tumpuk.isEmpty() ? null : "=" + tumpuk.pop();
    }

    private static String rujukan(byte[] d, int pos, int barisSel,
                                  int kolomSel) {
        return namaSel(MesinDokumenUtil.le32(d, pos),
                MesinDokumenUtil.le32(d, pos + 4), barisSel, kolomSel);
    }

    /** PtgArea: rwFirst, rwLast, colFirst, colLast (masing-masing u32). */
    private static String area(byte[] d, int pos, int barisSel,
                               int kolomSel) {
        int rw1 = MesinDokumenUtil.le32(d, pos);
        int rw2 = MesinDokumenUtil.le32(d, pos + 4);
        int col1 = MesinDokumenUtil.le32(d, pos + 8);
        int col2 = MesinDokumenUtil.le32(d, pos + 12);
        return namaSel(rw1, col1, barisSel, kolomSel) + ":"
                + namaSel(rw2, col2, barisSel, kolomSel);
    }

    private static String namaSel(int baris, int kolomMentah, int barisSel,
                                  int kolomSel) {
        int kolom = kolomMentah & 0x3FFF;
        boolean kolomRelatif = (kolomMentah & 0x4000) != 0;
        boolean barisRelatif = (kolomMentah & 0x8000) != 0;
        if (barisRelatif && baris > 0x7FFFFF) baris -= 0x1000000;
        int barisHasil = barisRelatif ? barisSel + baris : baris;
        int kolomHasil = kolomRelatif && kolom > 0x1FFF
                ? kolomSel + kolom - 0x4000 : kolom;
        return MesinDokumenLembar.namaKolom(Math.max(0, kolomHasil))
                + (Math.max(0, barisHasil) + 1);
    }

    private static int tokenOperator(byte[] d, int i, int akhir, int token,
                                     Deque<String> tumpuk) {
        switch (token) {
            case 0x03: case 0x04: case 0x05: case 0x06: case 0x07:
            case 0x08: case 0x09: case 0x0A: case 0x0B: case 0x0C:
            case 0x0D: case 0x0E: case 0x0F: case 0x10: case 0x11: {
                String[] operator = {"+", "-", "*", "/", "^", "&", "<",
                        "<=", "=", ">=", ">", "<>", " ", ",", ":"};
                String kanan = ambil(tumpuk), kiri = ambil(tumpuk);
                tumpuk.push(kiri + operator[token - 0x03] + kanan);
                return i;
            }
            case 0x12:
                tumpuk.push("+" + ambil(tumpuk));
                return i;
            case 0x13:
                tumpuk.push("-" + ambil(tumpuk));
                return i;
            case 0x14:
                tumpuk.push(ambil(tumpuk) + "%");
                return i;
            case 0x15:
                tumpuk.push("(" + ambil(tumpuk) + ")");
                return i;
            case 0x16:
                tumpuk.push("");
                return i;
            case 0x17: {
                if (i + 2 > akhir) return -1;
                int jumlah = MesinDokumenUtil.le16(d, i);
                i += 2;
                String s = i + jumlah * 2 <= akhir
                        ? new String(d, i, jumlah * 2,
                        StandardCharsets.UTF_16LE) : "";
                i += jumlah * 2;
                tumpuk.push("\"" + s.replace("\"", "\"\"") + "\"");
                return i;
            }
            case 0x19: {
                // PtgAttr: byte jenis + u16 data; jenis SUM membungkus
                // argumen teratas, CHOOSE punya daftar offset tambahan.
                if (i + 3 > akhir) return -1;
                int jenis = d[i] & 0xFF;
                int data = MesinDokumenUtil.le16(d, i + 1);
                i += 3;
                if ((jenis & 0x10) != 0)
                    tumpuk.push("SUM(" + ambil(tumpuk) + ")");
                if ((jenis & 0x04) != 0) i += (data + 1) * 2;
                return i;
            }
            case 0x1C:
                if (i + 1 > akhir) return -1;
                tumpuk.push(MesinDokumenXlsb.namaGalat(d[i] & 0xFF));
                return i + 1;
            case 0x1D:
                if (i + 1 > akhir) return -1;
                tumpuk.push(d[i] != 0 ? "TRUE" : "FALSE");
                return i + 1;
            case 0x1E:
                if (i + 2 > akhir) return -1;
                tumpuk.push(Integer.toString(MesinDokumenUtil.le16(d, i)));
                return i + 2;
            case 0x1F:
                if (i + 8 > akhir) return -1;
                tumpuk.push(MesinDokumenUtil.angka(
                        Double.longBitsToDouble(MesinDokumenXlsb.le64(d, i))));
                return i + 8;
            default:
                return -1;
        }
    }

    private static String ambil(Deque<String> tumpuk) {
        return tumpuk.isEmpty() ? "" : tumpuk.pop();
    }

    private static String namaDariIndeks(int indeks,
                                         List<String> namaTerdefinisi) {
        if (namaTerdefinisi != null && indeks >= 1
                && indeks <= namaTerdefinisi.size()) {
            String nama = namaTerdefinisi.get(indeks - 1);
            return nama.startsWith("_xlfn.") ? nama.substring(6) : nama;
        }
        return "[nama terdefinisi " + indeks + "]";
    }

    private static String panggilFungsi(int id, int jumlahArgumen,
                                        Deque<String> tumpuk) {
        String[] info = FUNGSI.get(id);
        int jumlah = jumlahArgumen >= 0 ? jumlahArgumen
                : info == null ? 1 : Integer.parseInt(info[1]);
        List<String> argumen = new ArrayList<>();
        for (int k = 0; k < jumlah; k++) argumen.add(0, ambil(tumpuk));
        if (id == 255 && !argumen.isEmpty()) {
            // Fungsi buatan pengguna/masa depan: argumen pertama
            // adalah nama fungsi (dari PtgName, _xlfn sudah lepas).
            String nama = argumen.remove(0);
            return nama + "(" + String.join(";", argumen) + ")";
        }
        String nama = info == null
                ? "[fungsi tak dikenal " + id + "]" : info[0];
        return nama + "(" + String.join(";", argumen) + ")";
    }

    /** Nama dan jumlah argumen tetap fungsi Excel umum. */
    private static final Map<Integer, String[]> FUNGSI = new HashMap<>();
    static {
        Object[][] daftar = {
                {0, "COUNT", 1}, {1, "IF", 3}, {2, "ISNA", 1},
                {3, "ISERROR", 1}, {4, "SUM", 1}, {5, "AVERAGE", 1},
                {6, "MIN", 1}, {7, "MAX", 1}, {8, "ROW", 1},
                {9, "COLUMN", 1}, {10, "NA", 0}, {11, "NPV", 2},
                {12, "STDEV", 1}, {13, "DOLLAR", 2}, {14, "FIXED", 3},
                {15, "SIN", 1}, {16, "COS", 1}, {17, "TAN", 1},
                {18, "ATAN", 1}, {19, "PI", 0}, {20, "SQRT", 1},
                {21, "EXP", 1}, {22, "LN", 1}, {23, "LOG10", 1},
                {24, "ABS", 1}, {25, "INT", 1}, {26, "SIGN", 1},
                {27, "ROUND", 2}, {28, "LOOKUP", 3}, {29, "INDEX", 3},
                {30, "REPT", 2}, {31, "MID", 3}, {32, "LEN", 1},
                {33, "VALUE", 1}, {34, "TRUE", 0}, {35, "FALSE", 0},
                {36, "AND", 1}, {37, "OR", 1}, {38, "NOT", 1},
                {39, "MOD", 2}, {46, "VAR", 1}, {48, "TEXT", 2},
                {56, "PV", 5}, {57, "FV", 5}, {58, "NPER", 5},
                {59, "PMT", 5}, {60, "RATE", 6}, {63, "RAND", 0},
                {64, "MATCH", 3}, {65, "DATE", 3}, {66, "TIME", 3},
                {67, "DAY", 1}, {68, "MONTH", 1}, {69, "YEAR", 1},
                {70, "WEEKDAY", 2}, {71, "HOUR", 1}, {72, "MINUTE", 1},
                {73, "SECOND", 1}, {74, "NOW", 0}, {75, "AREAS", 1},
                {76, "ROWS", 1}, {77, "COLUMNS", 1}, {78, "OFFSET", 5},
                {82, "SEARCH", 3}, {83, "TRANSPOSE", 1}, {85, "TYPE", 1},
                {100, "ISREF", 1}, {105, "ISNUMBER", 1},
                {106, "ISTEXT", 1}, {107, "ISLOGICAL", 1},
                {108, "ISERR", 1}, {109, "ISBLANK", 1},
                {111, "T", 1}, {112, "N", 1}, {113, "FOPEN", 1},
                {114, "FCLOSE", 1}, {115, "LEFT", 2}, {116, "RIGHT", 2},
                {117, "EXACT", 2}, {118, "TRIM", 1}, {119, "REPLACE", 4},
                {120, "SUBSTITUTE", 4}, {121, "CODE", 1}, {122, "CHAR", 1},
                {123, "LOWER", 1}, {124, "UPPER", 1}, {125, "PROPER", 1},
                {126, "LEFTB", 2}, {127, "RIGHTB", 2}, {128, "MIDB", 3},
                {129, "LENB", 1}, {130, "ROUNDUP", 2},
                {131, "ROUNDDOWN", 2}, {132, "ASC", 1}, {133, "DBCS", 1},
                {134, "RANK", 3}, {135, "ADDRESS", 5}, {136, "DAYS360", 3},
                {137, "TODAY", 0}, {138, "VDB", 7}, {139, "MEDIAN", 1},
                {140, "SUMPRODUCT", 1}, {141, "SINH", 1}, {142, "COSH", 1},
                {143, "TANH", 1}, {144, "ASIN", 1}, {145, "ACOS", 1},
                {146, "ATAN2", 2}, {147, "HLOOKUP", 4},
                {148, "VLOOKUP", 4}, {149, "LOG", 2},
                {151, "ISNONTEXT", 1}, {152, "STDEVP", 1},
                {153, "VARP", 1}, {154, "TRUNC", 2}, {155, "ISLOGICAL", 1},
                {156, "DCOUNTA", 3}, {157, "DELETE", 1},
                {162, "CLEAN", 1}, {163, "MDETERM", 1},
                {164, "MINVERSE", 1}, {165, "MMULT", 2},
                {166, "IPMT", 6}, {167, "PPMT", 6}, {168, "COUNTA", 1},
                {169, "PRODUCT", 1}, {170, "FACT", 1}, {171, "DPRODUCT", 3},
                {172, "ISNONTEXT", 1}, {173, "STDEVPA", 1},
                {174, "VARPA", 1}, {175, "STDEVA", 1}, {176, "VARA", 1},
                {177, "BAHTTEXT", 1}, {178, "THAIDAYOFWEEK", 1},
                {182, "SUMIF", 3}, {183, "COUNTIF", 2},
                {184, "COUNTBLANK", 1}, {185, "ISPMT", 4},
                {186, "DATEDIF", 3}, {187, "DATEVALUE", 1},
                {188, "TIMEVALUE", 1}, {189, "SLN", 3}, {190, "SYD", 4},
                {191, "DDB", 5}, {192, "GETPIVOTDATA", 2},
                {193, "TEXT", 2}, {195, "HYPERLINK", 2},
                {196, "PHONETIC", 1}, {197, "AVERAGEA", 1},
                {198, "MAXA", 1}, {199, "MINA", 1}, {200, "STDEVPA", 1},
                {204, "SUMIFS", 3}, {205, "COUNTIFS", 2},
                {206, "AVERAGEIF", 3}, {207, "AVERAGEIFS", 3},
        };
        for (Object[] f : daftar)
            FUNGSI.put((Integer) f[0],
                    new String[]{(String) f[1], String.valueOf(f[2])});
    }
}
