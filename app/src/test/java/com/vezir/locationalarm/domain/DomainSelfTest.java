package com.vezir.locationalarm.domain;

import com.vezir.locationalarm.domain.calc.AdaptivePollingPolicy;
import com.vezir.locationalarm.domain.calc.AlarmEvaluator;
import com.vezir.locationalarm.domain.calc.Clock;
import com.vezir.locationalarm.domain.calc.CoordinateParser;
import com.vezir.locationalarm.domain.calc.DiagnosticRingBuffer;
import com.vezir.locationalarm.domain.calc.EtaEstimator;
import com.vezir.locationalarm.domain.calc.GeoMath;
import com.vezir.locationalarm.domain.calc.TileProjection;
import com.vezir.locationalarm.domain.calc.TrackingSession;
import com.vezir.locationalarm.domain.model.AlarmNotificationType;
import com.vezir.locationalarm.domain.model.AlarmTarget;
import com.vezir.locationalarm.domain.model.LocationPoint;
import com.vezir.locationalarm.domain.model.PreAlertConfig;
import com.vezir.locationalarm.domain.model.PreAlertStyle;
import com.vezir.locationalarm.domain.model.RearmPolicy;
import com.vezir.locationalarm.domain.model.TargetRuntimeState;
import com.vezir.locationalarm.domain.model.TriggerMetric;
import com.vezir.locationalarm.domain.model.TriggerMode;
import com.vezir.locationalarm.domain.model.TunnelSafetyConfig;
import java.io.File;
import java.util.HashSet;
import java.util.Set;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Sifir harici kutuphane ile tum domain algoritmalarini ve EN/TR XML anahtar esitligini dogrular.
 */
public class DomainSelfTest {

    private static final class FakeClock implements Clock {
        long wallMs = 1_700_000_000_000L;
        long elapsedMs = 10_000L;

        void advanceSec(double sec) {
            long deltaMs = Math.round(sec * 1000.0);
            wallMs += deltaMs;
            elapsedMs += deltaMs;
        }

        @Override
        public long wallTimeMs() {
            return wallMs;
        }

        @Override
        public long elapsedMs() {
            return elapsedMs;
        }

        @Override
        public long elapsedNanos() {
            return elapsedMs * 1_000_000L;
        }
    }

    public static void main(String[] args) throws Exception {
        testGeoMath();
        testEtaEstimator();
        testAdaptivePolling();
        testAlarmEvaluatorEnterAndRearm();
        testAlarmEvaluatorExitAndLocked();
        testAlarmEvaluatorFilters();
        testAlarmEvaluatorPreAlert();
        testNormalizationAndClamps();
        testArmFreshnessAndUpdateTarget();
        testSnoozeOnApproach();
        testTrackingSessionFifo();
        testCoordinateParser();
        testTileProjection();
        testResourceKeysParity();
        System.out.println("DomainSelfTest BASARILI: Tum domain ve i18n testleri gecti.");
    }

    private static void testGeoMath() {
        double dIstAnk = GeoMath.distanceMeters(41.0082, 28.9784, 39.9334, 32.8597);
        assertTrue(dIstAnk > 340_000 && dIstAnk < 365_000, "Istanbul-Ankara ~350km olmali: " + dIstAnk);

        LocationPoint p1 = new LocationPoint(41.0000, 28.9700, 10f, 0f, false, 10_000_000_000L, 1000L);
        LocationPoint p2 = new LocationPoint(41.0500, 28.9700, 10f, 0f, false, 15_000_000_000L, 6000L);
        assertTrue(GeoMath.isTeleport(p1, p2, GeoMath.DEFAULT_MAX_SPEED_MPS), "5 sn'de 5.5 km teleport sayilmali");

        LocationPoint p3 = new LocationPoint(41.0004, 28.9700, 10f, 0f, false, 15_000_000_000L, 6000L);
        assertTrue(!GeoMath.isTeleport(p1, p3, GeoMath.DEFAULT_MAX_SPEED_MPS), "5 sn'de 45m teleport olmamali");
    }

    private static void testEtaEstimator() {
        EtaEstimator walker = new EtaEstimator();
        long t = 0L;
        walker.update(1000.0, t, 500);
        EtaEstimator.Result r = null;
        for (int i = 1; i <= 15; i++) {
            t += 3000L;
            r = walker.update(1000.0 - i * 4.2, t, 500); // 1.4 m/s yaya
        }
        assertTrue(r != null && r.approaching, "1.4 m/s yaya approaching=true olmali");
        assertTrue(r.etaSec > 350 && r.etaSec < 550, "Yaya ETA makul aralikta olmali: " + r.etaSec);

        // Teget gecis: mesafe sabit
        EtaEstimator tangent = new EtaEstimator();
        tangent.update(1000.0, 0L, 500);
        EtaEstimator.Result tr = tangent.update(1000.0, 10_000L, 500);
        assertTrue(!tr.approaching && tr.etaSec == -1L, "Teget geciste approaching=false olmali");
    }

    private static void testAdaptivePolling() {
        AdaptivePollingPolicy policy = new AdaptivePollingPolicy();
        assertTrue(policy.selectTier(20_000, -1, false) == AdaptivePollingPolicy.Tier.FAR, ">15km FAR");
        assertTrue(policy.selectTier(10_000, -1, false) == AdaptivePollingPolicy.Tier.MEDIUM, "5-15km MEDIUM");
        assertTrue(policy.selectTier(3_000, -1, false) == AdaptivePollingPolicy.Tier.NEAR, "1.5-5km NEAR");
        assertTrue(policy.selectTier(1_000, -1, false) == AdaptivePollingPolicy.Tier.CRITICAL, "<1.5km CRITICAL");
        // Histerezis: 1600m (< 1725m) hala CRITICAL kalmali
        assertTrue(policy.selectTier(1_600, -1, false) == AdaptivePollingPolicy.Tier.CRITICAL, "1600m CRITICAL kalmali");
        assertTrue(policy.selectTier(1_800, -1, false) == AdaptivePollingPolicy.Tier.NEAR, "1800m NEAR olmali");
    }

    private static void testAlarmEvaluatorEnterAndRearm() {
        FakeClock clock = new FakeClock();
        DiagnosticRingBuffer diag = new DiagnosticRingBuffer();
        AlarmTarget target = new AlarmTarget();
        target.id = 1;
        target.name = "Ev";
        target.lat = 41.0000;
        target.lon = 28.9700;
        target.radiusM = 800; // h = 80m, giris <= 720m, rearm >= 880m
        target.triggerMode = TriggerMode.ENTER;
        target.triggerMetric = TriggerMetric.RADIUS;

        AlarmEvaluator eval = new AlarmEvaluator(target, clock, diag);
        eval.arm(null);
        assertTrue(eval.getState() == TargetRuntimeState.ARMED_OUTSIDE, "ARMED_OUTSIDE olmali");

        // 1. orta dogruluklu (40m) giris ornegi -> CONFIRMING_ENTER
        LocationPoint inside1 = ptAtNorth(target.lat, target.lon, 600, 40f, clock);
        AlarmEvaluator.EvaluationResult r1 = eval.onLocation(inside1);
        assertTrue(r1.action == AlarmEvaluator.Action.NONE
                && eval.getState() == TargetRuntimeState.CONFIRMING_ENTER, "Ilk ornek onay beklemeli");

        clock.advanceSec(3);
        LocationPoint inside2 = ptAtNorth(target.lat, target.lon, 590, 40f, clock);
        AlarmEvaluator.EvaluationResult r2 = eval.onLocation(inside2);
        assertTrue(r2.action == AlarmEvaluator.Action.TRIGGER
                && eval.getState() == TargetRuntimeState.TRIGGERED, "2. ornek tetiklemeli");

        // Reusable kapat -> COOLDOWN_REARM -> uzaklasinca REARMED
        eval.onDismissed(RearmPolicy.REUSABLE);
        assertTrue(eval.getState() == TargetRuntimeState.COOLDOWN_REARM, "COOLDOWN_REARM olmali");

        clock.advanceSec(30);
        LocationPoint far = ptAtNorth(target.lat, target.lon, 1000, 20f, clock);
        AlarmEvaluator.EvaluationResult r3 = eval.onLocation(far);
        assertTrue(r3.action == AlarmEvaluator.Action.REARMED
                && eval.getState() == TargetRuntimeState.ARMED_OUTSIDE, "Disari cikinca yeniden silahlanmali");

        // Tek guclu ornek (acc <= 25 && d <= R - 2*acc)
        clock.advanceSec(60);
        LocationPoint strong = ptAtNorth(target.lat, target.lon, 500, 15f, clock);
        AlarmEvaluator.EvaluationResult r4 = eval.onLocation(strong);
        assertTrue(r4.action == AlarmEvaluator.Action.TRIGGER, "Tek guclu ornek dogrudan tetiklemeli");

        // One-shot kapat -> DISARMED
        eval.onDismissed(RearmPolicy.ONE_SHOT);
        assertTrue(eval.getState() == TargetRuntimeState.DISARMED, "ONE_SHOT kapaninca DISARMED olmali");
        assertTrue(diag.size() > 0, "DiagnosticRingBuffer kayit tutmali");
    }

    private static void testAlarmEvaluatorExitAndLocked() {
        FakeClock clock = new FakeClock();
        AlarmTarget target = new AlarmTarget();
        target.id = 2;
        target.lat = 41.0000;
        target.lon = 28.9700;
        target.radiusM = 500; // h = 50m
        target.triggerMode = TriggerMode.EXIT;

        AlarmEvaluator eval = new AlarmEvaluator(target, clock, new DiagnosticRingBuffer());
        LocationPoint outside = ptAtNorth(target.lat, target.lon, 900, 15f, clock);
        eval.arm(outside);
        assertTrue(eval.getState() == TargetRuntimeState.EXIT_LOCKED, "Disarida baslayinca EXIT_LOCKED olmali");

        clock.advanceSec(30);
        LocationPoint inside = ptAtNorth(target.lat, target.lon, 200, 15f, clock);
        AlarmEvaluator.EvaluationResult enterRes = eval.onLocation(inside);
        assertTrue(enterRes.action == AlarmEvaluator.Action.REARMED
                && eval.getState() == TargetRuntimeState.ARMED_INSIDE, "Iceri girince ARMED_INSIDE olmali");

        clock.advanceSec(60);
        LocationPoint exited = ptAtNorth(target.lat, target.lon, 700, 15f, clock);
        AlarmEvaluator.EvaluationResult exitRes = eval.onLocation(exited);
        assertTrue(exitRes.action == AlarmEvaluator.Action.TRIGGER, "Cikista tetiklemeli");
    }

    private static void testAlarmEvaluatorFilters() {
        FakeClock clock = new FakeClock();
        DiagnosticRingBuffer diag = new DiagnosticRingBuffer();
        AlarmTarget target = new AlarmTarget();
        target.id = 3;
        target.lat = 41.0000;
        target.lon = 28.9700;
        target.radiusM = 800;

        AlarmEvaluator eval = new AlarmEvaluator(target, clock, diag);
        eval.arm(null);

        // Eski fix (20 sn) reddedilmeli
        LocationPoint stale = new LocationPoint(
                target.lat, target.lon, 10f, 0f, false,
                clock.elapsedNanos() - 20_000_000_000L, clock.wallTimeMs() - 20_000L);
        assertTrue(eval.onLocation(stale).action == AlarmEvaluator.Action.NONE, "Stale fix reddedilmeli");

        // Dusuk dogruluk (300m) reddedilmeli
        LocationPoint badAcc = ptAtNorth(target.lat, target.lon, 100, 300f, clock);
        assertTrue(eval.onLocation(badAcc).action == AlarmEvaluator.Action.NONE, "Dusuk dogruluk reddedilmeli");

        // Gecerli uzak fix
        LocationPoint far = ptAtNorth(target.lat, target.lon, 5000, 15f, clock);
        assertTrue(eval.onLocation(far).action == AlarmEvaluator.Action.NONE, "Uzak fix tetiklememeli");

        // 2 sn sonra merkeze 5 km sicrama -> teleport reddi
        clock.advanceSec(2);
        LocationPoint teleport = ptAtNorth(target.lat, target.lon, 0, 10f, clock);
        assertTrue(eval.onLocation(teleport).action == AlarmEvaluator.Action.NONE, "Teleport reddedilmeli");
    }

    private static void testAlarmEvaluatorPreAlert() {
        FakeClock clock = new FakeClock();
        AlarmTarget target = new AlarmTarget();
        target.id = 4;
        target.lat = 41.0000;
        target.lon = 28.9700;
        target.radiusM = 500;
        // R + X = 500 + 700 = 1200 m esik
        target.preAlert = new PreAlertConfig(true, 700, PreAlertStyle.GENTLE_VIBRATE);

        AlarmEvaluator eval = new AlarmEvaluator(target, clock, new DiagnosticRingBuffer());
        eval.arm(null);
        assertTrue(eval.preAlertThresholdM() == 1200.0, "On uyari esigi R+X olmali");

        LocationPoint pre = ptAtNorth(target.lat, target.lon, 1200, 20f, clock);
        assertTrue(eval.onLocation(pre).action == AlarmEvaluator.Action.PRE_ALERT, "On uyari tetiklenmeli");
        assertTrue(eval.getState() == TargetRuntimeState.PRE_ALERTED, "Durum PRE_ALERTED olmali");

        // Uzaklasinca tekrar ARMED_OUTSIDE
        clock.advanceSec(60);
        LocationPoint back = ptAtNorth(target.lat, target.lon, 1800, 20f, clock);
        eval.onLocation(back);
        assertTrue(eval.getState() == TargetRuntimeState.ARMED_OUTSIDE, "Uzaklasinca on uyari yeniden silahlanmali");
    }

    private static void testNormalizationAndClamps() {
        AlarmTarget t = new AlarmTarget();
        assertTrue(t.radiusM == 800 && t.preAlert != null && !t.preAlert.enabled, "Varsayilanlar gecerli olmali");
        assertTrue(AlarmTarget.clampRadius(50) == 100, "Alt yaricap 100 m olmali");
        assertTrue(AlarmTarget.clampRadius(9999) == 2000, "Ust yaricap 2000 m olmali");
        assertTrue(AlarmTarget.clampRadius(500) == 500, "Aralikta yaricap korunmali");
        assertTrue(AlarmTarget.clampEtaSec(5) == 60 && AlarmTarget.clampEtaSec(5000) == 900, "ETA clamp");
        assertTrue(AlarmTarget.clampFadeInSec(1) == 5 && AlarmTarget.clampFadeInSec(999) == 60, "Fade-in clamp");

        PreAlertConfig p = new PreAlertConfig(true, 50, null);
        assertTrue(p.extraDistanceM == 100 && p.style == PreAlertStyle.GENTLE_VIBRATE,
                "X alt sinir 100 ve bos stil varsayilana donmeli");
        assertTrue(PreAlertConfig.effectiveDistanceM(800, p) == 900, "R+X = 900 olmali");
        PreAlertConfig p2 = new PreAlertConfig(true, 9999, PreAlertStyle.SILENT_NOTIFICATION);
        assertTrue(p2.extraDistanceM == 2000, "X ust sinir 2000 olmali");

        TunnelSafetyConfig tun = new TunnelSafetyConfig(true, 5);
        assertTrue(tun.signalLossSec == 60, "Tunel esigi alt sinir 60 sn olmali");
        TunnelSafetyConfig tun2 = new TunnelSafetyConfig(false, 9999);
        assertTrue(tun2.signalLossSec == 600, "Tunel esigi ust sinir 600 sn olmali");

        AlarmNotificationType[] types = AlarmNotificationType.values();
        assertTrue(types.length == 3, "3 bildirim turu olmali");

        t.name = null;
        t.note = null;
        t.radiusM = 10;
        t.etaTargetSec = 5;
        t.preAlert = null;
        t.tunnelSafety = null;
        t.headsetSafetyNetSec = Integer.valueOf(9999);
        t.fadeInSec = Integer.valueOf(1);
        t.customRingtonePath = "";
        t.triggerMode = null;
        t.triggerMetric = null;
        t.normalize();
        assertTrue("".equals(t.name) && "".equals(t.note), "Null metinler bos olmali");
        assertTrue(t.radiusM == 100 && t.etaTargetSec == 60, "Sayisal alanlar kirpilmali");
        assertTrue(t.preAlert != null && t.tunnelSafety != null, "Null config varsayilana donmeli");
        assertTrue(t.customRingtonePath == null, "Bos ringtone yolu null olmali");
        assertTrue(t.headsetSafetyNetSec.intValue() == 120 && t.fadeInSec.intValue() == 5,
                "Override sureleri kirpilmali");
        assertTrue(t.triggerMode == TriggerMode.ENTER && t.triggerMetric == TriggerMetric.RADIUS,
                "Null enumlar varsayilana donmeli");
    }

    private static void testArmFreshnessAndUpdateTarget() {
        FakeClock clock = new FakeClock();
        AlarmTarget t = new AlarmTarget();
        t.id = 10;
        t.name = "Cikis";
        t.lat = 41.0000;
        t.lon = 28.9700;
        t.radiusM = 500; // h = 50
        t.triggerMode = TriggerMode.EXIT;

        AlarmEvaluator eval = new AlarmEvaluator(t, clock, new DiagnosticRingBuffer());
        // Bayat ilk fix (20 sn) EXIT_LOCKED olmali
        LocationPoint staleInside = new LocationPoint(t.lat, t.lon, 10f, 0f, false,
                clock.elapsedNanos() - 20_000_000_000L, clock.wallTimeMs() - 20_000L);
        eval.arm(staleInside);
        assertTrue(eval.getState() == TargetRuntimeState.EXIT_LOCKED, "Bayat ilk fix EXIT_LOCKED olmali");

        // Taze ama dusuk dogruluklu ilk fix EXIT_LOCKED olmali
        LocationPoint badAccInside = ptAtNorth(t.lat, t.lon, 0, 300f, clock);
        eval.arm(badAccInside);
        assertTrue(eval.getState() == TargetRuntimeState.EXIT_LOCKED, "Dusuk dogruluk EXIT_LOCKED olmali");

        // Taze ve gecerli ic konum ARMED_INSIDE yapar
        LocationPoint goodInside = ptAtNorth(t.lat, t.lon, 100, 15f, clock);
        eval.arm(goodInside);
        assertTrue(eval.getState() == TargetRuntimeState.ARMED_INSIDE, "Taze ic konum ARMED_INSIDE olmali");

        // Canli kural guncelleme: kural degisince confirm sifirlanir, esik guncellenir
        AlarmTarget enter = new AlarmTarget();
        enter.id = 11;
        enter.name = "Giris";
        enter.lat = 41.0000;
        enter.lon = 28.9700;
        enter.radiusM = 500;
        enter.triggerMode = TriggerMode.ENTER;
        enter.preAlert = new PreAlertConfig(true, 600, PreAlertStyle.SHORT_SOUND);
        AlarmEvaluator eval2 = new AlarmEvaluator(enter, clock, new DiagnosticRingBuffer());
        eval2.arm(null);
        assertTrue(eval2.preAlertThresholdM() == 1100.0, "Baslangic esigi 500+600 olmali");
        assertTrue(eval2.getState() == TargetRuntimeState.ARMED_OUTSIDE, "ENTER ARMED_OUTSIDE olmali");

        enter.radiusM = 1000;
        eval2.updateTarget(enter);
        assertTrue(eval2.getState() == TargetRuntimeState.ARMED_OUTSIDE, "Kural guncelleme durumu bozmamali");
        assertTrue(eval2.preAlertThresholdM() == 1600.0, "Guncellenen esik 1000+600 olmali");

        AlarmTarget exit = new AlarmTarget();
        exit.id = 11;
        exit.name = "Giris";
        exit.lat = 41.0000;
        exit.lon = 28.9700;
        exit.radiusM = 1000;
        exit.triggerMode = TriggerMode.EXIT;
        eval2.updateTarget(exit);
        assertTrue(eval2.getState() == TargetRuntimeState.EXIT_LOCKED,
                "Mod degisimi ilk fix yokken EXIT_LOCKED yapmali");
    }

    private static void testSnoozeOnApproach() {
        FakeClock clock = new FakeClock();
        AlarmTarget target = new AlarmTarget();
        target.id = 12;
        target.name = "Durak";
        target.lat = 41.0000;
        target.lon = 28.9700;
        target.radiusM = 500; // h = 50
        target.triggerMode = TriggerMode.ENTER;
        target.triggerMetric = TriggerMetric.RADIUS;

        AlarmEvaluator eval = new AlarmEvaluator(target, clock, new DiagnosticRingBuffer());
        eval.arm(null);

        LocationPoint inside = ptAtNorth(target.lat, target.lon, 200, 15f, clock);
        assertTrue(eval.onLocation(inside).action == AlarmEvaluator.Action.TRIGGER, "Guclu ornek tetiklemeli");

        // ON_APPROACH erteleme: tamamen uzaklasinca yeniden silahlanir
        eval.markSnoozed(true);
        assertTrue(eval.getState() == TargetRuntimeState.SNOOZED && eval.isSnoozeOnApproach(),
                "ON_APPROACH SNOOZED olmali");
        clock.advanceSec(20);
        LocationPoint still = ptAtNorth(target.lat, target.lon, 300, 15f, clock);
        AlarmEvaluator.EvaluationResult stillRes = eval.onLocation(still);
        assertTrue(stillRes.action == AlarmEvaluator.Action.NONE
                && eval.getState() == TargetRuntimeState.SNOOZED, "Bolge icinde tekrar calmamali");

        clock.advanceSec(30);
        LocationPoint far = ptAtNorth(target.lat, target.lon, 700, 15f, clock);
        AlarmEvaluator.EvaluationResult farRes = eval.onLocation(far);
        assertTrue(farRes.action == AlarmEvaluator.Action.REARMED
                && eval.getState() == TargetRuntimeState.ARMED_OUTSIDE
                && !eval.isSnoozeOnApproach(), "Uzaklasinca REARMED olmali");

        clock.advanceSec(30);
        LocationPoint approach = ptAtNorth(target.lat, target.lon, 200, 15f, clock);
        assertTrue(eval.onLocation(approach).action == AlarmEvaluator.Action.TRIGGER,
                "Sonraki yaklasmada tekrar tetiklemeli");

        // Sureli ertelemede konum degerlendirmesi yok sayilir (alarm zamanlayici ile gelir)
        eval.markSnoozed(false);
        clock.advanceSec(20);
        LocationPoint ignored = ptAtNorth(target.lat, target.lon, 200, 15f, clock);
        AlarmEvaluator.EvaluationResult ignoredRes = eval.onLocation(ignored);
        assertTrue(ignoredRes.action == AlarmEvaluator.Action.NONE && !ignoredRes.accepted
                && eval.getState() == TargetRuntimeState.SNOOZED, "Sureli snooze fixleri yok saymali");
    }

    private static void testTrackingSessionFifo() {
        TrackingSession s = new TrackingSession();
        s.enqueueTrigger(new TrackingSession.QueuedAlarm(1, "Durak 1", "r1", false, 100L));
        s.enqueueTrigger(new TrackingSession.QueuedAlarm(2, "Durak 2", "r2", false, 200L));
        assertTrue(s.getQueueSize() == 2, "Kuyruk boyutu 2 olmali");
        assertTrue(s.getCurrent().targetId == 1, "Ilk eleman Durak 1 olmali");
        assertTrue(s.getCurrentDisplayIndex() == 1 && s.getTotalInCurrentWave() == 2, "1/2 gosterilmeli");

        s.popCurrent();
        assertTrue(s.getCurrent().targetId == 2, "Ikinci eleman Durak 2 olmali");
        assertTrue(s.getCurrentDisplayIndex() == 2 && s.getTotalInCurrentWave() == 2, "2/2 gosterilmeli");

        s.popCurrent();
        assertTrue(s.getCurrent() == null && s.getQueueSize() == 0, "Kuyruk bos olmali");
    }

    private static void testCoordinateParser() {
        CoordinateParser.ParsedCoord c1 = CoordinateParser.parse("geo:41.0082,28.9784?q=41.0082,28.9784(Sultanahmet)");
        assertTrue(c1 != null && Math.abs(c1.lat - 41.0082) < 1e-4 && "Sultanahmet".equals(c1.label), "geo URI");

        CoordinateParser.ParsedCoord c2 = CoordinateParser.parse("https://www.google.com/maps/@41.0369,28.9850,15z");
        assertTrue(c2 != null && Math.abs(c2.lon - 28.9850) < 1e-4, "Google Maps @");

        CoordinateParser.ParsedCoord c3 = CoordinateParser.parse("https://www.openstreetmap.org/#map=16/39.9334/32.8597");
        assertTrue(c3 != null && Math.abs(c3.lat - 39.9334) < 1e-4, "OSM hash");

        CoordinateParser.ParsedCoord c4 = CoordinateParser.parse("41.0082, 28.9784");
        assertTrue(c4 != null && Math.abs(c4.lat - 41.0082) < 1e-4, "Duz cift");

        CoordinateParser.ParsedCoord c5 = CoordinateParser.parse("41°00'29.5\"N 28°58'42.2\"E");
        assertTrue(c5 != null && Math.abs(c5.lat - 41.0082) < 1e-3, "DMS");

        assertTrue(CoordinateParser.parse("intent://evil") == null, "intent:// reddedilmeli");
        assertTrue(CoordinateParser.parse("99.0, 200.0") == null, "Gecersiz aralik reddedilmeli");
    }

    private static void testTileProjection() {
        double[] px = TileProjection.latLonToWorldPx(41.0082, 28.9784, 15);
        double[] back = TileProjection.worldPxToLatLon(px[0], px[1], 15);
        assertTrue(Math.abs(back[0] - 41.0082) < 1e-5 && Math.abs(back[1] - 28.9784) < 1e-5,
                "TileProjection gidip donus hassas olmali");
        int[] tile = TileProjection.latLonToTile(41.0082, 28.9784, 15);
        assertTrue(tile[0] > 0 && tile[1] > 0, "Gecerli tile indeksi olmali");
    }

    private static void testResourceKeysParity() throws Exception {
        File enStr = new File("app/src/main/res/values/strings.xml");
        File trStr = new File("app/src/main/res/values-tr/strings.xml");
        File enPl = new File("app/src/main/res/values/plurals.xml");
        File trPl = new File("app/src/main/res/values-tr/plurals.xml");
        if (!enStr.exists()) {
            return; // Farkli calisma dizininden calistirilirsa atla
        }
        assertKeySetsEqual(extractKeys(enStr, "string"), extractKeys(trStr, "string"), "strings.xml");
        assertKeySetsEqual(extractKeys(enPl, "plurals"), extractKeys(trPl, "plurals"), "plurals.xml");
    }

    private static Set<String> extractKeys(File xml, String tag) throws Exception {
        Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml);
        NodeList list = doc.getElementsByTagName(tag);
        Set<String> keys = new HashSet<String>();
        for (int i = 0; i < list.getLength(); i++) {
            Element el = (Element) list.item(i);
            keys.add(el.getAttribute("name"));
        }
        return keys;
    }

    private static void assertKeySetsEqual(Set<String> en, Set<String> tr, String fileLabel) {
        Set<String> missingInTr = new HashSet<String>(en);
        missingInTr.removeAll(tr);
        Set<String> missingInEn = new HashSet<String>(tr);
        missingInEn.removeAll(en);
        assertTrue(missingInTr.isEmpty(), fileLabel + " TR eksik anahtarlar: " + missingInTr);
        assertTrue(missingInEn.isEmpty(), fileLabel + " EN eksik anahtarlar: " + missingInEn);
    }

    private static LocationPoint ptAtNorth(double baseLat, double baseLon, double northMeters, float acc, FakeClock clock) {
        double dLat = northMeters / 111_320.0;
        return new LocationPoint(baseLat + dLat, baseLon, acc, 0f, false, clock.elapsedNanos(), clock.wallTimeMs());
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError("Test hatasi: " + msg);
        }
    }
}
