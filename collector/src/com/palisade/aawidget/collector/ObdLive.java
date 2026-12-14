package com.palisade.aawidget.collector;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

/**
 * 블루투스 OBD 현재값 (읽기 전용).
 *
 * 블루투스 연결은 이 수집기 안에서 하지 않고, 같은 패키지의 OBD 점검기(obd/lib/obd.jar)를
 * "live" 모드로 따로 띄워 맡깁니다. 실차(2026-12-05)에서 점검기 프로세스는 어댑터에 붙었지만,
 * 수집기 안에서 직접 붙는 0.3.2 는 실패했기 때문입니다. 점검기가 STATE_DIR/obd-live.txt 에
 * 한 줄("obd=on;obdMap=98;...")을 쓰면 수집기는 그것을 그대로 붙여 내보냅니다.
 */
final class ObdLive {

    static final String PKG = "/data/nemesis/apps/palisade.aawidget";
    static final File JAR = new File(PKG, "obd/lib/obd.jar");
    static final File LIVE = new File(Main.STATE_DIR, "obd-live.txt");
    static final File SEEN = new File(Main.STATE_DIR, "seen");
    static final File HOLD = new File("/data/local/tmp/palisade-obd/hold");
    /** 설정의 "OBD 연결" 끄기 (1.0.4): 이 파일이 있으면 점검기를 띄우지 않고, 돌고 있으면 멈춥니다. */
    static final File DISABLED = new File("/data/local/tmp/palisade-obd/disabled");

    static Process proc;
    static long nextStart;
    static int lastExit = -1;
    static long lastSeenTouch;
    /** 어댑터를 절전시킨 뒤(종료 코드 8) 시동이 다시 걸릴 때까지 연결하지 않습니다. 연결하면 어댑터가 깨어나기 때문입니다. */
    static boolean sleeping;
    static String sleepRunTime;

    /**
     * Ignition off: start no new OBD reader. A running one normally puts the adapter to sleep and exits by
     * itself (code 8); if it is still running a minute after the ignition went off, it is stopped.
     */
    static synchronized void park() {
        parkedAt = System.currentTimeMillis();
    }

    static long parkedAt;

    /** Called every 10 s while parked, instead of check(). */
    static synchronized void parkedTick(long now) {
        if (proc == null) return;
        try {
            lastExit = proc.exitValue();
            proc = null;
            if (lastExit == 8) {
                sleeping = true;
                sleepRunTime = Main.value("runTime");
            }
        } catch (IllegalThreadStateException running) {
            if (now - parkedAt > 60000L) {
                proc.destroy();
                proc = null;
            }
        }
    }

    static void ensure() {
        // format() 마다 check() 가 점검기 프로세스를 관리합니다.
    }

    static synchronized void check(long now) {
        if (DISABLED.exists()) {
            if (proc != null) {
                proc.destroy();
                proc = null;
            }
            sleeping = false;
            nextStart = now;
            return;
        }
        if (proc != null) {
            try {
                lastExit = proc.exitValue();
                proc = null;
                nextStart = now + delay(lastExit);
                if (lastExit == 8) {
                    sleeping = true;
                    sleepRunTime = Main.value("runTime");
                }
            } catch (IllegalThreadStateException running) {
                return;
            }
        }
        if (now < nextStart || !JAR.isFile()) return;
        if (sleeping) {
            if (!engineBack()) {
                nextStart = now + 5000L;
                return;
            }
            sleeping = false;
        }
        if (HOLD.exists() && now - HOLD.lastModified() < 15 * 60 * 1000L) {
            nextStart = now + 5000L;
            return;
        }
        try {
            String cmd = "CLASSPATH=" + JAR.getPath() + " exec /system/bin/app_process /system/bin com.palisade.obd.Main live "
                    + LIVE.getPath() + " >>" + Main.STATE_DIR + "/obd-live.log 2>&1";
            proc = Runtime.getRuntime().exec(new String[]{"/system/bin/sh", "-c", cmd});
            proc.getOutputStream().close();
        } catch (Throwable t) {
            proc = null;
            nextStart = now + 30000L;
        }
    }

    /** 절전 뒤 시동이 다시 걸렸는지: 엔진 가동 시간이 바뀌었거나 차가 움직임. */
    static boolean engineBack() {
        String rt = Main.value("runTime");
        if (rt != null && !rt.equals(sleepRunTime) && !"0".equals(rt)) return true;
        try {
            String sp = Main.value("speed");
            return sp != null && Double.parseDouble(sp) > 3;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 종료 코드 (obd Live) 에 따라 다시 띄우기까지 쉬는 시간 */
    static long delay(int code) {
        switch (code) {
            case 0: return 3000L;      // 연결이 끊김
            case 3: return 60000L;     // 어댑터 주소 없음·꺼둠
            case 4: return 5000L;      // 점검 중
            case 5: return 30000L;     // 블루투스 꺼짐
            case 6: return 15000L;     // 연결 실패
            case 7: return 5000L;      // 이미 하나가 돌고 있음
            case 8: return 5000L;      // 어댑터 절전시킴 (시동 꺼짐): 시동이 다시 걸릴 때까지 기다림
            default: return 15000L;
        }
    }

    static void append(StringBuilder sb, long now) {
        check(now);
        // 상태 창이 보고 있는지 점검기에 알립니다 (안 보면 천천히 읽음).
        if (now - Main.lastClient < 30000L && now - lastSeenTouch > 5000L) {
            lastSeenTouch = now;
            try {
                new FileOutputStream(SEEN).close();
                SEEN.setLastModified(now);
            } catch (Throwable ignored) {
            }
        }
        if (DISABLED.exists()) {
            sb.append(";obd=disabled");
            return;
        }
        if (sleeping) {
            sb.append(";obd=sleep");
            return;
        }
        String t = read(LIVE);
        if (t == null) {
            sb.append(";obd=").append(JAR.isFile() ? "starting" : "none");
            return;
        }
        if (now - LIVE.lastModified() > 25000L) {
            // 연결 시도 중(최대 20초)이거나 점검기가 멈춤. 값은 빼고 상태만.
            sb.append(";obd=").append(proc != null ? "connecting" : "stale");
            return;
        }
        sb.append(';').append(t.trim().replace('\n', ' '));
    }

    static String read(File f) {
        if (!f.isFile() || f.length() > 8192) return null;
        try {
            FileInputStream in = new FileInputStream(f);
            byte[] b = new byte[(int) f.length()];
            int n = 0;
            while (n < b.length) {
                int k = in.read(b, n, b.length - n);
                if (k < 0) break;
                n += k;
            }
            in.close();
            return new String(b, 0, n, "UTF-8");
        } catch (Throwable t) {
            return null;
        }
    }
}
