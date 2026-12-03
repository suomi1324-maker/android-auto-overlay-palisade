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
    public static final String K_ALPHA = "alpha";     // 배경 불투명도 40~100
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
    private TextView vRange, vOut, vBat, vFuel, detail, warn, compactLine, status;
    private LinearLayout fullBox;
    private FuelBar fuelBar;
    private View cRange, cOut, cBat, cFuel;
    private LinearLayout cellRow1, cellRow2;
    private String cellFlow;
    private LinearLayout mediaRow;
    private final java.util.List<TextView> cellLabels = new java.util.ArrayList<TextView>();
    private TextView mediaText, mediaPlay, mediaPrev, mediaNext;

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
        int size = Math.max(50, Math.min(150, prefs.getInt(K_SIZE, 100)));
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
        TextView l = text(14, 0xFF94A3B8, false);
        l.setText(label);
        c.addView(l);
        cellLabels.add(l);
        return c;
    }

    private void buildViews() {
        cellLabels.clear();
        int alpha = Math.max(40, Math.min(100, prefs.getInt(K_ALPHA, 80)));
        LinearLayout box = new FitBox(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(20), px(12), px(20), px(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(alpha * 255 / 100, 8, 14, 24));
        bg.setCornerRadius(px(20));
        bg.setStroke(Math.max(1, px(2)), 0x6638BDF8);
        box.setBackgroundDrawable(bg);

        compactLine = text(22, Color.WHITE, true);
        // 화면보다 길면 자르지 않고 두 줄로 접습니다.
        compactLine.setSingleLine(false);
        compactLine.setMaxLines(4);
        box.addView(compactLine);

        fullBox = new LinearLayout(this);
        fullBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_HORIZONTAL);
        vRange = text(30, Color.WHITE, true);
        vOut = text(30, Color.WHITE, true);
        vBat = text(30, Color.WHITE, true);
        vFuel = text(30, Color.WHITE, true);
        // 칸마다 자기 글자 폭만큼 차지합니다 (같은 폭으로 나누면 긴 값이 잘렸습니다).
        cRange = cell(vRange, "주행가능");
        cFuel = cell(vFuel, "연료(추정)");
        cOut = cell(vOut, "에어컨 설정");
        cBat = cell(vBat, "12V 배터리");
        cellRow1 = row;
        cellFlow = null;
        cellRow2 = new LinearLayout(this);
        cellRow2.setOrientation(LinearLayout.HORIZONTAL);
        cellRow2.setGravity(Gravity.CENTER_HORIZONTAL);
        cellRow2.setPadding(0, px(6), 0, 0);
        fullBox.addView(cellRow1);
        fullBox.addView(cellRow2);
        // 연료 게이지 막대
        fuelBar = new FuelBar(this);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(10));
        bp.topMargin = px(8);
        fullBox.addView(fuelBar, bp);
        detail = text(18, 0xFFCBD5E1, false);
        wrap(detail);
        detail.setGravity(Gravity.CENTER_HORIZONTAL);
        detail.setPadding(0, px(6), 0, 0);
        fullBox.addView(detail);
        extra = text(18, 0xFFCBD5E1, false);
        extra.setGravity(Gravity.CENTER_HORIZONTAL);
        wrap(extra);
        fullBox.addView(extra);
        warn = text(18, 0xFFF59E0B, true);
        wrap(warn);
        warn.setGravity(Gravity.CENTER_HORIZONTAL);
        fullBox.addView(warn);
        box.addView(fullBox);

        // 미디어: 곡 정보 + 이전 / 재생·일시정지 / 다음 (작게 보기에서도 보입니다)
        mediaRow = new LinearLayout(this);
        mediaRow.setOrientation(LinearLayout.HORIZONTAL);
        mediaRow.setGravity(Gravity.CENTER);
        mediaRow.setPadding(0, px(8), 0, 0);
        mediaText = text(18, 0xFFE2E8F0, false);
        mediaText.setMaxWidth(px(360));
        mediaText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mediaRow.addView(mediaText, cellParams());
        mediaPrev = mediaButton("|◀", KeyEvent.KEYCODE_MEDIA_PREVIOUS);
        mediaPlay = mediaButton("▶", KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
        mediaNext = mediaButton("▶|", KeyEvent.KEYCODE_MEDIA_NEXT);
        mediaRow.addView(mediaPrev);
        mediaRow.addView(mediaPlay);
        mediaRow.addView(mediaNext);
        box.addView(mediaRow);

        status = text(15, 0xFF94A3B8, false);
        status.setGravity(Gravity.CENTER_HORIZONTAL);
        box.addView(status);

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

    /** 누르기 쉬운 크기의 미디어 버튼 (눌러도 창이 작게/크게 바뀌지 않습니다) */
    private TextView mediaButton(String label, final int keyCode) {
        TextView b = text(26, Color.WHITE, true);
        b.setText(label);
        b.setGravity(Gravity.CENTER);
        b.setMinWidth(px(72));
        b.setMinHeight(px(56));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x3338BDF8);
        bg.setCornerRadius(px(14));
        b.setBackgroundDrawable(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = px(6);
        lp.rightMargin = px(6);
        b.setLayoutParams(lp);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                MediaListener.sendKey(OverlayService.this, keyCode);
                if (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
                    // 상태가 바로 안 올 수 있어 잠깐 뒤 다시 그립니다.
                    h.postDelayed(new Runnable() { public void run() { render(); } }, 700);
                }
            }
        });
        return b;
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
        cRange.setVisibility(hidden.contains("range") ? View.GONE : View.VISIBLE);
        // 가득 저장 전에는 연료 칸을 숨깁니다 (연료량 값이 없음).
        cFuel.setVisibility(hidden.contains("fuel") || s.fuelFraction(prefs.getInt(K_FUEL_FULL, 0)) < 0 ? View.GONE : View.VISIBLE);
        cOut.setVisibility(hidden.contains("outside") ? View.GONE : View.VISIBLE);
        cBat.setVisibility(hidden.contains("battery") ? View.GONE : View.VISIBLE);
        boolean bigRow = !(hidden.contains("range") && hidden.contains("fuel")
                && hidden.contains("outside") && hidden.contains("battery"));
        // 큰 칸도 한 줄에 3개까지: 보이는 칸을 순서대로 첫 줄에 3개, 나머지는 둘째 줄에 둡니다.
        View[] cells = {cRange, cFuel, cOut, cBat};
        StringBuilder flow = new StringBuilder();
        for (View cv : cells) flow.append(cv.getVisibility() == View.VISIBLE ? '1' : '0');
        int shownCells = 0;
        for (View cv : cells) if (cv.getVisibility() == View.VISIBLE) shownCells++;
        if (!flow.toString().equals(cellFlow)) { // 바뀔 때만 다시 놓습니다
            cellFlow = flow.toString();
            cellRow1.removeAllViews();
            cellRow2.removeAllViews();
            int k = 0;
            for (View cv : cells) {
                if (cv.getVisibility() != View.VISIBLE) continue;
                (k < VehicleState.PER_LINE ? cellRow1 : cellRow2).addView(cv, cellParams());
                k++;
            }
        }
        cellRow1.setVisibility(bigRow ? View.VISIBLE : View.GONE);
        cellRow2.setVisibility(shownCells > VehicleState.PER_LINE ? View.VISIBLE : View.GONE);

        vRange.setText(s.range());
        // 에어컨 켜짐/꺼짐 값(getAirConOnOffStatus)은 켜져 있어도 2 라서 표시하지 않습니다.
        vOut.setText(s.acTemp());
        vBat.setText(s.battery());
        vBat.setTextColor(s.batteryLow() ? 0xFFF59E0B : Color.WHITE);
        int full = prefs.getInt(K_FUEL_FULL, 0);
        float fr = s.fuelFraction(full);
        vFuel.setText(s.fuel(full));
        fuelBar.setVisibility(fr < 0 || hidden.contains("fuelBar") ? View.GONE : View.VISIBLE);
        boolean lowFuel = s.warnings().contains("연료 부족") || (fr >= 0 && fr < 0.15f);
        vFuel.setTextColor(lowFuel ? 0xFFF59E0B : Color.WHITE);
        float shown = fr < 0 ? 0f : fr;
        fuelBar.set(shown, lowFuel ? 0xFFF59E0B : 0xFF38BDF8);
        String d = s.detailLine(hidden);
        detail.setText(d);
        detail.setVisibility(d.length() > 0 ? View.VISIBLE : View.GONE);
        String ex = s.extraLine(hidden);
        extra.setText(ex);
        extra.setVisibility(ex.length() > 0 ? View.VISIBLE : View.GONE);
        warn.setText(join(w));
        warn.setVisibility(w.isEmpty() ? View.GONE : View.VISIBLE);

        List<String> cp = new java.util.ArrayList<String>();
        if (!hidden.contains("range")) cp.add(s.range());
        if (!hidden.contains("fuel") && fr >= 0) cp.add("연료 " + s.fuel(full));
        if (!hidden.contains("outside")) cp.add("에어컨 " + s.acTemp());
        if (!hidden.contains("battery")) cp.add("12V " + s.battery());
        if (!hidden.contains("ambient") && s.ambient() != null) cp.add("외기 " + s.ambient());
        if (!w.isEmpty()) cp.add("⚠ " + w.get(0));
        String c = cp.isEmpty() ? (d.length() > 0 ? d : "차량 상태") : VehicleState.lines(cp);
        compactLine.setText(c);

        for (TextView l : cellLabels) l.setVisibility(hidden.contains("labels") ? View.GONE : View.VISIBLE);
        // 재생·이전·다음 버튼은 뺐습니다: 이 헤드유닛에서 안드로이드 오토 음악은 미디어 키를 받지 않아
        // (RemoteController·dispatchMediaKeyEvent 모두 실차에서 반응 없음, 2026-12-03) 눌러도 아무 일이 없었습니다.
        boolean info = !hidden.contains("mediaInfo"), buttons = false;
        mediaRow.setVisibility(info || buttons ? View.VISIBLE : View.GONE);
        mediaText.setVisibility(info ? View.VISIBLE : View.GONE);
        int bv = buttons ? View.VISIBLE : View.GONE;
        mediaPrev.setVisibility(bv);
        mediaPlay.setVisibility(bv);
        mediaNext.setVisibility(bv);
        if (info || buttons) {
            boolean playing = MediaListener.playing(this);
            String np = MediaListener.nowPlaying();
            mediaText.setText(np != null ? "♪ " + np : (playing ? "♪ 재생 중" : "♪ 일시정지"));
            mediaPlay.setText(playing ? "||" : "▶");
        }

        compactLine.setVisibility(compact ? View.VISIBLE : View.GONE);
        fullBox.setVisibility(compact ? View.GONE : View.VISIBLE);
        if (fresh) {
            status.setVisibility(View.GONE);
        } else {
            status.setVisibility(View.VISIBLE);
            status.setText("차량 정보 연결 중… (수집기 확인)");
        }
    }

    /** 설정에서 끈 항목 키 목록 */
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
