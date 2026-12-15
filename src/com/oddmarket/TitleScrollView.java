package com.oddmarket;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.ScrollView;

public class TitleScrollView extends ScrollView {

    public TitleScrollView(Context context) {
        super(context);
        init(context);
    }

    public TitleScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public TitleScrollView(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        init(context);
    }

    private void init(Context context) {
        setPadding(getPaddingLeft(), GhostTitle.heightPx(context), getPaddingRight(), getPaddingBottom());
        setClipToPadding(false);
    }

    @Override
    protected void onScrollChanged(int l, int t, int oldl, int oldt) {
        super.onScrollChanged(l, t, oldl, oldt);
        ScrollGate.touch();
    }

    @Override
    protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect rect) {
        if (getChildCount() == 0) return 0;
        int top = getScrollY() + getPaddingTop();
        int bottom = getScrollY() + getHeight() - getPaddingBottom();
        int visible = bottom - top;
        int maxScroll = Math.max(0, getChildAt(0).getBottom() + getPaddingBottom() - getHeight());
        int delta = 0;
        if (rect.bottom > bottom && rect.top > top) {
            delta = rect.height() > visible ? rect.top - top : rect.bottom - bottom;
            delta = Math.min(delta, maxScroll - getScrollY());
        } else if (rect.top < top && rect.bottom < bottom) {
            delta = rect.height() > visible ? -(bottom - rect.bottom) : -(top - rect.top);
            delta = Math.max(delta, -getScrollY());
        }
        return delta;
    }

    @Override
    protected int computeVerticalScrollExtent() {
        int e = getHeight() - getPaddingTop() - getPaddingBottom();
        return e > 0 ? e : super.computeVerticalScrollExtent();
    }

    @Override
    protected int computeVerticalScrollRange() {
        if (getChildCount() == 0) return super.computeVerticalScrollRange();
        View c = getChildAt(0);
        int r = c.getHeight();
        int e = computeVerticalScrollExtent();
        return r > e ? r : e;
    }
}
