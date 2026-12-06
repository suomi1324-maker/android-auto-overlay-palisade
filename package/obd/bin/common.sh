#!/system/bin/sh
# 공통 경로와 도우미. Android 4.4 toolbox 명령만 씁니다 (grep·find·cp 없음).
export PATH=${OBD_TEST_PATH:+$OBD_TEST_PATH:}/sbin:/vendor/bin:/system/sbin:/system/bin:/system/xbin
export LD_LIBRARY_PATH=/vendor/lib:/system/lib
PKG_DIR=$(cd "${D:-/data/nemesis/apps/palisade.aawidget/obd}" 2>/dev/null && pwd)
[ -n "$PKG_DIR" ] || PKG_DIR=/data/nemesis/apps/palisade.aawidget/obd
STATE_DIR=${OBD_STATE:-/data/local/tmp/palisade-obd}
PIDFILE=$STATE_DIR/probe.pid
mkdir -p "$STATE_DIR/sessions" 2>/dev/null
chmod 700 "$STATE_DIR" 2>/dev/null

stamp() { date +%Y%m%d-%H%M%S 2>/dev/null; }

toast() {
  [ "$(getprop sys.boot_completed)" = 1 ] || return 0
  am broadcast -a com.hkmc.intent.action.TOAST -e com.hkmc.intent.extra.TOAST_MESSAGE "$1" \
    --ez com.hkmc.intent.extra.TOAST_POPUPSHOWING true >/dev/null 2>&1
}

obd() {
  CLASSPATH="$PKG_DIR/lib/obd.jar" app_process /system/bin com.palisade.obd.Main "$@"
}

# 결과를 둘 USB (설치 USB 우선, 없으면 처음 보이는 USB)
find_usb() {
  first=
  while read dev mnt fstype rest; do
    case "$fstype" in vfat|exfat|fuse|sdcardfs|texfat|tntfs|ntfs|tfat) ;; *) continue ;; esac
    case "$mnt" in *usb*|*USB*) ;; *) continue ;; esac
    if [ -f "$mnt/packages/palisade.aawidget.zip" ] || [ -f "$mnt/palisade-obd.conf" ]; then echo "$mnt"; return; fi
    [ -z "$first" ] && first=$mnt
  done < "${OBD_MOUNTS:-/proc/mounts}"
  echo "$first"
}

# USB 의 palisade-obd.conf 를 읽어 둡니다 (주소·PIN 은 비밀이 아니라 USB 에서 지우지 않습니다).
read_usb_conf() {
  u=$(find_usb)
  [ -n "$u" ] && [ -f "$u/palisade-obd.conf" ] && cat "$u/palisade-obd.conf" > "$STATE_DIR/obd.conf" 2>/dev/null
  chmod 600 "$STATE_DIR/obd.conf" 2>/dev/null
}

conf_get() { # conf_get <키> <기본값>
  v=
  [ -f "$STATE_DIR/obd.conf" ] && while read -r l; do
    case "$l" in "$1="*) v=${l#*=} ;; esac
  done < "$STATE_DIR/obd.conf"
  echo "${v:-$2}"
}

probe_running() {
  [ -f "$PIDFILE" ] || return 1
  pid=$(cat "$PIDFILE" 2>/dev/null)
  [ -n "$pid" ] && [ -d "/proc/$pid" ]
}

# 블루투스 관련 로그만 (소켓·RFCOMM·GATT·페어링). 개인정보는 obd mask 가 한 번 더 거릅니다.
pick_bt() {
  while read -r line; do
    case "$line" in
      *BluetoothSocket*|*[Rr][Ff][Cc][Oo][Mm][Mm]*|*rfc_*|*btif_sock*|*BTIF_SOCK*|*BtGatt*|*BluetoothGatt*|*BondStateMachine*|*btif_dm*|*BluetoothAdapter*|*palisade*) echo "$line" ;;
    esac
  done
}

copy_dir() { # copy_dir <폴더> <대상>
  mkdir -p "$2" 2>/dev/null || return 1
  for f in "$1"/*; do [ -f "$f" ] && cat "$f" > "$2/${f##*/}" 2>/dev/null; done
}

# USB 의 고장코드 지우기 지시 파일. 내용에 CLEAR 가 있어야 합니다. 찾으면 한 번만 쓰도록 이름을 바꿉니다.
CLEAR_FILE=palisade-obd-clear.txt
take_clear_order() {
  u=$(find_usb)
  [ -n "$u" ] && [ -f "$u/$CLEAR_FILE" ] || return 1
  ok=no
  while read -r l; do case "$l" in *CLEAR*|*[Cc]lear*) ok=yes ;; esac; done < "$u/$CLEAR_FILE"
  mv "$u/$CLEAR_FILE" "$u/palisade-obd-clear.used-$(stamp).txt" 2>/dev/null || rm "$u/$CLEAR_FILE" 2>/dev/null
  sync
  [ $ok = yes ]
}

# 점검 한 번: 블루투스 환경 기록 → OBD 점검(또는 지시받은 고장코드 지우기) → USB 사본 → 알림.
# 기록은 헤드유닛과 사용자의 USB 에만 남고, 어디로도 보내지 않습니다.
probe_now() {
  why=${1:-manual}
  mode=${2:-run}
  case "$mode" in run|clear) ;; *) mode=run ;; esac
  read_usb_conf
  S=$(stamp); [ -n "$S" ] || S=run$$
  SES=$STATE_DIR/sessions/obd-$S
  mkdir -p "$SES"
  sh "$PKG_DIR/bin/env.sh" 2>&1 | obd mask > "$SES/bt-env-$S.txt" 2>/dev/null
  logcat -v time -b main -b system > "$STATE_DIR/logcat.raw" 2>/dev/null &
  LC=$!
  # 상태 창의 실시간 읽기(같은 어댑터)가 hold 를 보고 연결을 놓습니다 (몇 초).
  : > "$STATE_DIR/hold"
  [ -n "$OBD_TEST_PATH" ] || sleep 5
  # 설정 화면에서 고른 어댑터 주소(settings.conf)가 있으면 USB 설정 뒤에 붙여 그 값이 쓰이게 합니다.
  { cat "$STATE_DIR/obd.conf" 2>/dev/null; echo; cat "$STATE_DIR/settings.conf" 2>/dev/null; } > "$STATE_DIR/obd-run.conf"
  chmod 600 "$STATE_DIR/obd-run.conf" 2>/dev/null
  obd $mode "$SES" "$STATE_DIR/obd-run.conf" > "$STATE_DIR/run.log" 2>&1
  rm -f "$STATE_DIR/hold"
  sleep 1
  kill $LC 2>/dev/null
  pick_bt < "$STATE_DIR/logcat.raw" | obd mask > "$SES/bt-log-$S.txt" 2>/dev/null
  rm "$STATE_DIR/logcat.raw" 2>/dev/null
  res=
  while read -r l; do case "$l" in RESULT*) res=$l ;; esac; done < "$STATE_DIR/run.log"
  { echo "계기: $why ($mode)"; cat "$STATE_DIR/run.log"; } | obd mask > "$SES/run-$S.txt" 2>/dev/null
  : > "$SES/done"
  [ $mode = run ] && echo "$res" > "$STATE_DIR/last-result"
  [ $mode = clear ] && echo "$res" > "$STATE_DIR/last-clear"
  u=$(find_usb)
  usb=no
  [ -n "$u" ] && copy_dir "$SES" "$u/palisade-obd/obd-$S" && sync && usb=yes
  msg=$(summary "$res")
  [ $usb = yes ] && msg="$msg (USB palisade-obd 폴더에 저장)" || msg="$msg (USB 없음: 헤드유닛에만 저장)"
  [ $mode = clear ] && toast "OBD 고장코드 지우기: $msg" || toast "OBD 점검: $msg"
  echo "$msg"
}

# RESULT 줄을 한국어 한 줄로
summary() {
  st=; sup=; ans=; dtc=; clr=
  for kv in $1; do
    case "$kv" in
      stage=*) st=${kv#stage=} ;; supported=*) sup=${kv#supported=} ;; answered=*) ans=${kv#answered=} ;;
      dtc=*) dtc=${kv#dtc=} ;; clear=*) clr=${kv#clear=} ;;
    esac
  done
  if [ "$st" = ok ] && [ -n "$clr" ]; then
    case "$clr" in
      done) echo "지웠습니다 (지우기 전 저장 코드 ${dtc}개, 기록 남김)" ;;
      no-answer) echo "지우기 명령에 ECU 확인 응답 없음 (결과 파일 확인)" ;;
      *) echo "지우지 않음: 시동을 끄고 전원(IGN ON)만 켠 정차 상태에서 다시 하세요" ;;
    esac
    return
  fi
  case "$st" in
    ok) echo "연결 성공, 지원 PID ${sup}개 (값 ${ans}개 읽음), 고장코드 ${dtc}개" ;;
    no-vehicle) echo "어댑터 연결됨, 차량 응답 없음 (시동 확인)" ;;
    no-elm) echo "블루투스 연결됨, 어댑터가 ELM327 명령에 답하지 않음" ;;
    no-obd) echo "OBD 어댑터를 찾지 못함" ;;
    connect-failed) echo "어댑터를 찾았지만 연결 실패" ;;
    bt-off) echo "헤드유닛 블루투스 꺼짐" ;;
    no-adapter) echo "표준 블루투스 API 없음" ;;
    timeout) echo "시간 초과로 멈춤" ;;
    *) echo "결과 확인 필요 (${st:-알 수 없음})" ;;
  esac
}
