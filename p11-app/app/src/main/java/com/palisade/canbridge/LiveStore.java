package com.palisade.canbridge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * CAN ID 별 최신 프레임 + 수신 빈도(Hz) 집계.
 * (설계문서 shim 값 테이블과 같은 구조 — 나중에 디코드/주입이 이 테이블을 공유)
 */
public class LiveStore {

    public static class Row {
        public int id;
        public boolean ext;
        public int dlc;
        public byte[] data = new byte[0];
        public long count;      // 누적 수신 수
        public long lastMs;     // 마지막 수신(wall)
        public double hz;       // 근사 수신율
        private long windowStart;
        private long windowCount;

        public String idHex() { return ext ? String.format("%08X", id) : String.format("%03X", id); }
        public String dataHex() {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < dlc; i++) {
                sb.append(String.format("%02X", data[i] & 0xFF));
                if (i < dlc - 1) sb.append(' ');
            }
            return sb.toString();
        }
    }

    private final Map<Integer, Row> map = new HashMap<>();

    public synchronized void update(CanFrame f) {
        int key = (f.ext ? 0x20000000 : 0) | f.id;
        Row r = map.get(key);
        if (r == null) { r = new Row(); r.id = f.id; r.ext = f.ext; r.windowStart = f.rxWallMs; map.put(key, r); }
        r.dlc = f.dlc;
        r.data = f.data;
        r.count++;
        r.lastMs = f.rxWallMs;
        r.windowCount++;
        long dt = f.rxWallMs - r.windowStart;
        if (dt >= 1000) {                 // 1초 창으로 Hz 갱신
            r.hz = r.windowCount * 1000.0 / dt;
            r.windowStart = f.rxWallMs;
            r.windowCount = 0;
        }
    }

    /** ID 오름차순 스냅샷(표시용). */
    public synchronized List<Row> snapshot() {
        List<Row> list = new ArrayList<>(map.values());
        Collections.sort(list, (a, b) -> Integer.compareUnsigned(
                (a.ext ? 0x20000000 : 0) | a.id, (b.ext ? 0x20000000 : 0) | b.id));
        return list;
    }

    public synchronized int idCount() { return map.size(); }
}
