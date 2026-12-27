package com.palisade.aawidget.collector;

import android.os.IBinder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/**
 * 안드로이드 오토 상태 창용 차량값 수집기 (읽기 전용, root, app_process).
 *
 * 2026-12-02 실차 결과 파일(vstatus 0.1.3 주행 중, 0.1.5 주차)에서 값이 실제로 들어온
 * 인자 없는 조회 메서드만 정해 두고 1초마다 읽습니다. 설정을 바꾸는 메서드는 목록에 없습니다.
 *
 * 결과는 한 줄짜리 key=value 텍스트로 127.0.0.1:47820 과
 * /data/local/tmp/palisade-aawidget/state.txt 에 내보냅니다.
 */
public class Main {

    static final String VERSION = "1.5.1";
    static final int DIAG_PORT = 47821;
    static final int EVENT_PORT = 47822; // 설정 화면의 "이벤트 기록": 순정 서비스 알림을 3분 동안 기록
    static final int PORT = 47820;
    static final int CLIMATE_PORT = 47824; // 설정 화면의 "열선·통풍 조사": 함수 목록과 관련 시스템 파일을 USB 로 (읽기 전용)
    static final int OBD_ADAPTER_PORT = 47827; // 설정 화면의 "어댑터 검색·주소": scan / mac=주소 / ? 한 줄
    static final int OBD_SLEEP_PORT = 47826; // 설정 화면의 "시동 끄면 어댑터 절전 (시험)": 한 줄 1/0/? 를 받아 표시 파일을 만들거나 지움
    /** ObdLive.DISABLED 와 같은 파일 (호스트 테스트는 ObdLive 없이 Main 을 컴파일합니다). */
    static final File OBD_DISABLED = new File("/data/local/tmp/palisade-obd/disabled");
    /** 엔진 종류 "가솔린" 표시 파일 (1.0.5). OBD 실시간 읽기(obd Live.GAS)가 봅니다. */
    static final File OBD_GAS = new File("/data/local/tmp/palisade-obd/gasoline");
    static final File OBD_EV = new File("/data/local/tmp/palisade-obd/ev");
    static final int OBD_CLEAR_PORT = 47825; // 설정 화면의 "고장코드 지우기": run.sh clear (사용자가 확인창에서 직접 누를 때만)
    static final int OBD_PORT = 47823; // 설정 화면의 "OBD 점검": 같은 패키지의 OBD 점검기(obd/bin/run.sh)를 root 로 실행
    static final int BRIDGE_PORT = 47828;    // 1.1.0 차량상태 API 브리지: vstatus.json 과 같은 JSON 을 소켓으로도 제공
    static final String STATE_DIR = "/data/local/tmp/palisade-aawidget";
    /** 1.0.9 차량상태 API 브리지: 모든 값을 공유 JSON 으로 내보내는 폴더 (다른 NEMESIS 앱이 읽음). */
    static final String BRIDGE_DIR = "/data/local/tmp/nemesis";

    static final String HSCAN = "tm_hscan_service";
    static final String BCM = "com.hkmc.micom.bcm";
    static final String SYSTEM = "com.hkmc.micom.system";
    static final String PGS = "com.hkmc.micom.pgs";
    static final String TMU = "com.hkmc.micom.tmu";

    /** {출력 키, 서비스, 메서드}. 모두 인자 없는 get/is 메서드입니다. */
    static final String[][] READS = {
            {"bat12v", HSCAN, "getBatSoc"},                     // 12V 충전률 % (67~68 확인)
            {"range", HSCAN, "getDistanceEmptyInfo"},           // 주행가능거리 km (212, 198 확인)
            {"fuelLvl", HSCAN, "getFuelDispLvl"},               // 연료 게이지 단계 (13)
            {"lowFuel", HSCAN, "getLowFuelWarn"},               // 저연료 경고 (0)
            {"washer", HSCAN, "getWasherFluidStatus"},          // 워셔액 (0)
            {"outC", HSCAN, "getTemperatureC"},                 // 에어컨 설정 온도 °C (실차 확인: 외기온 아님)
            {"acSet", HSCAN, "getSettingAirConTemperature"},    // 에어컨 설정 단계 (14° + 0.5° × 값)
            {"acOn", HSCAN, "getAirConOnOffStatus"},            // 에어컨: 2 = 꺼짐 (사용자 확인), 그 밖 = 켜짐
            {"drvBelt", HSCAN, "getDrvStBltSwSta"},             // 운전석 벨트 (주행 1, 주차 0)
            {"speed", BCM, "getSpeed_KMHUnit"},                 // 속도 km/h (92.0, 0.0)
            {"ign", BCM, "getIGNStatus"},
            {"screen", "power", "isScreenOn"},                  // 화면 켜짐 (시동 꺼짐 판단: ACC 에서 화면을 쓰는 중이면 손 떼지 않음)
            {"drvSeatOpt", BCM, "getDrvSeatHeatOption"},
            {"drvSeat", BCM, "getDrvSeatHeatState"},
            {"astSeatOpt", BCM, "getAstSeatHeatOption"},
            {"astSeat", BCM, "getAstSeatHeatState"},
            {"wFl", BCM, "getDrvWdwOpenState"},                 // 0 닫힘, 1 열림, 3 값 없음
            {"wFr", BCM, "getAstWdwOpenState"},
            {"wRl", BCM, "getRLWdwOpenState"},
            {"wRr", BCM, "getRRWdwOpenState"},
            {"sunroof", BCM, "getSunRoofOpnSta"},               // 0·3 = 닫힘 (실차), 1 = 열림
            {"epb", BCM, "getEpbStatus"},                       // 주차브레이크: 주행 1, 주차 2 (2 = 체결)
            // 기어: 단수는 읽히지 않습니다(getGearPosition 은 늘 0). P·R·N 만 있고, 셋 다 아니면 D 로 봅니다.
            {"pgsP", PGS, "getGearPStatus"},                    // true = P
            {"pgsR", PGS, "isReverseStatus"},                   // true = R
            {"pgsN", PGS, "isGearNState"},                      // true = N
            {"park", SYSTEM, "getGearPStatus"},                 // 1 = P (주차 1, 주행 0)
            // 누적주행거리: 인자 없는 getOdometer/getTotalMilege 는 0 이었습니다. 계기판 값은
            // getOdometer(byte 0) 에 있는 것으로 봅니다 (Gen5WLauncher 0.5.0 이 같은 호출을 씁니다).
            {"odo", HSCAN, "getOdometer", "byte0"},
            // 추가 항목 (설정에서 켜야 보임). 모두 실차 결과에서 값이 바뀌는 것을 확인한 조회 메서드.
            {"runTime", HSCAN, "getEngineRunningTime"},         // 이번 시동 후 초 (1711 → 2602, 15분 차이와 일치)
            {"driveTime", HSCAN, "getCarInfoEnginDriveTime"},   // 그중 움직인 시간 초 (1439 → 2282)
            {"idleTime", HSCAN, "getCarInfoEnginIdleTime"},     // 공회전 초 (272 → 320)
            {"accel", HSCAN, "getAccelPdlVal"},                 // 가속 페달 % (23.0)
            {"steer", HSCAN, "getSasAngleVal"},                 // 조향각 ° (-5.0)
            {"longAcc", HSCAN, "getLongAccelVal"},              // 앞뒤 가속도 g 추정
            {"asstBelt", HSCAN, "getAsstStBltSwSta"},
            {"rlSeatOpt", BCM, "getRLSeatHeatOption"},
            {"rlSeat", BCM, "getRLSeatHeatState"},
            {"rrSeatOpt", BCM, "getRRSeatHeatOption"},
            {"rrSeat", BCM, "getRRSeatHeatState"},
            // 1.0.3: 순정 공조 음성 조회 getVRClimateStatus(번호). BCM 시트 조회가 이 차에서 늘 0 이라
            // 시트 열선·통풍이 어느 번호에 있는지 찾으려고 읽습니다 (조회만). 2026-12-07 조사에서 값이 있던 번호들.
            {"vr5", "com.hkmc.micom.datc", "getVRClimateStatus", "int:5"},
            {"vr6", "com.hkmc.micom.datc", "getVRClimateStatus", "int:6"},
            {"vr7", "com.hkmc.micom.datc", "getVRClimateStatus", "int:7"},
            {"vr8", "com.hkmc.micom.datc", "getVRClimateStatus", "int:8"},
            {"vr9", "com.hkmc.micom.datc", "getVRClimateStatus", "int:9"},
            {"vr10", "com.hkmc.micom.datc", "getVRClimateStatus", "int:10"},
            {"vr11", "com.hkmc.micom.datc", "getVRClimateStatus", "int:11"},
            {"vr12", "com.hkmc.micom.datc", "getVRClimateStatus", "int:12"},
            {"vr13", "com.hkmc.micom.datc", "getVRClimateStatus", "int:13"},
            {"vr22", "com.hkmc.micom.datc", "getVRClimateStatus", "int:22"},
            {"vr41", "com.hkmc.micom.datc", "getVRClimateStatus", "int:41"},
            {"vr42", "com.hkmc.micom.datc", "getVRClimateStatus", "int:42"},
            {"vr43", "com.hkmc.micom.datc", "getVRClimateStatus", "int:43"},
            {"seatWarmUsm", "com.hkmc.micom.usm", "getConvenience_SeatWarmer"},
            // 아래 둘은 누적거리처럼 (byte) 0 을 넘기는 조회 메서드. 이 차에서 값이 나오는지 미확인.
            {"startOdo", HSCAN, "getStartOdometer", "byte0"},   // 시동 걸 때 누적거리 → 이번 주행 거리
            {"curEco", HSCAN, "getCurrentFuelEconomy", "byte0"},// 연비 (km/L)
            // 요소수: 잔량 % 가 아니라 경고 단계로 봅니다 (세 기록 모두 0 = 정상). 0 이 아니면 경고만 띄웁니다.
            {"urea", TMU, "getUrealTankInfo"}, // 1.2.5: 순정 ITMUService 는 인자 없는 getUrealTankInfo()B (byte 인자로 찾아 늘 실패했음)
            // 계기판 조사 0.1.1 (2026-12-03): 바퀴별 공기압 '경고' 칸 (kPa 아님, 정상 차에서 넷 다 0), 마모 경고, 엔진오일 경고 (0).
            {"tpFl", HSCAN, "getFrontLeftTirePressureStatus"},
            {"tpFr", HSCAN, "getFrontRightTirePressureStatus"},
            {"tpRl", HSCAN, "getRearLeftTirePressureStatus"},
            {"tpRr", HSCAN, "getRearRightTirePressureStatus"},
            {"tread", HSCAN, "getTread_Warn"},
            // 1.2.5: 헤드유닛이 CAN 으로 직접 받는 TPMS 값 (순정 ITM_HSCANService getTpmsPress()[I·getTpmsTemp()[I·getTpmsType()I).
            // OBD 7A0·770·7DF 가 모두 답하지 않는 차(가솔린 LX2 로그)에서 쓸 후보입니다. 단위·바퀴 순서는 실차 확인 전이라 원래 값만 남깁니다.
            {"huTpP", HSCAN, "getTpmsPress"},
            {"huTpT", HSCAN, "getTpmsTemp"},
            {"huTpType", HSCAN, "getTpmsType"},
            {"huTpWp", HSCAN, "getTpmsWP"},
            {"engOil", HSCAN, "getEngineOilStatus"},
            // 드라이브 모드 (0.3.8, 값 풀이는 실차 확인 전). 주차 중 기록: getTerrainMode 15 -> 0,
            // getIndividualDriveMode 의 mCurrentDrviceMode 15 (15 = 값 없음으로 봅니다).
            {"terrain", SYSTEM, "getTerrainMode"},
            {"dmCur", SYSTEM, "getIndividualDriveMode", "field:mCurrentDrviceMode"},
            {"dmType", SYSTEM, "getIndividualDriveMode", "field:mDriveModeType"},
    };

    static class Read {
        String key, service, method;
        boolean byteArg; // 인자로 (byte) 0 하나를 넘기는 조회 메서드
        Integer intArg;  // 인자로 int 하나를 넘기는 조회 메서드 (번호로 고르는 조회)
        String field;    // 돌려받은 객체에서 이 필드만 씁니다
        Method m;
        Object target;
        boolean dead;
        long deadAt; // 1.4.7: 시간 초과로 멈춘 때. 5초 뒤 다시 시도합니다.
        String value;
    }

    static final List<Read> reads = new ArrayList<Read>();

    /**
     * 1.0.3 시트 열선·통풍 값 찾기: 순정 공조 조회 getVRClimateStatus(0~63)·getClimateInfo(0~63) 을 2초마다 읽고,
     * 처음 읽은 값과 달라진 번호만 "chg" 로 내보냅니다 (조회만). 열선·통풍을 켜면 어느 번호가 바뀌는지 보입니다.
     */
    static final List<Read> scan = new ArrayList<Read>();
    static final Map<String, String> scanBase = new HashMap<String, String>();
    static volatile String scanChg = "";

    static void scanLoop() {
        while (true) {
            try {
                Thread.sleep(2000);
                if (parked || scan.isEmpty()) {
                    if (parked) {
                        scanBase.clear();
                        scanChg = "";
                    }
                    continue;
                }
                StringBuilder sb = new StringBuilder();
                for (Read r : new ArrayList<Read>(scan)) {
                    if (r.m == null || r.dead) continue;
                    pollRead(r);
                    if (r.value == null) continue;
                    String b = scanBase.get(r.key);
                    if (b == null) {
                        scanBase.put(r.key, r.value);
                    } else if (!b.equals(r.value)) {
                        if (sb.length() > 0) sb.append('|');
                        sb.append(r.key).append(' ').append(b).append('>').append(r.value);
                    }
                }
                scanChg = sb.toString();
            } catch (Throwable ignored) {
            }
        }
    }
    static volatile String latest = "";
    /** 1.1.0 브리지 소켓이 내보내는 최신 JSON (writeBridge 가 갱신). */
    static volatile String bridgeJson = "{\"source\":\"palisade.aawidget\",\"schema\":1,\"keys\":0}";
    static volatile long lastClient = 0;
    /** 시동이 꺼져 손을 뗀 상태 (park). */
    static volatile boolean parked;
    static final long PARK_AFTER_MS = 10000L;
    static final long PARK_POLL_MS = 3000L;
    /** 위젯이 읽는 동안의 조회 주기 (1.0.3: 1초 → 0.5초, 사용자 요청). */
    static final long ACTIVE_POLL_MS = 500L;
    /** 1.0.3: 빨리 바뀌는 값만 0.2초마다 읽습니다. 나머지는 세 번에 한 번 (0.6초). */
    static final long FAST_POLL_MS = 200L;
    static final java.util.Set<String> FAST = new java.util.HashSet<String>(java.util.Arrays.asList(
            "speed", "pgsP", "pgsR", "pgsN", "park", "accel", "steer", "longAcc",
            "dmCur")); // 1.3.5: 드라이브 모드도 0.2초마다 (0.6초 → 0.2초, 형 "반응이 느려")

    static boolean fastUnbound() {
        for (Read r : reads) if (FAST.contains(r.key) && (r.m == null || r.target == null || r.dead)) return true;
        return false;
    }

    static void pollFast() {
        for (Read r : reads) if (FAST.contains(r.key)) pollRead(r);
    }
    /** 드라이브 모드 마지막 정상 값 (getIndividualDriveMode 가 가끔 15·빈 값을 줘서 표시가 깜빡이던 것, 1.0.3). */
    static String lastDm, lastTerrain;

    static void holdDriveMode() {
        for (Read r : reads) {
            if (r.key.equals("dmCur")) {
                if (okMode(r.value)) lastDm = r.value;
                else if (lastDm != null) r.value = lastDm;
            } else if (r.key.equals("terrain")) {
                if (okMode(r.value)) lastTerrain = r.value;
                else if (lastTerrain != null) r.value = lastTerrain;
            }
        }
    }

    /*
     * 1.2.5: 표시할 드라이브 모드 하나 (dm). BCM 알림(dmBcm)과 조회값(dmCur) 중 **가장 최근에 바뀐 쪽**을 씁니다.
     * 예전에는 BCM 알림을 무조건 먼저 써서, 알림이 오지 않은 모드 변경은 옛 모드가 그대로 남거나
     * 알림이 -1 을 주면 표시가 사라졌습니다 (형 실차: "모드를 바꿔도 들어왔다 안 들어왔다").
     */
    static String dmLast, dmBcmSeen, dmCurSeen, dmEvSeen;
    /** 1.4.8: 시동이 켜진 뒤 첫 조회값을 기준으로 잡을 차례인지, 순정 알림을 무시하는 시각. */
    static boolean dmNeedBase = true;
    static long dmQuietUntil = System.currentTimeMillis() + 15000L;

    static void dmIgnOn(long now) {
        dmNeedBase = true;
        dmQuietUntil = now + 15000L;
    }

    /** 1.3.7: the stock drive-mode notification wakes the loop at once instead of waiting for the next tick. */
    static final Object KICK = new Object();
    static volatile boolean kicked;

    static void kick() {
        synchronized (KICK) {
            kicked = true;
            KICK.notifyAll();
        }
    }

    /** 1.4.7: 마지막 드라이브 모드를 파일에 남겨, 헤드유닛이 다시 켜진 직후 조회값이 15(값 없음)여도 바로 보여 줍니다. */
    static final File DM_FILE = new File(STATE_DIR, "dm.txt");
    static String dmSaved;
    static boolean dmLoaded;

    static void loadDriveMode() {
        if (dmLoaded) return;
        dmLoaded = true;
        try {
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(DM_FILE));
            String v = br.readLine();
            br.close();
            if (okMode(v)) {
                dmSaved = v.trim();
                if (dmLast == null) dmLast = dmSaved;
            }
        } catch (Throwable ignored) {
        }
    }

    static void saveDriveMode(String v) {
        if (!okMode(v) || v.equals(dmSaved)) return;
        dmSaved = v;
        try {
            java.io.FileWriter w = new java.io.FileWriter(DM_FILE);
            w.write(v + "\n");
            w.close();
        } catch (Throwable ignored) {
        }
    }

    static String driveModeNow() {
        loadDriveMode();
        String cur = null, bcm = null, ev = null;
        for (Read r : reads) if (r.key.equals("dmCur")) cur = r.value;
        try {
            Object m = Class.forName("com.palisade.aawidget.collector.Live").getDeclaredField("values").get(null);
            Object v = ((java.util.Map<?, ?>) m).get("dmBcm");
            bcm = v == null ? null : String.valueOf(v);
            Object e = ((java.util.Map<?, ?>) m).get("dmEv");
            ev = e == null ? null : String.valueOf(e);
        } catch (Throwable ignored) {
        }
        // 1.2.5: 순정 드라이브 모드 알림(onIndividualDriveModeChanged)이 바뀌면 그 값을 가장 최근 값으로 씁니다.
        if (okMode(ev) && !ev.trim().equals(dmEvSeen)) {
            dmEvSeen = ev.trim();
            // 1.4.8: 시동 직후 15초 동안 오는 알림은 순정 초기값이라 쓰지 않습니다 (형: "시동 끄기 전 마지막 상태로 유지").
            if (System.currentTimeMillis() >= dmQuietUntil || dmLast == null) dmLast = dmEvSeen;
            System.err.println("aawidget: drive mode event " + dmEvSeen + " at " + System.currentTimeMillis());
        }
        // 1.3.5: BCM 알림(dmBcm)은 번호 체계가 다릅니다 (순정 BCMConstants.DriveMode: 1 NORMAL, 2 SPORT, 3 ECO, 4 SNOW).
        //   위젯 이름표는 getIndividualDriveMode 체계(0 컴포트, 1 스포츠, 2 에코, 5 스마트)라, 섞으면 스포츠로 바꿨는데
        //   에코로 뜨는 식으로 틀렸습니다 (형: "될 때도 있고 안 될 때도 있고"). 같은 체계인 조회값과 순정 알림(dmEv)만 씁니다.
        String dm = pickDriveMode(cur, null);
        saveDriveMode(dm);
        return dm;
    }

    static String pickDriveMode(String cur, String bcm) {
        if (okMode(bcm) && !bcm.trim().equals(dmBcmSeen)) {
            dmBcmSeen = bcm.trim();
            dmLast = dmBcmSeen;
        }
        if (okMode(cur) && dmNeedBase) {
            // 1.4.8: 시동 뒤 첫 조회값은 기준으로만 둡니다. 순정 서비스가 시동 직후엔 실제 모드가 아닌 초기값을 줘서
            //   1.4.7 은 기억해 둔 모드를 그 값으로 덮어썼습니다. 다이얼을 돌려 값이 바뀌면 그때부터 씁니다.
            dmNeedBase = false;
            dmCurSeen = cur.trim();
            if (dmLast == null) dmLast = dmCurSeen;
            System.err.println("aawidget: drive mode base " + dmCurSeen + " (showing " + dmLast + ")");
        } else if (okMode(cur) && !cur.trim().equals(dmCurSeen)) {
            dmCurSeen = cur.trim();
            dmLast = dmCurSeen;
            System.err.println("aawidget: drive mode read " + dmCurSeen + " at " + System.currentTimeMillis());
        }
        return dmLast;
    }

    static boolean okMode(String v) {
        try {
            int x = Integer.parseInt(v.trim());
            return x >= 0 && x < 15;
        } catch (Throwable t) {
            return false;
        }
    }
    static ExecutorService worker = newWorker();

    static ExecutorService newWorker() {
        return Executors.newSingleThreadExecutor(new ThreadFactory() {
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "aawidget-call");
                t.setDaemon(true);
                return t;
            }
        });
    }

    public static void main(String[] args) {
        try {
            new File(STATE_DIR).mkdirs();
            Runtime.getRuntime().exec(new String[]{"chmod", "755", STATE_DIR}).waitFor();
            ReportLog.install(new File(STATE_DIR, "report.log"));
            System.err.println("aawidget: collector start " + VERSION);
            bind();
            if (args.length > 0 && "once".equals(args[0])) {
                pollOnce();
                System.out.println(format(System.currentTimeMillis()));
                System.exit(0);
            }
            Thread server = new Thread(new Runnable() {
                public void run() {
                    serve();
                }
            }, "aawidget-server");
            server.setDaemon(true);
            server.start();
            Thread bridge = new Thread(new Runnable() {
                public void run() {
                    bridgeServe();
                }
            }, "aawidget-bridge");
            bridge.setDaemon(true);
            bridge.start();
            Thread diag = new Thread(new Runnable() {
                public void run() {
                    serveDiag();
                }
            }, "aawidget-diag");
            diag.setDaemon(true);
            diag.start();
            Thread ev = new Thread(new Runnable() {
                public void run() {
                    serveEvents();
                }
            }, "aawidget-events");
            ev.setDaemon(true);
            ev.start();
            Thread sc = new Thread(new Runnable() {
                public void run() {
                    scanLoop();
                }
            }, "aawidget-climatescan");
            sc.setDaemon(true);
            sc.start();
            Thread ob = new Thread(new Runnable() {
                public void run() {
                    serveObdCheck();
                }
            }, "aawidget-obdcheck");
            ob.setDaemon(true);
            ob.start();
            Thread oc = new Thread(new Runnable() {
                public void run() {
                    serveObd(OBD_CLEAR_PORT, "clear");
                }
            }, "aawidget-obdclear");
            oc.setDaemon(true);
            oc.start();
            Thread os = new Thread(new Runnable() {
                public void run() {
                    serveObdSleep();
                }
            }, "aawidget-obdsleep");
            os.setDaemon(true);
            os.start();
            Thread oa = new Thread(new Runnable() {
                public void run() {
                    serveObdAdapter();
                }
            }, "aawidget-obdadapter");
            oa.setDaemon(true);
            oa.start();
            Thread cl = new Thread(new Runnable() {
                public void run() {
                    serveClimateScan();
                }
            }, "aawidget-climate");
            cl.setDaemon(true);
            cl.start();
            // 1.5.1: 공조 조작 (위젯에서 누를 때만 한 번 보냄)
            Thread cc = new Thread(new Runnable() {
                public void run() {
                    ClimateControl.serve();
                }
            }, "aawidget-climatectl");
            cc.setDaemon(true);
            cc.start();
            // 1.3.4: 순정 전체 신호(AllSignals)와 차량 제어(VehicleControl)는 형 요청으로 더 이상 시작하지 않습니다.
            int tick = 0;
            long offSince = 0;
            while (true) {
                long now = System.currentTimeMillis();
                if (parked) {
                    // 시동이 꺼진 동안: 시동·화면 상태만 10초마다 읽습니다. 켜지면 바로 다시 붙습니다.
                    pollKey("ign");
                    pollKey("screen");
                    try {
                        Class.forName("com.palisade.aawidget.collector.ObdLive").getDeclaredMethod("parkedTick", long.class).invoke(null, now);
                    } catch (Throwable ignored) {
                    }
                    if (!offNow()) {
                        parked = false;
                        offSince = 0;
                        for (Read r : reads) r.dead = false; // 1.4.7: 시동 켜지면 모든 조회 다시 시도
                        dmIgnOn(System.currentTimeMillis()); // 1.4.8: 시동 끄기 전 모드 유지
                        System.err.println("aawidget: ignition on, resuming");
                        tick = 0;
                        continue;
                    }
                    latest = "v=" + VERSION + ";t=" + now + ";ign=false;parked=1";
                    writeState(latest);
                    Thread.sleep(PARK_POLL_MS);
                    continue;
                }
                // 1.4.4: 순정 서비스 알림 연결은 끊기면 바로(linkToDeath) 다시 붙고, 2초마다도 확인합니다.
                // 조회 메서드 전체 다시 찾기는 1분마다. (예전엔 300번 돌 때마다라 최대 25분 끊겼습니다.)
                if (tick == 0 || now - lastBind >= 60000L) {
                    lastBind = now;
                    lastLive = now;
                    rebindLive = false;
                    bind();
                } else if (rebindLive || now - lastLive >= 2000L) {
                    lastLive = now;
                    // 1.4.7: 드라이브 모드 등 빠른 조회가 끊겨 있으면 1분 기다리지 않고 5초 안에 다시 찾습니다.
                    if (now - lastBindReads >= 5000L && fastUnbound()) {
                        lastBindReads = now;
                        bindReads();
                    }
                    rebindLive = false;
                    try {
                        Class.forName("com.palisade.aawidget.collector.Live").getDeclaredMethod("ensure").invoke(null);
                    } catch (Throwable ignored) {
                    }
                }
                // 1.0.3: 속도·기어·페달·조향은 0.2초마다, 나머지는 0.6초마다 (사용자 요청)
                boolean kicked = Main.kicked;
                Main.kicked = false;
                if (tick % 3 == 0 && !kicked) pollOnce();
                else pollFast();
                holdDriveMode();
                if (offNow()) {
                    if (offSince == 0) offSince = now;
                    if (now - offSince >= PARK_AFTER_MS) {
                        park();
                        continue;
                    }
                } else {
                    offSince = 0;
                }
                latest = format(now);
                writeState(latest);
                ReportLog.obd(latest);
                tick++;
                // 상태 창이 30초 넘게 안 읽으면(안드로이드 오토를 안 쓰는 중) 천천히 읽습니다.
                boolean idle = System.currentTimeMillis() - lastClient > 30000L;
                synchronized (KICK) {
                    if (!Main.kicked) KICK.wait(idle ? 1000 : FAST_POLL_MS);
                }
            }
        } catch (Throwable t) {
            System.err.println("aawidget: " + t);
            t.printStackTrace();
        }
        System.exit(1); // NEMESIS 서비스(mode=restart)가 다시 띄웁니다.
    }

    /** 각 서비스에 붙고 메서드를 찾습니다. 없는 것은 건너뜁니다. */
    static void bind() {
        try { // 알림으로만 오는 값 (Live). 안드로이드 클래스를 써서 PC 시험에서는 없습니다.
            Class.forName("com.palisade.aawidget.collector.Live").getDeclaredMethod("ensure").invoke(null);
        } catch (Throwable ignored) {
        }
        try { // 블루투스 OBD 어댑터 현재값 (ObdLive). 안드로이드 클래스를 써서 PC 시험에서는 없습니다.
            Class.forName("com.palisade.aawidget.collector.ObdLive").getDeclaredMethod("ensure").invoke(null);
        } catch (Throwable ignored) {
        }
        try { // 순정 내비 단속 카메라·구간단속 (NaviLive, logcat 의 ClusterService 줄을 읽기만 함)
            Class.forName("com.palisade.aawidget.collector.NaviLive").getDeclaredMethod("ensure").invoke(null);
        } catch (Throwable ignored) {
        }
        try { // 1.5.0: 헤드유닛 hscan_mux CAN 직접 읽기 (CanLive). 요소수·DPF·주행거리 등.
            Class.forName("com.palisade.aawidget.collector.CanLive").getDeclaredMethod("ensure").invoke(null);
        } catch (Throwable ignored) {
        }
        bindReads();
    }

    /** 조회 메서드만 찾습니다 (알림 등록 없음). */
    static void bindReads() {
        Map<String, Object> proxies = new HashMap<String, Object>();
        Map<String, Class<?>> ifaces = new HashMap<String, Class<?>>();
        if (reads.isEmpty()) {
            for (String[] r : READS) {
                Read x = new Read();
                x.key = r[0];
                x.service = r[1];
                x.method = r[2];
                x.byteArg = r.length > 3 && "byte0".equals(r[3]);
                x.field = r.length > 3 && r[3].startsWith("field:") ? r[3].substring(6) : null;
                x.intArg = r.length > 3 && r[3].startsWith("int:") ? Integer.valueOf(r[3].substring(4)) : null;
                reads.add(x);
            }
        }
        if (scan.isEmpty()) {
            for (int i = 0; i < 64; i++) {
                for (String[] g : new String[][]{{"vr", "getVRClimateStatus"}, {"ci", "getClimateInfo"}}) {
                    Read x = new Read();
                    x.key = g[0] + i;
                    x.service = "com.hkmc.micom.datc";
                    x.method = g[1];
                    x.intArg = i;
                    scan.add(x);
                }
            }
        }
        List<Read> all = new ArrayList<Read>(reads);
        all.addAll(scan);
        for (Read r : all) {
            if (r.m != null && r.target != null && !r.dead) continue;
            try {
                if (!proxies.containsKey(r.service)) {
                    IBinder b = getService(r.service);
                    Object proxy = null;
                    Class<?> iface = null;
                    if (b != null) {
                        String desc = b.getInterfaceDescriptor();
                        Class<?> stub = desc == null ? null : findClass(desc + "$Stub");
                        iface = desc == null ? null : findClass(desc);
                        if (stub != null && iface != null) {
                            proxy = stub.getMethod("asInterface", IBinder.class).invoke(null, b);
                        }
                    }
                    proxies.put(r.service, proxy);
                    ifaces.put(r.service, iface);
                }
                Object proxy = proxies.get(r.service);
                Class<?> iface = ifaces.get(r.service);
                if (proxy == null || iface == null) continue;
                Method m = r.byteArg ? iface.getMethod(r.method, byte.class)
                        : r.intArg != null ? iface.getMethod(r.method, int.class) : iface.getMethod(r.method);
                r.m = m;
                r.target = proxy;
                r.dead = false;
            } catch (Throwable t) {
                // 이 차에 없는 메서드
            }
        }
    }

    /** 객체의 필드 하나 (상위 클래스까지 찾습니다). 없으면 null. */
    static Object fieldOf(Object o, String name) {
        for (Class<?> c = o.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                java.lang.reflect.Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(o);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /**
     * 시동이 꺼진 뒤(getIGNStatus=false 이고 화면 꺼짐이 10초 이어짐) 헤드유닛이 잠들 수 있게 손을 뗍니다:
     * 순정 서비스 알림 등록을 풀고, logcat 읽기와 블루투스 OBD 점검기를 멈춥니다.
     * 시동이 다시 켜지면 main 루프가 bind() 로 모두 다시 붙습니다.
     */
    static void park() {
        parked = true;
        lastDm = null;
        lastTerrain = null;
        System.err.println("aawidget: ignition off, parking");
        String[] parts = {"Live", "NaviLive", "ObdLive", "CanLive"};
        for (String c : parts) {
            try {
                Class.forName("com.palisade.aawidget.collector." + c).getDeclaredMethod("park").invoke(null);
            } catch (Throwable ignored) {
            }
        }
    }

    /** 시동 꺼짐: IGN 이 꺼졌고 화면도 켜져 있지 않음 (ACC 로 AA·라디오를 쓰는 중이면 꺼짐으로 보지 않습니다). */
    static boolean offNow() {
        return "false".equals(value("ign")) && !"true".equals(value("screen"));
    }

    /** 한 키만 읽습니다 (시동 꺼진 동안 쓰는 가벼운 읽기). 알림 등록·logcat·OBD 는 건드리지 않습니다. */
    static long lastBind, lastLive;
    static volatile boolean rebindLive;
    static long lastBindReads;

    static void pollKey(String key) {
        for (Read r : reads) {
            if (!r.key.equals(key)) continue;
            long now = System.currentTimeMillis();
            if ((r.m == null || r.target == null) && now - lastBindReads > 60000L) {
                lastBindReads = now;
                bindReads();
            }
            pollRead(r);
            return;
        }
    }

    static void pollOnce() {
        for (Read r : reads) pollRead(r);
    }

    static void pollRead(final Read r) {
        // 1.4.7: 시간 초과(시동 직후 순정 서비스가 바쁠 때)로 멈춘 조회는 5초 뒤 다시 시도합니다.
        //   예전엔 한 번 멈추면 수집기가 다시 뜰 때까지 영영 안 읽어서, 재시동 뒤 드라이브 모드가 안 떴습니다.
        if (r.dead && System.currentTimeMillis() - r.deadAt >= 5000L) r.dead = false;
        if (r.m == null || r.dead) {
            r.value = null;
            return;
        }
        Future<Object> f = worker.submit(new Callable<Object>() {
            public Object call() throws Exception {
                return r.byteArg ? r.m.invoke(r.target, (byte) 0)
                        : r.intArg != null ? r.m.invoke(r.target, r.intArg) : r.m.invoke(r.target);
            }
        });
        try {
            Object v = f.get(800, TimeUnit.MILLISECONDS);
            if (v != null && r.field != null) v = fieldOf(v, r.field);
            if (v instanceof int[]) { // 1.2.5: 배열은 "a/b/c/d" 로 (TPMS 바퀴별 값)
                StringBuilder sb = new StringBuilder();
                for (int x : (int[]) v) sb.append(sb.length() > 0 ? "/" : "").append(x);
                v = sb.toString();
            }
            r.value = v == null ? null : String.valueOf(v);
        } catch (java.util.concurrent.TimeoutException te) {
            f.cancel(true);
            worker.shutdownNow();
            worker = newWorker();
            r.dead = true;
            r.deadAt = System.currentTimeMillis();
            r.value = null;
        } catch (Throwable t) {
            // 서비스가 죽었으면 다음 bind() 때 다시 붙습니다.
            r.m = null;
            r.target = null;
            r.value = null;
        }
    }

    /** 마지막으로 읽은 값 (없으면 null). */
    static String value(String key) {
        for (Read r : reads) if (r.key.equals(key)) return r.value;
        return null;
    }

    /** "v=0.1.0;t=...;bat12v=68;range=198;..." 값이 없는 키는 빠집니다. */
    static String format(long now) {
        StringBuilder sb = new StringBuilder();
        sb.append("v=").append(VERSION).append(";t=").append(now);
        for (Read r : reads) {
            if (r.value == null) continue;
            String v = r.value.replace(';', ',').replace('=', ':').replace('\n', ' ');
            sb.append(';').append(r.key).append('=').append(v);
        }
        String dm = driveModeNow();
        if (dm != null) sb.append(";dm=").append(dm);
        String chg = scanChg;
        if (chg.length() > 0) sb.append(";chg=").append(chg.replace(';', ',').replace('=', ':'));
        try {
            Class.forName("com.palisade.aawidget.collector.Live").getDeclaredMethod("append", StringBuilder.class, long.class)
                    .invoke(null, sb, now);
        } catch (Throwable ignored) {
        }
        try {
            Class.forName("com.palisade.aawidget.collector.ObdLive").getDeclaredMethod("append", StringBuilder.class, long.class)
                    .invoke(null, sb, now);
        } catch (Throwable ignored) {
        }
        try {
            Class.forName("com.palisade.aawidget.collector.NaviLive").getDeclaredMethod("append", StringBuilder.class, long.class)
                    .invoke(null, sb, now);
        } catch (Throwable ignored) {
        }
        try {
            Class.forName("com.palisade.aawidget.collector.AllSignals").getDeclaredMethod("append", StringBuilder.class, long.class)
                    .invoke(null, sb, now);
        } catch (Throwable ignored) {
        }
        try { // 1.5.0: 헤드유닛 CAN 직접 읽기 값 (CanLive) — 요소수·DPF·주행거리 등.
            Class.forName("com.palisade.aawidget.collector.CanLive").getDeclaredMethod("append", StringBuilder.class, long.class)
                    .invoke(null, sb, now);
        } catch (Throwable ignored) {
        }
        return sb.toString();
    }

    static void writeState(String s) {
        try {
            File tmp = new File(STATE_DIR, "state.txt.tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            out.write(s.getBytes("UTF-8"));
            out.close();
            tmp.setReadable(true, false);
            tmp.renameTo(new File(STATE_DIR, "state.txt"));
        } catch (Throwable ignored) {
        }
        writeBridge(s);
    }

    /**
     * 1.0.9 차량상태 API 브리지. 수집한 모든 값을 JSON 한 벌로 공유 폴더에 씁니다.
     * 다른 NEMESIS 앱(트립컴퓨터·주행기록부·하차 경보 등)이 이 파일만 읽으면 각자 순정
     * 서비스를 또 읽지 않아도 됩니다. 읽기 전용 값이고, 모든 사용자가 읽을 수 있게 둡니다.
     * 경로: /data/local/tmp/nemesis/vstatus.json (state.txt 와 같은 값, 기계가 읽기 쉬운 형식).
     */
    static void writeBridge(String line) {
        try {
            File dir = new File(BRIDGE_DIR);
            if (!dir.exists()) dir.mkdirs();
            dir.setReadable(true, false);
            dir.setExecutable(true, false);
            StringBuilder j = new StringBuilder();
            j.append("{\"source\":\"palisade.aawidget\",\"schema\":1");
            int n = 0;
            for (String p : line.split(";")) {
                int eq = p.indexOf('=');
                if (eq < 0) continue;
                String k = p.substring(0, eq).trim();
                if (k.length() == 0) continue;
                j.append(',').append(jsonStr(k)).append(':').append(jsonVal(p.substring(eq + 1)));
                n++;
            }
            j.append(",\"keys\":").append(n).append('}');
            bridgeJson = j.toString();
            File tmp = new File(dir, "vstatus.json.tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            out.write(j.toString().getBytes("UTF-8"));
            out.close();
            tmp.setReadable(true, false);
            File dst = new File(dir, "vstatus.json");
            tmp.renameTo(dst);
            dst.setReadable(true, false);
        } catch (Throwable ignored) {
        }
    }

    /** 숫자와 true/false 는 그대로, 나머지는 따옴표 문자열로 내보냅니다. */
    static String jsonVal(String v) {
        if (v == null) return "null";
        if (v.equals("true") || v.equals("false")) return v;
        if (v.matches("-?\\d+")) return v;
        if (v.matches("-?\\d*\\.\\d+")) return v;
        return jsonStr(v);
    }

    static String jsonStr(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c == '\n') b.append("\\n");
            else if (c == '\t') b.append("\\t");
            else if (c == '\r') b.append("\\r");
            else if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    static void serve() {
        try {
            ServerSocket ss = new ServerSocket(PORT, 8, InetAddress.getByName("127.0.0.1"));
            while (true) {
                Socket s = ss.accept();
                try {
                    lastClient = System.currentTimeMillis();
                    OutputStream out = s.getOutputStream();
                    out.write(latest.getBytes("UTF-8"));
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
            System.err.println("aawidget: server failed: " + t);
        }
    }

    /** 1.1.0 브리지 소켓: 127.0.0.1:47828 에 접속하면 현재 vstatus JSON 한 줄을 돌려줍니다 (읽기 전용). */
    static void bridgeServe() {
        try {
            ServerSocket ss = new ServerSocket(BRIDGE_PORT, 8, InetAddress.getByName("127.0.0.1"));
            while (true) {
                Socket s = ss.accept();
                try {
                    OutputStream out = s.getOutputStream();
                    out.write(bridgeJson.getBytes("UTF-8"));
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
            System.err.println("aawidget: bridge server failed: " + t);
        }
    }

    // ------------------------------------------------------------ 미디어 진단

    /**
     * 설정 화면의 "미디어 진단 저장"이 47821에 붙으면, 안드로이드 오토 곡 정보가 어디로 오는지 찾기 위한
     * 기록을 USB(없으면 STATE_DIR)에 저장하고 저장한 경로를 돌려줍니다. 읽기만 하는 명령만 씁니다.
     */
    static void serveDiag() {
        try {
            ServerSocket ss = new ServerSocket(DIAG_PORT, 2, InetAddress.getByName("127.0.0.1"));
            while (true) {
                Socket s = ss.accept();
                try {
                    String r = mediaDiag();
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
            System.err.println("aawidget: diag server failed: " + t);
        }
    }

    static void serveEvents() {
        try {
            ServerSocket ss = new ServerSocket(EVENT_PORT, 2, InetAddress.getByName("127.0.0.1"));
            while (true) {
                Socket s = ss.accept();
                try {
                    // EventRecorder 는 android.os.Binder 를 써서 PC 시험에서는 빠지므로 이름으로 부릅니다.
                    Class<?> c = Class.forName("com.palisade.aawidget.collector.EventRecorder");
                    String r = (String) c.getMethod("run", int.class).invoke(null, 180);
                    OutputStream out = s.getOutputStream();
                    out.write(r.getBytes("UTF-8"));
                    out.flush();
                } catch (Throwable t) {
                    try {
                        s.getOutputStream().write(("기록 실패: " + t).getBytes("UTF-8"));
                    } catch (Throwable ignored) {
                    }
                } finally {
                    try {
                        s.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable t) {
            System.err.println("aawidget: event server failed: " + t);
        }
    }

    /** OBD 점검 한 번 (읽기 전용, USB 에 지우기 지시 파일이 있으면 그 지시대로). 시작 안내 글을 돌려줍니다. */
    static void serveClimateScan() {
        try {
            ServerSocket ss = new ServerSocket(CLIMATE_PORT, 2, InetAddress.getByName("127.0.0.1"));
            while (true) {
                Socket s = ss.accept();
                try {
                    String r;
                    try {
                        r = (String) Class.forName("com.palisade.aawidget.collector.ClimateScan").getDeclaredMethod("run").invoke(null);
                    } catch (Throwable t) {
                        r = "조사 실패: " + t;
                    }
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
            System.err.println("aawidget: climate scan server failed: " + t);
        }
    }

    /** 어댑터 절전 옵션: 받은 첫 글자 1 = 켜기, 0 = 끄기, 그 밖 = 묻기. "on" 또는 "off" 를 돌려줍니다. */
    static void serveObdSleep() {
        File flag = new File("/data/local/tmp/palisade-obd/adapter-sleep");
        try {
            ServerSocket ss = new ServerSocket(OBD_SLEEP_PORT, 2, InetAddress.getByName("127.0.0.1"));
            while (true) {
                Socket s = ss.accept();
                try {
                    s.setSoTimeout(2000);
                    int c = -1;
                    try {
                        c = s.getInputStream().read();
                    } catch (Throwable ignored) {
                    }
                    OutputStream out = s.getOutputStream();
                    // 1.0.4: 'E' / 'D' / 'S' = OBD 연결 켜기 / 끄기 / 지금 상태 ("enabled" / "disabled").
                    // 1.0.5: 'G' / 'L' / 'F' = 엔진 종류 가솔린 / 디젤 / 지금 상태 ("gasoline" / "diesel").
                    // 1.0.6: 'V' = 전기차 (엔진·변속기 기록을 묻지 않음).
                    if (c == 'G' || c == 'L' || c == 'F' || c == 'V') {
                        if (c == 'G' || c == 'V') {
                            OBD_GAS.getParentFile().mkdirs();
                            new FileOutputStream(OBD_GAS).close();
                        } else if (c == 'L') {
                            OBD_GAS.delete();
                        }
                        if (c == 'V') new FileOutputStream(OBD_EV).close();
                        else if (c != 'F') OBD_EV.delete();
                        out.write((OBD_EV.exists() ? "ev" : OBD_GAS.exists() ? "gasoline" : "diesel").getBytes("UTF-8"));
                        out.flush();
                        continue;
                    }
                    if (c == 'E' || c == 'D' || c == 'S') {
                        if (c == 'D') {
                            OBD_DISABLED.getParentFile().mkdirs();
                            new FileOutputStream(OBD_DISABLED).close();
                        } else if (c == 'E') {
                            OBD_DISABLED.delete();
                        }
                        out.write((OBD_DISABLED.exists() ? "disabled" : "enabled").getBytes("UTF-8"));
                        out.flush();
                        continue;
                    }
                    if (c == '1') {
                        flag.getParentFile().mkdirs();
                        new FileOutputStream(flag).close();
                    } else if (c == '0') {
                        flag.delete();
                    }
                    out.write((flag.exists() ? "on" : "off").getBytes("UTF-8"));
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
            System.err.println("aawidget: obd sleep server failed: " + t);
        }
    }

    /**
     * 어댑터 고르기: "scan" = 주변 블루투스 기기 목록 (OBD 점검기의 scan, 약 15초, 그동안 실시간 읽기는 쉼),
     * "mac=00:11:22:33:44:55" = 그 주소를 저장, "mac=" = 지움, 그 밖 = 지금 주소. 연결이나 명령은 보내지 않습니다.
     */
    static void serveObdAdapter() {
        File dir = new File("/data/local/tmp/palisade-obd");
        File picked = new File(dir, "settings.conf");
        File hold = new File(dir, "hold");
        try {
            ServerSocket ss = new ServerSocket(OBD_ADAPTER_PORT, 2, InetAddress.getByName("127.0.0.1"));
            while (true) {
                Socket s = ss.accept();
                try {
                    s.setSoTimeout(2000);
                    StringBuilder line = new StringBuilder();
                    try {
                        java.io.InputStream in = s.getInputStream();
                        int c;
                        while ((c = in.read()) >= 0 && c != '\n' && line.length() < 64) line.append((char) c);
                    } catch (Throwable ignored) {
                    }
                    String req = line.toString().trim();
                    String r;
                    if (req.equals("scan")) {
                        dir.mkdirs();
                        new FileOutputStream(hold).close();
                        try {
                            Thread.sleep(3000); // 실시간 읽기가 어댑터를 놓을 시간
                            r = runFor(45000, "/system/bin/sh", "-c", "CLASSPATH=/data/nemesis/apps/palisade.aawidget/obd/lib/obd.jar"
                                    + " exec /system/bin/app_process /system/bin com.palisade.obd.Main scan 15 2>/dev/null");
                        } finally {
                            hold.delete();
                        }
                        if (r == null || r.length() == 0) r = "ERR 검색기를 실행하지 못했습니다";
                    } else if (req.startsWith("mac=")) {
                        String mac = req.substring(4).trim().toUpperCase(Locale.US);
                        if (mac.length() == 0) {
                            picked.delete();
                            r = "mac=";
                        } else if (mac.matches("([0-9A-F]{2}:){5}[0-9A-F]{2}")) {
                            dir.mkdirs();
                            FileOutputStream o = new FileOutputStream(picked);
                            o.write(("mac=" + mac + "\n").getBytes("UTF-8"));
                            o.close();
                            r = "mac=" + mac;
                        } else {
                            r = "ERR 주소 형식이 아닙니다 (예: 00:11:22:33:44:55)";
                        }
                    } else {
                        String t = null;
                        try {
                            java.io.FileInputStream fi = new java.io.FileInputStream(picked);
                            byte[] b = new byte[256];
                            int n = fi.read(b);
                            fi.close();
                            if (n > 0) t = new String(b, 0, n, "UTF-8");
                        } catch (Throwable ignored) {
                        }
                        String m = t == null ? null : ObdParse.conf(t, "mac");
                        r = "mac=" + (m == null ? "" : m);
                    }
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
            System.err.println("aawidget: obd adapter server failed: " + t);
        }
    }

    static void serveObdCheck() {
        serveObd(OBD_PORT, "check");
    }

    /** OBD 점검기 실행: mode "check" 는 점검(읽기 전용), "clear" 는 고장코드 기록 뒤 한 번 지우기 (엔진 정지 때만). */
    static void serveObd(int port, String mode) {
        try {
            ServerSocket ss = new ServerSocket(port, 2, InetAddress.getByName("127.0.0.1"));
            while (true) {
                Socket s = ss.accept();
                try {
                    String r = run("/system/bin/sh", "/data/nemesis/apps/palisade.aawidget/obd/bin/run.sh", mode);
                    OutputStream out = s.getOutputStream();
                    out.write((r == null || r.length() == 0 ? "OBD 점검기를 실행하지 못했습니다" : r).getBytes("UTF-8"));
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
            System.err.println("aawidget: obd " + mode + " server failed: " + t);
        }
    }

    static final String MEDIA_WORDS = "(?i).*(media|metadata|title|artist|album|playback|playstate|nowplaying|track|song|"
            + "projection|gal|remotecontrol|rcc|a2dp|avrcp|music|"
            // 1.0.3: 순정 블루투스·라디오와 카플레이 곡 정보도 찾습니다.
            + "hkmc|daudio|carplay|iap|bluetooth|btaudio|radio|tuner|rds|psname|clusterservice|id3).*";

    static String mediaDiag() {
        StringBuilder sb = new StringBuilder();
        String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new java.util.Date());
        sb.append("Palisade AA 상태 창 미디어 진단 ").append(VERSION).append(' ').append(stamp).append('\n');
        sb.append("음악(블루투스·라디오·안드로이드 오토·카플레이)을 재생하는 중에 저장해야 쓸모가 있습니다.\n");
        section(sb, "service list", run("service", "list"), null, 400);
        section(sb, "dumpsys audio", run("dumpsys", "audio"), null, 600);
        section(sb, "dumpsys notification", run("dumpsys", "notification"), null, 800);
        section(sb, "dumpsys media.player (앞부분)", run("dumpsys", "media.player"), null, 200);
        section(sb, "dumpsys activity services projection", run("dumpsys", "activity", "services", "com.google.android.projection"), null, 300);
        section(sb, "dumpsys activity broadcasts (미디어 관련 줄)", run("dumpsys", "activity", "broadcasts"), MEDIA_WORDS, 400);
        section(sb, "logcat (미디어 관련 줄, 최근)", run("logcat", "-d", "-v", "time"), MEDIA_WORDS, 3000);
        section(sb, "logcat events (최근)", run("logcat", "-d", "-b", "events", "-v", "time"), MEDIA_WORDS, 300);
        String text = sb.toString();
        String saved = null;
        for (String d : new String[]{"/storage/usb0", "/storage/usb1", "/storage/usb2", "/mnt/usb0", "/storage/sdcard0"}) {
            File dir = new File(d);
            if (!dir.isDirectory() || !dir.canWrite()) continue;
            File out = new File(new File(dir, "palisade-aawidget"), "media-" + stamp + ".txt");
            if (save(out, text)) {
                saved = out.getPath();
                break;
            }
        }
        if (saved == null) {
            File out = new File(STATE_DIR, "media-" + stamp + ".txt");
            if (save(out, text)) saved = out.getPath() + " (USB가 없어 헤드유닛 안에 저장)";
        }
        return saved == null ? "저장 실패" : "저장됨: " + saved;
    }

    static boolean save(File f, String text) {
        try {
            f.getParentFile().mkdirs();
            FileOutputStream o = new FileOutputStream(f);
            o.write(text.getBytes("UTF-8"));
            o.close();
            f.setReadable(true, false);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 위치·식별번호가 섞인 줄은 뺍니다. */
    static final String PRIVATE = "(?i).*(latitude|longitude|gps|location|imei|iccid|imsi|msisdn|serial|vin\\b|phone|cona|lat=|lon=|lng|coord|address|number).*";

    static void section(StringBuilder sb, String name, String out, String keep, int maxLines) {
        sb.append("\n==== ").append(name).append(" ====\n");
        if (out == null) {
            sb.append("(실행 실패)\n");
            return;
        }
        String[] lines = out.split("\n");
        List<String> picked = new ArrayList<String>();
        for (String l : lines) {
            if (keep != null && !l.matches(keep)) continue;
            if (l.matches(PRIVATE)) continue;
            picked.add(l);
        }
        int from = Math.max(0, picked.size() - maxLines); // logcat 은 최근 것이 끝에 있습니다
        if (keep == null) from = 0;
        int n = 0;
        for (int i = from; i < picked.size() && n < maxLines; i++, n++) sb.append(picked.get(i)).append('\n');
        if (picked.size() > maxLines) sb.append("(").append(picked.size() - maxLines).append("줄 생략)\n");
    }

    static String run(String... cmd) {
        return runFor(8000, cmd);
    }

    static String runFor(long ms, String... cmd) {
        try {
            final Process p = Runtime.getRuntime().exec(cmd);
            p.getOutputStream().close();
            final java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            Thread rd = new Thread(new Runnable() {
                public void run() {
                    try {
                        java.io.InputStream in = p.getInputStream();
                        byte[] buf = new byte[8192];
                        int k;
                        while ((k = in.read(buf)) > 0) {
                            if (bo.size() < 4 * 1024 * 1024) bo.write(buf, 0, k);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
            rd.start();
            rd.join(ms);
            p.destroy();
            return bo.toString("UTF-8");
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------ 클래스 찾기 (vstatus 수집기와 같음)

    static IBinder getService(String name) throws Exception {
        Class<?> sm = Class.forName("android.os.ServiceManager");
        return (IBinder) sm.getMethod("getService", String.class).invoke(null, name);
    }

    static ClassLoader extraLoader;
    static List<ClassLoader> apkLoaders;

    static Class<?> findClass(String name) {
        try {
            return Class.forName(name);
        } catch (Throwable ignored) {
        }
        try {
            if (extraLoader == null) {
                StringBuilder cp = new StringBuilder();
                File[] jars = new File("/system/framework").listFiles();
                if (jars != null) {
                    for (File f : jars) {
                        if (f.getName().endsWith(".jar")) {
                            if (cp.length() > 0) cp.append(':');
                            cp.append(f.getAbsolutePath());
                        }
                    }
                }
                Class<?> pcl = Class.forName("dalvik.system.PathClassLoader");
                extraLoader = (ClassLoader) pcl.getConstructor(String.class, ClassLoader.class)
                        .newInstance(cp.toString(), Main.class.getClassLoader());
            }
            return Class.forName(name, true, extraLoader);
        } catch (Throwable ignored) {
        }
        for (ClassLoader l : apkLoaders()) {
            try {
                return Class.forName(name, true, l);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    static List<ClassLoader> apkLoaders() {
        if (apkLoaders != null) return apkLoaders;
        apkLoaders = new ArrayList<ClassLoader>();
        final String[] h = {"climate", "vehicle", "setting", "cluster", "micom", "hkmc", "mobis", "daudio"};
        List<File> apks = new ArrayList<File>();
        for (String dir : new String[]{"/system/app", "/system/priv-app"}) {
            File[] fs = new File(dir).listFiles();
            if (fs == null) continue;
            for (File f : fs) if (f.getName().endsWith(".apk")) apks.add(f);
        }
        java.util.Collections.sort(apks, new Comparator<File>() {
            int rank(File f) {
                String n = f.getName().toLowerCase(Locale.US);
                for (int i = 0; i < h.length; i++) if (n.contains(h[i])) return i;
                return h.length;
            }

            public int compare(File a, File b) {
                return rank(a) - rank(b);
            }
        });
        try {
            Class<?> pcl = Class.forName("dalvik.system.PathClassLoader");
            for (File f : apks) {
                try {
                    apkLoaders.add((ClassLoader) pcl.getConstructor(String.class, ClassLoader.class)
                            .newInstance(f.getAbsolutePath(), Main.class.getClassLoader()));
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return apkLoaders;
    }
}
