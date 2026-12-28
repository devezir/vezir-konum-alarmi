package com.vezir.locationalarm.domain.calc;

/**
 * En yakin aktif hedefin SINIRINA olan etkili mesafeye (|d - R|) ve ETA'ya gore
 * %15 histerezisli adaptif konum ornekleme kademesi belirler.
 */
public final class AdaptivePollingPolicy {

    public enum Tier {
        FAR(60_000L, 200f, false),
        MEDIUM(30_000L, 80f, false),
        NEAR(12_000L, 30f, true),
        CRITICAL(3_000L, 0f, true);

        public final long intervalMs;
        public final float minDistanceM;
        public final boolean highAccuracy;

        Tier(long intervalMs, float minDistanceM, boolean highAccuracy) {
            this.intervalMs = intervalMs;
            this.minDistanceM = minDistanceM;
            this.highAccuracy = highAccuracy;
        }
    }

    private Tier currentTier = Tier.MEDIUM;

    public Tier getCurrentTier() {
        return currentTier;
    }

    public void reset() {
        currentTier = Tier.MEDIUM;
    }

    public Tier selectTier(double minBorderDistM, long minEtaSec, boolean preAlertOrEtaSoon) {
        if (preAlertOrEtaSoon || (minEtaSec >= 0 && minEtaSec <= 360)) {
            currentTier = Tier.CRITICAL;
            return currentTier;
        }
        double d = Math.max(0.0, minBorderDistM);
        switch (currentTier) {
            case CRITICAL:
                if (d > 1725.0) {
                    currentTier = Tier.NEAR;
                }
                break;
            case NEAR:
                if (d < 1500.0) {
                    currentTier = Tier.CRITICAL;
                } else if (d > 5750.0) {
                    currentTier = Tier.MEDIUM;
                }
                break;
            case MEDIUM:
                if (d < 5000.0) {
                    currentTier = d < 1500.0 ? Tier.CRITICAL : Tier.NEAR;
                } else if (d > 17250.0) {
                    currentTier = Tier.FAR;
                }
                break;
            case FAR:
            default:
                if (d < 15000.0) {
                    if (d < 1500.0) {
                        currentTier = Tier.CRITICAL;
                    } else if (d < 5000.0) {
                        currentTier = Tier.NEAR;
                    } else {
                        currentTier = Tier.MEDIUM;
                    }
                }
                break;
        }
        return currentTier;
    }
}
