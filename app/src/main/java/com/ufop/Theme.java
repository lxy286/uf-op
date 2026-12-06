package com.ufop;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import java.util.Locale;

/**
 * 1.22.0：界面改成 LSPosed 管理器那种「底栏三个页签」的结构，颜色和语言集中在这里。
 * 主题三档：跟随系统 / 浅色 / 深色；语言三档：跟随系统 / 简体中文 / English。
 * 静态字段在 Activity 建界面之前由 load() 刷好，页面里直接引用即可。
 */
public final class Theme {

    public static final String PREF = "ufop_ui";
    public static final String KEY_THEME = "ui_theme";
    public static final String KEY_LANG = "ui_lang";

    public static final int THEME_SYSTEM = 0;
    public static final int THEME_LIGHT = 1;
    public static final int THEME_DARK = 2;

    public static final int LANG_SYSTEM = 0;
    public static final int LANG_ZH = 1;
    public static final int LANG_EN = 2;

    public static int BG;
    public static int CARD;
    public static int CARD2;
    public static int TITLE;
    public static int SUB;
    public static int HINT;
    public static int ACCENT;
    public static int DIVIDER;
    public static int ALERT;
    public static int OK;

    public static boolean dark;
    public static boolean en;

    private Theme() { }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static void load(Context c) {
        int t = getTheme(c);
        dark = t == THEME_DARK || (t == THEME_SYSTEM && systemDark(c));
        if (dark) {
            BG = 0xFF000000;
            CARD = 0xFF1C1C1E;
            CARD2 = 0xFF2C2C2E;
            TITLE = 0xFFFFFFFF;
            SUB = 0xFF8E8E93;
            HINT = 0xFF6E6E73;
            DIVIDER = 0xFF2C2C2E;
            ACCENT = 0xFF0A84FF;
        } else {
            BG = 0xFFF2F2F7;
            CARD = 0xFFFFFFFF;
            CARD2 = 0xFFE9E9ED;
            TITLE = 0xFF000000;
            SUB = 0xFF6E6E73;
            HINT = 0xFF9B9BA1;
            DIVIDER = 0xFFE3E3E8;
            ACCENT = 0xFF007AFF;
        }
        ALERT = dark ? 0xFFFF453A : 0xFFD70015;
        OK = dark ? 0xFF32D74B : 0xFF1FA84C;
        en = getLang(c) == LANG_EN || (getLang(c) == LANG_SYSTEM && !isZh(c));
        syncBars();
    }

    /** 自绘控件（CouiSwitch / PositionBar）也吃同一套颜色。 */
    private static void syncBars() {
        CouiSwitch.C_TRACK_OFF = dark ? 0xFF39393D : 0xFFD9D9DE;
        CouiSwitch.C_TRACK_ON = ACCENT;
        PositionBar.C_TRACK = dark ? 0x2EFFFFFF : 0x1F000000;
        PositionBar.C_ZERO = dark ? 0x66FFFFFF : 0x66000000;
        PositionBar.C_ACTIVE = ACCENT;
        PositionBar.C_THUMB = 0xFFFFFFFF;
        PositionBar.C_SHADOW = dark ? 0x33000000 : 0x22000000;
    }

    public static boolean systemDark(Context c) {
        try {
            int m = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            return m == Configuration.UI_MODE_NIGHT_YES;
        } catch (Throwable t) {
            return true;
        }
    }

    private static boolean isZh(Context c) {
        String s = Locale.getDefault().getLanguage();
        return s != null && s.toLowerCase(Locale.US).startsWith("zh");
    }

    public static int getTheme(Context c) {
        try {
            return sp(c).getInt(KEY_THEME, THEME_SYSTEM);
        } catch (Throwable t) {
            return THEME_SYSTEM;
        }
    }

    public static int getLang(Context c) {
        try {
            return sp(c).getInt(KEY_LANG, LANG_SYSTEM);
        } catch (Throwable t) {
            return LANG_SYSTEM;
        }
    }

    public static void setTheme(Context c, int v) {
        try {
            sp(c).edit().putInt(KEY_THEME, v).commit();
        } catch (Throwable ignored) {
        }
    }

    public static void setLang(Context c, int v) {
        try {
            sp(c).edit().putInt(KEY_LANG, v).commit();
        } catch (Throwable ignored) {
        }
    }

    /** 就地做双语文案：zh 给中文，en 给英文。 */
    public static String s(String zh, String en) {
        return Theme.en ? en : zh;
    }
}