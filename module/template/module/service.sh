#!/system/bin/sh
MODDIR=${0%/*}
if [ -x "$MODDIR/zygisk_state.sh" ]; then
  "$MODDIR/zygisk_state.sh" >/dev/null 2>&1 &
fi
exec "$MODDIR/bin/sui_supervisor" "$MODDIR"
