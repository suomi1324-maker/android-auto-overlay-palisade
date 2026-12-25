package com.palisade.aawidget.collector;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 로그 리포트용 기록: 수집기의 오류 출력에 시각을 붙여 앱이 읽을 수 있는 파일에도 남깁니다. 밖으로 보내지 않습니다.
 * 개인정보는 앱(LogReport)이 QR 을 만들 때 가립니다.
 */
final class ReportLog extends OutputStream {
    static final int MAX = 48 * 1024;
    private final File file;
    private final OutputStream also;
    private final ByteArrayOutputStream line = new ByteArrayOutputStream();

    ReportLog(File file, OutputStream also) {
        this.file = file;
        this.also = also;
    }

    static void install(File file) {
        try {
            System.setErr(new PrintStream(new ReportLog(file, System.err), true, "UTF-8"));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public synchronized void write(int b) {
        try {
            also.write(b);
        } catch (Throwable ignored) {
        }
        line.write(b);
        if (b == '\n' || line.size() > 1000) flushLine();
    }

    private void flushLine() {
        byte[] b = line.toByteArray();
        line.reset();
        if (b.length == 0 || b[0] == '\n') return;
        try {
            if (file.length() > MAX) file.renameTo(new File(file.getPath() + ".1"));
            boolean fresh = !file.exists();
            FileOutputStream out = new FileOutputStream(file, true);
            try {
                // 들여쓴 줄(오류 위치)은 앞줄에 이어지는 내용이라 시각을 붙이지 않습니다.
                if (b[0] != '\t' && b[0] != ' ') out.write(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss ", Locale.US).format(new Date()).getBytes("UTF-8"));
                out.write(b);
                if (b[b.length - 1] != '\n') out.write('\n');
            } finally {
                out.close();
            }
            if (fresh) file.setReadable(true, false);
        } catch (Throwable ignored) {
        }
    }

    private static String lastObd = "";

    /** OBD 상태나 오류가 바뀔 때만 한 줄 남깁니다 (연결 시도 중 같은 중간 상태는 뺍니다). 남긴 줄 또는 null. */
    static String obd(String state) {
        String s = field(state, "obd"), e = field(state, "obdErr");
        if (s == null || "connecting".equals(s) || "starting".equals(s)) return null;
        String now = "OBD " + s + (e == null ? "" : ": " + e);
        if (now.equals(lastObd)) return null;
        lastObd = now;
        System.err.println(now);
        return now;
    }

    private static String field(String state, String key) {
        int i = state.indexOf(";" + key + "=");
        if (i < 0) return null;
        i += key.length() + 2;
        int j = state.indexOf(';', i);
        return j < 0 ? state.substring(i) : state.substring(i, j);
    }
}
