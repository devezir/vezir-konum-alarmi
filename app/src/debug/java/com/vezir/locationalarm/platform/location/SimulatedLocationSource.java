package com.vezir.locationalarm.platform.location;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import com.vezir.locationalarm.domain.model.LocationPoint;
import com.vezir.locationalarm.domain.repository.LocationSource;
import java.util.List;

/**
 * Yalnizca debug derlemelerinde kullanilabilen deterministik rota oynaticisi.
 * Release APK'ya dahil edilmez.
 */
public final class SimulatedLocationSource implements LocationSource {

    private final List<LocationPoint> route;
    private final long stepIntervalMs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Listener listener;
    private int index;
    private boolean running;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!running || listener == null || index >= route.size()) {
                return;
            }
            LocationPoint raw = route.get(index++);
            LocationPoint live = new LocationPoint(
                    raw.lat,
                    raw.lon,
                    raw.accuracyM,
                    raw.speedMps,
                    raw.hasSpeed,
                    SystemClock.elapsedRealtimeNanos(),
                    System.currentTimeMillis()
            );
            listener.onLocationUpdate(live);
            if (running && index < route.size()) {
                handler.postDelayed(this, stepIntervalMs);
            }
        }
    };

    public SimulatedLocationSource(List<LocationPoint> route, long stepIntervalMs) {
        this.route = route;
        this.stepIntervalMs = Math.max(500L, stepIntervalMs);
    }

    @Override
    public void start(long minIntervalMs, float minDistanceM, boolean highAccuracy, Listener listener) {
        this.listener = listener;
        this.index = 0;
        this.running = true;
        if (listener != null) {
            listener.onProviderStateChanged(true);
        }
        handler.post(ticker);
    }

    @Override
    public void updateParameters(long minIntervalMs, float minDistanceM, boolean highAccuracy) {
    }

    @Override
    public void requestSingleProbe(Listener probeListener) {
        if (probeListener != null && index > 0 && index <= route.size()) {
            LocationPoint raw = route.get(index - 1);
            probeListener.onLocationUpdate(new LocationPoint(
                    raw.lat, raw.lon, raw.accuracyM, raw.speedMps, raw.hasSpeed,
                    SystemClock.elapsedRealtimeNanos(), System.currentTimeMillis()
            ));
        }
    }

    @Override
    public void stop() {
        running = false;
        handler.removeCallbacks(ticker);
        listener = null;
    }
}
