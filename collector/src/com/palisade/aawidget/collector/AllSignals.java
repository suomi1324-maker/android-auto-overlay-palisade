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

    /**
     * 1.2.7: services whose listeners receive the answers to the info requests below
     * (the same services the 1.2.2 event recorder registers on without resetting the head unit).
     */
    static final String[][] LISTEN = {{"com.hkmc.micom.cluster", "clu"}, {"com.hkmc.micom.system", "sys"},
            {"com.hkmc.micom.bcm", "bcm"}, {"com.hkmc.micom.pgs", "pgs"}, {"tm_hscan_service", "hs"},
            {"com.hkmc.micom.datc", "datc"}};

    /**
     * 1.2.7: no-argument "send me this information" requests, picked by hand from the 140 request
     * methods in the stock firmware. Anything that starts, stops, resets, controls, diagnoses, sleeps or
     * shuts down something, or touches identity data (VIN, modem, digital key), is left out.
     */
    static final String[][] REQUESTS = {
            {"com.hkmc.micom.cluster", "requestBatteryInfoReq"}, {"com.hkmc.micom.cluster", "requestBrightnessSensorVal"},
            {"com.hkmc.micom.cluster", "requestCANStatusCheck"}, {"com.hkmc.micom.cluster", "requestDAWWarnReq"},
            {"com.hkmc.micom.cluster", "requestDTEInfoReq"}, {"com.hkmc.micom.cluster", "requestEngTypInfo"},
            {"com.hkmc.micom.cluster", "requestHDAVCRMReq"}, {"com.hkmc.micom.cluster", "reqeustHDALineNumValReq"},
            {"com.hkmc.micom.cluster", "requestNSCCReq"}, {"com.hkmc.micom.cluster", "requestSLIFInfo"},
            {"com.hkmc.micom.cluster", "requestSLIFG3Info"},
            {"com.hkmc.micom.system", "requestAdditionalDriveModeStatus"}, {"com.hkmc.micom.system", "requestDATCSeatWheelTempStatus"},
            {"com.hkmc.micom.system", "requestOilCoolantTemperature"}, {"com.hkmc.micom.system", "requestRegulationTypeBStatus"},
            {"com.hkmc.micom.system", "requestSMLStatus"}, {"com.hkmc.micom.system", "requestNAddInfo"},
            {"com.hkmc.micom.bcm", "requestAllResponse"}, {"com.hkmc.micom.pgs", "requestAvmStatus"},
    };
    static final long REQUEST_EVERY_MS = 60000L;
    static final int MAX_EVENT_KEYS = 400;

    static EventRecorder rec;
    static long lastReq;
    static final Map<String, Method> reqMethods = new HashMap<String, Method>();
    static final Map<String, Object> reqTargets = new HashMap<String, Object>();
    static final Map<String, String> evFirst = new HashMap<String, String>();
    static final java.util.Set<String> evValid = new java.util.HashSet<String>();
    static volatile Map<String, String> evOut = new LinkedHashMap<String, String>();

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
                    stopListening();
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
                listenAndRequest(now);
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

    static void stopListening() {
        if (rec == null) return;
        try {
            rec.unregisterAll();
        } catch (Throwable ignored) {
        }
        rec = null;
        reqMethods.clear();
        reqTargets.clear();
    }

    static String abbr(String svc) {
        for (String[] l : LISTEN) if (l[0].equals(svc)) return l[1];
        return "ev";
    }

    /** Registers the listeners once, sends the info requests every minute, and turns answers into x_ keys. */
    static void listenAndRequest(long now) {
        if (rec == null) {
            EventRecorder r = new EventRecorder();
            String[] only = new String[LISTEN.length];
            for (int i = 0; i < LISTEN.length; i++) only[i] = LISTEN[i][0];
            r.only = only;
            r.quiet = true;
            r.registerAll();
            rec = r;
            lastReq = 0;
        }
        if (now - lastReq > REQUEST_EVERY_MS) {
            lastReq = now;
            for (String[] q : REQUESTS) sendRequest(q[0], q[1]);
        }
        Map<String, String> out = new LinkedHashMap<String, String>();
        for (Map.Entry<String, String> e : rec.lastValues().entrySet()) {
            String k = e.getKey(); // "<service> <Iface>.<method>"
            int sp = k.indexOf(' '), dot = k.lastIndexOf('.');
            if (sp < 0 || dot < sp) continue;
            String base = "x_" + abbr(k.substring(0, sp)) + "_" + k.substring(dot + 1);
            explode(base, e.getValue(), out);
            if (out.size() > MAX_EVENT_KEYS) break;
        }
        Map<String, String> pub = new LinkedHashMap<String, String>();
        for (Map.Entry<String, String> e : out.entrySet()) {
            String k = e.getKey(), v = e.getValue();
            String f = evFirst.get(k);
            if (f == null) evFirst.put(k, v);
            if (!evValid.contains(k) && (meaningful(v) || (f != null && !f.equals(v)))) evValid.add(k);
            if (evValid.contains(k)) pub.put(k, v);
        }
        evOut = pub;
    }

    static void sendRequest(String svc, String name) {
        final String id = svc + " " + name;
        try {
            if (!reqMethods.containsKey(id)) {
                reqMethods.put(id, null);
                IBinder b = Main.getService(svc);
                if (b == null) return;
                String desc = b.getInterfaceDescriptor();
                Class<?> stub = desc == null ? null : Main.findClass(desc + "$Stub");
                Class<?> iface = desc == null ? null : Main.findClass(desc);
                if (stub == null || iface == null) return;
                Method m = iface.getMethod(name);
                if (m.getParameterTypes().length != 0) return;
                reqTargets.put(id, stub.getMethod("asInterface", IBinder.class).invoke(null, b));
                reqMethods.put(id, m);
            }
            final Method m = reqMethods.get(id);
            final Object t = reqTargets.get(id);
            if (m == null || t == null) return;
            Future<Object> f = ex.submit(new Callable<Object>() {
                public Object call() throws Exception {
                    return m.invoke(t);
                }
            });
            try {
                f.get(CALL_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            } catch (java.util.concurrent.TimeoutException te) {
                f.cancel(true);
                ex.shutdownNow();
                ex = newEx();
                reqTargets.remove(id); // slow: never again
            }
        } catch (Throwable ignored) {
            reqTargets.remove(id);
        }
    }

    /** "Cls{a=1, b=2}" → base_a, base_b; "1, 2" → base_0, base_1; arrays kept whole with '/'. */
    static void explode(String base, String args, Map<String, String> out) {
        if (args == null) return;
        String a = args.trim();
        int ob = a.indexOf('{');
        if (ob > 0 && a.endsWith("}") && a.indexOf('{', ob + 1) < 0) {
            for (String part : splitTop(a.substring(ob + 1, a.length() - 1))) {
                int eq = part.indexOf('=');
                if (eq <= 0) continue;
                String fn = part.substring(0, eq).trim().replaceFirst("^m(?=[A-Z])", "");
                out.put(base + "_" + fn, clean(part.substring(eq + 1)));
            }
            return;
        }
        List<String> parts = splitTop(a);
        if (parts.size() == 1) out.put(base, clean(parts.get(0)));
        else for (int i = 0; i < parts.size(); i++) out.put(base + "_" + i, clean(parts.get(i)));
    }

    static List<String> splitTop(String s) {
        List<String> l = new ArrayList<String>();
        int depth = 0, st = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '[' || c == '{' || c == '(') depth++;
            else if (c == ']' || c == '}' || c == ')') depth--;
            else if (c == ',' && depth == 0) {
                l.add(s.substring(st, i).trim());
                st = i + 1;
            }
        }
        if (st < s.length()) l.add(s.substring(st).trim());
        return l;
    }

    static String clean(String v) {
        String s = v.trim();
        if (s.startsWith("[") && s.endsWith("]")) s = s.substring(1, s.length() - 1).replace(" ", "").replace(',', '/');
        if (s.startsWith("\"") && s.endsWith("\"") && s.length() >= 2) s = s.substring(1, s.length() - 1);
        s = s.replace(';', ',').replace('=', ':').replace('\n', ' ');
        return s.length() > 60 ? s.substring(0, 60) : s;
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
        for (Map.Entry<String, String> e : evOut.entrySet())
            sb.append(';').append(e.getKey()).append('=').append(e.getValue());
    }

    /** For tests: what would be shown. */
    static Map<String, String> snapshot() {
        Map<String, String> m = new LinkedHashMap<String, String>();
        for (Sig s : sigs) if (s.valid && s.value != null) m.put(s.key, s.value);
        return m;
    }
}
