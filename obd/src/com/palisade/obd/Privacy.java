package com.palisade.obd;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 기록에 남기기 전 개인정보 거르기 (USB 에 남는 보고서도 위치·전화번호·주소를 가립니다). */
public final class Privacy {
    private Privacy() {}

    private static final Pattern MAC = Pattern.compile("(?<![0-9A-Fa-f:])([0-9A-Fa-f]{2}):([0-9A-Fa-f]{2}):([0-9A-Fa-f]{2}):[0-9A-Fa-f]{2}:[0-9A-Fa-f]{2}:[0-9A-Fa-f]{2}(?![0-9A-Fa-f:])");
    private static final Pattern PHONE = Pattern.compile("(?<![0-9])(\\+?82[- ]?)?0?1[016789][- .]?[0-9]{3,4}[- .]?[0-9]{4}(?![0-9])");
    private static final Pattern NAME = Pattern.compile("(?i)(\\bname\\s*[=\\:]\\s*)[^,;)\\]]+");
    private static final Pattern LONGNUM = Pattern.compile("(?<![0-9])[0-9]{15,20}(?![0-9])");
    private static final Pattern DROP = Pattern.compile("(?i)(gps|nmea|latitud|longitud|\\blat\\s*[=:]|\\blon\\s*[=:]|\\blng\\s*[=:]|location|contact|phonebook|pbap|\\bmap\\b|sms|\\bvin\\b|imei|imsi|iccid|serialno|ssid|password|passwd|token|@[a-z0-9-]+\\.)");

    /** 블루투스 주소: 앞 3바이트(제조사 번호)만 남깁니다. 예 00:1D:A5:xx:xx:xx */
    public static String mac(String addr) {
        if (addr == null) return "";
        Matcher m = MAC.matcher(addr);
        if (!m.matches()) return "xx:xx:xx:xx:xx:xx";
        return (m.group(1) + ":" + m.group(2) + ":" + m.group(3)).toUpperCase(Locale.US) + ":xx:xx:xx";
    }

    /** 한 줄 거르기. 빼야 할 줄이면 null. */
    public static String line(String l) {
        if (l == null) return null;
        if (DROP.matcher(l).find()) return null;
        StringBuffer sb = new StringBuffer();
        Matcher m = MAC.matcher(l);
        while (m.find()) m.appendReplacement(sb, (m.group(1) + ":" + m.group(2) + ":" + m.group(3)).toUpperCase(Locale.US) + ":xx:xx:xx");
        m.appendTail(sb);
        String s = PHONE.matcher(sb.toString()).replaceAll("<x>");
        s = NAME.matcher(s).replaceAll("$1<이름>");
        return LONGNUM.matcher(s).replaceAll("<x>");
    }

    private static final Pattern OBD_NAME = Pattern.compile(
        "(?i)(obd|elm|v-?link|vgate|icar|konnwei|kw[0-9]{3}|viecar|veepeak|obdlink|carista|bafx|panlong|lelink|autophix|thinkcar|nexas|bluedriver|vlinker|scan ?tool|ios-vlink|android-vlink|\\bcar ?scanner)");

    /** 이름으로 보아 OBD 어댑터 같은지. */
    public static boolean obdLike(String name) {
        return name != null && OBD_NAME.matcher(name).find();
    }

    /** OBD 가 아닌 기기(폰 등)는 이름을 숨깁니다. */
    public static String name(String name) {
        if (name == null || name.isEmpty()) return "(이름 없음)";
        if (obdLike(name)) return name.replaceAll("[\\r\\n]", " ");
        return "(이름 숨김)";
    }
}
