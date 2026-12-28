package com.vezir.locationalarm.platform.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import com.vezir.locationalarm.R;
import com.vezir.locationalarm.data.local.AlarmRepositoryImpl;
import com.vezir.locationalarm.domain.model.AlarmTarget;
import com.vezir.locationalarm.platform.compat.AlarmCompat;
import com.vezir.locationalarm.platform.compat.LocaleCompat;
import com.vezir.locationalarm.ui.main.MainActivity;
import java.util.List;

/**
 * 2x1 Hizli Favori widget'i: ilk kayitli/aktif hedefi tek dokunusla acar/kapatir.
 */
public final class QuickFavoriteWidgetProvider extends BaseLocationWidgetProvider {

    @Override
    public void onUpdate(Context rawContext, AppWidgetManager mgr, int[] appWidgetIds) {
        Context ctx = LocaleCompat.wrapContext(rawContext);
        AlarmRepositoryImpl repo = new AlarmRepositoryImpl(rawContext);
        List<AlarmTarget> all = repo.getAllTargets();
        AlarmTarget fav = all.isEmpty() ? null : all.get(0);

        for (int i = 0; i < appWidgetIds.length; i++) {
            int widgetId = appWidgetIds[i];
            RemoteViews rv = new RemoteViews(rawContext.getPackageName(), R.layout.widget_quick_favorite);

            if (fav == null) {
                rv.setTextViewText(R.id.widget_fav_name, ctx.getString(R.string.app_name));
                rv.setTextViewText(R.id.widget_fav_action, ctx.getString(R.string.nav_add_target));
                Intent openMain = new Intent(rawContext, MainActivity.class);
                openMain.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                PendingIntent openPi = PendingIntent.getActivity(
                        rawContext, 600 + widgetId, openMain,
                        PendingIntent.FLAG_UPDATE_CURRENT | AlarmCompat.immutableFlag());
                rv.setOnClickPendingIntent(R.id.widget_fav_root, openPi);
            } else {
                rv.setTextViewText(R.id.widget_fav_name, fav.name);
                rv.setTextViewText(R.id.widget_fav_action,
                        ctx.getString(fav.active ? R.string.widget_fav_on : R.string.widget_fav_off));
                Intent toggle = new Intent(rawContext, WidgetActionActivity.class);
                toggle.setAction(WidgetActionActivity.ACTION_TOGGLE_FAVORITE);
                toggle.putExtra(WidgetActionActivity.EXTRA_TARGET_ID, fav.id);
                toggle.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                PendingIntent pi = PendingIntent.getActivity(
                        rawContext, 700 + widgetId, toggle,
                        PendingIntent.FLAG_UPDATE_CURRENT | AlarmCompat.immutableFlag());
                rv.setOnClickPendingIntent(R.id.widget_fav_root, pi);
            }
            mgr.updateAppWidget(widgetId, rv);
        }
    }
}
