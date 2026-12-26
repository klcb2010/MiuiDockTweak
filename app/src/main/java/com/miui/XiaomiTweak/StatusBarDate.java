package com.miui.XiaomiTweak;

import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.Calendar;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 状态栏时钟左侧附加显示：星期 / 日期（可选）。
 *
 * 开关来自 Settings.Global 的 "docktweak_sb_week" / "docktweak_sb_date"
 * （模块 UI 用 root 的 `settings put global` 写入），通过 ContentObserver 即时刷新。
 * 只作用于状态栏的 MiuiClock（id 0x7f0b029d），不影响控制中心等其他时钟。
 */
final class StatusBarDate {

    private static final String KEY_WEEK = "docktweak_sb_week";
    private static final String KEY_DATE = "docktweak_sb_date";
    private static final String KEY_SECONDS = "docktweak_sb_seconds";
    private static final String CLS_CLOCK = "com.android.systemui.statusbar.views.MiuiClock";
    /** res/layout/status_bar.xml 里 MiuiClock 的 id（@7F0B029D） */
    private static final int ID_STATUS_BAR_CLOCK = 0x7f0b029d;
    private static final String[] WEEKS = {"周日", "周一", "周二", "周三", "周四", "周五", "周六"};

    private static WeakReference<TextView> sClock;
    private static Context sAppContext;
    private static boolean sObserverRegistered;
    private static long sCheckedAt;
    private static boolean sWeek;
    private static boolean sDate;
    private static boolean sSeconds;
    private static boolean sTickerPosted;
    private static final Handler sTicker = new Handler(Looper.getMainLooper());
    private static final Runnable TICK = new Runnable() {
        @Override
        public void run() {
            if (!sSeconds) {
                sTickerPosted = false;
                return;
            }
            refreshClock();
            if (!sSeconds || sClock == null || sClock.get() == null) {
                sTickerPosted = false;
                return;
            }
            long delay = 1000 - (System.currentTimeMillis() % 1000) + 15;
            if (delay < 200) {
                delay += 1000;
            }
            sTicker.postDelayed(this, delay);
        }
    };

    private StatusBarDate() {
    }

    static void install(ClassLoader cl) {
        try {
            Class<?> cls = XposedHelpers.findClass(CLS_CLOCK, cl);
            XposedBridge.hookAllMethods(cls, "updateTime", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof TextView)) {
                            return;
                        }
                        TextView tv = (TextView) param.thisObject;
                        if (tv.getId() != ID_STATUS_BAR_CLOCK) {
                            return;
                        }
                        sClock = new WeakReference<>(tv);
                        ensureObserver(tv.getContext());
                        readSettings();
                        updateTicker();
                        String prefix = prefix();
                        String suffix = secondsSuffix();
                        if (prefix.isEmpty() && suffix.isEmpty()) {
                            return;
                        }
                        CharSequence base = tv.getText();
                        if (base == null) {
                            return;
                        }
                        tv.setText(prefix + base.toString() + suffix);
                    } catch (Throwable t) {
                        XposedBridge.log("MiuiDockTweak: sbdate failed: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("MiuiDockTweak: hook MiuiClock failed: " + t);
        }
    }

    private static void ensureObserver(Context ctx) {
        if (sObserverRegistered || ctx == null) {
            return;
        }
        try {
            final Context app = ctx.getApplicationContext() != null
                    ? ctx.getApplicationContext() : ctx;
            sAppContext = app;
            ContentResolver cr = app.getContentResolver();
            ContentObserver obs = new ContentObserver(new Handler(Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange, Uri uri) {
                    sCheckedAt = 0;
                    refreshClock();
                }
            };
            cr.registerContentObserver(Settings.Global.getUriFor(KEY_WEEK), false, obs);
            cr.registerContentObserver(Settings.Global.getUriFor(KEY_DATE), false, obs);
            cr.registerContentObserver(Settings.Global.getUriFor(KEY_SECONDS), false, obs);
            sObserverRegistered = true;
        } catch (Throwable t) {
            XposedBridge.log("MiuiDockTweak: sbdate observer failed: " + t);
        }
    }

    private static void refreshClock() {
        TextView tv = sClock == null ? null : sClock.get();
        if (tv == null) {
            return;
        }
        try {
            XposedHelpers.callMethod(tv, "updateTime");
        } catch (Throwable ignored) {
        }
    }

    private static void readSettings() {
        long now = SystemClock.uptimeMillis();
        if (now - sCheckedAt < 1000) {
            return;
        }
        sCheckedAt = now;
        try {
            if (sAppContext == null) {
                return;
            }
            sWeek = Settings.Global.getInt(sAppContext.getContentResolver(), KEY_WEEK, 0) != 0;
            sDate = Settings.Global.getInt(sAppContext.getContentResolver(), KEY_DATE, 0) != 0;
            sSeconds = Settings.Global.getInt(sAppContext.getContentResolver(), KEY_SECONDS, 0) != 0;
        } catch (Throwable ignored) {
        }
    }

    private static void updateTicker() {
        try {
            if (sSeconds && sClock != null && sClock.get() != null) {
                if (!sTickerPosted) {
                    sTickerPosted = true;
                    long delay = 1000 - (System.currentTimeMillis() % 1000) + 15;
                    if (delay < 200) {
                        delay += 1000;
                    }
                    sTicker.postDelayed(TICK, delay);
                }
            } else {
                sTicker.removeCallbacks(TICK);
                sTickerPosted = false;
            }
        } catch (Throwable ignored) {
        }
    }

    private static String secondsSuffix() {
        if (!sSeconds) {
            return "";
        }
        Calendar c = Calendar.getInstance();
        int sec = c.get(Calendar.SECOND);
        return ":" + (sec < 10 ? "0" : "") + sec;
    }

    private static String prefix() {
        if (!sWeek && !sDate) {
            return "";
        }
        Calendar c = Calendar.getInstance();
        StringBuilder sb = new StringBuilder();
        if (sWeek) {
            sb.append(WEEKS[c.get(Calendar.DAY_OF_WEEK) - 1]);
        }
        if (sDate) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(c.get(Calendar.MONTH) + 1).append('月')
                    .append(c.get(Calendar.DAY_OF_MONTH)).append('日');
        }
        sb.append(' ');
        return sb.toString();
    }
}
