package com.palisade.aawidget;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/** 로그 리포트 화면: 왼쪽 안내, 오른쪽 QR. 이 화면은 아무것도 전송하지 않습니다. */
public class LogReportActivity extends Activity {
    private static final int BG = 0xFF0A0E16, TEXT = 0xFFEAF0F7, MUTED = 0xFF8A97A8, LINE = 0xFF1E2A3B, ACCENT = 0xFF4C9DFF;

    /** 화면 높이 720 기준 배율. QR 이 화면 높이를 채우므로 글자도 화면에 맞춥니다. */
    private float k;
    private boolean showText;
    private LogReport.Result report;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        SharedPreferences prefs = getSharedPreferences(OverlayService.PREFS, MODE_PRIVATE);
        I18n.load(prefs);
        k = Math.min(getResources().getDisplayMetrics().widthPixels / 1920f, getResources().getDisplayMetrics().heightPixels / 720f);
        View wait = new View(this);
        wait.setBackgroundColor(BG);
        setContentView(wait);
        new Thread(new Runnable() {
            public void run() {
                final LogReport.Result r = collect();
                runOnUiThread(new Runnable() {
                    public void run() {
                        show(r);
                    }
                });
            }
        }).start();
    }

    /** 상태 줄. 차량값 원본은 넣지 않고 버전·연결 상태만 고릅니다. */
    static List<String> head(String version, SharedPreferences prefs, String line, long now) {
        List<String> h = new ArrayList<String>();
        h.add("[상태]");
        h.add("위젯 " + version);
        h.add("안드로이드 " + android.os.Build.VERSION.RELEASE);
        h.add("차종 " + prefs.getString(CarModels.K_MODEL, "palisade") + " " + prefs.getString(SettingsActivity.K_ENGINE, "diesel"));
        VehicleState s = line == null || line.length() == 0 ? null : VehicleState.parse(line);
        if (s == null) {
            h.add("수집기 응답 없음");
            return h;
        }
        h.add("수집기 " + (s.isFresh(now) ? "정상" : "값이 오래됨") + " " + s.v.get("v"));
        String o = s.v.get("obd"), t = s.v.get("obdTry"), e = s.v.get("obdErr");
        h.add("OBD " + (o == null ? "없음" : o) + (t == null || "0".equals(t) ? "" : " · 다시 시도 " + t + "번") + (e == null ? "" : " · " + e));
        return h;
    }

    private LogReport.Result collect() {
        String ver = "";
        try {
            ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable ignored) {
        }
        String line = OverlayService.readSocket();
        if (line == null || line.length() == 0) line = OverlayService.readFile();
        List<List<String>> logs = new ArrayList<List<String>>();
        logs.add(read(CrashLog.file(this)));
        logs.add(read(new File("/data/local/tmp/palisade-aawidget/report.log")));
        return LogReport.make(head(ver, getSharedPreferences(OverlayService.PREFS, MODE_PRIVATE), line, System.currentTimeMillis()), LogReport.merge(logs));
    }

    /** 바로 앞 파일(.1)까지 이어서 읽습니다. */
    static List<String> read(File f) {
        List<String> l = new ArrayList<String>();
        for (File x : new File[]{new File(f.getPath() + ".1"), f}) {
            try {
                BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(x), "UTF-8"));
                try {
                    for (String s; (s = r.readLine()) != null; ) l.add(s);
                } finally {
                    r.close();
                }
            } catch (Throwable ignored) {
                // 아직 없는 파일
            }
        }
        return l;
    }

    void show(LogReport.Result r) {
        report = r;
        draw();
    }

    void toggleText() {
        showText = !showText;
        draw();
    }

    private void draw() {
        LinearLayout root = new LinearLayout(this);
        root.setBackgroundColor(BG);
        root.setGravity(Gravity.CENTER_VERTICAL);
        root.setPadding(px(72), px(36), px(45), px(36));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(text("로그 리포트", 22, ACCENT, false));
        if (showText) {
            TextView t = text("QR에 담긴 내용", 40, TEXT, true);
            t.setPadding(0, px(10), 0, px(18));
            left.addView(t);
            ScrollView sc = new ScrollView(this);
            TextView body = new TextView(this); // 폰에 뜨는 글과 똑같이 (번역하지 않음)
            body.setText(report.text);
            body.setTextColor(MUTED);
            body.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(19));
            body.setLineSpacing(px(7), 1f);
            sc.addView(body);
            left.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1f));
        } else {
            TextView t = text("폰 카메라로\nQR을 찍어 주세요", 58, TEXT, true);
            t.setLineSpacing(px(6), 1f);
            t.setPadding(0, px(14), 0, px(34));
            left.addView(t);
            step(left, 0, "폰에 내용이 먼저 보여요", "확인하고 보내기를 눌러야 전송돼요. 차에는 인터넷이 없어도 돼요.");
            step(left, 1, "버전 · 차종 · 연결 상태 · 최근 오류", report.dropped > 0 ? "QR에 들어가는 만큼 최근 기록부터 담았어요." : "최근 기록을 모두 담았어요.");
            step(left, 2, "차대번호 · OBD 주소와 PIN · 위치는 빼요", "전화번호와 이메일도 가려요.");
            left.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));
        }
        LinearLayout btns = new LinearLayout(this);
        btns.addView(btn(showText ? "안내 보기" : "담긴 내용 보기", new View.OnClickListener() {
            public void onClick(View v) {
                toggleText();
            }
        }));
        btns.addView(btn("닫기", new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        }));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
        bl.topMargin = px(20);
        left.addView(btns, bl);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(0, -1, 1f);
        ll.rightMargin = px(60);
        root.addView(left, ll);
        root.addView(new Qr(this, report.qr), new LinearLayout.LayoutParams(px(648), -1));
        setContentView(root);
    }

    private void step(LinearLayout parent, int icon, String title, String sub) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, px(15), 0, px(15));
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(px(38), px(38));
        ip.rightMargin = px(26);
        r.addView(new Icon(this, icon), ip);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(text(title, 25, TEXT, false));
        TextView s = text(sub, 19, MUTED, false);
        s.setPadding(0, px(4), 0, 0);
        c.addView(s);
        r.addView(c, new LinearLayout.LayoutParams(0, -2, 1f));
        parent.addView(r);
    }

    private TextView text(String s, int size, int color, boolean light) {
        TextView t = new I18n.Text(this);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size));
        if (light) t.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        return t;
    }

    private TextView btn(String s, View.OnClickListener l) {
        TextView t = text(s, 22, TEXT, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(px(34), 0, px(34), 0);
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x14FFFFFF);
        d.setStroke(Math.max(1, px(1)), LINE);
        d.setCornerRadius(px(32));
        t.setBackground(d);
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, px(64));
        lp.rightMargin = px(14);
        t.setLayoutParams(lp);
        return t;
    }

    private int px(float n) {
        return Math.round(n * k);
    }

    /** QR 그림. 칸이 정수 픽셀이어야 폰이 잘 읽습니다. 둘레 4칸은 비워 둡니다 (규격). */
    static final class Qr extends View {
        private final boolean[][] m;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Qr(Context c, boolean[][] m) {
            super(c);
            this.m = m;
        }

        @Override
        protected void onDraw(Canvas cv) {
            if (m == null) return;
            int n = m.length + 8, u = Math.max(1, Math.min(getWidth(), getHeight()) / n);
            int x0 = (getWidth() - u * n) / 2, y0 = (getHeight() - u * n) / 2;
            p.setAntiAlias(true);
            p.setColor(0xFFFFFFFF);
            cv.drawRoundRect(new RectF(x0, y0, x0 + u * n, y0 + u * n), u * 3, u * 3, p);
            p.setAntiAlias(false);
            p.setColor(0xFF000000);
            for (int y = 0; y < m.length; y++) for (int x = 0; x < m.length; x++) if (m[y][x]) {
                int a = x0 + (x + 4) * u, b = y0 + (y + 4) * u;
                cv.drawRect(a, b, a + u, b + u, p);
            }
        }
    }

    /** 선 아이콘: 0 폰, 1 목록, 2 방패 */
    static final class Icon extends View {
        private final int code;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Icon(Context c, int code) {
            super(c);
            this.code = code;
            p.setStyle(Paint.Style.STROKE);
            p.setColor(ACCENT);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        protected void onDraw(Canvas c) {
            float u = Math.min(getWidth(), getHeight()) / 24f;
            c.save();
            c.scale(u, u);
            p.setStrokeWidth(1.4f);
            if (code == 0) {
                c.drawRoundRect(new RectF(6.5f, 2.5f, 17.5f, 21.5f), 2.5f, 2.5f, p);
                c.drawLine(10.5f, 18.5f, 13.5f, 18.5f, p);
            } else if (code == 1) {
                for (int i = 0; i < 3; i++) {
                    float y = 6.5f + i * 5.5f;
                    c.drawPoint(4f, y, p);
                    c.drawLine(8f, y, i == 2 ? 15f : 20f, y, p);
                }
            } else {
                android.graphics.Path s = new android.graphics.Path();
                s.moveTo(12, 2.5f);
                s.lineTo(19.5f, 5.5f);
                s.lineTo(19.5f, 11.5f);
                s.cubicTo(19.5f, 16.5f, 16, 20, 12, 21.5f);
                s.cubicTo(8, 20, 4.5f, 16.5f, 4.5f, 11.5f);
                s.lineTo(4.5f, 5.5f);
                s.close();
                c.drawPath(s, p);
                c.drawLine(8.8f, 12f, 11.2f, 14.3f, p);
                c.drawLine(11.2f, 14.3f, 15.4f, 9.6f, p);
            }
            c.restore();
        }
    }
}
