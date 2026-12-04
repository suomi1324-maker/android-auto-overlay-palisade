package com.palisade.aawidget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * 경고 팝업의 노란 삼각형 ⚠ 아이콘을 직접 그립니다. 헤드유닛(안드로이드 4.4)에서는 ⚠ 글자가 아주 크면
 * 그려지지 않아서(배경과 경고 글만 보임, 실차 0.2.6) 글꼴에 기대지 않습니다.
 */
public class WarnIcon extends View {
    private final Paint yellow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tri = new Path();
    private final RectF r = new RectF();
    private final int size;

    public WarnIcon(Context c, int size) {
        super(c);
        this.size = size;
        yellow.setColor(0xFFFACC15);
        yellow.setStyle(Paint.Style.FILL_AND_STROKE);
        yellow.setStrokeJoin(Paint.Join.ROUND);
        dark.setColor(0xFF000000);
        // 큰 도형도 확실히 그려지게 소프트웨어로 그립니다.
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(size, Math.round(size * 0.9f));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float pad = w * 0.06f;
        yellow.setStrokeWidth(pad);
        tri.reset();
        tri.moveTo(w / 2f, pad);
        tri.lineTo(w - pad, h - pad);
        tri.lineTo(pad, h - pad);
        tri.close();
        c.drawPath(tri, yellow);
        // 느낌표: 막대와 점
        float bw = w * 0.09f;
        float cx = w / 2f;
        r.set(cx - bw / 2f, h * 0.32f, cx + bw / 2f, h * 0.70f);
        c.drawRoundRect(r, bw / 2f, bw / 2f, dark);
        c.drawCircle(cx, h * 0.80f, bw * 0.6f, dark);
    }
}
