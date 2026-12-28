package com.vezir.locationalarm.platform.service;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import com.vezir.locationalarm.platform.compat.AlarmCompat;
import com.vezir.locationalarm.platform.receiver.BackupTimerReceiver;

/**
 * 10/30/60 sn test tatbikati ve erteleme (snooze) zamanlayicisi.
 * Eski surumlerden kalan sure yedegi alarmlarini iptal etmek icin cancelBackup korunur.
 */
public final class BackupTimerScheduler {

    public static final int REQ_DRILL = 50000;
    public static final int REQ_SNOOZE_BASE = 60000;
    public static final int REQ_BACKUP_BASE = 70000;

    private BackupTimerScheduler() {
    }

    public static boolean scheduleDrill(Context context, int delaySec) {
        Intent intent = new Intent(context, BackupTimerReceiver.class);
        intent.setAction(BackupTimerReceiver.ACTION_DRILL_FIRED);
        PendingIntent pi = PendingIntent.getBroadcast(
                context, REQ_DRILL, intent, PendingIntent.FLAG_UPDATE_CURRENT | AlarmCompat.immutableFlag());
        return AlarmCompat.scheduleElapsed(context, delaySec * 1000L, pi);
    }

    public static void cancelDrill(Context context) {
        Intent intent = new Intent(context, BackupTimerReceiver.class);
        intent.setAction(BackupTimerReceiver.ACTION_DRILL_FIRED);
        PendingIntent pi = PendingIntent.getBroadcast(
                context, REQ_DRILL, intent, PendingIntent.FLAG_UPDATE_CURRENT | AlarmCompat.immutableFlag());
        AlarmCompat.cancel(context, pi);
    }

    public static void cancelBackup(Context context, long targetId) {
        Intent intent = new Intent(context, BackupTimerReceiver.class);
        intent.setAction(BackupTimerReceiver.ACTION_BACKUP_FIRED);
        int reqCode = REQ_BACKUP_BASE + (int) (Math.abs(targetId) % 9000);
        PendingIntent pi = PendingIntent.getBroadcast(
                context, reqCode, intent, PendingIntent.FLAG_UPDATE_CURRENT | AlarmCompat.immutableFlag());
        AlarmCompat.cancel(context, pi);
    }

    public static boolean scheduleSnooze(Context context, long targetId, long sessionId, int delayMin) {
        Intent intent = new Intent(context, BackupTimerReceiver.class);
        intent.setAction(BackupTimerReceiver.ACTION_SNOOZE_FIRED);
        intent.putExtra(BackupTimerReceiver.EXTRA_TARGET_ID, targetId);
        intent.putExtra(BackupTimerReceiver.EXTRA_SESSION_ID, sessionId);
        int reqCode = REQ_SNOOZE_BASE + (int) (Math.abs(targetId) % 9000);
        PendingIntent pi = PendingIntent.getBroadcast(
                context, reqCode, intent, PendingIntent.FLAG_UPDATE_CURRENT | AlarmCompat.immutableFlag());
        return AlarmCompat.scheduleElapsed(context, delayMin * 60_000L, pi);
    }

    public static void cancelSnooze(Context context, long targetId) {
        Intent intent = new Intent(context, BackupTimerReceiver.class);
        intent.setAction(BackupTimerReceiver.ACTION_SNOOZE_FIRED);
        int reqCode = REQ_SNOOZE_BASE + (int) (Math.abs(targetId) % 9000);
        PendingIntent pi = PendingIntent.getBroadcast(
                context, reqCode, intent, PendingIntent.FLAG_UPDATE_CURRENT | AlarmCompat.immutableFlag());
        AlarmCompat.cancel(context, pi);
    }
}
