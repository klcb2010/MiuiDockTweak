package com.miui.docktweak;

import android.content.ContentResolver;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;

import java.lang.reflect.Field;
import java.util.Collection;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 状态栏电池图标：描边胶囊（白色细边框 + 内嵌数字，仿 iOS 锁屏样式）。
 *
 * 开关来自 Settings.Global 的 "docktweak_batt_outline"（模块 UI 用 root 的
 * `settings put global` 写入），hook 侧每 1 秒刷新一次，无需重启系统界面。
 *
 * 只接管「正常状态」（非充电、非省电、非性能模式）的绘制，其余状态交回系统原绘制。
 */
final class BatteryOutline {

    private static final String SETTING_KEY = "docktweak_batt_outline";

    private static final String CLS_ICON =
            "com.android.systemui.statusbar.views.MiuiBatteryMeterIconView";
    private static final String CLS_HOLLOW =
            "com.android.systemui.statusbar.views.MiuiHollowBatteryMeterIconView";

    private static final Paint OUTLINE = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint TEXT = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);

    private static long sCheckedAt;
    private static boolean sEnabled;

    private BatteryOutline() {
    }

    /** 调试日志开关：默认 false（const/4 0x0）；改成 true 会往 LSPosed 日志打点。 */
    public static boolean logActive() {
        return false;
    }

    static void install(ClassLoader cl) {
        hook(cl, CLS_ICON);
        hook(cl, CLS_HOLLOW);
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
        if (!isEnabled(v.getContext())) {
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

        boolean charging = bool(field(v, "mCharging", "charging"))
                || bool(field(v, "mQuickCharging", "quickCharging"));
        boolean powerSave = bool(field(v, "mPowerSave", "powerSave"));
        boolean performance = bool(field(v, "mPerformanceMode", "performanceMode"));
        if (charging || powerSave || performance) {
            // 充电 / 省电 / 性能模式保持系统原样
            return false;
        }

        boolean low = bool(field(v, "mLow", "low"));
        int color = resolveColor(v, low);
        if ((color >>> 24) == 0) {
            color = 0xFFFFFFFF;
        }

        int w = v.getWidth();
        int h = v.getHeight();
        if (w <= 0 || h <= 0) {
            return false;
        }

        float stroke = h * 0.105f;
        float radius = h * 0.34f;
        float boxW = Math.min(w - stroke, h * 2.22f);
        float cx = w * 0.5f;
        float left = cx - boxW * 0.5f + stroke * 0.5f;
        float right = cx + boxW * 0.5f - stroke * 0.5f;
        float top = stroke * 0.5f;
        float bottom = h - stroke * 0.5f;

        OUTLINE.setStyle(Paint.Style.STROKE);
        OUTLINE.setStrokeWidth(stroke);
        OUTLINE.setColor(color);
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, OUTLINE);

        String text = String.valueOf(level);
        TEXT.setColor(color);
        TEXT.setTypeface(Typeface.DEFAULT_BOLD);
        TEXT.setTextAlign(Paint.Align.CENTER);

        float innerW = boxW - stroke * 2f;
        float innerH = h - stroke * 2f;
        float ts = innerH * 1.02f;
        TEXT.setTextSize(ts);
        float maxTextW = innerW * 0.80f;
        for (int i = 0; i < 8; i++) {
            if (TEXT.measureText(text) <= maxTextW) {
                break;
            }
            ts *= 0.92f;
            TEXT.setTextSize(ts);
        }
        Paint.FontMetrics fm = TEXT.getFontMetrics();
        float ty = h * 0.5f - (fm.ascent + fm.descent) * 0.5f;
        canvas.drawText(text, cx, ty, TEXT);
        return true;
    }

    private static int resolveColor(View v, boolean low) {
        // 1) 最可靠：系统已经算好并写进 drawable tint 的颜色（会跟随状态栏深浅色 / 低电量色变化）
        int c = tintOf(field(v, "mProgressClipDrawable"));
        if (c == 0) {
            c = tintOf(field(v, "mTintBgDrawable"));
        }
        if (c != 0) {
            return c;
        }

        // 2) Hollow 类：它自己算好的文字画笔颜色
        Object p = field(v, "hollowTextPaint");
        if (p instanceof Paint) {
            return ((Paint) p).getColor();
        }

        // 3) 直接问 DarkIconDispatcher（系统 tint 的权威来源）
        Object areas = field(v, "mTintAreas", "tintAreas");
        Object tintColor = field(v, "mTintColor", "tintColor");
        if (areas instanceof Collection && tintColor instanceof Integer) {
            try {
                Class<?> did = XposedHelpers.findClass(
                        "com.android.systemui.plugins.DarkIconDispatcher",
                        v.getClass().getClassLoader());
                Object t = XposedHelpers.callStaticMethod(did, "getTint", areas, v, tintColor);
                if (t instanceof Integer && (Integer) t != 0) {
                    return (Integer) t;
                }
            } catch (Throwable ignored) {
                // fallthrough
            }
        }

        // 4) 低电量 / 兜底白色
        if (low) {
            Object lc = field(v, "mBatteryLowColor", "batteryLowColor");
            if (lc instanceof Integer && (Integer) lc != 0) {
                return (Integer) lc;
            }
        }
        return 0xFFFFFFFF;
    }

    private static int tintOf(Object d) {
        if (d instanceof Drawable) {
            try {
                Object csl = XposedHelpers.callMethod(d, "getTintList");
                if (csl instanceof ColorStateList) {
                    int c = ((ColorStateList) csl).getDefaultColor();
                    if ((c >>> 24) != 0) {
                        return c;
                    }
                }
            } catch (Throwable ignored) {
                // ignore
            }
        }
        return 0;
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
