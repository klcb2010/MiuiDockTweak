package com.miui.docktweak;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.EditText;
import android.widget.FrameLayout;

import de.robv.android.xposed.XposedHelpers;

/**
 * 长按图标 → 菜单「备注名称」→ 输入对话框。
 * 保存后即时改写该图标标题（ShortcutInfo.getBuddyIcon().setTitle(...)）。
 */
final class AliasUi {

    static Object sLastItemInfo;

    private AliasUi() {
    }

    static void onClick(View v) {
        try {
            try {
                de.robv.android.xposed.XposedBridge.log("MiuiDockTweak Drag: alias menu clicked");
            } catch (Throwable ignored) {
            }
            final Context ctx = v.getContext();
            final Object info = findItemInfo(v);
            if (info == null) {
                return;
            }
            final String pkg = (String) XposedHelpers.callMethod(info, "getPackageName");
            if (pkg == null || pkg.isEmpty()) {
                return;
            }
            final String cur = AliasStore.get(ctx, pkg);
            String defTitle = "";
            try {
                Object t = XposedHelpers.callMethod(info, "getTitle", ctx);
                if (t != null) {
                    defTitle = t.toString();
                }
            } catch (Throwable ignored) {
            }

            final EditText et = new EditText(ctx);
            et.setSingleLine(true);
            et.setInputType(InputType.TYPE_CLASS_TEXT);
            // 对话框是浅色底，而 launcher 主题的 EditText 文字色偏白，显式设成深色保证可读
            et.setTextColor(0xFF202020);
            et.setHintTextColor(0xFF909090);
            et.setHint(defTitle);
            if (cur != null && !cur.isEmpty()) {
                et.setText(cur);
                et.setSelection(et.getText().length());
            } else if (!defTitle.isEmpty()) {
                // 预填充 App 自身名称，光标放末尾，方便直接删除后缀
                et.setText(defTitle);
                et.setSelection(defTitle.length());
            }
            int pad = (int) (ctx.getResources().getDisplayMetrics().density * 20);
            FrameLayout box = new FrameLayout(ctx);
            box.setPadding(pad, pad / 2, pad, 0);
            box.addView(et, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            AlertDialog dlg = new AlertDialog.Builder(ctx)
                    .setTitle("应用备注")
                    .setView(box)
                    .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int which) {
                            String alias = et.getText().toString().trim();
                            AliasStore.set(ctx, pkg, alias);
                            apply(ctx, info, alias);
                        }
                    })
                    .setNeutralButton("恢复默认", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int which) {
                            AliasStore.set(ctx, pkg, "");
                            apply(ctx, info, "");
                        }
                    })
                    .setNegativeButton("取消", null)
                    .create();
            dlg.show();
        } catch (Throwable ignored) {
        }
    }

    private static void apply(Context ctx, Object info, String alias) {
        try {
            Object icon = XposedHelpers.callMethod(info, "getBuddyIcon");
            if (icon == null) {
                return;
            }
            String text = alias;
            if (text == null || text.isEmpty()) {
                Object t = XposedHelpers.callMethod(info, "getTitle", ctx);
                text = t == null ? "" : t.toString();
            }
            XposedHelpers.callMethod(icon, "setTitle", text);
        } catch (Throwable ignored) {
        }
    }

    private static Object findItemInfo(View v) {
        try {
            View cur = v;
            while (cur != null) {
                if ("com.miui.home.launcher.shortcuts.ShortcutMenu".equals(cur.getClass().getName())) {
                    Object info = XposedHelpers.getObjectField(cur, "mBindedItemInfo");
                    if (info != null) {
                        return info;
                    }
                }
                ViewParent p = cur.getParent();
                cur = (p instanceof View) ? (View) p : null;
            }
        } catch (Throwable ignored) {
        }
        return sLastItemInfo;
    }
}
