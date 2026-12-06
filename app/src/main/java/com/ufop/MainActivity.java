package com.ufop;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 1.22.0：界面照 LSPosed 管理器重做——底部三个页签（概览 / 功能 / 关于），
 * 概览放总开关和运行状态，「关于」里搬来「主题与语言」「备份与恢复」两个子页。
 */
public class MainActivity extends Activity {

    private static final String GITHUB = "https://github.com/lxy286/uf-op";
    private static final int REQ_EXPORT = 11;
    private static final int REQ_IMPORT = 12;

    /** 换主题 / 换语言会 recreate()，用它记住当前页签。 */
    private static int sLastTab = 0;

    private static final int TAB_OVERVIEW = 0;
    private static final int TAB_FEATURES = 1;
    private static final int TAB_ABOUT = 2;

    private static final int MIN_X = -260;
    private static final int MAX_X = 300;
    private static final int MIN_Y = -16;
    private static final int MAX_Y = 10;

    private static final String[] ELEM_KEYS = {"clock", "notif", "battery", "signal", "power", "temp", "dot"};

    private FrameLayout mContent;
    private final List<LinearLayout> mTabViews = new ArrayList<LinearLayout>();
    private final List<Glyph> mTabGlyphs = new ArrayList<Glyph>();
    private final List<TextView> mTabTexts = new ArrayList<TextView>();
    private int mTab = TAB_OVERVIEW;
    private int mSub = -1;

    // ---------------- 概览页 ----------------
    private View mDot;
    private TextView mStateTitle;
    private TextView mStateSub;
    private TextView mRowVersion;
    private TextView mRowHeart;
    private TextView mRowScope;
    private TextView mRowCount;

    // ---------------- 功能页 ----------------
    private CouiSwitch mSwitch;
    private boolean mBinding;
    private String mElem = "power";
    private Slider mSX;
    private Slider mSY;
    private final java.util.HashMap<String, TextView> mChipViews =
            new java.util.HashMap<String, TextView>();
    private long mLastCommit;
    private long mLastThrCommit;

    private static final class Slider {
        PositionBar bar;
        TextView value;
    }

    private static final class Pg {
        ScrollView scroll;
        LinearLayout body;
    }

    private interface BoolSink {
        void accept(boolean value);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Theme.load(this);
        getWindow().setStatusBarColor(Theme.BG);
        getWindow().setNavigationBarColor(Theme.BG);
        setContentView(buildRoot());
        applyBarIcons();
        showTab(sLastTab);
    }

    @Override
    public void onBackPressed() {
        if (mSub >= 0) {
            showTab(mTab);
            return;
        }
        if (mTab != TAB_OVERVIEW) {
            showTab(TAB_OVERVIEW);
            return;
        }
        super.onBackPressed();
    }

    private void applyBarIcons() {
        final View decor = getWindow().getDecorView();
        decor.post(new Runnable() {
            @Override
            public void run() {
                try {
                    int light = Theme.dark
                            ? 0
                            : (WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        WindowInsetsController c = decor.getWindowInsetsController();
                        if (c != null) {
                            c.setSystemBarsAppearance(light,
                                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
                        }
                    } else {
                        decor.setSystemUiVisibility(Theme.dark ? 0 : 0x2000 | 0x10);
                    }
                } catch (Throwable ignored) {
                }
            }
        });
    }

    // ================= 骨架 =================

    private View buildRoot() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.BG);

        mContent = new FrameLayout(this);
        root.addView(mContent, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout barWrap = new LinearLayout(this);
        barWrap.setOrientation(LinearLayout.VERTICAL);
        barWrap.setBackgroundColor(Theme.CARD);

        View line = new View(this);
        line.setBackgroundColor(Theme.DIVIDER);
        barWrap.addView(line, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.4f))));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(4), 0, dp(4) + navBarHeight());
        row.addView(tabItem(TAB_OVERVIEW, Glyph.OVERVIEW, Theme.s("概览", "Overview")));
        row.addView(tabItem(TAB_FEATURES, Glyph.FEATURES, Theme.s("功能", "Features")));
        row.addView(tabItem(TAB_ABOUT, Glyph.ABOUT, Theme.s("关于", "About")));
        barWrap.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(barWrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return root;
    }

    private View tabItem(final int idx, int kind, String label) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setPadding(0, dp(7), 0, dp(3));
        item.setClickable(true);

        Glyph g = new Glyph(this).kind(kind).color(Theme.SUB);
        item.addView(g, new LinearLayout.LayoutParams(dp(23), dp(23)));

        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(Theme.SUB);
        t.setTextSize(11f);
        t.setIncludeFontPadding(false);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.topMargin = dp(3);
        item.addView(t, tl);

        item.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showTab(idx);
            }
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        item.setLayoutParams(lp);
        mTabViews.add(item);
        mTabGlyphs.add(g);
        mTabTexts.add(t);
        return item;
    }

    private void syncTabs() {
        for (int i = 0; i < mTabViews.size(); i++) {
            boolean on = i == mTab && mSub < 0;
            mTabGlyphs.get(i).color(on ? Theme.ACCENT : Theme.SUB);
            mTabTexts.get(i).setTextColor(on ? Theme.ACCENT : Theme.SUB);
            mTabTexts.get(i).setTypeface(Typeface.create(Typeface.DEFAULT,
                    on ? Typeface.BOLD : Typeface.NORMAL));
        }
    }

    private void showTab(int tab) {
        mTab = tab;
        sLastTab = tab;
        mSub = -1;
        View page;
        if (tab == TAB_FEATURES) {
            page = buildFeatures();
        } else if (tab == TAB_ABOUT) {
            page = buildAbout();
        } else {
            page = buildOverview();
        }
        mContent.removeAllViews();
        mContent.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        syncTabs();
        if (tab == TAB_OVERVIEW) {
            refreshStatus();
        }
    }

    private void showSub(int sub) {
        mSub = sub;
        View page = sub == 0 ? buildThemePage() : buildBackupPage();
        mContent.removeAllViews();
        mContent.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        syncTabs();
    }

    private Pg newPage(String title, String sub, boolean back) {
        Pg p = new Pg();
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Theme.BG);
        sv.setFillViewport(true);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18), statusBarHeight() + dp(back ? 14 : 26), dp(18), dp(30));
        sv.addView(body, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (back) {
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            Glyph g = new Glyph(this).kind(Glyph.BACK).color(Theme.TITLE);
            g.setClickable(true);
            g.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showTab(mTab);
                }
            });
            LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(22), dp(22));
            gl.rightMargin = dp(10);
            head.addView(g, gl);

            TextView t = new TextView(this);
            t.setText(title);
            t.setTextColor(Theme.TITLE);
            t.setTextSize(22f);
            t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            t.setIncludeFontPadding(false);
            head.addView(t);
            body.addView(head);
        } else {
            TextView t = new TextView(this);
            t.setText(title);
            t.setTextColor(Theme.TITLE);
            t.setTextSize(31f);
            t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            t.setIncludeFontPadding(false);
            body.addView(t);
        }

        if (sub != null && sub.length() > 0) {
            TextView s = new TextView(this);
            s.setText(sub);
            s.setTextColor(Theme.SUB);
            s.setTextSize(13f);
            s.setIncludeFontPadding(false);
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sl.topMargin = dp(7);
            body.addView(s, sl);
        }

        p.scroll = sv;
        p.body = body;
        return p;
    }

    // ================= 概览 =================

    private View buildOverview() {
        Pg p = newPage(Theme.s("概览", "Overview"),
                "uf-op · v" + Status.VERSION + Theme.s(" · 流体云与状态栏", " · capsule & status bar"),
                false);

        LinearLayout card = card(p.body, dp(16));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        mDot = new View(this);
        mDot.setBackground(oval(0xFF8E8E93));
        head.addView(mDot, new LinearLayout.LayoutParams(dp(10), dp(10)));

        mStateTitle = new TextView(this);
        mStateTitle.setText(Theme.s("检测中…", "Checking…"));
        mStateTitle.setTextColor(Theme.TITLE);
        mStateTitle.setTextSize(20f);
        mStateTitle.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        mStateTitle.setIncludeFontPadding(false);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.leftMargin = dp(10);
        head.addView(mStateTitle, tl);
        card.addView(head);

        mStateSub = new TextView(this);
        mStateSub.setText(Theme.s("正在向系统界面确认模块是否已注入…",
                "Asking SystemUI whether the module is injected…"));
        mStateSub.setTextColor(Theme.SUB);
        mStateSub.setTextSize(14f);
        mStateSub.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.topMargin = dp(8);
        card.addView(mStateSub, sl);

        card.addView(divider(dp(16), dp(12)));

        mRowVersion = infoRow(card, Theme.s("模块版本", "Module version"), "v" + Status.VERSION);
        mRowHeart = infoRow(card, Theme.s("上次响应", "Last reply"), "—");
        mRowScope = infoRow(card, Theme.s("作用域", "Scope"), "com.android.systemui");
        mRowCount = infoRow(card, Theme.s("已启用功能", "Enabled"), "0 / 4");

        TextView again = actionLink(Theme.s("重新检测", "Check again"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                refreshStatus();
            }
        });
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        al.topMargin = dp(10);
        card.addView(again, al);

        // 总开关
        final boolean any = Config.readForUi(this) || Config.readPowerOn(this)
                || Config.readPowerTemp(this) || Config.readDotOn(this);
        switchRow(p.body, Theme.s("启用模块", "Enable module"),
                Theme.s("一键开关全部功能：隐藏胶囊弧线、状态栏功率、电池温度、超级岛小圆点。"
                                + "位置和阈值不会被改动。",
                        "One switch for everything: capsule arcs, power text, battery temperature "
                                + "and the dot. Your offsets and thresholds stay as they are."),
                any, new BoolSink() {
                    @Override
                    public void accept(boolean v) {
                        Config.writeForUi(MainActivity.this, v);
                        Config.setPowerOn(MainActivity.this, v);
                        Config.setPowerTemp(MainActivity.this, v);
                        Config.setDotOn(MainActivity.this, v);
                        refreshStatus();
                    }
                });

        p.body.addView(hint(Theme.s(
                "「正常运行」的意思是这个模块已经挂进系统界面进程，改动会立刻生效，不需要重启系统界面。",
                "“Running” means the hook is alive inside SystemUI, so changes apply instantly "
                        + "without restarting SystemUI.")));

        return p.scroll;
    }

    private void refreshStatus() {
        if (mStateTitle == null || mDot == null) {
            return;
        }
        mStateTitle.setText(Theme.s("检测中…", "Checking…"));
        mDot.setBackground(oval(0xFF8E8E93));
        try {
            sendBroadcast(new Intent(Config.ACTION).setPackage("com.android.systemui"));
        } catch (Throwable ignored) {
        }
        if (mContent != null) {
            mContent.postDelayed(new Runnable() {
                @Override
                public void run() {
                    applyStatus();
                }
            }, 900);
        }
    }

    private void applyStatus() {
        if (mStateTitle == null) {
            return;
        }
        long t = Status.time(this);
        long age = t <= 0 ? -1 : Math.max(0, System.currentTimeMillis() - t);
        String ver = Status.version(this);

        if (age >= 0 && age < 15000L) {
            mDot.setBackground(oval(Theme.OK));
            mStateTitle.setText(Theme.s("运行正常", "Running"));
            mStateTitle.setTextColor(Theme.OK);
            mStateSub.setText(Theme.s("模块已注入系统界面，下面的改动都会立刻生效。",
                    "The hook is live in SystemUI; every change applies immediately."));
        } else if (age >= 0 && age < 180000L) {
            mDot.setBackground(oval(0xFFE5A50A));
            mStateTitle.setText(Theme.s("响应变慢", "Slow response"));
            mStateTitle.setTextColor(0xFFE5A50A);
            mStateSub.setText(Theme.s("刚才还通过，这次没回音——可能系统界面刚重启过，稍等一下。",
                    "It answered before but not now; SystemUI may have just restarted."));
        } else {
            mDot.setBackground(oval(Theme.ALERT));
            mStateTitle.setText(Theme.s("未注入", "Not injected"));
            mStateTitle.setTextColor(Theme.ALERT);
            mStateSub.setText(Theme.s("没收到系统界面的回音。去 LSPosed 里确认模块已启用、"
                            + "作用域勾了 com.android.systemui，然后重启一次系统界面。",
                    "No reply from SystemUI. Check in LSPosed that the module is enabled and scoped "
                            + "to com.android.systemui, then restart SystemUI."));
        }

        mRowHeart.setText(ageText(age));
        String shown = (ver == null || ver.length() == 0) ? "—" : "v" + ver;
        if (!("v" + Status.VERSION).equals(shown)) {
            mRowVersion.setText("v" + Status.VERSION + "  "
                    + Theme.s("(进程里是 " + shown + ")", "(running " + shown + ")"));
        }
        int on = 0;
        if (Config.readForUi(this)) {
            on++;
        }
        if (Config.readPowerOn(this)) {
            on++;
        }
        if (Config.readPowerTemp(this)) {
            on++;
        }
        if (Config.readDotOn(this)) {
            on++;
        }
        mRowCount.setText(on + " / 4");
    }

    private String ageText(long age) {
        if (age < 0) {
            return Theme.s("没有记录", "never");
        }
        if (age < 3000L) {
            return Theme.s("刚刚", "just now");
        }
        if (age < 60000L) {
            return Theme.s((age / 1000L) + " 秒前", (age / 1000L) + "s ago");
        }
        if (age < 3600000L) {
            return Theme.s((age / 60000L) + " 分钟前", (age / 60000L) + "min ago");
        }
        return Theme.s("很久以前", "long ago");
    }

    // ================= 功能 =================

    private View buildFeatures() {
        Pg p = newPage(Theme.s("功能", "Features"), null, false);
        LinearLayout root = p.body;

        root.addView(sectionLabel(Theme.s("流体云", "Capsule")), marginParams(dp(22), dp(8)));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(roundRect(Theme.CARD, dp(24)));
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        card.setClickable(true);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView rowTitle = new TextView(this);
        rowTitle.setText(Theme.s("隐藏两条胶囊弧线", "Hide the capsule arcs"));
        rowTitle.setTextColor(Theme.TITLE);
        rowTitle.setTextSize(18f);
        rowTitle.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        rowTitle.setIncludeFontPadding(false);

        TextView rowSub = new TextView(this);
        rowSub.setText(Theme.s("开启后，前摄左右两侧那两条胶囊弧线不再绘制：收起成圆点时不画，"
                        + "展开成长卡片时也不画——包括搭配 Color lyric 显示歌词的展开态。",
                "Stops drawing the two arcs around the punch-hole, both collapsed and expanded "
                        + "(including the Color lyric expanded state)."));
        rowSub.setTextColor(Theme.SUB);
        rowSub.setTextSize(13f);
        rowSub.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams rowSubLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowSubLp.topMargin = dp(6);
        texts.addView(rowTitle);
        texts.addView(rowSub, rowSubLp);

        mSwitch = new CouiSwitch(this);
        LinearLayout.LayoutParams switchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        switchLp.leftMargin = dp(14);

        card.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(mSwitch, switchLp);
        root.addView(card);

        bindSavedValue();
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mBinding) {
                    return;
                }
                applyValue(!mSwitch.isChecked());
            }
        });
        mSwitch.setOnCheckedChangeListener(new CouiSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CouiSwitch view, boolean checked) {
                applyValue(checked);
            }
        });

        root.addView(sectionLabel(Theme.s("状态栏", "Status bar")), marginParams(dp(26), dp(8)));

        switchRow(root, Theme.s("实时功耗", "Live power"),
                Theme.s("在状态栏时钟旁边显示电池功率，充电为正、放电为负，约 1.2 秒刷新一次。"
                        + "数据取自系统电池接口，不需要 root。",
                        "Shows battery power next to the clock; positive while charging. "
                                + "Read from the battery service, no root needed."),
                Config.readPowerOn(this), new BoolSink() {
                    @Override
                    public void accept(boolean v) {
                        Config.setPowerOn(MainActivity.this, v);
                    }
                });

        switchRow(root, Theme.s("显示电池温度", "Battery temperature"),
                Theme.s("跟在功率后面显示电池温度，例如「-1.0 W 37.7℃」。",
                        "Appends the battery temperature: “-1.0 W 37.7℃”."),
                Config.readPowerTemp(this), new BoolSink() {
                    @Override
                    public void accept(boolean v) {
                        Config.setPowerTemp(MainActivity.this, v);
                    }
                });

        switchRow(root, Theme.s("超级岛小圆点", "Super-island dot"),
                Theme.s("在流体云胶囊右侧补一个小圆点，凑成小米超级岛那种「一长一圆」的观感。"
                                + "只在流体云出现时显示，位置在下面「位置微调」里单独拖。",
                        "Draws a round dot to the right of the capsule, like Xiaomi's super island. "
                                + "Visible only while the capsule is; fine-tune its offset below."),
                Config.readDotOn(this), new BoolSink() {
                    @Override
                    public void accept(boolean v) {
                        Config.setDotOn(MainActivity.this, v);
                    }
                });

        root.addView(buildThresholdCard(), marginParams(dp(12), 0));
        root.addView(buildPositionCard(), marginParams(dp(12), 0));

        root.addView(hint(Theme.s(
                "时间、通知图标、电池、信号是状态栏原生元素，功率、温度是模块自己画的文字，"
                        + "小圆点也是模块补的——七者各存偏移、互不牵连。改错了点「重置当前」或「全部重置」。",
                "Clock, notifications, battery and signal are native views; power, temperature and "
                        + "the dot are drawn by this module. All seven keep separate offsets.")));
        return p.scroll;
    }

    private void bindSavedValue() {
        mBinding = true;
        mSwitch.setChecked(Config.readForUi(this), false);
        mBinding = false;
    }

    private void applyValue(boolean value) {
        Config.writeForUi(this, value);
        mBinding = true;
        mSwitch.setChecked(value);
        mBinding = false;
    }

    /** 超阈值变红：功率、温度各一个阈值，0 表示不启用。 */
    private View buildThresholdCard() {
        LinearLayout card = cardVertical(dp(18), dp(14));

        TextView t = new TextView(this);
        t.setText(Theme.s("超阈值变红", "Turn red over threshold"));
        t.setTextColor(Theme.TITLE);
        t.setTextSize(18f);
        t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        t.setIncludeFontPadding(false);

        TextView d = new TextView(this);
        d.setText(Theme.s("数值爬过阈值就把那个数字标红，另一个不受影响。功率按绝对值算——放电是负数，"
                        + "-5.0 W 同样算 5.0 W 超标；温度直接比数值。滑到最左（关闭）即恢复系统字色。",
                "The number turns red once it crosses its threshold. Power compares the absolute "
                        + "value; temperature compares the reading. Slide fully left to disable."));
        d.setTextColor(Theme.SUB);
        d.setTextSize(13f);
        d.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = dp(6);
        card.addView(t);
        card.addView(d, dLp);

        int powThr = Math.round(Config.readPowerThr(this) * 10f);
        int tempThr = Math.round(Config.readTempThr(this) * 10f);
        buildThrSlider(card, Theme.s("功率阈值", "Power threshold"), 0, 200, powThr, true);
        buildThrSlider(card, Theme.s("温度阈值", "Temperature threshold"), 0, 800, tempThr, false);

        TextView hint = new TextView(this);
        hint.setText(Theme.s("范围：功率 0～20.0 W、温度 0～80.0 ℃，精度 0.1。拖动时状态栏立刻重算颜色。",
                "Power 0–20.0 W, temperature 0–80.0 ℃, step 0.1. The status bar recolors as you drag."));
        hint.setTextColor(Theme.HINT);
        hint.setTextSize(12f);
        hint.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = dp(13);
        card.addView(hint, hintLp);
        return card;
    }

    private void buildThrSlider(LinearLayout parent, String label, int min, int max, int value,
                                final boolean power) {
        final Slider s = new Slider();
        s.value = buildBarRow(parent, label, dp(15));
        s.bar = new PositionBar(this);
        s.bar.configure(min, max, value);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(32));
        lp.topMargin = dp(2);
        parent.addView(s.bar, lp);
        s.value.setText(thrText(power, value));
        s.bar.setListener(new PositionBar.Listener() {
            @Override
            public void onChanged(int v, boolean finished) {
                s.value.setText(thrText(power, v));
                long now = android.os.SystemClock.uptimeMillis();
                if (!finished && now - mLastThrCommit < 50) {
                    return;
                }
                mLastThrCommit = now;
                if (power) {
                    Config.setPowerThr(MainActivity.this, v / 10f);
                } else {
                    Config.setTempThr(MainActivity.this, v / 10f);
                }
            }
        });
    }

    private String thrText(boolean power, int raw) {
        if (raw <= 0) {
            return Theme.s("关闭", "off");
        }
        return power ? String.format(Locale.US, "%.1f W", Float.valueOf(raw / 10f))
                : String.format(Locale.US, "%.1f℃", Float.valueOf(raw / 10f));
    }

    private View buildPositionCard() {
        LinearLayout card = cardVertical(dp(18), dp(16));

        TextView t = new TextView(this);
        t.setText(Theme.s("位置微调", "Fine position"));
        t.setTextColor(Theme.TITLE);
        t.setTextSize(18f);
        t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        t.setIncludeFontPadding(false);

        TextView d = new TextView(this);
        d.setText(Theme.s("先选一个元素，再用下面两条滑杆调左右、上下。拖动时状态栏里立刻跟着动，"
                        + "不用重启系统界面；每个元素各存各的偏移。",
                "Pick an element, then drag the two sliders. The status bar follows live and every "
                        + "element keeps its own offset."));
        d.setTextColor(Theme.SUB);
        d.setTextSize(13f);
        d.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = dp(6);
        card.addView(t);
        card.addView(d, dLp);

        mChipViews.clear();
        LinearLayout selector = new LinearLayout(this);
        selector.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = null;
        for (int i = 0; i < ELEM_KEYS.length; i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rowLp.topMargin = i == 0 ? dp(16) : dp(7);
                selector.addView(row, rowLp);
            }
            TextView chip = buildChip(ELEM_KEYS[i]);
            LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            chipLp.leftMargin = dp(4);
            chipLp.rightMargin = dp(4);
            row.addView(chip, chipLp);
        }
        int rest = ELEM_KEYS.length % 3;
        if (rest != 0 && row != null) {
            for (int i = rest; i < 3; i++) {
                row.addView(new View(this), new LinearLayout.LayoutParams(0, dp(1), 1f));
            }
        }
        card.addView(selector, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mSY = buildSlider(card, Theme.s("上下", "Vertical"), MIN_Y, MAX_Y, 0, true);
        mSX = buildSlider(card, Theme.s("左右", "Horizontal"), MIN_X, MAX_X, 0, false);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actLp.topMargin = dp(6);

        TextView resetOne = actionLink(Theme.s("重置当前", "Reset this"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Config.setOffset(MainActivity.this, mElem, 0f, 0f);
                loadOffsets(mElem);
            }
        });
        TextView resetAll = actionLink(Theme.s("全部重置", "Reset all"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                for (String key : ELEM_KEYS) {
                    Config.setOffset(MainActivity.this, key, 0f, 0f);
                }
                loadOffsets(mElem);
            }
        });
        LinearLayout.LayoutParams oneLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        oneLp.rightMargin = dp(20);
        actions.addView(resetOne, oneLp);
        actions.addView(resetAll);

        card.addView(actions, actLp);

        TextView hint = new TextView(this);
        hint.setText(Theme.s("左右 -260…+300 dp；上下只有 -16…+10 dp，因为各元素都在状态栏那个窗口里，"
                        + "越过窗口下沿会被窗口本身裁掉。",
                "Horizontal -260…+300 dp; vertical only -16…+10 dp, since everything lives inside "
                        + "the status bar window."));
        hint.setTextColor(Theme.HINT);
        hint.setTextSize(12f);
        hint.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = dp(10);
        card.addView(hint, hintLp);

        selectElem("power");
        return card;
    }

    private TextView buildChip(final String key) {
        final TextView chip = new TextView(this);
        chip.setText(elemLabel(key));
        chip.setTextSize(13f);
        chip.setGravity(Gravity.CENTER);
        chip.setIncludeFontPadding(false);
        chip.setPadding(0, dp(9), 0, dp(9));
        chip.setClickable(true);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectElem(key);
            }
        });
        mChipViews.put(key, chip);
        styleChip(chip, false);
        return chip;
    }

    private String elemLabel(String key) {
        if ("clock".equals(key)) {
            return Theme.s("时间", "Clock");
        }
        if ("notif".equals(key)) {
            return Theme.s("通知", "Notif");
        }
        if ("battery".equals(key)) {
            return Theme.s("电池", "Battery");
        }
        if ("signal".equals(key)) {
            return Theme.s("信号", "Signal");
        }
        if ("power".equals(key)) {
            return Theme.s("功率", "Power");
        }
        if ("temp".equals(key)) {
            return Theme.s("温度", "Temp");
        }
        return Theme.s("小圆点", "Dot");
    }

    private void styleChip(TextView chip, boolean selected) {
        chip.setBackground(roundRect(selected ? Theme.ACCENT : Theme.CARD2, dp(18)));
        chip.setTextColor(selected ? 0xFFFFFFFF : Theme.TITLE);
        chip.setTypeface(Typeface.create(Typeface.DEFAULT,
                selected ? Typeface.BOLD : Typeface.NORMAL));
    }

    private void selectElem(String key) {
        mElem = key;
        for (String k : ELEM_KEYS) {
            TextView chip = mChipViews.get(k);
            if (chip != null) {
                styleChip(chip, k.equals(key));
            }
        }
        loadOffsets(key);
    }

    private void loadOffsets(String key) {
        int dx = Math.round(Config.readOffset(this, key, true));
        int dy = Math.round(Config.readOffset(this, key, false));
        mSX.bar.setValue(dx);
        mSY.bar.setValue(dy);
        mSX.value.setText(String.format(Locale.US, "%+d dp", Integer.valueOf(dx)));
        mSY.value.setText(String.format(Locale.US, "%+d dp", Integer.valueOf(dy)));
    }

    private Slider buildSlider(LinearLayout parent, String label, int min, int max, int value,
                               final boolean yAxis) {
        final Slider s = new Slider();
        s.value = buildBarRow(parent, label, dp(12));
        s.bar = new PositionBar(this);
        s.bar.configure(min, max, value);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(32));
        lp.topMargin = dp(2);
        parent.addView(s.bar, lp);
        s.value.setText(String.format(Locale.US, "%+d dp", Integer.valueOf(value)));
        s.bar.setListener(new PositionBar.Listener() {
            @Override
            public void onChanged(int v, boolean finished) {
                s.value.setText(String.format(Locale.US, "%+d dp", Integer.valueOf(v)));
                commit(finished);
            }
        });
        return s;
    }

    private TextView buildBarRow(LinearLayout parent, String label, int topMargin) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = topMargin;

        TextView name = new TextView(this);
        name.setText(label);
        name.setTextColor(Theme.TITLE);
        name.setTextSize(14f);
        name.setIncludeFontPadding(false);

        TextView value = new TextView(this);
        value.setTextColor(Theme.SUB);
        value.setTextSize(14f);
        value.setGravity(Gravity.END);
        value.setIncludeFontPadding(false);

        row.addView(name, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(value, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        parent.addView(row, rowLp);
        return value;
    }

    private void commit(boolean finished) {
        long now = android.os.SystemClock.uptimeMillis();
        if (!finished && now - mLastCommit < 50) {
            return;
        }
        mLastCommit = now;
        Config.setOffset(this, mElem, mSX.bar.getValue(), mSY.bar.getValue());
    }

    // ================= 关于 =================

    private View buildAbout() {
        Pg p = newPage(Theme.s("关于", "About"), "uf-op", false);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(0, dp(22), 0, dp(6));

        ImageView icon = new ImageView(this);
        try {
            icon.setImageDrawable(getPackageManager().getApplicationIcon(getPackageName()));
        } catch (Throwable ignored) {
        }
        head.addView(icon, new LinearLayout.LayoutParams(dp(54), dp(54)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLp.leftMargin = dp(14);

        TextView name = new TextView(this);
        name.setText("uf-op");
        name.setTextColor(Theme.TITLE);
        name.setTextSize(19f);
        name.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        name.setIncludeFontPadding(false);

        TextView desc = new TextView(this);
        desc.setText(Theme.s("流体云胶囊弧线 · 状态栏功耗 · 超级岛小圆点",
                "Capsule arcs · status bar power · super-island dot"));
        desc.setTextColor(Theme.SUB);
        desc.setTextSize(13f);
        desc.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descLp.topMargin = dp(5);
        col.addView(name);
        col.addView(desc, descLp);
        head.addView(col, colLp);
        p.body.addView(head);

        p.body.addView(navRow(Theme.s("GitHub 项目", "GitHub repository"),
                "lxy286/uf-op" + Theme.s(" · 源码与更新", " · source & releases"),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openGithub();
                    }
                }), marginParams(dp(14), 0));

        p.body.addView(navRow(Theme.s("主题与语言", "Theme & language"),
                themeSummary(),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showSub(0);
                    }
                }), marginParams(dp(10), 0));

        p.body.addView(navRow(Theme.s("备份与恢复", "Backup & restore"),
                Theme.s("导出或导入全部开关、阈值与位置",
                        "Export or import every switch, threshold and offset"),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showSub(1);
                    }
                }), marginParams(dp(10), 0));

        p.body.addView(hint(Theme.s("版本 v" + Status.VERSION + " · 仅供自用，改动即时生效。",
                "Version v" + Status.VERSION + " · personal use, applies immediately.")));
        return p.scroll;
    }

    private void openGithub() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB)));
        } catch (Throwable t) {
            Toast.makeText(this, GITHUB, Toast.LENGTH_LONG).show();
        }
    }

    private String themeSummary() {
        String t;
        int v = Theme.getTheme(this);
        if (v == Theme.THEME_LIGHT) {
            t = Theme.s("浅色", "Light");
        } else if (v == Theme.THEME_DARK) {
            t = Theme.s("深色", "Dark");
        } else {
            t = Theme.s("跟随系统", "Follow system");
        }
        int l = Theme.getLang(this);
        String lang;
        if (l == Theme.LANG_ZH) {
            lang = "简体中文";
        } else if (l == Theme.LANG_EN) {
            lang = "English";
        } else {
            lang = Theme.s("跟随系统", "Follow system");
        }
        return t + " · " + lang;
    }

    private View buildThemePage() {
        Pg p = newPage(Theme.s("主题与语言", "Theme & language"), null, true);

        p.body.addView(sectionLabel(Theme.s("主题", "Theme")), marginParams(dp(20), dp(8)));
        final int theme = Theme.getTheme(this);
        p.body.addView(optionRow(Theme.s("跟随系统", "Follow system"),
                theme == Theme.THEME_SYSTEM, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Theme.setTheme(MainActivity.this, Theme.THEME_SYSTEM);
                        recreate();
                    }
                }), marginParams(dp(0), dp(8)));
        p.body.addView(optionRow(Theme.s("浅色", "Light"),
                theme == Theme.THEME_LIGHT, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Theme.setTheme(MainActivity.this, Theme.THEME_LIGHT);
                        recreate();
                    }
                }), marginParams(dp(0), dp(8)));
        p.body.addView(optionRow(Theme.s("深色", "Dark"),
                theme == Theme.THEME_DARK, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Theme.setTheme(MainActivity.this, Theme.THEME_DARK);
                        recreate();
                    }
                }), marginParams(dp(0), dp(8)));

        p.body.addView(sectionLabel(Theme.s("语言", "Language")), marginParams(dp(22), dp(8)));
        final int lang = Theme.getLang(this);
        p.body.addView(optionRow(Theme.s("跟随系统", "Follow system"),
                lang == Theme.LANG_SYSTEM, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Theme.setLang(MainActivity.this, Theme.LANG_SYSTEM);
                        recreate();
                    }
                }), marginParams(dp(0), dp(8)));
        p.body.addView(optionRow("简体中文", lang == Theme.LANG_ZH,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Theme.setLang(MainActivity.this, Theme.LANG_ZH);
                        recreate();
                    }
                }), marginParams(dp(0), dp(8)));
        p.body.addView(optionRow("English", lang == Theme.LANG_EN,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Theme.setLang(MainActivity.this, Theme.LANG_EN);
                        recreate();
                    }
                }), marginParams(dp(0), dp(8)));

        p.body.addView(hint(Theme.s("改完立刻重建界面，只有这个 App 自己变，状态栏不受影响。",
                "Rebuilds this app only; the status bar is untouched.")));
        return p.scroll;
    }

    private View buildBackupPage() {
        Pg p = newPage(Theme.s("备份与恢复", "Backup & restore"), null, true);

        p.body.addView(navRow(Theme.s("导出配置", "Export"),
                Theme.s("把当前所有开关、阈值、位置存成一个 JSON 文件",
                        "Save every switch, threshold and offset into one JSON file"),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startExport();
                    }
                }), marginParams(dp(20), 0));

        p.body.addView(navRow(Theme.s("导入配置", "Import"),
                Theme.s("选一个之前导出的 JSON，覆盖当前设置并立刻生效",
                        "Pick a previously exported JSON and apply it immediately"),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startImport();
                    }
                }), marginParams(dp(10), 0));

        p.body.addView(hint(Theme.s("导出的是设置项本身，不含 App 的主题偏好；"
                        + "导入时会跳过任何不是 ufop_ 开头的键。",
                "Only module settings are exported (not the app theme). Import skips any key that "
                        + "does not start with ufop_.")));
        return p.scroll;
    }

    private void startExport() {
        try {
            String stamp = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date());
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/json");
            i.putExtra(Intent.EXTRA_TITLE, "ufop-" + stamp + ".json");
            startActivityForResult(i, REQ_EXPORT);
        } catch (Throwable t) {
            Toast.makeText(this, Theme.s("打不开文件选择器", "Cannot open the picker"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void startImport() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_IMPORT);
        } catch (Throwable t) {
            Toast.makeText(this, Theme.s("打不开文件选择器", "Cannot open the picker"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        if (requestCode == REQ_EXPORT) {
            try {
                OutputStream os = getContentResolver().openOutputStream(uri);
                if (os == null) {
                    throw new IllegalStateException("no stream");
                }
                os.write(Backup.dump(this).getBytes(StandardCharsets.UTF_8));
                os.flush();
                os.close();
                Toast.makeText(this, Theme.s("已导出", "Exported"), Toast.LENGTH_SHORT).show();
            } catch (Throwable t) {
                Toast.makeText(this, Theme.s("导出失败：", "Export failed: ") + t,
                        Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQ_IMPORT) {
            try {
                InputStream is = getContentResolver().openInputStream(uri);
                if (is == null) {
                    throw new IllegalStateException("no stream");
                }
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                byte[] b = new byte[4096];
                int n;
                while ((n = is.read(b)) > 0) {
                    buf.write(b, 0, n);
                }
                is.close();
                int count = Backup.restore(this,
                        new String(buf.toByteArray(), StandardCharsets.UTF_8));
                sendBroadcast(new Intent(Config.ACTION).setPackage("com.android.systemui"));
                Toast.makeText(this, Theme.s("已恢复 " + count + " 项", "Restored " + count),
                        Toast.LENGTH_SHORT).show();
            } catch (Throwable t) {
                Toast.makeText(this, Theme.s("导入失败：", "Import failed: ") + t,
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    // ================= 通用控件 =================

    private LinearLayout card(LinearLayout parent, int topMargin) {
        LinearLayout card = cardVertical(dp(18), dp(18));
        parent.addView(card);
        if (topMargin > 0) {
            ((LinearLayout.LayoutParams) card.getLayoutParams()).topMargin = topMargin;
        }
        return card;
    }

    private LinearLayout cardVertical(int padH, int padV) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundRect(Theme.CARD, dp(24)));
        card.setPadding(padH, padV, padH, padV);
        return card;
    }

    private CouiSwitch switchRow(LinearLayout parent, String title, String desc,
                                 boolean checked, final BoolSink sink) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(roundRect(Theme.CARD, dp(24)));
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        card.setClickable(true);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(Theme.TITLE);
        t.setTextSize(18f);
        t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        t.setIncludeFontPadding(false);

        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextColor(Theme.SUB);
        d.setTextSize(13f);
        d.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = dp(6);
        texts.addView(t);
        texts.addView(d, dLp);

        final CouiSwitch sw = new CouiSwitch(this);
        sw.setChecked(checked, false);
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        swLp.leftMargin = dp(14);

        card.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(sw, swLp);

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sw.toggle();
            }
        });
        sw.setOnCheckedChangeListener(new CouiSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CouiSwitch view, boolean isChecked) {
                sink.accept(isChecked);
            }
        });

        parent.addView(card, marginParams(dp(10), 0));
        return sw;
    }

    private View navRow(String title, String desc, View.OnClickListener l) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(roundRect(Theme.CARD, dp(22)));
        card.setPadding(dp(18), dp(14), dp(14), dp(14));
        card.setClickable(true);
        card.setOnClickListener(l);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(Theme.TITLE);
        t.setTextSize(17f);
        t.setIncludeFontPadding(false);

        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextColor(Theme.SUB);
        d.setTextSize(13f);
        d.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = dp(4);
        texts.addView(t);
        texts.addView(d, dLp);

        card.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Glyph next = new Glyph(this).kind(Glyph.NEXT).color(Theme.HINT);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(dp(17), dp(17));
        nl.leftMargin = dp(10);
        card.addView(next, nl);
        return card;
    }

    private View optionRow(String title, boolean checked, View.OnClickListener l) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(roundRect(Theme.CARD, dp(20)));
        card.setPadding(dp(18), dp(15), dp(16), dp(15));
        card.setClickable(true);
        card.setOnClickListener(l);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(Theme.TITLE);
        t.setTextSize(16f);
        t.setIncludeFontPadding(false);
        card.addView(t, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Glyph check = new Glyph(this).kind(Glyph.CHECK)
                .color(checked ? Theme.ACCENT : 0x00000000);
        card.addView(check, new LinearLayout.LayoutParams(dp(18), dp(18)));
        return card;
    }

    private TextView infoRow(LinearLayout parent, String name, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));

        TextView n = new TextView(this);
        n.setText(name);
        n.setTextColor(Theme.SUB);
        n.setTextSize(14f);
        n.setIncludeFontPadding(false);

        TextView v = new TextView(this);
        v.setText(value);
        v.setTextColor(Theme.TITLE);
        v.setTextSize(14f);
        v.setGravity(Gravity.END);
        v.setIncludeFontPadding(false);

        row.addView(n, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(v, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        parent.addView(row);
        return v;
    }

    private TextView actionLink(String text, View.OnClickListener l) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Theme.ACCENT);
        tv.setTextSize(14f);
        tv.setIncludeFontPadding(false);
        tv.setPadding(0, dp(6), 0, dp(2));
        tv.setClickable(true);
        tv.setOnClickListener(l);
        return tv;
    }

    private TextView hint(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Theme.HINT);
        tv.setTextSize(12f);
        tv.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        tv.setLayoutParams(lp);
        return tv;
    }

    private View divider(int topMargin, int bottomMargin) {
        View v = new View(this);
        v.setBackgroundColor(Theme.DIVIDER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.5f)));
        lp.topMargin = topMargin;
        lp.bottomMargin = bottomMargin;
        v.setLayoutParams(lp);
        return v;
    }

    private TextView sectionLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Theme.SUB);
        tv.setTextSize(13f);
        tv.setIncludeFontPadding(false);
        tv.setPadding(dp(6), 0, 0, 0);
        return tv;
    }

    private LinearLayout.LayoutParams marginParams(int top, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = top;
        lp.bottomMargin = bottom;
        return lp;
    }

    private GradientDrawable roundRect(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private GradientDrawable oval(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    private int statusBarHeight() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : dp(36);
    }

    private int navBarHeight() {
        int id = getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        int h = id > 0 ? getResources().getDimensionPixelSize(id) : dp(16);
        return h + dp(6);
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}