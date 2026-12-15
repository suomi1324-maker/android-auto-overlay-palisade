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

    /**
     * 1.2.8: climate set temperature through the stock telematics path, ITMUService.requestFATCTempSet(code).
     * The stock TMUService only accepts codes 2..32 ("CELSIUS Temp"); code = (°C - 14) × 2, so 15.0 … 30.0 °C in 0.5 steps.
     */
    static String temp(String arg) {
        if (!AllSignals.gate()) return "개인빌드 설정(allsignals=yes)이 없어 보내지 않았습니다.";
        int code;
        try {
            code = Integer.parseInt(arg);
        } catch (Throwable t) {
            return "온도 값이 잘못됨: " + arg;
        }
        if (code < 2 || code > 32) return "온도 범위 밖 (15.0~30.0°C): " + arg;
        try {
            IBinder b = Main.getService("com.hkmc.micom.tmu");
            if (b == null) return "requestFATCTempSet: 서비스 없음";
            String desc = b.getInterfaceDescriptor();
            Object proxy = Main.findClass(desc + "$Stub").getMethod("asInterface", IBinder.class).invoke(null, b);
            Main.findClass(desc).getMethod("requestFATCTempSet", int.class).invoke(proxy, code);
            System.err.println("aawidget: control requestFATCTempSet(" + code + ")");
            return "보냄: requestFATCTempSet(" + code + ") = " + (14 + code / 2.0) + "°C";
        } catch (NoSuchMethodException e) {
            return "requestFATCTempSet: 이 헤드유닛에 없는 함수";
        } catch (Throwable t) {
            Throwable x = t.getCause() != null ? t.getCause() : t;
            return "requestFATCTempSet: 실패 " + x.getClass().getSimpleName();
        }
    }

    /**
     * 1.2.8: front seat heat/vent through the stock voice path, IVRService.set_FLSeatHeatVRcmd_Cmd_AVN / set_FRSeatHeatVRcmd_Cmd_AVN
     * (CAN signal HU_FLSeatHeatVRcmd / HU_FRSeatHeatVRcmd). Values follow the seat state the car reports:
     * 2 = off (the stock voice app's fallback), 3..5 = vent 1..3, 6..8 = heat 1..3 (the voice app's test signal is 6).
     */
    static String seat(boolean drv, String arg) {
        if (!AllSignals.gate()) return "개인빌드 설정(allsignals=yes)이 없어 보내지 않았습니다.";
        int v;
        try {
            v = Integer.parseInt(arg);
        } catch (Throwable t) {
            return "값이 잘못됨: " + arg;
        }
        if (v < 2 || v > 8) return "값 범위 밖 (2~8): " + arg;
        String m = drv ? "set_FLSeatHeatVRcmd_Cmd_AVN" : "set_FRSeatHeatVRcmd_Cmd_AVN";
        try {
            IBinder b = Main.getService("com.hkmc.vr");
            if (b == null) return m + ": 서비스 없음";
            String desc = b.getInterfaceDescriptor();
            Object proxy = Main.findClass(desc + "$Stub").getMethod("asInterface", IBinder.class).invoke(null, b);
            Main.findClass(desc).getMethod(m, int.class).invoke(proxy, v);
            System.err.println("aawidget: control " + m + "(" + v + ")");
            return "보냄: " + m + "(" + v + ")";
        } catch (NoSuchMethodException e) {
            return m + ": 이 헤드유닛에 없는 함수";
        } catch (Throwable t) {
            Throwable x = t.getCause() != null ? t.getCause() : t;
            return m + ": 실패 " + x.getClass().getSimpleName();
        }
    }

    /**
     * 1.2.8: hazard (and tail) lamps through IBCMService.requestTailHazardLampCmd(tail, hazard), the remote
     * "lights" command. The stock BCMService puts both bytes into ALL_HU_GW_E_03 as given. Only 0..2 are accepted.
     */
    static String hazard(String a, String b) {
        if (!AllSignals.gate()) return "개인빌드 설정(allsignals=yes)이 없어 보내지 않았습니다.";
        int tail, hz;
        try {
            tail = Integer.parseInt(a);
            hz = Integer.parseInt(b);
        } catch (Throwable t) {
            return "값이 잘못됨";
        }
        if (tail < 0 || tail > 2 || hz < 0 || hz > 2) return "값 범위 밖 (0~2)";
        try {
            IBinder bb = Main.getService("com.hkmc.micom.bcm");
            if (bb == null) return "requestTailHazardLampCmd: 서비스 없음";
            String desc = bb.getInterfaceDescriptor();
            Object proxy = Main.findClass(desc + "$Stub").getMethod("asInterface", IBinder.class).invoke(null, bb);
            Main.findClass(desc).getMethod("requestTailHazardLampCmd", int.class, int.class).invoke(proxy, tail, hz);
            System.err.println("aawidget: control requestTailHazardLampCmd(" + tail + "," + hz + ")");
            return "보냄: requestTailHazardLampCmd(" + tail + ", " + hz + ")";
        } catch (NoSuchMethodException e) {
            return "requestTailHazardLampCmd: 이 헤드유닛에 없는 함수";
        } catch (Throwable t) {
            Throwable x = t.getCause() != null ? t.getCause() : t;
            return "requestTailHazardLampCmd: 실패 " + x.getClass().getSimpleName();
        }
    }

    /**
     * 1.3.0 (test): front blower level through IDATCService.setFrontClimateControl(BLOWER_LEVEL = 5, level).
     * The flag value comes from the stock DATCFlag$DATCControl table; no stock app on this firmware sends it,
     * so whether the car accepts it, and what each value means, is unconfirmed. Only levels 1..8 are sent.
     */
    static String fan(String arg) {
        if (!AllSignals.gate()) return "개인빌드 설정(allsignals=yes)이 없어 보내지 않았습니다.";
        int lv;
        try {
            lv = Integer.parseInt(arg);
        } catch (Throwable t) {
            return "값이 잘못됨: " + arg;
        }
        if (lv < 1 || lv > 8) return "풍량 범위 밖 (1~8): " + arg;
        try {
            IBinder b = Main.getService("com.hkmc.micom.datc");
            if (b == null) return "setFrontClimateControl: 서비스 없음";
            String desc = b.getInterfaceDescriptor();
            Object proxy = Main.findClass(desc + "$Stub").getMethod("asInterface", IBinder.class).invoke(null, b);
            Main.findClass(desc).getMethod("setFrontClimateControl", int.class, int.class).invoke(proxy, 5, lv);
            System.err.println("aawidget: control setFrontClimateControl(5," + lv + ")");
            return "보냄: setFrontClimateControl(5, " + lv + ")";
        } catch (NoSuchMethodException e) {
            return "setFrontClimateControl: 이 헤드유닛에 없는 함수";
        } catch (Throwable t) {
            Throwable x = t.getCause() != null ? t.getCause() : t;
            return "setFrontClimateControl: 실패 " + x.getClass().getSimpleName();
        }
    }

    /** "ac 1" / "trunk 0" … */
    static String handle(String line) {
        if (!AllSignals.gate()) return "개인빌드 설정(allsignals=yes)이 없어 보내지 않았습니다.";
        String[] p = line.split("\\s+");
        if (p.length == 2 && p[0].equals("temp")) return temp(p[1]);
        if (p.length == 2 && p[0].equals("fan")) return fan(p[1]);
        if (p.length == 3 && p[0].equals("hazard")) return hazard(p[1], p[2]);
        if (p.length == 2 && (p[0].equals("seatdrv") || p[0].equals("seatast"))) return seat(p[0].equals("seatdrv"), p[1]);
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
