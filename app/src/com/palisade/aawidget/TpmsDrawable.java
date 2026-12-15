package com.palisade.aawidget;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

/** 1.3.0: TPMS cell like the cluster screen: car seen from above, pressure beside each wheel, low wheels in amber. */
final class TpmsDrawable extends Drawable {
    static final double LOW_PSI = 30;
    private final double[] v; // FL, FR, RL, RR
    private final float tp; // widget text size in px; labels are sized from it, not from the car
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final int LOW = 0xFFFF9F1C;
    private final int W, LINE, FAINT, MUTED, TIRE; // 1.3.6: follow the widget theme's text colour

    TpmsDrawable(double[] v, float textPx, int themeColor) {
        this.v = v;
        this.tp = textPx;
        int rgb = themeColor & 0xFFFFFF;
        W = 0xFF000000 | rgb;
        LINE = 0xB3000000 | rgb;
        FAINT = 0x59000000 | rgb;
        MUTED = 0x99000000 | rgb;
        TIRE = 0x8C000000 | rgb;
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        float k = Math.min(b.height() / 170f, b.width() / 260f);
        float cx = b.exactCenterX(), top = b.exactCenterY() - 85 * k;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        // body
        Path body = new Path();
        body.moveTo(cx - 26 * k, top + 30 * k);
        body.quadTo(cx - 28 * k, top + 14 * k, cx, top + 12 * k);
        body.quadTo(cx + 28 * k, top + 14 * k, cx + 26 * k, top + 30 * k);
        body.lineTo(cx + 27 * k, top + 140 * k);
        body.quadTo(cx + 26 * k, top + 156 * k, cx, top + 157 * k);
        body.quadTo(cx - 26 * k, top + 156 * k, cx - 27 * k, top + 140 * k);
        body.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x0AFFFFFF);
        c.drawPath(body, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1, 1.5f * k));
        p.setColor(LINE);
        c.drawPath(body, p);
        p.setStrokeWidth(Math.max(1, 1.2f * k));
        p.setColor(FAINT);
        Path ws = new Path();
        ws.moveTo(cx - 20 * k, top + 50 * k);
        ws.quadTo(cx, top + 42 * k, cx + 20 * k, top + 50 * k);
        ws.lineTo(cx + 18 * k, top + 62 * k);
        ws.quadTo(cx, top + 57 * k, cx - 18 * k, top + 62 * k);
        ws.close();
        c.drawPath(ws, p);
        Path rw = new Path();
        rw.moveTo(cx - 18 * k, top + 122 * k);
        rw.quadTo(cx, top + 127 * k, cx + 18 * k, top + 122 * k);
        rw.lineTo(cx + 20 * k, top + 132 * k);
        rw.quadTo(cx, top + 138 * k, cx - 20 * k, top + 132 * k);
        rw.close();
        c.drawPath(rw, p);
        float[][] pos = {{-30, 48}, {30, 48}, {-30, 122}, {30, 122}};
        Typeface thin = Typeface.DEFAULT_BOLD;
        for (int i = 0; i < 4; i++) {
            boolean low = v[i] > 0 && v[i] < LOW_PSI;
            float tx = cx + pos[i][0] * k, ty = top + pos[i][1] * k;
            RectF tr = new RectF(tx - 5 * k, ty - 14 * k, tx + 5 * k, ty + 14 * k);
            if (low) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0x40FF9F1C);
                c.drawRoundRect(tr, 4 * k, 4 * k, p);
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1, 1.6f * k));
            p.setColor(low ? LOW : TIRE);
            c.drawRoundRect(tr, 4 * k, 4 * k, p);
            boolean left = i % 2 == 0;
            float lx = cx + (left ? -40 : 40) * k;
            p.setStyle(Paint.Style.FILL);
            p.setTypeface(thin);
            p.setTextSize(tp * 1.35f);
            p.setTextAlign(left ? Paint.Align.RIGHT : Paint.Align.LEFT);
            p.setColor(low ? LOW : W);
            c.drawText(String.valueOf(Math.round(v[i])), lx, ty + tp * 0.48f, p);
            if (low) {
                p.setTypeface(Typeface.DEFAULT_BOLD);
                p.setTextSize(tp * 0.6f);
                c.drawText(I18n.tw("저압"), lx, ty - tp * 0.62f, p);
            }
        }
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextSize(tp * 0.6f);
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(MUTED);
        c.drawText("psi", cx, top + 85 * k + tp * 0.2f, p);
    }

    @Override
    public void setAlpha(int a) {
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
