package com.oddmarket;

import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;

abstract class HttpAwareWebViewClient extends SslTrustingWebViewClient {

    @Override

    public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse errorResponse) {
        boolean mainFrame = true;
        try {
            mainFrame = request.isForMainFrame();
        } catch (Exception ignored) {}
        if (mainFrame) {
            onMainFrameHttpError();
        }
    }

    protected abstract void onMainFrameHttpError();
}
