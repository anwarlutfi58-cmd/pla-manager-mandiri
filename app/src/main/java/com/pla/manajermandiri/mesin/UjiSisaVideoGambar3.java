package com.pla.manajermandiri.mesin;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
/**
 * Uji lanjutan: MPEG-1/2 lawan fixture ffmpeg (PSNR bingkai
 * pertama dan antar terakhir), BC7 semua mode, BC6H signed,
 * SVG feImage + rotate huruf, keterangan muka DDS.
 */
final class UjiSisaVideoGambar3 {
    private UjiSisaVideoGambar3() {}
    private static final String MPEG1 =
            "AAABuiEAAQABwzNnAAABuwAJwzNnACH/4ODmAAAB4APXMQADe7ERAANfkQAAAbMCACAT///gGAAAAbgACABAAAABAAAP//gA"
 + "AAEBE/nBMQALgDQAdAUATgF+GcmhuISGAKyw0mk0smpKDCYTCEQhoaGhvZSAwrpbfs2/vUgDEEAxBAQQB6AwIQDEhgGgGSgw"
 + "CoaAwyACsAcoIaAHfShHApwHSCGgCoBa+wCjhg0YEsy7mAC8mEMMKACgAvwaAHQFAGAIPWQiaAZ8rBpQCAmgGpXJgDomk0rq"
 + "JQDdXSWxM3bFpz67gDshAMeAIQQegAPRoBpwQgsEHpAbFAFiQGKAC7AMOA7xMcYAWAB6olghhA0IJbXkggHQIBWQgQCkBh8A"
 + "gAMw0mENJC2IZDAYYAOgA/DQEySaTEBicTMn8ml7pDc5NLL2LUVz/eyALgAtAdoAFTgUISCgwAfgBkgB2Qt92KAbFEPAMSGx"
 + "NDAMhhMLL6ALkxBWSsBujqv58CEMABiAPAK8hAhfJMxN5CJpXAKyEGhhNIQbhpMJoYWBghkwNQnb8otCEt92b69CAEoIBYCA"
 + "WoDAHQaAXgIAjFgNiZsQwDPllhpN6NgwMDCETeGhpaWUhCE9t+dvUAC4hcBiCDpAF5DAbgDUAyAQgOgC4BgAHoFAwlcAblgG"
 + "QBkkCgBrwEwYGJQ5LJo0orkzgYSX2DC+z2sAKyZgHXACIBOQkE0AdAIAHQDoBOBTE0CpQ1IA+4CcA0DCYAmAD8MLSn4lFsgv"
 + "hv5WTmLLz3vAFwIBeALAEwA9AD4hAUAoGIJIFgHRCR8XwC7AV4Dol4MwaAWgZBCCOCEEDRoCQaBa5QHQA1AqA6AGoBgANQwm"
 + "FIAMyYUWTAwBihRNDAxJDIYDpJDQG5O6CEA2LLJv2Ad5HK/3LGfpgAAAAQIT+XgDQEMZJgJH6CX8ptABiCICAIyJZwBoCGMk"
 + "wEj9BL+U2gAxBEBAEZEvKDAQ/cmgj/RNIt2ggGwIZeAwBHBQEwJYOA6vggJwQwZIcADXXUAMQRAQBGRLlgJwQwZIcADXXUAM"
 + "QRAQBGRL6kAwPD+ADS4gEwIfKAgBHBCwSwMmwAAAAQAAV//4gAAAAQESmZBAZDxyx/HaChB+NXh4seOCPAQMbGYOOA5k94CG"
 + "MFOB3B3NgH/WHDz8Pc/5hif4A2XuPNZzhb/1MIi8se+Pc5gH+/6YTx/H8cxwtiBneAXDj1HsO77H7dSciAXByxZ2PVz3UlMB"
 + "viznMHHMo5bRADm3HEfnZfXleAAAAQISiLzw+gAfVQLnhc9kGAAAAQAAl//4gAAAAQESkwAcwAOqgUGEBgDcGQBiBEQgwMf/"
 + "AAAAAQISecAAAAG+BAIP////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "//////////////////////////////////////////8=";
    private static final String MPEG1_REF =
            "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"
 + "+QAA+QAAPgAAPwAAPQAAPQAAAT0AAT0AAEAAAEAAAD0CAT4DPDwAPT0AOj0AOj0AAABAAQBCAAA7AAA8AQBAAQBAOwBAOwBA"
 + "PgA+PgA+PAA9PQA+ATw9Aj0+ADxBADxB+QAA+QAAPgAAPwAAPQAAPQAAAT0AAT0AAEAAAEAAAD0CAT4DPDwAPT0AOj0AOj0A"
 + "AABAAQBCAAA7AAA8AQBAAQBAOwBAOwBAPgA+PgA+PAA9PQA+ATw9Aj0+ADxBADxB+QAA+QAAPgAAPwAAPQAAPQAAAT0AAT0A"
 + "AEAAAEAAAD0CAT4DPDwAPT0AOj0AOj0AAABAAQBCAAA7AAA8AQBAAQBAOwBAOwBAPgA+PgA+PAA9PQA+ATw9Aj0+ADxBADxB"
 + "+QAA+QAAPgAAPwAAPQAAPQAAAT0AAT0AAEAAAEAAAD0CAT4DPDwAPT0AOj0AOj0AAABAAQBCAAA7AAA8AQBAAQBAOwBAOwBA"
 + "PgA+PgA+PAA9PQA+ATw9Aj0+ADxBADxB+QAA+QAAPgAAPwAAPQAAPQAAAT0AAT0AAEAAAEAAAD0CAT4DPDwAPT0AOj0AOj0A"
 + "AABAAQBCAAA7AAA8AQBAAQBAOwBAOwBAPgA+PgA+PAA9PQA+ATw9Aj0+ADxBADxB+QAA+QAAPgAAPwAAPQAAPQAAAT0AAT0A"
 + "AEAAAEAAAD0CAT4DPDwAPT0AOj0AOj0AAABAAQBCAAA7AAA8AQBAAQBAOwBAOwBAPgA+PgA+PAA9PQA+ATw9Aj0+ADxBADxB"
 + "+QAA+QAAPgAAPwAAPQAAPQAAAT0AAT0AAEAAAEAAAD0CAT4DPDwAPT0AOj0AOj0AAABAAQBCAAA7AAA8AQBAAQBAOwBAOwBA"
 + "PgA+PgA+PAA9PQA+ATw9Aj0+ADxBADxB+QAA+QAAPgAAPwAAPQAAPQAAAT0AAT0AAEAAAEAAAD0CAT4DPDwAPT0AOj0AOj0A"
 + "AABAAQBCAAA7AAA8AQBAAQBAOwBAOwBAPgA+PgA+PAA9PQA+ATw9Aj0+ADxBADxB+QAA+QAAPgAAPwAAPQAAPQAAAT0AAT0A"
 + "AEAAAEAAAD0CAT4DPDwAPT0AOj0AOj0AAABAAQBCAAA7AAA8AQBAAQBAOwBAOwBAPgA+PgA+PAA9PQA+ATw9Aj0+ADxBADxB"
 + "+QAA+QAAPgAAPwAAPQAAPQAAAT0AAT0AAEAAAEAAAD0CAT4DPDwAPT0AOj0AOj0AAABAAQBCAAA7AAA8AQBAAQBAOwBAOwBA"
 + "PgA+PgA+PAA9PQA+ATw9Aj0+ADxBADxB+QAA+QAAPgAAPwAAPQAAPQAAAT0AAT0AAEAAAEAAAD0CAT4DPDwAPT0AOj0AOj0A"
 + "AABAAQBCAAA7AAA8AQBAAQBAOwBAOwBAPgA+PgA+PAA9PQA+ATw9Aj0+ADxBADxB+QAA+QAAPgAAPwAAPQAAPQAAAT0AAT0A"
 + "AEAAAEAAAD0CAT4DPDwAPT0AOj0AOj0AAABAAQBCAAA7AAA8AQBAAQBAOwBAOwBAPgA+PgA+PAA9PQA+ATw9Aj0+ADxBADxB"
 + "+QAA+QAAPgAAPwAAPQAAPQAAAT0AAT0AAEAAAEAAAD0CAT4DPDwAPT0AOj0AOj0AAABAAQBCAAA7AAA8AQBAAQBAOwBAOwBA"
 + "PgA+PgA+PAA9PQA+ATw9Aj0+ADxBADxB+QAA+QAAPgAAPwAAPQAAPQAAAT0AAT0AAEAAAEAAAD0CAT4DPDwAPT0AOj0AOj0A"
 + "AABAAQBCAAA7AAA8AQBAAQBAOwBAOwBAPgA+PgA+PAA9PQA+ATw9Aj0+ADxBADxB";
    private static final String MPEG1_LAST =
            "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"
 + "+wAA+wAAPgAAPwAAPgAAPgAAAT0AAT0AAD4AAD4AAD0CAT4DPTsAPjwAOz8AOz8AAAA9AQBAAAA8AAA8AQBAAAA+OwA+PAA/"
 + "PQA7PQA7PAA9PQA+ATw9Aj0+AD5AAD5A+wAA+wAAPgAAPwAAPgAAPgAAAT0AAT0AAD4AAD4AAD0CAT4DPTsAPjwAOz8AOz8A"
 + "AAA9AQBAAAA8AAA8AQBAAAA+OwA+PAA/PQA7PQA7PAA9PQA+ATw9Aj0+AD5AAD5A+wAA+wAAPgAAPwAAPgAAPgAAAT0AAT0A"
 + "AD4AAD4AAD0CAT4DPTsAPjwAOz8AOz8AAAA9AQBAAAA8AAA8AQBAAAA+OwA+PAA/PQA7PQA7PAA9PQA+ATw9Aj0+AD5AAD5A"
 + "+wAA+wAAPgAAPwAAPgAAPgAAAT0AAT0AAD4AAD4AAD0CAT4DPTsAPjwAOz8AOz8AAAA9AQBAAAA8AAA8AQBAAAA+OwA+PAA/"
 + "PQA7PQA7PAA9PQA+ATw9Aj0+AD5AAD5A+wAA+wAAPgAAPwAAPgAAPgAAAT0AAT0AAD4AAD4AAD0CAT4DPTsAPjwAOz8AOz8A"
 + "AAA9AQBAAAA8AAA8AQBAAAA+OwA+PAA/PQA7PQA7PAA9PQA+ATw9Aj0+AD5AAD5A+wAA+wAAPgAAPwAAPgAAPgAAAT0AAT0A"
 + "AD4AAD4AAD0CAT4DPTsAPjwAOz8AOz8AAAA9AQBAAAA8AAA8AQBAAAA+OwA+PAA/PQA7PQA7PAA9PQA+ATw9Aj0+AD5AAD5A"
 + "+wAA+wAAPgAAPwAAPgAAPgAAAT0AAT0AAD4AAD4AAD0CAT4DPTsAPjwAOz8AOz8AAAA9AQBAAAA8AAA8AQBAAAA+OwA+PAA/"
 + "PQA7PQA7PAA9PQA+ATw9Aj0+AD5AAD5A+wAA+wAAPgAAPwAAPgAAPgAAAT0AAT0AAD4AAD4AAD0CAT4DPTsAPjwAOz8AOz8A"
 + "AAA9AQBAAAA8AAA8AQBAAAA+OwA+PAA/PQA7PQA7PAA9PQA+ATw9Aj0+AD5AAD5A+wAA+wAAPgAAPwAAPgAAPgAAAT0AAT0A"
 + "AD4AAD4AAD0CAT4DPTsAPjwAOz8AOz8AAAA9AQBAAAA8AAA8AQBAAAA+OwA+PAA/PQA7PQA7PAA9PQA+ATw9Aj0+AD5AAD5A"
 + "+wAA+wAAPgAAPwAAPgAAPgAAAT0AAT0AAD4AAD4AAD0CAT4DPTsAPjwAOz8AOz8AAAA9AQBAAAA8AAA8AQBAAAA+OwA+PAA/"
 + "PQA7PQA7PAA9PQA+ATw9Aj0+AD5AAD5A+wAA+wAAPgAAPwAAPgAAPgAAAT0AAT0AAD4AAD4AAD0CAT4DPTsAPjwAOz8AOz8A"
 + "AAA9AQBAAAA8AAA8AQBAAAA+OwA+PAA/PQA7PQA7PAA9PQA+ATw9Aj0+AD5AAD5A+wAA+wAAPgAAPwAAPgAAPgAAAT0AAT0A"
 + "AD4AAD4AAD0CAT4DPTsAPjwAOz8AOz8AAAA9AQBAAAA8AAA8AQBAAAA+OwA+PAA/PQA7PQA7PAA9PQA+ATw9Aj0+AD5AAD5A"
 + "+wAA+wAAPgAAPwAAPgAAPgAAAT0AAT0AAD4AAD4AAD0CAT4DPTsAPjwAOz8AOz8AAAA9AQBAAAA8AAA8AQBAAAA+OwA+PAA/"
 + "PQA7PQA7PAA9PQA+ATw9Aj0+AD5AAD5A+wAA+wAAPgAAPwAAPgAAPgAAAT0AAT0AAD4AAD4AAD0CAT4DPTsAPjwAOz8AOz8A"
 + "AAA9AQBAAAA8AAA8AQBAAAA+OwA+PAA/PQA7PQA7PAA9PQA+ATw9Aj0+AD5AAD5A";
    private static final String MPEG2 =
            "AAABuiEAAQABwzNnAAABuwAJwzNnACH/4ODmAAAB4AQLMQADe7ERAANfkQAAAbMCACAT///gGAAAAbUUigABAAAAAAG4AAgA"
 + "QAAAAQAAD//4AAABtY//80GAAAABARP5wTEAC4A0AHQFAE4BfhnJobiEhgCssNJpNLJqSgwmEwhEIaGhob2UgMK6W37Nv71I"
 + "AxBAAxBABBAHoDAhAMSGAaAZKDAKhoDDIAKwByghoAd9KEcCnAdIIaAKgFr7AKOGDRgSzLuYALyYQwwoAKAC/BoAdAUAYAg/"
 + "1kImgGfKwaUAgJoBqVyYA6JpNK6iUA3V0lsTN2xac+u4A7IQDHgCEEH+gAPRoBpwQgCwQf6QGxQBYkBigAuwDDgO8THGAFgA"
 + "eqJYIYBA0IJbXkggAdAgAVkIEACkBh8AgAMw0mENJC2IZDAYYAOgA/DQEySaTEBicTMn8ml7pDc5NLL2LUVz/eyALgAtAdoA"
 + "FTgUISCgwAfgBkgB2Qt92KAbFEPAMSGxNDAMhhMLL6ALkxBWSsBujqv58CEAwAGIA8AryECF/yTMTeQiaVwCshBoYTSEG4aT"
 + "CaGFgYIZMDUJ2/KLQhLfdm+vQgBKCABYCABagMAdBoBeAgCMWA2JmxDAM+WWGk3o2DAwMIRN4aGlpZSEIT23529QALiFwGII"
 + "P6QBeQwG4A1AMgEIDoAuAYAB6BQMJXAG5YBkAZJAoAa8BMGBiUOSyaNKK5M4GEl9gwvs9rACsmYB1wAiATkJBNAHQCAB0A6A"
 + "TgUxNAqUNSAPuAnANAwmAJgA/DC0p+JRbIL4b+Vk5iy897wBcCABeALAEwA9AD4hAUAoGIJIFgHRCR8XwC7AV4Dol4MwaAWg"
 + "ZBCAI4IQBA0aAkGgWuUB0ANQKgOgBqAYADUMJhSADMmFFkwMAYoUTQwMSQyGA6SQ0BuTughANiyyb9gHeRyv9yxn6YAAAAEC"
 + "E/l4A0BDAZJgJH/oJf/KbQAYgiACAIyJZwBoCGAyTASP/QS/+U2gAxBEAEARkS8oMBD/3JoI//RNIt2ggAbAhgXgMARwBQEw"
 + "JYA4Dq+CAnBDAGSHAA111ADEEQAQBGRLlgJwQwBkhwANddQAxBEAEARkS+pAMDw/gA0uIBMCH/KAgBHAELBLADJsAAABAABX"
 + "//uAAAABtYEf80GAAAABARKYDR/+OWP47QD48PFix44I8BAVhxGwHN+NgHxgoCIVzYBaHBYtzczJ/0AbL3Ig4Wv1MIhFfGAH"
 + "e/6YDY/jiKxAzvAwgAnsLcft1JyIBcAfY9RrqSmA2JHmDhyjltAHzbjiPzsvnKgAAAECEoiADyAB5AA/oAH1RUAHkADyyD4A"
 + "AAEAAJf/+4AAAAG1gR/zQYAAAAEBEoCwZgAYGf/+Afj4Gr/+oEA2BEBdB8HwBz4gAygAk+AAAAECEnnAAAABvgPOD///////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "////////////////////////////////////////////////////////////////////////////////////////////////"
 + "//////////////////////////////////////////8=";
    private static final String MPEG2_REF =
            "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"
 + "+QAA+gAAPgAAPgAAPQAAPAAAAT0AAT0AAEAAAD8AADwBAT4DPD0AP0AAOz4AOj0AAABAAQBCAAA9AAA+AAFAAAA+PABAPABA"
 + "PgA+PQA9OwA8PQA+ADw9AT4/AD9AAD4/+QAA+gAAPgAAPwAAPQAAPQAAADwAAT0AAEAAAD8AADwBAT4DPD0AP0AAOz4AOj0A"
 + "AABAAQBCAAA9AAA+AAFAAAA+PABAPABAPgA+PQA9OwA8PQA+ADw9AT4/AD9AAD4/+QAA+gAAPgAAPgAAPQAAPAAAAT0AAT0A"
 + "AEAAAD8AADwBAT4DPD0AP0AAOz4AOj0AAABAAQBCAAA7AAA8AABCAABAPABAPABAPgA+PQA9OwA8PQA+ADw9AT4/AD9AAD4/"
 + "+QAA+gAAPgAAPwAAPQAAPQAAADwAAT0AAEAAAD8AADwBAT4DPD0AP0AAOz4AOj0AAABAAQBCAAA7AAA8AABCAABAPABAPABA"
 + "PgA+PQA9OwA8PQA+ADw9AT4/AD9AAD4/+QAA+gAAPgAAPgAAPQAAPAAAAT0AAT0AAEAAAD8AADwBAT4DPD0AP0AAOz4AOj0A"
 + "AABAAQBCAAA9AAA+AAFAAAA+PABAPABAPgA+PQA9OwA8PQA+ADw9AT4/AD9AAD4/+QAA+gAAPgAAPgAAPQAAPQAAAT0AAT0A"
 + "AEAAAD8AADwBAT4DPD0AP0AAOz4AOj0AAABAAQBCAAA9AAA+AAFAAAA+PABAPABAPgA+PQA9OwA8PQA+ADw9AT4/AD9AAD4/"
 + "+QAA+gAAPgAAPgAAPQAAPAAAAT0AAT0AAEAAAD8AADwBAT4DPD0AP0AAOz4AOj0AAABAAQBCAAA7AAA8AABCAABAPABAPABA"
 + "PgA+PQA9OwA8PQA+ADw9AT4/AD9AAD4/+QAA+gAAPgAAPgAAPQAAPQAAAT0AAT0AAEAAAD8AADwBAT4DPD0AP0AAOz4AOj0A"
 + "AABAAQBCAAA7AAA8AABCAABAPABAPABAPgA+PQA9OwA8PQA+ADw9AT4/AD9AAD4/+QAA+gAAPgAAPgAAPQAAPAAAAT0AAT0A"
 + "AEAAAD8AADwBAT4DPD0AP0AAOz4AOj0AAABAAQBCAAA9AAA+AAFAAAA+PABAPABAPgA+PQA9OwA8PQA+ADw9AT4/AD9AAD4/"
 + "+QAA+gAAPgAAPwAAPQAAPQAAADwAAT0AAEAAAD8AADwBAT4DPD0AP0AAOz4AOj0AAABAAQBCAAA9AAA+AAFAAAA+PABAPABA"
 + "PgA+PQA9OwA8PQA+ADw9AT4/AD9AAD4/+QAA+gAAPgAAPgAAPQAAPAAAAT0AAT0AAEAAAD8AADwBAT4DPD0AP0AAOz4AOj0A"
 + "AABAAQBCAAA7AAA8AABCAABAPABAPABAPgA+PQA9OwA8PQA+ADw9AT4/AD9AAD4/+QAA+gAAPgAAPwAAPQAAPQAAADwAAT0A"
 + "AEAAAD8AADwBAT4DPD0AP0AAOz4AOj0AAABAAQBCAAA7AAA8AABCAABAPABAPABAPgA+PQA9OwA8PQA+ADw9AT4/AD9AAD4/"
 + "+QAA+gAAPgAAPgAAPQAAPAAAAT0AAT0AAEAAAD8AADwBAT4DPD0AP0AAOz4AOj0AAABAAQBCAAA7AAA8AABCAABAPABAPABA"
 + "PgA+PQA9OwA8PQA+ADw9AT4/AD9AAD4/+QAA+gAAPgAAPgAAPQAAPQAAAT0AAT0AAEAAAD8AADwBAT4DPD0AP0AAOz4AOj0A"
 + "AABAAQBCAAA7AAA8AABCAABAPABAPABAPgA+PQA9OwA8PQA+ADw9AT4/AD9AAD4/";
    private static final String MPEG2_LAST =
            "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"
 + "+wAA/AAAPgABPgABQAAAPwAAAT0AAT0AAj4AADwAAD4AAD4APjwAPjwAPz8APDwAAAA8AQA+AAA/AABAAAFAAAA+PAA8PAA8"
 + "PgA8PAA6PAA9PAA9AD08AD08AEA/AD49+wAA/AAAPgABPwACQAAAQAAAADwAAT0AAj4AAT0AAD4AAD4APjwAPjwAPT0APDwA"
 + "AAA8AQA+AAA/AABAAAFAAAA+PAA8PAA8PgA8PQA7PAA9PAA9AD08AD08AD8+AD49+wAA/AAAPgABPgABQAAAPwAAAT0AAT0A"
 + "Aj4BADwAAD4AAD4APjwAPjwAPz8APDwAAAA8AQA+AAA9AAA+AABCAABAPAA6PAA6PgA+PAA8PAA9PAA9AD08AD08AEA/AD49"
 + "+wAA/AAAPgABPwACQAAAQAAAADwAAT0AAj4BAT0AAD4AAD4APjwAPjwAPT0APDwAAAA8AQA+AAA9AAA+AABCAABAPAA6PAA6"
 + "PgA+PQA9PAA9PAA9AD08AD08AD8+AD49+wAA/AAAPgABPgABPgAAPQAAAT0AAT0AAj4AADwAAD4AAD4APjwAPjwAPz8APDwA"
 + "AAA8AQA+AAA/AABAAAFAAAA+PAA8PAA8PgA8PAA6PAA9PAA9AD08AD08AEA/AD49+wAA/AAAPgABPgABPgAAPgAAAT0AAT0A"
 + "Aj4AADwAAD4AAD4APjwAPjwAPz8APDwAAAA8AQA+AAA/AABAAAFAAAA+PAA8PAA8PgA8PAA6PAA9PAA9AD08AD08AEA/AD49"
 + "+wAA/AAAPgABPgABQAAAPwAAAD4AAD4AAj4BADwAAD4AAD4APjwAPjwAPz8APDwAAAA8AQA+AAA9AAA+AABCAABAPAA6PAA6"
 + "PgA+PAA8PAA9PAA9AD08AD08AEA/AD49+wAA/AAAPgABPgABQAAAQAAAAD4AAD4AAj4BADwAAD4AAD4APjwAPjwAPz8APDwA"
 + "AAA8AQA+AAA9AAA+AABCAABAPAA6PAA6PgA+PAA8PAA9PAA9AD08AD08AEA/AD49+wAA/AAAPgABPgABPgAAPQAAAT0AAT0A"
 + "Aj4AADwAAD4AAD4APjwAPjwAPz8APDwAAAA8AQA+AAA/AABAAAFAAAA+PAA8PAA8PgA8PAA6PAA9PAA9AD08AD08AEA/AD49"
 + "+wAA/AAAPgABPwACPgAAPgAAADwAAT0AAj4AAT0AAD4AAD4APjwAPjwAPT0APDwAAAA8AQA+AAA/AABAAAFAAAA+PAA8PAA8"
 + "PgA8PQA7PAA9PAA9AD08AD08AD8+AD49+wAA/AAAPgABPgABQAAAPwAAAT0AAT0AAj4BADwAAD4AAD4APjwAPjwAPz8APDwA"
 + "AAA8AQA+AAA9AAA+AABCAABAPAA6PAA6PgA+PAA8PAA9PAA9AD08AD08AEA/AD49+wAA/AAAPgABPwACQAAAQAAAADwAAT0A"
 + "Aj4BAT0AAD4AAD4APjwAPjwAPT0APDwAAAA8AQA+AAA9AAA+AABCAABAPAA6PAA6PgA+PQA9PAA9PAA9AD08AD08AD8+AD49"
 + "+wAA/AAAPgABPgABQAAAPwAAAT0AAT0AAj4AADwAAD4AAD4APjwAPjwAPz8APDwAAAA8AQA+AAA9AAA+AABCAABAPAA8PAA8"
 + "PgA8PAA6PAA9PAA9AD08AD08AEA/AD49+wAA/AAAPgABPgABQAAAQAAAAT0AAT0AAj4AADwAAD4AAD4APjwAPjwAPz8APDwA"
 + "AAA8AQA+AAA9AAA+AABCAABAPAA8PAA8PgA8PAA6PAA9PAA9AD08AD08AEA/AD49";
    private static byte[] b64(String s) { return Base64.getDecoder().decode(s); }
    private static double psnr(MesinGambarFormat.Gambar g, byte[] ref) {
        double mse = 0;
        for (int i = 0; i < g.argb.length; i++)
            for (int k = 0; k < 3; k++) {
                int v = (g.argb[i] >> (16 - 8 * k)) & 0xFF;
                int d = v - (ref[i * 3 + k] & 0xFF);
                mse += d * d;
            }
        mse /= g.argb.length * 3.0;
        return mse == 0 ? 999 : 10 * Math.log10(255 * 255 / mse);
    }
    static void jalankan() throws Exception {
        ujiMpeg(MPEG1, MPEG1_REF, MPEG1_LAST, "mpeg-1");
        ujiMpeg(MPEG2, MPEG2_REF, MPEG2_LAST, "mpeg-2");
        ujiBc7SemuaMode();
        ujiBc6hSigned();
        ujiSvgLanjut();
        ujiKeteranganDds();
    }
    private static void ujiMpeg(String fixture, String ref,
            String refAkhir, String nama) throws Exception {
        File tmp = File.createTempFile("uji-mpeg", ".mpg");
        try {
            Files.write(tmp.toPath(), b64(fixture));
            MesinVideoWadah.Info info = MesinVideoWadah.baca(tmp);
            UjiMesin.cek(info != null
                    && MesinVideoPratinjau.bisaSendiri(info)
                    && info.video.size() == 3
                    && info.video.get(2).waktuUs > 0,
                    nama + " terbaca bisa sendiri + waktu sampel");
            MesinGambarFormat.Gambar g =
                    MesinVideoPratinjau.bingkaiPertama(tmp);
            double p1 = psnr(g, b64(ref));
            UjiMesin.cek(g.lebar == 32 && p1 > 35,
                    nama + " bingkai pertama PSNR>35 (" + p1 + ")");
            long akhir = info.video.get(info.video.size() - 1).waktuUs;
            MesinGambarFormat.Gambar g2 = MesinVideoPratinjau
                    .bingkaiPada(tmp, info, akhir);
            double p2 = psnr(g2, b64(refAkhir));
            UjiMesin.cek(p2 > 35,
                    nama + " bingkai antar PSNR>35 (" + p2 + ")");
        } finally {
            tmp.delete();
        }
    }
    // Penulis bit LSB-dulu untuk merakit blok BC dari spesifikasi.
    private static final class TulisBit {
        final byte[] d = new byte[16];
        int posisi;
        void tulis(int nilai, int bit) {
            for (int k = 0; k < bit; k++) {
                if (((nilai >> k) & 1) != 0)
                    d[(posisi + k) / 8] |= 1 << ((posisi + k) % 8);
            }
            posisi += bit;
        }
    }
    private static byte[] ddsDx10(int formatDxgi, int lebar,
            int tinggi, int mip, int misc, int array, byte[] muatan) {
        byte[] d = new byte[148 + muatan.length];
        d[0] = 'D'; d[1] = 'D'; d[2] = 'S'; d[3] = ' ';
        taruh32(d, 4, 124);
        taruh32(d, 8, 0x1007 | (mip > 1 ? 0x20000 : 0));
        taruh32(d, 12, tinggi);
        taruh32(d, 16, lebar);
        taruh32(d, 28, mip);
        taruh32(d, 76, 32);
        taruh32(d, 80, 4);
        d[84] = 'D'; d[85] = 'X'; d[86] = '1'; d[87] = '0';
        taruh32(d, 108, 0x1000);
        taruh32(d, 128, formatDxgi);
        taruh32(d, 132, 3);
        taruh32(d, 136, misc);
        taruh32(d, 140, array);
        System.arraycopy(muatan, 0, d, 148, muatan.length);
        return d;
    }
    private static void taruh32(byte[] d, int off, int v) {
        d[off] = (byte) v;
        d[off + 1] = (byte) (v >> 8);
        d[off + 2] = (byte) (v >> 16);
        d[off + 3] = (byte) (v >> 24);
    }
    private static void ujiBc7SemuaMode() {
        // Tiap mode: semua endpoint merah penuh, indeks nol,
        // jadi semua piksel harus merah terang alfa penuh
        // (mode 4/5 rotasi 0, indeks alfa nol = endpoint alfa).
        int[][] mode = {
            {3, 4, 0, 0, 4, 0, 1, 0}, {2, 6, 0, 0, 6, 0, 0, 1},
            {3, 6, 0, 0, 5, 0, 0, 0}, {2, 6, 0, 0, 7, 0, 1, 0},
            {1, 0, 2, 1, 5, 6, 0, 0}, {1, 0, 2, 0, 7, 8, 0, 0},
            {1, 0, 0, 0, 7, 7, 1, 0}, {2, 6, 0, 0, 5, 5, 1, 0}};
        for (int m = 0; m < 8; m++) {
            TulisBit bit = new TulisBit();
            bit.tulis(1 << m, m + 1);
            int subset = mode[m][0];
            if (mode[m][1] > 0) bit.tulis(0, mode[m][1]);
            if (mode[m][2] > 0) bit.tulis(0, mode[m][2]);
            if (mode[m][3] > 0) bit.tulis(0, mode[m][3]);
            int maksWarna = (1 << mode[m][4]) - 1;
            for (int kanal = 0; kanal < 3; kanal++)
                for (int e = 0; e < subset * 2; e++)
                    bit.tulis(kanal == 0 ? maksWarna : 0, mode[m][4]);
            if (mode[m][5] > 0)
                for (int e = 0; e < subset * 2; e++)
                    bit.tulis((1 << mode[m][5]) - 1, mode[m][5]);
            if (mode[m][6] > 0)
                for (int e = 0; e < subset * 2; e++) bit.tulis(1, 1);
            else if (mode[m][7] > 0)
                for (int s = 0; s < subset; s++) bit.tulis(1, 1);
            MesinGambarFormat.Gambar g = MesinGambarFormat.dekode(
                    ddsDx10(98, 4, 4, 1, 0, 1, bit.d));
            boolean ok = g != null;
            if (ok) for (int argb : g.argb)
                if (((argb >> 24) & 0xFF) < 200
                        || ((argb >> 16) & 0xFF) < 200
                        || ((argb >> 8) & 0xFF) > 60
                        || (argb & 0xFF) > 60) ok = false;
            UjiMesin.cek(ok, "dds bc7 mode " + m + " merah penuh");
        }
    }
    private static void ujiBc6hSigned() {
        // Mode 3 signed: endpoint0 R maksimum positif, G nol,
        // B negatif (dijepit 0); indeks nol.
        TulisBit bit = new TulisBit();
        bit.tulis(3, 5);
        bit.tulis(511, 10);  // r0
        bit.tulis(0, 10);    // g0
        bit.tulis(512, 10);  // b0 = -512 signed
        bit.tulis(511, 10);  // r1
        bit.tulis(0, 10);    // g1
        bit.tulis(512, 10);  // b1
        MesinGambarFormat.Gambar g = MesinGambarFormat.dekode(
                ddsDx10(96, 4, 4, 1, 0, 1, bit.d));
        UjiMesin.cek(g != null
                && ((g.argb[0] >> 16) & 0xFF) > 200
                && ((g.argb[0] >> 8) & 0xFF) == 0
                && (g.argb[0] & 0xFF) == 0,
                "dds bc6h signed mode3 jepit negatif");
    }
    private static void ujiSvgLanjut() throws Exception {
        String kepala = "<svg xmlns=\"http://www.w3.org/2000/svg\" "
                + "width=\"100\" height=\"60\" "
                + "viewBox=\"0 0 100 60\">";
        // feImage rujukan #id.
        MesinGambarFormat.Gambar rujuk = MesinGambarFormat.renderSvg(
                (kepala + "<defs><rect id=\"r\" x=\"10\" y=\"10\" "
                + "width=\"30\" height=\"20\" fill=\"red\"/></defs>"
                + "<filter id=\"f\"><feImage href=\"#r\"/></filter>"
                + "<rect width=\"100\" height=\"60\" fill=\"blue\" "
                + "filter=\"url(#f)\"/></svg>")
                .getBytes(StandardCharsets.UTF_8), 2400);
        UjiMesin.cek(((rujuk.argb[20 * 100 + 25] >> 16) & 0xFF) > 200,
                "svg feImage rujukan id");
        // feImage data: URI SVG bersarang base64.
        String dalam = Base64.getEncoder().encodeToString(
                ("<svg xmlns=\"http://www.w3.org/2000/svg\" "
                + "width=\"10\" height=\"10\"><rect width=\"10\" "
                + "height=\"10\" fill=\"lime\"/></svg>")
                .getBytes(StandardCharsets.UTF_8));
        MesinGambarFormat.Gambar dataUri = MesinGambarFormat.renderSvg(
                (kepala + "<filter id=\"f\"><feImage x=\"0\" y=\"0\" "
                + "width=\"50\" height=\"30\" "
                + "href=\"data:image/svg+xml;base64," + dalam
                + "\"/></filter><rect width=\"100\" height=\"60\" "
                + "fill=\"blue\" filter=\"url(#f)\"/></svg>")
                .getBytes(StandardCharsets.UTF_8), 2400);
        UjiMesin.cek(((dataUri.argb[15 * 100 + 25] >> 8) & 0xFF) > 150,
                "svg feImage data uri");
        // Rotate huruf 90 derajat searah jarum jam: tinta ke kanan.
        MesinGambarFormat.Gambar putar = MesinGambarFormat.renderSvg(
                (kepala + "<rect width=\"100\" height=\"60\" "
                + "fill=\"white\"/><text x=\"20\" y=\"20\" "
                + "font-size=\"20\" fill=\"black\" "
                + "rotate=\"90\">I</text></svg>")
                .getBytes(StandardCharsets.UTF_8), 2400);
        int tintaKanan = 0, tintaAtas = 0;
        for (int y = 10; y < 40; y++)
            for (int x = 32; x < 60; x++)
                if ((putar.argb[y * 100 + x] & 0xFF) < 100) tintaKanan++;
        for (int y = 0; y < 12; y++)
            for (int x = 5; x < 60; x++)
                if ((putar.argb[y * 100 + x] & 0xFF) < 100) tintaAtas++;
        UjiMesin.cek(tintaKanan > 5 && tintaAtas == 0,
                "svg rotate huruf 90");
    }
    private static void ujiKeteranganDds() throws Exception {
        // Cubemap DX10 6 muka x 3 mipmap: label berurutan.
        byte[] muatan = new byte[16 * 6 * 3];
        byte[] dds = ddsDx10(98, 4, 4, 3, 4, 1, muatan);
        List<String> label = MesinGambarFormat.keteranganMukaDds(dds);
        List<MesinGambarFormat.Gambar> muka =
                MesinGambarFormat.dekodeSemuaMukaDds(dds);
        UjiMesin.cek(label.size() == 18 && muka.size() == 18
                && label.get(0).contains("kanan")
                && label.get(0).contains("tingkat 1")
                && label.get(3).contains("kiri")
                && label.get(17).contains("tingkat 3"),
                "dds keterangan 6 muka 3 mipmap");
    }
}
