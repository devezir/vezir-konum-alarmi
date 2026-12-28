package com.vezir.locationalarm.data.local;

import com.vezir.locationalarm.domain.calc.CoordinateParser;
import com.vezir.locationalarm.domain.model.AlarmNotificationType;
import com.vezir.locationalarm.domain.model.AlarmTarget;
import com.vezir.locationalarm.domain.model.AudioPolicy;
import com.vezir.locationalarm.domain.model.DismissMode;
import com.vezir.locationalarm.domain.model.PreAlertConfig;
import com.vezir.locationalarm.domain.model.PreAlertStyle;
import com.vezir.locationalarm.domain.model.RearmPolicy;
import com.vezir.locationalarm.domain.model.TriggerMetric;
import com.vezir.locationalarm.domain.model.TriggerMode;
import com.vezir.locationalarm.domain.model.TunnelSafetyConfig;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * SAF uzerinden hedeflerin JSON disa/ice aktarimi (sema surumu, boyut ve aralik dogrulamali).
 * v1 yedeklerindeki mutlak on uyari mesafesi v2'de R + X modeline donusturulerek okunur.
 */
public final class JsonBackupCodec {

    public static final int SCHEMA_VERSION = 2;
    private static final int MIN_SUPPORTED_SCHEMA_VERSION = 1;
    public static final int MAX_BACKUP_BYTES = 2 * 1024 * 1024; // 2 MB

    private JsonBackupCodec() {
    }

    public static String encodeTargets(List<AlarmTarget> targets) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("schemaVersion", SCHEMA_VERSION);
        root.put("exportedAtMs", System.currentTimeMillis());

        JSONArray arr = new JSONArray();
        if (targets != null) {
            for (int i = 0; i < targets.size(); i++) {
                AlarmTarget t = targets.get(i);
                t.normalize();
                JSONObject obj = new JSONObject();
                obj.put("name", t.name != null ? t.name : "");
                obj.put("note", t.note != null ? t.note : "");
                obj.put("lat", t.lat);
                obj.put("lon", t.lon);
                obj.put("active", t.active);
                obj.put("triggerMode", t.triggerMode.name());
                obj.put("triggerMetric", t.triggerMetric.name());
                obj.put("radiusM", t.radiusM);
                obj.put("etaTargetSec", t.etaTargetSec);

                PreAlertConfig pre = t.preAlert != null ? t.preAlert : PreAlertConfig.defaultConfig();
                JSONObject preObj = new JSONObject();
                preObj.put("enabled", pre.enabled);
                preObj.put("extraDistanceM", pre.extraDistanceM);
                preObj.put("style", pre.style.name());
                obj.put("preAlert", preObj);

                TunnelSafetyConfig tun = t.tunnelSafety != null ? t.tunnelSafety : TunnelSafetyConfig.defaultConfig();
                JSONObject tunObj = new JSONObject();
                tunObj.put("signalLossEnabled", tun.signalLossEnabled);
                tunObj.put("signalLossSec", tun.signalLossSec);
                obj.put("tunnelSafety", tunObj);

                if (t.audioPolicy != null) {
                    obj.put("audioPolicy", t.audioPolicy.name());
                }
                if (t.headsetSafetyNetEnabled != null) {
                    obj.put("headsetSafetyNetEnabled", t.headsetSafetyNetEnabled.booleanValue());
                }
                if (t.headsetSafetyNetSec != null) {
                    obj.put("headsetSafetyNetSec", t.headsetSafetyNetSec.intValue());
                }
                if (t.fadeInEnabled != null) {
                    obj.put("fadeInEnabled", t.fadeInEnabled.booleanValue());
                }
                if (t.fadeInSec != null) {
                    obj.put("fadeInSec", t.fadeInSec.intValue());
                }
                if (t.dismissMode != null) {
                    obj.put("dismissMode", t.dismissMode.name());
                }
                if (t.rearmPolicy != null) {
                    obj.put("rearmPolicy", t.rearmPolicy.name());
                }
                if (t.notificationType != null) {
                    obj.put("notificationType", t.notificationType.name());
                }
                arr.put(obj);
            }
        }
        root.put("targets", arr);
        return root.toString(2);
    }

    public static List<AlarmTarget> decodeTargets(String json) throws JSONException {
        if (json == null || json.length() > MAX_BACKUP_BYTES) {
            throw new JSONException("Invalid or oversized backup file");
        }
        JSONObject root = new JSONObject(json);
        int version = root.optInt("schemaVersion", -1);
        if (version < MIN_SUPPORTED_SCHEMA_VERSION || version > SCHEMA_VERSION) {
            throw new JSONException("Unsupported schemaVersion: " + version);
        }
        JSONArray arr = root.getJSONArray("targets");
        List<AlarmTarget> list = new ArrayList<AlarmTarget>(arr.length());
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.getJSONObject(i);
            double lat = obj.getDouble("lat");
            double lon = obj.getDouble("lon");
            if (!CoordinateParser.isValid(lat, lon)) {
                throw new JSONException("Invalid coordinate at index " + i);
            }
            AlarmTarget t = new AlarmTarget();
            t.name = obj.optString("name", "").trim();
            if (t.name.isEmpty()) {
                t.name = "Target " + (i + 1);
            }
            t.note = obj.optString("note", "");
            t.lat = lat;
            t.lon = lon;
            t.active = obj.optBoolean("active", true);
            t.triggerMode = AppPrefs.parseEnum(obj.optString("triggerMode", null), TriggerMode.class, TriggerMode.ENTER);
            t.triggerMetric = AppPrefs.parseEnum(obj.optString("triggerMetric", null), TriggerMetric.class, TriggerMetric.RADIUS);
            t.radiusM = AlarmTarget.clampRadius(obj.optInt("radiusM", 800));
            t.etaTargetSec = AlarmTarget.clampEtaSec(obj.optInt("etaTargetSec", 180));

            JSONObject preObj = obj.optJSONObject("preAlert");
            if (preObj != null) {
                boolean enabled = preObj.optBoolean("enabled", false);
                int extraM;
                if (version >= 2) {
                    extraM = preObj.optInt("extraDistanceM", 500);
                } else if (preObj.has("distanceM")) {
                    // v1: mutlak mesafe -> X = clamp(eskiMesafe - R, 100, 2000)
                    int legacyAbsolute = preObj.optInt("distanceM", 1500);
                    extraM = PreAlertConfig.clampExtra(legacyAbsolute - t.radiusM);
                } else {
                    extraM = 500;
                }
                t.preAlert = new PreAlertConfig(
                        enabled,
                        extraM,
                        AppPrefs.parseEnum(preObj.optString("style", null), PreAlertStyle.class,
                                PreAlertStyle.GENTLE_VIBRATE)
                );
            }
            JSONObject tunObj = obj.optJSONObject("tunnelSafety");
            if (tunObj != null) {
                t.tunnelSafety = new TunnelSafetyConfig(
                        tunObj.optBoolean("signalLossEnabled", false),
                        tunObj.optInt("signalLossSec", 300)
                );
            }

            if (obj.has("audioPolicy")) {
                t.audioPolicy = AppPrefs.parseEnum(obj.optString("audioPolicy", null), AudioPolicy.class, null);
            }
            if (obj.has("headsetSafetyNetEnabled")) {
                t.headsetSafetyNetEnabled = Boolean.valueOf(obj.optBoolean("headsetSafetyNetEnabled"));
            }
            if (obj.has("headsetSafetyNetSec")) {
                t.headsetSafetyNetSec = Integer.valueOf(obj.optInt("headsetSafetyNetSec", 30));
            }
            if (obj.has("fadeInEnabled")) {
                t.fadeInEnabled = Boolean.valueOf(obj.optBoolean("fadeInEnabled"));
            }
            if (obj.has("fadeInSec")) {
                t.fadeInSec = Integer.valueOf(obj.optInt("fadeInSec", 15));
            }
            if (obj.has("dismissMode")) {
                t.dismissMode = AppPrefs.parseEnum(obj.optString("dismissMode", null), DismissMode.class, null);
            }
            if (obj.has("rearmPolicy")) {
                t.rearmPolicy = AppPrefs.parseEnum(obj.optString("rearmPolicy", null), RearmPolicy.class, null);
            }
            if (obj.has("notificationType")) {
                t.notificationType = AppPrefs.parseEnum(obj.optString("notificationType", null),
                        AlarmNotificationType.class, null);
            }
            // Cihaz degisiminde URI/dosya yolu gecersiz olacagindan customRingtonePath tasinmaz
            t.customRingtonePath = null;
            t.normalize();
            list.add(t);
        }
        return list;
    }
}
