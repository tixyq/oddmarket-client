package com.oddmarket;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.webkit.WebView;

final class WebSelectBridge {

    static final String NAME = "OddSelect";

    private static final String SCRIPT =
            "(function(){if(window.__oddSel)return;window.__oddSel=1;"
            + "var list=[];"
            + "function sel(t){while(t&&t.nodeType==1){if(t.tagName=='SELECT')return t;t=t.parentNode;}return null;}"
            + "function block(e){var s=sel(e.target);if(!s||s.disabled||s.multiple)return null;"
            + "e.preventDefault();e.stopPropagation();return s;}"
            + "document.addEventListener('mousedown',block,true);"
            + "document.addEventListener('mouseup',block,true);"
            + "document.addEventListener('click',function(e){var s=block(e);if(!s)return;"
            + "var id=-1;for(var k=0;k<list.length;k++){if(list[k]===s){id=k;break;}}"
            + "if(id<0){id=list.length;list.push(s);}"
            + "var o=s.options,idx=[],tx=[],gap=String.fromCharCode(1),dots=String.fromCharCode(8230);"
            + "for(var i=0;i<o.length;i++){var t=(o[i].text||'').replace(/^\\s+|\\s+$/g,'');"
            + "if(o[i].disabled||t.split('.').join('').split(dots).join('')==='')continue;"
            + "idx.push(i);tx.push(t);}"
            + "if(tx.length)window." + NAME + ".show(id,idx.join(','),tx.join(gap));},true);"
            + "window.__oddPick=function(id,i){var s=list[id];if(!s)return;s.selectedIndex=i;"
            + "var ev=document.createEvent('HTMLEvents');ev.initEvent('change',true,false);s.dispatchEvent(ev);};"
            + "})();";

    private final Activity activity;
    private final WebView webView;

    WebSelectBridge(Activity activity, WebView webView) {
        this.activity = activity;
        this.webView = webView;
    }

    static void install(WebView view) {
        if (view == null) return;
        view.loadUrl("javascript:" + SCRIPT);
    }

    @android.webkit.JavascriptInterface
    public void show(final int id, final String indexes, final String texts) {
        activity.runOnUiThread(new Runnable() {
            public void run() {
                open(id, indexes, texts);
            }
        });
    }

    private void open(final int id, String indexes, String texts) {
        if (activity.isFinishing() || indexes == null || texts == null) return;
        final String[] idx = indexes.split(",");
        final String[] tx = texts.split(String.valueOf((char) 1), -1);
        if (idx.length == 0 || idx.length != tx.length) return;
        CharSequence[] titles = new CharSequence[tx.length];
        for (int i = 0; i < tx.length; i++) titles[i] = tx[i];
        AlertDialog.Builder b = PopupMenuCompat.newBuilder(activity);
        b.setItems(titles, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface dialog, int which) {
                dialog.dismiss();
                if (which < 0 || which >= idx.length) return;
                try {
                    int index = Integer.parseInt(idx[which].trim());
                    webView.loadUrl("javascript:window.__oddPick(" + id + "," + index + ")");
                } catch (NumberFormatException ignored) {
                }
            }
        });
        AlertDialog dialog = b.create();
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
    }
}
