package com.pla.manajermandiri.mesin;

import java.io.File;
import java.nio.file.Files;
import java.util.Base64;

/**
 * Uji ronde 11: RV20 I/P nyata lawan ffmpeg, MPEG-2
 * interlace nyata, serta hitungan referensi sendiri untuk
 * OBMC, sprite statis/warp-4/kecerahan, dan dual-prime/16x8
 * pada tingkat prediksi. Fixture dibuat ffmpeg dari
 * testsrc2 64x48, 6 bingkai, q=4.
 */
final class UjiSisaVideoGambar11 {
    private UjiSisaVideoGambar11() {}

    private static final String RV20 =
            "LlJNRgAAABIAAAAAAAAAAAAFUFJPUAAAADIAAAADDUAAAw1AAAAQAAAAATUAAAAGAAACWAAAAAAAAAAAAAAAygABAANDT05UAAAAEgAAAAAAAAAAAABNRFBSAAAAdAAAAAAAAw1AAAMNQAAAEAAAAAE1AAAAAAAAAAAAAAJYEFRoZSBWaWRl"
            + "byBTdHJlYW0UdmlkZW8veC1wbi1yZWFsdmlkZW8AAAAiAAAAIlZJRE9SVjIwAEAAMAAKAAAAAAAKAAAAAAAIIBAwAURBVEEAAAetAAAAAAAGAAAAAAAABkAAAAAAAAAAAoGBRi1GLQBEAADYMBcZA2aGzSMbrFPQPTwH96yz1m5xhhpr/We0"
            + "RGOW+l33pXhwIKAGAHUqBhGzinmIelknxDxDEt3MqIGBCJYlBD/IDBAtYKVAHfFAUgiJZ3AYEZG5SDAhCBADA9yDog3J3g2bEFioCxlnKsUAh+K++QS+jfcmuBgBrvEIMD1gwPaCh+IAMGFgwPUPMBCpbA6ggUtA8qBCBgfVYegwYWpA4B88"
            + "HoKgFQgDxgGCBUNxkDwE22sBQAhspNZaxqlGaDBfbM+zAYL7Z7J1ZBsK3gwBEGwb7EYdCC0i4whzmFDM8B9BBuWSNoQP/Y2czO7GQUWbJSlvJ882G2gwA2DADwaljKgsHrBSPO4CGIbG4yx2f53lb4yx3LIVbMvvVVXArmwYAoBgCZFilsNl"
            + "Eu5zAYL3Dnd3urZznMS3vdoiZLVdVR6VJhSDA86XqkQUiFobIAPsYoBgfPSxJWhuCFzLB33+ZWKPLt812qPu6N8KKCIh4pGyJppC0PWc+DAhdRlmNJAQ820dd9m3tKJs8z2fPgwHKw2W52sYGo3mK1kLMXBQRkoV/KVIMECgwYL/4jfBIBgO"
            + "QQw1QpZiNCBNkoKFLO3oHIILLUZim7APKAYL5gMF8qPUDagHC+2wYDABgfMPgUAMD8D0DgKEGBCvFCMFCDA+ykoBgQkGBCVAMD7gofgwgMB4eqAJqCgKUTLAeB/zjOQD8Y6havwULXWm8uRlhljR4yx2egHGcm+9vvbK8FMPEYMDzgwPUDA/"
            + "AMEGgwYaDA84HsBQAwPqDAiYMCGgwPsCEOgUAMD5rAfBgw1SBwENQdhZwesgwHKN2SkNxslQFiIFC1xQDA+GiEGmog1BgQhjlz5Sz/nK1QPb2qEDNUWuBgDNkGAIAREWD1hpApA8038FA0BxltvjXQ0BgwdiAwPw1ztZ1S2037KpGzGf64Om"
            + "xBZLWOtIWM1is3lzYpneMATxL696DBAu9yZgHO8U2XEe30e2CMHIeAqOJKDA+6ADjPWGJg9LbrLN7CjjGMdrPe2z6jkt9LR1HgwA0DAiwMASgeBDBQFQHwUHgPhyB8FCpUAhAoB6CGB/4MICDwpUAd8oOpA94UAwI0lYnRCLESBKgHrefobU"
            + "tGzDQgAwPxzbthR33O1mlE7FDbMUyvBEKGwYHtBge8EMGCCQYMJBge0eYB4GB+AYEOBgQoFCPFQHgYH3WKQYMJUlQHzwaiACsDTUHyrAOIWVuZillhvWMG3sa7AULOcjM8yyz7YoSdnteIYfAjjcPkVQBsDBAzHRBhSwi2tTg9QNFIa9nELX"
            + "2OKJzbrDHCqKRvzyhzYMBwBwDBhbQMR+gxf4QgwHAjEYSxcDAh4MGFtAxH6DF/hDqMRhLF2aDB/XQYf96EF6UGAHlQfAw4UwDlhTY3bA1RKCC4E9A2BqiUEFwSNMKhWCtEEFHAYcDgQTLYOBkB6jEYSxcDgdbCMRhLFwMARcHbm0oMGDdAoD"
            + "F/zmxDbA1RKCC4HA7EDYGqJQQXBJzioVh2CuBgwjoMP9aDFgYmbLBAEFI0kY51n2xT+KO1X3amyxU8QhDBVh0gHgH0qhSp8DBAqGqlHx0xS9wOAOAwBWDAcYMIFAxH0DmAoIqANGm0cU1kDt7b64XbREeCuBgDQN2w3BgOMFcCI3jGJN4lYK"
            + "WJsQ+SB0l7wr3d5+1rFIElX/eImwVBaDAboKZpB3vRD9kUfoMCEDeq9kTILVbwYAdBgdIGAIQYXwBigoNQc0JBgEEEUGDD0YMQCAxf0JgcBPBgNcQAYAeEJli2sloG7FusF2A4wMDAbQMBvosDYNWGmru5o24yBP1v62hwRpixVCJsGA3QQ2"
            + "BFCFRYIQhhqNkQ8A+yoUlPgOM1Uo+Ospe4HAswYAhBgOMGECgYj6BzAUGAYEgMBwCH1DzKwWeqlVxsRLQcX6DYFP2iAHxalYX6wCF6dXwrRtcv/KKq0vNtgrkoKcPmEHe9S+yKP0EJHVeyJmvmwUwMDtgwA0DC+YMUECCDmg4MAbAigwYcjB"
            + "iAQGL+hMDgIaEbB2hZYtuMAbsWml2A436CpBgD0bMAwHKCoLRuN73jPA/QpJElmcKMGwhMy2M43VP29Ef3vLE4AAAABeAAAAAABkAACBAUBLQEsBhAEAFviiLDEv+AaDAeQB/i4GB8xJH4/V+8IoQR+EGKv/A3C6j+S9yDtR6/ZDL3hKCEJV"
            + "+DAhBd5VKz4fKh9b5i0D1T0RcnR2d/+AAAAAWwAAAAAAyAAAgQFASEBIAoQCABb5DQlggq1QlgGiSJYlQDwkKx+ENWJQlcVDxUrL9LvDzw6g8Vc5R017h1UJU+qEguVK6pL54fT/21P1SrP3b1Cb+Pz/wAAAADQAAAAAASwAAIEBQCFAIQOE"
            + "AwAWMx9X/bJ6Z6YCkVAYyzYOxHHaxyembval+ugGX/wAAAAyAAAAAAGQAACBAUAfQB8EhAQAF+qYBoeTc1TisrA0ibwwOhFUps4hwHD/h+f/8AAAACoAAAAAAfQAAIEBQBdAFwWEBQAULdxkiHfklS5t0paPTrbGlYCP/gAAAAAAAAAA";

    private static final String RV20_REF =
            "iVBORw0KGgoAAAANSUhEUgAAAEAAAAAwCAIAAAAuKetIAAAACXBIWXMAAAAAAAAAAQCEeRdzAAAOpUlEQVR4nOVaa6xc1XVe+3EeM57r61dsIEkVJW5LBSVNSORKEU4bFRpFFPzH/YEUg2xXTgGFmOJXLb+CwblgbMtqGirZwrgkoqpDA25D"
            + "CkkRpInSklJDXDcVooooqVpsYvt67sx57Ee/tc6MGZtrLLX5Eei2Gc7M2We917fWXscqmoy0LusyoURTRRQJS2mKgS9oBmmr6tN8iTtGfvM0ZqgoaUaf8pxe0Z26rsfbMVTVZDbbku0Up8ja4FJtrUp+iidzZZVS/QSXMakqRaqiaMjkVOQm"
            + "fyXPQLXnmEvifAhhnp6N/a9nb7RarQ/9uIPf+0mtsWwX17WayfszRyHY2pdJAGFy5FKR3kPOgfS4dgaMCiIL2kRB/iqWPknIVNCdyrIEG+JNUNAUoYBC5L2yWXCOjCXvWILQp5IozSE9tinsIKdJl76cmgppmkaKWhZEr11tlIkxFkXhXBs/"
            + "sgFjhG7GGGzweDpGUsr22lQU9dLYAi3SgReVnkWH5W0eS4pl5/q0LKuQMPVAnhlQcIZ6cEhNSx1I9cqEHTSWnyhL6tdQL1B9Cnxb/lOQuBeteDCnSnl9pgq1JZPprAxT8NhKinVVe7osUxlF26f+DOpCmtO9k1Ds1E1sdRXGrbV1xZqQfKQq"
            + "hRq2KMgY/tL3fRNUYAtzMGk2OCsJISE9FMataCOsx/YoQwSVkr2B+AFp5qHU1BSTxrdej2a2mDIoRRY9GEo8+7GGIa1JE6/rAE9BEwvnYw/09NFLnJoejBMNyJZViTgBSxgfjBAQ7HpFzJUZKrsgcLQ7fRryaJNgd4idGFSbzuCXvoRMnUJf"
            + "DrIARrXygVqprsqA0DApCxVr16mYci9AejbKeGLdaY2Y6Jky+lrTTEXBkmNu0WifeFNUvmpTm+Wm1JPXdNyJ5xOVnInMKfF53uqo2FUB8aTgpVZa4tMZpFYSyy5YsuUgJUwFsWpfg0SHMhhbiei4D9uzBb0EeU4shtb9voOZFe5W/GCWkUXk"
            + "lWRbNkmSKnAiWgv/p3CX9xoIIX7QhhOHkxgbEp34AAJVQjNx17F5Ded3rOCWxCYuxH6/DzM3CYnor+uS/Q+HwAGGk4QVaMO4M3TZD62SZmX01dvnQIgzZgEibPWul7uOPtRlER9Zchk2V56qqvrDp8szp+nVWUAcG4KDCaYUxYxmWirq/kzH"
            + "+zcvMu12EhZPIstvuP9VCBqoSin9q3WX5Hme1QpR8Pt7X++DcfrbyD7tfoIwzClkWfY6zY7GzO//oDPW+conWdC2nQ2dl377OJ5KCw0JH/n0XKhkG3isKgaMlqXbb7/VuSfvf+BlJNGaNQtXr/7Cjok98M+tt/6e+e8jDz74H/DEypXvu+mm"
            + "6w4ceApPgigMhJiByyB0VbkgDrnhhms6kz9+4onjz73wxsSmq7ZvW7t2y1rw2n739tztW7fthblE69dctWbNmm3bt3Wrbq7zYbbA595FhwVNVq1alaYHDxx42fhXb7nlw8uWLTt48GCiNC70iScfeuiILYBnkfLeOAL065umnPvTRbsWAxDK"
            + "kD6x0/zL1j2PTRCD79HD+d9TeA/n2kOHX3v1+teW3UDv/zsKvXB1nz772Y96ox5++J+OtSnBxaJojn/3d75HyWz1PH3kqbvpp5tuu3GryUPPF7fOu2cx0WJg1Z/f79/Ycc+1W9yyu3tlODkrO7Jp0+fyqt6xY3/fXY4oOri6StM/sU9/IF76"
            + "cV22d3/LVNd+Zf11Bvjhj3+58/Sv+QVXc33R8JCAAKO24VBL8cdkjXURbLZmtDFG13XQltLUAk6RRaQi4q88xZDgOLQ4HJmgjoh+YyolS3DJMhMBKE6AAdYxMIMdrgGpcN0UKkLtypojHjnQgBv8wEAXEhEz1v0+MAEhBMrgYpPAhHXS76Ga"
            + "xnGaKhe6Z7avu6Xo9Ddv/gtXUwuB1XKo0b/5n+Hzn18UdNiz5/nsFNSgTtBlGV65hNY+/iMaN/UllDmkYOi2qG+qD3dp6dKFevEnVm/e24e+SaK7c6Drr9CzD2y7XaXdtRsO1D3KU5oMk1ma1fSxTfcdTZChycep1l3n44zJOoRr/uu5FStu"
            + "TL3dv//rFKA0MpfB5DMn/mHlyiVWMzyyCdvGhH4fBskkCpGpUv6o23UzC9IZGy/KguiNZ5wL2APL4Wuv7wUe+BnnUOy4hsCEQfoPSI+a2imQpDm+YtvkmTPYiWdRMbTi6ttkVB09ilLgumEgg3MoxuxVKcAUKwAqb4OE+Mq9BUmtn2PaKOm9"
            + "Dgq1Oqo/vWzXyVrBur87Zp+F0xQKW5I9M7/7nb/8R8A1zYdfx7mww3aRLi25IyoNVKWTOdf4MUeJopfm0JFvHnvx25c4Wjzmfjimkt48QEv1Av3WdZuP2Qj4/WTHfp/xNCamNLPSf0fxhKggMUULubOgTp7qF9/70eWHfoZwDLOvKcZfhK2T"
            + "WGVZ8ti8a77x+GkrdVlN+V6GcqwiFzhU2Kp0SgrhVAGbGvQP3a6S9oWkQIh/4EsYmxu/JUs+Vej46KPP1NxEkES7pIS0WAj62OvBhs7AKCUnG9cpRn3EMxyLPxC3qIr1a9dDgZ07d+KXEh0N82NeWCgrKDEoC0gJFOl+v2g6IrgYKaGMGuvG"
            + "YsUD9Z133vzddc/v2HGsr+jOL1z+kll/9z1fOvpLfuPG1f88/6/37n0Z8q9aNf/RBYv27TscgeoZuRI4prRLjad8Bst9xw/o+us/8dXF//a1r514Pz2384sfe9zuW/vHa2vS903c96/37L1r4xHQ+eK6j/zN+K4tW7ZcBgC3Vru6nZoIYr47"
            + "RdaT+oM9c++4444fXntg376jqKE333zlwws27t+/vzZhxYoVL6WHDh48ZsVIsUacwA992rXr4Qf/6Nc3bryytBmQ+N57v+SlTk9M7P7G5375rruu6E29wUXkkcOIXdOiJtYPHfpO075CemxGR3T48PcWXffe5cvfV9cL4NUNmzegkEGBDRs2"
            + "PLnlPTu2XqF9B0Jv3br1dHXmMsk6OGRiYiJyzecOCn9h+N27d9+77dLbbru6VECbCOnxIxTAxY2fmbt8+VWMkNJ7Ipgj+vHJPi3Z/iOS9pkFkpABzkCsKw6/IkcFtDMi9zhlsucnGQMlmhWOYG6c6bUUfS0tfQonAfr+sx+UWjnOe7ghpF/d"
            + "omlw7ACXKznA0L9H+hn9BnrbwLdic+44ERZCgoVPpNJIyBN2DtlBN3r53zIz2xAS6urs9egSKJ/mjhYVYzxvMwMLwjqE6WhdYEnrpc77RZL44ssKyuF5zri3igndOVWj3BthERvRR5mOPFyfd+vcLaN3tHxVb9keGdtpGiOo8wnZCyj2jlkX"
            + "UaBppcUS05l0dE0bfz/3NeoBWe92D/zir3e7AhcL/J/bUozAqunqaSTIm+7wbda73QO/+Ov/twJhkCL/9xLwto2Hau5On4/vfA/opv+TZQbHlQssdf51eIvpQzO6lN8bOtN5p7nDW730f3xUlfYvCmX+MtihZVvTCZiRZ9/kMr0HBMsGrPnI"
            + "r0dk94NudnAU+F8vpYeMaAidTA26SPurZLoxZHThZZV0rTxa9OwBQ7onqiueYw70i42y2sqwN/Lu6Mgoj7ZTmHP/3OwUXlq+nAvgDaVCBBXRI2N8iGmIXisZFzBTxUfUoeQULR/edTmgzH1x4w2ZJXs1oKtIzj84+9ZGGIQw4ik1tEJUqjEG"
            + "z32CTBScvDQYhMGFbBSn/QQX2JrtzQ17aPzAVpcxVeCfcBLncwK+GmO8eGxgIQknMwwhy1trJoHDLZtThDKigxwXNDPjx6tmyssPGs1SJ+w7W1cwZ+Cx++BM1GjvxY6pWKCSdzsNZTcQxQpR7NWeJmFAnMZwWlcRBzyVUxKaVym8s+dhexw5"
            + "hxZsTmy1JJwVrzQGeDPwZVB81gNqxBHDgTWEaxKAJzbUuPzNU9hAjXD2k0avB77SzRmweWHDL1c4LbSYiBlISvAtmeapge3fsmDiFPZvScQbIe6gvIulHA7ncih7nqprSV+OHM/D1EY/E2C+2Z4zQsvBVWKQKjsQUIS2Q0b4r4ntxpupKAJa"
            + "Ya4M3M8whulCzSHOCh5FtolHDfwKAcaqmvRqrMYH/1SGLuyBmpxVysXohmoZtgiP8KEJ78pHohfGsJL1wh6k81ymQ42fRj4bpxlq8kqiduDHBn9MHBD1OeUyioMRgxeGkJ7buMZ5YABZ6+lBz5Z5AXq7iojwHBPa7Zrf88iAlYoZPKg69GeK"
            + "34jkkmVpCflSV0KFeRVP0h8o4WTTFhtrxWdrJ3K2HfPT7cfOeqB/To1h8BujKjXpds/TypZg4ix1EtbphzpJkpOmaLfbnS8bjfsZjxa9DEIyEU7eyg3rQIt4TG2gplQyPQK+PGXIc+BAkAeULREbOgw2wDQJT5GtkZTSgg8DqGg82vgqmLNR"
            + "Jf5vUJ9HD7WvIZ01DCZnmcbh4kmhTniCLTnsz/GzwGgq2nTkoWZeU8rtrJlFFJxCruUZZFQtQcNYUDZD7UwCCijH01l5N2HiMHaGIeQtDWtC7VMaThwEs9QUwl3rccdIlMrEqVItFVQrpMDE2ToC2W0bbBDlEk0irR+UCUcX7YVkIj+YDV1o"
            + "w4VuXWSNPKWoQUgVh1HeHG7Y7fKO4m1ONQ0Yk7wApUKzTrkEagNkKuAvE1MCxMKXHQOgauZC+EwCv682kpGDLqihmUisSNzXUpxVeHMmp8QzKZoxHtFLG8bNLcqY5Xosg0RvNH6rZRSXCrFaNGkIO90g2zt82Sw0JYa7lKQZi4uWeeBesxTP"
            + "wt6GK0nTd0R5GcEuqPj1IdXyLwSMeN9JtGeuaUobWJYCERmdkkEFIBrmCSI/KnREUqlGBpWa26/ope7kjkOoqaypREfVYLga9Arv7GUbZJaWbNDfN1BVSnzP4IoQa1MGhGPTwmgeHMSziqMhqiUHAgdmKYTqhlyDS1LCVEzPXo/29I5rObBF"
            + "y/8HIpHgC//LigJPhSJpaobcPGe8+q7wwP8ABaJoJVjPHJAAAAAASUVORK5CYII=";

    private static final String MPEG2_IL =
            "AAABuiEAAQABwzNnAAABuwAJwzNnACH/4ODmAAAB4AffMQADpeERAANfkQAAAbMEADAj///gGAAAAbUUggABACQAAAG4AAgAQAAAAQAAD//4AAABtY//84AAAAABASN84RgDQhAMAwmgVUNSSswGektKU/IQgop0pTxyN+bbwEJCAFwDsmFE"
            + "0tA1CA1JM2cCuDcTX24YA23waS3A8Mdls1YAxQWUCCAmA7JYBYGBgAclJAr9koIRZDRygwtO4HiWbwgCfz3YDSiaACEAMwG7gUBDAHADUlYDHJuAYANuTSUcSgG4HwQwBXUNvOAFgAsJgA8DGDCb0FkoJLKwGAMpDOkrFcZuBdOdJJSlZI59"
            + "9EAXAGKUEMA0AdhhMQUGoQgYXmJYZiGTMSyyW6OM2/ySRvstOtgSAKABUAYgOixgFCWgaMTgMgO0JQlCc6Eo5aC0fcz7e6pDACAAMAKIyQ0BM2/yMCF/0An/SnnIQhBN6U/jtvcoBggDIAISGkaA7JgaUQigMlIYAP+TCZyiaBhG+PS+3QEf"
            + "kj14CdBK4BcTUDQKBgYUGlDS84BVw0mZAYS9/zurjVOf7xAwmgOyi+VgGIDvY9QaXlgYyRh7jXCCQ4oy8MAzAMyGA7yCaTQLpGDHT+kIxDSUNz/4lMBcByyz2XbxoAZgD4AsALSWEANwCxhhNAyA3GjAGwDZgG4GXASDBrLZq8NDADAAdlIL"
            + "RgM4pIaV3AyUkovfZKCyuMShOY5O3NNvVgYIYIP9YAIwC0EIAgEMAgAEpKQBgAtADoAsALSUcBgAtUNBDAFdQ1rlgJigG5YA3AqWNAQkImhhCDAMlIGAB3wKAU5RDAbIR8el8jo4z9SEqvsyaAGAA8AojFlBhMclFFuBgoISWXkcCgBMVgMo"
            + "36e6UJbLDNl3oE0BCWAxDEhgaUhKOno6E58lCAnE1ulIFv9tgj5zk+1YA/AHQA2KApwCsMCC0lI2JZD6Up6cyEIKSNTxSM92wQQFgBABgDIBYEEsBsxLAYksDLsBgDBLAySwHgx2Wdc4AelEoEEBMhlYsBgQiYGE0MJZaH4Drk0hIKJgGUJ/"
            + "O6v08ZupPXdwlBoAJQA3AyCEAMCGAMAG4zEoBuAHwDYDIw4lAZA+ATOobcQBoAMAECSY4QgILLUhGdKC+jEJsUnEtO2SpKUrUVz7jAHQA5AdgDghcmAJgCgosCuGlEz8rIGhhTgVTkBpToQ2R/0Iyll6AAABAiN8rAHwIYBIYAjABr6sCoHg"
            + "8iVgA+BDAJDAEYANfVgVA8HkS4Egh/9JAVpIt7QAgJABkCOAMgEsAa2wmgOOHEe2WMmgOOHEe2XMGHB98+AhAJ8AqxH9vK2gCoHg8iWe0AVA8HkS+yKJOukBiCGAKkOI+tsJoDjhxHtljJoDjhxHtlwhhwfcYA0BDAHSCP/5wAaIgAAAAQMj"
            + "fNADQA1AoTAKFFFlt8NfDE89P5mrQDMAYgGAFCUBkhjBo1gLBvOYcV7r3oABKCIAOCR/4CYAHfOEIAyDCGQ8/LCen9vh347314IAGoBiTQC8AXgFwBcG4rEzoJqBpW+DWDAGAanL6eh3RnCLedAYgBWANCYTEpLAYtsz8BsQ+f9jAy6wIP6I"
            + "AmBF/0BKAHAdgmgC3vABqCGAaTQSAAwS//UXsb5wBAAIAExNDP+WBUk/KSUOwAKL8/AC8CiAC4BCUGBn/3ISCwLt+/LLxmQpVvyQAWhg8ncgW4AzAMQHQFCUBksYNGsEJ5zDkel6EASgiADgkf+AmAB39IAMAAxAThpNQjlAUbucgsdwRv/L"
            + "2ABWXwEABcQyGU3SUSmyV5YajLZuaPtjAYgCsAuJhMSlJDbZn4GCbz/sYVdUEH9sAZAi/7glACgVBNAEvTgDcEMAwmgkABgl/+ovYXzQCAAfk0mlf9BRJZWSOwD2+fBAA+AQFACkAbEMB2A76SklAISyZsTPsgZiYQkvxuL7unmwAAABBCN6"
            + "EAaghgGk0EgAMEv/1F7G8cANQQwDSaCQAGCX/6i9jftABgCH/0UHkb3WAFIIYCgCcEgAQEv/sq35WvQgCUEQAcEj/wEwAO89ehAEoIgA4JH/gJgAd8SAOgCbgj/+kTXyIIAK4IYDwCcEf/ENBLAGApb2AA3BDAMJoJAAYJf/qL2F48AbghgG"
            + "E0EgAMEv/1F7C+1ANAQ/+SgEYANPfWgBSCGAsAxBIAFBL/6Kt48AbghgGE0EgAMEv/1F7C8eANwQwDCaCQAGCX/6i9hfGAFwIYAvBH/95G18kCACsCGA4AxBH/wJoJYBADqAAAABAADX//uAAAABtYEf84AAAAABASKMKRnywIuYFDjtzN/A"
            + "1AA49YsD8BALOUcOPbbtjtoBqFYDgHIAzAHIA7ATgDsBPyaTSw0AqGkMsMJiQ0BviEBlLgNihqHbMU3wzMEYrIVAUATAMCEAmIQxCCgM/FZJeKJXDQMb4DPGc8J48kpX39RgBsRVYObnfPAH56gF5/O3gcP/zWWMfQDUDgUt1M3Z4HT/8B7E"
            + "UB8QcKrMAB+R4Dh4gwcOwcabDw4AGTBbwHVBRBcP+N/gDk7hRBO7tA4//5e7u29RgAOB6/85qt+SN4Gn/8DRsDL//ls4g/Nv4Gn/9QHIDYB6pQpjG3gDc8A8WoZoAAABAiKGAAf+AB/4DUjYAAABAyKEgZP/8dAA5I8DGADAQCjh55GdmMqH"
            + "AZf/z/AxgAwNYAJlQ6ADkj6AB3AaIHIAAAHgByIhAAPsMXE+ocBl//P8BuA2KMUrgaZlD4AAAAEEIjehAGoIYBpNBIADBL/9RexvHADUEMA0mgkABgl/+ovY37QAYAh/9FB4ANPdYAVghgKAJwSABAS/+iqN+Vr0IAlBEAHBI/8BMADvPXoQ"
            + "BKCIAOCR/4CYAHfEgDoAm4I//vI2vkQQAVQQwHQE4I/+IaCWAQA6o3sABuCGAYTQSAAwS//UXsLx4A3BDAMJoJAAYJf/qL2F9qAaAh/8lAIwAae+tACkEMBYBiCQAKCX/0VRvHgDcEMAwmgkABgl/+ovYXjwBuCGAYTQSAAwS//UXsL4wAuB"
            + "DAF4I//vI2vkgQAVgQwHAGII/+BNBLAIAdQAAAEAAF//+7gAAAG1gRMzgAAAAAEBIuYESltzoA3lgPgav/4B0AXEwsCgBkQgwBiWAWgJ0EwhFBoaBkmluWhACkN3LYkj0o3SSe3JMTQHaUBoFUlkxBKIQ0voKGIQ2TwhDY5gFahB1cyYOQAJ"
            + "FgcgAa5iYAPgAfQDIjgG8Dz//AdqsAAAAQIjX62akdbIAAABAyLnQNX/959Ayf/1X59Ayf/wAAABBCLgLcwEAHcAbghgHkMEgAQEv/sMgQAiABMCJ/uCQAMCZ/1AgA7gDcEMA8hgkACAl/9hkCAEQAJgRP9wSABgTP+oEADYsEP/QhAjgCAA"
            + "yDYEAC4ED4gEP/cEgBgAyBL/mAY1wF+tjgFtNYL4LyBABQAHIIYBxDBIAFBL/7DIEAGAATAif7gkADAmf9U1AzgZmAgAYAOgQwDgB+CQAWCX/2mBAAwAHAIf+RCBI/7BLAFDYED9AAbghgHAVBIAEBL/6DIEADAAcAh/5EIEj/sEsAUNgBSW"
            + "A4AQgIwSwBwyBA+1BABWBDBdAEYJH7gJYCJUAAABAACf//u4AAABtYETM4AAAAABASLmYcOPA1OAdwC4Gr/+AWA0f/0Uhn/fp/SwFy1blvvkEjBCgGt/uzHZjMOYSetfA5XMmDkACRYHIAGuYmAD4AH0AyI4BvA8//wHarAAAAECI1+tmpHW"
            + "yAAAAQMi50DV//efQMn/9V+fQMn/8AAAAQQi4C3MBAB3AG4IYB5DBIAEBL/7DIEAIgATAif7gkADAmf9QIAO4A3BDAPIYJAAgJf/YZAgBEACYET/cEgAYEz/qBAA2LBD/0IQI4AgAMg2BAAuBA+IBD/3BIAYAMgS/5gGNcBfrY4BbWsH8HzA"
            + "QAYwByCGAcQwSABQS/+wyBACMIQHw4AGcCADIAOQQwDiGCQAKCX/2GQIARhCNDiLAgAmAMAQ/+igEYJYAfgKACkEMBMBOCQAMCX/uTKagZBeBkFzAQAMAHQIYBwA/BIALBL/7TAgAYADgEP/IhAkf9glgChsCB+gANwQwDgKgkACAl/9BkCA"
            + "BgAOAQ/8iECR/2CWAKGwApLAcAIQEYJYA4ZAgfaggArAhgugCMEj9wEsBEqAAAABAAFX//uAAAABtYEf84AAAAABASKAoUfAG9t18QODg6wMhiihjFgTcs1IJIAYoYebQzkkaEOzKNbYB6vsfz1VEwcgASLA5AA1CYAPgAfQDIjgG8Dz//Ad"
            + "psAAAAECIm0bAAABAyKoGr/+qgZP/5ogDJ//Ayf/wAAAAQQiN6EAaghgGk0EgAMEv/1F7G8cANQQwDSaCQAGCX/6i9jftABgCH/0UHgA091gBWCGAoAnBIAEBL/6Ko35WvQgCUEQAcEj/wEwAO89ehAEoIgA4JH/gJgAd8SAOgCbgj/+8ja+"
            + "RBABVBDAdATgj/4hoJYBADqjewAG4IYBhNBIADBL/9RewvHgDcEMAwmgkABgl/+ovYX2oBoCH/yUAjABp760AKQQwFgGIJAAoJf/RVG8eANwQwDCaCQAGCX/6i9hePAG4IYBhNBIADBL/9RewvjAC4EMAXgj/+8ja+SBABWBDAcAYgj/4E0E"
            + "sAgB1AAAAQABH//7uAAAAbWBEzOAAAAAAQEjzx4BdBQt2SQRgHAuAaKIzOAdVXc9Bm//qsAAAAECIq9bNSOtkAAAAQMjz6Is1dzSDV//AAAAAQQi4C3MBAB3AG4IYB5DBIAEBL/7DIEAIgATAif7gkADAmf9QIAO4A3BDAPIYJAAgJf/YZAg"
            + "BEACYET/cEgAYEz/qBAA2LBD/0IQI4AgAMg2BAAuBA+IBD/3BIAYAMgS/5gGNcBfrAB5WsH8HzAQAYwByCGAcQwSABQS/+wyBACMIQHw4AGcCADIAOQQwDiGCQAKCX/2GQIARhCNDiLAgAmAMAQ/+igEYJYAfgKACkEMBMBOCQAMCX/uTKag"
            + "ZBeBkFzAQAMAHQIYBwA/BIALBL/7TAgAYADgEP/IhAkf9glgChsCB+gANwQwDgKgkACAl/9BkCABgAOAQ/8iECR/2CWAKGwApLAcAIQ8EsAcMgQPtgQAVgQwXABGCR+4CWAiiAAAAb4A0g//////////////////////////////////////"
            + "////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////"
            + "/////////////////////////////////////////////////////////////w==";

    private static final String MPEG2_IL_REF =
            "iVBORw0KGgoAAAANSUhEUgAAAEAAAAAwCAIAAAAuKetIAAAACXBIWXMAAAABAAAAAQBPJcTWAAAP00lEQVR4nOVZfbBdVXVfe5999jn3492XAAETh9ER2zJDSlHGsWXEDlO0gg7qUMs/kMHp2BaIThNiDA9ePs2EZEjIkEJaSmsoNg6tjFqp"
            + "toNgW0ihWKcwMmRKZ1pKW0BIQvLuu/d87K/+1j73fUkSomJH253c8+49Z5+11+dvrbW3GBC1e4qmrCFKKQ6R++AkGZKyIl976gW+ra00xqea6opkm3ygMc/3p5JFU0ePqpyUomklcWeRS6SUdVHpdkuIw4JURqkjstRPksR6QcEmpAKFVLaT"
            + "hF5xFAJpUQohalcmlOTUdeQTvEEqD7KqbVeqqiLTeY1IZmbcWnJplapMJZKGUzad5Z6oDpVOO2QMeY9VO9novnPML1ZKFDmWk29ilnVVb7xHwtS2SCk1ZGSiWWBdkS2wniTpG80I4b0nmZLjmwaq8FZAHgmBaeAGGWU55c1ySQpdaDK1cWmz"
            + "EEQ1Dn80aDgHPSfGG5VF2u+njhLKh2PQtW+Fup5ukc5l7nw1qKr2RakxRmnmZQDeQBp2gT5rolx/VPqynLIgZ2i84wYDb+wgzxMoTLCQvwJdelokSMig8Nu7Q2BPyTOEB2sQw1zZbh2bPibTJc6504MqQ9lK0oEZDOm1XtJTHynquhbFmRZq"
            + "77AcRtWQQE+nsLMikVJwgT+urcWwDoOCINQ46cIXCYWuyI0psywr6yqDNSAiuMcVzDgBzTiVpKkilYQQDh+2rRb1eq3hsGi1UtxRQlt2mASsQ+tRualIVOUqvGOJH4F7iAf+sEq/PMZmdAaTO9QZumFdG9gdI01TK9n20Q14wJ7Kw+IZtc0Q"
            + "XBUuDcLr4DpwEivwnhGU5yrJcieEldLWIW9n5aAU4xQqyvuh18sPiRIETy9gGJWKOgv0WihkR/hDvt1u29CwDqX4mgaNKwUfElEYVtwQPzV1IYZOi7o8doTqLMm0SzBfJm2teiRfhSmtNg4SGjDtjGrDGYayIK0UvAK2dqwWCAA39/ARY6ml"
            + "lLZaZKyYsix7vV5h61a3WxRTrIKCTQHuK7ys2LW89cbYXMP1EyGc9wHqwdNEpc56KBuUvQiCnxnEezB1K2sN6zIKJPB0UA+g9W7exXJwEcUmpqIq2PeHw1SPQwClFBRPSsPZvAmSTS8pU2SrlpKq5/rg/t5Nb+fH3oaQXbft5dLTOwPJ/tTT"
            + "Vy0DxVK+AyJ9fN8z8O9/7ZkkS3NRt9tk8AJxfA5KdxYDGN3+iUV5npvL+pj/ga1PaKG+n46D8pO3nA1fyMwYGP3QbUOOVxprq3ZfINCMrg4rtu6SlLIz3XccuX+/5AyWhF6A8Jc9ABSiFoKB6Ou/sTSEowwo8DH8A+k20bbPX10Xj0xsfRFY"
            + "sGn9Wycnf3vz5rvTlFauvLx+4ck9ew7V6sVVqy5Ys2bFnj1/qrWuqwqIe+QIndZh52gCF/OvvvqypP+de+556alnX9q98cLbtu1Yc9Na8Ldz5049/Qe/t/67LaKdt/zqji071k6uragKFkwHKDGRibEG6oc1cL3pxptC2HvHHc85Tdddd+4N"
            + "N9xw5513YiF8CS8/sHfvM2ooCDimg1WUfG2S7OCLy3debOXbnFBf2jx4dfKPv7wpJ1vaZ7+RPkriPFoyRQ9++amDH3nqqitp8WOB8vTCF6trr72g9Mm+fd99bpzR9Qu/RtmRb17yMLkz6HF6319sDGHLLVdskEU2DMXvdta/j2FP+/1by3LT"
            + "b31wU7hiw9vB08/RIxPrVnRqu/W2/U8qBtNH1g1JbRVfPY/ecTZJsefBEC7dsuayMJ0b8eqm7iPvonPfrYyjVpakFSJJCzFMc+CKCRzmyAwxN5Sl5aBnS4c+A7BipxdaKxqW1OvWQHPvk0QDo7Rm4Ox0EaYeGIfEhyzGfl/VsIy1HoQ5j+BP"
            + "PY3AxiNeC8CG2OXXkSatYJgJcHcHYDYGK4FUkirDSccSJxOKdMBiqjqU2gqJrFWBSMLZ8pzwxO3bf6cSr0xMfMXTUtxU6iWAyCVHaNWqc43Ptm9/utsPICdyRPP0fy/rTHzl2aI3Zk8b67o+xHt1OiAGfvEl/8lPXlBdsXzl2t9HDGKM1aW3"
            + "9j3u4T3bVk/p8oYb7wLmIfaVLIM3/1j90tW3Hlxc5VP0HoAS8hL1GLUuPfrQ9ddf5Zy5666/IptRWUkvAbiXv/BP119/OedzeFufhm3KqLAUgx/oAcpwZWQQlt7G1JhA8RLQh5ClRBZTPhiUIal7DRHPAzqriyaD83xM49TrOLghLd7NEOgW"
            + "esIEEE/bku87F6b99Hg6rh2vK1FcOCQWTp3T09TtUlFQYyUYn4MsxToSM11MCUBu62KpY2GJPANI/Zt+/5Xr/yOj3NOv54sPQIakQsjRtxYX39r3LMPtONXat94i6Jls+Eq5CCBA1C2O9fv0PLAjo7Mk+9vj3faBvzz4vQO9in75tOJpqpPQ"
            + "Y9B8Orn0oi3/IsojCV3UVv8AP3W0ZNrptyaPsqOWrTOVer5crlU6npMb0mOnX/TYvf+l2rldcrE741FwmtecRv9myQcefgC5MKBcUr60pXGQCqJXNWohXZqyKxmSY+aTFg4joufhE0uRFookaDu67TXXXOqtvv/+b7RVk6kABqxdGBoZd2Q+"
            + "Y6C+HNZztrERsi+SCYAeWFn5CjLffPNEdSzZvXs3qLLHp2QGJNn7dG1rGLSpiBLHeTEGA8zOYYoYWIxU8rFtx7ZMXvvPG59ZtfHbKBo2rTnvST25bmIDqqANGzYe/Oju7dsPI9g/97ml94wv37v3oVizuWlPtULFWBVD0m+hqSn6zYdoxYoP"
            + "3Tf++P79x5bRE7dOnrd/7L7PrP3MGP3nHTt2PT/5hXVbvgeU2bX+/D9r3X/jphvfKThD1WZxqJbptvGy3Q26H6qPT5y9/qb1z33i7u3b/7Zj6dOfftd9b9u6a9cuJ/Tq1asPjv/Jnj0HOZEh/QIEgDkQ5tZb/2j/hot3rn+vNwXkm5jYYDlJ"
            + "i8nJyT/cPnbzzWdZQIpzt9/+EMK08T2Me+99uO2IbVFzEgDA7N//11s/fPqnPrWM+mciElavXS1iaYcvf7/lwp2b392Lhd5n132W41UxwnQp2fz5zSga4PEFFYhMLfS2bds27OisXn1BOmRjI42I+CK+fHDFWStXnqvAvWCPHTDMBUJb8OFb"
            + "HgNMiVi2acZMf+C9yLN0/tf7jKOiqceQdLlgghiHteQg01Eaw+XakTYdIbrmm4fx/cDf/Xx8YQyfw8R4v2yS5yiusb2kDvznHAP0VdP0C4HDlRdAsaxE9mJYAjGWP6jZb0WM2bHzZ6p+OudrcO+WouMNcdy7P5Xj+AKEKMOMg3DAxJgZJZ1T"
            + "GP5UJoWFK8DH5t153RAznC2kv0CAMDNt/nXu6Qz3DEezZH8MY4kFWpqTR8xbWbzRAgsESOZojWg3eNW0IWHGAvPNcAKTNG+c3A5ynr5lw3dzB1cEph/Rn5mzYCF5fAFmx/+iBebR//Et4OZojWgk8YtfqMxTsMCpxMB8qgtWiNWNkCP7zyxw"
            + "KjEwO35WUaiJARflTF4XA6eELKNxSjEwb478gWcj3ONuc+bWjxADPxPjhDHQ6CCbFwNvdh7wYW7BH8wDMv5nX5jV5f+LPND8cPPygP8J5gE6SR5otMcf/9OeB95UC8xqbNaXZjX5E8gDJxxhbn06QdT9X8oDzTYHuryaW0UWKKUw3ho7UvSV"
            + "oGGwCUpyR2lCFfcHKR1FJ899nQhWSG7JSlFnOYnYe/KWJihEBbnAT3mzDiO0+SIP8VPH+cbRtEJHTspxvwlA8oa6KSb7l3PK+xLU0awvZguY76PRFoZ3zoJqWtzIu+EeQ6EhV55dJY2tGcjhzlTRl802hOMrb8Y3RvE+6fEudLCee11Ri5RV"
            + "MGqXaeG1WYc3JQRv1+Dq+GrJCq7VPFoZGQMXfbOPbXLwYTF1Y1tjS18Gbu+i/JIHix2vIwFCbIxShhfenEUFOIScJpwW9QdTSEta8ClJ0A5SaZkkMinQGVmvVVKDgbwF+UQ5zeclOZPTEdl9XGWY8l5Gm7ipHzbRJFkNwaeRgcyBICjxLuIg"
            + "5RYtA5d9i7VMFrRkteQJGFAJhNVDZquKJ0A+2pnibs8oBvgwRKhSAShNUicluWxWTujT8o9aQH4nxvJg0RU7dri6DnxkEDu+aCMhRvlOxDFnB5pnmua7iKwwTAbem4WNPO9YtRPt41FQPNcJvBeNXjvhvpktEPmtwQZWSfiH4o0sFzJ2WTs2"
            + "YHVV5Go4UsrHB2e7HBZXrQo6lpEBOUxdYQV070s+ELJ2KWaUNJWx8pO5xhga5o34gg9QPCVwbq9CBxx3iS0zHVg0S8YJvxQ+QP4VOQ22htRGR9/Snao2yyCDragD+1YUncfouO3ZYjdOB55GQUtFW6uq5gMtFWMg481K1iXvTZJRCm27Zzdi"
            + "t0VEp3iUtlpG8HYZdOD43gwm0Az6ypljN9H4D4Js9pCG4I1gwgeLSyYyeHAItedTOZfyNojIs9zzblHc73ZuNiGw7ps/8Q4CGGzTn9eOj9rm4evAuIQ3rmtwpr8q+aDRVTCkC0NEowkFZi+NPrOvlryeSKIF2C9t9FFV1LxQ79t8dcy3VdGP"
            + "bdSlH8Ixeg4P5N2BA0iHiCUEnBHwJo7anDEk+RIfAdaND+pGNcxzTaNYbc678pgdqlkBRGSuOQ/kTWcJULWgBk/DM7SDCEhWl4sbpiE664yXJzI0Sp69M8pGcfZcbcBnIpYPW0U+A1zNgKCWj6GMseXA28VgQ2V03KGOxgfjFYdR0w8cjVK2"
            + "argldSnzDKIZAhf3jKV2sNY6n0rn/DHJVsuCFFKYqHsTD1SbwO2MDuT4ksbC0wQ+Txl13gk7WC2M96HlOZoZq2AlidgrdYw4cgKalS3WYxVfa0WShWxFEvNQ6EQjzDoVI6076dwfZczVV/Nalx9qqLGKDd14f8NgLzpXiHWgS2revOYDy5DG"
            + "+BsizSqs55taNVYdvO3aYH/mFc1UIj56fOO0daOIOKeI55Yk+JgjdeMugh6srEWHscWLaI3GTuzSDeUGHuI+PyVxb9jJEQqdQDeRD+ebjiI0B6Vv8mA8CY3uxfHqtubpyddVDV9llFLHqf2IfuMcFDTUGVxeeYmrTcawRu6mOCckHANwaayA"
            + "YBEM9Twi2FA7JgIXLVA3ulRRd40yo7MgzTdnK457sUbnTT9g5YwFpnRkJT42DSaPWugGizW9YQwAmJvM2kDNySf/sKPpYOYs8Lp9xSajn5wI6gw+D0x9g6osWR5PYQdRtHFrGAxGwMGZtQSioB5DHaqcQxEgqFXO1d9VZhrWaCYrN0PbWHHM"
            + "W1jGXyheYIA0otBMFuJKqYrJcZGJhCAg79PFt2XTuzG3mWfUegMLnGSz9c0Zc9tWCzTt/ezjN7DA/wDSg4UY5OGpLwAAAABJRU5ErkJggg==";

    static void jalankan() throws Exception {
        ujiFixture(RV20, RV20_REF, "rv20 aic/modquant/deblock");
        ujiFixture(MPEG2_IL, MPEG2_IL_REF,
                "mpeg2 interlace field");
        ujiModeMpeg2();
        ujiObmc();
        ujiSprite();
        ujiDualDan16x8();
        ujiDirectFieldLewat();
    }

    private static byte[] b64(String s) {
        return Base64.getDecoder().decode(s);
    }

    private static double psnr(MesinGambarFormat.Gambar g,
            MesinGambarFormat.Gambar ref) {
        double mse = 0;
        for (int i = 0; i < g.argb.length; i++) {
            int dr = ((g.argb[i] >> 16) & 0xFF)
                    - ((ref.argb[i] >> 16) & 0xFF);
            int dg = ((g.argb[i] >> 8) & 0xFF)
                    - ((ref.argb[i] >> 8) & 0xFF);
            int db = (g.argb[i] & 0xFF) - (ref.argb[i] & 0xFF);
            mse += dr * dr + dg * dg + db * db;
        }
        mse /= g.argb.length * 3.0;
        return mse == 0 ? 999 : 10 * Math.log10(255 * 255 / mse);
    }

    private static void ujiFixture(String fixture, String ref,
            String nama) throws Exception {
        File tmp = File.createTempFile("uji-video11", ".bin");
        try {
            Files.write(tmp.toPath(), b64(fixture));
            MesinVideoWadah.Info info = MesinVideoWadah.baca(tmp);
            UjiMesin.cek(info != null
                    && MesinVideoPratinjau.bisaSendiri(info),
                    nama + " terbaca bisa sendiri");
            MesinGambarFormat.Gambar g = MesinVideoPratinjau
                    .bingkaiPada(tmp, info, 500000);
            double p = psnr(g, MesinPng.dekode(b64(ref)));
            UjiMesin.cek(g.lebar == 64 && g.tinggi == 48
                    && p > 40,
                    nama + " PSNR>40 (" + p + ")");
        } finally {
            tmp.delete();
        }
    }

    /** Fixture interlace harus benar-benar memakai prediksi
     *  field; dual-prime/16x8 dibuktikan terpisah di bawah
     *  karena enkoder ffmpeg tidak memilih mode itu di sini. */
    private static void ujiModeMpeg2() throws Exception {
        File tmp = File.createTempFile("uji-video11", ".mpg");
        try {
            Files.write(tmp.toPath(), b64(MPEG2_IL));
            MesinVideoWadah.Info info = MesinVideoWadah.baca(tmp);
            MesinMpeg d = new MesinMpeg(info.lebar, info.tinggi);
            for (MesinVideoWadah.Sampel s : info.video)
                d.dekode(MesinVideoWadah.bacaSampel(tmp, s),
                        s.kunci);
            UjiMesin.cek(d.pakaiField > 0,
                    "mpeg2 prediksi field terpakai ("
                            + d.pakaiField + ")");
        } finally {
            tmp.delete();
        }
    }

    /** OBMC: acuan gradien x, MV sendiri 0, MV tetangga
     *  kanan +2 setengah piksel (=1 piksel). Di (7,3) bobot
     *  sendiri/atas/kanan 5/1/2: (5*28+28+2*32+4)>>3 = 29. */
    private static void ujiObmc() throws Exception {
        MesinMpeg4 m = new MesinMpeg4(32, 32, null);
        m.mulaiBingkai();
        for (int y = 0; y < 32; y++)
            for (int x = 0; x < 32; x++)
                m.refY[y * m.langkahY + x] = (byte) (x * 4);
        System.arraycopy(m.refY, 0, m.curY, 0, m.refY.length);
        for (int i = 0; i < m.mvBlok.length; i++) {
            m.mvBlok[i] = new int[]{0, 0};
            m.mvValidBlok[i] = true;
        }
        // Blok kanan makroblok (0,0) bergerak +1 piksel.
        m.mvBlok[1] = new int[]{2, 0};
        m.obmcMb[0] = true;
        MesinMpeg4Gerak.koreksiObmc(m);
        int biasa = 7 * 4;
        int hasil = m.curY[3 * m.langkahY + 7] & 0xFF;
        UjiMesin.cek(hasil == biasa + 1,
                "obmc bobot tepi kanan (" + hasil + ")");
    }

    /** Sprite statis: bidang sprite lebih besar, potongan
     *  digeser kiri/atas, warp-4 identitas, kecerahan +10. */
    private static void ujiSprite() throws Exception {
        MesinMpeg4 m = new MesinMpeg4(32, 32, null);
        m.mulaiBingkai();
        m.spriteUsage = 1;
        m.spriteKiri = 4;
        m.spriteAtas = 2;
        m.langkahSpriteY = 48;
        m.langkahSpriteC = 24;
        m.spriteY = new byte[48 * 48];
        m.spriteU = new byte[24 * 24];
        m.spriteV = new byte[24 * 24];
        for (int y = 0; y < 48; y++)
            for (int x = 0; x < 48; x++)
                m.spriteY[y * 48 + x] = (byte) (x + y);
        java.util.Arrays.fill(m.spriteU, (byte) 90);
        java.util.Arrays.fill(m.spriteV, (byte) 160);
        m.gmcAfin = new double[]{1, 0, 0, 0, 1, 0};
        m.gmcPerspektif = new double[]{0, 0};
        m.faktorKecerahan = 10;
        MesinMpeg4Gmc.prediksiMb(m, 0, 0);
        int hasil = m.curY[0] & 0xFF;
        UjiMesin.cek(hasil == 4 + 2 + 10
                && (m.curU[0] & 0xFF) == 90
                && (m.curV[0] & 0xFF) == 160,
                "sprite statis warp4 kecerahan (" + hasil + ")");
    }

    /** B interlace makroblok buruk: seletak field dan
     *  not_coded harus direct-field. Acuan maju paritas
     *  genap/ganjil 40/200, acuan mundur 80/160, pilihan
     *  field seletak 1/0 dan MV nol: baris 0 rata-rata
     *  200+80=140, baris 1 rata-rata 40+160=100. Direct
     *  bingkai yang salah memberi 60/180. */
    private static void ujiDirectFieldLewat() throws Exception {
        MesinMpeg4 m = new MesinMpeg4(16, 16, null);
        m.interlace = true;
        m.topFieldFirst = true;
        m.waktuAcuanLama = 0;
        m.waktuVop = 1;
        m.waktuAcuan = 2;
        for (int y = 0; y < 16; y++)
            for (int x = 0; x < 16; x++) {
                m.refMajuY[y * m.langkahY + x] =
                        (byte) (y % 2 == 0 ? 40 : 200);
                m.refY[y * m.langkahY + x] =
                        (byte) (y % 2 == 0 ? 80 : 160);
            }
        m.fieldMbCo = new boolean[]{true};
        m.mvFieldCo = new int[][][]{{{0, 0}, {0, 0}}};
        m.pilihFieldCo = new int[][]{{1, 0}};
        m.lewatiAcuan = new boolean[]{true};
        MesinMpeg4B.dekode(m, new MesinBit(new byte[2]));
        int baris0 = m.curY[0] & 0xFF;
        int baris1 = m.curY[m.langkahY] & 0xFF;
        UjiMesin.cek(baris0 == 140 && baris1 == 100,
                "b interlace direct-field terlewat ("
                        + baris0 + "/" + baris1 + ")");
    }

    /** Dual-prime dan 16x8 field: acuan dua paritas berbeda
     *  nilai; hasil harus mengambil field yang dipilih dan
     *  penghitung mode harus naik. */
    private static void ujiDualDan16x8() {
        MesinMpeg m = new MesinMpeg(32, 32);
        m.strukturGambar = 1; // field atas
        m.tipeGambar = 2; // P: tipe 3 = dual-prime
        m.kini = m.bidangBaru();
        byte[][] acuan = m.bidangBaru();
        for (int y = 0; y < acuan[0].length / m.langkahY; y++)
            for (int x = 0; x < m.langkahY; x++)
                acuan[0][y * m.langkahY + x] =
                        (byte) (y % 2 == 0 ? 40 : 200);
        MesinMpegGerak.Gerak g = new MesinMpegGerak.Gerak();
        g.tipe = 3;
        g.dmv[0] = 0;
        g.dmv[1] = 0;
        try {
            MesinMpegGerak.prediksi(m, acuan, 0, 0, g, 0);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        int dualPertama = m.kini[0][0] & 0xFF;
        // Field pertama: hanya field sejenis acuan.
        m.parsial = m.bidangBaru();
        m.kini = m.bidangBaru();
        try {
            MesinMpegGerak.prediksi(m, acuan, 0, 0, g, 0);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        int dual = m.kini[0][0] & 0xFF;
        UjiMesin.cek(m.pakaiDualPrime == 2 && dualPertama == 40
                && dual > 40 && dual < 200,
                "dual-prime field terpakai (" + dualPertama
                        + "/" + dual + ")");

        m.tipeGambar = 3; // B field: tipe 2 = 16x8
        m.kini = m.bidangBaru();
        g.tipe = 2;
        g.pilihField[0][0] = 1;
        g.pilihField[0][1] = 0;
        try {
            MesinMpegGerak.prediksi(m, acuan, 0, 0, g, 0);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        int atas = m.kini[0][0] & 0xFF;
        int bawah = m.kini[0][16 * m.langkahY] & 0xFF;
        UjiMesin.cek(m.pakai16x8 == 1 && atas == 200
                && bawah == 40,
                "16x8 field terpakai (" + atas + "/" + bawah
                        + ")");
    }
}
