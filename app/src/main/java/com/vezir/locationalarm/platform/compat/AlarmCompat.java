package com.vezir.locationalarm.platform.compat;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;

/**
 * 10/30/60 sn test tatbikati ve erteleme (snooze) icin ELAPSED_REALTIME_WAKEUP
 * tabanli AlarmManager uyumluluk katmani.
 */
public final class AlarmCompat {

    private AlarmCompat() {
    }

    public static boolean canScheduleExactAlarms(Context context) {
        if (Build.VERSION.SDK_INT >= 31) {
            return Api31Impl.canScheduleExact(context);
        }
        return true;
    }

    public static void openExactAlarmSettings(Context context) {
        if (Build.VERSION.SDK_INT >= 31) {
            Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
            intent.setData(Uri.parse("package:" + context.getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                context.startActivity(intent);
            } catch (Exception ignored) {
            }
        }
    }

    public static boolean scheduleElapsed(Context context, long delayMs, PendingIntent operation) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null || operation == null) {
            return false;
        }
        long triggerAtElapsed = SystemClock.elapsedRealtime() + Math.max(1000L, delayMs);
        boolean exactAllowed = canScheduleExactAlarms(context);
        if (!exactAllowed) {
            if (Build.VERSION.SDK_INT >= 23) {
                Api23Impl.setAndAllowWhileIdle(am, triggerAtElapsed, operation);
            } else {
                am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAtElapsed, operation);
            }
            return false;
        }
        if (Build.VERSION.SDK_INT >= 23) {
            Api23Impl.setExactAndAllowWhileIdle(am, triggerAtElapsed, operation);
        } else if (Build.VERSION.SDK_INT >= 19) {
            am.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAtElapsed, operation);
        } else {
            am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAtElapsed, operation);
        }
        return true;
    }

    public static void cancel(Context context, PendingIntent operation) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am != null && operation != null) {
            try {
                am.cancel(operation);
            } catch (Exception ignored) {
            }
        }
    }

    public static int immutableFlag() {
        if (Build.VERSION.SDK_INT >= 23) {
            return PendingIntent.FLAG_IMMUTABLE;
        }
        return 0;
    }

    private static final class Api23Impl {
        static void setAndAllowWhileIdle(AlarmManager am, long triggerAtElapsed, PendingIntent pi) {
            if (Build.VERSION.SDK_INT >= 23) {
                am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAtElapsed, pi);
            }
        }

        static void setExactAndAllowWhileIdle(AlarmManager am, long triggerAtElapsed, PendingIntent pi) {
            if (Build.VERSION.SDK_INT >= 23) {
                am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAtElapsed, pi);
            }
        }
    }

    private static final class Api31Impl {
        static boolean canScheduleExact(Context context) {
            if (Build.VERSION.SDK_INT >= 31) {
                AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
                return am != null && am.canScheduleExactAlarms();
            }
            return true;
        }
    }
}
