#!/system/bin/sh
# 卸载模块时恢复默认值
RP=""
for p in /data/adb/ksu/bin/resetprop /data/adb/magisk/resetprop; do
    if [ -x "$p" ]; then RP="$p"; break; fi
done
if [ -n "$RP" ]; then
    "$RP" persist.sys.force_32bit_install false
else
    setprop persist.sys.force_32bit_install false
fi
