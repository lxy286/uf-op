package com.ufop;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

/**
 * 只读配置出口：SystemUI 进程通过 content://com.ufop.cfg/… 读取全部开关。
 * 走 ContentProvider 是因为模块 App 与系统界面不同 uid，
 * Settings.Global 在系统界面进程里的读取在某些版本上并不可靠。
 *
 * 1.16.0 起一行里返回 5 个值：hide(0/1)、power(0/1)、temp(0/1)、dx(×100)、dy(×100)。
 */
public class CfgProvider extends ContentProvider {

    public static final String AUTHORITY = "com.ufop.cfg";
    public static final String PREFS = "ufop";

    public static final String KEY = "hide_ears";
    public static final String KEY_POWER = "power_on";
    public static final String KEY_TEMP = "power_temp";
    public static final String KEY_DX = "power_dx";
    public static final String KEY_DY = "power_dy";

    public static boolean read(Context ctx, boolean def) {
        return readBool(ctx, KEY, def);
    }

    public static boolean readBool(Context ctx, String key, boolean def) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            return sp.getBoolean(key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    public static float readFloat(Context ctx, String key, float def) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            return sp.getFloat(key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    public static void write(Context ctx, boolean value) {
        writeBool(ctx, KEY, value);
    }

    public static void writeBool(Context ctx, String key, boolean value) {
        try {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putBoolean(key, value).commit();
        } catch (Throwable ignored) {
        }
    }

    public static void writeFloat(Context ctx, String key, float value) {
        try {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putFloat(key, value).commit();
        } catch (Throwable ignored) {
        }
    }

    /** 系统界面进程里跨进程读取，失败返回 null 交给上层兜底。 */
    public static Config.Snapshot queryRemote(Context ctx) {
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(
                    Uri.parse("content://" + AUTHORITY + "/all"), null, null, null, null);
            if (c != null && c.moveToFirst()) {
                Config.Snapshot s = new Config.Snapshot();
                s.hideEars = c.getInt(0) != 0;
                s.powerOn = c.getInt(1) != 0;
                s.powerTemp = c.getInt(2) != 0;
                s.dx = c.getInt(3) / 100f;
                s.dy = c.getInt(4) / 100f;
                return s;
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) {
                try {
                    c.close();
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        Context ctx = getContext();
        boolean hide = readBool(ctx, KEY, true);
        boolean power = readBool(ctx, KEY_POWER, false);
        boolean temp = readBool(ctx, KEY_TEMP, false);
        float dx = readFloat(ctx, KEY_DX, 0f);
        float dy = readFloat(ctx, KEY_DY, 0f);
        MatrixCursor c = new MatrixCursor(new String[]{"v", "power", "temp", "dx", "dy"});
        c.addRow(new Object[]{
                hide ? 1 : 0,
                power ? 1 : 0,
                temp ? 1 : 0,
                Integer.valueOf(Math.round(dx * 100f)),
                Integer.valueOf(Math.round(dy * 100f))});
        return c;
    }

    @Override
    public String getType(Uri uri) {
        return "vnd.android.cursor.item/vnd.ufop.cfg";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}