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
