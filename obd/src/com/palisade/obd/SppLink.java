package com.palisade.obd;

import android.bluetooth.BluetoothSocket;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** 클래식 블루투스 SPP(RFCOMM) 소켓 위의 통로. */
final class SppLink implements Elm.Link {
    private final BluetoothSocket sock;
    private final InputStream in;
    private final OutputStream out;

    SppLink(BluetoothSocket sock) throws IOException {
        this.sock = sock;
        this.in = sock.getInputStream();
        this.out = sock.getOutputStream();
    }

    @Override
    public void write(byte[] b) throws IOException {
        out.write(b);
        out.flush();
    }

    @Override
    public int read(byte[] buf, int timeoutMs) throws IOException {
        long end = System.currentTimeMillis() + timeoutMs;
        while (true) {
            int n = in.available();
            if (n > 0) return in.read(buf, 0, Math.min(n, buf.length));
            if (!sock.isConnected()) return -1;
            if (System.currentTimeMillis() >= end) return 0;
            try { Thread.sleep(10); } catch (InterruptedException e) { return 0; }
        }
    }

    void close() {
        try { sock.close(); } catch (IOException e) { /* 이미 닫힘 */ }
    }
}
