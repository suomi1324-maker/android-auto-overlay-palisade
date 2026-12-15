package com.palisade.aawidget.collector;

import android.os.IBinder;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/**
 * 1.2.6 personal build only: reads every no-argument stock getter in {@link AllSignalsList}
 * (get/is/has names, no control or private words, taken from the diesel firmware dump).
 * Only turned on when the personal conf holds {@code allsignals=yes} or the flag file exists.
 * Read-only: nothing here calls a setter or registers a listener.
 * A signal is published as {@code x_<svc>_<method>} only after it has shown a real value
 * (not 0, not a "no value" sentinel) or has changed at least once.
 */
final class AllSignals {
    private AllSignals() {
    }

    static final String FLAG = "/data/local/tmp/palisade-aawidget/allsignals";
    static final String[] CONFS = {"/data/local/tmp/palisade-obd/obd.conf", "/storage/usb0/palisade-obd.conf",
            "/storage/usb1/palisade-obd.conf", "/mnt/usb0/palisade-obd.conf", "/mnt/usb1/palisade-obd.conf",
            "/storage/sdcard0/palisade-obd.conf"};
    static final int PER_TICK = 30;
    static final long TICK_MS = 2000L;
    static final long CALL_TIMEOUT_MS = 300L;

    static final class Sig {
        String key, svc, method;
        Method m;
        Object target;
        boolean dead;
        String first, value;
        boolean valid;
        int fails;
    }

    static final List<Sig> sigs = new ArrayList<Sig>();
    static volatile boolean enabled;
    static long lastBind;
    static int cursor;
    static ExecutorService ex = newEx();

    static ExecutorService newEx() {
        return Executors.newSingleThreadExecutor(new ThreadFactory() {
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "aawidget-allsig-call");
                t.setDaemon(true);
                return t;
            }
        });
    }

    static boolean gate() {
        if (new File(FLAG).exists()) return true;
        for (String p : CONFS) {
            BufferedReader br = null;
            try {
                File f = new File(p);
                if (!f.isFile()) continue;
                br = new BufferedReader(new FileReader(f));
                String l;
                while ((l = br.readLine()) != null) {
                    l = l.trim();
                    if (l.equalsIgnoreCase("allsignals=yes") || l.equalsIgnoreCase("allsignals=1")) return true;
                }
            } catch (Throwable ignored) {
            } finally {
                try {
                    if (br != null) br.close();
                } catch (Throwable ignored) {
                }
            }
        }
        return false;
    }

    /** Main thread body. */
    static void loop() {
        long lastGate = 0;
        while (true) {
            try {
                long now = System.currentTimeMillis();
                if (now - lastGate > 60000L) {
                    lastGate = now;
                    enabled = gate();
                }
                if (!enabled || Main.parked) {
                    Thread.sleep(TICK_MS);
                    continue;
                }
                if (sigs.isEmpty()) {
                    for (String[] s : AllSignalsList.LIST) {
                        Sig x = new Sig();
                        x.key = "x_" + s[0] + "_" + s[2];
                        x.svc = s[1];
                        x.method = s[2];
                        sigs.add(x);
                    }
                }
                if (now - lastBind > 60000L) {
                    lastBind = now;
                    bind();
                }
                tick();
                Thread.sleep(TICK_MS);
            } catch (Throwable t) {
                try {
                    Thread.sleep(TICK_MS);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    static void bind() {
        Map<String, Object> proxies = new HashMap<String, Object>();
        Map<String, Class<?>> ifaces = new HashMap<String, Class<?>>();
        for (Sig s : sigs) {
            if (s.dead || (s.m != null && s.target != null)) continue;
            try {
                if (!proxies.containsKey(s.svc)) {
                    Object proxy = null;
                    Class<?> iface = null;
                    IBinder b = Main.getService(s.svc);
                    if (b != null) {
                        String desc = b.getInterfaceDescriptor();
                        Class<?> stub = desc == null ? null : Main.findClass(desc + "$Stub");
                        iface = desc == null ? null : Main.findClass(desc);
                        if (stub != null && iface != null) proxy = stub.getMethod("asInterface", IBinder.class).invoke(null, b);
                    }
                    proxies.put(s.svc, proxy);
                    ifaces.put(s.svc, iface);
                }
                Object proxy = proxies.get(s.svc);
                Class<?> iface = ifaces.get(s.svc);
                if (proxy == null || iface == null) continue;
                Method m = iface.getMethod(s.method);
                if (m.getParameterTypes().length != 0) {
                    s.dead = true;
                    continue;
                }
                s.m = m;
                s.target = proxy;
            } catch (NoSuchMethodException e) {
                s.dead = true; // not on this unit
            } catch (Throwable ignored) {
            }
        }
    }

    /** Valid ones every tick, the rest in turn, at most PER_TICK calls. */
    static void tick() {
        int budget = PER_TICK;
        List<Sig> rest = new ArrayList<Sig>();
        for (Sig s : sigs) {
            if (s.dead || s.m == null) continue;
            if (s.valid && budget > PER_TICK / 2) {
                read(s);
                budget--;
            } else if (!s.valid) {
                rest.add(s);
            }
        }
        if (rest.isEmpty()) return;
        for (int i = 0; i < budget && i < rest.size(); i++) {
            read(rest.get((cursor + i) % rest.size()));
        }
        cursor = (cursor + budget) % Math.max(1, rest.size());
    }

    static void read(final Sig s) {
        Future<Object> f = ex.submit(new Callable<Object>() {
            public Object call() throws Exception {
                return s.m.invoke(s.target);
            }
        });
        try {
            String v = str(f.get(CALL_TIMEOUT_MS, TimeUnit.MILLISECONDS));
            s.fails = 0;
            s.value = v;
            if (v == null) return;
            if (s.first == null) s.first = v;
            if (!s.valid && (meaningful(v) || !v.equals(s.first))) s.valid = true;
        } catch (java.util.concurrent.TimeoutException te) {
            f.cancel(true);
            ex.shutdownNow();
            ex = newEx();
            s.dead = true; // never call a slow one again
            s.value = null;
        } catch (Throwable t) {
            s.value = null;
            if (++s.fails >= 3) s.dead = true;
            else {
                s.m = null;
                s.target = null;
            }
        }
    }

    static String str(Object v) {
        if (v == null) return null;
        StringBuilder sb = new StringBuilder();
        if (v instanceof int[]) for (int x : (int[]) v) sb.append(sb.length() > 0 ? "/" : "").append(x);
        else if (v instanceof byte[]) for (byte x : (byte[]) v) sb.append(sb.length() > 0 ? "/" : "").append(x & 0xff);
        else if (v instanceof short[]) for (short x : (short[]) v) sb.append(sb.length() > 0 ? "/" : "").append(x);
        else if (v instanceof long[]) for (long x : (long[]) v) sb.append(sb.length() > 0 ? "/" : "").append(x);
        else if (v instanceof float[]) for (float x : (float[]) v) sb.append(sb.length() > 0 ? "/" : "").append(x);
        else if (v instanceof boolean[]) for (boolean x : (boolean[]) v) sb.append(sb.length() > 0 ? "/" : "").append(x);
        else sb.append(String.valueOf(v));
        String s = sb.toString().replace(';', ',').replace('=', ':').replace('\n', ' ').trim();
        if (s.length() > 60) s = s.substring(0, 60);
        return s;
    }

    /** A value that is clearly an answer: not empty, not 0/false, not a "no value" code. */
    static boolean meaningful(String v) {
        if (v == null) return false;
        String t = v.trim();
        if (t.length() == 0 || t.equals("null") || t.equals("false")) return false;
        if (t.indexOf('/') >= 0) {
            for (String p : t.split("/")) if (meaningful(p)) return true;
            return false;
        }
        try {
            double d = Double.parseDouble(t);
            if (Double.isNaN(d) || d == 0) return false;
            long l = (long) d;
            if (l == d && (l == -1 || l == 255 || l == 250 || l == 254 || l == 65535 || l == 65534
                    || l == 4294967295L || l == 2147483647L || l == -2147483648L)) return false;
            return true;
        } catch (NumberFormatException e) {
            return true; // a non-empty string
        }
    }

    /** Appends {@code allsig=1} and every valid signal. Called from Main.format. */
    static void append(StringBuilder sb, long now) {
        if (!enabled) return;
        sb.append(";allsig=1");
        for (Sig s : sigs) {
            if (!s.valid || s.value == null) continue;
            sb.append(';').append(s.key).append('=').append(s.value);
        }
    }

    /** For tests: what would be shown. */
    static Map<String, String> snapshot() {
        Map<String, String> m = new LinkedHashMap<String, String>();
        for (Sig s : sigs) if (s.valid && s.value != null) m.put(s.key, s.value);
        return m;
    }
}
