package com.palisade.obd;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Looper;
import android.os.ParcelUuid;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 블루투스 OBD 점검 (읽기 전용). root 로 app_process 에서 돕니다.
 *
 *   run  <결과 폴더> <설정 파일|->   헤드유닛 블루투스 상태 → OBD 어댑터 찾기 → 연결 → 지원 PID 읽기 → 보고서
 *   clear <결과 폴더> <설정 파일|->  고장코드 지우기 (사용자가 직접 지시했을 때만 셸이 부름). 시동 꺼짐·정차 확인, 지우기 전 코드 기록
 *   mask                           표준 입력을 개인정보 거르기 해서 표준 출력으로 (셸 환경 기록용)
 *
 * 하지 않는 일: 블루투스 켜기·끄기, (지우기 지시 외의) 차량으로 쓰기 명령, 차대번호 등 식별 정보 요청.
 */
public final class Main {
    static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private final StringBuilder o = new StringBuilder();      // 보고서
    private final StringBuilder elmLog = new StringBuilder(); // 명령·응답 기록
    private final Map<String, String> conf = new HashMap<String, String>();
    private final Map<String, Found> found = new LinkedHashMap<String, Found>();
    private BluetoothAdapter ad;
    private String stage = "start";
    private String connVia = "";
    private Elm.Result result;
    private String deviceLabel = "";
    private boolean clear;

    static final class Found {
        BluetoothDevice dev;
        String name;
        int rssi;
        boolean le, classic, bonded;
        int cls = -1;
    }

    public static void main(String[] args) throws Exception {
        if (args.length >= 1 && args[0].equals("mask")) { mask(); return; }
        if (args.length >= 2 && args[0].equals("live")) {
            // AA 상태 창용 현재값 읽기. 점검과 같게 메인 Looper 를 만든 뒤 블루투스를 씁니다. 시간 제한 없음.
            if (Looper.getMainLooper() == null) Looper.prepareMainLooper();
            System.exit(Live.run(args[1]));
        }
        if (args.length >= 1 && args[0].equals("scan")) {
            // 설정 화면의 "어댑터 검색": 페어링된 기기와 주변 클래식 블루투스 기기 목록만 출력합니다 (연결·명령 없음).
            if (Looper.getMainLooper() == null) Looper.prepareMainLooper();
            new Main().scanList(args.length > 1 ? Integer.parseInt(args[1]) : 15);
            System.exit(0);
        }
        if (args.length < 2 || !(args[0].equals("run") || args[0].equals("clear"))) {
            System.out.println("사용법: run|clear <결과 폴더> [설정 파일]  |  mask");
            System.exit(2);
        }
        if (Looper.getMainLooper() == null) Looper.prepareMainLooper();
        final int maxSec = 420;
        Thread dog = new Thread() {
            @Override public void run() {
                try { Thread.sleep(maxSec * 1000L); } catch (InterruptedException e) { return; }
                System.out.println("RESULT stage=timeout");
                System.exit(3);
            }
        };
        dog.setDaemon(true);
        dog.start();
        Main m = new Main();
        m.clear = args[0].equals("clear");
        m.run(new File(args[1]), args.length > 2 ? args[2] : "-");
        System.exit(0);
    }

    static void mask() throws IOException {
        BufferedReader r = new BufferedReader(new InputStreamReader(System.in, "UTF-8"));
        String l;
        while ((l = r.readLine()) != null) {
            String m = Privacy.line(l);
            if (m != null) System.out.println(m);
        }
    }

    private void run(File outDir, String confPath) throws IOException {
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
        outDir.mkdirs();
        readConf(confPath);
        o.append(clear ? "Palisade 블루투스 OBD 고장코드 지우기 (사용자 지시) " : "Palisade 블루투스 OBD 점검 (읽기 전용) ").append(stamp).append('\n');
        o.append("설정: ").append(confSummary()).append("\n\n");
        try {
            probe();
        } catch (Throwable t) {
            o.append("\n!! 예기치 않은 오류 (").append(stage).append("): ").append(t).append('\n');
            for (StackTraceElement e : t.getStackTrace()) o.append("   at ").append(e).append('\n');
        } finally {
            if (ad != null) try { ad.cancelDiscovery(); } catch (Throwable t) { /* 무시 */ }
        }
        o.append("\n== 결론\n").append(conclusion()).append('\n');

        String base = (clear ? "obd-clear-" : "obd-") + stamp;
        write(new File(outDir, base + ".txt"), o.toString());
        if (elmLog.length() > 0) write(new File(outDir, "elm-" + stamp + ".txt"), elmLog.toString());
        StringBuilder j = new StringBuilder("{\"stamp\":").append(Elm.q(stamp))
            .append(",\"stage\":").append(Elm.q(stage))
            .append(",\"device\":").append(Elm.q(deviceLabel))
            .append(",\"via\":").append(Elm.q(connVia));
        if (result != null) { j.append(','); Elm.json(result, j); }
        j.append("}\n");
        write(new File(outDir, base + ".json"), j.toString());
        // 셸이 알림으로 띄울 한 줄
        System.out.println("RESULT stage=" + stage
            + " supported=" + (result == null ? -1 : result.supported.size())
            + " answered=" + (result == null ? -1 : result.values.size())
            + " vehicle=" + (result != null && result.vehicleOk)
            + " dtc=" + (result == null || !result.dtcRead ? -1 : Elm.count(result.dtcStored))
            + (clear ? " clear=" + (result == null ? "not-connected" : result.clearOutcome.replaceAll("[^a-z-].*", "")) : "")
            + " via=" + (connVia.isEmpty() ? "-" : connVia.replace(' ', '_')));
    }

    private void probe() throws Exception {
        stage = "adapter";
        o.append("== 헤드유닛 블루투스\n");
        ad = BluetoothAdapter.getDefaultAdapter();
        if (ad == null) { o.append("BluetoothAdapter 없음 (bluetooth_manager 서비스를 찾지 못함)\n"); stage = "no-adapter"; return; }
        int st = ad.getState();
        o.append("상태: ").append(stateName(st)).append(" (").append(st).append(")\n");
        try { o.append("주소(앞 3바이트): ").append(Privacy.mac(ad.getAddress())).append('\n'); } catch (Throwable t) { o.append("주소 읽기 실패: ").append(t).append('\n'); }
        if (!ad.isEnabled()) {
            o.append("블루투스가 꺼져 있습니다. 이 점검은 블루투스를 켜지 않습니다. 순정 설정에서 켠 뒤 다시 실행해 주세요.\n");
            stage = "bt-off";
            return;
        }

        stage = "bonded";
        o.append("\n== 페어링된 기기\n");
        for (BluetoothDevice d : ad.getBondedDevices()) {
            Found f = remember(d, d.getName(), 0);
            f.bonded = true;
            o.append("  ").append(describe(f)).append(uuids(d)).append('\n');
        }
        if (ad.getBondedDevices().isEmpty()) o.append("  (없음)\n");

        List<Found> cands = new ArrayList<Found>();
        String mac = conf.get("mac");
        if (mac != null && BluetoothAdapter.checkBluetoothAddress(mac.toUpperCase(Locale.US))) {
            BluetoothDevice d = ad.getRemoteDevice(mac.toUpperCase(Locale.US));
            Found f = remember(d, d.getName(), 0);
            f.classic = true;
            cands.add(f);
            o.append("\n설정 파일의 어댑터 주소 사용: ").append(Privacy.mac(mac)).append('\n');
        }
        for (Found f : found.values()) if (f.bonded && Privacy.obdLike(f.name) && !cands.contains(f)) cands.add(f);

        if (cands.isEmpty() && !"no".equals(conf.get("scan"))) {
            stage = "discovery";
            classicScan(25000);
            for (Found f : found.values()) if (!f.bonded && f.classic && Privacy.obdLike(f.name) && !cands.contains(f)) cands.add(f);
        }
        if (cands.isEmpty() && !"no".equals(conf.get("ble"))) {
            stage = "le-scan";
            leScan(8000);
            for (Found f : found.values()) if (f.le && Privacy.obdLike(f.name) && !cands.contains(f)) cands.add(f);
        }
        if (cands.isEmpty()) {
            stage = "no-obd";
            o.append("\nOBD 어댑터로 보이는 기기를 찾지 못했습니다.\n");
            o.append("  어댑터가 OBD 단자에 꽂혀 있고 불이 켜져 있는지, 다른 폰에 연결되어 있지 않은지 확인해 주세요.\n");
            o.append("  이름이 특이하면 USB 루트 palisade-obd.conf 에 mac=00:11:22:33:44:55 처럼 주소를 적어 주세요.\n");
            return;
        }

        o.append("\n== 연결 시도\n");
        int tries = 0;
        for (Found f : cands) {
            if (tries++ >= 3) break;
            deviceLabel = Privacy.name(f.name) + " " + Privacy.mac(f.dev.getAddress());
            o.append("-- ").append(deviceLabel).append(" (").append(typeName(f)).append(")\n");
            ad.cancelDiscovery();
            int type = deviceType(f.dev);
            boolean tryClassic = type != 2;           // 2 = LE 전용
            boolean tryLe = type == 2 || type == 3 || (type == 0 && f.le);
            if (tryClassic && sppSession(f)) return;
            if (tryLe && gattSession(f)) return;
        }
        if (result == null) stage = "connect-failed";
    }

    // ---- 클래식 SPP ----

    private boolean sppSession(Found f) {
        stage = "spp";
        BluetoothDevice d = f.dev;
        List<String> ways = new ArrayList<String>();
        // 페어링 안 된 어댑터에 SDP 로 먼저 붙으면 이 헤드유닛은 PIN 을 요구하고, 순정 블루투스 앱이
        // 그 요청을 취소하면서 "블루투스 기기 인증에 실패하였습니다" 팝업을 띄웁니다(0.2.2 차량 기록).
        // 채널 1 로 바로 붙는 insecure-ch1 은 인증 없이 연결되므로 먼저 시도합니다.
        String first = conf.get("way");
        if (first != null && first.matches("(secure|insecure)-(sdp|ch1)")) ways.add(first);
        if (d.getBondState() == BluetoothDevice.BOND_BONDED && !ways.contains("secure-sdp")) ways.add("secure-sdp");
        if (!ways.contains("insecure-ch1")) ways.add("insecure-ch1");
        if (!ways.contains("insecure-sdp")) ways.add("insecure-sdp");
        for (String w : ways) {
            BluetoothSocket s = connect(d, w);
            if (s != null) return elmOver(s, "SPP " + w);
        }
        if (d.getBondState() != BluetoothDevice.BOND_BONDED && !"no".equals(conf.get("pair"))) {
            stage = "pair";
            if (bond(d)) {
                for (String w : new String[] { "secure-sdp", "secure-ch1" }) {
                    BluetoothSocket s = connect(d, w);
                    if (s != null) return elmOver(s, "SPP " + w);
                }
            }
        }
        return false;
    }

    private BluetoothSocket connect(BluetoothDevice d, String way) {
        BluetoothSocket s = null;
        try {
            if (way.equals("secure-sdp")) s = d.createRfcommSocketToServiceRecord(SPP);
            else if (way.equals("insecure-sdp")) s = d.createInsecureRfcommSocketToServiceRecord(SPP);
            else {
                String m = way.startsWith("secure") ? "createRfcommSocket" : "createInsecureRfcommSocket";
                Method cm = BluetoothDevice.class.getMethod(m, int.class);
                s = (BluetoothSocket) cm.invoke(d, 1);
            }
        } catch (Throwable t) {
            o.append("   ").append(way).append(": 소켓 만들기 실패 ").append(rootCause(t)).append('\n');
            return null;
        }
        final BluetoothSocket sock = s;
        final Throwable[] err = new Throwable[1];
        Thread th = new Thread() {
            @Override public void run() {
                try { sock.connect(); } catch (Throwable t) { err[0] = t; }
            }
        };
        long t0 = System.currentTimeMillis();
        th.start();
        try { th.join(20000); } catch (InterruptedException e) { /* 무시 */ }
        long ms = System.currentTimeMillis() - t0;
        if (th.isAlive()) {
            try { sock.close(); } catch (IOException e) { /* 무시 */ }
            o.append("   ").append(way).append(": 20초 안에 연결 안 됨\n");
            return null;
        }
        if (err[0] != null) {
            try { sock.close(); } catch (IOException e) { /* 무시 */ }
            o.append("   ").append(way).append(": 실패 (").append(ms).append("ms) ").append(rootCause(err[0])).append('\n');
            return null;
        }
        o.append("   ").append(way).append(": 연결됨 (").append(ms).append("ms)\n");
        return sock;
    }

    private boolean elmOver(BluetoothSocket s, String via) {
        SppLink link = null;
        try {
            link = new SppLink(s);
            return elm(link, via);
        } catch (IOException e) {
            o.append("   통신 오류: ").append(e.getMessage()).append('\n');
            return result != null;
        } finally {
            if (link != null) link.close();
            else try { s.close(); } catch (IOException e) { /* 무시 */ }
        }
    }

    private boolean elm(Elm.Link link, String via) throws IOException {
        stage = "elm";
        connVia = via;
        Elm e = new Elm(link, new Elm.Log() {
            @Override public void line(String s) { elmLog.append(s).append('\n'); }
        });
        o.append('\n');
        if (clear) {
            result = e.clearCodes();
            Elm.clearReport(result, o);
        } else {
            result = e.run(150000);
            Elm.report(result, o);
        }
        stage = result.vehicleOk ? "ok" : (result.adapterOk ? "no-vehicle" : "no-elm");
        return true;
    }

    // ---- 페어링 (PIN 1234 → 0000, 또는 설정 파일 pin=) ----

    private boolean bond(final BluetoothDevice d) {
        List<String> pins = new ArrayList<String>();
        String p = conf.get("pin");
        if (p != null && p.matches("[0-9]{4,16}")) pins.add(p);
        if (!pins.contains("1234")) pins.add("1234");
        if (!pins.contains("0000")) pins.add("0000");
        final String[] cur = new String[1];
        final boolean[] gotRequest = new boolean[1];
        Broadcasts br = null;
        try {
            IntentFilter f = new IntentFilter(BluetoothDevice.ACTION_PAIRING_REQUEST);
            br = Broadcasts.register(f, new Broadcasts.Handler() {
                @Override public void onReceive(Intent it) {
                    BluetoothDevice x = it.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    if (x == null || !x.getAddress().equals(d.getAddress())) return;
                    gotRequest[0] = true;
                    int variant = it.getIntExtra(BluetoothDevice.EXTRA_PAIRING_VARIANT, -1);
                    if (variant == BluetoothDevice.PAIRING_VARIANT_PIN) d.setPin(cur[0].getBytes());
                    else if (variant == BluetoothDevice.PAIRING_VARIANT_PASSKEY_CONFIRMATION || variant == 3 /* CONSENT */) d.setPairingConfirmation(true);
                }
            });
        } catch (Throwable t) {
            o.append("   페어링 요청 받기 등록 실패(PIN 을 주기적으로 넣어 봅니다): ").append(rootCause(t)).append('\n');
        }
        try {
            for (String pin : pins) {
                cur[0] = pin;
                o.append("   페어링 시도 PIN ").append(pin).append(": ");
                if (!d.createBond()) { o.append("createBond 거부\n"); continue; }
                long end = System.currentTimeMillis() + 30000;
                boolean seenBonding = false;
                int bs = BluetoothDevice.BOND_NONE;
                while (System.currentTimeMillis() < end) {
                    bs = d.getBondState();
                    if (bs == BluetoothDevice.BOND_BONDED) break;
                    if (bs == BluetoothDevice.BOND_BONDING) {
                        seenBonding = true;
                        if (br == null) d.setPin(pin.getBytes());
                    } else if (seenBonding) break;
                    sleep(500);
                }
                o.append(bs == BluetoothDevice.BOND_BONDED ? "성공" : "실패")
                 .append(gotRequest[0] ? " (페어링 요청 받음)" : "").append('\n');
                if (bs == BluetoothDevice.BOND_BONDED) return true;
                sleep(1500);
            }
            return false;
        } finally {
            if (br != null) br.unregister();
        }
    }

    // ---- BLE ----

    private boolean gattSession(Found f) {
        stage = "gatt";
        GattLink link = new GattLink();
        try {
            link.open(f.dev, o);
            o.append("   BLE 연결됨\n");
            return elm(link, "BLE");
        } catch (Throwable t) {
            o.append("   BLE: ").append(rootCause(t)).append('\n');
            return result != null;
        } finally {
            if (link.services.length() > 0) o.append("   BLE 서비스 목록\n").append(link.services);
            link.close();
        }
    }

    // ---- 찾기 ----

    private void classicScan(long ms) {
        o.append("\n== 클래식 블루투스 검색 (최대 ").append(ms / 1000).append("초)\n");
        final int[] started = new int[1], finished = new int[1];
        Broadcasts br;
        try {
            IntentFilter f = new IntentFilter(BluetoothDevice.ACTION_FOUND);
            f.addAction(BluetoothDevice.ACTION_NAME_CHANGED);
            f.addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED);
            f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
            br = Broadcasts.register(f, new Broadcasts.Handler() {
                @Override public void onReceive(Intent it) {
                    String a = it.getAction();
                    if (BluetoothAdapter.ACTION_DISCOVERY_STARTED.equals(a)) { synchronized (started) { started[0]++; } return; }
                    if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(a)) { synchronized (finished) { finished[0]++; } return; }
                    BluetoothDevice d = it.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    if (d == null) return;
                    String n = it.getStringExtra(BluetoothDevice.EXTRA_NAME);
                    short rssi = it.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE);
                    synchronized (found) {
                        Found x = remember(d, n != null ? n : d.getName(), rssi);
                        x.classic = true;
                        BluetoothClass c = it.getParcelableExtra(BluetoothDevice.EXTRA_CLASS);
                        if (c != null) x.cls = c.getDeviceClass();
                    }
                }
            });
            o.append("방송 받기 등록: 성공\n");
        } catch (Throwable t) {
            o.append("방송 받기 등록 실패: ").append(rootCause(t)).append(" (검색 결과를 받을 수 없음)\n");
            return;
        }
        // 헤드유닛이 폰과 서비스 조회(SDP)를 하는 동안에는 검색이 줄만 서고 시작되지 않을 수 있습니다.
        // 시작 신호가 오는지 보고, 안 오거나 일찍 끝나면 남은 시간 안에서 다시 시도합니다.
        long end = System.currentTimeMillis() + ms;
        int tries = 0;
        try {
            while (System.currentTimeMillis() < end - 3000 && tries < 4) {
                tries++;
                int s0, f0;
                synchronized (started) { s0 = started[0]; }
                synchronized (finished) { f0 = finished[0]; }
                boolean ok = ad.startDiscovery();
                o.append("검색 시작 요청 ").append(tries).append(": ").append(ok ? "받아들여짐" : "거부됨").append('\n');
                if (!ok) { sleep(2000); continue; }
                long waitStart = System.currentTimeMillis() + 5000;
                boolean began = false;
                while (System.currentTimeMillis() < Math.min(waitStart, end)) {
                    synchronized (started) { if (started[0] > s0) { began = true; break; } }
                    sleep(200);
                }
                if (!began) {
                    o.append("  5초 안에 검색이 시작되지 않음 (다른 블루투스 작업에 막힌 것으로 보임)\n");
                    ad.cancelDiscovery();
                    sleep(1500);
                    continue;
                }
                o.append("  검색 시작됨\n");
                boolean done = false;
                while (System.currentTimeMillis() < end) {
                    synchronized (finished) { if (finished[0] > f0) { done = true; break; } }
                    sleep(200);
                }
                if (done) o.append("  검색 끝남\n");
                if (!done || hasClassicObd()) break;
            }
            ad.cancelDiscovery();
            sleep(500);
        } finally {
            br.unregister();
        }
        int n = 0;
        synchronized (found) {
            for (Found f : found.values()) if (f.classic && !f.bonded) { o.append("  ").append(describe(f)).append('\n'); n++; }
        }
        int st, fi;
        synchronized (started) { st = started[0]; }
        synchronized (finished) { fi = finished[0]; }
        o.append("찾은 기기 ").append(n).append("개 (검색 시작 신호 ").append(st).append("번, 끝 신호 ").append(fi).append("번)\n");
        if (st == 0) {
            o.append("  검색이 한 번도 실제로 시작되지 않았습니다. 폰 블루투스를 끄고 다시 실행하거나,\n");
            o.append("  palisade-obd.conf 에 mac=어댑터주소 를 적으면 검색 없이 바로 연결합니다.\n");
        }
    }

    private boolean hasClassicObd() {
        synchronized (found) {
            for (Found f : found.values()) if (f.classic && !f.bonded && Privacy.obdLike(f.name)) return true;
        }
        return false;
    }

    /** BLE(GATT) 서비스가 켜져 있는지. null = 알 수 없음. */
    private Boolean gattAvailable() {
        try {
            Method m = BluetoothAdapter.class.getDeclaredMethod("getBluetoothManager");
            m.setAccessible(true);
            Object mgr = m.invoke(ad);
            if (mgr == null) return null;
            Method g = Class.forName("android.bluetooth.IBluetoothManager").getMethod("getBluetoothGatt");
            return g.invoke(mgr) != null;
        } catch (Throwable t) {
            return null;
        }
    }

    private void leScan(long ms) {
        o.append("\n== BLE 검색 (").append(ms / 1000).append("초)\n");
        BluetoothAdapter.LeScanCallback cb = new BluetoothAdapter.LeScanCallback() {
            @Override public void onLeScan(BluetoothDevice d, int rssi, byte[] rec) {
                synchronized (found) {
                    String n = d.getName();
                    if (n == null) n = advName(rec);
                    Found x = remember(d, n, rssi);
                    x.le = true;
                }
            }
        };
        Boolean gatt = gattAvailable();
        if (Boolean.FALSE.equals(gatt)) {
            o.append("BLE(GATT) 서비스가 헤드유닛에서 꺼져 있습니다. BLE 전용 어댑터는 이 헤드유닛에서 쓸 수 없습니다 (클래식 SPP 어댑터 필요).\n");
            return;
        }
        boolean started;
        try {
            started = ad.startLeScan(cb);
        } catch (Throwable t) {
            o.append("BLE 검색 실패: ").append(rootCause(t)).append('\n');
            return;
        }
        o.append("BLE 검색 시작: ").append(started ? "예" : "아니오 (BLE 미지원이거나 스택이 거부)").append('\n');
        if (!started) return;
        sleep(ms);
        try { ad.stopLeScan(cb); } catch (Throwable t) { /* 무시 */ }
        int n = 0;
        synchronized (found) {
            for (Found f : found.values()) if (f.le) { o.append("  ").append(describe(f)).append('\n'); n++; }
        }
        o.append("찾은 BLE 기기 ").append(n).append("개\n");
    }

    static String advName(byte[] rec) {
        if (rec == null) return null;
        int i = 0;
        while (i < rec.length) {
            int len = rec[i] & 0xFF;
            if (len == 0 || i + len >= rec.length) break;
            int type = rec[i + 1] & 0xFF;
            if ((type == 0x09 || type == 0x08) && len > 1) {
                try { return new String(rec, i + 2, len - 1, "UTF-8"); } catch (Exception e) { return null; }
            }
            i += len + 1;
        }
        return null;
    }

    // ---- 도우미 ----

    /** "DEV\t주소\t이름\t표시(B 페어링됨, O OBD로 보임)\t신호" 줄들. 헤드유닛 화면에만 보여 주므로 주소를 가리지 않습니다. */
    private void scanList(int sec) {
        ad = BluetoothAdapter.getDefaultAdapter();
        if (ad == null || !ad.isEnabled()) {
            System.out.println("ERR 블루투스가 꺼져 있습니다");
            return;
        }
        for (BluetoothDevice d : ad.getBondedDevices()) remember(d, d.getName(), 0).bonded = true;
        classicScan(Math.max(5, Math.min(sec, 30)) * 1000L);
        synchronized (found) {
            for (Found f : found.values()) {
                String n = f.name == null ? "" : f.name.replace('\t', ' ').replace('\n', ' ');
                System.out.println("DEV\t" + f.dev.getAddress() + "\t" + n + "\t" + (f.bonded ? "B" : "")
                        + (Privacy.obdLike(f.name) ? "O" : "") + "\t" + (f.rssi == 0 ? "" : String.valueOf(f.rssi)));
            }
        }
        System.out.println("END");
    }

    private Found remember(BluetoothDevice d, String name, int rssi) {
        Found f = found.get(d.getAddress());
        if (f == null) { f = new Found(); f.dev = d; found.put(d.getAddress(), f); }
        if (name != null && !name.isEmpty()) f.name = name;
        if (rssi != 0 && rssi != Short.MIN_VALUE) f.rssi = rssi;
        if (f.cls < 0) {
            try { BluetoothClass c = d.getBluetoothClass(); if (c != null) f.cls = c.getDeviceClass(); } catch (Throwable t) { /* 무시 */ }
        }
        return f;
    }

    private static String describe(Found f) {
        StringBuilder sb = new StringBuilder();
        sb.append(Privacy.name(f.name)).append("  ").append(Privacy.mac(f.dev.getAddress()));
        sb.append("  종류 ").append(typeName(f));
        if (f.cls >= 0) sb.append("  기기분류 ").append(className(f.cls));
        if (f.rssi != 0) sb.append("  신호 ").append(f.rssi).append("dBm");
        if (Privacy.obdLike(f.name)) sb.append("  <- OBD 후보");
        return sb.toString();
    }

    private static String uuids(BluetoothDevice d) {
        try {
            ParcelUuid[] u = d.getUuids();
            if (u == null) return "";
            boolean spp = false;
            for (ParcelUuid x : u) if (SPP.equals(x.getUuid())) spp = true;
            return "  서비스 " + u.length + "개" + (spp ? " (SPP 있음)" : "");
        } catch (Throwable t) { return ""; }
    }

    private static int deviceType(BluetoothDevice d) {
        try { return d.getType(); } catch (Throwable t) { return 0; }
    }

    private static String typeName(Found f) {
        switch (deviceType(f.dev)) {
            case 1: return "클래식";
            case 2: return "BLE";
            case 3: return "클래식+BLE";
            default: return f.le ? "BLE?" : "알 수 없음";
        }
    }

    private static String className(int cls) {
        switch (cls & 0x1F00) {
            case 0x0200: return "폰";
            case 0x0100: return "컴퓨터";
            case 0x0400: return "오디오";
            case 0x0500: return "주변기기";
            case 0x1F00: return "미분류";
            case 0x0000: return "기타";
            default: return String.format(Locale.US, "0x%04X", cls & 0x1F00);
        }
    }

    private static String stateName(int s) {
        switch (s) {
            case BluetoothAdapter.STATE_ON: return "켜짐";
            case BluetoothAdapter.STATE_OFF: return "꺼짐";
            case BluetoothAdapter.STATE_TURNING_ON: return "켜는 중";
            case BluetoothAdapter.STATE_TURNING_OFF: return "끄는 중";
            default: return "?";
        }
    }

    private String conclusion() {
        if ("ok".equals(stage) && clear) {
            String oc = result.clearOutcome;
            if (oc.equals("done")) return "고장코드를 지웠습니다. 지우기 전 저장 코드 " + Elm.count(result.dtcStored) + "개, 지운 뒤 " + Elm.count(result.afterStored) + "개.";
            if (oc.equals("no-answer")) return "지우기 명령을 보냈지만 ECU 확인 응답이 없었습니다. 지운 뒤 저장 코드 " + Elm.count(result.afterStored) + "개.";
            return "지우지 않았습니다: " + oc.replace("refused:", "");
        }
        if ("ok".equals(stage)) {
            return "성공: 헤드유닛 ↔ OBD 어댑터(" + connVia + ") ↔ 차량 연결 확인. 지원 PID " + result.supported.size()
                + "개, 값이 온 PID " + result.values.size() + "개, 저장된 고장코드 " + Elm.count(result.dtcStored) + "개.";
        }
        if ("no-vehicle".equals(stage)) return "어댑터까지는 연결됐지만 차량이 답하지 않았습니다 (" + result.vehicleError + "). 시동을 켠 상태에서 다시 실행해 주세요.";
        if ("no-elm".equals(stage)) return "블루투스 연결은 됐지만 ELM327 명령에 답이 없습니다.";
        if ("no-obd".equals(stage)) return "OBD 어댑터를 찾지 못했습니다.";
        if ("connect-failed".equals(stage)) return "OBD 어댑터를 찾았지만 블루투스 연결이 모두 실패했습니다. 위 '연결 시도' 의 오류를 보내 주세요.";
        if ("bt-off".equals(stage)) return "헤드유닛 블루투스가 꺼져 있습니다.";
        if ("no-adapter".equals(stage)) return "헤드유닛에서 표준 블루투스 API 를 쓸 수 없습니다.";
        return "중간에 멈춤: " + stage;
    }

    private String confSummary() {
        StringBuilder sb = new StringBuilder();
        for (String k : new String[] { "mac", "pin", "scan", "ble", "pair" }) {
            String v = conf.get(k);
            if (v == null) continue;
            if (k.equals("mac")) v = Privacy.mac(v);
            if (k.equals("pin")) v = "(있음)";
            sb.append(k).append('=').append(v).append(' ');
        }
        return sb.length() == 0 ? "기본값" : sb.toString().trim();
    }

    private void readConf(String path) {
        if (path == null || path.equals("-")) return;
        File f = new File(path);
        if (!f.isFile()) return;
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            try {
                String l;
                while ((l = r.readLine()) != null) {
                    l = l.trim();
                    int i = l.indexOf('=');
                    if (l.startsWith("#") || i <= 0) continue;
                    conf.put(l.substring(0, i).trim().toLowerCase(Locale.US), l.substring(i + 1).trim());
                }
            } finally { r.close(); }
        } catch (IOException e) { /* 설정 없이 진행 */ }
    }

    private static void write(File f, String s) throws IOException {
        Writer w = new OutputStreamWriter(new FileOutputStream(f), "UTF-8");
        try { w.write(s); } finally { w.close(); }
    }

    private static String rootCause(Throwable t) {
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        String m = t.getMessage();
        String c = m == null ? null : Privacy.line(m);
        return t.getClass().getSimpleName() + (c == null ? "" : ": " + c);
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { /* 무시 */ }
    }
}
