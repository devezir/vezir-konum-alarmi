package com.vezir.locationalarm.data.local;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/**
 * Yerel SQLite veritabani: alarm_targets ve aktif oturum kurtarma (tracking_session).
 */
public final class AlarmDbHelper extends SQLiteOpenHelper {

    public static final String DB_NAME = "vezir_location_alarm.db";
    public static final int DB_VERSION = 2;

    public static final String TABLE_TARGETS = "alarm_targets";
    public static final String TABLE_SESSION = "tracking_session";

    public static final String COL_ID = "id";
    public static final String COL_NAME = "name";
    public static final String COL_NOTE = "note";
    public static final String COL_LAT = "lat";
    public static final String COL_LON = "lon";
    public static final String COL_ACTIVE = "active";
    public static final String COL_TRIGGER_MODE = "trigger_mode";
    public static final String COL_TRIGGER_METRIC = "trigger_metric";
    public static final String COL_RADIUS_M = "radius_m";
    public static final String COL_ETA_SEC = "eta_sec";
    public static final String COL_PRE_ENABLED = "pre_enabled";
    public static final String COL_PRE_DIST_M = "pre_dist_m";
    public static final String COL_PRE_ETA_SEC = "pre_eta_sec";
    public static final String COL_PRE_STYLE = "pre_style";
    public static final String COL_SIG_LOSS_ENABLED = "sig_loss_enabled";
    public static final String COL_SIG_LOSS_SEC = "sig_loss_sec";
    public static final String COL_FALLBACK_ENABLED = "fallback_enabled";
    public static final String COL_FALLBACK_MIN = "fallback_min";
    public static final String COL_FALLBACK_ORIGIN = "fallback_origin";
    public static final String COL_OV_AUDIO = "ov_audio_policy";
    public static final String COL_OV_HS_NET_ENABLED = "ov_hs_net_enabled";
    public static final String COL_OV_HS_NET_SEC = "ov_hs_net_sec";
    public static final String COL_OV_FADE_ENABLED = "ov_fade_enabled";
    public static final String COL_OV_FADE_SEC = "ov_fade_sec";
    public static final String COL_OV_DISMISS = "ov_dismiss_mode";
    public static final String COL_OV_REARM = "ov_rearm_policy";
    public static final String COL_OV_NOTIFICATION = "ov_notification_type";
    public static final String COL_CUSTOM_RINGTONE = "custom_ringtone_path";
    public static final String COL_CREATED_AT = "created_at_ms";
    public static final String COL_UPDATED_AT = "updated_at_ms";

    public static final String COL_SESS_KEY = "sess_key";
    public static final String COL_SESS_VAL = "sess_val";

    public AlarmDbHelper(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE_TARGETS + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COL_NAME + " TEXT NOT NULL,"
                + COL_NOTE + " TEXT,"
                + COL_LAT + " REAL NOT NULL,"
                + COL_LON + " REAL NOT NULL,"
                + COL_ACTIVE + " INTEGER NOT NULL DEFAULT 1,"
                + COL_TRIGGER_MODE + " TEXT NOT NULL,"
                + COL_TRIGGER_METRIC + " TEXT NOT NULL,"
                + COL_RADIUS_M + " INTEGER NOT NULL,"
                + COL_ETA_SEC + " INTEGER NOT NULL,"
                + COL_PRE_ENABLED + " INTEGER NOT NULL DEFAULT 0,"
                + COL_PRE_DIST_M + " INTEGER NOT NULL,"
                + COL_PRE_ETA_SEC + " INTEGER NOT NULL,"
                + COL_PRE_STYLE + " TEXT NOT NULL,"
                + COL_SIG_LOSS_ENABLED + " INTEGER NOT NULL DEFAULT 0,"
                + COL_SIG_LOSS_SEC + " INTEGER NOT NULL,"
                + COL_FALLBACK_ENABLED + " INTEGER NOT NULL DEFAULT 0,"
                + COL_FALLBACK_MIN + " INTEGER NOT NULL,"
                + COL_FALLBACK_ORIGIN + " TEXT NOT NULL,"
                + COL_OV_AUDIO + " TEXT,"
                + COL_OV_HS_NET_ENABLED + " INTEGER,"
                + COL_OV_HS_NET_SEC + " INTEGER,"
                + COL_OV_FADE_ENABLED + " INTEGER,"
                + COL_OV_FADE_SEC + " INTEGER,"
                + COL_OV_DISMISS + " TEXT,"
                + COL_OV_REARM + " TEXT,"
                + COL_OV_NOTIFICATION + " TEXT,"
                + COL_CUSTOM_RINGTONE + " TEXT,"
                + COL_CREATED_AT + " INTEGER NOT NULL,"
                + COL_UPDATED_AT + " INTEGER NOT NULL"
                + ");");

        db.execSQL("CREATE TABLE " + TABLE_SESSION + " ("
                + COL_SESS_KEY + " TEXT PRIMARY KEY,"
                + COL_SESS_VAL + " TEXT"
                + ");");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            // v2: yaricap 100 m - 2000 m araligina cekilir; eski mutlak on uyari mesafesi
            // R + X modeline donusturulur (X = clamp(eskiMesafe - R, 100, 2000)).
            db.execSQL("ALTER TABLE " + TABLE_TARGETS + " ADD COLUMN " + COL_OV_NOTIFICATION + " TEXT");
            db.execSQL("UPDATE " + TABLE_TARGETS
                    + " SET " + COL_RADIUS_M + " = MIN(2000, MAX(100, " + COL_RADIUS_M + "))");
            db.execSQL("UPDATE " + TABLE_TARGETS
                    + " SET " + COL_PRE_DIST_M + " = MIN(2000, MAX(100, " + COL_PRE_DIST_M + " - " + COL_RADIUS_M + ")),"
                    + " " + COL_PRE_ETA_SEC + " = 0");
        }
    }
}
