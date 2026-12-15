package com.miui.docktweak;

import android.content.Context;
import android.view.View;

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
        try {
            Class.forName("com.miui.docktweak.AliasMenuItem", false, cl);
            dlog("installed, AliasMenuItem loadable");
        } catch (Throwable t) {
            dlog("installed, AliasMenuItem NOT loadable: " + t);
        }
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

    /** 长按菜单注入：SystemShortcutMenu.bindMenu(List, ItemInfo, boolean) */
    private static void hookMenu(ClassLoader cl) {
        try {
            final Class<?> infoCls = XposedHelpers.findClass(CLS_ITEM_INFO, cl);
            Class<?> menuCls = XposedHelpers.findClass(CLS_SYSTEM_MENU, cl);
            XposedHelpers.findAndHookMethod(menuCls, "bindMenu", List.class, infoCls, boolean.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                Object info = param.args[1];
                                List list = (List) param.args[0];
                                dlog("bindMenu: info=" + (info == null ? "null" : info.getClass().getSimpleName())
                                        + " isShortcut=" + (info != null && isShortcutInfo(info))
                                        + " list=" + (list == null ? "null" : (list.size() + "/" + list.getClass().getSimpleName())));
                                if (info == null || !isShortcutInfo(info)) {
                                    return;
                                }
                                AliasUi.sLastItemInfo = info;
                                if (list == null) {
                                    return;
                                }
                                for (Object o : list) {
                                    if (o instanceof AliasMenuItem) {
                                        return;
                                    }
                                }
                                View menuView = (View) param.thisObject;
                                Context ctx = menuView.getContext();
                                AliasMenuItem item = new AliasMenuItem(ctx);
                                try {
                                    Object user = XposedHelpers.callMethod(info, "getUser");
                                    if (user != null) {
                                        XposedHelpers.callMethod(item, "setUserHandle", user);
                                    }
                                    Object cn = XposedHelpers.callMethod(info, "getComponentName");
                                    if (cn != null) {
                                        XposedHelpers.callMethod(item, "setComponentName", cn);
                                    }
                                } catch (Throwable ignored) {
                                }
                                try {
                                    list.add(0, item);
                                    dlog("bindMenu: added ok size=" + list.size());
                                } catch (Throwable t) {
                                    dlog("bindMenu: add failed " + t);
                                    try {
                                        List copy = new ArrayList(list);
                                        copy.add(0, item);
                                        param.args[0] = copy;
                                        dlog("bindMenu: copied size=" + copy.size());
                                    } catch (Throwable t2) {
                                        dlog("bindMenu: copy failed " + t2);
                                    }
                                }
                            } catch (Throwable t) {
                                dlog("bindMenu err: " + t);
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
