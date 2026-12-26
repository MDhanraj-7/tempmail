package com.mdhanraj.tempmail;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

public class MainActivity extends Activity {
    private WebView webView;
    private String appVersion = "1.0.0";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window win = getWindow();
        win.setStatusBarColor(Color.parseColor("#0B1120"));
        win.setNavigationBarColor(Color.parseColor("#0B1120"));

        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (pi.versionName != null) appVersion = pi.versionName;
        } catch (Exception ignored) {}

        WebView.setWebContentsDebuggingEnabled(false);
        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#0B1120"));
        setContentView(webView);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setAllowFileAccessFromFileURLs(true);
        s.setAllowUniversalAccessFromFileURLs(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);

        webView.addJavascriptInterface(new Bridge(), "AndroidBridge");
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri uri = req.getUrl();
                String scheme = uri.getScheme();
                if ("http".equals(scheme) || "https".equals(scheme)) {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    return true;
                }
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                String js = "(function(){"
                    + "try{"
                    + "  if(!navigator.clipboard) navigator.clipboard={};"
                    + "  navigator.clipboard.writeText=function(t){ AndroidBridge.copy(String(t||'')); return Promise.resolve(); };"
                    + "}catch(e){}"
                    + "try{"
                    + "  var cur='v'+AndroidBridge.getVersion();"
                    + "  new Promise(function(){}).then(function(r){return r.json();}).then(function(d){"
                    + "    if(!d||!d.tag_name||d.tag_name===cur) return;"
                    + "    var a=(d.assets||[]).find(function(x){return x.name&&x.name.endsWith('.apk');});"
                    + "    if(!a||document.getElementById('tmApkUpd')) return;"
                    + "    var b=document.createElement('div'); b.id='tmApkUpd';"
                    + "    b.style.cssText='position:fixed;bottom:14px;left:14px;right:14px;z-index:99999;background:#0f172a;border:1px solid #10b981;color:#fff;padding:12px 14px;border-radius:14px;display:flex;justify-content:space-between;align-items:center;font:600 13px sans-serif;box-shadow:0 8px 24px rgba(0,0,0,.45)';"
                    + "    b.innerHTML='<span>Update '+d.tag_name+' available</span><button style=\"background:#10b981;color:#052e16;border:0;padding:6px 12px;border-radius:8px;font-weight:700\">Update</button>';"
                    + "    b.querySelector('button').onclick=function(){ AndroidBridge.openUrl(a.browser_download_url); };"
                    + "    document.body.appendChild(b);"
                    + "  }).catch(function(){});"
                    + "}catch(e){}"
                    + "})();";
                view.evaluateJavascript(js, null);
            }
        });

        OtaEngine.attach(this, webView);
        webView.loadUrl(OtaEngine.getStartUrl(this));
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    private class Bridge {
        @JavascriptInterface
        public void copy(String text) {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("TempMail", text));
            runOnUiThread(() -> Toast.makeText(MainActivity.this, "Copied", Toast.LENGTH_SHORT).show());
        }

        @JavascriptInterface
        public String getVersion() {
            return appVersion;
        }

        @JavascriptInterface
        public void openUrl(String url) {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        }
    }
}
