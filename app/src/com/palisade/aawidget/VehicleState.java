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
        s.canBackfill();
        s.headUnitTpms();
        return s;
    }

    /**
     * 1.5.0: 헤드유닛 hscan_mux CAN(수집기 CanLive)에서 온 can* 값으로 빈 칸을 채웁니다.
     * 순정 서비스가 값을 주면 그대로 두고, 없거나 못 받던 것만 CAN 값으로 메웁니다
     * (요소수·DPF·주행가능거리·연료·냉각수·오일온도·외기온·속도·회전수·기어·경고등 등).
     * 5W(P11) 길안내 프로젝트가 이 값들을 받던 바로 그 경로입니다.
     */
    void canBackfill() {
        fill("coolant", "canCoolant");
        fill("rpm", "canRpm");
        fill("ambient", "canOutT");
        fill("speed", "canSpeed");
        fill("obdOilT", "canOilT");
        // 주행가능거리: 순정 range 가 없거나 범위를 벗어나면 CAN 의 주행가능거리(canDte, km)를 씁니다.
        Integer r = i("range");
        String dte = v.get("canDte");
        if ((r == null || r <= 0 || r > 2000) && dte != null) v.put("range", dte);
        // 저연료 경고 플래그
        if (v.get("lowFuel") == null && v.get("canLowFuel") != null) v.put("lowFuel", v.get("canLowFuel"));
    }

    /** dst 키가 비어 있으면 src 값으로 채웁니다 (원래 값이 있으면 건드리지 않음). */
    private void fill(String dst, String src) {
        if (v.get(dst) == null && v.get(src) != null) v.put(dst, v.get(src));
    }

    /** CAN 요소수 잔량 "12.5 L" (디젤, hscan_mux). 없으면 null. */
    public String ureaCan() {
        Double l = d("canUrea");
        if (l == null || l < 0 || l > 100) return null;
        return trim(l) + " L";
    }

    /** CAN 요소수 잔여 주행거리 "1,840 km". 없으면 null. */
    public String ureaKm() {
        Integer km = i("canUreaKm");
        if (km == null || km <= 0 || km > 25000) return null;
        return String.format(Locale.US, "%,d km", km);
    }

    /** CAN DPF 경고등: 2 이상이면 켜짐. 없으면 null. */
    public Integer dpfLamp() {
        return i("canDpfLamp");
    }

    /** CAN TPMS 경고등: 2 이상이면 켜짐. 없으면 null. */
    public Integer tpmsLamp() {
        return i("canTpmsLamp");
    }

    /**
     * 1.4.4: OBD 로 TPMS 를 못 받는 차(가솔린 LX2 로그 2026-12-16: 7A0·770·7DF 의 22 C00B·C002 모두 NO DATA)는
     * 헤드유닛이 CAN 으로 직접 받는 순정 값 huTpP (getTpmsPress, "앞왼/앞오/뒤왼/뒤오") 로 타이어 칸을 채웁니다.
     * 단위는 값 크기로 고릅니다: 넷 다 15~70 이면 psi, 100~483 이면 kPa. 그 밖(0 = 센서 값 없음 등)은 쓰지 않습니다.
     * 순정 온도(huTpT)는 단위 확인 전이라 쓰지 않습니다. OBD 값이 있으면 OBD 를 먼저 씁니다.
     */
    void headUnitTpms() {
        if (v.get("obdTpFl") != null) return;
        String raw = v.get("huTpP");
        if (raw == null) return;
        String[] w = raw.split("/");
        if (w.length < 4) return;
        double[] p = new double[4];
        boolean psi = true, kpa = true;
        try {
            for (int k = 0; k < 4; k++) {
                p[k] = Double.parseDouble(w[k].trim());
                if (p[k] < 15 || p[k] > 70) psi = false;
                if (p[k] < 100 || p[k] > 483) kpa = false;
            }
        } catch (Throwable e) {
            return;
        }
        if (!psi && !kpa) return;
        String[] key = {"Fl", "Fr", "Rl", "Rr"};
        for (int k = 0; k < 4; k++)
            v.put("obdTp" + key[k], String.format(java.util.Locale.US, "%.1f", psi ? p[k] : p[k] / 6.895));
        v.put("tpmsSrc", "hu");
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
    public static final String DPF_WARN = "DPF 재생 중";

    /** DPF 재생 중: PID 8B 재생 비트, 또는 DPF 입구 온도(PID 7C) 450°C 이상 (공회전 117°C, 재생 때 보통 500~600°C) */
    public boolean dpfRegen() {
        Integer r = i("obdRegen");
        if (r != null && r == 1) return true;
        Double t = d("obdDpf");
        return t != null && t >= 450 && t < 1000;
    }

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
    /**
     * 드라이브 모드 번호 → 이름 (실차 확인 2026-12-06: 0 컴포트, 1 스포츠, 2 에코, 5 스마트).
     * 이름이 없는 번호는 "모드 3" 처럼 번호를 보여 줍니다.
     */
    static final java.util.Map<Integer, String> DRIVE_MODE_NAMES = new java.util.HashMap<Integer, String>();
    /** 험로 모드 번호 → 이름 (실차 확인 2026-12-06: 1 SNOW, 2 SAND, 3 MUD). */
    static final java.util.Map<Integer, String> TERRAIN_NAMES = new java.util.HashMap<Integer, String>();

    static {
        DRIVE_MODE_NAMES.put(0, "컴포트");
        DRIVE_MODE_NAMES.put(1, "스포츠");
        DRIVE_MODE_NAMES.put(2, "에코");
        DRIVE_MODE_NAMES.put(5, "스마트");
        TERRAIN_NAMES.put(1, "SNOW");
        TERRAIN_NAMES.put(2, "SAND");
        TERRAIN_NAMES.put(3, "MUD");
    }

    static boolean validMode(Integer m) {
        return m != null && m >= 0 && m < 15;
    }

    /** "스포츠", 모르는 번호는 "모드 3", 험로 모드가 켜져 있으면 "험로 MUD". 값이 없으면 null. */
    public String driveMode() {
        Integer t = i("terrain");
        if (validMode(t) && t > 0) {
            String tn = TERRAIN_NAMES.get(t);
            return "험로 " + (tn != null ? tn : String.valueOf(t));
        }
        Integer m = i("dm"); // 1.2.5: 수집기가 고른 가장 최근 값
        if (!validMode(m)) m = i("dmCur");
        if (!validMode(m)) return null;
        String n = DRIVE_MODE_NAMES.get(m);
        return n != null ? n : "모드 " + m;
    }

    public String gear() {
        Integer p = i("pgsP"), sp = i("park"), r = i("pgsR"), n = i("pgsN");
        if ((p != null && p == 1) || (sp != null && sp == 1)) return "P";
        if (r != null && r == 1) return "R";
        if (n != null && n == 1) return "N";
        if (p != null || sp != null || r != null || n != null) {
            // OBD PID A4 가 단수를 주면 "D6" 처럼 붙입니다 (주던 차에서만).
            Integer g = i("obdGearX"); // 변속기 22 01A4 (OBDb 정의)
            if (g == null) g = i("obdEcuGear"); // 엔진 쪽 기어 22 ED05 (OBDb 정의, 실차 확인 2026-12-06)
            if (g == null) g = i("obdGear");
            return g != null && g >= 1 && g <= 10 ? "D" + g : "D";
        }
        // 1.5.0: 순정 주차 서비스가 값을 안 줄 때 CAN 기어(canGear = P·R·N·D·S·M)를 씁니다.
        String cg = v.get("canGear");
        if (cg != null && cg.length() > 0) return cg;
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

    /** 1.2.5: 앞좌석은 순정 음성 처리 앱처럼 VR 알림 값을 먼저 씁니다 (BCM 조회는 알림 전엔 0). */
    Integer seatState(String key) {
        Integer v = "drvSeat".equals(key) ? i("vrDrvSeat") : "astSeat".equals(key) ? i("vrAstSeat") : null;
        return v != null ? v : i(key);
    }

    /** 1.5.1: 핸들 열선 (순정 알림 "핸들,뒷유리"의 첫 값). 1 켜짐, 0 꺼짐 또는 아직 안 온 기본값, null 모름. */
    public Integer steerHeat() {
        String r = v.get("steerHeat");
        if (r == null) return null;
        String x = r.split(",")[0].trim();
        return "1".equals(x) ? Integer.valueOf(1) : "0".equals(x) ? Integer.valueOf(0) : null;
    }

    Integer seatOpt(String key) {
        Integer v = "drvSeatOpt".equals(key) ? i("vrDrvOpt") : "astSeatOpt".equals(key) ? i("vrAstOpt") : null;
        return v != null ? v : i(key);
    }

    /** "운전석 열선2 · 조수석 통풍1" (켜진 것이 없으면 null) */
    public String seats() {
        String[][] seats = {{"drvSeat", "drvSeatOpt", "운전석"}, {"astSeat", "astSeatOpt", "조수석"},
                {"rlSeat", "rlSeatOpt", "뒷좌석 왼쪽"}, {"rrSeat", "rrSeatOpt", "뒷좌석 오른쪽"}};
        StringBuilder sb = new StringBuilder();
        for (String[] x : seats) {
            String v = seat(seatState(x[0]), seatOpt(x[1]));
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
        Integer canUreaWarn = i("canUreaWarn");
        if ((urea != null && urea != 0) || (canUreaWarn != null && canUreaWarn > 0)) w.add(UREA_WARN);
        if (dpfRegen()) w.add(DPF_WARN);
        // 1.5.0: CAN DPF 경고등 (hscan_mux). 재생 중(dpfRegen, OBD)과 별개의 순정 경고등입니다.
        Integer dl = dpfLamp();
        if (dl != null && dl >= 2 && !dpfRegen()) w.add("DPF 경고등");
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
        // 1.5.0: 바퀴별 값이 없을 때만 CAN TPMS 경고등으로 알립니다.
        Integer tl = tpmsLamp();
        if (tp.length() == 0 && tl != null && tl >= 2) w.add("타이어 공기압 경고등");
        Integer tread = i("tread");
        if (tread != null && tread != 0) w.add("타이어 점검");
        Integer oil = i("engOil");
        if (oil != null && oil != 0) w.add("엔진오일 경고");
        // 창문 열림 (사용자 요청 2026-12-12)·선루프 열림 (2026-12-03) 은 경고에서 뺐습니다.
        return w;
    }

    /**
     * 줄을 고를 수 있는 값 {키, 설정 화면 이름, 큰 칸 아래 이름, 처음 설치했을 때 줄}.
     * 줄: 1 = 큰 글씨 줄, 2 = 둘째 줄, 3 = 셋째 줄, 0 = 끔. 같은 줄 안에서는 이 목록 순서대로 나옵니다.
     */
    /** 지금 재생 중인 곡 "제목 - 가수" (위젯이 곡 정보 알림에서 넣어 줌, 1.0.3). */
    public static volatile String nowPlaying;

    /** VALUES 안에서 key 의 자리 번호 (순서 저장 기본값용). 없으면 끝 번호. */
    public static int valueIndex(String key) {
        for (int i = 0; i < VALUES.length; i++) if (VALUES[i][0].equals(key)) return i;
        return VALUES.length;
    }

    /** 1.2.6: 위젯 항목 목록. 기본 목록 + (개인빌드) 순정 신호 중 값이 나온 것 (x_ 키). */
    public static volatile String[][] VALUES;

    /** 1.2.6 개인빌드: 값이 나온 순정 신호 x_<서비스>_<함수> 를 항목 목록 끝에 붙입니다 (기본은 끔). */
    public static synchronized void setExtras(java.util.Collection<String> xkeys) {
        java.util.List<String[]> l = new java.util.ArrayList<String[]>(java.util.Arrays.asList(BASE_VALUES));
        if (xkeys != null) for (String k : new java.util.TreeSet<String>(xkeys)) {
            if (k == null || !k.startsWith("x_")) continue;
            l.add(new String[]{k, xName(k), xShort(k), "0"});
        }
        VALUES = l.toArray(new String[0][]);
    }

    static final String[][] X_SVC = {{"bcm", "차체(BCM)"}, {"datc", "공조"}, {"usm", "차량설정"}, {"clu", "계기판"},
            {"tmu", "텔레매틱스"}, {"sys", "시스템"}, {"pgs", "주차"}, {"hev", "하이브리드"}, {"vop", "차량옵션"},
            {"vr", "음성"}, {"spt", "스포츠"}, {"hs", "CAN"}};

    /** "x_bcm_getBatSoc_M" → "순정 차체(BCM) · getBatSoc_M" */
    public static String xName(String k) {
        String[] p = k.split("_", 3);
        if (p.length < 3) return k;
        String svc = p[1];
        for (String[] x : X_SVC) if (x[0].equals(p[1])) svc = x[1];
        return "순정 " + svc + " · " + p[2];
    }

    /** 칸 아래 작은 이름: 함수 이름에서 get/is/has 를 뗀 앞 12자. */
    public static String xShort(String k) {
        String[] p = k.split("_", 3);
        String m = p.length < 3 ? k : p[2].replaceFirst("^(get|is|has)", "");
        return m.length() > 12 ? m.substring(0, 12) : m;
    }

    public static boolean isX(String k) {
        return k != null && k.startsWith("x_");
    }

    public static final String[][] BASE_VALUES = {
            {"range", "주행가능거리", "주행가능", "1"}, {"fuel", "연료", "연료(추정)", "1"},
            {"media", "곡 정보 (제목 - 가수)", "곡", "0"},
            {"outside", "에어컨 설정 온도", "에어컨 설정", "1"}, {"battery", "12V 배터리", "12V 배터리", "1"},
            {"gear", "기어 P·R·N·D", "기어", "2"}, {"drive", "속도", "속도", "2"},
            {"ambient", "외기온", "외기", "2"}, {"coolant", "냉각수 온도", "냉각수", "2"}, {"rpm", "엔진 회전수", "회전수", "2"},
            {"driveMode", "드라이브 모드", "모드", "2"},
            {"epb", "주차브레이크", "주차브레이크", "2"}, {"seats", "시트 열선·통풍", "시트", "2"}, {"odo", "누적주행거리", "누적", "2"},
            {"camera", "단속 카메라·구간단속 (순정 내비)", "단속", "2"},
            {"obdToggle", "OBD 연결 켜기/끄기 버튼", "", "0"},
            {"trip", "이번 주행 거리", "이번 주행", "0"}, {"runTime", "운행 시간", "운행", "0"}, {"driveTime", "주행 시간", "주행", "0"},
            {"idleTime", "공회전 시간", "공회전", "0"}, {"eco", "연비", "연비", "0"}, {"accel", "가속 페달", "가속 페달", "0"},
            {"steer", "조향각", "조향", "0"}, {"longAcc", "앞뒤 가속도", "가속도", "0"}, {"belts", "안전벨트", "벨트", "0"},
            // 블루투스 OBD 어댑터 값 (수집기 0.1.11 부터, 어댑터가 연결됐을 때만 나옴)
            {"boost", "부스트 압력 (OBD)", "부스트", "3"}, {"fuelRate", "연료 소비량 (OBD)", "연료 소비", "3"},
            {"intake", "흡기 온도 (OBD)", "흡기", "3"}, {"instEco", "순간 연비 (OBD)", "순간 연비", "0"},
            {"load", "엔진 부하 (OBD)", "부하", "0"}, {"throttle", "스로틀 (OBD)", "스로틀", "0"},
            {"maf", "공기 유량 (OBD)", "공기 유량", "0"}, {"rail", "연료 레일 압력 (OBD)", "레일 압력", "0"},
            {"egr", "EGR (OBD)", "EGR", "0"}, {"ecuVolt", "ECU 전압 (OBD)", "전압", "0"},
            {"torque", "엔진 토크 (OBD)", "토크", "0"}, {"dpf", "DPF 온도 (OBD)", "DPF", "0"},
            {"egt", "배기 온도 (OBD)", "배기", "0"}, {"atfTemp", "미션오일 온도 (OBD)", "미션오일", "0"},
            {"fuelTemp", "연료 온도 (OBD)", "연료 온도", "0"},
            {"tpms", "타이어 공기압 (OBD, 앞·앞 / 뒤·뒤)", "공기압 psi", "3"}, {"tireTemp", "타이어 온도 (OBD)", "타이어", "0"},
            {"batSoh", "12V 배터리 수명 (OBD)", "배터리 수명", "3"}, {"batSoc", "12V 배터리 충전량 (OBD)", "배터리 충전", "0"},
            {"crankTq", "크랭크 토크 (OBD)", "크랭크 토크", "0"},
            {"batTemp", "12V 배터리 온도 (OBD)", "배터리", "0"},
            {"dpfDist", "DPF 재생 후 주행거리 (OBD)", "재생 후", "3"}, {"dpfDp", "DPF 차압 (OBD)", "DPF 차압", "0"},
            {"dpfReq", "매연 재생요청 횟수 (OBD)", "재생요청", "0"}, {"dpfCnt", "DPF 재생 횟수 (OBD)", "DPF 재생", "0"},
            {"dpfFuel", "재생 후 연료 사용 (OBD)", "재생 후 연료", "0"}, {"ureaLvl", "요소수 잔량 (OBD)", "요소수", "3"},
            // 1.5.0: 헤드유닛 CAN(hscan_mux) 에서 직접 받는 요소수 (순정 서비스로는 못 받던 값)
            {"ureaCan", "요소수 잔량 (CAN)", "요소수", "2"}, {"ureaKm", "요소수 잔여거리 (CAN)", "요소수 거리", "0"},
            // 1.0.2 추가 OBD 값
            {"batAmp", "12V 배터리 전류 (OBD, 시험)", "배터리 전류", "0"},
            {"batCharge", "12V 충전·방전 전류 (OBD)", "충전 전류", "0"},
            // 1.0.3: 읽고 있던 나머지 OBD 값도 모두 항목으로
            {"obdSpeed", "차속 (OBD)", "OBD 차속", "0"}, {"obdRpm", "엔진 회전수 (OBD)", "OBD 회전수", "0"},
            {"baro", "대기압 (OBD)", "대기압", "0"}, {"map", "흡기 압력 절대값 (OBD)", "흡기 압력", "0"},
            {"regen", "DPF 재생 상태 (OBD)", "DPF 재생", "0"}, {"obdGearNo", "변속 단수 (OBD)", "단수", "0"}, {"batVolt", "12V 배터리 전압 (OBD 센서)", "배터리 전압", "0"},
            {"injTiming", "연료 분사 시기 (OBD)", "분사 시기", "0"}, {"demandTq", "운전자 요구 토크 (OBD)", "요구 토크", "0"},
            {"egrErr", "EGR 오차 (OBD)", "EGR 오차", "0"}, {"clrDist", "고장코드 지운 뒤 거리 (OBD)", "지운 뒤", "0"},
            // 1.0.3 추가 OBD 값 (OBDb 정의, 실차 캡처 값과 맞춤)
            {"soot", "DPF 매연 포집량 (OBD)", "매연", "0"}, {"sulfur", "DPF 황 누적량 g (OBD)", "황 누적", "0"},
            {"exhFlow", "배기가스 체적 유량 (OBD)", "배기 유량", "0"}, {"dpfLastKm", "마지막 DPF 재생 때 주행거리 (OBD)", "마지막 재생", "0"},
            {"fuelL", "연료량 리터 (OBD 계기판)", "연료량", "0"}, {"clusterV", "계기판 전압 (OBD)", "계기판 전압", "0"},
            {"oilTemp", "엔진오일 온도 (OBD, 시험)", "엔진오일", "0"},
            {"catTemp", "촉매 온도 (OBD, 가솔린)", "촉매", "0"}, {"fuelTrim", "연료 보정 (OBD, 가솔린)", "연료 보정", "0"},
            {"timing", "점화 시기 (OBD, 가솔린)", "점화 시기", "0"}, {"fuelPct", "연료 잔량 % (OBD, 가솔린)", "연료 잔량", "0"},
            {"lights", "전조등 상향·하향 (OBD)", "전조등", "0"},
            {"climate", "공조 상태 (풍량·방향·AUTO·A/C)", "공조", "0"}, {"fanLevel", "공조 풍량", "풍량", "0"},
            {"turnSig", "비상등 (시험)", "비상등", "0"},
            // 1.2.9 개인빌드 전용 제어 버튼 (누를 때 한 번만 보냄). 일반 빌드 목록에는 안 나옴.
            // 1.3.3: 공조 제어(에어컨·온도·시트·핸들 열선·김서림) 버튼은 실차에서 안 먹혀 뺐습니다 (형 2026-12-16).
            {"c_hazard", "비상등 켜기/끄기 버튼 (개인빌드)", "", "0"},
    };

    /**
     * 1.2.9 개인빌드: 방향지시등·비상등 (조회만). 순정 CAN 서비스의 램프 상태 조회
     * getLeft/RightFrontLampStatus·RearLampStatus (전체 신호 x_hs_…) 를 씁니다. 1 = 켜짐으로 봅니다 (실차 확인 전).
     * 깜빡이므로 마지막으로 켜진 뒤 1.2초 동안은 켜진 것으로 봅니다. 값이 하나도 없으면 null (칸 숨김).
     */
    static long turnL, turnR;

    public String turnSig() {
        // 1.4.6: 순정 BCM 알림 onLampStatusChanged(미등, 전조등, 안개등, 비상등) 의 4번째 값.
        // 순정 BCMConstants.LampState: 0 = 꺼짐, 1 = 켜짐. 좌·우 방향지시등은 헤드유닛에 신호가 없습니다.
        String raw = v.get("lampSt");
        if (raw == null) return null;
        String[] p = raw.split(",");
        if (p.length < 4) return null;
        try {
            return (Integer.parseInt(p[3].trim()) & 0xF) != 0 ? "비상등" : "꺼짐";
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static boolean isCtl(String k) {
        return k != null && k.startsWith("c_");
    }

    /** 제어 버튼 칸 글자. OverlayService 가 눌린 상태·색을 덧입힙니다. */
    public String ctlText(String k) {
        if ("c_seatDrv".equals(k) || "c_seatAst".equals(k)) {
            String who = "c_seatDrv".equals(k) ? "운전석" : "동승석";
            Integer st = seatState("c_seatDrv".equals(k) ? "drvSeat" : "astSeat");
            String lv = seat(st, null);
            return who + " " + (lv == null ? "꺼짐" : lv);
        }
        if ("c_tempDn".equals(k)) return "온도 ▼";
        if ("c_tempUp".equals(k)) return "온도 ▲";
        if ("c_ac".equals(k)) return "에어컨";
        if ("c_htrstr".equals(k)) return "핸들 열선";
        if ("c_defrost".equals(k)) return "김서림";
        if ("c_hazard".equals(k)) return "비상등";
        return k;
    }

    /** 다음 시트 단계: 꺼짐 → 열선1·2·3 → 통풍1·2·3 → 꺼짐 (값 2 끔, 3~5 통풍, 6~8 열선). */
    public int nextSeat(String k) {
        Integer st = seatState("c_seatDrv".equals(k) ? "drvSeat" : "astSeat");
        int c = st == null ? 2 : st;
        if (c == 6) return 7;
        if (c == 7) return 8;
        if (c == 8) return 3;
        if (c == 3) return 4;
        if (c == 4) return 5;
        if (c == 5) return 2;
        return 6;
    }

    static {
        setExtras(null); // BASE_VALUES 뒤에 있어야 합니다 (정적 초기화 순서)
    }

    /** 켜고 끄기만 하는 항목 {키, 설정 화면 이름, 처음 설치했을 때 켜짐/꺼짐} */
    public static final String[][] ITEMS = {
            {"warn", "경고 줄", "on"}, {"dpfWarn", "DPF 재생 경고 (OBD)", "on"}, {"dpfVoice", "DPF 재생 음성 안내", "on"}, {"alertPopup", "경고 팝업 (가운데 5초)", "on"}, {"urea", "요소수 경고", "on"},
            {"fuelBar", "연료 막대", "on"}, {"labels", "큰 값 아래 작은 이름", "on"},
    };

    public static boolean defaultOn(String key) {
        for (String[] it : ITEMS) if (it[0].equals(key)) return "on".equals(it[2]);
        return false;
    }

    public static int defaultLine(String key) {
        for (String[] it : VALUES) if (it[0].equals(key)) return Integer.parseInt(it[3]);
        return 0;
    }

    /** 위젯 칸 버튼 (1.0.4): 설정에서 OBD 연결을 끄면 "○ OBD 꺼짐", 아니면 "● OBD 켜짐". */
    /** 1.2.4: OBD 가 TPMS 후보 경로를 모두 시험했는데 아무도 답하지 않은 차 (obdTpmsVia=none). 이때 TPMS 항목을 숨깁니다. */
    public boolean tpmsNone() {
        return "none".equals(v.get("obdTpmsVia")) && !"hu".equals(v.get("tpmsSrc"));
    }

    /** TPMS 를 답한 경로 ("7A0 C00B" 등) 를 찾은 차. */
    public boolean tpmsFound() {
        String x = v.get("obdTpmsVia");
        return x != null && x.length() > 0 && !"none".equals(x);
    }

    public static boolean tpmsKey(String k) {
        return "tpms".equals(k) || "tireTemp".equals(k);
    }

    /** 1.2.4: 항목이 읽는 확장 코드(22 DID). OBD 가 이 차에서 어느 모듈도 답하지 않는다고 알린 DID 의 항목은 숨깁니다. */
    static final String[][] ITEM_DID = {
            {"ED03", "dpfDist", "dpfDp", "dpfReq", "dpfCnt", "dpfFuel", "dpfLastKm"},
            {"ED27", "batSoh", "batSoc", "batTemp", "batAmp", "batVolt", "batCharge"},
            {"ED01", "fuelTemp"}, {"ED94", "soot"}, {"ED29", "sulfur"}, {"E0F1", "exhFlow"}, {"ED07", "oilTemp"},
            {"B002", "fuelL", "clusterV"}, {"BC09", "lights"}, {"ED05", "crankTq"}, {"01A0", "atfTemp"}};

    /** 이 차에서 답이 없어 숨길 항목 키들 (TPMS 포함). */
    public java.util.Set<String> unsupported() {
        java.util.Set<String> out = new java.util.HashSet<String>();
        if (tpmsNone()) {
            out.add("tpms");
            out.add("tireTemp");
        }
        String nd = v.get("obdNoDid");
        if (nd != null && nd.length() > 0) {
            java.util.List<String> dead = java.util.Arrays.asList(nd.split(","));
            for (String[] row : ITEM_DID)
                if (dead.contains(row[0])) for (int i = 1; i < row.length; i++) out.add(row[i]);
        }
        return out;
    }

    /** 위 목록을 설정에 저장하는 글자 ("tpms,tireTemp"). */
    public String unsupportedCsv() {
        StringBuilder b = new StringBuilder();
        for (String k : new java.util.TreeSet<String>(unsupported())) b.append(b.length() > 0 ? "," : "").append(k);
        return b.toString();
    }

    public boolean obdDisabled() {
        return "disabled".equals(v.get("obd"));
    }

    public String obdToggle() {
        return obdDisabled() ? "○ OBD 꺼짐" : "● OBD 켜짐";
    }

    /** 연료 보정 칸: "+15.6" / "-1.6" (값 없음 "-"). */
    static String sign(Double x) {
        if (x == null) return "-";
        return (x > 0 ? "+" : "") + String.format(Locale.US, "%.1f", x);
    }

    public static String bigLabel(String key) {
        for (String[] it : VALUES) if (it[0].equals(key)) return it[2];
        return key;
    }

    /** 작은 글씨 줄에 쓰는 글자 ("외기 14°"). 값이 없으면 null. fullRangeKm 은 연료 계산용. */
    public String small(String key, int fullRangeKm) {
        if (isCtl(key)) return ctlText(key);
        if ("turnSig".equals(key)) return turnSig() == null ? null : "비상등 " + ("비상등".equals(turnSig()) ? "켜짐" : "꺼짐");
        if (isX(key)) return v.get(key) == null ? null : xShort(key) + " " + v.get(key);
        if ("obdToggle".equals(key)) return obdToggle();
        if ("range".equals(key)) return rangeKm() == null ? null : "주행가능 " + range();
        if ("fuel".equals(key)) return fuelFraction(fullRangeKm) < 0 ? null : "연료 " + fuel(fullRangeKm);
        if ("outside".equals(key)) return "--".equals(acTemp()) ? null : "에어컨 " + acTemp();
        if ("battery".equals(key)) return "--".equals(battery()) ? null : "12V " + battery();
        if ("gear".equals(key)) return gear();
        if ("drive".equals(key)) return drive();
        if ("ambient".equals(key)) return ambient() == null ? null : "외기 " + ambient();
        if ("coolant".equals(key)) return coolant() == null ? null : "냉각수 " + coolant();
        if ("rpm".equals(key)) return rpm();
        if ("epb".equals(key)) return epbOn() ? "주차브레이크" : null;
        if ("driveMode".equals(key)) return driveMode();
        if ("media".equals(key)) return nowPlaying;
        if ("obdToggle".equals(key)) return obdToggle();
        if ("seats".equals(key)) return seats();
        if ("camera".equals(key)) return camera();
        if ("odo".equals(key)) return odometer() == null ? null : "누적 " + odometer();
        if ("ureaCan".equals(key)) return ureaCan() == null ? null : "요소수 " + ureaCan();
        if ("ureaKm".equals(key)) return ureaKm() == null ? null : "요소수 " + ureaKm();
        return extra(key);
    }

    /** 큰 글씨 칸에 쓰는 값 ("14°"). 아래 작은 이름은 bigLabel(). 주요 4개는 값이 없어도 "--" 로 자리를 지킵니다. */
    /** 칸 안에 두 줄로: "앞타이어 36 36\n뒷타이어 36 36" (공기압 psi, 타이어 온도 °). 값이 없으면 null. */
    public String tyreLines(String key) {
        boolean p = "tpms".equals(key);
        if (!p && !"tireTemp".equals(key)) return null;
        String pre = p ? "obdTp" : "obdTt";
        Double a = d(pre + "Fl"), b = d(pre + "Fr"), c = d(pre + "Rl"), e = d(pre + "Rr");
        if (a == null || b == null || c == null || e == null) return null;
        String u = p ? "" : "°";
        return "앞타이어 " + Math.round(a) + u + " " + Math.round(b) + u + "\n뒷타이어 " + Math.round(c) + u + " " + Math.round(e) + u;
    }

    public String big(String key, int fullRangeKm) {
        if (isCtl(key)) return ctlText(key);
        if ("turnSig".equals(key)) return turnSig();
        if (isX(key)) return v.get(key);
        String ty = tyreLines(key);
        if (ty != null) return ty;
        if ("camera".equals(key)) return cameraCell();
        if ("obdToggle".equals(key)) return obdToggle();
        if ("range".equals(key)) return range();
        if ("fuel".equals(key)) return fuelFraction(fullRangeKm) < 0 ? null : fuel(fullRangeKm);
        if ("outside".equals(key)) return acTemp();
        if ("battery".equals(key)) return battery();
        if ("ambient".equals(key)) return ambient();
        if ("coolant".equals(key)) return coolant();
        if ("epb".equals(key)) return epbOn() ? "체결" : null;
        if ("odo".equals(key)) return odometer();
        if ("ureaCan".equals(key)) return ureaCan();
        if ("ureaKm".equals(key)) return ureaKm();
        String t = small(key, fullRangeKm);
        if (t == null) return null;
        String label = bigLabel(key) + " ";
        return t.startsWith(label) ? t.substring(label.length()) : t;
    }

    /** 고른 키들의 작은 글씨를 한 줄에 3개씩 묶습니다. 시트처럼 여러 개가 든 값은 나눠서 셉니다. */
    public String lineText(List<String> keys, int fullRangeKm) {
        List<String> parts = new ArrayList<String>();
        for (String k : keys) {
            String t = small(k, fullRangeKm);
            if (t == null) continue;
            for (String x : t.split(" · ")) parts.add(x);
        }
        return lines(parts);
    }

    String extra(String key) {
        if ("trip".equals(key)) {
            Double o = d("odo"), st = d("startOdo");
            if (o != null && st != null && o > 0 && st > 0 && o >= st && o - st < 5000) return "이번 주행 " + trim(o - st) + " km";
            return null;
        }
        if ("runTime".equals(key)) return hm(i("runTime")) == null ? null : "운행 " + hm(i("runTime"));
        if ("driveTime".equals(key)) return hm(i("driveTime")) == null ? null : "주행 " + hm(i("driveTime"));
        if ("idleTime".equals(key)) return hm(i("idleTime")) == null ? null : "공회전 " + hm(i("idleTime"));
        if ("eco".equals(key)) {
            Double e = d("curEco");
            return e != null && e > 0 && e < 100 ? "연비 " + trim(e) + " km/L" : null;
        }
        if ("accel".equals(key)) {
            Double a = d("accel");
            return a != null && a >= 0 && a <= 100 ? "가속 페달 " + Math.round(a) + "%" : null;
        }
        if ("steer".equals(key)) {
            Double x = d("steer");
            return x != null && Math.abs(x) <= 1080 ? "조향 " + trim(x) + "°" : null;
        }
        if ("longAcc".equals(key)) {
            Double g = d("longAcc");
            return g != null && Math.abs(g) < 5 ? String.format(Locale.US, "가속도 %.2fg", g) : null;
        }
        if ("belts".equals(key)) {
            Integer db = i("drvBelt"), ab = i("asstBelt");
            if (db == null && ab == null) return null;
            return "벨트 운전석 " + (db == null ? "--" : db == 1 ? "체결" : "풀림")
                    + ", 조수석 " + (ab == null ? "--" : ab == 1 ? "체결" : "풀림");
        }
        return obd(key);
    }

    /**
     * 순정 내비의 단속 카메라·구간단속 (수집기 키 navLimit, navDist, navAvg; 수집기 1.0.2 부터).
     * 구간 안: "구간 90 · 평균 94 초과 · 8.9km" (남은 거리). 카메라 앞: "단속 70 · 230m". 없으면 null.
     */
    public String camera() {
        Integer lim = i("navLimit"), dist = i("navDist"), avg = i("navAvg");
        boolean in = avg != null && avg > 0;
        if (!in && (lim == null || lim <= 0)) return null;
        StringBuilder b = new StringBuilder(in ? "구간" : "단속");
        if (lim != null && lim > 0) b.append(' ').append(lim);
        if (in) {
            b.append(" · 평균 ").append(avg).append("km/h");
            if (lim != null && lim > 0 && avg > lim) b.append(" 초과");
        }
        if (dist != null && dist >= 0) {
            b.append(" · ");
            if (dist < 1000) b.append(dist).append("m");
            else b.append(String.format(Locale.US, "%.1fkm", dist / 1000.0));
        }
        return b.toString();
    }

    /** 칸 안에 두 줄로: 구간 안 "90 · 평균 94\n남은 8.8km", 카메라 앞 "70\n230m". 없으면 null. */
    public String cameraCell() {
        Integer lim = i("navLimit"), dist = i("navDist"), avg = i("navAvg");
        boolean in = avg != null && avg > 0;
        if (!in && (lim == null || lim <= 0)) return null;
        String top = (lim != null && lim > 0 ? String.valueOf(lim) : "--") + (in ? " · 평균 " + avg + "km/h" : "");
        if (dist == null || dist < 0) return top;
        String d = dist < 1000 ? dist + "m" : String.format(Locale.US, "%.1fkm", dist / 1000.0);
        return top + "\n" + (in ? "남은 " : "") + d;
    }

    /** 구간 평균속도가 제한보다 높음 (칸을 주황으로). */
    public boolean cameraOver() {
        Integer lim = i("navLimit"), avg = i("navAvg");
        return lim != null && avg != null && lim > 0 && avg > lim;
    }

    /** 블루투스 OBD 값 (수집기 키 obd*). 값이 없거나 이상하면 null. */
    String obd(String key) {
        if ("boost".equals(key)) {
            Double map = d("obdMap"), baro = d("obdBaro");
            if (map == null || map <= 0 || map > 400) return null;
            double b = baro != null && baro > 60 && baro < 110 ? baro : 101.3;
            return String.format(Locale.US, "부스트 %.2f bar", (map - b) / 100.0);
        }
        if ("fuelRate".equals(key)) {
            Double f = d("obdFuel");
            return f != null && f >= 0 && f < 200 ? "연료 소비 " + trim(f) + " L/h" : null;
        }
        if ("instEco".equals(key)) {
            Double f = d("obdFuel"), sp = d("obdSpeed");
            if (f == null || sp == null || sp < 5 || f <= 0.05) return null;
            double e = sp / f;
            return e < 100 ? "순간 연비 " + trim(e) + " km/L" : "순간 연비 99+ km/L";
        }
        if ("intake".equals(key)) return within(d("obdIat"), -40, 150, "흡기 ", "°", true);
        if ("load".equals(key)) return within(d("obdLoad"), 0, 100, "부하 ", "%", true);
        if ("throttle".equals(key)) return within(d("obdThr"), 0, 100, "스로틀 ", "%", true);
        if ("maf".equals(key)) return within(d("obdMaf"), 0, 700, "공기 유량 ", " g/s", false);
        if ("rail".equals(key)) {
            Double r = d("obdRail");
            return r != null && r > 0 && r < 300000 ? String.format(Locale.US, "레일 압력 %.1f MPa", r / 1000.0) : null;
        }
        if ("ureaLvl".equals(key)) return within(d("obdUrea"), 0, 100, "요소수 ", "%", true);
        if ("egr".equals(key)) return within(d("obdEgr"), 0, 100, "EGR ", "%", true);
        if ("ecuVolt".equals(key)) return within(d("obdVolt"), 5, 20, "전압 ", " V", false);
        if ("torque".equals(key)) return within(d("obdTorque"), -125, 130, "토크 ", "%", true);
        if ("dpf".equals(key)) return within(d("obdDpf"), -40, 1000, "DPF ", "°", true);
        if ("egt".equals(key)) return within(d("obdEgt"), -40, 1200, "배기 ", "°", true);
        if ("fuelTemp".equals(key)) return within(d("obdFuelT"), -40, 150, "연료 ", "°", true);
        if ("atfTemp".equals(key)) return within(d("obdAtf"), -40, 200, "미션오일 ", "°", true);
        if ("tpms".equals(key)) {
            Double a = d("obdTpFl"), b = d("obdTpFr"), c = d("obdTpRl"), e = d("obdTpRr");
            if (a == null || b == null || c == null || e == null) return null;
            return "공기압 " + Math.round(a) + "·" + Math.round(b) + " / " + Math.round(c) + "·" + Math.round(e) + " psi";
        }
        if ("tireTemp".equals(key)) {
            Double a = d("obdTtFl"), b = d("obdTtFr"), c = d("obdTtRl"), e = d("obdTtRr");
            if (a == null || b == null || c == null || e == null) return null;
            return "타이어 " + Math.round(a) + "·" + Math.round(b) + " / " + Math.round(c) + "·" + Math.round(e) + "°";
        }
        if ("crankTq".equals(key)) return within(d("obdCrankTq"), 0, 600, "크랭크 토크 ", " Nm", true);
        if ("batSoh".equals(key)) return within(d("obdBatSoh"), 0, 100, "배터리 수명 ", "%", true);
        if ("batCharge".equals(key)) return batCharge();
        if ("obdSpeed".equals(key)) return within(d("obdSpeed"), 0, 255, "OBD 차속 ", " km/h", true);
        if ("obdRpm".equals(key)) return within(d("obdRpm"), 0, 8000, "OBD ", " rpm", true);
        if ("baro".equals(key)) return within(d("obdBaro"), 50, 120, "대기압 ", " kPa", true);
        if ("map".equals(key)) return within(d("obdMap"), 0, 400, "흡기 압력 ", " kPa", true);
        if ("regen".equals(key)) return d("obdRegen") == null && d("obdDpf") == null ? null : (dpfRegen() ? "DPF 재생 중" : "DPF 재생 안 함");
        if ("obdGearNo".equals(key)) {
            Integer g = i("obdGearX");
            if (g == null) g = i("obdEcuGear");
            if (g == null) g = i("obdGear");
            return g != null && g >= 1 && g <= 10 ? g + "단" : null;
        }
        if ("batAmp".equals(key)) return within(d("obdBatA"), 0, 25.5, "배터리 전류 ", " A", false);
        if ("batVolt".equals(key)) return within(d("obdBatV"), 6, 18.75, "배터리 전압 ", " V", false);
        if ("injTiming".equals(key)) return within(d("obdInjT"), -60, 60, "분사 시기 ", "°", false);
        if ("demandTq".equals(key)) return within(d("obdDemTq"), -125, 130, "요구 토크 ", "%", true);
        if ("egrErr".equals(key)) return within(d("obdEgrErr"), -100, 100, "EGR 오차 ", "%", true);
        if ("clrDist".equals(key)) return within(d("obdClrDist"), 0, 65535, "지운 뒤 ", " km", true);
        if ("batSoc".equals(key)) return within(d("obdBatSoc"), 0, 100, "배터리 충전 ", "%", true);
        if ("batTemp".equals(key)) return within(d("obdBatT"), -40, 90, "배터리 ", "°", true);
        if ("dpfDist".equals(key)) return within(d("obdDpfDist"), 0, 50000, "DPF 재생 후 ", " km", true);
        if ("dpfDp".equals(key)) return within(d("obdDpfDp"), 0, 1100, "DPF 차압 ", "", false);
        if ("dpfReq".equals(key)) return within(d("obdDpfReq"), 0, 255, "매연 재생요청 ", "", true);
        if ("dpfCnt".equals(key)) return within(d("obdDpfCnt"), 0, 255, "DPF 재생 ", "회", true);
        if ("dpfFuel".equals(key)) return within(d("obdDpfFuel"), 0, 320, "재생 후 연료 ", " L", true);
        if ("soot".equals(key)) return within(d("obdSoot"), 0, 99, "매연 ", " g", false);
        if ("sulfur".equals(key)) { // ECU 값은 mg. 그램으로 소수 셋째 자리까지 ("황 누적 0.101 g")
            Double x = d("obdSulfur");
            return x == null || x < 0 || x > 9999 ? null : String.format(Locale.US, "황 누적 %.3f g", x / 1000.0);
        }
        if ("exhFlow".equals(key)) return within(d("obdExhFlow"), 0, 2000, "배기 유량 ", "", true);
        if ("dpfLastKm".equals(key)) return within(d("obdDpfLastKm"), 0, 4294967, "마지막 재생 ", " km", true);
        if ("fuelL".equals(key)) return within(d("obdFuelL"), 0, 127, "연료량 ", " L", false);
        if ("clusterV".equals(key)) return within(d("obdClusterV"), 5, 18, "계기판 전압 ", " V", false);
        if ("climate".equals(key)) return climate();
        if ("fanLevel".equals(key)) {
            Integer f = i("datcFan");
            return fanText(f);
        }
        if ("lights".equals(key)) { // IBU 22 BC09: 상향등이 켜져 있으면 상향, 아니면 하향/꺼짐
            Integer hi = i("obdHiBeam"), lo = i("obdLoBeam");
            if (hi == null && lo == null) return null;
            return hi != null && hi == 1 ? "상향등" : lo != null && lo == 1 ? "전조등 켜짐" : "전조등 꺼짐";
        }
        if ("oilTemp".equals(key)) return within(d("obdOilT"), -40, 150, "엔진오일 ", "°", true);
        // 1.0.5 가솔린 (실차 로그 2026-12-14 의 지원 PID)
        if ("catTemp".equals(key)) {
            Double a = d("obdCat1"), b = d("obdCat2");
            if (a == null || a < -40 || a > 1200) return null;
            return "촉매 " + Math.round(a) + (b != null && b > -40 && b < 1200 ? "·" + Math.round(b) : "") + "°";
        }
        if ("fuelTrim".equals(key)) {
            Double s1 = d("obdStft1"), l1 = d("obdLtft1"), s2 = d("obdStft2"), l2 = d("obdLtft2");
            if (s1 == null && l1 == null) return null;
            String t = "보정 " + sign(s1) + "/" + sign(l1);
            if (s2 != null || l2 != null) t += " · " + sign(s2) + "/" + sign(l2);
            return t + "%";
        }
        if ("timing".equals(key)) return within(d("obdTiming"), -64, 64, "점화 ", "°", false);
        if ("fuelPct".equals(key)) return within(d("obdFuelPct"), 0, 100, "연료 ", "%", true);
        return null;
    }

    /**
     * 공조 상태 (헤드유닛 공조 알림 DatcStatus, 1.0.3). 예: "AUTO · A/C · 풍량 2 · 발 · 외기 · 23°".
     * 방향(mDrMode)·흡기(mIntake) 숫자가 무엇인지는 실차에서 맞춰 본 뒤 이름으로 바꿉니다.
     */
    public String climate() {
        Integer fan = i("datcFan"), mode = i("datcMode"), auto = i("datcAuto"), ac = i("datcAc"), in = i("datcIntake");
        Double t = d("datcDrT");
        if (fan == null && mode == null && auto == null) return null;
        java.util.List<String> p = new java.util.ArrayList<String>();
        if (auto != null && auto == 1) p.add("AUTO");
        if (ac != null && ac == 1) p.add("A/C");
        String ft = fanText(fan);
        if (ft != null) p.add(ft);
        String mn = mode == null ? null : modeName(mode);
        if (mn != null) p.add(mn);
        String inn = in == null ? null : intakeName(in);
        if (inn != null) p.add(inn);
        if (t != null && t >= 10 && t <= 35) {
            Double ps = passengerTemp();
            p.add(ps == null ? trim(t) + "°" : "운전석 " + trim(t) + "° · 동승석 " + trim(ps) + "°");
        }
        Boolean sy = climateSync();
        if (sy != null && sy) p.add("SYNC");
        // 1.3.8: seat heat/vent no longer part of the climate popup trigger
        if (p.isEmpty()) return null;
        StringBuilder b = new StringBuilder();
        for (String x : p) b.append(b.length() > 0 ? " · " : "").append(x);
        return b.toString();
    }

    /** 켜진 좌석 열선·통풍 (공조 팝업용, 1.0.3). 예: [운전석 열선2, 조수석 통풍1]. */
    public java.util.List<String> seatHeat() {
        String[][] seats = {{"drvSeat", "drvSeatOpt", "운전석"}, {"astSeat", "astSeatOpt", "조수석"},
                {"rlSeat", "rlSeatOpt", "뒷좌석 왼쪽"}, {"rrSeat", "rrSeatOpt", "뒷좌석 오른쪽"}};
        java.util.List<String> p = new java.util.ArrayList<String>();
        for (String[] x : seats) {
            String v = seat(seatState(x[0]), seatOpt(x[1]));
            if (v != null) p.add(x[2] + " " + v);
        }
        return p;
    }

    /** "충전 12.3 A" / "방전 3.1 A" (OBD 22 ED27 부호 있는 전류, 1.0.3). + = 충전으로 봅니다 (실차 확인 전). */
    public String batCharge() {
        Double a = d("obdBatI");
        if (a == null || a < -300 || a > 300) return null;
        if (Math.abs(a) < 0.05) return "충전 전류 0 A";
        return (a > 0 ? "충전 " : "방전 ") + trim(Math.round(Math.abs(a) * 10) / 10.0) + " A";
    }

    /**
     * 풍량 (순정 DATCConstants.DatcBlowerLevel: 0 꺼짐, 1~9 단계, 10 AUTO, 11~15 예약·무효).
     * 1.2.5: 전엔 10 이상도 "풍량 10" 처럼 숫자로 보였습니다.
     * 1.5.1: 순정 공조 화면은 받은 값에서 1을 빼서 그립니다 (2~9 → 1~8단). 전엔 한 단 크게 보였습니다.
     */
    static String fanText(Integer f) {
        if (f == null || f < 0) return null;
        if (f == 0) return "풍량 꺼짐";
        if (f <= 9) return "풍량 " + (f - 1);
        if (f == 10) return "풍량 AUTO";
        return null;
    }

    /**
     * 바람 방향 이름 (순정 DATCConstants.DatcModeDisp: 1 VENT, 2 BL, 3 FLOOR, 4 MIX, 5 DEF, 6 AUTODEFOG,
     * 7 DEF+VENT, 9 DEF+VENT+FLOOR, 15 무효). 1.2.5: 6·7·9 를 추가했습니다.
     */
    static String modeName(int mode) {
        switch (mode) {
            case 1: return "얼굴";
            case 2: return "얼굴·발";
            case 3: return "발";
            case 4: return "발·앞유리";
            case 5: return "앞유리";
            case 6: return "자동 김서림";
            case 7: return "얼굴·앞유리";
            case 9: return "얼굴·발·앞유리";
            default: return null;
        }
    }

    /** 내기·외기 (DatcStatus.mIntake: 1 내기, 2 외기 — 1.2.3 실차 확인으로 바로잡음). */
    static String intakeName(int raw) {
        return raw == 1 ? "내기" : raw == 2 ? "외기" : null;
    }

    /** 동승석 설정 온도 (DatcStatus.mPsTempC, 1.2.3). 10~35 밖(255 = 비어 있음)이면 null. */
    public Double passengerTemp() {
        Double ps = d("datcPsT");
        return ps != null && ps >= 10 && ps <= 35 ? ps : null;
    }

    /** SYNC 켜짐 여부 (DatcStatus.mSync: 1 켜짐, 0 꺼짐 — 순정 공조 앱의 SYNC 칸, 실차 확인 전). 모르면 null. */
    public Boolean climateSync() {
        Integer sy = i("datcSync");
        if (sy == null) return null;
        if (sy == 1) return Boolean.TRUE;
        if (sy == 0) return Boolean.FALSE;
        return null;
    }

    static String within(Double x, double lo, double hi, String label, String unit, boolean round) {
        if (x == null || x < lo || x > hi) return null;
        return label + (round ? String.valueOf(Math.round(x)) : trim(x)) + unit;
    }

    /** 블루투스 OBD 연결 상태 (설정 화면 확인 탭용) */
    public String obdStatus() {
        String t = obdState();
        String e = v.get("obdErr"), n = v.get("obdTry");
        if (n != null && !"0".equals(n)) t += " · 연결 시도 " + n + "회";
        if (e != null && e.length() > 0) t += "\n  마지막 실패: " + e;
        return t;
    }

    String obdState() {
        String s = v.get("obd");
        if (s == null) return "OBD: 수집기가 OBD 를 지원하지 않음 (업데이트 필요)";
        if ("on".equals(s)) return "OBD: 연결됨";
        if ("connecting".equals(s)) return "OBD: 어댑터에 연결 중";
        if ("fail".equals(s)) return "OBD: 어댑터에 연결 못 함 (시동·어댑터 전원, 폰 연결 확인)";
        if ("nocar".equals(s)) return "OBD: 어댑터는 연결됨, 차량 응답 없음 (시동 꺼짐?)";
        if ("paused".equals(s)) return "OBD: 점검 패키지가 어댑터를 쓰는 중";
        if ("sleep".equals(s)) return "OBD: 어댑터 절전 중 (시동 꺼짐)";
        if ("disabled".equals(s)) return "OBD: 연결 끔 (설정)";
        if ("off".equals(s)) return "OBD: 설정에서 끔 (widget=no)";
        return "OBD: 어댑터 모름 (USB 의 palisade-obd.conf 에 mac= 를 적어 주세요)";
    }

    static String hm(Integer sec) {
        if (sec == null || sec < 0 || sec > 7 * 24 * 3600) return null;
        int m = sec / 60;
        return m >= 60 ? (m / 60) + "시간 " + (m % 60) + "분" : m + "분";
    }

    /** 예전 셋째 줄 (추가 항목). hidden 에 든 것은 뺍니다. */
    public String extraLine(java.util.Set<String> hidden) {
        List<String> keys = new ArrayList<String>();
        for (String k : new String[]{"trip", "runTime", "driveTime", "idleTime", "eco", "accel", "steer", "longAcc", "belts"}) {
            if (!hidden.contains(k)) keys.add(k);
        }
        return lineText(keys, 0);
    }

    public String detailLine() {
        return detailLine(java.util.Collections.<String>emptySet());
    }

    /** hidden 에 든 항목(gear, drive, epb, seats, odo)은 빼고 만듭니다. */
    public String detailLine(java.util.Set<String> hidden) {
        List<String> keys = new ArrayList<String>();
        for (String k : new String[]{"gear", "drive", "ambient", "coolant", "rpm", "epb", "seats", "odo"}) {
            if (!hidden.contains(k)) keys.add(k);
        }
        return lineText(keys, 0);
    }

    /** 한 줄에 최대 이만큼만 넣고 다음 줄로 넘깁니다 (사용자 요청 2026-12-03). */
    public static final int PER_LINE = 4; // 1.4.0: 형 "한 줄에 4개까지"

    /** "a · b · c\nd · e" */
    public static String lines(List<String> parts) {
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < parts.size(); k++) {
            if (k > 0) sb.append(k % PER_LINE == 0 ? "\n" : " · ");
            sb.append(parts.get(k));
        }
        return sb.toString();
    }

    static String trim(double x) {
        if (Math.abs(x - Math.round(x)) < 0.05) return String.valueOf(Math.round(x));
        return String.format(Locale.US, "%.1f", x);
    }
}
