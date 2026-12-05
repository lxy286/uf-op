package com.ufop;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

/**
 * 位置校准面板：模拟一条状态栏，里面的功耗文字可以随便拖。
 * 偏移量以 dp 保存，SystemUI 里用同样的 dp 值设置 translationX/Y。
 */
public class PositionPad extends View {

    public interface Listener {
        void onMoved(float dx, float dy, boolean finished);
    }

    private static final float MIN_X = -260f;
    private static final float MAX_X = 300f;
    private static final float MIN_Y = -16f;
    private static final float MAX_Y = 10f;

    private final Paint mBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mGuide = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mClock = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private final float mDensity;

    private float mDx;
    private float mDy;
    private float mDownX;
    private float mDownY;
    private float mBaseDx;
    private float mBaseDy;
    private boolean mDragging;
    private Listener mListener;

    public PositionPad(Context context) {
        super(context);
        mDensity = getResources().getDisplayMetrics().density;
        float scaled = getResources().getDisplayMetrics().scaledDensity;

        mBg.setColor(0xFF0E0E10);
        mGuide.setColor(0x33FFFFFF);
        mGuide.setStrokeWidth(mDensity);
        mGuide.setStyle(Paint.Style.STROKE);

        mClock.setColor(0xFFFFFFFF);
        mClock.setTextSize(15f * scaled);
        mClock.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        mText.setColor(0xFFFFFFFF);
        mText.setTextSize(11f * scaled);
        mText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        setClickable(true);
    }

    public void setListener(Listener l) {
        mListener = l;
    }

    public void setOffsets(float dx, float dy) {
        mDx = clampX(dx);
        mDy = clampY(dy);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float r = 18f * mDensity;

        mRect.set(0f, 0f, w, h);
        canvas.drawRoundRect(mRect, r, r, mBg);

        // 状态栏分隔线，给个位置参照
        float lineY = h / 2f + 17f * mDensity;
        if (lineY < h) {
            canvas.drawLine(14f * mDensity, lineY, w - 14f * mDensity, lineY, mGuide);
        }

        float pad = 18f * mDensity;
        float cy = h / 2f;

        Paint.FontMetrics fmClock = mClock.getFontMetrics();
        float baseClock = cy - (fmClock.ascent + fmClock.descent) / 2f;
        canvas.drawText("9:41", pad, baseClock, mClock);

        String sample = "−1.0 W";
        float x = pad + mClock.measureText("9:41") + 6f * mDensity + mDx * mDensity;
        Paint.FontMetrics fmText = mText.getFontMetrics();
        float baseText = cy - (fmText.ascent + fmText.descent) / 2f + mDy * mDensity;
        canvas.drawText(sample, x, baseText, mText);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mDragging = true;
                mDownX = e.getX();
                mDownY = e.getY();
                mBaseDx = mDx;
                mBaseDy = mDy;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (mDragging) {
                    mDx = clampX(mBaseDx + (e.getX() - mDownX) / mDensity);
                    mDy = clampY(mBaseDy + (e.getY() - mDownY) / mDensity);
                    invalidate();
                    if (mListener != null) {
                        mListener.onMoved(mDx, mDy, false);
                    }
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (mDragging) {
                    mDragging = false;
                    invalidate();
                    if (mListener != null) {
                        mListener.onMoved(mDx, mDy, true);
                    }
                }
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    private static float clampX(float v) {
        return v < MIN_X ? MIN_X : (v > MAX_X ? MAX_X : v);
    }

    private static float clampY(float v) {
        return v < MIN_Y ? MIN_Y : (v > MAX_Y ? MAX_Y : v);
    }
}