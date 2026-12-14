# MiuiDockTweak

LSPosed 模块，用于小米桌面（`com.miui.home`，HyperOS / MIUI）：
隐藏页面指示器、Dock 栏贴底、补满桌面图标行数（默认 7 行）。

## 应用方法

1. 安装 APK。
2. LSPosed → 模块 → 勾选 **桌面 Dock 微调** → 作用域只勾 **系统桌面**（`com.miui.home`）。
3. 重启系统桌面：设置 → 应用 → 应用管理 → 系统桌面 → 强行停止。
4. 打开模块图标调参数，点「重启桌面」（首次会弹 root 授权）即可生效，无需手动强停。

## 设置项

| 项 | 默认 | 说明 |
|---|---|---|
| 隐藏页面指示器 | 开 | 隐藏 Workspace 底部的分页指示条 |
| 桌面行数 | 7 | 强制桌面网格行数；0 = 跟随系统设置 |
| Dock 距屏幕底部（dp） | 0 | Dock 底边到屏幕底边的间距，0 = 贴底 |
| 额外下移 Dock（dp） | 0 | 个别机型 Dock 位置不跟随时用它整体下推 |
| 输出诊断日志 | 关 | 打开后在 logcat（tag `MiuiDockTweak`）打印桌面 View 树 |
| 重启桌面按钮 | - | 通过 root 执行 `pidof com.miui.home` → `kill -9` → `am start HOME` |

## 改动点（不改原有逻辑）

| 类 | 方法 | 处理 |
|---|---|---|
| `com.miui.home.common.gridconfig.GridSizeCalRules` | `getIndicatorHeight()` | 返回 0 |
| 同上 | `getWorkspaceIndicatorMarginBottom()` | 返回 0 |
| 同上 | `getHotseatMarginBottom()` | 返回设置的底部间距（默认 0） |
| `com.miui.home.common.gridconfig.PhoneDeviceRules` | `calGridSizeByFixedRows(int,int,int)` | 第 2 个参数（行数）改为设置值 |
| 同上 | `calCellCountY()` | 返回设置值 |
| 同上 | `calCellCountYWithVariableValues(int,int)` | 返回设置值 |
| `com.miui.home.launcher.pageindicators.LauncherIndicator` | `onAttachedToWindow()` | 设为 `GONE`，`onPreDraw` 里保持 |
| `com.miui.home.launcher.hotseats.HotSeats` | `onAttachedToWindow()` | 仅在"额外下移"不为 0 时设 `translationY` |

尺寸链路（HyperOS 3 实测）：
- Dock 位置：`HotSeats.onMeasure()` 把 `DeviceConfigs.getHotSeatsMarginBottom()` 写成 `layoutParams.bottomMargin`，
  高度取 `DeviceConfigs.getHotSeatsHeight()`（= 单个 Dock 图标高）。
- 桌面网格：`GridSizeCalRules.calVariableValues()` 用「屏幕高 − 状态栏 − 顶部 padding − 行数×cell 高」算剩余空间，
  再按 `getScreenTopRation / getIndicatorRation / getScreenBottomRation` 分给顶部留白、指示器、Dock 底部留白。
  行数越多，剩余空间越小，最后一行自然越贴近 Dock。

## 构建

- AGP 8.5.2 / Gradle 8.7 / JDK 17 / compileSdk 35 / minSdk 26
- 仓库自带 GitHub Actions：push 即构建 debug APK 并发 Release
- Xposed API：`de.robv.android.xposed:api:82`（compileOnly）
