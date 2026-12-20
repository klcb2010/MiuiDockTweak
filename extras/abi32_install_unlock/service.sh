#!/system/bin/sh
# 开机后兜底再写一次（处理 OTA 后属性丢失的情况）
MODDIR=${0%/*}
sleep 30
RP=""
for p in /data/adb/ksu/bin/resetprop /data/adb/magisk/resetprop; do
    if [ -x "$p" ]; then RP="$p"; break; fi
done
if [ -n "$RP" ]; then
    "$RP" persist.sys.force_32bit_install true
else
    setprop persist.sys.force_32bit_install true
fi
