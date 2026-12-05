package com.palisade.obd;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothProfile;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * BLE OBD 어댑터(ELM327 BLE 판) 통로. 알림(notify) 특성으로 받고 쓰기(write) 특성으로 보냅니다.
 * 알려진 UUID 를 먼저 찾고, 없으면 알림·쓰기 특성을 함께 가진 첫 서비스를 씁니다.
 */
final class GattLink implements Elm.Link {
    private static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private static final String[][] KNOWN = {
        // 서비스, 받기(notify), 보내기(write)
        { "0000fff0", "0000fff1", "0000fff2" },
        { "0000ffe0", "0000ffe1", "0000ffe1" },
        { "000018f0", "00002af0", "00002af1" },
        { "e7810a71-73ae-499d-8c15-faa9aef0c3f2", "bef8d6c9-9c21-4c9e-b632-bd58c1009f9f", "bef8d6c9-9c21-4c9e-b632-bd58c1009f9f" },
    };

    private final LinkedBlockingQueue<byte[]> inbox = new LinkedBlockingQueue<byte[]>();
    private final LinkedBlockingQueue<String> events = new LinkedBlockingQueue<String>();
    private byte[] pending;
    private int pendingOff;
    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic rx, tx;
    final StringBuilder services = new StringBuilder();

    private final BluetoothGattCallback cb = new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(BluetoothGatt g, int status, int state) {
            events.offer(state == BluetoothProfile.STATE_CONNECTED ? "connected" : "disconnected:" + status);
        }
        @Override public void onServicesDiscovered(BluetoothGatt g, int status) { events.offer("services:" + status); }
        @Override public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int status) { events.offer("desc:" + status); }
        @Override public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int status) { events.offer("write:" + status); }
        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
            byte[] v = c.getValue();
            if (v != null && v.length > 0) inbox.offer(v.clone());
        }
    };

    /** 연결 → 서비스 찾기 → 알림 켜기. 실패하면 IOException (이유 포함). */
    void open(BluetoothDevice d, StringBuilder log) throws IOException {
        gatt = d.connectGatt(null, false, cb);
        if (gatt == null) throw new IOException("connectGatt 가 null (BLE GATT 서비스 없음)");
        String e = await("connected", "disconnected", 15000);
        if (!"connected".equals(e)) throw new IOException("BLE 연결 실패: " + e);
        if (!gatt.discoverServices()) throw new IOException("서비스 찾기 시작 실패");
        e = await("services", "disconnected", 15000);
        if (e == null || !e.equals("services:0")) throw new IOException("서비스 찾기 실패: " + e);
        List<BluetoothGattService> list = gatt.getServices();
        for (BluetoothGattService s : list) {
            services.append("  서비스 ").append(s.getUuid()).append('\n');
            for (BluetoothGattCharacteristic c : s.getCharacteristics()) {
                services.append("    특성 ").append(c.getUuid()).append(" 속성 0x").append(Integer.toHexString(c.getProperties())).append('\n');
            }
        }
        pick(list);
        if (rx == null || tx == null) throw new IOException("ELM 통로로 쓸 알림·쓰기 특성을 찾지 못함");
        log.append("BLE 통로: 받기 ").append(rx.getUuid()).append(", 보내기 ").append(tx.getUuid()).append('\n');
        if (!gatt.setCharacteristicNotification(rx, true)) throw new IOException("알림 켜기 실패");
        BluetoothGattDescriptor cccd = rx.getDescriptor(CCCD);
        if (cccd != null) {
            boolean indicate = (rx.getProperties() & BluetoothGattCharacteristic.PROPERTY_NOTIFY) == 0;
            cccd.setValue(indicate ? BluetoothGattDescriptor.ENABLE_INDICATION_VALUE : BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
            if (gatt.writeDescriptor(cccd)) await("desc", "disconnected", 5000);
        }
    }

    private void pick(List<BluetoothGattService> list) {
        for (String[] k : KNOWN) {
            for (BluetoothGattService s : list) {
                if (!s.getUuid().toString().toLowerCase(Locale.US).startsWith(k[0])) continue;
                BluetoothGattCharacteristic r = null, t = null;
                for (BluetoothGattCharacteristic c : s.getCharacteristics()) {
                    String u = c.getUuid().toString().toLowerCase(Locale.US);
                    if (u.startsWith(k[1]) && canNotify(c)) r = c;
                    if (u.startsWith(k[2]) && canWrite(c)) t = c;
                }
                if (r != null && t != null) { rx = r; tx = t; return; }
            }
        }
        for (BluetoothGattService s : list) {
            String su = s.getUuid().toString().toLowerCase(Locale.US);
            if (su.startsWith("00001800") || su.startsWith("00001801") || su.startsWith("0000180a")) continue;
            BluetoothGattCharacteristic r = null, t = null;
            for (BluetoothGattCharacteristic c : s.getCharacteristics()) {
                if (r == null && canNotify(c)) r = c;
                if (t == null && canWrite(c)) t = c;
            }
            if (r != null && t != null) { rx = r; tx = t; return; }
        }
    }

    private static boolean canNotify(BluetoothGattCharacteristic c) {
        return (c.getProperties() & (BluetoothGattCharacteristic.PROPERTY_NOTIFY | BluetoothGattCharacteristic.PROPERTY_INDICATE)) != 0;
    }

    private static boolean canWrite(BluetoothGattCharacteristic c) {
        return (c.getProperties() & (BluetoothGattCharacteristic.PROPERTY_WRITE | BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0;
    }

    private String await(String want, String fail, long ms) {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            try {
                String e = events.poll(Math.max(1, end - System.currentTimeMillis()), TimeUnit.MILLISECONDS);
                if (e == null) return null;
                if (e.startsWith(want) || e.startsWith(fail)) return e;
            } catch (InterruptedException ie) { return null; }
        }
        return null;
    }

    @Override
    public void write(byte[] b) throws IOException {
        boolean noResp = (tx.getProperties() & BluetoothGattCharacteristic.PROPERTY_WRITE) == 0;
        tx.setWriteType(noResp ? BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE : BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
        for (int off = 0; off < b.length; off += 20) {
            byte[] chunk = new byte[Math.min(20, b.length - off)];
            System.arraycopy(b, off, chunk, 0, chunk.length);
            tx.setValue(chunk);
            if (!gatt.writeCharacteristic(tx)) throw new IOException("BLE 쓰기 실패");
            String e = await("write", "disconnected", 2000);
            if (e != null && e.startsWith("disconnected")) throw new IOException("BLE 연결 끊김");
        }
    }

    @Override
    public int read(byte[] buf, int timeoutMs) throws IOException {
        if (pending == null) {
            try { pending = inbox.poll(timeoutMs, TimeUnit.MILLISECONDS); } catch (InterruptedException e) { return 0; }
            pendingOff = 0;
            if (pending == null) return 0;
        }
        int n = Math.min(buf.length, pending.length - pendingOff);
        System.arraycopy(pending, pendingOff, buf, 0, n);
        pendingOff += n;
        if (pendingOff >= pending.length) pending = null;
        return n;
    }

    void close() {
        if (gatt == null) return;
        try { gatt.disconnect(); } catch (Throwable t) { /* 무시 */ }
        try { gatt.close(); } catch (Throwable t) { /* 무시 */ }
    }
}
