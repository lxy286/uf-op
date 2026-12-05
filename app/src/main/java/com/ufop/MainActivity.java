package com.ufop;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsetsController;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/**
 * 设置页。样式照 Color lyric（COUI / ColorOS 设置风）：纯黑底、大号粗体标题、
 * 灰色分组标题、深灰圆角卡片、蓝色胶囊开关。
 */
public class MainActivity extends Activity {

    private static final int COLOR_BG = 0xFF000000;
    private static final int COLOR_CARD = 0xFF1C1C1E;
    private static final int COLOR_TITLE = 0xFFFFFFFF;
    private static final int COLOR_SECTION = 0xFF8E8E93;
    private static final int COLOR_SUB = 0xFF8E8E93;
    private static final int COLOR_HINT = 0xFF6E6E73;
    private static final int COLOR_ACCENT = 0xFF0A84FF;

    private CouiSwitch mSwitch;
    private boolean mBinding;

    private static final int MIN_X = -260;
    private static final int MAX_X = 300;
    private static final int MIN_Y = -16;
    private static final int MAX_Y = 10;

    private static final String[] ELEM_KEYS = {"clock", "notif", "battery", "signal", "power", "temp", "dot"};
    private static final String[] ELEM_LABELS = {"时间", "通知图标", "电池", "信号", "功率", "温度", "小圆点"};

    private String mElem = "power";
    private Slider mSX;
    private Slider mSY;
    private final java.util.HashMap<String, TextView> mChipViews =
            new java.util.HashMap<String, TextView>();
    private long mLastCommit;
    private long mLastThrCommit;

    /** 一条滑杆 + 它右上角那个数值文字。 */
    private static final class Slider {
        PositionBar bar;
        TextView value;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(COLOR_BG);
        getWindow().setNavigationBarColor(COLOR_BG);
        setContentView(buildUi());
        applyLightIcons();
    }

    /** decorView 在 setContentView 之后才挂上 WindowInsetsController，必须延后取。 */
    private void applyLightIcons() {
        final View decor = getWindow().getDecorView();
        decor.post(new Runnable() {
            @Override
            public void run() {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        WindowInsetsController c = decor.getWindowInsetsController();
                        if (c != null) {
                            c.setSystemBarsAppearance(0,
                                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
                        }
                    } else {
                        decor.setSystemUiVisibility(0);
                    }
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(COLOR_BG);
        scroll.setFillViewport(true);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), statusBarHeight() + dp(34), dp(20), dp(40));
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("uf-op");
        title.setTextColor(COLOR_TITLE);
        title.setTextSize(32f);
        title.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        title.setIncludeFontPadding(false);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("流体云细节修正 · 状态栏功耗");
        sub.setTextColor(COLOR_SECTION);
        sub.setTextSize(14f);
        sub.setIncludeFontPadding(false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(8);
        root.addView(sub, subLp);

        // ---------------- 流体云 ----------------

        root.addView(sectionLabel("流体云"), marginParams(dp(30), dp(10)));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(COLOR_CARD);
        cardBg.setCornerRadius(dp(26));
        card.setBackground(cardBg);
        card.setPadding(dp(20), dp(18), dp(20), dp(18));
        card.setClickable(true);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView rowTitle = new TextView(this);
        rowTitle.setText("隐藏两条胶囊弧线");
        rowTitle.setTextColor(COLOR_TITLE);
        rowTitle.setTextSize(19f);
        rowTitle.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        rowTitle.setIncludeFontPadding(false);

        TextView rowSub = new TextView(this);
        rowSub.setText("开启后，前摄左右两侧那两条胶囊弧线不再绘制：收起成圆点时不画，展开成长卡片时也不画——包括搭配 Color lyric 显示歌词的展开态。");
        rowSub.setTextColor(COLOR_SUB);
        rowSub.setTextSize(14f);
        rowSub.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams rowSubLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowSubLp.topMargin = dp(6);
        texts.addView(rowTitle);
        texts.addView(rowSub, rowSubLp);

        mSwitch = new CouiSwitch(this);
        LinearLayout.LayoutParams switchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        switchLp.leftMargin = dp(16);

        card.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(mSwitch, switchLp);
        root.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView hint = new TextView(this);
        hint.setText("改动即时生效，不用重启系统界面。关掉开关后两种状态都交还给系统原生绘制。");
        hint.setTextColor(COLOR_HINT);
        hint.setTextSize(12f);
        hint.setLineSpacing(dp(3), 1f);
        root.addView(hint, marginParams(dp(14), 0));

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

        // ---------------- 状态栏 ----------------

        root.addView(sectionLabel("状态栏"), marginParams(dp(32), dp(10)));

        addSwitchCard(root, "实时功耗",
                "在状态栏时钟旁边显示电池当前功率，充电为正、放电为负，约每秒刷新。"
                        + "数据直接取自系统电池接口，不需要 root。",
                Config.readPowerOn(this), new BoolSink() {
                    @Override
                    public void accept(boolean v) {
                        Config.setPowerOn(MainActivity.this, v);
                    }
                });

        addSwitchCard(root, "显示电池温度",
                "跟在功率后面显示电池温度，例如「-1.0 W 37.7℃」。",
                Config.readPowerTemp(this), new BoolSink() {
                    @Override
                    public void accept(boolean v) {
                        Config.setPowerTemp(MainActivity.this, v);
                    }
                });

        addSwitchCard(root, "小米超级岛小圆点",
                "在流体云胶囊右侧补一个小圆点，直径跟胶囊同高、颜色同为纯黑，凑成小米超级岛那种「一长一圆」的观感。"
                        + "只在流体云出现时显示，跟原生图标一起淡出；位置可以在下面「位置微调 → 小圆点」里单独拖。",
                Config.readDotOn(this), new BoolSink() {
                    @Override
                    public void accept(boolean v) {
                        Config.setDotOn(MainActivity.this, v);
                    }
                });

        root.addView(buildThresholdCard(), marginParams(dp(12), 0));

        root.addView(buildPositionCard(), marginParams(dp(12), 0));

        TextView powerHint = new TextView(this);
        powerHint.setText("时间、通知图标、电池、信号这四个是状态栏原生元素，功率、温度是模块自己画的两段文字，"
                + "小圆点是模块在流体云旁边补的一个圆——七者各自存偏移、互不牵连。改错了点卡片里的「重置当前」或「全部重置」。");
        powerHint.setTextColor(COLOR_HINT);
        powerHint.setTextSize(12f);
        powerHint.setLineSpacing(dp(3), 1f);
        root.addView(powerHint, marginParams(dp(14), 0));

        return scroll;
    }

    private interface BoolSink {
        void accept(boolean value);
    }

    private CouiSwitch addSwitchCard(LinearLayout root, String title, String desc,
                                     boolean checked, final BoolSink sink) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(COLOR_CARD);
        bg.setCornerRadius(dp(26));
        card.setBackground(bg);
        card.setPadding(dp(20), dp(18), dp(20), dp(18));
        card.setClickable(true);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(COLOR_TITLE);
        t.setTextSize(19f);
        t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        t.setIncludeFontPadding(false);

        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextColor(COLOR_SUB);
        d.setTextSize(14f);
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
        swLp.leftMargin = dp(16);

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

        root.addView(card, marginParams(dp(0), dp(12)));
        return sw;
    }

    /** 超阈值变红：功率、温度各一个阈值，0 表示不启用。 */
    private View buildThresholdCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(COLOR_CARD);
        bg.setCornerRadius(dp(26));
        card.setBackground(bg);
        card.setPadding(dp(20), dp(18), dp(20), dp(18));

        TextView t = new TextView(this);
        t.setText("超阈值变红");
        t.setTextColor(COLOR_TITLE);
        t.setTextSize(19f);
        t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        t.setIncludeFontPadding(false);

        TextView d = new TextView(this);
        d.setText("数值爬过阈值就把那个数字标红，另一个不受影响。功率按绝对值算——放电是负数，"
                + "-5.0 W 同样算 5.0 W 超标；温度直接比数值。滑到最左（关闭）即恢复跟随系统字色。");
        d.setTextColor(COLOR_SUB);
        d.setTextSize(14f);
        d.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = dp(6);
        card.addView(t);
        card.addView(d, dLp);

        int powThr = Math.round(Config.readPowerThr(this) * 10f);
        int tempThr = Math.round(Config.readTempThr(this) * 10f);
        buildThrSlider(card, "功率阈值", 0, 200, powThr, true);
        buildThrSlider(card, "温度阈值", 0, 800, tempThr, false);

        TextView hint = new TextView(this);
        hint.setText("范围：功率 0～20.0 W、温度 0～80.0 ℃，精度 0.1。拖动时状态栏立刻重算颜色，不用重启系统界面。");
        hint.setTextColor(COLOR_HINT);
        hint.setTextSize(12f);
        hint.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = dp(14);
        card.addView(hint, hintLp);
        return card;
    }

    private void buildThrSlider(LinearLayout parent, String label, int min, int max, int value,
                                final boolean power) {
        final Slider s = new Slider();
        s.value = buildBarRow(parent, label, dp(16));
        s.bar = new PositionBar(this);
        s.bar.configure(min, max, value);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(34));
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
            return "关闭";
        }
        return power ? String.format(Locale.US, "%.1f W", Float.valueOf(raw / 10f))
                : String.format(Locale.US, "%.1f℃", Float.valueOf(raw / 10f));
    }

    private View buildPositionCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(COLOR_CARD);
        bg.setCornerRadius(dp(26));
        card.setBackground(bg);
        card.setPadding(dp(20), dp(18), dp(20), dp(16));

        TextView t = new TextView(this);
        t.setText("位置微调");
        t.setTextColor(COLOR_TITLE);
        t.setTextSize(19f);
        t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        t.setIncludeFontPadding(false);

        TextView d = new TextView(this);
        d.setText("先选一个要挪的元素，再用下面两条滑杆调左右、上下。"
                + "拖动时状态栏里立刻跟着动，不用重启系统界面。每个元素各存各的偏移，互不影响。");
        d.setTextColor(COLOR_SUB);
        d.setTextSize(14f);
        d.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = dp(6);

        card.addView(t);
        card.addView(d, dLp);

        // 元素选择器：两行三列
        LinearLayout selector = new LinearLayout(this);
        selector.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = null;
        for (int i = 0; i < ELEM_KEYS.length; i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rowLp.topMargin = i == 0 ? dp(18) : dp(8);
                selector.addView(row, rowLp);
            }
            TextView chip = buildChip(ELEM_KEYS[i], ELEM_LABELS[i]);
            LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            int gap = dp(8) / 2;
            chipLp.leftMargin = gap;
            chipLp.rightMargin = gap;
            row.addView(chip, chipLp);
        }
        // 最后一行没排满就用空位占住，免得单选一个 chip 被拉成整行宽
        int rest = ELEM_KEYS.length % 3;
        if (rest != 0 && row != null) {
            for (int i = rest; i < 3; i++) {
                View spacer = new View(this);
                row.addView(spacer, new LinearLayout.LayoutParams(
                        0, dp(1), 1f));
            }
        }
        card.addView(selector, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mSY = buildSlider(card, "上下", MIN_Y, MAX_Y, 0, true);
        mSX = buildSlider(card, "左右", MIN_X, MAX_X, 0, false);

        TextView hint = new TextView(this);
        hint.setText("左右可以从 -260dp 拖到 +300dp；上下只有 -16…+10dp，因为状态栏各元素都在状态栏那个窗口里，"
                + "越过窗口下沿会被窗口本身裁掉。上下滑杆离手那一下才落定，避免中途跳得很碎。");
        hint.setTextColor(COLOR_HINT);
        hint.setTextSize(12f);
        hint.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = dp(16);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actLp.topMargin = dp(12);

        TextView resetOne = actionLink("重置当前", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Config.setOffset(MainActivity.this, mElem, 0f, 0f);
                loadOffsets(mElem);
            }
        });
        TextView resetAll = actionLink("全部重置", new View.OnClickListener() {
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
        oneLp.rightMargin = dp(22);
        actions.addView(resetOne, oneLp);
        actions.addView(resetAll);

        card.addView(hint, hintLp);
        card.addView(actions, actLp);

        selectElem("power");
        return card;
    }

    private TextView actionLink(String text, View.OnClickListener l) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(COLOR_ACCENT);
        tv.setTextSize(14f);
        tv.setIncludeFontPadding(false);
        tv.setPadding(0, dp(8), 0, dp(4));
        tv.setClickable(true);
        tv.setOnClickListener(l);
        return tv;
    }

    private TextView buildChip(final String key, String label) {
        final TextView chip = new TextView(this);
        chip.setText(label);
        chip.setTextSize(14f);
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

    private void styleChip(TextView chip, boolean selected) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(selected ? COLOR_ACCENT : 0xFF2C2C2E);
        bg.setCornerRadius(dp(20));
        chip.setBackground(bg);
        chip.setTextColor(selected ? 0xFFFFFFFF : COLOR_TITLE);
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

    private TextView subLabel(String text, int topMargin) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(COLOR_TITLE);
        tv.setTextSize(15f);
        tv.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        tv.setIncludeFontPadding(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = topMargin;
        tv.setLayoutParams(lp);
        return tv;
    }

    private Slider buildSlider(LinearLayout parent, String label, int min, int max, int value,
                               final boolean yAxis) {
        final Slider s = new Slider();
        s.value = buildBarRow(parent, label, dp(14));
        s.bar = new PositionBar(this);
        s.bar.configure(min, max, value);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(34));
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

    /** 一行「左右 +12 dp」，返回右边的数值 TextView。 */
    private TextView buildBarRow(LinearLayout parent, String label, int topMargin) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = topMargin;

        TextView name = new TextView(this);
        name.setText(label);
        name.setTextColor(COLOR_TITLE);
        name.setTextSize(15f);
        name.setIncludeFontPadding(false);

        TextView value = new TextView(this);
        value.setTextColor(COLOR_SUB);
        value.setTextSize(15f);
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

    private void bindSavedValue() {
        mBinding = true;
        mSwitch.setChecked(Config.readForUi(this), false);
        mBinding = false;
    }

    private void applyValue(boolean value) {
        boolean ok = Config.writeForUi(this, value);
        mBinding = true;
        mSwitch.setChecked(value);
        mBinding = false;
        if (!ok) {
            bindSavedValue();
            Toast.makeText(this, "没有修改系统设置的权限，请先执行：\n"
                    + "adb shell pm grant com.ufop android.permission.WRITE_SECURE_SETTINGS",
                    Toast.LENGTH_LONG).show();
        }
    }

    private TextView sectionLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(COLOR_SECTION);
        tv.setTextSize(13f);
        tv.setIncludeFontPadding(false);
        tv.setPadding(dp(8), 0, 0, 0);
        return tv;
    }

    private LinearLayout.LayoutParams marginParams(int top, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = top;
        lp.bottomMargin = bottom;
        return lp;
    }

    private int statusBarHeight() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : dp(36);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}