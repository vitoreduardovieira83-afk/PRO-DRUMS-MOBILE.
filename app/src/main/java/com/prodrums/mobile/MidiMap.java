package com.prodrums.mobile;

/** Notas General MIDI / Roland TD. */
final class MidiMap {
    static final int[] NOTE_OF_SLOT = {36, 38, 40, 37, 48, 45, 43, 42, 23, 46, 44, 49, 57, 51, 53};

    static int slotOf(int note) {
        switch (note) {
            case 35: case 36: return Pads.S_KICK;
            case 38: return Pads.S_SNARE;
            case 39: case 40: return Pads.S_RIM;
            case 37: return Pads.S_SIDE;
            case 48: case 50: return Pads.S_TOM1;
            case 45: case 47: return Pads.S_TOM2;
            case 41: case 43: case 58: return Pads.S_FLOOR;
            case 22: case 42: return Pads.S_HHC;
            case 23: return Pads.S_HHH;
            case 26: case 46: return Pads.S_HHO;
            case 44: return Pads.S_HHP;
            case 49: case 55: return Pads.S_CRASH1;
            case 52: case 57: return Pads.S_CRASH2;
            case 51: case 59: return Pads.S_RIDE;
            case 53: return Pads.S_BELL;
            default: return -1;
        }
    }
}
