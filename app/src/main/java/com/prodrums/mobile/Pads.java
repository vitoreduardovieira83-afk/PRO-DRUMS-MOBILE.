package com.prodrums.mobile;

/** As 12 peças na tela e os slots de som que cada uma usa. */
final class Pads {
    static final int KICK = 0, SNARE = 1, TOM1 = 2, TOM2 = 3, FLOOR = 4, HH_OPEN = 5, HH_CLOSED = 6,
            HH_PEDAL = 7, CRASH1 = 8, CRASH2 = 9, RIDE = 10, BELL = 11, COUNT = 12;
    static final String[] NAMES = {"Bumbo", "Caixa", "Tom 1", "Tom 2", "Surdo", "HH Aberto",
            "HH Fechado", "HH Pedal", "Crash 1", "Crash 2", "Ride", "Ride Bell"};
    /** Mesma ordem do enum Slot em engine.h. */
    static final String[] SLOTS = {"kick", "snare", "snare_rim", "snare_side", "tom1", "tom2", "floor",
            "hh_closed", "hh_half", "hh_open", "hh_pedal", "crash1", "crash2", "ride", "bell"};
    static final int S_KICK = 0, S_SNARE = 1, S_RIM = 2, S_SIDE = 3, S_TOM1 = 4, S_TOM2 = 5, S_FLOOR = 6,
            S_HHC = 7, S_HHH = 8, S_HHO = 9, S_HHP = 10, S_CRASH1 = 11, S_CRASH2 = 12, S_RIDE = 13, S_BELL = 14;
    static final int[][] PAD_SLOTS = {{S_KICK}, {S_SNARE, S_RIM, S_SIDE}, {S_TOM1}, {S_TOM2}, {S_FLOOR},
            {S_HHO, S_HHH}, {S_HHC}, {S_HHP}, {S_CRASH1}, {S_CRASH2}, {S_RIDE}, {S_BELL}};

    static int padOfSlot(int slot) {
        for (int p = 0; p < COUNT; p++)
            for (int s : PAD_SLOTS[p]) if (s == slot) return p;
        return 0;
    }
}
