package com.pla.manajermandiri.mesin;

import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Tabel rumus Pages/Numbers tulisan sendiri: DataStore
 * field 6 menunjuk TableDataList rumus; tiap entri kunci
 * ke FormulaArchive TSCE (ASTNodeArrayArchive). AST
 * dirender postfix/prefix jadi teks rumus. Indeks fungsi
 * dari registri TSCE Numbers yang terverifikasi disebut
 * namanya (indeks 1..391, mis. 168 SUM dan 296
 * FIND.CASEINSENSITIVE); indeks di luar registri tetap
 * disebut nomornya (FUNGSI<n>) agar tidak mengarang. Fungsi tak dikenal memakai namanya
 * sendiri, rujukan sel jadi nama A1.
 */
final class MesinDokumenPagesRumus extends MesinDokumenPagesProtobuf {
    private MesinDokumenPagesRumus() {}

    // ===== TableDataList rumus (FormulaArchive AST TSCE) =====

    /** Peta kunci rumus ke teks rumus dari DataStore field 6. */
    static Map<Integer, String> tabelRumus(
            Map<Integer, List<Bidang>> dataStore,
            Map<Long, Objek> objek) {
        Map<Integer, String> hasil = new HashMap<>();
        Objek daftar = objekRujukan(dataStore, 6, objek);
        if (daftar == null) return hasil;
        for (Bidang entri : daftar(daftar.bidang, 3)) {
            if (entri.byteIsi == null) continue;
            Map<Integer, List<Bidang>> e = uraiBidang(entri.byteIsi, 0,
                    entri.byteIsi.length);
            byte[] formula = byteBidang(e, 5);
            if (formula == null) continue;
            String teks = teksRumus(formula);
            if (teks != null)
                hasil.put((int) varintBidang(e, 1, -1), teks);
        }
        return hasil;
    }

    /** FormulaArchive: field 1 ASTNodeArrayArchive (nodes field 1). */
    static String teksRumus(byte[] formula) {
        Map<Integer, List<Bidang>> f = uraiBidang(formula, 0,
                formula.length);
        byte[] larik = byteBidang(f, 1);
        if (larik == null) return null;
        Map<Integer, List<Bidang>> a = uraiBidang(larik, 0,
                larik.length);
        List<Map<Integer, List<Bidang>>> simpul = new ArrayList<>();
        for (Bidang n : daftar(a, 1)) {
            if (n.byteIsi == null) continue;
            simpul.add(uraiBidang(n.byteIsi, 0, n.byteIsi.length));
        }
        String hasil = renderAst(simpul, false);
        if (hasil == null) hasil = renderAst(simpul, true);
        return hasil == null ? null : "=" + hasil;
    }

    /** Render AST postfix (atau prefix bila dibalik) jadi teks. */
    private static String renderAst(
            List<Map<Integer, List<Bidang>>> simpul, boolean balik) {
        List<String> tumpuk = new ArrayList<>();
        int n = simpul.size();
        for (int i = 0; i < n; i++) {
            Map<Integer, List<Bidang>> node =
                    simpul.get(balik ? n - 1 - i : i);
            int jenis = (int) varintBidang(node, 1, 0);
            String[] operator = {"", "+", "-", "*", "/", "^", "&",
                    ">", ">=", "<", "<=", "=", "<>"};
            if (jenis >= 1 && jenis <= 12 || jenis == 29) {
                if (tumpuk.size() < 2) return null;
                String kanan = tumpuk.remove(tumpuk.size() - 1);
                String kiri = tumpuk.remove(tumpuk.size() - 1);
                if (balik) { String t = kiri; kiri = kanan; kanan = t; }
                tumpuk.add("(" + kiri
                        + (jenis == 29 ? ":" : operator[jenis])
                        + kanan + ")");
            } else if (jenis >= 13 && jenis <= 15) {
                if (tumpuk.isEmpty()) return null;
                String v = tumpuk.remove(tumpuk.size() - 1);
                tumpuk.add(jenis == 13 ? "(-" + v + ")"
                        : jenis == 14 ? "(+" + v + ")" : "(" + v + "%)");
            } else if (jenis == 16 || jenis == 31 || jenis == 25) {
                int arg = (int) varintBidang(node,
                        jenis == 16 ? 3 : jenis == 31 ? 18 : 13, 0);
                if (arg < 0 || tumpuk.size() < arg) return null;
                List<String> args = new ArrayList<>();
                for (int k = 0; k < arg; k++)
                    args.add(tumpuk.remove(tumpuk.size() - 1));
                Collections.reverse(args);
                String nama = jenis == 31 ? teksBidang(node, 17)
                        : jenis == 16 ? namaFungsi(
                                varintBidang(node, 2, -1)) : "";
                tumpuk.add(nama == null ? "FUNGSI" : nama);
                tumpuk.set(tumpuk.size() - 1, tumpuk.get(
                        tumpuk.size() - 1) + "("
                        + String.join("; ", args) + ")");
            } else if (jenis == 17) {
                List<Bidang> d = daftar(node, 4);
                tumpuk.add(d.isEmpty() ? "0" : angkaGanda(
                        Double.longBitsToDouble(d.get(0).tetap64)));
            } else if (jenis == 18) {
                tumpuk.add(varintBidang(node, 5, 0) != 0
                        ? "TRUE" : "FALSE");
            } else if (jenis == 19) {
                String teks = teksBidang(node, 6);
                tumpuk.add("\"" + (teks == null ? "" : teks) + "\"");
            } else if (jenis == 22) {
                tumpuk.add("");
            } else if (jenis == 27 || jenis == 28) {
                byte[] ref = byteBidang(node, jenis == 27 ? 15 : 16);
                Map<Integer, List<Bidang>> r = ref == null ? null
                        : uraiBidang(ref, 0, ref.length);
                tumpuk.add("[rujukan sel baris "
                        + varintBidang(r, 1, -1) + " kolom "
                        + varintBidang(r, 2, -1) + "]");
            } else if (jenis == 36) {
                tumpuk.add(namaSel(node));
            } else if (jenis == 30) {
                tumpuk.add("#REF!");
            } else if (jenis == 32 || jenis == 33
                    || jenis == 34 || jenis == 35) {
                // Spasi/thunk tidak mengubah arti rumus.
            } else {
                return null;
            }
        }
        return tumpuk.size() == 1 ? tumpuk.get(0) : null;
    }

    // Nama fungsi TSCE indeks 1..391 dari registri yang
    // terverifikasi (functionmap numbers-parser, dihasilkan
    // dari registri TSCE Numbers; lisensi MIT). Tanda "-"
    // berarti indeks itu tidak ada di registri, jadi tetap
    // dirender FUNGSI<n>. Urutan: indeks 1 dulu.
    private static final String[] NAMA_FUNGSI = (
            "ABS ACCRINT ACCRINTM ACOS ACOSH ADDRESS AND AREAS ASIN ASINH ATAN " +
            "ATAN2 ATANH AVEDEV AVERAGE AVERAGEA CEILING CHAR CHOOSE CLEAN CODE " +
            "COLUMN COLUMNS COMBIN CONCATENATE CONFIDENCE CORREL COS COSH COUNT " +
            "COUNTA COUNTBLANK COUNTIF COUPDAYBS COUPDAYS COUPDAYSNC COUPNUM " +
            "COVAR DATE DATEDIF DAY DB DDB DEGREES DISC DOLLAR EDATE EVEN EXACT " +
            "EXP FACT FALSE FIND FIXED FLOOR FORECAST FV GCD HLOOKUP HOUR " +
            "HYPERLINK IF INDEX INDIRECT INT INTERCEPT IPMT IRR ISBLANK ISERROR " +
            "ISEVEN ISODD ISPMT LARGE LCM LEFT LEN LN LOG LOG10 LOOKUP LOWER " +
            "MATCH MAX MAXA MEDIAN MID MIN MINA MINUTE MIRR MOD MODE MONTH MROUND " +
            "NOT NOW NPER NPV ODD OFFSET OR PERCENTILE PI PMT POISSON POWER PPMT " +
            "PRICE PRICEDISC PRICEMAT PROB PRODUCT PROPER PV QUOTIENT RADIANS " +
            "RAND RANDBETWEEN RANK RATE REPLACE REPT RIGHT ROMAN ROUND ROUNDDOWN " +
            "ROUNDUP ROW ROWS SEARCH SECOND SIGN SIN SINH SLN SLOPE SMALL SQRT " +
            "STDEV STDEVA STDEVP STDEVPA SUBSTITUTE SUMIF SUMPRODUCT SUMSQ SYD T " +
            "TAN TANH TIME TIMEVALUE TODAY TRIM TRUE TRUNC UPPER VALUE VAR VARA " +
            "VARP VARPA VDB VLOOKUP WEEKDAY YEAR SUM - - - - - - - - - - - - - - " +
            "- - EFFECT NOMINAL NORMDIST NORMSDIST NORMINV NORMSINV YIELD " +
            "YIELDDISC YIELDMAT BONDDURATION BONDMDURATION ERF ERFC STANDARDIZE " +
            "INTRATE RECEIVED CUMIPMT CUMPRINC EOMONTH WORKDAY MONTHNAME WEEKNUM " +
            "DUR2HOURS DUR2MINUTES DUR2SECONDS DUR2DAYS DUR2WEEKS DURATION " +
            "EXPONDIST YEARFRAC ZTEST SUMX2MY2 SUMX2PY2 SUMXMY2 SQRTPI TRANSPOSE " +
            "DEVSQ FREQUENCY DELTA FACTDOUBLE GESTEP PERCENTRANK GAMMALN " +
            "DATEVALUE GAMMADIST GAMMAINV SUMIFS AVERAGEIFS COUNTIFS AVERAGEIF " +
            "IFERROR DAYNAME BESSELJ BESSELY LOGNORMDIST LOGINV TDIST BINOMDIST " +
            "NEGBINOMDIST FDIST PERMUT CHIDIST CHITEST TTEST QUARTILE MULTINOMIAL " +
            "CRITBINOM BASETONUM NUMTOBASE TINV CONVERT CHIINV FINV BETADIST " +
            "BETAINV NETWORKDAYS DAYS360 HARMEAN GEOMEAN DEC2HEX DEC2BIN DEC2OCT " +
            "BIN2HEX BIN2DEC BIN2OCT OCT2BIN OCT2DEC OCT2HEX HEX2BIN HEX2DEC " +
            "HEX2OCT LINEST DUR2MILLISECONDS STRIPDURATION - INTERSECT.RANGES - - " +
            "- - UNION.RANGES SERIESSUM POLYNOMIAL WEIBULL CONFIDENCE.T " +
            "COVARIANCE.S MODE.MULT PERCENTILE.EXC PERCENTRANK.EXC QUARTILE.EXC " +
            "RANK.AVG FIND.CASEINSENSITIVE PLAINTEXT STOCK STOCKH CURRENCY " +
            "CURRENCYH CURRENCYCONVERT CURRENCYCODE ISNUMBER ISTEXT ISDATE - - " +
            "MAXIFS MINIFS XIRR XNPV IFS XLOOKUP XMATCH SUBTOTAL COUNTMATCHES " +
            "TEXTBEFORE TEXTBETWEEN TEXTAFTER REGEX REFERENCE.NAME FORMULATEXT " +
            "REGEX.EXTRACT GETPIVOTDATA - - TEXTJOIN CONCAT BITAND BITOR BITXOR " +
            "BITLSHIFT BITRSHIFT ISOWEEKNUM SWITCH - SEQUENCE - - ARRAYTOTEXT " +
            "FILTER SORT SORTBY UNIQUE RANDARRAY TEXTSPLIT TOCOL TOROW TAKE DROP " +
            "EXPAND CHOOSEROWS CHOOSECOLS HSTACK VSTACK WRAPCOLS WRAPROWS MDETERM " +
            "MINVERSE MMULT MUNIT LET LAMBDA MAKEARRAY MAP REDUCE SCAN BYROW " +
            "BYCOL ISOMITTED LAMBDA.APPLY ISNUMBERORDATE ACOT ACOTH COT COTH CSC " +
            "CSCH SEC SECH XOR COMBINA GAMMA - FISHER FISHERINV PERMUTATIONA DAYS " +
            "PEARSON RSQ").split(" ");

    /** Nama fungsi TSCE terverifikasi; selain itu nomornya. */
    private static String namaFungsi(long indeks) {
        if (indeks >= 1 && indeks <= NAMA_FUNGSI.length) {
            String nama = NAMA_FUNGSI[(int) indeks - 1];
            if (!nama.equals("-")) return nama;
        }
        return "FUNGSI" + indeks;
    }

    /** Nama sel A1 dari simpul rujukan kolom/baris sint32. */
    private static String namaSel(Map<Integer, List<Bidang>> node) {
        long kolom = koordinat(byteBidang(node, 26));
        long baris = koordinat(byteBidang(node, 27));
        if (kolom < 0 || baris < 0)
            return "[rujukan sel kolom " + kolom
                    + " baris " + baris + "]";
        StringBuilder nama = new StringBuilder();
        long k = kolom;
        do {
            nama.insert(0, (char) ('A' + (int) (k % 26)));
            k = k / 26 - 1;
        } while (k >= 0);
        return nama.toString() + (baris + 1);
    }

    private static long koordinat(byte[] isi) {
        if (isi == null) return -1;
        Map<Integer, List<Bidang>> m = uraiBidang(isi, 0, isi.length);
        long mentah = varintBidang(m, 1, 0);
        return (mentah >>> 1) ^ -(mentah & 1);
    }


    private static Objek objekRujukan(
            Map<Integer, List<Bidang>> bidang, int nomor,
            Map<Long, Objek> objek) {
        return MesinDokumenPagesTabel.objekRujukan(bidang, nomor, objek);
    }

    private static String teksBidang(Map<Integer, List<Bidang>> bidang,
                                     int nomor) {
        return MesinDokumenPagesTabel.teksBidang(bidang, nomor);
    }

    private static byte[] byteBidang(Map<Integer, List<Bidang>> bidang,
                                     int nomor) {
        return MesinDokumenPagesTabel.byteBidang(bidang, nomor);
    }

    private static String angkaGanda(double v) {
        return MesinDokumenPagesTabel.angkaGanda(v);
    }
}
