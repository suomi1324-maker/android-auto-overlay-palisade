#!/system/bin/sh
# After install: only create the record folder. Recording is done by the service (svc/aanav.sh). No system files are changed.
# Toast text stays Korean because the head unit UI is Korean.
mkdir -p /data/local/tmp/palisade-aanav 2>/dev/null
if [ "$(getprop sys.boot_completed)" = 1 ]; then
  am broadcast -a com.hkmc.intent.action.TOAST \
    -e com.hkmc.intent.extra.TOAST_MESSAGE "AA 길안내 분석 설치됨: 지금 안드로이드 오토 길안내를 켜고 출발하세요 (45분 기록)" \
    --ez com.hkmc.intent.extra.TOAST_POPUPSHOWING true >/dev/null 2>&1
fi
exit 0
