package com.vezir.locationalarm.domain.model;

public final class TrackingSnapshot {
    public final long targetId;
    public final String targetName;
    public final double distanceM;
    public final double effectiveBorderDistM;
    public final long etaSec;
    public final double radialSpeedMps;
    public final TargetRuntimeState state;
    public final boolean signalLost;
    public final long lastFixAgeSec;

    public TrackingSnapshot(long targetId,
                            String targetName,
                            double distanceM,
                            double effectiveBorderDistM,
                            long etaSec,
                            double radialSpeedMps,
                            TargetRuntimeState state,
                            boolean signalLost,
                            long lastFixAgeSec) {
        this.targetId = targetId;
        this.targetName = targetName != null ? targetName : "";
        this.distanceM = distanceM;
        this.effectiveBorderDistM = effectiveBorderDistM;
        this.etaSec = etaSec;
        this.radialSpeedMps = radialSpeedMps;
        this.state = state != null ? state : TargetRuntimeState.DISARMED;
        this.signalLost = signalLost;
        this.lastFixAgeSec = lastFixAgeSec;
    }
}
