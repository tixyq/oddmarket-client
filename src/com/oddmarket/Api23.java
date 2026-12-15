package com.oddmarket;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.view.Window;
import android.view.WindowManager;

final class Api23 {

    private Api23() {
    }

    static boolean isGranted(Context context, String permission) {
        return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    static void request(Activity activity, String permission, int requestCode) {
        activity.requestPermissions(new String[]{permission}, requestCode);
    }

    static void applySystemBarIcons(Window w, int navigationMode) {
        final int lightStatusBar = 0x00002000;
        final int lightNavigationBar = 0x00000010;
        WindowManager.LayoutParams lp = w.getAttributes();
        int flags = lp.systemUiVisibility;
        flags &= ~lightStatusBar;
        if (navigationMode == 1) flags &= ~lightNavigationBar;
        else if (navigationMode == 2) flags |= lightNavigationBar;
        lp.systemUiVisibility = flags;
        w.setAttributes(lp);
    }
}
