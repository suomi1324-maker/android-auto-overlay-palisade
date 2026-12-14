package com.palisade.aawidget.collector;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Bluetooth OBD (ELM327) 응답 풀이. 안드로이드 API를 쓰지 않아 PC에서 시험합니다.
 *
 * 읽기 전용: 보낼 수 있는 명령은 어댑터 설정(AT) 몇 개와 Mode 01 현재값 요청뿐입니다.
 * 고장코드 지우기(04)나 다른 서비스는 허용 목록에 없어 보낼 수 없습니다.
 * PID 와 풀이식은 palisade-obd 0.2.2~0.2.3 실차 결과(2026-12-05, ECU 7E8 디젤)로 확인한 것만 씁니다.
 */
public final class ObdParse {

    private ObdParse() {
    }

    public static final Pattern ALLOW = Pattern.compile("AT(Z|E0|L0|S0|H1|SP0|AT1)|01[0-9A-F]{2}");

    /** 허용 목록에 없는 명령이면 SecurityException. 보내기 직전에 꼭 부릅니다. */
    public static String check(String cmd) {
        if (cmd == null || !ALLOW.matcher(cmd).matches()) throw new SecurityException("OBD 명령 거부: " + cmd);
        return cmd;
    }

    /** 매번 읽는 PID: 차속, 연료 소비율, 흡기 압력, 엔진 부하, 스로틀 */
    public static final String[] FAST = {"0D", "0C", "5E", "0B", "04", "11"};
    /** 돌아가며 읽는 PID: 흡기 온도, 공기 유량, 연료 레일 압력, EGR, ECU 전압, 실제 토크, DPF 온도, 배기 온도, 대기압,
     *  (1.0.2) 분사 시기 5D, 운전자 요구 토크 61, EGR 오차 2D, 고장코드 지운 뒤 거리 31 */
    public static final String[] SLOW = {"7C", "8B", "0F", "10", "23", "2C", "42", "7C", "8B", "62", "78", "33", "85", "A4",
            "5D", "61", "2D", "31"};

    /**
     * 가솔린 모드 (1.0.5, 설정 → 고급 → 엔진 종류). 실차 로그(2026-12-14, 3.8 가솔린)가 지원한다고 답한 PID 에서 골랐습니다.
     * 매번: 차속, 회전수, 흡기 압력, 부하, 스로틀. 돌아가며: 흡기 온도, 전압, 대기압, 연료 잔량, 촉매 온도, 연료 보정, 점화 시기,
     * 외기 온도, 연료 레일 압력(절대), 고장코드 지운 뒤 거리.
     */
    public static final String[] FAST_GAS = {"0D", "0C", "0B", "04", "11"};
    /** 전기차 (1.0.6): 엔진·변속기 PID 가 없어 차속·전압·외기·대기압만 묻습니다. */
    public static final String[] FAST_EV = {"0D"};
    public static final String[] SLOW_EV = {"42", "46", "33"};
    public static final String[] SLOW_GAS = {"0F", "42", "3C", "2F", "06", "07", "3D", "33", "0E", "59", "08", "09", "46", "31"};

    /** PID → 수집기 출력 키 */
    public static String key(String pid) {
        String[][] m = {{"0D", "obdSpeed"}, {"5E", "obdFuel"}, {"0B", "obdMap"}, {"04", "obdLoad"}, {"11", "obdThr"},
                {"0F", "obdIat"}, {"10", "obdMaf"}, {"23", "obdRail"}, {"2C", "obdEgr"}, {"42", "obdVolt"},
                {"62", "obdTorque"}, {"7C", "obdDpf"}, {"78", "obdEgt"}, {"33", "obdBaro"}, {"8B", "obdRegen"}, {"85", "obdUrea"}, {"0C", "obdRpm"}, {"A4", "obdGear"},
                {"5D", "obdInjT"}, {"61", "obdDemTq"}, {"2D", "obdEgrErr"}, {"31", "obdClrDist"},
                {"06", "obdStft1"}, {"07", "obdLtft1"}, {"08", "obdStft2"}, {"09", "obdLtft2"}, {"0E", "obdTiming"},
                {"2F", "obdFuelPct"}, {"3C", "obdCat1"}, {"3D", "obdCat2"}, {"59", "obdRail"}, {"46", "obdAmb"}};
        for (String[] x : m) if (x[0].equals(pid)) return x[1];
        return null;
    }

    /**
     * ECU 별 "41 pid" 뒤의 데이터 바이트 (헤더 켜짐 ATH1, 공백 꺼짐 ATS0 응답).
     * 한 프레임(PCI 0N)과 여러 프레임(ISO-TP 1LLL + 2N…)을 모두 풉니다. 엔진 ECU(7E8)가 맨 앞입니다.
     */
    public static java.util.Map<String, int[]> dataAll(String resp, String pid) {
        return payloads(resp, "41" + pid);
    }

    /** ECU 별로 ISO-TP 를 풀어, prefix (예 "41A4", "6201A4") 로 시작하는 답의 prefix 뒤 바이트. */
    public static java.util.Map<String, int[]> payloads(String resp, String prefix) {
        java.util.Map<String, StringBuilder> buf = new java.util.LinkedHashMap<String, StringBuilder>();
        java.util.Map<String, Integer> want = new java.util.HashMap<String, Integer>();
        if (resp != null) {
            for (String raw : resp.split("[\\r\\n|]+")) {
                String l = raw.replace(" ", "").toUpperCase(Locale.US);
                if (l.length() < 7 || !l.matches("[0-9A-F]+")) continue;
                String hdr = l.substring(0, 3);
                char pci = l.charAt(3);
                if (pci == '0') {
                    int len = Character.digit(l.charAt(4), 16);
                    if (len < 2 || l.length() < 5 + 2 * len) continue;
                    buf.put(hdr, new StringBuilder(l.substring(5, 5 + 2 * len)));
                    want.put(hdr, len);
                } else if (pci == '1' && l.length() >= 7) {
                    want.put(hdr, Integer.parseInt(l.substring(4, 7), 16));
                    buf.put(hdr, new StringBuilder(l.substring(7)));
                } else if (pci == '2' && buf.containsKey(hdr)) {
                    buf.get(hdr).append(l.substring(5));
                }
            }
        }
        java.util.Map<String, int[]> outMap = new java.util.LinkedHashMap<String, int[]>();
        java.util.List<String> order = new java.util.ArrayList<String>(buf.keySet());
        if (order.remove("7E8")) order.add(0, "7E8");
        for (String hdr : order) {
            String d = buf.get(hdr).toString();
            int len = want.get(hdr);
            if (d.length() < 2 * len) continue; // 다 못 받음
            d = d.substring(0, 2 * len);
            if (!d.startsWith(prefix)) continue;
            int skip = prefix.length() / 2;
            int[] b = new int[len - skip];
            for (int k = 0; k < b.length; k++) b[k] = Integer.parseInt(d.substring(2 * skip + 2 * k, 2 * skip + 2 + 2 * k), 16);
            outMap.put(hdr, b);
        }
        return outMap;
    }

    // ------------------------------------------------------------ 제조사 확장 읽기 (22 xxxx, ReadDataByIdentifier)
    /*
     * 출처: OBDb (https://github.com/OBDb, Hyundai Palisade 신호 정의, CC BY-SA 4.0). 차에서 확인 전.
     * bix 가 "62 DID" 뒤 첫 바이트부터인지(기준 0) 응답 맨 앞 62 부터인지(기준 -24) 확실하지 않아,
     * 변속 레버·미션오일 온도가 그럴듯한 쪽을 고릅니다.
     */
    public static final String TCU_HDR = "7E9";

    /** hdr 에서 온 "62 did" 답의 did 뒤 바이트. 없으면 null. */
    public static int[] uds(String resp, String hdr, String did) {
        java.util.Map<String, int[]> m = payloads(resp, "62" + did);
        if (hdr != null) return m.get(hdr);
        java.util.Iterator<int[]> it = m.values().iterator();
        return it.hasNext() ? it.next() : null;
    }

    /** 큰 끝(big-endian) 비트 읽기: bix = 첫 바이트의 맨 윗비트부터 센 위치. off 는 기준 보정(0 또는 -24). 범위 밖이면 -1. */
    public static int bits(int[] b, int bix, int len, int off) {
        if (b == null) return -1;
        int start = bix + off;
        if (start < 0 || start + len > b.length * 8) return -1;
        int v = 0;
        for (int i = 0; i < len; i++) {
            int p = start + i;
            v = (v << 1) | ((b[p / 8] >> (7 - p % 8)) & 1);
        }
        return v;
    }

    public static final String ECU_HDR = "7E8";
    public static final String BCM_HDR = "7A8";

    /** 22 C00B 바퀴별 (공기압 bix, 온도 bix): 앞왼, 앞오, 뒤왼, 뒤오. OBDb (~2025년식 배치), 실차 09:28 확인. */
    public static final int[][] TPMS_BIX = {{32, 40}, {64, 72}, {128, 136}, {96, 104}};
    /**
     * 새 배치 (1.0.6, OBDb: 팰리세이드 2026~, 싼타페 2024~, 아반떼·니로 2021~ 등, 바퀴마다 5바이트):
     * 앞왼 32/40, 앞오 72/80, 뒤왼 112/120, 뒤오 152/160. 옛 배치에서 값이 그럴듯하지 않으면 이것을 씁니다.
     */
    public static final int[][] TPMS_BIX_NEW = {{32, 40}, {72, 80}, {112, 120}, {152, 160}};

    /** 이 응답에 맞는 바퀴 배치 (옛 배치 먼저). 맞는 것이 없으면 null. */
    public static int[][] tpmsLayout(int[] p) {
        if (tpmsOffsetFor(p, TPMS_BIX) != Integer.MIN_VALUE) return TPMS_BIX;
        if (tpmsOffsetFor(p, TPMS_BIX_NEW) != Integer.MIN_VALUE) return TPMS_BIX_NEW;
        return null;
    }

    /** 공기압 4개가 10~60 psi, 온도가 -40~120°C 인 기준(0 또는 -24). 없으면 Integer.MIN_VALUE */
    public static int tpmsOffset(int[] p) {
        return tpmsOffsetFor(p, TPMS_BIX);
    }

    public static int tpmsOffsetFor(int[] p, int[][] bix) {
        for (int off : new int[]{0, -24}) {
            boolean ok = true;
            for (int[] w : bix) {
                int pr = bits(p, w[0], 8, off), t = bits(p, w[1], 8, off);
                if (pr < 50 || pr > 300 || t < 10 || t > 170) ok = false;
            }
            if (ok) return off;
        }
        return Integer.MIN_VALUE;
    }

    /**
     * 22 ED03 (엔진 DPF 기록) 기준 보정값. 마지막 재생 때 누적거리 + 재생 후 주행거리 = 지금 누적거리 가 맞는 기준을 찾습니다.
     * 못 찾으면 Integer.MIN_VALUE.
     */
    public static int ed03Offset(int[] b) {
        for (int off : new int[]{0, -24, -8, -16, 8, 16, 24, -32}) {
            long last = bitsL(b, 328, off), dist = bitsL(b, 360, off), odo = bitsL(b, 392, off);
            if (last < 0 || dist < 0 || odo < 0) continue;
            if (odo < 1000 || odo > 2000000000L || dist > 50000000L) continue;
            if (Math.abs(last + dist - odo) < 5000) return off;
        }
        return Integer.MIN_VALUE;
    }

    /** 32비트 값 (bits 는 int 라 넘칠 수 있어 따로). 범위 밖이면 -1. */
    public static long bitsL(int[] b, int bix, int off) {
        int hi = bits(b, bix, 16, off), lo = bits(b, bix + 16, 16, off);
        return hi < 0 || lo < 0 ? -1 : ((long) hi << 16) | lo;
    }

    /** 22 01A0 답(did 뒤 바이트)이 그 기준에서 그럴듯한가: 레버 0·5~12, 미션오일 -20~150°C */
    public static boolean tcuPlausible(int[] a0, int off) {
        int lever = bits(a0, 160, 8, off), temp = bits(a0, 104, 8, off);
        if (lever < 0 || temp < 0) return false;
        boolean lv = lever == 0 || (lever >= 5 && lever <= 12);
        return lv && temp - 40 >= -20 && temp - 40 <= 150;
    }

    /** 기준 보정값: 0 또는 -24. 둘 다 아니면 Integer.MIN_VALUE */
    public static int tcuOffset(int[] a0) {
        if (tcuPlausible(a0, 0)) return 0;
        if (tcuPlausible(a0, -24)) return -24;
        return Integer.MIN_VALUE;
    }

    /** 22 01A4 의 현재 단수 (1~8). 없으면 -1. */
    public static int tcuGear(int[] a4, int off) {
        if (off == Integer.MIN_VALUE) return -1;
        int g = bits(a4, 188, 4, off);
        if (g >= 1 && g <= 8) return g;
        g = bits(a4, 216, 8, off); // 1.0.6: 2025~ 아반떼 등 (OBDb GEAR_CUR_2025)
        return g >= 1 && g <= 10 ? g : -1;
    }

    /** 레버 값 → "P" "R" "N" "D" "M". 모르면 null */
    public static String lever(int v) {
        if (v == 0 || v == 11) return "P";
        if (v == 5 || v == 8) return "D";
        if (v == 6 || v == 9) return "N";
        if (v == 7 || v == 10) return "R";
        if (v == 12) return "M";
        return null;
    }

    /** 엔진 ECU(7E8) 답, 없으면 처음 온 ECU 답. 없으면 null. */
    public static int[] data(String resp, String pid) {
        java.util.Iterator<int[]> it = dataAll(resp, pid).values().iterator();
        return it.hasNext() ? it.next() : null;
    }

    /** 값을 풀 수 있는 첫 ECU 의 값 (7E8 먼저). 요소수(85)처럼 다른 ECU 가 주는 값도 찾습니다. */
    public static String value(String resp, String pid) {
        for (int[] b : dataAll(resp, pid).values()) {
            String v = decode(pid, b);
            if (v != null) return v;
        }
        return null;
    }

    /** 수집기 한 줄에 넣을 값 (단위 없는 숫자). 풀 수 없으면 null. */
    public static String decode(String pid, int[] b) {
        if (b == null || b.length == 0) return null;
        int a = b[0];
        int ab = b.length >= 2 ? a * 256 + b[1] : -1;
        if ("0D".equals(pid) || "0B".equals(pid) || "33".equals(pid)) return String.valueOf(a);
        if ("04".equals(pid) || "11".equals(pid) || "2C".equals(pid)) return f1(a * 100.0 / 255);
        if ("0F".equals(pid) || "46".equals(pid)) return String.valueOf(a - 40);
        if ("06".equals(pid) || "07".equals(pid) || "08".equals(pid) || "09".equals(pid)) return f1(a * 100.0 / 128 - 100); // 연료 보정 %
        if ("0E".equals(pid)) return f1(a / 2.0 - 64); // 점화 시기 °
        if ("2F".equals(pid)) return f1(a * 100.0 / 255); // 연료 잔량 %
        if ("62".equals(pid) || "61".equals(pid)) return String.valueOf(a - 125);
        if ("2D".equals(pid)) return f1(a * 100.0 / 128 - 100); // EGR 오차 %
        if ("0C".equals(pid)) return ab < 0 ? null : String.valueOf(ab / 4);
        if ("A4".equals(pid)) {
            // PID A4 변속기 실제 기어: A bit1 = 기어 지원, B 상위 4비트 = 기어 단수. 실차 P 에서는 A(00)만 왔습니다.
            if (b.length < 2 || (a & 2) == 0) return null;
            int g = b[1] >> 4;
            return g >= 1 && g <= 10 ? String.valueOf(g) : null;
        }
        if ("85".equals(pid)) {
            // PID 85 NOx 환원제(요소수): A bit2 = 탱크 잔량 지원, F = 잔량 (×100/255 %). 실차 7EF: C1 → 76%
            if (b.length < 6 || (a & 4) == 0) return null;
            return f1(b[5] * 100.0 / 255);
        }
        if ("8B".equals(pid)) {
            // SAE J1979 PID 8B 디젤 후처리 상태: A = 지원 표시(bit0 = DPF 재생 상태), B bit0 = 재생 중.
            // 실차 정차 중에는 A 한 바이트(00)만 왔습니다. 지원 표시가 없으면 값을 만들지 않습니다.
            if (b.length < 2 || (a & 1) == 0) return null;
            return String.valueOf(b[1] & 1);
        }
        if (ab < 0) return null;
        if ("5E".equals(pid)) return f2(ab / 20.0);
        if ("10".equals(pid)) return f2(ab / 100.0);
        if ("23".equals(pid) || "59".equals(pid)) return String.valueOf(ab * 10); // kPa (59 = 절대 압력, 가솔린)
        if ("3C".equals(pid) || "3D".equals(pid)) return f1(ab / 10.0 - 40); // 촉매 온도 °C
        if ("42".equals(pid)) return f2(ab / 1000.0);
        if ("5D".equals(pid)) return f2(ab / 128.0 - 210); // 분사 시기 °, 실차 67A6 = -2.70
        if ("31".equals(pid)) return String.valueOf(ab); // 고장코드 지운 뒤 거리 km
        if ("7C".equals(pid) || "78".equals(pid)) {
            // 첫 바이트는 센서 지원 표시. 실차 7E8 은 00 이었지만 뒤 값(117~124°C)이 맞아 보여 첫 센서 값을 씁니다.
            if (b.length < 3) return null;
            double t = (b[1] * 256 + b[2]) / 10.0 - 40;
            return t < -40 || t > 1200 ? null : f1(t);
        }
        return null;
    }

    /** 응답이 차량 쪽 문제(시동 꺼짐 등)를 말하는지 */
    public static boolean noVehicle(String resp) {
        if (resp == null) return true;
        String r = resp.toUpperCase(Locale.US);
        return r.contains("UNABLE") || r.contains("CAN ERROR") || r.contains("BUS") || r.contains("STOPPED")
                || r.contains("NO DATA") || r.contains("ERROR");
    }

    public static String f1(double x) {
        return String.format(Locale.US, "%.1f", x);
    }

    public static String f2(double x) {
        return String.format(Locale.US, "%.2f", x);
    }

    /** 수집기 설정 한 줄 "key=value" 에서 값 (palisade-obd.conf 형식). */
    public static String conf(String text, String key) {
        if (text == null) return null;
        for (String l : text.split("\n")) {
            l = l.trim();
            if (l.startsWith("#")) continue;
            int eq = l.indexOf('=');
            if (eq > 0 && l.substring(0, eq).trim().equals(key)) {
                String v = l.substring(eq + 1).trim();
                return v.isEmpty() ? null : v;
            }
        }
        return null;
    }

    /** OBD 어댑터처럼 보이는 블루투스 이름 */
    public static boolean obdLike(String name) {
        return name != null && name.matches("(?i).*(obd|elm|v-?link|vgate|icar|konnwei|veepeak|carista|vlinker|kiwi|scan).*");
    }
}
