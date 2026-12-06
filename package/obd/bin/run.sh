#!/system/bin/sh
# NEMESIS 실행 버튼: 블루투스 OBD 점검을 한 번 합니다 (1~5분, 읽기 전용).
# USB 루트에 palisade-obd-clear.txt (내용 CLEAR) 가 있으면 그 대신 고장코드 지우기를 한 번 합니다.
for D in /data/nemesis/apps/palisade.aawidget/obd "${0%/*/*}" "${0%/*}/.." "$PWD/.." "$PWD"; do
  [ -f "$D/bin/common.sh" ] && break
done
. "$D/bin/common.sh"
[ "$(getprop sys.boot_completed)" = 1 ] || { echo "Android가 아직 시작 중입니다. 잠시 뒤 다시 실행하세요."; exit 1; }
echo "Palisade 블루투스 OBD 점검 (읽기 전용)"
[ -f "$STATE_DIR/last-result" ] && echo "지난 결과: $(summary "$(cat "$STATE_DIR/last-result")")"
if probe_running; then
  echo "점검이 이미 진행 중입니다. 끝나면 알림이 뜹니다."
  exit 0
fi
# 고장코드 지우기는 사용자가 직접 할 때만 합니다 (설치·시동 때 자동으로 하지 않음):
# 설정 → 고급 → 고장코드 지우기 (확인창 뒤 인자 clear), 또는 USB 에 지시 파일을 두고 점검 실행.
if [ "$1" = clear ]; then
  (probe_now manual clear; rm "$PIDFILE" 2>/dev/null) </dev/null >/dev/null 2>&1 &
  echo $! > "$PIDFILE"
  echo "고장코드 지우기를 시작했습니다. 고장코드를 먼저 기록한 뒤, 시동이 꺼져 있고(회전수 0) 멈춰 있을 때만 지웁니다."
  echo "엔진이 돌고 있으면 지우지 않습니다. 1~5분 뒤 알림이 뜹니다. 기록: USB palisade-obd/ 폴더"
  exit 0
fi
if take_clear_order; then
  (probe_now manual clear; rm "$PIDFILE" 2>/dev/null) </dev/null >/dev/null 2>&1 &
  echo $! > "$PIDFILE"
  echo "USB 의 지우기 지시 파일을 읽었습니다 (파일 이름은 바꿔 두어 한 번만 씁니다)."
  echo "고장코드를 먼저 기록한 뒤, 시동이 꺼져 있고(회전수 0) 멈춰 있을 때만 지웁니다."
  echo "엔진이 돌고 있으면 지우지 않습니다. 끝나면 알림이 뜹니다."
  exit 0
fi
(probe_now manual; rm "$PIDFILE" 2>/dev/null) </dev/null >/dev/null 2>&1 &
echo $! > "$PIDFILE"
echo "점검을 시작했습니다. 시동을 켠 채로 1~5분 기다려 주세요. 끝나면 알림이 뜹니다."
echo "결과: USB palisade-obd/ 폴더"
exit 0
