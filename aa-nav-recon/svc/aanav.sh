#!/system/bin/sh
#
# Palisade AA 길안내 분석 (읽기 전용)
#
# 목적: 안드로이드 오토 길안내(다음 회전, 남은 거리)가 헤드유닛 안에서 어디로 들어오는지 찾기.
#
# 하는 일
#   1) 설치 직후와 다음 시동 2번(모두 3번), 각 45분 동안
#      - logcat(main, system, events) 기록 (최대 4개 x 8MB)
#      - 1분마다 맨 앞 화면 이름, 5분마다 최근 방송(broadcast) 목록, 10분마다 프로세스와 서비스 목록
#   2) 설치에 쓴 USB(packages/palisade.aanavrecon.zip) 또는 palisade-aanav 폴더가 있는 USB를 꽂으면
#      - 위 기록을 USB의 palisade-aanav/ 로 복사
#      - 분석용으로 안드로이드 오토·내비·계기판 관련 앱과 /system/framework 파일 사본도 복사
#
# 하지 않는 일: 설정 변경, logcat 지우기, 앱 설치·제거, /system 쓰기, 계기판·HUD·차량 장치로 보내기.
# Android 4.4 toolbox 명령만 씁니다 (grep, cp, sed 없음).

export PATH=${AANAV_TEST_PATH:+$AANAV_TEST_PATH:}/sbin:/vendor/bin:/system/sbin:/system/bin:/system/xbin
export LD_LIBRARY_PATH=/vendor/lib:/system/lib

D=${AANAV_DIR:-/data/local/tmp/palisade-aanav}
SYS=${AANAV_SYS:-}            # PC 시험용: 시스템 경로 앞에 붙일 접두어
MOUNTS=${AANAV_MOUNTS:-/proc/mounts}
SESSIONS=3
REC_MIN=${AANAV_REC_MIN:-45}
TICK=${AANAV_TICK:-60}         # 초

toast() {
  am broadcast -a com.hkmc.intent.action.TOAST \
    -e com.hkmc.intent.extra.TOAST_MESSAGE "$1" \
    --ez com.hkmc.intent.extra.TOAST_POPUPSHOWING true >/dev/null 2>&1
}

stamp() {
  s=$(date +%Y%m%d-%H%M%S 2>/dev/null)
  [ -z "$s" ] && s=t$(cat /proc/uptime 2>/dev/null | { read a b; echo "${a%.*}"; })
  echo "$s"
}

# 파일 복사 (toolbox 에 cp 가 없을 수 있어 cat 으로)
copy_file() { # copy_file <src> <dst>
  [ -f "$1" ] || return 0
  mkdir -p "${2%/*}" 2>/dev/null
  cat "$1" > "$2" 2>/dev/null
}

# 1분마다 맨 앞 화면(포커스) 한 줄만 남깁니다.
snap_focus() {
  t=$(stamp)
  dumpsys window windows 2>/dev/null | while read -r l; do
    case "$l" in *mCurrentFocus*|*mFocusedApp*) echo "$t $l" ;; esac
  done
}

record_session() { # record_session <폴더>
  S=$1
  mkdir -p "$S"
  {
    echo "시작 $(stamp)"
    getprop ro.build.display.id
    getprop ro.product.model
  } > "$S/info.txt" 2>&1
  logcat -v threadtime -b main -b system -b events -f "$S/logcat.txt" -r 8192 -n 4 &
  lp=$!
  echo "$lp" > "$D/logcat.pid"
  i=0
  end=$((REC_MIN * 60 / TICK))
  e5=$((300 / TICK)); [ "$e5" -lt 1 ] && e5=1
  e10=$((600 / TICK)); [ "$e10" -lt 1 ] && e10=1
  while [ $i -lt $end ]; do
    snap_focus >> "$S/focus.txt"
    m=$((i * TICK / 60))
    if [ $((i % e5)) -eq 0 ]; then
      { echo "=== $(stamp)"; dumpsys activity broadcasts 2>&1; } > "$S/broadcasts-$m.txt"
    fi
    if [ $((i % e10)) -eq 0 ]; then
      { echo "=== $(stamp)"; ps 2>&1; } > "$S/ps-$m.txt"
      { echo "=== $(stamp)"; dumpsys activity services 2>&1; } > "$S/services-$m.txt"
    fi
    sleep "$TICK"
    i=$((i + 1))
  done
  kill "$lp" 2>/dev/null
  rm -f "$D/logcat.pid"
  echo "끝 $(stamp)" >> "$S/info.txt"
  : > "$S/done"
  : > "$D/pending"
}

# 분석용 시스템 파일 사본: 이름에 관련 단어가 있는 앱(apk/odex), 라이브러리, framework 전체, init*.rc
wanted() {
  case "$1" in
    *[Aa]ndroid[Aa]uto*|*[Pp]rojection*|*[Pp]roj*|*[Cc]ar[Ll]ife*|*[Mm]irror*|*[Gg]earhead*|*[Cc]ar[Pp]lay*|\
    *[Cc]luster*|*[Cc]lu[._]*|*[Nn]avi*|*[Nn]av[._]*|*[Hh][Uu][Dd]*|*[Mm]icom*|*hkmc*|*HKMC*|\
    *aap*|*AAP*|*[Gg][Aa][Ll]*|*[Pp]hone*|*[Tt][Bb][Tt]*) return 0 ;;
  esac
  return 1
}

copy_system() { # copy_system <USB 안 대상 폴더>
  T=$1
  [ -f "$T/done" ] && return 0
  mkdir -p "$T"
  pm list packages -f > "$T/packages.txt" 2>&1
  while read -r l; do
    l=${l#package:}
    p=${l%=*}
    n=${l##*=}
    [ -n "$p" ] || continue
    if wanted "$p $n"; then
      echo "$n $p" >> "$T/copied-apps.txt"
      copy_file "$SYS$p" "$T$p"
      copy_file "$SYS${p%.apk}.odex" "$T${p%.apk}.odex"
    fi
  done < "$T/packages.txt"
  for dir in /system/framework /system/framework/arm; do
    for f in "$SYS$dir"/*; do
      [ -f "$f" ] && copy_file "$f" "$T$dir/${f##*/}"
    done
  done
  k=0
  for dir in /system/lib /system/vendor/lib /vendor/lib; do
    k=$((k + 1))
    { echo "$dir"; ls -l "$SYS$dir"; } > "$T/ls-lib-$k.txt" 2>&1
    for f in "$SYS$dir"/*; do
      [ -f "$f" ] || continue
      wanted "${f##*/}" && copy_file "$f" "$T$dir/${f##*/}"
    done
  done
  for f in "$SYS"/*.rc; do
    [ -f "$f" ] && copy_file "$f" "$T/rc/${f##*/}"
  done
  service list > "$T/service-list.txt" 2>&1
  : > "$T/done"
}

find_usb() {
  while read -r dev mnt fstype rest; do
    case "$fstype" in
      vfat|exfat|fuse|sdcardfs|texfat|tntfs|ntfs|tfat) ;;
      *) continue ;;
    esac
    if [ -f "$mnt/packages/palisade.aanavrecon.zip" ] || [ -d "$mnt/palisade-aanav" ]; then
      echo "$mnt"
      return
    fi
  done < "$MOUNTS"
}

export_to() { # export_to <USB>
  U=$1/palisade-aanav
  mkdir -p "$U"
  toast "AA 길안내 분석: USB로 복사 중입니다. 끝났다는 알림이 나올 때까지 USB를 빼지 마세요"
  for S in "$D"/session-*; do
    [ -d "$S" ] || continue
    for f in "$S"/*; do
      [ -f "$f" ] && copy_file "$f" "$U/${S##*/}/${f##*/}"
    done
  done
  copy_system "$U/system"
  sync
  : > "$D/exported"
  toast "AA 길안내 분석: USB 복사 끝. 이제 USB를 빼도 됩니다"
}

main() {
  while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 2; done
  mkdir -p "$D"
  n=$(cat "$D/count" 2>/dev/null)
  n=${n:-0}
  if [ "$n" -lt "$SESSIONS" ]; then
    n=$((n + 1))
    echo "$n" > "$D/count"
    rm -f "$D/exported"
    toast "AA 길안내 분석: 기록 시작 ($n/$SESSIONS, ${REC_MIN}분). 안드로이드 오토 길안내를 켜 주세요"
    ( record_session "$D/session-$n-$(stamp)"
      toast "AA 길안내 분석: 기록 끝 ($n/$SESSIONS). 설치에 쓴 USB를 꽂으면 결과를 복사합니다" ) &
  fi
  last=
  while :; do
    u=$(find_usb)
    if [ -n "$u" ] && { [ "$u" != "$last" ] || [ -f "$D/pending" ]; }; then
      rm -f "$D/pending"
      export_to "$u"
    fi
    last=$u
    # PC 시험: 기록이 끝날 때까지 기다린 뒤 한 번 더 확인하고 끝냅니다.
    if [ -n "$AANAV_ONCE" ]; then
      [ "$AANAV_ONCE" = 2 ] && return 0
      wait; AANAV_ONCE=2; continue
    fi
    sleep 15
  done
}

main
