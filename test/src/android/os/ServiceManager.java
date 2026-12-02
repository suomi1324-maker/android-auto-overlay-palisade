package android.os;
/** 호스트 시험용 가짜 ServiceManager: 실차 결과(주행 중 0.1.3)의 값을 돌려주는 서비스 3개. */
public class ServiceManager {
    static IBinder b(final String d) { return new IBinder() { public String getInterfaceDescriptor() { return d; } }; }
    public static IBinder getService(String name) {
        if (name.equals("tm_hscan_service")) return b("com.hkmc.telematics.hscan.tm_interface.ITM_HSCANService");
        if (name.equals("com.hkmc.micom.bcm")) return b("com.hkmc.bcm.IBCMService");
        if (name.equals("com.hkmc.micom.system")) return b("com.hkmc.micom.ISystemService");
        return null;
    }
}
