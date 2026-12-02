package com.hkmc.micom;
public interface ISystemService {
    int getGearPStatus();
    abstract class Stub implements ISystemService {
        public static ISystemService asInterface(android.os.IBinder b) {
            return new ISystemService() { public int getGearPStatus() { return 0; } };
        }
    }
}
