#!/system/bin/sh
# 最早阶段写入，确保 system_server / PackageManagerService 启动前属性已就位
MODDIR=${0%/*}
RP=""
for p in /data/adb/ksu/bin/resetprop /data/adb/magisk/resetprop; do
    if [ -x "$p" ]; then RP="$p"; break; fi
done
if [ -n "$RP" ]; then
    "$RP" persist.sys.force_32bit_install true
else
    setprop persist.sys.force_32bit_install true
fi
