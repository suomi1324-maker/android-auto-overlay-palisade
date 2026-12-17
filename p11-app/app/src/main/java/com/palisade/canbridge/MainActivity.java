package com.palisade.canbridge;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.hoho.android.usbserial.driver.UsbSerialDriver;
import com.hoho.android.usbserial.driver.UsbSerialPort;
import com.hoho.android.usbserial.driver.UsbSerialProber;
import com.hoho.android.usbserial.util.SerialInputOutputManager;

import java.util.List;

/**
 * P11 수신앱 v0 — ESP32(CH340)에서 USB 시리얼로 CAN 프레임 받아 표시·로깅.
 * 1단계: raw ID·Hz·DATA 그대로. (디코드는 2단계에서 추가)
 */
public class MainActivity extends AppCompatActivity implements SerialInputOutputManager.Listener {

    private static final String ACTION_USB_PERMISSION = "com.palisade.canbridge.USB_PERMISSION";
    private static final int BAUD = 921600;   // ESP32 펌웨어와 일치

    private final FrameParser parser = new FrameParser();
    private final LiveStore store = new LiveStore();
    private final Logger logger = new Logger();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private UsbManager usbManager;
    private UsbSerialPort port;
    private SerialInputOutputManager ioManager;
    private RowAdapter adapter;

    private TextView status;
    private Button btnConnect, btnLog, btnPause;
    private volatile boolean paused = false;
    private long totalFrames = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        usbManager = (UsbManager) getSystemService(Context.USB_SERVICE);

        status = findViewById(R.id.status);
        btnConnect = findViewById(R.id.btnConnect);
        btnLog = findViewById(R.id.btnLog);
        btnPause = findViewById(R.id.btnPause);

        RecyclerView list = findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter = new RowAdapter();
        list.setAdapter(adapter);

        btnConnect.setOnClickListener(v -> connect());
        btnLog.setOnClickListener(v -> toggleLog());
        btnPause.setOnClickListener(v -> {
            paused = !paused;
            btnPause.setText(paused ? "재개" : "일시정지");
        });

        registerReceiver(usbReceiver, new IntentFilter(ACTION_USB_PERMISSION));

        // UI는 4Hz로 갱신(프레임마다 새로고침하면 과부하)
        ui.postDelayed(refresh, 250);

        // USB 꽂힌 채 실행되면 자동 연결 시도
        connect();
    }

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            adapter.setRows(store.snapshot());
            status.setText(String.format("%s · ID %d종 · 누적 %d프레임%s",
                    port != null ? "연결됨" : "연결 안 됨",
                    store.idCount(), totalFrames,
                    logger.isRunning() ? " · 로그중(" + logger.count() + ")" : ""));
            ui.postDelayed(this, 250);
        }
    };

    private void connect() {
        List<UsbSerialDriver> drivers = UsbSerialProber.getDefaultProber().findAllDrivers(usbManager);
        if (drivers.isEmpty()) { toast("ESP32(USB 시리얼)를 못 찾음. 케이블/OTG 확인"); return; }
        UsbSerialDriver driver = drivers.get(0);
        if (!usbManager.hasPermission(driver.getDevice())) {
            PendingIntent pi = PendingIntent.getBroadcast(this, 0,
                    new Intent(ACTION_USB_PERMISSION).setPackage(getPackageName()),
                    PendingIntent.FLAG_MUTABLE);
            usbManager.requestPermission(driver.getDevice(), pi);
            return;
        }
        openPort(driver);
    }

    private void openPort(UsbSerialDriver driver) {
        try {
            UsbDeviceConnection conn = usbManager.openDevice(driver.getDevice());
            if (conn == null) { toast("USB 열기 실패"); return; }
            port = driver.getPorts().get(0);
            port.open(conn);
            port.setParameters(BAUD, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE);
            ioManager = new SerialInputOutputManager(port, this);
            ioManager.start();
            toast("연결됨");
        } catch (Exception e) {
            toast("연결 오류: " + e.getMessage());
            port = null;
        }
    }

    private void toggleLog() {
        if (logger.isRunning()) {
            String path = logger.stop();
            btnLog.setText("로그 시작");
            toast("로그 저장: " + path);
        } else {
            if (logger.start(this)) btnLog.setText("로그 중지");
            else toast("로그 시작 실패");
        }
    }

    // ===== SerialInputOutputManager.Listener =====
    @Override
    public void onNewData(byte[] data) {
        if (paused) return;
        List<CanFrame> frames = parser.feed(data, data.length);
        for (CanFrame f : frames) {
            store.update(f);
            logger.log(f);
            totalFrames++;
        }
    }

    @Override
    public void onRunError(Exception e) {
        ui.post(() -> { toast("수신 끊김: " + e.getMessage()); port = null; });
    }

    private final BroadcastReceiver usbReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (ACTION_USB_PERMISSION.equals(i.getAction())) connect();
        }
    };

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try { if (ioManager != null) ioManager.stop(); } catch (Exception ignored) {}
        try { if (port != null) port.close(); } catch (Exception ignored) {}
        try { unregisterReceiver(usbReceiver); } catch (Exception ignored) {}
        logger.stop();
    }
}
