package com.palisade.aawidget;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.Deflater;

/**
 * 로그 리포트: 개인정보를 가린 짧은 글을 압축해 QR 주소의 # 뒤에 담습니다.
 * # 뒤는 폰 브라우저가 서버로 보내지 않습니다. 차와 앱은 아무것도 전송하지 않고, 사용자가 폰에서 보내기를 눌러야 전송됩니다.
 */
public final class LogReport {
    private LogReport() {
    }

    /** 폰에서 열리는 확인 화면 (docs/r/index.html). */
    static final String PAGE = "https://suomi1324-maker.github.io/android-auto-overlay-palisade/r/#";
    /** 차 화면(높이 720)에서 한 칸이 6픽셀이 되는 한도. 더 키우면 칸이 작아져 폰이 못 읽을 수 있습니다. */
    static final int MAX_VERSION = 20;
    static final int FORMAT = 1;

    /** 자주 나오는 말. 압축할 때 미리 알려 두면 짧은 로그가 훨씬 작아집니다. 페이지와 같아야 하므로 바꾸면 FORMAT 도 올립니다. */
    static final String DICT = "java.lang.SecurityException: java.lang.IllegalStateException: java.lang.IllegalArgumentException: "
            + "java.lang.RuntimeException: java.lang.NullPointerException: java.net.BindException: bind failed: EADDRINUSE (Address already in use)"
            + "java.io.IOException: read failed, socket might closed or timeout, read ret: -1"
            + "\n  at android.app.ActivityThread.\n  at android.os.Handler.dispatchMessage(Handler.java:102)\n  at android.view.View"
            + "\n  at com.palisade.obd.\n  at com.palisade.aawidget.collector.Main.\n  at com.palisade.aawidget.SettingsActivity."
            + "\n  at com.palisade.aawidget.OverlayService. aawidget: server failed: aawidget: drive mode event "
            + "aawidget: drive mode base (showing aawidget: drive mode read aawidget: ignition on, resuming\naawidget: ignition off, parking\n"
            + "OBD 연결 insecure-ch1: 20초 안에 연결 안 됨\nOBD 통신: 블루투스 꺼짐\n"
            + "[상태]\n위젯 1.4.\n안드로이드 4.4.2\n차종 palisade diesel gasoline\n수집기 정상\nOBD 연결됨\n화면 AA·카플레이\n[오류]\n[기록]\n12-";

    private static final Pattern DROP = Pattern.compile("(?i)(gps|nmea|latitud|longitud|\\blat\\s*[=:]|\\blon\\s*[=:]|\\blng\\s*[=:]|location"
            + "|contact|phonebook|\\bsms\\b|\\bvin\\b|imei|imsi|iccid|serialno|ssid|password|passwd|\\bpin\\b|token|차대번호)");
    private static final Pattern MAC = Pattern.compile("(?<![0-9A-Fa-f])[0-9A-Fa-f]{2}([:_-])[0-9A-Fa-f]{2}(\\1[0-9A-Fa-f]{2}){4}(?![0-9A-Fa-f])");
    private static final Pattern VIN = Pattern.compile("(?<![A-Za-z0-9])(?=[A-Z0-9]*[0-9])[A-HJ-NPR-Z0-9]{17}(?![A-Za-z0-9])");
    private static final Pattern MAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+\\.[A-Za-z.]+");
    private static final Pattern PHONE = Pattern.compile("(?<![0-9])(\\+?82[- ]?)?0?1[016789][- .]?[0-9]{3,4}[- .]?[0-9]{4}(?![0-9])");
    private static final Pattern COORD = Pattern.compile("(?<![0-9.])[0-9]{2,3}\\.[0-9]{4,}(?![0-9.])");
    private static final Pattern LONG = Pattern.compile("(?<![0-9])[0-9]{14,}(?![0-9])");

    /** 개인정보를 뺀 한 줄. 통째로 빼야 하면 null. */
    static String mask(String l) {
        if (l == null || DROP.matcher(l).find()) return null;
        for (Pattern p : new Pattern[]{MAC, VIN, MAIL, PHONE, COORD, LONG}) l = p.matcher(l).replaceAll(Matcher.quoteReplacement("(가림)"));
        return l;
    }

    static final class Result {
        /** 폰에 그대로 보이는 글 */
        String text;
        String digits;
        boolean[][] qr;
        /** 자리가 모자라 뺀 오래된 줄 수 */
        int dropped;
    }

    /**
     * head 는 늘 담고, log 는 새 줄부터 들어가는 만큼 담습니다 (log 는 오래된 줄이 앞).
     */
    static Result make(List<String> head, List<String> log) {
        List<String> h = masked(head), l = masked(log);
        int room = QrCode.digitCapacity(MAX_VERSION, PAGE.length());
        int lo = 0, hi = l.size(); // 뺄 줄 수
        while (lo < hi) {
            int mid = (lo + hi) / 2;
            if (digits(text(h, l, mid)).length() <= room) hi = mid;
            else lo = mid + 1;
        }
        // 기록을 다 빼도 넘치면(오류 글이 아주 긴 경우) 상태 줄도 뒤에서부터 뺍니다.
        while (lo == l.size() && h.size() > 1 && digits(text(h, l, lo)).length() > room) h.remove(h.size() - 1);
        Result r = new Result();
        r.dropped = lo;
        r.text = text(h, l, lo);
        r.digits = digits(r.text);
        r.qr = QrCode.make(PAGE, r.digits, MAX_VERSION);
        return r;
    }

    private static final int FRAMES = 6;

    /**
     * 여러 기록 파일의 줄을 시각 순으로 합칩니다. 시각이 없는 줄은 바로 앞줄에 이어지는 내용으로 보고,
     * 오류 위치 줄은 FRAMES 개까지만 남깁니다.
     */
    static List<String> merge(List<List<String>> files) {
        List<String[]> items = new ArrayList<String[]>();
        for (List<String> f : files) {
            String[] cur = null;
            int frames = 0;
            for (String s : f) {
                if (STAMP.matcher(s).find()) {
                    cur = new String[]{s.substring(0, 19), s.substring(5)};
                    items.add(cur);
                    frames = 0;
                } else if (cur != null) {
                    String t = s.trim();
                    if (t.startsWith("Caused by:")) frames = 0;
                    if (t.length() == 0 || t.startsWith("... ") || t.startsWith("at ") && ++frames > FRAMES) continue;
                    cur[1] += "\n" + (t.startsWith("at ") ? "  " : "") + t;
                }
            }
        }
        java.util.Collections.sort(items, new java.util.Comparator<String[]>() {
            public int compare(String[] a, String[] b) {
                return a[0].compareTo(b[0]);
            }
        });
        List<String> out = new ArrayList<String>();
        for (String[] x : items) out.addAll(java.util.Arrays.asList(x[1].split("\n")));
        return out;
    }

    private static final Pattern STAMP = Pattern.compile("^20[0-9]{2}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2} ");

    private static List<String> masked(List<String> in) {
        List<String> out = new ArrayList<String>();
        for (String s : in) {
            String m = mask(s);
            if (m != null) out.add(m);
        }
        return out;
    }

    private static String text(List<String> head, List<String> log, int skip) {
        StringBuilder sb = new StringBuilder();
        for (String s : head) sb.append(s).append('\n');
        sb.append("[기록]\n");
        for (int i = skip; i < log.size(); i++) sb.append(log.get(i)).append('\n');
        return sb.toString();
    }

    /** 첫 바이트 = 형식 번호, 나머지 = deflate. 통째로 큰 수 하나로 보고 10진수로 적습니다. */
    static String digits(String text) {
        try {
            Deflater d = new Deflater(9, true);
            d.setDictionary(DICT.getBytes("UTF-8"));
            d.setInput(text.getBytes("UTF-8"));
            d.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.write(FORMAT);
            byte[] buf = new byte[1024];
            while (!d.finished()) out.write(buf, 0, d.deflate(buf));
            d.end();
            return new BigInteger(1, out.toByteArray()).toString();
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
