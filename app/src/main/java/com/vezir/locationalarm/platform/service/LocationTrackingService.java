package com.vezir.locationalarm.platform.service;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import com.vezir.locationalarm.R;
import com.vezir.locationalarm.data.local.AlarmRepositoryImpl;
import com.vezir.locationalarm.data.local.AppPrefs;
import com.vezir.locationalarm.data.local.RingtoneStore;
import com.vezir.locationalarm.domain.calc.AdaptivePollingPolicy;
import com.vezir.locationalarm.domain.calc.AlarmEvaluator;
import com.vezir.locationalarm.domain.calc.Clock;
import com.vezir.locationalarm.domain.calc.DiagnosticRingBuffer;
import com.vezir.locationalarm.domain.model.AlarmTarget;
import com.vezir.locationalarm.domain.model.LocationPoint;
import com.vezir.locationalarm.domain.model.PreAlertStyle;
import com.vezir.locationalarm.domain.model.TargetRuntimeState;
import com.vezir.locationalarm.domain.model.TrackingSnapshot;

import com.vezir.locationalarm.domain.repository.LocationSource;
import com.vezir.locationalarm.platform.compat.LocaleCompat;
import com.vezir.locationalarm.platform.compat.NotificationCompat;
import com.vezir.locationalarm.platform.location.AdaptiveLocationEngine;
import com.vezir.locationalarm.ui.common.FormatHelper;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Aktif yolculuk konum takip servisi (ForegroundService - location).
 * Tum alarm sesi ve kuyruk mantigi AlarmPlaybackController'da yasar.
 */
public final class LocationTrackingService extends Service {

    public static final String ACTION_START = "com.vezir.locationalarm.action.START";
    public static final String ACTION_STOP = "com.vezir.locationalarm.action.STOP";
    public static final String ACTION_REFRESH_TARGETS = "com.vezir.locationalarm.action.REFRESH_TARGETS";
    public static final String ACTION_ALARM_DISMISSED = "com.vezir.locationalarm.action.ALARM_DISMISSED";
    public static final String ACTION_ALARM_SNOOZED = "com.vezir.locationalarm.action.ALARM_SNOOZED";
    public static final String EXTRA_TARGET_ID = "target_id";
    public static final String EXTRA_DISABLE_TARGET = "disable_target";
    public static final String EXTRA_ON_APPROACH = "on_approach";

    public interface TrackingListener {
        void onTrackingStateChanged(boolean running, List<TrackingSnapshot> snapshots, int visibleSats, int usedSats);
    }

    public final class LocalBinder extends Binder {
        public LocationTrackingService getService() {
            return LocationTrackingService.this;
        }
    }

    private static final DiagnosticRingBuffer SHARED_DIAG = new DiagnosticRingBuffer();

    private final LocalBinder binder = new LocalBinder();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AdaptivePollingPolicy pollingPolicy = new AdaptivePollingPolicy();
    private final Map<Long, AlarmEvaluator> evaluators = new HashMap<Long, AlarmEvaluator>();

    private final Clock systemClock = new Clock() {
        @Override
        public long wallTimeMs() {
            return System.currentTimeMillis();
        }

        @Override
        public long elapsedMs() {
            return SystemClock.elapsedRealtime();
        }

        @Override
        public long elapsedNanos() {
            return SystemClock.elapsedRealtimeNanos();
        }
    };

    private AlarmRepositoryImpl repo;
    private AdaptiveLocationEngine locationEngine;
    private AlarmPlaybackController playbackController;
    private TrackingListener uiListener;
    private boolean running;
    private long sessionId;
    private long lastFixElapsedMs;
    private long lastWidgetPushElapsedMs;
    private boolean tunnelAlertShown;
    private boolean probeSentForWindow;
    private int visibleSatellites;
    private int usedSatellites;

    private final LocationSource.Listener locListener = new LocationSource.Listener() {
        @Override
        public void onLocationUpdate(LocationPoint point) {
            handleLocation(point);
        }

        @Override
        public void onProviderStateChanged(boolean enabled) {
            SHARED_DIAG.record(systemClock.wallTimeMs(), 0,
                    enabled ? "PROVIDER_ON" : "PROVIDER_OFF", "");
        }

        @Override
        public void onGnssStatusChanged(int visible, int used) {
            visibleSatellites = visible;
            usedSatellites = used;
            notifyUi();
        }
    };

    private final Runnable watchdogTask = new Runnable() {
        @Override
        public void run() {
            if (!running) {
                return;
            }
            checkTunnelWatchdog();
            handler.postDelayed(this, 15_000L);
        }
    };

    public static DiagnosticRingBuffer getSharedDiagnostics() {
        return SHARED_DIAG;
    }

    public static void startTracking(Context context) {
        Intent i = new Intent(context, LocationTrackingService.class);
        i.setAction(ACTION_START);
        if (Build.VERSION.SDK_INT >= 26) {
            Api26Impl.startFgService(context, i);
        } else {
            context.startService(i);
        }
    }

    public static void stopTracking(Context context) {
        Intent i = new Intent(context, LocationTrackingService.class);
        i.setAction(ACTION_STOP);
        context.startService(i);
    }

    public static void refreshTargets(Context context) {
        Intent i = new Intent(context, LocationTrackingService.class);
        i.setAction(ACTION_REFRESH_TARGETS);
        try {
            context.startService(i);
        } catch (Exception ignored) {
        }
    }

    /** AlarmPlaybackController tarafindan erteleme (snooze) durumunu servise bildirir. */
    public static void notifyAlarmSnoozed(Context context, long targetId, boolean onApproach) {
        Intent i = new Intent(context, LocationTrackingService.class);
        i.setAction(ACTION_ALARM_SNOOZED);
        i.putExtra(EXTRA_TARGET_ID, targetId);
        i.putExtra(EXTRA_ON_APPROACH, onApproach);
        try {
            context.startService(i);
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        repo = new AlarmRepositoryImpl(this);
        locationEngine = new AdaptiveLocationEngine(this);
        playbackController = AlarmPlaybackController.getInstance(this);
        NotificationCompat.ensureChannels(this);
        RingtoneStore.cleanupOrphans(this, repo.getAllTargets());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_STOP.equals(action)) {
            stopEverything();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_ALARM_DISMISSED.equals(action)) {
            long targetId = intent.getLongExtra(EXTRA_TARGET_ID, -1L);
            boolean disabled = intent.getBooleanExtra(EXTRA_DISABLE_TARGET, false);
            onExternalAlarmDismissed(targetId, disabled);
            return running ? START_STICKY : START_NOT_STICKY;
        }
        if (ACTION_ALARM_SNOOZED.equals(action)) {
            long targetId = intent.getLongExtra(EXTRA_TARGET_ID, -1L);
            boolean onApproach = intent.getBooleanExtra(EXTRA_ON_APPROACH, false);
            AlarmEvaluator eval = evaluators.get(targetId);
            if (eval != null) {
                eval.markSnoozed(onApproach);
                notifyUi();
            }
            return running ? START_STICKY : START_NOT_STICKY;
        }
        if (ACTION_REFRESH_TARGETS.equals(action)) {
            if (running) {
                reloadActiveTargets();
                updateTrackingNotification();
                notifyUi();
            }
            return running ? START_STICKY : START_NOT_STICKY;
        }

        // START veya surec olumu sonrasi START_STICKY kurtarma
        if (action == null && !repo.isSessionActive()) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (!AdaptiveLocationEngine.hasAnyLocationPermission(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        startForegroundSafely();
        if (!running) {
            running = true;
            sessionId = System.currentTimeMillis();
            repo.markSessionStarted(sessionId);
            lastFixElapsedMs = SystemClock.elapsedRealtime();
            tunnelAlertShown = false;
            probeSentForWindow = false;
            pollingPolicy.reset();
            reloadActiveTargets();

            if (evaluators.isEmpty()) {
                stopEverything();
                stopSelf();
                return START_NOT_STICKY;
            }

            AdaptivePollingPolicy.Tier initTier = pollingPolicy.getCurrentTier();
            locationEngine.start(initTier.intervalMs, initTier.minDistanceM, initTier.highAccuracy, locListener);
            handler.postDelayed(watchdogTask, 15_000L);
            SHARED_DIAG.record(systemClock.wallTimeMs(), 0, "SERVICE_START", "targets=" + evaluators.size());
        } else {
            reloadActiveTargets();
        }
        updateTrackingNotification();
        pushWidgets(false);
        notifyUi();
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(watchdogTask);
        if (locationEngine != null) {
            locationEngine.stop();
        }
        super.onDestroy();
    }

    public void setTrackingListener(TrackingListener listener) {
        this.uiListener = listener;
        notifyUi();
    }

    public boolean isTrackingRunning() {
        return running;
    }

    public List<TrackingSnapshot> getSnapshots() {
        List<TrackingSnapshot> list = new ArrayList<TrackingSnapshot>(evaluators.size());
        for (AlarmEvaluator eval : evaluators.values()) {
            list.add(eval.buildSnapshot());
        }
        return list;
    }

    private void reloadActiveTargets() {
        List<AlarmTarget> active = repo.getActiveTargets();
        Map<Long, AlarmTarget> activeMap = new HashMap<Long, AlarmTarget>();
        for (int i = 0; i < active.size(); i++) {
            activeMap.put(active.get(i).id, active.get(i));
        }

        // Artik aktif olmayanlari kaldir
        List<Long> toRemove = new ArrayList<Long>();
        for (Long id : evaluators.keySet()) {
            if (!activeMap.containsKey(id)) {
                toRemove.add(id);
                BackupTimerScheduler.cancelBackup(this, id);
                BackupTimerScheduler.cancelSnooze(this, id);
                NotificationCompat.cancel(this, NotificationCompat.preAlertNotifId(id));
            }
        }
        for (int i = 0; i < toRemove.size(); i++) {
            evaluators.remove(toRemove.get(i));
        }

        for (int i = 0; i < active.size(); i++) {
            AlarmTarget t = active.get(i);
            // Eski surumlerden kalan sure yedegi alarmlarini temizle.
            BackupTimerScheduler.cancelBackup(this, t.id);
            AlarmEvaluator existing = evaluators.get(t.id);
            if (existing != null) {
                // Takip sirasinda kural/hedef degisti: mevcut evaluator'u canli guncelle.
                existing.updateTarget(t);
            } else {
                AlarmEvaluator eval = new AlarmEvaluator(t, systemClock, SHARED_DIAG);
                // Ilk fix canli gelene kadar silah kurma; eski pili/gecmis konum kullanilmaz.
                eval.arm(null);
                evaluators.put(t.id, eval);
            }
        }
    }

    private void handleLocation(LocationPoint point) {
        if (point == null) {
            // Tek seferlik probe zaman asimi / basarisizlik: sonraki watchdog turunda yeniden dene.
            probeSentForWindow = false;
            SHARED_DIAG.record(systemClock.wallTimeMs(), 0, "PROBE_FAILED", "");
            return;
        }
        boolean usableFix = false;
        if (point.isValidCoordinate()) {
            for (AlarmEvaluator eval : evaluators.values()) {
                if (eval.isFixUsable(point)) {
                    usableFix = true;
                    break;
                }
            }
        }
        if (usableFix) {
            lastFixElapsedMs = SystemClock.elapsedRealtime();
            tunnelAlertShown = false;
            probeSentForWindow = false;
            NotificationCompat.cancel(this, NotificationCompat.NOTIF_ID_TUNNEL);
            for (AlarmEvaluator eval : evaluators.values()) {
                eval.setSignalLost(false);
            }
        }

        AppPrefs prefs = new AppPrefs(this);
        double minBorderDist = Double.MAX_VALUE;
        long minEta = Long.MAX_VALUE;
        boolean preAlertSoon = false;
        Context ctx = LocaleCompat.wrapContext(this);

        for (AlarmEvaluator eval : evaluators.values()) {
            AlarmEvaluator.EvaluationResult res = eval.onLocation(point);
            TrackingSnapshot snap = res.snapshot;
            if (snap.effectiveBorderDistM >= 0.0 && snap.effectiveBorderDistM < minBorderDist) {
                minBorderDist = snap.effectiveBorderDistM;
            }
            if (snap.etaSec >= 0L && snap.etaSec < minEta) {
                minEta = snap.etaSec;
            }
            if (snap.state == TargetRuntimeState.PRE_ALERTED
                    || snap.state == TargetRuntimeState.CONFIRMING_ENTER
                    || snap.state == TargetRuntimeState.CONFIRMING_EXIT) {
                preAlertSoon = true;
            }

            if (res.action == AlarmEvaluator.Action.PRE_ALERT) {
                handlePreAlert(ctx, eval.getTarget(), snap);
            } else if (res.action == AlarmEvaluator.Action.TRIGGER) {
                BackupTimerScheduler.cancelBackup(this, eval.getTarget().id);
                NotificationCompat.cancel(this, NotificationCompat.preAlertNotifId(eval.getTarget().id));
                String msg = snap.distanceM >= 0
                        ? ctx.getString(R.string.main_distance_format,
                                FormatHelper.formatDistance(ctx, snap.distanceM, prefs.getUnitSystem()))
                        : "";
                playbackController.triggerTarget(eval.getTarget().id, eval.getTarget().name, msg, false);
            } else if (snap.state == TargetRuntimeState.ARMED_OUTSIDE
                    || snap.state == TargetRuntimeState.ARMED_INSIDE
                    || snap.state == TargetRuntimeState.COOLDOWN_REARM
                    || snap.state == TargetRuntimeState.DISARMED) {
                NotificationCompat.cancel(this, NotificationCompat.preAlertNotifId(eval.getTarget().id));
            }
        }

        if (minBorderDist < Double.MAX_VALUE) {
            AdaptivePollingPolicy.Tier next = pollingPolicy.selectTier(
                    minBorderDist,
                    minEta == Long.MAX_VALUE ? -1L : minEta,
                    preAlertSoon);
            locationEngine.updateParameters(next.intervalMs, next.minDistanceM, next.highAccuracy);
        }

        updateTrackingNotification();
        pushWidgets(false);
        notifyUi();
    }

    private void handlePreAlert(Context ctx, AlarmTarget target, TrackingSnapshot snap) {
        String distText = FormatHelper.formatDistance(
                ctx, snap.distanceM, new AppPrefs(this).getUnitSystem());
        PreAlertStyle style = target.preAlert != null && target.preAlert.style != null
                ? target.preAlert.style
                : PreAlertStyle.GENTLE_VIBRATE;
        if (style == PreAlertStyle.GENTLE_VIBRATE) {
            // Titresimi controller yapar; kanal sessiz kalir (cift titresim olmaz).
            playbackController.gentleVibrateOnce();
        }
        NotificationCompat.showPreAlert(
                ctx,
                NotificationCompat.preAlertNotifId(target.id),
                ctx.getString(R.string.notif_pre_alert_title, target.name),
                ctx.getString(R.string.notif_pre_alert_body, distText),
                style);
    }

    private void checkTunnelWatchdog() {
        long silentSec = Math.max(0L, (SystemClock.elapsedRealtime() - lastFixElapsedMs) / 1000L);
        int shortestThresholdSec = Integer.MAX_VALUE;
        boolean anySignalLossEnabled = false;

        for (AlarmEvaluator eval : evaluators.values()) {
            AlarmTarget t = eval.getTarget();
            if (t.tunnelSafety != null && t.tunnelSafety.signalLossEnabled) {
                anySignalLossEnabled = true;
                shortestThresholdSec = Math.min(shortestThresholdSec, t.tunnelSafety.signalLossSec);
            }
        }

        if (!anySignalLossEnabled) {
            return;
        }
        // Watchdog dolmaya 30 sn kala minDistance=0 probe ile hareketsizlik / tunel ayrimi yap
        if (!probeSentForWindow && silentSec >= Math.max(30, shortestThresholdSec - 30)) {
            probeSentForWindow = true;
            locationEngine.requestSingleProbe(locListener);
            SHARED_DIAG.record(systemClock.wallTimeMs(), 0, "TUNNEL_PROBE", "silentSec=" + silentSec);
        }
        if (silentSec >= shortestThresholdSec) {
            boolean changed = false;
            // Yalnizca sinyal kaybi uyarisi acik VE kendi esigi dolan hedefler isaretlenir.
            for (AlarmEvaluator eval : evaluators.values()) {
                AlarmTarget t = eval.getTarget();
                if (t.tunnelSafety != null
                        && t.tunnelSafety.signalLossEnabled
                        && silentSec >= t.tunnelSafety.signalLossSec
                        && !eval.isSignalLost()) {
                    eval.setSignalLost(true);
                    changed = true;
                }
            }
            if (!tunnelAlertShown) {
                tunnelAlertShown = true;
                Context ctx = LocaleCompat.wrapContext(this);
                NotificationCompat.showSimpleAlert(
                        ctx,
                        NotificationCompat.CHANNEL_TUNNEL,
                        NotificationCompat.NOTIF_ID_TUNNEL,
                        ctx.getString(R.string.notif_tunnel_title),
                        ctx.getString(R.string.notif_tunnel_body));
                changed = true;
            }
            if (changed) {
                notifyUi();
            }
        }
    }

    private void onExternalAlarmDismissed(long targetId, boolean disabled) {
        AlarmEvaluator eval = evaluators.get(targetId);
        if (eval != null) {
            NotificationCompat.cancel(this, NotificationCompat.preAlertNotifId(targetId));
            if (disabled) {
                eval.disarm();
                evaluators.remove(targetId);
            } else {
                com.vezir.locationalarm.data.local.AppPrefs prefs =
                        new com.vezir.locationalarm.data.local.AppPrefs(this);
                eval.onDismissed(prefs.resolveRearmPolicy(eval.getTarget()));
                if (eval.getState() == TargetRuntimeState.DISARMED) {
                    evaluators.remove(targetId);
                }
            }
        }
        if (evaluators.isEmpty()) {
            stopEverything();
            stopSelf();
        } else {
            updateTrackingNotification();
            notifyUi();
        }
    }

    private void stopEverything() {
        running = false;
        handler.removeCallbacks(watchdogTask);
        locationEngine.stop();
        for (Long id : evaluators.keySet()) {
            BackupTimerScheduler.cancelBackup(this, id);
            BackupTimerScheduler.cancelSnooze(this, id);
            NotificationCompat.cancel(this, NotificationCompat.preAlertNotifId(id));
        }
        evaluators.clear();
        repo.markSessionStopped();
        repo.setSessionValue(com.vezir.locationalarm.platform.widget.ActiveStatusWidgetProvider.SESS_NEAREST_TEXT, "");
        NotificationCompat.cancel(this, NotificationCompat.NOTIF_ID_TRACKING);
        NotificationCompat.cancel(this, NotificationCompat.NOTIF_ID_TUNNEL);
        SHARED_DIAG.record(systemClock.wallTimeMs(), 0, "SERVICE_STOP", "");
        pushWidgets(true);
        notifyUi();
        stopForeground(true);
    }

    private void startForegroundSafely() {
        Context ctx = LocaleCompat.wrapContext(this);
        Notification n = NotificationCompat.buildTrackingNotification(
                ctx,
                ctx.getString(R.string.notif_tracking_title, Math.max(1, repo.getActiveTargets().size())),
                ctx.getString(R.string.notif_tracking_waiting));
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                Api29Impl.startFgLocation(this, NotificationCompat.NOTIF_ID_TRACKING, n);
            } else {
                startForeground(NotificationCompat.NOTIF_ID_TRACKING, n);
            }
        } catch (Exception e) {
            SHARED_DIAG.record(systemClock.wallTimeMs(), 0, "FGS_START_ERR", e.getClass().getSimpleName());
        }
    }

    private void updateTrackingNotification() {
        if (!running) {
            return;
        }
        Context ctx = LocaleCompat.wrapContext(this);
        TrackingSnapshot nearest = null;
        for (AlarmEvaluator eval : evaluators.values()) {
            TrackingSnapshot s = eval.buildSnapshot();
            if (s.distanceM >= 0 && (nearest == null || s.distanceM < nearest.distanceM)) {
                nearest = s;
            }
        }
        String title = ctx.getString(R.string.notif_tracking_title, evaluators.size());
        String body;
        if (nearest != null) {
            String dist = FormatHelper.formatDistance(
                    ctx, nearest.distanceM, new com.vezir.locationalarm.data.local.AppPrefs(this).getUnitSystem());
            body = ctx.getString(R.string.notif_tracking_nearest, nearest.targetName, dist);
            repo.setSessionValue(
                    com.vezir.locationalarm.platform.widget.ActiveStatusWidgetProvider.SESS_NEAREST_TEXT, body);
        } else {
            body = ctx.getString(R.string.notif_tracking_waiting);
        }
        Notification n = NotificationCompat.buildTrackingNotification(ctx, title, body);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.notify(NotificationCompat.NOTIF_ID_TRACKING, n);
        }
    }

    private void pushWidgets(boolean force) {
        long now = SystemClock.elapsedRealtime();
        if (!force && (now - lastWidgetPushElapsedMs) < 15_000L) {
            return;
        }
        lastWidgetPushElapsedMs = now;
        com.vezir.locationalarm.platform.widget.BaseLocationWidgetProvider.updateAllWidgets(this);
    }

    private void notifyUi() {
        if (uiListener != null) {
            uiListener.onTrackingStateChanged(running, getSnapshots(), visibleSatellites, usedSatellites);
        }
    }

    private static final class Api26Impl {
        static void startFgService(Context ctx, Intent i) {
            if (Build.VERSION.SDK_INT >= 26) {
                ctx.startForegroundService(i);
            }
        }
    }

    private static final class Api29Impl {
        static void startFgLocation(Service s, int id, Notification n) {
            if (Build.VERSION.SDK_INT >= 29) {
                s.startForeground(id, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            }
        }
    }
}
