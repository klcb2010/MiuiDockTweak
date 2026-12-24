package com.miui.XiaomiTweak;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * APP 备注（显示别名）存储，落在 launcher 自己的 SharedPreferences 里：
 * 文件名 docktweak_aliases，key = packageName，value = 备注。
 */
final class AliasStore {

    private static final String SP = "docktweak_aliases";

    private AliasStore() {
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(SP, Context.MODE_PRIVATE);
    }

    static String get(Context c, String pkg) {
        if (c == null || pkg == null) {
            return null;
        }
        try {
            return sp(c).getString(pkg, null);
        } catch (Throwable t) {
            return null;
        }
    }

    static void set(Context c, String pkg, String alias) {
        if (c == null || pkg == null) {
            return;
        }
        try {
            if (alias == null || alias.trim().isEmpty()) {
                sp(c).edit().remove(pkg).apply();
            } else {
                sp(c).edit().putString(pkg, alias.trim()).apply();
            }
        } catch (Throwable ignored) {
        }
    }
}
