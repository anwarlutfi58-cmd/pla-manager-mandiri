package com.pla.manajermandiri.mesin;

import java.nio.charset.StandardCharsets;

/**
 * Fixture arsip 7z asli yang dibuat 7-Zip ZS 26.05 (biner Linux
 * resmi rilis v26.05-v1.5.7-R1) di VM pada 2026-12-18, tertanam
 * Base64: LZ5 -mx9 dan Lizard -mx49/-mx19 atas teks.txt+pola.bin
 * (solid), XChaCha20 -mem=xchacha20 sandi "SandiUji123" atas
 * teks.txt, dan yang sama dengan kepala terenkripsi (-mhe=on).
 * Isi berkasnya dibuat ulang persis oleh isiTeksZs/isiPolaZs.
 */
final class FixtureZsAsli {
    private FixtureZsAsli() {}

    static byte[] isiTeksZs() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 400; i++)
            sb.append("Baris ").append(i)
                    .append(": pijat lutfi anwar babat lamongan "
                            + "sehat bugar\n");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    static byte[] isiPolaZs() {
        byte[] b = new byte[20000];
        for (int i = 0; i < b.length; i++)
            b[i] = (byte) ((i * 7 + (i >> 8)) & 0xFF);
        return b;
    }

    static final String LZ5_7Z =
"N3q8ryccAAQUsP+F7goAAAAAAAAiAAAAAAAAANzjnkBQKk0YBAAAAGgKAAAFIk0YbBAypQAAAAAA"
            + "ANFNCgAAn/0ABw4VHCMqMTg/Rk1UW2JpcHd+hYyTmqGor7a9xMvS2eDn7vX8AwoRGB8mLTQ7QklQ"
            + "V15lbHN6gYiPlp2kq7K5wMfO1dzj6vH4/wYNFBsiKTA3PkVMU1phaG92fYSLkpmgp661vMPK0djf"
            + "5u30+wIJEBceJSwzOkFIT1ZdZGtyeYCHjpWco6qxuL/GzdTb4unw9/4FDBMaISgvNj1ES1JZYGdu"
            + "dXyDipGYn6attLvCydDX3uXs8/oBCA8WHSQrMjlAR05VXGNqcXh/ho2Um6KpsLe+xczT2uHo7/b9"
            + "BAsSGSAnLjU8Q0pRWF9mbXR7gomQl56lrLO6wcjP1t3k6/L5ST+nSa2nkoinSWTH29GnSRvH29Gn"
            + "SRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH"
            + "29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29Gn"
            + "SRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH"
            + "29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29Gn"
            + "SRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH"
            + "29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29Gn"
            + "SRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH"
            + "29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRvH29GnSRuHSRaZG0JhcmlzIDA6IHBp"
            + "amF0IGx1dGZpIGFud2FyIGJhYhKYCGFtb25nYW4gc2VoD5sDYnVnYXIKNo8xNiuPMjYrjzM2K480"
            + "NiuPNTYrjzY2K483NiuPODYrjzk2K88xHS3HHizPMR8szzEgLM8xISzPMSIszzEjLM8xJCzPMSUs"
            + "zzEmLM8yJizPMiYszzImLM8yJizPMiYszzImLM8yJizPMiYszzImLM8yJizPMyYszzMmLM8zJizP"
            + "MyYszzMmLM8zJizPMyYszzMmLM8zJizPMyYszzQmLM80JizPNCYszzQmLM80JizPNCYszzQmLM80"
            + "JizPNCYszzQmLM81JizPNSYszzUmLM81JizPNSYszzUmLM81JizPNSYszzUmLM81JizPNiYszzYm"
            + "LM82JizPNiYszzYmLM82JizPNiYszzYmLM82JizPNiYszzcmLM83JizPNyYszzcmLM83JizPNyYs"
            + "zzcmLM83JizPNyYszzcmLM84JizPOCYszzgmLM84JizPOCYszzgmLM84JizPOCYszzgmLM84JizP"
            + "OSYszzkmLM85JizPOSYszzkmLM85JizPOSYszzkmLM85JizPOSYs1zEwJyzXMTAoLNcxMCks1zEw"
            + "KizXMTArLNcxMCws1zEwLSzXMTAuLNcxMC8s1zEwMC0HhxUvxzAtB4kVLgeKFS4HixUuB4wVLgeN"
            + "FS4HjhUuB48VLgeQFS0PMZEVLQ8xkhUtDzGTFS0PMZQVLQ8xlRUtDzGWFS0PMZcVLQ8xmBUtDzGZ"
            + "FS0PMZoVLQ8xmxUtDzGcFS0PMZ0VLQ8xnhUtDzGfFS0PMaAVLQ8xoRUtDzGiFS0PMaMVLQ8xpBUt"
            + "DzGlFS0PMaYVLQ8xpxUtDzGoFS0PMakVLQ8xqhUtDzGrFS0PMawVLQ8xrRUtDzGuFS0PMa8VLQ8x"
            + "sBUtDzGxFS0PMbIVLQ8xsxUtDzG0FS0PMbUVLQ8xthUtDzG3FS0PMbgVLQ8xuRUtDzG6FS0PMbsV"
            + "LQ8xvBUtDzG9FS0PMb4VLQ8xvxUtDzHAFS0PMcEVLQ8xwhUtDzHDFS0PMcQVLQ8xxRUtDzHGFS0P"
            + "MccVLQ8xyBUtDzHJFS0PMcoVLQ8xyxUtDzHMFS0PMc0VLQ8xzhUtDzHPFS0PMdAVLQ8x0RUtDzHS"
            + "FS0PMdMVLQ8x1BUtDzHVFS0PMdYVLQ8x1xUtDzHYFS0PMdkVLQ8x2hUtDzHbFS0PMdwVLQ8x3RUt"
            + "DzHeFS0PMd8VLRcxORAnLo8wOC2PMTgtjzI4LY8zOC2PNDgtjzU4LY82OC2PNzgtjzg4LccwLc8x"
            + "MC3PMTAtzzEwLc8xMC3PMTAtzzEwLc8xMC3PMTAtzzEwLQdwKy4HcSsuB3IrL8cwLQd0Ky4HdSsu"
            + "B3YrLgd3Ky4HeCsuB3krLgfgFS0PMuAVLQ8y4BUtDzLgFS0PMuAVLQ8y4BUtDzLgFS0PMuAVLQ8y"
            + "4BUtDzLgFS0PMuAVLQ8y4BUtDzLgFS0PMuAVLQ8y4BUtDzLgFS0PMuAVLQ8y4BUtDzLgFS0PMuAV"
            + "LQ8y4BUtDzLgFS0PMuAVLQ8y4BUtDzLgFS0PMuAVLQ8y4BUtDzLgFS0PMuAVLQ8y4BUtDzLgFS0P"
            + "MuAVLQ8y4BUtDzLgFS0PMuAVLQ8y4BUtDzLgFS0PMuAVLQ8y4BUtDzLgFS0PMuAVLQ8y4BUtDzLg"
            + "FS0PMuAVLQ8y4BUtDzLgFS0PMuAVLQ8y4BUtDzLgFS0PMuAVLQ8y4BUtDzLgFS0PMuAVLQ8y4BUt"
            + "DzLgFS0PMuAVLQ8y4BUtDzLgFS0PMuAVLQ8y4BUtDzLgFS0PMuAVLQ8y4BUtDzLgFS0PMuAVLQ8y"
            + "4BUtDzLgFS0PMuAVLQ8y4BUtDzLgFS0PMuAVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0PM+AV"
            + "LQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0P"
            + "M+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPg"
            + "FS0PM+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUt"
            + "DzPgFS0PM+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0PM+AVLQ8z"
            + "4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0PM+AV"
            + "LQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0P"
            + "M+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPg"
            + "FS0PM+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUtDzPgFS0PM+AVLQ8z4BUt"
            + "DzPgFS0PM+AVLQ8z4BUiKHVnYXIKAAAAAPO51A8AAIEzB64P1Z1oXhck0/6zhXfKD6Z85huZjLAF"
            + "pq7wiWNkfp32AbLpR4uevtn3nW/HS5NH7iHpt8PJ8Y3HAUx9h1xm5DkpxOhUOtFwJPNlDEiPeDV7"
            + "VQA443UHzNCj6KlSTn08075Dwou/RMMwq1xmwC+WMXe1IKwAABcGinQBCXoABwsBAAEjAwEBBV0A"
            + "EAAADICGCgFt8a2bAAA=";

    static final String LIZARD49_7Z =
"N3q8ryccAAQAJ8Vk4QcAAAAAAAAiAAAAAAAAAJg40HFQKk0YBAAAAFwHAAAGIk0YbBAypQAAAAAA"
            + "ANFBBwAAMQAAAAAuAABJAEkBSQBJAUkASQFJACQESQAkBEkAJAT/BhIANgAdAjcAVhM4ABAnOADK"
            + "OjgAAAAA5gEAf3h4eHh4eHh4eHh4ePn5+fn5+fn5+fn5+fn5+fn5+fn5+fn5+fn5+fn5+fn5+fn5"
            + "+fn5+fn5+fn5+fn5+fn5+fn5+fn5+fn5+fn5+fn5+fn5+fn5J5U3+fn5+fn5+fn5eXn5+fn5+fn5"
            + "+fr5+fn5+fn5+fn6+fn5+fn5+fn5+vn5+fn5+fn5+fr5+fn5+fn5+fn6+fn5+fn5+fn5+vn5+fn5"
            + "+fn5+fr5+fn5+fn5+fn6+fn5+fn5+fl4efn5+fn5+fn5+fr5+fn5+fn5+fn6+fn5+fn5+fn5+vn5"
            + "+fn5+fn5+fr5+fn5+fn5+fn6+fn5+fn5+fn5+vn5+fn5+fn5+fr5+fn5+fn5+fn6+fn5+fn5+fn5"
            + "+vn5+fn5+fn5eHn5+fn5+fn5+fn6+fn5+fn5+fn5+vn5+fn5+fn5+fr5+fn5+fn5+fn6+fn5+fn5"
            + "+fn5+vn5+fn5+fn5+fr5+fn5+fn5+fn6+fn5+fn5+fn5+vn5+fn5+fn5+fr5+fn5+fn5+Xh5+fn5"
            + "+fn5+fn5+vn5+fn5+fn5+fr5+fn5+fn5+fn6+fn5+fn5+fn5+vn5+fn5+fn5+fr5+fn5+fn5+fn6"
            + "+fn5+fn5+fn5+vn5+fn5+fn5+fr5+fn5+fn5+fn6+fn5+fn5+fn5HAUA+QAHDhUcIyoxOD9GTVRb"
            + "Ymlwd36FjJOaoaivtr3Ey9LZ4Ofu9fwDChEYHyYtNDtCSVBXXmVsc3qBiI+WnaSrsrnAx87V3OPq"
            + "8fj/Bg0UGyIpMDc+RUxTWmFob3Z9hIuSmaCnrrW8w8rR2N/m7fT7AgkQFx4lLDM6QUhPVl1ka3J5"
            + "gIeOlZyjqrG4v8bN1Nvi6fD3/gUMExohKC82PURLUllgZ251fIOKkZifpq20u8LJ0Nfe5ezz+gEI"
            + "DxYdJCsyOUBHTlVcY2pxeH+GjZSboqmwt77FzNPa4ejv9v0ECxIZICcuNTxDSlFYX2ZtdHuCiZCX"
            + "nqWss7rByM/W3eTr8vk6qDqoOqgVzRXNFc3wAPAB8ALwA/AE8AXwBvAH8AjwCfAK8AvwDPAN8A7w"
            + "D/AQ8BHwEvAT8BTwFfAW8BfwGPAZ8BrwG/Ac8B3wHvAf8CDwIfAi8CPwJPAl8CbwJ/Ao8CnwKvAr"
            + "8CzwLfAu8C/wMPAx8DLwM/A08DXwNvA38DjwOfA68DvwPPA98D7wP/BA8EHwQvBD8ETwRfBGERdC"
            + "YXJpcyAwOiBwaWphdCBsdXRmaSBhbndhciBiYWJhbW9uZwYgc2VoYXQgYnVnYXIKMSYyJjMmNCY1"
            + "JjYmNyY4JjkmMSgxJzInMyc0JzUnNic3JzgnOSYyMCcxJzInMyc0JzUnNic3JzgnOSYzMCcxJzIn"
            + "Myc0JzUnNic3JzgnOSY0MCcxJzInMyc0JzUnNic3JzgnOSY1MCcxJzInMyc0JzUnNic3JzgnOSY2"
            + "MCcxJzInMyc0JzUnNic3JzgnOSY3MCcxJzInMyc0JzUnNic3JzgnOSY4MCcxJzInMyc0JzUnNic3"
            + "JzgnOSY5MCcxJzInMyc0JzUnNic3JzgnKTAoMSgyKDMoNCg1KDYoNyg4KDknMTAoMSgyKDMoNCg1"
            + "KDYoNyg4KDknMjAoMSgyKDMoNCg1KDYoNyg4KDknMzAoMSgyKDMoNCg1KDYoNyg4KDknNDAoMSgy"
            + "KDMoNCg1KDYoNyg4KDknNTAoMSgyKDMoNCg1KDYoNyg4KDknNjAoMSgyKDMoNCg1KDYoNyg4KDkn"
            + "NzAoMSgyKDMoNCg1KDYoNyg4KDknODAoMSgyKDMoNCg1KDYoNyg4KDknOTAoMSgyKDMoNCg1KDYo"
            + "Nyg4KCkwKDEoMigzKDQoNSg2KDcoOCg5JzEwKDEoMigzKDQoNSg2KDcoOCg5JzIwKDEoMigzKDQo"
            + "NSg2KDcoOCg5JzMwKDEoMigzKDQoNSg2KDcoOCg5JzQwKDEoMigzKDQoNSg2KDcoOCg5JzUwKDEo"
            + "MigzKDQoNSg2KDcoOCg5JzYwKDEoMigzKDQoNSg2KDcoOCg5JzcwKDEoMigzKDQoNSg2KDcoOCg5"
            + "JzgwKDEoMigzKDQoNSg2KDcoOCg5JzkwKDEoMigzKDQoNSg2KDcoOCgpMCgxKDIoMyg0KDUoNig3"
            + "KDgoOScxMCgxKDIoMyg0KDUoNig3KDgoOScyMCgxKDIoMyg0KDUoNig3KDgoOSczMCgxKDIoMyg0"
            + "KDUoNig3KDgoOSc0MCgxKDIoMyg0KDUoNig3KDgoOSc1MCgxKDIoMyg0KDUoNig3KDgoOSc2MCgx"
            + "KDIoMyg0KDUoNig3KDgoOSc3MCgxKDIoMyg0KDUoNig3KDgoOSc4MCgxKDIoMyg0KDUoNig3KDgo"
            + "OSc5MCgxKDIoMyg0KDUoNig3KDgoORBnYW4gc2VoYXQgYnVnYXIKAAAAAPO51A8AAIEzB64P1Xwi"
            + "yxck0/6zhXfKD6dwMeb/vBnGsxucb2XtunIs7unRsSoy3+Y32hmQM7c3I54EfRrMlxj4w1nvDLWC"
            + "sVcTkm9hYj5WcbVps5ThSPGL481gzjYxrPDRw0vKXCsSXAlMeb5uR1NKG2nwuIkpNS8A4AAAFwaH"
            + "aAEJeQAHCwEAASMDAQEFXQAQAAAMgIYKATApoW0AAA==";

    static final String LIZARD19_7Z =
"N3q8ryccAAQg5HFLEQgAAAAAAABaAAAAAAAAAHCYhsVQKk0YBAAAAAUIAAAGIk0YbBASVwAAAAAA"
            + "AEzqBwAAEwAAAAAAAAAAAACUAQAPL/Hx8fHx8fHx8fDx8fHx8fHx8fHx8PHx8fHx8fHx8fHw8fHx"
            + "8fHx8fHx8fDx8fHx8fHx8fHx8PHx8fHx8fHx8fHw8fHx8fHx8fHx8fDx8fHx8fHx8fHx8PHx8fHx"
            + "8fHx8fHw8PHx8fHx8fHx8fDw8PDw8PDw8PDy8fDx8fHx8fHx8fHx8PHx8fHx8fHx8fHw8fHx8fHx"
            + "8fHx8fDx8fHx8fHx8fHx8PHx8fHx8fHx8fHw8fHx8fBQ8PHx8fHw8fHx8fHx8fHx8fDw8fHx8fHx"
            + "8fHx8fDx8fHx8fHx8PDw8PDw8PDw8PDy8fHw8fHx8fHx8fHx8fDx8fHx8fHx8fHx8NDw8fHx8fHx"
            + "8fHx8PHx8fHx8fHx8fHw8fHx8fHx8fHx8fDx8fHx8fHx8fHx8PDx8fHx8fHx8fHx8PHx8fHx8fHx"
            + "8fHw8fHx8fHw8PDw8PDw8PDw8PDw8vHx8fDx8fHx8fHx8fHx8PHx8fHx8fHx8fHw8fHx8fHx8fHx"
            + "8fDx8fHx8fHx8fHx8PHx8fHx8fHx8fHw8EUGAA9CYXJpcyAwOiBwaWphdCBsdXRmaSBhbndhciBi"
            + "YWISAAVhbW9uZ2FuIHNlaGF0IGJ1Z2FyCjYAMTYAIjI2ACIzNgAiNDYAIjU2ACI2NgAiNzYAIjg2"
            + "ACI55gEjHQIkMTcAIzI3ACMzNwAjNDcAIzU3ACM2NwAjNzcAIzg3ACM51gMjMDcAI0QEJDI3ACMz"
            + "NwAjNDcAIzU3ACM2NwAjNzcAIzg3ACM5xgUjMDcAIzE3ACNrBiQzNwAjNDcAIzU3ACM2NwAjNzcA"
            + "Izg3ACM5tgcjMDcAIzE3ACMyNwAjkggkNDcAIzU3ACM2NwAjNzcAIzg3ACM5pgkjMDcAIzE3ACMy"
            + "NwAjMzcAI7kKJDU3ACM2NwAjNzcAIzg3ACM5lgsjMDcAIzE3ACMyNwAjMzcAIzQ3ACPgDCQ2NwAj"
            + "NzcAIzg3ACM5hg0jMDcAIzE3ACMyNwAjMzcAIzQ3ACM1NwAjBw8kNzcAIzg3ACM5dg8jMDcAIzE3"
            + "ACMyNwAjMzcAIzQ3ACM1NwAjNjcAIy4RJDg3ACM5ZhEjMDcAIzE3ACMyNwAjMzcAIzQ3ACM1NwAj"
            + "NjcAIzc3ACNVEyRWEyUwOAAkMTgAJDI4ACQzOAAkNDgAJDU4ACQ2OAAkNzgAJDg4ACQwAiSHFSWI"
            + "FSWJFSWKFSWLFSWMFSWNFSWOFSWPFSUxOUgXJDA4ACS4FyUyOAAkMzgAJDQ4ACQ1OAAkNjgAJDc4"
            + "ACQ4OAAkOUEZJDA4ACQxOAAk6RklMzgAJDQ4ACQ1OAAkNjgAJDc4ACQ4OAAkOTobJDA4ACQxOAAk"
            + "MjgAJBocJTQ4ACQ1OAAkNjgAJDc4ACQ4OAAkOTMdJDA4ACQxOAAkMjgAJDM4ACRLHiU1OAAkNjgA"
            + "JDc4ACQ4OAAkOSwfJDA4ACQxOAAkMjgAJDM4ACQ0OAAkfCAlNjgAJDc4ACQ4OAAkOSUhJDA4ACQx"
            + "OAAkMjgAJDM4ACQ0OAAkNTgAJK0iJTc4ACQ4OAAkOR4jJDA4ACQwAiTPFTgAHTM4ACQ0OAAkNTgA"
            + "JDY4ACTeJCU4OAAkORclJDA4ACQxOAAkMjgAJDM4ACQ0OAAkNTgAJDY4ACQ3OAAkDyclECclMDgA"
            + "JDE4ACQyOAAkMzgAJDQ4ACQ1OAAkNjgAJDc4ACQ4OAAkOQkpJEEpJTE4ACQyOAAkMzgAJDQ4ACQ1"
            + "OAAkNjgAJDc4ACQwAiRwKyVxKyVyKyVzKyV0KyV1KyV2KyV3KyV4KyV5KyUyOfssJDA4ACQxOAAk"
            + "oy0lMzgAJDQ4ACQ1OAAkNjgAJDc4ACQ4OAAkOfQuJDA4ACQxOAAkMjgAJNQvJTQ4ACQ1OAAkNjgA"
            + "JDc4ACQ4OAAkOe0wJDA4ACQxOAAkMjgAJDM4ACQwAiTgFTgAFTY4ACQ3OAAkODgAJDnmMiQwOAAk"
            + "MTgAJDI4ACQzOAAkNDgAJDY0JTY4ACQ3OAAkODgAJDnfNCQwOAAkMTgAJDI4ACQzOAAkNDgAJDU4"
            + "ACRnNiU3OAAkODgAJDnYNiQwOAAkMTgAJDI4ACQzOAAkNDgAJDU4ACQ2OAAkmDglODgAJDnROCQw"
            + "OAAkMTgAJDI4ACQzOAAkNDgAJDU4ACQ2OAAkNzgAJMk6Jco6JTA4ACQxOAAkMjgAJDM4ACQ0OAAk"
            + "NTgAJDY4ACQ3OAAkODgAJDnDPCT7PCUxOAAkMjgAJDM4ACQ0OAAkNTgAJDY4ACQ3OAAkODgAJDm8"
            + "PiQwOAAkLD8lMjgAJDM4ACQ0OAAkNTgAJDY4ACQwAiTgFQY4AAxaQSVbQSVcQSVdQSVeQSVfQSVg"
            + "QSVhQSViQSVjQSUzOa5CJDA4ACQxOAAkMjgAJI5DJTQ4ACQ1OAAkNjgAJDc4ACQ4OAAkOadEJDA4"
            + "ACQxOAAkMjgAJDM4ACS/RSU1OAAkNjgAJDc4ACQ4OAAkOaBGJDA4ACQxOAAkMjgAJDM4ACQ0OAAk"
            + "8EclNjgAJDc4ACQ4OAAkOZlIJDA4ACQxOAAkMjgAJDM4ACQ0OAAkNTgAJCFKJTc4ACQ4OAAkOZJK"
            + "JDA4ACQxOAAkMjgAJDM4ACQ0OAAkNTgAJDY4ACRSTCU4OAAkOYtMJDA4ACQxOAAkMjgAJDM4ACQ0"
            + "OAAkNTgAJDY4ACQ3OAAkMAIk4BUOZ2FuIHNlaGF0IGJ1Z2FyCgAAAABISB2lAQQGAAEJiBEABwsB"
            + "AAEkBPcRBgMCARMMwBJXAAgKAcj4YSoAAAUBGQQAAAAAERMAdABlAGsAcwAuAHQAeAB0AAAAGQAU"
            + "CgEA8Ix1gOmO3QEVBgEAIICwgQAA";

    static final String XCHACHA_7Z =
"N3q8ryccAAR/nCul5AEAAAAAAAB6AAAAAAAAAKBdc4lVfxhgtJAQQqYHtaa1uh8reGxpP0w1qPgg"
            + "YzeEWuX0obLh8/wbiCHuFm5TTUdNK360CqRn7GyIJ6kHdNLMeyY/Wk7yc2i0x3I4ftkeZxc/9mXl"
            + "R5XT/ES8fm1N94hrHTC2fkQ+G/XJASnuvnNHR0BfxPr87W3OIMEUU3oduFIZURbLXleIyoa0R0wG"
            + "+ruLX8HgfbLEiEY1jc58ouoQBmtKTUefuY+/OQ11/BS2gwcVhOk5Bkez+KxTjSs/hAdvV/X0QWf4"
            + "ONfieHENO5rX2DsVMiP0JHp98hRemzAKvXyQiqk2plvfvF/vym5VW/BScRDWl4E7GYZMhVUiXgpx"
            + "iRbKxZMWK5f8IQUxn3mfCRW5M9iHLdLeWEc2/PqIimR1faauBQpU6+hzkM/ovTgup0cCKtBY9d3B"
            + "2pKKLmIZ4xJn+K1db8nzbref5OC3WJbRtVir1R7FS6JV5ldKtHuCiCr0eATs24zRyvBOMcL/1//s"
            + "JHMnAL53aVK/S8HdibULpToHh+4qmV+VsTYwdNPCnH5+e2l73hpXkiIJSrhXLN4M4CqWTuy2psdQ"
            + "1t1CttMoQ/ijv6trh4hd3Rx+aNegangM2ljYTLv5W6xZgFcR7Kj3ie5+MqmM0Z8nV1TJunUJqjha"
            + "nMmrAQQGAAEJgeQABwsBAAIkBvEHAhpTBz/iYc1ZT/LsB/EDnhJ2jVU/TDkgppbGuSEhAQUBAAyB"
            + "5MASVwAICgHI+GEqAAAFARkFAAAAAAAREwB0AGUAawBzAC4AdAB4AHQAAAAZABQKAQDwjHWA6Y7d"
            + "ARUGAQAggLCBAAA=";

    static final String XCHACHA_HE_7Z =
"N3q8ryccAASG8N1OXgIAAAAAAAA3AAAAAAAAAKRyQc00a7NebZnM+Kh4Q4ZpoZLki3Rf89teYuwE"
            + "H6DCfmhQFXT3n0hueNBGI9kwjgCwKZhsJRjV21MCzlLNo87tVZjA7LBh/1eiCBDjn3p8DwWI/N2+"
            + "91W9kRzQQz1XPpgcBjuBCqaIH1nq2bKkzxsQE1tpShVFzWcM2SjAJ0vZhwx8DbdHqTa/KC2qHL0c"
            + "jRZr2a86ECJUTevKmR85HG+E30rnXc6Z8LGCeBcEosMsJ1spXeirARVM1wq0b9U4Bzm8PNxNZ3iZ"
            + "n1Fp9x5AB/0z6mN06tATYUM9PEEysX1lqmkVEUUqAH3gspvHTbDBrfBEjAhaOTqR48qi4ghBfKHM"
            + "x3SZuEo0kbRPM8wnCt47lBGr+didmpQswOm3AnCTLxNrql5brcXQQxCP9TiLS8ZrAvNTrQIlWesk"
            + "AiBlQJYapyEQy/Clv7YheoCdOSRqNmfpjs3U5f9Xp5T0kWxicF2BAwcuPXELNQGejtpKBzd03IFw"
            + "zdMImhu1HS3c+en03x9c8YLH2qehELPJFjz+jONycDpLPCMi96t5qNKMacWC0vblm0EMBZm1QI1q"
            + "IfMNCfOF9TOiLBqkYEMBK4jaBoHQCeO+ihtIllXP1kaZTqtVWE9JjUXPAc1HKgtNSpadvfBs4DaW"
            + "LOm2FJhRogQFYVp8YzWYEQVXtU0vgUxqdtB6ME29w0Xy11lYS2+yoRcuAy4pQr8jCr3SICV4r9N9"
            + "dIC+4Mh9kanlhic+kZdI5oONitmCEwKGY74fknENmxMJjEN6kpS98w25dWBrKkJY3yDN1I9aqX+l"
            + "P8jWGr6pNYjX1wgXBoHkAQl6AAcLAQABJAbxBwIaUwd2JhwcUrU+5+oE5IoA9u/xPOnuGQ/LHk0M"
            + "egoB0JO1tAAA";
}
