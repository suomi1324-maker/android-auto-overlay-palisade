#!/system/bin/sh
# 설치 직후: 임시 폴더를 만들고, Android가 켜져 있으면 상태 창 앱을 켭니다.
# HMG-API가 있으면 같이 든 바로가기 모드(순정 메뉴·별 버튼)도 설치합니다. 없으면 건너뜁니다(상태 창은 그대로 설치).
mkdir -p /data/local/tmp/palisade-aawidget 2>/dev/null
chmod 755 /data/local/tmp/palisade-aawidget 2>/dev/null
toast() {
  [ "$(getprop sys.boot_completed)" = 1 ] || return 0
  am broadcast -a com.hkmc.intent.action.TOAST -e com.hkmc.intent.extra.TOAST_MESSAGE "$1" \
    --ez com.hkmc.intent.extra.TOAST_POPUPSHOWING true >/dev/null 2>&1
}
msg="안드로이드 오토 상태 창 설치됨"
H=${ROOT:-}/system/bin/hmgapid
if [ -x "$H" ] && [ -f mod/id ] && [ -f mod/package.zip ]; then
  "$H" ping >/dev/null 2>&1 || "$H" daemon >/dev/null 2>&1
  if (umask 077; "$H" engine install "$PWD/mod/package.zip" --from-nemesis); then
    if r=$("$H" engine apply 2>&1); then
      echo "$r"
      case $r in
        *"restart the head unit"*) msg="$msg, 바로가기는 헤드유닛을 다시 켜면 메뉴에 나옵니다" ;;
        *) msg="$msg, 순정 메뉴에 'AA 차량 상태 창' 추가" ;;
      esac
    else
      echo "$r"
      echo "바로가기 모드는 들어갔지만 적용하지 못했습니다: HMG-API 앱에서 변경 적용을 눌러 주세요"
      msg="$msg (바로가기는 HMG-API 앱에서 변경 적용 필요)"
    fi
  else
    echo "HMG-API가 바로가기 모드를 받지 않았습니다. 상태 창은 정상 설치됩니다."
    msg="$msg (바로가기 설치 실패)"
  fi
else
  echo "HMG-API가 없어 바로가기는 건너뜁니다"
fi
if [ "$(getprop sys.boot_completed)" = 1 ]; then
  am startservice -n com.palisade.aawidget/.OverlayService >/dev/null 2>&1
  toast "$msg"
fi
exit 0
