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

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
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
        hookHotSeats(lpparam.classLoader);
    }

    private static float density() {
        return Resources.getSystem().getDisplayMetrics().density;
    }

    private static void loadPrefs() {
        try {
            XSharedPreferences sp = new XSharedPreferences(MODULE_PKG, PREFS_NAME);
            sp.reload();
            sHideIndicator = sp.getBoolean("hide_indicator", true);
            int gapDp = sp.getInt("dock_gap_dp", 0);
            int extraDp = sp.getInt("extra_down_dp", 0);
            int iconGapDp = sp.getInt("icon_gap_dp", 8);
            sRowCount = sp.getInt("row_count", 7);
            sDump = sp.getBoolean("dump_log", false);
            float d = density();
            sGapPx = Math.max(0, Math.round(gapDp * d));
            sExtraDownPx = Math.max(0, Math.round(extraDp * d));
            sIconGapPx = Math.max(0, Math.round(iconGapDp * d));
        } catch (Throwable t) {
            L("loadPrefs failed: " + t);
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
            L("hooked HotSeats.onAttachedToWindow");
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
