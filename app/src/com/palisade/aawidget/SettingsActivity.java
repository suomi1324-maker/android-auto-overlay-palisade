package com.palisade.aawidget;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.os.Bundle;
import android.os.Handler;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/**
 * 상태 창 설정 (1.0.8 리디자인): 왼쪽 아이콘 메뉴 7개 + 카드 본문 + 오른쪽 실시간 미리보기.
 * 기능·동작은 그대로이고 화면 구성만 더 단순·체계적으로 정리했습니다.
 */
public class SettingsActivity extends Activity {

    private SharedPreferences prefs;
    private TextView fuelInfo, eventInfo, obdInfo, recentApps;
    private volatile Integer lastFuelLevel;
    private TextView info, previewRange, previewAmbient, previewBattery;
    private ScrollView contentScroll;
    private final Handler h = new Handler();

    // 새 팔레트
    private static final int BG = 0xFF0A0E16, SIDE = 0xFF0D121C, CARD = 0xFF151D2B, CARD2 = 0xFF111826;
    private static final int LINE = 0xFF1E2A3B, STROKE = 0xFF27354A;
    private static final int TEXT = 0xFFEAF0F7, MUTED = 0xFF8A97A8, MUTED2 = 0xFF5F6C7E;
    private static final int ACCENT = 0xFF4C9DFF, ACCENT_SOFT = 0xFF17294A, ACCENT_INK = 0xFFFFFFFF;
    private static final int GOOD = 0xFF34D399, TRACK = 0xFF2A3446, INK = 0xFF0A2538, SURFACE = 0xFF141F30;

    // 섹션 (왼쪽 메뉴)
    static final String[] SECTIONS = {"차량 · OBD", "위젯 항목", "팝업", "작은 위젯", "모양", "일반", "점검 · 진단"};
    static final String[] FONT_LINES = {"큰 줄", "2줄", "3·4·5줄", "경고 줄"};
    private final LinearLayout[] pages = new LinearLayout[SECTIONS.length];
    private LinearLayout navBox;
    private static int tab = 0;

    // 다시 그리는 동적 영역
    private LinearLayout modeRow, cornerRow, sizeRow, widthRow, heightRow, alphaRow, themeBox, fontBox, textColorRow, bgColorRow, dmBox;
    private LinearLayout pagesRow, itemBox, toggleBox, clusterBox, popupBox, miniBox, engRow;
    private LinearLayout dpfBox;
    private Button modelBtn;
    private Runnable showEng;

    static final String K_LABS = "labsCenterMap";
    static final String[][] MODES = {{DisplayMode.PROJECTION, "AA·카플레이"}, {DisplayMode.ALWAYS, "항상"}, {DisplayMode.OFF, "끄기"}};
    static final String[] CORNERS = {"왼쪽 위", "오른쪽 위", "왼쪽 아래", "오른쪽 아래"};
    static final int[] TRANSPARENCY = {0, 20, 40, 60, 80, 100};
    static final int[] SIZES = {60, 75, 90, 100, 120, 140};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        CrashLog.install(this);
        prefs = getSharedPreferences(OverlayService.PREFS, MODE_PRIVATE);
        I18n.load(prefs);
        startService(new Intent(this, OverlayService.class));

        LinearLayout root = row();
        root.setBackgroundColor(BG);

        // ---------- 왼쪽: 브랜드 + 메뉴 ----------
        LinearLayout side = column();
        side.setBackgroundColor(SIDE);
        side.setPadding(dp(18), dp(22), dp(14), dp(18));
        String ver = "";
        try {
            ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable ignored) {
        }
        LinearLayout brand = column();
        brand.setPadding(dp(8), 0, dp(8), dp(16));
        TextView bn = new I18n.Text(this);
        bn.setText("5W AA / CarPlay Widget");
        bn.setTextColor(TEXT);
        bn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        bn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        brand.addView(bn);
        TextView bs = new I18n.Text(this);
        bs.setText("v" + ver + " · 설정");
        bs.setTextColor(MUTED2);
        bs.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        bs.setPadding(0, dp(4), 0, 0);
        brand.addView(bs);
        side.addView(brand);
        navBox = column();
        // 긴 화면에서 메뉴가 잘리지 않게 스크롤로 감쌉니다 (1.2.1).
        ScrollView navScroll = new ScrollView(this);
        navScroll.setVerticalScrollBarEnabled(false);
        navScroll.setFillViewport(true);
        navScroll.addView(navBox);
        side.addView(navScroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(side, new LinearLayout.LayoutParams(0, -1, 2.0f));

        // ---------- 가운데: 본문 ----------
        contentScroll = new ScrollView(this);
        contentScroll.setFillViewport(true);
        contentScroll.setVerticalScrollBarEnabled(false);
        contentScroll.setPadding(dp(22), dp(18), dp(22), dp(14));
        LinearLayout contentCol = column();
        contentScroll.addView(contentCol);
        for (int i = 0; i < SECTIONS.length; i++) {
            pages[i] = column();
            contentCol.addView(pages[i], new LinearLayout.LayoutParams(-1, -2));
        }
        root.addView(contentScroll, new LinearLayout.LayoutParams(0, -1, 5.4f));

        // ---------- 오른쪽: 미리보기 ----------
        LinearLayout prev = column();
        prev.setBackgroundColor(0xFF0B1019);
        prev.setPadding(dp(20), dp(22), dp(20), dp(18));
        TextView pt = new I18n.Text(this);
        pt.setText("● 미리보기 · 실시간");
        pt.setTextColor(MUTED2);
        pt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        pt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        pt.setPadding(0, 0, 0, dp(14));
        prev.addView(pt);
        LinearLayout metrics = row();
        metrics.setPadding(dp(6), dp(16), dp(6), dp(16));
        metrics.setBackground(panel(CARD, LINE, 16));
        previewRange = addMetric(metrics, "주행 가능");
        previewAmbient = addMetric(metrics, "외기");
        previewBattery = addMetric(metrics, "배터리");
        prev.addView(metrics, new LinearLayout.LayoutParams(-1, -2));
        Button preview = fillBtn("위젯 미리보기");
        preview.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startService(new Intent(OverlayService.ACTION_PREVIEW, null, SettingsActivity.this, OverlayService.class));
                moveTaskToBack(true);
            }
        });
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, -2);
        pp.topMargin = dp(14);
        prev.addView(preview, pp);
        root.addView(prev, new LinearLayout.LayoutParams(0, -1, 2.6f));

        buildVehicle();
        buildItems();
        buildPopup();
        buildSmall();
        buildLook();
        buildGeneral();
        buildCheck();

        setContentView(root);
        rebuild();
        showSection(tab);
    }

    // ===================== 섹션별 정적 구성 =====================

    private void buildVehicle() {
        LinearLayout p = pages[0];
        sectionHead(p, "차량 · OBD", "차종과 OBD 어댑터를 정합니다. 차에는 읽기만 해요 (공조 조작만 빼고).");

        // 차종 · 엔진
        modelBtn = chipBtn("");
        engRow = row();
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
        showEng = new Runnable() {
            public void run() {
                String[] m = CarModels.get(prefs.getString(CarModels.K_MODEL, "palisade"));
                modelBtn.setText(CarModels.name(m) + "  ▾");
                String cur = prefs.getString(K_ENGINE, "diesel");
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
                    Button bt = seg(I18n.t(e[2]), e[1].equals(cur));
                    bt.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            prefs.edit().putString(K_ENGINE, e[1]).apply();
                            showEng.run();
                            sendEng.run();
                            changed();
                        }
                    });
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                    lp.rightMargin = dp(8);
                    engRow.addView(bt, lp);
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
                                showEng.run();
                                changed();
                                d.dismiss();
                            }
                        })
                        .setNegativeButton(I18n.t("닫기"), null)
                        .show();
            }
        });
        showEng.run();
        sendEng.run();
        LinearLayout c1 = card(p, 0, "차종 · 엔진", "5세대 내비 · 현대·기아·제네시스", null);
        addRow(c1, "차종", null, modelBtn);
        addStack(c1, "엔진", null, engRow);

        // OBD 연결 (어댑터)
        final TextView adInfo = small("");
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
        final Button obdOn = chipBtn("OBD 연결: 확인 중");
        final String[] obdNow = {null};
        final Runnable showObdOn = new Runnable() {
            public void run() {
                obdOn.setText("disabled".equals(obdNow[0]) ? "연결: 꺼짐  ▾" : "enabled".equals(obdNow[0]) ? "연결: 켜짐  ▾" : "확인 중  ▾");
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
        LinearLayout c2 = card(p, 0, "OBD 연결", "블루투스 OBD2 어댑터", obdOn);
        c2.addView(adInfo);
        Button scan = outBtn("어댑터 검색 (약 20초)");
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
        Button typeMac = outBtn("주소 직접 입력");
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
        addBtnRow(c2, scan, typeMac);

        // 시동 끄면 어댑터 절전
        final Switch slp = new Switch(this);
        slp.setChecked(prefs.getBoolean("obdSleep", false));
        slp.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton bt, final boolean on) {
                prefs.edit().putBoolean("obdSleep", on).apply();
                new Thread(new Runnable() {
                    public void run() {
                        final String r = send(OBD_SLEEP_PORT, on ? "1" : "0");
                        runOnUiThread(new Runnable() {
                            public void run() {
                                if (!"on".equals(r) && !"off".equals(r)) {
                                    android.widget.Toast.makeText(SettingsActivity.this, I18n.t(r), android.widget.Toast.LENGTH_LONG).show();
                                }
                            }
                        });
                    }
                }).start();
            }
        });
        LinearLayout c3 = card(p, 0, "시동 끄면 어댑터 절전", "어댑터에만 절전 명령(ATLP) · 시험 기능", slp);
        c3.addView(small("OBD 단자는 시동을 꺼도 전원이 살아 있어요. 켜 두면 시동이 꺼졌을 때 어댑터에 절전 명령을 보내고 다시 걸 때까지 연결하지 않습니다. 값싼 복제 어댑터는 무시할 수 있어요."));
    }

    private void buildItems() {
        LinearLayout p = pages[1];
        sectionHead(p, "위젯 항목", "위젯 칸에 어떤 값을, 몇째 줄에 보여줄지 정합니다.");
        pagesRow = row();
        LinearLayout c1 = card(p, 1, "위젯 페이지", "2장 이상이면 항목마다 페이지를 고르고 위젯 ◀ ▶ 로 넘겨요.", null);
        addStack(c1, "페이지 수", null, pagesRow);
        itemBox = column();
        LinearLayout c2 = card(p, 1, "표시 항목", "한 줄에 3개까지 · 켜진 값만 보여줘요.", null);
        c2.addView(itemBox);
        clusterBox = column();
        LinearLayout c3 = card(p, 1, "디지털 계기판 6칸", "계기판 테마 가운데 6칸에 넣을 값.", null);
        c3.addView(clusterBox);
        toggleBox = column();
        LinearLayout c4 = card(p, 1, "표시 켜고 끄기", "경고·안전벨트 같은 켜고 끄기 항목.", null);
        c4.addView(toggleBox);
    }

    private void buildPopup() {
        LinearLayout p = pages[2];
        sectionHead(p, "팝업", "상황이 생길 때만 잠깐 뜨는 창이에요. 끄면 그 값은 위젯 칸으로 돌아가요.");
        popupBox = column();
        p.addView(popupBox);
    }

    private void buildSmall() {
        LinearLayout p = pages[3];
        sectionHead(p, "작은 위젯", "큰 위젯과 별개로, 값 4개까지 담는 작은 창 4개를 띄울 수 있어요.");
        miniBox = column();
        p.addView(miniBox);
    }

    private void buildLook() {
        LinearLayout p = pages[4];
        sectionHead(p, "모양", "위젯의 테마, 글자색, 크기를 정합니다. 바꾸면 오른쪽에 바로 보여요.");
        themeBox = column();
        LinearLayout c1 = card(p, 4, "테마", "테마를 고르면 그 색으로 시작하고, 아래 글자·배경색이 그 위에 적용돼요.", null);
        c1.addView(themeBox);
        dmBox = column();
        LinearLayout cdm = card(p, 4, "드라이브 모드별 색 · 이름표", "디지털 테마의 빛 줄·게이지·그래프·모드 이름이 모드마다 색이 바뀌어요.", null);
        cdm.addView(dmBox);
        textColorRow = column();
        bgColorRow = column();
        alphaRow = row();
        LinearLayout c2 = card(p, 4, "색 · 투명도", null, null);
        addStack(c2, "글자색", null, textColorRow);
        addStack(c2, "배경색", null, bgColorRow);
        addStack(c2, "배경 투명도 (100% = 완전 투명)", null, alphaRow);
        sizeRow = column();
        widthRow = row();
        heightRow = row();
        LinearLayout c3 = card(p, 4, "크기", "모든 테마에 함께 적용돼요.", null);
        addStack(c3, "창 크기 (전체)", null, sizeRow);
        addStack(c3, "위젯 폭 (미디어 칸 맞추기)", "− / + 로 1%씩. 위치는 위젯을 끌어서 맞추세요.", widthRow);
        addStack(c3, "위젯 높이 (아래로 늘리기)", "위젯 아래 끝의 손잡이를 잡고 내려도 돼요. 폭은 그대로예요.", heightRow);
        fontBox = column();
        LinearLayout c4 = card(p, 4, "줄마다 글씨 크기", "네 줄의 크기를 따로 맞춰요.", null);
        c4.addView(fontBox);
    }

    private void setHeight(int pct) {
        prefs.edit().putInt(OverlayService.K_HEIGHT_PCT, pct).commit();
        changed();
    }

    private Button heightSeg(String label, final int pct, boolean on) {
        Button b = seg(label, on);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                setHeight(pct);
            }
        });
        return b;
    }

    private void buildGeneral() {
        LinearLayout p = pages[5];
        sectionHead(p, "일반", "언제 띄울지, 어느 위치에, 언어와 음성 안내를 정합니다.");
        modeRow = row();
        cornerRow = column();
        final int curLang = "en".equals(prefs.getString(I18n.K_LANG, "ko")) ? 1 : 0;
        Button language = chipBtn(I18n.LANG_NAMES[curLang]);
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
        LinearLayout c1 = card(p, 5, "표시 · 위치", "안드로이드 오토·카플레이 화면에 표시. 위젯은 끌어서 옮길 수도 있어요.", null);
        addStack(c1, "표시 모드", null, modeRow);
        addStack(c1, "모서리 위치", null, cornerRow);
        addRow(c1, "언어 / Language", null, language);

        // 연료 보정
        fuelInfo = small("");
        LinearLayout c2 = card(p, 5, "연료 100% 보정", "지금까지 본 가장 큰 주행가능거리를 100%로 봐요. 주유해서 커지면 자동으로 새 최대치가 돼요.", null);
        c2.addView(fuelInfo);
        Button setFull = outBtn("지금이 가득 → 저장");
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
        Button clearFull = outBtn("최대치 지우기");
        clearFull.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().remove(OverlayService.K_FUEL_FULL).commit();
                changed();
                showFuelInfo();
            }
        });
        addBtnRow(c2, setFull, clearFull);

        // 음성 안내
        LinearLayout c3 = card(p, 5, "음성 안내", "DPF 재생이 시작되면 한 번 읽어 줘요: \"" + OverlayService.DPF_SPEECH + "\"", null);
        java.io.File vf = OverlayService.voiceFile("dpf");
        c3.addView(small(vf != null ? "녹음 파일 사용: " + vf.getName() + " (음성 엔진 설정은 파일이 없을 때만 씀)"
                : "녹음 파일 없음: USB 의 palisade-voice/dpf.mp3 를 넣고 다시 켜면 그 목소리로 나옵니다. 지금은 음성 엔진으로 읽습니다."));
        final TextView ttsInfo = small(prefs.getString(OverlayService.K_TTS_STATUS, "아직 읽은 적 없음"));
        final Button engBt = chipBtn("엔진  " + engineLabel(prefs.getString(OverlayService.K_TTS_ENGINE, "")));
        engBt.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickEngine(engBt);
            }
        });
        addRow(c3, "음성 엔진", null, engBt);
        final Button pitchBt = chipBtn("음높이  " + pitchName(prefs.getInt(OverlayService.K_TTS_PITCH, 100)));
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
                                pitchBt.setText("음높이  " + pitchName(vals[which]) + "  ▾");
                                d.dismiss();
                            }
                        })
                        .setNegativeButton(I18n.t("닫기"), null)
                        .show();
            }
        });
        addRow(c3, "음높이", null, pitchBt);
        final LinearLayout sr2 = row();
        addStack(c3, "출력 채널 (소리 안 나면 바꿔서 시험)", null, sr2);
        final Runnable fillStreams = new Runnable() {
            public void run() {
                sr2.removeAllViews();
                int cur = prefs.getInt(OverlayService.K_VOICE_STREAM, 0);
                for (int i = 0; i < OverlayService.VOICE_STREAM_NAMES.length; i++) {
                    final int c = i;
                    final Runnable self = this;
                    Button bt = seg(OverlayService.VOICE_STREAM_NAMES[i], i == cur);
                    bt.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            prefs.edit().putInt(OverlayService.K_VOICE_STREAM, c).commit();
                            self.run();
                        }
                    });
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                    lp.rightMargin = dp(6);
                    sr2.addView(bt, lp);
                }
            }
        };
        fillStreams.run();
        c3.addView(ttsInfo);
        Button tb = outBtn("음성 시험");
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
        addBtnRow(c3, tb, null);
    }

    /** 1.2.8 개인빌드: 누를 때만 한 번 보내는 켜기/끄기 명령. 수집기가 allsignals=yes 가 아니면 거절합니다. */
    private void buildControl(LinearLayout p) {
        final TextView res = small("누를 때 한 번만 보냅니다. 이 차에서 실제로 먹히는지는 시험 중입니다.");
        LinearLayout c = card(p, 6, "차량 제어 (개인빌드 · 시험)", "순정 펌웨어의 켜기/끄기 명령을 그대로 보냅니다.", null);
        c.addView(res);
        // 1.3.3: 공조(에어컨·히터·핸들 열선·김서림·시트·온도) 명령은 실차에서 안 먹혀 뺐습니다.
        String[][] items = {{"trunk", "트렁크 (P단·정차 중에만)"}};
        for (final String[] it : items) {
            TextView name = small(it[1]);
            name.setPadding(0, dp(10), 0, 0);
            c.addView(name);
            final boolean trunk = "trunk".equals(it[0]);
            Button on = outBtn(trunk ? "열기" : "켜기"), off = outBtn(trunk ? "닫기" : "끄기");
            for (final Button bt : new Button[]{on, off}) {
                final String cmd = it[0] + (bt == on ? " 1" : " 0");
                final String label = it[1] + " " + bt.getText();
                bt.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        Runnable go = new Runnable() {
                            public void run() {
                                res.setText(label + " 보내는 중…");
                                new Thread(new Runnable() {
                                    public void run() {
                                        final String r = sendFor(47829, cmd, 3000);
                                        final String t = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(new java.util.Date());
                                        runOnUiThread(new Runnable() {
                                            public void run() {
                                                res.setText(label + ": " + r + " (" + t + ")");
                                            }
                                        });
                                    }
                                }).start();
                            }
                        };
                        if (!trunk) {
                            go.run();
                            return;
                        }
                        final Runnable fgo = go;
                        new android.app.AlertDialog.Builder(SettingsActivity.this)
                                .setTitle("트렁크를 " + (bt == on ? "여시겠습니까?" : "닫으시겠습니까?"))
                                .setMessage("트렁크가 실제로 움직입니다. 뒤에 사람·물건이 없는지 확인하세요.")
                                .setPositiveButton(bt == on ? "열기" : "닫기", new android.content.DialogInterface.OnClickListener() {
                                    public void onClick(android.content.DialogInterface d, int w) {
                                        fgo.run();
                                    }
                                })
                                .setNegativeButton("취소", null)
                                .show();
                    }
                });
            }
            addBtnRow(c, on, off);
        }
        // 비상등: 순정 원격 "라이트" 명령 requestTailHazardLampCmd(미등, 비상등). 값 뜻은 실차 시험 중이라 숫자를 같이 보여 줍니다.
        TextView hzName = small("비상등 (값 뜻은 시험 중)");
        hzName.setPadding(0, dp(10), 0, 0);
        c.addView(hzName);
        String[][] hz = {{"hazard 0 1", "켜기 (0,1)"}, {"hazard 0 2", "끄기 (0,2)"}, {"hazard 0 0", "요청 없음 (0,0)"}};
        LinearLayout hr = row();
        c.addView(hr, new LinearLayout.LayoutParams(-1, -2));
        for (final String[] h : hz) {
            Button bt = outBtn(h[1]);
            final String label = "비상등 " + h[1];
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    res.setText(label + " 보내는 중…");
                    new Thread(new Runnable() {
                        public void run() {
                            final String rr = sendFor(47829, h[0], 3000);
                            final String t = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(new java.util.Date());
                            runOnUiThread(new Runnable() {
                                public void run() {
                                    res.setText(label + ": " + rr + " (" + t + ")");
                                }
                            });
                        }
                    }).start();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.topMargin = dp(8);
            lp.rightMargin = dp(6);
            hr.addView(bt, lp);
        }
    }

    private void buildCheck() {
        LinearLayout p = pages[6];
        sectionHead(p, "점검 · 진단", "차에 읽기만 합니다. 결과는 USB 에 저장돼요.");

        // 버그 제보: 요약 로그를 QR 로 띄우고, 폰에서 확인한 뒤 보냅니다. 차에서는 아무것도 전송하지 않습니다.
        Button qr = chipBtn("");
        qr.setText("QR 만들기");
        qr.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, LogReportActivity.class));
            }
        });
        card(p, 7, "로그 리포트", "문제가 생기면 QR을 폰으로 찍어 개발자에게 보내 주세요.", qr).setVisibility(View.GONE);

        info = small("");
        LinearLayout c0 = card(p, 6, "수집기 상태", "지금 읽고 있는 값", null);
        c0.addView(info);

        LinearLayout cDpf = card(p, 6, "DPF 재생시기 (디젤)", "최근 3회 재생 때 매연 포집량(g)을 배워, 평균 ±0.3g 접근 시 자동 경고합니다. OBD 연결 필요.", null);
        dpfBox = new LinearLayout(this);
        dpfBox.setOrientation(LinearLayout.VERTICAL);
        cDpf.addView(dpfBox);
        rebuildDpf();

        if (PERSONAL_SIGNALS) buildControl(p); // 1.2.8 개인빌드 전용

        recentApps = small("");
        LinearLayout cr = card(p, 6, "최근 화면에 나온 앱", "카플레이에서 안 뜨면 이 목록을 보내 주세요.", null);
        cr.addView(recentApps);

        eventInfo = small("");
        LinearLayout c1 = card(p, 6, "계기판 값 찾기", "3분 동안 기록해 USB 의 palisade-aawidget 폴더에 저장합니다.", null);
        c1.addView(eventInfo);
        Button rec = outBtn("이벤트 기록 3분 (USB)");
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
        addBtnRow(c1, rec, null);

        obdInfo = small("");
        LinearLayout c2 = card(p, 6, "OBD 점검", "지원 PID 개수·값·고장코드를 한 번 읽어 USB 에 저장 (1~5분, 읽기 전용).", null);
        c2.addView(obdInfo);
        Button ob = outBtn("OBD 점검 실행");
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
        addBtnRow(c2, ob, null);

        final TextView clrInfo = small("");
        LinearLayout c3 = card(p, 6, "고장코드 지우기", "지우기 전 코드는 USB 에 남깁니다. 시동 끄고 전원(IGN ON)만 켠 정차에서만 (1~5분).", null);
        c3.addView(clrInfo);
        Button cl = outBtn("고장코드 지우기");
        cl.setTextColor(0xFFF59E0B);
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
        addBtnRow(c3, cl, null);

        final TextView climInfo = small("");
        LinearLayout c4 = card(p, 6, "열선·통풍·창문·공조 조사", "순정 공조·차체 서비스 함수 목록과 파일을 USB palisade-climate 에 복사 (읽기 전용, 1~3분).", null);
        c4.addView(climInfo);
        Button cb = outBtn("차량 제어 조사 실행");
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
        addBtnRow(c4, cb, null);

        final TextView mdInfo = small("");
        LinearLayout c5 = card(p, 6, "미디어 진단", "곡 제목·가수가 안 나올 때: 음악을 틀어 둔 채 누르세요. 위치·전화번호 줄은 빼고 USB 에 저장.", null);
        c5.addView(mdInfo);
        Button mb = outBtn("미디어 진단 저장");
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
        addBtnRow(c5, mb, null);
    }

    // ===================== 동적 영역 다시 그리기 =====================

    private void rebuild() {
        renderNav();

        // 표시 모드
        modeRow.removeAllViews();
        String mode = DisplayMode.normalize(prefs.getString(OverlayService.K_MODE, DisplayMode.PROJECTION));
        for (final String[] m : MODES) {
            Button bt = seg(m[1], m[0].equals(mode));
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putString(OverlayService.K_MODE, m[0]).apply();
                    rebuild();
                    startService(new Intent(OverlayService.ACTION_MODE_CHANGED, null, SettingsActivity.this, OverlayService.class));
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.rightMargin = dp(8);
            modeRow.addView(bt, lp);
        }

        // 모서리
        cornerRow.removeAllViews();
        int corner = prefs.getInt(OverlayService.K_CORNER, 1);
        for (int i = 0; i < CORNERS.length; i++) {
            final int c = i;
            Button bt = seg(CORNERS[i], i == corner);
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putInt(OverlayService.K_CORNER, c)
                            .remove(OverlayService.K_POS_X).remove(OverlayService.K_POS_Y).commit();
                    changed();
                }
            });
            gridAdd(cornerRow, bt, i, 2);
        }

        // 창 크기
        sizeRow.removeAllViews();
        int size = prefs.getInt(OverlayService.K_SIZE, 100);
        for (int i = 0; i < SIZES.length; i++) {
            final int z = SIZES[i];
            Button bt = seg(z + "%", z == size);
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putInt(OverlayService.K_SIZE, z).commit();
                    changed();
                }
            });
            gridAdd(sizeRow, bt, i, 3);
        }

        // 위젯 폭
        widthRow.removeAllViews();
        final int wp = prefs.getInt(OverlayService.K_WIDTH_PCT, OverlayService.WIDTH_DEFAULT);
        Button auto = seg("자동", wp <= 0);
        auto.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putInt(OverlayService.K_WIDTH_PCT, 0).commit();
                changed();
            }
        });
        widthRow.addView(auto, new LinearLayout.LayoutParams(0, -2, 1.2f));
        Button wMinus = stepBtn("−");
        wMinus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int base = wp <= 0 ? OverlayService.WIDTH_DEFAULT : wp;
                prefs.edit().putInt(OverlayService.K_WIDTH_PCT, Math.max(20, Math.min(50, base - 1))).commit();
                changed();
            }
        });
        TextView wv = stepVal(wp <= 0 ? "--" : wp + "%");
        Button wPlus = stepBtn("+");
        wPlus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int base = wp <= 0 ? OverlayService.WIDTH_DEFAULT : wp;
                prefs.edit().putInt(OverlayService.K_WIDTH_PCT, Math.max(20, Math.min(50, base + 1))).commit();
                changed();
            }
        });
        LinearLayout wstep = row();
        wstep.setGravity(Gravity.CENTER_VERTICAL);
        wstep.setBackground(panel(CARD2, STROKE, 11));
        wstep.addView(wMinus);
        wstep.addView(wv);
        wstep.addView(wPlus);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(0, -2, 1f);
        wlp.leftMargin = dp(8);
        widthRow.addView(wstep, wlp);

        // 위젯 높이
        heightRow.removeAllViews();
        final int hp = prefs.getInt(OverlayService.K_HEIGHT_PCT, 0);
        heightRow.addView(heightSeg("자동", 0, hp <= 0), new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(0, -2, 1.3f);
        hl.leftMargin = dp(8);
        heightRow.addView(heightSeg("화면 끝까지", 100, hp >= 100), hl);
        Button hMinus = stepBtn("−"), hPlus = stepBtn("+");
        hMinus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                setHeight(Math.max(OverlayService.HEIGHT_MIN, (hp <= 0 ? 60 : hp) - 5));
            }
        });
        hPlus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                setHeight(Math.min(100, (hp <= 0 ? 50 : hp) + 5));
            }
        });
        LinearLayout hstep = row();
        hstep.setGravity(Gravity.CENTER_VERTICAL);
        hstep.setBackground(panel(CARD2, STROKE, 11));
        hstep.addView(hMinus);
        hstep.addView(stepVal(hp <= 0 ? "--" : hp + "%"));
        hstep.addView(hPlus);
        LinearLayout.LayoutParams hslp = new LinearLayout.LayoutParams(-2, -2);
        hslp.leftMargin = dp(8);
        heightRow.addView(hstep, hslp);

        // 배경 투명도
        alphaRow.removeAllViews();
        int transparency = 100 - Math.max(0, Math.min(100, prefs.getInt(OverlayService.K_ALPHA, 80)));
        for (final int t : TRANSPARENCY) {
            Button bt = seg(t + "%", Math.abs(t - transparency) < 10);
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putInt(OverlayService.K_ALPHA, 100 - t).commit();
                    changed();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.rightMargin = dp(6);
            alphaRow.addView(bt, lp);
        }

        // 테마
        themeBox.removeAllViews();
        int th = prefs.getInt(OverlayService.K_THEME, 0);
        boolean labs = prefs.getBoolean(K_LABS, false) || th == 8;
        LinearLayout tline = null;
        int shown = 0;
        for (int i = 0; i < Theme.NAMES.length; i++) {
            if (i == 8 && !labs) continue;
            final int c = i;
            Button bt = seg(Theme.NAMES[i] + (Theme.isNew(i) ? "   NEW" : ""), i == th);
            bt.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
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
                    prefs.edit().putInt(OverlayService.K_THEME, c).remove(OverlayService.K_TEXT_COLOR).remove(OverlayService.K_BG_COLOR).commit();
                    changed();
                }
            });
            if (shown % 2 == 0) {
                tline = row();
                themeBox.addView(tline, new LinearLayout.LayoutParams(-1, -2));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (shown % 2 == 1) lp.leftMargin = dp(8);
            lp.bottomMargin = dp(8);
            tline.addView(bt, lp);
            shown++;
        }
        if (shown % 2 == 1) tline.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        rebuildDmColors();
        colorRow(textColorRow, OverlayService.K_TEXT_COLOR, OverlayService.TEXT_COLOR_NAMES);
        colorRow(bgColorRow, OverlayService.K_BG_COLOR, OverlayService.BG_COLOR_NAMES);

        // 줄마다 글씨 크기
        fontBox.removeAllViews();
        for (int i = 0; i < FONT_LINES.length; i++) {
            final String key = OverlayService.K_FONT_PREFIX + (i + 1);
            final int cur = Math.max(OverlayService.FONT_MIN, Math.min(OverlayService.FONT_MAX, prefs.getInt(key, 100)));
            Button minus = stepBtn("−");
            minus.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    int z = Math.max(OverlayService.FONT_MIN, Math.min(OverlayService.FONT_MAX, cur - 10));
                    prefs.edit().putInt(key, z).commit();
                    changed();
                }
            });
            Button plus = stepBtn("+");
            plus.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    int z = Math.max(OverlayService.FONT_MIN, Math.min(OverlayService.FONT_MAX, cur + 10));
                    prefs.edit().putInt(key, z).commit();
                    changed();
                }
            });
            addRow(fontBox, FONT_LINES[i], null, stepper(cur + "%", minus, plus));
        }

        rebuildItems();
        rebuildCluster();
        rebuildToggles();
        rebuildPopups();
        rebuildMini();
    }

    private void rebuildItems() {
        VehicleState.setExtras(prefs.getStringSet(K_SEENX, null)); // 1.2.6
        itemBox.removeAllViews();
        final int pages = OverlayService.pageCount(prefs);
        pagesRow.removeAllViews();
        for (int i = 1; i <= OverlayService.MAX_PAGES; i++) {
            final int c = i;
            Button bt = seg(i + (i == 1 ? "장" : "장"), i == pages);
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putInt(OverlayService.K_PAGES, c).putInt(OverlayService.K_CUR_PAGE, 1).commit();
                    changed();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.rightMargin = dp(8);
            pagesRow.addView(bt, lp);
        }

        TextView notice = small("※ 각 줄에 3개까지. 더 고르면 다음 줄로 넘어가요.");
        notice.setTextColor(0xFFF59E0B);
        itemBox.addView(notice);
        for (int pg = 1; pg <= pages; pg++) {
            final int page = pg;
            if (pages > 1) {
                TextView ph = small("PAGE " + pg);
                ph.setTextColor(0xFF94A3B8);
                ph.setPadding(0, dp(10), 0, dp(2));
                itemBox.addView(ph);
            }
            int n = 0;
            for (int line = 1; line <= 5; line++) {
                itemBox.addView(lineHeader(line, page));
                for (final String[] it : VehicleState.VALUES) {
                    final int ln = OverlayService.lineOf(prefs, it[0]);
                    if (ln != line || (pages > 1 && OverlayService.pageOf(prefs, it[0]) != pg)) continue;
                    n++;
                    LinearLayout r = row();
                    r.setGravity(Gravity.CENTER_VERTICAL);
                    r.setPadding(0, dp(6), 0, dp(6));
                    if (itemBox.getChildCount() > 0) addDivider(itemBox);
                    TextView grip = new TextView(this);
                    grip.setText("\u2630");
                    grip.setTextColor(0xFF6B7480);
                    grip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
                    LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-2, -2);
                    glp.rightMargin = dp(10);
                    r.addView(grip, glp);
                    TextView name = new I18n.Text(this);
                    name.setText(it[1]);
                    name.setTextColor(TEXT);
                    name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                    r.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
                    LinearLayout segs = row();
                    for (int l = 1; l <= 5; l++) {
                        final int fl = l;
                        Button sb = seg(LINE_NAMES[l], ln == l);
                        sb.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) {
                                prefs.edit().putInt(OverlayService.K_LINE_PREFIX + it[0], fl)
                                        .putInt(OverlayService.K_PAGE_PREFIX + it[0], page)
                                        .putInt(OverlayService.K_CUR_PAGE, page).commit();
                                changed();
                            }
                        });
                        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
                        slp.rightMargin = dp(4);
                        segs.addView(sb, slp);
                    }
                    r.addView(segs);
                    Button off = stepBtn("✕");
                    off.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            prefs.edit().putInt(OverlayService.K_LINE_PREFIX + it[0], 0).commit();
                            changed();
                        }
                    });
                    LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(-2, -2);
                    olp.leftMargin = dp(8);
                    r.addView(off, olp);
                    attachItemDrag(r, it[0], line, page);
                    itemBox.addView(r, new LinearLayout.LayoutParams(-1, -2));
                }
            }
            if (n == 0) itemBox.addView(small("켜진 항목이 없어요. 아래 + 항목 추가 로 넣으세요."));
            Button add = outBtn(pages > 1 ? "＋ Page " + pg + " 항목 추가" : "＋ 항목 추가");
            add.setTextColor(ACCENT);
            add.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    addItems(page);
                }
            });
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
            alp.topMargin = dp(8);
            itemBox.addView(add, alp);
        }
        Button allObd = outBtn("OBD 값 모두 켜기");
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
        Button allOff = outBtn("표시 항목 전체 끄기");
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
        LinearLayout acts = row();
        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, -2, 1f);
        a1.rightMargin = dp(8);
        a1.topMargin = dp(10);
        acts.addView(allObd, a1);
        LinearLayout.LayoutParams a2 = new LinearLayout.LayoutParams(0, -2, 1f);
        a2.topMargin = dp(10);
        acts.addView(allOff, a2);
        itemBox.addView(acts, new LinearLayout.LayoutParams(-1, -2));
    }

    private void rebuildDpf() {
        if (dpfBox == null) return;
        dpfBox.removeAllViews();
        double[] a = OverlayService.dpfAvg(prefs);
        int n = (int) a[1];
        String csv = prefs.getString(OverlayService.K_DPF_SAMPLES, "");
        StringBuilder st = new StringBuilder();
        if (n >= OverlayService.DPF_SAMPLE_MAX) {
            double avg = a[0];
            st.append(I18n.t("학습 완료")).append(" (").append(n).append("/3) · ")
              .append(I18n.t("평균")).append(' ').append(String.format(java.util.Locale.US, "%.1f", avg)).append(" g\n")
              .append(I18n.t("경고 범위")).append(' ')
              .append(String.format(java.util.Locale.US, "%.1f ~ %.1f g", avg - OverlayService.DPF_SOON_MARGIN, avg + OverlayService.DPF_SOON_MARGIN));
        } else {
            st.append(I18n.t("학습 중")).append(" (").append(n).append("/3) · ")
              .append(I18n.t("재생 3회를 배우면 경고가 켜집니다"));
        }
        st.append('\n').append(I18n.t("표본")).append(": ").append(csv.length() == 0 ? I18n.t("없음") : csv + " g");
        dpfBox.addView(small(st.toString()));

        LinearLayout segs = row();
        addDpfToggle(segs, "음성", OverlayService.K_DPF_SOON_VOICE);
        addDpfToggle(segs, "중앙 팝업", OverlayService.K_DPF_SOON_POP);
        addDpfToggle(segs, "경고줄", OverlayService.K_DPF_SOON_WARN);
        dpfBox.addView(segs);

        Button reset = outBtn("DPF 재생시기 평균 초기화");
        reset.setTextColor(0xFFF26A62);
        reset.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new android.app.AlertDialog.Builder(SettingsActivity.this)
                        .setTitle(I18n.t("DPF 재생시기 평균 초기화"))
                        .setMessage(I18n.t("배운 표본을 지우고 다시 3회 재생을 학습합니다. 학습 전에는 경고가 뜨지 않습니다."))
                        .setPositiveButton(I18n.t("초기화"), new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface d, int w) {
                                prefs.edit().remove(OverlayService.K_DPF_SAMPLES).commit();
                                rebuildDpf();
                                changed();
                            }
                        })
                        .setNegativeButton(I18n.t("닫기"), null)
                        .show();
            }
        });
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
        rp.topMargin = dp(10);
        dpfBox.addView(reset, rp);
    }

    private void addDpfToggle(LinearLayout seg, String label, final String key) {
        final boolean on = prefs.getBoolean(key, true);
        Button b = seg(label, on);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putBoolean(key, !on).commit();
                rebuildDpf();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.rightMargin = dp(6);
        seg.addView(b, lp);
    }

    // ---- 드래그로 항목 순서·줄 바꾸기 (1.2.0) ----
    private java.util.List<String> orderedLineItems(int line, int page) {
        int pages = OverlayService.pageCount(prefs);
        java.util.List<String> xs = new java.util.ArrayList<String>();
        for (String[] it : VehicleState.VALUES) {
            if (OverlayService.lineOf(prefs, it[0]) != line) continue;
            if (pages > 1 && OverlayService.pageOf(prefs, it[0]) != page) continue;
            xs.add(it[0]);
        }
        OverlayService.sortByOrder(prefs, xs);
        return xs;
    }

    private void applyDrop(String dragged, int targetLine, int page, String targetKey, boolean after) {
        if (dragged == null) return;
        java.util.List<String> list = orderedLineItems(targetLine, page);
        list.remove(dragged);
        int idx = list.size();
        if (targetKey != null) {
            int ti = list.indexOf(targetKey);
            idx = ti < 0 ? list.size() : (after ? ti + 1 : ti);
        }
        if (idx < 0) idx = 0;
        if (idx > list.size()) idx = list.size();
        list.add(idx, dragged);
        SharedPreferences.Editor e = prefs.edit();
        e.putInt(OverlayService.K_LINE_PREFIX + dragged, targetLine);
        e.putInt(OverlayService.K_PAGE_PREFIX + dragged, page);
        for (int i = 0; i < list.size(); i++) e.putInt(OverlayService.K_ORDER_PREFIX + list.get(i), i);
        e.commit();
        changed();
        rebuildItems();
    }

    private LinearLayout lineHeader(final int line, final int page) {
        LinearLayout h = row();
        h.setPadding(0, dp(10), 0, dp(4));
        TextView t = small(LINE_NAMES[line] + I18n.t(" (끌어서 순서·줄 이동)"));
        t.setTextColor(ACCENT);
        h.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        h.setOnDragListener(new View.OnDragListener() {
            public boolean onDrag(View self, android.view.DragEvent e) {
                switch (e.getAction()) {
                    case android.view.DragEvent.ACTION_DRAG_STARTED:
                        return true;
                    case android.view.DragEvent.ACTION_DRAG_ENTERED:
                        self.setBackgroundColor(0x224C9DFF);
                        return true;
                    case android.view.DragEvent.ACTION_DRAG_EXITED:
                    case android.view.DragEvent.ACTION_DRAG_ENDED:
                        self.setBackgroundColor(0);
                        return true;
                    case android.view.DragEvent.ACTION_DROP:
                        self.setBackgroundColor(0);
                        Object ls = e.getLocalState();
                        if (ls instanceof String[]) applyDrop(((String[]) ls)[0], line, page, null, false);
                        return true;
                }
                return false;
            }
        });
        return h;
    }

    private void attachItemDrag(final LinearLayout rowV, final String key, final int line, final int page) {
        rowV.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                Object st = new String[]{key, String.valueOf(line), String.valueOf(page)};
                try {
                    v.startDrag(android.content.ClipData.newPlainText("k", key), new View.DragShadowBuilder(v), st, 0);
                } catch (Throwable ignored) {
                }
                return true;
            }
        });
        rowV.setOnDragListener(new View.OnDragListener() {
            public boolean onDrag(View self, android.view.DragEvent e) {
                switch (e.getAction()) {
                    case android.view.DragEvent.ACTION_DRAG_STARTED:
                        return true;
                    case android.view.DragEvent.ACTION_DRAG_ENTERED:
                        self.setBackgroundColor(0x224C9DFF);
                        return true;
                    case android.view.DragEvent.ACTION_DRAG_EXITED:
                    case android.view.DragEvent.ACTION_DRAG_ENDED:
                        self.setBackgroundColor(0);
                        return true;
                    case android.view.DragEvent.ACTION_DROP:
                        self.setBackgroundColor(0);
                        Object ls = e.getLocalState();
                        if (ls instanceof String[]) {
                            boolean after = e.getY() > self.getHeight() / 2f;
                            applyDrop(((String[]) ls)[0], line, page, key, after);
                        }
                        return true;
                }
                return false;
            }
        });
    }

    private void rebuildCluster() {
        clusterBox.removeAllViews();
        for (int half = 0; half < 2; half++) {
            LinearLayout cr = row();
            for (int i = half * 3; i < half * 3 + 3; i++) {
                final int fi = i;
                String cur = ClusterView.cell(prefs, i);
                Button bt = outBtn((i + 1) + "칸  " + (cur.length() == 0 ? "없음" : valueName(cur)) + "  ▾");
                bt.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        pickClusterCell(fi);
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (i % 3 != 0) lp.leftMargin = dp(8);
                lp.bottomMargin = dp(8);
                cr.addView(bt, lp);
            }
            clusterBox.addView(cr, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private void rebuildToggles() {
        toggleBox.removeAllViews();
        for (final String[] it : VehicleState.ITEMS) {
            final String key = OverlayService.K_SHOW_PREFIX + it[0];
            Switch s = new Switch(this);
            s.setChecked(prefs.getBoolean(key, VehicleState.defaultOn(it[0])));
            s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                public void onCheckedChanged(CompoundButton b, boolean on) {
                    prefs.edit().putBoolean(key, on).commit();
                    changed();
                }
            });
            addRow(toggleBox, it[1], null, s);
        }
    }

    private void rebuildPopups() {
        popupBox.removeAllViews();
        // 단속 카메라
        LinearLayout cam = card(popupBox, 2, "단속 카메라", "순정 내비 · 카메라 앞, 구간단속 안에서만", popupSwitch(OverlayService.K_CAM_POP, true));
        addStepRow(cam, "크기", OverlayService.CAM_POP_N);
        // 공조
        // 1.4.6: 비상등 팝업 (순정 BCM 알림, 시험)
        addPosRows(card(popupBox, 2, "비상등 (시험)", "비상등을 켜면 양쪽 화살표가 깜빡입니다", popupSwitch(OverlayService.K_TURN_POP, true)), "turn");
        LinearLayout ac = card(popupBox, 2, "공조", "풍량 · 바람 방향 · AUTO · A/C 가 바뀌면 4초", popupSwitch(OverlayService.K_AC_POP, true));
        card(popupBox, 2, "공조 조작", "위젯의 공조·에어컨 칸이나 공조 팝업을 누르면 조작 화면이 열립니다. 누를 때만 차에 보냅니다", popupSwitch(OverlayService.K_AC_CTL, true));
        final int lay = prefs.getInt(OverlayService.K_AC_LAYOUT, 0);
        LinearLayout layRow = row();
        String[] lays = {"띠", "반 화면", "전체 화면"};
        for (int i = 0; i < 3; i++) {
            final int li = i;
            Button b = seg(lays[i], i == lay);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putInt(OverlayService.K_AC_LAYOUT, li).commit();
                    rebuild();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.rightMargin = dp(6);
            layRow.addView(b, lp);
        }
        addStack(ac, "모양", null, layRow);
        if (lay == 1) {
            final int edge = prefs.getInt(OverlayService.K_AC_EDGE, 0);
            LinearLayout er = row();
            String[] es = {"아래", "위"};
            for (int i = 0; i < 2; i++) {
                final int ei = i;
                Button b = seg(es[i], i == edge);
                b.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        prefs.edit().putInt(OverlayService.K_AC_EDGE, ei).commit();
                        rebuild();
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                lp.rightMargin = dp(6);
                er.addView(b, lp);
            }
            addStack(ac, "붙일 쪽", null, er);
        }
        addStepRow(ac, "크기", OverlayService.AC_POP_N);
        addSecRow(ac, OverlayService.K_AC_SEC, OverlayService.AC_SEC_DEFAULT);
        if (lay == 0) addPosRows(ac, "ac");
        // 미디어
        LinearLayout md = card(popupBox, 2, "미디어", "곡이 바뀌면 화면 위 가운데 · 블루투스·안드로이드 오토", popupSwitch(OverlayService.K_MEDIA_POP, true));
        addStepRow(md, "크기", OverlayService.MEDIA_POP_N);
        addPosRows(md, "media");
        // 디자인
        LinearLayout styleRow = row();
        final int mdStyle = prefs.getInt(OverlayService.K_MEDIA_STYLE, 0);
        for (int i = 0; i < OverlayService.MEDIA_STYLES.length; i++) {
            final int st = i;
            Button sb = seg(OverlayService.MEDIA_STYLES[i], i == mdStyle);
            sb.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putInt(OverlayService.K_MEDIA_STYLE, st).commit();
                    changed();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.rightMargin = dp(6);
            styleRow.addView(sb, lp);
        }
        addStack(md, "디자인", null, styleRow);
        // 보이는 시간
        final int mdSec = prefs.getInt(OverlayService.K_MEDIA_SEC, OverlayService.MEDIA_SEC_DEFAULT);
        Button sMinus = stepBtn("−");
        sMinus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putInt(OverlayService.K_MEDIA_SEC, Math.max(0, mdSec - 1)).commit();
                changed();
            }
        });
        Button sPlus = stepBtn("+");
        sPlus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putInt(OverlayService.K_MEDIA_SEC, Math.min(OverlayService.MEDIA_SEC_MAX, mdSec + 1)).commit();
                changed();
            }
        });
        addRow(md, "보이는 시간", null, stepper(mdSec == 0 ? "고정" : mdSec + "초", sMinus, sPlus));
        // 앨범아트
        final boolean artOn = prefs.getBoolean(OverlayService.K_MEDIA_ART, true);
        Switch artSw = new Switch(this);
        artSw.setChecked(artOn);
        artSw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) {
                prefs.edit().putBoolean(OverlayService.K_MEDIA_ART, on).commit();
                changed();
            }
        });
        addRow(md, "앨범아트 (블루투스만)", "곡 표지를 함께 표시", artSw);
        // 경고 · DPF 알림 (1.2.10: 위치만)
        LinearLayout al = card(popupBox, 2, "경고 · DPF 알림", "도어·DPF 등 경고", null);
        addSecRow(al, OverlayService.K_ALERT_SEC, OverlayService.ALERT_SEC_DEFAULT);
        addPosRows(al, "alert");
    }

    /** 1.3.0: 팝업 보이는 시간. 0 = 무제한(바뀌면 내용만 새로 고침). */
    private void addSecRow(LinearLayout body, final String key, final int def) {
        final int sec = prefs.getInt(key, def);
        Button minus = stepBtn("−");
        minus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putInt(key, sec == 0 ? OverlayService.POP_SEC_MAX : Math.max(1, sec - 1)).commit();
                rebuild();
            }
        });
        Button plus = stepBtn("+");
        plus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putInt(key, sec == 0 ? 0 : sec >= OverlayService.POP_SEC_MAX ? 0 : sec + 1).commit();
                rebuild();
            }
        });
        Button inf = seg("무제한", sec == 0);
        inf.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putInt(key, sec == 0 ? def : 0).commit();
                rebuild();
            }
        });
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(stepper(sec == 0 ? "무제한" : sec + "초", minus, plus));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = dp(8);
        r.addView(inf, lp);
        addRow(body, "보이는 시간", "무제한 = 닫히지 않고 바뀌면 새로 고침", r);
    }

    /** 1.2.10: 팝업 자리 = 9칸 기준 위치 + 미세 이동(20px) + 미리보기 + 기본값. */
    private void addPosRows(LinearLayout body, final String pop) {
        int pi = OverlayService.popIdx(pop);
        final int def = OverlayService.POP_DEF_ANCHOR[pi];
        int a = prefs.getInt("pos_" + pop, def);
        LinearLayout grid = column();
        for (int r = 0; r < 3; r++) {
            LinearLayout gr = row();
            for (int c = 0; c < 3; c++) {
                final int idx = r * 3 + c;
                Button b = seg(idx == a ? "●" : "·", idx == a);
                b.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        prefs.edit().putInt("pos_" + pop, idx).putInt("posx_" + pop, 0).putInt("posy_" + pop, 0).commit();
                        posChanged(pop);
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(54), dp(40));
                lp.rightMargin = dp(6);
                lp.bottomMargin = dp(6);
                gr.addView(b, lp);
            }
            grid.addView(gr);
        }
        addRow(body, "기준 위치", "9칸 중 고르기", grid);
        final int dx = prefs.getInt("posx_" + pop, 0), dy = prefs.getInt("posy_" + pop, 0);
        LinearLayout nudge = row();
        nudge.setGravity(Gravity.CENTER_VERTICAL);
        String[] arrows = {"←", "↑", "↓", "→"};
        final int[][] d = {{-1, 0}, {0, -1}, {0, 1}, {1, 0}};
        for (int i = 0; i < 4; i++) {
            final int ii = i;
            Button b = stepBtn(arrows[i]);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    int nx = prefs.getInt("posx_" + pop, 0) + d[ii][0] * OverlayService.POS_STEP;
                    int ny = prefs.getInt("posy_" + pop, 0) + d[ii][1] * OverlayService.POS_STEP;
                    prefs.edit().putInt("posx_" + pop, Math.max(-1200, Math.min(1200, nx)))
                            .putInt("posy_" + pop, Math.max(-800, Math.min(800, ny))).commit();
                    posChanged(pop);
                }
            });
            nudge.addView(b);
        }
        TextView xy = new TextView(this);
        xy.setText("  x " + dx + " · y " + dy);
        xy.setTextColor(MUTED);
        xy.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        nudge.addView(xy);
        addRow(body, "미세 이동", "한 번에 " + OverlayService.POS_STEP + "px", nudge);
        LinearLayout acts = row();
        Button show = outBtn("미리 보기");
        show.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { posChanged(pop); }
        });
        Button reset = outBtn("기본값");
        reset.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().remove("pos_" + pop).remove("posx_" + pop).remove("posy_" + pop).commit();
                posChanged(pop);
            }
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-2, -2);
        alp.rightMargin = dp(8);
        acts.addView(show, alp);
        acts.addView(reset, alp);
        addRow(body, "위치 확인", "5초 동안 그 자리에 띄움", acts);
    }

    private void posChanged(String pop) {
        rebuild();
        startService(new Intent(OverlayService.ACTION_POS_PREVIEW, null, this, OverlayService.class).putExtra("pop", pop));
    }

    private void rebuildMini() {
        miniBox.removeAllViews();
        for (int m = 1; m <= OverlayService.MINI_COUNT; m++) {
            final int fm = m;
            boolean any = false;
            for (int slot = 0; slot < OverlayService.MINI_SLOTS; slot++) any |= OverlayService.miniKey(prefs, m, slot).length() > 0;
            int size = OverlayService.miniStyle(prefs, m, OverlayService.MS_SIZE);
            Button minus = stepBtn("−");
            minus.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    stepMiniSize(fm, -OverlayService.MINI_SIZE_STEP);
                }
            });
            Button plus = stepBtn("+");
            plus.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    stepMiniSize(fm, OverlayService.MINI_SIZE_STEP);
                }
            });
            LinearLayout card = card(miniBox, 3, "작은 창 " + m + (any ? "" : " (꺼짐)"), "끌어서 옮김 · 겹쳐도 됨", stepper(size + "%", minus, plus));
            // 값 4개
            for (int half = 0; half < 2; half++) {
                LinearLayout vr = row();
                for (int slot = half * 2; slot < half * 2 + 2; slot++) {
                    final int fs = slot;
                    String cur = OverlayService.miniKey(prefs, m, slot);
                    Button bt = outBtn("값 " + (slot + 1) + "  " + (cur.length() == 0 ? "없음" : valueName(cur)) + "  ▾");
                    bt.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            pickMini(fm, fs);
                        }
                    });
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                    if (slot % 2 == 1) lp.leftMargin = dp(8);
                    lp.topMargin = dp(8);
                    vr.addView(bt, lp);
                }
                card.addView(vr, new LinearLayout.LayoutParams(-1, -2));
            }
            // 모양
            LinearLayout sr = row();
            String[][] st = {{OverlayService.MS_TEXT, "글자색"}, {OverlayService.MS_BG, "배경색"}, {OverlayService.MS_ALPHA, "투명도"}};
            for (final String[] x : st) {
                Button bt = outBtn(x[1] + "  ▾");
                bt.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        pickMiniStyle(fm, x[0], x[1]);
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                lp.rightMargin = dp(8);
                lp.topMargin = dp(8);
                sr.addView(bt, lp);
            }
            card.addView(sr, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private Switch popupSwitch(final String key, boolean def) {
        Switch s = new Switch(this);
        s.setChecked(prefs.getBoolean(key, def));
        s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) {
                prefs.edit().putBoolean(key, on).commit();
                changed();
            }
        });
        return s;
    }

    private void addStepRow(LinearLayout body, String label, final int n) {
        int size = OverlayService.miniStyle(prefs, n, OverlayService.MS_SIZE);
        Button minus = stepBtn("−");
        minus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                stepMiniSize(n, -OverlayService.MINI_SIZE_STEP);
            }
        });
        Button plus = stepBtn("+");
        plus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                stepMiniSize(n, OverlayService.MINI_SIZE_STEP);
            }
        });
        addRow(body, label, null, stepper(size + "%", minus, plus));
    }

    // ===================== 네비 / 섹션 전환 =====================

    private void renderNav() {
        navBox.removeAllViews();
        for (int i = 0; i < SECTIONS.length; i++) {
            final int t = i;
            boolean on = i == tab;
            LinearLayout item = row();
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(13), dp(12), dp(13), dp(12));
            if (on) item.setBackground(panel(ACCENT_SOFT, 0, 13));
            Ic ic = new Ic(this, i, on ? 0xFFFFFFFF : MUTED);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(22), dp(22));
            ilp.rightMargin = dp(13);
            item.addView(ic, ilp);
            TextView tv = new I18n.Text(this);
            tv.setText(SECTIONS[i]);
            tv.setTextColor(on ? TEXT : MUTED);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            tv.setTypeface(Typeface.DEFAULT, on ? Typeface.BOLD : Typeface.NORMAL);
            item.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));
            item.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    showSection(t);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(4);
            navBox.addView(item, lp);
            if (i == 4) {
                View sep = new View(this);
                sep.setBackgroundColor(LINE);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1)));
                slp.topMargin = dp(8);
                slp.bottomMargin = dp(8);
                slp.leftMargin = dp(10);
                slp.rightMargin = dp(10);
                navBox.addView(sep, slp);
            }
        }
    }

    private void showSection(int i) {
        tab = i;
        for (int k = 0; k < pages.length; k++) pages[k].setVisibility(k == i ? View.VISIBLE : View.GONE);
        contentScroll.scrollTo(0, 0);
        renderNav();
    }

    // ===================== 작은 아이콘 (왼쪽 메뉴) =====================

    static final class Ic extends View {
        final int code;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Ic(Context c, int code, int color) {
            super(c);
            this.code = code;
            p.setStyle(Paint.Style.STROKE);
            p.setColor(color);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float s = Math.min(w, h);
            float ox = (w - s) / 2f, oy = (h - s) / 2f;
            p.setStrokeWidth(Math.max(2f, s * 0.085f));
            float u = s / 24f;
            switch (code) {
                case 0: { // 차 (차량·OBD)
                    RectF body = new RectF(ox + 3 * u, oy + 10 * u, ox + 21 * u, oy + 16 * u);
                    cv.drawRoundRect(body, 3 * u, 3 * u, p);
                    cv.drawLine(ox + 6 * u, oy + 10 * u, ox + 8 * u, oy + 6 * u, p);
                    cv.drawLine(ox + 8 * u, oy + 6 * u, ox + 16 * u, oy + 6 * u, p);
                    cv.drawLine(ox + 16 * u, oy + 6 * u, ox + 18 * u, oy + 10 * u, p);
                    cv.drawCircle(ox + 8 * u, oy + 17 * u, 1.6f * u, p);
                    cv.drawCircle(ox + 16 * u, oy + 17 * u, 1.6f * u, p);
                    break;
                }
                case 1: { // 목록 (위젯 항목)
                    for (int k = 0; k < 3; k++) {
                        float y = oy + (7 + k * 5) * u;
                        cv.drawCircle(ox + 5 * u, y, 1.0f * u, p);
                        cv.drawLine(ox + 9 * u, y, ox + 19 * u, y, p);
                    }
                    break;
                }
                case 2: { // 팝업
                    RectF win = new RectF(ox + 4 * u, oy + 5 * u, ox + 20 * u, oy + 15 * u);
                    cv.drawRoundRect(win, 2.5f * u, 2.5f * u, p);
                    cv.drawLine(ox + 12 * u, oy + 15 * u, ox + 12 * u, oy + 18 * u, p);
                    cv.drawLine(ox + 9 * u, oy + 18 * u, ox + 15 * u, oy + 18 * u, p);
                    break;
                }
                case 3: { // 작은 위젯
                    RectF out = new RectF(ox + 4 * u, oy + 4 * u, ox + 20 * u, oy + 20 * u);
                    cv.drawRoundRect(out, 3 * u, 3 * u, p);
                    Paint fill = new Paint(p);
                    fill.setStyle(Paint.Style.FILL);
                    RectF in = new RectF(ox + 12.5f * u, oy + 12.5f * u, ox + 18 * u, oy + 18 * u);
                    cv.drawRoundRect(in, 1.5f * u, 1.5f * u, fill);
                    break;
                }
                case 4: { // 모양 (해)
                    cv.drawCircle(ox + 12 * u, oy + 12 * u, 3.4f * u, p);
                    for (int k = 0; k < 8; k++) {
                        double a = Math.PI * k / 4.0;
                        float cx = ox + 12 * u, cy = oy + 12 * u;
                        cv.drawLine(cx + (float) Math.cos(a) * 6.2f * u, cy + (float) Math.sin(a) * 6.2f * u,
                                cx + (float) Math.cos(a) * 8.2f * u, cy + (float) Math.sin(a) * 8.2f * u, p);
                    }
                    break;
                }
                case 5: { // 일반 (톱니)
                    float cx = ox + 12 * u, cy = oy + 12 * u;
                    cv.drawCircle(cx, cy, 5.6f * u, p);
                    cv.drawCircle(cx, cy, 2.3f * u, p);
                    for (int k = 0; k < 8; k++) {
                        double a = Math.PI * k / 4.0;
                        cv.drawLine(cx + (float) Math.cos(a) * 5.6f * u, cy + (float) Math.sin(a) * 5.6f * u,
                                cx + (float) Math.cos(a) * 7.6f * u, cy + (float) Math.sin(a) * 7.6f * u, p);
                    }
                    break;
                }
                case 6: { // 점검 (돋보기)
                    cv.drawCircle(ox + 10 * u, oy + 10 * u, 5 * u, p);
                    cv.drawLine(ox + 13.7f * u, oy + 13.7f * u, ox + 19 * u, oy + 19 * u, p);
                    break;
                }
                case 7: { // 로그 리포트 (QR 모서리 무늬)
                    float[][] c = {{4, 4}, {14, 4}, {4, 14}};
                    for (float[] a : c) cv.drawRoundRect(new RectF(ox + a[0] * u, oy + a[1] * u, ox + (a[0] + 6) * u, oy + (a[1] + 6) * u), 1.5f * u, 1.5f * u, p);
                    cv.drawLine(ox + 14 * u, oy + 14 * u, ox + 16 * u, oy + 14 * u, p);
                    cv.drawLine(ox + 20 * u, oy + 14 * u, ox + 20 * u, oy + 17 * u, p);
                    cv.drawLine(ox + 14 * u, oy + 18 * u, ox + 14 * u, oy + 20 * u, p);
                    cv.drawLine(ox + 18 * u, oy + 20 * u, ox + 20 * u, oy + 20 * u, p);
                    break;
                }
                default:
                    break;
            }
        }
    }

    // ===================== 아래 공통 로직 (동작 유지) =====================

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
                    // 1.2.4: 이 차가 답하지 않는 항목(TPMS·확장 코드)을 항목 목록에서 숨기도록 기억.
                    // OBD 가 연결돼 값을 읽는 중일 때만 갱신합니다 (TPMS 를 찾으면 다시 보임).
                    if (fresh != null && "on".equals(fresh.v.get("obd"))) {
                        String u = fresh.unsupportedCsv();
                        if (!u.equals(prefs.getString(K_NO_ANSWER, ""))) prefs.edit().putString(K_NO_ANSWER, u).apply();
                    }
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if (info != null) info.setText(txt);
                            if (previewRange != null) previewRange.setText(fresh == null ? "—" : fresh.range());
                            String ambient = fresh == null ? null : fresh.ambient();
                            if (previewAmbient != null) previewAmbient.setText(ambient == null ? "—" : ambient + "C");
                            if (previewBattery != null) previewBattery.setText(fresh == null ? "—" : fresh.battery());
                            String ra = prefs.getString(OverlayService.K_RECENT_APPS, "");
                            if (recentApps != null) recentApps.setText(ra.length() == 0 ? "아직 없음" : ra);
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
        if (fuelInfo == null) return;
        int full = prefs.getInt(OverlayService.K_FUEL_FULL, 0);
        Integer now = lastFuelLevel;
        fuelInfo.setText("지금 주행가능 " + (now == null ? "--" : now + " km") + " · 가득 "
                + (full > 0 ? full + " km (최대치)" : "아직 없음"));
    }

    static String seatRaw(VehicleState s) {
        StringBuilder sb = new StringBuilder("시트·공조 원값:");
        String[] keys = {"lampSt", "huTpP", "huTpT", "huTpType", "huTpWp", "drvSeat", "astSeat", "vrDrvSeat", "vrDrvOpt", "vrAstSeat", "vrAstOpt", "seatEvDr", "seatEvAs", "seatWarmUsm",
                "vr5", "vr6", "vr7", "vr8", "vr9", "vr10", "vr11", "vr12", "vr13", "vr22", "vr41", "vr42", "vr43"};
        for (String k : keys) {
            String v = s.v.get(k);
            if (v != null) sb.append(' ').append(k).append('=').append(v);
        }
        for (java.util.Map.Entry<String, String> e : new java.util.TreeMap<String, String>(s.v).entrySet()) {
            if (e.getKey().startsWith("dz")) sb.append(' ').append(e.getKey().substring(2)).append('=').append(e.getValue());
        }
        String lp = s.v.get("lampSt");
        sb.append("\n램프 원값 (미등, 전조등, 안개등, 비상등): ").append(lp == null ? "아직 안 옴" : lp);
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

    /** 1.4.0: 드라이브 모드별 색 켜기·모드마다 색, 작은 값 색, 이름표 언어. */
    private void rebuildDmColors() {
        dmBox.removeAllViews();
        final boolean on = prefs.getBoolean(OverlayService.K_DM_COLOR, true);
        LinearLayout onRow = row();
        Button bOn = seg("켜기", on), bOff = seg("끄기", !on);
        bOn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putBoolean(OverlayService.K_DM_COLOR, true).commit();
                changed();
            }
        });
        bOff.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putBoolean(OverlayService.K_DM_COLOR, false).commit();
                changed();
            }
        });
        onRow.addView(bOn);
        LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(-2, -2);
        ol.leftMargin = dp(6);
        onRow.addView(bOff, ol);
        addRow(dmBox, "드라이브 모드별 색", on ? null : "꺼짐: 테마 기본색 하나로 고정", onRow);
        if (on) {
            for (int i = 0; i < OverlayService.DM_MODES.length; i++) {
                final int mode = OverlayService.DM_MODES[i];
                int cur = prefs.getInt(OverlayService.K_DM_COL_PREFIX + mode, OverlayService.dmDefault(mode));
                LinearLayout sw = row();
                for (int k = 0; k < OverlayService.DM_PALETTE.length; k++) {
                    final int col = OverlayService.DM_PALETTE[k];
                    View chip = new View(this);
                    GradientDrawable d = new GradientDrawable();
                    d.setColor(col == cur ? col : (col & 0x00FFFFFF) | 0x55000000);
                    d.setCornerRadius(dp(7));
                    if (col == cur) d.setStroke(dp(2), 0xFFFFFFFF);
                    chip.setBackgroundDrawable(d);
                    chip.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            prefs.edit().putInt(OverlayService.K_DM_COL_PREFIX + mode, col).commit();
                            changed();
                        }
                    });
                    LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(dp(30), dp(30));
                    if (k > 0) cl.leftMargin = dp(8);
                    sw.addView(chip, cl);
                }
                addRow(dmBox, OverlayService.DM_MODE_NAMES[i], null, sw);
            }
        }
        final boolean white = prefs.getBoolean(OverlayService.K_SMALL_WHITE, false);
        LinearLayout sr = row();
        Button sTheme = seg("테마 따라감", !white), sWhite = seg("흰색", white);
        sTheme.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putBoolean(OverlayService.K_SMALL_WHITE, false).commit();
                changed();
            }
        });
        sWhite.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putBoolean(OverlayService.K_SMALL_WHITE, true).commit();
                changed();
            }
        });
        sr.addView(sTheme);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
        sl.leftMargin = dp(6);
        sr.addView(sWhite, sl);
        addRow(dmBox, "작은 값 글자색", null, sr);
        final boolean en = I18n.wen;
        LinearLayout lr = row();
        Button lKo = seg("한글", !en), lEn = seg("English", en);
        lKo.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                setLang("ko");
            }
        });
        lEn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                setLang("en");
            }
        });
        lr.addView(lKo);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
        ll.leftMargin = dp(6);
        lr.addView(lEn, ll);
        addRow(dmBox, "위젯 글자 언어", "위젯·팝업 글자만 바뀌어요. 설정 화면 언어는 일반 → 언어.", lr);
    }

    /** 1.4.1: 위젯 글자 언어만 바꿉니다 (설정 화면은 그대로). */
    private void setLang(String l) {
        prefs.edit().putString(I18n.K_WIDGET_LANG, l).commit();
        I18n.load(prefs);
        changed();
    }

    private void colorRow(LinearLayout r, final String key, String[] names) {
        r.removeAllViews();
        int cur = prefs.contains(key) || prefs.getInt(OverlayService.K_THEME, 0) == 0 ? prefs.getInt(key, 0) : -1;
        LinearLayout line = null;
        for (int i = 0; i < names.length; i++) {
            final int c = i;
            Button bt = seg(names[i], i == cur);
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putInt(key, c).commit();
                    changed();
                }
            });
            gridAdd(r, bt, i, 3);
        }
    }

    private void changed() {
        rebuild();
        startService(new Intent(OverlayService.ACTION_PREVIEW, null, this, OverlayService.class));
    }

    private int dp(int n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.LEFT);
        return r;
    }

    private GradientDrawable panel(int fill, int stroke, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        if (stroke != 0) d.setStroke(dp(1), stroke);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private void gridAdd(LinearLayout grid, Button bt, int i, int columns) {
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

    // ---- 카드 / 행 ----

    private void sectionHead(LinearLayout page, String title, String sub) {
        TextView t = new I18n.Text(this);
        t.setText(title);
        t.setTextColor(TEXT);
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        page.addView(t);
        TextView s = new I18n.Text(this);
        s.setText(sub);
        s.setTextColor(MUTED);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        s.setPadding(0, dp(6), 0, dp(16));
        page.addView(s);
    }

    private LinearLayout iconChip(int code) {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER);
        box.setBackground(panel(ACCENT_SOFT, 0, 9));
        Ic ic = new Ic(this, code, ACCENT);
        box.addView(ic, new LinearLayout.LayoutParams(dp(18), dp(18)));
        return box;
    }

    /** 카드 한 장을 parent 에 더하고, 내용(행)을 담을 본문 컨테이너를 돌려줍니다. */
    private LinearLayout card(LinearLayout parent, int icon, String title, String desc, View right) {
        LinearLayout c = column();
        c.setBackground(panel(CARD, LINE, 16));
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);
        if (icon >= 0) {
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(34), dp(34));
            clp.rightMargin = dp(12);
            header.addView(iconChip(icon), clp);
        }
        LinearLayout tc = column();
        TextView tt = new I18n.Text(this);
        tt.setText(title);
        tt.setTextColor(TEXT);
        tt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tc.addView(tt);
        if (desc != null) {
            TextView td = new I18n.Text(this);
            td.setText(desc);
            td.setTextColor(MUTED);
            td.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            td.setPadding(0, dp(3), 0, 0);
            tc.addView(td);
        }
        header.addView(tc, new LinearLayout.LayoutParams(0, -2, 1f));
        if (right != null) header.addView(right);
        c.addView(header);
        LinearLayout body = column();
        body.setPadding(0, dp(12), 0, 0);
        c.addView(body);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(14);
        parent.addView(c, lp);
        return body;
    }

    private void addDivider(LinearLayout body) {
        View div = new View(this);
        div.setBackgroundColor(LINE);
        body.addView(div, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
    }

    private void addRow(LinearLayout body, String label, String sub, View control) {
        if (body.getChildCount() > 0) addDivider(body);
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(11), 0, dp(11));
        LinearLayout lc = column();
        lc.addView(rowLabel(label));
        if (sub != null) lc.addView(rowSub(sub));
        r.addView(lc, new LinearLayout.LayoutParams(0, -2, 1f));
        if (control != null) {
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
            clp.leftMargin = dp(10);
            r.addView(control, clp);
        }
        body.addView(r, new LinearLayout.LayoutParams(-1, -2));
    }

    private void addStack(LinearLayout body, String label, String sub, View control) {
        if (body.getChildCount() > 0) addDivider(body);
        LinearLayout box = column();
        box.setPadding(0, dp(11), 0, dp(11));
        box.addView(rowLabel(label));
        if (sub != null) box.addView(rowSub(sub));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = dp(10);
        box.addView(control, clp);
        body.addView(box, new LinearLayout.LayoutParams(-1, -2));
    }

    private void addBtnRow(LinearLayout body, View a, View b) {
        LinearLayout r = row();
        LinearLayout.LayoutParams lpa = new LinearLayout.LayoutParams(0, -2, 1f);
        if (b != null) lpa.rightMargin = dp(8);
        lpa.topMargin = dp(12);
        r.addView(a, lpa);
        if (b != null) {
            LinearLayout.LayoutParams lpb = new LinearLayout.LayoutParams(0, -2, 1f);
            lpb.topMargin = dp(12);
            r.addView(b, lpb);
        }
        body.addView(r, new LinearLayout.LayoutParams(-1, -2));
    }

    private TextView rowLabel(String s) {
        TextView t = new I18n.Text(this);
        t.setText(s);
        t.setTextColor(TEXT);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        return t;
    }

    private TextView rowSub(String s) {
        TextView t = new I18n.Text(this);
        t.setText(s);
        t.setTextColor(MUTED2);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setPadding(0, dp(3), 0, 0);
        return t;
    }

    // ---- 컨트롤 ----

    private LinearLayout stepper(String valueText, Button minus, Button plus) {
        LinearLayout box = row();
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(panel(CARD2, STROKE, 11));
        box.addView(minus);
        box.addView(stepVal(valueText));
        box.addView(plus);
        return box;
    }

    private TextView stepVal(String s) {
        TextView v = new I18n.Text(this);
        v.setText(s);
        v.setTextColor(TEXT);
        v.setGravity(Gravity.CENTER);
        v.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        v.setMinWidth(dp(52));
        return v;
    }

    private Button stepBtn(String s) {
        Button bt = new I18n.Btn(this);
        bt.setText(s);
        bt.setAllCaps(false);
        bt.setTextColor(MUTED);
        bt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        bt.setMinWidth(dp(42));
        bt.setMinHeight(dp(40));
        bt.setPadding(0, 0, 0, 0);
        bt.setBackgroundColor(0);
        return bt;
    }

    private TextView addMetric(LinearLayout metrics, String key) {
        if (metrics.getChildCount() > 0) {
            View divider = new View(this);
            divider.setBackgroundColor(LINE);
            metrics.addView(divider, new LinearLayout.LayoutParams(Math.max(1, dp(1)), -1));
        }
        LinearLayout box = column();
        box.setPadding(dp(3), 0, dp(3), 0);
        metrics.addView(box, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView label = new I18n.Text(this);
        label.setText(key);
        label.setTextColor(MUTED);
        label.setGravity(Gravity.CENTER);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        box.addView(label, new LinearLayout.LayoutParams(-1, -2));
        TextView value = new I18n.Text(this);
        value.setText("—");
        value.setTextColor(TEXT);
        value.setGravity(Gravity.CENTER);
        value.setSingleLine(true);
        value.setEllipsize(TextUtils.TruncateAt.END);
        value.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        value.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        value.setPadding(0, dp(3), 0, 0);
        box.addView(value, new LinearLayout.LayoutParams(-1, -2));
        return value;
    }

    private TextView small(String s) {
        TextView t = new I18n.Text(this);
        t.setText(s);
        t.setTextColor(MUTED);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setPadding(0, dp(2), 0, dp(2));
        return t;
    }

    /** 세그먼트/선택 알약 버튼. */
    private Button seg(String s, boolean on) {
        Button bt = new I18n.Btn(this);
        bt.setText(s);
        bt.setAllCaps(false);
        bt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        bt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        bt.setTextColor(on ? ACCENT_INK : MUTED);
        bt.setMinHeight(dp(42));
        bt.setMinWidth(0);
        bt.setPadding(dp(14), dp(6), dp(14), dp(6));
        bt.setBackground(panel(on ? ACCENT : CARD2, on ? 0 : STROKE, 10));
        return bt;
    }

    /** 바깥선 보조 버튼 (동작 실행). */
    private Button outBtn(String s) {
        Button bt = new I18n.Btn(this);
        bt.setText(s);
        bt.setAllCaps(false);
        bt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        bt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        bt.setTextColor(TEXT);
        bt.setMinHeight(dp(44));
        bt.setMinWidth(0);
        bt.setPadding(dp(14), dp(8), dp(14), dp(8));
        bt.setBackground(panel(CARD2, STROKE, 11));
        return bt;
    }

    /** 채움 버튼 (미리보기). */
    private Button fillBtn(String s) {
        Button bt = new I18n.Btn(this);
        bt.setText(s);
        bt.setAllCaps(false);
        bt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        bt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        bt.setTextColor(ACCENT_INK);
        bt.setMinHeight(dp(48));
        bt.setPadding(dp(14), dp(10), dp(14), dp(10));
        bt.setBackground(panel(ACCENT, 0, 12));
        return bt;
    }

    /** 드롭다운 칩 (목록에서 고르기). */
    private Button chipBtn(String s) {
        Button bt = new I18n.Btn(this);
        bt.setText(s.length() == 0 ? s : s + "  ▾");
        bt.setAllCaps(false);
        bt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        bt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        bt.setTextColor(TEXT);
        bt.setMinHeight(dp(42));
        bt.setMinWidth(0);
        bt.setPadding(dp(15), dp(7), dp(15), dp(7));
        bt.setBackground(panel(CARD2, STROKE, 11));
        return bt;
    }

    static final String[] LINE_NAMES = {"끔", "첫줄", "2줄", "3줄", "4줄", "5줄"};

    private void pickLine(final String[] it, int cur, int curPg, int pages) {
        final int n = pages * 5 + 1;
        final int[] lines = new int[n], pgs = new int[n];
        String[] names = new String[n];
        int checked = n - 1;
        for (int p = 1, i = 0; p <= pages; p++) {
            for (int l = 1; l <= 5; l++, i++) {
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
                                .putInt(OverlayService.K_CUR_PAGE, lines[which] != 0 ? pgs[which] : OverlayService.curPage(prefs)).commit();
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
                                            engBt.setText("엔진  " + engineLabel(pkgs.get(which)) + "  ▾");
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
    static final int[] MINI_ALPHAS = {-1, 100, 80, 60, 40, 20, 0};

    static String miniStyleName(String what, int v) {
        if (OverlayService.MS_SIZE.equals(what)) return v + "%";
        if (v < 0) return "큰 창과 같게";
        if (OverlayService.MS_TEXT.equals(what)) return OverlayService.TEXT_COLOR_NAMES[Math.min(v, OverlayService.TEXT_COLOR_NAMES.length - 1)];
        if (OverlayService.MS_BG.equals(what)) return OverlayService.BG_COLOR_NAMES[Math.min(v, OverlayService.BG_COLOR_NAMES.length - 1)];
        return "투명 " + (100 - v) + "%";
    }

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

    static final String[] CATS = {"기본 차량", "주행", "OBD 엔진", "타이어 · 배터리", "DPF · 요소수", "제어 버튼 (개인빌드)"};
    static final String[][] CAT_KEYS = {
            // (마지막 줄 = 1.2.9 제어 버튼, 아래 끝에 붙임)
            {"range", "fuel", "outside", "battery", "ambient", "coolant", "odo", "seats", "epb", "belts", "climate", "fanLevel", "media", "turnSig"},
            {"gear", "drive", "rpm", "driveMode", "trip", "runTime", "driveTime", "idleTime", "eco", "accel", "steer", "longAcc", "lights", "camera", "obdSpeed", "obdRpm", "obdGearNo"},
            {"obdToggle", "catTemp", "fuelTrim", "timing", "fuelPct", "boost", "fuelRate", "intake", "instEco", "load", "throttle", "maf", "rail", "egr", "ecuVolt", "torque", "crankTq", "fuelTemp", "atfTemp", "egt", "oilTemp", "exhFlow", "baro", "map", "injTiming", "demandTq", "egrErr", "clrDist"},
            {"tpms", "tireTemp", "batSoh", "batSoc", "batTemp", "batCharge", "batAmp", "batVolt", "clusterV", "fuelL"},
            {"dpf", "dpfDist", "dpfDp", "dpfReq", "dpfCnt", "dpfFuel", "ureaLvl", "soot", "sulfur", "dpfLastKm", "regen"},
            {"c_ac", "c_tempDn", "c_tempUp", "c_seatDrv", "c_seatAst", "c_htrstr", "c_defrost", "c_hazard"},
    };

    static final String K_ENGINE = "engineType";
    static final java.util.Set<String> DIESEL_ONLY = new java.util.HashSet<String>(java.util.Arrays.asList(
            "fuelRate", "instEco", "maf", "egr", "torque", "crankTq", "fuelTemp", "egt", "oilTemp", "exhFlow", "injTiming",
            "demandTq", "egrErr", "dpf", "dpfDist", "dpfDp", "dpfReq", "dpfCnt", "dpfFuel", "ureaLvl", "soot", "sulfur",
            "dpfLastKm", "regen"));
    static final java.util.Set<String> GAS_ONLY = new java.util.HashSet<String>(java.util.Arrays.asList(
            "catTemp", "fuelTrim", "timing", "fuelPct"));
    static final java.util.Set<String> EV_HIDE = new java.util.HashSet<String>(java.util.Arrays.asList(
            "obdRpm", "obdGearNo", "boost", "intake", "load", "throttle", "rail", "map", "atfTemp", "crankTq",
            "batSoh", "batSoc", "batTemp", "batCharge", "batAmp", "batVolt"));

    static boolean gas(SharedPreferences p) {
        String e = p.getString(K_ENGINE, "diesel");
        return "gas".equals(e) || "hybrid".equals(e) || "lpg".equals(e);
    }

    static boolean ev(SharedPreferences p) {
        return "ev".equals(p.getString(K_ENGINE, "diesel"));
    }

    static final String K_NO_ANSWER = "obdNoAnswer";

    // 1.2.6 개인빌드 (allsignals=yes): 값이 한 번이라도 나온 항목만 목록에 보입니다.
    static final String K_SEEN = "allsigSeen", K_SEENX = "allsigSeenX", K_ALLSIG_FIRST = "allsigFirst";
    /** 1.3.4: 형 요청으로 1.2.6~1.3.3 에 넣은 순정 전체 신호·차량 제어·방향지시등·문 열림은 모두 껐습니다. */
    static final boolean PERSONAL_SIGNALS = false;
    /** 이 시간 동안은 아무것도 숨기지 않고 값이 나오는지 지켜봅니다. */
    static final long ALLSIG_WATCH_MS = 5 * 60 * 1000L;
    /** 값이 없어도 숨기지 않는 항목: OBD 값(OBD 를 꺼 두고 시험해도 사라지지 않게), 버튼·사건 항목. */
    static final java.util.Set<String> ALLSIG_KEEP = new java.util.HashSet<String>(java.util.Arrays.asList(
            "obdToggle", "camera", "media", "seats", "climate", "fanLevel", "driveMode", "gear", "drive", "range", "fuel"));

    static boolean allsigKeep(String key) {
        if (ALLSIG_KEEP.contains(key) || VehicleState.isCtl(key)) return true;
        for (String[] it : VehicleState.BASE_VALUES)
            if (it[0].equals(key)) return it[1].contains("OBD");
        return true; // 목록에 없는 키는 건드리지 않음
    }

    /** 수집기가 allsig=1 을 보낼 때, 값이 나온 항목 키를 기억합니다. 바뀐 게 있을 때만 저장. */
    static void noteSeen(SharedPreferences p, VehicleState s) {
        if (s == null || !"1".equals(s.v.get("allsig"))) return;
        if (!s.isFresh(System.currentTimeMillis())) return;
        allsigAt = System.currentTimeMillis();
        java.util.Set<String> seen = new java.util.HashSet<String>(p.getStringSet(K_SEEN, new java.util.HashSet<String>()));
        java.util.Set<String> seenX = new java.util.HashSet<String>(p.getStringSet(K_SEENX, new java.util.HashSet<String>()));
        int n0 = seen.size(), x0 = seenX.size();
        int full = p.getInt(OverlayService.K_FUEL_FULL, 0);
        for (String[] it : VehicleState.BASE_VALUES) {
            if (seen.contains(it[0])) continue;
            try {
                String v = s.big(it[0], full);
                if (v != null && v.length() > 0 && !"-".equals(v) && !"--".equals(v)) seen.add(it[0]);
            } catch (Throwable ignored) {
            }
        }
        for (String k : s.v.keySet()) if (VehicleState.isX(k)) seenX.add(k);
        SharedPreferences.Editor e = null;
        if (p.getLong(K_ALLSIG_FIRST, 0) == 0) e = p.edit().putLong(K_ALLSIG_FIRST, System.currentTimeMillis());
        if (seen.size() != n0) e = (e == null ? p.edit() : e).putStringSet(K_SEEN, seen);
        if (seenX.size() != x0) e = (e == null ? p.edit() : e).putStringSet(K_SEENX, seenX);
        if (e != null) e.apply();
    }

    /** 수집기가 마지막으로 allsig=1 을 보낸 때 (이 프로세스 안). 일반 빌드로 돌아가면 숨김이 풀립니다. */
    static volatile long allsigAt;

    static boolean allsigHiding(SharedPreferences p) {
        if (!PERSONAL_SIGNALS) return false;
        long f = p.getLong(K_ALLSIG_FIRST, 0), now = System.currentTimeMillis();
        return f > 0 && now - f > ALLSIG_WATCH_MS && allsigAt > 0 && now - allsigAt < 10 * 60 * 1000L;
    }

    static boolean fits(SharedPreferences p, String key) {
        if (VehicleState.isX(key)) return PERSONAL_SIGNALS; // 값이 나온 것만 목록에 붙어 있음
        if (VehicleState.isCtl(key)) return PERSONAL_SIGNALS; // 1.2.9 개인빌드 제어 버튼
        if (allsigHiding(p) && !allsigKeep(key)
                && !p.getStringSet(K_SEEN, new java.util.HashSet<String>()).contains(key)) return false;
        String na = p.getString(K_NO_ANSWER, "");
        if (na.length() > 0 && java.util.Arrays.asList(na.split(",")).contains(key)) return false;
        if (ev(p)) return !DIESEL_ONLY.contains(key) && !GAS_ONLY.contains(key) && !EV_HIDE.contains(key);
        return gas(p) ? !DIESEL_ONLY.contains(key) : !GAS_ONLY.contains(key);
    }

    java.util.List<String[]> catItems(int c) {
        java.util.List<String[]> out = new java.util.ArrayList<String[]>();
        if (c < CAT_KEYS.length) {
            for (String k : CAT_KEYS[c])
                for (String[] it : VehicleState.VALUES) if (it[0].equals(k) && fits(prefs, k)) out.add(it);
            return out;
        }
        java.util.Set<String> known = new java.util.HashSet<String>();
        for (String[] ks : CAT_KEYS) known.addAll(java.util.Arrays.asList(ks));
        boolean xs = c > CAT_KEYS.length; // 1.2.6: 마지막 묶음 = 순정 신호 (개인빌드)
        for (String[] it : VehicleState.VALUES)
            if (!known.contains(it[0]) && VehicleState.isX(it[0]) == xs && fits(prefs, it[0])) out.add(it);
        return out;
    }

    private void addItems(final int page) {
        final int pages = OverlayService.pageCount(prefs);
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(24, 8, 24, 8);
        sv.addView(col);
        VehicleState.setExtras(prefs.getStringSet(K_SEENX, null)); // 1.2.6
        for (int c = 0; c <= CATS.length + 1; c++) {
            java.util.List<String[]> list = catItems(c);
            if (list.isEmpty()) continue;
            TextView h2 = small(c < CATS.length ? CATS[c] : c == CATS.length ? "기타" : "순정 신호 (값이 나온 것만)");
            h2.setTextColor(0xFFF59E0B);
            h2.setPadding(0, 14, 0, 2);
            col.addView(h2);
            LinearLayout r = null;
            for (int i = 0; i < list.size(); i++) {
                final String[] it = list.get(i);
                if (i % 3 == 0) {
                    r = row();
                    col.addView(r, new LinearLayout.LayoutParams(-1, -2));
                }
                final Button bt = outBtn(VehicleState.isX(it[0]) ? it[0].substring(2) : it[2]);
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
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                lp.leftMargin = 6;
                lp.rightMargin = 6;
                lp.bottomMargin = 8;
                r.addView(bt, lp);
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
                        prefs.edit().putInt(OverlayService.K_CUR_PAGE, page).commit();
                        changed();
                    }
                })
                .show();
    }

    private void paintAdd(Button bt, String key, int page, int pages) {
        int ln = OverlayService.lineOf(prefs, key);
        int pg = OverlayService.pageOf(prefs, key);
        String base = VehicleState.bigLabel(key);
        if (ln != 0 && (pages == 1 || pg == page)) {
            bt.setText("● " + base);
            bt.setTextColor(ACCENT);
        } else if (ln != 0) {
            bt.setText(base + " (P" + pg + ")");
            bt.setTextColor(0xFF94A3B8);
        } else {
            bt.setText(base);
            bt.setTextColor(TEXT);
        }
    }

    static String valueName(String key) {
        for (String[] it : VehicleState.VALUES) if (it[0].equals(key)) return it[1];
        return key;
    }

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

    private void stepMiniSize(int n, int d) {
        int cur = OverlayService.miniStyle(prefs, n, OverlayService.MS_SIZE);
        int nx = Math.max(OverlayService.MINI_SIZE_MIN, Math.min(OverlayService.MINI_SIZE_MAX, cur + d));
        prefs.edit().putInt(OverlayService.K_MINI_PREFIX + n + "_" + OverlayService.MS_SIZE, nx).commit();
        changed();
    }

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
}
