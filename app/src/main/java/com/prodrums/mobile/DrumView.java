package com.prodrums.mobile;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;

/** Desenho do kit e multitouch. O som é disparado antes de qualquer desenho. */
public final class DrumView extends View {
    // x, y (fração da tela) e raio (fração da unidade) de cada peça, na ordem de Pads.
    private static final float[][] PORTRAIT = {
        {.590f, .844f, .273f}, {.465f, .554f, .249f}, {.355f, .313f, .205f}, {.761f, .306f, .229f}, {.783f, .681f, .215f},
        {.181f, .465f, .180f}, {.218f, .682f, .214f}, {.170f, .882f, .155f}, {.227f, .131f, .224f},
        {.802f, .118f, .198f}, {.781f, .496f, .205f}, {.505f, .100f, .135f}};
    private static final float[][] LANDSCAPE = {
        {.551f, .711f, .289f}, {.356f, .731f, .265f}, {.421f, .262f, .258f}, {.636f, .262f, .257f}, {.758f, .721f, .276f},
        {.108f, .428f, .250f}, {.112f, .770f, .230f}, {.218f, .814f, .170f}, {.252f, .290f, .286f},
        {.877f, .292f, .288f}, {.902f, .705f, .228f}, {.737f, .167f, .160f}};
    /** Ordem de desenho, de baixo para cima. O toque vale para a peça de cima. */
    private static final int[] BASE_ORDER = {Pads.KICK, Pads.TOM1, Pads.TOM2, Pads.FLOOR, Pads.CRASH1, Pads.CRASH2,
            Pads.RIDE, Pads.HH_OPEN, Pads.HH_CLOSED, Pads.SNARE};
    private static final int[] EXTRA_ORDER = {Pads.KICK, Pads.TOM1, Pads.TOM2, Pads.FLOOR, Pads.CRASH1, Pads.CRASH2,
            Pads.RIDE, Pads.HH_OPEN, Pads.HH_CLOSED, Pads.SNARE, Pads.BELL, Pads.HH_PEDAL};
    /** Posição das peças extras do Piseiro (paisagem): um sino no centro e um pedal no canto. */
    private static final float[][] EXTRA_LAND = {{.529f, .478f, .105f}, {.062f, .125f, .098f}};
    private int[] ORDER = BASE_ORDER;

    /** Peças retiradas da tela. Os sons continuam disponíveis para MIDI e gravações antigas. */
    static boolean hidden(int pad) { return pad == Pads.HH_PEDAL || pad == Pads.BELL; }

    private final Config cfg;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[][] pos = new float[Pads.COUNT][3];  // pixels
    private final long[] hitAt = new long[Pads.COUNT];
    private final Bitmap[] art = new Bitmap[Pads.COUNT];
    private final RectF rect = new RectF();
    private Bitmap scenery;
    private int kit, safeLeft, safeRight;
    private int dragPointer = -1;
    boolean editing;
    int selected = -1;

    DrumView(Context c, Config cfg) {
        super(c);
        this.cfg = cfg;
        kit = cfg.getInt("kit", 0);
        setHapticFeedbackEnabled(false);
        setSoundEffectsEnabled(false);
    }

    private String key() { return (getWidth() > getHeight() ? "land3." : "port3.") + kit + "."; }

    /** Faixas laterais ocupadas pela câmera: o cenário cobre tudo, as peças não. */
    void setSafeArea(int left, int right) {
        if (left == safeLeft && right == safeRight) return;
        safeLeft = left;
        safeRight = right;
        relayout();
    }

    private float usable() { return Math.max(1, getWidth() - safeLeft - safeRight); }

    private float unit() {
        float w = usable(), h = getHeight();
        return w > h ? Math.min(h, w / 2.35f) : Math.min(w, h / 1.75f);
    }

    void relayout() {
        if (getWidth() == 0) return;
        ORDER = Kits.hasExtras(kit) ? EXTRA_ORDER : BASE_ORDER;
        float[][] def = getWidth() > getHeight() ? LANDSCAPE : PORTRAIT;
        if (Kits.hasExtras(kit) && getWidth() > getHeight()) {
            def = def.clone();
            def[Pads.BELL] = EXTRA_LAND[0];
            def[Pads.HH_PEDAL] = EXTRA_LAND[1];
        }
        for (int i = 0; i < Pads.COUNT; i++) {
            String k = key() + i;
            pos[i][0] = safeLeft + cfg.get(k + ".x", def[i][0]) * usable();
            pos[i][1] = cfg.get(k + ".y", def[i][1]) * getHeight();
            pos[i][2] = cfg.get(k + ".r", def[i][2]) * unit();
            // Nenhuma peça fica cortada pela borda.
            float r = pos[i][2];
            pos[i][0] = Math.max(safeLeft + r, Math.min(safeLeft + usable() - r, pos[i][0]));
            pos[i][1] = Math.max(r, Math.min(getHeight() - r, pos[i][1]));
        }
        rebuildArt();
        invalidate();
    }

    void resetLayout() {
        for (int i = 0; i < Pads.COUNT; i++)
            for (String s : new String[]{".x", ".y", ".r"}) cfg.remove(key() + i + s);
        relayout();
    }

    void resize(float factor) {
        if (selected < 0) return;
        float r = Math.max(.07f, Math.min(.35f, pos[selected][2] * factor / unit()));
        cfg.put(key() + selected + ".r", r);
        relayout();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { relayout(); }

    private void rebuildArt() {
        Look look = Look.ALL[kit];
        scenery = PadArt.background(look, getWidth(), getHeight(), pos, Kits.hasExtras(kit));
        for (int i : ORDER) art[i] = PadArt.pad(i, look, pos[i][2], cfg.getBool("names", false));
    }

    /** Redesenha depois de uma mudança de aparência. */
    void refresh() { relayout(); }

    /** Troca a aparência para a do kit escolhido. */
    void setKit(int k) {
        kit = k;
        relayout();
    }

    void flash(int slot) {
        int pad = Pads.padOfSlot(slot);
        // MIDI pode tocar sons sem peça na tela: acende a peça correspondente.
        if (!Kits.hasExtras(kit)) {
            if (pad == Pads.BELL) pad = Pads.RIDE;
            if (pad == Pads.HH_PEDAL) pad = Pads.HH_CLOSED;
        }
        hitAt[pad] = SystemClock.uptimeMillis();
        postInvalidateOnAnimation();
    }

    float[] center(int pad) { return new float[]{pos[pad][0], pos[pad][1], pos[pad][2]}; }

    // ---------------------------------------------------------------- toque
    private int padAt(float x, float y) {
        // Primeiro a peça visível sob o dedo; fora de todas, a mais próxima.
        for (int k = ORDER.length - 1; k >= 0; k--) {
            int i = ORDER[k];
            if (Math.hypot(x - pos[i][0], y - pos[i][1]) <= pos[i][2]) return i;
        }
        int best = -1;
        float bestD = 1.15f;
        for (int i : ORDER) {
            float d = (float) Math.hypot(x - pos[i][0], y - pos[i][1]) / pos[i][2];
            if (d < bestD) { bestD = d; best = i; }
        }
        return best;
    }

    int padUnder(float x, float y) { return padAt(x, y); }

    private void hit(MotionEvent e, int index) {
        float x = e.getX(index), y = e.getY(index);
        int pad = padAt(x, y);
        if (pad < 0) return;
        // Distância até o centro da pele (ou do prato), na mesma geometria do desenho.
        float[] g = PadArt.head(pad);
        float headY = pos[pad][1] + g[0] * pos[pad][2];
        float d = (float) Math.hypot((x - pos[pad][0]) / (g[1] * pos[pad][2]), (y - headY) / (g[2] * pos[pad][2]));
        float plateau = pad == Pads.KICK ? .5f : .25f;
        float span = pad == Pads.SNARE ? .80f - plateau : 1 - plateau;
        int mode = cfg.getInt("velMode", 0);
        float v;
        if (mode == 1) v = cfg.get("fixedVel", .85f);
        else if (mode == 2) v = Math.min(1, e.getSize(index) * cfg.get("sizeGain", 5f));
        else v = 1 - Math.max(0, Math.min(1, (d - plateau) / span)) * .85f;
        v = (float) Math.pow(v, 1f / cfg.get("sens", 1f));

        int slot = Pads.PAD_SLOTS[pad][0];
        if (pad == Pads.SNARE && d > .80f) {  // aro: metade de cima rimshot, de baixo cross-stick
            slot = y < headY ? Pads.S_RIM : Pads.S_SIDE;
            v = .85f;
        } else if (pad == Pads.HH_OPEN && d > .75f) {
            slot = Pads.S_HHH;
            v = .8f;
        }
        Engine.trigger(slot, v);
        hitAt[pad] = SystemClock.uptimeMillis();
        postInvalidateOnAnimation();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked(), i = e.getActionIndex();
        if (editing) return edit(e, action, i);
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                // Entrega os próximos eventos sem esperar o quadro da tela.
                requestUnbufferedDispatch(e);
                hit(e, i);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                hit(e, i);
                break;
        }
        return true;
    }

    private boolean edit(MotionEvent e, int action, int i) {
        if (action == MotionEvent.ACTION_DOWN) {
            selected = padAt(e.getX(i), e.getY(i));
            dragPointer = e.getPointerId(i);
        } else if (action == MotionEvent.ACTION_MOVE && selected >= 0) {
            int at = e.findPointerIndex(dragPointer);
            if (at >= 0) {
                pos[selected][0] = Math.max(0, Math.min(getWidth(), e.getX(at)));
                pos[selected][1] = Math.max(0, Math.min(getHeight(), e.getY(at)));
            }
        } else if (action == MotionEvent.ACTION_UP && selected >= 0) {
            cfg.put(key() + selected + ".x", (pos[selected][0] - safeLeft) / usable());
            cfg.put(key() + selected + ".y", pos[selected][1] / getHeight());
            rebuildArt();
        }
        invalidate();
        return true;
    }

    // ---------------------------------------------------------------- desenho
    @Override protected void onDraw(Canvas c) {
        if (scenery == null) return;
        Look look = Look.ALL[kit];
        c.drawBitmap(scenery, 0, 0, null);
        long now = SystemClock.uptimeMillis();
        boolean animating = false;
        paint.setFilterBitmap(true);
        for (int i : ORDER) {
            float x = pos[i][0], y = pos[i][1], r = pos[i][2];
            float t = (now - hitAt[i]) / 220f;
            float glow = t < 1 ? 1 - Math.max(0, t) : 0;
            animating |= glow > 0;
            boolean cymbal = PadArt.isCymbal(i);
            c.save();
            if (cymbal && glow > 0) {  // o prato balança; o tambor afunda
                float s = (float) Math.sin(t * Math.PI * 3) * glow;
                c.scale(1 + .02f * s, 1 - .045f * s, x, y);
                c.rotate(3 * s, x, y);
            } else if (glow > 0) {
                c.scale(1 - .03f * glow * glow, 1 - .03f * glow * glow, x, y);
            }
            float half = r * PadArt.MARGIN;
            rect.set(x - half, y - half, x + half, y + half);
            c.drawBitmap(art[i], null, rect, paint);
            c.restore();
            if (glow > 0 || (editing && selected == i)) {
                float a = editing ? 1 : glow;
                paint.setStyle(Paint.Style.STROKE);
                for (int k = 0; k < 3; k++) {
                    paint.setStrokeWidth(r * (.025f + .05f * k));
                    paint.setColor(look.accent);
                    paint.setAlpha((int) (a * (k == 0 ? 255 : 90 / k)));
                    float[] g = PadArt.head(i);
                    float gx = r * g[1] * .98f, gy = r * g[2] * (cymbal ? .90f : .98f), oy = y + r * g[0];
                    rect.set(x - gx, oy - gy, x + gx, oy + gy);
                    c.drawOval(rect, paint);
                }
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFFFFFFFF);
            }
        }
        if (animating) postInvalidateOnAnimation();
    }
}
