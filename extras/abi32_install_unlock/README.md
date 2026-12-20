# abi32_install_unlock（KernelSU / Magisk 模块）

解决 HyperOS 3（Android 16，如 OS3.0.308，Redmi 25102RKBEC）安装纯 32 位 APK 报
`INSTALL_FAILED_NO_MATCHING_ABIS (res=-113)` 的问题。

设备 `ro.product.cpu.abilist` 只声明 `arm64-v8a`、`ro.zygote=zygote64`，但系统 32 位运行时完整。
原因是 `persist.sys.force_32bit_install` 在 OTA 后丢失（默认 false）；该属性需在 init 阶段生效。

## 文件

| 文件 | 作用 |
|---|---|
| `post-fs-data.sh` | 开机最早阶段 `resetprop persist.sys.force_32bit_install true` |
| `service.sh` | 开机 30 秒后兜底再写一次（防 OTA 清属性） |
| `uninstall.sh` | 卸载时改回 `false` |

resetprop 查找顺序：`/data/adb/ksu/bin/resetprop` → `/data/adb/magisk/resetprop` → `setprop`。

## 安装

KernelSU / Magisk 管理器 → 模块 → 从本地安装，选择 `abi32_install_unlock_v1.1.zip`（用仓库根目录 `extras/` 下的同名 zip）。
安装时不重启也会立即生效；重启后由 `post-fs-data.sh` 保持。

## 验证

```sh
getprop persist.sys.force_32bit_install   # 应返回 true
```
