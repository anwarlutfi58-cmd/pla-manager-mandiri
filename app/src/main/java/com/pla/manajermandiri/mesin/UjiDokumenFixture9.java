package com.pla.manajermandiri.mesin;

/**
 * Fixture nyata sisa27 bagian 1, dibuat alat referensi
 * di /tmp (bukan pustaka aplikasi): JB2 cjb2 DjVuLibre
 * 3.5.28 (Halo 28pt 900x220, halaman besar lossless
 * 850x1100, halaman glyph bervariasi losslevel 100),
 * IW44 c44 (noise warna 160x128 irisan 74+10, warna
 * 200x150 kroma setengah resolusi 100 irisan), dan
 * LZFSE encoder referensi Apple (bvx2) serta varian
 * kepala bvx1 dari payload encoder yang sama; isi LZFSE
 * pola 37 aksara diulang 200 kali. Hash piksel lawan
 * ddjvu dicatat di UjiDokumenSisa27.
 */
final class UjiDokumenFixture9 {
    private UjiDokumenFixture9() {}

    static byte[] jb2Halo28pt() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AAAIuREpWVUlORk8AAAAKA4QA3BgALAEWAVNqYnoAAAIQgCes2bxukV6HCCX0" +
                "0w8wX////4kXXZlwtAGaIVPhV+qEcs/WIFoTYiQx9wQv/dBPyvXE242wHx2ndqT0tg57xjkP" +
                "YK9twawOlh5U37iDxSQVe4IxYZ3fwKZa/UhmS9ym7FhoDGXRp/93fmutxQnHx1Vto+Z9nxRI" +
                "w7yXCSmwKnBV98XL90EM2SjD0/cOip9QfAiIljtos9fACJDsTQLtTHoL68QAjxpdT/Aihgqm" +
                "wxuPuD50MaS1leA2lFpY9ZTiRf51EFnKngJO8Wcz4F37uW28m4uXRr1rs9od8cZJgUu+mqgm" +
                "ZQNbGFaO6SSZPHkgqQmmHpXVjl+gnR8w0sHRb///GNMAqR42Xob+DQmVY0tpYj/BCXv2TTlA" +
                "0kgiXwRb0L/jHoecD0+MTMZ+P5QC5DTa/yRY6mVSiwSdLyzTfo89Rg8buAmpELu/WSYOgE8P" +
                "YMc65RXYPgSAKaQrg+gzf////////9qs7L3uVPlYel8N1rTHNIHpy9r1qxqAntw3inVLti0H" +
                "iuT3gqIfjC10uAjb67NDIuN9Dres3+nRD3Pk7hsSbBqcf6A8ofLEDaEXYTq+6xpw6yQZ9d4e" +
                "9fOuXP1AbDbcQU//9HVTBQMOSmgrC8qXTcQ5Ki4VZPlAkh4ppCckk4ZxDAKEuItEA+durqlL" +
                "2aLc4cNj98AO71s/585CcUkpNfGzBCU7UBRgnlBM");
    }

    static byte[] jb2BesarLossless() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AAAZKREpWVUlORk8AAAAKA1IETBgALAEWAVNqYnoAAAYsgCrOZ2K9U4jPawXn" +
                "L5Mi1Kq6tT3rrH3L/Lu2ANRJWDJKBSSvz0pR88lTVUwOgtvQtPsUD8PpCRy7OSSyOI1MlX2I" +
                "IvM6885FE2k3bm2eHOP3VXrYIMqrJUK/4UB///29NeDO7YWt+hwJfyRrpf11yN0YnL7TNFBg" +
                "vFO1FPBeC7kpZPYt6xZp8SsdDKTPQTcENsMNAMjjlO70gCwBhfn/KnW90N0xq+PaOzFMFzVI" +
                "BKv2VJ/wB0SPAmz4w/alJNJF/9ReAqBPg/S4oc0fLwoOzqtcMwxO2zgBEWGP4aN+acMw4kDR" +
                "/SG/C9ef0EBXmePgAFs91e7DJbeuteagVjhCJsf96ANhVs4mZoNmesr/1Mkl2i/rLGEr2sRo" +
                "6FFuPfcit1gpQedIvaOYM5HTN3k1KXKCVyy5KxQ/ZvN9aj/5hX62cGXUM7plByS0TUlpe3BW" +
                "8oBcjw5BMPd1zOKViFcN5qxUjmB7e1/o29H4MqnXoloJ227ob9R1nXxjT8gk6oN5dNDEMOkw" +
                "X9Sl2Hz7AZF2RRC4PRGLT88JRpvplUyUjnUw3/Fe3lDAGtqVoHNfdmJvXbRd7TrG8ju9cU3h" +
                "zsjez3bpkQsUpZgRsCKmuz/uT7s410MR4PUpxb12PWsFuTuDccgG1q+kQZP9P9GHfjORkQq0" +
                "h1YSR4dXgvLPNrYBqtDH4YwZLYdJQAMUQjst5g3kT5/ZiwHZWNnLMiRx9lNGKyCkcbMIklbV" +
                "XLGa4biu8yGyM3NQLQt0fVIVvAEUOXE0c2Ye8eN1kKyRSvtFmloN8yrYd3HWUJJ4FRReiVgm" +
                "QRVaTmXinDyudr/gcvq0bO0Y28Tx6ywv8OvwnKPWjWefo8JXpH+sNO+U1WofUx75DPa+xYNz" +
                "ahvcvOA0BnadK7o97vqXGPUGHp7P++De7bDcFEjI03fiTAv0tYa2gxOz+h8WngmWXMZ5ll6y" +
                "PGe6yteJvyejbGGgIYIHtLiP+VzTz6w2BwNrnQU9/vCi/dn3d3+cljwYCNDJNPWPGwAw4iUl" +
                "UA0V+Bwm4fULiHdnKx85WmF4tPw/u//whrh3g+6k1baxWHPPxZ18vSEcIZ3RpI+1n36Pzbyq" +
                "TD+MNxfUsP09bIMISsZKnQlMQ+tPvs7xrIxPQoNpABWbqS7Aa4JC3up6vbbXqJu42CJFJnWY" +
                "xTobTb3+jVea0EI0PSOCFhA4u1JgT4DWVXeseX+OBaxI2KlIctkWbzinbBqCpNVekZYg4H6G" +
                "z9H0lrbnqiin2zZS9wqD7xui5SRmmfg5mRKQhL+ovznFS9R+h4OAQgVNHY5EDWkruBp9x2Mf" +
                "jYui0SEbhakE5FqLl5r0/cuAhcYaxZEKGZY0ARyHrUYLPfCZuOpHQNQB4YxAaRFz17mT4+hi" +
                "wCgY19v9cYjv+970+idY6VoG1OldOYq67G1Tww7Ls3xIq56oSFrBM90WnICH00VZo910MBwl" +
                "0Guecm8skICyYLaeu8+kgvfdIn6GwB0BBvHdj1J+ZmILVcogw4MjLzYwmYejlAkHY8Z0SduR" +
                "uA/z9dVxlvHbqAo6s6yJ3/by3QJTug3FKsTH1dRYSYel0CEvbqD363lDidU1v0Rx2UClTgPY" +
                "gf5u5d1PByCDs/4YZfeS70cx+k0pBBDu9kaEYgl5MIAuAwRwuJr6GHJWChTGeB45hwvZyO27" +
                "2Gpmg7caR9U1/3BpR3uZID0yoX+QOegnexhIZWblE9EMADJj99Ji/HMvgJ7IMQEIMSJcNmOw" +
                "YCdMA4sn5XdzWbmBwcLE6lKrMhaQ7bEqsBn/ImHSe38sGFo2Lp5OblgZvuwrlnE8aR9jPPJv" +
                "/Z/XZ7yT3g+vaoI3BdAPV+S3P5K2kGYA1RzGXXslan27Frd+HiDTy7mmsSMtkjiSF052+lL3" +
                "rBeQc9p3gATVS0e5vNnT+ObudI69nIRR3seO4L+NZ/yMOFkPKbLjbnX6h9ng3McNGy/XoDiN" +
                "WQynRgQXuWpZOrP997TIlKJJXQeMgBXJrbh3XUkL/iu1viXfli2nZROgDYZNiQ9D1udQGx7F" +
                "9scqyI/6cE7sP2AmdOM9vszQ+UGO7rwGh+8gQftJ0KUfoeWfcSvwXbRs/V5zU7aRc/gOMmWF" +
                "Iu8=");
    }

    static byte[] jb2LossyNyata() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AAAhiREpWVUlORk8AAAAKA1IETBgALAEWAVNqYnoAAAhEgCrOZ2K9CazPaAPa" +
                "0ermf7envbMQCT2oZW7IBkJxljFquqNQ2SIJWu0aUoaFW40dKYX/61F6kx3Esj6XH/UMMIUJ" +
                "O3b/+yhuLMbyQVCUpzTFkhy47ATvWQPxB/aietmbx7///Ys8oPnR0YkmQKnygOY02ZSilGmq" +
                "XRicvtM0UGC8U7UU8F4LuSa1LRWNFsso6/m45MFWOWFBHNmYjkRkWsbDdXIunTYbv+bQEH6P" +
                "LHBotiorpLmjBodsCxOGkWxTQbmQZ96Rpp29XIO9jZ6LCcaVLo6ZP8Uvb62YoQhxr/vN7382" +
                "gs/6fid0uuD+43vjNmuAhO5bC30uR35kTZv9ZCD99PE6QTipFKhAT3wkyTdwCkP75T1ukNcg" +
                "z+rl5DQyzdqVNWDIx+d4wdJJHFXdmRYp62nJHzLm90+yZMEhkeeqiKNh8lD4VqjsJdnLZGG2" +
                "rSvBFUn+nh8jlzpKWEK0paTlL/d+dI3zJs3UQ96n8/0jcp8rYxYYnlW9dOZRovPwNWowD+jy" +
                "vGRP0WB7zkywDK18P0AzcI5dKrasYxQv1lcDjwlcmoaRZGtfHpYu8nrrJLAIh5aDzyO8vyDp" +
                "2X6o8+x1i6LEReitE8UE1K0QvbM9BxidfIhkIBQGusdHWtXnXtC9M5iuvcOHq5UwbSl74dnM" +
                "Ijx0JgrEzO/ZNo9+Yo1DelbZRx03VaMrAyhYNhR2gSXGhphm4LraDmZcSTrWky3HJJHMtorG" +
                "lOa8M0Qay4zQPG/M1bZsUOIObo8nmE+mZDWKxT29Wac0KcKnZsLlQMHkBk/IauzRqwrkBT93" +
                "TK34ditVmTZgLyuLrGiXLF3t4Tf/v+9/a84rWSs9m0xe/82ROyf8A52M70uKAsB3TxvoDix2" +
                "uOx4HvKOJjajkaiEpq9xYWxE+ITa7dltaSLefTlMdCCUslqKt3jqyghYfVbxxHUWyPQ5CONu" +
                "VNPjdPKZbck+KwAey8zveVb+65+OEBA1UZnl+DYH5DlfAeBXkovcB0AoSclCGdl5jyfB+bUF" +
                "lo/C1YY+66PDjXojkZJoNB9FFnQsor2Nw8WsCdQVvXLQqzvbsmszj2peAELtoaXO5VKHaXmi" +
                "CmznBNEtHZbRctwxzBy4qXan1wrX+p5nr0Lm3hM1+vDqopOIVzpm629KiCL8mnR2/bp2/Qpq" +
                "I4n+Ek8k+J7+LcB0gm6O7oGI7Qm82KgqFy6a5vrSq8hRpfWAyunbVvS64L/mHxjT8uL/MkRJ" +
                "1bLDF8XjUdf7JoLgZvjA27df4IEX/v0wuwN5dkF8garK+PkrDc/QF68PZGbATnjrmIY89Uz8" +
                "j5SNmCC0mOZbO/KrnF8kQ28hoMNU0JSTJzTgWmi5oaOKeOIGr2kvIT8QJiXkB3hQlfhMZMJ1" +
                "oFsPH+OdASTQxbKwGoGj0/z4aB5WcYVQL8TpCTvVB9ujkt/HiUJK//RXgWaieTZyxX23Tnea" +
                "86Pxj19RQAc32hvpkjH/yeqJ1MBFQ69T2rQ007LZpBTXhZII17P7j6HxghHEb1b85MImzR1a" +
                "hd8fRWsc3Fhg4bQKzWzy1kmvbybqEF2iQsP6AIopAZwt45dUs6XABgVEdIA7LsXfXGsyHJOH" +
                "Z7oEFt/PxAH574yyUlx01KMOc6iJAtxcgRK4lsHh4YxDjuE6eKXEOxdw0Cgkr+xHcMXGPssL" +
                "lS2ncWTa6lcMXSgaOfmY5GYaQTsR2M28qfe52i2FHGaJxFktQhaZiD4A/zrl6xHLJH3tU2oF" +
                "lMev4LL9oOvfzsBp8D9FWMHNyCI+48t/cHR6mtur/IQBNqacjuYfjtjNE5S/fs1upYFi3WtU" +
                "c6LPD68BzldsWVNmYdXJ89qCPDBqzBhZY9OCNiaryNIATtCCN4bpXu+HR6tzvKsJSeEE26Hk" +
                "sSa9xXKFGoNK3+OXNL/tT0Xj9QRWXtXOJpevxDq2emnzw4OnpFsACN2tKPHe5xi2c03upg6Z" +
                "albkp50z2T4MTVwRiQbfQ4nXtiFSiMfiKlrEVBcYHqJqisPjspfj/AfovafDe+58OgxZPrcw" +
                "kUe01qlXReWHCbR6QiFjobKadEVst0H20HQmRv3uzBMR2JGopf1RgtA3lTvYGpEt6E2tMvwj" +
                "apsHA+k9m8wKxa7Y89jRdcykbpLEa7v0uIbo3qYyvkbAXTOYD5QZgC1OPtcwmDlIQlJKZfBU" +
                "xhWUeXjHvEeFNa1wOF06HEI2U5pAVN58bn9xKmwB/K2LcI2NjS9LygItAFVt6i3+u+hcZHDz" +
                "mBRZiNoM0OrOkRvZFxuaWYX9SXKnxfSePGuR8kdnMYSXVxwzB1Cu08u+AqWVh66SQ+QSiYyn" +
                "4IBDnzq6XkE+DlZxxjxgknpWWaq4d/KuF/TLXNXWqrXg9/CF6eN1c428tJfHjeIdVZ3Lu42G" +
                "nAtRs6KN0Tfe+qMea93ot7CpzH9zppTds0yTQLHDl6xqx36lByJn8hpBqbhg/obInJfZaqPu" +
                "E1PlHYNJP0wf2RaMY91ae844wY9x++s+5bvaNkSvuA1hsBRi5S/DaIZ+z2LJi5gupeYdsK3j" +
                "Mtg6M7DykQonMuuogQKYzb9Iq4p/43+7XqbdNq+zsu7ubqftlMrRUi5CNd+qXkPDSDjsA4gY" +
                "EmFUISR38JKPZr+PNfjDKKZaurAeI3l02WCg6lsxAtP1YnO75EieTD5IeSKCidaxG5JaPa5S" +
                "viwcpY+zsDevr8i6um5DsfFBaCkHHZZ3WHI1a9r/p6InVV7CdbC4olr53BnCs8wEAiPGFK2F" +
                "lMYRbDOYukKdQoXV4Uvh30wca7oV/WcsYf/7kU3d6ZeR6nFnMeFKxV6GKBOZAWm8SHXs7w==");
    }

    static byte[] iw44Noise() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AACcYREpWVUlORk8AAAAKAKAAgBgAZAAWAUJHNDQAAAtFAEoBAgCgAICK////" +
                "///+DvXMOwp5BvDpHf//9EnjNuJxj4J/FlfzdCTuj+O2xBgt5gv4k3Gb/YEWLo+9eNVORR0R" +
                "aoTpKsI8U+s8GapKIYTXUV3k3w/XJYu/VUhvGU9yVwCo/8u5T+1RAJDuPd+K60hyASJjUAdu" +
                "RbFBVksVHaOAyqcsywLh8kPNtbDM7ZxMv8BzYHCGX7TBQeua/kJL78Bor7xRJanwkg9XFe7p" +
                "lxh13js7MctYo2S2H0PTVPuIfbdrQkIhTeklNjZZnv9tsvh2SWoHZlj3iRBLKNUNCV7ERp9J" +
                "lyR4Sm+Nowy6uzkIBGcQ8CPxHD/N56O2OHfHbTfhCkix0xm/n+xfh3otU0ze7KkRLfrFtEB3" +
                "Hf8pl77q14JJ0zLkzMTbbn6SS38k62OJstdH5SBSQEKhPGs/zPXV3l139ojaQIxjIDN1pxF1" +
                "ASklZ3NJZ5XoIxNmOVxggSnUb6xHOpXI/vhnKRsZ3vbTbYC6e0cet2IUDn5w4YSLQWysKu7U" +
                "Na+hMy2w6VS4qfrW8CBTVz612x8BE2/bfogrKx1J7jneYqs0heHBLp10YtZJ7uI7oinFYnJ2" +
                "TqBRGb4EFmOj5Z9W4k1PMe+Lek0/FUs6TmV1Q9fdt63hRZ6XUFgp3KowS/Ozrpq8i2cUr6Vz" +
                "o+UNNUTFXDOoY41t5stGtjCyGV0WqEBQdKFYkOY5qKl9OQEvKk5jPAPKUryNAtSrAW0BATv0" +
                "VaURrvIClXAZKEArP5gFlcEi3Hg716dGqW9SVo3XMYMrS3KBQIQmy4Km9qRiX3rYTcbrP+Vd" +
                "dH85du4e2/lWT/jhLlNabPapUhUOvBsPWSdHh1c8z+fljE2biANjI51KZt0fAEX1MHZNm+nz" +
                "Vova29NIKMRC/AiMJF92g6v+oMt6359O1Hj38X9A1xrTVhERPnDsTlxzfe5msyDzMBl9rMNZ" +
                "oVCBBwKiObMECVTN49TVqo2+kYRs7JVCTo3whkHHtThiQQfr/bSOhLNRkYPtv170RRqdXFet" +
                "o/W8XwbUKknwucJUvqsff9eqY0Caqc4FWqrsf1uiVKomblDibyYhYFiW3gTnrB8+KyR6AdIY" +
                "lVQSQu/6msr6cJ1rvoqGhrBh5FbB1cLXYtU+0288bXSrOqCYN9mpPphOKgVnvpFZOdZ8kvbR" +
                "+WhoY5loJLlBwY37QKEwIZ8GlsLRzz86lWGbV/NELV1pLBNvQkpAUxK3wLUAsjE5kEKy8dDB" +
                "omSpvyU1twfQ2Cl6qA2/sjByboRI6yTrxr8SCoSoLtyyl/Aqigkw+BdBxRTAfopYpJK1VLHX" +
                "M+y6vjKew4+fRAy15vGcHq9dDGEJfre9BJTjvk4j9OA+zH/cUtHV2de9M6fQLquBINqNFdCE" +
                "vhVx/WGUi0Nsn+lqK9H3BjJbbyG9gi3JShidHr6L4blSg8+GklcFOwtORLFMFtQw0uxRrHTs" +
                "Ls+xZyVssMbeed3VCj3UXosBhgEiyIW/1f+7S9dSloXDUXs9mRKYhht13iWqBS0twGOMciRa" +
                "H8xDbTjR9bNwMpGfWIPQkQv058kiDSSXqW2syXgDCWgKDQnlCrz0y9zkV6EXh4db82fk7cR7" +
                "/+gxc+FEXFCWWAXAw2QIvVcfxEzJ0jLU7pbPl7J2mN00CCjpDbCbLZBLrVqsvXr+JLaMk50w" +
                "dHuFWeNZqQp1+voKJ+AQgUTbLOTxIGtfEY3rrl9raEqjoR3GExt4lzODX4c77A0NCvpzyNKs" +
                "2UVBRF49rY8lSkQVvDbx/NkJNusBmkV9jEzoa2hsGzYICEs0DVzdkn+L060vfm3bNUqfUl5H" +
                "cAv50e2wX0qr9sW7Y5bvspbShSMQeVDb6bm2SoqgcxY3nEOxGaYiycvI/CLgqgE+sL4OA1ze" +
                "wTIyiXimxOi0lfxsZKDc/m0jU/G5O+8yH5gsU7tQgL8XrqUr+A/SUeilnvNxmfXluInxAep+" +
                "35ua8WDsUp9kjyKtWkcUimuf1yl7pqc5q2evUPLbk043DIe4agxpfFl/UmjKIrqmw2H9/gfQ" +
                "W7uTpuMkLNSon8AOAzRFSzphsFBCFj3wqcJXZ70EuOaZPj2Qh8NSCLyEs4s8AvKCaxLZUzkm" +
                "d+IPR/L3Q4CSQCl7iSRNbaL3Ajo5EYQWM4XCheATegMvb2/CAWF3k+35FkJXZSR77Qm023XF" +
                "DJsc0vDmRUN0eGflReddxCPZ+ovhfsi1V+e06ztg+lP6KKtry6IUo4Za4fv7T1uRZCJavnmg" +
                "2kBvL7RDngx7PcXbg0yDjYZSe7DyIxRoqSXtIkeuJIRZfKzdOL8X9xtOyQQvPwa7pzvqDahs" +
                "99rGT73INwz11OFUlHYDS+dWrI574s+RhXPaTM10F0uWie88CrCl5WVnTc8Vt1ORx+R1sO+3" +
                "OxBdkFO72vbb4t1KZMCe+0mHpcp21llNgCmCbFJ8zatlOpfkA1dySQFo+6iEiU4oDTo3uwnx" +
                "Qb64By9+szdLa3LiKvr1uheE0B4VWSOjWhKeI30IXkCANTj2I/FihAz188JHNHMgT9j/5GRI" +
                "szMV3fYONWrRpH7oJV5nZef5KpdDFeajXUijzDe7zZaR0RkoAwEA5SLsk+nTZuMWrlpZDU/5" +
                "lkKwh0aZmHFrU09f6VobGPNtZynlthfo9StQr9OUtEi7KTVJkFFpFpsDFx9aBnqrVPnDJOaA" +
                "xiE5GC3HkYCev4kLuJ/5XnOdXVOv7OXSj74cAJtpcDliT9sfDNl/5oG8DKQZz5FcWJVjs1Yr" +
                "uFTFM0VWVZkOB8S0q3aucsFF9gJ0CNkheUZ4kvm+gbkwqSVYgCzqdJzdMAvUQP5RRsAbIsdi" +
                "fezjHE+ZhaKFRhosVbM2Mh28n5MZV7XcKxHSPRAg1R0VXOXoGlFtHSGj6ASVkauiQ8NyKUEY" +
                "iO5sn8mEjA1fjYA6a2li9u02CBPD3Lpq7ibfSQkzRtMNhD9K7iHKieZqXe7l/bg0MiS4I4yj" +
                "fopC9h1k9zn9Ftg3xPsWr6xKkGOJjd+ANxdckNyZ0y1tuQa+hk7MGwrxUyaJbmL0sI1oSHIZ" +
                "lzMMd7LafbbpF+kN2UgMUZSGp+WZKUgvVEPvPweTOEnJrKnIvwmAg36YHCcDB8MRoxN35T9a" +
                "5Jy7tG9WTxZkv74Lu/vXAJurddc8hAtftsdh+4JC0rrqh4OQ0aZ8jtRZ3ER1evMmsKnmmiXu" +
                "eeU/+p4cJ79E6As6y/QVt22pkGHgYCnVYKMl85y85LuMivGN4X6ffNWZNrijJUbEndyjAKp8" +
                "ruX9CYJ1Ty/KXPK+bjlTtQIgFz3UMLw1+e2A//jL5t47uDKn8iGrJKicQM+7F56bjjEEU5Aj" +
                "0ukBbF28wACHFlPVU9bo50h3HLejqo0jZU18sh2Nri6ojCIaEVXthuPVxv0ozWGVKErrhY9f" +
                "euzhKcTnruOsl3mITo59lREkHfPvdNrqadkl4NdMlPx2PrL7bmzOM1f/nCzos83Trlip2LDr" +
                "5lZnX0P0z0sVY4zyv8B5loz8T1Buq/fDofbUxoYeTPfVRKKQSsC4UwUqkdLvHgMxjTZPDTQ0" +
                "cquIz7+kCRFuuFWheqstJsxpgsThyEtDdE7mr8Fu9qs+ugfQNHjXOsLIIj4ElWo64VXPY03v" +
                "zWRNCLktlbF56pzDPLQUirmMsm9ZFVxP5FUoQo2vAEeR8T8CrmHKgO/H0Mr4vETupI0DBo9z" +
                "nxwDCxiDQLeERiJ5lZfTiWY5N+VyEUuawtiGPWiKM67KtuYmbWnue/1pfc9RH2wYp6ivwDhs" +
                "8qmaDrAFQE1NFZ+JGoAYpWts2LYlyYFiCLb8uoImAVJZPdwH8ze/eApg429ZeywDEB4yz3HN" +
                "E/ayIkqWJftmYr8AQkc0NAAAG6wBChsLgQVUWSIStuAMDsCe2Brg15QXWxXKcSi/r1gG64NC" +
                "vHLMJ2EV0sFyynVtTsZiR1ma7GbmDGNb+urVZwx1MXXGjSuWF2+/DSIavtmJuiGbbTGBdRlx" +
                "5kCupcv6WK4DlYDLj8j4X/Q7i/v3rqeRLTGOYSIsHwkI1O7jQUV5NBwWv3GDO0pn4GhuSvCn" +
                "AAOwZuRF/1O2qWSCPrZHvGagwRwasf2nwAFvjvc7Z4ZrUSiyzBdB4tl5s3JLQrj1XcKo1nLv" +
                "awxBfchCXbdIkBwUch7P87K0CZETcxNlnthJMBOs5OuyQZwTZFZjfZSTpT10pfS6UY15jz4T" +
                "45TNySXurwwvbOr08yNpyVF4a8ye5sk2yN0xLGsn/rP0Cfd5z1KI0XwH61B5VS6sZKnpyXrG" +
                "Lh17HZf95wTnPc4z9+oeOc8ZrorJW/EUu5itpW+nyFCx5ALYbKQ0MNqP+Fb9P+7iDbbP406T" +
                "m4Dv/txyAcXKvtuWlVwx/Si4UNiULKvvpBrSQusPMbyG6On8XLkKMhjDqJ8DcWPu68tPm1HG" +
                "xN2k7AjVgZabn7HtlMOjrwGxhZlvJQ3ue5XXY032Kj/NM40IYwrFmFERDR0u0lo5KXDWTys2" +
                "estUQEz6lpeayIjIgSHKogaWbasdZiD4UNMpoJqh9yo1JlXGif4E4sP5R4HWqls/UaCqiRpG" +
                "c5tP8ogTX3+zgfnMhrzk9p53R27FOfqIfkQW9nDUNBMZs1ge0rmBQy5USHqfcXO3/bWPyod/" +
                "sdYNeVB1b6+sbwhu5bJCWVEh5pVM4PYrJh2JFyvwlOga8KhlqgrxydwDeM6YoB/NBEIP4Ojp" +
                "pze6MUO4De6DtpZWGVSAN9W0cIClfmZSqlNOhLY5MM4htQ0LKNot9cFdvf/Dn0zSBxQSarP4" +
                "1BLLe2fUqVqhtc2HJRlCb1PPwmTRhldUQs3PK0o32KDrPDryTBNIqR7BwPxgjlM2V6xh3LqQ" +
                "qmmlv1oerP8ham6E/07y0WfKJhroxoJd+9n82SPZMTJouN81E5yesym0farXtya1C3kTc6r6" +
                "ZXBEY/ZErC0GH4iDcsU3fUIpZPUFuhsosYY3rJgcWxOsPD0On6jfdBDGogkVIyy32PVu5EF5" +
                "6jfii7r2SsfDgfJN1vxb4lIBiZbz4U2VnHUA/er9Mv8bmkq1u3zggEBgQuA1fICDe+EZXGdC" +
                "aVAGCtdJuEqDKcHj2mARw5LC6bG4gyPdCRv4931RaKC9BcWM9m4OyxKkuLSeQJ2RbWJEDDIw" +
                "OBKG/t0GShmgr9UZsmHh6fO17BUQlL3ZXpSOhA83j6sfYHmD6PUdaZ/1t8UfYNkNfrQxw8fk" +
                "0YWdlRFbY5nnUtBL9XZVTMfCrtBraOERXJWzMH4YJ0/3fj6vqJ+79iQrKPvfIoPBDBLQ4ei6" +
                "NtFFxyTpWKny35s4mzeOIU3TUu4nI8htLq+CFtfZrAc28PA7G0qIi58j+l+KzfY5D6P9QgXO" +
                "bvKIue9PCQPvVkWh8pqG/ZRa0CSRRkL1vinxS/FYphpXAnu7RCsk8ZY9Dyh1gSlbFwoiCG7p" +
                "sh6JFZVDydr00Zh+VSs5s9Cz+FGrXH9MRcQgd7WB2bsRgz/HWZ2ID6I9Ua5POFmxspQg4Rrb" +
                "cpt6tkdAsrrVZVJMh8ddBLF/djeHnjAnbvFNW2QciYYKD64/UBxmXmOGHGI8ExcFF/etPhIW" +
                "SQoW+uaZNqwbK4P6UUsfj9HCEclnzkbqTGqK6dgCJjyqpJMiQT0tbpZWXeKLp+m9ZitQp8Yd" +
                "L3e2ITcpxmnd8MkzrLVZNbk+qZBPnu5ekVxxoBEQxw3aP5wX3tnvdQGU0eesNS8o8r4IxoId" +
                "PfWIVFJD3j9hfb2UXLovJTjtN1CjViLLC7Qd+tIKJloY2L+zcmAj+A2nQc8mqubg9JPvUzIG" +
                "4B8UDd0rezepHMxH2X0w8jHoz/mlNPG6IbOPCHnWIBO/gwzC5PjDPGK+/mbA6EdAOLKtRILX" +
                "yIpX40fNHBvwnUrRSngHOsc+rQiycuxt3deMzO4WUJYOvh0j834wr79nPk9k4X5ugeVRMlvz" +
                "jgCwh2lENq60BAcMhPmZVoWifRTm1vQlkJrut+iKog6Kjutcz49V3mCV1Qw5n6gt4Ewj3+rN" +
                "hrs4gCiDp2HX2oezeQF4dRokBFv+s+LUQyna/9XyjWPOOaLKfX2dfj/IMIBjx3J3Ukw1XBr5" +
                "7mWqqr17H5PZ7pK4giX6nwztm92paClLG/uTVO1OlvZ+8lMpvTXMjNysCwti1PrmQ09PIRCE" +
                "cysa8AYSWqnkWWSGKayTbFixOgoBDIlJYBhIajwJRrp8hvoc36s+eKagssbXBzf1rF5qngxU" +
                "emvS3tRUl+fxfsXQle/HQieJzTRcBgeWbUwulC9Z3N5jl/ZIIAGewqn0Lt30FdV56OA6/f10" +
                "PvfONoxKu1T+ZRMyxfI4/hpIz3qC4NU0RNAIcDVbpOlOzzddiNq5NTO/qR27gu/yd+wslbQI" +
                "MHucx3iToUBZE/dOEyWhM+A1+DFx/6m55YvYzaLNqLzy8ELgnMhUNlAwChIqFB3T8yXykdS8" +
                "oroKsNTIZico+MpJED2NyivNibHDPkf/9aRSaNVvpa+Ql8mOwD0QvITN930/tiZX75r+TSQR" +
                "oUF7vBE3jzk6NTyCrHg3g4weiyEWAUrPMlaRStn56VYu12uanmPzdpdmezFL2cVR6AP+JI6C" +
                "9QO/jZPAAsfBGoO6drWhhWX1kgoh/VYqIKMlqplOPz0tdknWjr2KL6XaG6TC92YLtLRk9JhM" +
                "5JmQ89CLgGj8AY38J9UcpJAvsYNk5OUsR4H6CoXYZd0lDkgdNbcgqGjw+a96EFjfTSOW1twq" +
                "jWkCk3aig4H+CkzDRkIp1/5vTSpCXF+2IeCwTG30Vw2dGXkjdsrdzDxx5vrN/7D1TZ2Qipdo" +
                "KJESgbFP3feuj+4JDHBUF9Yzy55dIE/B5tNeCEQl0WkXMQ5JnYKBqx8U+jYbqdMAZ8YIQkWA" +
                "zZTgI8XlCwWuCQYNuaRXpN5Q+vWYbm/3MZgEpYRAflWLYOh95WKo5MkCP6Za93nWU6b9ec4v" +
                "DaMDKh5rkvKqhj4swSYRGyIMnPNcG6yKXDqXXUXAoLNMA1ihCkKGge9QKhBkIqRLOPTBzIHg" +
                "5lcb8rCpjxRG+ognTn6OFjd9pc+OgI/0lMjsKvkgoB3OmqSEnHdpnSIESG3fJQvD95d0Uedv" +
                "KXKeu0IBreDZMZg9Kvvouz1ZEMyDFSYERjO+DB9jjFXhJMU1BLYQ5XEnl0RrS2GzRJU4tM3Y" +
                "9+990qkCJ+jnqguKGQl1Wa2S5obQAKfvXKYd66LnBPKfMhazW0hrvq1NX9x12xSo1qQxTrWB" +
                "0hbBBxEmbZqdZ5p9hov5BW+/zCAEwoEaRNq3QLHu+FEWtLugTWgrRfwmKb8ZYlzqctcavrui" +
                "pZuzeEwXXFf3ImFnyPZTMThIP+JFaYspSi6bfaxyr17jHXbP1fYleJe6bjUB+mbDc9YxVIa4" +
                "EHGEV5uGDXid5Utjm1XoihX0+PJenkjjjTO13MT+klHAGVEVmIZxTpjFHwUPns94ct/BJpML" +
                "uH2/CcKxOeNPhsIPrKYZIIbXeYrZyqkQF7LBcylceFa8+cqHrQfJzTOFA32fyEeYiJ63f9GS" +
                "1jTbQ1N2/4GnVNU+Bf/3ZvndUmPv7KTb+/SZo0WpfM6qDBtwLlgmyBD4ilCjpNFiI5BrvxYX" +
                "PO9Cg6yDawRcNM3F9iPBF6ywOGK62fmi4KEO8ll+aC847YMVBMDsi0zTtw8DMWhn+WviM2Kn" +
                "ySSMDCOVn8PTC36PifBOZbupEt1EWZ0t3uP8mDBqD75w4ptxGwSeH2ApOdNQglLBR1W39fkk" +
                "NFbgUE70BGzYCVeTBHT4Cfwxf20acSEA4SPvKe1axvEf5p6WpFeXlK/Th0VE/PSCijmJXT/0" +
                "2lqQsbnAahmeXuAvRdsN+ya7b8CmvXkc7NAbHTPkmLr2Cd8kuHzK3zmoo1n3wOkpWLOMUJCx" +
                "bKrl9xdW2x5wgQnH+wEQUJbgMTR3yGnZtllHb+8MOY8VHg3gI9Qxwh2+m3+aYMMktwnRN9sG" +
                "Hn+uxv7r3mEBGl5Ught1cmFAf83yo8n1BrCDPYq82iEVBjMUSAKXQoF1NsHp56IbyuPGWnic" +
                "1LTNQMDvjeL/LwCb27c2KC/Mb2Z3xTPo8NNr4Sy0tDRbaOMwySsct1TmbEfB/kThinLgrkgO" +
                "BOA0+9B7l3J3k7lrB5HZUmqeDwLqJzdfealAPpnkQBTdEmvGp/I3k5bGP8FC+DVRRWLTZ6C3" +
                "Vya38EfJahbnmQ4LeL4O+CPNnVUbHmrukciGkS0y/v5BChV0e96x1ukiTCwQ+Oc/VnjJUBDa" +
                "i8pWRwC7TkVEjzNIsvS7XfbRLvE4QRThKKKpmoUzYQRD04/LFrrIMFKWyCIgP6xkkhHMkWuo" +
                "ZcM0B5V9ZfsKADsZ5z2AUuMfZnuUO7XPiyn+jaTUiK5XbTsvZzgiFQU++y1pOgdmvpKGBcRb" +
                "GZ44lc7cqwxqPLJSQECJQkEqvDlAYbAt+QAIxDIUVgEsElsoj6wJUzmEDOSB9hXBAV62vjQD" +
                "DVAQq0wm6/8hwNMsl46crvj3Lzkxyit1LFF5/+4GHbAbJDb1PiL1IrbtlkBaJN8i1z2L0MfN" +
                "pnO4X+BPcNT33bsgyc9BSNlq/pzdICaBjgSJz1xP+8rA3Er9r1nK9l+mrlxQrLlkp3VDaprd" +
                "+gAOHycgTetWnggllWK1I0rRu3EQaFdfXBuAwRzbm8jrlb0HOG2ZoWugcf2WXawXbjbk7fYh" +
                "Qj7dkxOjw/WzQCTX/PjL5YGHfWEvjN22ISrX7DxJPgbRQ7VeldZJSg8hTnaAUkENUTJADEfO" +
                "A2xgu0z23Y1WpweYAw52ZHMX2vbDbs5cfAIjWiQoi5YccbVf7pAWiCLwYH48pO94xjwnrk2H" +
                "oXGetqSHKlzXtAN7LuBspjFugit2kv9t5Nv8aEi8Zv2bIEB6CkhMA3BHXFOOKp0wtjfsFia7" +
                "Culp8PkV59GRRDCTqVWEU8D2Eaixapys1G+iYIFLYtvb2kaNvzJxHhxC+//5n8Goc+gkypCs" +
                "OdDZc7CYhU97EBwZfIxB+5FwPDKBaiiFNYATkQYCOXvPufS8qGixdQyOp7RQJDzX5TBgGQIM" +
                "5YosZv4YuzQ4JzW5cKEPWH6Is0Nt0JHJ61hheMjC3UY3GP5lKjSMtm1P7d1oqdNjBhA0hpYV" +
                "QPHeiVfRTLWAveMtIiwZzwUAV6g4qCYqpMzKFja/4dwaPO9MgfiRnmrvMrdm3nTklBGvty1c" +
                "/1UIxnsgFtZx/2df6HYd/z7/jDSnm/bLkZQGBoVqfT+MXWCUWJbqrIp8wqDkYNb+ebAdc9Uq" +
                "I84Qu+AA/kOndQwA8mSFHPqrv4f5u1i1ukCT2LGn5Ktavq9azX2UOy0dYt44YuIdk2XNUd6j" +
                "Um7te75ki2SKa7/Hl1pciQjZUqUj4AbVSnyxnDLNDQS8SzEe8udv+bnER7nrSs+Sv3kWLDQd" +
                "ZA+lDQiC/T6OF38eFadafYN+6wu1aIw5dInjluS5xb5X1D6dkNz9YtomRC/Fyslojs5LXhvx" +
                "+Yqrp0DVpuRedtSYLX7siqVXIVyqFGvERXi6xJZAmGC2zx62TBAVijdIK/jWh5nV7dc3g11E" +
                "QAlGc5/emLJsOXahCBkA3X/surEIpI98YhtdhZfZhlnfjwPdM6OsSWFMrllXidzz5zLC/okB" +
                "57+AtJW57Fsqn62ZqIItsIbQEP9Ux+meXdjqTii4a2IIZDod4Nar50jVwl8f90NSQ8QvuvPo" +
                "rb/q1c94dupPLRn+szasOOu4uKF8WOafiBErUiKF2tflJ3a2xgZG64TFlj14ihauQRLuAK6O" +
                "rqJExhf8xnwElvDlk0JyAWKen3OXh65MoAL8dHC0baEhymi9Os/0frBBHbgJl7+1y5ZLLx8a" +
                "E41lrhBqr1lCNIETnjfS/zKyUgLELh1yg8QpD3eIJnrAYosap0BmK3BVIOGmSEpTGBOaT21p" +
                "+b9yG/OVYZXc5iadrHoWvdJc+eaVdjX0rhwvPS3jaY8eOgD8dzqjz8giVm0rg2pmFgBM786i" +
                "cau1JJsxUfiHo9JsOR4TDh0KkGP1dlYwfEoMCtTwMp6uUwN6lPPicLFApO9ZR5nFFVXDkaj9" +
                "nF52EcZkW9nezbpTBAQmIfin82jbZzRXqRxk345yJfMKJTE+MoX21yqaNTiU+ngW0ISRY2gJ" +
                "No3Xa2lDcB7idQuujfzHGDqooAS8dYkzZc/EbkjcrwkLcxPGQgZOrhKFBTh2MkbG6FprrwaU" +
                "O6AGOhr1rXQhMt7WzpkFLcXcvDpRsk42BMIBwGX8f9ZIi05aEYPiPzIBHf63f//ifvP+cy+7" +
                "gQW4YOg5/2KhYy1V2Kr/bpQySENme04ee2zVuoo4jQtGJ3CNjECFOW8KD31yX85f+5SsD9Rq" +
                "oBwYlTNDbuuODurpAHQPzGWc5Bfk3F45Bo7p90Ppsc6uYiO+AS52uG2d7ltyLMWoec79c4iw" +
                "d7qFcIKQbqbr+Osrg/9tTaicPJl4lJ/yL+oVvWCksNV2U3ob5ogf5Y2S/8O8bx4613ZN7rQS" +
                "xVwMizWKYW2fembO0Yzq/9X9bgZaJxVU8n28q5V9OCX8rbIqPgYmJLmn0hIHUU8ba5m2vEwW" +
                "GI/Bb4m99jXTcXESXRqXB6pKP7fU1qBnX+vsAPChthSn0RijlU+RAUudn6S7X5WxkKmV7kz9" +
                "2LZ6ihaZUCSIqlhfwRRNGR9fjtiaTUVmChsVgs+22NZoUxhGLAJVrx0Ac7QLWJQbe3jJVD2M" +
                "0x+vD28SlS6aDoWbvfPAeivM+Xg9Q0x5dpx2CfWFMW3hRTixgecaeGo7dy3heS899unD9MWX" +
                "vGoPuwVENIDkOWnCwd7niAHOMXW1o4DxjNHwWTmPht1OG2xmZDj4+QvSJh6rO1DcrkLAMot6" +
                "+X45ntWrHDL7pKEDB3ikhyBeO/jq45KuRj1W6VQmEZLrejDOcvh57k6hIJ6+jHudPPLDVb4s" +
                "LXZ6aUPssDYxstFzpLpsZ9d4Fn+l8W8wFJzJwX0nuiP96QydBWx3Ep9la2/UEMp5ntE4pMVP" +
                "lejGDhhXOUF80WMOzM0p/8g45mj7SF7W2a3xdSaSWDEK5VzZHweoI8HGPyDXEc1vjwDiSk1I" +
                "hKoGLI6YlzRt3wk6CnVeDS3T7UhNv4XQxzS8JdhvYZhgI35ZJaOKxYkTrZlKiOoupTNuVe3K" +
                "wOoF0X46yCX+VbfVXCKNKRrz8zwD+9clSBZJVPaYfl2BJy8yhQOkLJG09A/5rb0ZSbVi4ThC" +
                "31qGF772lClQFeLFxaUs0dNUlKknESgCT0ApJFC1TjjMp7IkpxQ0pGLWwYnViCYgqPE0wnmD" +
                "bv+6bkPKe8sDgzHX9EDRcT+/9L5p5s02RCd1mZY8GRLGqq8xwGsPVK9CKlzm87FA0IwJExLr" +
                "hZ5r9Z+2IgY3dQI0PkSjvlC8ubVEoWgC9VE2qNeTfyBZlfbyb3PUfU7WtMbSD4UkXTQggpHh" +
                "Xu4k/O7Ykhg6CB4Qnd3Mc8ofMsAlRUNyjI40GiKSezg5S3A4crcOEE/CXolVdKJ9+NEGsqmW" +
                "nsGmxa3rxq6wWw223Kc16tcg9+QZfcoCkuvcOnZda5s1AYgpHObIJpLHyCCMUT49bvI+pC33" +
                "qjniwj3XSenpujStzrU9gDYH+vH6v68hZcPLtFjsf+1QXPXa6cfbV/YPnbc8Vgz004R9jzt0" +
                "EWADkLq4iPxUBX80F6uax3J+YMSivI8pKnHVYpQTwVlTeB5fDUxdxaJa+VzQpN70tF5OsAJI" +
                "DTF3lxoKsNnKg+8Hu47f6jxhm7t68hZuUVlDMYkJTu5x2JQJp996eAHHGNRIlEJDhJ/Gmx+8" +
                "2GWRN408LDTYvpveCNwym2umfMxy0HUGVJLteKb+2iU9EicYk2qHFCxJH3y5S1MthVzukhLe" +
                "+QuPjktGflekZkZYoPCk0nruC6bYPabn6WSmbaUxsFqTVv2Ir79hJQo45GxsykcWii0Z8vPp" +
                "9k5uFkIHepC0Hb7CvidNA2zSY4JtezNHj82X7Hlfy83fgrAWfBHkbI7HaP2KTE5QVo6188hO" +
                "rPZGSCg3qCGpUb+t4LT+ztWyw3Ih3jLmdeKnDyf48zq63NAZG+j2gwn6nN8EYcaazIo8wAUC" +
                "TWoZ3mCG+9JATt+Xn/ioZsJNcuR9vwZlG3t5Jc3+SnPNox9fD5kkaMktyjX5FjEFGYy0SWPX" +
                "98qDGpNC+xXqXvbFN4FBH1ZIKta00mvGG3mkWqgrWJbGWDL0U0Djx6dXzRderZmHMDtrST+P" +
                "MzejjEcWEcLH9MVLtVTNZFNZxxtbAlt1l6bPH2E6KpTumrIK/2WheGB+uq83hrpHgsBhUvZt" +
                "Wxm2lSVsYcUMC51iBAUkr8ni9V7Q9Lsg8B/vkkKonzqNyybiuniYMllL3jNNIXofF9sVPU7k" +
                "MSLyijuuxQBp64qu+MNmLEnILFNuUvMOvN/LvaOxBzaOHFUnkDcFCKEQntbsc+maFxXUI6yj" +
                "iL4v4pjhgMnc8c+LbV04RKBpj2hUrvvQuZxktSKpsIBDI1FIMRjZFNCtA4LTJHoDmyJXkdnC" +
                "kJC7fhUfOqVtkK75KipZXKVEgtnkVSgCV87hpq8uTYd6ljBlIztZp1ccOkUO4QTP42Yx1V/Q" +
                "FOQeDwaIVSmRlw1gHq78OR44eQtpikaulPNt3vj6gzXFOocfmkLF+LwV2rTRsoBae8/BF/XF" +
                "mc6PpsFPlYTTxKyEpaj9LyT7GWftmA2hO4/lmID44T7+nVm2CV1joP/oAcI3FOPSU9xM/Mzx" +
                "zPTWtGaEOMZkvbgZ38mgJUR1V8TkUw++1/dH+lDGkLKsNQtj4PYND5OY2RUxQWXT6W2aH5Ug" +
                "kLHpeCjnJbuEklp7wkhY+fU89qDcuG/lGT5jIrVON18GP4eeNHtg6uJ+Syx3LFQD0vrcne0Q" +
                "x2GACHgwWBlg1sO7hAXEb4a0rNaDFwz6CBDZnhQpIqwAf93UGcaaukpHwQDy2IrNZG3qmW0A" +
                "911f+NAtHA6hGOMR5GUxMkS5RHKMZJcTRpoP3l8xWK1NuU8umfgvTHmor07DqXlF92Dat8iJ" +
                "DQ0lUBjwDo37U0JmY10pu9yYbw5+Y1FD5CqnbsNNL9zXXslTfQqBsa7Xhb9bkpHv4DkDIoDT" +
                "vtqCg2uz3Ir3LNZF11KCC0Nnq6hYQ9fO1EKwXKsxpTXAT/3ZH3X0dNwIDZ86YfcmMrygBeaD" +
                "l3sN+SFJVMQ0jtj9DN/VqqQMkGw3svnrhgVsuPcGUJYM2hlzBWKVkXBQyZduRJK1FHmLZO9T" +
                "ymT7Lzypxc8iUjCRKrbT7uDJ0jf7Pqv8GDpbzP24N0prBww51V+U0NAetEMgxD6hvh3sUtFp" +
                "D1ssK/xVDZx03lMEWuuZjK1nT+/hoBUaPbWVag6/");
    }

    static byte[] iw44KromaSetengah() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AAAkZREpWVUlORk8AAAAKAMgAlhgAZAAWAUJHNDQAAAj7AGQBAgDIAJYK8OP1" +
                "h6dE4+LwQlLpzT4lbuEvmg8Vk/atvjXNlkdljvvYd7PecTjrxieYa+sMa1MOBUsTK0/XYzTU" +
                "y3BmfJiGZ3JUKkLdzsYC4PbgAxcmAzEjI/VH////NR18NGpmDax3bHQpZsrMaDARxrnLHFk/" +
                "jaIvqMH3WfkdLK8OfuMyIQLsdwB44njLujvQIif2fIQB+x/1ZomRvxojA5FtIo2i4U8YFYpl" +
                "hn7PN4HErs//nSusO//zFe26ky3SJFCyqVQ/diQcCeowQocF1dRFzMEQkKUkkuRtQP1krnd1" +
                "XqQRXL4h9xEffwAc9tm0w8wU/MHUXwTmj8HsSVJjb/azEsmEcMPH471XCnuRL3SbpW6jyVdG" +
                "FXV9T/3IFSmRP6TbH1gIlj68hOVlMqqMMpqPydM5JdbJyh3GR/PV1q/0WfpOYlOqwp7CQ15a" +
                "m5oCNZqiVZYQLr0TaWQOzOtWylwcU3bjgnB3y/qHjaJgKV+7LB/4bsO19uYLgUd7Eh3eETqt" +
                "JpDOc0FYbMdZ5dIzny0xQ0qlSEArexwMnsHUmnJdoQkWM8i2LWxbqe2bHcbEo203CdERcgsz" +
                "KONq32KD3T3BZelQcOMVY3j7JGAfsIOfgiVkcy4gbFful//Y4Z0ARpmKRQ1tbIF1xvQMKO94" +
                "wAgw/hZLsbE90c3IyVoNIBnRvpCAkxKMYfNLIHTMtRwnpM2JKX6de/2qtCvQzy6PRhezfnMt" +
                "UbBIVXQ4EvwSOSG29lBzliBN9NtlcH/05o2bhKi/FK3UfCqWjsv35+XBZNVwI/tLDUS7I5zL" +
                "gVMq85Xr7jEpKe3F+hPv/JWn1niUkJmkYsk0pvl4H1tE/GjybZxHOZUMcQtZZzGH7JfSAsPl" +
                "3Q8LwMJ4ZpeY8jNlt8w2VeHXSuU4IMjiAmqK4Jx35oYwa9JJEp13XHVDx4MN0lRKurshcYLu" +
                "/EEa3hWNg4og7ABdaKsg+y7rpWhmrNbD72neDRJafTkNc4Sadtxt1TsnrbJR2GlevqGfROk9" +
                "fwRxuhcH/FkfcWtymlkyQ84a491NRPk3kU2gz1XwklNi0BnCgp3uycXLNJVr7oQhJqKAukS6" +
                "pKxGE+zMT4vbPK2pah7BEJqVjShq44ikUanETyKSOSvoE8YcgAXNlz68fCole5AyFKW18CLY" +
                "ddGYnX0tHJV46eQZKXxcIotHSWgoXla7IXjFoVJz5fwH2mSIQkiJ8MYTTZm4TIedriO9C0Sh" +
                "jkiS/6TXYT0wnxtEZGxK32lajyAsEdzEVtpvwNJr5AxfxgRUnpxTn9X7UCqYmO5ETMV+Ha9T" +
                "DSWm5ASNc5mPfv5LovPGNezBI5r+PLqOpghiT8eumkP/4bOrCayAqONBRNBWGMOhtD9t988B" +
                "ESDtp+XSDlPwPiHYlK0htTIEQsIeSvCR7kM+bkLN+FjJIH7JQcAXFZEzU/I+AhoeiTxFn2pe" +
                "4Y00wkeL3ezrD9NbvPHkmQfaPYrccGTE5B9f0QDkEdEwLBCGX2CowpkSzz5jg3YtdWAkX+Mt" +
                "ZST7PSFlrJHKGOHo7uc+MR1bgfSe/7uYScLCFBLLmwz6MgRBiAgYHBeTkZfYAR4lroKc4xvX" +
                "917G7Y8ShvqhSRzSTx1v2AlhNDQ9OZtuWi2hbJBb1yWp5Am9n1E5AtjDOosT//9lK/OjHZfM" +
                "C8l60KLJgli76sItFwjgDCy1TsZqIEiCGrocbSKwNdubd/Ds/FhkRJulbWnmuvJ5dMzr43JO" +
                "zYbm45n8Ud4rZJhSgrv/KrUTv+IeDZog2U8YHch83btZ8scUxCjIVPIux90jcUKmNWWDXcu/" +
                "BDiPQlPt0b3E71cjC2AXPZxpVZV12so21cza7Zjy1Fpy/BOrvkohtxMiagn7kX/hG2FYEVjs" +
                "J3bfaddfQdki8hiJaZ1dUSKlNaoMCdwtLA9tvnP/4lm42lOzzvbh6Te5IeZLtSDW+/X7RsPI" +
                "4ewlcW0aojmpsfGvl1JD51rqXdh+kMWk0LKNE39JsBOn1paAq1DI26+4+sJjLDyhuCvIEkrA" +
                "DPRS5hmUY6V6JkVZU5ED19qMV0bfpmGaUAxAuIbZyrM9XjHut3D2OfNh/3igTyfxr5/SDY/1" +
                "U4v50cUdlwNjd3JLN3LiL00kX3fIysil8zaCEaCUWKsq858EaKQG6FubYuT/YxJjWD0X0rE7" +
                "WWbARpYiTTqUC1VUhxjVpC+VzQPi9t2A0OyBUfur2A8W3e521XPMeLSNwMFSrYNSKP71ANG0" +
                "AAda0NiqVId6JB7JXWf6uYCuDEN093JvFue6HZK+ctbaQydBtHvfd+QoK093/lmQKwfCa1zj" +
                "6308ToQsZ0yO/quO5QZ7S20RSsaZJNwz5zXBHuwPWZ2Ssk46QuElsJPzTLDf5mPiAVdTmeJG" +
                "F2mZ0eVMXUsYErMQAQYeE5Yxe3KqY6XiocCFCiahtLCs+MhBoGCzJdIlo1/yMtkUaNowNNp2" +
                "deObRvVzYSJ/XUqU5hhDHrLzqykn974gxmp9j82DER6X+cmDnPP8+04qU1YUl1+Wb4s83N6W" +
                "a0ZsgU8zCUNfHp33DM2fsUzz8Z6VZD0jqC6CdTF7ReOXiBVps41GDxjmztCRlZr0yQl7P39Q" +
                "rWaJGScnocaRKGY7QDPWZCh5RrokhPbrcIGlX73mJ+xKbEQ1NU4/x1cJzoaK6DURIRIW/CqY" +
                "VSUw64G/QL4M5Ea8yJQ5jDC7+O4oVVnxjeSp5RvHj7OHQv6d51wfkLT9K8m6LG7qI6kU6Ul+" +
                "dssylzaAOvcrygdHEZiiS7n+OfVnNkz00/k0yb285dyufpprs1cJvsbZY2yv8XCZI1Rctafc" +
                "PKkanChpplAIVdwNmtIJVoAe4FGnd+DPo0rTuIgmaqz5rO1Qs7gZvrEntIegyWur0mxPg9Yk" +
                "9pD0GTDPgO6tNpD0GS278y/USrJ9KrAmAGCQbCtFHd9JK/YmwqZh2nv6kRajeXjAOCavuQM2" +
                "eoxFUgKobeLyHVK+0voLsaXGunKmkhsAe3hSEGtS4yqbj++urckUcMsQ96KdlDwDz7GBhr4S" +
                "ZHHY+E0hTwo2/VIg4zXdwINtrQ==");
    }

    static byte[] lzfseNyataBvx2() {
        return java.util.Base64.getDecoder().decode(
                "YnZ4MugcAAAsANABAAUAMKsJl118EQAwpgAAADyUQA/vAABcAQDAFVcAAAAAXL0DL8hvAAAA" +
                "/AYAAAAAAAAAAAAAAAAAAAAAAAAAAPAcAAAAAPf39/d/wV/wF/wFf8FfAAAAAAAAAAAAANzf" +
                "39/f39/f39/f39/f39/f39/f39/f39/fAwAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAzO2P5rsZpLvmFrZnvJV/PjiYyNrAUr3p3B8CAAAAAAAAAADA7/8//xf+Lw1idngk");
    }

    static byte[] lzfseNyataBvx1() {
        return java.util.Base64.getDecoder().decode(
                "YnZ4MegcAAAuAAAALAAAAAUAAAAdAAAAEQAAAPz///+rAcIB2QHxAfz///88ACUA9AAmAAAA" +
                "AAAAAAAAAAAAAA0AAAAAAAAAAAAAAAAAAAAAAAAAAAANAAAADQAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAADQAmAJoAMwAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAMwAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAADQA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAFwAXABcAFwAvAC8ALwAvAC8ALwAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAXABcAFwAXABcAFwAXABcAFwAXABcAFwAXABcAFwAXABcA" +
                "FwAXABcAFwAXABcAFwAXABcAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAzO2P5rsZpLvmFrZnvJV/PjiYyNrAUr3p3B8CAAAAAAAAAADA" +
                "7/8//xf+Lw1idngk");
    }
}
