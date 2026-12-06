package com.palisade.aawidget;

import java.util.Locale;

/** Determines whether the overlay should appear for the foreground app. */
final class DisplayMode {
    static final String PROJECTION = "aacp";
    static final String ALWAYS = "always";
    static final String OFF = "off";

    private DisplayMode() {}

    static String normalize(String mode) {
        if (ALWAYS.equals(mode) || OFF.equals(mode)) return mode;
        // Both legacy "aa" and "aacp" now select the combined option.
        return PROJECTION;
    }

    static boolean shouldShow(String mode, String pkg, boolean preview) {
        if (preview) return true;
        switch (normalize(mode)) {
            case ALWAYS: return true;
            case OFF: return false;
            default: return isProjectionApp(pkg);
        }
    }

    static boolean isProjectionApp(String pkg) {
        if (pkg == null) return false;
        String lower = pkg.toLowerCase(Locale.US);
        return matchesPackage(lower, "com.google.android.projection")
                || matchesPackage(lower, "com.google.android.gms.car")
                || lower.contains("carplay") || lower.contains("car_play") || lower.contains("cplay");
    }

    private static boolean matchesPackage(String pkg, String prefix) {
        return pkg.equals(prefix) || pkg.startsWith(prefix + ".");
    }
}
