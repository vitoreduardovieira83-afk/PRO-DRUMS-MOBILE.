package com.prodrums.mobile;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Ícones da barra, desenhados em uma grade de 24 x 24. */
final class Icon extends Drawable {
    static final int KIT = 0, TEMPO = 1, REC = 2, PLAY = 3, STOP = 4, TRACKS = 5, MIXER = 6, SETTINGS = 7;
    private final int type, size;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    Icon(int type, int color, int size) {
        this.type = type;
        this.size = size;
        p.setColor(color);
        p.setStrokeWidth(2);
        p.setStrokeCap(Paint.Cap.ROUND);
        setBounds(0, 0, size, size);
    }

    @Override public void draw(Canvas c) {
        c.save();
        c.scale(size / 24f, size / 24f);
        p.setStyle(Paint.Style.STROKE);
        switch (type) {
            case KIT:
                c.drawOval(new RectF(4, 6, 20, 12), p);
                c.drawLine(4, 9, 4, 18, p);
                c.drawLine(20, 9, 20, 18, p);
                c.drawArc(new RectF(4, 15, 20, 21), 0, 180, false, p);
                break;
            case TEMPO: {
                Path body = new Path();
                body.moveTo(9, 3); body.lineTo(15, 3); body.lineTo(19, 21); body.lineTo(5, 21); body.close();
                c.drawPath(body, p);
                c.drawLine(12, 16, 17, 7, p);
                break;
            }
            case REC:
                c.drawCircle(12, 12, 9, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(12, 12, 5, p);
                break;
            case PLAY: {
                p.setStyle(Paint.Style.FILL);
                Path t = new Path();
                t.moveTo(7, 4); t.lineTo(20, 12); t.lineTo(7, 20); t.close();
                c.drawPath(t, p);
                break;
            }
            case STOP:
                p.setStyle(Paint.Style.FILL);
                c.drawRoundRect(new RectF(6, 6, 18, 18), 2, 2, p);
                break;
            case TRACKS:
                c.drawLine(3, 6, 15, 6, p);
                c.drawLine(8, 12, 21, 12, p);
                c.drawLine(5, 18, 17, 18, p);
                break;
            case MIXER:
                for (int i = 0; i < 3; i++) {
                    float x = 5 + 7 * i, knob = i == 1 ? 8 : 15;
                    p.setStyle(Paint.Style.STROKE);
                    c.drawLine(x, 3, x, 21, p);
                    p.setStyle(Paint.Style.FILL);
                    c.drawCircle(x, knob, 3, p);
                }
                break;
            default:
                c.drawCircle(12, 12, 3.5f, p);
                c.drawCircle(12, 12, 7, p);
                for (int i = 0; i < 8; i++) {
                    c.drawLine(12, 2.5f, 12, 5, p);
                    c.rotate(45, 12, 12);
                }
        }
        c.restore();
    }

    @Override public int getIntrinsicWidth() { return size; }
    @Override public int getIntrinsicHeight() { return size; }
    @Override public void setAlpha(int a) { p.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
