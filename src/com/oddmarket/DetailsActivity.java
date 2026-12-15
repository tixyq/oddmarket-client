package com.oddmarket;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.text.Html;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.Gallery;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ScrollView;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Path;
import android.graphics.drawable.Drawable;
import java.util.ArrayList;
import org.json.JSONArray;
import org.json.JSONObject;

public class DetailsActivity extends Activity {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(Utils.applyLocale(newBase));
    }

    Handler handler = new Handler();
    private String currentPkg = "";
    private WebView reviewsWebView;
    private Runnable reviewsTimeoutRunnable;

    private AccountManager.Cancelable pendingReviewsAccountCheck;

    private static final int REVIEWS_LOAD_TIMEOUT_MS = 12000;
    private String siteVersion = "";
    private String downloadUrl = "";
    private String appName = "";

    private Button btnDownload;

    private volatile boolean destroyed = false;
    private AlertDialog versionDialog;
    private boolean tabletLayout = false;
    private boolean twoPane = false;
    private TextView sizeCell;
    private int sizeSeq = 0;

    private static final class VersionInfo {
        String version = "";
        String minAndroid = "";
        int minApi = 0;
        String url = "";
    }

    private final ArrayList<VersionInfo> versions = new ArrayList<VersionInfo>();
    private VersionInfo selectedVersion = null;
    private boolean userPickedVersion = false;
    private TextView txtVersion;
    private static final int INFO_CELL_TEXT_MAX_DP = 90;

    private int btnState = STATE_INSTALL;
    private static final int STATE_INSTALL = 1;
    private static final int STATE_UPDATE = 2;
    private static final int STATE_OPEN = 3;

    private static final int MENU_ID_SHARE = 1;
    private static final int MENU_ID_UNINSTALL = 2;
    private static final int MENU_ID_OPEN = 3;

    private static final String SELF_PACKAGE = "com.oddmarket";

    private DownloadUi downloadUi;

    private static final int REQUEST_WRITE_STORAGE = 112;
    private static final int REQUEST_POST_NOTIFICATIONS = 113;
    private String pendingApkUrl = null;
    private String pendingAppName = null;

    private FrameLayout rootLayout;
    private FrameLayout overlayLayout;
    private GhostTitle ghostTitle;
    private SlowGallery overlayGallery;
    private View overlayDim;
    private boolean overlayShowFull = false;
    private int overlayStartIndex = -1;
    private ZoomView zoomView;
    private boolean closing = false;
    private ArrayList<View> overlaySources;
    private ArrayList<View> screenshotThumbs;
    private HorizontalScrollView screenshotsScroll;
    private final int[] locA = new int[2];
    private final int[] locB = new int[2];
    private java.util.concurrent.CountDownLatch thumbsLatch;
    private final Runnable swapToFullRunnable = new Runnable() {
        public void run() {
            overlayShowFull = true;
            refreshOverlayImages();
        }
    };
    private ViewGroup originalView;
    private NoAutoScrollScrollView detailsScroll;

    private ArrayList<String> appScreenshots;
    private ArrayList<String> appIconList;

    private ArrayList<String> overlayImages;

    private class SlowGallery extends Gallery {
        public SlowGallery(Context context) {
            super(context);
        }

        @Override
        public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
            int keyCode = velocityX < 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT;
            onKeyDown(keyCode, new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
            return true;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) userPickedVersion = savedInstanceState.getBoolean(STATE_PICKED, false);
        SingleInstance.claim(this);
        GhostTitle.prepareWindow(this);
        setTitle(R.string.title_details);

        buildLayout();
        setContentView(rootLayout);
        Theme.applyFonts(rootLayout);

        ghostTitle = GhostTitle.attach(this).setBackVisible(true).setMenuVisible(true)
                .setMode(GhostTitle.MODE_AUTO).setBaseColor(Theme.tabRowBackground()).trackScroll(rootLayout.getChildAt(0));

        ViewGroup content = (ViewGroup) findViewById(android.R.id.content);
        content.addView(overlayLayout, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.FILL_PARENT));

        applyResponsiveHeaderLayout();

        if (getIntent().getBooleanExtra(EXTRA_FETCH, false)) {
            currentPkg = getIntent().getStringExtra("pkg");
            if (currentPkg == null) currentPkg = "";
            startRemoteLoad();
        } else {
            initContent();
        }
    }

    static final String EXTRA_FETCH = "fetch_by_pkg";
    private TextView statusView;

    static void openByPackage(Context context, String pkg) {
        Intent intent = new Intent(context, DetailsActivity.class);
        intent.putExtra("pkg", pkg);
        intent.putExtra(EXTRA_FETCH, true);
        open(context, intent);
    }

    private static final long REOPEN_GUARD_MS = 1000L;
    private static long lastOpenMs = 0L;
    private static String lastOpenPkg = null;

    static void open(Context context, Intent intent) {
        String pkg = intent.getStringExtra("pkg");
        if (pkg == null) pkg = "";
        long now = android.os.SystemClock.uptimeMillis();
        if (pkg.equals(lastOpenPkg) && now - lastOpenMs < REOPEN_GUARD_MS) return;
        lastOpenPkg = pkg;
        lastOpenMs = now;

        Activity live = SingleInstance.current(DetailsActivity.class);
        if (live instanceof DetailsActivity && pkg.length() > 0
                && pkg.equals(((DetailsActivity) live).currentPkg)) {
            Intent front = new Intent(context, DetailsActivity.class);
            front.putExtras(intent);
            front.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            if (!(context instanceof Activity)) front.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(front);
            return;
        }
        context.startActivity(intent);
    }

    private void initContent() {
        bindIntentData();
        wireDownloadButton();
        buildScreenshotsRow();
        startFullImageSequence();
        buildReviewsWebView();

        updateButtonState();

        btnDownload.requestFocus();

        if (versions.isEmpty()) loadVersionsAsync();
    }


    private ArrayList<VersionInfo> parseVersions(JSONObject app) {
        ArrayList<VersionInfo> out = new ArrayList<VersionInfo>();
        JSONArray arr = app.optJSONArray("versions");
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject e = arr.optJSONObject(i);
            if (e == null) continue;
            VersionInfo v = new VersionInfo();
            v.version = cleanString(e, "version");
            v.minAndroid = cleanString(e, "min_android");
            v.url = cleanString(e, "download_url");
            int api = e.optInt("min_api", -1);
            v.minApi = api >= 0 ? api : Utils.apiForAndroid(v.minAndroid);
            out.add(v);
        }
        return out;
    }

    private static String cleanString(JSONObject o, String key) {
        if (o.isNull(key)) return "";
        return o.optString(key, "");
    }

    private void matchSelectedVersion() {
        selectedVersion = null;
        String cur = siteVersion == null ? "" : siteVersion;
        for (int i = 0; i < versions.size(); i++) {
            if (versions.get(i).version.equals(cur)) {
                selectedVersion = versions.get(i);
                return;
            }
        }
    }

    private void loadVersionsAsync() {
        final String pkg = currentPkg;
        if (pkg == null || pkg.length() == 0) return;
        Utils.runBackground(new Runnable() {
            public void run() {
                ArrayList<VersionInfo> got = null;
                try {
                    String jsonStr = Utils.downloadString("http://lime.alwaysdata.net/?pkg=" + Uri.encode(pkg));
                    JSONArray items = new JSONObject(jsonStr).optJSONArray("items");
                    if (items != null && items.length() > 0) got = parseVersions(items.getJSONObject(0));
                } catch (Exception e) {
                }
                final ArrayList<VersionInfo> result = got;
                handler.post(new Runnable() {
                    public void run() {
                        if (destroyed || isFinishing() || result == null || result.isEmpty()) return;
                        versions.clear();
                        versions.addAll(result);
                        matchSelectedVersion();
                        refreshVersionLabel();
                        updateButtonState();
                    }
                });
            }
        });
    }

    private boolean isCompatible(VersionInfo v) {
        return v == null || v.minApi <= android.os.Build.VERSION.SDK_INT;
    }

    private ArrayList<VersionInfo> pickableVersions() {
        ArrayList<VersionInfo> out = new ArrayList<VersionInfo>();
        for (int i = 0; i < versions.size(); i++) {
            VersionInfo v = versions.get(i);
            if (isCompatible(v)) out.add(v);
        }
        return out;
    }

    private boolean canPickVersion() {
        ArrayList<VersionInfo> list = pickableVersions();
        if (list.size() >= 2) return true;
        return list.size() == 1 && list.get(0) != selectedVersion;
    }

    private boolean selectedCompatible() {
        return isCompatible(selectedVersion);
    }

    private static final class ArrowDrawable extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final int w;
        private final int h;

        ArrowDrawable(int color, int w, int h) {
            this.w = w;
            this.h = h;
            p.setColor(color);
            p.setStyle(Paint.Style.FILL);
            setBounds(0, 0, w, h);
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            path.reset();
            path.moveTo(b.left, b.top);
            path.lineTo(b.right, b.top);
            path.lineTo((b.left + b.right) / 2f, b.bottom);
            path.close();
            c.drawPath(path, p);
        }

        @Override
        public int getIntrinsicWidth() {
            return w;
        }

        @Override
        public int getIntrinsicHeight() {
            return h;
        }

        @Override
        public void setAlpha(int alpha) {
            p.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter cf) {
            p.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    private static int blendColor(int fg, int bg, float a) {
        int r = Math.round(android.graphics.Color.red(fg) * a + android.graphics.Color.red(bg) * (1f - a));
        int g = Math.round(android.graphics.Color.green(fg) * a + android.graphics.Color.green(bg) * (1f - a));
        int b = Math.round(android.graphics.Color.blue(fg) * a + android.graphics.Color.blue(bg) * (1f - a));
        return android.graphics.Color.rgb(r, g, b);
    }

    private android.graphics.drawable.GradientDrawable versionShape(int fill, int radiusPx, int strokePx, int strokeColor) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadius(radiusPx);
        if (strokePx > 0) d.setStroke(strokePx, strokeColor);
        return d;
    }

    private static final int VERSION_PAD_DP = 0;

    private int versionRestColor() {
        int surface = Theme.tabRowBackground();
        int accent = Theme.linkColor();
        return blendColor(accent, surface, Theme.isDark() ? 0.16f : 0.10f);
    }

    private Drawable versionLabelBackground() {
        return versionShape(versionRestColor(), 0, 0, 0);
    }

    private Drawable versionButtonBackground() {
        int surface = Theme.tabRowBackground();
        int accent = Theme.linkColor();
        int rest = versionRestColor();
        int pressed = blendColor(accent, surface, Theme.isDark() ? 0.30f : 0.22f);
        android.graphics.drawable.StateListDrawable sel = new android.graphics.drawable.StateListDrawable();
        sel.addState(new int[]{android.R.attr.state_pressed}, versionShape(pressed, 0, 0, 0));
        sel.addState(new int[]{android.R.attr.state_focused},
                versionShape(rest, 0, Theme.dpToPx(this, 2), accent));
        sel.addState(new int[]{}, versionShape(rest, 0, 0, 0));
        return sel;
    }

    private void applyVersionBox(boolean withPill) {
        int pad = withPill ? Theme.dpToPx(this, VERSION_PAD_DP) : 0;
        txtVersion.setPadding(pad, pad, pad, pad);
        txtVersion.setIncludeFontPadding(false);
        txtVersion.setGravity(android.view.Gravity.LEFT | android.view.Gravity.CENTER_VERTICAL);
        txtVersion.setSingleLine(true);
        txtVersion.setEllipsize(android.text.TextUtils.TruncateAt.END);
        txtVersion.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        txtVersion.setTypeface(Theme.regularFont());
        ViewGroup.LayoutParams lp = txtVersion.getLayoutParams();
        if (lp instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams l = (LinearLayout.LayoutParams) lp;
            l.setMargins(0, Theme.dpToPx(this, 2), 0, Theme.dpToPx(this, 2));
            txtVersion.setLayoutParams(l);
        }
        if (txtVersion.getParent() instanceof ViewGroup) {
            ((ViewGroup) txtVersion.getParent()).setClipChildren(false);
        }
    }

    private void showVersionPlain(String v) {
        applyVersionBox(true);
        txtVersion.setBackgroundDrawable(versionLabelBackground());
        txtVersion.setText(v);
        txtVersion.setTextColor(Theme.textSecondary());
        txtVersion.setCompoundDrawables(null, null, null, null);
        txtVersion.setOnClickListener(null);
        txtVersion.setClickable(false);
        txtVersion.setFocusable(false);
        txtVersion.setContentDescription(null);
        txtVersion.setVisibility(v.length() == 0 ? View.GONE : View.VISIBLE);
    }

    private void showVersionButton(String v) {
        applyVersionBox(true);
        txtVersion.setVisibility(View.VISIBLE);
        txtVersion.setBackgroundDrawable(versionButtonBackground());
        txtVersion.setText(v);
        txtVersion.setTextColor(Theme.textSecondary());
        txtVersion.setCompoundDrawables(null, null,
                new ArrowDrawable(Theme.textSecondary(), Theme.dpToPx(this, 9), Theme.dpToPx(this, 5)), null);
        txtVersion.setCompoundDrawablePadding(Theme.dpToPx(this, 6));
        txtVersion.setContentDescription(getString(R.string.desc_version_picker, v));
        txtVersion.setClickable(true);
        txtVersion.setFocusable(true);
        txtVersion.setOnClickListener(new View.OnClickListener() {
            public void onClick(View view) {
                showVersionPicker();
            }
        });
        TouchExpander.expand(txtVersion);
    }

    private void refreshVersionLabel() {
        if (txtVersion == null) return;
        String v = siteVersion == null ? "" : siteVersion;
        if (!canPickVersion() || v.length() == 0) {
            showVersionPlain(v);
        } else {
            showVersionButton(v);
        }
    }

    private void showVersionPicker() {
        if (isFinishing() || destroyed || !canPickVersion()) return;
        final ArrayList<VersionInfo> items = pickableVersions();
        CharSequence[] titles = new CharSequence[items.size()];
        for (int i = 0; i < titles.length; i++) {
            VersionInfo v = items.get(i);
            String title = v.version.length() > 0 ? v.version : getString(R.string.unknown);
            if (v == selectedVersion) {
                title = title + " (" + getString(R.string.version_current) + ")";
            }
            String sub = androidLabel(v.minAndroid);
            if (sub.length() > 0) title = title + " " + sub;
            titles[i] = title;
        }
        AlertDialog.Builder b = PopupMenuCompat.newBuilder(this);
        b.setTitle(R.string.version_pick_title);
        b.setItems(titles, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface dialog, int which) {
                dialog.dismiss();
                if (which >= 0 && which < items.size()) selectVersion(items.get(which));
            }
        });
        if (versionDialog != null) {
            try { versionDialog.dismiss(); } catch (Exception e) { }
        }
        AlertDialog dialog = b.create();
        dialog.setCanceledOnTouchOutside(true);
        versionDialog = dialog;
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface d) {
                if (versionDialog == d) versionDialog = null;
            }
        });
        dialog.show();
    }

    private String androidLabel(String minAndroid) {
        String m = minAndroid == null ? "" : minAndroid.trim();
        if (m.length() == 0) return "";
        if (m.matches("[0-9.]+")) m += "+";
        return getString(R.string.info_android) + " " + m;
    }

    private void selectVersion(VersionInfo v) {
        if (v == null) return;
        selectedVersion = v;
        userPickedVersion = true;
        siteVersion = v.version;
        downloadUrl = v.url;

        Intent intent = getIntent();
        intent.putExtra("version", v.version);
        intent.putExtra("min_android", v.minAndroid);
        intent.putExtra("download_url", v.url);

        refreshVersionLabel();
        buildInfoStrip(intent);
        updateButtonState();
    }

    private void setDownloadEnabled(boolean enabled) {
        btnDownload.setEnabled(enabled);
        btnDownload.setTextColor(enabled ? Theme.textPrimary() : Theme.textHint());
    }

    private void showPageStatus(int textResId, int iconResId) {
        if (statusView == null) {
            statusView = StatusCenter.attach(rootLayout, new StatusCenter.Source() {
                public int obstructionPx() {
                    return GhostTitle.heightPx(DetailsActivity.this);
                }
            });
        }
        StatusCenter.show(statusView, rootLayout, GhostTitle.heightPx(this), textResId, iconResId);
    }

    private void startRemoteLoad() {
        final View content = rootLayout.getChildAt(0);
        content.setVisibility(View.INVISIBLE);
        showPageStatus(R.string.status_loading, 0);
        if (ghostTitle != null) ghostTitle.showProgressIndeterminate();

        final String pkg = currentPkg;
        Utils.runBackground(new Runnable() {
            public void run() {
                final JSONObject obj;
                int errRes = 0;
                JSONObject found = null;
                try {
                    String jsonStr = Utils.downloadString("http://lime.alwaysdata.net/?pkg=" + Uri.encode(pkg));
                    JSONArray items = new JSONObject(jsonStr).optJSONArray("items");
                    if (items != null && items.length() > 0) {
                        found = items.getJSONObject(0);
                    } else {
                        errRes = R.string.status_app_not_found;
                    }
                } catch (Exception e) {
                    errRes = R.string.status_couldnt_load;
                }
                obj = found;
                final int err = errRes;
                handler.post(new Runnable() {
                    public void run() {
                        if (destroyed || isFinishing()) return;
                        if (ghostTitle != null) ghostTitle.hideProgress();
                        if (obj == null) {
                            showPageStatus(err, err == R.string.status_couldnt_load ? R.drawable.ic_network_error : 0);
                            return;
                        }
                        applyFetchedApp(obj);
                        statusView.setVisibility(View.GONE);
                        content.setVisibility(View.VISIBLE);
                        initContent();
                    }
                });
            }
        });
    }

    private void applyFetchedApp(JSONObject obj) {
        Intent intent = getIntent();
        intent.putExtra("pkg", obj.optString("pkg", currentPkg));
        intent.putExtra("name", obj.optString("name", getString(R.string.unknown)));
        intent.putExtra("version", obj.optString("version", ""));
        intent.putExtra("min_android", obj.optString("min_android", ""));
        intent.putExtra("icon", obj.optString("icon", ""));
        intent.putExtra("category", obj.optString("category", ""));
        intent.putExtra("description", obj.optString("description", ""));
        intent.putExtra("download_url", obj.optString("download_url", ""));
        ArrayList<String> shots = new ArrayList<String>();
        JSONArray screens = obj.optJSONArray("screenshots");
        if (screens != null) {
            for (int j = 0; j < screens.length(); j++) shots.add(screens.optString(j));
        }
        intent.putStringArrayListExtra("screenshots", shots);
        intent.putExtra(EXTRA_FETCH, false);

        versions.clear();
        versions.addAll(parseVersions(obj));
        if (versions.isEmpty()) {
            VersionInfo only = new VersionInfo();
            only.version = obj.isNull("version") ? "" : obj.optString("version", "");
            only.minAndroid = obj.isNull("min_android") ? "" : obj.optString("min_android", "");
            only.url = obj.isNull("download_url") ? "" : obj.optString("download_url", "");
            only.minApi = Utils.apiForAndroid(only.minAndroid);
            versions.add(only);
        }
    }

    private void buildLayout() {
        rootLayout = new FrameLayout(this);
        rootLayout.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.FILL_PARENT));

        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        twoPane = dm.widthPixels / dm.density >= 600f;

        View originalContentView = LayoutInflater.from(this).inflate(
                twoPane ? R.layout.details_two_pane : R.layout.details, null);
        originalView = (ViewGroup) originalContentView;
        originalContentView.setBackgroundColor(Theme.windowBackground());
        View paneSlit = originalContentView.findViewById(R.id.details_pane_divider);
        if (paneSlit != null) paneSlit.setBackgroundColor(Theme.windowBackground());

        View headerContainer = originalContentView.findViewById(R.id.details_header_container);
        if (headerContainer != null) {
            headerContainer.setBackgroundColor(Theme.tabRowBackground());
        }

        detailsScroll = new NoAutoScrollScrollView(this);
        ScrollView scrollView = detailsScroll;
        scrollView.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.FILL_PARENT));
        scrollView.setBackgroundColor(Theme.tabRowBackground());
        scrollView.setFillViewport(true);

        if (android.os.Build.VERSION.SDK_INT >= 5) {
            try {
                Api5.setScrollbarFadingEnabled(scrollView, false);
            } catch (Throwable e) {
            }
        }

        scrollView.setVerticalScrollBarEnabled(true);
        scrollView.addView(originalContentView);
        rootLayout.addView(scrollView);

        overlayLayout = new FrameLayout(this);
        overlayLayout.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.FILL_PARENT));
        overlayDim = new View(this);
        overlayDim.setBackgroundColor(0xCC000000);
        overlayLayout.addView(overlayDim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.FILL_PARENT));
        overlayLayout.setVisibility(View.GONE);

        overlayGallery = new SlowGallery(this);
        overlayGallery.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.FILL_PARENT));
        overlayGallery.setSpacing(20);
        overlayGallery.setUnselectedAlpha(1.0f);
        overlayGallery.setId(Utils.generateViewId());
        overlayGallery.setNextFocusUpId(overlayGallery.getId());
        overlayGallery.setNextFocusDownId(overlayGallery.getId());
        overlayGallery.setNextFocusLeftId(overlayGallery.getId());
        overlayGallery.setNextFocusRightId(overlayGallery.getId());

        overlayGallery.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                closeOverlay();
            }
        });

        overlayLayout.addView(overlayGallery);

        ensureZoomView();
    }

    private void applyResponsiveHeaderLayout() {
        btnDownload = (Button) findViewById(R.id.details_btn_download);
        TouchExpander.expand(btnDownload);
        LinearLayout headerContainer = (LinearLayout) findViewById(R.id.details_header_container);
        View leftColumn = findViewById(R.id.details_left_column);
        View actionRow = findViewById(R.id.details_action_row);

        float scale = getResources().getDisplayMetrics().density;
        int screenWidthPx = getResources().getDisplayMetrics().widthPixels;
        int screenHeightPx = getResources().getDisplayMetrics().heightPixels;
        float screenWidthDp = screenWidthPx / scale;

        if (twoPane || screenWidthPx > screenHeightPx || screenWidthDp > 500) {
            tabletLayout = true;
            headerContainer.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams leftParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
            leftColumn.setLayoutParams(leftParams);

            int rowWidthPx = (int) ((twoPane ? 180 : 150) * scale + 0.5f);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(rowWidthPx, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.setMargins((int)(15 * scale + 0.5f), 0, 0, 0);
            actionRow.setLayoutParams(rowParams);
            moveInfoStripBelowHeader(headerContainer, leftColumn);
        } else {
            tabletLayout = false;
            headerContainer.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams leftParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0.0f);
            leftColumn.setLayoutParams(leftParams);

            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.setMargins(0, (int)(12 * scale + 0.5f), 0, 0);
            actionRow.setLayoutParams(rowParams);
        }
    }

    private void moveInfoStripBelowHeader(LinearLayout headerContainer, View leftColumn) {
        View infoScroll = findViewById(R.id.details_info_scroll);
        if (infoScroll == null || infoScroll.getParent() != leftColumn) return;
        if (!(headerContainer.getParent() instanceof LinearLayout)) return;
        LinearLayout root = (LinearLayout) headerContainer.getParent();
        ((ViewGroup) leftColumn).removeView(infoScroll);
        infoScroll.setBackgroundColor(Theme.tabRowBackground());
        infoScroll.setPadding(Theme.dpToPx(this, 12), Theme.dpToPx(this, 8),
                Theme.dpToPx(this, 12), Theme.dpToPx(this, 12));
        int at = root.indexOfChild(headerContainer) + 1;
        root.addView(infoScroll, at,
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void bindIntentData() {
        ImageView imgIcon = (ImageView) findViewById(R.id.details_icon);
        TextView txtName = (TextView) findViewById(R.id.details_name);
        txtVersion = (TextView) findViewById(R.id.details_version);
        TextView txtDesc = (TextView) findViewById(R.id.details_desc);

        txtName.setTextColor(Theme.textPrimary());
        txtDesc.setTextColor(Theme.textPrimary());

        Utils.setTextColorById(this, R.id.details_caption_screenshots, Theme.textSecondary());
        Utils.setTextColorById(this, R.id.details_caption_description, Theme.textSecondary());

        View screenshotsScroll = findViewById(R.id.details_screenshots_scroll);
        if (screenshotsScroll != null) {
            screenshotsScroll.setBackgroundColor(Theme.tabRowBackground());
            if (screenshotsScroll instanceof EdgeFadeScrollView) {
                ((EdgeFadeScrollView) screenshotsScroll).setFadeColor(Theme.tabRowBackground());
            }
        }

        View descBlock = findViewById(R.id.details_desc_block);
        if (descBlock != null) descBlock.setBackgroundColor(Theme.tabRowBackground());

        btnDownload.setTextColor(Theme.textPrimary());
        btnDownload.setBackgroundDrawable(Theme.buttonBackground());
        btnDownload.setPadding(
                Theme.dpToPx(this, 12), Theme.dpToPx(this, 8),
                Theme.dpToPx(this, 12), Theme.dpToPx(this, 8));
        flattenButton(btnDownload);

        Intent intent = getIntent();
        currentPkg = intent.getStringExtra("pkg");
        if (currentPkg == null) currentPkg = "";

        appName = intent.getStringExtra("name");
        txtName.setText(appName);
        if (ghostTitle != null) ghostTitle.setAltTitle(appName, txtName);
        imgIcon.setContentDescription(getString(R.string.desc_app_icon_format, appName == null ? "" : appName));

        siteVersion = intent.getStringExtra("version");
        if (siteVersion == null) siteVersion = "";
        matchSelectedVersion();
        refreshVersionLabel();

        String description = intent.getStringExtra("description");
        if (description != null) {
            CharSequence htmlText = Html.fromHtml(description);
            txtDesc.setText(htmlText);

            boolean hasLink = false;
            if (htmlText instanceof android.text.Spanned) {
                android.text.style.URLSpan[] spans = ((android.text.Spanned) htmlText).getSpans(
                        0, htmlText.length(), android.text.style.URLSpan.class);
                hasLink = spans != null && spans.length > 0;
            }

            if (hasLink) {
                txtDesc.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
                txtDesc.setFocusable(true);
            } else {
                txtDesc.setFocusable(false);
            }
        }

        String iconUrl = intent.getStringExtra("icon");
        MainActivity.loadIcon(iconUrl, imgIcon);

        appIconList = new ArrayList<String>();
        if (iconUrl != null && iconUrl.length() > 0) {
            appIconList.add(iconUrl);
        }
        final ArrayList<View> iconSources = new ArrayList<View>();
        iconSources.add(imgIcon);
        imgIcon.setFocusable(true);
        imgIcon.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showOverlay(appIconList, iconSources, 0);
            }
        });

        downloadUrl = intent.getStringExtra("download_url");
        appScreenshots = intent.getStringArrayListExtra("screenshots");

        buildInfoStrip(intent);
    }

    private TextView makeInfoCell() {
        TextView t = new TextView(this);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        t.setTextColor(Theme.textPrimary());
        t.setGravity(android.view.Gravity.CENTER);
        t.setFocusable(false);
        int pad = Theme.dpToPx(this, tabletLayout ? 24 : 16);
        t.setPadding(pad, 0, pad, 0);
        if (tabletLayout) {
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        }
        Theme.applyFont(t);
        return t;
    }

    private View makeInfoDivider() {
        View v = new View(this);
        int c = Theme.PROGRESS_COLOR;
        int clear = c & 0x00FFFFFF;
        v.setBackgroundDrawable(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] { clear, c, clear }));
        return v;
    }

    private void addInfoCell(LinearLayout row, View cell, boolean withDivider) {
        if (withDivider) {
            row.addView(makeInfoDivider(), new LinearLayout.LayoutParams(
                    Theme.dpToPx(this, 1), Theme.dpToPx(this, 36)));
        }
        row.addView(cell, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                1.0f));
    }

    private boolean sizeShown = false;
    private long sizeResult = -1L;

    private void buildInfoStrip(Intent intent) {
        buildInfoStrip(intent, true);
    }

    private void buildInfoStrip(Intent intent, boolean fetchSize) {
        LinearLayout row = (LinearLayout) findViewById(R.id.details_info_row);
        if (row == null) return;
        row.removeAllViews();
        row.setGravity(tabletLayout
                ? (android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.CENTER_HORIZONTAL)
                : android.view.Gravity.CENTER_VERTICAL);
        boolean any = false;

        String categoryKey = intent.getStringExtra("category");
        String category = Categories.translate(this, categoryKey);
        if (category != null) {
            TextView t = makeInfoCell();
            if (!tabletLayout) {
                category = Categories.wrapForCell(this, categoryKey, category, t.getPaint(),
                        Theme.dpToPx(this, INFO_CELL_TEXT_MAX_DP));
            }
            t.setText(category);
            addInfoCell(row, t, any);
            any = true;
        }

        sizeCell = makeInfoCell();
        sizeCell.setText(R.string.info_loading);
        addInfoCell(row, sizeCell, any);
        any = true;

        String minAndroid = intent.getStringExtra("min_android");
        minAndroid = minAndroid == null ? "" : minAndroid.trim();
        if (minAndroid.length() > 0) {
            if (minAndroid.matches("[0-9.]+")) minAndroid += "+";
            TextView t = makeInfoCell();
            t.setText(getString(R.string.info_android) + (tabletLayout ? " " : "\n") + minAndroid);
            addInfoCell(row, t, any);
        }

        if (fetchSize) {
            loadSizeAsync();
        } else if (sizeShown) {
            showSize(sizeResult);
        }
    }

    private void loadSizeAsync() {
        if (downloadUrl == null || downloadUrl.length() == 0) {
            sizeSeq++;
            showSize(-1L);
            return;
        }
        final String url = MainActivity.fixApkUrl(this, downloadUrl);
        final int seq = ++sizeSeq;
        Utils.runBackground(new Runnable() {
            public void run() {
                final long n = AppSize.fetch(url);
                handler.post(new Runnable() {
                    public void run() {
                        if (!destroyed && seq == sizeSeq) showSize(n);
                    }
                });
            }
        });
    }

    private void showSize(long bytes) {
        sizeShown = true;
        sizeResult = bytes;
        if (sizeCell == null) return;
        if (bytes <= 0L) {
            sizeCell.setText(R.string.info_unknown);
            return;
        }
        String[] f = AppSize.format(this, bytes);
        sizeCell.setText(f[0] + (tabletLayout ? " " : "\n") + f[1]);
    }

    private void flattenButton(View button) {
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            try {
                Api21.flatten(button);
            } catch (Throwable e) {
            }
        }
    }

    private void wireDownloadButton() {
        btnDownload.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (isDownloadingThisApp()) {
                    DownloadCenter.cancel(DetailsActivity.this, currentPkg, appName);
                } else if (btnState == STATE_OPEN) {
                    openInstalledApp();
                } else {
                    if (!selectedCompatible()) return;
                    if (downloadUrl != null && downloadUrl.length() > 0) {
                        boolean isLegacy = MainActivity.isLegacyDownloadActive(DetailsActivity.this);
                        if (isLegacy) {
                            String finalUrl = MainActivity.fixApkUrl(DetailsActivity.this, downloadUrl);

                            finalUrl = Utils.httpsToHttp(finalUrl);
                            if (!finalUrl.toLowerCase().startsWith("http://")) {
                                finalUrl = "http://" + finalUrl;
                            }
                            finalUrl = finalUrl.replace(" ", "%20");

                            Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(finalUrl));
                            browserIntent.addCategory(Intent.CATEGORY_BROWSABLE);

                            try {
                                startActivity(browserIntent);
                            } catch (Exception e) {
                                Toast.makeText(DetailsActivity.this, R.string.toast_browser_not_found, Toast.LENGTH_SHORT).show();
                            }
                        } else {
                            downloadAndInstall(downloadUrl, appName);
                        }
                    }
                }
            }
        });
    }

    private boolean isThumbLoaded(View v) {
        if (!(v instanceof ImageView)) return false;
        android.graphics.drawable.Drawable d = ((ImageView) v).getDrawable();
        if (d == null) return false;
        try {
            android.graphics.drawable.Drawable ph = getResources().getDrawable(R.drawable.ic_pic);
            if (ph != null && d.getConstantState() != null
                    && d.getConstantState() == ph.getConstantState()) return false;
        } catch (Exception e) {

        }
        return true;
    }

    private void buildScreenshotsRow() {
        screenshotsScroll = (HorizontalScrollView) findViewById(R.id.details_screenshots_scroll);
        LinearLayout screenshotsContainer = (LinearLayout) findViewById(R.id.details_screenshots_container);
        View screenshotsCaption = findViewById(R.id.details_caption_screenshots);

        boolean hasShots = appScreenshots != null && appScreenshots.size() > 0;

        if (!hasShots) {
            return;
        }

        screenshotsScroll.setVisibility(View.VISIBLE);
        if (screenshotsCaption != null) screenshotsCaption.setVisibility(View.VISIBLE);

        float scale = getResources().getDisplayMetrics().density;
        int heightPx = (int) (200 * scale + 0.5f);
        int marginPx = (int) (10 * scale + 0.5f);

        int thumbMaxPx = (int) (heightPx * 1.25f);
        thumbsLatch = new java.util.concurrent.CountDownLatch(appScreenshots.size());
        screenshotThumbs = new ArrayList<View>();
        ImageView prevThumb = null;
        int firstThumbId = View.NO_ID;
        for (int i = 0; i < appScreenshots.size(); i++) {
            final String url = appScreenshots.get(i);
            final int index = i;
            ImageView img = new FocusImageView(this);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, heightPx);
            lp.setMargins(0, 0, marginPx, 0);
            img.setLayoutParams(lp);
            img.setAdjustViewBounds(true);
            img.setScaleType(ImageView.ScaleType.FIT_CENTER);

            MainActivity.loadSized(url, img, thumbMaxPx, thumbsLatch);

            img.setContentDescription(getString(R.string.desc_screenshot_format, i + 1, appScreenshots.size()));
            img.setId(Utils.generateViewId());
            if (i == 0) firstThumbId = img.getId();
            img.setFocusable(true);
            img.setNextFocusUpId(R.id.details_btn_download);
            if (prevThumb != null) {
                prevThumb.setNextFocusRightId(img.getId());
                img.setNextFocusLeftId(prevThumb.getId());
            }
            prevThumb = img;

            img.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!isThumbLoaded(v)) return;
                    showOverlay(appScreenshots, screenshotThumbs, index);
                }
            });

            screenshotThumbs.add(img);
            screenshotsContainer.addView(img);
        }

        if (firstThumbId != View.NO_ID) {
            btnDownload.setNextFocusDownId(firstThumbId);
        }
    }

    private void buildReviewsWebView() {
        if (!Utils.isValidPackageName(currentPkg)) {
            reviewsUnavailable = true;
            syncReviewsPane();
            return;
        }

        final FrameLayout container = (FrameLayout) findViewById(R.id.details_reviews_container);
        if (container == null) return;
        reviewsDead = false;
        reviewsUnavailable = false;
        container.setVisibility(android.view.View.GONE);
        syncReviewsPane();

        if (!AccountManager.isAccountSystemReachable(this)) {

            if (pendingReviewsAccountCheck != null) {
                pendingReviewsAccountCheck.cancel();
                pendingReviewsAccountCheck = null;
            }

            pendingReviewsAccountCheck = AccountManager.check(this, rootLayout, new AccountManager.Callback() {
                public void onResult(boolean loggedIn, String nickname) {
                    pendingReviewsAccountCheck = null;
                    if (isFinishing()) return;
                    if (AccountManager.isAccountSystemReachable(DetailsActivity.this)) {
                        buildReviewsWebView();
                    } else {
                        container.setVisibility(View.GONE);
                        reviewsUnavailable = true;
                        syncReviewsPane();
                    }
                }
            });
            return;
        }

        CookieHelper.prepare(this);
        reviewsWebView = new WebView(this);
        FrameLayout.LayoutParams webParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (twoPane) webParams.topMargin = -Theme.dpToPx(this, REVIEWS_TOP_PULL_DP);
        reviewsWebView.setLayoutParams(webParams);
        Utils.configureWebView(reviewsWebView);
        reviewsWebView.setBackgroundColor(Theme.windowBackground());
        CookieHelper.enableCookiesForWebView(reviewsWebView);

        final WebViewClient client;
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            client = new HttpAwareWebViewClient() {
                @Override
                public void onPageFinished(WebView view, String url) {
                    super.onPageFinished(view, url);
                    WebSelectBridge.install(view);
                    CookieHelper.flush();
                    cancelReviewsTimeout();
                    setReviewsSpinner(false);
                    if (!reviewsDead) {
                        container.setVisibility(View.VISIBLE);
                    }
                    syncReviewsPane();
                }

                @Override
                public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                    hideReviewsBlock(container);
                }

                @Override
                protected void onMainFrameHttpError() {
                    hideReviewsBlock(container);
                }
            };
        } else {
            client = new WebViewClient() {
                @Override
                public void onPageFinished(WebView view, String url) {
                    super.onPageFinished(view, url);
                    WebSelectBridge.install(view);
                    CookieHelper.flush();
                    cancelReviewsTimeout();
                    setReviewsSpinner(false);
                    if (!reviewsDead) {
                        container.setVisibility(View.VISIBLE);
                    }
                    syncReviewsPane();
                }

                @Override
                public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                    hideReviewsBlock(container);
                }
            };
        }
        reviewsWebView.setWebViewClient(Utils.trustSsl(client));

        reviewsWebView.setWebChromeClient(new WebChromeClient());
        try {
            reviewsWebView.addJavascriptInterface(new WebSelectBridge(this, reviewsWebView), WebSelectBridge.NAME);
        } catch (Exception e) {
        }

        container.addView(reviewsWebView);
        setReviewsSpinner(true);
        reviewsWebView.loadUrl(UrlBuilder.reviewsUrl(this, currentPkg));

        reviewsTimeoutRunnable = new Runnable() {
            public void run() {
                if (isFinishing() || reviewsWebView == null) return;
                reviewsWebView.stopLoading();
                hideReviewsBlock(container);
            }
        };
        handler.postDelayed(reviewsTimeoutRunnable, REVIEWS_LOAD_TIMEOUT_MS);
    }

    private boolean reviewsDead = false;
    private boolean reviewsUnavailable = false;
    private boolean descOnRight = false;
    private static final int REVIEWS_TOP_PULL_DP = 14;

    private void setReviewsSpinner(boolean on) {
        ReviewsSpinner spinner = (ReviewsSpinner) findViewById(R.id.details_reviews_spinner);
        if (spinner == null) return;
        if (on) spinner.setAlphaSource(ghostTitle);
        spinner.setVisibility(on ? View.VISIBLE : View.GONE);
        syncReviewsPane();
    }

    private void syncReviewsPane() {
        View pane = findViewById(R.id.details_pane_right);
        if (pane == null) return;
        View container = findViewById(R.id.details_reviews_container);
        View spinner = findViewById(R.id.details_reviews_spinner);
        boolean show = !reviewsDead
                && ((container != null && container.getVisibility() == View.VISIBLE)
                || (spinner != null && spinner.getVisibility() == View.VISIBLE));
        boolean hasShots = appScreenshots != null && appScreenshots.size() > 0;
        boolean wantDescRight = !show && (reviewsDead || reviewsUnavailable);
        moveDescription(wantDescRight);
        setSplitMode(wantDescRight && !hasShots);
        int vis = (show || descOnRight) ? View.VISIBLE : View.GONE;
        if (pane.getVisibility() != vis) pane.setVisibility(vis);
        View divider = findViewById(R.id.details_pane_divider);
        if (divider != null && divider.getVisibility() != vis) divider.setVisibility(vis);
    }

    private boolean splitMode = false;

    private void setSplitMode(boolean on) {
        if (on == splitMode || !twoPane) return;
        LinearLayout header = (LinearLayout) findViewById(R.id.details_header_container);
        View leftColumnV = findViewById(R.id.details_left_column);
        View actionRow = findViewById(R.id.details_action_row);
        View infoScroll = findViewById(R.id.details_info_scroll);
        View paneLeft = findViewById(R.id.details_pane_left);
        if (header == null || !(leftColumnV instanceof LinearLayout) || actionRow == null
                || infoScroll == null || !(paneLeft instanceof ViewGroup)) return;
        LinearLayout leftColumn = (LinearLayout) leftColumnV;
        ViewGroup pane = (ViewGroup) paneLeft;
        float scale = getResources().getDisplayMetrics().density;
        ViewGroup rootCol = on ? (ViewGroup) header.getParent() : null;
        if (!on) {
            View body = findViewById(R.id.details_two_pane_body);
            if (body == null || !(body.getParent() instanceof ViewGroup)) return;
            rootCol = (ViewGroup) body.getParent();
        }
        if (rootCol == null) return;

        if (infoScroll.getParent() instanceof ViewGroup) ((ViewGroup) infoScroll.getParent()).removeView(infoScroll);
        if (header.getParent() instanceof ViewGroup) ((ViewGroup) header.getParent()).removeView(header);

        if (on) {
            header.setOrientation(LinearLayout.VERTICAL);
            header.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            leftColumn.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0.0f));
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.setMargins(0, (int) (12 * scale + 0.5f), 0, 0);
            actionRow.setLayoutParams(rowParams);
            infoScroll.setBackgroundDrawable(null);
            infoScroll.setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams infoParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            infoParams.setMargins(0, (int) (12 * scale + 0.5f), 0, 0);
            leftColumn.addView(infoScroll, infoParams);
            pane.addView(header, 0);
            tabletLayout = false;
        } else {
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            leftColumn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    (int) (180 * scale + 0.5f), ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.setMargins((int) (15 * scale + 0.5f), 0, 0, 0);
            actionRow.setLayoutParams(rowParams);
            infoScroll.setBackgroundColor(Theme.tabRowBackground());
            infoScroll.setPadding(Theme.dpToPx(this, 12), Theme.dpToPx(this, 8),
                    Theme.dpToPx(this, 12), Theme.dpToPx(this, 12));
            rootCol.addView(header, 0);
            rootCol.addView(infoScroll, 1,
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            tabletLayout = true;
        }
        splitMode = on;
        buildInfoStrip(getIntent(), false);
    }

    private void moveDescription(boolean toRight) {
        if (toRight == descOnRight) return;
        View caption = findViewById(R.id.details_caption_description);
        View block = findViewById(R.id.details_desc_block);
        View left = findViewById(R.id.details_pane_left);
        View right = findViewById(R.id.details_pane_right);
        if (caption == null || block == null
                || !(left instanceof ViewGroup) || !(right instanceof ViewGroup)) return;
        ViewGroup from = (ViewGroup) (toRight ? left : right);
        ViewGroup to = (ViewGroup) (toRight ? right : left);
        from.removeView(caption);
        from.removeView(block);
        if (toRight) {
            to.addView(caption, 0);
            to.addView(block, 1);
        } else {
            to.addView(caption);
            to.addView(block);
        }
        descOnRight = toRight;
    }

    private void hideReviewsBlock(android.view.View container) {
        reviewsDead = true;
        setReviewsSpinner(false);
        cancelReviewsTimeout();
        container.setVisibility(View.GONE);
        syncReviewsPane();
    }

    private void cancelReviewsTimeout() {
        if (reviewsTimeoutRunnable != null) {
            handler.removeCallbacks(reviewsTimeoutRunnable);
            reviewsTimeoutRunnable = null;
        }
    }

    @Override
    protected void onTitleChanged(CharSequence title, int color) {
        super.onTitleChanged(title, color);
        if (ghostTitle != null) ghostTitle.setTitle(title);
    }

    private void showOverlay(ArrayList<String> images, ArrayList<View> sources, int startIndex) {
        if (overlayLayout != null && images != null && sources != null
                && startIndex >= 0 && startIndex < images.size() && startIndex < sources.size()) {
            resetOverlayState();
            closing = false;
            overlayImages = images;
            overlaySources = sources;
            overlayStartIndex = startIndex;
            overlayShowFull = false;
            handler.removeCallbacks(swapToFullRunnable);
            MainActivity.prefetchFull(getApplicationContext(), images.get(startIndex));
            overlayGallery.setAdapter(new ScreenshotAdapter());
            overlayGallery.setSelection(startIndex);
            overlayLayout.setVisibility(View.VISIBLE);
            if (originalView != null) {
                originalView.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            }
            if (startZoom(images.get(startIndex), sources.get(startIndex))) return;
            overlayGallery.requestFocus();
            handler.postDelayed(swapToFullRunnable, 110L);
        }
    }

    private static final long ZOOM_MS = 170L;

    private static final float ZOOM_MAX_STEP = 0.34f;
    private static final int DIM_ALPHA = 0xCC;

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    private static float smooth(float t) {
        return t * t * (3f - 2f * t);
    }

    private static float ease(float t) {
        return 0.5f * t + 0.5f * smooth(t);
    }

    private static final float CLIP_RELEASE_DIM = 0.05f;
    private static final float DIM_PHASE = 0.5f;

    private int galleryPadW() {
        return (int) (getResources().getDisplayMetrics().widthPixels * 0.065f);
    }

    private int galleryPadH() {
        return (int) (getResources().getDisplayMetrics().heightPixels * 0.065f);
    }

    private static Bitmap bitmapOf(View v) {
        if (!(v instanceof ImageView)) return null;
        android.graphics.drawable.Drawable d = ((ImageView) v).getDrawable();
        if (d instanceof android.graphics.drawable.BitmapDrawable) {
            return ((android.graphics.drawable.BitmapDrawable) d).getBitmap();
        }
        return null;
    }

    private boolean fitRect(View v, Bitmap b, ViewGroup content, RectF out) {
        int bw = b.getWidth();
        int bh = b.getHeight();
        if (bw <= 0 || bh <= 0 || v.getWidth() <= 0 || v.getHeight() <= 0) return false;
        float availW = v.getWidth() - v.getPaddingLeft() - v.getPaddingRight();
        float availH = v.getHeight() - v.getPaddingTop() - v.getPaddingBottom();
        if (availW <= 0f || availH <= 0f) return false;
        v.getLocationInWindow(locA);
        overlayLayout.getLocationInWindow(locB);
        float s = Math.min(availW / bw, availH / bh);
        float w = bw * s;
        float h = bh * s;
        float x = locA[0] - locB[0] + v.getPaddingLeft() + (availW - w) / 2f;
        float y = locA[1] - locB[1] + v.getPaddingTop() + (availH - h) / 2f;
        out.set(x, y, x + w, y + h);
        return true;
    }

    private void restRect(Bitmap b, int cw, int ch, RectF out) {
        float availW = cw - 2 * galleryPadW();
        float availH = ch - 2 * galleryPadH();
        float s = Math.min(availW / b.getWidth(), availH / b.getHeight());
        float w = b.getWidth() * s;
        float h = b.getHeight() * s;
        float x = (cw - w) / 2f;
        float y = (ch - h) / 2f;
        out.set(x, y, x + w, y + h);
    }

    private void revealThumb(View thumb) {
        if (screenshotsScroll == null || thumb == null || thumb.getParent() == null
                || thumb.getParent().getParent() != screenshotsScroll) return;
        int viewLeft = screenshotsScroll.getPaddingLeft();
        int viewRight = screenshotsScroll.getWidth() - screenshotsScroll.getPaddingRight();
        int sx = screenshotsScroll.getScrollX();
        int left = ((View) thumb.getParent()).getLeft() + thumb.getLeft() - sx;
        int right = left + thumb.getWidth();
        int dx = 0;
        if (left < viewLeft) dx = left - viewLeft;
        else if (right > viewRight) dx = right - viewRight;
        if (dx != 0) screenshotsScroll.scrollTo(sx + dx, screenshotsScroll.getScrollY());
    }

    private void ensureZoomView() {
        if (zoomView == null) {
            zoomView = new ZoomView(this);
            zoomView.setClickable(true);
            overlayLayout.addView(zoomView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.FILL_PARENT));
        }
    }

    private RectF thumbClip(View thumb, ViewGroup content, int ch) {
        if (screenshotsScroll == null || thumb == null || thumb.getParent() == null
                || thumb.getParent().getParent() != screenshotsScroll) return null;
        screenshotsScroll.getLocationInWindow(locA);
        overlayLayout.getLocationInWindow(locB);
        float x = locA[0] - locB[0];
        return new RectF(x + screenshotsScroll.getPaddingLeft(), -ch,
                x + screenshotsScroll.getWidth() - screenshotsScroll.getPaddingRight(), 2f * ch);
    }

    private boolean startZoom(String url, View source) {
        if (!Utils.isAnimEnabled(this)) return false;
        if (source == null || !(overlayLayout.getParent() instanceof ViewGroup)) return false;
        ViewGroup content = (ViewGroup) overlayLayout.getParent();
        int cw = content.getWidth();
        int ch = content.getHeight();

        Bitmap small = bitmapOf(source);
        if (small == null) small = MainActivity.cachedSmall(this, url);
        if (small == null) small = MainActivity.cachedFull(this, url);
        if (small == null || cw <= 0 || ch <= 0) return false;
        int bw = small.getWidth();
        int bh = small.getHeight();
        if (bw <= 0 || bh <= 0) return false;

        revealThumb(source);
        RectF from = new RectF();
        if (!fitRect(source, small, content, from)) return false;

        RectF to = new RectF();
        restRect(small, cw, ch, to);

        ensureZoomView();

        overlayDim.setVisibility(View.INVISIBLE);
        overlayGallery.setVisibility(View.INVISIBLE);
        zoomView.setVisibility(View.VISIBLE);
        zoomView.begin(small, from, to, true, thumbClip(source, content, ch), new Runnable() {
            public void run() {
                finishZoom();
            }
        });
        return true;
    }

    private void finishZoom() {
        if (zoomView == null || zoomView.getVisibility() != View.VISIBLE) return;
        zoomView.stop();
        overlayDim.setVisibility(View.VISIBLE);
        overlayGallery.setVisibility(View.VISIBLE);
        zoomView.setVisibility(View.GONE);
        overlayGallery.requestFocus();
        handler.post(swapToFullRunnable);
    }

    private boolean startClose() {
        if (!Utils.isAnimEnabled(this)) return false;
        if (overlayImages == null || overlaySources == null) return false;
        if (!(overlayLayout.getParent() instanceof ViewGroup)) return false;
        final Runnable done = new Runnable() {
            public void run() {
                finishClose();
            }
        };

        if (zoomView != null && zoomView.getVisibility() == View.VISIBLE) {

            closing = true;
            zoomView.reverse(done);
            return true;
        }

        ViewGroup content = (ViewGroup) overlayLayout.getParent();
        int pos = overlayGallery.getSelectedItemPosition();
        if (pos < 0 || pos >= overlayImages.size() || pos >= overlaySources.size()) return false;
        View child = overlayGallery.getSelectedView();
        if (child == null) {
            child = overlayGallery.getChildAt(pos - overlayGallery.getFirstVisiblePosition());
        }
        Bitmap cur = bitmapOf(child);
        if (cur == null) return false;

        View thumb = overlaySources.get(pos);
        Bitmap tb = bitmapOf(thumb);
        if (tb == null) tb = cur;

        revealThumb(thumb);
        RectF big = new RectF();
        RectF small = new RectF();
        restRect(cur, content.getWidth(), content.getHeight(), big);
        if (!fitRect(thumb, tb, content, small)) return false;

        ensureZoomView();
        closing = true;
        overlayDim.setVisibility(View.INVISIBLE);
        overlayGallery.setVisibility(View.INVISIBLE);
        zoomView.setVisibility(View.VISIBLE);
        zoomView.begin(cur, small, big, false, thumbClip(thumb, content, content.getHeight()), done);
        return true;
    }

    private void resetOverlayState() {
        if (zoomView != null) {
            zoomView.stop();
            zoomView.setVisibility(View.GONE);
        }
        if (overlayDim != null) overlayDim.setVisibility(View.VISIBLE);
        if (overlayGallery != null) overlayGallery.setVisibility(View.VISIBLE);
    }

    private void finishClose() {
        closing = false;
        handler.removeCallbacks(swapToFullRunnable);
        int viewed = overlayGallery != null ? overlayGallery.getSelectedItemPosition() : -1;
        ArrayList<View> sources = overlaySources;
        resetOverlayState();
        if (overlayLayout != null) overlayLayout.setVisibility(View.GONE);
        if (originalView != null) {
            originalView.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        }
        if (sources != null && viewed >= 0 && viewed < sources.size() && !sources.get(viewed).isInTouchMode()) {
            sources.get(viewed).requestFocus();
        }
    }

    private final class ZoomView extends View {
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final RectF thumb = new RectF();
        private final RectF big = new RectF();
        private final RectF cur = new RectF();
        private final RectF drawn = new RectF();
        private final RectF clipThumb = new RectF();
        private final RectF clipNow = new RectF();
        private boolean hasClip;
        private float clipStart;
        private float clipEnd;
        private final Rect dirty = new Rect();
        private Bitmap bmp;
        private float p;
        private float goal;
        private long last;
        private boolean running;
        private boolean haveDrawn;
        private float lastDim = -1f;
        private Runnable onEnd;

        private final Runnable step = new Runnable() {
            public void run() {
                if (!running) return;
                long now = android.os.SystemClock.uptimeMillis();
                float dt = (now - last) / (float) ZOOM_MS;
                if (dt > ZOOM_MAX_STEP) dt = ZOOM_MAX_STEP;
                last = now;
                if (p < goal) p = Math.min(goal, p + dt);
                else if (p > goal) p = Math.max(goal, p - dt);
                invalidateFrame();
                if (p != goal) {
                    Utils.postFrame(ZoomView.this, this);
                } else {
                    running = false;
                    Utils.postFrame(ZoomView.this, endRun);
                }
            }
        };

        private final Runnable endRun = new Runnable() {
            public void run() {
                Runnable r = onEnd;
                onEnd = null;
                if (r != null) r.run();
            }
        };

        ZoomView(Context c) {
            super(c);
            setVisibility(View.GONE);
        }

        void begin(Bitmap b, RectF thumbRect, RectF bigRect, boolean opening, RectF thumbClipRect, Runnable end) {
            stop();
            hasClip = thumbClipRect != null;
            if (hasClip) {
                clipThumb.set(thumbClipRect);
                float share = CLIP_RELEASE_DIM * 255f / DIM_ALPHA;
                clipStart = pForDim(share);
                clipEnd = pForDim(1f - share);
            }
            bmp = b;
            thumb.set(thumbRect);
            big.set(bigRect);
            onEnd = end;
            p = opening ? 0f : 1f;
            goal = opening ? 1f : 0f;
            haveDrawn = false;
            lastDim = -1f;
            last = android.os.SystemClock.uptimeMillis();
            running = true;
            invalidate();
            Utils.postFrame(this, step);
        }

        void reverse(Runnable end) {
            removeCallbacks(step);
            removeCallbacks(endRun);
            onEnd = end;
            goal = 0f;
            last = android.os.SystemClock.uptimeMillis();
            running = true;
            Utils.postFrame(this, step);
        }

        void stop() {
            running = false;
            onEnd = null;
            removeCallbacks(step);
            removeCallbacks(endRun);
        }

        private float dimP() {
            return ease(clamp01(p / DIM_PHASE));
        }

        private float pForDim(float target) {
            float lo = 0f;
            float hi = DIM_PHASE;
            for (int i = 0; i < 20; i++) {
                float mid = (lo + hi) / 2f;
                if (ease(mid / DIM_PHASE) < target) lo = mid; else hi = mid;
            }
            return hi;
        }

        private void place(RectF out) {

            float e = ease(clamp01(p));
            out.set(thumb.left + (big.left - thumb.left) * e,
                    thumb.top + (big.top - thumb.top) * e,
                    thumb.right + (big.right - thumb.right) * e,
                    thumb.bottom + (big.bottom - thumb.bottom) * e);
        }

        private void invalidateFrame() {
            float d = dimP();
            if (!haveDrawn || d != lastDim) {
                invalidate();
                return;
            }
            place(cur);
            dirty.set((int) Math.min(cur.left, drawn.left) - 2, (int) Math.min(cur.top, drawn.top) - 2,
                    (int) Math.max(cur.right, drawn.right) + 3, (int) Math.max(cur.bottom, drawn.bottom) + 3);
            invalidate(dirty);
        }

        @Override
        protected void onDraw(Canvas c) {
            if (bmp == null) return;
            float d = dimP();
            if (d > 0f) c.drawColor(((int) (DIM_ALPHA * d + 0.5f)) << 24);
            place(cur);
            float k = 1f;
            if (hasClip) {

                float p0 = clipStart;
                k = ease(clamp01((p - p0) / (clipEnd - p0)));
            }
            if (hasClip && k < 1f) {
                clipNow.set(clipThumb.left + (0f - clipThumb.left) * k, clipThumb.top + (0f - clipThumb.top) * k,
                        clipThumb.right + (getWidth() - clipThumb.right) * k,
                        clipThumb.bottom + (getHeight() - clipThumb.bottom) * k);
                c.save();
                c.clipRect(clipNow);
                c.drawBitmap(bmp, null, cur, paint);
                c.restore();
            } else {
                c.drawBitmap(bmp, null, cur, paint);
            }
            drawn.set(cur);
            haveDrawn = true;
            lastDim = d;
        }
    }

    private void startFullImageSequence() {
        final ArrayList<String> shots = appScreenshots == null ? new ArrayList<String>() : new ArrayList<String>(appScreenshots);
        final String icon = (appIconList != null && appIconList.size() > 0) ? appIconList.get(0) : null;
        final java.util.concurrent.CountDownLatch latch = thumbsLatch;
        final Context appCtx = getApplicationContext();
        Thread t = new Thread(new Runnable() {
            public void run() {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                try {
                    if (latch != null) latch.await(20, java.util.concurrent.TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    return;
                }
                for (int i = 0; i < shots.size(); i++) {
                    if (isFinishing()) return;
                    MainActivity.loadFullSync(appCtx, shots.get(i));
                }
                if (isFinishing()) return;
                if (icon != null) MainActivity.loadFullSync(appCtx, icon);
            }
        });
        t.start();
    }

    private void refreshOverlayImages() {
        if (overlayGallery == null || overlayImages == null) return;
        int first = overlayGallery.getFirstVisiblePosition();
        int count = overlayGallery.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = overlayGallery.getChildAt(i);
            int pos = first + i;
            if (child instanceof ImageView && pos >= 0 && pos < overlayImages.size()) {
                MainActivity.swapToFull((ImageView) child, overlayImages.get(pos), 0);
            }
        }
    }

    private void closeOverlay() {
        if (overlayLayout == null || overlayLayout.getVisibility() != View.VISIBLE) return;
        if (closing) {
            finishClose();
            return;
        }
        handler.removeCallbacks(swapToFullRunnable);
        if (!startClose()) finishClose();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (overlayLayout != null && overlayLayout.getVisibility() == View.VISIBLE) {
                closeOverlay();
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    private class ScreenshotAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return overlayImages != null ? overlayImages.size() : 0;
        }

        @Override
        public Object getItem(int position) {
            return overlayImages.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            ImageView img;
            if (convertView == null) {
                img = new ImageView(DetailsActivity.this);
                img.setLayoutParams(new Gallery.LayoutParams(ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.FILL_PARENT));
                img.setScaleType(ImageView.ScaleType.FIT_CENTER);

                int paddingW = galleryPadW();
                int paddingH = galleryPadH();
                img.setPadding(paddingW, paddingH, paddingW, paddingH);
            } else {
                img = (ImageView) convertView;
            }

            img.setContentDescription(getString(R.string.desc_screenshot_format, position + 1, overlayImages.size()));
            String url = overlayImages.get(position);
            MainActivity.showFullOrSmall(img, url, overlayShowFull || position == overlayStartIndex);

            return img;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (SingleInstance.refreshIfStale(this)) return;
        updateButtonState();
        if (downloadUi == null) {
            downloadUi = new DownloadUi(this, ghostTitle, new DownloadUi.Callback() {
                public void onDownloadUiChanged() {
                    if (!isFinishing()) updateButtonState();
                }
            });
        }
        downloadUi.start();
    }

    private static final String STATE_PICKED = "picked_version";

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean(STATE_PICKED, userPickedVersion);
    }

    @Override
    protected void onPause() {
        if (downloadUi != null) downloadUi.stop();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        SingleInstance.release(this);
        destroyed = true;
        if (versionDialog != null) {
            try { versionDialog.dismiss(); } catch (Exception e) { }
            versionDialog = null;
        }
        handler.removeCallbacksAndMessages(null);
        if (zoomView != null) zoomView.stop();
        MainActivity.clearFullCache();
        if (pendingReviewsAccountCheck != null) {
            pendingReviewsAccountCheck.cancel();
            pendingReviewsAccountCheck = null;
        }
        if (reviewsWebView != null) {
            cancelReviewsTimeout();
            reviewsWebView.stopLoading();
            reviewsWebView.setWebViewClient(null);
            reviewsWebView.setWebChromeClient(null);
            reviewsWebView.destroy();
            reviewsWebView = null;
            CookieHelper.flush();
        }
    }

    private void openInstalledApp() {
        Intent launchIntent = getPackageManager().getLaunchIntentForPackage(currentPkg);
        if (launchIntent != null) {
            startActivity(launchIntent);
        } else {
            Toast.makeText(this, R.string.toast_cannot_open_app, Toast.LENGTH_SHORT).show();
        }
    }

    private void updateButtonState() {
        boolean isLegacy = MainActivity.isLegacyDownloadActive(this);

        if (isDownloadingThisApp()) {
            btnDownload.setText(R.string.btn_cancel);
            setDownloadEnabled(true);
            return;
        }

        if (currentPkg == null || currentPkg.length() == 0) {
            btnState = STATE_INSTALL;
            btnDownload.setText(isLegacy ? R.string.btn_state_download : R.string.btn_state_install);
            setDownloadEnabled(selectedCompatible());
            return;
        }

        try {
            PackageInfo pInfo = getPackageManager().getPackageInfo(currentPkg, 0);
            String installedVersion = pInfo.versionName;

            if (Utils.isVersionOlder(installedVersion, siteVersion)) {
                btnState = STATE_UPDATE;
                btnDownload.setText(isLegacy ? R.string.btn_state_download : R.string.btn_state_update);
            } else if (userPickedVersion && Utils.isVersionOlder(siteVersion, installedVersion)) {
                btnState = STATE_INSTALL;
                btnDownload.setText(isLegacy ? R.string.btn_state_download : R.string.btn_state_install);
            } else {
                btnState = STATE_OPEN;
                btnDownload.setText(R.string.btn_state_open);
            }
        } catch (PackageManager.NameNotFoundException e) {
            btnState = STATE_INSTALL;
            btnDownload.setText(isLegacy ? R.string.btn_state_download : R.string.btn_state_install);
        }
        setDownloadEnabled(btnState == STATE_OPEN || selectedCompatible());
    }

    private boolean isDownloadingThisApp() {
        return DownloadCenter.isTracked(currentPkg, appName);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuItem itemOpen = menu.add(0, MENU_ID_OPEN, 0, R.string.btn_state_open);
        Utils.showInActionBar(itemOpen, Utils.SHOW_AS_ACTION_NEVER);

        MenuItem itemUninstall = menu.add(0, MENU_ID_UNINSTALL, 1, R.string.menu_uninstall);
        Utils.showInActionBar(itemUninstall, Utils.SHOW_AS_ACTION_NEVER);

        MenuItem itemShare = menu.add(0, MENU_ID_SHARE, 2, R.string.menu_share);
        itemShare.setIcon(android.R.drawable.ic_menu_share);
        Utils.showInActionBar(itemShare, Utils.SHOW_AS_ACTION_NEVER);

        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        MenuItem itemOpen = menu.findItem(MENU_ID_OPEN);
        if (itemOpen != null) {

            itemOpen.setVisible(btnState != STATE_OPEN && isCurrentPackageInstalled());
        }
        MenuItem itemUninstall = menu.findItem(MENU_ID_UNINSTALL);
        if (itemUninstall != null) {
            itemUninstall.setVisible(!isSelfPackage() && isCurrentPackageInstalled());
        }
        return super.onPrepareOptionsMenu(menu);
    }

    private boolean isSelfPackage() {
        return SELF_PACKAGE.equals(currentPkg);
    }

    private boolean isCurrentPackageInstalled() {
        if (currentPkg == null || currentPkg.length() == 0) {
            return false;
        }
        try {
            getPackageManager().getPackageInfo(currentPkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private static final String SHARE_DOMAIN = "oddmarket.ct.ws";

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (Utils.handleHomeMenuItem(this, item)) {
            return true;
        }

        if (item.getItemId() == MENU_ID_OPEN) {
            openInstalledApp();
            return true;
        }

        if (item.getItemId() == MENU_ID_SHARE) {
            String url = "https://" + SHARE_DOMAIN + "/?" + currentPkg;
            Intent sendIntent = new Intent();
            sendIntent.setAction(Intent.ACTION_SEND);
            sendIntent.putExtra(Intent.EXTRA_TEXT, url);
            sendIntent.setType("text/plain");
            startActivity(Intent.createChooser(sendIntent, getString(R.string.share_chooser_title)));
            return true;
        }

        if (item.getItemId() == MENU_ID_UNINSTALL) {
            performUninstall();
            return true;
        }

        return super.onOptionsItemSelected(item);
    }

    private void performUninstall() {
        if (isSelfPackage() || !isCurrentPackageInstalled()) {
            return;
        }

        Utils.runBackground(new Runnable() {
            public void run() {
                final boolean rootAvailable = Utils.isRootAvailable();
                if (rootAvailable) {
                    final boolean success = Utils.uninstallPackageAsRoot(currentPkg);
                    handler.post(new Runnable() {
                        public void run() {
                            if (success) {
                                Toast.makeText(DetailsActivity.this, R.string.toast_root_uninstall_success, Toast.LENGTH_SHORT).show();
                                updateButtonState();
                            } else {
                                Toast.makeText(DetailsActivity.this, R.string.toast_cannot_uninstall_app, Toast.LENGTH_SHORT).show();
                            }
                        }
                    });
                } else {
                    handler.post(new Runnable() {
                        public void run() {
                            if (!Utils.launchUninstallIntent(DetailsActivity.this, currentPkg)) {
                                Toast.makeText(DetailsActivity.this, R.string.toast_cannot_uninstall_app, Toast.LENGTH_SHORT).show();
                            }
                        }
                    });
                }
            }
        });
    }

    private void downloadAndInstall(final String apkUrl, final String appName) {
        if (!Environment.getExternalStorageState().equals(Environment.MEDIA_MOUNTED)) {
            Toast.makeText(this, R.string.toast_sdcard_required, Toast.LENGTH_SHORT).show();
            return;
        }

        if (android.os.Build.VERSION.SDK_INT >= 23) {
            try {
                if (!Api23.isGranted(this, "android.permission.WRITE_EXTERNAL_STORAGE")) {
                    pendingApkUrl = apkUrl;
                    pendingAppName = appName;

                    Api23.request(this, "android.permission.WRITE_EXTERNAL_STORAGE", REQUEST_WRITE_STORAGE);
                    return;
                }
            } catch (Throwable e) {
            }
        }

        startDownloadTask(apkUrl, appName);
    }

    private void startDownloadTask(String apkUrl, String appName) {

        if (isDownloadingThisApp()) return;

        requestNotificationPermission();

        boolean started = DownloadCenter.begin(this, apkUrl, appName, currentPkg,
                btnState == STATE_UPDATE, getIntent().getExtras());
        if (!started) {
            Toast.makeText(this, R.string.toast_download_start_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void requestNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT < 33) return;
        try {
            if (!Api23.isGranted(this, "android.permission.POST_NOTIFICATIONS")) {
                Api23.request(this, "android.permission.POST_NOTIFICATIONS", REQUEST_POST_NOTIFICATIONS);
            }
        } catch (Throwable ignored) {
        }
    }

    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == REQUEST_WRITE_STORAGE) {
            if (grantResults != null && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                if (pendingApkUrl != null && pendingAppName != null) {
                    startDownloadTask(pendingApkUrl, pendingAppName);
                    pendingApkUrl = null;
                    pendingAppName = null;
                }
            } else {
                Toast.makeText(this, R.string.toast_permission_denied_download, Toast.LENGTH_SHORT).show();
            }
        }
    }

    private static final class NoAutoScrollScrollView extends TitleScrollView {
        private boolean followFocus = false;

        NoAutoScrollScrollView(Context context) {
            super(context);
        }

        void setFollowFocus(boolean on) {
            followFocus = on;
        }

        @Override
        protected int computeScrollDeltaToGetChildRectOnScreen(Rect rect) {
            return followFocus ? super.computeScrollDeltaToGetChildRectOnScreen(rect) : 0;
        }
    }

    private static boolean isNavKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                || keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                || keyCode == KeyEvent.KEYCODE_TAB;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        boolean nav = detailsScroll != null && isNavKey(event.getKeyCode());
        if (nav) detailsScroll.setFollowFocus(true);
        try {
            return super.dispatchKeyEvent(event);
        } finally {
            if (nav) detailsScroll.setFollowFocus(false);
        }
    }
}
