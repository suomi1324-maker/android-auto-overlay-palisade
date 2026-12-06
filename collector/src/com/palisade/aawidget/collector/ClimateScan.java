package com.palisade.aawidget.collector;

import android.os.IBinder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 열선·통풍 자동 켜기와 창문 명령 조사 (사용자 요청 2026-12-05, "분석 먼저, 그다음 수동 시험"): 읽기만 합니다.
 *  1. 순정 공조(DATC)·차체(BCM) 서비스의 함수 목록과 번호, 지금 공조 상태 값을 적습니다 (조회 함수만 부름).
 *  2. /system 의 앱·프레임워크 파일 중 열선·통풍 관련 함수 이름이 든 파일을 찾아 USB palisade-climate/ 로 복사합니다.
 *     odex 를 풀려면 프레임워크 파일이 필요해서 /system/framework 도 같이 복사합니다.
 * 차량 서비스의 set·request 함수는 부르지 않습니다.
 */
final class ClimateScan {

    static final String[] WORDS = {"setVRClimateStatus", "requestSeatHeaterVentInfo", "SeatHeat", "SeatVent",
            "SeatHeater", "HeatedSeat", "VentSeat", "setFrontClimateControl", "requestHeatingSeatProfileCmd",
            // 창문 (사용자 요청 2026-12-05): 이름만 찾습니다. 창문 명령은 부르지 않습니다.
            "requestWindowAndIMSCmd", "setDoor_RemoteWindow", "onWindowOpenStateChanged",
            // 에어컨·히터 (사용자 요청 2026-12-05): 이름만 찾습니다.
            "setRearClimateControl", "setVRClimateFloatVal", "requestTeleHeatingCmd", "getVRClimateStatus"};
    static final String[] SERVICES = {"com.hkmc.micom.datc", "com.hkmc.micom.bcm", "com.hkmc.micom.usm"};

    static String run() {
        String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new java.util.Date());
        File usb = null;
        for (String d : new String[]{"/storage/usb0", "/storage/usb1", "/storage/usb2", "/mnt/usb0"}) {
            File f = new File(d);
            if (f.isDirectory() && f.canWrite()) {
                usb = f;
                break;
            }
        }
        if (usb == null) return "USB 가 없습니다. USB 를 꽂고 다시 누르세요.";
        File out = new File(new File(usb, "palisade-climate"), stamp);
        out.mkdirs();
        StringBuilder rep = new StringBuilder();
        rep.append("Palisade 열선·통풍 조사 (읽기 전용) ").append(stamp).append('\n');
        for (String s : SERVICES) services(s, rep);
        List<File> hits = new ArrayList<File>();
        long bytes = 0;
        rep.append("\n== 함수 이름이 든 파일\n");
        for (String dir : new String[]{"/system/app", "/system/priv-app", "/system/framework", "/vendor/app"}) {
            File[] fs = new File(dir).listFiles();
            if (fs == null) continue;
            for (File f : fs) {
                if (!f.isFile()) continue;
                String n = f.getName();
                if (!(n.endsWith(".apk") || n.endsWith(".odex") || n.endsWith(".jar"))) continue;
                String w = scan(f);
                if (w == null) continue;
                rep.append(f.getPath()).append("  ").append(w).append('\n');
                hits.add(f);
            }
        }
        // 맞은 apk 의 짝 odex, 그리고 프레임워크 전부 (odex 풀이에 필요)
        List<File> copy = new ArrayList<File>(hits);
        for (File f : hits) {
            if (f.getName().endsWith(".apk")) {
                File o = new File(f.getParent(), f.getName().replace(".apk", ".odex"));
                if (o.isFile() && !copy.contains(o)) copy.add(o);
            }
        }
        File[] fw = new File("/system/framework").listFiles();
        if (fw != null) for (File f : fw) if (f.isFile() && !copy.contains(f)) copy.add(f);
        rep.append("\n== 복사한 파일\n");
        for (File f : copy) {
            String sub = f.getParent().replace('/', '_').replaceAll("^_", "");
            File dst = new File(new File(out, sub), f.getName());
            long n = copyFile(f, dst);
            bytes += Math.max(0, n);
            rep.append(f.getPath()).append(n < 0 ? "  실패" : "  " + n).append('\n');
        }
        rep.append(String.format(Locale.US, "\n합계 %d개, %.1f MB\n", copy.size(), bytes / 1048576.0));
        Main.save(new File(out, "report.txt"), rep.toString());
        return "저장됨: " + out.getPath() + "\n맞은 파일 " + hits.size() + "개, 복사 " + copy.size() + "개 ("
                + String.format(Locale.US, "%.1f MB", bytes / 1048576.0) + ")\n이 폴더를 통째로 Google Drive 에 올려 주세요.";
    }

    /** 서비스 인터페이스의 함수 목록·번호와, 인자 없는 get 함수의 지금 값 (조회만). */
    static void services(String name, StringBuilder rep) {
        rep.append("\n== ").append(name).append('\n');
        try {
            IBinder b = Main.getService(name);
            if (b == null) {
                rep.append("(서비스 없음)\n");
                return;
            }
            String desc = b.getInterfaceDescriptor();
            rep.append("인터페이스 ").append(desc).append('\n');
            Class<?> iface = Main.findClass(desc), stub = Main.findClass(desc + "$Stub");
            if (iface == null) return;
            if (stub != null) {
                for (Field f : stub.getDeclaredFields()) {
                    if (!f.getName().startsWith("TRANSACTION_") || !Modifier.isStatic(f.getModifiers())) continue;
                    f.setAccessible(true);
                    String m = f.getName().substring(12);
                    if (!interesting(m)) continue;
                    rep.append("  번호 ").append(f.getInt(null)).append("  ").append(m).append('\n');
                }
            }
            Object proxy = stub == null ? null : stub.getMethod("asInterface", IBinder.class).invoke(null, b);
            boolean all = name.endsWith(".datc") || name.endsWith(".bcm"); // 공조·BCM 서비스는 함수 전부
            for (Method m : iface.getMethods()) {
                if (!all && !interesting(m.getName())) continue;
                if (privateGetter(m.getName())) continue; // 전화번호·IMEI·USIM·디지털키 등은 읽지 않습니다
                StringBuilder sig = new StringBuilder(m.getReturnType().getSimpleName()).append(' ').append(m.getName()).append('(');
                Class<?>[] pt = m.getParameterTypes();
                for (int i = 0; i < pt.length; i++) sig.append(i > 0 ? ", " : "").append(pt[i].getName());
                sig.append(')');
                rep.append("  ").append(sig);
                // 조회 함수(get/is, 인자 없음)만 불러 지금 값을 적습니다.
                if (proxy != null && pt.length == 0 && m.getReturnType() != void.class
                        && (m.getName().startsWith("get") || m.getName().startsWith("is"))) {
                    try {
                        Object v = m.invoke(proxy);
                        rep.append(" = ").append(fields(v));
                    } catch (Throwable t) {
                        rep.append(" = (오류 ").append(t.getClass().getSimpleName()).append(')');
                    }
                }
                rep.append('\n');
            }
            // 공조 상태를 번호로 묻는 조회 함수: 0~63 번 값을 적어 번호 뜻을 찾습니다 (조회만).
            if (proxy != null) {
                for (String g : new String[]{"getClimateInfo", "getVRClimateStatus", "getRearClimateInfo"}) {
                    Method m = null;
                    try {
                        m = iface.getMethod(g, int.class);
                    } catch (Throwable ignored) {
                    }
                    if (m == null) continue;
                    rep.append("  ").append(g).append(" 0~63:");
                    for (int i = 0; i < 64; i++) {
                        try {
                            rep.append(' ').append(i).append('=').append(m.invoke(proxy, i));
                        } catch (Throwable t) {
                            rep.append(' ').append(i).append("=x");
                        }
                    }
                    rep.append('\n');
                }
            }
        } catch (Throwable t) {
            rep.append("(오류 ").append(t).append(")\n");
        }
    }

    /** 개인 정보가 나올 수 있는 조회 함수 (읽지도 적지도 않음) */
    static boolean privateGetter(String m) {
        String l = m.toLowerCase(Locale.US);
        return l.startsWith("getccu") || l.contains("imei") || l.contains("msisdn") || l.contains("usim") || l.contains("eid")
                || l.contains("digitalkey") || l.contains("modeminfo") || l.contains("evse") || l.contains("provisioning");
    }

    static boolean interesting(String m) {
        String l = m.toLowerCase(Locale.US);
        return l.contains("seat") || l.contains("heat") || l.contains("vent") || l.contains("climate")
                || l.contains("vr") || l.contains("datcstatus") || l.contains("steer")
                || l.contains("window") || l.contains("wdw") || l.contains("sunroof") || l.contains("ims");
    }

    /** 객체면 필드 이름=값 목록 */
    static String fields(Object v) {
        if (v == null) return "null";
        Class<?> c = v.getClass();
        if (c.isPrimitive() || v instanceof Number || v instanceof Boolean || v instanceof String) return String.valueOf(v);
        if (c.isArray()) {
            StringBuilder sb = new StringBuilder("[");
            int n = java.lang.reflect.Array.getLength(v);
            for (int i = 0; i < n && i < 64; i++) sb.append(i > 0 ? "," : "").append(java.lang.reflect.Array.get(v, i));
            return sb.append(']').toString();
        }
        StringBuilder sb = new StringBuilder(c.getName()).append('{');
        for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass()) {
            for (Field f : k.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                try {
                    f.setAccessible(true);
                    Object x = f.get(v);
                    sb.append(f.getName()).append('=');
                    if (x != null && x.getClass().isArray()) sb.append(fields(x));
                    else sb.append(x);
                    sb.append(", ");
                } catch (Throwable ignored) {
                }
            }
        }
        return sb.append('}').toString();
    }

    /** 파일(apk 면 그 안의 classes.dex) 안에 WORDS 중 하나가 있으면 찾은 단어들, 없으면 null */
    static String scan(File f) {
        try {
            byte[] data;
            if (f.getName().endsWith(".apk") || f.getName().endsWith(".jar")) {
                ZipFile z = new ZipFile(f);
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                try {
                    java.util.Enumeration<? extends ZipEntry> en = z.entries();
                    while (en.hasMoreElements()) {
                        ZipEntry e = en.nextElement();
                        if (!e.getName().endsWith(".dex")) continue;
                        InputStream in = z.getInputStream(e);
                        byte[] buf = new byte[65536];
                        int n;
                        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                        in.close();
                    }
                } finally {
                    z.close();
                }
                data = bo.toByteArray();
            } else {
                if (f.length() > 64L * 1024 * 1024) return null;
                data = new byte[(int) f.length()];
                FileInputStream in = new FileInputStream(f);
                int off = 0, n;
                while (off < data.length && (n = in.read(data, off, data.length - off)) > 0) off += n;
                in.close();
            }
            String s = new String(data, "ISO-8859-1");
            StringBuilder hit = new StringBuilder();
            for (String w : WORDS) if (s.contains(w)) hit.append(hit.length() > 0 ? "," : "").append(w);
            return hit.length() > 0 ? hit.toString() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    static long copyFile(File src, File dst) {
        try {
            dst.getParentFile().mkdirs();
            FileInputStream in = new FileInputStream(src);
            FileOutputStream o = new FileOutputStream(dst);
            byte[] buf = new byte[65536];
            long total = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                o.write(buf, 0, n);
                total += n;
            }
            in.close();
            o.close();
            return total;
        } catch (Throwable t) {
            return -1;
        }
    }
}
