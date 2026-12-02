package com.palisade.aawidget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 부팅 뒤 상태 창 서비스를 켭니다. (NEMESIS 수집기 스크립트도 부팅 뒤 한 번 켭니다.) */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        c.startService(new Intent(c, OverlayService.class));
    }
}
