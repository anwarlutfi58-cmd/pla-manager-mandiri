package com.pla.manajermandiri.mesin;

/**
 * Fixture AES256CBC: teks polos 3000 byte pola (i*13+5), dibantali
 * nol ke 3008, dienkripsi openssl enc -aes-256-cbc -nopad di VM
 * (2026-12-18) dengan kunci byte 00..1f dan IV byte a0..af.
 * Bentuk sifat penyandi 7z yang didukung mesin mandiri adalah
 * kunci+IV 48 byte itu; 7-Zip sendiri menolak penyandi ini
 * sebagai penyandi folder, jadi ini bukan fixture arsip resmi.
 */
final class FixtureAes256Cbc {
    private FixtureAes256Cbc() {}

    static byte[] isiPolos() {
        byte[] b = new byte[3000];
        for (int i = 0; i < b.length; i++)
            b[i] = (byte) ((i * 13 + 5) & 0xFF);
        return b;
    }

    static byte[] sifatKunciIv() {
        byte[] sifat = new byte[48];
        for (int i = 0; i < 32; i++) sifat[i] = (byte) i;
        for (int i = 0; i < 16; i++) sifat[32 + i] = (byte) (0xA0 + i);
        return sifat;
    }

    static final String AES_CIPHER =
"NHSFc/jUKg4rfvSlWQgMlIOIiZ+tiEzn+n4w3bNmnVy6E2HWGjjZ/6+D1wZjy3XRhwOS/Xoc8CPj"
            + "3xwNuQgcmO3BuAG/1RKDm/ZNE+wZYgIsTqq43dBxYrhyRw3NbSm+iCQP+THabqGmEYv5oDZwpwqR"
            + "rPujic+tOLEvZFpq2b4lA5bkh5QiJ0uY243yESscmZrrZ9Ed3+upzoL5GvHznth7T8iuw9BxAXEZ"
            + "tAK/mhQBrXXRWEXSZT35EvknC6WcMof1UEcTjHF5nqA52BqOTkCXvhYsXo5TRscHDxS3kKU8bhJX"
            + "ArGKvShaydcAXGYQP0UOXUmdut4Kzy23ibS6YxWBOmrO7yoxNP0yl+f8+O3INRR4f3rZj43a6lfN"
            + "mBd6wGnwMDmQltNEEKKNGfFeNaDJCjHEKiyQ7g/HmMoxwcs7Ri8uNz+gb7k1wkJCcxSFIrSXYtsR"
            + "NMiskys1P4CHlEhxFuMA8dWaZl4y3aDM0zgijvbcKlXQTA9aW3pAo0W48ZAhjl/pwkBtdngQ+ayI"
            + "pBdGZjOMkFuUbPMAyn93JSSepjbiRPYQamDAl6J/ynV1/CVzdNiWqCs4cEVIYZ5U14f6v6uoL7Op"
            + "3BQOJFx7BVHJn/0t0rPB+JlTXfj5cHvJFtY2TaV7XzRxi+RD5w6OoIhVilTcAbRIePCrwgJtDMoG"
            + "Cb4LrbVVZnEZkP6aFnwhkB3hubnD4x7ZhusxmBnTHmdveKQJa1zFe4TOQ+hv/owtJY4heHwx74RD"
            + "0zTA1a9iLfnFWMc3c6JVg8Tdm1wmJl99sWQxu1Y9y7oNemhpdtnm/pxpTJgvstUqRlARS0ELWfsn"
            + "aBHy1TaemW1W+eV35EXonn7qIuRHDMbytC9Qdbj8V4raMr3GB6ML68Ds/G0Uo5y5aFG7izxfJoko"
            + "zl1TLIOuPJg+GGfFC9ofNXJEec1+FZ5vADUWX2y9KZtB103L5eooWW/kL6PN+oMc4NtKD90I81Py"
            + "oC9OeU5UdIIuVMYn7YNh9tyo6TgXQetgdE+XnZaJ9GDPkNkCNnvedbPPWfOVE4u+J3eyq2h2fcWJ"
            + "1eGSG+7FIW6cDXnIbCSocb3idVGkJVGiQ+xh2at0v8IzqGX05+dltIXt+Qtg/xuHofPJ2GzOlk7W"
            + "ahuY960ojyfufE4FxMFG3k8tzi3tQHVSbPW8ZEDBO32VdWimz1p0OViXiT3q7L/ULDzOd9I6+//H"
            + "9Do6Sp7kc4Nyy8npfGuJ09C5Ut6Ig158brXKr4IKcvDlw5aX1UKj7BUd5LEllADdPx0GRlD0W3N2"
            + "GCBpZlHUHkhyxKjQuXnHajFUkrZx3rMnmXraOhufj34F7Nb2hBN9ztmDFQXn0Y96L5r0xXgLmJ8d"
            + "th3mwbU19EGR195EB2LbQhcy/VL00rNNdg6X+n0cJIZRby3Fj24QwZNZK6qUrT22zp7TG9YmWeTw"
            + "R2DJE8Jn+u/UBGVDyekGlvqh2JrNGzMmQpggXPYlqzJgRrnx8fRDCjO7GWDIFx02wvLEimxxQW3B"
            + "xN9O6JAzSnBmBtWsbOVg8WRPQNVR6Y5EFtbJ5wGFwRjiMhLARETVQoKB+U6giQ5B3CFp64OKbuFO"
            + "yYszh2vx22QEOviSjdKeSoEDy8Op/fp1bqT+br6/l44xJTC9TmDnXjqNtRT/VlFXVfAYEPl/9mHq"
            + "ZOAoBKF1T48duNMCIwSVb3i6ZICYkuoPJsDsltwuOfhBV2sCqTU4ihLOTYowJUs9dLjlfpsKs297"
            + "6gK8tiSf7YrMMmgDXFwbnZ6rn66gILXSzkA73v+xYk8Y9r1os+gL+Tbyi91dRYXzLO8Vvbcunxy5"
            + "X9EngEcqAfgboEshwe02AbFTBGcgTUt+jFd94gNv0diUvN2V3cyRxtkyUimJFZgw80veCtCBM70u"
            + "cTgVNZnPlWT6LzPwN3WPDCtmrn4cVv1k2/kSCUdHEOBmdd3yYfKNtbRTTGydgMPb9aqxwMOo0fn0"
            + "e4j39+AU6tPADrSeLBLJOnUDAg+5ttR97K/Q1juk/8KYLGdERjZhC8Pyv8fPm6sMVKCaZU4A7jjt"
            + "ZdVq6bmXaQ1TGJLFeJyHOxFIClQ0QrCEfT9pDzjASBY1P6812P6j1iz4OyEz2AChip+gsEJGLeLp"
            + "3ekJxfLfH+mARF/Nyi+ctILP5G1MuqX8iE1fRku8cThE1O4PULiPY4zBZUHW+E/Dfl9r8yYKuxO5"
            + "uFrAB5M1vQk48Wl2n68DNCGusVexX/U0JKZxb26PHvi+qYiwTrB04fcQVxDjYUqHZSNgnss1mh2n"
            + "np27IXVTAlO9uN/2QutS1k34AtaOUHMxCBo5OTEI3H2p9IVeHfovdkuPWDhVxyzdfoT3X+x7P1Ez"
            + "GpvFXLiQJcSi1OOfGePSrTRw7l2goZlJX20yTSYYDZ422k7LTCSNfYIQDyRjJu5HkWGNuL9zKld5"
            + "4ce/tOOhyX7gnOLTj2ki69g8QBfNdhobd6uINwAxMnuaGP8evISCWMBhWZ3uWvejKhfG3p2d+Im5"
            + "OISimZXRIJ6j8LMfxbbgjC6XWtbcYtz61/LaoNKcUQxwZIjztlJjTsJDR6auunR9UY2aw7orqUNK"
            + "WEKw4GqmXfvhWM62HlT+uLybXGVCtbPvAgAcNQF95XqFadjglJ20bsI19A4f9magAkkTXgQbSMQM"
            + "aZwxElZ+I1IrQFz2WyuNDiqKVt+jlPYEAf+Ut994p7TrASL0foYIBHlzuHUz5QQX8jbLJVv+5ZuE"
            + "hnH04yoJKiyEoozZfp9c1E2fTTAmMaDH6AnsljR8Stgub03CNiEiKvs7G4VfNow9IA7h/mma1zTy"
            + "tAybyId63V9PdAV00Ii7FYXPoMaQjvd1JZtJHGBBvzmIuWL8D/7vniwHEdrsEGuUO+X/C4U6676L"
            + "8CnO9cjWrDDUnoYDsOKMf9s1/H+xPdZMTAHVw4LyVxs7mMXJo9e3fRAwaxirq3hypbAb0u0f5lPf"
            + "eztaiv2k2obPvVZjHoHB9ndtJiaJXPXB2EjxceuAfeRxO1dyj07VqLJmyZ7wQJyOEgijJ4x5E1G5"
            + "0y+7V6ePdu80ZbJ1njdsFe+B+OP/9qbXQo6bL5s4s/NJEd6Cuh4KxRq2Xy4+pF6dyKJ+JZBEcQN8"
            + "Gu8hUcH62pFncrhc2VE1wC81Q9aG9UWqRd4d7JdZ/Op7kJxIzoRlaqMz0jiu0dHxWOwnH32uEWWY"
            + "vCqSUm6VmI5C5BvLw5Bj60uXZfx4ShFX4L44Nb/PMSfIec1BPDyDguJDPcrZNzp5y8/gZyGNjWBn"
            + "gARzK4cuCld64V3TqNHnN7JHO95M7kx70+L1upqhfuvEpNfsCvZWNm/pB1G+yB5H0V0O0tYgC7p8"
            + "VxSNvlCMVjzk/pe6dzpJzlBDoIwtwcUNn0JtsuDRgoSnSUg1C2EtfTK++O81gAHqQ5VO+5OqZ/F4"
            + "cQzyF7XVPfc/i7GuX9LORaO2iAN4+5Pi3OWwrlCpt0q0OZiDBY4I8/W7cyvrgWu51At/m9IHp+Fw"
            + "wVndWChrT4aA6yLbUUx8HF0ozYEBfGxmnTrYqsnBrBdKL/nMwtKb0GJJvQJT0Z3HYa5pfcATAqbw"
            + "+MSQG7t+4W2Iox7R0uKTjaaz/aiNv0xC96KIZK5sGtUOrz/OA94j4CQphDdNoo7ekVqmzPSul2sr"
            + "+dQKUVPONTwaU6V6JoE4IZHgjWsIZk9vANwJsptFYXE6qCDs1ex7B/3y8YqQlMXtnFJDla88gQuT"
            + "Q25NsYWEs1Fga6FRqTKRnP04LCq6M61krVohLArYVKYQHxx0fGXc8UNqC7/4pWjp85qSekDFZlU0"
            + "aXVZSIizVsjxhbnVPFJDjT6WE1B17gy7OMW3D7K9LQJ33J2X+Oueh/H2255/254v2KUX5sSJgIcb"
            + "TSX/DteMYjuZE/JbbV3zJVG1Y5Ehjoh6qUYFSE2k0fZJg4V8uGUYZnD2xhFDoA/6IJbcouO4axr9"
            + "gkZMOmuuB+dcUdqoRng+m8t5eRrDfXqBRmsmtZVGI/t6G3Focs+VcKJGZpY=";
}
