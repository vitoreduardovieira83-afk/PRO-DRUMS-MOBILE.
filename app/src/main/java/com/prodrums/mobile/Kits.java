package com.prodrums.mobile;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

/** Os 25 kits: gravações reais combinadas por peça, com afinação, sustentação e timbre próprios. */
final class Kits {
    static final String[] SOURCES = {"studio", "rock", "modern", "jazz"};
    static final String[] SOURCE_NAMES = {"Estúdio", "Vintage Rock", "Moderna", "Jazz"};

    static final class Kit {
        final String name, source, snareBank, kickSrc, tomSrc, hatSrc, cymSrc;
        final float kickTune, snareTune, tomTune, cymbalTune, decay, bass, treble, drive;
        Kit(String name, String source, String snareBank, String kickSrc, String tomSrc, String hatSrc,
            String cymSrc, float kick, float snare, float tom, float cym, float decay, float bass,
            float treble, float drive) {
            this.name = name; this.source = source; this.snareBank = snareBank; this.kickSrc = kickSrc;
            this.tomSrc = tomSrc; this.hatSrc = hatSrc; this.cymSrc = cymSrc;
            kickTune = kick; snareTune = snare; tomTune = tom; cymbalTune = cym; this.decay = decay;
            this.bass = bass; this.treble = treble; this.drive = drive;
        }
        float tune(int pad) {
            if (pad == Pads.KICK) return kickTune;
            if (pad == Pads.SNARE) return snareTune;
            if (pad >= Pads.TOM1 && pad <= Pads.FLOOR) return tomTune;
            return cymbalTune;
        }
        float decay(int pad) { return pad <= Pads.FLOOR ? decay : 1f; }
        /** Pasta de samples que esta peça usa neste kit (sem o banco de caixa). */
        String sourceOf(int pad) {
            String s = null;
            if (pad == Pads.KICK) s = kickSrc;
            else if (pad >= Pads.TOM1 && pad <= Pads.FLOOR) s = tomSrc;
            else if (pad == Pads.HH_OPEN || pad == Pads.HH_CLOSED || pad == Pads.HH_PEDAL) s = hatSrc;
            else if (pad >= Pads.CRASH1) s = cymSrc;
            return s != null ? s : source;
        }
        /** Resumo de tudo que define o som: dois kits nunca podem ter o mesmo. */
        String signature() {
            return Arrays.asList(source, snareBank, kickSrc, tomSrc, hatSrc, cymSrc, kickTune, snareTune, tomTune,
                    cymbalTune, decay, bass, treble, drive).toString();
        }
    }

    private static Kit k(String name, String base, String bank, String kick, String tom, String hat, String cym,
                         float kt, float st, float tt, float ct, float decay, float bass, float treble, float drive) {
        return new Kit(name, base, bank, kick, tom, hat, cym, kt, st, tt, ct, decay, bass, treble, drive);
    }

    static final Kit[] ALL = {
        k("Acoustic Studio", "studio", null, null, null, null, null, 0, 0, 0, 0, 1f, 0, 0, 0),
        k("Gospel Drums", "modern", null, null, null, null, null, 0, 2f, 1f, .5f, .9f, 3, 3, .05f),
        k("Rock", "rock", null, null, null, null, null, 0, -1f, -1f, 0, 1f, 2, 1, .12f),
        k("Metal", "modern", null, null, null, null, null, 1f, 1f, -2f, 0, .6f, 4, 5, .25f),
        k("Jazz", "jazz", null, null, null, null, null, 0, 0, 0, 0, 1f, 0, -1, 0),
        k("Funk", "studio", null, null, null, null, null, 2f, 3f, 2f, 1f, .5f, 1, 2, .08f),
        k("Electronic", "modern", null, null, null, null, null, -3f, -2f, -4f, 0, .35f, 5, 2, .5f),
        k("Vintage", "rock", null, null, null, null, null, -1f, -2f, -2f, -1f, .7f, 1, -5, .18f),
        k("Reggaeton", "modern", "sn10", "studio", null, null, "studio", -2f, 3f, 1f, 2f, .45f, 5, 3, .2f),
        k("Trap", "studio", "sn12", "rock", "modern", "modern", "modern", -5f, 2f, -3f, 3f, .4f, 6, 4, .45f),
        k("Boom Bap", "rock", "sn14d", "jazz", null, "jazz", "jazz", -1f, -1f, -1f, -1f, .6f, 3, -3, .3f),
        k("Lo-Fi", "jazz", "sn13", "studio", null, null, null, -2f, -2f, -2f, -2f, .55f, 2, -8, .35f),
        k("Neo Soul", "studio", "sn14p", "jazz", "jazz", null, "jazz", -1f, -1f, -1f, 0, .75f, 3, -2, .1f),
        k("Pop", "modern", "sn12", null, null, "studio", "studio", 0, 1f, 0, 1f, .8f, 1, 4, 0),
        k("Punk", "rock", "sn14p", "modern", "modern", null, "modern", 1f, 2f, 0, 1f, .7f, 1, 3, .3f),
        k("Indie", "studio", "sn22", "jazz", "rock", "rock", "rock", -2f, -3f, -1f, -1f, .65f, 2, -1, .2f),
        k("Blues", "jazz", "sn16", "rock", "rock", null, null, -3f, -2f, -3f, 0, .9f, 3, -2, .15f),
        k("Country", "studio", "sn13", "rock", null, "jazz", "studio", 0, 1f, 1f, 0, .85f, 2, 2, .05f),
        k("Afrobeat", "jazz", "sn10", "modern", "studio", "modern", "jazz", 1f, 2f, 3f, 1f, .5f, 2, 1, .1f),
        k("Samba", "modern", "sn14d", "studio", "studio", "studio", "modern", 2f, 3f, 4f, 2f, .45f, 0, 3, .05f),
        k("Fusion", "modern", "sn14p", "studio", "studio", null, "studio", 0, 0, 2f, 0, 1f, 1, 2, .05f),
        k("Progressive", "rock", "sn22", "modern", "jazz", "modern", "studio", -1f, -2f, -3f, 1f, 1f, 4, 1, .2f),
        k("Hard Rock", "rock", "sn16", null, null, null, "rock", -2f, -3f, -3f, -1f, .95f, 4, 2, .3f),
        k("Brush Jazz", "jazz", "snbrush", "jazz", null, null, null, -1f, 0, 0, -1f, .8f, 0, -3, 0),
        k("Cinema", "modern", "sn22", "rock", "rock", null, "jazz", -4f, -4f, -5f, -2f, 1f, 6, 0, .15f),
        k("Worship", "studio", "sn14p", "rock", "studio", "jazz", "studio", -1f, -1f, 0, -1f, 1f, 3, -1, 0),
        k("Piseiro", "modern", "sn10", "rock", "studio", "modern", "studio", 1f, 3f, 2f, 2f, .4f, 3, 4, .1f),
        k("Forró Vumbora", "photo", null, null, null, null, null, 0, 0, 0, 0, 1f, 0, 0, 0),
    };

    /** O Piseiro mostra duas peças extras na tela: sino e pedal de chimbal. */
    static boolean hasExtras(int kit) { return Look.ALL[kit].id.equals("piseiro"); }

    /** Kit de fotos reais: peças, imagens e sons vêm de assets/photokits. */
    static boolean isPhoto(int kit) { return Look.ALL[kit].photo; }

    static String padName(int kit, int pad) {
        if (isPhoto(kit)) {
            java.util.List<PhotoKit.Pad> l = PhotoKit.pads(kit);
            return pad < l.size() ? l.get(pad).name : "Peça " + (pad + 1);
        }
        if (hasExtras(kit)) {
            if (pad == Pads.HH_PEDAL) return "Pedal HH";
        }
        return Pads.NAMES[pad];
    }

    /** Pasta de assets de uma peça de um slot. */
    private static String dirFor(Context ctx, int kit, int slot, Config cfg) throws IOException {
        int pad = Pads.padOfSlot(slot);
        int src = cfg.source(kit, pad);
        Kit k = ALL[kit];
        if (src >= 0) return "kits/" + SOURCES[src];
        if (k.snareBank != null && (slot == Pads.S_SNARE || slot == Pads.S_SIDE)) {
            String[] own = ctx.getAssets().list("kits/" + k.snareBank);
            String prefix = Pads.SLOTS[slot] + "-";
            if (own != null) for (String f : own) if (f.startsWith(prefix)) return "kits/" + k.snareBank;
        }
        return "kits/" + k.sourceOf(pad);
    }

    /** Carrega o kit na memória. Chamar sempre do mesmo thread de fundo. */
    static void load(Context ctx, int kit, Config cfg) throws IOException {
        if (isPhoto(kit)) { loadPhoto(ctx, kit, cfg); return; }
        Engine.beginBank();
        for (int slot = 0; slot < Pads.SLOTS.length; slot++) {
            File[] own = customDir(ctx, kit, slot).listFiles();
            if (own != null && own.length > 0) {  // samples do usuário: um arquivo por camada
                Arrays.sort(own);
                for (int i = 0; i < own.length; i++)
                    try (InputStream in = new java.io.FileInputStream(own[i])) {
                        Engine.addSample(slot, i, Fx.apply(cfg, Wav.read(in)), 48000);
                    }
                continue;
            }
            String dir = dirFor(ctx, kit, slot, cfg);
            String prefix = Pads.SLOTS[slot] + "-";
            String[] files = ctx.getAssets().list(dir);
            if (files == null || files.length == 0)
                throw new IOException("Samples ausentes: execute tools/build_kits.py antes de compilar");
            Arrays.sort(files);
            for (String f : files) {
                if (!f.startsWith(prefix)) continue;
                int layer = Integer.parseInt(f.substring(prefix.length(), f.indexOf('-', prefix.length())));
                try (InputStream in = ctx.getAssets().open(dir + "/" + f)) {
                    Engine.addSample(slot, layer, Fx.apply(cfg, Wav.read(in)), 48000);
                }
            }
        }
        Engine.commitBank();
    }

    /** Um som por peça: o arquivo de cada foto toca no slot do motor que o layout indica. */
    private static void loadPhoto(Context ctx, int kit, Config cfg) throws IOException {
        Engine.beginBank();
        String id = PhotoKit.id(kit);
        for (PhotoKit.Pad p : PhotoKit.pads(ctx, id)) {
            File[] own = customDir(ctx, kit, p.slot).listFiles();
            if (own != null && own.length > 0) {  // sample do usuário no lugar do original
                Arrays.sort(own);
                for (int i = 0; i < own.length; i++)
                    try (InputStream in = new java.io.FileInputStream(own[i])) {
                        Engine.addSample(p.slot, i, Fx.apply(cfg, Wav.read(in)), 48000);
                    }
                continue;
            }
            try (InputStream in = ctx.getAssets().open("photokits/" + id + "/" + p.file + ".wav")) {
                Engine.addSample(p.slot, 0, Fx.apply(cfg, Wav.read(in)), 48000);
            }
        }
        Engine.commitBank();
    }

    static File customDir(Context ctx, int kit, int slot) {
        return new File(ctx.getFilesDir(), "custom/" + kit + "/" + Pads.SLOTS[slot]);
    }
}
