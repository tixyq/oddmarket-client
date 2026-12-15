package com.oddmarket;

import android.content.Context;
import android.content.res.Configuration;

import java.util.Locale;

final class Api17 {

    private Api17() {
    }

    static void setLocale(Configuration config, Locale locale) {
        config.setLocale(locale);
    }

    static Context configurationContext(Context base, Configuration config) {
        return base.createConfigurationContext(config);
    }
}
