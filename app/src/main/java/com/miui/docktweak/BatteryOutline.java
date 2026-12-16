package com.miui.docktweak;

import android.content.ContentResolver;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 状态栏电池图标：描边胶囊（白色细边框 + 内嵌数字，仿 iOS 锁屏样式）。
 *
 * 开关来自 Settings.Global 的 "docktweak_batt_outline"（模块 UI 用 root 的
 * `settings put global` 写入），hook 侧每 1 秒刷新一次，无需重启系统界面。
 *
 * 开启后始终使用自定义胶囊；充电时在胶囊内同时显示电量数字和闪电标识。
 */
final class BatteryOutline {

    private static final String SETTING_KEY = "docktweak_batt_outline";

    private static final String CLS_ICON =
            "com.android.systemui.statusbar.views.MiuiBatteryMeterIconView";
    private static final String CLS_HOLLOW =
            "com.android.systemui.statusbar.views.MiuiHollowBatteryMeterIconView";

    private static final Paint OUTLINE = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint TEXT = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private static final Paint BOLT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path BOLT_PATH = new Path();

    private static long sCheckedAt;
    private static boolean sEnabled;
    private static final Map<View, Integer> sChargeIconDesiredVisibility =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    private static final ThreadLocal<Boolean> sInternalVisibilityChange =
            new ThreadLocal<Boolean>();
    private static boolean sVisibilityHookInstalled;

    private BatteryOutline() {
    }

    /** 调试日志开关：默认 false（const/4 0x0）；改成 true 会往 LSPosed 日志打点。 */
    public static boolean logActive() {
        return false;
    }

    static void install(ClassLoader cl) {
        hookExternalChargingIconVisibility();
        hook(cl, CLS_ICON);
        hook(cl, CLS_HOLLOW);
    }

    /**
     * MIUI draws the charging bolt in a separate ImageView (resource name:
     * battery_charge_image) next to the battery icon. Suppress only that view
     * while the custom capsule is enabled; leave every other status icon alone.
     */
    private static void hookExternalChargingIconVisibility() {
        if (sVisibilityHookInstalled) {
            return;
        }
        try {
            XposedHelpers.findAndHookMethod(View.class, "setVisibility", int.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (Boolean.TRUE.equals(sInternalVisibilityChange.get())) {
                                return;
                            }
                            View view = (View) param.thisObject;
                            if (!isExternalChargingIcon(view)) {
                                return;
                            }
                            if (isEnabled(view.getContext())) {
                                int requested = (Integer) param.args[0];
                                sChargeIconDesiredVisibility.put(view, requested);
                                param.args[0] = View.GONE;
                            } else {
                                sChargeIconDesiredVisibility.remove(view);
                            }
                        }
                    });
            sVisibilityHookInstalled = true;
            XposedBridge.log("MiuiDockTweak: hooked external battery charge icon visibility");
        } catch (Throwable t) {
            XposedBridge.log("MiuiDockTweak: external battery charge icon hook failed: " + t);
        }
    }

    private static boolean isExternalChargingIcon(View view) {
        if (view == null || view.getId() == View.NO_ID) {
            return false;
        }
        try {
            return "battery_charge_image".equals(
                    view.getResources().getResourceEntryName(view.getId()));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void applyExternalChargingIconVisibility(View batteryView, boolean enabled) {
        ViewGroup parent = batteryView.getParent() instanceof ViewGroup
                ? (ViewGroup) batteryView.getParent() : null;
        // battery_charge_image is a sibling of battery_image inside battery_icon_container.
        for (int depth = 0; parent != null && depth < 3; depth++) {
            findAndApplyChargeIcon(parent, enabled);
            if (!(parent.getParent() instanceof ViewGroup)) {
                break;
            }
            parent = (ViewGroup) parent.getParent();
        }
    }

    private static void findAndApplyChargeIcon(ViewGroup group, boolean enabled) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (isExternalChargingIcon(child)) {
                if (enabled) {
                    if (!sChargeIconDesiredVisibility.containsKey(child)) {
                        sChargeIconDesiredVisibility.put(child, child.getVisibility());
                    }
                    setVisibilityInternally(child, View.GONE);
                } else {
                    Integer desired = sChargeIconDesiredVisibility.remove(child);
                    if (desired != null) {
                        setVisibilityInternally(child, desired);
                    }
                }
            } else if (child instanceof ViewGroup) {
                findAndApplyChargeIcon((ViewGroup) child, enabled);
            }
        }
    }

    private static void setVisibilityInternally(View view, int visibility) {
        try {
            sInternalVisibilityChange.set(Boolean.TRUE);
            view.setVisibility(visibility);
        } finally {
            sInternalVisibilityChange.remove();
        }
    }

    private static void hook(ClassLoader cl, String clsName) {
        try {
            Class<?> cls = XposedHelpers.findClass(clsName, cl);
            XposedBridge.hookAllMethods(cls, "onDraw", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        View v = (View) param.thisObject;
                        Canvas c = (Canvas) param.args[0];
                        if (draw(v, c)) {
                            param.setResult(null);
                        }
                    } catch (Throwable t) {
                        if (logActive()) {
                            XposedBridge.log("MiuiDockTweak: battery onDraw failed: " + t);
                        }
                    }
                }
            });
            if (logActive()) {
                XposedBridge.log("MiuiDockTweak: battery hook installed on " + clsName);
            }
        } catch (Throwable t) {
            if (logActive()) {
                XposedBridge.log("MiuiDockTweak: battery hook failed: " + clsName + " " + t);
            }
        }
    }

    private static boolean isEnabled(Context ctx) {
        long now = SystemClock.uptimeMillis();
        if (sCheckedAt != 0L && now - sCheckedAt < 1000L) {
            return sEnabled;
        }
        sCheckedAt = now;
        try {
            ContentResolver cr = ctx.getContentResolver();
            sEnabled = Settings.Global.getInt(cr, SETTING_KEY, 0) != 0;
        } catch (Throwable t) {
            sEnabled = false;
        }
        return sEnabled;
    }

    /** @return true = 已自绘并跳过原 onDraw；false = 走系统原绘制 */
    private static boolean draw(View v, Canvas canvas) {
        if (v == null || canvas == null) {
            return false;
        }
        boolean enabled = isEnabled(v.getContext());
        applyExternalChargingIconVisibility(v, enabled);
        if (!enabled) {
            return false;
        }
        Object levelObj = field(v, "mLevel", "level");
        if (!(levelObj instanceof Integer)) {
            return false;
        }
        int level = (Integer) levelObj;
        if (level < 0) {
            return false;
        }
        if (level > 100) {
            level = 100;
        }

        // 所有状态统一使用自定义胶囊；充电标识绘制在胶囊内部。
        boolean charging = bool(field(v, "mCharging", "charging"))
                || bool(field(v, "mQuickCharging", "quickCharging"));

        boolean low = bool(field(v, "mLow", "low"));
        int color = resolveColor(v, low);
        diag(v, level, low, color);
        if ((color >>> 24) == 0) {
            color = 0xFFFFFFFF;
        }

        int w = v.getWidth();
        int h = v.getHeight();
        if (w <= 0 || h <= 0) {
            return false;
        }

        // 长条胶囊：宽高比 2.18，整体高度不超过视图高度的 60%（比状态栏其它图标小一号）
        final float aspect = 2.18f;
        float boxW = w * 0.80f;
        float boxH = boxW / aspect;
        float maxH = h * 0.60f;
        if (boxH > maxH) {
            boxH = maxH;
            boxW = boxH * aspect;
        }
        float stroke = boxH * 0.10f;
        float radius = boxH * 0.48f;
        // 右侧仍贴近原来的位置，左侧多留空，和 WiFi 图标拉开距离
        float cx = w * 0.93f - boxW * 0.5f;
        float cy = h * 0.5f;
        float left = cx - boxW * 0.5f + stroke * 0.5f;
        float right = cx + boxW * 0.5f - stroke * 0.5f;
        float top = cy - boxH * 0.5f + stroke * 0.5f;
        float bottom = cy + boxH * 0.5f - stroke * 0.5f;

        OUTLINE.setStyle(Paint.Style.STROKE);
        OUTLINE.setStrokeWidth(stroke);
        OUTLINE.setColor(color);
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, OUTLINE);

        String text = String.valueOf(level);
        TEXT.setColor(color);
        TEXT.setTypeface(Typeface.DEFAULT_BOLD);
        TEXT.setTextAlign(Paint.Align.CENTER);

        float innerW = boxW - stroke * 2f;
        float ts = boxH * 0.96f;
        TEXT.setTextSize(ts);
        float textCx = charging ? cx - boxW * 0.13f : cx;
        float maxTextW = innerW * (charging ? 0.60f : 0.78f);
        for (int i = 0; i < 8; i++) {
            if (TEXT.measureText(text) <= maxTextW) {
                break;
            }
            ts *= 0.92f;
            TEXT.setTextSize(ts);
        }
        Paint.FontMetrics fm = TEXT.getFontMetrics();
        float ty = cy - (fm.ascent + fm.descent) * 0.5f;
        canvas.drawText(text, textCx, ty, TEXT);

        if (charging) {
            // 闪电与数字并排放在胶囊内部，不再依赖系统原图标。
            float boltCx = cx + boxW * 0.29f;
            float halfW = boxH * 0.16f;
            float halfH = boxH * 0.34f;
            BOLT_PATH.reset();
            BOLT_PATH.moveTo(boltCx + halfW * 0.18f, cy - halfH);
            BOLT_PATH.lineTo(boltCx - halfW, cy + halfH * 0.02f);
            BOLT_PATH.lineTo(boltCx - halfW * 0.08f, cy + halfH * 0.02f);
            BOLT_PATH.lineTo(boltCx - halfW * 0.20f, cy + halfH);
            BOLT_PATH.lineTo(boltCx + halfW, cy - halfH * 0.12f);
            BOLT_PATH.lineTo(boltCx + halfW * 0.12f, cy - halfH * 0.12f);
            BOLT_PATH.close();
            BOLT.setStyle(Paint.Style.FILL);
            BOLT.setColor(color);
            canvas.drawPath(BOLT_PATH, BOLT);
        }
        return true;
    }

    private static int sDiagCount = 0;

    /** 前几次绘制把关键字段写进 SystemUI 的 files/docktweak_batt.log，便于排障。 */
    private static void diag(View v, int level, boolean low, int color) {
        if (sDiagCount >= 6) {
            return;
        }
        sDiagCount++;
        try {
            Context ctx = v.getContext();
            if (ctx == null) {
                return;
            }
            File f = new File(ctx.getFilesDir(), "docktweak_batt.log");
            Object areas = field(v, "mTintAreas", "tintAreas");
            int areaN = areas instanceof Collection ? ((Collection<?>) areas).size() : -1;
            String msg = "cls=" + v.getClass().getSimpleName()
                    + " lv=" + level + " low=" + low
                    + " color=" + Integer.toHexString(color)
                    + " di=" + field(v, "mDarkIntensity", "darkIntensity")
                    + " areas=" + areaN
                    + " mDark=" + field(v, "mDark", "dark")
                    + " tintColor=" + field(v, "mTintColor", "tintColor")
                    + " light=" + field(v, "mLightColor")
                    + " dark=" + field(v, "mDarkColor")
                    + " w=" + v.getWidth() + " h=" + v.getHeight()
                    + " dir=" + ctx.getFilesDir() + "\n";
            FileOutputStream fos = new FileOutputStream(f, true);
            fos.write(msg.getBytes("UTF-8"));
            fos.close();
        } catch (Throwable ignored) {
        }
    }

    private static int resolveColor(View v, boolean low) {
        // 低电量：系统低电量色（红）
        if (low) {
            Object lc = field(v, "mBatteryLowColor", "batteryLowColor");
            if (lc instanceof Integer && (Integer) lc != 0) {
                return (Integer) lc;
            }
        }
        // 深/浅色判定：与系统自己决定「白图标 / 黑图标」完全同一套 ——
        // DarkIconDispatcherExt.getDarkIntensity(areas, v, mDarkIntensity) > 0 即深色背景（白 icon）
        float dark = 1f;
        Object areas = field(v, "mTintAreas", "tintAreas");
        Object diObj = field(v, "mDarkIntensity", "darkIntensity");
        float di = diObj instanceof Float ? (Float) diObj : 1f;
        if (areas instanceof Collection) {
            try {
                Class<?> ext = XposedHelpers.findClass(
                        "com.android.systemui.statusbar.DarkIconDispatcherExt",
                        v.getClass().getClassLoader());
                Object r = XposedHelpers.callStaticMethod(ext, "getDarkIntensity",
                        areas, v, Float.valueOf(di));
                if (r instanceof Float) {
                    dark = (Float) r;
                } else {
                    dark = ((Collection<?>) areas).isEmpty() ? di : 0f;
                }
            } catch (Throwable t) {
                dark = ((Collection<?>) areas).isEmpty() ? di : 0f;
            }
        }
        // 实测：getDarkIntensity>0 出现在浅色背景（应画黑图标），<=0 为深色背景（应画白图标）
        return dark > 0f ? 0xFF000000 : 0xFFFFFFFF;
    }

    private static Object field(Object o, String... names) {
        Class<?> c = o.getClass();
        for (String n : names) {
            try {
                Field f = c.getDeclaredField(n);
                f.setAccessible(true);
                return f.get(o);
            } catch (Throwable ignored) {
                // try next
            }
        }
        return null;
    }

    private static boolean bool(Object o) {
        return o instanceof Boolean && (Boolean) o;
    }
}
