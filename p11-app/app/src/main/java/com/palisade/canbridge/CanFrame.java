package com.palisade.canbridge;

/** CAN 프레임 1개. */
public class CanFrame {
    public long tsUs;       // ESP32 micros() 타임스탬프
    public int  id;         // 29비트 ID
    public boolean ext;     // 확장 ID
    public boolean rtr;     // RTR
    public int  dlc;        // 0..8
    public byte[] data;     // dlc 바이트
    public long rxWallMs;   // P11 수신 시각(상관분석·로그용)

    public String idHex() {
        return ext ? String.format("%08X", id) : String.format("%03X", id);
    }

    public String dataHex() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < dlc; i++) {
            sb.append(String.format("%02X", data[i] & 0xFF));
            if (i < dlc - 1) sb.append(' ');
        }
        return sb.toString();
    }
}
