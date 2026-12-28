package com.vezir.locationalarm.ui.common;

import android.app.Activity;
import android.app.UiModeManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.Switch;
import android.widget.TextView;
import com.vezir.locationalarm.platform.compat.LocaleCompat;
import java.util.List;

/**
 * Sistem / Acik / Koyu tema tercihine gore WCAG AA uyumlu renk paleti ve
 * tum UI bilesenleri icin tutarli stiller saglar (sifir harici kutuphane).
 */
public final class ThemeHelper {

    public static final String KEY_THEME_MODE = "theme_mode";
    public static final String THEME_SYSTEM = "system";
    public static final String THEME_LIGHT = "light";
    public static final String THEME_DARK = "dark";

    public static final class Palette {
        public final boolean dark;
        public final int pageBg;
        public final int cardBg;
        public final int cardAltBg;
        public final int cardStroke;
        public final int textPrimary;
        public final int textSecondary;
        public final int textAccent;
        public final int accentBg;
        public final int statusOk;
        public final int statusWarn;
        public final int statusError;
        public final int badgeOkBg;
        public final int badgeWarnBg;
        public final int badgeErrorBg;
        public final int badgeInfoBg;
        public final int badgeInfoFg;
        public final int buttonBg;
        public final int buttonText;
        public final int primaryButtonBg;
        public final int primaryButtonText;
        public final int alarmBg;
        public final int alarmAccent;

        private Palette(boolean dark) {
            this.dark = dark;
            if (dark) {
                this.pageBg = Color.parseColor("#0F172A");
                this.cardBg = Color.parseColor("#1E293B");
                this.cardAltBg = Color.parseColor("#162032");
                this.cardStroke = Color.parseColor("#334155");
                this.textPrimary = Color.parseColor("#F1F5F9");
                this.textSecondary = Color.parseColor("#94A3B8");
                this.textAccent = Color.parseColor("#93C5FD");
                this.accentBg = Color.parseColor("#172554");
                this.statusOk = Color.parseColor("#4ADE80");
                this.statusWarn = Color.parseColor("#FCD34D");
                this.statusError = Color.parseColor("#F87171");
                this.badgeOkBg = Color.parseColor("#14532D");
                this.badgeWarnBg = Color.parseColor("#422006");
                this.badgeErrorBg = Color.parseColor("#450A0A");
                this.badgeInfoBg = Color.parseColor("#1E3A8A");
                this.badgeInfoFg = Color.parseColor("#DBEAFE");
                this.buttonBg = Color.parseColor("#334155");
                this.buttonText = Color.parseColor("#F1F5F9");
                this.primaryButtonBg = Color.parseColor("#2563EB");
                this.primaryButtonText = Color.WHITE;
                this.alarmBg = Color.parseColor("#0B2A3C");
                this.alarmAccent = Color.parseColor("#F4D06F");
            } else {
                this.pageBg = Color.parseColor("#F3F5F8");
                this.cardBg = Color.WHITE;
                this.cardAltBg = Color.parseColor("#F8FAFC");
                this.cardStroke = Color.parseColor("#CBD5E1");
                this.textPrimary = Color.parseColor("#0F172A");
                this.textSecondary = Color.parseColor("#475569");
                this.textAccent = Color.parseColor("#0F4C81");
                this.accentBg = Color.parseColor("#E6F0FA");
                this.statusOk = Color.parseColor("#166534");
                this.statusWarn = Color.parseColor("#92400E");
                this.statusError = Color.parseColor("#991B1B");
                this.badgeOkBg = Color.parseColor("#DCFCE7");
                this.badgeWarnBg = Color.parseColor("#FEF3C7");
                this.badgeErrorBg = Color.parseColor("#FEE2E2");
                this.badgeInfoBg = Color.parseColor("#DBEAFE");
                this.badgeInfoFg = Color.parseColor("#1E40AF");
                this.buttonBg = Color.parseColor("#E2E8F0");
                this.buttonText = Color.parseColor("#0F172A");
                this.primaryButtonBg = Color.parseColor("#0F4C81");
                this.primaryButtonText = Color.WHITE;
                this.alarmBg = Color.parseColor("#0F3D5E");
                this.alarmAccent = Color.parseColor("#F4D06F");
            }
        }
    }

    private ThemeHelper() {
    }

    public static String getThemeMode(Context context) {
        String val = context.getSharedPreferences(LocaleCompat.PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_THEME_MODE, THEME_SYSTEM);
        if (THEME_LIGHT.equals(val) || THEME_DARK.equals(val)) {
            return val;
        }
        return THEME_SYSTEM;
    }

    public static void setThemeMode(Context context, String mode) {
        String normalized = THEME_SYSTEM;
        if (THEME_LIGHT.equals(mode) || THEME_DARK.equals(mode)) {
            normalized = mode;
        }
        context.getSharedPreferences(LocaleCompat.PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_THEME_MODE, normalized)
                .apply();
        if (Build.VERSION.SDK_INT >= 31) {
            Api31Impl.applyNightMode(context, normalized);
        }
    }

    public static boolean isDark(Context context) {
        String mode = getThemeMode(context);
        if (THEME_DARK.equals(mode)) {
            return true;
        }
        if (THEME_LIGHT.equals(mode)) {
            return false;
        }
        int nightFlags = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return nightFlags == Configuration.UI_MODE_NIGHT_YES;
    }

    public static void applyActivityTheme(Activity activity) {
        if (isDark(activity)) {
            activity.setTheme(android.R.style.Theme_DeviceDefault);
        } else {
            activity.setTheme(android.R.style.Theme_DeviceDefault_Light_DarkActionBar);
        }
    }

    public static Palette getPalette(Context context) {
        return new Palette(isDark(context));
    }

    public static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable roundedRect(int fillColor, int strokeColor, int strokePx, float radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(radiusPx);
        if (strokePx > 0) {
            gd.setStroke(strokePx, strokeColor);
        }
        return gd;
    }

    public static void styleCard(View view, Palette pal) {
        view.setBackground(roundedRect(
                pal.cardBg, pal.cardStroke, dp(view.getContext(), 1), dp(view.getContext(), 12)));
    }

    public static void styleAltCard(View view, Palette pal) {
        view.setBackground(roundedRect(
                pal.cardAltBg, pal.cardStroke, dp(view.getContext(), 1), dp(view.getContext(), 10)));
    }

    public static void styleTintedBox(View view, int fillColor, int strokeColor, int radiusDp) {
        view.setBackground(roundedRect(
                fillColor, strokeColor, dp(view.getContext(), 1), dp(view.getContext(), radiusDp)));
    }

    public static void styleBadge(TextView tv, int bgColor, int fgColor) {
        tv.setTextColor(fgColor);
        tv.setBackground(roundedRect(bgColor, Color.TRANSPARENT, 0, dp(tv.getContext(), 12)));
        int h = dp(tv.getContext(), 10);
        int v = dp(tv.getContext(), 4);
        tv.setPadding(h, v, h, v);
    }

    public static void styleButton(Button btn, Palette pal) {
        btn.setAllCaps(false);
        btn.setBackground(roundedRect(
                pal.buttonBg, pal.cardStroke, dp(btn.getContext(), 1), dp(btn.getContext(), 8)));
        btn.setTextColor(pal.buttonText);
        if (Build.VERSION.SDK_INT >= 21) {
            btn.setStateListAnimator(null);
        }
    }

    public static void stylePrimaryButton(Button btn, Palette pal) {
        btn.setAllCaps(false);
        btn.setBackground(roundedRect(
                pal.primaryButtonBg, Color.TRANSPARENT, 0, dp(btn.getContext(), 8)));
        btn.setTextColor(pal.primaryButtonText);
        if (Build.VERSION.SDK_INT >= 21) {
            btn.setStateListAnimator(null);
        }
    }

    public static void styleDangerButton(Button btn, Palette pal) {
        btn.setAllCaps(false);
        btn.setBackground(roundedRect(
                pal.badgeErrorBg, pal.statusError, dp(btn.getContext(), 1), dp(btn.getContext(), 8)));
        btn.setTextColor(pal.statusError);
        if (Build.VERSION.SDK_INT >= 21) {
            btn.setStateListAnimator(null);
        }
    }

    public static void styleInput(EditText et, Palette pal) {
        et.setTextColor(pal.textPrimary);
        et.setHintTextColor(pal.textSecondary);
        et.setBackground(roundedRect(
                pal.cardAltBg, pal.cardStroke, dp(et.getContext(), 1), dp(et.getContext(), 8)));
        int h = dp(et.getContext(), 12);
        int v = dp(et.getContext(), 10);
        et.setPadding(h, v, h, v);
    }

    public static void styleCheckBox(CheckBox cb, Palette pal) {
        cb.setTextColor(pal.textPrimary);
    }

    public static void styleRadioButton(RadioButton rb, Palette pal) {
        rb.setTextColor(pal.textPrimary);
    }

    public static void styleSwitch(Switch sw, Palette pal) {
        sw.setTextColor(pal.textPrimary);
    }

    public static <T> ArrayAdapter<T> makeSpinnerAdapter(Context context, List<T> items, final Palette pal) {
        ArrayAdapter<T> adapter = new ArrayAdapter<T>(context, android.R.layout.simple_spinner_item, items) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                if (v instanceof TextView) {
                    ((TextView) v).setTextColor(pal.textPrimary);
                }
                return v;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                View v = super.getDropDownView(position, convertView, parent);
                v.setBackgroundColor(pal.cardBg);
                if (v instanceof TextView) {
                    ((TextView) v).setTextColor(pal.textPrimary);
                }
                return v;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return adapter;
    }

    private static final class Api31Impl {
        static void applyNightMode(Context context, String mode) {
            if (Build.VERSION.SDK_INT >= 31) {
                try {
                    UiModeManager um = (UiModeManager) context.getSystemService(Context.UI_MODE_SERVICE);
                    if (um == null) {
                        return;
                    }
                    if (THEME_DARK.equals(mode)) {
                        um.setApplicationNightMode(UiModeManager.MODE_NIGHT_YES);
                    } else if (THEME_LIGHT.equals(mode)) {
                        um.setApplicationNightMode(UiModeManager.MODE_NIGHT_NO);
                    } else {
                        um.setApplicationNightMode(UiModeManager.MODE_NIGHT_AUTO);
                    }
                } catch (Exception ignored) {
                }
            }
        }
    }
}
