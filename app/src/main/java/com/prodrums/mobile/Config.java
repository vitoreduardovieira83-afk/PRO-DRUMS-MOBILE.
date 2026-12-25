package com.prodrums.mobile;

import android.content.Context;
import android.content.SharedPreferences;

/** Todas as configurações persistidas. */
final class Config {
    private final SharedPreferences p;
    Config(Context c) { p = c.getSharedPreferences("prodrums", Context.MODE_PRIVATE); }

    int getInt(String k, int d) { return p.getInt(k, d); }
    float get(String k, float d) { return p.getFloat(k, d); }
    boolean getBool(String k, boolean d) { return p.getBoolean(k, d); }
    void put(String k, int v) { p.edit().putInt(k, v).apply(); }
    void put(String k, float v) { p.edit().putFloat(k, v).apply(); }
    void put(String k, boolean v) { p.edit().putBoolean(k, v).apply(); }
    void remove(String k) { p.edit().remove(k).apply(); }

    /** -1 = fonte padrão do kit. */
    int source(int kit, int pad) { return getInt("src." + kit + "." + pad, -1); }

    /** Ajustes por kit: cada kit guarda a sua própria mistura. */
    static String k(String name, int kit, int pad) { return name + "." + kit + "." + pad; }
    float vol(int kit, int pad) { return get(k("vol", kit, pad), Kits.isPhoto(kit) ? PhotoKit.pads(kit).get(pad).vol : 1f); }
    float pan(int kit, int pad) {
        return get(k("pan", kit, pad), Kits.isPhoto(kit) ? PhotoKit.defaultPan(PhotoKit.pads(kit).get(pad)) : defaultPan(pad));
    }
    float tune(int kit, int pad) { return get(k("tune", kit, pad), 0f); }
    float decay(int kit, int pad) { return get(k("dec", kit, pad), 1f); }

    void applyPads(int kit) {
        Kits.Kit kk = Kits.ALL[kit];
        if (Kits.isPhoto(kit)) {  // cada foto manda no seu próprio slot
            java.util.List<PhotoKit.Pad> list = PhotoKit.pads(kit);
            for (int pad = 0; pad < list.size(); pad++)
                Engine.setPad(list.get(pad).slot, vol(kit, pad), pan(kit, pad), tune(kit, pad), decay(kit, pad));
        } else {
            for (int pad = 0; pad < Pads.COUNT; pad++)
                for (int slot : Pads.PAD_SLOTS[pad])
                    Engine.setPad(slot, vol(kit, pad), pan(kit, pad), kk.tune(pad) + tune(kit, pad),
                            kk.decay(pad) * decay(kit, pad));
        }
        Engine.setTone(get("master", .8f), kk.bass + get("bass." + kit, 0f), kk.treble + get("treble." + kit, 0f),
                Math.max(0, Math.min(1, kk.drive + get("drive." + kit, 0f))));
    }

    /** Volta o kit à mistura original (não mexe nos samples importados). */
    void resetKit(int kit) {
        int count = Kits.isPhoto(kit) ? PhotoKit.pads(kit).size() : Pads.COUNT;
        for (int pad = 0; pad < count; pad++)
            for (String n : new String[]{"vol", "pan", "tune", "dec", "src"}) remove(n + "." + kit + "." + pad);
        for (String n : new String[]{"bass", "treble", "drive"}) remove(n + "." + kit);
    }

    static float defaultPan(int pad) {
        float[] pan = {0, -.05f, -.2f, .15f, .4f, -.4f, -.4f, -.4f, -.5f, .5f, .45f, .45f};
        return pan[pad];
    }
}
