package com.miui.docktweak;

import android.content.res.Resources;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * LSPosed hook entry for com.miui.home (HyperOS / MIUI launcher).
 *
 *  1) 不显示页面指示器
 *  2) Dock 栏贴底（可设置底部间距）
 *  3) 图标行数可调（默认 7 行）
 *  4) 图标最后一行与 Dock 的间距可调（通过放大网格 cell 高度，把剩余高度摊到行距里）
 */
public class HookEntry implements IXposedHookLoadPackage {

    public static final String TAG = "MiuiDockTweak";

    private static final String LAUNCHER_PKG = "com.miui.home";
    private static final String MODULE_PKG = "com.miui.docktweak";
    private static final String PREFS_NAME = "config";

    private static final String CLS_GRID_RULES = "com.miui.home.common.gridconfig.GridSizeCalRules";
    private static final String CLS_PHONE_RULES = "com.miui.home.common.gridconfig.PhoneDeviceRules";
    private static final String CLS_INDICATOR = "com.miui.home.launcher.pageindicators.LauncherIndicator";
    private static final String CLS_HOTSEATS = "com.miui.home.launcher.hotseats.HotSeats";

    private static boolean sHideIndicator = true;
    private static int sGapPx = 0;
    private static int sExtraDownPx = 0;
    private static int sRowCount = 7;
    private static int sIconGapPx = 0;
    private static boolean sDump = false;

    private static final String SYSUI_PKG = "com.android.systemui";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (SYSUI_PKG.equals(lpparam.packageName)) {
            BatteryOutline.install(lpparam.classLoader);
            return;
        }
        if (!LAUNCHER_PKG.equals(lpparam.packageName)) {
            return;
        }
        loadPrefs();
        L("attach: hideIndicator=" + sHideIndicator + ", gapPx=" + sGapPx + ", extraDownPx=" + sExtraDownPx
                + ", rowCount=" + sRowCount + ", iconGapPx=" + sIconGapPx + ", dump=" + sDump);

        hookGridSize(lpparam.classLoader);
        hookRowCount(lpparam.classLoader);
        hookCellHeight(lpparam.classLoader);
        hookIndicatorView(lpparam.classLoader);
        hookWorkspaceHitRect(lpparam.classLoader);
        hookHotSeats(lpparam.classLoader);
        AliasHook.install(lpparam.classLoader);
        DragDiag.install(lpparam.classLoader);
    }

    private static float density() {
        return Resources.getSystem().getDisplayMetrics().density;
    }

    private static void loadPrefs() {
        // 1) 优先读 root 写入的配置文件（不依赖 LSPosed 的 XSharedPreferences 代理）
        if (readConfFile()) {
            return;
        }
        // 2) 回退到 XSharedPreferences
        try {
            XSharedPreferences sp = new XSharedPreferences(MODULE_PKG, PREFS_NAME);
            sp.reload();
            sHideIndicator = sp.getBoolean("hide_indicator", true);
            int gapDp = sp.getInt("dock_gap_dp", 0);
            int extraDp = sp.getInt("extra_down_dp", 0);
            int iconGapDp = sp.getInt("icon_gap_dp", 8);
            sRowCount = sp.getInt("row_count", 7);
            sDump = sp.getBoolean("dump_log", false);
            applyDp(gapDp, extraDp, iconGapDp);
            L("prefs from XSharedPreferences");
        } catch (Throwable t) {
            L("loadPrefs failed: " + t);
        }
    }

    private static void applyDp(int gapDp, int extraDp, int iconGapDp) {
        float d = density();
        sGapPx = Math.max(0, Math.round(gapDp * d));
        sExtraDownPx = Math.max(0, Math.round(extraDp * d));
        sIconGapPx = Math.max(0, Math.round(iconGapDp * d));
    }

    private static final String CONF_PRIMARY = "/data/user/0/com.miui.home/files/docktweak.conf";
    private static final String CONF_FALLBACK = "/data/data/com.miui.home/files/docktweak.conf";

    private static boolean readConfFile() {
        try {
            java.io.File f = new java.io.File(CONF_PRIMARY);
            if (!f.exists()) {
                f = new java.io.File(CONF_FALLBACK);
            }
            if (!f.exists()) {
                return false;
            }
            java.util.Properties p = new java.util.Properties();
            java.io.FileInputStream fis = new java.io.FileInputStream(f);
            p.load(fis);
            fis.close();
            sHideIndicator = Boolean.parseBoolean(p.getProperty("hide_indicator", "true"));
            sRowCount = intProp(p, "row_count", 7);
            sDump = Boolean.parseBoolean(p.getProperty("dump_log", "false"));
            applyDp(intProp(p, "dock_gap_dp", 0), intProp(p, "extra_down_dp", 0), intProp(p, "icon_gap_dp", 8));
            L("prefs from file: hide=" + sHideIndicator + " rows=" + sRowCount + " dockGapPx=" + sGapPx
                    + " iconGapPx=" + sIconGapPx + " extraPx=" + sExtraDownPx);
            return true;
        } catch (Throwable t) {
            L("readConfFile failed: " + t);
            return false;
        }
    }

    private static int intProp(java.util.Properties p, String key, int def) {
        try {
            return Math.max(0, Integer.parseInt(p.getProperty(key, String.valueOf(def)).trim()));
        } catch (Throwable t) {
            return def;
        }
    }

    private static void hookGridSize(ClassLoader cl) {
        if (sHideIndicator) {
            hookIntGetter(cl, "getIndicatorHeight", 0);
            hookIntGetter(cl, "getWorkspaceIndicatorMarginBottom", 0);
        }
        hookIntGetter(cl, "getHotseatMarginBottom", sGapPx);
    }

    private static void hookIntGetter(ClassLoader cl, final String method, final int value) {
        try {
            XposedHelpers.findAndHookMethod(CLS_GRID_RULES, cl, method, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    param.setResult(value);
                }
            });
            L("hooked " + method + " => " + value);
        } catch (Throwable t) {
            L("hook " + method + " failed: " + t);
        }
    }

    private static void hookRowCount(ClassLoader cl) {
        final int rows = sRowCount;
        if (rows <= 0) {
            return;
        }
        try {
            XposedHelpers.findAndHookMethod(CLS_PHONE_RULES, cl, "calGridSizeByFixedRows",
                    int.class, int.class, int.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            param.args[1] = rows;
                        }
                    });
            L("hooked calGridSizeByFixedRows -> rows=" + rows);
        } catch (Throwable t) {
            L("hook calGridSizeByFixedRows failed: " + t);
        }
        try {
            XposedHelpers.findAndHookMethod(CLS_PHONE_RULES, cl, "calCellCountY",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            param.setResult(rows);
                        }
                    });
            L("hooked calCellCountY -> " + rows);
        } catch (Throwable t) {
            L("hook calCellCountY failed: " + t);
        }
        try {
            XposedHelpers.findAndHookMethod(CLS_PHONE_RULES, cl, "calCellCountYWithVariableValues",
                    int.class, int.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            param.setResult(rows);
                        }
                    });
            L("hooked calCellCountYWithVariableValues -> " + rows);
        } catch (Throwable t) {
            L("hook calCellCountYWithVariableValues failed: " + t);
        }
    }

    /**
     * 把网格 cell 高度撑大，让「行数 x 行高」正好占到 Dock 上方，剩余高度摊进行距。
     * 等价于把最后一行图标往下推，缩短它与 Dock 的距离。
     */
    private static void hookCellHeight(ClassLoader cl) {
        try {
            XposedHelpers.findAndHookMethod(CLS_GRID_RULES, cl, "calVariableValues",
                    int.class, int.class, int.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            adjustCellHeight(param.thisObject);
                        }
                    });
            L("hooked calVariableValues");
        } catch (Throwable t) {
            L("hook calVariableValues failed: " + t);
        }
    }

    private static volatile boolean sPrimaryOk = false;

    private static void adjustCellHeight(Object rules) {
        try {
            int countY = XposedHelpers.getIntField(rules, "mCellCountY");
            int cellW = XposedHelpers.getIntField(rules, "mCellWidth");
            int cellH = XposedHelpers.getIntField(rules, "mCellHeight");
            int hotseatH = XposedHelpers.getIntField(rules, "mHotseatCellHeight");
            int screenH = XposedHelpers.getIntField(rules, "mScreenHeight");
            Object topPadVal = XposedHelpers.getObjectField(rules, "mWorkspaceTopPadding");
            int topPad = ((Integer) XposedHelpers.callMethod(topPadVal, "getValue")).intValue();
            if (countY <= 0 || cellW <= 0) {
                return;
            }
            // 能正常读到这些私有字段，说明主方案可用，兜底不再插手
            sPrimaryOk = true;
            // Dock 顶边 = screenH - hotseatH - Dock 底部间距；图标区底边再留 sIconGapPx
            int avail = screenH - topPad - hotseatH - sGapPx - sIconGapPx;
            int newH = avail / countY;
            int maxH = Math.round(cellW * 1.5f);
            if (newH > maxH) {
                newH = maxH;
            }
            if (newH < cellH) {
                newH = cellH;
            }
            L("cellHeight calc: screenH=" + screenH + " topPad=" + topPad + " hotseatH=" + hotseatH
                    + " gap=" + sGapPx + " iconGap=" + sIconGapPx + " countY=" + countY
                    + " oldH=" + cellH + " newH=" + newH);
            if (newH != cellH) {
                XposedHelpers.setIntField(rules, "mCellHeight", newH);
            }
        } catch (Throwable t) {
            L("adjustCellHeight failed: " + t);
        }
    }

    private static void hookIndicatorView(ClassLoader cl) {
        if (!sHideIndicator) {
            return;
        }
        try {
            XposedHelpers.findAndHookMethod(CLS_INDICATOR, cl, "onAttachedToWindow",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            hideAndKeep((View) param.thisObject);
                        }
                    });
            L("hooked LauncherIndicator.onAttachedToWindow");
        } catch (Throwable t) {
            L("hook indicator failed: " + t);
        }
    }

    private static void hideAndKeep(final View v) {
        if (v == null) {
            return;
        }
        try {
            v.setVisibility(View.GONE);
            v.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    if (v.getVisibility() != View.GONE) {
                        v.setVisibility(View.GONE);
                    }
                    return true;
                }
            });
            L("indicator hidden");
        } catch (Throwable t) {
            L("hide indicator failed: " + t);
        }
    }

    /**
     * 隐藏页面指示器时我们把 getWorkspaceIndicatorMarginBottom 改成了 0，导致 Workspace.mIndicatorMarginBottom=0，
     * Workspace.getHitRect() 的底边不再扣掉 Dock 区域（原逻辑是 screenBottom - (hotseatMarginBottom+hotseatCellHeight)），
     * 于是拖动落点查找 findDropTarget 会先命中全屏的 Workspace 而永远轮不到 Dock，图标被放进桌面格子。
     * 这里把 Workspace 的命中矩形底边重新夹到 Dock 顶边，恢复系统原来的可放置区域。
     */
    private static void hookWorkspaceHitRect(ClassLoader cl) {
        try {
            XposedHelpers.findAndHookMethod("com.miui.home.launcher.Workspace", cl, "getHitRect",
                    android.graphics.Rect.class, new XC_MethodHook() {
                        private int n = 0;
                        private int errN = 0;
                        private int dbgN = 0;

                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                View ws = (View) param.thisObject;
                                Object launcher = XposedHelpers.getObjectField(ws, "mLauncher");
                                if (launcher == null) {
                                    if (dbgN++ < 5) L("getHitRect: mLauncher null");
                                    return;
                                }
                                Object hsObj = XposedHelpers.callMethod(launcher, "getHotSeats");
                                if (!(hsObj instanceof View)) {
                                    if (dbgN++ < 5) L("getHitRect: hsObj=" + hsObj);
                                    return;
                                }
                                View hs = (View) hsObj;
                                android.graphics.Rect rect = (android.graphics.Rect) param.args[0];
                                int[] wloc = new int[2];
                                int[] hloc = new int[2];
                                ws.getLocationInWindow(wloc);
                                hs.getLocationInWindow(hloc);
                                int offset = wloc[1] - rect.top;
                                int hsTopInParent = hloc[1] - offset;
                                if (dbgN++ < 5) {
                                    L("getHitRect: rect=" + rect.toShortString() + " wlocY=" + wloc[1]
                                            + " hlocY=" + hloc[1] + " offset=" + offset
                                            + " hsTop=" + hsTopInParent + " attached=" + hs.isAttachedToWindow());
                                }
                                if (hs.isAttachedToWindow() && hsTopInParent > rect.top
                                        && rect.bottom > hsTopInParent) {
                                    rect.bottom = hsTopInParent;
                                    if (n++ < 10) {
                                        L("Workspace.getHitRect clamped bottom -> " + hsTopInParent);
                                    }
                                }
                            } catch (Throwable t) {
                                if (errN++ < 5) {
                                    L("getHitRect hook err: " + t);
                                }
                            }
                        }
                    });
            L("hooked Workspace.getHitRect (clamp to dock top)");
        } catch (Throwable t) {
            L("hook Workspace.getHitRect failed: " + t);
        }
    }

    private static void hookHotSeats(ClassLoader cl) {
        // 直接接管 Dock 的底部外边距：onMeasure 里系统会重算 bottomMargin，这里在测量后再盖一次，
        // 保证「Dock 距屏幕底部」这个设置一定落到布局上（不依赖 GridConfig 链路）。
        try {
            XposedHelpers.findAndHookMethod(CLS_HOTSEATS, cl, "onMeasure",
                    int.class, int.class, new XC_MethodHook() {
                        private int n = 0;

                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            View hs = (View) param.thisObject;
                            if (hs == null) {
                                return;
                            }
                            if (sCtx == null) {
                                sCtx = hs.getContext();
                            }
                            ViewGroup.LayoutParams lp = hs.getLayoutParams();
                            if (lp instanceof ViewGroup.MarginLayoutParams) {
                                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                                if (mlp.bottomMargin != sGapPx) {
                                    mlp.bottomMargin = sGapPx;
                                }
                            }
                            // Dock 的视觉位置直接由 translationY 控制（距屏幕底部的距离）
                            float ty = (float) (sExtraDownPx - sGapPx);
                            if (Math.abs(hs.getTranslationY() - ty) > 0.5f) {
                                hs.setTranslationY(ty);
                                L("hotseat translationY = " + ty + " (gap=" + sGapPx
                                        + ", extraDown=" + sExtraDownPx + ")");
                            }
                            if (n++ < 15) {
                                D("measure#" + n + " gap=" + sGapPx + " ty=" + hs.getTranslationY()
                                        + " top=" + hs.getTop() + " h=" + hs.getHeight()
                                        + " lp=" + lp.getClass().getSimpleName()
                                        + " bm=" + (lp instanceof ViewGroup.MarginLayoutParams
                                        ? ((ViewGroup.MarginLayoutParams) lp).bottomMargin : -1));
                            } else if (hs.getTop() > 0 && hs.getTop() < 1800) {
                                // 异常位置（Dock 跑到屏幕中部）也要记下来
                                D("measure-ANOMALY top=" + hs.getTop() + " h=" + hs.getHeight()
                                        + " ty=" + hs.getTranslationY()
                                        + " parentH=" + (hs.getParent() instanceof View
                                        ? ((View) hs.getParent()).getHeight() : -1));
                            }
                        }
                    });
            L("hooked HotSeats.onMeasure (bottomMargin + translationY)");
        } catch (Throwable t) {
            L("hook HotSeats.onMeasure failed: " + t);
        }
        try {
            XposedHelpers.findAndHookMethod(CLS_HOTSEATS, cl, "onAttachedToWindow",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            final View hs = (View) param.thisObject;
                            if (hs == null) {
                                return;
                            }
                            sCtx = hs.getContext();
                            D("=== attach: hide=" + sHideIndicator + " gapPx=" + sGapPx
                                    + " extraDownPx=" + sExtraDownPx + " rowCount=" + sRowCount
                                    + " iconGapPx=" + sIconGapPx + " primaryOk=" + sPrimaryOk);
                            D("hotseat parent=" + (hs.getParent() != null ? hs.getParent().getClass().getName() : "null")
                                    + " lp=" + hs.getLayoutParams().getClass().getName()
                                    + " w=" + hs.getWidth() + " h=" + hs.getHeight());
                            keepTranslation(hs);
                            hs.post(new Runnable() {
                                @Override
                                public void run() {
                                    hs.setTranslationY((float) (sExtraDownPx - sGapPx));
                                    startFallback(hs);
                                    if (sDump) {
                                        startDump(hs);
                                    }
                                }
                            });
                            hs.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    try {
                                        View ws = findWorkspace(hs);
                                        int[] hl = new int[2];
                                        hs.getLocationInWindow(hl);
                                        if (ws != null) {
                                            int[] wl = new int[2];
                                            ws.getLocationInWindow(wl);
                                            D("layout: screenH=" + hs.getRootView().getHeight()
                                                    + " hotseat top=" + hl[1] + " h=" + hs.getHeight()
                                                    + " ty=" + hs.getTranslationY()
                                                    + " | ws top=" + wl[1] + " h=" + ws.getHeight()
                                                    + " padT=" + ws.getPaddingTop() + " padB=" + ws.getPaddingBottom()
                                                    + " ty=" + ws.getTranslationY()
                                                    + " | iconBottom=" + measureIconBottom(ws));
                                        } else {
                                            D("layout: hotseat top=" + hl[1] + " h=" + hs.getHeight()
                                                    + " ws=not-found");
                                        }
                                    } catch (Throwable t) {
                                        L("diag layout failed: " + t);
                                    }
                                }
                            }, 1500);
                        }
                    });
            L("hooked HotSeats.onAttachedToWindow");
        } catch (Throwable t) {
            L("hook HotSeats failed: " + t);
        }
    }

    // ---- 兜底加固：主方案（改 GridSizeCalRules 字段）失效时，按实测几何下移 Workspace ----

    /**
     * Dock 的 translationY 每帧保活（仅当需要上移时介入，target=0 时完全不碰，避免干扰系统动画）。
     */
    private static void keepTranslation(final View hs) {
        final float target = (float) (sExtraDownPx - sGapPx);
        if (Math.abs(target) < 0.5f) {
            return;
        }
        try {
            hs.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    if (Math.abs(hs.getTranslationY() - target) > 0.5f) {
                        hs.setTranslationY(target);
                    }
                    return true;
                }
            });
        } catch (Throwable t) {
            L("keepTranslation failed: " + t);
        }
    }

    /**
     * 布局完成后测量「最后一行图标底边 → Dock 顶边」的实际距离，
     * 若比设置的间距大，就把 Workspace 整体下移相同的差值。
     * 幂等：每次都用 getBottom()/getLocationInWindow 的原始坐标计算，不会累积。
     */
    private static volatile boolean sFallbackArmed = false;

    /** 诊断用：把关键信息同时落到 /data/user/0/com.miui.home/files/docktweak.log（最多 300 行） */
    private static android.content.Context sCtx;
    private static volatile int sFileLines = 0;

    private static void D(String msg) {
        L(msg);
        try {
            if (sCtx == null || sFileLines > 300) {
                return;
            }
            java.io.File f = new java.io.File(sCtx.getFilesDir(), "docktweak.log");
            java.io.FileOutputStream fos = new java.io.FileOutputStream(f, true);
            fos.write((msg + "\n").getBytes("UTF-8"));
            fos.close();
            sFileLines++;
        } catch (Throwable ignored) {
        }
    }

    private static void startFallback(final View hotseat) {
        if (sFallbackArmed) {
            return;
        }
        sFallbackArmed = true;
        try {
            final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
            final View root = hotseat.getRootView();
            if (root == null) {
                return;
            }
            root.getViewTreeObserver().addOnGlobalLayoutListener(
                    new ViewTreeObserver.OnGlobalLayoutListener() {
                        private long last = 0;

                        @Override
                        public void onGlobalLayout() {
                            long now = android.os.SystemClock.uptimeMillis();
                            if (now - last < 250) {
                                return;
                            }
                            last = now;
                            try {
                                applyFallback(hotseat);
                            } catch (Throwable t) {
                                L("fallback failed: " + t);
                            }
                        }
                    });
            // 启动后再补跑几次，覆盖首屏动画/布局抖动
            handler.postDelayed(new Runnable() {
                private int count = 0;

                @Override
                public void run() {
                    try {
                        applyFallback(hotseat);
                    } catch (Throwable ignored) {
                    }
                    if (++count < 8) {
                        handler.postDelayed(this, 600);
                    }
                }
            }, 800);
            L("fallback armed");
        } catch (Throwable t) {
            L("startFallback failed: " + t);
        }
    }

    private static void applyFallback(View hotseat) {
        if (sPrimaryOk) {
            // 主方案（改网格尺寸）正常，兜底完全不插手
            return;
        }
        if (hotseat == null || !hotseat.isAttachedToWindow()) {
            return;
        }
        View ws = findWorkspace(hotseat);
        if (ws == null) {
            return;
        }
        int iconBottomInWindow = measureIconBottom(ws);
        if (iconBottomInWindow <= 0) {
            return;
        }
        // 扣掉当前 translationY，得到「未平移」的图标底边窗口坐标
        float curTx = ws.getTranslationY();
        int baseIconBottom = Math.round(iconBottomInWindow - curTx);

        int[] hloc = new int[2];
        hotseat.getLocationInWindow(hloc);
        int hotseatTop = hloc[1];

        int maxDown = Math.round(120 * density());
        int minAct = Math.round(24 * density());
        int desired = hotseatTop - baseIconBottom - sIconGapPx;
        if (desired < minAct) {
            desired = 0;
        }
        if (desired > maxDown) {
            desired = maxDown;
        }
        if (Math.abs(desired - curTx) >= 2) {
            ws.setTranslationY(desired);
            L("fallback: hotseatTop=" + hotseatTop + " iconBottom=" + baseIconBottom
                    + " gap=" + (hotseatTop - baseIconBottom) + " -> ws.translationY=" + desired);
        }
    }

    private static View findWorkspace(View hotseat) {
        View root = hotseat.getRootView();
        View found = findByNameContains(root, "Workspace", 0);
        if (found != null) {
            return found;
        }
        // 退化：Dock 的父容器里第一个子 View 通常就是 Workspace
        if (hotseat.getParent() instanceof ViewGroup) {
            ViewGroup p = (ViewGroup) hotseat.getParent();
            if (p.getChildCount() > 0) {
                View first = p.getChildAt(0);
                if (first != hotseat) {
                    return first;
                }
            }
        }
        return null;
    }

    private static View findByNameContains(View v, String key, int depth) {
        if (v == null || depth > 8) {
            return null;
        }
        String name = v.getClass().getName();
        if (name.contains(key) && v.getWidth() > 0 && v.getHeight() > 0) {
            return v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = findByNameContains(g.getChildAt(i), key, depth + 1);
                if (r != null) {
                    return r;
                }
            }
        }
        return null;
    }

    /**
     * 在 Workspace 子树里找所有「一行以内高度的叶子/图标」，返回其最大底边的窗口坐标。
     */
    private static int measureIconBottom(View ws) {
        int wsH = ws.getHeight();
        if (wsH <= 0) {
            return -1;
        }
        return scanIcons(ws, wsH, 0, -1);
    }

    private static int scanIcons(View v, int wsH, int depth, int maxBottom) {
        if (v == null || depth > 10 || v.getVisibility() != View.VISIBLE) {
            return maxBottom;
        }
        int h = v.getHeight();
        if (h > 0 && h <= (int) (wsH * 0.25f)) {
            String cls = v.getClass().getName();
            boolean leafLike = !(v instanceof ViewGroup)
                    || cls.contains("ShortcutIcon")
                    || cls.contains("Icon");
            if (leafLike) {
                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                int bottom = loc[1] + h;
                if (bottom > maxBottom) {
                    maxBottom = bottom;
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                maxBottom = scanIcons(g.getChildAt(i), wsH, depth + 1, maxBottom);
            }
        }
        return maxBottom;
    }

    // ---- 诊断输出（默认关闭） ----------------------------------------------

    private static void startDump(final View anchor) {
        final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
        handler.postDelayed(new Runnable() {
            private int count = 0;

            @Override
            public void run() {
                if (count++ > 6) {
                    return;
                }
                try {
                    View root = anchor.getRootView();
                    L("ROOT " + root.getClass().getName() + " " + root.getWidth() + "x" + root.getHeight());
                    dumpTree(root, 0);
                } catch (Throwable t) {
                    L("dump failed: " + t);
                }
                handler.postDelayed(this, 1500);
            }
        }, 1500);
    }

    private static void dumpTree(View v, int depth) {
        if (depth > 12 || v == null) {
            return;
        }
        if (v.getVisibility() == View.GONE) {
            return;
        }
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < depth; i++) {
            sb.append(' ');
        }
        sb.append(v.getClass().getSimpleName())
                .append(' ').append(v.getWidth()).append('x').append(v.getHeight())
                .append(" @").append(loc[0]).append(',').append(loc[1]);
        L(sb.toString());
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                dumpTree(g.getChildAt(i), depth + 1);
            }
        }
    }

    private static void L(String msg) {
        try {
            XposedBridge.log(TAG + ": " + msg);
        } catch (Throwable ignored) {
        }
        try {
            Log.i(TAG, msg);
        } catch (Throwable ignored) {
        }
    }
}
