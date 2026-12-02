package com.palisade.aawidget;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 수집기가 보낸 "key=value;..." 한 줄을 읽어 상태 창에 쓸 글자로 바꿉니다.
 * 안드로이드 API를 쓰지 않아 PC에서 시험할 수 있습니다.
 */
public final class VehicleState {

    /** 값이 이보다 오래되면 "연결 중"으로 봅니다. */
    public static final long STALE_MS = 6000L;

    public final Map<String, String> v = new HashMap<String, String>();
    public final long time;

    private VehicleState(long time) {
        this.time = time;
    }

    public static VehicleState parse(String line) {
        long t = 0;
        Map<String, String> m = new HashMap<String, String>();
        if (line != null) {
            for (String part : line.trim().split(";")) {
                int eq = part.indexOf('=');
                if (eq <= 0) continue;
                m.put(part.substring(0, eq).trim(), part.substring(eq + 1).trim());
            }
        }
        try {
            t = Long.parseLong(m.get("t"));
        } catch (Throwable ignored) {
        }
        VehicleState s = new VehicleState(t);
        s.v.putAll(m);
        return s;
    }

    public boolean isFresh(long now) {
        return time > 0 && Math.abs(now - time) < STALE_MS;
    }

    Integer i(String k) {
        String s = v.get(k);
        if (s == null) return null;
        if ("true".equals(s)) return 1;
        if ("false".equals(s)) return 0;
        try {
            return (int) Math.round(Double.parseDouble(s));
        } catch (Throwable t) {
            return null;
        }
    }

    Double d(String k) {
        String s = v.get(k);
        if (s == null) return null;
        try {
            return Double.parseDouble(s);
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------ 표시값

    /** 주행가능거리 "198 km" */
    public String range() {
        Integer r = i("range");
        if (r == null || r < 0 || r > 2000) return "--";
        return r + " km";
    }

    /** 누적주행거리 "48,214 km" (0 이거나 값이 없으면 null) */
    public String odometer() {
        Double o = d("odo");
        if (o == null || o <= 0 || o > 2000000) return null;
        return String.format(Locale.US, "%,d km", Math.round(o));
    }

    /**
     * 에어컨 설정 온도 "22°". getTemperatureC(키 outC)는 이름과 달리 외기온이 아니라 설정 온도입니다
     * (실차 확인, 2026-12-02). 실제 외기온은 ambient() 입니다.
     * 키 이름은 이전 수집기와 맞추려고 outC 그대로 둡니다.
     */
    public String acTemp() {
        Double c = d("outC");
        if (c == null || c < 14 || c > 33) return "--";
        return trim(c) + "°";
    }

    /** 실제 외기온 "14°" (공조 알림 DatcStatus.mAmbientTempC, 수집기 0.1.9 부터). 없으면 null */
    public String ambient() {
        Double c = d("ambient");
        if (c == null || c < -40 || c > 60) return null;
        return trim(c) + "°";
    }

    /** 냉각수 온도 "84°" (HSAdvancedACN.engineTemperature_value, 시동 중 5초마다). 없으면 null */
    public String coolant() {
        Double c = d("coolant");
        if (c == null || c < -40 || c > 150) return null;
        return Math.round(c) + "°";
    }

    /** 엔진 회전수 "790 rpm" (시동 중 5초마다). 없으면 null */
    public String rpm() {
        Integer r = i("rpm");
        if (r == null || r < 0 || r > 9000) return null;
        return r + " rpm";
    }

    /** 12V 충전률 "68%" */
    public String battery() {
        Integer b = i("bat12v");
        if (b == null || b <= 0 || b > 100) return "--";
        return b + "%";
    }

    /**
     * 연료: 이 차에서 연료량을 직접 주는 값은 찾지 못했습니다. getFuelDispLvl 은 주유 전(주행가능 212 km)과
     * 주유 후(872 km)에 똑같이 13 이라 연료량이 아닙니다. getFuelLevel, getFuelTankRatio 는 늘 0 입니다.
     * 그래서 주행가능거리로 봅니다: 사용자가 가득 주유한 뒤 저장한 주행가능거리를 100% 로 보고
     * 지금 주행가능거리와 비율을 냅니다. 저장 전에는 비율을 만들지 않습니다(값을 지어내지 않음).
     */
    public Integer rangeKm() {
        Integer r = i("range");
        if (r == null || r <= 0 || r > 2000) return null;
        return r;
    }

    /** 0~1 사이 연료 비율 (주행가능거리 ÷ 가득일 때 저장한 주행가능거리). 저장 전이면 -1. */
    public float fuelFraction(int fullRangeKm) {
        Integer r = rangeKm();
        if (r == null || fullRangeKm <= 0) return -1f;
        return Math.min(1f, r / (float) fullRangeKm);
    }

    /** 저장한 가득 값이 있으면 "약 97%", 없으면 "--" */
    public String fuel(int fullRangeKm) {
        float fr = fuelFraction(fullRangeKm);
        if (fr < 0) return "--";
        return "약 " + Math.round(fr * 100) + "%";
    }

    public static final String UREA_WARN = "요소수 경고";

    public boolean batteryLow() {
        Integer b = i("bat12v");
        return b != null && b > 0 && b < 55; // 실차 평소값 67~68%
    }

    // acSet(getSettingAirConTemperature)은 온도가 아니라 단계 번호입니다 (14° + 0.5° × 값: 16 → 22°, 21 → 24.5°).
    // 같은 값을 acTemp()가 °C로 보여 주므로 따로 쓰지 않습니다.

    /**
     * 기어 "P" "R" "N" "D". 이 차는 몇 단인지는 주지 않고 P·R·N 여부만 줍니다(주차 가이드 서비스).
     * 셋 다 아니면 D 로 봅니다. 값이 하나도 없으면 null.
     */
    public String gear() {
        Integer p = i("pgsP"), sp = i("park"), r = i("pgsR"), n = i("pgsN");
        if ((p != null && p == 1) || (sp != null && sp == 1)) return "P";
        if (r != null && r == 1) return "R";
        if (n != null && n == 1) return "N";
        if (p != null || sp != null || r != null || n != null) return "D";
        return null;
    }

    /** 속도 "92 km/h" (P 일 때는 null) */
    public String drive() {
        if ("P".equals(gear())) return null;
        Double sp = d("speed");
        if (sp != null && sp >= 0 && sp < 300) return Math.round(sp) + " km/h";
        return null;
    }

    /** 주차브레이크 체결 (2 = 체결, 1 = 풀림) */
    public boolean epbOn() {
        Integer e = i("epb");
        return e != null && e == 2;
    }

    // 에어컨 켜짐/꺼짐: getAirConOnOffStatus 는 켜져 있을 때도 2 였습니다(실차 0.1.13). 뜻을 몰라 쓰지 않습니다.

    public boolean moving() {
        Double sp = d("speed");
        return sp != null && sp > 5;
    }

    /**
     * 시트 상태 값 풀이 (Gen5W 순정 BCM 규칙, Gen5WLauncher 0.5.0과 같음):
     * 2 = 꺼짐, 3~5 = 통풍 1~3단, 6~8 = 열선 1~3단 (2단짜리 차는 6=1단, 7·8=2단). 0, 15 = 값 없음.
     */
    static String seat(Integer state, Integer option) {
        if (state == null) return null;
        boolean twoStep = option != null && option == 1;
        if (state >= 6 && state <= 8) {
            int lvl = twoStep ? (state == 6 ? 1 : 2) : state - 5;
            return "열선" + lvl;
        }
        if (state >= 3 && state <= 5) return "통풍" + (state - 2);
        return null;
    }

    /** "운전석 열선2 · 조수석 통풍1" (켜진 것이 없으면 null) */
    public String seats() {
        String[][] seats = {{"drvSeat", "drvSeatOpt", "운전석"}, {"astSeat", "astSeatOpt", "조수석"},
                {"rlSeat", "rlSeatOpt", "뒷좌석 왼쪽"}, {"rrSeat", "rrSeatOpt", "뒷좌석 오른쪽"}};
        StringBuilder sb = new StringBuilder();
        for (String[] x : seats) {
            String v = seat(i(x[0]), i(x[1]));
            if (v == null) continue;
            if (sb.length() > 0) sb.append(" · ");
            sb.append(x[2]).append(' ').append(v);
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    /** 경고 목록. 값이 확실할 때만 넣습니다 (창문 3 = 값 없음은 무시). */
    public List<String> warnings() {
        List<String> w = new ArrayList<String>();
        Integer belt = i("drvBelt");
        if (moving() && belt != null && belt == 0) w.add("안전벨트");
        Integer low = i("lowFuel");
        if (low != null && low == 1) w.add("연료 부족");
        Integer urea = i("urea");
        if (urea != null && urea != 0) w.add(UREA_WARN);
        Integer washer = i("washer");
        if (washer != null && washer == 1) w.add("워셔액 부족");
        if (batteryLow()) w.add("12V 배터리 낮음");
        // 바퀴별 공기압 경고 (정상 차에서 넷 다 0). 0 이 아닌 바퀴만 이름을 붙입니다.
        StringBuilder tp = new StringBuilder();
        String[][] tires = {{"tpFl", "앞왼"}, {"tpFr", "앞오"}, {"tpRl", "뒤왼"}, {"tpRr", "뒤오"}};
        for (String[] t : tires) {
            Integer x = i(t[0]);
            if (x != null && x != 0) tp.append(tp.length() > 0 ? "·" : "").append(t[1]);
        }
        if (tp.length() > 0) w.add("타이어 공기압 " + tp);
        Integer tread = i("tread");
        if (tread != null && tread != 0) w.add("타이어 점검");
        Integer oil = i("engOil");
        if (oil != null && oil != 0) w.add("엔진오일 경고");
        int open = 0;
        for (String k : new String[]{"wFl", "wFr", "wRl", "wRr"}) {
            Integer x = i(k);
            if (x != null && x == 1) open++;
        }
        if (open > 0) w.add("창문 " + open + "개 열림");
        Integer sr = i("sunroof");
        // 0 = 닫힘. 3 도 닫힌 채로 나왔습니다(실차 0.1.14). 1 만 열림으로 봅니다.
        if (sr != null && sr == 1) w.add("선루프 열림");
        return w;
    }

    /** 둘째 줄: "P · 운전석 열선2 · 누적 48,214 km" */
    /** 상태 창에서 켜고 끌 수 있는 항목 {키, 설정 화면 이름}. */
    /** {키, 설정 화면 이름, 처음 설치했을 때 켜짐/꺼짐} */
    public static final String[][] ITEMS = {
            {"range", "주행가능거리", "on"}, {"fuel", "연료", "on"}, {"outside", "에어컨 설정 온도", "on"},
            {"battery", "12V 배터리", "on"}, {"gear", "기어 P·R·N·D", "on"}, {"drive", "속도", "on"},
            {"epb", "주차브레이크", "on"}, {"ambient", "외기온", "on"}, {"coolant", "냉각수 온도", "on"}, {"rpm", "엔진 회전수", "on"},
            {"seats", "시트 열선·통풍", "on"}, {"odo", "누적주행거리", "on"}, {"warn", "경고", "on"}, {"urea", "요소수 경고", "on"},
            {"mediaInfo", "곡 제목·가수", "on"}, {"mediaButtons", "재생 버튼", "on"},
            {"fuelBar", "연료 막대", "on"}, {"labels", "값 아래 작은 이름", "on"},
            {"trip", "이번 주행 거리", "off"}, {"runTime", "운행 시간", "off"}, {"driveTime", "주행 시간", "off"},
            {"idleTime", "공회전 시간", "off"}, {"eco", "순간 연비", "off"}, {"accel", "가속 페달", "off"},
            {"steer", "조향각", "off"}, {"longAcc", "앞뒤 가속도", "off"}, {"belts", "안전벨트", "off"},
    };

    public static boolean defaultOn(String key) {
        for (String[] it : ITEMS) if (it[0].equals(key)) return "on".equals(it[2]);
        return false;
    }

    static String hm(Integer sec) {
        if (sec == null || sec < 0 || sec > 7 * 24 * 3600) return null;
        int m = sec / 60;
        return m >= 60 ? (m / 60) + "시간 " + (m % 60) + "분" : m + "분";
    }

    /** 셋째 줄: 켠 추가 항목만. 값이 없으면 그 항목은 뺍니다. */
    public String extraLine(java.util.Set<String> hidden) {
        List<String> parts = new ArrayList<String>();
        if (!hidden.contains("trip")) {
            Double o = d("odo"), st = d("startOdo");
            if (o != null && st != null && o > 0 && st > 0 && o >= st && o - st < 5000) {
                parts.add("이번 주행 " + trim(o - st) + " km");
            }
        }
        if (!hidden.contains("runTime") && hm(i("runTime")) != null) parts.add("운행 " + hm(i("runTime")));
        if (!hidden.contains("driveTime") && hm(i("driveTime")) != null) parts.add("주행 " + hm(i("driveTime")));
        if (!hidden.contains("idleTime") && hm(i("idleTime")) != null) parts.add("공회전 " + hm(i("idleTime")));
        if (!hidden.contains("eco")) {
            Double e = d("curEco");
            if (e != null && e > 0 && e < 100) parts.add("순간 연비 " + trim(e) + " km/L");
        }
        if (!hidden.contains("accel")) {
            Double a = d("accel");
            if (a != null && a >= 0 && a <= 100) parts.add("가속 페달 " + Math.round(a) + "%");
        }
        if (!hidden.contains("steer")) {
            Double s = d("steer");
            if (s != null && Math.abs(s) <= 1080) parts.add("조향 " + trim(s) + "°");
        }
        if (!hidden.contains("longAcc")) {
            Double g = d("longAcc");
            if (g != null && Math.abs(g) < 5) parts.add(String.format(Locale.US, "가속도 %.2fg", g));
        }
        if (!hidden.contains("belts")) {
            Integer db = i("drvBelt"), ab = i("asstBelt");
            if (db != null || ab != null) {
                parts.add("벨트 운전석 " + (db == null ? "--" : db == 1 ? "체결" : "풀림")
                        + " · 조수석 " + (ab == null ? "--" : ab == 1 ? "체결" : "풀림"));
            }
        }
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(p);
        }
        return sb.toString();
    }

    public String detailLine() {
        return detailLine(java.util.Collections.<String>emptySet());
    }

    /** hidden 에 든 항목(gear, drive, epb, seats, odo)은 빼고 만듭니다. */
    public String detailLine(java.util.Set<String> hidden) {
        StringBuilder sb = new StringBuilder();
        String g = hidden.contains("gear") ? null : gear();
        if (g != null) sb.append(g);
        String dr = hidden.contains("drive") ? null : drive();
        if (dr != null) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(dr);
        }
        String am = hidden.contains("ambient") ? null : ambient();
        if (am != null) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("외기 ").append(am);
        }
        String co = hidden.contains("coolant") ? null : coolant();
        if (co != null) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("냉각수 ").append(co);
        }
        String rp = hidden.contains("rpm") ? null : rpm();
        if (rp != null) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(rp);
        }
        if (!hidden.contains("epb") && epbOn()) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("주차브레이크");
        }
        String s = hidden.contains("seats") ? null : seats();
        if (s != null) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(s);
        }
        String o = hidden.contains("odo") ? null : odometer();
        if (o != null) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("누적 ").append(o);
        }
        return sb.toString();
    }

    static String trim(double x) {
        if (Math.abs(x - Math.round(x)) < 0.05) return String.valueOf(Math.round(x));
        return String.format(Locale.US, "%.1f", x);
    }
}
