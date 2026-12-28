package com.vezir.locationalarm.domain.model;

public final class TunnelSafetyConfig {
    public static final int MIN_SIGNAL_LOSS_SEC = 60;
    public static final int MAX_SIGNAL_LOSS_SEC = 600;

    public final boolean signalLossEnabled;
    public final int signalLossSec;

    public TunnelSafetyConfig(boolean signalLossEnabled, int signalLossSec) {
        this.signalLossEnabled = signalLossEnabled;
        this.signalLossSec = clampSignalLossSec(signalLossSec);
    }

    public static int clampSignalLossSec(int sec) {
        if (sec < MIN_SIGNAL_LOSS_SEC) {
            return MIN_SIGNAL_LOSS_SEC;
        }
        if (sec > MAX_SIGNAL_LOSS_SEC) {
            return MAX_SIGNAL_LOSS_SEC;
        }
        return sec;
    }

    public TunnelSafetyConfig normalized() {
        return new TunnelSafetyConfig(signalLossEnabled, signalLossSec);
    }

    public static TunnelSafetyConfig defaultConfig() {
        return new TunnelSafetyConfig(false, 300);
    }
}
