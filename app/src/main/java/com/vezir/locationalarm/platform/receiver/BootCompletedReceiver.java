package com.vezir.locationalarm.platform.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import com.vezir.locationalarm.R;
import com.vezir.locationalarm.data.local.AlarmRepositoryImpl;
import com.vezir.locationalarm.data.local.AppPrefs;
import com.vezir.locationalarm.domain.model.AlarmTarget;
import com.vezir.locationalarm.platform.compat.LocaleCompat;
import com.vezir.locationalarm.platform.compat.NotificationCompat;
import com.vezir.locationalarm.platform.service.BackupTimerScheduler;
import java.util.List;

/**
 * Cihaz yeniden baslatildiginda konum takibi otomatik baslatilmaz (guvenli kapatma politikasi).
 * Aktif oturum vardiysa kullaniciya bildirim gosterilir.
 */
public final class BootCompletedReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context rawContext, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }
        AlarmRepositoryImpl repo = new AlarmRepositoryImpl(rawContext);
        boolean wasActive = repo.isSessionActive();
        repo.markSessionStopped();

        List<AlarmTarget> all = repo.getAllTargets();
        for (int i = 0; i < all.size(); i++) {
            BackupTimerScheduler.cancelBackup(rawContext, all.get(i).id);
            BackupTimerScheduler.cancelSnooze(rawContext, all.get(i).id);
        }

        if (wasActive) {
            new AppPrefs(rawContext).setRebootStoppedFlag(true);
            Context ctx = LocaleCompat.wrapContext(rawContext);
            NotificationCompat.ensureChannels(rawContext);
            NotificationCompat.showSimpleAlert(
                    ctx,
                    NotificationCompat.CHANNEL_INFO,
                    NotificationCompat.NOTIF_ID_REBOOT,
                    ctx.getString(R.string.notif_reboot_title),
                    ctx.getString(R.string.notif_reboot_body));
        }
    }
}
