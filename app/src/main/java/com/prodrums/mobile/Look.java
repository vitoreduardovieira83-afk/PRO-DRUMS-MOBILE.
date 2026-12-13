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
        new Look("Maple natural e bronze", PLANKS, LACQUER, 0xFF2B1D12, 0xFF120C08,
                0xFFD8974A, 0xFF6A3812, 0xFFD9DEE4, 0xFFF1EEE6, 0xFF2A2621, 0xFFF6DA92, 0xFFC0903F, 0xFF66481A, 0xFFFFB347),
        new Look("Palco gospel, laca violeta", SPOTS, SPARKLE, 0xFF24123F, 0xFF0A0614,
                0xFF8A3FBF, 0xFF2A0B45, 0xFFD9DEE4, 0xFFF4F2F6, 0xFF2B1A48, 0xFFFFE7A0, 0xFFD1A544, 0xFF76581B, 0xFFFFD45E),
        new Look("Laca cereja sobre tapete", RUG, LACQUER, 0xFF3A0E10, 0xFF140506,
                0xFFC22A2C, 0xFF4F070B, 0xFFD5DAE0, 0xFFEFECE5, 0xFF33100F, 0xFFF3D58C, 0xFFBA8A36, 0xFF624516, 0xFFFF4D4D),
        new Look("Madeira preta, bronze escuro", PLATE, LACQUER, 0xFF17181B, 0xFF050506,
                0xFF3B332F, 0xFF0B0807, 0xFFC3C9D2, 0xFFE9E7E2, 0xFF17181B, 0xFFCFAE74, 0xFF8C6C3C, 0xFF3F2E16, 0xFFFF2E3F),
        new Look("Champanhe e bronze envelhecido", CLUB, SPARKLE, 0xFF0F2233, 0xFF060B12,
                0xFFCDAE6E, 0xFF6B5128, 0xFFDCE1E6, 0xFFF1E9D6, 0xFF3A3020, 0xFFDFBB7E, 0xFF9C7338, 0xFF4C3819, 0xFF5FD4C4),
        new Look("Âmbar anos 70", RETRO, LACQUER, 0xFF3B1F0C, 0xFF1A0C06,
                0xFFE07F22, 0xFF5A2203, 0xFFE3E0D6, 0xFFF4EBD6, 0xFF4A2405, 0xFFF8CF8C, 0xFFC08434, 0xFF673F14, 0xFFFF8A1F),
        new Look("Madeira azul noite, som processado", SPOTS, SPARKLE, 0xFF07101F, 0xFF020309,
                0xFF2F5A99, 0xFF081630, 0xFFD6DCE6, 0xFFEEF1F5, 0xFF10203A, 0xFFEFD79A, 0xFFB38C45, 0xFF5A431C, 0xFF22E6FF),
        new Look("Mogno e pátina", OLD_WOOD, LACQUER, 0xFF2E2418, 0xFF15100A,
                0xFF9C5732, 0xFF35170A, 0xFFC9C6BC, 0xFFE6DABD, 0xFF3D2F1B, 0xFFD6BC80, 0xFF92713A, 0xFF46331A, 0xFFD9A55B),
    };
}
