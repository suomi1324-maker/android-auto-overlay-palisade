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
        mTitle = null;
        mArtist = null;
        artOn = false;
        distM = -1;
        avg = 0;
    }

    static void follow() {
        Process p = null;
        try {
            p = Runtime.getRuntime().exec(new String[]{"/system/bin/logcat", "-v", "time", "ClusterService:D",
                    // 1.0.3: 곡 정보 (순정 블루투스·라디오 화면과 계기판 미디어 줄이 남기는 로그)
                    "SplitScreen:D", "SplitScreenViewBTAudio:D", "BTA_BT_PLAYER_MANAGER:D", "AAProjection:I", "CarPlay_:I",
                    "AvrcpControllerService:D", "*:S"});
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
        media(line, now);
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

    // ------------------------------------------------------------ 곡 정보 (1.0.3)

    static volatile String mTitle, mArtist, mSrc;
    /** 블루투스 앨범아트를 복사해 둔 파일과 바뀔 때마다 늘어나는 번호 (위젯이 다시 읽을 때 씀). */
    static final String ART_FILE = "/data/local/tmp/palisade-aawidget/media-art.jpg";
    static volatile int artSeq;
    static volatile boolean artOn;
    static final java.util.regex.Pattern ART = java.util.regex.Pattern.compile("CoverArt mLastAlbumArtPath \\S+ path (/mnt/bt_cover_art/\\d+/\\d+\\.jpg)");
    static final java.util.regex.Pattern BT_UI = java.util.regex.Pattern.compile("Artist name\\.\\. ?(.*?)song name\\.\\. ?(.*?)play status");
    static final java.util.regex.Pattern BT_MGR = java.util.regex.Pattern.compile("title name: ?(.*?) artist name: ?(.*)$");
    static final java.util.regex.Pattern SPLIT = java.util.regex.Pattern.compile("songName : ?(.*?) , ArtistName : ?(.*?), CurrentTime");
    static final java.util.regex.Pattern AA = java.util.regex.Pattern.compile("setMusicInfo \\[title: ?(.*?)\\s+artist: ?(.*?)\\s+album:");
    static final java.util.regex.Pattern AA_JSON = java.util.regex.Pattern.compile("writeSongInfo\\(\\).*?songTitle : ?(.*?), artist : ?(.*?), album");
    static final java.util.regex.Pattern CLUSTER = java.util.regex.Pattern.compile("(?:update|restore)ClusterInfo\\(?\\)?::mode = ?(.*?), ?(?:seconds|track) = ?\\d+, ?title = ?(.*?)(?:, user input.*)?$");

    /**
     * 순정 화면이 남기는 곡 정보 줄에서 제목·가수만 꺼냅니다. 기기 이름 같은 다른 칸은 버립니다.
     *   SplitScreenViewBTAudio: "onBtAudioStatusUpdate ...Artist name.. A song name.. T play status.."  (블루투스)
     *   BTA_BT_PLAYER_MANAGER : "title name: T artist name: A"                                          (블루투스)
     *   SplitScreen           : "onConnectivityStatusUpdate songName : T , ArtistName : A, CurrentTime"   (라디오 등)
     *   ClusterService        : "updateClusterInfo::mode = M,seconds = 0, title = T, ..."                 (계기판, 제목만)
     */
    static void media(String line, long now) {
        try {
            java.util.regex.Matcher m;
            if (line.contains("CoverArt mLastAlbumArtPath") && (m = ART.matcher(line)).find()) {
                copyArt(m.group(1));
            } else if (line.contains("onBtAudioStatusUpdate") && (m = BT_UI.matcher(line)).find()) {
                setMedia(m.group(2), m.group(1), "BT");
            } else if (line.contains("BTA_BT_PLAYER_MANAGER") && (m = BT_MGR.matcher(line)).find()) {
                setMedia(m.group(1), m.group(2), "BT");
            } else if (line.contains("setMusicInfo") && (m = AA.matcher(line)).find()) {
                setMedia(m.group(1), m.group(2), "AA"); // 안드로이드 오토 (실차 로그 2026-12-13)
            } else if (line.contains("writeSongInfo") && (m = AA_JSON.matcher(line)).find()) {
                setMedia(m.group(1), m.group(2), "AA");
            } else if (line.contains("onConnectivityStatusUpdate") && (m = SPLIT.matcher(line)).find()) {
                setMedia(m.group(1), m.group(2), "AA"); // 프로젝션(안드로이드 오토·카플레이) 오른쪽 화면
            } else if (line.contains("ClusterInfo") && line.contains("title =") && (m = CLUSTER.matcher(line)).find()) {
                String t = clean(m.group(2));
                mSrc = srcOf(clean(m.group(1)));
                if (!"BT".equals(mSrc)) artOn = false;
                if (t != null && !t.equals(mTitle)) {
                    mTitle = t;
                    mArtist = null; // 계기판 줄에는 가수가 없습니다. 다른 줄이 곧 채웁니다.
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** 계기판 모드 이름 → BT / AA / CP / RADIO / USB. */
    static String srcOf(String mode) {
        if (mode == null) return null;
        String u = mode.toUpperCase(java.util.Locale.US);
        if (u.contains("BLUETOOTH")) return "BT";
        if (u.contains("GPM") || u.contains("ANDROID")) return "AA";
        if (u.contains("DIPO") || u.contains("CARPLAY")) return "CP";
        if (u.contains("FM") || u.contains("AM") || u.contains("RADIO") || u.contains("DMB")) return "RADIO";
        if (u.contains("USB")) return "USB";
        return u.length() > 12 ? u.substring(0, 12) : u;
    }

    /** 블루투스 앨범아트(/mnt/bt_cover_art/..jpg)를 위젯이 읽을 수 있는 곳에 복사합니다. 1 MB 넘으면 버립니다. */
    static void copyArt(String path) {
        try {
            java.io.File f = new java.io.File(path);
            if (!f.isFile() || f.length() > 1024 * 1024) return;
            java.io.File out = new java.io.File(ART_FILE);
            java.io.File tmp = new java.io.File(ART_FILE + ".tmp");
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            java.io.FileOutputStream o = new java.io.FileOutputStream(tmp);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            in.close();
            o.close();
            tmp.setReadable(true, false);
            if (tmp.renameTo(out)) {
                out.setReadable(true, false);
                artSeq++;
                artOn = true;
            }
        } catch (Throwable ignored) {
        }
    }

    static void setMedia(String t, String a, String src) {
        t = clean(t);
        if (t == null) return;
        if (src != null && !"BT".equals(src)) artOn = false;
        mTitle = t;
        mArtist = clean(a);
        if (src != null) mSrc = src;
    }

    static String clean(String x) {
        if (x == null) return null;
        x = x.replace(';', ',').replace('=', ':').replace('\n', ' ').trim();
        if (x.length() == 0 || x.equals("FFFF") || x.equalsIgnoreCase("null") || x.equalsIgnoreCase("unknown")) return null;
        return x.length() > 80 ? x.substring(0, 80) : x;
    }

    /** navLimit / navDist / navAvg while a camera or section is active. */
    static void append(StringBuilder sb, long now) {
        String mt = mTitle, ma = mArtist;
        if (mt != null) sb.append(";mediaT=").append(mt);
        if (mt != null && ma != null) sb.append(";mediaA=").append(ma);
        if (mt != null && mSrc != null) sb.append(";mediaSrc=").append(mSrc);
        if (mt != null && artOn) sb.append(";mediaArt=").append(artSeq);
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
