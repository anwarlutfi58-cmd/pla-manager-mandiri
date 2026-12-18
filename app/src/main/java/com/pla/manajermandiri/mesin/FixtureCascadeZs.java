package com.pla.manajermandiri.mesin;

/**
 * Fixture cascade 7-Zip ZS asli tertanam Base64: arsip dibuat
 * 7-Zip ZS 26.05 resmi (biner Linux rilis v26.05-v1.5.7-R1)
 * di VM 2026-12-18 dengan -mem=axp/-mem=axa/-mem=xaa sandi
 * "SandiUji123" -mx=1 atas masuk/teks.txt
 * FixtureZsAsli.isiTeksZs, dan yang sama dengan kepala
 * terenkripsi (-mhe=on). Biner dan arsip mentahnya hanya di
 * /tmp khusus bukti, tidak ikut ke aplikasi.
 */
final class FixtureCascadeZs {
    private FixtureCascadeZs() {}

    static final String AXP_7Z =
            "N3q8ryccAAS1AnBz7gEAAAAAAADKAAAAAAAAAKqvYOlH2mZk3bQV9exy3pY9MyUidcd/vcR6"
            + "Jb7WGWsfDl3rNg+6EXRMpucgCSOR3h15dzJl7SV6kEBYR4mIzNtrF8iNDTiLcfbYa+mi9n5T"
            + "HOfaeJXCkqqTr89GrMqK1daKyi8pNuUpUPCz2ZLzVCXSWolkwi1zCcZ7o8JWTLuluqtKFdg4"
            + "bj87jezy1OLSPoWzaUJcMdiwxE/puGFnbut2EDlkoDgVYr80NZr4gKLZJ6qFZuUcJyY3+GZY"
            + "ZmuFv/YJFFEIqumVGA9czb0OSeDM8SCVUVLB5kRAzOigk7bmN7SyQC2iGZwCW/7NOcEu/WKu"
            + "x247yVUpv3ltHosr0r96IHKNnse9laRq60WZhLG0RDwdJKHFCxFehvrbzqt6eyJYGa1Vu1NH"
            + "usFynqmZ8mEsQOURl3+rOPOD30+5HGSkRe1rkiSaZe73WYxRZuRg/3Pl1dFDRWZc1ZdQvFSP"
            + "U60nEjW7lRKjdGAqpQKN+6tt7J0OixBRZxNCnU0C1HANfDrGhJku9A8aO23dyw1B1twWd/4V"
            + "ArlGdZ7W792TpHSTGXxyiGhFOCesx3eNYxarCZExZDtFaEXAJVrHeq5rIvruiJzagmEVPjoT"
            + "O/qP4P2zhPuB1KR27X4GYSS4UreRCpsLCoVzeJlohce3T3BwFoxfagEEBgABCYHuAAcLAQAC"
            + "JAbxBwRa0/jnKicA8CwJRFDMTIkptDlHEzj4Exd01mSJEz92iSIVGY4ix5Fjt8du/Gcmc5W/"
            + "1B6amNMT2KTPboJR9RhydvLSjkeem2We4hdkSGehMbhf10NGv3gRR0T/ISEBBQEADIHuwBJX"
            + "AAgKAcj4YSoAAAUBGQUAAAAAABEfAG0AYQBzAHUAawAvAHQAZQBrAHMALgB0AHgAdAAAABkE"
            + "AAAAABQKAQBvavA48Y7dARUGAQAggLCBAAA=";

    static final String AXP_HE_7Z =
            "N3q8ryccAATQINqhuAIAAAAAAAB5AAAAAAAAAJHfw8v5WcVfe39kZMSJEPvL9R4UeqYLUAdZ"
            + "3+Vof0AstAbTZCixE4AE1ihvgwaZHEo6r79U0hwBbRexzK3RsrhGn/Hs7ni4ow/B76QV0UdP"
            + "gAJlUDMxSyLRRikoN+WhrDko+bipFIFJWNMQL9aKG4CEnJERqFe+KpyZ7eNSreQ0nNmST8UT"
            + "cRrCnuku9VkDhFRundWqrj63CEvt1JuV+R1gZ+5xo2mLiLZ5W2GKmMgSMdI0zPrB7o9jUa4o"
            + "LkmcH5bLaLbB92jrtj6emuVZOdUfGV/s7Vj6ZZ7OR4TtDzDy/L2MOJmA1N/Pbm664hOxLgJw"
            + "pUWNcuPCy1I/jfYld8q65/r9Q92Bpl33PsSNvjb/yzxjiRxRZ0F1yVHSWQ+B5M4YqQABT7JT"
            + "KHhNQq4AH96xNh+iCs9rU3XwOdcmUf0zzQO6/P3AGGJQ/IT355e+uGry4OukHXVJRym109v0"
            + "v5l/Aj1Ie8VSwAa2GgEv700RoEJjq1ulApZNH3Tg/BEyL1YKC/8wbJCBDDKp+pw57heKqaWR"
            + "ygYmy2CRmxxp6+pVnsgxnrJ9FC71zM/2oNSpsdyszx9IdHA0dG8H5mOQ9ojK22/QoAV6SC9o"
            + "lQG/tUuDDLqjPAP5NDVqrjhTLhqxIe41nOcJBn2NeIul/iYOdOx7Lvz/2jap3xRoML3vS84K"
            + "OruzbUmI6DoxJC/3fl4QhSCTyQN95zFBrAZ1doMLtmSPu1taGm/9U0wyPrSyFm51uJ3CEx20"
            + "SiPwAUjRImJsJhghUdWOQBAsJaj7t0w9RMojCFBwuEwOYRjxSa5FSXteF7ZaZWiWTjtsfKmk"
            + "YM+Y1xppsZ1fUuDT0gHFYuVjJTyUG+oP4A8eL+4fFPLez+AUP0n/8l2PGplkw+uk20TRfpiU"
            + "d7/lUaNfOZ3gX+aiIsmGzGoMs/5UXG4LC70XBoHuAQmAygAHCwEAASQG8QcEWtP4oa96X5sE"
            + "3oukY+OjuFd5h6iNWqow3SUlTo+CDs3KAS/v6u27uNzBAFzJ7AAbahGTyquYJRn8hQIZgL+z"
            + "zVTQh1thOdA3smA0ixbnU8GOsPLUO7TdlLIjeQyAygoB+GWHKgAA";

    static final String AXA_7Z =
            "N3q8ryccAAQtbz0Z7gEAAAAAAADaAAAAAAAAANrezju+zOJk5CFWRNBTPHbWbfLvOrMAy2io"
            + "XIqrNdctgDJB6rBri+GgcUiJ5j6nqyy6L8dQS1zU2w1WkKw9S18jCwl1FeQZqr1t8EyFmNNS"
            + "0ZNnWlj21xvAz/CjsjBFPUT4d8PsVva6RyCjLTjSp81Wx25+Ndg/5AZKX+ewH9iBxwBb6cg1"
            + "WTIF2v7/hB8h4SXSkjgIp+M5BcoMHDCRgIQ/JzRGTXo8otzYdmRBG4P9WvBufNxIU9wTMO9D"
            + "8wHTpJBkDd18qKt0IRZMITpJz7R0rYPP288cpo/oC3oUFE6UIiNzprVtM7X5CkcOoT87w/fz"
            + "YdWMDmUP0IUDAUp47u8tjko/PMmQGy+EilzOx2FE1ep/zs7pXEa0aad1W3PzturptJxaLK33"
            + "KgreOB6i+zGMNMNpEg9nFDZzhuCX+8+1/9Cnh3o2AzVjf7W9DGc9KwXQf769hG97fdO+ep4g"
            + "R3MBsVNk2s3ociIb+2q1lWmOozi0H6pa8x9bE8WlYdFml1p3471A2Wf6VCuL28zdY/+buFi8"
            + "cHP0fJ5Opq71lnbW/CznlbwEAUSBnCp3dTCxRpUv/aDVRgfag612iHKpAk24mj+cr8+KhQLw"
            + "9jzYaIkk2xseu2OaZAksETMy7HV/eB9MWxdnqpJLtX7bggMZVk/hwwEEBgABCYHuAAcLAQAC"
            + "JAbxBwVqk/hAP2rr4LHCjEwXM4PGkHRBuS19HMl2LWaGbQZMYrmt0KwDzBoAIiDyefhq55NI"
            + "YvHKeOXwfsA6+u/lY0HHMI4RnOLh1dtRVhlfFvylNnuptk8WhHS4do1iNrVnEWPJSLo0HX7l"
            + "PiHZyyEhAQUBAAyB7sASVwAICgHI+GEqAAAFARkFAAAAAAARHwBtAGEAcwB1AGsALwB0AGUA"
            + "awBzAC4AdAB4AHQAAAAZBAAAAAAUCgEAb2rwOPGO3QEVBgEAIICwgQAA";

    static final String AXA_HE_7Z =
            "N3q8ryccAASdmPudyAIAAAAAAACJAAAAAAAAADQpIVEo2t/gdJgL7+8flxVZ70YQh4lC4cdw"
            + "VjGzVt3CuJnug0BDtvks7xZjJsfIXLJvZYotH5Obs91NSQJ5+H48zcmRl0ef33PY7j+U3U5N"
            + "NJ+tEFzQpabmr4kAbpB/LCqZ4muKrw/JcGsQDSGrgA9zhwHjANqDinwELloXmun/3jHZA0gI"
            + "Vmf3PHBeaaQlrVobS4QVJSLG3WtqfrVvBzTBcAsSP+eQ9pn+oZ2x2ndaAaxHkMfiSSxJJW94"
            + "Tu6SA6m//yg7N3ioF1E2oB5RCeMb/kJcBp4L51AUH03zeqEjTMcNgsWLNBe6MyBq0cmvE6zX"
            + "nrN+VtXiCh83GNjsy62Z/oPDXpNszFckizyinoJavjOzkvPm7TwfryGhXBS1qEkzbsPbdP+4"
            + "n/6/BtdbRETl0Iv6soJ55OqbVxjgGrVTOTtM9hXyGSUKvaVZ1ThmX5TNc/vDvKaMkjMWTKsQ"
            + "Nmpqcr+T6X+RGM1JOZhqxvhlA6n0bE//wYmux9bJv2Pl4OsGVq1pYSrS5V5d6TyQFZUZMdMO"
            + "A/S6vrGZMZy5z6RiFmJIvgGWrxEeKXYZhyTGloKK1VsB/YZKXn+2Uv87k+9WsQRHR4w8l7oE"
            + "cPI8J7IFu+I40vhTcCjCBPswc2fgZQL7v5wbPZyIQ8ZlbiEAJdSl1dPW9glFHyQ6uPgjqDPZ"
            + "R0Xbom97CxGoFyIsSXlymtYit39nqHho97oDl4Xw5zVG3aUjugfS2LHDjBmVFVIk4stW1uVc"
            + "/HtachQdGyDdL3V+8QCvYKPOFIKX3DnLaLyQ5bHSvjHHoCPYvcRwxCodomT63g1i1NI3xVqU"
            + "VJHWzjeyNyCznWQbvWYfth7WmIjyJQX6QuMtolUMw/fWsz9ANXeVobCutmL7I3WHbS1azNbI"
            + "GNzjof4LUCwG1pVzfQ69KE1isPLUK7KIR2kFBpfuEGpU2OA61wc8A8KbFwaB7gEJgNoABwsB"
            + "AAEkBvEHBWqT+EqQ3j5DzaS6crVB3avYHAo03VIuGOMaFYfMpxd4xC+IbZDAywvud9yLOGP8"
            + "lmn8KjiTyrl0ynLwF+nDDHEMi4A+FdERaW9PwQfzWpBx5jHx3+FMlGJQMRMz98KC0pfO7Sn1"
            + "LdSEK0mQDIDaCgHQ17DdAAA=";

    static final String XAA_7Z =
            "N3q8ryccAATBqeKZ7gEAAAAAAAD6AAAAAAAAAGyAJ92t7P0y7tISp4F9qsbcqLtpshfRfOVK"
            + "dl4t8OjLFkyIseh69uC3ir0j0kV8Ehf8MrbcJuT6S1P+sgeoczJEDDXeUEuJ1PiRlS54jX05"
            + "VScWdCQ2QzLmlVuT9Gf6JivVucBf4bFsIc2pcN+CvS8lM0ACJA9cyZHYsWRlrnWiAEomHXve"
            + "nTzfLjnW39eJFIFmE8d8MHnrgMG5Eo0hmbe6vkKlgtfGVS1K9lSEBu327cLEWOQicEj4vxtO"
            + "uf84Ak9Z5ucWEcYtU2ifAdgC3qu+e/XUXTLBBYLzyLb+xsxG8XXfhQKR3NBnYlOOnBEtS+ZS"
            + "RkMIKZWeKAg6QhuiLcIPibMDf3XIts4vZRWHH8kQFrX9cvBVdTRQHig6NxxMSwHNFjGX2GIS"
            + "YFgudjcUWmMLPihHch8ayO3zFqCN1AlqLDXDVeI8fAJQ8nxaZ5zxtHki+ZCzGz5sfbi584R9"
            + "icKnVT676xAINUMursONTpMbHevmaatGs0VKT8Am79w8UHWn8uJi2oqM6H9mky4KnVkuEr7N"
            + "+h7Ddsg05+OEIr9XYfXcf0Jz8lGcMdFxQKppp+pnaxsv7LVANuhLi0CpMFf6LbFJqK/AwOYd"
            + "YNHlEl/ln1N9YTNMxO5zFRbHt7nMGdJSs+9qp8/QSBCTe1hxEqLtKgEEBgABCYHuAAcLAQAC"
            + "JAbxBwaAitP4THD6D6KUMAC8bwPVHwolS7whv6Dvz2MBkdh0HcTzvRisEnMVaZ98iBCg2uyX"
            + "qIeoTthfH6K0lTNu5ZqBkjdM8ATbkVQDsxLVA8/l1g7vR9EPZcTmrT+Hz/gJfAtMLO9G6UVU"
            + "5Ya+kjzbJdfQaVVt2Z8Jf17EH+NM9RkOpNgFkeedhfTrBdY7XCEhAQUBAAyB7sASVwAICgHI"
            + "+GEqAAAFARkEAAAAABEfAG0AYQBzAHUAawAvAHQAZQBrAHMALgB0AHgAdAAAABkEAAAAABQK"
            + "AQBvavA48Y7dARUGAQAggLCBAAA=";

    static final String XAA_HE_7Z =
            "N3q8ryccAARzWgtr6AIAAAAAAACqAAAAAAAAAOJLyav315GjJHByflwnddNQOiPZ62hEbhs2"
            + "WFp0y2v62zlNSRCqlOUJKFiDT0a+wLP48c5YPiJEfuLL4FMxWbjR2waljGD/8LJYeoCkG/bQ"
            + "yBC0TUdwHiGrefjOltTFo9l0js+R+M7r06FkH2Bzdm5DVBPMaZy9twAofdljcFM/XZG7PeOx"
            + "ZUR56P0VRajR1r6NEUcGpyPktm//piBtA0/Cz83yGGYDNEvPGrFeCje3XEqi6yBfUAaLzih3"
            + "HeD8ZzDqXaFIfXFXDdR1a3sJ3u3NjuuUaxylzmdI4cmDfLkEQ9Ce7sLvpkdqO2VKW0nbYGMS"
            + "DUuGlx6YC4IYLtrSQpPCzNzcGywnDVQLnsB9bDmlzRggQXeOIok0DpiIK0nIgV08X48SVFUr"
            + "mOo/cydurOEd021mEvkIQ39Fu/uNGGyd0tk6SGQRD1tXpkfHejYwLY8gRNQEj+fMJiZqjb0f"
            + "19Qx+GOz1yaLBK5y9cPWTXeAyr78ZTyQKZCOEuPFQIZvMwzw3o5Si1A0g1n1ePkGOfbM8waB"
            + "04tg0SJfOxhgUhMWznQG+dxymJskwfttvxAQGFX360MOruyhZIbR0kHszdswFF9L2Inz+f2M"
            + "SXuqJ/eN7Q9B1RN2+eZJZBQ/DQJO9vBEvtO6rjgXlECchg8a24PNUQTwGf0WiVh6e9c+hbOX"
            + "Ddp9+IhfvONqQp/tdXBQ/QgFBp+6tgKVeLg15VESvW6mYq3gcRi2b1wECQ+d7kJoOXVDkH4T"
            + "AkGRBCODJqgT44IqyBIisSynEG9izb8cKBK0Z/dMKSRCKGlXFD33aFEoibK2G6i9XhmNJZQL"
            + "y+mkniE+kx/6pdgLLM0zSncGupbJME74lVsJxzEJvyZPZAXCtjXAzbBUKSNhhJrx95QQRyZh"
            + "+rvMYUSs9LZO1M5dWUOoKEIgLCecO+3FVpOPWw25NOrl4lRHBAna4ZX1t5MBJChoD3sPlNev"
            + "C89Lvr3CVhBT4Klc5nHwPqJNCsQXBoHuAQmA+gAHCwEAASQG8QcGgIrT+FtZCBmNKJ6GwuJD"
            + "zPhBJqAr4elB97QG/poNWMGrXlrxyiJLemrFUya8LGDnqi/4ygEx0aOVqj/b8+yQczDnqxqC"
            + "9sgY9UeIoVDJ+A7bcsClglEAT99pZa9XS6uRKBlLP07qvkSBFWxnZ15FEqlCvOkOMCxVV1z7"
            + "uZ2ahQ1AWfQCeYWpcso9XfQMgPoKAQz20ncAAA==";
}
