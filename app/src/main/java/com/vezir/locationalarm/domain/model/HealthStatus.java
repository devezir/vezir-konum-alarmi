package com.vezir.locationalarm.domain.model;

public final class HealthStatus {
    /** Hicbir sorun yok. */
    public static final int SEVERITY_OK = 0;
    /** Kritik olmayan, yalnizca uyari seviyesinde sorun var. */
    public static final int SEVERITY_WARN = 1;
    /** En az bir kritik sorun var. */
    public static final int SEVERITY_CRITICAL = 2;

    public final boolean fineLocation;
    public final boolean coarseOnly;
    public final boolean notificationsAllowed;
    public final boolean fullScreenIntentAllowed;
    public final boolean exactAlarmAllowed;
    public final boolean batteryOptIgnored;
    public final boolean locationProviderEnabled;
    public final boolean alarmVolumeZero;
    public final long lastDrillSuccessMs;
    public final String manufacturer;

    public HealthStatus(boolean fineLocation,
                        boolean coarseOnly,
                        boolean notificationsAllowed,
                        boolean fullScreenIntentAllowed,
                        boolean exactAlarmAllowed,
                        boolean batteryOptIgnored,
                        boolean locationProviderEnabled,
                        boolean alarmVolumeZero,
                        long lastDrillSuccessMs,
                        String manufacturer) {
        this.fineLocation = fineLocation;
        this.coarseOnly = coarseOnly;
        this.notificationsAllowed = notificationsAllowed;
        this.fullScreenIntentAllowed = fullScreenIntentAllowed;
        this.exactAlarmAllowed = exactAlarmAllowed;
        this.batteryOptIgnored = batteryOptIgnored;
        this.locationProviderEnabled = locationProviderEnabled;
        this.alarmVolumeZero = alarmVolumeZero;
        this.lastDrillSuccessMs = lastDrillSuccessMs;
        this.manufacturer = manufacturer != null ? manufacturer : "";
    }

    public int locationSeverity() {
        return fineLocation ? SEVERITY_OK : SEVERITY_CRITICAL;
    }

    public int notificationsSeverity() {
        return notificationsAllowed ? SEVERITY_OK : SEVERITY_CRITICAL;
    }

    public int fullScreenIntentSeverity() {
        return fullScreenIntentAllowed ? SEVERITY_OK : SEVERITY_CRITICAL;
    }

    public int exactAlarmSeverity() {
        return exactAlarmAllowed ? SEVERITY_OK : SEVERITY_WARN;
    }

    public int batteryOptSeverity() {
        return batteryOptIgnored ? SEVERITY_OK : SEVERITY_CRITICAL;
    }

    public int locationProviderSeverity() {
        return locationProviderEnabled ? SEVERITY_OK : SEVERITY_CRITICAL;
    }

    public int alarmVolumeSeverity() {
        return !alarmVolumeZero ? SEVERITY_OK : SEVERITY_CRITICAL;
    }

    public int countCriticalIssues() {
        int count = 0;
        if (locationSeverity() == SEVERITY_CRITICAL) count++;
        if (notificationsSeverity() == SEVERITY_CRITICAL) count++;
        if (fullScreenIntentSeverity() == SEVERITY_CRITICAL) count++;
        if (batteryOptSeverity() == SEVERITY_CRITICAL) count++;
        if (locationProviderSeverity() == SEVERITY_CRITICAL) count++;
        if (alarmVolumeSeverity() == SEVERITY_CRITICAL) count++;
        return count;
    }

    public int countWarningIssues() {
        return exactAlarmSeverity() == SEVERITY_WARN ? 1 : 0;
    }

    public int countIssues() {
        return countCriticalIssues() + countWarningIssues();
    }

    public int overallSeverity() {
        if (countCriticalIssues() > 0) {
            return SEVERITY_CRITICAL;
        }
        if (countWarningIssues() > 0) {
            return SEVERITY_WARN;
        }
        return SEVERITY_OK;
    }
}
