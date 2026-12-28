package com.vezir.locationalarm.platform.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import com.vezir.locationalarm.R;
import com.vezir.locationalarm.data.local.AlarmRepositoryImpl;
import com.vezir.locationalarm.domain.calc.TrackingSession;
import com.vezir.locationalarm.domain.model.AlarmTarget;
import com.vezir.locationalarm.platform.compat.LocaleCompat;
import com.vezir.locationalarm.platform.service.AlarmPlaybackController;

/**
 * Erteleme (snooze) ve 10/30/60 sn test tatbikatini karsilar.
 * Eski surumlerden kalan ACTION_BACKUP_FIRED yayinlari yok sayilir.
 */
public final class BackupTimerReceiver extends BroadcastReceiver {

    public static final String ACTION_DRILL_FIRED = "com.vezir.locationalarm.action.DRILL_FIRED";
    public static final String ACTION_BACKUP_FIRED = "com.vezir.locationalarm.action.BACKUP_FIRED";
    public static final String ACTION_SNOOZE_FIRED = "com.vezir.locationalarm.action.SNOOZE_FIRED";
    public static final String EXTRA_TARGET_ID = "target_id";
    public static final String EXTRA_SESSION_ID = "session_id";

    @Override
    public void onReceive(Context rawContext, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        Context ctx = LocaleCompat.wrapContext(rawContext);
        String action = intent.getAction();
        AlarmPlaybackController controller = AlarmPlaybackController.getInstance(rawContext);

        if (ACTION_DRILL_FIRED.equals(action)) {
            controller.triggerTarget(
                    TrackingSession.DRILL_TARGET_ID,
                    ctx.getString(R.string.alarm_drill_title),
                    ctx.getString(R.string.alarm_drill_msg),
                    true);
            return;
        }
        if (ACTION_BACKUP_FIRED.equals(action)) {
            return; // Sure yedegi kaldirildi; eski zamanlanmis alarmlari yok say.
        }
        if (!ACTION_SNOOZE_FIRED.equals(action)) {
            return;
        }

        long targetId = intent.getLongExtra(EXTRA_TARGET_ID, -1L);
        long sessionId = intent.getLongExtra(EXTRA_SESSION_ID, 0L);
        AlarmRepositoryImpl repo = new AlarmRepositoryImpl(rawContext);
        if (!repo.isSessionActive() || (sessionId != 0L && repo.getSessionId() != sessionId)) {
            return; // Eski / iptal edilmis oturum alarmi
        }
        AlarmTarget target = repo.getTargetById(targetId);
        if (target == null || !target.active) {
            return;
        }
        String reason = ctx.getString(R.string.alarm_snooze_reason);
        controller.triggerTarget(target.id, target.name, reason, false);
    }
}
