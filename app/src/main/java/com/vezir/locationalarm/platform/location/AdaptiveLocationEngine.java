package com.vezir.locationalarm.platform.location;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.GnssStatus;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import com.vezir.locationalarm.domain.model.LocationPoint;
import com.vezir.locationalarm.domain.repository.LocationSource;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Play Services gerektirmeyen saf SDK konum motoru.
 * API 31+ FUSED_PROVIDER (cihazda mevcutsa), aksi halde GPS + NETWORK birlesimi.
 * Tünel/hareketsizlik ayrimi icin minDistance=0 tek seferlik yoklama ve GnssStatus sunar.
 */
public final class AdaptiveLocationEngine implements LocationSource {

    /** Tek seferlik konum yoklamasi (probe) icin ust sure siniri. */
    private static final long PROBE_TIMEOUT_MS = 9_000L;

    private final Context context;
    private final LocationManager lm;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Listener listener;
    private boolean started;
    private long currentIntervalMs = 12_000L;
    private float currentMinDistM = 30f;
    private boolean currentHighAccuracy = true;
    private Object gnssCallback;

    private final LocationListener primaryListener = new LocationListener() {
        @Override
        public void onLocationChanged(Location location) {
            dispatchLocation(location);
        }

        @Override
        @SuppressWarnings("deprecation")
        public void onStatusChanged(String provider, int status, Bundle extras) {
        }

        @Override
        public void onProviderEnabled(String provider) {
            if (listener != null) {
                listener.onProviderStateChanged(isAnyProviderEnabled(context));
            }
        }

        @Override
        public void onProviderDisabled(String provider) {
            if (listener != null) {
                listener.onProviderStateChanged(isAnyProviderEnabled(context));
            }
        }
    };

    private final LocationListener networkBackupListener = new LocationListener() {
        @Override
        public void onLocationChanged(Location location) {
            dispatchLocation(location);
        }

        @Override
        @SuppressWarnings("deprecation")
        public void onStatusChanged(String provider, int status, Bundle extras) {
        }

        @Override
        public void onProviderEnabled(String provider) {
        }

        @Override
        public void onProviderDisabled(String provider) {
        }
    };

    public AdaptiveLocationEngine(Context context) {
        this.context = context.getApplicationContext();
        this.lm = (LocationManager) this.context.getSystemService(Context.LOCATION_SERVICE);
    }

    public static boolean hasFineLocationPermission(Context context) {
        if (Build.VERSION.SDK_INT >= 23) {
            return context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    public static boolean hasCoarseLocationPermission(Context context) {
        if (Build.VERSION.SDK_INT >= 23) {
            return context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    public static boolean hasAnyLocationPermission(Context context) {
        return hasFineLocationPermission(context) || hasCoarseLocationPermission(context);
    }

    public static boolean isAnyProviderEnabled(Context context) {
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) {
            return false;
        }
        try {
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                return true;
            }
        } catch (Exception ignored) {
        }
        try {
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    @Override
    public void start(long minIntervalMs, float minDistanceM, boolean highAccuracy, Listener listener) {
        this.listener = listener;
        this.currentIntervalMs = minIntervalMs;
        this.currentMinDistM = minDistanceM;
        this.currentHighAccuracy = highAccuracy;
        this.started = true;
        rebindProviders();
        registerGnss();
    }

    @Override
    public void updateParameters(long minIntervalMs, float minDistanceM, boolean highAccuracy) {
        if (!started) {
            return;
        }
        if (this.currentIntervalMs == minIntervalMs
                && Math.abs(this.currentMinDistM - minDistanceM) < 0.5f
                && this.currentHighAccuracy == highAccuracy) {
            return;
        }
        this.currentIntervalMs = minIntervalMs;
        this.currentMinDistM = minDistanceM;
        this.currentHighAccuracy = highAccuracy;
        rebindProviders();
    }

    @SuppressLint("MissingPermission")
    @Override
    public void requestSingleProbe(final Listener probeListener) {
        if (lm == null || !hasAnyLocationPermission(context)) {
            if (probeListener != null) {
                probeListener.onLocationUpdate(null);
            }
            return;
        }
        String provider = hasFineLocationPermission(context) && hasProvider(LocationManager.GPS_PROVIDER)
                ? LocationManager.GPS_PROVIDER
                : LocationManager.NETWORK_PROVIDER;
        if (!hasProvider(provider)) {
            if (probeListener != null) {
                probeListener.onLocationUpdate(null);
            }
            return;
        }
        if (Build.VERSION.SDK_INT >= 30) {
            Api30Impl.getCurrentLocation(lm, provider, mainHandler, PROBE_TIMEOUT_MS, new LocationCallback() {
                @Override
                public void onResult(Location loc) {
                    if (probeListener != null) {
                        probeListener.onLocationUpdate(loc != null ? toPoint(loc) : null);
                    }
                }
            });
        } else {
            requestSingleLegacy(provider, probeListener);
        }
    }

    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    private void requestSingleLegacy(String provider, final Listener probeListener) {
        final boolean[] done = new boolean[]{false};
        final LocationListener[] holder = new LocationListener[1];
        final Runnable timeout = new Runnable() {
            @Override
            public void run() {
                if (done[0]) {
                    return;
                }
                done[0] = true;
                try {
                    if (holder[0] != null) {
                        lm.removeUpdates(holder[0]);
                    }
                } catch (Exception ignored) {
                }
                if (probeListener != null) {
                    probeListener.onLocationUpdate(null);
                }
            }
        };
        LocationListener listener = new LocationListener() {
            @Override
            public void onLocationChanged(Location location) {
                if (done[0]) {
                    return;
                }
                done[0] = true;
                mainHandler.removeCallbacks(timeout);
                try {
                    lm.removeUpdates(this);
                } catch (Exception ignored) {
                }
                if (probeListener != null) {
                    probeListener.onLocationUpdate(location != null ? toPoint(location) : null);
                }
            }

            @Override
            public void onStatusChanged(String p, int status, Bundle extras) {
            }

            @Override
            public void onProviderEnabled(String p) {
            }

            @Override
            public void onProviderDisabled(String p) {
            }
        };
        holder[0] = listener;
        mainHandler.postDelayed(timeout, PROBE_TIMEOUT_MS);
        try {
            lm.requestSingleUpdate(provider, listener, mainHandler.getLooper());
        } catch (Exception ignored) {
            mainHandler.removeCallbacks(timeout);
            if (!done[0]) {
                done[0] = true;
                if (probeListener != null) {
                    probeListener.onLocationUpdate(null);
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    public LocationPoint getLastKnownForUiOnly() {
        if (lm == null || !hasAnyLocationPermission(context)) {
            return null;
        }
        Location best = null;
        String[] providers = new String[]{
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
        };
        for (int i = 0; i < providers.length; i++) {
            try {
                Location l = lm.getLastKnownLocation(providers[i]);
                if (l != null && (best == null || l.getTime() > best.getTime())) {
                    best = l;
                }
            } catch (Exception ignored) {
            }
        }
        return best != null ? toPoint(best) : null;
    }

    @Override
    public void stop() {
        started = false;
        unregisterGnss();
        if (lm != null) {
            try {
                lm.removeUpdates(primaryListener);
            } catch (Exception ignored) {
            }
            try {
                lm.removeUpdates(networkBackupListener);
            } catch (Exception ignored) {
            }
        }
        listener = null;
    }

    @SuppressLint("MissingPermission")
    private void rebindProviders() {
        if (lm == null || !hasAnyLocationPermission(context)) {
            if (listener != null) {
                listener.onProviderStateChanged(false);
            }
            return;
        }
        try {
            lm.removeUpdates(primaryListener);
        } catch (Exception ignored) {
        }
        try {
            lm.removeUpdates(networkBackupListener);
        } catch (Exception ignored) {
        }

        boolean fine = hasFineLocationPermission(context);
        boolean registeredAny = false;

        // API 31+ FUSED_PROVIDER yalnizca yuksek hassasiyet gerektirmeyen veya cihaz desteklediginde kullanilir
        if (!currentHighAccuracy && Build.VERSION.SDK_INT >= 31 && hasProvider("fused")) {
            try {
                lm.requestLocationUpdates("fused", currentIntervalMs, currentMinDistM,
                        primaryListener, mainHandler.getLooper());
                registeredAny = true;
            } catch (Exception ignored) {
            }
        }

        if (!registeredAny && fine && hasProvider(LocationManager.GPS_PROVIDER)) {
            try {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER,
                        currentIntervalMs, currentMinDistM,
                        primaryListener, mainHandler.getLooper());
                registeredAny = true;
            } catch (Exception ignored) {
            }
        }

        // Network yedek (minDistance=0 tutarak ic mekan / tunel cikisinda hizli yakalar)
        if (hasProvider(LocationManager.NETWORK_PROVIDER)) {
            try {
                long netInterval = Math.max(currentIntervalMs, 15_000L);
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER,
                        netInterval, 0f,
                        networkBackupListener, mainHandler.getLooper());
                registeredAny = true;
            } catch (Exception ignored) {
            }
        }

        if (listener != null) {
            listener.onProviderStateChanged(registeredAny && isAnyProviderEnabled(context));
        }
    }

    private boolean hasProvider(String name) {
        if (lm == null) {
            return false;
        }
        try {
            List<String> all = lm.getAllProviders();
            return all != null && all.contains(name);
        } catch (Exception ignored) {
            return false;
        }
    }

    private void dispatchLocation(Location loc) {
        if (loc != null && listener != null) {
            listener.onLocationUpdate(toPoint(loc));
        }
    }

    private static LocationPoint toPoint(Location loc) {
        long elapsedNanos = 0L;
        if (Build.VERSION.SDK_INT >= 17) {
            elapsedNanos = loc.getElapsedRealtimeNanos();
        }
        return new LocationPoint(
                loc.getLatitude(),
                loc.getLongitude(),
                loc.hasAccuracy() ? loc.getAccuracy() : 999f,
                loc.hasSpeed() ? loc.getSpeed() : 0f,
                loc.hasSpeed(),
                elapsedNanos,
                loc.getTime()
        );
    }

    private void registerGnss() {
        if (Build.VERSION.SDK_INT >= 24 && lm != null && hasFineLocationPermission(context)) {
            gnssCallback = Api24Impl.registerGnss(lm, mainHandler, new GnssListener() {
                @Override
                public void onStatus(int visible, int used) {
                    if (listener != null) {
                        listener.onGnssStatusChanged(visible, used);
                    }
                }
            });
        }
    }

    private void unregisterGnss() {
        if (Build.VERSION.SDK_INT >= 24 && lm != null && gnssCallback != null) {
            Api24Impl.unregisterGnss(lm, gnssCallback);
            gnssCallback = null;
        }
    }

    private interface LocationCallback {
        void onResult(Location loc);
    }

    private interface GnssListener {
        void onStatus(int visible, int used);
    }

    private static final class Api24Impl {
        @SuppressLint("MissingPermission")
        static Object registerGnss(LocationManager lm, Handler handler, final GnssListener cb) {
            if (Build.VERSION.SDK_INT >= 24) {
                try {
                    GnssStatus.Callback callback = new GnssStatus.Callback() {
                        @Override
                        public void onSatelliteStatusChanged(GnssStatus status) {
                            int count = status.getSatelliteCount();
                            int used = 0;
                            for (int i = 0; i < count; i++) {
                                if (status.usedInFix(i)) {
                                    used++;
                                }
                            }
                            cb.onStatus(count, used);
                        }
                    };
                    lm.registerGnssStatusCallback(callback, handler);
                    return callback;
                } catch (Exception ignored) {
                }
            }
            return null;
        }

        static void unregisterGnss(LocationManager lm, Object cb) {
            if (Build.VERSION.SDK_INT >= 24 && cb instanceof GnssStatus.Callback) {
                try {
                    lm.unregisterGnssStatusCallback((GnssStatus.Callback) cb);
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static final class Api30Impl {
        @SuppressLint("MissingPermission")
        static void getCurrentLocation(LocationManager lm,
                                       String provider,
                                       final Handler handler,
                                       long timeoutMs,
                                       final LocationCallback cb) {
            if (Build.VERSION.SDK_INT >= 30) {
                final CancellationSignal signal = new CancellationSignal();
                final boolean[] done = new boolean[]{false};
                final Runnable timeout = new Runnable() {
                    @Override
                    public void run() {
                        if (done[0]) {
                            return;
                        }
                        done[0] = true;
                        try {
                            signal.cancel();
                        } catch (Exception ignored) {
                        }
                        cb.onResult(null);
                    }
                };
                try {
                    Executor executor = new Executor() {
                        @Override
                        public void execute(Runnable command) {
                            handler.post(command);
                        }
                    };
                    handler.postDelayed(timeout, timeoutMs);
                    lm.getCurrentLocation(provider, signal, executor, new Consumer<Location>() {
                        @Override
                        public void accept(Location location) {
                            if (done[0]) {
                                return;
                            }
                            done[0] = true;
                            handler.removeCallbacks(timeout);
                            cb.onResult(location);
                        }
                    });
                } catch (Exception ignored) {
                    handler.removeCallbacks(timeout);
                    if (!done[0]) {
                        done[0] = true;
                        cb.onResult(null);
                    }
                }
            }
        }
    }
}
