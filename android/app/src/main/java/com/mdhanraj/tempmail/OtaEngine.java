package com.mdhanraj.tempmail;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class OtaEngine {
    private static final String LIVE_URL = "https://mdhanraj-7.github.io/tempmail/index.html";
    private static final String PREF = "tm_ota_prefs";
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final Pattern BUILD_RE = Pattern.compile("name=[\"']tm-build[\"']\\s+content=[\"'](\\d+)[\"']");

    private static File otaDir(Context ctx) {
        File d = new File(ctx.getFilesDir(), "ota");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static File otaFile(Context ctx) {
        return new File(otaDir(ctx), "index.html");
    }

    private static long extractBuild(String html) {
        if (html == null) return 0L;
        Matcher m = BUILD_RE.matcher(html);
        if (m.find()) {
            try { return Long.parseLong(m.group(1)); } catch (Exception ignored) {}
        }
        return 0L;
    }

    private static String readStream(InputStream in) throws Exception {
        BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[4096];
        int n;
        while ((n = br.read(buf)) != -1) sb.append(buf, 0, n);
        br.close();
        return sb.toString();
    }

    private static String readFile(File f) throws Exception {
        return readStream(new FileInputStream(f));
    }

    private static void writeFile(File f, String content) throws Exception {
        OutputStreamWriter w = new OutputStreamWriter(new FileOutputStream(f), "UTF-8");
        w.write(content);
        w.flush();
        w.close();
    }

    private static void copyStream(InputStream in, File out) throws Exception {
        FileOutputStream fos = new FileOutputStream(out);
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) fos.write(buf, 0, n);
        fos.flush();
        fos.close();
        in.close();
    }

    public static void init(Context ctx) {
        try {
            File dir = otaDir(ctx);
            File dst = otaFile(ctx);
            String assetHtml = readStream(ctx.getAssets().open("www/index.html"));
            boolean needCopy = !dst.exists() || dst.length() < 1500;
            if (!needCopy) {
                long assetB = extractBuild(assetHtml);
                long localB = extractBuild(readFile(dst));
                if (assetB > localB) needCopy = true;
            }
            if (needCopy) writeFile(dst, assetHtml);
            String[] list = ctx.getAssets().list("www");
            if (list != null) {
                for (String name : list) {
                    if (!"index.html".equals(name) && name.contains(".")) {
                        File out = new File(dir, name);
                        if (!out.exists()) {
                            try { copyStream(ctx.getAssets().open("www/" + name), out); } catch (Exception ignored) {}
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    public static String getStartUrl(Context ctx) {
        init(ctx);
        File f = otaFile(ctx);
        if (f.exists() && f.length() > 1500) return Uri.fromFile(f).toString();
        return "file:///android_asset/www/index.html";
    }

    @SuppressWarnings("deprecation")
    public static void attach(Activity activity, WebView webView) {
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setAllowFileAccessFromFileURLs(true);
        ws.setAllowUniversalAccessFromFileURLs(true);
        webView.addJavascriptInterface(new Bridge(activity, webView), "TempMailOTA");
    }

    private static String fetchLiveHtml() throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(LIVE_URL + "?_chk=" + System.currentTimeMillis()).openConnection();
        conn.setUseCaches(false);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        conn.setRequestProperty("Cache-Control", "no-cache, no-store");
        try {
            if (conn.getResponseCode() == 200) return readStream(conn.getInputStream());
            return null;
        } finally {
            conn.disconnect();
        }
    }

    private static void toast(final Activity act, final WebView wv, final String msg) {
        act.runOnUiThread(new Runnable() {
            @Override public void run() {
                String safe = msg.replace("'", "");
                wv.evaluateJavascript("window.__tmOtaToast && window.__tmOtaToast('" + safe + "')", null);
            }
        });
    }

    public static final class Bridge {
        private final Activity activity;
        private final WebView webView;

        Bridge(Activity a, WebView w) {
            this.activity = a;
            this.webView = w;
        }

        @JavascriptInterface
        public boolean consumeJustUpdated() {
            SharedPreferences sp = activity.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            if (sp.getBoolean("just_updated", false)) {
                sp.edit().putBoolean("just_updated", false).apply();
                return true;
            }
            return false;
        }

        @JavascriptInterface
        public void checkLive(final String currentBuild) {
            EXEC.execute(new Runnable() {
                @Override public void run() {
                    try {
                        String live = fetchLiveHtml();
                        long liveB = extractBuild(live);
                        long curB = 0L;
                        try { curB = Long.parseLong(currentBuild); } catch (Exception ignored) {}
                        if (liveB > 0L && liveB != curB) {
                            activity.runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    webView.evaluateJavascript("window.__tmOtaReady && window.__tmOtaReady()", null);
                                }
                            });
                        }
                    } catch (Exception ignored) {}
                }
            });
        }

        @JavascriptInterface
        public void applyOta() {
            EXEC.execute(new Runnable() {
                @Override public void run() {
                    try {
                        String live = fetchLiveHtml();
                        if (live == null || live.length() < 1500 || !live.toLowerCase().contains("</html>") || extractBuild(live) <= 0L) {
                            toast(activity, webView, "Update failed, retry");
                            return;
                        }
                        File dir = otaDir(activity);
                        File tmp = new File(dir, "index.html.tmp");
                        File dst = otaFile(activity);
                        writeFile(tmp, live);
                        if (dst.exists()) dst.delete();
                        if (!tmp.renameTo(dst)) {
                            writeFile(dst, live);
                            tmp.delete();
                        }
                        activity.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                            .edit().putBoolean("just_updated", true).apply();
                        activity.runOnUiThread(new Runnable() {
                            @Override public void run() {
                                webView.clearCache(true);
                                activity.recreate();
                            }
                        });
                    } catch (Exception e) {
                        toast(activity, webView, "Update failed, retry");
                    }
                }
            });
        }
    }
}
