package com.vezir.locationalarm.platform.health;

import android.content.Context;
import android.media.AudioManager;
import android.os.Build;
import com.vezir.locationalarm.data.local.AppPrefs;
import com.vezir.locationalarm.domain.model.HealthStatus;
import com.vezir.locationalarm.platform.compat.AlarmCompat;
import com.vezir.locationalarm.platform.compat.BatteryCompat;
import com.vezir.locationalarm.platform.compat.NotificationCompat;
import com.vezir.locationalarm.platform.location.AdaptiveLocationEngine;

/**
 * Tum kritik izin, pil, GPS, alarm sesi ve son tatbikat durumunu tek noktadan denetler.
 */
public final class HealthChecker {

    private final Context context;

    public HealthChecker(Context context) {
        this.context = context.getApplicationContext();
    }

    public HealthStatus check() {
        boolean fine = AdaptiveLocationEngine.hasFineLocationPermission(context);
        boolean coarse = AdaptiveLocationEngine.hasCoarseLocationPermission(context);
        boolean coarseOnly = !fine && coarse;

        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        boolean alarmVolZero = false;
        if (am != null) {
            alarmVolZero = am.getStreamVolume(AudioManager.STREAM_ALARM) <= 0;
        }

        long lastDrill = new AppPrefs(context).getLastDrillSuccessMs();
        return new HealthStatus(
                fine,
                coarseOnly,
                NotificationCompat.areNotificationsAllowed(context),
                NotificationCompat.canUseFullScreenIntent(context),
                AlarmCompat.canScheduleExactAlarms(context),
                BatteryCompat.isIgnoringBatteryOptimizations(context),
                AdaptiveLocationEngine.isAnyProviderEnabled(context),
                alarmVolZero,
                lastDrill,
                Build.MANUFACTURER != null ? Build.MANUFACTURER : ""
        );
    }
}
