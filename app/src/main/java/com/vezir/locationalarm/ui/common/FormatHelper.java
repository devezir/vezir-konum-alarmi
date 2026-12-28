package com.vezir.locationalarm.ui.common;

import android.content.Context;
import com.vezir.locationalarm.R;
import com.vezir.locationalarm.domain.model.UnitSystem;
import com.vezir.locationalarm.platform.compat.LocaleCompat;
import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Secili dil ve olcu birimine gore mesafe, hiz, ETA, koordinat ve tarih formatlar.
 */
public final class FormatHelper {

    private static final double METERS_PER_FOOT = 0.3048;
    private static final double METERS_PER_MILE = 1609.344;

    private FormatHelper() {
    }

    public static boolean isImperial(Context context, UnitSystem system) {
        if (system == UnitSystem.IMPERIAL) {
            return true;
        }
        if (system == UnitSystem.METRIC) {
            return false;
        }
        Locale loc = LocaleCompat.getEffectiveLocale(context);
        String c = loc.getCountry();
        return "US".equalsIgnoreCase(c) || "LR".equalsIgnoreCase(c) || "MM".equalsIgnoreCase(c);
    }

    public static String formatDistance(Context context, double meters, UnitSystem system) {
        Locale loc = LocaleCompat.getEffectiveLocale(context);
        double d = Math.max(0.0, meters);
        if (isImperial(context, system)) {
            double miles = d / METERS_PER_MILE;
            if (miles >= 0.2) {
                return String.format(loc, "%.2f %s", miles, context.getString(R.string.unit_mi));
            }
            long feet = Math.round(d / METERS_PER_FOOT);
            return String.format(loc, "%d %s", feet, context.getString(R.string.unit_ft));
        }
        if (d >= 1000.0) {
            return String.format(loc, "%.2f %s", d / 1000.0, context.getString(R.string.unit_km));
        }
        return String.format(loc, "%d %s", Math.round(d), context.getString(R.string.unit_m));
    }

    public static String formatSpeed(Context context, double mps, UnitSystem system) {
        Locale loc = LocaleCompat.getEffectiveLocale(context);
        double v = Math.max(0.0, mps);
        if (isImperial(context, system)) {
            double mph = v * 2.23693629;
            return String.format(loc, "%.1f %s", mph, context.getString(R.string.unit_mph));
        }
        double kmh = v * 3.6;
        return String.format(loc, "%.1f %s", kmh, context.getString(R.string.unit_kmh));
    }

    public static String formatEta(Context context, long etaSec) {
        if (etaSec < 0) {
            return context.getString(R.string.value_dash);
        }
        if (etaSec < 60) {
            return context.getString(R.string.eta_seconds_format, (int) etaSec);
        }
        long mins = Math.round(etaSec / 60.0);
        if (mins < 60) {
            return context.getString(R.string.eta_minutes_format, (int) mins);
        }
        long hours = mins / 60;
        long rem = mins % 60;
        return context.getString(R.string.eta_hours_minutes_format, (int) hours, (int) rem);
    }

    public static String formatCoords(Context context, double lat, double lon) {
        Locale loc = Locale.US;
        return String.format(loc, "%.5f, %.5f", lat, lon);
    }

    public static String formatTime(Context context, long wallTimeMs) {
        if (wallTimeMs <= 0) {
            return context.getString(R.string.value_dash);
        }
        Locale loc = LocaleCompat.getEffectiveLocale(context);
        DateFormat df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM, loc);
        return df.format(new Date(wallTimeMs));
    }

    public static String formatClockTime(Context context, long wallTimeMs) {
        if (wallTimeMs <= 0) {
            return context.getString(R.string.value_dash);
        }
        Locale loc = LocaleCompat.getEffectiveLocale(context);
        DateFormat df = DateFormat.getTimeInstance(DateFormat.MEDIUM, loc);
        return df.format(new Date(wallTimeMs));
    }
}
