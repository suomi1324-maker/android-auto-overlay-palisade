package com.palisade.aawidget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

/** 1.4.0 digital theme: thin trend line of a value's recent samples (fuel economy etc.), ending in a dot. */
public class SparkView extends View {
    private float[] pts = new float[0];
    private int color = 0xFF3DA9FF;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    public SparkView(Context c) {
        super(c);
    }

    void set(java.util.List<Float> samples, int color) {
        float[] a = new float[samples.size()];
        for (int i = 0; i < a.length; i++) a[i] = samples.get(i);
        this.pts = a;
        this.color = color;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (pts.length < 2 || w <= 0 || h <= 0) return;
        float mn = Float.MAX_VALUE, mx = -Float.MAX_VALUE;
        for (float v : pts) {
            mn = Math.min(mn, v);
            mx = Math.max(mx, v);
        }
        if (mx - mn < 1e-3f) {
            mx += 0.5f;
            mn -= 0.5f;
        }
        float pad = Math.max(2, h * 0.15f), sw = Math.max(1.5f, h * 0.09f);
        Path path = new Path();
        for (int i = 0; i < pts.length; i++) {
            float x = pad + (w - 2 * pad) * i / (pts.length - 1);
            float y = h - pad - (h - 2 * pad) * (pts[i] - mn) / (mx - mn);
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(sw);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0xFFFFFFFF);
        p.setShader(new LinearGradient(0, 0, w, 0, color & 0x00FFFFFF, color, Shader.TileMode.CLAMP));
        c.drawPath(path, p);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        float ly = h - pad - (h - 2 * pad) * (pts[pts.length - 1] - mn) / (mx - mn);
        c.drawCircle(w - pad, ly, sw * 1.4f, p);
    }
}
