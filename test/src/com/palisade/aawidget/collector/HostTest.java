package com.palisade.aawidget.collector;

import com.palisade.aawidget.VehicleState;

/** PC에서 도는 시험: 수집기(가짜 서비스) → 한 줄 → VehicleState 표시값. */
public class HostTest {
    static int fail = 0;
    static void eq(Object want, Object got, String what) {
        if (!String.valueOf(want).equals(String.valueOf(got))) { fail++; System.out.println("FAIL " + what + ": want [" + want + "] got [" + got + "]"); }
        else System.out.println("ok   " + what + ": " + got);
    }
    public static void main(String[] a) throws Exception {
        Main.bind();
        long t0 = System.currentTimeMillis();
        Main.pollOnce();
        long took = System.currentTimeMillis() - t0;
        String line = Main.format(System.currentTimeMillis());
        System.out.println(line);
        eq(true, took < 2500, "응답 없는 메서드(선루프 3초)는 0.8초에 끊음 (" + took + "ms)");
        eq(false, line.contains("sunroof="), "끊긴 메서드는 값 없음");
        eq(false, line.contains("drvBelt="), "오류 난 메서드는 값 없음");
        long t1 = System.currentTimeMillis();
        Main.pollOnce();
        eq(true, System.currentTimeMillis() - t1 < 500, "끊긴 메서드는 다시 안 부름");

        VehicleState s = VehicleState.parse(line);
        eq(true, s.isFresh(System.currentTimeMillis()), "방금 값");
        eq("212 km", s.range(), "주행가능");
        eq("24.5°", s.acTemp(), "에어컨 설정 온도 (getTemperatureC)");
        eq("67%", s.battery(), "12V");
        eq("D · 92 km/h · 운전석 열선2\n누적 48,214 km", s.detailLine(), "둘째 줄 (한 줄에 3개)");
        eq("[창문 1개 열림]", s.warnings(), "경고 (창문 3=값 없음은 무시)");

        // 실차 주차 기록(0.1.5) 값
        VehicleState p = VehicleState.parse("v=0.1.0;t=" + System.currentTimeMillis()
                + ";bat12v=68;range=198;outC=24.5;acSet=21;drvBelt=0;speed=0.0;park=1;drvSeat=0;astSeat=0;wFl=3;wFr=3;wRl=3;wRr=3;sunroof=0;lowFuel=0;washer=0;epb=2;pgsP=true;pgsR=false;pgsN=false");
        eq("P · 주차브레이크", p.detailLine(), "주차 둘째 줄");
        eq("R · 3 km/h", VehicleState.parse("t=1;pgsP=false;pgsR=true;pgsN=false;speed=3").detailLine(), "후진");
        eq("P · 외기 14° · 냉각수 84°\n주차브레이크", VehicleState.parse("t=1;pgsP=true;epb=2;ambient=14.0;coolant=83.75").detailLine(), "외기온·냉각수");
        eq("D · 92 km/h", VehicleState.parse("t=1;pgsP=false;pgsR=false;pgsN=false;speed=92;ambient=65535").detailLine(), "외기온 이상값 빼기");
        eq("[타이어 공기압 앞왼, 엔진오일 경고]", String.valueOf(VehicleState.parse("t=1;tpFl=1;tpFr=0;tpRl=0;tpRr=0;tread=0;engOil=1").warnings()), "타이어·엔진오일 경고");
        eq("[]", String.valueOf(VehicleState.parse("t=1;tpFl=0;tpFr=0;tpRl=0;tpRr=0;tread=0;engOil=0").warnings()), "정상 차 경고 없음");
        eq("D · 790 rpm", VehicleState.parse("t=1;pgsP=false;pgsR=false;pgsN=false;rpm=790").detailLine(), "회전수");
        eq("14°", VehicleState.parse("t=1;ambient=14.0").big("ambient", 0), "큰 칸 외기온");
        eq("D", VehicleState.parse("t=1;pgsP=false;pgsR=false;pgsN=false").big("gear", 0), "큰 칸 기어");
        eq("주행가능 212 km · 12V 67%", VehicleState.parse("t=1;range=212;bat12v=67").lineText(java.util.Arrays.asList("range", "fuel", "battery"), 0), "줄 고르기");
        eq("[]", VehicleState.parse("t=1;sunroof=3").warnings(), "선루프 3 = 닫힘 (실차)");
        eq("[]", VehicleState.parse("t=1;sunroof=1").warnings().toString(), "선루프 열림은 경고에서 뺌");
        eq("[]", VehicleState.parse("t=1;urea=0").warnings(), "요소수 0 = 정상");
        eq("[요소수 경고]", VehicleState.parse("t=1;urea=1").warnings(), "요소수 0 이 아니면 경고");
        eq("22°", VehicleState.parse("t=1;outC=22.0;acSet=16").acTemp(), "실차 12-02: 설정 22°");
        eq("[]", p.warnings(), "주차 경고 없음 (벨트 풀림은 주행 중에만)");
        VehicleState belt = VehicleState.parse("t=" + System.currentTimeMillis() + ";speed=50;drvBelt=0;bat12v=80");
        eq("[안전벨트]", belt.warnings(), "주행 중 벨트");
        VehicleState low = VehicleState.parse("t=" + System.currentTimeMillis() + ";bat12v=50");
        eq("[12V 배터리 낮음]", low.warnings(), "12V 50%");
        eq("--", s.fuel(0), "가득 저장 전에는 연료 없음");
        eq("-1.0", s.fuelFraction(0), "가득 저장 전에는 막대 없음");
        eq("약 24%", s.fuel(872), "가득 872 km 저장 후 212/872");
        eq("--", VehicleState.parse("t=1").fuel(0), "연료 값 없음");
        eq("48,214 km", s.odometer(), "누적주행거리 (getOdometer(byte 0))");
        eq("null", p.odometer(), "누적주행거리 값 없음");
        java.util.Set<String> hid = new java.util.HashSet<String>(java.util.Arrays.asList("odo"));
        eq("D · 92 km/h · 운전석 열선2", s.detailLine(hid), "누적거리 끈 둘째 줄");
        eq("이번 주행 43.4 km · 운행 28분", s.extraLine(new java.util.HashSet<String>()), "추가 항목 줄");
        eq("", s.extraLine(new java.util.HashSet<String>(java.util.Arrays.asList("trip", "runTime"))), "추가 항목 끔");
        eq(false, VehicleState.defaultOn("trip"), "추가 항목은 처음에 꺼짐");
        VehicleState empty = VehicleState.parse("");
        eq(false, empty.isFresh(System.currentTimeMillis()), "빈 값은 연결 안 됨");
        eq("--", empty.range(), "빈 주행가능");
        VehicleState old = VehicleState.parse("t=" + (System.currentTimeMillis() - 10000) + ";range=100");
        eq(false, old.isFresh(System.currentTimeMillis()), "10초 지난 값은 오래됨");
        System.out.println(fail == 0 ? "ALL PASS" : fail + " FAILED");
        System.exit(fail == 0 ? 0 : 1);
    }
}
