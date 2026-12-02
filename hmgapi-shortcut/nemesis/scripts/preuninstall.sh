#!/system/bin/sh
# 제거 전: HMG-API에서 모드를 빼고 적용해 메뉴를 순정으로 되돌립니다.
# 업데이트로 불렸을 때(새 패키지가 stage에 있을 때)는 아무것도 하지 않고, 새 postinstall이 덮어씁니다.
umask 077
H=${ROOT:-}/system/bin/hmgapid
ID=$(cat mod/id)
[ "$HMGAPI_NEMESIS_SYNC" = 1 ] && { echo "HMG-API 목록 동기화: 모드는 그대로 둡니다"; exit 0; }
PKG=hmgapi.$ID
STAGE=${ROOT:-}/data/local/tmp/nemesis/stage/$PKG
case "$(cat /proc/$PPID/cmdline 2>/dev/null)" in
  *uninstall*) ;;
  *) if grep -q "^id=$PKG\$" "$STAGE/NEMESIS.data" 2>/dev/null; then echo "업데이트: 모드는 그대로 둡니다"; exit 0; fi ;;
esac
M=${ROOT:-}/data/hmgapi/mods/$ID
[ -d "$M" ] || { echo "HMG-API에 $ID 가 없습니다: 할 일 없음"; exit 0; }
if [ ! -x "$H" ]; then rm -rf "$M"; echo "HMG-API가 없어 모드 폴더만 지웠습니다"; exit 0; fi
"$H" ping >/dev/null 2>&1 || "$H" daemon >/dev/null 2>&1
"$H" engine remove "$ID" --from-nemesis || { echo "HMG-API가 $ID 를 빼지 못했습니다: 패키지를 남겨 둡니다"; exit 1; }
"$H" engine apply || echo "모드는 뺐지만 아직 적용되지 않았습니다: HMG-API 앱에서 변경 적용을 눌러 주세요"
exit 0
