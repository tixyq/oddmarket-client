package com.oddmarket;

import android.app.Activity;
import android.graphics.Rect;
import android.view.View;
import android.view.accessibility.AccessibilityNodeProvider;

import java.util.List;

final class GhostTitle16 extends GhostTitle {

    GhostTitle16(Activity activity) {
        super(activity);
    }

    @Override
    public AccessibilityNodeProvider getAccessibilityNodeProvider() {
        if (a11yProvider == null) a11yProvider = new A11yProvider();
        return a11yProvider;
    }

    private A11yProvider a11yProvider;

    private final class A11yProvider extends android.view.accessibility.AccessibilityNodeProvider {
        private final int[] loc = new int[2];
        private final Rect r = new Rect();
        private final Rect sr = new Rect();

        @Override
        public android.view.accessibility.AccessibilityNodeInfo createAccessibilityNodeInfo(int vid) {
            android.view.accessibility.AccessibilityNodeInfo info;
            getLocationOnScreen(loc);
            if (vid == View.NO_ID) {
                info = android.view.accessibility.AccessibilityNodeInfo.obtain(GhostTitle16.this);
                info.setPackageName(activity.getPackageName());
                info.setClassName(GhostTitle.class.getName());
                info.setEnabled(true);
                info.setVisibleToUser(true);
                if (getParent() instanceof View) info.setParent((View) getParent());
                r.set(getLeft(), getTop(), getRight(), getBottom());
                info.setBoundsInParent(r);
                sr.set(loc[0], loc[1], loc[0] + getWidth(), loc[1] + getHeight());
                info.setBoundsInScreen(sr);
                info.setContentDescription(title);
                List<Btn> buttons = visibleButtons();
                for (int i = 0; i < buttons.size(); i++) {
                    info.addChild(GhostTitle16.this, virtualIdFor(buttons.get(i)));
                }
                if (logoShown && logoAction != null) info.addChild(GhostTitle16.this, VID_LOGO);
                return info;
            }
            if (vid == VID_LOGO) {
                if (!(logoShown && logoAction != null)) return null;
                logoHit.round(r);
                r.top = 0;
                r.bottom = barPx;
            } else {
                Btn b = btnForVirtualId(vid);
                if (b == null || !visibleButtons().contains(b)) return null;
                if (b == searchBtn && searchAction == null) return null;
                r.set(b.bounds);
                r.bottom = barPx;
            }
            info = android.view.accessibility.AccessibilityNodeInfo.obtain(GhostTitle16.this, vid);
            info.setParent(GhostTitle16.this);
            info.setPackageName(activity.getPackageName());
            info.setClassName("android.widget.Button");
            info.setContentDescription(labelForVirtualId(vid));
            info.setClickable(true);
            info.setEnabled(true);
            info.setVisibleToUser(true);
            info.addAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK);
            info.setBoundsInParent(r);
            sr.set(r);
            sr.offset(loc[0], loc[1]);
            info.setBoundsInScreen(sr);
            return info;
        }

        @Override
        public boolean performAction(int vid, int action, android.os.Bundle args) {
            if (vid == View.NO_ID) return performAccessibilityAction(action, args);
            if (action != android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) return false;
            if (vid == VID_LOGO) {
                if (logoAction == null) return false;
                logoAction.run();
                return true;
            }
            Btn b = btnForVirtualId(vid);
            if (b == null) return false;
            fire(b);
            return true;
        }
    }
}
