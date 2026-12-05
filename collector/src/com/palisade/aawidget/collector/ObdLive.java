package com.palisade.aawidget.collector;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.os.Looper;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 블루투스 OBD 어댑터(ELM327)에서 현재값을 계속 읽습니다 (읽기 전용, 페어링하지 않음).
 *
 * 어댑터 주소는 OBD 점검 패키지(palisade.obd)가 USB 에서 복사해 둔 설정, USB 루트의 palisade-obd.conf,
 * 또는 이미 페어링된 OBD 이름 기기에서 찾습니다. 연결은 RFCOMM 채널 1 에 인증 없이 붙습니다:
 * 실차(2026-12-05)에서 이 방법은 PIN 없이 1초 안에 붙었고, SDP 조회 방식은 순정 앱의
 * "블루투스 기기 인증 실패" 팝업을 띄웠습니다.
 *
 * OBD 점검 패키지가 어댑터를 쓰는 동안(/data/local/tmp/palisade-obd/hold)은 연결을 놓고 기다립니다.
 */
final class ObdLive {

    static final String OBD_STATE = "/data/local/tmp/palisade-obd";
    static final File HOLD = new File(OBD_STATE, "hold");

    static final Map<String, String> values = new ConcurrentHashMap<String, String>();
    static final Map<String, Long> times = new ConcurrentHashMap<String, Long>();
    /** off(설정에서 끔) none(어댑터 모름) connecting fail(연결 실패) nocar(차량 응답 없음) on paused */
    static volatile String state = "none";
    static volatile Thread thread;
    static volatile BluetoothSocket sock;
    /** 마지막 실패 이유 (점검 탭에 보임) */
    static volatile String err = "";
    static volatile int tries = 0;
    static final File LOG = new File(Main.STATE_DIR, "obd.log");

    /** 진단 기록: STATE_DIR/obd.log (64KB 넘으면 새로 시작). 주소는 앞 3바이트만 씁니다. */
    static synchronized void log(String msg) {
        try {
            if (LOG.length() > 65536) LOG.delete();
            java.io.FileOutputStream o = new java.io.FileOutputStream(LOG, true);
            String t = new java.text.SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new java.util.Date());
            o.write((t + " " + msg.replaceAll("([0-9A-Fa-f]{2}:[0-9A-Fa-f]{2}:[0-9A-Fa-f]{2}):[0-9A-Fa-f:]{8}", "$1:xx:xx:xx") + "\n").getBytes("UTF-8"));
            o.close();
            LOG.setReadable(true, false);
        } catch (Throwable ignored) {
        }
    }

    static void fail(String where, Throwable t) {
        Throwable c = t;
        while (c != null && c.getCause() != null && c.getCause() != c) c = c.getCause();
        String m = where + (c == null ? "" : " " + c.getClass().getSimpleName() + ": " + c.getMessage());
        err = m.replace(';', ',').replace('=', ':').replace('\n', ' ');
        if (err.length() > 160) err = err.substring(0, 160);
        log("실패 " + m);
        if (t != null) {
            java.io.StringWriter sw = new java.io.StringWriter();
            t.printStackTrace(new java.io.PrintWriter(sw));
            log(sw.toString());
        }
    }

    static void ensure() {
        Thread t = thread;
        if (t != null && t.isAlive()) return;
        t = new Thread(new Runnable() {
            public void run() {
                loop();
            }
        }, "aawidget-obd");
        t.setDaemon(true);
        thread = t;
        t.start();
    }

    static void append(StringBuilder sb, long now) {
        sb.append(";obd=").append(state).append(";obdTry=").append(tries);
        if (err.length() > 0) sb.append(";obdErr=").append(err);
        for (Map.Entry<String, String> e : values.entrySet()) {
            Long t = times.get(e.getKey());
            if (t == null || now - t > 30000L) continue;
            sb.append(';').append(e.getKey()).append('=').append(e.getValue());
        }
    }

    static void loop() {
        try {
            // OBD 점검 패키지(실차에서 연결 성공)와 같게 메인 Looper 를 만들어 둡니다.
            // 이 헤드유닛의 블루투스 클래스가 메인 Looper 를 찾을 때 없으면 실패할 수 있습니다.
            if (Looper.getMainLooper() == null && Looper.myLooper() == null) Looper.prepareMainLooper();
            else if (Looper.myLooper() == null) Looper.prepare();
        } catch (Throwable ignored) {
        }
        int fails = 0;
        while (true) {
            long wait;
            try {
                wait = once(fails);
                if ("fail".equals(state)) fails++;
                else if ("on".equals(state) || "nocar".equals(state)) fails = 0;
            } catch (Throwable t) {
                fail("예외(" + state + ")", t);
                state = "fail";
                fails++;
                wait = 20000L;
            }
            close();
            values.clear();
            sleep(wait);
        }
    }

    static boolean held() {
        return HOLD.exists() && System.currentTimeMillis() - HOLD.lastModified() < 15 * 60 * 1000L;
    }

    /** 연결 한 번 (끊기면 돌아옴). 돌려준 시간만큼 쉬고 다시 합니다. */
    static long once(int fails) throws Exception {
        if (held()) {
            state = "paused";
            return 5000L;
        }
        String conf = readConf();
        if ("no".equals(ObdParse.conf(conf, "widget"))) {
            state = "off";
            return 60000L;
        }
        BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
        if (ad == null || !ad.isEnabled()) {
            state = "none";
            return 30000L;
        }
        BluetoothDevice dev = null;
        String mac = ObdParse.conf(conf, "mac");
        if (mac != null && BluetoothAdapter.checkBluetoothAddress(mac.toUpperCase(Locale.US))) {
            dev = ad.getRemoteDevice(mac.toUpperCase(Locale.US));
        } else {
            for (BluetoothDevice d : ad.getBondedDevices()) {
                if (ObdParse.obdLike(d.getName())) {
                    dev = d;
                    break;
                }
            }
        }
        if (dev == null) {
            state = "none";
            return 60000L;
        }
        state = "connecting";
        tries++;
        String way = ObdParse.conf(conf, "way");
        try {
            ad.cancelDiscovery();
        } catch (Throwable ignored) {
        }
        log("연결 시도 " + tries + ": " + dev.getAddress() + " way=" + (way == null ? "insecure-ch1" : way) + " bond=" + dev.getBondState());
        BluetoothSocket s = connect(dev, way);
        if (s == null) {
            state = "fail";
            // 어댑터가 꺼져 있거나 다른 기기에 연결돼 있으면 조금 쉬었다 다시 합니다: 15초, 30초, 최대 1분.
            return Math.min(60000L, 15000L << Math.min(fails, 2));
        }
        log("연결됨");
        err = "";
        sock = s;
        try {
            session(s.getInputStream(), s.getOutputStream());
        } catch (IOException e) {
            fail("통신", e);
            state = "fail";
        }
        return 3000L;
    }

    static BluetoothSocket connect(BluetoothDevice d, String way) {
        final BluetoothSocket s;
        try {
            if ("secure-sdp".equals(way)) s = d.createRfcommSocketToServiceRecord(SPP);
            else if ("insecure-sdp".equals(way)) s = d.createInsecureRfcommSocketToServiceRecord(SPP);
            else {
                String m = "secure-ch1".equals(way) ? "createRfcommSocket" : "createInsecureRfcommSocket";
                Method cm = BluetoothDevice.class.getMethod(m, int.class);
                s = (BluetoothSocket) cm.invoke(d, 1);
            }
        } catch (Throwable t) {
            fail("소켓 만들기", t);
            return null;
        }
        Thread guard = new Thread(new Runnable() {
            public void run() {
                try {
                    Thread.sleep(15000L);
                    if (!s.isConnected()) s.close();
                } catch (Throwable ignored) {
                }
            }
        });
        guard.setDaemon(true);
        guard.start();
        try {
            s.connect();
            guard.interrupt();
            return s;
        } catch (Throwable t) {
            fail("연결", t);
            try {
                s.close();
            } catch (Throwable ignored) {
            }
            return null;
        }
    }

    static final java.util.UUID SPP = java.util.UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    static void session(InputStream in, OutputStream out) throws IOException {
        log("ATZ => " + cmd(in, out, "ATZ", 4000).trim().replace('\n', ' '));
        for (String c : new String[]{"ATE0", "ATL0", "ATS0", "ATH1", "ATAT1", "ATSP0"}) cmd(in, out, c, 2000);
        String first = cmd(in, out, "010D", 12000); // 처음 한 번은 프로토콜을 찾느라 오래 걸립니다 (SEARCHING...)
        log("010D => " + first.trim().replace('\n', ' '));
        int slow = 0;
        String last = "";
        while (!held()) {
            int ok = 0, asked = 0;
            String[] batch = new String[ObdParse.FAST.length + 2];
            System.arraycopy(ObdParse.FAST, 0, batch, 0, ObdParse.FAST.length);
            for (int k = 0; k < 2; k++) batch[ObdParse.FAST.length + k] = ObdParse.SLOW[slow++ % ObdParse.SLOW.length];
            for (String pid : batch) {
                String r = cmd(in, out, "01" + pid, 2500);
                last = r;
                asked++;
                String v = ObdParse.decode(pid, ObdParse.data(r, pid));
                if (v == null) continue;
                ok++;
                String k = ObdParse.key(pid);
                values.put(k, v);
                times.put(k, System.currentTimeMillis());
            }
            if (ok == 0 && !"nocar".equals(state)) log("차량 응답 없음: " + last.trim().replace('\n', ' '));
            if (ok == 0) {
                state = "nocar"; // 시동이 꺼졌거나 차량이 답하지 않음. 연결은 두고 천천히 다시 묻습니다.
                values.clear();
                sleep(10000L);
                continue;
            }
            if (!"on".equals(state)) log("값 받는 중 (" + ok + "/" + asked + ")");
            state = "on";
            boolean watching = System.currentTimeMillis() - Main.lastClient < 30000L;
            sleep(watching ? 200L : 5000L);
        }
        state = "paused";
    }

    /** 명령 하나를 보내고 '>' 가 올 때까지 읽습니다. 허용 목록 밖 명령은 보내지 않습니다. */
    static String cmd(InputStream in, OutputStream out, String c, int timeoutMs) throws IOException {
        ObdParse.check(c);
        while (in.available() > 0) in.read(new byte[256]);
        out.write((c + "\r").getBytes("US-ASCII"));
        out.flush();
        StringBuilder sb = new StringBuilder();
        long end = System.currentTimeMillis() + timeoutMs;
        byte[] buf = new byte[256];
        while (System.currentTimeMillis() < end) {
            int n = in.available();
            if (n <= 0) {
                sleep(10L);
                continue;
            }
            n = in.read(buf, 0, Math.min(n, buf.length));
            if (n < 0) throw new IOException("closed");
            for (int i = 0; i < n; i++) {
                char ch = (char) (buf[i] & 0xff);
                if (ch == '>') return sb.toString();
                sb.append(ch == '\r' ? '\n' : ch);
            }
        }
        return sb.toString();
    }

    static String readConf() {
        StringBuilder sb = new StringBuilder();
        // OBD 점검 패키지가 USB 에서 복사해 둔 설정, 그다음 USB 루트 (앞의 것이 우선)
        // 마지막은 이 수집기가 저장해 둔 사본: OBD 점검 패키지를 지우거나 USB 를 빼도 어댑터를 기억합니다.
        String[] paths = {OBD_STATE + "/obd.conf", "/storage/usb0/palisade-obd.conf", "/storage/usb1/palisade-obd.conf",
                "/mnt/usb0/palisade-obd.conf", "/storage/sdcard0/palisade-obd.conf", COPY.getPath()};
        for (String p : paths) {
            File f = new File(p);
            if (!f.isFile() || f.length() > 8192) continue;
            try {
                String t = read(f);
                if (t == null) continue;
                if (ObdParse.conf(t, "mac") != null || ObdParse.conf(t, "widget") != null) {
                    if (!p.equals(COPY.getPath())) keep(t);
                    return t;
                }
                sb.append(t).append('\n');
            } catch (Throwable ignored) {
            }
        }
        return sb.toString();
    }

    static final File COPY = new File(Main.STATE_DIR, "obd.conf");

    /** 주소·연결 방법 줄만 사본으로 둡니다 (PIN 은 쓰지 않으므로 남기지 않습니다). */
    static void keep(String conf) {
        StringBuilder sb = new StringBuilder();
        for (String k : new String[]{"mac", "way", "widget"}) {
            String v = ObdParse.conf(conf, k);
            if (v != null) sb.append(k).append('=').append(v).append('\n');
        }
        try {
            if (sb.toString().equals(read(COPY))) return;
        } catch (Throwable ignored) {
        }
        try {
            java.io.FileOutputStream o = new java.io.FileOutputStream(COPY);
            o.write(sb.toString().getBytes("UTF-8"));
            o.close();
        } catch (Throwable ignored) {
        }
    }

    static String read(File f) {
        if (!f.isFile() || f.length() > 8192) return null;
        try {
            FileInputStream in = new FileInputStream(f);
            byte[] b = new byte[(int) f.length()];
            int n = 0;
            while (n < b.length) {
                int k = in.read(b, n, b.length - n);
                if (k < 0) break;
                n += k;
            }
            in.close();
            return new String(b, 0, n, "UTF-8");
        } catch (Throwable t) {
            return null;
        }
    }

    static void close() {
        BluetoothSocket s = sock;
        sock = null;
        if (s != null) {
            try {
                s.close();
            } catch (Throwable ignored) {
            }
        }
    }

    static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }
}
