package com.ufop;

import android.content.Context;
import android.provider.Settings;

/**
 * 运行状态心跳：SystemUI 里的钩子每收到一次 App 发来的广播，就往 Settings.Global
 * 写一个时间戳（ufop_hb_time）和模块版本（ufop_hb_ver）。
 * App 侧只要「发一次广播 → 等 0.8 秒 → 读这两个键」就知道钩子到底活没活。
 * 只在这里写，不参与状态栏每秒刷新，功耗可以忽略。
 */
public final class Status {

    public static final String KEY_TIME = "ufop_hb_time";
    public static final String KEY_VER = "ufop_hb_ver";
    public static final String VERSION = "1.22.0";

    private Status() { }

    public static void ping(Context ctx) {
        if (ctx == null) {
            return;
        }
        try {
            Settings.Global.putLong(ctx.getContentResolver(), KEY_TIME, System.currentTimeMillis());
            Settings.Global.putString(ctx.getContentResolver(), KEY_VER, VERSION);
        } catch (Throwable ignored) {
        }
    }

    public static long time(Context c) {
        try {
            return Settings.Global.getLong(c.getContentResolver(), KEY_TIME, 0L);
        } catch (Throwable t) {
            return 0L;
        }
    }

    public static String version(Context c) {
        try {
            String v = Settings.Global.getString(c.getContentResolver(), KEY_VER);
            return v == null ? "" : v;
        } catch (Throwable t) {
            return "";
        }
    }
}