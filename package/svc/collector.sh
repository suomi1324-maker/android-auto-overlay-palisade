#!/system/bin/sh
# 부팅 뒤 상태 창 앱을 켜고, 차량값 수집기(읽기 전용)를 실행합니다. 끝나면 NEMESIS가 다시 띄웁니다.
export PATH=/sbin:/vendor/bin:/system/sbin:/system/bin:/system/xbin
export LD_LIBRARY_PATH=/vendor/lib:/system/lib
while [ "$(getprop sys.boot_completed)" != "1" ]; do
  sleep 2
done
APP_DIR=/data/nemesis/apps/palisade.aawidget
STATE_DIR=/data/local/tmp/palisade-aawidget
mkdir -p "$STATE_DIR"
chmod 755 "$STATE_DIR"
# 음성 안내 파일 (예: dpf.mp3, 여성 목소리로 미리 녹음): 패키지의 voice/ 와 USB 의 palisade-voice/ 에서
# 상태 폴더로 복사합니다. 앱은 /data/local/tmp 아래를 읽을 수만 있어 여기에 둡니다 (나중에 복사한 USB 쪽이 우선).
mkdir -p "$STATE_DIR/voice"
chmod 755 "$STATE_DIR/voice"
for src in "$APP_DIR/voice" /storage/usb0/palisade-voice /storage/usb1/palisade-voice /storage/usb2/palisade-voice /mnt/usb0/palisade-voice; do
  [ -d "$src" ] || continue
  for f in "$src"/*.mp3 "$src"/*.ogg "$src"/*.wav "$src"/*.m4a; do
    [ -f "$f" ] || continue
    cat "$f" > "$STATE_DIR/voice/${f##*/}" 2>/dev/null && chmod 644 "$STATE_DIR/voice/${f##*/}"
  done
done
# 곡 정보를 받으려면 알림 접근이 켜져 있어야 합니다 (Android 4.4 RemoteController 조건).
# 순정 설정에 알림 접근 메뉴가 없어 여기서 root 로 켭니다. 다른 앱의 설정은 그대로 둡니다.
ML=com.palisade.aawidget/com.palisade.aawidget.MediaListener
cur=$(settings get secure enabled_notification_listeners 2>/dev/null)
case "$cur" in
  *"$ML"*) ;;
  ""|null) settings put secure enabled_notification_listeners "$ML" >/dev/null 2>&1 ;;
  *) settings put secure enabled_notification_listeners "$cur:$ML" >/dev/null 2>&1 ;;
esac
# 한 번도 열지 않은 앱은 부팅 방송을 못 받으므로 여기서 직접 켭니다.
am startservice -n com.palisade.aawidget/.OverlayService >/dev/null 2>&1
export CLASSPATH="$APP_DIR/lib/collector.jar"
exec /system/bin/app_process /system/bin com.palisade.aawidget.collector.Main 2>>"$STATE_DIR/collector.log"
