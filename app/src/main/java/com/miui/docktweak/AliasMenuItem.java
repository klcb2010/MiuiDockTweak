package com.miui.docktweak;

import android.content.Context;
import android.view.View;

import com.miui.home.launcher.shortcuts.SystemShortcutMenuItem;

/**
 * 长按菜单里的「备注名称」菜单项。
 * 父类 SystemShortcutMenuItem 来自 compile-only stub（libs/miui_home_stub.jar），
 * 运行时解析到系统桌面 APK 里的真实类。
 */
public class AliasMenuItem extends SystemShortcutMenuItem {

    public AliasMenuItem(Context ctx) {
        super();
        setShortTitle("备注名称");
        setLongTitle("备注名称");
        if (ctx != null) {
            try {
                setIconDrawable(ctx.getDrawable(android.R.drawable.ic_menu_edit));
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public View.OnClickListener getOnClickListener() {
        return new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AliasUi.onClick(v);
            }
        };
    }
}
