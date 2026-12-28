package com.vezir.locationalarm.platform.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import com.vezir.locationalarm.R;
import com.vezir.locationalarm.data.local.AlarmRepositoryImpl;
import com.vezir.locationalarm.platform.compat.AlarmCompat;
import com.vezir.locationalarm.platform.compat.LocaleCompat;
import com.vezir.locationalarm.ui.main.MainActivity;

/**
 * 4x1 Aktif Takip Durumu widget'i: en yakin hedef/mesafe veya takip durumu + Baslat/Durdur.
 */
public final class ActiveStatusWidgetProvider extends BaseLocationWidgetProvider {

    public static final String SESS_NEAREST_TEXT = "widget_nearest_text";

    @Override
    public void onUpdate(Context rawContext, AppWidgetManager mgr, int[] appWidgetIds) {
        Context ctx = LocaleCompat.wrapContext(rawContext);
        AlarmRepositoryImpl repo = new AlarmRepositoryImpl(rawContext);
        boolean running = repo.isSessionActive();
        int activeCount = repo.getActiveTargets().size();
        String nearestText = repo.getSessionValue(SESS_NEAREST_TEXT, "");

        for (int i = 0; i < appWidgetIds.length; i++) {
            int widgetId = appWidgetIds[i];
            RemoteViews rv = new RemoteViews(rawContext.getPackageName(), R.layout.widget_active_status);

            if (running) {
                rv.setTextViewText(R.id.widget_status_title, ctx.getString(R.string.main_tracking_active));
                rv.setTextViewText(R.id.widget_status_detail,
                        !nearestText.isEmpty()
                                ? nearestText
                                : ctx.getString(R.string.notif_tracking_title, activeCount));
                rv.setTextViewText(R.id.widget_toggle_btn, ctx.getString(R.string.btn_stop));
            } else {
                rv.setTextViewText(R.id.widget_status_title, ctx.getString(R.string.main_tracking_idle));
                rv.setTextViewText(R.id.widget_status_detail,
                        activeCount > 0
                                ? ctx.getResources().getQuantityString(R.plurals.targets_count, activeCount, activeCount)
                                : ctx.getString(R.string.main_no_active_target));
                rv.setTextViewText(R.id.widget_toggle_btn, ctx.getString(R.string.btn_start));
            }

            Intent openMain = new Intent(rawContext, MainActivity.class);
            openMain.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent openPi = PendingIntent.getActivity(
                    rawContext, 400 + widgetId, openMain,
                    PendingIntent.FLAG_UPDATE_CURRENT | AlarmCompat.immutableFlag());
            rv.setOnClickPendingIntent(R.id.widget_root, openPi);

            Intent toggle = new Intent(rawContext, WidgetActionActivity.class);
            toggle.setAction(WidgetActionActivity.ACTION_TOGGLE_TRACKING);
            toggle.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent togglePi = PendingIntent.getActivity(
                    rawContext, 500 + widgetId, toggle,
                    PendingIntent.FLAG_UPDATE_CURRENT | AlarmCompat.immutableFlag());
            rv.setOnClickPendingIntent(R.id.widget_toggle_btn, togglePi);

            mgr.updateAppWidget(widgetId, rv);
        }
    }
}
