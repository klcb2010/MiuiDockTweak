# MiuiDockTweak

LSPosed 模块，用于小米桌面（`com.miui.home`，HyperOS / MIUI）：
隐藏页面指示器，并让 Dock 栏贴近屏幕底部。

## 应用方法

1. 安装 APK（debug 签名，直接安装即可）。
2. LSPosed → 模块 → 勾选 **桌面 Dock 微调** → 作用域只勾 **系统桌面**（`com.miui.home`）。
3. 重启系统桌面：设置 → 应用 → 应用管理 → 系统桌面 → 强行停止（或重启手机）。
4. 打开模块图标可调参数，改完再强行停止一次桌面生效。

## 设置项

| 项 | 默认 | 说明 |
|---|---|---|
| 隐藏页面指示器 | 开 | 隐藏 Workspace 底部的分页指示条，并把它占的高度还给桌面网格 |
| Dock 距屏幕底部（dp） | 0 | Dock 底边到屏幕底边的间距，0 = 贴底 |
| 额外下移 Dock（dp） | 0 | 若某些机型 Dock 位置不跟随上面的值，用它整体下推 |
| 输出诊断日志 | 关 | 打开后在 LSPosed 日志 / logcat（tag `MiuiDockTweak`）里打印桌面 View 树 |

## 改动点（不改原有逻辑）

对 `com.miui.home` 进程只做以下 hook：

| 类 | 方法 | 处理 |
|---|---|---|
| `com.miui.home.common.gridconfig.GridSizeCalRules` | `getIndicatorHeight()` | 返回 0（指示器不再占位） |
| 同上 | `getWorkspaceIndicatorMarginBottom()` | 返回 0 |
| 同上 | `getHotseatMarginBottom()` | 返回设置的底部间距（默认 0） |
| `com.miui.home.launcher.pageindicators.LauncherIndicator` | `onAttachedToWindow()` | 设为 `GONE`，并在 `onPreDraw` 里保持 |
| `com.miui.home.launcher.hotseats.HotSeats` | `onAttachedToWindow()` | 仅在"额外下移"不为 0 时设置 `translationY` |

以上 `GridSizeCalRules` 的三个 getter 是桌面网格尺寸计算的入口（`GridConfig` 只是转发），
改它们等于告诉桌面"指示器高度为 0、Dock 底部间距为 0"，网格与 Dock 会按新值重新排布，
不涉及任何视图层级替换或资源替换。

## 构建

- AGP 8.5.2 / Gradle 8.7 / JDK 17 / compileSdk 35 / minSdk 26
- `./gradlew assembleDebug`，或直接用仓库里的 GitHub Actions（每次 push 自动出 APK 并发 Release）
- Xposed API：`de.robv.android.xposed:api:82`（compileOnly，从 aliyun 镜像取）
