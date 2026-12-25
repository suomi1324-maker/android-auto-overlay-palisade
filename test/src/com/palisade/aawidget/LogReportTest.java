package com.palisade.aawidget;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.Inflater;

/** 로그 리포트: 개인정보 가림, 기록 합치기, 압축을 풀면 그대로인지, 폰 페이지와 사전이 같은지. 인자 = docs/r/index.html */
public class LogReportTest {
    static void eq(Object want, Object got, String what) {
        if (!String.valueOf(want).equals(String.valueOf(got))) throw new AssertionError(what + ": want [" + want + "] got [" + got + "]");
        System.out.println("ok   " + what);
    }

    static String unpack(String digits) throws Exception {
        byte[] raw = new BigInteger(digits).toByteArray();
        Inflater f = new Inflater(true);
        f.setDictionary(LogReport.DICT.getBytes("UTF-8"));
        f.setInput(raw, 1, raw.length - 1);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[1024];
        for (int n; (n = f.inflate(b)) > 0; ) o.write(b, 0, n);
        return raw[0] + ":" + o.toString("UTF-8");
    }

    public static void main(String[] a) throws Exception {
        eq("addr (가림) x", LogReport.mask("addr 00:1D:A5:12:34:56 x"), "어댑터 주소 가림");
        eq("mac (가림)", LogReport.mask("mac 00-1d-a5-12-34-56"), "어댑터 주소 (-) 가림");
        eq("car (가림) end", LogReport.mask("car KMHR381ABPU123456 end"), "차대번호 가림");
        eq("at (가림),(가림) z", LogReport.mask("at 37.56651,126.97801 z"), "좌표 가림");
        eq("call (가림)", LogReport.mask("call 010-1234-5678"), "전화번호 가림");
        for (String s : new String[]{"PIN 1234", "pin=0000", "gps 37.5", "VIN x", "ssid home"}) eq(null, LogReport.mask(s), "줄째 뺌: " + s);
        String keep = "12-25 10:31:07 OBD fail: 통신 IOException: read failed, read ret: -1";
        eq(keep, LogReport.mask(keep), "보통 오류 줄은 그대로");

        List<String> app = Arrays.asList("잘린 줄", "2026-12-31 23:59:00 위젯 꺼짐 java.lang.RuntimeException", "\tat a.A.a(A.java:1)", "\tat a", "\tat a", "\tat a",
                "\tat a", "\tat a", "\tat 일곱째", "Caused by: x", "\tat b", "\t... 5 more");
        List<String> col = Arrays.asList("2026-12-31 23:58:00 앞", "2027-01-01 00:00:01 뒤");
        List<String> m = LogReport.merge(Arrays.asList(app, col));
        eq("12-31 23:58:00 앞", m.get(0), "시각 순으로 합침");
        eq("01-01 00:00:01 뒤", m.get(m.size() - 1), "해가 바뀌어도 순서 유지");
        eq(false, m.toString().contains("일곱째") || m.toString().contains("more"), "오류 위치는 6줄까지");
        eq(true, m.contains("Caused by: x") && m.contains("  at b"), "원인 오류는 남김");

        List<String> head = Arrays.asList("[상태]", "위젯 1.4.9"), log = new ArrayList<String>();
        for (int i = 0; i < 500; i++) log.add("12-25 10:00:00 줄 " + i + " " + Integer.toHexString(i * 7919 * 7919));
        LogReport.Result r = LogReport.make(head, log);
        eq(true, r.qr != null && r.qr.length <= 97 && r.dropped > 0, "넘치면 오래된 줄부터 빼고 QR 한도 안");
        eq(true, r.text.contains("줄 499 "), "가장 새 줄은 남음");
        eq("1:" + r.text, unpack(r.digits), "압축을 풀면 그대로");
        List<String> big = new ArrayList<String>(head);
        java.util.Random q = new java.util.Random(1);
        for (int i = 0; i < 60; i++) big.add("OBD " + Long.toHexString(q.nextLong()) + Long.toHexString(q.nextLong()));
        eq(true, LogReport.make(big, log).qr != null, "상태 줄이 너무 길어도 QR 은 만들어짐");

        String page = new String(Files.readAllBytes(Paths.get(a[0])), "UTF-8");
        eq(true, page.contains("const DICT = \"" + LogReport.DICT.replace("\n", "\\n") + "\";"), "폰 페이지 사전과 같음");
        eq(true, page.contains("const FORMAT = " + LogReport.FORMAT + ";"), "폰 페이지 형식 번호와 같음");
    }
}
