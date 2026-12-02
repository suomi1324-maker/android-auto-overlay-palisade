package com.hkmc.bcm;
public interface IBCMService {
    float getSpeed_KMHUnit(); boolean getIGNStatus(); int getDrvSeatHeatOption(); int getDrvSeatHeatState();
    int getAstSeatHeatOption(); int getAstSeatHeatState(); int getDrvWdwOpenState(); int getAstWdwOpenState();
    int getRLWdwOpenState(); int getRRWdwOpenState(); int getSunRoofOpnSta();
    abstract class Stub implements IBCMService {
        public static IBCMService asInterface(android.os.IBinder b) {
            return new IBCMService() {
                public float getSpeed_KMHUnit() { return 92.0f; } public boolean getIGNStatus() { return true; }
                public int getDrvSeatHeatOption() { return 0; } public int getDrvSeatHeatState() { return 7; }
                public int getAstSeatHeatOption() { return 0; } public int getAstSeatHeatState() { return 0; }
                public int getDrvWdwOpenState() { return 3; } public int getAstWdwOpenState() { return 1; }
                public int getRLWdwOpenState() { return 3; } public int getRRWdwOpenState() { return 3; }
                public int getSunRoofOpnSta() { try { Thread.sleep(3000); } catch (Exception e) {} return 3; }
            };
        }
    }
}
