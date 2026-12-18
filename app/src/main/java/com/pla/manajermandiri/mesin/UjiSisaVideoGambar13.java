package com.pla.manajermandiri.mesin;

import java.util.Base64;

/**
 * Uji ronde 13: JPEG2000 nyata lawan ffmpeg (abu 9/7, RGB
 * lossless OpenJPEG eksak, TIFF kompresi 34712).
 */
final class UjiSisaVideoGambar13 {
    private UjiSisaVideoGambar13() {}

    private static final String ABU =
            "AAAADGpQICANCocKAAAAFGZ0eXBqcDIgAAAAAGpwMiAAAAAtanAyaAAAABZpaGRyAAAAMAAAAEAAAQgHAAAAAAAPY29scgEAAAAA"
            + "ABEAAAdUanAyY/9P/1EAKQAAAAAAQAAAADAAAAAAAAAAAAAAAQAAAAEAAAAAAAAAAAAAAQcBAf9SAAwAAAABAAYCAgAA/1wAKSJ/"
            + "IH7gfuB+oHbwdvB2wG8AbwBu4GdQZ1BnaFAFUAVQR1fTV9NXYv9kABEAAUxhdmM2Mi4yOC4xMDL/kAAKAAAAAAbRAAH/k8/8AAwG"
            + "vD/AD5wUH7AUA+0CBH8HSQWHwfmDQPwBIH4AYAMS7YxKfgvuLH8HDezD8xCP2EYfmIgS0Nywf95l/2aYgZCq3JG/Ex7YPugLW2Fy"
            + "IVKyH61I6iEQMj1KsMsYf2PlaZt/4/YlscfmcR+ZvD8DEF+5jvVcdAiJJ/qSbVv6uChFn6AkgFSfQhfEgJFpsqh2T8JyLcPGv9ml"
            + "6YU0PJLAdmh8WiFEQ/psHJCc0/TMASqi6uxqqZemzXhBOGJIJtF/424hvqmXJ1BpWXliE3VxVn5MEBhxRrrZGmDLDW4GCyYG65h+"
            + "PmMy7SVYO1WVaUBAFQtfeEACQwMjOroSgkztVUfABdgH8i8c4vZzl5IFk3/PwqafhS8/BwAGUQX13RMOBLmkPbzBbvlX84wpIg6R"
            + "+Gb5tN1/m0QDKx2baIbC1epzhXfcWXswFCQfU7aDjAzXmITYONa09L29tkBrMI6DDHjp4fmRra/RuSeYXIU+AifJ2o8wfQu3UIu+"
            + "hV1TNUE5M1V839RyCLtBiEkibGfvxTJ6XtVuqWhE2Qu4KhtUzOrDQhuS6ielP1OUWpsn3mLZPS6bNRqwTgEasnFrqXhDG8Qlk+OG"
            + "NMXSfDBs3Rt3zzfEJDpxxPzzKtovumf9OZeHpm3wmZklmjMlJ2SrQb2j7GmfRAZXzGlFmHToy3zo1b5WtSLtZlJOs4IKHdl6TbNe"
            + "bLTRD26YTgMHBH2YgjQF9cuOhOIGiqivuM+zM1DB4V6O4P8BFYk+Hpe5CSe005upR3Em5qMyTzbjuZTC97xEGbTvWjQM+16jXPd6"
            + "eXnClc/BJvfZz2V9XwgNwPd7vI7x3Nmyq9SvPPMisHBj/PD7XcvpIKGn4X7mxXETrUhZUbuWusEyZsy9WPnGKChNf/zDNKV06cVc"
            + "LaCpr0uSeEIQyQ17PDfD9mM+CGpz6jpDr856mkbs03/n8Km/hT19pnPqI8/hQn8KMvtJb7SDF9TP+1tnzjo+QSB3bFkJOdD4KIWy"
            + "aWILdZle7wIQLkGBxY8BonYpJaUDOAuftNswLm01IIkloyr49S8ULz2N8xghJN9replM7S04SdBDa8SM9Zqm+SgOP2yT3Yx8yyt0"
            + "sETYrNUe0sWkrSnI8GVHsDgmScMbdWgveP1LWAzgnwGFyYkWL/jjoBEtkoPy0szcgV7KbMpYRR+0Bk4CDcQtRbrCWKo8zzv2pf9F"
            + "a6W+l15/YuhZdrjnMVzNBEgAnBXTD7k1i7AZQgeOMsb+1kEbcZS8qERHx8RcZimbTXZ0CUX+FQ1/okBmO+SfsSG+Mn/ItAvR2nWf"
            + "kZgrdrySs4Ctc7JXmWSz4FfOIXIaBerOzlxrThw4ghXf8Yvb/rxV1aJWBvo6dh4Q39ejkqiJfZMW6cNleUh5PqbaMMM6NH2SmzNw"
            + "p0IEzvJlCIKMxbdivhRiAxw/opmGO6uN9fIg2IuYnlshAnfSaSnNHnRE6CQxblkLGgVcOJIdqHEeaUjW60HFJ8YvCdsZ3FEvxbHR"
            + "rynElIaooCFz9OggBAsxgfjHSIC0L1pfN3s+KPuYXqkLnxba07+Kzi6CDPwvjZSYZb8SHHx+2/bLoj9+ElvDsL8HBAQSzOlOj8Ot"
            + "8jHnBrABQzuUmEfsgvXL4cRjg3sBpWS9DESMcZEG81fkoBesEdLpYEY06wKBa10qf7y3/QgJKIpphdJBUdZIOmjkzrsUmYg/gtEz"
            + "KvNRFIUXH2a6IIdbQXwmw5pwkWmBgFeEBrg8r5KCT6KABetPHWPoB6btjLO86kf7hBQwskvRg0gdJepj9rvu/fbUSGqg2tyn3qi8"
            + "3FG2HKHWzzt5DEv5EkQYjmK0OW+SO9ahKDn/MYfnYhljDqvfcx/q2v05Gw1QO6VvSUOsG93SeSRW+STQSR2HgL+C0Pe1L3M/Qa+T"
            + "YSGz6DJV5+eNgaZvZeDE9/vKb/2r8WEceIgI3knv5IUXH0vqFN4QvpFvM8iPOH/u3cP8I24uOepziP3RXEDwzyjjHspw6t+Ya/qg"
            + "QlaefjcPzcADfDptWrPZesUwd8M8vDrAch9m4dxieU9NV6Fcu8k4MjGeBxdTM/HWiueGSiQ4TdoZh4Tik+Mgae/GguAxUoLjgxSd"
            + "kiydlMbdEaffMLI6tEZY+v7/fy8QZzIH2Hu7hR3y4kU0mSVifGkVCm95E6uDenT8+Ll11CfbVD0O8UumHbEu2Y4aUoMCHbQv8jMS"
            + "CWVjSWbI3DGjYys8PcF9rwl6y1ZjobzAZxxIb7i2HKQVfOPgGhnhpZ++0TrdqDKsshsiuYVgqH7fcIN/daqc1ZDULy3Wm/2tp8ok"
            + "u//Z";

    private static final String ABU_REF =
            "iVBORw0KGgoAAAANSUhEUgAAAEAAAAAwCAAAAACEICPDAAAACXBIWXMAAAAAAAAAAQCEeRdzAAADp0lEQVR4nI1WzW4UMQz2N8oF"
            + "boiXQXDmQukrsHDtVNq/E2LbA53CqbtbqdtzV7wA78AVqWdegYcY49hxJjOdbUm3mUni2J/tz8ngLRMRmJ/J44jBOqBjsjei1wRZ"
            + "4djRcZsGLJK6ShTSDh3HP4r/0J6jKGQecT9sXloVd5sEKIB/q84g/R+ZMNU/kn2iv8l6XPrJjuaXGoqKg86pRu2heBSJNhk7BH2X"
            + "lcqcTqCCAnUT4ISd0JoC94rTqPu1oFZ0BbTmf9xeJTk4pA4I23wUU9EOgbn1XbqVrC1luIkW2ML0kSc0k7WtDGbRKJvmWrqd/Ncc"
            + "uJLnN/pcXTYrWtAai/mGmc3khPf32+0MG9m93U6jTkCAn9EN6vqWa7oNz7lCQ6sKXy4bojXR1XK+Bia0J44dTa83wJRotr2+AJ9T"
            + "U/E5i/VdfQJ5hhZActw4AgtWtKUwUISCNUccHUzxRkjBuqQVxEUsIgiZ2Kc4fpjMVMcmgpAQfI1EkoVTcYKrlk5iEDnnKDeDk/jq"
            + "2TWOtoko8hCLkYkqv0qb1soRS1r0Zn9vtJnZOjvpdsY5ugkEz3Jii+KBxD/hsqgkhDjni0wpiRJVyoMvjaSwobMX88UVlhEFKz/v"
            + "Pk32tCFL4ZZmL5V/RBdn9Q4nuKWT011Q+6umiUSizWIpeSShxp4j5e8mkwlNCdPtNSmh6KKKcJvVqaAXR07rAFW6SijXfgzEGEl4"
            + "93Sv43kvqMQ7WKZvpJgsWrpITlVWzllpGk/YggcrMmgFKRnMBQ0ue8HYlJZuW4mQ+g0ruEwop1ugQfPqtiMnJdmqkD0VnKtWmOhJ"
            + "cuOeO+qsFdoL4YQ3lPtz1WtIepJDLewgOxfgxCne3IWEuGBUbg9igF7HA+APWyhBdqozHdSbfjTQHfBjCLrm6rpojCI4gG8Y7oMt"
            + "9GQe9fYRBQMr4yYHMm4q9HZgRPQJzQEP5w/ByXdYT8FhlCWo9DoSojAi2NkaKnNCFIuBurt1XLKA5RVSErxzYQC/uFi1kjGYL7KA"
            + "NAfuVa5d2f7hkNmbCjbrD8W9xZn+3usHDufPju64KhRwukj0/M/0L/NRJNqPgk5SXMCrPPEubzqCT74p9rw3+/LrJM0F++DyHqUv"
            + "TBlZgs7pEtMPsojA49L75TMFRSTh/tmkPsLgM2hkkO/GAbcMehjZQX6zoEg/FaEsJcPYJKV7if2z1Q/HAaYuiCMa0iSG2IYFl2Pw"
            + "1Ml2SOrBvfCE/CMK/rcNDP0DMHPmOyImKnEAAAAASUVORK5CYII=";

    private static final String RGB =
            "AAAADGpQICANCocKAAAAFGZ0eXBqcDIgAAAAAGpwMiAAAAAtanAyaAAAABZpaGRyAAAAMAAAAEAAAwcHAAAAAAAPY29scgEAAAAA"
            + "ABAAAA9HanAyY/9P/1EALwAAAAAAQAAAADAAAAAAAAAAAAAAAEAAAAAwAAAAAAAAAAAAAwcBAQcBAQcBAf9SAAwAAAABAAUEBAAB"
            + "/1wAE0BASEhQSEhQSEhQSEhQSEhQ/2QAJQABQ3JlYXRlZCBieSBPcGVuSlBFRyB2ZXJzaW9uIDIuNS4w/5AACgAAAAAOwAAB/5PP"
            + "tBQQoEEMp8+0FAjaCilH34AoDCXejZ3H2gsD5AUH1AYMVMZSvwFbDDXFx9oNB84OH2gYBMr0XLA/DCa/Bww/z8AWPtA4/AEAB9Yv"
            + "5t8G/IMEPj6/z8A6fgHR+AgAHSDPaFd3wL0EGsGrxbAM0ixeXnDa8pVqq5A0PwxkvjYx8zrkAlpftaun1B3PwD5+AdH4CAAcPgJj"
            + "PTbHviijzld0Q4sTXkCS/WSKdUbZq4kPnxz4aLRaoDjFcI0lcFv9rj/H2hs/AOh9oYAGxIKKVKXb2UZuiSk/IHiNO1a9uSN9ASU3"
            + "OE8U2mDnzI023Nzho2LPwOJ+BjH4GIAHhhVPEXF7oV+bMFRrIHldhH67K1OPGu1XN4BajXZLHy5LmrpLEzumgaJ/gi/8dfHRys+I"
            + "0SNemRdNHohQTxv8D7ZfyWUuD+A//RUsacdNbymALkRozQskqX9w6e6jyWmomvqmBSSQmncWnYX7rnIN/waPDPzOTLUh0pTPeWxm"
            + "2zYpWq6/r3lynaiF0BV7HWXcoC+LagzD4z5/z8C+fgVw+0rAgAjUyhEuhWtA6pfgcTLudDd6b3ShgvGuVEddhNj+2wAoRMu0H81+"
            + "FCVikS4MUucciuhQ7dajfvHDwD/kGVrG6I7eeN7PnLz7BvQlaPpZW3M2bHI9JnQd2Jk/EDY4UMxVNDM2aLASL2YTwXjaLJYav4cc"
            + "6Sri2Wj9i6Fh+XXZuo9VzW49ncfaSR9pFH4DoAyfvoNIa66bIKXbr2E/Jp3mdi+jC6qe1Da5wzXSEz/BfAKV8BdPISmtulQQmSkl"
            + "sJvAxgXoQN0NAbs6L8/SZqao98sqBS8Swsc8SRv1QEWRKNQKfm3xnkcZDYDo22qulTJ4v8/Cob83mfm7AAZKmCABFsfZO2lO4OG+"
            + "tU5W273fCc6vQgVlUXKwj43kvqkcQmNTuHftsoVXiNKLJkNdSFOhP6BX1g/4u5+rsUxuTlXCMR2TTBdtfeDPp8SKTgwGF13graCh"
            + "LuJM5JARptWA8Gp04OdoZ+/z/AIMi1QPFAT2M8vGTZyDhFstHKDWzq2/GYRRZpWOIWU2sb9lh4skEWd/s5xDnrNsBV9JUpWfWV3p"
            + "LsackNOBVXMSzQyI167RAPdA25Rgk4ROVnNLc6TcPJouIGApAoBrTDRKUtWB+mUawa4eYSmRGvAW+sZV2VllyUt1JzDxaGx9wmJN"
            + "n8GQ1+GbErEzPnhSDkvTuCxP3Ui0wvYSH97x8OpiOR4C51Ry9QBmvHZZv15URqhgHy8s/0dzGPBMxemMv4K/tXpQrAx4RqXXQ9yX"
            + "XyZmdmBF6trU5+uPsmPOSMEjgivfYaCmIlTECwF8rMGEQyYQDe3ZXq+kAsgfajjQ0VIYSl7TFgWF55Oc3750/kZj/y3CbtLnIb+2"
            + "hstwY7uSGnDari/Pwe5+DVH4MYAccmhfEAZSuf4l92W1l+EHgMuOYi7NCdKQk5cAsyZTU7WyTrl3ph/8XIzrTsMsndFucYRd8HPv"
            + "w7+S9TQYcWGsidncgQtF7r98yVCJZhqT9XCIOptsc0eg5G5V3ItoaREC5QNYhWZa0brzUXqnlf8CwnbsQLjSIixEVUAbyGXI9RhZ"
            + "/DNjvY9eGTcMuCWZpJhpJRmyQO+goKCN0OsQNAtBbQBmZycy9EUdNwFrhbM2BztQvQ9t1JkD5Wvqdy88BVL06HuEPfB8AWKfXBBh"
            + "CCQbIzoE8rhngn+Q/09D/wpJ0pbamd1/GdBtPyVyZ9cuj+jnqGfYZfANzosVegD5M5Axm+WTuzNxI7VQlAPluZmy4urubizls7Xq"
            + "MNYpXithM0+/S95ANET3fZeoM8OqxsoE+C3XVyhbG3xeLclKjpuSaHU3f9+WVDefz8F6fgvQ+1WAF/4WhszrhMEnerT++tUUYijg"
            + "euQkC+ETM2WH0a/p1tvYPKqtjlpaNiDTWhWRSGkSUTblfrDEL42Xq+DlqJJ/Y52KpRWLkq0NYE4klOCkipRHqpwIxd/ggr16TCWE"
            + "Dw99s3Rq3yw4ecC8z2rTcBMaCPhHY02wtgvckwRd1bWdGc/bSleQ+VTMti3leh4/Tl7KuSgNlOrqlTHX/ul29jHr2DZIaSyZhcq7"
            + "IdwNWAYLdHvy35Q+kVRuJCjSBtMe43UVRG+JnS/uBlt2wJBPh23DZPRsOBdYX7BDkdPxyzTAZUJM3JT8PXXboE4SUXcAbzr4z+fn"
            + "owA3+q1m4GTmTjkekzBwvmyMRowx6rCpV/2jUuKhn8/DUOfhfkfhbAAsgWfoJWzXI3BQqAU0fxmbPMienD2bSHksENTJ7UT+h2oH"
            + "k/Qp3x7eLLAIVryfjcfHZkvm95/gsP1exGTjIEJX92QBygpoVg0KDolFmkTq/jcofTr6L6LGWn4aARMdeA9eeifsh4OR+lXuL9g5"
            + "OArMZ+fBY+r+gCThyOy2lXdlpINHnaayuLnrkx5qT1412+q2LhSxkkqqIQEEk70yjpXHBaMSH1alwDxQrUF74GHyXqDDy8Pl3jhn"
            + "C5Wgle3KOtryu8T4Z8L7Czv8+ZTevkfhH1OiB5ZiyJD7VxfYJJbUoMKRF3KWrDCUWM1VOVl532lQAXLlGUzIPje3pdFm/y/DKHpu"
            + "88ilw7CuhZwhWEiO2a/4kFx/tRqJhb1887sz1YyK7wL2cPVIoNQwJdA04yvdJLp1zaFHzaDDrkj+b5vm+fOSa5DmSQv3yR7XxX43"
            + "0JFVy+kqNybVnUuJKpZJaD29roej8rTurMHOTAv7CwYQS7a0KPyAWxKbaavGkC6eF7cIlnJLb7B5GVPFwBrze9d1qi3wDA1eu/px"
            + "82iV4ezh+DpR0qiKVViuby/CIpddwOhGUAboZd2krNUKsa+MquYWJNoUyN2XPDr4Bl/v1jw4XD+NX70gjebPX/xT5D2DwjLM2ea/"
            + "5BSyD1In3ba9LINqmVy/bqchJLySjArbVwshbnM5ARctEyuoZIlBHi+wAqfnzoVsrS14YRJ8NBquCXiW2I/OXPgZeeXmhNA/IP8A"
            + "3j9Zvm23+8DpWzYlBEG5R4E00kJj/PWrRARW3EABCTIJ1rk253/81PZZBxT42U+8n7axfKpbOS/uzJ+JOyA9iqVu/PUQtJMEA6WU"
            + "vM3LRl3Pi+M9G/9LX9KPVwnHZaui8G5CBGi/1QRTejmLHNHVyvybX55WZPzkEwiEBNXchARG+2kE/JCtkepMbzrMfpWcohttORH7"
            + "iuV2klP2Y2wl8Pg1fpcwzJZTDKWK3IPtJLzdybEBclXHsES0sJNPv1PB5B2ARE6DpFxW1gRiUnvsmU4w1dHtMjmtdr0Cn/8GQAbg"
            + "p8kFrj5Kgc/DQifha0PtrQAr2MOJGBtXMY1IXfQq4AO1Ohpb924s7E+UiPj1qKDj8f3sHBI4fZiAYcAJjepjMDSeLDLn0h6smsZ/"
            + "aEGaeWdkTvrkYvk7JKVb1EH9pPY5AtbNgUgrOy7UhzL+Ub4mAa56gR0mXlmAyNHUVspEbLTiCDNTmolrW9Y7AxrgtdCJRQRUUT6Z"
            + "Eq+zNilrXYnpiAiNQUvfO6G2w2LH6qT94uIKlrOr1UN1bjMWz8j1deGGznRHTfAwbmfx53YQDPcdhGOTy1TJKpJDfyOf3EZ01lqp"
            + "i3DFBoijAvS08GkQjKBcLrN6OPVdEAKR7rP+BtbxKt55tvrBHRnF7AU9K7GioCSLokjttMw/CX+Q57lopg9LMBv/XKpzixabjm9A"
            + "rc+ALU0WrnNbKj7T0pFFSjpkOMj3pDO2p7UrfdVFSRP3/Jv9s+6GnATM9oFvBmhDK9AhGjzHBXSp1ZRhaiLM7nTvvNGs3/z+iSjA"
            + "LRDhtddqTrFfT9iBpHjs2Mcy4dYCtX2Uf/7tPCCl9iJmYofEJLC6Y1mUVNrB+WYGdjSbm3UkBGRF2uZsyVHxu64hn/L8+4sg8D8T"
            + "Sx2Dx6Bl52TDCjrzUxqolG3l1fRUJbh5eU1WuNLQED+mgrwBqBFgbnraE3ZHHr1D3nv6Y3yfik7lv5cU6UkP80Gsrq3WdBGCV4pF"
            + "C6ynkBHia+lYEK/c3y42y/Kl/kzexbuV0/OLgMClM9Akjkj2q4le5lh/EryXpPKZe3wTdb0sNy1oA7ZPcFjvZGBNQhAydinzZrMn"
            + "Devzlx5vdLMyhwHeF2BxV+qP13yqQqqLmMAOp/nl97VQJ7VfgIu9htpFratW4a49+Nl1PxZv/mg2BYhP994g8DsIEt0hhdGfZ3pP"
            + "z8Lcn4WfH4VeIkQfQWt6tpyD1c7W4GsHq2NpOkaA3LoouvDIpUE/rFUvTTMAMIMc2Jlqsfr1Gd20QqUXQW2tpdVTOo67q6I9Jrez"
            + "W9JqoNMVXpCdbkP4hF96Zitdr5OI9h5dWEkS/fDTWKcm8exgzXhqlOd2zcbSP8r2+yhNVhHGSWYDVgI5HD1PiRZ1yjMIvRZEFpa8"
            + "InGI2622qy2RA94jGRZ2R8XBy3IULouZnV9r3O0xH90WF8YpBAH4KDDfgx6A1LIjPqDSNLGzU7AadeXVghgtaZazFdwewV3u4OJ4"
            + "LOxDvwQxCbpYzmYhtjZKvOM9CzVpu/mhviJNRGt8NScGgbp6JkMpLvXpacEyPWIXENIsGfPAhQpanzncf7711LPSb96IYwAwP/uI"
            + "Cd1D/3eTSQYD2hPPZ3Bq8Tw369U/fO3m7NZU24t2KqqiA49ZrAFeZM3zJMiBp8w5y+l+inFNqKU/4oyxWvQmV2AZB84HPke+UJR6"
            + "v1kO4d/Dl+m40aTrsdRwP4Zct9dZJB2F1bNvUExFJ06uWCoVIxCEkuqnSMO/cNOEEyBeRKTHOW3dvCK8NHEBbZqzM1gKvjq/uIGk"
            + "B+8JjQODC310qxesnydi1uow3hf4dtLGgVl7Z/+C8w9vKyy5c1V+bcx2b8zLwbvDBNQm3D1QwRKB3mFOiCVVhrxSXJWNq9EHHaJF"
            + "udUmIW4Vxfx8XsdJN+4Zb1EeupEebM3TnNYhYwdnAYkm7il9p3KrDUyVxLT4YZokCcNVhxzyBQnOB105LbhG9gd2mPZ8OmHi94qL"
            + "kXoWwPVuNwTA/3//2Q==";

    private static final String RGB_REF =
            "iVBORw0KGgoAAAANSUhEUgAAAEAAAAAwCAIAAAAuKetIAAAACXBIWXMAAAAAAAAAAQCEeRdzAAADkklEQVR4nO1Zb0hTURz9OYVE"
            + "KiPSKSpGooUfioVRFG4aKOrAjDJBMgb2oVgwkAjEetueimQw2IdhH6ykoNAsKTPFQKcjKBJMCYn1V0JSg8iiMNLZ795rd29zPoOC"
            + "l+sdxuXcc//snnvvzhu8CCv4IBQE0HAeGbrLIuYX5Foj5QdT+EBuCs2CRqY1asXZ/3EsGrgCOUEN/dJKcGMAcmRPYIXBFAbZEwBD"
            + "hExjuJzA6kV4GYiHYSzv2dKwjIZULCts41imfSGtPeVJvGfB9QksX60LPWnCd1I6S7RYzud9w3K38Jy3Pha3cf5L14WcZyOMYOk1"
            + "JnOl6OYU5/dLtcEGEA11DTDXXG17GgNQb0uttx+vsTajXlV1BCYfOhwTlCdh1eFoC718CpMpHz6NtLRMDXmnnGKWs9FpOWMhrhqd"
            + "MNtkEYYIl+jLQTgrAFx2ucaQm82ZZrPZ5XJRbobpdtSjWN6zzHFbAX6cyrEvDi62jbutzXestPKyTYOd0glt6pzw5badLAYNHaab"
            + "weVuR9LSMjocS5TWQoCpXkMfgBY8Xv1tAXzWykNsnq+VGrseAD/AdQP9xi3gEc4dQyLWXn0N2Ug6rJ8BTmu69LCZ9Hd2gS9XtBjp"
            + "PG9FTT/Rw+s3wJBKLs9+JDW2Pqme/x4vzx4kDscjqY67PtwxSlhswDzsZGaLMi3VF6X6Lhh0NpxAEqTjrptq31CaLdULPgyazYeR"
            + "uFztS/VwPAHMnaOBe8/Qmwi9N+jeJwboLHMYJtf4OTsZj2cDvfGDXH8C+r3VY5QG6CxzGD7CDs574vQ9bdOExQX0Z/rfOQGSOeRH"
            + "3PuH89DMAbFO/P0hAQYO2AFz867tQQ2Nf4zRZxF5GKNjOhKjL9b6Y7QpYR+J0WWeA2XdxFJrIYnROLzxYtat6Es8Rt+J/hhletoy"
            + "iztoX4+WvEZ/jDrjBR6jXiON0aAxuNxrGP+2VF5lBJebX47xn8Sr0lFL9x4VXYnWZNJWzKVglYc9EnyQ4dJ5VTpq6d6jcuF8Mi6d"
            + "VdnqGTGWalEPMDBDy2K6/VKwJ25654Rfkuy99N5LlbJu8tT0eLZSbSdvTRGkfYmeRv+NSu89A1MyuiT/RmM2cZrRRcpwTKHVBdWA"
            + "0lANKA3VgNJQDSgN1YDSUA0oDdWA0lANKA3VgNIIFwP9sp0i3XKt7hXeUsoOphiQf0s58D+8pVy9UA0oDdWA0lANKI1Vb+AnVQdA"
            + "gm5kZXsAAAAASUVORK5CYII=";

    private static final String TIFF =
            "SUkqAAgAAAAKAAABBAABAAAAQAAAAAEBBAABAAAAMAAAAAIBAwADAAAAhgAAAAMBAwABAAAAmIcAAAYBAwABAAAAAgAAABEBBAAB"
            + "AAAAjAAAABUBAwABAAAAAwAAABYBBAABAAAAMAAAABcBBAABAAAAGBQAABwBAwABAAAAAQAAAAAAAAAIAAgACAAAAAAMalAgIA0K"
            + "hwoAAAAUZnR5cGpwMiAAAAAAanAyIAAAAC1qcDJoAAAAFmloZHIAAAAwAAAAQAADCAcAAAAAAA9jb2xyAQAAAAAAEAAAE8tqcDJj"
            + "/0//UQAvAAAAAABAAAAAMAAAAAAAAAAAAAABAAAAAQAAAAAAAAAAAAADBwEBBwEBBwEB/1IADAAAAAEABgICAAD/XAApIn8gfuB+"
            + "4H6gdvB28HbAbwBvAG7gZ1BnUGdoUAVQBVBHV9NX01di/2QAEQABTGF2YzYyLjI4LjEwMv+QAAoAAAAAE0IAAf+Tx/gDCKk/z/wA"
            + "CAXAz/wADAhHP8P5AoP2AoP2Aga7BvkG78D8wKB+YFAH1AIAAwlpBsH7AcH7AUP5AgB5Pwh1BJrH8g8D8AOA+0DADFfFAV/5JwM5"
            + "YwvwNcfyDwPwA4PzAwtZ6hVYsZoL1/EFm2HH8g8H5gcP2BAHnSxq/k9qCFhLAv0Tf8fsJz+RKP2EgBLHfajt0qesqbIC8YdV9Y2E"
            + "UScM4+HYyVRNDj4IxZ7msIyfdiUMZL4zGaCqq7SWK7ThA1t6CvfH7CM/kSj9hIAb6i5D4PtS8CRmRPtjehF9LxNdYi1VBzE/LbuB"
            + "NPcpM5zdTyCoQ82fEA2wqWJkszHafG8o38PzEJ/InD8w8AZf3a0B13fDICCX420NN38geI1Nvd57BlmDZsBmdO3CyIdHFNqBOLWi"
            + "Q6I2FTScN3XXx+Z9P2PI/M5AEXzU8me6klIqo/8xTf45mGty4HtTHNpS7BYU0+JbJMAkfUb4jSVCnhU1OB8aFbZtdyDNW2YNP+YE"
            + "agLC8/AXTR6szgXy6c47WAw/2E5Evv93MIQnkL9tjxA2tTNY9HYg6c/SCAb4pw5/RUftTns7/ZYHk9NHB865h00mCu8tr8gTmzhG"
            + "tvK6NV66/x9ZzXkfJad0Ov9wbxuWU9HGISygwQuvXIkvVW1BHGuSsX+0jifsVa/H5nUfmbQfaYgw9XJtvnlHvKojDMof6PMtIcn2"
            + "dCGMNRrj9X3uZie4hbPJ38G/Clhji6cbp7kbU4vYUKNBnW/WVw6DHJCsJs/AVIINVaiNheOoBD78ysuUWz0XQ6bD3lph/ybqK23i"
            + "58RkHuspo+/3WI8xC7+Lg/jfEC8wr0ZGQfKK5vd2/AuPuQ1OxTa6MvWS0ZhjpLz94KFe/tXe3/eMzOPN+7bCGVdDX8fmYR+ZjD8C"
            + "QCGVY6eoNzGfyB6keid44pbPzprDKPoHjPU6C7wdd46ncWAVbYG5/LdTvwEI7rbdvyv0nnD+yU+eIO6ZGOsNWYSB3myyETsnwx8r"
            + "aMSI7jg64kwL6CNPaHtBh6eA4uC0dW8Sy/5gxyzML6BCrhPcpOZ1Q/7S9nKf5b8LP6U8DU3IxNmQktffnZF+dP350IAGUQYdJd48"
            + "Nx2ujz04gyOjlbaagkIFN7BE61k5zhp835CDoA2wweTX5+K2h8TBdknZv90VAnVfX813gJkvaxEuh8ijdz1Sbe/zBJNb0meOPy9D"
            + "T5QBvok2SlUewaEbKhNn0SKcVct66czwqBq59kk2L5/66pEc8eySKB2jRazejHDAQkE75XAtAQcOGbMvA4Jt5602kQ+4dnE7DHTU"
            + "I5l80QJP4L0xTAMOB9FndQpb23sQZ42ssaF58J33T9QgavL2/KMBE0r1ABvEKlV2ECZgzYgEat5pCASzcQYbc34RsBkVaPGobPnv"
            + "a9KvaCMBPBitvy7I5EhydFPb/sZtNdJmnVrJ9znLh4X8wzFFFb5jDdwzV1vEiwV9tZC1tp5RuSGEPS4KCuAstnS/+/htqIOoMiuC"
            + "aYRX9A+JqpfAOKVguUTUB5Q5SZ7CV08MYDYiVYSfaz0uM9jMQFtVdjutVO/VfnS28GbEJF6nGaPCvSQ/qT6FGlnh7L9Fn4jW8tme"
            + "rl2PF2XpYrH1nUyQroQanBYwKIs4TnJDyVgiArisdStzwKle/XiOtSEE/i8jlup7YoYTDaiiCTbBVZuqXkxYTC84aQpIaFy0gRJG"
            + "wF8xtvNxBSviOuZ0pReDHoOSLlf6J7qhn+Ru0yLvfY4AP9+dUT8KLj7W4I7bXgykui+14/t9R+amkt6d+Mj8A/BOJj2EdEna/wfP"
            + "fd/c0dUnCUlPRoLPpnN6v5LHKja6nClJf3kNBVRhiYa6lKPRenD6e2KP93ilwkwrDtyZkNwUEZjmu5KW74X5vk9nXHMBuRRdIfhH"
            + "MEsYcckzu2fVnSEEr/OiihQSOnTOne/HpRZCXjqMIt6uidEn/3EWqr1Gf8DD8NnjG8FwNfZh823bylYCfxvEPjlIRQVnF8IQaTuE"
            + "sdjshe9RnJlu9pyV1fzezjBE1cSZ8FMnZ0A5gpGHELID0IPTO44lw1Bjd9fDW+IyiDDHls1buE3VgQif/emAcD9GM12RRX/DSMaO"
            + "zYPpasnz+U/JtPxp3bjWwDSed+e/Qq2DsiVbsQR266lNOLrbR59C/Ync/INj29ktEhcZj8PsuFn5UjMJZppHTwoncNH1xhHfcH5m"
            + "laPDhfarI/ou28ahXHy70J/p5jDuXr0kYTqptkUKYQewgaqBfh1urfauJZ707ttMt5Dm30cPAyFL2GEvxrNyIE1togWIEKvNJO7N"
            + "8kWcx43DV3Vvf9+bjPwdo+1TlC5f+9kbs7O8NmcDssLlEWL2sH6gjPq5Jnq1PA4Ncnq1Tzk4IEWDk03i4nqdtqY+PsVcm97zf3Sj"
            + "h5Oz7YxJgzO/8HW+Glm64QiNWDSQOLv1U9L7U7q1QDHs/sKZJwcVjK7kRN+sh452uaRP1YRpM28Pl6kiTy6SFuTY7tGyswGLgaKk"
            + "rranXK5RKrJhB5sLjnWRb85tPx19XG38ahzW4vTVJY0MiITpb4QkQ3IhShCDYxk8zYW4An9z0hWPKBlR9GISDk1YYPTtTrS3XWsr"
            + "dSeAvDte+1kvIBbmPfTHbAwYWe8DBowUPalvvim3sF9ykCtPrS7OYjNtw9JDeQyORJxIem93VPGPbMM2aYBa9CbCeiGCPz9jY80f"
            + "RcJGz1uQUcw8Bj+P93KfjyeJuaf4gKEFFW0MC1tfUD/n8K8/hWH8D/9Arz+FIfwpC+0lvtG8ftd/2vM+cpPnHCyBZ+afKu8BhzLW"
            + "iTAO2MB92bq4G9UprfOclv9zq2lFbQnMs5GVOpGAOaC8Am+DcFQGm6g6TxOCI055RR1Vxn8zN4UyDLSrpNvteo9spKlItECZ/TMj"
            + "N/LlYmL0IMavNUqBx/RjWK7LIBpobzM+0pIBzhylGIsP6fqrQNUfE4Lq/Zgy4E5ErAzTPl5nEeaYSOy3ntOIUskYREXHPYLbJmFv"
            + "ZEiiRhUp1AGveXUsJZnUpbcGZzo+RtnRQyHPK9VmFWxPGVB8c1sndoBNle1MgbLgl6R2OIUIXJZhea8vn2KsIpidXNk9NlBqJ/N8"
            + "HccITte955kWCjo+usbALQ8nM5x5FKRC0lKfimZhLDHrj50afirvKmAeazS86sTJAZC7QvI7/z+wa0tSon4idoIgk8R/F5yYIU1o"
            + "eHCgchCUD93NWyDk0whoJQEbIBl71j94PiZokdBqdjllQZCkE8fywAE9m9sGO/qSEDDUzoN+ak4Wdu3b50qbSX+F7dXbpko2xyfy"
            + "QGvJOx2FzCSf8fwsx/VmhcXNccQstTecw2tpo74mulU65/G269rC9j99vkzTVIViquixwr38QOJv0DPvXRapv912CUVdWTCRNHb8"
            + "E9rB3G2ku972PJYP2n+EHUAMDH6DHMGYQ1RR6Yv9LdBIrgN65ctAnvFpJOkjsNQX3b58ZW2G0BfB1vbSEI6beRDXDtKAbMGA5Yii"
            + "iM8o91vgYPHwlIXr2wTqXx1WX9ky0pwCnxORtWZdvZ96KiuBoEzyOEXnXEnVk8L5FnbVyB17XUgYNHXfV3ySnHk9SXMch+I3y7Pm"
            + "xq1/B0L6aYtgIEjHVM0Ttv8HeoPwhBPJlFfrSe9a9CLb0hWhGcZQDnw/oDPTYc7HOKtbdGPLqbRVbaGLhMo0s7zTAkqBPwBhYnaF"
            + "u9hFixSaR6dXzJLFy0MURybncDVb0umZU2f39XucePuR7qfbhmWR8QUOu+MiDUeSFYnsolwdYy/CX+O5xQmaKTUGGzXWjpmTGJ/N"
            + "i5o5EvB9pIvXo4b7GUls5Dds0gkNFqP3t39BMHyuPo5L6zJE0pLv3y/UFkmecg8zD6LhF3rUfeE/37RltD2Elc3xBlbVWN7Pv27B"
            + "fLS2fYQgNbS1nDTHWf6pqkNtZDh2y2Ex/1S2JWNtx8VJp/vlBMpz3t8ZpAMD1VtS89zUR1sDzuUvZ0OWGBpxyjEDGDK2zJryJpmG"
            + "F5VUVtt5YkY8swRGfWJDofD3SVfE7ChQqfex5RV/A76HRuDWgcC9CJOldbl7UNHf559NijQV4XOxoj2irTD0B94ub1rGyaD8n+sK"
            + "5Ybj0gt85nAVv2c/9zRyE5Wh97MP4ZCoZlqZAEeGdKy9zU75lw/ptD9vkkiMyNINDyMvkDWEThkb29ZBCe0B3GR420DvRbw9sfru"
            + "KwnsCfnfUcXzmF3l7xfGHxqFU4R/LdZEEBjIJRTlZTuTlAPn8Kd/hTH8CX+A3n8Hr+FCX2jl9ovi+pl/a4T5xc+cSCvYvujRlxJJ"
            + "xSF3bAF/9zfjcOHE3ALe0dM1YJsV0Bw/1UOYtZWgDjBiFdlISGQ6Qocr8Jtlj0YeVFRE1RMcn/kMgHMoJUiu1K/Zhz1kyXw6qri9"
            + "ydWVosLIOLoWPLHDifLZhEd/igOHSjnPOEzLb/rsghw1iJfDJcB+CQ0H4ZGgoThPNIH3hPWdZMVlSnK3/zy0ScMpc4YXf/tAHrdF"
            + "ewK5weLUFJNbmGuHZr6zlR8/fyV6DgkAsvC+iZmkaz9GAUbFtPsJehw5AiL/YgzqtmsZkad5sJ8AxQfc8848W65yIXrBeczf2faa"
            + "N5PPEkpQ9aW0Y3A4KAikHvlqk2yF28uKw/uxK1kpIxdS/cSWsOxtXF9AlhBEY7QlmoV/vvDFwjLnIY+j8TlrF39LOcF1odQqFQuT"
            + "P32/OhNUdXj6W2gAPQGMBMCPTronbHB0mvUopju3XlHNmku/mtCF464X20KTJ79VAevU1+ZTBYrH7mBzsHM09397WUDs9Kk872Fu"
            + "RPXn1EVIKBh0oXy87sMUlPi2COSKP1YfBzJrazmsQrjgkgbFhZlhnr6+xJtX8bGNHyYBVd9XEGod9JOm9z3gBsi5ua0Vvzge0yGU"
            + "k1JAQTpRSWO+NkEXyu/9VePSyRNS9ay7Qg5B0nOd/I34Ha+/X2a6IKmHBhrV5s8+Sy4pdjp5PiT/gj7CuI31j45Z4JbLLWlOuN2/"
            + "vrmIjHNgwmWNd66GHnh+Tgyd6dxSLnQ5U9TYRezZT2YOtgsk4Vr0DVnjNl5qMI9OOyHB+YjAgFa2QxPXz5XUakR1OVsYVsvdSrlu"
            + "vz70DGfDsaaNue0YQjhme45L7zJFFp/kut029h+gzm4DBTp4kgxNKllRNyQgxz9L6f7OAj5hrb0jm2iMi2jt5RVnVSPp3x7Jws0m"
            + "TU/UaK5obNPx8n8FHMCBjvXMY6hgCOfk4fji6X9NplT9w8b24HHyx4BlyK22JXbdf6Q+9MXZ0M5XzAc/DL5iOGBDuLsYWXNU1MRt"
            + "WFIo9dFbDWbBImqQNQ8Mr1+TKh37LxBnMgfZrgpWcbAnZlJ3SUj5UdaydUTG09FMcL3/D2+095o3aZ76xf9gtAumely++f9I8Kdh"
            + "MwkSrL/mQWx2LoaTOtaz1wCn9vDzxLbw6a6G0rFQcX86MHV8y482Jy8NZjJxWcXhgLFQi6zhZ/rTFy3ZhFE0VwFoTkJHR4mlOUC/"
            + "1Dbf5/B4vte/4CMPkFZ/BvvtoGD4RL7R/H7Vz9rPPnDQIiJEHzkbEf9DaeNNQ5JQzyxRhy8qYlArHeVUGCPboUy3UB0Klq1HaIMY"
            + "Z+dYEZG6IzSyHkDYFXxx7Vs30XgrwB5z8byifj+KcX1yktH96wmUzfJ1Ny1r/cHNDC9Ae4cP0ISUkaNCOS6yv65TR4U7JGfV7jgz"
            + "mNNeZ3D3XYmVzTRPb59vEUu+Ph75PJ1ue4ELhMc1shHc41pQv13XRxI11Ztq09ZXsgeMIQdxlzGklBAbhabNm1kbuAYwjeSbc5EJ"
            + "9pIj8wkMgPyKD3bAB9uMSFaFughaFtaHth6xqIfnraUTHcFORlxSMalGr4vSwufW58ikz4s21Ap3cE6Cs99HtXdve4BjZBuY9prJ"
            + "rshFVwQwS10258wPkW9eMKvoRV2b6YcfVrCngU6tZuP10PxzqziapGO24NYBb0lStN0jLBvE90gX1kAltO6rpk6Ave85LZz9t5nE"
            + "KVOrgGYRhR9JknN6fgicH5tRC182SPFdWnS1LOTYTp8QAMGe0mrSfxUFI3LoKw9c5CGhniI4VEYp4JgMBFk0p9zN1cqjPIQLqubr"
            + "rl795X7ekFg70nQVST68+ulWLExnmJ91ErUvGeUpO4lqhEzWPrX4dV8AJUvp41l249s16zmG2t6dBj1AGLsEghRgMoGP87PiSL54"
            + "3fnCMbKZHc72xLP8cg5CXllZK2FSykcHGFb9CH2gwE7ADIOkUv8TtAACTzhA4+J31xT8SP9/HwsxvNhtwdJtK41OBNVVDhhL2zBv"
            + "PybDVmKmGHriIUkVXTYGHnMKW7E3B018rG5shXX7D/pMlF2A8rXHTzB6rFQl7Y8ike+yvxBxpVioRgL8bI/1lT651rOA9T8e8VRf"
            + "iB52nqCOgfBL7DXGZ1Lv0HUeGPuaBNNjRtaLidh16S2uYYkNq4ijDR+L6RLb3BkEgq5wpqTMGbG9Hya0ghit+OXINzwPDnJRu7cF"
            + "iG1ATdEDcvC1ikqxWmaXmNft2HfzAUgbYVfBbnyqChv/2Q==";

    private static final String TIFF_REF =
            "iVBORw0KGgoAAAANSUhEUgAAAEAAAAAwCAIAAAAuKetIAAAACXBIWXMAAAAAAAAAAQCEeRdzAAAJZUlEQVR4nLVZfYxdVRGfuXv/"
            + "qPLRREI/rM0aGxD7BxSswWh2u5hQrJuAJIUmKLBa/9DdtVtXgylt31fbVJuw2910C3+0bNFEZQsWxA2FxnbpYlKD4NqYqqsoG5W0"
            + "1KANIaaRvnHOOXM+7n333vfa4sn2vfvOmZkzH78zM+cWy3ABAEEGP9T5k79KEBECkZpqq+tFcoSo//Gi+rpwwU4whaFRj/on8woz"
            + "pESAp0KCkEazAfISqieKKLLSM0Zsl1hpqjO14uI/rRwFuwVbG9W9OAz31VYwI1IGZyBPGPS/LM0I7bKTxDLFZ4GY2CyNQ5fdSvY7"
            + "pt0jzF0JNRL7IXTV095RcSTtEjV9m2dGoy2Kilb8KolAaJ7h1+Z1RaH1mPRdHPApDmTkgImBRIDQLvKjckJgArkvEWuUJvESoYaW"
            + "ZkIbVjTKeb+CeBkDk9SDgBCtWCUg4QH9rSBUF0WManURZZWygsggXIAucSSvv4WCnAKnAE+bfUUfrQYJLWqse/RZlATu0TzkXeUR"
            + "S8oxsZJAft9AqpUJga+IPH8YVIm43UdhSJxlkWSxKSSI3m41G9l4e+1k10gCEngqBE3szglLXACv8dTPK8uYfR6189T9lTle/tg7"
            + "iuPwfUs0FBTz53/0d/58/UqDLGt4JAYuPK+cNnr3wnodLtz+Ls/cWv6jYAvgRO0GNBoi3Fr6g1bkFpLTT+6s8Oc1MMNfs91L0awg"
            + "rDn4lnPo5D0L0R5isgcbd27bCe/t21T5zRUA28vtO6rrN1f288Lg4Do4/fLw8D+Y5tuDiwcH7x0amvAxtW7VyFMh7em5g/4988QT"
            + "Z16ZPTNaW7n7eyMbv7uBqUZ3jUb/2fvN8qtMOFr91MiukYGHBpzH0eRx5fDIHJnyljLA43vGfs+ie3uX9/f1jo3tYeK+/n48e3DP"
            + "2Km4pGN0TEfwpTLhf/u7qoKPO6tzU+X9z5a0cn9+MmKi69Q2jz73Zv22iW/cBdFRRbbiHPX03MgL4wdOzsxXtE9+AeDMC6t+wbHA"
            + "6dmOQyWsl7+6tqyj/O76tmoHQCf/OFSGenn92jKuqrLWtAymS1sfYPbath/8RRHAM+V36vCdtslO+Ggne2f3JNS7ahu7tcvfqEbH"
            + "OqG9M2ZdI0lr5M8ymKwhX2j8TCRJAt0BB4xUqjFAQpDspSqTAaUTaRIMgQOAK3skRyTAjiwRhYXInjqToB117M6Vm21H2lH+HP/Y"
            + "XD6KQU5YfZqB9Gl+Gho64bIdi525Gjb+9KSauNpgUR/9CG8+Rw/23Hi+e/mGTY9ZVCt8rYTjozu/zj8HHn5MeUAMor9SR0/tDY3n"
            + "DtFPuQbXnD3e27eWf46NHQwBe8fZl/r61+oIgCvrLgGIpySp+wlXXSQmFCUSsyY1FKaqoEsuKCnHphfEMCvZ5OyStbiIpCAB+nQs"
            + "xQg1POKgsMn3HNCXK0cllaJvc44shiM/PqFELjZ2iGqLzlt8AZyeRy4TvjYfXj108uVpPhadiMelOyJ4BTo+s+mU3q4DcdpViA/B"
            + "b4nEQW/DCpdnD1/beXjiLSVyQQfBcV3TlF56/p8xJBzgkEam8rkU7IHYUGz5N+ccPoUHxl8E3U7ZY4JWOQmbLbW+fEicJXtBactW"
            + "fqhur/kqFrYXDp8+0mQhpOXdVYEd1a/9rHzk4eoc77mj0v47vH1zZd+pFYz+e/90xS+HVBqlwW8t2bvos8PDE3SloMnWHTQ5dN3z"
            + "8JWe1T9ZM3PgwJlrYXqk+smnP7B/g0qXnEZH/lZ7dKD0a6Ydqa58et6+gYc2LtPl37ca1ot3V+eXtpRmux/fu+cUr/f2Ld+9YOve"
            + "sTFe7Ovrn+1+aozTaGQBaqC8ubzvh5V2Vt2Yzj+N8UOPTKz+0ocHB5forISPDB9E29Aw4/j4iwJp8Qun1BdGvrigp2fh/e8tZeM4"
            + "2RuH88OvajeM1FYap7FVaI8fe7u2vYpm2MK8bXt11/c/0tv/CQMPpb3Wk6tB9z2L+vqXxyQNj5J3Tn/eWZmzjaSM169Sn9c996Z4"
            + "hxW/yuPt9DyHC9W0MC/P8Fj3vALu9PTH9drNzr6lJZcLeNzCD8v0j3/BTSSHV/R/G27iH9dPorkcKNEfvMbxXj+pIh47LfXhtmgk"
            + "f6Z9+6FvDAoktiEzCxHa9sjmbek/QSqINHBhpiepuAJ/nQIiNE1o0A5ZXe2U9NgoQhWNa6eF0zWNph8zVLKv4XettjVO3YPsgY0M"
            + "lI0pifwKWl5k1asjRmSPttku8BrZZtftUgcjW18cQstsBNCnP2ts5ggdAs64dFoB3+GFrZL9JAFb6JykremBVrbwePXslTJfX1fe"
            + "ckQHXsPEdMNT2voGEQmWwCSXHNICASGGwlHklRRlwv+2SkAIA8jSPmvYmp9wT86IC9YCYCQc4hROhcX9kG0bPJuzg2fHkMldcDA3"
            + "/ACFEaAcJCQUTvUhDc+F02Fw0jEqtN2bWQihHMym5Gc6uiEJtAYePzAptxGBYnaTM1Awsl2VSjktjyJySa/ZJJduwOWPwqC4yzG4"
            + "4pfJGhedtOansDWaJoMyUkTLUv9fEbhIBEEBSIpHfLnuy/UW2Y6wqTcT6Tpng1whRRFAn4lbjqitQXmtSFIvyDvybrZBTJqyCYQS"
            + "/VERRfYSNqFoMlrhvPRD7Kt8I3p1w2zu7/ktBIW31UwZ/q1mdtJWHBkRCPuPJscqh8KllYz8kiYMdGlQI0PnBvY4LeNiAp6MkLsG"
            + "5qvZeqrxBYCKdYqdq9zrAkceuVcVjaIdGdq/5C0hiogKmIUMU0th6y4v8sw1TaQ2GO/a6XTLGXZBJrGQvC9xdxBwNV67KTJvW/QV"
            + "Ud7yE/gbXbbjE512upkz7if7Utve2VIC4uwEljTHisteEqyHTTDIC7RkT58emGyhU625bGHevForGiUJhI4WYBOhbaph56DFOlZv"
            + "5HGE2NY2lZXLg5ddgFPmqttwiIzTo6kodwOwEcgOcHCpTy4UCLQk8pYw+38gs4Ukp4s2CdbigryQeqeYR2djnUxJGZetohFQCOIx"
            + "6Ecx+C8nNykGtJTVwjA1Le7Z/AFzToeAfjkdiIJoZLUSF98he/81nu6sS07T1iTtlJAzKSXLgMtpUMOd8+QUys+OJyVREIyMM5AR"
            + "AMrOwuldMYdMapJokqfhxbUCliwjAhkSmoGKwFfL4vE+XOCS21z2jay5Ok0POWU+trjj+3GlbLlDu2SGgvE/h52rUEPjBEgAAAAA"
            + "SUVORK5CYII=";

    static void jalankan() throws Exception {
        uji(ABU, ABU_REF, 40, "jpeg2000 abu 9/7");
        uji(RGB, RGB_REF, 90, "jpeg2000 rgb lossless");
        uji(TIFF, TIFF_REF, 40, "tiff jpeg2000 34712");
    }

    private static void uji(String fixture, String ref,
            double batas, String nama) throws Exception {
        MesinGambarFormat.Gambar g = MesinGambarFormat.dekode(
                Base64.getDecoder().decode(fixture));
        MesinGambarFormat.Gambar r = MesinPng.dekode(
                Base64.getDecoder().decode(ref));
        double mse = 0;
        for (int i = 0; g != null && i < g.argb.length; i++) {
            int dr = ((g.argb[i] >> 16) & 0xFF)
                    - ((r.argb[i] >> 16) & 0xFF);
            int dg = ((g.argb[i] >> 8) & 0xFF)
                    - ((r.argb[i] >> 8) & 0xFF);
            int db = (g.argb[i] & 0xFF) - (r.argb[i] & 0xFF);
            mse += dr * dr + dg * dg + db * db;
        }
        mse = g == null ? 1e9 : mse / (g.argb.length * 3.0);
        double p = mse == 0 ? 999 : 10 * Math.log10(65025 / mse);
        UjiMesin.cek(g != null && g.lebar == 64 && g.tinggi == 48
                && p > batas, nama + " PSNR>" + batas
                + " (" + p + ")");
    }
}
