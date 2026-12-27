package com.prodrums.mobile;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.*;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Peças da bateria: imagens 3D prontas (assets/art/<kit>/<peça>.webp, geradas por tools/render_kits.py)
 * redimensionadas uma única vez. Tocar não redesenha nada.
 */
final class PadArt {
    /** Folga ao redor da peça, em múltiplos do raio (igual a tools/skin_kits.py). */
    static final float MARGIN = 1.8f;

    private static AssetManager assets;
    private static final Map<String, Bitmap> sources = new LinkedHashMap<String, Bitmap>(16, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Bitmap> e) { return size() > 12; }
    };

    private static Context appContext;

    static void init(Context c) { appContext = c.getApplicationContext(); assets = appContext.getAssets(); }

    static boolean isCymbal(int pad) { return pad >= Pads.HH_OPEN; }

    /**
     * Onde fica a pele ou o prato dentro da peça: {deslocamento vertical, raio x, raio y}, em raios.
     * A zona de toque usa esta geometria.
     */
    static float[] head(int pad) {
        if (pad == Pads.KICK) return new float[]{0, .97f, .97f};
        if (isCymbal(pad)) return new float[]{0, 1, 1};
        return new float[]{-.12f, .95f, .83f};
    }

    private static String piece(int pad) {
        switch (pad) {
            case Pads.KICK: return "kick";
            case Pads.SNARE: return "snare";
            case Pads.TOM1: case Pads.TOM2: return "tom";
            case Pads.FLOOR: return "floor";
            case Pads.HH_OPEN: case Pads.HH_CLOSED: return "hat";
            case Pads.CRASH1: return "crash";
            case Pads.CRASH2: return "crash2";
            case Pads.BELL: return "bell";
            case Pads.HH_PEDAL: return "pedal";
            default: return "ride";
        }
    }

    private static synchronized Bitmap source(Look look, String piece) {
        String key = look.id + "/" + piece;
        Bitmap b = sources.get(key);
        if (b == null) {
            try (InputStream in = assets.open("art/" + key + ".webp")) {
                b = BitmapFactory.decodeStream(in);
            } catch (IOException e) {
                b = null;
            }
            if (b == null) b = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888);
            sources.put(key, b);
        }
        return b;
    }

    /** Peça auxiliar de arte (por exemplo cada pedal do bumbo), no mesmo quadro de uma peça normal. */
    static Bitmap extra(String piece, Look look, float r) {
        int size = Math.max(2, (int) Math.ceil(2 * r * MARGIN));
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        new Canvas(bmp).drawBitmap(source(look, piece), null, new Rect(0, 0, size, size),
                new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
        return bmp;
    }

    /** Miniatura de um kit para a lista (um tambor do próprio kit). */
    static Bitmap thumb(Look look, int px) {
        if (look.photo) {
            Bitmap t = PhotoKit.decode(appContext, "photokits/" + look.id + "/thumb.webp");
            if (t != null) {  // recorta o miolo quadrado do kit montado
                int side = Math.min(t.getWidth(), t.getHeight());
                return Bitmap.createScaledBitmap(Bitmap.createBitmap(t, (t.getWidth() - side) / 2, 0, side, side), px, px, true);
            }
        }
        return Bitmap.createScaledBitmap(source(look, "tom"), px, px, true);
    }

    static Bitmap pad(int pad, Look look, float r, boolean showName) {
        int size = Math.max(2, (int) Math.ceil(2 * r * MARGIN));
        Bitmap src = source(look, piece(pad));
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        c.drawBitmap(src, null, new Rect(0, 0, size, size), p);
        if (showName) {
            float x = size / 2f, y = size / 2f;
            float ly = pad == Pads.KICK ? .20f : pad == Pads.HH_OPEN ? -.52f : isCymbal(pad) ? .58f : .22f;
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextSize(Math.max(16, r * .11f));
            float w = p.measureText(Pads.NAMES[pad]) / 2 + p.getTextSize() * .6f, h = p.getTextSize() * .72f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x99000000);
            c.drawRoundRect(new RectF(x - w, y + r * ly - h, x + w, y + r * ly + h), h, h, p);
            p.setColor(0xFFFFFFFF);
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText(Pads.NAMES[pad], x, y + r * ly + p.getTextSize() * .35f, p);
        }
        return bmp;
    }

    // ---------------------------------------------------------------- cenário
    private static void tube(Canvas c, Paint p, float x1, float y1, float x2, float y2, float w) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(w);
        p.setColor(0xFF0B0C0F);
        c.drawLine(x1, y1, x2, y2, p);
        p.setStrokeWidth(w * .62f);
        p.setColor(0xFF6E7480);
        c.drawLine(x1, y1, x2, y2, p);
        p.setStrokeWidth(w * .2f);
        p.setColor(0xFFE8ECF2);
        c.drawLine(x1 - w * .12f, y1, x2 - w * .12f, y2, p);
    }

    private static void stands(Canvas c, Paint p, float[][] pos, int w, int h, boolean extras) {
        float[] kick = pos[Pads.KICK];
        for (int pad = 0; pad < pos.length; pad++) {
            if (!extras && pad == Pads.HH_PEDAL) continue;
            float x = pos[pad][0], y = pos[pad][1], r = pos[pad][2];
            if (pad == Pads.BELL) {  // o splash vai preso por um braço na haste do crash 1
                float[] cr = pos[Pads.CRASH1];
                float cside = cr[0] < w / 2f ? -1 : 1, px = cr[0] + cside * cr[2] * .10f, py = cr[1] + cr[2] * .75f;
                tube(c, p, px, py, x, y + r * .25f, r * .05f);
                tube(c, p, px - cside * cr[2] * .10f, py - cr[2] * .10f, px + cside * cr[2] * .10f, py + cr[2] * .10f, cr[2] * .07f);  // braçadeira
            } else if (isCymbal(pad)) {
                float side = x < w / 2f ? -1 : 1, foot = Math.min(h - r * .06f, y + r * 1.75f);
                tube(c, p, x, y, x + side * r * .10f, foot - r * .22f, r * .055f);
                for (int leg = -1; leg <= 1; leg += 2)
                    tube(c, p, x + side * r * .10f, foot - r * .30f, x + side * r * .10f + leg * r * .42f, foot,
                            r * .038f);
            } else if (pad == Pads.FLOOR) {
                for (int leg = -1; leg <= 1; leg += 2)
                    tube(c, p, x + leg * r * .93f, y, x + leg * r * 1.04f, Math.min(h - 4, y + r * 1.12f), r * .05f);
            } else if (pad == Pads.TOM1 || pad == Pads.TOM2) {
                tube(c, p, x, y + r * .4f, kick[0] + (x - kick[0]) * .25f, kick[1] - kick[2] * .5f, r * .10f);
            } else if (pad == Pads.SNARE) {
                for (int leg = -1; leg <= 1; leg += 2)
                    tube(c, p, x, y + r * .7f, x + leg * r * .8f, Math.min(h - 4, y + r * 1.4f), r * .045f);
            }
        }
    }

    private static int tint(int accent, float t) {
        return Color.rgb((int) (Color.red(accent) * t), (int) (Color.green(accent) * t), (int) (Color.blue(accent) * t));
    }

    /** Palco escuro: holofotes na cor do kit, névoa, reflexo no piso e vinheta. */
    static Bitmap background(Look look, int w, int h, float[][] pos, boolean extras) {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setDither(true);
        c.drawColor(0xFF030305);
        int a = look.accent;
        // Feixes dos holofotes, vindos do alto.
        for (int i = 0; i < 3; i++) {
            float cx = w * (.2f + .3f * i), spread = w * .16f;
            Path beam = new Path();
            beam.moveTo(cx - w * .015f, 0);
            beam.lineTo(cx + w * .015f, 0);
            beam.lineTo(cx + spread, h);
            beam.lineTo(cx - spread, h);
            beam.close();
            p.setShader(new LinearGradient(0, 0, 0, h, (a & 0x00FFFFFF) | 0x30000000, 0x00000000,
                    Shader.TileMode.CLAMP));
            c.drawPath(beam, p);
        }
        // Brilho central atrás da bateria e reflexo no piso.
        p.setShader(new RadialGradient(w / 2f, h * .55f, w * .6f, new int[]{(a & 0x00FFFFFF) | 0x46000000,
                (a & 0x00FFFFFF) | 0x14000000, 0x00000000}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(new RadialGradient(w / 2f, h * 1.02f, w * .5f, new int[]{(a & 0x00FFFFFF) | 0x55000000,
                0x00000000}, null, Shader.TileMode.CLAMP));
        c.save();
        c.scale(1, .32f, w / 2f, h * 1.02f);
        c.drawCircle(w / 2f, h * 1.02f, w * .5f, p);
        c.restore();
        p.setShader(null);
        stands(c, p, pos, w, h, extras);
        // Vinheta.
        p.setShader(new RadialGradient(w / 2f, h / 2f, Math.max(w, h) * .75f, new int[]{0x00000000, 0x00000000,
                0xCC000000}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        return bmp;
    }
}
