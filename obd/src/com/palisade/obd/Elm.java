package com.palisade.obd;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * ELM327 계열 어댑터와의 읽기 전용 대화. 블루투스(SPP·BLE)와 상관없이 Link 하나만 있으면 됩니다.
 * 모든 명령은 {@link Guard} 를 지나야 보내집니다.
 */
public final class Elm {

    /** 바이트를 주고받는 통로 (SPP 소켓, BLE 특성, PC 시험용 가짜). */
    public interface Link {
        void write(byte[] b) throws IOException;
        /** timeoutMs 안에 온 바이트를 buf 에 넣고 개수를 돌려줍니다. 없으면 0, 끊기면 -1. */
        int read(byte[] buf, int timeoutMs) throws IOException;
    }

    public interface Log { void line(String s); }

    /** 1.2.4: 타이어 공기압 후보 경로 (헤더, DID). 모두 읽기 서비스 22. Live 도 이 순서를 씁니다. */
    static final String[][] TPMS_PATHS = {
            {"7A0", "C00B"}, {"770", "C00B"}, {"7DF", "C00B"},
            {"7A0", "C002"}, {"770", "C002"}, {"7DF", "C002"}};

    /** 결과. */
    public static final class Result {
        public boolean adapterOk;        // ATZ 에 답이 옴
        public String adapterId = "";    // ATI
        public String adapterDesc = "";  // AT@1
        public String voltage = "";      // ATRV (어댑터가 잰 12V)
        public boolean vehicleOk;        // 0100 에 차량이 답함
        public String vehicleError = "";
        public int protocol;             // ATDPN
        public String protocolName = ""; // ATDP
        public final Map<String, TreeSet<Integer>> byEcu = new TreeMap<String, TreeSet<Integer>>();
        public final TreeSet<Integer> supported = new TreeSet<Integer>();    // 범위 표시 PID(00·20·40…)는 뺀 실제 값 PID
        public final TreeSet<Integer> mode09 = new TreeSet<Integer>();       // 지원 목록만 (값은 요청 안 함)
        public final Map<Integer, List<Obd.Frame>> values = new LinkedHashMap<Integer, List<Obd.Frame>>();
        public final List<String> noAnswer = new ArrayList<String>();
        public final Map<String, List<String>> dtcStored = new TreeMap<String, List<String>>();   // ECU → 코드 (03)
        public final Map<String, List<String>> dtcPending = new TreeMap<String, List<String>>();  // 07
        public final Map<String, List<String>> dtcPermanent = new TreeMap<String, List<String>>();// 0A
        public boolean dtcRead;
        // 지우기 절차 (사용자가 직접 지시했을 때만)
        public boolean clearAsked;
        public String clearOutcome = "";     // done / refused:<이유> / no-answer
        public String clearReply = "";
        public final Map<String, List<String>> afterStored = new TreeMap<String, List<String>>();
        public final Map<String, List<String>> afterPending = new TreeMap<String, List<String>>();
        public String tpmsRaw = "";            // BCM 7A0 22C00B 원본 (풀이 확인 전)
        public String tcuA0Raw = "", tcuA4Raw = ""; // 변속기 7E1 22 01A0 / 22 01A4 원본
        public String ed01Raw = "";             // 엔진 7E0 22 ED01 원본 (연료 온도)
        public String ed05Raw = "";             // 엔진 7E0 22 ED05 원본 (엔진 쪽 기어·크랭크 토크)
        public long millis;
        public int commands;
    }

    private final Link link;
    private final Log log;
    private boolean headers;
    private int protocol;
    private int sent;

    public Elm(Link link, Log log) { this.link = link; this.log = log; }

    public int commandsSent() { return sent; }

    /** 명령 하나를 보내고 '>' 까지 받은 답을 돌려줍니다 (에코 줄 제거). */
    public String cmd(String c, int timeoutMs) throws IOException {
        return send(Guard.check(c), timeoutMs);
    }

    private String send(String n, int timeoutMs) throws IOException {
        drain();
        link.write((n + "\r").getBytes("US-ASCII"));
        sent++;
        StringBuilder sb = new StringBuilder();
        byte[] buf = new byte[256];
        long end = System.currentTimeMillis() + timeoutMs;
        boolean prompt = false;
        while (System.currentTimeMillis() < end) {
            int left = (int) Math.max(1, end - System.currentTimeMillis());
            int r = link.read(buf, Math.min(left, 200));
            if (r < 0) throw new IOException("연결 끊김");
            for (int i = 0; i < r; i++) {
                char ch = (char) (buf[i] & 0xFF);
                if (ch == '>') { prompt = true; break; }
                if (ch != 0) sb.append(ch);
            }
            if (prompt) break;
        }
        StringBuilder clean = new StringBuilder();
        for (String l : sb.toString().split("[\r\n]+")) {
            String t = l.trim();
            if (t.isEmpty()) continue;
            if (t.replace(" ", "").equalsIgnoreCase(n)) continue;   // 에코
            if (clean.length() > 0) clean.append('\n');
            clean.append(t);
        }
        String resp = clean.toString();
        if (!prompt) resp = resp + (resp.isEmpty() ? "" : "\n") + "(시간 초과)";
        if (log != null) log.line("> " + n + "  =>  " + pretty(resp));
        return resp;
    }

    private void drain() throws IOException {
        byte[] buf = new byte[256];
        for (int i = 0; i < 20; i++) {
            int r = link.read(buf, 1);
            if (r <= 0) return;
        }
    }

    /** 응답 줄의 16진수를 바이트마다 띄워 적습니다 (차대번호처럼 보이는 긴 글자 덩어리가 생기지 않게). */
    public static String pretty(String resp) {
        StringBuilder sb = new StringBuilder();
        for (String l : resp.split("\n")) {
            if (sb.length() > 0) sb.append(" | ");
            String t = l.replace(" ", "");
            if (t.length() >= 6 && t.matches("[0-9A-Fa-f]+")) {
                int start = 0;
                if (t.length() % 2 == 1) { sb.append(t, 0, 3).append(' '); start = 3; }
                for (int i = start; i + 1 < t.length(); i += 2) { sb.append(t, i, i + 2); if (i + 2 < t.length()) sb.append(' '); }
            } else {
                sb.append(l);
            }
        }
        return sb.toString();
    }

    static boolean isError(String r) {
        String u = r.toUpperCase(Locale.US);
        return u.isEmpty() || u.contains("NO DATA") || u.contains("UNABLE TO CONNECT") || u.contains("ERROR")
            || u.contains("STOPPED") || u.contains("?") || u.contains("시간 초과") || u.contains("BUS INIT: ...ERROR")
            || u.contains("BUFFER FULL") || u.contains("<DATA");
    }

    /** 어댑터 초기화와 차량 연결. 차량이 답하면 0100 지원 목록 프레임, 아니면 null. */
    private List<Obd.Frame> connect(Result r) throws IOException {
        String z = cmd("ATZ", 4000);
        if (z.contains("시간 초과") && !z.toUpperCase(Locale.US).contains("ELM")) {
            // 일부 복제품은 ATZ 뒤 프롬프트가 늦습니다. 한 번 더 확인합니다.
            z = cmd("ATI", 3000);
        }
        r.adapterOk = !z.isEmpty() && !z.equals("(시간 초과)");
        if (!r.adapterOk) return null;
        cmd("ATE0", 1500);
        cmd("ATL0", 1500);
        cmd("ATS0", 1500);
        headers = !isError(cmd("ATH1", 1500));
        cmd("ATAT1", 1500);
        cmd("ATSP0", 1500);
        r.adapterId = firstLine(cmd("ATI", 1500));
        String d = cmd("AT@1", 1500);
        r.adapterDesc = isError(d) ? "" : firstLine(d);
        String v = cmd("ATRV", 1500);
        r.voltage = isError(v) ? "" : firstLine(v);

        // 차량 연결: 프로토콜 자동 검색 때문에 첫 질의는 오래 걸립니다.
        String s0 = cmd("0100", 15000);
        if (frames(s0).isEmpty() && s0.toUpperCase(Locale.US).contains("SEARCHING")) s0 = cmd("0100", 8000);
        String dpn = cmd("ATDPN", 1500).trim().toUpperCase(Locale.US);
        String p = dpn.startsWith("A") ? dpn.substring(1) : dpn;
        try { protocol = Integer.parseInt(p.length() > 0 ? p.substring(0, 1) : "0", 16); } catch (NumberFormatException e) { protocol = 0; }
        r.protocol = protocol;
        r.protocolName = firstLine(cmd("ATDP", 1500));

        List<Obd.Frame> sup0 = Obd.mode01(frames(s0), 0x00);
        if (sup0.isEmpty()) {
            r.vehicleOk = false;
            r.vehicleError = firstLine(s0.replace("SEARCHING...", "").trim());
            if (r.vehicleError.isEmpty()) r.vehicleError = "응답 없음";
            return null;
        }
        r.vehicleOk = true;
        return sup0;
    }

    /** 저장(03)·대기(07)·영구(0A) 고장코드를 읽습니다. */
    private void readDtcs(Map<String, List<String>> stored, Map<String, List<String>> pending, Map<String, List<String>> permanent) throws IOException {
        stored.putAll(Obd.dtcs(cmd("03", 5000), protocol, headers, 0x43));
        pending.putAll(Obd.dtcs(cmd("07", 5000), protocol, headers, 0x47));
        if (permanent != null) permanent.putAll(Obd.dtcs(cmd("0A", 5000), protocol, headers, 0x4A));
    }

    /**
     * 고장코드 지우기 (사용자가 직접 지시했을 때만 부릅니다).
     * 시동이 꺼져 있고(회전수 0) 멈춰 있을 때(속도 0)만, 지우기 전 코드를 모두 기록한 뒤 04 를 한 번 보냅니다.
     */
    public Result clearCodes() throws IOException {
        long t0 = System.currentTimeMillis();
        Result r = new Result();
        r.clearAsked = true;
        if (connect(r) == null) { r.clearOutcome = "refused:차량 응답 없음"; r.millis = System.currentTimeMillis() - t0; r.commands = sent; return r; }
        Integer rpm = null, speed = null;
        for (Obd.Frame f : Obd.mode01(frames(cmd("010C", 2500)), 0x0C)) {
            if (f.data.length >= 2) rpm = Math.max(rpm == null ? 0 : rpm, (f.data[0] * 256 + f.data[1]) / 4);
        }
        for (Obd.Frame f : Obd.mode01(frames(cmd("010D", 2500)), 0x0D)) {
            if (f.data.length >= 1) speed = Math.max(speed == null ? 0 : speed, f.data[0]);
        }
        readDtcs(r.dtcStored, r.dtcPending, r.dtcPermanent);
        r.dtcRead = true;
        if (rpm == null || speed == null) {
            r.clearOutcome = "refused:회전수·속도를 확인하지 못함";
        } else if (rpm > 0) {
            r.clearOutcome = "refused:엔진이 돌고 있음 (" + rpm + " rpm). 시동은 끄고 전원(IGN ON)만 켠 상태에서 다시 하세요";
        } else if (speed > 0) {
            r.clearOutcome = "refused:차가 움직이는 중 (" + speed + " km/h)";
        } else {
            String reply = send(Guard.checkClear("04"), 8000);
            r.clearReply = pretty(firstLine(reply));
            boolean ok = false;
            for (Obd.Frame f : frames(reply)) if (f.data.length >= 1 && f.data[0] == 0x44) ok = true;
            r.clearOutcome = ok ? "done" : "no-answer";
            sleep(2000);
            readDtcs(r.afterStored, r.afterPending, null);
        }
        r.millis = System.currentTimeMillis() - t0;
        r.commands = sent;
        return r;
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { /* 무시 */ }
    }

    /** 초기화 → 어댑터 정보 → 차량 연결 → 지원 PID 목록 → 지원 PID 값 한 번씩 → 고장코드 읽기. */
    public Result run(long budgetMs) throws IOException {
        long t0 = System.currentTimeMillis();
        Result r = new Result();
        List<Obd.Frame> sup0 = connect(r);
        if (sup0 == null) { r.millis = System.currentTimeMillis() - t0; r.commands = sent; return r; }
        r.vehicleOk = true;
        addBitmaps(r, 0x00, sup0);
        for (int base = 0x20; base <= 0xE0; base += 0x20) {
            if (!anyEcuHas(r, base)) break;
            List<Obd.Frame> sup = Obd.mode01(frames(cmd("01" + Obd.hex2(base), 3000)), base);
            if (sup.isEmpty()) break;
            addBitmaps(r, base, sup);
        }
        // Mode 09 은 "무엇을 지원하는지"만 봅니다. 차대번호(02) 같은 값은 요청하지 않습니다.
        for (Obd.Frame f : frames(cmd("0900", 3000))) {
            if (f.data.length >= 6 && f.data[0] == 0x49 && f.data[1] == 0x00) {
                int[] bm = new int[] { f.data[2], f.data[3], f.data[4], f.data[5] };
                r.mode09.addAll(Obd.bitmap(0, bm));
            }
        }
        for (int pid : new TreeSet<Integer>(r.supported)) {
            if (System.currentTimeMillis() - t0 > budgetMs) { r.noAnswer.add(Obd.hex2(pid) + " (시간 예산 초과로 건너뜀)"); continue; }
            String resp = cmd("01" + Obd.hex2(pid), 2500);
            List<Obd.Frame> vals = Obd.mode01(frames(resp), pid);
            if (vals.isEmpty()) r.noAnswer.add(Obd.hex2(pid) + " " + firstLine(resp));
            else r.values.put(pid, vals);
        }
        readDtcs(r.dtcStored, r.dtcPending, r.dtcPermanent);
        r.dtcRead = true;
        // 타이어 공기압: 표준 OBD 에 없어 읽기(22)만 묻습니다. 1.2.4: 차마다 답하는 곳이 달라 후보 경로를 모두 묻고
        // 경로별 답을 그대로 남깁니다 (어느 경로가 답했는지 보고서에서 확인). 끝나면 기본 헤더로 되돌립니다.
        try {
            StringBuilder t = new StringBuilder();
            for (String[] hd : TPMS_PATHS) {
                cmd("ATSH" + hd[0], 2000);
                String a = cmd("22" + hd[1], 3000);
                if (t.length() > 0) t.append(" | ");
                t.append(hd[0]).append(' ').append(hd[1]).append(": ").append(a.trim());
            }
            r.tpmsRaw = t.toString();
        } finally {
            cmd("ATSH7DF", 2000);
        }
        // 변속기: 기어 단수·레버·미션오일 온도 (읽기만). 끝나면 기본 헤더로 되돌립니다.
        try {
            cmd("ATSH7E1", 2000);
            r.tcuA0Raw = cmd("2201A0", 3000);
            r.tcuA4Raw = cmd("2201A4", 3000);
        } finally {
            cmd("ATSH7DF", 2000);
        }
        // 엔진 쪽 기어 단수·크랭크 토크 (읽기만).
        try {
            cmd("ATSH7E0", 2000);
            r.ed05Raw = cmd("22ED05", 3000);
            r.ed01Raw = cmd("22ED01", 3000);
        } finally {
            cmd("ATSH7DF", 2000);
        }
        r.millis = System.currentTimeMillis() - t0;
        r.commands = sent;
        return r;
    }

    private List<Obd.Frame> frames(String resp) {
        List<Obd.Frame> f = Obd.frames(resp, protocol, headers);
        if (f.isEmpty() && headers) f = Obd.frames(resp, protocol, false);
        return f;
    }

    private static void addBitmaps(Result r, int base, List<Obd.Frame> sup) {
        for (Obd.Frame f : sup) {
            TreeSet<Integer> set = r.byEcu.get(f.ecu);
            if (set == null) { set = new TreeSet<Integer>(); r.byEcu.put(f.ecu, set); }
            for (int pid : Obd.bitmap(base, f.data)) {
                set.add(pid);
                if (!Obd.isRangePid(pid)) r.supported.add(pid);
            }
        }
    }

    private static boolean anyEcuHas(Result r, int pid) {
        for (TreeSet<Integer> s : r.byEcu.values()) if (s.contains(pid)) return true;
        return false;
    }

    static String firstLine(String s) {
        if (s == null) return "";
        int i = s.indexOf('\n');
        return (i < 0 ? s : s.substring(0, i)).trim();
    }

    // ---- 보고서 ----

    public static void report(Result r, StringBuilder o) {
        o.append("== OBD 어댑터\n");
        o.append("어댑터 응답: ").append(r.adapterOk ? "예" : "아니오").append('\n');
        if (!r.adapterOk) { o.append("  (연결은 되었지만 ELM327 명령에 답이 없습니다. 어댑터 종류를 확인해 주세요)\n"); return; }
        o.append("어댑터: ").append(r.adapterId);
        if (!r.adapterDesc.isEmpty()) o.append(" / ").append(r.adapterDesc);
        o.append('\n');
        if (!r.voltage.isEmpty()) o.append("어댑터가 잰 배터리 전압: ").append(r.voltage).append('\n');
        o.append("\n== 차량 연결\n");
        o.append("차량 응답: ").append(r.vehicleOk ? "예" : "아니오").append('\n');
        o.append("프로토콜: ").append(r.protocolName).append(" (번호 ").append(r.protocol).append(")\n");
        if (!r.vehicleOk) {
            o.append("오류: ").append(r.vehicleError).append('\n');
            o.append("  시동(또는 IGN ON)을 켠 상태인지 확인해 주세요. ACC 만 켜져 있으면 ECU 가 답하지 않을 수 있습니다.\n");
            return;
        }
        o.append("\n== 지원 PID (Mode 01, 읽기 전용)\n");
        o.append("지원 PID 수: ").append(r.supported.size()).append("개 (지원 목록 표시용 PID 제외)\n");
        o.append("실제로 값이 온 PID 수: ").append(r.values.size()).append("개\n");
        o.append("답한 ECU: ").append(r.byEcu.size()).append("개\n");
        for (Map.Entry<String, TreeSet<Integer>> e : r.byEcu.entrySet()) {
            int n = 0;
            for (int pid : e.getValue()) if (!Obd.isRangePid(pid)) n++;
            o.append("  ECU ").append(e.getKey()).append(": ").append(n).append("개 ").append(pidList(e.getValue())).append('\n');
        }
        o.append("Mode 09 지원 항목: ").append(r.mode09.size()).append("개 ").append(pidList(r.mode09)).append(" (목록만 확인, 값은 요청하지 않음)\n");
        o.append("\n== 값 (한 번 읽음)\n");
        for (Map.Entry<Integer, List<Obd.Frame>> e : r.values.entrySet()) {
            int pid = e.getKey();
            for (Obd.Frame f : e.getValue()) {
                String dec = Obd.decode(pid, f.data);
                o.append(String.format(Locale.US, "01 %s  %-24s ECU %s  [%s]", Obd.hex2(pid), Obd.name(pid), f.ecu, Obd.bytes(f.data)));
                if (dec != null) o.append("  = ").append(dec);
                o.append('\n');
            }
        }
        if (!r.noAnswer.isEmpty()) {
            o.append("\n지원한다고 했지만 값이 안 온 PID: ").append(r.noAnswer.size()).append("개\n");
            for (String s : r.noAnswer) o.append("  ").append(s).append('\n');
        }
        if (r.dtcRead) dtcReport(r, o);
        o.append("\n== 타이어 공기압 (경로별: 7A0·770·7DF 에 22 C00B, 22 C002 읽기)\n");
        o.append(r.tpmsRaw.isEmpty() ? "(묻지 않음)" : pretty(r.tpmsRaw)).append('\n');
        tpmsReport(r.tpmsRaw, o);
        // 1.2.4: 위젯이 자동으로 찾은 경로 기록 (헤드유닛 상태 폴더)
        for (String f : new String[]{"tpms-path", "tpms-probe.txt", "did-paths", "did-probe.txt"}) {
            java.io.File x = new java.io.File("/data/local/tmp/palisade-obd", f);
            if (!x.isFile()) continue;
            o.append("\n== 자동 찾기 기록: ").append(f).append('\n');
            try {
                java.io.BufferedReader in = new java.io.BufferedReader(new java.io.FileReader(x));
                try {
                    String l;
                    int n = 0;
                    while ((l = in.readLine()) != null && n++ < 200) o.append(l).append('\n');
                } finally {
                    in.close();
                }
            } catch (java.io.IOException ignored) {
            }
        }
        tcuReport(r, o);
        ed05Report(r, o);
        o.append(String.format(Locale.US, "\n걸린 시간 %.1f초, 보낸 명령 %d개 (모두 읽기 전용 허용 목록 통과)\n", r.millis / 1000.0, r.commands));
    }

    /** OBDb 배치(2020~2025년식)로 푼 바퀴별 값. bix 기준이 확실하지 않아 두 기준을 다 적습니다. */
    static void tpmsReport(String raw, StringBuilder o) {
        // 1.2.4: 어느 경로가 답했는지 한 줄로
        StringBuilder via = new StringBuilder();
        for (String seg : (raw == null ? "" : raw).split(" \\| ")) {
            int c = seg.indexOf(':');
            if (c < 0) continue;
            String path = seg.substring(0, c).trim(), body = seg.substring(c + 1).replace(" ", "");
            String did = path.endsWith("C002") ? "C002" : "C00B";
            int[] q = com.palisade.aawidget.collector.ObdParse.uds(body, null, did);
            if (q == null) continue;
            via.append(via.length() > 0 ? ", " : "").append(path)
               .append(com.palisade.aawidget.collector.ObdParse.tpmsLayout(q) != null ? " (공기압 풀이 됨)" : " (답은 있으나 공기압 아님)");
        }
        o.append("답한 경로: ").append(via.length() > 0 ? via.toString() : "없음").append('\n');
        int[] p = com.palisade.aawidget.collector.ObdParse.uds(raw == null ? "" : raw.replace(" ", ""), null, "C00B");
        if (p == null) {
            o.append("풀이: 62 C00B 답 없음\n");
            return;
        }
        String[] names = {"앞 왼쪽", "앞 오른쪽", "뒤 오른쪽", "뒤 왼쪽"};
        int[][] bix = {{32, 40, 48}, {64, 72, 88}, {96, 104, 128}, {128, 136, 168}};
        for (int off : new int[]{0, -24}) {
            o.append("풀이 (OBDb, 기준 ").append(off == 0 ? "C00B 뒤부터" : "62 부터").append("):");
            for (int i = 0; i < 4; i++) {
                int pr = com.palisade.aawidget.collector.ObdParse.bits(p, bix[i][0], 8, off);
                int t = com.palisade.aawidget.collector.ObdParse.bits(p, bix[i][1], 8, off);
                o.append(' ').append(names[i]).append(' ');
                if (pr < 0) o.append("-");
                else o.append(String.format(Locale.US, "%.0fkPa(%.1fpsi)", pr / 5.0 * 6.895, pr / 5.0)).append(t < 0 ? "" : " " + (t - 50) + "°C");
            }
            o.append('\n');
        }
    }

    /** 변속기 22 01A0 / 01A4 풀이 (OBDb). 레버·미션오일 온도가 그럴듯한 기준을 고릅니다. */
    static void tcuReport(Result r, StringBuilder o) {
        o.append("\n== 변속기 (7E1, 22 01A0 · 22 01A4 읽기, OBDb 정의, 차에서 확인 전)\n");
        o.append("01A0: ").append(r.tcuA0Raw.isEmpty() ? "(묻지 않음)" : pretty(r.tcuA0Raw)).append('\n');
        o.append("01A4: ").append(r.tcuA4Raw.isEmpty() ? "(묻지 않음)" : pretty(r.tcuA4Raw)).append('\n');
        int[] a0 = com.palisade.aawidget.collector.ObdParse.uds(r.tcuA0Raw.replace(" ", ""), null, "01A0");
        int[] a4 = com.palisade.aawidget.collector.ObdParse.uds(r.tcuA4Raw.replace(" ", ""), null, "01A4");
        for (int off : new int[]{0, -24}) {
            int lv = com.palisade.aawidget.collector.ObdParse.bits(a0, 160, 8, off);
            int tp = com.palisade.aawidget.collector.ObdParse.bits(a0, 104, 8, off);
            int g0 = com.palisade.aawidget.collector.ObdParse.bits(a0, 168, 8, off);
            int g4 = com.palisade.aawidget.collector.ObdParse.bits(a4, 188, 4, off);
            int nx = com.palisade.aawidget.collector.ObdParse.bits(a4, 196, 4, off);
            o.append("풀이 (기준 ").append(off == 0 ? "DID 뒤부터" : "62 부터").append("): 레버 ").append(lv)
             .append(lv < 0 ? "" : "(" + com.palisade.aawidget.collector.ObdParse.lever(lv) + ")")
             .append(" · 미션오일 ").append(tp < 0 ? "-" : (tp - 40) + "°C")
             .append(" · 단수(01A0) ").append(g0).append(" · 단수(01A4) ").append(g4).append(" · 다음 ").append(nx)
             .append(com.palisade.aawidget.collector.ObdParse.tcuPlausible(a0, off) ? "  ← 그럴듯함" : "").append('\n');
        }
    }

    /** 엔진 22 ED05 풀이 (OBDb, 검증 전): 기어 bix 176, 크랭크 토크 bix 240 (×600/255 Nm). */
    static void ed05Report(Result r, StringBuilder o) {
        o.append("\n== 엔진 쪽 기어·연료 온도 (7E0, 22 ED05 · 22 ED01 읽기, OBDb 정의, 차에서 확인 전)\n");
        o.append("ED05: ").append(r.ed05Raw.isEmpty() ? "(묻지 않음)" : pretty(r.ed05Raw)).append('\n');
        int[] b = com.palisade.aawidget.collector.ObdParse.uds(r.ed05Raw.replace(" ", ""), null, "ED05");
        for (int off : new int[]{0, -24}) {
            int g = com.palisade.aawidget.collector.ObdParse.bits(b, 176, 8, off);
            int tq = com.palisade.aawidget.collector.ObdParse.bits(b, 240, 8, off);
            o.append("풀이 (기준 ").append(off == 0 ? "DID 뒤부터" : "62 부터").append("): 기어 ").append(g)
             .append(" · 크랭크 토크 ").append(tq < 0 ? "-" : Math.round(tq * 600 / 255.0) + "Nm").append('\n');
        }
        o.append("ED01: ").append(r.ed01Raw.isEmpty() ? "(묻지 않음)" : pretty(r.ed01Raw)).append('\n');
        int[] f = com.palisade.aawidget.collector.ObdParse.uds(r.ed01Raw.replace(" ", ""), null, "ED01");
        for (int off : new int[]{0, -24}) {
            int t = com.palisade.aawidget.collector.ObdParse.bits(f, 216, 8, off);
            o.append("연료 온도 (기준 ").append(off == 0 ? "DID 뒤부터" : "62 부터").append("): ")
             .append(t < 0 ? "-" : String.format(Locale.US, "%.1f°C", t * 0.7843 - 50)).append('\n');
        }
    }

    static int count(Map<String, List<String>> m) {
        int n = 0;
        for (List<String> l : m.values()) n += l.size();
        return n;
    }

    private static void dtcLines(String title, Map<String, List<String>> m, StringBuilder o) {
        o.append(title).append(": ").append(count(m)).append("개");
        if (m.isEmpty()) o.append(" (답한 ECU 없음)");
        o.append('\n');
        for (Map.Entry<String, List<String>> e : m.entrySet()) {
            if (e.getValue().isEmpty()) continue;
            o.append("  ECU ").append(e.getKey()).append(": ");
            for (String c : e.getValue()) o.append(c).append(' ');
            o.append('\n');
        }
    }

    static void dtcReport(Result r, StringBuilder o) {
        o.append("\n== 고장코드 (읽기)\n");
        dtcLines("저장된 코드(03)", r.dtcStored, o);
        dtcLines("대기 중 코드(07)", r.dtcPending, o);
        dtcLines("영구 코드(0A, 지워지지 않음)", r.dtcPermanent, o);
    }

    /** 고장코드 지우기 절차 보고서. */
    public static void clearReport(Result r, StringBuilder o) {
        o.append("== OBD 어댑터\n어댑터: ").append(r.adapterId).append('\n');
        o.append("차량 응답: ").append(r.vehicleOk ? "예" : "아니오").append('\n');
        if (r.dtcRead) dtcReport(r, o);
        o.append("\n== 고장코드 지우기 (사용자 지시)\n");
        String oc = r.clearOutcome;
        if (oc.equals("done")) {
            o.append("결과: 지움 (ECU 응답 ").append(r.clearReply).append(")\n");
            o.append("지운 뒤 다시 읽음\n");
            dtcLines("  저장된 코드(03)", r.afterStored, o);
            dtcLines("  대기 중 코드(07)", r.afterPending, o);
            o.append("참고: 지우면 경고등이 꺼지고 배출가스 자기진단(레디니스)이 처음부터 다시 시작됩니다. 원인이 남아 있으면 코드가 다시 생깁니다.\n");
        } else if (oc.equals("no-answer")) {
            o.append("결과: 04 를 보냈지만 ECU 확인 응답이 없음 (").append(r.clearReply).append(")\n");
            dtcLines("  지운 뒤 저장된 코드(03)", r.afterStored, o);
        } else {
            o.append("결과: 지우지 않음. 이유: ").append(oc.startsWith("refused:") ? oc.substring(8) : oc).append('\n');
        }
        o.append(String.format(Locale.US, "\n걸린 시간 %.1f초, 보낸 명령 %d개\n", r.millis / 1000.0, r.commands));
    }

    static String pidList(java.util.Collection<Integer> pids) {
        StringBuilder sb = new StringBuilder("[");
        for (int p : pids) { if (sb.length() > 1) sb.append(' '); sb.append(Obd.hex2(p)); }
        return sb.append(']').toString();
    }

    public static void json(Result r, StringBuilder o) {
        o.append("\"adapter_ok\":").append(r.adapterOk)
         .append(",\"adapter\":").append(q(r.adapterId))
         .append(",\"voltage\":").append(q(r.voltage))
         .append(",\"vehicle_ok\":").append(r.vehicleOk)
         .append(",\"vehicle_error\":").append(q(r.vehicleError))
         .append(",\"tpms_raw\":").append(q(pretty(r.tpmsRaw)))
         .append(",\"tcu_01a0_raw\":").append(q(pretty(r.tcuA0Raw)))
         .append(",\"tcu_01a4_raw\":").append(q(pretty(r.tcuA4Raw)))
         .append(",\"protocol\":").append(r.protocol)
         .append(",\"protocol_name\":").append(q(r.protocolName))
         .append(",\"supported_count\":").append(r.supported.size())
         .append(",\"answered_count\":").append(r.values.size())
         .append(",\"supported\":[");
        boolean first = true;
        for (int p : r.supported) { if (!first) o.append(','); first = false; o.append(q(Obd.hex2(p))); }
        o.append("],\"ecus\":{");
        first = true;
        for (Map.Entry<String, TreeSet<Integer>> e : r.byEcu.entrySet()) {
            if (!first) o.append(','); first = false;
            o.append(q(e.getKey())).append(":[");
            boolean f2 = true;
            for (int p : e.getValue()) { if (!f2) o.append(','); f2 = false; o.append(q(Obd.hex2(p))); }
            o.append(']');
        }
        o.append("},\"mode09_supported\":[");
        first = true;
        for (int p : r.mode09) { if (!first) o.append(','); first = false; o.append(q(Obd.hex2(p))); }
        o.append("],\"values\":{");
        first = true;
        for (Map.Entry<Integer, List<Obd.Frame>> e : r.values.entrySet()) {
            Obd.Frame f = e.getValue().get(0);
            if (!first) o.append(','); first = false;
            String dec = Obd.decode(e.getKey(), f.data);
            o.append(q(Obd.hex2(e.getKey()))).append(":{\"name\":").append(q(Obd.name(e.getKey())))
             .append(",\"ecu\":").append(q(f.ecu)).append(",\"raw\":").append(q(Obd.bytes(f.data)))
             .append(",\"value\":").append(dec == null ? "null" : q(dec)).append('}');
        }
        o.append("}");
        o.append(",\"dtc_stored\":"); dtcJson(r.dtcStored, o);
        o.append(",\"dtc_pending\":"); dtcJson(r.dtcPending, o);
        o.append(",\"dtc_permanent\":"); dtcJson(r.dtcPermanent, o);
        if (r.clearAsked) {
            o.append(",\"clear\":{\"outcome\":").append(q(r.clearOutcome)).append(",\"reply\":").append(q(r.clearReply))
             .append(",\"after_stored\":"); dtcJson(r.afterStored, o);
            o.append(",\"after_pending\":"); dtcJson(r.afterPending, o);
            o.append('}');
        }
    }

    private static void dtcJson(Map<String, List<String>> m, StringBuilder o) {
        o.append('{');
        boolean first = true;
        for (Map.Entry<String, List<String>> e : m.entrySet()) {
            if (!first) o.append(','); first = false;
            o.append(q(e.getKey())).append(":[");
            boolean f2 = true;
            for (String c : e.getValue()) { if (!f2) o.append(','); f2 = false; o.append(q(c)); }
            o.append(']');
        }
        o.append('}');
    }

    public static String q(String s) {
        if (s == null) return "null";
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') sb.append('\\').append(c);
            else if (c < 0x20) sb.append(String.format(Locale.US, "\\u%04x", (int) c));
            else sb.append(c);
        }
        return sb.append('"').toString();
    }
}
