package com.palisade.aawidget;

public final class DisplayModeTest {
    private static int checks;

    private static void expect(boolean expected, String mode, String pkg, boolean preview) {
        checks++;
        boolean actual = DisplayMode.shouldShow(mode, pkg, preview);
        if (actual != expected) throw new AssertionError(mode + " " + pkg + " preview=" + preview);
    }

    public static void main(String[] args) {
        for (String mode : new String[] {null, "aa", DisplayMode.PROJECTION}) {
            expect(true, mode, "com.google.android.projection.gearhead", false);
            expect(true, mode, "com.google.android.gms.car", false);
            expect(true, mode, "com.hkmc.CarPlay", false);
            expect(true, mode, "com.oem.car_play", false);
            expect(true, mode, "com.oem.cplay", false);
            expect(false, mode, "com.hkmc.launcher", false);
            expect(false, mode, null, false);
            expect(false, mode, "com.google.android.projectionfake", false);
        }
        expect(true, DisplayMode.ALWAYS, null, false);
        expect(true, DisplayMode.ALWAYS, "com.hkmc.launcher", false);
        expect(false, DisplayMode.OFF, "com.hkmc.carplay", false);
        expect(false, DisplayMode.OFF, "com.google.android.projection.gearhead", false);
        expect(true, DisplayMode.OFF, null, true);
        System.out.println("DisplayMode: " + checks + " checks passed");
    }
}
