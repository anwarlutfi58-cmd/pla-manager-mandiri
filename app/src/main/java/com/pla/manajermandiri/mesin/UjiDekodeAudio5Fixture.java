package com.pla.manajermandiri.mesin;

/** Fixture Speex ffmpeg (nada 440 Hz 8/16/32 kHz dan suara
 * mirip ucapan stereo wideband) untuk UjiDekodeAudio5. */
final class UjiDekodeAudio5Fixture {
    private UjiDekodeAudio5Fixture() {}

    static final String SPX8000 =
            "T2dnUwACAAAAAAAAAADjJ0NmAAAAAMKEAQABUFNwZWV4ICAgMS4yLjEAAAAAAAAAAAAAAAAAAAABAAAAUAAAAEAfAAAAAAAABAAA" +
            "AAEAAAD/////oAAAAAEAAAABAAAAAAAAAAAAAAAAAAAAT2dnUwAAAAAAAAAAAADjJ0NmAQAAAARgk+QBNw0AAABMYXZmNjIuMTIu" +
            "MTAyAQAAAB4AAABlbmNvZGVyPUxhdmM2Mi4yOC4xMDIgbGlic3BlZXhPZ2dTAAR4DwAAAAAAAOMnQ2YCAAAAQscYHxkuLi4uLi4u" +
            "Li4uLi4uLi4uLi4uLi4uLi4uMFSYItIAAGjo6Ojo6OjogKHAXn9YWu9kR4DXTCF9IUUpMpWk645H2ihgZ9oaFzBUmCLOlOHOS06j" +
            "brWuhspwcU66h3zUbrXlODEYLiXbPlvuMpwebxBouCPfMKcwVIIgzpQd/oCo6Nlo+GjTmsMJlFwXbJhhJVG7JFgebXo6OjKHroAu" +
            "0SUTCykXMFSYIs6mJpSVsMhpRjDIXG09BvwXWnp3p2V2o7sgwU4xCiYyu1vQHEHnHS2pBzBUgiDRuRzG0S6k9IIA/twOgaW3PDwk" +
            "NqilUSnAJ7wr2jo6MoeSkmQcniUfBxcwVJgizrl+XvDIKWjuTQlcbMS8Rn0XT1DqZXaoL6gnrSYNajK7TaIrqMUT2IwXMFSYIs6V" +
            "Ha4gAyFCSHhaSnC2eEdqdFR65qU4Jpw5M56aU7oSnBYRBM8NbajFJzBUgiDOlB2OwNzZWVl4aNOawwmUXBdsmEQlUbskSjIWWjo+" +
            "EoeugC7Ydha3FRcwVJgizqYmrOUwrtBGMMhcbTZwuw9MmHenZXajqnjNJo0yOjK7W9AZAemlJRXXMFSCIM65Hcb5+5j0yID+3A9B" +
            "pbRkfCQRoiVRacA+ZCvaOjoyh8KUrZXbLw8GtzBUmCLOuX7O8LXI+EhIRErM4zB7UJxQ5HBldsUkUEumIhoyMrtPQiZozmvTEhcw" +
            "VJgizrma+GiktajojoDcjq2hezF4iGCDZTgyGtm2XNrJa5KcI2ZBLTYWuy8HMFSCIM6UHd6AwejZWXho05rDCZRcF2I6TGVRuyRK" +
            "LjZaOj4Sh66ALtElEwcVFzBUmCLOpiaGJTDIaUYwyFxtAlKcN+RYd6dldqOqYbBWkQomMrtb0BNMFdCsCacwVIIgzrkdNB7jWUWB" +
            "gL7cD0G9LKR8JDaopVFuwCxdNl4WWjKHwpyt6QcVHRa3MFSYIs65fl7wtbT4SE1ESszTB7oam69UtaV2qC+4O+vaLiwyu01SK0jB" +
            "DGiMFzBUmCLOlR2OIAMhAgcNeEqQynhfYLB691plbl07oFg9n62IErcp3fqfTt+8G3cwVIIgzpQdzgCo6LXo+DXTmspJmGDXbJhE" +
            "JVG7JEorvhor2jKHrokgZpUUnzBHMFSYIs6VwpTJLQU4yLDNXPc1XnRkHHeKb2V2o7sgwVIWSjoyu1vQE2C5BSUZpzBUgiDOuR2m" +
            "65pEYDgA/twPQaWspGRcRDilUWnANEPWVpo6MofAwmKcmIkfBrcwVJgizrl+AwC4tii1zURcbOTFVIemj2GgZXbFJFBKnhouIJK7" +
            "T0ItqM2t1JwXMFSYIs6VIyYghqUBkMgeypE3gF9Ut7R3QOVubDvzcXYlYE4StyDcIp1JorqbpzBUgiDOlB3+gOBZWVl4GNObAwmU" +
            "dpxiFHwlUbskTD5tfgY+EoeuiS7RKRkDBRcwVJgizqYmhiUwrtBGMMhcbPpSuy9kR7ZnZXajqmGwRpoCPjK7WdATYhcdJwkHMFSC" +
            "IM6VInCOiWzIzVyFXA9BvSQUfCQ2uKVRacA0XZ4WRjZSh8KUrZXbLw8Ihw==";

    static final String SPX16000 =
            "T2dnUwACAAAAAAAAAACQ3j6nAAAAAHWaC4UBUFNwZWV4ICAgMS4yLjEAAAAAAAAAAAAAAAAAAAABAAAAUAAAAIA+AAABAAAABAAA" +
            "AAEAAAD/////QAEAAAEAAAABAAAAAAAAAAAAAAAAAAAAT2dnUwAAAAAAAAAAAACQ3j6nAQAAADtkpN8BNw0AAABMYXZmNjIuMTIu" +
            "MTAyAQAAAB4AAABlbmNvZGVyPUxhdmM2Mi4yOC4xMDIgbGlic3BlZXhPZ2dTAASxHgAAAAAAAJDePqcCAAAAw/bGZBlWRjxGRkZG" +
            "RkZGRkZGRkZGRjxGRkZGRkZGOFSYItEAAH///////////////4Fh///3Ot+bbf/3OoqYAPbPuTDMuSWPoJZi9c/E66PcckYmYtEu" +
            "P6qZNjs79Kurq6urCrwpWrqwq6urq6sKurq6urcwVJgizgNeOO5ZSHmY6JTKcShpreinHRdcZTgntN+4WjNYrTKcLam8Nk5oiIcL" +
            "OGCrq6urqwq6urq6sKurq6urCrq6urq3MFSCINGUHJzrbWjZaPg105qKcJRhHHwUZCVRJuROB7omPh4Sh6BuHdYV5x8JGjhgta1g" +
            "ta1gta1gta1nMFSYIs65fmyRODW1qO9IXG0DVGQ81JRi32V206ArvS1qPhuSu0XAEScGLe8d2zhgq6urq6sKurq6urCrq6urqwq6" +
            "urq6tzBUmCLOlR3KzhSbSQzIaNyOut0Zd4Qvfc5lOD9EWzooYMAjUpwH0aAeh9QfTFs4YKurq6urCrq6urqwq6urq6sKurq6urcw" +
            "VIIgzpQdoBE1wcjo2WjTmwG9JCIUYRxMpVGEwDNKPhZaNlKHoMECn28wSDcbOGCrq6urqwq6urq6sKurq6urCrq6urq3MFSYIs6m" +
            "JoNLebYtdh6o3GznQGiwZDdnUGV2qDehioM6LjIyu12X3svWFdcd6zhgq6urq6sKurq6urCrq6urqwq6urq6tzBUgiDOuR3mawV4" +
            "HrXOANwPUFKcGvR8F4tlUUWkXNi+Gj4eEofAZT3VuykPDws4YKurq6urCrq6urqwq6urq6sKurq6urcwVJgizrl+FJEoyDWohQbc" +
            "bTNUl2aYdrVvbm3Xst4mMj4FwDK7SbAbxNiB603bOGCrq6urqwq6urq6sKurq6urCrq6urq3MFSYIs6VHfoOwJsxOEg03I7Up1JY" +
            "QqcDWqU4LJhbzFGZkyYynBomIhuT2LkeKzhgq6urq6sKurq6urCrq6urqwq6urq6tzBUgiDOlB0Avoh4KNl5wlObAb0kGth8JqRl" +
            "UZOgK706Pho6Moegy3QfbzEfCQs4YKurq6urCrq6urqwq6urq6sKurq6urcwVJgizqYmgzI4qIhtLoVcbMuZIjBkD29QZXbFP6GY" +
            "ajoyHhK7XZIoKcUV3zYbOGCrq6urqwq6urq6sKurq6urCrq6urq3MFSCIM65HYFPMMIuqU5A3A9KSuRa9FRv9SVRdiRFvm16Ojoy" +
            "h8BuGdHtFJsvCzhgq6urq6sKurq6urCrq6urqwq6urq6tzBUmCLOuX4gkSjIOKjgCErMy3fEuQC6ZA9ldsTIG70tfgoyErtDgBEn" +
            "Ab9LC9s4YKurq6urCrq6urqwq6urq6sKurq6urcwVJgizpUd7X6UqhiMmDFcjqkkACp0dfdOZW5RRSIbtmA+97K3Ie4d2bixC9ab" +
            "OGCrq6urqwq6urq6sKurq6urCrq6urq3MFSCIM6UHaA+0nhI7jX4U5sBpaQa2HwmpGVRk6AroU3aOjoyh6DBApVT3AhJCzhgq6ur" +
            "q6sKurq6urCrq6urqwq6urq6tzBUmCLOpiaDMlWoiG0uhVxs0xkiMGQPb1BldsU4oZhuHhIeErtdl9YZxhmogKs4YKurq6urCrq6" +
            "urqwq6urq6sKurq6urcwVIIg0ZUhARTbzUjpeMhcDopSlFx0VFiLZVEj5FmyBiZaPhKHoG4Z0e0bKy8KOGC1rWC1rWC1rWC1rWcw" +
            "VJgizrl+FJFtJLiosIhKzRGXQy2ggRdcZXbXqBu9MhBqLjK3ZApCJB9L2iQbOGCrq6urqwq6urq6sKurq6urCrq6urq3MFSYIs6V" +
            "Hm0elNtYNjivSpEHUxBnd3RYRCVuX7U3V7BKa1OStyKWGdYqkz/YKzhgq6urq6sKurq6urCrq6urqwq6urq6tzBUgiDOlB2gEUR4" +
            "eFpZeFObAaWkGth8HFplUZegO+wt2jo6MoegxuKUnzkVFxs4YKurq6urCrq6urqwq6urq6sKurq6urcwVJgizqYmgzIxNJptb6jc" +
            "bM2ZIjBkD29QZXbFP6GYajotcjK7WpIlucYV2ICrOGCrq6urqwq6urq6sKurq6urCrq6urq3MFSCIM6VIoEU29nEKUI43A9KaIxt" +
            "LLwuYSVRdiRI00YmMjZSh8BlMGHoSQ8PCzhgq6urq6sKurq6urCrq6urqwq6urq6tzBUmCLOuX4gkSi6WTYCCFxtIYRkPNS2tUdu" +
            "bcDMkI1yPgmcMrdkCkIkEhvaJBs4YKurq6urCrq6urqwq6urq6sKurq6urcwVJgizpUjag6GUC6eqQ9KkQdG0Gd3V7pa6ZlYAcMh" +
            "mHmmk9K3LelsWMwYP9abOGCrq6urqwq6urq6sKurq6urCrq6urq3";

    static final String SPX32000 =
            "T2dnUwACAAAAAAAAAABRSFm3AAAAAI9AxmsBUFNwZWV4ICAgMS4yLjEAAAAAAAAAAAAAAAAAAAABAAAAUAAAAAB9AAACAAAABAAA" +
            "AAEAAAD/////gAIAAAEAAAABAAAAAAAAAAAAAAAAAAAAT2dnUwAAAAAAAAAAAABRSFm3AQAAAAsL5hcBNw0AAABMYXZmNjIuMTIu" +
            "MTAyAQAAAB4AAABlbmNvZGVyPUxhdmM2Mi4yOC4xMDIgbGlic3BlZXhPZ2dTAAQjPQAAAAAAAFFIWbcCAAAAtfhy+RlaWkBKSkpa" +
            "WlpaQEpaWlpASkpaWlpaWlpaOFSYItEAAH///////////////4uh////zxs+v////Bl4ANHUCb1DujuP+9d9YzHga6ymqkcmmcY5" +
            "+ndGOyu7ZKurq6urCrq0Lzqwq6urq6sKurq6urk79ElrOFSYIs4nXI2+9Vm+bhFAi9O54spwpDS9dyxy9Ie/GEJ9JTg75l2btQWb" +
            "y3dBnW0ynA3cq3Zcd3zCu3Pie3s4YKurq6urCrq6urqwq6urq6sKurq6urk4ZJykMFSYItGU4HTBrs2FCGu0ynA7A2a3vC93B6U4" +
            "BpvqTCu+e9CSnA37LBcT1R9F2jhgta1gta1gta1gta1pOGIQhDBUgiDOlB3UkXF4SOi1+FOawb0kHHe0V0ylUbOgLio+Gjo6Moej" +
            "mkKRBx8Nows4YKurq6urCrq6urqwq6urq6sKurq6urk4YhCEMFSYIs6VwoNSX5swtbipXG0vWRX6bTfXVuV2qDuhhs2eE14Su2iy" +
            "JSnHBacQqzhgq6urq6sKurq6urCrq6urqwq6urq6uThiEIQwVIIgzrkdofDFdm7CTiBcD0pSoNrspG5pJVF+hEwnuiY+GjKHwG9J" +
            "3p8EnRUbOGCrq6urqwq6urq6sKurq6urCrq6urq5OGIQhDhUmCLOuX5lmnaOlyplu51+pxhcbNQfXpIZzd3byCTOXeV21DlmV/M2" +
            "GePjCR0YsrtH3Eah8relRl0PkNWLOGCrq6urqwq6urq6sKurq6urCrq6urq5OGIQhDhUmCLOlR2E/kgPPAm0WfuwwydcjqZ8vJ7d" +
            "TPgFv6OKM+U4NvQsSb7k/vp+aJnskpwN83KN8nN8ZBqtxiHbOGCrq6urqwq6urq6sKurq6urCrq6urq5OGIQhDhUgiDOlB25v//b" +
            "an/Ln9+kPrNTmuiY4uS0tN0b6aefSWVRtDhfNtv/4MXewbMFsoej7cq+prYM1Dy6oee7OGCrq6urqwq6urq6sKurq6urCrq6urq5" +
            "OGIQhDhUmCLOpibREXX5EXMoFoy7l0lcbTCIfa0uzLyVqYPunCV2rl596VpyR5Yr+g/msrtXN6n9ry5Ls1cwGNJ7OGCrq6urqwq6" +
            "urq6sKurq6urCrq6urq5OGIQhDBUgiDRuRzGdil4b5gRYNwOimikdyy8L/slUS/kXSe2WivaOV6QbvkfCQ0YPwo4YLWtYLWtYLWt" +
            "YLWtaThiEIQwVJgizqYmlJWouOhEMIBKzPh/QzEiMFxPZXbXqBOhRpowchK7QuAbkhPUDR3bOGCrq6urqwq6urq6sKurq6urCrq6" +
            "urq5OGIQhDhUmCLOlR3FvkhnWOOxUfuMyOTKcKzPJ9eBn99BwHT5W+U4KhYsTL7ghXZ+avhGMpwek5PulqrIORcG8T87OGCrq6ur" +
            "qwq6urq6sKurq6urCrq6urq5OGIQhDhUgiDOlB25unrban/VmEuyPrNTmujk4uS0tN2L6aefSWVRtDhfNtv/4MXew/9v8oemRj1L" +
            "5q76ccl/2DmLOGCrq6urqwq6urq6sKurq6urCrq6urq5OGIQhDhUmCLOpibREXJ5UWkoVoC6N3NcbS+Ifa3otKiKcWBhTKV2rmB+" +
            "CUEH5+Yps0w60rtXN8t6oOpLs0Ge+2J7OGCrq6urqwq6urq6sKurq6urCrq6urq5OGIQhDBUgiDRuRzGSwy4b8gRcNwOilKg2uyk" +
            "bnslUSEvoD+wmjI2UoeQZ/BsGRkNFRo4YLWtYLWtYLWtYLWtaThiEIQwVJgizrl+lJE4aLiCeG1KzMh/dKkYmG3PZXbbqBOxbj4K" +
            "LXK7QbAZEhTMHw37OGCrq6urqwq6urq6sKurq6urCrq6urq5OGIQhDBUmCLOlR32XpSG9Wh56Mpwr2cQR2yWmJRlODuYrCFb86Fq" +
            "Mrct4hXcJA2r0ys4YKurq6urCrq6urqwq6urq6sKurq6urk4YhCEOFSCIM6UHbm//9tqf+Wc+swettOa6JsL5Ky/3YlOJyNB5VG0" +
            "OP82///gxL7D22pyh6RGPr6mrvP6yLqhOYs4YKurq6urCrq6urqwq6urq6sKurq6urk4YhCEOFSYIs6VwtGP+KWpcjo35k1+l9xt" +
            "PIh5Pyy0qIpxPzVMpXa5UHvzWjpyXZL8QEyyu2k3k6SgH5yXEwrvUYs4YKurq6urCrq6urqwq6urq6sKurq6urk4YhCEOFSCIM6V" +
            "InTg2fUnJZeRbbAkClwPcgf4P/0QnsK+/5gZ5VF1ZiXwV//vbxZtDsnSh8oCsk/g/tdkoYY7tSs4YKurq6urCrq6urqwq6urq6sK" +
            "urq6urk4YhCEOFSYIs65fuWbX46U1r1A16ilutxs7P9d5JMt9EfJJ2JS5XbUOO5X21wdYvsFJELSu06c6GHytLVGPHgQtvs4YKur" +
            "q6urCrq6urqwq6urq6sKurq6urk4YhCEOFSYIs6VI1W58nxaTmmAYcGM3UqRN+nECx5LUC8s/a44JW5bubbjufbyQqBMkBgSnBHw" +
            "ysumy6wUqXpfYos4YKurq6urCrq6urqwq6urq6sKurq6urk4YhCEOFSCIM6UHbm6ettqf9WYSfIettOa6OcB0gi03Ypr4lcZJVGl" +
            "uF1W2//uxd9/snHSh6Ptyr6mmvviPLGhYKs4YKurq6urCrq6urqwq6urq6sKurq6urk4YhCEOFSYIs6VwtGM2HMA6To09q3fmlxt" +
            "KBh9rSy0hXp+SMVMpXa5UHv/23/5Z8iJWpDyu1c3y3ksvkezQRrp2Bs4YKurq6urCrq6urqwq6urq6sKurq6urk4YhCE";

    static final String WB_STEREO =
            "T2dnUwACAAAAAAAAAADz4kWpAAAAACYg5lsBUFNwZWV4ICAgMS4yLjEAAAAAAAAAAAAAAAAAAAABAAAAUAAAAIA+AAABAAAABAAA" +
            "AAIAAAD/////QAEAAAEAAAABAAAAAAAAAAAAAAAAAAAAT2dnUwAAAAAAAAAAAADz4kWpAQAAAP7vFXwBNw0AAABMYXZmNjIuMTIu" +
            "MTAyAQAAAB4AAABlbmNvZGVyPUxhdmM2Mi4yOC4xMDIgbGlic3BlZXhPZ2dTAATxPQAAAAAAAPPiRakCAAAAmw4BJzJYSEhISEhI" +
            "SEhISEhISEhYSFhYWFhYSEhISEhISEhIG0hYSEhISEg+Pj5IPiUfHxYWFnSXHudoztqAAD///////////////8rG///7mCZ1///8" +
            "YGsEgA/WiP5dZ1ADDMOw3muG332C7SLcpJ4MlJvNVkWdMdXV1dXVpV6mnCXSVIVCQQ4Lkv2B+PN0lxtvCIW6trlBD668VUQYxNt6" +
            "sES85nTrFkTtf/WNE+l/H10XBx/lIMQ/KZmJOT2dsIg7wjqKJlf8mw6ojPagHj4iMnTlR6t0lxpvFCCrM71MATOqhiwbOVlXqwvU" +
            "5mZqplZs0FrsqE578yG15i3piCK5n5WjgcWdsJiJg21xHTuMx6uwt5iHYbWC+HHXiEN0lxpvFAuq8+9JWw+5WyzMzjnY11MS/Xlw" +
            "YxZMK+MqduTzXil49hA3ONGNPLr7wj2dsgDPZ2kQAPtN2pJQ09hMFk2BlvYhhKN0lxriQIULL/89TwDujygyRHcnvl5DB2PrGhZr" +
            "smGMgQiE98IzNcFu4Z+CR4J0VH2dsCHpLO7OFF+L22gIcTXJ/T0GwboEcKN0lxthgIW6re9YWKHWGkYq/HXyy94mYVxKGnFK71o0" +
            "fR3DFe+yXT6v/LvA2RxB8d2dsZa9avkpAnzGd4roea+PwWYvMAfBVqt0lxriQIQLZ71MwOqX9SXVTtU3vkZX6v5VePIZW89dijMi" +
            "NJl/FUYoGRyqZgWSRqWcMIgnG7F4hvwkNPpicbO075kC77daNJN0lxtvCCjLKRWhPHU8R8fVYPFfvgMWR3aLBmvqL0WstTm4enfn" +
            "ZQco/sDYGkf5gQWdiPExMYS8HMDJPqloYhHBXMoAmPzozVN0lxhpoIfK4ZGMTMxVzEwXiPCv1XsU6xLzy1yp910TEnmPK6WFdPIp" +
            "i2ZcGcR5I02cABptHe3WHKJxuqXgtdybw54Rpu567bt0lxhpg7OqYvVq3QfhFAYI+u9u09R2ar5MZ8dppFmD9rJ2Eziie4c3r5XW" +
            "wB5xh4WdkhuCf+/NjsikdFrwDgJeDYmGbpBCoqt0lxhpgyOqKT+bLIyV/FQPju3bqwZrEv6gYycW5GqtEwtJiKM/W0XtpTr4y91Y" +
            "c5WdkTTqQYotAKJ/0bp4ZoCcTIEA2AnkoFt0lxhtNyLJph9Ug6xbD7iMINInzqcT8H1qHKZo52UDs4ZbWnIGuwXy4YEjGry+5z2d" +
            "smHCTl58AM5EIMd4DYWKAkmLrWQhoNN0lxhtN4up14V3gVfj/ZsRfBG35KSn1+Dr7PZ2OWyDgTzrLRUPJGH2RYAmVdV70fWdsR/j" +
            "nGrbiZG4UP7RQjaAsTwX10j6qGt0lxnCQOZZog9pZfwaNwnFseu43qbr1Hap7BZ1Vfg/LTGYc4aSdFX3oNvCVAc9pI2dsTXeL+q7" +
            "heb8CS9gL5dmvX0E2FZ8TCN0lxhvESCKIrGcVfElPNPRkdGsvXSM9nZ4loIok+XnUEVbLx8OVC2sv8E9/EWkHfWcMCtvyeIOFDNP" +
            "j/TpCnqT4YIWb0sz1yt0lxxpoM1Zov+80JtIWS/B1b2b02NqecFr9A2GG2s1xe9OWfU5aZLhYo7w0mtitFlp5C33mmkHsoZrx2BD" +
            "alftnYkmSgpvsY+U3vvGaXlSSQwPAtLqqmTjdJcYaaCHylSx4QE5RhQl4MzqDOYpD5dEhgvwiH3iCfeIg7sntrQiu8De4MA/hLvF" +
            "nDBsbM9TnIQKpBRoUVldmQ7Lk45ohgCbdJccaaDOOiE5yNdEv/1iFQfYkoe8KbzdwBQBSQz1pE2YvLWIfOgJmOONCglk1RaAiKRd" +
            "9q0c3bpq0921CmDAZZ0oiSpEeU+KeFRbTWjcMR4zmB7GKAepO3SXH2GAhbqhUYlqFaEkP9vsG33RYhD5yZT3ncJJSVkSSQDZKBXt" +
            "awOZ3k/7eF4GyZ70PnFTQnLEaf4mksaE+W2dCRyrQjGylWAgHejhnjWlRo+hOIbaBtt0lx5vFCNK02+INmT/1tTJUU0KVwmQlu9/" +
            "+cd+mR4StCqRpWheXQ5sjRoDXiEBuuDSVC836YcARkMPLbGkMjSlnbLqH0DDKpTuk3mv6Ol27KPvgY1qs35zdJcfbwh2KyEVSTLw" +
            "CTm3lgyu9Q7YabeggaQwawavfT46WvfIfeh1JVXah/baKmsUeeQt9+cZwPPbasHsCHiAFZ2wbHTs2j0RvPP0GtAtUB5z0AHHFcbR" +
            "u3SXHm8UI6rUyVYc36dYHTQgw1MltdDe2utv8yZus7yqcBtYdRPpiNXk1QSZ3lS9QHnqmvSty1waHTFvJqr4DkWcMG8k7v1khvU9" +
            "un3pPY8ZWe+K+m4Szbt0lxriQIUaosmoz7/tPWYMldF53XaGSuYd8gYojnXqcEMoqwBEdEHzskairuGPix2dCPDCGANviBzYEnjA" +
            "4fxMQnGhAvzgw6t0lxhpoIWq1b2qx83VTKIV1dFeww1pNGkYBmn1hWH3ynSDSXy96uHl0MaGQksR8T2dsNBpLEOgAECZv8c4Ztpb" +
            "2maTrOct6sN0lxpvFAmqo/Op1W0nvIliv6vr3LPJKxIiIIcWF9Izuez3zqI6qyHtf/kZxFHEu02cgGZ/efeCAnZ2OAxwSendySqe" +
            "I6yc6ct0lxhpoIWqWLdVCTX0OI1GFCzIxB659pBwaRsJeW4jtaSHCj27O2Hz2kt3/T+VOMWdCXa9LooMluv2cwzBL23ASicYtOgh" +
            "idt0lxhpg88qJD2nzOnbrSKa/9Lu1/j6VmJxBwNpbdNqzlcvITzgO3CsPNblPZL6+b2dQWBEQm40CuqiTCYAjglCSQ6Wctl0EFN0" +
            "lxhpgyOppZ2bMtyz1MzVcS64xnNaNAlR7t3Jp2p9ixX+f/M7++b2xxT5ivaB8HWdsF4qtN2hgFD21nDIVjPvQgISAMaQ2Ft0lxhv" +
            "CAup3p2Z4oYSDJsB1pPX0uCEE+5WaWP34VJHswAyqJG1/BX2hli8mBf3hR2cMB4melZHAMz2k1fJPWJPwaoAJEXgDtN0lxhtFwk5" +
            "4W+GzEsp2PLiSXH3w/KR/L1s5M3qT90kcQCD7/0nNTetf3tuA2BAIp2dsFVb6xnYhqX2AswxwkD82/eLqBjJTON0lxhtNyCpqq+O" +
            "/+jsFC/DjvKXy8HHGhEGcAI5pGB5g3Fv8VcL7PXySLLBGRmC+5WdsLifcanvGAu9UAzY6tvnGOGK1eRa/vt0lwxtIZrHM96rRuZH" +
            "76iRdz3W/wUjSd/imLN0lxhpgyCK6/tBLqXNahSp3BcncExLqRnmkUkLvdD2/wmjW5Drpf7xJLnFOasRg8WdsaU5jfGDKWwKommQ" +
            "rqZcfH0B845P0pN0lxxpuISK6y9MACKgWBT57wWhHmt4ZqqGppecUsVwCbSX34y72Fb9pUlIi86BRimEFi6zHxGqsJv/C6coD4UF" +
            "nbCqWVmHCIbKkk3WwVTAYBhng5iI5B+7dJcabxRJWrI5cA4p3CDLyeY5OKkQi8nvhG4y/b3usfb6P+fyhwf05H+J36+BkDrFnDDN" +
            "pzSgbCJ6AtO+qW+VfYnKKxC26ByTdJca4kCFGzQ5fesG2wll18DbIINnaqv+CQ2yjYPA4z9WdiG5cwbyLo2XLLwATB31nUD0uWqQ" +
            "coKae9HciccNjEoeA6wOSrW7dJcabxQjq38vFDlWBhrz3SY/tq1/8i6yhUsAnq+xheswPK9TCfct7l8q4485wR+VnbF8BXkpLQR0" +
            "aAoSaecNxnkWhkBIQZC7dJcYkHtI+znXTGf0TizSFhXdpLaD7flnFOcWbq/LPlMj4yGDize8qoJ7gIhxmZmNnZFBwI8eSgSQugO+" +
            "cljPMaBCBxybqC3bdJca4nCUK0AuxiqXqvnaxtpeq6ZRLt52ZmvWUBPFdrWDiPWDERfnqB6DolwhxVeVnbJxh32vRwfW150GsQ2x" +
            "iBBjg13EdVpLdJcabxQjq0JfWvxmEk4Plg4hL7EDZ5CrEIYwkK/SeEl5dQGCOzht6fS7xkymBtmNHLDA0IAXOfFgRtgIEBN0lxpv" +
            "CCOqwl8szEjGzKXy1iNytUvgkUS3X4Nw78VQSj/jMxMs6R/1mvUa9ojHq6UdQhMpSIciqqQNuHu0u3SXGGmgtapET5YVQOzO360O" +
            "JRzxUv4WBmMU/lJzfbCmyKWDij0Ja/B1PuaJiYKtHR1BxhBpZYvwJRupgUuzdJcYaYiHKszXbOEPyBpPtMbn+rZGGeWVQiY+M9e2" +
            "BHsIPQYsB7mH42H34vRH+EfFnUAs8V1gCRbbmnSeaAdqDkRejnG46KTLdJcYabhKOl43XHxWFGX8lhypcsqkHkRsS1MSNj1ThJq7" +
            "QfN1C6qV77T1k3UegmedHYkA1LBRRKEpSHC04TN0lw3LLJ0Hh9kXetMiY18ckATRgbCZUdsm8IQJ2nGBQAEMIpc/dJcIbwi3NHWT" +
            "PHb0MQ3O7ZCjgAgQWSgeHVctHUzQxHSXCcJ3wy9JZvjNb/Y+JTMlo7ZdbQ1joqkTNoVFgid0lwhpiMcwM3dgsy3d3cLu45O2rH/3" +
            "dJcIaZfRSZvrF5jOPdx75cKTtnV7J3SXCGmg2TLmsc+7ug2fIJ7uk7av6Vc=";

}
