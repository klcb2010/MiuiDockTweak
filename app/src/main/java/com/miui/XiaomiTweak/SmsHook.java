package com.miui.XiaomiTweak;

import android.content.Context;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * com.android.mms(短信 17.0.2.35): 屏蔽短信推广
 *  - 智能短信卡片动作按钮 ("一站式查快递"、"查看应用" 等)
 *  - 会话底部快捷服务/应用推荐栏 (MenuAdapter/BottomMenu)
 * 开关: Settings.Global docktweak_sms_clean (默认 1)
 */
public class SmsHook {
    private static final String TAG = "MiuiDockTweak";
    private static final String KEY_ENABLE = "docktweak_sms_clean";
    private static final String KEY_DUMP = "docktweak_dump_log";

    private static volatile boolean sEnabled = true;
    private static long sReadAt = 0;
    private static volatile boolean sDump = false;

    private static void refresh(Context ctx) {
        long now = SystemClock.uptimeMillis();
        if (now - sReadAt < 1500) {
            return;
        }
        sReadAt = now;
        try {
            if (ctx == null) {
                Object appObj = XposedHelpers.callStaticMethod(
                        XposedHelpers.findClass("android.app.ActivityThread", null), "currentApplication");
                ctx = appObj instanceof Context ? (Context) appObj : null;
            }
            if (ctx == null) {
                return;
            }
            Context app = ctx.getApplicationContext();
            if (app != null) {
                ctx = app;
            }
            sEnabled = Settings.Global.getInt(ctx.getContentResolver(), KEY_ENABLE, 1) != 0;
            sDump = Settings.Global.getInt(ctx.getContentResolver(), KEY_DUMP, 0) != 0;
        } catch (Throwable ignored) {
        }
    }

    private static boolean enabled(Context ctx) {
        refresh(ctx);
        return sEnabled;
    }

    private static void log(String s) {
        if (!sDump) {
            return;
        }
        try {
            XposedBridge.log(TAG + ": mms " + s);
        } catch (Throwable ignored) {
        }
    }

    public static void install(ClassLoader cl) {
        try {
            XposedHelpers.findAndHookMethod("com.miui.smsextra.internal.sdk.MessageItemExtra",
                    cl, "shouldHideButton", new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (enabled(null)) {
                                param.setResult(Boolean.TRUE);
                            }
                        }
                    });
            log("hook MessageItemExtra.shouldHideButton ok");
        } catch (Throwable t) {
            log("hook shouldHideButton fail: " + t);
        }

        try {
            XposedHelpers.findAndHookMethod("com.miui.smsextra.internal.sdk.MenuAdapter",
                    cl, "filterMenuData", Context.class, List.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (enabled(param.args[0] instanceof Context ? (Context) param.args[0] : null)) {
                                param.setResult(new ArrayList<Object>());
                            }
                        }
                    });
            log("hook MenuAdapter.filterMenuData ok");
        } catch (Throwable t) {
            log("hook filterMenuData fail: " + t);
        }

        try {
            XposedHelpers.findAndHookMethod("com.miui.smsextra.internal.sdk.MenuAdapter",
                    cl, "hasMenu", new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (enabled(null)) {
                                param.setResult(Boolean.FALSE);
                            }
                        }
                    });
            log("hook MenuAdapter.hasMenu ok");
        } catch (Throwable t) {
            log("hook hasMenu fail: " + t);
        }

        try {
            XposedHelpers.findAndHookMethod("com.miui.smsextra.ui.BottomMenu",
                    cl, "bindView", ViewGroup.class, boolean.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                View v = (View) param.args[0];
                                if (v != null && enabled(v.getContext())) {
                                    v.setVisibility(View.GONE);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            log("hook BottomMenu.bindView ok");
        } catch (Throwable t) {
            log("hook bindView fail: " + t);
        }
    }
}
