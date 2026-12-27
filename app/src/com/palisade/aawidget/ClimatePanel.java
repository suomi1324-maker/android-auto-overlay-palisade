package com.palisade.aawidget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.3.0: touchable climate panel (personal builds). Drawn on one canvas so it looks the same at any size:
 * thin large temperatures, line icons, seat control with heat above / vent below, fan − / +, and text toggles.
 * Layout 0 = band, 1 = half screen, 2 = full screen. Taps call {@link Listener#onAction(String)}.
 */
final class ClimatePanel extends View {

    interface Listener {
        void onAction(String key);
    }

    static final class Data {
        Double drT, psT;
        boolean dual;
        Integer fan, mode, intake;
        boolean auto, ac, sync, steer, defrost;
        int seatDrv = 2, seatAst = 2; // 2 off, 3..5 vent 1..3, 6..8 heat 1..3
        boolean drvOpt = true, astOpt = true;
        /** 1.5.1: 핸들 열선 (null = 차에서 아직 안 옴), 시트·핸들 자동 (null = 차가 지원한다고 알려 주지 않음). */
        Boolean steerHeat, seatAuto;
        String toast, hl;
        boolean controls;
    }

    static final int W_TXT = 0xFFF5F7FA, MUTED = 0x6BF5F7FA, WARM = 0xFFFF7A45, COOL = 0xFF4DA3FF, GOLD = 0xFFFFC46B;

    private Data d = new Data();
    private final int layout;
    private final float scale;
    private Listener listener;
    private final List<Object[]> hits = new ArrayList<Object[]>();
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface thin, light, medium;
    private String pressed;

    ClimatePanel(Context c, int layout, float scale) {
        super(c);
        this.layout = layout;
        this.scale = scale;
        thin = Typeface.create("sans-serif-thin", Typeface.NORMAL);
        light = Typeface.create("sans-serif-light", Typeface.NORMAL);
        medium = Typeface.create("sans-serif", Typeface.NORMAL);
    }

    void setListener(Listener l) {
        listener = l;
    }

    void setData(Data x) {
        d = x;
        invalidate();
    }

    static int seatHeat(int st) {
        return st >= 6 && st <= 8 ? st - 5 : 0;
    }

    static int seatVent(int st) {
        return st >= 3 && st <= 5 ? st - 2 : 0;
    }

    /** One step up the scale vent3 … vent1, off, heat1 … heat3. */
    static int seatUp(int st) {
        int pos = seatPos(st);
        return seatFromPos(Math.min(3, pos + 1));
    }

    static int seatDown(int st) {
        int pos = seatPos(st);
        return seatFromPos(Math.max(-3, pos - 1));
    }

    private static int seatPos(int st) {
        if (st >= 6 && st <= 8) return st - 5;
        if (st >= 3 && st <= 5) return -(st - 2);
        return 0;
    }

    private static int seatFromPos(int pos) {
        if (pos > 0) return pos + 5;
        if (pos < 0) return -pos + 2;
        return 2;
    }

    private float u; // design unit

    @Override
    protected void onDraw(Canvas c) {
        hits.clear();
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        u = (layout == 0 ? h / 150f : layout == 1 ? Math.min(h / 300f, w / 1100f) : Math.min(h / 420f, w / 1100f)) * scale;
        // background. 1.3.3: 그라디언트는 Paint 의 알파를 곱하므로 앞서 그린 색(투명일 수 있음)을 먼저 지웁니다.
        //   이게 빠져 다시 그릴 때 배경이 투명해져 지도 위에 글자만 뜨는 일이 있었습니다.
        p.setColor(0xFFFFFFFF);
        p.setAlpha(255);
        p.setPathEffect(null);
        p.setColor(0xFFFFFFFF);
        p.setShader(new LinearGradient(0, 0, 0, h, 0xD1090B0F, 0xF5040508, Shader.TileMode.CLAMP));
        p.setStyle(Paint.Style.FILL);
        float r = layout == 0 ? 28 * u : 0;
        c.drawRoundRect(new RectF(0, 0, w, h), r, r, p);
        p.setColor(0xFFFFFFFF);
        p.setShader(new RadialGradient(w / 2, h * 1.15f, w * 0.45f, 0x264DA3FF, 0x004DA3FF, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setColor(0xFFFFFFFF);
        p.setShader(new LinearGradient(w * 0.1f, 0, w * 0.9f, 0, new int[]{0x00FFFFFF, 0x73FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        c.drawRect(w * 0.1f, 0, w * 0.9f, Math.max(1, u), p);
        p.setShader(null);

        float cy = layout == 0 ? h * 0.5f : h * (d.toast != null || layout == 2 ? 0.48f : 0.44f);
        boolean band = layout == 0;
        if (layout == 2) cy = h * 0.47f;

        // close
        if (!band && d.controls) { // view-only panel can't be tapped, so no close button
            float cr = 15 * u, cx = w - 26 * u, ccy = 26 * u;
            p.setColor(0x0FFFFFFF);
            c.drawCircle(cx, ccy, cr, p);
            stroke(0x99F5F7FA, 1.5f);
            c.drawLine(cx - 4 * u, ccy - 4 * u, cx + 4 * u, ccy + 4 * u, p);
            c.drawLine(cx + 4 * u, ccy - 4 * u, cx - 4 * u, ccy + 4 * u, p);
            hit("close", cx - cr * 1.6f, ccy - cr * 1.6f, cx + cr * 1.6f, ccy + cr * 1.6f);
        }
        // toast
        if (d.toast != null) {
            p.setTypeface(medium);
            p.setTextSize(13 * u);
            float tw = p.measureText(d.toast) + 40 * u, th = 30 * u, tx = w / 2 - tw / 2, ty = band ? 6 * u : 14 * u;
            fill(0xEB14100A);
            c.drawRoundRect(new RectF(tx, ty, tx + tw, ty + th), th / 2, th / 2, p);
            stroke(0x59FFB040, 1);
            c.drawRoundRect(new RectF(tx, ty, tx + tw, ty + th), th / 2, th / 2, p);
            fill(0xFFFFB040);
            c.drawCircle(tx + 15 * u, ty + th / 2, 3 * u, p);
            text(c, d.toast, tx + 26 * u, ty + th / 2 + 4.5f * u, 13, medium, GOLD, Paint.Align.LEFT);
        }

        if (d.controls && !band) {
            controls(c, w, h);
            return;
        }
        float side = band ? 40 * u : 60 * u;
        // left zone: seat + temp
        float seatX = side + 30 * u;
        float tempX = seatX + (band ? 120 * u : 150 * u);
        float rSeatX = w - side - 30 * u, rTempX = rSeatX - (band ? 120 * u : 150 * u);
        // 1.3.8: seats are not shown (형: no heated/ventilated seats on the popup)
        tempX = seatX + 40 * u;
        rTempX = rSeatX - 40 * u;
        temp(c, tempX, cy, d.drT, "운전석", "temp");
        if (d.dual && !d.sync) temp(c, rTempX, cy, d.psT, "동승석", "pstemp");
        else temp(c, rTempX, cy, d.drT, d.sync ? "SYNC" : "동승석", "pstemp");

        // center row
        float mid = w / 2;
        float gap = band ? 70 * u : 90 * u;
        fan(c, mid, cy);
        icon(c, mid + gap * 1.9f, cy - 6 * u, "mode", true, modeName(d.mode), null);
        icon(c, mid + gap * 2.8f, cy - 6 * u, "intake", d.intake != null, d.intake == null ? "" : d.intake == 1 ? "내기" : "외기", null);

        // toggles
        float ty = band ? h - 18 * u : h - (layout == 2 ? 60 * u : 30 * u);
        String[] tl = {"AUTO", "A/C", "SYNC", "앞유리 김서림"};
        boolean[] on = {d.auto, d.ac, d.sync, d.defrost};
        String[] key = {null, "ac", null, "defrost"};
        float tg = band ? 120 * u : 150 * u, start = mid - tg * 1.5f;
        p.setColor(0xFFFFFFFF);
        p.setShader(new LinearGradient(w * 0.22f, 0, w * 0.78f, 0, new int[]{0x00FFFFFF, 0x1AFFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        if (!band) c.drawRect(w * 0.22f, ty - 34 * u, w * 0.78f, ty - 34 * u + Math.max(1, u * 0.8f), p);
        p.setShader(null);
        for (int i = 0; i < 4; i++) {
            float x = start + tg * i;
            boolean hl = key[i] != null && key[i].equals(d.hl);
            text(c, tl[i], x, ty - 10 * u, 13, medium, on[i] ? W_TXT : 0x52F5F7FA, Paint.Align.CENTER);
            fill(on[i] ? WARM : 0x1AFFFFFF);
            RectF bar = new RectF(x - 8 * u, ty - 2 * u, x + 8 * u, ty);
            c.drawRoundRect(bar, u, u, p);
            if (hl) glowRing(c, x, ty - 14 * u, 52 * u, 18 * u);
            if (key[i] != null && d.controls) hit(key[i], x - 60 * u, ty - 34 * u, x + 60 * u, ty + 10 * u);
        }
    }

    /** 1.5.1: 조작 화면. 온도(운전석)·풍량·바람 방향·AUTO·A/C·내기/외기·김서림·시트·핸들 자동·끄기. 동승석 온도·SYNC·핸들 열선은 보기만. */
    private void controls(Canvas c, float w, float h) {
        // 반 화면(300)·전체 화면(420) 기준 단위로 아래쪽 단추 두 줄을 먼저 놓고 남은 자리에 온도·풍량을 놓습니다.
        float bh = 50 * u, gap = 9 * u, x0 = Math.max(24 * u, w / 2 - 520 * u), x1 = w - x0;
        float y2 = h - 14 * u - bh, y1 = y2 - gap - bh;
        String[] ml = {"얼굴", "얼굴+발", "발", "발+앞유리", "앞유리"};
        float bw = (x1 - x0 - 4 * gap) / 5;
        for (int i = 0; i < 5; i++)
            button(c, x0 + i * (bw + gap), y1, bw, bh, ml[i], "mode" + (i + 1), d.mode != null && d.mode == i + 1, COOL);
        String[] tl = {"AUTO", "A/C", "내기", "외기", "앞유리 김서림", "시트·핸들 자동", "공조 끄기"};
        String[] tk = {"auto", "ac", "intake1", "intake0", "defrost", "seatauto", "off"};
        boolean[] on = {d.auto, d.ac, d.intake != null && d.intake == 1, d.intake != null && d.intake == 2, d.defrost, d.seatAuto != null && d.seatAuto, d.fan != null && d.fan == 0};
        bw = (x1 - x0 - 6 * gap) / 7;
        for (int i = 0; i < 7; i++)
            button(c, x0 + i * (bw + gap), y2, bw, bh, tl[i], tk[i], on[i], i == 2 || i == 3 ? COOL : WARM);

        float top = 48 * u, cy = top + (y1 - top) / 2, lx = x0 + 150 * u, rx = x1 - 150 * u, mid = w / 2;
        String t = tempText(d.drT);
        text(c, t, lx, cy + 14 * u, 62, thin, W_TXT, Paint.Align.CENTER);
        text(c, "운전석", lx, cy + 36 * u, 12, medium, MUTED, Paint.Align.CENTER);
        round(c, lx - 122 * u, cy, false, "temp-");
        round(c, lx + 122 * u, cy, true, "temp+");

        int lv = d.fan == null ? -1 : d.fan;
        text(c, lv < 0 ? "풍량 --" : lv == 0 ? "꺼짐" : lv == 10 ? "풍량 AUTO" : "풍량 " + (lv - 1), mid, cy - 14 * u, 28, light, W_TXT, Paint.Align.CENTER);
        float segW = 11 * u, sg = 5 * u, total = 8 * segW + 7 * sg, sx = mid - total / 2, sy = cy + 36 * u;
        for (int i = 0; i < 8; i++) {
            float hh = (12 + i * 3) * u;
            fill(lv - 1 > i && lv <= 9 ? COOL : 0x1FFFFFFF);
            c.drawRoundRect(new RectF(sx + i * (segW + sg), sy - hh, sx + i * (segW + sg) + segW, sy), 2 * u, 2 * u, p);
        }
        round(c, mid - 106 * u, cy + 16 * u, false, "fan-");
        round(c, mid + 106 * u, cy + 16 * u, true, "fan+");

        text(c, tempText(d.dual ? d.psT : d.drT), rx, cy + 4 * u, 44, thin, 0x8CF5F7FA, Paint.Align.CENTER);
        text(c, d.sync ? "동승석 · SYNC (보기만)" : "동승석 (보기만)", rx, cy + 25 * u, 12, medium, MUTED, Paint.Align.CENTER);
        boolean sh = d.steerHeat != null && d.steerHeat;
        text(c, "핸들열선 " + (d.steerHeat == null ? "--" : sh ? "켜짐" : "꺼짐"), rx, cy + 50 * u, 15, medium, sh ? WARM : MUTED, Paint.Align.CENTER);
    }

    private static String tempText(Double t) {
        if (t == null || t < 10 || t > 35) return "--";
        String s = VehicleState.trim(t);
        return (s.indexOf('.') < 0 ? s + ".0" : s) + "°";
    }

    private void button(Canvas c, float x, float y, float w, float h, String label, String key, boolean on, int col) {
        RectF r = new RectF(x, y, x + w, y + h);
        boolean down = key.equals(pressed);
        fill(down ? 0x40FFFFFF : on ? (col & 0x00FFFFFF) | 0x38000000 : 0x14FFFFFF);
        c.drawRoundRect(r, 10 * u, 10 * u, p);
        stroke(on ? col : 0x24FFFFFF, 1.2f);
        c.drawRoundRect(r, 10 * u, 10 * u, p);
        text(c, label, x + w / 2, y + h / 2 + 5.5f * u, 15, medium, on ? W_TXT : 0xB3F5F7FA, Paint.Align.CENTER);
        hit(key, x, y, x + w, y + h);
    }

    private void round(Canvas c, float x, float y, boolean plus, String key) {
        float r = 25 * u;
        fill(key.equals(pressed) ? 0x40FFFFFF : 0x14FFFFFF);
        c.drawCircle(x, y, r, p);
        stroke(0x2EFFFFFF, 1.2f);
        c.drawCircle(x, y, r, p);
        stroke(W_TXT, 2);
        c.drawLine(x - 9 * u, y, x + 9 * u, y, p);
        if (plus) c.drawLine(x, y - 9 * u, x, y + 9 * u, p);
        hit(key, x - r * 1.15f, y - r * 1.15f, x + r * 1.15f, y + r * 1.15f);
    }

    private void seat(Canvas c, float x, float cy, int st, String name, String key, boolean flip) {
        int heat = seatHeat(st), vent = seatVent(st);
        float g = 31 * u;
        // chevron up (heat)
        float y0 = cy - g - 52 * u;
        if (d.controls) chevron(c, x, y0, true, WARM, heat < 3 ? 255 : 90);
        // heat pills (top = 3)
        for (int i = 3; i >= 1; i--) {
            float py = cy - g - 6 * u - (i - 1) * 6 * u - 6 * u;
            pill(c, x, py, heat >= i ? WARM : 0);
        }
        // seat circle
        boolean hl = key.equals(d.hl);
        if (hl) {
            p.setColor(0xFFFFFFFF);
            p.setShader(new RadialGradient(x, cy, g, 0x38FF7A45, 0x0AFF7A45, Shader.TileMode.CLAMP));
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(x, cy, g, p);
            p.setShader(null);
            stroke(0x8CFFB040, 1.2f);
            c.drawCircle(x, cy, g, p);
        } else {
            fill(0x0AFFFFFF);
            c.drawCircle(x, cy, g, p);
        }
        int col = heat > 0 ? WARM : vent > 0 ? COOL : 0xBFF5F7FA;
        seatGlyph(c, x, cy, 46 * u, col, flip);
        for (int i = 1; i <= 3; i++) {
            float py = cy + g + 6 * u + (i - 1) * 6 * u;
            pill(c, x, py, vent >= i ? COOL : 0);
        }
        float y1 = cy + g + 30 * u;
        if (d.controls) chevron(c, x, y1, false, COOL, vent < 3 ? 255 : 90);
        text(c, name, x, y1 + 26 * u, 11, medium, MUTED, Paint.Align.CENTER);
        if (d.controls) {
            hit(key + "Up", x - 34 * u, y0 - 22 * u, x + 34 * u, cy - g);
            hit(key + "Off", x - g, cy - g, x + g, cy + g);
            hit(key + "Dn", x - 34 * u, cy + g, x + 34 * u, y1 + 18 * u);
        }
    }

    private void temp(Canvas c, float x, float cy, Double t, String name, String key) {
        float big = (layout == 0 ? 64 : layout == 1 ? 92 : 124) * u;
        String s = t == null || t < 10 || t > 35 ? "--" : VehicleState.trim(t);
        if (s.indexOf('.') < 0 && !s.equals("--")) s = s + ".0";
        p.setTypeface(thin);
        p.setTextSize(big);
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(W_TXT);
        p.setStyle(Paint.Style.FILL);
        float base = cy + big * 0.36f;
        c.drawText(s, x, base, p);
        float tw = p.measureText(s);
        text(c, "°", x + tw / 2 + 10 * u, cy - big * 0.22f, 30 * big / (92 * u), light, MUTED, Paint.Align.CENTER);
        boolean hl = key.equals(d.hl) || ("temp".equals(d.hl) && "temp".equals(key));
        if (hl) glowRing(c, x, cy, tw + 30 * u, big * 0.9f);
        float up = cy - big * 0.55f - 16 * u, dn = cy + big * 0.5f + 16 * u;
        if (d.controls) { // 1.3.7: view-only panel shows no temperature arrows
            chevron(c, x, up, true, 0x8CF5F7FA, 255);
            chevron(c, x, dn, false, 0x8CF5F7FA, 255);
        }
        text(c, name, x, dn + 26 * u, 11, medium, MUTED, Paint.Align.CENTER);
        if (d.controls && "temp".equals(key)) {
            hit("tempUp", x - tw / 2 - 20 * u, up - 26 * u, x + tw / 2 + 20 * u, cy - 4 * u);
            hit("tempDn", x - tw / 2 - 20 * u, cy + 4 * u, x + tw / 2 + 20 * u, dn + 26 * u);
        }
        if (d.controls && "pstemp".equals(key)) {
            hit("tempUp", x - tw / 2 - 20 * u, up - 26 * u, x + tw / 2 + 20 * u, cy - 4 * u);
            hit("tempDn", x - tw / 2 - 20 * u, cy + 4 * u, x + tw / 2 + 20 * u, dn + 26 * u);
        }
    }

    private void fan(Canvas c, float x, float cy) {
        int lv = d.fan == null ? -1 : d.fan;
        boolean autoLv = lv == 10;
        float top = cy - 26 * u;
        // glyph + number
        stroke(W_TXT, 1.4f);
        float gx = x - 26 * u, gy = top;
        for (int a = 0; a < 4; a++) {
            c.save();
            c.rotate(a * 90, gx, gy);
            Path b = new Path();
            float k = 0.9f * u;
            b.moveTo(gx, gy - 1 * k);
            b.cubicTo(gx - 1.2f * k, gy - 5.5f * k, gx, gy - 10 * k, gx + 3.8f * k, gy - 10 * k);
            b.cubicTo(gx + 7.6f * k, gy - 10 * k, gx + 7.6f * k, gy - 5.5f * k, gx + 1.9f * k, gy - 1.6f * k);
            b.close();
            c.drawPath(b, p);
            c.restore();
        }
        String n = lv < 0 ? "--" : lv == 0 ? "OFF" : autoLv ? "AUTO" : String.valueOf(lv - 1); // 차 값 2~9 = 화면 1~8단
        text(c, n, x + 14 * u, top + 14 * u, lv >= 0 && lv <= 9 ? 40 : 22, thin, W_TXT, Paint.Align.CENTER);
        // segments
        float sy = cy + 22 * u, segW = 9 * u, sg = 4 * u, total = 8 * segW + 7 * sg, sx = x - total / 2;
        for (int i = 0; i < 8; i++) {
            float hh = (8 + i * 2) * u;
            fill(lv - 1 > i && lv <= 9 ? COOL : 0x1FFFFFFF);
            c.drawRoundRect(new RectF(sx + i * (segW + sg), sy - hh, sx + i * (segW + sg) + segW, sy), 2 * u, 2 * u, p);
        }
        if ("fan".equals(d.hl)) glowRing(c, x, sy - 10 * u, total + 20 * u, 30 * u);
        if (d.controls) {
            float bx1 = sx - 28 * u, bx2 = sx + total + 28 * u, by = sy - 10 * u, br = 17 * u;
            for (int i = 0; i < 2; i++) {
                float bx = i == 0 ? bx1 : bx2;
                fill(0x0FFFFFFF);
                c.drawCircle(bx, by, br, p);
                stroke(0x14FFFFFF, 1);
                c.drawCircle(bx, by, br, p);
                stroke(W_TXT, 1.6f);
                c.drawLine(bx - 6 * u, by, bx + 6 * u, by, p);
                if (i == 1) c.drawLine(bx, by - 6 * u, bx, by + 6 * u, p);
                hit(i == 0 ? "fanDn" : "fanUp", bx - br * 1.5f, by - br * 1.5f, bx + br * 1.5f, by + br * 1.5f);
            }
        }
        text(c, "풍량", x, sy + 20 * u, 11, medium, MUTED, Paint.Align.CENTER);
    }

    private void icon(Canvas c, float x, float cy, String kind, boolean on, String label, String key) {
        int col = "wheel".equals(kind) ? (on ? WARM : 0x8CF5F7FA) : "intake".equals(kind) ? COOL : W_TXT;
        int alpha = on || "wheel".equals(kind) ? 255 : 140;
        float s = 40 * u, x0 = x - s / 2, y0 = cy - s / 2;
        stroke(col, 1.6f);
        p.setAlpha(alpha);
        float k = s / 40f;
        if ("wheel".equals(kind)) {
            c.drawCircle(x0 + 20 * k, y0 + 23 * k, 11 * k, p);
            c.drawCircle(x0 + 20 * k, y0 + 23 * k, 2.4f * k, p);
            c.drawLine(x0 + 9.5f * k, y0 + 21.5f * k, x0 + 17.5f * k, y0 + 21.5f * k, p);
            c.drawLine(x0 + 22.5f * k, y0 + 21.5f * k, x0 + 30.5f * k, y0 + 21.5f * k, p);
            c.drawLine(x0 + 20 * k, y0 + 25.4f * k, x0 + 20 * k, y0 + 34 * k, p);
            if (on) for (int i = 0; i < 3; i++) {
                float wx = x0 + (14.5f + i * 5.5f) * k;
                Path w = new Path();
                w.moveTo(wx, y0 + 4.5f * k);
                w.quadTo(wx - 2 * k, y0 + 6.5f * k, wx, y0 + 8.5f * k);
                c.drawPath(w, p);
            }
        } else if ("mode".equals(kind)) {
            int m = d.mode == null ? 0 : d.mode;
            c.drawCircle(x0 + 12 * k, y0 + 8 * k, 2.4f * k, p);
            Path b = new Path();
            b.moveTo(x0 + 11 * k, y0 + 12.5f * k);
            b.lineTo(x0 + 9.5f * k, y0 + 22.5f * k);
            b.lineTo(x0 + 17 * k, y0 + 22.5f * k);
            b.lineTo(x0 + 19.5f * k, y0 + 31.5f * k);
            c.drawPath(b, p);
            if (ClimateIcons.face(m)) arrow(c, x0 + 24 * k, y0 + 14 * k, x0 + 35 * k, y0 + 14 * k, k);
            if (ClimateIcons.feet(m)) arrow(c, x0 + 23 * k, y0 + 31 * k, x0 + 32 * k, y0 + 31 * k, k);
            if (ClimateIcons.defrost(m)) {
                c.drawLine(x0 + 24 * k, y0 + 3 * k, x0 + 36 * k, y0 + 9 * k, p);
                arrow(c, x0 + 28 * k, y0 + 14 * k, x0 + 31 * k, y0 + 8 * k, k);
            }
        } else {
            Path b = new Path();
            b.moveTo(x0 + 3 * k, y0 + 30 * k);
            b.lineTo(x0 + 37 * k, y0 + 30 * k);
            b.lineTo(x0 + 33.5f * k, y0 + 21.5f * k);
            b.lineTo(x0 + 9 * k, y0 + 21.5f * k);
            b.close();
            c.drawPath(b, p);
            c.drawCircle(x0 + 10.5f * k, y0 + 31 * k, 2.6f * k, p);
            c.drawCircle(x0 + 29.5f * k, y0 + 31 * k, 2.6f * k, p);
            Path a = new Path();
            if (d.intake != null && d.intake == 1) { // recirculation: loop inside
                a.moveTo(x0 + 27 * k, y0 + 15 * k);
                a.cubicTo(x0 + 23.5f * k, y0 + 10 * k, x0 + 15 * k, y0 + 10.5f * k, x0 + 13.5f * k, y0 + 16.5f * k);
                c.drawPath(a, p);
                c.drawLine(x0 + 13.5f * k, y0 + 16.5f * k, x0 + 11.5f * k, y0 + 13.5f * k, p);
                c.drawLine(x0 + 13.5f * k, y0 + 16.5f * k, x0 + 16.5f * k, y0 + 14.5f * k, p);
            } else {
                arrow(c, x0 + 2 * k, y0 + 12 * k, x0 + 16 * k, y0 + 18 * k, k);
            }
        }
        p.setAlpha(255);
        if (label != null && label.length() > 0) text(c, label, x, cy + 34 * u, 11, medium, MUTED, Paint.Align.CENTER);
        if (key != null && key.equals(d.hl)) glowRing(c, x, cy + 4 * u, 64 * u, 70 * u);
        if (key != null && d.controls) hit(key, x - 40 * u, cy - 36 * u, x + 40 * u, cy + 44 * u);
    }

    private void arrow(Canvas c, float x1, float y1, float x2, float y2, float k) {
        c.drawLine(x1, y1, x2, y2, p);
        double a = Math.atan2(y2 - y1, x2 - x1);
        float l = 3.5f * k;
        c.drawLine(x2, y2, (float) (x2 - l * Math.cos(a - 0.7)), (float) (y2 - l * Math.sin(a - 0.7)), p);
        c.drawLine(x2, y2, (float) (x2 - l * Math.cos(a + 0.7)), (float) (y2 - l * Math.sin(a + 0.7)), p);
    }

    private void seatGlyph(Canvas c, float cx, float cy, float s, int col, boolean flip) {
        float k = s / 40f, x0 = cx - s / 2, y0 = cy - s / 2;
        c.save();
        if (flip) c.scale(-1, 1, cx, cy);
        stroke(col, 1.6f);
        Path b = new Path();
        b.moveTo(x0 + 12 * k, y0 + 8 * k);
        b.lineTo(x0 + 14.8f * k, y0 + 23 * k);
        b.quadTo(x0 + 15.3f * k, y0 + 25.5f * k, x0 + 17.5f * k, y0 + 25.5f * k);
        b.lineTo(x0 + 26.5f * k, y0 + 25.5f * k);
        b.quadTo(x0 + 29.5f * k, y0 + 26 * k, x0 + 28.7f * k, y0 + 28.4f * k);
        b.lineTo(x0 + 27.2f * k, y0 + 33.5f * k);
        c.drawPath(b, p);
        c.drawLine(x0 + 15.6f * k, y0 + 25.5f * k, x0 + 13.2f * k, y0 + 33.5f * k, p);
        c.drawCircle(x0 + 20 * k, y0 + 9 * k, 2.6f * k, p);
        Path a = new Path();
        a.moveTo(x0 + 19 * k, y0 + 14 * k);
        a.lineTo(x0 + 20.5f * k, y0 + 21.5f * k);
        a.lineTo(x0 + 26 * k, y0 + 21.5f * k);
        c.drawPath(a, p);
        c.restore();
    }

    private void chevron(Canvas c, float x, float y, boolean up, int col, int alpha) {
        stroke(col, 1.7f);
        p.setAlpha(alpha);
        float dx = 8 * u, dy = 6 * u;
        Path ch = new Path();
        if (up) {
            ch.moveTo(x - dx, y + dy / 2);
            ch.lineTo(x, y - dy / 2);
            ch.lineTo(x + dx, y + dy / 2);
        } else {
            ch.moveTo(x - dx, y - dy / 2);
            ch.lineTo(x, y + dy / 2);
            ch.lineTo(x + dx, y - dy / 2);
        }
        c.drawPath(ch, p);
        p.setAlpha(255);
    }

    private void pill(Canvas c, float x, float y, int col) {
        fill(col == 0 ? 0x1AFFFFFF : col);
        c.drawRoundRect(new RectF(x - 9 * u, y - 1.5f * u, x + 9 * u, y + 1.5f * u), 1.5f * u, 1.5f * u, p);
    }

    private void glowRing(Canvas c, float x, float y, float w, float h) {
        RectF r = new RectF(x - w / 2, y - h / 2, x + w / 2, y + h / 2);
        stroke(0x40FFB040, 6);
        c.drawRoundRect(r, 12 * u, 12 * u, p);
        stroke(0xCCFFC46B, 1.4f);
        c.drawRoundRect(r, 12 * u, 12 * u, p);
    }

    private void text(Canvas c, String s, float x, float y, float size, Typeface tf, int col, Paint.Align a) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(tf);
        p.setTextSize(size * u);
        p.setColor(col);
        p.setTextAlign(a);
        c.drawText(s, x, y, p);
    }

    private void fill(int col) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(col);
    }

    private void stroke(int col, float wpx) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1, wpx * u));
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(col);
    }

    private void hit(String key, float l, float t, float r, float b) {
        hits.add(new Object[]{key, new RectF(l, t, r, b)});
    }

    private static String modeName(Integer m) {
        if (m == null) return "";
        String s = VehicleState.modeName(m);
        return s == null ? "" : s;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
            pressed = find(e.getX(), e.getY());
            invalidate();
            return true;
        }
        if (e.getAction() == MotionEvent.ACTION_UP) {
            String k = find(e.getX(), e.getY());
            if (!d.controls && listener != null) listener.onAction("open"); // 보기만 하는 팝업: 누르면 조작 화면
            else if (k != null && k.equals(pressed) && listener != null) listener.onAction(k);
            pressed = null;
            invalidate();
            return true;
        }
        if (e.getAction() == MotionEvent.ACTION_CANCEL) {
            pressed = null;
            invalidate();
        }
        return true; // panel swallows touches so nothing reaches the screen below
    }

    private String find(float x, float y) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Object[] h = hits.get(i);
            if (((RectF) h[1]).contains(x, y)) return (String) h[0];
        }
        return null;
    }
}
