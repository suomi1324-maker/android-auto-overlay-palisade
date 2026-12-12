package com.palisade.obd;

import java.util.List;
import java.util.regex.Pattern;

/** PC 에서 도는 시험: 가짜 ELM327 와 가짜 차량으로 읽기 전용 흐름과 보고서를 확인합니다. */
public final class HostTest {
    private static int fails = 0;

    // 개인정보 거르기 규칙. 보고서가 여기에 걸리지 않아야 합니다.
    static final Pattern UP_DROP = Pattern.compile(
        "(?i)(gps|nmea|\\$G[PNL](GGA|RMC|GSA|GSV|VTG|GLL)|latitud|longitud|\\blat\\s*[=:]|\\blon\\s*[=:]|\\blng\\s*[=:]|\\bwgs|location|geo[-_ ]?fix|"
        + "contact|phonebook|pbap|calllog|call_log|callhistory|\\bsms\\b|\\bmms\\b|address ?book|"
        + "\\bvin\\b|\\bimei\\b|\\bimsi\\b|\\biccid\\b|msisdn|serial ?no|serialno|ro\\.serialno|ssid|bssid|password|passwd|token|cookie|authorization)");
    static final Pattern UP_VIN = Pattern.compile(
        "(?<![0-9A-Za-z])(?=[A-HJ-NPR-Z0-9]*[0-9])(?=[A-HJ-NPR-Z0-9]*[A-HJ-NPR-Z])[A-HJ-NPR-Z0-9]{17}(?![0-9A-Za-z])");

    static void check(boolean ok, String what) {
        System.out.println((ok ? "  ok   " : "  FAIL ") + what);
        if (!ok) fails++;
    }

    public static void main(String[] a) throws Exception {
        System.out.println("== 허용 목록");
        String[] good = { "ATZ", "ATE0", "ATH1", "ATSP0", "ATRV", "ATDPN", "AT@1", "ATAT1", "0100", "01 0c", "0120", "0900", "03", "07", "0A", "ATSH7E0", "22ED01", "22ED03", "22ED05", "ATLP", "22ED07", "22ED29", "22ED94", "22E0F1", "ATSH7C6", "22B002", "ATSH770", "22BC09" };
        String[] bad = { "04", "0902", "0904", "14", "0400", "ATMA", "ATSH7E2", "22ED04", "ATSP6", "ATCRA7E8", "ATPP", "ATLP0", "STDI",
                         "0100\r04", "2E0101", "3101", "1003", "22F190", "", "AT", "01", "010C1", "ATBRD23", "ATSH7C7", "22B003", "2EB002", "22BC0A", "2EBC09" };
        for (String g : good) check(Guard.allowed(g.replace(" ", "").toUpperCase()), "허용: " + g);
        for (String b : bad) check(!Guard.allowed(b), "거부: " + b.replace("\r", "\\r"));
        try { Guard.check("04"); check(false, "04 는 예외"); } catch (SecurityException e) { check(true, "04 는 일반 허용 목록에서 SecurityException"); }
        check(Guard.checkClear("04").equals("04"), "지우기 전용 통로는 04 만");
        for (String b : new String[] { "0100", "03", "ATZ", "14", "04 00", "0400" }) {
            try { Guard.checkClear(b); check(!b.replace(" ", "").equals("04"), "지우기 통로 거부 아님: " + b); }
            catch (SecurityException e) { check(true, "지우기 통로 거부: " + b); }
        }

        System.out.println("== 정상 (시동 켜짐, ECU 2개)");
        FakeElm fake = new FakeElm();
        final StringBuilder log = new StringBuilder();
        Elm elm = new Elm(fake, new Elm.Log() { public void line(String s) { log.append(s).append('\n'); } });
        Elm.Result r = elm.run(60000);
        check(r.adapterOk, "어댑터 응답");
        check(r.adapterId.contains("ELM327"), "어댑터 이름 " + r.adapterId);
        check(r.voltage.equals("12.6V"), "전압 " + r.voltage);
        check(r.vehicleOk, "차량 응답");
        check(r.protocol == 6, "프로토콜 6 (CAN 11/500)");
        check(r.byEcu.size() == 2, "ECU 2개: " + r.byEcu.keySet());
        int expected = fake.ecus.get("7E8").size();
        check(r.supported.size() == expected, "지원 PID " + r.supported.size() + " == " + expected);
        check(r.values.size() == expected, "값이 온 PID " + r.values.size());
        check(r.mode09.contains(0x02) && r.mode09.size() == 4, "Mode 09 지원 목록 " + r.mode09);
        check("790 rpm".equals(Obd.decode(0x0C, r.values.get(0x0C).get(0).data)), "회전수 해석");
        check("83 °C".equals(Obd.decode(0x05, r.values.get(0x05).get(0).data)), "냉각수 해석");
        check("14.17 V".equals(Obd.decode(0x42, r.values.get(0x42).get(0).data)), "ECU 전압 해석");
        check(Obd.decode(0x85, r.values.get(0x85).get(0).data).startsWith("요소수 잔량 70.2"), "요소수 해석");
        check(r.values.get(0x0D).size() == 2, "두 ECU 가 같은 PID 에 답함");
        for (String c : fake.received) check(Guard.allowed(c), "보낸 명령 허용 목록 안: " + c);
        check(!fake.received.contains("04") && fake.clears == 0, "일반 점검은 고장코드를 지우지 않음");
        check(r.dtcRead && Elm.count(r.dtcStored) == 3, "저장 고장코드 3개 (여러 프레임 응답): " + r.dtcStored);
        check(r.dtcStored.get("7E8").contains("P0420") && r.dtcStored.get("7E8").contains("P0300"), "코드 해석 P0420·P0300");
        check(r.dtcStored.containsKey("7E9") && r.dtcStored.get("7E9").isEmpty(), "코드 없는 ECU 도 응답으로 기록");
        check(Elm.count(r.dtcPending) == 1 && Elm.count(r.dtcPermanent) == 0, "대기 1개, 영구 0개");
        boolean noIdent = true;
        for (String c : fake.received) if (c.startsWith("09") && !c.equals("0900")) noIdent = false;
        check(noIdent, "식별 정보(Mode 09 값) 요청 없음");

        StringBuilder rep = new StringBuilder();
        Elm.report(r, rep);
        StringBuilder js = new StringBuilder("{");
        Elm.json(r, js);
        js.append('}');
        String all = rep + "\n" + log + "\n" + js;
        System.out.println(rep);
        check(rep.toString().contains("지원 PID 수: " + expected + "개"), "보고서에 개수");
        int dropped = 0, vins = 0;
        for (String l : all.split("\n")) {
            if (UP_DROP.matcher(l).find()) { dropped++; System.out.println("    업로더가 뺄 줄: " + l); }
            if (UP_VIN.matcher(l).find()) { vins++; System.out.println("    차대번호로 가려질 줄: " + l); }
        }
        check(dropped == 0, "업로더 거르기에 빠지는 줄 없음");
        check(vins == 0, "차대번호처럼 보이는 글자 덩어리 없음");
        check(js.toString().startsWith("{\"adapter_ok\":true") && js.toString().endsWith("}}"), "JSON 모양");

        System.out.println("== 고장코드 지우기: 엔진이 돌면 거부");
        FakeElm run1 = new FakeElm();
        Elm.Result c1 = new Elm(run1, null).clearCodes();
        check(c1.clearOutcome.startsWith("refused:엔진이 돌고 있음"), "거부: " + c1.clearOutcome);
        check(!run1.received.contains("04") && run1.clears == 0, "04 를 보내지 않음");
        check(Elm.count(c1.dtcStored) == 3, "거부해도 코드는 기록");

        System.out.println("== 고장코드 지우기: 시동 꺼짐·정차");
        FakeElm off1 = new FakeElm();
        off1.engineOff();
        Elm.Result c2 = new Elm(off1, null).clearCodes();
        check(c2.clearOutcome.equals("done"), "지움: " + c2.clearOutcome);
        check(off1.clears == 1, "04 는 정확히 한 번");
        int idx04 = off1.received.indexOf("04"), idx03 = off1.received.indexOf("03");
        check(idx03 >= 0 && idx03 < idx04, "지우기 전에 코드를 먼저 읽음");
        check(Elm.count(c2.dtcStored) == 3 && Elm.count(c2.afterStored) == 0, "전 3개 → 후 0개");
        for (String c : off1.received) check(Guard.allowed(c) || c.equals("04"), "지우기 절차 명령: " + c);
        StringBuilder cr = new StringBuilder();
        Elm.clearReport(c2, cr);
        System.out.println(cr);
        StringBuilder cj = new StringBuilder("{");
        Elm.json(c2, cj);
        check(cj.toString().contains("\"clear\":{\"outcome\":\"done\""), "JSON 에 지우기 결과");

        System.out.println("== 고장코드 지우기: 차량 응답 없음");
        FakeElm dead = new FakeElm();
        dead.vehicleOn = false;
        Elm.Result c3 = new Elm(dead, null).clearCodes();
        check(c3.clearOutcome.startsWith("refused:") && !dead.received.contains("04"), "차량 없으면 거부");

        System.out.println("== 시동 꺼짐 (차량 응답 없음)");
        FakeElm off = new FakeElm();
        off.vehicleOn = false;
        Elm.Result r2 = new Elm(off, null).run(60000);
        check(r2.adapterOk && !r2.vehicleOk, "어댑터는 응답, 차량은 응답 없음");
        check(r2.vehicleError.contains("UNABLE TO CONNECT"), "오류: " + r2.vehicleError);
        for (String c : off.received) check(Guard.allowed(c), "보낸 명령 허용 목록 안: " + c);

        System.out.println("== 어댑터 무응답");
        FakeElm mute = new FakeElm();
        mute.silent = true;
        long t0 = System.currentTimeMillis();
        Elm.Result r3 = new Elm(mute, null).run(60000);
        check(!r3.adapterOk, "어댑터 응답 없음으로 판정");
        check(System.currentTimeMillis() - t0 < 10000, "10초 안에 끝남");

        System.out.println("== 응답 해석");
        List<Obd.Frame> f = Obd.frames("18DAF110064100BE3FA813\r18DAF11806410098180001", 7, true);
        check(f.size() == 2 && f.get(0).ecu.equals("18DAF110") && f.get(0).data[0] == 0x41, "CAN 29비트 헤더");
        f = Obd.frames("41 0C 1A F8\r41 0C 1B 00", 6, false);
        check(f.size() == 2 && f.get(1).data[2] == 0x1B, "헤더 없음");
        f = Obd.frames("48 6B 10 41 0D 32 AB", 3, true);
        check(f.size() == 1 && f.get(0).data.length == 3 && f.get(0).data[2] == 0x32, "옛 방식(ISO 9141) 헤더·체크섬");
        check(Obd.bitmap(0, new int[] { 0xBE, 0x1F, 0xA8, 0x13 }).size() == 17, "지원 목록 비트");
        check(Elm.pretty("7E8064100BE3FA813").equals("7E8 06 41 00 BE 3F A8 13"), "띄어 적기");

        List<Obd.Frame> m = Obd.messages("7E8 10 0A 43 04 04 20 01 71\r7E8 21 03 00 01 02 00 00 00\r7E9 02 43 00", 6, true);
        check(m.size() == 2, "ISO-TP 메시지 모으기");
        check(Obd.dtcs("7E8 10 0A 43 04 04 20 01 71\r7E8 21 03 00 01 02 00 00 00", 6, true, 0x43).get("7E8").size() == 4, "여러 프레임 고장코드 4개");
        check(Obd.dtcs("00A\r0: 43 04 04 20 01 71\r1: 03 00 C1 02 00 00 00", 6, false, 0x43).get("?").contains("U0102"), "헤더 없는 여러 프레임 + U 코드");
        check(Obd.dtc(0x04, 0x20).equals("P0420") && Obd.dtc(0x41, 0x23).equals("C0123") && Obd.dtc(0x9A, 0x01).equals("B1A01"), "코드 글자");
        System.out.println("== 개인정보");
        check(Privacy.mac("00:1d:a5:12:34:56").equals("00:1D:A5:xx:xx:xx"), "주소 앞 3바이트만");
        check(Privacy.name("Galaxy S24 of Someone").equals("(이름 숨김)"), "폰 이름 숨김");
        check(Privacy.name("OBDII").equals("OBDII") && Privacy.obdLike("V-LINK") && Privacy.obdLike("Vgate iCar Pro") && Privacy.obdLike("OBDLink LX"), "OBD 이름 알아봄");
        check(Privacy.line("lat=37.123456 lon=127.1234") == null, "위치 줄 뺌");
        check(Privacy.line("[AA >> PP] Wireless ==> RFCOMM Disconnect Info, name: Jeon S24+").endsWith("name: <이름>"), "로그의 기기 이름 가림");
        check(Privacy.line("bt addr 00:11:22:33:44:55 call 010-1234-5678").equals("bt addr 00:11:22:xx:xx:xx call <x>"), "주소·전화 가림");

        System.out.println(fails == 0 ? "모든 시험 통과" : fails + "개 실패");
        System.exit(fails == 0 ? 0 : 1);
    }
}
