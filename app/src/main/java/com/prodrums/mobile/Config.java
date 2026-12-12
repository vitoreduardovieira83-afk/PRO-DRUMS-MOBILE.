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

    void applyPads(int kit) {
        Kits.Kit k = Kits.ALL[kit];
        for (int pad = 0; pad < Pads.COUNT; pad++)
            for (int slot : Pads.PAD_SLOTS[pad])
                Engine.setPad(slot, get("vol." + pad, 1f), get("pan." + pad, defaultPan(pad)),
                        k.tune(pad) + get("tune." + pad, 0f), k.decay(pad) * get("dec." + pad, 1f));
        Engine.setTone(get("master", .8f), k.bass, k.treble, k.drive);
    }

    static float defaultPan(int pad) {
        float[] pan = {0, -.05f, -.2f, .15f, .4f, -.4f, -.4f, -.4f, -.5f, .5f, .45f, .45f};
        return pan[pad];
    }
}
