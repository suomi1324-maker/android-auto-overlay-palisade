package com.palisade.obd;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/** PC 시험용 가짜 ELM327 + 가짜 차량 (ECU 두 개: 엔진 7E8, 변속기 7E9). */
final class FakeElm implements Elm.Link {
    final List<String> received = new ArrayList<String>();
    private final ConcurrentLinkedQueue<Byte> out = new ConcurrentLinkedQueue<Byte>();
    private final StringBuilder line = new StringBuilder();
    private boolean echo = true, headers = false, spaces = true, searched = false;
    boolean vehicleOn = true;
    boolean silent = false;
    final Map<String, List<int[]>> stored = new TreeMap<String, List<int[]>>();
    final Map<String, List<int[]>> pending = new TreeMap<String, List<int[]>>();
    int clears = 0;
    final Map<String, Map<Integer, int[]>> ecus = new TreeMap<String, Map<Integer, int[]>>();

    FakeElm() {
        Map<Integer, int[]> eng = new TreeMap<Integer, int[]>();
        int[][] e = {
            { 0x01, 0x00, 0x07, 0x65, 0x00 }, { 0x03, 0x02, 0x00 }, { 0x04, 0x33 }, { 0x05, 0x7B },
            { 0x06, 0x80 }, { 0x07, 0x7E }, { 0x0B, 0x21 }, { 0x0C, 0x0C, 0x58 }, { 0x0D, 0x00 },
            { 0x0E, 0x8C }, { 0x0F, 0x36 }, { 0x10, 0x01, 0xF4 }, { 0x11, 0x26 }, { 0x1C, 0x21 },
            { 0x1F, 0x01, 0x2C }, { 0x21, 0x00, 0x00 }, { 0x2F, 0x5A }, { 0x31, 0x1F, 0x40 },
            { 0x33, 0x65 }, { 0x42, 0x37, 0x5A }, { 0x46, 0x36 }, { 0x49, 0x00 }, { 0x51, 0x04 },
            { 0x5C, 0x73 }, { 0x85, 0x00, 0x10, 0x00, 0x20, 0xB3 },
        };
        for (int[] x : e) eng.put(x[0], tail(x));
        ecus.put("7E8", eng);
        Map<Integer, int[]> tcu = new TreeMap<Integer, int[]>();
        tcu.put(0x01, new int[] { 0x00, 0x04, 0x00, 0x00 });
        tcu.put(0x0D, new int[] { 0x00 });
        ecus.put("7E9", tcu);
        List<int[]> st = new ArrayList<int[]>();
        st.add(new int[] { 0x04, 0x20 }); st.add(new int[] { 0x01, 0x71 }); st.add(new int[] { 0x03, 0x00 });
        stored.put("7E8", st);
        stored.put("7E9", new ArrayList<int[]>());
        List<int[]> pe = new ArrayList<int[]>();
        pe.add(new int[] { 0x01, 0x71 });
        pending.put("7E8", pe);
        pending.put("7E9", new ArrayList<int[]>());
    }

    void engineOff() { ecus.get("7E8").put(0x0C, new int[] { 0x00, 0x00 }); }

    private String dtcReply(int svc, Map<String, List<int[]>> m) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, List<int[]>> e : m.entrySet()) {
            int[] d = new int[2 + e.getValue().size() * 2];
            d[0] = svc; d[1] = e.getValue().size();
            for (int i = 0; i < e.getValue().size(); i++) { d[2 + i * 2] = e.getValue().get(i)[0]; d[3 + i * 2] = e.getValue().get(i)[1]; }
            if (sb.length() > 0) sb.append('\r');
            if (d.length <= 7) sb.append(frame(e.getKey(), d));
            else {   // ISO-TP: 첫 프레임 + 이어지는 프레임
                List<String> lines = new ArrayList<String>();
                StringBuilder ff = new StringBuilder();
                int[] first = new int[8];
                first[0] = 0x10; first[1] = d.length;
                for (int i = 0; i < 6; i++) first[2 + i] = d[i];
                lines.add(raw(e.getKey(), first));
                int idx = 6, seq = 1;
                while (idx < d.length) {
                    int[] cf = new int[8];
                    cf[0] = 0x20 | (seq++ & 0xF);
                    for (int i = 1; i < 8; i++) cf[i] = idx < d.length ? d[idx++] : 0;
                    lines.add(raw(e.getKey(), cf));
                }
                for (int i = 0; i < lines.size(); i++) { if (i > 0) sb.append('\r'); sb.append(lines.get(i)); }
            }
        }
        return sb.toString();
    }

    private String raw(String ecu, int[] d) {
        StringBuilder sb = new StringBuilder(ecu);
        for (int x : d) { if (spaces) sb.append(' '); sb.append(String.format("%02X", x)); }
        return sb.toString();
    }

    private static int[] tail(int[] x) {
        int[] v = new int[x.length - 1];
        System.arraycopy(x, 1, v, 0, v.length);
        return v;
    }

    /** ECU 의 지원 목록 바이트 (base 다음 32개 + 다음 범위가 있으면 그 표시). */
    static int[] bitmap(Map<Integer, int[]> pids, int base) {
        int[] b = new int[4];
        int max = 0;
        for (int p : pids.keySet()) max = Math.max(max, p);
        for (int i = 1; i <= 32; i++) {
            int pid = base + i;
            boolean has = pids.containsKey(pid) || (i == 32 && max > pid);
            if (has) b[(i - 1) / 8] |= 0x80 >> ((i - 1) % 8);
        }
        return b;
    }

    @Override
    public synchronized void write(byte[] b) {
        for (byte x : b) {
            char c = (char) x;
            if (c == '\r') { handle(line.toString()); line.setLength(0); }
            else line.append(c);
        }
    }

    @Override
    public int read(byte[] buf, int timeoutMs) {
        int n = 0;
        while (n < buf.length) {
            Byte x = out.poll();
            if (x == null) break;
            buf[n++] = x;
        }
        if (n == 0) { try { Thread.sleep(Math.min(timeoutMs, 2)); } catch (InterruptedException e) { /* */ } }
        return n;
    }

    private void emit(String s) {
        for (byte x : s.getBytes()) out.add(x);
    }

    private void handle(String raw) {
        String c = raw.replace(" ", "").toUpperCase(Locale.US);
        received.add(c);
        if (silent) return;
        if (echo) emit(raw + "\r");
        String resp = respond(c);
        emit(resp + "\r\r>");
    }

    private String respond(String c) {
        if (c.equals("ATZ")) { echo = true; headers = false; spaces = true; searched = false; return "\r\rELM327 v1.5"; }
        if (c.equals("ATE0")) { echo = false; return "OK"; }
        if (c.equals("ATH1")) { headers = true; return "OK"; }
        if (c.equals("ATH0")) { headers = false; return "OK"; }
        if (c.equals("ATS0")) { spaces = false; return "OK"; }
        if (c.equals("ATL0") || c.equals("ATAT1") || c.equals("ATSP0")) return "OK";
        if (c.equals("ATI")) return "ELM327 v1.5";
        if (c.equals("AT@1")) return "OBDII to RS232 Interpreter";
        if (c.equals("ATRV")) return "12.6V";
        if (c.equals("ATDPN")) return "A6";
        if (c.equals("ATDP")) return "AUTO, ISO 15765-4 (CAN 11/500)";
        if (c.startsWith("AT")) return "?";
        if (!vehicleOn) return "SEARCHING...\rUNABLE TO CONNECT";
        String prefix = "";
        if (!searched) { searched = true; prefix = "SEARCHING...\r"; }
        StringBuilder sb = new StringBuilder();
        if (c.startsWith("01") && c.length() == 4) {
            int pid = Integer.parseInt(c.substring(2), 16);
            for (Map.Entry<String, Map<Integer, int[]>> e : ecus.entrySet()) {
                int[] v;
                if (pid % 0x20 == 0) {
                    boolean any = pid == 0;
                    for (int p : e.getValue().keySet()) if (p > pid) any = true;
                    if (!any) continue;
                    v = bitmap(e.getValue(), pid);
                } else {
                    v = e.getValue().get(pid);
                    if (v == null) continue;
                }
                int[] d = new int[v.length + 2];
                d[0] = 0x41; d[1] = pid;
                System.arraycopy(v, 0, d, 2, v.length);
                if (sb.length() > 0) sb.append('\r');
                sb.append(frame(e.getKey(), d));
            }
        } else if (c.equals("03")) {
            sb.append(dtcReply(0x43, stored));
        } else if (c.equals("07")) {
            sb.append(dtcReply(0x47, pending));
        } else if (c.equals("0A")) {
            sb.append(frame("7E8", new int[] { 0x4A, 0x00 }));
        } else if (c.equals("04")) {
            int[] rpm = ecus.get("7E8").get(0x0C);
            if (rpm[0] != 0 || rpm[1] != 0) return prefix + frame("7E8", new int[] { 0x7F, 0x04, 0x22 });
            clears++;
            for (List<int[]> l : stored.values()) l.clear();
            for (List<int[]> l : pending.values()) l.clear();
            sb.append(frame("7E8", new int[] { 0x44 })).append('\r').append(frame("7E9", new int[] { 0x44 }));
        } else if (c.equals("0900")) {
            sb.append(frame("7E8", new int[] { 0x49, 0x00, 0x54, 0x40, 0x00, 0x00 }));
        } else {
            return "?";
        }
        return prefix + (sb.length() == 0 ? "NO DATA" : sb.toString());
    }

    private String frame(String ecu, int[] d) {
        List<String> parts = new ArrayList<String>();
        if (headers) { parts.add(ecu); parts.add(String.format("%02X", d.length)); }
        for (int x : d) parts.add(String.format("%02X", x));
        StringBuilder sb = new StringBuilder();
        for (String p : parts) { if (spaces && sb.length() > 0) sb.append(' '); sb.append(p); }
        return sb.toString();
    }
}
