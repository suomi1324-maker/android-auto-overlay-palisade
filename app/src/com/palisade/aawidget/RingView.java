package com.palisade.aawidget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** 링 게이지 테마의 고리. 비율을 모르면(-1) 빈 고리만 그립니다. */
public class RingView extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private float fraction = -1;

    public RingView(Context c, float stroke, int trackColor) {
        super(c);
        for (Paint p : new Paint[]{track, fill}) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(stroke);
        }
        track.setColor(trackColor);
        fill.setStrokeCap(Paint.Cap.ROUND);
    }

    public void set(float fraction, int color) {
        if (fraction == this.fraction && fill.getColor() == color) return;
        this.fraction = fraction;
        fill.setColor(color);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float h = track.getStrokeWidth() / 2f;
        r.set(h, h, getWidth() - h, getHeight() - h);
        c.drawArc(r, 0, 360, false, track);
        if (fraction > 0) c.drawArc(r, -90, 360 * fraction, false, fill);
    }
}
