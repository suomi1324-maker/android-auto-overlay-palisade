#!/system/bin/sh
#
# Palisade AA Navigation Recon (read-only)
#
# Goal: find where Android Auto turn-by-turn guidance (next turn, remaining distance) arrives inside the head unit.
#
# What it does
#   1) Right after install and on the next two starts (3 sessions), for 45 minutes each:
#      - records logcat (main, system, events), at most 4 x 8 MB
#      - every minute the focused window, every 5 minutes recent broadcasts, every 10 minutes processes and services
#   2) When the install USB (packages/palisade.aanavrecon.zip) or a USB with a palisade-aanav folder is plugged in:
#      - copies the records above to palisade-aanav/ on the USB
#      - for analysis, also copies Android Auto, navigation and cluster related apps and /system/framework
#
# What it does not do: change settings, clear logcat, install or remove apps, write /system,
# or send anything to the cluster, HUD or any vehicle module.
# Uses only Android 4.4 toolbox commands (no grep, cp or sed).
# Toast text stays Korean because the head unit UI is Korean.

export PATH=${AANAV_TEST_PATH:+$AANAV_TEST_PATH:}/sbin:/vendor/bin:/system/sbin:/system/bin:/system/xbin
export LD_LIBRARY_PATH=/vendor/lib:/system/lib

D=${AANAV_DIR:-/data/local/tmp/palisade-aanav}
SYS=${AANAV_SYS:-}            # PC test: prefix for system paths
MOUNTS=${AANAV_MOUNTS:-/proc/mounts}
SESSIONS=3
REC_MIN=${AANAV_REC_MIN:-45}
TICK=${AANAV_TICK:-60}         # seconds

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

# Copy a file (cat, since toolbox may have no cp)
copy_file() { # copy_file <src> <dst>
  [ -f "$1" ] || return 0
  mkdir -p "${2%/*}" 2>/dev/null || return 1
  cat "$1" > "$2" 2>/dev/null
}

# Keep only the focused window line(s), once a minute.
snap_focus() {
  t=$(stamp)
  dumpsys window windows 2>/dev/null | while read -r l; do
    case "$l" in *mCurrentFocus*|*mFocusedApp*) echo "$t $l" ;; esac
  done
}

record_session() { # record_session <dir>
  S=$1
  mkdir -p "$S"
  {
    echo "start $(stamp)"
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
  echo "end $(stamp)" >> "$S/info.txt"
  : > "$S/done"
  : > "$D/pending"
}

# System file copies for analysis: apps (apk/odex) and libraries whose names match, all of framework, init*.rc
wanted() {
  case "$1" in
    *[Aa]ndroid[Aa]uto*|*[Pp]rojection*|*[Pp]roj*|*[Cc]ar[Ll]ife*|*[Mm]irror*|*[Gg]earhead*|*[Cc]ar[Pp]lay*|\
    *[Cc]luster*|*[Cc]lu[._]*|*[Nn]avi*|*[Nn]av[._]*|*[Hh][Uu][Dd]*|*[Mm]icom*|*hkmc*|*HKMC*|\
    *aap*|*AAP*|*[Gg][Aa][Ll]*|*[Pp]hone*|*[Tt][Bb][Tt]*) return 0 ;;
  esac
  return 1
}

copy_system() { # copy_system <target dir on USB>
  T=$1
  [ -f "$T/copy-complete" ] && return 0
  mkdir -p "$T" || return 1
  pm list packages -f > "$T/packages.txt" 2>&1 || return 1
  : > "$T/copied-apps.txt" || return 1
  while read -r l; do
    l=${l#package:}
    p=${l%=*}
    n=${l##*=}
    [ -n "$p" ] || continue
    if wanted "$p $n"; then
      echo "$n $p" >> "$T/copied-apps.txt" || return 1
      copy_file "$SYS$p" "$T$p" || return 1
      copy_file "$SYS${p%.apk}.odex" "$T${p%.apk}.odex" || return 1
    fi
  done < "$T/packages.txt"
  for dir in /system/framework /system/framework/arm; do
    for f in "$SYS$dir"/*; do
      [ -f "$f" ] || continue
      copy_file "$f" "$T$dir/${f##*/}" || return 1
    done
  done
  k=0
  for dir in /system/lib /system/vendor/lib /vendor/lib; do
    k=$((k + 1))
    {
      echo "$dir" || return 1
      if [ -d "$SYS$dir" ]; then
        ls -l "$SYS$dir" || return 1
      fi
    } > "$T/ls-lib-$k.txt" 2>&1 || return 1
    for f in "$SYS$dir"/*; do
      [ -f "$f" ] || continue
      wanted "${f##*/}" || continue
      copy_file "$f" "$T$dir/${f##*/}" || return 1
    done
  done
  for f in "$SYS"/*.rc; do
    [ -f "$f" ] || continue
    copy_file "$f" "$T/rc/${f##*/}" || return 1
  done
  service list > "$T/service-list.txt" 2>&1 || return 1
  sync || return 1
  : > "$T/copy-complete"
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
  mkdir -p "$U" || return 1
  for S in "$D"/session-*; do
    [ -d "$S" ] || continue
    [ -f "$S/done" ] || return 1
  done
  if [ "$1" != "$last" ]; then
    toast "AA 길안내 분석: USB로 복사 중입니다. 끝났다는 알림이 나올 때까지 USB를 빼지 마세요"
  fi
  for S in "$D"/session-*; do
    [ -d "$S" ] || continue
    for f in "$S"/*; do
      [ -f "$f" ] || continue
      copy_file "$f" "$U/${S##*/}/${f##*/}" || return 1
    done
  done
  copy_system "$U/system" || return 1
  sync
}

main() {
  while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 2; done
  mkdir -p "$D"
  n=$(cat "$D/count" 2>/dev/null)
  n=${n:-0}
  if [ "$n" -lt "$SESSIONS" ]; then
    n=$((n + 1))
    echo "$n" > "$D/count"
    rm -f "$D/export-complete"
    toast "AA 길안내 분석: 기록 시작 ($n/$SESSIONS, ${REC_MIN}분). 안드로이드 오토 길안내를 켜 주세요"
    ( record_session "$D/session-$n-$(stamp)"
      toast "AA 길안내 분석: 기록 끝 ($n/$SESSIONS). 설치에 쓴 USB를 꽂으면 결과를 복사합니다" ) &
  fi
  last=
  while :; do
    u=$(find_usb)
    if [ -n "$u" ] && { [ "$u" != "$last" ] || [ -f "$D/pending" ]; }; then
      rm -f "$D/pending" "$D/export-complete"
      if export_to "$u" && : > "$D/export-complete"; then
        toast "AA 길안내 분석: USB 복사 끝. 이제 USB를 빼도 됩니다"
      else
        : > "$D/pending"
        if [ "$u" != "$last" ]; then
          toast "AA 길안내 분석: USB 복사 대기 중. 원본 기록은 보존됩니다"
        fi
      fi
    fi
    last=$u
    # PC test: wait for the recording to end, check once more, then exit.
    if [ -n "$AANAV_ONCE" ]; then
      [ "$AANAV_ONCE" = 2 ] && return 0
      wait; AANAV_ONCE=2; continue
    fi
    sleep 15
  done
}

main
