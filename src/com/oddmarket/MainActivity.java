package com.oddmarket;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ScrollView;
import android.widget.LinearLayout;
import android.widget.FrameLayout;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(Utils.applyLocale(newBase));
    }
    private TitleScrollView scrollView;
    private ListView listView;
    private Button tabApps, tabGames;
    private TextView statusTextView;
    private View headerView;
    private TextView errorOverlay;
    private boolean errorOverlayShown = false;
    private final Runnable errorHideRunnable = new Runnable() {
        public void run() {
            if (!errorOverlayShown) return;
            errorOverlayShown = false;
            if (errorOverlay != null) errorOverlay.setVisibility(View.GONE);
            if (listView != null && statusTextView != null && statusTextView.getVisibility() != View.VISIBLE) {
                listView.setVisibility(View.VISIBLE);
            }
        }
    };
    private TextView accountBadgeView;

    private static final int ID_BANNER = Utils.generateViewId();

    private View bannerContainer;
    private View bannerSlotView;
    private FrameLayout bannerLabelSlot;
    private boolean bannerPresent = false;
    private ImageView bannerViewFront;
    private ImageView bannerViewBack;

    private List<AppItem> appList = new ArrayList<AppItem>();
    private AppAdapter adapter;

    private final Map<String, Double> ratingsByPkg = new LinkedHashMap<String, Double>();

    private String currentTab = "all";
    private String currentSearchQuery = "";

    private boolean isTablet = false;
    private String deepLinkPackage = null;
    private boolean lastRussianDomainState = false;

    private int currentPage = 1;
    private int lastLoadedPage = 1;
    private String pageText;
    private int pageTextFor = -1;

    private String lastLoadedTab = null;
    private String lastLoadedQuery = null;
    private boolean hasMorePages = false;
    private boolean hasPrevPages = false;
    private boolean isLoading = false;
    private int requestSeq = 0;

    private boolean isDestroyed = false;

    private static final long ACCOUNT_CHECK_THROTTLE_MS = 30000;
    private static final long RATINGS_THROTTLE_MS = 600000;
    private long lastAccountCheckMs = -1;
    private long lastRatingsOkMs = 0;

    private AccountManager.Cancelable pendingAccountCheck;
    private AccountManager.Cancelable pendingRatingsFetch;
    private AccountManager.Cancelable pendingDeleteAccount;

    private boolean forceAccountCheckOnNextResume = false;
    private boolean accountRefreshDeferred = false;

    private android.os.Handler searchHandler = new android.os.Handler();
    private Runnable searchRunnable = new Runnable() {
        public void run() {
            if (isDestroyed) return;
            currentPage = 1;
            loadData(true, true);
        }
    };

    private List<JSONObject> bannersList = new ArrayList<JSONObject>();
    private int currentBannerIdx = 0;
    private boolean isFrontVisible = true;
    private int bannerLoadSeq = 0;
    private int bannerSeq = 0;
    private int bannerSkip = 0;
    private boolean bannerPaused = false;
    private Runnable bannerFinishRunnable;
    private android.os.Handler bannerHandler = new android.os.Handler();
    private Runnable bannerRunnable = new Runnable() {
        public void run() {
            if (isDestroyed) return;
            switchBanner();
        }
    };

    private static final class IconCache {
        private final int maxBytes;

        IconCache(int maxBytes) {
            this.maxBytes = maxBytes;
        }

        private final LinkedHashMap<String, Bitmap> map =
                new LinkedHashMap<String, Bitmap>(16, 0.75f, true);
        private int currentBytes = 0;

        private static int sizeOf(Bitmap b) {
            if (b == null) return 0;
            return b.getRowBytes() * b.getHeight();
        }

        synchronized void clear() {
            map.clear();
            currentBytes = 0;
        }

        synchronized Bitmap get(String key) {
            return map.get(key);
        }

        synchronized void put(String key, Bitmap value) {
            if (value == null) return;
            if (sizeOf(value) > maxBytes / 2) return;
            Bitmap old = map.put(key, value);
            currentBytes += sizeOf(value) - sizeOf(old);
            if (old != null && old != value) BitmapPool.offer(old);
            trimTo(maxBytes);
        }

        synchronized void trimTo(int limit) {
            Iterator<Map.Entry<String, Bitmap>> it = map.entrySet().iterator();
            while (currentBytes > limit && it.hasNext()) {
                Map.Entry<String, Bitmap> eldest = it.next();
                currentBytes -= sizeOf(eldest.getValue());
                it.remove();
                if (limit >= maxBytes) BitmapPool.offer(eldest.getValue());
            }
        }
    }

    private static int iconCacheLimit() {
        long max = Runtime.getRuntime().maxMemory();
        long limit = Math.min(12L * 1024 * 1024, max / 8);
        return (int) Math.max(3L * 1024 * 1024, limit);
    }

    public static final IconCache iconCache = new IconCache(iconCacheLimit());
    private static final IconCache fullCache = new IconCache(fullCacheLimit());

    private class AspectImageView extends ImageView {
        public AspectImageView(Context context) {
            super(context);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            android.graphics.drawable.Drawable d = getDrawable();
            if (d != null && d.getIntrinsicWidth() > 0) {
                int width = View.MeasureSpec.getSize(widthMeasureSpec);
                int height = width * d.getIntrinsicHeight() / d.getIntrinsicWidth();
                setMeasuredDimension(width, height);
            } else {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            }
        }
    }

    private FrameLayout bannerImageWrapper;
    private FrameLayout rootLayout;
    private GhostTitle ghostTitle;
    private DownloadUi downloadUi;

    private static final long SEARCH_DEBOUNCE_MS = 350L;
    private static final long PAGE_CACHE_TTL_MS = 90L * 1000L;

    private static final class CachedPage {
        List<AppItem> items;
        boolean more;
        boolean prev;
        long time;
    }

    private static final LinkedHashMap<String, CachedPage> pageCache =
            new LinkedHashMap<String, CachedPage>(16, 0.75f, true) {
                protected boolean removeEldestEntry(Map.Entry<String, CachedPage> eldest) {
                    return size() > 10;
                }
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SingleInstance.track(this);

        GhostTitle.prepareWindow(this);

        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN | android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        setTitle(R.string.app_name);

        initPreferences();
        if (savedInstanceState != null) {
            String t = savedInstanceState.getString("tab");
            if (t != null) currentTab = t;
            currentPage = Math.max(1, savedInstanceState.getInt("page", 1));
            String q = savedInstanceState.getString("query");
            if (q != null) currentSearchQuery = q;
        }
        detectTablet();
        buildRootLayout();
        bindViews();
        buildBannerContainer();
        wireBannerClick();
        wireListAdapter();
        wireTabButtons();
        wireFocusOrder();

        handleDeepLink(getIntent());
        checkAndOpenDeepLink();

        Map<String, Double> cachedRatings = AccountManager.cachedRatings(this);
        if (cachedRatings != null) {
            ratingsByPkg.putAll(cachedRatings);
        }

        loadData(true);
        loadBanners();
        askNotificationPermissionOnce();
        if (!permDialogPending) askStorageAccessOnce();

        listView.post(new Runnable() {
            public void run() {
                listView.requestFocus();
            }
        });
    }

    private boolean permDialogPending = false;

    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == 311) {
            permDialogPending = false;
            askStorageAccessOnce();
        }
    }

    private void askStorageAccessOnce() {
        try {
            android.content.SharedPreferences prefs = getSharedPreferences("prefs", MODE_PRIVATE);
            if (prefs.getBoolean("storage_perm_asked", false)) return;
            FileLogger.init(this);
            if (FileLogger.hasExternalAccess()) return;
            Utils.savePrefs(prefs.edit().putBoolean("storage_perm_asked", true));
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                try {
                    startActivity(new Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION",
                            Uri.parse("package:" + getPackageName())));
                } catch (Exception e) {
                    startActivity(new Intent("android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION"));
                }
            } else if (android.os.Build.VERSION.SDK_INT >= 23) {
                Api23.request(this, "android.permission.WRITE_EXTERNAL_STORAGE", 312);
            }
        } catch (Throwable ignored) {
        }
    }

    private void askNotificationPermissionOnce() {
        if (android.os.Build.VERSION.SDK_INT < 33) return;
        try {
            android.content.SharedPreferences prefs = getSharedPreferences("prefs", MODE_PRIVATE);
            if (prefs.getBoolean("notif_perm_asked", false)) return;
            if (Api23.isGranted(this, "android.permission.POST_NOTIFICATIONS")) return;
            Utils.savePrefs(prefs.edit().putBoolean("notif_perm_asked", true));
            permDialogPending = true;
            Api23.request(this, "android.permission.POST_NOTIFICATIONS", 311);
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onTitleChanged(CharSequence title, int color) {
        super.onTitleChanged(title, color);
        if (ghostTitle != null) ghostTitle.setTitle(title);
    }

    private void initPreferences() {
        android.content.SharedPreferences prefs = getSharedPreferences("prefs", MODE_PRIVATE);
        if (!prefs.contains("rus_url_fix")) {
            boolean isRu = "RU".equalsIgnoreCase(Utils.deviceCountry);
            Utils.savePrefs(prefs.edit().putBoolean("rus_url_fix", isRu));
        }
        if (!prefs.contains("legacy_download")) {
            Utils.savePrefs(prefs.edit().putBoolean("legacy_download", false));
        }
        lastRussianDomainState = isRussianDomainActive(this);
    }

    private static final int TAB_MIN_HEIGHT_DP = 50;
    private static final int TAB_MAX_HEIGHT_DP = 55;
    private static final float TAB_HEIGHT_FRACTION = 0.07f;

    private int tabButtonHeightPx() {
        DisplayMetrics m = getResources().getDisplayMetrics();
        int dp = Math.round(m.heightPixels / m.density * TAB_HEIGHT_FRACTION);
        if (dp < TAB_MIN_HEIGHT_DP) dp = TAB_MIN_HEIGHT_DP;
        if (dp > TAB_MAX_HEIGHT_DP) dp = TAB_MAX_HEIGHT_DP;
        return (int) (dp * m.density + 0.5f);
    }

    private void detectTablet() {
        DisplayMetrics metrics = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getMetrics(metrics);
        float dpWidth = metrics.widthPixels / metrics.density;
        isTablet = dpWidth >= 600;
    }

    static int bgColor() {
        return Theme.isDark() ? Theme.windowBackground() : Theme.tabRowBackground();
    }

    static int elColor() {
        return Theme.isDark() ? Theme.tabRowBackground() : Theme.windowBackground();
    }

    private void buildRootLayout() {
        rootLayout = new FrameLayout(this);
        rootLayout.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.FILL_PARENT));
        LinearLayout originalView = (LinearLayout) LayoutInflater.from(this).inflate(R.layout.main, null);
        originalView.setBackgroundColor(elColor());
        headerView = originalView.findViewById(R.id.main_header);
        if (headerView != null) headerView.setBackgroundColor(bgColor());

        accountBadgeView = new TextView(this);
        accountBadgeView.setTextSize(13);
        accountBadgeView.setTextColor(Theme.textSecondary());
        accountBadgeView.setVisibility(View.GONE);
        if (!isTablet && headerView instanceof LinearLayout) {
            accountBadgeView.setPadding(
                    Theme.dpToPx(this, 12), Theme.dpToPx(this, 6),
                    Theme.dpToPx(this, 12), Theme.dpToPx(this, 2));
            accountBadgeView.setGravity(android.view.Gravity.RIGHT);
            LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ((LinearLayout) headerView).addView(accountBadgeView, 0, badgeParams);
        }
        updateAccountBadge(AccountManager.cachedNickname(this));

        scrollView = new TitleScrollView(this);
        scrollView.setBackgroundColor(bgColor());
        scrollView.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.FILL_PARENT));
        scrollView.setFillViewport(true);

        if (android.os.Build.VERSION.SDK_INT >= 5) {
            try {
                Api5.setScrollbarFadingEnabled(scrollView, false);
            } catch (Throwable e) {
            }
        }

        scrollView.setVerticalScrollBarEnabled(true);
        scrollView.addView(originalView);

        rootLayout.addView(scrollView, 0);
        statusTextView = StatusCenter.create(this);
        rootLayout.addView(statusTextView, StatusCenter.params());
        errorOverlay = StatusCenter.create(this);
        rootLayout.addView(errorOverlay, StatusCenter.params());

        StatusCenter.track(rootLayout, new StatusCenter.Source() {
            public int obstructionPx() {
                return statusObstructionPx();
            }
        }, statusTextView, errorOverlay);

        setContentView(rootLayout);
        Theme.applyFonts(rootLayout);

        ghostTitle = GhostTitle.attach(this).setBackVisible(false).setSearchVisible(true).setMenuVisible(true)
                .setSearchAction(new Runnable() {
                    public void run() {
                        startActivity(new Intent(MainActivity.this, SearchActivity.class));
                    }
                })
                .setLogoAction(new Runnable() {
                    public void run() {
                        reloadAll();
                    }
                })
                .setMode(GhostTitle.MODE_NORMAL).setBaseColor(bgColor()).trackScroll(scrollView);

        ghostTitle.setTitleImage(getResources().getIdentifier("dm", "drawable", getPackageName()));
    }

    private void bindViews() {
        listView = (ListView) findViewById(R.id.app_list);
        listView.setBackgroundColor(0x00000000);
        listView.setCacheColorHint(0x00000000);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        listView.setFocusable(true);
        listView.setFocusableInTouchMode(true);
        listView.setItemsCanFocus(true);

        tabApps = (Button) findViewById(R.id.tab_apps);
        tabGames = (Button) findViewById(R.id.tab_games);
        TouchExpander.expand(tabApps);
        TouchExpander.expand(tabGames);
        tabApps.setTextColor(Theme.textPrimary());
        tabGames.setTextColor(Theme.textPrimary());
        applyTabBackgrounds();

        int tabH = tabButtonHeightPx();
        for (Button b : new Button[]{tabApps, tabGames}) {
            ViewGroup.LayoutParams lp = b.getLayoutParams();
            if (lp != null) {
                lp.height = tabH;
                b.setLayoutParams(lp);
            }
        }

        syncBannerTopSpacer();

        bannerImageWrapper = (FrameLayout) findViewById(R.id.banner_container);
        bannerImageWrapper.setVisibility(View.VISIBLE);
        bannerImageWrapper.setFocusable(true);
        bannerImageWrapper.setBackgroundDrawable(Theme.rowSelectorBackground());
        bannerImageWrapper.setForeground(bannerFocusFrame());
    }

    private android.graphics.drawable.Drawable bannerFocusFrame() {
        android.graphics.drawable.GradientDrawable ring = new android.graphics.drawable.GradientDrawable();
        ring.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        ring.setColor(0x00000000);
        ring.setStroke(Math.max(2, Theme.dpToPx(this, 2)), Theme.linkColor());
        android.graphics.drawable.StateListDrawable sel = new android.graphics.drawable.StateListDrawable();
        sel.addState(new int[]{android.R.attr.state_focused}, ring);
        sel.addState(new int[]{}, new android.graphics.drawable.ColorDrawable(0x00000000));
        return sel;
    }

    private void buildBannerContainer() {
        bannerImageWrapper.removeAllViews();

        bannerViewBack = new AspectImageView(this);
        bannerViewBack.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        bannerViewBack.setScaleType(ImageView.ScaleType.FIT_XY);
        bannerImageWrapper.addView(bannerViewBack);

        bannerViewFront = new AspectImageView(this);
        bannerViewFront.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        bannerViewFront.setScaleType(ImageView.ScaleType.FIT_XY);
        bannerImageWrapper.addView(bannerViewFront);

        ViewGroup mainLayout = (ViewGroup) bannerImageWrapper.getParent();
        int bannerIndex = mainLayout.indexOfChild(bannerImageWrapper);
        mainLayout.removeView(bannerImageWrapper);

        bannerImageWrapper.setPadding(0, 0, 0, 0);

        LayoutInflater inflater = LayoutInflater.from(this);
        if (isTablet) {
            View row = inflater.inflate(R.layout.banner_row_tablet, mainLayout, false);
            FrameLayout slot = (FrameLayout) row.findViewById(R.id.banner_slot);
            bannerSlotView = slot;
            bannerImageWrapper.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            slot.addView(bannerImageWrapper);

            bannerLabelSlot = (FrameLayout) row.findViewById(R.id.banner_dummy);
            if (accountBadgeView != null) Theme.applyFont(accountBadgeView);

            row.setVisibility(View.GONE);
            mainLayout.addView(row, bannerIndex);

            bannerContainer = row;
        } else {
            View row = inflater.inflate(R.layout.banner_row_phone, mainLayout, false);
            bannerImageWrapper.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            ((ViewGroup) row).addView(bannerImageWrapper);

            row.setVisibility(View.GONE);
            mainLayout.addView(row, bannerIndex);

            bannerContainer = row;
        }
        syncBannerRow();
    }

    private void syncBannerRow() {
        if (bannerContainer == null || tabApps == null) return;
        boolean rowVisible = bannerPresent;
        if (bannerSlotView != null) {
            bannerSlotView.setVisibility(bannerPresent ? View.VISIBLE : View.GONE);
        }
        bannerContainer.setVisibility(rowVisible ? View.VISIBLE : View.GONE);
        syncUpTargets();
        placeAccountBadge();
        syncBannerTopSpacer();

        View tabRow = (View) tabApps.getParent();
        ViewGroup.LayoutParams lp = tabRow.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            int want = rowVisible ? Theme.dpToPx(this, 10) : 0;
            if (mlp.topMargin != want) {
                mlp.topMargin = want;
                tabRow.setLayoutParams(mlp);
            }
        }
    }

    private void placeAccountBadge() {
        if (accountBadgeView == null || !(headerView instanceof LinearLayout)) return;
        boolean inRow = isTablet && bannerPresent && bannerLabelSlot != null;
        ViewGroup cur = accountBadgeView.getParent() instanceof ViewGroup
                ? (ViewGroup) accountBadgeView.getParent() : null;
        if (inRow) {
            if (cur == bannerLabelSlot) return;
            if (cur != null) cur.removeView(accountBadgeView);
            accountBadgeView.setPadding(0, 0, Theme.dpToPx(this, 8), 0);
            accountBadgeView.setIncludeFontPadding(false);
            accountBadgeView.setGravity(android.view.Gravity.RIGHT);
            FrameLayout.LayoutParams badgeParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            badgeParams.gravity = android.view.Gravity.TOP | android.view.Gravity.RIGHT;
            bannerLabelSlot.addView(accountBadgeView, badgeParams);
        } else {
            if (cur == headerView) return;
            if (cur != null) cur.removeView(accountBadgeView);
            accountBadgeView.setPadding(
                    Theme.dpToPx(this, 12), Theme.dpToPx(this, 6),
                    Theme.dpToPx(this, 12), Theme.dpToPx(this, 2));
            accountBadgeView.setIncludeFontPadding(true);
            accountBadgeView.setGravity(android.view.Gravity.RIGHT);
            LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ((LinearLayout) headerView).addView(accountBadgeView, 0, badgeParams);
        }
    }

    private void wireBannerClick() {
        bannerImageWrapper.setContentDescription(getString(R.string.desc_banner));
        bannerImageWrapper.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (currentBannerIdx < bannersList.size()) {
                    JSONObject cur = bannersList.get(currentBannerIdx);
                    String link = cur.optString("link");
                    if (link != null && link.length() > 0) {
                        link = MainActivity.applyRussianDomain(MainActivity.this, link);
                        try {
                            if (link.startsWith("web://")) {
                                String httpLink = "http://" + link.substring(6);
                                Intent intent = new Intent(MainActivity.this, WebActivity.class);
                                intent.putExtra("url", httpLink);
                                startActivity(intent);
                            } else {
                                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(link));
                                startActivity(intent);
                            }
                        } catch (Exception e) {
                        }
                    }
                }
            }
        });
    }

    private void wireListAdapter() {
        adapter = new AppAdapter(this, appList);
        listView.setAdapter(adapter);
    }

    private String pageCacheKey(int page, String tab, String query) {
        return page + "|" + tab + "|" + (query == null ? "" : query);
    }

    private CachedPage freshCache(int page, String tab, String query) {
        CachedPage c = pageCache.get(pageCacheKey(page, tab, query));
        if (c != null && android.os.SystemClock.uptimeMillis() - c.time < PAGE_CACHE_TTL_MS) return c;
        return null;
    }

    private void wireTabButtons() {
        tabApps.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                currentTab = currentTab.equals("a") ? "all" : "a";
                updateTabUI();
                currentPage = 1;
                loadData(true);
            }
        });

        tabGames.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                currentTab = currentTab.equals("b") ? "all" : "b";
                updateTabUI();
                currentPage = 1;
                loadData(true);
            }
        });
    }

    private void wireFocusOrder() {
        bannerImageWrapper.setId(ID_BANNER);
        bannerImageWrapper.setNextFocusDownId(R.id.tab_apps);

        tabApps.setNextFocusRightId(R.id.tab_games);
        tabApps.setNextFocusDownId(R.id.app_list);

        tabGames.setNextFocusLeftId(R.id.tab_apps);
        tabGames.setNextFocusDownId(R.id.app_list);

        listView.setNextFocusUpId(R.id.tab_apps);
        syncUpTargets();
    }

    private void syncUpTargets() {
        if (tabApps == null || tabGames == null) return;
        int bar = ghostTitle != null ? ghostTitle.getId() : View.NO_ID;
        int up = bannerPresent ? ID_BANNER : bar;
        tabApps.setNextFocusUpId(up);
        tabGames.setNextFocusUpId(up);
        if (bannerImageWrapper != null) bannerImageWrapper.setNextFocusUpId(bar);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (SingleInstance.refreshIfStale(this)) return;
        if (downloadUi == null) downloadUi = new DownloadUi(this, ghostTitle, null);
        downloadUi.start();
        UpdateChecker.checkNowAsync(this);

        boolean currentRussianDomainState = isRussianDomainActive(this);
        if (lastRussianDomainState != currentRussianDomainState) {
            lastRussianDomainState = currentRussianDomainState;
            currentPage = 1;
            loadData(true);
            loadBanners();
        }

        refreshAccountStatus(forceAccountCheckOnNextResume);
        forceAccountCheckOnNextResume = false;

        resumeBannerRotation();
    }

    private int bannerDelayMs(JSONObject b) {
        int sec = b == null ? 5 : b.optInt("time", 5);
        if (sec < 2) sec = 2;
        if (sec > 120) sec = 120;
        return sec * 1000;
    }

    private void resumeBannerRotation() {
        bannerPaused = false;
        bannerHandler.removeCallbacks(bannerRunnable);
        if (isDestroyed || bannersList.size() <= 1) return;
        JSONObject cur = currentBannerIdx < bannersList.size() ? bannersList.get(currentBannerIdx) : null;
        bannerHandler.postDelayed(bannerRunnable, bannerDelayMs(cur));
    }

    private void finishBannerFade() {
        Runnable r = bannerFinishRunnable;
        if (r == null) return;
        bannerHandler.removeCallbacks(r);
        r.run();
    }

    private void cancelPendingAccountWork() {
        if (pendingAccountCheck != null) {
            pendingAccountCheck.cancel();
            pendingAccountCheck = null;
        }
    }

    private void reloadAll() {
        currentPage = 1;

        lastRatingsOkMs = 0;
        loadData(true);
        loadBanners();
        accountRefreshDeferred = true;

        bannerHandler.postDelayed(new Runnable() {
            public void run() { runDeferredAccountRefresh(); }
        }, 8000);
    }

    private void runDeferredAccountRefresh() {
        if (!accountRefreshDeferred) return;
        accountRefreshDeferred = false;
        bannerHandler.postDelayed(new Runnable() {
            public void run() {
                if (!isDestroyed) refreshAccountStatus(true);
            }
        }, 300);
    }

    private void refreshAccountStatus(final boolean force) {
        if (!force && lastAccountCheckMs >= 0) {
            long since = android.os.SystemClock.elapsedRealtime() - lastAccountCheckMs;
            if (since >= 0 && since < ACCOUNT_CHECK_THROTTLE_MS) return;
        }
        if (pendingAccountCheck != null) {
            pendingAccountCheck.cancel();
            pendingAccountCheck = null;
        }
        pendingAccountCheck = AccountManager.check(this, rootLayout, new AccountManager.Callback() {
            public void onResult(boolean loggedIn, String nickname) {
                pendingAccountCheck = null;
                lastAccountCheckMs = android.os.SystemClock.elapsedRealtime();
                if (isDestroyed) return;
                Utils.refreshOptionsMenu(MainActivity.this);
                updateAccountBadge(nickname);

                bannerHandler.postDelayed(new Runnable() {
                    public void run() { fetchRatings(); }
                }, 600);
            }
        });
    }

    private void syncBannerTopSpacer() {
        if (headerView == null || accountBadgeView == null) return;
        boolean badgeInHeader = accountBadgeView.getParent() == headerView
                && accountBadgeView.getVisibility() == View.VISIBLE;
        headerView.setPadding(headerView.getPaddingLeft(), badgeInHeader ? 0 : Theme.dpToPx(this, 10),
                headerView.getPaddingRight(), headerView.getPaddingBottom());
    }

    private void updateAccountBadge(String nickname) {
        if (accountBadgeView == null) return;

        if (nickname == null || nickname.length() == 0 || !AccountManager.isAccountSystemReachable(this)) {
            accountBadgeView.setVisibility(View.GONE);
            accountBadgeView.setText("");
            syncBannerTopSpacer();
            syncBannerRow();
            return;
        }

        String formatted = getString(R.string.signed_in_as, nickname);
        android.text.SpannableString spannable = new android.text.SpannableString(formatted);
        int start = formatted.indexOf(nickname);
        if (start >= 0) {
            spannable.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                    start, start + nickname.length(), android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        accountBadgeView.setText(spannable);
        accountBadgeView.setVisibility(View.VISIBLE);
        syncBannerTopSpacer();
        syncBannerRow();
    }

    private void performLogout() {
        cancelPendingAccountWork();
        CookieHelper.clearSessionCookie(UrlBuilder.BASE_URL);
        AccountManager.forceLoggedOut(this);
        Utils.refreshOptionsMenu(this);
        updateAccountBadge(null);

        reloadAll();
    }

    private void openWebScreen(String url) {
        openWebScreen(url, false);
    }

    private void openWebScreen(String url, boolean ghostHidden) {

        forceAccountCheckOnNextResume = true;
        Intent intent = new Intent(this, WebActivity.class);
        intent.putExtra("url", url);
        intent.putExtra("ghost_hidden", ghostHidden);
        startActivity(intent);
    }

    @Override
    protected void onPause() {
        bannerPaused = true;
        searchHandler.removeCallbacks(searchRunnable);
        bannerHandler.removeCallbacks(bannerRunnable);
        if (downloadUi != null) downloadUi.stop();
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("tab", currentTab);
        outState.putInt("page", currentPage);
        outState.putString("query", currentSearchQuery);
    }

    @Override
    protected void onDestroy() {
        isDestroyed = true;
        SingleInstance.release(this);
        searchHandler.removeCallbacks(searchRunnable);
        bannerHandler.removeCallbacks(bannerRunnable);
        if (bannerFinishRunnable != null) bannerHandler.removeCallbacks(bannerFinishRunnable);
        bannerSeq++;
        if (pendingAccountCheck != null) {
            pendingAccountCheck.cancel();
            pendingAccountCheck = null;
        }
        if (pendingRatingsFetch != null) {
            pendingRatingsFetch.cancel();
            pendingRatingsFetch = null;
        }
        if (pendingDeleteAccount != null) {
            pendingDeleteAccount.cancel();
            pendingDeleteAccount = null;
        }
        super.onDestroy();
    }

    private void updateTabUI() {
        if (currentTab.equals("all")) {
            tabApps.setText(R.string.tab_apps);
            tabGames.setText(R.string.tab_games);
        } else if (currentTab.equals("a")) {
            tabApps.setText(R.string.tab_all);
            tabGames.setText(R.string.tab_games);
        } else if (currentTab.equals("b")) {
            tabApps.setText(R.string.tab_apps);
            tabGames.setText(R.string.tab_all);
        }
        applyTabBackgrounds();
    }

    private void applyTabBackgrounds() {
        if (tabApps == null || tabGames == null) return;
        boolean appsIsAll = currentTab.equals("a");
        boolean gamesIsAll = currentTab.equals("b");
        setTabBackground(tabApps, appsIsAll ? "all" : "apps");
        setTabBackground(tabGames, gamesIsAll ? "all" : "games");
    }

    private void setTabBackground(Button button, String imageName) {
        android.graphics.drawable.Drawable base = Theme.buttonBackground(elColor());
        android.graphics.drawable.Drawable image = TabImageDrawable.load(this, imageName);
        android.graphics.drawable.Drawable bg = base;
        if (image != null) {
            bg = new android.graphics.drawable.LayerDrawable(
                    new android.graphics.drawable.Drawable[]{base, image});
        }
        button.setBackgroundDrawable(bg);
        button.setPadding(Theme.dpToPx(this, 12), Theme.dpToPx(this, 8),
                Theme.dpToPx(this, 12), Theme.dpToPx(this, 8));
        if (button instanceof OutlineButton) {
            int normal = elColor();
            ((OutlineButton) button).setOutlineColors(normal,
                    Theme.buttonStateColor(normal, Theme.buttonPressed()),
                    Theme.buttonStateColor(normal, Theme.buttonFocused()));
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleDeepLink(intent);
        checkAndOpenDeepLink();
    }

    private void handleDeepLink(Intent intent) {
        if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction())) {
            Uri data = intent.getData();
            if (data != null) {
                String query = data.getQuery();
                if (query != null && query.trim().length() > 0) {
                    deepLinkPackage = query.trim();
                }
            }
        }
    }

    private void checkAndOpenDeepLink() {
        if (deepLinkPackage == null || deepLinkPackage.length() == 0) return;
        fetchSpecificApp(deepLinkPackage);
        deepLinkPackage = null;
    }

    private void showTransientError(int textResId, int iconResId) {
        if (errorOverlay == null || listView == null || scrollView == null) return;
        errorOverlay.removeCallbacks(errorHideRunnable);

        StatusCenter.show(errorOverlay, rootLayout, statusObstructionPx(), textResId, iconResId);
        listView.setVisibility(View.INVISIBLE);
        errorOverlayShown = true;
        errorOverlay.postDelayed(errorHideRunnable, 2000);
    }

    private int statusObstructionPx() {
        if (scrollView == null || headerView == null) return 0;
        return scrollView.getPaddingTop() + headerView.getBottom() - scrollView.getScrollY();
    }

    private void cancelTransientError() {
        if (errorOverlay == null || !errorOverlayShown) return;
        errorOverlay.removeCallbacks(errorHideRunnable);
        errorOverlayShown = false;
        errorOverlay.setVisibility(View.GONE);
    }

    private void showStatus(int textResId, int iconResId) {
        if (statusTextView == null) return;
        cancelTransientError();
        StatusCenter.show(statusTextView, rootLayout, statusObstructionPx(), textResId, iconResId);
        hideListViewPreservingScroll();
    }

    private void setLoadingStrip(final boolean visible) {
        runOnUiThread(new Runnable() {
            public void run() {
                if (ghostTitle != null) {
                    if (visible) ghostTitle.showProgressIndeterminate();
                    else ghostTitle.hideProgress();
                }
            }
        });
    }

    private void hideStatus() {
        if (statusTextView == null) return;
        cancelTransientError();
        statusTextView.setVisibility(View.GONE);
        showListViewPreservingScroll();
    }

    private void hideListViewPreservingScroll() {
        if (listView == null) return;
        final int savedScrollY = scrollView != null ? scrollView.getScrollY() : 0;
        listView.setVisibility(View.GONE);
        restoreScrollY(savedScrollY);
    }

    private void showListViewPreservingScroll() {
        if (listView == null) return;
        final int savedScrollY = scrollView != null ? scrollView.getScrollY() : 0;
        listView.setVisibility(View.VISIBLE);
        restoreScrollY(savedScrollY);
    }

    private void restoreScrollY(final int scrollY) {
        if (scrollView == null) return;
        scrollView.post(new Runnable() {
            public void run() {
                scrollView.scrollTo(0, scrollY);
            }
        });
    }

    private void fetchSpecificApp(final String pkgName) {
        DetailsActivity.openByPackage(this, pkgName);
    }

    private void openDetailsActivity(AppItem item) {
        Intent intent = new Intent(MainActivity.this, DetailsActivity.class);
        intent.putExtra("pkg", item.pkg);
        intent.putExtra("name", item.name);
        intent.putExtra("version", item.version);
        intent.putExtra("min_android", item.minAndroid);
        intent.putExtra("icon", item.icon);
        intent.putExtra("category", item.category);
        intent.putExtra("description", item.description);
        intent.putExtra("download_url", item.downloadUrl);
        intent.putStringArrayListExtra("screenshots", item.screenshots);
        DetailsActivity.open(this, intent);
    }

    private void updateListViewHeight() {
        if (listView == null || adapter == null) return;
        int count = adapter.getCount();
        if (count == 0) {
            ViewGroup.LayoutParams params = listView.getLayoutParams();
            if (params != null && params.height != 0) {
                params.height = 0;
                listView.setLayoutParams(params);
            }
            return;
        }

        int width = listView.getWidth();
        if (width <= 0) {
            width = getResources().getDisplayMetrics().widthPixels;
        }

        int widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY);
        int heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        int totalHeight = 0;

        View itemConvertView = null;
        View footerConvertView = null;

        adapter.measureOnly = true;
        try {
            int itemCount = 0;
            int footerIndex = -1;
            for (int i = 0; i < count; i++) {
                if (adapter.getItemViewType(i) == AppAdapter.VIEW_TYPE_ITEM) itemCount++;
                else footerIndex = i;
            }
            boolean uniform = false;
            int rowH = 0;
            if (itemCount > 2) {
                int lastItem = (footerIndex == count - 1) ? count - 2 : count - 1;
                itemConvertView = adapter.getView(0, itemConvertView, listView);
                itemConvertView.measure(widthSpec, heightSpec);
                int firstH = itemConvertView.getMeasuredHeight();
                itemConvertView = adapter.getView(lastItem, itemConvertView, listView);
                itemConvertView.measure(widthSpec, heightSpec);
                if (firstH == itemConvertView.getMeasuredHeight()) {
                    uniform = true;
                    rowH = firstH;
                }
            }
            for (int i = 0; i < count; i++) {
                int viewType = adapter.getItemViewType(i);
                if (viewType == AppAdapter.VIEW_TYPE_ITEM) {
                    if (uniform) {
                        totalHeight += rowH;
                        continue;
                    }
                    itemConvertView = adapter.getView(i, itemConvertView, listView);
                    itemConvertView.measure(widthSpec, heightSpec);
                    totalHeight += itemConvertView.getMeasuredHeight();
                } else {
                    footerConvertView = adapter.getView(i, footerConvertView, listView);
                    footerConvertView.measure(widthSpec, heightSpec);
                    totalHeight += footerConvertView.getMeasuredHeight();
                }
            }

            ViewGroup.LayoutParams params = listView.getLayoutParams();
            if (params != null) {
                params.height = totalHeight;
                listView.setLayoutParams(params);
            }
        } catch (Exception e) {
        } finally {
            adapter.measureOnly = false;
        }
    }

    public static String fixUrl(Context context, String u) {
        u = applyRussianDomain(context, u);
        return Utils.httpsToHttp(u);
    }

    public static String fixApkUrl(Context context, String u) {
        return applyRussianDomain(context, u);
    }

    public static boolean isRussianDomainActive(Context context) {
        return context.getSharedPreferences("prefs", Context.MODE_PRIVATE).getBoolean("rus_url_fix", false);
    }

    public static boolean isLegacyDownloadActive(Context context) {
        return context.getSharedPreferences("prefs", Context.MODE_PRIVATE).getBoolean("legacy_download", false);
    }

    public static String applyRussianDomain(Context context, String url) {
        if (url == null || !isRussianDomainActive(context)) {
            return url;
        }
        String fixed = url;
        if (fixed.contains("w0.am")) {
            fixed = fixed.replace("w0.am", "narod.ws");
        }
        if (fixed.contains("w10.site")) {
            fixed = fixed.replace("w10.site", "narod.ws");
        }
        if (fixed.contains("oldcities.org")) {
            fixed = fixed.replace("oldcities.org", "narod.ws");
        }
        return fixed;
    }

    public static final java.util.concurrent.ThreadPoolExecutor imageExecutor = ImageQueue.create(imageThreads());

    private static int imageThreads() {
        long max = Runtime.getRuntime().maxMemory();
        if (max <= 24L * 1024 * 1024) return 2;
        if (max <= 48L * 1024 * 1024) return 3;
        return 4;
    }

    private static void runImage(final Runnable task) {
        try {
            ImageQueue.submit(imageExecutor, new Runnable() {
                public void run() {
                    try {
                        task.run();
                    } catch (OutOfMemoryError oom) {
                        onImageOom();
                    } catch (Throwable t) {
                    }
                }
            });
        } catch (Throwable t) {
        }
    }

    private static void onImageOom() {
        BitmapPool.clear();
        fullCache.clear();
        iconCache.trimTo(iconCacheLimit() / 3);
    }

    private static Bitmap downloadBitmapWithRetry(String url, int maxDimensionPx) {
        return downloadBitmapWithRetry(url, maxDimensionPx, false);
    }

    private static Bitmap downloadBitmapWithRetry(String url, int maxDimensionPx, boolean opaque) {
        return downloadBitmapWithRetry(url, maxDimensionPx, opaque, false);
    }

    private static Bitmap downloadBitmapWithRetry(String url, int maxDimensionPx, boolean opaque, boolean pooled) {
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                Bitmap bmp = Utils.downloadAndDecodeBitmap(url, maxDimensionPx, opaque, pooled);
                if (bmp != null) return bmp;
            } catch (OutOfMemoryError oom) {
                onImageOom();
            } catch (Exception e) {
            }
            if (attempt == 1) {
                try {
                    Thread.sleep(1200);
                } catch (InterruptedException ignored) {}
            }
        }
        return null;
    }

    public static void loadIcon(String rawUrl, final ImageView img) {
        if (rawUrl == null || rawUrl.length() == 0) {
            BitmapPool.detach(img);
            img.setImageResource(R.drawable.ic_pic);
            return;
        }

        final String url = fixUrl(img.getContext(), rawUrl);

        img.setTag(url);

        Bitmap cachedBmp = iconCache.get(url);
        if (cachedBmp != null) {
            img.setImageBitmap(cachedBmp);
            BitmapPool.attach(img, cachedBmp);
            return;
        }

        BitmapPool.detach(img);
        img.setImageResource(R.drawable.ic_pic);

        if (recentlyFailed(url)) return;

        synchronized (inFlight) {
            ArrayList<ImageView> waiting = inFlight.get(url);
            if (waiting != null) {
                if (!waiting.contains(img)) waiting.add(img);
                return;
            }
            waiting = new ArrayList<ImageView>(2);
            waiting.add(img);
            inFlight.put(url, waiting);
        }

        final int maxDimensionPx = iconTargetPx(img);

        runImage(new Runnable() {
            public void run() {
                Bitmap bmp = null;
                boolean wanted;
                ScrollGate.awaitIdle();
                synchronized (inFlight) {
                    ArrayList<ImageView> waiting = inFlight.get(url);
                    wanted = waiting != null && anyWaiterWants(url, waiting);
                    if (!wanted) inFlight.remove(url);
                }
                if (!wanted) return;

                try {
                    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                    bmp = iconCache.get(url);
                    if (bmp == null) bmp = downloadBitmapWithRetry(url, maxDimensionPx, false, true);
                    if (bmp != null) iconCache.put(url, bmp);
                    else markFailed(url);
                } finally {
                    ArrayList<ImageView> waiters;
                    synchronized (inFlight) {
                        waiters = inFlight.remove(url);
                    }
                    if (bmp != null && waiters != null) {
                        final Bitmap result = bmp;
                        for (int i = 0; i < waiters.size(); i++) {
                            final ImageView target = waiters.get(i);
                            target.post(new Runnable() {
                                public void run() {
                                    if (url.equals(target.getTag())) {
                                        target.setImageBitmap(result);
                                        BitmapPool.attach(target, result);
                                    }
                                }
                            });
                        }
                    }
                }
            }
        });
    }

    private static int iconTargetPx(ImageView img) {
        ViewGroup.LayoutParams lp = img.getLayoutParams();
        if (lp != null && lp.width > 0 && lp.height > 0) {
            return Math.max(lp.width, lp.height);
        }
        DisplayMetrics dm = img.getContext().getResources().getDisplayMetrics();
        return Math.max(dm.widthPixels, dm.heightPixels);
    }

    private static int fullCacheLimit() {
        long max = Runtime.getRuntime().maxMemory();
        long limit = Math.min(12L * 1024 * 1024, max / 4);
        return (int) Math.max(3L * 1024 * 1024, limit);
    }

    public static void clearFullCache() {
        fullCache.clear();
    }

    public static void trimMemory(boolean severe) {
        if (severe) {
            pageCache.clear();
            BitmapPool.clear();
        }
        fullCache.clear();
        iconCache.trimTo(severe ? 0 : iconCacheLimit() / 3);
    }

    public static void trimMemoryLevel(int level) {
        if (level >= 60) trimMemory(true);
        else if (level >= 40) trimMemory(false);
        else if (level >= 20) fullCache.clear();
        else if (level >= 15) trimMemory(false);
        else if (level >= 10) fullCache.clear();
    }

    private static final HashMap<String, ArrayList<ImageView>> inFlight = new HashMap<String, ArrayList<ImageView>>();
    private static final HashMap<String, Long> failedAt = new HashMap<String, Long>();
    private static final long FAIL_BACKOFF_MS = 20000L;

    private static boolean recentlyFailed(String url) {
        synchronized (failedAt) {
            Long t = failedAt.get(url);
            if (t == null) return false;
            if (android.os.SystemClock.uptimeMillis() - t.longValue() < FAIL_BACKOFF_MS) return true;
            failedAt.remove(url);
            return false;
        }
    }

    private static void markFailed(String url) {
        synchronized (failedAt) {
            if (failedAt.size() > 256) failedAt.clear();
            failedAt.put(url, Long.valueOf(android.os.SystemClock.uptimeMillis()));
        }
    }

    private static boolean anyWaiterWants(String url, ArrayList<ImageView> waiters) {
        for (int i = 0; i < waiters.size(); i++) {
            if (url.equals(waiters.get(i).getTag())) return true;
        }
        return false;
    }

    public static void loadSized(final String rawUrl, final ImageView img, final int maxDimPx,
                                 final java.util.concurrent.CountDownLatch latch) {
        if (rawUrl == null || rawUrl.length() == 0) {
            if (latch != null) latch.countDown();
            return;
        }
        final String url = fixUrl(img.getContext(), rawUrl);
        img.setTag(url);
        Bitmap cached = iconCache.get(url);
        if (cached != null) {
            img.setImageBitmap(cached);
            if (latch != null) latch.countDown();
            return;
        }
        runImage(new Runnable() {
            public void run() {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                final Bitmap bmp = downloadBitmapWithRetry(url, maxDimPx, true);
                if (bmp != null) iconCache.put(url, bmp);
                img.post(new Runnable() {
                    public void run() {
                        if (url.equals(img.getTag())) {
                            if (bmp != null) img.setImageBitmap(bmp);
                            else img.setImageResource(R.drawable.ic_pic);
                        }
                    }
                });
                if (latch != null) latch.countDown();
            }
        });
    }

    public static Bitmap cachedFull(Context context, String rawUrl) {
        if (rawUrl == null || rawUrl.length() == 0) return null;
        return fullCache.get(fixUrl(context, rawUrl));
    }

    public static Bitmap cachedSmall(Context context, String rawUrl) {
        if (rawUrl == null || rawUrl.length() == 0) return null;
        return iconCache.get(fixUrl(context, rawUrl));
    }

    public static void prefetchFull(final Context context, final String rawUrl) {
        if (rawUrl == null || rawUrl.length() == 0) return;
        if (cachedFull(context, rawUrl) != null) return;
        runImage(new Runnable() {
            public void run() {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                loadFullSync(context, rawUrl);
            }
        });
    }

    public static Bitmap loadFullSync(Context context, String rawUrl) {
        if (rawUrl == null || rawUrl.length() == 0) return null;
        String url = fixUrl(context, rawUrl);
        Bitmap b = fullCache.get(url);
        if (b != null) return b;
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        b = downloadBitmapWithRetry(url, Math.max(dm.widthPixels, dm.heightPixels), true);
        if (b != null) fullCache.put(url, b);
        return b;
    }

    public static void showFullOrSmall(final ImageView img, final String rawUrl, boolean allowFull) {
        if (rawUrl == null || rawUrl.length() == 0) return;
        final Context ctx = img.getContext();
        final String url = fixUrl(ctx, rawUrl);
        img.setTag(url);
        Bitmap full = fullCache.get(url);
        Bitmap small = iconCache.get(url);
        if (allowFull && full != null) {
            img.setImageBitmap(full);
            return;
        }
        if (small != null) {
            img.setImageBitmap(small);
        } else if (full != null) {
            img.setImageBitmap(full);
            return;
        } else {
            img.setImageDrawable(null);
        }
        if (!allowFull) return;
        runImage(new Runnable() {
            public void run() {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                final Bitmap bmp = loadFullSync(ctx, rawUrl);
                img.post(new Runnable() {
                    public void run() {
                        if (!url.equals(img.getTag())) return;
                        if (bmp != null) applyFull(img, url, bmp, 0);
                        else if (img.getDrawable() == null) img.setImageResource(R.drawable.ic_pic);
                    }
                });
            }
        });
    }

    public static void swapToFull(final ImageView img, final String rawUrl, final int fadeMs) {
        if (rawUrl == null || rawUrl.length() == 0) return;
        final Context ctx = img.getContext();
        final String url = fixUrl(ctx, rawUrl);
        img.setTag(url);
        Bitmap full = fullCache.get(url);
        if (full != null) {
            applyFull(img, url, full, fadeMs);
            return;
        }
        runImage(new Runnable() {
            public void run() {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                final Bitmap bmp = loadFullSync(ctx, rawUrl);
                if (bmp == null) return;
                img.post(new Runnable() {
                    public void run() {
                        if (url.equals(img.getTag())) applyFull(img, url, bmp, fadeMs);
                    }
                });
            }
        });
    }

    private static void applyFull(final ImageView img, final String url, final Bitmap full, int fadeMs) {
        final android.graphics.drawable.Drawable cur = img.getDrawable();
        if (fadeMs <= 0 || cur == null || !Utils.isAnimEnabled(img.getContext())) {
            img.setImageBitmap(full);
            return;
        }
        final android.graphics.drawable.TransitionDrawable td = new android.graphics.drawable.TransitionDrawable(
                new android.graphics.drawable.Drawable[]{cur, new android.graphics.drawable.BitmapDrawable(full)});
        img.setImageDrawable(td);
        td.startTransition(fadeMs);
        img.postDelayed(new Runnable() {
            public void run() {
                if (url.equals(img.getTag()) && img.getDrawable() == td) img.setImageBitmap(full);
            }
        }, fadeMs + 32);
    }

    public static void loadBannerImage(final String rawUrl, final ImageView img) {
        loadBannerImage(rawUrl, img, false);
    }

    public static void loadBannerImage(final String rawUrl, final ImageView img, final boolean showPlaceholderOnFailure) {
        if (rawUrl == null || rawUrl.length() == 0) return;

        final String url = fixUrl(img.getContext(), rawUrl);

        img.setTag(url);

        Bitmap cachedBanner = iconCache.get(url);
        if (cachedBanner != null) {
            img.setImageBitmap(cachedBanner);
            return;
        }

        final DisplayMetrics dm = img.getContext().getResources().getDisplayMetrics();
        final int maxDimensionPx = Math.max(dm.widthPixels, dm.heightPixels);

        runImage(new Runnable() {
            public void run() {
                if (!url.equals(img.getTag())) return;
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);

                final Bitmap bmp = downloadBitmapWithRetry(url, maxDimensionPx, true);
                if (bmp != null) {
                    iconCache.put(url, bmp);
                    img.post(new Runnable() {
                        public void run() {
                            if (url.equals(img.getTag())) img.setImageBitmap(bmp);
                        }
                    });
                } else if (showPlaceholderOnFailure) {
                    img.post(new Runnable() {
                        public void run() {
                            if (url.equals(img.getTag())) img.setImageResource(R.drawable.ic_pic);
                        }
                    });
                }
            }
        });
    }

    private void loadBanners() {
        final int mySeq = ++bannerLoadSeq;
        Utils.runBackground(new Runnable() {
            public void run() {
                try {
                    String bannerListUrl = applyRussianDomain(MainActivity.this, "http://odd-m.w0.am/banner.json");
                    String jsonStr = Utils.downloadString(bannerListUrl);
                    JSONObject jsonObj = new JSONObject(jsonStr);
                    final org.json.JSONArray array = jsonObj.optJSONArray("banners");
                    if (array == null) return;
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if (isDestroyed || mySeq != bannerLoadSeq) return;

                            bannerHandler.removeCallbacks(bannerRunnable);
                            finishBannerFade();
                            bannerSeq++;
                            bannerSkip = 0;
                            bannerViewFront.clearAnimation();
                            bannerViewBack.clearAnimation();
                            Utils.setLayerType(bannerViewFront, false);
                            Utils.setLayerType(bannerViewBack, false);

                            bannersList.clear();
                            for (int i = 0; i < array.length(); i++) {
                                JSONObject b = array.optJSONObject(i);
                                if (b != null) bannersList.add(b);
                            }

                            if (bannersList.size() == 0) {
                                bannerPresent = false;
                                syncBannerRow();
                                return;
                            }

                            currentBannerIdx = 0;
                            isFrontVisible = true;
                            bannerViewFront.setVisibility(View.VISIBLE);
                            bannerViewBack.setVisibility(View.INVISIBLE);

                            JSONObject first = bannersList.get(0);
                            String imgUrl = applyRussianDomain(MainActivity.this, "http://odd-m.w0.am/" + first.optString("image"));
                            loadBannerImage(imgUrl, bannerViewFront);
                            bannerPresent = true;
                            syncBannerRow();

                            if (bannersList.size() > 1 && !bannerPaused) {
                                bannerHandler.postDelayed(bannerRunnable, bannerDelayMs(first));
                            }
                        }
                    });
                } catch (Exception e) {
                }
            }
        });
    }

    private void switchBanner() {
        if (isDestroyed || bannerPaused || bannersList.size() <= 1) return;

        final int n = bannersList.size();
        final int nextIdx = (currentBannerIdx + 1 + bannerSkip) % n;
        if (nextIdx == currentBannerIdx) {
            bannerSkip = 0;
            resumeBannerRotation();
            return;
        }
        final JSONObject nextBanner = bannersList.get(nextIdx);
        final String url = fixUrl(this, "http://odd-m.w0.am/" + nextBanner.optString("image"));
        final int seq = ++bannerSeq;

        Bitmap cached = iconCache.get(url);
        if (cached != null) {
            applyBannerSwitch(nextIdx, cached, url);
            return;
        }

        final DisplayMetrics dm = getResources().getDisplayMetrics();
        final int maxPx = Math.max(dm.widthPixels, dm.heightPixels);
        runImage(new Runnable() {
            public void run() {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                final Bitmap bmp = downloadBitmapWithRetry(url, maxPx, true);
                if (bmp != null) iconCache.put(url, bmp);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (isDestroyed || seq != bannerSeq) return;
                        if (bmp != null) {
                            applyBannerSwitch(nextIdx, bmp, url);
                        } else {
                            bannerSkip++;
                            if (bannerSkip >= bannersList.size()) bannerSkip = 0;
                            bannerHandler.removeCallbacks(bannerRunnable);
                            if (!bannerPaused) bannerHandler.postDelayed(bannerRunnable, 3000);
                        }
                    }
                });
            }
        });
    }

    private void applyBannerSwitch(int nextIdx, Bitmap bmp, String url) {
        if (isDestroyed || nextIdx >= bannersList.size()) return;

        finishBannerFade();

        final ImageView activeView = isFrontVisible ? bannerViewFront : bannerViewBack;
        final ImageView incomingView = isFrontVisible ? bannerViewBack : bannerViewFront;

        incomingView.clearAnimation();
        incomingView.setTag(url);
        incomingView.setImageBitmap(bmp);
        incomingView.setVisibility(View.VISIBLE);

        final int fadeDur = Utils.isAnimEnabled(this) ? 400 : 0;
        if (fadeDur > 0) {
            Utils.setLayerType(activeView, true);
            Utils.setLayerType(incomingView, true);

            AlphaAnimation animOut = new AlphaAnimation(1.0f, 0.0f);
            animOut.setDuration(fadeDur);
            animOut.setFillAfter(true);
            AlphaAnimation animIn = new AlphaAnimation(0.0f, 1.0f);
            animIn.setDuration(fadeDur);

            bannerFinishRunnable = new Runnable() {
                public void run() {
                    bannerFinishRunnable = null;
                    activeView.clearAnimation();
                    activeView.setVisibility(View.INVISIBLE);
                    incomingView.clearAnimation();
                    Utils.setLayerType(activeView, false);
                    Utils.setLayerType(incomingView, false);
                }
            };
            incomingView.startAnimation(animIn);
            activeView.startAnimation(animOut);
            bannerHandler.postDelayed(bannerFinishRunnable, fadeDur + 40);
        } else {
            activeView.clearAnimation();
            activeView.setVisibility(View.INVISIBLE);
        }

        currentBannerIdx = nextIdx;
        isFrontVisible = !isFrontVisible;
        bannerSkip = 0;

        bannerHandler.removeCallbacks(bannerRunnable);
        if (!bannerPaused) bannerHandler.postDelayed(bannerRunnable, bannerDelayMs(bannersList.get(nextIdx)));
    }

    private void loadData(final boolean scrollToTop) {
        loadData(scrollToTop, false);
    }

    private void loadData(final boolean scrollToTop, final boolean useCache) {
        final int myRequest = ++requestSeq;
        final int pageSnapshot = currentPage;
        final String tabSnapshot = currentTab;
        final String querySnapshot = currentSearchQuery;

        if (useCache) {
            CachedPage hit = freshCache(pageSnapshot, tabSnapshot, querySnapshot);
            if (hit != null) {
                applyLoadedData(myRequest, pageSnapshot, tabSnapshot, querySnapshot,
                        new ArrayList<AppItem>(hit.items), hit.more, hit.prev, scrollToTop);
                return;
            }
        }

        isLoading = true;
        setLoadingStrip(true);

        final boolean sameAsShown = !appList.isEmpty()
                && pageSnapshot == lastLoadedPage
                && tabSnapshot.equals(lastLoadedTab)
                && querySnapshot.equals(lastLoadedQuery);

        if (!sameAsShown) {
            runOnUiThread(new Runnable() {
                public void run() {
                    if (myRequest != requestSeq) return;

                    showStatus(R.string.status_loading, 0);
                }
            });
        }

        Utils.runBackground(new Runnable() {
            public void run() {
                try {
                    String urlStr = buildListUrl(pageSnapshot, tabSnapshot, querySnapshot);
                    String jsonStr = Utils.downloadString(urlStr);
                    JSONObject response = new JSONObject(jsonStr);

                    final boolean moreFlag = response.optBoolean("hasMore", false);
                    final boolean prevFlag = response.optBoolean("hasPrev", false);
                    final List<AppItem> resultList = parseAppItems(response);

                    final CachedPage cp = new CachedPage();
                    cp.items = new ArrayList<AppItem>(resultList);
                    cp.more = moreFlag;
                    cp.prev = prevFlag;
                    cp.time = android.os.SystemClock.uptimeMillis();
                    runOnUiThread(new Runnable() {
                        public void run() {
                            pageCache.put(pageCacheKey(pageSnapshot, tabSnapshot, querySnapshot), cp);
                            applyLoadedData(myRequest, pageSnapshot, tabSnapshot, querySnapshot, resultList, moreFlag, prevFlag, scrollToTop);
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            applyLoadError(myRequest);
                        }
                    });
                }
            }
        });
    }

    private String buildListUrl(int page, String tab, String query) throws Exception {
        String queryEnc = "";
        if (query != null && query.length() > 0) {
            queryEnc = java.net.URLEncoder.encode(query, "UTF-8");
        }

        String urlStr = "http://lime.alwaysdata.net/?page=" + page
                      + "&tab=" + tab
                      + "&tablet=" + (isTablet ? "1" : "0")
                      + "&sdk=" + android.os.Build.VERSION.SDK_INT;

        if (queryEnc.length() > 0) {
            urlStr += "&q=" + queryEnc;
        }
        return urlStr;
    }

    private List<AppItem> parseAppItems(JSONObject response) throws Exception {
        List<AppItem> resultList = new ArrayList<AppItem>();
        org.json.JSONArray items = response.optJSONArray("items");

        if (items != null) {
            for (int i = 0; i < items.length(); i++) {
                JSONObject obj = items.getJSONObject(i);
                AppItem item = new AppItem();
                item.pkg = obj.optString("pkg", "");
                item.category = obj.optString("category", "");
                item.name = obj.optString("name", getString(R.string.unknown));
                item.version = obj.optString("version", "");
                item.minAndroid = obj.optString("min_android", "");
                item.icon = obj.optString("icon", "");
                item.description = obj.optString("description", "");
                item.downloadUrl = obj.optString("download_url", "");

                item.screenshots = new ArrayList<String>();
                org.json.JSONArray screens = obj.optJSONArray("screenshots");
                if (screens != null) {
                    for (int j = 0; j < screens.length(); j++) {
                        item.screenshots.add(screens.optString(j));
                    }
                }
                resultList.add(item);
            }
        }
        return resultList;
    }

    private void applyLoadedData(int myRequest, int pageSnapshot, String tabSnapshot, String querySnapshot, List<AppItem> resultList, boolean moreFlag, boolean prevFlag, final boolean scrollToTop) {
        if (myRequest != requestSeq) return;
        isLoading = false;
        setLoadingStrip(false);
        lastLoadedPage = pageSnapshot;
        lastLoadedTab = tabSnapshot;
        lastLoadedQuery = querySnapshot;
        hasMorePages = moreFlag;
        hasPrevPages = prevFlag;
        runDeferredAccountRefresh();

        final boolean listHadFocus = listView.hasFocus();
        listView.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);

        appList.clear();
        appList.addAll(resultList);
        adapter.notifyDataSetChanged();

        updateListViewHeight();

        if (appList.isEmpty()) {
            showStatus(R.string.status_nothing_found, 0);
        } else {
            hideStatus();
        }

        if (scrollView != null) {
            scrollView.post(new Runnable() {
                public void run() {
                    scrollView.post(new Runnable() {
                        public void run() {
                            listView.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
                            if (listHadFocus) {
                                listView.requestFocus();
                            }

                            if (scrollToTop) {
                                scrollView.scrollTo(0, 0);
                            } else if (!scrollToTop) {
                                scrollView.fullScroll(ScrollView.FOCUS_DOWN);
                            }
                        }
                    });
                }
            });
        } else {
            listView.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        }
    }

    private void applyLoadError(int myRequest) {
        if (myRequest != requestSeq) return;
        isLoading = false;
        setLoadingStrip(false);
        runDeferredAccountRefresh();

        currentPage = lastLoadedPage;

        if (appList.size() == 0) {
            showStatus(R.string.status_couldnt_load, R.drawable.ic_network_error);
        } else {

            hideStatus();
            updateListViewHeight();
            showTransientError(R.string.status_couldnt_load, R.drawable.ic_network_error);
        }
    }

    private void fetchRatings() {
        if (isDestroyed) return;
        if (System.currentTimeMillis() - lastRatingsOkMs < RATINGS_THROTTLE_MS) {
            return;
        }
        if (pendingRatingsFetch != null) {
            pendingRatingsFetch.cancel();
            pendingRatingsFetch = null;
        }
        pendingRatingsFetch = AccountManager.fetchRatings(this, rootLayout, new AccountManager.RatingsCallback() {
            public void onResult(Map<String, Double> ratings) {
                pendingRatingsFetch = null;
                if (isDestroyed) return;
                if (ratings == null) return;
                lastRatingsOkMs = System.currentTimeMillis();
                ratingsByPkg.clear();
                ratingsByPkg.putAll(ratings);
                if (adapter != null) adapter.notifyDataSetChanged();
            }
        });
    }

    private class AppAdapter extends BaseAdapter {
        private static final int VIEW_TYPE_ITEM = 0;
        private static final int VIEW_TYPE_FOOTER = 1;

        private Context ctx;
        private List<AppItem> list;
        private LayoutInflater inflater;

        boolean measureOnly = false;

        class ViewHolder {
            TextView txtName;
            TextView txtVer;
            TextView txtRating;
            ImageView imgIcon;
            View clickTarget;
            View divider;
            int themeApplied = -1;
            boolean emptySlot = false;
        }

        class FooterHolder {
            View footerRoot;
            int themeApplied = -1;
            ImageView imgPrev;
            TextView txtPage;
            ImageView imgNext;
        }

        public AppAdapter(Context context, List<AppItem> objects) {
            this.ctx = context;
            this.list = objects;
            this.inflater = (LayoutInflater) context.getSystemService(Context.LAYOUT_INFLATER_SERVICE);
        }

        @Override
        public int getViewTypeCount() {
            return 2;
        }

        @Override
        public int getItemViewType(int position) {
            int normalCount = isTablet ? (list.size() + 1) / 2 : list.size();
            if (position == normalCount) return VIEW_TYPE_FOOTER;
            return VIEW_TYPE_ITEM;
        }

        public int getCount() {
            int normalCount = isTablet ? (list.size() + 1) / 2 : list.size();
            boolean isSinglePage = !hasMorePages && !hasPrevPages;
            if (isSinglePage) {
                return normalCount;
            }
            return normalCount + 1;
        }

        public Object getItem(int position) { return null; }
        public long getItemId(int position) { return position; }

        public View getView(int position, View convertView, ViewGroup parent) {
            int normalCount = isTablet ? (list.size() + 1) / 2 : list.size();

            if (position == normalCount) {
                if (!hasMorePages && !hasPrevPages) {
                    View empty = new View(ctx);
                    empty.setLayoutParams(new AbsListView.LayoutParams(ViewGroup.LayoutParams.FILL_PARENT, 0));
                    empty.setVisibility(View.GONE);
                    return empty;
                }

                FooterHolder holder;
                if (convertView != null && convertView.getTag() instanceof FooterHolder) {
                    holder = (FooterHolder) convertView.getTag();
                } else {
                    int layoutRes = isTablet ? R.layout.list_footer_tablet : R.layout.list_footer;
                    View footerRoot = inflater.inflate(layoutRes, parent, false);

                    holder = new FooterHolder();
                    holder.footerRoot = footerRoot;
                    holder.imgPrev = (ImageView) footerRoot.findViewById(R.id.footer_prev);
                    holder.txtPage = (TextView) footerRoot.findViewById(R.id.footer_page_text);
                    holder.imgNext = (ImageView) footerRoot.findViewById(R.id.footer_next);
                    TouchExpander.expand(holder.imgPrev);
                    TouchExpander.expand(holder.imgNext);

                    holder.imgPrev.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            if (hasPrevPages && !isLoading) {
                                currentPage--;
                                loadData(false);
                            }
                        }
                    });
                    holder.imgNext.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            if (hasMorePages && !isLoading) {
                                currentPage++;
                                loadData(false);
                            }
                        }
                    });

                    footerRoot.setTag(holder);
                }

                if (holder.themeApplied != Theme.CURRENT) {
                    Theme.applyFooter(holder.footerRoot);
                    holder.footerRoot.setBackgroundColor(bgColor());
                    View footerSlit = holder.footerRoot.findViewById(R.id.footer_slit);
                    if (footerSlit != null) footerSlit.setBackgroundColor(bgColor());
                    holder.themeApplied = Theme.CURRENT;
                }

                holder.imgPrev.setVisibility(hasPrevPages ? View.VISIBLE : View.INVISIBLE);
                if (pageTextFor != currentPage || pageText == null) {
                    pageText = getString(R.string.page_format, currentPage);
                    pageTextFor = currentPage;
                }
                holder.txtPage.setText(pageText);
                holder.imgNext.setVisibility(hasMorePages ? View.VISIBLE : View.INVISIBLE);

                return holder.footerRoot;
            }

            if (isTablet) {
                LinearLayout row;
                View left;
                View right;
                View leftDivider;
                View rightDivider;
                if (convertView == null || !(convertView instanceof LinearLayout) || !(convertView.getTag() instanceof Object[])) {
                    row = (LinearLayout) inflater.inflate(R.layout.list_item_row, parent, false);

                    left = row.findViewById(R.id.item_row_left);
                    right = row.findViewById(R.id.item_row_right);
                    leftDivider = row.findViewById(R.id.item_row_divider_left);
                    rightDivider = row.findViewById(R.id.item_row_divider_right);

                    ViewHolder lh = new ViewHolder();
                    lh.txtName = (TextView) left.findViewById(R.id.item_name);
                    lh.txtVer = (TextView) left.findViewById(R.id.item_version);
                    lh.txtRating = (TextView) left.findViewById(R.id.item_rating);
                    lh.imgIcon = (ImageView) left.findViewById(R.id.item_icon);
                    lh.divider = leftDivider;
                    left.setTag(lh);

                    ViewHolder rh = new ViewHolder();
                    rh.txtName = (TextView) right.findViewById(R.id.item_name);
                    rh.txtVer = (TextView) right.findViewById(R.id.item_version);
                    rh.txtRating = (TextView) right.findViewById(R.id.item_rating);
                    rh.imgIcon = (ImageView) right.findViewById(R.id.item_icon);
                    rh.divider = rightDivider;
                    right.setTag(rh);

                    Object[] rowTag = new Object[] { left, right, leftDivider, rightDivider };
                    row.setTag(rowTag);
                } else {
                    row = (LinearLayout) convertView;
                    Object[] rowTag = (Object[]) row.getTag();
                    left = (View) rowTag[0];
                    right = (View) rowTag[1];
                    leftDivider = (View) rowTag[2];
                    rightDivider = (View) rowTag[3];
                }

                ViewHolder lh = (ViewHolder) left.getTag();
                ViewHolder rh = (ViewHolder) right.getTag();

                if (lh.themeApplied != Theme.CURRENT) {
                    View slit = row.findViewById(R.id.item_row_slit);
                    if (slit != null) slit.setBackgroundColor(bgColor());
                    View slitGap = row.findViewById(R.id.item_row_slit_gap);
                    if (slitGap != null) slitGap.setBackgroundColor(bgColor());
                    Theme.applyListItem(left);
                    Theme.applyDivider(lh.divider);
                    lh.themeApplied = Theme.CURRENT;
                }
                if (rh.themeApplied != Theme.CURRENT) {
                    Theme.applyListItem(right);
                    Theme.applyDivider(rh.divider);
                    rh.themeApplied = Theme.CURRENT;
                }

                final int leftIdx = position * 2;
                final int rightIdx = leftIdx + 1;

                final AppItem leftItem = list.get(leftIdx);
                lh.txtName.setText(leftItem.name);
                lh.txtVer.setText(leftItem.versionLine(ctx));
                bindRating(lh.txtRating, leftItem.pkg);
                if (!measureOnly) {
                    MainActivity.loadIcon(leftItem.icon, lh.imgIcon);
                    left.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) { openDetailsActivity(leftItem); }
                    });
                }

                if (rightIdx < list.size()) {
                    if (rh.emptySlot) {
                        rh.emptySlot = false;
                        Theme.applyListItem(right);
                        Theme.applyDivider(rh.divider);
                        right.setClickable(true);
                        right.setFocusable(true);
                        rh.txtName.setVisibility(View.VISIBLE);
                        rh.txtVer.setVisibility(View.VISIBLE);
                        rh.imgIcon.setVisibility(View.VISIBLE);
                    }
                    right.setVisibility(View.VISIBLE);
                    rightDivider.setVisibility(View.VISIBLE);
                    final AppItem rightItem = list.get(rightIdx);
                    rh.txtName.setText(rightItem.name);
                    rh.txtVer.setText(rightItem.versionLine(ctx));
                    bindRating(rh.txtRating, rightItem.pkg);
                    if (!measureOnly) {
                        MainActivity.loadIcon(rightItem.icon, rh.imgIcon);
                        right.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) { openDetailsActivity(rightItem); }
                        });
                    }
                } else {
                    rh.emptySlot = true;
                    right.setVisibility(View.VISIBLE);
                    right.setBackgroundColor(bgColor());
                    right.setOnClickListener(null);
                    right.setClickable(false);
                    right.setFocusable(false);
                    rh.txtName.setVisibility(View.INVISIBLE);
                    rh.txtVer.setVisibility(View.INVISIBLE);
                    rh.txtRating.setVisibility(View.GONE);
                    rh.imgIcon.setVisibility(View.INVISIBLE);
                    rightDivider.setVisibility(View.VISIBLE);
                    rightDivider.setBackgroundColor(bgColor());
                }

                return row;
            } else {

                LinearLayout container;
                ViewHolder holder;
                if (convertView == null || !(convertView instanceof LinearLayout) || convertView.getTag() == null) {
                    container = (LinearLayout) inflater.inflate(R.layout.list_item_single, parent, false);

                    View itemView = container.findViewById(R.id.item_single_content);

                    holder = new ViewHolder();
                    holder.txtName = (TextView) itemView.findViewById(R.id.item_name);
                    holder.txtVer = (TextView) itemView.findViewById(R.id.item_version);
                    holder.txtRating = (TextView) itemView.findViewById(R.id.item_rating);
                    holder.imgIcon = (ImageView) itemView.findViewById(R.id.item_icon);
                    holder.clickTarget = itemView;
                    holder.divider = container.findViewById(R.id.item_single_divider);
                    container.setTag(holder);
                    convertView = container;
                } else {
                    container = (LinearLayout) convertView;
                    holder = (ViewHolder) container.getTag();
                }

                final AppItem item = list.get(position);
                if (holder.themeApplied != Theme.CURRENT) {
                    Theme.applyListItem(holder.clickTarget);
                    Theme.applyDivider(holder.divider);
                    holder.themeApplied = Theme.CURRENT;
                }
                holder.txtName.setText(item.name);
                holder.txtVer.setText(item.versionLine(ctx));
                bindRating(holder.txtRating, item.pkg);
                if (!measureOnly) {
                    MainActivity.loadIcon(item.icon, holder.imgIcon);
                    holder.clickTarget.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            openDetailsActivity(item);
                        }
                    });
                }

                return convertView;
            }
        }

        private static final float RATING_STAR_RELATIVE_SIZE = 16f / 14f;
        private static final int RATING_STAR_COLOR = Theme.PROGRESS_COLOR;

        private void bindRating(TextView txtRating, String pkg) {
            if (txtRating == null) return;
            Double rating = ratingsByPkg.get(pkg);
            if (rating == null || rating <= 0) {
                txtRating.setVisibility(View.GONE);
                return;
            }

            String ratingNumber = Utils.formatOneDecimal(rating.doubleValue());
            String display = ratingNumber + " *";
            SpannableString spannable = new SpannableString(display);
            int starStart = ratingNumber.length() + 1;
            spannable.setSpan(new FilledStarSpan(RATING_STAR_RELATIVE_SIZE, RATING_STAR_COLOR),
                    starStart, display.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            txtRating.setText(spannable);
            txtRating.setContentDescription(getString(R.string.rating_format, ratingNumber));
            txtRating.setVisibility(View.VISIBLE);
        }
    }

    private static final int MENU_ID_REFRESH = 102;
    private static final int MENU_ID_MANAGE_APPS = 101;
    private static final int MENU_ID_PREFERENCES = 106;
    private static final int MENU_ID_LOGIN = 110;
    private static final int MENU_ID_REGISTER = 111;
    private static final int MENU_ID_LOGOUT = 112;
    private static final int MENU_ID_DELETE_ACCOUNT = 113;

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, MENU_ID_REFRESH, 0, R.string.menu_refresh);
        menu.add(0, MENU_ID_MANAGE_APPS, 1, R.string.menu_manage_apps);
        menu.add(0, MENU_ID_PREFERENCES, 2, R.string.menu_preferences);
        menu.add(0, MENU_ID_LOGIN, 3, R.string.menu_login);
        menu.add(0, MENU_ID_REGISTER, 4, R.string.menu_register);
        menu.add(0, MENU_ID_LOGOUT, 5, R.string.menu_logout);
        menu.add(0, MENU_ID_DELETE_ACCOUNT, 6, R.string.menu_delete_account);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        boolean loggedIn = AccountManager.isLoggedIn(this);

        boolean reachable = AccountManager.isAccountSystemReachable(this);

        MenuItem loginItem = menu.findItem(MENU_ID_LOGIN);
        MenuItem registerItem = menu.findItem(MENU_ID_REGISTER);
        MenuItem logoutItem = menu.findItem(MENU_ID_LOGOUT);
        MenuItem deleteAccountItem = menu.findItem(MENU_ID_DELETE_ACCOUNT);

        if (loginItem != null) loginItem.setVisible(reachable && !loggedIn);
        if (registerItem != null) registerItem.setVisible(reachable && !loggedIn);
        if (logoutItem != null) logoutItem.setVisible(reachable && loggedIn);
        if (deleteAccountItem != null) deleteAccountItem.setVisible(reachable && loggedIn);

        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == MENU_ID_REFRESH) {
            reloadAll();
            return true;
        } else if (item.getItemId() == MENU_ID_MANAGE_APPS) {
            startActivity(new Intent(this, ManageAppsActivity.class));
            return true;
        } else if (item.getItemId() == MENU_ID_PREFERENCES) {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        } else if (item.getItemId() == MENU_ID_LOGIN) {
            openWebScreen(UrlBuilder.loginUrl(this), true);
            return true;
        } else if (item.getItemId() == MENU_ID_REGISTER) {
            openWebScreen(UrlBuilder.registerUrl(this), true);
            return true;
        } else if (item.getItemId() == MENU_ID_LOGOUT) {
            performLogout();
            return true;
        } else if (item.getItemId() == MENU_ID_DELETE_ACCOUNT) {
            confirmDeleteAccount();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void confirmDeleteAccount() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.delete_account_confirm_title);
        builder.setMessage(R.string.delete_account_confirm_message);
        builder.setPositiveButton(R.string.btn_delete, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface dialog, int which) {
                performDeleteAccount();
            }
        });
        builder.setNegativeButton(R.string.btn_cancel, null);
        builder.show();
    }

    private void performDeleteAccount() {
        cancelPendingAccountWork();
        if (pendingDeleteAccount != null) {
            pendingDeleteAccount.cancel();
            pendingDeleteAccount = null;
        }
        pendingDeleteAccount = AccountManager.deleteAccount(this, rootLayout, new AccountManager.DeleteCallback() {
            public void onResult(boolean success) {
                pendingDeleteAccount = null;
                if (isDestroyed || isFinishing()) return;
                if (success) {
                    cancelPendingAccountWork();
                    Toast.makeText(MainActivity.this, R.string.toast_account_deleted, Toast.LENGTH_SHORT).show();
                    CookieHelper.clearSessionCookie(UrlBuilder.BASE_URL);
                    AccountManager.forceLoggedOut(MainActivity.this);
                    Utils.refreshOptionsMenu(MainActivity.this);
                    updateAccountBadge(null);
                    currentPage = 1;
                    loadData(true);
                    loadBanners();
                } else {
                    Toast.makeText(MainActivity.this, R.string.toast_account_delete_failed, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }
}
