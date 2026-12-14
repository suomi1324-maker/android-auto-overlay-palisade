package com.palisade.obd;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;

import com.palisade.aawidget.collector.ObdParse;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.lang.reflect.Method;
import java.nio.channels.FileLock;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * AA 상태 창용 OBD 현재값 읽기 (읽기 전용). 상태 창 수집기가 별도 프로세스로 띄웁니다:
 *   CLASSPATH=obd.jar app_process /system/bin com.palisade.obd.Main live <상태 파일>
 *
 * 점검(run)과 같은 프로세스 준비(메인 Looper)와 같은 연결 방법(RFCOMM 채널 1, 인증 없음, 페어링 안 함)을 씁니다.
 * 한 번 연결해 끊길 때까지 읽고, 끝나면 종료 코드로 이유를 알립니다. 수집기가 다시 띄웁니다.
 *
 * 상태 파일 한 줄: "obd=on;obdTry=1;obdMap=98;..." (수집기가 그대로 붙여 씁니다).
 */
public final class Live {

    public static final int EXIT_LOST = 0, EXIT_NO_ADAPTER = 3, EXIT_HOLD = 4, EXIT_BT_OFF = 5, EXIT_CONNECT = 6, EXIT_BUSY = 7, EXIT_SLEEP = 8;

    static final String OBD_STATE = "/data/local/tmp/palisade-obd";
    static final File HOLD = new File(OBD_STATE, "hold");
    /** 설정 → 고급 → "시동 끄면 어댑터 절전 (시험)" 을 켜면 수집기가 만드는 표시 파일. */
    static final File SLEEP = new File(OBD_STATE, "adapter-sleep");
    /** 설정 → 고급 → 엔진 종류 "가솔린" (1.0.5): 이 파일이 있으면 가솔린 PID 를 읽고 디젤 전용 기록(DPF·요소수 등)은 묻지 않습니다. */
    static final File GAS = new File(OBD_STATE, "gasoline");
    /** 전기차 (1.0.6): 엔진·변속기 기록을 묻지 않습니다. */
    static final File EV = new File(OBD_STATE, "ev");
    /** 타이어 공기압을 답한 모듈 헤더 (7A0 BCM, 없으면 770 IBU 를 시험). */
    private String tpmsHdr;
    /** 차가 이만큼 연달아 답하지 않으면(시동 꺼짐) 어댑터에 ATLP 를 보냅니다. */
    static final int SLEEP_AFTER = 3;
    static final java.util.UUID SPP = java.util.UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private final File out;
    private final File dir;
    private final Map<String, String> vals = new LinkedHashMap<String, String>();
    private final Map<String, Long> times = new LinkedHashMap<String, Long>();
    private String state = "connecting";
    private String err = "";
    private int tries;

    private Live(File out) {
        this.out = out;
        this.dir = out.getParentFile();
    }

    public static int run(String outPath) {
        File out = new File(outPath);
        File dir = out.getParentFile();
        if (dir != null) dir.mkdirs();
        // 같은 일을 하는 프로세스가 둘 뜨지 않게 잠급니다 (수집기가 다시 시작돼도 하나만).
        FileLock lock = null;
        try {
            lock = new RandomAccessFile(new File(dir, "obd-live.lock"), "rw").getChannel().tryLock();
        } catch (Throwable ignored) {
        }
        if (lock == null) return EXIT_BUSY;
        Live l = new Live(out);
        try {
            return l.once();
        } catch (Throwable t) {
            l.fail("예외", t);
            l.state = "fail";
            l.flush();
            return EXIT_CONNECT;
        }
    }

    static boolean held() {
        return HOLD.exists() && System.currentTimeMillis() - HOLD.lastModified() < 15 * 60 * 1000L;
    }

    private int once() throws Exception {
        tries = readTries() + 1;
        if (held()) {
            state = "paused";
            flush();
            return EXIT_HOLD;
        }
        String conf = readConf();
        if ("no".equals(ObdParse.conf(conf, "widget"))) {
            state = "off";
            flush();
            return EXIT_NO_ADAPTER;
        }
        BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
        if (ad == null || !ad.isEnabled()) {
            state = "none";
            err = "블루투스 꺼짐";
            flush();
            return EXIT_BT_OFF;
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
            flush();
            return EXIT_NO_ADAPTER;
        }
        state = "connecting";
        flush();
        try {
            ad.cancelDiscovery();
        } catch (Throwable ignored) {
        }
        String way = ObdParse.conf(conf, "way");
        BluetoothSocket s = connect(dev, way == null ? "insecure-ch1" : way);
        if (s == null) {
            state = "fail";
            flush();
            return EXIT_CONNECT;
        }
        writeTries(0);
        tries = 0;
        err = "";
        SppLink link = null;
        int slept = -1;
        try {
            link = new SppLink(s);
            slept = loop(new Elm(link, new Elm.Log() {
                public void line(String x) {
                }
            }));
        } catch (IOException e) {
            fail("통신", e);
        } finally {
            if (link != null) link.close();
            else try {
                s.close();
            } catch (IOException ignored) {
            }
        }
        if (slept == EXIT_SLEEP) return EXIT_SLEEP;
        if (held()) {
            state = "paused";
            vals.clear();
            flush();
            return EXIT_HOLD;
        }
        state = "fail";
        vals.clear();
        flush();
        return EXIT_LOST;
    }

    private BluetoothSocket connect(BluetoothDevice d, String way) {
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
        final Throwable[] e = new Throwable[1];
        Thread th = new Thread() {
            @Override
            public void run() {
                try {
                    s.connect();
                } catch (Throwable t) {
                    e[0] = t;
                }
            }
        };
        th.start();
        try {
            th.join(20000);
        } catch (InterruptedException ignored) {
        }
        if (th.isAlive() || e[0] != null) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
            fail("연결 " + way, e[0] == null ? new IOException("20초 안에 연결 안 됨") : e[0]);
            return null;
        }
        return s;
    }

    /** 절전 옵션: 표시 파일이 있거나 palisade-obd.conf 에 sleep=yes. */
    private boolean sleepWanted() {
        if (SLEEP.exists()) return true;
        return "yes".equals(ObdParse.conf(readConf(), "sleep"));
    }

    /** 시동이 꺼진 채로 답이 없으면 어댑터를 절전시키고(ATLP, 어댑터에만 보내는 명령) EXIT_SLEEP, 아니면 -1. */
    private int loop(Elm elm) throws IOException {
        elm.cmd("ATZ", 4000);
        for (String c : new String[]{"ATE0", "ATL0", "ATS0", "ATH1", "ATAT1", "ATSP0"}) elm.cmd(c, 2000);
        elm.cmd("010D", 12000); // 처음 한 번은 프로토콜을 찾느라 오래 걸립니다 (SEARCHING...)
        int slow = 0, cycle = 0, quiet = 0;
        while (!held()) {
            cycle++;
            boolean ev = EV.exists(), gas = ev || GAS.exists();
            String[] fast = ev ? ObdParse.FAST_EV : gas ? ObdParse.FAST_GAS : ObdParse.FAST;
            String[] slowList = ev ? ObdParse.SLOW_EV : gas ? ObdParse.SLOW_GAS : ObdParse.SLOW;
            String[] batch = new String[fast.length + 2];
            System.arraycopy(fast, 0, batch, 0, fast.length);
            for (int k = 0; k < 2; k++) batch[fast.length + k] = slowList[slow++ % slowList.length];
            int ok = 0;
            String gearRaw = "";
            for (String pid : batch) {
                String r = elm.cmd("01" + pid, 2500);
                if ("A4".equals(pid)) gearRaw = r.replace('\n', '|');
                String v = ObdParse.value(r.replace(" ", ""), pid);
                if (v == null) continue;
                ok++;
                String k = ObdParse.key(pid);
                vals.put(k, v);
                times.put(k, System.currentTimeMillis());
            }
            if (ok == 0) {
                state = "nocar"; // 시동 꺼짐 등. 연결은 두고 천천히 다시 묻습니다.
                vals.clear();
                if (++quiet >= SLEEP_AFTER && sleepWanted()) {
                    // 어댑터 절전 (시험). 값싼 복제품은 무시할 수 있습니다. 차에는 아무것도 보내지 않습니다.
                    String r = elm.cmd("ATLP", 3000);
                    state = "sleep";
                    err = ("ATLP " + r).replace('\n', ' ').replace(';', ',').replace('=', ':').trim();
                    flush();
                    return EXIT_SLEEP;
                }
                flush();
                sleep(10000L);
                continue;
            }
            state = "on";
            quiet = 0;
            if (!ev && cycle % 3 == 1) tcu(elm); // 변속기 단수는 세 번에 한 번
            // 가솔린 모드에서는 디젤 엔진 전용 기록(실차 가솔린은 7F 22 31 로 답함)을 묻지 않습니다.
            if (!gas && cycle % 3 == 2) engineGear(elm); // 엔진 쪽 기어 단수도 세 번에 한 번
            if (!gas && cycle % 20 == 2) dpfLog(elm); // DPF 기록은 자주 바뀌지 않아 스무 번에 한 번
            if (cycle % 10 == 5) tpms(elm); // 타이어 공기압은 열 번에 한 번
            if (!gas && cycle % 10 == 8) fuelTemp(elm); // 연료 온도는 천천히 바뀌어 열 번에 한 번
            if (!ev && cycle % 20 == 12) battery(elm); // 배터리 센서는 스무 번에 한 번
            // 1.0.3 추가 (OBDb 정의, 실차 캡처 값과 맞춤 2026-12-12, 읽기 전용)
            if (!gas && cycle % 20 == 7) soot(elm);      // DPF 매연 포집량·황 누적량
            if (!gas && cycle % 10 == 3) exhFlow(elm);   // 배기가스 체적 유량
            if (!gas && cycle % 10 == 9) oilTemp(elm);   // 엔진오일 온도 (시험)
            if (cycle % 20 == 17) cluster(elm);  // 계기판: 연료량(L)·계기판 전압
            if (cycle % 5 == 4) lights(elm);     // 전조등 상향·하향 (IBU)
            flush();
            drive(gearRaw);
            sleep(watching() ? 150L : 4000L);
        }
        return -1;
    }

    /**
     * 기어비 맞추기용 주행 기록: 움직일 때(차속 5 km/h 이상) 차속·회전수·부하와 PID A4 원본을
     * USB palisade-obd/drive-날짜.csv 에 씁니다 (USB 가 없으면 건너뜀). 위치 정보는 없습니다.
     */
    private void drive(String gearRaw) {
        String sp = vals.get("obdSpeed"), rpm = vals.get("obdRpm");
        if (sp == null || rpm == null) return;
        try {
            if (Integer.parseInt(sp) < 5) return;
        } catch (Throwable t) {
            return;
        }
        long now = System.currentTimeMillis();
        String day = new java.text.SimpleDateFormat("yyyyMMdd", Locale.US).format(new java.util.Date(now));
        for (String u : new String[]{"/storage/usb0", "/storage/usb1", "/mnt/usb0"}) {
            File d = new File(u);
            if (!d.isDirectory() || !d.canWrite()) continue;
            File f = new File(new File(d, "palisade-obd"), "drive2-" + day + ".csv"); // 0.3.17 부터 열이 늘어 이름을 바꿈
            try {
                f.getParentFile().mkdirs();
                if (f.length() > 4 * 1024 * 1024) return;
                boolean head = !f.exists();
                FileOutputStream o = new FileOutputStream(f, true);
                if (head) o.write("time,speed_kmh,rpm,load_pct,throttle_pct,gear_a4,a4_raw,tcu_gear,lever,atf_c,tcu_01a0_raw,tcu_01a4_raw,ecu_gear,crank_nm,ed05_raw\n".getBytes("UTF-8"));
                String t = new java.text.SimpleDateFormat("HH:mm:ss", Locale.US).format(new java.util.Date(now));
                String g = vals.get("obdGear");
                String line = t + "," + sp + "," + rpm + "," + nz(vals.get("obdLoad")) + "," + nz(vals.get("obdThr")) + ","
                        + nz(g) + "," + gearRaw.replace(',', ' ') + "," + nz(vals.get("obdGearX")) + "," + nz(vals.get("obdLever"))
                        + "," + nz(vals.get("obdAtf")) + "," + tcuA0.replace(',', ' ') + "," + tcuA4.replace(',', ' ')
                        + "," + nz(vals.get("obdEcuGear")) + "," + nz(vals.get("obdCrankTq")) + "," + ed05.replace(',', ' ') + "\n";
                o.write(line.getBytes("UTF-8"));
                o.close();
            } catch (Throwable ignored) {
            }
            return;
        }
    }

    private int tcuOff = Integer.MIN_VALUE;
    private String tcuA0 = "", tcuA4 = "";

    /** 변속기(7E1) 22 01A0·01A4 읽기 (OBDb 정의, 읽기 전용). 단수·레버·미션오일 온도. 끝나면 7DF 로 되돌립니다. */
    private void tcu(Elm elm) {
        try {
            String r0, r4;
            try {
                elm.cmd("ATSH7E1", 2000);
                r0 = elm.cmd("2201A0", 2500).replace(" ", "");
                r4 = elm.cmd("2201A4", 2500).replace(" ", "");
            } finally {
                elm.cmd("ATSH7DF", 2000);
            }
            tcuA0 = r0.replace('\n', '|');
            tcuA4 = r4.replace('\n', '|');
            int[] a0 = ObdParse.uds(r0, ObdParse.TCU_HDR, "01A0");
            int[] a4 = ObdParse.uds(r4, ObdParse.TCU_HDR, "01A4");
            if (a0 == null) return;
            int off = ObdParse.tcuOffset(a0);
            if (off != Integer.MIN_VALUE) tcuOff = off;
            long now = System.currentTimeMillis();
            if (tcuOff == Integer.MIN_VALUE) return;
            int g = ObdParse.tcuGear(a4, tcuOff);
            if (g <= 0) {
                // 1.0.5: 01A4 를 지원하지 않는 변속기(실차 로그 2026-12-14, 7F 22 31)는 01A0 의 현재 단수(bix 168, OBDb)를 씁니다.
                int g0 = ObdParse.bits(a0, 168, 8, tcuOff);
                if (g0 >= 1 && g0 <= 10) g = g0;
            }
            String lv = ObdParse.lever(ObdParse.bits(a0, 160, 8, tcuOff));
            int t = ObdParse.bits(a0, 104, 8, tcuOff);
            if (g > 0 && ("D".equals(lv) || "M".equals(lv))) {
                vals.put("obdGearX", String.valueOf(g));
                times.put("obdGearX", now);
            } else vals.remove("obdGearX");
            if (lv != null) {
                vals.put("obdLever", lv);
                times.put("obdLever", now);
            }
            if (t >= 0) {
                vals.put("obdAtf", String.valueOf(t - 40));
                times.put("obdAtf", now);
            }
        } catch (Throwable ignored) {
        }
    }

    private int ed03Off = Integer.MIN_VALUE;

    /** 엔진(7E0) 22 ED03: 재생 후 주행거리·DPF 차압·재생 요청/횟수·재생 후 연료 (OBDb 정의, 읽기 전용). */
    private void dpfLog(Elm elm) {
        try {
            String r;
            try {
                elm.cmd("ATSH7E0", 2000);
                r = elm.cmd("22ED03", 3000).replace(" ", "");
            } finally {
                elm.cmd("ATSH7DF", 2000);
            }
            int[] b = ObdParse.uds(r, ObdParse.ECU_HDR, "ED03");
            if (b == null) return;
            int off = ObdParse.ed03Offset(b);
            if (off != Integer.MIN_VALUE) ed03Off = off;
            if (ed03Off == Integer.MIN_VALUE) return;
            long now = System.currentTimeMillis();
            long dist = ObdParse.bitsL(b, 360, ed03Off);
            int dp = ObdParse.bits(b, 288, 8, ed03Off), req = ObdParse.bits(b, 320, 8, ed03Off);
            int fuel = ObdParse.bits(b, 432, 8, ed03Off), cnt = ObdParse.bits(b, 440, 8, ed03Off);
            put("obdDpfDist", dist >= 0 ? String.format(Locale.US, "%.1f", dist / 1000.0) : null, now);
            put("obdDpfDp", dp >= 0 ? String.format(Locale.US, "%.1f", dp * 4.31373) : null, now);
            put("obdDpfReq", req >= 0 ? String.valueOf(req) : null, now);
            put("obdDpfFuel", fuel >= 0 ? String.format(Locale.US, "%.1f", fuel * 1.2549) : null, now);
            put("obdDpfCnt", cnt >= 0 ? String.valueOf(cnt) : null, now);
            long last = ObdParse.bitsL(b, 328, ed03Off); // 마지막 재생 때 누적 주행거리
            put("obdDpfLastKm", last >= 0 ? String.format(Locale.US, "%.1f", last / 1000.0) : null, now);
        } catch (Throwable ignored) {
        }
    }

    /**
     * BCM(7A0) 22 C00B: 바퀴별 공기압(psi)·온도. 읽기 전용, 끝나면 7DF 로 되돌립니다.
     * 1.0.5: 7A0 이 답하지 않는 차(실차 로그 2026-12-14, 가솔린, NO DATA)는 같은 요청을 IBU(770)에 시험합니다.
     */
    private void tpms(Elm elm) {
        try {
            int[] p = null;
            for (String h : tpmsHdr != null ? new String[]{tpmsHdr} : new String[]{"7A0", "770"}) {
                String r;
                try {
                    elm.cmd("ATSH" + h, 2000);
                    r = elm.cmd("22C00B", 3000).replace(" ", "");
                } finally {
                    elm.cmd("ATSH7DF", 2000);
                }
                p = ObdParse.uds(r, "7A0".equals(h) ? ObdParse.BCM_HDR : null, "C00B");
                if (p == null) p = ObdParse.uds(r, null, "C00B");
                if (p != null) {
                    tpmsHdr = h;
                    break;
                }
            }
            if (p == null) return;
            int[][] lay = ObdParse.tpmsLayout(p); // 1.0.6: 옛 배치·새 배치 중 맞는 것
            if (lay == null) return;
            int off = ObdParse.tpmsOffsetFor(p, lay);
            long now = System.currentTimeMillis();
            String[] k = {"Fl", "Fr", "Rl", "Rr"};
            for (int i = 0; i < 4; i++) {
                int pr = ObdParse.bits(p, lay[i][0], 8, off), t = ObdParse.bits(p, lay[i][1], 8, off);
                put("obdTp" + k[i], String.format(Locale.US, "%.1f", pr / 5.0), now);
                put("obdTt" + k[i], String.valueOf(t - 50), now);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 엔진(7E0) 22 ED27: 12V 배터리 센서 (충전량·수명·온도·전류). OBDb 정의, 읽기 전용. */
    private void battery(Elm elm) {
        try {
            String r;
            try {
                elm.cmd("ATSH7E0", 2000);
                r = elm.cmd("22ED27", 3000).replace(" ", "");
            } finally {
                elm.cmd("ATSH7DF", 2000);
            }
            int[] b = ObdParse.uds(r, ObdParse.ECU_HDR, "ED27");
            if (b == null) return;
            int off = ed03Off != Integer.MIN_VALUE ? ed03Off : 0;
            int soc = ObdParse.bits(b, 72, 8, off), soh = ObdParse.bits(b, 80, 8, off), t = ObdParse.bits(b, 64, 8, off);
            int cur = ObdParse.bits(b, 48, 8, off), v = ObdParse.bits(b, 56, 8, off);
            if (soh < 0 || soh > 100 || soc < 0 || soc > 100) return; // 기준이 안 맞으면 버림
            long now = System.currentTimeMillis();
            put("obdBatSoh", String.valueOf(soh), now);
            put("obdBatSoc", String.valueOf(soc), now);
            if (t >= 0) put("obdBatT", String.format(Locale.US, "%.1f", t / 2.0 - 40), now);
            if (cur >= 0) put("obdBatA", String.format(Locale.US, "%.1f", cur / 10.0), now);
            // 1.0.3: 부호 있는 배터리 전류 (bix 256, 16비트, ×0.1 A, OBDb "Battery current") 와 충전 플래그 (bix 183).
            int ci = ObdParse.bits(b, 256, 16, off), chg = ObdParse.bits(b, 183, 1, off);
            if (ci >= 0) {
                if (ci >= 32768) ci -= 65536;
                put("obdBatI", String.format(Locale.US, "%.1f", ci / 10.0), now);
            }
            if (chg >= 0) put("obdBatChg", String.valueOf(chg), now);
            if (v >= 0) put("obdBatV", String.format(Locale.US, "%.2f", v * 12.75 / 255 + 6), now);
        } catch (Throwable ignored) {
        }
    }

    /** 엔진(7E0) 22 ED01: 연료 온도 (bix 216, ×0.7843 − 50 °C). OBDb 정의(검증 전), 읽기 전용. */
    private void fuelTemp(Elm elm) {
        try {
            String r;
            try {
                elm.cmd("ATSH7E0", 2000);
                r = elm.cmd("22ED01", 3000).replace(" ", "");
            } finally {
                elm.cmd("ATSH7DF", 2000);
            }
            int[] b = ObdParse.uds(r, ObdParse.ECU_HDR, "ED01");
            if (b == null) return;
            int t = ObdParse.bits(b, 216, 8, 0);
            if (t < 0) return;
            double c = t * 0.7843 - 50;
            if (c < -40 || c > 150) return;
            put("obdFuelT", String.format(Locale.US, "%.1f", c), System.currentTimeMillis());
        } catch (Throwable ignored) {
        }
    }

    /** 헤더 hdr 로 22 did 하나를 읽고 기본 헤더(7DF)로 되돌립니다. did 뒤 바이트, 없으면 null. */
    private int[] read22(Elm elm, String hdr, String did, String respHdr) throws java.io.IOException {
        String r;
        try {
            elm.cmd("ATSH" + hdr, 2000);
            r = elm.cmd("22" + did, 3000).replace(" ", "");
        } finally {
            elm.cmd("ATSH7DF", 2000);
        }
        int[] b = ObdParse.uds(r, respHdr, did);
        return b != null ? b : ObdParse.uds(r, null, did);
    }

    /** 엔진(7E0) 22 ED94: DPF 매연 포집량 (bix 56, ×99/255 g). 22 ED29: 황 누적량 (첫 16비트 ×0.15259). OBDb 정의. */
    private void soot(Elm elm) {
        try {
            long now = System.currentTimeMillis();
            int[] b = read22(elm, "7E0", "ED94", ObdParse.ECU_HDR);
            int g = ObdParse.bits(b, 56, 8, 0);
            if (g >= 0) put("obdSoot", String.format(Locale.US, "%.2f", g * 99 / 255.0), now);
            int[] s2 = read22(elm, "7E0", "ED29", ObdParse.ECU_HDR);
            int su = ObdParse.bits(s2, 0, 16, 0);
            if (su >= 0) put("obdSulfur", String.format(Locale.US, "%.2f", su * 0.15259), now);
        } catch (Throwable ignored) {
        }
    }

    /** 엔진(7E0) 22 E0F1: 배기가스 체적 유량 (bix 240, ×7.8449). OBDb 정의 (팰리세이드). */
    private void exhFlow(Elm elm) {
        try {
            int[] b = read22(elm, "7E0", "E0F1", ObdParse.ECU_HDR);
            int f = ObdParse.bits(b, 240, 8, 0);
            if (f >= 0) put("obdExhFlow", String.format(Locale.US, "%.1f", f * 7.8449), System.currentTimeMillis());
        } catch (Throwable ignored) {
        }
    }

    /** 엔진(7E0) 22 ED07: 엔진오일 온도 (bix 152, ×0.7843 − 50 °C). OBDb 정의, 실차 확인 전. */
    private void oilTemp(Elm elm) {
        try {
            int[] b = read22(elm, "7E0", "ED07", ObdParse.ECU_HDR);
            int t = ObdParse.bits(b, 152, 8, 0);
            if (t < 0) return;
            double c = t * 0.7843 - 50;
            if (c < -40 || c > 150) return;
            put("obdOilT", String.format(Locale.US, "%.1f", c), System.currentTimeMillis());
        } catch (Throwable ignored) {
        }
    }

    /** 계기판(7C6) 22 B002: 연료량 (bix 32, ÷2 L)·계기판 전압 (bix 40, ÷12.8 V). OBDb 정의. 주행거리 자리는 읽지 않음. */
    private void cluster(Elm elm) {
        try {
            int[] b = read22(elm, "7C6", "B002", null);
            long now = System.currentTimeMillis();
            int l = ObdParse.bits(b, 32, 8, 0), v = ObdParse.bits(b, 40, 8, 0);
            if (l >= 0 && l < 255) put("obdFuelL", String.format(Locale.US, "%.1f", l / 2.0), now);
            if (v > 0) put("obdClusterV", String.format(Locale.US, "%.2f", v / 12.8), now);
        } catch (Throwable ignored) {
        }
    }

    /** IBU(770) 22 BC09: 상향등 (bix 55)·하향등 (bix 63) 켜짐. OBDb 정의, 읽기 전용. */
    private void lights(Elm elm) {
        try {
            int[] b = read22(elm, "770", "BC09", null);
            // 1.0.6: 차종에 따라 한 비트(팰리세이드 bix 55/63) 또는 한 바이트(텔루라이드·스포티지 bix 48/56, ÷12)라서
            // 그 바이트가 0 이 아니면 켜짐으로 봅니다 (bix 55 는 bix 48 바이트의 맨 아래 비트).
            int hb = ObdParse.bits(b, 48, 8, 0), lb = ObdParse.bits(b, 56, 8, 0);
            int hi = hb < 0 ? -1 : ((hb & 1) == 1 || (hb > 0 && hb % 12 == 0)) ? 1 : 0;
            int lo = lb < 0 ? -1 : ((lb & 1) == 1 || (lb > 0 && lb % 12 == 0)) ? 1 : 0;
            long now = System.currentTimeMillis();
            if (hi >= 0) put("obdHiBeam", String.valueOf(hi), now);
            if (lo >= 0) put("obdLoBeam", String.valueOf(lo), now);
        } catch (Throwable ignored) {
        }
    }

    private String ed05 = "";

    /** 엔진(7E0) 22 ED05: 엔진 쪽 기어 단수(bix 176, 실차 확인 2026-12-06)·크랭크 토크(bix 240). OBDb 정의, 읽기 전용. */
    private void engineGear(Elm elm) {
        try {
            String r;
            try {
                elm.cmd("ATSH7E0", 2000);
                r = elm.cmd("22ED05", 3000).replace(" ", "");
            } finally {
                elm.cmd("ATSH7DF", 2000);
            }
            ed05 = r.replace('\n', '|');
            int[] b = ObdParse.uds(r, ObdParse.ECU_HDR, "ED05");
            long now = System.currentTimeMillis();
            if (b == null) {
                vals.remove("obdEcuGear");
                return;
            }
            int g = ObdParse.bits(b, 176, 8, 0), tq = ObdParse.bits(b, 240, 8, 0);
            if (g >= 1 && g <= 10) put("obdEcuGear", String.valueOf(g), now);
            else vals.remove("obdEcuGear");
            if (tq >= 0) put("obdCrankTq", String.valueOf(Math.round(tq * 600 / 255.0)), now);
        } catch (Throwable ignored) {
        }
    }

    private void put(String k, String v, long now) {
        if (v == null) return;
        vals.put(k, v);
        times.put(k, now);
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    /** 상태 창이 최근 30초 안에 값을 읽었는지 (수집기가 쓰는 파일의 시각으로 봅니다) */
    private boolean watching() {
        File seen = new File(dir, "seen");
        return !seen.exists() || System.currentTimeMillis() - seen.lastModified() < 30000L;
    }

    private void fail(String where, Throwable t) {
        Throwable c = t;
        while (c != null && c.getCause() != null && c.getCause() != c) c = c.getCause();
        String m = where + (c == null ? "" : " " + c.getClass().getSimpleName() + (c.getMessage() == null ? "" : ": " + c.getMessage()));
        String clean = Privacy.line(m);
        err = (clean == null ? where : clean).replace(';', ',').replace('=', ':').replace('\n', ' ');
        if (err.length() > 160) err = err.substring(0, 160);
    }

    private void flush() {
        long now = System.currentTimeMillis();
        StringBuilder sb = new StringBuilder("obd=").append(state).append(";obdTry=").append(tries);
        if (err.length() > 0) sb.append(";obdErr=").append(err);
        for (Map.Entry<String, String> e : vals.entrySet()) {
            Long t = times.get(e.getKey());
            if (t == null || now - t > 30000L) continue;
            sb.append(';').append(e.getKey()).append('=').append(e.getValue());
        }
        try {
            File tmp = new File(dir, out.getName() + ".tmp");
            FileOutputStream o = new FileOutputStream(tmp);
            o.write(sb.toString().getBytes("UTF-8"));
            o.close();
            tmp.setReadable(true, false);
            tmp.renameTo(out);
        } catch (Throwable ignored) {
        }
        if (!"on".equals(state) && !"nocar".equals(state)) writeTries(tries);
    }

    private int readTries() {
        String t = read(new File(dir, "obd-tries"));
        try {
            return t == null ? 0 : Integer.parseInt(t.trim());
        } catch (Throwable e) {
            return 0;
        }
    }

    private void writeTries(int n) {
        try {
            FileOutputStream o = new FileOutputStream(new File(dir, "obd-tries"));
            o.write(String.valueOf(n).getBytes("UTF-8"));
            o.close();
        } catch (Throwable ignored) {
        }
    }

    /** 설정 화면에서 고른 어댑터 주소 (mac=...). USB 설정 파일보다 먼저 씁니다. */
    static final File PICKED = new File(OBD_STATE, "settings.conf");

    /** 어댑터 설정: 설정 화면에서 고른 주소가 있으면 그것을 앞에 붙입니다 (같은 키는 앞의 값이 이김). */
    private String readConf() {
        String picked = read(PICKED);
        String base = readBaseConf();
        if (picked != null && ObdParse.conf(picked, "mac") != null) return picked + "\n" + base;
        return base;
    }

    /** 점검 기록 폴더의 사본, USB 루트, 마지막으로 이 상태 창이 저장한 사본. */
    private String readBaseConf() {
        File copy = new File(dir, "obd.conf");
        String[] paths = {OBD_STATE + "/obd.conf", "/storage/usb0/palisade-obd.conf", "/storage/usb1/palisade-obd.conf",
                "/mnt/usb0/palisade-obd.conf", "/storage/sdcard0/palisade-obd.conf", copy.getPath()};
        for (String p : paths) {
            String t = read(new File(p));
            if (t == null) continue;
            if (ObdParse.conf(t, "mac") != null || ObdParse.conf(t, "widget") != null) {
                if (!p.equals(copy.getPath())) keep(t, copy);
                return t;
            }
        }
        return "";
    }

    /** 주소·연결 방법 줄만 사본으로 둡니다 (PIN 은 쓰지 않으므로 남기지 않습니다). */
    private static void keep(String conf, File copy) {
        StringBuilder sb = new StringBuilder();
        for (String k : new String[]{"mac", "way", "widget", "sleep"}) {
            String v = ObdParse.conf(conf, k);
            if (v != null) sb.append(k).append('=').append(v).append('\n');
        }
        if (sb.toString().equals(read(copy))) return;
        try {
            FileOutputStream o = new FileOutputStream(copy);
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

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }
}
