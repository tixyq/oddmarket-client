package com.oddmarket;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.widget.HorizontalScrollView;

public class EdgeFadeScrollView extends HorizontalScrollView {

    private static final int FADE_DP = 15;
    private static final float[] POS = {0f, 0.3f, 0.65f, 1f};
    private static final float[] ALPHA = {1f, 0.75f, 0.3f, 0f};

    private final Paint leftPaint = new Paint();
    private final Paint rightPaint = new Paint();
    private int fadeColor = 0;
    private int fadeLen = 0;
    private boolean shadersReady = false;

    public EdgeFadeScrollView(Context context) {
        super(context);
        init();
    }

    public EdgeFadeScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public EdgeFadeScrollView(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        init();
    }

    private void init() {
        setHorizontalFadingEdgeEnabled(false);
        fadeLen = (int) (FADE_DP * getResources().getDisplayMetrics().density + 0.5f);
    }

    public void setFadeColor(int color) {
        fadeColor = color;
        shadersReady = false;
        invalidate();
    }

    private static int withAlpha(int c, float k) {
        int a = (int) (((c >>> 24) & 0xFF) * k + 0.5f);
        return (a << 24) | (c & 0x00FFFFFF);
    }

    private void buildShaders() {
        int n = POS.length;
        int[] colors = new int[n];
        int[] reversed = new int[n];
        float[] reversedPos = new float[n];
        for (int i = 0; i < n; i++) {
            colors[i] = withAlpha(fadeColor, ALPHA[i]);
            reversed[n - 1 - i] = colors[i];
            reversedPos[n - 1 - i] = 1f - POS[i];
        }
        leftPaint.setShader(new LinearGradient(0f, 0f, fadeLen, 0f, colors, POS, Shader.TileMode.CLAMP));
        rightPaint.setShader(new LinearGradient(0f, 0f, fadeLen, 0f, reversed, reversedPos, Shader.TileMode.CLAMP));
        shadersReady = true;
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        invalidate();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if ((fadeColor >>> 24) == 0 || fadeLen <= 0) return;
        int w = getWidth();
        int h = getHeight();
        if (w <= fadeLen * 2 || h <= 0) return;
        View child = getChildCount() > 0 ? getChildAt(0) : null;
        if (child == null) return;
        int sx = getScrollX();
        int range = child.getWidth() - (w - getPaddingLeft() - getPaddingRight());
        if (range <= 0) return;
        int rest = range - sx;
        if (!shadersReady) buildShaders();

        if (sx > 0) {
            float k = sx >= fadeLen ? 1f : (float) sx / fadeLen;
            leftPaint.setAlpha((int) (k * 255f + 0.5f));
            canvas.save();
            canvas.translate(sx, 0f);
            canvas.drawRect(0f, 0f, fadeLen, h, leftPaint);
            canvas.restore();
        }
        if (rest > 0) {
            float k = rest >= fadeLen ? 1f : (float) rest / fadeLen;
            rightPaint.setAlpha((int) (k * 255f + 0.5f));
            canvas.save();
            canvas.translate(sx + w - fadeLen, 0f);
            canvas.drawRect(0f, 0f, fadeLen, h, rightPaint);
            canvas.restore();
        }
    }
}
