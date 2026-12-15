package com.oddmarket;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;

public class BannerRowLayout extends FrameLayout {

    private static final int COLUMN_GAP_DP = 6;
    private static final int MAX_BANNER_DP = 600;
    private static final int LABEL_GAP_DP = 12;

    private View slot;
    private View label;

    public BannerRowLayout(Context context) {
        super(context);
    }

    public BannerRowLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public BannerRowLayout(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        slot = findViewById(R.id.banner_slot);
        label = findViewById(R.id.banner_dummy);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int mode = View.MeasureSpec.getMode(widthMeasureSpec);
        if (slot == null || label == null || mode == View.MeasureSpec.UNSPECIFIED) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            return;
        }

        float density = getResources().getDisplayMetrics().density;
        int w = View.MeasureSpec.getSize(widthMeasureSpec);
        int gap = Math.round(COLUMN_GAP_DP * density);
        int side = (w - gap) / 2;

        int target = side + gap + side / 2;
        target = Math.min(target, Math.round(MAX_BANNER_DP * density));

        int labelW = 0;
        int labelH = 0;
        if (label.getVisibility() != View.GONE) {
            int labelMax = Math.max(0, w - side - Math.round(LABEL_GAP_DP * density));
            label.measure(View.MeasureSpec.makeMeasureSpec(labelMax, View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            labelW = label.getMeasuredWidth();
            labelH = label.getMeasuredHeight();
            if (labelW > 0) {
                target = Math.min(target, w - labelW - Math.round(LABEL_GAP_DP * density));
            }
        }
        target = Math.max(target, 0);

        int slotH = 0;
        if (slot.getVisibility() != View.GONE) {
            slot.measure(View.MeasureSpec.makeMeasureSpec(target, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            slotH = slot.getMeasuredHeight();
        }

        int h = Math.max(slotH, labelH);
        int hMode = View.MeasureSpec.getMode(heightMeasureSpec);
        if (hMode == View.MeasureSpec.EXACTLY) {
            h = View.MeasureSpec.getSize(heightMeasureSpec);
        } else if (hMode == View.MeasureSpec.AT_MOST) {
            h = Math.min(h, View.MeasureSpec.getSize(heightMeasureSpec));
        }
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        if (slot == null || label == null) {
            super.onLayout(changed, left, top, right, bottom);
            return;
        }
        int w = right - left;
        if (slot.getVisibility() != View.GONE) {
            slot.layout(0, 0, slot.getMeasuredWidth(), slot.getMeasuredHeight());
        }
        if (label.getVisibility() != View.GONE) {
            label.layout(w - label.getMeasuredWidth(), 0, w, label.getMeasuredHeight());
        }
    }
}
