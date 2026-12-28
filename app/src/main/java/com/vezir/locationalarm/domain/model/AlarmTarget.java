package com.vezir.locationalarm.domain.model;

/**
 * Kayitli bir konum hedefini ve istege bagli hedef bazli (nullable = genel varsayilan)
 * kural ozellestirmelerini tutar.
 */
public final class AlarmTarget {
    public static final int MIN_RADIUS_M = 100;
    public static final int MAX_RADIUS_M = 2000;
    public static final int RADIUS_STEP_M = 100;
    public static final int MIN_ETA_SEC = 60;
    public static final int MAX_ETA_SEC = 900;

    public long id;
    public String name;
    public String note;
    public double lat;
    public double lon;
    public boolean active;
    public TriggerMode triggerMode;
    public TriggerMetric triggerMetric;
    public int radiusM;
    public int etaTargetSec;
    public PreAlertConfig preAlert;
    public TunnelSafetyConfig tunnelSafety;

    // Nullable override alanlari (null ise AppPrefs genel varsayilani kullanilir)
    public AudioPolicy audioPolicy;
    public Boolean headsetSafetyNetEnabled;
    public Integer headsetSafetyNetSec;
    public Boolean fadeInEnabled;
    public Integer fadeInSec;
    public DismissMode dismissMode;
    public RearmPolicy rearmPolicy;
    public AlarmNotificationType notificationType;
    public String customRingtonePath;

    public long createdAtMs;
    public long updatedAtMs;

    public AlarmTarget() {
        this.name = "";
        this.note = "";
        this.active = true;
        this.triggerMode = TriggerMode.ENTER;
        this.triggerMetric = TriggerMetric.RADIUS;
        this.radiusM = 800;
        this.etaTargetSec = 180;
        this.preAlert = PreAlertConfig.defaultConfig();
        this.tunnelSafety = TunnelSafetyConfig.defaultConfig();
    }

    public static int clampRadius(int radiusM) {
        if (radiusM < MIN_RADIUS_M) {
            return MIN_RADIUS_M;
        }
        if (radiusM > MAX_RADIUS_M) {
            return MAX_RADIUS_M;
        }
        return radiusM;
    }

    public static int clampEtaSec(int etaSec) {
        if (etaSec < MIN_ETA_SEC) {
            return MIN_ETA_SEC;
        }
        if (etaSec > MAX_ETA_SEC) {
            return MAX_ETA_SEC;
        }
        return etaSec;
    }

    public static int clampHeadsetSafetySec(int sec) {
        if (sec < 10) {
            return 10;
        }
        if (sec > 120) {
            return 120;
        }
        return sec;
    }

    public static int clampFadeInSec(int sec) {
        if (sec < 5) {
            return 5;
        }
        if (sec > 60) {
            return 60;
        }
        return sec;
    }

    /**
     * DB, JSON ve UI'dan gelen tum sayisal/enum alanlarini tek noktadan guvenli araliga ceker.
     */
    public void normalize() {
        if (name == null) {
            name = "";
        }
        if (note == null) {
            note = "";
        }
        if (customRingtonePath != null && customRingtonePath.isEmpty()) {
            customRingtonePath = null;
        }
        if (triggerMode == null) {
            triggerMode = TriggerMode.ENTER;
        }
        if (triggerMetric == null) {
            triggerMetric = TriggerMetric.RADIUS;
        }
        radiusM = clampRadius(radiusM);
        etaTargetSec = clampEtaSec(etaTargetSec);
        preAlert = preAlert != null ? preAlert.normalized() : PreAlertConfig.defaultConfig();
        tunnelSafety = tunnelSafety != null ? tunnelSafety.normalized() : TunnelSafetyConfig.defaultConfig();
        if (headsetSafetyNetSec != null) {
            headsetSafetyNetSec = Integer.valueOf(clampHeadsetSafetySec(headsetSafetyNetSec.intValue()));
        }
        if (fadeInSec != null) {
            fadeInSec = Integer.valueOf(clampFadeInSec(fadeInSec.intValue()));
        }
    }
}
