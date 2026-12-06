package com.ufop;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Member;
import java.lang.reflect.Method;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * 1.13.0：修正 Context 来源。
 * 之前用 ActivityThread.getSystemContext()，其包名是 "android"，
 * 在 systemui 进程里调用 SettingsProvider 会抛
 * "Given caller package android is not running in process ..." 的 SecurityException，
 * 导致开关读数永远只能拿到默认值。
 * 改为 hook Application.attach(Context)，拿到 SystemUI 自己的 Context。
 *
 * 1.16.0：加入状态栏实时功耗文字（挂在 PhoneStatusBarView 上，位置可自由偏移）。
 */
public class MainHook implements IXposedHookLoadPackage {

    private static final String TAG = "ufop";
    private static final String SYSTEMUI = "com.android.systemui";
    private static final String HOST = "com.oplus.systemui.plugins.seedling.capsule";
    private static final String STATUS_BAR_VIEW = "com.android.systemui.statusbar.phone.PhoneStatusBarView";

    private static final int ID_EAR_LEFT = 0x7f090106;
    private static final int ID_EAR_RIGHT = 0x7f090152;

    private static volatile Context sCtx;
    private static boolean sLastHide = true;
    private static boolean sLoggedState;
    private static boolean sReceiverDone;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        if (lp == null || !SYSTEMUI.equals(lp.packageName)) {
            return;
        }
        hookAppContext();
        hookDraw();
        hookStatusBarPower(lp.classLoader);
        XposedBridge.log(TAG + " 1.22.0 loaded"); android.util.Log.i("ufop", "1.22.0 loaded");
    }

    private static void hookAppContext() {
        try {
            Method attach = Application.class.getDeclaredMethod("attach", Context.class);
            attach.setAccessible(true);
            installHook(attach, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    try {
                        Context c = (Context) p.args[0];
                        if (c != null) {
                            sCtx = c;
                            XposedBridge.log(TAG + " appCtx " + c.getPackageName());
                            registerReceiver(c);
                        }
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + " appCtx fail " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + " attach hook fail " + t);
        }
    }

    private static void hookDraw() {
        try {
            Method draw = View.class.getDeclaredMethod("draw", Canvas.class);
            draw.setAccessible(true);
            installHook(draw, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    try {
                        View v = (View) p.thisObject;
                        if (!isEar(v)) {
                            return;
                        }
                        boolean h = Config.hideEars(sCtx);
                        if (h != sLastHide || !sLoggedState) {
                            sLastHide = h;
                            sLoggedState = true;
                            XposedBridge.log(TAG + " cfg hide=" + h);
                        }
                        if (h) {
                            p.setResult(null);
                        }
                    } catch (Throwable ignore) {
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + " draw hook fail " + t);
        }
    }

    /**
     * 状态栏功耗文字：跟着 PhoneStatusBarView 的 attach/detach 挂上和摘掉。
     * 直接 hook View 层的同名方法，再用类名过滤——不同 ROM 里这两个方法可能被
     * 声明在 PhoneStatusBarView 自己或某个中间基类上，挂在 View 上最稳。
     */
    private static void hookStatusBarPower(ClassLoader cl) {
        try {
            Class<?> cls = Class.forName(STATUS_BAR_VIEW, false, cl);
            XposedBridge.log(TAG + " power: status bar class " + cls.getName());
        } catch (Throwable t) {
            XposedBridge.log(TAG + " power: class not found " + t);
            return;
        }
        try {
            Method attached = View.class.getDeclaredMethod("onAttachedToWindow");
            attached.setAccessible(true);
            boolean ok = installHook(attached, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    Object o = p.thisObject;
                    if (o != null && STATUS_BAR_VIEW.equals(o.getClass().getName())) {
                        PowerText.attach((ViewGroup) o);
                    }
                }
            });
            XposedBridge.log(TAG + " power: attach hook " + ok);
        } catch (Throwable t) {
            XposedBridge.log(TAG + " power attach hook fail " + t);
        }
        try {
            Method detached = View.class.getDeclaredMethod("onDetachedFromWindow");
            detached.setAccessible(true);
            boolean ok = installHook(detached, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    Object o = p.thisObject;
                    if (o != null && STATUS_BAR_VIEW.equals(o.getClass().getName())) {
                        PowerText.detach((ViewGroup) o);
                    }
                }
            });
            XposedBridge.log(TAG + " power: detach hook " + ok);
        } catch (Throwable t) {
            XposedBridge.log(TAG + " power detach hook fail " + t);
        }
    }

    private static void registerReceiver(Context c) {
        if (sReceiverDone) {
            return;
        }
        sReceiverDone = true;
        try {
            BroadcastReceiver r = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    String a = intent == null ? null : intent.getAction();
                    Status.ping(context);
                    if ("com.ufop.DBG".equals(a)) {
                        PowerText.dumpNow();
                        return;
                    }
                    Config.onBroadcast(intent);
                }
            };
            IntentFilter f = new IntentFilter(Config.ACTION);
            f.addAction("com.ufop.DBG");
            try {
                Context.class.getMethod("registerReceiver", BroadcastReceiver.class,
                                IntentFilter.class, int.class)
                        .invoke(c, r, f, Integer.valueOf(2));
            } catch (Throwable t) {
                c.registerReceiver(r, f);
            }
            XposedBridge.log(TAG + " rx registered");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " rx fail " + t);
        }
    }

    private static boolean isEar(View v) {
        int id = v.getId();
        if (id != ID_EAR_LEFT && id != ID_EAR_RIGHT) {
            return false;
        }
        try {
            if (v.getParent() instanceof ViewGroup) {
                String pn = v.getParent().getClass().getName();
                return pn.startsWith(HOST) || pn.contains("CapsuleContainer")
                        || pn.contains("capsule");
            }
        } catch (Throwable ignore) {
        }
        return false;
    }

    private static boolean installHook(Member target, XC_MethodHook callback) {
        for (Method m : XposedBridge.class.getDeclaredMethods()) {
            if (!"hookMethod".equals(m.getName())) {
                continue;
            }
            Class<?>[] ps = m.getParameterTypes();
            if (ps.length != 2 || !ps[0].isAssignableFrom(Member.class)) {
                continue;
            }
            if (!ps[1].isInstance(callback)) {
                continue;
            }
            try {
                m.setAccessible(true);
                m.invoke(null, target, callback);
                return true;
            } catch (Throwable t) {
                XposedBridge.log(TAG + " hookMethod failed: " + t);
            }
        }
        return false;
    }
}