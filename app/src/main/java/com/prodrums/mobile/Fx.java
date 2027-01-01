package com.prodrums.mobile;

/** Refino do som feito nos samples antes de irem para o motor (o motor de áudio não é alterado): compressor, EQ e sala. */
final class Fx {
    static final String[] KEYS = {"fx.comp", "fx.low", "fx.mid", "fx.air", "fx.room"};
    /** Presets: compressor 0..1, graves dB, presença dB, brilho dB, sala 0..1. */
    static final String[] PRESET_NAMES = {"Natural", "Punch", "Rock", "Brilhante", "Quente", "Sala"};
    static final float[][] PRESETS = {
        {0, 0, 0, 0, 0}, {.6f, 2, 1, 0, 0}, {.7f, 3, 2.5f, 1.5f, .12f}, {.3f, -1, 2, 4, .05f}, {.4f, 3, -1.5f, -3, 0}, {.2f, 0, 0, 1, .45f}};

    private static final float RATE = 48000f;

    static boolean neutral(Config cfg) {
        for (String k : KEYS) if (Math.abs(cfg.get(k, 0f)) > .01f) return false;
        return true;
    }

    /** Processa um sample estéreo intercalado. Devolve o mesmo vetor se nada estiver ligado. */
    static short[] apply(Config cfg, short[] pcm) {
        if (neutral(cfg) || pcm == null || pcm.length < 4) return pcm;
        float comp = cfg.get("fx.comp", 0f), low = cfg.get("fx.low", 0f), mid = cfg.get("fx.mid", 0f),
                air = cfg.get("fx.air", 0f), room = cfg.get("fx.room", 0f);
        int n = pcm.length / 2, tail = room > .01f ? (int) (RATE * .45f) : 0, total = n + tail;
        float[][] ch = new float[2][total];
        float peak = 1;
        for (int i = 0; i < n; i++) {
            ch[0][i] = pcm[2 * i] / 32768f;
            ch[1][i] = pcm[2 * i + 1] / 32768f;
            peak = Math.max(peak, Math.max(Math.abs(pcm[2 * i]), Math.abs(pcm[2 * i + 1])));
        }
        peak /= 32768f;
        for (int c = 0; c < 2; c++) {
            float[] x = ch[c];
            if (Math.abs(low) > .01f) biquad(x, 0, 110, low, .8f);
            if (Math.abs(mid) > .01f) biquad(x, 1, 3500, mid, .9f);
            if (Math.abs(air) > .01f) biquad(x, 2, 9000, air, .8f);
        }
        if (comp > .01f) compress(ch, n, comp);
        if (room > .01f) reverb(ch, n, room);
        // Volta ao mesmo pico de antes: o compressor e a sala mudam o corpo do som, não o volume geral.
        float out = 0;
        for (int c = 0; c < 2; c++) for (float v : ch[c]) out = Math.max(out, Math.abs(v));
        float g = out > 1e-6f ? peak / out : 1;
        short[] res = new short[total * 2];
        for (int i = 0; i < total; i++) {
            res[2 * i] = clip(ch[0][i] * g);
            res[2 * i + 1] = clip(ch[1][i] * g);
        }
        return res;
    }

    private static short clip(float v) { return (short) Math.max(-32768, Math.min(32767, Math.round(v * 32767f))); }

    /** Filtro RBJ: tipo 0 = shelf de graves, 1 = faixa de presença, 2 = shelf de agudos. */
    private static void biquad(float[] x, int type, float f0, float gainDb, float q) {
        double A = Math.pow(10, gainDb / 40), w = 2 * Math.PI * f0 / RATE, cs = Math.cos(w), sn = Math.sin(w);
        double alpha = sn / (2 * q), b0, b1, b2, a0, a1, a2, sq = 2 * Math.sqrt(A) * alpha;
        if (type == 0) {
            b0 = A * ((A + 1) - (A - 1) * cs + sq); b1 = 2 * A * ((A - 1) - (A + 1) * cs); b2 = A * ((A + 1) - (A - 1) * cs - sq);
            a0 = (A + 1) + (A - 1) * cs + sq; a1 = -2 * ((A - 1) + (A + 1) * cs); a2 = (A + 1) + (A - 1) * cs - sq;
        } else if (type == 2) {
            b0 = A * ((A + 1) + (A - 1) * cs + sq); b1 = -2 * A * ((A - 1) + (A + 1) * cs); b2 = A * ((A + 1) + (A - 1) * cs - sq);
            a0 = (A + 1) - (A - 1) * cs + sq; a1 = 2 * ((A - 1) - (A + 1) * cs); a2 = (A + 1) - (A - 1) * cs - sq;
        } else {
            b0 = 1 + alpha * A; b1 = -2 * cs; b2 = 1 - alpha * A;
            a0 = 1 + alpha / A; a1 = -2 * cs; a2 = 1 - alpha / A;
        }
        b0 /= a0; b1 /= a0; b2 /= a0; a1 /= a0; a2 /= a0;
        double x1 = 0, x2 = 0, y1 = 0, y2 = 0;
        for (int i = 0; i < x.length; i++) {
            double in = x[i], y = b0 * in + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1; x1 = in; y2 = y1; y1 = y;
            x[i] = (float) y;
        }
    }

    /** Compressor estéreo com detector ligado: abaixa os picos e deixa o corpo do som mais cheio. */
    private static void compress(float[][] ch, int n, float amount) {
        float thr = (float) Math.pow(10, (-10 - 14 * amount) / 20), ratio = 1 + 5 * amount;
        float att = (float) Math.exp(-1 / (.004f * RATE)), rel = (float) Math.exp(-1 / (.09f * RATE)), env = 0;
        for (int i = 0; i < n; i++) {
            float lvl = Math.max(Math.abs(ch[0][i]), Math.abs(ch[1][i]));
            env = lvl > env ? att * env + (1 - att) * lvl : rel * env + (1 - rel) * lvl;
            float gain = 1;
            if (env > thr) gain = (float) Math.pow(env / thr, 1 / ratio - 1);
            ch[0][i] *= gain; ch[1][i] *= gain;
        }
    }

    /** Sala curta (Schroeder): quatro pentes e dois passa-tudo, com leve diferença entre os lados. */
    private static void reverb(float[][] ch, int n, float mix) {
        int[][] comb = {{1116, 1188, 1277, 1356}, {1139, 1211, 1300, 1379}};
        for (int c = 0; c < 2; c++) {
            float[] dry = ch[c], wet = new float[dry.length];
            for (int d : comb[c]) {
                float[] buf = new float[d];
                int p = 0;
                float lp = 0;
                for (int i = 0; i < dry.length; i++) {
                    float y = buf[p];
                    lp = y * .6f + lp * .4f;
                    buf[p] = (i < n ? dry[i] : 0) + lp * .78f;
                    if (++p == d) p = 0;
                    wet[i] += y * .25f;
                }
            }
            for (int d : new int[]{225, 556}) {
                float[] buf = new float[d];
                int p = 0;
                for (int i = 0; i < wet.length; i++) {
                    float b = buf[p], in = wet[i];
                    buf[p] = in + b * .5f;
                    wet[i] = b - in * .5f;
                    if (++p == d) p = 0;
                }
            }
            float m = mix * .9f;
            for (int i = 0; i < dry.length; i++) {
                float fade = i < n ? 1 : Math.max(0, 1 - (i - n) / (float) (dry.length - n));
                dry[i] = dry[i] * (1 - m * .3f) + wet[i] * m * fade;
            }
        }
    }
}
