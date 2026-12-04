package com.islandlab;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.provider.Settings;

/**
 * 开关读取。
 * 顺序：广播推送值（切换即时生效）→ ContentProvider → Settings.Global。
 *
 * 注意：模块运行在 com.android.systemui 进程里，必须用 SystemUI 自己的 Context，
 * 用 ActivityThread.getSystemContext() 会得到包名 "android" 的 Context，
 * 调 SettingsProvider 会抛 "Given caller package android is not running in process ..."。
 */
public final class Config {

    public static final String ACTION = "com.islandlab.CFG";
    public static final String EXTRA_HIDE = "hide";
    public static final String KEY_HIDE_EARS = "islandlab_hide_ears";

    /** 默认开启：装它就是为了去掉那两条线。 */
    public static final boolean DEFAULT_HIDE_EARS = true;

    private static final long CACHE_MS = 300L;
    private static final long OVERRIDE_TTL_MS = 60000L;

    private static long sLastRead = 0L;
    private static boolean sCached = DEFAULT_HIDE_EARS;
    private static int sOverride = -1;
    private static long sOverrideAt = 0L;

    private Config() { }

    /** 广播通道：App 里拨开关时立刻推送，避免读不到设置项。 */
    public static void onBroadcast(Intent i) {
        try {
            sOverride = i.getIntExtra(EXTRA_HIDE, -1);
            sOverrideAt = SystemClock.uptimeMillis();
            sLastRead = 0L;
        } catch (Throwable ignored) {
        }
    }

    public static boolean hideEars(Context ctx) {
        long now = SystemClock.uptimeMillis();
        if (now - sLastRead < CACHE_MS) {
            return sCached;
        }
        sLastRead = now;
        sCached = read(ctx, now);
        return sCached;
    }

    private static boolean read(Context ctx, long now) {
        if (sOverride >= 0 && now - sOverrideAt < OVERRIDE_TTL_MS) {
            return sOverride == 1;
        }
        if (ctx == null) {
            return DEFAULT_HIDE_EARS;
        }
        Boolean p = CfgProvider.queryRemote(ctx);
        if (p != null) {
            return p.booleanValue();
        }
        try {
            return Settings.Global.getInt(ctx.getContentResolver(), KEY_HIDE_EARS,
                    DEFAULT_HIDE_EARS ? 1 : 0) != 0;
        } catch (Throwable ignored) {
        }
        return DEFAULT_HIDE_EARS;
    }

    public static boolean readForUi(Context ctx) {
        return CfgProvider.read(ctx, DEFAULT_HIDE_EARS);
    }

    public static boolean writeForUi(Context ctx, boolean value) {
        CfgProvider.write(ctx, value);
        try {
            Settings.Global.putInt(ctx.getContentResolver(), KEY_HIDE_EARS, value ? 1 : 0);
        } catch (Throwable ignored) {
        }
        try {
            ctx.sendBroadcast(new Intent(ACTION)
                    .setPackage("com.android.systemui")
                    .putExtra(EXTRA_HIDE, value ? 1 : 0));
        } catch (Throwable ignored) {
        }
        return true;
    }
}