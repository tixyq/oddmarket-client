package com.oddmarket;

import android.os.Environment;

final class Api30 {

    private Api30() {
    }

    static boolean isExternalStorageManager() {
        return Environment.isExternalStorageManager();
    }
}
