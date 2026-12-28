package com.vezir.locationalarm.domain.calc;

/**
 * Radyal yaklasma hizi ve zaman-tabanli EMA ile yaya + transit uyumlu ETA hesaplayicisi.
 * Teget gecislerde yanlis pozitif uretmez; ornekleme araligi degisse de tutarli davranir.
 */
public final class EtaEstimator {

    public static final double MIN_APPROACH_SPEED_MPS = 0.5;
    private static final double DEFAULT_TAU_SEC = 9.0;
    public static final double MAX_ETA_FLOOR_RADIUS_M = 300.0;
    public static final double MAX_ETA_CEIL_RADIUS_M = 5000.0;

    private final double tauSec;
    private boolean initialized;
    private double lastDistanceM;
    private long lastElapsedMs;
    private double radialSpeedEmaMps;

    public EtaEstimator() {
        this(DEFAULT_TAU_SEC);
    }

    public EtaEstimator(double tauSec) {
        this.tauSec = Math.max(2.0, tauSec);
    }

    public void reset() {
        initialized = false;
        lastDistanceM = 0.0;
        lastElapsedMs = 0L;
        radialSpeedEmaMps = 0.0;
    }

    public Result update(double distanceM, long elapsedMs, int userRadiusM) {
        if (!initialized) {
            initialized = true;
            lastDistanceM = distanceM;
            lastElapsedMs = elapsedMs;
            radialSpeedEmaMps = 0.0;
            return new Result(0.0, -1L, false, floorRadius(userRadiusM), ceilRadius(userRadiusM));
        }

        double dtSec = (elapsedMs - lastElapsedMs) / 1000.0;
        if (dtSec >= 0.5) {
            double instantRadial = (lastDistanceM - distanceM) / dtSec;
            // Aşırı tek adımlı hız sıçramasını kırp (80 m/s üstü gerçek dışı)
            if (instantRadial > 80.0) {
                instantRadial = 80.0;
            } else if (instantRadial < -80.0) {
                instantRadial = -80.0;
            }
            double alpha = 1.0 - Math.exp(-dtSec / tauSec);
            radialSpeedEmaMps = alpha * instantRadial + (1.0 - alpha) * radialSpeedEmaMps;
            lastDistanceM = distanceM;
            lastElapsedMs = elapsedMs;
        }

        double floorR = floorRadius(userRadiusM);
        double ceilR = ceilRadius(userRadiusM);
        boolean approaching = radialSpeedEmaMps >= MIN_APPROACH_SPEED_MPS;
        long etaSec = -1L;
        if (approaching) {
            double remaining = Math.max(0.0, distanceM - floorR);
            etaSec = Math.round(remaining / radialSpeedEmaMps);
        }
        return new Result(radialSpeedEmaMps, etaSec, approaching, floorR, ceilR);
    }

    public static double floorRadius(int userRadiusM) {
        return Math.min(Math.max(100.0, userRadiusM), MAX_ETA_FLOOR_RADIUS_M);
    }

    public static double ceilRadius(int userRadiusM) {
        return Math.min(Math.max(floorRadius(userRadiusM), userRadiusM), MAX_ETA_CEIL_RADIUS_M);
    }

    public static final class Result {
        public final double radialSpeedMps;
        public final long etaSec;
        public final boolean approaching;
        public final double floorRadiusM;
        public final double ceilRadiusM;

        public Result(double radialSpeedMps,
                      long etaSec,
                      boolean approaching,
                      double floorRadiusM,
                      double ceilRadiusM) {
            this.radialSpeedMps = radialSpeedMps;
            this.etaSec = etaSec;
            this.approaching = approaching;
            this.floorRadiusM = floorRadiusM;
            this.ceilRadiusM = ceilRadiusM;
        }
    }
}
