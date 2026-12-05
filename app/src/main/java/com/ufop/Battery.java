package com.ufop;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;

import java.io.BufferedReader;
import java.io.FileReader;

/**
 * 电池实时数据。
 *
 * 优先读 sysfs（mA / µV，和内核一致）；某些 ROM 的 SELinux 不允许 systemui
 * 读 /sys/class/power_supply，此时退回 BatteryManager：
 * 电流用 BATTERY_PROPERTY_CURRENT_NOW（µA），电压/温度取 ACTION_BATTERY_CHANGED 粘性广播。
 * 两条路都不需要 root。
 */
final class Battery {

    static final class Sample {
        float watts = Float.NaN;
        float tempC = Float.NaN;
        float rawCurrent = Float.NaN;
        float rawVoltage = Float.NaN;
        String source = "";
    }

    private static final String DIR = "/sys/class/power_supply/battery/";

    /** 只探测一次：这条路径不通就不再每轮尝试。 */
    private static volatile boolean sSysfsDead;

    private Battery() { }

    static Sample read(Context ctx) {
        Sample s = new Sample();
        // 以系统 BatteryManager 为准：它和状态栏电量、系统「电池」页的读数一致。
        // 这台机器上 sysfs 的 current_now 比框架值大约 5 倍（1532 mA vs 283 mA），
        // 只在框架接口拿不到数时才退回 sysfs。
        readManager(ctx, s);
        if (!Float.isNaN(s.watts)) {
            return s;
        }
        readSysfs(s);
        return s;
    }

    private static void readSysfs(Sample s) {
        if (sSysfsDead) {
            return;
        }
        Float cur = num(DIR + "current_now");
        Float vol = num(DIR + "voltage_now");
        if (cur == null || vol == null) {
            sSysfsDead = true;
            return;
        }
        s.rawCurrent = cur.floatValue();
        s.rawVoltage = vol.floatValue();
        Float t = num(DIR + "temp");
        if (t != null) {
            s.tempC = t.floatValue() / 10f;
        }
        String st = text(DIR + "status");
        s.watts = withSign(cur.floatValue() * vol.floatValue() / 1e9f,
                isCharging(st), isDischarging(st));
        s.source = "sysfs";
    }

    private static void readManager(Context ctx, Sample s) {
        s.source = "bm";
        try {
            BatteryManager bm = (BatteryManager) ctx.getSystemService(Context.BATTERY_SERVICE);
            int microAmp = bm != null
                    ? bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
                    : Integer.MIN_VALUE;
            Intent i = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            int millivolt = i != null ? i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) : -1;
            int tenthC = i != null
                    ? i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE)
                    : Integer.MIN_VALUE;
            int status = i != null
                    ? i.getIntExtra(BatteryManager.EXTRA_STATUS, Integer.MIN_VALUE)
                    : Integer.MIN_VALUE;
            if (tenthC != Integer.MIN_VALUE && tenthC > -1000) {
                s.tempC = tenthC / 10f;
            }
            if (microAmp != Integer.MIN_VALUE && millivolt > 0) {
                float volt = millivolt / 1000f;
                // 官方文档是 µA，但部分机型（含本机）返回的其实是 mA：
                // 先按 µA 算，结果小到不正常就按 mA 再算一遍
                float w = (microAmp / 1e6f) * volt;
                if (Math.abs(w) < 0.05f) {
                    w = (microAmp / 1000f) * volt;
                }
                if (Math.abs(w) > 60f) {
                    w = (microAmp / 1e6f) * volt;
                }
                s.rawCurrent = microAmp;
                s.rawVoltage = millivolt;
                boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                        || status == BatteryManager.BATTERY_STATUS_FULL;
                boolean discharging = status == BatteryManager.BATTERY_STATUS_DISCHARGING
                        || status == BatteryManager.BATTERY_STATUS_NOT_CHARGING;
                s.watts = withSign(w, charging, discharging);
            }
            } catch (Throwable ignored) {
        }
    }

    /** 不同 ROM 的电流符号不一致，统一成放电为负、充电为正。 */
    private static float withSign(float w, boolean charging, boolean discharging) {
        if (charging) {
            return Math.abs(w);
        }
        if (discharging) {
            return -Math.abs(w);
        }
        return w;
    }

    private static boolean isCharging(String status) {
        if (status == null) {
            return false;
        }
        String v = status.toLowerCase(java.util.Locale.US);
        return v.equals("charging") || v.equals("full");
    }

    private static boolean isDischarging(String status) {
        if (status == null) {
            return false;
        }
        return status.toLowerCase(java.util.Locale.US).startsWith("discharg");
    }

    private static String text(String path) {
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(path));
            String line = r.readLine();
            return line == null ? null : line.trim();
        } catch (Throwable t) {
            return null;
        } finally {
            if (r != null) {
                try {
                    r.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static Float num(String path) {
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(path));
            String line = r.readLine();
            if (line == null) {
                return null;
            }
            return Float.valueOf(line.trim());
        } catch (Throwable t) {
            return null;
        } finally {
            if (r != null) {
                try {
                    r.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}