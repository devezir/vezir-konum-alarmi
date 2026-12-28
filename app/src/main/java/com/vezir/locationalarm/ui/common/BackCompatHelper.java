package com.vezir.locationalarm.ui.common;

import android.app.Activity;
import android.os.Build;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

/**
 * Android 13-16 (API 33-36) Predictive Back uyumu.
 * Alarm ekrani gibi geri jestiyle kapanmamasi gereken Activity'lerde kullanilir.
 */
public final class BackCompatHelper {

    public interface BackHandler {
        boolean onBackIntercepted();
    }

    private BackCompatHelper() {
    }

    public static void registerBackBlocker(Activity activity, final BackHandler handler) {
        if (Build.VERSION.SDK_INT >= 33) {
            Api33Impl.register(activity, handler);
        }
    }

    private static final class Api33Impl {
        static void register(Activity activity, final BackHandler handler) {
            if (Build.VERSION.SDK_INT >= 33) {
                OnBackInvokedDispatcher dispatcher = activity.getOnBackInvokedDispatcher();
                dispatcher.registerOnBackInvokedCallback(
                        OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                        new OnBackInvokedCallback() {
                            @Override
                            public void onBackInvoked() {
                                handler.onBackIntercepted();
                            }
                        }
                );
            }
        }
    }
}
