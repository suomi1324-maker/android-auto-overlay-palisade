package com.palisade.aawidget.collector;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Parcelable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 조회 메서드로는 안 나오고 순정 서비스 알림으로만 오는 값을 계속 받아 둡니다 (읽기 전용).
 * 실차 확인 2026-12-03 (계기판 조사 0.1.1):
 *  - tm_hscan_service addAdvancedACNListener → HSAdvancedACN.engineTemperature_value (냉각수 °C, 5초마다)
 *  - com.hkmc.micom.datc registerDATCListener → DatcStatus.mAmbientTempC (실제 외기온)
 * 알림 함수는 모두 돌려주는 값이 없는(void) 것만 등록합니다.
 */
final class Live {

    static final String CLIENT = "palisade.aawidget";
    static final IBinder TOKEN = new Binder();

    /** 출력 키 → {값, 받은 시각} */
    static final Map<String, String> values = new ConcurrentHashMap<String, String>();
    static final Map<String, Long> times = new ConcurrentHashMap<String, Long>();

    /** {서비스, 등록 메서드, 알림 함수, "필드:출력키,...", 단위 필드(0 이면 °C) 또는 ""} */
    static final String[][] WATCH = {
            {Main.HSCAN, "addAdvancedACNListener", "onChangedAdvancedAcn", "engineTemperature_value:coolant,rpm:rpm", "engineTemperature_unit"},
            {"com.hkmc.micom.datc", "registerDATCListener", "onDatcStatus",
                    // 1.0.3: 공조 상태도 (풍량·바람 방향·AUTO·A/C·내외기·운전석 설정 온도). 바뀔 때만 옵니다.
                    "mAmbientTempC:ambient,mMainBlowerLevel:datcFan,mDrMode:datcMode,mAuto:datcAuto,mAcOnOff:datcAc,mIntake:datcIntake,mDrTempC:datcDrT", ""},
            // 드라이브 모드가 바뀔 때 오는 알림 (int 하나). 계기판 조사 0.1.1 에서 주차 중 -1 이 한 번 왔습니다.
            {"com.hkmc.micom.bcm", "registerBCMListener", "onDriveModeChanged", "int:dmBcm", ""},
            // 경고등 상태 (1.0.2, 디지털 계기판용): 1 = 꺼짐, 2 = 켜짐 (HSMILContant.MILStatus). 바뀔 때만 옵니다.
            {Main.HSCAN, "addMILStatusListener", "onNotiMILStatus",
                    "mABSStatus:milAbs,mACUStatus:milAirbag,mECSStatus:milEcs,mEMSStatus:milEngine,mEPBStatus:milEpb,"
                            + "mLKASStatus:milLkas,mMDPSStatus:milMdps,mSCCStatus:milScc,mTCUStatus:milTcu,mTPMSStatus:milTpms", ""},
    };

    static final Map<String, IBinder> registered = new HashMap<String, IBinder>();

    /** 아직 등록 안 됐거나 서비스가 다시 시작됐으면 등록합니다. bind() 때마다 부릅니다. */
    static void ensure() {
        for (String[] w : WATCH) {
            String id = w[0] + "/" + w[1];
            IBinder old = registered.get(id);
            if (old != null && old.isBinderAlive()) continue;
            registered.remove(id);
            try {
                IBinder b = Main.getService(w[0]);
                if (b == null) continue;
                String desc = b.getInterfaceDescriptor();
                Class<?> stub = desc == null ? null : Main.findClass(desc + "$Stub");
                Class<?> iface = desc == null ? null : Main.findClass(desc);
                if (stub == null || iface == null) continue;
                Object proxy = stub.getMethod("asInterface", IBinder.class).invoke(null, b);
                for (Method m : iface.getMethods()) {
                    if (!m.getName().equals(w[1])) continue;
                    if (register(proxy, m, w)) {
                        registered.put(id, b);
                        break;
                    }
                }
            } catch (Throwable ignored) {
                // 다음 bind() 때 다시 해 봅니다.
            }
        }
    }

    static boolean register(Object proxy, Method m, String[] w) throws Exception {
        Class<?>[] pt = m.getParameterTypes();
        int cb = -1;
        for (int i = 0; i < pt.length; i++) {
            if (pt[i] == IBinder.class || pt[i] == String.class) continue;
            if (pt[i].isInterface() && cb < 0) {
                cb = i;
                continue;
            }
            return false;
        }
        if (cb < 0) return false;
        Class<?> cbIface = pt[cb];
        Class<?> cbStub = Main.findClass(cbIface.getName() + "$Stub");
        if (cbStub == null) return false;
        for (Method x : cbIface.getMethods()) {
            if (x.getDeclaringClass() == Object.class || x.getName().equals("asBinder")) continue;
            if (x.getReturnType() != void.class) return false;
        }
        Rec rec = new Rec(cbIface, cbStub, w);
        Object cbObj = cbStub.getMethod("asInterface", IBinder.class).invoke(null, rec);
        Object[] a = new Object[pt.length];
        for (int i = 0; i < pt.length; i++) {
            if (i == cb) a[i] = cbObj;
            else if (pt[i] == IBinder.class) a[i] = TOKEN;
            else a[i] = CLIENT;
        }
        Object r = m.invoke(proxy, a);
        boolean ok = !Boolean.FALSE.equals(r);
        if (ok) {
            Method un = findUnregister(m.getDeclaringClass(), m.getName(), cbIface);
            if (un != null) undo.put(w[0] + "/" + w[1], new Object[]{proxy, un, cbObj});
        }
        return ok;
    }

    /** {proxy, 해제 메서드, 콜백} : 시동이 꺼지면 park() 가 알림 등록을 풉니다. */
    static final Map<String, Object[]> undo = new HashMap<String, Object[]>();

    static Method findUnregister(Class<?> iface, String reg, Class<?> cbIface) {
        String want = reg.replaceFirst("(?i)^register", "unregister").replaceFirst("(?i)^add", "remove");
        Method best = null;
        for (Method m : iface.getMethods()) {
            if (!m.getName().matches("(?i)^(unregister|remove).*")) continue;
            boolean hasCb = false, simple = true;
            for (Class<?> t : m.getParameterTypes()) {
                if (t == cbIface) hasCb = true;
                else if (t != IBinder.class && t != String.class) simple = false;
            }
            if (!hasCb || !simple) continue;
            if (m.getName().equalsIgnoreCase(want)) return m;
            if (best == null) best = m;
        }
        return best;
    }

    /** 시동 꺼짐: 등록한 알림을 모두 풉니다 (해제 메서드가 없는 것은 그대로 둠). 시동이 켜지면 ensure() 가 다시 등록합니다. */
    static void park() {
        for (Object[] u : undo.values()) {
            try {
                Method m = (Method) u[1];
                Class<?>[] pt = m.getParameterTypes();
                Object[] a = new Object[pt.length];
                for (int i = 0; i < pt.length; i++) {
                    if (pt[i] == IBinder.class) a[i] = TOKEN;
                    else if (pt[i] == String.class) a[i] = CLIENT;
                    else a[i] = u[2];
                }
                m.invoke(u[0], a);
            } catch (Throwable ignored) {
            }
        }
        undo.clear();
        registered.clear();
    }

    static final class Rec extends Binder {
        final String descriptor;
        final Class<?> iface;
        final String[] w;
        int code = -1;

        Rec(Class<?> iface, Class<?> stub, String[] w) {
            this.iface = iface;
            this.w = w;
            this.descriptor = iface.getName();
            attachInterface(null, descriptor); // 4.4: 없으면 Stub.asInterface 에서 NPE
            try {
                Field f = stub.getDeclaredField("TRANSACTION_" + w[2]);
                f.setAccessible(true);
                code = f.getInt(null);
            } catch (Throwable ignored) {
            }
        }

        @Override
        protected boolean onTransact(int c, Parcel data, Parcel reply, int flags) {
            if (c == INTERFACE_TRANSACTION) {
                if (reply != null) reply.writeString(descriptor);
                return true;
            }
            try {
                if (c == code) {
                    data.enforceInterface(descriptor);
                    Method m = null;
                    for (Method x : iface.getMethods()) if (x.getName().equals(w[2])) m = x;
                    Class<?>[] pt = m == null ? null : m.getParameterTypes();
                    if (pt != null && pt.length == 1 && pt[0] == int.class && w[3].startsWith("int:")) {
                        String key = w[3].substring(4);
                        values.put(key, String.valueOf(data.readInt()));
                        times.put(key, System.currentTimeMillis());
                    } else if (pt != null && pt.length == 1 && Parcelable.class.isAssignableFrom(pt[0]) && data.readInt() != 0) {
                        Object creator = pt[0].getField("CREATOR").get(null);
                        Object o = creator.getClass().getMethod("createFromParcel", Parcel.class).invoke(creator, data);
                        take(o);
                    }
                }
            } catch (Throwable ignored) {
            }
            if (reply != null) reply.writeNoException();
            return true;
        }

        void take(Object o) throws Exception {
            boolean celsius = true;
            if (w[4].length() > 0) {
                Object unit = field(o, w[4]);
                celsius = unit == null || "0".equals(String.valueOf(unit)); // °F 면 온도는 버립니다
            }
            long now = System.currentTimeMillis();
            for (String pair : w[3].split(",")) {
                String[] fk = pair.split(":");
                if (!celsius && fk[0].toLowerCase().contains("temp")) continue;
                Object v = field(o, fk[0]);
                if (v == null) continue;
                values.put(fk[1], String.valueOf(v));
                times.put(fk[1], now);
            }
        }
    }

    static Object field(Object o, String name) throws Exception {
        for (Class<?> c = o.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(o);
            } catch (NoSuchFieldException ignored) {
            }
        }
        return null;
    }

    /** 수집기 한 줄에 붙일 값. 냉각수·회전수는 20초 넘게 안 오면(시동 꺼짐 등) 뺍니다. 외기온은 바뀔 때만 와서 그대로 둡니다. */
    static void append(StringBuilder sb, long now) {
        for (Map.Entry<String, String> e : values.entrySet()) {
            Long t = times.get(e.getKey());
            if (!"ambient".equals(e.getKey()) && !"dmBcm".equals(e.getKey()) && !e.getKey().startsWith("mil") && !e.getKey().startsWith("datc")
                    && (t == null || now - t > 20000L)) continue;
            sb.append(';').append(e.getKey()).append('=').append(e.getValue().replace(';', ',').replace('=', ':'));
        }
    }
}
