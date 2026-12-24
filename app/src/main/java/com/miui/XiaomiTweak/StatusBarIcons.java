package com.miui.XiaomiTweak;

import android.content.res.Resources;
import android.graphics.Rect;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.LinearLayout;

import java.util.HashMap;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 状态栏通知图标：有挖孔（摄像头）时不再因为左半边宽度不够而提前显示省略号。
 *
 * 做法：
 *  1) MiuiPhoneStatusBarView.updateCutoutLocation 后，把右侧系统图标容器改为 wrap_content，
 *     挖孔占位 Space 收为 0，让左侧容器吃满到系统图标之前的全部宽度（含挖孔右侧的空闲区）。
 *  2) NotificationIconContainer 的 paddingEnd 预留出挖孔宽度（容量计算时扣掉），
 *     并在 calculateIconXTranslations 之后把落在挖孔范围内的图标整体右移一个挖孔宽度，
 *     实现「跳过摄像头区域继续显示」。
 */
final class StatusBarIcons {

    private static final String CLS_BAR_VIEW =
            "com.android.systemui.statusbar.phone.MiuiPhoneStatusBarView";
    private static final String CLS_ICON_CONTAINER =
            "com.android.systemui.statusbar.phone.NotificationIconContainer";
    private static final int ID_BAR_ROOT = 0x7f0b0b69;
    private static final int ID_BAR_CONTENT = 0x7f0b0b6c;
    private static final int EXTRA_GAP_PX = 14;
    private static final java.util.WeakHashMap<View, int[]> sBasePads = new java.util.WeakHashMap<>();
    private static int sDiagCount = 0;
    private static boolean sIslandLogged = false;
    private static volatile boolean sDump = false;
    private static long sDumpAt = 0;

    private static final java.util.WeakHashMap<View, Integer> sBasePadEnd =
            new java.util.WeakHashMap<>();

    private StatusBarIcons() {
    }

    static void install(ClassLoader cl) {
        try {
            Class<?> barCls = XposedHelpers.findClass(CLS_BAR_VIEW, cl);
            XposedHelpers.findAndHookMethod(barCls, "updateCutoutLocation", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        View bar = (View) param.thisObject;
                        refreshDump(bar.getContext());
                        widenLeftArea(bar);
                    } catch (Throwable t) {
                        log("widen err: " + t);
                    }
                }
            });
            XposedHelpers.findAndHookMethod(barCls, "updatePaddings", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        adjustEdgePadding((View) param.thisObject);
                    } catch (Throwable t) {
                        log("pad err: " + t);
                    }
                }
            });
            XposedHelpers.findAndHookMethod(barCls, "updateSafeInsets", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        shrinkSafeInsets((View) param.thisObject);
                    } catch (Throwable t) {
                        log("inset err: " + t);
                    }
                }
            });
            log("hooked updateCutoutLocation");
        } catch (Throwable t) {
            log("hook bar failed: " + t);
        }
        try {
            Class<?> iconCls = XposedHelpers.findClass(CLS_ICON_CONTAINER, cl);
            XposedHelpers.findAndHookMethod(iconCls, "onMeasure", int.class, int.class,
                    new XC_MethodHook() {
                        private int mSpecW;

                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            mSpecW = 0;
                            try {
                                View v = (View) param.thisObject;
                                if (!isStatusBarContainer(v)) {
                                    return;
                                }
                                refreshDump(v.getContext());
                                XposedHelpers.callMethod(v, "setClipChildren", false);
                                XposedHelpers.callMethod(v, "setClipToPadding", false);
                                int cut = cutoutWidth(v);
                                Integer base = sBasePadEnd.get(v);
                                if (base == null) {
                                    base = v.getPaddingEnd();
                                    sBasePadEnd.put(v, base);
                                }
                                int want = base + (cut > 0 ? cut + EXTRA_GAP_PX : 0);
                                if (v.getPaddingEnd() != want) {
                                    v.setPaddingRelative(v.getPaddingStart(), v.getPaddingTop(),
                                            want, v.getPaddingBottom());
                                }
                                int wSpec = (Integer) param.args[0];
                                mSpecW = android.view.View.MeasureSpec.getSize(wSpec);
                            } catch (Throwable t) {
                                log("measure err: " + t);
                            }
                        }

                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                View v = (View) param.thisObject;
                                // 铺满父容器可用宽度，避免 wrap_content 把右移后的图标裁半
                                if (mSpecW > 0 && isStatusBarContainer(v)) {
                                    int h = v.getMeasuredHeight();
                                    if (v.getMeasuredWidth() != mSpecW) {
                                        XposedHelpers.callMethod(v, "setMeasuredDimension", mSpecW, h);
                                    }
                                }
                            } catch (Throwable t) {
                                log("measure after err: " + t);
                            }
                        }
                    });
            XposedHelpers.findAndHookMethod(iconCls, "calculateIconXTranslations",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                View v = (View) param.thisObject;
                                if (!isStatusBarContainer(v)) {
                                    return;
                                }
                                refreshDump(v.getContext());
                                Object inject = XposedHelpers.getObjectField(v, "mInject");
                                Object mon = inject == null ? null
                                        : XposedHelpers.getObjectField(inject, "_islandMonitor");
                                if (mon != null) {
                                    int iw = XposedHelpers.getIntField(mon, "islandWidth");
                                    boolean showing = XposedHelpers.getBooleanField(mon, "islandShowing");
                                    if (!sIslandLogged) {
                                        sIslandLogged = true;
                                        log("islandWidth=" + iw + " showing=" + showing);
                                    }
                                    if (!showing && iw >= 0) {
                                        // 关闭「越过岛宽度即折叠成省略号」的逻辑，容量只按 rightBound 判断
                                        XposedHelpers.setIntField(mon, "islandWidth", -1);
                                    }
                                }
                            } catch (Throwable t) {
                                log("pre calc err: " + t);
                            }
                        }

                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                applyGap((View) param.thisObject);
                            } catch (Throwable t) {
                                log("gap err: " + t);
                            }
                        }
                    });
            XposedHelpers.findAndHookMethod(iconCls, "onLayout",
                    boolean.class, int.class, int.class, int.class, int.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                View v = (View) param.thisObject;
                                if (isStatusBarContainer(v)) {
                                    diag(v, "layout");
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            log("hooked NotificationIconContainer");
        } catch (Throwable t) {
            log("hook icon container failed: " + t);
        }
    }

    private static void refreshDump(android.content.Context ctx) {
        if (ctx == null) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - sDumpAt < 1500) {
            return;
        }
        sDumpAt = now;
        try {
            sDump = Settings.Global.getInt(ctx.getContentResolver(), "docktweak_dump_log", 0) != 0;
        } catch (Throwable ignored) {
            sDump = false;
        }
    }

    private static void log(String s) {
        if (!sDump) {
            return;
        }
        XposedBridge.log("MiuiDockTweak: sbi " + s);
    }

    /** 只在状态栏（MiuiPhoneStatusBarView 内）生效 */
    private static boolean isStatusBarContainer(View v) {
        for (int i = 0; i < 12 && v != null; i++) {
            if (v.getId() == ID_BAR_ROOT) {
                return true;
            }
            Object p = v.getParent();
            v = p instanceof View ? (View) p : null;
        }
        return false;
    }

    private static int cutoutWidth(View v) {
        try {
            View root = v.getRootView();
            if (root == null) {
                return 0;
            }
            WindowInsets wi = root.getRootWindowInsets();
            if (wi == null) {
                return 0;
            }
            Rect r = pickCutout(wi);
            return r == null ? 0 : r.width();
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static Rect pickCutout(WindowInsets wi) {
        try {
            if (wi.getDisplayCutout() == null) {
                return null;
            }
            List<Rect> rects = wi.getDisplayCutout().getBoundingRects();
            if (rects == null) {
                return null;
            }
            for (Rect r : rects) {
                if (r != null && r.width() > 0 && r.height() > 0) {
                    return r;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void widenLeftArea(View bar) {
        adjustEdgePadding(bar);
        int type = XposedHelpers.getIntField(bar, "mCurrentStatusBarType");
        if (type != 1) {
            return;
        }
        View sys = (View) XposedHelpers.getObjectField(bar, "mSystemIconArea");
        View cut = (View) XposedHelpers.getObjectField(bar, "mCutoutSpace");
        if (sys == null || cut == null) {
            return;
        }
        boolean changed = false;
        ViewGroup.LayoutParams lp = sys.getLayoutParams();
        if (lp instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) lp;
            if (p.width != ViewGroup.LayoutParams.WRAP_CONTENT || p.weight != 0f) {
                p.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                p.weight = 0f;
                sys.setLayoutParams(p);
                changed = true;
            }
        }
        if (cut.getVisibility() != View.GONE) {
            cut.setVisibility(View.GONE);
            changed = true;
        }
        ViewGroup.LayoutParams clp = cut.getLayoutParams();
        if (clp != null && clp.width != 0) {
            clp.width = 0;
            cut.setLayoutParams(clp);
            changed = true;
        }
        if (changed) {
            bar.requestLayout();
            try {
                View left = (View) XposedHelpers.getObjectField(bar, "mStatusBarLeftContainer");
                View drip = (View) XposedHelpers.getObjectField(bar, "mDripStatusBarNotificationIconArea");
                int[] sl = new int[2];
                sys.getLocationInWindow(sl);
                int[] ll = new int[2];
                if (left != null) {
                    left.getLocationInWindow(ll);
                }
                log("widen left area: barW=" + bar.getWidth()
                        + " left=" + (left == null ? -1 : left.getWidth())
                        + "@" + ll[0] + " sys=" + sys.getWidth() + "@" + sl[0]
                        + " drip=" + (drip == null ? -1 : drip.getWidth()));
            } catch (Throwable ignored) {
            }
        }
    }

    private static void shrinkSafeInsets(View bar) {
        View content = bar.findViewById(0x7f0b0b70);
        if (content == null) {
            return;
        }
        int reduce = Math.max(16, Math.round(Resources.getSystem().getDisplayMetrics().density * 16f));
        int pl = Math.max(0, content.getPaddingLeft() - reduce);
        int pr = Math.max(0, content.getPaddingRight() - reduce);
        if (content.getPaddingLeft() != pl || content.getPaddingRight() != pr) {
            content.setPadding(pl, content.getPaddingTop(), pr, content.getPaddingBottom());
        }
    }

    private static void diag(View v, String tag) {
        if (sDiagCount >= 14) {
            return;
        }
        sDiagCount++;
        try {
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            StringBuilder sb = new StringBuilder();
            sb.append(tag).append(" w=").append(v.getWidth())
                    .append(" x=").append(loc[0])
                    .append(" ps=").append(v.getPaddingStart())
                    .append(" pe=").append(v.getPaddingEnd())
                    .append(" aw=").append(XposedHelpers.callMethod(v, "getActualWidth"))
                    .append(" rb=").append(XposedHelpers.callMethod(v, "getRightBound"));
            try {
                Rect h = pickCutout(v.getRootView().getRootWindowInsets());
                sb.append(" hole=").append(h == null ? "null" : (h.left + "," + h.right));
            } catch (Throwable ignored) {
            }
            HashMap states = (HashMap) XposedHelpers.getObjectField(v, "mIconStates");
            int n = v instanceof ViewGroup ? ((ViewGroup) v).getChildCount() : 0;
            sb.append(" n=").append(n);
            for (int i = 0; i < n && i < 10; i++) {
                View c = ((ViewGroup) v).getChildAt(i);
                float tx = c.getTranslationX();
                Object st = states == null ? null : states.get(c);
                if (st != null) {
                    try {
                        tx = XposedHelpers.getFloatField(st, "mXTranslation");
                    } catch (Throwable ignored) {
                    }
                }
                sb.append(" [").append(i).append(" tx=").append(Math.round(tx))
                        .append(" w=").append(c.getWidth())
                        .append(" vis=").append(c.getVisibility()).append("]");
            }
            sb.append(" vos=").append(XposedHelpers.getFloatField(v, "mVisualOverflowStart"))
                    .append(" ov=").append(XposedHelpers.getBooleanField(v, "mIsShowingOverflowDot"));
            log(sb.toString());
        } catch (Throwable t) {
            log("diag err: " + t);
        }
    }

    private static void adjustEdgePadding(View bar) {
        try {
            View c = bar.findViewById(ID_BAR_CONTENT);
            if (c == null) {
                return;
            }
            int[] base = sBasePads.get(c);
            if (base == null) {
                base = new int[]{c.getPaddingStart(), c.getPaddingEnd()};
                sBasePads.put(c, base);
            }
            int reduce = Math.max(16, Math.round(Resources.getSystem().getDisplayMetrics().density * 16f));
            int ps = Math.max(0, base[0] - reduce);
            int pe = Math.max(0, base[1] - reduce);
            if (c.getPaddingStart() != ps || c.getPaddingEnd() != pe) {
                c.setPaddingRelative(ps, c.getPaddingTop(), pe, c.getPaddingBottom());
            }
        } catch (Throwable t) {
            log("adjustEdgePadding err: " + t);
        }
    }

    private static void applyGap(View v) {
        if (!isStatusBarContainer(v)) {
            return;
        }
        View root = v.getRootView();
        if (root == null) {
            return;
        }
        WindowInsets wi = root.getRootWindowInsets();
        if (wi == null) {
            return;
        }
        Rect hole = pickCutout(wi);
        if (hole == null) {
            return;
        }
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        float holeL = hole.left - loc[0];
        float holeR = hole.right - loc[0];
        float cutW = hole.width();
        if (holeR <= 0 || holeL > v.getWidth()) {
            return;
        }
        HashMap states = (HashMap) XposedHelpers.getObjectField(v, "mIconStates");
        if (states == null) {
            return;
        }
        int n = v instanceof ViewGroup ? ((ViewGroup) v).getChildCount() : 0;
        float firstX = -1f;
        int iconW = 0;
        for (int i = 0; i < n; i++) {
            View c = ((ViewGroup) v).getChildAt(i);
            Object st = states.get(c);
            if (st == null) {
                continue;
            }
            float x = XposedHelpers.getFloatField(st, "mXTranslation");
            int cw = c.getWidth() > 0 ? c.getWidth() : c.getMeasuredWidth();
            if (cw > 0 && iconW == 0) {
                iconW = cw;
            }
            if (x + cw > holeL && x < holeR) {
                if (firstX < 0f || x < firstX) {
                    firstX = x;
                }
            }
        }
        if (firstX < 0f) {
            return;
        }
        // 统一位移量，保证所有被挪动的图标相对顺序不变，不会互相重叠
        float shift = Math.max(cutW, holeR - firstX);
        for (int i = 0; i < n; i++) {
            View c = ((ViewGroup) v).getChildAt(i);
            Object st = states.get(c);
            if (st == null) {
                continue;
            }
            float x = XposedHelpers.getFloatField(st, "mXTranslation");
            int cw = c.getWidth() > 0 ? c.getWidth() : c.getMeasuredWidth();
            if (x + cw > holeL) {
                XposedHelpers.callMethod(st, "setXTranslation", x + shift);
            }
        }
        float vos = XposedHelpers.getFloatField(v, "mVisualOverflowStart");
        if (vos > 0f && (iconW <= 0 || vos + iconW > holeL)) {
            XposedHelpers.setFloatField(v, "mVisualOverflowStart", vos + shift);
        }
    }
}
