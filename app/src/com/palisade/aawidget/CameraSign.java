package com.palisade.aawidget;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ReplacementSpan;

import java.util.Locale;

/**
 * 단속 칸 그림: 빨간 테 제한속도 표지판(숫자)과 파란 "구간단속" 표시를 글자 사이에 그립니다.
 * 그림 파일 없이 직접 그립니다 (순정 내비 그림은 넣지 않음).
 *   카메라 앞: (70) 230m
 *   구간 안:  (90) 평균 94km/h
 *             [구간단속] 8.8km
 */
final class CameraSign {

    private CameraSign() {
    }

    /** 칸에 넣을 글자. 값이 없으면 null. */
    static CharSequence cell(VehicleState s) {
        Integer lim = s.i("navLimit"), dist = s.i("navDist"), avg = s.i("navAvg");
        boolean in = avg != null && avg > 0;
        if (!in && (lim == null || lim <= 0)) return null;
        SpannableStringBuilder b = new SpannableStringBuilder();
        if (lim != null && lim > 0) {
            add(b, String.valueOf(lim), new Sign(String.valueOf(lim)));
            b.append(' ');
        }
        String d = dist == null || dist < 0 ? null
                : dist < 1000 ? dist + "m" : String.format(Locale.US, "%.1fkm", dist / 1000.0);
        if (in) {
            b.append(I18n.t("평균 ")).append(String.valueOf(avg)).append("km/h");
            b.append('\n');
            add(b, "구간단속", new Badge(I18n.t("구간단속")));
            if (d != null) b.append(' ').append(d);
        } else if (d != null) {
            b.append(d);
        }
        return b;
    }

    private static void add(SpannableStringBuilder b, String text, Object span) {
        int st = b.length();
        b.append(text);
        b.setSpan(span, st, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    /** 흰 바탕, 빨간 테 원 안에 검은 숫자. 지름은 글자 크기의 1.45배. */
    static final class Sign extends ReplacementSpan {
        final String n;

        Sign(String n) {
            this.n = n;
        }

        float dia(Paint p) {
            return p.getTextSize() * 1.45f;
        }

        @Override
        public int getSize(Paint p, CharSequence t, int start, int end, Paint.FontMetricsInt fm) {
            float d = dia(p);
            if (fm != null) {
                Paint.FontMetricsInt o = p.getFontMetricsInt();
                int mid = (o.ascent + o.descent) / 2;
                fm.ascent = fm.top = Math.min(o.ascent, Math.round(mid - d / 2 - 1));
                fm.descent = fm.bottom = Math.max(o.descent, Math.round(mid + d / 2 + 1));
                fm.leading = 0;
            }
            return Math.round(d);
        }

        @Override
        public void draw(Canvas c, CharSequence t, int start, int end, float x, int top, int y, int bottom, Paint p) {
            float d = dia(p);
            Paint.FontMetrics f = p.getFontMetrics();
            float cy = y + (f.ascent + f.descent) / 2, cx = x + d / 2, r = d / 2;
            Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
            q.setStyle(Paint.Style.FILL);
            q.setColor(0xFFE11D2E);
            c.drawCircle(cx, cy, r, q);
            q.setColor(0xFFFFFFFF);
            c.drawCircle(cx, cy, r * 0.74f, q);
            q.setColor(0xFF111111);
            q.setTypeface(Typeface.DEFAULT_BOLD);
            q.setTextAlign(Paint.Align.CENTER);
            q.setTextSize(p.getTextSize() * (n.length() >= 3 ? 0.62f : 0.78f));
            Paint.FontMetrics g = q.getFontMetrics();
            c.drawText(n, cx, cy - (g.ascent + g.descent) / 2, q);
        }
    }

    /** 파란 둥근 네모 안에 작은 흰 글자. */
    static final class Badge extends ReplacementSpan {
        final String label;

        Badge(String label) {
            this.label = label;
        }

        Paint small(Paint p) {
            Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
            q.setTypeface(Typeface.DEFAULT_BOLD);
            q.setTextSize(p.getTextSize() * 0.62f);
            return q;
        }

        @Override
        public int getSize(Paint p, CharSequence t, int start, int end, Paint.FontMetricsInt fm) {
            if (fm != null) {
                Paint.FontMetricsInt o = p.getFontMetricsInt();
                fm.ascent = o.ascent;
                fm.top = o.top;
                fm.descent = o.descent;
                fm.bottom = o.bottom;
            }
            return Math.round(small(p).measureText(label) + p.getTextSize() * 0.5f);
        }

        @Override
        public void draw(Canvas c, CharSequence t, int start, int end, float x, int top, int y, int bottom, Paint p) {
            Paint q = small(p);
            float w = q.measureText(label) + p.getTextSize() * 0.5f;
            Paint.FontMetrics f = p.getFontMetrics(), g = q.getFontMetrics();
            float cy = y + (f.ascent + f.descent) / 2, h = (g.descent - g.ascent) * 1.15f;
            Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
            bg.setColor(0xFF2563EB);
            c.drawRoundRect(new RectF(x, cy - h / 2, x + w, cy + h / 2), h * 0.2f, h * 0.2f, bg);
            q.setColor(0xFFFFFFFF);
            q.setTextAlign(Paint.Align.CENTER);
            c.drawText(label, x + w / 2, cy - (g.ascent + g.descent) / 2, q);
        }
    }
}
