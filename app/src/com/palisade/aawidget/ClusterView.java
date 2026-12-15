package com.palisade.aawidget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.util.List;
import java.util.Locale;

/**
 * 디지털 계기판 테마 (1.0.2): 화면 전체를 덮는 창 하나에 직접 그립니다.
 * 왼쪽 속도 게이지, 오른쪽 회전수 게이지, 가운데 기어·모드·단속 카메라·값 6칸, 아래 연료·요소수 막대와 재생 중인 곡.
 * 기준 크기 1920×720 으로 그리고 화면 크기에 맞춰 늘이고 줄입니다. 값이 없으면 "--".
 */
final class ClusterView extends View {

    static final float W = 1920f, H = 720f;
    static final int SPEED_MAX = 240, RPM_MAX = 5000, RPM_RED = 4200;
    /** 가운데 6칸 기본값. 설정 › 디지털 계기판 항목 에서 칸마다 바꿉니다 (pref cluster0 ~ cluster5). */
    static final String[] GRID_DEFAULT = {"coolant", "atfTemp", "battery", "instEco", "dpfDist", "tpms"};
    static final String K_CELL = "cluster";
    String[] grid = GRID_DEFAULT.clone();

    static String cell(android.content.SharedPreferences p, int i) {
        return p.getString(K_CELL + i, GRID_DEFAULT[i]);
    }

    /** 경고등 줄 {수집기 키, 이름}: 2 = 켜짐(주황), 1 = 꺼짐(회색), 값 없음 = 안 그림. */
    static final String[][] MIL = {{"milScc", "SCC"}, {"milLkas", "LKAS"}, {"milAbs", "ABS"}, {"milAirbag", "에어백"},
            {"milEngine", "엔진"}, {"milTcu", "변속기"}, {"milMdps", "조향"}, {"milEpb", "EPB"}, {"milEcs", "ECS"}, {"milTpms", "TPMS"}};

    /** 위 가운데 "지도 보기" 단추 자리 (1920×720 기준). */
    static final RectF HIDE_BTN = new RectF(W / 2 - 110, 14, W / 2 + 110, 62);

    VehicleState s = VehicleState.parse("");
    int fullRange;
    String media;
    List<String> warnings;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    /** 0 = 화면 전체, 1 = 왼쪽 장, 2 = 오른쪽 장 (가운데 지도 테마: 가운데는 비워 지도가 보임). */
    final int part;
    static final float SIDE_W = 600f;
    /** 오른쪽 장의 "숨기기" 단추 자리 (600×720 기준) */
    static final RectF HIDE_SIDE = new RectF(SIDE_W - 160, 12, SIDE_W - 20, 58);

    float dw() {
        return part == 0 ? W : SIDE_W;
    }

    ClusterView(Context c) {
        this(c, 0);
    }

    ClusterView(Context c, int part) {
        super(c);
        this.part = part;
        // 헤드유닛 하드웨어 그리기에서 원호 게이지 값 막대가 안 그려진 적이 있어(실차 2026-12-08, 95 km/h 에도 0) 소프트웨어로 그립니다.
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    }

    void set(VehicleState s, int fullRange, String media, List<String> warnings) {
        this.s = s;
        this.fullRange = fullRange;
        this.media = media;
        this.warnings = warnings;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float k = Math.min(getWidth() / dw(), getHeight() / H);
        c.save();
        c.translate((getWidth() - dw() * k) / 2, (getHeight() - H * k) / 2);
        c.scale(k, k);
        if (part == 1) drawLeft(c);
        else if (part == 2) drawRight(c);
        else drawAll(c);
        c.restore();
    }

    private void text(Canvas c, String t, float x, float y, float size, int color, boolean bold, Paint.Align a) {
        if (t == null) return;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        p.setTextSize(size);
        p.setColor(color);
        p.setTextAlign(a);
        c.drawText(I18n.tw(t), x, y, p);
    }

    private void drawAll(Canvas c) {
        // 배경: 검정 + 아래 가운데 푸른 빛
        c.drawColor(0xFF05080E);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(W / 2, H * 1.2f, W * 0.55f, 0x3038BDF8, 0x0038BDF8, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, p);
        p.setShader(null);

        // 위 줄: 시각·외기 / 제목 / 주행가능·이번 주행
        String time = new java.text.SimpleDateFormat("HH:mm", Locale.US).format(new java.util.Date());
        String amb = s.ambient();
        text(c, time + (amb != null ? "  ·  외기 " + amb : ""), 48, 46, 24, 0xFFE2E8F0, true, Paint.Align.LEFT);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x33FFFFFF);
        c.drawRoundRect(HIDE_BTN, 24, 24, p);
        text(c, "▾ 숨기기", W / 2, 46, 22, 0xFFE2E8F0, true, Paint.Align.CENTER);
        String trip = s.small("trip", fullRange);
        text(c, "주행가능 " + s.range() + (trip != null ? "  ·  " + trip : ""), W - 48, 46, 24, 0xFFE2E8F0, true, Paint.Align.RIGHT);

        // 왼쪽 속도
        Double sp = s.d("speed");
        if (sp == null) sp = s.d("obdSpeed"); // 차 값이 없으면 OBD 차속
        int speed = sp == null || sp < 0 || sp > 300 ? -1 : (int) Math.round(sp);
        gauge(c, 350, 360, 265, speed < 0 ? 0 : speed / (float) SPEED_MAX, 0xFF0EA5E9, 0xFF38BDF8, -1);
        text(c, speed < 0 ? "--" : String.valueOf(speed), 350, 390, 130, 0xFFFFFFFF, true, Paint.Align.CENTER);
        text(c, "km/h", 350, 440, 26, 0xFF94A3B8, false, Paint.Align.CENTER);
        text(c, "0", 190, 590, 20, 0xFF64748B, false, Paint.Align.CENTER);
        text(c, String.valueOf(SPEED_MAX), 510, 590, 20, 0xFF64748B, false, Paint.Align.CENTER);

        // 오른쪽 회전수 (+ 부스트)
        Integer rpm = s.i("rpm");
        if (rpm == null || rpm < 0 || rpm > 9000) rpm = s.i("obdRpm");
        boolean rpmOk = rpm != null && rpm >= 0 && rpm <= 9000;
        gauge(c, W - 350, 360, 265, rpmOk ? rpm / (float) RPM_MAX : 0, 0xFFF59E0B, 0xFFF97316, RPM_RED / (float) RPM_MAX);
        text(c, rpmOk ? String.format(Locale.US, "%,d", rpm) : "--", W - 350, 390, 120, 0xFFFFFFFF, true, Paint.Align.CENTER);
        String boost = s.big("boost", fullRange);
        text(c, "rpm" + (boost != null ? "  ·  부스트 " + boost : ""), W - 350, 440, 26, 0xFF94A3B8, false, Paint.Align.CENTER);
        text(c, "0", W - 510, 590, 20, 0xFF64748B, false, Paint.Align.CENTER);
        text(c, "×1000", W - 190, 590, 20, 0xFF64748B, false, Paint.Align.CENTER);

        // 가운데: P R N D, 드라이브 모드
        String g = s.gear();
        String[] pr = {"P", "R", "N", "D"};
        float gx = W / 2 - 120;
        for (String x : pr) {
            boolean on = g != null && g.startsWith(x);
            text(c, x, gx, 130, 46, on ? 0xFF38BDF8 : 0xFF334155, true, Paint.Align.CENTER);
            if (on && "D".equals(x) && g.length() > 1) text(c, g.substring(1), gx + 30, 140, 24, 0xFF38BDF8, true, Paint.Align.LEFT);
            gx += 80;
        }
        String mode = s.driveMode();
        if (mode != null) text(c, mode, W / 2, 175, 24, 0xFFF97316, true, Paint.Align.CENTER);

        // 경고 (있으면 모드 아래 주황)
        float y0 = 200;
        if (warnings != null && !warnings.isEmpty()) {
            text(c, "⚠ " + android.text.TextUtils.join(" · ", warnings), W / 2, 214, 22, 0xFFF59E0B, true, Paint.Align.CENTER);
            y0 = 230;
        }

        // 단속 카메라·구간단속
        Integer lim = s.i("navLimit"), dist = s.i("navDist"), avg = s.i("navAvg");
        boolean in = avg != null && avg > 0;
        if (in || (lim != null && lim > 0)) {
            r.set(W / 2 - 190, y0 + 8, W / 2 + 190, y0 + 108);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xCC0F172A);
            c.drawRoundRect(r, 18, 18, p);
            float cx = W / 2 - 130, cy = y0 + 58;
            if (lim != null && lim > 0) {
                p.setColor(0xFFE11D2E);
                c.drawCircle(cx, cy, 38, p);
                p.setColor(0xFFFFFFFF);
                c.drawCircle(cx, cy, 28, p);
                text(c, String.valueOf(lim), cx, cy + 10, lim >= 100 ? 22 : 28, 0xFF111111, true, Paint.Align.CENTER);
            }
            String d = dist == null || dist < 0 ? null
                    : dist < 1000 ? dist + " m" : String.format(Locale.US, "%.1f km", dist / 1000.0);
            if (in) {
                boolean over = lim != null && lim > 0 && avg > lim;
                text(c, "평균 " + avg + " km/h", cx + 60, cy - 2, 32, over ? 0xFFF59E0B : 0xFFFFFFFF, true, Paint.Align.LEFT);
                text(c, "구간단속" + (d != null ? "  ·  남은 " + d : ""), cx + 60, cy + 32, 20, 0xFF93C5FD, true, Paint.Align.LEFT);
            } else {
                text(c, d != null ? d : "단속", cx + 60, cy + 12, 36, 0xFFFFFFFF, true, Paint.Align.LEFT);
            }
            y0 += 120;
        }

        // 값 6칸 (3×2)
        float top = Math.max(y0 + 50, 320);
        for (int i = 0; i < grid.length; i++) {
            if (grid[i] == null || grid[i].length() == 0) continue;
            float x = W / 2 + (i % 3 - 1) * 220, y = top + (i / 3) * 105;
            String v = s.tyreLines(grid[i]);
            if (v != null) { // 공기압은 두 줄 "36 36 / 36 36"
                String[] two = v.split("\n");
                for (int j = 0; j < two.length; j++) {
                    String t = two[j].replace("앞타이어 ", "").replace("뒷타이어 ", "");
                    text(c, t, x, y - 22 + j * 30, 26, 0xFFFFFFFF, true, Paint.Align.CENTER);
                }
            } else {
                v = "camera".equals(grid[i]) ? s.cameraCell() : s.big(grid[i], fullRange);
                if (v != null && v.indexOf('\n') > 0) {
                    String[] two = v.split("\n");
                    text(c, two[0], x, y - 22, 26, 0xFFFFFFFF, true, Paint.Align.CENTER);
                    text(c, two[1], x, y + 8, 26, 0xFFFFFFFF, true, Paint.Align.CENTER);
                } else {
                    p.setTextSize(36);
                    p.setTypeface(Typeface.DEFAULT_BOLD);
                    String t = v == null ? "--" : I18n.tw(v);
                    float sz = Math.min(36, 36 * 200 / Math.max(1, p.measureText(t))); // 칸 폭(약 200)에 맞춰 줄임
                    text(c, t, x, y, sz, 0xFFFFFFFF, true, Paint.Align.CENTER);
                }
            }
            text(c, VehicleState.bigLabel(grid[i]), x, y + 30, 17, 0xFF94A3B8, false, Paint.Align.CENTER);
        }

        // 경고등 줄: 값이 온 것만, 켜진 것은 주황
        int shownMil = 0;
        for (String[] m : MIL) if (s.i(m[0]) != null) shownMil++;
        if (shownMil > 0) {
            float pw = 92, gap = 10, x = W / 2 - (shownMil * pw + (shownMil - 1) * gap) / 2, y = H - 92;
            for (String[] m : MIL) {
                Integer st = s.i(m[0]);
                if (st == null) continue;
                boolean on = st == 2;
                p.setShader(null);
                p.setStyle(Paint.Style.FILL);
                p.setColor(on ? 0xFFF59E0B : 0x1FFFFFFF);
                r.set(x, y - 18, x + pw, y + 14);
                c.drawRoundRect(r, 16, 16, p);
                text(c, m[1], x + pw / 2, y + 5, 17, on ? 0xFF111111 : 0xFF64748B, true, Paint.Align.CENTER);
                x += pw + gap;
            }
        }

        // 아래: 연료 막대, 곡, 요소수 막대
        float fr = s.fuelFraction(fullRange);
        bar(c, 48, H - 34, 520, "연료", fr, 0xFF38BDF8);
        Double urea = s.d("obdUrea");
        bar(c, W - 568, H - 34, 520, "요소수", urea == null ? -1 : (float) (urea / 100.0), 0xFFA78BFA);
        if (media != null) {
            String m = media.length() > 40 ? media.substring(0, 39) + "…" : media;
            text(c, "♪ " + m, W / 2, H - 26, 22, 0xFFCBD5E1, false, Paint.Align.CENTER);
        }
    }

    // ------------------------------------------------------------ 가운데 지도 테마: 왼쪽·오른쪽 장 (600×720)

    private void sideBg(Canvas c, int glow) {
        c.drawColor(0xFF05080E);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(SIDE_W / 2, H * 1.1f, SIDE_W * 0.8f, glow, glow & 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, SIDE_W, H, p);
        p.setShader(null);
    }

    /** 왼쪽: 시각·외기·주행가능, 속도 게이지, 단속 카드, 기어·모드, 연료·요소수 */
    private void drawLeft(Canvas c) {
        sideBg(c, 0x2938BDF8);
        String time = new java.text.SimpleDateFormat("HH:mm", Locale.US).format(new java.util.Date());
        String amb = s.ambient();
        text(c, time + (amb != null ? " · 외기 " + amb : ""), 28, 44, 21, 0xFFE2E8F0, true, Paint.Align.LEFT);
        text(c, "주행가능 " + s.range(), SIDE_W - 28, 44, 21, 0xFFE2E8F0, true, Paint.Align.RIGHT);

        Double sp = s.d("speed");
        if (sp == null) sp = s.d("obdSpeed");
        int speed = sp == null || sp < 0 || sp > 300 ? -1 : (int) Math.round(sp);
        gauge(c, SIDE_W / 2, 280, 200, speed < 0 ? 0 : speed / (float) SPEED_MAX, 0xFF0EA5E9, 0xFF38BDF8, -1);
        text(c, speed < 0 ? "--" : String.valueOf(speed), SIDE_W / 2, 310, 110, 0xFFFFFFFF, true, Paint.Align.CENTER);
        text(c, "km/h", SIDE_W / 2, 352, 22, 0xFF94A3B8, false, Paint.Align.CENTER);

        // 단속 카드 (게이지 아래 빈 곳)
        Integer lim = s.i("navLimit"), dist = s.i("navDist"), avg = s.i("navAvg");
        boolean in = avg != null && avg > 0;
        if (in || (lim != null && lim > 0)) {
            r.set(SIDE_W / 2 - 165, 448, SIDE_W / 2 + 165, 540);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xE60F172A);
            c.drawRoundRect(r, 16, 16, p);
            float cx = SIDE_W / 2 - 115, cy = 494;
            if (lim != null && lim > 0) {
                p.setColor(0xFFE11D2E);
                c.drawCircle(cx, cy, 33, p);
                p.setColor(0xFFFFFFFF);
                c.drawCircle(cx, cy, 24, p);
                text(c, String.valueOf(lim), cx, cy + 9, lim >= 100 ? 19 : 24, 0xFF111111, true, Paint.Align.CENTER);
            }
            String d = dist == null || dist < 0 ? null
                    : dist < 1000 ? dist + " m" : String.format(Locale.US, "%.1f km", dist / 1000.0);
            if (in) {
                boolean over = lim != null && lim > 0 && avg > lim;
                text(c, "구간단속" + (d != null ? " · 남은 " + d : ""), cx + 50, cy - 10, 17, 0xFF93C5FD, true, Paint.Align.LEFT);
                text(c, "평균 " + avg + " km/h", cx + 50, cy + 24, 28, over ? 0xFFF59E0B : 0xFFFFFFFF, true, Paint.Align.LEFT);
            } else {
                text(c, d != null ? d : "단속", cx + 50, cy + 11, 32, 0xFFFFFFFF, true, Paint.Align.LEFT);
            }
        } else if (warnings != null && !warnings.isEmpty()) {
            text(c, "⚠ " + android.text.TextUtils.join(" · ", warnings), SIDE_W / 2, 500, 19, 0xFFF59E0B, true, Paint.Align.CENTER);
        }

        // 기어·모드
        String g = s.gear();
        String[] pr = {"P", "R", "N", "D"};
        float gx = SIDE_W / 2 - 105;
        for (String x : pr) {
            boolean on = g != null && g.startsWith(x);
            text(c, x, gx, 600, 38, on ? 0xFF38BDF8 : 0xFF334155, true, Paint.Align.CENTER);
            if (on && "D".equals(x) && g.length() > 1) text(c, g.substring(1), gx + 24, 608, 20, 0xFF38BDF8, true, Paint.Align.LEFT);
            gx += 70;
        }
        String mode = s.driveMode();
        if (mode != null) text(c, mode, SIDE_W / 2, 634, 18, 0xFFF97316, true, Paint.Align.CENTER);

        bar(c, 28, 670, SIDE_W - 56, "연료", s.fuelFraction(fullRange), 0xFF38BDF8);
        Double urea = s.d("obdUrea");
        bar(c, 28, 700, SIDE_W - 56, "요소수", urea == null ? -1 : (float) (urea / 100.0), 0xFFA78BFA);
    }

    /** 오른쪽: 이번 주행, 숨기기, rpm 게이지(부스트), 값 6칸, 경고등 줄 */
    private void drawRight(Canvas c) {
        sideBg(c, 0x1FF97316);
        String trip = s.small("trip", fullRange);
        if (trip != null) text(c, trip, 28, 44, 21, 0xFFE2E8F0, true, Paint.Align.LEFT);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x33FFFFFF);
        c.drawRoundRect(HIDE_SIDE, 23, 23, p);
        text(c, "▾ 숨기기", HIDE_SIDE.centerX(), 43, 19, 0xFFE2E8F0, true, Paint.Align.CENTER);

        Integer rpm = s.i("rpm");
        if (rpm == null || rpm < 0 || rpm > 9000) rpm = s.i("obdRpm");
        boolean rpmOk = rpm != null && rpm >= 0 && rpm <= 9000;
        gauge(c, SIDE_W / 2, 260, 190, rpmOk ? rpm / (float) RPM_MAX : 0, 0xFFF59E0B, 0xFFF97316, RPM_RED / (float) RPM_MAX);
        text(c, rpmOk ? String.format(Locale.US, "%,d", rpm) : "--", SIDE_W / 2, 285, 92, 0xFFFFFFFF, true, Paint.Align.CENTER);
        String boost = s.big("boost", fullRange);
        text(c, "rpm" + (boost != null ? " · 부스트 " + boost : ""), SIDE_W / 2, 326, 21, 0xFF94A3B8, false, Paint.Align.CENTER);

        // 값 6칸 (3×2), 칸 폭 180
        for (int i = 0; i < grid.length; i++) {
            if (grid[i] == null || grid[i].length() == 0) continue;
            float x = SIDE_W / 2 + (i % 3 - 1) * 185, y = 495 + (i / 3) * 88;
            String v = s.tyreLines(grid[i]);
            if (v == null) v = "camera".equals(grid[i]) ? s.cameraCell() : s.big(grid[i], fullRange);
            if (v != null && v.indexOf('\n') > 0) {
                String[] two = v.split("\n");
                for (int j = 0; j < 2 && j < two.length; j++) {
                    String t = two[j].replace("앞타이어 ", "").replace("뒷타이어 ", "");
                    text(c, t, x, y - 18 + j * 26, 22, 0xFFFFFFFF, true, Paint.Align.CENTER);
                }
            } else {
                p.setTextSize(30);
                p.setTypeface(Typeface.DEFAULT_BOLD);
                String t = v == null ? "--" : I18n.tw(v);
                float sz = Math.min(30, 30 * 165 / Math.max(1, p.measureText(t)));
                text(c, t, x, y, sz, 0xFFFFFFFF, true, Paint.Align.CENTER);
            }
            text(c, VehicleState.bigLabel(grid[i]), x, y + 26, 15, 0xFF94A3B8, false, Paint.Align.CENTER);
        }

        // 경고등 줄
        int shownMil = 0;
        for (String[] m : MIL) if (s.i(m[0]) != null) shownMil++;
        if (shownMil > 0) {
            float pw = 52, gap = 4, x = SIDE_W / 2 - (shownMil * pw + (shownMil - 1) * gap) / 2, y = H - 28;
            for (String[] m : MIL) {
                Integer st = s.i(m[0]);
                if (st == null) continue;
                boolean on = st == 2;
                p.setShader(null);
                p.setStyle(Paint.Style.FILL);
                p.setColor(on ? 0xFFF59E0B : 0x1FFFFFFF);
                r.set(x, y - 15, x + pw, y + 11);
                c.drawRoundRect(r, 13, 13, p);
                p.setTextSize(13);
                String lab = I18n.tw(m[1]);
                float fz = Math.min(13, 13 * (pw - 6) / Math.max(1, p.measureText(lab)));
                text(c, m[1], x + pw / 2, y + 3, fz, on ? 0xFF111111 : 0xFF64748B, true, Paint.Align.CENTER);
                x += pw + gap;
            }
        }
    }

    /** 화면 좌표 (x, y) 가 "지도 보기" 단추 위인지. */
    boolean onHide(float x, float y) {
        float k = Math.min(getWidth() / dw(), getHeight() / H);
        float ox = (getWidth() - dw() * k) / 2, oy = (getHeight() - H * k) / 2;
        float lx = (x - ox) / k, ly = (y - oy) / k;
        if (part == 1) return false;
        if (part == 2) return lx > HIDE_SIDE.left - 20 && ly < HIDE_SIDE.bottom + 20;
        return lx > HIDE_BTN.left - 20 && lx < HIDE_BTN.right + 20 && ly < HIDE_BTN.bottom + 20;
    }

    /** 270° 원호 게이지: 회색 바탕, 빨간 구간(redFrom 0~1, 없으면 -1), 값 (0~1). */
    private void gauge(Canvas c, float cx, float cy, float rad, float frac, int c1, int c2, float redFrom) {
        frac = Math.max(0, Math.min(1, frac));
        r.set(cx - rad, cy - rad, cx + rad, cy + rad);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(24);
        p.setColor(0x33FFFFFF); // 빈 게이지 바탕도 보이게
        c.drawArc(r, 135, 270, false, p);
        if (redFrom > 0) {
            p.setStrokeCap(Paint.Cap.BUTT);
            p.setColor(0x80EF4444);
            c.drawArc(r, 135 + 270 * redFrom, 270 * (1 - redFrom), false, p);
            p.setStrokeCap(Paint.Cap.ROUND);
        }
        // 값 막대: 단색 두 겹 (헤드유닛 그래픽에서 그라데이션 원호가 안 그려질 수 있어 단색으로). 0 이어도 시작점은 보임.
        float sweep = Math.max(1.5f, 270 * frac);
        p.setColor((c1 & 0x00FFFFFF) | 0x55000000);
        p.setStrokeWidth(34);
        c.drawArc(r, 135, sweep, false, p);
        p.setColor(c2);
        p.setStrokeWidth(24);
        c.drawArc(r, 135, sweep, false, p);
        // 눈금
        p.setStrokeWidth(2);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setColor(0x26FFFFFF);
        float in = rad - 38;
        r.set(cx - in, cy - in, cx + in, cy + in);
        for (int i = 0; i <= 24; i++) c.drawArc(r, 135 + i * 11.25f - 0.4f, 0.8f, false, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void bar(Canvas c, float x, float y, float w, String label, float frac, int color) {
        text(c, label, x, y + 8, 20, 0xFF94A3B8, false, Paint.Align.LEFT);
        float bx = x + 80, bw = w - 160;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x1AFFFFFF);
        r.set(bx, y - 5, bx + bw, y + 5);
        c.drawRoundRect(r, 5, 5, p);
        if (frac >= 0) {
            p.setColor(color);
            r.set(bx, y - 5, bx + bw * Math.min(1, frac), y + 5);
            c.drawRoundRect(r, 5, 5, p);
        }
        text(c, frac < 0 ? "--" : Math.round(frac * 100) + "%", x + w, y + 8, 20, 0xFF94A3B8, false, Paint.Align.RIGHT);
    }
}
