package com.utkan.mola;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.net.URLEncoder;

/** Telefondaki kontrol ekranı: kanal düzenleme, YouTube arama, izinler. */
public class MainActivity extends Activity implements ParkGuard.Listener {

    private static final int REQ_LOC = 7, REQ_PHOTO = 8;
    private WebView web;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(false);
        web.setBackgroundColor(0xFF0B0F1A);
        web.addJavascriptInterface(new PhoneBridge(), "Mola");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return true; // bu ekran sadece yerel sayfayı gösterir
            }
        });
        web.loadUrl("file:///android_asset/phone.html");
        setContentView(web);
        ParkGuard.get(this).addListener(this);
        ParkGuard.get(this).start();
    }

    @Override
    protected void onDestroy() {
        ParkGuard.get(this).removeListener(this);
        if (web != null) web.destroy();
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int code, int result, android.content.Intent data) {
        super.onActivityResult(code, result, data);
        if (code == REQ_PHOTO && result == RESULT_OK && data != null && data.getData() != null) {
            boolean ok = Splash.save(this, data.getData());
            runOnUiThread(() -> web.evaluateJavascript(
                    "window.photoSaved && photoSaved(" + ok + ")", null));
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        ParkGuard.get(this).start();
        refresh();
    }

    @Override
    public void onParkStateChanged() { refresh(); }

    private void refresh() {
        runOnUiThread(() -> { if (web != null) web.evaluateJavascript("window.refresh && refresh()", null); });
    }

    private final class PhoneBridge {
        @JavascriptInterface
        public String channels() { return ChannelStore.json(MainActivity.this); }

        @JavascriptInterface
        public boolean saveChannels(String json) { return ChannelStore.save(MainActivity.this, json); }

        @JavascriptInterface
        public void resetChannels() { ChannelStore.reset(MainActivity.this); }

        @JavascriptInterface
        public boolean openInCar(String url) {
            if (url == null || !url.startsWith("https://")) return false;
            Hub.open(url);
            return Hub.connected();
        }

        @JavascriptInterface
        public boolean searchYoutube(String q) {
            try {
                return openInCar("https://m.youtube.com/results?search_query=" + URLEncoder.encode(q, "UTF-8"));
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public boolean browse(String text) {
            String url = Urls.fromInput(text);
            return url != null && openInCar(url);
        }

        @JavascriptInterface
        public void watchHere(String text) {
            final String url = Urls.fromInput(text);
            if (url == null) return;
            runOnUiThread(() -> startActivity(new android.content.Intent(MainActivity.this, ViewerActivity.class)
                    .putExtra(ViewerActivity.EXTRA_URL, url)));
        }

        @JavascriptInterface
        public void pickPhoto() {
            runOnUiThread(() -> {
                android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_GET_CONTENT);
                i.setType("image/*");
                startActivityForResult(android.content.Intent.createChooser(i, "Aracınızın fotoğrafı"), REQ_PHOTO);
            });
        }

        @JavascriptInterface
        public void clearPhoto() { Splash.clear(MainActivity.this); }

        @JavascriptInterface
        public String splashPhoto() { return Splash.url(MainActivity.this); }

        @JavascriptInterface
        public String status() {
            ParkGuard g = ParkGuard.get(MainActivity.this);
            return "{\"car\":" + Hub.connected()
                    + ",\"loc\":" + g.hasPermission()
                    + ",\"moving\":" + g.moving()
                    + ",\"speed\":" + Math.round(g.speedKmh()) + "}";
        }

        @JavascriptInterface
        public void requestLocation() {
            runOnUiThread(() -> requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOC));
        }
    }
}
