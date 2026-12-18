package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/**
 * Pembuat fixture uji dokumen: paket ZIP+XML kantor/Pages, XLSB
 * biner, MOBI HUFF/CDIC, serta CHM dan DjVu asli (dibuat alat VM,
 * ditanam Base64) untuk membuktikan pembaca tulisan sendiri.
 */
final class UjiDokumenFixture {
    private UjiDokumenFixture() {}

    static byte[] pngMerah() {
        return java.util.Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAACgAAAAZCAIAAADMuvsyAAAAKklEQVR4nO3NAQ0AAAQAMATRP4pYYtjsL/Cc7rhQJ6tYLBaLxWKx" +
                "WPwrXjLjATZCZXWTAAAAAElFTkSuQmCC");
    }

    static byte[] chmAsli() {
        return java.util.Base64.getDecoder().decode(
                "SVRTRgMAAABgAAAAAQAAAAKeCr0hBAAAEP0BfKp70BGeDACgySLm7BD9AXyqe9ARngwAoMki5uxgAAAAAAAAABgAAAAAAAAAeAAA" +
                "AAAAAABUEAAAAAAAAMwQAAAAAAAA/gEAAAAAAAANKgAAAAAAAAAAAAAAAAAASVRTUAEAAABUAAAACgAAAAAQAAACAAAAAQAAAP//" +
                "//8AAAAAAAAAAP////8BAAAAIQQAAGqSAl0uIdARnfkAoMki5uxUAAAA////////////////UE1HTK0NAAAAAAAA//////////8B" +
                "LwAAAAgvI0lEWEhEUgGaUKAACC8jSVRCSVRTAAAACS8jU1RSSU5HUwG6UAEILyNTWVNURU0AgQihAwkvJE9CSklOU1QBAJU/DS9f" +
                "I19SRUFETUVfI18AAIEICS9oYWwxLmh0bQGVP4F0CS9oYWwyLmh0bQGXM18IL2lzaS5oaGMBmBKBHwgvaXNpLmhoYwGZMYEfFDo6" +
                "RGF0YVNwYWNlL05hbWVMaXN0AKILPCg6OkRhdGFTcGFjZS9TdG9yYWdlL01TQ29tcHJlc3NlZC9Db250ZW50AKNJjngsOjpEYXRh" +
                "U3BhY2UvU3RvcmFnZS9NU0NvbXByZXNzZWQvQ29udHJvbERhdGEAokccKTo6RGF0YVNwYWNlL1N0b3JhZ2UvTVNDb21wcmVzc2Vk" +
                "L1NwYW5JbmZvAKJjCC86OkRhdGFTcGFjZS9TdG9yYWdlL01TQ29tcHJlc3NlZC9UcmFuc2Zvcm0vTGlzdACiayZfOjpEYXRhU3Bh" +
                "Y2UvU3RvcmFnZS9NU0NvbXByZXNzZWQvVHJhbnNmb3JtL3s3RkMyODk0MC05RDMxLTExRDAtOUIyNy0wMEEwQzkxRTlDN0N9L0lu" +
                "c3RhbmNlRGF0YS8AAABpOjpEYXRhU3BhY2UvU3RvcmFnZS9NU0NvbXByZXNzZWQvVHJhbnNmb3JtL3s3RkMyODk0MC05RDMxLTEx" +
                "RDAtOUIyNy0wMEEwQzkxRTlDN0N9L0luc3RhbmNlRGF0YS9SZXNldFRhYmxlAKMROAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAMAXgALQASAFRoaXMgYXJjaGl2ZSB3YXMgbm90IG1hZGUgYnkgdGhlIE1TIEhUTUwgSGVscCBXb3Jr" +
                "c2hvcChyKSh0bSkgcHJvZ3JhbSwgYnV0IGJ5IEZyZWUgUGFzY2FsJ3MgY2htIHBhY2thZ2UgMy4yLjIuDQpDb21waWxlZCBieSBD" +
                "SE1DbWQgMy4yLjIDAAAACgAEAAoLngIJABYASEhBIFZlcnNpb24gNC43NC44NzAyAAQAJAAhBAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAACAAkAaGFsMS5odG0AAwAMAEJhbnR1YW4gQm9zAAAACABpc2kuaGhjAAcABAAAAAAADQAAEFQjU00BAAAA" +
                "AQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAeAAIADABVAG4AYwBvAG0AcAByAGUAcwBzAGUAZAAAAAwATQBT" +
                "AEMAbwBtAHAAcgBlAHMAcwBlAGQAAAAGAAAATFpYQwIAAAACAAAAAgAAAAEAAAAAAAAAUR0AAAAAAAB7ADcARgBDADIAOAA5ADQA" +
                "MAAtADkARAAzADEALQAxADEARAAwAAIAAAACAAAACAAAACgAAABRHQAAAAAAAHgHAAAAAAAAAIAAAAAAAAAAAAAAAAAAAHgHAAAA" +
                "AAAACBAAAAAAMQNnNQBwTwCP//q+LtYtVdWuy/S8JOiVFkk9ySt9MwzddJE02W9svNpz7+1lDRi2N26bTbANNslxzUp2etGabRCl" +
                "bmbRi+uGxIsSFQDRAwBAQ2BmRgD2BY9v+p5H3RSeCV5vOeMdmLoxJjgJFrOXKs6OUgzIGIKEmZWywbEQoTjWhuD0/89I+AAAAAAI" +
                "AAzAJMxAEnARHTn/b+f+sv8CgM4Uq2ZezIDc+SIHPpQ6HvWh3dP0KHVgq1lMsLJfvKl2nfwAquUUZX/XrgpURY+IgDSFXz8gexMg" +
                "RZMCU2WYoalVTQFkVgURRGRVJYFgeo3sdkTZYfSYp+DuGORA02OewtRjoAL2Y9qB7hjmYFTnFqoVoh8TDrXH1AWpx0iD7TG2Yeox" +
                "UwXXqVLu0jvcT3UH3GNwIfeY3FD1mKrQ/UZ3dj/ZHd6PeAf3Y96h/Zh38D3GKlg/xh1+uvlcmqpl8+FbFQfBVkWC8KquoNUV8MNb" +
                "mg/MqucD1itclZ4PnWXBg2tVfRhPBQ9nb6Jo9ZE+yKgHPTLTON5KeJrRCny9wfyszQsLR0PIGuq6iFkh2zFaofwxPtSPqUN/GOvI" +
                "8HN9MR7ZCiCPhofkY/HQfAwfwt5gGvTZh9Ay9iFalQzwWxUPzFUVwaC/ikvhffAfsx4EujHT7idIrlwoV9SJ3R5dXcRL40KuXUrX" +
                "i+R65V69WS1VFv36tXxupM5Oxc5GdmDnWLD0Cu2Lw4YrYV9UVqwRK9FgO7q7uyWWrRvHjixjLJIe3gseiywlS8iSxFnZWrZsz1La" +
                "ImbNF7OLjp79Z8+aK01e0aIraFCimxakTbS1XqBeXu5Ke5OqVVvUToJ2LVm7EmBbu5YtwsJ3Jdu2pW1Kim7xW7cmixWU374sb17K" +
                "01PX04ZYPhwt55BoqvsWrXkfo1XgQgGoPAJ+PLVPg6QxyJDm1EzqRGYPET+JC+SO4YtWj5FFWo/kRrtjcyPeMX2R2jH8osFjdKPi" +
                "MbpR8pizSOUxaJHOY9QinsexRceP/EVzx8lL3TGAEusxQGnumDfp7jE4CeAxuxLwGF2JeMyvpDwGUJo8Rl7KulElxO8DaZnyUFvV" +
                "Hi6rYgdLqprh0hX4YFo3L/+fnIXVC4PqCNI5ONLZwud79+fOo0vlC2nzLLRf4LpvAQ1BdQkJGhtwXa9fLdt2kX9h0b8ApgyeAwa1" +
                "a8X/Hhg9n4VQ14WpaxMgtshNwR9NGIgfPDg8hKF+wozjXBj/LBisN2xD6hiOPnxPn4NJAvYbGqhRBCqHh5ycOC2MmJtGSU1z9EQk" +
                "fEQnfaYmmEi5mdWyiUnpxL10gYZYMYSvoTN4MSm57S9UFGT9cZH9epF6TZphJ0xkMmbEgzcmXxp9+9aOO2tiDMZGIfxivPFjzPlr" +
                "4fzkszyTuxrxs4g6Els7La2RqPLxpbKSt0NCy6cygQgZ4+hJ3CMjyZL0FXKeNKuUJGeWWDJkAjly8ezkbmTJZqblS8+T6fNAIKIX" +
                "yUnIyBCekpJunGExk0njyeXxE8Py8RDPQ0/q0ChqTJkGpZI4ubKJHIljFfnOW1cmIStZIHoyjj5mz6Fc2TJHbrkgZWL98s0uMZPN" +
                "mI9mTDJnzp8/eC6smTzXRDTmzTTolqSflpLUXl5iYvGVoTHQ0Dbndft2JmXbLT2JFu1M8ublp16906jTG5OTlaWgZ+ngGWTO/ZXn" +
                "vaDU3tP8ytN3aI4bi1a9e2jlW/cmpXu3NLXNmy3lb+r2/UWclq58+ZClcE4eOKbJb9/TlPfvaup6NDU12zfa6mrSXbV+NKv9lJSV" +
                "pThrP3z1ZDw4NRUuvJoSSOgdSkt/UJ1s2KgW7XU5NocMQ8R/ZfK/d7by67iTAgxIm1VYuDYKHGybCxaF4i09piwH31ODhXHQwnDu" +
                "RZhYNzJsvJsePnmHDw+9Q4aGfVPEiL8piIhtoIzqInBUYuLgVLEsPCVOHk4WL+eni4uJUxQVkHt4cZ26nEp5aT11ZmyHMhmPpxjG" +
                "6FTjY+TUsaY/4X1fD/jXC+PV2MDqND1P2csmA2OCA8psszEdKW5EYxebsEWp8ifCzLxBy58tVCrK0JlfkhjyDKBbH2a0g8Uk6xjf" +
                "brDd/CabFDam2TbRnqtuU4Lhb/9fMEfPz7ZdkKwQd7H4cJrh7erIhtW5D7QVuCyW2B+g2Jdf/z4/QICyzW9A19Gmk+3NNTTZZX9d" +
                "WE1ja7rZnjhAm2aYW8Pl7larLq2uP5oywH6B8Fxu9QVdk/wuWNaNLxhif7rBfm9t+jngxocsL66ZMK7OX4A/n3XuX/+a6+cO/v+X" +
                "3Ju8urzaPuH1rtPqVveOT+sT+AD+FQ+6nLeGc8xvNli6e7gyXLcJ3pf96IqV3brhF/js5iaa6P6DxXD6tAnVXJ822cajeeuibLJz" +
                "3Pm/nYGnC9eG2RQi9FPfWWc+rGm3Ou6j/r85lb34/t9f2vDvqk42Wb72AyGEQgiEEAghEEIhhEIIhBAIIRBCIYRCCIQQCCEQQiGE" +
                "QgiEEAghEEIhhEIIhBAIIRBCIYRCCIQQCCEQQiGEQgiEEAghEEI+hA==");
    }

    static byte[] djvuAsli() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AAAIuREpWTURJUk0AAAAmgQACAAAAPgAAAVz//+K/ihvCVIIo4WEw39hfz3hcg6ns/tZ3Vj9GT1JNAAABFkRKVlVJ" +
                "TkZPAAAACgNSBEwYAGQAFgFTamJ6AAAAcYAqzmdix6O+l/NCzUrCDuJBb3J8xeSzLjCb11CYsDVh+GPeEhBQ+MbNOd+E26wbTCbM" +
                "vwxCOCaSZ8UhfzDW/durlQXYLDVhDUsYd7z2WbjkFqL5/C9faQwRkztxemFmmDI3ukUAFIdxne/+Zum4SK7fAFRYVHoAAAB+//8b" +
                "iD9SSKhZ0rMxHK3tRxBj16PIWGP2wxk3CU1AoI1pGg9DOpo9LBLsY1g3hSmEMY6Di6jar4+Ion3wDBr+ShG2nvt4NVjmUb5M1M2X" +
                "s9CElXOoMyfAM6iuDPV+xkT+9lTmBG7Y6n/KkA1FRqG1S1KKifQDU5l1PWtUgnNTRk9STQAAANZESlZVSU5GTwAAAAoDUgRMGABk" +
                "ABYBU2piegAAAHGAKs5nYsejvpfzQs1Kwg7iQW9yfMXksy4wm9dQmLA1Yfhj3hIQUPjGzTnfhNusG0wmzL8MQjgmkmfFIX8w1v3b" +
                "q5UF2Cw1YQ1LGHe89lm45Bai+fwvX2kMEZM7cXphZpgyN7pFABSHcZ3v/mbpuEiu3wBUWFR6AAAAPv//p4i799iIVqlFc8bynh2F" +
                "ITZ/W3Y5TZiRx9tkFqs0cf7Ox7bozpJiOSTe6rVYoiyiWWZj96joAs7XUUe/");
    }

    static byte[] zip(Object... namaIsi) throws Exception {
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(keluar)) {
            for (int i = 0; i < namaIsi.length; i += 2) {
                zip.putNextEntry(new ZipEntry((String) namaIsi[i]));
                Object isi = namaIsi[i + 1];
                zip.write(isi instanceof byte[] ? (byte[]) isi
                        : ((String) isi).getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return keluar.toByteArray();
    }

    static byte[] docx() throws Exception {
        String dokumen = "<?xml version=\"1.0\"?>"
                + "<w:document xmlns:w=\"urn:w\" xmlns:r=\"urn:r\" "
                + "xmlns:a=\"urn:a\" xmlns:wp=\"urn:wp\"><w:body>"
                + "<w:p><w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr>"
                + "<w:r><w:t>Judul Laporan Bos</w:t></w:r></w:p>"
                + "<w:p><w:r><w:t>Paragraf pertama sambel tempe.</w:t>"
                + "</w:r></w:p>"
                + "<w:p><w:pPr><w:numPr/></w:pPr><w:r><w:t>Butir satu"
                + "</w:t></w:r></w:p>"
                + "<w:tbl><w:tr><w:tc><w:p><w:r><w:t>Nama</w:t></w:r>"
                + "</w:p></w:tc><w:tc><w:p><w:r><w:t>Harga</w:t></w:r>"
                + "</w:p></w:tc></w:tr>"
                + "<w:tr><w:tc><w:p><w:r><w:t>Tempe</w:t></w:r></w:p>"
                + "</w:tc><w:tc><w:p><w:r><w:t>5000</w:t></w:r></w:p>"
                + "</w:tc></w:tr></w:tbl>"
                + "<w:p><w:hyperlink r:id=\"rId5\"><w:r><w:t>situs Bos"
                + "</w:t></w:r></w:hyperlink></w:p>"
                + "<w:p><w:r><wp:inline><wp:docPr descr=\"gambar merah\"/>"
                + "<a:graphic><a:graphicData><a:blip r:embed=\"rId6\"/>"
                + "</a:graphicData></a:graphic></wp:inline></w:r></w:p>"
                + "</w:body></w:document>";
        String rels = "<?xml version=\"1.0\"?>"
                + "<Relationships xmlns=\"urn:rels\">"
                + "<Relationship Id=\"rId5\" Target=\"https://contoh.id/bos\"/>"
                + "<Relationship Id=\"rId6\" Target=\"media/image1.png\"/>"
                + "</Relationships>";
        String kaki = "<?xml version=\"1.0\"?>"
                + "<w:footnotes xmlns:w=\"urn:w\"><w:footnote><w:p><w:r>"
                + "<w:t>Catatan kaki tempe</w:t></w:r></w:p></w:footnote>"
                + "</w:footnotes>";
        return zip("word/document.xml", dokumen,
                "word/_rels/document.xml.rels", rels,
                "word/footnotes.xml", kaki,
                "word/media/image1.png", pngMerah());
    }

    static byte[] xlsx() throws Exception {
        String bersama = "<?xml version=\"1.0\"?>"
                + "<sst xmlns=\"urn:x\"><si><t>Barang</t></si>"
                + "<si><t>Harga</t></si><si><t>Tempe</t></si>"
                + "<si><t>Sambel</t></si><si><t>Total</t></si>"
                + "<si><t>Gabung sel</t></si></sst>";
        String buku = "<?xml version=\"1.0\"?>"
                + "<workbook xmlns=\"urn:x\" xmlns:r=\"urn:r\"><sheets>"
                + "<sheet name=\"Harga\" r:id=\"rId1\"/>"
                + "<sheet name=\"Kedua\" r:id=\"rId2\"/></sheets></workbook>";
        String rels = "<?xml version=\"1.0\"?>"
                + "<Relationships xmlns=\"urn:rels\">"
                + "<Relationship Id=\"rId1\" Target=\"worksheets/sheet1.xml\"/>"
                + "<Relationship Id=\"rId2\" Target=\"worksheets/sheet2.xml\"/>"
                + "</Relationships>";
        String lembar1 = "<?xml version=\"1.0\"?>"
                + "<worksheet xmlns=\"urn:x\"><sheetData>"
                + "<row r=\"1\"><c r=\"A1\" t=\"s\"><v>0</v></c>"
                + "<c r=\"B1\" t=\"s\"><v>1</v></c></row>"
                + "<row r=\"2\"><c r=\"A2\" t=\"s\"><v>2</v></c>"
                + "<c r=\"B2\"><v>5000</v></c></row>"
                + "<row r=\"3\"><c r=\"A3\" t=\"s\"><v>3</v></c>"
                + "<c r=\"B3\"><v>3000</v></c></row>"
                + "<row r=\"4\"><c r=\"A4\" t=\"s\"><v>4</v></c>"
                + "<c r=\"B4\"><f>SUM(B2:B3)</f><v>8000</v></c></row>"
                + "<row r=\"5\"><c r=\"B5\"><f>B2*2+100</f><v>10100</v></c>"
                + "</row>"
                + "<row r=\"6\"><c r=\"A6\" t=\"s\"><v>5</v></c></row>"
                + "</sheetData><mergeCells><mergeCell ref=\"A6:B6\"/>"
                + "</mergeCells></worksheet>";
        String lembar2 = "<?xml version=\"1.0\"?>"
                + "<worksheet xmlns=\"urn:x\"><sheetData><row r=\"1\">"
                + "<c r=\"A1\" t=\"inlineStr\"><is><t>Lembar kedua isi</t>"
                + "</is></c></row></sheetData></worksheet>";
        String komentar = "<?xml version=\"1.0\"?>"
                + "<comments xmlns=\"urn:x\"><commentList><comment>"
                + "<text><t>Komentar harga naik</t></text></comment>"
                + "</commentList></comments>";
        return zip("xl/workbook.xml", buku,
                "xl/_rels/workbook.xml.rels", rels,
                "xl/sharedStrings.xml", bersama,
                "xl/worksheets/sheet1.xml", lembar1,
                "xl/worksheets/sheet2.xml", lembar2,
                "xl/comments1.xml", komentar,
                "xl/media/image1.png", pngMerah());
    }

    static byte[] pptx() throws Exception {
        String presentasi = "<?xml version=\"1.0\"?>"
                + "<p:presentation xmlns:p=\"urn:p\" xmlns:r=\"urn:r\">"
                + "<p:sldIdLst><p:sldId r:id=\"rId1\"/>"
                + "<p:sldId r:id=\"rId2\"/></p:sldIdLst></p:presentation>";
        String rels = "<?xml version=\"1.0\"?>"
                + "<Relationships xmlns=\"urn:rels\">"
                + "<Relationship Id=\"rId1\" Target=\"slides/slide1.xml\"/>"
                + "<Relationship Id=\"rId2\" Target=\"slides/slide2.xml\"/>"
                + "</Relationships>";
        String slide1 = "<?xml version=\"1.0\"?>"
                + "<p:sld xmlns:p=\"urn:p\" xmlns:a=\"urn:a\" "
                + "xmlns:r=\"urn:r\"><p:cSld><p:spTree>"
                + "<p:sp><p:txBody><a:p><a:r><a:t>Judul Slide Bos</a:t>"
                + "</a:r></a:p><a:p><a:r><a:t>Butir slide satu</a:t></a:r>"
                + "</a:p></p:txBody></p:sp>"
                + "<p:graphicFrame><a:tbl><a:tr><a:tc><a:txBody><a:p>"
                + "<a:r><a:t>Kolom A</a:t></a:r></a:p></a:txBody></a:tc>"
                + "<a:tc><a:txBody><a:p><a:r><a:t>Kolom B</a:t></a:r>"
                + "</a:p></a:txBody></a:tc></a:tr></a:tbl></p:graphicFrame>"
                + "<p:pic><p:nvPicPr><p:cNvPr descr=\"merah.png\"/>"
                + "</p:nvPicPr><p:blipFill><a:blip r:embed=\"rId2\"/>"
                + "</p:blipFill></p:pic>"
                + "</p:spTree></p:cSld></p:sld>";
        String slide1Rels = "<?xml version=\"1.0\"?>"
                + "<Relationships xmlns=\"urn:rels\">"
                + "<Relationship Id=\"rId2\" Target=\"../media/image1.png\"/>"
                + "<Relationship Id=\"rId3\" "
                + "Target=\"../notesSlides/notesSlide1.xml\"/>"
                + "</Relationships>";
        String catatan = "<?xml version=\"1.0\"?>"
                + "<p:notes xmlns:p=\"urn:p\" xmlns:a=\"urn:a\"><p:cSld>"
                + "<p:spTree><p:sp><p:txBody><a:p><a:r>"
                + "<a:t>Catatan pembicara rahasia</a:t></a:r></a:p>"
                + "</p:txBody></p:sp></p:spTree></p:cSld></p:notes>";
        String slide2 = "<?xml version=\"1.0\"?>"
                + "<p:sld xmlns:p=\"urn:p\" xmlns:a=\"urn:a\"><p:cSld>"
                + "<p:spTree><p:sp><p:txBody><a:p><a:r><a:t>Slide Kedua"
                + "</a:t></a:r></a:p></p:txBody></p:sp></p:spTree>"
                + "</p:cSld></p:sld>";
        return zip("ppt/presentation.xml", presentasi,
                "ppt/_rels/presentation.xml.rels", rels,
                "ppt/slides/slide1.xml", slide1,
                "ppt/slides/_rels/slide1.xml.rels", slide1Rels,
                "ppt/notesSlides/notesSlide1.xml", catatan,
                "ppt/slides/slide2.xml", slide2,
                "ppt/media/image1.png", pngMerah());
    }

    static byte[] odt() throws Exception {
        String isi = "<?xml version=\"1.0\"?>"
                + "<office:document-content xmlns:office=\"urn:o\" "
                + "xmlns:text=\"urn:t\" xmlns:table=\"urn:tb\" "
                + "xmlns:draw=\"urn:d\" xmlns:xlink=\"urn:x\">"
                + "<office:body><office:text>"
                + "<text:h text:outline-level=\"1\">Judul ODT Bos</text:h>"
                + "<text:p>Paragraf odt tempe.</text:p>"
                + "<table:table><table:table-row>"
                + "<table:table-cell><text:p>Nama</text:p></table:table-cell>"
                + "<table:table-cell><text:p>Harga</text:p>"
                + "</table:table-cell></table:table-row>"
                + "<table:table-row>"
                + "<table:table-cell><text:p>Tempe</text:p></table:table-cell>"
                + "<table:table-cell><text:p>5000</text:p>"
                + "</table:table-cell></table:table-row></table:table>"
                + "<text:p><draw:frame><draw:image "
                + "xlink:href=\"Pictures/gambar.png\"/></draw:frame></text:p>"
                + "</office:text></office:body></office:document-content>";
        return zip("content.xml", isi, "Pictures/gambar.png", pngMerah());
    }

    static byte[] ods() throws Exception {
        String isi = "<?xml version=\"1.0\"?>"
                + "<office:document-content xmlns:office=\"urn:o\" "
                + "xmlns:text=\"urn:t\" xmlns:table=\"urn:tb\">"
                + "<office:body><office:spreadsheet>"
                + "<table:table table:name=\"Harga\">"
                + "<table:table-row>"
                + "<table:table-cell><text:p>Tempe</text:p></table:table-cell>"
                + "<table:table-cell office:value=\"5000\"><text:p>5000"
                + "</text:p></table:table-cell></table:table-row>"
                + "<table:table-row>"
                + "<table:table-cell><text:p>Sambel</text:p></table:table-cell>"
                + "<table:table-cell office:value=\"3000\"><text:p>3000"
                + "</text:p></table:table-cell></table:table-row>"
                + "<table:table-row>"
                + "<table:table-cell><text:p>Total</text:p></table:table-cell>"
                + "<table:table-cell table:formula=\"of:=SUM([.B1:.B2])\" "
                + "office:value=\"8000\"><text:p>8000</text:p>"
                + "</table:table-cell></table:table-row>"
                + "</table:table></office:spreadsheet></office:body>"
                + "</office:document-content>";
        return zip("content.xml", isi);
    }

    static byte[] epub(boolean berDrm) throws Exception {
        String wadah = "<?xml version=\"1.0\"?>"
                + "<container xmlns=\"urn:c\"><rootfiles>"
                + "<rootfile full-path=\"OEBPS/content.opf\"/>"
                + "</rootfiles></container>";
        String opf = "<?xml version=\"1.0\"?>"
                + "<package xmlns=\"urn:opf\"><manifest>"
                + "<item id=\"bab1\" href=\"bab1.xhtml\"/>"
                + "<item id=\"gambar\" href=\"gambar.png\"/></manifest>"
                + "<spine><itemref idref=\"bab1\"/></spine></package>";
        String bab = "<html><body><h1>Bab Satu Bos</h1>"
                + "<p>Isi epub sambel tempe.</p>"
                + "<img src=\"gambar.png\" alt=\"gambar merah\"/>"
                + "</body></html>";
        if (berDrm)
            return zip("META-INF/container.xml", wadah,
                    "META-INF/encryption.xml",
                    "<encryption xmlns=\"urn:e\"><EncryptedData/>"
                            + "</encryption>",
                    "OEBPS/content.opf", opf, "OEBPS/bab1.xhtml", bab,
                    "OEBPS/gambar.png", pngMerah());
        return zip("META-INF/container.xml", wadah,
                "OEBPS/content.opf", opf, "OEBPS/bab1.xhtml", bab,
                "OEBPS/gambar.png", pngMerah());
    }

    static byte[] odp() throws Exception {
        String isi = "<?xml version=\"1.0\"?>"
                + "<office:document-content xmlns:office=\"urn:o\" "
                + "xmlns:text=\"urn:t\" xmlns:draw=\"urn:d\" "
                + "xmlns:table=\"urn:tb\" xmlns:xlink=\"urn:x\">"
                + "<office:body><office:presentation>"
                + "<draw:page draw:name=\"Pembuka\">"
                + "<draw:frame><draw:text-box><text:p>Judul ODP Bos</text:p>"
                + "</draw:text-box></draw:frame>"
                + "<draw:frame><draw:image "
                + "xlink:href=\"Pictures/gambar.png\"/></draw:frame>"
                + "</draw:page>"
                + "<draw:page draw:name=\"Kedua\">"
                + "<draw:frame><draw:text-box><text:p>Isi slide kedua</text:p>"
                + "</draw:text-box></draw:frame></draw:page>"
                + "</office:presentation></office:body>"
                + "</office:document-content>";
        return zip("content.xml", isi, "Pictures/gambar.png", pngMerah());
    }

    /** PDF pratinjau Pages sederhana satu halaman. */
    static byte[] pdfPratinjau() {
        String aliran = "BT /F1 24 Tf 72 720 Td "
                + "(Judul Pratinjau Bos) Tj ET";
        String pdf = "%PDF-1.4\n"
                + "1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n"
                + "2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n"
                + "3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 612 792]"
                + "/Contents 4 0 R/Resources<</Font<</F1 5 0 R>>>>>>endobj\n"
                + "4 0 obj<</Length " + aliran.length() + ">>stream\n"
                + aliran + "\nendstream endobj\n"
                + "5 0 obj<</Type/Font/Subtype/Type1/BaseFont/Helvetica>>"
                + "endobj\n"
                + "trailer<</Root 1 0 R>>\n%%EOF";
        return pdf.getBytes(StandardCharsets.US_ASCII);
    }
}
