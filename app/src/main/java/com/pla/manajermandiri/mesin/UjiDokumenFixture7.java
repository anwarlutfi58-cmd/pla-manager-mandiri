package com.pla.manajermandiri.mesin;

/**
 * Fixture DjVu nyata tambahan dari alat VM (DjVuLibre dan
 * Pillow 10.2.0), disematkan utuh sebagai base64.
 *
 * djvuBgJpegProgresif: gradien warna 64x48 disimpan Pillow
 * sebagai JPEG progresif (SOF2, seleksi spektral dan
 * aproksimasi berturut-turut, kualitas 85) lalu dirakit
 * menjadi DjVu INFO+BGjp. ddjvu memberi rata-rata RGB
 * 125.9/117.6/109.9 dan 14 piksel hitam; Pillow memberi
 * angka yang sama pada ketelitian satu desimal.
 *
 * djvuPaletFgbz: pola 200x120 berisi 32 tanda kotak merah
 * dan biru di atas putih, dibuat cpaldjvu. Berkas berisi
 * Sjbz, FGbz versi berindeks (palet biru/merah/putih dan
 * tabel indeks BZZ 32 tanda: 16 tanda warna 0 biru dan 16
 * tanda warna 1 merah), dan BG44 latar 17x10. ddjvu memberi
 * 832 piksel merah, 832 piksel biru, sisanya putih.
 */
final class UjiDokumenFixture7 {
    private UjiDokumenFixture7() {}

    static byte[] djvuBgJpegProgresif() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AAAMcREpWVUlORk8AAAAKAEAAMBgAAGQWAUJHanAAAAL+/9j/4AAQSkZJRgABAQAA" +
                "AQABAAD/2wBDAAUDBAQEAwUEBAQFBQUGBwwIBwcHBw8LCwkMEQ8SEhEPERETFhwXExQaFRERGCEY" +
                "Gh0dHx8fExciJCIeJBweHx7/2wBDAQUFBQcGBw4ICA4eFBEUHh4eHh4eHh4eHh4eHh4eHh4eHh4e" +
                "Hh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh7/wgARCAAwAEADASIAAhEBAxEB/8QAFgABAQEA" +
                "AAAAAAAAAAAAAAAABAYH/8QAFwEBAQEBAAAAAAAAAAAAAAAABQMCB//aAAwDAQACEAMQAAAByVK1" +
                "ZwNS00YIlaaLkStNGJRK0lcbIlaaMEStNVyJYmjEmlaiuNjUtNGCJWmjBErTRf8A/8QAFRABAQAA" +
                "AAAAAAAAAAAAAAAAAgD/2gAIAQEAAQUCIiIiIiIiIiIiIiIiIiIiIiIiIiIiIiIiIiIiIiIiIiIi" +
                "IiIiIiIiIiIiIiIiIiIi/8QAFhEAAwAAAAAAAAAAAAAAAAAAAAME/9oACAEDAQE/AU0CaBNAmgTQ" +
                "JoE0CaBNAmgTQJoP/8QAFhEAAwAAAAAAAAAAAAAAAAAAAAEC/9oACAECAQE/AVQqFQqFQqFQqFQq" +
                "FQqP/8QAFBABAAAAAAAAAAAAAAAAAAAAUP/aAAgBAQAGPwJD/8QAFhABAQEAAAAAAAAAAAAAAAAA" +
                "YQAQ/9oACAEBAAE/IZGGGGGHVGGHEYcRxGGGGGHVGGHEYYYcRhhhhh1RhhxG/9oADAMBAAIAAwAA" +
                "ABDmAc4d73DmII//xAAXEQADAQAAAAAAAAAAAAAAAAAAITFh/9oACAEDAQE/EJM2JMkzYkyTJM2J" +
                "MkyTP//EABQRAQAAAAAAAAAAAAAAAAAAADD/2gAIAQIBAT8QRVVVX//EABcQAQEBAQAAAAAAAAAA" +
                "AAAAADEAIRD/2gAIAQEAAT8QLIoUKFChQsiyKFxCyKFCyKFkUKFChQoWRZFC4hZFChQoWRQoUKFC" +
                "hZFkULiFkU//2Q==");
    }

    static byte[] djvuPaletFgbz() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AAAB5REpWVUlORk8AAAAKAMgAeBgAZAAWAVNqYnoAAAAdgLa6jTpPujFA5/LnLQqr" +
                "57WxykX/v9gsRu0tZj8ARkdiegAAABmAAAP/AAAAAP////8AACD//77AObOI1hl/AEJHNDQAAAAT" +
                "AGEBAgARAAqK5uGxN9l/KoqnJw==");
    }
}
