package com.example.aerocrops.common;

import android.graphics.Rect;
import android.os.Build;
import android.view.View;
import android.view.ViewTreeObserver;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Ensures bottom input docks stay flush above the soft keyboard across Android 9 (API 28)
 * through Android 15 (API 35+), both in EdgeToEdge Activities and BottomSheetDialogs,
 * without ever double-padding when the window itself resizes.
 */
public final class KeyboardInsetsHelper {

    public interface KeyboardVisibilityListener {
        void onKeyboardLayout(boolean imeVisible, int visibleFrameHeight, boolean windowResizedForIme);
    }

    private KeyboardInsetsHelper() {}

    public static void bind(
            @NonNull View rootContainer,
            @NonNull View bottomDock
    ) {
        bind(rootContainer, bottomDock, null);
    }

    public static void bind(
            @NonNull View rootContainer,
            @NonNull View bottomDock,
            @Nullable KeyboardVisibilityListener listener
    ) {
        final int baseBottomPadding = bottomDock.getPaddingBottom();
        final Rect visibleRect = new Rect();
        final int[] location = new int[2];
        final int[] latestImeInset = {0};
        final int[] latestNavInset = {0};
        final boolean[] lastImeVisible = {false};

        Runnable applyOverlap = () -> {
            if (!rootContainer.isAttachedToWindow()) return;

            rootContainer.getWindowVisibleDisplayFrame(visibleRect);
            rootContainer.getLocationOnScreen(location);

            int rootHeight = rootContainer.getHeight();
            int rootBottomOnScreen = location[1] + rootHeight;

            // Exact pixels of rootContainer currently covered at the bottom (nav bar + IME if window didn't resize)
            int measuredOverlap = (rootHeight > 0 && visibleRect.bottom > 0)
                    ? Math.max(0, rootBottomOnScreen - visibleRect.bottom)
                    : 0;

            int desiredExtraBottom;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                int insetBottom = Math.max(latestImeInset[0], latestNavInset[0]);
                // If window already shrunk (measuredOverlap == 0), avoid double-padding on top of adjustResize
                if (latestImeInset[0] > 0 && measuredOverlap == 0) {
                    desiredExtraBottom = 0;
                } else {
                    desiredExtraBottom = Math.max(insetBottom, measuredOverlap);
                }
            } else {
                // On API 21-29 (e.g., Android 9/10), visible display frame overlap is exact for both
                // EdgeToEdge Activities and non-floating/floating BottomSheetDialogs.
                desiredExtraBottom = Math.max(measuredOverlap, latestImeInset[0]);
                if (desiredExtraBottom == 0 && latestNavInset[0] > 0 && measuredOverlap > 0) {
                    desiredExtraBottom = latestNavInset[0];
                }
            }

            int targetBottom = baseBottomPadding + desiredExtraBottom;
            if (bottomDock.getPaddingBottom() != targetBottom) {
                bottomDock.setPadding(
                        bottomDock.getPaddingLeft(),
                        bottomDock.getPaddingTop(),
                        bottomDock.getPaddingRight(),
                        targetBottom
                );
            }

            if (listener != null && visibleRect.height() > 0) {
                int screenHeight = rootContainer.getResources().getDisplayMetrics().heightPixels;
                boolean imeVisible = latestImeInset[0] > 0
                        || (screenHeight - visibleRect.bottom) > Math.round(screenHeight * 0.15f);
                boolean windowResizedForIme = imeVisible && desiredExtraBottom == 0;
                if (imeVisible != lastImeVisible[0] || imeVisible) {
                    lastImeVisible[0] = imeVisible;
                    listener.onKeyboardLayout(imeVisible, visibleRect.height(), windowResizedForIme);
                }
            }
        };

        ViewCompat.setOnApplyWindowInsetsListener(rootContainer, (v, insets) -> {
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            Insets nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars());
            latestImeInset[0] = ime.bottom;
            latestNavInset[0] = nav.bottom;
            applyOverlap.run();
            return insets;
        });

        final ViewTreeObserver.OnGlobalLayoutListener globalLayoutListener = applyOverlap::run;

        rootContainer.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(@NonNull View v) {
                v.getViewTreeObserver().addOnGlobalLayoutListener(globalLayoutListener);
                ViewCompat.requestApplyInsets(v);
                v.post(applyOverlap);
            }

            @Override
            public void onViewDetachedFromWindow(@NonNull View v) {
                if (v.getViewTreeObserver().isAlive()) {
                    v.getViewTreeObserver().removeOnGlobalLayoutListener(globalLayoutListener);
                }
            }
        });

        if (rootContainer.isAttachedToWindow()) {
            rootContainer.getViewTreeObserver().addOnGlobalLayoutListener(globalLayoutListener);
            ViewCompat.requestApplyInsets(rootContainer);
            rootContainer.post(applyOverlap);
        }
    }
}
