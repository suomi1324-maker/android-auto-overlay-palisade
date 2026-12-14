#!/system/bin/sh
# 설치 후: 들어 있는 HMG-API 모드를 HMG-API 엔진으로 설치하고 적용합니다
# (HMG-API 앱의 "USB 업데이트 확인"과 "변경 적용"과 같은 일).
umask 077
H=${ROOT:-}/system/bin/hmgapid
ID=$(cat mod/id)
[ "$HMGAPI_NEMESIS_SYNC" = 1 ] && { echo "HMG-API 목록 동기화: 할 일 없음"; exit 0; }
toast() {
  [ "$(getprop sys.boot_completed)" = 1 ] || return 0
  am broadcast -a com.hkmc.intent.action.TOAST -e com.hkmc.intent.extra.TOAST_MESSAGE "$1" \
    --ez com.hkmc.intent.extra.TOAST_POPUPSHOWING true >/dev/null 2>&1
}
[ -x "$H" ] || { echo "HMG-API가 없습니다"; exit 1; }
"$H" ping >/dev/null 2>&1 || "$H" daemon >/dev/null 2>&1
new=yes
[ -d "${ROOT:-}/data/hmgapi/mods/$ID" ] && new=no
if ! "$H" engine install "$PWD/mod/package.zip" --from-nemesis; then
  echo "HMG-API가 $ID 설치를 거부했습니다 (위 내용 참고). NEMESIS 매니저에서 이 패키지를 지워 주세요."
  toast "바로가기 설치 실패: NEMESIS 기록을 확인하세요"
  exit 1
fi
if ! r=$("$H" engine apply 2>&1); then
  echo "$r"
  if [ $new = yes ]; then
    "$H" engine remove "$ID" --from-nemesis >/dev/null 2>&1
    echo "HMG-API가 적용하지 못해 설치를 되돌렸습니다."
  else
    echo "업데이트는 들어갔지만 적용하지 못했습니다: HMG-API 앱에서 변경 적용을 눌러 주세요."
  fi
  toast "바로가기 적용 실패: HMG-API 앱을 확인하세요"
  exit 1
fi
echo "$r"
case $r in
  *"restart the head unit"*) toast "바로가기 설치됨: 헤드유닛을 다시 켜면 메뉴에 나옵니다" ;;
  *) toast "바로가기 설치됨: 순정 메뉴에 '5W AA/CarPlay Widget'" ;;
esac
exit 0
