package com.palisade.aawidget;

import android.app.ActivityManager;
import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;

/**
 * 안드로이드 오토 화면 위에 작은 차량 상태 창을 띄웁니다.
 * 1초마다 맨 앞 화면이 안드로이드 오토인지 보고, 수집기(127.0.0.1:47820)에서 값을 받아 그립니다.
 * 창은 포커스를 가져가지 않으므로 안드로이드 오토 조작을 막지 않습니다(창 자체를 누를 때만 반응).
 */
public class OverlayService extends Service {

    public static final String PREFS = "aawidget";
    public static final String K_MODE = "mode";       // DisplayMode: aacp, always, off (legacy aa accepted)
    public static final String K_RECENT_APPS = "recentApps"; // 최근 맨 앞에 온 앱 (카플레이 앱 이름 확인용)
    public static final String K_CORNER = "corner";   // 0 왼쪽 위, 1 오른쪽 위, 2 왼쪽 아래, 3 오른쪽 아래
    public static final String K_COMPACT = "compact";
    public static final String K_ALPHA = "alpha";     // 배경 불투명도 0~100 (0 = 완전 투명)
    public static final String K_TEXT_COLOR = "textColor"; // TEXT_COLORS 번호
    public static final String K_BG_COLOR = "bgColor";     // BG_COLORS 번호
    public static final String K_THEME = "theme";          // Theme.NAMES 번호 (0 = 기본)
    /** 1.4.0: 드라이브 모드별 포인트색 켜기 (기본 켜짐), 모드별 색 dmCol_<모드번호>, 작은 값 흰색. */
    public static final String K_DM_COLOR = "dmColor", K_DM_COL_PREFIX = "dmCol_", K_SMALL_WHITE = "smallWhite";
    /** 드라이브 모드 번호(0 컴포트, 1 스포츠, 2 에코, 5 스마트)와 기본 포인트색. */
    public static final int[] DM_MODES = {0, 2, 1, 5};
    public static final String[] DM_MODE_NAMES = {"컴포트", "에코", "스포츠", "스마트"};
    public static final int[] DM_PALETTE = {0xFF3DA9FF, 0xFF2BE3A0, 0xFFFF3B5C, 0xFFB86BFF, 0xFFF5F7FA};

    static int dmDefault(int mode) {
        return mode == 2 ? DM_PALETTE[1] : mode == 1 ? DM_PALETTE[2] : mode == 5 ? DM_PALETTE[3] : DM_PALETTE[0];
    }

    /** 지금 드라이브 모드의 포인트색. 끄거나 모드를 모르면 테마 색. */
    int accentFor(VehicleState s) {
        if (theme == null) return 0xFF3DA9FF;
        if (s == null || !prefs.getBoolean(K_DM_COLOR, true)) return theme.accent;
        Integer m = s.i("dm");
        if (m == null || m < 0 || m > 14) m = s.i("dmCur");
        if (m == null || (m != 0 && m != 1 && m != 2 && m != 5)) return theme.accent;
        return prefs.getInt(K_DM_COL_PREFIX + m, dmDefault(m));
    }
    public static final int SIZE_MIN = 50, SIZE_MAX = 150;
    public static final String[] TEXT_COLOR_NAMES = {"흰색", "노랑", "하늘", "초록", "주황", "검정"};
    public static final int[] TEXT_COLORS = {0xFFFFFFFF, 0xFFFDE047, 0xFF7DD3FC, 0xFF86EFAC, 0xFFFDBA74, 0xFF111111};
    public static final String[] BG_COLOR_NAMES = {"남색", "검정", "회색", "흰색", "파랑", "초록"};
    public static final int[] BG_COLORS = {0x080E18, 0x000000, 0x374151, 0xF8FAFC, 0x1E3A8A, 0x14532D};
    // 가득 주유 뒤 사용자가 저장한 주행가능거리 km (0 = 아직 없음). 예전 "fuelFull"(게이지 단계)은 연료량이 아니어서 버립니다.
    public static final String K_FUEL_FULL = "fuelFullRange";
    /** 줄별 글씨 크기 % (fs1 큰 줄, fs2 둘째 줄, fs3 셋째 줄, fs4 경고 줄). 창 크기와 곱해집니다. */
    public static final String K_FONT_PREFIX = "fs";
    public static final int FONT_MIN = 60, FONT_MAX = 200;

    private float fs(int line) {
        return Math.max(FONT_MIN, Math.min(FONT_MAX, prefs.getInt(K_FONT_PREFIX + line, 100))) / 100f;
    }

    /** 1.4.9: 높이를 늘렸을 때의 칸 글자 배율까지 곱한 줄별 글씨 크기. 같은 줄의 값은 같은 크기로 커집니다. */
    private float fz(int line) {
        return fs(line) * (line == 1 ? zBig : zSmall);
    }

    /** 이름표는 값만큼 크게 키우지 않습니다. */
    private float fl(int line) {
        return fs(line) * Math.min(LABEL_MAX, line == 1 ? zBig : zSmall);
    }

    public static final String K_SIZE = "size";       // 창 크기 % (60~140, 글자·여백이 함께 커지고 작아짐)
    public static final String K_POS_X = "posX";     // 끌어서 옮긴 위치 (왼쪽 위 기준 px, -1 = 모서리 설정 사용)
    public static final String K_POS_Y = "posY";
    public static final String K_SHOW_PREFIX = "show_"; // show_range 등: false 면 상태 창에서 숨김
    public static final String ACTION_PREVIEW = "com.palisade.aawidget.PREVIEW";
    public static final String ACTION_MODE_CHANGED = "com.palisade.aawidget.MODE_CHANGED";
    public static final String ACTION_REFRESH = "com.palisade.aawidget.REFRESH";
    public static final String ACTION_SAY_TEST = "com.palisade.aawidget.SAY_TEST";
    /** 1.2.10: 팝업 위치 미리 띄워 보기. extra "pop" = POP_NAMES 중 하나. */
    public static final String ACTION_POS_PREVIEW = "com.palisade.aawidget.POS_PREVIEW";
    /** 위치 조절 가능한 팝업 (설정 키 pos_/posx_/posy_ + 이름). */
    public static final String[] POP_NAMES = {"turn", "ac", "media", "alert"};
    public static final String[] POP_LABELS = {"◀ 방향지시등 ▶", "❄ 공조", "♪ 미디어", "⚠ 경고 · DPF 알림"};
    /** 기본 자리: 0 위왼 1 위가운데 2 위오른 3 가운데왼 4 가운데 5 가운데오른 6 아래왼 7 아래가운데 8 아래오른. */
    public static final int[] POP_DEF_ANCHOR = {1, 7, 1, 4};
    private static final int[] POP_DEF_MARGIN = {30, 40, 28, 24};
    private static final int[] ANCHOR_G = {
            Gravity.TOP | Gravity.LEFT, Gravity.TOP | Gravity.CENTER_HORIZONTAL, Gravity.TOP | Gravity.RIGHT,
            Gravity.CENTER_VERTICAL | Gravity.LEFT, Gravity.CENTER, Gravity.CENTER_VERTICAL | Gravity.RIGHT,
            Gravity.BOTTOM | Gravity.LEFT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, Gravity.BOTTOM | Gravity.RIGHT};
    public static final int POS_STEP = 20;
    /** 1.3.0: 공조·경고 팝업 보이는 시간(초). 0 = 무제한. */
    public static final String K_AC_SEC = "acPopSec", K_ALERT_SEC = "alertPopSec";
    public static final int AC_SEC_DEFAULT = 4, ALERT_SEC_DEFAULT = 5, POP_SEC_MAX = 60;
    /** 1.3.0: 위젯 제어 버튼을 누르면 공조 팝업에 "방금: …" 과 바꾼 칸 강조. */
    private String acNow, acHl;
    private long acNowUntil;

    private static String seatWord(int st) {
        if (st >= 3 && st <= 5) return "통풍 " + (st - 2) + "단";
        if (st >= 6 && st <= 8) return "열선 " + (st - 5) + "단";
        return "꺼짐";
    }

    /**
     * 1.5.1: 핸들 열선. 순정 서비스는 차가 아무것도 안 보내도 0 을 주므로, 한 번이라도 켜짐(1)을 본 차에서만 0 을 "꺼짐"으로 봅니다.
     * 그 전에는 null (모름).
     */
    private Boolean steerHeatOn(VehicleState s) {
        Integer v = s == null ? null : s.steerHeat();
        if (v == null) return null;
        boolean seen = prefs.getBoolean("steerHeatSeen", false);
        if (v == 1 && !seen) prefs.edit().putBoolean("steerHeatSeen", true).commit();
        return v == 1 ? Boolean.TRUE : seen ? Boolean.FALSE : null;
    }

    private boolean defrostOn(VehicleState s) {
        // 1.5.1: 바람 방향이 앞유리(5)나 자동 김서림 제거(6)면 켜진 것으로 봅니다. (전엔 안 들어오는 신호를 봤습니다)
        Integer v = s == null ? null : s.i("datcMode");
        return v != null && (v == 5 || v == 6);
    }

    private void hlChip(TextView chip, float k) {
        ((GradientDrawable) chip.getBackground()).setStroke(Math.max(2, Math.round(4 * k)), 0xFFFDE68A);
    }

    private TextView offChip(String s, float k) {
        TextView c = acChip(s, k);
        ((GradientDrawable) c.getBackground()).setColor(0xFF475569);
        c.setTextColor(0xFFE5E7EB);
        return c;
    }

    static int popIdx(String name) {
        for (int i = 0; i < POP_NAMES.length; i++) if (POP_NAMES[i].equals(name)) return i;
        return -1;
    }

    /** 사용자가 정한 자리(9칸 + 미세 이동)를 팝업 창에 적용. dx 는 항상 오른쪽(+), dy 는 항상 아래쪽(+). */
    private void placePopup(WindowManager.LayoutParams lp, String name) {
        int i = popIdx(name);
        if (i < 0 || prefs == null) return;
        int a = prefs.getInt("pos_" + name, POP_DEF_ANCHOR[i]);
        if (a < 0 || a > 8) a = POP_DEF_ANCHOR[i];
        int dx = prefs.getInt("posx_" + name, 0), dy = prefs.getInt("posy_" + name, 0);
        int mx = px(24), my = px(POP_DEF_MARGIN[i]);
        int col = a % 3, row = a / 3;
        lp.gravity = ANCHOR_G[a];
        lp.x = col == 0 ? mx + dx : col == 1 ? dx : mx - dx;
        lp.y = row == 0 ? my + dy : row == 1 ? dy : my - dy;
    }

    private View posPreview;
    private final Runnable hidePosPreview = new Runnable() {
        public void run() {
            if (posPreview != null) {
                try { wm.removeView(posPreview); } catch (Throwable ignored) { }
                posPreview = null;
            }
        }
    };

    private void showPosPreview(String name) {
        int i = popIdx(name);
        if (i < 0 || wm == null) return;
        h.removeCallbacks(hidePosPreview);
        hidePosPreview.run();
        try {
            TextView t = new TextView(this);
            t.setText(POP_LABELS[i] + "  (위치 미리보기)");
            t.setTextColor(0xFFFFFFFF);
            t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(26));
            t.setPadding(px(22), px(14), px(22), px(14));
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setColor(0xE6111827);
            bg.setCornerRadius(px(14));
            bg.setStroke(px(3), 0xFF60A5FA);
            t.setBackground(bg);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            placePopup(lp, name);
            lp.setTitle("PalisadeAaWidgetPosPreview");
            wm.addView(t, lp);
            posPreview = t;
            h.postDelayed(hidePosPreview, 5000);
        } catch (Throwable ignored) {
            posPreview = null;
        }
    }
    /** 음성 안내 결과 (점검 탭에 보여 줌) */
    public static final String K_TTS_STATUS = "ttsStatus";
    public static final String K_TTS_ENGINE = "ttsEngine"; // 음성 엔진 패키지 ("" = 헤드유닛 기본)
    public static final String K_TTS_PITCH = "ttsPitch";   // 음높이 % (100 = 보통, 높이면 여성에 가까운 소리)
    /** 미리 녹음한 음성 파일 폴더 (수집기가 패키지 voice/ 와 USB palisade-voice/ 에서 복사) */
    public static final String VOICE_DIR = "/data/local/tmp/palisade-aawidget/voice";

    /** name 의 녹음 파일 (dpf.mp3 등). 없으면 null. */
    public static File voiceFile(String name) {
        for (String ext : new String[]{".mp3", ".ogg", ".m4a", ".wav"}) {
            File f = new File(VOICE_DIR, name + ext);
            if (f.isFile() && f.canRead() && f.length() > 0) return f;
        }
        return null;
    }

    public static final String DPF_SPEECH = "DPF가 재생중입니다. 시속 60킬로미터 이상, 알피엠 1500 이상을 유지해주세요.";
    // 1.2.0 DPF 재생 예측: 최근 3회 재생 때 매연 포집량(g)을 배워 평균 ±0.3g 접근 시 경고.
    public static final String K_DPF_SAMPLES = "dpfSamples";      // 최근 3회 매연 g, CSV
    public static final String K_DPF_SOON_VOICE = "dpfSoonVoice"; // 음성 안내 켜기 (기본 켬)
    public static final String K_DPF_SOON_POP = "dpfSoonPop";     // 화면 중앙 팝업 켜기 (기본 켬)
    public static final String K_DPF_SOON_WARN = "dpfSoonWarn";   // 위젯 경고줄 표시 (기본 켬)
    public static final String DPF_SOON_WARN = "곧 DPF 재생";
    public static final String DPF_SOON_SPEECH = "곧 디피에프 재생이 시작됩니다. 가능하면 고속 주행을 유지해 주세요.";
    static final int DPF_SAMPLE_MAX = 3;
    static final double DPF_SOON_MARGIN = 0.3;

    static final int PORT = 47820;
    static final String STATE_FILE = "/data/local/tmp/palisade-aawidget/state.txt";

    private final Handler h = new Handler();
    private WindowManager wm;
    private SharedPreferences prefs;
    private View root;
    private boolean shown;
    private long previewUntil;
    private volatile VehicleState state = VehicleState.parse("");
    private volatile boolean fetching;
    private String topPackage = "";

    private TextView extra;
    private TextView detail, warn, compactLine, status;
    private LinearLayout fullBox;
    private LinearLayout pager; // 위젯 페이지 넘김 줄 (◀ 1 / 3 ▶), 페이지가 2장 이상일 때만
    private TextView pageLabel;
    private FuelBar fuelBar;
    /** 큰 글씨 줄: 고른 값마다 칸 하나 (값, 아래 이름). 한 줄에 3칸씩 bigBox 안의 가로줄에 놓습니다. */
    private LinearLayout bigBox;
    private final java.util.Map<String, TextView> bigValues = new java.util.HashMap<String, TextView>();
    private final java.util.Map<String, View> bigCells = new java.util.LinkedHashMap<String, View>();
    private String bigFlow;
    /** 둘째·셋째 줄도 칸 (값 위, 이름 아래). 한 줄에 3칸씩. */
    private LinearLayout line2Box, line3Box, line4Box, line5Box;
    private final java.util.Map<String, TextView> smallValues = new java.util.HashMap<String, TextView>();
    private final java.util.Map<String, View> smallCells2 = new java.util.LinkedHashMap<String, View>();
    private final java.util.Map<String, View> smallCells3 = new java.util.LinkedHashMap<String, View>();
    private final java.util.Map<String, TextView> smallValues3 = new java.util.HashMap<String, TextView>();
    /** 1.4.2: 넷째·다섯째 줄 (형 "다섯 번째 줄까지"). 글씨 크기는 셋째 줄 설정을 따릅니다. */
    private final java.util.Map<String, View> smallCells4 = new java.util.LinkedHashMap<String, View>(), smallCells5 = new java.util.LinkedHashMap<String, View>();
    private final java.util.Map<String, TextView> smallValues4 = new java.util.HashMap<String, TextView>(), smallValues5 = new java.util.HashMap<String, TextView>();
    private String flow2, flow3, flow4, flow5;
    /** 칸 하나의 폭(px). 모든 줄이 같은 폭이라 세로로 가운데가 맞습니다. */
    private int cellW;
    private final java.util.List<TextView> cellLabels = new java.util.ArrayList<TextView>();

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        CrashLog.install(this);
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        startInForeground();
        h.post(tick);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_SAY_TEST.equals(intent.getAction())) announce("dpf", DPF_SPEECH);
        if (intent != null && ACTION_POS_PREVIEW.equals(intent.getAction())) {
            showPosPreview(intent.getStringExtra("pop"));
            return START_STICKY;
        }
        if (intent != null && ACTION_PREVIEW.equals(intent.getAction())) {
            previewUntil = SystemClock.uptimeMillis() + 15000L;
        }
        if (intent != null && ACTION_MODE_CHANGED.equals(intent.getAction())) previewUntil = 0L;
        if (intent != null && (ACTION_REFRESH.equals(intent.getAction()) || ACTION_PREVIEW.equals(intent.getAction()))) {
            removeWindow(); // 위치·크기 설정을 다시 적용
        }
        h.removeCallbacks(tick);
        h.post(tick);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (player != null) {
            try {
                player.release();
            } catch (Throwable ignored) {
            }
            player = null;
        }
        if (tts != null) {
            try {
                tts.shutdown();
            } catch (Throwable ignored) {
            }
            tts = null;
        }
        h.removeCallbacks(tick);
        removeWindow();
        super.onDestroy();
    }

    private void startInForeground() {
        // 시스템이 메모리 정리로 서비스를 끄지 않도록 합니다.
        Intent open = new Intent(this, SettingsActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, 0);
        Notification n = new Notification.Builder(this)
                .setSmallIcon(R.drawable.icon)
                .setContentTitle(getString(R.string.app_name))
                .setContentText(I18n.t("안드로이드 오토 상태 창 실행 중"))
                .setContentIntent(pi)
                .setOngoing(true)
                .getNotification();
        startForeground(1, n);
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            try {
                step();
            } catch (Throwable ignored) {
            }
            h.postDelayed(this, 250L); // 1.0.3: 1초 → 0.25초 (수집기는 속도·기어를 0.2초마다 읽음)
        }
    };

    private void step() {
        String mode = prefs.getString(K_MODE, DisplayMode.PROJECTION);
        topPackage = topPackage();
        boolean preview = SystemClock.uptimeMillis() < previewUntil;
        noteTop(topPackage);
        boolean want = DisplayMode.shouldShow(mode, topPackage, preview);
        // 디지털 계기판은 화면을 다 덮으므로, 이 앱 설정 화면이 열려 있으면 내립니다 (설정을 만질 수 있게).
        if (want && getPackageName().equals(topPackage) && Theme.get(prefs.getInt(K_THEME, 0)).fullScreen) want = false;
        if (!want) {
            clusterHidden = false; // 다음에 화면이 뜨면 계기판부터
            widgetHidden = false;
            removeWindow();
            return;
        }
        fetchAsync();
        VehicleState.nowPlaying = nowPlaying(state);
        if (!shown) addWindow();
        if (shown) syncMinis();
        render();
        syncCamPop();
        checkClimate();
        checkTurn();
        checkMedia();
    }

    /**
     * 곡 정보 "제목 - 가수" (1.0.3): 헤드유닛 미디어 연결(RemoteController)이 있으면 그것, 없으면 수집기가
     * 순정 블루투스·라디오 화면 로그에서 읽은 값, 그것도 없으면 안드로이드 오토·카플레이 알림.
     */
    static String nowPlaying(VehicleState s) {
        String rt = MediaListener.title;
        if (rt != null && rt.trim().length() > 0) return MediaListener.nowPlaying();
        String t = s == null ? null : s.v.get("mediaT"), a = s == null ? null : s.v.get("mediaA");
        if (t != null && t.trim().length() > 0) return a == null || a.trim().length() == 0 ? t.trim() : t.trim() + " - " + a.trim();
        return MediaListener.nowPlaying();
    }

    private String lastNoted = "";

    /** 맨 앞 앱이 바뀌면 최근 5개를 저장합니다. 설정의 점검 탭에서 카플레이 앱 이름을 확인할 수 있습니다. */
    private void noteTop(String pkg) {
        if (pkg == null || pkg.length() == 0 || pkg.equals(lastNoted) || pkg.equals(getPackageName())) return;
        lastNoted = pkg;
        String old = prefs.getString(K_RECENT_APPS, "");
        StringBuilder sb = new StringBuilder(pkg);
        int n = 1;
        for (String x : old.split("\n")) {
            if (x.length() == 0 || x.equals(pkg) || n >= 5) continue;
            sb.append('\n').append(x);
            n++;
        }
        prefs.edit().putString(K_RECENT_APPS, sb.toString()).commit();
    }

    @SuppressWarnings("deprecation")
    private String topPackage() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            List<ActivityManager.RunningTaskInfo> t = am.getRunningTasks(1);
            if (t != null && !t.isEmpty()) {
                ComponentName c = t.get(0).topActivity;
                if (c != null) return c.getPackageName();
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    // ------------------------------------------------------------ 값 받기

    private void fetchAsync() {
        if (fetching) return;
        fetching = true;
        new Thread(new Runnable() {
            public void run() {
                try {
                    String line = readSocket();
                    if (line == null || line.length() == 0) line = readFile();
                    if (line != null && line.length() > 0) state = VehicleState.parse(line);
                } finally {
                    fetching = false;
                }
            }
        }, "aawidget-fetch").start();
    }

    static String readSocket() {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress("127.0.0.1", PORT), 400);
            s.setSoTimeout(600);
            return readAll(s.getInputStream());
        } catch (Throwable t) {
            return null;
        } finally {
            try {
                s.close();
            } catch (Throwable ignored) {
            }
        }
    }

    static String readFile() {
        try {
            return readAll(new FileInputStream(new File(STATE_FILE)));
        } catch (Throwable t) {
            return null;
        }
    }

    static String readAll(InputStream in) throws Exception {
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            int n;
            while ((n = in.read(buf)) > 0 && bo.size() < 16384) bo.write(buf, 0, n);
            return bo.toString("UTF-8");
        } finally {
            in.close();
        }
    }

    // ------------------------------------------------------------ 창

    private float scale() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int w = Math.max(dm.widthPixels, dm.heightPixels);
        // 화면 기준 배율 × 설정의 창 크기(%)
        int size = Math.max(SIZE_MIN, Math.min(SIZE_MAX, prefs.getInt(K_SIZE, 100)));
        return w / 1920f * size / 100f;
    }

    private int px(float designPx) {
        return Math.round(designPx * scale());
    }

    private TextView text(float sizePx, int color, boolean bold) {
        TextView t = new I18n.WText(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(sizePx));
        t.setTextColor(color);
        t.setSingleLine(true);
        // 배경이 옅으면 지도 위에서도 읽히게 글자에 그림자를 줍니다.
        if (textShadow) t.setShadowLayer(Math.max(2, px(3)), 0, Math.max(1, px(1)), mainColor == 0xFF111111 ? 0xCCFFFFFF : 0xE6000000);
        if (theme.font == Theme.FONT_THIN) t.setTypeface(bold && sizePx >= 20 ? theme.face(true) : Typeface.DEFAULT);
        else if (bold || theme.font != Theme.FONT_BOLD) t.setTypeface(theme.face(bold));
        return t;
    }

    private LinearLayout.LayoutParams cellParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = px(12);
        lp.rightMargin = px(12);
        return lp;
    }

    /** 여러 줄 글자. 줄은 정보 3개마다 직접 나누고(VehicleState.lines), 화면보다 길 때만 더 접힙니다. */
    private void wrap(TextView t) {
        t.setSingleLine(false);
        t.setMaxLines(8);
    }

    private View cell(String key, TextView value, String label) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(theme.labelTop ? Gravity.LEFT : Gravity.CENTER_HORIZONTAL);
        TextView l = text(14 * fl(1), labelColor, true);
        l.setText(label);
        fitLabel(l, label);
        // 값과 이름 모두 칸 폭을 꽉 채우고 가운데 정렬: "DPF" 처럼 짧은 이름도 값의 가운데 아래에 옵니다.
        LinearLayout.LayoutParams fill = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        int g = theme.labelTop ? Gravity.LEFT : Gravity.CENTER_HORIZONTAL;
        value.setGravity(g);
        l.setGravity(g);
        l.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (label.length() == 0) l.setVisibility(View.GONE); // 이름 없는 칸 (OBD 버튼)
        if (theme.labelTop) {
            c.addView(l, fill);
            c.addView(value, new LinearLayout.LayoutParams(fill));
        } else {
            c.addView(value, fill);
            c.addView(l, new LinearLayout.LayoutParams(fill));
        }
        if (label.length() > 0) cellLabels.add(l);
        if (theme.digital && !"tpms".equals(key) && !VehicleState.isCtl(key) && !"obdToggle".equals(key)) {
            FuelBar gb = new FuelBar(this);
            gb.setStyle(FuelBar.FLAT, theme.track);
            LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(Math.min(Math.round(cellW * 0.8f), Math.round(px(110 * fz(1)))), Math.max(2, px(3)));
            gp.topMargin = px(6);
            gb.setVisibility(View.GONE);
            c.addView(gb, gp);
            gauges.put(key, gb);
            SparkView sv = new SparkView(this);
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(Math.min(Math.round(cellW * 0.8f), Math.round(px(120 * fz(1)))), px(20 * fz(1)));
            sp.topMargin = px(2);
            sv.setVisibility(View.GONE);
            c.addView(sv, sp);
            sparks.put(key, sv);
        }
        if (theme.cells == Theme.CELL_TILE) { // 타일: 칸마다 둥근 배경
            int alpha = Math.max(0, Math.min(100, prefs.getInt(K_ALPHA, 80)));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(((alpha * 255 / 100) << 24) | theme.cellBg);
            bg.setCornerRadius(px(theme.radius));
            bg.setStroke(Math.max(1, px(theme.strokeW)), theme.stroke);
            c.setBackgroundDrawable(bg);
            c.setPadding(px(14), px(8), px(14), px(8));
            c.setMinimumWidth(Math.min(cellW, px(130 * fz(1))));
            if (tallMode) c.setGravity(Gravity.CENTER);
            return c;
        }
        if (theme.cells == Theme.CELL_RING) { // 링: 고리 안에 값과 이름
            android.widget.FrameLayout f = new android.widget.FrameLayout(this);
            int d = ringSize();
            RingView rv = new RingView(this, Math.max(3, px(8 * fz(1))), theme.track);
            f.addView(rv, new android.widget.FrameLayout.LayoutParams(d, d, Gravity.CENTER_HORIZONTAL));
            f.addView(c, new android.widget.FrameLayout.LayoutParams(d, d, Gravity.CENTER_HORIZONTAL));
            c.setGravity(Gravity.CENTER);
            value.setGravity(Gravity.CENTER);
            l.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(12 * fl(1)));
            l.setMaxWidth(Math.round(d * 0.7f));
            l.setEllipsize(android.text.TextUtils.TruncateAt.END);
            rings.put(key, rv);
            return f;
        }
        return c;
    }

    /** 타이어 공기압·온도는 앞/뒤 두 줄로 보여 줍니다. */
    static boolean twoLine(String key) {
        return "tpms".equals(key) || "tireTemp".equals(key);
    }

    private void twoLines(TextView t) {
        t.setSingleLine(false);
        t.setMaxLines(2);
        t.setLineSpacing(0, 0.95f);
    }

    /** 둘째·셋째 줄 칸: 값(조금 작게) 위, 이름 아래, 둘 다 칸 가운데. */
    private View smallCell(TextView value, String label, int line) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        TextView l = text(12 * fl(line), labelColor, true);
        l.setText(label);
        fitLabel(l, label);
        l.setEllipsize(android.text.TextUtils.TruncateAt.END);
        value.setGravity(Gravity.CENTER_HORIZONTAL);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams fill = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        if (theme.digital) { // 1.4.3: 둥근 칩, 이름표(포인트색) 위·값 아래 (옆으로 붙이면 값이 잘렸음, 형 실차 사진)
            GradientDrawable pill = new GradientDrawable();
            pill.setColor(0x0DFFFFFF);
            pill.setStroke(Math.max(1, px(1)), 0x17FFFFFF);
            pill.setCornerRadius(px(12));
            c.setBackgroundDrawable(pill);
            c.setPadding(px(6), px(4), px(6), px(5));
            l.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(11 * fl(line)));
            value.setTypeface(Typeface.DEFAULT);
            fitLabel(l, label);
            if (tallMode) c.setGravity(Gravity.CENTER_VERTICAL);
            c.addView(l, fill);
            c.addView(value, new LinearLayout.LayoutParams(fill));
            if (label.length() > 0) chipLabels.add(l);
            else l.setVisibility(View.GONE);
            return c;
        }
        c.addView(value, fill);
        c.addView(l, new LinearLayout.LayoutParams(fill));
        c.setPadding(0, px(4), 0, 0);
        if (label.length() > 0) cellLabels.add(l);
        else l.setVisibility(View.GONE);
        return c;
    }

    /** 위젯 폭(px). 0 이면 내용만큼(예전 방식). 설정의 "위젯 폭"(화면 폭의 %)에서 정합니다. */
    int widgetWidth() {
        int pct = prefs.getInt(K_WIDTH_PCT, WIDTH_DEFAULT);
        if (pct <= 0) return 0;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        return Math.round(Math.max(dm.widthPixels, dm.heightPixels) * Math.min(60, pct) / 100f);
    }

    /** 위젯이 넘지 않을 폭(px) = 미디어 칸 폭. 폭이 "자동"이면 기본 미디어 칸 폭을 씁니다. */
    int mediaWidth() {
        int ww = widgetWidth();
        if (ww > 0) return ww;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        return Math.round(Math.max(dm.widthPixels, dm.heightPixels) * WIDTH_DEFAULT / 100f);
    }

    /** 칸이 커지면 이름표도 커지므로 칸 폭을 넘지 않게 줄입니다. */
    private void fitLabel(TextView l, String label) {
        if (!tallMode || label.length() == 0) return;
        float inner = cellW - px(26), w = l.getPaint().measureText(I18n.tw(label));
        if (w > inner && inner > 0) l.setTextSize(TypedValue.COMPLEX_UNIT_PX, l.getTextSize() * inner / w);
    }

    /** 버튼·타이어 그림 글자 크기: 높이를 늘려 커져도 칸 폭 안에 둡니다. */
    private float ctlPx(float size, int line) {
        float p = px(size * fz(line));
        return !tallMode || p <= px(size * fs(line)) ? p : Math.min(p, Math.max(px(size * fs(line)), (cellW - px(28)) / 7.6f));
    }

    private int ringSize() {
        int d = px(120 * fz(1));
        return tallMode ? Math.min(d, cellW) : d;
    }

    // ------------------------------------------------------------ 위젯 높이 (1.4.9)
    // 폭은 미디어 칸에 묶어 두고 아래로만 늘립니다. 늘어난 만큼 글자를 키우고, 한 줄 칸 수를 줄이는 편이
    // 글자가 더 커지면 줄을 나눕니다. 남는 높이는 줄 사이에 고르게 나눕니다.

    /** 높이를 정한 상태로 만든 창인지, 칸 글자 배율, 한 줄 칸 수. */
    private boolean tallMode;
    private float zBig = 1f, zSmall = 1f;
    private int perLine = VehicleState.PER_LINE;
    private String tuneSig;
    private int tuneNatural;
    private boolean tuning, touching;
    private View grip;
    private static final float TALL_MIN = 0.7f, TALL_MAX = 3f, LABEL_MAX = 1.6f;

    /** 정한 창 높이(px). 0 이면 내용만큼. 창 위쪽 자리에서 화면 아래 끝까지를 넘지 않습니다. */
    private int targetHeight() {
        int pct = prefs.getInt(K_HEIGHT_PCT, 0);
        if (pct <= 0) return 0;
        int sh = getResources().getDisplayMetrics().heightPixels;
        int y = winParams == null ? 0 : Math.max(0, winParams.y);
        return Math.min(Math.round(sh * Math.min(100, pct) / 100f), sh - y);
    }

    private int cellWidth(int per) {
        int ww = widgetWidth();
        int tileGap = theme.cells == Theme.CELL_TILE ? px(8) : theme.cells == Theme.CELL_RING ? px(12) : 0;
        int max = (mediaWidth() - boxPadH) / per - tileGap;
        return ww > 0 || tallMode ? max : Math.min(max, px(170 * fs(1)));
    }

    private int boxPadH;

    private int naturalHeight() {
        root.measure(View.MeasureSpec.makeMeasureSpec(mediaWidth(), View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        return root.getMeasuredHeight();
    }

    /** 줄 하나의 재료: 항목 키, 배율 1일 때 값의 폭(px)과 줄 수. */
    private static final class Row {
        List<String> keys;
        float design;
        int line;
        float[] width;
        int[] rows;
    }

    private List<Row> measureRows(VehicleState s, int full, List<List<String>> lines) {
        List<Row> out = new java.util.ArrayList<Row>();
        for (int i = 0; i < lines.size(); i++) {
            Row r = new Row();
            r.keys = lines.get(i);
            r.line = Math.min(3, i + 1);
            r.design = px((i == 0 ? theme.cells == Theme.CELL_RING ? 26 : 30 : 21) * fs(r.line));
            r.width = new float[r.keys.size()];
            r.rows = new int[r.keys.size()];
            for (int k = 0; k < r.keys.size(); k++) {
                TextView tv = (i == 0 ? bigValues : smallValues).get(r.keys.get(k));
                android.graphics.Paint p = new android.graphics.Paint(tv.getPaint());
                p.setTextSize(r.design);
                String v = s.big(r.keys.get(k), full);
                String[] part = I18n.tw(v == null ? "" : v).split("\n");
                r.width[k] = 1;
                r.rows[k] = part.length;
                for (String x : part) r.width[k] = Math.max(r.width[k], p.measureText(x));
            }
            out.add(r);
        }
        return out;
    }

    /** 한 줄에 per 칸일 때 값이 칸 안에서 커질 수 있는 배율. 원래도 칸에 겨우 드는 긴 값은 따로 줄어들므로 빼고 봅니다. */
    private float widthCap(List<Row> rows, int per, boolean big) {
        if (big && theme.cells == Theme.CELL_RING) return cellWidth(per) / (float) px(120 * fs(1));
        float inner = cellWidth(per) - px(theme.digital ? 26 : 10), cap = TALL_MAX;
        for (Row r : rows) {
            if ((r.line == 1) != big) continue;
            for (int k = 0; k < r.width.length; k++) {
                float c = inner / r.width[k];
                String key = r.keys.get(k);
                if (c >= 1.1f && !"tpms".equals(key) && !"obdToggle".equals(key) && !VehicleState.isCtl(key)) cap = Math.min(cap, c);
            }
        }
        return cap;
    }

    /** 칸 수 per, 큰 줄 배율 zb, 작은 줄 배율 zs 일 때 줄들의 높이 어림값. */
    private float rowsHeight(List<Row> rows, int per, float zb, float zs) {
        float inner = cellWidth(per) - px(theme.digital ? 26 : 10), sum = 0;
        for (Row r : rows) {
            boolean big = r.line == 1;
            float z = big ? zb : zs, rowMax = 0;
            float label = px((big ? 14 : 12) * fs(r.line)) * Math.min(LABEL_MAX, z) * 1.18f;
            float pad = px(big ? (theme.digital ? 14 : theme.cells == Theme.CELL_TILE ? 22 : 6) : theme.digital ? 13 : 4);
            for (int k = 0; k < r.keys.size(); k++) {
                String key = r.keys.get(k);
                float h = Math.min(r.design * z, r.design * inner / r.width[k]) * 1.18f * r.rows[k];
                boolean btn = "obdToggle".equals(key) || VehicleState.isCtl(key);
                if (btn || "tpms".equals(key)) {
                    float t = Math.min(px((big ? 22 : 18) * fs(r.line)) * z, inner / 7.6f);
                    h = btn ? t * 1.18f + px(20) : t * 4.3f;
                }
                h = big && theme.cells == Theme.CELL_RING ? px(120 * fs(1)) * z : h + label + pad;
                rowMax = Math.max(rowMax, h);
                if (k % per == per - 1 || k == r.keys.size() - 1) {
                    sum += rowMax;
                    rowMax = 0;
                }
            }
        }
        return sum;
    }

    /** 보이는 항목·높이가 바뀌었을 때만: 높이에 맞는 칸 수와 글자 배율을 골라 창을 다시 만듭니다. */
    private void tune(VehicleState s, int full, List<List<String>> lines, String sig, int target) {
        tuneSig = sig;
        tuning = true;
        View old = root;
        try {
            List<Row> rows = measureRows(s, full, lines);
            float over = naturalHeight() - rowsHeight(rows, perLine, zBig, zSmall);
            int per = VehicleState.PER_LINE;
            float z = TALL_MIN, best = -1, capB = TALL_MAX, capS = TALL_MAX;
            for (int c = VehicleState.PER_LINE; c >= 2; c--) {
                float cb = widthCap(rows, c, true), cs = widthCap(rows, c, false), fit = 0, score = 0;
                for (float t = TALL_MIN; t <= TALL_MAX + 0.01f; t += 0.05f) {
                    if (over + rowsHeight(rows, c, Math.min(t, cb), Math.min(t, cs)) > target) break;
                    fit = t;
                }
                if (fit == 0) continue;
                for (Row r : rows) {
                    int n = r.keys.size();
                    float rz = Math.min(fit, r.line == 1 ? cb : cs);
                    score += n * rz * (n > c && n % c != 0 ? 0.75f : 1f); // 3+1 처럼 빈칸이 남는 배치는 되도록 피함
                }
                if (score > best * 1.03f) {
                    best = score;
                    per = c;
                    z = fit;
                    capB = cb;
                    capS = cs;
                }
            }
            perLine = per;
            z = Math.min(z, Math.max(capB, capS));
            for (int k = 0; k < 4; k++) { // 어림값이 조금 넘치면 줄여서 다시
                zBig = Math.min(z, capB);
                zSmall = Math.min(z, capS);
                buildViews();
                render();
                tuneNatural = naturalHeight();
                if (tuneNatural <= target || z <= TALL_MIN) break;
                z = Math.max(TALL_MIN, z * Math.min(0.96f, (target - over) / Math.max(1f, tuneNatural - over)));
            }
            winParams.height = windowHeight(target);
            wm.addView(root, winParams);
            attachDrag(root);
            keepOnScreen(root);
            wm.removeView(old);
        } catch (Throwable t) {
            root = old; // 새 창을 못 띄우면 다음 새로고침까지 지금 창을 그대로 둡니다
        } finally {
            tuning = false;
        }
    }

    private int windowHeight(int target) {
        return Math.min(getResources().getDisplayMetrics().heightPixels, Math.max(target, tuneNatural));
    }

    /** 칸 안에 들어가게 글자를 줄입니다. */
    private void fitCell(TextView tv, String v, float designSize) {
        float base = px(designSize), inner = cellW - px(theme != null && theme.digital ? 26 : 10); // 1.4.3: 칩 여백만큼 더 좁게
        android.graphics.Paint p = new android.graphics.Paint(tv.getPaint());
        p.setTextSize(base);
        float w = 0;
        for (String line : I18n.tw(v).split("\n")) w = Math.max(w, p.measureText(line)); // 두 줄 값은 긴 줄 기준
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, w > inner && inner > 0 ? base * inner / w : base);
    }

    /** 줄 하나를 칸 3개씩 가로줄로 놓습니다 (바뀔 때만). */
    private String layoutCells(LinearLayout box, List<String> keys, java.util.Map<String, View> cells, String old) {
        String flow = keys.toString();
        if (flow.equals(old)) return old;
        for (View cv : cells.values()) {
            if (cv.getParent() != null) ((android.view.ViewGroup) cv.getParent()).removeView(cv);
        }
        box.removeAllViews();
        LinearLayout r = null;
        for (int k = 0; k < keys.size(); k++) {
            if (k % perLine == 0) {
                r = new LinearLayout(this);
                r.setOrientation(LinearLayout.HORIZONTAL);
                r.setGravity(tallMode ? Gravity.CENTER : Gravity.CENTER_HORIZONTAL);
                box.addView(r, rowParams());
            }
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(theme.digital ? cellW - px(6) : cellW,
                    tallMode && theme.digital ? LinearLayout.LayoutParams.MATCH_PARENT : LinearLayout.LayoutParams.WRAP_CONTENT);
            if (theme.digital) { // 칩 사이 틈
                cp.leftMargin = px(3);
                cp.rightMargin = px(3);
                cp.bottomMargin = px(4);
            }
            r.addView(cells.get(keys.get(k)), cp);
        }
        return flow;
    }

    /** 줄 하나: 높이를 정한 창이면 남는 높이를 줄마다 고르게 나눠 갖습니다. */
    private LinearLayout.LayoutParams rowParams() {
        return tallMode ? new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                : new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    /** 줄 묶음이 줄 수만큼 높이를 나눠 갖게 합니다. */
    private void weigh(LinearLayout box, int count, int per) {
        if (!tallMode) return;
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) box.getLayoutParams();
        float w = (count + per - 1) / per;
        if (lp.weight == w) return;
        lp.weight = w;
        box.setLayoutParams(lp);
    }

    private void buildViews() {
        VehicleState.setExtras(prefs.getStringSet(SettingsActivity.K_SEENX, null)); // 1.2.6
        I18n.load(prefs);
        cellLabels.clear();
        rings.clear();
        gauges.clear();
        sparks.clear();
        chipLabels.clear();
        glowLine = null;
        glowColor = 0;
        theme = Theme.get(prefs.getInt(K_THEME, 0));
        // 글자색·배경색을 직접 고르면 테마 색보다 먼저 씁니다 (테마를 고르면 설정에서 두 값을 지워 테마 색으로 돌아갑니다).
        boolean userText = prefs.contains(K_TEXT_COLOR) || theme.value == 0;
        boolean userBg = prefs.contains(K_BG_COLOR) || (theme.bg < 0 && !theme.noBox);
        if (userText) {
            theme.value = 0;
            theme.label = 0;
            theme.sub = 0;
        }
        if (userBg) {
            int rgb = BG_COLORS[Math.max(0, Math.min(BG_COLORS.length - 1, prefs.getInt(K_BG_COLOR, 0)))];
            theme.bg = rgb;
            theme.bg2 = -1;
            theme.cellBg = rgb;
        }
        int alpha = Math.max(0, Math.min(100, prefs.getInt(K_ALPHA, 80)));
        mainColor = theme.value != 0 ? theme.value : TEXT_COLORS[Math.max(0, Math.min(TEXT_COLORS.length - 1, prefs.getInt(K_TEXT_COLOR, 0)))];
        // 1.3.9: small values and labels follow the main text colour (형: "정보는 흰색인데 작은 글씨는 회색").
        //   Theme sub/label greys are no longer used; small values are the same colour, labels slightly dimmer.
        subColor = mainColor;
        labelColor = (mainColor & 0x00FFFFFF) | 0xD9000000;
        smallColor = prefs.getBoolean(K_SMALL_WHITE, false) ? 0xFFFFFFFF : mainColor;
        textShadow = alpha < 50 || theme.noBox;
        int bgRgb = theme.bg >= 0 ? theme.bg : BG_COLORS[Math.max(0, Math.min(BG_COLORS.length - 1, prefs.getInt(K_BG_COLOR, 0)))];
        FitBox box = new FitBox(this);
        box.maxWidth = mediaWidth();
        box.setOrientation(LinearLayout.VERTICAL);
        int a8 = (alpha * 255 / 100) << 24;
        if (theme.noBox) {
            box.setPadding(px(4), px(4), px(4), px(4));
        } else {
            box.setPadding(px(theme.oneRow ? 30 : 20), px(12), px(theme.oneRow ? 30 : 20), px(12));
            GradientDrawable bg = theme.bg2 >= 0
                    ? new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{a8 | bgRgb, a8 | theme.bg2})
                    : new GradientDrawable();
            if (theme.bg2 < 0) bg.setColor(a8 | bgRgb);
            bg.setCornerRadius(px(Math.min(theme.radius, tallMode ? 32 : 200)));
            // 완전 투명이면 테두리도 없앱니다.
            if (alpha > 0 && theme.stroke != 0) bg.setStroke(Math.max(1, px(theme.strokeW)), theme.stroke);
            box.setBackgroundDrawable(bg);
        }
        // 칸 폭: 위젯 폭을 정했으면 (폭 - 좌우 여백) / 3, 아니면 고정 칸 폭. 모든 줄이 같은 칸 폭을 씁니다.
        int ww = widgetWidth();
        int padH = boxPadH = box.getPaddingLeft() + box.getPaddingRight();
        cellW = cellWidth(perLine);
        if (ww > 0 || tallMode) box.setMinimumWidth(mediaWidth());
        if (theme.digital && alpha > 0) { // 1.4.0: 위쪽 빛 줄 (드라이브 모드 색)
            glowLine = new View(this);
            // 1.4.1: 음수 여백이 위젯 폭을 화면 전체로 늘려 칸이 다 겹쳤습니다 (형 실차 사진). 여백 안에서만 그립니다.
            LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(ww > 0 || tallMode ? mediaWidth() - padH
                    : LinearLayout.LayoutParams.MATCH_PARENT, Math.max(2, px(2)));
            gl.bottomMargin = px(4);
            box.addView(glowLine, gl);
        }
        // 오른쪽 위 "▾ 숨기기": 아래 화면을 잠시 만져야 할 때 큰 창을 내리고, 그 자리의 "▴ 위젯" 한 번으로 돌아옵니다.
        LinearLayout hideRow = new LinearLayout(this);
        hideRow.setOrientation(LinearLayout.HORIZONTAL);
        hideRow.setGravity(Gravity.RIGHT);
        TextView hideBtn = text(13 * fs(1), labelColor, true);
        hideBtn.setText("▾ 숨기기");
        hideBtn.setPadding(px(12), px(2), px(4), px(6));
        hideBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                widgetHidden = true;
                removeWindow();
                step();
            }
        });
        hideRow.addView(hideBtn);
        box.addView(hideRow, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        if (theme.header) { // 순정: 위쪽 제목 탭과 파란 밑줄
            LinearLayout hd = new LinearLayout(this);
            hd.setOrientation(LinearLayout.VERTICAL);
            TextView ht = text(15 * fs(1), 0xFFFFFFFF, false);
            ht.setText("주행정보");
            hd.addView(ht);
            View ul = new FuelBar(this);
            ((FuelBar) ul).setStyle(FuelBar.FLAT, theme.accent);
            hd.addView(ul, new LinearLayout.LayoutParams(px(64 * fs(1)), Math.max(2, px(3))));
            box.addView(hd);
            View sep = new FuelBar(this);
            ((FuelBar) sep).setStyle(FuelBar.FLAT, theme.stroke);
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1);
            sp.bottomMargin = px(8);
            box.addView(sep, sp);
        }

        compactLine = text(22 * fs(1), mainColor, true);
        // 화면보다 길면 자르지 않고 두 줄로 접습니다.
        compactLine.setSingleLine(false);
        compactLine.setMaxLines(4);
        compactLine.setMaxWidth(mediaWidth() - padH);
        box.addView(compactLine);

        fullBox = new LinearLayout(this);
        fullBox.setOrientation(LinearLayout.VERTICAL);
        bigValues.clear();
        bigCells.clear();
        bigFlow = null;
        for (String[] it : VehicleState.VALUES) {
            TextView v = text((theme.cells == Theme.CELL_RING ? 26 : 30) * fz(1), mainColor, true);
            if (twoLine(it[0])) twoLines(v);
            bigValues.put(it[0], v);
            bigCells.put(it[0], cell(it[0], v, it[2]));
        }
        bigBox = new LinearLayout(this);
        bigBox.setOrientation(LinearLayout.VERTICAL);
        fullBox.addView(bigBox);
        // 연료 게이지 막대
        fuelBar = new FuelBar(this);
        fuelBar.setStyle(theme.bar, theme.track);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(theme.bar == FuelBar.FLAT ? 5 : 10));
        bp.topMargin = px(8);
        fullBox.addView(fuelBar, bp);
        // 둘째·셋째 줄 글자(작게 보기와 미리보기 판단용, 화면에는 칸으로 놓음)
        detail = text(18 * fs(2), subColor, true);
        extra = text(18 * fs(3), subColor, true);
        smallValues.clear();
        smallValues3.clear();
        smallValues4.clear();
        smallValues5.clear();
        smallCells4.clear();
        smallCells5.clear();
        flow4 = null;
        flow5 = null;
        smallCells2.clear();
        smallCells3.clear();
        flow2 = null;
        flow3 = null;
        for (String[] it : VehicleState.VALUES) {
            TextView v2 = text(21 * fz(2), smallColor, true);
            if (twoLine(it[0])) twoLines(v2);
            smallValues.put(it[0], v2);
            smallCells2.put(it[0], smallCell(v2, it[2], 2));
            TextView v3 = text(21 * fz(3), smallColor, true);
            if (twoLine(it[0])) twoLines(v3);
            smallValues3.put(it[0], v3);
            smallCells3.put(it[0], smallCell(v3, it[2], 3));
            TextView v4 = text(21 * fz(3), smallColor, true);
            if (twoLine(it[0])) twoLines(v4);
            smallValues4.put(it[0], v4);
            smallCells4.put(it[0], smallCell(v4, it[2], 3));
            TextView v5 = text(21 * fz(3), smallColor, true);
            if (twoLine(it[0])) twoLines(v5);
            smallValues5.put(it[0], v5);
            smallCells5.put(it[0], smallCell(v5, it[2], 3));
        }
        line2Box = new LinearLayout(this);
        line2Box.setOrientation(LinearLayout.VERTICAL);
        line2Box.setPadding(0, px(4), 0, 0);
        fullBox.addView(line2Box);
        line3Box = new LinearLayout(this);
        line3Box.setOrientation(LinearLayout.VERTICAL);
        line3Box.setPadding(0, px(4), 0, 0);
        fullBox.addView(line3Box);
        line4Box = new LinearLayout(this);
        line4Box.setOrientation(LinearLayout.VERTICAL);
        line4Box.setPadding(0, px(4), 0, 0);
        fullBox.addView(line4Box);
        line5Box = new LinearLayout(this);
        line5Box.setOrientation(LinearLayout.VERTICAL);
        line5Box.setPadding(0, px(4), 0, 0);
        fullBox.addView(line5Box);
        warn = text(18 * fs(4), theme.warnPill ? 0xFFFEF3C7 : 0xFFF59E0B, true);
        wrap(warn);
        warn.setMaxWidth(mediaWidth() - padH);
        warn.setGravity(Gravity.CENTER_HORIZONTAL);
        if (theme.warnPill) { // 타일: 경고는 주황 바탕
            GradientDrawable wb = new GradientDrawable();
            wb.setColor(0xE678350F);
            wb.setStroke(Math.max(1, px(2)), 0xFFF59E0B);
            wb.setCornerRadius(px(theme.radius));
            warn.setBackgroundDrawable(wb);
            warn.setPadding(px(14), px(6), px(14), px(6));
            LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            wp.topMargin = px(6);
            fullBox.addView(warn, wp);
        } else {
            fullBox.addView(warn);
        }
        // 페이지 넘김 줄: ◀ 1 / 3 ▶ (설정에서 페이지를 2장 이상 만들었을 때만 보입니다)
        pager = new LinearLayout(this);
        pager.setOrientation(LinearLayout.HORIZONTAL);
        pager.setGravity(Gravity.CENTER);
        pager.setPadding(0, px(6), 0, 0);
        TextView prev = pageButton("◀", -1);
        pageLabel = text(16 * fs(3), labelColor, true);
        pageLabel.setPadding(px(14), 0, px(14), 0);
        TextView next = pageButton("▶", 1);
        pager.addView(prev);
        pager.addView(pageLabel);
        pager.addView(next);
        fullBox.addView(pager);
        box.addView(fullBox, rowParams());

        status = text(15, labelColor, false);
        status.setGravity(Gravity.CENTER_HORIZONTAL);
        box.addView(status);

        // 아래 끝 손잡이: 여기를 잡고 내리면 위젯이 아래로 길어집니다 (잡는 자리는 GRIP_ZONE, attachDrag).
        grip = new View(this);
        GradientDrawable gg = new GradientDrawable();
        gg.setColor((mainColor & 0x00FFFFFF) | 0x59000000);
        gg.setCornerRadius(px(3));
        grip.setBackgroundDrawable(gg);
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(px(64), Math.max(3, px(4)));
        gp.topMargin = px(10);
        // 폭이 정해진 것을 창에 바로 넣으면 폭 "자동"일 때 창이 그 폭으로 줄어들어, 창 폭을 채우는 줄에 담습니다.
        LinearLayout gripRow = new LinearLayout(this);
        gripRow.setGravity(Gravity.CENTER_HORIZONTAL);
        gripRow.addView(grip, gp);
        box.addView(gripRow, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // 누르면 작게/크게, 길게 누르면 설정 화면
        box.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (acControls() && climateCellAt(touchRawX, touchRawY)) { // 1.5.1: 공조 칸을 누르면 조작 화면
                    openClimateControl();
                    return;
                }
                prefs.edit().putBoolean(K_COMPACT, !prefs.getBoolean(K_COMPACT, false)).commit();
                render();
            }
        });
        // 길게 누르면 설정 화면을 엽니다 (위치는 설정에서 바꿉니다).
        box.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                Intent i = new Intent(OverlayService.this, SettingsActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                return true;
            }
        });
        root = box;
    }

    private WindowManager.LayoutParams params() {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        int corner = prefs.getInt(K_CORNER, 1);
        int g;
        switch (corner) {
            case 0: g = Gravity.TOP | Gravity.LEFT; break;
            case 2: g = Gravity.BOTTOM | Gravity.LEFT; break;
            case 3: g = Gravity.BOTTOM | Gravity.RIGHT; break;
            default: g = Gravity.TOP | Gravity.RIGHT; break;
        }
        lp.gravity = g;
        lp.x = px(24);
        lp.y = px(24);
        int x = prefs.getInt(K_POS_X, -1), y = prefs.getInt(K_POS_Y, -1);
        if (x >= 0 && y >= 0) {
            lp.gravity = Gravity.TOP | Gravity.LEFT;
            lp.x = x;
            lp.y = y;
        }
        lp.setTitle("PalisadeAaWidget");
        return lp;
    }

    private WindowManager.LayoutParams winParams;
    private final java.util.Set<String> lastWarnings = new java.util.HashSet<String>();
    private View alertView;
    private final Runnable hideAlert = new Runnable() {
        public void run() {
            if (alertView != null) {
                try {
                    wm.removeView(alertView);
                } catch (Throwable ignored) {
                }
                alertView = null;
            }
        }
    };

    /** 화면 한가운데: 큰 ⚠ 와 경고 이름. 배경은 투명, 눌리지 않는 창 (아래 화면 조작을 막지 않음). */
    private void showAlert(List<String> warnings) {
        h.removeCallbacks(hideAlert);
        hideAlert.run();
        try {
            // 크기는 창 크기 설정과 관계없이 화면 기준입니다 (1920 폭 기준 px).
            DisplayMetrics dm = getResources().getDisplayMetrics();
            float k = Math.max(dm.widthPixels, dm.heightPixels) / 1920f;
            LinearLayout v = new LinearLayout(this);
            v.setOrientation(LinearLayout.VERTICAL);
            v.setGravity(Gravity.CENTER_HORIZONTAL);
            // 검은 배경 위에 노란 ⚠ 와 흰 글씨: 지도 위에서도 잘 보이게 합니다.
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xE6000000);
            bg.setCornerRadius(Math.round(36 * k));
            bg.setStroke(Math.max(2, Math.round(4 * k)), 0xFFF59E0B);
            v.setBackgroundDrawable(bg);
            v.setPadding(Math.round(70 * k), Math.round(20 * k), Math.round(70 * k), Math.round(36 * k));
            // ⚠ 글자 대신 직접 그린 아이콘 (큰 글자는 4.4에서 안 그려짐). 경고가 여럿이면 화면에 들어가게 줄입니다.
            WarnIcon icon = new WarnIcon(this, Math.round(Math.max(220, 380 - 70 * (warnings.size() - 1)) * k));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            ilp.gravity = Gravity.CENTER_HORIZONTAL;
            ilp.topMargin = Math.round(20 * k);
            ilp.bottomMargin = Math.round(16 * k);
            icon.setLayoutParams(ilp);
            v.addView(icon);
            for (String x : warnings) {
                TextView t = new I18n.WText(this);
                t.setText(x);
                t.setTextColor(Color.WHITE);
                t.setTypeface(Typeface.DEFAULT_BOLD);
                t.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.round(72 * k));
                t.setGravity(Gravity.CENTER);
                v.addView(t);
            }
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            placePopup(lp, "alert");
            lp.setTitle("PalisadeAaWidgetAlert");
            wm.addView(v, lp);
            alertView = v;
            int asec = prefs.getInt(K_ALERT_SEC, ALERT_SEC_DEFAULT);
            if (asec > 0) h.postDelayed(hideAlert, asec * 1000L);
        } catch (Throwable ignored) {
            alertView = null;
        }
    }
    private int mainColor = 0xFFFFFFFF, subColor = 0xCCFFFFFF, labelColor = 0x99FFFFFF, smallColor = 0xFFFFFFFF;

    /** 1.4.0 디지털 테마: 빛 줄·게이지·그래프·모드 이름·칩 이름표를 지금 포인트색으로 칠합니다. */
    private void digitalPaint(VehicleState s, List<String> shown, float fr, int acc) {
        if (glowLine != null && glowColor != acc) {
            glowColor = acc;
            int a = acc & 0x00FFFFFF;
            glowLine.setBackgroundDrawable(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{a, 0xFF000000 | a, 0xFF000000 | a, a}));
        }
        for (TextView l : chipLabels) l.setTextColor(acc);
        long now = System.currentTimeMillis();
        for (String k : shown) {
            TextView tv = bigValues.get(k);
            String v = tv == null ? null : String.valueOf(tv.getText());
            if ("driveMode".equals(k) && tv != null) tv.setTextColor(acc);
            FuelBar gb = gauges.get(k);
            SparkView sv = sparks.get(k);
            if (gb == null || sv == null) continue;
            float f = Theme.ringFraction(k, v, fr);
            if (f >= 0) {
                gb.setVisibility(View.VISIBLE);
                gb.set(f, acc);
                sv.setVisibility(View.GONE);
                continue;
            }
            gb.setVisibility(View.GONE);
            Float num = null;
            try {
                String n = v == null ? "" : v.replaceAll("[^0-9.\\-]", "");
                if (n.length() > 0 && !"driveMode".equals(k)) num = Float.parseFloat(n);
            } catch (Throwable ignored) {
            }
            if (num == null) {
                sv.setVisibility(View.GONE);
                continue;
            }
            java.util.List<Float> h = sparkHist.get(k);
            if (h == null) sparkHist.put(k, h = new java.util.ArrayList<Float>());
            Long at = sparkAt.get(k);
            if (at == null || now - at >= 5000L) {
                sparkAt.put(k, now);
                h.add(num);
                while (h.size() > 30) h.remove(0);
            }
            sv.setVisibility(h.size() >= 2 ? View.VISIBLE : View.GONE);
            sv.set(h, acc);
        }
    }
    private boolean textShadow;
    private Theme theme = Theme.get(0);
    private final java.util.Map<String, RingView> rings = new java.util.HashMap<String, RingView>();
    /** 1.4.0 디지털 테마: 칸 아래 가는 게이지·추이 그래프, 위쪽 빛 줄, 알약 칩 이름표. */
    private final java.util.Map<String, FuelBar> gauges = new java.util.HashMap<String, FuelBar>();
    private final java.util.Map<String, SparkView> sparks = new java.util.HashMap<String, SparkView>();
    private static final java.util.Map<String, java.util.List<Float>> sparkHist = new java.util.HashMap<String, java.util.List<Float>>();
    private static final java.util.Map<String, Long> sparkAt = new java.util.HashMap<String, Long>();
    private final java.util.List<TextView> chipLabels = new java.util.ArrayList<TextView>();
    private View glowLine;
    private int glowColor;

    /**
     * 끌어서 옮기기. 손가락이 조금(12px) 이상 움직이면 끌기로 보고 누르기·길게 누르기를 취소합니다.
     * 놓으면 위치를 저장합니다. 조금만 움직였으면 평소처럼 누르기/길게 누르기로 동작합니다.
     */
    private void attachDrag(final View v) {
        attachDrag(v, null);
    }

    /** mini 가 null 이면 큰 창, 아니면 작은 창을 옮깁니다. */
    private void attachDrag(final View v, final Mini mini) {
        v.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            int startX, startY, startH;
            boolean dragging, resizing;

            public boolean onTouch(View view, android.view.MotionEvent e) {
                WindowManager.LayoutParams wp = mini == null ? winParams : mini.lp;
                View win = mini == null ? root : mini.view;
                if (wp == null || win == null) return false;
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN: {
                        downX = e.getRawX();
                        downY = e.getRawY();
                        if (mini == null) {
                            touchRawX = downX;
                            touchRawY = downY;
                        }
                        // 지금 창의 왼쪽 위 화면 좌표에서 시작합니다.
                        int[] loc = new int[2];
                        view.getLocationOnScreen(loc);
                        startX = loc[0];
                        startY = loc[1];
                        startH = view.getHeight();
                        dragging = false;
                        // 큰 창의 아래 끝을 잡으면 옮기기가 아니라 높이 늘리기입니다 (작게 보기에서는 옮기기만).
                        resizing = mini == null && !prefs.getBoolean(K_COMPACT, false) && e.getY() > startH - GRIP_ZONE;
                        if (mini == null) touching = true;
                        return false;
                    }
                    case android.view.MotionEvent.ACTION_MOVE: {
                        float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                        if (!dragging && (Math.abs(dx) > 12 || Math.abs(dy) > 12)) {
                            dragging = true;
                            view.cancelLongPress();
                            view.setPressed(false);
                        }
                        if (!dragging) return false;
                        DisplayMetrics dm = getResources().getDisplayMetrics();
                        wp.gravity = Gravity.TOP | Gravity.LEFT;
                        if (resizing) { // 위쪽과 폭은 그대로, 아래 끝만 손가락을 따라감
                            wp.x = startX;
                            wp.y = startY;
                            wp.height = Math.max(dm.heightPixels * HEIGHT_MIN / 100, Math.min(dm.heightPixels - startY, Math.round(startH + dy)));
                        } else {
                            boolean stretched = mini == null && tallMode && wp.height > 0;
                            int room = stretched ? Math.min(startH, dm.heightPixels * 2 / 5) : view.getHeight();
                            wp.x = Math.max(0, Math.min(dm.widthPixels - view.getWidth(), Math.round(startX + dx)));
                            wp.y = Math.max(0, Math.min(dm.heightPixels - room, Math.round(startY + dy)));
                            // 길게 늘린 창을 아래로 옮기면 화면 아래 끝에 맞춰 짧아집니다.
                            if (stretched) wp.height = Math.min(startH, dm.heightPixels - wp.y);
                        }
                        try {
                            wm.updateViewLayout(win, wp);
                        } catch (Throwable ignored) {
                        }
                        return true;
                    }
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        if (mini == null) touching = false;
                        if (dragging) {
                            dragging = false;
                            if (resizing) {
                                int sh = getResources().getDisplayMetrics().heightPixels;
                                // 화면 아래 끝까지 내렸으면 100%: 위치를 옮겨도 늘 끝까지 채웁니다.
                                int pct = wp.y + wp.height >= sh - 8 ? 100 : Math.round(wp.height * 100f / sh);
                                prefs.edit().putInt(K_POS_X, wp.x).putInt(K_POS_Y, wp.y).putInt(K_HEIGHT_PCT, pct).commit();
                                boolean first = !tallMode;
                                tallMode = true;
                                tuneSig = null;
                                if (first) { // 내용만큼이던 창은 줄 배치부터 다시 만듭니다
                                    removeWindow();
                                    step();
                                } else {
                                    render();
                                }
                                return true;
                            }
                            if (mini == null) prefs.edit().putInt(K_POS_X, wp.x).putInt(K_POS_Y, wp.y).commit();
                            else prefs.edit().putInt(mini.pre + "x", wp.x).putInt(mini.pre + "y", wp.y).commit();
                            return true;
                        }
                        return false;
                }
                return false;
            }
        });
    }

    /** 창이 넓어져 화면 오른쪽/아래로 나가면 안쪽으로 당깁니다. */
    private void keepOnScreen(final View v) {
        v.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            public void onLayoutChange(View view, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if (winParams == null || !shown || root != view) return;
                if ((winParams.gravity & Gravity.LEFT) != Gravity.LEFT || (winParams.gravity & Gravity.TOP) != Gravity.TOP) return;
                DisplayMetrics dm = getResources().getDisplayMetrics();
                int x = Math.max(0, Math.min(winParams.x, dm.widthPixels - (r - l)));
                int y = Math.max(0, Math.min(winParams.y, dm.heightPixels - (b - t)));
                if (x == winParams.x && y == winParams.y) return;
                winParams.x = x;
                winParams.y = y;
                try {
                    wm.updateViewLayout(root, winParams);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private void addWindow() {
        if (shown) return;
        if (Theme.get(prefs.getInt(K_THEME, 0)).fullScreen) {
            if (clusterHidden) addRestoreButton("▴ 계기판", null);
            else addCluster();
            return;
        }
        if (widgetHidden) { // 큰 창을 잠시 내린 동안: 그 자리에 작은 "▴ 위젯" 단추만
            WindowManager.LayoutParams lp = params();
            lp.setTitle("PalisadeAaWidgetRestore");
            addRestoreButton("▴ 위젯", lp);
            return;
        }
        try {
            winParams = params();
            tallMode = prefs.getInt(K_HEIGHT_PCT, 0) > 0;
            zBig = zSmall = 1f;
            perLine = VehicleState.PER_LINE;
            tuneSig = null;
            buildViews();
            wm.addView(root, winParams);
            attachDrag(root);
            keepOnScreen(root);
            shown = true;
        } catch (Throwable t) {
            shown = false;
            root = null;
        }
    }

    // ------------------------------------------------------------ 디지털 계기판 테마 (1.0.2)
    private ClusterView cluster;
    private ClusterView clusterRight; // 가운데 지도 테마의 오른쪽 장
    private float clusterTouchX, clusterTouchY;
    /** "지도 보기" 로 계기판을 내린 상태. 작은 "계기판" 단추 하나만 떠 있고, 누르면 바로 돌아옵니다. */
    private boolean clusterHidden;
    /** 큰 위젯을 "▾ 숨기기" 로 잠시 내린 상태 (1.0.2). 위젯 자리에 "▴ 위젯" 단추만 남고, 누르면 바로 돌아옵니다. */
    private boolean widgetHidden;
    private View restoreBtn;

    /** 계기판(또는 큰 위젯)을 내린 동안 띄우는 작은 복귀 단추. lp 가 null 이면 위 가운데. */
    private void addRestoreButton(String label, WindowManager.LayoutParams at) {
        try {
            TextView b = text(22, 0xFFFFFFFF, true);
            b.setText(I18n.tw(label));
            b.setPadding(px(22), px(8), px(22), px(8));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xCC0F172A);
            bg.setStroke(Math.max(1, px(2)), 0xFF38BDF8);
            bg.setCornerRadius(px(24));
            b.setBackgroundDrawable(bg);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    clusterHidden = false;
                    widgetHidden = false;
                    removeWindow();
                    step();
                }
            });
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lp.y = px(10);
            if (at != null) { // 큰 위젯 자리 (같은 모서리·끌어 놓은 위치)
                lp.gravity = at.gravity;
                lp.x = at.x;
                lp.y = at.y;
            }
            lp.setTitle("PalisadeAaWidgetRestore");
            wm.addView(b, lp);
            winParams = lp;
            restoreBtn = b;
            root = b;
            shown = true;
        } catch (Throwable t) {
            shown = false;
            root = null;
            restoreBtn = null;
        }
    }

    /** 화면 전체를 덮는 계기판 창. 길게 누르면 설정, 아래 가운데(곡 이름)를 누르면 재생/일시정지. */
    private void addCluster() {
        try {
            I18n.load(prefs);
            theme = Theme.get(prefs.getInt(K_THEME, 0));
            if (theme.centerMap) {
                // 가운데 지도: 왼쪽·오른쪽 장만 띄우고 가운데는 비워 순정 지도·AA 가 보이고 만져지게 합니다.
                DisplayMetrics dm = new DisplayMetrics();
                wm.getDefaultDisplay().getMetrics(dm);
                int sw = Math.max(dm.widthPixels, 1), sh = Math.max(dm.heightPixels, 1);
                int side = Math.round(sh * ClusterView.SIDE_W / ClusterView.H); // 600:720 비율
                if (side * 2 > sw * 0.8f) side = Math.round(sw * 0.31f);
                ClusterView left = makeCluster(1);
                ClusterView right = makeCluster(2);
                wm.addView(left, clusterParams(side, Gravity.TOP | Gravity.LEFT, "PalisadeAaWidgetClusterL"));
                cluster = left;
                root = left;
                shown = true;
                wm.addView(right, clusterParams(side, Gravity.TOP | Gravity.RIGHT, "PalisadeAaWidgetClusterR"));
                clusterRight = right;
            } else {
                ClusterView v = makeCluster(0);
                WindowManager.LayoutParams lp = clusterParams(WindowManager.LayoutParams.MATCH_PARENT, Gravity.TOP | Gravity.LEFT, "PalisadeAaWidgetCluster");
                wm.addView(v, lp);
                cluster = v;
                root = v;
                shown = true;
            }
        } catch (Throwable t) {
            if (cluster == null) {
                shown = false;
                root = null;
            }
        }
    }

    private WindowManager.LayoutParams clusterParams(int width, int gravity, String title) {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                width,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_FULLSCREEN,
                PixelFormat.OPAQUE);
        lp.gravity = gravity;
        lp.setTitle(title);
        winParams = lp;
        return lp;
    }

    /** 계기판 한 장: 숨기기 단추, 아래 가운데 곡(전체 화면만) 재생/일시정지, 길게 누르면 설정. */
    private ClusterView makeCluster(int part) {
        final ClusterView v = new ClusterView(this, part);
        v.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View view, android.view.MotionEvent e) {
                clusterTouchX = e.getX();
                clusterTouchY = e.getY();
                return false;
            }
        });
        v.setOnClickListener(new View.OnClickListener() {
            public void onClick(View view) {
                float w = view.getWidth(), hh = view.getHeight();
                if (v.onHide(clusterTouchX, clusterTouchY)) { // 숨기기: 계기판을 내리고 복귀 단추만
                    clusterHidden = true;
                    removeWindow();
                    step();
                    return;
                }
                if (v.part == 0 && clusterTouchY > hh * 0.85f && Math.abs(clusterTouchX - w / 2) < w * 0.2f) {
                    MediaListener.sendKey(OverlayService.this, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
                }
            }
        });
        v.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View view) {
                Intent i = new Intent(OverlayService.this, SettingsActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                return true;
            }
        });
        return v;
    }


    // ------------------------------------------------------------ 음성 안내 (0.3.8)
    private android.speech.tts.TextToSpeech tts;
    private boolean ttsReady;
    private String pendingSay;
    private String ttsEngine; // 지금 만든 tts 의 엔진
    /** DPF 재생 안내: 재생 한 번에 한 번만 읽습니다. 재생 표시가 5분 넘게 없어야 다음 재생에서 다시 읽습니다. */
    private boolean dpfSpoken;
    private long dpfGoneSince;
    private int dpfPrevCnt = -1;
    private boolean dpfWasRegen;
    private Double dpfLastSoot;      // 재생 직전의 최신 매연 g (재생 시작 때 표본으로 저장)
    private boolean dpfSoonSpoken;   // 접근 음성을 이미 냈는지 (한 번만)

    private void ttsStatus(String s) {
        prefs.edit().putString(K_TTS_STATUS, new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
                .format(new java.util.Date()) + " " + s).apply();
    }

    private android.media.MediaPlayer player;

    /** 녹음 파일(voice/name.*)이 있으면 그것을 틀고, 없으면 음성 엔진으로 읽습니다. */
    private void announce(String name, String text) {
        File f = voiceFile(name);
        if (f != null) {
            try {
                if (player != null) player.release();
                player = new android.media.MediaPlayer();
                final int stream = voiceStream(prefs);
                player.setAudioStreamType(stream);
                // 미디어 서버는 /data/local/tmp 를 열 권한이 없어서, 앱이 연 파일을 넘깁니다 (경로로 넘기면 prepare 실패).
                FileInputStream in = new FileInputStream(f);
                try {
                    player.setDataSource(in.getFD());
                    player.prepare();
                } finally {
                    in.close();
                }
                final android.media.AudioManager am = (android.media.AudioManager) getSystemService(Context.AUDIO_SERVICE);
                int focus = am.requestAudioFocus(null, stream, android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
                player.setOnCompletionListener(new android.media.MediaPlayer.OnCompletionListener() {
                    public void onCompletion(android.media.MediaPlayer mp) {
                        mp.release();
                        if (player == mp) player = null;
                        am.abandonAudioFocus(null);
                    }
                });
                player.start();
                ttsStatus("녹음 파일 재생 " + f.getName() + " · " + streamName(stream) + " 채널 · 볼륨 "
                        + am.getStreamVolume(stream) + "/" + am.getStreamMaxVolume(stream) + (focus == 1 ? "" : " · 오디오 포커스 거절"));
                return;
            } catch (Throwable t) {
                ttsStatus("녹음 파일 재생 실패 " + f.getName() + " " + t.getClass().getSimpleName() + " · 음성 엔진으로 읽음");
                if (player != null) {
                    try {
                        player.release();
                    } catch (Throwable ignored) {
                    }
                    player = null;
                }
            }
        }
        say(text);
    }

    /** 음성 출력 채널 (설정 > 음성 출력 채널). 헤드유닛마다 들리는 채널이 달라 고를 수 있게 했습니다. */
    public static final String K_VOICE_STREAM = "voiceStream";
    public static final int[] VOICE_STREAMS = {android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.STREAM_NOTIFICATION,
            android.media.AudioManager.STREAM_ALARM, android.media.AudioManager.STREAM_SYSTEM, android.media.AudioManager.STREAM_RING};
    public static final String[] VOICE_STREAM_NAMES = {"음악", "알림", "알람", "시스템", "벨소리"};

    static int voiceStream(SharedPreferences p) {
        int i = p.getInt(K_VOICE_STREAM, 0);
        return VOICE_STREAMS[Math.max(0, Math.min(VOICE_STREAMS.length - 1, i))];
    }

    static String streamName(int stream) {
        for (int i = 0; i < VOICE_STREAMS.length; i++) if (VOICE_STREAMS[i] == stream) return VOICE_STREAM_NAMES[i];
        return String.valueOf(stream);
    }

    private void say(final String msg) {
        String eng = prefs.getString(K_TTS_ENGINE, "");
        if (tts != null && !eng.equals(ttsEngine)) { // 설정에서 엔진을 바꿨으면 다시 만듭니다
            try {
                tts.shutdown();
            } catch (Throwable ignored) {
            }
            tts = null;
            ttsReady = false;
        }
        if (tts != null && ttsReady) {
            speakNow(msg);
            return;
        }
        pendingSay = msg;
        if (tts != null) return; // 준비 중
        try {
            ttsEngine = eng;
            android.speech.tts.TextToSpeech.OnInitListener l = new android.speech.tts.TextToSpeech.OnInitListener() {
                public void onInit(int st) {
                    if (st != android.speech.tts.TextToSpeech.SUCCESS) {
                        ttsStatus("음성 엔진 없음 (" + st + ")");
                        try {
                            tts.shutdown();
                        } catch (Throwable ignored) {
                        }
                        tts = null;
                        return;
                    }
                    ttsReady = true;
                    if (pendingSay != null) speakNow(pendingSay);
                    pendingSay = null;
                }
            };
            tts = eng.length() == 0 ? new android.speech.tts.TextToSpeech(this, l)
                    : new android.speech.tts.TextToSpeech(this, l, eng);
        } catch (Throwable t) {
            ttsStatus("음성 엔진 오류 " + t.getClass().getSimpleName());
            tts = null;
        }
    }

    private void speakNow(String msg) {
        try {
            int lang = tts.setLanguage(java.util.Locale.KOREAN);
            int pitch = Math.max(50, Math.min(200, prefs.getInt(K_TTS_PITCH, 100)));
            tts.setPitch(pitch / 100f);
            java.util.HashMap<String, String> p = new java.util.HashMap<String, String>();
            p.put(android.speech.tts.TextToSpeech.Engine.KEY_PARAM_STREAM, String.valueOf(voiceStream(prefs)));
            int r = tts.speak(msg, android.speech.tts.TextToSpeech.QUEUE_FLUSH, p);
            String eng = tts.getDefaultEngine();
            ttsStatus("읽음 " + (r == 0 ? "성공" : "실패 " + r) + " · 엔진 " + eng
                    + (lang < 0 ? " · 한국어 미지원(" + lang + ")" : " · 한국어") + " · 음높이 " + pitch + "%");
        } catch (Throwable t) {
            ttsStatus("읽기 오류 " + t.getClass().getSimpleName());
        }
    }

    private void dpfVoice(VehicleState s, boolean fresh, java.util.Set<String> hidden) {
        if (!fresh) return;
        long now = SystemClock.uptimeMillis();
        if (s.dpfRegen()) {
            dpfGoneSince = 0;
            if (!dpfSpoken && !hidden.contains("dpfWarn") && !hidden.contains("dpfVoice")) {
                dpfSpoken = true;
                announce("dpf", DPF_SPEECH);
            }
        } else if (dpfSpoken) {
            if (dpfGoneSince == 0) dpfGoneSince = now;
            else if (now - dpfGoneSince > 5 * 60 * 1000L) dpfSpoken = false;
        }
    }

    /** DPF 재생 예측: 재생 시작 때 직전 매연 g 를 배우고, 평균 ±0.3g 접근 시 음성·경고를 냅니다. 접근이면 true. */
    private boolean dpfLearnAndCheck(VehicleState s, boolean fresh) {
        if (!fresh) return false;
        Double soot = s.d("obdSoot");
        boolean regen = s.dpfRegen();
        Integer cnt = s.i("obdDpfCnt");
        boolean started = regen && !dpfWasRegen;
        if (cnt != null) {
            if (dpfPrevCnt >= 0 && cnt > dpfPrevCnt) started = true;
            dpfPrevCnt = cnt;
        }
        if (started && dpfLastSoot != null) addDpfSample(dpfLastSoot);
        dpfWasRegen = regen;
        if (soot != null && !regen) dpfLastSoot = soot;
        double[] a = dpfAvg(prefs);
        double avg = a[0];
        int n = (int) a[1];
        boolean soon = n >= DPF_SAMPLE_MAX && soot != null && !regen && soot >= avg - DPF_SOON_MARGIN;
        if (soon) {
            if (!dpfSoonSpoken && prefs.getBoolean(K_DPF_SOON_VOICE, true)) {
                dpfSoonSpoken = true;
                announce("dpfSoon", DPF_SOON_SPEECH);
            }
        } else if (soot == null || regen || (n >= DPF_SAMPLE_MAX && soot < avg - DPF_SOON_MARGIN - 0.5)) {
            dpfSoonSpoken = false;
        }
        return soon;
    }

    private void addDpfSample(double g) {
        String csv = prefs.getString(K_DPF_SAMPLES, "");
        java.util.ArrayList<String> xs = new java.util.ArrayList<String>();
        if (csv.length() > 0) for (String p : csv.split(",")) if (p.length() > 0) xs.add(p);
        xs.add(String.format(java.util.Locale.US, "%.1f", g));
        while (xs.size() > DPF_SAMPLE_MAX) xs.remove(0);
        prefs.edit().putString(K_DPF_SAMPLES, android.text.TextUtils.join(",", xs)).apply();
        dpfSoonSpoken = false;
    }

    /** 저장된 표본의 {평균, 개수}. */
    static double[] dpfAvg(SharedPreferences p) {
        String csv = p.getString(K_DPF_SAMPLES, "");
        double sum = 0;
        int n = 0;
        if (csv.length() > 0) for (String x : csv.split(",")) {
            try { sum += Double.parseDouble(x); n++; } catch (Throwable ignored) {}
        }
        return new double[]{n > 0 ? sum / n : 0, n};
    }

    // ------------------------------------------------------------ 작은 창 4개 (0.3.8, 1.0.2 부터 4개)
    /** 작은 창 n (1~4) 설정: mini1_a ~ mini1_d = 값 키 ("" 없음), mini1_x, mini1_y = 끌어 놓은 위치.
     *  값이 1개면 크게, 2개면 가로로, 3~4개면 2×2 로 놓습니다. */
    public static final String K_MINI_PREFIX = "mini";
    public static final int MINI_COUNT = 4;
    public static final int MINI_SLOTS = 4;
    public static final String[] SLOT_KEYS = {"a", "b", "c", "d"};
    /** 작은 창 크기 % (글자 크기 기준), − / + 로 10%씩. */
    public static final int MINI_SIZE_MIN = 50, MINI_SIZE_MAX = 250, MINI_SIZE_STEP = 10;

    static final class Mini {
        final int n;
        final String pre;
        View view;
        WindowManager.LayoutParams lp;
        final TextView[] values = new TextView[MINI_SLOTS];
        final TextView[] labels = new TextView[MINI_SLOTS];
        final View[] cells = new View[MINI_SLOTS];
        String keys; // 창을 만들 때 고른 값 (바뀌면 다시 만듭니다)
        int color;   // 이 창의 글자색

        Mini(int n) {
            this.n = n;
            this.pre = K_MINI_PREFIX + n + "_";
        }
    }

    private final Mini[] minis = {new Mini(1), new Mini(2), new Mini(3), new Mini(4)};

    /** 작은 창마다 따로 정하는 모양: mini1_size(글자 크기 %), mini1_tc(글자색 번호), mini1_bg(배경색 번호), mini1_alpha(불투명도).
     *  -1 이면 큰 창 설정을 따릅니다. */
    public static final String MS_SIZE = "size", MS_TEXT = "tc", MS_BG = "bg", MS_ALPHA = "alpha";

    static int miniStyle(SharedPreferences p, int n, String what) {
        return p.getInt(K_MINI_PREFIX + n + "_" + what, MS_SIZE.equals(what) ? 100 : -1);
    }

    static String miniKey(SharedPreferences p, int n, int slot) {
        return p.getString(K_MINI_PREFIX + n + "_" + SLOT_KEYS[slot], "");
    }

    static String[] miniKeys(SharedPreferences p, int n) {
        String[] ks = new String[MINI_SLOTS];
        for (int k = 0; k < MINI_SLOTS; k++) ks[k] = miniKey(p, n, k);
        return ks;
    }

    private void syncMinis() {
        for (Mini m : minis) {
            String[] ks = miniKeys(prefs, m.n);
            String keys = android.text.TextUtils.join("|", ks) + "|" + miniStyle(prefs, m.n, MS_SIZE) + "|" + miniStyle(prefs, m.n, MS_TEXT)
                    + "|" + miniStyle(prefs, m.n, MS_BG) + "|" + miniStyle(prefs, m.n, MS_ALPHA)
                    // 1.2.5: 전체 창 크기·테마·색이 바뀌어도 작은 창을 다시 만듭니다 (전엔 글자만 예전 크기로 남았음).
                    + "|" + prefs.getInt(K_SIZE, 100) + "|" + prefs.getInt(K_THEME, 0) + "|" + prefs.getInt(K_ALPHA, 80)
                    + "|" + prefs.getInt(K_BG_COLOR, 0) + "|" + prefs.getInt(K_TEXT_COLOR, 0); // 모양이 바뀌면 바로 다시 그림
            boolean want = false;
            for (String k : ks) want |= k.length() > 0;
            if (m.view != null && (!want || !keys.equals(m.keys))) removeMini(m);
            if (want && m.view == null) addMini(m, ks, keys);
        }
    }

    private void addMini(final Mini m, String[] ks, String keyId) {
        try {
            int count = 0;
            for (String k : ks) if (k.length() > 0) count++;
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            LinearLayout line = null;
            int a0 = miniStyle(prefs, m.n, MS_ALPHA), b0 = miniStyle(prefs, m.n, MS_BG), t0 = miniStyle(prefs, m.n, MS_TEXT);
            int alpha = Math.max(0, Math.min(100, a0 >= 0 ? a0 : prefs.getInt(K_ALPHA, 80)));
            int bgRgb = b0 < 0 && theme.bg >= 0 ? theme.bg : b0 < 0 && theme.noBox ? theme.cellBg
                    : BG_COLORS[Math.max(0, Math.min(BG_COLORS.length - 1, b0 >= 0 ? b0 : prefs.getInt(K_BG_COLOR, 0)))];
            m.color = t0 >= 0 ? TEXT_COLORS[Math.min(TEXT_COLORS.length - 1, t0)] : mainColor;
            int lblColor = t0 < 0 && theme.label != 0 ? theme.label : (m.color & 0x00FFFFFF) | 0x99000000;
            float sz = Math.max(MINI_SIZE_MIN, Math.min(MINI_SIZE_MAX, miniStyle(prefs, m.n, MS_SIZE))) / 100f;
            if (count == 1) sz *= 1.3f; // 값 1개짜리 창은 크게
            // 1.2.5: 여백·모서리도 글자와 같은 비율로 키웁니다 (전엔 글자만 커지고 여백은 그대로라 창이 안 따라왔음).
            box.setPadding(px(14 * sz), px(8 * sz), px(14 * sz), px(8 * sz));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(((alpha * 255 / 100) << 24) | bgRgb);
            bg.setCornerRadius(px(Math.min(theme.radius, 60) * Math.min(sz, 1.5f)));
            if (alpha > 0 && theme.stroke != 0) bg.setStroke(Math.max(1, px(theme.strokeW)), theme.stroke);
            box.setBackgroundDrawable(bg);
            int placed = 0;
            for (int k = 0; k < MINI_SLOTS; k++) {
                if (ks[k].length() == 0) continue;
                if (line == null || placed % 2 == 0 && count > 2) { // 3~4개는 2×2
                    line = new LinearLayout(this);
                    line.setOrientation(LinearLayout.HORIZONTAL);
                    line.setGravity(Gravity.CENTER_VERTICAL);
                    box.addView(line);
                }
                placed++;
                TextView v = text(30 * sz, m.color, true);
                miniShadow(v, alpha, m.color);
                // 헤드유닛 글꼴은 굵게를 흉내 내서 그리는데(가짜 굵게), 4.4 는 그 늘어난 폭을 재지 않아 마지막 글자
                // 오른쪽이 잘렸습니다 ("D8" → "D", 실차 2026-12-10). 글자 크기의 1/10 만큼 좌우에 여유를 줍니다.
                int slack = Math.max(2, Math.round(v.getTextSize() * 0.1f));
                v.setPadding(slack, 0, slack, 0);
                LinearLayout c = new LinearLayout(this);
                c.setOrientation(LinearLayout.VERTICAL);
                c.setGravity(Gravity.CENTER_HORIZONTAL);
                c.addView(v);
                TextView l = text(14 * sz, lblColor, true);
                miniShadow(l, alpha, m.color);
                l.setText(VehicleState.bigLabel(ks[k]));
                c.addView(l);
                m.values[k] = v;
                m.labels[k] = l;
                m.cells[k] = c;
                LinearLayout.LayoutParams cp = cellParams();
                cp.leftMargin = px(8 * sz);
                cp.rightMargin = px(8 * sz);
                if (count > 2) cp.topMargin = cp.bottomMargin = px(3 * sz);
                line.addView(c, cp);
            }
            box.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) {
                    Intent i = new Intent(OverlayService.this, SettingsActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                    return true;
                }
            });
            WindowManager.LayoutParams lp = params();
            lp.gravity = Gravity.TOP | Gravity.LEFT;
            int x = prefs.getInt(m.pre + "x", -1), y = prefs.getInt(m.pre + "y", -1);
            if (x >= 0 && y >= 0) {
                lp.x = x;
                lp.y = y;
            } else { // 처음엔 왼쪽 위에 아래로 차례로
                lp.x = px(24);
                lp.y = px(24 + ((m.n - 1) % 2) * 130);
                if (m.n > 2) lp.x = px(24 + 420);
            }
            lp.setTitle("PalisadeAaWidgetMini" + m.n);
            wm.addView(box, lp);
            m.view = box;
            m.lp = lp;
            m.keys = keyId;
            attachDrag(box, m);
        } catch (Throwable t) {
            m.view = null;
        }
    }

    /** 작은 창은 자기 불투명도·글자색으로 그림자를 정합니다 (배경이 옅으면 그림자). */
    private void miniShadow(TextView t, int alpha, int color) {
        if (alpha < 50) t.setShadowLayer(Math.max(2, px(3)), 0, Math.max(1, px(1)), color == 0xFF111111 ? 0xCCFFFFFF : 0xE6000000);
        else t.setShadowLayer(0, 0, 0, 0);
    }

    // ------------------------------------------------------------ 단속 카메라 팝업 (1.0.3)
    public static final String K_CAM_POP = "camPopup"; // 단속 카메라·구간단속을 따로 뜨는 팝업으로 (기본 켬)
    /** 팝업 위치·크기는 작은 창 9번 자리 이름(mini9_x, mini9_y, mini9_size)에 저장합니다. */
    public static final int CAM_POP_N = 9;
    private final Mini camMini = new Mini(CAM_POP_N);
    private CameraPopView camView;

    boolean camPopOn() {
        return prefs.getBoolean(K_CAM_POP, true);
    }

    /** 단속 카메라 앞이거나 구간단속 안일 때만 팝업을 띄웁니다. 디지털 계기판 테마는 자기 칸이 있어 띄우지 않습니다. */
    private void syncCamPop() {
        VehicleState s = state;
        boolean want = shown && camPopOn() && !Theme.get(prefs.getInt(K_THEME, 0)).fullScreen
                && s != null && s.camera() != null;
        String key = miniStyle(prefs, CAM_POP_N, MS_SIZE) + "|" + prefs.getInt(K_ALPHA, 80) + "|" + prefs.getInt(K_SIZE, 100);
        if (camView != null && (!want || !key.equals(camMini.keys))) removeCamPop();
        if (!want) return;
        try {
            if (camView == null) {
                float sz = Math.max(MINI_SIZE_MIN, Math.min(MINI_SIZE_MAX, miniStyle(prefs, CAM_POP_N, MS_SIZE))) / 100f;
                camView = new CameraPopView(this, scale() * sz, Math.max(0, Math.min(100, prefs.getInt(K_ALPHA, 80))));
                camView.set(s);
                WindowManager.LayoutParams lp = params();
                lp.gravity = Gravity.TOP | Gravity.LEFT;
                int x = prefs.getInt(camMini.pre + "x", -1), y = prefs.getInt(camMini.pre + "y", -1);
                lp.x = x >= 0 ? x : px(24);
                lp.y = y >= 0 ? y : px(220);
                lp.width = camView.wantW();
                lp.height = camView.wantH();
                lp.setTitle("PalisadeAaWidgetCamera");
                wm.addView(camView, lp);
                camMini.view = camView;
                camMini.lp = lp;
                camMini.keys = key;
                attachDrag(camView, camMini);
                camView.setOnLongClickListener(new View.OnLongClickListener() {
                    public boolean onLongClick(View v) {
                        Intent i = new Intent(OverlayService.this, SettingsActivity.class);
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(i);
                        return true;
                    }
                });
            } else if (camView.set(s)) { // 카메라 ↔ 구간: 창 높이가 바뀜
                camMini.lp.height = camView.wantH();
                wm.updateViewLayout(camView, camMini.lp);
            }
        } catch (Throwable t) {
            removeCamPop();
        }
    }

    // ------------------------------------------------------------ 미디어 팝업 (1.0.3)
    public static final String K_MEDIA_POP = "mediaPopup";   // 곡이 바뀌면 위 가운데에 (기본 켬)
    public static final String K_MEDIA_SEC = "mediaPopSec";  // 보이는 시간 초, 0 = 고정 (기본 5)
    public static final String K_MEDIA_ART = "mediaArtOn";   // 앨범아트 (기본 켬)
    public static final int MEDIA_POP_N = 11;               // 크기는 mini11_size
    public static final int MEDIA_SEC_DEFAULT = 5, MEDIA_SEC_MAX = 60;
    static final String ART_FILE = "/data/local/tmp/palisade-aawidget/media-art.jpg";
    private String lastMedia, mediaShownKey;
    private View mediaView;
    private android.graphics.Bitmap artBmp;
    private String artSeq;
    private final Runnable hideMedia = new Runnable() {
        public void run() {
            if (mediaView != null) {
                try {
                    wm.removeView(mediaView);
                } catch (Throwable ignored) {
                }
                mediaView = null;
                mediaShownKey = null;
            }
        }
    };

    /** 곡이 바뀌면 팝업을 띄웁니다. 고정(0초)이면 곡이 있는 동안 계속 둡니다. */
    private void checkMedia() {
        VehicleState s = state;
        String np = VehicleState.nowPlaying;
        boolean on = prefs.getBoolean(K_MEDIA_POP, true);
        int sec = prefs.getInt(K_MEDIA_SEC, MEDIA_SEC_DEFAULT);
        String src = s == null ? null : s.v.get("mediaSrc");
        String art = s == null ? null : s.v.get("mediaArt");
        boolean wantArt = prefs.getBoolean(K_MEDIA_ART, true);
        String key = np + "|" + src + "|" + (wantArt ? art : "") + "|" + sec + "|" + miniStyle(prefs, MEDIA_POP_N, MS_SIZE)
                + "|" + prefs.getInt(K_MEDIA_STYLE, 0);
        String old = lastMedia;
        lastMedia = np;
        if (!on || !shown || np == null) {
            if (mediaView != null && (!on || np == null || !shown)) {
                h.removeCallbacks(hideMedia);
                hideMedia.run();
            }
            return;
        }
        boolean songChanged = old != null && !old.equals(np);
        if (sec == 0) {
            if (!key.equals(mediaShownKey)) showMedia(np, src, wantArt ? art : null, 0, key);
        } else if (songChanged) {
            showMedia(np, src, wantArt ? art : null, sec, key);
        } else if (mediaView != null && !key.equals(mediaShownKey)) {
            // 앨범아트가 곡보다 늦게 오면 보이는 동안만 다시 그립니다 (시간은 늘리지 않음)
            showMediaKeep(np, src, wantArt ? art : null, key);
        }
    }

    private void showMediaKeep(String np, String src, String art, String key) {
        View keep = mediaView;
        if (keep == null) return;
        try {
            wm.removeView(keep);
        } catch (Throwable ignored) {
        }
        mediaView = null;
        addMediaView(np, src, art, key);
    }

    private void showMedia(String np, String src, String art, int sec, String key) {
        h.removeCallbacks(hideMedia);
        hideMedia.run();
        addMediaView(np, src, art, key);
        if (sec > 0 && mediaView != null) h.postDelayed(hideMedia, sec * 1000L);
    }

    private android.graphics.Bitmap loadArt(String seq) {
        if (seq == null) return null;
        if (seq.equals(artSeq) && artBmp != null) return artBmp;
        try {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inSampleSize = 1;
            android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeFile(ART_FILE, o);
            if (b == null) return null;
            artBmp = b;
            artSeq = seq;
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    static String srcName(String src) {
        if ("BT".equals(src)) return "BLUETOOTH";
        if ("AA".equals(src)) return "ANDROID AUTO";
        if ("CP".equals(src)) return "CARPLAY";
        if ("RADIO".equals(src)) return "RADIO";
        if ("USB".equals(src)) return "USB";
        return "NOW PLAYING";
    }

    static int srcColor(String src) {
        if ("BT".equals(src)) return 0xFF60A5FA;
        if ("AA".equals(src)) return 0xFF34D399;
        if ("CP".equals(src)) return 0xFFF472B6;
        if ("RADIO".equals(src)) return 0xFFFBBF24;
        return 0xFFA78BFA;
    }

    public static final String K_MEDIA_STYLE = "mediaStyle"; // 0 유리 알약, 1 앨범 색 카드, 2 한 줄 배너
    public static final String[] MEDIA_STYLES = {"유리 알약", "앨범 색 카드", "한 줄 배너"};

    /** 정사각형으로 자르고 모서리를 둥글게 (radius 가 side/2 면 동그라미). */
    static android.graphics.Bitmap roundArt(android.graphics.Bitmap src, int side, float radius) {
        android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(side, side, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(out);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.FILTER_BITMAP_FLAG);
        int w = src.getWidth(), h = src.getHeight(), m = Math.min(w, h);
        android.graphics.Rect from = new android.graphics.Rect((w - m) / 2, (h - m) / 2, (w - m) / 2 + m, (h - m) / 2 + m);
        android.graphics.RectF to = new android.graphics.RectF(0, 0, side, side);
        c.drawRoundRect(to, radius, radius, p);
        p.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN));
        c.drawBitmap(src, from, to, p);
        return out;
    }

    /** 앨범아트 두 곳(왼쪽 위·오른쪽 아래)의 평균색을 어둡게 해서 배경 그라데이션으로. */
    static int[] artColors(android.graphics.Bitmap b, int fallback) {
        if (b == null) return new int[]{dim(fallback, 0.55f), 0xFF1E1B4B};
        android.graphics.Bitmap t = android.graphics.Bitmap.createScaledBitmap(b, 2, 2, true);
        return new int[]{dim(t.getPixel(0, 0), 0.6f), dim(t.getPixel(1, 1), 0.4f)};
    }

    static int dim(int c, float f) {
        return 0xFF000000 | (Math.round(Color.red(c) * f) << 16) | (Math.round(Color.green(c) * f) << 8) | Math.round(Color.blue(c) * f);
    }

    /** 앨범아트 칸: 그림이 있으면 둥글린 그림, 없으면 출처 색 그라데이션 위에 음표. */
    private View coverView(android.graphics.Bitmap b, int side, float radius, int accent, float k) {
        if (b != null) {
            android.widget.ImageView iv = new android.widget.ImageView(this);
            iv.setImageBitmap(roundArt(b, side, radius));
            return iv;
        }
        TextView note = new TextView(this);
        note.setText("♪");
        note.setTextColor(0xFFFFFFFF);
        note.setGravity(Gravity.CENTER);
        note.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.round(side * 0.5f));
        GradientDrawable nb = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{accent, 0xFF4338CA});
        nb.setCornerRadius(radius);
        note.setBackgroundDrawable(nb);
        return note;
    }

    private TextView ellipsized(String s, float size, int color, boolean bold, float k) {
        TextView t = acText(s, size, color);
        if (!bold) t.setTypeface(Typeface.DEFAULT);
        t.setMaxWidth(Math.round(620 * k));
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    /** 곡 정보 팝업 (디자인 3가지 중 설정값). 만질 수 없는 창이라 아래 화면 터치를 막지 않습니다. */
    private void addMediaView(String np, String src, String art, String key) {
        try {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            float k = Math.max(dm.widthPixels, dm.heightPixels) / 1920f
                    * Math.max(MINI_SIZE_MIN, Math.min(MINI_SIZE_MAX, miniStyle(prefs, MEDIA_POP_N, MS_SIZE))) / 100f;
            String title = np, artist = null;
            int dash = np.indexOf(" - ");
            VehicleState s = state;
            String t0 = s == null ? null : s.v.get("mediaT");
            if (t0 != null && np.startsWith(t0.trim())) {
                title = t0.trim();
                String a0 = s.v.get("mediaA");
                artist = a0 == null ? null : a0.trim();
            } else if (dash > 0) {
                title = np.substring(0, dash);
                artist = np.substring(dash + 3);
            }
            boolean hasArtist = artist != null && artist.length() > 0;
            int accent = srcColor(src);
            boolean wantArt = prefs.getBoolean(K_MEDIA_ART, true);
            android.graphics.Bitmap b = wantArt ? loadArt(art) : null;
            int style = prefs.getInt(K_MEDIA_STYLE, 0);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            if (style == 1) {
                // 2. 앨범 색 카드: 앨범아트 색 그라데이션 배경, 큰 그림·큰 제목
                GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, artColors(b, accent));
                bg.setCornerRadius(Math.round(32 * k));
                card.setBackgroundDrawable(bg);
                int pad = Math.round(28 * k);
                card.setPadding(pad, pad, Math.round(48 * k), pad);
                if (wantArt) {
                    int side = Math.round(160 * k);
                    LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(side, side);
                    cp.rightMargin = Math.round(30 * k);
                    card.addView(coverView(b, side, 22 * k, accent, k), cp);
                }
                TextView st = acText(srcName(src), 18 * k, 0xD9FFFFFF);
                st.setTypeface(Typeface.DEFAULT);
                col.addView(st);
                col.addView(ellipsized(title, 44 * k, 0xFFFFFFFF, true, k));
                if (hasArtist) col.addView(ellipsized(artist, 26 * k, 0xE6FFFFFF, false, k));
                card.addView(col);
            } else if (style == 2) {
                // 3. 한 줄 배너: 얇게, 왼쪽 앨범아트, ♪ 제목 · 가수, 출처 칩
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(0xF20B1220);
                bg.setCornerRadius(Math.round(18 * k));
                bg.setStroke(Math.max(1, Math.round(2 * k)), (accent & 0x00FFFFFF) | 0x66000000);
                card.setBackgroundDrawable(bg);
                card.setPadding(0, 0, Math.round(28 * k), 0);
                int side = Math.round(88 * k);
                if (wantArt) card.addView(coverView(b, side, 18 * k, accent, k), new LinearLayout.LayoutParams(side, side));
                else card.setPadding(Math.round(28 * k), Math.round(22 * k), Math.round(28 * k), Math.round(22 * k));
                LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                gap.leftMargin = Math.round(18 * k);
                card.addView(acText("♪", 30 * k, accent), gap);
                card.addView(ellipsized(title, 30 * k, 0xFFFFFFFF, true, k), gap);
                if (hasArtist) {
                    card.addView(acText("·", 30 * k, 0xFF475569), gap);
                    card.addView(ellipsized(artist, 28 * k, 0xFF94A3B8, false, k), gap);
                }
                TextView chip = acText(src == null ? "♫" : src, 16 * k, 0xFF0B1220);
                GradientDrawable cb = new GradientDrawable();
                cb.setColor(accent);
                cb.setCornerRadius(Math.round(8 * k));
                chip.setBackgroundDrawable(cb);
                chip.setPadding(Math.round(10 * k), Math.round(3 * k), Math.round(10 * k), Math.round(3 * k));
                card.addView(chip, gap);
            } else {
                // 1. 유리 알약: 반투명, 동그란 앨범아트, 재생 막대
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(0xCC1E293B);
                bg.setCornerRadius(Math.round(80 * k));
                bg.setStroke(Math.max(1, Math.round(2 * k)), 0x40FFFFFF);
                card.setBackgroundDrawable(bg);
                int pad = Math.round(12 * k);
                card.setPadding(pad, pad, Math.round(40 * k), pad);
                if (wantArt) {
                    int side = Math.round(84 * k);
                    LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(side, side);
                    cp.rightMargin = Math.round(22 * k);
                    card.addView(coverView(b, side, side / 2f, accent, k), cp);
                } else {
                    card.setPadding(Math.round(40 * k), Math.round(18 * k), Math.round(40 * k), Math.round(18 * k));
                }
                col.addView(ellipsized(title, 32 * k, 0xFFFFFFFF, true, k));
                if (hasArtist) col.addView(ellipsized(artist, 24 * k, 0xFFE2E8F0, false, k));
                card.addView(col);
                LinearLayout eq = new LinearLayout(this);
                eq.setGravity(Gravity.BOTTOM);
                int[] hs = {14, 30, 20, 34};
                for (int x : hs) {
                    View bar = new View(this);
                    GradientDrawable bb = new GradientDrawable();
                    bb.setColor(accent);
                    bb.setCornerRadius(Math.round(3 * k));
                    bar.setBackgroundDrawable(bb);
                    LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(Math.round(6 * k), Math.round(x * k));
                    bp.leftMargin = Math.round(5 * k);
                    eq.addView(bar, bp);
                }
                LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, Math.round(34 * k));
                ep.leftMargin = Math.round(18 * k);
                card.addView(eq, ep);
            }
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            placePopup(lp, "media");
            lp.setTitle("PalisadeAaWidgetMedia");
            wm.addView(card, lp);
            mediaView = card;
            mediaShownKey = key;
        } catch (Throwable ignored) {
            mediaView = null;
        }
    }

    // ------------------------------------------------------------ 방향지시등·비상등 팝업 (1.2.9 개인빌드)
    public static final String K_TURN_POP = "turnPopup";
    private View turnView;
    private String turnShown;
    private TurnIcon[] turnIcons;
    private boolean turnHidePending, turnBlinkOn;
    private final Runnable hideTurn = new Runnable() {
        public void run() {
            turnHidePending = false;
            h.removeCallbacks(turnBlink);
            if (turnView != null) {
                try {
                    wm.removeView(turnView);
                } catch (Throwable ignored) {
                }
                turnView = null;
            }
            turnShown = null;
            turnIcons = null;
        }
    };
    /** 계기판처럼 0.4초마다 켜졌다 꺼졌다 합니다. */
    private final Runnable turnBlink = new Runnable() {
        public void run() {
            if (turnIcons == null) return;
            turnBlinkOn = !turnBlinkOn;
            for (TurnIcon ic : turnIcons) if (ic != null) ic.setLit(turnBlinkOn);
            h.postDelayed(this, 400);
        }
    };

    /** 방향지시등·비상등이 켜지면 화면 위 가운데에 그 방향 화살표를 깜빡이며 띄우고, 꺼지면 1초 뒤 내립니다. */
    private void checkTurn() {
        VehicleState s = state;
        String t = s == null ? null : s.turnSig();
        if (!prefs.getBoolean(K_TURN_POP, true) || t == null || "꺼짐".equals(t)) {
            if (turnView != null && !turnHidePending) {
                turnHidePending = true;
                h.postDelayed(hideTurn, 1000);
            }
            return;
        }
        if (turnHidePending) {
            h.removeCallbacks(hideTurn);
            turnHidePending = false;
        }
        if (t.equals(turnShown) && turnView != null) return;
        hideTurn.run();
        try {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            float k = Math.max(dm.widthPixels, dm.heightPixels) / 1920f;
            boolean hz = "비상등".equals(t), left = hz || t.startsWith("◀"), right = hz || t.endsWith("▶");
            LinearLayout v = new LinearLayout(this);
            v.setOrientation(LinearLayout.HORIZONTAL);
            v.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xE60F172A);
            bg.setCornerRadius(Math.round(28 * k));
            bg.setStroke(Math.max(1, Math.round(3 * k)), hz ? 0xFFEF4444 : 0xFF22C55E);
            v.setBackgroundDrawable(bg);
            v.setPadding(Math.round(30 * k), Math.round(14 * k), Math.round(30 * k), Math.round(14 * k));
            TurnIcon l = left ? new TurnIcon(this, 0, k) : null;
            TurnIcon m = hz ? new TurnIcon(this, 2, k) : null;
            TurnIcon r = right ? new TurnIcon(this, 1, k) : null;
            if (l != null) v.addView(l, acGap(k));
            if (m != null) v.addView(m, acGap(k));
            if (r != null) v.addView(r);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            placePopup(lp, "turn");
            lp.setTitle("PalisadeAaWidgetTurn");
            wm.addView(v, lp);
            turnView = v;
            turnShown = t;
            turnIcons = new TurnIcon[]{l, m, r};
            turnBlinkOn = true;
            h.removeCallbacks(turnBlink);
            h.postDelayed(turnBlink, 400);
        } catch (Throwable ignored) {
            turnView = null;
            turnIcons = null;
        }
    }

    // ------------------------------------------------------------ 공조 팝업 (1.0.3)
    public static final String K_AC_POP = "acPopup"; // 풍량·방향·AUTO·A/C 가 바뀌면 아래 가운데에 4초 (기본 켬)
    private String lastClimate;
    private View acView;
    private final Runnable hideAc = new Runnable() {
        public void run() {
            if (acView != null) {
                try {
                    wm.removeView(acView);
                } catch (Throwable ignored) {
                }
                acView = null;
            }
            acCtlOpen = false;
        }
    };

    /** 공조 상태가 바뀌면 팝업을 띄웁니다. 처음 받은 값(화면이 막 뜬 때)에는 띄우지 않습니다. */
    private void checkClimate() {
        VehicleState s = state;
        if (acCtlOpen && acView != null && s != null) {
            confirmClimate(s);
            if (acView != null) ((ClimatePanel) acView).setData(climateData(s));
        }
        String c = s == null ? null : s.climate();
        if (c == null) return;
        c = c + (defrostOn(s) ? "|defrost" : ""); // 1.3.8: steering heat no longer pops the panel
        String old = lastClimate;
        lastClimate = c;
        if (acCtlOpen && acView != null) return; // 조작 화면이 떠 있으면 거기에 바로 보입니다
        if (old == null || old.equals(c) || !shown || !prefs.getBoolean(K_AC_POP, true)) return;
        showClimate(s);
    }

    /** 1.3.0: 공조 팝업 모양 0 = 띠, 1 = 반 화면, 2 = 전체 화면. 반 화면은 0 아래 / 1 위. */
    public static final String K_AC_LAYOUT = "acLayout", K_AC_EDGE = "acEdge";
    /** 누른 뒤 차가 새 값을 알려 줄 때까지 잠깐 보여 줄 값 (키 → {값, 만료 시각}). */
    private final java.util.HashMap<String, long[]> acWant = new java.util.HashMap<String, long[]>();
    private int acLayoutShown = -1;

    private Integer want(String k) {
        long[] w = acWant.get(k);
        if (w == null || SystemClock.uptimeMillis() > w[1]) return null;
        return (int) w[0];
    }

    private void setWant(String k, int v) {
        acWant.put(k, new long[]{v, SystemClock.uptimeMillis() + 5000});
    }

    /** 1.5.1: 공조 조작 화면 켜기/끄기 (기본 켬). 끄면 예전처럼 보기만 하고 터치는 아래로 넘깁니다. */
    public static final String K_AC_CTL = "acControl";
    private static final long AC_CTL_MS = 8000;
    private boolean acCtlOpen;
    private float touchRawX, touchRawY;

    private boolean acControls() {
        return prefs.getBoolean(K_AC_CTL, true);
    }

    private int acLayout() {
        int l = prefs.getInt(K_AC_LAYOUT, 0);
        return acCtlOpen && l == 0 ? 1 : l; // 조작 단추는 띠에 다 못 들어가 반 화면으로 엽니다
    }

    /** 누른 자리가 위젯의 공조 칸(공조 상태·풍량·에어컨 온도)인지. */
    private boolean climateCellAt(float x, float y) {
        for (java.util.Map<?, ?> m : new java.util.Map<?, ?>[]{bigCells, bigValues, smallCells2, smallValues, smallCells3, smallValues3,
                smallCells4, smallValues4, smallCells5, smallValues5}) {
            for (String k : new String[]{"climate", "fanLevel", "outside"}) {
                View v = (View) m.get(k);
                if (v == null || !v.isShown() || v.getWidth() == 0) continue;
                int[] loc = new int[2];
                v.getLocationOnScreen(loc);
                if (x >= loc[0] && x < loc[0] + v.getWidth() && y >= loc[1] && y < loc[1] + v.getHeight()) return true;
            }
        }
        return false;
    }

    private void openClimateControl() {
        VehicleState s = state;
        if (s == null) return;
        hideAc.run();
        acCtlOpen = true;
        showClimate(s);
    }

    private ClimatePanel.Data climateData(VehicleState s) {
        ClimatePanel.Data d = new ClimatePanel.Data();
        d.drT = s.d("datcDrT");
        Integer wt = want("temp");
        if (wt != null) d.drT = 14 + wt / 2.0;
        d.psT = s.passengerTemp();
        d.dual = d.psT != null;
        Boolean sy = s.climateSync();
        d.sync = sy != null && sy;
        d.fan = s.i("datcFan");
        Integer wf = want("fan");
        if (wf != null) d.fan = wf;
        d.mode = s.i("datcMode");
        Integer wm0 = want("mode");
        if (wm0 != null) d.mode = wm0;
        Integer in = s.i("datcIntake");
        d.intake = in == null ? null : ClimateIcons.intake(in) == 2 ? Integer.valueOf(1) : ClimateIcons.intake(in) == 1 ? Integer.valueOf(2) : null;
        Integer wi = want("intake");
        if (wi != null) d.intake = wi == 1 ? 1 : 2;
        Integer au = s.i("datcAuto"), ac = s.i("datcAc");
        d.auto = au != null && au == 1;
        if (want("auto") != null) d.auto = true;
        d.ac = ac != null && ac == 1;
        Integer wa = want("ac");
        if (wa != null) d.ac = wa == 1;
        d.steerHeat = steerHeatOn(s);
        Integer sau = s.i("seatAuto"), ws = want("seatauto");
        d.seatAuto = sau == null ? null : Boolean.valueOf((ws != null ? ws : sau) == 2);
        d.defrost = defrostOn(s);
        Integer wd = want("defrost");
        if (wd != null) d.defrost = wd == 1;
        Integer sd = want("seatDrv"), sa = want("seatAst");
        Integer cd = s.seatState("drvSeat"), ca = s.seatState("astSeat");
        d.seatDrv = sd != null ? sd : cd != null && cd >= 2 && cd <= 8 ? cd : 2;
        d.seatAst = sa != null ? sa : ca != null && ca >= 2 && ca <= 8 ? ca : 2;
        Integer od = s.seatOpt("drvSeatOpt"), oa = s.seatOpt("astSeatOpt");
        d.drvOpt = od == null || od != 0 || cd != null;
        d.astOpt = oa == null || oa != 0 || ca != null;
        boolean fresh = acNow != null && SystemClock.uptimeMillis() < acNowUntil;
        d.toast = fresh ? acNow : null;
        d.hl = fresh ? acHl : null;
        d.controls = acCtlOpen;
        return d;
    }

    private void showClimate(VehicleState s) {
        if (s == null || wm == null) return;
        int layout = acLayout();
        h.removeCallbacks(hideAc);
        try {
            if (acView instanceof ClimatePanel && acLayoutShown == layout) {
                ((ClimatePanel) acView).setData(climateData(s));
            } else {
                boolean ctl = acCtlOpen; // hideAc 가 끄므로 되살립니다
                hideAc.run();
                acCtlOpen = ctl;
                DisplayMetrics dm = getResources().getDisplayMetrics();
                int sw = dm.widthPixels, sh = dm.heightPixels;
                float size = Math.max(MINI_SIZE_MIN, Math.min(MINI_SIZE_MAX, miniStyle(prefs, AC_POP_N, MS_SIZE))) / 100f;
                ClimatePanel v = new ClimatePanel(this, layout, layout == 0 ? 1f : size);
                v.setData(climateData(s));
                v.setListener(new ClimatePanel.Listener() {
                    public void onAction(String key) {
                        climateAction(key);
                    }
                });
                boolean touch = acCtlOpen || acControls(); // 보기만 하는 팝업도 누르면 조작 화면이 열립니다
                int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | (touch ? 0 : WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
                int w, hh;
                if (layout == 0) {
                    float k = Math.max(sw, sh) / 1920f * size;
                    w = Math.min(sw, Math.round(1180 * k));
                    hh = Math.round(150 * k * 1.25f);
                } else if (layout == 1) {
                    w = WindowManager.LayoutParams.MATCH_PARENT;
                    hh = sh / 2;
                } else {
                    w = WindowManager.LayoutParams.MATCH_PARENT;
                    hh = WindowManager.LayoutParams.MATCH_PARENT;
                }
                WindowManager.LayoutParams lp = new WindowManager.LayoutParams(w, hh,
                        WindowManager.LayoutParams.TYPE_SYSTEM_ALERT, flags, PixelFormat.TRANSLUCENT);
                if (layout == 0) placePopup(lp, "ac");
                else if (layout == 1) lp.gravity = prefs.getInt(K_AC_EDGE, 0) == 1 ? Gravity.TOP : Gravity.BOTTOM;
                else lp.gravity = Gravity.TOP | Gravity.LEFT;
                lp.setTitle("PalisadeAaWidgetClimate");
                wm.addView(v, lp);
                acView = v;
                acLayoutShown = layout;
            }
            int csec = prefs.getInt(K_AC_SEC, AC_SEC_DEFAULT);
            if (acCtlOpen) h.postDelayed(hideAc, AC_CTL_MS);
            else if (csec > 0) h.postDelayed(hideAc, csec * 1000L);
        } catch (Throwable ignored) {
            acView = null;
        }
    }

    /** 보낸 명령 하나: 차가 알려 주는 값이 바뀌는지 봅니다. */
    private static final class AcSent {
        String name, word;
        int val;
        long at;
    }

    private AcSent acSent;
    private final java.util.HashMap<String, Runnable> acQueue = new java.util.HashMap<String, Runnable>();
    private final java.util.concurrent.ExecutorService acSender = java.util.concurrent.Executors.newSingleThreadExecutor();

    /** 1.5.1: 차가 알려 준 값이 보낸 값과 같은지. 아직 모르면 false. */
    static boolean climateMatches(VehicleState s, String name, int v) {
        if ("temp".equals(name)) {
            Double t = s.d("datcDrT");
            return t != null && Math.abs(t - (14 + v / 2.0)) < 0.26;
        }
        Integer mode = s.i("datcMode"), fan = s.i("datcFan"), x;
        if ("fan".equals(name)) return fan != null && fan == v;
        if ("off".equals(name)) return fan != null && fan == 0;
        if ("mode".equals(name)) return mode != null && mode == v;
        if ("defrost".equals(name)) return mode != null && (mode == 5 || mode == 6) == (v == 1);
        if ("intake".equals(name)) return (x = s.i("datcIntake")) != null && x == (v == 1 ? 1 : 2);
        if ("seatauto".equals(name)) return (x = s.i("seatAuto")) != null && x == v;
        x = s.i("ac".equals(name) ? "datcAc" : "datcAuto");
        return x != null && x == v;
    }

    /** 누른 값을 차가 실제로 바꿨는지 화면에 알립니다. 5초 안에 안 바뀌면 원래 값으로 돌리고 알립니다. */
    private void confirmClimate(VehicleState s) {
        AcSent a = acSent;
        if (a == null) return;
        long now = SystemClock.uptimeMillis();
        if (climateMatches(s, a.name, a.val)) {
            acSent = null;
            acWant.clear();
            say(a.word + " · 차에 적용됨", 3000);
        } else if (now - a.at > 5000) {
            acSent = null;
            acWant.clear();
            say(a.word + " · 차가 반응하지 않았습니다", 5000);
            h.removeCallbacks(hideAc);
            h.postDelayed(hideAc, 5000);
        }
    }

    private void say(String s, long ms) {
        acNow = s;
        acHl = null;
        acNowUntil = SystemClock.uptimeMillis() + ms;
    }

    /** 1.5.1: 조작 화면에서 누른 것. key = "temp+", "fan-", "mode3", "intake1", "auto", "ac", "defrost", "off", "close", "open". */
    private void climateAction(String key) {
        VehicleState s = state;
        if (s == null) return;
        if ("open".equals(key)) {
            openClimateControl();
            return;
        }
        if ("close".equals(key)) {
            h.removeCallbacks(hideAc);
            hideAc.run();
            return;
        }
        ClimatePanel.Data d = climateData(s);
        String name = key, word;
        int v;
        if (key.startsWith("temp")) {
            name = "temp";
            int cur = d.drT != null && d.drT >= 15 && d.drT <= 30 ? (int) Math.round((d.drT - 14) * 2) : -1;
            if (cur < 0) { // LO·HI 이거나 아직 모름: 끝에서 한 칸이 아니라 22도부터 맞춥니다
                v = 16;
            } else {
                v = Math.max(2, Math.min(32, cur + (key.endsWith("+") ? 1 : -1)));
            }
            word = "설정 온도 " + (14 + v / 2.0) + "°";
        } else if (key.startsWith("fan")) {
            name = "fan";
            int cur = d.fan == null || d.fan > 9 ? 5 : Math.max(1, d.fan);
            v = Math.max(2, Math.min(9, cur + (key.endsWith("+") ? 1 : -1)));
            word = "풍량 " + (v - 1) + "단";
        } else if (key.startsWith("mode")) {
            name = "mode";
            v = key.charAt(4) - '0';
            word = "바람 방향 " + VehicleState.modeName(v);
        } else if (key.startsWith("intake")) {
            name = "intake";
            v = key.charAt(6) - '0';
            word = v == 1 ? "내기" : "외기";
        } else if ("auto".equals(key)) {
            v = 1;
            word = "AUTO";
        } else if ("ac".equals(key)) {
            v = d.ac ? 0 : 1;
            word = "A/C " + (v == 1 ? "켜기" : "끄기");
        } else if ("defrost".equals(key)) {
            v = d.defrost ? 0 : 1;
            word = "앞유리 김서림 " + (v == 1 ? "켜기" : "끄기");
        } else if ("seatauto".equals(key)) {
            if (d.seatAuto == null) { // 차가 이 기능을 알려 준 적이 없으면 보내지 않습니다
                say("시트·핸들 자동 · 이 차에서 상태가 오지 않습니다", 4000);
                showClimate(s);
                return;
            }
            v = d.seatAuto ? 1 : 2;
            word = "시트·핸들 자동 " + (v == 2 ? "켜기" : "끄기");
        } else if ("off".equals(key)) {
            v = 0;
            word = "공조 끄기";
        } else {
            return;
        }
        setWant("off".equals(name) ? "fan" : name, v);
        AcSent a = new AcSent();
        a.name = name;
        a.word = word;
        a.val = v;
        a.at = SystemClock.uptimeMillis();
        acSent = a;
        say(word + " · 보내는 중", 6000);
        showClimate(s);
        sendClimate(a);
    }

    /** 온도·풍량을 빠르게 여러 번 누르면 마지막 값만 보냅니다 (0.3초). 순서는 누른 차례 그대로입니다. */
    private void sendClimate(final AcSent a) {
        Runnable old = acQueue.remove(a.name);
        if (old != null) h.removeCallbacks(old);
        Runnable r = new Runnable() {
            public void run() {
                acQueue.remove(a.name);
                acSender.execute(new Runnable() {
                    public void run() {
                        final String r = SettingsActivity.sendFor(47829, a.name + " " + a.val, 3000);
                        if (r != null && r.startsWith("보냄")) return;
                        h.post(new Runnable() {
                            public void run() {
                                if (acSent != a) return;
                                acSent = null;
                                acWant.clear();
                                say(a.word + " · 보내지 못했습니다 (" + r + ")", 6000);
                            }
                        });
                    }
                });
            }
        };
        acQueue.put(a.name, r);
        h.postDelayed(r, "temp".equals(a.name) || "fan".equals(a.name) ? 300 : 0);
    }

    /** 공조 팝업 크기는 작은 창 10번 자리 이름(mini10_size)에 저장합니다. */
    public static final int AC_POP_N = 10;

    private TextView acText(String s, float size, int color) {
        TextView t = new I18n.WText(this);
        t.setText(s);
        t.setTextColor(color);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.round(size));
        t.setSingleLine(true);
        int slack = Math.max(2, Math.round(size * 0.1f));
        t.setPadding(slack, 0, slack, 0);
        return t;
    }

    private TextView acChip(String s, float k) {
        TextView t = acText(s, 22 * k, 0xFF0F172A);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF38BDF8);
        bg.setCornerRadius(Math.round(10 * k));
        t.setBackgroundDrawable(bg);
        t.setPadding(Math.round(12 * k), Math.round(4 * k), Math.round(12 * k), Math.round(4 * k));
        return t;
    }

    private LinearLayout.LayoutParams acGap(float k) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.leftMargin = Math.round(14 * k);
        p.rightMargin = Math.round(14 * k);
        p.gravity = Gravity.CENTER_VERTICAL;
        return p;
    }

    private void removeCamPop() {
        removeMini(camMini);
        camView = null;
    }

    private void removeMini(Mini m) {
        if (m.view != null) {
            try {
                wm.removeView(m.view);
            } catch (Throwable ignored) {
            }
        }
        m.view = null;
        m.lp = null;
        m.keys = null;
        for (int k = 0; k < MINI_SLOTS; k++) {
            m.values[k] = null;
            m.labels[k] = null;
            m.cells[k] = null;
        }
    }

    private void renderMinis(VehicleState s, int full, boolean lowFuel, java.util.Set<String> hidden) {
        java.util.Set<String> unsup = s.unsupported();
        for (Mini m : minis) {
            if (m.view == null) continue;
            String[] ks = miniKeys(prefs, m.n);
            for (int k = 0; k < MINI_SLOTS; k++) {
                if (m.values[k] == null) continue;
                String v = s.big(ks[k], full);
                // 1.2.4: 이 차가 답하지 않는 항목(TPMS·확장 코드)은 작은 위젯에서 칸을 숨깁니다.
                boolean gone = v == null && unsup.contains(ks[k]);
                ((View) m.values[k].getParent()).setVisibility(gone ? View.GONE : View.VISIBLE);
                if (gone) continue;
                CharSequence cs = "camera".equals(ks[k]) ? CameraSign.cell(s) : null;
                if (cs != null) m.values[k].setText(cs);
                else m.values[k].setText(v == null ? "--" : v);
                boolean orange = ("battery".equals(ks[k]) && s.batteryLow()) || ("fuel".equals(ks[k]) && lowFuel)
                        || ("camera".equals(ks[k]) && s.cameraOver());
                m.values[k].setTextColor(orange ? 0xFFF59E0B : m.color);
                m.labels[k].setVisibility(hidden.contains("labels") || VehicleState.bigLabel(ks[k]).length() == 0 ? View.GONE : View.VISIBLE);
                if ("obdToggle".equals(ks[k])) styleObdToggle(m.values[k], s, m.values[k].getTextSize());
                if (VehicleState.isCtl(ks[k])) styleCtl(m.values[k], ks[k], s, m.values[k].getTextSize());
                if ("tpms".equals(ks[k])) styleTpms(m.values[k], s, m.values[k].getTextSize());
                boldRoom(m.values[k]);
                boldRoom(m.labels[k]);
            }
            fitMini(m);
        }
    }

    /**
     * 4.4 는 가짜 굵게로 그린 글자의 늘어난 폭을 재지 않습니다. 늘어나는 폭은 글자 수에 비례해서,
     * 글자가 크거나 값이 길수록 창이 글자보다 작아져 끝이 잘렸습니다 (1.2.5). 글자 수만큼 여유 폭을
     * 최소 폭으로 잡아 창 크기가 글자 크기를 따라가게 합니다.
     */
    private static void boldRoom(TextView t) {
        if (t == null || t.getVisibility() == View.GONE) return;
        CharSequence cs = t.getText();
        if (cs == null || cs.length() == 0) {
            t.setMinWidth(0);
            return;
        }
        float w = t.getPaint().measureText(cs.toString());
        int need = (int) Math.ceil(w + cs.length() * t.getTextSize() * 0.06f) + t.getPaddingLeft() + t.getPaddingRight();
        if (t.getMinWidth() != need) t.setMinWidth(need);
    }

    /**
     * 값이 길어지면("D" → "D2") 작은 창을 키웁니다. 재부팅 뒤 처음 만든 창은 짧은 값에 맞춰져 있고,
     * 4.4 에서는 글자만 길어져서는 창이 안 커져 오른쪽이 잘렸습니다 (실차 2026-12-08). 내용 폭을 재서
     * 창보다 크면 창 배치를 다시 요청합니다.
     */
    private void fitMini(Mini m) {
        View v = m.view;
        if (v == null || m.lp == null) return;
        // 창 크기를 내용에 맞춰 직접 정합니다. WRAP_CONTENT 에만 맡기면 4.4 에서 창이 처음 크기로 남아
        // 뷰는 넓어져도 창 밖으로 나간 부분이 잘렸습니다 (fitMini 첫 판은 뷰 폭과 비교해서 못 잡음).
        int spec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        v.measure(spec, spec);
        int w = v.getMeasuredWidth(), hh = v.getMeasuredHeight();
        if (w <= 0 || hh <= 0 || (w == m.lp.width && hh == m.lp.height)) return;
        m.lp.width = w;
        m.lp.height = hh;
        // 커진 창이 화면 오른쪽/아래로 나가면 4.4 가 창을 화면 끝에서 잘라 버립니다. 안쪽으로 당깁니다.
        DisplayMetrics dm = getResources().getDisplayMetrics();
        if (m.lp.x + w > dm.widthPixels) m.lp.x = Math.max(0, dm.widthPixels - w);
        if (m.lp.y + hh > dm.heightPixels) m.lp.y = Math.max(0, dm.heightPixels - hh);
        try {
            wm.updateViewLayout(v, m.lp);
        } catch (Throwable ignored) {
        }
    }

    private void removeWindow() {
        touching = false;
        h.removeCallbacks(hideAlert);
        hideAlert.run();
        h.removeCallbacks(hideAc);
        hideAc.run();
        h.removeCallbacks(hideTurn);
        hideTurn.run();
        h.removeCallbacks(hideMedia);
        hideMedia.run();
        if (!shown || root == null) {
            shown = false;
            if (clusterRight != null) {
                try {
                    wm.removeView(clusterRight);
                } catch (Throwable ignored) {
                }
                clusterRight = null;
            }
            for (Mini m : minis) removeMini(m);
            removeCamPop();
            return;
        }
        try {
            wm.removeView(root);
        } catch (Throwable ignored) {
        }
        if (clusterRight != null) {
            try {
                wm.removeView(clusterRight);
            } catch (Throwable ignored) {
            }
        }
        shown = false;
        root = null;
        cluster = null;
        clusterRight = null;
        restoreBtn = null;
        for (Mini m : minis) removeMini(m);
        removeCamPop();
    }

    private void render() {
        try { // 1.2.6 개인빌드: 값이 나온 항목 기억 (allsig=1 일 때만)
            SettingsActivity.noteSeen(prefs, state);
        } catch (Throwable ignored) {
        }
        if (!shown || root == null) return;
        VehicleState s = state;
        if (root == restoreBtn && restoreBtn != null) {
            renderMinis(s, prefs.getInt(K_FUEL_FULL, 0), false, hiddenItems(prefs));
            return;
        }
        if (root == cluster && cluster != null) {
            int full = prefs.getInt(K_FUEL_FULL, 0);
            for (int i = 0; i < cluster.grid.length; i++) cluster.grid[i] = ClusterView.cell(prefs, i);
            if (clusterRight != null) {
                for (int i = 0; i < clusterRight.grid.length; i++) clusterRight.grid[i] = ClusterView.cell(prefs, i);
                clusterRight.set(s, full, VehicleState.nowPlaying, s.warnings());
            }
            java.util.Set<String> hid = hiddenItems(prefs);
            List<String> w = hid.contains("warn") ? new java.util.ArrayList<String>() : s.warnings();
            cluster.set(s, full, VehicleState.nowPlaying, w);
            renderMinis(s, full, false, hid);
            return;
        }
        boolean fresh = s.isFresh(System.currentTimeMillis());
        boolean compact = prefs.getBoolean(K_COMPACT, false);
        java.util.Set<String> hidden = hiddenItems(prefs);
        List<String> w = hidden.contains("warn") ? new java.util.ArrayList<String>() : s.warnings();
        if (hidden.contains("urea")) w.remove(VehicleState.UREA_WARN);
        if (hidden.contains("dpfWarn")) w.remove(VehicleState.DPF_WARN);
        boolean dpfSoon = dpfLearnAndCheck(s, fresh);
        if (dpfSoon && prefs.getBoolean(K_DPF_SOON_WARN, true) && !hidden.contains("warn") && !w.contains(DPF_SOON_WARN)) w.add(DPF_SOON_WARN);
        // 새로 생긴 경고는 화면 가운데에 5초 동안 크게 띄웁니다 (경고 줄을 꺼도 팝업은 따로 켜고 끕니다).
        if (fresh) {
            List<String> all = s.warnings();
            if (hidden.contains("urea")) all.remove(VehicleState.UREA_WARN);
            if (hidden.contains("dpfWarn")) all.remove(VehicleState.DPF_WARN);
            if (dpfSoon && prefs.getBoolean(K_DPF_SOON_POP, true) && !all.contains(DPF_SOON_WARN)) all.add(DPF_SOON_WARN);
            List<String> fresh1 = new java.util.ArrayList<String>();
            for (String x : all) if (!lastWarnings.contains(x)) fresh1.add(x);
            lastWarnings.clear();
            lastWarnings.addAll(all);
            if (!fresh1.isEmpty() && !hidden.contains("alertPopup")) showAlert(fresh1);
        }
        int full = prefs.getInt(K_FUEL_FULL, 0);
        // 가득 값 자동: 지금 주행가능거리가 저장한 최대치보다 크면 그것을 새 최대치(100%)로 삼습니다 (사용자 요청 2026-12-03).
        Integer nowRange = fresh ? s.rangeKm() : null;
        if (nowRange != null && nowRange > full) {
            full = nowRange;
            prefs.edit().putInt(K_FUEL_FULL, full).apply();
        }
        float fr = s.fuelFraction(full);
        boolean lowFuel = s.warnings().contains("연료 부족") || (fr >= 0 && fr < 0.15f);
        // 설정에서 고른 줄대로 나눕니다 (1 = 큰 글씨, 2·3 = 작은 글씨, 0 = 끔).
        List<String> l1 = new java.util.ArrayList<String>(), l2 = new java.util.ArrayList<String>(), l3 = new java.util.ArrayList<String>(),
                l4 = new java.util.ArrayList<String>(), l5 = new java.util.ArrayList<String>();
        // 페이지: 2장 이상이면 지금 페이지에 넣은 항목만 보여 줍니다 (경고는 모든 페이지에).
        int pages = pageCount(prefs), page = curPage(prefs);
        for (String[] it : VehicleState.VALUES) {
            if (!bigValues.containsKey(it[0])) continue; // 1.2.6: 창을 만든 뒤 설정에서 늘어난 항목은 다음 창부터
            if (pages > 1 && pageOf(prefs, it[0]) != page) continue;
            if ("camera".equals(it[0]) && camPopOn()) continue; // 단속 팝업을 켜면 큰 위젯에는 안 그림
            int ln = lineOf(prefs, it[0]);
            (ln == 1 ? l1 : ln == 2 ? l2 : ln == 3 ? l3 : ln == 4 ? l4 : ln == 5 ? l5 : new java.util.ArrayList<String>()).add(it[0]);
        }
        sortByOrder(prefs, l1);
        sortByOrder(prefs, l2);
        sortByOrder(prefs, l3);
        sortByOrder(prefs, l4);
        sortByOrder(prefs, l5);
        boolean capsule = theme.oneRow && !tallMode && capsuleFits(s, full, l1);
        // 큰 글씨 줄: 값이 있는 칸만, 한 줄에 perLine 칸씩.
        List<String> bigShown = new java.util.ArrayList<String>();
        for (String k : l1) {
            String v = s.big(k, full);
            if (v == null) continue;
            bigShown.add(k);
            TextView tv = bigValues.get(k);
            CharSequence cs = "camera".equals(k) ? CameraSign.cell(s) : null;
            if (cs != null) tv.setText(cs);
            else tv.setText(v);
            if (!capsule && rings.get(k) == null) fitCell(tv, cs != null ? v + "  " : v, 30 * fz(1));
            boolean orange = ("battery".equals(k) && s.batteryLow()) || ("fuel".equals(k) && lowFuel)
                    || ("camera".equals(k) && s.cameraOver());
            tv.setTextColor(orange ? 0xFFF59E0B : mainColor);
            if ("obdToggle".equals(k)) styleObdToggle(tv, s, ctlPx(22, 1));
            if (VehicleState.isCtl(k)) styleCtl(tv, k, s, ctlPx(22, 1));
            if ("tpms".equals(k)) styleTpms(tv, s, ctlPx(22, 1));
            RingView rv = rings.get(k);
            if (rv != null) {
                rv.set(Theme.ringFraction(k, v, fr), orange ? 0xFFF59E0B : ringColor(k));
                fitRing(tv, v, 26 * fz(1));
            }
        }
        String flow = capsule + bigShown.toString();
        if (!flow.equals(bigFlow)) { // 바뀔 때만 다시 놓습니다
            bigFlow = flow;
            for (View cv : bigCells.values()) {
                if (cv.getParent() != null) ((android.view.ViewGroup) cv.getParent()).removeView(cv);
            }
            bigBox.removeAllViews();
            LinearLayout r = null;
            int per = capsule ? 99 : perLine;
            for (int k = 0; k < bigShown.size(); k++) {
                if (capsule && k > 0) { // 캡슐: 칸 사이 세로 줄
                    View dv = new View(this);
                    dv.setBackgroundColor(0x33FFFFFF);
                    LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(Math.max(1, px(1)), px(40 * fs(1)));
                    dp.gravity = Gravity.CENTER_VERTICAL;
                    r.addView(dv, dp);
                }
                if (k % per == 0) {
                    r = new LinearLayout(this);
                    r.setOrientation(LinearLayout.HORIZONTAL);
                    r.setGravity(tallMode && !theme.digital ? Gravity.CENTER : Gravity.CENTER_HORIZONTAL);
                    if (k > 0) r.setPadding(0, px(6), 0, 0);
                    bigBox.addView(r, rowParams());
                }
                LinearLayout.LayoutParams lp = capsule ? cellParams()
                        : new LinearLayout.LayoutParams(cellW, LinearLayout.LayoutParams.WRAP_CONTENT);
                if (theme.cells == Theme.CELL_TILE) {
                    lp.leftMargin = px(4);
                    lp.rightMargin = px(4);
                } else if (theme.cells == Theme.CELL_RING) {
                    lp.leftMargin = px(6);
                    lp.rightMargin = px(6);
                }
                r.addView(bigCells.get(bigShown.get(k)), lp);
            }
        }
        weigh(bigBox, bigShown.size(), perLine);
        bigBox.setVisibility(bigShown.isEmpty() ? View.GONE : View.VISIBLE);

        fuelBar.setVisibility(fr < 0 || hidden.contains("fuelBar") || page != 1 ? View.GONE : View.VISIBLE);
        pager.setVisibility(pages > 1 ? View.VISIBLE : View.GONE);
        if (pages > 1) {
            StringBuilder dots = new StringBuilder(page + " / " + pages + "  ");
            for (int k = 1; k <= pages; k++) dots.append(k == page ? "●" : "○");
            pageLabel.setText(dots.toString());
        }
        int acc = accentFor(s);
        fuelBar.set(fr < 0 ? 0f : fr, lowFuel ? 0xFFF59E0B : acc);
        if (theme.digital) digitalPaint(s, bigShown, fr, acc);
        String d = s.lineText(l2, full);
        detail.setText(d);
        String ex = s.lineText(l3, full);
        extra.setText(ex);
        // 둘째·셋째 줄: 값이 있는 항목만 칸으로 (수치 위, 이름 아래)
        flow2 = fillLine(s, full, l2, smallValues, smallCells2, line2Box, flow2, 2);
        flow3 = fillLine(s, full, l3, smallValues3, smallCells3, line3Box, flow3, 3);
        flow4 = fillLine(s, full, l4, smallValues4, smallCells4, line4Box, flow4, 3);
        flow5 = fillLine(s, full, l5, smallValues5, smallCells5, line5Box, flow5, 3);
        warn.setText(join(w));
        warn.setVisibility(w.isEmpty() ? View.GONE : View.VISIBLE);

        // 작게 보기: 큰 글씨 줄에 고른 값을 글자로, 그다음 첫 경고.
        List<String> cp = new java.util.ArrayList<String>();
        for (String k : l1) {
            String t = s.small(k, full);
            if (t != null) cp.add(t);
        }
        if (!w.isEmpty()) cp.add("⚠ " + w.get(0));
        String c = cp.isEmpty() ? (d.length() > 0 ? d : "차량 상태") : VehicleState.lines(cp);
        compactLine.setText(c);

        for (TextView l : cellLabels) l.setVisibility(hidden.contains("labels") ? View.GONE : View.VISIBLE);
        renderMinis(s, full, lowFuel, hidden);
        dpfVoice(s, fresh, hidden);
        // 미디어 줄(곡 정보·재생 버튼)은 뺐습니다: 이 헤드유닛에서 안드로이드 오토 음악은 곡 정보를 넘기지 않고
        // 미디어 키도 받지 않았습니다 (실차, 2026-12-03).

        compactLine.setVisibility(compact ? View.VISIBLE : View.GONE);
        fullBox.setVisibility(compact ? View.GONE : View.VISIBLE);
        if (fresh) {
            status.setVisibility(View.GONE);
        } else {
            status.setVisibility(View.VISIBLE);
            status.setText("차량 정보 연결 중… (수집기 확인)");
        }
        grip.setVisibility(compact ? View.GONE : View.VISIBLE);
        if (tuning || touching) return;
        int target = compact ? 0 : targetHeight();
        if (tallMode && target > 0) {
            List<List<String>> lines = new java.util.ArrayList<List<String>>();
            lines.add(bigShown);
            StringBuilder sig = new StringBuilder(target + "|" + w + fresh + fuelBar.getVisibility() + pages + bigShown);
            for (List<String> l : java.util.Arrays.asList(l2, l3, l4, l5)) {
                List<String> on = new java.util.ArrayList<String>();
                for (String k : l) if (s.big(k, full) != null) on.add(k);
                lines.add(on);
                sig.append(on);
            }
            if (!sig.toString().equals(tuneSig)) {
                tune(s, full, lines, sig.toString(), target);
                return;
            }
        }
        int wantH = tallMode && target > 0 ? windowHeight(target) : WindowManager.LayoutParams.WRAP_CONTENT;
        if (winParams.height != wantH) {
            winParams.height = wantH;
            try {
                wm.updateViewLayout(root, winParams);
            } catch (Throwable ignored) {
            }
        }
    }

    /** 캡슐 테마: 한 줄로 놓아도 미디어 칸 폭 안에 들어가는지. 넘으면 다른 테마처럼 칸으로 나눕니다. */
    private boolean capsuleFits(VehicleState s, int full, List<String> keys) {
        float sum = boxPadH;
        for (String k : keys) {
            String v = s.big(k, full);
            if (v == null) continue;
            android.graphics.Paint p = new android.graphics.Paint(bigValues.get(k).getPaint());
            p.setTextSize(px(30 * fs(1)));
            float cw = p.measureText(I18n.tw(v));
            p.setTextSize(px(14 * fs(1)));
            sum += Math.max(cw, p.measureText(I18n.tw(VehicleState.bigLabel(k)))) * 1.06f + px(26);
        }
        return sum <= mediaWidth();
    }

    /** ◀ / ▶ 단추. 누르면 앞·뒤 페이지로 (끝에서는 처음/마지막으로 돌아갑니다). */
    private TextView pageButton(String t, final int step) {
        TextView b = text(20 * fs(3), mainColor, true);
        b.setText(t);
        b.setGravity(Gravity.CENTER);
        b.setPadding(px(18), px(4), px(18), px(4));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x33FFFFFF);
        g.setCornerRadius(px(14));
        b.setBackgroundDrawable(g);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int n = pageCount(prefs);
                int cur = curPage(prefs);
                int nx = ((cur - 1 + step) % n + n) % n + 1;
                prefs.edit().putInt(K_CUR_PAGE, nx).commit();
                render();
            }
        });
        return b;
    }

    private String fillLine(VehicleState s, int full, List<String> keys, java.util.Map<String, TextView> values,
                            java.util.Map<String, View> cells, LinearLayout box, String old, int line) {
        List<String> shown = new java.util.ArrayList<String>();
        for (String k : keys) {
            String v = s.big(k, full);
            if (v == null) continue;
            shown.add(k);
            TextView tv = values.get(k);
            CharSequence cs = "camera".equals(k) ? CameraSign.cell(s) : null;
            if (cs != null) tv.setText(cs);
            else tv.setText(v);
            fitCell(tv, cs != null ? v + "  " : v, 21 * fz(line));
            if ("camera".equals(k)) tv.setTextColor(s.cameraOver() ? 0xFFF59E0B : mainColor);
            if ("obdToggle".equals(k)) styleObdToggle(tv, s, ctlPx(18, line));
            if (VehicleState.isCtl(k)) styleCtl(tv, k, s, ctlPx(18, line));
            if ("tpms".equals(k)) styleTpms(tv, s, ctlPx(18, line));
        }
        String f = layoutCells(box, shown, cells, old);
        weigh(box, shown.size(), perLine);
        box.setVisibility(shown.isEmpty() ? View.GONE : View.VISIBLE);
        return f;
    }

    /** 누른 뒤 수집기 값이 바뀔 때까지(최대 4초) 버튼에 먼저 보여 줄 상태. */
    private Boolean obdWantOff;
    private long obdWantAt;

    /**
     * 위젯 칸의 OBD 연결 버튼 (1.0.4): 켜짐 = 초록 칸, 꺼짐 = 회색 칸. 누르면 수집기에 끄기/켜기를 보냅니다
     * (설정 → 고급의 "OBD 연결" 과 같음). 차에는 아무것도 보내지 않습니다.
     */
    /** 1.2.9 개인빌드 제어 버튼: 켜짐/꺼짐은 마지막으로 보낸 값 (차가 알려 주는 값이 없는 것들). */
    static final java.util.Map<String, Boolean> ctlOn = new java.util.HashMap<String, Boolean>();
    static long ctlFlashUntil;
    static String ctlFlashKey;

    /** 1.3.0: TPMS cell drawn as the car seen from above with each wheel's pressure. */
    private void styleTpms(TextView tv, VehicleState s, float textPx) {
        Double a = s.d("obdTpFl"), b = s.d("obdTpFr"), c = s.d("obdTpRl"), e = s.d("obdTpRr");
        if (a == null || b == null || c == null || e == null) return;
        tv.setText("");
        tv.setBackgroundDrawable(new TpmsDrawable(new double[]{a, b, c, e}, textPx, tv.getCurrentTextColor()));
        tv.setMinWidth(Math.round(textPx * 7.6f));
        tv.setMinHeight(Math.round(textPx * 4.3f));
        tv.setPadding(0, 0, 0, 0);
    }

    private void styleCtl(final TextView tv, final String k, VehicleState s, float textPx) {
        boolean seat = "c_seatDrv".equals(k) || "c_seatAst".equals(k);
        boolean temp = "c_tempDn".equals(k) || "c_tempUp".equals(k);
        boolean on;
        String txt = s.ctlText(k);
        if (seat) on = !txt.endsWith("꺼짐");
        else if (temp) on = false;
        else on = Boolean.TRUE.equals(ctlOn.get(k));
        if (temp) txt = txt + "  " + (14 + prefs.getInt("ctlTempCode", 16) / 2.0) + "°";
        else if (!seat) txt = (on ? "● " : "○ ") + txt;
        boolean flash = k.equals(ctlFlashKey) && SystemClock.uptimeMillis() < ctlFlashUntil;
        tv.setText(txt);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx);
        tv.setTextColor(on ? 0xFFFCD34D : 0xFFCBD5E1);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(flash ? 0xE6F59E0B : on ? 0xE6713F12 : 0xE61E293B);
        bg.setCornerRadius(px(12));
        bg.setStroke(Math.max(2, px(2)), on ? 0xFFF59E0B : 0xFF475569);
        tv.setBackgroundDrawable(bg);
        tv.setPadding(px(14), px(10), px(14), px(10));
        tv.setGravity(Gravity.CENTER);
        if (tv.isClickable()) return;
        tv.setClickable(true);
        tv.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                VehicleState cur = state;
                String cmd;
                if ("c_seatDrv".equals(k)) cmd = "seatdrv " + cur.nextSeat(k);
                else if ("c_seatAst".equals(k)) cmd = "seatast " + cur.nextSeat(k);
                else if ("c_tempDn".equals(k) || "c_tempUp".equals(k)) {
                    int c = prefs.getInt("ctlTempCode", 16) + ("c_tempUp".equals(k) ? 1 : -1);
                    c = Math.max(2, Math.min(32, c));
                    prefs.edit().putInt("ctlTempCode", c).apply();
                    cmd = "temp " + c;
                } else {
                    boolean want = !Boolean.TRUE.equals(ctlOn.get(k));
                    ctlOn.put(k, want);
                    String name = k.substring(2);
                    cmd = "c_hazard".equals(k) ? (want ? "hazard 0 1" : "hazard 0 2") : name + (want ? " 1" : " 0");
                }
                ctlFlashKey = k;
                ctlFlashUntil = SystemClock.uptimeMillis() + 600;
                // 1.3.0: 공조 계열 버튼은 공조 팝업을 바로 띄워 무엇을 바꿨는지 보여 줌
                String now = null, hlk = null;
                if ("c_seatDrv".equals(k) || "c_seatAst".equals(k)) {
                    int st = Integer.parseInt(cmd.substring(cmd.indexOf(' ') + 1));
                    boolean drv = "c_seatDrv".equals(k);
                    now = (drv ? "운전석" : "조수석") + " 시트 " + seatWord(st);
                    hlk = drv ? "seatDrv" : "seatAst";
                } else if ("c_tempDn".equals(k) || "c_tempUp".equals(k)) {
                    now = "설정 온도 " + (14 + prefs.getInt("ctlTempCode", 16) / 2.0) + "°";
                    hlk = "temp";
                } else if (!"c_hazard".equals(k)) {
                    boolean onNow = Boolean.TRUE.equals(ctlOn.get(k));
                    String nm = "c_ac".equals(k) ? "에어컨" : "c_htrstr".equals(k) ? "핸들 열선" : "c_defrost".equals(k) ? "김서림" : k.substring(2);
                    now = nm + (onNow ? " 켬" : " 끔");
                    hlk = k.substring(2);
                }
                if (now != null && prefs.getBoolean(K_AC_POP, true) && cur != null) {
                    acNow = now;
                    acHl = hlk;
                    acNowUntil = SystemClock.uptimeMillis() + 6000;
                    showClimate(cur);
                }
                render();
                final String fcmd = cmd;
                new Thread(new Runnable() {
                    public void run() {
                        SettingsActivity.sendFor(47829, fcmd, 3000);
                    }
                }).start();
            }
        });
    }

    private void styleObdToggle(final TextView tv, VehicleState s, float textPx) {
        boolean off = s.obdDisabled();
        if (obdWantOff != null) {
            if (obdWantOff == off || SystemClock.uptimeMillis() - obdWantAt > 4000L) obdWantOff = null;
            else off = obdWantOff;
        }
        tv.setText(off ? "○ OBD 꺼짐" : "● OBD 켜짐");
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx);
        tv.setTextColor(off ? 0xFF94A3B8 : 0xFF4ADE80);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(off ? 0xE61E293B : 0xE614532D);
        bg.setCornerRadius(px(12));
        bg.setStroke(Math.max(2, px(2)), off ? 0xFF475569 : 0xFF22C55E);
        tv.setBackgroundDrawable(bg);
        tv.setPadding(px(14), px(10), px(14), px(10));
        tv.setGravity(Gravity.CENTER);
        tv.setTag(off ? "off" : "on");
        if (tv.isClickable()) return;
        tv.setClickable(true);
        tv.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final boolean turnOff = !"off".equals(tv.getTag());
                obdWantOff = turnOff;
                obdWantAt = SystemClock.uptimeMillis();
                tv.setTag(turnOff ? "off" : "on");
                render();
                new Thread(new Runnable() {
                    public void run() {
                        SettingsActivity.send(SettingsActivity.OBD_SLEEP_PORT, turnOff ? "D" : "E");
                    }
                }).start();
            }
        });
    }

    /** 링 안에 값이 들어가게 글자를 줄입니다 (고리 안쪽 폭의 약 70%). */
    private void fitRing(TextView tv, String v, float designSize) {
        float base = px(designSize), inner = ringSize() * 0.70f;
        android.graphics.Paint p = new android.graphics.Paint(tv.getPaint());
        p.setTextSize(base);
        float w = p.measureText(v);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, w > inner ? base * inner / w : base);
    }

    /** 링 게이지 색: 연료 파랑, 배터리 초록, 요소수 보라, 냉각수·rpm 주황 */
    private int ringColor(String k) {
        if ("battery".equals(k)) return 0xFF34D399;
        if ("ureaLvl".equals(k)) return 0xFFA78BFA;
        if ("coolant".equals(k) || "rpm".equals(k)) return 0xFFF59E0B;
        return theme.accent;
    }

    /** 설정에서 끈 항목 키 목록 */
    public static final String K_LINE_PREFIX = "line_"; // line_range 등: 0 끔, 1 큰 글씨 줄, 2 둘째 줄, 3 셋째 줄
    public static final String K_ORDER_PREFIX = "ord_"; // ord_range 등: 같은 줄 안에서의 표시 순서 (없으면 VALUES 순서). 드래그로 바뀜

    public static final String K_WIDTH_PCT = "widthPct";   // 위젯 폭: 화면 폭의 % (0 = 내용만큼)
    public static final int WIDTH_DEFAULT = 33;            // 처음 값: 안드로이드 오토 넓은 화면의 미디어 칸 폭쯤
    public static final String K_HEIGHT_PCT = "heightPct"; // 위젯 높이: 화면 높이의 % (0 = 내용만큼, 100 = 화면 아래 끝까지)
    public static final int HEIGHT_MIN = 20;
    private static final int GRIP_ZONE = 44;               // 아래 끝에서 이만큼(화면 px)이 늘리기 손잡이
    public static final String K_PAGES = "pages";          // 위젯 페이지 수 1~3
    public static final String K_PAGE_PREFIX = "page_";    // page_range 등: 그 항목이 나올 페이지 (1~3)
    public static final String K_CUR_PAGE = "curPage";     // 지금 보고 있는 페이지
    public static final int MAX_PAGES = 3;

    static int pageCount(SharedPreferences p) {
        return Math.max(1, Math.min(MAX_PAGES, p.getInt(K_PAGES, 1)));
    }

    /** 항목이 나올 페이지. 페이지 수를 줄여 없어진 페이지에 있던 항목은 1페이지에 나옵니다. */
    static int pageOf(SharedPreferences p, String key) {
        int v = p.getInt(K_PAGE_PREFIX + key, 1);
        return v >= 1 && v <= pageCount(p) ? v : 1;
    }

    static int curPage(SharedPreferences p) {
        int v = p.getInt(K_CUR_PAGE, 1);
        return v >= 1 && v <= pageCount(p) ? v : 1;
    }

    /** 값이 나올 줄. 예전 켜기/끄기 설정(show_키)이 있으면 그것을 따릅니다. */
    static int lineOf(SharedPreferences p, String key) {
        if (p.contains(K_LINE_PREFIX + key)) return p.getInt(K_LINE_PREFIX + key, 0);
        int def = VehicleState.defaultLine(key);
        if (p.contains(K_SHOW_PREFIX + key)) {
            if (!p.getBoolean(K_SHOW_PREFIX + key, false)) return 0;
            return def > 0 ? def : 3; // 예전에 켠 추가 항목은 셋째 줄
        }
        return def;
    }

    /** 같은 줄 안에서의 표시 순서값. 드래그로 바꾼 적 없으면 VALUES 자리순서. */
    static int orderOf(SharedPreferences p, String key) {
        if (p.contains(K_ORDER_PREFIX + key)) return p.getInt(K_ORDER_PREFIX + key, 0);
        return VehicleState.valueIndex(key);
    }

    /** 한 줄의 키 목록을 저장된 순서대로 안정 정렬합니다. */
    static void sortByOrder(final SharedPreferences p, List<String> keys) {
        java.util.Collections.sort(keys, new java.util.Comparator<String>() {
            public int compare(String a, String b) {
                int x = orderOf(p, a), y = orderOf(p, b);
                return x < y ? -1 : x > y ? 1 : 0;
            }
        });
    }

    static java.util.Set<String> hiddenItems(SharedPreferences p) {
        java.util.Set<String> h = new java.util.HashSet<String>();
        for (String[] it : VehicleState.ITEMS) {
            if (!p.getBoolean(K_SHOW_PREFIX + it[0], "on".equals(it[2]))) h.add(it[0]);
        }
        return h;
    }

    static String join(List<String> w) {
        List<String> parts = new java.util.ArrayList<String>();
        for (String x : w) parts.add("⚠ " + x);
        return VehicleState.lines(parts);
    }
}
