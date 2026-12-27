package com.palisade.aawidget.collector;

import android.os.IBinder;

import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;

/**
 * 1.5.1: 공조 조작. 위젯의 조작 화면에서 누를 때만 순정 공조 서비스 IDATCService.setFrontClimateControl(번호, 값)을 한 번 부릅니다.
 * 순정 음성 명령("에어컨 켜 줘")이 쓰는 함수와 같고, 번호와 값은 순정 DATCFlag 표와 음성 앱·공조 화면에서 읽었습니다.
 * 스스로 보내는 일은 없고, 아래 표에 없는 명령과 범위를 벗어난 값은 보내지 않습니다.
 * SYNC·동승석 온도·좌석 열선/통풍 단계·핸들 열선은 헤드유닛 micom(V039)이 차로 보내지 않고 버려서 넣지 않았습니다.
 * seatauto 는 순정 설정 "핸들 열선과 운전석 시트의 열선 및 통풍이 공조 설정에 맞춰 자동으로 작동"과 같은 함수
 * ISystemService.setDATCSeatWheelTempControl(1 끔 / 2 켬)이고, micom 이 CAN 066 으로 내보냅니다.
 */
final class ClimateControl {
    private ClimateControl() {
    }

    static final int PORT = 47829;

    static final int SEAT_AUTO = -1;

    /** {이름, 순정 번호, 최소, 최대}. */
    private static final Object[][] TABLE = {
            {"temp", 0x1C, 2, 32},   // (°C - 14) × 2 → 15.0 ~ 30.0°
            {"fan", 0x05, 2, 9},     // 화면 단수 + 1 → 1 ~ 8단
            {"mode", 0x06, 1, 5},    // 1 얼굴, 2 얼굴·발, 3 발, 4 발·앞유리, 5 앞유리
            {"auto", 0x08, 1, 1},    // 순정도 켜기만 보냄. 풍량·방향을 고르면 차가 AUTO 를 풉니다.
            {"ac", 0x09, 0, 1},
            {"defrost", 0x0A, 0, 1},
            {"intake", 0x0B, 0, 1},  // 1 내기, 0 외기
            {"off", 0x33, 0, 0},     // 공조 끄기 (서비스가 풍량 0 으로 보냄)
            {"seatauto", SEAT_AUTO, 1, 2}, // 시트·핸들 자동: 1 끔, 2 켬 (공조 서비스가 아니라 시스템 서비스)
    };

    /** 명령 한 줄 → {순정 번호, 값}. 모르는 명령이나 범위를 벗어난 값은 null. */
    static int[] parse(String line) {
        if (line == null) return null;
        String[] p = line.trim().split("\\s+");
        if (p.length != 2 || !p[1].matches("[0-9]{1,2}")) return null;
        int v = Integer.parseInt(p[1]);
        for (Object[] t : TABLE) {
            if (t[0].equals(p[0])) return v < (Integer) t[2] || v > (Integer) t[3] ? null : new int[]{(Integer) t[1], v};
        }
        return null;
    }

    static String handle(String line) {
        int[] c = parse(line);
        if (c == null) return "보내지 않음: 모르는 명령";
        try {
            if (c[0] == SEAT_AUTO) return seatAuto(c[1]);
            IBinder b = Main.getService("com.hkmc.micom.datc");
            if (b == null) return "실패: 공조 서비스 없음";
            String desc = b.getInterfaceDescriptor();
            Object proxy = Main.findClass(desc + "$Stub").getMethod("asInterface", IBinder.class).invoke(null, b);
            Class<?> iface = Main.findClass(desc);
            String sup = "?";
            try {
                sup = String.valueOf(iface.getMethod("supportFrontClimateControl").invoke(proxy));
            } catch (Throwable ignored) {
            }
            iface.getMethod("setFrontClimateControl", int.class, int.class).invoke(proxy, c[0], c[1]);
            System.err.println("aawidget: climate " + line.trim() + " -> (" + c[0] + "," + c[1] + ") support=" + sup);
            return "보냄 support=" + sup;
        } catch (NoSuchMethodException e) {
            return "실패: 이 헤드유닛에 없는 함수";
        } catch (Throwable t) {
            Throwable x = t.getCause() != null ? t.getCause() : t;
            System.err.println("aawidget: climate failed: " + x);
            return "실패: " + x.getClass().getSimpleName();
        }
    }

    /** 순정 차량 설정 앱(SeatWheelHeatService)과 같은 호출 한 번. 차가 기능을 알려 준 적이 없으면(1·2 아님) 보내지 않습니다. */
    private static String seatAuto(int v) throws Exception {
        String now = seatAutoState();
        if (!"1".equals(now) && !"2".equals(now)) return "보내지 않음: 차가 지원한다고 알려 주지 않음";
        IBinder b = Main.getService(Main.SYSTEM);
        if (b == null) return "실패: 시스템 서비스 없음";
        String desc = b.getInterfaceDescriptor();
        Object proxy = Main.findClass(desc + "$Stub").getMethod("asInterface", IBinder.class).invoke(null, b);
        Main.findClass(desc).getMethod("setDATCSeatWheelTempControl", int.class).invoke(proxy, v);
        System.err.println("aawidget: climate seatauto -> " + v);
        return "보냄";
    }

    /** 순정 앱이 차에서 온 상태를 적어 두는 속성: 1 끔, 2 켬, 그 밖은 모름/없음. */
    static String seatAutoState() {
        try {
            Object r = Class.forName("android.os.SystemProperties").getMethod("get", String.class).invoke(null, "persist.sys.seatWheelHeat");
            return r == null ? "" : r.toString().trim();
        } catch (Throwable t) {
            return "";
        }
    }

    static void serve() {
        while (true) {
            ServerSocket ss = null;
            try {
                ss = new ServerSocket(PORT, 4, InetAddress.getByName("127.0.0.1"));
                while (true) {
                    Socket s = ss.accept();
                    try {
                        s.setSoTimeout(2000);
                        byte[] buf = new byte[64];
                        int n = s.getInputStream().read(buf);
                        String r = handle(n <= 0 ? "" : new String(buf, 0, n, "UTF-8"));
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
                System.err.println("aawidget: climate server: " + t);
            } finally {
                try {
                    if (ss != null) ss.close();
                } catch (Throwable ignored) {
                }
            }
            try {
                Thread.sleep(5000);
            } catch (InterruptedException e) {
                return;
            }
        }
    }
}
