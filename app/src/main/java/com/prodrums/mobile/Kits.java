package com.prodrums.mobile;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

/** Os 8 kits: fonte gravada + afinação, sustentação e timbre próprios. */
final class Kits {
    static final String[] SOURCES = {"studio", "rock", "modern", "jazz"};
    static final String[] SOURCE_NAMES = {"Estúdio", "Vintage Rock", "Moderna", "Jazz"};

    static final class Kit {
        final String name, source;
        final float kickTune, snareTune, tomTune, cymbalTune, decay, bass, treble, drive;
        Kit(String name, String source, float kick, float snare, float tom, float cym,
            float decay, float bass, float treble, float drive) {
            this.name = name; this.source = source; kickTune = kick; snareTune = snare;
            tomTune = tom; cymbalTune = cym; this.decay = decay;
            this.bass = bass; this.treble = treble; this.drive = drive;
        }
        float tune(int pad) {
            if (pad == Pads.KICK) return kickTune;
            if (pad == Pads.SNARE) return snareTune;
            if (pad >= Pads.TOM1 && pad <= Pads.FLOOR) return tomTune;
            return cymbalTune;
        }
        float decay(int pad) { return pad <= Pads.FLOOR ? decay : 1f; }
    }

    static final Kit[] ALL = {
        new Kit("Acoustic Studio", "studio", 0, 0, 0, 0, 1f, 0, 0, 0),
        new Kit("Gospel Drums", "modern", 0, 2f, 1f, .5f, .9f, 3, 3, .05f),
        new Kit("Rock", "rock", 0, -1f, -1f, 0, 1f, 2, 1, .12f),
        new Kit("Metal", "modern", 1f, 1f, -2f, 0, .6f, 4, 5, .25f),
        new Kit("Jazz", "jazz", 0, 0, 0, 0, 1f, 0, -1, 0),
        new Kit("Funk", "studio", 2f, 3f, 2f, 1f, .5f, 1, 2, .08f),
        new Kit("Electronic", "modern", -3f, -2f, -4f, 0, .35f, 5, 2, .5f),
        new Kit("Vintage", "rock", -1f, -2f, -2f, -1f, .7f, 1, -5, .18f),
    };

    /** Carrega o kit na memória. Chamar sempre do mesmo thread de fundo. */
    static void load(Context ctx, int kit, Config cfg) throws IOException {
        Engine.beginBank();
        for (int slot = 0; slot < Pads.SLOTS.length; slot++) {
            File[] own = customDir(ctx, kit, slot).listFiles();
            if (own != null && own.length > 0) {  // samples do usuário: um arquivo por camada
                Arrays.sort(own);
                for (int i = 0; i < own.length; i++)
                    try (InputStream in = new java.io.FileInputStream(own[i])) {
                        Engine.addSample(slot, i, Wav.read(in), 48000);
                    }
                continue;
            }
            int src = cfg.source(kit, Pads.padOfSlot(slot));
            String dir = "kits/" + (src < 0 ? ALL[kit].source : SOURCES[src]);
            String prefix = Pads.SLOTS[slot] + "-";
            String[] files = ctx.getAssets().list(dir);
            if (files == null || files.length == 0)
                throw new IOException("Samples ausentes: execute tools/build_kits.py antes de compilar");
            Arrays.sort(files);
            for (String f : files) {
                if (!f.startsWith(prefix)) continue;
                int layer = Integer.parseInt(f.substring(prefix.length(), f.indexOf('-', prefix.length())));
                try (InputStream in = ctx.getAssets().open(dir + "/" + f)) {
                    Engine.addSample(slot, layer, Wav.read(in), 48000);
                }
            }
        }
        Engine.commitBank();
    }

    static File customDir(Context ctx, int kit, int slot) {
        return new File(ctx.getFilesDir(), "custom/" + kit + "/" + Pads.SLOTS[slot]);
    }
}
