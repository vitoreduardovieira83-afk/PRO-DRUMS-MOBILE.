package com.prodrums.mobile;

import android.graphics.*;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/** Desenha a bateria em bitmaps uma única vez, com textura ponto a ponto; tocar não custa redesenho. */
final class PadArt {
    /** Folga ao redor da peça para a sombra, em múltiplos do raio. */
    static final float MARGIN = 1.16f;
    /** Perspectiva dos pratos (altura/largura). */
    private static final float TILT = .90f;

    static boolean isCymbal(int pad) { return pad >= Pads.HH_OPEN && pad != Pads.HH_PEDAL && pad != Pads.BELL; }

    /**
     * Onde fica a pele ou o prato dentro da peça: {deslocamento vertical, raio x, raio y}, em raios.
     * O desenho e a zona de toque usam a mesma geometria.
     */
    static float[] head(int pad) {
        if (pad == Pads.KICK) return new float[]{0, .97f, .97f};
        if (isCymbal(pad)) return new float[]{0, 1, 1};
        return new float[]{-.12f, .95f, .83f};
    }

    // ---------------------------------------------------------------- utilidades
    private static Paint paint() {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setFilterBitmap(true);
        return p;
    }

    private static int mix(int a, int b, float t) {
        return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    private static int lighten(int c, float t) { return mix(c, 0xFFFFFFFF, t); }
    private static int darken(int c, float t) { return mix(c, 0xFF000000, t); }
    private static int alpha(int color, int a) { return (color & 0x00FFFFFF) | (a << 24); }

    private static RectF oval(float x, float y, float rx, float ry) {
        return new RectF(x - rx, y - ry, x + rx, y + ry);
    }

    private static void solid(Canvas c, Paint p, RectF where, int color) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawOval(where, p);
    }

    private static void disc(Canvas c, Paint p, float x, float y, float r, int color) {
        solid(c, p, oval(x, y, r, r), color);
    }

    private static void fill(Canvas c, Paint p, RectF where, Shader s) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        p.setShader(s);
        c.drawOval(where, p);
        p.setShader(null);
    }

    private static void fill(Canvas c, Paint p, Path path, Shader s) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        p.setShader(s);
        c.drawPath(path, p);
        p.setShader(null);
    }

    private static void box(Canvas c, Paint p, RectF where, float round, Shader s, int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(s == null ? color : 0xFF000000);
        p.setShader(s);
        c.drawRoundRect(where, round, round, p);
        p.setShader(null);
    }

    private static void rim(Canvas c, Paint p, RectF where, float width, int color) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setColor(color);
        c.drawOval(where, p);
    }

    private static void line(Canvas c, Paint p, float x1, float y1, float x2, float y2, float width, int color) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(width);
        p.setColor(color);
        c.drawLine(x1, y1, x2, y2, p);
    }

    /** Tubo cromado: contorno escuro, corpo prateado e um filete de reflexo. */
    private static void tube(Canvas c, Paint p, float x1, float y1, float x2, float y2, float w) {
        line(c, p, x1, y1, x2, y2, w, 0xFF1E2126);
        line(c, p, x1, y1, x2, y2, w * .68f, 0xFF868C97);
        line(c, p, x1 - w * .12f, y1, x2 - w * .12f, y2, w * .22f, 0xFFF4F6F9);
    }

    /** Metal polido na cor pedida, com faixas fortes de reflexo. */
    private static Shader metal(int tone, float x1, float y1, float x2, float y2) {
        return new LinearGradient(x1, y1, x2, y2, new int[]{darken(tone, .55f), lighten(tone, .85f),
                darken(tone, .25f), darken(tone, .70f), lighten(tone, .60f), darken(tone, .45f)},
                new float[]{0, .22f, .42f, .58f, .80f, 1}, Shader.TileMode.CLAMP);
    }

    private static void text(Canvas c, Paint p, String s, float x, float y, float size, int color, int style,
                             boolean serif) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(serif ? Typeface.create(Typeface.SERIF, style) : Typeface.create(Typeface.DEFAULT_BOLD, style));
        p.setTextSize(size);
        p.setColor(color);
        c.drawText(s, x, y, p);
    }

    // ---------------------------------------------------------------- peça
    static Bitmap pad(int pad, Look look, float r, boolean showName) {
        int size = Math.max(2, (int) Math.ceil(2 * r * MARGIN));
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = paint();
        float x = size / 2f, y = size / 2f;
        if (isCymbal(pad)) cymbal(c, p, x, y, r, pad, look);
        else if (pad == Pads.KICK) kick(c, p, x, y, r, look);
        else drum(c, p, x, y, r, pad, look);
        if (showName) {
            float ly = pad == Pads.KICK ? .20f : pad == Pads.HH_OPEN ? -.52f : isCymbal(pad) ? .58f : .22f;
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextSize(Math.max(16, r * .11f));
            float w = p.measureText(Pads.NAMES[pad]) / 2 + p.getTextSize() * .6f, h = p.getTextSize() * .72f;
            box(c, p, new RectF(x - w, y + r * ly - h, x + w, y + r * ly + h), h, null, 0x99000000);
            text(c, p, Pads.NAMES[pad], x, y + r * ly + p.getTextSize() * .35f, p.getTextSize(), 0xFFFFFFFF,
                    Typeface.BOLD, false);
        }
        return bmp;
    }

    // ---------------------------------------------------------------- casco
    /** Acabamento e verniz dentro da área já recortada do casco. */
    private static void finish(Canvas c, Paint p, Random rnd, Look look, Path shell, float left, float top,
                               float right, float bottom) {
        float w = right - left, h = bottom - top, unit = w / 200f;
        if (look.finish == Look.FADE) {
            fill(c, p, shell, new LinearGradient(0, top, 0, bottom, new int[]{darken(look.shellDark, .2f),
                    look.shellDark, look.shellLight}, new float[]{0, .35f, 1}, Shader.TileMode.CLAMP));
        } else {
            fill(c, p, shell, new LinearGradient(0, top, 0, bottom, new int[]{look.shellDark, look.shellLight,
                    look.shellLight}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
        }
        c.save();
        c.clipPath(shell);
        if (look.finish == Look.LACQUER || look.finish == Look.FADE)
            for (int i = 0; i < 200; i++) {
                float gx = left + rnd.nextFloat() * w, gy = top + rnd.nextFloat() * h;
                line(c, p, gx, gy, gx + (rnd.nextFloat() - .5f) * unit * 4, gy + h * (.2f + rnd.nextFloat() * .5f),
                        Math.max(1, unit * (.2f + rnd.nextFloat())),
                        rnd.nextInt(3) > 0 ? alpha(0xFF100500, 24 + rnd.nextInt(50))
                                : alpha(0xFFFFE3B8, 10 + rnd.nextInt(30)));
            }
        if (look.finish == Look.SPARKLE)
            for (int i = 0; i < 1800; i++)
                disc(c, p, left + rnd.nextFloat() * w, top + rnd.nextFloat() * h, unit * (.35f + rnd.nextFloat() * .6f),
                        alpha(rnd.nextInt(5) == 0 ? 0xFFFFFFFF : lighten(look.shellLight, rnd.nextFloat() * .7f),
                                70 + rnd.nextInt(170)));
        if (look.finish == Look.PEARL)
            for (int i = 0; i < 420; i++)
                disc(c, p, left + rnd.nextFloat() * w, top + rnd.nextFloat() * h, unit * (1.2f + rnd.nextFloat() * 4),
                        alpha(rnd.nextBoolean() ? 0xFFFFFFFF : 0xFF5E5038, 30 + rnd.nextInt(70)));
        // Cilindro: bordas escuras e faixas de reflexo de estúdio.
        fill(c, p, shell, new LinearGradient(left, 0, right, 0, new int[]{0xE0000000, 0x30000000, 0x00000000,
                0x8CFFFFFF, 0x10FFFFFF, 0x00000000, 0x50FFFFFF, 0x20000000, 0xE8000000},
                new float[]{0, .10f, .20f, .26f, .31f, .60f, .70f, .84f, 1}, Shader.TileMode.CLAMP));
        c.restore();
    }

    /** Canoa de metal fundido com parafuso de afinação. */
    private static void lug(Canvas c, Paint p, Look look, float x, float top, float bottom, float w) {
        int tone = look.hoop;
        tube(c, p, x, top, x, top + (bottom - top) * .5f, w * .30f);
        RectF block = new RectF(x - w / 2, top + (bottom - top) * .40f, x + w / 2, top + (bottom - top) * .80f);
        box(c, p, new RectF(block.left + w * .2f, block.top + w * .2f, block.right + w * .2f,
                block.bottom + w * .2f), w * .45f, null, 0x80000000);
        box(c, p, block, w * .45f, metal(tone, block.left, block.top, block.right, block.top + w * .4f), 0);
        disc(c, p, x, block.top + w * .42f, w * .17f, darken(tone, .6f));
    }

    /** Aro fundido em perspectiva. */
    private static void hoop(Canvas c, Paint p, Look look, float x, float y, float rx, float ry, float w) {
        rim(c, p, oval(x, y, rx, ry), w * 1.3f, 0xFF131519);
        p.setStrokeWidth(w);
        p.setColor(0xFF000000);
        p.setShader(metal(look.hoop, x - rx, y - ry, x + rx, y + ry));
        c.drawOval(oval(x, y, rx, ry), p);
        p.setShader(null);
        rim(c, p, oval(x, y - w * .28f, rx, ry), w * .12f, 0xC0FFFFFF);
        rim(c, p, oval(x, y + w * .10f, rx, ry), w * .14f, 0x90000000);
    }

    // ---------------------------------------------------------------- peles
    private static void skin(Canvas c, Paint p, Random rnd, Look look, float x, float y, float rx, float ry) {
        RectF area = oval(x, y, rx, ry);
        if (look.skin == Look.CLEAR) {
            // Vê-se o interior do tambor através do filme.
            fill(c, p, area, new LinearGradient(x, y - ry, x, y + ry, new int[]{darken(look.shellDark, .3f),
                    mix(look.shellLight, 0xFF707078, .55f), mix(look.shellLight, 0xFFB8BCC4, .60f)}, new float[]{0, .55f, 1},
                    Shader.TileMode.CLAMP));
            rim(c, p, oval(x, y + ry * .16f, rx * .90f, ry * .82f), ry * .05f, 0x50FFFFFF);
            rim(c, p, oval(x, y + ry * .22f, rx * .84f, ry * .74f), ry * .02f, 0x60000000);
            fill(c, p, area, new RadialGradient(x + rx * .1f, y + ry * .3f, rx * 1.3f, new int[]{0xB4F4F6FA,
                    0x78D9DCE6, 0x58606576}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
        } else {
            int base = look.skin == Look.EBONY ? 0xFF17181C : look.skin == Look.CALF ? 0xFFE3D2A8 : 0xFFEDEEF0;
            fill(c, p, area, new RadialGradient(x - rx * .25f, y - ry * .4f, rx * 1.5f,
                    new int[]{lighten(base, look.skin == Look.EBONY ? .14f : .6f), base,
                            darken(base, look.skin == Look.EBONY ? .5f : .28f)},
                    new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
            int grains = (int) (rx * ry / 14);
            for (int i = 0; i < grains; i++) {
                double a = rnd.nextDouble() * Math.PI * 2;
                float d = (float) Math.sqrt(rnd.nextDouble()) * .97f;
                float gx = x + (float) Math.cos(a) * d * rx, gy = y + (float) Math.sin(a) * d * ry;
                line(c, p, gx, gy, gx + 1, gy, look.skin == Look.CALF ? 2.6f : 1.5f,
                        alpha(rnd.nextBoolean() ? 0xFFFFFFFF : look.skin == Look.CALF ? 0xFF8A6A38 : 0xFF555A62,
                                24 + rnd.nextInt(36)));
            }
            if (look.skin == Look.CALF)
                for (int i = 0; i < 26; i++) {
                    float gx = x + (rnd.nextFloat() - .5f) * rx * 1.3f, gy = y + (rnd.nextFloat() - .5f) * ry * 1.3f;
                    disc(c, p, gx, gy, rx * (.04f + rnd.nextFloat() * .1f), 0x0E8A5A20);
                }
            // Marca das baquetas.
            for (int i = 0; i < 110; i++) {
                float mx = x + (float) rnd.nextGaussian() * rx * .14f, my = y + (float) rnd.nextGaussian() * ry * .14f;
                line(c, p, mx, my, mx + rx * .03f, my - rx * .016f, rx * .006f,
                        look.skin == Look.EBONY ? 0x20FFFFFF : 0x1C4A4238);
            }
        }
        // Reflexo das luzes sobre o filme.
        c.save();
        Path clip = new Path();
        clip.moveTo(x - rx, y);
        clip.arcTo(area, 180, 180);
        clip.arcTo(area, 0, 180);
        clip.close();
        c.clipPath(clip);
        boolean glossy = look.skin == Look.CLEAR || look.skin == Look.EBONY;
        Path glare = new Path();
        glare.moveTo(x - rx * .62f, y - ry);
        glare.lineTo(x - rx * .12f, y - ry);
        glare.lineTo(x - rx * .72f, y + ry * .75f);
        glare.lineTo(x - rx, y + ry * .30f);
        glare.close();
        fill(c, p, glare, new LinearGradient(x - rx * .2f, y - ry, x - rx * .8f, y + ry * .6f,
                alpha(0xFFFFFFFF, glossy ? 120 : 40), 0x00FFFFFF, Shader.TileMode.CLAMP));
        fill(c, p, oval(x + rx * .38f, y - ry * .42f, rx * .30f, ry * .20f),
                new RadialGradient(x + rx * .38f, y - ry * .42f, rx * .30f, alpha(0xFFFFFFFF, glossy ? 150 : 60),
                        0x00FFFFFF, Shader.TileMode.CLAMP));
        c.restore();
        // Sombra que o aro projeta na pele.
        c.save();
        c.scale(1, ry / rx, x, y);
        fill(c, p, oval(x, y, rx, rx), new RadialGradient(x, y + rx * .04f, rx * 1.02f, new int[]{0, 0, 0x8C000000},
                new float[]{0, .85f, 1}, Shader.TileMode.CLAMP));
        c.restore();
    }

    /** Impressão na pele: marca do kit em cima e nome da pele embaixo. */
    private static void print(Canvas c, Paint p, Look look, float x, float y, float rx, float ry) {
        int ink = look.skin == Look.EBONY ? 0xD0E8E8EC : 0xD01A1B20;
        text(c, p, "V-DRUMS", x - rx * .28f, y - ry * .58f, rx * .15f, ink, Typeface.BOLD_ITALIC, true);
        text(c, p, "V·SKIN", x + rx * .04f, y + ry * .72f, rx * .14f, ink, Typeface.BOLD_ITALIC, false);
    }

    // ---------------------------------------------------------------- tambores
    private static void drum(Canvas c, Paint p, float x, float y, float r, int pad, Look look) {
        Random rnd = new Random(pad * 31L + 7);
        float[] g = head(pad);
        float cy = y + g[0] * r, rx = g[1] * r, ry = g[2] * r, depth = .27f * r;
        c.save();
        c.scale(1, .92f, x, cy + depth);
        fill(c, p, oval(x + r * .05f, cy + depth, r * 1.12f, r * 1.12f), new RadialGradient(x + r * .05f, cy + depth,
                r * 1.12f, new int[]{0xE0000000, 0xB0000000, 0}, new float[]{0, .82f, 1}, Shader.TileMode.CLAMP));
        c.restore();
        Path shell = new Path();
        shell.moveTo(x - rx, cy);
        shell.lineTo(x - rx, cy + depth);
        shell.arcTo(oval(x, cy + depth, rx, ry), 180, -180);
        shell.lineTo(x + rx, cy);
        shell.close();
        finish(c, p, rnd, look, shell, x - rx, cy, x + rx, cy + depth + ry);
        // Aro de baixo e ferragens na frente.
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(r * .065f);
        p.setColor(0xFF000000);
        p.setShader(metal(look.hoop, x - rx, cy, x + rx, cy));
        c.drawArc(oval(x, cy + depth, rx, ry), 0, 180, false, p);
        p.setShader(null);
        int[] angles = pad == Pads.SNARE || pad == Pads.FLOOR ? new int[]{18, 46, 73, 107, 134, 162}
                : new int[]{24, 60, 90, 120, 156};
        for (int a : angles) {
            float px = x + rx * (float) Math.cos(Math.toRadians(a)), py = cy + ry * (float) Math.sin(Math.toRadians(a));
            lug(c, p, look, px, py, py + depth, r * (pad == Pads.SNARE ? .085f : .075f));
        }
        solid(c, p, oval(x, cy, rx, ry), 0xFF0D0E11);
        skin(c, p, rnd, look, x, cy, rx * .91f, ry * .91f);
        print(c, p, look, x, cy, rx * .91f, ry * .91f);
        hoop(c, p, look, x, cy, rx * .945f, ry * .945f, r * .075f);
        // Garras e parafusos sobre o aro.
        for (int i = 0; i < 10; i++) {
            double a = Math.PI * 2 * i / 10 + .31;
            float px = x + rx * .95f * (float) Math.cos(a), py = cy + ry * .95f * (float) Math.sin(a);
            disc(c, p, px, py + r * .01f, r * .045f, 0x90000000);
            fill(c, p, oval(px, py, r * .042f, r * .042f),
                    metal(look.hoop, px - r * .042f, py - r * .042f, px + r * .042f, py + r * .042f));
            disc(c, p, px, py, r * .016f, 0xFF2A2D33);
            disc(c, p, px - r * .006f, py - r * .008f, r * .007f, 0xFFFFFFFF);
        }
    }

    /** Bumbo visto por quem toca: casco deitado, aro de madeira e o pedal à frente. */
    private static void kick(Canvas c, Paint p, float x, float y, float r, Look look) {
        Random rnd = new Random(99);
        fill(c, p, oval(x, y - r * .2f, r * 1.1f, r * .95f), new RadialGradient(x, y - r * .2f, r * 1.1f,
                new int[]{0xE0000000, 0xA0000000, 0}, new float[]{0, .7f, 1}, Shader.TileMode.CLAMP));
        float rx = r * .90f, far = y - r * .56f, near = y + r * .02f, ry = r * .36f;
        Path shell = new Path();
        shell.moveTo(x - rx, far);
        shell.arcTo(oval(x, far, rx, ry), 180, 180);
        shell.lineTo(x + rx, near);
        shell.arcTo(oval(x, near, rx, ry), 0, 180);
        shell.close();
        finish(c, p, rnd, look, shell, x - rx, far - ry, x + rx, near + ry);
        // Aros de madeira/metal nas duas bordas do casco.
        for (int end = 0; end < 2; end++) {
            float cy = end == 0 ? far : near;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(r * .11f);
            p.setColor(0xFF000000);
            p.setShader(new LinearGradient(x - rx, 0, x + rx, 0, new int[]{darken(look.shellDark, .5f),
                    lighten(look.shellLight, .25f), look.shellLight, darken(look.shellDark, .4f)},
                    new float[]{0, .25f, .6f, 1}, Shader.TileMode.CLAMP));
            c.drawArc(oval(x, cy, rx, ry), end == 0 ? 180 : 0, 180, false, p);
            p.setStrokeWidth(r * .016f);
            p.setColor(0xFF000000);
            p.setShader(metal(look.hoop, x - rx, cy, x + rx, cy));
            c.drawArc(oval(x, cy + r * .055f, rx, ry), end == 0 ? 180 : 0, 180, false, p);
            p.setShader(null);
        }
        for (int a = 25; a <= 155; a += 26) {
            float px = x + rx * (float) Math.cos(Math.toRadians(a));
            float py = near + ry * (float) Math.sin(Math.toRadians(a));
            lug(c, p, look, px, py - r * .24f, py + r * .03f, r * .065f);
        }
        text(c, p, "V-DRUMS", x, y - r * .50f, r * .17f, look.finish == Look.PEARL ? 0xF01A1B20 : 0xF0FFFFFF,
                Typeface.BOLD_ITALIC, true);
        pedal(c, p, look, x, y, r);
    }

    private static void pedal(Canvas c, Paint p, Look look, float x, float y, float r) {
        // Base e postes.
        box(c, p, new RectF(x - r * .23f, y + r * .40f, x + r * .23f, y + r * .49f), r * .03f,
                metal(look.hoop, x - r * .23f, 0, x + r * .23f, 0), 0);
        for (int s = -1; s <= 1; s += 2) {
            tube(c, p, x + s * r * .19f, y + r * .45f, x + s * r * .17f, y + r * .24f, r * .055f);
            disc(c, p, x + s * r * .17f, y + r * .24f, r * .042f, 0xFF2B2E34);
            disc(c, p, x + s * r * .17f, y + r * .23f, r * .022f, 0xFFD8DDE4);
        }
        tube(c, p, x - r * .17f, y + r * .25f, x + r * .17f, y + r * .25f, r * .035f);
        // Sapata.
        Path board = new Path();
        board.moveTo(x - r * .095f, y + r * .42f);
        board.lineTo(x + r * .095f, y + r * .42f);
        board.lineTo(x + r * .15f, y + r * .95f);
        board.lineTo(x - r * .15f, y + r * .95f);
        board.close();
        fill(c, p, board, new LinearGradient(x - r * .15f, 0, x + r * .15f, 0, new int[]{darken(look.accent, .6f),
                darken(look.accent, .15f), darken(look.accent, .65f)}, null, Shader.TileMode.CLAMP));
        box(c, p, new RectF(x - r * .065f, y + r * .47f, x + r * .065f, y + r * .86f), r * .05f,
                metal(look.hoop, x - r * .07f, y + r * .47f, x + r * .07f, y + r * .60f), 0);
        for (int i = 0; i < 4; i++) disc(c, p, x, y + r * (.53f + .085f * i), r * .027f, 0xFF17181C);
        box(c, p, new RectF(x - r * .14f, y + r * .87f, x + r * .14f, y + r * .96f), r * .03f, null, 0xFF17181C);
        // Corrente e batedor.
        for (int i = 0; i < 6; i++) disc(c, p, x, y + r * (.26f + .03f * i), r * .020f, i % 2 == 0 ? 0xFFB8BEC7 : 0xFF50555E);
        tube(c, p, x, y + r * .24f, x, y + r * .02f, r * .03f);
        fill(c, p, oval(x, y - r * .02f, r * .085f, r * .07f), new RadialGradient(x - r * .03f, y - r * .05f, r * .12f,
                0xFFF4F1E8, 0xFF8E897D, Shader.TileMode.CLAMP));
    }

    // ---------------------------------------------------------------- pratos
    private static float hash(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535f;
    }

    private static float noise(float x, float y) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        float fx = x - ix, fy = y - iy;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        float a = hash(ix, iy) + (hash(ix + 1, iy) - hash(ix, iy)) * fx;
        float b = hash(ix, iy + 1) + (hash(ix + 1, iy + 1) - hash(ix, iy + 1)) * fx;
        return a + (b - a) * fy;
    }

    /** Disco de bronze calculado ponto a ponto: torneado, martelado, reflexos e pátina. */
    private static Bitmap bronze(int size, int style, int seed) {
        int[] px = new int[size * size];
        float half = size / 2f;
        float br = style == Look.BRILLIANT ? 206 : style == Look.RAW ? 160 : style == Look.BLACK ? 46 : 182;
        float bg = style == Look.BRILLIANT ? 170 : style == Look.RAW ? 136 : style == Look.BLACK ? 44 : 144;
        float bb = style == Look.BRILLIANT ? 100 : style == Look.RAW ? 98 : style == Look.BLACK ? 48 : 80;
        float lathe = style == Look.BRILLIANT ? .07f : .17f;
        float hammer = style == Look.BRILLIANT ? .16f : style == Look.RAW ? .30f : .22f;
        float shine = style == Look.BRILLIANT ? .85f : style == Look.RAW ? .45f : style == Look.BLACK ? .60f : .65f;
        final float cells = 15;
        for (int iy = 0; iy < size; iy++) {
            float dy = (iy + .5f - half) / half;
            for (int ix = 0; ix < size; ix++) {
                float dx = (ix + .5f - half) / half;
                float rr = (float) Math.sqrt(dx * dx + dy * dy);
                float cover = Math.min(1, (1 - rr) * half);
                if (cover <= 0) continue;
                float th = (float) Math.atan2(dy, dx);
                float light = .88f - .24f * (dx * .5f + dy * .8f);
                // Sulcos do torno.
                light += lathe * (noise(rr * 85, seed) - .5f) + lathe * .7f * (noise(rr * 260, seed + 9) - .5f);
                // Martelado: cada célula é uma pequena cavidade iluminada de lado.
                float gx = dx * cells, gy = dy * cells;
                int cx = (int) Math.floor(gx), cy = (int) Math.floor(gy);
                float best = 9, bx = 0, by = 0;
                for (int j = -1; j <= 1; j++)
                    for (int i = -1; i <= 1; i++) {
                        float ox = gx - (cx + i + hash(cx + i + seed, cy + j)),
                                oy = gy - (cy + j + hash(cx + i, cy + j + seed));
                        float d = ox * ox + oy * oy;
                        if (d < best) { best = d; bx = ox; by = oy; }
                    }
                if (rr > .28f && best < .42f) light -= hammer * (bx * .6f + by * .8f) * (1 - best / .42f) * 1.6f;
                // Reflexo em leque, típico de prato torneado.
                double a1 = Math.cos(th - (-2.2 + seed * .13)), a2 = Math.cos(2 * (th + .5 - seed * .07));
                float spark = (float) Math.pow(Math.abs(a1), 22) * .75f + (float) Math.pow(Math.max(0, a2), 8) * .35f;
                spark *= shine * Math.min(1, rr * 2.2f) * (.75f + .5f * noise(rr * 140, th * 3));
                float cr = br * light, cg = bg * light, cb = bb * light;
                if (style == Look.RAW) {  // manchas de bronze cru
                    float m = noise(dx * 5 + seed, dy * 5) * .6f + noise(dx * 17, dy * 17 + seed) * .4f;
                    float t = Math.max(0, Math.min(1, (m - .42f) * 3.2f)) * (rr > .3f ? .55f : .2f);
                    cr += (74 * light - cr) * t;
                    cg += (70 * light - cg) * t;
                    cb += (68 * light - cb) * t;
                    if (noise(dx * 60, dy * 60 + seed) > .74f) { cr *= .72f; cg *= .72f; cb *= .74f; }
                }
                cr += spark * 160;
                cg += spark * 144;
                cb += spark * (style == Look.BLACK ? 150 : 124);
                if (rr < .27f) {  // cúpula em relevo
                    float nx = dx / .27f, ny = dy / .27f, nz = (float) Math.sqrt(Math.max(0, 1 - nx * nx - ny * ny));
                    float diff = Math.max(0, -.35f * nx - .55f * ny + .76f * nz);
                    float gloss = (float) Math.pow(diff, 14) * shine;
                    float k = .55f + .60f * diff + .06f * (noise(rr * 260, seed) - .5f);
                    cr = br * k + 170 * gloss;
                    cg = bg * k + 160 * gloss;
                    cb = bb * k + 130 * gloss;
                } else if (rr < .29f) {
                    cr *= .70f; cg *= .70f; cb *= .70f;
                }
                if (rr > .975f) { cr = cr * .6f + 110; cg = cg * .6f + 96; cb = cb * .6f + 66; }
                px[iy * size + ix] = (int) (cover * 255) << 24
                        | Math.max(0, Math.min(255, (int) cr)) << 16
                        | Math.max(0, Math.min(255, (int) cg)) << 8
                        | Math.max(0, Math.min(255, (int) cb));
            }
        }
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        out.setPixels(px, 0, size, 0, 0, size, size);
        return out;
    }

    /** Texturas já calculadas: redesenhar (trocar de kit, reposicionar) não as refaz. */
    private static final LinkedHashMap<String, Bitmap> textures = new LinkedHashMap<String, Bitmap>(16, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Bitmap> e) { return size() > 10; }
    };

    private static Bitmap texture(int size, int style, int seed) {
        String key = size + "/" + style + "/" + seed;
        Bitmap b = textures.get(key);
        if (b == null) textures.put(key, b = bronze(size, style, seed));
        return b;
    }

    private static void cymbal(Canvas c, Paint p, float x, float y, float r, int pad, Look look) {
        boolean hat = pad == Pads.HH_OPEN || pad == Pads.HH_CLOSED;
        int style = pad == Pads.RIDE ? look.rideCymbal : look.cymbal;
        c.save();
        c.scale(1, TILT, x, y);
        fill(c, p, oval(x + r * .06f, y + r * .12f, r * 1.08f, r * 1.08f), new RadialGradient(x + r * .06f,
                y + r * .12f, r * 1.08f, new int[]{0xC0000000, 0x90000000, 0}, new float[]{0, .85f, 1},
                Shader.TileMode.CLAMP));
        Bitmap face = texture(Math.max(64, Math.min(448, (int) (2 * r))), style, pad);
        float drop = r * (pad == Pads.HH_OPEN ? .12f : .065f);
        if (hat) {  // prato de baixo do chimbal
            c.drawBitmap(face, null, oval(x, y + drop, r * .99f, r * .99f), p);
            disc(c, p, x, y + drop, r * .99f, 0x80000000);
            disc(c, p, x, y + drop * .5f, r * .95f, 0xA0080502);
        }
        disc(c, p, x, y + r * .022f, r * .995f, style == Look.BLACK ? 0xFF15141A : 0xFF4E3612);  // espessura
        c.drawBitmap(face, null, oval(x, y, r, r), p);
        int ink = style == Look.BLACK ? 0xD0E6E1D2 : 0xE0141210;
        float tilt = pad == Pads.CRASH1 ? -14 : pad == Pads.CRASH2 ? 16 : pad == Pads.RIDE ? -8 : 0;
        c.save();
        c.rotate(tilt, x, y);
        float top = pad == Pads.HH_OPEN ? -.66f : -.50f;
        text(c, p, "V-DRUMS", x, y + r * top, r * .22f, ink, Typeface.BOLD_ITALIC, true);
        if (pad != Pads.HH_OPEN) {
            text(c, p, look.series, x, y + r * (top + .11f), r * .068f, ink, Typeface.BOLD, false);
            if (pad == Pads.CRASH2 || pad == Pads.RIDE) {  // faixa da linha
                box(c, p, new RectF(x - r * .46f, y + r * .48f, x + r * .46f, y + r * .66f), r * .015f, null,
                        0xD8101216);
                text(c, p, pad == Pads.RIDE ? (style == Look.RAW || style == Look.BLACK ? "DARK RIDE" : "RIDE") : "PERFORMANCE", x, y + r * .61f, r * .11f, 0xFFE9E4D6,
                        Typeface.BOLD, false);
            } else {
                text(c, p, "HAND HAMMERED", x, y + r * .62f, r * .065f, ink, Typeface.BOLD, false);
            }
        }
        c.restore();
        c.restore();
        // Feltro, porca e haste.
        disc(c, p, x, y, r * .070f, 0xFF3A342C);
        disc(c, p, x, y, r * .052f, 0xFF5C5346);
        float up = r * (hat ? .34f : .09f);
        tube(c, p, x, y, x - (hat ? r * .07f : 0), y - up, r * .045f);
        if (hat) {
            box(c, p, new RectF(x - r * .085f, y - r * .14f, x + r * .045f, y - r * .045f), r * .025f,
                    metal(0xFFC9CFD8, x - r * .085f, 0, x + r * .045f, 0), 0);
        } else {
            tube(c, p, x - r * .075f, y - r * .065f, x + r * .075f, y - r * .065f, r * .032f);
        }
    }

    // ---------------------------------------------------------------- cenário
    private static void stands(Canvas c, Paint p, float[][] pos, int w, int h) {
        float[] kick = pos[Pads.KICK];
        for (int pad = 0; pad < pos.length; pad++) {
            float x = pos[pad][0], y = pos[pad][1], r = pos[pad][2];
            if (isCymbal(pad)) {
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

    /** Palco escuro, com um brilho discreto na cor do kit. */
    static Bitmap background(Look look, int w, int h, float[][] pos) {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = paint();
        p.setDither(true);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        c.drawRect(0, 0, w, h, p);
        fill(c, p, oval(w / 2f, h * .55f, w * .62f, w * .62f), new RadialGradient(w / 2f, h * .55f, w * .62f,
                new int[]{mix(0xFF000000, look.accent, .17f), mix(0xFF000000, look.accent, .05f), 0xFF000000},
                new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
        stands(c, p, pos, w, h);
        return bmp;
    }
}
