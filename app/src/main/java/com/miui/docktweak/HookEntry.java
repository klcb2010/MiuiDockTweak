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
 * 目标效果：
 *  1) 不显示页面指示器（Workspace 底部的分页指示条）
 *  2) Dock 栏贴近屏幕底部
 *  3) 桌面图标行数可调（默认 7 行），把 Dock 上方空出的高度吃满
 *
 * 只改写 GridSizeCalRules / PhoneDeviceRules 的尺寸计算入口与 LauncherIndicator 的可见性，
 * 不替换任何视图层级、不修改资源。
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
    private static boolean sDump = false;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!LAUNCHER_PKG.equals(lpparam.packageName)) {
            return;
        }
        loadPrefs();
        L("attach: hideIndicator=" + sHideIndicator + ", gapPx=" + sGapPx
                + ", extraDownPx=" + sExtraDownPx + ", rowCount=" + sRowCount + ", dump=" + sDump);

        hookGridSize(lpparam.classLoader);
        hookRowCount(lpparam.classLoader);
        hookIndicatorView(lpparam.classLoader);
        hookHotSeats(lpparam.classLoader);
    }

    private static void loadPrefs() {
        try {
            XSharedPreferences sp = new XSharedPreferences(MODULE_PKG, PREFS_NAME);
            sp.reload();
            sHideIndicator = sp.getBoolean("hide_indicator", true);
            int gapDp = sp.getInt("dock_gap_dp", 0);
            int extraDp = sp.getInt("extra_down_dp", 0);
            sRowCount = sp.getInt("row_count", 7);
            sDump = sp.getBoolean("dump_log", false);
            float density = Resources.getSystem().getDisplayMetrics().density;
            sGapPx = Math.max(0, Math.round(gapDp * density));
            sExtraDownPx = Math.max(0, Math.round(extraDp * density));
        } catch (Throwable t) {
            L("loadPrefs failed: " + t);
        }
    }

    private static void hookGridSize(ClassLoader cl) {
        if (sHideIndicator) {
            // 指示器不再占位，Workspace 的网格区域可以往下扩
            hookIntGetter(cl, "getIndicatorHeight", 0);
            hookIntGetter(cl, "getWorkspaceIndicatorMarginBottom", 0);
        }
        // Dock 距屏幕底部的间距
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
            L("hooked " + CLS_GRID_RULES + "." + method + " => " + value);
        } catch (Throwable t) {
            L("hook " + method + " failed: " + t);
        }
    }

    /**
     * 行数：固定行数布局（calGridSizeByFixedRows）与自动布局（calCellCountY*）两条路都接管。
     */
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
            L("hooked " + CLS_INDICATOR + ".onAttachedToWindow");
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

    private static void hookHotSeats(ClassLoader cl) {
        try {
            XposedHelpers.findAndHookMethod(CLS_HOTSEATS, cl, "onAttachedToWindow",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            final View hs = (View) param.thisObject;
                            if (hs == null) {
                                return;
                            }
                            hs.post(new Runnable() {
                                @Override
                                public void run() {
                                    if (sExtraDownPx > 0) {
                                        hs.setTranslationY(sExtraDownPx);
                                        L("hotseat translated by " + sExtraDownPx + "px");
                                    }
                                    if (sDump) {
                                        startDump(hs);
                                    }
                                }
                            });
                        }
                    });
            L("hooked " + CLS_HOTSEATS + ".onAttachedToWindow");
        } catch (Throwable t) {
            L("hook HotSeats failed: " + t);
        }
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
