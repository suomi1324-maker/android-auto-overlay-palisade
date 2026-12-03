#!/system/bin/sh
# 제거: 기록 중인 logcat 을 멈춥니다. USB 로 복사를 마친 기록만 지웁니다 (안 옮긴 기록은 남겨 둠).
D=/data/local/tmp/palisade-aanav
p=$(cat "$D/logcat.pid" 2>/dev/null)
[ -n "$p" ] && kill "$p" 2>/dev/null
if [ -f "$D/exported" ]; then
  rm -r "$D" 2>/dev/null
fi
exit 0
