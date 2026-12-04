package com.islandlab;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

/**
 * 只读配置出口：SystemUI 进程通过 content://com.islandlab.cfg/hide 读取开关。
 * 走 ContentProvider 是因为模块 App 与系统界面不同 uid，
 * Settings.Global 在系统界面进程里的读取在某些版本上并不可靠。
 */
public class CfgProvider extends ContentProvider {

    public static final String AUTHORITY = "com.islandlab.cfg";
    public static final String PREFS = "islandlab";
    public static final String KEY = "hide_ears";

    public static boolean read(Context ctx, boolean def) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            return sp.getBoolean(KEY, def);
        } catch (Throwable t) {
            return def;
        }
    }

    public static void write(Context ctx, boolean value) {
        try {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY, value).commit();
        } catch (Throwable ignored) {
        }
    }

    /** 系统界面进程里跨进程读取，失败返回 null 交给上层兜底。 */
    public static Boolean queryRemote(Context ctx) {
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(
                    Uri.parse("content://" + AUTHORITY + "/hide"), null, null, null, null);
            if (c != null && c.moveToFirst()) {
                return Boolean.valueOf(c.getInt(0) != 0);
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
        boolean v = read(getContext(), true);
        MatrixCursor c = new MatrixCursor(new String[]{"v"});
        c.addRow(new Object[]{v ? 1 : 0});
        return c;
    }

    @Override
    public String getType(Uri uri) {
        return "vnd.android.cursor.item/vnd.islandlab.cfg";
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