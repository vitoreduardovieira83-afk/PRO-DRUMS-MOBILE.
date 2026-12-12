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
        {.53f, .855f, .22f}, {.50f, .515f, .19f}, {.34f, .303f, .16f}, {.67f, .303f, .16f}, {.81f, .686f, .18f},
        {.16f, .490f, .155f}, {.16f, .680f, .155f}, {.16f, .875f, .14f}, {.19f, .100f, .18f},
        {.81f, .100f, .18f}, {.845f, .478f, .160f}, {.50f, .080f, .11f}};
    private static final float[][] LANDSCAPE = {
        {.57f, .72f, .25f}, {.34f, .58f, .21f}, {.39f, .21f, .18f}, {.58f, .21f, .18f}, {.895f, .78f, .19f},
        {.085f, .50f, .165f}, {.09f, .84f, .16f}, {.26f, .88f, .12f}, {.175f, .20f, .19f},
        {.905f, .17f, .17f}, {.775f, .45f, .19f}, {.745f, .12f, .11f}};

    private final Config cfg;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[][] pos = new float[Pads.COUNT][3];  // pixels
    private final long[] hitAt = new long[Pads.COUNT];
    private final Shader[] shaders = new Shader[Pads.COUNT];
    private int pedalPointer = -1, dragPointer = -1;
    boolean editing;
    int selected = -1;

    DrumView(Context c, Config cfg) {
        super(c);
        this.cfg = cfg;
        setHapticFeedbackEnabled(false);
        setSoundEffectsEnabled(false);
    }

    private String key() { return getWidth() > getHeight() ? "land." : "port."; }

    private float unit() {
        float w = getWidth(), h = getHeight();
        return w > h ? Math.min(h, w / 2f) : Math.min(w, h / 1.75f);
    }

    void relayout() {
        if (getWidth() == 0) return;
        float[][] def = getWidth() > getHeight() ? LANDSCAPE : PORTRAIT;
        for (int i = 0; i < Pads.COUNT; i++) {
            String k = key() + i;
            pos[i][0] = cfg.get(k + ".x", def[i][0]) * getWidth();
            pos[i][1] = cfg.get(k + ".y", def[i][1]) * getHeight();
            pos[i][2] = cfg.get(k + ".r", def[i][2]) * unit();
            // Nenhuma peça fica cortada pela borda.
            float r = pos[i][2];
            pos[i][0] = Math.max(r, Math.min(getWidth() - r, pos[i][0]));
            pos[i][1] = Math.max(r, Math.min(getHeight() - r, pos[i][1]));
            shaders[i] = shader(i);
        }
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

    private static boolean isCymbal(int p) { return p >= Pads.HH_OPEN && p != Pads.HH_PEDAL; }

    private Shader shader(int i) {
        float x = pos[i][0], y = pos[i][1], r = Math.max(1, pos[i][2]);
        if (isCymbal(i))
            return new RadialGradient(x - r * .3f, y - r * .35f, r * 1.5f,
                    new int[]{0xFFF1D58A, 0xFFB8893A, 0xFF5E431B}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP);
        return new RadialGradient(x - r * .25f, y - r * .3f, r * 1.4f,
                new int[]{0xFF50555F, 0xFF2A2E36, 0xFF15171C}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP);
    }

    void flash(int slot) {
        hitAt[Pads.padOfSlot(slot)] = SystemClock.uptimeMillis();
        postInvalidateOnAnimation();
    }

    float[] center(int pad) { return new float[]{pos[pad][0], pos[pad][1], pos[pad][2]}; }

    // ---------------------------------------------------------------- toque
    private int padAt(float x, float y) {
        int best = -1;
        float bestD = 1.15f;
        for (int i = 0; i < Pads.COUNT; i++) {
            float d = (float) Math.hypot(x - pos[i][0], y - pos[i][1]) / pos[i][2];
            if (d < bestD) { bestD = d; best = i; }
        }
        return best;
    }

    private void hit(MotionEvent e, int index) {
        float x = e.getX(index), y = e.getY(index);
        int pad = padAt(x, y);
        if (pad < 0) return;
        float d = (float) Math.hypot(x - pos[pad][0], y - pos[pad][1]) / pos[pad][2];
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
            slot = y < pos[pad][1] ? Pads.S_RIM : Pads.S_SIDE;
            v = .85f;
        } else if (pad == Pads.HH_OPEN) {
            if (pedalPointer >= 0) slot = Pads.S_HHC;
            else if (d > .75f) { slot = Pads.S_HHH; v = .8f; }
        } else if (pad == Pads.HH_PEDAL) {
            pedalPointer = e.getPointerId(index);
        }
        Engine.trigger(slot, v);
        hitAt[pad] = SystemClock.uptimeMillis();
        postInvalidateOnAnimation();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked(), i = e.getActionIndex(), id = e.getPointerId(i);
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
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                pedalPointer = -1;
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if (id == pedalPointer) pedalPointer = -1;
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
                shaders[selected] = shader(selected);
            }
        } else if (action == MotionEvent.ACTION_UP && selected >= 0) {
            cfg.put(key() + selected + ".x", pos[selected][0] / getWidth());
            cfg.put(key() + selected + ".y", pos[selected][1] / getHeight());
        }
        invalidate();
        return true;
    }

    // ---------------------------------------------------------------- desenho
    @Override protected void onDraw(Canvas c) {
        c.drawColor(0xFF0B0C0F);
        long now = SystemClock.uptimeMillis();
        boolean animating = false;
        for (int i = 0; i < Pads.COUNT; i++) {
            float x = pos[i][0], y = pos[i][1], r = pos[i][2];
            float glow = Math.max(0, 1 - (now - hitAt[i]) / 160f);
            animating |= glow > 0;
            paint.setStyle(Paint.Style.FILL);
            if (!isCymbal(i)) {  // aro cromado
                paint.setColor(0xFF9AA0AA);
                c.drawCircle(x, y, r, paint);
                paint.setColor(0xFF23262D);
                c.drawCircle(x, y, r * .95f, paint);
            }
            paint.setShader(shaders[i]);
            c.drawCircle(x, y, isCymbal(i) ? r : r * .88f, paint);
            paint.setShader(null);

            paint.setStyle(Paint.Style.STROKE);
            if (isCymbal(i)) {
                paint.setStrokeWidth(1);
                paint.setColor(0x40000000);
                for (float k = .35f; k < .98f; k += .09f) c.drawCircle(x, y, r * k, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(i == Pads.BELL ? 0xFFE8CB7D : 0xFF9C7430);
                c.drawCircle(x, y, r * (i == Pads.BELL ? .5f : .2f), paint);
                paint.setColor(0xFF15171C);
                c.drawCircle(x, y, r * .05f, paint);
            } else {
                paint.setStrokeWidth(r * .05f);
                paint.setColor(0xFF6E747F);
                for (int k = 0; k < 8; k++) {
                    double a = Math.PI * (2 * k + 1) / 8;
                    float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
                    c.drawLine(x + cos * r * .9f, y + sin * r * .9f, x + cos * r, y + sin * r, paint);
                }
                if (i == Pads.SNARE) {  // limite da zona de aro
                    paint.setStrokeWidth(2);
                    paint.setColor(0x55FF5A36);
                    c.drawCircle(x, y, r * .80f, paint);
                }
            }
            if (glow > 0 || (editing && selected == i)) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(r * .08f);
                paint.setColor(0xFFFF5A36);
                if (!editing) paint.setAlpha((int) (255 * glow));
                c.drawCircle(x, y, r, paint);
                paint.setAlpha(255);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(Math.max(18, r * .17f));
            paint.setColor(isCymbal(i) ? 0xFF1A1205 : 0xFFE6E8EC);
            c.drawText(Pads.NAMES[i], x, y + r * (i == Pads.BELL ? .1f : .55f), paint);
        }
        if (animating) postInvalidateOnAnimation();
    }
}
