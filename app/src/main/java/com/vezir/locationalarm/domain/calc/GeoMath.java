package com.vezir.locationalarm.domain.calc;

import com.vezir.locationalarm.domain.model.LocationPoint;

/**
 * Haversine mesafe, kerteriz ve teleport/sicrama kontrolu.
 */
public final class GeoMath {

    private static final double EARTH_RADIUS_M = 6371008.8;
    public static final double DEFAULT_MAX_SPEED_MPS = 70.0; // ~252 km/h

    private GeoMath() {
    }

    public static double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double rLat1 = Math.toRadians(lat1);
        double rLat2 = Math.toRadians(lat2);
        double sinDLat = Math.sin(dLat / 2.0);
        double sinDLon = Math.sin(dLon / 2.0);
        double a = sinDLat * sinDLat + Math.cos(rLat1) * Math.cos(rLat2) * sinDLon * sinDLon;
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(Math.max(0.0, 1.0 - a)));
        return EARTH_RADIUS_M * c;
    }

    public static double bearingDegrees(double lat1, double lon1, double lat2, double lon2) {
        double rLat1 = Math.toRadians(lat1);
        double rLat2 = Math.toRadians(lat2);
        double dLon = Math.toRadians(lon2 - lon1);
        double y = Math.sin(dLon) * Math.cos(rLat2);
        double x = Math.cos(rLat1) * Math.sin(rLat2)
                - Math.sin(rLat1) * Math.cos(rLat2) * Math.cos(dLon);
        double deg = Math.toDegrees(Math.atan2(y, x));
        return (deg + 360.0) % 360.0;
    }

    public static boolean isTeleport(LocationPoint prev, LocationPoint curr, double maxSpeedMps) {
        if (prev == null || curr == null) {
            return false;
        }
        double dtSec = deltaSeconds(prev, curr);
        if (dtSec <= 0.2) {
            return false;
        }
        double distM = distanceMeters(prev.lat, prev.lon, curr.lat, curr.lon);
        double speed = distM / dtSec;
        return speed > maxSpeedMps;
    }

    public static double deltaSeconds(LocationPoint prev, LocationPoint curr) {
        if (prev == null || curr == null) {
            return 0.0;
        }
        if (prev.elapsedNanos > 0 && curr.elapsedNanos > 0 && curr.elapsedNanos >= prev.elapsedNanos) {
            return (curr.elapsedNanos - prev.elapsedNanos) / 1_000_000_000.0;
        }
        if (curr.wallTimeMs > prev.wallTimeMs) {
            return (curr.wallTimeMs - prev.wallTimeMs) / 1000.0;
        }
        return 0.0;
    }
}
