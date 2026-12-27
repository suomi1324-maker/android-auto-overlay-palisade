package com.palisade.aawidget.collector;

import com.palisade.aawidget.VehicleState;

/** PC에서 도는 시험: 수집기(가짜 서비스) → 한 줄 → VehicleState 표시값. */
public class HostTest {
    static int fail = 0;
    static void eq(Object want, Object got, String what) {
        if (!String.valueOf(want).equals(String.valueOf(got))) { fail++; System.out.println("FAIL " + what + ": want [" + want + "] got [" + got + "]"); }
        else System.out.println("ok   " + what + ": " + got);
    }
    static void reportLog() throws Exception {
        java.io.File f = java.io.File.createTempFile("report", ".log");
        f.delete();
        java.io.PrintStream old = System.err;
        ReportLog.install(f);
        eq("OBD fail: 연결 x", ReportLog.obd("v=1;obd=fail;obdTry=1;obdErr=연결 x;rpm=0"), "OBD 상태 바뀜 기록");
        eq(null, ReportLog.obd("v=1;obd=connecting;obdTry=2"), "연결 시도 중은 안 남김");
        eq(null, ReportLog.obd("v=1;obd=fail;obdTry=2;obdErr=연결 x"), "같은 실패는 한 번만");
        new RuntimeException("시험").printStackTrace();
        System.setErr(old);
        java.util.List<String> l = java.nio.file.Files.readAllLines(f.toPath());
        eq(true, l.get(0).matches("20\\d\\d-\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d OBD fail: 연결 x"), "시각을 붙여 저장");
        eq(true, l.get(1).endsWith("java.lang.RuntimeException: 시험") && l.get(2).startsWith("\tat "), "오류 위치 줄에는 시각 안 붙임");
        byte[] big = new byte[ReportLog.MAX + 1];
        java.nio.file.Files.write(f.toPath(), big);
        ReportLog.install(f);
        System.err.println("새 줄");
        System.setErr(old);
        eq(true, f.length() < 100 && new java.io.File(f.getPath() + ".1").length() > ReportLog.MAX, "커지면 새 파일로 넘김");
        new java.io.File(f.getPath() + ".1").delete();
        f.delete();
    }

    public static void main(String[] a) throws Exception {
        reportLog();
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
        eq("D · 92 km/h · 운전석 열선2 · 누적 48,214 km", s.detailLine(), "둘째 줄 (한 줄에 4개, 1.4.0)");
        eq("[]", s.warnings(), "경고 (창문 열림은 경고 아님, 1.0.3)");
        {
            VehicleState c = VehicleState.parse("v=1;datcFan=2;datcMode=3;datcAuto=0;datcAc=1;datcIntake=2;datcDrT=23.0;obdHiBeam=0;obdLoBeam=1");
            // 1.5.1 공조 조작: 표에 있는 값만 보냄
            for (String[] x : new String[][]{{"temp 2", "28,2"}, {"temp 18", "28,18"}, {"temp 32", "28,32"}, {"temp 1", null}, {"temp 33", null},
                    {"fan 2", "5,2"}, {"fan 9", "5,9"}, {"fan 1", null}, {"fan 10", null}, {"mode 5", "6,5"}, {"mode 0", null}, {"mode 6", null},
                    {"auto 1", "8,1"}, {"auto 0", null}, {"ac 0", "9,0"}, {"ac 2", null}, {"defrost 1", "10,1"}, {"intake 0", "11,0"},
                    {"off 0", "51,0"}, {"off 1", null}, {"seatauto 1", "-1,1"}, {"seatauto 2", "-1,2"}, {"seatauto 0", null}, {"seatauto 3", null}, {"trunk 1", null}, {"seatdrv 6", null}, {"hazard 0 1", null}, {"temp -5", null}, {"", null}, {null, null}}) {
                int[] r = ClimateControl.parse(x[0]);
                eq(x[1], r == null ? null : r[0] + "," + r[1], "공조 명령 " + x[0]);
            }
            eq(1, VehicleState.parse("v=1;steerHeat=1,0").steerHeat(), "핸들 열선 켜짐 (1.5.1)");
            eq(0, VehicleState.parse("v=1;steerHeat=0,1").steerHeat(), "핸들 열선 0 (1.5.1)");
            eq(null, VehicleState.parse("v=1;steerHeat=255,0").steerHeat(), "핸들 열선 모르는 값 (1.5.1)");
            eq(null, VehicleState.parse("v=1").steerHeat(), "핸들 열선 안 옴 (1.5.1)");
            eq("A/C · 풍량 1 · 발 · 외기 · 23°", c.climate(), "공조 상태 (1.0.3)");
            // 1.4.4: OBD TPMS 가 없는 차는 헤드유닛 순정 값으로 (psi·kPa 크기로 구분, 0 은 버림)
            eq("36.0", VehicleState.parse("v=1;huTpP=36/36/35/35").v.get("obdTpFl"), "순정 TPMS psi");
            eq("35.0", VehicleState.parse("v=1;huTpP=248/248/241/241").v.get("obdTpRr"), "순정 TPMS kPa");
            eq(null, VehicleState.parse("v=1;huTpP=0/0/0/0").v.get("obdTpFl"), "순정 TPMS 값 없음");
            eq(false, VehicleState.parse("v=1;obdTpmsVia=none;huTpP=36/36/35/35").tpmsNone(), "순정 TPMS 있으면 숨기지 않음");
            eq("40.0", VehicleState.parse("v=1;obdTpFl=40.0;huTpP=36/36/35/35").v.get("obdTpFl"), "OBD 값 먼저");
            eq("[운전석 열선2, 조수석 통풍1]", VehicleState.parse("v=1;datcFan=2;drvSeat=7;astSeat=3;rlSeat=2").seatHeat().toString(), "공조 팝업 시트 (1.0.3)");
            eq("A/C · 풍량 1 · 발 · 외기 · 23°", VehicleState.parse("v=1;datcFan=2;datcMode=3;datcAc=1;datcIntake=2;datcDrT=23.0;drvSeat=7").climate(), "공조 팝업에 시트 없음 (1.3.8)");
            eq("스포츠", VehicleState.parse("v=1;dm=1;dmBcm=0;dmCur=1").driveMode(), "드라이브 모드 dm 우선 (1.2.5)");
            Main.dmLast = null; Main.dmBcmSeen = null; Main.dmCurSeen = null;
            eq("0", Main.pickDriveMode("0", null), "모드: 조회값만");
            eq("1", Main.pickDriveMode("0", "1"), "모드: 알림이 바뀌면 알림");
            eq("2", Main.pickDriveMode("2", "1"), "모드: 조회값이 바뀌면 조회값");
            eq("2", Main.pickDriveMode("15", "-1"), "모드: 둘 다 값 없음이면 마지막 값 유지");
            // 1.4.8: 시동 뒤 첫 조회값(순정 초기값)은 기억한 모드를 덮지 않음, 바뀌면 씀
            Main.dmLast = "1"; Main.dmIgnOn(System.currentTimeMillis());
            eq("1", Main.pickDriveMode("0", null), "재시동: 첫 조회값은 기준만 (1.4.8)");
            eq("1", Main.pickDriveMode("0", null), "재시동: 같은 값이면 기억한 모드 유지 (1.4.8)");
            eq("2", Main.pickDriveMode("2", null), "재시동 뒤 모드 바꾸면 바뀐 모드 (1.4.8)");
            { // 1.4.7: 시간 초과로 멈춘 조회는 5초 뒤 다시 시도
                Main.Read r = new Main.Read();
                r.dead = true;
                r.deadAt = System.currentTimeMillis() - 6000L;
                Main.pollRead(r);
                eq("false", String.valueOf(r.dead), "멈춘 조회 5초 뒤 다시 시도 (1.4.7)");
                r.dead = true;
                r.deadAt = System.currentTimeMillis();
                Main.pollRead(r);
                eq("true", String.valueOf(r.dead), "멈춘 조회 5초 전엔 쉼 (1.4.7)");
            }
            eq("풍량 1 · 내기 · 23°", VehicleState.parse("v=1;datcFan=2;datcIntake=1;datcDrT=23.0").climate(), "내기 = 1 (1.2.3)");
            eq("풍량 1 · 운전석 23° · 동승석 21°", VehicleState.parse("v=1;datcFan=2;datcDrT=23.0;datcPsT=21.0;datcSync=0").climate(), "동승석 온도 (1.2.3)");
            eq("풍량 1 · 운전석 23° · 동승석 23° · SYNC", VehicleState.parse("v=1;datcFan=2;datcDrT=23.0;datcPsT=23.0;datcSync=1").climate(), "SYNC (1.2.3)");
            eq("풍량 1 · 23°", VehicleState.parse("v=1;datcFan=2;datcDrT=23.0;datcPsT=255.0").climate(), "동승석 비어 있음 (1.2.3)");
            eq("풍량 AUTO · 얼굴·앞유리", VehicleState.parse("v=1;datcFan=10;datcMode=7").climate(), "풍량 AUTO·방향 7 (1.2.5 순정 상수)");
            eq(null, VehicleState.parse("v=1;datcFan=15").small("fanLevel", 0), "풍량 무효 15 (1.2.5)");
            eq("운전석 통풍2", VehicleState.parse("v=1;drvSeat=0;drvSeatOpt=0;vrDrvSeat=4;vrDrvOpt=0").seats(), "VR 좌석 알림 우선 (1.2.5)");
            eq("운전석 열선3", VehicleState.parse("v=1;drvSeat=8").seats(), "VR 알림 없으면 BCM 조회 (1.2.5)");
            eq("전조등 켜짐", c.small("lights", 0), "전조등 (1.0.3)");
            NaviLive.media("12-13 15:09:27.110 D/SplitScreenViewBTAudio( 1162): onBtAudioStatusUpdate ...Artist name.. Amelia Moore, ASTNsong name.. next doorplay status.. 1tune key.. falsedevice name.. Phone", 0);
            eq("next door / Amelia Moore, ASTN", NaviLive.mTitle + " / " + NaviLive.mArtist, "블루투스 곡 정보 (실차 로그)");
            NaviLive.media("12-13 15:08:44.030 D/SplitScreen( 1162): [ SplitScreenViewConnectivity[APP] ] onConnectivityStatusUpdate songName : 107.7MHz SBS 파워FM , ArtistName : 두시탈출 컬투쇼 14:00~16:00, CurrentTime : 93, previousO", 0);
            eq("107.7MHz SBS 파워FM / 두시탈출 컬투쇼 14:00~16:00", NaviLive.mTitle + " / " + NaviLive.mArtist, "라디오 곡 정보 (실차 로그)");
            NaviLive.media("12-13 15:21:20.380 I/AAProjection( 1069): e : setMusicInfo [title: 89.1MHz KBS CoolFM\tartist: FFFF\talbum: FFFF]", 0);
            eq("89.1MHz KBS CoolFM / null", NaviLive.mTitle + " / " + NaviLive.mArtist, "안드로이드 오토 곡 정보 (실차 로그)");
            NaviLive.media("12-13 15:21:11.410 I/AAProjection( 1069): JsonVCRM : writeSongInfo() userType : 2, songTitle : 89.7MHz WBS 원음방송, artist : 心쿵! 2시 14:00~16:00, album : FFFF", 0);
            eq("89.7MHz WBS 원음방송 / 心쿵! 2시 14:00~16:00", NaviLive.mTitle + " / " + NaviLive.mArtist, "안드로이드 오토 곡 정보 2 (실차 로그)");
            NaviLive.mTitle = null;
            NaviLive.mArtist = null;
        }

        // 실차 주차 기록(0.1.5) 값
        VehicleState p = VehicleState.parse("v=0.1.0;t=" + System.currentTimeMillis()
                + ";bat12v=68;range=198;outC=24.5;acSet=21;drvBelt=0;speed=0.0;park=1;drvSeat=0;astSeat=0;wFl=3;wFr=3;wRl=3;wRr=3;sunroof=0;lowFuel=0;washer=0;epb=2;pgsP=true;pgsR=false;pgsN=false");
        eq("P · 주차브레이크", p.detailLine(), "주차 둘째 줄");
        eq("R · 3 km/h", VehicleState.parse("t=1;pgsP=false;pgsR=true;pgsN=false;speed=3").detailLine(), "후진");
        eq("P · 외기 14° · 냉각수 84° · 주차브레이크", VehicleState.parse("t=1;pgsP=true;epb=2;ambient=14.0;coolant=83.75").detailLine(), "외기온·냉각수");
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
        obd();
        navi();
        eq("-2.70", ObdParse.decode("5D", new int[]{0x67, 0xA6}), "분사 시기 (실차 67A6)");
        eq("-6", ObdParse.decode("61", new int[]{0x77}), "운전자 요구 토크 (실차 77)");
        eq("1.6", ObdParse.decode("2D", new int[]{0x82}), "EGR 오차 (실차 82)");
        eq("65094", ObdParse.decode("31", new int[]{0xFE, 0x46}), "고장코드 지운 뒤 거리 (실차 FE46)");
        eq("요구 토크 -6%", VehicleState.parse("t=1;obdDemTq=-6").small("demandTq", 0), "요구 토크 글자");
        eq("배터리 전류 3.2 A", VehicleState.parse("t=1;obdBatA=3.2").small("batAmp", 0), "배터리 전류 글자");
        eq("충전 12.3 A", VehicleState.parse("t=1;obdBatI=12.3").small("batCharge", 0), "충전 전류 (1.0.3)");
        eq("방전 3.1 A", VehicleState.parse("t=1;obdBatI=-3.1").small("batCharge", 0), "방전 전류 (1.0.3)");
        {
            // 1.0.6: 타이어 공기압 새 배치 (바퀴마다 5바이트) 를 고르는지
            int[] np = new int[25];
            for (int w : new int[]{4, 9, 14, 19}) { np[w] = 175; np[w + 1] = 70; }
            eq(true, ObdParse.tpmsLayout(np) == ObdParse.TPMS_BIX_NEW, "타이어 새 배치 (1.0.6)");
            int[] op = new int[20];
            for (int w : new int[]{4, 8, 12, 16}) { op[w] = 170; op[w + 1] = 72; }
            eq(true, ObdParse.tpmsLayout(op) == ObdParse.TPMS_BIX, "타이어 옛 배치 (1.0.6)");
            int[] a4 = new int[28];
            a4[27] = 6;
            eq(6, ObdParse.tcuGear(a4, 0), "01A4 2025 단수 (1.0.6)");
        }
        { // 1.2.6 개인빌드 순정 신호 항목
            int base = com.palisade.aawidget.VehicleState.BASE_VALUES.length;
            eq(base, com.palisade.aawidget.VehicleState.VALUES.length, "기본 항목 수");
            com.palisade.aawidget.VehicleState.setExtras(java.util.Arrays.asList("x_bcm_getBatSoc_M", "range", "x_hs_getTpmsType"));
            eq(base + 2, com.palisade.aawidget.VehicleState.VALUES.length, "x_ 항목만 붙음");
            eq("순정 차체(BCM) · getBatSoc_M", com.palisade.aawidget.VehicleState.xName("x_bcm_getBatSoc_M"), "x_ 이름");
            com.palisade.aawidget.VehicleState xs = com.palisade.aawidget.VehicleState.parse("v=1;t=1;x_bcm_getBatSoc_M=87");
            eq("87", xs.big("x_bcm_getBatSoc_M", 0), "x_ 큰 값");
            eq("BatSoc_M 87", xs.small("x_bcm_getBatSoc_M", 0), "x_ 작은 값");
            eq(0, com.palisade.aawidget.VehicleState.defaultLine("x_bcm_getBatSoc_M"), "x_ 기본 끔");
            com.palisade.aawidget.VehicleState.setExtras(null);
        }
        System.out.println(fail == 0 ? "ALL PASS" : fail + " FAILED");
        System.exit(fail == 0 ? 0 : 1);
    }

    /** 블루투스 OBD: 실차 기록(palisade-obd 0.2.2, 2026-12-05 elm 로그) 응답으로 풀이를 확인합니다. */
    static void obd() {
        String[] good = {"ATZ", "ATE0", "ATL0", "ATS0", "ATH1", "ATSP0", "ATAT1", "010D", "015E", "017C"};
        for (String g : good) eq(g, ObdParse.check(g), "허용 " + g);
        for (String b : new String[]{"04", "03", "0A", "0902", "ATSH7E0", "ATCRA7E8", "010D1", "2E0101", "3101", "1003", "22F190", "", "010D\r04"}) {
            boolean refused;
            try { ObdParse.check(b); refused = false; } catch (SecurityException e) { refused = true; }
            eq(true, refused, "거부 " + b.replace("\r", "\\r"));
        }
        // 실차 응답 (ATS0 이라 공백 없음, 여러 ECU 가 답함)
        String r0C = "7E804410C0C76\n7E904410C0C76\n7EF04410C0C60";
        eq("[12, 118]", java.util.Arrays.toString(ObdParse.data(r0C, "0C")), "7E8 답 고르기");
        eq("[24]", java.util.Arrays.toString(ObdParse.data("7E9034104 18\n7EF0341041A", "04")), "7E8 없으면 처음 답");
        eq("9.4", ObdParse.decode("04", ObdParse.data("7E903410418", "04")), "엔진 부하");
        eq("98", ObdParse.decode("0B", ObdParse.data("7E803410B62", "0B")), "흡기 압력");
        eq("27", ObdParse.decode("0F", ObdParse.data("7E803410F43", "0F")), "흡기 온도");
        eq("6.63", ObdParse.decode("10", ObdParse.data("7E80441100297", "10")), "공기 유량");
        eq("29480", ObdParse.decode("23", ObdParse.data("7E80441230B84", "23")), "레일 압력");
        eq("17.3", ObdParse.decode("2C", ObdParse.data("7E803412C2C", "2C")), "EGR");
        eq("12.14", ObdParse.decode("42", ObdParse.data("7E80441422F6C", "42")), "ECU 전압");
        eq("0.60", ObdParse.decode("5E", ObdParse.data("7E806415E000C000C", "5E")), "연료 소비율");
        eq("9", ObdParse.decode("62", ObdParse.data("7E803416286", "62")), "실제 토크");
        eq("116.9", ObdParse.decode("7C", ObdParse.data("7E805417C000621", "7C")), "DPF 온도");
        eq("123.6", ObdParse.decode("78", ObdParse.data("7E80741780006640621", "78")), "배기 온도");
        eq("[0, 0, 0, 0, 0, 0, 0, 0, 0, 1]", java.util.Arrays.toString(ObdParse.data("7E8100C417000000000\n7E82100000000000155", "70")), "여러 프레임 조립 (70)");
        eq("null", ObdParse.value("7E8100C417000000000\n7E82100000000000155", "70"), "풀이식 없는 PID 는 값 없음");
        eq("null", ObdParse.data("NO DATA", "0D"), "NO DATA");
        eq("null", ObdParse.data("SEARCHING...\nUNABLE TO CONNECT", "0D"), "시동 꺼짐");
        eq(true, ObdParse.noVehicle("CAN ERROR"), "차량 오류");
        eq("00:11:22:33:44:55", ObdParse.conf("# 주석\nmac=00:11:22:33:44:55\npin=1234\n", "mac"), "설정 mac");
        eq("null", ObdParse.conf("mac=\n", "mac"), "빈 mac");
        eq(true, ObdParse.obdLike("OBDII"), "OBD 이름");
        eq(false, ObdParse.obdLike("Galaxy S24"), "폰 이름");

        long now = System.currentTimeMillis();
        VehicleState o = VehicleState.parse("t=" + now + ";obd=on;obdMap=98;obdBaro=100;obdFuel=0.60;obdIat=27;obdSpeed=0;obdLoad=9.4"
                + ";obdThr=18.4;obdMaf=6.63;obdRail=29480;obdEgr=17.3;obdVolt=12.14;obdTorque=9;obdDpf=116.9;obdEgt=123.6");
        eq("부스트 -0.02 bar · 연료 소비 0.6 L/h · 흡기 27°",
                o.lineText(java.util.Arrays.asList("boost", "fuelRate", "intake", "instEco"), 0), "OBD 셋째 줄 (정차 중 순간 연비 없음)");
        eq("부하 9% · 스로틀 18% · 공기 유량 6.6 g/s · 레일 압력 29.5 MPa\nEGR 17% · 전압 12.1 V · 토크 9% · DPF 117°\n배기 124°",
                o.lineText(java.util.Arrays.asList("load", "throttle", "maf", "rail", "egr", "ecuVolt", "torque", "dpf", "egt"), 0), "OBD 나머지");
        eq("-0.02 bar", o.big("boost", 0), "큰 칸 부스트");
        eq("순간 연비 12.5 km/L", VehicleState.parse("t=1;obdFuel=6.4;obdSpeed=80").small("instEco", 0), "순간 연비");
        eq("", VehicleState.parse("t=1;obd=nocar").lineText(java.util.Arrays.asList("boost", "fuelRate", "intake"), 0), "OBD 값 없으면 빈 줄");
        eq("OBD: 연결됨", o.obdStatus(), "OBD 상태");
        // 변속기 22 01A0/01A4 (OBDb bix, 여러 프레임)
        String a0 = "7E910216201A0000000\n7E92100000000000000\n7E9220000005A000000\n7E92300000008000000\n7E924000000000000", a4 = "7E910216201A4000000\n7E92100000000000000\n7E92200000000000000\n7E92300000000000006\n7E924700000000000";
        int[] p0 = ObdParse.uds(a0, ObdParse.TCU_HDR, "01A0"), p4 = ObdParse.uds(a4, ObdParse.TCU_HDR, "01A4");
        eq(30, p0 == null ? -1 : p0.length, "01A0 여러 프레임 조립");
        eq(0, ObdParse.tcuOffset(p0), "bix 기준 고르기 (레버 D, 미션오일 50°C)");
        eq(8, ObdParse.bits(p0, 160, 8, 0), "레버 값");
        eq("D", ObdParse.lever(8), "레버 D");
        eq(6, ObdParse.tcuGear(p4, 0), "현재 단수 6");
        eq(-1, ObdParse.tcuGear(p4, Integer.MIN_VALUE), "기준 모르면 단수 없음");
        eq(-1, ObdParse.bits(new int[]{1}, 8, 8, 0), "범위 밖");
        eq("D6", VehicleState.parse("t=1;pgsP=0;park=0;pgsR=0;pgsN=0;obdGearX=6;obdGear=3").gear(), "변속기 단수 우선");
        eq("D4", VehicleState.parse("t=1;pgsP=0;park=0;pgsR=0;pgsN=0;obdEcuGear=4").gear(), "엔진 쪽 기어 단수");
        eq("P", VehicleState.parse("t=1;pgsP=1;park=1;obdEcuGear=1").gear(), "P 는 단수 안 붙임");
        eq("연료 31°", VehicleState.parse("t=1;obdFuelT=31.2").small("fuelTemp", 0), "연료 온도");
        eq("앞타이어 36 35\n뒷타이어 36 36", VehicleState.parse("t=1;obdTpFl=36.2;obdTpFr=35.1;obdTpRl=36;obdTpRr=36").big("tpms", 0), "공기압 두 줄");
        eq("크랭크 토크 412 Nm", VehicleState.parse("t=1;obdCrankTq=412").small("crankTq", 0), "크랭크 토크");
        eq("미션오일 50°", VehicleState.parse("t=1;obdAtf=50").small("atfTemp", 0), "미션오일 온도");
        {
            // 실차 09:28 의 22 C00B 답 (C00B 뒤 바이트)
            int[] p = {0xFF,0xFF,0xFF,0x80,0xAF,0x44,0x04,0x00,0xAB,0x44,0x04,0x00,0xAF,0x44,0x04,0x00,0xAD,0x43,0x04,0x00,0x44,0x92,0xA9,0x92};
            eq("0", String.valueOf(ObdParse.tpmsOffset(p)), "공기압 기준");
            eq("공기압 35·34 / 35·35 psi", VehicleState.parse("t=1;obdTpFl=35.0;obdTpFr=34.2;obdTpRl=34.6;obdTpRr=35.0").small("tpms", 0), "공기압 줄");
            eq("배터리 수명 87%", VehicleState.parse("t=1;obdBatSoh=87").small("batSoh", 0), "배터리 수명");
        }
        eq("DPF 재생 후 123 km", VehicleState.parse("t=1;obdDpfDist=123.4").small("dpfDist", 0), "DPF 재생 후 거리");
        {
            // 22 ED03: 마지막 재생 누적 10000.000 km + 재생 후 123.456 km = 누적 10123.456 km (did 뒤 바이트, 기준 0)
            int[] b = new int[60];
            long[][] put = {{328, 10000000L}, {360, 123456L}, {392, 10123456L}};
            for (long[] pv : put) for (int i = 0; i < 4; i++) b[(int) pv[0] / 8 + i] = (int) ((pv[1] >> (24 - 8 * i)) & 0xFF);
            eq("0", String.valueOf(ObdParse.ed03Offset(b)), "ED03 기준");
            eq("123456", String.valueOf(ObdParse.bitsL(b, 360, 0)), "ED03 재생 후 거리");
        }
        eq("null", String.valueOf(VehicleState.parse("t=1;terrain=0;dmCur=15;dmBcm=-1").driveMode()), "드라이브 모드 값 없음 (15, -1)");
        eq("null", String.valueOf(VehicleState.parse("t=1;terrain=0;dmCur=15;dmBcm=2").driveMode()), "BCM 알림은 번호 체계가 달라 안 씀 (1.3.5)");
        eq("스포츠", VehicleState.parse("t=1;terrain=0;dmCur=1;dmBcm=3").driveMode(), "조회값 체계 1 = 스포츠 (1.3.5)");
        eq("스포츠", VehicleState.parse("t=1;terrain=0;dmCur=1").driveMode(), "드라이브 모드 조회 값");
        eq("험로 SAND", VehicleState.parse("t=1;terrain=2;dmCur=1").driveMode(), "험로 모드");
        eq("험로 MUD", VehicleState.parse("t=1;terrain=3").driveMode(), "험로 MUD");
        eq("스마트", VehicleState.parse("t=1;terrain=0;dmCur=5").driveMode(), "스마트 모드");
        eq("컴포트", VehicleState.parse("t=1;dmCur=0").driveMode(), "컴포트 모드");
        eq("모드 4", VehicleState.parse("t=1;dmCur=4").driveMode(), "모르는 모드 번호");
        eq("스포츠", VehicleState.parse("t=1;dmCur=1").big("driveMode", 0), "큰 칸 드라이브 모드");
        eq(3, VehicleState.defaultLine("boost"), "부스트 기본 셋째 줄");
        String r85 = "7E803418500\n7EF100C418507000700\n7EF2107C10000000006AA";
        eq("75.7", ObdParse.value(r85, "85"), "요소수 잔량 (7EF 여러 프레임, 7E8 은 지원 없음)");
        eq("요소수 76%", VehicleState.parse("t=1;obdUrea=75.7").small("ureaLvl", 0), "요소수 잔량 표시");
        eq("[0, 0, 141, 95, 237, 0, 27, 138, 153, 0, 0, 0, 0]", java.util.Arrays.toString(ObdParse.data("7E8100F417F00008D5F\n7E821ED001B8A990000\n7E8220000555555555555", "7F")), "여러 프레임 조립 (7F)");
        eq("null", ObdParse.decode("A4", ObdParse.data("7E80341A400", "A4")), "A4 실차 P (지원 표시 없음)");
        eq("6", ObdParse.decode("A4", ObdParse.data("7E80641A4026001C2", "A4")), "A4 6단");
        eq("D6", VehicleState.parse("t=1;pgsP=false;pgsR=false;pgsN=false;obdGear=6").gear(), "D6 표시");
        eq("798", ObdParse.decode("0C", ObdParse.data("7E804410C0C78", "0C")), "OBD 회전수");
        eq("null", ObdParse.decode("8B", ObdParse.data("7E803418B00", "8B")), "8B 실차(지원 표시 없음)");
        eq("1", ObdParse.decode("8B", ObdParse.data("7E807418B0101320010", "8B")), "8B 재생 중 비트");
        eq("[DPF 재생 중]", VehicleState.parse("t=1;obdRegen=1").warnings(), "DPF 재생 비트 경고");
        eq("[DPF 재생 중]", VehicleState.parse("t=1;obdDpf=560.0").warnings(), "DPF 온도 560°C 경고");
        eq("[]", VehicleState.parse("t=1;obdDpf=116.9;obdRegen=0").warnings(), "공회전 DPF 117°C 정상");
        eq("OBD: 어댑터에 연결 못 함 (시동·어댑터 전원, 폰 연결 확인) · 연결 시도 3회\n  마지막 실패: 연결 IOException: read failed",
                VehicleState.parse("t=1;obd=fail;obdTry=3;obdErr=연결 IOException: read failed").obdStatus(), "OBD 실패 이유");
    }

    /** 순정 내비 단속 카메라·구간단속 (실차 기록 2026-12-07 의 ClusterService 줄). */
    static void navi() {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.set(2026, 11, 7, 18, 17, 44);
        c.set(java.util.Calendar.MILLISECOND, 0);
        long now = c.getTimeInMillis();
        String p = "12-07 18:17:43.090 D/ClusterService(  682): NaviCluster.";
        NaviLive.feed("12-07 17:50:00.000 D/ClusterService(  682): NaviCluster.updateTBTTrapInfo() speedLimit: 50 speedInfoType: 1 x", now);
        eq(0, NaviLive.limit, "버퍼에 남은 옛 줄은 건너뜀");
        NaviLive.feed(p + "updateTBTTrapInfo() fixedSpeed: 0 mobileSpeed: 0 overSpeedAlarm: 0 redlineSpeed: 0 nonSpeed: 0 warningZone: 0 curveWarning: 0 mergeWarning: 0 tollGateCurrency: 0 tollGate: 0 displayTG: 0 barGraphLevel: 0 speedLimit: 90 busSpeed: 0 speedLimitType: 0 speedLimitUnit: 1 speedInfoType: 1 warningZone2: 0 warningZone3: 0 warningZone4: 0 displayCountry: 1cameraSafetyAlert1", now);
        NaviLive.feed(p + "updateNaviWarnDist() warnDistOverDec: 8 warnDistUnderDec: 9 warnDistScale: 1", now);
        NaviLive.feed(p + "updateNaviWarnDist() popupInfo: 0 popupDistOverDec: 65535 popupDistUnderDec: 15", now);
        NaviLive.feed(p + "updateSTD_POS_P_Info() offset: 28 messageType: 1 pathIndex: 0 cyclicCounter: 0 positionAge: 200 positionProbability: 31 positionIndex: 3 rangeAvgSpeed: 94 currentLane: 7 positionConfidence: 7 relativeHeading: 255", now);
        StringBuilder sb = new StringBuilder();
        NaviLive.append(sb, now);
        eq(";navLimit=90;navAvg=94;navDist=8900", sb, "구간 안 (제한·평균·남은 거리)");
        eq("구간 90 · 평균 94km/h 초과 · 8.9km", VehicleState.parse("t=1" + sb).small("camera", 0), "구간단속 글자");
        eq("90 · 평균 94km/h\n남은 8.9km", VehicleState.parse("t=1" + sb).big("camera", 0), "구간단속 칸 (두 줄)");
        eq(true, VehicleState.parse("t=1" + sb).cameraOver(), "평균이 제한보다 높으면 주황");
        NaviLive.feed(p + "updateSTD_POS_P_Info() offset: 28 rangeAvgSpeed: 0 currentLane: 7", now);
        NaviLive.feed(p + "updateTBTTrapInfo() barGraphLevel: 0 speedLimit: 70 speedInfoType: 1 x", now);
        NaviLive.feed(p + "updateNaviWarnDist() warnDistOverDec: 230 warnDistUnderDec: 0 warnDistScale: 0", now);
        sb = new StringBuilder();
        NaviLive.append(sb, now);
        eq(";navLimit=70;navDist=230", sb, "카메라 앞");
        eq("단속 70 · 230m", VehicleState.parse("t=1" + sb).small("camera", 0), "단속 카메라 글자");
        eq("70\n230m", VehicleState.parse("t=1" + sb).big("camera", 0), "단속 카메라 칸");
        sb = new StringBuilder();
        NaviLive.append(sb, now + 20000);
        eq("", sb, "15초 넘게 안 오면 뺌");
        NaviLive.feed(p + "updateTBTTrapInfo() barGraphLevel: 0 speedLimit: 0 speedInfoType: 0 x", now);
        sb = new StringBuilder();
        NaviLive.append(sb, now);
        eq("", sb, "카메라 지나면 뺌");
        eq(null, VehicleState.parse("t=1").small("camera", 0), "값 없으면 안 보임");
        c.set(java.util.Calendar.HOUR_OF_DAY, 9); // 로그 시계가 9시간 다른 시간대여도 받음
        NaviLive.feed("12-07 18:17:43.900 D/ClusterService(  682): NaviCluster.updateTBTTrapInfo() speedLimit: 80 speedInfoType: 1 x", c.getTimeInMillis());
        eq(80, NaviLive.limit, "시간대가 달라도 방금 줄은 받음");
    }
}
