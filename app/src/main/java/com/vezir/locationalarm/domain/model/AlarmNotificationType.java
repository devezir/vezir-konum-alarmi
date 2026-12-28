package com.vezir.locationalarm.domain.model;

/**
 * Kullaniciya sunulan alarm bildirim/ses geri bildirim turu.
 * Hem on uyari hem de ana alarm tercihlerinde kullanilabilir.
 */
public enum AlarmNotificationType {
    SOUND_AND_VIBRATE,
    SOUND_ONLY,
    VIBRATE_ONLY
}
