package com.oddmarket;

import android.content.SharedPreferences;

import java.io.File;
import java.util.concurrent.ThreadPoolExecutor;

final class Api9 {

    private Api9() {
    }

    static void allowCoreThreadTimeOut(ThreadPoolExecutor pool) {
        pool.allowCoreThreadTimeOut(true);
    }

    static void apply(SharedPreferences.Editor editor) {
        editor.apply();
    }

    static void setWorldReadable(File file) {
        file.setReadable(true, false);
    }

    static void setWorldExecutable(File file) {
        file.setExecutable(true, false);
    }
}
