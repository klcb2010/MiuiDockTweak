package com.miui.docktweak;

import android.view.View;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 临时诊断：记录长按 Dock 图标（快捷菜单）到拖拽/落点全过程，用于排查
 * 「长按 Dock 图标后图标跑到桌面 / 拖不回 Dock」的问题。
 */
final class DragDiag {

    private static final String CLS_DRAG = "com.miui.home.launcher.DragController";
    private static final String CLS_DRAG_OBJ = "com.miui.home.dragdrop.IDragObject";
    private static final String CLS_DROP_TARGET = "com.miui.home.dragdrop.DropTarget";
    private static final String CLS_DRAG_SRC = "com.miui.home.dragdrop.DragSource";
    private static final String CLS_ITEM_INFO = "com.miui.home.model.api.ItemInfo";
    private static final String CLS_HOT_CONTENT =
            "com.miui.home.launcher.hotseats.HotSeatsScreenViewContent";

    private DragDiag() {
    }

    private static void log(String s) {
        try {
            XposedBridge.log("MiuiDockTweak Drag: " + s);
        } catch (Throwable ignored) {
        }
    }

    static void install(ClassLoader cl) {
        try {
            hookDragController(cl);
        } catch (Throwable t) {
            log("hookDragController failed: " + t);
        }
        try {
            hookHotContent(cl);
        } catch (Throwable t) {
            log("hookHotContent failed: " + t);
        }
    }

    private static String itemOf(Object dragObj) {
        try {
            if (dragObj == null) {
                return "nullDrag";
            }
            Object info = XposedHelpers.callMethod(dragObj, "getDragInfo");
            if (info == null) {
                return "null";
            }
            String pkg = "";
            try {
                Object p = XposedHelpers.getObjectField(info, "packageName");
                pkg = p == null ? "" : p.toString();
            } catch (Throwable ignored) {
            }
            long container = -999;
            int cellX = -1;
            int cellY = -1;
            try {
                container = XposedHelpers.getLongField(info, "container");
                cellX = XposedHelpers.getIntField(info, "cellX");
                cellY = XposedHelpers.getIntField(info, "cellY");
            } catch (Throwable ignored) {
            }
            return info.getClass().getSimpleName() + "(" + pkg + ",c=" + container
                    + ",x=" + cellX + ",y=" + cellY + ")";
        } catch (Throwable t) {
            return "err:" + t;
        }
    }

    private static void hookDragController(ClassLoader cl) {
        final Class<?> dragCls = XposedHelpers.findClass(CLS_DRAG, cl);
        final Class<?> dragSrcCls = XposedHelpers.findClass(CLS_DRAG_SRC, cl);

        XposedHelpers.findAndHookMethod(dragCls, "startDrag",
                View.class, boolean.class, dragSrcCls, int.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            View v = (View) param.args[0];
                            Object tag = v == null ? null : v.getTag();
                            String pkg = "";
                            try {
                                Object p = XposedHelpers.getObjectField(tag, "packageName");
                                pkg = p == null ? "" : p.toString();
                            } catch (Throwable ignored) {
                            }
                            log("startDrag(view=" + (v == null ? "null" : v.getClass().getSimpleName())
                                    + ",tag=" + (tag == null ? "null" : tag.getClass().getSimpleName())
                                    + ":" + pkg
                                    + ",b=" + param.args[1]
                                    + ",src=" + (param.args[2] == null ? "null"
                                    : param.args[2].getClass().getSimpleName())
                                    + ",act=" + param.args[3] + ") -> " + param.getResult());
                        } catch (Throwable t) {
                            log("startDrag err " + t);
                        }
                    }
                });

        XposedHelpers.findAndHookMethod(dragCls, "drop", float.class, float.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        try {
                            Object dragObj = XposedHelpers.getObjectField(param.thisObject, "mDragObject");
                            log("drop(" + param.args[0] + "," + param.args[1] + ") item="
                                    + itemOf(dragObj)
                                    + " menuState=" + callLauncherMenuState(param.thisObject));
                        } catch (Throwable t) {
                            log("drop err " + t);
                        }
                    }
                });

        XposedHelpers.findAndHookMethod(dragCls, "findDropTarget",
                int.class, int.class, int[].class,
                new XC_MethodHook() {
                    private int n = 0;

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            Object r = param.getResult();
                            int[] c = (int[]) param.args[2];
                            int x = (int) param.args[0];
                            int y = (int) param.args[1];
                            log("findDropTarget(" + x + "," + y + ") -> "
                                    + (r == null ? "null" : r.getClass().getSimpleName())
                                    + " coords=" + (c == null ? "null" : (c[0] + "," + c[1])));
                            if (y > 1900 && n < 25) {
                                n++;
                                log("targets@(" + x + "," + y + "): " + dumpTargets(param.thisObject, x, y));
                            }
                        } catch (Throwable t) {
                            log("findDropTarget err " + t);
                        }
                    }
                });

        XposedHelpers.findAndHookMethod(dragCls, "cancelDrag", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    Object dragObj = XposedHelpers.getObjectField(param.thisObject, "mDragObject");
                    log("cancelDrag item=" + itemOf(dragObj));
                } catch (Throwable t) {
                    log("cancelDrag err " + t);
                }
            }
        });
    }

    private static String invokePub(Object obj, String name, Object... args) {
        try {
            Class<?>[] pts = new Class<?>[args.length];
            for (int i = 0; i < args.length; i++) {
                pts[i] = args[i] instanceof View ? View.class : args[i].getClass();
            }
            java.lang.reflect.Method m = obj.getClass().getMethod(name, pts);
            Object r = m.invoke(obj, args);
            return String.valueOf(r);
        } catch (Throwable e) {
            return "ERR:" + e;
        }
    }

    private static String dumpTargets(Object dragController, int x, int y) {
        StringBuilder sb = new StringBuilder();
        try {
            // 环境信息：launcher / isFolderShow / folder cling / 当前拖拽对象
            try {
                ClassLoader cl = dragController.getClass().getClassLoader();
                Class<?> appCls = XposedHelpers.findClass("com.miui.home.launcher.Application", cl);
                Object launcher = XposedHelpers.callStaticMethod(appCls, "getLauncher");
                String folderShow = launcher == null ? "null" : invokePub(launcher, "isFolderShow");
                String folderOpened = launcher == null ? "null" : invokePub(launcher, "isFolderOpened");
                String clingInfo = "?";
                try {
                    Object cling = XposedHelpers.getObjectField(launcher, "mFolderCling");
                    if (cling == null) {
                        clingInfo = "null";
                    } else {
                        Object v = invokePub(cling, "getView");
                        clingInfo = "view=" + v;
                    }
                } catch (Throwable e) {
                    clingInfo = "err=" + e;
                }
                Object dObj = XposedHelpers.callMethod(dragController, "getCurrentDragObject");
                Object dView = dObj == null ? null : XposedHelpers.callMethod(dObj, "getDragView");
                sb.append("[env folderShow=").append(folderShow)
                        .append(",folderOpened=").append(folderOpened)
                        .append(",cling=").append(clingInfo)
                        .append(",dragView=").append(dView == null ? "null" : dView.getClass().getSimpleName())
                        .append("] ");
            } catch (Throwable e) {
                sb.append("[envErr=").append(e).append("] ");
            }
            Object dObj2 = null;
            try {
                dObj2 = XposedHelpers.callMethod(dragController, "getCurrentDragObject");
            } catch (Throwable ignored) {
            }
            Object dView2 = null;
            try {
                dView2 = dObj2 == null ? null : XposedHelpers.callMethod(dObj2, "getDragView");
            } catch (Throwable ignored) {
            }

            List list = (List) XposedHelpers.getObjectField(dragController, "mDropTargets");
            Object owner = XposedHelpers.getObjectField(dragController, "mDragViewOwner");
            sb.append("size=").append(list == null ? -1 : list.size()).append(' ');
            if (list == null) {
                return sb.toString();
            }
            // 按 findDropTarget 的遍历顺序（倒序）输出
            for (int i = list.size() - 1; i >= 0; i--) {
                Object t = list.get(i);
                String en;
                try {
                    en = invokePub(t, "isDropEnabled");
                } catch (Throwable e) {
                    en = "ERR2:" + e;
                }
                View hv = null;
                try {
                    hv = (View) XposedHelpers.callMethod(t, "getHitView");
                } catch (Throwable ignored) {
                }
                String info = i + ":" + t.getClass().getSimpleName() + "[en=" + en;
                if (hv != null) {
                    String same = "?";
                    if (dView2 != null) {
                        same = invokePub(dView2, "isSameType", hv);
                    }
                    Object tag = hv.getTag();
                    info += ",same=" + same
                            + ",tag=" + (tag == null ? "null" : tag.getClass().getSimpleName())
                            + ",shown=" + hv.isShown();
                    int[] loc = new int[2];
                    try {
                        Class<?> vu = XposedHelpers.findClass(
                                "com.miui.home.common.utils.ViewUtils", hv.getClass().getClassLoader());
                        Object sc = XposedHelpers.callStaticMethod(vu, "getLocationInParent",
                                hv, owner, loc, false);
                        info += ",loc=" + loc[0] + "," + loc[1] + ",sc=" + sc;
                    } catch (Throwable e) {
                        hv.getLocationInWindow(loc);
                        info += ",locWin=" + loc[0] + "," + loc[1] + ",locErr=" + e.getClass().getSimpleName();
                    }
                    android.graphics.Rect rc = new android.graphics.Rect();
                    hv.getHitRect(rc);
                    info += ",hit=" + rc.toShortString() + ",wh=" + hv.getWidth() + "x" + hv.getHeight();
                    info += ",in=" + (loc[0] <= x && x <= loc[0] + hv.getWidth()
                            && loc[1] <= y && y <= loc[1] + hv.getHeight());
                }
                info += "]";
                sb.append(info).append(' ');
            }
        } catch (Throwable e) {
            sb.append("dumpErr=").append(e);
        }
        return sb.toString();
    }

    private static String callLauncherMenuState(Object dragController) {
        try {
            Object launcher = XposedHelpers.getObjectField(dragController, "mLauncher");
            Object b = XposedHelpers.callMethod(launcher, "isInShortcutMenuState");
            return String.valueOf(b);
        } catch (Throwable t) {
            return "?";
        }
    }

    private static void hookHotContent(ClassLoader cl) {
        final Class<?> cls = XposedHelpers.findClass(CLS_HOT_CONTENT, cl);
        final Class<?> dragObjCls = XposedHelpers.findClass(CLS_DRAG_OBJ, cl);
        final Class<?> dropCls = XposedHelpers.findClass(CLS_DROP_TARGET, cl);
        final Class<?> infoCls = XposedHelpers.findClass(CLS_ITEM_INFO, cl);

        XposedHelpers.findAndHookMethod(cls, "onLongClick", View.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            View v = (View) param.args[0];
                            Object tag = v == null ? null : v.getTag();
                            log("hotContent.onLongClick tag=" + (tag == null ? "null"
                                    : tag.getClass().getSimpleName()) + " -> " + param.getResult());
                        } catch (Throwable t) {
                            log("onLongClick err " + t);
                        }
                    }
                });

        XposedHelpers.findAndHookMethod(cls, "onDrop", dragObjCls, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    Object d = param.args[0];
                    log("hotContent.onDrop item=" + itemOf(d) + " -> " + param.getResult());
                } catch (Throwable t) {
                    log("onDrop err " + t);
                }
            }
        });

        XposedHelpers.findAndHookMethod(cls, "onDropBack", dragObjCls, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    log("hotContent.onDropBack item=" + itemOf(param.args[0]));
                } catch (Throwable t) {
                    log("onDropBack err " + t);
                }
            }
        });

        XposedHelpers.findAndHookMethod(cls, "onDragEnter", dragObjCls, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    log("hotContent.onDragEnter item=" + itemOf(param.args[0]));
                } catch (Throwable t) {
                    log("onDragEnter err " + t);
                }
            }
        });

        XposedHelpers.findAndHookMethod(cls, "onDragCompleted",
                dropCls, dragObjCls, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        try {
                            log("hotContent.onDragCompleted target="
                                    + (param.args[0] == null ? "null"
                                    : param.args[0].getClass().getSimpleName())
                                    + " item=" + itemOf(param.args[1]));
                        } catch (Throwable t) {
                            log("onDragCompleted err " + t);
                        }
                    }
                });

        XposedHelpers.findAndHookMethod(cls, "acceptDrop", dragObjCls, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    log("hotContent.acceptDrop item=" + itemOf(param.args[0]) + " -> " + param.getResult());
                } catch (Throwable t) {
                    log("acceptDrop err " + t);
                }
            }
        });

        XposedHelpers.findAndHookMethod(cls, "isDropAllowed", infoCls, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    Object info = param.args[0];
                    log("hotContent.isDropAllowed item=" + (info == null ? "null"
                            : info.getClass().getSimpleName()) + " -> " + param.getResult());
                } catch (Throwable t) {
                    log("isDropAllowed err " + t);
                }
            }
        });

        XposedHelpers.findAndHookMethod(cls, "removeShortcuts", List.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    List l = (List) param.args[0];
                    log("hotContent.removeShortcuts size=" + (l == null ? -1 : l.size()));
                } catch (Throwable t) {
                    log("removeShortcuts err " + t);
                }
            }
        });
    }
}
