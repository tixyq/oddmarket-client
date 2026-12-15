package com.oddmarket;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.widget.ImageView;

public class FocusImageView extends ImageView {

    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float strokePx;

    public FocusImageView(Context context) {
        super(context);
        strokePx = init(context);
    }

    public FocusImageView(Context context, AttributeSet attrs) {
        super(context, attrs);
        strokePx = init(context);
    }

    public FocusImageView(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        strokePx = init(context);
    }

    private float init(Context context) {
        float px = Math.max(2f, 2f * context.getResources().getDisplayMetrics().density);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(px);
        return px;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (isFocused()) {
            ring.setColor(Theme.linkColor());
            float h = strokePx / 2f;
            canvas.drawRect(h, h, getWidth() - h, getHeight() - h, ring);
        }
    }
}
