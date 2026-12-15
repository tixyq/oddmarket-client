package com.oddmarket;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.StrictMode;

final class StrictModeSetup {

    private StrictModeSetup() {
    }

    static void enableIfDebuggable(Context c) {
        if (android.os.Build.VERSION.SDK_INT < 9) return;
        if ((c.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) == 0) return;
        StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder()
                .detectDiskReads().detectDiskWrites().detectNetwork().penaltyLog().build());
        StrictMode.VmPolicy.Builder vm = new StrictMode.VmPolicy.Builder().detectLeakedSqlLiteObjects();
        if (android.os.Build.VERSION.SDK_INT >= 11) {
            Api11.detectLeakedClosableObjects(vm);
        }
        StrictMode.setVmPolicy(vm.penaltyLog().build());
    }
}
