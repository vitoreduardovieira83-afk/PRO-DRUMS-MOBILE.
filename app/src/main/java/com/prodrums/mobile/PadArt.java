package com.prodrums.mobile;

import android.graphics.*;
import java.util.Random;

/** Desenha a bateria acústica em bitmaps uma única vez; tocar não custa redesenho. */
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
        if (isCymbal(pad)) cymbal(c, p, x, y, r, pad, look);
        else if (pad == Pads.KICK) kick(c, p, x, y, r, look, kitName);
        else drum(c, p, x, y, r, pad, look);
        float ly = pad == Pads.KICK ? .58f : pad == Pads.HH_OPEN ? -.52f : pad == Pads.HH_CLOSED ? .55f
                : isCymbal(pad) ? .56f : .30f;
        label(c, p, x, y + r * ly, r, pad);
        return bmp;
    }

    private static void label(Canvas c, Paint p, float x, float y, float r, int pad) {
        String text = Pads.NAMES[pad];
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(Math.max(16, r * .11f));
        float w = p.measureText(text) / 2 + p.getTextSize() * .6f, h = p.getTextSize() * .72f;
        p.setColor(0x8A0C0C10);
        c.drawRoundRect(new RectF(x - w, y - h, x + w, y + h), h, h, p);
        p.setColor(0xE6FFFFFF);
        c.drawText(text, x, y + p.getTextSize() * .35f, p);
    }

    // ---------------------------------------------------------------- materiais
    private static RectF oval(float x, float y, float rx, float ry) {
        return new RectF(x - rx, y - ry, x + rx, y + ry);
    }

    private static void fill(Canvas c, Paint p, RectF where, Shader s) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        p.setShader(s);
        c.drawOval(where, p);
        p.setShader(null);
    }

    private static void solid(Canvas c, Paint p, RectF where, int color) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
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
        line(c, p, x1, y1, x2, y2, w, 0xFF2A2D33);
        line(c, p, x1, y1, x2, y2, w * .68f, 0xFF9DA3AD);
        line(c, p, x1 - w * .12f, y1, x2 - w * .12f, y2, w * .22f, 0xFFF4F6F9);
    }

    private static final int[] CHROME = {0xFF5B616B, 0xFFF7F9FC, 0xFF8B929D, 0xFF2E3238, 0xFFDDE1E8, 0xFF6C727D};
    private static final float[] CHROME_AT = {0, .22f, .42f, .58f, .80f, 1};

    private static Shader chrome(float x1, float y1, float x2, float y2) {
        return new LinearGradient(x1, y1, x2, y2, CHROME, CHROME_AT, Shader.TileMode.CLAMP);
    }

    /** Aro cromado em perspectiva. */
    private static void hoop(Canvas c, Paint p, float x, float y, float rx, float ry, float w) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w * 1.25f);
        p.setColor(0xFF1C1F24);
        c.drawOval(oval(x, y, rx, ry), p);
        p.setStrokeWidth(w);
        p.setColor(0xFF000000);
        p.setShader(chrome(x - rx, y - ry, x + rx, y + ry));
        c.drawOval(oval(x, y, rx, ry), p);
        p.setShader(null);
        p.setStrokeWidth(w * .14f);
        p.setColor(0xB0FFFFFF);
        c.drawOval(oval(x, y - w * .22f, rx, ry), p);
        p.setColor(0x80000000);
        c.drawOval(oval(x, y + w * .12f, rx, ry), p);
    }

    private static void lug(Canvas c, Paint p, float x, float top, float bottom, float w) {
        tube(c, p, x, top, x, bottom, w * .34f);
        RectF block = new RectF(x - w / 2, top + (bottom - top) * .36f, x + w / 2, top + (bottom - top) * .70f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x70000000);
        c.drawRoundRect(new RectF(block.left + w * .14f, block.top + w * .14f, block.right + w * .14f,
                block.bottom + w * .14f), w * .4f, w * .4f, p);
        p.setColor(0xFF000000);
        p.setShader(chrome(block.left, block.top, block.right, block.top));
        c.drawRoundRect(block, w * .4f, w * .4f, p);
        p.setShader(null);
    }

    /** Veios de madeira dentro da área já recortada. */
    private static void grain(Canvas c, Paint p, Random rnd, float left, float top, float right, float bottom) {
        float w = right - left, h = bottom - top;
        for (int i = 0; i < 260; i++) {
            float gx = left + rnd.nextFloat() * w, gy = top + rnd.nextFloat() * h;
            boolean dark = rnd.nextInt(3) > 0;
            line(c, p, gx, gy, gx + (rnd.nextFloat() - .5f) * w * .02f, gy + h * (.15f + rnd.nextFloat() * .5f),
                    Math.max(1, w * (.001f + rnd.nextFloat() * .006f)),
                    dark ? alpha(0xFF1A0A02, 30 + rnd.nextInt(60)) : alpha(0xFFFFE3B8, 14 + rnd.nextInt(36)));
        }
    }

    /** Pele branca porosa, com a sombra do aro e a marca das baquetas. */
    private static void skin(Canvas c, Paint p, Random rnd, float x, float y, float rx, float ry, Look look,
                             boolean played) {
        fill(c, p, oval(x, y, rx, ry), new RadialGradient(x - rx * .3f, y - ry * .45f, rx * 1.5f,
                new int[]{mix(look.head, 0xFFFFFFFF, .6f), look.head, mix(look.head, 0xFF6F6A62, .45f)},
                new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
        for (int i = 0; i < 1400; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            float d = (float) Math.sqrt(rnd.nextDouble()) * .97f;
            disc(c, p, x + (float) Math.cos(a) * d * rx, y + (float) Math.sin(a) * d * ry, rx * .0035f,
                    alpha(rnd.nextBoolean() ? 0xFFFFFFFF : 0xFF5A544A, 40));
        }
        c.save();
        c.scale(1, ry / rx, x, y);
        if (played) {
            shade(c, p, x, y, rx * .42f, new RadialGradient(x, y, rx * .42f, 0x387A7064, 0x007A7064,
                    Shader.TileMode.CLAMP));
            for (int i = 0; i < 90; i++) {
                float mx = x + (float) rnd.nextGaussian() * rx * .15f, my = y + (float) rnd.nextGaussian() * rx * .15f;
                line(c, p, mx, my, mx + rx * .02f, my - rx * .012f, rx * .007f, 0x22605648);
            }
        }
        shade(c, p, x, y, rx, new RadialGradient(x, y, rx, new int[]{0, 0, 0x66000000},
                new float[]{0, .86f, 1}, Shader.TileMode.CLAMP));
        c.restore();
    }

    // ---------------------------------------------------------------- tambores
    private static void drum(Canvas c, Paint p, float x, float y, float r, int pad, Look look) {
        Random rnd = new Random(pad * 31L + 7);
        float[] g = head(pad);
        float cy = y + g[0] * r, rx = g[1] * r, ry = g[2] * r, depth = .27f * r;
        // Sombra projetada.
        c.save();
        c.scale(1, .92f, x, cy + depth);
        shade(c, p, x + r * .05f, cy + depth, r * 1.12f, new RadialGradient(x + r * .05f, cy + depth, r * 1.12f,
                new int[]{0xD0000000, 0xA0000000, 0}, new float[]{0, .82f, 1}, Shader.TileMode.CLAMP));
        c.restore();
        // Casco de madeira: cilindro com luz vinda da esquerda.
        Path shell = new Path();
        shell.moveTo(x - rx, cy);
        shell.lineTo(x - rx, cy + depth);
        shell.arcTo(oval(x, cy + depth, rx, ry), 180, -180);
        shell.lineTo(x + rx, cy);
        shell.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(x - rx, 0, x + rx, 0, new int[]{mix(look.shellDark, 0xFF000000, .4f),
                look.shellLight, mix(look.shellLight, 0xFFFFFFFF, .35f), look.shellLight, look.shellDark,
                mix(look.shellDark, 0xFF000000, .55f)}, new float[]{0, .18f, .28f, .42f, .80f, 1},
                Shader.TileMode.CLAMP));
        c.drawPath(shell, p);
        p.setShader(null);
        c.save();
        c.clipPath(shell);
        grain(c, p, rnd, x - rx, cy, x + rx, cy + depth + ry);
        if (look.finish == Look.SPARKLE)
            for (int i = 0; i < 900; i++)
                disc(c, p, x - rx + rnd.nextFloat() * 2 * rx, cy + rnd.nextFloat() * (ry + depth), r * .005f,
                        alpha(mix(look.shellLight, 0xFFFFFFFF, rnd.nextFloat()), 60 + rnd.nextInt(150)));
        c.restore();
        // Aro inferior e ferragens na frente do casco.
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(r * .06f);
        p.setColor(0xFF000000);
        p.setShader(chrome(x - rx, cy, x + rx, cy));
        c.drawArc(oval(x, cy + depth, rx, ry), 0, 180, false, p);
        p.setShader(null);
        int[] angles = pad == Pads.SNARE || pad == Pads.FLOOR ? new int[]{18, 46, 73, 107, 134, 162}
                : new int[]{24, 60, 90, 120, 156};
        for (int a : angles) {
            float px = x + rx * (float) Math.cos(Math.toRadians(a)), py = cy + ry * (float) Math.sin(Math.toRadians(a));
            lug(c, p, px, py, py + depth, r * (pad == Pads.SNARE ? .075f : .065f));
        }
        // Pele, borda e aro superior.
        solid(c, p, oval(x, cy, rx, ry), 0xFF15171B);
        skin(c, p, rnd, x, cy, rx * .91f, ry * .91f, look, true);
        hoop(c, p, x, cy, rx * .945f, ry * .945f, r * .072f);
        for (int i = 0; i < 10; i++) {
            double a = Math.PI * 2 * i / 10 + .31;
            float px = x + rx * .945f * (float) Math.cos(a), py = cy + ry * .945f * (float) Math.sin(a);
            disc(c, p, px, py, r * .034f, 0xFF23262C);
            disc(c, p, px - r * .004f, py - r * .006f, r * .025f, 0xFFD5DAE2);
            disc(c, p, px - r * .008f, py - r * .011f, r * .009f, 0xFFFFFFFF);
        }
    }

    private static void kick(Canvas c, Paint p, float x, float y, float r, Look look, String kitName) {
        Random rnd = new Random(99);
        shade(c, p, x + r * .04f, y + r * .08f, r * 1.12f, new RadialGradient(x + r * .04f, y + r * .08f, r * 1.12f,
                new int[]{0xD8000000, 0xB0000000, 0}, new float[]{0, .84f, 1}, Shader.TileMode.CLAMP));
        // Profundidade do casco, aparecendo atrás do aro.
        shade(c, p, x, y - r * .02f, r * .99f, new LinearGradient(x - r, 0, x + r, 0,
                new int[]{look.shellDark, look.shellLight, mix(look.shellDark, 0xFF000000, .5f)}, null,
                Shader.TileMode.CLAMP));
        // Aro de madeira do bumbo.
        float cy = y + r * .025f;
        shade(c, p, x, cy, r * .95f, new SweepGradient(x, cy, new int[]{look.shellLight, look.shellDark,
                look.shellLight, mix(look.shellDark, 0xFF000000, .35f), mix(look.shellLight, 0xFFFFFFFF, .3f),
                look.shellDark, look.shellLight}, null));
        for (float k = .855f; k < .945f; k += .006f)
            ring(c, p, x, cy, r * k, Math.max(1, r * .0025f), rnd.nextBoolean()
                    ? alpha(0xFF1A0A02, 30 + rnd.nextInt(70)) : alpha(0xFFFFE3B8, 10 + rnd.nextInt(45)));
        ring(c, p, x, cy, r * .945f, r * .012f, 0xA0FFFFFF & mix(look.shellLight, 0xFFFFFFFF, .5f));
        ring(c, p, x, cy, r * .848f, r * .028f, 0xFF17110C);
        skin(c, p, rnd, x, cy, r * .835f, r * .835f, look, false);
        ring(c, p, x, cy, r * .70f, r * .006f, 0x30000000);
        // Logotipo na pele e furo de microfone.
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC));
        p.setColor(look.label);
        p.setTextSize(r * .19f);
        c.drawText("V-DRUMS", x, cy + r * .02f, p);
        line(c, p, x - r * .30f, cy + r * .09f, x + r * .30f, cy + r * .09f, r * .008f, look.label);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setColor(alpha(look.label, 0xB0));
        p.setTextSize(r * .068f);
        c.drawText(kitName.toUpperCase(), x, cy + r * .18f, p);
        float hx = x + r * .34f, hy = cy + r * .42f;
        disc(c, p, hx, hy, r * .15f, 0xFF0A0A0C);
        ring(c, p, hx, hy, r * .15f, r * .022f, 0xFFB9BFC8);
        ring(c, p, hx - r * .006f, hy - r * .008f, r * .15f, r * .006f, 0xFFFFFFFF);
        // Canoas cromadas ao redor.
        for (int i = 0; i < 10; i++) {
            c.save();
            c.rotate(36 * i + 18, x, cy);
            lug(c, p, x, cy - r * .985f, cy - r * .815f, r * .075f);
            c.restore();
        }
        // Pés do bumbo.
        for (int side = -1; side <= 1; side += 2) {
            tube(c, p, x + side * r * .70f, y + r * .52f, x + side * r * 1.02f, y + r * .92f, r * .055f);
            disc(c, p, x + side * r * 1.02f, y + r * .92f, r * .045f, 0xFF15161A);
        }
    }

    // ---------------------------------------------------------------- pratos
    private static void cymbal(Canvas c, Paint p, float x, float y, float r, int pad, Look look) {
        Random rnd = new Random(pad * 17L + 3);
        boolean hat = pad == Pads.HH_OPEN || pad == Pads.HH_CLOSED;
        c.save();
        c.scale(1, TILT, x, y);
        float drop = r * (pad == Pads.HH_OPEN ? .12f : .075f);
        shade(c, p, x + r * .06f, y + r * .12f, r * 1.08f, new RadialGradient(x + r * .06f, y + r * .12f, r * 1.08f,
                new int[]{0xB8000000, 0x80000000, 0}, new float[]{0, .85f, 1}, Shader.TileMode.CLAMP));
        if (hat) {  // prato de baixo do chimbal
            disc(c, p, x, y + drop, r * .985f, mix(look.cymDark, 0xFF000000, .25f));
            disc(c, p, x, y + drop - r * .018f, r * .975f, look.cymMid);
            disc(c, p, x, y + drop * .55f, r * .93f, 0xC0140E06);
        }
        disc(c, p, x, y + r * .028f, r * .99f, look.cymDark);  // espessura
        // Bronze: reflexos radiais típicos de prato torneado.
        shade(c, p, x, y, r * .99f, new SweepGradient(x, y, new int[]{look.cymMid, mix(look.cymLight, 0xFFFFFFFF, .25f),
                look.cymMid, look.cymDark, look.cymMid, look.cymLight, look.cymMid, look.cymDark, look.cymMid}, null));
        shade(c, p, x, y, r * .99f, new RadialGradient(x - r * .2f, y - r * .3f, r * 1.35f,
                new int[]{0x30FFF4D0, 0, alpha(look.cymDark, 170)}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
        // Martelado: depressões com sombra de um lado e brilho do outro.
        for (int i = 0; i < 900; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            float d = r * (.27f + (float) Math.sqrt(rnd.nextDouble()) * .68f), px = x + (float) Math.cos(a) * d,
                    py = y + (float) Math.sin(a) * d, dot = r * (.012f + rnd.nextFloat() * .016f);
            disc(c, p, px + dot * .2f, py + dot * .25f, dot, alpha(0xFF3A2406, 14 + rnd.nextInt(22)));
            disc(c, p, px - dot * .15f, py - dot * .2f, dot * .72f, alpha(0xFFFFEDB8, 10 + rnd.nextInt(24)));
        }
        for (float k = .25f; k < .97f; k += .017f)
            ring(c, p, x, y, r * k, Math.max(1, r * .0028f),
                    rnd.nextBoolean() ? alpha(0xFF2A1803, 26 + rnd.nextInt(48)) : alpha(0xFFFFF2C8, 10 + rnd.nextInt(34)));
        ring(c, p, x, y, r * .978f, r * .012f, alpha(mix(look.cymLight, 0xFFFFFFFF, .35f), 0xE0));
        // Cúpula.
        float dome = r * .26f;
        disc(c, p, x + dome * .08f, y + dome * .14f, dome * 1.1f, 0x60201000);
        shade(c, p, x, y, dome, new RadialGradient(x - dome * .38f, y - dome * .45f, dome * 1.65f,
                new int[]{mix(look.cymLight, 0xFFFFFFFF, .6f), look.cymMid, look.cymDark},
                new float[]{0, .48f, 1}, Shader.TileMode.CLAMP));
        for (float k = .3f; k < 1; k += .14f) ring(c, p, x, y, dome * k, Math.max(1, r * .0025f), 0x28301800);
        ring(c, p, x, y, dome * 1.04f, r * .008f, 0x50FFF0C0);
        // Marca impressa, feltro e borboleta.
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC));
        p.setTextSize(r * .105f);
        p.setColor(0x902A1803);
        c.drawText("V-DRUMS", x, y - r * (pad == Pads.HH_OPEN ? .72f : .40f), p);
        c.restore();
        disc(c, p, x, y, r * .066f, 0xFF4A4238);
        disc(c, p, x, y, r * .050f, 0xFF6B6255);
        tube(c, p, x, y, x, y - r * .085f, r * .045f);
        tube(c, p, x - r * .07f, y - r * .06f, x + r * .07f, y - r * .06f, r * .032f);
    }

    // ---------------------------------------------------------------- estantes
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
                tube(c, p, x, y + r * .4f, kick[0] + (x - kick[0]) * .25f, kick[1] - kick[2] * .7f, r * .10f);
            } else if (pad == Pads.SNARE) {
                for (int leg = -1; leg <= 1; leg += 2)
                    tube(c, p, x, y + r * .7f, x + leg * r * .8f, Math.min(h - 4, y + r * 1.4f), r * .045f);
            }
        }
    }

    /** Luz de palco vinda de cima. */
    private static void stageLights(Canvas c, Paint p, Look look, int w, int h) {
        int[] tint = {0xFFFFF0D0, look.accent, 0xFFFFF0D0};
        for (int i = 0; i < 3; i++) {
            float sx = w * (.18f + .32f * i);
            Path beam = new Path();
            beam.moveTo(sx - w * .015f, 0);
            beam.lineTo(sx + w * .015f, 0);
            beam.lineTo(sx + w * .17f, h);
            beam.lineTo(sx - w * .17f, h);
            beam.close();
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF000000);
            p.setShader(new LinearGradient(0, 0, 0, h, alpha(tint[i], 62), alpha(tint[i], 8), Shader.TileMode.CLAMP));
            c.drawPath(beam, p);
            p.setShader(null);
            shade(c, p, sx, 0, h * .22f, new RadialGradient(sx, 0, h * .22f, alpha(tint[i], 150), alpha(tint[i], 0),
                    Shader.TileMode.CLAMP));
        }
    }

    // ---------------------------------------------------------------- cenário
    static Bitmap background(Look look, int w, int h, float[][] pos) {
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
        stageLights(c, p, look, w, h);
        stands(c, p, pos, w, h);
        return bmp;
    }
}
