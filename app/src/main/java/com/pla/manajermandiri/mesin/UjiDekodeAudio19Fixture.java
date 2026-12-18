package com.pla.manajermandiri.mesin;

/**
 * Fixture QCELP laju seperempat susunan sendiri:
 * kepala QCP dan muatan 7 byte pertama bingkai
 * laju setengah sampel publik 13k_var_half.qcp
 * (samples.ffmpeg.org/A-codecs/suite/QCP/) diberi
 * byte laju 2, 200 paket. Belum ditemukan sampel
 * enkoder nyata yang memuat laju seperempat;
 * susunan ini diterima ffmpeg dan berkorelasi
 * 0,997221 lawan ffmpeg (600 paket), geser 0.
 */
final class UjiDekodeAudio19Fixture {
    private UjiDekodeAudio19Fixture() {}

    static final String QCELP_SEPEREMPAT =
            "UklGRgIHAABRTENNZm10IJYAAAABAEFtf14VsdARupEAgF+0uX4CAFFjZWxwIDEzSwAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAcBcRAKAAQB8QAAUAAAAiBBADBwIDAQAAAAAAAAAA" +
            "AAAAAAAAAAAAAAAAAAAAAAAAAAB2cmF0CAAAAAEAAADGCgAAZGF0YUAGAAACz0K2U4AAywLO4tYf5SKZAtDYuhnybdUCtOiFpFgA" +
            "ZwLbLTjpVwmJAtZt9UvtKUQCznjPZ+rodAKOeMfh2TFcAstYxqXe6WwCVrg2a8rjZAJTWPA/VtJxAknoxFXJouQCOlh1Fs7aZgK+" +
            "UiRuXlyaAqaQ2+rdIW0Cr+C4hc7RcAKrQtfsSuN5Aoj+49nvP28CjG3j0WjzUQK8bTJKafJkAr1tty7oaX0C0Pi4oeLRSAKxeDLk" +
            "Wyg0Atj4dWNauigCnPj36VqxYAKO2CUpUoIxAqzYNyRK0lACt3hXLsuLYQKbeFevysNpAp5y1FHK8pACvZDXC+VjpQKf4DUNT0mx" +
            "ApfAVEVNa6UCqcDURtNZqQKpwNAUywioAp3A0MFDesUCvcC7jsPprQKnWNqCw3uaAtN0VGnTbOQCuai1JNea2QKbyLUL2ADUAqjY" +
            "NW5RAf0Cwm0GafGV/wKw2Ecs4dj0AqToDQJd6tACneglC0oi1AKX6DemyhHQAqnoNwZJufkCmeg1BVP6LAKvwjcPSXrVAqbotwdJ" +
            "HPQCmeiHDclG3QKX6CUnQ/EkApvopQTDS60Cl+h4jcviKAKm6FQGuwwoAo3opAVCKLQCmehkDTh57QKmbpauwUEWAm+wmqHr/4sC" +
            "w2KGSc2CjQK4/tPk+wcCArl4sEp6u5kC0XgxYW6AmAKqwgZMYXl4ArHohy7rAYgCgPh2qdsSoQJi2CUJW+qoApnodSHbamUCsZh3" +
            "BstocAKJ6LYt0aipAqnoJwbLOowChuiHL8tSVAK02LUGwsG1Aoqdh+fPTMMCn3114ftHnwKpbrXk+Q1cAtKeten6o5wChP4H6eup" +
            "cQLE/jFBc1F1At94u2Fg6XgCy3i7X+lxZAKQ+NXh6LulAtz492NnCokCv3g16PHM5QKHePVB6/BFAsd429dz6ZwCiej0TVr4mAK2" +
            "6DJO0OJ0AobokMFK0oQCl+h7icvZYQK26LQuTuFxAoboNw1IoGECluh1DULadQK26LcGuuN5Aqbo1AbAM9cCzP7GSUGM5QKY/jph" +
            "/381Arl4sux2idgCsXgz5OrgXAKxeLnk4oloAtF4JqHiYAQCum11LlrAkAKw+Cgm0alBArD4uAXawTICjPglJVJKeQK7eCQGyoGU" +
            "AqGYMgVLAkECoZh2LsoYJQKBmDUNQnmdAt5yVDvC4JwCt5BVrmSSlgLHsLWhTtFtAr2w1CZW4nUCqYCXAk7qzQKXwHvpStJpApfA" +
            "O0lG6qUCluhTjcNSdQK+6PRGSuNhAnoSNmVaf3AC3E5F02z2MwLNeLIZalPqAlGYapP3qYACwYLNqeOgyAKW8AYt4moxArfg+gVO" +
            "SSACt8B6BdZKMQKX4PVPymExAr/gMgXOcTECv8A4ik5KMQKiqGUiwlE5AqbIpSS6ciACvci3BrpMKAKLaDlRPiEkAuYQpKZWXwsC" +
            "bzBUrc+xKQJ2sLQPxlEhAr2gtwVGYzECvaClJspi7AKtgLUGRlotAr2gtg0+UTUCvaAGDT5TLQKvwLZGvko1At5ymVXGXF8CfJBX" +
            "rV0+XgJ2sNYn1slsAqTi8ETO7HMCwsIGUfLCjQLSwgZh6UF1AtrC09NmwcwCzm41a2MidQLInaXrcTy2AssdZ19xarUCXgtFW3By" +
            "LQIzPeHeaADVArU1xEpwWnUCxgt1Xnbi4gIkFQbQ9uJxAt4LBuby7AUCyIu0Fug2aQLUwTVq+gJ6As1Zt9348i0C3XnUFX5RgALd" +
            "eYXW/urJAlVlORV5iRkCTMkyn/mJcQJXeTsf/uLJAgzZtdv2o4YCHNnRk/EC4QIbfncX8EMhAhzeNVt7SkUCEPayl3tCsAKVfWMe" +
            "dzuBAppO0dR/Q+ICil2SFvECQQISXfXX8opAAl19UNXpAkQC3X12GmhDRQLZdofdf0KlApl2NuF3Q0ECgOZ16enJpAKA5sXp50Mh" +
            "AqlmhU5ugqECxn3H3mdERgKtNTLm+FstAjM1UNDwXXECNhUxEPbjLALcK3cecuotAtwrx9V24gUC1gtmQ3oLBQJdC+GTdgstAlMd" +
            "ROvwWwUCSXZl02rqcALSfTXf6FsJAl8uRdvqC5kCXz3FW3bjmQKNXgQ/eTRxAp8eB2n1MXEC0m6622kzcQLdHYVb9uNx";
}
