#!/system/bin/sh
# 설치 직후: 임시 폴더를 만들고, Android가 켜져 있으면 상태 창 앱을 켭니다. 시스템 파일은 바꾸지 않습니다.
mkdir -p /data/local/tmp/palisade-aawidget 2>/dev/null
chmod 755 /data/local/tmp/palisade-aawidget 2>/dev/null
if [ "$(getprop sys.boot_completed)" = 1 ]; then
  am startservice -n com.palisade.aawidget/.OverlayService >/dev/null 2>&1
  am broadcast -a com.hkmc.intent.action.TOAST \
    -e com.hkmc.intent.extra.TOAST_MESSAGE "안드로이드 오토 상태 창 설치됨: 안드로이드 오토를 켜면 구석에 나타납니다" \
    --ez com.hkmc.intent.extra.TOAST_POPUPSHOWING true >/dev/null 2>&1
fi
exit 0
