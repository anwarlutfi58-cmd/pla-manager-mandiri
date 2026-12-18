package com.pla.manajermandiri.mesin;

/** Tabel konstanta format VP6/VP56 (nilai format, dipadatkan). */
final class MesinVp6Data {
    private MesinVp6Data() {}
    static final int[] B2P = {0,0,0,0,1,2,3,3,3,3};
    static final int[] B6TO4 = {0,0,1,1,2,3};
    static final int[] BIAS = {0,1,2,3,4,5,7,11,19,35,67};
    static final int[] BITLEN = {0,1,2,3,4,10};
    static final int[] PARSE = {159,0,0,0,0,0,0,0,0,0,0,145,165,0,0,0,0,0,0,0,0,0,140,148,173,0,0,0,0,0,0,0,0,135,140,155,176,0,0,0,0,0,0,0,130,134,141,157,180,0,0,0,0,0,0,129,130,133,140,153,177,196,230,243,254,254};
    static final int[] DEF_STAT = {69,42,1,2,1,7,44,42,6,22,1,3,0,2,1,5,0,1,0,0,229,8,1,1,0,8,0,0,0,0,1,2,0,1,0,0,1,1,0,0,122,35,1,1,1,6,46,34,0,0,1,2,0,1,0,1,1,1,0,0};
    static final int[] ACDQ = {94,92,90,88,86,82,78,74,70,66,62,58,54,53,52,51,50,49,48,47,46,45,44,43,42,40,39,37,36,35,34,33,32,31,30,29,28,27,26,25,24,23,22,21,20,19,18,17,16,15,14,13,12,11,10,9,8,7,6,5,4,3,2,1};
    static final int[] DCDQ = {47,47,47,47,45,43,43,43,43,43,42,41,41,40,40,40,40,35,35,35,35,33,33,33,33,32,32,32,27,27,26,26,25,25,24,24,23,23,19,19,19,19,18,18,17,16,16,16,16,16,15,11,11,11,10,10,9,8,7,5,3,3,2,2};
    static final int[] AMBANG = {14,14,13,13,12,12,10,10,10,10,8,8,8,8,8,8,8,8,8,8,8,8,8,8,8,8,8,8,8,8,8,8,8,8,8,8,7,7,7,7,7,7,6,6,6,6,6,6,5,5,5,5,4,4,4,4,4,4,4,3,3,3,3,2};
    static final int[] MODEL_TIPE = {171,83,199,140,125,104};
    static final int[] CALON_POS = {0,-1,-1,0,-1,-1,1,-1,0,-2,-2,0,-2,-1,-1,-2,1,-2,2,-1,-2,-2,2,-2};
    static final int[][] PVA = {{8,0},{4,1},{2,2},{0,0},{-1,0},{2,3},{-2,0},{-3,0},{4,4},{2,5},{-4,0},{-5,0},{2,6},{-6,0},{-7,0}};
    static final int[][] PC = {{4,6},{2,7},{0,0},{-1,0},{4,8},{2,9},{-2,0},{-3,0},{2,10},{-4,0},{-5,0}};
    static final int[][] PCR = {{8,0},{4,1},{2,2},{-1,0},{-2,0},{2,3},{-3,0},{-4,0},{8,4},{4,5},{2,6},{-5,0},{-6,0},{2,7},{-7,0},{-8,0},{0,0}};
    static final int[][] PMBTM = {{4,0},{2,1},{-8,0},{-4,0},{8,2},{6,3},{4,4},{2,5},{-24,0},{-20,0},{-16,0},{-12,0},{0,0}};
    static final int[][] PMBT = {{8,1},{4,2},{2,4},{0,0},{-2,0},{2,5},{-3,0},{-4,0},{4,3},{2,6},{-1,0},{-7,0},{4,7},{2,8},{-5,0},{-6,0},{2,9},{-8,0},{-9,0}};
    static final int[] FDV_DEF = {247,210,135,68,138,220,239,246,244,184,201,44,173,221,239,253};
    static final int[] PDV_DEF = {225,146,172,147,214,39,156,204,170,119,235,140,230,228};
    static final int[] SUSUN = {0,0,1,1,1,2,2,2,2,2,2,3,3,4,4,4,5,5,5,5,6,6,7,7,7,7,7,8,8,9,9,9,9,9,9,10,10,11,11,11,11,11,11,12,12,12,12,12,12,13,13,13,13,13,14,14,14,14,15,15,15,15,15,15};
    static final int[] SUSUN_IL = {0,1,0,1,1,2,5,3,2,2,2,2,4,7,8,10,9,7,5,4,2,3,5,6,8,9,11,12,13,12,11,10,9,7,5,4,6,7,9,11,12,12,13,13,14,12,11,9,7,9,11,12,14,14,14,15,13,11,13,15,15,15,15,15};
    static final int[] RUNV_DEF = {198,197,196,146,198,204,169,142,130,136,149,149,191,249,135,201,181,154,98,117,132,126,146,169,184,240,246,254};
    static final int[] SIG_DCT_PCT = {237,246,231,243};
    static final int[] PDV_PCT = {253,253,254,254,254,254,254,245,253,254,254,254,254,254};
    static final int[] FDV_PCT = {254,254,254,254,254,250,250,252,254,254,254,254,254,251,251,254};
    static final int[] DCCV_PCT = {146,255,181,207,232,243,238,251,244,250,249,179,255,214,240,250,255,244,255,255,255,255};
    static final int[] RUNV_PCT = {219,246,238,249,232,239,249,255,248,253,239,244,241,248,198,232,251,253,219,241,253,255,248,249,244,238,251,255};
    static final int[] DCCV_LC = {122,133,0,1,78,171,139,117,168,79,133,51,0,1,169,71,214,44,210,38,142,-16,0,1,221,-30,246,-3,203,17};
    static final int[] GRUP = {0,0,1,1,1,2,2,2,2,2,2,3,3,3,3,3,3,3,3,3,3,3,4,4,4,4,4,4,4,4,4,4,4,4,4,4,4,5,5,5,5,5,5,5,5,5,5,5,5,5,5,5,5,5,5,5,5,5,5,5,5,5,5,5};
    static final int[] HUFF_KOEF_MAP = {13,14,11,0,1,15,16,18,2,17,3,4,19,20,5,6,21,22,7,8,9,10};
    static final int[] HUFF_RUN_MAP = {10,13,11,12,0,1,2,3,14,8,15,16,4,5,6,7};
    static final int[] SUSUN_PCT = buka("/4SEn5mXoaqkoohuZ3KBdnx9hIhybo6HhnuPfpm3pqGrtLOky9rh2dfOy9nl8fjz/f/9/////////////////w==");
    static final int[] RACT_PCT = buka("4/bm9/T//////////9Hn5/n5/f//////4fLx+/3////////x/fz///////////j/////////////////////////8P/4////////" +
            "//////D9////////////////////////////////////////////////////////////////////zsvj7/f//f/////Px9zs8/z8" +
            "/////9Tb5vP0/fz/////7O33/P3////////w8Pj/////////////////////////5un5///////////u7vr///////////j7////" +
            "////////////////////////////////////////////////////4e/j5/T98////f/o6uDk8vny/Pv7/+v57vD7//n//f3/+f37" +
            "+v/////////7+vn/////////////////////////8/T6+v/////////5+Pr9//////////3/////////////////////////////" +
            "////////////////////////////");
    static final int[] PREDEF = buka("CQ8gGQcTCRUBDA4MAxIOFwMKAAQpFgEAAR8AAAAAAAEBBwABYhkECgIDAgMAAgACAAALBAEEAAIDAgAEMCcBAgsbHSwHGwEEAAMB" +
            "BgECAAB7JQYEARsAAAAABQgBBwABDAoAAjEuAwQHHyopAAACBgEHAQQCBAABFSABAgQKICsGFwIDARMBBgwVAAcaDg4MABgAAAAA" +
            "NxEBCQAkBQcBAxoZAQECCkMnAAABAQAOAAIfGgEGRVMAAAACCh0DDAABAAMAAwICAADRBQAAABsAAAAAAAEAAQABAAAAAGcuAQIC" +
            "CiEqAAABBAADAAEBAwAACxQBBBIkKzANIwACAAUDDAECAAACBQQFAHkAAAAAAAMCBAEEAgIAAQ4fCQ0ONhYdAAACBgQSBg0BBQAB" +
            "RiwAAQIKJS4IGgACAAIAAgABAACvBQABADAAAAAAAAIAAQACAAEAAFUnAAABCUUoAAAAAQADAAECAwAACA8AAQgVSjUWKgABAAIA" +
            "AwECAABTBQIDAGYAAAAAAQMAAgADAAEAAB8cAAADDoIiAAAAAQADAAEDAwABjSoAAAEECxgBCwABAAEAAgAAAADpBgAAAAgAAAAA" +
            "AAEAAQAAAAEAAKsZAAABBRkVAAAAAQABAAAAAAAACBMEChgtFSUJHQADAQcLGQACAAEiEHAVARwAAAAABggBBwADAgUAAhEVRB0G" +
            "Dw0WAAAGDAMOBAoBBwADLioAAQIKNjMKHgACAAIAAQABAACfIwICABkAAAAAAwYABQABBAQAATMnAAECDFssAAAAAgADAAECAwAB" +
            "HCAAAAMKSzMOIQABAAIAAwABAABLJwUHAjAAAAAAAwsCEAAAAAAAAFEZAAACCWoaAAAAAQABAQEBAQAAZC4AAQMJFSUFFAABAAMA" +
            "AgAAAADUFQABAAkAAAAAAQIAAgAAAgIAAIwlAAEBCBghAAABAgACAAEBAgAAGx0AAQkZNTMMIgABAAMBBQACAAAEAgAAAKwAAAAA" +
            "AAEAAgAAAgAAAA4XAQMLNVofAAAAAwEFAgYBAgAAUCYAAAEERSEFEAABAAEAAAABAAC7FgEBABEAAAAAAwYABAABBAQAAXsdAAAB" +
            "BzkeAAAAAQABAAEAAQAAEBQAAAIIaDEPIQABAAEAAQEBAACFBgECAUYAAAAAAAIABAADAAEAAQ0OAAAEFK8UAAAAAQABAAABAQAA" +
            "whAAAAEBAQkBAwAAAAEAAQAAAAD7AQAAAAIAAAAAAAAAAAAAAAAAAMoXAAABAwIJAAAAAQABAAEAAQAA");
    static final int[] FILTER = bukaGeser("IKAgIB2aKSAcjTgfG3tNHRxkZBwdTXsbHziNHCApmh0goCAgHJwpHxuOOR4ae04dG2VlGx1OexoeOY4bHymcHCCgICAcmyofGo46" +
            "Hhl8TxwaZmYaHE98GR46jhofKpscIKAgIBucKh8ZjjseGXtQHBpmZhocUHwYHjuOGR8qnBsgoCAgGpwrHxiPPB0YfFEbGWdnGRtR" +
            "fBgdPI8YHyucGiCgICAamywfF489HRd9UhoYaGgYGlJ9Fx09jxcfLJsaIKAgIBmcLB8Wjz4dFn1TGhdpaRcaU30WHT6PFh8snBkg" +
            "oCAgGZstHxWQPxwVflQZFmpqFhlUfhUcP5AVHy2bGSCgICAYnC0fFJBAHBR+VRkWamoWGVV+FBxAkBQfLZwYIKAgIBecLh8TkEEc" +
            "E39WGBVraxUYVn8THEGQEx8unBcgoCAgF5svHxKRQhsSf1cYFGxsFBhXfxIbQpATHy+bFyCgICAWnC8fEpFCGxGAWBcTbW0TF1iA" +
            "ERtCkRIfL5wWIKAgIBabMB8RkUMbEIJYFhJubhIWWIIQG0ORER8wmxYgoCAgFZwxHhCRRBsPglkWEm5uEhZZgg8bRJEQHjGcFSCg" +
            "ICAUnTEeD5JFGg6DWhURb28RFVqDDhpFkg8eMZ0UIKAgIBScMh4OkkYaDYNbFRBwcBAVW4MNGkaSDh4ynBQgoCAgHJYwHhmKQhsY" +
            "elUZGGhoGBlVehgbQooZHjCWHA==", 32);
    private static int[] buka(String s) {
        byte[] b = java.util.Base64.getDecoder().decode(s);
        int[] r = new int[b.length];
        for (int i = 0; i < b.length; i++) r[i] = b[i] & 0xFF;
        return r;
    }
    private static int[] bukaGeser(String s, int geser) {
        int[] r = buka(s);
        for (int i = 0; i < r.length; i++) r[i] -= geser;
        return r;
    }
}
