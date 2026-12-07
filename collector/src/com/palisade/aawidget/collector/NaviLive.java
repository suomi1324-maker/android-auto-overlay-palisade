package com.palisade.aawidget.collector;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.Calendar;

/**
 * Speed camera and section (average speed) enforcement from the stock navigation (read-only).
 *
 * The stock navigation sends cluster data through ClusterService, which logs every frame as
 * "D/ClusterService( 682): NaviCluster.<method>() ...". We follow those lines with logcat and keep
 * three numbers. No location: ClusterService lines carry none, and we keep nothing else.
 *
 * Mapping (in-car recording 2026-12-07, two 90 km/h sections and a fixed 70 km/h camera):
 *   updateTBTTrapInfo()      speedInfoType 1 + speedLimit N   -> camera or section limit N (0 clears it)
 *   updateNaviWarnDist()     warnDistOverDec / UnderDec / Scale -> distance to the camera, or to the section end
 *                            Scale 0 = metres (OverDec); Scale 1 = km with one decimal (OverDec.UnderDec)
 *   updateSTD_POS_P_Info()   rangeAvgSpeed N (> 0 only inside a section) -> section average speed
 *
 * Output keys: navLimit (km/h), navDist (m), navAvg (km/h). Only while fresh.
 */
final class NaviLive {

    static final long FRESH = 15000L;

    static volatile int limit;
    static volatile long limitAt;
    static volatile int distM = -1;
    static volatile long distAt;
    static volatile int avg;
    static volatile long avgAt;
    static Thread thread;

    static synchronized void ensure() {
        if (thread != null) return;
        thread = new Thread(new Runnable() {
            public void run() {
                while (true) {
                    if (!Main.parked) follow();
                    try {
                        Thread.sleep(10000);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
        }, "navi-live");
        thread.setDaemon(true);
        thread.start();
    }

    /** The running logcat, so park() can stop it. */
    static volatile Process current;

    /** Ignition off: stop reading logcat until the ignition is back on (the thread waits in 10 s steps). */
    static void park() {
        Process p = current;
        if (p != null) p.destroy();
        limit = 0;
        distM = -1;
        avg = 0;
    }

    static void follow() {
        Process p = null;
        try {
            p = Runtime.getRuntime().exec(new String[]{"/system/bin/logcat", "-v", "time", "ClusterService:D", "*:S"});
            current = p;
            p.getOutputStream().close();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) feed(line, System.currentTimeMillis());
        } catch (Throwable ignored) {
        } finally {
            current = null;
            if (p != null) p.destroy();
        }
    }

    /** One logcat line ("12-07 18:17:43.630 D/ClusterService(  682): NaviCluster...."). Old lines from the buffer are skipped. */
    static void feed(String line, long now) {
        int k = line.indexOf("NaviCluster.");
        if (k < 0) return;
        if (!recent(logTime(line, now), now)) return;
        long at = now;
        String s = line.substring(k);
        if (s.startsWith("NaviCluster.updateTBTTrapInfo()")) {
            int type = num(s, "speedInfoType:");
            int lim = num(s, "speedLimit:");
            limit = type == 1 && lim > 0 && lim < 200 ? lim : 0;
            limitAt = at;
        } else if (s.startsWith("NaviCluster.updateNaviWarnDist() warnDistOverDec:")) {
            int over = num(s, "warnDistOverDec:"), under = num(s, "warnDistUnderDec:"), scale = num(s, "warnDistScale:");
            int m = -1;
            if (over >= 0 && over < 65535) {
                if (scale == 0) m = over;
                else if (scale == 1 && under >= 0 && under <= 9) m = over * 1000 + under * 100;
            }
            distM = m;
            distAt = at;
        } else if (s.startsWith("NaviCluster.updateSTD_POS_P_Info()")) {
            int a = num(s, "rangeAvgSpeed:");
            avg = a > 0 && a < 250 ? a : 0;
            avgAt = at;
        }
    }

    /** navLimit / navDist / navAvg while a camera or section is active. */
    static void append(StringBuilder sb, long now) {
        boolean inSection = avg > 0 && now - avgAt < FRESH;
        boolean distFresh = distM >= 0 && now - distAt < FRESH;
        // The limit frame only comes on change; it stays valid while distances or the average keep coming.
        boolean active = limit > 0 && (distFresh || inSection);
        if (!active && !inSection) return;
        if (limit > 0) sb.append(";navLimit=").append(limit);
        if (inSection) sb.append(";navAvg=").append(avg);
        if (distFresh) sb.append(";navDist=").append(distM);
    }

    /**
     * Skips old lines that logcat prints from its buffer when it starts. The log clock may be in another
     * time zone than this process, so the difference is taken modulo 15 minutes (time zones are whole quarters).
     */
    static boolean recent(long at, long now) {
        if (at < 0) return false;
        long q = 15L * 60 * 1000;
        long d = ((now - at) % q + q) % q;
        return d < FRESH || q - d < 2000L;
    }

    static int num(String s, String key) {
        int i = s.indexOf(key);
        if (i < 0) return -1;
        i += key.length();
        while (i < s.length() && s.charAt(i) == ' ') i++;
        int st = i;
        while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
        if (i == st || i - st > 6) return -1;
        return Integer.parseInt(s.substring(st, i));
    }

    /** "MM-dd HH:mm:ss.SSS" at the start of the line, in this year (or last year around New Year). -1 if unreadable. */
    static long logTime(String line, long now) {
        try {
            if (line.length() < 18 || line.charAt(2) != '-' || line.charAt(5) != ' ') return -1;
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(now);
            c.set(Calendar.MONTH, Integer.parseInt(line.substring(0, 2)) - 1);
            c.set(Calendar.DAY_OF_MONTH, Integer.parseInt(line.substring(3, 5)));
            c.set(Calendar.HOUR_OF_DAY, Integer.parseInt(line.substring(6, 8)));
            c.set(Calendar.MINUTE, Integer.parseInt(line.substring(9, 11)));
            c.set(Calendar.SECOND, Integer.parseInt(line.substring(12, 14)));
            c.set(Calendar.MILLISECOND, Integer.parseInt(line.substring(15, 18)));
            long t = c.getTimeInMillis();
            if (t - now > 180L * 24 * 3600 * 1000) {
                c.add(Calendar.YEAR, -1);
                t = c.getTimeInMillis();
            }
            return t;
        } catch (Throwable e) {
            return -1;
        }
    }
}
