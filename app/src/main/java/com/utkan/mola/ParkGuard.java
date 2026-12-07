package com.utkan.mola;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import android.os.SystemClock;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Park kilidi: telefonun GPS hızına bakar.
 * ~9 km/s üstünde video durur; 5 sn boyunca ~3.6 km/s altında kalınca tekrar açılır.
 * Konum izni yoksa video hiç açılmaz (güvenli taraf).
 */
public final class ParkGuard implements LocationListener {

    public interface Listener { void onParkStateChanged(); }

    private static final float MOVING_MPS = 2.5f;   // ~9 km/s
    private static final float STOPPED_MPS = 1.0f;  // ~3.6 km/s
    private static final long CALM_MS = 5000;

    private static ParkGuard instance;

    private final Context app;
    private final LocationManager lm;
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private boolean started, moving;
    private long lastFast;
    private float lastSpeedKmh;

    public static synchronized ParkGuard get(Context c) {
        if (instance == null) instance = new ParkGuard(c.getApplicationContext());
        return instance;
    }

    private ParkGuard(Context app) {
        this.app = app;
        this.lm = (LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
    }

    public boolean hasPermission() {
        return app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public void start() {
        if (!started && hasPermission() && lm != null) {
            try {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0f, this, Looper.getMainLooper());
                started = true;
            } catch (Exception ignored) { }
        }
        fire();
    }

    public boolean blocked() { return !hasPermission() || moving; }

    public boolean moving() { return moving; }

    public float speedKmh() { return lastSpeedKmh; }

    public String reason() {
        if (!hasPermission()) return "Park kilidi için telefonda Mola uygulamasını açıp konum izni verin.";
        if (moving) return "Araç hareket halinde. Güvenliğiniz için video durduruldu.";
        return "";
    }

    public void addListener(Listener l) { listeners.addIfAbsent(l); }

    public void removeListener(Listener l) { listeners.remove(l); }

    private void fire() { for (Listener l : listeners) l.onParkStateChanged(); }

    @Override
    public void onLocationChanged(Location loc) {
        float sp = loc.hasSpeed() ? loc.getSpeed() : 0f;
        lastSpeedKmh = sp * 3.6f;
        long now = SystemClock.elapsedRealtime();
        boolean was = moving;
        if (sp > MOVING_MPS) {
            lastFast = now;
            moving = true;
        } else if (sp < STOPPED_MPS && now - lastFast > CALM_MS) {
            moving = false;
        }
        if (was != moving) fire();
    }

    // Android 10 ve öncesi için zorunlu metotlar
    @Override public void onStatusChanged(String provider, int status, Bundle extras) { }
    @Override public void onProviderEnabled(String provider) { }
    @Override public void onProviderDisabled(String provider) { }
}
