package com.vezir.locationalarm.platform.compat;

import android.app.LocaleManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.LocaleList;
import java.util.Locale;

/**
 * API 21-36 uyumlu uygulama ici dil yonetimi.
 * Hem Activity.attachBaseContext hem de Service/Receiver/Notification tarafinda
 * createConfigurationContext ile secili dili tutarli uygular.
 */
public final class LocaleCompat {

    public static final String PREFS_NAME = "vezir_location_alarm_prefs";
    public static final String KEY_LANGUAGE = "app_language";

    public static final String LANG_SYSTEM = "system";
    public static final String LANG_EN = "en";
    public static final String LANG_TR = "tr";

    private LocaleCompat() {
    }

    public static String getSavedLanguage(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String val = sp.getString(KEY_LANGUAGE, LANG_SYSTEM);
        if (LANG_EN.equals(val) || LANG_TR.equals(val)) {
            return val;
        }
        return LANG_SYSTEM;
    }

    public static void setSavedLanguage(Context context, String langCode) {
        String normalized = LANG_SYSTEM;
        if (LANG_EN.equals(langCode) || LANG_TR.equals(langCode)) {
            normalized = langCode;
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LANGUAGE, normalized)
                .apply();
        if (Build.VERSION.SDK_INT >= 33) {
            Api33Impl.setAppLocales(context, normalized);
        }
    }

    public static Locale getEffectiveLocale(Context context) {
        String saved = getSavedLanguage(context);
        if (LANG_EN.equals(saved)) {
            return new Locale("en");
        }
        if (LANG_TR.equals(saved)) {
            return new Locale("tr");
        }
        Configuration sysConfig = Resources.getSystem().getConfiguration();
        if (Build.VERSION.SDK_INT >= 24) {
            return Api24Impl.getPrimaryLocale(sysConfig);
        }
        return getLegacyLocale(sysConfig);
    }

    public static Context wrapContext(Context base) {
        if (base == null) {
            return null;
        }
        String saved = getSavedLanguage(base);
        if (LANG_SYSTEM.equals(saved)) {
            return base;
        }
        Locale target = new Locale(saved);
        Locale.setDefault(target);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        if (Build.VERSION.SDK_INT >= 24) {
            Api24Impl.setLocale(config, target);
        } else {
            setLegacyLocale(config, target);
        }
        if (Build.VERSION.SDK_INT >= 17) {
            config.setLayoutDirection(target);
            return base.createConfigurationContext(config);
        }
        return base;
    }

    @SuppressWarnings("deprecation")
    private static Locale getLegacyLocale(Configuration config) {
        return config.locale != null ? config.locale : Locale.getDefault();
    }

    @SuppressWarnings("deprecation")
    private static void setLegacyLocale(Configuration config, Locale locale) {
        config.locale = locale;
    }

    private static final class Api24Impl {
        static Locale getPrimaryLocale(Configuration config) {
            if (Build.VERSION.SDK_INT >= 24) {
                LocaleList list = config.getLocales();
                if (list != null && !list.isEmpty()) {
                    return list.get(0);
                }
            }
            return Locale.getDefault();
        }

        static void setLocale(Configuration config, Locale locale) {
            if (Build.VERSION.SDK_INT >= 24) {
                config.setLocale(locale);
                config.setLocales(new LocaleList(locale));
            }
        }
    }

    private static final class Api33Impl {
        static void setAppLocales(Context context, String langCode) {
            if (Build.VERSION.SDK_INT >= 33) {
                try {
                    LocaleManager lm = context.getSystemService(LocaleManager.class);
                    if (lm != null) {
                        if (LANG_SYSTEM.equals(langCode)) {
                            lm.setApplicationLocales(LocaleList.getEmptyLocaleList());
                        } else {
                            lm.setApplicationLocales(LocaleList.forLanguageTags(langCode));
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        }
    }
}
