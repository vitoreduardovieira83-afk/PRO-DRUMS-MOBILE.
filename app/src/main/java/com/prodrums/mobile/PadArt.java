package com.prodrums.mobile;

import android.graphics.*;
import java.util.Random;

/** Desenha peças e cenário em bitmaps uma única vez; tocar não custa redesenho. */
final class PadArt {
    /** Folga ao redor da peça para a sombra, em múltiplos do raio. */
    static final float MARGIN = 1.16f;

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

    private static int alpha(int color, int a) { return (color & 0x00FFFFFF) | (a << 24); }

    private static void disc(Canvas c, Paint p, float x, float y, float r, int color) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawCircle(x, y, r, p);
    }

    private static void ring(Canvas c, Paint p, float x, float y, float r, float width, int color) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setColor(color);
        c.drawCircle(x, y, r, p);
    }

    private static void shade(Canvas c, Paint p, float x, float y, float r, Shader s) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        p.setShader(s);
        c.drawCircle(x, y, r, p);
        p.setShader(null);
    }

    static Bitmap pad(int pad, Look look, float r, String kitName) {
        int size = Math.max(2, (int) Math.ceil(2 * r * MARGIN));
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = paint();
        float x = size / 2f, y = size / 2f;
        shade(c, p, x + r * .04f, y + r * .09f, r * 1.11f, new RadialGradient(x + r * .04f, y + r * .09f,
                r * 1.11f, new int[]{0xD0000000, 0xB0000000, 0x00000000},
                new float[]{0, .84f, 1}, Shader.TileMode.CLAMP));
        boolean cymbal = pad >= Pads.HH_OPEN && pad != Pads.HH_PEDAL;
        if (cymbal) cymbal(c, p, x, y, r, pad, look);
        else if (pad == Pads.HH_PEDAL) pedal(c, p, x, y, r, look);
        else drum(c, p, x, y, r, pad, look);
        // O HH Aberto fica parcialmente sob o Fechado: seu nome vai na parte de cima.
        label(c, p, x, y + r * (pad == Pads.HH_OPEN ? -.50f : pad == Pads.BELL ? .66f
                : pad == Pads.KICK ? .60f : .50f), r, pad, look, cymbal);
        if (pad == Pads.KICK) {
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC));
            p.setColor(look.label);
            p.setTextSize(r * .17f);
            c.drawText("V-DRUMS", x, y - r * .05f, p);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextSize(r * .08f);
            p.setColor(alpha(look.label, 0xAA));
            c.drawText(kitName.toUpperCase(), x, y + r * .10f, p);
        }
        return bmp;
    }

    private static void label(Canvas c, Paint p, float x, float y, float r, int pad, Look look, boolean cymbal) {
        String text = Pads.NAMES[pad];
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(Math.max(18, r * (pad == Pads.BELL ? .19f : .125f)));
        float w = p.measureText(text) / 2 + p.getTextSize() * .6f, h = p.getTextSize() * .75f;
        p.setColor(0xB0101014);
        c.drawRoundRect(new RectF(x - w, y - h, x + w, y + h), h, h, p);
        p.setColor(0xFFF6F6F8);
        c.drawText(text, x, y + p.getTextSize() * .35f, p);
    }

    // ---------------------------------------------------------------- tambores
    private static void drum(Canvas c, Paint p, float x, float y, float r, int pad, Look look) {
        Random rnd = new Random(pad * 31L + 7);
        // Casco: visto de cima, com brilho lateral.
        shade(c, p, x, y, r, new SweepGradient(x, y, new int[]{look.shellDark, look.shellLight, look.shellDark,
                look.shellDark, mix(look.shellLight, 0xFFFFFFFF, .25f), look.shellDark, look.shellDark}, null));
        if (look.finish == Look.SPARKLE) {
            for (int i = 0; i < 700; i++) {
                double a = rnd.nextDouble() * Math.PI * 2;
                float d = r * (.87f + rnd.nextFloat() * .125f);
                disc(c, p, x + (float) Math.cos(a) * d, y + (float) Math.sin(a) * d, r * .006f + rnd.nextFloat() * r * .006f,
                        alpha(mix(look.shellLight, 0xFFFFFFFF, rnd.nextFloat()), 90 + rnd.nextInt(165)));
            }
        } else if (look.finish == Look.PEARL) {
            for (int i = 0; i < 260; i++) {
                double a = rnd.nextDouble() * Math.PI * 2;
                float d = r * (.88f + rnd.nextFloat() * .10f);
                disc(c, p, x + (float) Math.cos(a) * d, y + (float) Math.sin(a) * d, r * (.012f + rnd.nextFloat() * .025f),
                        alpha(rnd.nextBoolean() ? 0xFFFFFFFF : 0xFF6E6048, 40 + rnd.nextInt(80)));
            }
        }
        // Aro metálico.
        int light = mix(look.hoop, 0xFFFFFFFF, .55f), dark = mix(look.hoop, 0xFF000000, .55f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(r * .075f);
        p.setColor(0xFF000000);
        p.setShader(new SweepGradient(x, y, new int[]{look.hoop, light, dark, look.hoop, light, dark, look.hoop}, null));
        c.drawCircle(x, y, r * .855f, p);
        p.setShader(null);
        ring(c, p, x, y, r * .815f, r * .012f, dark);
        ring(c, p, x, y, r * .895f, r * .01f, light);
        // Canoas e parafusos de afinação.
        int lugs = pad == Pads.KICK || pad == Pads.SNARE ? 10 : 8;
        for (int i = 0; i < lugs; i++) {
            c.save();
            c.rotate(360f * i / lugs + 180f / lugs, x, y);
            p.setStyle(Paint.Style.FILL);
            p.setColor(dark);
            c.drawRoundRect(new RectF(x - r * .055f, y - r * .995f, x + r * .055f, y - r * .835f), r * .03f, r * .03f, p);
            p.setColor(look.hoop);
            c.drawRoundRect(new RectF(x - r * .038f, y - r * .985f, x + r * .038f, y - r * .85f), r * .02f, r * .02f, p);
            disc(c, p, x, y - r * .855f, r * .026f, light);
            disc(c, p, x, y - r * .855f, r * .010f, dark);
            c.restore();
        }
        // Pele.
        float head = r * .80f;
        shade(c, p, x, y, head, new RadialGradient(x - r * .2f, y - r * .28f, r * 1.15f,
                new int[]{mix(look.head, 0xFFFFFFFF, .12f), look.head, mix(look.head, 0xFF000000, .30f)},
                new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
        if (look.finish == Look.NEON) {  // pele de malha
            c.save();
            Path clip = new Path();
            clip.addCircle(x, y, head, Path.Direction.CW);
            c.clipPath(clip);
            p.setStrokeWidth(Math.max(1, r * .006f));
            p.setColor(0x30FFFFFF);
            for (float k = -2 * head; k < 2 * head; k += r * .06f) {
                c.drawLine(x + k - head, y - head, x + k + head, y + head, p);
                c.drawLine(x + k + head, y - head, x + k - head, y + head, p);
            }
            c.restore();
            ring(c, p, x, y, r * .815f, r * .075f, alpha(look.accent, 0x38));
            ring(c, p, x, y, r * .815f, r * .022f, look.accent);
        } else {  // textura da pele porosa e marca das baquetas
            for (int i = 0; i < 900; i++) {
                double a = rnd.nextDouble() * Math.PI * 2;
                float d = head * (float) Math.sqrt(rnd.nextDouble()) * .98f;
                disc(c, p, x + (float) Math.cos(a) * d, y + (float) Math.sin(a) * d, r * .004f,
                        alpha(rnd.nextBoolean() ? 0xFFFFFFFF : 0xFF000000, 18));
            }
            if (pad != Pads.KICK)
                shade(c, p, x, y, r * .34f, new RadialGradient(x, y, r * .34f, alpha(0xFF6B6258, 46), 0x00000000,
                        Shader.TileMode.CLAMP));
        }
        ring(c, p, x, y, head, r * .018f, 0x70000000);
        ring(c, p, x, y, head * .94f, r * .006f, alpha(look.label, 0x30));
        if (pad == Pads.SNARE) ring(c, p, x, y, r * .80f - r * .012f, r * .022f, alpha(look.accent, 0xB0));
        if (pad == Pads.KICK) {  // abafador e logotipo na pele frontal
            ring(c, p, x, y, r * .55f, r * .012f, alpha(look.label, 0x50));
            ring(c, p, x, y, r * .50f, r * .006f, alpha(look.accent, 0x90));
        }
    }

    // ---------------------------------------------------------------- pratos
    private static void cymbal(Canvas c, Paint p, float x, float y, float r, int pad, Look look) {
        Random rnd = new Random(pad * 17L + 3);
        shade(c, p, x, y, r, new SweepGradient(x, y, new int[]{look.cymMid, look.cymLight, look.cymMid,
                look.cymDark, look.cymMid, look.cymLight, look.cymMid, look.cymDark, look.cymMid}, null));
        shade(c, p, x, y, r, new RadialGradient(x, y, r, new int[]{alpha(look.cymDark, 70), 0x00000000,
                alpha(look.cymDark, 150)}, new float[]{0, .65f, 1}, Shader.TileMode.CLAMP));
        // Sulcos do torno.
        for (float k = .26f; k < .97f; k += .028f)
            ring(c, p, x, y, r * k, Math.max(1, r * .004f),
                    rnd.nextBoolean() ? alpha(0xFF000000, 30 + rnd.nextInt(40)) : alpha(0xFFFFFFFF, 14 + rnd.nextInt(30)));
        // Marteladas.
        if (pad != Pads.BELL) for (int i = 0; i < 130; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            float d = r * (.34f + rnd.nextFloat() * .58f), px = x + (float) Math.cos(a) * d,
                    py = y + (float) Math.sin(a) * d, dot = r * (.014f + rnd.nextFloat() * .016f);
            disc(c, p, px, py, dot, 0x22000000);
            disc(c, p, px - dot * .35f, py - dot * .35f, dot * .55f, 0x2EFFFFFF);
        }
        ring(c, p, x, y, r * .985f, r * .022f, alpha(look.finish == Look.NEON ? look.accent : look.cymLight, 0xE0));
        // Cúpula.
        float dome = r * (pad == Pads.BELL ? .52f : .25f);
        disc(c, p, x, y + dome * .07f, dome * 1.08f, 0x60000000);
        shade(c, p, x, y, dome, new RadialGradient(x - dome * .35f, y - dome * .4f, dome * 1.6f,
                new int[]{mix(look.cymLight, 0xFFFFFFFF, .45f), look.cymMid, look.cymDark},
                new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
        ring(c, p, x, y, dome, r * .008f, 0x60000000);
        // Feltro e porca.
        disc(c, p, x, y, r * .065f, 0xFF15151A);
        disc(c, p, x, y, r * .034f, 0xFFC9CED6);
        disc(c, p, x - r * .008f, y - r * .008f, r * .012f, 0xFFFFFFFF);
    }

    private static void pedal(Canvas c, Paint p, float x, float y, float r, Look look) {
        int dark = mix(look.hoop, 0xFF000000, .6f), light = mix(look.hoop, 0xFFFFFFFF, .4f);
        disc(c, p, x, y, r, 0xFF101115);
        ring(c, p, x, y, r * .95f, r * .05f, dark);
        ring(c, p, x, y, r * .90f, r * .015f, alpha(look.accent, 0xB0));
        RectF board = new RectF(x - r * .36f, y - r * .72f, x + r * .36f, y + r * .36f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(board.left, 0, board.right, 0, new int[]{dark, light, dark}, null,
                Shader.TileMode.CLAMP));
        c.drawRoundRect(board, r * .18f, r * .18f, p);
        p.setShader(null);
        p.setColor(dark);
        for (float k = -.55f; k < .2f; k += .15f)
            c.drawRoundRect(new RectF(x - r * .26f, y + r * k, x + r * .26f, y + r * (k + .06f)), r * .03f, r * .03f, p);
    }

    // ---------------------------------------------------------------- cenário
    static Bitmap background(Look look, int w, int h) {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
        Canvas c = new Canvas(bmp);
        Paint p = paint();
        p.setDither(true);
        p.setShader(new LinearGradient(0, 0, 0, h, look.bgTop, look.bgBottom, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        Random rnd = new Random(look.floor * 101L + 1);
        float u = Math.min(w, h) / 100f;
        switch (look.floor) {
            case Look.PLANKS:
            case Look.OLD_WOOD:
                for (float px = 0; px < w; px += 13 * u) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(alpha(rnd.nextBoolean() ? 0xFFFFD9A0 : 0xFF000000, 8 + rnd.nextInt(22)));
                    c.drawRect(px, 0, px + 13 * u, h, p);
                    p.setColor(0x70000000);
                    c.drawRect(px, 0, px + .35f * u, h, p);
                    float cut = rnd.nextFloat() * h;
                    c.drawRect(px, cut, px + 13 * u, cut + .35f * u, p);
                    p.setStrokeWidth(.15f * u);
                    for (int i = 0; i < 9; i++) {
                        float gx = px + rnd.nextFloat() * 13 * u, gy = rnd.nextFloat() * h;
                        p.setColor(0x28000000);
                        c.drawLine(gx, gy, gx + (rnd.nextFloat() - .5f) * u, gy + (10 + rnd.nextInt(30)) * u, p);
                    }
                }
                break;
            case Look.SPOTS:
                for (int i = 0; i < 3; i++) {
                    float sx = w * (.15f + .35f * i), sy = i == 1 ? h * .62f : h * .12f, sr = 70 * u;
                    shade(c, p, sx, sy, sr, new RadialGradient(sx, sy, sr,
                            alpha(i == 1 ? look.accent : 0xFF8E5BFF, 70), 0x00000000, Shader.TileMode.CLAMP));
                }
                for (int i = 0; i < 90; i++)
                    disc(c, p, rnd.nextFloat() * w, rnd.nextFloat() * h, rnd.nextFloat() * .5f * u,
                            alpha(0xFFFFE9A8, 30 + rnd.nextInt(90)));
                break;
            case Look.RUG: {
                p.setStyle(Paint.Style.STROKE);
                for (int i = 0; i < 4; i++) {
                    float m = (2 + i * 2.6f) * u;
                    p.setStrokeWidth(i % 2 == 0 ? 1.1f * u : .4f * u);
                    p.setColor(alpha(i % 2 == 0 ? 0xFFE7B36A : 0xFF000000, 80));
                    c.drawRect(m, m, w - m, h - m, p);
                }
                p.setStrokeWidth(.35f * u);
                p.setColor(0x30E7B36A);
                for (float gy = 18 * u; gy < h - 12 * u; gy += 14 * u)
                    for (float gx = 18 * u; gx < w - 12 * u; gx += 14 * u) {
                        c.save();
                        c.rotate(45, gx, gy);
                        c.drawRect(gx - 3.5f * u, gy - 3.5f * u, gx + 3.5f * u, gy + 3.5f * u, p);
                        c.drawRect(gx - 1.5f * u, gy - 1.5f * u, gx + 1.5f * u, gy + 1.5f * u, p);
                        c.restore();
                    }
                break;
            }
            case Look.PLATE:
                p.setStyle(Paint.Style.FILL);
                for (int row = 0; row * 7 * u < h; row++)
                    for (int col = 0; col * 7 * u < w; col++) {
                        c.save();
                        c.translate(col * 7 * u + 3.5f * u, row * 7 * u + 3.5f * u);
                        c.rotate((row + col) % 2 == 0 ? 45 : -45);
                        p.setColor(0x1CFFFFFF);
                        c.drawRoundRect(new RectF(-2.4f * u, -.55f * u, 2.4f * u, .55f * u), u, u, p);
                        c.restore();
                    }
                shade(c, p, w / 2f, h, w * .9f, new RadialGradient(w / 2f, h, w * .9f, alpha(look.accent, 60),
                        0x00000000, Shader.TileMode.CLAMP));
                break;
            case Look.CLUB:
                for (int i = 0; i < 26; i++) {
                    float bx = rnd.nextFloat() * w, by = rnd.nextFloat() * h, br = (4 + rnd.nextFloat() * 14) * u;
                    disc(c, p, bx, by, br, alpha(rnd.nextInt(3) == 0 ? 0xFFFFC46B : 0xFF4FA8C9, 14 + rnd.nextInt(22)));
                }
                break;
            case Look.RETRO: {
                int[] bands = {0x55FF8A1F, 0x55C2410C, 0x55F5B841, 0x557C2D12};
                for (int i = 14; i > 0; i--) ring(c, p, w * .5f, h * 1.02f, i * 14 * u, 5 * u, bands[i % 4]);
                break;
            }
            case Look.GRID:
                p.setStrokeWidth(.2f * u);
                p.setColor(alpha(look.accent, 46));
                for (float gx = 0; gx < w; gx += 9 * u) c.drawLine(gx, 0, gx, h, p);
                for (float gy = 0; gy < h; gy += 9 * u) c.drawLine(0, gy, w, gy, p);
                shade(c, p, w * .15f, h * .2f, w * .8f, new RadialGradient(w * .15f, h * .2f, w * .8f, 0x55D02BFF,
                        0x00000000, Shader.TileMode.CLAMP));
                break;
        }
        // Vinheta.
        float far = (float) Math.hypot(w, h) * .62f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        p.setShader(new RadialGradient(w / 2f, h / 2f, far, new int[]{0x00000000, 0x00000000, 0xB0000000},
                new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        return bmp;
    }
}
