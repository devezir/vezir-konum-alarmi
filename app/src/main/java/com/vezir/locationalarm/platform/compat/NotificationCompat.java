package com.vezir.locationalarm.platform.compat;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import com.vezir.locationalarm.R;
import com.vezir.locationalarm.domain.model.PreAlertStyle;
import com.vezir.locationalarm.platform.receiver.TrackingActionReceiver;
import com.vezir.locationalarm.ui.alarm.AlarmRingActivity;
import com.vezir.locationalarm.ui.main.MainActivity;

/**
 * Bildirim kanallari (aktif takip, on uyari sesli/sessiz, ana alarm, tunel uyarisi,
 * tatbikat ve bilgi/servis) ile bildirim olusturma yardimcilari.
 * Kanal olusturma yalnizca uygun giris noktalarindan (servis onCreate, paket guncelleme,
 * ayarlar, acilis/tatbikat) cagrilir; her bildirimde yeniden calismaz.
 * Tum metinler LocaleCompat.wrapContext uzerinden secili dile gore olusturulur.
 */
public final class NotificationCompat {

    public static final String CHANNEL_TRACKING = "vezir_loc_tracking";
    /** Sesli (kisa bildirim sesi) on uyari kanali. */
    public static final String CHANNEL_PRE_ALERT = "vezir_loc_pre_alert";
    /** Sessiz / yalnizca manuel titresimli on uyari kanali. */
    public static final String CHANNEL_PRE_ALERT_SILENT = "vezir_loc_pre_alert_silent";
    public static final String CHANNEL_ALARM = "vezir_loc_alarm";
    public static final String CHANNEL_TUNNEL = "vezir_loc_tunnel";
    public static final String CHANNEL_DRILL = "vezir_loc_drill";
    /** Yeniden baslatma gibi bilgi ve durum bildirimleri. */
    public static final String CHANNEL_INFO = "vezir_loc_info";

    public static final int NOTIF_ID_TRACKING = 1001;
    public static final int NOTIF_ID_ALARM = 1002;
    public static final int NOTIF_ID_TUNNEL = 1004;
    public static final int NOTIF_ID_REBOOT = 1005;
    /** Hedef bazli on uyari ID araligi: 11000 - 18999. */
    public static final int NOTIF_ID_PRE_ALERT_BASE = 11000;
    private static final int PRE_ALERT_ID_SPAN = 8000;

    private NotificationCompat() {
    }

    public static int preAlertNotifId(long targetId) {
        long v = targetId < 0 ? -targetId : targetId;
        return NOTIF_ID_PRE_ALERT_BASE + (int) (v % PRE_ALERT_ID_SPAN);
    }

    public static boolean areNotificationsAllowed(Context context) {
        if (Build.VERSION.SDK_INT >= 33) {
            if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        if (Build.VERSION.SDK_INT >= 24) {
            return Api24Impl.areEnabled(context);
        }
        return true;
    }

    public static boolean canUseFullScreenIntent(Context context) {
        if (Build.VERSION.SDK_INT >= 34) {
            return Api34Impl.canUseFsi(context);
        }
        return true;
    }

    public static void openNotificationSettings(Context context) {
        Intent intent = new Intent();
        if (Build.VERSION.SDK_INT >= 26) {
            intent.setAction(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.getPackageName());
        } else {
            intent.setAction(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + context.getPackageName()));
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
        } catch (Exception ignored) {
        }
    }

    public static void openFullScreenIntentSettings(Context context) {
        if (Build.VERSION.SDK_INT >= 34) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT);
            intent.setData(Uri.parse("package:" + context.getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                context.startActivity(intent);
                return;
            } catch (Exception ignored) {
            }
        }
        openNotificationSettings(context);
    }

    public static void ensureChannels(Context rawContext) {
        if (Build.VERSION.SDK_INT >= 26) {
            Context ctx = LocaleCompat.wrapContext(rawContext);
            Api26Impl.ensureChannels(ctx);
        }
    }

    public static Notification buildTrackingNotification(Context rawContext, String title, String text) {
        Context ctx = LocaleCompat.wrapContext(rawContext);

        Intent openMain = new Intent(ctx, MainActivity.class);
        openMain.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentPi = PendingIntent.getActivity(
                ctx, 10, openMain, PendingIntent.FLAG_UPDATE_CURRENT | AlarmCompat.immutableFlag());

        Intent stopIntent = new Intent(ctx, TrackingActionReceiver.class);
        stopIntent.setAction(TrackingActionReceiver.ACTION_STOP_TRACKING);
        PendingIntent stopPi = PendingIntent.getBroadcast(
                ctx, 11, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT | AlarmCompat.immutableFlag());

        Notification.Builder b = newBuilder(ctx, CHANNEL_TRACKING)
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(contentPi)
                .addAction(android.R.drawable.ic_media_pause,
                        ctx.getString(R.string.notif_action_stop), stopPi);

        if (Build.VERSION.SDK_INT >= 21) {
            b.setCategory(Notification.CATEGORY_SERVICE);
        }
        return b.build();
    }

    public static Notification buildAlarmNotification(Context rawContext,
                                                      String title,
                                                      String message,
                                                      long targetId,
                                                      boolean isDrill,
                                                      int queuedMore) {
        Context ctx = LocaleCompat.wrapContext(rawContext);
        String channelId = isDrill ? CHANNEL_DRILL : CHANNEL_ALARM;

        Intent ringIntent = new Intent(ctx, AlarmRingActivity.class);
        ringIntent.putExtra(AlarmRingActivity.EXTRA_TARGET_ID, targetId);
        ringIntent.putExtra(AlarmRingActivity.EXTRA_TITLE, title);
        ringIntent.putExtra(AlarmRingActivity.EXTRA_MESSAGE, message);
        ringIntent.putExtra(AlarmRingActivity.EXTRA_IS_DRILL, isDrill);
        ringIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);

        PendingIntent fsiPi = PendingIntent.getActivity(
                ctx, 20, ringIntent, PendingIntent.FLAG_UPDATE_CURRENT | AlarmCompat.immutableFlag());

        Intent dismissIntent = new Intent(ctx, TrackingActionReceiver.class);
        dismissIntent.setAction(TrackingActionReceiver.ACTION_DISMISS_ALARM);
        dismissIntent.putExtra(AlarmRingActivity.EXTRA_TARGET_ID, targetId);
        PendingIntent dismissPi = PendingIntent.getBroadcast(
                ctx, 21, dismissIntent, PendingIntent.FLAG_UPDATE_CURRENT | AlarmCompat.immutableFlag());

        Intent completeIntent = new Intent(ctx, TrackingActionReceiver.class);
        completeIntent.setAction(TrackingActionReceiver.ACTION_COMPLETE_TARGET);
        completeIntent.putExtra(AlarmRingActivity.EXTRA_TARGET_ID, targetId);
        PendingIntent completePi = PendingIntent.getBroadcast(
                ctx, 22, completeIntent, PendingIntent.FLAG_UPDATE_CURRENT | AlarmCompat.immutableFlag());

        String fullText = message != null ? message : "";
        if (queuedMore > 0) {
            fullText = fullText + " • " + ctx.getString(R.string.notif_queued_more, queuedMore);
        }

        Notification.Builder b = newBuilder(ctx, channelId)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title)
                .setContentText(fullText)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(fsiPi)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel,
                        ctx.getString(R.string.notif_action_dismiss), dismissPi);

        if (!isDrill) {
            b.addAction(android.R.drawable.ic_menu_directions,
                    ctx.getString(R.string.notif_action_complete), completePi);
        }

        if (Build.VERSION.SDK_INT >= 21) {
            b.setCategory(Notification.CATEGORY_ALARM);
            b.setVisibility(Notification.VISIBILITY_PUBLIC);
            b.setFullScreenIntent(fsiPi, true);
        }
        b.setPriority(Notification.PRIORITY_MAX);
        return b.build();
    }

    public static void showSimpleAlert(Context rawContext,
                                       String channelId,
                                       int notifId,
                                       String title,
                                       String body) {
        if (!areNotificationsAllowed(rawContext)) {
            return;
        }
        Context ctx = LocaleCompat.wrapContext(rawContext);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        Notification.Builder b = baseAlertBuilder(ctx, notifId, title, body, channelId);
        if (Build.VERSION.SDK_INT < 26) {
            // Bilgi/tunel bildirimleri eski surumlerde de sessiz kalsin.
            b.setDefaults(0);
            b.setSound(null);
            b.setVibrate(null);
        }
        nm.notify(notifId, b.build());
    }

    /**
     * On uyari bildirimi. Stil bazli kanal ve (API 26 oncesi) ses/vibrasyon davranisi uygulanir.
     * GENTLE_VIBRATE titresimi cagiran taraf (AlarmPlaybackController.gentleVibrateOnce) yapar,
     * kanal bildirimi sessiz kalir; boylece cift titresim olmaz.
     */
    public static void showPreAlert(Context rawContext,
                                    int notifId,
                                    String title,
                                    String body,
                                    PreAlertStyle style) {
        if (!areNotificationsAllowed(rawContext)) {
            return;
        }
        Context ctx = LocaleCompat.wrapContext(rawContext);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        PreAlertStyle eff = style != null ? style : PreAlertStyle.GENTLE_VIBRATE;
        String channelId = eff == PreAlertStyle.SHORT_SOUND
                ? CHANNEL_PRE_ALERT : CHANNEL_PRE_ALERT_SILENT;
        Notification.Builder b = baseAlertBuilder(ctx, notifId, title, body, channelId);
        if (Build.VERSION.SDK_INT < 26) {
            if (eff == PreAlertStyle.SHORT_SOUND) {
                Uri sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
                AudioAttributes attrs = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build();
                b.setSound(sound, attrs);
                b.setVibrate(null);
            } else {
                b.setDefaults(0);
                b.setSound(null);
                b.setVibrate(null);
            }
        }
        nm.notify(notifId, b.build());
    }

    private static Notification.Builder baseAlertBuilder(Context ctx,
                                                         int notifId,
                                                         String title,
                                                         String body,
                                                         String channelId) {
        Intent openMain = new Intent(ctx, MainActivity.class);
        openMain.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(
                ctx, notifId, openMain, PendingIntent.FLAG_UPDATE_CURRENT | AlarmCompat.immutableFlag());

        return newBuilder(ctx, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setContentIntent(pi);
    }

    public static void cancel(Context context, int notifId) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.cancel(notifId);
        }
    }

    @SuppressWarnings("deprecation")
    private static Notification.Builder newBuilder(Context ctx, String channelId) {
        if (Build.VERSION.SDK_INT >= 26) {
            return Api26Impl.newBuilder(ctx, channelId);
        }
        return new Notification.Builder(ctx);
    }

    private static final class Api24Impl {
        static boolean areEnabled(Context context) {
            if (Build.VERSION.SDK_INT >= 24) {
                NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
                return nm != null && nm.areNotificationsEnabled();
            }
            return true;
        }
    }

    private static final class Api26Impl {
        static Notification.Builder newBuilder(Context ctx, String channelId) {
            if (Build.VERSION.SDK_INT >= 26) {
                return new Notification.Builder(ctx, channelId);
            }
            return null;
        }

        static void ensureChannels(Context ctx) {
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm == null) {
                    return;
                }
                createOrUpdate(nm, CHANNEL_TRACKING,
                        ctx.getString(R.string.ch_tracking_name),
                        ctx.getString(R.string.ch_tracking_desc),
                        NotificationManager.IMPORTANCE_LOW, false, false);
                createOrUpdate(nm, CHANNEL_PRE_ALERT,
                        ctx.getString(R.string.ch_pre_alert_name),
                        ctx.getString(R.string.ch_pre_alert_desc),
                        NotificationManager.IMPORTANCE_DEFAULT, true, false);
                createOrUpdate(nm, CHANNEL_PRE_ALERT_SILENT,
                        ctx.getString(R.string.ch_pre_alert_silent_name),
                        ctx.getString(R.string.ch_pre_alert_silent_desc),
                        NotificationManager.IMPORTANCE_DEFAULT, false, false);
                createOrUpdate(nm, CHANNEL_ALARM,
                        ctx.getString(R.string.ch_alarm_name),
                        ctx.getString(R.string.ch_alarm_desc),
                        NotificationManager.IMPORTANCE_HIGH, false, false);
                createOrUpdate(nm, CHANNEL_TUNNEL,
                        ctx.getString(R.string.ch_tunnel_name),
                        ctx.getString(R.string.ch_tunnel_desc),
                        NotificationManager.IMPORTANCE_DEFAULT, false, false);
                createOrUpdate(nm, CHANNEL_DRILL,
                        ctx.getString(R.string.ch_drill_name),
                        ctx.getString(R.string.ch_drill_desc),
                        NotificationManager.IMPORTANCE_HIGH, false, false);
                createOrUpdate(nm, CHANNEL_INFO,
                        ctx.getString(R.string.ch_info_name),
                        ctx.getString(R.string.ch_info_desc),
                        NotificationManager.IMPORTANCE_DEFAULT, false, false);
            }
        }

        private static void createOrUpdate(NotificationManager nm,
                                           String id,
                                           String name,
                                           String desc,
                                           int importance,
                                           boolean soundEnabled,
                                           boolean vibrationEnabled) {
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(id, name, importance);
                ch.setDescription(desc);
                if (soundEnabled) {
                    Uri sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
                    if (sound != null) {
                        AudioAttributes attrs = new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build();
                        ch.setSound(sound, attrs);
                    }
                } else {
                    ch.setSound(null, null);
                }
                ch.enableVibration(vibrationEnabled);
                if (CHANNEL_ALARM.equals(id) || CHANNEL_DRILL.equals(id)) {
                    // Ses AlarmPlaybackController tarafindan kontrol edilir (cift ses olmasin)
                    ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
                }
                nm.createNotificationChannel(ch);
            }
        }
    }

    private static final class Api34Impl {
        static boolean canUseFsi(Context context) {
            if (Build.VERSION.SDK_INT >= 34) {
                NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
                return nm != null && nm.canUseFullScreenIntent();
            }
            return true;
        }
    }
}
