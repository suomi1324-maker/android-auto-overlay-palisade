package com.palisade.aawidget;

import android.content.Context;
import android.media.AudioManager;
import android.media.MediaMetadataRetriever;
import android.media.RemoteControlClient;
import android.media.RemoteController;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.view.KeyEvent;

/**
 * 지금 재생 중인 곡과 재생 상태를 받고, 이전/재생·일시정지/다음 키를 보냅니다.
 * Android 4.4 에서는 알림 접근이 켜진 앱만 RemoteController 로 곡 정보를 받을 수 있어
 * 알림 리스너 서비스로 만듭니다. 알림 접근은 설치 스크립트(수집기 서비스)가 root 로 켭니다.
 * 다른 앱의 알림은 보지 않습니다. 안드로이드 오토(projection) 앱의 알림만, 곡 정보가 RemoteController 로
 * 오지 않을 때 제목·가수 대신 쓰려고 읽습니다(저장하지 않음).
 */
public class MediaListener extends NotificationListenerService implements RemoteController.OnClientUpdateListener {

    static volatile RemoteController rc;
    static volatile boolean connected;   // RemoteController 등록 성공
    static volatile String title, artist;
    static volatile int playState;       // RemoteControlClient.PLAYSTATE_*
    static volatile long updated;

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            RemoteController c = new RemoteController(this, this);
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            connected = am.registerRemoteController(c);
            if (connected) rc = c;
        } catch (Throwable t) {
            connected = false;
        }
    }

    @Override
    public void onDestroy() {
        try {
            RemoteController c = rc;
            if (c != null) ((AudioManager) getSystemService(Context.AUDIO_SERVICE)).unregisterRemoteController(c);
        } catch (Throwable ignored) {
        }
        rc = null;
        connected = false;
        super.onDestroy();
    }

    static volatile String aaTitle, aaText;

    static boolean isAaPackage(String p) {
        return p != null && (p.startsWith("com.google.android.projection") || p.startsWith("com.google.android.gms.car")
                // 1.0.3: 카플레이(폰 프로젝션)와 순정 미디어 앱 알림도 곡 정보 후보로 봅니다.
                || p.startsWith("com.daudio.app.phoneprojection") || (p.startsWith("com.hkmc") && p.matches("(?i).*(media|music|bt|bluetooth|radio|audio).*")));
    }

    static volatile String lastPkg;

    /** 진단용: 지금 가진 곡 정보 출처와 값. */
    static String debug() {
        return "연결 " + connected + " · 상태 " + playState + " · 제목 " + title + " · 가수 " + artist
                + " · 알림(" + lastPkg + ") " + aaTitle + " / " + aaText;
    }

    /** 연결 안내 같은 곡이 아닌 알림 문구는 버립니다. */
    static boolean notSong(String t) {
        return t == null || t.matches("(?i).*(android auto|carplay|카플레이|안드로이드 오토|연결|connected|projection).*");
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            if (!isAaPackage(sbn.getPackageName())) return;
            android.os.Bundle ex = sbn.getNotification().extras;
            if (ex == null) return;
            CharSequence t = ex.getCharSequence("android.title"), x = ex.getCharSequence("android.text");
            if (t == null || notSong(t.toString())) return;
            lastPkg = sbn.getPackageName();
            aaTitle = t.toString();
            aaText = x == null ? null : x.toString();
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (isAaPackage(sbn.getPackageName())) {
            aaTitle = null;
            aaText = null;
        }
    }

    // ------------------------------------------------------------ RemoteController

    public void onClientChange(boolean clearing) {
        if (clearing) {
            title = null;
            artist = null;
            playState = 0;
        }
        updated = SystemClock.uptimeMillis();
    }

    public void onClientPlaybackStateUpdate(int state) {
        playState = state;
        updated = SystemClock.uptimeMillis();
    }

    public void onClientPlaybackStateUpdate(int state, long stateChangeTimeMs, long currentPosMs, float speed) {
        onClientPlaybackStateUpdate(state);
    }

    public void onClientTransportControlUpdate(int transportControlFlags) { }

    public void onClientMetadataUpdate(RemoteController.MetadataEditor md) {
        try {
            title = md.getString(MediaMetadataRetriever.METADATA_KEY_TITLE, null);
            String a = md.getString(MediaMetadataRetriever.METADATA_KEY_ARTIST, null);
            if (a == null) a = md.getString(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST, null);
            artist = a;
        } catch (Throwable ignored) {
        }
        updated = SystemClock.uptimeMillis();
    }

    // ------------------------------------------------------------ 표시·조작

    /** 재생 중이면 true. 곡 정보가 없으면 오디오 출력 여부로 봅니다. */
    static boolean playing(Context ctx) {
        int s = playState;
        if (s == RemoteControlClient.PLAYSTATE_PLAYING || s == RemoteControlClient.PLAYSTATE_BUFFERING) return true;
        if (s == RemoteControlClient.PLAYSTATE_PAUSED || s == RemoteControlClient.PLAYSTATE_STOPPED) return false;
        try {
            return ((AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE)).isMusicActive();
        } catch (Throwable t) {
            return false;
        }
    }

    /** "곡 제목 - 가수" (없으면 null) */
    static String nowPlaying() {
        String t = title, a = artist;
        if (t == null || t.trim().length() == 0) {
            // 곡 정보 연결이 없으면 안드로이드 오토 알림의 제목·내용을 씁니다.
            t = aaTitle;
            a = aaText;
        }
        if (t == null || t.trim().length() == 0) return null;
        return a == null || a.trim().length() == 0 ? t.trim() : t.trim() + " - " + a.trim();
    }

    /** 미디어 키 하나를 누르고 뗍니다. 곡 정보 연결이 있으면 그 앱에, 없으면 시스템 미디어 키로 보냅니다. */
    static void sendKey(Context ctx, int code) {
        long now = SystemClock.uptimeMillis();
        KeyEvent down = new KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0);
        KeyEvent up = new KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0);
        RemoteController c = rc;
        try {
            if (c != null && c.sendMediaKeyEvent(down)) {
                c.sendMediaKeyEvent(up);
                return;
            }
        } catch (Throwable ignored) {
        }
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            am.dispatchMediaKeyEvent(down);
            am.dispatchMediaKeyEvent(up);
        } catch (Throwable ignored) {
        }
    }
}
