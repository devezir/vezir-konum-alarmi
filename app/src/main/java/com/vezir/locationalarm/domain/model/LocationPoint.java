package com.vezir.locationalarm.domain.model;

/**
 * Android Location nesnesinden bagimsiz saf Java konum ornegi.
 */
public final class LocationPoint {
    public final double lat;
    public final double lon;
    public final float accuracyM;
    public final float speedMps;
    public final boolean hasSpeed;
    public final long elapsedNanos;
    public final long wallTimeMs;

    public LocationPoint(double lat,
                         double lon,
                         float accuracyM,
                         float speedMps,
                         boolean hasSpeed,
                         long elapsedNanos,
                         long wallTimeMs) {
        this.lat = lat;
        this.lon = lon;
        this.accuracyM = accuracyM;
        this.speedMps = speedMps;
        this.hasSpeed = hasSpeed;
        this.elapsedNanos = elapsedNanos;
        this.wallTimeMs = wallTimeMs;
    }

    public boolean isValidCoordinate() {
        return !Double.isNaN(lat) && !Double.isNaN(lon)
                && lat >= -90.0 && lat <= 90.0
                && lon >= -180.0 && lon <= 180.0;
    }
}
