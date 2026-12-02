#!/system/bin/sh
# 설치 전: HMG-API가 있는지만 확인합니다. 실패하면 NEMESIS가 아무것도 복사하지 않습니다.
if [ ! -x "${ROOT:-}/system/bin/hmgapid" ]; then
  echo "HMG-API가 설치되어 있지 않습니다: HMG-API를 먼저 설치하세요"
  exit 1
fi
[ -f mod/id ] && [ -f mod/package.zip ] || { echo "모드 파일(mod/package.zip)이 없습니다"; exit 1; }
exit 0
