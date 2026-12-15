package com.palisade.aawidget.collector;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 순정 차량 서비스가 콜백으로만 알려 주는 값(조회 메서드로는 안 나오는 값)을 찾기 위한 기록기.
 *
 * 각 서비스에서 register...Callback / add...Listener 처럼 "알림 받기"를 등록하는 메서드(인자 하나)를 찾아
 * 기록용 Binder 를 등록하고, 정해진 시간 동안 들어오는 알림의 메서드 이름과 값을 적은 뒤 등록을 풉니다.
 * set... 처럼 하나뿐인 자리를 바꿀 수 있는 메서드는 순정 기능을 망가뜨릴 수 있어 쓰지 않습니다.
 * 위치·차대번호처럼 보이는 알림은 적지 않습니다.
 */
public final class EventRecorder {

    static final String PRIVATE = "(?i).*(gps|location|latitude|longitude|vin|imei|iccid|imsi|msisdn|serial|phone|contact).*";

    /*
     * 1.2.2: 시스템 상태를 쥔 서비스(power/mode/system/tmu/usm/time/misc/vehicleoption)와
     * 이름으로 찾아내던 나머지 서비스는 뺐습니다. 그 서비스들에 알림을 등록하면 헤드유닛이 리셋됐습니다.
     * 계기판·차량 값이 나오는 서비스만 남깁니다.
     */
    static final String[] KNOWN = {
            "tm_hscan_service", "com.hkmc.micom.bcm", "com.hkmc.micom.datc",
            "com.hkmc.micom.cluster", "com.hkmc.micom.micomdata", "com.hkmc.micom.pgs",
            "com.hkmc.micom.hscanmicomservice", "com.hkmc.telematics.sports",
            "com.hkmc.vr", "com.hkmc.micom.system", // 1.2.5: 좌석 열선·통풍 알림, 드라이브 모드 알림
    };

    /** 1.2.7 개인빌드 전체 신호: 이 서비스들만 등록하고, 시간순 기록은 남기지 않습니다 (마지막 값만). */
    String[] only;
    boolean quiet;

    /** 서비스 하나를 등록하기 직전마다 USB 에 남기는 진행 기록. 리셋되면 마지막 줄이 원인입니다. */
    File progress;

    void progress(String line) {
        if (progress == null) return;
        try {
            FileOutputStream o = new FileOutputStream(progress, true);
            o.write((line + "\n").getBytes("UTF-8"));
            o.getFD().sync();
            o.close();
        } catch (Throwable ignored) {
        }
    }

    static final class Ev {
        int count;
        String last;
        long firstMs, lastMs;
    }

    final long start = System.currentTimeMillis();
    final Map<String, Ev> events = new LinkedHashMap<String, Ev>();
    final StringBuilder timeline = new StringBuilder();
    int timelineLines;
    final StringBuilder setup = new StringBuilder();

    final class Rec extends Binder {
        final String service, descriptor;
        final Class<?> iface;
        final Map<Integer, String> names = new HashMap<Integer, String>();

        Rec(String service, Class<?> iface, Class<?> stub) {
            this.service = service;
            this.iface = iface;
            this.descriptor = iface.getName();
            // 4.4 의 Binder.queryLocalInterface 는 설명자가 null 이면 NPE 를 냅니다 (Stub.asInterface 실패).
            attachInterface(null, descriptor);
            for (Field f : stub.getDeclaredFields()) {
                if (!f.getName().startsWith("TRANSACTION_") || f.getType() != int.class) continue;
                try {
                    f.setAccessible(true);
                    names.put(f.getInt(null), f.getName().substring("TRANSACTION_".length()));
                } catch (Throwable ignored) {
                }
            }
        }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) {
            if (code == INTERFACE_TRANSACTION) {
                if (reply != null) reply.writeString(descriptor);
                return true;
            }
            String name = names.get(code);
            if (name == null) name = "code" + code;
            Method m = null;
            for (Method x : iface.getMethods()) if (x.getName().equals(name)) m = x;
            String args;
            try {
                data.enforceInterface(descriptor);
                args = decode(name, data);
            } catch (Throwable t) {
                args = "(풀지 못함: " + t.getClass().getSimpleName() + ")";
            }
            try {
                record(service, iface.getSimpleName() + "." + name, args);
            } catch (Throwable ignored) {
            }
            if (reply != null) {
                reply.writeNoException();
                // 돌려줄 값이 있는 알림이면 기본값을 채워 줍니다. 비워 두면 순정 서비스가 엉뚱한 값을 읽고 죽을 수 있습니다.
                if (m != null) writeDefault(m.getReturnType(), reply);
            }
            return true;
        }

        String decode(String method, Parcel p) throws Exception {
            Method m = null;
            for (Method x : iface.getMethods()) if (x.getName().equals(method)) m = x;
            if (m == null) return hex(p);
            StringBuilder sb = new StringBuilder();
            for (Class<?> t : m.getParameterTypes()) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(read(t, p));
            }
            return sb.toString();
        }
    }

    static void writeDefault(Class<?> t, Parcel r) {
        if (t == void.class) return;
        if (t == long.class) r.writeLong(0);
        else if (t == float.class) r.writeFloat(0);
        else if (t == double.class) r.writeDouble(0);
        else if (t == String.class) r.writeString(null);
        else if (t.isArray()) r.writeInt(-1);
        else r.writeInt(0); // int/boolean/byte/char/short, Parcelable·List 은 "null"
    }

    static String read(Class<?> t, Parcel p) throws Exception {
        if (t == int.class) return String.valueOf(p.readInt());
        if (t == long.class) return String.valueOf(p.readLong());
        if (t == float.class) return String.valueOf(p.readFloat());
        if (t == double.class) return String.valueOf(p.readDouble());
        if (t == boolean.class) return String.valueOf(p.readInt() != 0);
        if (t == byte.class) return String.valueOf(p.readByte());
        if (t == char.class) return String.valueOf((char) p.readInt());
        if (t == String.class) return "\"" + p.readString() + "\"";
        if (t == int[].class) return java.util.Arrays.toString(p.createIntArray());
        if (t == byte[].class) return java.util.Arrays.toString(p.createByteArray());
        if (t == float[].class) return java.util.Arrays.toString(p.createFloatArray());
        if (t == long[].class) return java.util.Arrays.toString(p.createLongArray());
        if (t == double[].class) return java.util.Arrays.toString(p.createDoubleArray());
        if (t == boolean[].class) return java.util.Arrays.toString(p.createBooleanArray());
        if (t == String[].class) return java.util.Arrays.toString(p.createStringArray());
        if (t == List.class) return String.valueOf(p.readArrayList(EventRecorder.class.getClassLoader()));
        if (android.os.Parcelable.class.isAssignableFrom(t)) {
            if (p.readInt() == 0) return "null";
            Field cf = t.getField("CREATOR");
            Object creator = cf.get(null);
            Object o = creator.getClass().getMethod("createFromParcel", Parcel.class).invoke(creator, p);
            return fields(o);
        }
        return "(" + t.getSimpleName() + "?) " + hex(p);
    }

    static String fields(Object o) {
        if (o == null) return "null";
        StringBuilder sb = new StringBuilder(o.getClass().getSimpleName()).append('{');
        boolean first = true;
        for (Class<?> c = o.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                if (f.getName().matches(PRIVATE)) continue;
                try {
                    f.setAccessible(true);
                    Object v = f.get(o);
                    String s = v != null && v.getClass().isArray() ? arr(v) : String.valueOf(v);
                    if (!first) sb.append(", ");
                    sb.append(f.getName()).append('=').append(s);
                    first = false;
                } catch (Throwable ignored) {
                }
            }
        }
        return sb.append('}').toString();
    }

    static String arr(Object a) {
        int n = java.lang.reflect.Array.getLength(a);
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < n && i < 64; i++) {
            if (i > 0) sb.append(',');
            sb.append(java.lang.reflect.Array.get(a, i));
        }
        return sb.append(n > 64 ? ",…]" : "]").toString();
    }

    static String hex(Parcel p) {
        int pos = p.dataPosition(), n = Math.min(p.dataAvail(), 256);
        byte[] all = p.marshall();
        StringBuilder sb = new StringBuilder("hex:");
        for (int i = pos; i < pos + n && i < all.length; i++) sb.append(String.format(Locale.US, "%02x", all[i]));
        return sb.toString();
    }

    /** 서비스 메서드별 마지막 값 (AllSignals 용). */
    synchronized Map<String, String> lastValues() {
        Map<String, String> m = new LinkedHashMap<String, String>();
        for (Map.Entry<String, Ev> e : events.entrySet()) m.put(e.getKey(), e.getValue().last);
        return m;
    }

    synchronized void record(String service, String method, String args) {
        if (method.matches(PRIVATE) || args.matches(PRIVATE)) return;
        long now = System.currentTimeMillis() - start;
        String key = service + " " + method;
        Ev e = events.get(key);
        if (e == null) {
            e = new Ev();
            e.firstMs = now;
            events.put(key, e);
        }
        e.count++;
        e.lastMs = now;
        if (!quiet && !args.equals(e.last) && timelineLines < 4000) {
            timeline.append(String.format(Locale.US, "%7.1fs  %s  %s\n", now / 1000.0, key,
                    args.length() > 600 ? args.substring(0, 600) + "…" : args));
            timelineLines++;
        }
        e.last = args;
    }

    // ------------------------------------------------------------ 등록·해제

    static final class Reg {
        Object target;
        Method unregister;
        Object cb;
        boolean withToken;
    }

    static final IBinder TOKEN = new android.os.Binder();

    final List<Reg> regs = new ArrayList<Reg>();

    List<String> serviceNames() {
        List<String> names = new ArrayList<String>();
        for (String s : only != null ? only : KNOWN) names.add(s);
        return names;
    }

    void registerAll() {
        for (String name : serviceNames()) {
            try {
                IBinder b = Main.getService(name);
                if (b == null) continue;
                String desc = b.getInterfaceDescriptor();
                Class<?> stub = desc == null ? null : Main.findClass(desc + "$Stub");
                Class<?> iface = desc == null ? null : Main.findClass(desc);
                if (stub == null || iface == null) {
                    setup.append(name).append(": 인터페이스 클래스 없음 (").append(desc).append(")\n");
                    continue;
                }
                Object proxy = stub.getMethod("asInterface", IBinder.class).invoke(null, b);
                int n = 0;
                for (Method m : iface.getMethods()) {
                    String mn = m.getName();
                    if (!mn.matches("(?i)^(register|add).*(callback|listener|observer|cb).*")) continue;
                    // 1.2.5: BCM·공조처럼 (알림, IBinder 토큰) 두 인자로 등록하는 서비스도 받습니다.
                    // 전엔 인자 1개만 찾아 BCM 좌석 열선·통풍 알림을 못 받았습니다. 위젯(Live)도 같은 방식으로 등록합니다.
                    Class<?>[] ptypes = m.getParameterTypes();
                    boolean withToken = ptypes.length == 2 && ptypes[1] == IBinder.class;
                    if (ptypes.length != 1 && !withToken) continue;
                    Class<?> cbIface = ptypes[0];
                    if (!cbIface.isInterface()) continue;
                    Class<?> cbStub = Main.findClass(cbIface.getName() + "$Stub");
                    if (cbStub == null) continue;
                    progress("등록 시도: " + name + " " + mn + "(" + cbIface.getSimpleName() + ")");
                    Rec rec = new Rec(name, cbIface, cbStub);
                    Object cb = cbStub.getMethod("asInterface", IBinder.class).invoke(null, rec);
                    try {
                        if (withToken) m.invoke(proxy, cb, TOKEN);
                        else m.invoke(proxy, cb);
                        Reg r = new Reg();
                        r.target = proxy;
                        r.cb = cb;
                        r.withToken = withToken;
                        r.unregister = findUnregister(iface, mn, cbIface, withToken);
                        regs.add(r);
                        n++;
                        progress("  등록 됨");
                        setup.append(name).append(": ").append(mn).append('(').append(cbIface.getSimpleName()).append(") 등록")
                                .append(r.unregister == null ? " (해제 메서드 없음)" : "").append('\n');
                    } catch (Throwable t) {
                        setup.append(name).append(": ").append(mn).append(" 실패 ").append(t.getClass().getSimpleName()).append('\n');
                    }
                }
                if (n == 0) setup.append(name).append(": 알림 등록 메서드 없음\n");
            } catch (Throwable t) {
                setup.append(name).append(": 오류 ").append(t).append('\n');
            }
        }
    }

    static Method findUnregister(Class<?> iface, String reg, Class<?> cbIface, boolean withToken) {
        String want = reg.replaceFirst("(?i)^register", "unregister").replaceFirst("(?i)^add", "remove");
        int n = withToken ? 2 : 1;
        for (Method m : iface.getMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length == n && p[0] == cbIface && (n == 1 || p[1] == IBinder.class) && m.getName().equalsIgnoreCase(want)) return m;
        }
        for (Method m : iface.getMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length == n && p[0] == cbIface && (n == 1 || p[1] == IBinder.class)
                    && m.getName().matches("(?i)^(unregister|remove).*")) return m;
        }
        return null;
    }

    void unregisterAll() {
        for (Reg r : regs) {
            if (r.unregister == null) continue;
            try {
                if (r.withToken) r.unregister.invoke(r.target, r.cb, TOKEN);
                else r.unregister.invoke(r.target, r.cb);
            } catch (Throwable ignored) {
            }
        }
    }

    // ------------------------------------------------------------ 실행

    /** seconds 동안 기록하고 USB(없으면 STATE_DIR)에 저장한 뒤 경로를 돌려줍니다. */
    public static String run(int seconds) {
        EventRecorder r = new EventRecorder();
        String pstamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new java.util.Date());
        for (String d : new String[]{"/storage/usb0", "/storage/usb1", "/storage/usb2", "/mnt/usb0"}) {
            File dir = new File(d);
            if (!dir.isDirectory() || !dir.canWrite()) continue;
            File pd = new File(dir, "palisade-aawidget");
            pd.mkdirs();
            r.progress = new File(pd, "events-progress-" + pstamp + ".txt");
            break;
        }
        if (r.progress == null) r.progress = new File(Main.STATE_DIR, "events-progress-" + pstamp + ".txt");
        r.progress("이벤트 기록 " + Main.VERSION + " 시작 " + pstamp);
        r.registerAll();
        r.progress("등록 끝, 기록 중");
        try {
            Thread.sleep(seconds * 1000L);
        } catch (InterruptedException ignored) {
        }
        r.unregisterAll();
        r.progress("해제 끝");
        StringBuilder sb = new StringBuilder();
        String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new java.util.Date());
        sb.append("Palisade AA 상태 창 이벤트 기록 ").append(Main.VERSION).append(' ').append(stamp)
                .append(" (").append(seconds).append("초)\n");
        sb.append("위치·식별번호로 보이는 알림은 적지 않았습니다.\n\n==== 등록 ====\n").append(r.setup);
        sb.append("\n==== 알림 요약 (서비스 메서드: 횟수, 마지막 값) ====\n");
        synchronized (r) {
            for (Map.Entry<String, Ev> e : r.events.entrySet()) {
                sb.append(e.getKey()).append(": ").append(e.getValue().count).append("회, 마지막 ")
                        .append(e.getValue().last).append('\n');
            }
            sb.append("\n==== 값이 바뀐 순서 ====\n").append(r.timeline);
        }
        String text = sb.toString();
        for (String d : new String[]{"/storage/usb0", "/storage/usb1", "/storage/usb2", "/mnt/usb0"}) {
            File dir = new File(d);
            if (!dir.isDirectory() || !dir.canWrite()) continue;
            File out = new File(new File(dir, "palisade-aawidget"), "events-" + stamp + ".txt");
            if (Main.save(out, text)) return "저장됨: " + out.getPath() + " (알림 " + r.events.size() + "종류)";
        }
        File out = new File(Main.STATE_DIR, "events-" + stamp + ".txt");
        if (Main.save(out, text)) return "저장됨: " + out.getPath() + " (USB가 없어 헤드유닛 안에 저장)";
        return "저장 실패";
    }
}
