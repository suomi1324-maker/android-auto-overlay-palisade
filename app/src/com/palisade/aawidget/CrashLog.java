package com.palisade.aawidget;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 앱이 오류로 꺼질 때 이유를 앱 폴더에 남깁니다 (로그 리포트용). 밖으로 보내지 않습니다. */
final class CrashLog {
    private static final int MAX = 48 * 1024;
    private static boolean on;

    private CrashLog() {
    }

    static File file(Context c) {
        return new File(c.getFilesDir(), "report.log");
    }

    static synchronized void install(Context c) {
        if (on) return;
        on = true;
        final File f = file(c);
        String v = "";
        try {
            v = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Throwable ignored) {
        }
        add(f, "위젯 시작 " + v);
        final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) {
                add(f, "위젯 꺼짐 " + android.util.Log.getStackTraceString(e));
                if (old != null) old.uncaughtException(t, e);
            }
        });
    }

    static synchronized void add(File f, String s) {
        try {
            if (f.length() > MAX) f.renameTo(new File(f.getPath() + ".1"));
            FileOutputStream out = new FileOutputStream(f, true);
            try {
                out.write((new SimpleDateFormat("yyyy-MM-dd HH:mm:ss ", Locale.US).format(new Date()) + s.trim() + "\n").getBytes("UTF-8"));
            } finally {
                out.close();
            }
        } catch (Throwable ignored) {
        }
    }
}
