package com.vezir.locationalarm.domain.model;

/**
 * On uyari kurali: ana yaricapin uzerine eklenen X mesafesi (R + X).
 * X 100 m - 2000 m arasindadir; 100 m adimlarla secilir.
 */
public final class PreAlertConfig {
    public static final int MIN_EXTRA_M = 100;
    public static final int MAX_EXTRA_M = 2000;
    public static final int EXTRA_STEP_M = 100;

    public final boolean enabled;
    /** Ana yaricapa eklenecek ek mesafe (X). */
    public final int extraDistanceM;
    public final PreAlertStyle style;

    public PreAlertConfig(boolean enabled, int extraDistanceM, PreAlertStyle style) {
        this.enabled = enabled;
        this.extraDistanceM = clampExtra(extraDistanceM);
        this.style = style != null ? style : PreAlertStyle.GENTLE_VIBRATE;
    }

    public static int clampExtra(int extraM) {
        if (extraM < MIN_EXTRA_M) {
            return MIN_EXTRA_M;
        }
        if (extraM > MAX_EXTRA_M) {
            return MAX_EXTRA_M;
        }
        return extraM;
    }

    /** Toplam on uyari esigi: ana yaricap + ek mesafe. */
    public static int effectiveDistanceM(int radiusM, PreAlertConfig pre) {
        if (pre == null) {
            return radiusM;
        }
        return radiusM + pre.extraDistanceM;
    }

    public PreAlertConfig normalized() {
        return new PreAlertConfig(enabled, extraDistanceM, style);
    }

    public static PreAlertConfig defaultConfig() {
        return new PreAlertConfig(false, 500, PreAlertStyle.GENTLE_VIBRATE);
    }
}
