package com.palisade.canbridge;

import java.util.ArrayList;
import java.util.List;

/**
 * ESP32 USB 시리얼 바이트 스트림 → CanFrame.
 * 포맷: 0xAA 0x55 | ts_us(4 LE) | id(4 LE, bit31=ext,bit30=rtr) | dlc(1) | data(dlc) | crc8(1)
 * 스트림이 중간에 잘려도 싱크(0xAA 0x55)로 재동기화.
 */
public class FrameParser {

    private final byte[] buf = new byte[4096];
    private int len = 0;

    /** 들어온 바이트를 넣고, 완성된 프레임들을 반환. */
    public List<CanFrame> feed(byte[] in, int n) {
        List<CanFrame> out = new ArrayList<>();
        if (len + n > buf.length) len = 0;          // 오버플로 방어: 버림
        System.arraycopy(in, 0, buf, len, n);
        len += n;

        int i = 0;
        while (true) {
            // 싱크 찾기
            while (i + 1 < len && !((buf[i] & 0xFF) == 0xAA && (buf[i + 1] & 0xFF) == 0x55)) i++;
            if (i + 1 >= len) break;                // 싱크 못 찾음
            // 최소 헤더: 2+4+4+1 = 11, dlc 읽어야 길이 확정
            if (len - i < 11) break;                // 더 받아야 함
            int dlc = buf[i + 10] & 0xFF;
            if (dlc > 8) { i += 1; continue; }       // 깨진 싱크, 한 칸 밀기
            int total = 11 + dlc + 1;                // +crc8
            if (len - i < total) break;              // 데이터/crc 더 받아야 함

            CanFrame f = new CanFrame();
            int p = i + 2;
            f.tsUs = u32(buf, p); p += 4;
            int rawId = (int) u32(buf, p); p += 4;
            f.ext = (rawId & 0x80000000) != 0;
            f.rtr = (rawId & 0x40000000) != 0;
            f.id  = rawId & 0x1FFFFFFF;
            f.dlc = dlc; p += 1;
            f.data = new byte[dlc];
            System.arraycopy(buf, p, f.data, 0, dlc); p += dlc;
            int crc = buf[p] & 0xFF;
            if (crc == crc8(buf, i + 6, 4 + 1 + dlc)) {   // id+dlc+data
                f.rxWallMs = System.currentTimeMillis();
                out.add(f);
            }
            i += total;
        }
        // 소비하고 남은 꼬리를 앞으로 당김
        int rem = len - i;
        if (rem > 0 && i > 0) System.arraycopy(buf, i, buf, 0, rem);
        len = Math.max(rem, 0);
        return out;
    }

    private static long u32(byte[] b, int o) {
        return (b[o] & 0xFFL) | ((b[o + 1] & 0xFFL) << 8)
                | ((b[o + 2] & 0xFFL) << 16) | ((b[o + 3] & 0xFFL) << 24);
    }

    private static int crc8(byte[] b, int o, int n) {
        int c = 0;
        for (int k = 0; k < n; k++) c ^= (b[o + k] & 0xFF);
        return c;
    }
}
