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
                    "mAmbientTempC:ambient,mMainBlowerLevel:datcFan,mDrMode:datcMode,mAuto:datcAuto,mAcOnOff:datcAc,mIntake:datcIntake,mDrTempC:datcDrT,mPsTempC:datcPsT,mSyncDisp:datcSync,mDual:datcDual", ""},
                    // 1.2.5: SYNC 칸 이름은 mSyncDisp 입니다 (순정 DatcStatus 에 mSync 는 없음, 순정 공조 앱은 getSyncDisp 를 씀).
                    // 1.2.3: 동승석 설정 온도(mPsTempC)와 SYNC(mSync, 순정 공조 앱이 쓰는 칸) 추가.
            // 드라이브 모드가 바뀔 때 오는 알림 (int 하나). 계기판 조사 0.1.1 에서 주차 중 -1 이 한 번 왔습니다.
            // 1.0.3: 같은 BCM 알림에서 좌석 열선 알림도 받습니다 (원래 값, 뜻은 실차 확인 전). int 알림은 쉼표로 여러 개.
            {"com.hkmc.micom.bcm", "registerBCMListener",
                    "onDriveModeChanged,onDrvSeatHeaterStatusChanged,onAstSeatHeaterStatusChanged,onRLSeatHeaterStatusChanged,onRRSeatHeaterStatusChanged,onLampStatusChanged,onRemoteTeleHeatingStatusChanged",
                    "int:dmBcm,seatEvDr,seatEvAs,seatEvRl,seatEvRr,lampSt,steerHeat", ""},
                    // 1.5.1: onRemoteTeleHeatingStatusChanged(핸들 열선, 뒷유리 열선) → steerHeat "핸들,뒷유리". micom(V039)이 실제로 올려 주는 값입니다.
                    // 1.4.6: onLampStatusChanged(미등, 전조등, 안개등, 비상등) 원래 값 4개 → lampSt (순정 BCMManager 순서).
            // 1.2.5: 순정 음성 처리 앱이 쓰는 좌석 열선·통풍 알림 (com.hkmc.vr addListener, IVRListener).
            // BCM 조회(getDrvSeatHeatOption 등)는 알림이 오기 전에는 0 이라 옵션이 "없음"으로 보였습니다.
            {"com.hkmc.vr", "addListener",
                    "onDrvSeatHeatOption,onDrvSeatHeatState,onAstSeatHeatOption,onAstSeatHeatState",
                    "int:vrDrvOpt,vrDrvSeat,vrAstOpt,vrAstSeat", ""},
            // 1.2.5: 드라이브 모드가 바뀔 때 오는 순정 알림 (ISystemService registerNModeListener).
            {Main.SYSTEM, "registerNModeListener", "onIndividualDriveModeChanged", "mCurrentDrviceMode:dmEv", ""},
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
                        final String did = id;
                        final IBinder fb = b;
                        try { // 1.4.4: 순정 서비스가 죽으면 바로 알고 다시 붙습니다.
                            b.linkToDeath(new IBinder.DeathRecipient() {
                                public void binderDied() {
                                    if (registered.get(did) == fb) registered.remove(did);
                                    Main.rebindLive = true;
                                    Main.kick();
                                }
                            }, 0);
                        } catch (Throwable ignored) {
                        }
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
        /** int 알림: 트랜잭션 번호 → {알림 함수, 출력 키} */
        final Map<Integer, String[]> ints = new HashMap<Integer, String[]>();

        Rec(Class<?> iface, Class<?> stub, String[] w) {
            this.iface = iface;
            this.w = w;
            this.descriptor = iface.getName();
            attachInterface(null, descriptor); // 4.4: 없으면 Stub.asInterface 에서 NPE
            if (w[3].startsWith("int:")) {
                String[] names = w[2].split(","), keys = w[3].substring(4).split(",");
                for (int i = 0; i < names.length && i < keys.length; i++) {
                    try {
                        Field f = stub.getDeclaredField("TRANSACTION_" + names[i]);
                        f.setAccessible(true);
                        ints.put(f.getInt(null), new String[]{names[i], keys[i]});
                    } catch (Throwable ignored) {
                    }
                }
            } else {
                try {
                    Field f = stub.getDeclaredField("TRANSACTION_" + w[2]);
                    f.setAccessible(true);
                    code = f.getInt(null);
                } catch (Throwable ignored) {
                }
            }
        }

        @Override
        protected boolean onTransact(int c, Parcel data, Parcel reply, int flags) {
            if (c == INTERFACE_TRANSACTION) {
                if (reply != null) reply.writeString(descriptor);
                return true;
            }
            try {
                String[] ik = ints.get(c);
                if (ik != null) {
                    data.enforceInterface(descriptor);
                    Method m = null;
                    for (Method x : iface.getMethods()) if (x.getName().equals(ik[0])) m = x;
                    Class<?>[] pt = m == null ? null : m.getParameterTypes();
                    if (pt != null && pt.length == 1 && pt[0] == int.class) {
                        values.put(ik[1], String.valueOf(data.readInt()));
                        times.put(ik[1], System.currentTimeMillis());
                    } else if (pt != null && pt.length > 1 && allInts(pt)) {
                        StringBuilder v = new StringBuilder();
                        for (int i = 0; i < pt.length; i++) {
                            if (i > 0) v.append(',');
                            v.append(data.readInt());
                        }
                        values.put(ik[1], v.toString());
                        times.put(ik[1], System.currentTimeMillis());
                    }
                } else if (c == code) {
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
            // 1.0.3: 공조 알림에 시트·핸들 열선·통풍 칸이 있으면 원래 값을 같이 남깁니다 (dz + 필드 이름).
            if ("com.hkmc.micom.datc".equals(w[0])) {
                for (Class<?> k = o.getClass(); k != null && k != Object.class; k = k.getSuperclass()) {
                    for (Field f : k.getDeclaredFields()) {
                        if (!f.getName().matches("(?i).*(seat|heat|vent|cool|warm|strg|whl|hpt|ps|dual|driveronly|sync).*")) continue;
                        if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                        try {
                            f.setAccessible(true);
                            Object v = f.get(o);
                            if (v == null || v.getClass().isArray()) continue;
                            values.put("dz" + f.getName(), String.valueOf(v));
                            times.put("dz" + f.getName(), now);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
            for (String pair : w[3].split(",")) {
                String[] fk = pair.split(":");
                if (!celsius && fk[0].toLowerCase().contains("temp")) continue;
                Object v = field(o, fk[0]);
                if (v == null) continue;
                values.put(fk[1], String.valueOf(v));
                times.put(fk[1], now);
                if ("dmEv".equals(fk[1])) Main.kick(); // 1.3.7: show a drive-mode change right away
            }
        }
    }

    static boolean allInts(Class<?>[] pt) {
        for (Class<?> c : pt) if (c != int.class) return false;
        return true;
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
        String sa = ClimateControl.seatAutoState(); // 1.5.1: 시트·핸들 자동 (1 끔, 2 켬). 그 밖은 차가 알려 주지 않은 것이라 뺍니다
        if ("1".equals(sa) || "2".equals(sa)) sb.append(";seatAuto=").append(sa);
        for (Map.Entry<String, String> e : values.entrySet()) {
            Long t = times.get(e.getKey());
            if (!"ambient".equals(e.getKey()) && !"dmBcm".equals(e.getKey()) && !e.getKey().startsWith("mil") && !e.getKey().startsWith("datc") && !e.getKey().startsWith("dz") && !e.getKey().startsWith("seatEv") && !e.getKey().startsWith("vr") && !"dmEv".equals(e.getKey()) && !"lampSt".equals(e.getKey()) && !"steerHeat".equals(e.getKey())
                    && (t == null || now - t > 20000L)) continue;
            sb.append(';').append(e.getKey()).append('=').append(e.getValue().replace(';', ',').replace('=', ':'));
        }
    }
}
