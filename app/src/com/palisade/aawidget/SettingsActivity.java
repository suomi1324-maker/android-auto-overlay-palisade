package com.palisade.aawidget;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.RelativeSizeSpan;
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
    private TextView fuelInfo, eventInfo, obdInfo, recentApps;
    private volatile Integer lastFuelLevel;
    private TextView info, previewRange, previewAmbient, previewBattery;
    private ScrollView settingsScroll, previewScroll;
    private static final int BG = 0xFF0B111D, RAIL = 0xFF111A29, SURFACE = 0xFF141F30;
    private static final int STROKE = 0xFF3C5068, TEXT = 0xFFF1F6FC, MUTED = 0xFFBDCBDB;
    private static final int ACCENT = 0xFF9AD3F6, INK = 0xFF0A2538;
    private final Handler h = new Handler();
    private LinearLayout widthRow;
    private LinearLayout modeRow, cornerRow, alphaRow, itemBox, sizeRow, textColorRow, bgColorRow, themeRow, themeRow2, themeRow3, tabRow, fontBox;
    static final String K_LABS = "labsCenterMap";
    static final String[] TABS = {"기본", "항목", "모양", "고급"}; // 연료는 기본 탭, 점검·조사·음성은 고급 탭
    static final String[] FONT_LINES = {"큰 줄", "2줄", "3줄", "경고 줄"};
    private final LinearLayout[] pages = new LinearLayout[TABS.length];
    private static int tab = 0;

    static final String[][] MODES = {{DisplayMode.PROJECTION, "AA/CARPLAY"}, {DisplayMode.ALWAYS, "항상"}, {DisplayMode.OFF, "끄기"}};
    static final String[] CORNERS = {"왼쪽 위", "오른쪽 위", "왼쪽 아래", "오른쪽 아래"};
    static final int[] TRANSPARENCY = {0, 20, 40, 60, 80, 100}; // 배경 투명도 % (100 = 완전 투명)
    static final int[] SIZES = {60, 75, 90, 100, 120, 140};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences(OverlayService.PREFS, MODE_PRIVATE);
        I18n.load(prefs);
        startService(new Intent(this, OverlayService.class));

        LinearLayout root = row();
        root.setBackgroundColor(BG);
        tabRow = column();
        tabRow.setGravity(Gravity.CENTER_VERTICAL);
        tabRow.setPadding(0, dp(12), 0, dp(12));
        tabRow.setBackgroundColor(RAIL);
        root.addView(tabRow, new LinearLayout.LayoutParams(dp(94), -1));

        LinearLayout main = column();
        main.setPadding(dp(24), dp(15), dp(24), dp(12));
        root.addView(main, new LinearLayout.LayoutParams(0, -1, 1f));

        String ver = "";
        try {
            ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable ignored) {
        }
        LinearLayout header = row();
        header.setGravity(Gravity.BOTTOM);
        header.addView(title("위젯 설정"), new LinearLayout.LayoutParams(0, -2, 1f));
        header.addView(small(ver));
        main.addView(header, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout body = row();
        body.setPadding(0, dp(7), 0, 0);
        main.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));

        settingsScroll = new ScrollView(this);
        settingsScroll.setFillViewport(true);
        settingsScroll.setVerticalScrollBarEnabled(false);
        body.addView(settingsScroll, new LinearLayout.LayoutParams(0, -1, 1.15f));
        LinearLayout col = column();
        settingsScroll.addView(col);
        for (int i = 0; i < TABS.length; i++) {
            pages[i] = column();
            col.addView(pages[i]);
        }
        previewScroll = new ScrollView(this);
        previewScroll.setVerticalScrollBarEnabled(false);
        body.addView(previewScroll, new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout previewPane = column();
        previewPane.setPadding(dp(16), dp(14), 0, 0);
        previewScroll.addView(previewPane);

        // 기본
        LinearLayout p = pages[0];
        p.addView(label("표시 모드"));
        modeRow = column();
        p.addView(modeRow, new LinearLayout.LayoutParams(-1, -2));
        // 언어 선택은 기본 탭이 차지하는 높이를 줄이도록 한 줄에 둡니다.
        LinearLayout langRow = row();
        langRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView langLabel = label("언어 / Language");
        langLabel.setPadding(0, 0, dp(8), 0);
        langRow.addView(langLabel, new LinearLayout.LayoutParams(0, -2, 1f));
        final int curLang = "en".equals(prefs.getString(I18n.K_LANG, "ko")) ? 1 : 0;
        Button language = button(I18n.LANG_NAMES[curLang] + "  ▾");
        language.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new android.app.AlertDialog.Builder(SettingsActivity.this)
                        .setTitle(I18n.t("언어 / Language"))
                        .setSingleChoiceItems(I18n.LANG_NAMES, curLang, new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface dialog, int which) {
                                dialog.dismiss();
                                if (which == curLang) return;
                                prefs.edit().putString(I18n.K_LANG, I18n.LANGS[which]).apply();
                                I18n.load(prefs);
                                startService(new Intent(OverlayService.ACTION_REFRESH, null, SettingsActivity.this, OverlayService.class));
                                recreate();
                            }
                        }).setNegativeButton(I18n.t("닫기"), null).show();
            }
        });
        langRow.addView(language, new LinearLayout.LayoutParams(0, -2, 1.3f));
        LinearLayout.LayoutParams langParams = new LinearLayout.LayoutParams(-1, -2);
        langParams.topMargin = dp(10);
        p.addView(langRow, langParams);
        p.addView(label("위치 (창을 끌어서 옮겨도 됩니다)"));
        cornerRow = column();
        p.addView(cornerRow, new LinearLayout.LayoutParams(-1, -2));
        p.addView(label("창 크기 (전체)"));
        sizeRow = column();
        p.addView(sizeRow, new LinearLayout.LayoutParams(-1, -2));
        p.addView(label("위젯 폭 (미디어 칸에 맞추기)"));
        p.addView(small("안드로이드 오토 오른쪽 미디어 칸 폭에 맞춰 두면 위젯이 그 칸 밖으로 넘어가지 않아요. − / + 로 1%씩 맞추고, 위치는 위젯을 끌어서 맞추세요."));
        widthRow = row();
        p.addView(widthRow, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout metrics = row();
        metrics.setPadding(dp(8), dp(16), dp(8), dp(16));
        metrics.setBackground(panel(SURFACE, STROKE, 9));
        previewRange = addMetric(metrics, "주행 가능 거리");
        previewAmbient = addMetric(metrics, "외기 온도");
        previewBattery = addMetric(metrics, "배터리");
        previewPane.addView(metrics, new LinearLayout.LayoutParams(-1, -2));

        Button preview = choice("15초 미리보기", true);
        preview.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startService(new Intent(OverlayService.ACTION_PREVIEW, null,
                        SettingsActivity.this, OverlayService.class));
                moveTaskToBack(true);
            }
        });
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(-1, -2);
        previewParams.topMargin = dp(12);
        previewPane.addView(preview, previewParams);

        // 항목
        p = pages[1];
        itemBox = new LinearLayout(this);
        itemBox.setOrientation(LinearLayout.VERTICAL);
        p.addView(itemBox);

        // 모양 (테마·글씨·색)
        p = pages[2];
        p.addView(label("테마"));
        p.addView(small("테마를 고르면 테마 색으로 시작하고, 아래에서 글자색·배경색을 고르면 그 색이 테마 위에 적용됩니다. 투명도·크기는 모든 테마에 적용됩니다."));
        themeRow = row();
        p.addView(themeRow);
        themeRow2 = row();
        p.addView(themeRow2);
        themeRow3 = row(); // 디지털 계기판 두 가지
        p.addView(themeRow3);
        p.addView(label("줄마다 글씨 크기"));
        fontBox = new LinearLayout(this);
        fontBox.setOrientation(LinearLayout.VERTICAL);
        p.addView(fontBox);
        p.addView(label("글자색"));
        textColorRow = row();
        p.addView(textColorRow);
        p.addView(label("배경색"));
        bgColorRow = row();
        p.addView(bgColorRow);
        p.addView(label("배경 투명도 (100% = 완전 투명)"));
        alphaRow = row();
        p.addView(alphaRow);

        // 연료 (기본 탭 아래쪽)
        p = pages[0];
        p.addView(label("연료 (주행가능거리로 추정)"));
        p.addView(small("지금까지 본 가장 큰 주행가능거리를 100%로 봅니다. 주유해서 더 커지면 자동으로 새 최대치가 됩니다."));
        fuelInfo = small("");
        p.addView(fuelInfo);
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
        Button clearFull = button("최대치 지우기");
        clearFull.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().remove(OverlayService.K_FUEL_FULL).commit();
                changed();
                showFuelInfo();
            }
        });
        fuelRow.addView(setFull);
        fuelRow.addView(clearFull);
        p.addView(fuelRow);

        // 고급: 점검 · 조사 · 음성
        p = pages[3];
        p.addView(label("최근 화면에 나온 앱 (카플레이에서 안 뜨면 이 목록을 보내 주세요)"));
        recentApps = small("");
        p.addView(recentApps);
        p.addView(label("지금 읽은 값"));
        info = small("");
        p.addView(info);
        p.addView(label("계기판 값 찾기"));
        p.addView(small("3분 동안 기록해 USB의 palisade-aawidget 폴더에 저장합니다."));
        eventInfo = small("");
        p.addView(eventInfo);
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
        p.addView(rec);

        p.addView(label("OBD 어댑터 (블루투스)"));
        p.addView(small("주변 블루투스 기기를 찾아 OBD 어댑터를 고르거나 주소(MAC)를 직접 넣습니다. 여기서 고른 주소가 USB 의 palisade-obd.conf 보다 먼저 쓰입니다. 처음 쓰는 어댑터는 고른 뒤 'OBD 점검 실행' 을 한 번 눌러 페어링하세요."));
        final TextView adInfo = small("");
        p.addView(adInfo);
        final Runnable showAdapter = new Runnable() {
            public void run() {
                new Thread(new Runnable() {
                    public void run() {
                        final String r = sendFor(47827, "?\n", 3000);
                        runOnUiThread(new Runnable() {
                            public void run() {
                                adInfo.setText(adapterText(r));
                            }
                        });
                    }
                }).start();
            }
        };
        showAdapter.run();
        Button scan = button("어댑터 검색 (약 20초)");
        scan.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                adInfo.setText(I18n.t("검색 중… (실시간 OBD 읽기는 잠시 멈춥니다)"));
                new Thread(new Runnable() {
                    public void run() {
                        final String r = sendFor(47827, "scan\n", 60000);
                        runOnUiThread(new Runnable() {
                            public void run() {
                                pickAdapter(r, adInfo, showAdapter);
                            }
                        });
                    }
                }).start();
            }
        });
        p.addView(scan);
        Button typeMac = button("주소 직접 입력");
        typeMac.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final android.widget.EditText et = new android.widget.EditText(SettingsActivity.this);
                et.setHint("00:11:22:33:44:55");
                et.setSingleLine(true);
                new android.app.AlertDialog.Builder(SettingsActivity.this)
                        .setTitle(I18n.t("어댑터 주소 (MAC)"))
                        .setView(et)
                        .setPositiveButton(I18n.english() ? "Save" : "저장", new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface d, int w) {
                                saveMac(et.getText().toString().trim(), adInfo, showAdapter);
                            }
                        })
                        .setNeutralButton(I18n.t("지우기"), new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface d, int w) {
                                saveMac("", adInfo, showAdapter);
                            }
                        })
                        .setNegativeButton(I18n.t("닫기"), null)
                        .show();
            }
        });
        p.addView(typeMac);

        p.addView(label("OBD 점검"));
        p.addView(small("지원 PID 개수, 값, 고장코드를 한 번 읽어 USB 의 palisade-obd 폴더에 저장합니다 (1~5분, 읽기 전용, 어디로도 보내지 않음)."));
        obdInfo = small("");
        p.addView(obdInfo);
        Button ob = button("OBD 점검 실행");
        ob.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                obdInfo.setText("시작하는 중…");
                new Thread(new Runnable() {
                    public void run() {
                        final String r = request(47823, 30000);
                        runOnUiThread(new Runnable() {
                            public void run() {
                                obdInfo.setText(r);
                            }
                        });
                    }
                }).start();
            }
        });
        p.addView(ob);

        p.addView(label("OBD 연결"));
        p.addView(small("끄면 OBD 어댑터에 연결하지 않고, 연결돼 있으면 바로 끊습니다. OBD 값은 비고 순정 값만 나옵니다. 다시 켜면 몇 초 안에 연결합니다. 헤드유닛을 껐다 켜도 고른 상태가 유지됩니다."));
        final Button obdOn = button("OBD 연결: 확인 중");
        final String[] obdNow = {null};
        final Runnable showObdOn = new Runnable() {
            public void run() {
                obdOn.setText("disabled".equals(obdNow[0]) ? "OBD 연결: 꺼짐" : "enabled".equals(obdNow[0]) ? "OBD 연결: 켜짐" : "OBD 연결: 확인 중");
            }
        };
        final Runnable askObdOn = new Runnable() {
            public void run() {
                final String cmd = obdNow[0] == null ? "S" : "disabled".equals(obdNow[0]) ? "E" : "D";
                new Thread(new Runnable() {
                    public void run() {
                        final String r = send(OBD_SLEEP_PORT, cmd);
                        runOnUiThread(new Runnable() {
                            public void run() {
                                if ("enabled".equals(r) || "disabled".equals(r)) {
                                    obdNow[0] = r;
                                } else {
                                    android.widget.Toast.makeText(SettingsActivity.this, I18n.t(r), android.widget.Toast.LENGTH_LONG).show();
                                }
                                showObdOn.run();
                            }
                        });
                    }
                }).start();
            }
        };
        showObdOn.run();
        askObdOn.run();
        obdOn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (obdNow[0] != null) askObdOn.run();
            }
        });
        p.addView(obdOn);

        p.addView(label("차종 · 엔진"));
        p.addView(small("5세대 내비 현대·기아·제네시스 차를 고를 수 있습니다. 엔진 종류에 따라 OBD 로 읽는 값이 다릅니다. 가솔린·하이브리드·LPG 는 DPF·요소수 같은 디젤 값을 묻지 않고 목록에서 숨기며 촉매 온도·연료 보정·점화 시기·연료 잔량을 읽습니다. 전기차는 엔진·변속기 값을 묻지 않습니다."));
        final Button modelBtn = button("");
        final LinearLayout engRow = row();
        final Runnable[] showEng = new Runnable[1];
        final Runnable sendEng = new Runnable() {
            public void run() {
                String e = prefs.getString(K_ENGINE, "diesel");
                final String cmd = "ev".equals(e) ? "V" : "diesel".equals(e) ? "L" : "G";
                new Thread(new Runnable() {
                    public void run() {
                        send(OBD_SLEEP_PORT, cmd);
                    }
                }).start();
            }
        };
        showEng[0] = new Runnable() {
            public void run() {
                String[] m = CarModels.get(prefs.getString(CarModels.K_MODEL, "palisade"));
                modelBtn.setText(I18n.t("차종: ") + CarModels.name(m));
                String cur = prefs.getString(K_ENGINE, "diesel");
                // 고른 차종에 없는 엔진이면 그 차종의 첫 엔진으로 바꿉니다.
                boolean has = false;
                for (String[] e : CarModels.ENGINES) if (m[3].contains(e[0]) && e[1].equals(cur)) has = true;
                if (!has) {
                    for (String[] e : CarModels.ENGINES) if (m[3].contains(e[0])) {
                        cur = e[1];
                        break;
                    }
                    prefs.edit().putString(K_ENGINE, cur).apply();
                    sendEng.run();
                }
                engRow.removeAllViews();
                for (final String[] e : CarModels.ENGINES) {
                    if (!m[3].contains(e[0])) continue;
                    Button b = button((e[1].equals(cur) ? "✓ " : "") + I18n.t(e[2]));
                    b.setTextColor(e[1].equals(cur) ? 0xFF38BDF8 : TEXT);
                    b.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            prefs.edit().putString(K_ENGINE, e[1]).apply();
                            showEng[0].run();
                            sendEng.run();
                            changed();
                        }
                    });
                    engRow.addView(b, new LinearLayout.LayoutParams(0, -2, 1f));
                }
            }
        };
        modelBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String[] names = new String[CarModels.LIST.length];
                int sel = 0;
                String curKey = prefs.getString(CarModels.K_MODEL, "palisade");
                for (int i = 0; i < names.length; i++) {
                    names[i] = CarModels.name(CarModels.LIST[i]);
                    if (CarModels.LIST[i][0].equals(curKey)) sel = i;
                }
                new android.app.AlertDialog.Builder(SettingsActivity.this)
                        .setTitle(I18n.t("차종"))
                        .setSingleChoiceItems(names, sel, new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface d, int which) {
                                prefs.edit().putString(CarModels.K_MODEL, CarModels.LIST[which][0]).apply();
                                showEng[0].run();
                                changed();
                                d.dismiss();
                            }
                        })
                        .setNegativeButton(I18n.t("닫기"), null)
                        .show();
            }
        });
        showEng[0].run();
        sendEng.run(); // 수집기 쪽 표시 파일을 설정과 맞춥니다
        p.addView(modelBtn);
        p.addView(engRow);

        p.addView(label("시동 끄면 어댑터 절전 (시험)"));
        p.addView(small("OBD 단자는 시동을 꺼도 전원이 살아 있어 어댑터가 배터리를 씁니다. 켜 두면 차가 답하지 않을 때(시동 꺼짐) 어댑터에 절전 명령(ATLP)을 보내고, 시동을 다시 걸 때까지 연결하지 않습니다. 차에는 아무것도 보내지 않습니다. 값싼 복제 어댑터는 이 명령을 무시할 수 있습니다."));
        final Button slp = button("");
        final Runnable showSleep = new Runnable() {
            public void run() {
                slp.setText(prefs.getBoolean("obdSleep", false) ? "어댑터 절전: 켜짐" : "어댑터 절전: 꺼짐");
            }
        };
        showSleep.run();
        slp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final boolean on = !prefs.getBoolean("obdSleep", false);
                prefs.edit().putBoolean("obdSleep", on).apply();
                showSleep.run();
                new Thread(new Runnable() {
                    public void run() {
                        final String r = send(OBD_SLEEP_PORT, on ? "1" : "0");
                        runOnUiThread(new Runnable() {
                            public void run() {
                                if (!"on".equals(r) && !"off".equals(r)) {
                                    prefs.edit().putBoolean("obdSleep", !on).apply();
                                    showSleep.run();
                                    android.widget.Toast.makeText(SettingsActivity.this, I18n.t(r), android.widget.Toast.LENGTH_LONG).show();
                                }
                            }
                        });
                    }
                }).start();
            }
        });
        p.addView(slp);

        p.addView(label("고장코드 지우기"));
        p.addView(small("저장된 고장코드를 USB 에 기록한 뒤 한 번 지웁니다. 시동을 끄고 전원(IGN ON)만 켠 정차 상태에서만 지우고, 엔진이 돌고 있으면 지우지 않습니다 (1~5분)."));
        final TextView clrInfo = small("");
        p.addView(clrInfo);
        Button cl = button("고장코드 지우기");
        cl.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new android.app.AlertDialog.Builder(SettingsActivity.this)
                        .setTitle(I18n.t("고장코드 지우기"))
                        .setMessage(I18n.t("차량의 고장코드와 경고등 기록이 지워집니다. 지우기 전 코드는 USB 에 남깁니다. 고장 원인이 고쳐지지 않았으면 경고등이 다시 켜집니다. 계속할까요?"))
                        .setPositiveButton(I18n.t("지우기"), new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface d, int w) {
                                clrInfo.setText(I18n.t("시작하는 중…"));
                                new Thread(new Runnable() {
                                    public void run() {
                                        final String r = request(47825, 30000);
                                        runOnUiThread(new Runnable() {
                                            public void run() {
                                                clrInfo.setText(r);
                                            }
                                        });
                                    }
                                }).start();
                            }
                        })
                        .setNegativeButton(I18n.t("닫기"), null)
                        .show();
            }
        });
        p.addView(cl);

        p.addView(label("열선·통풍·창문·공조 조사 (읽기 전용)"));
        p.addView(small("열선·통풍 자동 켜기를 만들기 전 조사입니다. 순정 공조·차체 서비스의 열선·통풍·창문·에어컨·히터 함수 목록과 관련 시스템 파일을 USB palisade-climate 폴더에 복사합니다 (수십 MB, 1~3분). 차에는 아무것도 보내지 않습니다."));
        final TextView climInfo = small("");
        p.addView(climInfo);
        Button cb = button("차량 제어 조사 실행");
        cb.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                climInfo.setText("조사 중… (1~3분)");
                new Thread(new Runnable() {
                    public void run() {
                        final String r = request(47824, 300000);
                        runOnUiThread(new Runnable() {
                            public void run() {
                                climInfo.setText(r);
                            }
                        });
                    }
                }).start();
            }
        });
        p.addView(cb);

        p.addView(label("미디어 진단 (1.0.3)"));
        p.addView(small("곡 제목·가수가 안 나올 때: 블루투스·라디오·안드로이드 오토·카플레이 중 하나로 음악을 틀어 둔 채 누르세요. 소스마다 한 번씩. USB palisade-aawidget 폴더에 저장합니다. 위치·전화번호가 든 줄은 빼고 저장합니다."));
        final TextView mdInfo = small("");
        p.addView(mdInfo);
        Button mb = button("미디어 진단 저장");
        mb.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                mdInfo.setText("저장 중… (1~2분)");
                final String app = "앱이 받은 곡 정보: " + MediaListener.debug();
                new Thread(new Runnable() {
                    public void run() {
                        final String r = request(47821, 240000);
                        runOnUiThread(new Runnable() {
                            public void run() {
                                mdInfo.setText(r + "\n" + app);
                            }
                        });
                    }
                }).start();
            }
        });
        p.addView(mb);

        p.addView(label("음성 안내"));
        p.addView(small("DPF 재생이 시작되면 한 번 읽어 줍니다: \"" + OverlayService.DPF_SPEECH + "\""));
        java.io.File vf = OverlayService.voiceFile("dpf");
        p.addView(small(vf != null ? "녹음 파일 사용: " + vf.getName() + " (음성 엔진 설정은 파일이 없을 때만 씀)"
                : "녹음 파일 없음: USB 의 palisade-voice/dpf.mp3 를 넣고 다시 켜면 그 목소리로 나옵니다. 지금은 음성 엔진으로 읽습니다."));
        final TextView ttsInfo = small(prefs.getString(OverlayService.K_TTS_STATUS, "아직 읽은 적 없음"));
        p.addView(ttsInfo);
        Button tb = button("음성 시험");
        tb.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startService(new Intent(OverlayService.ACTION_SAY_TEST, null, SettingsActivity.this, OverlayService.class));
                h.postDelayed(new Runnable() {
                    public void run() {
                        ttsInfo.setText(prefs.getString(OverlayService.K_TTS_STATUS, "결과 없음 (음성 엔진 응답 없음)"));
                    }
                }, 4000);
            }
        });
        p.addView(tb);
        // 목소리: 안드로이드 4.4 는 남녀 목소리를 고르는 기능이 없어, 엔진(깔린 것 중)과 음높이로 바꿉니다.
        LinearLayout vr = row();
        final Button engBt = button("엔진  " + engineLabel(prefs.getString(OverlayService.K_TTS_ENGINE, "")) + " ▾");
        engBt.setTextColor(0xFF38BDF8);
        engBt.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickEngine(engBt);
            }
        });
        vr.addView(engBt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        final Button pitchBt = button("음높이  " + pitchName(prefs.getInt(OverlayService.K_TTS_PITCH, 100)) + " ▾");
        pitchBt.setTextColor(0xFF38BDF8);
        pitchBt.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final int[] vals = {80, 100, 120, 140, 160};
                String[] names = new String[vals.length];
                int cur = prefs.getInt(OverlayService.K_TTS_PITCH, 100), checked = 1;
                for (int i = 0; i < vals.length; i++) {
                    names[i] = pitchName(vals[i]);
                    if (vals[i] == cur) checked = i;
                }
                new android.app.AlertDialog.Builder(SettingsActivity.this)
                        .setTitle(I18n.t("음높이"))
                        .setSingleChoiceItems(I18n.t(names), checked, new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface d, int which) {
                                prefs.edit().putInt(OverlayService.K_TTS_PITCH, vals[which]).commit();
                                pitchBt.setText("음높이  " + pitchName(vals[which]) + " ▾");
                                d.dismiss();
                            }
                        })
                        .setNegativeButton(I18n.t("닫기"), null)
                        .show();
            }
        });
        vr.addView(pitchBt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        p.addView(vr);
        // 음성이 안 들리면 출력 채널을 바꿔 봅니다 (헤드유닛·안드로이드 오토 상태에 따라 들리는 채널이 다릅니다).
        p.addView(small("소리가 안 나면 출력 채널을 바꾸고 다시 시험하세요. 시험 결과 줄에 채널·볼륨이 나옵니다."));
        final LinearLayout sr2 = row();
        p.addView(sr2);
        final Runnable fillStreams = new Runnable() {
            public void run() {
                sr2.removeAllViews();
                int cur = prefs.getInt(OverlayService.K_VOICE_STREAM, 0);
                for (int i = 0; i < OverlayService.VOICE_STREAM_NAMES.length; i++) {
                    final int c = i;
                    final Runnable self = this;
                    Button bt = choice(OverlayService.VOICE_STREAM_NAMES[i], i == cur);
                    bt.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            prefs.edit().putInt(OverlayService.K_VOICE_STREAM, c).commit();
                            self.run();
                        }
                    });
                    sr2.addView(bt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                }
            }
        };
        fillStreams.run();

        setContentView(root);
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
                    VehicleState state = line == null || line.length() == 0 ? null : VehicleState.parse(line);
                    final VehicleState fresh = state != null && state.isFresh(System.currentTimeMillis()) ? state : null;
                    if (fresh != null) lastFuelLevel = fresh.rangeKm();
                    runOnUiThread(new Runnable() {
                        public void run() {
                            info.setText(txt);
                            previewRange.setText(fresh == null ? "—" : fresh.range());
                            String ambient = fresh == null ? null : fresh.ambient();
                            previewAmbient.setText(ambient == null ? "—" : ambient + "C");
                            previewBattery.setText(fresh == null ? "—" : fresh.battery());
                            String ra = prefs.getString(OverlayService.K_RECENT_APPS, "");
                            recentApps.setText(ra.length() == 0 ? "아직 없음" : ra);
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

    static String adapterText(String r) {
        if (r != null && r.startsWith("mac=")) {
            String m = r.substring(4).trim();
            return m.length() == 0 ? I18n.t("고른 주소 없음 (USB 의 palisade-obd.conf 또는 이름으로 자동)") : I18n.t("고른 어댑터 주소: ") + m;
        }
        return I18n.t(r == null ? "" : r);
    }

    private void saveMac(final String mac, final TextView info, final Runnable after) {
        final String m = mac.toUpperCase(java.util.Locale.US).replace('-', ':');
        if (m.length() > 0 && !m.matches("([0-9A-F]{2}:){5}[0-9A-F]{2}")) {
            info.setText(I18n.t("주소 형식이 아닙니다 (예: 00:11:22:33:44:55)"));
            return;
        }
        new Thread(new Runnable() {
            public void run() {
                final String r = sendFor(47827, "mac=" + m + "\n", 3000);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (r.startsWith("mac=")) {
                            info.setText(adapterText(r) + (m.length() > 0 ? "\n" + I18n.t("저장했습니다. 처음 쓰는 어댑터면 'OBD 점검 실행' 을 한 번 눌러 페어링하세요.") : ""));
                        } else {
                            info.setText(I18n.t(r));
                        }
                    }
                });
            }
        }).start();
    }

    /** 검색 결과 "DEV\t주소\t이름\t표시\t신호" 에서 고르기. OBD 로 보이는 것을 앞에. */
    private void pickAdapter(String r, final TextView info, final Runnable after) {
        if (r == null || !r.contains("DEV\t")) {
            info.setText(r != null && r.startsWith("ERR ") ? I18n.t(r.substring(4).trim())
                    : I18n.t("기기를 찾지 못했습니다. 어댑터가 꽂혀 불이 켜져 있는지, 폰에 연결되어 있지 않은지 확인하세요."));
            return;
        }
        final java.util.List<String> macs = new java.util.ArrayList<String>();
        java.util.List<String> labels = new java.util.ArrayList<String>();
        for (int pass = 0; pass < 2; pass++) {
            for (String l : r.split("\n")) {
                String[] f = l.split("\t", -1);
                if (f.length < 4 || !f[0].equals("DEV")) continue;
                boolean obd = f[3].contains("O");
                if ((pass == 0) != obd) continue;
                macs.add(f[1]);
                String name = f[2].length() == 0 ? I18n.t("(이름 없음)") : f[2];
                labels.add((obd ? "★ " : "") + name + "  " + f[1] + (f[3].contains("B") ? "  · " + I18n.t("페어링됨") : ""));
            }
        }
        info.setText(I18n.t("찾은 기기 ") + macs.size() + I18n.t("개. ★ 는 OBD 어댑터로 보이는 기기예요."));
        new android.app.AlertDialog.Builder(this)
                .setTitle(I18n.t("OBD 어댑터 고르기"))
                .setItems(labels.toArray(new String[0]), new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        saveMac(macs.get(w), info, after);
                    }
                })
                .setNegativeButton(I18n.t("닫기"), null)
                .show();
    }

    static String sendFor(int port, String line, int timeoutMs) {
        java.net.Socket s = new java.net.Socket();
        try {
            s.connect(new java.net.InetSocketAddress("127.0.0.1", port), 1000);
            s.setSoTimeout(timeoutMs);
            s.getOutputStream().write(line.getBytes("UTF-8"));
            s.getOutputStream().flush();
            String r = OverlayService.readAll(s.getInputStream());
            return r == null || r.length() == 0 ? "수집기가 답하지 않았습니다." : r.trim();
        } catch (Throwable t) {
            return "수집기에 연결하지 못했습니다 (새 패키지로 업데이트 후 다시 시도): " + t.getClass().getSimpleName();
        } finally {
            try {
                s.close();
            } catch (Throwable ignored) {
            }
        }
    }

    static final int OBD_SLEEP_PORT = 47826;

    /** 한 줄을 보내고 답을 받습니다 (어댑터 절전 옵션, OBD 연결 켜기/끄기). */
    static String send(int port, String line) {
        java.net.Socket s = new java.net.Socket();
        try {
            s.connect(new java.net.InetSocketAddress("127.0.0.1", port), 1000);
            s.setSoTimeout(3000);
            s.getOutputStream().write(line.getBytes("UTF-8"));
            s.getOutputStream().flush();
            String r = OverlayService.readAll(s.getInputStream());
            return r == null || r.length() == 0 ? "수집기가 답하지 않았습니다." : r.trim();
        } catch (Throwable t) {
            return "수집기에 연결하지 못했습니다 (새 패키지로 업데이트 후 다시 시도): " + t.getClass().getSimpleName();
        } finally {
            try {
                s.close();
            } catch (Throwable ignored) {
            }
        }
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
                + (full > 0 ? full + " km (최대치)" : "아직 없음"));
    }

    /** 1.0.3: 시트 열선·통풍 값 찾기용 원래 값 (열선·통풍을 켜고 끄면서 이 줄이 바뀌는지 봅니다). */
    static String seatRaw(VehicleState s) {
        StringBuilder sb = new StringBuilder("시트·공조 원값:");
        String[] keys = {"drvSeat", "astSeat", "seatEvDr", "seatEvAs", "seatWarmUsm",
                "vr5", "vr6", "vr7", "vr8", "vr9", "vr10", "vr11", "vr12", "vr13", "vr22", "vr41", "vr42", "vr43"};
        for (String k : keys) {
            String v = s.v.get(k);
            if (v != null) sb.append(' ').append(k).append('=').append(v);
        }
        for (java.util.Map.Entry<String, String> e : new java.util.TreeMap<String, String>(s.v).entrySet()) {
            if (e.getKey().startsWith("dz")) sb.append(' ').append(e.getKey().substring(2)).append('=').append(e.getValue());
        }
        String chg = s.v.get("chg");
        sb.append("\n공조 조회 중 바뀐 번호: ").append(chg == null ? "아직 없음" : chg.replace("|", ", "));
        return sb.toString();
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
        sb.append(s.obdStatus()).append('\n');
        sb.append("드라이브 모드 원값: 험로 ").append(s.v.get("terrain")).append(" · 현재 ").append(s.v.get("dmCur"))
                .append(" · 종류 ").append(s.v.get("dmType")).append(" · 알림 ").append(s.v.get("dmBcm")).append('\n');
        sb.append(seatRaw(s)).append('\n');
        sb.append("경고: ").append(s.warnings().isEmpty() ? "없음" : OverlayService.join(s.warnings())).append('\n');
        sb.append("원본: ").append(line);
        return sb.toString();
    }

    private void rebuildChoices() {
        previewScroll.setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
        tabRow.removeAllViews();
        for (int i = 0; i < TABS.length; i++) {
            final int t = i;
            Button bt = choice(TABS[i], i == tab);
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    tab = t;
                    settingsScroll.scrollTo(0, 0);
                    rebuildChoices();
                }
            });
            bt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            bt.setBackground(buttonBg(i == tab, 0));
            bt.setTextColor(i == tab ? INK : TEXT);
            tabRow.addView(bt, new LinearLayout.LayoutParams(-1, dp(58)));
            pages[i].setVisibility(i == tab ? View.VISIBLE : View.GONE);
        }
        fontBox.removeAllViews();
        for (int i = 0; i < FONT_LINES.length; i++) {
            final String key = OverlayService.K_FONT_PREFIX + (i + 1);
            final int cur = Math.max(OverlayService.FONT_MIN, Math.min(OverlayService.FONT_MAX, prefs.getInt(key, 100)));
            LinearLayout r = row();
            r.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = new I18n.Text(this);
            name.setText(FONT_LINES[i]);
            name.setTextColor(Color.WHITE);
            name.setTextSize(TypedValue.COMPLEX_UNIT_PX, 26);
            r.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f));
            for (final int step : new int[]{-10, 0, 10}) {
                if (step == 0) {
                    TextView v = new I18n.Text(this);
                    v.setText(cur + "%");
                    v.setTextColor(0xFF38BDF8);
                    v.setGravity(Gravity.CENTER);
                    v.setTextSize(TypedValue.COMPLEX_UNIT_PX, 28);
                    r.addView(v, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                    continue;
                }
                Button bt = button(step < 0 ? "작게 −" : "크게 +");
                bt.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        int z = Math.max(OverlayService.FONT_MIN, Math.min(OverlayService.FONT_MAX, cur + step));
                        prefs.edit().putInt(key, z).commit();
                        changed();
                    }
                });
                r.addView(bt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            }
            fontBox.addView(r, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        itemBox.removeAllViews();
        // 위젯 페이지 수: 1장이면 지금처럼 한 화면, 2~3장이면 항목마다 페이지를 고르고 위젯의 ◀ ▶ 로 넘깁니다.
        final int pages = OverlayService.pageCount(prefs);
        itemBox.addView(label("위젯 페이지"));
        itemBox.addView(small("2장 이상이면 항목마다 나올 페이지를 고르고, 위젯 아래 ◀ ▶ 단추로 넘깁니다. 경고는 모든 페이지에 나옵니다."));
        LinearLayout pr = row();
        for (int i = 1; i <= OverlayService.MAX_PAGES; i++) {
            final int c = i;
            Button bt = choice(i + (i == 1 ? " Page" : " Pages"), i == pages);
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putInt(OverlayService.K_PAGES, c).putInt(OverlayService.K_CUR_PAGE, 1).commit();
                    changed();
                }
            });
            pr.addView(bt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        itemBox.addView(pr, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        // 켜진 항목만 페이지별로 보여 줍니다. 줄 바꾸기 [첫줄 ▾], 끄기 [✕]. 새 항목은 "+ 항목 추가" 에서 분류별로 고릅니다.
        itemBox.addView(label("표시 항목"));
        TextView notice = small("※ 각 줄에는 3개씩만 표시됩니다. 같은 줄에 3개보다 많이 고르면 다음 줄로 넘어갑니다.");
        notice.setTextColor(0xFFF59E0B);
        itemBox.addView(notice);
        for (int pg = 1; pg <= pages; pg++) {
            final int page = pg;
            if (pages > 1) {
                TextView ph = small("PAGE " + pg);
                ph.setTextColor(0xFF94A3B8);
                ph.setPadding(0, 14, 0, 4);
                itemBox.addView(ph);
            }
            int shown = 0;
            for (int line = 1; line <= 3; line++) {
                for (final String[] it : VehicleState.VALUES) {
                    final int ln = OverlayService.lineOf(prefs, it[0]);
                    if (ln != line || (pages > 1 && OverlayService.pageOf(prefs, it[0]) != pg)) continue;
                    shown++;
                    LinearLayout r = row();
                    r.setGravity(Gravity.CENTER_VERTICAL);
                    r.setBackgroundColor(0xFF111827);
                    r.setPadding(16, 0, 0, 0);
                    TextView name = new I18n.Text(this);
                    name.setText(it[1]);
                    name.setTextColor(Color.WHITE);
                    name.setTextSize(TypedValue.COMPLEX_UNIT_PX, 26);
                    r.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2.2f));
                    Button lb = button(LINE_NAMES[ln] + " ▾");
                    lb.setTextColor(0xFF38BDF8);
                    lb.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            pickLine(it, ln, page, pages);
                        }
                    });
                    r.addView(lb, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                    Button off = button("✕");
                    off.setTextColor(0xFF94A3B8);
                    off.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            prefs.edit().putInt(OverlayService.K_LINE_PREFIX + it[0], 0).commit();
                            changed();
                        }
                    });
                    r.addView(off, new LinearLayout.LayoutParams(90, LinearLayout.LayoutParams.WRAP_CONTENT));
                    LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
                    rp.bottomMargin = 6;
                    itemBox.addView(r, rp);
                }
            }
            if (shown == 0) itemBox.addView(small("켜진 항목이 없어요. 아래 + 항목 추가 로 넣으세요."));
            Button add = button(pages > 1 ? "+ Page " + pg + " 항목 추가" : "+ 항목 추가");
            add.setTextColor(0xFF38BDF8);
            add.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    addItems(page);
                }
            });
            itemBox.addView(add, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        // 표시 항목 전체를 "끔" 으로 (확인 창을 거칩니다). 경고 줄·팝업 같은 켜고 끄기 항목은 그대로 둡니다.
        Button allOff = button("표시 항목 전체 끄기");
        allOff.setTextColor(0xFFF59E0B);
        allOff.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new android.app.AlertDialog.Builder(SettingsActivity.this)
                        .setTitle(I18n.t("표시 항목 전체 끄기"))
                        .setMessage(I18n.t("모든 값의 표시줄을 끔으로 바꿉니다. 필요한 항목만 다시 켜세요."))
                        .setPositiveButton(I18n.t("모두 끄기"), new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface d, int w) {
                                SharedPreferences.Editor e = prefs.edit();
                                for (String[] it : VehicleState.VALUES) e.putInt(OverlayService.K_LINE_PREFIX + it[0], 0);
                                e.commit();
                                changed();
                            }
                        })
                        .setNegativeButton(I18n.t("닫기"), null)
                        .show();
            }
        });
        itemBox.addView(allOff, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        // 1.0.3: 읽고 있는 OBD 값을 한 번에 모두 셋째 줄에 켭니다 (이미 켠 항목의 줄은 그대로).
        Button allObd = button("OBD 값 모두 켜기");
        allObd.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                SharedPreferences.Editor e = prefs.edit();
                int n = 0;
                for (String[] it : VehicleState.VALUES) {
                    if (!it[1].contains("(OBD")) continue;
                    if (!fits(prefs, it[0])) continue;
                    if (OverlayService.lineOf(prefs, it[0]) > 0) continue;
                    e.putInt(OverlayService.K_LINE_PREFIX + it[0], 3);
                    n++;
                }
                e.commit();
                changed();
                android.widget.Toast.makeText(SettingsActivity.this, I18n.t("OBD 값 ") + n + I18n.t("개를 셋째 줄에 켰어요"), android.widget.Toast.LENGTH_SHORT).show();
            }
        });
        itemBox.addView(allObd, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        itemBox.addView(label("표시 설정"));
        // 켜고 끄기만 하는 항목은 3개씩
        LinearLayout r = null;
        int n = 0;
        for (final String[] it : VehicleState.ITEMS) {
            if (n % 3 == 0) {
                r = row();
                itemBox.addView(r, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT));
            }
            final String key = OverlayService.K_SHOW_PREFIX + it[0];
            final boolean on = prefs.getBoolean(key, VehicleState.defaultOn(it[0]));
            Button bt = choice(it[1] + (on ? " 켜짐" : " 꺼짐"), on);
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putBoolean(key, !on).commit();
                    changed();
                }
            });
            r.addView(bt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            n++;
        }
        for (int k = n % 3; k > 0 && k < 3; k++) {
            r.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        }
        // 단속 카메라 팝업 (1.0.3): 단속 카메라 앞이나 구간단속 안에서만 따로 뜨는 창. 켜면 큰 위젯 칸에는 안 그림.
        itemBox.addView(label("단속 카메라 팝업 (순정 내비 · 카메라 앞·구간 안에서만 뜸 · 끌어서 옮김)"));
        LinearLayout camRow = row();
        camRow.setGravity(Gravity.CENTER_VERTICAL);
        final boolean camOn = prefs.getBoolean(OverlayService.K_CAM_POP, true);
        Button camBt = choice(camOn ? "팝업 켜짐" : "팝업 꺼짐 (위젯 칸에 표시)", camOn);
        camBt.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putBoolean(OverlayService.K_CAM_POP, !camOn).commit();
                changed();
            }
        });
        camRow.addView(camBt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f));
        Button cMinus = button("−");
        cMinus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                stepMiniSize(OverlayService.CAM_POP_N, -OverlayService.MINI_SIZE_STEP);
            }
        });
        TextView csz = new I18n.Text(this);
        csz.setText("크기 " + OverlayService.miniStyle(prefs, OverlayService.CAM_POP_N, OverlayService.MS_SIZE) + "%");
        csz.setTextColor(Color.WHITE);
        csz.setGravity(Gravity.CENTER);
        csz.setTextSize(TypedValue.COMPLEX_UNIT_PX, 24);
        Button cPlus = button("+");
        cPlus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                stepMiniSize(OverlayService.CAM_POP_N, OverlayService.MINI_SIZE_STEP);
            }
        });
        camRow.addView(cMinus, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.5f));
        camRow.addView(csz, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        camRow.addView(cPlus, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.5f));
        itemBox.addView(camRow, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        // 공조 팝업 (1.0.3): 풍량·방향·AUTO·A/C 가 바뀌면 아래 가운데에 4초 동안.
        itemBox.addView(label("공조 팝업 (풍량·방향·AUTO·A/C 가 바뀌면 4초)"));
        LinearLayout acRow = row();
        acRow.setGravity(Gravity.CENTER_VERTICAL);
        final boolean acOn = prefs.getBoolean(OverlayService.K_AC_POP, true);
        Button acBt = choice(acOn ? "팝업 켜짐" : "팝업 꺼짐", acOn);
        acBt.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putBoolean(OverlayService.K_AC_POP, !acOn).commit();
                changed();
            }
        });
        acRow.addView(acBt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f));
        Button aMinus = button("−");
        aMinus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                stepMiniSize(OverlayService.AC_POP_N, -OverlayService.MINI_SIZE_STEP);
            }
        });
        TextView asz = new I18n.Text(this);
        asz.setText("크기 " + OverlayService.miniStyle(prefs, OverlayService.AC_POP_N, OverlayService.MS_SIZE) + "%");
        asz.setTextColor(Color.WHITE);
        asz.setGravity(Gravity.CENTER);
        asz.setTextSize(TypedValue.COMPLEX_UNIT_PX, 24);
        Button aPlus = button("+");
        aPlus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                stepMiniSize(OverlayService.AC_POP_N, OverlayService.MINI_SIZE_STEP);
            }
        });
        acRow.addView(aMinus, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.5f));
        acRow.addView(asz, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        acRow.addView(aPlus, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.5f));
        itemBox.addView(acRow, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        // 미디어 팝업 (1.0.3): 곡이 바뀌면 위 가운데에. 시간(초)·고정·앨범아트·크기.
        itemBox.addView(label("미디어 팝업 (곡이 바뀌면 위 가운데)"));
        LinearLayout mdRow = row();
        mdRow.setGravity(Gravity.CENTER_VERTICAL);
        final boolean mdOn = prefs.getBoolean(OverlayService.K_MEDIA_POP, true);
        Button mdBt = choice(mdOn ? "팝업 켜짐" : "팝업 꺼짐", mdOn);
        mdBt.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putBoolean(OverlayService.K_MEDIA_POP, !mdOn).commit();
                changed();
            }
        });
        mdRow.addView(mdBt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f));
        Button mMinus = button("−");
        mMinus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                stepMiniSize(OverlayService.MEDIA_POP_N, -OverlayService.MINI_SIZE_STEP);
            }
        });
        TextView msz = new I18n.Text(this);
        msz.setText("크기 " + OverlayService.miniStyle(prefs, OverlayService.MEDIA_POP_N, OverlayService.MS_SIZE) + "%");
        msz.setTextColor(Color.WHITE);
        msz.setGravity(Gravity.CENTER);
        msz.setTextSize(TypedValue.COMPLEX_UNIT_PX, 24);
        Button mPlus = button("+");
        mPlus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                stepMiniSize(OverlayService.MEDIA_POP_N, OverlayService.MINI_SIZE_STEP);
            }
        });
        mdRow.addView(mMinus, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.5f));
        mdRow.addView(msz, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        mdRow.addView(mPlus, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.5f));
        itemBox.addView(mdRow, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout mdRow2 = row();
        mdRow2.setGravity(Gravity.CENTER_VERTICAL);
        final int mdSec = prefs.getInt(OverlayService.K_MEDIA_SEC, OverlayService.MEDIA_SEC_DEFAULT);
        Button sMinus = button("−");
        sMinus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                // 1초씩 줄이다 0 이 되면 "고정"
                prefs.edit().putInt(OverlayService.K_MEDIA_SEC, Math.max(0, mdSec - 1)).commit();
                changed();
            }
        });
        TextView ssec = new I18n.Text(this);
        ssec.setText(mdSec == 0 ? "고정 (계속 표시)" : mdSec + "초 표시");
        ssec.setTextColor(Color.WHITE);
        ssec.setGravity(Gravity.CENTER);
        ssec.setTextSize(TypedValue.COMPLEX_UNIT_PX, 24);
        Button sPlus = button("+");
        sPlus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putInt(OverlayService.K_MEDIA_SEC, Math.min(OverlayService.MEDIA_SEC_MAX, mdSec + 1)).commit();
                changed();
            }
        });
        final boolean artOn = prefs.getBoolean(OverlayService.K_MEDIA_ART, true);
        Button artBt = choice(artOn ? "앨범아트 켜짐" : "앨범아트 꺼짐", artOn);
        artBt.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putBoolean(OverlayService.K_MEDIA_ART, !artOn).commit();
                changed();
            }
        });
        mdRow2.addView(sMinus, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.5f));
        mdRow2.addView(ssec, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        mdRow2.addView(sPlus, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.5f));
        mdRow2.addView(artBt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f));
        itemBox.addView(mdRow2, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout mdRow3 = row();
        final int mdStyle = prefs.getInt(OverlayService.K_MEDIA_STYLE, 0);
        for (int i = 0; i < OverlayService.MEDIA_STYLES.length; i++) {
            final int st = i;
            Button sb = choice((i + 1) + ". " + OverlayService.MEDIA_STYLES[i], i == mdStyle);
            sb.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putInt(OverlayService.K_MEDIA_STYLE, st).commit();
                    changed();
                }
            });
            mdRow3.addView(sb, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        itemBox.addView(mdRow3, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        itemBox.addView(small("앨범아트는 블루투스 음악만 나와요 (안드로이드 오토·라디오는 헤드유닛이 그림을 파일로 남기지 않아 음표 그림)."));
        // 작은 창 4개: 창마다 값 4개까지 (1개 = 크게, 2개 = 가로, 3~4개 = 2×2). 모두 없음이면 창을 띄우지 않습니다.
        itemBox.addView(label("작은 창 4개 (창마다 값 4개까지, 겹쳐도 됨 · 끌어서 옮김)"));
        for (int m = 1; m <= OverlayService.MINI_COUNT; m++) {
            LinearLayout mr = row();
            mr.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = new I18n.Text(this);
            boolean any = false;
            for (int slot = 0; slot < OverlayService.MINI_SLOTS; slot++) any |= OverlayService.miniKey(prefs, m, slot).length() > 0;
            name.setText("작은 창 " + m + (any ? "" : " (꺼짐)"));
            name.setTextColor(any ? Color.WHITE : 0xFF94A3B8);
            name.setTextSize(TypedValue.COMPLEX_UNIT_PX, 26);
            mr.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            // 크기 − 100% + (10%씩)
            final int fmz = m;
            int size = OverlayService.miniStyle(prefs, m, OverlayService.MS_SIZE);
            Button minus = button("−");
            minus.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    stepMiniSize(fmz, -OverlayService.MINI_SIZE_STEP);
                }
            });
            TextView sz = new I18n.Text(this);
            sz.setText("크기 " + size + "%");
            sz.setTextColor(Color.WHITE);
            sz.setGravity(Gravity.CENTER);
            sz.setTextSize(TypedValue.COMPLEX_UNIT_PX, 24);
            Button plus = button("+");
            plus.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    stepMiniSize(fmz, OverlayService.MINI_SIZE_STEP);
                }
            });
            mr.addView(minus, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.5f));
            mr.addView(sz, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            mr.addView(plus, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.5f));
            itemBox.addView(mr, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
            for (int half = 0; half < 2; half++) { // 값 1·2 / 값 3·4
                LinearLayout vr = row();
                for (int slot = half * 2; slot < half * 2 + 2; slot++) {
                    final int fm = m, fs = slot;
                    String cur = OverlayService.miniKey(prefs, m, slot);
                    Button bt = button("값 " + (slot + 1) + "  " + (cur.length() == 0 ? "없음" : valueName(cur)) + " ▾");
                    bt.setTextColor(0xFF38BDF8);
                    bt.setTextSize(TypedValue.COMPLEX_UNIT_PX, 22);
                    bt.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            pickMini(fm, fs);
                        }
                    });
                    vr.addView(bt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                }
                itemBox.addView(vr, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT));
            }
            // 이 작은 창만의 모양: 글자 크기, 글자색, 배경색, 투명도 (기본 = 큰 창과 같게)
            LinearLayout sr = row();
            final int fm2 = m;
            String[][] st = {
                    {OverlayService.MS_TEXT, "글자색"},
                    {OverlayService.MS_BG, "배경색"}, {OverlayService.MS_ALPHA, "투명도"}};
            for (final String[] x : st) {
                Button bt = button(x[1] + "  " + miniStyleName(x[0], OverlayService.miniStyle(prefs, m, x[0])) + " ▾");
                bt.setTextSize(TypedValue.COMPLEX_UNIT_PX, 22);
                bt.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        pickMiniStyle(fm2, x[0], x[1]);
                    }
                });
                sr.addView(bt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            }
            itemBox.addView(sr, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        // 디지털 계기판 테마의 가운데 6칸 (칸마다 값 고르기, 없음 = 빈 칸)
        itemBox.addView(label("디지털 계기판 항목 (가운데 6칸)"));
        for (int half = 0; half < 2; half++) {
            LinearLayout cr = row();
            for (int i = half * 3; i < half * 3 + 3; i++) {
                final int fi = i;
                String cur = ClusterView.cell(prefs, i);
                Button bt = button((i + 1) + "  " + (cur.length() == 0 ? "없음" : valueName(cur)) + " ▾");
                bt.setTextColor(0xFF38BDF8);
                bt.setTextSize(TypedValue.COMPLEX_UNIT_PX, 22);
                bt.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        pickClusterCell(fi);
                    }
                });
                cr.addView(bt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            }
            itemBox.addView(cr, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        modeRow.removeAllViews();
        String mode = DisplayMode.normalize(prefs.getString(OverlayService.K_MODE, DisplayMode.PROJECTION));
        for (final String[] m : MODES) {
            boolean selected = m[0].equals(mode);
            String mark = selected ? "◉  " : "○  ";
            Button bt = choice(m[1], selected);
            String heading = mark + I18n.t(m[1]);
            String explanation = DisplayMode.PROJECTION.equals(m[0])
                    ? I18n.t("안드로이드 오토 또는 카플레이 화면에서 표시") : null;
            if (explanation == null) {
                bt.setText(heading);
            } else {
                SpannableString copy = new SpannableString(heading + "\n" + explanation);
                copy.setSpan(new RelativeSizeSpan(0.76f), heading.length() + 1, copy.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                bt.setText(copy);
            }
            bt.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
            bt.setMinHeight(dp(48));
            bt.setContentDescription(I18n.t(m[1]) + (selected ? ", " + I18n.t("선택됨") : "")
                    + (explanation == null ? "" : ". " + explanation));
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putString(OverlayService.K_MODE, m[0]).apply();
                    rebuildChoices();
                    startService(new Intent(OverlayService.ACTION_MODE_CHANGED, null, SettingsActivity.this, OverlayService.class));
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(7);
            modeRow.addView(bt, lp);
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
            gridAdd(cornerRow, bt, i, 2);
        }
        sizeRow.removeAllViews();
        int size = prefs.getInt(OverlayService.K_SIZE, 100);
        for (int i = 0; i < SIZES.length; i++) {
            final int z = SIZES[i];
            Button bt = choice(z + "%", z == size);
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putInt(OverlayService.K_SIZE, z).commit();
                    changed();
                }
            });
            gridAdd(sizeRow, bt, i, 3);
        }
        widthRow.removeAllViews();
        final int wp = prefs.getInt(OverlayService.K_WIDTH_PCT, OverlayService.WIDTH_DEFAULT);
        Button auto = choice("자동", wp <= 0);
        auto.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putInt(OverlayService.K_WIDTH_PCT, 0).commit();
                changed();
            }
        });
        widthRow.addView(auto, new LinearLayout.LayoutParams(0, -2, 1f));
        for (final int step : new int[]{-1, 0, 1}) {
            if (step == 0) {
                Button cur = choice(wp <= 0 ? "--" : wp + "%", wp > 0);
                cur.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        prefs.edit().putInt(OverlayService.K_WIDTH_PCT, OverlayService.WIDTH_DEFAULT).commit();
                        changed();
                    }
                });
                widthRow.addView(cur, new LinearLayout.LayoutParams(0, -2, 1f));
                continue;
            }
            Button bt = button(step < 0 ? "−" : "+");
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    int base = wp <= 0 ? OverlayService.WIDTH_DEFAULT : wp;
                    prefs.edit().putInt(OverlayService.K_WIDTH_PCT, Math.max(20, Math.min(50, base + step))).commit();
                    changed();
                }
            });
            widthRow.addView(bt, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        alphaRow.removeAllViews();
        int transparency = 100 - Math.max(0, Math.min(100, prefs.getInt(OverlayService.K_ALPHA, 80)));
        for (final int t : TRANSPARENCY) {
            Button bt = choice(t + "%", Math.abs(t - transparency) < 10);
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putInt(OverlayService.K_ALPHA, 100 - t).commit();
                    changed();
                }
            });
            alphaRow.addView(bt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        themeRow.removeAllViews();
        themeRow2.removeAllViews();
        themeRow3.removeAllViews();
        int th = prefs.getInt(OverlayService.K_THEME, 0);
        boolean labs = prefs.getBoolean(K_LABS, false) || th == 8;
        for (int i = 0; i < Theme.NAMES.length; i++) {
            final int c = i;
            // "디지털 계기판 (가운데 지도)" 는 개인 시험용이라 공개 빌드에서는 숨깁니다.
            // "디지털 계기판 (전체 화면)" 을 길게 누르면 나타납니다 (다시 길게 누르면 숨김).
            if (i == 8 && !labs) continue;
            Button bt = choice(Theme.NAMES[i], i == th);
            if (i == 7) {
                bt.setOnLongClickListener(new View.OnLongClickListener() {
                    public boolean onLongClick(View v) {
                        prefs.edit().putBoolean(K_LABS, !prefs.getBoolean(K_LABS, false)).commit();
                        changed();
                        return true;
                    }
                });
            }
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    // 테마를 고르면 직접 고른 글자색·배경색을 지워 테마 색으로 시작합니다.
                    prefs.edit().putInt(OverlayService.K_THEME, c).remove(OverlayService.K_TEXT_COLOR).remove(OverlayService.K_BG_COLOR).commit();
                    changed();
                }
            });
            (i < 4 ? themeRow : i < 7 ? themeRow2 : themeRow3).addView(bt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        if (!labs) themeRow3.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f)); // 한 칸만 있을 때 폭 맞춤
        themeRow2.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f)); // 3개 줄을 4칸 폭에 맞춤
        colorRow(textColorRow, OverlayService.K_TEXT_COLOR, OverlayService.TEXT_COLOR_NAMES);
        colorRow(bgColorRow, OverlayService.K_BG_COLOR, OverlayService.BG_COLOR_NAMES);
    }

    private void colorRow(LinearLayout r, final String key, String[] names) {
        r.removeAllViews();
        // 테마 색을 쓰는 중이면(값을 고르지 않음) 아무것도 표시하지 않습니다.
        int cur = prefs.contains(key) || prefs.getInt(OverlayService.K_THEME, 0) == 0 ? prefs.getInt(key, 0) : -1;
        for (int i = 0; i < names.length; i++) {
            final int c = i;
            Button bt = choice(names[i], i == cur);
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putInt(key, c).commit();
                    changed();
                }
            });
            r.addView(bt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    private void changed() {
        rebuildChoices();
        // 바꾼 모양을 바로 볼 수 있게 15초 미리보기로 다시 그립니다.
        startService(new Intent(OverlayService.ACTION_PREVIEW, null, this, OverlayService.class));
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private GradientDrawable panel(int fill, int stroke, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        if (stroke != 0) d.setStroke(dp(1), stroke);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private StateListDrawable buttonBg(boolean selected, int radius) {
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[] {android.R.attr.state_pressed}, panel(selected ? 0xFFC3E6FC : 0xFF263A51, ACCENT, radius));
        d.addState(new int[] {android.R.attr.state_focused}, panel(selected ? ACCENT : SURFACE, ACCENT, radius));
        d.addState(new int[0], panel(selected ? ACCENT : SURFACE, selected ? 0 : STROKE, radius));
        return d;
    }

    private void gridAdd(LinearLayout grid, Button bt, int i, int columns) {
        bt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        LinearLayout line;
        if (i % columns == 0) {
            line = row();
            grid.addView(line, new LinearLayout.LayoutParams(-1, -2));
        } else {
            line = (LinearLayout) grid.getChildAt(grid.getChildCount() - 1);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        if (i % columns != 0) lp.leftMargin = dp(6);
        lp.bottomMargin = dp(6);
        line.addView(bt, lp);
    }

    private TextView addMetric(LinearLayout metrics, String key) {
        if (metrics.getChildCount() > 0) {
            View divider = new View(this);
            divider.setBackgroundColor(STROKE);
            metrics.addView(divider, new LinearLayout.LayoutParams(dp(1), -1));
        }
        LinearLayout box = column();
        box.setPadding(dp(3), 0, dp(3), 0);
        metrics.addView(box, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView label = small(key);
        label.setGravity(Gravity.CENTER);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        box.addView(label, new LinearLayout.LayoutParams(-1, -2));
        TextView value = title("—");
        value.setGravity(Gravity.CENTER);
        value.setSingleLine(true);
        value.setEllipsize(TextUtils.TruncateAt.END);
        value.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        box.addView(value, new LinearLayout.LayoutParams(-1, -2));
        return value;
    }

    private TextView title(String s) {
        TextView t = new I18n.Text(this);
        t.setText(s);
        t.setTextColor(TEXT);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private TextView label(String s) {
        TextView t = new I18n.Text(this);
        t.setText(s);
        t.setTextColor(TEXT);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setPadding(0, dp(12), 0, dp(7));
        return t;
    }

    private TextView small(String s) {
        TextView t = new I18n.Text(this);
        t.setText(s);
        t.setTextColor(MUTED);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        return t;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.LEFT);
        return r;
    }

    private Button button(String s) {
        Button bt = new I18n.Btn(this);
        bt.setText(s);
        bt.setAllCaps(false);
        bt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        bt.setTextColor(TEXT);
        bt.setMinHeight(dp(44));
        bt.setMinWidth(0);
        bt.setPadding(dp(9), dp(5), dp(9), dp(5));
        bt.setBackground(buttonBg(false, 7));
        return bt;
    }

    static final String[] LINE_NAMES = {"끔", "첫줄", "둘째줄", "셋째줄"};

    /**
     * 표시줄 고르기 창: 첫줄 · 둘째줄 · 셋째줄 · 끔. 페이지가 2장 이상이면 "Page 1 · 첫줄" 처럼 페이지와 줄을 함께 고릅니다.
     * 누르면 바로 저장하고 닫습니다.
     */
    private void pickLine(final String[] it, int cur, int curPg, int pages) {
        final int n = pages * 3 + 1;
        final int[] lines = new int[n], pgs = new int[n];
        String[] names = new String[n];
        int checked = n - 1;
        for (int p = 1, i = 0; p <= pages; p++) {
            for (int l = 1; l <= 3; l++, i++) {
                lines[i] = l;
                pgs[i] = p;
                names[i] = pages > 1 ? "Page " + p + " · " + LINE_NAMES[l] : LINE_NAMES[l];
                if (l == cur && p == curPg) checked = i;
            }
        }
        lines[n - 1] = 0;
        pgs[n - 1] = curPg;
        names[n - 1] = LINE_NAMES[0];
        new android.app.AlertDialog.Builder(this)
                .setTitle(I18n.t(it[1] + (pages > 1 ? " · 페이지와 표시줄" : " · 표시줄")))
                .setSingleChoiceItems(I18n.t(names), checked, new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        prefs.edit().putInt(OverlayService.K_LINE_PREFIX + it[0], lines[which])
                                .putInt(OverlayService.K_PAGE_PREFIX + it[0], pgs[which])
                                .putInt(OverlayService.K_CUR_PAGE, lines[which] != 0 ? pgs[which] : OverlayService.curPage(prefs)).commit(); // 미리보기는 고른 페이지로
                        d.dismiss();
                        changed();
                    }
                })
                .setNegativeButton(I18n.t("닫기"), null)
                .show();
    }

    static String pitchName(int p) {
        if (p <= 80) return "낮게 80%";
        if (p == 100) return "보통 100%";
        if (p == 120) return "조금 높게 120% (여성 느낌)";
        if (p == 140) return "높게 140% (여성 느낌)";
        return "아주 높게 " + p + "%";
    }

    private String engineLabel(String pkg) {
        return pkg == null || pkg.length() == 0 ? "기본" : pkg;
    }

    /** 깔린 음성 엔진 목록에서 고릅니다. 목록을 얻으려고 잠깐 엔진을 하나 띄웁니다. */
    private void pickEngine(final Button engBt) {
        final android.speech.tts.TextToSpeech[] holder = new android.speech.tts.TextToSpeech[1];
        try {
            holder[0] = new android.speech.tts.TextToSpeech(this, new android.speech.tts.TextToSpeech.OnInitListener() {
                public void onInit(int st) {
                    final java.util.List<String> pkgs = new java.util.ArrayList<String>();
                    final java.util.List<String> names = new java.util.ArrayList<String>();
                    pkgs.add("");
                    names.add("기본 (헤드유닛 설정)");
                    try {
                        for (android.speech.tts.TextToSpeech.EngineInfo e : holder[0].getEngines()) {
                            pkgs.add(e.name);
                            names.add(e.label + " (" + e.name + ")");
                        }
                    } catch (Throwable ignored) {
                    }
                    try {
                        holder[0].shutdown();
                    } catch (Throwable ignored) {
                    }
                    runOnUiThread(new Runnable() {
                        public void run() {
                            String cur = prefs.getString(OverlayService.K_TTS_ENGINE, "");
                            int checked = Math.max(0, pkgs.indexOf(cur));
                            new android.app.AlertDialog.Builder(SettingsActivity.this)
                                    .setTitle(I18n.t("음성 엔진 (깔린 것 " + (pkgs.size() - 1) + "개)"))
                                    .setSingleChoiceItems(I18n.t(names.toArray(new String[0])), checked, new android.content.DialogInterface.OnClickListener() {
                                        public void onClick(android.content.DialogInterface d, int which) {
                                            prefs.edit().putString(OverlayService.K_TTS_ENGINE, pkgs.get(which)).commit();
                                            engBt.setText("엔진  " + engineLabel(pkgs.get(which)) + " ▾");
                                            d.dismiss();
                                        }
                                    })
                                    .setNegativeButton(I18n.t("닫기"), null)
                                    .show();
                        }
                    });
                }
            });
        } catch (Throwable t) {
            android.widget.Toast.makeText(this, I18n.t("음성 엔진 목록을 못 읽었습니다"), android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    static final int[] MINI_SIZES = {60, 80, 100, 120, 150, 180, 220};
    static final int[] MINI_ALPHAS = {-1, 100, 80, 60, 40, 20, 0}; // 불투명도

    static String miniStyleName(String what, int v) {
        if (OverlayService.MS_SIZE.equals(what)) return v + "%";
        if (v < 0) return "큰 창과 같게";
        if (OverlayService.MS_TEXT.equals(what)) return OverlayService.TEXT_COLOR_NAMES[Math.min(v, OverlayService.TEXT_COLOR_NAMES.length - 1)];
        if (OverlayService.MS_BG.equals(what)) return OverlayService.BG_COLOR_NAMES[Math.min(v, OverlayService.BG_COLOR_NAMES.length - 1)];
        return "투명 " + (100 - v) + "%";
    }

    /** 작은 창 n 의 글자 크기·글자색·배경색·투명도 고르기 */
    private void pickMiniStyle(final int n, final String what, String title) {
        final int[] vals;
        if (OverlayService.MS_SIZE.equals(what)) vals = MINI_SIZES;
        else if (OverlayService.MS_ALPHA.equals(what)) vals = MINI_ALPHAS;
        else {
            int len = (OverlayService.MS_TEXT.equals(what) ? OverlayService.TEXT_COLORS : OverlayService.BG_COLORS).length;
            vals = new int[len + 1];
            vals[0] = -1;
            for (int i = 0; i < len; i++) vals[i + 1] = i;
        }
        String[] names = new String[vals.length];
        int cur = OverlayService.miniStyle(prefs, n, what), checked = 0;
        for (int i = 0; i < vals.length; i++) {
            names[i] = miniStyleName(what, vals[i]);
            if (vals[i] == cur) checked = i;
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle(I18n.t("작은 창 " + n + " · " + title))
                .setSingleChoiceItems(I18n.t(names), checked, new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        prefs.edit().putInt(OverlayService.K_MINI_PREFIX + n + "_" + what, vals[which]).commit();
                        d.dismiss();
                        changed();
                    }
                })
                .setNegativeButton(I18n.t("닫기"), null)
                .show();
    }

    /** "+ 항목 추가" 창의 분류. 여기에 없는 값은 "기타" 에 나옵니다. */
    static final String[] CATS = {"기본 차량", "주행", "OBD 엔진", "타이어 · 배터리", "DPF · 요소수"};
    static final String[][] CAT_KEYS = {
            {"range", "fuel", "outside", "battery", "ambient", "coolant", "odo", "seats", "epb", "belts", "climate", "fanLevel", "media"},
            {"gear", "drive", "rpm", "driveMode", "trip", "runTime", "driveTime", "idleTime", "eco", "accel", "steer", "longAcc", "lights", "camera", "obdSpeed", "obdRpm", "obdGearNo"},
            {"obdToggle", "catTemp", "fuelTrim", "timing", "fuelPct", "boost", "fuelRate", "intake", "instEco", "load", "throttle", "maf", "rail", "egr", "ecuVolt", "torque", "crankTq", "fuelTemp", "atfTemp", "egt", "oilTemp", "exhFlow", "baro", "map", "injTiming", "demandTq", "egrErr", "clrDist"},
            {"tpms", "tireTemp", "batSoh", "batSoc", "batTemp", "batCharge", "batAmp", "batVolt", "clusterV", "fuelL"},
            {"dpf", "dpfDist", "dpfDp", "dpfReq", "dpfCnt", "dpfFuel", "ureaLvl", "soot", "sulfur", "dpfLastKm", "regen"},
    };

    /** 엔진 종류 (1.0.5): "diesel" (기본) / "gas". 설정 → 고급 → 엔진 종류. */
    static final String K_ENGINE = "engineType";
    /** 디젤 엔진에서만 오는 값 (가솔린 실차 로그 2026-12-14 에서 지원하지 않거나 디젤 후처리). 가솔린이면 목록에서 숨깁니다. */
    static final java.util.Set<String> DIESEL_ONLY = new java.util.HashSet<String>(java.util.Arrays.asList(
            "fuelRate", "instEco", "maf", "egr", "torque", "crankTq", "fuelTemp", "egt", "oilTemp", "exhFlow", "injTiming",
            "demandTq", "egrErr", "dpf", "dpfDist", "dpfDp", "dpfReq", "dpfCnt", "dpfFuel", "ureaLvl", "soot", "sulfur",
            "dpfLastKm", "regen"));
    /** 가솔린 엔진에서만 오는 값. 디젤이면 숨깁니다. */
    static final java.util.Set<String> GAS_ONLY = new java.util.HashSet<String>(java.util.Arrays.asList(
            "catTemp", "fuelTrim", "timing", "fuelPct"));

    /** 전기차에서는 엔진·변속기 값이 없어 숨깁니다 (1.0.6). */
    static final java.util.Set<String> EV_HIDE = new java.util.HashSet<String>(java.util.Arrays.asList(
            "obdRpm", "obdGearNo", "boost", "intake", "load", "throttle", "rail", "map", "atfTemp", "crankTq",
            "batSoh", "batSoc", "batTemp", "batCharge", "batAmp", "batVolt"));

    /** 디젤이 아닌 연료 엔진 (가솔린·하이브리드·LPG) */
    static boolean gas(SharedPreferences p) {
        String e = p.getString(K_ENGINE, "diesel");
        return "gas".equals(e) || "hybrid".equals(e) || "lpg".equals(e);
    }

    static boolean ev(SharedPreferences p) {
        return "ev".equals(p.getString(K_ENGINE, "diesel"));
    }

    /** 지금 엔진 종류에 맞는 항목인지 */
    static boolean fits(SharedPreferences p, String key) {
        if (ev(p)) return !DIESEL_ONLY.contains(key) && !GAS_ONLY.contains(key) && !EV_HIDE.contains(key);
        return gas(p) ? !DIESEL_ONLY.contains(key) : !GAS_ONLY.contains(key);
    }

    /** 분류별 값 목록 (마지막은 "기타"). 엔진 종류에 맞지 않는 값은 뺍니다. */
    java.util.List<String[]> catItems(int c) {
        java.util.List<String[]> out = new java.util.ArrayList<String[]>();
        if (c < CAT_KEYS.length) {
            for (String k : CAT_KEYS[c])
                for (String[] it : VehicleState.VALUES) if (it[0].equals(k) && fits(prefs, k)) out.add(it);
            return out;
        }
        java.util.Set<String> known = new java.util.HashSet<String>();
        for (String[] ks : CAT_KEYS) known.addAll(java.util.Arrays.asList(ks));
        for (String[] it : VehicleState.VALUES) if (!known.contains(it[0]) && fits(prefs, it[0])) out.add(it);
        return out;
    }

    /**
     * 항목 추가 창: 분류별 단추. 누르면 그 페이지에 켜고(처음 줄은 설치 때 기본 줄, 없으면 둘째 줄),
     * 이미 그 페이지에 켜진 항목(파란색)은 다시 누르면 끕니다. 닫을 때 한 번에 반영합니다.
     */
    private void addItems(final int page) {
        final int pages = OverlayService.pageCount(prefs);
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(24, 8, 24, 8);
        sv.addView(col);
        for (int c = 0; c <= CATS.length; c++) {
            java.util.List<String[]> list = catItems(c);
            if (list.isEmpty()) continue;
            TextView h = small(c < CATS.length ? CATS[c] : "기타");
            h.setTextColor(0xFFF59E0B);
            h.setPadding(0, 14, 0, 2);
            col.addView(h);
            LinearLayout r = null;
            for (int i = 0; i < list.size(); i++) {
                final String[] it = list.get(i);
                if (i % 3 == 0) {
                    r = row();
                    col.addView(r, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT));
                }
                final Button bt = button(it[2]);
                paintAdd(bt, it[0], page, pages);
                bt.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        boolean on = OverlayService.lineOf(prefs, it[0]) != 0
                                && (pages == 1 || OverlayService.pageOf(prefs, it[0]) == page);
                        int def = VehicleState.defaultLine(it[0]);
                        prefs.edit().putInt(OverlayService.K_LINE_PREFIX + it[0], on ? 0 : (def > 0 ? def : 2))
                                .putInt(OverlayService.K_PAGE_PREFIX + it[0], page).commit();
                        paintAdd(bt, it[0], page, pages);
                    }
                });
                r.addView(bt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            }
            int rest = list.size() % 3;
            if (rest != 0) r.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 3 - rest));
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle(I18n.t(pages > 1 ? "항목 추가 · Page " + page : "항목 추가"))
                .setView(sv)
                .setPositiveButton(I18n.t("완료"), null)
                .setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
                    public void onDismiss(android.content.DialogInterface d) {
                        prefs.edit().putInt(OverlayService.K_CUR_PAGE, page).commit(); // 미리보기는 그 페이지로
                        changed();
                    }
                })
                .show();
    }

    /** 추가 창 단추 색: 이 페이지에 켜짐 = 파랑, 다른 페이지에 켜짐 = 회색 글자 + 페이지 번호, 꺼짐 = 흰색. */
    private void paintAdd(Button bt, String key, int page, int pages) {
        int ln = OverlayService.lineOf(prefs, key);
        int pg = OverlayService.pageOf(prefs, key);
        String base = VehicleState.bigLabel(key);
        if (ln != 0 && (pages == 1 || pg == page)) {
            bt.setText("● " + base);
            bt.setTextColor(0xFF38BDF8);
        } else if (ln != 0) {
            bt.setText(base + " (P" + pg + ")");
            bt.setTextColor(0xFF94A3B8);
        } else {
            bt.setText(base);
            bt.setTextColor(Color.WHITE);
        }
    }

    static String valueName(String key) {
        for (String[] it : VehicleState.VALUES) if (it[0].equals(key)) return it[1];
        return key;
    }

    /** 디지털 계기판 칸 i 의 값 고르기: 없음 + 모든 값. */
    private void pickClusterCell(final int i) {
        final String[] keys = new String[VehicleState.VALUES.length + 1];
        String[] names = new String[keys.length];
        keys[0] = "";
        names[0] = "없음";
        String cur = ClusterView.cell(prefs, i);
        int checked = 0;
        for (int k = 0; k < VehicleState.VALUES.length; k++) {
            keys[k + 1] = VehicleState.VALUES[k][0];
            names[k + 1] = VehicleState.VALUES[k][1];
            if (keys[k + 1].equals(cur)) checked = k + 1;
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle(I18n.t("디지털 계기판 칸 " + (i + 1)))
                .setSingleChoiceItems(I18n.t(names), checked, new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        prefs.edit().putString(ClusterView.K_CELL + fi(i), keys[which]).commit();
                        d.dismiss();
                        changed();
                    }
                })
                .setNegativeButton(I18n.t("닫기"), null)
                .show();
    }

    private static int fi(int i) {
        return i;
    }

    /** 작은 창 n 크기를 10%씩 (50~250%). 창은 바로 다시 그려집니다. */
    private void stepMiniSize(int n, int d) {
        int cur = OverlayService.miniStyle(prefs, n, OverlayService.MS_SIZE);
        int nx = Math.max(OverlayService.MINI_SIZE_MIN, Math.min(OverlayService.MINI_SIZE_MAX, cur + d));
        prefs.edit().putInt(OverlayService.K_MINI_PREFIX + n + "_" + OverlayService.MS_SIZE, nx).commit();
        changed();
    }

    /** 작은 창 n 의 값 slot 고르기: 없음 + 모든 값. */
    private void pickMini(final int n, final int slot) {
        final String[] keys = new String[VehicleState.VALUES.length + 1];
        String[] names = new String[keys.length];
        keys[0] = "";
        names[0] = "없음";
        String cur = OverlayService.miniKey(prefs, n, slot);
        int checked = 0;
        for (int i = 0; i < VehicleState.VALUES.length; i++) {
            keys[i + 1] = VehicleState.VALUES[i][0];
            names[i + 1] = VehicleState.VALUES[i][1];
            if (keys[i + 1].equals(cur)) checked = i + 1;
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle(I18n.t("작은 창 " + n + " · 값 " + (slot + 1)))
                .setSingleChoiceItems(I18n.t(names), checked, new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        prefs.edit().putString(OverlayService.K_MINI_PREFIX + n + "_" + OverlayService.SLOT_KEYS[slot], keys[which]).commit();
                        d.dismiss();
                        changed();
                    }
                })
                .setNegativeButton(I18n.t("닫기"), null)
                .show();
    }

    private Button choice(String s, boolean on) {
        Button bt = button(s);
        bt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        bt.setTextColor(on ? INK : TEXT);
        bt.setBackground(buttonBg(on, 7));
        return bt;
    }
}
