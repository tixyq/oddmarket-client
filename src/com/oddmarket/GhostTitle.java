package com.oddmarket;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class GhostTitle extends View {

    public static final int MIN_HEIGHT_DP = 47;
    public static final int MAX_HEIGHT_DP = 50;

    private static final float HEIGHT_FRACTION = 0.09f;

    public static final int TOUCH_SLOP_DP = 8;

    public static final int MODE_AUTO = 0;

    public static final int MODE_NORMAL = 1;

    public static final int MODE_HIDDEN = 2;

    private static final int ANIM_MS = 200;

    private static final float PROGRESS_DP = 3f;
    private static final long SWEEP_MS = 1100L;

    private static final int SCRIM_ALPHA = 0x18;
    private static final float SCRIM_HEIGHT_DP = 9f;

    private static final int GLASS_SEE_THROUGH = 46;
    private static final int BLUR_FIRST_DIV = 16;
    private static final int BLUR_STEPS = 2;

    private static final int BLUR_REAL_FPS = 20;
    private static final long BLUR_REAL_MS = 1000L / BLUR_REAL_FPS;
    private static final long BLUR_TICK_MS = 33L;
    private static final long BLUR_SAFETY_MS = 120L;

    private static final long BLUR_MAX_MS = 300L;

    private static final int TITLE_FADE_STEPS = 10;

    public static final int ID_BACK = -1;
    public static final int ID_MENU = -2;
    public static final int ID_SEARCH = -3;

    private static final int KIND_BACK = 0;
    private static final int KIND_MENU = 1;
    private static final int KIND_SEARCH = 2;

    private static final int MASK = 0xff;

    private static final float UNIT = 100f;

    private static final float[] SOFT_POS = {0f, 0.3f, 0.6f, 0.85f, 1f};
    private static final float[] SOFT_ALPHA = {1f, 1f, 0.85f, 0.45f, 0f};

    private static final float TITLE_SP = 17.5f;

    private static final float TITLE_FADE_FRACTION = 0.6f;

    static final class Btn {
        int id;
        int kind;
        final Rect bounds = new Rect();
    }

    final Activity activity;
    private final float density;
    final int barPx;
    private final int slopPx;
    private final float iconScale;
    private final float shadowScale;

    final Btn backBtn = new Btn();
    final Btn menuBtn = new Btn();
    final Btn searchBtn = new Btn();
    private final List<Btn> visibleBtns = new ArrayList<Btn>();

    private boolean showBack = false;
    private boolean showMenu = false;
    private boolean showSearch = false;

    CharSequence title = "";

    private CharSequence altTitle;
    private View altAnchor;
    private boolean altActive = false;
    private float altP = 0f;
    private long altAnimTime = 0L;
    private static final int ALT_FADE_MS = 90;

    private Bitmap titleBmp;
    private final Paint titleBmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Rect titleBmpSrc = new Rect();
    private final RectF titleBmpDst = new RectF();
    private static final float TITLE_IMG_VPAD_DP = 4f;
    private int iconColor;
    private int textColor;
    private int pressColor;
    private int baseOverride;
    private boolean hasBaseOverride;

    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint.FontMetrics fontMetrics = new Paint.FontMetrics();
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint focusPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint surfacePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scrimPaint = new Paint();
    private final Paint blurPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect blurSrc = new Rect();
    private final Rect blurDst = new Rect();
    private Bitmap[] blurBmp;
    private Canvas[] blurCanvas;
    private int blurForWidth = -1;
    private boolean blurBroken = false;
    private long blurIntervalMs = BLUR_REAL_MS;
    private boolean blurValid = false;
    private boolean blurPending = false;
    private boolean blurMoving = false;
    private boolean blurDirty = true;
    private boolean blurEnabled = true;
    private boolean animEnabled = true;
    private long blurCaptureMs = 0L;
    private Bitmap[] blurFinal;
    private Canvas[] blurFinalCanvas;
    private int[][] blurPx;
    private int blurCur = 0;
    private boolean selfPass = false;
    private boolean progressTickPending = false;

    private static final int SNOW_CELL = 16;
    private static final int SNOW_SMALL = 3;
    private static final int SNOW_CELLS = 7;
    private static final int SNOW_MAX = 24;
    private static final long SNOW_FRAME_MS = 40L;
    private static final long SNOW_MAX_DT_MS = 100L;
    private static final long BLUR_SAFETY_SNOW_MS = 500L;
    private Bitmap snowBmp;
    private boolean snowBroken = false;
    private boolean snowEnabled = true;
    private boolean snowReady = false;
    private boolean snowTickPending = false;
    private boolean snowPass = false;
    private long snowLastMs = 0L;
    private int snowCount = 0;
    private final float[] snowX = new float[SNOW_MAX];
    private final float[] snowY = new float[SNOW_MAX];
    private final float[] snowVy = new float[SNOW_MAX];
    private final float[] snowPhase = new float[SNOW_MAX];
    private final float[] snowFreq = new float[SNOW_MAX];
    private final float[] snowAmp = new float[SNOW_MAX];
    private final float[] snowSize = new float[SNOW_MAX];
    private final int[] snowCell = new int[SNOW_MAX];
    private final Paint snowPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect snowSrc = new Rect();
    private final RectF snowDst = new RectF();
    private final Random snowRnd = new Random();

    private static final float SNOW_ALPHA = 0.4f;
    private static final float SNOW_SIZE_BY_HEIGHT = 0.33f;
    private static final float SNOW_SIZE_BY_WIDTH = 0.045f;
    private final Runnable snowTick = new Runnable() {
        public void run() {
            snowTickPending = false;
            selfPass = true;
            snowPass = true;
            invalidate();
        }
    };
    private final Runnable blurRefresh = new Runnable() {
        public void run() {
            blurPending = false;
            selfPass = true;
            invalidate();
        }
    };
    private final Runnable progressTick = new Runnable() {
        public void run() {
            progressTickPending = false;
            selfPass = true;
            invalidate();
        }
    };
    private final ViewTreeObserver.OnPreDrawListener preDrawListener =
            new ViewTreeObserver.OnPreDrawListener() {
                public boolean onPreDraw() {
                    sampleScrollFrame();
                    if (selfPass) {
                        selfPass = false;
                        return true;
                    }
                    if (blurBroken || !blurEnabled || getVisibility() != View.VISIBLE || getWidth() <= 0) return true;
                    blurDirty = true;
                    long age = SystemClock.uptimeMillis() - blurCaptureMs;
                    if (age >= blurIntervalMs) {
                        invalidate();
                    } else if (!blurPending) {
                        blurPending = true;
                        postDelayed(blurRefresh, blurIntervalMs - age);
                    }
                    return true;
                }
            };

    private static final long SCROLL_RECENT_MS = 120L;
    private long lastScrollMs = 0L;

    private boolean hasScrollRoom() {
        if (!(scrollTarget instanceof ViewGroup)) return true;
        ViewGroup g = (ViewGroup) scrollTarget;
        if (g.getChildCount() == 0 || g.getHeight() <= 0) return scrollRoomOk;
        View child = g.getChildAt(0);
        int range = child.getHeight() + g.getPaddingTop() + g.getPaddingBottom() - g.getHeight();
        return range >= barPx;
    }

    private void updateScrollRoom() {
        if (scrollTarget == null || mode != MODE_AUTO) return;
        boolean ok = hasScrollRoom();
        if (ok == scrollRoomOk) return;
        scrollRoomOk = ok;
        lastScrollY = scrollTarget.getScrollY();
        syncToScroll(lastScrollY);
        invalidate();
    }

    private void sampleScrollFrame() {
        updateScrollRoom();
        if (SystemClock.uptimeMillis() - lastScrollMs > SCROLL_RECENT_MS) return;
        if (PerfGuard.onMovingFrame(getContext())) {
            post(new Runnable() {
                public void run() {
                    refreshBlurEnabled();
                    refreshAnimEnabled();
                }
            });
        }
    }

    private final Path path = new Path();
    private final Paint progressFillPaint = new Paint();
    private final Paint progressTrackPaint = new Paint();
    private final Paint idleLinePaint = new Paint();

    private boolean progressVisible = false;
    private boolean progressIndeterminate = false;
    private int progressMax = 100;
    private int progressValue = 0;
    private long progressStart = 0L;

    private boolean dlVisible = false;
    private boolean dlIndeterminate = false;
    private int dlValue = 0;
    private long dlStart = 0L;

    private boolean layoutDirty = true;

    private CharSequence ellipsizedText;
    private CharSequence ellipsizedSource;
    private float ellipsizedAvail = -1f;

    private Btn pressed;

    private int mode = MODE_AUTO;
    private float hideP = 0f;
    private float hideTarget = 0f;
    private long lastAnimTime = 0L;
    private View scrollTarget;
    private int lastScrollY = 0;
    private int titleScrollPx = 0;
    private boolean scrollRoomOk = true;

    private final ViewTreeObserver.OnScrollChangedListener scrollListener =
            new ViewTreeObserver.OnScrollChangedListener() {
                public void onScrollChanged() {
                    handleScroll();
                }
            };

    GhostTitle(Activity activity) {
        super(activity);
        this.activity = activity;
        this.blurEnabled = Utils.isBlurEnabled(activity);
        this.animEnabled = Utils.isAnimEnabled(activity);
        this.density = activity.getResources().getDisplayMetrics().density;
        int barDp = heightDp(activity);
        this.barPx = heightPx(activity);
        this.slopPx = slopPx(activity);
        this.iconScale = Math.max(0.85f, Math.min(1f, barDp / 48f));
        this.shadowScale = barDp / (float) MAX_HEIGHT_DP;

        setFocusable(true);
        setFocusableInTouchMode(false);
        setClickable(true);

        backBtn.id = ID_BACK;
        backBtn.kind = KIND_BACK;
        menuBtn.id = ID_MENU;
        menuBtn.kind = KIND_MENU;
        searchBtn.id = ID_SEARCH;
        searchBtn.kind = KIND_SEARCH;

        textPaint.setTextSize(Math.max(TITLE_SP * activity.getResources().getDisplayMetrics().scaledDensity, 14f));
        textPaint.setTypeface(Theme.regularFont());

        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        strokePaint.setStrokeWidth(Math.max(2f * density, 2f));

        pressPaint.setStyle(Paint.Style.FILL);
        focusPaint.setStyle(Paint.Style.FILL);
        surfacePaint.setStyle(Paint.Style.FILL);

        progressFillPaint.setColor(Theme.PROGRESS_COLOR);
        idleLinePaint.setColor(Theme.PROGRESS_COLOR);
        progressTrackPaint.setColor((Theme.PROGRESS_COLOR & 0x00FFFFFF) | 0x33000000);

        refreshTheme();
    }

    public static int heightDp(Context c) {
        android.util.DisplayMetrics m = c.getResources().getDisplayMetrics();
        int dp = Math.round(m.heightPixels / m.density * HEIGHT_FRACTION);
        if (dp < MIN_HEIGHT_DP) dp = MIN_HEIGHT_DP;
        if (dp > MAX_HEIGHT_DP) dp = MAX_HEIGHT_DP;
        return dp;
    }

    public static int heightPx(Context c) {
        return (int) (heightDp(c) * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    private static int slopPx(Context c) {
        return (int) (TOUCH_SLOP_DP * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    public static void prepareWindow(Activity activity) {
        try {
            activity.requestWindowFeature(Window.FEATURE_NO_TITLE);
            Theme.applyWindow(activity);
        } catch (Exception e) {
        }
    }

    public static GhostTitle attach(Activity activity) {
        GhostTitle ghost = android.os.Build.VERSION.SDK_INT >= 16 ? new GhostTitle16(activity) : new GhostTitle(activity);
        ghost.setId(Utils.generateViewId());
        ghost.setTitle(activity.getTitle());
        ViewGroup content = (ViewGroup) activity.findViewById(android.R.id.content);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.FILL_PARENT, heightPx(activity) + slopPx(activity), Gravity.TOP);
        content.addView(ghost, lp);
        installMenuKeyHook(activity, ghost);
        return ghost;
    }

    private static void installMenuKeyHook(final Activity activity, final GhostTitle ghost) {
        try {
            final Window w = activity.getWindow();
            final Window.Callback orig = w.getCallback();
            if (orig == null || Proxy.isProxyClass(orig.getClass())) return;
            w.setCallback((Window.Callback) Proxy.newProxyInstance(
                    GhostTitle.class.getClassLoader(), new Class[]{Window.Callback.class},
                    new InvocationHandler() {
                        public Object invoke(Object proxy, Method m, Object[] a) throws Throwable {
                            if ("dispatchKeyEvent".equals(m.getName()) && a != null && a.length == 1
                                    && a[0] instanceof KeyEvent) {
                                KeyEvent e = (KeyEvent) a[0];
                                if (e.getKeyCode() == KeyEvent.KEYCODE_MENU) {
                                    if (e.getAction() == KeyEvent.ACTION_UP && (e.getFlags() & 0x20) == 0) {
                                        openMenu(activity);
                                    }
                                    return Boolean.TRUE;
                                }
                                if (e.getKeyCode() == KeyEvent.KEYCODE_SEARCH && ghost.showSearch
                                        && ghost.searchAction != null) {
                                    if (e.getAction() == KeyEvent.ACTION_UP && (e.getFlags() & 0x20) == 0) {
                                        ghost.fire(ghost.searchBtn);
                                    }
                                    return Boolean.TRUE;
                                }
                            }
                            try {
                                return m.invoke(orig, a);
                            } catch (InvocationTargetException ex) {
                                throw ex.getCause() != null ? ex.getCause() : ex;
                            }
                        }
                    }));
        } catch (Exception e) {
        }
    }

    public static View insertSpacer(LinearLayout parent, int color) {
        return insertSpacer(parent, color, heightPx(parent.getContext()));
    }

    public static View insertSpacer(LinearLayout parent, int color, int heightPx) {
        View spacer = new View(parent.getContext());
        spacer.setBackgroundColor(color);
        parent.addView(spacer, 0, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.FILL_PARENT, heightPx));
        return spacer;
    }

    public static int compactHeightPx(Context c) {
        return heightPx(c);
    }

    public GhostTitle setTitle(CharSequence t) {
        this.title = (t == null) ? "" : t;
        invalidate();
        return this;
    }

    public GhostTitle setTitleImage(int resId) {
        if (resId == 0) return this;
        try {
            Bitmap bmp = android.graphics.BitmapFactory.decodeResource(activity.getResources(), resId);
            if (bmp != null && bmp.getWidth() > 0 && bmp.getHeight() > 0) {
                titleBmp = bmp;
                invalidate();
            }
        } catch (Throwable t) {
        }
        return this;
    }

    public GhostTitle setAltTitle(CharSequence t, View anchor) {
        altTitle = t;
        altAnchor = anchor;
        updateAlt();
        invalidate();
        return this;
    }

    private boolean updateAlt() {
        boolean on = false;
        if (altTitle != null && altTitle.length() > 0 && altAnchor != null && scrollTarget != null
                && mode == MODE_AUTO && altAnchor.getHeight() > 0) {
            int top = 0;
            View v = altAnchor;
            while (v != null && v != scrollTarget) {
                top += v.getTop();
                if (!(v.getParent() instanceof View)) { top = 0; break; }
                v = (View) v.getParent();
            }
            on = v == scrollTarget && top + altAnchor.getHeight() - scrollTarget.getScrollY() <= barPx;
        }
        boolean changed = on != altActive;
        altActive = on;
        return changed;
    }

    public GhostTitle setBackVisible(boolean visible) {
        showBack = visible;
        layoutDirty = true;
        syncFocusable();
        invalidate();
        return this;
    }

    Runnable searchAction;

    public GhostTitle setSearchAction(Runnable action) {
        searchAction = action;
        syncFocusable();
        return this;
    }

    Runnable logoAction;
    boolean logoShown;
    private boolean logoPressed;
    final RectF logoHit = new RectF();

    public GhostTitle setLogoAction(Runnable action) {
        logoAction = action;
        syncFocusable();
        return this;
    }

    private boolean logoContains(float x, float y, float slop) {
        return logoShown && logoAction != null
                && x >= logoHit.left - slop && x < logoHit.right + slop
                && y >= 0f && y < barBottom() + slop;
    }

    public GhostTitle setSearchVisible(boolean visible) {
        showSearch = visible;
        layoutDirty = true;
        syncFocusable();
        invalidate();
        return this;
    }

    public GhostTitle setMenuVisible(boolean visible) {
        showMenu = visible;
        layoutDirty = true;
        syncFocusable();
        invalidate();
        return this;
    }

    public GhostTitle setSnowEnabled(boolean on) {
        if (on == snowEnabled) return this;
        snowEnabled = on;
        if (!on) {
            removeCallbacks(snowTick);
            snowTickPending = false;
            snowLastMs = 0L;
        }
        invalidate();
        return this;
    }

    public GhostTitle setMode(int m) {
        mode = m;
        if (m == MODE_NORMAL) {
            applyTarget(0f);
        } else if (m == MODE_HIDDEN) {
            applyTarget(1f);
        } else if (scrollTarget != null) {
            lastScrollY = scrollTarget.getScrollY();
            syncToScroll(lastScrollY);
        }
        return this;
    }

    public GhostTitle trackScroll(View v) {
        scrollTarget = v;
        scrollRoomOk = true;
        lastScrollY = (v != null) ? v.getScrollY() : 0;
        if (mode == MODE_AUTO) syncToScroll(lastScrollY);
        return this;
    }

    public GhostTitle setBaseColor(int color) {
        baseOverride = color;
        hasBaseOverride = true;
        buildShaders();
        invalidate();
        return this;
    }

    public GhostTitle showProgress(int max) {
        progressMax = Math.max(1, max);
        progressValue = 0;
        progressIndeterminate = false;
        progressVisible = true;
        progressStart = SystemClock.uptimeMillis();
        invalidate();
        return this;
    }

    public GhostTitle showProgressIndeterminate() {
        progressIndeterminate = true;
        progressVisible = true;
        progressStart = SystemClock.uptimeMillis();
        invalidate();
        return this;
    }

    public GhostTitle setProgress(int value) {
        progressValue = Math.max(0, Math.min(progressMax, value));
        progressIndeterminate = false;
        progressVisible = true;
        invalidate();
        return this;
    }

    public GhostTitle hideProgress() {
        if (!progressVisible) return this;
        progressVisible = false;
        invalidate();
        return this;
    }

    public GhostTitle setDownloadProgress(int percent, boolean indeterminate) {
        int value = Math.max(0, Math.min(100, percent));
        if (dlVisible && dlIndeterminate == indeterminate && dlValue == value) return this;
        if (!dlVisible || dlIndeterminate != indeterminate) dlStart = SystemClock.uptimeMillis();
        dlVisible = true;
        dlIndeterminate = indeterminate;
        dlValue = value;
        invalidate();
        return this;
    }

    public GhostTitle clearDownloadProgress() {
        if (!dlVisible) return this;
        dlVisible = false;
        invalidate();
        return this;
    }

    public void refreshTheme() {
        iconColor = Theme.textPrimary();
        textColor = iconColor;
        pressColor = Theme.listItemPressed();

        buildShaders();
        invalidate();
    }

    private static Shader softShader(int r, int g, int b, int alpha) {
        int[] colors = new int[SOFT_POS.length];
        for (int i = 0; i < colors.length; i++) {
            colors[i] = Color.argb((int) (alpha * SOFT_ALPHA[i] + 0.5f), r, g, b);
        }
        return new RadialGradient(0f, 0f, UNIT, colors, SOFT_POS, Shader.TileMode.CLAMP);
    }

    private void buildShaders() {
        int base = hasBaseOverride ? baseOverride : Theme.windowBackground();

        surfacePaint.setShader(null);
        surfacePaint.setColor(base | 0xFF000000);

        pressPaint.setShader(softShader(Color.red(pressColor), Color.green(pressColor),
                Color.blue(pressColor), 255));
        int fc = Theme.listItemFocused();
        focusPaint.setShader(softShader(Color.red(fc), Color.green(fc), Color.blue(fc), 255));
        buildScrim();
    }

    private void buildScrim() {
        float h = SCRIM_HEIGHT_DP * density;
        scrimPaint.setShader(new LinearGradient(0f, 0f, 0f, h,
                Color.argb(SCRIM_ALPHA, 0, 0, 0),
                Color.argb(0, 0, 0, 0), Shader.TileMode.CLAMP));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnScrollChangedListener(scrollListener);
        getViewTreeObserver().addOnPreDrawListener(preDrawListener);
        PerfGuard.onScreenAttached();
        blurDirty = true;
        refreshBlurEnabled();
        refreshAnimEnabled();
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (hasWindowFocus) {
            refreshBlurEnabled();
            refreshAnimEnabled();
        }
        if (!hasWindowFocus && keyPressed) {
            keyPressed = false;
            invalidate();
        }
    }

    public int lineAlpha() {
        return (blurEnabled && !blurBroken) ? 255 - GLASS_SEE_THROUGH : 255;
    }

    public void refreshAnimEnabled() {
        boolean on = Utils.isAnimEnabled(getContext());
        if (on == animEnabled) return;
        animEnabled = on;
        if (!on) {
            hideP = hideTarget;
            lastAnimTime = 0L;
            removeCallbacks(snowTick);
            snowTickPending = false;
            snowLastMs = 0L;
        }
        invalidate();
    }

    public void refreshBlurEnabled() {
        boolean on = Utils.isBlurEnabled(getContext());
        if (on == blurEnabled) return;
        blurEnabled = on;
        blurDirty = true;
        if (!on) {
            removeCallbacks(blurRefresh);
            blurPending = false;
            blurMoving = false;
        }
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(blurRefresh);
        blurPending = false;
        ViewTreeObserver o = getViewTreeObserver();
        if (o.isAlive()) {
            o.removeOnScrollChangedListener(scrollListener);
            o.removeOnPreDrawListener(preDrawListener);
        }
        removeCallbacks(progressTick);
        progressTickPending = false;
        removeCallbacks(snowTick);
        snowTickPending = false;
        snowLastMs = 0L;
        snowReady = false;
        if (snowBmp != null) {
            snowBmp.recycle();
            snowBmp = null;
        }
        super.onDetachedFromWindow();
    }

    private void applyTarget(float t) {
        hideTarget = t;
        if (getWidth() == 0 || !animEnabled) {
            hideP = t;
        }
        invalidate();
    }

    private void handleScroll() {
        if (scrollTarget == null) return;
        int y = scrollTarget.getScrollY();
        if (updateAlt()) invalidate();
        if (y != lastScrollY) lastScrollMs = SystemClock.uptimeMillis();
        if (mode != MODE_AUTO) {
            lastScrollY = y;
            invalidate();
            return;
        }
        if (y == lastScrollY) return;
        lastScrollY = y;
        updateScrollRoom();
        syncToScroll(y);
    }

    private void syncToScroll(int y) {
        if (!scrollRoomOk) y = 0;
        float p = (y <= 0) ? 0f : Math.min(1f, y / (float) barPx);
        int oldPx = titleScrollPx;
        titleScrollPx = (y <= 0) ? 0 : Math.min(y, barPx);
        hideP = p;
        hideTarget = p;
        lastAnimTime = 0L;

        if (titleScrollPx != oldPx || mode != MODE_AUTO) invalidate();
    }

    private void stepAnimation() {
        if (hideP == hideTarget) {
            lastAnimTime = 0L;
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (lastAnimTime == 0L) lastAnimTime = now;
        float step = (now - lastAnimTime) / (float) ANIM_MS;
        lastAnimTime = now;
        if (hideP < hideTarget) {
            hideP = Math.min(hideTarget, hideP + step);
        } else {
            hideP = Math.max(hideTarget, hideP - step);
        }
        invalidate();
    }

    private void stepAltFade() {
        float target = altActive ? 1f : 0f;
        if (!animEnabled || getWidth() == 0) {
            altP = target;
            altAnimTime = 0L;
            return;
        }
        if (altP == target) {
            altAnimTime = 0L;
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (altAnimTime == 0L) altAnimTime = now;
        float step = (now - altAnimTime) / (float) ALT_FADE_MS;
        altAnimTime = now;
        if (altP < target) altP = Math.min(target, altP + step);
        else altP = Math.max(target, altP - step);
        invalidate();
    }

    private float hidden() {
        if (mode == MODE_AUTO) return hideP;
        return hideP * hideP * (3f - 2f * hideP);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        layoutDirty = true;
        snowReady = false;
    }

    private void ensureLayout() {
        if (!layoutDirty) return;
        layoutDirty = false;

        int w = getWidth();
        int h = barPx + slopPx;

        int btnW = (int) ((w / density <= 320f ? 44 : 48) * density);
        int edge = (int) (4 * density);

        int leftX = edge;
        if (showBack) {
            backBtn.bounds.set(leftX, 0, leftX + btnW, h);
            leftX += btnW;
        }

        int rightX = w - edge;
        if (showMenu) {
            menuBtn.bounds.set(rightX - btnW, 0, rightX, h);
            rightX -= btnW;
        }
        if (showSearch) searchBtn.bounds.set(rightX - btnW, 0, rightX, h);

        visibleBtns.clear();
        if (showBack) visibleBtns.add(backBtn);
        if (showSearch) visibleBtns.add(searchBtn);
        if (showMenu) visibleBtns.add(menuBtn);
    }

    List<Btn> visibleButtons() {
        ensureLayout();
        return visibleBtns;
    }

    private CharSequence currentTitle() {
        return (altActive || altP > 0f) ? altTitle : title;
    }

    private CharSequence ellipsizedTitle(float avail) {
        if (ellipsizedText != null && ellipsizedSource == currentTitle() && ellipsizedAvail == avail) {
            return ellipsizedText;
        }
        ellipsizedSource = currentTitle();
        ellipsizedAvail = avail;
        ellipsizedText = TextUtils.ellipsize(currentTitle(), textPaint, avail, TextUtils.TruncateAt.END);
        return ellipsizedText;
    }

    @Override
    protected void onDraw(Canvas c) {
        stepAnimation();
        updateAlt();
        stepAltFade();
        float hid = hidden();
        int w = getWidth();
        int h = barPx;
        validateFocusTarget();
        final boolean showFocus = isFocused() && focusTarget >= 0;

        drawBlurBackdrop(c, w, h);
        surfacePaint.setAlpha((blurEnabled && !blurBroken) ? 255 - GLASS_SEE_THROUGH : 255);
        c.drawRect(0f, 0f, w, h, surfacePaint);
        c.drawRect(0f, 0f, w, SCRIM_HEIGHT_DP * density, scrimPaint);

        if (animEnabled && snowEnabled && !snowBroken && Theme.isDark() && snowSeason() && (mode == MODE_AUTO || hid < 1f)) {
            drawSnow(c, w, h);
        }
        snowPass = false;

        List<Btn> buttons = visibleButtons();

        float btnCy = h / 2f;
        float btnShadowR = 24f * density * shadowScale;

        float cy;
        int titleAlpha;
        if (mode == MODE_AUTO) {

            cy = h / 2f - titleScrollPx;
            float fade = 1f;
            if (animEnabled) fade = 1f - Math.min(1f, titleScrollPx / (h * TITLE_FADE_FRACTION));
            fade = Math.round(fade * TITLE_FADE_STEPS) / (float) TITLE_FADE_STEPS;
            titleAlpha = (int) (255 * fade + 0.5f);
        } else {
            cy = h / 2f - hid * h * 0.6f;
            titleAlpha = (int) (255 * (1f - hid));
        }
        if (!altActive && titleAlpha > 0) altP = 0f;
        if (altActive || altP > 0f) {
            cy = h / 2f;
            titleAlpha = (int) (255 * altP + 0.5f);
        }

        CharSequence text = null;
        float titleX = 0f;
        logoShown = false;
        if (titleBmp != null) {
            if (titleAlpha > 0) {
                float vpad = TITLE_IMG_VPAD_DP * density;
                float left = showBack ? 72f * density : 2f * vpad;
                float right = w - 16f * density;
                for (int i = 0; i < buttons.size(); i++) {
                    Btn b = buttons.get(i);
                    if (b != backBtn) right = Math.min(right, b.bounds.left);
                }
                float ih = h - 2f * vpad;
                float iw = ih * titleBmp.getWidth() / titleBmp.getHeight();
                if (left + iw > right) {
                    iw = Math.max(0f, right - left);
                    ih = iw * titleBmp.getHeight() / titleBmp.getWidth();
                }
                float top = cy - ih / 2f;
                titleBmpSrc.set(0, 0, titleBmp.getWidth(), titleBmp.getHeight());
                titleBmpDst.set(left, top, left + iw, top + ih);
                titleBmpPaint.setAlpha(titleAlpha);
                if (iw > 0f) {
                    if (showFocus && focusTarget == T_LOGO && logoAction != null) {
                        float lrx = iw / 2f + 14f * density;
                        drawSoft(c, keyPressed ? pressPaint : focusPaint, left + iw / 2f, h / 2f, lrx, h * 0.5f);
                    }
                    c.drawBitmap(titleBmp, titleBmpSrc, titleBmpDst, titleBmpPaint);
                    logoHit.set(left, top, left + iw, top + ih);
                    logoShown = true;
                }
            }
        } else if (currentTitle() != null && currentTitle().length() > 0 && titleAlpha > 0) {

            float textX = showBack ? 72f * density : 16f * density;
            float limit = w - 16f * density;
            for (int i = 0; i < buttons.size(); i++) {
                Btn b = buttons.get(i);
                if (b != backBtn) limit = Math.min(limit, b.bounds.left);
            }
            float avail = limit - textX;
            if (avail < 0f) avail = 0f;
            textPaint.setColor(textColor);
            textPaint.setAlpha((textColor >>> 24) * titleAlpha / 255);
            text = ellipsizedTitle(avail);

            titleX = textX;
        }

        for (int i = 0; i < buttons.size(); i++) {
            Btn b = buttons.get(i);
            float bx = b.bounds.centerX();
            float by = btnCy;
            if (b == pressed || (showFocus && keyPressed && focusTarget == targetOf(b))) {
                drawSoft(c, pressPaint, bx, by, btnShadowR, btnShadowR);
            } else if (showFocus && focusTarget == targetOf(b)) {
                drawSoft(c, focusPaint, bx, by, btnShadowR, btnShadowR);
            }
            drawIcon(c, b, bx, by);
        }

        if (text != null) {
            textPaint.getFontMetrics(fontMetrics);
            float baseline = cy - (fontMetrics.ascent + fontMetrics.descent) / 2f;
            if (baseline + fontMetrics.descent > 0f) {
                c.drawText(text, 0, text.length(), titleX, baseline, textPaint);
            }
        }

        drawProgress(c, w);
    }

    private static final long SNOW_SEASON_CHECK_MS = 60L * 60L * 1000L;
    private long snowSeasonCheckedAt = 0L;
    private boolean snowSeasonOn = false;

    private boolean snowSeason() {
        long now = System.currentTimeMillis();
        if (snowSeasonCheckedAt == 0L || now - snowSeasonCheckedAt >= SNOW_SEASON_CHECK_MS
                || now < snowSeasonCheckedAt) {
            snowSeasonCheckedAt = now;
            int m = java.util.Calendar.getInstance().get(java.util.Calendar.MONTH);
            snowSeasonOn = m == java.util.Calendar.NOVEMBER || m == java.util.Calendar.DECEMBER
                    || m == java.util.Calendar.JANUARY || m == java.util.Calendar.FEBRUARY;
        }
        return snowSeasonOn;
    }

    private void respawnFlake(int i, int w, int h, boolean anywhere) {
        Random r = snowRnd;
        float depth = r.nextFloat();
        boolean large = depth >= 0.5f;
        snowCell[i] = large ? SNOW_SMALL + r.nextInt(SNOW_CELLS - SNOW_SMALL) : r.nextInt(SNOW_SMALL);
        float scale = large ? 0.69f + 0.29f * (depth - 0.5f) * 2f : 0.68f + 0.25f * depth * 2f;
        float base = 0.5f * (h * SNOW_SIZE_BY_HEIGHT + w * SNOW_SIZE_BY_WIDTH);
        snowSize[i] = base * scale;
        snowVy[i] = (14f + 20f * depth) * density / 1000f;
        snowAmp[i] = (2f + 5f * r.nextFloat()) * density;
        snowFreq[i] = (0.9f + 1.3f * r.nextFloat()) / 1000f;
        snowPhase[i] = r.nextFloat() * 6.2831855f;
        snowX[i] = r.nextFloat() * w;
        snowY[i] = anywhere ? r.nextFloat() * h : -snowSize[i] * 0.5f;
    }

    private void drawSnow(Canvas c, int w, int h) {
        if (w <= 0 || h <= 0) return;
        if (snowBmp == null) {
            try {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inScaled = false;
                snowBmp = BitmapFactory.decodeResource(getResources(), R.drawable.snow_sprites, o);
            } catch (Throwable t) {
                snowBmp = null;
            }
            if (snowBmp == null) {
                snowBroken = true;
                return;
            }
            snowReady = false;
        }
        if (!snowReady) {
            int n = Math.round(w / density / 20f);
            snowCount = Math.max(8, Math.min(SNOW_MAX, n));
            for (int i = 0; i < snowCount; i++) respawnFlake(i, w, h, true);
            snowLastMs = 0L;
            snowReady = true;
        }

        long now = SystemClock.uptimeMillis();
        long dt = snowLastMs == 0L ? SNOW_FRAME_MS : now - snowLastMs;
        if (dt > SNOW_MAX_DT_MS) dt = SNOW_MAX_DT_MS;
        if (snowPass || snowLastMs == 0L) snowLastMs = now;
        else dt = 0L;

        c.save();
        c.clipRect(0f, 0f, w, h);
        snowPaint.setAlpha((int) (255f * SNOW_ALPHA + 0.5f));
        for (int i = 0; i < snowCount; i++) {
            if (dt > 0L) {
                snowY[i] += snowVy[i] * dt;
                snowPhase[i] += snowFreq[i] * dt;
                if (snowY[i] - snowSize[i] * 0.5f > h) respawnFlake(i, w, h, false);
            }
            float x = snowX[i] + snowAmp[i] * (float) Math.sin(snowPhase[i]);
            float y = snowY[i];
            float half = snowSize[i] * 0.5f;
            snowSrc.set(snowCell[i] * SNOW_CELL, 0, (snowCell[i] + 1) * SNOW_CELL, SNOW_CELL);
            snowDst.set(x - half, y - half, x + half, y + half);
            c.drawBitmap(snowBmp, snowSrc, snowDst, snowPaint);
        }
        c.restore();

        if (!snowTickPending) {
            snowTickPending = true;
            postDelayed(snowTick, SNOW_FRAME_MS);
        }
    }

    private boolean ensureBlurBuffers(int w) {
        if (blurBmp != null && blurForWidth == w) return true;
        blurBmp = null;
        blurCanvas = null;
        blurFinal = null;
        blurFinalCanvas = null;
        blurPx = null;
        blurValid = false;
        blurMoving = false;
        if (w <= 0 || barPx <= 0) return false;
        int bw = Math.max(2, (w + BLUR_FIRST_DIV - 1) / BLUR_FIRST_DIV);
        int bh = Math.max(2, (barPx + BLUR_FIRST_DIV - 1) / BLUR_FIRST_DIV);
        Bitmap[] b = new Bitmap[BLUR_STEPS + 1];
        Canvas[] cv = new Canvas[BLUR_STEPS + 1];
        for (int i = 0; i <= BLUR_STEPS; i++) {
            b[i] = Bitmap.createBitmap(bw, bh, Bitmap.Config.RGB_565);
            cv[i] = new Canvas(b[i]);
            bw = Math.max(2, bw / 2);
            bh = Math.max(2, bh / 2);
        }
        blurBmp = b;
        blurCanvas = cv;
        int fw = b[BLUR_STEPS].getWidth();
        int fh = b[BLUR_STEPS].getHeight();
        blurFinal = new Bitmap[2];
        blurFinalCanvas = new Canvas[2];
        blurPx = new int[2][fw * fh];
        for (int i = 0; i < 2; i++) {
            blurFinal[i] = Bitmap.createBitmap(fw, fh, Bitmap.Config.RGB_565);
            blurFinalCanvas[i] = new Canvas(blurFinal[i]);
        }
        blurForWidth = w;
        return true;
    }

    private void drawBlurBackdrop(Canvas c, int w, int h) {
        if (blurBroken || !blurEnabled) return;
        try {
            if (!ensureBlurBuffers(w)) return;
            ViewGroup parent = (ViewGroup) getParent();
            if (parent == null) return;

            long now = SystemClock.uptimeMillis();
            long age = now - blurCaptureMs;
            boolean captured = false;
            long safety = snowPass ? BLUR_SAFETY_SNOW_MS : BLUR_SAFETY_MS;
            if (!blurValid || ((blurDirty || age >= safety) && age >= blurIntervalMs)) {
                blurDirty = false;
                long t0 = SystemClock.uptimeMillis();
                captureBlur(parent, w, h);
                long cost = SystemClock.uptimeMillis() - t0;
                blurCaptureMs = now;
                captured = true;
                long want = cost * 3L;
                blurIntervalMs = want < BLUR_REAL_MS ? BLUR_REAL_MS : (want > BLUR_MAX_MS ? BLUR_MAX_MS : want);
            }

            float a = 1f;
            if (blurMoving) a = Math.min(1f, (now - blurCaptureMs) / (float) blurIntervalMs);
            Bitmap cur = blurFinal[blurCur];
            Bitmap prev = blurFinal[1 - blurCur];
            blurSrc.set(0, 0, cur.getWidth(), cur.getHeight());
            blurDst.set(0, 0, w, h);
            if (a < 1f) {
                blurPaint.setAlpha(255);
                c.drawBitmap(prev, blurSrc, blurDst, blurPaint);
            }
            blurPaint.setAlpha(a < 1f ? (int) (a * 255f + 0.5f) : 255);
            c.drawBitmap(cur, blurSrc, blurDst, blurPaint);

            if (blurMoving && a >= 1f && !captured) blurMoving = false;
            long delay = -1L;
            if (blurMoving) delay = BLUR_TICK_MS;
            if (blurDirty && !captured) {
                long rest = Math.max(1L, blurIntervalMs - age);
                delay = (delay < 0L) ? rest : Math.min(delay, rest);
            }
            if (delay > 0L && !blurPending) {
                blurPending = true;
                postDelayed(blurRefresh, delay);
            }
        } catch (Throwable t) {
            blurBroken = true;
        }
    }

    private void captureBlur(ViewGroup parent, int w, int h) {
        Bitmap b0 = blurBmp[0];
        Canvas c0 = blurCanvas[0];
        c0.drawColor(Theme.windowBackground() | 0xFF000000);
        c0.save();
        c0.scale(b0.getWidth() / (float) w, b0.getHeight() / (float) h);
        int self = parent.indexOfChild(this);
        int myTop = getTop();
        for (int i = 0; i < self; i++) {
            View v = parent.getChildAt(i);
            if (v.getVisibility() != View.VISIBLE) continue;

            if (v.getBottom() <= myTop || v.getTop() >= myTop + h) continue;
            c0.save();
            c0.translate(v.getLeft() - v.getScrollX() - getLeft(), v.getTop() - v.getScrollY() - myTop);
            v.draw(c0);
            c0.restore();
        }
        c0.restore();

        blurPaint.setAlpha(255);
        for (int i = 1; i <= BLUR_STEPS; i++) {
            Bitmap src = blurBmp[i - 1];
            Bitmap dst = blurBmp[i];
            blurSrc.set(0, 0, src.getWidth(), src.getHeight());
            blurDst.set(0, 0, dst.getWidth(), dst.getHeight());
            blurCanvas[i].drawBitmap(src, blurSrc, blurDst, blurPaint);
        }

        Bitmap last = blurBmp[BLUR_STEPS];
        int fw = last.getWidth();
        int fh = last.getHeight();
        if (!blurValid) {
            blurFinalCanvas[0].drawBitmap(last, 0f, 0f, null);
            blurFinalCanvas[1].drawBitmap(last, 0f, 0f, null);
            blurCur = 0;
            blurValid = true;
            blurMoving = false;
            return;
        }
        int prevIdx = blurCur;
        blurCur = 1 - blurCur;
        blurFinalCanvas[blurCur].drawBitmap(last, 0f, 0f, null);
        blurFinal[prevIdx].getPixels(blurPx[prevIdx], 0, fw, 0, 0, fw, fh);
        blurFinal[blurCur].getPixels(blurPx[blurCur], 0, fw, 0, 0, fw, fh);
        boolean same = true;
        int[] pa = blurPx[prevIdx];
        int[] pb = blurPx[blurCur];
        for (int i = 0; i < pa.length; i++) {
            if (pa[i] != pb[i]) { same = false; break; }
        }
        blurMoving = !same;
    }

    private void drawProgress(Canvas c, int w) {
        if (w <= 0) return;
        boolean dl = dlVisible;
        float top = barBottom();
        float bottom = top + Math.max(PROGRESS_DP * density, 2f);

        if (!dl && !progressVisible) {
            idleLinePaint.setAlpha(surfacePaint.getAlpha());
            c.drawRect(0f, top, w, bottom, idleLinePaint);
            return;
        }

        progressFillPaint.setAlpha(surfacePaint.getAlpha());
        c.drawRect(0f, top, w, bottom, progressTrackPaint);

        boolean indeterminate = dl ? dlIndeterminate : progressIndeterminate;
        int value = dl ? dlValue : progressValue;
        int max = dl ? 100 : progressMax;
        long start = dl ? dlStart : progressStart;

        if (indeterminate) {
            float seg = w * 0.35f;
            float t = ((SystemClock.uptimeMillis() - start) % SWEEP_MS) / (float) SWEEP_MS;
            float left = -seg + t * (w + seg);
            c.save();
            c.clipRect(0f, top, w, bottom);
            c.drawRect(left, top, left + seg, bottom, progressFillPaint);
            c.restore();
            if (!progressTickPending) {
                progressTickPending = true;
                Utils.postFrame(this, progressTick);
            }
        } else if (value > 0) {
            c.drawRect(0f, top, w * (value / (float) max), bottom, progressFillPaint);
        }
    }

    private void drawSoft(Canvas c, Paint paint, float cx, float cy, float rx, float ry) {
        c.save();
        c.translate(cx, cy);
        c.scale(rx / UNIT, ry / UNIT);
        c.drawCircle(0f, 0f, UNIT, paint);
        c.restore();
    }

    private void drawIcon(Canvas c, Btn b, float cx, float cy) {
        float d = density * iconScale;
        strokePaint.setColor(iconColor);
        if (b.kind == KIND_BACK) {
            path.reset();
            path.moveTo(cx + 9f * d, cy);
            path.lineTo(cx - 9f * d, cy);
            path.moveTo(cx - 1f * d, cy - 8f * d);
            path.lineTo(cx - 9f * d, cy);
            path.lineTo(cx - 1f * d, cy + 8f * d);
            c.drawPath(path, strokePaint);
        } else if (b.kind == KIND_SEARCH) {
            c.drawCircle(cx - 2f * d, cy - 2f * d, 6.5f * d, strokePaint);
            c.drawLine(cx + 2.7f * d, cy + 2.7f * d, cx + 8.5f * d, cy + 8.5f * d, strokePaint);
        } else if (b.kind == KIND_MENU) {
            float gap = 6.5f * d;
            float radius = 1.9f * d;
            Paint.Style oldStyle = strokePaint.getStyle();
            strokePaint.setStyle(Paint.Style.FILL);
            c.drawCircle(cx, cy - gap, radius, strokePaint);
            c.drawCircle(cx, cy, radius, strokePaint);
            c.drawCircle(cx, cy + gap, radius, strokePaint);
            strokePaint.setStyle(oldStyle);
        }
    }

    private float barBottom() {
        return barPx;
    }

    private boolean contains(Btn b, float x, float y, int slop) {
        Rect r = b.bounds;
        int bottom = (int) barBottom() + slopPx;
        int ex = Math.max(0, ((int) (48 * density) - r.width()) / 2);
        return x >= r.left - ex - slop && x < r.right + ex + slop && y >= r.top - slop && y < bottom + slop;
    }

    private Btn hit(float x, float y, int slop) {
        List<Btn> buttons = visibleButtons();
        for (int i = 0; i < buttons.size(); i++) {
            Btn b = buttons.get(i);
            if (contains(b, x, y, slop)) {
                return b;
            }
        }
        return null;
    }

    private void setPressedBtn(Btn b) {
        if (pressed != b) {
            pressed = b;
            invalidate();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getAction() & MASK;
        float x = e.getX();
        float y = e.getY();

        switch (action) {
            case MotionEvent.ACTION_DOWN: {

                Btn down = hit(x, y, 0);
                setPressedBtn(down);
                logoPressed = down == null && logoContains(x, y, slopPx);
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (logoPressed && !logoContains(x, y, 16 * density)) logoPressed = false;
                if (pressed == null) return true;
                boolean inside = contains(pressed, x, y, (int) (16 * density));
                if (!inside) {
                    setPressedBtn(null);
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                Btn b = pressed;
                setPressedBtn(null);
                boolean logoFire = logoPressed && logoContains(x, y, 16 * density);
                logoPressed = false;
                if (b != null) {
                    fire(b);
                } else if (logoFire) {
                    playSoundEffect(SoundEffectConstants.CLICK);
                    logoAction.run();
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                setPressedBtn(null);
                logoPressed = false;
                return true;
            default:
                return true;
        }
    }

    private static final int T_BACK = 0;
    private static final int T_LOGO = 1;
    private static final int T_SEARCH = 2;
    private static final int T_MENU = 3;
    private static final int T_COUNT = 4;

    private int focusTarget = -1;
    private boolean keyPressed = false;

    private boolean hasAnyTarget() {
        return showBack || showMenu || (showSearch && searchAction != null) || (logoAction != null);
    }

    private void syncFocusable() {
        boolean want = hasAnyTarget();
        if (want != isFocusable()) {
            setFocusable(want);
            setFocusableInTouchMode(false);
        }
        if (!want) focusTarget = -1;
    }

    private void validateFocusTarget() {
        if (focusTarget < 0 || targetAvailable(focusTarget)) return;
        int n = stepTarget(focusTarget, -1);
        if (n < 0) n = stepTarget(focusTarget, 1);
        if (n < 0) n = stepTarget(-1, 1);
        focusTarget = n;
        keyPressed = false;
    }


    private int targetOf(Btn b) {
        if (b == backBtn) return T_BACK;
        if (b == searchBtn) return T_SEARCH;
        if (b == menuBtn) return T_MENU;
        return -1;
    }

    private boolean targetAvailable(int t) {
        ensureLayout();
        switch (t) {
            case T_BACK: return showBack;
            case T_LOGO: return logoShown && logoAction != null;
            case T_SEARCH: return showSearch && searchAction != null;
            case T_MENU: return showMenu;
            default: return false;
        }
    }

    private int stepTarget(int from, int dir) {
        for (int t = from + dir; t >= 0 && t < T_COUNT; t += dir) {
            if (targetAvailable(t)) return t;
        }
        return -1;
    }

    private float targetCenterX(int t) {
        switch (t) {
            case T_BACK: return backBtn.bounds.centerX();
            case T_LOGO: return logoHit.centerX();
            case T_SEARCH: return searchBtn.bounds.centerX();
            default: return menuBtn.bounds.centerX();
        }
    }

    private boolean targetBounds(int t, Rect out) {
        if (t < 0 || !targetAvailable(t)) return false;
        int h = barPx;
        switch (t) {
            case T_BACK: out.set(backBtn.bounds.left, 0, backBtn.bounds.right, h); return true;
            case T_SEARCH: out.set(searchBtn.bounds.left, 0, searchBtn.bounds.right, h); return true;
            case T_MENU: out.set(menuBtn.bounds.left, 0, menuBtn.bounds.right, h); return true;
            default:
                out.set((int) logoHit.left, 0, (int) logoHit.right, h);
                return true;
        }
    }

    private int pickTarget(int direction, Rect from) {
        int first = stepTarget(-1, 1);
        if (first < 0) return -1;
        int last = stepTarget(T_COUNT, -1);
        if (direction == View.FOCUS_LEFT || direction == View.FOCUS_BACKWARD) return last;
        if (direction == View.FOCUS_RIGHT || direction == View.FOCUS_FORWARD) return first;
        if (from != null) {
            float cx = from.centerX();
            int best = first;
            float bestD = Float.MAX_VALUE;
            for (int t = 0; t < T_COUNT; t++) {
                if (!targetAvailable(t)) continue;
                float d = Math.abs(targetCenterX(t) - cx);
                if (d < bestD) {
                    bestD = d;
                    best = t;
                }
            }
            return best;
        }
        return first;
    }

    private void setFocusTarget(int t) {
        if (t == focusTarget) return;
        focusTarget = t;
        keyPressed = false;
        invalidate();
    }

    @Override
    protected void onFocusChanged(boolean gainFocus, int direction, Rect previouslyFocusedRect) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect);
        keyPressed = false;
        focusTarget = gainFocus ? pickTarget(direction, previouslyFocusedRect) : -1;
        invalidate();
    }

    @Override
    public void getFocusedRect(Rect r) {
        if (!(isFocused() && targetBounds(focusTarget, r))) super.getFocusedRect(r);
    }

    private static boolean isActivateKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == 160 || keyCode == 96;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        validateFocusTarget();
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
            int n = stepTarget(focusTarget < 0 ? T_COUNT : focusTarget, -1);
            if (n < 0) return focusTarget >= 0;
            setFocusTarget(n);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            int n = stepTarget(focusTarget < 0 ? -1 : focusTarget, 1);
            if (n < 0) return focusTarget >= 0;
            setFocusTarget(n);
            return true;
        }
        if (isActivateKey(keyCode)) {
            if (focusTarget >= 0 && event.getRepeatCount() == 0) {
                keyPressed = true;
                invalidate();
            }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (isActivateKey(keyCode)) {
            boolean was = keyPressed;
            keyPressed = false;
            invalidate();
            validateFocusTarget();
            if (was && focusTarget >= 0) activateTarget(focusTarget);
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    private void activateTarget(int t) {
        if (t == T_BACK) {
            fire(backBtn);
        } else if (t == T_SEARCH) {
            fire(searchBtn);
        } else if (t == T_MENU) {
            fire(menuBtn);
        } else if (t == T_LOGO && logoAction != null) {
            playSoundEffect(SoundEffectConstants.CLICK);
            logoAction.run();
        }
    }

    void fire(Btn b) {
        if (b.id == ID_SEARCH && searchAction == null) return;
        playSoundEffect(SoundEffectConstants.CLICK);
        if (b.id == ID_BACK) {
            activity.finish();
        } else if (b.id == ID_MENU) {
            openMenu(activity);
        } else if (b.id == ID_SEARCH) {
            searchAction.run();
        }
    }

    static void openMenu(Activity activity) {
        if (PopupMenuCompat.show(activity)) {
            return;
        }
        activity.openOptionsMenu();
    }


    static final int VID_BACK = 1;
    static final int VID_MENU = 2;
    static final int VID_SEARCH = 3;
    static final int VID_LOGO = 4;

    Btn btnForVirtualId(int vid) {
        if (vid == VID_BACK) return backBtn;
        if (vid == VID_MENU) return menuBtn;
        if (vid == VID_SEARCH) return searchBtn;
        return null;
    }

    int virtualIdFor(Btn b) {
        if (b == backBtn) return VID_BACK;
        if (b == menuBtn) return VID_MENU;
        return VID_SEARCH;
    }

    CharSequence labelForVirtualId(int vid) {
        switch (vid) {
            case VID_BACK: return activity.getString(R.string.desc_back);
            case VID_MENU: return activity.getString(R.string.desc_menu);
            case VID_SEARCH: return activity.getString(R.string.desc_search);
            default: return activity.getString(R.string.desc_logo);
        }
    }
}
