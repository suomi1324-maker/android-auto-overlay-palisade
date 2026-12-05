package com.palisade.obd;

import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Context 없이(app_process, root) 방송을 받습니다.
 * ActivityManager 에 caller=null 로 IIntentReceiver 를 등록하면 Android 4.4 는 이 Binder 로 직접 performReceive 를 보냅니다.
 * 순서 있는 방송(페어링 요청)은 받은 뒤 finishReceiver 로 바로 넘겨 순정 화면이 기다리지 않게 합니다.
 */
final class Broadcasts {
    interface Handler { void onReceive(Intent intent); }

    private final Object am;
    private final Object receiver;

    private Broadcasts(Object am, Object receiver) { this.am = am; this.receiver = receiver; }

    static Broadcasts register(IntentFilter filter, final Handler h) throws Exception {
        final Object am = Class.forName("android.app.ActivityManagerNative").getMethod("getDefault").invoke(null);
        final Class<?> iir = Class.forName("android.content.IIntentReceiver");
        final Binder binder = new Binder() {
            @Override
            protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
                if (code != IBinder.FIRST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags);
                data.enforceInterface("android.content.IIntentReceiver");
                Intent it = data.readInt() != 0 ? Intent.CREATOR.createFromParcel(data) : null;
                int rc = data.readInt();
                String rd = data.readString();
                Bundle ex = data.readInt() != 0 ? Bundle.CREATOR.createFromParcel(data) : null;
                boolean ordered = data.readInt() != 0;
                try {
                    if (it != null) {
                        it.setExtrasClassLoader(BluetoothDevice.class.getClassLoader());
                        h.onReceive(it);
                    }
                } catch (Throwable t) {
                    // 받는 쪽 오류가 방송을 막지 않게 합니다.
                }
                if (ordered) finish(am, this, rc, rd, ex);
                return true;
            }
        };
        Object proxy = Proxy.newProxyInstance(iir.getClassLoader(), new Class<?>[] { iir }, new InvocationHandler() {
            @Override
            public Object invoke(Object p, Method m, Object[] a) {
                String n = m.getName();
                if (n.equals("asBinder")) return binder;
                if (n.equals("hashCode")) return binder.hashCode();
                if (n.equals("equals")) return a != null && a.length == 1 && a[0] == p;
                if (n.equals("toString")) return "palisade.obd receiver";
                return null;
            }
        });
        Method reg = null;
        for (Method m : iam().getMethods()) {
            if (m.getName().equals("registerReceiver") && m.getParameterTypes().length == 6) { reg = m; break; }
        }
        if (reg == null) throw new NoSuchMethodException("registerReceiver(6)");
        reg.invoke(am, null, null, proxy, filter, null, 0);
        return new Broadcasts(am, proxy);
    }

    private static Class<?> iam() throws ClassNotFoundException {
        return Class.forName("android.app.IActivityManager");
    }

    private static void finish(Object am, IBinder who, int rc, String rd, Bundle ex) {
        try {
            for (Method m : iam().getMethods()) {
                if (!m.getName().equals("finishReceiver")) continue;
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 5) { m.invoke(am, who, rc, rd, ex, false); return; }
                if (p.length == 6) { m.invoke(am, who, rc, rd, ex, false, 0); return; }
            }
        } catch (Throwable t) {
            // 넘기지 못하면 ActivityManager 가 시간 초과 뒤 다음으로 넘깁니다.
        }
    }

    void unregister() {
        try {
            for (Method m : iam().getMethods()) {
                if (m.getName().equals("unregisterReceiver") && m.getParameterTypes().length == 1) { m.invoke(am, receiver); return; }
            }
        } catch (Throwable t) {
            // 프로세스가 끝나면 어차피 풀립니다.
        }
    }
}
