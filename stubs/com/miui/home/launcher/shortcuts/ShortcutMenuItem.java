package com.miui.home.launcher.shortcuts;

import android.graphics.drawable.Drawable;
import android.view.View;

/** compile-only stub of com.miui.home (never packaged into the module APK) */
public abstract class ShortcutMenuItem {
    public CharSequence mShortTitle;
    public CharSequence mLongTitle;
    public Drawable mIconDrawable;

    public ShortcutMenuItem() {
    }

    public abstract View.OnClickListener getOnClickListener();

    public void setShortTitle(CharSequence title) {
        mShortTitle = title;
    }

    public void setLongTitle(CharSequence title) {
        mLongTitle = title;
    }

    public void setShortTitleId(int id) {
    }

    public void setIconDrawable(Drawable d) {
        mIconDrawable = d;
    }
}
