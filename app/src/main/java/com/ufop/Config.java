package com.ufop;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.provider.Settings;

/**
 * 开关读取。
 *
 * 注意：模块运行在 com.android.systemui 进程里，必须用 SystemUI 自己的 Context，
 * 用 ActivityThread.getSystemContext() 会得到包名 "android" 的 Context，
 * 调 SettingsProvider 会抛 "Given caller package android is not running in process ..."。
 *
 * 1.16.0：ColorOS 的 OplusAppStartupManager 会拦掉 systemui 去拉起 com.ufop 的
 * ContentProvider（日志里是 "prevent start com.ufop ... by contentprovider"），
 * 所以配置改走 Settings.Global：App 侧有 WRITE_SECURE_SETTINGS，SystemUI 侧读取不需要权限。
 * ContentProvider 只作为兜底。
 */
public final class Config {

    public static final String ACTION = "com.ufop.CFG";
    public static final String EXTRA_HIDE = "hide";

    public static final String KEY_HIDE_EARS = "ufop_hide_ears";
    public static final String KEY_POWER_ON = "ufop_power_on";
    public static final String KEY_POWER_TEMP = "ufop_power_temp";
    public static final String KEY_POWER_DX = "ufop_power_dx";
    public static final String KEY_POWER_DY = "ufop_power_dy";
    public static final String KEY_TEMP_DX = "ufop_temp_dx";
    public static final String KEY_TEMP_DY = "ufop_temp_dy";
    /** 报警阈值：功率按绝对值比较（W×10），温度按数值（℃×10）；0 表示不启用。 */
    public static final String KEY_POWER_THR = "ufop_power_thr";
    public static final String KEY_TEMP_THR = "ufop_temp_thr";
    /** 小米超级岛式小圆点：在流体云胶囊右侧画一个小圆，可单独调位置。 */
    public static final String KEY_DOT_ON = "ufop_dot_on";

    /**
     * 默认阈值。功率 4.0 W：本机实测息屏/待机 0.3～1 W、刷信息流 1～3 W、视频 2～3.5 W，
     * 4 W 往上是游戏、导航、热点这类真的费电的场景。温度 40.0 ℃：电池在 30～38 ℃ 属正常，
     * 40 以上开始有明显发热，是「该歇一下」的信号。两个都可以在 App 里改，滑到最左即关闭。
     */
    public static final int DEFAULT_POWER_THR = 40;
    public static final int DEFAULT_TEMP_THR = 400;

    /** 状态栏里其它元素的偏移，键名统一 ufop_pos_<元素>_x/_y。 */
    public static final String[] ELEMENTS = {"clock", "notif", "battery", "signal", "power", "temp", "dot"};

    public static String offsetKey(String element, boolean xAxis) {
        if ("power".equals(element)) {
            return xAxis ? KEY_POWER_DX : KEY_POWER_DY;
        }
        if ("temp".equals(element)) {
            return xAxis ? KEY_TEMP_DX : KEY_TEMP_DY;
        }
        return "ufop_pos_" + element + (xAxis ? "_x" : "_y");
    }

    /** 默认开启：装它就是为了去掉那两条线。 */
    public static final boolean DEFAULT_HIDE_EARS = true;

    /**
     * 配置缓存时长。原来只有 300ms，意味着每 300ms 就要把 10 个 Settings.Global 键重新读一遍
     * （每个键都是一次跨进程查询）；而 View.draw 的钩子每次绘制都会问一次 hideEars，
     * 真正掏钱的其实是这个。广播通道会主动把缓存置脏，所以缓存调长不影响「改了就生效」。
     */
    private static final long CACHE_MS = 6000L;
    private static final long OVERRIDE_TTL_MS = 60000L;

    /** SystemUI 侧的一份配置快照。 */
    public static final class Snapshot {
        public boolean hideEars = DEFAULT_HIDE_EARS;
        public boolean powerOn;
        public boolean powerTemp;
        public float dx;
        public float dy;
        public float tempDx;
        public float tempDy;
        public float clockDx;
        public float clockDy;
        public float notifDx;
        public float notifDy;
        public float batteryDx;
        public float batteryDy;
        public float signalDx;
        public float signalDy;
        /** >0 才生效：功率按绝对值比、温度按数值比，超过就标红。 */
        public float powerThr;
        public float tempThr;
        /** 流体云右侧的小圆点。 */
        public boolean dotOn;
        public float dotDx;
        public float dotDy;
    }

    private static long sLastRead = 0L;
    private static Snapshot sCached = new Snapshot();
    private static int sOverride = -1;
    private static long sOverrideAt = 0L;
    private static Runnable sListener;

    private Config() { }

    /** 功耗文字模块注册的“配置变了”回调，由广播触发。 */
    public static void setListener(Runnable r) {
        sListener = r;
    }

    /** 广播通道：App 里改动时立刻推送，避免读不到设置项。 */
    public static void onBroadcast(Intent i) {
        try {
            int hide = i.getIntExtra(EXTRA_HIDE, -1);
            if (hide >= 0) {
                sOverride = hide;
                sOverrideAt = SystemClock.uptimeMillis();
            }
            sLastRead = 0L;
            Runnable r = sListener;
            if (r != null) {
                r.run();
            }
        } catch (Throwable ignored) {
        }
    }

    public static Snapshot snapshot(Context ctx) {
        long now = SystemClock.uptimeMillis();
        if (now - sLastRead < CACHE_MS && sCached != null) {
            return sCached;
        }
        sLastRead = now;
        sCached = read(ctx, now);
        return sCached;
    }

    public static boolean hideEars(Context ctx) {
        return snapshot(ctx).hideEars;
    }

    private static Snapshot read(Context ctx, long now) {
        if (ctx == null) {
            Snapshot s = new Snapshot();
            if (sOverride >= 0 && now - sOverrideAt < OVERRIDE_TTL_MS) {
                s.hideEars = sOverride == 1;
            }
            return s;
        }
        Snapshot s = new Snapshot();
        s.hideEars = getInt(ctx, KEY_HIDE_EARS, DEFAULT_HIDE_EARS ? 1 : 0) != 0;
        s.powerOn = getInt(ctx, KEY_POWER_ON, 0) != 0;
        s.powerTemp = getInt(ctx, KEY_POWER_TEMP, 0) != 0;
        s.dx = getInt(ctx, KEY_POWER_DX, 0) / 10f;
        s.dy = getInt(ctx, KEY_POWER_DY, 0) / 10f;
        s.tempDx = getInt(ctx, KEY_TEMP_DX, 0) / 10f;
        s.tempDy = getInt(ctx, KEY_TEMP_DY, 0) / 10f;
        s.clockDx = getInt(ctx, offsetKey("clock", true), 0) / 10f;
        s.clockDy = getInt(ctx, offsetKey("clock", false), 0) / 10f;
        s.notifDx = getInt(ctx, offsetKey("notif", true), 0) / 10f;
        s.notifDy = getInt(ctx, offsetKey("notif", false), 0) / 10f;
        s.batteryDx = getInt(ctx, offsetKey("battery", true), 0) / 10f;
        s.batteryDy = getInt(ctx, offsetKey("battery", false), 0) / 10f;
        s.signalDx = getInt(ctx, offsetKey("signal", true), 0) / 10f;
        s.signalDy = getInt(ctx, offsetKey("signal", false), 0) / 10f;
        s.powerThr = getInt(ctx, KEY_POWER_THR, DEFAULT_POWER_THR) / 10f;
        s.tempThr = getInt(ctx, KEY_TEMP_THR, DEFAULT_TEMP_THR) / 10f;
        s.dotOn = getInt(ctx, KEY_DOT_ON, 0) != 0;
        s.dotDx = getInt(ctx, offsetKey("dot", true), 0) / 10f;
        s.dotDy = getInt(ctx, offsetKey("dot", false), 0) / 10f;
        if (sOverride >= 0 && now - sOverrideAt < OVERRIDE_TTL_MS) {
            s.hideEars = sOverride == 1;
        }
        return s;
    }

    private static int getInt(Context ctx, String key, int def) {
        try {
            return Settings.Global.getInt(ctx.getContentResolver(), key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    private static void putInt(Context ctx, String key, int value) {
        try {
            Settings.Global.putInt(ctx.getContentResolver(), key, value);
        } catch (Throwable ignored) {
        }
    }

    // ---------------- App 侧读写 ----------------

    public static boolean readForUi(Context ctx) {
        return getInt(ctx, KEY_HIDE_EARS, DEFAULT_HIDE_EARS ? 1 : 0) != 0;
    }

    public static boolean writeForUi(Context ctx, boolean value) {
        putInt(ctx, KEY_HIDE_EARS, value ? 1 : 0);
        CfgProvider.writeBool(ctx, CfgProvider.KEY, value);
        try {
            ctx.sendBroadcast(new Intent(ACTION)
                    .setPackage("com.android.systemui")
                    .putExtra(EXTRA_HIDE, value ? 1 : 0));
        } catch (Throwable ignored) {
        }
        return true;
    }

    public static boolean readPowerOn(Context ctx) {
        return getInt(ctx, KEY_POWER_ON, 0) != 0;
    }

    public static boolean readPowerTemp(Context ctx) {
        return getInt(ctx, KEY_POWER_TEMP, 0) != 0;
    }

    public static float readDx(Context ctx) {
        return getInt(ctx, KEY_POWER_DX, 0) / 10f;
    }

    public static float readDy(Context ctx) {
        return getInt(ctx, KEY_POWER_DY, 0) / 10f;
    }

    public static float readTempDx(Context ctx) {
        return getInt(ctx, KEY_TEMP_DX, 0) / 10f;
    }

    public static float readTempDy(Context ctx) {
        return getInt(ctx, KEY_TEMP_DY, 0) / 10f;
    }

    public static void setPowerOn(Context ctx, boolean value) {
        putInt(ctx, KEY_POWER_ON, value ? 1 : 0);
        CfgProvider.writeBool(ctx, CfgProvider.KEY_POWER, value);
        notifyChanged(ctx);
    }

    public static void setPowerTemp(Context ctx, boolean value) {
        putInt(ctx, KEY_POWER_TEMP, value ? 1 : 0);
        CfgProvider.writeBool(ctx, CfgProvider.KEY_TEMP, value);
        notifyChanged(ctx);
    }

    public static boolean readDotOn(Context ctx) {
        return getInt(ctx, KEY_DOT_ON, 0) != 0;
    }

    public static void setDotOn(Context ctx, boolean value) {
        putInt(ctx, KEY_DOT_ON, value ? 1 : 0);
        notifyChanged(ctx);
    }

    public static void setOffsets(Context ctx, float dx, float dy) {
        putInt(ctx, KEY_POWER_DX, Math.round(dx * 10f));
        putInt(ctx, KEY_POWER_DY, Math.round(dy * 10f));
        CfgProvider.writeFloat(ctx, CfgProvider.KEY_DX, dx);
        CfgProvider.writeFloat(ctx, CfgProvider.KEY_DY, dy);
        notifyChanged(ctx);
    }

    public static void setTempOffsets(Context ctx, float dx, float dy) {
        putInt(ctx, KEY_TEMP_DX, Math.round(dx * 10f));
        putInt(ctx, KEY_TEMP_DY, Math.round(dy * 10f));
        notifyChanged(ctx);
    }

    public static float readOffset(Context ctx, String element, boolean xAxis) {
        return getInt(ctx, offsetKey(element, xAxis), 0) / 10f;
    }

    /** 阈值都是 dp×10 的同款整数存储，App 侧拿到的是 0.1 精度的浮点。 */
    public static float readPowerThr(Context ctx) {
        return getInt(ctx, KEY_POWER_THR, DEFAULT_POWER_THR) / 10f;
    }

    public static float readTempThr(Context ctx) {
        return getInt(ctx, KEY_TEMP_THR, DEFAULT_TEMP_THR) / 10f;
    }

    public static void setPowerThr(Context ctx, float watts) {
        putInt(ctx, KEY_POWER_THR, Math.max(0, Math.round(watts * 10f)));
        notifyChanged(ctx);
    }

    public static void setTempThr(Context ctx, float c) {
        putInt(ctx, KEY_TEMP_THR, Math.max(0, Math.round(c * 10f)));
        notifyChanged(ctx);
    }

    public static void setOffset(Context ctx, String element, float dx, float dy) {
        putInt(ctx, offsetKey(element, true), Math.round(dx * 10f));
        putInt(ctx, offsetKey(element, false), Math.round(dy * 10f));
        notifyChanged(ctx);
    }

    private static void notifyChanged(Context ctx) {
        sLastRead = 0L;
        try {
            ctx.sendBroadcast(new Intent(ACTION).setPackage("com.android.systemui"));
        } catch (Throwable ignored) {
        }
    }
}