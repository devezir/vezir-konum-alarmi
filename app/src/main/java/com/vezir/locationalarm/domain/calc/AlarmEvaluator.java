package com.vezir.locationalarm.domain.calc;

import com.vezir.locationalarm.domain.model.AlarmTarget;
import com.vezir.locationalarm.domain.model.LocationPoint;
import com.vezir.locationalarm.domain.model.PreAlertConfig;
import com.vezir.locationalarm.domain.model.RearmPolicy;
import com.vezir.locationalarm.domain.model.TargetRuntimeState;
import com.vezir.locationalarm.domain.model.TrackingSnapshot;
import com.vezir.locationalarm.domain.model.TriggerMetric;
import com.vezir.locationalarm.domain.model.TriggerMode;

/**
 * Tek bir hedef icin Plan v2 Bolum 4'teki durum makinesini, histerezisi,
 * dogruluk/eski/teleport filtrelerini ve karar izi kaydini uygular.
 */
public final class AlarmEvaluator {

    public static final long MAX_FIX_AGE_MS = 10_000L;
    private static final double MAX_TELEPORT_SPEED_MPS = GeoMath.DEFAULT_MAX_SPEED_MPS;

    public enum Action {
        NONE,
        PRE_ALERT,
        TRIGGER,
        REARMED
    }

    public static final class EvaluationResult {
        public final Action action;
        public final TrackingSnapshot snapshot;
        public final String reason;
        /** Konum taze/gecerli/dogruluk ve teleport filtrelerinden gecti mi. */
        public final boolean accepted;

        public EvaluationResult(Action action, TrackingSnapshot snapshot, String reason, boolean accepted) {
            this.action = action;
            this.snapshot = snapshot;
            this.reason = reason;
            this.accepted = accepted;
        }
    }

    private AlarmTarget target;
    private final Clock clock;
    private final DiagnosticRingBuffer diag;
    private final EtaEstimator etaEstimator = new EtaEstimator();

    private TargetRuntimeState state = TargetRuntimeState.DISARMED;
    private LocationPoint lastValidPoint;
    private double lastDistanceM = -1.0;
    private long lastEtaSec = -1L;
    private double lastRadialSpeedMps = 0.0;
    private boolean signalLost;
    private boolean snoozeOnApproach;
    private int confirmCount;
    private long lastAcceptedElapsedMs;

    public AlarmEvaluator(AlarmTarget target, Clock clock, DiagnosticRingBuffer diag) {
        this.target = target;
        this.clock = clock;
        this.diag = diag;
    }

    public AlarmTarget getTarget() {
        return target;
    }

    /**
     * Takip aktifken hedef duzenlendiginde kural alanlarini canli olarak gunceller.
     * Durum makinesi/filtre gecmisi korunur; onay sayaci ve ETA gecmisi sifirlanir.
     */
    public void updateTarget(AlarmTarget newTarget) {
        if (newTarget == null) {
            return;
        }
        AlarmTarget old = this.target;
        boolean modeChanged = old == null || old.triggerMode != newTarget.triggerMode;
        boolean rulesChanged = modeChanged
                || old.triggerMetric != newTarget.triggerMetric
                || old.radiusM != newTarget.radiusM
                || old.etaTargetSec != newTarget.etaTargetSec
                || !samePreAlert(old.preAlert, newTarget.preAlert)
                || !sameTunnel(old.tunnelSafety, newTarget.tunnelSafety);
        this.target = newTarget;
        if (rulesChanged) {
            confirmCount = 0;
            etaEstimator.reset();
        }
        if (newTarget.tunnelSafety == null || !newTarget.tunnelSafety.signalLossEnabled) {
            signalLost = false;
        }
        if (modeChanged && state != TargetRuntimeState.DISARMED
                && state != TargetRuntimeState.TRIGGERED
                && state != TargetRuntimeState.SNOOZED
                && state != TargetRuntimeState.COOLDOWN_REARM) {
            if (newTarget.triggerMode == TriggerMode.ENTER) {
                state = TargetRuntimeState.ARMED_OUTSIDE;
            } else {
                double h = hysteresisMeters(newTarget.radiusM);
                if (lastValidPoint != null && lastDistanceM >= 0.0
                        && lastDistanceM <= newTarget.radiusM - h) {
                    state = TargetRuntimeState.ARMED_INSIDE;
                } else {
                    state = TargetRuntimeState.EXIT_LOCKED;
                }
            }
        } else if (confirmCount == 0 && (state == TargetRuntimeState.CONFIRMING_ENTER
                || state == TargetRuntimeState.CONFIRMING_EXIT)) {
            state = newTarget.triggerMode == TriggerMode.ENTER
                    ? (newTarget.preAlert != null && newTarget.preAlert.enabled
                    ? TargetRuntimeState.PRE_ALERTED : TargetRuntimeState.ARMED_OUTSIDE)
                    : TargetRuntimeState.ARMED_INSIDE;
        }
        log("TARGET_UPDATED", "R=" + newTarget.radiusM + " mode=" + newTarget.triggerMode);
    }

    private static boolean samePreAlert(PreAlertConfig a, PreAlertConfig b) {
        boolean ae = a != null && a.enabled;
        boolean be = b != null && b.enabled;
        int ax = a != null ? a.extraDistanceM : 0;
        int bx = b != null ? b.extraDistanceM : 0;
        boolean as = a != null && a.style != null;
        boolean bs = b != null && b.style != null;
        return ae == be && ax == bx
                && (!ae || !be || a.style == b.style)
                && as == bs;
    }

    private static boolean sameTunnel(com.vezir.locationalarm.domain.model.TunnelSafetyConfig a,
                                      com.vezir.locationalarm.domain.model.TunnelSafetyConfig b) {
        boolean ae = a != null && a.signalLossEnabled;
        boolean be = b != null && b.signalLossEnabled;
        int as = a != null ? a.signalLossSec : 0;
        int bs = b != null ? b.signalLossSec : 0;
        return ae == be && as == bs;
    }

    public TargetRuntimeState getState() {
        return state;
    }

    public boolean isSignalLost() {
        return signalLost;
    }

    public void setSignalLost(boolean lost) {
        if (this.signalLost != lost) {
            this.signalLost = lost;
            log(lost ? "SIGNAL_LOST" : "SIGNAL_RESTORED", "target=" + target.id);
        }
    }

    public void arm(LocationPoint initialPoint) {
        etaEstimator.reset();
        confirmCount = 0;
        signalLost = false;
        snoozeOnApproach = false;
        if (target.triggerMode == TriggerMode.ENTER) {
            state = TargetRuntimeState.ARMED_OUTSIDE;
            log("ARMED", "mode=ENTER R=" + target.radiusM);
        } else {
            if (initialPoint != null && isAcceptableAccuracy(initialPoint)
                    && fixAgeMs(initialPoint) <= MAX_FIX_AGE_MS) {
                double d = GeoMath.distanceMeters(initialPoint.lat, initialPoint.lon, target.lat, target.lon);
                double h = hysteresisMeters(target.radiusM);
                if (d <= target.radiusM - h) {
                    state = TargetRuntimeState.ARMED_INSIDE;
                    log("ARMED", "mode=EXIT inside d=" + Math.round(d));
                } else {
                    state = TargetRuntimeState.EXIT_LOCKED;
                    log("EXIT_LOCKED", "outside d=" + Math.round(d));
                }
            } else {
                state = TargetRuntimeState.EXIT_LOCKED;
                log("EXIT_LOCKED", "waiting initial fix");
            }
        }
    }

    public void forceRestoreState(TargetRuntimeState restoredState) {
        this.state = restoredState != null ? restoredState : TargetRuntimeState.DISARMED;
    }

    public void disarm() {
        state = TargetRuntimeState.DISARMED;
        confirmCount = 0;
        snoozeOnApproach = false;
        etaEstimator.reset();
        log("DISARMED", "");
    }

    public void markTriggered(String reason) {
        state = TargetRuntimeState.TRIGGERED;
        confirmCount = 0;
        log("TRIGGERED", reason);
    }

    public void markSnoozed() {
        markSnoozed(false);
    }

    /**
     * @param onApproach true ise sureli alarm kurulmaz; hedef bolge disina cikinca/icine girince
     *                   yeniden silahlanir ve bir sonraki yaklasmada tekrar tetiklenir.
     */
    public void markSnoozed(boolean onApproach) {
        state = TargetRuntimeState.SNOOZED;
        snoozeOnApproach = onApproach;
        confirmCount = 0;
        log("SNOOZED", onApproach ? "on_approach" : "duration");
    }

    public boolean isSnoozeOnApproach() {
        return snoozeOnApproach;
    }

    public void onDismissed(RearmPolicy effectiveRearm) {
        confirmCount = 0;
        snoozeOnApproach = false;
        if (effectiveRearm == RearmPolicy.ONE_SHOT) {
            state = TargetRuntimeState.DISARMED;
            log("DISMISS_ONESHOT", "disabled");
        } else {
            state = TargetRuntimeState.COOLDOWN_REARM;
            log("DISMISS_REUSABLE", "cooldown");
        }
    }

    public EvaluationResult onLocation(LocationPoint point) {
        if (state == TargetRuntimeState.DISARMED
                || state == TargetRuntimeState.TRIGGERED
                || (state == TargetRuntimeState.SNOOZED && !snoozeOnApproach)) {
            return new EvaluationResult(Action.NONE, buildSnapshot(), "inactive_state", false);
        }
        if (point == null || !point.isValidCoordinate()) {
            log("FIX_REJECTED", "invalid_coord");
            return new EvaluationResult(Action.NONE, buildSnapshot(), "invalid_coord", false);
        }

        // Eski fix reddi
        long ageMs = fixAgeMs(point);
        if (ageMs > MAX_FIX_AGE_MS) {
            log("FIX_REJECTED", "stale ageMs=" + ageMs);
            return new EvaluationResult(Action.NONE, buildSnapshot(), "stale", false);
        }

        // Dogruluk filtresi
        if (!isAcceptableAccuracy(point)) {
            log("FIX_REJECTED", "low_acc acc=" + Math.round(point.accuracyM));
            return new EvaluationResult(Action.NONE, buildSnapshot(), "low_acc", false);
        }

        // Teleport / sicrama filtresi
        if (lastValidPoint != null && GeoMath.isTeleport(lastValidPoint, point, MAX_TELEPORT_SPEED_MPS)) {
            log("FIX_REJECTED", "teleport");
            return new EvaluationResult(Action.NONE, buildSnapshot(), "teleport", false);
        }

        signalLost = false;
        lastValidPoint = point;
        lastAcceptedElapsedMs = clock.elapsedMs();

        double d = GeoMath.distanceMeters(point.lat, point.lon, target.lat, target.lon);
        lastDistanceM = d;
        EtaEstimator.Result eta = etaEstimator.update(d, lastAcceptedElapsedMs, target.radiusM);
        lastEtaSec = eta.etaSec;
        lastRadialSpeedMps = eta.radialSpeedMps;

        double h = hysteresisMeters(target.radiusM);
        double R = target.radiusM;
        Action action = Action.NONE;
        String reason = "";

        if (state == TargetRuntimeState.SNOOZED) {
            // ON_APPROACH erteleme: kullanici bolgeden yeterince uzaklasirsa (ENTER) veya
            // bolgeye yeterince girerse (EXIT) yeniden silahlanir; bir sonraki yaklasma/ayrilma tekrar calar.
            if (target.triggerMode == TriggerMode.ENTER && d >= R + h) {
                state = TargetRuntimeState.ARMED_OUTSIDE;
                snoozeOnApproach = false;
                log("REARMED", "snooze_on_approach d=" + Math.round(d));
                return new EvaluationResult(Action.REARMED, buildSnapshot(), "rearmed_after_snooze", true);
            }
            if (target.triggerMode == TriggerMode.EXIT && d <= R - h) {
                state = TargetRuntimeState.ARMED_INSIDE;
                snoozeOnApproach = false;
                log("REARMED", "snooze_on_approach d=" + Math.round(d));
                return new EvaluationResult(Action.REARMED, buildSnapshot(), "rearmed_after_snooze", true);
            }
            return new EvaluationResult(Action.NONE, buildSnapshot(), "monitoring_inside", true);
        }

        if (state == TargetRuntimeState.COOLDOWN_REARM) {
            if (target.triggerMode == TriggerMode.ENTER && d >= R + h) {
                state = TargetRuntimeState.ARMED_OUTSIDE;
                action = Action.REARMED;
                reason = "rearmed_outside";
                log("REARMED", "d=" + Math.round(d));
            } else if (target.triggerMode == TriggerMode.EXIT && d <= R - h) {
                state = TargetRuntimeState.ARMED_INSIDE;
                action = Action.REARMED;
                reason = "rearmed_inside";
                log("REARMED", "d=" + Math.round(d));
            }
            return new EvaluationResult(action, buildSnapshot(), reason, true);
        }

        if (target.triggerMode == TriggerMode.EXIT) {
            return evaluateExit(point, d, R, h);
        }
        return evaluateEnter(point, d, R, h, eta);
    }

    private EvaluationResult evaluateEnter(LocationPoint point,
                                           double d,
                                           double R,
                                           double h,
                                           EtaEstimator.Result eta) {
        boolean radiusHit = d <= R - h;
        boolean etaHit = false;
        if (target.triggerMetric == TriggerMetric.ETA || target.triggerMetric == TriggerMetric.HYBRID) {
            if (d <= eta.floorRadiusM) {
                radiusHit = true;
            } else if (eta.approaching
                    && eta.etaSec >= 0
                    && eta.etaSec <= target.etaTargetSec
                    && d <= Math.max(eta.ceilRadiusM, R)) {
                etaHit = true;
            }
        }

        boolean triggerCandidate = (target.triggerMetric == TriggerMetric.RADIUS && radiusHit)
                || (target.triggerMetric == TriggerMetric.ETA && (radiusHit || etaHit))
                || (target.triggerMetric == TriggerMetric.HYBRID && (radiusHit || etaHit));

        if (triggerCandidate) {
            boolean strongSingle = point.accuracyM <= 25f
                    && d <= R - (2.0 * point.accuracyM)
                    && target.triggerMetric != TriggerMetric.ETA;
            if (strongSingle) {
                state = TargetRuntimeState.TRIGGERED;
                confirmCount = 0;
                String r = "strong_fix d=" + Math.round(d) + " acc=" + Math.round(point.accuracyM);
                log("TRIGGER_ENTER", r);
                return new EvaluationResult(Action.TRIGGER, buildSnapshot(), r, true);
            }
            confirmCount++;
            if (confirmCount >= 2) {
                state = TargetRuntimeState.TRIGGERED;
                confirmCount = 0;
                String r = (etaHit ? "eta_hit" : "radius_hit") + " d=" + Math.round(d) + " eta=" + eta.etaSec;
                log("TRIGGER_ENTER", r);
                return new EvaluationResult(Action.TRIGGER, buildSnapshot(), r, true);
            }
            state = TargetRuntimeState.CONFIRMING_ENTER;
            log("CONFIRMING_ENTER", "count=" + confirmCount + " d=" + Math.round(d));
            return new EvaluationResult(Action.NONE, buildSnapshot(), "confirming_enter", true);
        }

        // Aday bozulduysa sifirla
        if (state == TargetRuntimeState.CONFIRMING_ENTER) {
            confirmCount = 0;
            state = target.preAlert != null && target.preAlert.enabled
                    ? TargetRuntimeState.PRE_ALERTED
                    : TargetRuntimeState.ARMED_OUTSIDE;
            log("CONFIRM_RESET", "d=" + Math.round(d));
        }

        // On uyari kontrolu: R + X (X = extraDistanceM)
        PreAlertConfig pre = target.preAlert;
        if (pre != null && pre.enabled) {
            double preThreshold = R + pre.extraDistanceM;
            boolean preHitDist = d <= preThreshold;
            if (state == TargetRuntimeState.ARMED_OUTSIDE && preHitDist) {
                state = TargetRuntimeState.PRE_ALERTED;
                log("PRE_ALERT", "d=" + Math.round(d) + " threshold=" + Math.round(preThreshold));
                return new EvaluationResult(Action.PRE_ALERT, buildSnapshot(), "pre_alert", true);
            }
            if (state == TargetRuntimeState.PRE_ALERTED && d > preThreshold + h) {
                state = TargetRuntimeState.ARMED_OUTSIDE;
                log("PRE_ALERT_REARM", "d=" + Math.round(d));
            }
        }

        return new EvaluationResult(Action.NONE, buildSnapshot(), "monitoring", true);
    }

    private EvaluationResult evaluateExit(LocationPoint point, double d, double R, double h) {
        if (state == TargetRuntimeState.EXIT_LOCKED) {
            if (d <= R - h) {
                state = TargetRuntimeState.ARMED_INSIDE;
                confirmCount = 0;
                log("ARMED_INSIDE", "d=" + Math.round(d));
                return new EvaluationResult(Action.REARMED, buildSnapshot(), "entered_for_exit", true);
            }
            return new EvaluationResult(Action.NONE, buildSnapshot(), "exit_locked", true);
        }

        if (d >= R + h) {
            boolean strongSingle = point.accuracyM <= 25f && d >= R + (2.0 * point.accuracyM);
            if (strongSingle) {
                state = TargetRuntimeState.TRIGGERED;
                confirmCount = 0;
                String r = "strong_exit d=" + Math.round(d);
                log("TRIGGER_EXIT", r);
                return new EvaluationResult(Action.TRIGGER, buildSnapshot(), r, true);
            }
            confirmCount++;
            if (confirmCount >= 2) {
                state = TargetRuntimeState.TRIGGERED;
                confirmCount = 0;
                String r = "confirmed_exit d=" + Math.round(d);
                log("TRIGGER_EXIT", r);
                return new EvaluationResult(Action.TRIGGER, buildSnapshot(), r, true);
            }
            state = TargetRuntimeState.CONFIRMING_EXIT;
            log("CONFIRMING_EXIT", "count=" + confirmCount + " d=" + Math.round(d));
            return new EvaluationResult(Action.NONE, buildSnapshot(), "confirming_exit", true);
        }

        if (state == TargetRuntimeState.CONFIRMING_EXIT) {
            confirmCount = 0;
            state = TargetRuntimeState.ARMED_INSIDE;
            log("CONFIRM_RESET", "exit d=" + Math.round(d));
        }
        return new EvaluationResult(Action.NONE, buildSnapshot(), "monitoring_inside", true);
    }

    public boolean isAcceptableAccuracy(LocationPoint point) {
        // Min yaricap 100 m oldugunda taban esik 50 m'dir; buyuk yaricaplarda ust sinir 150 m.
        double maxAllowed = Math.min(150.0, Math.max(40.0, 0.5 * target.radiusM));
        return point.accuracyM > 0f && point.accuracyM <= maxAllowed;
    }

    /**
     * Gelen ham fix'in yas, dogruluk ve teleport filtrelerinden gectigini dondurur.
     * Servis watchdog'u, hedef durumu (or. SNOOZED) nedeniyle onLocation'in erken dondugu
     * durumlarda da gecerli GPS sinyalini tanimak icin bunu kullanir.
     */
    public boolean isFixUsable(LocationPoint point) {
        if (point == null || !point.isValidCoordinate()) {
            return false;
        }
        if (fixAgeMs(point) > MAX_FIX_AGE_MS) {
            return false;
        }
        if (!isAcceptableAccuracy(point)) {
            return false;
        }
        if (lastValidPoint != null && GeoMath.isTeleport(lastValidPoint, point, MAX_TELEPORT_SPEED_MPS)) {
            return false;
        }
        return true;
    }

    public static double hysteresisMeters(int radiusM) {
        return Math.max(10.0, Math.min(100.0, 0.10 * radiusM));
    }

    /** Mevcut hedef yaricapi icin on uyari esigi (R + X). */
    public double preAlertThresholdM() {
        return target.radiusM + (target.preAlert != null ? target.preAlert.extraDistanceM : 0);
    }

    public TrackingSnapshot buildSnapshot() {
        double borderDist = lastDistanceM >= 0.0
                ? Math.abs(lastDistanceM - target.radiusM)
                : -1.0;
        long ageSec = lastAcceptedElapsedMs > 0
                ? Math.max(0L, (clock.elapsedMs() - lastAcceptedElapsedMs) / 1000L)
                : -1L;
        return new TrackingSnapshot(
                target.id,
                target.name,
                lastDistanceM,
                borderDist,
                lastEtaSec,
                lastRadialSpeedMps,
                state,
                signalLost,
                ageSec
        );
    }

    public long fixAgeMs(LocationPoint point) {
        long nowElapsedNanos = clock.elapsedNanos();
        if (point.elapsedNanos > 0 && nowElapsedNanos > 0 && nowElapsedNanos >= point.elapsedNanos) {
            return (nowElapsedNanos - point.elapsedNanos) / 1_000_000L;
        }
        long nowWall = clock.wallTimeMs();
        if (point.wallTimeMs > 0 && nowWall >= point.wallTimeMs) {
            return nowWall - point.wallTimeMs;
        }
        return 0L;
    }

    private void log(String tag, String detail) {
        if (diag != null) {
            diag.record(clock.wallTimeMs(), target.id, tag, detail);
        }
    }
}
