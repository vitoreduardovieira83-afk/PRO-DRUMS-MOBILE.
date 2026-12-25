package com.prodrums.mobile;

/** Aparência de cada kit, na mesma ordem de Kits.ALL. As imagens 3D ficam em assets/art/<id>/. */
final class Look {
    final String id, series, tagline;
    final int accent, shellLight, shellDark, hoop;
    /** Kit de fotos reais (assets/photokits/&lt;id&gt;/) em vez das peças 3D. */
    final boolean photo;

    private Look(String id, String series, String tagline, int accent, int shellLight, int shellDark, int hoop) {
        this(id, series, tagline, accent, shellLight, shellDark, hoop, false);
    }

    private Look(String id, String series, String tagline, int accent, int shellLight, int shellDark, int hoop,
                 boolean photo) {
        this.photo = photo;
        this.id = id; this.series = series; this.tagline = tagline; this.accent = 0xFF000000 | accent;
        this.shellLight = shellLight; this.shellDark = shellDark; this.hoop = hoop;
    }

    static final Look[] ALL = {
        new Look("studio", "STUDIO CUSTOM", "Maple natural, peles porosas", 0xFFB347, 0xFFE0A45A, 0xFF6E3A12, 0xFFCDD3DC),
        new Look("gospel", "GOSPEL SIGNATURE", "Degradê roxo, aros dourados", 0xFFD45E, 0xFF150A38, 0xFF8A4FE0, 0xFFD9B35C),
        new Look("rock", "ROCK LEGACY", "Glitter vermelho e pratos brilhantes", 0xFF4D4D, 0xFFD0252E, 0xFF45050A, 0xFFCDD3DC),
        new Look("metal", "METAL OBSIDIAN", "Chamas sobre preto, pratos escuros", 0xFF2E3F, 0xFF08080A, 0xFFE23A12, 0xFF24262B),
        new Look("jazz", "JAZZ CLASSIC", "Champanhe e bronze envelhecido", 0x5FD4C4, 0xFFE3CB96, 0xFF6F5830, 0xFFCDD3DC),
        new Look("funk", "FUNK AMBER", "Sunburst âmbar anos 70", 0xFF8A1F, 0xFFFFA22E, 0xFF4A1702, 0xFFCDD3DC),
        new Look("electronic", "NEON GRID", "Grade neon, som processado", 0x22E6FF, 0xFF22E6FF, 0xFFFF2EC8, 0xFF24262B),
        new Look("vintage", "HERITAGE 1968", "Madrepérola e pele de couro", 0xD9A55B, 0xFFF3EEDF, 0xFF9A8F78, 0xFFCDD3DC),
        new Look("reggaeton", "DEMBOW GOLD", "Holográfico com aros dourados", 0xFF3DAE, 0xFFFF3DAE, 0xFFFF3DAE, 0xFFD9B35C),
        new Look("trap", "TRAP LAVA", "Lava sobre preto", 0xFF5A1F, 0xFFFF5A1F, 0xFFFF5A1F, 0xFF24262B),
        new Look("boombap", "GOLDEN ERA", "Nogueira escura, golden era", 0xC9A227, 0xFF8A4F2C, 0xFF2A1409, 0xFF9AA0A8),
        new Look("lofi", "TAPE SESSION", "Camuflagem fosca, som empoeirado", 0xB7C28A, 0xFF4A5A32, 0xFF4A5A32, 0xFF9AA0A8),
        new Look("neosoul", "VELVET", "Jacarandá e latão", 0xE0784F, 0xFFB5513A, 0xFF3A130C, 0xFFB5944A),
        new Look("pop", "POP ARENA", "Branco brilhante com listras", 0xFF4D6A, 0xFFF4F4F4, 0xFFD01F2A, 0xFFCDD3DC),
        new Look("punk", "PUNK RIOT", "Xadrez preto e branco", 0xFFE600, 0xFF101010, 0xFFF2F2F2, 0xFFCDD3DC),
        new Look("indie", "GARAGE", "Degradê petróleo e cobre", 0x5FE0D0, 0xFF12403F, 0xFF3FB0A8, 0xFFC27A52),
        new Look("blues", "DELTA", "Tobacco sunburst", 0xE0A32E, 0xFFE9B13A, 0xFF2E0F05, 0xFFCDD3DC),
        new Look("country", "NASHVILLE", "Carvalho claro, pele de couro", 0xD9A55B, 0xFFE8C98A, 0xFFA97B3C, 0xFF9AA0A8),
        new Look("afrobeat", "SAVANNA", "Escamas douradas", 0xFFB020, 0xFFFFB020, 0xFFE04A10, 0xFF24262B),
        new Look("samba", "CARNAVAL", "Verde e amarelo, carnaval", 0x2EE07A, 0xFF0B7A3B, 0xFFF4D21F, 0xFFD9B35C),
        new Look("fusion", "CARBON PRO", "Fibra de carbono", 0x8FA8FF, 0xFF888888, 0xFF888888, 0xFF9AA0A8),
        new Look("progressive", "COSMOS", "Galáxia roxa", 0xB07CFF, 0xFF5B2BA8, 0xFFE040A0, 0xFF24262B),
        new Look("hardrock", "70s CHROME", "Cromo espelhado dos anos 70", 0xFF9A3C, 0xFFDDE2EA, 0xFFA9B0BC, 0xFFCDD3DC),
        new Look("brushjazz", "MIDNIGHT BLUE", "Azul meia-noite, vassourinhas", 0x7AA8FF, 0xFF2A4C9A, 0xFF080F2A, 0xFFCDD3DC),
        new Look("cinema", "EPIC HALL", "Mármore, som de sala épica", 0x9FC4FF, 0xFFE8ECF2, 0xFF3A4660, 0xFFCDD3DC),
        new Look("worship", "WORSHIP GRACE", "Branco pérola e dourado, som amplo", 0xFFE6A8, 0xFFFAF6EE, 0xFFC9B889, 0xFFD9B35C),
        new Look("piseiro", "PISEIRO FIRE", "Degradê fogo, com sino e pedal extras", 0xFF7A1A, 0xFF4A0A3A, 0xFFFF7A1A, 0xFFC27A52),
        new Look("forro", "FORRÓ VUMBORA", "Fotos reais das peças, 14 sons próprios", 0x8CE63C, 0xFF7CFF3A, 0xFF1E5A10, 0xFFCDD3DC, true),
    };
}
