package com.palisade.aawidget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * 공조 팝업 아이콘 (1.0.3): 바람 방향(앉은 사람 + 화살표)과 내기·외기(차 + 화살표). 그림 파일 없이 직접 그립니다.
 *
 * 방향 값(DatcStatus.mDrMode) 추정: 1 얼굴, 2 얼굴+발, 3 발, 4 발+앞유리, 5 앞유리. 실차에서 맞춰 보고 고칩니다.
 * 내외기 값(DatcStatus.mIntake) 추정: 1 외기, 2 내기. 그 밖의 값은 그리지 않습니다.
 */
final class ClimateIcons {

    private ClimateIcons() {
    }

    static boolean face(int mode) {
        return mode == 1 || mode == 2;
    }

    static boolean feet(int mode) {
        return mode == 2 || mode == 3 || mode == 4;
    }

    static boolean defrost(int mode) {
        return mode == 4 || mode == 5;
    }

    static boolean knownMode(int mode) {
        return mode >= 1 && mode <= 5;
    }

    /** 원래 값(1 내기, 2 외기, 1.2.3 실차 확인) → 그림 종류(1 외기, 2 내기), 그 밖 0 (모름). */
    static int intake(int raw) {
        return raw == 1 ? 2 : raw == 2 ? 1 : 0;
    }

    /** 앉은 사람 옆모습 + 얼굴·발·앞유리 화살표. 기준 크기 100 × 90. */
    static final class Mode extends View {
        final int mode;
        final float k;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Mode(Context c, int mode, float k) {
            super(c);
            this.mode = mode;
            this.k = k;
            setLayerType(LAYER_TYPE_SOFTWARE, null);
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(Math.round(100 * k), Math.round(90 * k));
        }

        @Override
        protected void onDraw(Canvas c) {
            c.save();
            c.scale(k, k);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            // 사람: 머리, 등, 허벅지, 정강이 (오른쪽을 봄)
            p.setColor(0xFFCBD5E1);
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(62, 22, 8, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(7);
            Path body = new Path();
            body.moveTo(58, 34);
            body.lineTo(54, 58);
            body.lineTo(76, 60);
            body.lineTo(80, 80);
            c.drawPath(body, p);
            // 화살표 (하늘색)
            p.setColor(0xFF38BDF8);
            p.setStrokeWidth(5);
            if (face(mode)) arrow(c, 18, 28, 46, 28);
            if (feet(mode)) arrow(c, 18, 70, 62, 82);
            if (defrost(mode)) {
                // 앞유리 (위 왼쪽 비스듬한 선)와 그쪽으로 가는 화살표
                p.setColor(0xFF94A3B8);
                p.setStrokeWidth(4);
                c.drawLine(6, 4, 30, 4, p);
                p.setColor(0xFF38BDF8);
                p.setStrokeWidth(5);
                arrow(c, 22, 30, 16, 10);
            }
            c.restore();
        }

        private void arrow(Canvas c, float x1, float y1, float x2, float y2) {
            c.drawLine(x1, y1, x2, y2, p);
            double a = Math.atan2(y2 - y1, x2 - x1), h = 9, w = 0.55;
            c.drawLine(x2, y2, (float) (x2 - h * Math.cos(a - w)), (float) (y2 - h * Math.sin(a - w)), p);
            c.drawLine(x2, y2, (float) (x2 - h * Math.cos(a + w)), (float) (y2 - h * Math.sin(a + w)), p);
        }
    }

    /** 차 옆모습 + 화살표: 내기는 차 안에서 도는 화살표, 외기는 밖에서 들어오는 화살표. 기준 크기 90 × 60. */
    static final class Intake extends View {
        final int kind; // 1 외기, 2 내기
        final float k;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF();

        Intake(Context c, int kind, float k) {
            super(c);
            this.kind = kind;
            this.k = k;
            setLayerType(LAYER_TYPE_SOFTWARE, null);
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(Math.round(90 * k), Math.round(60 * k));
        }

        @Override
        protected void onDraw(Canvas c) {
            c.save();
            c.scale(k, k);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStyle(Paint.Style.STROKE);
            // 차 윤곽
            p.setColor(0xFFCBD5E1);
            p.setStrokeWidth(5);
            Path car = new Path();
            car.moveTo(8, 50);
            car.lineTo(8, 34);
            car.lineTo(24, 14);
            car.lineTo(66, 14);
            car.lineTo(82, 34);
            car.lineTo(82, 50);
            car.close();
            c.drawPath(car, p);
            p.setColor(0xFF38BDF8);
            p.setStrokeWidth(5);
            if (kind == 2) { // 내기: 차 안에서 도는 화살표
                r.set(30, 22, 60, 46);
                c.drawArc(r, 200, 280, false, p);
                float ex = 33f, ey = 28f;
                c.drawLine(ex, ey, ex - 2, ey - 9, p);
                c.drawLine(ex, ey, ex + 8, ey - 4, p);
            } else { // 외기: 밖에서 차 안으로
                c.drawLine(0, 8, 40, 34, p);
                c.drawLine(40, 34, 30, 34, p);
                c.drawLine(40, 34, 36, 24, p);
            }
            c.restore();
        }
    }
}
