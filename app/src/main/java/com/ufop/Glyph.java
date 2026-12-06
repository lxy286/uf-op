package com.ufop;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * 手绘小图标。不引 vector / material 依赖，全部用 Canvas 画：
 * 概览（2×2 方块）、功能（三条滑杆）、关于（圆圈 i）、返回（<）、进入（>）、对勾、圆点。
 */
public class Glyph extends View {

    public static final int OVERVIEW = 0;
    public static final int FEATURES = 1;
    public static final int ABOUT = 2;
    public static final int BACK = 3;
    public static final int NEXT = 4;
    public static final int CHECK = 5;
    public static final int DOT = 6;

    private int mKind = OVERVIEW;
    private int mColor = Color.WHITE;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();
    private final RectF mRect = new RectF();

    public Glyph(Context c) {
        super(c);
        mPaint.setStrokeCap(Paint.Cap.ROUND);
        mPaint.setStrokeJoin(Paint.Join.ROUND);
    }

    public Glyph kind(int k) {
        mKind = k;
        invalidate();
        return this;
    }

    public Glyph color(int c) {
        mColor = c;
        invalidate();
        return this;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float s = Math.min(w, h);
        if (s <= 0f) {
            return;
        }
        float cx = w / 2f;
        float cy = h / 2f;
        mPaint.setColor(mColor);
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeWidth(s * 0.088f);

        switch (mKind) {
            case OVERVIEW: {
                float box = s * 0.30f;
                float gap = s * 0.12f;
                float off = (box + gap) / 2f;
                float r = s * 0.09f;
                for (int i = 0; i < 4; i++) {
                    float x = cx + ((i % 2 == 0) ? -off : off);
                    float y = cy + ((i < 2) ? -off : off);
                    mRect.set(x - box / 2f, y - box / 2f, x + box / 2f, y + box / 2f);
                    canvas.drawRoundRect(mRect, r, r, mPaint);
                }
                break;
            }
            case FEATURES: {
                float half = s * 0.36f;
                float[] xs = {-0.16f, 0.20f, -0.02f};
                for (int i = 0; i < 3; i++) {
                    float y = cy + (i - 1) * s * 0.27f;
                    canvas.drawLine(cx - half, y, cx + half, y, mPaint);
                    mPaint.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(cx + xs[i] * s, y, s * 0.075f, mPaint);
                    mPaint.setStyle(Paint.Style.STROKE);
                }
                break;
            }
            case ABOUT: {
                mPaint.setStyle(Paint.Style.STROKE);
                canvas.drawCircle(cx, cy, s * 0.40f, mPaint);
                mPaint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy - s * 0.19f, s * 0.052f, mPaint);
                mPaint.setStrokeWidth(s * 0.085f);
                mPaint.setStyle(Paint.Style.STROKE);
                canvas.drawLine(cx, cy - s * 0.04f, cx, cy + s * 0.21f, mPaint);
                break;
            }
            case BACK: {
                mPaint.setStrokeWidth(s * 0.10f);
                mPath.reset();
                mPath.moveTo(cx + s * 0.13f, cy - s * 0.30f);
                mPath.lineTo(cx - s * 0.13f, cy);
                mPath.lineTo(cx + s * 0.13f, cy + s * 0.30f);
                canvas.drawPath(mPath, mPaint);
                break;
            }
            case NEXT: {
                mPaint.setStrokeWidth(s * 0.10f);
                mPath.reset();
                mPath.moveTo(cx - s * 0.13f, cy - s * 0.30f);
                mPath.lineTo(cx + s * 0.13f, cy);
                mPath.lineTo(cx - s * 0.13f, cy + s * 0.30f);
                canvas.drawPath(mPath, mPaint);
                break;
            }
            case CHECK: {
                mPaint.setStrokeWidth(s * 0.11f);
                mPath.reset();
                mPath.moveTo(cx - s * 0.28f, cy + s * 0.02f);
                mPath.lineTo(cx - s * 0.07f, cy + s * 0.23f);
                mPath.lineTo(cx + s * 0.29f, cy - s * 0.24f);
                canvas.drawPath(mPath, mPaint);
                break;
            }
            case DOT: {
                mPaint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, s * 0.34f, mPaint);
                break;
            }
            default:
                break;
        }
    }
}