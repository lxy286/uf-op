package com.ufop;

import android.content.Context;
import android.provider.Settings;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 备份与恢复：把模块用到的全部 ufop_* 设置项导出成一份 JSON，导入时原样写回。
 * 关键就是「键名都在这里列全」——Settings.Global 没有 API 能枚举自己写进去的键。
 */
public final class Backup {

    private Backup() { }

    public static List<String> keys() {
        LinkedHashSet<String> set = new LinkedHashSet<String>();
        set.add(Config.KEY_HIDE_EARS);
        set.add(Config.KEY_POWER_ON);
        set.add(Config.KEY_POWER_TEMP);
        set.add(Config.KEY_DOT_ON);
        set.add(Config.KEY_POWER_THR);
        set.add(Config.KEY_TEMP_THR);
        for (String e : Config.ELEMENTS) {
            set.add(Config.offsetKey(e, true));
            set.add(Config.offsetKey(e, false));
        }
        return new ArrayList<String>(set);
    }

    public static String dump(Context c) {
        JSONObject root = new JSONObject();
        JSONObject items = new JSONObject();
        try {
            root.put("app", "uf-op");
            root.put("version", Status.VERSION);
            root.put("time", System.currentTimeMillis());
            for (String k : keys()) {
                try {
                    String v = Settings.Global.getString(c.getContentResolver(), k);
                    if (v != null) {
                        items.put(k, v);
                    }
                } catch (Throwable ignored) {
                }
            }
            root.put("settings", items);
        } catch (Throwable ignored) {
        }
        return root.toString();
    }

    public static int restore(Context c, String json) {
        int n = 0;
        try {
            JSONObject root = new JSONObject(json);
            JSONObject items = root.optJSONObject("settings");
            if (items == null) {
                return 0;
            }
            Iterator<String> it = items.keys();
            while (it.hasNext()) {
                String k = it.next();
                if (k == null || !k.startsWith("ufop_")) {
                    continue;
                }
                String v = items.optString(k, null);
                if (v == null) {
                    continue;
                }
                try {
                    Settings.Global.putString(c.getContentResolver(), k, v);
                    n++;
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return n;
    }
}