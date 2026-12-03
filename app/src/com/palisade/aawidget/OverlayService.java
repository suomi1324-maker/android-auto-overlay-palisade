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
    public static final String K_MODE = "mode";       // "aa" | "always" | "off"
    public static final String K_CORNER = "corner";   // 0 왼쪽 위, 1 오른쪽 위, 2 왼쪽 아래, 3 오른쪽 아래
    public static final String K_COMPACT = "compact";
    public static final String K_ALPHA = "alpha";     // 배경 불투명도 0~100 (0 = 완전 투명)
    public static final String K_TEXT_COLOR = "textColor"; // TEXT_COLORS 번호
    public static final String K_BG_COLOR = "bgColor";     // BG_COLORS 번호
    public static final String K_SIZE_LOCK = "sizeLock";   // true 면 창 오른쪽 아래 손잡이로 크기를 못 바꿈
    public static final int SIZE_MIN = 40, SIZE_MAX = 250;
    public static final String[] TEXT_COLOR_NAMES = {"흰색", "노랑", "하늘", "초록", "주황", "검정"};
    public static final int[] TEXT_COLORS = {0xFFFFFFFF, 0xFFFDE047, 0xFF7DD3FC, 0xFF86EFAC, 0xFFFDBA74, 0xFF111111};
    public static final String[] BG_COLOR_NAMES = {"남색", "검정", "회색", "흰색", "파랑", "초록"};
    public static final int[] BG_COLORS = {0x080E18, 0x000000, 0x374151, 0xF8FAFC, 0x1E3A8A, 0x14532D};
    // 가득 주유 뒤 사용자가 저장한 주행가능거리 km (0 = 아직 없음). 예전 "fuelFull"(게이지 단계)은 연료량이 아니어서 버립니다.
    public static final String K_FUEL_FULL = "fuelFullRange";
    public static final String K_SIZE = "size";       // 창 크기 % (60~140, 글자·여백이 함께 커지고 작아짐)
    public static final String K_POS_X = "posX";     // 끌어서 옮긴 위치 (왼쪽 위 기준 px, -1 = 모서리 설정 사용)
    public static final String K_POS_Y = "posY";
    public static final String K_SHOW_PREFIX = "show_"; // show_range 등: false 면 상태 창에서 숨김
    public static final String ACTION_PREVIEW = "com.palisade.aawidget.PREVIEW";
    public static final String ACTION_REFRESH = "com.palisade.aawidget.REFRESH";

    static final String[] AA_PREFIXES = {"com.google.android.projection", "com.google.android.gms.car"};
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
    private FuelBar fuelBar;
    /** 큰 글씨 줄: 고른 값마다 칸 하나 (값, 아래 이름). 한 줄에 3칸씩 bigBox 안의 가로줄에 놓습니다. */
    private LinearLayout bigBox;
    private final java.util.Map<String, TextView> bigValues = new java.util.HashMap<String, TextView>();
    private final java.util.Map<String, View> bigCells = new java.util.LinkedHashMap<String, View>();
    private String bigFlow;
    private final java.util.List<TextView> cellLabels = new java.util.ArrayList<TextView>();

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        startInForeground();
        h.post(tick);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_PREVIEW.equals(intent.getAction())) {
            previewUntil = SystemClock.uptimeMillis() + 15000L;
        }
        if (intent != null && (ACTION_REFRESH.equals(intent.getAction()) || ACTION_PREVIEW.equals(intent.getAction()))) {
            removeWindow(); // 위치·크기 설정을 다시 적용
        }
        h.removeCallbacks(tick);
        h.post(tick);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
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
                .setContentText("안드로이드 오토 상태 창 실행 중")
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
            h.postDelayed(this, 1000L);
        }
    };

    private void step() {
        String mode = prefs.getString(K_MODE, "aa");
        topPackage = topPackage();
        boolean preview = SystemClock.uptimeMillis() < previewUntil;
        boolean want = preview || "always".equals(mode) || ("aa".equals(mode) && isAndroidAuto(topPackage));
        if (!want) {
            removeWindow();
            return;
        }
        fetchAsync();
        if (!shown) addWindow();
        render();
    }

    static boolean isAndroidAuto(String pkg) {
        if (pkg == null) return false;
        for (String p : AA_PREFIXES) if (pkg.startsWith(p)) return true;
        return false;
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
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(sizePx));
        t.setTextColor(color);
        t.setSingleLine(true);
        // 배경이 옅으면 지도 위에서도 읽히게 글자에 그림자를 줍니다.
        if (textShadow) t.setShadowLayer(Math.max(2, px(3)), 0, Math.max(1, px(1)), mainColor == 0xFF111111 ? 0xCCFFFFFF : 0xE6000000);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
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

    private LinearLayout cell(TextView value, String label) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.addView(value);
        TextView l = text(14, labelColor, false);
        l.setText(label);
        c.addView(l);
        cellLabels.add(l);
        return c;
    }

    private void buildViews() {
        cellLabels.clear();
        int alpha = Math.max(0, Math.min(100, prefs.getInt(K_ALPHA, 80)));
        mainColor = TEXT_COLORS[Math.max(0, Math.min(TEXT_COLORS.length - 1, prefs.getInt(K_TEXT_COLOR, 0)))];
        subColor = (mainColor & 0x00FFFFFF) | 0xCC000000;   // 작은 글씨는 조금 옅게
        labelColor = (mainColor & 0x00FFFFFF) | 0x99000000;
        textShadow = alpha < 50;
        int bgRgb = BG_COLORS[Math.max(0, Math.min(BG_COLORS.length - 1, prefs.getInt(K_BG_COLOR, 0)))];
        LinearLayout box = new FitBox(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(20), px(12), px(20), px(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(((alpha * 255 / 100) << 24) | bgRgb);
        bg.setCornerRadius(px(20));
        // 완전 투명이면 테두리도 없앱니다.
        if (alpha > 0) bg.setStroke(Math.max(1, px(2)), 0x6638BDF8);
        box.setBackgroundDrawable(bg);

        compactLine = text(22, mainColor, true);
        // 화면보다 길면 자르지 않고 두 줄로 접습니다.
        compactLine.setSingleLine(false);
        compactLine.setMaxLines(4);
        box.addView(compactLine);

        fullBox = new LinearLayout(this);
        fullBox.setOrientation(LinearLayout.VERTICAL);
        bigValues.clear();
        bigCells.clear();
        bigFlow = null;
        for (String[] it : VehicleState.VALUES) {
            TextView v = text(30, mainColor, true);
            bigValues.put(it[0], v);
            bigCells.put(it[0], cell(v, it[2]));
        }
        bigBox = new LinearLayout(this);
        bigBox.setOrientation(LinearLayout.VERTICAL);
        fullBox.addView(bigBox);
        // 연료 게이지 막대
        fuelBar = new FuelBar(this);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(10));
        bp.topMargin = px(8);
        fullBox.addView(fuelBar, bp);
        detail = text(18, subColor, false);
        wrap(detail);
        detail.setGravity(Gravity.CENTER_HORIZONTAL);
        detail.setPadding(0, px(6), 0, 0);
        fullBox.addView(detail);
        extra = text(18, subColor, false);
        extra.setGravity(Gravity.CENTER_HORIZONTAL);
        wrap(extra);
        fullBox.addView(extra);
        warn = text(18, 0xFFF59E0B, true);
        wrap(warn);
        warn.setGravity(Gravity.CENTER_HORIZONTAL);
        fullBox.addView(warn);
        box.addView(fullBox);


        status = text(15, labelColor, false);
        status.setGravity(Gravity.CENTER_HORIZONTAL);
        box.addView(status);

        // 오른쪽 아래 손잡이: 끌어서 창 크기를 바꿉니다. 설정에서 크기를 잠그면 숨깁니다.
        if (!prefs.getBoolean(K_SIZE_LOCK, false)) {
            final TextView grip = text(20, labelColor, true);
            grip.setText("◢");
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            glp.gravity = Gravity.RIGHT;
            grip.setPadding(px(16), 0, 0, 0);
            box.addView(grip, glp);
            attachResize(grip);
        }

        // 누르면 작게/크게, 길게 누르면 설정 화면
        box.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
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
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        // 시스템이 창을 화면 안쪽만큼 잘라 좁히지 않게 합니다. 화면 안에 두는 일은 fitWindow가 합니다.
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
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
            TextView icon = new TextView(this);
            icon.setText("⚠");
            icon.setTextColor(0xFFFACC15);
            icon.setIncludeFontPadding(false);
            icon.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.round(Math.max(250, 450 - 90 * (warnings.size() - 1)) * k)); // 경고가 여럿이면 화면에 들어가게 줄임
            icon.setGravity(Gravity.CENTER);
            v.addView(icon);
            for (String x : warnings) {
                TextView t = new TextView(this);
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
            lp.gravity = Gravity.CENTER;
            lp.setTitle("PalisadeAaWidgetAlert");
            wm.addView(v, lp);
            alertView = v;
            h.postDelayed(hideAlert, 5000);
        } catch (Throwable ignored) {
            alertView = null;
        }
    }
    private int mainColor = 0xFFFFFFFF, subColor = 0xCCFFFFFF, labelColor = 0x99FFFFFF;
    private boolean textShadow;

    /** 손잡이를 끌면 크기(%)를 보여 주고, 놓으면 그 크기로 창을 다시 만듭니다. */
    private void attachResize(final TextView grip) {
        grip.setOnTouchListener(new View.OnTouchListener() {
            float downX;
            int startSize, startW, newSize;

            public boolean onTouch(View view, android.view.MotionEvent e) {
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        startSize = Math.max(SIZE_MIN, Math.min(SIZE_MAX, prefs.getInt(K_SIZE, 100)));
                        newSize = startSize;
                        startW = root == null ? 1 : Math.max(1, root.getWidth());
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE:
                        newSize = Math.max(SIZE_MIN, Math.min(SIZE_MAX,
                                Math.round(startSize * (startW + (e.getRawX() - downX)) / startW)));
                        grip.setText(newSize + "% ◢");
                        return true;
                    case android.view.MotionEvent.ACTION_UP:
                        if (newSize != startSize) {
                            prefs.edit().putInt(K_SIZE, newSize).commit();
                            h.post(new Runnable() {
                                public void run() {
                                    removeWindow();
                                    addWindow();
                                    render();
                                }
                            });
                        } else {
                            grip.setText("◢");
                        }
                        return true;
                    case android.view.MotionEvent.ACTION_CANCEL:
                        grip.setText("◢");
                        return true;
                }
                return false;
            }
        });
    }

    /**
     * 끌어서 옮기기. 손가락이 조금(12px) 이상 움직이면 끌기로 보고 누르기·길게 누르기를 취소합니다.
     * 놓으면 위치를 저장합니다. 조금만 움직였으면 평소처럼 누르기/길게 누르기로 동작합니다.
     */
    private void attachDrag(final View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            int startX, startY;
            boolean dragging;

            public boolean onTouch(View view, android.view.MotionEvent e) {
                if (winParams == null) return false;
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN: {
                        downX = e.getRawX();
                        downY = e.getRawY();
                        // 지금 창의 왼쪽 위 화면 좌표에서 시작합니다.
                        int[] loc = new int[2];
                        view.getLocationOnScreen(loc);
                        startX = loc[0];
                        startY = loc[1];
                        dragging = false;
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
                        winParams.gravity = Gravity.TOP | Gravity.LEFT;
                        winParams.x = Math.max(0, Math.min(dm.widthPixels - view.getWidth(), Math.round(startX + dx)));
                        winParams.y = Math.max(0, Math.min(dm.heightPixels - view.getHeight(), Math.round(startY + dy)));
                        try {
                            wm.updateViewLayout(root, winParams);
                        } catch (Throwable ignored) {
                        }
                        return true;
                    }
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        if (dragging) {
                            dragging = false;
                            prefs.edit().putInt(K_POS_X, winParams.x).putInt(K_POS_Y, winParams.y).commit();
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
        try {
            buildViews();
            winParams = params();
            wm.addView(root, winParams);
            attachDrag(root);
            keepOnScreen(root);
            shown = true;
        } catch (Throwable t) {
            shown = false;
            root = null;
        }
    }

    private void removeWindow() {
        h.removeCallbacks(hideAlert);
        hideAlert.run();
        if (!shown || root == null) {
            shown = false;
            return;
        }
        try {
            wm.removeView(root);
        } catch (Throwable ignored) {
        }
        shown = false;
        root = null;
    }

    private void render() {
        if (!shown || root == null) return;
        VehicleState s = state;
        boolean fresh = s.isFresh(System.currentTimeMillis());
        boolean compact = prefs.getBoolean(K_COMPACT, false);
        java.util.Set<String> hidden = hiddenItems(prefs);
        List<String> w = hidden.contains("warn") ? new java.util.ArrayList<String>() : s.warnings();
        if (hidden.contains("urea")) w.remove(VehicleState.UREA_WARN);
        // 새로 생긴 경고는 화면 가운데에 5초 동안 크게 띄웁니다 (경고 줄을 꺼도 팝업은 따로 켜고 끕니다).
        if (fresh) {
            List<String> all = s.warnings();
            if (hidden.contains("urea")) all.remove(VehicleState.UREA_WARN);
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
        List<String> l1 = new java.util.ArrayList<String>(), l2 = new java.util.ArrayList<String>(), l3 = new java.util.ArrayList<String>();
        for (String[] it : VehicleState.VALUES) {
            int ln = lineOf(prefs, it[0]);
            (ln == 1 ? l1 : ln == 2 ? l2 : ln == 3 ? l3 : new java.util.ArrayList<String>()).add(it[0]);
        }
        // 큰 글씨 줄: 값이 있는 칸만, 한 줄에 3칸씩.
        List<String> bigShown = new java.util.ArrayList<String>();
        for (String k : l1) {
            String v = s.big(k, full);
            if (v == null) continue;
            bigShown.add(k);
            TextView tv = bigValues.get(k);
            tv.setText(v);
            boolean orange = ("battery".equals(k) && s.batteryLow()) || ("fuel".equals(k) && lowFuel);
            tv.setTextColor(orange ? 0xFFF59E0B : mainColor);
        }
        String flow = bigShown.toString();
        if (!flow.equals(bigFlow)) { // 바뀔 때만 다시 놓습니다
            bigFlow = flow;
            for (View cv : bigCells.values()) {
                if (cv.getParent() != null) ((android.view.ViewGroup) cv.getParent()).removeView(cv);
            }
            bigBox.removeAllViews();
            LinearLayout r = null;
            for (int k = 0; k < bigShown.size(); k++) {
                if (k % VehicleState.PER_LINE == 0) {
                    r = new LinearLayout(this);
                    r.setOrientation(LinearLayout.HORIZONTAL);
                    r.setGravity(Gravity.CENTER_HORIZONTAL);
                    if (k > 0) r.setPadding(0, px(6), 0, 0);
                    bigBox.addView(r);
                }
                r.addView(bigCells.get(bigShown.get(k)), cellParams());
            }
        }
        bigBox.setVisibility(bigShown.isEmpty() ? View.GONE : View.VISIBLE);

        fuelBar.setVisibility(fr < 0 || hidden.contains("fuelBar") ? View.GONE : View.VISIBLE);
        fuelBar.set(fr < 0 ? 0f : fr, lowFuel ? 0xFFF59E0B : 0xFF38BDF8);
        String d = s.lineText(l2, full);
        detail.setText(d);
        detail.setVisibility(d.length() > 0 ? View.VISIBLE : View.GONE);
        String ex = s.lineText(l3, full);
        extra.setText(ex);
        extra.setVisibility(ex.length() > 0 ? View.VISIBLE : View.GONE);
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
        fitWindow();
    }

    /**
     * 창 크기를 내용에 맞춰 직접 정합니다. WRAP_CONTENT 창은 처음 붙을 때의 좁은 폭에 머물거나, 오른쪽 끝에 둔 창이
     * 커지면 시스템이 화면 안쪽만큼 잘라서 글자가 한 자씩 세로로 쌓였습니다 (실차 0.2.3, 0.2.4).
     * 폭 제한 없이 내용의 원래 크기를 재고, 화면 안으로 줄인 뒤 창의 폭과 높이, 위치를 함께 정합니다.
     */
    private void fitWindow() {
        if (root == null || winParams == null || !shown) return;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        root.measure(free, free);
        int w = root.getMeasuredWidth() + 2;
        if (w > dm.widthPixels) {
            // 화면보다 넓으면 화면 폭에서 다시 재어 줄을 접습니다.
            w = dm.widthPixels;
            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), free);
        }
        int hgt = Math.min(dm.heightPixels, root.getMeasuredHeight());
        if (w <= 2 || hgt <= 0) return;
        int x = winParams.x, y = winParams.y;
        if ((winParams.gravity & Gravity.LEFT) == Gravity.LEFT && (winParams.gravity & Gravity.TOP) == Gravity.TOP) {
            x = Math.max(0, Math.min(x, dm.widthPixels - w));
            y = Math.max(0, Math.min(y, dm.heightPixels - hgt));
        }
        if (w == winParams.width && hgt == winParams.height && x == winParams.x && y == winParams.y) return;
        winParams.width = w;
        winParams.height = hgt;
        winParams.x = x;
        winParams.y = y;
        try {
            wm.updateViewLayout(root, winParams);
        } catch (Throwable ignored) {
        }
    }

    /** 설정에서 끈 항목 키 목록 */
    public static final String K_LINE_PREFIX = "line_"; // line_range 등: 0 끔, 1 큰 글씨 줄, 2 둘째 줄, 3 셋째 줄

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
