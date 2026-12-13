package com.prodrums.mobile;

/** A bateria de cada kit, na mesma ordem de Kits.ALL. Marcas e linhas são próprias do V-DRUMS. */
final class Look {
    static final int LACQUER = 0, FADE = 1, SPARKLE = 2, PEARL = 3;  // acabamento do casco
    static final int COATED = 0, CLEAR = 1, EBONY = 2, CALF = 3;     // pele
    static final int TRADITIONAL = 0, BRILLIANT = 1, RAW = 2, BLACK = 3;  // prato

    final String series, tagline;
    final int finish, skin, cymbal, rideCymbal;
    final int shellLight, shellDark, hoop, accent;

    private Look(String series, String tagline, int finish, int shellLight, int shellDark, int hoop, int skin,
                 int cymbal, int rideCymbal, int accent) {
        this.series = series; this.tagline = tagline; this.finish = finish;
        this.shellLight = shellLight; this.shellDark = shellDark; this.hoop = hoop; this.skin = skin;
        this.cymbal = cymbal; this.rideCymbal = rideCymbal; this.accent = accent;
    }

    private static final int CHROME = 0xFFC9CFD8, GOLD = 0xFFD2AD62, BLACK_HOOP = 0xFF3A3D44;

    static final Look[] ALL = {
        new Look("STUDIO CUSTOM", "Maple natural, peles porosas", LACQUER, 0xFFE0A45A, 0xFF6E3A12,
                CHROME, COATED, TRADITIONAL, TRADITIONAL, 0xFFFFB347),
        new Look("GOSPEL SIGNATURE", "Degradê roxo, aros dourados, peles transparentes", FADE, 0xFF7A45D0,
                0xFF150A38, GOLD, CLEAR, BRILLIANT, RAW, 0xFFFFD45E),
        new Look("ROCK LEGACY", "Glitter vermelho e pratos brilhantes", SPARKLE, 0xFFD0252E, 0xFF45050A,
                CHROME, CLEAR, BRILLIANT, TRADITIONAL, 0xFFFF4D4D),
        new Look("METAL OBSIDIAN", "Preto total, pratos escuros", LACQUER, 0xFF34363D, 0xFF030304,
                BLACK_HOOP, EBONY, BLACK, BLACK, 0xFFFF2E3F),
        new Look("JAZZ CLASSIC", "Champanhe e bronze envelhecido", SPARKLE, 0xFFE3CB96, 0xFF6F5830,
                CHROME, COATED, RAW, RAW, 0xFF5FD4C4),
        new Look("FUNK AMBER", "Degradê âmbar anos 70", FADE, 0xFFFFA22E, 0xFF4A1702,
                CHROME, CLEAR, TRADITIONAL, BRILLIANT, 0xFFFF8A1F),
        new Look("MIDNIGHT", "Degradê azul noite, som processado", FADE, 0xFF2F7FD8, 0xFF020A22,
                BLACK_HOOP, CLEAR, BRILLIANT, BLACK, 0xFF22E6FF),
        new Look("HERITAGE 1968", "Madrepérola e pele de couro", PEARL, 0xFFF3EEDF, 0xFF8E8370,
                CHROME, CALF, RAW, TRADITIONAL, 0xFFD9A55B),
    };
}
