package com.vezir.locationalarm.ui.common;

import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;

/**
 * Android 15/16 (targetSdk 36) zorunlu edge-to-edge modunda icerigin
 * durum cubugu, ekran kesigi, navigasyon cubugu ve klavye altinda kalmamasini saglar.
 */
public final class UiInsetsHelper {

    private UiInsetsHelper() {
    }

    public static void applySystemBarAndImeInsets(final ViewGroup target) {
        if (target == null) {
            return;
        }
        target.setClipToPadding(false);
        final int baseLeft = target.getPaddingLeft();
        final int baseTop = target.getPaddingTop();
        final int baseRight = target.getPaddingRight();
        final int baseBottom = target.getPaddingBottom();

        if (Build.VERSION.SDK_INT >= 20) {
            target.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    int left;
                    int top;
                    int right;
                    int bottom;
                    if (Build.VERSION.SDK_INT >= 30) {
                        int[] sys = Api30Impl.getInsets(insets);
                        left = sys[0];
                        top = sys[1];
                        right = sys[2];
                        bottom = sys[3];
                    } else {
                        left = getLegacyLeft(insets);
                        top = getLegacyTop(insets);
                        right = getLegacyRight(insets);
                        bottom = getLegacyBottom(insets);
                    }
                    v.setPadding(
                            baseLeft + left,
                            baseTop + top,
                            baseRight + right,
                            baseBottom + bottom
                    );
                    return insets;
                }
            });
            target.requestApplyInsets();
        }
    }

    @SuppressWarnings("deprecation")
    private static int getLegacyLeft(WindowInsets insets) {
        return insets.getSystemWindowInsetLeft();
    }

    @SuppressWarnings("deprecation")
    private static int getLegacyTop(WindowInsets insets) {
        return insets.getSystemWindowInsetTop();
    }

    @SuppressWarnings("deprecation")
    private static int getLegacyRight(WindowInsets insets) {
        return insets.getSystemWindowInsetRight();
    }

    @SuppressWarnings("deprecation")
    private static int getLegacyBottom(WindowInsets insets) {
        return insets.getSystemWindowInsetBottom();
    }

    private static final class Api30Impl {
        static int[] getInsets(WindowInsets insets) {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets combined = insets.getInsets(
                        WindowInsets.Type.systemBars()
                                | WindowInsets.Type.displayCutout()
                                | WindowInsets.Type.ime()
                );
                return new int[]{combined.left, combined.top, combined.right, combined.bottom};
            }
            return new int[]{0, 0, 0, 0};
        }
    }
}
