package com.vezir.locationalarm.platform.compat;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import java.util.Locale;

/**
 * Pil optimizasyonu muafiyet kontrolu ve uretici (OEM) arka plan ayar yonlendirmesi.
 * Play politikasi geregi REQUEST_IGNORE_BATTERY_OPTIMIZATIONS izni istenmez.
 */
public final class BatteryCompat {

    private BatteryCompat() {
    }

    public static boolean isIgnoringBatteryOptimizations(Context context) {
        if (Build.VERSION.SDK_INT >= 23) {
            return Api23Impl.isIgnoring(context);
        }
        return true;
    }

    public static void openBatterySettings(Context context) {
        if (Build.VERSION.SDK_INT >= 23) {
            Intent intent = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (safeStart(context, intent)) {
                return;
            }
        }
        openAppDetailsSettings(context);
    }

    public static void openOemAutostartOrAppSettings(Context context) {
        String pkg = context.getPackageName();
        String m = Build.MANUFACTURER != null ? Build.MANUFACTURER.toLowerCase(Locale.US) : "";
        if (m.contains("xiaomi") || m.contains("redmi") || m.contains("poco")) {
            Intent[] candidates = new Intent[]{
                    new Intent("miui.intent.action.OP_AUTO_START")
                            .addCategory(Intent.CATEGORY_DEFAULT)
                            .putExtra("packageName", pkg),
                    new Intent().setComponent(new ComponentName(
                            "com.miui.securitycenter",
                            "com.miui.permcenter.autostart.AutoStartManagementActivity"))
            };
            for (int i = 0; i < candidates.length; i++) {
                candidates[i].addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (safeStart(context, candidates[i])) {
                    return;
                }
            }
        } else if (m.contains("huawei") || m.contains("honor")) {
            Intent intent = new Intent().setComponent(new ComponentName(
                    "com.huawei.systemmanager",
                    "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (safeStart(context, intent)) {
                return;
            }
        } else if (m.contains("oppo") || m.contains("realme") || m.contains("oneplus")) {
            Intent intent = new Intent().setComponent(new ComponentName(
                    "com.coloros.safecenter",
                    "com.coloros.safecenter.permission.startup.StartupAppListActivity"));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (safeStart(context, intent)) {
                return;
            }
        }
        openAppDetailsSettings(context);
    }

    public static void openAppDetailsSettings(Context context) {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.parse("package:" + context.getPackageName()));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        safeStart(context, intent);
    }

    public static void openLocationSettings(Context context) {
        Intent intent = new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        safeStart(context, intent);
    }

    private static boolean safeStart(Context context, Intent intent) {
        try {
            PackageManager pm = context.getPackageManager();
            if (intent.resolveActivity(pm) != null) {
                context.startActivity(intent);
                return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static final class Api23Impl {
        static boolean isIgnoring(Context context) {
            if (Build.VERSION.SDK_INT >= 23) {
                PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
                return pm != null && pm.isIgnoringBatteryOptimizations(context.getPackageName());
            }
            return true;
        }
    }
}
