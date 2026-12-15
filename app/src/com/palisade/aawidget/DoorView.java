package com.palisade.aawidget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/**
 * 1.3.2: 문·트렁크·보닛 열림 팝업. 차를 위에서 본 그림에 열린 곳만 바깥으로 벌려 그립니다.
 * 주행 중 = 빨강, P = 주황. 크기는 590x300 (k 배).
 */
final class DoorView extends View {
    static final int RED = 0xFFFF4D4F, AMBER = 0xFFFFB547;
    private boolean[] open = new boolean[6];
    private boolean driving;
    private String sub = "";
    private final float k;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    DoorView(Context c, float k) {
        super(c);
        this.k = k;
    }

    void set(boolean[] open, boolean driving, String sub) {
        this.open = open.clone();
        this.driving = driving;
        this.sub = sub == null ? "" : sub;
        invalidate();
    }

    static int count(boolean[] o) {
        int n = 0;
        for (boolean b : o) if (b) n++;
        return n;
    }

    static String title(boolean[] o) {
        int n = count(o);
        if (n > 1) return (o[4] || o[5] ? "" : "문 ") + n + "곳 열림";
        for (int i = 0; i < 6; i++) {
            if (!o[i]) continue;
            if (i == 4) return "트렁크 열림";
            if (i == 5) return "보닛 열림";
            return VehicleState.DOOR_NAMES[i] + " 문 열림";
        }
        return "";
    }

    static String list(boolean[] o) {
        if (count(o) < 2) return null;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            if (!o[i]) continue;
            if (b.length() > 0) b.append(" · ");
            b.append(VehicleState.DOOR_NAMES[i]);
        }
        return b.toString();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(Math.round(590 * k), Math.round(300 * k));
    }

    private float u(float v) {
        return v * k;
    }

    @Override
    protected void onDraw(Canvas c) {
        int col = driving ? RED : AMBER;
        float W = getWidth(), H = getHeight(), r = u(26);
        RectF box = new RectF(0, 0, W, H);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF); // 그라디언트는 Paint 알파를 곱함
        p.setPathEffect(null);
        p.setShader(new LinearGradient(0, 0, W, H, 0xF51C2028, 0xF50A0C10, Shader.TileMode.CLAMP));
        c.drawRoundRect(box, r, r, p);
        int glow = (col & 0x00FFFFFF) | (driving ? 0x38000000 : 0x2E000000);
        p.setShader(new RadialGradient(W * 0.2f, H * 1.1f, W * 0.7f, glow, 0, Shader.TileMode.CLAMP));
        c.drawRoundRect(box, r, r, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1, u(1)));
        p.setColor(0x12FFFFFF);
        c.drawRoundRect(box, r, r, p);

        // 차 (위에서 본 모습, 앞이 위). 기준 좌표 = 목업의 220x320 viewBox 를 높이 250 에 맞춤.
        float s = u(250) / 320f, ox = u(6) - 40 * s, oy = (H - 320 * s) / 2 + 10 * s;
        int dim = 0x59F5F7FA;
        p.setColor(dim);
        p.setStrokeWidth(Math.max(1, 1.6f * s));
        Path b = new Path();
        b.moveTo(ox + 108 * s, oy + 40 * s);
        b.quadTo(ox + 150 * s, oy + 22 * s, ox + 192 * s, oy + 40 * s);
        b.lineTo(ox + 200 * s, oy + 70 * s);
        b.lineTo(ox + 202 * s, oy + 250 * s);
        b.quadTo(ox + 200 * s, oy + 272 * s, ox + 180 * s, oy + 276 * s);
        b.lineTo(ox + 120 * s, oy + 276 * s);
        b.quadTo(ox + 100 * s, oy + 272 * s, ox + 98 * s, oy + 250 * s);
        b.lineTo(ox + 100 * s, oy + 70 * s);
        b.close();
        c.drawPath(b, p);
        Path ws = new Path();
        ws.moveTo(ox + 114 * s, oy + 86 * s);
        ws.quadTo(ox + 150 * s, oy + 74 * s, ox + 186 * s, oy + 86 * s);
        ws.lineTo(ox + 182 * s, oy + 112 * s);
        ws.quadTo(ox + 150 * s, oy + 104 * s, ox + 118 * s, oy + 112 * s);
        ws.close();
        c.drawPath(ws, p);
        Path rw = new Path();
        rw.moveTo(ox + 120 * s, oy + 232 * s);
        rw.quadTo(ox + 150 * s, oy + 238 * s, ox + 180 * s, oy + 232 * s);
        rw.lineTo(ox + 184 * s, oy + 252 * s);
        rw.quadTo(ox + 150 * s, oy + 260 * s, ox + 116 * s, oy + 252 * s);
        rw.close();
        c.drawPath(rw, p);
        c.drawLine(ox + 100 * s, oy + 168 * s, ox + 202 * s, oy + 168 * s, p);

        float[][] D = {{100, 118, -1}, {202, 118, 1}, {100, 170, -1}, {202, 170, 1}};
        for (int i = 0; i < 4; i++) {
            float x = ox + D[i][0] * s, y = oy + D[i][1] * s, d = D[i][2];
            if (open[i]) {
                p.setColor(col);
                p.setStrokeWidth(3.2f * s);
                p.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(x, y, x + d * 44 * s, y + 40 * s, p);
                p.setStrokeWidth(Math.max(1, s));
                p.setAlpha(150);
                p.setPathEffect(new DashPathEffect(new float[]{3 * s, 4 * s}, 0));
                RectF arc = new RectF(x - 60 * s, y - 10 * s, x + 60 * s, y + 110 * s);
                c.drawArc(arc, d < 0 ? 130 : 0, 50, false, p);
                p.setPathEffect(null);
                p.setAlpha(255);
            } else {
                p.setColor(dim);
                p.setStrokeWidth(Math.max(1, 1.6f * s));
                c.drawLine(x, y, x, y + 48 * s, p);
            }
        }
        p.setColor(col);
        p.setStrokeWidth(3 * s);
        p.setStrokeJoin(Paint.Join.ROUND);
        if (open[4]) {
            Path t = new Path();
            t.moveTo(ox + 116 * s, oy + 276 * s);
            t.lineTo(ox + 184 * s, oy + 276 * s);
            t.lineTo(ox + 178 * s, oy + 300 * s);
            t.lineTo(ox + 122 * s, oy + 300 * s);
            t.close();
            c.drawPath(t, p);
        }
        if (open[5]) {
            Path t = new Path();
            t.moveTo(ox + 112 * s, oy + 40 * s);
            t.quadTo(ox + 150 * s, oy + 22 * s, ox + 188 * s, oy + 40 * s);
            t.lineTo(ox + 184 * s, oy + 10 * s);
            t.quadTo(ox + 150 * s, oy, ox + 116 * s, oy + 10 * s);
            t.close();
            c.drawPath(t, p);
        }

        // 글자
        float tx = u(270);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        p.setColor(col);
        p.setTextSize(u(40));
        String t = title(open);
        String l = list(open);
        float ty = H / 2 - u(l != null ? 18 : 4);
        c.drawText(t, tx, ty, p);
        p.setColor(0x99F5F7FA);
        p.setTextSize(u(21));
        float y2 = ty + u(42);
        if (l != null) {
            c.drawText(l, tx, y2, p);
            y2 += u(32);
        }
        c.drawText(sub, tx, y2, p);
        p.setColor(0x66F5F7FA);
        p.setTextSize(u(15));
        String tag = driving ? "주행 중" : "P";
        c.drawText(tag, W - u(22) - p.measureText(tag), u(34), p);
    }
}
