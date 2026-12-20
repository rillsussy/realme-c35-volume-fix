package com.realmefix.volumefix;

import android.content.Context;
import android.content.SharedPreferences;

public final class Prefs {
    private static final String PREF_NAME = "realme_volume_fix_prefs";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_BOOST_DB = "boost_db";
    private static final String KEY_ADAPTIVE = "adaptive_mode";
    private static final String KEY_START_ON_BOOT = "start_on_boot";

    public static final int DEFAULT_BOOST_DB = 14;
    public static final int MAX_BOOST_DB = 20;

    private Prefs() {
    }

    private static SharedPreferences get(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isEnabled(Context context) {
        return get(context).getBoolean(KEY_ENABLED, false);
    }

    public static void setEnabled(Context context, boolean enabled) {
        get(context).edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    public static int getBoostDb(Context context) {
        int val = get(context).getInt(KEY_BOOST_DB, DEFAULT_BOOST_DB);
        if (val < 0) return 0;
        if (val > MAX_BOOST_DB) return MAX_BOOST_DB;
        return val;
    }

    public static void setBoostDb(Context context, int db) {
        int clamped = Math.max(0, Math.min(MAX_BOOST_DB, db));
        get(context).edit().putInt(KEY_BOOST_DB, clamped).apply();
    }

    public static boolean isAdaptiveMode(Context context) {
        return get(context).getBoolean(KEY_ADAPTIVE, false);
    }

    public static void setAdaptiveMode(Context context, boolean adaptive) {
        get(context).edit().putBoolean(KEY_ADAPTIVE, adaptive).apply();
    }

    public static boolean isStartOnBoot(Context context) {
        return get(context).getBoolean(KEY_START_ON_BOOT, true);
    }

    public static void setStartOnBoot(Context context, boolean startOnBoot) {
        get(context).edit().putBoolean(KEY_START_ON_BOOT, startOnBoot).apply();
    }
}
