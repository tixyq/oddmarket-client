package com.oddmarket;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.text.Layout;
import android.util.AttributeSet;
import android.view.Gravity;
import android.widget.Button;

public class OutlineButton extends Button {

    private static final float PAD_DP = 2f;

    private final Paint platePaint = new Paint();
    private final Rect line = new Rect();
    private int outlineNormal;
    private int outlinePressed;
    private int outlineFocused;
    private boolean outlineEnabled;
    private float padPx = -1f;

    public OutlineButton(Context context) {
        super(context);
    }

    public OutlineButton(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public OutlineButton(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
    }

    public void setOutlineColors(int normal, int pressed, int focused) {
        outlineNormal = normal;
        outlinePressed = pressed;
        outlineFocused = focused;
        outlineEnabled = true;
        invalidate();
    }

    private int currentOutline() {
        if (isPressed()) return outlinePressed;
        if (isFocused()) return outlineFocused;
        return outlineNormal;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        Layout layout = getLayout();
        if (outlineEnabled && layout != null && layout.getLineCount() > 0) {
            if (padPx < 0f) padPx = PAD_DP * getResources().getDisplayMetrics().density;
            platePaint.setColor(currentOutline());

            int avail = getWidth() - getCompoundPaddingLeft() - getCompoundPaddingRight();
            int hg = getGravity() & Gravity.HORIZONTAL_GRAVITY_MASK;
            for (int i = 0; i < layout.getLineCount(); i++) {
                getLineBounds(i, line);
                float w = layout.getLineWidth(i);
                float left = getCompoundPaddingLeft();
                if (hg == Gravity.RIGHT) left += avail - w;
                else if (hg != Gravity.LEFT) left += (avail - w) / 2f;
                canvas.drawRect(left - padPx, line.top - padPx, left + w + padPx, line.bottom + padPx, platePaint);
            }
        }
        super.onDraw(canvas);
    }
}
