package com.pla.manajermandiri.mesin;

/**
 * Fixture publik ATRAC3+ stereo 44100 Hz 256 kbps,
 * 8192 byte pertama berkas OMA; berkas penuhnya
 * berkorelasi 1,000000 lawan ffmpeg.
 */
final class UjiDekodeAudio15Fixture {
    private UjiDekodeAudio15Fixture() {}

    static final String ATRAC3PLUS =
            "RUEzAQBg//8AAAAAAgMAAAIAARa7fwAAIREg3Gbn+sABACi5AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAPx////vtbbbbbJG2kAf///7fW22yyyNtpAFMsDzjbbbTTTLLDDLLLTLLDDCyzKyy" +
            "hXPDDA424002wu0uwyuuwuwuuqqooomCv/5WChCzTIH//qopMDJmqZeENiupQmcwlKfjOKUoFsyD29u6qEHyYUz9MjsMKf1O" +
            "2s+X8PRXhZFyF61po63X1f/06MFt0e6/4fiHdvZDpK8+TMmgdWA9iR0U1f1DW8T5fnkhf8bOz+ehMj8k8Hc7aodJIKuWdf9+" +
            "Jn6lH7CS3V10NXbisCBJR1xjwAHX3dqzps3Ns9k6ticIj3RtolzS/jH+at5auNeBk1ed9E8zXObVa1rRcK2ta1jduUM5nAsh" +
            "Yyu4f9DLKUYp8Cd02a5COK1cx7jCBoqlaE/nfmj3uU6loRfuGXtiXuN0wbULOCLpfrWLuVlEKHbMkLiF3UhcvMf6bUqKw5iA" +
            "Wk1G5bQIV+1EJe9gxfGs/q40WQrIpwCqRKzR1hKqp2sxKdtgvv2U+1laHobu4ZNisb9Y3gulYF/cxhSUlbB66l9RIavodyIg" +
            "2RMHrSh5qAlqIYDQVU4ciHIE+fNAJlwGRhQARZEF46sif0nlfWz78Qh7jAYSLRqnG4WDbOjumCmZZNFYF1VNEdzW3pViB4jF" +
            "g22+qrW45WKvL4OCKmIbLUV0vFcQtW1JmEwUI8ce4at0x47YoknQpRMmqhGi2yzgw4AOdClGS+t0q2vO0p6WREBtCmMr4tjl" +
            "6Iz88qnpXYri1ypdN2FBSgLeOrpzgAXfQSetzqieYZeVriS0V19GjFkxVBj60cXUIbqsbEWAnrjO+dITK6SOjtCRLmHrEWDn" +
            "bcFRsismmwySjzaEqKaWcVCxT97atSqlu9SoRlr8TWvWbGpMvRUYy6nJx6FKmKkZtGWZLcDtWceX06uh8hVLt7yhxk5qgqmJ" +
            "XhOboNVrZllCGl7+0GdaSm6ouWVzNbRTAXM4dW3pCvQtdOU7uOIgxPDWOlkSJYXRM8n+48Vo/xC3K4kXd/fHhsWgJL10UsmU" +
            "lwsWG7CHnhbx///p2f2H1J0YTGKmD8E7cJqhICcidSywtN5c3+H8fs72mlPj3p3av9P/5IoWiVQMs99cbOlZ4V5pvJ40aP/9" +
            "e267x/BhYnk+rlkr656k+fXp63mf1txpfhTJ+8qYa+PmqMtvp8LRjSPm9W98/ifzPKNW6d/LeBdCk9d7X/g8lYzvDf43rXaP" +
            "iMRq2nIJoXV38zjlKpruXRVs57+Rhl2yswMat37Vjtr3SoNisi99rQVCZGzjJdRCn51bx156tFk4p8O85Ad8oi3qlG4ZktGZ" +
            "soWCBrGxwZfYXQUwRnHbSsx4mJRGrUpsXg8JusUcgdOKRyzodcJbw3mS72gYjrdZGlLWQIdwZxAZlZp53o86GsxhQOGpmn3f" +
            "vz1CfftX0YH72p2mk8Ii0n0a3XI2e0EYHALR8hBZZeqqrFKtQcKSq9HUO5e51KQT3TvDKd9BS5F0/0lRKTHs/nEsOvMwOKkc" +
            "E0RujjNle5+SmpckFOIoWXbh4bvqS3tDPNDQ2sz7686ZPjJZpmjDfszz8ux16pWgxt5Y4oN6yRFOS0S9UmRbripoRsSKAxp5" +
            "x3GtYbjHJVxWLU27JHKN0zBY0/0A8uIBReCVnKNuF5d1yoiIjuKUMQNvCEowOmxx6uzMRwARlY5ncp/FYd9lKpX1xky2ELEF" +
            "mnQo2k1kISsxFQpCwLIYMg8VpA+QrQFcCTSLGFa2Zy72V4p2d8A4YHSh92yI193LFYUS58oGR8b8agYUB+CPFsITivX5Ilo7" +
            "4msU9SYbohpXAFNSNEAq5rJJTZQBRpXX9ZVHYkg8eVkRkuMlJpYsjF6GmkYiMLwZ4ldYdEBNGTTZCJ9hnAFH7lWsoda7ZFeJ" +
            "xMD4TEnPWILA86vNoHsMYy1kbK1LvHsWUEamAu5J/c6ay/zP9UDFBmNj0jy13BX1nM9XenC43M+LJFouTE///w0QAkHgbDmA" +
            "Px////9tbbbbbI22kAf////+222S2yNtpAE8kLzjrTLjjbLLLDLDDDDDDDLC6yqqhVPDA++886860wwuwwuswyyussqqsomB" +
            "23aooBq41kJ/1qKg9j9yXO7p6KGTEKUBXAThvxBiXjh1mZtqLGkW6d7DXch0ytx8l061wf4WWItaPu9W900Y5afylqG8diW/" +
            "154VvQHdeREHa3HvvUZhcdJNNc2Tt5Jv+IXzzdaunqzZf9yzVadvX/9vUbPrJjzbabxH1lTmV2L7/Mcaxv64r93MaenfW1k6" +
            "TmlbWRR2qth01niZQfAY1+e6b694JTrxtqsTGzcD+qhWV6N/uWvqbtbS3ac1Z/+p5dP/sqArwqaeSNhwdOmgNC+gglUS8WcF" +
            "NOOUMBkWeHUdlAu8jkMa2ggOU56hpftT+gtRdNO+NJBbx6Sg45Zi4Pbhnu4o5DifXcvYVMmmmC9i1GtoSNLoAn5JC/WAna/B" +
            "SqCFtEsPqgu7RliMKP3KSPjHSgiY65rW9xE+XDgEpLNe7x2oOdSwPNauOHYauG0bTReGEeWzlZ7ZxWCGpwzkaITWXA88u9V2" +
            "KwDK0CAE+EKsmi2GMRGDjxmBO2bSWFDms1giUXAtfiNZIt096BRJu7zF0SLFatzQ3pGNAcBIRqsgZ7O7U7r3XjNsQqsjPEWM" +
            "AK91stsr2JEnGnpCOLFoG9qVaVONDlx8G04Rxt6OPFR5UmGKvw3ctl1tR36nQofWWCZR7lVOm5wMtulo6tWVqSTc0YKCKCs7" +
            "9UqNqRGYYToMK91d+bFLMUBNBOXpfUn2GXJrluLhCYpi42E6o42hDNK0vXutl8XrWCm+66lUp9705JwXXqTRPo1cyPVwIuGN" +
            "AQqJVmtD226yp5oyBu6fCJQSG7RmimwKiSg49C5lnGhVfjUeeiSDBUJ0qVQM++eoQDvuFMFhlPgsgE+GaCaER/ETpWK2UGdq" +
            "JiEsZMZm7/Mtm/Wt+5OW2AdvO7urWhllNWZ2zp2X9Lawg2b9bjGmDyAHir58cnOrBdd9wtbJAi6xu3//+MvN59nRHjZgIuYm" +
            "gdzP5nkhGWQp5Rvx3e3Nu+DfGsiTKkOitve1eX4Zmtos6ZLT7ezMeKLK/+O3wL/Psbwxt1/XWiqM2D2eMJU88LVt1bBm/KQb" +
            "mlKSlH3HwPrzSyrP7c0+YBS48OatnyX2Y6u0+tOo0wy1T5CYnPJf/MeKM8eLlv2zxX0ugthnUd1d4qy/rQTw5V15KU+t+SkM" +
            "2+NBdfZUpQvUT5wdQt64fi/bC8vu6Jg5ZMLxHrITQQoXTPqwFMVdW3VZwjhR4JXLWZ+wSzjasHdHlHtUNqv8c49iKzkFgysV" +
            "OPTspnI4lcwEkxlrLy4DE61I4sczajT/NsniRWbBarw0XzGCNXNIfw2Q60v2Km3ZS+kT3kaFaNvoxVtjrntm7iGTXifZvtf3" +
            "fMp6xPuzca1ym19pDIQe44wVD+CzJUdw9BfqF5UVgPUoLj241MvT7e5njSM9Wrzo6zai21XHRE6L5uLDW5Ovu33Mtq07nt6q" +
            "/0l1VYKZZ7razNTiJ2huhizqEn1PzaGsyw8tBzFYdOjyPuolBaOLYO1RbYBc3M5CdAl+FGDPYsaFKkJ4ssTrjB0GsqK4tyqv" +
            "dQmplSx7xW3O3FIE8aeXWa11JLbDWNWPLKz8QlBIFwZLxibZhq0ryJyaEm5Fa6EOvbsTTeJkNR27pTPr0vJQ4IEVVYBBJtRQ" +
            "x8+thZWpkrZBJQE21udtgKCtTVNDlw0uCV2TB1opTvnFH84WgheCBeSKMAks4hg7UQ0jfgj5XeOIOO8zQG7sevPHoTvvZJDP" +
            "5Elw1LUdFTtihTtPertz1bl2fBxjBpsW822qshWl8IMPM+13iEThO+kc/mUBnGrJsUXv61z5TT3dHbGSYWdGrdKJHxKaMbwy" +
            "AbE/d2WSpuWbT5FZV3GSPbbWwP7fgLDPFqpgOzLAQxm3Kzbd///hEpB6qCyFuGABPx////ttbbJbrI20kAf///7a22yS6yNt" +
            "pAFMj8DrrjjTbTjLTDTDDzsMDi66yqqipRI7C644266224000uw43A66wsqqqmoA39Wkg0kNVYF//ZADAY19rzonVWsmdJSr" +
            "ct/vq70NaKplmg/xyeva4cDMcKKmo/UP07YfaU5iZfdE16OePIPXKqNEq2pzRzsi05LJFCe0eYezKfq+cK3eHt/856I017Oa" +
            "dX05Q58MOSALRQiYyyVcj51v8pJ3Hr144x30+rHXHLE09T8ff8891+Zb5z4EGpPiefav9W0W6mN59NSFfEs/H7n8/tklnyRM" +
            "u5FVJttxaueedLZDeSNJP0/Dplp9Yz1Q9JM8K8yqt6qtVZ1S305kRAaVSy3P8Sk/TqclLWBVqO6Lk+HMkriJLDa1VQmSoCv8" +
            "JthrxXiFMyaUQW9Vay5LmjCBPdTyUTaXn2qLMFmNPTCvveHKD7uMmhG933Atb7pYljSZIFk4GVxEdGPxTEOWSmfb+gF5Jd88" +
            "FXgCn5nEmwh5poZpnQ+KgW4Uyd0ZEsmnNPvGsnFMu/FHP94G8Q7bFaUuQUJ1BhyU6AxgY5aTkIg2AEGa4cYV3TnAGsxQb3wN" +
            "Jd7UmDWs+m/zzV9kZgxByZCxlag54IiuDjkKnftA7elwYFUF3FqUSpWm+2byNuZV4aJSa8cxhdjRIUU8g0pzqrNkd6u0wniX" +
            "JlfOZnON72PXWkDBLN3vzM5Li4nXqBBHB5DjeJ1d4hdIJ4RViWQO6/cmuNO2oxpYZQxDoB1mKAi9FteJc6cFEHGtjlWYW9TP" +
            "vxqp6Tr0XyblVU7p+i0sgMLneuXaz1i+0u2NNTaKRQ5YQulkXPg5I5CRhWl2yUl5NjZUBYNEg4rCQ8cGNcnvOyr6ozSwBbwI" +
            "bQ5z34LWr4dUi1T68JmuS8/RChZorc8FePhUxW7pXZErYpz3VAmHsYcqVoSdfG2sSdbVMimGdRw5vWVIXMg9CwSKsw5O47L+" +
            "DtxeWmbWoctjPlGJFwXnLItmrlRg8Oge9V41R/C6RgyjJnVmU0rt9qRntPeNf//86Fw6GffOuub4gq3b8vvKsBcNTny8tJqc" +
            "JEZVak+Pfr77lze33FNEyW2KUUhd9a9Hht3jKzncX+ZppV7b36SRw/MfNNt3ReN9/iXd/DDZuXk++70Ki7+zc/HJvyTubAbb" +
            "pZTl7w8/Mks7TlSuGYtueZOJKuuoqjexe54I7JIru02bO0z16ihynY2osYKZ60nDV4rhMzUW0gke/DHv8wblPITrsCxjZSmm" +
            "FpLjl+gcKieNzHNmcG1Pe7PnRDFkD4/EG0RROexdO21LjpsYeuq2Gk185pQ2UPrGxaoMQkF2LEuK1LeLOAG4SVA9u4VeaXzX" +
            "Hhjq6Sb8/ffOxXkRWlyQMNzKVp0M54ZTgKnMIHCM1y7VwQF2B7kMJzoFPFKjFtr/i7QXiiKnGB5+8+zCZghPc5h9BQE4uTnW" +
            "ambz2kl8SRl2BciLhMwslJVLSoJYGGtS0UgXJip8zHVo9IgmTdmlmFaXEKoheS8buUEv4u9PRKmKibDRhUBLUZuNSxiZ3P42" +
            "yLV2XZV8O1BYtWGKtA15vPNda56WsrFNATF3ns1azCnHMCuacButbEySeoNmYqult39FgO3BF6VQZXjVrUJSmieMTmAqmiTI" +
            "AKDZRjbTG6m7QSG0F2sxlpVnaAPU6xWKONP7RS5Z25+fLkyMB3rCik5Fh+0tEVViWuc3LesV7bl4NQd1Nj4/VTzBRa5GMnCa" +
            "4DrcxPtoIjOa0ysFTs1UFbTMlDYDOeugB7qdMevTowhTLpWbqFE0m8iS5yzmZ7o8jNwtVkHbDlqrR/65bprrcBYdbKpsjcWr" +
            "jDV8L3NEMYhpYREvrpuLgyrriEIutrFaMUlJCypFdwLqFWOuJvcy2rDbYc0BN/oNRSb+gwpeipaUS2HK5jOSymfcut16hjcr" +
            "lRhxsMx1Kxz///CxDaaphF2JKy2jhKgwPx////9vbbbb7Y22kAf///7bW2y262NtpAE8z7zzjbbjbbjbDLDbTTbzjTCyyyqy" +
            "pTNDA8204200yy00yy00w642wwmoqmoBP91UgQKCXgF//VoEAhCSj0412OUgtK+hjHfPXAG+lYdCsT7bWen7l7AostOd4fHr" +
            "9/3uRUL0ov4lqkW4KV0spm8bOg0olajQRGf8W9vzSuqia7VyT4Dxbs/OVlA/uewdN8MwToyrR39CwztfU+76RjoWTVzm+Cbz" +
            "vapTW2LfFvsrjvnW9OhQYm0RrD0wIz1yC4vEBtGfCS+tMnVJfdbZu9odK8NtU66a62y2zppxznn4ERBRwSwQd3bpKmmD34og" +
            "7RPRNBgZPDm+99/O+uh1RbQEp6/jpfrFUrurnuseddvPLN20PPdRpyLL5kq1bVt5im4fZho3lafBE9aBHPPDGfxYKEkQW4EK" +
            "HPy+Kl4IWmx52SMtE5FHDKwk1cGA0a7aV8s/SJ85B3B5ufifBoT23sMRyIrRDqDSPTDLoaEPfw2lJC5hHZZYbYgJ09ZUIaM0" +
            "JejxHGq3zT+uHTrKc/GyFGt3NdyAtnvvVTmGP6bA+2O7JvpGGW+3hlvdm++ffj0f7LfVQhRev6eljmr5dOtxMYvm4Yxdh+kI" +
            "C6gxGImndQZGWakRKMO9un1PohYV/IvV5Eh7WOXxycBkWn0+L5t6AMxpua1IA9jjftPwQkusyxSn4+Cq4+K8tm5awStO6MD/" +
            "b/mKGgr5zxQ/gQdeY1yDAFyRyvVZJAYKtmDqkyEbWSkqohKHBXheOO7iyVhYfYJeeDGQvXWyTobToa1MfNPHAmry6KbCqWKM" +
            "NI1BHOMYLicMFNEIGBaHo6JFrVZGa2KzIL9VcqPNivB6PqaBQ+SRKIioeev0oSA7lVh3NAJrSL63NS6YeTqCnWeZBkuZRY6N" +
            "L6xm5mKypd0J4YFMZXEcNHlfhn3cpYvPpLQmcRs4X6I59ap5YL5twc3YB4Uk7TeSuS0QyimJq6bacJB7FGoJvG8AzGgLA3FL" +
            "kTGWw3/XiG7ZyPhoUC/107CuaNTsS3VplUKV6kZ0nbTZ///noqPbF63WGIqIRPXZOE2NSSC3pQxkA4+bT80giaz9lR++iSTC" +
            "vJB56QzZ3FjatM0+l/YYBQvo1H70p/p6gfj6z3l5zMHbuewOyNQanIX3r6PQU35gwt3dWy8Y+wM1qjyKW0q538idKjFPMSX8" +
            "LxbWB/tgfEPl6GtmOucYngepeqhxT7nagQs+qWZgVE10xmr6NCGsuA2X4Nf2j3OIclqt4yNc5h6z01tiluU2NvCJrdyY+UsG" +
            "OYrdQCKesfh1rDKdvGNg5SFQRTqXhai30VNHdCJBd08G6K76vFHQqDYEUrxyjadffkzggdXDYbItVCn6FHoPy5DsfBhhZYaq" +
            "HZBhleskgjgPITx/Qw0nDOBew7U+T07xgsCYRdcdENgYIzrkWCkmWA0JalwMhe1c9DB8EmAH6vAZyMkVsOS1iVLFlZeZWnWq" +
            "pPG9kp6dz1W8f9Y+W1GosmBSqi2TFlP1Q3pIzZtVHjYi2iTyeimeMSiNf/c6eVIEw0AbLqZmTy6c41aS6ltLaJ/nyYGKZV2P" +
            "fFe4a1UV8WUpA/h1BJ7RcaNJs2CCiKV+4xFivwOn4C2KkrlYEy+N3OaqqqpuuFpeSpk1QNBdphBdBcSoZ0B2UBMjAFR2T4Sn" +
            "s3tUgMpXI1E4iMJST/FGOQgszFt9kTyHITtltxcmLHxBCPZcGD4ZgO+LX7P2P4hciM/aF2PCzXz+8en8Y3hPmze9jgTEtVbi" +
            "nb4TNJCT0i7527QQE6Kj60hsc0oaWpPQ6hC2HRLzU3J6MRilu0wJkrIA2l5AfIeo+we6BCwvblUUUzg9U1AmI92vzM3Uder+" +
            "EpEKbFNhJEdSsJHNftVmTful9vaLIf2FnROnvr6kv9DCtRs4m3Db1K3/JhCFl08uEQfatTeFToxyCTyE9RtiBInQDu///8Aw" +
            "Px//////rbZLbI22kAf////b226yWyNtJAFEj7jzrjbbbTTTDC7DDDTDTK7C6yyypPHA666420yy00yys22wu02wuqqqoooC" +
            "/v6WqMYDfIN9fqhqDUECEum+fbi/LKgUnGraHPESMswtrY7v3rKW28ud68WCurb7f/t/+N+nXVq0isA+NE93ZeMUXnljc0zh" +
            "94uOyjn4dsZdMXdfdCjpvksYXXXtiXt0rgbRqhIOxnJRv2t+vO3VdiFuTfwytb1/F9sa+qrCmN/vDFl3Zz69vCEeHBCf/6d9" +
            "fzidpcMge2wSvz9acTRpWHF8bft07+tmSILYtZbxTd0vqrv50Bad7/ukqE8/DM0LmyjTgvvwNTwn3JtfU7q9Z0qlPyyM1o2W" +
            "Yi663vJbl0rNacdhjVeo+wAs6mh9n2AA/fO4zjWmpk+dtE6KyZrXBSM7twCta09fx7bQZ68nBgI9YKYUcPMS7lTys69FqNdM" +
            "SqeDHiRnBwS/ep9drpwMWD/MvZo0XYIs1G8U7AwbBa4HPRtJ4z1SXHS2InnfEuE+GwlL+GA4Xhlo18mY3D5s1THSnzTGJaU4" +
            "/ZhGlLfZz5hjtEK2v6MVXkz2M5Rqc5dEjaP84XXmLM3o3o49lL91fkCK9R2JUbPHxMrBCxU8zZ0AnSWwwBeSCSBppRBkplC6" +
            "FCreC1KqsbGuPXaf6kBzV8Uu64D0tQIRmU9NdgaNx7RmwmKg7IGrXKuWcKYOK/KwcqRW9tU0bkM6YOSVWBJHelV5b4W/n4nS" +
            "gJxO+L7rFQqrNGI4ZLGdLAj885C06H4YKtUBXixJDvi2pN0ytuwtSZORgAi5FnlSk5izxrR6EsVDwiz0yyqadUPktYEYJQxu" +
            "R+kNXN1rMPZbDgWPAah8FgkO4wpVaOmXhzfmyd3hM0PEMQHQCuni95xbuY7H2F6a60qWB2K4290phv3elXnbcwIyuXIMlxBG" +
            "yc4ZdMopTIGPQ9LLRTWuMdJzXhr9F1G6rLmYA1mO9StthX8u4JctPDgIWPJJm0AGGjt/O0UcGibUClH/mdtHfJ2zc6il///8" +
            "OEOHP2PvyGTQmKO+YcPUyRG7xsFh43so6eyetug11a94r6EXpk3sK/2xbRer/09sMf39k3LWt6Cn1TuS3+vSxwcst1gitC8a" +
            "Mqv2v2bjHCu7dQ8r9SZtpRJ9jzb6t/tt4Ry/XRo5o9ddOr6322c3CvFm05Fl5bcZ1r+Rp9ktf9fkILPU+k5tZonbeX7vkssw" +
            "1XnXMF899fVwXU/oegbnHKmRroRnd89u2zHiN2vlivnCc91W39G7kXI2sBGvI+gCp+4F13Q2dgj7ulE/TZqUPS2l5qw5HKKs" +
            "LWzD3BiSbKsLceN4u8ayLv7MXVZmLNO647jKml4fsryltaupQz0dRmkln08k7awLd2oYynadtep1IqMWk9k7SuMj0WcC/BDs" +
            "me+fBWFbaLUqrIuGhwbe/JuU9bxVTzdfW+bRxSZGkjIsyKWZ1RDd7p1WDYchexR7iOUrEi2aIcveLkf+d/yBpiAYC5XxL6mE" +
            "y1sPa4MU2040amHe/DiHCQpyJE/LJaZPq+ZahcVG5WLq8iBvFScyVFsInWtQ8SwuZwo6kP6vlepG6nI1t9CX0EjjJiCeFmBt" +
            "XkpwNNnOk0zYo5pSJpxwMwS5zQuuuyXxNtbHuxuEuo/cRLcKRGUamrR916gLtSJ1LpedYt0RhUWKD7J3DSnp9GMgW+3lSKKr" +
            "tRCk38uRe4BIGZq/Z1uEqL41cbcOedlVCwkiVwL1/inLau602mhkK2oJzDTlThDgDiyGuxy74/4yTaup2Sa7Px8rUtJBkd2+" +
            "8Fp0W2bNaqBcqcVTEjf3F3R1+PJN0QVFo5/ELO1zp22lZeHMXvhrpZZd/Y6+8vrpzJI5pc/VZFKG2/Ho2Z5elVZv1pswgxeJ" +
            "isvV2usuVjsaucij9ZSrv5SZGiXYcNUzLh2/PjnXmDL0GK+szVJXV///wTIsgYABPx////9tbbZbLJG2kAf///7fW22yWyNt" +
            "pAFtccMUL7zbLbLLLLLLDLDDDC666yyqpXPFC8848202yyuuuywuuwwusqsoqomBN95ooOOPUoF/flaoAA3uRwuPVNjvqZX2" +
            "MCy687hiRwsdpy+/VQZaD9q+M8luOiF314QhbtxVbIJ2pMN3RPbLffY6xthunhdx3H5dzVDemUxxP3bC3RwUl/dsidEfPLhd" +
            "Typ3hXj+Iqj06816n0927jtqtOHLHuzt257L57eRpz/rrUW8PbzHrxa+61s9nxQxTzO/EXe6eyrGpdfd5myV3saKuK1E5JDn" +
            "12ZIbLv1qLp6OSey6HwrZuptSCD39fnJ59h1CHltT8ilSWHcNXCwnyraGdoaKeDAubq5s9fGqjCJoPWxUAU0ycUCTfVyXTSo" +
            "FZYlk4tnNX2HlrWCLPQgYPLTM5Sjjhw15QLlvEyRThVUFf7upnHpLzXhljB6WfJjaCxxcKuHI/DCyKdx2pFZ0VnVsll1CgBF" +
            "HDXRUjloJLIjkGFV64tv74ipqUSd6YjCUtXDtqjBkibLP4s1FEy3uG4ilqGNIeZor3W11WrqQRJp7GattdxF7XvGSjvfjkhn" +
            "EvNwnD9AIqzqoC5gy0Ks0dRK9q15x2fVDyHKzFZ+Z5Dpwtvyxwx5kURrT6BIj8Yw0mpNbZbnmmSexPHgGBGv52JNqVDRRbE8" +
            "yNvfwKGdefrSHQyD3Km1wEtHJrG6okSxhLDhVrbiHTDqaQhqOhcRkZmkOBqUxDfIhu6l+pXcWjKaprmQeACsZqMCMUVka26y" +
            "sAShyAzG69qmqrCxkHRMYXaUHqO+dybTsQAwRte4VygxpUZFY5TFk2I2cBgKWcqXDxnKZkxQuE4=";
}
