package com.hkmc.telematics.hscan.tm_interface;
public interface ITM_HSCANService {
    int getBatSoc(); int getDistanceEmptyInfo(); int getFuelDispLvl(); int getLowFuelWarn(); int getWasherFluidStatus();
    float getTemperatureC(); int getSettingAirConTemperature(); int getAirConOnOffStatus(); int getDrvStBltSwSta();
    float getCarSpeed(byte b); float getOdometer(byte b); float getStartOdometer(byte b); int getEngineRunningTime();
    abstract class Stub implements ITM_HSCANService {
        public static ITM_HSCANService asInterface(android.os.IBinder b) {
            return new ITM_HSCANService() {
                public int getBatSoc() { return 67; } public int getDistanceEmptyInfo() { return 212; }
                public int getFuelDispLvl() { return 13; } public int getLowFuelWarn() { return 0; }
                public int getWasherFluidStatus() { return 0; } public float getTemperatureC() { return 24.5f; }
                public int getSettingAirConTemperature() { return 21; } public int getAirConOnOffStatus() { return 2; }
                public int getDrvStBltSwSta() { throw new RuntimeException("DeadObject"); }
                public float getStartOdometer(byte b) { return 48170.2f; }
                public int getEngineRunningTime() { return 1711; }
                public float getOdometer(byte b) { if (b != 0) throw new AssertionError("0 아님"); return 48213.6f; }
                public float getCarSpeed(byte b) { throw new AssertionError("인자 있는 메서드를 불렀습니다"); }
            };
        }
    }
}
