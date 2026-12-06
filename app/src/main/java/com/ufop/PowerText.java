package com.ufop;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import de.robv.android.xposed.XposedBridge;

/**
 * 状态栏实时功耗文字（改自 O Next Box 的“状态栏功耗指示器”）。
 *
 * 挂载点：PhoneStatusBarView 里 status_bar_start_side_except_heads_up 这个 LinearLayout，
 * 紧跟在 clock_for_fake 之后，所以默认就落在时钟右边。
 * 位置自由化：X/Y 偏移（dp）以 translationX/Y 应用，并把整条祖先链的 clipChildren 关掉，
 * 这样文字可以被拖到时钟左边、屏幕上沿或右侧图标区。
 */
final class PowerText implements Runnable {

    private static final String TAG = "ufop";
    private static final long TICK_MS = 1200L;
    private static final long TICK_IDLE_MS = 5000L;
    /** 超阈值时的字色，跟系统里那一套警告红接近。 */
    private static final int COLOR_ALERT = 0xFFFF3B30;
    /** 温度相对功率默认位置的固定间距（dp），不是跟着功率视图宽度算的。 */
    private static final float DEFAULT_TEMP_GAP = 50f;
    private static final boolean DBG = false;
    private static final boolean DBG_DUMP = false;
    private static final boolean DOT_DUMP = false;

    private static PowerText sInstance;

    private final ViewGroup mRoot;
    private final Context mCtx;
    private final TextView mClock;
    private final TextView mView;
    private final TextView mTempView;
    private final float mDensity;
    private final Handler mMain = new Handler(Looper.getMainLooper());
    private final List<ViewGroup> mClipHosts = new ArrayList<ViewGroup>();
    private final List<Boolean> mClipChildren = new ArrayList<Boolean>();
    private final List<Boolean> mClipPadding = new ArrayList<Boolean>();

    private HandlerThread mThread;
    private Handler mBg;
    private BroadcastReceiver mRx;
    private volatile boolean mDead;
    private volatile boolean mScreenOn = true;
    private int mColor = Integer.MIN_VALUE;
    private String mLastSource = "";
    private int mLogLeft = 3;
    private final float[] mHist = new float[3];
    private int mHistIdx;
    private int mHistCount;

    private final View mAnchor;
    private final View mContainer;
    private final boolean mOverlay;

    /** 跟着状态栏原生图标一起淡出用的参照：电池/信号图标那些。 */
    private View mRefView;
    private float mRefAlpha = 1f;
    private android.view.ViewTreeObserver.OnPreDrawListener mPreDraw;
    private int mAlphaLog = 6;

    private java.util.List<View> mClockHost = new java.util.ArrayList<View>();
    private java.util.List<View> mNotifView = new java.util.ArrayList<View>();
    private java.util.List<View> mBatteryView = new java.util.ArrayList<View>();
    private java.util.List<View> mSignalView = new java.util.ArrayList<View>();

    /** 小米超级岛式的右侧小圆点：自己画一个圆，贴在流体云胶囊右边。 */
    private View mDot;
    private View mDotAnchor;
    private int mDotSize;
    private final int[] mLoc = new int[2];
    private final int[] mLoc2 = new int[2];
    private Config.Snapshot mLastCfg;
    private static final float DOT_GAP_DP = 5f;

    private static View byId(View root, String name) {
        try {
            int id = root.getResources().getIdentifier(name, "id", "com.android.systemui");
            return id > 0 ? root.findViewById(id) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 同一个 id 在状态栏里可能有真假两份（*_for_fake），全都收出来一起平移。 */
    private static java.util.List<View> allById(View root, String name) {
        java.util.List<View> out = new java.util.ArrayList<View>();
        try {
            int id = root.getResources().getIdentifier(name, "id", "com.android.systemui");
            if (id > 0) {
                collect(root, id, out);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static void collect(View v, int id, java.util.List<View> out) {
        if (v == null || out.size() > 8) {
            return;
        }
        if (v.getId() == id) {
            out.add(v);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collect(g.getChildAt(i), id, out);
            }
        }
    }

    private PowerText(ViewGroup root, Context ctx, TextView clock, TextView view, TextView tempView,
                      View anchor, View container, boolean overlay) {
        mRoot = root;
        mCtx = ctx;
        mClock = clock;
        mView = view;
        mTempView = tempView;
        mAnchor = anchor;
        mContainer = container;
        mOverlay = overlay;
        mDensity = ctx.getResources().getDisplayMetrics().density;
    }

    /** 功率和温度是两个独立视图，各自有自己的偏移量。 */
    private static TextView makeView(Context ctx) {
        TextView tv = new TextView(ctx);
        tv.setGravity(Gravity.CENTER_VERTICAL);
        tv.setSingleLine(true);
        tv.setMaxLines(1);
        tv.setIncludeFontPadding(false);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tv.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        tv.setTextColor(0xFFFFFFFF);
        int pad = Math.round(4f * ctx.getResources().getDisplayMetrics().density);
        tv.setPadding(pad, 0, pad, 0);
        tv.setVisibility(View.GONE);
        return tv;
    }

    private static FrameLayout.LayoutParams overlayParams() {
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
        flp.gravity = Gravity.TOP | Gravity.START;
        return flp;
    }

    /** 小圆点：纯黑实心圆，跟流体云胶囊一个颜色，看起来就是胶囊右边多出来的那一颗。 */
    private static View makeDot(Context ctx) {
        View v = new View(ctx);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0xFF000000);
        v.setBackground(g);
        v.setVisibility(View.GONE);
        v.setClickable(false);
        return v;
    }

    /**
     * 找流体云胶囊本体，圆点要贴着它的右边缘摆。
     *
     * seeding_card_container 是个铺满整条状态栏的外壳（1440x160），拿它当锚点会把圆点甩到屏幕外；
     * 真正那颗黑胶囊是插件里的 capsule_view（CapsuleView），展开/收起时宽度会变，正好是我们要的参照。
     */
    private static View findCapsule(View root) {
        View v = byId(root, "capsule_view");
        if (v != null) {
            return v;
        }
        v = findByClass(root, "CapsuleView", 0);
        if (v != null) {
            return v;
        }
        return byId(root, "seeding_card_container");
    }

    private static View findByClass(View v, String needle, int depth) {
        if (v == null || depth > 10) {
            return null;
        }
        if (v.getClass().getName().contains(needle)) {
            return v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = findByClass(g.getChildAt(i), needle, depth + 1);
                if (r != null) {
                    return r;
                }
            }
        }
        return null;
    }

    // ---------------- 挂载 / 卸载 ----------------

    static void attach(ViewGroup root) {
        try {
            XposedBridge.log(TAG + " power attach: " + root.getClass().getName());
            PowerText cur = sInstance;
            if (cur != null && cur.mRoot == root) {
                cur.refreshNow();
                return;
            }
            if (cur != null) {
                cur.detach();
            }
            Context ctx = root.getContext();
            if (ctx == null) {
                return;
            }
            int idStart = root.getResources()
                    .getIdentifier("status_bar_start_side_except_heads_up", "id", "com.android.systemui");
            int idFake = root.getResources().getIdentifier("clock_for_fake", "id", "com.android.systemui");
            int idClock = root.getResources().getIdentifier("clock", "id", "com.android.systemui");
            View start = idStart > 0 ? root.findViewById(idStart) : null;
            View fake = idFake > 0 ? root.findViewById(idFake) : null;
            View clock = idClock > 0 ? root.findViewById(idClock) : null;
            java.util.List<View> clockHosts = allById(root, "clock_for_fake");
            if (clockHosts.isEmpty()) {
                clockHosts = allById(root, "clock");
            }
            java.util.List<View> notifHosts = allById(root, "notification_icon_area");
            java.util.List<View> batteryHosts = allById(root, "battery");
            java.util.List<View> signalHosts = allById(root, "statusIcons");
            XposedBridge.log(TAG + " pos views: clock=" + clockHosts.size()
                    + " notif=" + notifHosts.size() + " battery=" + batteryHosts.size()
                    + " signal=" + signalHosts.size());
            if (!(start instanceof LinearLayout) || fake == null || fake.getParent() != start) {
                XposedBridge.log(TAG + " power: status bar layout not matched");
                return;
            }
            LinearLayout container = (LinearLayout) start;
            TextView tv = makeView(ctx);
            TextView tvTemp = makeView(ctx);

            // 直接挂到状态栏根布局（FrameLayout）上再靠 translationX 定位，
            // 而不是插进时钟后面那个 LinearLayout：那个槽位在 App 内只有很窄一段，
            // 文字会被挤到胶囊底下甚至换行。挂根布局后宽度不再受限。
            boolean overlay = root instanceof FrameLayout;
            View anchor = fake;
            if (overlay) {
                root.addView(tv, overlayParams());
                root.addView(tvTemp, overlayParams());
            } else {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
                int idx = container.indexOfChild(fake) + 1;
                container.addView(tv, idx, lp);
                container.addView(tvTemp, idx + 1, lp);
            }

            View dot = null;
            if (overlay) {
                dot = makeDot(ctx);
                FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(1, 1);
                dlp.gravity = Gravity.TOP | Gravity.START;
                root.addView(dot, dlp);
            }

            sInstance = new PowerText(root, ctx, clock instanceof TextView ? (TextView) clock : null,
                    tv, tvTemp, anchor, container, overlay);
            sInstance.mClockHost = clockHosts;
            sInstance.mNotifView = notifHosts;
            sInstance.mBatteryView = batteryHosts;
            sInstance.mSignalView = signalHosts;
            sInstance.mDot = dot;
            sInstance.mDotAnchor = findCapsule(root);
            XposedBridge.log(TAG + " dot anchor="
                    + (sInstance.mDotAnchor == null ? "null"
                    : sInstance.mDotAnchor.getClass().getSimpleName()));
            if (DOT_DUMP && sInstance.mDotAnchor != null) {
                dumpTree(sInstance.mDotAnchor, 0);
            }
            // 参照物优先取电池、信号这类「多任务栏呼出时一定会一起消失」的原生图标。
            // 时钟不行：锁屏上时钟本来就是藏起来的。
            sInstance.mRefView = firstOr(sInstance.mBatteryView, sInstance.mSignalView, clockHosts);
            sInstance.start();
            if (DBG_DUMP) {
                dumpTree(root, 0);
            }
            XposedBridge.log(TAG + " power attached");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " power attach fail " + t);
        }
    }

    private static View firstOr(java.util.List<View> a, java.util.List<View> b,
                                java.util.List<View> c) {
        for (java.util.List<View> l : new java.util.List[]{a, b, c}) {
            if (l != null && !l.isEmpty()) {
                return l.get(0);
            }
        }
        return null;
    }

    /**
     * 让功耗文字跟着状态栏原生图标一起淡入淡出。
     *
     * 我们这个 TextView 是直接挂在状态栏根布局上的，不属于「状态栏内容」那一坨，
     * 所以上滑呼出多任务栏时，系统把时钟/电池/信号整体淡掉或藏起来，这两段文字却留着，
     * 看起来就像浮在上面。这里每帧画之前去读一次参照图标（电池/信号）的实际透明度，
     * 把它（连同祖先链的 alpha 一起算）乘到我们的视图上；参照图标整个被 setVisibility 藏了，就把 alpha 归零。
     * 只在数值变化时才写，避免每帧都 invalidate。
     */
    private void installAlphaBridge() {
        try {
            final android.view.ViewTreeObserver vto = mRoot.getViewTreeObserver();
            mPreDraw = new android.view.ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    try {
                        syncRefAlpha();
                        syncDot(mLastCfg);
                    } catch (Throwable ignored) {
                    }
                    return true;
                }
            };
            vto.addOnPreDrawListener(mPreDraw);
            XposedBridge.log(TAG + " alpha bridge ref="
                    + (mRefView == null ? "null" : mRefView.getClass().getSimpleName()));
        } catch (Throwable t) {
            XposedBridge.log(TAG + " alpha bridge fail " + t);
        }
    }

    private void removeAlphaBridge() {
        if (mPreDraw == null) {
            return;
        }
        try {
            android.view.ViewTreeObserver vto = mRoot.getViewTreeObserver();
            if (vto.isAlive()) {
                vto.removeOnPreDrawListener(mPreDraw);
            }
        } catch (Throwable ignored) {
        }
        mPreDraw = null;
    }

    private void syncRefAlpha() {
        View ref = mRefView;
        if (ref == null || mDead) {
            return;
        }
        float a = ref.isShown() ? effectiveAlpha(ref) : 0f;
        if (a > 1f) {
            a = 1f;
        }
        if (a < 0f) {
            a = 0f;
        }
        if (Math.abs(a - mRefAlpha) < 0.004f) {
            return;
        }
        if (mAlphaLog > 0) {
            mAlphaLog--;
            XposedBridge.log(TAG + " ref alpha " + mRefAlpha + " -> " + a);
        }
        mRefAlpha = a;
        mView.setAlpha(a);
        mTempView.setAlpha(a);
        if (mDot != null) {
            mDot.setAlpha(a);
        }
    }

    /** 透明度不会从父布局自动继承到子 view 的 getAlpha()，要自己把祖先链乘一遍。 */
    private float effectiveAlpha(View v) {
        float a = 1f;
        View c = v;
        int guard = 0;
        while (c != null && guard++ < 12) {
            a *= c.getAlpha();
            ViewParent p = c.getParent();
            if (p == mRoot || !(p instanceof View)) {
                break;
            }
            c = (View) p;
        }
        return a;
    }

    /** 一次性把状态栏视图树打出来，方便挑要移动的目标。 */
    private static void dumpTree(View v, int depth) {
        if (v == null || depth > 7) {
            return;
        }
        try {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < depth; i++) {
                sb.append('.');
            }
            String idName = "?";
            try {
                int id = v.getId();
                if (id != View.NO_ID) {
                    idName = v.getResources().getResourceName(id);
                }
            } catch (Throwable ignored) {
            }
            sb.append(v.getClass().getSimpleName()).append(" id=").append(idName)
                    .append(' ').append(v.getWidth()).append('x').append(v.getHeight())
                    .append(" vis=").append(v.getVisibility());
            XposedBridge.log(TAG + " tree " + sb);
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    dumpTree(g.getChildAt(i), depth + 1);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** 广播触发的一次性反射 dump：把胶囊对象里挂着的那条任务队列打出来。 */
    static void dumpNow() {
        PowerText cur = sInstance;
        if (cur != null) {
            cur.dumpCapsule();
        }
    }

    private void dumpCapsule() {
        try {
            View cap = mDotAnchor != null ? mDotAnchor : findCapsule(mRoot);
            if (cap == null) {
                XposedBridge.log(TAG + " dbg no capsule");
                return;
            }
            View p = cap;
            for (int i = 0; i < 4 && p != null; i++) {
                XposedBridge.log(TAG + " dbg view " + p.getClass().getName() + " "
                        + p.getWidth() + "x" + p.getHeight() + " vis=" + p.getVisibility());
                if (p instanceof android.view.ViewGroup) {
                    android.view.ViewGroup g = (android.view.ViewGroup) p;
                    for (int j = 0; j < g.getChildCount(); j++) {
                        View c = g.getChildAt(j);
                        XposedBridge.log(TAG + " dbg  child " + c.getClass().getSimpleName()
                                + " " + c.getWidth() + "x" + c.getHeight() + " vis=" + c.getVisibility());
                    }
                }
                shallow(cap, 1);
                shallow(p, 1);
                android.view.ViewParent vp = p.getParent();
                p = vp instanceof View ? (View) vp : null;
            }
            // 页容器（ViewPager2 / RecyclerView）里才是那条队列
            ViewGroup root = (ViewGroup) cap;
            java.util.List<View> all = new java.util.ArrayList<View>();
            gather(root, all, 0);
            for (View v : all) {
                String n = v.getClass().getName();
                if (n.contains("ViewPager") || n.contains("RecyclerView") || n.contains("CapsuleContainer")) {
                    XposedBridge.log(TAG + " dbg pager " + n + " " + v.getWidth() + "x" + v.getHeight());
                    shallow(v, 2);
                }
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " dbg fail " + t);
        }
    }

    private static void gather(View v, java.util.List<View> out, int depth) {
        if (v == null || depth > 8 || out.size() > 60) {
            return;
        }
        out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                gather(g.getChildAt(i), out, depth + 1);
            }
        }
    }

    /** 只打这个类自己声明的字段，跳过 android/androidx 的东西，避免刷屏。 */
    private void shallow(Object o, int maxDepth) {
        if (o == null) {
            return;
        }
        String cn = o.getClass().getName();
        if (cn.startsWith("android.") || cn.startsWith("androidx.") || cn.startsWith("java.")
                || cn.startsWith("kotlin.")) {
            return;
        }
        java.lang.reflect.Field[] fs = o.getClass().getDeclaredFields();
        for (java.lang.reflect.Field f : fs) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                continue;
            }
            try {
                f.setAccessible(true);
                Object v = f.get(o);
                String s;
                if (v == null) {
                    s = "null";
                } else if (v instanceof java.util.List) {
                    java.util.List<?> l = (java.util.List<?>) v;
                    StringBuilder sb = new StringBuilder("List[").append(l.size()).append("]");
                    for (int i = 0; i < Math.min(l.size(), 4); i++) {
                        Object e = l.get(i);
                        sb.append(" <").append(e == null ? "null" : e.getClass().getSimpleName()).append(">");
                    }
                    s = sb.toString();
                } else if (v instanceof View || v instanceof Number || v instanceof Boolean
                        || v instanceof CharSequence || v instanceof Enum) {
                    s = v instanceof View ? v.getClass().getSimpleName() : String.valueOf(v);
                } else {
                    s = v.getClass().getSimpleName();
                }
                XposedBridge.log(TAG + " dbg   " + o.getClass().getSimpleName() + "." + f.getName()
                        + " = " + s);
            } catch (Throwable ignored) {
            }
        }
    }

    private void dumpObj(Object o, int depth, int maxDepth, int level) {
        if (o == null || depth > maxDepth || level > 26) {
            return;
        }
        Class<?> c = o.getClass();
        int guard = 0;
        while (c != null && guard++ < 4) {
            java.lang.reflect.Field[] fs = c.getDeclaredFields();
            for (java.lang.reflect.Field f : fs) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                try {
                    f.setAccessible(true);
                    Object v = f.get(o);
                    String pad = "";
                    for (int i = 0; i < depth; i++) {
                        pad += ". ";
                    }
                    if (v instanceof java.util.List) {
                        java.util.List<?> l = (java.util.List<?>) v;
                        StringBuilder sb = new StringBuilder("List[").append(l.size()).append("]");
                        int n = Math.min(l.size(), 3);
                        for (int i = 0; i < n; i++) {
                            Object e = l.get(i);
                            sb.append(" ").append(e == null ? "null" : e.getClass().getSimpleName());
                        }
                        XposedBridge.log(TAG + " dbg " + pad + f.getName() + " = " + sb);
                        for (int i = 0; i < n; i++) {
                            dumpObj(l.get(i), depth + 1, maxDepth, level + 1);
                        }
                    } else if (v instanceof View || v instanceof Number || v instanceof Boolean
                            || v instanceof CharSequence) {
                        XposedBridge.log(TAG + " dbg " + pad + f.getName() + " = "
                                + (v instanceof View ? v.getClass().getSimpleName() : String.valueOf(v)));
                    } else if (v != null && !f.getType().isPrimitive()) {
                        XposedBridge.log(TAG + " dbg " + pad + f.getName() + " : "
                                + v.getClass().getSimpleName());
                        dumpObj(v, depth + 1, maxDepth, level + 1);
                    }
                } catch (Throwable ignored) {
                }
            }
            c = c.getSuperclass();
        }
    }

    static void detach(ViewGroup root) {
        PowerText cur = sInstance;
        if (cur != null && (root == null || cur.mRoot == root)) {
            cur.detach();
        }
    }

    private void start() {
        Config.setListener(new Runnable() {
            @Override
            public void run() {
                refreshNow();
            }
        });
        mThread = new HandlerThread("ufop-power");
        mThread.start();
        mBg = new Handler(mThread.getLooper());
        // 亮屏/息屏广播只在状态变化时才来；SystemUI 重启时屏幕可能一直是亮的，
        // 那样永远收不到 SCREEN_ON，字段停在默认值上就会一直按息屏节流跑，文字再也不出来。
        try {
            android.os.PowerManager pm = (android.os.PowerManager)
                    mCtx.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                mScreenOn = pm.isInteractive();
            }
            XposedBridge.log(TAG + " power screen init=" + mScreenOn);
        } catch (Throwable ignored) {
        }
        try {
            mRx = new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent i) {
                    String a = i == null ? null : i.getAction();
                    if (Intent.ACTION_SCREEN_OFF.equals(a)) {
                        mScreenOn = false;
                    } else if (Intent.ACTION_SCREEN_ON.equals(a)) {
                        mScreenOn = true;
                        refreshNow();
                    }
                }
            };
            IntentFilter f = new IntentFilter();
            f.addAction(Intent.ACTION_SCREEN_ON);
            f.addAction(Intent.ACTION_SCREEN_OFF);
            mCtx.registerReceiver(mRx, f);
        } catch (Throwable t) {
            XposedBridge.log(TAG + " power rx fail " + t);
        }
        disableClip();
        installAlphaBridge();
        if (DOT_DUMP) {
            mMain.postDelayed(new Runnable() {
                @Override
                public void run() {
                    XposedBridge.log(TAG + " dot dump later:");
                    dumpTree(mDotAnchor, 0);
                }
            }, 6000L);
        }
        Handler h = mBg;
        if (h != null) {
            h.post(this);
        }
    }

    private void detach() {
        mDead = true;
        removeAlphaBridge();
        if (sInstance == this) {
            sInstance = null;
        }
        Config.setListener(null);
        Handler h = mBg;
        if (h != null) {
            h.removeCallbacksAndMessages(null);
        }
        if (mThread != null) {
            try {
                mThread.quitSafely();
            } catch (Throwable ignored) {
            }
            mThread = null;
        }
        mBg = null;
        try {
            if (mRx != null) {
                mCtx.unregisterReceiver(mRx);
            }
        } catch (Throwable ignored) {
        }
        mRx = null;
        for (int i = 0; i < mClipHosts.size(); i++) {
            try {
                ViewGroup g = mClipHosts.get(i);
                g.setClipChildren(mClipChildren.get(i).booleanValue());
                g.setClipToPadding(mClipPadding.get(i).booleanValue());
            } catch (Throwable ignored) {
            }
        }
        mClipHosts.clear();
        mClipChildren.clear();
        mClipPadding.clear();
        applyAll(mClockHost, 0f, 0f);
        applyAll(mNotifView, 0f, 0f);
        applyAll(mBatteryView, 0f, 0f);
        applyAll(mSignalView, 0f, 0f);
        try {
            ViewParent p1 = mView.getParent();
            if (p1 instanceof ViewGroup) {
                ((ViewGroup) p1).removeView(mView);
            }
            ViewParent p2 = mTempView.getParent();
            if (p2 instanceof ViewGroup) {
                ((ViewGroup) p2).removeView(mTempView);
            }
            if (mDot != null) {
                ViewParent p3 = mDot.getParent();
                if (p3 instanceof ViewGroup) {
                    ((ViewGroup) p3).removeView(mDot);
                }
                mDot = null;
            }
        } catch (Throwable ignored) {
        }
        XposedBridge.log(TAG + " power detached");
    }

    /** 整条祖先链都不裁剪，文字才能被拖出原来那一小块。 */
    private void disableClip() {
        relaxClipFor(mView);
        relaxClipFor(mDot);
        relaxClipForAll(mClockHost);
        relaxClipForAll(mNotifView);
        relaxClipForAll(mBatteryView);
        relaxClipForAll(mSignalView);
    }

    private void relaxClipForAll(java.util.List<View> views) {
        if (views == null) {
            return;
        }
        for (int i = 0; i < views.size(); i++) {
            relaxClipFor(views.get(i));
        }
    }

    /**
     * 把一个 view 的祖先链全部改成不裁剪。
     * 状态栏右侧那几个图标本来就是贴着父容器右边缘摆的，父容器默认 clipChildren=true，
     * 一往右挪就整块被父容器裁掉——看起来就像被一层透明遮罩挡住。
     */
    private void relaxClipFor(View v) {
        if (v == null) {
            return;
        }
        try {
            ViewParent p = v.getParent();
            int depth = 0;
            while (p instanceof ViewGroup && depth < 8) {
                ViewGroup g = (ViewGroup) p;
                if (!mClipHosts.contains(g)) {
                    mClipHosts.add(g);
                    mClipChildren.add(Boolean.valueOf(g.getClipChildren()));
                    mClipPadding.add(Boolean.valueOf(g.getClipToPadding()));
                    g.setClipChildren(false);
                    g.setClipToPadding(false);
                    try {
                        g.setClipToOutline(false);
                    } catch (Throwable ignored) {
                    }
                }
                p = g.getParent();
                depth++;
            }
        } catch (Throwable ignored) {
        }
    }

    // ---------------- 刷新 ----------------

    /** 主线程：配置一变就立刻套用偏移并马上取一次数。 */
    private void refreshNow() {
        if (mDead) {
            return;
        }
        try {
            applyOffsets(Config.snapshot(mCtx));
        } catch (Throwable ignored) {
        }
        Handler h = mBg;
        if (h != null) {
            h.removeCallbacks(this);
            h.post(this);
        }
    }

    @Override
    public void run() {
        if (mDead) {
            return;
        }
        long delay = TICK_MS;
        try {
            if (!mScreenOn) {
                delay = TICK_IDLE_MS;
                if (mDbgLeft > 0) {
                    mDbgLeft--;
                    XposedBridge.log(TAG + " tick idle, screen off");
                }
            } else {
                Config.Snapshot cfg = Config.snapshot(mCtx);
                mMain.post(new Sync(cfg));
                if (!cfg.powerOn) {
                    mMain.post(mHide);
                } else {
                    Battery.Sample s = Battery.read(mCtx);
                    if (!s.source.equals(mLastSource) || mLogLeft > 0) {
                        mLogLeft--;
                        mLastSource = s.source;
                        XposedBridge.log(TAG + " power sample src=" + s.source
                                + " w=" + s.watts + " t=" + s.tempC
                                + " raw=" + s.rawCurrent + "/" + s.rawVoltage);
                    }
                    float watts = smooth(s.watts);
                    String text = formatWatts(watts);
                    String tempText = cfg.powerTemp ? formatTemp(s.tempC) : "";
                    // 阈值判定放在后台线程算好，主线程只负责照着上色。
                    // 功率带符号（放电为负），比的是绝对值，否则 -5W 永远不超标。
                    boolean powAlert = cfg.powerThr > 0f && Math.abs(watts) >= cfg.powerThr;
                    boolean tempAlert = cfg.tempThr > 0f && !Float.isNaN(s.tempC)
                            && s.tempC >= cfg.tempThr;
                    if (mDbgLeft > 0) {
                        mDbgLeft--;
                        XposedBridge.log(TAG + " tick on=" + cfg.powerOn + " txt='" + text
                                + "' temp='" + tempText + "' vis=" + mView.getVisibility()
                                + " thr=" + cfg.powerThr + "/" + cfg.tempThr
                                + " alert=" + powAlert + "/" + tempAlert
                                + " base=" + (mOverlay ? anchorX() : 0f));
                    }
                    if (text.length() == 0) {
                        mMain.post(mHide);
                        mPostedText = "";
                        mPostedTemp = "";
                        mSkipStreak = 0;
                    } else if (text.equals(mPostedText) && tempText.equals(mPostedTemp)
                            && powAlert == mPostedPowAlert && tempAlert == mPostedTempAlert
                            && mSkipStreak < 10) {
                        // 数字没变就别惊动主线程了。连续跳过 10 次强制刷一次，防止
                        // 明暗主题切换这类「文字没变但颜色变了」的情况一直不更新。
                        // 阈值状态变化必须单独算一次「变了」，否则跨越阈值后要等十来秒才变红。
                        mSkipStreak++;
                    } else {
                        mSkipStreak = 0;
                        mPostedText = text;
                        mPostedTemp = tempText;
                        mPostedPowAlert = powAlert;
                        mPostedTempAlert = tempAlert;
                        mMain.post(new Apply(text, tempText, cfg, powAlert, tempAlert));
                    }
                }
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " tick err " + t);
        }
        Handler h = mBg;
        if (h != null && !mDead) {
            h.postDelayed(this, delay);
        }
    }

    private String mPostedText = "";
    private String mPostedTemp = "";
    private boolean mPostedPowAlert;
    private boolean mPostedTempAlert;
    private int mSkipStreak;
    private int mDbgLeft = 3;

    private final class Sync implements Runnable {
        private final Config.Snapshot mCfg;

        Sync(Config.Snapshot cfg) {
            mCfg = cfg;
        }

        @Override
        public void run() {
            if (!mDead) {
                try {
                    applyOffsets(mCfg);
                } catch (Throwable t) {
                    XposedBridge.log(TAG + " sync err " + t);
                }
            }
        }
    }

    private final Runnable mHide = new Runnable() {
        @Override
        public void run() {
            if (mDead) {
                return;
            }
            if (mView.getVisibility() != View.GONE) {
                mView.setVisibility(View.GONE);
            }
            if (mTempView.getVisibility() != View.GONE) {
                mTempView.setVisibility(View.GONE);
            }
        }
    };

    private final class Apply implements Runnable {
        private final String mText;
        private final String mTempText;
        private final Config.Snapshot mCfg;
        private final boolean mPowAlert;
        private final boolean mTempAlert;

        Apply(String text, String tempText, Config.Snapshot cfg, boolean powAlert,
              boolean tempAlert) {
            mText = text;
            mTempText = tempText;
            mCfg = cfg;
            mPowAlert = powAlert;
            mTempAlert = tempAlert;
        }

        @Override
        public void run() {
            if (mDead) {
                return;
            }
            try {
                if (!mText.contentEquals(mView.getText())) {
                    mView.setText(mText);
                }
                if (!mTempText.contentEquals(mTempView.getText())) {
                    mTempView.setText(mTempText);
                }
                // 原色跟着时钟走（明暗主题会自动变），只有超阈值的那一个换成警告红，
                // 另一个保持原色——两个数字各有各的阈值，互不牵连。
                int color = mClock != null ? mClock.getCurrentTextColor() : 0xFFFFFFFF;
                mColor = color;
                int powColor = mPowAlert ? COLOR_ALERT : color;
                if (mView.getCurrentTextColor() != powColor) {
                    mView.setTextColor(powColor);
                }
                int tempColor = mTempAlert ? COLOR_ALERT : color;
                if (mTempView.getCurrentTextColor() != tempColor) {
                    mTempView.setTextColor(tempColor);
                }
                try {
                    applyOffsets(mCfg);
                } catch (Throwable t) {
                    XposedBridge.log(TAG + " offset err " + t);
                }
                if (mView.getVisibility() != View.VISIBLE) {
                    mView.setVisibility(View.VISIBLE);
                }
                int wantTemp = mTempText.length() > 0 ? View.VISIBLE : View.GONE;
                if (mTempView.getVisibility() != wantTemp) {
                    mTempView.setVisibility(wantTemp);
                }
            } catch (Throwable t) {
                XposedBridge.log(TAG + " apply err " + t);
            }
        }
    }

    private void applyOffsets(Config.Snapshot cfg) {
        if (cfg == null) {
            return;
        }
        mLastCfg = cfg;
        // 状态栏原生元素：时间 / 通知图标 / 电池 / 信号，各自独立偏移
        applyAll(mClockHost, cfg.clockDx, cfg.clockDy);
        applyAll(mNotifView, cfg.notifDx, cfg.notifDy);
        applyAll(mBatteryView, cfg.batteryDx, cfg.batteryDy);
        applyAll(mSignalView, cfg.signalDx, cfg.signalDy);

        float base = mOverlay ? anchorX() : 0f;
        float x = base + cfg.dx * mDensity;
        if (mView.getTranslationX() != x) {
            mView.setTranslationX(x);
        }
        float y = cfg.dy * mDensity;
        if (mView.getTranslationY() != y) {
            mView.setTranslationY(y);
        }

        // 温度有自己的一份基准（时钟右边固定距离），不再跟着功率走，
        // 否则调功率时两个数字一起动，等于只有一组位置。
        float tempBase = mOverlay ? anchorX() + DEFAULT_TEMP_GAP * mDensity : 0f;
        float tx = tempBase + cfg.tempDx * mDensity;
        if (mTempView.getTranslationX() != tx) {
            mTempView.setTranslationX(tx);
        }
        float ty = cfg.tempDy * mDensity;
        if (mTempView.getTranslationY() != ty) {
            mTempView.setTranslationY(ty);
        }
        if (DBG && mLogLeft > 0) {
            XposedBridge.log(TAG + " off base=" + base + " px=" + x + " tbase=" + tempBase
                    + " tx=" + tx + " w=" + mView.getWidth() + " tw=" + mTempView.getWidth());
        }
        syncDot(cfg);
    }

    /**
     * 小米超级岛式的小圆点：贴在流体云胶囊右边缘，直径跟胶囊同高。
     * 胶囊每次展开/收起/换位置都会动，所以这里也挂在 onPreDraw 里逐帧对位，
     * 但只在坐标变化超过半像素时才写，steady 状态下几乎不花钱。
     */
    private void syncDot(Config.Snapshot cfg) {
        View dot = mDot;
        if (dot == null) {
            return;
        }
        if (cfg == null) {
            cfg = mLastCfg;
        }
        if (cfg == null) {
            return;
        }
        if (!cfg.dotOn) {
            if (dot.getVisibility() != View.GONE) {
                dot.setVisibility(View.GONE);
            }
            return;
        }
        View cap = mDotAnchor;
        int rootW = mRoot.getWidth();
        // 挂载时插件可能还没建视图，那时会退回到铺满整条状态栏的外壳；一旦量到外壳尺寸就重新找一次。
        boolean shell = cap == null || cap.getWindowToken() == null
                || (rootW > 0 && cap.getWidth() >= rootW);
        if (shell) {
            View better = findCapsule(mRoot);
            if (better != null) {
                cap = better;
            }
            mDotAnchor = cap;
        }
        if (cap == null || !cap.isShown() || cap.getWidth() <= 0 || cap.getHeight() <= 0) {
            if (dot.getVisibility() != View.GONE) {
                dot.setVisibility(View.GONE);
            }
            return;
        }
        // CapsuleView 本身带上下留白，直接等高会比胶囊实心部分大一圈，按 0.8 缩一下正好。
        int size = Math.round(cap.getHeight() * 0.8f);
        int minSize = Math.round(10f * mDensity);
        if (size < minSize) {
            size = minSize;
        }
        if (size != mDotSize) {
            mDotSize = size;
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size, size);
            lp.gravity = Gravity.TOP | Gravity.START;
            dot.setLayoutParams(lp);
        }
        mRoot.getLocationOnScreen(mLoc);
        cap.getLocationOnScreen(mLoc2);
        float x = mLoc2[0] - mLoc[0] + cap.getWidth() + DOT_GAP_DP * mDensity + cfg.dotDx * mDensity;
        float y = mLoc2[1] - mLoc[1] + (cap.getHeight() - size) / 2f + cfg.dotDy * mDensity;
        if (Math.abs(dot.getTranslationX() - x) > 0.5f) {
            dot.setTranslationX(x);
        }
        if (Math.abs(dot.getTranslationY() - y) > 0.5f) {
            dot.setTranslationY(y);
        }
        float a = mRefAlpha;
        if (Math.abs(dot.getAlpha() - a) > 0.004f) {
            dot.setAlpha(a);
        }
        if (dot.getVisibility() != View.VISIBLE) {
            dot.setVisibility(View.VISIBLE);
            if (mDotLog > 0) {
                mDotLog--;
                XposedBridge.log(TAG + " dot on " + size + "px at " + x + "," + y
                        + " cap=" + cap.getWidth() + "x" + cap.getHeight());
            }
        }
    }

    private int mDotLog = 5;

    private void applyAll(java.util.List<View> list, float dxDp, float dyDp) {
        if (list == null || list.isEmpty()) {
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            applyOne(list.get(i), dxDp, dyDp);
        }
    }

    private void applyOne(View v, float dxDp, float dyDp) {
        if (v == null) {
            return;
        }
        try {
            float x = dxDp * mDensity;
            float y = dyDp * mDensity;
            if (v.getTranslationX() != x) {
                v.setTranslationX(x);
            }
            if (v.getTranslationY() != y) {
                v.setTranslationY(y);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 视图未平移时的左边，换算到状态栏根布局坐标系里。 */
    private float rawLeft(View v) {
        float x = 0f;
        View c = v;
        int guard = 0;
        while (c != null && c != mRoot && guard++ < 20) {
            x += c.getLeft();
            ViewParent p = c.getParent();
            if (p instanceof ViewGroup) {
                x -= ((ViewGroup) p).getScrollX();
            }
            c = p instanceof View ? (View) p : null;
        }
        return x;
    }

    /** 文字默认该出现的横坐标：时钟（或它的占位槽）右边，换成当前窗口内的像素。 */
    private float anchorX() {
        View ref = mAnchor;
        float left = ref != null && ref.getWidth() > 0 ? rawLeft(ref) : -1f;
        if (left < 0f && mClock != null && mClock.getWidth() > 0) {
            ref = mClock;
            left = rawLeft(ref);
        }
        int rootW = mRoot != null ? mRoot.getWidth() : 0;
        // 锁屏上状态栏的时钟是藏起来的，那个占位槽会被挤到屏幕右半边去，
        // 照它算基准会把功耗文字糊到电池和信号上，所以就退回贴左边的默认位置。
        if (left >= 0f && (rootW <= 0 || left < rootW * 0.5f)) {
            return left + ref.getWidth() + 6f * mDensity;
        }
        return 8f * mDensity;
    }

    /** 取最近三次的平均，压一下 sysfs 电流的抖动。 */
    private float smooth(float w) {
        if (Float.isNaN(w)) {
            return w;
        }
        mHist[mHistIdx] = w;
        mHistIdx = (mHistIdx + 1) % mHist.length;
        if (mHistCount < mHist.length) {
            mHistCount++;
        }
        float sum = 0f;
        for (int i = 0; i < mHistCount; i++) {
            sum += mHist[i];
        }
        return sum / mHistCount;
    }

    private static String formatWatts(float watts) {
        if (Float.isNaN(watts)) {
            return "";
        }
        float w = watts;
        if (Math.abs(w) < 0.05f) {
            w = 0f;
        }
        return String.format(Locale.US, "%.1f W", Float.valueOf(w));
    }

    private static String formatTemp(float tempC) {
        if (Float.isNaN(tempC)) {
            return "";
        }
        return String.format(Locale.US, "%.1f℃", Float.valueOf(tempC));
    }
}