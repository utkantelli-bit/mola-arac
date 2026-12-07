package com.utkan.mola;

import android.annotation.SuppressLint;
import android.app.Presentation;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.car.app.AppManager;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.SurfaceCallback;
import androidx.car.app.SurfaceContainer;
import androidx.car.app.model.Action;
import androidx.car.app.model.ActionStrip;
import androidx.car.app.model.CarIcon;
import androidx.car.app.model.Template;
import androidx.car.app.navigation.model.NavigationTemplate;
import androidx.core.graphics.drawable.IconCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

/**
 * Araç ekranı: Android Auto'nun verdiği yüzeye (surface) sanal bir ekran açar,
 * içine tarayıcı (WebView) koyar. Dokunma ve kaydırmalar tarayıcıya iletilir.
 */
public class BrowserScreen extends Screen implements SurfaceCallback, Hub.Browser, ParkGuard.Listener {

    private static final String HOME = "file:///android_asset/car_home.html";

    private final Handler main = new Handler(Looper.getMainLooper());
    private VirtualDisplay display;
    private CarPresentation presentation;
    private final Rect visible = new Rect();
    private int surfaceW, surfaceH;
    private String pendingUrl;

    // kaydırma (sürükleme) durumu
    private boolean dragging;
    private float dragX, dragY;
    private long dragDown;
    private final Runnable endDrag = this::finishDrag;

    BrowserScreen(@NonNull CarContext ctx) {
        super(ctx);
        Hub.splashShown = false;
        ctx.getCarService(AppManager.class).setSurfaceCallback(this);
        getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onCreate(@NonNull LifecycleOwner owner) {
                Hub.attach(BrowserScreen.this);
                ParkGuard g = ParkGuard.get(getCarContext());
                g.addListener(BrowserScreen.this);
                g.start();
            }

            @Override
            public void onDestroy(@NonNull LifecycleOwner owner) {
                Hub.detach(BrowserScreen.this);
                ParkGuard.get(getCarContext()).removeListener(BrowserScreen.this);
                release();
            }
        });
    }

    // ---------------- Şablon (üstteki düğmeler) ----------------

    private CarIcon icon(int res) {
        return new CarIcon.Builder(IconCompat.createWithResource(getCarContext(), res)).build();
    }

    @NonNull
    @Override
    public Template onGetTemplate() {
        ActionStrip strip = new ActionStrip.Builder()
                .addAction(new Action.Builder()
                        .setIcon(icon(R.drawable.ic_home))
                        .setOnClickListener(this::home)
                        .build())
                .addAction(new Action.Builder()
                        .setIcon(icon(R.drawable.ic_back))
                        .setOnClickListener(this::back)
                        .build())
                .addAction(new Action.Builder()
                        .setIcon(icon(R.drawable.ic_tv))
                        .setOnClickListener(() -> getScreenManager().push(new ChannelScreen(getCarContext())))
                        .build())
                .addAction(new Action.Builder()
                        .setIcon(icon(R.drawable.ic_search))
                        .setOnClickListener(() -> getScreenManager().push(new AddressScreen(getCarContext())))
                        .build())
                .build();
        ActionStrip mapStrip = new ActionStrip.Builder()
                .addAction(Action.PAN)
                .build();
        return new NavigationTemplate.Builder()
                .setActionStrip(strip)
                .setMapActionStrip(mapStrip)
                .build();
    }

    // ---------------- Hub.Browser ----------------

    @Override
    public void open(String url) {
        if (presentation == null) { pendingUrl = url; return; }
        presentation.load(url);
    }

    @Override
    public void home() { open(HOME); }

    private void back() {
        if (presentation == null) return;
        if (presentation.web.canGoBack()) presentation.web.goBack();
        else presentation.load(HOME);
    }

    // ---------------- Yüzey ----------------

    @Override
    public void onSurfaceAvailable(@NonNull SurfaceContainer c) {
        if (c.getSurface() == null || c.getWidth() <= 0 || c.getHeight() <= 0) return;
        release();
        surfaceW = c.getWidth();
        surfaceH = c.getHeight();
        if (visible.isEmpty()) visible.set(0, 0, surfaceW, surfaceH);
        DisplayManager dm = (DisplayManager) getCarContext().getSystemService(Context.DISPLAY_SERVICE);
        display = dm.createVirtualDisplay("MolaArac", surfaceW, surfaceH, c.getDpi(), c.getSurface(),
                DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY);
        presentation = new CarPresentation(getCarContext(), display.getDisplay());
        try {
            presentation.show();
        } catch (Exception e) {
            presentation = null;
            return;
        }
        applyPadding();
        onParkStateChanged();
        presentation.load(pendingUrl != null ? pendingUrl : HOME);
        pendingUrl = null;
    }

    @Override
    public void onVisibleAreaChanged(@NonNull Rect r) {
        visible.set(r);
        applyPadding();
    }

    @Override
    public void onStableAreaChanged(@NonNull Rect r) { }

    @Override
    public void onSurfaceDestroyed(@NonNull SurfaceContainer c) { release(); }

    private void applyPadding() {
        if (presentation == null || visible.isEmpty()) return;
        presentation.root.setPadding(visible.left, visible.top,
                Math.max(0, surfaceW - visible.right), Math.max(0, surfaceH - visible.bottom));
    }

    private void release() {
        main.removeCallbacks(endDrag);
        dragging = false;
        if (presentation != null) {
            if (presentation.web != null && pendingUrl == null) {
                String u = presentation.web.getUrl();
                if (u != null && !u.startsWith("file:")) pendingUrl = u;
            }
            presentation.destroyWeb();
            try { presentation.dismiss(); } catch (Exception ignored) { }
            presentation = null;
        }
        if (display != null) { display.release(); display = null; }
    }

    // ---------------- Dokunma ----------------

    private void touch(int action, float x, float y, long downTime) {
        if (presentation == null) return;
        View target = presentation.touchTarget();
        float lx = x - presentation.root.getPaddingLeft();
        float ly = y - presentation.root.getPaddingTop();
        MotionEvent ev = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, lx, ly, 0);
        ev.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        target.dispatchTouchEvent(ev);
        ev.recycle();
    }

    @Override
    public void onClick(float x, float y) {
        if (presentation == null) return;
        long t = SystemClock.uptimeMillis();
        touch(MotionEvent.ACTION_DOWN, x, y, t);
        touch(MotionEvent.ACTION_UP, x, y, t);
    }

    @Override
    public void onScroll(float dx, float dy) {
        if (presentation == null) return;
        if (!dragging) {
            dragging = true;
            dragX = visible.centerX();
            dragY = visible.centerY();
            dragDown = SystemClock.uptimeMillis();
            touch(MotionEvent.ACTION_DOWN, dragX, dragY, dragDown);
        }
        dragX -= dx;
        dragY -= dy;
        touch(MotionEvent.ACTION_MOVE, dragX, dragY, dragDown);
        main.removeCallbacks(endDrag);
        main.postDelayed(endDrag, 150);
    }

    private void finishDrag() {
        if (!dragging) return;
        dragging = false;
        touch(MotionEvent.ACTION_UP, dragX, dragY, dragDown);
    }

    @Override
    public void onFling(float vx, float vy) { }

    @Override
    public void onScale(float fx, float fy, float scale) {
        if (presentation == null || presentation.web == null) return;
        if (scale > 1.02f) presentation.web.zoomIn();
        else if (scale < 0.98f) presentation.web.zoomOut();
    }

    // ---------------- Park kilidi ----------------

    @Override
    public void onParkStateChanged() {
        main.post(() -> {
            if (presentation == null) return;
            ParkGuard g = ParkGuard.get(getCarContext());
            presentation.setBlocked(g.blocked(), g.reason());
        });
    }

    // ================= Sanal ekrandaki pencere =================

    private static final class CarPresentation extends Presentation {
        FrameLayout root, stage;
        WebView web;
        View customView;
        LinearLayout lock;
        TextView lockText;
        boolean blocked;

        CarPresentation(Context ctx, Display d) {
            super(ctx, d);
        }

        View touchTarget() {
            return customView != null ? customView : web;
        }

        @SuppressLint("SetJavaScriptEnabled")
        @Override
        protected void onCreate(Bundle b) {
            super.onCreate(b);
            Context c = getContext();
            root = new FrameLayout(c);
            root.setBackgroundColor(Color.parseColor("#0B0F1A"));
            stage = new FrameLayout(c);
            root.addView(stage, new FrameLayout.LayoutParams(-1, -1));

            web = new WebView(c);
            WebSettings s = web.getSettings();
            s.setJavaScriptEnabled(true);
            s.setDomStorageEnabled(true);
            s.setMediaPlaybackRequiresUserGesture(false);
            s.setLoadWithOverviewMode(true);
            s.setUseWideViewPort(true);
            s.setBuiltInZoomControls(true);
            s.setDisplayZoomControls(false);
            s.setAllowFileAccess(true);
            s.setAllowContentAccess(false);
            web.addJavascriptInterface(new CarBridge(c), "Mola");
            web.setWebViewClient(new WebViewClient() {
                @Override
                public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                    String sch = r.getUrl().getScheme();
                    // uygulama açma (intent://, market:// vb.) linklerini engelle
                    return !("https".equals(sch) || "http".equals(sch) || "file".equals(sch));
                }
            });
            web.setWebChromeClient(new WebChromeClient() {
                @Override
                public void onShowCustomView(View view, CustomViewCallback cb) {
                    customView = view;
                    stage.addView(view, new FrameLayout.LayoutParams(-1, -1));
                }

                @Override
                public void onHideCustomView() {
                    if (customView != null) stage.removeView(customView);
                    customView = null;
                }
            });
            stage.addView(web, new FrameLayout.LayoutParams(-1, -1));

            lock = new LinearLayout(c);
            lock.setOrientation(LinearLayout.VERTICAL);
            lock.setGravity(Gravity.CENTER);
            lock.setBackgroundColor(Color.parseColor("#F00B0F1A"));
            TextView big = new TextView(c);
            big.setText("⏸  Mola bekleniyor");
            big.setTextColor(Color.WHITE);
            big.setTextSize(30);
            big.setTypeface(Typeface.DEFAULT_BOLD);
            big.setGravity(Gravity.CENTER);
            lockText = new TextView(c);
            lockText.setTextColor(Color.parseColor("#B8C0D9"));
            lockText.setTextSize(18);
            lockText.setGravity(Gravity.CENTER);
            lockText.setPadding(40, 20, 40, 0);
            lock.addView(big);
            lock.addView(lockText);
            lock.setVisibility(View.GONE);
            lock.setClickable(true);
            root.addView(lock, new FrameLayout.LayoutParams(-1, -1));

            setContentView(root, new ViewGroup.LayoutParams(-1, -1));
        }

        void load(String url) {
            if (web == null) return;
            if (customView != null) {
                stage.removeView(customView);
                customView = null;
            }
            web.loadUrl(url);
        }

        void setBlocked(boolean on, String reason) {
            if (web == null) return;
            lockText.setText(reason);
            if (on == blocked) return;
            blocked = on;
            if (on) {
                web.evaluateJavascript(
                        "document.querySelectorAll('video,audio').forEach(function(m){try{m.pause()}catch(e){}})", null);
                web.onPause();
                stage.setVisibility(View.INVISIBLE);
                lock.setVisibility(View.VISIBLE);
            } else {
                web.onResume();
                stage.setVisibility(View.VISIBLE);
                lock.setVisibility(View.GONE);
            }
        }

        void destroyWeb() {
            if (web != null) {
                web.stopLoading();
                web.destroy();
                web = null;
            }
        }
    }

    /** Araç ana sayfasının kanal listesini okuması için (sadece okuma). */
    private static final class CarBridge {
        private final Context ctx;

        CarBridge(Context ctx) { this.ctx = ctx; }

        @JavascriptInterface
        public String channels() { return ChannelStore.json(ctx); }

        /** Karşılama gösterilmeli mi? (bağlantı başına bir kez) */
        @JavascriptInterface
        public boolean takeSplash() {
            if (Hub.splashShown) return false;
            Hub.splashShown = true;
            return true;
        }

        @JavascriptInterface
        public String splashPhoto() { return Splash.url(ctx); }
    }
}
