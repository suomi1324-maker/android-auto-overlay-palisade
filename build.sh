#!/bin/sh
# 안드로이드 오토 상태 창 패키지 빌드.
#   TOOLS/android-19.jar, (SDK 없으면) TOOLS/dx.jar 와 TOOLS/aapt
#   ANDROID_BUILD_TOOLS 가 있으면(GitHub Actions) 그 안의 aapt, d8, zipalign, apksigner 를 씁니다.
# 결과: out/palisade-aawidget-usb.zip  (압축을 풀어 USB 루트에 복사)
set -e
HERE=$(cd "$(dirname "$0")" && pwd)
TOOLS=${TOOLS:-$HERE/.tools}
AJAR=$TOOLS/android-19.jar
DX="java -cp $TOOLS/dx.jar com.android.dx.command.Main"
AAPT=${AAPT:-$TOOLS/aapt}
BT=${ANDROID_BUILD_TOOLS:-}
if [ -n "$BT" ]; then AAPT=$BT/aapt; fi
SIGN=$HERE/sign
# 서명 키는 저장소에 넣지 않습니다. GitHub Actions 는 비밀값 APK_SIGN_KEY_PEM 을 파일로 써서 넘깁니다.
# 직접 빌드할 때는 SIGN_KEY 에 PKCS#8 PEM 키 파일 경로를 주세요.
SIGN_KEY=${SIGN_KEY:-$SIGN/release-key.pem}
SIGN_CERT=$SIGN/release-cert.pem
[ -f "$SIGN_KEY" ] || { echo "서명 키가 없습니다: SIGN_KEY=$SIGN_KEY"; exit 1; }
OUT=$HERE/out
B=$OUT/build
rm -rf "$B"; mkdir -p "$B/col" "$B/app/classes" "$B/app/gen" "$B/pkg/lib" "$B/pkg/app" "$B/usb/packages" "$B/test"

JAVAC="javac -nowarn -encoding UTF-8 -source 8 -target 8 -Xlint:-options"

echo "== PC 시험"
$JAVAC -d "$B/test" $(find "$HERE/test/src" -name '*.java') "$HERE/collector/src/com/palisade/aawidget/collector/Main.java" "$HERE/app/src/com/palisade/aawidget/VehicleState.java"
java -cp "$B/test" com.palisade.aawidget.collector.HostTest

dex() { # dex <out.jar|out.dex> <classes dir>
  if [ -n "$BT" ]; then
    d=$(mktemp -d); "$BT/d8" --min-api 19 --release --lib "$AJAR" --output "$d" $(find "$2" -name '*.class')
    case "$1" in
      *.jar) (cd "$d" && rm -f "$1" && zip -q "$1" classes.dex) ;;
      *) cp "$d/classes.dex" "$1" ;;
    esac
  else
    $DX --dex --min-sdk-version=19 --output="$1" "$2"
  fi
}

echo "== 수집기 (collector.jar)"
$JAVAC -bootclasspath "$AJAR" -d "$B/col" "$HERE/collector/src/com/palisade/aawidget/collector/Main.java"
dex "$B/pkg/lib/collector.jar" "$B/col"

echo "== 상태 창 앱 (aawidget.apk)"
"$AAPT" package -f -m -J "$B/app/gen" -M "$HERE/app/AndroidManifest.xml" -S "$HERE/app/res" -I "$AJAR" -F "$B/app/unsigned.apk"
$JAVAC -bootclasspath "$AJAR" -d "$B/app/classes" $(find "$HERE/app/src" "$B/app/gen" -name '*.java')
dex "$B/app/classes.dex" "$B/app/classes"
(cd "$B/app" && "$AAPT" add unsigned.apk classes.dex >/dev/null)
if [ -n "$BT" ]; then
  openssl pkcs8 -topk8 -nocrypt -inform PEM -outform DER -in "$SIGN_KEY" -out "$B/app/key.pk8"
  "$BT/zipalign" -f 4 "$B/app/unsigned.apk" "$B/app/aligned.apk"
  "$BT/apksigner" sign --min-sdk-version 19 --v1-signing-enabled true --v2-signing-enabled false --v3-signing-enabled false \
    --key "$B/app/key.pk8" --cert "$SIGN_CERT" --out "$B/pkg/app/aawidget.apk" "$B/app/aligned.apk"
  "$BT/apksigner" verify --min-sdk-version 19 --verbose "$B/pkg/app/aawidget.apk"
  "$AAPT" dump badging "$B/pkg/app/aawidget.apk" | head -5
  rm -f "$B/app/key.pk8"
else
  python3 "$SIGN/sign_v1.py" "$B/app/unsigned.apk" "$B/pkg/app/aawidget.apk" "$SIGN_KEY" "$SIGN_CERT"
fi

echo "== NEMESIS 패키지"
cp -r "$HERE/package/NEMESIS.data" "$HERE/package/svc" "$HERE/package/scripts" "$B/pkg/"
chmod 755 "$B/pkg/svc/"*.sh "$B/pkg/scripts/"*.sh
(cd "$B/pkg" && zip -q -r -X ../usb/packages/palisade.aawidget.zip NEMESIS.data svc scripts lib app)
cat > "$B/usb/NEMESIS.data" <<'EON'
[nemesis]
version=1.0
type=install
path=packages/palisade.aawidget.zip
EON
rm -f "$OUT/palisade-aawidget-usb.zip"
(cd "$B/usb" && zip -q -r -X "$OUT/palisade-aawidget-usb.zip" NEMESIS.data packages)
ls -l "$OUT/palisade-aawidget-usb.zip"

echo "== 바로가기 NEMESIS 패키지 (HMG-API 모드를 담음)"
S=$HERE/hmgapi-shortcut/nemesis
mkdir -p "$B/sc/packages"
(cd "$S" && chmod 755 scripts/*.sh bin/*.sh && zip -q -r -X "$B/sc/packages/hmgapi.palisade-aawidget-shortcut.zip" NEMESIS.data bin mod scripts)
cat > "$B/sc/NEMESIS.data" <<'EON'
[nemesis]
version=1.0
type=install
path=packages/hmgapi.palisade-aawidget-shortcut.zip
EON
rm -f "$OUT/palisade-aawidget-shortcut-usb.zip"
(cd "$B/sc" && zip -q -r -X "$OUT/palisade-aawidget-shortcut-usb.zip" NEMESIS.data packages)
ls -l "$OUT/palisade-aawidget-shortcut-usb.zip"

echo "== AA 길안내 분석 패키지 (읽기 전용)"
R=$HERE/aa-nav-recon
mkdir -p "$B/nr/packages"
(cd "$R" && chmod 755 svc/*.sh scripts/*.sh && zip -q -r -X "$B/nr/packages/palisade.aanavrecon.zip" NEMESIS.data svc scripts)
cat > "$B/nr/NEMESIS.data" <<'EON'
[nemesis]
version=1.0
type=install
path=packages/palisade.aanavrecon.zip
EON
rm -f "$OUT/palisade-aanav-recon-usb.zip"
(cd "$B/nr" && zip -q -r -X "$OUT/palisade-aanav-recon-usb.zip" NEMESIS.data packages)
ls -l "$OUT/palisade-aanav-recon-usb.zip"
