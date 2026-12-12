package com.prodrums.mobile;

/** Identidade visual de cada kit, na mesma ordem de Kits.ALL. */
final class Look {
    static final int PLANKS = 0, SPOTS = 1, RUG = 2, PLATE = 3, CLUB = 4, RETRO = 5, GRID = 6, OLD_WOOD = 7;
    static final int PLAIN = 0, LACQUER = 1, SPARKLE = 2, PEARL = 3, NEON = 4;

    final String tagline;
    final int floor, finish;
    final int bgTop, bgBottom, shellLight, shellDark, hoop, head, label, cymLight, cymMid, cymDark, accent;

    private Look(String tagline, int floor, int finish, int bgTop, int bgBottom, int shellLight, int shellDark,
                 int hoop, int head, int label, int cymLight, int cymMid, int cymDark, int accent) {
        this.tagline = tagline; this.floor = floor; this.finish = finish;
        this.bgTop = bgTop; this.bgBottom = bgBottom; this.shellLight = shellLight; this.shellDark = shellDark;
        this.hoop = hoop; this.head = head; this.label = label;
        this.cymLight = cymLight; this.cymMid = cymMid; this.cymDark = cymDark; this.accent = accent;
    }

    static final Look[] ALL = {
        new Look("Maple natural, peles brancas", PLANKS, LACQUER, 0xFF2B1D12, 0xFF120C08,
                0xFFE2A45C, 0xFF7A4518, 0xFFD9DEE4, 0xFFEDEAE2, 0xFF2A2621, 0xFFFFE7A3, 0xFFCF9F45, 0xFF7A5A1F, 0xFFFFB347),
        new Look("Glitter roxo e ferragens douradas", SPOTS, SPARKLE, 0xFF2A1250, 0xFF0C0618,
                0xFF9B55E0, 0xFF3A146B, 0xFFF2CF6B, 0xFFF4F1FA, 0xFF2B1A48, 0xFFFFF4C2, 0xFFE8BE55, 0xFF94701F, 0xFFFFD45E),
        new Look("Laca cereja sobre tapete vermelho", RUG, LACQUER, 0xFF3A0E10, 0xFF140506,
                0xFFE0343A, 0xFF6E0A10, 0xFFD5DAE0, 0xFFE9E6DF, 0xFF33100F, 0xFFFFE096, 0xFFC8963C, 0xFF70501C, 0xFFFF4D4D),
        new Look("Preto total, pratos escuros", PLATE, PLAIN, 0xFF17181B, 0xFF050506,
                0xFF33353B, 0xFF08090A, 0xFF555A63, 0xFF17181B, 0xFFF0F0F0, 0xFFAEB4BD, 0xFF5A606A, 0xFF23262C, 0xFFFF2E3F),
        new Look("Champanhe e bronze envelhecido", CLUB, SPARKLE, 0xFF0F2233, 0xFF060B12,
                0xFFE9D3A1, 0xFF8C7443, 0xFFDCE1E6, 0xFFF1E9D6, 0xFF3A3020, 0xFFE9C68A, 0xFFA87C3E, 0xFF57401F, 0xFF5FD4C4),
        new Look("Anos 70, laranja e cobre", RETRO, LACQUER, 0xFF3B1F0C, 0xFF1A0C06,
                0xFFFF9A2E, 0xFF9C3D05, 0xFFE3E0D6, 0xFFF3D9A4, 0xFF4A2405, 0xFFFFD0A0, 0xFFD07E45, 0xFF7C3E1C, 0xFFFF8A1F),
        new Look("Peles de malha e anéis de luz", GRID, NEON, 0xFF07101F, 0xFF020309,
                0xFF1C2433, 0xFF05070C, 0xFF2D3648, 0xFF262B36, 0xFFE9FBFF, 0xFF46506A, 0xFF232A3B, 0xFF10141F, 0xFF22E6FF),
        new Look("Marfim perolado e pátina", OLD_WOOD, PEARL, 0xFF2E2418, 0xFF15100A,
                0xFFF1E8D2, 0xFFA8987A, 0xFFB9B3A3, 0xFFD9CBA8, 0xFF3D2F1B, 0xFFD8C088, 0xFF96783F, 0xFF4E3C1E, 0xFFD9A55B),
    };
}
