package com.vezir.locationalarm.data.local;

import android.content.Context;
import android.content.SharedPreferences;
import com.vezir.locationalarm.domain.model.AlarmNotificationType;
import com.vezir.locationalarm.domain.model.AlarmTarget;
import com.vezir.locationalarm.domain.model.AudioPolicy;
import com.vezir.locationalarm.domain.model.DismissMode;
import com.vezir.locationalarm.domain.model.RearmPolicy;
import com.vezir.locationalarm.domain.model.SnoozeMode;
import com.vezir.locationalarm.domain.model.UnitSystem;
import com.vezir.locationalarm.platform.compat.LocaleCompat;

/**
 * Genel uygulama varsayilanlari ve kullanici tercihleri (SharedPreferences).
 */
public final class AppPrefs {

    private static final String KEY_DEFAULT_AUDIO = "def_audio_policy";
    private static final String KEY_DEFAULT_HEADSET_SAFETY = "def_headset_safety_enabled";
    private static final String KEY_DEFAULT_HEADSET_SAFETY_SEC = "def_headset_safety_sec";
    private static final String KEY_DEFAULT_FADE_IN = "def_fade_in_enabled";
    private static final String KEY_DEFAULT_FADE_IN_SEC = "def_fade_in_sec";
    private static final String KEY_DEFAULT_DISMISS = "def_dismiss_mode";
    private static final String KEY_DEFAULT_REARM = "def_rearm_policy";
    private static final String KEY_DEFAULT_NOTIFICATION_TYPE = "def_notification_type";
    private static final String KEY_SNOOZE_MODE = "snooze_mode";
    private static final String KEY_UNIT_SYSTEM = "unit_system";
    private static final String KEY_LAST_DRILL_MS = "last_drill_success_ms";
    private static final String KEY_REBOOT_STOPPED_FLAG = "reboot_stopped_flag";
    private static final String KEY_TILE_URL_TEMPLATE = "map_tile_url_template";

    private final SharedPreferences sp;

    public AppPrefs(Context context) {
        this.sp = context.getApplicationContext()
                .getSharedPreferences(LocaleCompat.PREFS_NAME, Context.MODE_PRIVATE);
    }

    public AudioPolicy getDefaultAudioPolicy() {
        return parseEnum(sp.getString(KEY_DEFAULT_AUDIO, null), AudioPolicy.class, AudioPolicy.SPEAKER_AND_VIBRATE);
    }

    public void setDefaultAudioPolicy(AudioPolicy policy) {
        sp.edit().putString(KEY_DEFAULT_AUDIO, (policy != null ? policy : AudioPolicy.SPEAKER_AND_VIBRATE).name()).apply();
    }

    public boolean isDefaultHeadsetSafetyEnabled() {
        return sp.getBoolean(KEY_DEFAULT_HEADSET_SAFETY, true);
    }

    public void setDefaultHeadsetSafetyEnabled(boolean enabled) {
        sp.edit().putBoolean(KEY_DEFAULT_HEADSET_SAFETY, enabled).apply();
    }

    public int getDefaultHeadsetSafetySec() {
        return sp.getInt(KEY_DEFAULT_HEADSET_SAFETY_SEC, 30);
    }

    public void setDefaultHeadsetSafetySec(int sec) {
        sp.edit().putInt(KEY_DEFAULT_HEADSET_SAFETY_SEC, AlarmTarget.clampHeadsetSafetySec(sec)).apply();
    }

    public boolean isDefaultFadeInEnabled() {
        return sp.getBoolean(KEY_DEFAULT_FADE_IN, true);
    }

    public void setDefaultFadeInEnabled(boolean enabled) {
        sp.edit().putBoolean(KEY_DEFAULT_FADE_IN, enabled).apply();
    }

    public int getDefaultFadeInSec() {
        return AlarmTarget.clampFadeInSec(sp.getInt(KEY_DEFAULT_FADE_IN_SEC, 15));
    }

    public void setDefaultFadeInSec(int sec) {
        sp.edit().putInt(KEY_DEFAULT_FADE_IN_SEC, AlarmTarget.clampFadeInSec(sec)).apply();
    }

    public DismissMode getDefaultDismissMode() {
        return parseEnum(sp.getString(KEY_DEFAULT_DISMISS, null), DismissMode.class, DismissMode.SLIDE);
    }

    public void setDefaultDismissMode(DismissMode mode) {
        sp.edit().putString(KEY_DEFAULT_DISMISS, (mode != null ? mode : DismissMode.SLIDE).name()).apply();
    }

    public RearmPolicy getDefaultRearmPolicy() {
        return parseEnum(sp.getString(KEY_DEFAULT_REARM, null), RearmPolicy.class, RearmPolicy.REUSABLE);
    }

    public void setDefaultRearmPolicy(RearmPolicy policy) {
        sp.edit().putString(KEY_DEFAULT_REARM, (policy != null ? policy : RearmPolicy.REUSABLE).name()).apply();
    }

    public AlarmNotificationType getDefaultNotificationType() {
        return parseEnum(sp.getString(KEY_DEFAULT_NOTIFICATION_TYPE, null),
                AlarmNotificationType.class, AlarmNotificationType.SOUND_AND_VIBRATE);
    }

    public void setDefaultNotificationType(AlarmNotificationType type) {
        sp.edit().putString(KEY_DEFAULT_NOTIFICATION_TYPE,
                (type != null ? type : AlarmNotificationType.SOUND_AND_VIBRATE).name()).apply();
    }

    public SnoozeMode getSnoozeMode() {
        return parseEnum(sp.getString(KEY_SNOOZE_MODE, null), SnoozeMode.class, SnoozeMode.DURATION);
    }

    public void setSnoozeMode(SnoozeMode mode) {
        sp.edit().putString(KEY_SNOOZE_MODE, (mode != null ? mode : SnoozeMode.DURATION).name()).apply();
    }

    public UnitSystem getUnitSystem() {
        return parseEnum(sp.getString(KEY_UNIT_SYSTEM, null), UnitSystem.class, UnitSystem.AUTO);
    }

    public void setUnitSystem(UnitSystem unitSystem) {
        sp.edit().putString(KEY_UNIT_SYSTEM, (unitSystem != null ? unitSystem : UnitSystem.AUTO).name()).apply();
    }

    public long getLastDrillSuccessMs() {
        return sp.getLong(KEY_LAST_DRILL_MS, 0L);
    }

    public void setLastDrillSuccessMs(long timeMs) {
        sp.edit().putLong(KEY_LAST_DRILL_MS, timeMs).apply();
    }

    public boolean isRebootStoppedFlag() {
        return sp.getBoolean(KEY_REBOOT_STOPPED_FLAG, false);
    }

    public void setRebootStoppedFlag(boolean flag) {
        sp.edit().putBoolean(KEY_REBOOT_STOPPED_FLAG, flag).apply();
    }

    public String getTileUrlTemplate() {
        return sp.getString(KEY_TILE_URL_TEMPLATE, "");
    }

    public void setTileUrlTemplate(String urlTemplate) {
        sp.edit().putString(KEY_TILE_URL_TEMPLATE, urlTemplate != null ? urlTemplate.trim() : "").apply();
    }

    // Hedef override varsa onu, yoksa genel varsayilani dondurur
    public AudioPolicy resolveAudioPolicy(AlarmTarget target) {
        return (target != null && target.audioPolicy != null) ? target.audioPolicy : getDefaultAudioPolicy();
    }

    public boolean resolveHeadsetSafetyEnabled(AlarmTarget target) {
        return (target != null && target.headsetSafetyNetEnabled != null)
                ? target.headsetSafetyNetEnabled.booleanValue()
                : isDefaultHeadsetSafetyEnabled();
    }

    public int resolveHeadsetSafetySec(AlarmTarget target) {
        return (target != null && target.headsetSafetyNetSec != null)
                ? target.headsetSafetyNetSec.intValue()
                : getDefaultHeadsetSafetySec();
    }

    public boolean resolveFadeInEnabled(AlarmTarget target) {
        return (target != null && target.fadeInEnabled != null)
                ? target.fadeInEnabled.booleanValue()
                : isDefaultFadeInEnabled();
    }

    public int resolveFadeInSec(AlarmTarget target) {
        return (target != null && target.fadeInSec != null)
                ? target.fadeInSec.intValue()
                : getDefaultFadeInSec();
    }

    public DismissMode resolveDismissMode(AlarmTarget target) {
        return (target != null && target.dismissMode != null) ? target.dismissMode : getDefaultDismissMode();
    }

    public RearmPolicy resolveRearmPolicy(AlarmTarget target) {
        return (target != null && target.rearmPolicy != null) ? target.rearmPolicy : getDefaultRearmPolicy();
    }

    public AlarmNotificationType resolveNotificationType(AlarmTarget target) {
        return (target != null && target.notificationType != null)
                ? target.notificationType
                : getDefaultNotificationType();
    }

    public static <E extends Enum<E>> E parseEnum(String name, Class<E> enumClass, E fallback) {
        if (name == null || name.isEmpty()) {
            return fallback;
        }
        try {
            return Enum.valueOf(enumClass, name);
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }
}
