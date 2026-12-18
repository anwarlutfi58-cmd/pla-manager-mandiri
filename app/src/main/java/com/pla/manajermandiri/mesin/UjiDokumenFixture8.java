package com.pla.manajermandiri.mesin;

/**
 * Fixture sisa dokumen. JPEG2000 96x80 dibuat Pillow
 * (OpenJPEG) dari pola gradien yang sama: tile 32x32
 * dengan baris tile bawah hanya 16 piksel, COC/QCC yang
 * disisipkan di kepala tile dari COD/QCD yang sama dan
 * diverifikasi Pillow, presink 32x32, dan kode-blok
 * 16x16. Rata-rata RGB referensi Pillow dicatat di uji.
 * Blok LZFSE bvx1/bvx2 dibuat encoder tANS kecil tulisan
 * sendiri di scratch: satu triplet L=5, M=0, D=0, delapan
 * literal A (tiga bantalan kelipatan empat tidak
 * dikeluarkan), hasil tepat AAAAA. Frekuensi tunggal per
 * aliran (L/M 64, D 256, literal 1024) membuat keadaan
 * tidak berubah; ini membuktikan kepala bvx1/bvx2,
 * pengkodean frekuensi bvx2, payload terpisah, dan
 * bantalan literal, bukan encoder LZFSE umum.
 */
final class UjiDokumenFixture8 {
    private UjiDokumenFixture8() {}

    static byte[] j2kTileSebagian() {
        return java.util.Base64.getDecoder().decode(
                "AAAADGpQICANCocKAAAAFGZ0eXBqcDIgAAAAAGpwMiAAAAAtanAyaAAAABZpaGRyAAAAUAAAAGAA" +
                "AwcHAAAAAAAPY29scgEAAAAAABAAAAScanAyY/9P/1EALwAAAAAAYAAAAFAAAAAAAAAAAAAAACAA" +
                "AAAgAAAAAAAAAAAAAwcBAQcBAQcBAf9SAAwAAAABAAUEBAAA/1wAI0J3IHbwdvB2wG8AbwBu4GdQ" +
                "Z1BnaFAFUAVQR1fTV9NXYv9kACUAAUNyZWF0ZWQgYnkgT3BlbkpQRUcgdmVyc2lvbiAyLjUuMP+Q" +
                "AAoAAAAAAI0AAf+Tx8YIBsrHxggIgcfGCAXjwPvAgAiFoPyAgANTwPyAoH5AQABbAFvB8AYACBFE" +
                "oEQLOYCQ4MAPQQKAgKIwOn5ugIDHKs8vFUAM6aJ+3LQwuvP9O+/z9dv195fJJRNk98GIok/ylKXe" +
                "0Wj6aKJkAEA/d5Y7sgjcIfqjhIh33FiAgP+QAAoAAQAAAIsAAf+TwfqBAAcsx/YDCIE/wfqBAAiJ" +
                "wfqBAALVoPyAgANTwPyAoH5AQABbAFvA+MGADQVIoEQLOcD5gcD5gYANAy4LPhnAYgAiEOf6oCMA" +
                "A34mwDg4BwYiGCMDfibB02BWgDa9AEzSUboCXGd2SIIAGKz9C61IwTx1BTUNgICAgID/kAAKAAIA" +
                "AACJAAH/k8fGCAR7x8YICIHD+AIC28HwBAAEdKD8gIADU8D8gKB+QEAAWwBbgKBECzmAw4MAIZB6" +
                "gIDEieHAOUiy5jakWPRIMWCAgMcoxUTyoFfCWkdb0ZpyuobFJDMXAOZHWzd6JJdNuYytmNX6HeQS" +
                "h+k5yBDoPnbW5y9xWLWAgP+QAAoAAwAAAIkAAf+Tx/YCBx3AfeAgA8H6gQAIicD8gIAJ6aD8gIAD" +
                "U8D8gKB+QEAAWwBbwcGACBEwoEQLOYDBHCIACufZFNyAgICAgMavFZOoAA7Ot6NOAozWlPVwg+WM" +
                "rcMsyoveKGp3B49R0LkL4mNyXMPjnto+462d2cXOI/5ex1SBm4CA/5AACgAEAAAAjgAB/5PB+oGA" +
                "ByA/wH3gIAPD+AIC28H6gQAC0qD8gIADU8D8gKB+QEAAWwBbwPgDgHg4AiAM8eALXZQM86BECznA" +
                "+YHA+YGADQMuCz4ZwHRICKA4QCN0/IsHVgEp6xigIwADfibAODgHBiIYIwN+JpArQAa6pQSzxPaG" +
                "xXx9CWyAgICAgP+QAAoABQAAAI4AAf+Tx8AQBHDAfeAgA8fGCAR8wfqBAASZoPyAgANTwfqBQfqB" +
                "Q/gCCHMIcwVpgKBECznDg4cHDwgN/csMEVwLvOdIwRghR0KAw8NDFhwwIUy3CqusAKVLyjgBAb28" +
                "9BaAgJEwKb7/bcVczpYAYKcrDK2wT+t+UD6AkVJSxwyF8hs3QIn/kAAKAAYAAAA+AAH/k8fMCAa4" +
                "x/YCAg7B+oEAAOPA/ICACXGAwPyAgABbwRAJdoCAgICAgICAkjBr9aGAgP+QAAoABwAAAEAAAf+T" +
                "wfqBAAdFx/YCAg7HwBADHsH6gQAEF4CAgIDDgkIgDE4MQICAwiQjFoEUOj6AgICAgID/kAAKAAgA" +
                "AABBAAH/k8fGCAR5x/YCAg7HwBAIeMH6gQAEGYDA/ICAAFuAoEQCVICAgICAgICTowCL1qwyN2OA" +
                "gP/Z");
    }

    static byte[] j2kCocQccKepalaTile() {
        return java.util.Base64.getDecoder().decode(
                "AAAADGpQICANCocKAAAAFGZ0eXBqcDIgAAAAAGpwMiAAAAAtanAyaAAAABZpaGRyAAAAUAAAAGAA" +
                "AwcHAAAAAAAPY29scgEAAAAAABAAAARCanAyY/9P/1EALwAAAAAAYAAAAFAAAAAAAAAAAAAAAGAA" +
                "AABQAAAAAAAAAAAAAwcBAQcBAQcBAf9SAAwAAAABAAUEBAAA/1wAI0J3IHbwdvB2wG8AbwBu4GdQ" +
                "Z1BnaFAFUAVQR1fTV9NXYv9kACUAAUNyZWF0ZWQgYnkgT3BlbkpQRUcgdmVyc2lvbiAyLjUuMP+Q" +
                "AAoAAAAABA8AAf9SAAwAAAABAAUEBAAA/1wAI0J3IHbwdvB2wG8AbwBu4GdQZ1BnaFAFUAVQR1fT" +
                "V9NXYv9TAAkBAAUEBAAA/10AJAJCdyB28HbwdsBvAG8AbuBnUGdQZ2hQBVAFUEdX01fTV2L/k8fS" +
                "JAlGiweU0HpBucfSIAeNDTFppwm2x9IkBnUpJqAsjCg6wfGFgEUAiAk3YCnSB70FFKA+MIAMGHAX" +
                "x9AeD4wsHyhQGyN1NLXbRhQQxcErFJZO4obB8guB8AkDogARfMD+PmkjbltcADLU9QoSvjhsoHwC" +
                "gDB0R6x4w+QVD5BMPjEgLyH0djebsqlBcEcHk24vkIZeTyy6bVbiEYRmScPhNh8JMPiGAErHftbD" +
                "ru1RjclSzfhQdvRPoXSU7TUPd77httMxj/lpge+gIwCG6lbD4DIfAXD4hwCCb828MRxcMK74EiWr" +
                "sXgGOmk3Q4Lk/YK5psOylMGSIFv7Z3dax6rj1RPiVglqxhmoE1rs7ELrizNWfyIa0VBttUfTGRqu" +
                "+JUPJpKlMYcyH/vLRTTW+4yDnVKV4j4n/1FPOFT52W0CvJhd57m5ioIjlPtzOBpf1J8eeAeNxNPz" +
                "gt6iz5PpEwQWituubjLw3/0SknzSDVL1qkxRo1Y5U5WHYxYfkCMIK7CgWIDHk48nHlS1iQpFKcON" +
                "TvrVW6iOzJ+ZYhLWx6jOaHhTQzNReGmP3whsxQkfULLuTb/I/2YVhjjaJXahDTYz5ykS7c+LQs+L" +
                "Rk+LRwDiiM0ORpZPFjRKRm3iINzN/lo/ensnYWFgY2ABOL8aTPghw2VFBmjmCiE7cW6lmh39i/Wk" +
                "LKjKOcA/N+R4Hn5AuYq4wLMuCL3KhcP+65p5cRF3HLTdEt+Wj0vREV3ya0u6smHTHq2UQkTmDfdk" +
                "++k5RNfaOVzam54lyMymT8vuGmTqdKdvnYWlNigmHoHcpSisDT4E2rlDQ81PmtrfsfijqI3o41Nl" +
                "6Sy8+pa6vR9Y6nAvuOXGIm7vaBilCPKWAwJ/ZLn+VfqAvJiK28UyP+NgIEKTVxW5lE+Y1VzvYb6d" +
                "6b92EwRzg7vVcUZ9HQ3t23NNu3XgGUOiYOhP8MXeUfXPqUt4X8huFF+lop+kHW0Q6kTdh6+VhX5k" +
                "miaJWp9EZVcH4i5tFsN0/082DuUMQD873aaQhyNx0MB1rCOdVqUpRC7xSzjg8o0cbdU5LbiYu9gx" +
                "/CUZFwOenUG8eiQxboj+juCFvtzl7LooBsQ+ddIK3xyg84/Z54Wpdg6juX1FglfwMyN2jwW/8Zjg" +
                "A72xNUV32HmLbiL8GuHm0abay58MgKHWI5RA8DQ3Y1wb5WqwVZ9ulmX8aPIgwhmyBF/j4lRkvpri" +
                "Bg9Gob5qi7GJ/dL/2Q==");
    }

    static byte[] j2kPresinkKecil() {
        return java.util.Base64.getDecoder().decode(
                "AAAADGpQICANCocKAAAAFGZ0eXBqcDIgAAAAAGpwMiAAAAAtanAyaAAAABZpaGRyAAAAUAAAAGAA" +
                "AwcHAAAAAAAPY29scgEAAAAAABAAAARBanAyY/9P/1EALwAAAAAAYAAAAFAAAAAAAAAAAAAAAGAA" +
                "AABQAAAAAAAAAAAAAwcBAQcBAQcBAf9SABIBAAACAAUEBAAAABEiM0RV/1wAI0J3IHbwdvB2wG8A" +
                "bwBu4GdQZ1BnaFAFUAVQR1fTV9NXYv9kACUAAUNyZWF0ZWQgYnkgT3BlbkpQRUcgdmVyc2lvbiAy" +
                "LjUuMP+QAAoAAAAAA6QAAf+Tx/YCCIXB+oEABfnD+AIBZMf2AgbKgMP4AgMdw/gCCD/D+AIECYDH" +
                "9gIIusfAEAcgwfAECHrD9QIEOMP4AgMHwfqBAAA/w+MEBvHD+AIJlsPjBAiAx8YICIDD4wQIkcD8" +
                "gIAB78PjBAh/gMfAEAR0gMP4AgCcwfqBAAR4gIDB+oEACcmAgMf2AkD8gIAIUAhXgMP4AgSBx/YC" +
                "B4eAgMD8gIABy6B+QEAAv6HzAgAFhKP7AQAHU4CAwPyAgALHgIDA/ICAAD+AkD8gIAl0oPjBQfqB" +
                "AAMfCaSAwfkBAANLx8YIBymAgMfGEA5nCaqAgMODAADmGIDDggALXsOCg4KDggWqBtwEXICAgKPj" +
                "CAwcG3+j5ggE/2uwo+MGDjrJocEAAzGg4IACRKDggAKcgICAgJBEEH3DwcHBw8GAED6lCoBQDc6y" +
                "gMHBIcEAC0wMV8HBQwofMDAJzQV3BD2BgIDDhgAZH+Yp4byAgMJADlBQsoDCJCIVghkDgICAgKOF" +
                "ABimpx4io+AUGxv2MmyjwgAUrKb2gICAgICAgIDDosEkOjAgHcmylgS4+y8hhJ+uHviAoYcMMBjM" +
                "pRTR+oCAgM4YK9w7xD24gIDEwBkJhxzChoDGIDMxavyAgICApwpKococ+acOAR1kvyEF+6cKGyMM" +
                "8EiAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICA" +
                "gICAgICAgICAgICAgICAkB94EAgngICAgICgPvAgCH2gfkBQPyAgBIcEgYCAwPyAgAd/gICAgICA" +
                "gKA+wCAIN4CAgICAgICAwIgOCvwAgOeAgICAgKBEDCiAgLBAzoCAgICAgICA9BdBZ8OAoGEAC6uA" +
                "gIDhAJ/tgID0IBGCgIDD4AwH+iKAgIC4EEmAuhAzf4CAgICAgICAwwjDEYDBwYAS/wrBFBEAB50J" +
                "34CA4QCFd4CAwgBLgICAgICAogDdDoChAOWAgICAgICAgMdJhPHFADTdyfjC2PCufSlvSCF4O5op" +
                "vv9txVwsIREngJHDACm/BydLgICAgMcYAEQpCVb62yo6noY91YCAxmApmy3VEVY+PyRY872AgICA" +
                "gICjjACFMMxrhPTe2I+Jy4+jjABXTgGzFXNNf10LwGejjAAA28CkWog/nChLMAaAgICAgICAgJHF" +
                "gFLHDIXyGzdAif9tgJHDgFLHDIX09/KA/9k=");
    }

    static byte[] j2kKodeBlokKecil() {
        return java.util.Base64.getDecoder().decode(
                "AAAADGpQICANCocKAAAAFGZ0eXBqcDIgAAAAAGpwMiAAAAAtanAyaAAAABZpaGRyAAAAUAAAAGAA" +
                "AwcHAAAAAAAPY29scgEAAAAAABAAAAQ+anAyY/9P/1EALwAAAAAAYAAAAFAAAAAAAAAAAAAAAGAA" +
                "AABQAAAAAAAAAAAAAwcBAQcBAQcBAf9SAAwAAAACAAUCAgAA/1wAI0J3IHbwdvB2wG8AbwBu4GdQ" +
                "Z1BnaFAFUAVQR1fTV9NXYv9kACUAAUNyZWF0ZWQgYnkgT3BlbkpQRUcgdmVyc2lvbiAyLjUuMP+Q" +
                "AAoAAAAAA6cAAf+Tx9IoCGp/WbQ257/df8fSJAdEimF19Fj3psfQIAZ1KSagLIwox9YTAYcDgxir" +
                "TMn4D22htROVrRSWL8DwkfSHgfAGFTCXVRSbmG0r1eQRunrH0B4PjCwfEEAbI3U0tdtGFBDFwSsU" +
                "lk7ix8w6DwkHwjAryTYTfXJQOhAJUekA80effvRFwRHYcjPAw4+gjA4MLTfWANvW5wjlWkje03Pl" +
                "A1yMPYYrMtLD5BUPkEw+AcAvIfR2N5uyqUFwRweTbi+Qhl5PLLptVuIRhMPiLofAIEIn5MpQ5g0u" +
                "ORx9gAFbPHrkz9mqtIDIq9HI9KPkMFYyqcdYwRxmvKb3pDL/Vrm6UDmjYNxUp8PFQ+AuHwGAgm/N" +
                "vDEcXDCu+KuxeAY6aTdDguT9grmmw7KUwZIgW/tn0+NsQCvhP/QMVp8MEF9A2F9cOWr8s/Ah+AgA" +
                "lRNEKAJucBB6VYlNWycAs20zDPBcu42d0fG2Kop/CqPFeGCCcb51+git9VcUZJmgUndJY9d7f0gh" +
                "eDt3WB5QXxp7zv9tyHYodpSWUscHJ0uC2PjOZfSFhz5yUfBgRCkJVvrbKjqehj3VKZst1RFWPj8k" +
                "WPO9YI1uPdAmn5NE1QtW+ttWKPFLqiKsi4lh7bKPjPGfGACFMMxrhPTe2I+Jy49XTgGzFXNNf10L" +
                "wGcA28CkWog/nChLMAaVHxd8OFLHDIXyGzdAif9tUscMhfT38vAgeYD0IDrWw8D4ENaS0/QnQkZz" +
                "rbnwTgTT0Ya+ASF4tx8JuvQgPoacEGZJxwI+jM8xFatjnFmBYogHT8DDxoEYgsGpiwMAt96yTUjn" +
                "xMISJXdauncFOEUPS+GAhZK6QkpgtJWBkaj+oVGDdRIaBPEsBKrStohs+1DCE2CMYuGo4xxmKYeM" +
                "8OCVKEy8ao+PRG3T/M4wMiNawAMTX0kexKJ88d7qN9PGj8B5t7WjmIky1XRUYt7X5vv82Yo0mFR0" +
                "eJhAEhtbUGzp3YL+Eht/rZph0ackUH10gJJL4c3ivEuEAM0Gj2Kfa9gyYTZwnkky8UNALfZUkljP" +
                "DyooECTAIgtUsnFS2ma35Q5cvKAGUOb0r4UAiGLX5sZrZhMqHwPNPI2Ehiw/2naaXTTa6ZyP1eU2" +
                "3CLnC7RF1D6jWdULXX0kcQ4UX1K2PvWSdCpqZK6Ti1rRzsNSd0qPa53MUndKj2ud03RU4FdaxYmE" +
                "Dr9ZBrd2hCuqdTllBPmtopuABVRP/9k=");
    }

    static byte[] lzfseBvx1() {
        return java.util.Base64.getDecoder().decode(
                "YnZ4MQUAAAAAAAAACAAAAAEAAAABAAAAAQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAEAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAYnZ4JA==");
    }

    static byte[] lzfseBvx2() {
        return java.util.Base64.getDecoder().decode(
                "YnZ4MgUAAAAIABAAAAEAcAAAAAAAAQBwgAAAAAAAAAAAPAoAAADwKAAAAAAAjw4AAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAwKMPAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAGJ2eCQ=");
    }
}
