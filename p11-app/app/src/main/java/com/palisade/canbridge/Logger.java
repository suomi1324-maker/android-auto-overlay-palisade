package com.palisade.canbridge;

import android.content.Context;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * raw CAN 로그 저장(상관분석·오프라인 재생용).
 * 앱 전용 저장소(getExternalFilesDir) → 권한 불필요. CSV: wallMs,tsUs,id,ext,dlc,dataHex
 */
public class Logger {
    private BufferedWriter w;
    private File file;
    private long lines;

    public synchronized boolean start(Context ctx) {
        try {
            String name = "canlog_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
                    .format(new Date()) + ".csv";
            File dir = ctx.getExternalFilesDir("canlogs");
            if (dir != null && !dir.exists()) dir.mkdirs();
            file = new File(dir, name);
            w = new BufferedWriter(new FileWriter(file));
            w.write("wallMs,tsUs,id,ext,dlc,data\n");
            lines = 0;
            return true;
        } catch (Exception e) { w = null; return false; }
    }

    public synchronized void log(CanFrame f) {
        if (w == null) return;
        try {
            w.write(f.rxWallMs + "," + f.tsUs + "," + f.idHex() + "," + (f.ext ? 1 : 0)
                    + "," + f.dlc + "," + f.dataHex().replace(" ", "") + "\n");
            if ((++lines & 0x1FF) == 0) w.flush();
        } catch (Exception ignored) {}
    }

    public synchronized String stop() {
        if (w == null) return null;
        try { w.flush(); w.close(); } catch (Exception ignored) {}
        w = null;
        return file != null ? file.getAbsolutePath() : null;
    }

    public synchronized boolean isRunning() { return w != null; }
    public synchronized long count() { return lines; }
}
