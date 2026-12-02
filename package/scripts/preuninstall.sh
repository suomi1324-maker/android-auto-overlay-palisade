#!/system/bin/sh
# 제거: 상태 창을 끄고 임시 파일을 지웁니다. (앱과 수집기 서비스는 NEMESIS가 지웁니다.)
am stopservice -n com.palisade.aawidget/.OverlayService >/dev/null 2>&1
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
