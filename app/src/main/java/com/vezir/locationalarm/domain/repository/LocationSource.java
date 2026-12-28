package com.vezir.locationalarm.domain.repository;

import com.vezir.locationalarm.domain.model.LocationPoint;

public interface LocationSource {

    interface Listener {
        void onLocationUpdate(LocationPoint point);
        void onProviderStateChanged(boolean enabled);
        void onGnssStatusChanged(int visibleSatellites, int usedSatellites);
    }

    void start(long minIntervalMs, float minDistanceM, boolean highAccuracy, Listener listener);
    void updateParameters(long minIntervalMs, float minDistanceM, boolean highAccuracy);
    void requestSingleProbe(Listener listener);
    void stop();
}
