package com.ufop;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/**
 * 一条横向滑杆，用来调一个整数偏移量（单位 dp）。
 * 样子照着 Color lyric 调流体云长度的那个条：细轨道 + 蓝色已选段 + 白色圆点。
 */
final class PositionBar extends View {

    interface Listener {
        /** finished 表示手指抬起，此刻应该落定。 */
        void onChanged(int value, boolean finished);
    }

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private final float mDensity;

    private int mMin;
    private int mMax;
    private int mValue;
    private Listener mListener;

    private float mTrackH;
    private float mThumbR;
    private float mPad;

    PositionBar(Context c) {
        super(c);
        mDensity = c.getResources().getDisplayMetrics().density;
        mTrackH = 6f * mDensity;
        mThumbR = 9f * mDensity;
        mPad = mThumbR + 2f * mDensity;
    }

    void configure(int min, int max, int value) {
        mMin = min;
        mMax = max;
        mValue = clamp(value);
        invalidate();
    }

    void setValue(int v) {
        mValue = clamp(v);
        invalidate();
    }

    int getValue() {
        return mValue;
    }

    void setListener(Listener l) {
        mListener = l;
    }

    /** 由 Theme.load() 按当前深浅色刷值。 */
    static int C_TRACK = 0x2EFFFFFF;
    static int C_ZERO = 0x66FFFFFF;
    static int C_ACTIVE = 0xFF4C8DFF;
    static int C_THUMB = 0xFFFFFFFF;
    static int C_SHADOW = 0x33000000;

    private int clamp(int v) {
        return v < mMin ? mMin : (v > mMax ? mMax : v);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), Math.round(34f * mDensity));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        float cy = getHeight() / 2f;
        float left = mPad;
        float right = w - mPad;
        if (right <= left) {
            return;
        }
        float span = right - left;

        // 轨道
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(C_TRACK);
        mRect.set(left, cy - mTrackH / 2f, right, cy + mTrackH / 2f);
        canvas.drawRoundRect(mRect, mTrackH / 2f, mTrackH / 2f, mPaint);

        float zeroX = left + span * (0 - mMin) / (float) (mMax - mMin);
        float thumbX = left + span * (mValue - mMin) / (float) (mMax - mMin);

        // 中间那条 0 刻度的细线，方便找回默认位置
        mPaint.setColor(C_ZERO);
        mPaint.setStrokeWidth(1.5f * mDensity);
        canvas.drawLine(zeroX, cy - mTrackH * 1.3f, zeroX, cy + mTrackH * 1.3f, mPaint);

        // 已选段：从 0 刻度画到圆点
        mPaint.setColor(C_ACTIVE);
        mRect.set(Math.min(zeroX, thumbX), cy - mTrackH / 2f,
                Math.max(zeroX, thumbX), cy + mTrackH / 2f);
        canvas.drawRoundRect(mRect, mTrackH / 2f, mTrackH / 2f, mPaint);

        // 圆点
        mPaint.setColor(C_SHADOW);
        canvas.drawCircle(thumbX, cy + 1f * mDensity, mThumbR, mPaint);
        mPaint.setColor(C_THUMB);
        canvas.drawCircle(thumbX, cy, mThumbR - 1f * mDensity, mPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!isEnabled()) {
            return false;
        }
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                applyTouch(e.getX(), false);
                return true;
            case MotionEvent.ACTION_MOVE:
                applyTouch(e.getX(), false);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                applyTouch(e.getX(), true);
                getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    private void applyTouch(float x, boolean finished) {
        float left = mPad;
        float right = getWidth() - mPad;
        if (right <= left) {
            return;
        }
        float t = (x - left) / (right - left);
        if (t < 0f) {
            t = 0f;
        } else if (t > 1f) {
            t = 1f;
        }
        int v = Math.round(mMin + t * (mMax - mMin));
        boolean changed = v != mValue;
        mValue = v;
        if (changed || finished) {
            invalidate();
        }
        if (mListener != null) {
            mListener.onChanged(mValue, finished);
        }
    }
}