package com.vezir.locationalarm.data.local;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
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
import com.vezir.locationalarm.domain.repository.AlarmRepository;
import java.util.ArrayList;
import java.util.List;

public final class AlarmRepositoryImpl implements AlarmRepository {

    public static final String SESS_TRACKING_ACTIVE = "tracking_active";
    public static final String SESS_SESSION_ID = "session_id";

    private final Context appContext;
    private final AlarmDbHelper dbHelper;

    public AlarmRepositoryImpl(Context context) {
        this.appContext = context.getApplicationContext();
        this.dbHelper = new AlarmDbHelper(context);
    }

    @Override
    public List<AlarmTarget> getAllTargets() {
        return queryTargets(null, null);
    }

    @Override
    public List<AlarmTarget> getActiveTargets() {
        return queryTargets(AlarmDbHelper.COL_ACTIVE + " = ?", new String[]{"1"});
    }

    @Override
    public AlarmTarget getTargetById(long id) {
        List<AlarmTarget> list = queryTargets(AlarmDbHelper.COL_ID + " = ?", new String[]{String.valueOf(id)});
        return list.isEmpty() ? null : list.get(0);
    }

    @Override
    public long saveTarget(AlarmTarget target) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        long now = System.currentTimeMillis();
        if (target.createdAtMs <= 0) {
            target.createdAtMs = now;
        }
        target.updatedAtMs = now;
        target.normalize();

        ContentValues cv = toContentValues(target);
        if (target.id > 0) {
            int updated = db.update(AlarmDbHelper.TABLE_TARGETS, cv,
                    AlarmDbHelper.COL_ID + " = ?", new String[]{String.valueOf(target.id)});
            if (updated > 0) {
                return target.id;
            }
        }
        long id = db.insert(AlarmDbHelper.TABLE_TARGETS, null, cv);
        target.id = id;
        return id;
    }

    @Override
    public void setTargetActive(long id, boolean active) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(AlarmDbHelper.COL_ACTIVE, active ? 1 : 0);
        cv.put(AlarmDbHelper.COL_UPDATED_AT, System.currentTimeMillis());
        db.update(AlarmDbHelper.TABLE_TARGETS, cv,
                AlarmDbHelper.COL_ID + " = ?", new String[]{String.valueOf(id)});
    }

    @Override
    public void deleteTarget(long id) {
        String oldRingtone = null;
        AlarmTarget existing = getTargetById(id);
        if (existing != null) {
            oldRingtone = existing.customRingtonePath;
        }
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.delete(AlarmDbHelper.TABLE_TARGETS,
                AlarmDbHelper.COL_ID + " = ?", new String[]{String.valueOf(id)});
        RingtoneStore.deleteOwned(appContext, oldRingtone);
    }

    @Override
    public void replaceAllTargets(List<AlarmTarget> targets) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        List<String> oldRingtones = new ArrayList<String>();
        List<AlarmTarget> before = queryTargets(null, null);
        for (int i = 0; i < before.size(); i++) {
            if (before.get(i).customRingtonePath != null) {
                oldRingtones.add(before.get(i).customRingtonePath);
            }
        }
        db.beginTransaction();
        try {
            db.delete(AlarmDbHelper.TABLE_TARGETS, null, null);
            long now = System.currentTimeMillis();
            if (targets != null) {
                for (int i = 0; i < targets.size(); i++) {
                    AlarmTarget t = targets.get(i);
                    t.id = 0;
                    t.createdAtMs = now;
                    t.updatedAtMs = now;
                    t.normalize();
                    t.id = db.insert(AlarmDbHelper.TABLE_TARGETS, null, toContentValues(t));
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        for (int i = 0; i < oldRingtones.size(); i++) {
            RingtoneStore.deleteOwned(appContext, oldRingtones.get(i));
        }
    }

    public void setSessionValue(String key, String value) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(AlarmDbHelper.COL_SESS_KEY, key);
        cv.put(AlarmDbHelper.COL_SESS_VAL, value);
        db.insertWithOnConflict(AlarmDbHelper.TABLE_SESSION, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public String getSessionValue(String key, String fallback) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        Cursor c = db.query(AlarmDbHelper.TABLE_SESSION,
                new String[]{AlarmDbHelper.COL_SESS_VAL},
                AlarmDbHelper.COL_SESS_KEY + " = ?",
                new String[]{key}, null, null, null);
        try {
            if (c.moveToFirst() && !c.isNull(0)) {
                return c.getString(0);
            }
        } finally {
            c.close();
        }
        return fallback;
    }

    public boolean isSessionActive() {
        return "1".equals(getSessionValue(SESS_TRACKING_ACTIVE, "0"));
    }

    public long getSessionId() {
        try {
            return Long.parseLong(getSessionValue(SESS_SESSION_ID, "0"));
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    public void markSessionStarted(long sessionId) {
        setSessionValue(SESS_TRACKING_ACTIVE, "1");
        setSessionValue(SESS_SESSION_ID, String.valueOf(sessionId));
    }

    public void markSessionStopped() {
        setSessionValue(SESS_TRACKING_ACTIVE, "0");
    }

    private List<AlarmTarget> queryTargets(String selection, String[] args) {
        List<AlarmTarget> result = new ArrayList<AlarmTarget>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        Cursor c = db.query(AlarmDbHelper.TABLE_TARGETS, null, selection, args,
                null, null, AlarmDbHelper.COL_ACTIVE + " DESC, " + AlarmDbHelper.COL_UPDATED_AT + " DESC");
        try {
            while (c.moveToNext()) {
                result.add(fromCursor(c));
            }
        } finally {
            c.close();
        }
        return result;
    }

    private ContentValues toContentValues(AlarmTarget t) {
        ContentValues cv = new ContentValues();
        cv.put(AlarmDbHelper.COL_NAME, t.name != null ? t.name : "");
        cv.put(AlarmDbHelper.COL_NOTE, t.note != null ? t.note : "");
        cv.put(AlarmDbHelper.COL_LAT, t.lat);
        cv.put(AlarmDbHelper.COL_LON, t.lon);
        cv.put(AlarmDbHelper.COL_ACTIVE, t.active ? 1 : 0);
        cv.put(AlarmDbHelper.COL_TRIGGER_MODE, (t.triggerMode != null ? t.triggerMode : TriggerMode.ENTER).name());
        cv.put(AlarmDbHelper.COL_TRIGGER_METRIC, (t.triggerMetric != null ? t.triggerMetric : TriggerMetric.RADIUS).name());
        cv.put(AlarmDbHelper.COL_RADIUS_M, t.radiusM);
        cv.put(AlarmDbHelper.COL_ETA_SEC, t.etaTargetSec);

        PreAlertConfig pre = t.preAlert != null ? t.preAlert : PreAlertConfig.defaultConfig();
        cv.put(AlarmDbHelper.COL_PRE_ENABLED, pre.enabled ? 1 : 0);
        // v2: pre_dist_m artik R uzerine eklenen X mesafesini tutar; eski ETA kolonu pasif (0).
        cv.put(AlarmDbHelper.COL_PRE_DIST_M, pre.extraDistanceM);
        cv.put(AlarmDbHelper.COL_PRE_ETA_SEC, 0);
        cv.put(AlarmDbHelper.COL_PRE_STYLE, pre.style.name());

        TunnelSafetyConfig tun = t.tunnelSafety != null ? t.tunnelSafety : TunnelSafetyConfig.defaultConfig();
        cv.put(AlarmDbHelper.COL_SIG_LOSS_ENABLED, tun.signalLossEnabled ? 1 : 0);
        cv.put(AlarmDbHelper.COL_SIG_LOSS_SEC, tun.signalLossSec);
        // Eski surumlerden kalan NOT NULL kolonlari sema uyumu icin pasif degerlerle doldurulur.
        cv.put(AlarmDbHelper.COL_FALLBACK_ENABLED, 0);
        cv.put(AlarmDbHelper.COL_FALLBACK_MIN, 1);
        cv.put(AlarmDbHelper.COL_FALLBACK_ORIGIN, "TRACKING_START");

        if (t.audioPolicy != null) {
            cv.put(AlarmDbHelper.COL_OV_AUDIO, t.audioPolicy.name());
        } else {
            cv.putNull(AlarmDbHelper.COL_OV_AUDIO);
        }
        if (t.headsetSafetyNetEnabled != null) {
            cv.put(AlarmDbHelper.COL_OV_HS_NET_ENABLED, t.headsetSafetyNetEnabled ? 1 : 0);
        } else {
            cv.putNull(AlarmDbHelper.COL_OV_HS_NET_ENABLED);
        }
        if (t.headsetSafetyNetSec != null) {
            cv.put(AlarmDbHelper.COL_OV_HS_NET_SEC, t.headsetSafetyNetSec);
        } else {
            cv.putNull(AlarmDbHelper.COL_OV_HS_NET_SEC);
        }
        if (t.fadeInEnabled != null) {
            cv.put(AlarmDbHelper.COL_OV_FADE_ENABLED, t.fadeInEnabled ? 1 : 0);
        } else {
            cv.putNull(AlarmDbHelper.COL_OV_FADE_ENABLED);
        }
        if (t.fadeInSec != null) {
            cv.put(AlarmDbHelper.COL_OV_FADE_SEC, t.fadeInSec);
        } else {
            cv.putNull(AlarmDbHelper.COL_OV_FADE_SEC);
        }
        if (t.dismissMode != null) {
            cv.put(AlarmDbHelper.COL_OV_DISMISS, t.dismissMode.name());
        } else {
            cv.putNull(AlarmDbHelper.COL_OV_DISMISS);
        }
        if (t.rearmPolicy != null) {
            cv.put(AlarmDbHelper.COL_OV_REARM, t.rearmPolicy.name());
        } else {
            cv.putNull(AlarmDbHelper.COL_OV_REARM);
        }
        if (t.notificationType != null) {
            cv.put(AlarmDbHelper.COL_OV_NOTIFICATION, t.notificationType.name());
        } else {
            cv.putNull(AlarmDbHelper.COL_OV_NOTIFICATION);
        }
        if (t.customRingtonePath != null && !t.customRingtonePath.isEmpty()) {
            cv.put(AlarmDbHelper.COL_CUSTOM_RINGTONE, t.customRingtonePath);
        } else {
            cv.putNull(AlarmDbHelper.COL_CUSTOM_RINGTONE);
        }
        cv.put(AlarmDbHelper.COL_CREATED_AT, t.createdAtMs);
        cv.put(AlarmDbHelper.COL_UPDATED_AT, t.updatedAtMs);
        return cv;
    }

    private AlarmTarget fromCursor(Cursor c) {
        AlarmTarget t = new AlarmTarget();
        t.id = c.getLong(c.getColumnIndexOrThrow(AlarmDbHelper.COL_ID));
        t.name = c.getString(c.getColumnIndexOrThrow(AlarmDbHelper.COL_NAME));
        t.note = c.getString(c.getColumnIndexOrThrow(AlarmDbHelper.COL_NOTE));
        t.lat = c.getDouble(c.getColumnIndexOrThrow(AlarmDbHelper.COL_LAT));
        t.lon = c.getDouble(c.getColumnIndexOrThrow(AlarmDbHelper.COL_LON));
        t.active = c.getInt(c.getColumnIndexOrThrow(AlarmDbHelper.COL_ACTIVE)) == 1;
        t.triggerMode = AppPrefs.parseEnum(
                c.getString(c.getColumnIndexOrThrow(AlarmDbHelper.COL_TRIGGER_MODE)),
                TriggerMode.class, TriggerMode.ENTER);
        t.triggerMetric = AppPrefs.parseEnum(
                c.getString(c.getColumnIndexOrThrow(AlarmDbHelper.COL_TRIGGER_METRIC)),
                TriggerMetric.class, TriggerMetric.RADIUS);
        t.radiusM = c.getInt(c.getColumnIndexOrThrow(AlarmDbHelper.COL_RADIUS_M));
        t.etaTargetSec = c.getInt(c.getColumnIndexOrThrow(AlarmDbHelper.COL_ETA_SEC));

        t.preAlert = new PreAlertConfig(
                c.getInt(c.getColumnIndexOrThrow(AlarmDbHelper.COL_PRE_ENABLED)) == 1,
                c.getInt(c.getColumnIndexOrThrow(AlarmDbHelper.COL_PRE_DIST_M)),
                AppPrefs.parseEnum(
                        c.getString(c.getColumnIndexOrThrow(AlarmDbHelper.COL_PRE_STYLE)),
                        PreAlertStyle.class, PreAlertStyle.GENTLE_VIBRATE)
        );
        t.tunnelSafety = new TunnelSafetyConfig(
                c.getInt(c.getColumnIndexOrThrow(AlarmDbHelper.COL_SIG_LOSS_ENABLED)) == 1,
                c.getInt(c.getColumnIndexOrThrow(AlarmDbHelper.COL_SIG_LOSS_SEC)));

        int idx;
        idx = c.getColumnIndexOrThrow(AlarmDbHelper.COL_OV_AUDIO);
        t.audioPolicy = c.isNull(idx) ? null : AppPrefs.parseEnum(c.getString(idx), AudioPolicy.class, null);
        idx = c.getColumnIndexOrThrow(AlarmDbHelper.COL_OV_HS_NET_ENABLED);
        t.headsetSafetyNetEnabled = c.isNull(idx) ? null : Boolean.valueOf(c.getInt(idx) == 1);
        idx = c.getColumnIndexOrThrow(AlarmDbHelper.COL_OV_HS_NET_SEC);
        t.headsetSafetyNetSec = c.isNull(idx) ? null : Integer.valueOf(c.getInt(idx));
        idx = c.getColumnIndexOrThrow(AlarmDbHelper.COL_OV_FADE_ENABLED);
        t.fadeInEnabled = c.isNull(idx) ? null : Boolean.valueOf(c.getInt(idx) == 1);
        idx = c.getColumnIndexOrThrow(AlarmDbHelper.COL_OV_FADE_SEC);
        t.fadeInSec = c.isNull(idx) ? null : Integer.valueOf(c.getInt(idx));
        idx = c.getColumnIndexOrThrow(AlarmDbHelper.COL_OV_DISMISS);
        t.dismissMode = c.isNull(idx) ? null : AppPrefs.parseEnum(c.getString(idx), DismissMode.class, null);
        idx = c.getColumnIndexOrThrow(AlarmDbHelper.COL_OV_REARM);
        t.rearmPolicy = c.isNull(idx) ? null : AppPrefs.parseEnum(c.getString(idx), RearmPolicy.class, null);
        idx = c.getColumnIndexOrThrow(AlarmDbHelper.COL_OV_NOTIFICATION);
        t.notificationType = c.isNull(idx) ? null
                : AppPrefs.parseEnum(c.getString(idx), AlarmNotificationType.class, null);
        idx = c.getColumnIndexOrThrow(AlarmDbHelper.COL_CUSTOM_RINGTONE);
        t.customRingtonePath = c.isNull(idx) ? null : c.getString(idx);

        t.createdAtMs = c.getLong(c.getColumnIndexOrThrow(AlarmDbHelper.COL_CREATED_AT));
        t.updatedAtMs = c.getLong(c.getColumnIndexOrThrow(AlarmDbHelper.COL_UPDATED_AT));
        t.normalize();
        return t;
    }
}
