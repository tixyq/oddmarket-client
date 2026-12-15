package com.oddmarket;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.Toast;

public class WebActivity extends Activity {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(Utils.applyLocale(newBase));
    }

    private WebView webView;
    private GhostTitle ghostTitle;
    private DownloadUi downloadUi;
    private String currentUrl = "";

    @Override
    protected void onResume() {
        super.onResume();
        if (SingleInstance.refreshIfStale(this)) return;
        if (downloadUi == null) downloadUi = new DownloadUi(this, ghostTitle, null);
        downloadUi.start();
    }

    @Override
    protected void onPause() {
        if (downloadUi != null) downloadUi.stop();
        super.onPause();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SingleInstance.claim(this);
        GhostTitle.prepareWindow(this);

        LinearLayout rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.FILL_PARENT,
                ViewGroup.LayoutParams.FILL_PARENT));
        final boolean ghostHidden = getIntent().getBooleanExtra("ghost_hidden", false);
        rootLayout.setPadding(0, ghostHidden ? GhostTitle.compactHeightPx(this) : GhostTitle.heightPx(this), 0, 0);

        CookieHelper.prepare(this);
        webView = new FocusWebView(this);
        LinearLayout.LayoutParams webParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.FILL_PARENT, 0, 1.0f);
        webView.setLayoutParams(webParams);

        Utils.configureWebView(webView);
        webView.setId(Utils.generateViewId());
        webView.setFocusable(true);
        webView.setFocusableInTouchMode(true);
        webView.setBackgroundColor(Theme.windowBackground());
        CookieHelper.enableCookiesForWebView(webView);

        final Object bareUrlCheckBridge = new Object() {
            @android.webkit.JavascriptInterface
            public void onResult(final boolean stillChallengePage) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (!stillChallengePage) {
                            finishAfterLogin();
                        }
                    }
                });
            }
        };
        try {
            webView.addJavascriptInterface(bareUrlCheckBridge, BARE_URL_CHECK_BRIDGE_NAME);
        } catch (Exception e) {
        }

        webView.setWebChromeClient(new WebChromeClient() {

            @Override
            public void onReceivedTitle(WebView view, String title) {
                super.onReceivedTitle(view, title);
                setTitle(title);
            }

            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (ghostTitle == null) return;
                if (newProgress >= 100) {
                    ghostTitle.hideProgress();
                } else {
                    ghostTitle.setProgress(newProgress);
                }
            }
        });

        rootLayout.addView(webView);

        setContentView(rootLayout);
        ghostTitle = GhostTitle.attach(this).setBackVisible(true).setMenuVisible(false)
                .setMode(ghostHidden ? GhostTitle.MODE_HIDDEN : GhostTitle.MODE_NORMAL)
                .setSnowEnabled(false);
        ghostTitle.setNextFocusDownId(webView.getId());
        webView.setNextFocusUpId(ghostTitle.getId());
        webView.requestFocus();

        currentUrl = getIntent().getStringExtra("url");
        if (currentUrl == null || currentUrl.length() == 0) {
            currentUrl = "http://orchis.w0.am";
        }

        currentUrl = MainActivity.applyRussianDomain(this, currentUrl);

        webView.setWebViewClient(Utils.trustSsl(new WebViewClient() {

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (url != null) {
                    if (url.startsWith("web://")) {
                        try {
                            String httpLink = "http://" + url.substring(6);
                            httpLink = MainActivity.applyRussianDomain(view.getContext(), httpLink);

                            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(httpLink));
                            view.getContext().startActivity(intent);
                            return true;
                        } catch (Exception e) {
                            return false;
                        }
                    }

                    String fixedUrl = MainActivity.applyRussianDomain(view.getContext(), url);
                    if (!fixedUrl.equals(url)) {
                        view.loadUrl(fixedUrl);
                        return true;
                    }
                }
                return false;
            }

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                super.onPageStarted(view, url, favicon);

                currentUrl = url;
                if (ghostTitle != null) ghostTitle.showProgress(100);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);

                CookieHelper.flush();

                if (webView != null && !isFinishing() && !webView.hasFocus()
                        && (ghostTitle == null || !ghostTitle.hasFocus()) && !webView.isInTouchMode()) {
                    webView.requestFocus();
                }

                if (isBareCompletionUrl(url)) {

                    view.loadUrl("javascript:(function(){try{var h=document.documentElement?document.documentElement.outerHTML:'';"
                            + BARE_URL_CHECK_BRIDGE_NAME + ".onResult(h.indexOf('toNumbers')!==-1);}catch(e){"
                            + BARE_URL_CHECK_BRIDGE_NAME + ".onResult(true);}})()");
                }
            }

            @Override
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                Toast.makeText(WebActivity.this, description, Toast.LENGTH_SHORT).show();
            }
        }));

        webView.loadUrl(currentUrl);
    }

    @Override
    protected void onTitleChanged(CharSequence title, int color) {
        super.onTitleChanged(title, color);
        if (ghostTitle != null) ghostTitle.setTitle(title);
    }

    private static final String[] KNOWN_ACTIONS = {"log", "reg", "reviews", "me", "delacc", "rating"};

    private static final String BARE_URL_CHECK_BRIDGE_NAME = "OddMarketBareUrlCheck";

    private static boolean hasQueryParam(Uri uri, String name) {
        String query = uri.getQuery();
        if (query == null || query.length() == 0) return false;
        String[] pairs = query.split("&");
        for (String pair : pairs) {
            int eq = pair.indexOf('=');
            String key = (eq >= 0) ? pair.substring(0, eq) : pair;
            if (name.equals(key)) return true;
        }
        return false;
    }

    private static boolean isBareCompletionUrl(String url) {
        if (url == null) return false;
        try {
            Uri parsed = Uri.parse(url);
            Uri base = Uri.parse(UrlBuilder.BASE_URL);
            if (!base.getHost().equalsIgnoreCase(parsed.getHost())) return false;
            if (!base.getPath().equals(parsed.getPath())) return false;

            for (String action : KNOWN_ACTIONS) {
                if (hasQueryParam(parsed, action)) return false;
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void finishAfterLogin() {
        if (!isFinishing()) {
            finish();
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.setWebViewClient(null);
            webView.setWebChromeClient(null);
            webView.destroy();
            webView = null;
        }

        CookieHelper.flush();
        SingleInstance.release(this);
        super.onDestroy();
    }

    private final class FocusWebView extends WebView {
        FocusWebView(android.content.Context context) {
            super(context);
        }

        @Override
        public boolean dispatchKeyEvent(android.view.KeyEvent event) {
            boolean handled = super.dispatchKeyEvent(event);
            if (!handled && event.getAction() == android.view.KeyEvent.ACTION_DOWN
                    && event.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_UP
                    && !isInTouchMode() && ghostTitle != null) {
                return ghostTitle.requestFocus(View.FOCUS_UP);
            }
            return handled;
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (Utils.handleHomeMenuItem(this, item)) {
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
