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

    private CouiSwitch mSwitch;
    private boolean mBinding;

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
        sub.setText("流体云细节修正");
        sub.setTextColor(COLOR_SECTION);
        sub.setTextSize(14f);
        sub.setIncludeFontPadding(false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(8);
        root.addView(sub, subLp);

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

        return scroll;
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
