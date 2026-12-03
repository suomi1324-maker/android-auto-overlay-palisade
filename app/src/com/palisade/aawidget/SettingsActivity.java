package com.palisade.aawidget;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 상태 창 설정: 언제 띄울지, 어느 모서리, 배경 진하기, 미리보기, 수집기 연결 상태. */
public class SettingsActivity extends Activity {

    private SharedPreferences prefs;
    private TextView fuelInfo, diagInfo, eventInfo;
    private volatile Integer lastFuelLevel;
    private TextView info;
    private final Handler h = new Handler();
    private LinearLayout modeRow, cornerRow, alphaRow, itemBox, sizeRow;

    static final String[][] MODES = {{"aa", "안드로이드 오토일 때"}, {"always", "항상"}, {"off", "끄기"}};
    static final String[] CORNERS = {"왼쪽 위", "오른쪽 위", "왼쪽 아래", "오른쪽 아래"};
    static final int[] ALPHAS = {50, 70, 85, 100};
    static final int[] SIZES = {60, 75, 90, 100, 120, 140};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences(OverlayService.PREFS, MODE_PRIVATE);
        startService(new Intent(this, OverlayService.class));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(48, 32, 48, 32);
        col.setBackgroundColor(0xFF060B12);

        col.addView(title("안드로이드 오토 상태 창"));
        col.addView(small("안드로이드 오토 화면 구석에 주행가능거리, 연료, 에어컨 설정 온도, 12V 배터리를 띄웁니다. "
                + "창을 누르면 작게/크게, 끌면 위치 이동, 길게 누르면 이 설정 화면이 열립니다."));

        col.addView(label("언제 띄울까요"));
        modeRow = row();
        col.addView(modeRow);
        col.addView(label("항목마다 나올 줄 (누를 때마다 큰 줄 → 2줄 → 3줄 → 끔) · 아래 몇 개는 켜기/끄기"));
        itemBox = new LinearLayout(this);
        itemBox.setOrientation(LinearLayout.VERTICAL);
        col.addView(itemBox);
        col.addView(label("위치 (창을 끌어서 옮겨도 됩니다)"));
        cornerRow = row();
        col.addView(cornerRow);
        col.addView(label("창 크기 (글자도 같이 바뀝니다)"));
        sizeRow = row();
        col.addView(sizeRow);
        col.addView(label("배경 진하기"));
        alphaRow = row();
        col.addView(alphaRow);

        Button preview = button("15초 미리보기");
        preview.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startService(new Intent(OverlayService.ACTION_PREVIEW, null,
                        SettingsActivity.this, OverlayService.class));
                moveTaskToBack(true);
            }
        });
        col.addView(preview);

        col.addView(label("연료 (주행가능거리로 추정)"));
        col.addView(small("이 차는 연료량 값을 주지 않습니다 (게이지 단계로 보이던 값은 주유 전후 모두 13이라 연료량이 아니었습니다). "
                + "가득 주유한 직후 아래 버튼을 누르면 그때 주행가능거리를 100%로 보고, 연료 칸과 막대를 그 비율로 보여 줍니다. "
                + "저장 전에는 연료 칸과 막대가 나오지 않습니다."));
        fuelInfo = small("");
        col.addView(fuelInfo);
        LinearLayout fuelRow = row();
        Button setFull = button("지금이 가득 → 저장");
        setFull.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Integer lvl = lastFuelLevel;
                if (lvl == null || lvl <= 0) {
                    fuelInfo.setText("지금 주행가능거리를 읽지 못해서 저장하지 않았습니다. 수집기 연결을 확인하세요.");
                    return;
                }
                prefs.edit().putInt(OverlayService.K_FUEL_FULL, lvl).commit();
                changed();
                showFuelInfo();
            }
        });
        Button clearFull = button("초기화");
        clearFull.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().remove(OverlayService.K_FUEL_FULL).commit();
                changed();
                showFuelInfo();
            }
        });
        fuelRow.addView(setFull);
        fuelRow.addView(clearFull);
        col.addView(fuelRow);

        col.addView(label("미디어 곡 정보"));
        col.addView(small("안드로이드 오토에서 음악을 틀어 둔 채로 아래 버튼을 누르면, 곡 제목이 어디로 오는지 찾는 기록을 "
                + "USB의 palisade-aawidget 폴더에 저장합니다. 그 파일을 보내 주시면 제목·가수 표시를 맞춥니다."));
        diagInfo = small("");
        col.addView(diagInfo);
        Button diag = button("미디어 진단 저장 (USB)");
        diag.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                diagInfo.setText("저장 중… (10~30초)");
                new Thread(new Runnable() {
                    public void run() {
                        final String r = requestDiag();
                        runOnUiThread(new Runnable() {
                            public void run() {
                                diagInfo.setText(r);
                            }
                        });
                    }
                }).start();
            }
        });
        col.addView(diag);

        col.addView(label("계기판 값 찾기 (TPMS·요소수 등)"));
        col.addView(small("순정 서비스가 알림으로만 보내는 값을 3분 동안 기록해 USB의 palisade-aawidget 폴더에 저장합니다. "
                + "누르고 그대로 3분 기다려 주세요. 주행하거나 문·창문·선루프를 여닫으면 더 많이 잡힙니다."));
        eventInfo = small("");
        col.addView(eventInfo);
        Button rec = button("이벤트 기록 3분 (USB)");
        rec.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                eventInfo.setText("기록 중… 3분 뒤 끝납니다");
                new Thread(new Runnable() {
                    public void run() {
                        final String r = request(47822, 240000);
                        runOnUiThread(new Runnable() {
                            public void run() {
                                eventInfo.setText(r);
                            }
                        });
                    }
                }).start();
            }
        });
        col.addView(rec);

        col.addView(label("지금 읽은 값"));
        info = small("");
        col.addView(info);

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setContentView(sv);
        rebuildChoices();
    }

    @Override
    protected void onResume() {
        super.onResume();
        h.post(refresh);
    }

    @Override
    protected void onPause() {
        h.removeCallbacks(refresh);
        super.onPause();
    }

    private final Runnable refresh = new Runnable() {
        public void run() {
            new Thread(new Runnable() {
                public void run() {
                    String line = OverlayService.readSocket();
                    if (line == null || line.length() == 0) line = OverlayService.readFile();
                    final String txt = describe(line);
                    if (line != null && line.length() > 0) {
                        VehicleState st = VehicleState.parse(line);
                        if (st.isFresh(System.currentTimeMillis())) lastFuelLevel = st.rangeKm();
                    }
                    runOnUiThread(new Runnable() {
                        public void run() {
                            info.setText(txt);
                            showFuelInfo();
                        }
                    });
                }
            }).start();
            h.postDelayed(this, 2000);
        }
    };

    static String requestDiag() {
        return request(47821, 90000);
    }

    static String request(int port, int timeoutMs) {
        java.net.Socket s = new java.net.Socket();
        try {
            s.connect(new java.net.InetSocketAddress("127.0.0.1", port), 1000);
            s.setSoTimeout(timeoutMs);
            String r = OverlayService.readAll(s.getInputStream());
            return r == null || r.length() == 0 ? "수집기가 답하지 않았습니다." : r;
        } catch (Throwable t) {
            return "수집기에 연결하지 못했습니다 (새 패키지로 업데이트 후 다시 시도): " + t.getClass().getSimpleName();
        } finally {
            try {
                s.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private void showFuelInfo() {
        int full = prefs.getInt(OverlayService.K_FUEL_FULL, 0);
        Integer now = lastFuelLevel;
        fuelInfo.setText("지금 주행가능 " + (now == null ? "--" : now + " km") + " · 가득 "
                + (full > 0 ? full + " km로 저장됨" : "저장 안 됨"));
    }

    static String describe(String line) {
        if (line == null || line.length() == 0) {
            return "수집기에 연결하지 못했습니다. NEMESIS 매니저에서 'Palisade 안드로이드 오토 위젯' 서비스가 켜져 있는지 확인하세요.";
        }
        VehicleState s = VehicleState.parse(line);
        StringBuilder sb = new StringBuilder();
        sb.append(s.isFresh(System.currentTimeMillis()) ? "수집기 연결됨\n" : "수집기 값이 오래됨\n");
        sb.append("주행가능 ").append(s.range()).append(" · 에어컨 설정 ").append(s.acTemp())
                .append(" · 12V ").append(s.battery())
                .append(" · 에어컨 상태값 ").append(s.v.get("acOn") == null ? "--" : s.v.get("acOn")).append('\n');
        sb.append(s.detailLine()).append('\n');
        sb.append("경고: ").append(s.warnings().isEmpty() ? "없음" : OverlayService.join(s.warnings())).append('\n');
        sb.append("원본: ").append(line);
        return sb.toString();
    }

    private void rebuildChoices() {
        itemBox.removeAllViews();
        // 값마다 나올 줄: 누를 때마다 큰 줄 → 2줄 → 3줄 → 끔. 같은 줄 안에서는 이 목록 순서대로 나옵니다.
        // 한 줄에 3개씩 같은 폭으로 놓습니다 (5개씩이면 긴 이름이 화면 밖으로 밀려 눌리지 않았습니다).
        java.util.List<Button> buttons = new java.util.ArrayList<Button>();
        for (final String[] it : VehicleState.VALUES) {
            final int ln = OverlayService.lineOf(prefs, it[0]);
            Button bt = choice(it[1] + ": " + LINE_NAMES[ln], ln != 0);
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putInt(OverlayService.K_LINE_PREFIX + it[0], (ln + 1) % 4).commit();
                    changed();
                }
            });
            buttons.add(bt);
        }
        for (final String[] it : VehicleState.ITEMS) {
            final String key = OverlayService.K_SHOW_PREFIX + it[0];
            final boolean on = prefs.getBoolean(key, VehicleState.defaultOn(it[0]));
            Button bt = choice(it[1] + (on ? " 켜짐" : " 꺼짐"), on);
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putBoolean(key, !on).commit();
                    changed();
                }
            });
            buttons.add(bt);
        }
        LinearLayout r = null;
        for (int i = 0; i < buttons.size(); i++) {
            if (i % 3 == 0) {
                r = row();
                itemBox.addView(r, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT));
            }
            r.addView(buttons.get(i), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        // 마지막 줄 빈칸 채우기 (버튼 폭이 다른 줄과 같게)
        for (int k = buttons.size() % 3; k > 0 && k < 3; k++) {
            r.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        }
        modeRow.removeAllViews();
        String mode = prefs.getString(OverlayService.K_MODE, "aa");
        for (final String[] m : MODES) {
            Button bt = choice(m[1], m[0].equals(mode));
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putString(OverlayService.K_MODE, m[0]).commit();
                    changed();
                }
            });
            modeRow.addView(bt);
        }
        cornerRow.removeAllViews();
        int corner = prefs.getInt(OverlayService.K_CORNER, 1);
        for (int i = 0; i < CORNERS.length; i++) {
            final int c = i;
            Button bt = choice(CORNERS[i], i == corner);
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    // 모서리를 고르면 끌어서 옮긴 위치는 지웁니다.
                    prefs.edit().putInt(OverlayService.K_CORNER, c)
                            .remove(OverlayService.K_POS_X).remove(OverlayService.K_POS_Y).commit();
                    changed();
                }
            });
            cornerRow.addView(bt);
        }
        sizeRow.removeAllViews();
        int size = prefs.getInt(OverlayService.K_SIZE, 100);
        for (final int z : SIZES) {
            Button bt = choice(z + "%", z == size);
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putInt(OverlayService.K_SIZE, z).commit();
                    changed();
                }
            });
            sizeRow.addView(bt);
        }
        alphaRow.removeAllViews();
        int alpha = prefs.getInt(OverlayService.K_ALPHA, 80);
        for (final int a : ALPHAS) {
            Button bt = choice(a + "%", Math.abs(a - alpha) <= 5);
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putInt(OverlayService.K_ALPHA, a).commit();
                    changed();
                }
            });
            alphaRow.addView(bt);
        }
    }

    private void changed() {
        rebuildChoices();
        // 바꾼 모양을 바로 볼 수 있게 15초 미리보기로 다시 그립니다.
        startService(new Intent(OverlayService.ACTION_PREVIEW, null, this, OverlayService.class));
    }

    private TextView title(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(Color.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, 40);
        return t;
    }

    private TextView label(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(0xFF38BDF8);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, 26);
        t.setPadding(0, 28, 0, 8);
        return t;
    }

    private TextView small(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(0xFFCBD5E1);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, 22);
        return t;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.LEFT);
        return r;
    }

    private Button button(String s) {
        Button bt = new Button(this);
        bt.setText(s);
        bt.setTextSize(TypedValue.COMPLEX_UNIT_PX, 26);
        return bt;
    }

    static final String[] LINE_NAMES = {"끔", "큰 줄", "2줄", "3줄"};

    private Button choice(String s, boolean on) {
        Button bt = button(on ? "● " + s : s);
        bt.setTextColor(on ? 0xFF38BDF8 : Color.WHITE);
        return bt;
    }
}
