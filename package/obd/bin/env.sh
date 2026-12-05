#!/system/bin/sh
# 헤드유닛 블루투스 환경 기록 (읽기만). 결과는 obd mask 로 주소 뒤 3바이트 등을 가린 뒤 저장됩니다.
pick() { # pick <글롭 패턴>... : 하나라도 맞는 줄만 (grep 없이)
  while read -r line; do
    for p in "$@"; do case "$line" in $p) echo "$line"; break ;; esac; done
  done
}
BLUE='*[Bb][Ll][Uu][Ee]*'; BT='*[Bb][Tt]*'; BRCM='*[Bb][Rr][Cc][Mm]*'; BCM='*[Bb][Cc][Mm]*'; BDROID='*[Bb][Dd][Rr][Oo][Ii][Dd]*'

sec() { echo ""; echo "== $1"; }
echo "Palisade 블루투스 OBD 점검: 헤드유닛 블루투스 환경"
sec "기본"; getprop ro.build.version.release; getprop ro.build.display.id; getprop ro.product.vehicleinfo
sec "블루투스 속성"; getprop | pick "$BLUE" "*bt.*" "$BDROID" "$BRCM" "$BCM"
sec "서비스"; service list 2>&1 | pick "$BLUE" "*[Gg][Aa][Tt][Tt]*"
sec "프로세스"; ps 2>&1 | pick "$BLUE" "$BT" "*bsa*" "$BRCM"
sec "패키지"; pm list packages 2>&1 | pick "$BLUE" "*bt*" "*broadcom*"
sec "기능"; pm list features 2>&1 | pick "$BLUE" "*usb*"
sec "시스템 앱"; ls /system/app /system/priv-app 2>&1 | pick "$BLUE" "$BT"
sec "장치 파일"; ls -l /dev 2>&1 | pick "*rfcomm*" "*ttyTCC1*" "*tcc_bt*" "*hci*" "*uhid*" "*ttyUSB*" "*ttyACM*"
sec "/proc/tty/drivers"; cat /proc/tty/drivers 2>&1
sec "커널 모듈"; cat /proc/modules 2>&1
sec "USB 장치"; for d in /sys/bus/usb/devices/*; do
  [ -f "$d/idVendor" ] && echo "${d##*/} $(cat $d/idVendor 2>/dev/null):$(cat $d/idProduct 2>/dev/null) $(cat $d/product 2>/dev/null)"
done
sec "bluetooth_manager"; dumpsys bluetooth_manager 2>&1 | pick "*nabled*" "*state*" "*ddress*"
