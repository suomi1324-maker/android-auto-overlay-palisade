package com.palisade.aawidget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import java.util.Locale;

/**
 * 단속 카메라·구간단속 팝업 (1.0.3). 큰 위젯 칸에 넣으면 잘려서 따로 띄웁니다.
 * 카메라 앞:  [표지판 70] / 230m
 * 구간 안:   구간단속 / 평균 94 (제한보다 높으면 주황) / [표지판 90] / 남은 8.8km
 * 그림 파일 없이 직접 그립니다. 기준 크기 160 × 250 (구간) 또는 160 × 168 (카메라) 에 k 를 곱합니다.
 */
final class CameraPopView extends View {

    static final float W = 160f, H_SECTION = 250f, H_CAMERA = 168f;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float k;
    private final int alpha;
    int limit = -1, dist = -1, avg = 0;

    CameraPopView(Context c, float k, int alpha) {
        super(c);
        this.k = k;
        this.alpha = alpha;
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    boolean section() {
        return avg > 0;
    }

    /** 값을 넣습니다. 모양(구간/카메라)이 바뀌면 true: 창 크기를 다시 정해야 함. */
    boolean set(VehicleState s) {
        Integer l = s.i("navLimit"), d = s.i("navDist"), a = s.i("navAvg");
        boolean was = section();
        limit = l == null ? -1 : l;
        dist = d == null ? -1 : d;
        avg = a == null ? 0 : a;
        invalidate();
        return was != section();
    }

    int wantW() {
        return Math.round(W * k);
    }

    int wantH() {
        return Math.round((section() ? H_SECTION : H_CAMERA) * k);
    }

    @Override
    protected void onMeasure(int ws, int hs) {
        setMeasuredDimension(wantW(), wantH());
    }

    @Override
    protected void onDraw(Canvas c) {
        c.save();
        c.scale(k, k);
        float h = section() ? H_SECTION : H_CAMERA;
        // 바탕: 어두운 둥근 판
        p.setStyle(Paint.Style.FILL);
        p.setColor(((Math.max(40, alpha) * 255 / 100) << 24) | 0x0F172A);
        r.set(1, 1, W - 1, h - 1);
        c.drawRoundRect(r, 18, 18, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2);
        p.setColor(0x9938BDF8);
        c.drawRoundRect(r, 18, 18, p);
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        float y = 12;
        if (section()) {
            // 파란 "구간단속" 표시
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextSize(17);
            String b = I18n.tw("구간단속");
            float bw = p.measureText(b) + 18;
            p.setColor(0xFF2563EB);
            r.set(W / 2 - bw / 2, y, W / 2 + bw / 2, y + 26);
            c.drawRoundRect(r, 6, 6, p);
            p.setColor(0xFFFFFFFF);
            c.drawText(b, W / 2, y + 19, p);
            y += 34;
            // 평균 속도
            boolean over = limit > 0 && avg > limit;
            p.setColor(0xB3FFFFFF);
            p.setTextSize(15);
            c.drawText(I18n.tw("평균 ").trim(), W / 2, y + 14, p);
            p.setColor(over ? 0xFFF59E0B : 0xFFFACC15);
            p.setTextSize(34);
            c.drawText(String.valueOf(avg), W / 2, y + 48, p);
            y += 58;
        } else {
            y += 4;
        }
        // 제한속도 표지판: 흰 바탕, 빨간 테
        float cx = W / 2, rad = 50, cy = y + rad;
        p.setColor(0xFFFFFFFF);
        c.drawCircle(cx, cy, rad, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(11);
        p.setColor(0xFFE11D2E);
        c.drawCircle(cx, cy, rad - 5.5f, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF111111);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        String n = limit > 0 ? String.valueOf(limit) : "--";
        p.setTextSize(n.length() > 2 ? 34 : 42);
        Paint.FontMetrics fm = p.getFontMetrics();
        c.drawText(n, cx, cy - (fm.ascent + fm.descent) / 2, p);
        y = cy + rad + 8;
        // 거리 (빨간 칸)
        if (dist >= 0) {
            String d = (section() ? I18n.tw("남은 ") : "") + (dist < 1000 ? dist + "m" : String.format(Locale.US, "%.1fkm", dist / 1000.0));
            p.setTextSize(section() ? 22 : 26);
            float dw = Math.min(W - 16, p.measureText(d) + 20);
            p.setColor(0xFFDC2626);
            r.set(cx - dw / 2, y, cx + dw / 2, y + 34);
            c.drawRoundRect(r, 8, 8, p);
            p.setColor(0xFFFFFFFF);
            fm = p.getFontMetrics();
            c.drawText(d, cx, y + 17 - (fm.ascent + fm.descent) / 2, p);
        }
        c.restore();
    }
}
