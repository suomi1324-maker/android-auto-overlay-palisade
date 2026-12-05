#!/system/bin/sh
# 제거: 상태 창을 끄고 임시 파일을 지웁니다. (앱과 수집기 서비스는 NEMESIS가 지웁니다.)
# 업데이트로 불렸을 때(새 패키지가 stage에 있을 때)는 바로가기 모드를 그대로 둡니다. 새 postinstall이 덮어씁니다.
update=no
case "$(cat /proc/$PPID/cmdline 2>/dev/null)" in
  *uninstall*) ;;
  *) grep -q "^id=palisade.aawidget\$" "${ROOT:-}/data/local/tmp/nemesis/stage/palisade.aawidget/NEMESIS.data" 2>/dev/null && update=yes ;;
esac
if [ $update = no ] && [ -f mod/id ]; then
  ID=$(cat mod/id)
  H=${ROOT:-}/system/bin/hmgapid
  if [ -d "${ROOT:-}/data/hmgapi/mods/$ID" ] && [ -x "$H" ]; then
    "$H" ping >/dev/null 2>&1 || "$H" daemon >/dev/null 2>&1
    if "$H" engine remove "$ID" --from-nemesis; then
      "$H" engine apply || echo "바로가기는 뺐지만 아직 적용되지 않았습니다: HMG-API 앱에서 변경 적용을 눌러 주세요"
    else
      echo "HMG-API가 바로가기($ID)를 빼지 못했습니다: HMG-API 앱에서 지워 주세요"
    fi
  fi
fi
am stopservice -n com.palisade.aawidget/.OverlayService >/dev/null 2>&1
# 설정(연료 최대치, 줄 선택, 크기·위치)을 앱 밖에 보관합니다. 업데이트 때 앱이 지워졌다 다시 깔려도
# 새 postinstall 이 되돌려 놓습니다. 완전히 지울 때는 보관본도 지웁니다.
KEEP=/data/local/tmp/palisade-aawidget-keep
PREF=/data/data/com.palisade.aawidget/shared_prefs/aawidget.xml
case "$(cat /proc/$PPID/cmdline 2>/dev/null)" in
  *uninstall*) rm -r "$KEEP" 2>/dev/null ;;
  *) if [ -f "$PREF" ]; then
       mkdir -p "$KEEP" && cat "$PREF" > "$KEEP/aawidget.xml" && chmod 600 "$KEEP/aawidget.xml" && echo "설정을 보관했습니다"
     fi ;;
esac
# OBD 실시간 읽기 프로세스를 멈춥니다 (수집기가 띄운 obd.jar live).
for pid in $(ls /proc 2>/dev/null); do
  case "$pid" in *[!0-9]*) continue ;; esac
  case "$(cat /proc/$pid/cmdline 2>/dev/null)" in *com.palisade.obd.Main*) kill "$pid" 2>/dev/null ;; esac
done
rm -r /data/local/tmp/palisade-aawidget 2>/dev/null
# 켰던 알림 접근(곡 정보용)에서 이 앱만 뺍니다.
ML=com.palisade.aawidget/com.palisade.aawidget.MediaListener
cur=$(settings get secure enabled_notification_listeners 2>/dev/null)
case "$cur" in
  *"$ML"*)
    # 4.4 순정에는 tr/sed 가 없을 수 있어 셸만으로 나눕니다.
    new=; old_ifs=$IFS; IFS=:
    for x in $cur; do [ "$x" = "$ML" ] || [ -z "$x" ] || new=${new:+$new:}$x; done
    IFS=$old_ifs
    settings put secure enabled_notification_listeners "$new" >/dev/null 2>&1 ;;
esac
exit 0
