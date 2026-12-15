package com.palisade.aawidget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/**
 * 1.2.9: cluster-style turn indicator icons. kind 0 = left arrow, 1 = right arrow, 2 = hazard triangle.
 * lit = drawn in colour, otherwise a faint outline (the blink "off" phase).
 */
final class TurnIcon extends View {
    final int kind;
    final float k;
    boolean lit = true;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    TurnIcon(Context c, int kind, float k) {
        super(c);
        this.kind = kind;
        this.k = k;
    }

    void setLit(boolean on) {
        if (lit == on) return;
        lit = on;
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(Math.round(96 * k), Math.round(80 * k));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        Path path = new Path();
        if (kind == 2) { // hazard: red triangle with an inner triangle
            float cx = w / 2, top = h * 0.08f, bot = h * 0.92f, half = (bot - top) * 0.62f;
            path.moveTo(cx, top);
            path.lineTo(cx + half, bot);
            path.lineTo(cx - half, bot);
            path.close();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(2, 7 * k));
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setColor(lit ? 0xFFEF4444 : 0x33FFFFFF);
            c.drawPath(path, p);
            Path in = new Path();
            float it = top + (bot - top) * 0.38f, ib = bot - (bot - top) * 0.14f, ih = (ib - it) * 0.62f;
            in.moveTo(cx, it);
            in.lineTo(cx + ih, ib);
            in.lineTo(cx - ih, ib);
            in.close();
            p.setStrokeWidth(Math.max(2, 5 * k));
            c.drawPath(in, p);
            return;
        }
        // arrow: head triangle + shaft, pointing left (kind 0) or right (kind 1)
        float mid = h / 2, headW = w * 0.48f, shaftH = h * 0.36f;
        if (kind == 0) {
            path.moveTo(0, mid);
            path.lineTo(headW, 0);
            path.lineTo(headW, mid - shaftH / 2);
            path.lineTo(w, mid - shaftH / 2);
            path.lineTo(w, mid + shaftH / 2);
            path.lineTo(headW, mid + shaftH / 2);
            path.lineTo(headW, h);
        } else {
            path.moveTo(w, mid);
            path.lineTo(w - headW, 0);
            path.lineTo(w - headW, mid - shaftH / 2);
            path.lineTo(0, mid - shaftH / 2);
            path.lineTo(0, mid + shaftH / 2);
            path.lineTo(w - headW, mid + shaftH / 2);
            path.lineTo(w - headW, h);
        }
        path.close();
        if (lit) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF22C55E);
        } else {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(2, 3 * k));
            p.setColor(0x33FFFFFF);
        }
        c.drawPath(path, p);
    }
}
