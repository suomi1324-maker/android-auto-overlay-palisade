package com.palisade.obd;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** OBD-II Mode 01 이름·해석과 ELM327 응답 줄 해석. 안드로이드에 의존하지 않습니다 (PC 시험용). */
public final class Obd {
    private Obd() {}

    /** 한 ECU 가 보낸 한 프레임. */
    public static final class Frame {
        public final String ecu;    // 예: 7E8 (헤더를 못 읽으면 "?")
        public final int[] data;    // 서비스 바이트부터 (예: 41 0C 1A F8)
        Frame(String ecu, int[] data) { this.ecu = ecu; this.data = data; }
    }

    /**
     * ELM 응답(여러 줄)을 프레임으로 나눕니다.
     * @param protocol ATDPN 결과에서 A 를 뺀 숫자 (6·8 = CAN 11비트, 7·9 = CAN 29비트, 1~5 = 옛 방식). 모르면 0.
     * @param headers  ATH1 상태
     */
    public static List<Frame> frames(String response, int protocol, boolean headers) {
        List<Frame> out = new ArrayList<Frame>();
        if (response == null) return out;
        for (String raw : response.split("[\r\n]+")) {
            String l = raw.replace(" ", "").trim().toUpperCase(Locale.US);
            if (l.length() < 4 || !l.matches("[0-9A-F]+")) continue;
            String ecu = "?";
            String body = l;
            boolean can = protocol >= 6 && protocol <= 9 || protocol == 0 && headers && (l.length() % 2 == 1);
            if (headers) {
                int hl;
                if (can) hl = (protocol == 7 || protocol == 9) ? 8 : (protocol == 0 ? (l.length() % 2 == 1 ? 3 : 8) : 3);
                else hl = 6;
                if (l.length() <= hl + 2) continue;
                ecu = l.substring(0, hl);
                body = l.substring(hl);
                if (can) body = body.substring(2);                    // PCI (길이) 바이트
                else if (body.length() >= 4) body = body.substring(0, body.length() - 2); // 체크섬
                if (!can && ecu.length() == 6) ecu = ecu.substring(4); // 옛 방식: 보낸 곳 주소
            } else if (l.length() % 2 == 1) {
                continue;
            }
            if (body.length() % 2 == 1) body = body.substring(0, body.length() - 1);
            int[] d = new int[body.length() / 2];
            for (int i = 0; i < d.length; i++) d[i] = Integer.parseInt(body.substring(i * 2, i * 2 + 2), 16);
            out.add(new Frame(ecu, d));
        }
        return out;
    }

    /**
     * 여러 프레임에 걸친 응답(ISO-TP)을 ECU 별 완성된 메시지로 모읍니다. 고장코드처럼 7바이트를 넘는 응답용.
     * CAN 이 아니면 줄마다 한 메시지(frames 와 같음).
     */
    public static List<Frame> messages(String response, int protocol, boolean headers) {
        boolean can = protocol >= 6 && protocol <= 9;
        if (!can || response == null) return frames(response, protocol, headers);
        List<Frame> out = new ArrayList<Frame>();
        if (!headers) {
            // ELM 형식: 여러 프레임이면 "00A" 다음 "0: ..", "1: .." 줄. 한 프레임이면 그대로.
            StringBuilder multi = null;
            int want = -1;
            for (String raw : response.split("[\r\n]+")) {
                String l = raw.replace(" ", "").trim().toUpperCase(Locale.US);
                if (l.matches("[0-9A-F]{3}")) { multi = new StringBuilder(); want = Integer.parseInt(l, 16); continue; }
                if (multi != null && l.matches("[0-9A-F]:[0-9A-F]+")) { multi.append(l.substring(2)); continue; }
                if (l.matches("[0-9A-F]+") && l.length() % 2 == 0 && l.length() >= 4) out.add(new Frame("?", hexBytes(l, -1)));
            }
            if (multi != null && multi.length() > 0) out.add(new Frame("?", hexBytes(multi.toString(), want)));
            return out;
        }
        int hl = (protocol == 7 || protocol == 9) ? 8 : 3;
        java.util.Map<String, StringBuilder> buf = new java.util.HashMap<String, StringBuilder>();
        java.util.Map<String, Integer> len = new java.util.HashMap<String, Integer>();
        for (String raw : response.split("[\r\n]+")) {
            String l = raw.replace(" ", "").trim().toUpperCase(Locale.US);
            if (l.length() < hl + 2 || !l.matches("[0-9A-F]+")) continue;
            String ecu = l.substring(0, hl);
            String body = l.substring(hl);
            int pci = Integer.parseInt(body.substring(0, 2), 16);
            int type = pci >> 4;
            if (type == 0) {
                out.add(new Frame(ecu, hexBytes(body.substring(2), pci & 0xF)));
            } else if (type == 1 && body.length() >= 4) {
                len.put(ecu, ((pci & 0xF) << 8) | Integer.parseInt(body.substring(2, 4), 16));
                buf.put(ecu, new StringBuilder(body.substring(4)));
            } else if (type == 2 && buf.containsKey(ecu)) {
                StringBuilder b = buf.get(ecu);
                b.append(body.substring(2));
                if (b.length() / 2 >= len.get(ecu)) {
                    out.add(new Frame(ecu, hexBytes(b.toString(), len.get(ecu))));
                    buf.remove(ecu);
                }
            }
        }
        for (java.util.Map.Entry<String, StringBuilder> e : buf.entrySet()) {   // 덜 온 메시지도 받은 만큼
            out.add(new Frame(e.getKey(), hexBytes(e.getValue().toString(), -1)));
        }
        return out;
    }

    private static int[] hexBytes(String h, int max) {
        int n = h.length() / 2;
        if (max >= 0) n = Math.min(n, max);
        int[] d = new int[n];
        for (int i = 0; i < n; i++) d[i] = Integer.parseInt(h.substring(i * 2, i * 2 + 2), 16);
        return d;
    }

    /** 고장코드 응답(43·47·4A) → ECU 별 코드 목록 (예 P0420). 코드가 없는 ECU 는 빈 목록. */
    public static java.util.Map<String, List<String>> dtcs(String response, int protocol, boolean headers, int svc) {
        java.util.Map<String, List<String>> out = new java.util.TreeMap<String, List<String>>();
        boolean can = protocol >= 6 && protocol <= 9;
        for (Frame f : messages(response, protocol, headers)) {
            if (f.data.length < 1 || f.data[0] != svc) continue;
            List<String> list = out.get(f.ecu);
            if (list == null) { list = new ArrayList<String>(); out.put(f.ecu, list); }
            int start = can ? 2 : 1;
            if (can && f.data.length == 1) continue;
            for (int i = start; i + 1 < f.data.length; i += 2) {
                int a = f.data[i], b = f.data[i + 1];
                if (a == 0 && b == 0) continue;
                list.add(dtc(a, b));
            }
        }
        return out;
    }

    public static String dtc(int a, int b) {
        char sys = "PCBU".charAt(a >> 6);
        return sys + Integer.toString((a >> 4) & 3) + Integer.toHexString(a & 0xF).toUpperCase(Locale.US)
            + hex2(b);
    }

    /** 응답 안에서 Mode 01 PID 의 값 바이트만 ECU 별로 꺼냅니다. */
    public static List<Frame> mode01(List<Frame> frames, int pid) {
        List<Frame> out = new ArrayList<Frame>();
        for (Frame f : frames) {
            if (f.data.length >= 3 && f.data[0] == 0x41 && f.data[1] == pid) {
                int[] v = new int[f.data.length - 2];
                System.arraycopy(f.data, 2, v, 0, v.length);
                out.add(new Frame(f.ecu, v));
            }
        }
        return out;
    }

    /** 지원 목록 4바이트 → 지원 PID 번호들. base = 0x00, 0x20, ... */
    public static List<Integer> bitmap(int base, int[] v) {
        List<Integer> out = new ArrayList<Integer>();
        for (int i = 0; i < 32 && i / 8 < v.length; i++) {
            if ((v[i / 8] & (0x80 >> (i % 8))) != 0) out.add(base + i + 1);
        }
        return out;
    }

    public static boolean isRangePid(int pid) { return pid % 0x20 == 0; }

    public static String hex2(int b) { return String.format(Locale.US, "%02X", b); }

    public static String bytes(int[] v) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < v.length; i++) { if (i > 0) sb.append(' '); sb.append(hex2(v[i])); }
        return sb.toString();
    }

    // ---- 이름 ----
    public static String name(int pid) {
        switch (pid) {
            case 0x01: return "모니터 상태(MIL·고장코드 수)";
            case 0x02: return "정지 프레임 고장코드";
            case 0x03: return "연료 계통 상태";
            case 0x04: return "엔진 부하";
            case 0x05: return "냉각수 온도";
            case 0x06: return "단기 연료 보정 B1";
            case 0x07: return "장기 연료 보정 B1";
            case 0x08: return "단기 연료 보정 B2";
            case 0x09: return "장기 연료 보정 B2";
            case 0x0A: return "연료 압력";
            case 0x0B: return "흡기 압력(MAP)";
            case 0x0C: return "엔진 회전수";
            case 0x0D: return "차속";
            case 0x0E: return "점화 시기";
            case 0x0F: return "흡기 온도";
            case 0x10: return "공기 유량(MAF)";
            case 0x11: return "스로틀 위치";
            case 0x12: return "2차 공기 상태";
            case 0x13: return "산소 센서 위치";
            case 0x1C: return "OBD 규격";
            case 0x1D: return "산소 센서 위치(2)";
            case 0x1E: return "보조 입력 상태";
            case 0x1F: return "시동 후 시간";
            case 0x21: return "경고등 켜진 뒤 주행거리";
            case 0x22: return "연료 레일 압력(상대)";
            case 0x23: return "연료 레일 압력(직분사·디젤)";
            case 0x2C: return "EGR 명령";
            case 0x2D: return "EGR 오차";
            case 0x2E: return "증발가스 퍼지 명령";
            case 0x2F: return "연료 잔량";
            case 0x30: return "고장코드 삭제 뒤 웜업 횟수";
            case 0x31: return "고장코드 삭제 뒤 주행거리";
            case 0x32: return "증발가스 계통 압력";
            case 0x33: return "대기압";
            case 0x3C: return "촉매 온도 B1S1";
            case 0x3D: return "촉매 온도 B2S1";
            case 0x3E: return "촉매 온도 B1S2";
            case 0x3F: return "촉매 온도 B2S2";
            case 0x41: return "이번 주행 모니터 상태";
            case 0x42: return "ECU 전압";
            case 0x43: return "절대 부하";
            case 0x44: return "목표 공연비(람다)";
            case 0x45: return "상대 스로틀 위치";
            case 0x46: return "외기 온도";
            case 0x47: return "스로틀 위치 B";
            case 0x49: return "가속 페달 위치 D";
            case 0x4A: return "가속 페달 위치 E";
            case 0x4B: return "가속 페달 위치 F";
            case 0x4C: return "스로틀 명령";
            case 0x4D: return "경고등 켜진 시간";
            case 0x4E: return "고장코드 삭제 뒤 시간";
            case 0x51: return "연료 종류";
            case 0x52: return "에탄올 비율";
            case 0x59: return "연료 레일 압력(절대)";
            case 0x5A: return "가속 페달 위치(상대)";
            case 0x5C: return "엔진 오일 온도";
            case 0x5D: return "분사 시기";
            case 0x5E: return "연료 소비율";
            case 0x5F: return "배출가스 규격";
            case 0x61: return "운전자 요구 토크";
            case 0x62: return "실제 엔진 토크";
            case 0x63: return "기준 엔진 토크";
            case 0x64: return "엔진 토크 비율 데이터";
            case 0x65: return "보조 입출력";
            case 0x66: return "공기 유량 센서";
            case 0x67: return "냉각수 온도(센서별)";
            case 0x68: return "흡기 온도(센서별)";
            case 0x69: return "EGR 명령·위치";
            case 0x6A: return "디젤 흡기 유량";
            case 0x6B: return "EGR 온도";
            case 0x6C: return "스로틀 액추에이터";
            case 0x6D: return "연료 압력 제어";
            case 0x6E: return "분사 압력 제어";
            case 0x6F: return "터보 입구 압력";
            case 0x70: return "과급 압력 제어";
            case 0x71: return "VGT 제어";
            case 0x72: return "웨이스트게이트 제어";
            case 0x73: return "배기 압력";
            case 0x74: return "터보 회전수";
            case 0x75: return "터보 온도 A";
            case 0x76: return "터보 온도 B";
            case 0x77: return "인터쿨러 온도";
            case 0x78: return "배기 온도 B1";
            case 0x79: return "배기 온도 B2";
            case 0x7A: return "DPF 차압 B1";
            case 0x7B: return "DPF 차압 B2";
            case 0x7C: return "DPF 온도";
            case 0x7D: return "NOx NTE 상태";
            case 0x7E: return "PM NTE 상태";
            case 0x7F: return "엔진 가동 시간";
            case 0x83: return "NOx 센서";
            case 0x84: return "매니폴드 표면 온도";
            case 0x85: return "요소수(NOx 환원제) 계통";
            case 0x86: return "PM 센서";
            case 0x87: return "흡기 매니폴드 절대 압력";
            case 0x88: return "SCR 경고 상태";
            case 0x8B: return "배기 후처리 상태";
            case 0x8D: return "스로틀 위치 G";
            case 0x8E: return "엔진 마찰 토크";
            case 0x9A: return "하이브리드 배터리";
            case 0x9D: return "엔진 연료율";
            case 0x9E: return "배기 유량";
            case 0x9F: return "연료 시스템 비율";
            case 0xA2: return "실린더 연료율";
            case 0xA4: return "변속기 기어";
            case 0xA5: return "디젤 배기액 투입량";
            case 0xA6: return "누적 주행거리";
            default:
                if (isRangePid(pid)) return "지원 목록 " + hex2(pid + 1) + "~" + hex2(pid + 0x20);
                if (pid >= 0x14 && pid <= 0x1B) return "산소 센서 " + (pid - 0x13);
                if (pid >= 0x24 && pid <= 0x2B) return "산소 센서(광대역) " + (pid - 0x23);
                if (pid >= 0x34 && pid <= 0x3B) return "산소 센서(전류) " + (pid - 0x33);
                if (pid >= 0x55 && pid <= 0x58) return "2차 산소 센서 보정";
                return "PID " + hex2(pid);
        }
    }

    /** 사람이 읽을 값. 모르는 PID 는 null (원시 바이트만 기록). */
    public static String decode(int pid, int[] v) {
        if (v == null || v.length == 0) return null;
        int a = v[0], b = v.length > 1 ? v[1] : 0;
        int ab = a * 256 + b;
        switch (pid) {
            case 0x01: return "경고등 " + ((a & 0x80) != 0 ? "켜짐" : "꺼짐") + ", 고장코드 " + (a & 0x7F) + "개";
            case 0x04: case 0x11: case 0x2C: case 0x2E: case 0x2F: case 0x45: case 0x47: case 0x49: case 0x4A:
            case 0x4B: case 0x4C: case 0x52: case 0x5A: case 0x8D:
                return f1(a * 100.0 / 255) + " %";
            case 0x05: case 0x0F: case 0x46: case 0x5C: return (a - 40) + " °C";
            case 0x06: case 0x07: case 0x08: case 0x09: return f1((a - 128) * 100.0 / 128) + " %";
            case 0x0A: return (a * 3) + " kPa";
            case 0x0B: case 0x33: return a + " kPa";
            case 0x0C: return v.length > 1 ? f0(ab / 4.0) + " rpm" : null;
            case 0x0D: return a + " km/h";
            case 0x0E: return f1(a / 2.0 - 64) + " °";
            case 0x10: return v.length > 1 ? f2(ab / 100.0) + " g/s" : null;
            case 0x1C: return "규격 번호 " + a;
            case 0x1F: return v.length > 1 ? ab + " 초" : null;
            case 0x21: case 0x31: return v.length > 1 ? ab + " km" : null;
            case 0x22: return v.length > 1 ? f1(ab * 0.079) + " kPa" : null;
            case 0x23: case 0x59: return v.length > 1 ? (ab * 10) + " kPa" : null;
            case 0x30: return a + " 회";
            case 0x3C: case 0x3D: case 0x3E: case 0x3F: return v.length > 1 ? f1(ab / 10.0 - 40) + " °C" : null;
            case 0x42: return v.length > 1 ? f2(ab / 1000.0) + " V" : null;
            case 0x43: return v.length > 1 ? f1(ab * 100.0 / 255) + " %" : null;
            case 0x44: return v.length > 1 ? f3(ab * 2.0 / 65536) : null;
            case 0x4D: case 0x4E: return v.length > 1 ? ab + " 분" : null;
            case 0x51: return "종류 번호 " + a + fuelType(a);
            case 0x5D: return v.length > 1 ? f2(ab / 128.0 - 210) + " °" : null;
            case 0x5E: return v.length > 1 ? f2(ab / 20.0) + " L/h" : null;
            case 0x61: case 0x62: return (a - 125) + " %";
            case 0x63: return v.length > 1 ? ab + " Nm" : null;
            case 0x7F: return v.length >= 5 ? ((long) v[1] << 24 | (long) v[2] << 16 | (long) v[3] << 8 | v[4]) + " 초(누적)" : null;
            case 0x85: return v.length >= 5 ? "요소수 잔량 " + f1(v[4] * 100.0 / 255) + " %" : null;
            case 0xA4: return v.length >= 4 ? "기어 " + (v[1] >> 4) : null;
            case 0xA6: return v.length >= 4 ? f1(((long) a << 24 | (long) b << 16 | (long) v[2] << 8 | v[3]) / 10.0) + " km" : null;
            default: return null;
        }
    }

    private static String fuelType(int a) {
        switch (a) {
            case 1: return " (휘발유)";
            case 4: return " (디젤)";
            case 8: return " (전기)";
            case 17: return " (휘발유 하이브리드)";
            case 19: return " (디젤 하이브리드)";
            default: return "";
        }
    }

    static String f0(double d) { return String.format(Locale.US, "%.0f", d); }
    static String f1(double d) { return String.format(Locale.US, "%.1f", d); }
    static String f2(double d) { return String.format(Locale.US, "%.2f", d); }
    static String f3(double d) { return String.format(Locale.US, "%.3f", d); }
}
