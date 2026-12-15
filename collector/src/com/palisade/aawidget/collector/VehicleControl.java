package com.palisade.aawidget.collector;

import android.os.IBinder;

import java.io.OutputStream;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;

/**
 * 1.2.8 personal build only: sends one stock on/off command when the owner presses a button in settings.
 * Nothing is sent automatically. Only the commands in {@link #CMDS} exist; anything else is refused.
 * Refused unless the all-signals personal gate is on. The tailgate is refused unless the car is in P and stopped.
 */
final class VehicleControl {
    private VehicleControl() {
    }

    static final int PORT = 47829;

    /** {name, service, method, arg type (Z = boolean, I = int)} */
    static final String[][] CMDS = {
            {"ac", "com.hkmc.micom.tmu", "requestAirConOnOff", "Z"},
            {"fatc", "com.hkmc.micom.tmu", "requestFATCOnOff", "Z"},
            {"htr", "com.hkmc.micom.tmu", "requestHTROnOff", "Z"},
            {"htrstr", "com.hkmc.micom.tmu", "requestHTRStrOnOff", "Z"},
            {"defrost", "tm_hscan_service", "requestFrontDefrosterOnOff", "Z"},
            {"trunk", "com.hkmc.vr", "set_TrunkTlgt_Cmd_AVN", "I"},
    };

    static void serve() {
        try {
            ServerSocket ss = new ServerSocket(PORT, 2, InetAddress.getByName("127.0.0.1"));
            while (true) {
                Socket s = ss.accept();
                try {
                    s.setSoTimeout(2000);
                    byte[] buf = new byte[64];
                    int n = s.getInputStream().read(buf);
                    String line = n <= 0 ? "" : new String(buf, 0, n, "UTF-8").trim();
                    String r = handle(line);
                    OutputStream out = s.getOutputStream();
                    out.write(r.getBytes("UTF-8"));
                    out.flush();
                } catch (Throwable ignored) {
                } finally {
                    try {
                        s.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable t) {
            System.err.println("aawidget: control server failed: " + t);
        }
    }

    /** "ac 1" / "trunk 0" … */
    static String handle(String line) {
        if (!AllSignals.gate()) return "개인빌드 설정(allsignals=yes)이 없어 보내지 않았습니다.";
        String[] p = line.split("\\s+");
        if (p.length != 2 || !(p[1].equals("0") || p[1].equals("1"))) return "알 수 없는 명령: " + line;
        String[] c = null;
        for (String[] x : CMDS) if (x[0].equals(p[0])) c = x;
        if (c == null) return "알 수 없는 명령: " + p[0];
        boolean on = p[1].equals("1");
        if ("trunk".equals(c[0])) {
            boolean park = "1".equals(Main.value("pgsP")) || "1".equals(Main.value("park"));
            double spd = 99;
            try {
                spd = Double.parseDouble(Main.value("speed"));
            } catch (Throwable ignored) {
            }
            if (!park) return "트렁크: P단이 아니라 보내지 않았습니다.";
            if (spd >= 1) return "트렁크: 차가 움직이고 있어 보내지 않았습니다.";
        }
        try {
            IBinder b = Main.getService(c[1]);
            if (b == null) return c[2] + ": 서비스 없음";
            String desc = b.getInterfaceDescriptor();
            Class<?> stub = Main.findClass(desc + "$Stub");
            Class<?> iface = Main.findClass(desc);
            Object proxy = stub.getMethod("asInterface", IBinder.class).invoke(null, b);
            if ("Z".equals(c[3])) {
                Method m = iface.getMethod(c[2], boolean.class);
                m.invoke(proxy, on);
            } else {
                Method m = iface.getMethod(c[2], int.class);
                m.invoke(proxy, on ? 1 : 0);
            }
            System.err.println("aawidget: control " + c[2] + "(" + (on ? 1 : 0) + ")");
            return "보냄: " + c[2] + "(" + ("Z".equals(c[3]) ? String.valueOf(on) : on ? "1" : "0") + ")";
        } catch (NoSuchMethodException e) {
            return c[2] + ": 이 헤드유닛에 없는 함수";
        } catch (Throwable t) {
            Throwable x = t.getCause() != null ? t.getCause() : t;
            return c[2] + ": 실패 " + x.getClass().getSimpleName();
        }
    }
}
