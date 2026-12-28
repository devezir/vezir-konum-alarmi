package com.vezir.locationalarm.platform.widget;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;
import com.vezir.locationalarm.R;
import com.vezir.locationalarm.data.local.AlarmRepositoryImpl;
import com.vezir.locationalarm.domain.model.AlarmTarget;
import com.vezir.locationalarm.platform.compat.LocaleCompat;
import com.vezir.locationalarm.platform.location.AdaptiveLocationEngine;
import com.vezir.locationalarm.platform.service.LocationTrackingService;
import com.vezir.locationalarm.ui.main.MainActivity;

/**
 * Seffaf trampoline Activity: Android 12+ arka plan ForegroundService kisitina
 * takilmadan widget tiklamasiyla takip baslatir veya durdurur.
 */
public final class WidgetActionActivity extends Activity {

    public static final String ACTION_TOGGLE_TRACKING = "com.vezir.locationalarm.widget.TOGGLE_TRACKING";
    public static final String ACTION_TOGGLE_FAVORITE = "com.vezir.locationalarm.widget.TOGGLE_FAVORITE";
    public static final String EXTRA_TARGET_ID = "widget_target_id";

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleCompat.wrapContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        handle(getIntent());
        finish();
    }

    private void handle(Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        AlarmRepositoryImpl repo = new AlarmRepositoryImpl(this);
        String action = intent.getAction();

        if (ACTION_TOGGLE_FAVORITE.equals(action)) {
            long targetId = intent.getLongExtra(EXTRA_TARGET_ID, -1L);
            if (targetId <= 0) {
                openMain();
                return;
            }
            AlarmTarget t = repo.getTargetById(targetId);
            if (t == null) {
                openMain();
                return;
            }
            boolean nextActive = !t.active;
            repo.setTargetActive(t.id, nextActive);
            if (nextActive && !repo.isSessionActive()) {
                if (!AdaptiveLocationEngine.hasAnyLocationPermission(this)) {
                    openMain();
                    return;
                }
                LocationTrackingService.startTracking(this);
            } else if (repo.isSessionActive()) {
                LocationTrackingService.refreshTargets(this);
            }
            BaseLocationWidgetProvider.updateAllWidgets(this);
            return;
        }

        if (ACTION_TOGGLE_TRACKING.equals(action)) {
            if (repo.isSessionActive()) {
                LocationTrackingService.stopTracking(this);
            } else {
                if (repo.getActiveTargets().isEmpty()) {
                    Toast.makeText(this, R.string.main_no_active_target, Toast.LENGTH_SHORT).show();
                    openMain();
                    return;
                }
                if (!AdaptiveLocationEngine.hasAnyLocationPermission(this)) {
                    openMain();
                    return;
                }
                LocationTrackingService.startTracking(this);
            }
            BaseLocationWidgetProvider.updateAllWidgets(this);
        }
    }

    private void openMain() {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(i);
    }
}
