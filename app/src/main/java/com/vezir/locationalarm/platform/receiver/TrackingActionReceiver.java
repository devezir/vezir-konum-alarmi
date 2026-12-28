package com.vezir.locationalarm.platform.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import com.vezir.locationalarm.platform.service.AlarmPlaybackController;
import com.vezir.locationalarm.platform.service.LocationTrackingService;
import com.vezir.locationalarm.ui.alarm.AlarmRingActivity;

public final class TrackingActionReceiver extends BroadcastReceiver {

    public static final String ACTION_STOP_TRACKING = "com.vezir.locationalarm.action.STOP_TRACKING";
    public static final String ACTION_DISMISS_ALARM = "com.vezir.locationalarm.action.DISMISS_ALARM";
    public static final String ACTION_COMPLETE_TARGET = "com.vezir.locationalarm.action.COMPLETE_TARGET";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        String action = intent.getAction();
        if (ACTION_STOP_TRACKING.equals(action)) {
            AlarmPlaybackController.getInstance(context).stopAll();
            LocationTrackingService.stopTracking(context);
        } else if (ACTION_DISMISS_ALARM.equals(action)) {
            long targetId = intent.getLongExtra(AlarmRingActivity.EXTRA_TARGET_ID, -1L);
            AlarmPlaybackController.getInstance(context).dismissCurrent(false);
            notifyServiceDismiss(context, targetId, false);
        } else if (ACTION_COMPLETE_TARGET.equals(action)) {
            long targetId = intent.getLongExtra(AlarmRingActivity.EXTRA_TARGET_ID, -1L);
            AlarmPlaybackController.getInstance(context).dismissCurrent(true);
            notifyServiceDismiss(context, targetId, true);
        }
    }

    private void notifyServiceDismiss(Context context, long targetId, boolean disable) {
        if (targetId <= 0) {
            return;
        }
        Intent svc = new Intent(context, LocationTrackingService.class);
        svc.setAction(LocationTrackingService.ACTION_ALARM_DISMISSED);
        svc.putExtra(LocationTrackingService.EXTRA_TARGET_ID, targetId);
        svc.putExtra(LocationTrackingService.EXTRA_DISABLE_TARGET, disable);
        try {
            context.startService(svc);
        } catch (Exception ignored) {
        }
    }
}
