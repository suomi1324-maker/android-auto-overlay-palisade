#!/system/bin/sh
# Uninstall: stop a running logcat. Delete the records only if they were already copied to USB (keep them otherwise).
D=/data/local/tmp/palisade-aanav
p=$(cat "$D/logcat.pid" 2>/dev/null)
[ -n "$p" ] && kill "$p" 2>/dev/null
if [ -f "$D/export-complete" ]; then
  rm -r "$D" 2>/dev/null
fi
exit 0
