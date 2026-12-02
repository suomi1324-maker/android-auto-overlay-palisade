#!/system/bin/sh
# NEMESIS 매니저의 실행 버튼: 상태 창 설정 화면을 엽니다.
[ "$(getprop sys.boot_completed)" = 1 ] || { echo "Android가 아직 켜지는 중입니다"; exit 1; }
case "$(pm path com.palisade.aawidget 2>/dev/null)" in
  package:*) ;;
  *) echo "상태 창 앱(palisade.aawidget)이 아직 설치되지 않았습니다"; exit 1 ;;
esac
out="$(am start -n com.palisade.aawidget/.SettingsActivity 2>&1)"
case "$out" in *Error*|*Exception*) echo "열지 못했습니다: $out"; exit 1 ;; esac
echo "상태 창 설정을 열었습니다"
exit 0
