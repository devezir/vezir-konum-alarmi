package com.vezir.locationalarm.platform.widget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

/**
 * Tum ana ekran widget'lari icin ortak yenileme yardimcisi.
 */
public abstract class BaseLocationWidgetProvider extends AppWidgetProvider {

    public static void updateAllWidgets(Context context) {
        if (context == null) {
            return;
        }
        Context app = context.getApplicationContext();
        AppWidgetManager mgr = AppWidgetManager.getInstance(app);
        if (mgr == null) {
            return;
        }
        triggerUpdate(app, mgr, ActiveStatusWidgetProvider.class);
        triggerUpdate(app, mgr, QuickFavoriteWidgetProvider.class);
    }

    private static void triggerUpdate(Context app, AppWidgetManager mgr, Class<?> cls) {
        try {
            ComponentName cn = new ComponentName(app, cls);
            int[] ids = mgr.getAppWidgetIds(cn);
            if (ids != null && ids.length > 0) {
                Intent i = new Intent(app, cls);
                i.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
                i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
                app.sendBroadcast(i);
            }
        } catch (Exception ignored) {
        }
    }
}
