package com.vezir.locationalarm.platform.service;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.PowerManager;
import com.vezir.locationalarm.R;
import com.vezir.locationalarm.data.local.AlarmRepositoryImpl;
import com.vezir.locationalarm.data.local.AppPrefs;
import com.vezir.locationalarm.domain.calc.TrackingSession;
import com.vezir.locationalarm.domain.model.AlarmNotificationType;
import com.vezir.locationalarm.domain.model.AlarmTarget;
import com.vezir.locationalarm.domain.model.AudioPolicy;
import com.vezir.locationalarm.domain.model.DismissMode;
import com.vezir.locationalarm.domain.model.RearmPolicy;
import com.vezir.locationalarm.domain.model.SnoozeMode;
import com.vezir.locationalarm.platform.audio.AudioRouteHelper;
import com.vezir.locationalarm.platform.compat.LocaleCompat;
import com.vezir.locationalarm.platform.compat.NotificationCompat;
import com.vezir.locationalarm.ui.alarm.AlarmRingActivity;

/**
 * Ses, titresim, FIFO alarm kuyrugu, FSI bildirimi ve kilit ekrani alarm ekraninin
 * TEK SAHIBI. AlarmRingActivity acilmasa veya olse bile ses/titresim calismaya devam eder.
 */
public final class AlarmPlaybackController {

    public interface StateListener {
        void onPlaybackChanged(TrackingSession.QueuedAlarm current,
                               int displayIndex,
                               int totalInWave,
                               boolean headsetStage,
                               boolean vibrateOnly,
                               boolean vibrateEnabled,
                               DismissMode dismissMode,
                               int safetyNetSec,
                               SnoozeMode snoozeMode);
    }

    private static AlarmPlaybackController instance;

    private final Context appContext;
    private final AppPrefs prefs;
    private final AlarmRepositoryImpl repo;
    private final AudioRouteHelper audioHelper;
    private final TrackingSession queue = new TrackingSession();

    private PowerManager.WakeLock wakeLock;
    private StateListener listener;
    private boolean currentHeadsetStage;
    private boolean currentVibrateOnly;
    private boolean currentVibrateEnabled = true;
    private boolean currentIsPlaying;

    public static synchronized AlarmPlaybackController getInstance(Context context) {
        if (instance == null) {
            instance = new AlarmPlaybackController(context.getApplicationContext());
        }
        return instance;
    }

    private AlarmPlaybackController(Context appContext) {
        this.appContext = appContext;
        this.prefs = new AppPrefs(appContext);
        this.repo = new AlarmRepositoryImpl(appContext);
        this.audioHelper = new AudioRouteHelper(appContext);
    }

    public void setListener(StateListener listener) {
        this.listener = listener;
        notifyListener();
    }

    public void gentleVibrateOnce() {
        audioHelper.gentleVibrateOnce();
    }

    public synchronized TrackingSession.QueuedAlarm getCurrent() {
        return queue.getCurrent();
    }

    public synchronized int getQueueSize() {
        return queue.getQueueSize();
    }

    public synchronized boolean isPlaying() {
        return currentIsPlaying;
    }

    public synchronized void triggerTarget(long targetId, String title, String reason, boolean isDrill) {
        TrackingSession.QueuedAlarm qa = new TrackingSession.QueuedAlarm(
                targetId, title, reason, isDrill, System.currentTimeMillis());
        boolean added = queue.enqueueTrigger(qa);
        if (!added && currentIsPlaying) {
            return;
        }
        if (queue.getQueueSize() == 1 || !currentIsPlaying) {
            playCurrent();
        } else {
            // Sirada bekleyen alarm sayisini bildirimde guncelle
            updateAlarmNotification(queue.getCurrent());
            notifyListener();
        }
    }

    public synchronized void dismissCurrent(boolean disableTarget) {
        TrackingSession.QueuedAlarm finished = queue.popCurrent();
        stopSoundAndWake();
        if (finished != null) {
            if (finished.isDrill) {
                prefs.setLastDrillSuccessMs(System.currentTimeMillis());
            } else {
                BackupTimerScheduler.cancelSnooze(appContext, finished.targetId);
                AlarmTarget target = repo.getTargetById(finished.targetId);
                RearmPolicy rearm = prefs.resolveRearmPolicy(target);
                if (disableTarget || rearm == RearmPolicy.ONE_SHOT) {
                    repo.setTargetActive(finished.targetId, false);
                    BackupTimerScheduler.cancelBackup(appContext, finished.targetId);
                }
            }
        }
        if (queue.getQueueSize() > 0) {
            playCurrent();
        } else {
            NotificationCompat.cancel(appContext, NotificationCompat.NOTIF_ID_ALARM);
            notifyListener();
        }
    }

    public synchronized void snoozeCurrent(int minutes) {
        TrackingSession.QueuedAlarm current = queue.getCurrent();
        SnoozeMode mode = prefs.getSnoozeMode();
        if (current == null || current.isDrill || mode == SnoozeMode.OFF) {
            // Erteleme kapaliyken veya tatbikatta yok sayilir; alarm calmayi surdurur.
            return;
        }
        queue.popCurrent();
        stopSoundAndWake();
        boolean onApproach = mode == SnoozeMode.ON_APPROACH;
        if (onApproach) {
            BackupTimerScheduler.cancelSnooze(appContext, current.targetId);
        } else {
            long sessionId = repo.getSessionId();
            BackupTimerScheduler.scheduleSnooze(appContext, current.targetId, sessionId, Math.max(1, minutes));
        }
        LocationTrackingService.notifyAlarmSnoozed(appContext, current.targetId, onApproach);
        if (queue.getQueueSize() > 0) {
            playCurrent();
        } else {
            NotificationCompat.cancel(appContext, NotificationCompat.NOTIF_ID_ALARM);
            notifyListener();
        }
    }

    public synchronized void stopAll() {
        queue.clear();
        stopSoundAndWake();
        NotificationCompat.cancel(appContext, NotificationCompat.NOTIF_ID_ALARM);
        notifyListener();
    }

    public DismissMode getCurrentDismissMode() {
        TrackingSession.QueuedAlarm current = queue.getCurrent();
        if (current == null || current.isDrill) {
            return DismissMode.TAP;
        }
        AlarmTarget target = repo.getTargetById(current.targetId);
        return prefs.resolveDismissMode(target);
    }

    public synchronized SnoozeMode getCurrentSnoozeMode() {
        TrackingSession.QueuedAlarm current = queue.getCurrent();
        if (current == null || current.isDrill) {
            return SnoozeMode.OFF;
        }
        return prefs.getSnoozeMode();
    }

    public int getCurrentSafetyNetSec() {
        TrackingSession.QueuedAlarm current = queue.getCurrent();
        if (current == null || current.isDrill) {
            return 0;
        }
        AlarmTarget target = repo.getTargetById(current.targetId);
        return prefs.resolveHeadsetSafetyEnabled(target) ? prefs.resolveHeadsetSafetySec(target) : 0;
    }

    private void playCurrent() {
        TrackingSession.QueuedAlarm current = queue.getCurrent();
        if (current == null) {
            return;
        }
        acquireShortWakeLock();
        currentIsPlaying = true;

        AlarmTarget target = current.isDrill ? null : repo.getTargetById(current.targetId);
        AlarmNotificationType notifType = current.isDrill
                ? AlarmNotificationType.SOUND_AND_VIBRATE
                : prefs.resolveNotificationType(target);
        AudioPolicy audioPolicy = current.isDrill
                ? AudioPolicy.SPEAKER_AND_VIBRATE
                : prefs.resolveAudioPolicy(target);
        boolean vibrateEnabled = notifType != AlarmNotificationType.SOUND_ONLY;
        if (notifType == AlarmNotificationType.VIBRATE_ONLY) {
            audioPolicy = AudioPolicy.VIBRATE_ONLY;
            vibrateEnabled = true;
        } else if (notifType == AlarmNotificationType.SOUND_ONLY
                && audioPolicy == AudioPolicy.VIBRATE_ONLY) {
            // Bildirim turu "Sadece ses" seciliyse ses politikasinin vibrate-only degeri sesi kapatamaz.
            audioPolicy = AudioPolicy.SPEAKER_AND_VIBRATE;
        }
        currentVibrateEnabled = vibrateEnabled;
        boolean safetyEnabled = !current.isDrill && prefs.resolveHeadsetSafetyEnabled(target);
        int safetySec = prefs.resolveHeadsetSafetySec(target);
        boolean fadeIn = !current.isDrill && prefs.resolveFadeInEnabled(target);
        int fadeSec = prefs.resolveFadeInSec(target);
        String customRing = target != null ? target.customRingtonePath : null;

        audioHelper.startAlarm(audioPolicy, vibrateEnabled, safetyEnabled, safetySec, fadeIn, fadeSec, customRing,
                new AudioRouteHelper.StageListener() {
                    @Override
                    public void onStageChanged(boolean headsetStage, boolean speakerStage, boolean vibrateOnly) {
                        currentHeadsetStage = headsetStage;
                        currentVibrateOnly = vibrateOnly;
                        notifyListener();
                    }
                });

        updateAlarmNotification(current);
        launchRingActivity(current);
        notifyListener();
    }

    private void updateAlarmNotification(TrackingSession.QueuedAlarm current) {
        if (current == null) {
            return;
        }
        Context ctx = LocaleCompat.wrapContext(appContext);
        String title = current.title != null && !current.title.isEmpty()
                ? current.title
                : ctx.getString(R.string.alarm_default_title);
        String message = current.reason != null ? current.reason : "";
        int queuedMore = Math.max(0, queue.getQueueSize() - 1);

        Notification n = NotificationCompat.buildAlarmNotification(
                ctx, title, message, current.targetId, current.isDrill, queuedMore);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.notify(NotificationCompat.NOTIF_ID_ALARM, n);
        }
    }

    private void launchRingActivity(TrackingSession.QueuedAlarm current) {
        Intent i = new Intent(appContext, AlarmRingActivity.class);
        i.putExtra(AlarmRingActivity.EXTRA_TARGET_ID, current.targetId);
        i.putExtra(AlarmRingActivity.EXTRA_TITLE, current.title);
        i.putExtra(AlarmRingActivity.EXTRA_MESSAGE, current.reason);
        i.putExtra(AlarmRingActivity.EXTRA_IS_DRILL, current.isDrill);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try {
            appContext.startActivity(i);
        } catch (Exception ignored) {
            // FSI bildirimi zaten gosteriliyor; ses serviste calismaya devam ediyor
        }
    }

    private void stopSoundAndWake() {
        currentIsPlaying = false;
        currentHeadsetStage = false;
        currentVibrateOnly = false;
        currentVibrateEnabled = true;
        audioHelper.stop();
        releaseWakeLock();
    }

    private void acquireShortWakeLock() {
        try {
            PowerManager pm = (PowerManager) appContext.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                releaseWakeLock();
                wakeLock = pm.newWakeLock(
                        PowerManager.PARTIAL_WAKE_LOCK,
                        "vezir:alarm_trigger");
                wakeLock.acquire(15_000L);
            }
        } catch (Exception ignored) {
        }
    }

    private void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) {
            try {
                wakeLock.release();
            } catch (Exception ignored) {
            }
        }
        wakeLock = null;
    }

    private void notifyListener() {
        if (listener != null) {
            listener.onPlaybackChanged(
                    queue.getCurrent(),
                    queue.getCurrentDisplayIndex(),
                    queue.getTotalInCurrentWave(),
                    currentHeadsetStage,
                    currentVibrateOnly,
                    currentVibrateEnabled,
                    getCurrentDismissMode(),
                    getCurrentSafetyNetSec(),
                    getCurrentSnoozeMode()
            );
        }
    }
}
