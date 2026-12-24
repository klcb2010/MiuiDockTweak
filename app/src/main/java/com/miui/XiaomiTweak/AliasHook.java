package com.miui.XiaomiTweak;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 桌面（com.miui.home）内的 APP 名称备注：
 *  1) 图标标题绑定后，若有备注则用备注覆盖标题
 *  2) SystemShortcutMenu.bindMenu 时把「备注名称」菜单项插到长按菜单最前面
 */
final class AliasHook {

    private static final String CLS_SHORTCUT_INFO = "com.miui.home.launcher.ShortcutInfo";
    private static final String CLS_ITEM_INFO = "com.miui.home.model.api.ItemInfo";
    private static final String CLS_SYSTEM_MENU =
            "com.miui.home.launcher.shortcuts.SystemShortcutMenu";

    private AliasHook() {
    }

    static void install(ClassLoader cl) {
        hookTitle(cl);
        hookMenu(cl);
        dlog("installed");
    }

    private static void dlog(String s) {
        XposedBridge.log("MiuiDockTweak Alias: " + s);
    }

    /** 图标标题绑定：ShortcutInfo.lambda$getFillShortcutIconConsumer$0(icon, launcher, drawable) */
    private static void hookTitle(ClassLoader cl) {
        try {
            Class<?> infoCls = XposedHelpers.findClass(CLS_SHORTCUT_INFO, cl);
            XposedBridge.hookAllMethods(infoCls, "lambda$getFillShortcutIconConsumer$0",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Object info = param.thisObject;
                                Object icon = param.args != null && param.args.length > 0 ? param.args[0] : null;
                                if (info == null || icon == null) {
                                    return;
                                }
                                String pkg = (String) XposedHelpers.callMethod(info, "getPackageName");
                                if (pkg == null || pkg.isEmpty()) {
                                    return;
                                }
                                Context ctx = null;
                                if (param.args.length > 1 && param.args[1] instanceof Context) {
                                    ctx = (Context) param.args[1];
                                }
                                if (ctx == null) {
                                    ctx = XposedHelpers.getObjectField(icon, "mContext") instanceof Context
                                            ? (Context) XposedHelpers.getObjectField(icon, "mContext") : null;
                                }
                                String alias = AliasStore.get(ctx, pkg);
                                if (alias != null && !alias.isEmpty()) {
                                    XposedHelpers.callMethod(icon, "setTitle", alias);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            dlog("hookTitle ok");
        } catch (Throwable t) {
            dlog("hookTitle failed: " + t);
        }
    }

    /** 长按菜单注入：SystemShortcutMenu.bindMenu(List, ItemInfo, boolean) 的 after 里占一个空闲的 pre-inflate 菜单项位 */
    private static void hookMenu(ClassLoader cl) {
        try {
            final Class<?> infoCls = XposedHelpers.findClass(CLS_ITEM_INFO, cl);
            Class<?> menuCls = XposedHelpers.findClass(CLS_SYSTEM_MENU, cl);
            XposedHelpers.findAndHookMethod(menuCls, "bindMenu", List.class, infoCls, boolean.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Object info = param.args[1];
                                List list = (List) param.args[0];
                                dlog("bindMenu after: info=" + (info == null ? "null" : info.getClass().getSimpleName())
                                        + " isShortcut=" + (info != null && isShortcutInfo(info))
                                        + " list=" + (list == null ? "null" : list.size()));
                                if (info == null || !isShortcutInfo(info) || list == null || list.isEmpty()) {
                                    return;
                                }
                                AliasUi.sLastItemInfo = info;
                                Object menu = param.thisObject;
                                int vc = XposedHelpers.getIntField(menu, "mVisibleItemCount");
                                List pre = (List) XposedHelpers.getObjectField(menu, "mPreInflateViews");
                                dlog("layout: visibleCount=" + vc + " preSize=" + (pre == null ? -1 : pre.size()));
                                if (pre == null || vc <= 0 || vc >= pre.size()) {
                                    return;
                                }
                                if (list.size() < 2) {
                                    // 单条系统项走的是水平横条布局（mHorizontalPreInflateView），先不碰
                                    dlog("single-item menu, skip");
                                    return;
                                }
                                Object itemView = pre.get(vc);
                                Context ctx = ((View) menu).getContext();
                                Object title = XposedHelpers.getObjectField(itemView, "mTitle");
                                if (title instanceof TextView) {
                                    ((TextView) title).setText("备注名称");
                                }
                                Object icon = XposedHelpers.getObjectField(itemView, "mIcon");
                                if (icon instanceof ImageView) {
                                    try {
                                        int iconColor = title instanceof TextView
                                                ? ((TextView) title).getCurrentTextColor()
                                                : 0xFF000000;
                                        Drawable d = AliasIcon.create(ctx, iconColor);
                                        if (d != null) {
                                            ((ImageView) icon).setImageDrawable(d);
                                            dlog("icon: custom ok color=" + Integer.toHexString(iconColor));
                                        } else {
                                            ((ImageView) icon).setImageDrawable(
                                                    ctx.getDrawable(android.R.drawable.ic_menu_edit));
                                            dlog("icon: custom null, fallback");
                                        }
                                    } catch (Throwable t) {
                                        dlog("icon err: " + t);
                                    }
                                }
                                ((View) itemView).setOnClickListener(new View.OnClickListener() {
                                    @Override
                                    public void onClick(View v) {
                                        AliasUi.onClick(v);
                                    }
                                });
                                XposedHelpers.setBooleanField(itemView, "mHasData", true);
                                XposedHelpers.setIntField(menu, "mVisibleItemCount", vc + 1);
                                dlog("alias view injected at slot " + vc);
                            } catch (Throwable t) {
                                dlog("bindMenu after err: " + t);
                            }
                        }
                    });
            dlog("hookMenu ok");
        } catch (Throwable t) {
            dlog("hookMenu failed: " + t);
        }
    }

    private static boolean isShortcutInfo(Object info) {
        for (Class<?> c = info.getClass(); c != null; c = c.getSuperclass()) {
            if (CLS_SHORTCUT_INFO.equals(c.getName())) {
                return true;
            }
        }
        return false;
    }
}
