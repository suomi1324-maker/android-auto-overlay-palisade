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
    /** 돌아가며 읽는 PID: 흡기 온도, 공기 유량, 연료 레일 압력, EGR, ECU 전압, 실제 토크, DPF 온도, 배기 온도, 대기압 */
    public static final String[] SLOW = {"7C", "8B", "0F", "10", "23", "2C", "42", "7C", "8B", "62", "78", "33", "85", "A4"};

    /** PID → 수집기 출력 키 */
    public static String key(String pid) {
        String[][] m = {{"0D", "obdSpeed"}, {"5E", "obdFuel"}, {"0B", "obdMap"}, {"04", "obdLoad"}, {"11", "obdThr"},
                {"0F", "obdIat"}, {"10", "obdMaf"}, {"23", "obdRail"}, {"2C", "obdEgr"}, {"42", "obdVolt"},
                {"62", "obdTorque"}, {"7C", "obdDpf"}, {"78", "obdEgt"}, {"33", "obdBaro"}, {"8B", "obdRegen"}, {"85", "obdUrea"}, {"0C", "obdRpm"}, {"A4", "obdGear"}};
        for (String[] x : m) if (x[0].equals(pid)) return x[1];
        return null;
    }

    /**
     * ECU 별 "41 pid" 뒤의 데이터 바이트 (헤더 켜짐 ATH1, 공백 꺼짐 ATS0 응답).
     * 한 프레임(PCI 0N)과 여러 프레임(ISO-TP 1LLL + 2N…)을 모두 풉니다. 엔진 ECU(7E8)가 맨 앞입니다.
     */
    public static java.util.Map<String, int[]> dataAll(String resp, String pid) {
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
            if (!d.startsWith("41" + pid)) continue;
            int[] b = new int[len - 2];
            for (int k = 0; k < b.length; k++) b[k] = Integer.parseInt(d.substring(4 + 2 * k, 6 + 2 * k), 16);
            outMap.put(hdr, b);
        }
        return outMap;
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
        if ("0F".equals(pid)) return String.valueOf(a - 40);
        if ("62".equals(pid)) return String.valueOf(a - 125);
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
        if ("23".equals(pid)) return String.valueOf(ab * 10);
        if ("42".equals(pid)) return f2(ab / 1000.0);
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
