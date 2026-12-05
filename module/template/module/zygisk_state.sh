#!/system/bin/sh
MODDIR=${0%/*}
DEFAULT_DESC='Sui-Next Zygisk module. Managed by the Sui-Next manager app.'

active_desc() {
  lang=$(getprop persist.sys.locale)
  [ -z "$lang" ] && lang=$(getprop ro.product.locale)
  case "$lang" in
    zh-Hant*|zh-TW*|zh-HK*) echo '√ 已生效-工作中，已橋接管理器' ;;
    ja*) echo '√ 有効-動作中、マネージャーへブリッジ済み' ;;
    zh*) echo '√ 已生效-工作中，已桥接管理器' ;;
    *) echo '√ Active - running, manager bridged' ;;
  esac
}

set_desc() {
  desc=$1
  for p in "$MODDIR/module.prop" /data/adb/modules_update/sui_next/module.prop /data/adb/modules/sui_next/module.prop; do
    [ -f "$p" ] || continue
    [ "$(grep '^description=' "$p")" = "description=$desc" ] && continue
    grep -q '^description=' "$p" && sed -i "s|^description=.*|description=$desc|" "$p"
  done
}

injected() {
  for pid in $(pidof system_server zygote zygote64); do
    grep -q 'sui_next/zygisk/' "/proc/$pid/maps" 2>/dev/null && return 0
  done
  return 1
}

while true; do
  if injected; then
    echo 1 > "$MODDIR/zygote_injected"
    set_desc "$(active_desc)"
  else
    echo 0 > "$MODDIR/zygote_injected"
    set_desc "$DEFAULT_DESC"
  fi
  sleep 30
done
