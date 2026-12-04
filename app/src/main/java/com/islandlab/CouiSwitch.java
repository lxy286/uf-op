package com.islandlab;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** 仿 COUI / ColorOS 的胶囊开关：51x31dp 轨道，27dp 白色滑块。 */
public class CouiSwitch extends View {

    public interface OnCheckedChangeListener {
        void onCheckedChanged(CouiSwitch view, boolean checked);
    }

    private static final int COLOR_TRACK_OFF = 0xFF39393D;
    private static final int COLOR_TRACK_ON = 0xFF0A84FF;
    private static final int COLOR_THUMB = 0xFFFFFFFF;

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();

    private boolean mChecked;
    private float mProgress; // 0 = off, 1 = on
    private ValueAnimator mAnimator;
    private OnCheckedChangeListener mListener;

    public CouiSwitch(Context context) {
        this(context, null);
    }

    public CouiSwitch(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
        setFocusable(true);
    }

    public void setOnCheckedChangeListener(OnCheckedChangeListener l) {
        mListener = l;
    }

    public boolean isChecked() {
        return mChecked;
    }

    public void setChecked(boolean checked) {
        setChecked(checked, true);
    }

    public void setChecked(boolean checked, boolean animate) {
        if (mChecked == checked) {
            mProgress = checked ? 1f : 0f;
            invalidate();
            return;
        }
        mChecked = checked;
        float target = checked ? 1f : 0f;
        if (mAnimator != null) {
            mAnimator.cancel();
        }
        if (!animate) {
            mProgress = target;
            invalidate();
            return;
        }
        mAnimator = ValueAnimator.ofFloat(mProgress, target);
        mAnimator.setDuration(180L);
        mAnimator.setInterpolator(new DecelerateInterpolator());
        mAnimator.addUpdateListener(a -> {
            mProgress = (float) a.getAnimatedValue();
            invalidate();
        });
        mAnimator.start();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = Math.round(dp(51));
        int h = Math.round(dp(31));
        setMeasuredDimension(
                resolveSize(w, widthMeasureSpec),
                resolveSize(h, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float r = h / 2f;

        int track = blend(COLOR_TRACK_OFF, COLOR_TRACK_ON, mProgress);
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(track);
        mRect.set(0f, 0f, w, h);
        canvas.drawRoundRect(mRect, r, r, mPaint);

        float inset = dp(2);
        float thumbR = r - inset;
        float cx = inset + thumbR + (w - 2f * (inset + thumbR)) * mProgress;
        mPaint.setColor(COLOR_THUMB);
        canvas.drawCircle(cx, h / 2f, thumbR, mPaint);
    }

    @Override
    public boolean performClick() {
        toggle();
        return super.performClick();
    }

    public void toggle() {
        setChecked(!mChecked);
        if (mListener != null) {
            mListener.onCheckedChanged(this, mChecked);
        }
    }

    private static int blend(int from, int to, float t) {
        int a = (int) (Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t);
        int r = (int) (Color.red(from) + (Color.red(to) - Color.red(from)) * t);
        int g = (int) (Color.green(from) + (Color.green(to) - Color.green(from)) * t);
        int b = (int) (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t);
        return Color.argb(a, r, g, b);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}