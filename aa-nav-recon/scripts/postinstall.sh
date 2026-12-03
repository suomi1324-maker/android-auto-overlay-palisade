#!/system/bin/sh
# 설치 직후: 기록 폴더만 만듭니다. 기록은 서비스(svc/aanav.sh)가 합니다. 시스템 파일은 바꾸지 않습니다.
mkdir -p /data/local/tmp/palisade-aanav 2>/dev/null
if [ "$(getprop sys.boot_completed)" = 1 ]; then
  am broadcast -a com.hkmc.intent.action.TOAST \
    -e com.hkmc.intent.extra.TOAST_MESSAGE "AA 길안내 분석 설치됨: 지금 안드로이드 오토 길안내를 켜고 출발하세요 (45분 기록)" \
    --ez com.hkmc.intent.extra.TOAST_POPUPSHOWING true >/dev/null 2>&1
fi
exit 0
