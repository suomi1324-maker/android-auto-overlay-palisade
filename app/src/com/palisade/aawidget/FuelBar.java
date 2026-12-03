package com.palisade.aawidget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * 연료 막대. 폭은 스스로 정하지 않고(0) 부모가 정한 폭에 맞춥니다.
 * 예전에는 LinearLayout + weight 로 그렸는데, 가득(100%)일 때 빈 View 가 남는 폭을 모두 차지해
 * 상태 창이 화면 전체 폭으로 커졌습니다.
 */
public class FuelBar extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private float fraction;

    public FuelBar(Context c) {
        super(c);
        track.setColor(0x33FFFFFF);
        fill.setColor(0xFF38BDF8);
    }

    public void set(float fraction, int color) {
        this.fraction = Math.max(0f, Math.min(1f, fraction));
        fill.setColor(color);
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(resolveSize(0, w), resolveSize(0, h));
    }

    @Override
    protected void onDraw(Canvas c) {
        float rad = getHeight() / 2f;
        r.set(0, 0, getWidth(), getHeight());
        c.drawRoundRect(r, rad, rad, track);
        if (fraction > 0) {
            r.set(0, 0, getWidth() * fraction, getHeight());
            c.drawRoundRect(r, rad, rad, fill);
        }
    }
}
