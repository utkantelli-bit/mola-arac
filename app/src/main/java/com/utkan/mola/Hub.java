package com.utkan.mola;

import android.os.Handler;
import android.os.Looper;

/** Telefondaki ekran ile araç ekranındaki tarayıcı arasındaki köprü (aynı süreç). */
public final class Hub {

    public interface Browser {
        void open(String url);
        void home();
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Browser browser;
    private static String pending;

    /** Karşılama ekranı her araç bağlantısında bir kez gösterilir. */
    public static volatile boolean splashShown;

    private Hub() {}

    public static synchronized void attach(Browser b) {
        browser = b;
        if (pending != null) {
            final String url = pending;
            pending = null;
            MAIN.post(() -> b.open(url));
        }
    }

    public static synchronized void detach(Browser b) {
        if (browser == b) browser = null;
    }

    public static synchronized boolean connected() {
        return browser != null;
    }

    /** Araç bağlıysa hemen açar, değilse bağlanınca açmak üzere saklar. */
    public static void open(String url) {
        final Browser b;
        synchronized (Hub.class) {
            b = browser;
            if (b == null) {
                pending = url;
                return;
            }
        }
        MAIN.post(() -> b.open(url));
    }
}
