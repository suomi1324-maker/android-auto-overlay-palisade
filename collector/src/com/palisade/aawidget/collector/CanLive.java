package com.palisade.aawidget.collector;

import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.Process;
import android.os.SystemClock;

import java.io.InputStream;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 1.5.0: 헤드유닛 hscan_mux 로컬소켓(ABSTRACT, 듣기 전용)에 직접 붙어 순정 CAN 프레임을 받습니다.
 *
 * 왜: 순정 서비스(HKMC AIDL) 조회로는 요소수(DEF)·DPF 경고·주행가능거리·연료 게이지·드라이브 모드·
 *     냉각수·오일 온도·TPMS 경고 등이 255/-1/빈값으로만 와서 위젯이 못 불러왔습니다.
 *     P11 길안내(5W) 프로젝트가 이 값들을 다 받던 방법이 바로 이 소켓입니다
 *     (hooks.jar CanSock→CanFrame→CanDecode). 우리 수집기도 헤드유닛에서 root(app_process)로
 *     돌므로 같은 소켓을 직접 읽을 수 있습니다.
 *
 * 무엇을: hscan_mux 가 주는 묶음(0xC7) 안의 "기능코드→데이터"를 CAN ID 로 바꿔(ALLOW 표, P11 과 동일)
 *         P11 CanDecode 와 똑같은 수식으로 can* 키를 만듭니다. 읽기만 하고 아무것도 보내지 않습니다.
 *         소켓이 안 열리면(SELinux·권한 등) 조용히 다시 시도하며 기존 동작엔 전혀 영향이 없습니다.
 *
 * 안드로이드 클래스(LocalSocket)를 써서 PC 호스트 시험에는 빠집니다. Main 은 리플렉션으로 부릅니다.
 */
final class CanLive {

    static final String NAME = "hscan_mux";
    static final long FRAME_TTL = 3000L;      // can* 값은 3초 지나면 상태줄에서 뺍니다.
    static final long RETRY_MS = 3000L;
    static final long RETRY_MAX = 60000L;
    static final long TURN_HOLD = 800L;

    static final Map<String, String> values = new ConcurrentHashMap<String, String>();
    static final Map<String, Long> times = new ConcurrentHashMap<String, Long>();

    static volatile boolean up;
    static volatile boolean stop;
    static volatile int opens, fails, frames;
    static volatile long bytes;
    static volatile String err = "";

    private static volatile Thread reader;
    private static volatile LocalSocket sock;

    /** 기능코드 → {CAN ID, 바이트 길이}. P11 hooks.jar 의 ALLOW 표 (V039 / LX2.KOR). */
    static final int[][] ALLOW = {
            {84, 1056, 8}, {85, 1057, 8}, {65, 832, 8}, {66, 1342, 6}, {64, 1419, 8}, {3, 909, 8},
            {43, 399, 8}, {93, 1287, 4}, {47, 1151, 6}, {46, 1168, 7}, {92, 916, 8}, {9, 1345, 8},
            {10, 1363, 8}, {12, 1369, 8}, {18, 1292, 8}, {38, 1170, 8}, {39, 1479, 8}, {102, 1427, 6},
            {49, 899, 8}, {94, 273, 8}, {95, 274, 8}, {83, 688, 6}, {116, 1078, 4}, {50, 1378, 4},
            {7, 1353, 8}, {32, 790, 8}, {115, 809, 8}, {34, 1349, 8}, {35, 1351, 8}, {36, 608, 8},
            {16, 1265, 4}, {17, 1456, 4}, {25, 68, 8}, {110, 902, 8}, {48, 544, 8}, {23, 1157, 8},
    };
    static final int[] FC_ID = new int[256];
    static final int[] FC_LEN = new int[256];

    static {
        for (int[] a : ALLOW) {
            FC_ID[a[0]] = a[1];
            FC_LEN[a[0]] = a[2];
        }
    }

    private CanLive() {
    }

    /** bind() 때마다 부릅니다. 리더 스레드가 없거나 죽었으면 새로 띄웁니다. */
    static void ensure() {
        stop = false;
        Thread t = reader;
        if (t != null && t.isAlive()) return;
        Thread nt = new Thread(new Runnable() {
            public void run() {
                read();
            }
        }, "aawidget-can");
        nt.setDaemon(true);
        reader = nt;
        nt.start();
    }

    /** 시동 꺼짐: 소켓을 닫고 리더를 멈춥니다. (Main.park 이 부릅니다) */
    static void park() {
        stop = true;
        LocalSocket s = sock;
        sock = null;
        if (s != null) {
            try { s.shutdownInput(); } catch (Throwable ignored) { }
            try { s.close(); } catch (Throwable ignored) { }
        }
        up = false;
    }

    /** 끊기면 지수적으로(최대 60초) 다시 붙습니다. CanLink.read 와 같은 흐름. */
    private static void read() {
        byte[] buf = new byte[8192];
        long wait = RETRY_MS;
        while (!stop) {
            LocalSocket s = null;
            try {
                try { Process.setThreadPriority(19); } catch (Throwable ignored) { }
                s = new LocalSocket();
                s.connect(new LocalSocketAddress(NAME, LocalSocketAddress.Namespace.ABSTRACT));
                sock = s;
                InputStream in = s.getInputStream();
                opens++;
                up = true;
                frameN = 0;
                int n;
                while (!stop && (n = in.read(buf)) >= 0) {
                    if (n > 0) {
                        bytes += n;
                        feed(buf, 0, n);
                        wait = RETRY_MS;
                    }
                }
                err = "끊김";
            } catch (Throwable th) {
                err = th.getClass().getSimpleName()
                        + (th.getMessage() == null ? "" : " " + th.getMessage());
            }
            up = false;
            sock = null;
            if (s != null) {
                try { s.close(); } catch (Throwable ignored) { }
            }
            if (stop) return;
            fails++;
            try { Thread.sleep(wait); } catch (InterruptedException ignored) { }
            wait = Math.min(RETRY_MAX, wait * 2);
        }
    }

    // ---- 프레임 파서 (P11 CanFrame 와 동일): 0xFF 시작, 길이, XOR 합, 묶음 0xC7 → 기능코드별 데이터 ----

    static final int MAX = 4096;
    private static final byte[] fbuf = new byte[8192];
    private static int fn;
    private static int frameN;

    private static void feed(byte[] b, int off, int len) {
        while (len > 0) {
            int min = Math.min(len, fbuf.length - fn);
            System.arraycopy(b, off, fbuf, fn, min);
            fn += min;
            off += min;
            len -= min;
            drain();
        }
    }

    private static void drain() {
        int i = 0;
        while (i < fn) {
            if ((fbuf[i] & 255) != 255) {
                i++;
                continue;
            }
            if (fn - i < 8) break;
            int plen = (fbuf[i + 7] & 255) | ((fbuf[i + 6] & 255) << 8);
            int total = plen + 8;
            if (plen < 2 || total > MAX) {
                i++;
                continue;
            }
            if (fn - i < total) break;
            int xor = 0;
            int end = i + total - 1;
            for (int k = i; k < end; k++) xor ^= fbuf[k];
            if ((xor & 255) != (fbuf[end] & 255)) {
                i++;
                continue;
            }
            frameN++;
            frames++;
            if ((fbuf[i + 5] & 255) != 192) {       // 0xC0 = 응답(UDS) → 무시
                int p = i + 8;
                if ((fbuf[p] & 255) == 199) {        // 0xC7 = 묶음
                    bundle(p, end);
                }
            }
            i += total;
        }
        if (i > 0) {
            System.arraycopy(fbuf, i, fbuf, 0, fn - i);
            fn -= i;
        }
    }

    private static void bundle(int i, int end) {
        if (end - i < 3) return;
        int cnt = ((fbuf[i + 2] & 255) << 8) | (fbuf[i + 1] & 255);
        int p = i + 3;
        long now = SystemClock.elapsedRealtime();
        for (int k = 0; k < cnt; k++) {
            int left = end - p;
            if (left < 2) return;
            int msgLen = fbuf[p + 1] & 255;
            if (left - 2 < msgLen) return;
            onMsg(fbuf[p] & 255, fbuf, p + 2, msgLen, now);
            p += msgLen + 2;
        }
    }

    /** 기능코드 → CAN ID 로 바꿔 디코드. 길이 안 맞으면 버립니다 (P11 CanTable 과 동일). */
    private static void onMsg(int fc, byte[] b, int off, int len, long now) {
        int id = FC_ID[fc];
        if (id == 0) return;
        int want = FC_LEN[fc];
        if (fc == 23) {                 // LFAHDA: 길이 가변(4~8)
            if (len < 4 || len > want) return;
        } else if (len != want) {
            return;
        }
        int[] a = new int[len];
        for (int k = 0; k < len; k++) a[k] = b[off + k] & 255;
        frame(id, a, now);
    }

    // ---- 디코드 (P11 CanDecode.frame 과 동일한 수식) ----

    static int le(int[] a, int bit, int width) {
        if (bit + width > a.length * 8) return -1;
        int r = 0;
        for (int k = 0; k < width; k++) {
            int b = bit + k;
            r |= ((a[b / 8] >> (b % 8)) & 1) << k;
        }
        return r;
    }

    private static String f1(double d) {
        return String.format(Locale.US, "%.1f", d);
    }

    private static void put(String key, String v, long now) {
        if (v == null) return;
        values.put(key, v);
        times.put(key, now);
    }

    private static void put(String key, int v, long now) {
        if (v >= 0) put(key, String.valueOf(v), now);
    }

    private static void flag(String key, int v, long now) {
        if (v >= 0) put(key, v != 0 ? "1" : "0", now);
    }

    private static long turnL, turnR, hazard;

    private static void frame(int id, int[] a, long j) {
        switch (id) {
            case 790: {
                int v = le(a, 16, 16);
                if (v >= 0) put("canRpm", String.valueOf(Math.round(v * 0.25f)), j);
                return;
            }
            case 809: {
                int v = le(a, 8, 8);
                if (v > 0 && v < 255) put("canCoolant", f1((v * 0.75d) - 48.0d), j);
                return;
            }
            case 832:
                put("canLane", le(a, 0, 2), j);
                put("canLkas", le(a, 2, 4), j);
                put("canHands", le(a, 6, 4), j);
                put("canLdwL", le(a, 10, 2), j);
                put("canLdwR", le(a, 12, 2), j);
                return;
            case 871: {
                int g = le(a, 32, 4);
                put("canGear", g == 0 ? "P" : g == 5 ? "D" : g == 6 ? "N" : g == 7 ? "R"
                        : g == 8 ? "S" : g == 12 ? "M" : null, j);
                put("canIsg", le(a, 8, 2), j);
                return;
            }
            case 899: {
                int v = le(a, 24, 8);
                if (v >= 0 && v < 255) put("canOutT", f1((v * 0.5d) - 40.0d), j);
                return;
            }
            case 909:
                put("canFcw", le(a, 3, 2), j);
                put("canFcaFail", le(a, 32, 3), j);
                return;
            case 1056: {
                put("canSccMain", le(a, 0, 1), j);
                put("canSccSet", le(a, 8, 8), j);
                int lead = le(a, 16, 1);
                put("canLead", lead, j);
                put("canSccGap", le(a, 19, 3), j);
                put("canSccInfo", le(a, 1, 3), j);
                int dist = le(a, 33, 11);
                int rel = le(a, 44, 12);
                if (lead != 1 || dist < 0) values.remove("canLeadDist");
                else put("canLeadDist", f1(dist * 0.1d), j);
                if (lead != 1 || rel < 0) values.remove("canLeadRel");
                else put("canLeadRel", f1(((rel * 0.1d) - 170.0d) * 3.6d), j);
                return;
            }
            case 1057: {
                put("canSccOn", le(a, 13, 2), j);
                put("canSccFail", le(a, 11, 2), j);
                int v = le(a, 4, 2);
                if (v >= 2) put("canFcw", v, j);
                return;
            }
            case 1151:
                put("canAvh", le(a, 0, 2), j);
                return;
            case 1157:
                put("canHda", le(a, 3, 2), j);
                put("canLfa", le(a, 24, 2), j);
                put("canHdaSet", le(a, 8, 8), j);
                put("canLfaWarn", le(a, 16, 3), j);
                return;
            case 1168:
                flag("canEpb", le(a, 0, 4), j);
                flag("canEpbFail", le(a, 4, 2), j);
                return;
            case 1170: {
                int v = le(a, 32, 8);
                if (v > 0 && v < 255) put("canOilT", f1((v * 0.75d) - 40.0d), j);
                put("canDpfLamp", le(a, 40, 2), j);
                flag("canBatLamp", le(a, 42, 1), j);
                return;
            }
            case 1265: {
                int v = le(a, 8, 9);
                int frac = le(a, 6, 2);
                if (v >= 0 && v < 511) put("canSpeed", f1((v * 0.5d) + (Math.max(frac, 0) * 0.125d)), j);
                flag("canMph", le(a, 17, 1), j);
                return;
            }
            case 1287:
                put("canAvhLamp", le(a, 29, 3), j);
                put("canAvhI", le(a, 24, 2), j);
                return;
            case 1292: {
                int dte = le(a, 24, 10);
                if (dte > 0 && dte < 1023) put("canDte", dte, j);
                put("canFuelLvl", le(a, 18, 5), j);
                put("canLowFuel", le(a, 0, 2), j);
                put("canDriveMode", le(a, 16, 2), j);
                return;
            }
            case 1345:
                flag("canDoorD", le(a, 8, 2), j);
                flag("canBeltD", le(a, 10, 2), j);
                flag("canTrunk", le(a, 12, 2), j);
                flag("canBeltP", le(a, 14, 2), j);
                flag("canHood", le(a, 17, 2), j);
                if (le(a, 19, 2) > 0) turnL = j;
                if (le(a, 62, 2) > 0) turnR = j;
                if (le(a, 33, 2) > 0) hazard = j;
                flag("canLoBeam", le(a, 31, 1), j);
                flag("canHiBeam", le(a, 32, 1), j);
                flag("canDoorP", le(a, 35, 1), j);
                flag("canFog", le(a, 40, 1), j);
                flag("canAutoLight", le(a, 37, 1), j);
                put("canLightSw", le(a, 38, 2), j);
                flag("canParkSw", le(a, 60, 2), j);
                put("canTurnL", j - turnL < TURN_HOLD ? "1" : "0", j);
                put("canTurnR", j - turnR < TURN_HOLD ? "1" : "0", j);
                put("canHazard", j - hazard >= TURN_HOLD ? "0" : "1", j);
                return;
            case 1363:
                flag("canDoorRR", le(a, 23, 1), j);
                flag("canDoorRL", le(a, 24, 1), j);
                flag("canTail", le(a, 22, 1), j);
                flag("canRearFog", le(a, 21, 1), j);
                return;
            case 1419:
                put("canBsdL", le(a, 8, 2), j);
                put("canBsdR", le(a, 16, 2), j);
                put("canRctaL", le(a, 56, 2), j);
                put("canRctaR", le(a, 58, 2), j);
                return;
            case 1427:
                put("canTpmsLamp", le(a, 0, 2), j);
                return;
            case 1479: {
                int v = le(a, 16, 8);
                if (v >= 0 && v <= 200) put("canUrea", f1(v * 0.5d), j);
                int km = le(a, 32, 16);
                if (km >= 0 && km <= 25000) put("canUreaKm", String.valueOf(km), j);
                put("canUreaWarn", le(a, 1, 3), j);
                return;
            }
            default:
                return;
        }
    }

    /** 상태줄에 can* 값을 붙입니다 (3초 지난 값은 뺍니다). Live.append 와 같은 흐름. */
    static void append(StringBuilder sb, long now) {
        long el = SystemClock.elapsedRealtime();
        for (Map.Entry<String, String> e : values.entrySet()) {
            Long t = times.get(e.getKey());
            if (t == null || el - t > FRAME_TTL) continue;
            sb.append(';').append(e.getKey()).append('=')
                    .append(e.getValue().replace(';', ',').replace('=', ':'));
        }
    }

    /** 설정·진단 화면용 한 줄 요약. */
    static String status() {
        return "CAN " + (up ? "붙음" : "끊김") + " open=" + opens + " fail=" + fails
                + " frames=" + frames + " keys=" + values.size()
                + (err.length() > 0 ? " (" + err + ")" : "");
    }
}
